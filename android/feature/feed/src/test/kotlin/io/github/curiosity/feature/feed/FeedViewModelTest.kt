package io.github.curiosity.feature.feed

import io.github.curiosity.core.model.Action
import io.github.curiosity.core.model.Page
import io.github.curiosity.core.model.Progress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = FakeReadingStore()

    @Before
    fun start() = Dispatchers.setMain(dispatcher)

    @After
    fun stop() = Dispatchers.resetMain()

    @Test
    fun rapidEditsAndThirtyTurnsPreserveInputAndBookmark() {
        val model = FeedViewModel(store)
        model.select("none")
        model.bookmark(true)
        repeat(30) {
            model.turn(if (it % 2 == 0) Page.COMPARISON else Page.EXPERIMENT)
        }
        model.explain()
        model.openBookmark()
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(Progress("none", Page.EXPERIMENT, true), store.reading.progress)
        assertEquals(30, store.actions.count { it == Action.TURN_PAGE })
        assertEquals(listOf(Action.EXPLAIN, Action.OPEN_BOOKMARK), store.actions.takeLast(2))
        val reopened = FeedViewModel(store)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(store.reading, reopened.state.value.reading)
    }

    @Test
    fun failedWriteNeverShowsSavedStateAndCanRetry() {
        val model = FeedViewModel(store)
        dispatcher.scheduler.advanceUntilIdle()
        store.fail = true
        model.bookmark(true)
        dispatcher.scheduler.advanceUntilIdle()
        assertNotNull(model.state.value.error)
        assertEquals(false, model.state.value.reading?.progress?.bookmarked)
        store.fail = false
        model.bookmark(true)
        dispatcher.scheduler.advanceUntilIdle()
        assertNull(model.state.value.error)
        assertEquals(true, model.state.value.reading?.progress?.bookmarked)
    }

    @Test
    fun canReopenAfterReadFailure() {
        store.fail = true
        val model = FeedViewModel(store)
        dispatcher.scheduler.advanceUntilIdle()
        assertNotNull(model.state.value.error)
        store.fail = false
        model.load()
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(store.reading, model.state.value.reading)
    }
}
