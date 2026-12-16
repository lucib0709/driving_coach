package ro.drivingcoach.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GarageDomainTest {
    private val digest = "a".repeat(64)

    @Test
    fun instanceIdsMustBeCanonicalUuids() {
        assertThrows(IllegalArgumentException::class.java) { InstanceId("not-a-uuid") }
        assertThrows(IllegalArgumentException::class.java) { InstanceId("123E4567-E89B-12D3-A456-426614174000") }
        val id = InstanceId.random()
        assertEquals(id, InstanceId(id.value))
    }

    @Test
    fun twoInstancesOfOneModelAreDistinct() {
        assertNotEquals(InstanceId.random(), InstanceId.random())
    }

    @Test
    fun vehicleValidationRejectsOutOfRangeFacts() {
        assertThrows(IllegalArgumentException::class.java) {
            VehicleInstance(InstanceId.random(), "dacia-spring-i-2021", 1, digest, null, null, 1700, null, null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VehicleInstance(InstanceId.random(), "Bad Id", 1, digest, null, null, null, null, null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VehicleInstance(InstanceId.random(), "dacia-spring-i-2021", 1, digest, null, null, null, null, "x".repeat(41))
        }
    }

    @Test
    fun nullableFieldsAreAllowed() {
        val vehicle = VehicleInstance(InstanceId.random(), "generic-obd2", 1, digest, null, null, null, null, null)
        assertEquals(null, vehicle.nickname)
    }

    @Test
    fun consentIsActiveOnlyWhenGivenAndNotRevoked() {
        assertTrue(LocalDriver("driver-one-1", "Ana", consentedAtMillis = 100, revokedAtMillis = null).consentActive)
        assertFalse(LocalDriver("driver-one-1", "Ana", consentedAtMillis = 100, revokedAtMillis = 200).consentActive)
        assertFalse(LocalDriver("driver-two-2", "Ion", consentedAtMillis = null, revokedAtMillis = null).consentActive)
    }

    @Test
    fun revocationCannotPrecedeConsent() {
        assertThrows(IllegalArgumentException::class.java) {
            LocalDriver("driver-one-1", "Ana", consentedAtMillis = 300, revokedAtMillis = 200)
        }
    }

    @Test
    fun displayModelHasNoRoutingOrFirmwareFields() {
        val names = GarageVehicleView::class.java.declaredFields.map { it.name }
        assertFalse(names.any { it.contains("routing", ignoreCase = true) || it.contains("firmware", ignoreCase = true) })
    }
}
