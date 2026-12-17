package ro.drivingcoach.platform.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ro.drivingcoach.core.domain.LaunchDenial

class LaunchChecksTest {
    @Test
    fun permissionMatrixAcrossSupportedApis() {
        for (sdk in listOf(26, 28, 29, 30)) {
            assertNull("no Bluetooth runtime grant before 31 (sdk $sdk)", LaunchChecks.evaluate(sdk, true, true, false))
        }
        for (sdk in listOf(31, 33, 34, 35, 36)) {
            assertEquals(LaunchDenial.BLUETOOTH_PERMISSION, LaunchChecks.evaluate(sdk, true, true, false))
            assertNull(LaunchChecks.evaluate(sdk, true, true, true))
        }
    }

    @Test
    fun notReadyAndNotParkedBlockBeforeAnyPermissionQuestion() {
        assertEquals(LaunchDenial.NOT_READY, LaunchChecks.evaluate(36, false, true, true))
        assertEquals(LaunchDenial.NOT_READY, LaunchChecks.evaluate(36, false, false, false))
        assertEquals(LaunchDenial.NOT_PARKED, LaunchChecks.evaluate(36, true, false, true))
        assertEquals(LaunchDenial.NOT_PARKED, LaunchChecks.evaluate(26, true, false, false))
    }
}
