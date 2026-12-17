package ro.drivingcoach.data.storage

import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.FusionSummary
import ro.drivingcoach.core.domain.GapReason
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.SessionClock
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripRevisions
import ro.drivingcoach.core.domain.TripStore

// A sealed batch stays available for an identical retry until Room acknowledges commit.
// Producers only take the short queue monitor, never the suspending writer mutex.
class CheckpointWriter(
    private val db: CoachDatabase,
    private val policy: StoragePolicy,
    private val clock: SessionClock,
    private val revisions: TripRevisions,
    private val expectedSelectionRevision: Long? = null,
    private val distanceMaxGapNanos: Long? = null,
    private val resume: Boolean = false,
    private val availableBytes: () -> Long,
) : TripStore {
    override val checkpointIntervalMillis = policy.checkpointMillis

    private val dao = db.trips()
    private val writer = Mutex()
    private val monitor = Any()
    private var accepting: String? = null
    private var queue = Buffer()
    private var pending: Buffer? = null
    private var fusion: FusionSummary? = null
    private var previous: CheckpointEntity? = null
    private var usedBytes = 0L
    private var activeSegment = 1L
    private var lastSpeed: Observation? = null

    private class Buffer {
        val observations = mutableListOf<Observation>()
        val events = mutableListOf<DrivingEvent>()
        var overflow = 0L
        var firstLoss = 0L
        var lastLoss = 0L
        var at = 0L
    }

    override suspend fun open(
        tripId: String,
        vehicleId: String,
        adapterId: String,
    ) = writer.withLock {
        check(accepting == null)
        val utc = clock.utc().toEpochMilli()
        db.expire(utc, policy)
        val start =
            db.withTransaction {
                check(dao.interrupted().none { it.outcome == null })
                usedBytes = dao.rawBytes()
                check(availableBytes() > policy.reserve && usedBytes < policy.rawBudget)
                val selection = checkNotNull(db.garage().selection())
                require(selection.vehicleId == vehicleId && selection.adapterId == adapterId)
                require(expectedSelectionRevision == null || selection.revision == expectedSelectionRevision)
                val car = checkNotNull(db.garage().vehicle(vehicleId))
                val segment =
                    if (resume) {
                        val prior = requireNotNull(dao.trip(tripId))
                        require(prior.outcome == TripOutcome.INTERRUPTED.name && !prior.expired && !prior.quarantined)
                        require(prior.vehicleId == vehicleId && prior.adapterId == adapterId && prior.driverId == selection.driverId)
                        require(prior.profileDigest == car.catalogDigest && prior.profileRevision == car.catalogRevision)
                        require(
                            prior.rules == revisions.rules &&
                                prior.decoder == revisions.decoder &&
                                prior.algorithm == revisions.algorithm,
                        )
                        val history = db.capabilities()
                        val old = requireNotNull(history.revision(dao.segment(tripId, prior.segment).capabilities))
                        val now = requireNotNull(history.revision(revisions.capabilities))
                        require(old.protocol == now.protocol && old.firmwareDigest == now.firmwareDigest)
                        val oldSpeed = history.signals(old.revision).single { it.signal == Signal.SPEED.name }
                        val newSpeed = history.signals(now.revision).single { it.signal == Signal.SPEED.name }
                        require(oldSpeed.responders.isNotBlank() && oldSpeed.responders == newSpeed.responders)
                        Math.addExact(prior.segment, 1).also {
                            dao.update(prior.copy(segment = it, cursor = 0, outcome = null, closedUtc = null))
                        }
                    } else {
                        dao.insert(
                            TripEntity(
                                tripId,
                                vehicleId,
                                selection.driverId,
                                adapterId,
                                selection.revision,
                                car.catalogRevision,
                                car.catalogDigest,
                                revisions.rules,
                                revisions.decoder,
                                revisions.algorithm,
                                1,
                            ),
                        )
                        1L
                    }
                val origin = clock.elapsed()
                dao.insert(SegmentEntity(tripId, segment, origin.nanos, utc, revisions.capabilities, revisions.calibration))
                activeSegment = segment
                origin
            }
        previous = null
        lastSpeed = null
        pending = null
        synchronized(monitor) {
            queue = Buffer()
            if (resume) queue.observations.add(Observation("obd", Telemetry.Gap(start, GapReason.DISCONNECTED, 0)))
            accepting = tripId
        }
    }

    override fun append(
        tripId: String,
        observation: Observation,
        events: List<DrivingEvent>,
    ) {
        synchronized(monitor) {
            check(accepting == tripId)
            if (queue.observations.size >= policy.capacity || queue.events.size + events.size > policy.capacity || queue.overflow > 0) {
                val tick = observation.telemetry.at.nanos
                queue.firstLoss = if (queue.overflow == 0L) tick else minOf(queue.firstLoss, tick)
                queue.lastLoss = maxOf(tick, queue.lastLoss)
                val lostRecords = (observation.telemetry as? Telemetry.Gap)?.dropped?.coerceAtLeast(1L) ?: 1L
                queue.overflow = Math.addExact(queue.overflow, lostRecords)
            } else {
                queue.observations.add(observation)
                queue.events.addAll(events)
            }
        }
    }

    override fun appendClosingEvents(
        tripId: String,
        events: List<DrivingEvent>,
    ) {
        synchronized(monitor) {
            check(accepting == tripId)
            val remaining = policy.capacity - queue.events.size
            if (queue.overflow == 0L && events.size <= remaining) queue.events.addAll(events)
        }
    }

    override suspend fun checkpoint(
        tripId: String,
        at: Tick,
    ) = writer.withLock {
        check(accepting == tripId)
        flush(tripId, at)
    }

    override suspend fun startReconnectedSegment(
        tripId: String,
        capabilityRevision: String,
        at: Tick,
    ) = writer.withLock {
        check(accepting == tripId)
        flush(tripId, at)
        val next =
            db.withTransaction {
                val trip = requireNotNull(dao.trip(tripId))
                require(trip.segment == activeSegment && trip.outcome == null && !trip.quarantined)
                val selection = requireNotNull(db.garage().selection())
                val capability = requireNotNull(db.capabilities().revision(capabilityRevision))
                val current = requireNotNull(db.garage().vehicle(trip.vehicleId))
                require(
                    selection.vehicleId == trip.vehicleId &&
                        selection.adapterId == trip.adapterId &&
                        selection.driverId == trip.driverId,
                )
                require(expectedSelectionRevision == null || expectedSelectionRevision == selection.revision)
                require(capability.vehicleId == trip.vehicleId && capability.adapterId == trip.adapterId)
                require(capability.selectionRevision == selection.revision && capability.profileDigest == current.catalogDigest)
                require(capability.profileDigest == trip.profileDigest && capability.profileRevision == trip.profileRevision)
                val segment = Math.addExact(activeSegment, 1)
                dao.insert(SegmentEntity(tripId, segment, at.nanos, clock.utc().toEpochMilli(), capabilityRevision, revisions.calibration))
                dao.update(trip.copy(segment = segment, cursor = 0))
                segment
            }
        activeSegment = next
        previous = null
        lastSpeed = null
    }

    private suspend fun flush(
        id: String,
        at: Tick,
    ) {
        pending?.let { commit(id, it) }
        val buffer =
            synchronized(monitor) {
                if (queue.observations.isEmpty() && queue.events.isEmpty() && queue.overflow == 0L && previous?.atNanos == at.nanos) return
                queue.also {
                    queue = Buffer()
                    it.at = at.nanos
                    if (it.overflow > 0L) {
                        it.observations += Observation("journal", Telemetry.Gap(Tick(it.firstLoss), GapReason.QUEUE_FULL, it.overflow))
                    }
                    pending = it
                }
            }
        commit(id, buffer)
    }

    private suspend fun commit(
        id: String,
        buffer: Buffer,
    ) {
        val prior = previous
        val batch = (prior?.batch ?: 0L) + 1
        val first = prior?.nextSequence ?: 0L
        val rows = buffer.observations
        val chunk = ChunkEntity(id, activeSegment, batch, ChunkCodec.VERSION, ChunkCodec.encode(rows))
        val events = buffer.events.mapIndexed { i, event -> EventEntity(id, activeSegment, batch, i, ChunkCodec.evidence(event)) }
        val gaps =
            rows.mapIndexedNotNull { i, row ->
                val gap = row.telemetry as? Telemetry.Gap ?: return@mapIndexedNotNull null
                val end = if (buffer.overflow > 0 && i == rows.lastIndex) buffer.lastLoss else null
                GapEntity(id, activeSegment, batch, i, row.source, gap.at.nanos, end, gap.reason.name, gap.dropped, true)
            }
        val samples = rows.mapNotNull { it.telemetry as? Telemetry.Sample }
        val measured = samples.count { it.reading is Reading.Measured }
        val cursor =
            CheckpointEntity(
                id,
                activeSegment,
                batch,
                buffer.at,
                first,
                first + rows.size,
                (prior?.measured ?: 0) + measured,
                (prior?.missing ?: 0) + samples.size - measured,
                gaps.fold(prior?.dropped ?: 0L) { total, gap -> Math.addExact(total, checkNotNull(gap.dropped)) },
                (prior?.eventCount ?: 0) + events.size,
                byteArrayOf(),
            )
        var tail = lastSpeed
        var distanceDelta: Double? = null
        var eligibleDistance = 0.0
        var eligibleTime = 0L
        if (distanceMaxGapNanos != null) {
            for (row in rows) {
                val item = row.telemetry
                if (item is Telemetry.Gap && row.source in setOf("obd", "journal")) {
                    tail = null
                } else if (item is Telemetry.Sample && item.signal == Signal.SPEED && item.origin == Origin.STANDARD_OBD) {
                    val speed = (item.reading as? Reading.Measured)?.value
                    val previousSample = tail?.telemetry as? Telemetry.Sample
                    val previousSpeed = (previousSample?.reading as? Reading.Measured)?.value
                    if (speed != null && previousSpeed != null) {
                        val span = item.at.nanos - previousSample.at.nanos
                        if (span in 1..distanceMaxGapNanos) {
                            val meters = (speed + previousSpeed) * span / 7.2e9
                            distanceDelta = (distanceDelta ?: 0.0) + meters
                            if (meters > 0 && tail?.quality == "analysis-eligible" && row.quality == "analysis-eligible") {
                                eligibleDistance += meters
                                eligibleTime += span
                            }
                        }
                    }
                    tail = row.takeIf { speed != null }
                }
            }
        }
        val sealed = cursor.copy(checksum = ChunkCodec.checksum(cursor, chunk, gaps, events))
        db.withTransaction {
            val trip = checkNotNull(dao.trip(id))
            check(trip.outcome == null && trip.segment == sealed.segment)
            if (trip.cursor == batch) {
                check(dao.checkpoint(id, activeSegment, batch)?.checksum.contentEquals(sealed.checksum))
                return@withTransaction
            }
            check(trip.cursor == batch - 1 && buffer.at >= (prior?.atNanos ?: dao.segment(id, activeSegment).origin))
            check(chunk.payload.size <= 524288 && usedBytes + chunk.payload.size <= policy.rawBudget)
            check(availableBytes() >= policy.reserve + chunk.payload.size + events.sumOf { it.evidence.size } + gaps.size * 256L + 65536)
            dao.insert(sealed)
            dao.insert(chunk)
            dao.gaps(gaps)
            dao.events(events)
            val distance = distanceDelta?.let { (trip.distanceMeters ?: 0.0) + it } ?: trip.distanceMeters
            val eligibleMeters =
                if (eligibleTime >
                    0
                ) {
                    (trip.eligibleDistanceMeters ?: 0.0) + eligibleDistance
                } else {
                    trip.eligibleDistanceMeters
                }
            val eligibleNanos = if (eligibleTime > 0) (trip.eligibleMovingNanos ?: 0L) + eligibleTime else trip.eligibleMovingNanos
            dao.update(
                trip.copy(
                    cursor = batch,
                    distanceMeters = distance,
                    distanceSource = if (distance == null) null else "obd",
                    eligibleDistanceMeters = eligibleMeters,
                    eligibleMovingNanos = eligibleNanos,
                ),
            )
        }
        usedBytes += chunk.payload.size
        lastSpeed = tail
        previous = sealed
        pending = null
    }

    override suspend fun recordFusion(
        tripId: String,
        summary: FusionSummary,
    ) {
        synchronized(monitor) {
            check(accepting == tripId)
            fusion = summary
        }
    }

    override suspend fun finish(
        tripId: String,
        outcome: TripOutcome,
    ) = writer.withLock {
        synchronized(monitor) {
            check(accepting == tripId)
            accepting = null
        }
        val now = clock.utc().toEpochMilli()
        var terminal = TripOutcome.INTERRUPTED
        try {
            flush(tripId, clock.elapsed())
            terminal = outcome
        } finally {
            db.withTransaction {
                val trip = checkNotNull(dao.trip(tripId))
                val shadow = synchronized(monitor) { fusion.also { fusion = null } }
                dao.update(
                    trip.copy(
                        outcome = terminal.name,
                        closedUtc = now,
                        // A resumed trip keeps what earlier segments measured.
                        fusedDistanceMeters =
                            shadow?.let { (trip.fusedDistanceMeters ?: 0.0) + it.distanceMeters } ?: trip.fusedDistanceMeters,
                        fusedObservedNanos = shadow?.let { (trip.fusedObservedNanos ?: 0L) + it.observedNanos } ?: trip.fusedObservedNanos,
                        fusedUnknownNanos = shadow?.let { (trip.fusedUnknownNanos ?: 0L) + it.unknownNanos } ?: trip.fusedUnknownNanos,
                    ),
                )
            }
        }
        db.expire(now, policy)
    }
}

suspend fun CoachDatabase.expire(
    now: Long,
    policy: StoragePolicy,
) {
    val cutoff = now - policy.retentionMillis
    withTransaction {
        trips().deleteExpired(cutoff)
        trips().markExpired(cutoff)
    }
}
