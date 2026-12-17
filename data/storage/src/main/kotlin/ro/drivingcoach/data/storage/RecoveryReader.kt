package ro.drivingcoach.data.storage

import androidx.room.withTransaction
import ro.drivingcoach.core.domain.InterruptedTrip
import ro.drivingcoach.core.domain.Tick
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripRepository

// Run once before allowing capture. A process death never grants a new lease.
// The cursor is the visibility boundary for raw records, counters, gaps and event deltas.
class RecoveryReader(
    private val db: CoachDatabase,
    private val policy: StoragePolicy,
    private val utcMillis: () -> Long,
) : TripRepository {
    private val dao = db.trips()

    override suspend fun recover(): List<InterruptedTrip> {
        val now = utcMillis()
        db.expire(now, policy)
        return dao.interrupted().map { trip ->
            val id = trip.tripId
            val segment = trip.segment
            var through = dao.segment(id, segment).origin
            var next = 0L
            var safe = 0L
            if (trip.expired) {
                // Raw expiry is intentional. Keep the final summary and its original uncertainty.
                val last = dao.checkpoint(id, segment, trip.cursor)
                return@map InterruptedTrip(id, segment, last?.nextSequence ?: 0, Tick(last?.atNanos ?: through), trip.quarantined)
            }
            for (batch in 1L..trip.cursor) {
                val cursor = dao.checkpoint(id, segment, batch) ?: break
                val chunk = dao.chunk(id, segment, batch) ?: break
                if (cursor.firstSequence != next || cursor.atNanos < through || chunk.encoding != ChunkCodec.VERSION) break
                val checksum = ChunkCodec.checksum(cursor, chunk, dao.gaps(id, segment, batch), dao.events(id, segment, batch))
                if (!checksum.contentEquals(cursor.checksum)) break
                safe = batch
                next = cursor.nextSequence
                through = cursor.atNanos
            }
            val repaired =
                trip.copy(
                    cursor = safe,
                    quarantined = trip.quarantined || safe < trip.cursor,
                    outcome = TripOutcome.INTERRUPTED.name,
                    closedUtc = trip.closedUtc ?: now,
                )
            if (repaired != trip) {
                db.withTransaction {
                    check(dao.trip(id) == trip)
                    dao.update(repaired)
                }
            }
            InterruptedTrip(id, segment, next, Tick(through), repaired.quarantined)
        }
    }
}
