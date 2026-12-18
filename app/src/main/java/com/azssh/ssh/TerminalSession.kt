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
 */
class TerminalSession(
    val id: String,
    val host: HostProfile,
    private val configProvider: () -> ConfigState,
    private val keyVault: KeyVault,
) {
    enum class Phase { CONNECTING, CONNECTED, CLOSED, ERROR }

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
            val config = configProvider()
            val target = config.host(host.id) ?: host
            try {
                val newStack = SshEngine.connect(config, target, keyVault)
                stack = newStack
                val ch = newStack.main.openChannel("shell") as ChannelShell
                ch.setPtyType("xterm-256color")
                val snapshot = _state.value
                ch.setPtySize(snapshot.cols, snapshot.rows, snapshot.cols * 10, snapshot.rows * 20)
                ch.setEnv("TERM", "xterm-256color")
                ch.setEnv("COLORTERM", "truecolor")
                input = ch.inputStream
                output = ch.outputStream
                ch.connect(15000)
                if (stopped.get()) {
                    runCatching { ch.disconnect() }
                    runCatching { newStack.close() }
                    return@launch
                }
                channel = ch

                _state.value = _state.value.copy(phase = Phase.CONNECTED, message = null)
                scope.launch { drainWrites() }
                readLoop(ch)
            } catch (e: Throwable) {
                fail(e)
            }
        }
    }

    private fun readLoop(ch: ChannelShell) {
        val buffer = ByteArray(16 * 1024)
        try {
            while (!stopped.get()) {
                val read = input?.read(buffer) ?: -1
                if (read < 0) break
                if (read > 0) {
                    val chunk = buffer.copyOf(read)
                    history.append(chunk)
                    sink?.invoke(chunk)
                }
            }
        } catch (_: Throwable) {
            // 连接被中断，走统一收尾
        } finally {
            if (!stopped.getAndSet(true)) {
                _state.value = _state.value.copy(phase = Phase.CLOSED)
            }
            runCatching { ch.disconnect() }
            closeQuietly()
        }
    }

    private suspend fun drainWrites() {
        while (!stopped.get()) {
            val bytes = writeQueue.receiveCatching().getOrNull() ?: break
            runCatching {
                output?.write(bytes)
                output?.flush()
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
        if (bytes.isEmpty() || stopped.get()) return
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

    private fun closeQuietly() {
        runCatching { channel?.disconnect() }
        runCatching { stack?.close() }
        runCatching { scope.cancel() }
    }

    private fun fail(e: Throwable) {
        if (stopped.getAndSet(true)) return
        val message = e.message ?: e.javaClass.simpleName
        _state.value = _state.value.copy(phase = Phase.ERROR, message = message)
        closeQuietly()
    }
}
