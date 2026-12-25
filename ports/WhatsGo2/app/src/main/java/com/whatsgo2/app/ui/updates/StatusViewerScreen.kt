package com.whatsgo2.app.ui.updates

import com.whatsgo2.app.ui.theme.spatialDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.effectsDefault
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.runtime.rememberCoroutineScope

import androidx.compose.material.icons.automirrored.filled.Send

import androidx.compose.ui.focus.onFocusChanged

import androidx.compose.ui.semantics.customActions

import androidx.compose.ui.semantics.CustomAccessibilityAction

import androidx.compose.ui.unit.LayoutDirection

import androidx.compose.ui.platform.LocalLayoutDirection

import androidx.compose.ui.platform.LocalDensity

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.util.VelocityTracker

import androidx.compose.foundation.gestures.awaitEachGesture


import androidx.compose.material3.IconButton

import androidx.compose.ui.semantics.Role

import com.whatsgo2.app.core.audioSaveName
import com.whatsgo2.app.ui.components.ConfirmDialog
import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource
import coil3.compose.AsyncImage
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.whatsgo2.app.core.db.StatusEntity
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whatsgo2.app.core.MediaSaver
import com.whatsgo2.app.ui.components.rememberGalleryAccess
import com.whatsgo2.app.core.PhoneFormatter
import com.whatsgo2.app.core.db.StatusDao
import com.whatsgo2.app.ui.TimeFormatter
import com.whatsgo2.app.ui.theme.spatialNoBounce
import com.whatsgo2.app.ui.theme.spatialFast
import com.whatsgo2.app.ui.theme.Corner
import com.whatsgo2.app.ui.components.PersonPhotoContent
import com.whatsgo2.app.ui.components.PhotoViewerDialog
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.components.Avatar
import com.whatsgo2.app.ui.components.AvatarFallback
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

private const val STATUS_DURATION_MS = 5000L
private const val TICK_MS = 50L

/** A one-line reply to someone's status, sent to your chat with them. */
@Composable
private fun StatusReplyBar(onFocus: (Boolean) -> Unit, onSend: suspend (String) -> Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val sent = stringResource(R.string.ui_reply_sent)
    val failed = stringResource(R.string.ui_couldn_t_send_reply)
    Row(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        androidx.compose.material3.TextField(
            value = text,
            onValueChange = { text = it.take(1000) },
            modifier = Modifier.weight(1f).onFocusChanged { onFocus(it.isFocused) },
            placeholder = { Text(stringResource(R.string.ui_reply)) },
            maxLines = 3,
            shape = RoundedCornerShape(50),
            colors = androidx.compose.material3.TextFieldDefaults.colors(
                focusedContainerColor = Color.Black.copy(alpha = 0.6f),
                unfocusedContainerColor = Color.Black.copy(alpha = 0.6f),
                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedPlaceholderColor = Color.White.copy(alpha = 0.7f), unfocusedPlaceholderColor = Color.White.copy(alpha = 0.7f),
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                cursorColor = Color.White
            )
        )
        androidx.compose.material3.FilledIconButton(
            onClick = {
                val reply = text.trim()
                if (reply.isEmpty() || sending) return@FilledIconButton
                sending = true
                scope.launch {
                    val ok = onSend(reply)
                    sending = false
                    android.widget.Toast.makeText(context, if (ok) sent else failed, android.widget.Toast.LENGTH_SHORT).show()
                    if (ok) {
                        text = ""
                        focus.clearFocus()
                    }
                }
            },
            enabled = text.isNotBlank() && !sending,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.ui_send_reply))
        }
    }
}

internal fun statusMimeType(mediaType: String, mimetype: String): String =
    mimetype.substringBefore(';').trim().lowercase().takeIf { '/' in it } ?: when (mediaType.lowercase()) {
        "video" -> "video/mp4"
        "voice" -> "audio/ogg"
        else -> "image/jpeg"
    }

/** A status's own colour; black when it has none. */
private fun statusBackground(status: StatusEntity): Color =
    if (status.backgroundColor == 0L) Color.Black else Color(status.backgroundColor.toInt()).copy(alpha = 1f)

/** Who has seen one of your statuses. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusViewersSheet(viewers: Flow<List<StatusDao.ViewerRow>>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val rows by viewers.collectAsStateWithLifecycle(initialValue = null)
    AppBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            val list = rows
            Text(
                if (list == null) stringResource(R.string.ui_viewed_by)
                else pluralStringResource(R.plurals.ui_status_views, list.size, list.size),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 12.dp).semantics { heading() }
            )
            when {
                list == null -> CircularProgressIndicator(Modifier.padding(16.dp).align(Alignment.CenterHorizontally))
                list.isEmpty() -> Text(
                    stringResource(R.string.ui_no_views_yet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
                else -> LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(list, key = { _, row -> row.jid }) { index, row ->
                        val top = if (index == 0) 20.dp else 4.dp
                        val bottom = if (index == list.lastIndex) 20.dp else 4.dp
                        val name = row.name.ifBlank { PhoneFormatter.format(context, row.jid) }
                        Surface(
                            shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            ListItem(
                                headlineContent = { Text(name, maxLines = 1) },
                                supportingContent = { Text(TimeFormatter.relative(context, row.viewedAt)) },
                                leadingContent = { Avatar(row.avatarPath, 40.dp, fallback = AvatarFallback.Initial(name)) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun statusPageAfterTap(current: Int, count: Int, direction: Int): Int? =
    (current + direction).takeIf { it in 0 until count }

internal fun statusOwnerStartIndex(direction: Int, count: Int): Int =
    if (direction < 0) (count - 1).coerceAtLeast(0) else 0

@Composable
fun StatusViewerScreen(
    statuses: List<StatusEntity>,
    startIndex: Int = 0,
    onViewed: (StatusEntity) -> Unit,
    onDownload: (StatusEntity) -> Unit,
    onDelete: (StatusEntity) -> Unit,
    onClose: () -> Unit,
    onSwipeUser: (Int) -> Boolean = { false },
    displayName: String? = null,
    avatarPath: String? = null,
    onMessage: (StatusEntity) -> Unit = {},
    onCall: (StatusEntity, Boolean) -> Unit = { _, _ -> },
    active: Boolean = true,
    viewerCounts: Map<String, Int> = emptyMap(),
    viewers: (String) -> Flow<List<StatusDao.ViewerRow>> = { emptyFlow() },
    /** Sends a reply to someone else's status; true when it went. Null hides the reply field. */
    onReply: (suspend (StatusEntity, String) -> Boolean)? = null,
    /** How many of these statuses were watched without telling the poster. */
    pendingReceipts: Int = 0,
    onSendReceipt: () -> Unit = {}
) {
    if (statuses.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    val pagerState = rememberPagerState(
        initialPage = startIndex.coerceIn(0, statuses.lastIndex)
    ) { statuses.size }
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var videoProgress by remember { mutableStateOf(0f) }
    var videoEnded by remember { mutableStateOf(false) }
    var deleteConfirmTarget by remember { mutableStateOf<StatusEntity?>(null) }
    var viewersOf by remember { mutableStateOf<StatusEntity?>(null) }
    // the timer stops while a sheet or dialog covers the status
    var held by remember { mutableStateOf(false) }
    var manuallyPaused by remember { mutableStateOf(false) }
    var replying by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var profileOpen by remember { mutableStateOf(false) }
    var photoOpen by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    val galleryAccess = rememberGalleryAccess()
    var dragY by remember { mutableFloatStateOf(0f) }
    var viewerHeight by remember { mutableIntStateOf(1) }
    var dismissing by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val paused = !active || viewersOf != null || deleteConfirmTarget != null || held || manuallyPaused || replying || menuOpen || profileOpen || photoOpen || dragY > 0f || dismissing
    val latestPaused by rememberUpdatedState(paused)
    val latestSwipeUser by rememberUpdatedState(onSwipeUser)

    LaunchedEffect(pagerState.currentPage, statuses.size) {
        if (statuses.isEmpty()) return@LaunchedEffect
        if (pagerState.currentPage > statuses.lastIndex) {
            pagerState.scrollToPage(statuses.lastIndex)
            return@LaunchedEffect
        }
        val current = statuses.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
        onViewed(current)
        manuallyPaused = false
        menuOpen = false
        progress.snapTo(0f)
        videoProgress = 0f
        videoEnded = false

        val isVideo = current.mediaType.lowercase() in setOf("video", "voice")
        if (isVideo) {
            while (!videoEnded) {
                progress.snapTo(videoProgress.coerceIn(0f, 1f))
                delay(50)
            }
            if (pagerState.currentPage < statuses.lastIndex) {
                pagerState.animateScrollToPage(pagerState.currentPage + 1)
            } else {
                onClose()
            }
        } else {
            while (progress.value < 1f) {
                delay(TICK_MS)
                if (!latestPaused) progress.snapTo((progress.value + TICK_MS.toFloat() / STATUS_DURATION_MS).coerceAtMost(1f))
            }
            if (pagerState.currentPage < statuses.lastIndex) {
                pagerState.animateScrollToPage(pagerState.currentPage + 1)
            } else {
                onClose()
            }
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        if (statuses.isEmpty()) return@LaunchedEffect
        val current = statuses.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
        val needsDownload = !current.fromMe &&
            current.mediaType.lowercase() in setOf("image", "video", "voice") &&
            current.localPath == null
        if (needsDownload) onDownload(current)
    }

    val replyBarClearance = 140.dp
    // swiping down drags the status with your finger, and closes it past a third of the way
    val closeDistance = with(LocalDensity.current) { 80.dp.toPx() }
    val flingVelocity = with(LocalDensity.current) { 800.dp.toPx() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { viewerHeight = it.height.coerceAtLeast(1) }
            // a drag cancels whatever button it began on, so a swipe never counts as a press
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // the reply field keeps its own drags, for moving the cursor and selecting text
                    if (down.position.y > size.height - replyBarClearance.toPx()) return@awaitEachGesture
                    var travelled = androidx.compose.ui.geometry.Offset.Zero
                    do {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes
                            .firstOrNull { it.id == down.id } ?: break
                        travelled += change.positionChange()
                        if (travelled.getDistance() > viewConfiguration.touchSlop) change.consume()
                    } while (change.pressed)
                }
            }
            .background(Color.Black.copy(alpha = (1f - dragY / viewerHeight).coerceIn(0f, 1f)))
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = true,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                translationY = dragY
                alpha = 1f - (dragY / (closeDistance * 3)).coerceIn(0f, 0.5f)
            }
        ) { page ->
            statuses.getOrNull(page)?.let { status ->
                StatusContent(
                    status = status,
                    paused = paused,
                    onVideoProgress = { videoProgress = it },
                    onVideoEnded = { videoEnded = true },
                    onDownload = { onDownload(status) }
                )
            }
        }

        // tap the start side for the previous status, the rest for the next; hold to pause
        val previousLabel = stringResource(R.string.ui_previous_status)
        val nextLabel = stringResource(R.string.ui_next_status)
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        fun previous() {
            val page = statusPageAfterTap(pagerState.currentPage, statuses.size, -1)
            if (page != null) scope.launch { pagerState.animateScrollToPage(page) }
            else latestSwipeUser(-1)
        }
        fun next() {
            val page = statusPageAfterTap(pagerState.currentPage, statuses.size, 1)
            if (page != null) scope.launch { pagerState.animateScrollToPage(page) }
            else if (!latestSwipeUser(1)) onClose()
        }
        Box(
            Modifier.fillMaxSize()
                .pointerInput(statuses.size, rtl, closeDistance, flingVelocity) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (dismissing) return@awaitEachGesture
                        settleJob?.cancel()
                        held = true
                        var totalX = 0f
                        var totalY = 0f
                        var dragging = false
                        var horizontal = false
                        val velocity = VelocityTracker()
                        velocity.addPosition(down.uptimeMillis, down.position)
                        var moved = false
                        val pressedAt = down.uptimeMillis
                        var releasedAt = pressedAt
                        try {
                            do {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                releasedAt = change.uptimeMillis
                                velocity.addPosition(change.uptimeMillis, change.position)
                                val delta = change.position - change.previousPosition
                                totalX += delta.x
                                totalY += delta.y
                                if (!moved && (kotlin.math.abs(totalX) > viewConfiguration.touchSlop ||
                                            kotlin.math.abs(totalY) > viewConfiguration.touchSlop)) {
                                    moved = true
                                    dragging = totalY > 0f && kotlin.math.abs(totalY) > kotlin.math.abs(totalX)
                                    horizontal = kotlin.math.abs(totalX) > kotlin.math.abs(totalY)
                                    if (dragging) dragY = totalY.coerceAtLeast(0f)
                                } else if (dragging) {
                                    dragY = (dragY + delta.y).coerceAtLeast(0f)
                                }
                                if (dragging || horizontal) change.consume()
                            } while (change.pressed)
                            if (dragging) {
                                val shouldClose = dragY >= closeDistance ||
                                    (dragY > viewConfiguration.touchSlop && velocity.calculateVelocity().y > flingVelocity)
                                val initialVelocity = velocity.calculateVelocity().y
                                val target = if (shouldClose) size.height.toFloat() else 0f
                                dismissing = shouldClose
                                settleJob = scope.launch {
                                    val animation = Animatable(dragY)
                                    animation.animateTo(target, if (shouldClose) tween(durationMillis = 160, easing = androidx.compose.animation.core.FastOutLinearInEasing) else spatialNoBounce(), initialVelocity = initialVelocity) {
                                        dragY = value.coerceAtLeast(0f)
                                    }
                                    if (shouldClose) onClose() else dragY = 0f
                                }
                            } else if (horizontal && kotlin.math.abs(totalX) > closeDistance) {
                                val direction = if (totalX < 0f) 1 else -1
                                latestSwipeUser(if (rtl) -direction else direction)
                            } else if (!moved && releasedAt - pressedAt < viewConfiguration.longPressTimeoutMillis) {
                                val startSide = if (rtl) down.position.x > size.width * 2f / 3 else down.position.x < size.width / 3f
                                if (startSide) previous() else next()
                            }
                        } finally {
                            held = false
                        }
                    }
                }
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(previousLabel) { previous(); true },
                        CustomAccessibilityAction(nextLabel) { next(); true }
                    )
                }
        )

        val current = statuses.getOrNull(pagerState.currentPage) ?: statuses.first()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .graphicsLayer { alpha = (1f - dragY / closeDistance).coerceIn(0f, 1f) }
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(Color.Black.copy(alpha = 0.78f))
                .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                statuses.forEachIndexed { idx, _ ->
                    val fraction = when {
                        idx < pagerState.currentPage -> 1f
                        idx > pagerState.currentPage -> 0f
                        else -> progress.value
                    }
                    Box(
                        Modifier.weight(1f).height(4.dp).clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.35f))
                    ) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(Color.White))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val senderName = if (current.fromMe) current.senderName else displayName ?: current.senderName
                Row(
                    modifier = Modifier.weight(1f).clip(MaterialTheme.shapes.large)
                        .clickable(enabled = !current.fromMe, role = Role.Button) { profileOpen = true }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                Avatar(
                    image = avatarPath,
                    size = 40.dp,
                    fallback = AvatarFallback.Initial(senderName)
                )
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(
                        senderName.ifBlank { stringResource(R.string.ui_unknown) },
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1
                    )
                    if (current.isDeleted) Text(
                        stringResource(R.string.ui_deleted), color = Color.White,
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(relativeTime(current.timestamp), color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.bodySmall)
                }
                }
                IconButton(onClick = { manuallyPaused = !manuallyPaused }) {
                    Icon(
                        if (manuallyPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        contentDescription = stringResource(if (manuallyPaused) R.string.ui_play else R.string.ui_pause),
                        tint = Color.White
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, stringResource(R.string.ui_more_options), tint = Color.White)
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        shape = MaterialTheme.shapes.extraLarge,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 0.dp
                    ) {
                        val mediaType = current.mediaType.lowercase()
                        if (!current.fromMe) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(stringResource(R.string.ui_message)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Message, null) },
                                onClick = { menuOpen = false; onMessage(current) }
                            )
                        }
                        if (mediaType in setOf("image", "video", "voice")) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(stringResource(if (current.localPath == null) R.string.ui_downloading_media else if (mediaType == "voice") R.string.attachment_view_once_save_audio else R.string.ui_save_to_gallery)) },
                                leadingIcon = { Icon(Icons.Filled.Download, null) },
                                enabled = current.localPath != null && !saving,
                                onClick = {
                                    menuOpen = false
                                    val path = current.localPath
                                    if (path != null) galleryAccess {
                                        saving = true
                                        scope.launch {
                                            val mime = statusMimeType(mediaType, current.mimetype)
                                            val voice = mediaType == "voice"
                                            val name = if (voice) MediaSaver.audioFileName(
                                                audioSaveName(
                                                    senderName, null, resources.getString(R.string.ui_voice_note),
                                                    current.timestamp
                                                ), mime
                                            ) else MediaSaver.displayName(if (mediaType == "video") "VID" else "IMG", mime)
                                            val savedAs = withContext(Dispatchers.IO) {
                                                MediaSaver.saveToGallery(context, path, mime, name)
                                                    ?.let { MediaSaver.savedName(context, it) ?: name }
                                            }
                                            saving = false
                                            val message = when {
                                                savedAs == null -> resources.getString(R.string.ui_couldn_t_save)
                                                voice -> resources.getString(R.string.audio_saved_as, savedAs)
                                                else -> resources.getString(R.string.ui_saved_to_gallery)
                                            }
                                            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            )
                        }
                        if (current.fromMe) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(stringResource(R.string.ui_delete_status_2)) },
                                leadingIcon = { Icon(Icons.Filled.Delete, null) },
                                onClick = { menuOpen = false; deleteConfirmTarget = current }
                            )
                        }
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, stringResource(R.string.ui_close), tint = Color.White)
                }
            }
            // watched with read receipts off: the poster is told only if you choose to
            androidx.compose.animation.AnimatedVisibility(
                visible = pendingReceipts > 0,
                enter = androidx.compose.animation.expandVertically(spatialDefault()) + androidx.compose.animation.fadeIn(effectsDefault()),
                exit = androidx.compose.animation.shrinkVertically(spatialDefault()) + androidx.compose.animation.fadeOut(effectsFast())
            ) {
                Box(Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.FilledTonalButton(onClick = onSendReceipt) {
                        Icon(Icons.Filled.DoneAll, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.ui_send_read_receipt))
                    }
                }
            }
        }

        val shown = statuses.getOrNull(pagerState.currentPage)
        if (shown != null && shown.fromMe) {
            val count = viewerCounts[shown.id] ?: 0
            FilledTonalButton(
                onClick = { viewersOf = shown },
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().graphicsLayer { alpha = (1f - dragY / closeDistance).coerceIn(0f, 1f) }.padding(16.dp)
            ) {
                Icon(Icons.Filled.Visibility, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(pluralStringResource(R.plurals.ui_status_views, count, count))
            }
        }

        val replyTo = statuses.getOrNull(pagerState.currentPage)?.takeIf { !it.fromMe }
        if (onReply != null && replyTo != null) {
            key(replyTo.id) { StatusReplyBar(
                onFocus = { replying = it },
                onSend = { text -> onReply(replyTo, text) },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().graphicsLayer { alpha = (1f - dragY / closeDistance).coerceIn(0f, 1f) }
            ) }
        }

        if (profileOpen && shown != null && !shown.fromMe) {
            val name = displayName?.takeIf { it.isNotBlank() } ?: shown.senderName.ifBlank { stringResource(R.string.ui_unknown) }
            AppBottomSheet(onDismiss = { profileOpen = false }) {
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Avatar(
                        avatarPath, 88.dp,
                        modifier = Modifier.clickable(role = Role.Button,
                            onClickLabel = stringResource(R.string.ui_view_profile_photo)) { photoOpen = true },
                        fallback = AvatarFallback.Initial(name)
                    )
                    Text(name, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() })
                    if (shown.senderJid.substringAfter("@", "") == "s.whatsapp.net") {
                        Text(PhoneFormatter.format(context, shown.senderJid),
                            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.FilledTonalButton(onClick = { profileOpen = false; onMessage(shown) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.AutoMirrored.Filled.Message, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.ui_message), maxLines = 1)
                        }
                        androidx.compose.material3.FilledTonalIconButton(onClick = { profileOpen = false; onCall(shown, false) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Call, stringResource(R.string.ui_voice_call))
                        }
                        androidx.compose.material3.FilledTonalIconButton(onClick = { profileOpen = false; onCall(shown, true) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Videocam, stringResource(R.string.ui_video_call))
                        }
                    }
                }
            }
        }

        if (photoOpen && shown != null && !shown.fromMe) {
            val name = displayName?.takeIf { it.isNotBlank() } ?: shown.senderName
            PhotoViewerDialog(onDismiss = { photoOpen = false }) {
                PersonPhotoContent(shown.senderJid, name, avatarPath, onDismiss = { photoOpen = false })
            }
        }

        viewersOf?.let { target ->
            StatusViewersSheet(viewers(target.id), onDismiss = { viewersOf = null })
        }

        deleteConfirmTarget?.let { target ->
            ConfirmDialog(
                title = stringResource(R.string.ui_delete_status),
                text = if (target.fromMe) stringResource(R.string.ui_this_will_delete_the_status_for)
                else stringResource(R.string.ui_removes_this_status_from_updates_on),
                confirmLabel = stringResource(R.string.ui_delete),
                destructive = true,
                onConfirm = { onDelete(target); deleteConfirmTarget = null },
                onDismiss = { deleteConfirmTarget = null }
            )
        }
    }
}

@Composable
private fun StatusContent(
    status: StatusEntity,
    paused: Boolean,
    onVideoProgress: (Float) -> Unit,
    onVideoEnded: () -> Unit,
    onDownload: () -> Unit
) {
    when (status.mediaType.lowercase()) {
        "text" -> TextStatusContent(status)
        "image" -> ImageStatusContent(status)
        "video" -> VideoStatusContent(status, paused, onDownload, onVideoProgress, onVideoEnded)
        "voice" -> Box(Modifier.fillMaxSize().background(statusBackground(status)), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(120.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Mic, stringResource(R.string.ui_voice_status), tint = Color.White, modifier = Modifier.size(56.dp))
                }
                if (status.localPath == null) CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
                // the player has no picture; it only drives the sound and the progress bar
                Box(Modifier.size(1.dp)) { VideoStatusContent(status, paused, onDownload, onVideoProgress, onVideoEnded) }
            }
        }
        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.ui_unsupported_status), color = Color.White)
        }
    }
}

@Composable
private fun TextStatusContent(status: StatusEntity) {
    Box(Modifier.fillMaxSize().background(statusBackground(status)), contentAlignment = Alignment.Center) {
        Text(
            text = status.text.ifBlank { "" },
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(32.dp)
        )
    }
}

@Composable
private fun ImageStatusContent(status: StatusEntity) {
    Box(Modifier.fillMaxSize()) {
        AsyncImage(
            model = status.localPath?.let(::File) ?: status.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
        if (status.localPath == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(56.dp, 0.dp)
                    .size(18.dp)
            ) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
            }
        }
        if (status.text.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 88.dp)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.75f))
                    .padding(16.dp)
            ) {
                Text(status.text, color = Color.White, fontSize = 15.sp)
            }
        }
    }
}

@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
private fun VideoStatusContent(
    status: StatusEntity,
    paused: Boolean,
    onDownload: () -> Unit,
    onProgress: (Float) -> Unit,
    onEnded: () -> Unit
) {
    val context = LocalContext.current
    val localPath = status.localPath
    val localAvailable by produceState<Boolean?>(initialValue = null, localPath) {
        value = localPath != null && withContext(Dispatchers.IO) { File(localPath).exists() }
    }

    if (localAvailable != true) {
        if (localAvailable == false) LaunchedEffect(status.id) { onDownload() }
        Box(Modifier.fillMaxSize()) {
            AsyncImage(
                model = status.thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(56.dp)
            ) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
            }
        }
        return
    }

    val readyPath = localPath ?: return
    val exoPlayer = remember(readyPath) {
        val ctx = context
        val file = File(readyPath)
        val uri = runCatching {
            androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        }.getOrElse { Uri.fromFile(file) }
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
            playWhenReady = true
        }
    }

    LaunchedEffect(exoPlayer, paused) { exoPlayer.playWhenReady = !paused }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) onEnded()
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer) {
        while (isActive) {
            val dur = exoPlayer.duration
            if (dur > 0) {
                onProgress((exoPlayer.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f))
            }
            delay(100)
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        if (status.text.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 88.dp)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.75f))
                    .padding(16.dp)
            ) {
                Text(status.text, color = Color.White, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun LoadingIndicator() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Color.White)
    }
}

