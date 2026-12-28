package com.whatsgo2.app.ui.settings

import com.whatsgo2.app.R

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.*
import com.whatsgo2.app.ui.settings.model.*

object SettingsRegistry {
    var actionHandlers: Map<String, () -> Unit> = emptyMap()

    val categories: List<SettingsCategory> = listOf(
        SettingsCategory(
            id = "privacy", title = R.string.ui_privacy,
            subtitle = R.string.ui_last_seen_online_and_read_receipts, icon = Icons.Filled.Lock
        ),
        SettingsCategory(
            id = "chat", title = R.string.ui_chats,
            subtitle = R.string.ui_chat_preferences_and_conversations, icon = Icons.AutoMirrored.Filled.Chat
        ),
        SettingsCategory(
            id = "storage", title = R.string.ui_storage_data,
            subtitle = R.string.ui_media_downloads_and_storage, icon = Icons.Filled.DataUsage
        ),
        SettingsCategory(
            id = "appearance", title = R.string.ui_appearance,
            subtitle = R.string.ui_theme_colors_and_display, icon = Icons.Filled.Palette
        ),
        SettingsCategory(
            id = "updates", title = R.string.ui_updates,
            subtitle = R.string.ui_app_updates_and_release_channels, icon = Icons.Filled.SystemUpdate
        ),
        SettingsCategory(
            id = "experimental", title = R.string.ui_experimental_settings,
            subtitle = R.string.ui_experimental_settings_subtitle, icon = Icons.Filled.Science
        ),
        SettingsCategory(
            id = "about", title = R.string.about_title,
            subtitle = R.string.about_subtitle, icon = Icons.Filled.Info
        )
    )

    // Appearance settings (dark mode, wallpaper colors, palette, pure black, refresh rate)
    // live in AppearanceSettingsContent and are stored by ThemePreferences.
    val all: List<SettingDefinition> = listOf(
        SettingDefinition(
            id = "read_receipts", type = SettingType.TOGGLE, title = R.string.ui_read_receipts,
            subtitle = R.string.ui_let_others_know_when_you_ve,
            icon = Icons.Filled.DoneAll, categoryId = "privacy", defaultValue = true
        ),
        SettingDefinition(
            id = com.whatsgo2.app.core.RECEIPTS_ON_REPLY_KEY, type = SettingType.TOGGLE, title = R.string.ui_receipts_on_reply,
            subtitle = R.string.ui_receipts_on_reply_body,
            icon = Icons.AutoMirrored.Filled.Reply, categoryId = "privacy", defaultValue = false
        ),
        SettingDefinition(
            id = com.whatsgo2.app.core.PLAYED_RECEIPTS_KEY, type = SettingType.TOGGLE, title = R.string.ui_played_receipts,
            subtitle = R.string.ui_played_receipts_body,
            icon = Icons.Filled.Mic, categoryId = "privacy", defaultValue = true
        ),
        SettingDefinition(
            id = com.whatsgo2.app.core.ANONYMOUS_STATUS_KEY, type = SettingType.TOGGLE, title = R.string.ui_anonymous_status_view,
            subtitle = R.string.ui_anonymous_status_view_body,
            icon = Icons.Filled.VisibilityOff, categoryId = "privacy", defaultValue = false
        ),
        SettingDefinition(
            id = "send_typing_presence", type = SettingType.TOGGLE, title = R.string.ui_send_typing_indicator,
            subtitle = R.string.ui_show_typing_and_audio_recording_status,
            icon = Icons.Filled.Edit, categoryId = "privacy", defaultValue = true
        ),
        SettingDefinition(
            id = "send_online_presence", type = SettingType.TOGGLE, title = R.string.ui_send_online_presence,
            subtitle = R.string.ui_mark_yourself_available_when_connected,
            icon = Icons.Filled.Visibility, categoryId = "privacy", defaultValue = true
        ),
        SettingDefinition(
            id = com.whatsgo2.app.core.LINK_PREVIEWS_KEY, type = SettingType.TOGGLE, title = R.string.ui_link_previews,
            subtitle = R.string.ui_link_previews_body,
            icon = Icons.Filled.Link, categoryId = "privacy", defaultValue = true
        ),
        SettingDefinition(
            id = com.whatsgo2.app.core.background.PUSH_MESSAGES_KEY, type = SettingType.TOGGLE,
            title = R.string.push_setting, subtitle = R.string.push_setting_body,
            icon = Icons.Filled.NotificationsActive, categoryId = "chat", defaultValue = false
        ),
        SettingDefinition(
            id = com.whatsgo2.app.core.background.CHAT_NOTIFICATIONS_KEY, type = SettingType.TOGGLE,
            title = R.string.chat_notifications_setting, subtitle = R.string.chat_notifications_setting_body,
            icon = Icons.Filled.Notifications, categoryId = "chat", defaultValue = true
        ),
        SettingDefinition(
            id = "anti_delete_messages", type = SettingType.TOGGLE, title = R.string.ui_keep_deleted_messages,
            subtitle = R.string.ui_keep_message_content_visible_and_mark,
            icon = Icons.Filled.DeleteOutline, categoryId = "chat", defaultValue = false
        ),
        SettingDefinition(
            id = com.whatsgo2.app.core.EDIT_HISTORY_KEY, type = SettingType.TOGGLE, title = R.string.ui_edit_history,
            subtitle = R.string.ui_edit_history_body,
            icon = Icons.Filled.History, categoryId = "chat", defaultValue = false
        ),
        SettingDefinition(
            id = com.whatsgo2.app.core.FORWARDED_LABEL_KEY, type = SettingType.TOGGLE, title = R.string.ui_label_forwarded_messages,
            subtitle = R.string.ui_label_forwarded_messages_body,
            icon = Icons.AutoMirrored.Filled.Forward, categoryId = "chat", defaultValue = true
        ),
        SettingDefinition(
            id = com.whatsgo2.app.core.VIEW_ONCE_UNLIMITED_KEY, type = SettingType.TOGGLE,
            title = R.string.ui_unlimited_view_once, subtitle = R.string.ui_unlimited_view_once_body,
            icon = Icons.Filled.AllInclusive, categoryId = "chat", defaultValue = true
        ),
        SettingDefinition(
            id = com.whatsgo2.app.core.CALLS_ENABLED_KEY, type = SettingType.TOGGLE,
            title = R.string.ui_allow_calls, subtitle = R.string.ui_allow_calls_body,
            icon = Icons.Filled.Call, categoryId = "experimental", defaultValue = false
        ),
        // the seconds themselves are typed in a field under this toggle, see ExperimentalSecondsField
        SettingDefinition(
            id = com.whatsgo2.app.core.FAKE_VOICE_SECONDS_KEY, type = SettingType.TOGGLE,
            title = R.string.ui_fake_voice_seconds, subtitle = R.string.ui_fake_voice_seconds_body,
            icon = Icons.Filled.Timer, categoryId = "experimental", defaultValue = false
        ),
        SettingDefinition(
            id = com.whatsgo2.app.core.MEDIA_VISIBILITY_KEY, type = SettingType.TOGGLE,
            title = R.string.ui_media_visibility, subtitle = R.string.ui_media_visibility_body,
            icon = Icons.Filled.PhotoLibrary, categoryId = "storage", defaultValue = false
        ),
        SettingDefinition(
            id = "nightly_builds", type = SettingType.TOGGLE, title = R.string.ui_nightly_builds,
            subtitle = R.string.ui_receive_updates_from_nightly_releases_may,
            icon = Icons.Filled.Nightlight, categoryId = "updates", defaultValue = false
        ),
        SettingDefinition(
            id = "check_updates", type = SettingType.ACTION, title = R.string.ui_check_for_updates,
            subtitle = R.string.ui_check_for_app_updates_now,
            icon = Icons.Filled.SystemUpdate, categoryId = "updates"
        )
    )

    fun settingsFor(categoryId: String): List<SettingDefinition> =
        all.filter {
            it.categoryId == categoryId &&
                (com.whatsgo2.app.push.PushSetup.supported || it.id != com.whatsgo2.app.core.background.PUSH_MESSAGES_KEY)
        }

    fun categoryById(id: String): SettingsCategory? =
        categories.firstOrNull { it.id == id }

    val interactive: List<SettingDefinition>
        get() = all
}