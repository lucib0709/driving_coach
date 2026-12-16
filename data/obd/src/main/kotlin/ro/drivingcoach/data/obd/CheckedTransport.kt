package ro.drivingcoach.data.obd

import ro.drivingcoach.core.domain.ReadPurpose
import ro.drivingcoach.core.domain.SessionLease
import ro.drivingcoach.core.domain.StandardRead

// The raw writer stays internal. Adapters receive frames only through this checked boundary.
internal interface RawObdWire {
    suspend fun write(frame: ByteArray)
}

class CheckedTransport internal constructor(
    private val arbiter: SessionArbiter,
    private val wire: RawObdWire,
) {
    suspend fun send(
        lease: SessionLease,
        request: StandardRead,
        allowedPurposes: Set<ReadPurpose>,
        parkedConfirmed: Boolean = false,
    ): GuardOutcome<Unit> =
        arbiter.guarded(lease, request, allowedPurposes, parkedConfirmed) {
            wire.write(ObdFrames.encode(request))
        }
}

// Frames are built from code-owned enum values only. No caller text reaches the wire.
internal object ObdFrames {
    fun encode(request: StandardRead): ByteArray {
        val service = "%02X".format(request.service)
        val pid = request.pid?.let { "%02X".format(it) }.orEmpty()
        return "$service$pid\r".toByteArray(Charsets.US_ASCII)
    }
}
