package io.github.curiosity.feature.feed

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.curiosity.core.design.PaperTheme
import io.github.curiosity.core.model.Page
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w393dp-h851dp-xhdpi")
class FeedUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun selectExplainBookmarkAndReturnToExperiment() {
        val store = FakeReadingStore()
        compose.setContent { PaperTheme { Feed(store, "试刊 A", {}) } }
        compose.onNodeWithText("\"匿名\"").assertIsDisplayed()
        compose.onNodeWithText("值为 None").performClick()
        compose.onNodeWithText("None").assertIsDisplayed()
        compose.onNodeWithText("user.get(\"name\", \"匿名\")").performClick()
        compose.onNodeWithText("dict.get(key, default=None)").assertIsDisplayed()
        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithContentDescription("收藏").performClick()
        compose.onNodeWithContentDescription("取消收藏").assertIsDisplayed()
        compose.onNodeWithText("对照两次结果").performScrollTo().performClick()
        compose.onNodeWithText("结果对照").assertIsDisplayed()
        compose.runOnIdle { assertEquals(Page.COMPARISON, store.reading.progress.page) }
        compose.onNodeWithText("收藏夹").performClick()
        compose.onNodeWithText("继续阅读").performClick()
        compose.onNodeWithText("回到实验").performScrollTo().performClick()
        compose.onNodeWithText("值为 None").assertIsSelected()
        compose.onNodeWithContentDescription("取消收藏").performClick()
        compose.runOnIdle { assertEquals(false, store.reading.progress.bookmarked) }
    }
}
