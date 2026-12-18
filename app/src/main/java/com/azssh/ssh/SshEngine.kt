package com.azssh.ssh

import com.azssh.data.AuthType
import com.azssh.data.ConfigState
import com.azssh.data.HostProfile
import com.azssh.data.KeyVault
import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.SocketFactory
import com.jcraft.jsch.UserInfo
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.Socket

class SshConnectException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** 一条链路中打开的所有 Session（跳板 + 目标），关闭时逆序断开 */
class SessionStack(val main: Session, private val all: List<Session>) : Closeable {
    override fun close() {
        all.asReversed().forEach { runCatching { it.disconnect() } }
    }
}

object SshEngine {

    fun connect(config: ConfigState, target: HostProfile, keyVault: KeyVault, timeoutMs: Int = 20000): SessionStack {
        val chain = config.jumpChain(target)
        val opened = ArrayList<Session>()
        var previous: Session? = null
        try {
            for (jump in chain) {
                previous = openSession(config, jump, keyVault, previous, timeoutMs)
                opened.add(previous)
            }
            val main = openSession(config, target, keyVault, previous, timeoutMs)
            opened.add(main)
            return SessionStack(main, opened)
        } catch (e: Throwable) {
            opened.asReversed().forEach { runCatching { it.disconnect() } }
            throw when (e) {
                is SshConnectException -> e
                else -> SshConnectException(readableMessage(e), e)
            }
        }
    }

    private fun openSession(
        config: ConfigState,
        host: HostProfile,
        keyVault: KeyVault,
        jump: Session?,
        timeoutMs: Int,
    ): Session {
        val jsch = JSch()
        val session = jsch.getSession(host.username, host.host, host.port)
        session.setConfig("StrictHostKeyChecking", "no")
        session.setConfig("PreferredAuthentications", "publickey,password,keyboard-interactive")
        session.setServerAliveInterval(config.settings.keepAliveSeconds.coerceAtLeast(10) * 1000)
        session.setServerAliveCountMax(3)
        session.timeout = timeoutMs

        when (host.authType) {
            AuthType.PASSWORD -> {
                if (host.password.isEmpty()) throw SshConnectException("主机「${host.name}」缺少密码")
                session.setPassword(host.password)
                session.userInfo = PasswordUserInfo(host.password)
            }

            AuthType.KEY -> {
                val keyMeta = config.key(host.keyId) ?: throw SshConnectException("主机「${host.name}」未配置密钥")
                val keyFile = keyVault.fileFor(keyMeta.id)
                if (!keyFile.exists()) throw SshConnectException("密钥「${keyMeta.name}」文件已丢失，请重新导入")
                if (keyMeta.passphrase.isNotEmpty()) {
                    jsch.addIdentity(keyFile.absolutePath, keyMeta.passphrase)
                } else {
                    jsch.addIdentity(keyFile.absolutePath)
                }
            }
        }

        if (jump != null) {
            val socket = JumpSocket(jump, host.host, host.port)
            socket.open(timeoutMs)
            session.setSocketFactory(object : SocketFactory {
                override fun createSocket(host: String?, port: Int): Socket = socket
                override fun getInputStream(socket: Socket?): InputStream = socket!!.getInputStream()
                override fun getOutputStream(socket: Socket?): OutputStream = socket!!.getOutputStream()
            })
        }

        session.connect(timeoutMs)
        return session
    }

    private fun readableMessage(e: Throwable): String {
        val raw = e.message ?: e.javaClass.simpleName
        return when {
            raw.contains("Auth fail", true) -> "认证失败：请检查用户名、密码或密钥"
            raw.contains("Connection refused", true) -> "连接被拒绝：目标端口未开放"
            raw.contains("timed out", true) || raw.contains("timeout", true) -> "连接超时"
            raw.contains("UnknownHostException", true) -> "无法解析主机地址"
            raw.contains("Network is unreachable", true) -> "网络不可达"
            raw.contains("invalid privatekey", true) -> "私钥格式或口令不正确"
            else -> raw
        }
    }
}

private class PasswordUserInfo(private val password: String) : UserInfo {
    override fun getPassphrase(): String? = null
    override fun getPassword(): String = password
    override fun promptPassword(message: String?): Boolean = true
    override fun promptPassphrase(message: String?): Boolean = false
    override fun promptYesNo(message: String?): Boolean = true
    override fun showMessage(message: String?) = Unit
}

/**
 * 把跳板机上的 direct-tcpip 通道包装成 Socket，交给下一跳 Session 使用，
 * 从而支持 ProxyJump 式的多级跳板。
 */
private class JumpSocket(
    private val jumpSession: Session,
    private val destHost: String,
    private val destPort: Int,
) : Socket() {
    private var channel: ChannelDirectTCPIP? = null
    private var connected = false
    private var input: InputStream? = null
    private var output: OutputStream? = null

    fun open(timeoutMs: Int) {
        val ch = jumpSession.openChannel("direct-tcpip") as ChannelDirectTCPIP
        ch.setHost(destHost)
        ch.setPort(destPort)
        ch.setOrgIPAddress("127.0.0.1")
        ch.setOrgPort(0)
        ch.connect(timeoutMs)
        input = ch.inputStream
        output = ch.outputStream
        channel = ch
        connected = true
    }

    override fun getInputStream(): InputStream = input ?: throw IOException("跳板通道未建立")
    override fun getOutputStream(): OutputStream = output ?: throw IOException("跳板通道未建立")
    override fun isConnected(): Boolean = connected
    override fun isClosed(): Boolean = !connected
    override fun close() {
        connected = false
        runCatching { channel?.disconnect() }
        channel = null
    }

    override fun getInetAddress(): InetAddress = InetAddress.getByName(destHost)
    override fun getPort(): Int = destPort
    override fun getLocalPort(): Int = 0

    // JSch 会在 connect 期间调用这些配置方法，跳板通道无需真正设置
    override fun setTcpNoDelay(on: Boolean) = Unit
    override fun setSoTimeout(timeout: Int) = Unit
    override fun setKeepAlive(on: Boolean) = Unit
    override fun setReceiveBufferSize(size: Int) = Unit
    override fun setSendBufferSize(size: Int) = Unit
    override fun shutdownInput() = Unit
    override fun shutdownOutput() = Unit
    override fun isInputShutdown(): Boolean = false
    override fun isOutputShutdown(): Boolean = false
}
