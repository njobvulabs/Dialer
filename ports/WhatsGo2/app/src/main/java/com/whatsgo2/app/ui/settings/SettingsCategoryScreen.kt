package com.whatsgo2.app.ui.settings

import com.whatsgo2.app.ui.components.rememberGalleryAccess
import com.whatsgo2.app.core.CALLS_ENABLED_KEY
import com.whatsgo2.app.core.MEDIA_VISIBILITY_KEY
import androidx.compose.ui.res.stringResource
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.settings.components.BlockedSettingNotice
import com.whatsgo2.app.core.BROWSER_LOGIN_KEY
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.whatsgo2.app.core.background.BACKGROUND_MESSAGES_KEY
import com.whatsgo2.app.core.background.ConnectionService
import com.whatsgo2.app.core.VIEW_ONCE_UNLIMITED_KEY
import com.whatsgo2.app.ui.calls.BrowserLoginNoticeDialog
import com.whatsgo2.app.ui.calls.CallsNoticeDialog
import androidx.compose.runtime.saveable.rememberSaveable
import com.whatsgo2.app.di.appViewModel

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.ui.settings.components.ActionCard
import com.whatsgo2.app.ui.settings.components.SingleSelectCard
import com.whatsgo2.app.ui.settings.components.ToggleCard
import com.whatsgo2.app.ui.settings.model.SettingType
import com.whatsgo2.app.ui.theme.AppearanceScreen
import com.whatsgo2.app.ui.theme.AppearanceSettingsContent

@Composable
fun SettingsCategoryContent(
    categoryId: String,
    onOpenAppearanceScreen: (AppearanceScreen) -> Unit,
    viewModel: SettingsViewModel = appViewModel()
) {
    // Appearance is backed by ThemePreferences (palette, pure black, refresh rate), not the generic registry.
    if (categoryId == "appearance") {
        AppearanceSettingsContent(onOpenScreen = onOpenAppearanceScreen)
        return
    }

    if (categoryId == "about") {
        AboutContent()
        return
    }

    val settings = SettingsRegistry.settingsFor(categoryId)
    val toggles by viewModel.toggles.collectAsStateWithLifecycle()
    val selects by viewModel.selects.collectAsStateWithLifecycle()

    val withGalleryAccess = rememberGalleryAccess()
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* the connection stays up either way; only the notifications are hidden */ }
    var showCallsNotice by rememberSaveable { mutableStateOf(false) }
    if (showCallsNotice) CallsNoticeDialog(onDismiss = { showCallsNotice = false })
    var showBrowserNotice by rememberSaveable { mutableStateOf(false) }
    if (showBrowserNotice) BrowserLoginNoticeDialog(onDismiss = { showBrowserNotice = false })

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 120.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        if (categoryId == "storage") {
            AutoDownloadCard(
                enabled = { key -> toggles[key] ?: AutoDownload.default(key) },
                onChange = viewModel::setToggle
            )
            if (settings.isNotEmpty()) Spacer(Modifier.height(16.dp))
        }
        if (categoryId == "privacy") {
            val privacy by viewModel.privacy.collectAsStateWithLifecycle()
            val saveFailed by viewModel.privacySaveFailed.collectAsStateWithLifecycle()
            // read fresh each time the screen opens, so changes made on the phone show up
            LaunchedEffect(Unit) { viewModel.loadPrivacy() }
            PrivacyAudienceCard(
                state = privacy,
                saveFailed = saveFailed,
                onRetry = viewModel::loadPrivacy,
                onChange = viewModel::setPrivacy
            )
            if (settings.isNotEmpty()) Spacer(Modifier.height(16.dp))
        }
        val fakeSecondsOn = categoryId == "experimental" &&
            (toggles[com.whatsgo2.app.core.FAKE_VOICE_SECONDS_KEY] ?: false)
        val rows = settings.size + if (fakeSecondsOn) 1 else 0
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            settings.forEachIndexed { i, def ->
                when (def.type) {
                    SettingType.TOGGLE -> ToggleCard(
                        def = def,
                        checked = toggles[def.id] ?: def.defaultValue,
                        onCheckedChange = { on ->
                            when {
                                def.id == BACKGROUND_MESSAGES_KEY -> {
                                    viewModel.setToggle(def.id, on)
                                    if (on) {
                                        if (Build.VERSION.SDK_INT >= 33) {
                                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        ConnectionService.start(context)
                                    } else ConnectionService.stop(context)
                                }
                                on && def.id == MEDIA_VISIBILITY_KEY ->
                                    withGalleryAccess { viewModel.setToggle(def.id, true) }
                                def.id == CALLS_ENABLED_KEY -> {
                                    viewModel.setCallsEnabled(on)
                                    if (on) showCallsNotice = true
                                }
                                // calls only connect as a browser, so they go off together
                                !on && def.id == BROWSER_LOGIN_KEY -> viewModel.setCallsEnabled(false)
                                else -> {
                                    viewModel.setToggle(def.id, on)
                                    if (on && def.id == BROWSER_LOGIN_KEY) showBrowserNotice = true
                                }
                            }
                        },
                        dependencyMet = def.dependsOn.isEmpty() || (toggles[def.dependsOn] ?: false),
                        index = i, count = rows,
                        footer = {
                            if (def.id == VIEW_ONCE_UNLIMITED_KEY && toggles[BROWSER_LOGIN_KEY] == true) {
                                BlockedSettingNotice(
                                    text = stringResource(R.string.ui_view_once_blocked),
                                    action = stringResource(R.string.ui_view_once_blocked_fix),
                                    onAction = { viewModel.setCallsEnabled(false) }
                                )
                            }
                        }
                    )
                    SettingType.SINGLE_SELECT -> SingleSelectCard(
                        def = def,
                        selectedKey = selects[def.id] ?: def.defaultOptionKey,
                        onOptionSelected = { viewModel.setSelect(def.id, it) },
                        index = i, count = rows
                    )
                    SettingType.ACTION -> ActionCard(
                        def = def,
                        onClick = { SettingsRegistry.actionHandlers[def.id]?.invoke() },
                        index = i, count = rows
                    )
                }
            }
            if (fakeSecondsOn) {
                val seconds by viewModel.fakeVoiceSeconds.collectAsStateWithLifecycle()
                FakeVoiceSecondsField(
                    value = seconds, onValueChange = viewModel::setFakeVoiceSeconds,
                    index = settings.size, count = rows
                )
            }
        }
    }
}