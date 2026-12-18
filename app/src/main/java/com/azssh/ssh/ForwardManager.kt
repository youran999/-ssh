package com.azssh.ssh

import com.azssh.data.ConfigRepository
import com.azssh.data.ForwardRule
import com.azssh.data.KeyVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 本地端口转发（ssh -L）管理器，每条规则持有独立 SSH 连接 */
class ForwardManager(
    private val repo: ConfigRepository,
    private val keyVault: KeyVault,
) {
    data class Status(
        val running: Boolean = false,
        val pending: Boolean = false,
        val boundPort: Int = 0,
        val error: String? = null,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stacks = mutableMapOf<String, SessionStack>()

    private val _statuses = MutableStateFlow<Map<String, Status>>(emptyMap())
    val statuses: StateFlow<Map<String, Status>> = _statuses.asStateFlow()

    fun start(rule: ForwardRule) {
        val config = repo.state.value
        val host = config.host(rule.hostId) ?: return update(rule.id, Status(error = "规则指向的主机已被删除"))
        if (stacks.containsKey(rule.id)) return
        update(rule.id, Status(pending = true))
        scope.launch {
            try {
                val stack = SshEngine.connect(config, host, keyVault)
                val bound = stack.main.setPortForwardingL("127.0.0.1", rule.localPort, rule.remoteHost, rule.remotePort)
                stacks[rule.id] = stack
                update(rule.id, Status(running = true, boundPort = bound))
            } catch (e: Throwable) {
                update(rule.id, Status(error = e.message ?: "端口转发启动失败"))
            }
        }
    }

    fun stop(ruleId: String) {
        stacks.remove(ruleId)?.close()
        update(ruleId, Status())
    }

    fun stopForHost(hostId: String) {
        val rules = repo.state.value.forwards.filter { it.hostId == hostId }
        rules.forEach { stop(it.id) }
    }

    fun startAutoFor(hostId: String) {
        repo.state.value.forwards
            .filter { it.hostId == hostId && it.autoStart }
            .forEach { start(it) }
    }

    fun stopAll() {
        stacks.values.forEach { it.close() }
        stacks.clear()
        _statuses.value = emptyMap()
    }

    fun isRunning(ruleId: String): Boolean = stacks.containsKey(ruleId)

    private fun update(ruleId: String, status: Status) {
        _statuses.value = _statuses.value + (ruleId to status)
    }
}
