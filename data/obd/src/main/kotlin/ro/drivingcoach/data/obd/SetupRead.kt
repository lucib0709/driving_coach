package ro.drivingcoach.data.obd

// Adapter-local formatting and protocol queries. The optional vehicle read has an independent
// consent gate and cannot be constructed via StandardRead.parse, including by replay callers.
internal enum class SetupRead(
    val command: String,
) {
    DEFAULTS("ATD"),
    FIRMWARE("ATI"),
    HEADERS_ON("ATH1"),
    HEADERS_OFF("ATH0"),
    PROTOCOL("ATDPN"),
    IDENTITY("0902"),
}

internal fun parseIdentity(lines: List<String>): ByteArray? {
    // Accept one exact Mode 09 record, either contiguous or ELM length-prefixed and indexed.
    val body =
        when {
            lines.size == 1 -> lines.single()
            lines.size == 4 && lines.first() == "014" && lines.drop(1).withIndex().all { (i, line) -> line.startsWith("$i:") } ->
                lines.drop(1).joinToString("") { it.drop(2) }
            else -> return null
        }
    if (!Regex("490201[0-9A-F]{34}").matches(body)) return null
    val bytes =
        body
            .drop(6)
            .chunked(2)
            .map { it.toInt(16).toByte() }
            .toByteArray()
    if (bytes.any { it.toInt().toChar() !in "0123456789ABCDEFGHJKLMNPRSTUVWXYZ" } || bytes.distinct().size == 1) return null
    return bytes
}
