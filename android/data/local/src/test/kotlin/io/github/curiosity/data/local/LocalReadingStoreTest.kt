package io.github.curiosity.data.local

import android.content.Context
import io.github.curiosity.core.model.Action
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocalReadingStoreTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var db: ReaderDatabase

    private fun asset() = context.assets.open("dict-get.json").bufferedReader().use { it.readText() }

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
        val store = LocalReadingStore(db, ::asset)
        val initial = store.open()
        assertEquals("\"匿名\"", initial.example.result)
        assertEquals(Progress("missing"), initial.progress)
        val changed = Progress("none", Page.COMPARISON, true)
        store.save(initial.card.ref, changed, Action.BOOKMARK)
        db.close()

        db = ReaderDatabase.open(context)
        val restored = LocalReadingStore(db, ::asset).open()
        assertEquals(initial.card, restored.card)
        assertEquals(changed, restored.progress)
        assertEquals("None", restored.example.result)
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
        val store = LocalReadingStore(db, ::asset)
        val original = store.open()
        db.openHelper.writableDatabase.execSQL(
            """CREATE TRIGGER fail_event BEFORE INSERT ON reading_events
                BEGIN SELECT RAISE(ABORT, 'simulated write error'); END""",
        )
        val result = runCatching {
            store.save(original.card.ref, original.progress.copy(bookmarked = true), Action.BOOKMARK)
        }
        assertTrue(result.isFailure)
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_event")
        assertEquals(original, store.open())
    }

    @Test
    fun rejectsChangedContentAtSameRevisionAndUnknownTemplates() = runBlocking(Dispatchers.IO) {
        val original = LocalReadingStore(db, ::asset).open()
        val rewritten = asset().replace("入门", "进阶")
        assertTrue(runCatching { LocalReadingStore(db) { rewritten }.open() }.isFailure)
        assertTrue(runCatching { decodeCard(asset().replace("code-compare", "script")) }.isFailure)
        assertEquals(original, LocalReadingStore(db, ::asset).open())
    }
}
