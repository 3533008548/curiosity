package io.github.curiosity.feature.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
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
import io.github.curiosity.core.model.Bug
import io.github.curiosity.core.model.Code
import io.github.curiosity.core.model.Progress
import io.github.curiosity.core.model.Reading
import io.github.curiosity.core.model.Selection
import io.github.curiosity.core.model.Story
import io.github.curiosity.core.model.selectLine

@Composable
internal fun Experiment(
    code: Code,
    progress: Progress,
    onSelect: (String) -> Unit,
    onExplain: () -> Unit,
    onContext: () -> Unit,
    onCompare: () -> Unit,
    ask: ((Int) -> Unit)?,
) {
    val example = code.example(progress.exampleId)
    Column {
        HorizontalDivider(color = Paper.rule)
        key(example.id) {
            SelectionContainer {
                Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("code")) {
                    code.lines(example).forEachIndexed { idx, line ->
                        val omitted = example == code.examples.last() && code.omitLine == idx + 1
                        val hot = line.contains(code.function)
                        val tint = if (hot) Modifier.background(Paper.highlight, RoundedCornerShape(6.dp)) else Modifier
                        val modifier = when {
                            ask != null -> tint.clickable(onClickLabel = "追问第 " + (idx + 1) + " 行") { ask(idx + 1) }
                            hot -> tint.clickable(onClick = onExplain)
                            else -> tint
                        }
                        Row(modifier.heightIn(min = 36.dp).padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text((idx + 1).toString(), color = Paper.muted, fontSize = 13.sp,
                                textAlign = TextAlign.Center, modifier = Modifier.width(30.dp))
                            Text(
                                buildAnnotatedString {
                                    if (hot && !omitted) {
                                        append(line.substringBefore(code.function))
                                        withStyle(SpanStyle(
                                            color = Paper.teal, fontWeight = FontWeight.Bold,
                                            textDecoration = TextDecoration.Underline,
                                        )) { append(code.function) }
                                        append(line.substringAfter(code.function))
                                    } else append(line)
                                },
                                fontFamily = FontFamily.Monospace, softWrap = false, fontSize = 15.sp,
                                color = if (omitted) Paper.red else Paper.ink,
                                textDecoration = if (omitted) TextDecoration.LineThrough else null,
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = Paper.rule)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onExplain) { Text("读懂 " + code.function, fontSize = 14.sp) }
            if (ask != null) {
                TextButton(onClick = { ask(code.setup.lines().size + 1) }) {
                    Text("问主编", color = Paper.red, fontSize = 14.sp)
                }
            }
            TextButton(onClick = onContext) { Text("看上下文", fontSize = 14.sp) }
        }
    }
    ExperimentBox {
        Choice(code.examples.map { it.id to it.label }, example.id, onSelect)
        HorizontalDivider(color = Paper.rule)
        Text(
            example.result, fontSize = if (example.result.length > 16) 16.sp else 21.sp,
            color = Paper.teal, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
        )
        Text(example.reason, fontSize = 15.sp, lineHeight = 22.sp)
    }
    PageButton(if (code.omitLine == null) "对照两次结果" else "对照删改前后", "→", onCompare)
}

@Composable
internal fun FunctionNote(code: Code, progress: Progress, context: Boolean) {
    val example = code.example(progress.exampleId)
    Headline(if (context) "把这几行放回去看" else code.function + " 在这里做了什么？")
    if (context) {
        Text(code.context)
        val skipped = if (example == code.examples.last()) code.omitLine else null
        SelectableCode(code.lines(example).filterIndexed { i, _ -> i + 1 != skipped }.joinToString("\n"))
    } else {
        SelectableCode(code.signature)
        MarginNote(code.explanation)
    }
    Text("当前选择  ·  " + example.label, color = Paper.muted)
    SelectableCode(example.input + "  →  " + example.result)
    Text(example.reason)
}

@Composable
internal fun SelectableCode(content: String) {
    SelectionContainer {
        Text(
            content, fontFamily = FontFamily.Monospace, fontSize = 15.sp, lineHeight = 22.sp,
            modifier = Modifier.horizontalScroll(rememberScrollState()), softWrap = false, color = Paper.teal,
        )
    }
}

@Composable
internal fun ExperimentBox(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Paper.wash, RoundedCornerShape(14.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
    )
}

@Composable
internal fun Choice(options: List<Pair<String, String>>, current: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (id, label) ->
            val selected = current == id
            Text(
                label, Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                    .background(if (selected) Paper.ink else Paper.page)
                    .selectable(selected, onClick = { onSelect(id) }, role = Role.RadioButton)
                    .heightIn(min = 48.dp).padding(vertical = 13.dp, horizontal = 3.dp),
                textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                color = if (selected) Paper.page else Paper.ink,
            )
        }
    }
}

@Composable
internal fun Answer(reading: Reading, onAsk: ((Selection) -> Unit)?, onReturn: () -> Unit) {
    val card = reading.card
    when (val body = card.body) {
        is Code -> {
            Headline(if (body.omitLine == null) "换个输入，结果怎样？" else "少一行，改的是哪份列表？")
            SelectableCode(body.expression)
            if (body.omitLine != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    body.examples.forEach { example ->
                        Column(Modifier.weight(1f)) {
                            ExperimentBox {
                                Text(example.label, fontSize = 14.sp)
                                SelectableCode(example.result)
                                Text(example.reason, fontSize = 14.sp, lineHeight = 21.sp)
                            }
                        }
                    }
                }
            } else {
                ExperimentBox {
                    body.examples.forEachIndexed { i, example ->
                        if (i > 0) HorizontalDivider(color = Paper.rule)
                        Text(example.label, color = Paper.muted, fontSize = 14.sp)
                        SelectableCode(example.input + "  →  " + example.result)
                        Text(example.reason, fontSize = 15.sp)
                    }
                }
            }
            MarginNote(body.explanation)
        }
        is Story -> {
            Headline(body.answer)
            Text(body.detail, fontSize = 17.sp, lineHeight = 28.sp)
            MarginNote(body.note)
        }
        is Bug -> BugAnswer(body, reading.progress, onAsk?.let { open ->
            { number -> open(reading.selectLine(number)) }
        })
    }
    PageButton(if (card.body is Story) "回到插图" else "回到实验", "←", onReturn)
    HorizontalDivider(color = Paper.rule)
    SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("出处  ·  " + card.source.title, color = Paper.teal, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(card.source.url, color = Paper.muted, fontSize = 13.sp)
            Text(card.source.credit, color = Paper.muted, fontSize = 13.sp)
            card.source.licenseUrl?.let { Text(it, color = Paper.muted, fontSize = 13.sp) }
        }
    }
}
