package com.azssh.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azssh.data.AppSettings
import com.azssh.ui.components.PageHeader
import com.azssh.ui.components.Panel
import com.azssh.ui.components.Tag
import com.azssh.ui.theme.Az

private data class ThemeOption(val id: String, val label: String, val swatch: Color)

@Composable
fun SettingsScreen(
    settings: AppSettings,
    hasSessions: Boolean,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onCloseAllSessions: () -> Unit,
) {
    val context = LocalContext.current
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.2.0"
    }
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp, vertical = 22.dp)
    ) {
        PageHeader(title = "设置", subtitle = "终端体验与本地安全")

        Spacer(Modifier.height(18.dp))

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Panel(Modifier.fillMaxWidth()) {
                SectionTitle("终端")
                Spacer(Modifier.height(14.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("字号", style = MaterialTheme.typography.bodyMedium, color = Az.TextPrimary, modifier = Modifier.width(96.dp))
                    Slider(
                        value = settings.fontSize.toFloat(),
                        onValueChange = { value -> onUpdate { it.copy(fontSize = value.toInt()) } },
                        valueRange = 10f..22f,
                        steps = 11,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Az.Accent,
                            activeTrackColor = Az.Accent,
                            inactiveTrackColor = Az.SurfaceHigher,
                        ),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("${settings.fontSize}pt", style = MaterialTheme.typography.labelMedium, color = Az.Accent, modifier = Modifier.width(44.dp))
                }

                Spacer(Modifier.height(6.dp))
                Surface(
                    color = Az.TerminalBg,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            "root@azssh:~# uname -a",
                            fontFamily = FontFamily.Monospace,
                            fontSize = settings.fontSize.sp,
                            color = Color(0xFFD6E4EE),
                        )
                        Text(
                            "Linux tablet 6.6.0 #1 SMP aarch64 GNU/Linux",
                            fontFamily = FontFamily.Monospace,
                            fontSize = settings.fontSize.sp,
                            color = Color(0xFF34D399),
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text("配色方案", style = MaterialTheme.typography.bodyMedium, color = Az.TextPrimary)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        ThemeOption("cyber", "赛博青", Az.Accent),
                        ThemeOption("ocean", "深海蓝", Color(0xFF38BDF8)),
                        ThemeOption("mono", "极简灰", Color(0xFFD4D4D4)),
                    ).forEach { option ->
                        val selected = settings.terminalTheme == option.id
                        Row(
                            Modifier
                                .background(
                                    if (selected) option.swatch.copy(alpha = 0.12f) else Az.SurfaceHigh,
                                    RoundedCornerShape(9.dp),
                                )
                                .border(
                                    1.dp,
                                    if (selected) option.swatch.copy(alpha = 0.6f) else Az.Border,
                                    RoundedCornerShape(9.dp),
                                )
                                .clickable { onUpdate { it.copy(terminalTheme = option.id) } }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(10.dp).background(option.swatch, RoundedCornerShape(3.dp)))
                            Spacer(Modifier.width(7.dp))
                            Text(
                                option.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) option.swatch else Az.TextSecondary,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("保活间隔", style = MaterialTheme.typography.bodyMedium, color = Az.TextPrimary, modifier = Modifier.width(96.dp))
                    Slider(
                        value = settings.keepAliveSeconds.toFloat(),
                        onValueChange = { value ->
                            val rounded = (value / 10).toInt() * 10
                            onUpdate { it.copy(keepAliveSeconds = rounded) }
                        },
                        valueRange = 10f..120f,
                        steps = 10,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Az.Accent,
                            activeTrackColor = Az.Accent,
                            inactiveTrackColor = Az.SurfaceHigher,
                        ),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("${settings.keepAliveSeconds}s", style = MaterialTheme.typography.labelMedium, color = Az.Accent, modifier = Modifier.width(44.dp))
                }
                Text(
                    "通过 SSH keepalive 保持长连接，避免平板待机后会话被服务器断开",
                    style = MaterialTheme.typography.labelSmall,
                    color = Az.TextMuted,
                )

                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("自动重连", style = MaterialTheme.typography.bodyMedium, color = Az.TextPrimary)
                        Text(
                            "连接意外中断时自动重试，最多 5 次（认证或密钥错误不重试）",
                            style = MaterialTheme.typography.labelSmall,
                            color = Az.TextMuted,
                        )
                    }
                    Switch(
                        checked = settings.autoReconnect,
                        onCheckedChange = { enabled -> onUpdate { it.copy(autoReconnect = enabled) } },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF04141A),
                            checkedTrackColor = Az.Accent,
                            uncheckedThumbColor = Az.TextMuted,
                            uncheckedTrackColor = Az.SurfaceHigh,
                        ),
                    )
                }
            }

            Panel(Modifier.fillMaxWidth()) {
                SectionTitle("会话")
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (hasSessions) "当前有打开的终端会话" else "当前没有打开的会话",
                        style = MaterialTheme.typography.bodySmall,
                        color = Az.TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = onCloseAllSessions,
                        enabled = hasSessions,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Az.Red.copy(alpha = 0.14f),
                            contentColor = Az.Red,
                            disabledContainerColor = Az.SurfaceHigh,
                            disabledContentColor = Az.TextMuted,
                        ),
                        shape = RoundedCornerShape(8.dp),
                    ) { Text("全部断开") }
                }
            }

            Panel(Modifier.fillMaxWidth()) {
                SectionTitle("安全")
                Spacer(Modifier.height(10.dp))
                BulletLine("主机密码、私钥口令等凭据使用 Android Keystore（AES-256-GCM）加密存储")
                BulletLine("私钥文件保存在应用私有目录，其他应用无法读取")
                BulletLine("端口转发默认只监听 127.0.0.1，不会暴露到局域网")
                BulletLine("当前版本未启用主机指纹校验，请只在可信网络中使用")
            }

            Panel(Modifier.fillMaxWidth()) {
                SectionTitle("关于")
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(52.dp)
                            .background(Az.Accent.copy(alpha = 0.10f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(">_", color = Az.Accent, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("AzSSH", style = MaterialTheme.typography.titleLarge, color = Az.TextPrimary)
                        Text("v$versionName · 平板远程运维终端", style = MaterialTheme.typography.bodySmall, color = Az.TextMuted)
                    }
                    Spacer(Modifier.weight(1f))
                    Tag("JSch 2.28.9", Az.Green)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "SSH 终端 · SFTP 文件管理 · 多级跳板 · 本地端口转发 · 密钥管理 · 快捷命令",
                    style = MaterialTheme.typography.labelSmall,
                    color = Az.TextMuted,
                )
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = Az.TextPrimary,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun BulletLine(text: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text("·", color = Az.Accent, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = Az.TextSecondary)
    }
}
