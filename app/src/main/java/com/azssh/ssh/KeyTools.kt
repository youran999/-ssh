package com.azssh.ssh

import android.util.Base64
import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import java.io.ByteArrayOutputStream
import java.io.File

/** 密钥生成 / 解析工具，全部基于 JSch 自带的 KeyPair 实现 */
object KeyTools {

    data class KeyMaterial(
        val privateKey: String,
        val publicKeyLine: String,
        val type: String,
    )

    fun generate(type: String, bits: Int, comment: String): KeyMaterial {
        val jsch = JSch()
        val keyType = when (type) {
            "rsa" -> KeyPair.RSA
            "ecdsa" -> KeyPair.ECDSA
            else -> KeyPair.ED25519
        }
        val pair = if (keyType == KeyPair.ED25519) {
            KeyPair.genKeyPair(jsch, keyType)
        } else {
            KeyPair.genKeyPair(jsch, keyType, bits)
        }
        pair.setPublicKeyComment(comment)
        val out = ByteArrayOutputStream()
        if (keyType == KeyPair.ED25519) {
            pair.writeOpenSSHv1PrivateKey(out, null)
        } else {
            pair.writePrivateKey(out)
        }
        val publicLine = "${pair.keyTypeString} ${Base64.encodeToString(pair.publicKeyBlob, Base64.NO_WRAP)} $comment"
        return KeyMaterial(out.toString("UTF-8"), publicLine, pair.keyTypeString)
    }

    /** 读取（可能带口令的）私钥，返回公钥行与类型；无法解析时抛异常 */
    fun inspect(path: File, passphrase: String): KeyMaterial {
        val jsch = JSch()
        val pair = if (passphrase.isEmpty()) {
            KeyPair.load(jsch, path.absolutePath)
        } else {
            KeyPair.load(jsch, path.absolutePath, passphrase)
        }
        val publicLine = "${pair.keyTypeString} ${Base64.encodeToString(pair.publicKeyBlob, Base64.NO_WRAP)}"
        return KeyMaterial(path.readText(), publicLine, pair.keyTypeString)
    }
}
