package io.github.curiosity.feature.feed

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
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
    private val store = FakeReadingStore()

    private fun start() = compose.setContent { PaperTheme { Feed(store, "第 01 期", {}) } }
    private fun click(label: String) = compose.onNodeWithText(label).performClick()
    private fun bookmark() = compose.onNodeWithContentDescription("收藏").performClick()
    private fun scrollClick(label: String) = compose.onNodeWithText(label).performScrollTo().performClick()

    @Test
    fun selectExplainBookmarkAndReturnToExperiment() {
        start()
        compose.onNodeWithText("\"匿名\"").assertIsDisplayed()
        click("值为 None")
        compose.onNodeWithText("None").assertIsDisplayed()
        click("user.get(\"name\", \"匿名\")")
        compose.onNodeWithText("dict.get(key, default=None)").assertIsDisplayed()
        click("关闭")
        click("看上下文")
        compose.onNodeWithText("资料卡上的姓名").assertIsDisplayed()
        click("关闭")
        bookmark()
        compose.onNodeWithContentDescription("取消收藏").assertIsDisplayed()
        scrollClick("对照两次结果")
        compose.onNodeWithText("结果对照").assertIsDisplayed()
        compose.runOnIdle { assertEquals(Page.COMPARISON, store.issue.current.progress.page) }
        click("收藏夹")
        click("默认值")
        scrollClick("回到实验")
        compose.onNodeWithText("值为 None").assertIsSelected()
        compose.onNodeWithContentDescription("取消收藏").performClick()
        compose.runOnIdle { assertEquals(false, store.issue.current.progress.bookmarked) }
    }

    @Test
    fun swipeThenNavigateAcrossTemplatesAndResumeFromBookmarks() {
        start()
        click("值为 None")
        bookmark()
        compose.onNodeWithTag("cards").performTouchInput { swipeUp() }
        compose.onNodeWithText("最后一个座位").assertIsDisplayed()
        click("修复后")
        scrollClick("下一步  ·  甲")
        bookmark()
        click("目录  02 / 04")
        click("月亮转了吗")
        scrollClick("揭开答案与出处")
        compose.onNodeWithText("转了一圈").assertIsDisplayed()
        click("收藏夹")
        click("最后一个座位")
        compose.onNodeWithText("第 1 / 2 步").assertIsDisplayed()
        compose.onNodeWithText("修复后").assertIsSelected()
        click("收藏夹")
        click("默认值")
        compose.onNodeWithText("值为 None").assertIsSelected()
        compose.runOnIdle {
            assertEquals(0, store.issue.index)
            assertEquals(Page.COMPARISON, store.issue.readings[2].progress.page)
            assertEquals(2, store.issue.readings.count { it.progress.bookmarked })
        }
    }

    @Test
    fun reCreateAfterJumpingBackToFirstFavoritePreservesItsInput() {
        val restore = StateRestorationTester(compose)
        restore.setContent { PaperTheme { Feed(store, "第 01 期", {}) } }
        click("值为 None")
        bookmark()
        click("目录  01 / 04")
        click("删掉一行")
        bookmark()
        click("收藏夹")
        click("默认值")
        compose.onNodeWithText("值为 None").assertIsSelected()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("目录  01 / 04").assertIsDisplayed()
        compose.onNodeWithText("值为 None").assertIsSelected()
        compose.runOnIdle { assertEquals(0, store.issue.index) }
    }

    @Test
    fun horizontalCodeScrollAndLongPressStayInsideCard() {
        start()
        click("目录  01 / 04")
        click("删掉一行")
        compose.onNodeWithTag("code").performTouchInput { swipeLeft() }
        compose.onNodeWithText("目录  04 / 04").assertIsDisplayed()
        compose.onNodeWithTag("code").performTouchInput { longClick() }
        compose.onNodeWithText("目录  04 / 04").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(3, store.issue.index)
            assertEquals(Page.EXPERIMENT, store.issue.current.progress.page)
            assertEquals(false, store.actions.contains(io.github.curiosity.core.model.Action.EXPLAIN))
        }
    }

    @Test
    fun deletionHasSideBySideResults() {
        start()
        click("目录  01 / 04")
        click("删掉一行")
        click("值为 None")
        scrollClick("对照删改前后")
        compose.onNodeWithText("\"匿名\"").assertIsDisplayed()
        compose.onNodeWithText("None").assertIsDisplayed()
    }
}
