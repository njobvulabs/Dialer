package com.whatsgo2.app.ui.chat

import android.graphics.Bitmap
import android.net.Uri
import android.text.format.DateUtils
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import com.whatsgo2.app.R
import com.whatsgo2.app.data.media.ROUNDED_CORNER
import com.whatsgo2.app.data.media.STICKER_SIZE_PX
import com.whatsgo2.app.data.media.StickerKind
import com.whatsgo2.app.data.media.StickerShape
import com.whatsgo2.app.data.media.StickerSource
import com.whatsgo2.app.data.media.StickerText
import com.whatsgo2.app.data.media.decodeStickerPicture
import com.whatsgo2.app.data.media.drawStickerTexts
import com.whatsgo2.app.data.media.fitInSquare
import com.whatsgo2.app.data.media.insideTurnedBox
import com.whatsgo2.app.data.media.normalDegrees
import com.whatsgo2.app.data.media.renderSticker
import com.whatsgo2.app.data.media.shapeStickerText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The players behind the preview and whether they should be running. */
private class StickerPlayback(
    val video: ExoPlayer?,
    val sound: ExoPlayer?,
    /** The player whose sound is heard, if the sticker has sound. */
    val audible: ExoPlayer?,
    val playing: Boolean,
    val failed: Boolean,
    val toggle: () -> Unit
)

/**
 * Plays the picture and the sound the way the finished sticker will. When the sound is the video's
 * own, one player does both and they can't drift apart. Any other sound has its own player, and the
 * picture goes back to its start each time that sound does, as it does in a chat.
 */
@Composable
private fun rememberStickerPlayback(state: StickerMakerState, source: StickerSource, hear: Boolean): StickerPlayback {
    val video = if (source.kind == StickerKind.VIDEO) rememberAttachmentPlayer() else null
    val sound = rememberAttachmentPlayer()
    val origin = state.soundOrigin
    val together = video != null && state.soundFromPicture
    val separate = origin?.takeIf { !together }?.first
    val soundClip = state.soundClip
    var wanted by rememberSaveable(state.uri) { mutableStateOf(true) }
    var resumed by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    // leaving the app, or picking a file, pauses the players; coming back starts them again
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }
    val useSound by rememberUpdatedState(separate != null)
    DisposableEffect(video, sound) {
        fun update() {
            val players = listOfNotNull(video, sound.takeIf { useSound })
            ready = players.all { it.playbackState == Player.STATE_READY }
            failed = players.any { it.playerError != null }
        }
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) = update()
            override fun onPlayerErrorChanged(error: PlaybackException?) {
                if (error != null) Log.w("StickerMaker", "preview failed", error)
                update()
            }
        }
        val loop = object : Player.Listener {
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int
            ) {
                if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) video?.seekTo(0)
            }
        }
        video?.addListener(listener)
        sound.addListener(listener)
        sound.addListener(loop)
        update()
        onDispose {
            video?.removeListener(listener)
            sound.removeListener(listener)
            sound.removeListener(loop)
        }
    }
    LaunchedEffect(video, source.uri, state.clip) {
        if (video == null) return@LaunchedEffect
        delay(200) // wait for a trim drag to settle
        video.repeatMode = Player.REPEAT_MODE_ONE
        video.setClip(source.uri, state.clip)
        if (sound.mediaItemCount > 0) sound.seekTo(0)
    }
    LaunchedEffect(sound, separate, soundClip) {
        if (separate == null) {
            sound.stop()
            sound.clearMediaItems()
            return@LaunchedEffect
        }
        delay(200)
        sound.repeatMode = Player.REPEAT_MODE_ONE
        sound.setClip(separate, soundClip)
        video?.seekTo(0)
    }
    val run = wanted && resumed && ready
    LaunchedEffect(video, sound, run, hear, together, separate) {
        video?.volume = if (hear && together) 1f else 0f
        sound.volume = if (hear) 1f else 0f
        video?.playWhenReady = run
        sound.playWhenReady = run && separate != null
    }
    val audible = when {
        together -> video
        separate != null -> sound
        else -> null
    }
    return StickerPlayback(video, sound.takeIf { separate != null }, audible, wanted, failed) {
        if (failed) {
            video?.prepare()
            if (separate != null) sound.prepare()
            wanted = true
        } else wanted = !wanted
    }
}

/** The sticker as it is being made: the crop frame on the crop tab, the finished square elsewhere. */
@Composable
internal fun StickerEditPreview(
    state: StickerMakerState,
    source: StickerSource,
    tab: StickerTab,
    onEditText: (Int) -> Unit,
    modifier: Modifier
) {
    // sound is heard where it is chosen and cut, and stays quiet while the picture is worked on
    val playback = rememberStickerPlayback(state, source, hear = tab == StickerTab.CLIP || tab == StickerTab.SOUND)
    val cropping = tab == StickerTab.CROP
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            val gutter = if (cropping) minOf(14.dp, side / 6) else 0.dp
            val (orientedWidth, orientedHeight) = state.orientedSize
            val ratio = orientedWidth.toFloat() / orientedHeight
            // the area holding the picture: the whole picture when cropping, else the sticker square
            val width = if (cropping) minOf(maxWidth - gutter * 2, (maxHeight - gutter * 2) * ratio) else side
            val height = if (cropping) width / ratio else side
            Box(Modifier.size(width + gutter * 2, height + gutter * 2)) {
                val still = source.kind == StickerKind.IMAGE && !cropping
                Box(
                    Modifier.matchParentSize().padding(gutter)
                        .clip(if (cropping) RectangleShape else MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                ) {
                    if (still) StillSticker(state, source)
                    else PlacedPicture(state, source, playback.video, cropping, width.value, height.value)
                    if (!cropping) TextLayer(state, editable = tab == StickerTab.TEXT, onEditText = onEditText)
                }
                if (cropping) CropOverlay(
                    frame = state.crop,
                    gutter = gutter,
                    interactive = true,
                    modifier = Modifier.matchParentSize(),
                    onChange = { state.crop = it }
                )
            }
        }
        if (playback.video != null || playback.sound != null) PlaybackBar(playback)
    }
}

@Composable
private fun PlaybackBar(playback: StickerPlayback) {
    // follow whatever can be heard, or the picture when there is no sound
    val followed = playback.audible ?: playback.video ?: return
    var position by remember(followed) { mutableLongStateOf(0L) }
    var duration by remember(followed) { mutableLongStateOf(0L) }
    LaunchedEffect(followed) {
        while (true) {
            position = followed.currentPosition.coerceAtLeast(0L)
            duration = followed.duration.coerceAtLeast(0L)
            delay(100)
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AttachmentPlayButton(playback.playing && !playback.failed, onClick = playback.toggle)
        if (playback.failed) Text(
            stringResource(R.string.attachment_preview_failed), Modifier.weight(1f),
            color = MaterialTheme.colorScheme.error
        ) else {
            LinearProgressIndicator(
                progress = { if (duration == 0L) 0f else (position.toFloat() / duration).coerceIn(0f, 1f) },
                modifier = Modifier.weight(1f)
            )
            Text(DateUtils.formatElapsedTime(position / 1000), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** A still picture, drawn by the same code that makes the sticker. */
@Composable
private fun BoxScope.StillSticker(state: StickerMakerState, source: StickerSource) {
    val context = LocalContext.current
    val picture by produceState<Bitmap?>(null, source) {
        value = withContext(Dispatchers.IO) { orNull { decodeStickerPicture(context, source) } }
    }
    // text is drawn live on top, so it doesn't redraw the picture
    val look = state.look.copy(texts = emptyList())
    val rendered by produceState<Bitmap?>(null, picture, look.crop, look.mirrored, look.quarterTurns, look.shape, look.border) {
        val decoded = picture ?: return@produceState
        value = withContext(Dispatchers.Default) { orNull { renderSticker(decoded, look) } }
    }
    val shown = rendered
    if (shown == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
    else Image(
        shown.asImageBitmap(), stringResource(R.string.ui_photo), Modifier.matchParentSize(),
        contentScale = ContentScale.Fit
    )
}

private inline fun <T> orNull(block: () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Log.w("StickerMaker", "could not draw the preview", e)
    null
} catch (e: OutOfMemoryError) {
    Log.w("StickerMaker", "out of memory drawing the preview", e)
    null
}

/**
 * The turned and mirrored picture inside an area of [width] x [height] dp. When cropping it fills
 * the area; otherwise only the cut part shows, placed as it will be on the sticker. One layout for
 * both, so a playing video keeps its surface when the tab changes.
 */
@Composable
private fun PlacedPicture(
    state: StickerMakerState,
    source: StickerSource,
    video: ExoPlayer?,
    cropping: Boolean,
    width: Float,
    height: Float
) {
    val (orientedWidth, orientedHeight) = state.orientedSize
    val crop = state.crop
    val cutWidth = if (cropping) 1f else crop.width
    val cutHeight = if (cropping) 1f else crop.height
    val margin = if (cropping || !state.border) 0f else width * 10f / STICKER_SIZE_PX
    val box = fitInSquare(orientedWidth * cutWidth, orientedHeight * cutHeight, width - 2 * margin)
    val boxWidth = if (cropping) width else box.width
    val boxHeight = if (cropping) height else box.height
    val shape = when {
        cropping || state.shape == StickerShape.ORIGINAL -> RectangleShape
        state.shape == StickerShape.CIRCLE -> CircleShape
        else -> RoundedCornerShape((minOf(boxWidth, boxHeight) * ROUNDED_CORNER).dp)
    }
    val fullWidth = boxWidth / cutWidth
    val fullHeight = boxHeight / cutHeight
    Box(
        Modifier.offset(
            if (cropping) 0.dp else (margin + box.left).dp,
            if (cropping) 0.dp else (margin + box.top).dp
        ).size(boxWidth.dp, boxHeight.dp).clip(shape)
    ) {
        Box(
            Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                .offset(
                    if (cropping) 0.dp else (-crop.left * fullWidth).dp,
                    if (cropping) 0.dp else (-crop.top * fullHeight).dp
                )
                .size(fullWidth.dp, fullHeight.dp),
            contentAlignment = Alignment.Center
        ) {
            val sideways = state.quarterTurns % 2 != 0
            val turned = Modifier
                .requiredSize((if (sideways) fullHeight else fullWidth).dp, (if (sideways) fullWidth else fullHeight).dp)
                .graphicsLayer {
                    rotationZ = 90f * state.quarterTurns
                    scaleX = if (state.mirrored) -1f else 1f
                }
            when {
                video != null -> VideoTexture(video, turned)
                source.kind == StickerKind.ANIMATED -> AnimatedPicture(source.uri, turned)
                else -> AsyncImage(
                    source.uri, stringResource(R.string.ui_photo), turned, contentScale = ContentScale.FillBounds
                )
            }
        }
    }
}

@Composable
private fun AnimatedPicture(uri: Uri, modifier: Modifier) {
    AsyncImage(
        uri, stringResource(R.string.ui_sticker), imageLoader = stickerLoader(LocalContext.current),
        modifier = modifier, contentScale = ContentScale.FillBounds
    )
}

/** The text on the sticker; on the text tab it can be picked, dragged, resized and turned. */
@Composable
private fun BoxScope.TextLayer(state: StickerMakerState, editable: Boolean, onEditText: (Int) -> Unit) {
    val context = LocalContext.current
    val outline = MaterialTheme.colorScheme.primary
    val edit by rememberUpdatedState(onEditText)
    val description = stringResource(R.string.sticker_text_hint)
    val gestures = if (!editable) Modifier else Modifier
        .semantics { contentDescription = description }
        .pointerInput(state) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val side = size.width.toFloat()
                if (side <= 0f) return@awaitEachGesture
                val reach = 24.dp.toPx()
                val hit = state.texts.indexOfLast { mark ->
                    val shape = shapeStickerText(context, mark, side)
                    insideTurnedBox(
                        down.position.x, down.position.y, mark.x * side, mark.y * side,
                        maxOf(shape.halfWidth, reach), maxOf(shape.halfHeight, reach), mark.rotation
                    )
                }
                val wasSelected = hit >= 0 && hit == state.selectedText
                if (hit >= 0) state.selectedText = hit
                val target = state.selectedText
                var travelled = Offset.Zero
                var moved = false
                var pinched = false
                do {
                    val event = awaitPointerEvent()
                    val fingers = event.changes.count { it.pressed }
                    if (fingers > 1) pinched = true
                    val pan = event.calculatePan()
                    // nothing moves until the touch is clearly more than a tap; then it catches up
                    val step = if (moved) pan else {
                        travelled += pan
                        moved = pinched || travelled.getDistance() > viewConfiguration.touchSlop
                        travelled.takeIf { moved }
                    }
                    val mark = state.texts.getOrNull(target)
                    // one finger moves only the text it started on; two act on the picked text
                    if (step != null && mark != null && (pinched || hit >= 0)) {
                        state.changeText(
                            target,
                            mark.copy(
                                x = (mark.x + step.x / side).coerceIn(0f, 1f),
                                y = (mark.y + step.y / side).coerceIn(0f, 1f),
                                size = (mark.size * event.calculateZoom()).coerceIn(TEXT_SIZES.start, TEXT_SIZES.endInclusive),
                                rotation = normalDegrees(mark.rotation + event.calculateRotation())
                            )
                        )
                    }
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
                if (!moved) {
                    if (wasSelected) edit(hit) else if (hit < 0) state.selectedText = -1
                }
            }
        }
    androidx.compose.foundation.Canvas(Modifier.matchParentSize().then(gestures)) {
        val side = size.width
        val texts: List<StickerText> = state.texts
        drawIntoCanvas { drawStickerTexts(context, it.nativeCanvas, texts, side) }
        val selected = texts.getOrNull(state.selectedText)
        if (editable && selected != null) {
            val shape = shapeStickerText(context, selected, side)
            val center = Offset(selected.x * side, selected.y * side)
            rotate(selected.rotation, center) {
                drawRect(
                    outline,
                    center - Offset(shape.halfWidth, shape.halfHeight),
                    Size(shape.halfWidth * 2, shape.halfHeight * 2),
                    style = Stroke(
                        2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))
                    )
                )
            }
        }
    }
}

internal val TEXT_SIZES = 0.04f..0.5f
