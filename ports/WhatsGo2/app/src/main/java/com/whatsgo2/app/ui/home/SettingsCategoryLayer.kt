package com.whatsgo2.app.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.settings.SettingsCategoryContent
import com.whatsgo2.app.ui.settings.SettingsRegistry
import com.whatsgo2.app.ui.theme.AppearanceScreen
import com.whatsgo2.app.ui.theme.AppearanceScreenContent
import com.whatsgo2.app.ui.theme.PredictiveBackLayer

private class LastCategory { var id: String? = null }
private class LastScreen { var value: AppearanceScreen? = null }

/** Category screen (top bar + content) drawn above the settings hub with predictive back. */
@Composable
internal fun SettingsCategoryLayer(categoryId: String?, onBack: () -> Unit) {
    // Keep showing the last category while the exit animation runs after categoryId becomes null.
    val last = remember { LastCategory() }
    SideEffect { if (categoryId != null) last.id = categoryId }
    val shown = categoryId ?: last.id

    var screen by rememberSaveable { mutableStateOf<AppearanceScreen?>(null) }
    val lastScreen = remember { LastScreen() }
    SideEffect { screen?.let { lastScreen.value = it } }
    LaunchedEffect(categoryId) { if (categoryId == null) screen = null }

    PredictiveBackLayer(visible = categoryId != null, onBack = onBack) {
        shown?.let { id ->
            Column(Modifier.fillMaxSize()) {
                SettingsCategoryTopBar(
                    title = stringResource(SettingsRegistry.categoryById(id)?.title ?: R.string.ui_settings),
                    onBack = onBack
                )
                Box(Modifier.weight(1f).fillMaxSize()) {
                    SettingsCategoryContent(categoryId = id, onOpenAppearanceScreen = { screen = it })
                }
            }
        }
    }

    // Composed after the category layer, so back closes this one first.
    PredictiveBackLayer(visible = screen != null, onBack = { screen = null }) {
        (screen ?: lastScreen.value)?.let { open ->
            Column(Modifier.fillMaxSize()) {
                SettingsCategoryTopBar(title = stringResource(open.titleRes), onBack = { screen = null })
                Box(Modifier.weight(1f).fillMaxSize()) { AppearanceScreenContent(open) }
            }
        }
    }
}

/** One Appearance screen on its own, for the shortcuts in the home and chat menus. */
@Composable
internal fun AppearanceShortcutLayer(screen: AppearanceScreen, visible: Boolean, onBack: () -> Unit) {
    PredictiveBackLayer(visible = visible, onBack = onBack) {
        Column(Modifier.fillMaxSize()) {
            SettingsCategoryTopBar(title = stringResource(screen.titleRes), onBack = onBack)
            Box(Modifier.weight(1f).fillMaxSize()) { AppearanceScreenContent(screen) }
        }
    }
}
