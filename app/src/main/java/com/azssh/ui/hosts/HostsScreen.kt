package com.azssh.ui.hosts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.azssh.data.AppSettings
import com.azssh.data.AuthType
import com.azssh.data.ConfigState
import com.azssh.data.HostProfile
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

private val hostAccents = listOf(
    Az.Accent,
    Az.Green,
    Az.Amber,
    Color(0xFFA78BFA),
    Color(0xFFF472B6),
)

private fun accentOf(host: HostProfile): Color =
    hostAccents[(host.id.hashCode().let { if (it < 0) -it else it }) % hostAccents.size]

@Composable
fun HostsScreen(
    config: ConfigState,
    onConnect: (HostProfile) -> Unit,
    onSave: (HostProfile) -> Unit,
    onDelete: (String) -> Unit,
    onOpenFiles: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<HostProfile?>(null) }
    var deleting by remember { mutableStateOf<HostProfile?>(null) }

    val hosts = remember(config.hosts, query) {
        val q = query.trim().lowercase()
        config.hosts
            .filter {
                q.isEmpty() ||
                    it.name.lowercase().contains(q) ||
                    it.host.lowercase().contains(q) ||
                    it.username.lowercase().contains(q) ||
                    it.tag.lowercase().contains(q)
            }
            .sortedWith(compareByDescending<HostProfile> { it.lastConnectedAt }.thenBy { it.name.lowercase() })
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp, vertical = 22.dp)
    ) {
        PageHeader(
            title = "主机",
            subtitle = "${config.hosts.size} 台已保存 · 支持密码 / 密钥 / 多级跳板",
        ) {
            Button(
                onClick = {
                    editing = HostProfile(
                        id = "new-${System.nanoTime()}",
                        name = "",
                        host = "",
                        username = "",
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Az.Accent, contentColor = Color(0xFF04141A)),
                shape = RoundedCornerShape(10.dp),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.width(18.dp).height(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("新建主机")
            }
        }

        Spacer(Modifier.height(18.dp))

        AzField(
            value = query,
            onValueChange = { query = it },
            label = "搜索主机",
            placeholder = "名称 / 地址 / 用户名 / 标签",
            modifier = Modifier.fillMaxWidth(0.5f),
        )

        Spacer(Modifier.height(16.dp))

        if (hosts.isEmpty()) {
            EmptyState(
                title = if (config.hosts.isEmpty()) "还没有主机" else "没有匹配的主机",
                description = if (config.hosts.isEmpty()) "添加第一台服务器，开始移动运维" else "换个关键词试试",
                modifier = Modifier.weight(1f),
            ) {
                if (config.hosts.isEmpty()) {
                    Button(
                        onClick = {
                            editing = HostProfile(
                                id = "new-${System.nanoTime()}",
                                name = "",
                                host = "",
                                username = "",
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Az.Accent, contentColor = Color(0xFF04141A)),
                    ) { Text("新建主机") }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(320.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(hosts, key = { it.id }) { host ->
                    HostCard(
                        host = host,
                        config = config,
                        accent = accentOf(host),
                        onConnect = { onConnect(host) },
                        onEdit = { editing = host },
                        onDelete = { deleting = host },
                        onOpenFiles = { onOpenFiles(host.id) },
                    )
                }
            }
        }
    }

    editing?.let { draft ->
        val isNew = draft.id.startsWith("new-")
        HostEditorDialog(
            initial = draft,
            isNew = isNew,
            config = config,
            onDismiss = { editing = null },
            onSave = {
                val final = if (isNew) it.copy(id = java.util.UUID.randomUUID().toString()) else it
                onSave(final)
                editing = null
            },
        )
    }

    deleting?.let { host ->
        ConfirmDialog(
            title = "删除主机",
            message = "确定删除「${host.name.ifBlank { host.host }}」？相关的端口转发规则也会一并移除，已打开的会话将断开。",
            confirmText = "删除",
            danger = true,
            onDismiss = { deleting = null },
            onConfirm = {
                onDelete(host.id)
                deleting = null
            },
        )
    }
}

@Composable
private fun HostCard(
    host: HostProfile,
    config: ConfigState,
    accent: Color,
    onConnect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenFiles: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val jump = config.host(host.jumpHostId)
    val key = config.key(host.keyId)

    Panel(
        modifier = Modifier.fillMaxWidth().clickable { onConnect() },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(34.dp)
                    .height(34.dp)
                    .background(accent.copy(alpha = 0.12f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    host.name.take(1).ifBlank { "?" }.uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        host.name.ifBlank { host.host.ifBlank { "未命名主机" } },
                        style = MaterialTheme.typography.titleMedium,
                        color = Az.TextPrimary,
                        maxLines = 1,
                    )
                    if (host.tag.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Tag(host.tag, accent)
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    "${host.username}@${host.host}:${host.port}",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    color = Az.TextSecondary,
                    maxLines = 1,
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "更多", tint = Az.TextMuted)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("编辑") },
                        leadingIcon = { Icon(Icons.Outlined.Edit, null, tint = Az.TextSecondary) },
                        onClick = { menuOpen = false; onEdit() },
                    )
                    DropdownMenuItem(
                        text = { Text("文件管理") },
                        leadingIcon = { Icon(Icons.Outlined.FolderOpen, null, tint = Az.TextSecondary) },
                        onClick = { menuOpen = false; onOpenFiles() },
                    )
                    DropdownMenuItem(
                        text = { Text("删除", color = Az.Red) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = Az.Red) },
                        onClick = { menuOpen = false; onDelete() },
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Tag(if (host.authType == AuthType.KEY) "密钥" else "密码", if (host.authType == AuthType.KEY) Az.Amber else Az.Accent)
            if (key != null) {
                Spacer(Modifier.width(6.dp))
                Tag(key.name, Az.TextMuted)
            }
            if (jump != null) {
                Spacer(Modifier.width(6.dp))
                Tag("跳板 ${jump.name.ifBlank { jump.host }}", Color(0xFFA78BFA))
            }
            Spacer(Modifier.weight(1f))
            if (host.lastConnectedAt > 0) {
                StatusDot(Az.Green)
                Spacer(Modifier.width(6.dp))
                Text(
                    relativeTime(host.lastConnectedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = Az.TextMuted,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onConnect,
                colors = ButtonDefaults.buttonColors(containerColor = accent.copy(alpha = 0.16f), contentColor = accent),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(34.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp),
            ) {
                Text("连接", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onOpenFiles,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(34.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Az.TextSecondary),
            ) {
                Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.width(16.dp).height(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("SFTP", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private fun relativeTime(timestamp: Long): String {
    val diff = System.currentTimeMillis() - timestamp
    val minutes = diff / 60000
    return when {
        minutes < 1 -> "刚刚"
        minutes < 60 -> "${minutes} 分钟前"
        minutes < 60 * 24 -> "${minutes / 60} 小时前"
        else -> "${minutes / (60 * 24)} 天前"
    }
}

@Composable
private fun HostEditorDialog(
    initial: HostProfile,
    isNew: Boolean,
    config: ConfigState,
    onDismiss: () -> Unit,
    onSave: (HostProfile) -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var address by remember { mutableStateOf(initial.host) }
    var port by remember { mutableStateOf(initial.port.toString()) }
    var username by remember { mutableStateOf(initial.username) }
    var tag by remember { mutableStateOf(initial.tag) }
    var authType by remember { mutableStateOf(initial.authType) }
    var password by remember { mutableStateOf(initial.password) }
    var keyId by remember { mutableStateOf(initial.keyId) }
    var jumpHostId by remember { mutableStateOf(initial.jumpHostId) }
    var passwordVisible by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val keyOptions = listOf(DropdownOption("", "未选择密钥")) + config.keys.map { DropdownOption(it.id, "${it.name} (${it.type})") }
    val jumpOptions = listOf(DropdownOption("", "不使用跳板")) +
        config.hosts.filter { it.id != initial.id }.map { DropdownOption(it.id, "${it.name.ifBlank { it.host }} · ${it.username}@${it.host}") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Az.Surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, Az.Border),
            modifier = Modifier.width(600.dp),
        ) {
            Column(
                Modifier
                    .padding(24.dp)
                    .heightIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    if (isNew) "新建主机" else "编辑主机",
                    style = MaterialTheme.typography.titleLarge,
                    color = Az.TextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "凭据会使用设备 Keystore 加密后保存在本机",
                    style = MaterialTheme.typography.bodySmall,
                    color = Az.TextMuted,
                )
                Spacer(Modifier.height(18.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AzField(name, { name = it }, "名称", Modifier.weight(1f), placeholder = "例如：生产 Web")
                    AzField(address, { address = it }, "地址 / IP", Modifier.weight(1.3f), placeholder = "192.168.1.10")
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AzField(port, { port = it.filter { c -> c.isDigit() } }, "端口", Modifier.weight(0.6f), keyboardType = KeyboardType.Number)
                    AzField(username, { username = it }, "用户名", Modifier.weight(1f), placeholder = "root")
                    AzField(tag, { tag = it }, "标签", Modifier.weight(1f), placeholder = "可选")
                }

                Spacer(Modifier.height(18.dp))
                Text("认证方式", style = MaterialTheme.typography.labelMedium, color = Az.TextMuted)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = authType == AuthType.PASSWORD,
                        onClick = { authType = AuthType.PASSWORD },
                        label = { Text("密码认证") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Az.Accent.copy(alpha = 0.15f),
                            selectedLabelColor = Az.Accent,
                        ),
                    )
                    FilterChip(
                        selected = authType == AuthType.KEY,
                        onClick = { authType = AuthType.KEY },
                        label = { Text("公钥认证") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Az.Accent.copy(alpha = 0.15f),
                            selectedLabelColor = Az.Accent,
                        ),
                    )
                }

                Spacer(Modifier.height(12.dp))
                if (authType == AuthType.PASSWORD) {
                    AzField(
                        value = password,
                        onValueChange = { password = it },
                        label = "密码",
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailing = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "显示密码",
                                    tint = Az.TextMuted,
                                )
                            }
                        },
                    )
                } else {
                    DropdownField(
                        label = "选择密钥",
                        selected = config.key(keyId)?.let { "${it.name} (${it.type})" } ?: "未选择密钥",
                        options = keyOptions,
                        onSelect = { keyId = it.id.ifEmpty { null } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (config.keys.isEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("还没有密钥，请先在「密钥」页生成或导入", style = MaterialTheme.typography.bodySmall, color = Az.Amber)
                    }
                }

                Spacer(Modifier.height(12.dp))
                DropdownField(
                    label = "跳板机",
                    selected = config.host(jumpHostId)?.let { it.name.ifBlank { it.host } } ?: "不使用跳板",
                    options = jumpOptions,
                    onSelect = { jumpHostId = it.id.ifEmpty { null } },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = Az.Red)
                }

                Spacer(Modifier.height(22.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("取消", color = Az.TextSecondary) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val portValue = port.toIntOrNull()
                            error = when {
                                address.isBlank() -> "请填写服务器地址"
                                username.isBlank() -> "请填写用户名"
                                portValue == null || portValue !in 1..65535 -> "端口需为 1-65535"
                                authType == AuthType.PASSWORD && password.isEmpty() -> "请填写密码"
                                authType == AuthType.KEY && keyId == null -> "请选择密钥"
                                else -> null
                            }
                            if (error == null) {
                                onSave(
                                    initial.copy(
                                        name = name.ifBlank { address },
                                        host = address.trim(),
                                        port = portValue!!,
                                        username = username.trim(),
                                        authType = authType,
                                        password = if (authType == AuthType.PASSWORD) password else "",
                                        keyId = if (authType == AuthType.KEY) keyId else null,
                                        jumpHostId = jumpHostId,
                                        tag = tag.trim(),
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
