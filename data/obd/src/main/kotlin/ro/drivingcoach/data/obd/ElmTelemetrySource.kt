package ro.drivingcoach.data.obd

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import ro.drivingcoach.core.domain.CapabilitySnapshot
import ro.drivingcoach.core.domain.IdentityEvidence
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.LeaseMode
import ro.drivingcoach.core.domain.LinkException
import ro.drivingcoach.core.domain.LinkFailure
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.ReadPurpose
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.SessionLease
import ro.drivingcoach.core.domain.SetupFrame
import ro.drivingcoach.core.domain.SetupSource
import ro.drivingcoach.core.domain.SetupTarget
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.StandardRead
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import java.util.UUID

internal data class LinkPolicy(
    val connect: Long,
    val first: Long,
    val reply: Long,
    val idle: Long,
    val entries: List<PollEntry>,
)

internal class ElmTelemetrySource(
    private val arbiter: SessionArbiter,
    private val policy: LinkPolicy,
    private val factory: (String) -> ElmSocket,
    private val identify: (InstanceId, ByteArray) -> IdentityEvidence,
    private val now: () -> Long,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val synthetic: Boolean = false,
) : SetupSource {
    override fun observe(target: SetupTarget): Flow<SetupFrame> =
        flow {
            if (!target.parked || (synthetic && target.compareVin)) throw LinkException(LinkFailure.WRONG_CAR)
            val lease =
                try {
                    arbiter.grant(LeaseMode.FOREGROUND_SETUP, target.adapterId)
                } catch (_: IllegalStateException) {
                    currentCoroutineContext().ensureActive()
                    throw LinkException(LinkFailure.BUSY)
                }
            try {
                val socket = factory(target.adapterId)
                try {
                    val session = Session(lease, socket, target)
                    session.run { emit(it) }
                } finally {
                    runCatching { socket.close() }
                }
            } finally {
                withContext(NonCancellable) { arbiter.revoke(lease) }
            }
        }.buffer(0).flowOn(dispatcher)

    private inner class Session(
        val lease: SessionLease,
        val socket: ElmSocket,
        val target: SetupTarget,
    ) {
        private val transport = CheckedTransport(arbiter, socket)
        private val parser = ElmExchange(headersOn = false, allowedResponders = emptySet())
        private val origin = if (synthetic) Origin.SYNTHETIC else Origin.STANDARD_OBD

        // Await a child so cancellation closes RFCOMM before structured concurrency waits for blocking I/O.
        private suspend fun <T : Any> bounded(
            timeout: Long,
            operation: suspend () -> T,
        ): T =
            withTimeoutOrNull(timeout) {
                val worker =
                    async(dispatcher) {
                        try {
                            operation()
                        } catch (failure: Exception) {
                            // Closing the socket can surface EOF or IOException on the blocked worker.
                            // Preserve the original cancellation or deadline in that race.
                            currentCoroutineContext().ensureActive()
                            throw failure
                        }
                    }
                try {
                    worker.await()
                } finally {
                    if (!worker.isCompleted) runCatching { socket.close() }
                }
            } ?: throw LinkException(LinkFailure.TIMEOUT)

        private suspend fun setup(read: SetupRead): List<String> =
            bounded(policy.reply) {
                arbiter.setup(lease, read, target.parked, target.compareVin, socket)
                val text = StringBuilder()
                while (true) {
                    val value = socket.next()
                    if (value == '>'.code) break
                    if (value < 0) throw LinkException(LinkFailure.DISCONNECTED)
                    if (text.length >= 256) throw LinkException(LinkFailure.PROTOCOL)
                    text.append(value.toChar())
                }
                val lines =
                    text
                        .toString()
                        .uppercase()
                        .split('\r', '\n')
                        .map { it.trim().replace(" ", "") }
                        .filter { it.isNotEmpty() }
                if (lines.firstOrNull() == read.command) lines.drop(1) else lines
            }

        private suspend fun read(
            request: StandardRead,
            timeout: Long = policy.reply,
        ): ElmOutcome =
            bounded(timeout) {
                val sent = transport.send(lease, request, setOf(ReadPurpose.DISCOVERY, ReadPurpose.SAMPLE))
                if (sent !is GuardOutcome.Sent) throw LinkException(LinkFailure.DISCONNECTED)
                when (val result = parser.run(request, socket, timeout)) {
                    ElmOutcome.Closed -> throw LinkException(LinkFailure.DISCONNECTED)
                    ElmOutcome.Timeout -> throw LinkException(LinkFailure.TIMEOUT)
                    ElmOutcome.Stopped, ElmOutcome.Overflow, is ElmOutcome.AdapterError -> throw LinkException(LinkFailure.PROTOCOL)
                    else -> result
                }
            }

        private suspend fun protocol(automatic: Boolean): String {
            val value = setup(SetupRead.PROTOCOL).singleOrNull() ?: throw LinkException(LinkFailure.PROTOCOL)
            // Exclude J1939 and programmable protocols. Only pre-discovery may be unresolved.
            if (automatic && value in setOf("0", "A0")) return value
            if (!value.matches(Regex("A?[1-9]"))) throw LinkException(LinkFailure.PROTOCOL)
            return value
        }

        private suspend fun discover(): Pair<String?, Set<Int>> {
            var resolved: String? = null
            val supported = mutableSetOf<Int>()
            for (request in listOf(StandardRead.SUPPORTED_01_20, StandardRead.SUPPORTED_21_40, StandardRead.SUPPORTED_41_60)) {
                val base = checkNotNull(request.pid)
                if (base != 0 && base !in supported) break
                val result = read(request, if (base == 0) policy.first else policy.reply)
                if (result is ElmOutcome.NoData || result is ElmOutcome.Negative) break
                val bytes = (result as? ElmOutcome.Positive)?.responses?.get(null) ?: throw LinkException(LinkFailure.PROTOCOL)
                if (bytes.size != 6) throw LinkException(LinkFailure.PROTOCOL)
                if (base == 0) resolved = protocol(automatic = false)
                supported.addAll(SupportBitmap.parse(base, bytes).supported)
            }
            return resolved to supported
        }

        private suspend fun identity(): IdentityEvidence {
            if (!target.compareVin) return IdentityEvidence.MANUAL
            val lines = setup(SetupRead.IDENTITY)
            if (lines.any { it.contains("ERROR") || it.contains("STOPPED") }) throw LinkException(LinkFailure.PROTOCOL)
            val bytes = parseIdentity(lines) ?: return IdentityEvidence.UNAVAILABLE
            return try {
                identify(target.vehicle, bytes)
            } finally {
                bytes.fill(0)
            }
        }

        suspend fun run(publish: suspend (SetupFrame) -> Unit) {
            bounded(policy.connect) { socket.open() }
            // Clear previous clients' custom routing headers and filters before any vehicle read.
            if (setup(SetupRead.DEFAULTS) != listOf("OK")) throw LinkException(LinkFailure.PROTOCOL)
            if (setup(SetupRead.HEADERS_OFF) != listOf("OK")) throw LinkException(LinkFailure.PROTOCOL)
            protocol(automatic = true)
            val (protocol, supported) = discover()
            val evidence = if (protocol == null && target.compareVin) IdentityEvidence.UNAVAILABLE else identity()
            if (evidence == IdentityEvidence.MISMATCH) throw LinkException(LinkFailure.WRONG_CAR)
            val entries = policy.entries.filter { !target.electric || it.read == StandardRead.VEHICLE_SPEED }
            val scheduler = PollScheduler(entries.filter { it.read.pid in supported })
            val readings = mutableMapOf<Signal, Reading>()
            entries.filter { it.read.pid !in supported }.forEach {
                readings[checkNotNull(StandardSignals.signalOf(it.read))] = Reading.Missing(MissingReason.UNSUPPORTED)
            }
            val counts = mutableMapOf<Signal, Int>()
            val first = mutableMapOf<Signal, Long>()
            val rates = mutableMapOf<Signal, Double>()
            val revision = UUID.randomUUID().toString()

            suspend fun report(latest: Observation?) {
                val verified = readings.filterValues { it is Reading.Measured }.keys.toSet()
                publish(
                    SetupFrame(CapabilitySnapshot(revision, origin, verified), protocol, evidence, readings.toMap(), rates.toMap(), latest),
                )
            }
            if (scheduler.scheduledSignals().isEmpty()) report(null)
            while (scheduler.scheduledSignals().isNotEmpty()) {
                currentCoroutineContext().ensureActive()
                val request = scheduler.next(now() / 1000000)
                if (request == null) {
                    delay(policy.idle)
                    continue
                }
                val signal = checkNotNull(StandardSignals.signalOf(request))
                val sent = Tick(now())
                val outcome = read(request)
                val received = Tick(now())
                val reading =
                    when (outcome) {
                        is ElmOutcome.Positive -> StandardSignals.decode(request, outcome.responses.getValue(null))
                        ElmOutcome.NoData, is ElmOutcome.Negative -> Reading.Missing(MissingReason.UNSUPPORTED)
                        else -> Reading.Missing(MissingReason.INVALID)
                    }
                val status =
                    when {
                        reading is Reading.Measured -> PollOutcome.Sample
                        reading == Reading.Missing(MissingReason.UNSUPPORTED) -> PollOutcome.Unsupported
                        else -> PollOutcome.Invalid
                    }
                scheduler.complete(request, status, received.nanos / 1000000)
                readings[signal] = reading
                if (reading is Reading.Measured) {
                    val elapsed = received.nanos - first.getOrPut(signal) { received.nanos }
                    val prior = counts[signal] ?: 0
                    counts[signal] = prior + 1
                    if (elapsed > 0) rates[signal] = prior * 1e9 / elapsed
                } else {
                    rates.remove(signal)
                }
                report(Observation("obd", Telemetry.Sample(received, signal, origin, reading), sent))
                if (synthetic && socket is ReplaySocket && socket.finished) return
            }
        }
    }
}
