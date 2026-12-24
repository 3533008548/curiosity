package io.github.curiosity.core.model

data class CardRef(val id: String, val revision: Int)

data class Example(
    val id: String,
    val label: String,
    val input: String,
    val result: String,
    val reason: String,
)

data class CodeCard(
    val ref: CardRef,
    val language: String,
    val topic: String,
    val difficulty: String,
    val title: String,
    val intro: String,
    val expression: String,
    val function: String,
    val signature: String,
    val explanation: String,
    val examples: List<Example>,
    val sourceTitle: String,
    val sourceUrl: String,
) {
    init {
        require(ref.id.isNotBlank() && ref.revision > 0)
        require(examples.size == 2 && examples.map { it.id }.distinct().size == 2)
        require(function.isNotBlank() && expression.contains(function))
    }
}

enum class Page { EXPERIMENT, COMPARISON }

data class Progress(
    val exampleId: String,
    val page: Page = Page.EXPERIMENT,
    val bookmarked: Boolean = false,
)

data class Reading(val card: CodeCard, val progress: Progress) {
    val example: Example get() = card.examples.first { it.id == progress.exampleId }
}

enum class Action { SELECT_INPUT, TURN_PAGE, BOOKMARK, REMOVE_BOOKMARK, EXPLAIN, OPEN_BOOKMARK }
