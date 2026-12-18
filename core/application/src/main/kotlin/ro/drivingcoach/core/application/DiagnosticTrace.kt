package ro.drivingcoach.core.application

import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.PollObserver
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.StandardRead
import java.security.MessageDigest

// What the adapter exchange looked like before redaction. It never leaves this file's callers: only TraceFrame is kept.
data class RawExchange(
    val atMillis: Long,
    val service: String,
    val pid: String?,
    val responseHex: String?,
    val latencyMillis: Long,
    val timedOut: Boolean = false,
)

enum class TraceStatus { OK, NO_DATA, TIMEOUT, MALFORMED }

// The only fields a trace may hold. There is no field for raw bytes, identifiers or free text.
data class TraceFrame(
    val relativeMillis: Long,
    val request: StandardRead,
    val status: TraceStatus,
    val latencyMillis: Int,
    val value: Double?,
    val unit: String?,
    // False when a payload existed but was dropped, so replay cannot reconstruct it.
    val replayable: Boolean,
)

// Whitelist first, serialize later: an exchange is reduced to safe fields before it is buffered.
object Redactor {
    // Only numeric standard samples keep a value. Everything else keeps status and timing, never payload bytes.
    fun redact(
        exchange: RawExchange,
        originMillis: Long,
    ): TraceFrame? {
        val request =
            StandardRead.parse(exchange.service.uppercase().takeIf { it == exchange.service } ?: return null, exchange.pid) ?: return null
        val relative = (exchange.atMillis - originMillis).coerceAtLeast(0)
        val latency = exchange.latencyMillis.coerceIn(0, 60_000).toInt()
        if (exchange.timedOut) return TraceFrame(relative, request, TraceStatus.TIMEOUT, latency, null, null, replayable = true)
        val hex =
            exchange.responseHex?.takeIf { it.isNotEmpty() }
                ?: return TraceFrame(relative, request, TraceStatus.NO_DATA, latency, null, null, replayable = true)
        val signal = request.signal
        val decoded = if (signal == null) null else decodeSpeedOnly(request, hex)
        return when {
            decoded != null -> TraceFrame(relative, request, TraceStatus.OK, latency, decoded, signal?.unit, replayable = true)
            // A payload exists but is not a value this tool can safely keep. Drop it and say so.
            else -> TraceFrame(relative, request, TraceStatus.MALFORMED, latency, null, null, replayable = false)
        }
    }

    // The same policy for a read the poll loop already decoded: only vehicle speed keeps its number.
    fun fromReading(
        request: StandardRead,
        reading: Reading,
        atMillis: Long,
        latencyMillis: Long,
        originMillis: Long,
    ): TraceFrame {
        val relative = (atMillis - originMillis).coerceAtLeast(0)
        val latency = latencyMillis.coerceIn(0, 60_000).toInt()

        fun frame(
            status: TraceStatus,
            value: Double? = null,
            replayable: Boolean = true,
        ) = TraceFrame(relative, request, status, latency, value, value?.let { request.signal?.unit }, replayable)
        return when (reading) {
            is Reading.Measured ->
                if (request == StandardRead.VEHICLE_SPEED) {
                    frame(TraceStatus.OK, reading.value)
                } else {
                    frame(TraceStatus.OK, replayable = false)
                }
            is Reading.Missing ->
                when (reading.reason) {
                    MissingReason.TIMEOUT -> frame(TraceStatus.TIMEOUT)
                    MissingReason.UNSUPPORTED, MissingReason.TEMPORARY -> frame(TraceStatus.NO_DATA)
                    else -> frame(TraceStatus.MALFORMED, replayable = false)
                }
        }
    }

    // Single-byte numeric readings only. Unknown shapes and multi-byte payloads are dropped, never guessed at.
    private fun decodeSpeedOnly(
        request: StandardRead,
        hex: String,
    ): Double? {
        if (request != StandardRead.VEHICLE_SPEED || hex.length != 6 || !hex.all { it in "0123456789ABCDEF" }) return null
        if (hex.substring(0, 4) != "410D") return null
        return hex.substring(4).toInt(16).toDouble()
    }
}

// Bounded, pausable, expiring in-memory trace. Nothing is written anywhere by this class.
class TraceBuffer(
    private val maxFrames: Int = 2_000,
    private val maxAgeMillis: Long = 10 * 60_000L,
) {
    init {
        require(maxFrames in 1..10_000 && maxAgeMillis in 1..3_600_000L)
    }

    private val frames = ArrayDeque<TraceFrame>()
    private var origin: Long? = null
    private var paused = false
    var dropped = 0L
        private set

    // Fed by the poll loop. Only an allowlisted read becomes a frame.
    @Synchronized
    fun recordPoll(
        request: StandardRead,
        reading: Reading,
        atMillis: Long,
        latencyMillis: Long,
    ) {
        if (paused || request.signal == null) return
        val start = origin ?: atMillis.also { origin = it }
        append(Redactor.fromReading(request, reading, atMillis, latencyMillis, start))
    }

    // Adapts this buffer to the listener the adapter module accepts.
    fun observer(): PollObserver = PollObserver { request, reading, at, latency -> recordPoll(request, reading, at, latency) }

    @Synchronized
    fun record(exchange: RawExchange) {
        if (paused) return
        val start = origin ?: exchange.atMillis.also { origin = it }
        val frame = Redactor.redact(exchange, start)
        if (frame == null) {
            dropped++
            return
        }
        append(frame)
    }

    private fun append(frame: TraceFrame) {
        frames.addLast(frame)
        while (frames.size > maxFrames) {
            frames.removeFirst()
            dropped++
        }
        expire(frame.relativeMillis)
    }

    @Synchronized
    fun pause() {
        paused = true
    }

    @Synchronized
    fun resume() {
        paused = false
    }

    @Synchronized
    fun expire(nowRelativeMillis: Long) {
        while (frames.isNotEmpty() && nowRelativeMillis - frames.first().relativeMillis > maxAgeMillis) {
            frames.removeFirst()
            dropped++
        }
    }

    @Synchronized
    fun clear() {
        frames.clear()
        origin = null
        dropped = 0
    }

    @Synchronized
    fun snapshot(): List<TraceFrame> = frames.toList()
}

data class ReplayStep(
    val relativeMillis: Long,
    val request: StandardRead,
    val status: TraceStatus,
    val value: Double?,
    val reconstructible: Boolean,
)

// Offline replay: reads only stored frames and has no transport, so it cannot open a connection or write anything.
object TraceReplay {
    fun replay(frames: List<TraceFrame>): List<ReplayStep> =
        frames.sortedBy { it.relativeMillis }.map { ReplayStep(it.relativeMillis, it.request, it.status, it.value, it.replayable) }
}

// A versioned, explicitly unverified draft. Exporting never changes any vehicle profile or registry.
object DraftExporter {
    const val FORMAT = "coach-trace-draft"
    const val VERSION = 1

    fun json(frames: List<TraceFrame>): String {
        val rows =
            frames.joinToString(",") {
                val value = it.value?.let { v -> v.toString() } ?: "null"
                """{"t":${it.relativeMillis},"req":"${it.request.name}","status":"${it.status.name}","ms":${it.latencyMillis},"value":$value,"replayable":${it.replayable}}"""
            }
        val body = """"frames":[$rows]"""
        return """{"format":"$FORMAT","version":$VERSION,"verified":false,$body,"digest":"${digest(body)}"}"""
    }

    // Detects any change to the frames after export. It proves integrity only, not that the content is correct.
    fun intact(json: String): Boolean {
        if (!json.startsWith("""{"format":"$FORMAT","version":$VERSION,"verified":false,""")) return false
        val start = json.indexOf(""""frames":[""")
        val end = json.lastIndexOf(""","digest":"""")
        if (start < 0 || end < start || !json.endsWith("\"}")) return false
        val claimed = json.substring(end + 11, json.length - 2)
        return claimed == digest(json.substring(start, end))
    }

    fun csv(frames: List<TraceFrame>): String =
        buildString {
            appendLine("relative_ms,request,status,latency_ms,value,unit,replayable")
            for (frame in frames) {
                appendLine(
                    listOf(
                        frame.relativeMillis.toString(),
                        frame.request.name,
                        frame.status.name,
                        frame.latencyMillis.toString(),
                        frame.value?.toString().orEmpty(),
                        frame.unit.orEmpty(),
                        frame.replayable.toString(),
                    ).joinToString(",") { cell(it) },
                )
            }
        }

    // A cell that a spreadsheet could read as a formula gets a leading apostrophe, and quotes are doubled.
    fun cell(raw: String): String {
        val guarded = if (raw.isNotEmpty() && raw[0] in "=+-@\t\r") "'$raw" else raw
        return if (guarded.any { it in ",\"\n\r" }) "\"" + guarded.replace("\"", "\"\"") + "\"" else guarded
    }

    // Names come from the document picker or the user. Only a short, plain file name is accepted.
    fun safeFileName(requested: String): String? {
        val name = requested.trim()
        if (name.isEmpty() || name.length > 64 || name.startsWith(".") || ".." in name) return null
        return name.takeIf { candidate -> candidate.all { it.isLetterOrDigit() && it.code < 128 || it in "._-" } }
    }

    private fun digest(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}
