package com.whatsgo2.app.di

import com.whatsgo2.app.data.media.VoicePlayer
import android.content.Context
import com.whatsgo2.app.WhatsGoBootstrap
import com.whatsgo2.app.core.ChatSession
import com.whatsgo2.app.core.db.AppDatabase
import com.whatsgo2.app.data.SettingsRepository
import com.whatsgo2.app.session.SessionManager
import com.whatsgo2.app.ui.theme.ThemePreferences
import okhttp3.OkHttpClient

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: AppDatabase get() = AppDatabase.get(appContext)
    val httpClient = OkHttpClient()
    val sessionManager = SessionManager(appContext, this)
    val settingsRepository by lazy { SettingsRepository(appContext) }
    val themePreferences by lazy { ThemePreferences(appContext) }
    /** Shared, so that a clip keeps playing after its chat is left. */
    val voicePlayer by lazy { VoicePlayer() }

    /** The live engine session; a new one is created after logout. */
    fun session(): ChatSession = sessionManager.get()
}

fun appContainer(context: Context): AppContainer = WhatsGoBootstrap.container(context)
