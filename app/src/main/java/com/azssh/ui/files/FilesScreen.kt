package com.azssh.ui.files

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.azssh.AzApp
import com.azssh.data.ConfigState
import com.azssh.data.HostProfile
import com.azssh.ssh.RemoteEntry
import com.azssh.ssh.SftpClient
import com.azssh.ssh.friendlyError
import com.azssh.ui.MainViewModel
import com.azssh.ui.components.AzField
import com.azssh.ui.components.ConfirmDialog
import com.azssh.ui.components.EmptyState
import com.azssh.ui.components.PageHeader
import com.azssh.ui.components.Tag
import com.azssh.ui.theme.Az
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FilesScreen(vm: MainViewModel, config: ConfigState) {
    val context = LocalContext.current
    val app = AzApp.from(context)

    var hostId by remember {
        mutableStateOf(vm.selectedFileHostId ?: config.hosts.firstOrNull()?.id)
    }
    val host = config.host(hostId)

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp, vertical = 22.dp)
    ) {
        PageHeader(
            title = "文件",
            subtitle = if (host != null) "SFTP · ${host.username}@${host.host}" else "通过 SFTP 浏览远程文件",
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HostSelector(
                    config = config,
                    selected = host,
                    onSelect = {
                        hostId = it
                        vm.selectedFileHostId = it
                    },
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        if (host == null) {
            EmptyState(
                title = "没有可连接的主机",
                description = "先添加一台服务器，再来浏览它的文件",
                modifier = Modifier.weight(1f),
            ) {
                Button(
                    onClick = { vm.screen = com.azssh.ui.AppScreen.HOSTS },
                    colors = ButtonDefaults.buttonColors(containerColor = Az.Accent, contentColor = Color(0xFF04141A)),
                ) { Text("去添加主机") }
            }
        } else {
            FileBrowser(
                host = host,
                onClient = { app.sftp.connect(host) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun HostSelector(
    config: ConfigState,
    selected: HostProfile?,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            color = Az.SurfaceHigh,
            shape = RoundedCornerShape(10.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Az.Border),
            modifier = Modifier.clickable { expanded = true },
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Folder, null, tint = Az.Accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    selected?.let { it.name.ifBlank { it.host } } ?: "选择主机",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Az.TextPrimary,
                )
                Spacer(Modifier.width(10.dp))
                Text("▾", color = Az.TextMuted)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            config.hosts.forEach { host ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(host.name.ifBlank { host.host }, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${host.username}@${host.host}:${host.port}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Az.TextMuted,
                            )
                        }
                    },
                    onClick = {
                        onSelect(host.id)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun FileBrowser(
    host: HostProfile,
    onClient: suspend () -> SftpClient,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var path by remember(host.id) { mutableStateOf("") }
    var entries by remember(host.id) { mutableStateOf<List<RemoteEntry>>(emptyList()) }
    var loading by remember(host.id) { mutableStateOf(true) }
    var error by remember(host.id) { mutableStateOf<String?>(null) }
    var transfer by remember { mutableStateOf<String?>(null) }
    var transferProgress by remember { mutableStateOf<Float?>(null) }

    var mkdirOpen by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<RemoteEntry?>(null) }
    var deleting by remember { mutableStateOf<RemoteEntry?>(null) }
    var pendingDownload by remember { mutableStateOf<RemoteEntry?>(null) }

    fun load(target: String) {
        scope.launch {
            loading = true
            error = null
            try {
                val client = onClient()
                val list = client.list(target)
                entries = list
                path = target
            } catch (e: Throwable) {
                error = friendlyError(e)
            } finally {
                loading = false
            }
        }
    }

    fun openHome() {
        scope.launch {
            loading = true
            error = null
            try {
                val client = onClient()
                val home = client.homePath.ifEmpty { "/" }
                var target = home
                entries = try {
                    client.list(home)
                } catch (e: Throwable) {
                    if (home != "/") {
                        target = "/"
                        client.list("/")
                    } else {
                        throw e
                    }
                }
                path = target
            } catch (e: Throwable) {
                error = friendlyError(e)
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(host.id) {
        openHome()
    }

    fun refresh() {
        if (path.isNotEmpty()) load(path)
    }

    fun displayName(uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) return cursor.getString(0)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "upload.bin"
    }

    fun sizeOf(uri: Uri): Long {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) return cursor.getLong(0)
            }
        }
        return 0L
    }

    val uploadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            transfer = "准备上传 ${uris.size} 个文件…"
            transferProgress = 0f
            try {
                val client = onClient()
                uris.forEachIndexed { index, uri ->
                    val name = displayName(uri)
                    val total = sizeOf(uri)
                    transfer = "上传中 ($index/${uris.size}) $name"
                    val input = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri) }
                        ?: throw IllegalStateException("无法读取 $name")
                    input.use {
                        client.upload(it, SftpClient.joinPath(path, name)) { transferred ->
                            transferProgress = if (total > 0) transferred.toFloat() / total else null
                        }
                    }
                }
                transfer = "上传完成"
                load(path)
            } catch (e: Throwable) {
                error = friendlyError(e)
            } finally {
                transferProgress = null
                transfer = null
            }
        }
    }

    val downloadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val entry = pendingDownload
        pendingDownload = null
        if (uri == null || entry == null) return@rememberLauncherForActivityResult
        scope.launch {
            transfer = "下载中 ${entry.name}"
            transferProgress = 0f
            try {
                val client = onClient()
                val output = withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri) }
                    ?: throw IllegalStateException("无法写入本地文件")
                output.use {
                    client.download(entry.path, it) { transferred ->
                        transferProgress = if (entry.size > 0) transferred.toFloat() / entry.size else null
                    }
                }
                transfer = "已保存 ${entry.name}"
            } catch (e: Throwable) {
                error = friendlyError(e)
            } finally {
                transferProgress = null
                transfer = null
            }
        }
    }

    Column(modifier.fillMaxSize()) {
        Surface(
            color = Az.Surface,
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Az.Border),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { load(SftpClient.parentOf(path)) },
                        enabled = path.isNotEmpty() && path != "/",
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(Icons.Outlined.ArrowUpward, "上级目录", tint = if (path != "/") Az.TextSecondary else Az.TextMuted, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Row(
                        Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Crumb("root", onClick = { load("/") })
                        if (path.isNotEmpty() && path != "/") {
                            var cumulative = ""
                            path.trim('/').split('/').filter { it.isNotEmpty() }.forEach { segment ->
                                cumulative += "/$segment"
                                val target = cumulative
                                Text("/", color = Az.TextMuted, style = MaterialTheme.typography.labelMedium)
                                Crumb(segment, onClick = { load(target) })
                            }
                        }
                    }
                    IconButton(onClick = { refresh() }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Outlined.Refresh, "刷新", tint = Az.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                    ActionButton(Icons.Outlined.Upload, "上传") { uploadLauncher.launch(arrayOf("*/*")) }
                    ActionButton(Icons.Outlined.CreateNewFolder, "新建目录") { mkdirOpen = true }
                }

                if (transfer != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(transfer!!, style = MaterialTheme.typography.labelSmall, color = Az.Accent)
                    Spacer(Modifier.height(4.dp))
                    val progress = transferProgress
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = Az.Accent,
                            trackColor = Az.SurfaceHigh,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = Az.Accent,
                            trackColor = Az.SurfaceHigh,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        when {
            loading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Az.Accent, strokeWidth = 2.dp)
            }

            error != null -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = Az.Red)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { openHome() },
                        colors = ButtonDefaults.buttonColors(containerColor = Az.Accent.copy(alpha = 0.15f), contentColor = Az.Accent),
                    ) { Text("重试") }
                }
            }

            entries.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text("目录为空", style = MaterialTheme.typography.bodySmall, color = Az.TextMuted)
            }

            else -> LazyColumn(Modifier.weight(1f)) {
                items(entries, key = { it.path }) { entry ->
                    FileRow(
                        entry = entry,
                        onClick = {
                            if (entry.isDir) load(entry.path)
                        },
                        onDownload = {
                            pendingDownload = entry
                            downloadLauncher.launch(entry.name)
                        },
                        onRename = { renaming = entry },
                        onDelete = { deleting = entry },
                    )
                }
            }
        }
    }

    if (mkdirOpen) {
        NameInputDialog(
            title = "新建文件夹",
            label = "文件夹名称",
            initial = "",
            onDismiss = { mkdirOpen = false },
            onConfirm = { name ->
                mkdirOpen = false
                scope.launch {
                    try {
                        onClient().mkdir(SftpClient.joinPath(path, name))
                        load(path)
                    } catch (e: Throwable) {
                        error = friendlyError(e)
                    }
                }
            },
        )
    }

    renaming?.let { entry ->
        NameInputDialog(
            title = "重命名",
            label = "新名称",
            initial = entry.name,
            onDismiss = { renaming = null },
            onConfirm = { name ->
                renaming = null
                scope.launch {
                    try {
                        onClient().rename(entry.path, SftpClient.joinPath(SftpClient.parentOf(entry.path), name))
                        load(path)
                    } catch (e: Throwable) {
                        error = friendlyError(e)
                    }
                }
            },
        )
    }

    deleting?.let { entry ->
        ConfirmDialog(
            title = "删除",
            message = "确定删除「${entry.name}」${if (entry.isDir) "及其全部内容" else ""}？该操作不可撤销。",
            confirmText = "删除",
            danger = true,
            onDismiss = { deleting = null },
            onConfirm = {
                deleting = null
                scope.launch {
                    try {
                        onClient().delete(entry.path, entry.isDir)
                        load(path)
                    } catch (e: Throwable) {
                        error = friendlyError(e)
                    }
                }
            },
        )
    }
}

@Composable
private fun Crumb(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
        color = Az.TextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 3.dp),
    )
}

@Composable
private fun ActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .padding(start = 8.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(Az.SurfaceHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = label, tint = Az.Accent, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Az.TextPrimary)
    }
}

private val dateFormat = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())

@Composable
private fun FileRow(
    entry: RemoteEntry,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (entry.isDir) Icons.Outlined.Folder else Icons.Outlined.InsertDriveFile,
            contentDescription = null,
            tint = if (entry.isDir) Az.Accent else Az.TextSecondary,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.name,
                style = MaterialTheme.typography.bodyMedium,
                color = Az.TextPrimary,
                maxLines = 1,
                fontWeight = if (entry.isDir) FontWeight.Medium else FontWeight.Normal,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (entry.isDir) "目录" else humanSize(entry.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = Az.TextMuted,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    dateFormat.format(Date(entry.modifiedAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = Az.TextMuted,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    entry.permissions,
                    style = MaterialTheme.typography.labelSmall,
                    color = Az.TextMuted,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
        if (!entry.isDir) {
            IconButton(onClick = onDownload, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.Download, "下载", tint = Az.TextSecondary, modifier = Modifier.size(17.dp))
            }
        }
        IconButton(onClick = onRename, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Outlined.Edit, "重命名", tint = Az.TextSecondary, modifier = Modifier.size(16.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Outlined.Delete, "删除", tint = Az.TextMuted, modifier = Modifier.size(16.dp))
        }
    }
}

private fun humanSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024)
    else -> String.format(Locale.US, "%.2f GB", bytes / 1024.0 / 1024 / 1024)
}

@Composable
private fun NameInputDialog(
    title: String,
    label: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Az.Surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, Az.Border),
            modifier = Modifier.width(420.dp),
        ) {
            Column(Modifier.padding(22.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Az.TextPrimary)
                Spacer(Modifier.height(14.dp))
                AzField(value, { value = it }, label, Modifier.fillMaxWidth())
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    androidx.compose.material3.TextButton(onClick = onDismiss) { Text("取消", color = Az.TextSecondary) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { if (value.isNotBlank()) onConfirm(value.trim()) },
                        colors = ButtonDefaults.buttonColors(containerColor = Az.Accent, contentColor = Color(0xFF04141A)),
                    ) { Text("确定") }
                }
            }
        }
    }
}
