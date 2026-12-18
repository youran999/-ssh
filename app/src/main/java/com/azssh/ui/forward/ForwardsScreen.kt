package com.azssh.ui.forward

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.azssh.data.ConfigState
import com.azssh.data.ForwardRule
import com.azssh.data.HostProfile
import com.azssh.ssh.ForwardManager
import com.azssh.ui.MainViewModel
import com.azssh.ui.components.AzField
import com.azssh.ui.components.ConfirmDialog
import com.azssh.ui.components.DropdownField
import com.azssh.ui.components.DropdownOption
import com.azssh.ui.components.EmptyState
import com.azssh.ui.components.PageHeader
import com.azssh.ui.components.Panel
import com.azssh.ui.components.StatusDot
import com.azssh.ui.components.Tag
import com.azssh.ui.theme.Az

@Composable
fun ForwardsScreen(vm: MainViewModel, config: ConfigState) {
    val statuses by vm.forwardStatuses.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<ForwardRule?>(null) }
    var deleting by remember { mutableStateOf<ForwardRule?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp, vertical = 22.dp)
    ) {
        PageHeader(
            title = "转发",
            subtitle = "本地端口转发（ssh -L）· 仅监听 127.0.0.1，避免暴露到局域网",
        ) {
            Button(
                onClick = {
                    editing = ForwardRule(
                        id = "new-${System.nanoTime()}",
                        hostId = config.hosts.firstOrNull()?.id ?: "",
                        label = "",
                        localPort = 8080,
                        remoteHost = "127.0.0.1",
                        remotePort = 80,
                    )
                },
                enabled = config.hosts.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = Az.Accent, contentColor = Color(0xFF04141A)),
                shape = RoundedCornerShape(10.dp),
            ) {
                Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("新建规则")
            }
        }

        Spacer(Modifier.height(18.dp))

        if (config.forwards.isEmpty()) {
            EmptyState(
                title = "还没有转发规则",
                description = "把远程数据库、Web 面板等端口映射到平板的 127.0.0.1",
                modifier = Modifier.weight(1f),
            ) {
                if (config.hosts.isNotEmpty()) {
                    Button(
                        onClick = {
                            editing = ForwardRule(
                                id = "new-${System.nanoTime()}",
                                hostId = config.hosts.first().id,
                                label = "",
                                localPort = 8080,
                                remoteHost = "127.0.0.1",
                                remotePort = 80,
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Az.Accent, contentColor = Color(0xFF04141A)),
                    ) { Text("新建规则") }
                }
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(config.forwards, key = { it.id }) { rule ->
                    val host = config.host(rule.hostId)
                    ForwardCard(
                        rule = rule,
                        host = host,
                        status = statuses[rule.id] ?: ForwardManager.Status(),
                        onToggle = {
                            val running = statuses[rule.id]?.running == true || vm.forwardStatuses.value[rule.id]?.pending == true
                            if (running) vm.stopForward(rule.id) else vm.startForward(rule)
                        },
                        onEdit = { editing = rule },
                        onDelete = { deleting = rule },
                    )
                }
            }
        }
    }

    editing?.let { draft ->
        val isNew = draft.id.startsWith("new-")
        ForwardEditorDialog(
            initial = draft,
            config = config,
            onDismiss = { editing = null },
            onSave = { rule ->
                val final = if (isNew) rule.copy(id = java.util.UUID.randomUUID().toString()) else rule
                vm.saveForward(final)
                editing = null
                if (isNew && final.autoStart) vm.startForward(final)
            },
        )
    }

    deleting?.let { rule ->
        ConfirmDialog(
            title = "删除规则",
            message = "确定删除「${rule.label.ifBlank { "${rule.localPort} → ${rule.remoteHost}:${rule.remotePort}" }}」？正在运行的转发会停止。",
            confirmText = "删除",
            danger = true,
            onDismiss = { deleting = null },
            onConfirm = {
                vm.deleteForward(rule.id)
                deleting = null
            },
        )
    }
}

@Composable
private fun ForwardCard(
    rule: ForwardRule,
    host: HostProfile?,
    status: ForwardManager.Status,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(
                when {
                    status.error != null -> Az.Red
                    status.running -> Az.Green
                    status.pending -> Az.Amber
                    else -> Az.TextMuted
                }
            )
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    rule.label.ifBlank { "本地 ${rule.localPort} 转发" },
                    style = MaterialTheme.typography.titleMedium,
                    color = Az.TextPrimary,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    host?.let { "${it.name.ifBlank { it.host }} · ${it.username}@${it.host}" } ?: "主机已删除",
                    style = MaterialTheme.typography.labelSmall,
                    color = Az.TextMuted,
                )
            }
            when {
                status.running -> Tag("运行中 :${status.boundPort}", Az.Green)
                status.pending -> Tag("启动中", Az.Amber)
                status.error != null -> Tag("失败", Az.Red)
                else -> Tag("未启动", Az.TextMuted)
            }
        }

        Spacer(Modifier.height(12.dp))

        Surface(
            color = Az.SurfaceHigh,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                "127.0.0.1:${rule.localPort}  →  ${rule.remoteHost}:${rule.remotePort}",
                style = MaterialTheme.typography.bodySmall,
                color = Az.Accent,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            )
        }

        if (status.error != null) {
            Spacer(Modifier.height(8.dp))
            Text(status.error!!, style = MaterialTheme.typography.labelSmall, color = Az.Red)
        }

        Spacer(Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (rule.autoStart) Tag("自动启动", Az.Amber)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Edit, "编辑", tint = Az.TextSecondary, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Delete, "删除", tint = Az.TextMuted, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(6.dp))
            Button(
                onClick = onToggle,
                enabled = host != null && !status.pending,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (status.running) Az.Red.copy(alpha = 0.14f) else Az.Green.copy(alpha = 0.14f),
                    contentColor = if (status.running) Az.Red else Az.Green,
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(34.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp),
            ) {
                Icon(
                    if (status.running) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                    null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(if (status.running) "停止" else "启动", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ForwardEditorDialog(
    initial: ForwardRule,
    config: ConfigState,
    onDismiss: () -> Unit,
    onSave: (ForwardRule) -> Unit,
) {
    var hostId by remember { mutableStateOf(initial.hostId) }
    var label by remember { mutableStateOf(initial.label) }
    var localPort by remember { mutableStateOf(initial.localPort.toString()) }
    var remoteHost by remember { mutableStateOf(initial.remoteHost) }
    var remotePort by remember { mutableStateOf(initial.remotePort.toString()) }
    var autoStart by remember { mutableStateOf(initial.autoStart) }
    var error by remember { mutableStateOf<String?>(null) }

    val hostOptions = config.hosts.map { DropdownOption(it.id, "${it.name.ifBlank { it.host }} · ${it.username}@${it.host}") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Az.Surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, Az.Border),
            modifier = Modifier.width(560.dp),
        ) {
            Column(
                Modifier
                    .padding(24.dp)
                    .heightIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("端口转发规则", style = MaterialTheme.typography.titleLarge, color = Az.TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text("将本机 127.0.0.1:本地端口 转发到远端可访问的地址", style = MaterialTheme.typography.bodySmall, color = Az.TextMuted)
                Spacer(Modifier.height(16.dp))

                DropdownField(
                    label = "通过主机",
                    selected = config.host(hostId)?.let { it.name.ifBlank { it.host } } ?: "请选择主机",
                    options = hostOptions,
                    onSelect = { hostId = it.id },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(12.dp))
                AzField(label, { label = it }, "规则名称", Modifier.fillMaxWidth(), placeholder = "例如：内网 MySQL")

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AzField(localPort, { localPort = it.filter { c -> c.isDigit() } }, "本地端口", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                    AzField(remoteHost, { remoteHost = it }, "目标地址", Modifier.weight(1.3f), placeholder = "127.0.0.1")
                    AzField(remotePort, { remotePort = it.filter { c -> c.isDigit() } }, "目标端口", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                }

                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = autoStart,
                        onClick = { autoStart = !autoStart },
                        label = { Text("打开该主机时自动启动", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Az.Accent.copy(alpha = 0.15f),
                            selectedLabelColor = Az.Accent,
                        ),
                    )
                }

                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = Az.Red)
                }

                Spacer(Modifier.height(22.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("取消", color = Az.TextSecondary) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val lp = localPort.toIntOrNull()
                            val rp = remotePort.toIntOrNull()
                            error = when {
                                hostId.isBlank() -> "请选择主机"
                                lp == null || lp !in 1..65535 -> "本地端口需为 1-65535"
                                remoteHost.isBlank() -> "请填写目标地址"
                                rp == null || rp !in 1..65535 -> "目标端口需为 1-65535"
                                else -> null
                            }
                            if (error == null) {
                                onSave(
                                    initial.copy(
                                        hostId = hostId,
                                        label = label.trim(),
                                        localPort = lp!!,
                                        remoteHost = remoteHost.trim(),
                                        remotePort = rp!!,
                                        autoStart = autoStart,
                                    )
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Az.Accent, contentColor = Color(0xFF04141A)),
                    ) { Text("保存") }
                }
            }
        }
    }
}
