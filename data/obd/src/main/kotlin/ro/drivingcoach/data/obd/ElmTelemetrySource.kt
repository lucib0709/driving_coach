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
import ro.drivingcoach.core.domain.IdentityEvidence
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.LeaseMode
import ro.drivingcoach.core.domain.LinkException
import ro.drivingcoach.core.domain.LinkFailure
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.PollObserver
import ro.drivingcoach.core.domain.ReadPurpose
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.SessionLease
import ro.drivingcoach.core.domain.SetupFrame
import ro.drivingcoach.core.domain.SetupSource
import ro.drivingcoach.core.domain.SetupTarget
import ro.drivingcoach.core.domain.StandardRead
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import java.security.MessageDigest

internal data class LinkPolicy(
    val connect: Long,
    val first: Long,
    val reply: Long,
    val idle: Long,
    val entries: List<PollEntry>,
    val failureLimit: Int,
    val rateWindow: Int,
    val staleIntervals: Int,
    val speedMinHz: Double,
    val speedMaxGapNanos: Long,
)

internal class ElmTelemetrySource(
    private val arbiter: SessionArbiter,
    private val policy: LinkPolicy,
    private val factory: (String) -> ElmSocket,
    private val identify: (InstanceId, ByteArray) -> IdentityEvidence,
    private val now: () -> Long,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val synthetic: Boolean = false,
    private val verify: (InstanceId, ByteArray) -> IdentityEvidence = { _, _ -> IdentityEvidence.UNAVAILABLE },
    private val observer: () -> PollObserver? = { null },
) : SetupSource {
    override fun observe(target: SetupTarget): Flow<SetupFrame> =
        flow {
            if (!target.parked || (synthetic && target.compareVin)) throw LinkException(LinkFailure.WRONG_CAR)
            own(target, LeaseMode.FOREGROUND_SETUP) { lease ->
                exchange(target, lease, reconnecting = false).collect { emit(it) }
            }
        }

    internal suspend fun record(
        target: SetupTarget,
        block: suspend ((Boolean) -> Flow<SetupFrame>) -> Unit,
    ) {
        require(!synthetic && target.parked)
        own(target, LeaseMode.RECORDING) { lease ->
            block { reconnecting ->
                check(!reconnecting || target.compareVin)
                exchange(target.copy(parked = !reconnecting), lease, reconnecting)
            }
        }
    }

    private suspend fun own(
        target: SetupTarget,
        mode: LeaseMode,
        block: suspend (SessionLease) -> Unit,
    ) {
        val lease =
            try {
                arbiter.grant(mode, target.adapterId, verifyRecordingIdentity = mode == LeaseMode.RECORDING && target.compareVin)
            } catch (_: IllegalStateException) {
                currentCoroutineContext().ensureActive()
                throw LinkException(LinkFailure.BUSY)
            }
        try {
            block(lease)
        } finally {
            withContext(NonCancellable) { arbiter.revoke(lease) }
        }
    }

    private fun exchange(
        target: SetupTarget,
        lease: SessionLease,
        reconnecting: Boolean,
    ): Flow<SetupFrame> =
        flow {
            val socket = factory(target.adapterId)
            try {
                Session(lease, socket, target).run(reconnecting) { emit(it) }
            } finally {
                runCatching { socket.close() }
            }
        }.buffer(0).flowOn(dispatcher)

    private inner class Session(
        val lease: SessionLease,
        val socket: ElmSocket,
        val target: SetupTarget,
    ) {
        private val transport = CheckedTransport(arbiter, socket)
        private var parser = ElmExchange(maxBytes = 512, headersOn = false, allowedResponders = emptySet())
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
                if (lines.any { it.contains("ERROR") || it.contains("STOPPED") || it.contains("UNABLETOCONNECT") }) {
                    throw LinkException(LinkFailure.PROTOCOL)
                }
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

        private suspend fun headers(enable: Boolean) {
            val command = if (enable) SetupRead.HEADERS_ON else SetupRead.HEADERS_OFF
            if (setup(command) != listOf("OK")) throw LinkException(LinkFailure.PROTOCOL)
        }

        private suspend fun discover(bitmap: BitmapDiscovery): String? {
            // The first reply establishes the protocol. On CAN re-read with headers before
            // trusting any bit, including when several ECUs answered the initial request.
            val start = StandardRead.SUPPORTED_01_20
            val initial = read(start, policy.first)
            if (initial == ElmOutcome.NoData || initial is ElmOutcome.Negative) {
                bitmap.block(0, initial)
                return null
            }
            if (initial !is ElmOutcome.Positive && initial != ElmOutcome.Ambiguous) {
                throw LinkException(LinkFailure.PROTOCOL)
            }
            val resolved = protocol(automatic = false)
            val responders =
                when (resolved.last()) {
                    '6', '8' -> BitmapDiscovery.standard11
                    '7', '9' -> BitmapDiscovery.standard29
                    else -> emptySet()
                }
            if (responders.isNotEmpty()) {
                headers(true)
                parser = ElmExchange(maxBytes = 512, headersOn = true, allowedResponders = responders)
                bitmap.block(0, read(start))
            } else {
                bitmap.block(0, initial)
            }
            for (request in listOf(StandardRead.SUPPORTED_21_40, StandardRead.SUPPORTED_41_60)) {
                val base = checkNotNull(request.pid)
                if (!bitmap.accepts(base)) break
                bitmap.block(base, read(request))
            }
            return resolved
        }

        private suspend fun identity(): IdentityEvidence {
            if (!target.compareVin) return IdentityEvidence.MANUAL
            val lines = setup(SetupRead.IDENTITY)
            val bytes = parseIdentity(lines) ?: return IdentityEvidence.UNAVAILABLE
            return try {
                if (lease.mode == LeaseMode.FOREGROUND_SETUP) identify(target.vehicle, bytes) else verify(target.vehicle, bytes)
            } finally {
                bytes.fill(0)
            }
        }

        suspend fun run(
            reconnecting: Boolean,
            publish: suspend (SetupFrame) -> Unit,
        ) {
            bounded(policy.connect) { socket.open() }
            // Clear previous clients' custom routing headers and filters before any vehicle read.
            if (setup(SetupRead.DEFAULTS) != listOf("OK")) throw LinkException(LinkFailure.PROTOCOL)
            headers(false)
            val firmware =
                setup(SetupRead.FIRMWARE).singleOrNull()?.takeUnless { it.isBlank() || it == "?" }?.let {
                    MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { byte -> "%02x".format(byte) }
                }
            protocol(automatic = true)
            val bitmap = BitmapDiscovery()
            val protocol = discover(bitmap)
            val canIdentity = target.compareVin && protocol?.last() in listOf('6', '7', '8', '9')
            if (canIdentity) headers(false)
            val evidence = if (protocol == null && target.compareVin) IdentityEvidence.UNAVAILABLE else identity()
            if (evidence == IdentityEvidence.MISMATCH || (reconnecting && evidence != IdentityEvidence.MATCH)) {
                throw LinkException(LinkFailure.WRONG_CAR)
            }
            if (canIdentity) headers(true)
            val entries =
                policy.entries.filter {
                    StandardSignals.applicable(it.read, target.electric) &&
                        bitmap.unavailable(it.read) == null
                }
            val scheduler = PollScheduler(entries, policy.failureLimit)
            val resolver = CapabilityResolver(policy, bitmap, target.electric, origin, firmware)
            if (entries.isEmpty()) publish(resolver.frame(protocol, evidence, Tick(now()), null))
            while (scheduler.scheduledSignals().isNotEmpty()) {
                currentCoroutineContext().ensureActive()
                val request = scheduler.next(now() / 1000000)
                if (request == null) {
                    delay(scheduler.waitMillis(now() / 1000000, policy.idle))
                    continue
                }
                val signal = checkNotNull(request.signal)
                val sent = Tick(now())
                val outcome =
                    try {
                        read(request)
                    } catch (failure: LinkException) {
                        if (failure.reason != LinkFailure.TIMEOUT) throw failure
                        ElmOutcome.Timeout
                    }
                val received = Tick(now())
                if (outcome is ElmOutcome.Negative && outcome.responder !in bitmap.responders(request)) {
                    throw LinkException(LinkFailure.PROTOCOL)
                }
                val reading =
                    when (outcome) {
                        is ElmOutcome.Positive -> {
                            if (outcome.responses.keys != bitmap.responders(request)) throw LinkException(LinkFailure.PROTOCOL)
                            StandardSignals.decode(request, outcome.responses.values.single())
                        }
                        ElmOutcome.NoData -> Reading.Missing(MissingReason.TEMPORARY)
                        is ElmOutcome.Negative ->
                            Reading.Missing(
                                if (outcome.code in setOf(0x11, 0x12, 0x31)) MissingReason.UNSUPPORTED else MissingReason.TEMPORARY,
                            )
                        ElmOutcome.Timeout -> Reading.Missing(MissingReason.TIMEOUT)
                        else -> Reading.Missing(MissingReason.INVALID)
                    }
                val status =
                    when ((reading as? Reading.Missing)?.reason) {
                        null -> PollOutcome.Sample
                        MissingReason.UNSUPPORTED -> PollOutcome.Unsupported
                        MissingReason.TEMPORARY -> PollOutcome.Temporary
                        MissingReason.TIMEOUT -> PollOutcome.Timeout
                        else -> PollOutcome.Invalid
                    }
                scheduler.complete(request, status, received.nanos / 1000000)
                // A diagnostic listener must never be able to disturb the link, so its failure is contained here.
                if (!synthetic) {
                    try {
                        observer()?.polled(request, reading, received.nanos / 1000000, (received.nanos - sent.nanos) / 1000000)
                    } catch (_: RuntimeException) {
                    }
                }
                val latest = Observation("obd", Telemetry.Sample(received, signal, origin, reading), sent, bitmap.alias(request))
                publish(resolver.frame(protocol, evidence, received, latest))
                // No prompt means framing is lost. Never retry on a stale socket.
                if (outcome == ElmOutcome.Timeout) throw LinkException(LinkFailure.TIMEOUT)
                if (synthetic && socket is ReplaySocket && socket.finished) return
            }
        }
    }
}
