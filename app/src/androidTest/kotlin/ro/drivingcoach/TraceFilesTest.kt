package ro.drivingcoach

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ro.drivingcoach.core.application.TraceBuffer
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.StandardRead
import java.io.File

class TraceFilesTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val directory = File(context.cacheDir, "trace-files-test")

    @Before
    fun clean() {
        directory.deleteRecursively()
    }

    @After
    fun remove() {
        directory.deleteRecursively()
    }

    private fun frames(count: Int): List<ro.drivingcoach.core.application.TraceFrame> {
        val buffer = TraceBuffer()
        repeat(count) { buffer.recordPoll(StandardRead.VEHICLE_SPEED, Reading.Measured(30.0 + it), 1_000L + it * 100, 20) }
        return buffer.snapshot()
    }

    @Test
    fun draftsAreStoredPrivatelyReadBackIntactAndNeverOverwritten() {
        val files = TraceFiles(directory)
        assertEquals(TraceFiles.Saved.EMPTY, files.save(emptyList(), "20260101-000000"))
        assertEquals(TraceFiles.Saved.OK, files.save(frames(3), "20260101-000000"))
        assertEquals(TraceFiles.Saved.OK, files.save(frames(4), "20260101-000000"))
        assertEquals(listOf("trace-20260101-000000-1.json", "trace-20260101-000000.json"), files.names())
        assertNotNull(files.read("trace-20260101-000000.json"))
        assertTrue(files.names().none { it.endsWith(".part") })
    }

    @Test
    fun aChangedFileAndUnsafeNamesAreRefused() {
        val files = TraceFiles(directory)
        files.save(frames(2), "a")
        val name = files.names().single()
        File(directory, name).writeText(File(directory, name).readText().replace("\"t\":0", "\"t\":5"))
        assertNull(files.read(name))
        assertNull(files.read("../x.json"))
        assertFalse(files.delete("../x.json"))
        assertTrue(files.delete(name))
    }

    @Test
    fun theOldestDraftsAreRemovedAtTheLimit() {
        val files = TraceFiles(directory, limit = 2)
        listOf("1", "2", "3").forEach { files.save(frames(1), it) }
        assertEquals(listOf("trace-3.json", "trace-2.json"), files.names())
        files.deleteAll()
        assertTrue(files.names().isEmpty())
    }

    @Test
    fun oversizedDraftsAreRefusedWithoutWritingAnything() {
        val files = TraceFiles(directory, maxBytes = 1_024)
        assertEquals(TraceFiles.Saved.TOO_LARGE, files.save(frames(50), "big"))
        assertTrue(files.names().isEmpty())
    }

    @Test
    fun aLabelledDraftReadsBackWithItsLabelAndFrames() {
        val files = TraceFiles(directory)
        assertEquals(TraceFiles.Saved.OK, files.save(frames(3), "lab", ro.drivingcoach.core.application.DraftLabel.PARKED))
        val text = files.read("trace-lab.json")!!
        assertEquals(
            ro.drivingcoach.core.application.DraftLabel.PARKED,
            ro.drivingcoach.core.application.DraftExporter
                .label(text),
        )
        assertEquals(
            3,
            ro.drivingcoach.core.application.DraftExporter
                .parse(text)!!
                .size,
        )
    }
}
