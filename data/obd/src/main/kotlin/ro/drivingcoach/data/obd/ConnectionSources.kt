package ro.drivingcoach.data.obd

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONObject
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.PollObserver
import ro.drivingcoach.core.domain.SetupFrame
import ro.drivingcoach.core.domain.SetupSource
import ro.drivingcoach.core.domain.SetupTarget
import ro.drivingcoach.core.domain.StandardRead

class ConnectionSources(
    private val context: Context,
    private val arbiter: SessionArbiter,
) {
    val directory = ClassicDirectory(context)

    @Volatile
    var observer: PollObserver? = null

    private fun config(file: String) =
        context.assets
            .open("config/$file-v1.json")
            .bufferedReader()
            .use { JSONObject(it.readText()) }

    private fun policy(): LinkPolicy {
        val timing = config("connection")
        val plan = config("polling")
        require(timing.getInt("version") == 1 && plan.getString("version") == "0.2.0")

        fun duration(key: String) = timing.getLong(key).also { require(it in 50..30000) }
        require(duration("idleMillis") <= 250)
        val signals = plan.getJSONArray("signals")
        val entries =
            List(signals.length()) {
                val row = signals.getJSONObject(it)
                val pid = row.getString("pid")
                val read = checkNotNull(StandardRead.parse(pid.take(2), pid.drop(2)))
                require(StandardSignals.signalOf(read)?.name == row.getString("signal"))
                PollEntry(
                    read,
                    row.getLong("intervalMillis").also { value -> require(value in 250..60000) },
                    row.getInt("priority").also { value ->
                        require(
                            value in 1..100,
                        )
                    },
                )
            }
        require(entries.isNotEmpty() && entries.distinctBy { it.read }.size == entries.size)
        require(entries.map { it.read }.toSet() == StandardRead.entries.filter { it.signal != null }.toSet())
        val quality = config("analytics").getJSONObject("quality")
        return LinkPolicy(
            duration("connectMillis"),
            duration("firstReplyMillis"),
            duration("replyMillis"),
            duration("idleMillis"),
            entries,
            plan.getInt("failureLimit").also { require(it in 1..5) },
            plan.getInt("rateWindow").also { require(it in 2..32) },
            plan.getInt("staleIntervals").also { require(it in 1..4) },
            quality.getDouble("speedMinHz").also { require(it.isFinite() && it > 0) },
            (quality.getDouble("speedMaxGapSeconds") * 1e9).toLong().also { require(it > 0) },
        )
    }

    private fun liveSource() =
        ElmTelemetrySource(
            arbiter,
            policy(),
            directory::socket,
            { id, bytes -> IdentityVault(context).compare(id, bytes) },
            SystemClock::elapsedRealtimeNanos,
            verify = { id, bytes -> IdentityVault(context).compare(id, bytes, enroll = false) },
            observer = { observer },
        )

    // Local vehicle fingerprints. Forget one vehicle's, or keep only those of vehicles that still exist.
    fun forgetIdentity(vehicle: InstanceId) = IdentityVault(context).forget(vehicle)

    fun retainIdentities(vehicles: Set<InstanceId>) = IdentityVault(context).retainOnly(vehicles)

    suspend fun record(
        target: SetupTarget,
        block: suspend ((Boolean) -> Flow<SetupFrame>) -> Unit,
    ) = liveSource().record(target, block)

    fun source(demo: Boolean): SetupSource =
        object : SetupSource {
            override fun observe(target: SetupTarget) =
                flow {
                    val source =
                        if (demo) {
                            val fixture = config("synthetic-connection")
                            require(fixture.getString("origin") == "SYNTHETIC" && fixture.getInt("version") == 1)
                            val replies = fixture.getJSONArray("replies")
                            val socket = ReplaySocket(List(replies.length()) { replies.getString(it) })
                            ElmTelemetrySource(
                                SessionArbiter(),
                                policy(),
                                { socket },
                                { _, _ -> error("no identity") },
                                SystemClock::elapsedRealtimeNanos,
                                synthetic = true,
                            )
                        } else {
                            liveSource()
                        }
                    source.observe(target).collect { emit(it) }
                }.buffer(0).flowOn(Dispatchers.IO)
        }
}

internal class ReplaySocket(
    replies: List<String>,
) : ElmSocket {
    private val responses = ArrayDeque(replies)
    val finished: Boolean get() = responses.isEmpty()
    private val pending = ArrayDeque<Char>()

    override suspend fun open() = Unit

    override fun close() = pending.clear()

    override suspend fun next() = pending.removeFirstOrNull()?.code ?: -1

    override suspend fun write(frame: ByteArray) {
        check(pending.isEmpty())
        val response =
            when (frame.decodeToString().trim()) {
                "ATD", "ATH0" -> "OK"
                "ATDPN" -> "A3"
                "ATI" -> "SYNTHETIC"
                "0100", "010D" -> responses.removeFirst()
                else -> error("Unexpected replay request")
            }
        pending.addAll(("$response\r>").toList())
    }
}
