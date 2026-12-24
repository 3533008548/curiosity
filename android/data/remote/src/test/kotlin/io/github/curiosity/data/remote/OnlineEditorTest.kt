package io.github.curiosity.data.remote

import io.github.curiosity.core.model.CardRef
import io.github.curiosity.core.model.Conversation
import io.github.curiosity.core.model.Draft
import io.github.curiosity.core.model.Reply
import io.github.curiosity.core.model.Selection
import io.github.curiosity.core.model.Turn
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnlineEditorTest {
    @Test fun minimalContextAndTwoTurns() {
        val selection = Selection(CardRef("example", 1), "a", 2, 1, "Java", "label",
            listOf("RAW"), null, "2", "SOURCE")
        val turns = List(3) { Turn(Draft(it.toString(), "question-$it"), Reply("answer-$it", "model", 8), 123) }
        val data = payload(selection, Conversation(Draft("rid", "next"), turns)).decodeToString()
        for (ignored in listOf("RAW", "SOURCE", "question-0", "answer-0", "model", "123")) assertFalse(data.contains(ignored))
        val json = JSONObject(data)
        assertEquals(2, json.getJSONArray("history").length())
        assertEquals(2, json.getInt("step"))
        assertEquals(1, json.getInt("line"))
    }

    @Test fun noPartialOrWrongReplyCanFinish() {
        fun parse(vararg lines: String): Reply {
            val it = lines.iterator()
            return parseReply("ok", { if (it.hasNext()) it.next() else null }, {})
        }
        val text = """{"delta":"hello"}"""
        val done = """{"model":"demo","done":"ok","usage":{"prompt_tokens":2,"completion_tokens":1}}"""
        assertEquals(Reply("hellohello", "demo", 3), parse(text,text,done))
        assertTrue(runCatching { parse(text) }.isFailure)
        assertTrue(runCatching { parse(text, done.replace("ok\"", "other\"")) }.isFailure)
        assertTrue(runCatching { parse(text, """{"error":"quota"}""") }.isFailure)
    }
}
