package io.github.curiosity.feature.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.curiosity.core.design.Headline
import io.github.curiosity.core.design.MarginNote
import io.github.curiosity.core.design.PageButton
import io.github.curiosity.core.design.Paper
import io.github.curiosity.core.model.Bug
import io.github.curiosity.core.model.Progress

@Composable
internal fun BugExperiment(
    bug: Bug, progress: Progress, onSelect: (String) -> Unit, onStep: (Int) -> Unit, onAnswer: () -> Unit,
) {
    val trace = bug.trace(progress.exampleId)
    val n = progress.step
    val step = trace.steps.getOrNull(n - 1)
    ExperimentBox {
        Choice(bug.traces.map { it.id to it.label }, trace.id, onSelect)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("余票 " + (step?.left ?: 1), fontWeight = FontWeight.Bold, fontSize = 21.sp)
            Text("已出票 " + (step?.sold ?: 0), fontSize = 21.sp, fontWeight = FontWeight.Bold,
                color = if ((step?.sold ?: 0) > 1) Paper.red else Paper.teal)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            trace.steps.forEachIndexed { i, item ->
                val tint = if (item.actor == "甲") Paper.teal else Paper.red
                Text(item.actor, modifier = Modifier.size(32.dp)
                    .background(if (i < n) tint else Paper.page, CircleShape).padding(top = 5.dp),
                    textAlign = TextAlign.Center, fontSize = 14.sp, color = if (i < n) Paper.page else tint)
            }
        }
        Text("第 " + n + " / " + trace.steps.size + " 步", color = Paper.muted, fontSize = 13.sp)
        Text(if (step != null) step.actor + "  ·  " + step.detail else "甲、乙各要一张票。先让甲行动。",
            lineHeight = 23.sp, fontSize = 16.sp)
    }
    val end = n == trace.steps.size
    PageButton(
        if (end) "再走一遍" else "下一步  ·  " + trace.steps[n].actor,
        if (end) "↺" else "→",
    ) { onStep(if (end) -n else 1) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(enabled = n > 0, onClick = { onStep(-1) }) { Text("上一步") }
        TextButton(onClick = onAnswer) { Text("直接看答案和代码") }
    }
}

@Composable
internal fun BugAnswer(bug: Bug, progress: Progress, ask: ((Int) -> Unit)?) {
    Headline("两次判断，用的是同一个旧数")
    MarginNote(bug.explanation)
    bug.traces.forEach { trace ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(trace.label + "  ·  出票 " + trace.steps.last().sold + " 张", fontWeight = FontWeight.Bold)
            if (ask != null && trace.id == progress.exampleId) {
                Text("当前分支 · 点代码行问主编", color = Paper.red, fontSize = 13.sp)
                Column(Modifier.horizontalScroll(rememberScrollState())) {
                    trace.code.lines().forEachIndexed { i, line ->
                        Text((i + 1).toString() + "  " + line, color = Paper.teal, fontFamily = FontFamily.Monospace,
                            modifier = Modifier.clickable { ask(i + 1) }.padding(vertical = 8.dp))
                    }
                }
            } else SelectableCode(trace.code)
        }
    }
}
