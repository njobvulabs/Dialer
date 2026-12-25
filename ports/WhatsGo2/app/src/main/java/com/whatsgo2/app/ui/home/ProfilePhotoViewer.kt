package com.whatsgo2.app.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.whatsgo2.app.ui.components.PersonPhotoContent
import com.whatsgo2.app.ui.theme.PredictiveBackLayer


@Composable
internal fun ProfilePhotoViewer(chat: ChatItem?, onDismiss: () -> Unit) {
    var last by remember { mutableStateOf<ChatItem?>(null) }
    if (chat != null) last = chat
    PredictiveBackLayer(visible = chat != null, onBack = onDismiss) {
        last?.let { item -> PersonPhotoContent(item.id, item.name, item.avatarPath, onDismiss) }
    }
}
