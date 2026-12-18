package com.azssh

import android.app.Application
import com.azssh.data.ConfigRepository
import com.azssh.data.KeyVault
import com.azssh.ssh.ForwardManager
import com.azssh.ssh.SessionManager
import com.azssh.ssh.SftpManager

class AzApp : Application() {

    lateinit var config: ConfigRepository
        private set
    lateinit var keyVault: KeyVault
        private set
    lateinit var sessions: SessionManager
        private set
    lateinit var sftp: SftpManager
        private set
    lateinit var forwards: ForwardManager
        private set

    override fun onCreate() {
        super.onCreate()
        config = ConfigRepository(this).also { it.load() }
        keyVault = KeyVault(this)
        sessions = SessionManager(config, keyVault)
        sftp = SftpManager(config, keyVault)
        forwards = ForwardManager(config, keyVault)
    }

    companion object {
        fun from(context: android.content.Context): AzApp =
            context.applicationContext as AzApp
    }
}
