package com.azssh.ssh

import com.azssh.data.ConfigState
import com.azssh.data.HostProfile
import com.azssh.data.KeyVault
import com.jcraft.jsch.ChannelShell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 一次交互式 SSH shell 会话：负责连接、PTY、IO 转发以及终端历史缓存。
 * 输出通过 [attachSink] 注册的回调实时推送，回调在后台线程触发。
 *
 * 连接意外中断时会按设置自动重连（带退避），重连期间保留终端历史并在终端内提示。
 */
class TerminalSession(
    val id: String,
    val host: HostProfile,
    private val configProvider: () -> ConfigState,
    private val keyVault: KeyVault,
) {
    enum class Phase { CONNECTING, CONNECTED, RECONNECTING, CLOSED, ERROR }

    data class Snapshot(
        val phase: Phase,
        val message: String? = null,
        val cols: Int = 120,
        val rows: Int = 32,
    )

    private val _state = MutableStateFlow(Snapshot(Phase.CONNECTING))
    val state: StateFlow<Snapshot> = _state.asStateFlow()

    private val history = ByteRingBuffer(512 * 1024)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeQueue = Channel<ByteArray>(Channel.UNLIMITED)
    private val stopped = AtomicBoolean(false)

    @Volatile
    private var sink: ((ByteArray) -> Unit)? = null

    private var stack: SessionStack? = null
    private var channel: ChannelShell? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    val startedAt: Long = System.currentTimeMillis()

    fun start() {
        scope.launch {
            scope.launch { drainWrites() }
            var attempt = 0
            while (!stopped.get()) {
                val config = configProvider()
                val target = config.host(host.id) ?: host
                val resuming = _state.value.phase == Phase.RECONNECTING
                var reason: String? = null
                try {
                    val newStack = SshEngine.connect(config, target, keyVault)
                    val ch = openShell(newStack)
                    if (stopped.get()) {
                        runCatching { ch.disconnect() }
                        runCatching { newStack.close() }
                        return@launch
                    }
                    stack = newStack
                    channel = ch
                    attempt = 0
                    _state.value = _state.value.copy(phase = Phase.CONNECTED, message = null)
                    if (resuming) emitNotice("\r\n\u001b[32m● 已重新连接\u001b[0m\r\n")
                    readLoop()
                    reason = "连接已断开"
                } catch (e: Throwable) {
                    if (stopped.get()) return@launch
                    reason = friendlyError(e)
                    if (!configProvider().settings.autoReconnect || fatal(reason)) {
                        fail(reason)
                        return@launch
                    }
                } finally {
                    runCatching { channel?.disconnect() }
                    runCatching { stack?.close() }
                    channel = null
                    stack = null
                    input = null
                    output = null
                }

                if (stopped.get()) return@launch
                val settings = configProvider().settings
                if (!settings.autoReconnect) {
                    _state.value = _state.value.copy(phase = Phase.CLOSED)
                    return@launch
                }

                attempt++
                if (attempt > MAX_RETRIES) {
                    fail("$reason，已重试 $MAX_RETRIES 次仍失败")
                    return@launch
                }
                val waitMs = minOf(2_000L * attempt, 10_000L)
                _state.value = _state.value.copy(phase = Phase.RECONNECTING, message = reason)
                emitNotice(
                    "\r\n\u001b[33m● $reason，${waitMs / 1000} 秒后重连（第 $attempt/$MAX_RETRIES 次）\u001b[0m\r\n"
                )
                delay(waitMs)
            }
        }
    }

    private fun openShell(newStack: SessionStack): ChannelShell {
        val ch = newStack.main.openChannel("shell") as ChannelShell
        ch.setPtyType("xterm-256color")
        val snapshot = _state.value
        ch.setPtySize(snapshot.cols, snapshot.rows, snapshot.cols * 10, snapshot.rows * 20)
        ch.setEnv("TERM", "xterm-256color")
        ch.setEnv("COLORTERM", "truecolor")
        ch.connect(15000)
        input = ch.inputStream
        output = ch.outputStream
        return ch
    }

    /** 持续读取输出，直到流结束或异常；状态流转交给外层重连循环 */
    private fun readLoop() {
        val buffer = ByteArray(16 * 1024)
        while (!stopped.get()) {
            val read = input?.read(buffer) ?: -1
            if (read < 0) return
            if (read > 0) {
                val chunk = buffer.copyOf(read)
                history.append(chunk)
                sink?.invoke(chunk)
            }
        }
    }

    private suspend fun drainWrites() {
        while (!stopped.get()) {
            val bytes = writeQueue.receiveCatching().getOrNull() ?: break
            val out = output ?: continue
            runCatching {
                out.write(bytes)
                out.flush()
            }
        }
    }

    /** 注册输出接收器，并立即回放缓存的终端历史 */
    fun attachSink(callback: (ByteArray) -> Unit) {
        sink = callback
        val replay = history.snapshot()
        if (replay.isNotEmpty()) callback(replay)
    }

    fun detachSink() {
        sink = null
    }

    fun write(bytes: ByteArray) {
        if (bytes.isEmpty() || stopped.get() || _state.value.phase != Phase.CONNECTED) return
        writeQueue.trySend(bytes)
    }

    fun writeText(text: String) = write(text.toByteArray())

    fun resize(cols: Int, rows: Int) {
        val safeCols = cols.coerceIn(20, 400)
        val safeRows = rows.coerceIn(5, 200)
        if (safeCols == _state.value.cols && safeRows == _state.value.rows) return
        _state.value = _state.value.copy(cols = safeCols, rows = safeRows)
        val ch = channel ?: return
        runCatching { ch.setPtySize(safeCols, safeRows, safeCols * 10, safeRows * 20) }
    }

    fun disconnect() {
        if (!stopped.getAndSet(true)) {
            _state.value = _state.value.copy(phase = Phase.CLOSED)
        }
        writeQueue.close()
        runCatching { channel?.disconnect() }
        runCatching { stack?.close() }
        scope.launch { closeQuietly() }
    }

    fun clearHistory() {
        history.clear()
    }

    private fun emitNotice(text: String) {
        val bytes = text.toByteArray()
        history.append(bytes)
        sink?.invoke(bytes)
    }

    private fun closeQuietly() {
        runCatching { channel?.disconnect() }
        runCatching { stack?.close() }
        runCatching { scope.cancel() }
    }

    private fun fatal(reason: String): Boolean =
        reason.contains("认证") || reason.contains("私钥") || reason.contains("缺少密码") || reason.contains("未配置密钥")

    private fun fail(reason: String) {
        if (stopped.getAndSet(true)) return
        _state.value = _state.value.copy(phase = Phase.ERROR, message = reason)
        closeQuietly()
    }

    private companion object {
        const val MAX_RETRIES = 5
    }
}
