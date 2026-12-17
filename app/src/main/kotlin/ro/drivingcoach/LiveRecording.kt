package ro.drivingcoach

import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import ro.drivingcoach.core.application.NamedSource
import ro.drivingcoach.core.application.OwnedLease
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.SessionClock
import ro.drivingcoach.core.domain.SetupFrame
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Tick
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean

internal object RecordingClock : SessionClock {
    override fun elapsed() = Tick(SystemClock.elapsedRealtimeNanos())

    override fun utc(): Instant = Instant.now()
}

// The service owns this stream. Setup closes its socket before this independent recording lease can be granted.
internal class LiveRecording(
    scope: CoroutineScope,
    frames: kotlinx.coroutines.flow.Flow<SetupFrame>,
) : OwnedLease {
    private val released = AtomicBoolean()
    private val activated = CompletableDeferred<Unit>()
    private val ready = CompletableDeferred<SetupFrame>()
    private val observations = Channel<Observation>()
    private val capture =
        scope.launch {
            try {
                frames.collect { frame ->
                    if (!ready.isCompleted) {
                        val speed = frame.readings[Signal.SPEED]
                        check(speed is Reading.Measured && speed.value == 0.0 && frame.protocol != null)
                        ready.complete(frame)
                        activated.await()
                    } else {
                        frame.latest?.let { observations.send(it) }
                    }
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                ready.completeExceptionally(failure)
            } finally {
                ready.cancel()
                observations.close()
            }
        }

    suspend fun awaitParked(): SetupFrame = withTimeout(60_000) { ready.await() }

    fun source(): NamedSource {
        val samples =
            flow {
                activated.complete(Unit)
                emitAll(observations.receiveAsFlow())
            }
        return NamedSource.observed("obd", samples, required = true)
    }

    // An ended transport is reported by the stream. Release is the only explicit relinquishment.
    override fun isCurrent(): Boolean = !released.get()

    override suspend fun release() {
        released.set(true)
        withContext(NonCancellable) {
            capture.cancelAndJoin()
            observations.cancel()
        }
    }
}
