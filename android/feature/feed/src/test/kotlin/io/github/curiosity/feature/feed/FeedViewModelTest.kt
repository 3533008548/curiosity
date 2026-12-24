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
    fun queuedEditsAndThirtyTurnsDoNotLeakAcrossCards() {
        val model = FeedViewModel(store)
        model.visit(0)
        model.select(0, "none")
        model.bookmark(0, true)
        model.turn(0, Page.COMPARISON)
        repeat(30) { model.visit((it + 1) % 4) }
        model.visit(1, Action.OPEN_INDEX)
        model.step(1, 1)
        model.select(1, "lock")
        model.step(1, 1)
        model.bookmark(1, true)
        model.visit(0, Action.OPEN_BOOKMARK)
        model.visit(0)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(30, store.actions.count { it == Action.EXPOSURE })
        assertEquals(Progress("none", Page.COMPARISON, true), store.issue.current.progress)
        assertEquals(Progress("lock", bookmarked = true, step = 1), store.issue.readings[1].progress)
        assertEquals(Progress("story"), store.issue.readings[2].progress)
        assertEquals(Progress("missing"), store.issue.readings[3].progress)
        val reopened = FeedViewModel(store)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(store.issue, reopened.state.value.issue)
    }

    @Test
    fun invalidGesturesAndDuplicateSelectionAreIgnored() {
        val model = FeedViewModel(store)
        model.select(1, "lock")
        model.step(1, 1)
        model.select(1, "lock")
        model.step(1, 2)
        model.step(0, 1)
        model.select(0, "lock")
        model.visit(12)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(listOf(Action.SELECT_INPUT, Action.STEP), store.actions)
        assertEquals(Progress("lock", step = 1), store.issue.current.progress)
    }

    @Test
    fun failedWriteNeverShowsSavedStateAndCanRetry() {
        val model = FeedViewModel(store)
        dispatcher.scheduler.advanceUntilIdle()
        store.fail = true
        model.bookmark(1, true)
        dispatcher.scheduler.advanceUntilIdle()
        assertNotNull(model.state.value.error)
        assertEquals(0, store.issue.index)
        assertEquals(false, store.issue.readings[1].progress.bookmarked)
        store.fail = false
        model.bookmark(1, true)
        dispatcher.scheduler.advanceUntilIdle()
        assertNull(model.state.value.error)
        assertEquals(true, store.issue.current.progress.bookmarked)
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
        assertEquals(store.issue, model.state.value.issue)
    }
}
