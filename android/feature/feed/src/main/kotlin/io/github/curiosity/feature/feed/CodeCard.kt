package io.github.curiosity.feature.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.curiosity.core.design.Headline
import io.github.curiosity.core.design.MarginNote
import io.github.curiosity.core.design.PageButton
import io.github.curiosity.core.design.Paper
import io.github.curiosity.core.model.CodeCard
import io.github.curiosity.core.model.Page
import io.github.curiosity.core.model.Reading

@Composable
internal fun PageLabel(card: CodeCard, page: Page) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (page == Page.EXPERIMENT) "代码阅读" else "结果对照",
            color = Paper.red, fontSize = 14.sp, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(12.dp))
        Text(card.language + " · " + card.topic, color = Paper.muted, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        Text(
            "0" + (page.ordinal + 1) + " / 02",
            fontSize = 13.sp, color = Paper.muted, fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
internal fun Experiment(reading: Reading, onSelect: (String) -> Unit, onExplain: () -> Unit, onCompare: () -> Unit) {
    val card = reading.card
    Headline(card.title)
    Text(card.intro, fontSize = 16.sp, lineHeight = 25.sp)

    Column {
        HorizontalDivider(color = Paper.rule)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LineNumber("1")
            Code("user = " + reading.example.input)
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Paper.highlight)
                .clickable(onClickLabel = "查看 " + card.function + " 的解释", onClick = onExplain)
                .heightIn(min = 48.dp).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LineNumber("2")
            Text(
                buildAnnotatedString {
                    append(card.expression.substringBefore(card.function))
                    withStyle(SpanStyle(
                        color = Paper.teal, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline,
                    )) { append(card.function) }
                    append(card.expression.substringAfter(card.function))
                },
                fontFamily = FontFamily.Monospace, softWrap = false, fontSize = 16.sp,
                modifier = Modifier.padding(end = 8.dp),
            )
        }
        Text(
            "↳  点 " + card.function + " 查看参数和返回值",
            modifier = Modifier.clickable(onClick = onExplain).heightIn(min = 48.dp).padding(vertical = 12.dp),
            color = Paper.teal, fontSize = 14.sp,
        )
    }
    Column(
        modifier = Modifier.fillMaxWidth().background(Paper.wash, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            card.examples.forEach { example ->
                val selected = reading.example.id == example.id
                Text(
                    example.label,
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (selected) Paper.ink else Paper.page)
                        .selectable(selected, onClick = { onSelect(example.id) }, role = Role.RadioButton)
                        .heightIn(min = 48.dp).padding(vertical = 13.dp, horizontal = 4.dp),
                    textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    color = if (selected) Paper.page else Paper.ink,
                )
            }
        }
        HorizontalDivider(color = Paper.rule)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("返回值", color = Paper.muted, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            Text(
                reading.example.result, fontSize = 23.sp, color = Paper.teal,
                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
            )
        }
        Text(reading.example.reason, fontSize = 15.sp, lineHeight = 22.sp)
    }
    PageButton("对照两次结果", "↓", onCompare)
}

@Composable
private fun LineNumber(number: String) {
    Text(number, color = Paper.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp))
}

@Composable
private fun Code(line: String, color: Color = Paper.ink) {
    Text(
        line, fontFamily = FontFamily.Monospace, softWrap = false, fontSize = 16.sp, color = color,
        modifier = Modifier.horizontalScroll(rememberScrollState()),
    )
}

@Composable
internal fun FunctionNote(reading: Reading) {
    Headline("get 怎么选返回值？")
    Code(reading.card.signature, Paper.teal)
    Text("key 是要查的键，这里是 \"name\"。default 是找不到键时的备选值，这里是 \"匿名\"。")
    MarginNote(reading.card.explanation)
    Text("当前输入", color = Paper.muted)
    Code(reading.example.input + "  →  " + reading.example.result)
}

@Composable
internal fun Comparison(card: CodeCard, onReturn: () -> Unit) {
    Headline("关键在于，字典里有没有这个键。")
    Code(card.expression, Paper.teal)
    Column(
        Modifier.fillMaxWidth().background(Paper.wash, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        card.examples.forEachIndexed { index, example ->
            if (index > 0) HorizontalDivider(color = Paper.rule)
            Text(example.label, color = Paper.muted, fontSize = 14.sp)
            Code(example.input + "  →  " + example.result)
            Text(example.reason, fontSize = 15.sp)
        }
    }
    MarginNote(card.explanation)
    SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("出处  ·  " + card.sourceTitle, color = Paper.teal, fontSize = 14.sp)
            Text(card.sourceUrl, color = Paper.muted, fontSize = 13.sp)
        }
    }
    PageButton("回到实验", "↑", onReturn)
}
