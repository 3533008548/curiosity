package io.github.curiosity.data.local

import io.github.curiosity.core.model.CardRef
import io.github.curiosity.core.model.CodeCard
import io.github.curiosity.core.model.Example
import org.json.JSONObject

internal fun decodeCard(raw: String): CodeCard = with(JSONObject(raw)) {
    require(getInt("schemaVersion") == 1 && getString("template") == "code-compare")
    val cases = getJSONArray("cases")
    val source = getJSONObject("source")
    CodeCard(
        ref = CardRef(getString("contentId"), getInt("revision")),
        language = getString("language"),
        topic = getString("topic"),
        difficulty = getString("difficulty"),
        title = getString("title"),
        intro = getString("intro"),
        expression = getString("expression"),
        function = getString("function"),
        signature = getString("signature"),
        explanation = getString("explanation"),
        examples = List(cases.length()) { index ->
            with(cases.getJSONObject(index)) {
                Example(
                    id = getString("id"),
                    label = getString("label"),
                    input = getString("input"),
                    result = getString("result"),
                    reason = getString("reason"),
                )
            }
        },
        sourceTitle = source.getString("title"),
        sourceUrl = source.getString("url"),
    )
}
