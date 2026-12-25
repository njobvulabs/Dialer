package com.whatsgo2.app.ui.settings.model

import androidx.annotation.StringRes

import androidx.compose.ui.graphics.vector.ImageVector

enum class SettingType {
    TOGGLE,
    SINGLE_SELECT,
    ACTION
}

data class SelectOption(
    val key: String,
    @StringRes val label: Int,
    val icon: ImageVector? = null
)

data class SettingDefinition(
    val id: String,
    val type: SettingType,
    @StringRes val title: Int,
    @StringRes val subtitle: Int = 0,
    val icon: ImageVector? = null,
    val categoryId: String = "",

    val defaultValue: Boolean = false,
    val enabledIf: (() -> Boolean)? = null,
    /** Id of a toggle that must be on for this one to be usable; this one shows [disabledSubtitle] until then. */
    val dependsOn: String = "",
    @StringRes val disabledSubtitle: Int = 0,

    val options: List<SelectOption> = emptyList(),
    val defaultOptionKey: String = "",

    val isDestructive: Boolean = false
)

data class SettingsCategory(
    val id: String,
    @StringRes val title: Int,
    @StringRes val subtitle: Int,
    val icon: ImageVector,
    val route: String = "settings/$id"
)