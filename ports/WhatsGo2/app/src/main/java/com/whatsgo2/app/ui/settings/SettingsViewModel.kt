package com.whatsgo2.app.ui.settings

import androidx.lifecycle.ViewModel
import com.whatsgo2.app.core.ChatSession
import com.whatsgo2.app.core.setCallsEnabled
import androidx.lifecycle.viewModelScope
import com.whatsgo2.app.data.SettingsRepository
import com.whatsgo2.app.ui.settings.model.SettingType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The privacy choices kept on the WhatsApp server, as last read from it. */
sealed interface PrivacyState {
    data object Loading : PrivacyState
    data object Failed : PrivacyState
    data class Loaded(val values: Map<String, String>) : PrivacyState
}

class SettingsViewModel(
    private val repo: SettingsRepository,
    private val session: () -> ChatSession
) : ViewModel() {

    private val _toggles = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val toggles: StateFlow<Map<String, Boolean>> = _toggles.asStateFlow()

    private val _selects = MutableStateFlow<Map<String, String>>(emptyMap())
    val selects: StateFlow<Map<String, String>> = _selects.asStateFlow()

    /** The digits typed for the custom voice note length. */
    private val _fakeVoiceSeconds = MutableStateFlow("")
    val fakeVoiceSeconds: StateFlow<String> = _fakeVoiceSeconds.asStateFlow()

    fun setFakeVoiceSeconds(text: String) {
        val digits = text.filter { it.isDigit() }.take(10)
        _fakeVoiceSeconds.value = digits
        viewModelScope.launch { repo.setString(com.whatsgo2.app.core.FAKE_VOICE_SECONDS_VALUE_KEY, digits) }
    }

    private val _privacy = MutableStateFlow<PrivacyState>(PrivacyState.Loading)
    val privacy: StateFlow<PrivacyState> = _privacy.asStateFlow()

    /** True after a change could not be saved, until the next one is tried. */
    private val _privacySaveFailed = MutableStateFlow(false)
    val privacySaveFailed: StateFlow<Boolean> = _privacySaveFailed.asStateFlow()

    fun loadPrivacy() {
        if (_privacy.value is PrivacyState.Failed) _privacy.value = PrivacyState.Loading
        viewModelScope.launch {
            _privacy.value = runCatching { session().privacySettings() }
                .fold({ PrivacyState.Loaded(it) }, { PrivacyState.Failed })
        }
    }

    /** Shows the new choice straight away and puts the old one back if the server refuses it. */
    fun setPrivacy(name: String, value: String) {
        val before = (_privacy.value as? PrivacyState.Loaded)?.values ?: return
        if (before[name] == value) return
        _privacySaveFailed.value = false
        _privacy.value = PrivacyState.Loaded(before + (name to value))
        viewModelScope.launch {
            runCatching { session().setPrivacySetting(name, value) }.onFailure {
                _privacySaveFailed.value = true
                (_privacy.value as? PrivacyState.Loaded)?.let { now ->
                    _privacy.value = PrivacyState.Loaded(now.values + (name to (before[name] ?: "")))
                }
            }
        }
    }

    init {
        viewModelScope.launch {
            _fakeVoiceSeconds.value = repo.getString(com.whatsgo2.app.core.FAKE_VOICE_SECONDS_VALUE_KEY, "")
        }
        AutoDownload.keys.forEach { key ->
            viewModelScope.launch {
                repo.observeBoolean(key, AutoDownload.default(key)).collect { v -> _toggles.update { it + (key to v) } }
            }
        }
        SettingsRegistry.interactive.forEach { def ->
            viewModelScope.launch {
                when (def.type) {
                    SettingType.TOGGLE ->
                        repo.observeBoolean(def.id, def.defaultValue).collect { v ->
                            _toggles.update { it + (def.id to v) }
                        }
                    SettingType.SINGLE_SELECT ->
                        repo.observeString(def.id, def.defaultOptionKey).collect { v ->
                            _selects.update { it + (def.id to v) }
                        }
                    else -> {}
                }
            }
        }
    }

    fun setToggle(id: String, value: Boolean) {
        viewModelScope.launch {
            repo.setBoolean(id, value)
            // Read receipts and "when I reply" are two ways of the same thing, so turning one on turns the other off
            if (value && id == com.whatsgo2.app.core.RECEIPTS_ON_REPLY_KEY) repo.setBoolean("read_receipts", false)
            if (value && id == "read_receipts") repo.setBoolean(com.whatsgo2.app.core.RECEIPTS_ON_REPLY_KEY, false)
            if (id == "send_online_presence") {
                session().refreshPresence()
            }
        }
    }

    /** Calls and the browser login they need go on and off together. */
    fun setCallsEnabled(on: Boolean) {
        viewModelScope.launch { repo.setCallsEnabled(on) }
    }

    fun setSelect(id: String, key: String) {
        viewModelScope.launch { repo.setString(id, key) }
    }
}