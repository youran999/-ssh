package com.azssh.data

import kotlinx.serialization.Serializable

@Serializable
enum class AuthType { PASSWORD, KEY }

/** 一台可连接的主机（可作为跳板机） */
@Serializable
data class HostProfile(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 22,
    val username: String = "root",
    val authType: AuthType = AuthType.PASSWORD,
    val password: String = "",
    val keyId: String? = null,
    val jumpHostId: String? = null,
    val tag: String = "",
    val lastConnectedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
)

/** 密钥元数据，私钥本体保存在应用私有目录 */
@Serializable
data class SshKeyMeta(
    val id: String,
    val name: String,
    val type: String,
    val publicKey: String,
    val passphrase: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

/** 本地端口转发规则 */
@Serializable
data class ForwardRule(
    val id: String,
    val hostId: String,
    val label: String,
    val localPort: Int,
    val remoteHost: String = "127.0.0.1",
    val remotePort: Int,
    val autoStart: Boolean = false,
)

/** 常用命令片段，终端内一键发送 */
@Serializable
data class Snippet(
    val id: String,
    val name: String,
    val command: String,
    val appendEnter: Boolean = true,
)

@Serializable
data class AppSettings(
    val fontSize: Int = 14,
    val terminalTheme: String = "cyber",
    val keepAliveSeconds: Int = 30,
    val autoReconnect: Boolean = true,
    val hapticFeedback: Boolean = true,
)

@Serializable
data class ConfigState(
    val hosts: List<HostProfile> = emptyList(),
    val keys: List<SshKeyMeta> = emptyList(),
    val forwards: List<ForwardRule> = emptyList(),
    val snippets: List<Snippet> = emptyList(),
    val settings: AppSettings = AppSettings(),
) {
    fun host(id: String?): HostProfile? = hosts.firstOrNull { it.id == id }
    fun key(id: String?): SshKeyMeta? = keys.firstOrNull { it.id == id }
    fun snippet(id: String?): Snippet? = snippets.firstOrNull { it.id == id }
    fun forwardsOf(hostId: String): List<ForwardRule> = forwards.filter { it.hostId == hostId }
    fun jumpChain(host: HostProfile): List<HostProfile> {
        val chain = mutableListOf<HostProfile>()
        var current = host.jumpHostId?.let { host(it) }
        var guard = 0
        while (current != null && guard < 5) {
            chain.add(current)
            current = current.jumpHostId?.let { host(it) }
            guard++
        }
        return chain.reversed()
    }
}
