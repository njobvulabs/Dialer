@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.whatsgo2.app.ui.chat

import com.whatsgo2.app.core.groupInviteCode
import com.whatsgo2.app.core.MENTION_PATTERN
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection

import androidx.compose.ui.text.style.ResolvedTextDirection

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import kotlin.math.ceil
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role

import com.whatsgo2.app.R
import com.whatsgo2.app.core.transferLabel
import com.whatsgo2.app.core.ViewOnceKind

import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.net.Uri
import com.whatsgo2.app.ui.TimeFormatter
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material3.*
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whatsgo2.app.ui.theme.Corner
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.extraColors
import com.whatsgo2.app.ui.theme.spatialNoBounce
import com.whatsgo2.app.ui.theme.spatialDefault
import androidx.compose.ui.graphics.TransformOrigin
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialFast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlin.math.abs
import kotlin.math.roundToInt
import com.whatsgo2.app.ui.chat.models.*
import androidx.compose.foundation.clickable
import com.whatsgo2.app.ui.chat.StickerImage
import com.whatsgo2.app.ui.chat.rememberStickerRun
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.ui.platform.LocalDensity

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.material.icons.automirrored.filled.Forward
import android.widget.Toast
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
@Composable
fun MessageList(
    messages: List<ChatMessage>,
    observePlayedCount: (String) -> kotlinx.coroutines.flow.Flow<Int>,
    showPlayedByMe: Boolean = true,
    listState: LazyListState,
    onReplySwipe: (ChatMessage) -> Unit,
    showSenderNames: Boolean,
    /** Channel posts: every bubble spans the chat, and none can be swiped to reply. */
    channelPosts: Boolean = false,
    onMediaClick: (ChatMessage) -> Unit,
    onStickerSound: (ChatMessage) -> Unit = {},
    modifier: Modifier = Modifier,
    onLoadMore: () -> Unit = {},
    olderHistory: OlderHistory = OlderHistory.IDLE,
    onRetryOlder: () -> Unit = {},
    onReactionsClick: (ChatMessage) -> Unit = {},
    selected: Set<String> = emptySet(),
    onLongPress: (ChatMessage) -> Unit = {}, onToggle: (ChatMessage) -> Unit = {},
    onQuoteClick: (String) -> Unit = {},
    highlightedId: String? = null,
    onMediaVisible: (ChatMessage) -> Unit = {}
) {
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 8
        }
    }
    LaunchedEffect(nearEnd, messages.size) {
        if (nearEnd) onLoadMore()
    }

    // Detects "a new message just arrived" (list grew a little AND the newest id changed), so only that
    // bubble plays the entrance. Initial loads, paging older messages, search filtering and the
    // local-id -> real-id swap of a sent message (same size) never trigger it.
    val tracker = remember { NewMessageTracker() }
    val newestId = messages.firstOrNull()?.messageId
    val growth = messages.size - tracker.prevSize
    if (tracker.prevSize > 0 && growth in 1..3 && newestId != tracker.prevNewest) tracker.animatedId = newestId
    tracker.prevSize = messages.size
    tracker.prevNewest = newestId

    LazyColumn(
        state = listState,
        reverseLayout = true,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)
    ) {
        itemsIndexed(
            items = messages,
            key = { _, it -> it.messageId },
            contentType = { _, it -> if (it.media != null) 1 else 0 }
        ) { index, msg ->
            // list is newest-first (reverseLayout): index+1 is the OLDER neighbour, index-1 the NEWER one
            val older = messages.getOrNull(index + 1)
            val newer = messages.getOrNull(index - 1)
            // a notice between two bubbles ends the run on both sides
            fun joins(other: ChatMessage?) = other != null && !other.isSystem && !msg.isSystem &&
                    other.isMine == msg.isMine && other.senderJid == msg.senderJid
            val joinOlder = joins(older)
            val joinNewer = joins(newer)
            val playEntrance = remember(msg.messageId) {
                tracker.animatedId == msg.messageId && tracker.played.add(msg.messageId)
            }
            val key = dayKey(msg)
            val showDate = key != null && (older == null || dayKey(older) != key)
            // composed = on screen (or about to be): let auto-download fetch just what you see
            if (msg.media?.type == MediaType.STICKER && !msg.media.isDownloaded && (!msg.isDeleted || msg.showDeletedContent)) {
                val currentMessage by rememberUpdatedState(msg)
                LaunchedEffect(msg.messageId) {
                    var retryDelay = 5_000L
                    while (isActive) {
                        onMediaVisible(currentMessage)
                        delay(retryDelay)
                        retryDelay = (retryDelay * 2).coerceAtMost(60_000L)
                    }
                }
            } else if (msg.media != null && !msg.media.isDownloaded && (!msg.isMine || channelPosts)) {
                LaunchedEffect(msg.messageId) { onMediaVisible(msg) }
            }
            // sent audio shows who played it; a view-once message shows that it has been opened
            // and a voice note you received shows that you played it
            val tracksPlays = msg.viewOnce ||
                (msg.isMine && (msg.media?.type == MediaType.VOICE || msg.media?.type == MediaType.AUDIO)) ||
                (!msg.isMine && showPlayedByMe && msg.media?.type == MediaType.VOICE)
            val count by remember(msg.messageId, tracksPlays) {
                if (tracksPlays) observePlayedCount(msg.messageId) else kotlinx.coroutines.flow.flowOf(0)
            }.collectAsStateWithLifecycle(initialValue = 0)
            Column {
                if (showDate) DateChip(TimeFormatter.dayHeader(LocalContext.current, msg.timestamp * 1000L))
                if (msg.isSystem) SystemNotice(msg.text) else SwipeableMessageBubble(
                    modifier = Modifier
                        .then(rememberMessageEntrance(playEntrance, msg.isMine))
                        .padding(top = if (joinOlder) 2.dp else 8.dp),
                    joinOlder = joinOlder,
                    joinNewer = joinNewer,
                    message = msg.copy(playedCount = count),
                    onReplyTriggered = { onReplySwipe(msg) },
                    showSenderName = showSenderNames,
                    channelPost = channelPosts,
                    selected = msg.messageId in selected,
                    selectionMode = selected.isNotEmpty(),
                    onToggle = { onToggle(msg) },
                    onLongClick = { onLongPress(msg) },
                    onMediaClick = onMediaClick,
                    onStickerSound = onStickerSound,
                    onQuoteClick = onQuoteClick,
                    flash = msg.messageId == highlightedId,
                    onReactionsClick = onReactionsClick
                )
            }
        }
        // the list is reversed, so this last item sits above the oldest message
        if (olderHistory != OlderHistory.IDLE && messages.isNotEmpty()) item(key = "older-history") {
            OlderHistoryRow(olderHistory, onRetryOlder)
        }
    }
}

/** Shown above the oldest message while earlier ones are fetched from the phone. */
@Composable
private fun OlderHistoryRow(state: OlderHistory, onRetry: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(50), color = cs.surfaceContainerHigh) {
            Row(
                Modifier.heightIn(min = 40.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (state) {
                    OlderHistory.LOADING -> {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(stringResource(R.string.ui_getting_older_messages), style = MaterialTheme.typography.labelMedium)
                    }
                    OlderHistory.NONE -> Text(
                        stringResource(R.string.ui_no_older_messages), style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant
                    )
                    OlderHistory.FAILED -> {
                        Text(stringResource(R.string.ui_couldn_t_get_older_messages), style = MaterialTheme.typography.labelMedium)
                        TextButton(onClick = onRetry) { Text(stringResource(R.string.ui_retry)) }
                    }
                    OlderHistory.IDLE -> Unit
                }
            }
        }
    }
}

private fun dayKey(m: ChatMessage): Long? {
    if (m.timestamp <= 0L) return null
    val t = m.timestamp * 1000L
    return (t + java.util.TimeZone.getDefault().getOffset(t)) / 86_400_000L
}

/** Something that happened in the chat, such as a member joining. Not a message: no selection or reply. */
@Composable
private fun SystemNotice(text: String) {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp).padding(top = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

/** Day separator as a pill that scales/fades in with the rest of its item. */
@Composable
private fun DateChip(label: String) {
    Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

/** Springs in once the user has scrolled away from the newest messages. Use inside a Box. */
@Composable
fun BoxScope.ScrollToBottomButton(listState: LazyListState, modifier: Modifier = Modifier) {
    val show by remember { derivedStateOf { listState.firstVisibleItemIndex > 2 } }
    val scope = rememberCoroutineScope()
    AnimatedVisibility(
        visible = show,
        modifier = modifier.align(Alignment.BottomEnd).padding(16.dp),
        enter = scaleIn(spatialFast(), initialScale = 0.4f) + fadeIn(effectsDefault()),
        exit = scaleOut(effectsFast(), targetScale = 0.4f) + fadeOut(effectsFast())
    ) {
        SmallFloatingActionButton(
            onClick = { scope.launch { listState.animateScrollToItem(0) } },
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(com.whatsgo2.app.R.string.ui_scroll_to_latest))
        }
    }
}

private class NewMessageTracker {
    var prevSize = 0
    var prevNewest: String? = null
    var animatedId: String? = null
    val played = HashSet<String>()
}

/**
 * Expressive entrance for a freshly sent / received bubble. GPU-only: it animates alpha, scale and
 * translation inside graphicsLayer, so there is NO re-measure and NO recomposition per frame
 * (the previous version animated layout height, which re-measured the IntrinsicSize bubble every frame = lag).
 *
 * The upward glide of the whole conversation comes from ONE source only: the list's own
 * animateScrollToItem(0) in ConversationScreen. Nothing else moves the list, so nothing can fight it.
 *
 * The bubble pops 0.88 -> 1 from its bottom corner with a slightly bouncy spatial spring and slides in a
 * few dp from its own side (sent: from the right, received: from the left).
 */
@Composable
private fun rememberMessageEntrance(play: Boolean, isMine: Boolean): Modifier {
    val pop = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (pop.value < 1f) pop.animateTo(1f, spatialFast())
    }
    return Modifier.graphicsLayer {
        val p = pop.value
        alpha = (p * 3f).coerceIn(0f, 1f)
        val sc = 0.88f + 0.12f * p
        scaleX = sc
        scaleY = sc
        translationX = (1f - p) * 12.dp.toPx() * (if (isMine) 1f else -1f)
        transformOrigin = TransformOrigin(if (isMine) 1f else 0f, 1f)
    }
}

@Composable
fun SwipeableMessageBubble(
    message: ChatMessage,
    modifier: Modifier = Modifier,
    joinOlder: Boolean = false,
    joinNewer: Boolean = false,
    onReplyTriggered: () -> Unit,
    showSenderName: Boolean,
    selected: Boolean,
    selectionMode: Boolean,
    onToggle: () -> Unit,
    onLongClick: () -> Unit,
    onMediaClick: (ChatMessage) -> Unit,
    onStickerSound: (ChatMessage) -> Unit = {},
    onQuoteClick: (String) -> Unit = {},
    flash: Boolean = false,
    onReactionsClick: (ChatMessage) -> Unit = {},
    channelPost: Boolean = false
) {
    val maxDragPx = 120f
    val offsetX = remember { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()
    val dragProgress = (abs(offsetX.value) / maxDragPx).coerceIn(0f, 1f)
    // Expressive reply affordance: a badge that grows with the drag, then POPS (spring overshoot + haptic)
    // and flips to the primary color the moment the threshold is crossed.
    val crossed = dragProgress >= 0.5f
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(crossed) { if (crossed) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    val badgeScale by animateFloatAsState(
        targetValue = if (crossed) 1.15f else 0.5f + dragProgress * 0.5f,
        animationSpec = spatialFast(), label = "reply-badge-scale"
    )
    val badgeBg by animateColorAsState(
        if (crossed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
        effectsDefault(), label = "reply-badge-bg"
    )
    val badgeFg by animateColorAsState(
        if (crossed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
        effectsDefault(), label = "reply-badge-fg"
    )
    // selection tint, or the short "you jumped here" flash after tapping a quote
    val highlight by animateColorAsState(
        when {
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            flash -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
            else -> MaterialTheme.colorScheme.primary.copy(alpha = 0f)
        },
        effectsDefault(), label = "row-highlight"
    )

    Box(modifier = modifier.fillMaxWidth().background(highlight)) {
        Box(
            modifier = Modifier
                .align(if (message.isMine) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = 12.dp)
                .size(36.dp)
                .graphicsLayer {
                    scaleX = badgeScale.coerceAtLeast(0f)
                    scaleY = badgeScale.coerceAtLeast(0f)
                    alpha = (dragProgress * 2f).coerceIn(0f, 1f)
                }
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Filled.Reply, stringResource(R.string.ui_reply), tint = badgeFg, modifier = Modifier.size(20.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(message.isMine, selectionMode, message.isDeleted, channelPost) {
                    if (channelPost || selectionMode || (message.isDeleted && !message.showDeletedContent)) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (abs(offsetX.value) > maxDragPx * 0.5f) onReplyTriggered()
                            coroutineScope.launch { offsetX.animateTo(0f, spatialFast()) }
                        },
                        onDragCancel = { coroutineScope.launch { offsetX.animateTo(0f, spatialFast()) } },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val proposed = offsetX.value + dragAmount
                            val clamped = if (message.isMine) proposed.coerceIn(-maxDragPx, 0f) else proposed.coerceIn(0f, maxDragPx)
                            coroutineScope.launch { offsetX.snapTo(clamped) }
                        }
                    )
                },
            horizontalArrangement = if (message.isMine) Arrangement.End else Arrangement.Start
        ) {
            Column(
                modifier = Modifier
                    .then(if (channelPost) Modifier.fillMaxWidth() else Modifier)
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) },
                horizontalAlignment = if (message.isMine) Alignment.End else Alignment.Start
            ) {
                MessageBubble(
                    joinOlder = joinOlder, joinNewer = joinNewer, selected = selected,
                    message = message, showSenderName = showSenderName,
                    selectionMode = selectionMode, onToggle = onToggle, onLongClick = onLongClick,
                    onMediaClick = onMediaClick, onStickerSound = onStickerSound, onQuoteClick = onQuoteClick,
                    channelPost = channelPost
                )
                // the pill overlaps the bubble's bottom edge, as in WhatsApp
                ReactionChips(
                    if (message.isDeleted) emptyList() else message.reactions,
                    stickers = if (message.isDeleted) emptyList() else message.stickerReactions,
                    onClick = { if (selectionMode) onToggle() else onReactionsClick(message) },
                    modifier = Modifier.padding(horizontal = 10.dp).offset(y = (-6).dp)
                )
            }
        }
    }
}

private val BUBBLE_MAX_WIDTH = 300.dp
/** Width of the picture in an image/video bubble. */
private val MEDIA_WIDTH = 264.dp
/** Thin frame of bubble colour around an image/video. */
private val MEDIA_FRAME = 4.dp
private val DOCUMENT_WIDTH = 272.dp
private val POLL_WIDTH = 280.dp
/** Voice notes and audio files: wide enough for the button, a seekable track and the speed control. */
private val AUDIO_WIDTH = 296.dp
/** Bare sticker size (no bubble). */
private val STICKER_SIZE = 136.dp
/** Picture aspect ratio (width / height) is clamped to this range so very tall or wide media stay tidy. */
private const val MEDIA_MIN_RATIO = 0.75f
private const val MEDIA_MAX_RATIO = 1.78f

/**
 * Bubbles always carry white text, so inside them the colour scheme's "on" colours and accents are the
 * light ones, whatever the theme. The bubble fills themselves are darkened to match by [whiteTextBackground].
 */
@Composable
fun MessageBubble(
    message: ChatMessage,
    joinOlder: Boolean = false,
    joinNewer: Boolean = false,
    selected: Boolean = false,
    showSenderName: Boolean,
    selectionMode: Boolean,
    onToggle: () -> Unit,
    onLongClick: () -> Unit,
    onMediaClick: (ChatMessage) -> Unit,
    onStickerSound: (ChatMessage) -> Unit = {},
    onQuoteClick: (String) -> Unit = {},
    channelPost: Boolean = false
) {
    val base = MaterialTheme.colorScheme
    val scheme = remember(base) {
        // a vivid, light version of the accent: same hue, but bright enough to stand out on a dark bubble
        fun light(c: Color): Color {
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(c.toArgb(), hsv)
            // a grey accent (the Mono palette) has no hue: keep it grey
            return if (hsv[1] < 0.12f) Color.hsv(0f, 0f, 0.92f) else Color.hsv(hsv[0], hsv[1].coerceIn(0.45f, 0.7f), 0.95f)
        }
        base.copy(
            onSurface = Color.White, onSurfaceVariant = Color.White.copy(alpha = 0.72f),
            onPrimaryContainer = Color.White, onSecondaryContainer = Color.White,
            onTertiaryContainer = Color.White, onBackground = Color.White,
            primary = light(base.primary), secondary = light(base.secondary), tertiary = light(base.tertiary),
            onPrimary = Color(0xFF0B1F14), outline = Color.White.copy(alpha = 0.5f), outlineVariant = Color.White.copy(alpha = 0.25f)
        )
    }
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        MessageBubbleContent(
            message, joinOlder, joinNewer, selected, showSenderName, selectionMode, onToggle, onLongClick,
            onMediaClick, onStickerSound, onQuoteClick, channelPost
        )
    }
}

@Composable
private fun MessageBubbleContent(
    message: ChatMessage,
    joinOlder: Boolean = false,
    joinNewer: Boolean = false,
    selected: Boolean = false,
    showSenderName: Boolean,
    selectionMode: Boolean,
    onToggle: () -> Unit,
    onLongClick: () -> Unit,
    onMediaClick: (ChatMessage) -> Unit,
    onStickerSound: (ChatMessage) -> Unit = {},
    onQuoteClick: (String) -> Unit = {},
    /** A channel post fills the width of the chat and has evenly rounded corners. */
    channelPost: Boolean = false
) {
    val isMine = message.isMine
    val viewOnceSendAction = isMine && message.viewOnce && !message.isDeleted &&
        ((message.status == MessageStatus.SENDING && message.viewOnceKind != ViewOnceKind.TEXT) ||
            message.status == MessageStatus.FAILED)
    val viewOnceAction = viewOnceSendAction || message.viewOnceOpenable
    // a message that can be opened again and again
    val viewOnceReopenable = message.viewOnceUnlimited && message.viewOnceOpenable && !message.viewOnceUnavailable
    val viewOnceActionLabel = when {
        !viewOnceAction -> null
        viewOnceSendAction && message.status == MessageStatus.SENDING -> R.string.ui_cancel
        viewOnceSendAction -> R.string.ui_retry
        message.viewOnceUnlimited -> R.string.attachment_view_once_open_again
        else -> R.string.attachment_view_once_open
    }
    val cs = MaterialTheme.colorScheme
    // Expressive: corners depend on position in a run of messages and morph when the run changes.
    // Selected bubbles relax into a fully rounded shape.
    val tightTarget = Corner.Tight
    val tailTarget = Corner.Tail
    val roundTarget = Corner.Large
    val sideTop by animateDpAsState(
        if (selected) roundTarget else if (joinOlder) tightTarget else roundTarget, spatialNoBounce(), label = "b-sideTop"
    )
    val sideBottom by animateDpAsState(
        if (selected) roundTarget else if (joinNewer) tightTarget else tailTarget, spatialNoBounce(), label = "b-sideBottom"
    )
    val far = roundTarget
    val st = if (channelPost) far else sideTop.coerceAtLeast(0.dp)
    val sb = if (channelPost) far else sideBottom.coerceAtLeast(0.dp)
    val bubbleShape = if (isMine) {
        RoundedCornerShape(topStart = far, topEnd = st, bottomEnd = sb, bottomStart = far)
    } else {
        RoundedCornerShape(topStart = st, topEnd = far, bottomEnd = far, bottomStart = sb)
    }
    val container by animateColorAsState(
        when {
            selected -> whiteTextBackground(cs.tertiaryContainer, cs.tertiary, 0.6f, 0.45f)
            isMine -> whiteTextBackground(cs.primaryContainer, cs.primary, 0.72f, 0.42f)
            else -> whiteTextBackground(cs.surfaceContainerHigh, cs.primary, 0.22f, 0.30f)
        },
        effectsDefault(), label = "b-container"
    )
    val selScale by animateFloatAsState(if (selected) 0.97f else 1f, spatialFast(), label = "b-scale")


    // A sticker is always shown bare (no bubble). A reply puts a small quote card above it.
    val stickerOnly = message.media?.type == MediaType.STICKER &&
            !message.isDeleted && !message.showDeletedContent
    val sender = if (!isMine && showSenderName && message.senderName.isNotBlank()) senderLabel(message) else null
    val actions = LocalMessageActions.current
    val openSender = { if (selectionMode) onToggle() else actions?.onSender?.invoke(message.senderJid) ?: Unit }
    if (stickerOnly) {
        StickerOnlyMessage(
            sender = sender, onSenderClick = openSender,
            message = message, isMine = isMine, selected = selected, selectionMode = selectionMode,
            scale = selScale, onToggle = onToggle, onLongClick = onLongClick, onQuoteClick = onQuoteClick,
            // stickers show no cancel control, so a tap must not cancel one that is still sending
            onSound = { if (selectionMode) onToggle() else onStickerSound(message) },
            onTap = { if (message.status != MessageStatus.SENDING) onMediaClick(message) }
        )
        return
    }

    // Image and video bubbles: the picture fills the bubble edge to edge (inside a thin frame) at a fixed
    // width, instead of shrinking to whatever intrinsic width the text children report.
    val mediaType = message.media?.type
    val visualMedia = (mediaType == MediaType.IMAGE || mediaType == MediaType.VIDEO) &&
            (!message.isDeleted || message.showDeletedContent)
    val documentMedia = mediaType == MediaType.DOCUMENT && (!message.isDeleted || message.showDeletedContent)
    // inner corners follow the bubble's corners minus the frame, so the tail corner stays tight
    val inset = MEDIA_FRAME
    val mediaShape = if (isMine) {
        RoundedCornerShape(
            topStart = far - inset, topEnd = (st - inset).coerceAtLeast(2.dp),
            bottomEnd = (sb - inset).coerceAtLeast(2.dp), bottomStart = far - inset
        )
    } else {
        RoundedCornerShape(
            topStart = (st - inset).coerceAtLeast(2.dp), topEnd = far - inset,
            bottomEnd = far - inset, bottomStart = (sb - inset).coerceAtLeast(2.dp)
        )
    }
    val audioMedia = (mediaType == MediaType.AUDIO || mediaType == MediaType.VOICE) &&
            message.viewOnceKind == null && (!message.isDeleted || message.showDeletedContent)
    val linkPreview = message.linkPreview?.takeIf { message.viewOnceKind == null }
    val pollBubble = message.poll != null && (!message.isDeleted || message.showDeletedContent)
    val columnWidth: Modifier = when {
        channelPost -> Modifier.fillMaxWidth()
        pollBubble -> Modifier.width(POLL_WIDTH)
        visualMedia -> Modifier.width(MEDIA_WIDTH + MEDIA_FRAME * 2)
        documentMedia -> Modifier.width(DOCUMENT_WIDTH)
        audioMedia -> Modifier.width(AUDIO_WIDTH)
        linkPreview != null -> Modifier.width(DOCUMENT_WIDTH)
        // a quote card, or a name with a number at the far end, fills the bubble width,
        // so the bubble takes the widest child's natural width
        message.replyTo != null || sender?.phone != null -> Modifier.width(IntrinsicSize.Max)
        // plain text: the bubble wraps the measured text (see MessageTextWithFooter)
        else -> Modifier
    }
    val fixedWidth = channelPost || visualMedia || documentMedia || audioMedia || pollBubble || message.replyTo != null ||
        linkPreview != null || sender?.phone != null
    // text-ish rows inside a media bubble get the normal bubble inset back
    val rowInset = if (visualMedia) Modifier.padding(horizontal = 8.dp) else Modifier

    Box(if (channelPost) Modifier.fillMaxWidth() else Modifier) {
        Surface(
            shape = bubbleShape,
            color = container,
            // the bubble's own colour is not one of the theme's, so say outright that what is on it is white
            contentColor = Color.White,
            tonalElevation = if (isMine) 0.dp else 1.dp,
            modifier = Modifier
                .graphicsLayer { scaleX = selScale; scaleY = selScale }
                .then(if (channelPost) Modifier.fillMaxWidth() else Modifier.widthIn(max = BUBBLE_MAX_WIDTH))
                .combinedClickable(
                    onClick = {
                        if (selectionMode) onToggle()
                        else if (viewOnceAction) onMediaClick(message)
                    },
                    onClickLabel = viewOnceActionLabel?.let { stringResource(it) },
                    onLongClick = onLongClick
                )
        ) {
            Column(
                modifier = Modifier
                    .then(columnWidth)
                    .then(
                        if (visualMedia) Modifier.padding(MEDIA_FRAME)
                        else Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
            ) {
                sender?.let {
                    SenderName(
                        it, colorKey = message.senderJid, onClick = openSender, onLongClick = onLongClick,
                        modifier = rowInset.padding(top = if (visualMedia) 4.dp else 0.dp, bottom = 3.dp)
                    )
                }

                if (message.isDeleted && !message.showDeletedContent) {
                    InlineFooter(footer = { TimestampRow(message = message, isMine = isMine) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Block, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (isMine) stringResource(R.string.ui_you_deleted_this_message) else stringResource(R.string.ui_this_message_was_deleted),
                                fontStyle = FontStyle.Italic, fontSize = 14.sp, color = cs.onSurfaceVariant
                            )
                        }
                    }
                    return@Column
                }

                if (message.showDeletedContent) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = rowInset.padding(top = if (visualMedia) 4.dp else 0.dp, bottom = 5.dp)
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = stringResource(com.whatsgo2.app.R.string.ui_deleted_message),
                            tint = cs.error,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            stringResource(R.string.ui_message_deleted),
                            fontStyle = FontStyle.Italic,
                            fontSize = 11.sp,
                            color = cs.error
                        )
                    }
                }

                if (message.isForwarded) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = rowInset.padding(top = if (visualMedia) 4.dp else 0.dp, bottom = 4.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Forward, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.ui_forwarded), fontStyle = FontStyle.Italic, fontSize = 11.sp, color = cs.onSurfaceVariant)
                    }
                }

                // the quote sits on top, above the media and the text
                message.replyTo?.let { reply ->
                    ReplySnippet(
                        reply = reply, isMine = isMine,
                        onClick = { reply.quotedMessageId?.let(onQuoteClick) },
                        onLongClick = onLongClick
                    )
                    Spacer(Modifier.height(if (visualMedia) MEDIA_FRAME else 6.dp))
                }

                message.poll?.takeIf { !message.isDeleted || message.showDeletedContent }?.let { poll ->
                    val canVote = !selectionMode && actions != null && message.status != MessageStatus.SENDING &&
                        message.status != MessageStatus.FAILED && !message.isDeleted && !message.messageId.startsWith("local_")
                    Text(
                        message.text,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                    PollBubbleBody(
                        poll = poll,
                        canVote = canVote,
                        onVote = { option -> actions?.onPollVote?.invoke(message, option) },
                        onShowVotes = { if (selectionMode) onToggle() else actions?.onPollVotes?.invoke(message) },
                        onLongClick = onLongClick,
                        footer = { TimestampRow(message = message, isMine = isMine) }
                    )
                    return@Column
                }

                if (viewOnceReopenable) {
                    InlineFooter(footer = { TimestampRow(message = message, isMine = isMine) }) {
                        ViewOnceUnlimitedRow(
                            kind = checkNotNull(message.viewOnceKind),
                            saved = message.viewOnceSaved,
                            opened = message.viewOnceShownOpened,
                            downloadProgress = message.downloadProgress
                        )
                    }
                    return@Column
                }

                message.viewOnceKind?.let { kind ->
                    val state = stringResource(
                        when {
                            message.viewOnceShownOpened -> kind.openedLabelRes()
                            message.viewOnceUnavailable -> R.string.attachment_view_once_unavailable
                            else -> R.string.attachment_view_once
                        }
                    )
                    InlineFooter(footer = { TimestampRow(message = message, isMine = isMine) }) { Row(
                        modifier = Modifier.heightIn(min = 32.dp).semantics { stateDescription = state },
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ViewOnceGlyph(message.viewOnceShownOpened)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                stringResource(kind.bubbleLabelRes()),
                                style = MaterialTheme.typography.labelLarge
                            )
                            if (message.viewOnceShownOpened) Text(
                                stringResource(kind.openedLabelRes()),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                            if (!isMine && !message.isDeleted && !message.viewOnceOpened && message.viewOnceUnavailable) {
                                Text(
                                    stringResource(R.string.attachment_view_once_primary_device),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                    } }
                    return@Column
                }
                val contactCard = if (message.media == null && !message.isDeleted && message.text.trimStart().startsWith("BEGIN:VCARD", ignoreCase = true)) message.text else null
                val locationCard = if (message.media == null && !message.isDeleted && contactCard == null) parseLocationText(message.text) else null
                when {
                    contactCard != null -> {
                        ContactCardBubble(contactCard)
                        Spacer(Modifier.height(6.dp))
                    }
                    locationCard != null -> {
                        LocationCardBubble(locationCard)
                        Spacer(Modifier.height(6.dp))
                    }
                    else -> message.media?.let { media ->
                        MediaRenderer(
                            media = media, messageId = message.messageId, isMine = isMine, playedCount = message.playedCount,
                            sendStatus = message.status, sendProgress = message.sendProgress,
                            downloadProgress = message.downloadProgress,
                            onClick = { onMediaClick(message) }, onLongClick = onLongClick,
                            shape = if (visualMedia) mediaShape else RoundedCornerShape(16.dp),
                            overlay = if (visualMedia && message.text.isEmpty()) {
                                {
                                    // no caption: the time sits on the picture, on a dark pill so it stays legible
                                    Surface(
                                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                                        shape = RoundedCornerShape(50),
                                        color = Color.Black.copy(alpha = 0.55f)
                                    ) {
                                        TimestampRow(
                                            message = message, isMine = isMine, onMedia = true,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            } else null,
                            // without a caption, an audio bubble puts the time on its own length line
                            footer = if (audioMedia && message.text.isEmpty()) {
                                { TimestampRow(message = message, isMine = isMine) }
                            } else null
                        )
                        if (message.text.isNotEmpty()) Spacer(Modifier.height(6.dp))
                    }
                }

                linkPreview?.let { preview ->
                    val uriHandler = LocalUriHandler.current
                    val context = LocalContext.current
                    val failed = stringResource(R.string.ui_couldn_t_open_link)
                    MessageLinkPreview(
                        preview = preview,
                        accent = if (isMine) cs.onPrimaryContainer else cs.primary,
                        onClick = {
                            val target = preview.target
                            val invite = target?.let(::groupInviteCode)
                            if (selectionMode) onToggle()
                            else if (invite != null && actions != null) actions.onGroupInvite(invite)
                            else if (target != null) runCatching { uriHandler.openUri(target) }.onFailure {
                                Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
                            }
                        },
                        onLongClick = onLongClick
                    )
                    Spacer(Modifier.height(6.dp))
                }

                if ((visualMedia || audioMedia) && message.text.isEmpty()) {
                    // the timestamp is drawn by the media itself
                } else if (message.text.isNotEmpty()) {
                    MessageTextWithFooter(
                        text = message.text,
                        color = Color.White,
                        onLongClick = onLongClick,
                        // in a bubble whose width is set by its media or quote, the time goes in the
                        // bubble's corner, as in WhatsApp, not just after a short caption
                        modifier = (if (fixedWidth) Modifier.fillMaxWidth() else Modifier)
                            .then(rowInset).padding(bottom = if (visualMedia) 4.dp else 0.dp)
                    ) {
                        TimestampRow(message = message, isMine = isMine)
                    }
                } else {
                    TimestampRow(message = message, isMine = isMine, modifier = Modifier.align(Alignment.End))
                }
            }
        }
        if (selectionMode) {
            Box(
                Modifier.matchParentSize().clickable(
                    role = Role.Checkbox,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null, onClick = onToggle
                )
            )
        }
    }
}

/**
 * Sticker with no bubble: just the image, a small time pill under it, and a soft highlight when selected.
 * In a group the author, and for a reply the quote, sit in a compact card above the sticker
 * instead of wrapping it in a bubble.
 */
@Composable
private fun StickerOnlyMessage(
    message: ChatMessage,
    isMine: Boolean,
    selected: Boolean,
    selectionMode: Boolean,
    scale: Float,
    onToggle: () -> Unit,
    onLongClick: () -> Unit,
    onQuoteClick: (String) -> Unit = {},
    onSound: () -> Unit,
    onTap: () -> Unit,
    sender: SenderLabel? = null,
    onSenderClick: () -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme
    val media = message.media ?: return
    val highlight by animateColorAsState(
        if (selected) cs.tertiaryContainer else cs.tertiaryContainer.copy(alpha = 0f),
        effectsDefault(), label = "sticker-highlight"
    )
    Column(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(Corner.Large))
            .background(highlight)
            .combinedClickable(onClick = { if (selectionMode) onToggle() else onTap() }, onLongClick = onLongClick)
            .padding(4.dp),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        val reply = message.replyTo
        if (reply != null || sender != null) {
            Surface(
                shape = RoundedCornerShape(Corner.Large),
                color = if (isMine) whiteTextBackground(cs.primaryContainer, cs.primary, 0.72f, 0.42f)
                else whiteTextBackground(cs.surfaceContainerHigh, cs.primary, 0.22f, 0.30f),
                contentColor = Color.White,
                tonalElevation = if (isMine) 0.dp else 1.dp,
                modifier = Modifier
                    .widthIn(min = if (reply != null) STICKER_SIZE else 0.dp, max = BUBBLE_MAX_WIDTH - 40.dp)
                    .width(IntrinsicSize.Max)
            ) {
                Column(Modifier.padding(4.dp)) {
                    sender?.let {
                        SenderName(
                            it, colorKey = message.senderJid, onClick = onSenderClick, onLongClick = onLongClick,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    reply?.let {
                        ReplySnippet(
                            reply = it, isMine = isMine,
                            onClick = { if (selectionMode) onToggle() else it.quotedMessageId?.let(onQuoteClick) },
                            onLongClick = onLongClick
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        StickerWithTime(message, media, isMine, onSound)
    }
}

/** Marks a sound sticker while retaining the playback action for accessibility. */
@Composable
internal fun StickerSoundBadge(messageId: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val playback = LocalVoicePlayer.current.state.collectAsStateWithLifecycle()
    val playing by remember(messageId) {
        derivedStateOf { playback.value.messageId == messageId && playback.value.playing }
    }
    val cs = MaterialTheme.colorScheme
    Box(
        modifier.size(48.dp)
            .clickable(role = Role.Button, onClickLabel = stringResource(if (playing) R.string.sticker_pause_sound else R.string.sticker_play_sound), onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (playing) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                contentDescription = null,
                tint = cs.onSurface, modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun StickerWithTime(message: ChatMessage, media: MediaAttachment, isMine: Boolean, onSound: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.End) {
        Box {
            StickerImage(
                path = if (media.isDownloaded && media.urlOrPath.isNotBlank()) media.urlOrPath else null,
                modifier = Modifier.size(STICKER_SIZE),
                restartKey = rememberStickerRun(message.messageId.takeIf { media.hasSound })
            )
            if (media.hasSound) {
                StickerSoundBadge(message.messageId, onSound, Modifier.align(Alignment.BottomStart).padding(4.dp))
            }
        }
        // under the picture, so that it never covers any of it
        Surface(
            modifier = Modifier.padding(top = 2.dp, end = 4.dp),
            shape = RoundedCornerShape(50),
            color = Color.Black.copy(alpha = 0.55f)
        ) {
            TimestampRow(message = message, isMine = isMine, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
        }
    }
}

private data class LocationCard(val lat: Double, val lon: Double, val label: String?)

private fun parseLocationText(text: String): LocationCard? {
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return null
    val coords = lines.first().split(',', limit = 2)
    if (coords.size != 2) return null
    val lat = coords[0].toDoubleOrNull() ?: return null
    val lon = coords[1].toDoubleOrNull() ?: return null
    if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
    val label = lines.drop(1).firstOrNull { !it.startsWith("http", true) }
    return LocationCard(lat, lon, label)
}

@Composable
private fun ContactCardBubble(vcard: String) {
    val name = Regex("(?im)^FN:(.+)$").find(vcard)?.groupValues?.getOrNull(1)?.trim()?.ifBlank { null }
        ?: Regex("(?im)^N:([^;\\n]*)").find(vcard)?.groupValues?.getOrNull(1)?.trim()?.ifBlank { null }
        ?: stringResource(R.string.ui_contact_card)
    val phone = Regex("(?im)^TEL[^:]*:([+\\d()\\-\\s]+)$").find(vcard)?.groupValues?.getOrNull(1)?.trim()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(36.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Person, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        Column {
            Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            if (!phone.isNullOrBlank()) Text(phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.ui_contact_card), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun LocationCardBubble(loc: LocationCard) {
    val context = LocalContext.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp).clickable {
            val uri = Uri.parse("geo:${loc.lat},${loc.lon}?q=${loc.lat},${loc.lon}(${Uri.encode(loc.label ?: "Location")})")
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        }
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(36.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Place, null, tint = MaterialTheme.colorScheme.onSecondaryContainer) }
        }
        Column {
            Text(loc.label ?: stringResource(R.string.ui_location_message), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(String.format("%.5f, %.5f", loc.lat, loc.lon), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ReplySnippet(reply: ReplyPreview, isMine: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val accent = if (reply.senderJid.isNotEmpty()) senderColor(reply.senderJid)
    else if (isMine) cs.onPrimaryContainer else cs.primary
    val showThumb = reply.kind == ReplyKind.IMAGE || reply.kind == ReplyKind.VIDEO || reply.kind == ReplyKind.STICKER
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.08f))
            .combinedClickable(
                enabled = reply.quotedMessageId != null,
                onClickLabel = stringResource(R.string.ui_go_to_original_message),
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 8.dp, horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                reply.senderName,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            QuoteLabel(reply = reply, fontSize = 12.sp, iconSize = 13.dp, color = cs.onSurfaceVariant)
        }
        if (showThumb) {
            Spacer(Modifier.width(10.dp))
            QuoteThumb(reply = reply, size = 44.dp, tint = accent)
        }
    }
}

@Composable
fun StatusDot(status: MessageStatus, isMine: Boolean, modifier: Modifier = Modifier) {
    if (!isMine) return
    MessageStatusIcon(status = status, modifier = modifier)
}

@Composable
private fun TimestampRow(message: ChatMessage, isMine: Boolean, modifier: Modifier = Modifier, onMedia: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val tint = when {
        onMedia -> Color.White.copy(alpha = 0.92f)
        else -> (if (isMine) cs.onPrimaryContainer else cs.onSurfaceVariant).copy(alpha = 0.6f)
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (message.isPinned) Icon(
            Icons.Filled.PushPin, stringResource(R.string.ui_pinned),
            tint = tint,
            modifier = Modifier.size(11.dp)
        )
        if (message.isEdited && !message.isDeleted) {
            val history = LocalMessageActions.current?.onEditHistory
            Text(
                text = stringResource(R.string.ui_edited),
                fontSize = 10.sp,
                color = tint,
                // underlined where a tap shows the earlier versions
                textDecoration = if (history != null) TextDecoration.Underline else null,
                modifier = if (history == null) Modifier else Modifier.clickable(
                    role = Role.Button, onClickLabel = stringResource(R.string.ui_edit_history_view)
                ) { history(message) }
            )
        }
        Text(
            text = TimeFormatter.clock(LocalContext.current, message.timestamp * 1000L),
            fontSize = 10.sp,
            color = tint
        )
        if (isMine) MessageStatusIcon(
            status = message.status,
            unreadTint = if (onMedia) Color.White.copy(alpha = 0.92f) else null
        )
    }
}

/**
 * Width / height of an image or video, read from the embedded thumbnail (cheap: bounds only),
 * or from the downloaded file when there is no thumbnail. Clamped to [MEDIA_MIN_RATIO, MEDIA_MAX_RATIO].
 */
@Composable
private fun rememberMediaRatio(media: MediaAttachment): Float {
    val fromThumb = remember(media.thumbnail) {
        media.thumbnail?.let { bytes ->
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            if (o.outWidth > 0 && o.outHeight > 0) o.outWidth.toFloat() / o.outHeight else null
        }
    }
    val path = if (fromThumb == null && media.type == MediaType.IMAGE && media.isDownloaded) media.urlOrPath else null
    val fromFile by produceState<Float?>(null, path) {
        if (path.isNullOrBlank()) return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(path, o)
                if (o.outWidth > 0 && o.outHeight > 0) {
                    val orientation = android.media.ExifInterface(path).getAttributeInt(
                        android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL
                    )
                    val quarterTurn = orientation in setOf(
                        android.media.ExifInterface.ORIENTATION_ROTATE_90, android.media.ExifInterface.ORIENTATION_ROTATE_270,
                        android.media.ExifInterface.ORIENTATION_TRANSPOSE, android.media.ExifInterface.ORIENTATION_TRANSVERSE
                    )
                    if (quarterTurn) o.outHeight.toFloat() / o.outWidth
                    else o.outWidth.toFloat() / o.outHeight
                } else null
            }.getOrNull()
        }
    }
    return (fromThumb ?: fromFile ?: (4 / 3f)).coerceIn(MEDIA_MIN_RATIO, MEDIA_MAX_RATIO)
}

/** The length of a downloaded video that came without one, read from the file. */
@Composable
private fun rememberVideoLength(media: MediaAttachment): String? {
    val path = media.urlOrPath.takeIf { media.isDownloaded && it.isNotBlank() }
    val length by produceState<String?>(null, path) {
        if (path == null) return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val retriever = android.media.MediaMetadataRetriever()
            try {
                runCatching {
                    retriever.setDataSource(path)
                    retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()?.takeIf { it > 0 }?.let { formatClock((it / 1000).toInt()) }
                }.getOrNull()
            } finally {
                retriever.release()
            }
        }
    }
    return length
}

/** "PDF · 1.2 MB", with [received] in place of the size while the file downloads. */
private fun documentSubtitle(context: android.content.Context, media: MediaAttachment, received: String?): String? {
    val ext = media.fileName?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() && it.length <= 5 }?.uppercase()
    val size = received
        ?: media.fileLength?.takeIf { it > 0 }?.let { android.text.format.Formatter.formatShortFileSize(context, it) }
    return listOfNotNull(ext, size).joinToString(" · ").ifBlank { null }
}

@Composable
fun MediaRenderer(
    media: MediaAttachment, messageId: String, isMine: Boolean, playedCount: Int = 0,
    sendStatus: MessageStatus = MessageStatus.SENT, sendProgress: Int? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    /** Percent while downloading (tap cancels), null when not downloading. */
    downloadProgress: Int? = null,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(16.dp),
    /** Drawn on top of an image/video (e.g. the timestamp pill when there is no caption). */
    overlay: (@Composable BoxScope.() -> Unit)? = null,
    /** The time and ticks, for media that lay them out themselves (voice notes and audio files). */
    footer: (@Composable () -> Unit)? = null
) {
    val busy = isMine && (sendStatus == MessageStatus.SENDING || sendStatus == MessageStatus.FAILED)
    val cs = MaterialTheme.colorScheme
    val contentColor = Color.White

    when (media.type) {
        MediaType.IMAGE, MediaType.VIDEO -> {
            val isVideo = media.type == MediaType.VIDEO
            val ratio = rememberMediaRatio(media)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .clip(shape)
                    .background(contentColor.copy(alpha = 0.08f))
                    .combinedClickable(onClick = onClick, onLongClick = onLongClick),
                contentAlignment = Alignment.Center
            ) {
                val imageModel: Any? =
                    if (!isVideo && media.isDownloaded && media.urlOrPath.isNotBlank()) media.urlOrPath else media.thumbnail
                if (imageModel != null) {
                    coil3.compose.AsyncImage(
                        model = imageModel,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                }
                val context = LocalContext.current
                if (busy) {
                    UploadBadge(sendStatus, sendProgress, media.fileLength ?: 0L)
                } else if (isVideo || !media.isDownloaded) {
                    Box(
                        modifier = Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (media.isDownloaded) {
                            Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(30.dp))
                        } else {
                            DownloadRing(downloadProgress, Color.White, 44.dp)
                        }
                    }
                    // how much has arrived, just under the ring
                    val received = downloadProgress?.takeUnless { media.isDownloaded }
                        ?.let { transferLabel(context, it, media.fileLength ?: 0L) }
                    received?.let { TransferPill(it) }
                }
                // video length and, until downloaded, the size: bottom-left, mirrors the time pill
                val length = if (isVideo) media.durationText?.takeIf { it.isNotBlank() }
                    ?: rememberVideoLength(media) else null
                val size = media.fileLength
                    ?.takeIf { it > 0 && !media.isDownloaded && !busy && downloadProgress == null }
                    ?.let { android.text.format.Formatter.formatShortFileSize(context, it) }
                val details = listOfNotNull(length, size).joinToString(" · ")
                if (details.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.55f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            if (isVideo) {
                                Icon(Icons.Filled.Videocam, null, tint = Color.White, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(3.dp))
                            }
                            Text(details, fontSize = 10.sp, color = Color.White)
                        }
                    }
                }
                overlay?.invoke(this)
            }
        }
        MediaType.VOICE -> VoiceMessagePlayer(
            playedCount = if (isMine) playedCount else null,
            playedByMe = !isMine && playedCount > 0,
            media = media,
            messageId = messageId,
            contentColor = contentColor,
            onClick = onClick,
            sendStatus = if (busy) sendStatus else MessageStatus.SENT, sendProgress = sendProgress,
            onLongClick = onLongClick,
            downloadProgress = downloadProgress,
            time = footer
        )

        MediaType.AUDIO -> AudioFileMessage(
            playedCount = if (isMine) playedCount else null,
            media = media,
            messageId = messageId,
            contentColor = contentColor,
            onClick = onClick,
            onLongClick = onLongClick,
            sendStatus = if (busy) sendStatus else MessageStatus.SENT,
            sendProgress = sendProgress,
            downloadProgress = downloadProgress,
            time = footer
        )

        MediaType.DOCUMENT -> {
            val received = downloadProgress?.takeUnless { media.isDownloaded }
                ?.let { transferLabel(LocalContext.current, it, media.fileLength ?: 0L) }
            val subtitle = if (busy) sendLabel(sendStatus, sendProgress, media.fileLength ?: 0L)
                           else documentSubtitle(LocalContext.current, media, received)
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(contentColor.copy(alpha = 0.07f))
                    .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(contentColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        busy -> InlineUploadRing(sendStatus, sendProgress, contentColor, 30.dp)
                        !media.isDownloaded -> DownloadRing(downloadProgress, contentColor, 34.dp)
                        else -> Icon(Icons.AutoMirrored.Filled.InsertDriveFile, null, tint = contentColor, modifier = Modifier.size(22.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        media.fileName ?: stringResource(R.string.ui_document), color = contentColor,
                        fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    subtitle?.let {
                        Spacer(Modifier.height(2.dp))
                        Text(it, color = contentColor.copy(alpha = 0.6f), fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
        MediaType.STICKER -> {
            StickerImage(
                path = if (media.isDownloaded && media.urlOrPath.isNotBlank()) media.urlOrPath else null,
                modifier = Modifier.size(STICKER_SIZE)
            )
        }
    }
}

/** A length as m:ss, or h:mm:ss from an hour on, where the hours have no limit (as WhatsApp shows it). */
internal fun formatClock(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0L)
    val hours = s / 3600
    val minutes = s % 3600 / 60
    val seconds = s % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

internal fun formatClock(totalSeconds: Int): String = formatClock(totalSeconds.toLong())

@Composable
private fun BoxScope.TransferPill(text: String) {
    Surface(
        modifier = Modifier.align(Alignment.Center).offset(y = 42.dp),
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.55f)
    ) {
        Text(
            text, fontSize = 10.sp, color = Color.White,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun BoxScope.UploadBadge(status: MessageStatus, progress: Int?, total: Long) {
    Box(
        Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.28f)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center
        ) {
            if (status == MessageStatus.FAILED) {
                Icon(Icons.Filled.Refresh, stringResource(R.string.ui_retry), tint = Color.White, modifier = Modifier.size(26.dp))
            } else {
                val p = progress ?: 0
                if (p <= 0) CircularProgressIndicator(
                    Modifier.size(44.dp), color = Color.White, strokeWidth = 3.dp
                ) else CircularProgressIndicator(
                    progress = { p / 100f }, modifier = Modifier.size(44.dp),
                    color = Color.White, trackColor = Color.White.copy(alpha = 0.25f), strokeWidth = 3.dp
                )
                Icon(Icons.Filled.Close, stringResource(R.string.ui_cancel), tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
    if (status == MessageStatus.SENDING) {
        transferLabel(LocalContext.current, progress ?: 0, total)?.let { TransferPill(it) }
    }
}

/**
 * Download state for media that isn't on the phone yet: a download arrow, or while downloading a
 * progress ring around an X (tapping cancels). Indeterminate until the first bytes arrive.
 */
@Composable
internal fun DownloadRing(progress: Int?, tint: Color, ringSize: Dp) {
    val label = progress?.let { stringResource(R.string.ui_downloading_x_percent, it) }
        ?: stringResource(R.string.ui_download)
    Box(
        Modifier.size(ringSize).semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        if (progress == null) {
            Icon(Icons.Filled.Download, null, tint = tint, modifier = Modifier.size(ringSize * 0.62f))
        } else {
            if (progress <= 0) {
                CircularProgressIndicator(Modifier.size(ringSize), color = tint, strokeWidth = 3.dp)
            } else {
                val animated by animateFloatAsState(progress / 100f, effectsDefault(), label = "dl-progress")
                CircularProgressIndicator(
                    progress = { animated }, modifier = Modifier.size(ringSize), color = tint,
                    strokeWidth = 3.dp, trackColor = tint.copy(alpha = 0.25f)
                )
            }
            Icon(Icons.Filled.Close, null, tint = tint, modifier = Modifier.size(ringSize * 0.42f))
        }
    }
}

@Composable
internal fun InlineUploadRing(status: MessageStatus, progress: Int?, tint: Color, ringSize: Dp) {
    Box(Modifier.size(ringSize), contentAlignment = Alignment.Center) {
        if (status == MessageStatus.FAILED) {
            Icon(Icons.Filled.Refresh, stringResource(R.string.ui_retry), tint = tint, modifier = Modifier.size(ringSize * 0.6f))
        } else {
            val p = progress ?: 0
            if (p <= 0) CircularProgressIndicator(Modifier.fillMaxSize(), color = tint, strokeWidth = 2.5.dp)
            else CircularProgressIndicator(
                progress = { p / 100f }, modifier = Modifier.fillMaxSize(),
                color = tint, trackColor = tint.copy(alpha = 0.2f), strokeWidth = 2.5.dp
            )
            Icon(Icons.Filled.Close, stringResource(R.string.ui_cancel), tint = tint, modifier = Modifier.size(ringSize * 0.4f))
        }
    }
}

@Composable
private fun sendLabel(status: MessageStatus, progress: Int?, total: Long): String? = when (status) {
    MessageStatus.FAILED -> stringResource(R.string.ui_failed_tap_to_retry)
    MessageStatus.SENDING -> if ((progress ?: 0) > 0) listOfNotNull(
        stringResource(R.string.ui_sending_progress, progress ?: 0),
        transferLabel(LocalContext.current, progress ?: 0, total)
    ).joinToString(" · ") else stringResource(R.string.ui_sending)
    else -> null
}

/** Names for "@number" mentions, keyed by the number: group members, and "You" for this account. */
internal val LocalMentionNames = androidx.compose.runtime.staticCompositionLocalOf<Map<String, String>> { emptyMap() }

/** What tapping inside a message does beyond opening an address. */
internal class MessageActions(
    val onMention: (String) -> Unit,
    val onSender: (String) -> Unit,
    val onGroupInvite: (String) -> Unit,
    /** Null while edit history is off, when "Edited" is only a label. */
    val onEditHistory: ((ChatMessage) -> Unit)? = null,
    val onPollVote: (ChatMessage, String) -> Unit = { _, _ -> },
    val onPollVotes: (ChatMessage) -> Unit = {}
)

internal val LocalMessageActions = androidx.compose.runtime.staticCompositionLocalOf<MessageActions?> { null }

/** Tags a mention in the drawn text, and starts the address a tap on one is reported as. */
private const val MENTION_TAG = "mention"
private const val MENTION_URL = "mention:"

/** Shows "@number" as "@Name" where the number is known, and marks every mention in [color]. */
internal fun withMentions(text: String, names: Map<String, String>, color: Color): androidx.compose.ui.text.AnnotatedString =
    androidx.compose.ui.text.buildAnnotatedString {
        var last = 0
        for (match in MENTION_PATTERN.findAll(text)) {
            append(text.substring(last, match.range.first))
            val number = match.groupValues[1]
            pushStringAnnotation(MENTION_TAG, number)
            withStyle(androidx.compose.ui.text.SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) {
                append("@" + (names[number] ?: number))
            }
            pop()
            last = match.range.last + 1
        }
        append(text.substring(last))
    }

/** Space between the end of the last text line and the time when they share a line. */
private val FOOTER_GAP = 8.dp

/**
 * Any bubble content with the time footer: at its end when both fit on one line, as in WhatsApp,
 * otherwise in the corner below it.
 */
@Composable
internal fun InlineFooter(modifier: Modifier = Modifier, footer: @Composable () -> Unit, content: @Composable () -> Unit) {
    Layout(modifier = modifier, content = { content(); footer() }) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val contentP = measurables[0].measure(loose)
        val footerP = measurables[1].measure(loose)
        val inlineWidth = contentP.width + FOOTER_GAP.roundToPx() + footerP.width
        val inline = inlineWidth <= constraints.maxWidth
        val width = (if (inline) inlineWidth else maxOf(contentP.width, footerP.width))
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = (if (inline) maxOf(contentP.height, footerP.height) else contentP.height + footerP.height)
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            contentP.placeRelative(0, if (inline) (height - contentP.height) / 2 else 0)
            footerP.placeRelative(width - footerP.width, height - footerP.height)
        }
    }
}

/**
 * Message text with the time/ticks footer, sized like WhatsApp and Telegram:
 * the bubble is as wide as the widest wrapped line (not the full available width), and the
 * footer sits at the end of the last line when it fits there, otherwise on its own row.
 */
@Composable
private fun MessageTextWithFooter(
    text: String,
    color: Color,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit
) {
    // Text's onTextLayout runs inside its measure pass, so the result is ready right after
    // measuring it below. A plain holder (not state): reading it must not trigger recomposition.
    val layoutHolder = remember { arrayOfNulls<TextLayoutResult>(1) }
    Layout(
        modifier = modifier,
        content = {
            val names = LocalMentionNames.current
            val mentionColor = MaterialTheme.colorScheme.primary
            val mentioned = remember(text, names, mentionColor) { withMentions(text, names, mentionColor) }
            // found after mentions are named, so the positions match what is drawn
            // mentions can be tapped too, and nothing inside one counts as an address
            val links = remember(mentioned) {
                val mentions = mentioned.getStringAnnotations(MENTION_TAG, 0, mentioned.length)
                    .map { MessageLink(it.start, it.end, MENTION_URL + it.item) }
                val others = findLinks(mentioned.text).filter { link ->
                    mentions.none { link.start < it.end && it.start < link.end }
                }
                (others + mentions).sortedBy { it.start }
            }
            val shown = remember(mentioned, links, mentionColor) {
                if (links.isEmpty()) mentioned else buildAnnotatedString {
                    append(mentioned)
                    val style = SpanStyle(color = mentionColor, textDecoration = TextDecoration.Underline)
                    links.filterNot { it.url.startsWith(MENTION_URL) }.forEach { addStyle(style, it.start, it.end) }
                }
            }
            val context = LocalContext.current
            val uriHandler = LocalUriHandler.current
            val failed = stringResource(R.string.ui_couldn_t_open_link)
            val actions = LocalMessageActions.current
            val open = remember(context, uriHandler, failed, actions) {
                { link: MessageLink ->
                    val invite = groupInviteCode(link.url)
                    when {
                        link.url.startsWith(MENTION_URL) -> actions?.onMention?.invoke(link.url.removePrefix(MENTION_URL))
                        invite != null && actions != null -> actions.onGroupInvite(invite)
                        else -> runCatching { uriHandler.openUri(link.url) }.onFailure {
                            Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
                        }
                    }
                    Unit
                }
            }
            val currentLongClick by rememberUpdatedState(onLongClick)
            val longPress = remember { { currentLongClick() } }
            val linkLabels = links.map {
                val label = if (it.url.startsWith(MENTION_URL)) R.string.mention_view else R.string.ui_open_link_x
                stringResource(label, shown.text.substring(it.start, it.end))
            }
            Text(
                text = shown, fontSize = 15.sp, lineHeight = 20.sp, color = color,
                onTextLayout = { layoutHolder[0] = it },
                modifier = Modifier
                    .messageLinkTaps(links, { layoutHolder[0] }, open, longPress)
                    // screen readers can't aim at part of a text, so each link is also an action
                    .then(
                        if (links.isEmpty()) Modifier else Modifier.semantics {
                            customActions = links.mapIndexed { i, link ->
                                CustomAccessibilityAction(linkLabels[i]) { open(link); true }
                            }
                        }
                    )
            )
            footer()
        },
        measurePolicy = remember {
            object : MeasurePolicy {
                override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
                    val loose = constraints.copy(minWidth = 0, minHeight = 0)
                    val textP = measurables[0].measure(loose)
                    val footerP = measurables[1].measure(loose)
                    val gap = FOOTER_GAP.roundToPx()
                    val maxW = constraints.maxWidth
                    val layout = layoutHolder[0]

                    var widest = textP.width
                    var lastLine = textP.width
                    var lines = 1
                    if (layout != null && layout.lineCount > 0) {
                        lines = layout.lineCount
                        widest = 0
                        for (i in 0 until lines) {
                            widest = maxOf(widest, ceil(layout.getLineRight(i) - layout.getLineLeft(i)).toInt())
                        }
                        val last = lines - 1
                        lastLine = ceil(layout.getLineRight(last) - layout.getLineLeft(last)).toInt()
                        widest = widest.coerceAtMost(textP.width)
                    }
                    val inline = lastLine + gap + footerP.width
                    // a last line written the other way round from the bubble has its free space on
                    // the wrong side, so the time goes below it instead
                    val crossDirection = layout != null && layout.lineCount > 0 &&
                        (layout.getParagraphDirection(lines - 1) == ResolvedTextDirection.Rtl) != (layoutDirection == LayoutDirection.Rtl)
                    val (w, h, footerY) = when {
                        // footer fits after the last line (widening the bubble up to the max width)
                        inline <= maxW && !crossDirection ->
                            Triple(maxOf(widest, inline), maxOf(textP.height, footerP.height), null)
                        // footer drops to its own row
                        else -> Triple(maxOf(widest, footerP.width), textP.height + footerP.height, textP.height)
                    }
                    val width = w.coerceIn(constraints.minWidth, maxW)
                    val height = h.coerceIn(constraints.minHeight, constraints.maxHeight)
                    return layout(width, height) {
                        textP.placeRelative(0, 0)
                        footerP.placeRelative(width - footerP.width, footerY ?: (height - footerP.height))
                    }
                }

                override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
                    measurables[0].maxIntrinsicWidth(height) + FOOTER_GAP.roundToPx() + measurables[1].maxIntrinsicWidth(height)

                override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
                    maxOf(measurables[0].minIntrinsicWidth(height), measurables[1].maxIntrinsicWidth(height))

                override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
                    measurables[0].maxIntrinsicHeight(width) + measurables[1].maxIntrinsicHeight(width)

                override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
                    measurables[0].minIntrinsicHeight(width) + measurables[1].minIntrinsicHeight(width)
            }
        }
    )
}

/**
 * Message text is always white, so a pale bubble (light themes) is swapped for a deep, rich one in the
 * same hue: a saturated green for sent messages, a dark slate for received ones, as WhatsApp's dark
 * bubbles are. Bubbles that are already dark are left as they are.
 */
internal fun whiteTextBackground(color: Color, hueFrom: Color, saturation: Float, value: Float): Color {
    if (color.luminance() <= 0.18f) return color
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(hueFrom.toArgb(), hsv)
    // a grey source (the Mono palette) has no hue, so the bubble stays a neutral grey
    return if (hsv[1] < 0.12f) Color.hsv(0f, 0f, value) else Color.hsv(hsv[0], saturation, value)
}
