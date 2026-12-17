package ro.drivingcoach.data.storage

import org.json.JSONObject

class StoragePolicy private constructor(
    val retentionMillis: Long,
    val rawBudget: Long,
    val reserve: Long,
    val capacity: Int,
    val checkpointMillis: Long,
) {
    fun withRetentionDays(days: Int): StoragePolicy {
        require(days in 1..365)
        return StoragePolicy(days * 86400000L, rawBudget, reserve, capacity, checkpointMillis)
    }

    companion object {
        fun parse(json: String): StoragePolicy {
            val data = JSONObject(json)

            fun number(
                key: String,
                range: IntRange,
            ): Int = (data.get(key) as Int).also { require(it in range) }
            require(data.length() == 6 && number("version", 1..1) == 1)
            return StoragePolicy(
                number("retentionDays", 1..365) * 86400000L,
                number("rawBudgetMiB", 1..4096) * 1048576L,
                number("reserveMiB", 128..4096) * 1048576L,
                number("queueCapacity", 1..1024),
                number("checkpointMillis", 1000..5000).toLong(),
            )
        }
    }
}
