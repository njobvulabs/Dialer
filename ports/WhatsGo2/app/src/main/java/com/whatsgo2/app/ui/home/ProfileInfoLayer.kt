package com.whatsgo2.app.ui.home


import com.whatsgo2.app.ui.group.GroupInfoScreen
import com.whatsgo2.app.R

import com.whatsgo2.app.di.appViewModel

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whatsgo2.app.ui.theme.GroupedItem
import com.whatsgo2.app.ui.theme.MorphCard
import com.whatsgo2.app.ui.theme.PredictiveBackLayer
import com.whatsgo2.app.ui.theme.SettingsSectionLabel

/** Contact info / Group info. Slides over the home screen with predictive back. */
@Composable
internal fun ProfileInfoLayer(
    chat: ChatItem?,
    onDismiss: () -> Unit,
    onOpenPhoto: (ChatItem) -> Unit,
    onMessage: (ChatItem) -> Unit
) {
    var last by remember { mutableStateOf<ChatItem?>(null) }
    if (chat != null) last = chat

    PredictiveBackLayer(visible = chat != null, onBack = onDismiss) {
        last?.let { c ->
            if (c.isGroup) {
                GroupInfoScreen(
                    jid = c.id, fallbackName = c.name, fallbackAvatar = c.avatarPath, onBack = onDismiss,
                    onMessageGroup = { onMessage(c) }, onOpenChat = onMessage
                )
            } else Column(Modifier.fillMaxSize()) {
                SettingsCategoryTopBar(title = stringResource(R.string.ui_contact_info), onBack = onDismiss)
                InfoContent(c, onOpenPhoto, onMessage)
            }
        }
    }
}

@Composable
private fun InfoContent(chat: ChatItem, onOpenPhoto: (ChatItem) -> Unit, onMessage: (ChatItem) -> Unit) {
    val viewModel: ProfileInfoViewModel = appViewModel(key = "profile-info:${chat.id}")
    val photos = rememberProfilePhotos(chat.id, chat.avatarPath)
    LaunchedEffect(chat.id) { viewModel.load(chat) }
    val info by viewModel.info.collectAsStateWithLifecycle()
    val about = info.about
    val phone = info.phone
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // hero: the single expressive moment on this screen
        item {
            MorphCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(
                    Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ProfileHero(chat = chat, photos = photos, size = 120.dp, onClick = { onOpenPhoto(chat) })
                    Spacer(Modifier.height(16.dp))
                    Text(
                        chat.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    if (phone.isNotBlank()) {
                        Text(phone, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(16.dp))
                    FilledTonalButton(onClick = { onMessage(chat) }) {
                        Icon(Icons.Filled.ChatBubble, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 4.dp))
                        Text(stringResource(com.whatsgo2.app.R.string.ui_message))
                    }
                }
            }
        }

        if (about.isNotBlank()) {
            item { Spacer(Modifier.height(12.dp)); SettingsSectionLabel(stringResource(R.string.ui_about)) }
            item { GroupedItem { Text(about, style = MaterialTheme.typography.bodyLarge) } }
        }
        if (phone.isNotBlank()) {
            item { Spacer(Modifier.height(12.dp)); SettingsSectionLabel(stringResource(R.string.ui_phone)) }
            item { GroupedItem { Text(phone, style = MaterialTheme.typography.bodyLarge) } }
        }
    }
}
