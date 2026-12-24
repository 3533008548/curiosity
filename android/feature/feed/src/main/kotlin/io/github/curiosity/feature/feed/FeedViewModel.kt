package io.github.curiosity.feature.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.curiosity.core.contracts.ReadingStore
import io.github.curiosity.core.model.Action
import io.github.curiosity.core.model.Page
import io.github.curiosity.core.model.Progress
import io.github.curiosity.core.model.Reading
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class FeedState(val reading: Reading? = null, val error: String? = null)

internal class FeedViewModel(private val store: ReadingStore) : ViewModel() {
    private val mutableState = MutableStateFlow(FeedState())
    val state = mutableState.asStateFlow()
    private val writer = Mutex()

    init {
        load()
    }

    fun load() = viewModelScope.launch {
        writer.withLock {
            mutableState.value = FeedState()
            try {
                mutableState.value = FeedState(store.open())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = FeedState(error = "暂时读不到这张卡，请检查本机存储后重试。")
            }
        }
    }

    fun select(id: String) = change(Action.SELECT_INPUT) { copy(exampleId = id) }

    fun turn(page: Page) = change(Action.TURN_PAGE) { copy(page = page) }

    fun bookmark(enabled: Boolean) = change(if (enabled) Action.BOOKMARK else Action.REMOVE_BOOKMARK) {
        copy(bookmarked = enabled)
    }

    fun explain() = change(Action.EXPLAIN) { this }

    fun openBookmark() = change(Action.OPEN_BOOKMARK) { this }

    // Each edit starts from the last committed state, including rapid taps during a Room write.
    private fun change(action: Action, transform: Progress.() -> Progress) = viewModelScope.launch {
        writer.withLock {
            val reading = mutableState.value.reading ?: return@withLock
            val next = reading.progress.transform()
            if (next == reading.progress && action != Action.EXPLAIN && action != Action.OPEN_BOOKMARK) {
                return@withLock
            }
            if (reading.card.examples.none { it.id == next.exampleId }) return@withLock
            try {
                store.save(reading.card.ref, next, action)
                mutableState.value = FeedState(reading.copy(progress = next))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = FeedState(reading, "这次操作未保存，请检查本机空间后再试。")
            }
        }
    }
}
