package io.github.curiosity.feature.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.curiosity.core.contracts.ReadingStore
import io.github.curiosity.core.model.Action
import io.github.curiosity.core.model.Issue
import io.github.curiosity.core.model.Page
import io.github.curiosity.core.model.Progress
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class FeedState(val issue: Issue? = null, val error: String? = null)

internal class FeedViewModel(private val store: ReadingStore) : ViewModel() {
    private val mutableState = MutableStateFlow(FeedState())
    val state = mutableState.asStateFlow()
    private val writer = Mutex()

    init { load() }

    fun load() = viewModelScope.launch {
        writer.withLock {
            mutableState.value = FeedState()
            try {
                mutableState.value = FeedState(store.open())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = FeedState(error = "暂时读不到本期内容，请检查本机存储后重试。")
            }
        }
    }

    fun visit(index: Int, via: Action = Action.EXPOSURE) = change(index, via) { this }

    fun select(index: Int, id: String) = change(index, Action.SELECT_INPUT) {
        if (id == exampleId) this else copy(exampleId = id, step = 0)
    }

    fun step(index: Int, delta: Int) = change(index, Action.STEP) { copy(step = step + delta) }

    fun turn(index: Int, page: Page) = change(index, Action.TURN_PAGE) { copy(page = page) }

    fun bookmark(index: Int, enabled: Boolean) =
        change(index, if (enabled) Action.BOOKMARK else Action.REMOVE_BOOKMARK) { copy(bookmarked = enabled) }

    // Capture the actual page at the gesture, not whichever item is current after a slow write.
    private fun change(index: Int, action: Action, edit: Progress.() -> Progress) = viewModelScope.launch {
        writer.withLock {
            val issue = mutableState.value.issue ?: return@withLock
            val reading = issue.readings.getOrNull(index) ?: return@withLock
            val next = reading.progress.edit()
            if (!reading.card.accepts(next)) return@withLock
            if (action == Action.EXPOSURE && issue.index == index) return@withLock
            if (next == reading.progress && action in edits) return@withLock
            try {
                store.save(reading.card.ref, next, action)
                val readings = issue.readings.toMutableList()
                readings[index] = reading.copy(progress = next)
                mutableState.value = FeedState(Issue(readings, index))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = FeedState(issue, "这次操作未保存，请检查本机空间后再试。")
            }
        }
    }

    private val edits = setOf(Action.SELECT_INPUT, Action.STEP, Action.BOOKMARK, Action.REMOVE_BOOKMARK, Action.TURN_PAGE)
}
