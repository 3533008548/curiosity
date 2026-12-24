package io.github.curiosity.data.remote

import io.github.curiosity.core.contracts.EditorFailure
import io.github.curiosity.core.contracts.EditorGateway
import io.github.curiosity.core.model.Conversation
import io.github.curiosity.core.model.Reply
import io.github.curiosity.core.model.Selection
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal fun payload(s: Selection, thread: Conversation): ByteArray {
    val history = JSONArray()
    for (t in thread.context) history.put(JSONObject().put("question", t.question.text).put("answer", t.answer.text))
    return JSONObject().put("id", thread.draft.id).put("card", s.ref.id).put("revision", s.ref.revision)
        .put("example", s.example).put("step", s.step).put("line", s.line)
        .put("mode", thread.draft.mode.label).put("question", thread.draft.text).put("history", history)
        .toString().toByteArray()
}

class OnlineEditor(
    private val connect: () -> HttpURLConnection,
    private val credential: () -> String,
) : EditorGateway {
    override suspend fun ask(selection: Selection, thread: Conversation, onText: (String) -> Unit): Reply =
        withContext(Dispatchers.IO) {
            val token = credential()
            if (token.isBlank()) throw EditorFailure("请在设置中输入电脑上的配对码")
            val conn = connect()
            suspendCancellableCoroutine { continuation ->
                continuation.invokeOnCancellation {
                    Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable { conn.disconnect() })
                }
                try {
                    val reply = runCatching {
                        val bytes = payload(selection, thread)
                        conn.requestMethod = "POST"
                        conn.setRequestProperty("Authorization", "Bearer " + token)
                        conn.setRequestProperty("Content-Type", "application/json")
                        conn.doOutput = true
                        conn.readTimeout = 48_000
                        conn.setFixedLengthStreamingMode(bytes.size)
                        conn.outputStream.use { it.write(bytes) }
                        when (conn.responseCode) {
                            200 -> Unit
                            401 -> throw EditorFailure("配对码已失效，请重新配对")
                            429 -> throw EditorFailure("今日次数已用完或请求过于频繁")
                            409 -> throw EditorFailure("这次请求已提交，请稍后重试。修改问题可另开一次请求")
                            422 -> throw EditorFailure("找不到对应的代码版本或输入")
                            else -> throw IOException()
                        }
                        conn.inputStream.bufferedReader().use { reader ->
                            parseReply(thread.draft.id, { if (continuation.isActive) reader.readLine() else null }, onText)
                        }
                    }.recoverCatching { e ->
                        when (e) {
                            is EditorFailure -> throw e
                            is SocketTimeoutException -> throw EditorFailure("等待超时，草稿已保留")
                            else -> throw EditorFailure("连接中断，请检查电脑服务和 USB 连接")
                        }
                    }
                    continuation.resumeWith(reply)
                } finally {
                    conn.disconnect()
                }
            }
        }
}

internal fun parseReply(id: String, next: () -> String?, onText: (String) -> Unit): Reply {
    val text = StringBuilder()
    while (true) {
        val part = JSONObject(next() ?: throw EditorFailure("回答中断，可重试"))
        when {
            part.has("error") -> throw EditorFailure(when (part.getString("error")) {
                "timeout" -> "模型响应超时"
                "quota" -> "模型额度不足或限流"
                "unconfigured" -> "电脑尚未配置模型"
                "provider-401", "provider-403" -> "模型认证失败，请检查电脑上的服务密钥"
                else -> "回答中断，可重试"
            })
            part.has("delta") -> {
                text.append(part.getString("delta"))
                require(text.length <= 6000)
                onText(text.toString())
            }
            else -> {
                require(part.getString("done") == id && text.isNotBlank())
                val usage = part.getJSONObject("usage")
                val count = usage.getInt("prompt_tokens") + usage.getInt("completion_tokens")
                require(count >= 0)
                return Reply(text.toString(), part.getString("model"), count)
            }
        }
    }
}
