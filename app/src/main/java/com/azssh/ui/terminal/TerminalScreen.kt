package com.azssh.ui.terminal

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.azssh.data.ConfigState
import com.azssh.ssh.TerminalSession
import com.azssh.ui.AppScreen
import com.azssh.ui.MainViewModel
import com.azssh.ui.components.EmptyState
import com.azssh.ui.components.StatusDot
import com.azssh.ui.theme.Az

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TerminalScreen(
    vm: MainViewModel,
    config: ConfigState,
    sessions: List<TerminalSession>,
    activeId: String?,
) {
    val active = sessions.firstOrNull { it.id == activeId } ?: sessions.firstOrNull()

    if (active == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                title = "没有打开的会话",
                description = "从主机列表选择一台服务器，或新建连接后直接开始",
            ) {
                Button(
                    onClick = { vm.screen = AppScreen.HOSTS },
                    colors = ButtonDefaults.buttonColors(containerColor = Az.Accent, contentColor = Color(0xFF04141A)),
                ) { Text("选择主机") }
            }
        }
        return
    }

    val context = LocalContext.current
    val state by active.state.collectAsStateWithLifecycle()
    var controller by remember(active.id) { mutableStateOf<TerminalController?>(null) }
    val inputFocus = remember(active.id) { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var inputValue by remember(active.id) { mutableStateOf("") }
    var showSnippets by remember(active.id) { mutableStateOf(false) }
    val imeVisible = WindowInsets.isImeVisible

    LaunchedEffect(active.id, state.phase) {
        if (state.phase == TerminalSession.Phase.CONNECTED) {
            inputFocus.requestFocus()
            keyboardController?.show()
        }
    }

    Column(Modifier.fillMaxSize()) {
        SessionTabs(
            sessions = sessions,
            activeId = active.id,
            onSelect = { vm.activateSession(it) },
            onClose = { vm.closeSession(it) },
            onAdd = { vm.screen = AppScreen.HOSTS },
        )

        // 工具栏
        Row(
            Modifier
                .fillMaxWidth()
                .background(Az.Surface)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusDot(
                when (state.phase) {
                    TerminalSession.Phase.CONNECTED -> Az.Green
                    TerminalSession.Phase.CONNECTING -> Az.Amber
                    TerminalSession.Phase.RECONNECTING -> Az.Amber
                    TerminalSession.Phase.ERROR -> Az.Red
                    TerminalSession.Phase.CLOSED -> Az.TextMuted
                }
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    active.host.name.ifBlank { active.host.host },
                    style = MaterialTheme.typography.titleMedium,
                    color = Az.TextPrimary,
                    maxLines = 1,
                )
                Text(
                    "${active.host.username}@${active.host.host}:${active.host.port}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Az.TextMuted,
                    maxLines = 1,
                )
            }

            Text(
                when (state.phase) {
                    TerminalSession.Phase.CONNECTED -> "已连接"
                    TerminalSession.Phase.CONNECTING -> "连接中…"
                    TerminalSession.Phase.RECONNECTING -> "重连中…"
                    TerminalSession.Phase.ERROR -> "连接失败"
                    TerminalSession.Phase.CLOSED -> "已断开"
                },
                style = MaterialTheme.typography.labelMedium,
                color = when (state.phase) {
                    TerminalSession.Phase.CONNECTED -> Az.Green
                    TerminalSession.Phase.CONNECTING -> Az.Amber
                    TerminalSession.Phase.RECONNECTING -> Az.Amber
                    TerminalSession.Phase.ERROR -> Az.Red
                    TerminalSession.Phase.CLOSED -> Az.TextMuted
                },
            )
            Spacer(Modifier.width(12.dp))

            ToolbarIcon(Icons.Outlined.Bolt, "快捷命令") { showSnippets = true }
            ToolbarIcon(Icons.Outlined.ContentCopy, "复制选中") {
                if (controller?.copySelection(context) == true) {
                    Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "请先长按选择终端文本", Toast.LENGTH_SHORT).show()
                }
            }
            ToolbarIcon(Icons.Outlined.ContentPaste, "粘贴") {
                if (controller?.pasteFromClipboard(context) != true) {
                    Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                }
                controller?.focus()
            }
            ToolbarIcon(Icons.Outlined.SelectAll, "全选") { controller?.selectAll() }
            ToolbarIcon(Icons.Outlined.DeleteSweep, "清屏") {
                active.clearHistory()
                controller?.clear()
            }
            ToolbarIcon(Icons.Outlined.Keyboard, "键盘") {
                if (imeVisible) {
                    keyboardController?.hide()
                    controller?.hideKeyboard(context)
                } else {
                    inputFocus.requestFocus()
                    keyboardController?.show()
                }
            }
            ToolbarIcon(Icons.Outlined.Refresh, "重新连接") { vm.reconnect(active) }
            ToolbarIcon(Icons.Outlined.PowerSettingsNew, "断开连接") { vm.closeSession(active.id) }
        }

        if (state.phase == TerminalSession.Phase.ERROR && !state.message.isNullOrBlank()) {
            Surface(color = Az.Red.copy(alpha = 0.10f), modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        state.message ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = Az.Red,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { vm.reconnect(active) },
                        colors = ButtonDefaults.buttonColors(containerColor = Az.Red.copy(alpha = 0.18f), contentColor = Az.Red),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(30.dp),
                    ) { Text("重试", style = MaterialTheme.typography.labelSmall) }
                }
            }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Az.TerminalBg)
        ) {
            key(active.id) {
                TerminalPane(
                    session = active,
                    fontSize = config.settings.fontSize,
                    theme = config.settings.terminalTheme,
                    onController = { controller = it },
                    onOpenLink = { uri ->
                        if (uri.startsWith("http://") || uri.startsWith("https://")) {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // 原生输入框：接管软/硬键盘输入，避免 WebView 内隐藏 textarea 失焦问题
            BasicTextField(
                value = inputValue,
                onValueChange = { text ->
                    if (text.isNotEmpty()) {
                        active.write(text.toByteArray())
                        inputValue = ""
                    }
                },
                modifier = Modifier
                    .size(1.dp)
                    .alpha(0.01f)
                    .onPreviewKeyEvent { event ->
                        val bytes = encodeTerminalKey(event)
                        if (bytes != null) {
                            active.write(bytes)
                            true
                        } else {
                            false
                        }
                    }
                    .focusRequester(inputFocus),
                textStyle = TextStyle(fontSize = 1.sp, color = Color.Transparent),
                cursorBrush = SolidColor(Color.Transparent),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.None,
                    autoCorrect = false,
                    capitalization = KeyboardCapitalization.None,
                ),
                keyboardActions = KeyboardActions(),
            )
        }

        ExtraKeysBar(
            onSend = { active.write(it) },
            onFocusKeyboard = {
                inputFocus.requestFocus()
                keyboardController?.show()
            },
        )

        Row(
            Modifier
                .fillMaxWidth()
                .background(Az.Surface)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "xterm-256color",
                style = MaterialTheme.typography.labelSmall,
                color = Az.TextMuted,
            )
            Text(" · ", style = MaterialTheme.typography.labelSmall, color = Az.Border)
            Text(
                "${state.cols}×${state.rows}",
                style = MaterialTheme.typography.labelSmall,
                color = Az.TextMuted,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "SSH 加密通道",
                style = MaterialTheme.typography.labelSmall,
                color = Az.Green.copy(alpha = 0.8f),
            )
        }

        if (showSnippets) {
            SnippetPanel(
                snippets = config.snippets,
                onSend = { snippet ->
                    val payload = snippet.command + if (snippet.appendEnter) "\r" else ""
                    active.write(payload.toByteArray())
                    Toast.makeText(context, "已发送「${snippet.name}」", Toast.LENGTH_SHORT).show()
                    inputFocus.requestFocus()
                },
                onSave = { snippet ->
                    vm.saveSnippet(if (snippet.id.isBlank()) snippet.copy(id = vm.newSnippetId()) else snippet)
                },
                onDelete = { vm.deleteSnippet(it.id) },
                onDismiss = { showSnippets = false },
            )
        }
    }
}

@Composable
private fun ToolbarIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.width(36.dp).height(36.dp)) {
        Icon(icon, contentDescription = description, tint = Az.TextSecondary, modifier = Modifier.width(19.dp).height(19.dp))
    }
}

@Composable
private fun SessionTabs(
    sessions: List<TerminalSession>,
    activeId: String,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    onAdd: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Az.Bg)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(sessions, key = { it.id }) { session ->
                val state by session.state.collectAsStateWithLifecycle()
                val selected = session.id == activeId
                Row(
                    Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Az.SurfaceHigh else Az.Surface)
                        .clickable { onSelect(session.id) }
                        .padding(start = 10.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusDot(
                        when (state.phase) {
                            TerminalSession.Phase.CONNECTED -> Az.Green
                            TerminalSession.Phase.CONNECTING -> Az.Amber
                            TerminalSession.Phase.RECONNECTING -> Az.Amber
                            TerminalSession.Phase.ERROR -> Az.Red
                            TerminalSession.Phase.CLOSED -> Az.TextMuted
                        },
                        size = 7,
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        session.host.name.ifBlank { session.host.host },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) Az.TextPrimary else Az.TextSecondary,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = { onClose(session.id) }, modifier = Modifier.width(24.dp).height(24.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = Az.TextMuted, modifier = Modifier.width(14.dp).height(14.dp))
                    }
                }
            }
        }
        IconButton(onClick = onAdd, modifier = Modifier.width(34.dp).height(34.dp)) {
            Icon(Icons.Outlined.Add, contentDescription = "新建会话", tint = Az.Accent, modifier = Modifier.width(18.dp).height(18.dp))
        }
    }
}

@Composable
private fun ExtraKeysBar(
    onSend: (ByteArray) -> Unit,
    onFocusKeyboard: () -> Unit,
) {
    val special = listOf(
        "ESC" to "\u001b",
        "TAB" to "\t",
        "HOME" to "\u001b[H",
        "END" to "\u001b[F",
        "PGUP" to "\u001b[5~",
        "PGDN" to "\u001b[6~",
        "↑" to "\u001b[A",
        "↓" to "\u001b[B",
        "←" to "\u001b[D",
        "→" to "\u001b[C",
        "|" to "|",
        "~" to "~",
        "-" to "-",
        "/" to "/",
    )
    var ctrlMenu by remember { mutableStateOf(false) }

    Surface(color = Az.Surface, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                KeyChip("CTRL", accent = true) { ctrlMenu = true }
                DropdownMenu(expanded = ctrlMenu, onDismissRequest = { ctrlMenu = false }) {
                    listOf(
                        "C" to "\u0003", "D" to "\u0004", "Z" to "\u001a", "L" to "\u000c",
                        "A" to "\u0001", "E" to "\u0005", "U" to "\u0015", "K" to "\u000b",
                        "W" to "\u0017", "R" to "\u0012",
                    ).forEach { (label, seq) ->
                        DropdownMenuItem(
                            text = { Text("Ctrl + $label", fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
                            onClick = {
                                onSend(seq.toByteArray())
                                ctrlMenu = false
                            },
                        )
                    }
                }
            }
            special.forEach { (label, seq) ->
                KeyChip(label) { onSend(seq.toByteArray()) }
            }
            KeyChip("⌨") { onFocusKeyboard() }
        }
    }
}

@Composable
private fun KeyChip(
    label: String,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (accent) Az.Accent.copy(alpha = 0.12f) else Az.SurfaceHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = if (accent) Az.Accent else Az.TextSecondary,
            fontFamily = FontFamily.Monospace,
        )
    }
}

/** 把硬件键盘事件编码成终端转义序列 */
private fun encodeTerminalKey(event: KeyEvent): ByteArray? {
    if (event.type != KeyEventType.KeyDown) return null
    val code = event.utf16CodePoint
    if (event.isCtrlPressed && !event.isAltPressed) {
        if (code in 1..26) return byteArrayOf(code.toByte())
        val ch = code.toChar().lowercaseChar()
        if (ch in 'a'..'z') return byteArrayOf((ch - 'a' + 1).toByte())
    }
    if (event.isShiftPressed && event.key == Key.Tab) return "\u001b[Z".toByteArray()

    return when (event.key) {
        Key.Enter -> "\r".toByteArray()
        Key.Backspace -> byteArrayOf(127)
        Key.Escape -> byteArrayOf(27)
        Key.Tab -> "\t".toByteArray()
        Key.DirectionUp -> "\u001b[A".toByteArray()
        Key.DirectionDown -> "\u001b[B".toByteArray()
        Key.DirectionRight -> "\u001b[C".toByteArray()
        Key.DirectionLeft -> "\u001b[D".toByteArray()
        Key.MoveHome -> "\u001b[H".toByteArray()
        Key.MoveEnd -> "\u001b[F".toByteArray()
        Key.PageUp -> "\u001b[5~".toByteArray()
        Key.PageDown -> "\u001b[6~".toByteArray()
        Key.Delete -> "\u001b[3~".toByteArray()
        else -> null
    }
}
