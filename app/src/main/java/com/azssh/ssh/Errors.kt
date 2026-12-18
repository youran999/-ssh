package com.azssh.ssh

/**
 * 把底层异常翻译成面向用户的中文提示。
 * 网络库 / JSch 的原始信息多为英文，这里统一收敛，避免直接把英文抛到界面上。
 */
fun friendlyError(e: Throwable): String {
    val chain = generateSequence<Throwable>(e) { it.cause }.toList()
    chain.firstOrNull { it is com.jcraft.jsch.SftpException }?.let {
        return sftpMessage(it as com.jcraft.jsch.SftpException)
    }
    val raw = chain.mapNotNull { it.message }.joinToString(" ").ifBlank { e.javaClass.simpleName }
    return when {
        raw.contains("Auth fail", true) -> "认证失败：请检查用户名、密码或密钥"
        raw.contains("Auth cancel", true) -> "认证已取消"
        raw.contains("Too many authentication failures", true) -> "认证失败次数过多，请检查密钥配置"
        raw.contains("Permission denied (publickey", true) -> "认证失败：服务器拒绝了该公钥"
        raw.contains("invalid privatekey", true) || raw.contains("invalid private key", true) ->
            "私钥格式或口令不正确"
        raw.contains("UnknownHost", true) -> "无法解析主机地址，请检查地址是否正确"
        raw.contains("Connection refused", true) || raw.contains("ECONNREFUSED", true) ->
            "连接被拒绝：目标端口未开放或被防火墙拦截"
        raw.contains("No route to host", true) || raw.contains("EHOSTUNREACH", true) ->
            "无法路由到目标主机，请检查网络"
        raw.contains("Network is unreachable", true) || raw.contains("ENETUNREACH", true) ->
            "网络不可达，请检查网络连接"
        raw.contains("timed out", true) || raw.contains("timeout", true) ->
            "连接超时，请检查网络或主机状态"
        raw.contains("Connection reset", true) -> "连接被重置，服务器中断了会话"
        raw.contains("Broken pipe", true) || raw.contains("end of IO Stream Read", true) ->
            "连接已中断，请重试"
        raw.contains("session is down", true) -> "SSH 会话已断开"
        raw.contains("Channel is not opened", true) -> "通道未打开，请重新连接"
        raw.contains("No space left", true) -> "远端磁盘空间不足"
        raw.contains("Operation not permitted", true) -> "没有权限执行该操作"
        raw.contains("Directory not empty", true) -> "目录不为空，无法删除"
        raw.contains("File exists", true) -> "目标已存在"
        raw.contains("Not a directory", true) -> "目标不是目录"
        raw.contains("Is a directory", true) -> "目标是目录"
        raw.contains("failure", true) && raw.length <= 20 -> "服务器拒绝了该操作"
        else -> "操作失败：$raw"
    }
}

private fun sftpMessage(e: com.jcraft.jsch.SftpException): String {
    val raw = e.message.orEmpty()
    return when (e.id) {
        2 -> "文件或目录不存在"
        3 -> "没有权限访问该路径"
        4 -> when {
            raw.contains("No space left", true) -> "远端磁盘空间不足"
            raw.contains("Directory not empty", true) -> "目录不为空，无法删除"
            raw.contains("File exists", true) -> "目标已存在"
            raw.contains("Permission denied", true) -> "没有权限访问该路径"
            raw.isBlank() || raw.equals("Failure", true) -> "服务器拒绝了该操作，请检查路径与权限"
            else -> "服务器拒绝了该操作（$raw）"
        }
        6 -> "SFTP 连接不存在，请重新连接"
        7 -> "SFTP 连接已断开，请刷新重连"
        8 -> "服务器不支持该操作"
        else -> if (raw.isBlank()) "SFTP 操作失败" else "SFTP 操作失败（$raw）"
    }
}
