package io.github.curiosity.feature.feed

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.curiosity.core.design.PageButton
import io.github.curiosity.core.design.Paper
import io.github.curiosity.core.model.Art
import io.github.curiosity.core.model.Story
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun StoryExperiment(story: Story, onOpen: () -> Unit) {
    Column {
        val alt = when (story.art) {
            Art.BEACON -> "黄土山脊上两座烽燧，一面红色布烽高高升起。"
            Art.BEE -> "中间的箭头从竖直方向向右偏转 45 度，蜜蜂沿两侧的弧线返回。"
            Art.MOON -> "月球位于轨道四个位置时，标出的红点都朝向地球。"
        }
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(1.66f).semantics { contentDescription = alt }
                .background(if (story.art == Art.MOON) Color(0xFF163E43) else Paper.wash, RoundedCornerShape(12.dp)),
        ) {
            scale(size.width / 340f, size.height / 205f, pivot = Offset.Zero) {
                when (story.art) {
                    Art.BEACON -> beacons()
                    Art.BEE -> dance()
                    Art.MOON -> orbit()
                }
            }
        }
        Text(story.caption, color = Paper.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    }
    PageButton("揭开答案与出处", "→", onOpen)
}

private fun DrawScope.beacons() {
    drawCircle(Color(0xFFE99861), 24f, Offset(256f, 56f))
    drawPath(Path().apply {
        moveTo(0f, 116f)
        lineTo(56f, 89f); lineTo(79f, 95f); lineTo(152f, 55f)
        lineTo(217f, 94f); lineTo(281f, 80f); lineTo(340f, 104f)
        lineTo(340f, 175f); lineTo(0f, 175f); close()
    }, Color(0xFFE6D5B7))
    drawPath(Path().apply {
        moveTo(0f, 155f)
        cubicTo(135f, 177f, 195f, 76f, 340f, 119f)
        lineTo(340f, 177f); lineTo(0f, 177f); close()
    }, Color(0xFFC3986D))
    tower(245f, 111f, .58f)
    drawPath(Path().apply {
        moveTo(0f, 151f)
        cubicTo(96f, 118f, 133f, 160f, 340f, 157f)
        lineTo(340f, 193f); quadraticTo(340f, 205f, 328f, 205f)
        lineTo(12f, 205f); quadraticTo(0f, 205f, 0f, 193f); close()
    }, Color(0xFF966346))
    tower(84f, 146f, 1.15f)
    drawPath(Path().apply {
        moveTo(91f, 31f); cubicTo(105f, 25f, 112f, 40f, 136f, 33f)
        lineTo(136f, 50f); cubicTo(115f, 57f, 104f, 44f, 91f, 50f); close()
    }, Paper.red)
    drawLine(Paper.ink, Offset(91f, 25f), Offset(91f, 78f), 2.2f)
    drawLine(Paper.teal, Offset(144f, 43f), Offset(242f, 68f), 2f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 5f)))
    for (i in 0..12) {
        val x = 22f + (i * 77 % 302)
        val y = 163f + (i * 11 % 31)
        drawLine(Color(0xFFE1BA84), Offset(x, y), Offset(x + 12f, y - 1f), 1.2f)
    }
}

private fun DrawScope.tower(x: Float, y: Float, factor: Float) {
    translate(x, y) {
        scale(factor, pivot = Offset.Zero) {
            drawPath(Path().apply {
                moveTo(-35f, 0f); lineTo(-24f, -46f); lineTo(24f, -46f); lineTo(35f, 0f); close()
            }, Color(0xFFDAAA6D))
            drawPath(Path().apply {
                moveTo(12f, -46f); lineTo(24f, -46f); lineTo(35f, 0f); lineTo(15f, 0f); close()
            }, Color(0xFF704635))
            for (i in -2..2) drawRect(Paper.ink, Offset(i * 10f - 1f, -64f), Size(2f, 20f))
            drawRect(Paper.ink, Offset(-28f, -66f), Size(56f, 4f))
            drawRect(Paper.ink, Offset(-27f, -48f), Size(54f, 3f))
            drawRect(Color(0xFF57392E), Offset(-10f, -16f), Size(8f, 16f))
        }
    }
}

private fun DrawScope.dance() {
    val amber = Color(0xFFE5AC46)
    for (col in 0..8) for (row in 0..3) {
        val cx = 26f + col * 36f
        val cy = 28f + row * 41.57f + (col % 2) * 20.78f
        val cell = Path()
        repeat(6) { i ->
            val t = i * Math.PI / 3
            val x = cx + 22 * cos(t).toFloat()
            val y = cy + 22 * sin(t).toFloat()
            if (i == 0) cell.moveTo(x, y) else cell.lineTo(x, y)
        }
        cell.close()
        drawPath(cell, amber.copy(alpha = if ((col + 3 * row) % 5 == 0) .25f else .12f))
        drawPath(cell, Color(0xFFDFCCA0), style = Stroke(1f))
    }
    val start = Offset(127f, 145f)
    val end = Offset(211f, 61f)
    for (side in listOf(-1f, 1f)) {
        drawPath(Path().apply {
            moveTo(end.x, end.y)
            cubicTo(211f + 105f * side, 61f + 3f * side, 127f + 3f * side, 145f + 105f * side, start.x, start.y)
        }, Paper.teal, style = Stroke(2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))))
    }
    drawLine(Paper.ink, start, Offset(127f, 35f), 1.5f)
    drawArc(Paper.ink, -90f, 45f, false, Offset(97f, 115f), Size(60f, 60f), style = Stroke(2f))
    drawLine(Paper.red, start, end, 5f, StrokeCap.Round)
    drawLine(Paper.red, end, end + Offset(-17f, 1f), 5f, StrokeCap.Round)
    drawLine(Paper.red, end, end + Offset(-1f, 17f), 5f, StrokeCap.Round)
    translate(167f, 105f) {
        rotate(-45f, pivot = Offset.Zero) {
            for (s in listOf(-1f, 1f)) {
                val top = Offset(-16f, if (s < 0) -20f else 3f)
                drawOval(Paper.page, top, Size(23f, 17f))
                drawOval(Paper.teal, top, Size(23f, 17f), style = Stroke(1.1f))
            }
            drawOval(Paper.ink, Offset(-16f, -8f), Size(26f, 16f))
            for (x in listOf(-10f, -3f, 4f)) drawLine(amber, Offset(x, -6f), Offset(x, 6f), 3.2f)
            drawCircle(Paper.ink, 6f, Offset(12f, 0f))
        }
    }
}

private fun DrawScope.orbit() {
    val center = Offset(170f, 102.5f)
    repeat(66) { i ->
        drawCircle(Paper.page.copy(alpha = .5f), if (i % 9 == 0) 1.5f else .75f,
            Offset(12f + i * 137 % 316, 12f + i * 53 % 181))
    }
    drawCircle(Color(0xFFABC8BD), 72f, center, style = Stroke(1f))
    drawCircle(Color(0xFF66B5AD), 25f, center)
    drawPath(Path().apply {
        moveTo(149f, 90f); lineTo(166f, 80f); lineTo(172f, 91f); lineTo(162f, 98f)
        lineTo(171f, 105f); lineTo(161f, 121f); lineTo(155f, 103f); close()
    }, Color(0xFFD7DF9D))
    drawCircle(Color(0xFFD7DF9D), 6f, Offset(185f, 102f))
    repeat(4) { i ->
        rotate(i * 90f, pivot = center) {
            drawLine(Paper.page.copy(alpha = .45f), center + Offset(27f, 0f), center + Offset(58f, 0f), 1f)
            drawCircle(Color(0xFFF8E8CD), 15f, center + Offset(72f, 0f))
            drawCircle(Color(0xFFCABFA8), 5f, center + Offset(77f, -4f))
            drawCircle(Color(0xFFCABFA8), 2.5f, center + Offset(71f, 7f))
            drawCircle(Color(0xFFC94424), 4f, center + Offset(61f, 0f))
        }
    }
}
