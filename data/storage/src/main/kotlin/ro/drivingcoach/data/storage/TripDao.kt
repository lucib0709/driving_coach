package ro.drivingcoach.data.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update

@Dao
interface TripDao {
    @Insert suspend fun insert(row: TripEntity)

    @Insert suspend fun insert(row: SegmentEntity)

    @Insert suspend fun insert(row: CheckpointEntity)

    @Insert suspend fun insert(row: ChunkEntity)

    @Insert suspend fun gaps(rows: List<GapEntity>)

    @Insert suspend fun events(rows: List<EventEntity>)

    @Update suspend fun update(row: TripEntity)

    @Query("SELECT * FROM trip WHERE tripId=:id")
    suspend fun trip(id: String): TripEntity?

    @Query("SELECT * FROM trip WHERE outcome IS NULL OR outcome='INTERRUPTED'")
    suspend fun interrupted(): List<TripEntity>

    @Query("SELECT * FROM trip_segment WHERE tripId=:id AND segment=:segment")
    suspend fun segment(
        id: String,
        segment: Long,
    ): SegmentEntity

    @Query(
        "SELECT * FROM checkpoint WHERE tripId=:id AND segment=:segment AND batch=:batch " +
            "AND :batch <= (SELECT cursor FROM trip WHERE tripId=:id AND segment=:segment)",
    )
    suspend fun checkpoint(
        id: String,
        segment: Long,
        batch: Long,
    ): CheckpointEntity?

    @Query(
        "SELECT * FROM raw_chunk WHERE tripId=:id AND segment=:segment AND batch=:batch AND length(payload)<=524288 " +
            "AND :batch <= (SELECT cursor FROM trip WHERE tripId=:id AND segment=:segment)",
    )
    suspend fun chunk(
        id: String,
        segment: Long,
        batch: Long,
    ): ChunkEntity?

    @Query(
        "SELECT * FROM gap WHERE tripId=:id AND segment=:segment AND batch=:batch " +
            "AND :batch <= (SELECT cursor FROM trip WHERE tripId=:id AND segment=:segment) ORDER BY position",
    )
    suspend fun gaps(
        id: String,
        segment: Long,
        batch: Long,
    ): List<GapEntity>

    @Query(
        "SELECT * FROM event_delta WHERE tripId=:id AND segment=:segment AND batch=:batch " +
            "AND :batch <= (SELECT cursor FROM trip WHERE tripId=:id AND segment=:segment) ORDER BY position",
    )
    suspend fun events(
        id: String,
        segment: Long,
        batch: Long,
    ): List<EventEntity>

    @Query(
        """
        SELECT tripId FROM trip
        WHERE vehicleId = :vehicle AND adapterId = :adapter AND driverId IS :driver
          AND outcome = 'INTERRUPTED' AND quarantined = 0 AND expired = 0
        ORDER BY closedUtc DESC, tripId DESC LIMIT 1
        """,
    )
    suspend fun resumable(
        vehicle: String,
        adapter: String,
        driver: String?,
    ): String?

    @Query(
        """
        SELECT t.tripId, t.vehicleId, initial_segment.utcMillis AS startUtc,
               (SELECT SUM(final.atNanos - part.origin)
                FROM trip_segment part JOIN checkpoint final ON final.tripId = part.tripId AND final.segment = part.segment
                WHERE part.tripId = t.tripId AND final.batch = CASE WHEN part.segment = t.segment THEN t.cursor
                  ELSE (SELECT MAX(previous_batch.batch) FROM checkpoint previous_batch WHERE previous_batch.tripId = part.tripId AND previous_batch.segment = part.segment)
                END) AS observedNanos,
               (SELECT SUM(final.eventCount)
                FROM checkpoint final
                WHERE final.tripId = t.tripId AND final.batch = CASE WHEN final.segment = t.segment THEN t.cursor
                  ELSE (SELECT MAX(previous_batch.batch) FROM checkpoint previous_batch WHERE previous_batch.tripId = final.tripId AND previous_batch.segment = final.segment)
                END) AS eventCount,
               t.outcome, t.distanceMeters, t.rules, t.expired, t.quarantined,
               t.fusedDistanceMeters, t.fusedObservedNanos, t.fusedUnknownNanos,
               t.decoder, t.algorithm, t.profileDigest, t.distanceSource
        FROM trip t
        JOIN trip_segment initial_segment ON initial_segment.tripId = t.tripId AND initial_segment.segment = 1
        WHERE t.outcome IS NOT NULL AND initial_segment.utcMillis < :beforeUtc
        ORDER BY initial_segment.utcMillis DESC, t.tripId DESC LIMIT :limit
        """,
    )
    suspend fun history(
        beforeUtc: Long,
        limit: Int,
    ): List<HistoryRow>

    @Query(
        """
        SELECT e.* FROM event_delta e JOIN trip t ON t.tripId = e.tripId
        WHERE e.tripId = :id AND t.outcome IS NOT NULL AND t.quarantined = 0
          AND (e.segment < t.segment OR (e.segment = t.segment AND e.batch <= t.cursor))
          AND LENGTH(e.evidence) <= 1024
        ORDER BY e.segment, e.batch, e.position LIMIT :limit
        """,
    )
    suspend fun reportEvents(
        id: String,
        limit: Int,
    ): List<EventEntity>

    @Insert suspend fun insert(row: EventFeedbackEntity)

    @Query(
        """
        SELECT f.* FROM event_feedback f
        WHERE f.tripId = :id AND f.ordinal = (
            SELECT MAX(previous_feedback.ordinal) FROM event_feedback previous_feedback
            WHERE previous_feedback.tripId = f.tripId AND previous_feedback.eventKey = f.eventKey
        )
        """,
    )
    suspend fun feedback(id: String): List<EventFeedbackEntity>

    @Query("SELECT segment, batch FROM raw_chunk WHERE tripId = :id ORDER BY segment, batch")
    suspend fun chunkKeys(id: String): List<ChunkKey>

    @Insert suspend fun insert(row: ScoreRevisionEntity)

    @Query("SELECT COALESCE(MAX(revision), 0) FROM score_revision WHERE tripId = :id")
    suspend fun latestRevision(id: String): Int

    @Query("SELECT * FROM score_revision WHERE tripId = :id AND commandId = :commandId")
    suspend fun revisionByCommand(
        id: String,
        commandId: String,
    ): ScoreRevisionEntity?

    @Query("SELECT * FROM score_revision WHERE tripId = :id ORDER BY revision")
    suspend fun revisions(id: String): List<ScoreRevisionEntity>

    @Query("DELETE FROM trip WHERE tripId = :id AND outcome IS NOT NULL")
    suspend fun deleteClosed(id: String): Int

    @Query("DELETE FROM trip WHERE outcome IS NOT NULL")
    suspend fun deleteAllClosed(): Int

    @Query("DELETE FROM trip WHERE vehicleId = :vehicleId AND outcome IS NOT NULL")
    suspend fun deleteClosedForVehicle(vehicleId: String): Int

    @Query("SELECT COALESCE(SUM(length(payload)),0) FROM raw_chunk")
    suspend fun rawBytes(): Long

    @Query("DELETE FROM raw_chunk WHERE tripId IN (SELECT tripId FROM trip WHERE closedUtc <= :cutoff AND expired=0)")
    suspend fun deleteExpired(cutoff: Long)

    @Query("UPDATE trip SET expired=1 WHERE closedUtc <= :cutoff AND expired=0")
    suspend fun markExpired(cutoff: Long)
}

data class ChunkKey(
    val segment: Long,
    val batch: Long,
)
