package io.github.curiosity.feature.feed

import androidx.activity.compose.BackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.curiosity.core.contracts.ReadingStore
import io.github.curiosity.core.design.Headline
import io.github.curiosity.core.design.Paper
import io.github.curiosity.core.design.R as DesignR
import io.github.curiosity.core.model.Action
import io.github.curiosity.core.model.Bug
import io.github.curiosity.core.model.Code
import io.github.curiosity.core.model.Issue
import io.github.curiosity.core.model.Page
import io.github.curiosity.core.model.Reading
import io.github.curiosity.core.model.Selection
import io.github.curiosity.core.model.Story
import io.github.curiosity.core.model.selectLine

private enum class Panel { INDEX, SAVED, EXPLAIN, CONTEXT }

@Composable
fun Feed(store: ReadingStore, edition: String, onVersion: () -> Unit, onAsk: ((Selection) -> Unit)? = null) {
    val model = viewModel { FeedViewModel(store) }
    val state by model.state.collectAsStateWithLifecycle()
    val issue = state.issue
    ReportDrawnWhen { issue != null }
    if (issue == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (state.error == null) CircularProgressIndicator()
            else Column(Modifier.padding(24.dp)) {
                Text(state.error.orEmpty(), color = Paper.red)
                TextButton(onClick = { model.load() }) { Text("重试") }
                TextButton(onClick = onVersion) { Text("设置与更新") }
            }
        }
        return
    }

    var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
    // The view model already restores the committed card. A second saved page/offset can
    // replay a stale jump when a configuration change follows a bookmark navigation.
    val count = issue.readings.size
    val pager = remember(model, count) { PagerState(currentPage = issue.index) { count } }
    val active = pager.currentPage
    val current = issue.readings[active]
    BackHandler(enabled = current.progress.page == Page.COMPARISON && panel == null) {
        model.turn(active, Page.EXPERIMENT)
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Header(edition, onVersion, current.progress.bookmarked, { panel = Panel.SAVED }) {
            model.bookmark(active, it)
        }
        HorizontalDivider(color = Paper.rule)
        state.error?.let { Text(it, color = Paper.red, modifier = Modifier.padding(vertical = 8.dp)) }
        ReaderPager(
            pager, pageKey = { issue.readings[it].card.ref.id },
            onAligned = { model.visit(it) },
        ) { index ->
            val reading = issue.readings[index]
            val answer = reading.progress.page == Page.COMPARISON
            val body = reading.card.body
            key(reading.progress.page) {
                val scroll = rememberScrollState()
                val pageModifier = if (active == index) Modifier else Modifier.clearAndSetSemantics { }
                LaunchedEffect(issue.index == index) {
                    if (issue.index != index) scroll.scrollTo(0)
                }
                Column(pageModifier.fillMaxSize()) {
                    PageLabel(reading, index, issue.readings.size) { panel = Panel.INDEX }
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(
                            state = scroll, enabled = scroll.maxValue > 0, overscrollEffect = null,
                        ).padding(top = 10.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (answer) {
                            Answer(reading, onAsk) { model.turn(index, Page.EXPERIMENT) }
                        } else {
                            Headline(reading.card.title.replaceFirst("，怎么", "，\n怎么"))
                            Text(reading.card.intro, fontSize = 16.sp, lineHeight = 24.sp)
                            val showAnswer: () -> Unit = { model.turn(index, Page.COMPARISON) }
                            val select: (String) -> Unit = { model.select(index, it) }
                            when (body) {
                                is Code -> Experiment(
                                    body, reading.progress, select,
                                    onExplain = { panel = Panel.EXPLAIN; model.visit(index, Action.EXPLAIN) },
                                    onContext = { panel = Panel.CONTEXT; model.visit(index, Action.CONTEXT) },
                                    onCompare = showAnswer,
                                    ask = onAsk?.let { open -> { n -> open(reading.selectLine(n)) } },
                                )
                                is Bug -> BugExperiment(body, reading.progress, select, { model.step(index, it) }, showAnswer)
                                is Story -> StoryExperiment(body, showAnswer)
                            }
                        }
                    }
                    // This hint must never add a scroll range to an otherwise full card.
                    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (maxHeight >= 48.dp) {
                            val last = index == issue.readings.lastIndex
                            Text(
                                if (last) "本期读完了  ·  回到目录" else "↑   上滑读下一篇",
                                color = Paper.muted, fontSize = 13.sp,
                                modifier = Modifier.clickable {
                                    if (last) panel = Panel.INDEX else pager.requestScrollToPage(index + 1)
                                }.padding(horizontal = 20.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    panel?.let { open ->
        ReaderSheet(onClose = { panel = null }) {
            when (open) {
                Panel.EXPLAIN, Panel.CONTEXT -> {
                    val code = current.card.body as? Code
                    if (code != null) FunctionNote(code, current.progress, open == Panel.CONTEXT)
                }
                Panel.INDEX, Panel.SAVED -> {
                    val saved = open == Panel.SAVED
                    Contents(issue, saved) { target ->
                        panel = null
                        model.visit(target, if (saved) Action.OPEN_BOOKMARK else Action.OPEN_INDEX)
                        pager.requestScrollToPage(target)
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(
    edition: String,
    onVersion: () -> Unit,
    bookmarked: Boolean,
    onBookmarks: () -> Unit,
    onBookmark: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(DesignR.drawable.eye), null, Modifier.size(30.dp))
        Text("好奇心", fontSize = 19.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 6.dp))
        TextButton(onClick = onVersion) { Text(edition, color = Paper.muted, fontSize = 13.sp) }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onBookmarks) { Text("收藏夹", color = Paper.ink, fontSize = 14.sp) }
        IconToggleButton(checked = bookmarked, onCheckedChange = onBookmark) {
            Icon(
                painterResource(if (bookmarked) R.drawable.saved else R.drawable.bookmark),
                contentDescription = if (bookmarked) "取消收藏" else "收藏",
                tint = if (bookmarked) Paper.red else Paper.ink,
            )
        }
    }
}

private fun Int.folio() = toString().padStart(2, '0')

@Composable
private fun PageLabel(reading: Reading, index: Int, size: Int, onOpen: () -> Unit) {
    val title = when (reading.card.body) {
        is Code -> if (reading.progress.page == Page.COMPARISON) "结果对照" else "代码阅读"
        is Bug -> "找 Bug"
        is Story -> "故事与发现"
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Paper.red, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(reading.card.language + " · " + reading.card.topic, fontSize = 13.sp, color = Paper.muted,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
        Text(
            "目录  " + (index + 1).folio() + " / " + size.folio(), fontSize = 13.sp, color = Paper.teal,
            modifier = Modifier.clickable(onClick = onOpen).heightIn(min = 48.dp).padding(vertical = 14.dp),
        )
    }
}

@Composable
private fun Contents(issue: Issue, saved: Boolean, onOpen: (Int) -> Unit) {
    Headline(if (saved) "收藏夹" else "本期目录")
    if (saved && issue.readings.none { it.progress.bookmarked }) {
        Text("还没有收藏。点右上角的书签，留住当前卡片和实验进度。")
    }
    issue.readings.forEachIndexed { i, (card, progress) ->
        if (saved && !progress.bookmarked) return@forEachIndexed
        HorizontalDivider(color = Paper.rule)
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = "继续阅读") { onOpen(i) }.padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text((i + 1).folio(), color = if (i == issue.index) Paper.red else Paper.muted, fontSize = 18.sp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(card.title.replace("\n", ""), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                val detail = when (val body = card.body) {
                    is Code -> body.example(progress.exampleId).label
                    is Bug -> body.trace(progress.exampleId).label + " · 第 " + progress.step + " 步"
                    is Story -> card.topic
                }
                val page = if (progress.page == Page.COMPARISON) " · 已展开" else ""
                Text(card.language + " · " + detail + page, color = Paper.muted, fontSize = 13.sp)
            }
            if (progress.bookmarked) Icon(painterResource(R.drawable.saved), "已收藏", tint = Paper.red)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSheet(onClose: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose, containerColor = Paper.page,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            content()
            TextButton(onClick = onClose, modifier = Modifier.align(Alignment.End)) { Text("关闭") }
        }
    }
}
