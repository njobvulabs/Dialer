package com.whatsgo2.app.ui.user

import com.whatsgo2.app.R

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.whatsgo2.app.core.LoginEvent
import com.whatsgo2.app.core.ChatSession
import com.whatsgo2.app.data.ProfileRepository
import com.whatsgo2.app.ui.user.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ProfileViewModel(
    app: Application,
    private val session: ChatSession,
    private val repo: ProfileRepository
) : AndroidViewModel(app) {
    private fun str(id: Int, vararg args: Any): String = getApplication<Application>().getString(id, *args)

    val profile: StateFlow<UserProfile> = repo.profile
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserProfile()
        )

    private val _isSavingAvatar = MutableStateFlow(false)
    val isSavingAvatar: StateFlow<Boolean> = _isSavingAvatar.asStateFlow()

    init {
        viewModelScope.launch {
            val currentName = withContext(Dispatchers.IO) {
                runCatching { session.ownName() }.getOrNull()
            }
            if (!currentName.isNullOrBlank()) repo.applyServerName(currentName)
            fetchAndStoreAvatar()
        }

        // The repository ignores server values for fields with a pending local edit.
        viewModelScope.launch {
            session.events.collect { evt ->
                when (evt) {
                    is LoginEvent.OwnNameUpdated ->
                        if (evt.name.isNotBlank()) repo.applyServerName(evt.name)
                    is LoginEvent.OwnAboutUpdated ->
                        if (evt.about.isNotBlank()) repo.applyServerAbout(evt.about)
                    is LoginEvent.OwnAvatarChanged ->
                        if (!evt.removed) fetchAndStoreAvatar()
                    else -> Unit
                }
            }
        }
        viewModelScope.launch {
            session.authState.collect { state ->
                if (state is LoginEvent.Connected) {
                    repo.retryPendingEdits()
                    fetchAndStoreAvatar()
                    fetchAndStoreUsername()
                }
            }
        }
    }

    private fun fetchAndStoreUsername() {
        // a failed lookup keeps the saved value; a successful empty one means you have none
        viewModelScope.launch { session.fetchOwnUsername().onSuccess { repo.applyServerUsername(it) } }
    }

    private fun fetchAndStoreAvatar() {
        viewModelScope.launch {
            val url = withContext(Dispatchers.IO) {
                runCatching { session.fetchOwnAvatarUrl() }.getOrNull()
            }
            if (!url.isNullOrBlank()) repo.applyServerAvatar(url)
        }
    }

    fun updateName(name: String) { viewModelScope.launch { repo.updateName(name) } }
    fun updateAbout(about: String) { viewModelScope.launch { repo.updateAbout(about) } }

    /** Your own JID, for fetching your full-size photo from the server. */
    val ownJid: String get() = runCatching { session.ownJID() }.getOrDefault("")

    /**
     * Saves and uploads [cropped], a JPEG from the crop screen, then deletes that temp file. With
     * [wholePhoto] it need not be square: it is shrunk to fit and uploaded as it is.
     */
    fun updateAvatar(cropped: File, wholePhoto: Boolean = false) {
        // one photo at a time: a second save would delete the file the first is still uploading
        if (_isSavingAvatar.value) {
            cropped.delete()
            return
        }
        _isSavingAvatar.value = true
        viewModelScope.launch {
            val ok = try {
                repo.updateAvatarFromUri(Uri.fromFile(cropped), wholePhoto)
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { cropped.delete() }
                _isSavingAvatar.value = false
            }
            if (!ok) {
                android.widget.Toast
                    .makeText(getApplication(), str(R.string.ui_couldn_t_use_that_photo), android.widget.Toast.LENGTH_SHORT)
                    .show()
            }
        }
    }
}
