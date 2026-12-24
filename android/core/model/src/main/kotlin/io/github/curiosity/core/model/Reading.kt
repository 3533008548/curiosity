package io.github.curiosity.core.model

data class CardRef(val id: String, val revision: Int) {
    init { require(id.isNotBlank() && revision > 0) }
}

data class Source(val title: String, val url: String, val credit: String, val licenseUrl: String? = null) {
    init {
        require(title.isNotBlank() && credit.isNotBlank() && url.startsWith("https://"))
        require(licenseUrl == null || licenseUrl.startsWith("https://"))
    }
}

data class Card(
    val ref: CardRef,
    val language: String,
    val topic: String,
    val title: String,
    val intro: String,
    val source: Source,
    val body: Body,
) {
    val initial get() = Progress(body.options.first())
    fun accepts(progress: Progress): Boolean {
        if (progress.exampleId !in body.options) return false
        val last = if (body is Bug) body.trace(progress.exampleId).steps.size else 0
        return progress.step in 0..last
    }
}

sealed interface Body {
    val options: List<String>
}

data class Example(
    val id: String,
    val label: String,
    val input: String,
    val result: String,
    val reason: String,
)

data class Code(
    val setup: String,
    val expression: String,
    val function: String,
    val signature: String,
    val context: String,
    val explanation: String,
    val examples: List<Example>,
    val omitLine: Int? = null,
) : Body {
    override val options = examples.map { it.id }
    init {
        require(options.size == 2 && options.distinct().size == 2 && options.none { it.isBlank() })
        require(function.isNotBlank() && expression.contains(function) && setup.contains("{input}"))
        require(omitLine == null || omitLine in 1..(setup.lines().size + expression.lines().size))
    }

    fun example(id: String) = examples.first { it.id == id }
    fun lines(example: Example) = setup.replace("{input}", example.input).lines() + expression.lines()
}

data class Step(val actor: String, val detail: String, val left: Int, val sold: Int)
data class Trace(val id: String, val label: String, val code: String, val steps: List<Step>)
data class Bug(val traces: List<Trace>, val explanation: String) : Body {
    override val options = traces.map { it.id }
    init {
        require(options.size == 2 && options.distinct().size == 2)
        require(traces.all { it.id.isNotBlank() && it.steps.isNotEmpty() })
    }

    fun trace(id: String) = traces.first { it.id == id }
}

enum class Art { BEACON, BEE, MOON }
data class Story(
    val art: Art,
    val caption: String,
    val answer: String,
    val detail: String,
    val note: String,
) : Body {
    override val options = listOf("story")
}

enum class Page { EXPERIMENT, COMPARISON }

data class Progress(
    val exampleId: String,
    val page: Page = Page.EXPERIMENT,
    val bookmarked: Boolean = false,
    val step: Int = 0,
)

data class Reading(val card: Card, val progress: Progress = card.initial) {
    init { require(card.accepts(progress)) }
}

data class Issue(val readings: List<Reading>, val index: Int = 0) {
    init {
        require(index in readings.indices)
        require(readings.distinctBy { it.card.ref }.size == readings.size)
    }
    val current get() = readings[index]
}

enum class Action {
    EXPOSURE, SELECT_INPUT, STEP, TURN_PAGE, BOOKMARK, REMOVE_BOOKMARK,
    EXPLAIN, OPEN_BOOKMARK, OPEN_INDEX, CONTEXT,
}
