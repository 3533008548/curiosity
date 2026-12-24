package io.github.curiosity.feature.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.curiosity.core.contracts.Archive
import io.github.curiosity.core.contracts.PackageInstallerPort
import io.github.curiosity.core.contracts.Release
import io.github.curiosity.core.contracts.ReleaseSource
import io.github.curiosity.core.contracts.UpdateFailure
import io.github.curiosity.core.design.Paper
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class Status(
    val message: String = "", val release: Release? = null, val file: File? = null,
    val busy: Boolean = false, val percent: Int? = null, val permission: Boolean = false,
)

class UpdateModel(
    private val source: ReleaseSource, private val installer: PackageInstallerPort,
    private val archive: Archive,
) : ViewModel() {
    private val state = MutableStateFlow(Status())
    internal val view = state.asStateFlow()
    internal val version get() = installer.version
    private var work: Job? = null

    init {
        val target = installer.pending()
        if (target > 0 && version >= target) run("正在复核记录") {
            check(archive.check())
            installer.acknowledge()
            state.value = Status("升级已完成 · 版本和记录复核通过")
        } else resume()
    }

    internal fun resume() {
        val result = installer.result()
        if (result != null) {
            installer.acknowledge()
            state.value = Status(result)
        } else if (state.value.file != null) {
            state.update { it.copy(permission = installer.canInstall) }
        } else if (!state.value.busy && installer.pending() > version) {
            state.value = Status("仍为原版本。若已取消安装，可重新检查更新")
        }
    }

    private fun run(message: String, block: suspend () -> Unit) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, message = message) }
        work = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                state.value.file?.delete()
                val reason = (e as? UpdateFailure)?.reason
                    ?: if (installer.pending() in 1..version) "版本已升级，记录复核失败。请保留备份"
                    else "检查或安装未完成，请检查网络和发行包"
                state.value = Status(reason)
            }
        }
    }

    internal fun checkLatest() {
        if (state.value.busy) return
        dismiss()
        run("正在检查") {
            val item = source.latest()
            state.value = if (item.versionCode <= version) Status("当前版本无需更新")
                else Status(if (installer.skipped() == item.versionCode) "你跳过了此版本，仍可手动下载" else "有可用更新", item)
        }
    }

    internal fun download() {
        val item = state.value.release ?: return
        run("正在下载并验证") {
            state.update { it.copy(percent = 0) }
            val file = installer.download(item, source) { n -> state.update { it.copy(percent = n) } }
            state.value = Status("包名、版本、摘要和签名均已核对", item, file, permission = installer.canInstall)
        }
    }

    internal fun install() {
        val file = state.value.file ?: return
        val item = state.value.release ?: return
        if (!installer.canInstall) {
            try { installer.requestPermission() }
            catch (_: Exception) { state.update { it.copy(message = "请从系统设置查看本应用安装权限") } }
            return
        }
        run("准备交给系统确认") {
            if (item.migration) installer.snapshot(archive.export())
            installer.install(item, file)
            state.value = Status("等待系统确认，重启后会复核版本和记录")
        }
    }

    internal fun dismiss(skip: Boolean = false) {
        if (skip) state.value.release?.let { installer.skip(it.versionCode) }
        work?.cancel()
        state.value.file?.delete()
        state.value = Status(if (skip) "已跳过，可手动重新检查" else "")
    }

    override fun onCleared() { state.value.file?.delete() }
}

@Composable
fun UpdatePanel(model: UpdateModel) {
    val state by model.view.collectAsStateWithLifecycle()
    LifecycleResumeEffect(model) {
        model.resume()
        onPauseOrDispose { }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("应用更新", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("GitHub · 3533008548/curiosity · 当前版本号 " + model.version, color = Paper.muted)
        if (state.message.isNotEmpty()) Text(state.message, color = Paper.teal)
        state.release?.let { item ->
            Text(item.versionName + "  ·  " + (item.sizeBytes / 1024) + " KB  ·  " +
                if (item.migration) "安装前备份" else "无需迁移数据")
            item.notes.forEach { Text(it) }
        }
        when {
            state.busy -> state.percent?.let {
                LinearProgressIndicator(progress = { it / 100f }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { model.dismiss() }) { Text("取消下载") }
            }
            state.file != null -> {
                if (!state.permission) Text("系统需要你允许本应用安装更新。拒绝后仍可正常阅读。")
                Row {
                    Button(onClick = { model.install() }) { Text(if (state.permission) "安装更新" else "查看来源权限") }
                    TextButton(onClick = { model.dismiss() }) { Text("取消") }
                }
            }
            state.release != null -> Row {
                Button(onClick = model::download) { Text("下载更新") }
                TextButton(onClick = { model.dismiss(true) }) { Text("跳过此版") }
                TextButton(onClick = { model.dismiss() }) { Text("稍后") }
            }
            else -> Button(onClick = model::checkLatest) { Text("检查更新") }
        }
    }
}
