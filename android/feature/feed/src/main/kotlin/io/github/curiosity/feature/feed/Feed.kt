package io.github.curiosity.feature.feed

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.curiosity.core.contracts.ReadingStore
import io.github.curiosity.core.design.Headline
import io.github.curiosity.core.design.PageButton
import io.github.curiosity.core.design.Paper
import io.github.curiosity.core.design.R as DesignR
import io.github.curiosity.core.model.Page
import io.github.curiosity.core.model.Reading
import kotlinx.coroutines.launch

@Composable
fun Feed(store: ReadingStore, edition: String, onVersion: () -> Unit) {
    val model = viewModel { FeedViewModel(store) }
    val state by model.state.collectAsStateWithLifecycle()
    val reading = state.reading
    var bookmarks by rememberSaveable { mutableStateOf(false) }
    var explain by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Header(
            edition, onVersion, reading?.progress?.bookmarked,
            onBookmarks = { bookmarks = true },
            onBookmark = { model.bookmark(it) },
        )
        HorizontalDivider(color = Paper.rule)
        state.error?.let {
            Text(it, color = Paper.red, modifier = Modifier.padding(vertical = 8.dp))
        }
        if (reading == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (state.error != null) {
                    TextButton(onClick = { model.load() }) { Text("重试") }
                } else {
                    CircularProgressIndicator()
                }
            }
            return@Column
        }
        val pager = rememberPagerState(initialPage = reading.progress.page.ordinal) { Page.entries.size }
        val scope = rememberCoroutineScope()
        fun go(page: Page) {
            scope.launch { pager.animateScrollToPage(page.ordinal) }
        }
        LaunchedEffect(pager) {
            snapshotFlow { pager.settledPage }.collect { model.turn(Page.entries[it]) }
        }
        BackHandler(enabled = pager.currentPage > 0 && !bookmarks && !explain) { go(Page.EXPERIMENT) }
        VerticalPager(state = pager, modifier = Modifier.fillMaxSize()) { index ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val page = Page.entries[index]
                PageLabel(reading.card, page)
                when (page) {
                    Page.EXPERIMENT -> Experiment(
                        reading, onSelect = { model.select(it) },
                        onExplain = { explain = true; model.explain() },
                        onCompare = { go(Page.COMPARISON) },
                    )
                    Page.COMPARISON -> Comparison(reading.card) { go(Page.EXPERIMENT) }
                }
            }
        }
    }

    if (reading != null && explain) {
        ReaderSheet(onClose = { explain = false }) {
            FunctionNote(reading)
        }
    }
    if (reading != null && bookmarks) {
        ReaderSheet(onClose = { bookmarks = false }) {
            Headline("收藏夹")
            if (reading.progress.bookmarked) {
                BookmarkEntry(reading) {
                    bookmarks = false
                    model.openBookmark()
                }
            } else {
                Text("还没有收藏。点右上角的书签，留住当前卡片和实验进度。")
            }
        }
    }
}

@Composable
private fun Header(
    edition: String,
    onVersion: () -> Unit,
    bookmarked: Boolean?,
    onBookmarks: () -> Unit,
    onBookmark: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(DesignR.drawable.eye), null, Modifier.size(32.dp))
        Text("好奇心", fontSize = 19.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 6.dp))
        TextButton(onClick = onVersion) { Text(edition, color = Paper.muted, fontSize = 13.sp) }
        Spacer(Modifier.weight(1f))
        if (bookmarked != null) {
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
}

@Composable
private fun BookmarkEntry(reading: Reading, onOpen: () -> Unit) {
    Text(reading.card.title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    val page = if (reading.progress.page == Page.EXPERIMENT) "动手试试" else "对照结果"
    Text("Python · " + reading.example.label + " · " + page, color = Paper.muted)
    PageButton("继续阅读", "→", onOpen)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSheet(onClose: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Paper.page) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            content()
            TextButton(onClick = onClose, modifier = Modifier.align(Alignment.End)) { Text("关闭") }
        }
    }
}
