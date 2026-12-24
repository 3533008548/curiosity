package io.github.curiosity.core.model

/** The identity includes the input and trace position. The prompt uses this immutable snapshot. */
data class Selection(
    val ref: CardRef, val example: String, val step: Int, val line: Int,
    val language: String, val label: String, val lines: List<String>, val omitted: Int?,
    val result: String, val source: String,
) {
    init { require(line in 1..lines.size) }
    val key get() = listOf(ref.id.length, ref.id, ref.revision, example.length, example, step, line).joinToString(":")
    val text get() = lines[line - 1]
    fun preview() = buildString {
        appendLine(language + " · " + label + " · 第 " + line + " 行")
        lines.forEachIndexed { i, s ->
            append(i + 1)
            if (omitted == i + 1) append("（已删）")
            appendLine("  " + s)
        }
        append("本次结果  " + result)
    }
}

fun Reading.selectLine(number: Int): Selection {
    val id = progress.exampleId
    val step = progress.step
    return when (val body = card.body) {
        is Code -> {
            val case = body.example(id)
            Selection(card.ref, id, step, number, card.language, case.label, body.lines(case),
                body.omitLine.takeIf { case == body.examples.last() }, case.result, card.source.url)
        }
        is Bug -> {
            val trace = body.trace(id)
            val state = trace.steps.getOrNull(step - 1)
            val detail = if (state == null) "初始 余票 1 已出票 0"
                else state.actor + state.detail + " 余票 " + state.left + " 已出票 " + state.sold
            Selection(card.ref, id, step, number, card.language, trace.label, trace.code.lines(), null,
                "第 " + step + " 步 " + detail, card.source.url)
        }
        is Story -> error("No code to select")
    }
}

enum class IntentMode(val label: String) {
    FREE("自由"), HINT("只提示一点"), WALK("带我走一遍"), COUNTER("找个反例"), DIRECT("直接看结论"),
}

data class Draft(val id: String, val text: String = "", val mode: IntentMode = IntentMode.FREE)
data class Reply(val text: String, val model: String, val tokens: Int)
data class Turn(val question: Draft, val answer: Reply, val timeMillis: Long)
data class Conversation(val draft: Draft, val turns: List<Turn> = emptyList()) {
    val context get() = turns.takeLast(2)
}
