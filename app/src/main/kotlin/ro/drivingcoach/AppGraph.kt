package ro.drivingcoach

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import ro.drivingcoach.core.analytics.FusionRules
import ro.drivingcoach.core.analytics.MountCalibration
import ro.drivingcoach.core.analytics.SpeedFusion
import ro.drivingcoach.core.analytics.StandardSpeedAnalysis
import ro.drivingcoach.core.application.ConnectVehicle
import ro.drivingcoach.core.application.DataEraser
import ro.drivingcoach.core.application.GarageService
import ro.drivingcoach.core.application.NamedSource
import ro.drivingcoach.core.application.PreparedSession
import ro.drivingcoach.core.application.ReconnectPolicy
import ro.drivingcoach.core.application.RecordingSessionCoordinator
import ro.drivingcoach.core.application.SessionAnalysis
import ro.drivingcoach.core.application.SessionLauncher
import ro.drivingcoach.core.application.TraceBuffer
import ro.drivingcoach.core.application.VehicleEraser
import ro.drivingcoach.core.designsystem.Appearance
import ro.drivingcoach.core.domain.GarageSelection
import ro.drivingcoach.core.domain.IdSource
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.InterruptedTrip
import ro.drivingcoach.core.domain.LaunchState
import ro.drivingcoach.core.domain.LinkException
import ro.drivingcoach.core.domain.LinkFailure
import ro.drivingcoach.core.domain.PollObserver
import ro.drivingcoach.core.domain.Powertrain
import ro.drivingcoach.core.domain.RecordingStatus
import ro.drivingcoach.core.domain.RuleSet
import ro.drivingcoach.core.domain.SessionClock
import ro.drivingcoach.core.domain.SetupTarget
import ro.drivingcoach.core.domain.TripRevisions
import ro.drivingcoach.data.obd.ConnectionSources
import ro.drivingcoach.data.obd.SessionArbiter
import ro.drivingcoach.data.obd.StandardDtcDecoder
import ro.drivingcoach.data.sensors.GnssSource
import ro.drivingcoach.data.sensors.PhoneMotion
import ro.drivingcoach.data.storage.CheckpointWriter
import ro.drivingcoach.data.storage.CoachDatabase
import ro.drivingcoach.data.storage.RecoveryReader
import ro.drivingcoach.data.storage.RoomCapabilityHistory
import ro.drivingcoach.data.storage.RoomGarageRepository
import ro.drivingcoach.data.storage.RoomTripHistory
import ro.drivingcoach.data.storage.StoragePolicy
import ro.drivingcoach.data.storage.expire
import ro.drivingcoach.data.vehiclecatalog.BundledCatalog
import ro.drivingcoach.data.vehiclecatalog.RuleDecoder
import ro.drivingcoach.platform.recording.ServiceControl
import ro.drivingcoach.platform.recording.SessionFactory
import java.util.UUID

enum class DiagnosticsReadiness { OFF, UNCALIBRATED, NO_PROBE_PATH }

class AppGraph(
    private val context: Context,
) {
    private val catalog =
        BundledCatalog {
            val names = requireNotNull(context.assets.list("vehicle-profiles"))
            names
                .filter { it.endsWith(".json") && !it.endsWith(".schema.json") }
                .associateWith { name ->
                    context.assets.open("vehicle-profiles/$name").use { it.readBytes() }
                }
        }

    private val database = CoachDatabase.open(context)

    val history = RoomTripHistory(database)

    fun rules() = context.assets.open("config/analytics-v1.json").use { RuleDecoder.decode(it.readBytes()) }

    suspend fun health(vehicle: InstanceId) = RoomCapabilityHistory(database).report(vehicle)

    private val repository = RoomGarageRepository(database)
    private val sources = ConnectionSources(context, arbiter)
    val traceFiles = TraceFiles(java.io.File(context.filesDir, "traces"))

    init {
        sources.observer =
            PollObserver { request, reading, at, latency ->
                if (capturing) sharedTrace.recordPoll(request, reading, at, latency)
            }
    }

    val garageService = GarageService(repository, catalog)
    val connection =
        ConnectVehicle(
            repository,
            catalog,
            repository,
            sources.directory,
            sources.source(false),
            sources.source(true),
            RoomCapabilityHistory(database),
        )

    private val defaultPolicy by lazy {
        context.assets
            .open("config/storage-v1.json")
            .bufferedReader()
            .use { StoragePolicy.parse(it.readText()) }
    }

    private val policy get() = defaultPolicy.withRetentionDays(retentionDays())

    suspend fun recoverJournal(): List<InterruptedTrip> =
        withContext(Dispatchers.IO) {
            startup.withLock {
                recovered ?: RecoveryReader(database, policy, System::currentTimeMillis).recover().also { recovered = it }
            }
        }

    suspend fun journal(
        clock: SessionClock,
        revisions: TripRevisions,
    ): CheckpointWriter {
        recoverJournal()
        return CheckpointWriter(database, policy, clock, revisions) { context.filesDir.usableSpace }
    }

    suspend fun resumable(selection: GarageSelection): String? {
        val vehicle = selection.vehicleId ?: return null
        val adapter = selection.adapterId ?: return null
        recoverJournal()
        return database.trips().resumable(vehicle.value, adapter, selection.driverId)
    }

    fun recording(
        selection: GarageSelection,
        resumeId: String? = null,
        location: Boolean = false,
        reconnect: Boolean = false,
    ) = SessionFactory { scope ->
        val garage = repository.snapshot()
        check(garage.selection == selection)
        val vehicle = garage.vehicles.single { it.id == selection.vehicleId }
        val adapter = checkNotNull(selection.adapterId)
        val profile = catalog.catalog().single { it.id == vehicle.catalogId && it.digest == vehicle.catalogDigest }
        check(sources.directory.paired(garage.adapters).any { it.id == adapter && it.supported })
        val target = SetupTarget(vehicle.id, adapter, profile.powertrain == Powertrain.ELECTRIC, true, reconnect)
        val rules = rules()
        val capture =
            context.assets
                .open("config/recording-v1.json")
                .bufferedReader()
                .use { JSONObject(it.readText()) }
        val retry = capture.getJSONObject("reconnect")
        val delays = retry.getJSONArray("backoffMillis")
        val history = RoomCapabilityHistory(database)
        val link =
            LiveRecording(
                scope,
                ReconnectPolicy(
                    List(delays.length()) { delays.getLong(it) },
                    retry.getLong("timeoutMillis"),
                    retry.getInt("jitterPercent"),
                ),
                own = { block -> sources.record(target, block) },
                assertSelection = {
                    val current = repository.snapshot()
                    if (current.selection != selection || current.vehicles.singleOrNull { it.id == vehicle.id } != vehicle) {
                        throw LinkException(LinkFailure.SELECTION)
                    }
                },
                saveCapabilities = { frame ->
                    history.record(selection, vehicle, frame, System.currentTimeMillis())
                    frame.snapshot.revision
                },
            )
        try {
            val frame = link.awaitParked()
            history.record(selection, vehicle, frame, System.currentTimeMillis())
            val motionPeriod = capture.getInt("motionPeriodMicros").also { require(it in 20_000..40_000) }
            val imuGap = (rules.quality.imuMaxGapSeconds * 1e9).toLong()
            val distanceGap = (rules.quality.speedMaxGapSeconds * 1e9).toLong()
            val inputs =
                buildList {
                    add(link.source())
                    PhoneMotion(context, motionPeriod, imuGap).sources().forEach { (name, samples) ->
                        add(NamedSource.observed(name, samples))
                    }
                    if (location) {
                        val interval = capture.getLong("locationPeriodMillis").also { require(it in 1_000..10_000) }
                        add(NamedSource.observed("gnss", GnssSource(context, interval).observe()))
                    }
                }
            val decoder = requireNotNull(frame.snapshot.decoder)
            val experimental = experimentalEvents()
            val shadowFusion = fusionShadow()
            val mount = capture.getJSONObject("mount")
            val algorithm = if (experimental) "speed-experimental-v1" else "capture-only"
            val revisions =
                TripRevisions(
                    "${rules.version}-${rules.digest}",
                    frame.snapshot.revision,
                    if (experimental) "mount-estimator-v1" else null,
                    decoder,
                    algorithm,
                )
            recoverJournal()
            RecordingSessionCoordinator(
                CheckpointWriter(
                    database,
                    policy,
                    RecordingClock,
                    revisions,
                    selection.revision,
                    distanceGap,
                    resume = resumeId != null,
                ) { context.filesDir.usableSpace },
                RecordingClock,
                IdSource { resumeId ?: UUID.randomUUID().toString() },
                scope,
                analysis = {
                    if (experimental) {
                        val calibration =
                            MountCalibration(
                                rules.quality,
                                mount.getLong("parkedMillis") * 1_000_000L,
                                mount.getDouble("stillTolerance"),
                                mount.getDouble("tiltCosine"),
                                mount.getDouble("directionCosine"),
                                mount.getInt("directionSamples"),
                            )
                        SpeedEventInput(
                            StandardSpeedAnalysis(rules),
                            MountInput(calibration),
                            if (shadowFusion) fusionEngine(rules) else null,
                        )
                    } else {
                        SessionAnalysis.None
                    }
                },
                launcher = SessionLauncher { PreparedSession(vehicle.id.value, adapter, link, inputs) },
            )
        } catch (failure: Exception) {
            link.release()
            throw failure
        }
    }

    private val preferences = context.getSharedPreferences("coach_settings", Context.MODE_PRIVATE)

    fun appearance() = Appearance.entries.firstOrNull { it.name == preferences.getString("appearance", null) } ?: Appearance.SYSTEM

    fun setAppearance(value: Appearance) {
        preferences.edit().putString("appearance", value.name).apply()
    }

    fun retentionDays() = preferences.getInt("raw_retention_days", (defaultPolicy.retentionMillis / 86400000L).toInt()).coerceIn(1, 365)

    suspend fun setRetentionDays(days: Int) {
        val updated = defaultPolicy.withRetentionDays(days)
        database.expire(System.currentTimeMillis(), updated)
        preferences.edit().putInt("raw_retention_days", days).apply()
    }

    fun syntheticStoredCodes(): List<String> {
        val fixture =
            context.assets
                .open("config/synthetic-diagnostics-v1.json")
                .bufferedReader()
                .use { JSONObject(it.readText()) }
        check(fixture.getInt("version") == 1 && fixture.getString("origin") == "SYNTHETIC")
        val response = fixture.getString("reply")
        check(response.length in 4..16 && response.length % 2 == 0)
        val bytes = response.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        return checkNotNull(StandardDtcDecoder.decode(StandardDtcDecoder.Format.valueOf(fixture.getString("format")), bytes))
    }

    fun developerMode() = preferences.getBoolean("developer_mode", false)

    fun setDeveloperMode(enabled: Boolean) {
        preferences.edit().putBoolean("developer_mode", enabled).apply()
    }

    // Default off. Runs beside the primary analysis and only stores a separate figure for comparison.
    fun fusionShadow() = preferences.getBoolean("fusion_shadow", false)

    fun setFusionShadow(enabled: Boolean) {
        preferences.edit().putBoolean("fusion_shadow", enabled).apply()
    }

    private fun fusionEngine(rules: RuleSet): SpeedFusion {
        val config =
            context.assets
                .open("config/fusion-v1.json")
                .bufferedReader()
                .use { JSONObject(it.readText()) }
        check(config.getInt("version") == 1)
        return SpeedFusion(
            FusionRules(
                config.getLong("reorderMillis") * 1_000_000L,
                (rules.quality.speedMaxGapSeconds * 1e9).toLong(),
                config.getLong("gnssMaxGapMillis") * 1_000_000L,
                config.getDouble("gnssMaxSpeedAccuracyMps"),
                config.getDouble("movingThresholdKmh"),
                config.getDouble("maxSpeedKmh"),
            ),
        )
    }

    // Default off. Even when switched on, entry stays closed until bench calibration supplies a stillness limit,
    // and no live probe path is connected yet.
    fun parkedDiagnostics() = preferences.getBoolean("parked_diagnostics", false)

    fun setParkedDiagnostics(enabled: Boolean) {
        preferences.edit().putBoolean("parked_diagnostics", enabled).apply()
    }

    fun diagnosticsReadiness(): DiagnosticsReadiness {
        if (!parkedDiagnostics()) return DiagnosticsReadiness.OFF
        val config =
            context.assets
                .open("config/diagnostics-v1.json")
                .bufferedReader()
                .use { JSONObject(it.readText()) }
        check(config.getInt("version") == 1)
        return if (config.isNull("imuStillVarianceLimit")) DiagnosticsReadiness.UNCALIBRATED else DiagnosticsReadiness.NO_PROBE_PATH
    }

    // Default off and never persisted: capture stops when the app process ends. It listens to speed polls the link already
    // makes, keeps no raw bytes, and cannot send anything. State is process-wide so a recreated activity cannot lose it.
    val trace get() = sharedTrace

    // Removes every closed trip and the saved trace drafts. Refused while a trip is recording or starting.
    fun eraser() =
        DataEraser(
            history,
            { ServiceControl.status.value is RecordingStatus.Recording || ServiceControl.launch.value == LaunchState.Starting },
            listOf(
                {
                    withContext(Dispatchers.IO) { traceFiles.deleteAll() }
                    sharedTrace.clear()
                },
            ),
        )

    // Removes one vehicle with its closed trips and its local fingerprint. Refused while a trip is recording or starting.
    fun vehicleEraser() =
        VehicleEraser(
            history,
            { ServiceControl.status.value is RecordingStatus.Recording || ServiceControl.launch.value == LaunchState.Starting },
            repository::removeVehicle,
            { withContext(Dispatchers.IO) { sources.forgetIdentity(it) } },
            System::currentTimeMillis,
        )

    // Drops fingerprints of vehicles that are no longer in the garage, which finishes a removal an earlier run did not complete.
    suspend fun sweepIdentities() {
        val ids =
            repository
                .snapshot()
                .vehicles
                .map { it.id }
                .toSet()
        withContext(Dispatchers.IO) { sources.retainIdentities(ids) }
    }

    fun traceCapture() = capturing

    fun setTraceCapture(enabled: Boolean) {
        capturing = enabled
    }

    fun experimentalEvents() = preferences.getBoolean("experimental_events", true)

    fun setExperimentalEvents(enabled: Boolean) {
        preferences.edit().putBoolean("experimental_events", enabled).apply()
    }

    // Activity recreation during recording must never interrupt the service's live session.
    private companion object {
        val arbiter = SessionArbiter()
        val startup = Mutex()
        val sharedTrace = TraceBuffer()

        @Volatile
        var capturing = false
        var recovered: List<InterruptedTrip>? = null
    }
}
