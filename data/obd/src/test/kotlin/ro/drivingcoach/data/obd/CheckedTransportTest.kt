package ro.drivingcoach.data.obd

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.LeaseMode
import ro.drivingcoach.core.domain.ReadPurpose
import ro.drivingcoach.core.domain.SessionLease
import ro.drivingcoach.core.domain.StandardRead
import kotlin.random.Random

class CountingWire : RawObdWire {
    val frames = mutableListOf<String>()

    override suspend fun write(frame: ByteArray) {
        frames += frame.decodeToString()
    }
}

class CheckedTransportTest {
    private val sampling = setOf(ReadPurpose.SAMPLE, ReadPurpose.DISCOVERY)

    @Test
    fun activeLeaseEmitsExactlyOneFrameForItsPurpose() =
        runTest {
            val wire = CountingWire()
            val arbiter = SessionArbiter()
            val transport = CheckedTransport(arbiter, wire)
            val lease = arbiter.grant(LeaseMode.RECORDING, "adapter-a")
            val outcome = transport.send(lease, StandardRead.VEHICLE_SPEED, sampling)
            assertTrue(outcome is GuardOutcome.Sent)
            assertEquals(listOf("010D\r"), wire.frames)
        }

    @Test
    fun revokedLeaseProducesZeroBytes() =
        runTest {
            val wire = CountingWire()
            val arbiter = SessionArbiter()
            val transport = CheckedTransport(arbiter, wire)
            val lease = arbiter.grant(LeaseMode.RECORDING, "adapter-a")
            arbiter.revoke(lease)
            val outcome = transport.send(lease, StandardRead.ENGINE_RPM, sampling)
            assertTrue(outcome is GuardOutcome.Denied)
            assertTrue(wire.frames.isEmpty())
        }

    @Test
    fun forgedLeaseWithCopiedFieldsIsDenied() =
        runTest {
            val wire = CountingWire()
            val arbiter = SessionArbiter()
            val transport = CheckedTransport(arbiter, wire)
            val real = arbiter.grant(LeaseMode.RECORDING, "adapter-a")
            val forged = SessionLease(real.id, real.generation, "adapter-b", real.mode)
            assertTrue(transport.send(forged, StandardRead.VEHICLE_SPEED, sampling) is GuardOutcome.Denied)
            assertTrue(
                transport.send(
                    SessionLease(99, real.generation, real.adapterId, real.mode),
                    StandardRead.VEHICLE_SPEED,
                    sampling,
                ) is GuardOutcome.Denied,
            )
            assertTrue(wire.frames.isEmpty())
        }

    @Test
    fun unauthorizedPurposeOrModeProducesZeroBytes() =
        runTest {
            val wire = CountingWire()
            val arbiter = SessionArbiter()
            val transport = CheckedTransport(arbiter, wire)
            val recording = arbiter.grant(LeaseMode.RECORDING, "adapter-a")
            // Diagnostic DTC reads need the parked lease mode and confirmation.
            assertTrue(
                transport.send(recording, StandardRead.STORED_DTC, setOf(ReadPurpose.PARKED_DIAGNOSTIC), true) is GuardOutcome.Denied,
            )
            assertTrue(transport.send(recording, StandardRead.VEHICLE_SPEED, setOf(ReadPurpose.DISCOVERY)) is GuardOutcome.Denied)
            arbiter.revoke(recording)
            val parked = arbiter.grant(LeaseMode.PARKED_DIAGNOSTIC, "adapter-a")
            assertTrue(
                transport.send(
                    parked,
                    StandardRead.STORED_DTC,
                    setOf(ReadPurpose.PARKED_DIAGNOSTIC),
                    parkedConfirmed = false,
                ) is GuardOutcome.Denied,
            )
            assertTrue(
                transport.send(
                    parked,
                    StandardRead.STORED_DTC,
                    setOf(ReadPurpose.PARKED_DIAGNOSTIC),
                    parkedConfirmed = true,
                ) is GuardOutcome.Sent,
            )
            assertEquals(listOf("03\r"), wire.frames)
        }

    @Test
    fun secondLeaseCannotBeGrantedWhileHeld() =
        runTest {
            val arbiter = SessionArbiter()
            arbiter.grant(LeaseMode.RECORDING, "adapter-a")
            assertThrows(IllegalStateException::class.java) {
                kotlinx.coroutines.runBlocking { arbiter.grant(LeaseMode.FOREGROUND_SETUP, "adapter-b") }
            }
            Unit
        }

    @Test
    fun fuzzedIdentifiersNeverMatchTheAllowlist() {
        val random = Random(7)
        val alphabet = "0123456789ABCDEFabcdefGXZ \r\n>?\u0000-"
        repeat(5_000) {
            val service = buildString { repeat(random.nextInt(0, 4)) { append(alphabet[random.nextInt(alphabet.length)]) } }
            val pid = buildString { repeat(random.nextInt(0, 4)) { append(alphabet[random.nextInt(alphabet.length)]) } }
            val parsed = StandardRead.parse(service, pid)
            if (parsed != null) {
                assertEquals(service, "%02X".format(parsed.service))
                assertEquals(pid, parsed.pid?.let { "%02X".format(it) })
            }
        }
        assertNull(StandardRead.parse("01", "0d "))
        assertNull(StandardRead.parse("01", "0D\r"))
        assertNull(StandardRead.parse("01", null))
        assertNull(StandardRead.parse("09", "02"))
        assertFalse(StandardRead.entries.any { it.service == 0x2F || it.service == 0x04 || it.service == 0x08 })
    }

    @Test
    fun everyFrameIsCodeOwnedAndHasOneTerminator() {
        for (request in StandardRead.entries) {
            val frame = ObdFrames.encode(request).decodeToString()
            assertEquals(1, frame.count { it == '\r' })
            assertTrue(frame.endsWith("\r"))
            assertTrue(frame.dropLast(1).all { it in "0123456789ABCDEF" })
        }
    }
}
