package ro.drivingcoach

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ro.drivingcoach.core.domain.AnnotationResult
import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.GapReason
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.SessionClock
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripRevisions
import ro.drivingcoach.data.storage.AdapterEntity
import ro.drivingcoach.data.storage.CheckpointWriter
import ro.drivingcoach.data.storage.ChunkCodec
import ro.drivingcoach.data.storage.CoachDatabase
import ro.drivingcoach.data.storage.RecoveryReader
import ro.drivingcoach.data.storage.SelectionEntity
import ro.drivingcoach.data.storage.StoragePolicy
import ro.drivingcoach.data.storage.VehicleEntity
import java.time.Instant

// Synthetic fixtures only. Each test upgrades a populated file using the committed v1 schema.
class JournalTest : SessionClock {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val name = "synthetic-journal-${System.nanoTime()}.db"
    private lateinit var db: CoachDatabase
    private lateinit var writer: CheckpointWriter
    private val config =
        context.assets
            .open("config/storage-v1.json")
            .bufferedReader()
            .use { it.readText() }
    private val policy = StoragePolicy.parse(config)
    private var free = Long.MAX_VALUE
    private var nanos = 0L
    private var millis = 100L
    private val event = DrivingEvent("synthetic", EventType.E01, 0, 1, -3.0, 35.0, 25.0, false, 1)

    override fun elapsed() = Tick(nanos)

    override fun utc(): Instant = Instant.ofEpochMilli(millis)

    @Before
    fun migrateAndOpen() =
        runBlocking {
            val path = "ro.drivingcoach.data.storage.CoachDatabase/1.json"
            val schema =
                instrumentation.context.assets
                    .open(path)
                    .bufferedReader()
                    .use { JSONObject(it.readText()) }
            val tables = schema.getJSONObject("database").getJSONArray("entities")
            context.openOrCreateDatabase(name, 0, null).use { sql ->
                for (index in 0 until tables.length()) {
                    val table = tables.getJSONObject(index)

                    fun create(item: JSONObject) {
                        sql.execSQL(item.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName")))
                    }
                    create(table)
                    val indices = table.optJSONArray("indices") ?: continue
                    for (i in 0 until indices.length()) create(indices.getJSONObject(i))
                }
                sql.execSQL("INSERT INTO local_driver VALUES ('synthetic','Synthetic',1,NULL)")
                sql.version = 1
            }
            db = CoachDatabase.open(context, name)
            val garage = db.garage()
            assertEquals("synthetic", garage.drivers().single().driverId)
            garage.upsertVehicle(VehicleEntity("car", "generic-obd2", 7, "a".repeat(64), null, null, null, null, null))
            garage.upsertAdapter(AdapterEntity("adapter", "synthetic-private", null))
            garage.writeSelection(SelectionEntity(1, 3, "car", "synthetic", "adapter"))
            writer = CheckpointWriter(db, policy, this@JournalTest, TripRevisions("rules", "snapshot", "cal", "decoder", "algo")) { free }
            writer.open("trip", "car", "adapter")
        }

    @After
    fun cleanup() {
        if (::db.isInitialized) db.close()
        context.deleteDatabase(name)
    }

    private fun sample(reading: Reading = Reading.Measured(22.5)): Observation {
        val sent = elapsed()
        nanos += 10000000
        return Observation("replay", Telemetry.Sample(elapsed(), Signal.SPEED, Origin.SYNTHETIC, reading), sent, "ecu1", "valid")
    }

    private suspend fun relaunch() =
        run {
            db.close()
            db = CoachDatabase.open(context, name)
            RecoveryReader(db, policy) { millis }.recover()
        }

    @Test
    fun failedTransactionsRollBackAndRetryOnce() =
        runBlocking {
            val rows =
                listOf(
                    sample(),
                    sample(Reading.Missing(MissingReason.TIMEOUT)),
                    Observation("replay", Telemetry.Gap(elapsed(), GapReason.OUT_OF_ORDER, 2)),
                )
            writer.append("trip", rows.first(), listOf(event))
            rows.drop(1).forEach { writer.append("trip", it) }
            val dao = db.trips()
            val sql = db.openHelper.writableDatabase
            val stages =
                listOf(
                    "INSERT ON checkpoint",
                    "INSERT ON raw_chunk",
                    "INSERT ON gap",
                    "INSERT ON event_delta",
                    "UPDATE ON trip",
                )
            for (stage in stages) {
                sql.execSQL("CREATE TRIGGER abort_write AFTER $stage BEGIN SELECT RAISE(ABORT, 'synthetic'); END")
                assertTrue(runCatching { writer.checkpoint("trip", elapsed()) }.isFailure)
                sql.execSQL("DROP TRIGGER abort_write")
                assertEquals(0L, dao.trip("trip")!!.cursor)
                assertEquals(0L, dao.rawBytes())
            }
            repeat(2) { writer.checkpoint("trip", elapsed()) }
            val prefix = relaunch().single()
            assertFalse(prefix.quarantined)
            assertEquals(3L, prefix.nextSequence)
            val reopened = db.trips()
            assertEquals(rows, ChunkCodec.decode(reopened.chunk("trip", 1, 1)!!))
            val cursor = reopened.checkpoint("trip", 1, 1)!!
            assertEquals(listOf(1L, 1L, 2L, 1L), listOf(cursor.measured, cursor.missing, cursor.dropped, cursor.eventCount))
            val trip = reopened.trip("trip")!!
            assertEquals(1L, trip.cursor)
            assertEquals(7, trip.profileRevision)
            assertEquals("adapter", trip.adapterId)
            assertEquals("snapshot", reopened.segment("trip", 1).capabilities)
            assertNull(trip.distanceMeters)
        }

    @Test
    fun corruptMiddleHidesEntireSuffixAcrossRestarts() =
        runBlocking {
            repeat(3) {
                writer.append("trip", sample(), listOf(event))
                if (it > 0) writer.append("trip", Observation("replay", Telemetry.Gap(elapsed(), GapReason.OUT_OF_ORDER, 1)))
                writer.checkpoint("trip", elapsed())
            }
            db.openHelper.writableDatabase.execSQL("UPDATE raw_chunk SET payload=x'00' WHERE batch=2")
            val prefix = relaunch().single()
            assertTrue(prefix.quarantined)
            assertEquals(1L, prefix.nextSequence)
            assertNull(db.trips().chunk("trip", 1, 2))
            assertTrue(db.trips().events("trip", 1, 3).isEmpty())
            assertTrue(db.trips().gaps("trip", 1, 3).isEmpty())
            assertEquals(prefix, relaunch().single())
        }

    @Test
    fun overflowAndExpiryPreserveSummaryAndEventEvidence() =
        runBlocking {
            writer.append("trip", sample(), listOf(event))
            repeat(policy.capacity + 6) { writer.append("trip", sample()) }
            writer.finish("trip", TripOutcome.COMPLETED)
            val gap = db.trips().gaps("trip", 1, 1).single()
            assertEquals(7L, gap.dropped)
            assertEquals(nanos, gap.untilNanos)
            assertTrue(relaunch().isEmpty())
            assertTrue(db.trips().rawBytes() > 0)
            millis += policy.retentionMillis
            assertTrue(relaunch().isEmpty())
            assertEquals(0L, db.trips().rawBytes())
            assertEquals(policy.capacity.toLong(), db.trips().checkpoint("trip", 1, 1)!!.measured)
            assertEquals(1, db.trips().events("trip", 1, 1).size)
        }

    @Test
    fun eraseAllRemovesClosedTripsWithTheirEvidenceAndLeavesARecordingTripAlone() =
        runBlocking {
            writer.append("trip", sample(), listOf(event))
            writer.checkpoint("trip", elapsed())
            writer.finish("trip", TripOutcome.COMPLETED)
            writer.open("live", "car", "adapter")
            writer.append("live", sample(), listOf(event))
            assertTrue(db.trips().checkpoint("trip", 1, 1) != null)
            assertEquals(
                1,
                ro.drivingcoach.data.storage
                    .RoomTripHistory(db)
                    .deleteAll(),
            )
            assertNull(db.trips().trip("trip"))
            assertNull(db.trips().checkpoint("trip", 1, 1))
            assertTrue(db.trips().events("trip", 1, 1).isEmpty())
            assertEquals(0L, db.trips().rawBytes())
            assertTrue(db.trips().trip("live") != null)
            assertEquals(
                0,
                ro.drivingcoach.data.storage
                    .RoomTripHistory(db)
                    .deleteAll(),
            )
        }

    private val rescorer =
        ro.drivingcoach.core.domain.Rescorer { evidence, feedback ->
            // Stand-in for the pinned rules: each set-aside event lowers the figure by ten.
            ro.drivingcoach.core.domain.ScoreFigures(
                100.0 - 10.0 * feedback.size,
                null,
                evidence.rows.size - feedback.size,
                feedback.size,
                0,
                evidence.rows.size,
            )
        }

    @Test
    fun annotationsAppendLinkedRevisionsAndAreIdempotentAndGuardedAgainstStaleEdits() =
        runBlocking {
            writer.append("trip", sample(), listOf(event))
            writer.checkpoint("trip", elapsed())
            writer.finish("trip", TripOutcome.COMPLETED)
            val history =
                ro.drivingcoach.data.storage
                    .RoomTripHistory(db)
            val key =
                history
                    .details("trip")!!
                    .rows
                    .single()
                    .id
            val feedback = ro.drivingcoach.core.domain.EventFeedback.FALSE_POSITIVE
            assertEquals(0, history.details("trip")!!.revision)
            assertEquals(AnnotationResult.Applied(1), history.annotate("trip", key, feedback, 0, "c1", rescorer))
            // The same command again writes nothing, even though its expected revision is now stale.
            assertEquals(AnnotationResult.Duplicate(1), history.annotate("trip", key, feedback, 0, "c1", rescorer))
            assertEquals(AnnotationResult.Unchanged(1), history.annotate("trip", key, feedback, 1, "c2", rescorer))
            assertEquals(AnnotationResult.Conflict(1), history.annotate("trip", key, null, 0, "c3", rescorer))
            assertEquals(AnnotationResult.NotFound, history.annotate("trip", "9.9.9", feedback, 1, "c4", rescorer))
            assertEquals(AnnotationResult.Unavailable, history.annotate("trip", key, null, 1, "c5", { _, _ -> null }))
            assertEquals(AnnotationResult.Applied(2), history.annotate("trip", key, null, 1, "c6", rescorer))
            val revisions = history.revisions("trip")
            assertEquals(listOf(1, 2), revisions.map { it.revision })
            assertEquals(listOf(null, 1), revisions.map { it.supersedes })
            assertEquals(100.0, revisions[0].before.anticipation!!, 0.0)
            assertEquals(90.0, revisions[0].after.anticipation!!, 0.0)
            assertEquals(revisions[0].after, revisions[1].before)
            assertEquals(100.0, revisions[1].after.anticipation!!, 0.0)
            assertEquals(1, revisions[0].after.excluded)
            assertEquals(1, revisions[0].after.raw)
            assertNull(revisions[1].choice)
            assertTrue(history.details("trip")!!.feedback.isEmpty())
            assertEquals(2, history.details("trip")!!.revision)
            assertEquals(1, history.all().size)
            assertEquals(1, history.deleteAll())
            assertTrue(history.revisions("trip").isEmpty())
        }

    @Test
    fun aReviewAfterTheRawReadingsExpiredStillAppliesAndCanBeUndone() =
        runBlocking {
            writer.append("trip", sample(), listOf(event))
            writer.checkpoint("trip", elapsed())
            writer.finish("trip", TripOutcome.COMPLETED)
            assertTrue(relaunch().isEmpty())
            millis += policy.retentionMillis
            assertTrue(relaunch().isEmpty())
            assertEquals(0L, db.trips().rawBytes())
            val history =
                ro.drivingcoach.data.storage
                    .RoomTripHistory(db)
            val key =
                history
                    .details("trip")!!
                    .rows
                    .single()
                    .id
            val feedback = ro.drivingcoach.core.domain.EventFeedback.FALSE_POSITIVE
            // The event facts and the stored exposure outlive the raw readings, so the review can still rescore from them.
            assertEquals(AnnotationResult.Applied(1), history.annotate("trip", key, feedback, 0, "late-1", rescorer))
            assertEquals(AnnotationResult.Applied(2), history.annotate("trip", key, null, 1, "late-2", rescorer))
            val revisions = history.revisions("trip")
            assertEquals(listOf(1, 2), revisions.map { it.revision })
            assertEquals(revisions[0].before, revisions[1].after)
            assertEquals(1, db.trips().events("trip", 1, 1).size)
            assertEquals(0L, db.trips().rawBytes())
        }

    @Test
    fun simultaneousReviewsOfOneEventApplyExactlyOnceAndTheRestAreConflicts() =
        runBlocking {
            writer.append("trip", sample(), listOf(event))
            writer.checkpoint("trip", elapsed())
            writer.finish("trip", TripOutcome.COMPLETED)
            val history =
                ro.drivingcoach.data.storage
                    .RoomTripHistory(db)
            val key =
                history
                    .details("trip")!!
                    .rows
                    .single()
                    .id
            val feedback = ro.drivingcoach.core.domain.EventFeedback.FALSE_POSITIVE
            // Sixteen distinct commands all claim revision 0. Exactly one can win. The others see the new revision.
            val results =
                (1..16)
                    .map { n ->
                        async(
                            kotlinx.coroutines.Dispatchers.Default,
                        ) { history.annotate("trip", key, feedback, 0, "race-$n", rescorer) }
                    }.map { it.await() }
            assertEquals(1, results.count { it is AnnotationResult.Applied })
            assertEquals(15, results.count { it is AnnotationResult.Conflict || it is AnnotationResult.Unchanged })
            assertEquals(listOf(1), history.revisions("trip").map { it.revision })
            assertEquals(1, history.details("trip")!!.revision)
            // Retrying every command afterwards changes nothing: the winner is a duplicate and the losers stay refused.
            val again = (1..16).map { n -> history.annotate("trip", key, feedback, 1, "race-$n", rescorer) }
            assertTrue(again.all { it is AnnotationResult.Duplicate || it is AnnotationResult.Unchanged })
            assertEquals(listOf(1), history.revisions("trip").map { it.revision })
        }

    @Test
    fun speedTraceKeepsReadingsAndBreaksAndDisappearsWithTheRawData() =
        runBlocking {
            repeat(5) { writer.append("trip", sample()) }
            writer.append("trip", Observation("replay", Telemetry.Gap(elapsed(), GapReason.SENSOR_GAP, 0)))
            val gapAt = elapsed().nanos
            repeat(3) { writer.append("trip", sample(Reading.Measured(30.0 + it))) }
            writer.append("trip", sample(Reading.Missing(MissingReason.TIMEOUT)))
            writer.checkpoint("trip", elapsed())
            writer.finish("trip", TripOutcome.COMPLETED)
            val history =
                ro.drivingcoach.data.storage
                    .RoomTripHistory(db)
            val trace = history.speedTrace("trip")!!
            assertEquals(8, trace.samples.size)
            assertEquals(listOf(gapAt), trace.breaks)
            assertFalse(trace.incomplete)
            assertEquals(22.5, trace.samples.first().kmh, 0.0)
            assertEquals(32.0, trace.samples.last().kmh, 0.0)
            assertTrue(trace.samples.zipWithNext().all { (a, b) -> a.atNanos < b.atNanos })
            assertTrue(history.speedTrace("trip", maxSamples = 3)!!.incomplete)
            assertNull(history.speedTrace("missing"))
            millis += policy.retentionMillis
            relaunch()
            assertNull(
                ro.drivingcoach.data.storage
                    .RoomTripHistory(db)
                    .speedTrace("trip"),
            )
        }

    @Test
    fun sqliteFullCannotAdvanceCursor() =
        runBlocking {
            writer.append("trip", sample())
            writer.checkpoint("trip", elapsed())
            // max_page_count is connection-local. Pin the primary connection and allow
            // one page beyond the existing schema, less than the next multi-page BLOB.
            db.runInTransaction(
                Runnable {
                    val sql = db.openHelper.writableDatabase

                    fun pragma(expression: String): Long =
                        sql.query("PRAGMA $expression").use {
                            check(it.moveToFirst())
                            it.getLong(0)
                        }
                    val limit = pragma("page_count") + 1
                    assertEquals(limit, pragma("max_page_count=$limit"))
                    assertEquals(limit, pragma("max_page_count"))
                },
            )
            repeat(policy.capacity) { writer.append("trip", sample()) }
            assertTrue(runCatching { writer.checkpoint("trip", elapsed()) }.isFailure)
            assertEquals(1L, relaunch().single().nextSequence)
        }

    @Test
    fun reserveFailureLeavesOnlyLastDurablePrefix() =
        runBlocking {
            writer.append("trip", sample())
            writer.checkpoint("trip", elapsed())
            free = policy.reserve
            writer.append("trip", sample())
            assertTrue(runCatching { writer.finish("trip", TripOutcome.COMPLETED) }.isFailure)
            assertEquals("INTERRUPTED", db.trips().trip("trip")!!.outcome)
            assertEquals(1L, relaunch().single().nextSequence)
            assertNull(db.trips().trip("trip")!!.distanceMeters)
        }

    @Test
    fun minuteOfSyntheticReplayAt100HzFitsRealtimeAndBudget() =
        runBlocking {
            val started = System.nanoTime()
            repeat(15) {
                repeat(400) { writer.append("trip", sample()) }
                writer.checkpoint("trip", elapsed())
            }
            assertTrue(System.nanoTime() - started < nanos)
            assertTrue(db.trips().rawBytes() in 1..policy.rawBudget)
            assertEquals(6000L, relaunch().single().nextSequence)
        }
}
