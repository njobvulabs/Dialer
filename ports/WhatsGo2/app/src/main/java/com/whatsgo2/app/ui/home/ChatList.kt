package com.whatsgo2.app.ui.home

import androidx.compose.material.icons.filled.Archive
import com.whatsgo2.app.ui.theme.shape
import com.whatsgo2.app.ui.theme.LocalAvatarStyle
import com.whatsgo2.app.ui.theme.AvatarStyle
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.em
import com.whatsgo2.app.ui.chat.ViewOnceGlyph
import com.whatsgo2.app.ui.chat.icon
import com.whatsgo2.app.ui.components.AvatarFallback

import com.whatsgo2.app.ui.components.Avatar

import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource
import com.whatsgo2.app.ui.theme.spatialFast
import com.whatsgo2.app.ui.theme.spatialDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.effectsDefault

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import com.whatsgo2.app.ui.theme.effectsSlow
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import com.whatsgo2.app.ui.TimeFormatter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.request.crossfade
import com.whatsgo2.app.ui.chat.StatusDot
import com.whatsgo2.app.ui.theme.extraColors

@Composable
fun ChatList(
    chats: List<ChatItem>,
    listState: LazyListState,
    bottomPadding: Dp,
    onChatClick: (ChatItem) -> Unit,
    onAvatarNeeded: (String) -> Unit = {},
    selectedIds: Set<String> = emptySet(),
    onChatLongClick: ((ChatItem) -> Unit)? = null,
    onAvatarClick: ((ChatItem) -> Unit)? = null,
    loading: Boolean = false,
    /** Above the first chat, and still shown when there are none. */
    header: (@Composable () -> Unit)? = null
) {
    Crossfade(loading, animationSpec = effectsSlow(), label = "chat-list-loading") { waiting ->
        if (waiting) {
            ChatListSkeleton()
        } else if (chats.isEmpty() && header == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.ui_no_chats_yet),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 15.sp
                )
            }
        } else {
            VisibleAvatarLoader(listState, chats, onAvatarNeeded)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomPadding, top = 4.dp)
            ) {
                if (header != null) item(key = "list-header") { header() }
                itemsIndexed(chats, key = { _, chat -> chat.id }) { index, chat ->
                    Column(
                        Modifier.animateItem(
                            fadeInSpec = effectsDefault(),
                            placementSpec = spatialDefault(),
                            fadeOutSpec = effectsFast()
                        )
                    ) {
                        ChatRow(
                            chat = chat,
                            selected = chat.id in selectedIds,
                            onClick = { onChatClick(chat) },
                            onLongClick = onChatLongClick?.let { lc -> { lc(chat) } },
                            onAvatarClick = onAvatarClick?.let { ac -> { ac(chat) } }
                        )
                        if (index < chats.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 82.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                thickness = 0.8.dp
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatRow(
    chat: ChatItem,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onAvatarClick: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    // ---- Expressive motion: spatial springs for scale / shape / inset, effects springs for color ----
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spatialFast(),
        label = "row-scale"
    )
    // row container morphs: flat -> 20dp while pressed -> 28dp inset card when selected
    val rowCorner by animateDpAsState(
        targetValue = when {
            selected -> 28.dp
            isPressed -> 20.dp
            else -> 0.dp
        },
        animationSpec = spatialFast(),
        label = "row-corner"
    )
    val rowInset by animateDpAsState(
        targetValue = if (selected) 8.dp else 0.dp,
        animationSpec = spatialDefault(),
        label = "row-inset"
    )
    val rowBg by animateColorAsState(
        targetValue = if (selected) cs.secondaryContainer else cs.secondaryContainer.copy(alpha = 0f),
        animationSpec = effectsDefault(),
        label = "row-bg"
    )
    // avatar morphs circle -> rounded square, and pops smaller
    val avatarCorner by animateDpAsState(
        targetValue = if (selected) 16.dp else 26.dp,
        animationSpec = spatialDefault(),
        label = "avatar-corner"
    )
    val avatarScale by animateFloatAsState(
        targetValue = if (selected) 0.9f else 1f,
        animationSpec = spatialFast(),
        label = "avatar-pop"
    )
    // the circle morphs to a rounded square when selected; other chosen shapes keep their outline
    val style = LocalAvatarStyle.current
    val avatarShape: Shape =
        if (style == AvatarStyle.CIRCLE) RoundedCornerShape(avatarCorner.coerceAtLeast(0.dp)) else style.shape()

    val haptic = LocalHapticFeedback.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = rowInset.coerceAtLeast(0.dp))
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(rowCorner.coerceAtLeast(0.dp)))
            .background(rowBg)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = stringResource(R.string.ui_open_chat_with_x, chat.name),
                onClick = onClick,
                onLongClick = onLongClick?.let { lc ->
                    { haptic.performHapticFeedback(HapticFeedbackType.LongPress); lc() }
                }
            )
            // inset eats into padding so content does not jump sideways
            .padding(horizontal = (16.dp - rowInset).coerceAtLeast(0.dp), vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(52.dp)
                .graphicsLayer { scaleX = avatarScale; scaleY = avatarScale }
                .then(
                    if (onAvatarClick != null) Modifier.combinedClickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        role = androidx.compose.ui.semantics.Role.Button,
                        onClickLabel = stringResource(R.string.ui_view_x_profile, chat.name),
                        onClick = onAvatarClick,
                        onLongClick = onLongClick?.let { lc ->
                            { haptic.performHapticFeedback(HapticFeedbackType.LongPress); lc() }
                        }
                    ) else Modifier
                )
        ) {
            Avatar(
                image = chat.avatarPath,
                size = 52.dp,
                shape = avatarShape,
                fallback = if (chat.isGroup) AvatarFallback.Group else AvatarFallback.Person
            )
            SelectionCheck(
                visible = selected,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
            )
            if (chat.isOnline && !selected) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .align(Alignment.BottomEnd)
                        .background(MaterialTheme.extraColors.online, CircleShape)
                        .border(2.dp, cs.background, CircleShape)
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = chat.name,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = TimeFormatter.chatList(LocalContext.current, chat.timestampMs),
                    fontSize = 12.sp,
                    color = if (chat.unread > 0) cs.primary else cs.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(3.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                val isTyping = chat.isTyping
                chat.lastStatus?.let { status ->
                    StatusDot(status = status, isMine = true)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                if (chat.lastMessageDeleted) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = stringResource(com.whatsgo2.app.R.string.ui_deleted_message),
                        tint = cs.error,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(16.dp)
                    )
                }
                val preview = chat.previewIcon
                val viewOnceLabel = stringResource(R.string.attachment_view_once)
                Text(
                    text = remember(chat.lastMessage, preview, viewOnceLabel) {
                        previewText(chat.lastMessage, preview, viewOnceLabel)
                    },
                    inlineContent = previewInlineContent(preview, if (isTyping) cs.primary else cs.onSurfaceVariant),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (isTyping) FontWeight.Medium else FontWeight.Normal,
                    color = if (isTyping) cs.primary else cs.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                // unread badge: stadium shape, grows with digits instead of shrinking the font
                AnimatedVisibility(
                    visible = chat.unread > 0,
                    enter = scaleIn(spatialFast()) + fadeIn(effectsDefault()),
                    exit = scaleOut(effectsFast()) + fadeOut(effectsFast())
                ) {
                    Box(
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .defaultMinSize(minWidth = 24.dp, minHeight = 24.dp)
                            .clip(RoundedCornerShape(50))
                            .background(cs.primary)
                            .padding(horizontal = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (chat.unread > 99) "99+" else chat.unread.toString(),
                            color = cs.onPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
                AnimatedVisibility(
                    visible = chat.isPinned && chat.unread == 0,
                    enter = scaleIn(spatialFast()) + fadeIn(effectsDefault()),
                    exit = scaleOut(effectsFast()) + fadeOut(effectsFast())
                ) {
                    Icon(
                        Icons.Filled.PushPin,
                        contentDescription = stringResource(com.whatsgo2.app.R.string.ui_pinned),
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(16.dp)
                    )
                }
            }
        }
    }
}

// top-level so no Row/Box receiver leaks into AnimatedVisibility resolution
@Composable
private fun SelectionCheck(visible: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = scaleIn(spatialFast()) + fadeIn(effectsDefault()),
        exit = scaleOut(effectsFast()) + fadeOut(effectsFast())
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape)
                .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}


private const val PREVIEW_ICON = "preview-icon"

private fun previewText(text: String, icon: PreviewIcon?, viewOnceLabel: String): AnnotatedString = buildAnnotatedString {
    if (icon == null) {
        append(text)
        return@buildAnnotatedString
    }
    val at = icon.at.coerceIn(0, text.length)
    append(text.substring(0, at))
    // screen readers get the words that follow, which name the kind; only the symbol says view once
    appendInlineContent(PREVIEW_ICON, if (icon.viewOnce) viewOnceLabel else " ")
    append(" ")
    append(text.substring(at))
}

@Composable
private fun previewInlineContent(icon: PreviewIcon?, color: Color): Map<String, InlineTextContent> {
    if (icon == null) return emptyMap()
    return mapOf(
        PREVIEW_ICON to InlineTextContent(Placeholder(1.2.em, 1.2.em, PlaceholderVerticalAlign.TextCenter)) {
            val size = with(LocalDensity.current) { 15.sp.toDp() }
            if (icon.viewOnce) {
                CompositionLocalProvider(LocalContentColor provides color) {
                    ViewOnceGlyph(opened = false, diameter = size)
                }
            } else icon.kind?.icon()?.let {
                Icon(it, null, tint = color, modifier = Modifier.size(size))
            }
        }
    )
}

/** The way into archived chats when it lives in the list rather than the title bar. */
@Composable
internal fun ArchivedRow(count: Int, unread: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = cs.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            Modifier.heightIn(min = 52.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(androidx.compose.material.icons.Icons.Filled.Archive, null, Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.ui_archived), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text(count.toString(), color = if (unread) cs.primary else cs.onSurfaceVariant, fontSize = 13.sp)
        }
    }
}
