package com.novapad.android

import android.app.Application
import com.novapad.android.communication.ConnectionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class NovaPadApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var connectionManager: ConnectionManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        connectionManager = ConnectionManager(this, appScope)
    }

    companion object {
        lateinit var instance: NovaPadApplication
            private set
    }
}
