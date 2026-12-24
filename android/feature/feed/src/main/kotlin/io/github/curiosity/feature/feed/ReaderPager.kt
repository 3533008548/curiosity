package io.github.curiosity.feature.feed

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.launch

private const val TurnFraction = .12f
private val settle = tween<Float>(210, easing = LinearOutSlowInEasing)

@Composable
internal fun ReaderPager(
    pager: PagerState,
    pageKey: (Int) -> String,
    onAligned: (Int) -> Unit,
    content: @Composable (Int) -> Unit,
) {
    val touching = remember(pager) { mutableStateOf(false) }
    val aligned = rememberUpdatedState(onAligned)
    val fling = PagerDefaults.flingBehavior(
        state = pager, snapPositionalThreshold = TurnFraction, snapAnimationSpec = settle,
    )

    LaunchedEffect(pager) {
        var lastPage = pager.currentPage
        snapshotFlow {
            if (touching.value || pager.isScrollInProgress) null
            else pager.currentPage to pager.currentPageOffsetFraction
        }.collect { idle ->
            if (idle == null) return@collect
            val (page, offset) = idle
            if (offset == 0f) {
                if (lastPage != page) {
                    lastPage = page
                    aligned.value(page)
                }
                return@collect
            }
            // A cancelled drag or a child scroll reaching its edge may not deliver a fling.
            // Give the native fling a frame to start before recovering a stranded offset.
            withFrameNanos { }
            if (touching.value || pager.isScrollInProgress ||
                pager.currentPage != page || pager.currentPageOffsetFraction != offset) return@collect
            val distance = page - lastPage + offset
            val target = when {
                abs(distance) >= 1f -> page
                abs(distance) >= TurnFraction -> lastPage + distance.sign.toInt()
                else -> lastPage
            }.coerceIn(0, pager.pageCount - 1)
            launch { pager.animateScrollToPage(target, animationSpec = settle) }
        }
    }
    VerticalPager(
        state = pager, key = pageKey, flingBehavior = fling, overscrollEffect = null,
        beyondViewportPageCount = 1,
        modifier = Modifier.fillMaxSize().testTag("cards").pointerInput(pager) {
            // Observe contact only. Do not consume taps, text selection or horizontal code drags.
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                touching.value = true
                try {
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                    } while (event.changes.any { it.pressed })
                } finally {
                    touching.value = false
                }
            }
        },
    ) { index -> content(index) }
}
