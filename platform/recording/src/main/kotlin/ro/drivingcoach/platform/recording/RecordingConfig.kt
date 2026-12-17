package ro.drivingcoach.platform.recording

import org.json.JSONObject

// D04: a timed partial CPU lock is allowed only where physical check H4 shows a need, so it ships disabled.
data class WakePolicy(
    val enabled: Boolean,
    val timeoutMillis: Long,
    val renewAfterMillis: Long,
    val tickMillis: Long,
) {
    init {
        require(timeoutMillis in 10_000..120_000)
        require(renewAfterMillis in 5_000 until timeoutMillis)
        require(tickMillis in 1_000..15_000 && renewAfterMillis + tickMillis < timeoutMillis)
    }
}

data class RecordingConfig(
    val wake: WakePolicy,
    val heartbeatMaxAgeMillis: Long,
    val refreshMillis: Long,
) {
    init {
        require(heartbeatMaxAgeMillis in 5_000..60_000)
        require(refreshMillis in 1_000..30_000)
    }

    companion object {
        // Bundled and schema-validated at build time. Anything unexpected here is a packaging fault, so fail closed.
        fun parse(text: String): RecordingConfig {
            val root = JSONObject(text)
            require(root.getInt("version") == 1)
            val wake = root.getJSONObject("wake")
            return RecordingConfig(
                WakePolicy(
                    wake.getBoolean("enabled"),
                    wake.getLong("timeoutMillis"),
                    wake.getLong("renewAfterMillis"),
                    wake.getLong("tickMillis"),
                ),
                root.getLong("heartbeatMaxAgeMillis"),
                root.getLong("refreshMillis"),
            )
        }
    }
}
