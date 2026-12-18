package com.azssh.ssh

import com.azssh.data.ConfigRepository
import com.azssh.data.ConfigState
import com.azssh.data.HostProfile
import com.azssh.data.KeyVault
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.SftpATTRS
import com.jcraft.jsch.SftpProgressMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream

data class RemoteEntry(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val isLink: Boolean,
    val size: Long,
    val modifiedAt: Long,
    val permissions: String,
)

class SftpException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** 单个主机的 SFTP 通道封装，所有操作都在 IO 线程执行 */
class SftpClient(
    val host: HostProfile,
    private val keyVault: KeyVault,
) {
    private var stack: SessionStack? = null
    private var channel: ChannelSftp? = null
    private val lock = Mutex()

    var homePath: String = "/"
        private set

    val isConnected: Boolean get() = channel?.isConnected == true

    suspend fun connect(config: ConfigState) = withContext(Dispatchers.IO) {
        close()
        try {
            val newStack = SshEngine.connect(config, host, keyVault)
            val sftp = newStack.main.openChannel("sftp") as ChannelSftp
            sftp.connect(15000)
            stack = newStack
            channel = sftp
            homePath = runCatching { sftp.home }.getOrDefault("/")
        } catch (e: SftpException) {
            throw e
        } catch (e: Throwable) {
            close()
            throw SftpException(e.message ?: "SFTP 连接失败", e)
        }
    }

    private fun requireChannel(): ChannelSftp =
        channel?.takeIf { it.isConnected } ?: throw SftpException("SFTP 连接已断开，请刷新重连")

    suspend fun list(path: String): List<RemoteEntry> = withContext(Dispatchers.IO) {
        val sftp = requireChannel()
        try {
            @Suppress("UNCHECKED_CAST")
            val entries = sftp.ls(path) as List<ChannelSftp.LsEntry>
            entries.asSequence()
                .filter { it.filename != "." && it.filename != ".." }
                .map { entry ->
                    val attrs: SftpATTRS = entry.attrs
                    RemoteEntry(
                        name = entry.filename,
                        path = joinPath(path, entry.filename),
                        isDir = attrs.isDir,
                        isLink = attrs.isLink,
                        size = attrs.size,
                        modifiedAt = attrs.mTime.toLong() * 1000L,
                        permissions = attrs.permissionsString,
                    )
                }
                .sortedWith(compareByDescending<RemoteEntry> { it.isDir }.thenBy { it.name.lowercase() })
                .toList()
        } catch (e: Throwable) {
            throw SftpException(e.message ?: "无法读取目录 $path", e)
        }
    }

    suspend fun mkdir(path: String) = withContext(Dispatchers.IO) {
        runOp { requireChannel().mkdir(path) }
    }

    suspend fun rename(from: String, to: String) = withContext(Dispatchers.IO) {
        runOp { requireChannel().rename(from, to) }
    }

    suspend fun delete(path: String, isDir: Boolean) = withContext(Dispatchers.IO) {
        runOp {
            val sftp = requireChannel()
            if (isDir) sftp.rmdir(path) else sftp.rm(path)
        }
    }

    suspend fun upload(
        input: InputStream,
        remotePath: String,
        onProgress: (Long) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        runOp {
            val sftp = requireChannel()
            var transferred = 0L
            sftp.put(input, remotePath, object : SftpProgressMonitor {
                override fun init(op: Int, src: String?, dest: String?, max: Long) = Unit
                override fun count(count: Long): Boolean {
                    transferred += count
                    onProgress(transferred)
                    return true
                }

                override fun end() = Unit
            }, ChannelSftp.OVERWRITE)
        }
    }

    suspend fun download(
        remotePath: String,
        output: OutputStream,
        onProgress: (Long) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        runOp {
            val sftp = requireChannel()
            var transferred = 0L
            sftp.get(remotePath, output, object : SftpProgressMonitor {
                override fun init(op: Int, src: String?, dest: String?, max: Long) = Unit
                override fun count(count: Long): Boolean {
                    transferred += count
                    onProgress(transferred)
                    return true
                }

                override fun end() = Unit
            })
        }
    }

    suspend fun readSmallFile(path: String, limit: Long = 512 * 1024): String = withContext(Dispatchers.IO) {
        runOp {
            val sftp = requireChannel()
            sftp.get(path).use { stream ->
                val buffer = ByteArray(minOf(limit, 64 * 1024).toInt())
                val builder = StringBuilder()
                var total = 0
                while (total < limit) {
                    val read = stream.read(buffer, 0, minOf(buffer.size.toLong(), limit - total).toInt())
                    if (read <= 0) break
                    builder.append(buffer.decodeToString(0, read))
                    total += read
                }
                builder.toString()
            }
        }
    }

    suspend fun writeSmallFile(path: String, content: String) = withContext(Dispatchers.IO) {
        runOp {
            requireChannel().put(content.byteInputStream(), path, ChannelSftp.OVERWRITE)
        }
    }

    private inline fun <T> runOp(block: () -> T): T = try {
        block()
    } catch (e: Throwable) {
        throw SftpException(e.message ?: "SFTP 操作失败", e)
    }

    fun close() {
        runCatching { channel?.disconnect() }
        runCatching { stack?.close() }
        channel = null
        stack = null
    }

    companion object {
        fun joinPath(base: String, name: String): String = when {
            base == "/" -> "/$name"
            base.endsWith("/") -> base + name
            else -> "$base/$name"
        }

        fun parentOf(path: String): String {
            if (path == "/" || path.isEmpty()) return "/"
            val trimmed = path.trimEnd('/')
            val idx = trimmed.lastIndexOf('/')
            return if (idx <= 0) "/" else trimmed.substring(0, idx)
        }

        fun fileNameOf(path: String): String = path.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }
    }
}

/** 按主机缓存 SFTP 连接，避免每次进入文件页都重新握手 */
class SftpManager(
    private val repo: ConfigRepository,
    private val keyVault: KeyVault,
) {
    private val clients = mutableMapOf<String, SftpClient>()
    private val lock = Mutex()

    suspend fun client(host: HostProfile): SftpClient = lock.withLock {
        val existing = clients[host.id]
        if (existing != null && existing.isConnected) existing
        else {
            existing?.close()
            SftpClient(host, keyVault).also {
                clients[host.id] = it
            }
        }
    }

    suspend fun connect(host: HostProfile): SftpClient {
        val client = client(host)
        if (!client.isConnected) client.connect(repo.state.value)
        return client
    }

    fun close(hostId: String) {
        clients.remove(hostId)?.close()
    }

    fun closeAll() {
        clients.values.forEach { it.close() }
        clients.clear()
    }
}
