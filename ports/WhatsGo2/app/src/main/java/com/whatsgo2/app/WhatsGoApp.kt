package com.whatsgo2.app

import android.app.Application
import android.content.Context
import android.os.Build
import com.whatsgo2.app.core.crash.CrashLog
import com.whatsgo2.app.di.AppContainer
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
            val created = AppContainer(app)
            container = created
            created
        }
    }
}

class WhatsGo2App : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashLog.redirectStderrToDownloads(this)
        CrashLog.writeMarker(this, "whatsgo2-marker-1-start.txt",
            "onCreate started, Android ${Build.VERSION.SDK_INT}, ${Date()}")
        container = WhatsGoBootstrap.container(this)
        CrashLog.writeMarker(this, "whatsgo2-marker-2-ready.txt",
            "onCreate done, container ready, ${Date()}")
    }
}
