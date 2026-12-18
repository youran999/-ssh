package com.azssh.ssh

/** 线程安全的环形字节缓冲，用于保存终端回放历史 */
class ByteRingBuffer(private val capacity: Int) {
    private val data = ByteArray(capacity)
    private var start = 0
    private var size = 0

    @Synchronized
    fun append(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        if (bytes.size >= capacity) {
            bytes.copyInto(data, 0, bytes.size - capacity, bytes.size)
            start = 0
            size = capacity
            return
        }
        val overflow = (size + bytes.size) - capacity
        if (overflow > 0) {
            start = (start + overflow) % capacity
            size -= overflow
        }
        var writeIndex = (start + size) % capacity
        for (b in bytes) {
            data[writeIndex] = b
            writeIndex = (writeIndex + 1) % capacity
        }
        size += bytes.size
    }

    @Synchronized
    fun snapshot(): ByteArray {
        if (size == 0) return ByteArray(0)
        val out = ByteArray(size)
        val first = minOf(size, capacity - start)
        data.copyInto(out, 0, start, start + first)
        if (first < size) data.copyInto(out, first, 0, size - first)
        return out
    }

    @Synchronized
    fun clear() {
        start = 0
        size = 0
    }
}
