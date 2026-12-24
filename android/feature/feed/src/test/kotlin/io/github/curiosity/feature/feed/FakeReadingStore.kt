package io.github.curiosity.feature.feed

import io.github.curiosity.core.contracts.ReadingStore
import io.github.curiosity.core.model.Action
import io.github.curiosity.core.model.Art
import io.github.curiosity.core.model.Body
import io.github.curiosity.core.model.Bug
import io.github.curiosity.core.model.Card
import io.github.curiosity.core.model.CardRef
import io.github.curiosity.core.model.Code
import io.github.curiosity.core.model.Example
import io.github.curiosity.core.model.Issue
import io.github.curiosity.core.model.Progress
import io.github.curiosity.core.model.Reading
import io.github.curiosity.core.model.Source
import io.github.curiosity.core.model.Step
import io.github.curiosity.core.model.Story
import io.github.curiosity.core.model.Trace

internal class FakeReadingStore : ReadingStore {
    private fun card(id: String, title: String, body: Body) = Reading(
        Card(CardRef(id, 1), "Python", "示例", title, "先想一想。", Source("出处", "https://example.org", "测试"), body),
    )
    private val code = Code(
        "user = {input}", "user.get(\"name\", \"匿名\")", "get", "dict.get(key, default=None)",
        "资料卡上的姓名", "只有键缺失才取默认值。",
        listOf(
            Example("missing", "缺少键", "{}", "\"匿名\"", "找不到键。"),
            Example("none", "值为 None", "{\"name\": None}", "None", "键存在。"),
        ),
    )
    private val steps = listOf(Step("甲", "读", 1, 0), Step("乙", "写", 0, 1))
    var issue = Issue(listOf(
        card("dict", "默认值", code),
        card("seat", "最后一个座位", Bug(listOf(
            Trace("race", "修复前", "reserve()", steps),
            Trace("lock", "修复后", "lock()", steps),
        ), "同一把锁")),
        card("story", "月亮转了吗", Story(Art.MOON, "轨道图", "转了一圈", "朝向", "周期")),
        card("copy", "删掉一行", code.copy(
            setup = "user = {input}\nuser = user.copy()",
            expression = "user.get(\"name\", \"匿名\")  # compare the original with a copy before editing",
            omitLine = 2,
        )),
    ))
    var fail = false
    val actions = mutableListOf<Action>()

    override suspend fun open(): Issue = issue.also { check(!fail) }

    override suspend fun save(ref: CardRef, progress: Progress, action: Action) {
        check(!fail)
        val index = issue.readings.indexOfFirst { it.card.ref == ref }
        val readings = issue.readings.toMutableList()
        readings[index] = readings[index].copy(progress = progress)
        issue = Issue(readings, index)
        actions += action
    }
}
