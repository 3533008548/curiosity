package io.github.curiosity.data.local

import android.content.Context
import io.github.curiosity.core.contracts.Archive
import io.github.curiosity.core.contracts.Conversations
import io.github.curiosity.core.contracts.ReadingStore
import io.github.curiosity.core.model.Conversation
import io.github.curiosity.core.model.Draft
import io.github.curiosity.core.model.IntentMode
import io.github.curiosity.core.model.Reply
import io.github.curiosity.core.model.Selection
import io.github.curiosity.core.model.Turn
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class DeviceStore(context: Context) {
    private val app = context.applicationContext
    private val db by lazy { ReaderDatabase.open(app) }
    val reading: ReadingStore by lazy { LocalReadingStore(db) { bundledIssue(app) } }
    val conversations: Conversations by lazy { LocalConversations(db) }
    val archive: Archive by lazy { LocalArchive(db) { bundledIssue(app) } }
}

internal fun encode(thread: Conversation): String {
    fun Draft.json() = JSONObject().put("id", id).put("text", text).put("mode", mode.name)
    val turns = JSONArray()
    for (t in thread.turns) turns.put(JSONObject().put("question", t.question.json()).put("answer", t.answer.text)
        .put("model", t.answer.model).put("tokens", t.answer.tokens).put("ms", t.timeMillis))
    return JSONObject().put("draft", thread.draft.json()).put("turns", turns).toString()
}

internal fun decode(value: String): Conversation {
    fun JSONObject.draft(): Draft {
        val id = getString("id")
        require(UUID.fromString(id).toString() == id && getString("text").length <= 600)
        return Draft(id, getString("text"), IntentMode.valueOf(getString("mode")))
    }
    val json = JSONObject(value)
    val turns = json.getJSONArray("turns")
    val draft = json.getJSONObject("draft").draft()
    val ids = mutableSetOf(draft.id)
    val history = List(turns.length()) { i ->
        with(turns.getJSONObject(i)) {
            val question = getJSONObject("question").draft()
            require(question.text.isNotBlank() && ids.add(question.id))
            val answer = Reply(getString("answer"), getString("model"), getInt("tokens"))
            require(answer.text.length in 1..6000 && answer.model.length in 1..100 && answer.tokens >= 0)
            Turn(question, answer, getLong("ms"))
        }
    }
    return Conversation(draft, history)
}

internal class LocalConversations(private val db: ReaderDatabase) : Conversations {
    override suspend fun read(selection: Selection) = withContext(Dispatchers.IO) {
        db.conversations().get(selection.key)?.let(::decode)
    }
    override suspend fun save(selection: Selection, value: Conversation) = withContext(Dispatchers.IO) {
        db.conversations().save(ConversationRow(selection.key, encode(value)))
    }
}
