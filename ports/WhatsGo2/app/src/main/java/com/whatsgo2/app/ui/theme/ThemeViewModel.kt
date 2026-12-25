package com.whatsgo2.app.ui.theme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class ThemeViewModel(private val prefs: ThemePreferences) : ViewModel() {
    private val _ready = MutableStateFlow(false)
    val ready = _ready.asStateFlow()

    val settings: StateFlow<ThemeSettings> = prefs.settingsFlow.map {
        _ready.value = true
        it
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = ThemeSettings()
    )

    fun setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setDynamicColorEnabled(enabled) }
    }

    fun setDarkModeOption(option: DarkModeOption) {
        viewModelScope.launch { prefs.setDarkModeOption(option) }
    }

    fun setPalette(palette: ColorPalette) {
        viewModelScope.launch { prefs.setPalette(palette) }
    }

    fun setCustomPalette(seed: Int) {
        viewModelScope.launch { prefs.setCustomPalette(seed) }
    }

    fun setPureBlack(enabled: Boolean) {
        viewModelScope.launch { prefs.setPureBlack(enabled) }
    }

    fun setHighRefreshRate(enabled: Boolean) {
        viewModelScope.launch { prefs.setHighRefreshRate(enabled) }
    }

    fun setWallpaper(path: String?) {
        viewModelScope.launch { prefs.setWallpaper(path) }
    }

    fun setWallpaperDim(value: Float) {
        viewModelScope.launch { prefs.setWallpaperDim(value) }
    }

    fun setHomeWallpaper(path: String?) {
        viewModelScope.launch { prefs.setHomeWallpaper(path) }
    }

    fun setHomeWallpaperDim(value: Float) {
        viewModelScope.launch { prefs.setHomeWallpaperDim(value) }
    }

    fun setHomeHideNewChat(enabled: Boolean) {
        viewModelScope.launch { prefs.setHomeHideNewChat(enabled) }
    }

    fun setAvatarStyle(style: AvatarStyle) {
        viewModelScope.launch { prefs.setAvatarStyle(style) }
    }

    fun setHomeArchivedInList(enabled: Boolean) {
        viewModelScope.launch { prefs.setHomeArchivedInList(enabled) }
    }

    fun setHomeTitleAccountName(enabled: Boolean) {
        viewModelScope.launch { prefs.setHomeTitleAccountName(enabled) }
    }

    fun setHomeWallpaperAllTabs(enabled: Boolean) {
        viewModelScope.launch { prefs.setHomeWallpaperAllTabs(enabled) }
    }

    fun setChatPatternEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setChatPatternEnabled(enabled) }
    }

    fun setChatPatternBackground(background: String) {
        viewModelScope.launch { prefs.setChatPatternBackground(background) }
    }

    fun setChatPatternTint(tint: PatternTint) {
        viewModelScope.launch { prefs.setChatPatternTint(tint) }
    }

    fun setChatPatternStrength(value: Float) {
        viewModelScope.launch { prefs.setChatPatternStrength(value) }
    }

    fun setChatPatternAmoled(value: Boolean) {
        viewModelScope.launch { prefs.setChatPatternAmoled(value) }
    }

    fun setChatPatternDim(value: Float) {
        viewModelScope.launch { prefs.setChatPatternDim(value) }
    }

    fun resetChatPattern() {
        viewModelScope.launch { prefs.resetChatPattern() }
    }

    fun setChatWallpaper(jid: String, path: String?) {
        viewModelScope.launch { prefs.setChatWallpaper(jid, path) }
    }

    fun setChatWallpaperDim(jid: String, value: Float) {
        viewModelScope.launch { prefs.setChatWallpaperDim(jid, value) }
    }
}
