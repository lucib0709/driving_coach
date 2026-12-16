package ro.drivingcoach.data.vehiclecatalog

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.MessageDigest

class CatalogValidationTest {
    private fun resource(name: String): ByteArray = requireNotNull(javaClass.getResourceAsStream("/$name")).use { it.readBytes() }

    private val generic = "generic-obd2.json"
    private val spring = "dacia-spring-i-2021.json"

    private fun catalogOf(vararg files: Pair<String, ByteArray>) = BundledCatalog { files.toMap() }

    @Test
    fun shuffledFilesProduceTheSameOrderedCatalog() =
        runTest {
            val forward = catalogOf(generic to resource(generic), spring to resource(spring)).catalog()
            val reversed = catalogOf(spring to resource(spring), generic to resource(generic)).catalog()
            assertEquals(forward, reversed)
            assertEquals(setOf("generic-obd2", "dacia-spring-i-2021"), forward.map { it.id }.toSet())
        }

    @Test
    fun digestIsTheSha256OfTheExactBundledBytes() =
        runTest {
            val bytes = resource(spring)
            val digest = catalogOf(spring to bytes, generic to resource(generic)).catalog().single { it.id.startsWith("dacia") }.digest
            assertEquals(MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }, digest)
        }

    @Test
    fun duplicateIdUnderAnotherFileNameIsRejected() =
        runTest {
            assertThrows(IllegalArgumentException::class.java) {
                kotlinx.coroutines.runBlocking {
                    catalogOf("copy.json" to resource(spring), generic to resource(generic)).catalog()
                }
            }
            Unit
        }

    @Test
    fun wrongProfileVersionIsRejected() =
        runTest {
            val bytes = resource(spring).decodeToString().replace("\"version\": 1", "\"version\": 0").encodeToByteArray()
            assertThrows(IllegalArgumentException::class.java) {
                kotlinx.coroutines.runBlocking { catalogOf(spring to bytes, generic to resource(generic)).catalog() }
            }
            Unit
        }

    @Test
    fun remoteReferenceInProfileIsRejected() =
        runTest {
            val bytes =
                resource(
                    generic,
                ).decodeToString().replace("Runtime discovery", "https://example.invalid/x Runtime discovery").encodeToByteArray()
            assertThrows(IllegalArgumentException::class.java) {
                kotlinx.coroutines.runBlocking { catalogOf(generic to bytes).catalog() }
            }
            Unit
        }

    @Test
    fun oemSignalGrantIsRejectedEvenInAnEmptyPlaceholder() =
        runTest {
            val bytes =
                resource(
                    generic,
                ).decodeToString().replace("\"verifiedOemSignals\": []", "\"verifiedOemSignals\": [\"x\"]").encodeToByteArray()
            assertThrows(IllegalArgumentException::class.java) {
                kotlinx.coroutines.runBlocking { catalogOf(generic to bytes).catalog() }
            }
            Unit
        }

    @Test
    fun corruptGenericFallbackFailsClosed() =
        runTest {
            assertThrows(IllegalArgumentException::class.java) {
                kotlinx.coroutines.runBlocking { catalogOf(spring to resource(spring)).catalog() }
            }
            Unit
        }

    @Test
    fun invalidUtf8AndOversizedAssetsAreRejected() =
        runTest {
            assertThrows(java.nio.charset.CharacterCodingException::class.java) {
                kotlinx.coroutines.runBlocking { catalogOf(generic to byteArrayOf(0xff.toByte(), 0x00)).catalog() }
            }
            assertThrows(IllegalArgumentException::class.java) {
                kotlinx.coroutines.runBlocking { catalogOf(generic to ByteArray(65537) { 0x20 }).catalog() }
            }
            Unit
        }
}
