package ro.drivingcoach.platform.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeWake(
    private val deny: Boolean = false,
) : WakeLockPort {
    val acquires = mutableListOf<Long>()
    var releases = 0

    override fun acquire(timeoutMillis: Long) {
        if (deny) throw SecurityException("WAKE_LOCK not granted")
        acquires += timeoutMillis
    }

    override fun release() {
        releases++
    }
}

class WakeControllerTest {
    private val policy = WakePolicy(true, 60_000, 45_000, 5_000)
    private var clock = 0L

    private fun controller(
        port: FakeWake,
        enabled: Boolean = true,
    ) = WakeController(policy.copy(enabled = enabled), port) { clock }

    @Test
    fun disabledPolicyNeverTouchesThePlatform() {
        val port = FakeWake()
        val wake = controller(port, enabled = false)
        wake.start(true)
        clock += 100_000
        wake.tick(true)
        wake.stop()
        assertTrue(port.acquires.isEmpty())
        assertEquals(0, port.releases)
    }

    @Test
    fun acquiresOnceThenRenewsOnlyAfterTheRenewWindow() {
        val port = FakeWake()
        val wake = controller(port)
        wake.start(true)
        clock += 40_000
        wake.tick(true)
        assertEquals(listOf(60_000L), port.acquires)
        clock += 5_000
        wake.tick(true)
        assertEquals(listOf(60_000L, 60_000L), port.acquires)
        assertTrue(wake.held)
    }

    @Test
    fun anUnhealthyOwnerIsNeverRenewedAndTheLockExpires() {
        val port = FakeWake()
        val wake = controller(port)
        wake.start(true)
        clock += 50_000
        wake.tick(false)
        assertEquals(1, port.acquires.size)
        clock += 10_000
        wake.tick(false)
        assertFalse(wake.held)
        assertEquals(1, port.acquires.size)
        assertEquals(1, port.releases)
    }

    @Test
    fun aLateHeartbeatAfterExpiryTakesANewLockOnlyWhenHealthy() {
        val port = FakeWake()
        val wake = controller(port)
        wake.start(true)
        clock += 70_000
        wake.tick(false)
        assertFalse(wake.held)
        wake.tick(true)
        assertTrue(wake.held)
        assertEquals(2, port.acquires.size)
    }

    @Test
    fun aRefusedLockIsRecordedAndNotRetried() {
        val port = FakeWake(deny = true)
        val wake = controller(port)
        wake.start(true)
        clock += 50_000
        wake.tick(true)
        assertTrue(wake.unavailable)
        assertFalse(wake.held)
        assertTrue(port.acquires.isEmpty())
    }

    @Test
    fun stopReleasesOnceAndIsSafeToRepeat() {
        val port = FakeWake()
        val wake = controller(port)
        wake.start(true)
        wake.stop()
        wake.stop()
        assertEquals(1, port.releases)
        assertFalse(wake.held)
    }

    @Test
    fun invalidPoliciesAreRejected() {
        for (bad in listOf(
            { WakePolicy(true, 5_000, 1_000, 1_000) },
            { WakePolicy(true, 60_000, 58_000, 5_000) },
            { WakePolicy(true, 200_000, 45_000, 5_000) },
        )) {
            val failed = runCatching { bad() }.exceptionOrNull()
            assertTrue(failed is IllegalArgumentException)
        }
    }
}
