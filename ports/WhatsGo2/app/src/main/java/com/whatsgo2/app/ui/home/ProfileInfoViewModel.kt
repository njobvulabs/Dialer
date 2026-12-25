package com.whatsgo2.app.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.whatsgo2.app.core.PhoneFormatter
import com.whatsgo2.app.core.ChatSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A contact's details. Groups have their own screen and view model. */
data class ProfileInfoState(
    val about: String = "",
    val phone: String = ""
)

class ProfileInfoViewModel(app: Application, private val session: ChatSession) : AndroidViewModel(app) {
    private val _info = MutableStateFlow(ProfileInfoState())
    val info: StateFlow<ProfileInfoState> = _info.asStateFlow()
    private var loadedJid: String? = null

    fun load(chat: ChatItem) {
        if (loadedJid == chat.id) return
        loadedJid = chat.id
        _info.value = ProfileInfoState()
        viewModelScope.launch {
            val about = session.getContactAbout(chat.id)
            _info.update { it.copy(about = about) }
        }
        viewModelScope.launch {
            val phone = withContext(Dispatchers.Default) {
                runCatching { PhoneFormatter.format(getApplication(), chat.id) }.getOrDefault("")
            }
            _info.update { it.copy(phone = phone) }
        }
    }
}
