package ro.drivingcoach.core.application

import ro.drivingcoach.core.domain.SpeedTrace

// One drawn column: the lowest and highest reading in its time slice. Min and max are kept so peaks are never smoothed away.
data class ChartBucket(
    val fromNanos: Long,
    val toNanos: Long,
    val min: Double,
    val max: Double,
    val samples: Int,
)

// Runs are separated wherever continuity is unknown, so the chart can leave a visible blank instead of drawing a line across it.
data class ChartSeries(
    val runs: List<List<ChartBucket>>,
    val startNanos: Long,
    val endNanos: Long,
    val min: Double,
    val max: Double,
    val samples: Int,
    val gapCount: Int,
    val incomplete: Boolean,
) {
    val buckets: Int get() = runs.sumOf { it.size }
}

object EvidenceSeries {
    // A new run starts after a break, after a spacing wider than maxGapNanos, or after a time slice with no reading.
    // That last rule matters: with fewer readings than slices, joining neighbours would invent continuity.
    fun speed(
        trace: SpeedTrace,
        maxBuckets: Int,
        maxGapNanos: Long,
    ): ChartSeries? {
        require(maxBuckets in 2..2_000 && maxGapNanos > 0)
        val samples = trace.samples.sortedBy { it.atNanos }
        if (samples.isEmpty()) return null
        val start = samples.first().atNanos
        val end = samples.last().atNanos
        val span = (end - start).coerceAtLeast(1)
        // Strictly wider than span / maxBuckets, so the last reading (at exactly the span) still falls in the final column.
        val width = span / maxBuckets + 1
        val breaks = trace.breaks.sorted()
        var breakIndex = 0
        val runs = ArrayList<List<ChartBucket>>()
        var current = ArrayList<ChartBucket>()
        var gaps = 0
        var previous: Long? = null
        var slice = -1L
        var low = 0.0
        var high = 0.0
        var count = 0
        var from = 0L
        var to = 0L

        fun closeSlice() {
            if (count > 0) current += ChartBucket(from, to, low, high, count)
            count = 0
        }

        fun closeRun() {
            closeSlice()
            if (current.isNotEmpty()) runs += current
            current = ArrayList()
        }
        for (sample in samples) {
            var split = false
            val last = previous
            if (last != null) {
                if (sample.atNanos - last > maxGapNanos) split = true
                while (breakIndex < breaks.size && breaks[breakIndex] <= last) breakIndex++
                if (breakIndex < breaks.size && breaks[breakIndex] <= sample.atNanos) split = true
            }
            val index = (sample.atNanos - start) / width
            if (last != null && !split && index - slice > 1) split = true
            if (split) {
                closeRun()
                gaps++
                slice = -1
            }
            if (index != slice) {
                closeSlice()
                slice = index
                from = sample.atNanos
                low = sample.kmh
                high = sample.kmh
            }
            low = minOf(low, sample.kmh)
            high = maxOf(high, sample.kmh)
            to = sample.atNanos
            count++
            previous = sample.atNanos
        }
        closeRun()
        return ChartSeries(
            runs,
            start,
            end,
            samples.minOf { it.kmh },
            samples.maxOf { it.kmh },
            samples.size,
            gaps,
            trace.incomplete,
        )
    }
}
