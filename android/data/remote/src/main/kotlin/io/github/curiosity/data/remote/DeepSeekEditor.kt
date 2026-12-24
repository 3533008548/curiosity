package io.github.curiosity.data.remote

import android.content.Context
import android.content.SharedPreferences
import io.github.curiosity.core.contracts.EditorFailure
import io.github.curiosity.core.contracts.EditorGateway
import io.github.curiosity.core.model.Conversation
import io.github.curiosity.core.model.Reply
import io.github.curiosity.core.model.Selection
import java.net.SocketTimeoutException
import java.net.URL
import java.time.LocalDate
import java.time.ZoneId
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val MODEL = "deepseek-flash"
private const val ENDPOINT = "https://api.deepseek.com/chat/completions"

internal fun payload(s: Selection, thread: Conversation, instruction: String): ByteArray {
    val messages = JSONArray()
    fun add(role: String, value: String) {
        messages.put(JSONObject().put("role", role).put("content", value))
    }
    // Only the two reviewed inputs of this revision. No evaluation of downloaded expressions.
    val hint = if (s.ref.id == "python.rstrip" && s.ref.revision == 1) {
        val input = s.lines.first().substringAfter("= ").removeSurrounding("\"")
        val prefix = input.trimEnd('.', 't', 'x')
        val tail = input.drop(prefix.length)
        "\n本机已核验：'$input' = '$prefix' + '$tail'。删去的整个片段正好是 '$tail'，总长 " +
            tail.length + "，保留 '$prefix'。只按完整片段说明，不要列出逐字删除的顺序。"
    } else ""
    add("system", instruction + hint)
    add("user", "本次实验\n" + s.preview())
    thread.context.forEach {
        add("user", it.question.text)
        add("assistant", it.answer.text)
    }
    add("user", thread.draft.mode.label + "\n" + thread.draft.text)
    return JSONObject().put("model", MODEL).put("messages", messages)
        .put("thinking", JSONObject().put("type", "disabled"))
        .put("temperature", 0.15).put("max_tokens", 384).put("stream", true)
        .put("stream_options", JSONObject().put("include_usage", true)).toString().toByteArray()
}

internal fun parseStream(next: () -> String?, onText: (String) -> Unit): Reply {
    val text = StringBuilder()
    var finished = false
    var tokens: Int? = null
    while (true) {
        val line = next() ?: throw EditorFailure("回答中断，草稿已保留")
        if (!line.startsWith("data:")) continue
        val data = line.removePrefix("data:").trim()
        if (data == "[DONE]") {
            if (!finished || text.isBlank() || tokens == null) throw EditorFailure("回答不完整，草稿已保留")
            return Reply(text.toString(), MODEL, tokens)
        }
        val event = JSONObject(data)
        if (event.has("error")) throw EditorFailure("模型暂时不可用")
        event.optJSONObject("usage")?.let {
            val count = it.getInt("prompt_tokens") + it.getInt("completion_tokens")
            require(count >= 0)
            tokens = count
        }
        val choice = event.getJSONArray("choices").optJSONObject(0) ?: continue
        val delta = choice.optJSONObject("delta")
        if (delta != null && !delta.isNull("content")) {
            text.append(delta.getString("content"))
            require(text.length <= 6000)
            onText(text.toString())
        }
        if (!choice.isNull("finish_reason")) {
            if (choice.getString("finish_reason") != "stop") throw EditorFailure("回答未完成，请缩小问题范围")
            finished = true
        }
    }
}

internal class DailyLimit(private val prefs: SharedPreferences) {
    private fun today() = LocalDate.now(ZoneId.of("Asia/Shanghai")).toString()
    fun used(day: String = today()) = if (prefs.getString("day", null) == day) prefs.getInt("used", 0) else 0

    @Synchronized fun reserve(day: String = today()) {
        val count = used(day)
        if (count >= 20) throw EditorFailure("本机今日已发送 20 次，请明天再试")
        check(prefs.edit().putString("day", day).putInt("used", count + 1).commit())
    }
}

internal fun status(code: Int) {
    if (code == 200) return
    throw EditorFailure(when (code) {
        401, 403 -> "密钥未通过验证，请在设置中更换"
        402 -> "DeepSeek 账户余额不足"
        429 -> "请求过于频繁，请稍后再试"
        400, 422 -> "模型未接受这个问题，请修改后重试"
        else -> "服务暂时不可用，草稿已保留"
    })
}

class DeepSeekEditor(private val app: Context, private val key: DeviceCredential) : EditorGateway {
    private val instructions by lazy { app.assets.open("editor.txt").bufferedReader().use { it.readText().trim() } }
    private val quota by lazy { DailyLimit(app.getSharedPreferences("editor-attempts", Context.MODE_PRIVATE)) }
    fun attempts() = quota.used()

    override suspend fun ask(selection: Selection, thread: Conversation, onText: (String) -> Unit): Reply =
        withContext(Dispatchers.IO) {
            val bytes = payload(selection, thread, instructions)
            val conn = URL(ENDPOINT).openConnection() as HttpsURLConnection
            suspendCancellableCoroutine { continuation ->
                continuation.invokeOnCancellation {
                    Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable { conn.disconnect() })
                }
                try {
                    val result = runCatching {
                        conn.instanceFollowRedirects = false
                        conn.useCaches = false
                        conn.connectTimeout = 8_000
                        conn.readTimeout = 35_000
                        conn.requestMethod = "POST"
                        conn.setRequestProperty("Content-Type", "application/json")
                        conn.setRequestProperty("Accept", "text/event-stream")
                        conn.doOutput = true
                        conn.setFixedLengthStreamingMode(bytes.size)
                        val secret = try { key.read() } catch (_: Exception) {
                            throw EditorFailure("无法读取本机密钥，请在设置中删除后重新填写")
                        }
                        try {
                            conn.setRequestProperty("Authorization", "Bearer " + secret.decodeToString())
                        } finally { secret.fill(0) }
                        if (!continuation.isActive) return@suspendCancellableCoroutine
                        quota.reserve()
                        conn.outputStream.use { it.write(bytes) }
                        status(conn.responseCode)
                        conn.inputStream.bufferedReader().use { reader ->
                            parseStream({ if (continuation.isActive) reader.readLine() else null }, onText)
                        }
                    }.recoverCatching { e ->
                        when (e) {
                            is EditorFailure -> throw e
                            is SocketTimeoutException -> throw EditorFailure("等待超时，草稿已保留")
                            else -> throw EditorFailure("连接中断，请检查手机网络。草稿已保留")
                        }
                    }
                    continuation.resumeWith(result)
                } finally { conn.disconnect() }
            }
        }
}
