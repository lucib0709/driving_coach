package ro.drivingcoach.core.application

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.SpeedSample
import ro.drivingcoach.core.domain.SpeedTrace

class EvidenceSeriesTest {
    private val second = 1_000_000_000L

    private fun trace(
        values: List<Pair<Long, Double>>,
        breaks: List<Long> = emptyList(),
        incomplete: Boolean = false,
    ) = SpeedTrace(values.map { SpeedSample(it.first * second, it.second) }, breaks.map { it * second }, incomplete)

    @Test
    fun emptyTracesGiveNoChart() {
        assertNull(EvidenceSeries.speed(trace(emptyList()), 100, 2 * second))
    }

    @Test
    fun downsamplingKeepsThePeakAndTheDipOfEverySlice() {
        // 1000 readings at 1 Hz with one spike and one dip, drawn into 50 columns.
        val values = (0L until 1000L).map { it to 50.0 }.toMutableList()
        values[333] = 333L to 120.0
        values[777] = 777L to 0.0
        val series = EvidenceSeries.speed(trace(values), 50, 2 * second)!!
        assertEquals(1, series.runs.size)
        assertTrue(series.buckets <= 50)
        assertEquals(120.0, series.runs.single().maxOf { it.max }, 0.0)
        assertEquals(0.0, series.runs.single().minOf { it.min }, 0.0)
        assertEquals(120.0, series.max, 0.0)
        assertEquals(0.0, series.min, 0.0)
        assertEquals(1000, series.samples)
        assertEquals(1000, series.runs.single().sumOf { it.samples })
        assertEquals(0, series.gapCount)
    }

    @Test
    fun aWideSpacingSplitsTheRunInsteadOfDrawingAcrossIt() {
        val values = (0L..9L).map { it to 40.0 } + (60L..69L).map { it to 60.0 }
        val series = EvidenceSeries.speed(trace(values), 70, 2 * second)!!
        assertEquals(2, series.runs.size)
        assertEquals(1, series.gapCount)
        assertEquals(40.0, series.runs[0].maxOf { it.max }, 0.0)
        assertEquals(60.0, series.runs[1].minOf { it.min }, 0.0)
    }

    @Test
    fun aReportedBreakSplitsEvenWhenTheReadingsAreClose() {
        val values = (0L..9L).map { it to 30.0 }
        val series = EvidenceSeries.speed(trace(values, breaks = listOf(5)), 10, 5 * second)!!
        assertEquals(2, series.runs.size)
        assertEquals(1, series.gapCount)
        assertEquals(5, series.runs[0].sumOf { it.samples })
        assertEquals(5, series.runs[1].sumOf { it.samples })
    }

    @Test
    fun aSliceWithNoReadingsLeavesABlankNotAnInventedLine() {
        // Readings at 0..1 s and 9..10 s with a tolerance wide enough to join them, drawn into 10 columns of 1 s.
        val values = listOf(0L to 10.0, 1L to 11.0, 9L to 20.0, 10L to 21.0)
        val series = EvidenceSeries.speed(trace(values), 10, 20 * second)!!
        assertEquals(2, series.runs.size)
    }

    @Test
    fun unsortedInputAndASingleReadingAreHandled() {
        val series = EvidenceSeries.speed(trace(listOf(5L to 10.0, 1L to 20.0, 3L to 15.0)), 10, 5 * second)!!
        assertEquals(1 * second, series.startNanos)
        assertEquals(5 * second, series.endNanos)
        assertEquals(10.0, series.min, 0.0)
        val one = EvidenceSeries.speed(trace(listOf(7L to 33.0)), 10, second)!!
        assertEquals(1, one.buckets)
        assertEquals(
            33.0,
            one.runs
                .single()
                .single()
                .max,
            0.0,
        )
    }

    @Test
    fun theIncompleteFlagIsCarriedThrough() {
        assertTrue(EvidenceSeries.speed(trace(listOf(1L to 1.0, 2L to 2.0), incomplete = true), 5, 5 * second)!!.incomplete)
    }

    @Test
    fun theColumnCountNeverExceedsTheRequestedBound() {
        val values = (0L until 5000L).map { it to (it % 90).toDouble() }
        for (bound in listOf(2, 7, 100, 640)) {
            val series = EvidenceSeries.speed(trace(values), bound, 3 * second)!!
            assertTrue("bound $bound gave ${series.buckets}", series.buckets <= bound)
            assertEquals(5000, series.runs.sumOf { run -> run.sumOf { it.samples } })
        }
    }
}
