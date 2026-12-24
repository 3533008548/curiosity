package io.github.curiosity.feature.feed

import io.github.curiosity.core.contracts.ReadingStore
import io.github.curiosity.core.model.Action
import io.github.curiosity.core.model.CardRef
import io.github.curiosity.core.model.CodeCard
import io.github.curiosity.core.model.Example
import io.github.curiosity.core.model.Progress
import io.github.curiosity.core.model.Reading

internal class FakeReadingStore : ReadingStore {
    var reading = Reading(
        CodeCard(
            CardRef("dict", 1), "Python", "字典", "入门", "默认值", "试试这两种输入。",
            "user.get(\"name\", \"匿名\")", "get", "dict.get(key, default=None)", "只有键缺失才取默认值。",
            listOf(
                Example("missing", "缺少键", "{}", "\"匿名\"", "找不到键。"),
                Example("none", "值为 None", "{\"name\": None}", "None", "键存在。"),
            ),
            "Python", "https://docs.python.org/3/library/stdtypes.html#dict.get",
        ),
        Progress("missing"),
    )
    var fail = false
    val actions = mutableListOf<Action>()

    override suspend fun open(): Reading = reading.also { check(!fail) }

    override suspend fun save(ref: CardRef, progress: Progress, action: Action) {
        check(!fail && ref == reading.card.ref)
        reading = reading.copy(progress = progress)
        actions += action
    }
}
