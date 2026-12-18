package ro.drivingcoach.data.storage

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

// Historical identifiers are snapshots, independent of later garage edits.
@Entity(tableName = "trip")
data class TripEntity(
    @PrimaryKey val tripId: String,
    val vehicleId: String,
    val driverId: String?,
    val adapterId: String,
    val selectionRevision: Long,
    val profileRevision: Int,
    val profileDigest: String,
    val rules: String,
    val decoder: String,
    val algorithm: String,
    val segment: Long,
    val cursor: Long = 0,
    val outcome: String? = null,
    val closedUtc: Long? = null,
    val quarantined: Boolean = false,
    val expired: Boolean = false,
    val distanceMeters: Double? = null,
    val distanceSource: String? = null,
    val eligibleDistanceMeters: Double? = null,
    val eligibleMovingNanos: Long? = null,
    val fusedDistanceMeters: Double? = null,
    val fusedObservedNanos: Long? = null,
    val fusedUnknownNanos: Long? = null,
)

@Entity(
    tableName = "trip_segment",
    primaryKeys = ["tripId", "segment"],
    foreignKeys = [
        ForeignKey(entity = TripEntity::class, parentColumns = ["tripId"], childColumns = ["tripId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class SegmentEntity(
    val tripId: String,
    val segment: Long,
    val origin: Long,
    val utcMillis: Long,
    val capabilities: String,
    val calibration: String?,
)

@Entity(
    tableName = "checkpoint",
    primaryKeys = ["tripId", "segment", "batch"],
    foreignKeys = [
        ForeignKey(
            entity = SegmentEntity::class,
            parentColumns = ["tripId", "segment"],
            childColumns = ["tripId", "segment"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class CheckpointEntity(
    val tripId: String,
    val segment: Long,
    val batch: Long,
    val atNanos: Long,
    val firstSequence: Long,
    val nextSequence: Long,
    val measured: Long,
    val missing: Long,
    val dropped: Long,
    val eventCount: Long,
    val checksum: ByteArray,
)

@Entity(
    tableName = "raw_chunk",
    primaryKeys = ["tripId", "segment", "batch"],
    foreignKeys = [
        ForeignKey(
            entity = CheckpointEntity::class,
            parentColumns = ["tripId", "segment", "batch"],
            childColumns = ["tripId", "segment", "batch"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ChunkEntity(
    val tripId: String,
    val segment: Long,
    val batch: Long,
    val encoding: Int,
    val payload: ByteArray,
)

@Entity(
    tableName = "gap",
    primaryKeys = ["tripId", "segment", "batch", "position"],
    foreignKeys = [
        ForeignKey(
            entity = CheckpointEntity::class,
            parentColumns = ["tripId", "segment", "batch"],
            childColumns = ["tripId", "segment", "batch"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class GapEntity(
    val tripId: String,
    val segment: Long,
    val batch: Long,
    val position: Int,
    val source: String,
    val fromNanos: Long,
    val untilNanos: Long?,
    val reason: String,
    val dropped: Long?,
    val uncertain: Boolean,
)

@Entity(
    tableName = "event_delta",
    primaryKeys = ["tripId", "segment", "batch", "position"],
    foreignKeys = [
        ForeignKey(
            entity = CheckpointEntity::class,
            parentColumns = ["tripId", "segment", "batch"],
            childColumns = ["tripId", "segment", "batch"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class EventEntity(
    val tripId: String,
    val segment: Long,
    val batch: Long,
    val position: Int,
    val evidence: ByteArray,
)

@Entity(
    tableName = "event_feedback",
    foreignKeys = [
        ForeignKey(entity = TripEntity::class, parentColumns = ["tripId"], childColumns = ["tripId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [androidx.room.Index("tripId", "eventKey")],
)
data class EventFeedbackEntity(
    @PrimaryKey(autoGenerate = true) val ordinal: Long = 0,
    val tripId: String,
    val eventKey: String,
    val kind: String?,
    val utcMillis: Long,
)

data class FiguresColumns(
    val anticipation: Double?,
    val unassessedReason: String?,
    val included: Int,
    val excluded: Int,
    val suppressed: Int,
    val raw: Int,
)

@Entity(
    tableName = "score_revision",
    primaryKeys = ["tripId", "revision"],
    foreignKeys = [
        ForeignKey(entity = TripEntity::class, parentColumns = ["tripId"], childColumns = ["tripId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [androidx.room.Index("tripId", "commandId", unique = true)],
)
data class ScoreRevisionEntity(
    val tripId: String,
    val revision: Int,
    val supersedes: Int?,
    val commandId: String,
    val eventKey: String,
    val choice: String?,
    val utcMillis: Long,
    val rules: String,
    @androidx.room.Embedded(prefix = "before_") val before: FiguresColumns,
    @androidx.room.Embedded(prefix = "after_") val after: FiguresColumns,
)
