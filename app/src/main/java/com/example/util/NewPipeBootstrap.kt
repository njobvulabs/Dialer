package com.example.util

import android.app.Application

object NewPipeBootstrap {
    @Volatile
    private var initialized = false

    @Synchronized
    fun ensure(app: Application) {
        if (initialized) return
        org.schabi.newpipe.App.ensureEmbedded(app)
        initialized = true
    }
}
