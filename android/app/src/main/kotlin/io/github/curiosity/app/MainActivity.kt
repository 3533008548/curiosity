package io.github.curiosity.app

import android.app.Application
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.StatFs
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.curiosity.core.design.Headline
import io.github.curiosity.core.design.Paper
import io.github.curiosity.core.design.PaperTheme
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.curiosity.data.local.DeviceStore
import io.github.curiosity.data.release.Installer
import io.github.curiosity.data.release.GitHubReleases
import io.github.curiosity.data.remote.DeepSeekEditor
import io.github.curiosity.data.remote.DeviceCredential
import io.github.curiosity.feature.editor.EditorModel
import io.github.curiosity.feature.editor.EditorSheet
import io.github.curiosity.feature.feed.Feed
import io.github.curiosity.feature.update.UpdateModel
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CuriosityApp : Application() {
    val store by lazy { DeviceStore(this) }
    val key by lazy { DeviceCredential(this) }
    val editor by lazy { DeepSeekEditor(this, key) }
    val source by lazy { GitHubReleases(packageName, Build.VERSION.SDK_INT) }
    val installer by lazy { Installer(this, BuildConfig.VERSION_CODE) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            PaperTheme {
                var about by rememberSaveable { mutableStateOf(false) }
                var settings by rememberSaveable { mutableStateOf(false) }
                val app = application as CuriosityApp
                val editor = viewModel { EditorModel(app.store.conversations, app.editor) }
                val updates = viewModel { UpdateModel(app.source, app.installer, app.store.archive) }
                Box(
                    Modifier.fillMaxSize().background(Paper.page).safeDrawingPadding(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(Modifier.widthIn(max = 600.dp).fillMaxSize()) {
                        if (settings) {
                            Settings(app, updates) { settings = false }
                        } else if (about) {
                            VersionPage({ about = false }, { settings = true })
                        } else {
                            Feed(
                                store = app.store.reading,
                                edition = "第 01 期",
                                onVersion = { about = true },
                                onAsk = editor::open,
                            )
                            val configured by app.key.configured.collectAsState()
                            EditorSheet(editor, configured) { settings = true }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionPage(onBack: () -> Unit, onSettings: () -> Unit) {
    BackHandler(onBack = onBack)
    val configuration = LocalConfiguration.current
    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current.density
    val context = LocalContext.current
    val freeSpace by produceState("读取中", context) {
        value = withContext(Dispatchers.IO) {
            Formatter.formatFileSize(context, StatFs(context.filesDir.path).availableBytes)
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TextButton(onClick = onBack) { Text("←  返回阅读") }
        Headline("关于好奇心")
        TextButton(onClick = onSettings) { Text("设置  ·  API Key、更新和备份  →") }
        val title = stringResource(when {
            BuildConfig.APPLICATION_ID.endsWith(".pilot") -> R.string.pilot_name
            BuildConfig.APPLICATION_ID.endsWith(".debug") -> R.string.trial_name
            else -> R.string.app_name
        })
        Text(title + " · 12 篇离线内容", color = Paper.red, fontWeight = FontWeight.Bold)
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val rows = listOf(
                    "版本" to (BuildConfig.VERSION_NAME + "  /  " + BuildConfig.VERSION_CODE),
                    "应用 ID" to BuildConfig.APPLICATION_ID,
                    "设备型号" to Build.MODEL,
                    "Android API" to Build.VERSION.SDK_INT.toString(),
                    "CPU 架构" to Build.SUPPORTED_ABIS.joinToString(),
                    "窗口" to ("${window.width} × ${window.height} px  /  " +
                        "${(window.width / density).roundToInt()} × ${(window.height / density).roundToInt()} dp"),
                    "密度" to (configuration.densityDpi.toString() + " dpi"),
                    "字体缩放" to (configuration.fontScale.toString() + " ×"),
                    "可用空间" to freeSpace,
                )
                for ((name, value) in rows) {
                    HorizontalDivider(color = Paper.rule)
                    Text(name, color = Paper.muted, fontSize = 13.sp)
                    Text(value, color = Paper.ink, fontSize = 16.sp)
                }
            }
        }
        Text(
            "收藏、实验进度和阅读操作只保存在本机。卸载或清除应用数据会丢失这些记录。",
            color = Paper.muted, modifier = Modifier.padding(vertical = 16.dp),
        )
    }
}
