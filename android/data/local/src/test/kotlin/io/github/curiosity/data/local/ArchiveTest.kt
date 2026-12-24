package io.github.curiosity.data.local

import android.content.Context
import io.github.curiosity.core.model.Action
import io.github.curiosity.core.model.Conversation
import io.github.curiosity.core.model.Draft
import io.github.curiosity.core.model.IntentMode
import io.github.curiosity.core.model.Progress
import io.github.curiosity.core.model.Reply
import io.github.curiosity.core.model.Turn
import io.github.curiosity.core.model.selectLine
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArchiveTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private fun raw() = bundledIssue(context)
    private fun draft(text: String) = Draft(UUID.randomUUID().toString(), text, IntentMode.WALK)

    @Test fun archiveRoundTripRestoresSelectionDraftAndHistoryOnlyOnTheCorrectLine() = runBlocking(Dispatchers.IO) {
        context.deleteDatabase("reader.db")
        val db = ReaderDatabase.open(context)
        val reader = LocalReadingStore(db, ::raw)
        val store = LocalConversations(db)
        val archive = LocalArchive(db, ::raw)
        val original = reader.open()
        val a = original.readings[1]
        val s = a.selectLine(2)
        val turn = Turn(draft("为什么"), Reply("因为复制了列表", "test", 15), 20)
        val thread = Conversation(draft("删了会怎样"), listOf(turn))
        val favorite = a.progress.copy(bookmarked = true)
        reader.save(a.card.ref, favorite, Action.BOOKMARK)
        store.save(s, thread)
        val bytes = archive.export()
        assertFalse(bytes.decodeToString().contains("pairing"))
        store.save(s, Conversation(draft("后来输入")))
        reader.save(a.card.ref, a.progress, Action.REMOVE_BOOKMARK)
        val bad = JSONObject(bytes.decodeToString()).put("sha256", "bad").toString().toByteArray()
        assertTrue(runCatching { archive.restore(bad) }.isFailure)
        assertEquals("后来输入", store.read(s)?.draft?.text)
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER bad BEFORE INSERT ON conversations BEGIN SELECT RAISE(ABORT, 'stop'); END")
        assertTrue(runCatching { archive.restore(bytes) }.isFailure)
        assertEquals("后来输入", store.read(s)?.draft?.text)
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER bad")
        archive.restore(bytes)
        assertTrue(archive.check())
        assertTrue(archive.export().contentEquals(bytes))
        assertEquals(thread, store.read(s))
        assertNull(store.read(a.selectLine(3)))
        assertNull(store.read(a.copy(progress = Progress("alias")).selectLine(2)))
        assertNull(store.read(original.current.selectLine(2)))
        assertNull(store.read(s.copy(ref = s.ref.copy(revision = 2))))
        assertEquals(favorite, reader.open().current.progress)
        db.close()
    }

    @Test fun opensVersionTwoWithExistingBookmarkAndCreatesEmptyThread() = runBlocking(Dispatchers.IO) {
        context.deleteDatabase("reader.db")
        val file = java.io.File(System.getProperty("schemaDir"), "io.github.curiosity.data.local.ReaderDatabase/2.json")
        val tables = JSONObject(file.readText()).getJSONObject("database").getJSONArray("entities")
        context.openOrCreateDatabase("reader.db", Context.MODE_PRIVATE, null).use { sql ->
            repeat(tables.length()) { i ->
                val table = tables.getJSONObject(i)
                sql.execSQL(table.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName")))
            }
            sql.execSQL("INSERT INTO readings VALUES ('python.dict-get',1,?,'none','EXPERIMENT',1,0)",
                arrayOf(raw().first().replace("\r\n","\n").trim()))
            sql.execSQL("INSERT INTO reading_cursor VALUES ('python.dict-get',1,1)")
            sql.version = 2
        }
        val db = ReaderDatabase.open(context)
        val issue = LocalReadingStore(db, ::raw).open()
        assertTrue(issue.current.progress.bookmarked)
        assertEquals("none", issue.current.progress.exampleId)
        assertNull(LocalConversations(db).read(issue.current.selectLine(2)))
        assertTrue(LocalArchive(db, ::raw).check())
        db.close()
    }
}
