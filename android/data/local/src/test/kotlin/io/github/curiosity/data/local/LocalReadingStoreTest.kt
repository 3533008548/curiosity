package io.github.curiosity.data.local

import android.content.Context
import io.github.curiosity.core.model.Action
import io.github.curiosity.core.model.Code
import io.github.curiosity.core.model.Page
import io.github.curiosity.core.model.Progress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONObject
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocalReadingStoreTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var db: ReaderDatabase

    private fun assets() = bundledIssue(context)
    private fun asset() = assets().first()

    @Before
    fun start() {
        context.deleteDatabase("reader.db")
        db = ReaderDatabase.open(context)
    }

    @After
    fun close() {
        db.close()
    }

    @Test
    fun bundledCardAndFavoriteSurviveDatabaseReopen() = runBlocking(Dispatchers.IO) {
        val store = LocalReadingStore(db, ::assets)
        val initial = store.open().current
        assertEquals("\"匿名\"", (initial.card.body as Code).example("missing").result)
        assertEquals(Progress("missing"), initial.progress)
        val changed = Progress("none", Page.COMPARISON, true)
        store.save(initial.card.ref, changed, Action.BOOKMARK)
        db.close()

        db = ReaderDatabase.open(context)
        val restored = LocalReadingStore(db, ::assets).open().current
        assertEquals(initial.card, restored.card)
        assertEquals(changed, restored.progress)
        assertEquals("None", (restored.card.body as Code).example(restored.progress.exampleId).result)
        db.openHelper.readableDatabase.query(
            "SELECT COUNT(DISTINCT eventId), COUNT(DISTINCT batchId), SUM(origin = 'USER') FROM reading_events",
        ).use {
            assertTrue(it.moveToFirst())
            assertEquals(3, it.getInt(0))
            assertEquals(2, it.getInt(1))
            assertEquals(1, it.getInt(2))
        }
    }

    @Test
    fun failedEventRollsBackFavorite() = runBlocking(Dispatchers.IO) {
        val store = LocalReadingStore(db, ::assets)
        val original = store.open()
        db.openHelper.writableDatabase.execSQL(
            """CREATE TRIGGER fail_event BEFORE INSERT ON reading_events
                BEGIN SELECT RAISE(ABORT, 'simulated write error'); END""",
        )
        val result = runCatching {
            val other = original.readings[1]
            store.save(other.card.ref, other.progress.copy(bookmarked = true), Action.BOOKMARK)
        }
        assertTrue(result.isFailure)
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_event")
        assertEquals(original, store.open())
    }

    @Test
    fun rejectsChangedContentAtSameRevisionAndUnknownTemplates() = runBlocking(Dispatchers.IO) {
        val original = LocalReadingStore(db, ::assets).open()
        val rewritten = asset().replace("入门", "进阶")
        assertTrue(runCatching { LocalReadingStore(db) { listOf(rewritten) }.open() }.isFailure)
        assertTrue(runCatching { decodeCard(asset().replace("code-compare", "script")) }.isFailure)
        assertEquals(original, LocalReadingStore(db, ::assets).open())
    }

    @Test
    fun migratesActualV1SchemaWithBookmarksAndHistory() = runBlocking(Dispatchers.IO) {
        db.close()
        val file = java.io.File(System.getProperty("schemaDir"), "io.github.curiosity.data.local.ReaderDatabase/1.json")
        val schema = JSONObject(file.readText()).getJSONObject("database")
        context.openOrCreateDatabase("reader.db", Context.MODE_PRIVATE, null).use { legacy ->
            val entities = schema.getJSONArray("entities")
            repeat(entities.length()) {
                val table = entities.getJSONObject(it)
                legacy.execSQL(table.getString("createSql")
                    .replace("${'$'}{TABLE_NAME}", table.getString("tableName")))
            }
            legacy.execSQL(
                "INSERT INTO readings VALUES ('python.dict-get',1,?,'none','COMPARISON',1)",
                arrayOf(asset().replace("\r\n", "\n").trim()),
            )
            legacy.execSQL(
                """INSERT INTO reading_events VALUES
                    ('old',1,5,'UTC','trial',0,'FIRST_ISSUE','USER','python.dict-get',1,'BOOKMARK','none','COMPARISON')""",
            )
            legacy.version = 1
        }
        db = ReaderDatabase.open(context)
        val migrated = LocalReadingStore(db, ::assets).open()
        assertEquals(12, migrated.readings.size)
        assertEquals(Progress("none", Page.COMPARISON, true), migrated.current.progress)
        db.openHelper.readableDatabase.query(
            "SELECT COUNT(*), SUM(schemaVersion = 1 AND eventId = 'old' AND step = 0) FROM reading_events",
        ).use {
            assertTrue(it.moveToFirst())
            assertEquals(2, it.getInt(0))
            assertEquals(1, it.getInt(1))
        }
    }

    @Test
    fun remembersStepsAndMultipleFavoritesByRefEvenWhenReordered() = runBlocking(Dispatchers.IO) {
        val store = LocalReadingStore(db, ::assets)
        val issue = store.open()
        val bug = issue.readings[3].card
        store.save(issue.current.card.ref, Progress("none", bookmarked = true), Action.BOOKMARK)
        val step = Progress("locked", bookmarked = true, step = 4)
        store.save(bug.ref, step, Action.OPEN_INDEX)
        assertTrue(runCatching { store.save(bug.ref, step.copy(step = 7), Action.STEP) }.isFailure)
        assertTrue(runCatching { store.save(bug.ref, Progress("none"), Action.SELECT_INPUT) }.isFailure)
        db.close()
        db = ReaderDatabase.open(context)
        val restored = LocalReadingStore(db) { assets().reversed() }.open()
        assertEquals(8, restored.index)
        assertEquals(step, restored.current.progress)
        assertEquals(2, restored.readings.count { it.progress.bookmarked })
        assertEquals("none", restored.readings.last().progress.exampleId)
        db.openHelper.readableDatabase.query(
            "SELECT position, step FROM reading_events WHERE action='EXPOSURE' ORDER BY rowid",
        ).use {
            assertEquals(3, it.count)
            assertTrue(it.moveToLast())
            assertEquals(8, it.getInt(0))
            assertEquals(4, it.getInt(1))
        }
    }
}
