package com.example.util

import android.app.Application

object NewPipeBootstrap {
    @Volatile
    private var initialized = false

    @Synchronized
    fun ensure(app: Application) {
        if (initialized) return
        org.schabi.newpipe.App.ensureEmbedded(app)
        runCatching {
            Class.forName("org.schabi.newpipe.DebugLeakCanaryConfig")
                .getMethod("apply", android.content.Context::class.java)
                .invoke(null, app)
        }
        initialized = true
    }
}
