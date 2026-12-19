package ro.drivingcoach.data.vehiclecatalog

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.ConfirmedVariant
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.Powertrain
import ro.drivingcoach.core.domain.ProfileMatch
import ro.drivingcoach.core.domain.ReviewedVariant

class CatalogTest {
    private fun resource(name: String): ByteArray = requireNotNull(javaClass.getResourceAsStream("/$name")).use { it.readBytes() }

    private val generic = "generic-obd2.json"
    private val spring = "dacia-spring-i-2021.json"

    @Test
    fun unknownPowerVariantPreservesElectricApplicability() =
        runTest {
            val files = listOf(generic, spring).associateWith(::resource)
            val seeds = BundledCatalog { files }.catalog()
            assertEquals(seeds, BundledCatalog { files.entries.reversed().associate { it.toPair() } }.catalog())
            val selected = seeds.first()
            val resolved = ProfileResolver(seeds).resolve(selected.id, null)
            assertTrue(resolved.discovery.generic)
            assertEquals(Powertrain.ELECTRIC, resolved.vehicle.powertrain)
            assertEquals(2021, resolved.vehicle.year)
            assertEquals(64, resolved.vehicle.digest.length)
        }

    @Test
    fun precedenceUsesReviewedExactRevisionOnly() =
        runTest {
            val seeds = BundledCatalog { listOf(generic, spring).associateWith(::resource) }.catalog()
            val car = seeds.first()
            val resolver = ProfileResolver(seeds)
            val variant = ConfirmedVariant("synthetic", "example", 2021, "simulated")
            val exact = ReviewedVariant(car, variant.copy(ecuRevision = null))
            val ecu = ReviewedVariant(car, variant)
            assertEquals(ProfileMatch.CONFIRMED_ECU, resolver.resolve(car.id, variant, listOf(exact, ecu)).match)
            assertEquals(ProfileMatch.EXACT_VARIANT, resolver.resolve(car.id, variant, listOf(exact)).match)
            assertEquals(
                ProfileMatch.GENERATION,
                resolver.resolve(car.id, variant, listOf(ReviewedVariant(car.copy(revision = 2), variant))).match,
            )
            assertEquals(ProfileMatch.GENERIC, resolver.resolve("unknown", variant).match)
        }

    @Test(expected = IllegalArgumentException::class)
    fun noArbitraryBinding() =
        runTest {
            val changed = resource(generic).decodeToString().replace("[]", "[\"unapproved\"]").encodeToByteArray()
            BundledCatalog { mapOf(generic to changed) }.catalog()
            Unit
        }

    @Test
    fun decodeAllRulesAndFailClosedOnCorruption() {
        val bytes = resource("analytics-v1.json")
        val rules = RuleDecoder.decode(bytes)
        assertEquals(EventType.entries.toSet(), rules.events.keys)
        assertEquals(64, rules.digest.length)
        for ((key, replacement) in listOf(
            "km/h" to "mph",
            "E01" to "E99",
            "0.1.0" to "2.0.0",
            "0.6" to "1.5",
            "-4.5" to "-1",
            "0.8" to "1.2",
            // Dimension fractions that no longer add up to one, and a penalty multiplier of zero.
            "\"anticipation\": 0.4" to "\"anticipation\": 0.5",
            "\"penaltyMultiplier\": 5" to "\"penaltyMultiplier\": 0",
        )) {
            val changed = bytes.decodeToString().replace(key, replacement).encodeToByteArray()
            org.junit.Assert.assertThrows(IllegalArgumentException::class.java) { RuleDecoder.decode(changed) }
        }
    }
}
