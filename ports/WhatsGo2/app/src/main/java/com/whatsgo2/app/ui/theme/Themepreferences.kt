package com.whatsgo2.app.ui.theme

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.compose.ui.graphics.toArgb
import androidx.datastore.preferences.core.stringPreferencesKey
import com.whatsgo2.app.data.appSettingsDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class DarkModeOption { SYSTEM, LIGHT, DARK }

/** The outline of profile photos in the chat list. */
enum class AvatarStyle { CIRCLE, SQUIRCLE, COOKIE, CLOVER }

data class ThemeSettings(
    val dynamicColorEnabled: Boolean = false,
    val darkModeOption: DarkModeOption = DarkModeOption.SYSTEM,
    val palette: ColorPalette = ColorPalette.WHATSGO,
    /** The colour picked for [ColorPalette.CUSTOM], as ARGB. */
    val customSeed: Int = DEFAULT_SEED.toArgb(),
    val pureBlack: Boolean = false,
    val highRefreshRate: Boolean = false,
    /** Absolute file path to a wallpaper image copied into app filesDir, or null for none. */
    val wallpaperUri: String? = null,
    /** Alpha of the scrim drawn over the wallpaper. 0f = fully visible, 1f = fully opaque. */
    val wallpaperDim: Float = 0.6f,
    /** Same as [wallpaperUri] and [wallpaperDim], for the chat list on the home screen. */
    val homeWallpaperUri: String? = null,
    val homeWallpaperDim: Float = 0.6f,
    /** Draws the home wallpaper behind every home tab, not just the chat list. */
    val homeWallpaperAllTabs: Boolean = true,
    /** Titles the chat list with your WhatsApp name instead of the app's. */
    val homeTitleAccountName: Boolean = false,
    val homeHideNewChat: Boolean = false,
    val avatarStyle: AvatarStyle = AvatarStyle.CIRCLE,
    /** Archived chats open from a row above the list instead of the title bar's icon. */
    val homeArchivedInList: Boolean = false,
    /** Chats with their own wallpaper, by chat JID. Others use [wallpaperUri]. */
    val chatWallpapers: Map<String, ChatWallpaper> = emptyMap(),
    /** The doodle pattern for chats, over a colour or gradient. Chats with their own wallpaper keep it. */
    val chatPattern: ChatPattern = ChatPattern()
)

/** One chat's own wallpaper; the fields mean the same as in [ThemeSettings]. */
data class ChatWallpaper(val uri: String, val dim: Float)

private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
private val KEY_DARK_MODE = stringPreferencesKey("dark_mode")
private val KEY_PALETTE = stringPreferencesKey("color_palette")
private val KEY_CUSTOM_SEED = intPreferencesKey("custom_palette_seed")
private val KEY_PURE_BLACK = booleanPreferencesKey("pure_black")
private val KEY_HIGH_REFRESH = booleanPreferencesKey("high_refresh_rate")
private val KEY_WALLPAPER = stringPreferencesKey("chat_wallpaper")
private val KEY_WALLPAPER_DIM = floatPreferencesKey("chat_wallpaper_dim")
private val KEY_HOME_WALLPAPER = stringPreferencesKey("home_wallpaper")
private val KEY_HOME_WALLPAPER_DIM = floatPreferencesKey("home_wallpaper_dim")
private val KEY_HOME_WALLPAPER_ALL_TABS = booleanPreferencesKey("home_wallpaper_all_tabs")
private val KEY_HOME_HIDE_NEW_CHAT = booleanPreferencesKey("home_hide_new_chat")
private val KEY_AVATAR_STYLE = stringPreferencesKey("avatar_style")
private val KEY_HOME_ARCHIVED_IN_LIST = booleanPreferencesKey("home_archived_in_list")
private val KEY_HOME_TITLE_ACCOUNT_NAME = booleanPreferencesKey("home_title_account_name")
private val KEY_PATTERN_ENABLED = booleanPreferencesKey("chat_pattern_enabled")
private val KEY_PATTERN_BACKGROUND = stringPreferencesKey("chat_pattern_background")
private val KEY_PATTERN_TINT = stringPreferencesKey("chat_pattern_tint")
private val KEY_PATTERN_STRENGTH = floatPreferencesKey("chat_pattern_strength")
private val KEY_PATTERN_DIM = floatPreferencesKey("chat_pattern_dim")
private val KEY_PATTERN_AMOLED = booleanPreferencesKey("chat_pattern_amoled")

// Per-chat keys are one of these prefixes followed by the chat JID.
private const val CHAT_WALLPAPER_PREFIX = "wallpaper_for:"
private const val CHAT_WALLPAPER_DIM_PREFIX = "wallpaper_dim_for:"
private fun chatWallpaperKey(jid: String) = stringPreferencesKey(CHAT_WALLPAPER_PREFIX + jid)
private fun chatWallpaperDimKey(jid: String) = floatPreferencesKey(CHAT_WALLPAPER_DIM_PREFIX + jid)

private fun Preferences.chatWallpapers(): Map<String, ChatWallpaper> = buildMap {
    for ((key, value) in asMap()) {
        if (!key.name.startsWith(CHAT_WALLPAPER_PREFIX) || value !is String || value.isBlank()) continue
        val jid = key.name.removePrefix(CHAT_WALLPAPER_PREFIX)
        put(jid, ChatWallpaper(value, this@chatWallpapers[chatWallpaperDimKey(jid)] ?: 0.6f))
    }
}

class ThemePreferences(private val context: Context) {
    private val ds: DataStore<Preferences> = context.appSettingsDataStore

    val settingsFlow: Flow<ThemeSettings> = ds.data.map { prefs ->
        ThemeSettings(
            dynamicColorEnabled = prefs[KEY_DYNAMIC_COLOR] ?: false,
            darkModeOption = prefs[KEY_DARK_MODE]?.let { prefValue ->
                runCatching { DarkModeOption.valueOf(prefValue.uppercase()) }.getOrNull()
            } ?: DarkModeOption.SYSTEM,
            palette = ColorPalette.fromKey(prefs[KEY_PALETTE]),
            customSeed = prefs[KEY_CUSTOM_SEED] ?: DEFAULT_SEED.toArgb(),
            pureBlack = prefs[KEY_PURE_BLACK] ?: false,
            highRefreshRate = prefs[KEY_HIGH_REFRESH] ?: false,
            wallpaperUri = prefs[KEY_WALLPAPER]?.takeIf { it.isNotBlank() },
            wallpaperDim = prefs[KEY_WALLPAPER_DIM] ?: 0.6f,
            homeWallpaperUri = prefs[KEY_HOME_WALLPAPER]?.takeIf { it.isNotBlank() },
            homeWallpaperDim = prefs[KEY_HOME_WALLPAPER_DIM] ?: 0.6f,
            homeWallpaperAllTabs = prefs[KEY_HOME_WALLPAPER_ALL_TABS] ?: true,
            homeTitleAccountName = prefs[KEY_HOME_TITLE_ACCOUNT_NAME] ?: false,
            homeHideNewChat = prefs[KEY_HOME_HIDE_NEW_CHAT] ?: false,
            avatarStyle = AvatarStyle.entries.firstOrNull { it.name == prefs[KEY_AVATAR_STYLE] } ?: AvatarStyle.CIRCLE,
            homeArchivedInList = prefs[KEY_HOME_ARCHIVED_IN_LIST] ?: false,
            chatWallpapers = prefs.chatWallpapers(),
            chatPattern = ChatPattern(
                enabled = prefs[KEY_PATTERN_ENABLED] ?: true,
                background = prefs[KEY_PATTERN_BACKGROUND] ?: ChatPattern.DEFAULT_BACKGROUND,
                tint = prefs[KEY_PATTERN_TINT]?.let { name -> PatternTint.entries.firstOrNull { it.name == name } } ?: PatternTint.AUTO,
                strength = (prefs[KEY_PATTERN_STRENGTH] ?: ChatPattern.DEFAULT_STRENGTH).coerceIn(0f, 1f),
                dim = (prefs[KEY_PATTERN_DIM] ?: ChatPattern.DEFAULT_DIM).coerceIn(0f, 1f),
                amoled = prefs[KEY_PATTERN_AMOLED] ?: false
            )
        )
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        ds.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setDarkModeOption(option: DarkModeOption) {
        ds.edit { it[KEY_DARK_MODE] = option.name.lowercase() }
    }

    suspend fun setPalette(palette: ColorPalette) {
        ds.edit {
            it[KEY_PALETTE] = palette.name.lowercase()
            it[KEY_DYNAMIC_COLOR] = false
        }
    }

    /** Switches to the custom palette, built from [seed]. */
    suspend fun setCustomPalette(seed: Int) {
        ds.edit {
            it[KEY_CUSTOM_SEED] = seed
            it[KEY_PALETTE] = ColorPalette.CUSTOM.name.lowercase()
            it[KEY_DYNAMIC_COLOR] = false
        }
    }

    suspend fun setPureBlack(enabled: Boolean) {
        ds.edit { it[KEY_PURE_BLACK] = enabled }
    }

    suspend fun setHighRefreshRate(enabled: Boolean) {
        ds.edit { it[KEY_HIGH_REFRESH] = enabled }
    }

    suspend fun setWallpaper(path: String?) {
        ds.edit { prefs ->
            if (path.isNullOrBlank()) prefs.remove(KEY_WALLPAPER)
            else prefs[KEY_WALLPAPER] = path
        }
    }

    suspend fun setWallpaperDim(value: Float) {
        ds.edit { it[KEY_WALLPAPER_DIM] = value.coerceIn(0f, 1f) }
    }

    suspend fun setHomeWallpaper(path: String?) {
        ds.edit { prefs ->
            if (path.isNullOrBlank()) prefs.remove(KEY_HOME_WALLPAPER)
            else prefs[KEY_HOME_WALLPAPER] = path
        }
    }

    suspend fun setHomeWallpaperDim(value: Float) {
        ds.edit { it[KEY_HOME_WALLPAPER_DIM] = value.coerceIn(0f, 1f) }
    }

    suspend fun setHomeHideNewChat(enabled: Boolean) {
        ds.edit { it[KEY_HOME_HIDE_NEW_CHAT] = enabled }
    }

    suspend fun setAvatarStyle(style: AvatarStyle) {
        ds.edit { it[KEY_AVATAR_STYLE] = style.name }
    }

    suspend fun setHomeArchivedInList(enabled: Boolean) {
        ds.edit { it[KEY_HOME_ARCHIVED_IN_LIST] = enabled }
    }

    suspend fun setHomeTitleAccountName(enabled: Boolean) {
        ds.edit { it[KEY_HOME_TITLE_ACCOUNT_NAME] = enabled }
    }

    suspend fun setHomeWallpaperAllTabs(enabled: Boolean) {
        ds.edit { it[KEY_HOME_WALLPAPER_ALL_TABS] = enabled }
    }

    /** A null [path] removes the chat's own wallpaper and its dim. */
    suspend fun setChatWallpaper(jid: String, path: String?) {
        ds.edit { prefs ->
            if (path.isNullOrBlank()) {
                prefs.remove(chatWallpaperKey(jid))
                prefs.remove(chatWallpaperDimKey(jid))
            } else prefs[chatWallpaperKey(jid)] = path
        }
    }

    suspend fun setChatWallpaperDim(jid: String, value: Float) {
        ds.edit { it[chatWallpaperDimKey(jid)] = value.coerceIn(0f, 1f) }
    }

    suspend fun setChatPatternEnabled(enabled: Boolean) {
        ds.edit { it[KEY_PATTERN_ENABLED] = enabled }
    }

    suspend fun setChatPatternBackground(background: String) {
        ds.edit { it[KEY_PATTERN_BACKGROUND] = background }
    }

    suspend fun setChatPatternTint(tint: PatternTint) {
        ds.edit { it[KEY_PATTERN_TINT] = tint.name }
    }

    suspend fun setChatPatternStrength(value: Float) {
        ds.edit { it[KEY_PATTERN_STRENGTH] = value.coerceIn(0f, 1f) }
    }

    suspend fun setChatPatternAmoled(value: Boolean) {
        ds.edit { it[KEY_PATTERN_AMOLED] = value }
    }

    suspend fun setChatPatternDim(value: Float) {
        ds.edit { it[KEY_PATTERN_DIM] = value.coerceIn(0f, 1f) }
    }

    /** Goes back to the default backdrop, doodle colour, strength and dim; whether it is on stays as it was. */
    suspend fun resetChatPattern() {
        ds.edit {
            it.remove(KEY_PATTERN_BACKGROUND)
            it.remove(KEY_PATTERN_TINT)
            it.remove(KEY_PATTERN_STRENGTH)
            it.remove(KEY_PATTERN_DIM)
            it.remove(KEY_PATTERN_AMOLED)
        }
    }
}
