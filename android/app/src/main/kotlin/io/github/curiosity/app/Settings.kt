package io.github.curiosity.app

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.curiosity.core.contracts.Archive
import io.github.curiosity.core.design.Headline
import io.github.curiosity.core.design.Paper
import io.github.curiosity.feature.update.UpdateModel
import io.github.curiosity.feature.update.UpdatePanel
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun Settings(app: CuriosityApp, updates: UpdateModel, back: () -> Unit) {
    BackHandler(onBack = back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = back) { Text("←  返回") }
        Headline("设置")
        UpdatePanel(updates)
        HorizontalDivider(color = Paper.rule)
        Text("主编连接", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("通过 USB 连接电脑。只在你确认发送后联系 DeepSeek Flash。配对码只在本次运行中有效。")
        if (app.paired) {
            Text("已填写配对码 · 发送时验证", color = Paper.teal)
            TextButton(onClick = { app.pair("") }) { Text("断开主编") }
        } else {
            var input by remember { mutableStateOf("") }
            OutlinedTextField(input, { if (it.length <= 16) input = it.trim() },
                label = { Text("电脑配对码 · 16 位") }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, visualTransformation = PasswordVisualTransformation())
            Button(onClick = { app.pair(input); input = "" },
                enabled = input.matches(Regex("[a-f0-9]{16}"))) { Text("使用配对码") }
        }
        HorizontalDivider(color = Paper.rule)
        BackupPanel(app.store.archive)
    }
}

@Composable
private fun BackupPanel(archive: Archive) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Uri?>(null) }
    var notice by remember { mutableStateOf("") }
    fun handle(restore: Boolean, uri: Uri) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (restore) {
                        val data = ByteArrayOutputStream()
                        checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                            val buffer = ByteArray(8192)
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                require(data.size() + n <= 8 * 1024 * 1024)
                                data.write(buffer, 0, n)
                            }
                        }
                        archive.restore(data.toByteArray())
                    } else {
                        val bytes = archive.export()
                        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
                    }
                }
                notice = "已导出备份"
                if (restore) context.startActivity(Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { notice = if (restore) "恢复失败，检查文件格式和完整性" else "无法导出，请检查存储空间" }
            finally { busy = false }
        }
    }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        if (it != null) handle(false, it)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { confirm = it }
    Text("阅读备份", fontSize = 18.sp, fontWeight = FontWeight.Bold)
    Text("明文文件包含阅读记录、收藏、对话和草稿，不含配对码。请选择可信的本地位置，仅恢复自己的备份。", color = Paper.muted)
    Row {
        TextButton(enabled = !busy, onClick = { create.launch("curiosity-backup.json") }) { Text("导出备份") }
        TextButton(enabled = !busy, onClick = { open.launch(arrayOf("application/json", "text/plain")) }) { Text("恢复备份") }
    }
    if (notice.isNotEmpty()) Text(notice)
    confirm?.let { uri ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text("替换现有阅读记录？") },
            text = { Text("会用所选文件替换全部收藏、进度和对话。建议先导出当前记录。") },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("取消") } },
            confirmButton = { Button(onClick = { confirm = null; handle(true, uri) }) { Text("确认恢复") } })
    }
}
