package com.whatsgo.app

import android.app.Application
import android.content.Context
import android.os.Build
import com.whatsgo.app.core.crash.CrashLog
import com.whatsgo.app.di.AppContainer
import java.util.Date

object WhatsGoBootstrap {
    @Volatile
    private var container: AppContainer? = null

    fun container(context: Context): AppContainer {
        val existing = container
        if (existing != null) return existing
        return synchronized(this) {
            val again = container
            if (again != null) return@synchronized again
            val app = context.applicationContext
            runCatching { CrashLog.install(app) }
            val created = AppContainer(app)
            container = created
            created
        }
    }
}

class WhatsGoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashLog.redirectStderrToDownloads(this)
        CrashLog.writeMarker(this, "whatsgo-marker-1-start.txt",
            "onCreate started, Android ${Build.VERSION.SDK_INT}, ${Date()}")
        container = WhatsGoBootstrap.container(this)
        CrashLog.writeMarker(this, "whatsgo-marker-2-ready.txt",
            "onCreate done, container ready, ${Date()}")
    }
}
