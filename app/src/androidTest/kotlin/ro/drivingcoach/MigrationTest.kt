package ro.drivingcoach

import android.database.sqlite.SQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.drivingcoach.data.storage.CoachDatabase

// Builds a database at every committed schema version from its exported SQL, fills each table that has no foreign key with one
// synthetic row, then opens it with the current code. Room runs the chained auto migrations and rejects any schema mismatch.
class MigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val names = mutableListOf<String>()
    private var open: CoachDatabase? = null

    @After
    fun cleanup() {
        open?.close()
        names.forEach { context.deleteDatabase(it) }
    }

    private fun schema(version: Int): JSONObject =
        instrumentation.context.assets
            .open("ro.drivingcoach.data.storage.CoachDatabase/$version.json")
            .bufferedReader()
            .use { JSONObject(it.readText()).getJSONObject("database") }

    private fun table(
        sql: SQLiteDatabase,
        entity: JSONObject,
    ) {
        val name = entity.getString("tableName")
        sql.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", name))
        val indices = entity.optJSONArray("indices") ?: return
        for (i in 0 until indices.length()) {
            sql.execSQL(indices.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", name))
        }
    }

    private fun seed(
        sql: SQLiteDatabase,
        entity: JSONObject,
    ) {
        val fields = entity.getJSONArray("fields")
        val columns = (0 until fields.length()).map { fields.getJSONObject(it) }
        val values =
            columns.joinToString(",") {
                when (it.getString("affinity")) {
                    "INTEGER", "REAL" -> "1"
                    "BLOB" -> "x'01'"
                    else -> "'synthetic'"
                }
            }
        val names = columns.joinToString(",") { "`${it.getString("columnName")}`" }
        sql.execSQL("INSERT INTO `${entity.getString("tableName")}` ($names) VALUES ($values)")
    }

    private fun upgradeFrom(version: Int) {
        val old = schema(version)
        val file = "synthetic-upgrade-$version-${System.nanoTime()}.db"
        names += file
        val entities = old.getJSONArray("entities")
        val seeded = mutableListOf<String>()
        context.openOrCreateDatabase(file, 0, null).use { sql ->
            for (index in 0 until entities.length()) table(sql, entities.getJSONObject(index))
            for (index in 0 until entities.length()) {
                val entity = entities.getJSONObject(index)
                if (entity.optJSONArray("foreignKeys")?.length().let { it == null || it == 0 }) {
                    seed(sql, entity)
                    seeded += entity.getString("tableName")
                }
            }
            sql.version = version
        }
        assertTrue("version $version has no seedable table", seeded.isNotEmpty())
        val db = CoachDatabase.open(context, file)
        open = db
        val sql = db.openHelper.writableDatabase
        assertEquals(7, sql.version)
        for (name in seeded) {
            sql.query("SELECT COUNT(*) FROM `$name`").use {
                assertTrue(it.moveToFirst())
                assertEquals("rows kept in $name after upgrade from $version", 1, it.getInt(0))
            }
        }
        val current = schema(7).getJSONArray("entities")
        for (index in 0 until current.length()) {
            val name = current.getJSONObject(index).getString("tableName")
            sql.query("SELECT COUNT(*) FROM `$name`").use { assertTrue("missing table $name", it.moveToFirst()) }
        }
        sql.query("PRAGMA foreign_key_check").use { assertEquals("foreign key violations after upgrade from $version", 0, it.count) }
        db.close()
        open = null
    }

    @Test
    fun everyPreviousSchemaUpgradesToTheCurrentOneAndKeepsItsRows() {
        for (version in 1..6) upgradeFrom(version)
    }

    @Test
    fun schemaFilesCoverEveryVersionUpToTheCurrentOne() {
        for (version in 1..7) assertEquals(version, schema(version).getInt("version"))
    }
}
