package com.azssh.ssh

import com.azssh.data.ConfigRepository
import com.azssh.data.HostProfile
import com.azssh.data.KeyVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/** 管理所有打开的终端标签页 */
class SessionManager(
    private val repo: ConfigRepository,
    private val keyVault: KeyVault,
) {
    private val _sessions = MutableStateFlow<List<TerminalSession>>(emptyList())
    val sessions: StateFlow<List<TerminalSession>> = _sessions.asStateFlow()

    private val _activeId = MutableStateFlow<String?>(null)
    val activeId: StateFlow<String?> = _activeId.asStateFlow()

    fun open(host: HostProfile, activate: Boolean = true): TerminalSession {
        val session = TerminalSession(
            id = UUID.randomUUID().toString(),
            host = host,
            configProvider = { repo.state.value },
            keyVault = keyVault,
        )
        _sessions.update { it + session }
        if (activate) _activeId.value = session.id
        repo.touchHost(host.id)
        session.start()
        return session
    }

    fun activate(sessionId: String) {
        if (_sessions.value.any { it.id == sessionId }) _activeId.value = sessionId
    }

    fun close(sessionId: String) {
        val target = _sessions.value.firstOrNull { it.id == sessionId } ?: return
        target.disconnect()
        val remaining = _sessions.value.filterNot { it.id == sessionId }
        _sessions.value = remaining
        if (_activeId.value == sessionId) _activeId.value = remaining.lastOrNull()?.id
    }

    fun closeAll() {
        _sessions.value.forEach { it.disconnect() }
        _sessions.value = emptyList()
        _activeId.value = null
    }

    fun activeSession(): TerminalSession? = _sessions.value.firstOrNull { it.id == _activeId.value }
}
