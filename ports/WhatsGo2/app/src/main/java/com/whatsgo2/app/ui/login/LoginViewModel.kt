package com.whatsgo2.app.ui.login

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.whatsgo2.app.core.HistorySyncService
import com.whatsgo2.app.core.ChatSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class LoginViewModel(app: Application, private val session: ChatSession) : AndroidViewModel(app) {
    val events = session.events
    val authState = session.authState

    fun beginQrLogin() {
        runCatching { HistorySyncService.start(getApplication()) }
        viewModelScope.launch(Dispatchers.IO) { session.beginQrLogin() }
    }

    fun beginPairingLogin(phoneDigits: String) {
        runCatching { HistorySyncService.start(getApplication()) }
        viewModelScope.launch(Dispatchers.IO) { session.beginPairingLogin(phoneDigits) }
    }

    fun cancelLogin() = session.cancelLogin()
}
