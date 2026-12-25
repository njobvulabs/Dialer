package com.whatsgo2.app.ui.home

import com.whatsgo2.app.R

import androidx.annotation.StringRes

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector

import androidx.compose.runtime.Immutable
import com.whatsgo2.app.ui.chat.models.MessageStatus
import com.whatsgo2.app.ui.chat.models.ReplyKind

@Immutable
data class ChatItem(
    val id: String,
    val name: String,
    val lastMessage: String,
    val timestampMs: Long = 0L,
    val unread: Int = 0,
    val isOnline: Boolean = false,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val pinnedAt: Long = 0L,
    val isGroup: Boolean = false,
    val isChannel: Boolean = false,
    val avatarPath: String? = null,
    val lastStatus: MessageStatus? = null,
    val lastMessageDeleted: Boolean = false,
    val isTyping: Boolean = false,
    val previewIcon: PreviewIcon? = null
)

/**
 * The symbol drawn before the words that describe a message in a chat list preview.
 * [at] is its place in the preview text, after any "Name: ". Either a [kind] of media or view once.
 */
@Immutable
data class PreviewIcon(val at: Int, val kind: ReplyKind? = null, val viewOnce: Boolean = false)

enum class TopTab(@StringRes val labelRes: Int) {
    ALL(R.string.ui_all),
    CHATS(R.string.ui_chats),
    GROUPS(R.string.ui_groups),
    UNREAD(R.string.ui_unread),
}

enum class BottomDest(@StringRes val labelRes: Int, val icon: ImageVector, val filledIcon: ImageVector) {
    CHATS(R.string.ui_chats, Icons.Outlined.ChatBubbleOutline, Icons.Filled.ChatBubble),
    UPDATES(R.string.ui_updates, Icons.Outlined.DynamicFeed, Icons.Filled.DynamicFeed),
    CALLS(R.string.ui_calls, Icons.Outlined.Call, Icons.Filled.Call),
    SETTINGS(R.string.ui_settings, Icons.Outlined.Settings, Icons.Filled.Settings)
}
