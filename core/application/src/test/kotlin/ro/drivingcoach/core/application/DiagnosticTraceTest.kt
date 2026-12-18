package ro.drivingcoach.core.application

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.StandardRead

class DiagnosticTraceTest {
    private fun speed(
        at: Long,
        hex: String? = "410D32",
    ) = RawExchange(at, "01", "0D", hex, 40)

    @Test
    fun onlyAllowlistedRequestsAreKeptAndFreeTextNeverBecomesAFrame() {
        val buffer = TraceBuffer()
        buffer.record(speed(1_000))
        buffer.record(RawExchange(1_100, "09", "02", "490201574155", 30))
        buffer.record(RawExchange(1_200, "01", "0d", "410D32", 30))
        buffer.record(RawExchange(1_300, "AT", "Z", "OK", 10))
        assertEquals(1, buffer.snapshot().size)
        assertEquals(3L, buffer.dropped)
        assertEquals(50.0, buffer.snapshot().single().value!!, 0.0)
        assertEquals(0L, buffer.snapshot().single().relativeMillis)
    }

    @Test
    fun identifierCanariesNeverSurviveInAnyFrameOrExport() {
        val vin = "WVWZZZ1KZAW123456"
        val hex = "4902" + vin.toByteArray().joinToString("") { "%02X".format(it) }
        val buffer = TraceBuffer()
        buffer.record(speed(0))
        buffer.record(RawExchange(10, "01", "0D", hex, 30))
        buffer.record(RawExchange(20, "01", "0C", hex, 30))
        buffer.record(RawExchange(30, "03", null, hex, 30))
        val frames = buffer.snapshot()
        val export = DraftExporter.json(frames) + DraftExporter.csv(frames)
        assertFalse(vin in export)
        assertFalse(hex in export)
        assertEquals(listOf(true, false, false, false), frames.map { it.replayable })
        assertTrue(frames.drop(1).all { it.value == null && it.status == TraceStatus.MALFORMED })
    }

    @Test
    fun noDataAndTimeoutKeepStatusAndTimingOnly() {
        val buffer = TraceBuffer()
        buffer.record(RawExchange(0, "01", "0D", "", 20))
        buffer.record(RawExchange(500, "01", "0D", null, 5_000, timedOut = true))
        assertEquals(listOf(TraceStatus.NO_DATA, TraceStatus.TIMEOUT), buffer.snapshot().map { it.status })
        assertTrue(buffer.snapshot().all { it.value == null })
    }

    @Test
    fun theBufferIsBoundedPausableAndExpiring() {
        val buffer = TraceBuffer(maxFrames = 3, maxAgeMillis = 10_000)
        repeat(5) { buffer.record(speed(it * 1_000L)) }
        assertEquals(3, buffer.snapshot().size)
        buffer.pause()
        buffer.record(speed(9_000))
        assertEquals(3, buffer.snapshot().size)
        buffer.resume()
        buffer.record(speed(20_000))
        assertEquals(listOf(20_000L), buffer.snapshot().map { it.relativeMillis })
        buffer.clear()
        assertTrue(buffer.snapshot().isEmpty())
    }

    @Test
    fun twoReplaysAgreeAndMarkUnreplayableFrames() {
        val buffer = TraceBuffer()
        buffer.record(speed(0))
        buffer.record(RawExchange(100, "01", "0D", "41", 30))
        val first = TraceReplay.replay(buffer.snapshot())
        assertEquals(first, TraceReplay.replay(buffer.snapshot().reversed()))
        assertEquals(listOf(true, false), first.map { it.reconstructible })
        assertEquals(StandardRead.VEHICLE_SPEED, first.first().request)
    }

    @Test
    fun exportsAreVersionedUnverifiedAndTamperEvident() {
        val buffer = TraceBuffer()
        buffer.record(speed(0))
        val json = DraftExporter.json(buffer.snapshot())
        assertTrue(""""verified":false""" in json && """"version":2""" in json)
        assertTrue(DraftExporter.intact(json))
        assertFalse(DraftExporter.intact(json.replace("\"value\":50.0", "\"value\":51.0")))
        assertFalse(DraftExporter.intact(json.replace("\"verified\":false", "\"verified\":true")))
        assertFalse(DraftExporter.intact("{}"))
    }

    @Test
    fun csvCellsCannotBeReadAsFormulasAndFileNamesCannotEscape() {
        assertEquals("'=SUM(A1)", DraftExporter.cell("=SUM(A1)"))
        assertEquals("'@x", DraftExporter.cell("@x"))
        assertEquals("\"a,\"\"b\"", DraftExporter.cell("a,\"b"))
        assertEquals("trace-1.csv", DraftExporter.safeFileName("trace-1.csv"))
        for (bad in listOf("../x.csv", "a/b.csv", "..", ".hidden", "", "x".repeat(65), "tracé.csv", "a b.csv")) {
            assertNull(bad, DraftExporter.safeFileName(bad))
        }
    }

    @Test
    fun passivePollsKeepOnlySpeedValuesAndMapMissingReadingsToStatuses() {
        val buffer = TraceBuffer()
        val observer = buffer.observer()
        observer.polled(StandardRead.VEHICLE_SPEED, Reading.Measured(42.0), 5_000, 30)
        observer.polled(StandardRead.ENGINE_RPM, Reading.Measured(2_150.0), 5_100, 30)
        observer.polled(StandardRead.VEHICLE_SPEED, Reading.Missing(MissingReason.TIMEOUT), 5_200, 900)
        observer.polled(StandardRead.VEHICLE_SPEED, Reading.Missing(MissingReason.TEMPORARY), 5_300, 20)
        observer.polled(StandardRead.VEHICLE_SPEED, Reading.Missing(MissingReason.INVALID), 5_400, 20)
        observer.polled(StandardRead.SUPPORTED_01_20, Reading.Measured(1.0), 5_500, 20)
        val frames = buffer.snapshot()
        assertEquals(5, frames.size)
        assertEquals(42.0, frames[0].value!!, 0.0)
        assertNull(frames[1].value)
        assertFalse(frames[1].replayable)
        assertEquals(
            listOf(TraceStatus.OK, TraceStatus.OK, TraceStatus.TIMEOUT, TraceStatus.NO_DATA, TraceStatus.MALFORMED),
            frames.map { it.status },
        )
        assertEquals(0L, frames[0].relativeMillis)
        assertEquals(400L, frames[4].relativeMillis)
        buffer.pause()
        observer.polled(StandardRead.VEHICLE_SPEED, Reading.Measured(50.0), 6_000, 30)
        assertEquals(5, buffer.snapshot().size)
    }

    @Test
    fun labelsAreFixedAndCoveredByTheDigestAndDraftsParseBackExactly() {
        val buffer = TraceBuffer()
        listOf(10.0, 20.0, 30.0).forEachIndexed { i, v ->
            buffer.recordPoll(
                StandardRead.VEHICLE_SPEED,
                Reading.Measured(v),
                1_000L + i * 500,
                25,
            )
        }
        buffer.recordPoll(StandardRead.ENGINE_RPM, Reading.Measured(900.0), 2_100, 25)
        buffer.recordPoll(StandardRead.VEHICLE_SPEED, Reading.Missing(MissingReason.TIMEOUT), 2_500, 900)
        val frames = buffer.snapshot()
        val json = DraftExporter.json(frames, DraftLabel.ROAD_DRIVE)
        assertTrue(DraftExporter.intact(json))
        assertEquals(DraftLabel.ROAD_DRIVE, DraftExporter.label(json))
        assertNull(DraftExporter.label(DraftExporter.json(frames)))
        assertFalse(DraftExporter.intact(json.replace("ROAD_DRIVE", "PARKED")))
        assertEquals(frames, DraftExporter.parse(json))
        assertEquals(frames, DraftExporter.parse(DraftExporter.json(frames)))
        assertEquals(emptyList<TraceFrame>(), DraftExporter.parse(DraftExporter.json(emptyList())))
        val tampered = json.replace("\"t\":0", "\"t\":1")
        assertNull(DraftExporter.parse(tampered))
        assertNull(DraftExporter.parse("not json"))
    }

    @Test
    fun summaryCountsStatusesAndSpeedWithoutInventingValues() {
        val buffer = TraceBuffer()
        listOf(10.0, 20.0, 30.0).forEachIndexed { i, v ->
            buffer.recordPoll(
                StandardRead.VEHICLE_SPEED,
                Reading.Measured(v),
                1_000L + i * 500,
                25,
            )
        }
        buffer.recordPoll(StandardRead.ENGINE_RPM, Reading.Measured(900.0), 2_100, 25)
        buffer.recordPoll(StandardRead.VEHICLE_SPEED, Reading.Missing(MissingReason.TIMEOUT), 2_500, 900)
        val summary = DraftExporter.summary(buffer.snapshot())
        assertEquals(5, summary.frames)
        assertEquals(1_500L, summary.durationMillis)
        assertEquals(4, summary.ok)
        assertEquals(1, summary.timeouts)
        assertEquals(1, summary.notReplayable)
        assertEquals(10.0, summary.speedMin!!, 0.0)
        assertEquals(30.0, summary.speedMax!!, 0.0)
        assertEquals(20.0, summary.speedMean!!, 0.0)
        assertNull(DraftExporter.summary(emptyList()).speedMean)
    }
}
