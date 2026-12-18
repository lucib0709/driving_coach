package ro.drivingcoach

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ro.drivingcoach.core.application.NamedSource
import ro.drivingcoach.core.application.OwnedLease
import ro.drivingcoach.core.application.PreparedSession
import ro.drivingcoach.core.application.RecordingSessionCoordinator
import ro.drivingcoach.core.application.SessionLauncher
import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.IdSource
import ro.drivingcoach.core.domain.LaunchDenial
import ro.drivingcoach.core.domain.LaunchState
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.RecordingStatus
import ro.drivingcoach.core.domain.SessionClock
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import ro.drivingcoach.core.domain.TripOutcome
import ro.drivingcoach.core.domain.TripStore
import ro.drivingcoach.platform.recording.RecordingConfig
import ro.drivingcoach.platform.recording.ServiceControl
import ro.drivingcoach.platform.recording.SessionFactory
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

// Synthetic streams and an in-memory store only. This proves service ownership and lifecycle handling.
// It does not prove capture on a physical phone with a real adapter. Those checks remain H1, H4 and H5.
class RecordingServiceTest {
    private class MemoryStore : TripStore {
        override val checkpointIntervalMillis = 1_000L
        val opens = AtomicInteger()
        val rows = AtomicInteger()
        val finishes = CopyOnWriteArrayList<TripOutcome>()

        override suspend fun open(
            tripId: String,
            vehicleId: String,
            adapterId: String,
        ) {
            opens.incrementAndGet()
        }

        override fun append(
            tripId: String,
            observation: Observation,
            events: List<DrivingEvent>,
        ) {
            rows.incrementAndGet()
        }

        override suspend fun checkpoint(
            tripId: String,
            at: Tick,
        ) = Unit

        override suspend fun finish(
            tripId: String,
            outcome: TripOutcome,
        ) {
            finishes += outcome
        }
    }

    private class CountedLease : OwnedLease {
        val releases = AtomicInteger()

        @Volatile private var live = true

        override fun isCurrent() = live

        override suspend fun release() {
            live = false
            releases.incrementAndGet()
        }
    }

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val clock =
        object : SessionClock {
            override fun elapsed() = Tick(SystemClock.elapsedRealtimeNanos())

            override fun utc(): Instant = Instant.now()
        }
    private val config =
        RecordingConfig.parse(
            context.assets
                .open("config/recording-v1.json")
                .bufferedReader()
                .use { it.readText() },
        )
    private lateinit var store: MemoryStore
    private lateinit var lease: CountedLease
    private var sessions = AtomicInteger()

    private fun speeds(failAfter: Int? = null): Flow<Telemetry> =
        flow {
            var n = 0
            while (true) {
                emit(Telemetry.Sample(Tick(SystemClock.elapsedRealtimeNanos()), Signal.SPEED, Origin.SYNTHETIC, Reading.Measured(n % 50.0)))
                n++
                if (failAfter != null && n >= failAfter) throw IllegalStateException("source failure")
                delay(100)
            }
        }

    private fun install(
        source: () -> Flow<Telemetry> = { speeds() },
        prepared: () -> PreparedSession? = {
            PreparedSession("car", "adapter", lease, listOf(NamedSource("synthetic", source())))
        },
    ) = ServiceControl.install(
        SessionFactory { scope ->
            sessions.incrementAndGet()
            val next = { UUID.randomUUID().toString() }
            RecordingSessionCoordinator(store, clock, IdSource { next() }, scope, launcher = SessionLauncher { prepared() })
        },
        config,
    )

    private fun grant(vararg permissions: String) {
        val automation = instrumentation.uiAutomation
        for (name in permissions) automation.grantRuntimePermission(context.packageName, name)
    }

    @Before
    fun prepare() {
        store = MemoryStore()
        lease = CountedLease()
        sessions.set(0)
        if (Build.VERSION.SDK_INT >= 31) grant("android.permission.BLUETOOTH_CONNECT")
        if (Build.VERSION.SDK_INT >= 33) grant("android.permission.POST_NOTIFICATIONS")
        install()
    }

    @After
    fun cleanUp() {
        ServiceControl.stop()
        await("service stopped") { !serviceRunning() }
        ServiceControl.acknowledge()
        ServiceControl.install(null, null)
    }

    private fun await(
        what: String,
        timeoutMillis: Long = 30_000,
        condition: () -> Boolean,
    ) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMillis
        while (!condition()) {
            if (SystemClock.elapsedRealtime() > deadline) {
                throw AssertionError(
                    "Timed out waiting for $what. status=${ServiceControl.status.value} launch=${ServiceControl.launch.value}",
                )
            }
            Thread.sleep(50)
        }
    }

    @Suppress("DEPRECATION")
    private fun serviceRunning(): Boolean =
        context
            .getSystemService(ActivityManager::class.java)
            .getRunningServices(Int.MAX_VALUE)
            .any { it.service.className.endsWith("RecordingForegroundService") }

    private fun notificationShown(): Boolean =
        context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == 4101 }

    private fun recording() = ServiceControl.status.value is RecordingStatus.Recording

    private fun startVisible(scenario: ActivityScenario<MainActivity>) {
        scenario.onActivity { ServiceControl.start(it, parked = true) }
        await("recording") { recording() }
    }

    @Test
    fun serviceKeepsCaptureThroughRecreationHomeAndLockThenStopsAndReleasesEverything() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            startVisible(scenario)
            await("notification") { notificationShown() }
            assertEquals(1, store.opens.get())
            scenario.recreate()
            // Moving to CREATED stops the Activity, which is what Home and the lock screen do to the UI.
            scenario.moveToState(Lifecycle.State.CREATED)
            val before = store.rows.get()
            await("more samples with the UI stopped") { store.rows.get() > before + 5 }
            assertTrue(recording())
            assertTrue(serviceRunning())
            assertEquals(1, store.opens.get())
            ServiceControl.stop()
            await("completed") { ServiceControl.status.value is RecordingStatus.Completed }
            await("service stopped") { !serviceRunning() }
            assertEquals(listOf(TripOutcome.COMPLETED), store.finishes.toList())
            assertEquals(1, lease.releases.get())
            await("notification removed") { !notificationShown() }
            val after = store.rows.get()
            Thread.sleep(500)
            assertEquals(after, store.rows.get())
        }
    }

    @Test
    fun repeatedStartAndAttachCreateOneSessionOneTripAndOnePoller() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                ServiceControl.start(it, parked = true)
                ServiceControl.start(it, parked = true)
            }
            await("recording") { recording() }
            scenario.onActivity { ServiceControl.start(it, parked = true) }
            scenario.recreate()
            scenario.onActivity { ServiceControl.start(it, parked = true) }
            Thread.sleep(500)
            assertEquals(1, sessions.get())
            assertEquals(1, store.opens.get())
            assertEquals(1, ServiceControl.status.value.let { (it as RecordingStatus.Recording).sources.size })
        }
    }

    @Test
    fun notificationStopActionStopsTheTripAndAStaleActionChangesNothing() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            startVisible(scenario)
            await("notification") { notificationShown() }
            val notification =
                context
                    .getSystemService(NotificationManager::class.java)
                    .activeNotifications
                    .first { it.id == 4101 }
                    .notification
            val stop = notification.actions.single().actionIntent
            stop.send()
            await("completed") { ServiceControl.status.value is RecordingStatus.Completed }
            await("service stopped") { !serviceRunning() }
            assertEquals(1, lease.releases.get())
            // The same PendingIntent delivered after the trip ended has no owner. It must not start, record or alter anything.
            stop.send()
            Thread.sleep(1_000)
            assertFalse(recording())
            assertTrue(ServiceControl.status.value is RecordingStatus.Completed)
            await("service stopped again") { !serviceRunning() }
            assertEquals(1, store.opens.get())
            assertEquals(listOf(TripOutcome.COMPLETED), store.finishes.toList())
        }
    }

    @Test
    fun startIsRefusedBeforePromotionWhenNotParkedOrNotReady() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { assertEquals(LaunchState.Failed(LaunchDenial.NOT_PARKED), ServiceControl.start(it, parked = false)) }
            assertEquals(RecordingStatus.Idle, ServiceControl.status.value)
            ServiceControl.install(null, config)
            scenario.onActivity { assertEquals(LaunchState.Failed(LaunchDenial.NOT_READY), ServiceControl.start(it, parked = true)) }
            Thread.sleep(500)
            assertFalse(serviceRunning())
            assertEquals(0, store.opens.get())
            assertEquals(RecordingStatus.Idle, ServiceControl.status.value)
        }
    }

    @Test
    fun aFailedOrRejectedSessionNeverReportsRecording() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ServiceControl.install(SessionFactory { throw IllegalStateException("factory failure") }, config)
            scenario.onActivity { ServiceControl.start(it, parked = true) }
            await("failure") { ServiceControl.launch.value == LaunchState.Failed(LaunchDenial.REJECTED) }
            await("service stopped") { !serviceRunning() }
            assertEquals(RecordingStatus.Idle, ServiceControl.status.value)
            ServiceControl.acknowledge()

            install(prepared = { null })
            scenario.onActivity { ServiceControl.start(it, parked = true) }
            await("rejection") { ServiceControl.launch.value == LaunchState.Failed(LaunchDenial.REJECTED) }
            await("service stopped") { !serviceRunning() }
            assertEquals(RecordingStatus.Idle, ServiceControl.status.value)
            assertEquals(0, store.opens.get())
            await("notification removed") { !notificationShown() }
        }
    }

    @Test
    fun aFailingSourceInterruptsTheTripAndReleasesTheLease() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            install(source = { speeds(failAfter = 5) })
            scenario.onActivity { ServiceControl.start(it, parked = true) }
            await("interrupted") { ServiceControl.status.value is RecordingStatus.Interrupted }
            await("service stopped") { !serviceRunning() }
            assertEquals(listOf(TripOutcome.INTERRUPTED), store.finishes.toList())
            assertEquals(1, lease.releases.get())
            await("notification removed") { !notificationShown() }
        }
    }

    @Test
    fun theSystemStoppingTheServiceFinalizesTheTripAsInterruptedWithoutReportingRecording() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            startVisible(scenario)
            context.stopService(Intent().setClassName(context, "ro.drivingcoach.platform.recording.RecordingForegroundService"))
            await("interrupted") { ServiceControl.status.value is RecordingStatus.Interrupted }
            // The platform stop finalizes on a detached scope, so the lease release can land just after the status changes.
            await("finish and lease release") { store.finishes.isNotEmpty() && lease.releases.get() >= 1 }
            assertEquals(listOf(TripOutcome.INTERRUPTED), store.finishes.toList())
            assertEquals(1, lease.releases.get())
            assertFalse(recording())
            val status = ServiceControl.status.value as RecordingStatus.Interrupted
            assertNotNull(status.tripId)
        }
    }
}
