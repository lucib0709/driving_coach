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

    @Query("SELECT COALESCE(SUM(length(payload)),0) FROM raw_chunk")
    suspend fun rawBytes(): Long

    @Query("DELETE FROM raw_chunk WHERE tripId IN (SELECT tripId FROM trip WHERE closedUtc <= :cutoff AND expired=0)")
    suspend fun deleteExpired(cutoff: Long)

    @Query("UPDATE trip SET expired=1 WHERE closedUtc <= :cutoff AND expired=0")
    suspend fun markExpired(cutoff: Long)
}
