package io.github.curiosity.feature.editor

import io.github.curiosity.core.contracts.Conversations
import io.github.curiosity.core.contracts.EditorFailure
import io.github.curiosity.core.contracts.EditorGateway
import io.github.curiosity.core.model.CardRef
import io.github.curiosity.core.model.Conversation
import io.github.curiosity.core.model.Reply
import io.github.curiosity.core.model.Selection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EditorModelTest {
    private val main = StandardTestDispatcher()
    private val s = Selection(CardRef("copy", 1), "a", 0, 1, "Python", "first", listOf("cart"), null, "ok", "")
    private val saved = mutableMapOf<String, Conversation>()
    private val db = object : Conversations {
        override suspend fun read(selection: Selection) = saved[selection.key]
        override suspend fun save(selection: Selection, value: Conversation) { saved[selection.key] = value }
    }
    private fun idle() = main.scheduler.runCurrent()
    @Before fun start() = Dispatchers.setMain(main)
    @After fun stop() = Dispatchers.resetMain()

    @Test fun retryUsesSameIdOnlyCompletesOnceAndPassesSameContext() {
        val requests = mutableListOf<Conversation>()
        val model = EditorModel(db, EditorGateway { selection, thread, _ ->
            assertEquals(s, selection)
            requests += thread
            if (requests.size == 1) throw EditorFailure("offline")
            Reply("answer", "fixture", 3)
        })
        model.open(s); idle()
        model.edit("这一句干吗的"); model.send(); idle()
        assertEquals("offline", model.view.value.error)
        assertEquals("这一句干吗的", saved[s.key]?.draft?.text)
        repeat(8) { model.send() }; idle()
        assertEquals(2, requests.size)
        assertEquals(requests.first().draft.id, requests.last().draft.id)
        assertEquals(1, saved[s.key]?.turns?.size)
        model.close()
        model.open(s.copy(example = "other")); idle()
        assertTrue(model.view.value.thread!!.turns.isEmpty())
        model.edit("另一个"); model.close(); model.open(s); idle()
        model.edit("删了会怎样"); model.send(); idle()
        assertEquals("这一句干吗的", requests.last().context.single().question.text)
        assertEquals(2, saved[s.key]?.turns?.size)
    }

    @Test fun cancelAndTimeoutKeepDraftAndDiscardPartial() {
        val model = EditorModel(db, EditorGateway { _, _, emit ->
            emit("half"); awaitCancellation()
        })
        model.open(s); idle()
        model.edit("draft"); model.send(); idle()
        assertEquals("half", model.view.value.partial)
        model.stop(); idle()
        assertFalse(model.view.value.busy)
        assertEquals("", model.view.value.partial)
        model.send(); idle()
        main.scheduler.advanceTimeBy(56_000); idle()
        assertTrue(model.view.value.error!!.contains("超时"))
        model.close(); model.open(s); idle()
        assertEquals("draft", model.view.value.thread!!.draft.text)
        assertTrue(saved[s.key]!!.turns.isEmpty())
    }
}
