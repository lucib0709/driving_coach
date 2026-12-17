package ro.drivingcoach.data.obd

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.IdentityEvidence
import ro.drivingcoach.core.domain.InstanceId
import ro.drivingcoach.core.domain.LeaseMode
import ro.drivingcoach.core.domain.LinkException
import ro.drivingcoach.core.domain.LinkFailure
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.SetupTarget
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.StandardRead
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class ElmTelemetrySourceTest {
    private val arbiter = SessionArbiter()
    private val target = SetupTarget(InstanceId.random(), "synthetic-adapter", false, true, false)
    private val policy =
        LinkPolicy(
            800,
            700,
            500,
            100,
            listOf(
                PollEntry(StandardRead.VEHICLE_SPEED, 500, 1),
                PollEntry(StandardRead.ENGINE_RPM, 1000, 2),
            ),
            3,
            8,
            2,
            2.0,
            1000000000L,
        )

    private class Script(
        val replies: List<String>,
        val hang: Boolean = false,
    ) : ElmSocket {
        val writes = mutableListOf<String>()
        var closed = false
        val pending = ArrayDeque<Char>()

        override suspend fun open() {
            if (hang) awaitCancellation()
        }

        override fun close() {
            closed = true
        }

        override suspend fun next(): Int = pending.removeFirstOrNull()?.code ?: awaitCancellation()

        override suspend fun write(frame: ByteArray) {
            check(!closed && pending.isEmpty())
            writes += frame.decodeToString().trim()
            replies.getOrNull(writes.lastIndex)?.let { pending.addAll(("$it\r>").toList()) }
        }
    }

    private fun TestScope.source(
        socket: ElmSocket,
        synthetic: Boolean = false,
    ) = ElmTelemetrySource(
        arbiter,
        policy,
        { id ->
            check(id == target.adapterId)
            socket
        },
        {
            _,
            _,
            ->
            IdentityEvidence.MISMATCH
        },
        { testScheduler.currentTime * 1000000 },
        StandardTestDispatcher(testScheduler),
        synthetic,
    )

    @Test
    fun setupAndVinRequireCurrentOwnerParkedAndExplicitOptIn() =
        runTest {
            val wire = CountingWire()
            val lease = arbiter.grant(LeaseMode.FOREGROUND_SETUP, target.adapterId)
            for ((parked, consent) in listOf(false to true, true to false)) {
                assertTrue(runCatching { arbiter.setup(lease, SetupRead.IDENTITY, parked, consent, wire) }.isFailure)
            }
            assertTrue(runCatching { arbiter.setup(lease.copy(), SetupRead.IDENTITY, true, true, wire) }.isFailure)
            arbiter.revoke(lease)
            assertTrue(runCatching { arbiter.setup(lease, SetupRead.IDENTITY, true, true, wire) }.isFailure)
            assertTrue(wire.frames.isEmpty())
        }

    @Test
    fun onlyAConsentedActiveRecordingLeaseMayReadIdentityForRevalidation() =
        runTest {
            val wire = CountingWire()
            val ordinary = arbiter.grant(LeaseMode.RECORDING, target.adapterId)
            assertTrue(runCatching { arbiter.setup(ordinary, SetupRead.IDENTITY, false, true, wire) }.isFailure)
            arbiter.revoke(ordinary)
            val consented = arbiter.grant(LeaseMode.RECORDING, target.adapterId, verifyRecordingIdentity = true)
            assertTrue(runCatching { arbiter.setup(consented, SetupRead.IDENTITY, false, false, wire) }.isFailure)
            arbiter.setup(consented, SetupRead.IDENTITY, false, true, wire)
            assertTrue(runCatching { arbiter.grant(LeaseMode.FOREGROUND_SETUP, target.adapterId) }.isFailure)
            arbiter.revoke(consented)
            assertTrue(runCatching { arbiter.setup(consented, SetupRead.IDENTITY, false, true, wire) }.isFailure)
            assertEquals(1, wire.frames.size)
        }

    @Test
    fun verifiesOnlyAdvertisedSignalsAndStopsOnCancellation() =
        runTest {
            val socket = Script(listOf("OK", "OK", "SYNTHETIC", "A0", "410000080001", "A3", "412000000000", "410D25", "410D28"))
            val frames = source(socket).observe(target).take(2).toList()
            assertEquals(listOf("ATD", "ATH0", "ATI", "ATDPN", "0100", "ATDPN", "0120", "010D", "010D"), socket.writes)
            val frame = frames.last()
            assertEquals(setOf(Signal.SPEED), frame.snapshot.verified)
            assertEquals(Reading.Missing(MissingReason.UNSUPPORTED), frame.readings[Signal.RPM])
            assertEquals(2.0, frame.ratesHz[Signal.SPEED])
            assertEquals(IdentityEvidence.MANUAL, frame.identity)
            assertTrue(socket.closed)
        }

    @Test
    fun consentedMismatchClosesBeforeSamplingAndUnavailableVinStaysManual() =
        runTest {
            val preamble = listOf("OK", "OK", "SYNTHETIC", "A0", "410000080000", "A3")
            val digits = (1..17).joinToString("") { "3${it % 10}" }
            val mismatch = Script(preamble + ("490201" + digits))
            val consent = target.copy(compareVin = true)
            val error = runCatching { source(mismatch).observe(consent).first() }.exceptionOrNull()
            assertEquals(LinkFailure.WRONG_CAR, (error as LinkException).reason)
            assertEquals("0902", mismatch.writes.last())
            assertTrue(mismatch.closed)
            val unavailable = Script(preamble + listOf("NO DATA", "410D00"))
            assertEquals(IdentityEvidence.UNAVAILABLE, source(unavailable).observe(consent).first().identity)
        }

    @Test
    fun timeoutClosesStaleSocketAndAllowsOnlyAnExplicitNewSession() =
        runTest {
            for (socket in listOf(Script(emptyList(), hang = true), Script(listOf("OK")))) {
                val error = runCatching { source(socket).observe(target).first() }.exceptionOrNull()
                assertEquals(LinkFailure.TIMEOUT, (error as LinkException).reason)
                assertTrue(socket.closed)
            }
            val next = Script(listOf("OK", "OK", "SYNTHETIC", "A0", "410000180000", "A3", "410D00"))
            source(next).observe(target.copy(electric = true)).first()
            assertFalse("010C" in next.writes)
        }

    @Test
    fun duplicateSetupNeverOpensSecondSocket() =
        runTest {
            val socket = Script(emptyList(), true)
            val owner = launch { source(socket).observe(target).collect() }
            runCurrent()
            val error = runCatching { source(Script(emptyList())).observe(target).first() }.exceptionOrNull()
            assertEquals(LinkFailure.BUSY, (error as LinkException).reason)
            owner.cancelAndJoin()
            assertTrue(socket.closed)
        }

    @Test
    fun syntheticDemoUsesProductionDecoderAndPreservesGap() =
        runTest {
            val socket = ReplaySocket(listOf("410000080000", "410D26", "410D", "410D29"))
            val frames = source(socket, synthetic = true).observe(target).toList()
            assertEquals(
                listOf(Reading.Measured(38.0), Reading.Missing(MissingReason.INVALID), Reading.Measured(41.0)),
                frames.map { it.readings[Signal.SPEED] },
            )
            assertTrue(frames.all { it.snapshot.origin == Origin.SYNTHETIC })
        }

    @Test
    fun unknownProtocolFailsBeforeAnyVehicleRead() =
        runTest {
            val socket = Script(listOf("OK", "OK", "SYNTHETIC", "B"))
            val error = runCatching { source(socket).observe(target).first() }.exceptionOrNull()
            assertEquals(LinkFailure.PROTOCOL, (error as LinkException).reason)
            assertEquals(listOf("ATD", "ATH0", "ATI", "ATDPN"), socket.writes)
            assertTrue(socket.closed)
        }

    @Test
    fun cancellingRealBlockingReadClosesBeforeWaitingForWorker() =
        runBlocking {
            val reading = CompletableDeferred<Unit>()
            val closed = CountDownLatch(1)
            val socket =
                object : ElmSocket {
                    override suspend fun open() = Unit

                    override suspend fun write(frame: ByteArray) = Unit

                    override suspend fun next(): Int {
                        reading.complete(Unit)
                        check(closed.await(10, TimeUnit.SECONDS))
                        return -1
                    }

                    override fun close() = closed.countDown()
                }
            val link = ElmTelemetrySource(arbiter, policy.copy(reply = 15000), { socket }, { _, _ -> error("identity") }, System::nanoTime)
            val job = launch { link.observe(target).collect() }
            withTimeout(5000) {
                reading.await()
                job.cancelAndJoin()
            }
            assertEquals(0L, closed.count)
        }

    @Test
    fun canContinuationBelongsToTheAdvertisingEcuAndAmbiguousSpeedIsNotPolled() =
        runTest {
            val socket =
                Script(
                    listOf(
                        "OK",
                        "OK",
                        "SYNTHETIC",
                        "A0",
                        "410000180001\r410000080000",
                        "A6",
                        "OK",
                        "7E8 06 41 00 00 18 00 01 00\r7E9 06 41 00 00 08 00 00 00",
                        "7E8 06 41 20 00 00 00 00",
                        "7E8 04 41 0C 0F A0",
                    ),
                )
            val frame = source(socket).observe(target).first()
            assertEquals(Reading.Missing(MissingReason.AMBIGUOUS), frame.readings[Signal.SPEED])
            assertEquals(Reading.Measured(1000.0), frame.readings[Signal.RPM])
            assertEquals("ecu-7E8", frame.latest?.ecuAlias)
            assertFalse("010D" in socket.writes)
            val invalid = Script(socket.replies.take(8) + "7E9 06 41 20 00 00 00 00")
            val error = runCatching { source(invalid).observe(target).first() }.exceptionOrNull()
            assertEquals(LinkFailure.PROTOCOL, (error as LinkException).reason)
        }

    @Test
    fun extendedCanResponderMustRemainTheSame() =
        runTest {
            val prefix = listOf("OK", "OK", "SYNTHETIC", "A0", "410000080000", "A7", "OK", "18 DA F1 10 06 41 00 00 08 00 00")
            val valid = Script(prefix + "18 DA F1 10 03 41 0D 0F")
            assertEquals(
                "ecu-18DAF110",
                source(valid)
                    .observe(target)
                    .first()
                    .latest
                    ?.ecuAlias,
            )
            val changed = Script(prefix + "18 DA F1 11 03 41 0D 0F")
            val error = runCatching { source(changed).observe(target).first() }.exceptionOrNull()
            assertEquals(LinkFailure.PROTOCOL, (error as LinkException).reason)
        }

    @Test
    fun noLegacyModeDoesNotTryUdsOrInventSupportedSignals() =
        runTest {
            val socket = Script(listOf("OK", "OK", "SYNTHETIC", "A0", "NO DATA"))
            val limited = source(socket).observe(target).toList().single()
            assertTrue(limited.snapshot.verified.isEmpty())
            assertTrue(limited.readings.values.all { it == Reading.Missing(MissingReason.TEMPORARY) })
            assertEquals("0100", socket.writes.last())
        }

    @Test
    fun noDataBacksOffAndRecoversWhileDefinitiveNonSupportLeavesRotation() =
        runTest {
            val prefix = listOf("OK", "OK", "SYNTHETIC", "A0", "410000080000", "A3")
            val socket = Script(prefix + listOf("NO DATA", "410D11", "7F 01 12"))
            val frames = source(socket).observe(target).toList()
            assertEquals(Reading.Missing(MissingReason.TEMPORARY), frames.first().readings[Signal.SPEED])
            assertEquals(Reading.Measured(17.0), frames[1].readings[Signal.SPEED])
            assertEquals(Reading.Missing(MissingReason.UNSUPPORTED), frames.last().readings[Signal.SPEED])
            assertEquals(3, socket.writes.count { it == "010D" })
        }
}
