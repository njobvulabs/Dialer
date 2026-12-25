package com.whatsgo.app.ui.chat

import com.whatsgo.app.di.appContainer
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.foundation.layout.widthIn
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.whatsgo.app.R

import androidx.compose.ui.res.stringResource

import android.content.Context
import android.content.Intent
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.whatsgo.app.core.MediaSaver
import com.whatsgo.app.ui.chat.models.MediaType
import com.whatsgo.app.ui.theme.Corner
import com.whatsgo.app.ui.theme.effectsDefault
import com.whatsgo.app.ui.theme.effectsFast
import com.whatsgo.app.ui.theme.spatialDefault
import com.whatsgo.app.ui.theme.spatialFast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max

/** Extra button for the viewer's bottom group (e.g. "Change" on your own photo). */
data class ViewerAction(val icon: androidx.compose.ui.graphics.vector.ImageVector, val label: String, val onClick: () -> Unit)

/**
 * Full-screen viewer.
 *  - image: pinch zoom around the fingers, double-tap zoom to the tapped point, pan, swipe down to close, tap hides chrome
 *  - video: one compact card (scrubber, play/pause shape morph, time, speed, mute)
 *  - top bar: back, title, Save to gallery and Share, so that nothing else covers the media
 *  - [extraActions], if any, sit in a labelled group at the bottom
 * [title] and [caption] are optional so existing callers keep working.
 */
@Composable
fun MediaViewerScreen(
    mediaType: MediaType,
    filePath: String,
    onBack: () -> Unit,
    title: String? = null,
    caption: String? = null,
    extraActions: List<ViewerAction> = emptyList()
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    val scope = rememberCoroutineScope()
    var chromeVisible by remember { mutableStateOf(true) }
    var dismissProgress by remember { mutableFloatStateOf(0f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var toast by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    val isVideo = mediaType == MediaType.VIDEO
    val mime = remember(filePath, mediaType) { guessMime(filePath, isVideo) }

    val withGalleryAccess = com.whatsgo.app.ui.components.rememberGalleryAccess()
    val save: () -> Unit = {
        if (!saving) {
            saving = true
            scope.launch {
                val uri = withContext(Dispatchers.IO) {
                    MediaSaver.saveToGallery(
                        context, filePath, mime,
                        MediaSaver.displayName(if (isVideo) "VID" else "IMG", mime)
                    )
                }
                saving = false
                toast = resources.getString(if (uri != null) R.string.ui_saved_to_gallery else R.string.ui_couldn_t_save)
            }
        }
    }
    val onSave: () -> Unit = { withGalleryAccess(save) }
    val onShare: () -> Unit = {
        if (!shareFile(context, filePath, mime)) toast = resources.getString(R.string.ui_couldn_t_share_this_file)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 1f - dismissProgress * 0.85f))
    ) {
        when (mediaType) {
            MediaType.IMAGE -> ZoomableImage(
                model = File(filePath),
                onTap = { chromeVisible = !chromeVisible },
                onScaleChange = { zoom = it },
                onDismissProgress = { dismissProgress = it },
                onDismiss = onBack
            )
            MediaType.VIDEO -> VideoPlayerView(
                filePath = filePath,
                controlsVisible = chromeVisible,
                onToggleControls = { chromeVisible = !chromeVisible }
            )
            MediaType.DOCUMENT -> OpenDocument(filePath = filePath, onBack = onBack)
            else -> Unit
        }

        if (mediaType == MediaType.DOCUMENT) return@Box

        // ---- top bar ----
        AnimatedVisibility(
            visible = chromeVisible && dismissProgress == 0f,
            modifier = Modifier.align(Alignment.TopStart),
            enter = slideInVertically(spatialDefault()) { -it } + fadeIn(effectsDefault()),
            exit = slideOutVertically(effectsDefault()) { -it } + fadeOut(effectsFast())
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ViewerRoundButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back), onBack)
                Text(
                    // stored files are named after message ids, which mean nothing to a reader
                    text = title ?: stringResource(if (isVideo) R.string.ui_video else R.string.ui_photo),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                )
                ViewerRoundButton(Icons.Filled.Download, stringResource(R.string.ui_save), onSave, busy = saving)
                ViewerRoundButton(Icons.Filled.Share, stringResource(R.string.ui_share), onShare)
            }
        }

        // ---- zoom level pill (images) ----
        AnimatedVisibility(
            visible = zoom > 1.05f,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp),
            enter = scaleIn(spatialFast(), initialScale = 0.7f) + fadeIn(effectsDefault()),
            exit = scaleOut(effectsFast(), targetScale = 0.7f) + fadeOut(effectsFast())
        ) {
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f), contentColor = Color.White) {
                Text(
                    text = String.format("%.1f\u00D7", zoom),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // ---- bottom: caption + floating toolbar ----
        AnimatedVisibility(
            visible = chromeVisible && dismissProgress == 0f,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(spatialDefault()) { it } + fadeIn(effectsDefault()),
            exit = slideOutVertically(effectsDefault()) { it } + fadeOut(effectsFast())
        ) {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!caption.isNullOrBlank() && !isVideo) {
                    Surface(
                        shape = RoundedCornerShape(Corner.Large),
                        color = Color.Black.copy(alpha = 0.55f),
                        contentColor = Color.White
                    ) {
                        Text(
                            caption,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
                if (extraActions.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(30.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 6.dp
                    ) {
                        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            extraActions.forEachIndexed { i, action ->
                                ViewerActionPill(
                                    icon = action.icon, label = action.label, onClick = action.onClick,
                                    index = i, count = extraActions.size, filled = i == 0
                                )
                            }
                        }
                    }
                }
            }
        }

        ViewerToast(
            text = toast,
            onDone = { toast = null },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    bottom = when {
                        isVideo -> 152.dp
                        extraActions.isNotEmpty() -> 96.dp
                        else -> 24.dp
                    }
                )
        )
    }
}

// ------------------------------------------------------------------ shared building blocks

/** Circular dark-glass button for use over media. Corners tighten while pressed. */
@Composable
internal fun ViewerRoundButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Shows progress in place of the icon and ignores taps. */
    busy: Boolean = false
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) Corner.Medium else 24.dp, spatialFast(), label = "viewer-round")
    Surface(
        onClick = onClick,
        enabled = !busy,
        interactionSource = src,
        modifier = modifier.size(48.dp),
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = Color.Black.copy(alpha = 0.5f),
        contentColor = Color.White
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
            else Icon(icon, contentDescription = label)
        }
    }
}

/**
 * Pill action in a connected group: big outer corners, small inner corners, all corners tighten on press.
 * One [filled] pill per group.
 */
@Composable
internal fun ViewerActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    count: Int = 1,
    filled: Boolean = false,
    enabled: Boolean = true,
    busy: Boolean = false
) {
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val outer = 26.dp
    val startC by animateDpAsState(
        if (pressed) Corner.Medium else if (index == 0) outer else Corner.Tight, spatialFast(), label = "pill-start"
    )
    val endC by animateDpAsState(
        if (pressed) Corner.Medium else if (index == count - 1) outer else Corner.Tight, spatialFast(), label = "pill-end"
    )
    val s = startC.coerceAtLeast(0.dp)
    val e = endC.coerceAtLeast(0.dp)
    Surface(
        onClick = onClick,
        enabled = enabled && !busy,
        interactionSource = src,
        modifier = modifier.alpha(if (enabled) 1f else 0.5f),
        shape = RoundedCornerShape(topStart = s, bottomStart = s, topEnd = e, bottomEnd = e),
        color = if (filled) cs.primary else cs.secondaryContainer,
        contentColor = if (filled) cs.onPrimary else cs.onSecondaryContainer
    ) {
        Row(
            Modifier
                .heightIn(min = 52.dp)
                .padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
            } else {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Past-tense confirmation on inverse-surface. Auto-dismisses. */
@Composable
internal fun ViewerToast(text: String?, onDone: () -> Unit, modifier: Modifier = Modifier) {
    var last by remember { mutableStateOf("") }
    if (text != null) last = text
    LaunchedEffect(text) {
        if (text != null) { delay(2200); onDone() }
    }
    AnimatedVisibility(
        visible = text != null,
        modifier = modifier,
        enter = slideInVertically(spatialDefault()) { it / 2 } + fadeIn(effectsDefault()),
        exit = fadeOut(effectsFast())
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface
        ) {
            Text(
                last,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
            )
        }
    }
}

// ------------------------------------------------------------------ image

@Composable
internal fun ZoomableImage(
    model: Any?,
    modifier: Modifier = Modifier,
    maxScale: Float = 5f,
    onTap: () -> Unit = {},
    onScaleChange: (Float) -> Unit = {},
    onDismissProgress: (Float) -> Unit = {},
    onDismiss: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val request = remember(model) {
        ImageRequest.Builder(context).data(model).size(4096, 4096).crossfade(true).build()
    }
    val tap by rememberUpdatedState(onTap)
    val dismiss by rememberUpdatedState(onDismiss)

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var box by remember { mutableStateOf(IntSize.Zero) }

    fun bounded(o: Offset, s: Float): Offset {
        val mx = max(0f, box.width * (s - 1f) / 2f)
        val my = max(0f, box.height * (s - 1f) / 2f)
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }
    fun dismissFraction(d: Float) = (abs(d) / (box.height * 0.4f).coerceAtLeast(1f)).coerceIn(0f, 1f)

    LaunchedEffect(scale) { onScaleChange(scale) }

    coil3.compose.AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { box = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var accX = 0f
                    var accY = 0f
                    var dismissing = false
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount == 0) break
                        val zoomChange = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (pressedCount >= 2 || scale > 1.01f) {
                            dismissing = false
                            if (zoomChange != 1f || pan != Offset.Zero) {
                                val centroid = event.calculateCentroid(useCurrent = true)
                                if (centroid.isSpecified) {
                                    val c = centroid - Offset(size.width / 2f, size.height / 2f)
                                    val ns = (scale * zoomChange).coerceIn(0.85f, maxScale)
                                    val z = ns / scale
                                    // keep the point under the fingers fixed while zooming
                                    offset = bounded(c + pan - (c - offset) * z, ns)
                                    scale = ns
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } else if (dismiss != null) {
                            accX += pan.x
                            accY += pan.y
                            if (!dismissing && abs(accY) > viewConfiguration.touchSlop && abs(accY) > abs(accX) * 1.5f) {
                                dismissing = true
                            }
                            if (dismissing) {
                                dragY += pan.y
                                onDismissProgress(dismissFraction(dragY))
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    when {
                        dismissing -> {
                            if (abs(dragY) > size.height * 0.15f) dismiss?.invoke()
                            else scope.launch {
                                animate(dragY, 0f, animationSpec = spatialDefault()) { v, _ ->
                                    dragY = v
                                    onDismissProgress(dismissFraction(v))
                                }
                            }
                        }
                        scale < 1f -> scope.launch {
                            val s0 = scale
                            val o0 = offset
                            animate(0f, 1f, animationSpec = spatialDefault()) { f, _ ->
                                scale = lerp(s0, 1f, f)
                                offset = androidx.compose.ui.geometry.lerp(o0, Offset.Zero, f)
                            }
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { tap() },
                    onDoubleTap = { pos ->
                        val target = if (scale > 1.05f) 1f else 2.5f
                        val s0 = scale
                        val o0 = offset
                        val c = pos - Offset(box.width / 2f, box.height / 2f)
                        val o1 = if (target == 1f) Offset.Zero else bounded(c - (c - o0) * (target / s0), target)
                        scope.launch {
                            animate(0f, 1f, animationSpec = spatialDefault()) { f, _ ->
                                scale = lerp(s0, target, f)
                                offset = bounded(androidx.compose.ui.geometry.lerp(o0, o1, f), scale)
                            }
                        }
                    }
                )
            }
            .graphicsLayer {
                val shrink = 1f - dismissFraction(dragY) * 0.2f
                scaleX = scale * shrink
                scaleY = scale * shrink
                translationX = offset.x
                translationY = offset.y + dragY
            }
    )
}

// ------------------------------------------------------------------ video

private val VideoSpeeds = listOf(0.5f, 1f, 1.5f, 2f)

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
@Composable
private fun VideoPlayerView(
    filePath: String,
    controlsVisible: Boolean,
    onToggleControls: () -> Unit
) {
    val context = LocalContext.current
    val player = remember(filePath) {
        androidx.media3.exoplayer.ExoPlayer.Builder(context).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(android.net.Uri.fromFile(File(filePath))))
            prepare()
            playWhenReady = true
        }
    }
    var playing by remember(filePath) { mutableStateOf(false) }
    var durationMs by remember(filePath) { mutableIntStateOf(0) }
    var positionMs by remember(filePath) { mutableIntStateOf(0) }
    var scrubbing by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var speedIdx by remember { mutableIntStateOf(1) }

    DisposableEffect(player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == androidx.media3.common.Player.STATE_READY) {
                    durationMs = player.duration.coerceAtLeast(0).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                }
                if (state == androidx.media3.common.Player.STATE_ENDED) positionMs = durationMs
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(player) {
        while (true) {
            if (!scrubbing) positionMs = player.currentPosition.coerceAtLeast(0).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            delay(200)
        }
    }

    // one thing plays at a time
    val appContext = LocalContext.current.applicationContext
    LaunchedEffect(filePath) { appContainer(appContext).voicePlayer.pause() }
    // a video nobody can see should not keep playing
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                (android.view.LayoutInflater.from(ctx).inflate(com.whatsgo.app.R.layout.viewer_player, null)
                    as androidx.media3.ui.PlayerView).apply { this.player = player }
            },
            onRelease = { it.player = null }
        )
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onToggleControls() } })
        AnimatedVisibility(
            visible = controlsVisible,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            enter = slideInVertically(spatialDefault()) { it } + fadeIn(effectsDefault()),
            exit = slideOutVertically(spatialDefault()) { it } + fadeOut(effectsFast())
        ) {
            VideoControls(
                playing = playing,
                positionMs = positionMs,
                durationMs = durationMs,
                muted = muted,
                speed = VideoSpeeds[speedIdx],
                onPlayPause = {
                    if (player.isPlaying) player.pause()
                    else {
                        if (durationMs > 0 && positionMs >= durationMs - 250) player.seekTo(0)
                        player.play()
                    }
                },
                onSeek = { fraction ->
                    scrubbing = true
                    val target = (fraction * durationMs).toInt()
                    positionMs = target
                    player.seekTo(target.toLong())
                },
                onSeekDone = { scrubbing = false },
                onMute = {
                    muted = !muted
                    player.volume = if (muted) 0f else 1f
                },
                onSpeed = {
                    speedIdx = (speedIdx + 1) % VideoSpeeds.size
                    player.setPlaybackSpeed(VideoSpeeds[speedIdx])
                }
            )
        }
    }
}

@Composable
private fun VideoControls(
    playing: Boolean,
    positionMs: Int,
    durationMs: Int,
    muted: Boolean,
    speed: Float,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onSeekDone: () -> Unit,
    onMute: () -> Unit,
    onSpeed: () -> Unit
) {
    Surface(
        modifier = Modifier.widthIn(max = 560.dp),
        shape = RoundedCornerShape(Corner.ExtraLarge),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp
    ) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)) {
            Slider(
                value = (positionMs.toFloat() / durationMs.coerceAtLeast(1)).coerceIn(0f, 1f),
                onValueChange = onSeek,
                onValueChangeFinished = onSeekDone,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PlayPauseButton(playing = playing, onClick = onPlayPause)
                Text(
                    "${formatTime(positionMs)} / ${formatTime(durationMs)}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
                SpeedPill(speed = speed, onClick = onSpeed)
                FilledTonalIconToggleButton(checked = muted, onCheckedChange = { onMute() }) {
                    Icon(
                        if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (muted) stringResource(R.string.ui_unmute) else stringResource(R.string.ui_mute)
                    )
                }
            }
        }
    }
}

/** Toggle shape morph: paused = circle, playing = squircle, pressed = tighter. */
@Composable
private fun PlayPauseButton(playing: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val corner by animateDpAsState(
        when { pressed -> Corner.Medium; playing -> 18.dp; else -> 28.dp },
        spatialFast(), label = "play-corner"
    )
    Surface(
        onClick = onClick,
        interactionSource = src,
        modifier = Modifier.size(56.dp),
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = playing,
                transitionSpec = {
                    (scaleIn(spatialFast(), initialScale = 0.5f) + fadeIn(effectsDefault())) togetherWith
                            (scaleOut(effectsFast(), targetScale = 0.5f) + fadeOut(effectsFast()))
                },
                label = "play-icon"
            ) { p ->
                Icon(
                    if (p) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (p) stringResource(R.string.ui_pause) else stringResource(R.string.ui_play),
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
private fun SpeedPill(speed: Float, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) Corner.Medium else 24.dp, spatialFast(), label = "speed-corner")
    Surface(
        onClick = onClick,
        interactionSource = src,
        modifier = Modifier.heightIn(min = 48.dp).width(56.dp),
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
            val label = if (speed == speed.toInt().toFloat()) "${speed.toInt()}\u00D7" else "${speed}\u00D7"
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

private fun formatTime(ms: Int): String {
    return formatClock((ms / 1000).coerceAtLeast(0))
}

// ------------------------------------------------------------------ documents + helpers

@Composable
private fun OpenDocument(filePath: String, onBack: () -> Unit) {
    val context = LocalContext.current
    // Side effect: launch once per file, never on recomposition.
    LaunchedEffect(filePath) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.whatsgo.fileprovider", File(filePath))
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, context.contentResolver.getType(uri) ?: "application/octet-stream")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) context.startActivity(intent)
        }
        onBack()
    }
}

private fun guessMime(path: String, isVideo: Boolean): String {
    val ext = path.substringAfterLast('.', "").lowercase()
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        ?: if (isVideo) "video/mp4" else "image/jpeg"
}

/** Needs a FileProvider path that covers the file (see file_paths.xml). */
private fun shareFile(context: Context, path: String, mime: String): Boolean = runCatching {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.whatsgo.fileprovider", File(path))
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}.isSuccess
