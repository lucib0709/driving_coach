package ro.drivingcoach.data.storage

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.withTransaction
import ro.drivingcoach.core.domain.CapabilityHistory
import ro.drivingcoach.core.domain.CapabilityReport
import ro.drivingcoach.core.domain.CapabilityReportSignal
import ro.drivingcoach.core.domain.GarageSelection
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.LinkException
import ro.drivingcoach.core.domain.LinkFailure
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.SetupFrame
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.VehicleInstance

// Append-only metadata. No measured values, device routes, VINs or raw firmware strings.
@Entity(tableName = "capability_revision", indices = [Index("revision", unique = true), Index("vehicleId", "ordinal")])
data class CapabilityEntity(
    @PrimaryKey(autoGenerate = true) val ordinal: Long = 0,
    val revision: String,
    val previous: String?,
    val vehicleId: String,
    val adapterId: String,
    val selectionRevision: Long,
    val profileRevision: Int,
    val profileDigest: String,
    val protocol: String?,
    val firmwareDigest: String?,
    val decoder: String,
    val utcMillis: Long,
    val elapsedNanos: Long,
    val throughputHz: Double?,
    val invalidated: Boolean,
)

@Entity(
    tableName = "capability_signal",
    primaryKeys = ["revision", "signal"],
    foreignKeys = [
        ForeignKey(
            entity = CapabilityEntity::class,
            parentColumns = ["revision"],
            childColumns = ["revision"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class CapabilitySignalEntity(
    val revision: String,
    val signal: String,
    val responders: String,
    val status: String,
    val previousStatus: String?,
    val changed: Boolean,
    val lastValidNanos: Long?,
    val freshnessNanos: Long,
    val latencyNanos: Long?,
    val hz: Double?,
    val minimumHz: Double,
)

@Dao
interface CapabilityDao {
    @Query("SELECT * FROM capability_revision WHERE vehicleId = :vehicle ORDER BY ordinal DESC LIMIT 1")
    suspend fun latest(vehicle: String): CapabilityEntity?

    @Query("SELECT * FROM capability_revision WHERE revision = :revision")
    suspend fun revision(revision: String): CapabilityEntity?

    @Query("SELECT * FROM capability_signal WHERE revision = :revision ORDER BY signal")
    suspend fun signals(revision: String): List<CapabilitySignalEntity>

    @Query("SELECT * FROM capability_signal WHERE revision = :revision AND changed = 1 ORDER BY signal")
    suspend fun changes(revision: String): List<CapabilitySignalEntity>

    @Query("DELETE FROM capability_revision WHERE vehicleId = :vehicle")
    suspend fun deleteForVehicle(vehicle: String)

    @Insert suspend fun insert(revision: CapabilityEntity)

    @Insert suspend fun insert(signals: List<CapabilitySignalEntity>)
}

class RoomCapabilityHistory(
    private val db: CoachDatabase,
) : CapabilityHistory {
    suspend fun report(vehicle: InstanceId): CapabilityReport? =
        db.withTransaction {
            val current = db.garage().vehicle(vehicle.value) ?: return@withTransaction null
            val dao = db.capabilities()
            val entry =
                dao.latest(vehicle.value)?.takeIf {
                    it.profileDigest == current.catalogDigest && it.profileRevision == current.catalogRevision
                } ?: return@withTransaction null
            CapabilityReport(
                entry.utcMillis,
                entry.protocol,
                entry.throughputHz,
                dao.signals(entry.revision).mapNotNull { row ->
                    val signal = Signal.entries.firstOrNull { it.name == row.signal } ?: return@mapNotNull null
                    CapabilityReportSignal(
                        signal,
                        MissingReason.entries.firstOrNull { it.name == row.status },
                        row.status == "USABLE",
                        row.hz,
                        row.latencyNanos,
                    )
                },
            )
        }

    override suspend fun record(
        selection: GarageSelection,
        vehicle: VehicleInstance,
        frame: SetupFrame,
        utcMillis: Long,
    ) {
        val snapshot = frame.snapshot
        require(snapshot.origin == Origin.STANDARD_OBD)
        val adapter = requireNotNull(selection.adapterId)
        val at = requireNotNull(snapshot.observedAt)
        val decoder = requireNotNull(snapshot.decoder)
        val vehicleId = vehicle.id.value
        db.withTransaction {
            val current = db.garage().vehicle(vehicleId)
            if (selection.vehicleId != vehicle.id ||
                db.garage().selection()?.toDomain() != selection ||
                current?.catalogDigest != vehicle.catalogDigest ||
                current.catalogRevision != vehicle.catalogRevision
            ) {
                throw LinkException(LinkFailure.SELECTION)
            }
            val dao = db.capabilities()
            val old = dao.latest(vehicleId)
            val prior = old?.let { dao.signals(it.revision).associateBy { row -> row.signal } }.orEmpty()
            val invalidated =
                old == null ||
                    old.adapterId != adapter ||
                    old.profileDigest != vehicle.catalogDigest ||
                    old.profileRevision != vehicle.catalogRevision ||
                    old.protocol != frame.protocol ||
                    old.firmwareDigest != snapshot.firmwareDigest ||
                    old.decoder != decoder ||
                    snapshot.evidence.any { (signal, item) -> prior[signal.name]?.responders != item.responders.sorted().joinToString(",") }
            val rows =
                snapshot.evidence.map { (signal, item) ->
                    val status = item.reason?.name ?: if (item.usable(at)) "USABLE" else "LOW_RATE"
                    val previous = prior[signal.name]
                    val sources = item.responders.sorted().joinToString(",")
                    val changed = invalidated || previous?.status != status || previous.responders != sources
                    CapabilitySignalEntity(
                        snapshot.revision,
                        signal.name,
                        sources,
                        status,
                        previous?.status,
                        changed,
                        item.lastValid?.nanos,
                        item.freshnessNanos,
                        item.latencyNanos,
                        item.hz,
                        item.minimumHz,
                    )
                }
            dao.insert(
                CapabilityEntity(
                    revision = snapshot.revision,
                    previous = old?.revision,
                    vehicleId = vehicleId,
                    adapterId = adapter,
                    selectionRevision = selection.revision,
                    profileRevision = vehicle.catalogRevision,
                    profileDigest = vehicle.catalogDigest,
                    protocol = frame.protocol,
                    firmwareDigest = snapshot.firmwareDigest,
                    decoder = decoder,
                    utcMillis = utcMillis,
                    elapsedNanos = at.nanos,
                    throughputHz = snapshot.throughputHz,
                    invalidated = invalidated,
                ),
            )
            dao.insert(rows)
        }
    }
}
