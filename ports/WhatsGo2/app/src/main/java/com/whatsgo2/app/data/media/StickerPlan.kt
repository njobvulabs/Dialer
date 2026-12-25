package com.whatsgo2.app.data.media

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The pure arithmetic behind sticker making: sizes, clip limits, frame times and trimming. */

internal const val STICKER_SIZE_PX = 512
internal const val STATIC_STICKER_LIMIT = 100 * 1024
internal const val ANIMATED_STICKER_LIMIT = 500 * 1024
/** The longest video or sound a new sticker can have. */
internal const val STICKER_CLIP_LIMIT_MS = 5_000L
/** WhatsApp's own limit, which a sticker that is being edited may already use in full. */
internal const val EDITED_STICKER_CLIP_LIMIT_MS = 10_000L
/** The most frames held in memory while a sticker is built. */
internal const val STICKER_FRAME_LIMIT = 100
internal const val STICKER_CLIP_MIN_MS = 500L
internal val STICKER_FPS_RANGE = 6..15
internal val STICKER_QUALITY_RANGE = 10..90

/** A part of a video or audio file. */
internal data class MediaClip(val startMs: Long = 0L, val lengthMs: Long = STICKER_CLIP_LIMIT_MS) {
    val endMs get() = startMs + lengthMs
}

/** The clip nearest to the one asked for that lies inside the file and respects the sticker limits. */
internal fun fitClip(
    startMs: Long,
    lengthMs: Long,
    durationMs: Long,
    limitMs: Long = STICKER_CLIP_LIMIT_MS
): MediaClip {
    val longest = min(limitMs, durationMs.coerceAtLeast(0L))
    val length = lengthMs.coerceIn(min(STICKER_CLIP_MIN_MS, longest), longest)
    val start = startMs.coerceIn(0L, (durationMs - length).coerceAtLeast(0L))
    return MediaClip(start, length)
}

internal data class StickerFrame(val timeMs: Long, val durationMs: Long)

/** Evenly spaced frames covering the clip exactly. */
internal fun stickerFrames(clip: MediaClip, fps: Int): List<StickerFrame> {
    val count = ((clip.lengthMs * fps + 999) / 1000).toInt().coerceIn(1, STICKER_FRAME_LIMIT)
    return List(count) { index ->
        val from = clip.lengthMs * index / count
        val to = clip.lengthMs * (index + 1) / count
        StickerFrame(clip.startMs + from, (to - from).coerceAtLeast(1L))
    }
}

/**
 * [stickerFrames] for an animation whose own frames last [durations]: frames in a row that would
 * show the same picture become one, so a slow animation doesn't grow when it is saved again.
 */
internal fun animationFrames(durations: List<Long>, clip: MediaClip, fps: Int): List<StickerFrame> {
    var index = 0
    var end = durations.firstOrNull() ?: 0L
    var shown = -1
    val frames = ArrayList<StickerFrame>()
    for (frame in stickerFrames(clip, fps)) {
        while (frame.timeMs >= end && index < durations.lastIndex) end += durations[++index]
        if (index == shown) {
            val last = frames.removeAt(frames.lastIndex)
            frames += StickerFrame(last.timeMs, last.durationMs + frame.durationMs)
        } else {
            frames += frame
            shown = index
        }
    }
    return frames
}

/**
 * Which source frames to keep and for how long when only every [step]th one is used: each kept
 * frame stays on screen for as long as the run it replaces.
 */
internal fun thinFrames(frames: List<StickerFrame>, step: Int): List<Pair<Int, Long>> =
    frames.indices.step(step).map { first ->
        first to frames.subList(first, min(first + step, frames.size)).sumOf { it.durationMs }
    }

/** Qualities to try in turn, from the one asked for downwards, until the sticker is small enough. */
internal fun stickerQualities(preferred: Int): List<Int> =
    listOf(preferred, preferred * 3 / 4, preferred / 2, preferred / 4, 5)
        .map { it.coerceIn(5, 100) }
        .distinct()
        .sortedDescending()

internal data class Box(val left: Float, val top: Float, val width: Float, val height: Float)

/** Centres a picture of the given size inside a square canvas, as large as fits. */
internal fun fitInSquare(width: Float, height: Float, side: Float): Box {
    val scale = min(side / width, side / height)
    val fittedWidth = width * scale
    val fittedHeight = height * scale
    return Box((side - fittedWidth) / 2, (side - fittedHeight) / 2, fittedWidth, fittedHeight)
}

/** The largest square in the middle of a picture, as a crop frame. */
internal fun centeredSquare(width: Int, height: Int): CropFrame =
    if (width >= height) {
        val inset = (1f - height.toFloat() / width) / 2
        CropFrame(left = inset, right = 1f - inset)
    } else {
        val inset = (1f - width.toFloat() / height) / 2
        CropFrame(top = inset, bottom = 1f - inset)
    }

/**
 * The frames of a decoded audio buffer, starting at [ptsUs], that fall between [startUs] and
 * [endUs]. Empty when the buffer lies outside the clip.
 */
internal fun clipRange(ptsUs: Long, frames: Int, rate: Int, startUs: Long, endUs: Long): IntRange {
    fun index(timeUs: Long): Int {
        val offset = timeUs - ptsUs
        return when {
            offset <= 0L -> 0
            offset >= frames * 1_000_000L / rate + 1 -> frames
            else -> ceil(offset * rate / 1_000_000.0).toInt().coerceAtMost(frames)
        }
    }
    val first = index(startUs)
    return first until index(endUs).coerceAtLeast(first)
}

/** [crop] after the picture under it is turned a quarter clockwise. */
internal fun turnedCrop(crop: CropFrame) = CropFrame(1f - crop.bottom, crop.left, 1f - crop.top, crop.right)

/** [crop] after the picture under it is mirrored left to right. */
internal fun mirroredCrop(crop: CropFrame) = CropFrame(1f - crop.right, crop.top, 1f - crop.left, crop.bottom)

/**
 * Whether the point ([x], [y]) lies in a box centred on ([centerX], [centerY]) that is turned
 * clockwise by [degrees].
 */
internal fun insideTurnedBox(
    x: Float, y: Float, centerX: Float, centerY: Float, halfWidth: Float, halfHeight: Float, degrees: Float
): Boolean {
    val angle = Math.toRadians(degrees.toDouble())
    val dx = (x - centerX).toDouble()
    val dy = (y - centerY).toDouble()
    val across = dx * cos(angle) + dy * sin(angle)
    val down = dy * cos(angle) - dx * sin(angle)
    return abs(across) <= halfWidth && abs(down) <= halfHeight
}

/** An angle in degrees, brought into -180..180. */
internal fun normalDegrees(degrees: Float): Float {
    val turned = ((degrees + 180f) % 360f + 360f) % 360f
    return turned - 180f
}
