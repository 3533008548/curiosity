package io.github.curiosity.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.curiosity.core.design.MarginNote
import io.github.curiosity.core.design.Paper
import io.github.curiosity.core.model.IntentMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorSheet(model: EditorModel, paired: Boolean, onSettings: () -> Unit) {
    val state by model.view.collectAsStateWithLifecycle()
    val s = state.selection ?: return
    val thread = state.thread
    val focus = LocalFocusManager.current
    var preview by remember(s.key) { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = model::close, containerColor = Paper.page,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxHeight(.92f).fillMaxWidth().imePadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("问主编", fontFamily = FontFamily.Serif, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("   " + s.language + " · 第 " + s.line + " 行", color = Paper.red,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = model::close) { Text("回到原文") }
            }
            if (thread == null) {
                Text(state.error ?: "正在找回这行的对话…")
                return@Column
            }
            val scroll = rememberScrollState()
            LaunchedEffect(preview, thread.turns.size, state.partial) {
                scroll.scrollTo(if (preview) 0 else scroll.maxValue)
            }
            Column(Modifier.weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.label + (if (s.omitted == s.line) " · 此行已删" else "") +
                    "  /  修订 " + s.ref.revision, color = Paper.muted, fontSize = 13.sp)
                SelectionContainer {
                    Text(if (preview) s.preview() else s.text, fontFamily = FontFamily.Monospace, color = Paper.teal,
                        modifier = Modifier.fillMaxWidth().background(Paper.wash).padding(12.dp))
                }
                if (preview) {
                    Text("发送前核对", color = Paper.red, fontWeight = FontWeight.Bold)
                    Text("手机发送定位信息，电脑从本期还原上方原文，连同下列前文和问题交给 DeepSeek Flash。")
                    Text(s.ref.id + " · " + s.example + " · 步骤 " + s.step + " · " + thread.draft.mode.label,
                        color = Paper.muted, fontSize = 13.sp)
                }
                val visible = if (preview) thread.context else thread.turns
                if (visible.isEmpty() && !preview) {
                    MarginNote("从这一句开始。试着问「删了会怎样」，或选一种讲法。更换输入时，对话会分开保存。")
                    Text("本卡参考", color = Paper.muted, fontSize = 13.sp)
                    SelectionContainer { Text(s.source, fontSize = 13.sp, color = Paper.teal) }
                }
                for (turn in visible) key(turn.question.id) {
                    HorizontalDivider(color = Paper.rule)
                    Text("你  ·  " + turn.question.text, color = Paper.ink, fontWeight = FontWeight.Bold)
                    SelectionContainer { Text(turn.answer.text, lineHeight = 25.sp) }
                    if (!preview) Text(turn.answer.model + "  ·  " + turn.answer.tokens + " tokens",
                        color = Paper.muted, fontSize = 12.sp)
                }
                if (preview) {
                    Text("本次问题  ·  " + thread.draft.text, fontWeight = FontWeight.Bold)
                    Text("电脑仅在内存暂存回答 5 分钟供重试。模型方可能留存输入输出，并将去标识化内容用于训练。请勿发送隐私或密钥。可随时在设置中断开。", fontSize = 14.sp)
                } else if (state.busy) {
                    Text(thread.draft.text, fontWeight = FontWeight.Bold)
                    Text(state.partial.ifBlank { "主编正在读这段代码…" }, lineHeight = 25.sp)
                }
            }
            state.error?.let { Text(it, color = Paper.red, fontSize = 14.sp) }
            if (!preview && !state.busy) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (mode in IntentMode.entries) {
                        FilterChip(selected = thread.draft.mode == mode, label = { Text(mode.label) }, onClick = {
                            model.edit(thread.draft.text.ifBlank { if (mode == IntentMode.FREE) "" else "这一句干吗的？" }, mode)
                        })
                    }
                }
                OutlinedTextField(thread.draft.text, { model.edit(it, thread.draft.mode) },
                    label = { Text(if (thread.turns.isEmpty()) "想弄懂哪一点？" else "接着追问") },
                    maxLines = 3, modifier = Modifier.fillMaxWidth())
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                when {
                    state.busy -> {
                        Text("停止后保留草稿", color = Paper.muted)
                        TextButton(onClick = model::stop) { Text("停止") }
                    }
                    preview -> {
                        TextButton(onClick = { preview = false }) { Text("返回修改") }
                        Button(onClick = { preview = false; model.send() }) { Text("确认发送") }
                    }
                    else -> {
                        Text(if (paired) "仅带最近两轮" else "未连接 · 草稿存本机", color = Paper.muted, fontSize = 13.sp)
                        Button(
                            enabled = !paired || thread.draft.text.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = Paper.ink),
                            onClick = {
                                focus.clearFocus()
                                if (!paired) { model.close(); onSettings() } else preview = true
                            },
                        ) { Text(if (!paired) "去配对" else if (state.error == null) "查看将发送的内容" else "核对并重试") }
                    }
                }
            }
        }
    }
}
