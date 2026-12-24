package io.github.curiosity.data.local

import android.content.Context
import io.github.curiosity.core.model.Art
import io.github.curiosity.core.model.Bug
import io.github.curiosity.core.model.Card
import io.github.curiosity.core.model.CardRef
import io.github.curiosity.core.model.Code
import io.github.curiosity.core.model.Example
import io.github.curiosity.core.model.Source
import io.github.curiosity.core.model.Step
import io.github.curiosity.core.model.Story
import io.github.curiosity.core.model.Trace
import org.json.JSONObject

internal fun bundledIssue(context: Context): List<String> {
    fun asset(name: String) = context.assets.open(name).bufferedReader().use { it.readText() }
    val index = JSONObject(asset("issue.json"))
    require(index.getInt("schemaVersion") == 1)
    val files = index.getJSONArray("files")
    return List(files.length()) { asset(files.getString(it)) }
}

internal fun decodeCard(raw: String): Card = with(JSONObject(raw)) {
    require(getInt("schemaVersion") == 1)
    val ref = CardRef(getString("contentId"), getInt("revision"))
    val source = getJSONObject("source")
    val body = when (getString("template")) {
        "code-compare" -> {
            // The original P0 snapshot has no setup or context fields. Do not rewrite its JSON.
            val legacy = ref == CardRef("python.dict-get", 1)
            val cases = getJSONArray("cases")
            Code(
                setup = if (legacy) "user = {input}" else getString("setup"),
                expression = getString("expression"),
                function = getString("function"),
                signature = getString("signature"),
                context = if (legacy) {
                    "user 是一份用户资料。key 是要找的键 name，default 是缺少这个键时用的备选昵称「匿名」。"
                } else getString("context"),
                explanation = getString("explanation"),
                examples = List(cases.length()) { i ->
                    with(cases.getJSONObject(i)) {
                        Example(getString("id"), getString("label"), getString("input"),
                            getString("result"), getString("reason"))
                    }
                },
                omitLine = if (has("omitLine")) getInt("omitLine") else null,
            )
        }
        "bug-trace" -> {
            val traces = getJSONArray("traces")
            Bug(List(traces.length()) { i ->
                with(traces.getJSONObject(i)) {
                    val steps = getJSONArray("steps")
                    Trace(getString("id"), getString("label"), getString("code"), List(steps.length()) { s ->
                        with(steps.getJSONArray(s)) {
                            Step(getString(0), getString(1), getInt(2), getInt(3))
                        }
                    })
                }
            }, getString("explanation"))
        }
        "story" -> Story(
            Art.valueOf(getString("art")), getString("caption"), getString("answer"),
            getString("detail"), getString("note"),
        )
        else -> error("Unsupported template")
    }
    Card(
        ref, getString("language"), getString("topic"), getString("title"), getString("intro"),
        Source(source.getString("title"), source.getString("url"), source.getString("license"),
            source.optString("licenseUrl").ifBlank { null }),
        body,
    )
}
