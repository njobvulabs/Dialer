package com.whatsgo2.app.ui.home

import androidx.compose.material.icons.filled.SelectAll
import com.whatsgo2.app.ui.theme.WallpaperBackground
import androidx.compose.runtime.saveable.rememberSaveable

import com.whatsgo2.app.ui.components.ConfirmDialog
import com.whatsgo2.app.ui.components.SelectionAction
import com.whatsgo2.app.ui.components.SelectionBar
import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource
import com.whatsgo2.app.ui.theme.spatialFast
import com.whatsgo2.app.ui.theme.spatialDefault
import com.whatsgo2.app.ui.theme.spatialNoBounce
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.GroupButton
import com.whatsgo2.app.ui.theme.topBarModeTransition
import com.whatsgo2.app.ui.theme.effectsDefault

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Selection actions, 56dp tall. Embedded in ChatTopBar title slot and in SelectionTopBar. */
@Composable
internal fun SelectionActionsRow(
    count: Int,
    showPin: Boolean,
    allPinned: Boolean,
    archiveMode: Boolean,
    onClose: () -> Unit,
    onPin: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    /** Adds a three-dot menu with "Select all" when given. */
    onSelectAll: (() -> Unit)? = null
) {
    val overflow = onSelectAll?.let {
        listOf(SelectionAction(Icons.Filled.SelectAll, stringResource(R.string.ui_select_all), it))
    }.orEmpty()
    val actions = buildList {
        if (showPin) add(
            SelectionAction(
                if (allPinned) Icons.Outlined.PushPin else Icons.Filled.PushPin,
                if (allPinned) stringResource(R.string.ui_unpin_chat) else stringResource(R.string.ui_pin_chat),
                onPin, active = allPinned
            )
        )
        add(
            SelectionAction(
                if (archiveMode) Icons.Filled.Unarchive else Icons.Filled.Archive,
                if (archiveMode) stringResource(R.string.ui_unarchive) else stringResource(R.string.ui_archive),
                onArchive
            )
        )
        add(SelectionAction(Icons.Filled.Delete, stringResource(R.string.ui_delete_chat), onDelete, destructive = true))
    }
    SelectionBar(
        count = count,
        onClose = onClose,
        actions = actions,
        overflow = overflow,
        modifier = modifier.height(TopBarHeight).offset(x = (-12).dp)
    )
}

/** Full-width bar variant (archived screen). */
@Composable
internal fun SelectionTopBar(
    count: Int,
    showPin: Boolean,
    allPinned: Boolean,
    archiveMode: Boolean,
    onClose: () -> Unit,
    onPin: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.background, tonalElevation = 0.dp) {
        SelectionActionsRow(
            count, showPin, allPinned, archiveMode, onClose, onPin, onArchive, onDelete,
            modifier = Modifier.statusBarsPadding().padding(horizontal = 16.dp)
        )
    }
}

@Composable
internal fun DeleteChatsDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(
        title = if (count == 1) stringResource(R.string.ui_delete_this_chat) else stringResource(R.string.ui_delete_x_chats, count),
        text = stringResource(R.string.ui_messages_are_removed_from_this_device_only_this_ca),
        confirmLabel = stringResource(R.string.ui_delete),
        destructive = true,
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

@Composable
internal fun ArchivedChatsOverlay(
    visible: Boolean,
    chats: List<ChatItem>,
    onBack: () -> Unit,
    onChatClick: (ChatItem) -> Unit,
    onUnarchive: (Set<String>) -> Unit,
    onDelete: (Set<String>) -> Unit,
    onAvatarNeeded: (String) -> Unit,
    onAvatarClick: (ChatItem) -> Unit = {},
    wallpaperUri: String? = null,
    wallpaperDim: Float = 0f
) {
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var lastCount by remember { mutableIntStateOf(0) }
    if (selected.isNotEmpty()) lastCount = selected.size
    val listState = rememberLazyListState()

    LaunchedEffect(visible) { if (!visible) selected = emptySet() }
    LaunchedEffect(chats) {
        if (selected.isNotEmpty()) {
            val ids = chats.mapTo(HashSet()) { it.id }
            selected = selected.filterTo(HashSet()) { it in ids }
        }
    }
    BackHandler(enabled = visible && selected.isNotEmpty()) { selected = emptySet() }

    fun toggle(chat: ChatItem) {
        selected = if (chat.id in selected) selected - chat.id else selected + chat.id
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(spatialNoBounce()) { it } + fadeIn(effectsDefault()),
        exit = slideOutHorizontally(spatialNoBounce()) { it } + fadeOut(effectsDefault()),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // the home screen's wallpaper carries on behind the archived chats
        WallpaperBackground(uri = wallpaperUri, dim = wallpaperDim)
        Column(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = selected.isEmpty(),
                transitionSpec = { topBarModeTransition() },
                label = "archive-bar"
            ) { empty ->
                if (empty) {
                    SettingsCategoryTopBar(
                        title = stringResource(R.string.ui_archived), onBack = onBack,
                        containerColor = if (wallpaperUri.isNullOrBlank()) MaterialTheme.colorScheme.background
                            else androidx.compose.ui.graphics.Color.Transparent
                    )
                } else {
                    SelectionTopBar(
                        count = lastCount,
                        showPin = false,
                        allPinned = false,
                        archiveMode = true,
                        onClose = { selected = emptySet() },
                        onPin = {},
                        onArchive = { onUnarchive(selected); selected = emptySet() },
                        onDelete = { confirmDelete = true }
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (chats.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.ui_no_archived_chats),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 15.sp
                        )
                    }
                } else {
                    ChatList(
                        chats = chats,
                        listState = listState,
                        bottomPadding = 24.dp,
                        onChatClick = { if (selected.isNotEmpty()) toggle(it) else onChatClick(it) },
                        onAvatarNeeded = onAvatarNeeded,
                        selectedIds = selected,
                        onChatLongClick = { toggle(it) },
                        onAvatarClick = { if (selected.isNotEmpty()) toggle(it) else onAvatarClick(it) }
                    )
                }
            }
        }
        }
    }

    if (confirmDelete) {
        DeleteChatsDialog(
            count = selected.size,
            onConfirm = { onDelete(selected); selected = emptySet(); confirmDelete = false },
            onDismiss = { confirmDelete = false }
        )
    }
}