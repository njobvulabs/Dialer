package com.whatsgo2.app.ui.updates

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.data.media.MediaClip
import com.whatsgo2.app.ui.chat.formatClock
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The shortest part of a video that can be kept. */
private const val MIN_TRIM_MS = 1000L
private const val FRAMES = 8

/** Keeps [clip] inside the video and between the shortest and longest allowed lengths. */
internal fun fitTrim(startMs: Long, endMs: Long, durationMs: Long, maxMs: Long): MediaClip {
    val longest = minOf(maxMs, durationMs).coerceAtLeast(1L)
    val shortest = minOf(MIN_TRIM_MS, longest)
    val length = (endMs - startMs).coerceIn(shortest, longest)
    val start = startMs.coerceIn(0L, (durationMs - length).coerceAtLeast(0L))
    return MediaClip(start, length)
}

/**
 * A filmstrip of the video with a window to drag: its edges set where the status starts and
 * ends, and the middle moves the whole window. Screen readers get buttons for each edge instead.
 */
@Composable
internal fun VideoTrimmer(
    uri: String,
    durationMs: Long,
    clip: MediaClip,
    maxMs: Long,
    positionMs: Long,
    onChange: (MediaClip) -> Unit,
    modifier: Modifier = Modifier,
    /** The times under the strip; white over the status composer's dark backdrop. */
    textColor: Color = Color.White
) {
    val context = LocalContext.current
    val frames by produceState<List<ImageBitmap>>(emptyList(), uri, durationMs) {
        if (durationMs <= 0) return@produceState
        value = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(uri))
                (0 until FRAMES).mapNotNull { i ->
                    val at = durationMs * 1000 * (2 * i + 1) / (2 * FRAMES)
                    val frame: Bitmap? = if (Build.VERSION.SDK_INT >= 27) {
                        retriever.getScaledFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160)
                    } else {
                        retriever.getFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            ?.let { Bitmap.createScaledBitmap(it, 160, 160 * it.height / it.width.coerceAtLeast(1), true) }
                    }
                    frame?.asImageBitmap()
                }
            } catch (_: Exception) {
                emptyList()
            } finally {
                retriever.release()
            }
        }
    }
    val latest by rememberUpdatedState(clip)
    val change by rememberUpdatedState(onChange)
    val cs = MaterialTheme.colorScheme
    val startLabel = stringResource(R.string.ui_trim_start_later)
    val startBack = stringResource(R.string.ui_trim_start_earlier)
    val endLabel = stringResource(R.string.ui_trim_end_earlier)
    val endForward = stringResource(R.string.ui_trim_end_later)
    val summary = stringResource(
        R.string.ui_trim_summary, formatClock((clip.startMs / 1000).toInt()), formatClock(((clip.endMs + 999) / 1000).toInt()),
        ((clip.lengthMs + 999) / 1000).toInt()
    )
    fun set(start: Long, end: Long) = change(fitTrim(start, end, durationMs, maxMs))

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp))
                .background(cs.surfaceContainerHighest)
                .semantics {
                    contentDescription = summary
                    customActions = listOf(
                        CustomAccessibilityAction(startBack) { set(latest.startMs - 1000, latest.endMs); true },
                        CustomAccessibilityAction(startLabel) { set(latest.startMs + 1000, latest.endMs); true },
                        CustomAccessibilityAction(endLabel) { set(latest.startMs, latest.endMs - 1000); true },
                        CustomAccessibilityAction(endForward) { set(latest.startMs, latest.endMs + 1000); true }
                    )
                }
                .pointerInput(durationMs, maxMs) {
                    if (durationMs <= 0) return@pointerInput
                    val handle = 28.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val width = size.width.toFloat()
                        val begin = latest
                        val startX = width * begin.startMs / durationMs
                        val endX = width * begin.endMs / durationMs
                        val x = down.position.x
                        // 0 = move the start, 1 = move the end, 2 = move the window, else nothing
                        val grip = when {
                            abs(x - startX) <= handle && abs(x - startX) <= abs(x - endX) -> 0
                            abs(x - endX) <= handle -> 1
                            x in startX..endX -> 2
                            else -> -1
                        }
                        if (grip < 0) return@awaitEachGesture
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change0 = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change0.pressed) break
                            val moved = ((change0.position.x - x) / width * durationMs).roundToLong()
                            when (grip) {
                                0 -> set(begin.startMs + moved, begin.endMs)
                                1 -> set(begin.startMs, begin.endMs + moved)
                                else -> set(begin.startMs + moved, begin.endMs + moved)
                            }
                            change0.consume()
                        }
                    }
                }
        ) {
            Row(Modifier.fillMaxSize()) {
                frames.forEach { frame ->
                    Image(frame, null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop)
                }
            }
            val accent = cs.primary
            val onAccent = cs.onPrimary
            Canvas(Modifier.fillMaxSize()) {
                if (durationMs <= 0) return@Canvas
                val w = size.width
                val start = w * clip.startMs / durationMs
                val end = w * clip.endMs / durationMs
                val shade = Color.Black.copy(alpha = 0.55f)
                drawRect(shade, Offset.Zero, Size(start, size.height))
                drawRect(shade, Offset(end, 0f), Size(w - end, size.height))
                val edge = 12.dp.toPx()
                drawRoundRect(accent, Offset(start, 0f), Size(end - start, size.height), CornerRadius(edge), Stroke(3.dp.toPx()))
                for (x in listOf(start, end - edge)) {
                    drawRoundRect(accent, Offset(x, 0f), Size(edge, size.height), CornerRadius(edge / 2))
                    drawLine(onAccent, Offset(x + edge / 2, size.height * 0.35f), Offset(x + edge / 2, size.height * 0.65f), 2.dp.toPx())
                }
                val play = w * positionMs / durationMs
                if (play in start..end) drawLine(Color.White, Offset(play, 0f), Offset(play, size.height), 2.dp.toPx())
            }
        }
        Row {
            Text(
                "${formatClock((clip.startMs / 1000).toInt())} – ${formatClock(((clip.endMs + 999) / 1000).toInt())}",
                style = MaterialTheme.typography.labelLarge, color = textColor, modifier = Modifier.weight(1f)
            )
            Text(
                stringResource(R.string.ui_trim_length, ((clip.lengthMs + 999) / 1000).toInt(), (maxMs / 1000).toInt()),
                style = MaterialTheme.typography.labelLarge, color = textColor.copy(alpha = 0.8f)
            )
        }
    }
}
