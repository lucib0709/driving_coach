package ro.drivingcoach.data.obd

// Decodes an already reassembled standard Mode 03 payload. Sending a request is a separate guarded operation.
object StandardDtcDecoder {
    enum class Format { ISO_15765, LEGACY }

    fun decode(
        format: Format,
        payload: ByteArray,
    ): List<String>? {
        if (payload.firstOrNull() != 0x43.toByte() || payload.size > MAX_PAYLOAD_BYTES) return null
        val offset = if (format == Format.ISO_15765) 2 else 1
        if (format == Format.LEGACY && payload.size != 7) return null
        if (payload.size < offset || (payload.size - offset) % 2 != 0) return null
        val pairs = (payload.size - offset) / 2
        if (format == Format.ISO_15765 && (payload[1].toInt() and 0xFF) != pairs) return null
        val result = mutableListOf<String>()
        for (index in offset until payload.size step 2) {
            val first = payload[index].toInt() and 0xFF
            val second = payload[index + 1].toInt() and 0xFF
            if (first == 0 && second == 0) {
                if (format == Format.ISO_15765) return null
                continue
            }
            result.add(
                buildString {
                    append("PCBU"[first shr 6])
                    append((first shr 4) and 3)
                    append(HEX[first and 15])
                    append(HEX[second shr 4])
                    append(HEX[second and 15])
                },
            )
        }
        return result
    }

    private const val MAX_PAYLOAD_BYTES = 512
    private const val HEX = "0123456789ABCDEF"
}
