package ro.drivingcoach

import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import ro.drivingcoach.core.application.NamedSource
import ro.drivingcoach.core.application.OwnedLease
import ro.drivingcoach.core.application.ReconnectPolicy
import ro.drivingcoach.core.application.VehicleContinuity
import ro.drivingcoach.core.domain.LinkException
import ro.drivingcoach.core.domain.LinkFailure
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.RecordingLinkUpdate
import ro.drivingcoach.core.domain.SessionClock
import ro.drivingcoach.core.domain.SetupFrame
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Tick
import java.io.IOException
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

internal object RecordingClock : SessionClock {
    override fun elapsed() = Tick(SystemClock.elapsedRealtimeNanos())

    override fun utc(): Instant = Instant.now()
}

// The service owns one adapter reservation through both capture and backoff.
internal class LiveRecording(
    scope: CoroutineScope,
    private val policy: ReconnectPolicy,
    private val own: suspend (suspend ((Boolean) -> Flow<SetupFrame>) -> Unit) -> Unit,
    private val assertSelection: suspend () -> Unit,
    private val saveCapabilities: suspend (SetupFrame) -> String,
) : OwnedLease {
    private val released = AtomicBoolean()
    private val activated = CompletableDeferred<Unit>()
    private val ready = CompletableDeferred<SetupFrame>()
    private val updates = Channel<RecordingLinkUpdate>()
    private val capture =
        scope.launch {
            try {
                own { exchange -> runLink(exchange) }
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                ready.completeExceptionally(failure)
            } finally {
                ready.cancel()
                updates.close()
            }
        }

    private suspend fun runLink(exchange: (Boolean) -> Flow<SetupFrame>) {
        var pinned: VehicleContinuity? = null
        var retrying = false
        var lossDeadline = 0L
        var attempt = 0
        while (true) {
            var attached = false
            try {
                if (retrying) {
                    val wait = policy.delayMillis(attempt++, Random.nextDouble(-1.0, 1.0))
                    if (wait >= lossDeadline - SystemClock.elapsedRealtime()) return
                    delay(wait)
                }
                assertSelection()
                val remaining = if (retrying) lossDeadline - SystemClock.elapsedRealtime() else INITIAL_LIMIT
                if (remaining <= 0) return
                exchangeOnce(exchange(retrying), remaining) { first ->
                    val speed = first.readings[Signal.SPEED]
                    if (retrying) {
                        if (pinned?.matches(first) != true) throw LinkException(LinkFailure.WRONG_CAR)
                        val revision = saveCapabilities(first)
                        updates.send(RecordingLinkUpdate.Reattached(revision))
                    } else {
                        check(speed is Reading.Measured && speed.value == 0.0 && first.protocol != null)
                        pinned = VehicleContinuity.from(first)
                        ready.complete(first)
                        activated.await()
                    }
                    attached = true
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                if (!ready.isCompleted) throw failure
                val reason =
                    when (failure) {
                        is LinkException -> failure.reason
                        is IOException -> LinkFailure.DISCONNECTED
                        else -> return
                    }
                if (pinned == null || !policy.retryable(reason)) return
                if (attached) {
                    lossDeadline = SystemClock.elapsedRealtime() + policy.timeoutMillis
                    attempt = 0
                    updates.send(RecordingLinkUpdate.Reconnecting)
                    retrying = true
                }
            }
        }
    }

    private suspend fun exchangeOnce(
        frames: Flow<SetupFrame>,
        firstFrameMillis: Long,
        accept: suspend (SetupFrame) -> Unit,
    ): Nothing =
        coroutineScope {
            val received = Channel<SetupFrame>()
            val reader =
                launch {
                    try {
                        frames.collect { received.send(it) }
                        received.close()
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (failure: Exception) {
                        received.close(failure)
                    }
                }
            try {
                val first = withTimeoutOrNull(firstFrameMillis) { received.receiveCatching() } ?: throw LinkException(LinkFailure.TIMEOUT)
                first.exceptionOrNull()?.let { throw it }
                accept(first.getOrNull() ?: throw LinkException(LinkFailure.DISCONNECTED))
                for (frame in received) {
                    frame.latest?.let { updates.send(RecordingLinkUpdate.Sample(it)) }
                }
                throw LinkException(LinkFailure.DISCONNECTED)
            } finally {
                reader.cancel()
                received.cancel()
            }
        }

    suspend fun awaitParked(): SetupFrame = withTimeout(INITIAL_LIMIT) { ready.await() }

    fun source(): NamedSource =
        NamedSource.vehicleLink(
            flow {
                activated.complete(Unit)
                emitAll(updates.receiveAsFlow())
            },
        )

    override fun isCurrent(): Boolean = !released.get()

    override suspend fun release() {
        released.set(true)
        withContext(NonCancellable) {
            capture.cancelAndJoin()
            updates.cancel()
        }
    }

    private companion object {
        const val INITIAL_LIMIT = 60_000L
    }
}
