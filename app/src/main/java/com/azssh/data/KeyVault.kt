package com.azssh.data

import android.content.Context
import java.io.File
import java.util.UUID

/** 私钥文件存放于应用私有目录，随配置一起受 Sandbox 保护 */
class KeyVault(context: Context) {
    private val dir = File(context.filesDir, "keys").apply { mkdirs() }

    fun fileFor(keyId: String): File = File(dir, "$keyId.pem")

    fun write(keyId: String, content: String): File {
        val file = fileFor(keyId)
        file.writeText(content)
        return file
    }

    fun read(keyId: String): String? = fileFor(keyId).takeIf { it.exists() }?.readText()

    fun delete(keyId: String) {
        fileFor(keyId).delete()
    }

    fun newId(): String = UUID.randomUUID().toString()
}
