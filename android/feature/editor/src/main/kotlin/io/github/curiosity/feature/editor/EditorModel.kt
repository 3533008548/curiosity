package io.github.curiosity.feature.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.curiosity.core.contracts.Conversations
import io.github.curiosity.core.contracts.EditorFailure
import io.github.curiosity.core.contracts.EditorGateway
import io.github.curiosity.core.model.Conversation
import io.github.curiosity.core.model.Draft
import io.github.curiosity.core.model.IntentMode
import io.github.curiosity.core.model.Selection
import io.github.curiosity.core.model.Turn
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

internal data class EditorState(
    val selection: Selection? = null, val thread: Conversation? = null,
    val busy: Boolean = false, val partial: String = "", val error: String? = null,
)

class EditorModel(private val store: Conversations, private val gateway: EditorGateway) : ViewModel() {
    private val state = MutableStateFlow(EditorState())
    internal val view = state.asStateFlow()
    private val writes = Mutex()
    private var work: Job? = null
    @Volatile private var generation = 0L
    private fun fresh() = Draft(UUID.randomUUID().toString())

    fun open(s: Selection) {
        close()
        state.value = EditorState(selection = s)
        work = viewModelScope.launch {
            try {
                val saved = writes.withLock { store.read(s) }
                state.value = EditorState(s, saved ?: Conversation(fresh()))
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { state.value = EditorState(s, error = "暂时读不到本机对话，请重新打开") }
        }
    }

    fun close() {
        generation++
        work?.cancel()
        state.value = EditorState()
    }

    internal fun edit(text: String, mode: IntentMode = IntentMode.FREE) {
        val now = state.value
        val s = now.selection ?: return
        val thread = now.thread ?: return
        if (now.busy || text.length > 600) return
        val next = thread.copy(draft = fresh().copy(text = text, mode = mode))
        state.value = EditorState(s, next)
        save(s, next)
    }

    private fun save(s: Selection, thread: Conversation) {
        val session = generation
        viewModelScope.launch {
            try {
                writes.withLock { store.save(s, thread) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                if (generation == session) state.update { it.copy(error = "本机存储失败，请检查可用空间") }
            }
        }
    }

    internal fun stop() {
        if (!state.value.busy) return
        generation++
        work?.cancel()
        state.update { it.copy(busy = false, partial = "", error = "已停止，草稿仍在") }
    }

    internal fun send() {
        val now = state.value
        val s = now.selection ?: return
        val thread = now.thread ?: return
        if (now.busy || thread.draft.text.isBlank()) return
        val session = ++generation
        state.value = EditorState(s, thread, busy = true)
        work = viewModelScope.launch {
            try {
                writes.withLock { store.save(s, thread) }
                val answer = withTimeout(55_000) {
                    gateway.ask(s, thread) { part ->
                        state.update { if (session == generation && it.busy) it.copy(partial = part) else it }
                    }
                }
                if (session != generation) return@launch
                val next = Conversation(fresh(), thread.turns + Turn(thread.draft, answer, System.currentTimeMillis()))
                state.value = EditorState(s, next)
                save(s, next)
            } catch (_: TimeoutCancellationException) { fail(session, "等待超时，可重试") }
            catch (e: CancellationException) { throw e }
            catch (e: EditorFailure) { fail(session, e.reason) }
            catch (_: Exception) { fail(session, "未能完成本次追问，草稿仍在") }
        }
    }

    private fun fail(session: Long, message: String) {
        if (session == generation) state.update { it.copy(busy = false, partial = "", error = message) }
    }
}
