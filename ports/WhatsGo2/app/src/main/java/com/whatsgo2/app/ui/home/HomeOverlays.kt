package com.whatsgo2.app.ui.home

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.chat.ConversationScreen
import com.whatsgo2.app.ui.chat.models.MediaType
import com.whatsgo2.app.ui.theme.ThemeViewModel
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialNoBounce
import com.whatsgo2.app.ui.user.ProfileSettingsScreen
import java.io.Serializable

/** The chat drawn over the home screen. Serializable so it survives rotation and process death. */
data class OpenChat(
    val jid: String,
    val name: String,
    val avatarPath: String? = null,
    val channel: Boolean = false
) : Serializable

@Composable
internal fun ProfileSettingsOverlay(
    visible: Boolean,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(spatialNoBounce()) { it } + fadeIn(effectsDefault()),
        exit = slideOutHorizontally(spatialNoBounce()) { it } + fadeOut(effectsDefault()),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            SettingsCategoryTopBar(title = stringResource(R.string.ui_profile), onBack = onDismiss)
            ProfileSettingsScreen(onBack = onDismiss)
        }
    }
}

/** The conversation, sliding over the home screen, which stays still underneath. */
@Composable
internal fun ConversationOverlay(
    chat: OpenChat?,
    onBack: () -> Unit,
    onOpenMedia: (MediaType, String) -> Unit,
    onOpenChat: (jid: String, name: String, avatarPath: String?) -> Unit,
    onOpenStatus: (String, Boolean) -> Unit = { _, _ -> },
    themeViewModel: ThemeViewModel
) {
    // Keep showing the last chat while it slides out after chat becomes null.
    var lastChat by remember { mutableStateOf(chat) }
    SideEffect { if (chat != null) lastChat = chat }
    val currentChat by rememberUpdatedState(chat)
    var showSettings by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(chat == null) { if (chat == null) showSettings = false }

    AnimatedVisibility(
        visible = chat != null,
        enter = slideInHorizontally(spatialNoBounce()) { it } + fadeIn(effectsFast()),
        exit = slideOutHorizontally(spatialNoBounce()) { it } + fadeOut(effectsFast()),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) { detectTapGestures { } }   // keep touches off the home screen
        ) {
            (chat ?: lastChat)?.let { shown ->
                key(shown.jid) {
                    LayerViewModels(shown.jid, isStillOpen = { currentChat?.jid == shown.jid }) {
                        ConversationScreen(
                            chatJid = shown.jid,
                            contactName = shown.name,
                            contactStatus = if (shown.channel) stringResource(R.string.ui_channel) else "",
                            contactAvatarPath = shown.avatarPath,
                            isChannel = shown.channel,
                            isVisible = chat != null,
                            themeViewModel = themeViewModel,
                            onOpenMedia = onOpenMedia,
                            onOpenChat = onOpenChat,
                            onOpenStatus = onOpenStatus,
                            onChatScreenSettings = { showSettings = true },
                            onBack = onBack
                        )
                    }
                }
            }
            // composed after the chat, so back closes the settings first
            AppearanceShortcutLayer(com.whatsgo2.app.ui.theme.AppearanceScreen.CHAT, showSettings) { showSettings = false }
        }
    }
}
