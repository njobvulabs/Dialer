package com.whatsgo2.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whatsgo2.app.core.LoginEvent
import com.whatsgo2.app.core.ChatSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfilePhotoState(
    val preview: String? = null,
    val full: String? = null,
    val loadingFull: Boolean = true
)

class ProfilePhotoViewModel(private val session: ChatSession) : ViewModel() {
    private val _photos = MutableStateFlow(ProfilePhotoState())
    val photos: StateFlow<ProfilePhotoState> = _photos.asStateFlow()
    private var jid: String? = null
    private var watchJob: Job? = null

    fun load(jid: String, preview: String?) {
        if (this.jid == jid) return
        this.jid = jid
        val full = session.cachedFullAvatar(jid)
        _photos.value = ProfilePhotoState(preview, full, full == null)
        viewModelScope.launch {
            launch { session.fetchPreviewAvatar(jid)?.let { path -> _photos.update { it.copy(preview = path) } } }
            launch {
                val path = session.fetchFullAvatar(jid)
                _photos.update { it.copy(full = path, loadingFull = false) }
            }
        }
        watchJob?.cancel()
        watchJob = viewModelScope.launch {
            session.events.collect { event ->
                if (event is LoginEvent.PictureChanged && event.jid == jid) {
                    if (event.removed) {
                        _photos.value = ProfilePhotoState(loadingFull = false)
                    } else {
                        _photos.update { it.copy(loadingFull = true) }
                        launch { session.fetchPreviewAvatar(jid)?.let { path -> _photos.update { it.copy(preview = path) } } }
                        launch {
                            val path = session.fetchFullAvatar(jid, force = true)
                            _photos.update { it.copy(full = path, loadingFull = false) }
                        }
                    }
                }
            }
        }
    }
}
