package com.azssh.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.azssh.AzApp
import com.azssh.data.AppSettings
import com.azssh.data.AuthType
import com.azssh.data.ForwardRule
import com.azssh.data.HostProfile
import com.azssh.data.Snippet
import com.azssh.data.SshKeyMeta
import com.azssh.ssh.KeyTools
import com.azssh.ssh.TerminalSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class AppScreen(val label: String) {
    HOSTS("主机"),
    TERMINAL("终端"),
    FILES("文件"),
    FORWARDS("转发"),
    KEYS("密钥"),
    SETTINGS("设置"),
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = AzApp.from(application)

    val config = app.config.state
    val sessions = app.sessions.sessions
    val activeSessionId = app.sessions.activeId
    val forwardStatuses = app.forwards.statuses

    var screen: AppScreen by mutableStateOf(AppScreen.HOSTS)
    var selectedFileHostId: String? by mutableStateOf(null)

    // ---------- 会话 ----------

    fun openSession(host: HostProfile) {
        app.sessions.open(host)
        app.forwards.startAutoFor(host.id)
        screen = AppScreen.TERMINAL
    }

    fun activateSession(sessionId: String) {
        app.sessions.activate(sessionId)
        screen = AppScreen.TERMINAL
    }

    fun closeSession(sessionId: String) {
        app.sessions.close(sessionId)
        if (app.sessions.sessions.value.isEmpty()) {
            screen = AppScreen.HOSTS
        }
    }

    fun reconnect(session: TerminalSession) {
        val host = config.value.host(session.host.id) ?: session.host
        app.sessions.close(session.id)
        openSession(host)
    }

    fun closeAllSessions() {
        app.sessions.closeAll()
        if (screen == AppScreen.TERMINAL) screen = AppScreen.HOSTS
    }

    // ---------- 主机 ----------

    fun newHostId(): String = UUID.randomUUID().toString()

    fun saveHost(host: HostProfile) = app.config.upsertHost(host)

    fun deleteHost(hostId: String) {
        app.sessions.sessions.value.filter { it.host.id == hostId }.forEach { app.sessions.close(it.id) }
        app.sftp.close(hostId)
        app.forwards.stopForHost(hostId)
        app.config.deleteHost(hostId)
    }

    fun openFiles(hostId: String) {
        selectedFileHostId = hostId
        screen = AppScreen.FILES
    }

    // ---------- 密钥 ----------

    fun generateKey(
        name: String,
        type: String,
        bits: Int,
        onDone: (Result<SshKeyMeta>) -> Unit,
    ) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val material = KeyTools.generate(type, bits, "azssh@tablet")
                    val id = app.keyVault.newId()
                    app.keyVault.write(id, material.privateKey)
                    val meta = SshKeyMeta(
                        id = id,
                        name = name.ifBlank { "未命名密钥" },
                        type = material.type,
                        publicKey = material.publicKeyLine,
                    )
                    app.config.upsertKey(meta)
                    meta
                }
            }
            result.exceptionOrNull()?.let { android.util.Log.e("AzSSH", "generateKey failed", it) }
            withContext(Dispatchers.Main) { onDone(result) }
        }
    }

    fun importKey(
        name: String,
        privateKeyText: String,
        passphrase: String,
        onDone: (Result<SshKeyMeta>) -> Unit,
    ) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    require(privateKeyText.contains("PRIVATE KEY")) { "内容不是有效的私钥文本" }
                    val id = app.keyVault.newId()
                    val file = app.keyVault.write(id, privateKeyText.trimEnd() + "\n")
                    try {
                        val material = KeyTools.inspect(file, passphrase)
                        val meta = SshKeyMeta(
                            id = id,
                            name = name.ifBlank { "导入密钥" },
                            type = material.type,
                            publicKey = material.publicKeyLine,
                            passphrase = passphrase,
                        )
                        app.config.upsertKey(meta)
                        meta
                    } catch (e: Throwable) {
                        app.keyVault.delete(id)
                        throw IllegalStateException(
                            if (passphrase.isEmpty()) "无法解析私钥，若私钥有口令请填写口令"
                            else "私钥解析失败：口令不正确或格式不受支持"
                        )
                    }
                }
            }
            withContext(Dispatchers.Main) { onDone(result) }
        }
    }

    fun deleteKey(keyId: String) {
        app.config.deleteKey(keyId)
        app.keyVault.delete(keyId)
    }

    // ---------- 端口转发 ----------

    fun saveForward(rule: ForwardRule) = app.config.upsertForward(rule)

    fun deleteForward(ruleId: String) {
        app.forwards.stop(ruleId)
        app.config.deleteForward(ruleId)
    }

    fun startForward(rule: ForwardRule) = app.forwards.start(rule)

    fun stopForward(ruleId: String) = app.forwards.stop(ruleId)

    // ---------- 快捷命令 ----------

    fun newSnippetId(): String = UUID.randomUUID().toString()

    fun saveSnippet(snippet: Snippet) = app.config.upsertSnippet(snippet)

    fun deleteSnippet(snippetId: String) = app.config.deleteSnippet(snippetId)

    // ---------- 设置 ----------

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        app.config.updateSettings(transform(config.value.settings))
    }

    fun hostOf(id: String?): HostProfile? = config.value.host(id)

    fun defaultAuthFor(host: HostProfile): AuthType = host.authType
}
