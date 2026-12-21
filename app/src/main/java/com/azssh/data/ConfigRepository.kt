package com.azssh.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * 加密 JSON 配置文件仓库。所有修改立即反映到内存状态，异步落盘。
 * 密码、私钥口令等敏感字段随整个文件使用 Android Keystore 密钥加密。
 */
class ConfigRepository(context: Context) {
    private val file = File(context.filesDir, "config.azdb")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()

    private val _state = MutableStateFlow(ConfigState())
    val state: StateFlow<ConfigState> = _state.asStateFlow()

    fun load() {
        val loaded = runCatching {
            if (file.exists()) json.decodeFromString(ConfigState.serializer(), ConfigCrypto.decrypt(file.readBytes()).decodeToString())
            else null
        }.getOrNull()
        _state.value = loaded ?: ConfigState()
    }

    private fun commit(next: ConfigState) {
        _state.value = next
        scope.launch {
            writeLock.withLock {
                runCatching {
                    val payload = ConfigCrypto.encrypt(json.encodeToString(ConfigState.serializer(), next).encodeToByteArray())
                    val tmp = File(file.parentFile, file.name + ".tmp")
                    tmp.writeBytes(payload)
                    if (!tmp.renameTo(file)) {
                        file.writeBytes(payload)
                        tmp.delete()
                    }
                }
            }
        }
    }

    fun upsertHost(host: HostProfile) = commit(
        _state.value.let { s ->
            val hosts = if (s.hosts.any { it.id == host.id }) s.hosts.map { if (it.id == host.id) host else it }
            else s.hosts + host
            s.copy(hosts = hosts)
        }
    )

    fun deleteHost(hostId: String) = commit(
        _state.value.let { s ->
            s.copy(
                hosts = s.hosts
                    .filterNot { it.id == hostId }
                    .map { if (it.jumpHostId == hostId) it.copy(jumpHostId = null) else it },
                forwards = s.forwards.filterNot { it.hostId == hostId },
            )
        }
    )

    fun touchHost(hostId: String) = commit(
        _state.value.copy(
            hosts = _state.value.hosts.map { if (it.id == hostId) it.copy(lastConnectedAt = System.currentTimeMillis()) else it }
        )
    )

    fun upsertKey(key: SshKeyMeta) = commit(
        _state.value.let { s ->
            val keys = if (s.keys.any { it.id == key.id }) s.keys.map { if (it.id == key.id) key else it }
            else s.keys + key
            s.copy(keys = keys)
        }
    )

    fun deleteKey(keyId: String) = commit(
        _state.value.let { s ->
            s.copy(
                keys = s.keys.filterNot { it.id == keyId },
                hosts = s.hosts.map { if (it.keyId == keyId) it.copy(keyId = null, authType = AuthType.PASSWORD) else it },
            )
        }
    )

    fun upsertForward(rule: ForwardRule) = commit(
        _state.value.let { s ->
            val list = if (s.forwards.any { it.id == rule.id }) s.forwards.map { if (it.id == rule.id) rule else it }
            else s.forwards + rule
            s.copy(forwards = list)
        }
    )

    fun deleteForward(ruleId: String) = commit(
        _state.value.copy(forwards = _state.value.forwards.filterNot { it.id == ruleId })
    )

    fun updateSettings(settings: AppSettings) = commit(_state.value.copy(settings = settings))

    fun upsertSnippet(snippet: Snippet) = commit(
        _state.value.let { s ->
            val list = if (s.snippets.any { it.id == snippet.id }) s.snippets.map { if (it.id == snippet.id) snippet else it }
            else s.snippets + snippet
            s.copy(snippets = list)
        }
    )

    fun deleteSnippet(snippetId: String) = commit(
        _state.value.copy(snippets = _state.value.snippets.filterNot { it.id == snippetId })
    )

    fun newId(): String = UUID.randomUUID().toString()
}
