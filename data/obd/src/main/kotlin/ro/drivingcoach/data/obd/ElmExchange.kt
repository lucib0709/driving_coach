package ro.drivingcoach.data.obd

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import ro.drivingcoach.core.domain.StandardRead

// Byte input from the link. Real adapters and scripted replay implement the same contract.
// Returns -1 when the link is closed.
interface ByteSource {
    suspend fun next(): Int
}

sealed interface ElmOutcome {
    // Responses keyed by responder header. Null key means headers were off and there is exactly one responder.
    class Positive(
        val responses: Map<String?, ByteArray>,
    ) : ElmOutcome {
        // Byte arrays need content equality so identical replies compare equal.
        override fun equals(other: Any?): Boolean =
            other is Positive &&
                responses.keys == other.responses.keys &&
                responses.all { (key, value) -> value.contentEquals(other.responses.getValue(key)) }

        override fun hashCode(): Int = responses.entries.fold(0) { acc, (k, v) -> acc + (k?.hashCode() ?: 0) * 31 + v.contentHashCode() }

        override fun toString(): String = "Positive(responders=${responses.size})"
    }

    data object Ambiguous : ElmOutcome

    data object NoData : ElmOutcome

    data object Stopped : ElmOutcome

    data class AdapterError(
        val text: String,
    ) : ElmOutcome

    data class Negative(
        val code: Int,
        val responder: String? = null,
    ) : ElmOutcome

    data class Malformed(
        val reason: String,
    ) : ElmOutcome

    data object Overflow : ElmOutcome

    data object Timeout : ElmOutcome

    data object Closed : ElmOutcome
}

// One request in flight. Every outcome is derived from this exchange's own prompt-terminated bytes.
// Old, late or echoed-for-another-request data is rejected instead of being reused.
class ElmExchange(
    private val maxBytes: Int = 256,
    private val headersOn: Boolean,
    private val allowedResponders: Set<String>,
) {
    private val gate = Mutex()

    suspend fun run(
        request: StandardRead,
        source: ByteSource,
        timeoutMillis: Long,
    ): ElmOutcome =
        gate.withLock {
            withTimeoutOrNull(timeoutMillis) {
                when (val read = readUntilPrompt(source)) {
                    is ReadResult.Complete -> ElmParser.parse(request, read.text, headersOn, allowedResponders)
                    ReadResult.Overflow -> ElmOutcome.Overflow
                    ReadResult.Closed -> ElmOutcome.Closed
                }
            } ?: ElmOutcome.Timeout
        }

    private sealed interface ReadResult {
        data class Complete(
            val text: String,
        ) : ReadResult

        data object Overflow : ReadResult

        data object Closed : ReadResult
    }

    // Reads through the prompt '>' byte. Oversized frames are drained to the prompt so the next exchange starts clean.
    private suspend fun readUntilPrompt(source: ByteSource): ReadResult {
        val buffer = StringBuilder()
        var overflowed = false
        while (true) {
            val value = source.next()
            if (value < 0) return ReadResult.Closed
            if (value == PROMPT) {
                return if (overflowed) ReadResult.Overflow else ReadResult.Complete(buffer.toString())
            }
            if (buffer.length < maxBytes) {
                buffer.append(value.toChar())
            } else {
                overflowed = true
            }
        }
    }

    private companion object {
        const val PROMPT = '>'.code
    }
}

// Pure parsing. Tests replay the same bytes through this path that a live adapter uses.
internal object ElmParser {
    private val hex = Regex("[0-9A-F]+")
    private val statusErrors = listOf("ERROR", "UNABLE TO CONNECT", "BUS INIT", "CAN ERROR", "BUS ERROR", "BUFFER FULL", "DATA ERROR")

    fun parse(
        request: StandardRead,
        text: String,
        headersOn: Boolean,
        allowedResponders: Set<String>,
    ): ElmOutcome {
        val requestHex = ObdFrames.encode(request).decodeToString().trimEnd('\r')
        val lines =
            text
                .split('\r', '\n')
                .map { it.trim().uppercase() }
                .filter { it.isNotEmpty() && it != "SEARCHING..." }
        if (lines.isEmpty()) return ElmOutcome.Malformed("no content before prompt")
        val payloadLines =
            if (lines.first().replace(" ", "") == requestHex) {
                lines.drop(1)
            } else if (lines.first().replace(" ", "").length == requestHex.length && hex.matches(lines.first().replace(" ", ""))) {
                return ElmOutcome.Malformed("echo does not match the request")
            } else {
                lines
            }
        if (payloadLines.isEmpty()) return ElmOutcome.Malformed("no reply after echo")
        if (payloadLines.size == 1) {
            when (payloadLines.single()) {
                "NO DATA" -> return ElmOutcome.NoData
                "STOPPED" -> return ElmOutcome.Stopped
                "?" -> return ElmOutcome.AdapterError("?")
            }
        }
        payloadLines.firstOrNull { line -> statusErrors.any { line.contains(it) } }?.let {
            return ElmOutcome.AdapterError(it)
        }
        if (payloadLines.any { it == "NO DATA" }) return ElmOutcome.NoData
        val responses = LinkedHashMap<String?, ByteArray>()
        for (line in payloadLines) {
            val compact = line.replace(" ", "")
            if (!hex.matches(compact)) return ElmOutcome.Malformed("non-hex reply")
            val (responder, payload) =
                if (headersOn) {
                    val width = if (compact.length % 2 == 0) 8 else 3
                    if (compact.length < width + 2) return ElmOutcome.Malformed("reply shorter than header")
                    val header = compact.substring(0, width)
                    if (header !in allowedResponders) return ElmOutcome.Malformed("unexpected responder")
                    val body =
                        compact
                            .substring(width)
                            .chunked(2)
                            .map { it.toInt(16).toByte() }
                            .toByteArray()
                    val pci = body[0].toInt() and 0xFF
                    val length = body.size - 1
                    if (pci !in 1..7 || (length != pci && length != 7)) {
                        return ElmOutcome.Malformed("unsupported or inconsistent frame")
                    }
                    header to body.copyOfRange(1, pci + 1)
                } else {
                    if (compact.length % 2 != 0 || compact.isEmpty()) return ElmOutcome.Malformed("odd-length reply")
                    if (payloadLines.size != 1) return ElmOutcome.Ambiguous
                    null to compact.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                }
            if (responder in responses) return ElmOutcome.Malformed("duplicate frame from one responder")
            responses[responder] = payload
        }
        val negative = responses.values.firstOrNull { it.isNotEmpty() && (it[0].toInt() and 0xFF) == 0x7F }
        if (negative != null) {
            if (responses.size != 1) return ElmOutcome.Malformed("mixed responders")
            if (negative.size != 3 ||
                (negative[1].toInt() and 0xFF) != request.service
            ) {
                return ElmOutcome.Malformed("invalid negative response")
            }
            return ElmOutcome.Negative(negative[2].toInt() and 0xFF, responses.keys.single())
        }
        val expectedService = (request.service + 0x40).toByte()
        for (payload in responses.values) {
            if (payload.isEmpty() || payload[0] != expectedService) return ElmOutcome.Malformed("response service does not match")
            request.pid?.let { pid ->
                if (payload.size < 2 || (payload[1].toInt() and 0xFF) != pid) return ElmOutcome.Malformed("response PID does not match")
            }
        }
        return ElmOutcome.Positive(responses)
    }
}
