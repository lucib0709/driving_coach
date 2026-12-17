package ro.drivingcoach.data.obd

import ro.drivingcoach.core.domain.LinkException
import ro.drivingcoach.core.domain.LinkFailure
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.StandardRead

// Record the responder chain for each block. A functional request never grants a different
// ECU permission to contribute to the next block just because one ECU advertised continuation.
internal class BitmapDiscovery {
    private val byPid = mutableMapOf<Int, MutableSet<String?>>()
    private var incompleteFrom: Int? = null
    private var expected: Int? = 0

    fun accepts(base: Int) = expected == base

    fun block(
        base: Int,
        result: ElmOutcome,
    ) {
        require(accepts(base))
        expected = null
        if (result == ElmOutcome.NoData || result is ElmOutcome.Negative) {
            incompleteFrom = incompleteFrom ?: (base + 1)
            return
        }
        val responses = (result as? ElmOutcome.Positive)?.responses ?: throw LinkException(LinkFailure.PROTOCOL)
        val allowed = byPid[base].orEmpty()
        if (base != 0 && !allowed.containsAll(responses.keys)) throw LinkException(LinkFailure.PROTOCOL)
        if (base != 0 && !responses.keys.containsAll(allowed)) incompleteFrom = incompleteFrom ?: (base + 1)
        for ((key, bytes) in responses) {
            if (bytes.size != 6) throw LinkException(LinkFailure.PROTOCOL)
            val block = SupportBitmap.parse(base, bytes)
            for (pid in block.supported) byPid.getOrPut(pid) { mutableSetOf() }.add(key)
            if (block.continuesAt != null) expected = block.continuesAt
        }
    }

    fun responders(read: StandardRead): Set<String?> = byPid[read.pid].orEmpty()

    fun unavailable(read: StandardRead): MissingReason? =
        when {
            (read.pid ?: 0) >= (incompleteFrom ?: Int.MAX_VALUE) -> MissingReason.TEMPORARY
            responders(read).isEmpty() -> MissingReason.UNSUPPORTED
            responders(read).size > 1 -> MissingReason.AMBIGUOUS
            else -> null
        }

    fun alias(read: StandardRead): String? = responders(read).singleOrNull()?.let { "ecu-$it" }

    companion object {
        // Standard response IDs only. Never used to form a physical request.
        val standard11 = (0x7E8..0x7EF).mapTo(mutableSetOf()) { it.toString(16).uppercase() }
        val standard29 = (0..255).mapTo(mutableSetOf()) { "18DAF1" + it.toString(16).uppercase().padStart(2, '0') }
    }
}
