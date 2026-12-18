package com.azssh.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.azssh.ui.files.FilesScreen
import com.azssh.ui.forward.ForwardsScreen
import com.azssh.ui.hosts.HostsScreen
import com.azssh.ui.keys.KeysScreen
import com.azssh.ui.settings.SettingsScreen
import com.azssh.ui.terminal.TerminalScreen
import com.azssh.ui.theme.Az

@Composable
fun MainScreen(vm: MainViewModel) {
    val config by vm.config.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val activeId by vm.activeSessionId.collectAsStateWithLifecycle()

    androidx.activity.compose.BackHandler(enabled = vm.screen != AppScreen.HOSTS) {
        vm.screen = AppScreen.HOSTS
    }

    Row(
        Modifier
            .fillMaxSize()
            .background(Az.Bg)
            .systemBarsPadding()
            .imePadding()
    ) {
        AppNavRail(
            current = vm.screen,
            sessionCount = sessions.size,
            onSelect = { vm.screen = it },
        )
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            when (vm.screen) {
                AppScreen.HOSTS -> HostsScreen(
                    config = config,
                    onConnect = { vm.openSession(it) },
                    onSave = { vm.saveHost(it) },
                    onDelete = { vm.deleteHost(it) },
                    onOpenFiles = { vm.openFiles(it) },
                )

                AppScreen.TERMINAL -> TerminalScreen(
                    vm = vm,
                    config = config,
                    sessions = sessions,
                    activeId = activeId,
                )

                AppScreen.FILES -> FilesScreen(
                    vm = vm,
                    config = config,
                )

                AppScreen.FORWARDS -> ForwardsScreen(
                    vm = vm,
                    config = config,
                )

                AppScreen.KEYS -> KeysScreen(
                    vm = vm,
                    config = config,
                )

                AppScreen.SETTINGS -> SettingsScreen(
                    settings = config.settings,
                    hasSessions = sessions.isNotEmpty(),
                    onUpdate = { vm.updateSettings(it) },
                    onCloseAllSessions = { vm.closeAllSessions() },
                )
            }
        }
    }
}

@Composable
private fun AppNavRail(
    current: AppScreen,
    sessionCount: Int,
    onSelect: (AppScreen) -> Unit,
) {
    val items = listOf(
        Triple(AppScreen.HOSTS, Icons.Outlined.Dns, null as String?),
        Triple(AppScreen.TERMINAL, Icons.Outlined.Terminal, if (sessionCount > 0) sessionCount.toString() else null),
        Triple(AppScreen.FILES, Icons.Outlined.Folder, null),
        Triple(AppScreen.FORWARDS, Icons.Outlined.SwapHoriz, null),
        Triple(AppScreen.KEYS, Icons.Outlined.Key, null),
        Triple(AppScreen.SETTINGS, Icons.Outlined.Settings, null),
    )

    Column(
        Modifier
            .width(88.dp)
            .fillMaxHeight()
            .background(Az.Surface),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 18.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .width(44.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Az.Accent.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    ">_",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                    ),
                    color = Az.Accent,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "AzSSH",
                style = MaterialTheme.typography.labelMedium,
                color = Az.TextSecondary,
            )
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Az.Border)
        )

        Spacer(Modifier.height(10.dp))

        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items.forEach { (screen, icon, badge) ->
                NavRailItem(
                    icon = icon,
                    label = screen.label,
                    selected = current == screen,
                    badge = badge,
                    onClick = { onSelect(screen) },
                )
            }
        }
    }
}

@Composable
private fun NavRailItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badge: String?,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(62.dp)
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Az.Accent.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClick = onClick)
    ) {
        if (selected) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(3.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Az.Accent)
            )
        }
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    icon,
                    contentDescription = label,
                    tint = if (selected) Az.Accent else Az.TextMuted,
                    modifier = Modifier.width(20.dp).height(20.dp),
                )
                if (badge != null) {
                    Spacer(Modifier.width(4.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Az.Accent.copy(alpha = 0.18f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(badge, style = MaterialTheme.typography.labelSmall, color = Az.Accent)
                    }
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = if (selected) Az.TextPrimary else Az.TextMuted,
            )
        }
    }
}
