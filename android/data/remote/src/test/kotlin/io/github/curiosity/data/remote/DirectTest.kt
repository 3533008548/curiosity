package io.github.curiosity.data.remote

import android.content.Context
import io.github.curiosity.core.contracts.EditorFailure
import io.github.curiosity.core.model.CardRef
import io.github.curiosity.core.model.Conversation
import io.github.curiosity.core.model.Draft
import io.github.curiosity.core.model.Reply
import io.github.curiosity.core.model.Selection
import io.github.curiosity.core.model.Turn
import javax.crypto.KeyGenerator
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DirectTest {
    @Test fun requestContainsOnlyThePreviewAndTwoTurns() {
        val selection = Selection(CardRef("example",1),"a",0,1,"Python","one",listOf("cart = saved"),1,"[1]","SOURCE")
        val turns = List(3) { Turn(Draft(it.toString(),"q-$it"),Reply("answer-$it","test",3),500) }
        val data = payload(selection,Conversation(Draft("private-id","next"),turns),"rules").decodeToString()
        for (excluded in listOf("SOURCE","private-id","q-0","answer-0","Authorization")) assertFalse(data.contains(excluded))
        val obj = JSONObject(data)
        assertEquals("deepseek-flash",obj.getString("model"))
        assertEquals("disabled",obj.getJSONObject("thinking").getString("type"))
        assertTrue(obj.getJSONObject("stream_options").getBoolean("include_usage"))
        val messages = obj.getJSONArray("messages")
        assertEquals(7,messages.length())
        assertEquals("本次实验\n" + selection.preview(),messages.getJSONObject(1).getString("content"))
        assertEquals("answer-2",messages.getJSONObject(5).getString("content"))
        assertEquals("自由\nnext",messages.getJSONObject(6).getString("content"))
    }

    @Test fun acceptsOnlyFinalCompleteProviderStreamsAndIgnoresReasoning() {
        val text = """data: {"choices":[{"delta":{"content":"值","reasoning_content":"hidden"},"finish_reason":null}],"usage":null}"""
        val done = """data: {"choices":[{"delta":{},"finish_reason":"stop"}],"usage":{"prompt_tokens":3,"completion_tokens":2}}"""
        fun parse(vararg rows: String): Reply {
            val sequence = rows.iterator()
            return parseStream({ if (sequence.hasNext()) sequence.next() else null }) { assertFalse(it.contains("hidden")) }
        }
        assertEquals(Reply("值值","deepseek-flash",5),parse(": keep-alive","",text,text,done,"data: [DONE]"))
        assertTrue(runCatching { parse(text) }.isFailure)
        assertTrue(runCatching { parse(text,done) }.isFailure)
        assertTrue(runCatching { parse(text,done.replace("stop","length"),"data: [DONE]") }.isFailure)
        assertTrue(runCatching { parse(text,"data: [DONE]") }.isFailure)
        for (code in listOf(302,401,402,403,422,429,500)) {
            assertTrue(runCatching { status(code) }.exceptionOrNull() is EditorFailure)
        }
    }

    @Test fun authenticatedStorageRoundTripAndFailureOnDamagedData() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val original = "test-only-credential".toByteArray()
        val sealed = seal(original,key)
        assertFalse(sealed.contentEquals(seal(original,key)))
        assertArrayEquals(original,unseal(sealed,key))
        sealed[sealed.lastIndex] = (sealed.last().toInt() xor 1).toByte()
        assertTrue(runCatching { unseal(sealed,key) }.isFailure)
        assertFalse(DeviceCredential.valid("Bearer invalid"))
        assertFalse(DeviceCredential.valid("sk-\n" + "a".repeat(20)))
        assertTrue(DeviceCredential.valid("sk-" + "x".repeat(32)))
    }

    @Test fun quotaHoldsAcrossNewInstancesAndRollsOver() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("limit",Context.MODE_PRIVATE)
        val day = "2026-12-24"
        repeat(20) { DailyLimit(prefs).reserve(day) }
        assertTrue(runCatching { DailyLimit(prefs).reserve(day) }.exceptionOrNull() is EditorFailure)
        val next = "2026-12-25"
        DailyLimit(prefs).reserve(next)
        assertEquals(1,DailyLimit(prefs).used(next))
    }
}
