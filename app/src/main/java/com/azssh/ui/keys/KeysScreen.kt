package com.azssh.ui.keys

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.azssh.data.ConfigState
import com.azssh.data.SshKeyMeta
import com.azssh.ui.MainViewModel
import com.azssh.ui.components.AzField
import com.azssh.ui.components.ConfirmDialog
import com.azssh.ui.components.EmptyState
import com.azssh.ui.components.PageHeader
import com.azssh.ui.components.Panel
import com.azssh.ui.components.Tag
import com.azssh.ui.theme.Az
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun KeysScreen(vm: MainViewModel, config: ConfigState) {
    val context = LocalContext.current
    var generating by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<SshKeyMeta?>(null) }

    val sortedKeys = remember(config.keys) { config.keys.sortedByDescending { it.createdAt } }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp, vertical = 22.dp)
    ) {
        PageHeader(
            title = "密钥",
            subtitle = "ED25519 / RSA / ECDSA · 私钥仅保存在本机",
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { importing = true },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Az.TextPrimary),
                ) {
                    Icon(Icons.Outlined.FileOpen, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("导入私钥")
                }
                Button(
                    onClick = { generating = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Az.Accent, contentColor = Color(0xFF04141A)),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Outlined.Key, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("生成密钥")
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        if (sortedKeys.isEmpty()) {
            EmptyState(
                title = "还没有密钥",
                description = "生成一对新密钥，或将 ~/.ssh 中已有的私钥导入进来",
                modifier = Modifier.weight(1f),
            ) {
                Button(
                    onClick = { generating = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Az.Accent, contentColor = Color(0xFF04141A)),
                ) { Text("生成 ED25519 密钥") }
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(sortedKeys, key = { it.id }) { key ->
                    KeyCard(
                        key = key,
                        onCopy = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("公钥", key.publicKey))
                            Toast.makeText(context, "公钥已复制，可粘贴到 authorized_keys", Toast.LENGTH_SHORT).show()
                        },
                        onDelete = { deleting = key },
                    )
                }
            }
        }
    }

    if (generating) {
        GenerateKeyDialog(
            onDismiss = { generating = false },
            onGenerate = { name, type, bits, onResult ->
                vm.generateKey(name, type, bits) { result ->
                    result.fold(
                        onSuccess = {
                            generating = false
                            Toast.makeText(context, "已生成 ${it.type} 密钥", Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { onResult(it.message ?: "生成失败（${it.javaClass.simpleName}）") },
                    )
                }
            },
        )
    }

    if (importing) {
        ImportKeyDialog(
            onDismiss = { importing = false },
            onImport = { name, text, passphrase, onResult ->
                vm.importKey(name, text, passphrase) { result ->
                    result.fold(
                        onSuccess = {
                            importing = false
                            Toast.makeText(context, "已导入密钥", Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { onResult(it.message ?: "导入失败（${it.javaClass.simpleName}）") },
                    )
                }
            },
        )
    }

    deleting?.let { key ->
        ConfirmDialog(
            title = "删除密钥",
            message = "确定删除「${key.name}」？使用该密钥的主机会自动切回密码认证。",
            confirmText = "删除",
            danger = true,
            onDismiss = { deleting = null },
            onConfirm = {
                vm.deleteKey(key.id)
                deleting = null
            },
        )
    }
}

@Composable
private fun KeyCard(
    key: SshKeyMeta,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val date = remember(key.createdAt) { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(key.createdAt)) }

    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(34.dp)
                    .background(Az.Amber.copy(alpha = 0.12f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Key, null, tint = Az.Amber, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(key.name, style = MaterialTheme.typography.titleMedium, color = Az.TextPrimary)
                Spacer(Modifier.height(3.dp))
                Text(date, style = MaterialTheme.typography.labelSmall, color = Az.TextMuted)
            }
            Tag(key.type, Az.Amber)
            if (key.passphrase.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                Tag("带口令", Az.TextMuted)
            }
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = onCopy, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.ContentCopy, "复制公钥", tint = Az.TextSecondary, modifier = Modifier.size(17.dp))
            }
            IconButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    if (expanded) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    "查看公钥",
                    tint = Az.TextSecondary,
                    modifier = Modifier.size(17.dp),
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Delete, "删除", tint = Az.TextMuted, modifier = Modifier.size(17.dp))
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            key.publicKey,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 16.sp),
            color = Az.TextSecondary,
            fontFamily = FontFamily.Monospace,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
        )
    }
}

@Composable
private fun GenerateKeyDialog(
    onDismiss: () -> Unit,
    onGenerate: (String, String, Int, (String?) -> Unit) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("ed25519") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val bits = when (type) {
        "rsa" -> 3072
        "ecdsa" -> 521
        else -> 0
    }

    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Az.Surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, Az.Border),
            modifier = Modifier.width(520.dp),
        ) {
            Column(Modifier.padding(24.dp)) {
                Text("生成密钥", style = MaterialTheme.typography.titleLarge, color = Az.TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text("私钥保存在应用私有目录，公钥可复制到服务器的 authorized_keys", style = MaterialTheme.typography.bodySmall, color = Az.TextMuted)
                Spacer(Modifier.height(18.dp))

                AzField(name, { name = it }, "名称", Modifier.fillMaxWidth(), placeholder = "例如：工作机")

                Spacer(Modifier.height(14.dp))
                Text("算法", style = MaterialTheme.typography.labelMedium, color = Az.TextMuted)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ed25519" to "ED25519（推荐）", "rsa" to "RSA 3072", "ecdsa" to "ECDSA P-521").forEach { (id, label) ->
                        FilterChip(
                            selected = type == id,
                            onClick = { type = id },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Az.Accent.copy(alpha = 0.15f),
                                selectedLabelColor = Az.Accent,
                            ),
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))
                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = Az.Red)
                    Spacer(Modifier.height(10.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, enabled = !busy) { Text("取消", color = Az.TextSecondary) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            busy = true
                            error = null
                            onGenerate(name, type, bits) { message ->
                                busy = false
                                error = message
                            }
                        },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = Az.Accent, contentColor = Color(0xFF04141A)),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = Color(0xFF04141A))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (busy) "生成中…" else "生成")
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportKeyDialog(
    onDismiss: () -> Unit,
    onImport: (String, String, String, (String?) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
            }.onSuccess { content ->
                if (content != null) {
                    text = content
                    if (name.isBlank()) name = uri.lastPathSegment?.substringAfterLast('/') ?: "导入密钥"
                }
            }.onFailure {
                Toast.makeText(context, "读取文件失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Az.Surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, Az.Border),
            modifier = Modifier.width(620.dp),
        ) {
            Column(
                Modifier
                    .padding(24.dp)
                    .heightIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("导入私钥", style = MaterialTheme.typography.titleLarge, color = Az.TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text("支持 OpenSSH / PEM 格式私钥（RSA、ED25519、ECDSA）", style = MaterialTheme.typography.bodySmall, color = Az.TextMuted)
                Spacer(Modifier.height(16.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AzField(name, { name = it }, "名称", Modifier.weight(1f), placeholder = "可选")
                    OutlinedButton(
                        onClick = { picker.launch(arrayOf("*/*")) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Az.TextPrimary),
                    ) {
                        Icon(Icons.Outlined.FileOpen, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("选择文件")
                    }
                }

                Spacer(Modifier.height(12.dp))
                AzField(
                    value = text,
                    onValueChange = { text = it },
                    label = "私钥内容",
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = false,
                    minLines = 7,
                    placeholder = "-----BEGIN OPENSSH PRIVATE KEY-----",
                )

                Spacer(Modifier.height(12.dp))
                AzField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = "私钥口令（如无则留空）",
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                    trailing = {
                        IconButton(onClick = { showPassphrase = !showPassphrase }) {
                            Icon(
                                if (showPassphrase) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "显示口令",
                                tint = Az.TextMuted,
                            )
                        }
                    },
                )

                if (error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = Az.Red)
                }

                Spacer(Modifier.height(22.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, enabled = !busy) { Text("取消", color = Az.TextSecondary) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (text.isBlank()) {
                                Toast.makeText(context, "请粘贴或选择私钥文件", Toast.LENGTH_SHORT).show()
                            } else {
                                busy = true
                                error = null
                                onImport(name, text, passphrase) { message ->
                                    busy = false
                                    error = message
                                }
                            }
                        },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = Az.Accent, contentColor = Color(0xFF04141A)),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = Color(0xFF04141A))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (busy) "校验中…" else "导入")
                    }
                }
            }
        }
    }
}
