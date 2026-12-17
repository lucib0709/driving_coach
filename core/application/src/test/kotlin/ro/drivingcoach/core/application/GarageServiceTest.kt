package ro.drivingcoach.core.application

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.AdapterBinding
import ro.drivingcoach.core.domain.Garage
import ro.drivingcoach.core.domain.GarageRepository
import ro.drivingcoach.core.domain.GarageSelection
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.LocalDriver
import ro.drivingcoach.core.domain.Powertrain
import ro.drivingcoach.core.domain.SelectionRevision
import ro.drivingcoach.core.domain.VehicleDefinition
import ro.drivingcoach.core.domain.VehicleInstance
import ro.drivingcoach.core.domain.VehicleProfileRepository

private const val DIGEST = "0000000000000000000000000000000000000000000000000000000000000001"
private const val OTHER_ID = "11111111-1111-4111-8111-111111111111"

private val golf =
    VehicleDefinition(
        id = "volkswagen-golf-v-2009",
        revision = 1,
        digest = DIGEST,
        make = "Volkswagen",
        model = "Golf",
        generation = "V",
        year = 2009,
        engine = null,
        engineCode = null,
        powertrain = Powertrain.UNKNOWN,
        transmission = null,
    )

private val ev = golf.copy(id = "example-ev-2024", powertrain = Powertrain.ELECTRIC, year = 2024)
private val generic = golf.copy(id = "generic-obd2", generation = null, year = null, powertrain = Powertrain.UNKNOWN)

private class FakeCatalog(
    private val entries: List<VehicleDefinition>,
) : VehicleProfileRepository {
    override suspend fun catalog(): List<VehicleDefinition> = entries
}

private class FakeRepository(
    var garage: Garage = Garage(emptyList(), emptyList(), emptyList(), GarageSelection(0, null, null, null)),
) : GarageRepository {
    val saved = mutableListOf<VehicleInstance>()

    override suspend fun snapshot(): Garage = garage

    override suspend fun saveVehicle(vehicle: VehicleInstance) {
        saved += vehicle
    }

    override suspend fun removeVehicle(
        id: InstanceId,
        atMillis: Long,
    ) = Unit

    override suspend fun saveDriver(driver: LocalDriver) {
        garage = garage.copy(drivers = garage.drivers.filter { it.id != driver.id } + driver)
    }

    override suspend fun revokeConsent(
        driverId: String,
        atMillis: Long,
    ) {
        garage =
            garage.copy(
                drivers = garage.drivers.map { if (it.id == driverId) it.copy(revokedAtMillis = atMillis) else it },
                selection = garage.selection.takeIf { it.driverId != driverId } ?: garage.selection.copy(driverId = null),
            )
    }

    override suspend fun saveAdapter(adapter: AdapterBinding) = Unit

    override suspend fun select(
        vehicleId: InstanceId?,
        driverId: String?,
        adapterId: String?,
        atMillis: Long,
    ): SelectionRevision =
        SelectionRevision(1, vehicleId, null, null, driverId, adapterId, atMillis).also {
            garage = garage.copy(selection = GarageSelection(1, vehicleId, driverId, adapterId))
        }

    override suspend fun revisions(): List<SelectionRevision> = emptyList()
}

class GarageServiceTest {
    private val repo = FakeRepository()
    private val service = GarageService(repo, FakeCatalog(listOf(golf, ev, generic)), newId = { InstanceId(OTHER_ID) })

    @Test
    fun nothingIsSavedBeforePrivacyAcknowledgement() =
        runBlocking {
            val outcome =
                service.save(
                    null,
                    VehicleDraft("volkswagen-golf-v-2009", "RO", "V", 2009, null, "Golf"),
                    privacyAcknowledged = false,
                )
            assertTrue(outcome is SaveOutcome.NeedsPrivacyConsent)
            assertTrue(repo.saved.isEmpty())
        }

    @Test
    fun unknownCatalogEntryIsRejected() =
        runBlocking {
            val outcome = service.save(null, VehicleDraft("made-up", null, null, null, null, null), privacyAcknowledged = true)
            assertTrue(outcome is SaveOutcome.Rejected)
        }

    @Test
    fun differentModelYearNeedsTransitionConfirmation() =
        runBlocking {
            val draft = VehicleDraft("volkswagen-golf-v-2009", null, null, 2010, null, null)
            assertTrue(service.save(null, draft, privacyAcknowledged = true) is SaveOutcome.NeedsTransitionConfirmation)
            val confirmed = draft.copy(transitionYearConfirmed = true)
            assertTrue(service.save(null, confirmed, privacyAcknowledged = true) is SaveOutcome.Saved)
        }

    @Test
    fun blankOptionalFieldsBecomeUnknownNotEmptyStrings() =
        runBlocking {
            val draft = VehicleDraft("generic-obd2", "  ", "", null, " ", "")
            val saved = (service.save(null, draft, privacyAcknowledged = true) as SaveOutcome.Saved).vehicle
            assertEquals(null, saved.market)
            assertEquals(null, saved.generation)
            assertEquals(null, saved.engineCode)
            assertEquals(null, saved.nickname)
        }

    @Test
    fun editingKeepsIdentityAndDoesNotTouchOtherCars() =
        runBlocking {
            val outcome =
                service.save(InstanceId(OTHER_ID), VehicleDraft("volkswagen-golf-v-2009", "RO", "V", 2009, null, "Work car"), true)
            val edited = (outcome as SaveOutcome.Saved).vehicle
            assertEquals(InstanceId(OTHER_ID), edited.id)
            assertEquals(1, repo.saved.size)
        }

    @Test
    fun handoffRequiresIdentityConfirmationForTheSelectedVehicle() {
        val selection = GarageSelection(3, InstanceId(OTHER_ID), null, null)
        assertTrue(service.handoff(selection, null) is HandoffOutcome.NeedsIdentityConfirmation)
        assertTrue(service.handoff(selection, InstanceId.random()) is HandoffOutcome.NeedsIdentityConfirmation)
        assertTrue(service.handoff(selection, InstanceId(OTHER_ID)) is HandoffOutcome.Ready)
    }

    @Test
    fun summariesGoStaleWhenSelectionRevisionChanges() {
        val selection = GarageSelection(4, null, null, null)
        assertTrue(service.summaryIsCurrent(4, selection))
        assertTrue(!service.summaryIsCurrent(3, selection))
    }

    @Test
    fun duplicateNicknamesAreDetectedCaseInsensitively() {
        val vehicle = { nick: String? ->
            VehicleInstance(InstanceId.random(), "generic-obd2", 1, DIGEST, null, null, null, null, nick)
        }
        val garage =
            Garage(listOf(vehicle("Car"), vehicle("car"), vehicle("Van")), emptyList(), emptyList(), GarageSelection(0, null, null, null))
        assertEquals(setOf("car"), service.duplicateNicknames(garage))
    }

    @Test
    fun supportLabelsDistinguishUnverifiedUnknownAndInapplicable() {
        assertEquals(SupportLabel.UNVERIFIED_PROFILE, service.support(golf))
        assertEquals(SupportLabel.UNKNOWN_CAPABILITY, service.support(generic))
        assertEquals(SupportLabel.NOT_APPLICABLE_POWERTRAIN, service.support(ev))
        assertTrue(service.needsElectricNote(ev))
    }

    @Test
    fun selectKeepsDriverAndAdapterAndPinsRevision() =
        runBlocking {
            repo.garage = repo.garage.copy(selection = GarageSelection(0, null, "driver-1", "adapter-1"))
            val revision = service.select(InstanceId(OTHER_ID), 10L)
            assertEquals(InstanceId(OTHER_ID), revision.vehicleId)
            assertEquals("driver-1", revision.driverId)
            assertEquals("adapter-1", revision.adapterId)
        }

    @Test
    fun driverNeedsConsentAndIsSelectableOnlyWhileConsentHolds() =
        runBlocking {
            val ids = ArrayDeque(listOf("aaaaaaaa-0000-4000-8000-000000000001", "aaaaaaaa-0000-4000-8000-000000000002"))
            val drivers = GarageService(repo, FakeCatalog(listOf(golf)), newDriverId = { ids.removeFirst() })
            assertTrue(drivers.addDriver("Ana", consentAcknowledged = false, atMillis = 1) is DriverOutcome.NeedsConsent)
            assertTrue(repo.garage.drivers.isEmpty())
            val ana = (drivers.addDriver(" Ana ", true, 2) as DriverOutcome.Saved).driver
            assertEquals("Ana", ana.nickname)
            assertTrue(drivers.addDriver("ana", true, 3) is DriverOutcome.Rejected)
            assertTrue(drivers.addDriver("   ", true, 3) is DriverOutcome.Rejected)
            drivers.selectDriver(ana.id, 4)
            assertEquals(ana.id, repo.garage.selection.driverId)
            drivers.revokeDriver(ana.id, 5)
            assertEquals(null, repo.garage.selection.driverId)
            assertTrue(runCatching { drivers.selectDriver(ana.id, 6) }.isFailure)
            drivers.selectDriver(null, 7)
            Unit
        }
}
