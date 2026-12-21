package com.azssh.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.azssh.data.Snippet
import com.azssh.ui.components.AzField
import com.azssh.ui.theme.Az

/**
 * 快捷命令面板：列表点击直接发送到当前会话，支持新增、编辑、删除。
 * 新增/编辑/删除确认都在同一弹窗内切换，避免多层 Dialog。
 */
@Composable
fun SnippetPanel(
    snippets: List<Snippet>,
    onSend: (Snippet) -> Unit,
    onSave: (Snippet) -> Unit,
    onDelete: (Snippet) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf<Snippet?>(null) }
    var pendingDelete by remember { mutableStateOf<Snippet?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Az.Surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, Az.Border),
        ) {
            Column(Modifier.width(520.dp).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("快捷命令", style = MaterialTheme.typography.titleMedium, color = Az.TextPrimary)
                        Text(
                            "点击命令行直接发送到当前会话",
                            style = MaterialTheme.typography.labelSmall,
                            color = Az.TextMuted,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = Az.TextMuted, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.height(14.dp))

                val editing = draft
                val deleting = pendingDelete
                when {
                    editing != null -> SnippetEditor(
                        initial = editing,
                        onCancel = { draft = null },
                        onSave = { saved ->
                            onSave(saved)
                            draft = null
                        },
                    )

                    deleting != null -> DeleteConfirm(
                        snippet = deleting,
                        onCancel = { pendingDelete = null },
                        onConfirm = {
                            onDelete(deleting)
                            pendingDelete = null
                        },
                    )

                    else -> SnippetList(
                        snippets = snippets,
                        onSend = { onSend(it); onDismiss() },
                        onEdit = { draft = it },
                        onDelete = { pendingDelete = it },
                        onAdd = {
                            draft = Snippet(id = "", name = "", command = "")
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SnippetList(
    snippets: List<Snippet>,
    onSend: (Snippet) -> Unit,
    onEdit: (Snippet) -> Unit,
    onDelete: (Snippet) -> Unit,
    onAdd: () -> Unit,
) {
    if (snippets.isEmpty()) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("还没有快捷命令", style = MaterialTheme.typography.bodyMedium, color = Az.TextSecondary)
            Spacer(Modifier.height(6.dp))
            Text(
                "把常用的排查、部署命令存下来，之后一键执行",
                style = MaterialTheme.typography.labelSmall,
                color = Az.TextMuted,
            )
        }
    } else {
        LazyColumn(
            Modifier.heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(snippets, key = { it.id }) { snippet ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Az.SurfaceHigh)
                        .border(1.dp, Az.Border, RoundedCornerShape(10.dp))
                        .clickable { onSend(snippet) }
                        .padding(start = 12.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            snippet.name.ifBlank { "未命名命令" },
                            style = MaterialTheme.typography.labelLarge,
                            color = Az.TextPrimary,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            snippet.command,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = Az.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { onEdit(snippet) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Outlined.Edit, contentDescription = "编辑", tint = Az.TextSecondary, modifier = Modifier.size(15.dp))
                    }
                    IconButton(onClick = { onDelete(snippet) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Outlined.Delete, contentDescription = "删除", tint = Az.Red.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Button(
            onClick = onAdd,
            colors = ButtonDefaults.buttonColors(containerColor = Az.Accent, contentColor = Color(0xFF04141A)),
            shape = RoundedCornerShape(10.dp),
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("新建命令")
        }
    }
}

@Composable
private fun SnippetEditor(
    initial: Snippet,
    onCancel: () -> Unit,
    onSave: (Snippet) -> Unit,
) {
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var command by remember(initial.id) { mutableStateOf(initial.command) }
    var appendEnter by remember(initial.id) { mutableStateOf(initial.appendEnter) }

    Column(Modifier.fillMaxWidth()) {
        AzField(value = name, onValueChange = { name = it }, label = "名称", placeholder = "如：查看磁盘占用")
        Spacer(Modifier.height(10.dp))
        AzField(
            value = command,
            onValueChange = { command = it },
            label = "命令",
            placeholder = "如：df -h",
            singleLine = false,
            minLines = 3,
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("发送后自动回车", style = MaterialTheme.typography.bodySmall, color = Az.TextPrimary)
                Text("关闭则只输入命令，需要手动按回车", style = MaterialTheme.typography.labelSmall, color = Az.TextMuted)
            }
            Switch(
                checked = appendEnter,
                onCheckedChange = { appendEnter = it },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF04141A),
                    checkedTrackColor = Az.Accent,
                    uncheckedThumbColor = Az.TextMuted,
                    uncheckedTrackColor = Az.SurfaceHigh,
                ),
            )
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel) { Text("取消", color = Az.TextSecondary) }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim().ifBlank { "未命名命令" },
                            command = command.trim(),
                            appendEnter = appendEnter,
                        )
                    )
                },
                enabled = command.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Az.Accent, contentColor = Color(0xFF04141A)),
                shape = RoundedCornerShape(10.dp),
            ) { Text("保存") }
        }
    }
}

@Composable
private fun DeleteConfirm(
    snippet: Snippet,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            "删除快捷命令「${snippet.name.ifBlank { "未命名命令" }}」？",
            style = MaterialTheme.typography.bodyMedium,
            color = Az.TextPrimary,
        )
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel) { Text("取消", color = Az.TextSecondary) }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Az.Red, contentColor = Color(0xFF1A0505)),
                shape = RoundedCornerShape(10.dp),
            ) { Text("删除") }
        }
    }
}
