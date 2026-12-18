package ro.drivingcoach

import ro.drivingcoach.core.application.DraftExporter
import ro.drivingcoach.core.application.DraftLabel
import ro.drivingcoach.core.application.TraceFrame
import java.io.File

// Saved trace drafts live only in the app's private storage until the owner exports one through the document picker.
class TraceFiles(
    private val directory: File,
    private val limit: Int = 10,
    private val maxBytes: Long = 1_048_576,
) {
    init {
        require(limit in 1..50 && maxBytes in 1_024..8_388_608)
    }

    enum class Saved { OK, EMPTY, TOO_LARGE, FAILED }

    // Never overwrites: a name that is taken gets the next free suffix. The oldest files go once the limit is reached.
    fun save(
        frames: List<TraceFrame>,
        stamp: String,
        label: DraftLabel? = null,
    ): Saved {
        if (frames.isEmpty()) return Saved.EMPTY
        val text = DraftExporter.json(frames, label)
        if (text.toByteArray().size > maxBytes) return Saved.TOO_LARGE
        return try {
            check(directory.isDirectory || directory.mkdirs())
            val name = freeName(stamp) ?: return Saved.FAILED
            val target = File(directory, name)
            val partial = File(directory, "$name.part")
            partial.writeText(text)
            check(partial.renameTo(target))
            prune()
            Saved.OK
        } catch (_: java.io.IOException) {
            Saved.FAILED
        } catch (_: IllegalStateException) {
            Saved.FAILED
        }
    }

    fun names(): List<String> =
        directory
            .listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.endsWith(".json") && DraftExporter.safeFileName(it.name) != null }
            .map { it.name }
            .sortedByDescending { it.removeSuffix(".json") }

    // Returns the stored text only if it still carries a valid integrity digest. A file with changed frames is refused.
    fun read(name: String): String? {
        if (DraftExporter.safeFileName(name) == null) return null
        val file = File(directory, name)
        if (!file.isFile || file.length() > maxBytes) return null
        return try {
            file.readText().takeIf { DraftExporter.intact(it) }
        } catch (_: java.io.IOException) {
            null
        }
    }

    fun delete(name: String): Boolean = DraftExporter.safeFileName(name) != null && File(directory, name).delete()

    fun deleteAll() {
        directory
            .listFiles()
            .orEmpty()
            .filter { it.isFile }
            .forEach { it.delete() }
    }

    private fun freeName(stamp: String): String? {
        val base = "trace-$stamp"
        for (index in 0..99) {
            val name = if (index == 0) "$base.json" else "$base-$index.json"
            if (DraftExporter.safeFileName(name) == null) return null
            if (!File(directory, name).exists()) return name
        }
        return null
    }

    private fun prune() {
        names().drop(limit).forEach { File(directory, it).delete() }
    }
}
