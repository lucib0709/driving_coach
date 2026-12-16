package ro.drivingcoach.data.obd

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.core.domain.StandardRead
import kotlin.random.Random

// Replays bytes one at a time, yielding between bytes to model split delivery.
class ScriptedByteSource(
    private val bytes: ByteArray,
) : ByteSource {
    private var index = 0

    override suspend fun next(): Int {
        yield()
        if (index >= bytes.size) return -1
        return bytes[index++].toInt() and 0xFF
    }
}

class StalledByteSource : ByteSource {
    private val never = CompletableDeferred<Int>()

    override suspend fun next(): Int = never.await()
}

class ElmExchangeTest {
    private val speed = StandardRead.VEHICLE_SPEED
    private val headersOff = ElmExchange(headersOn = false, allowedResponders = emptySet())
    private val headersOn = ElmExchange(headersOn = true, allowedResponders = setOf("7E8", "7E9"))

    private fun bytes(text: String) = text.toByteArray(Charsets.US_ASCII)

    private suspend fun outcome(
        exchange: ElmExchange,
        request: StandardRead,
        text: String,
    ) = exchange.run(request, ScriptedByteSource(bytes(text)), timeoutMillis = 1_000)

    @Test
    fun everySplitOfTheSameReplyYieldsTheSameOutcome() =
        runTest {
            val reply = "010D\r41 0D 3C\r>"
            val expected = outcome(headersOff, speed, reply)
            assertTrue(expected is ElmOutcome.Positive)
            for (split in 0..reply.length) {
                val exchange = ElmExchange(headersOn = false, allowedResponders = emptySet())
                val parts = listOf(reply.substring(0, split), reply.substring(split))
                val joined = parts.joinToString("")
                assertEquals(expected, outcome(exchange, speed, joined))
            }
        }

    @Test
    fun twoRespondersStayIsolatedWithHeaders() =
        runTest {
            val reply = outcome(headersOn, speed, "010D\r7E8 03 41 0D 3C\r7E9 03 41 0D 40\r>") as ElmOutcome.Positive
            assertEquals(setOf("7E8", "7E9"), reply.responses.keys)
            assertEquals(0x3C, reply.responses.getValue("7E8")[2].toInt())
            assertEquals(0x40, reply.responses.getValue("7E9")[2].toInt())
        }

    @Test
    fun unknownOrDuplicateResponderIsRejected() =
        runTest {
            assertTrue(outcome(headersOn, speed, "010D\r7EA 03 41 0D 3C\r>") is ElmOutcome.Malformed)
            assertTrue(outcome(headersOn, speed, "010D\r7E8 03 41 0D 3C\r7E8 03 41 0D 40\r>") is ElmOutcome.Malformed)
        }

    @Test
    fun staleOrMismatchedReplyCannotSatisfyTheNextRequest() =
        runTest {
            // A late RPM reply must not complete a vehicle-speed request.
            assertTrue(outcome(headersOff, speed, "010D\r41 0C 1A F8\r>") is ElmOutcome.Malformed)
            // An echo for another request is rejected before any payload is trusted.
            assertTrue(outcome(headersOff, speed, "010C\r41 0D 3C\r>") is ElmOutcome.Malformed)
            // A reply whose service byte is wrong is never trusted.
            assertTrue(outcome(headersOff, speed, "010D\r42 0D 3C\r>") is ElmOutcome.Malformed)
        }

    @Test
    fun adapterStatusesAreDistinctAndNeverPositive() =
        runTest {
            assertEquals(ElmOutcome.NoData, outcome(headersOff, speed, "010D\rNO DATA\r>"))
            assertEquals(ElmOutcome.Stopped, outcome(headersOff, speed, "010D\rSTOPPED\r>"))
            assertEquals(ElmOutcome.AdapterError("?"), outcome(headersOff, speed, "010D\r?\r>"))
            assertTrue(outcome(headersOn, speed, "010D\rSEARCHING...\rCAN ERROR\r>") is ElmOutcome.AdapterError)
            assertTrue(outcome(headersOff, speed, "UNABLE TO CONNECT\r>") is ElmOutcome.AdapterError)
        }

    @Test
    fun negativeResponseIsReportedWithoutGrantingAuthority() =
        runTest {
            assertEquals(ElmOutcome.Negative(0x12), outcome(headersOff, speed, "010D\r7F 01 12\r>"))
            assertTrue(outcome(headersOff, speed, "010D\r7F 02 12\r>") is ElmOutcome.Malformed)
        }

    @Test
    fun malformedBytesAndLengthsAreRejected() =
        runTest {
            assertTrue(outcome(headersOff, speed, "010D\r41 0D 3\r>") is ElmOutcome.Malformed)
            assertTrue(outcome(headersOn, speed, "010D\r7E8 05 41 0D 3C\r>") is ElmOutcome.Malformed)
            assertTrue(outcome(headersOn, speed, "010D\r7E8 03 41 0D 3C\r7E9 03 41 0D\r>") is ElmOutcome.Malformed)
        }

    @Test
    fun oversizedReplyIsDrainedAndTheNextExchangeStartsClean() =
        runTest {
            val small = ElmExchange(maxBytes = 12, headersOn = false, allowedResponders = emptySet())
            val oversized = "010D\r41 0D 3C 00 00 00 00 00 00 00 00\r>"
            assertEquals(ElmOutcome.Overflow, outcome(small, speed, oversized))
            assertTrue(outcome(small, speed, "010D\r41 0D\r>") is ElmOutcome.Positive)
        }

    @Test
    fun linkClosedBeforePromptIsDistinctFromTimeout() =
        runTest {
            val closed =
                ElmExchange(
                    headersOn = false,
                    allowedResponders = emptySet(),
                ).run(speed, ScriptedByteSource(bytes("010D\r41")), 1_000)
            assertEquals(ElmOutcome.Closed, closed)
            val timedOut = headersOff.run(speed, StalledByteSource(), timeoutMillis = 2_000)
            assertEquals(ElmOutcome.Timeout, timedOut)
        }

    @Test
    fun cancellationDuringReadPropagatesAndReleasesTheExchange() =
        runTest {
            val job = launch { headersOff.run(speed, StalledByteSource(), timeoutMillis = 60_000) }
            yield()
            job.cancelAndJoin()
            assertTrue(job.isCancelled)
            // The gate is released after cancellation, so the next exchange completes normally.
            assertTrue(outcome(headersOff, speed, "010D\r41 0D 3C\r>") is ElmOutcome.Positive)
        }

    @Test
    fun randomReplyBytesNeverProduceAPositiveForAnotherService() =
        runTest {
            val random = Random(11)
            val alphabet = "0123456789ABCDEF \r\n>?"
            repeat(3_000) {
                val text =
                    buildString {
                        repeat(random.nextInt(1, 40)) { append(alphabet[random.nextInt(alphabet.length)]) }
                        append('>')
                    }
                val result = outcome(headersOff, speed, "010D\r" + text)
                if (result is ElmOutcome.Positive) {
                    val payload = result.responses.getValue(null)
                    assertEquals(0x41.toByte(), payload[0])
                    assertEquals(0x0D.toByte(), payload[1])
                }
            }
        }

    @Test
    fun cancellationCompletesTheDeferredWithoutLeakingState() =
        runTest {
            val pending = async { headersOff.run(speed, StalledByteSource(), timeoutMillis = 10_000) }
            yield()
            pending.cancel()
            var cancelled = false
            try {
                pending.await()
            } catch (expected: CancellationException) {
                cancelled = true
            }
            assertTrue(cancelled)
        }
}
