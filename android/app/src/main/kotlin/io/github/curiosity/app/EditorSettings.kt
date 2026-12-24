package io.github.curiosity.app

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.curiosity.core.design.Paper
import io.github.curiosity.data.remote.DeviceCredential
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun EditorSettings(app: CuriosityApp, back: () -> Unit) {
    val configured by app.key.configured.collectAsState()
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(!configured) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val window = checkNotNull(LocalActivity.current).window

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("问主编  ·  DeepSeek Flash", fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text("手机直接连接 api.deepseek.com。仅在确认发送时使用你的 API 额度。", color = Paper.muted)
        if (editing) {
            // Never restore the typed credential via saved instance state, logs or a backup.
            var input by remember { mutableStateOf("") }
            DisposableEffect(window) {
                val flag = WindowManager.LayoutParams.FLAG_SECURE
                val alreadySet = window.attributes.flags and flag != 0
                window.addFlags(flag)
                onDispose { if (!alreadySet) window.clearFlags(flag) }
            }
            BackHandler(enabled = configured && !busy) { editing = false }
            OutlinedTextField(
                value = input, onValueChange = { if (it.length <= 520) input = it.trim() },
                label = { Text("DeepSeek API Key") },
                placeholder = { Text("粘贴以 sk- 开头的密钥") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                enabled = !busy, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            if (input.isNotEmpty() && !DeviceCredential.valid(input)) {
                Text("请填写完整密钥，不带引号或 Bearer", color = Paper.red, fontSize = 13.sp)
            }
            Text("仅在这台手机加密保存，不随阅读记录导出。保存时不联网，首次提问时验证。", fontSize = 14.sp)
            Row {
                Button(enabled = !busy && DeviceCredential.valid(input), onClick = {
                    busy = true
                    scope.launch {
                        try {
                            app.key.save(input)
                            input = ""
                            editing = false
                            error = ""
                            back()
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { error = "系统无法加密保存，请检查手机存储或删除旧密钥后重试" }
                        finally { busy = false }
                    }
                }) { Text("保存并返回") }
                if (configured) TextButton(enabled = !busy, onClick = { editing = false }) { Text("取消") }
            }
        } else {
            Text("已在本机保存密钥", color = Paper.teal)
            Row {
                TextButton(onClick = { editing = true }) { Text("更换密钥") }
                TextButton(onClick = { confirm = true }) { Text("删除密钥", color = Paper.red) }
            }
        }
        if (error.isNotEmpty()) Text(error, color = Paper.red)
        Text("本机今日尝试 " + app.editor.attempts() + " / 20 次 · 北京时间零点重置",
            fontSize = 13.sp, color = Paper.muted)
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("删除本机密钥？") },
        text = { Text("会停止在线追问，历史对话、草稿和收藏仍保留。这不会撤销平台上的密钥。") },
        confirmButton = {
            Button(onClick = {
                confirm = false
                scope.launch {
                    try { app.key.remove(); editing = true; error = "" }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = "未能删除，请重试" }
                }
            }) { Text("确认删除") }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } },
    )
}
