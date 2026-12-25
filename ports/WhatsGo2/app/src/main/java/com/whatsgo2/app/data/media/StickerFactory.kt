package com.whatsgo2.app.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Size
import com.whatsgo2.app.core.copyUriToCacheFile
import engine.Engine
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** ANIMATED is an existing animated sticker: it is cut and edited frame by frame, like a video. */
internal enum class StickerKind { IMAGE, VIDEO, ANIMATED }

internal data class StickerSource(
    val uri: Uri,
    val kind: StickerKind,
    val width: Int,
    val height: Int,
    val durationMs: Long = 0L,
    val hasSound: Boolean = false,
    val gif: Boolean = false,
    /** A WebP of exactly sticker size, which can be reused untouched. */
    val readySticker: Boolean = false
) {
    val moving get() = kind != StickerKind.IMAGE
}

/** The corner radius of a rounded sticker, as a part of its shorter side. */
internal const val ROUNDED_CORNER = 0.16f
/** The largest animated sticker that can be opened for editing. */
private const val ANIMATED_SOURCE_LIMIT = 4 * 1024 * 1024

/** The sticker's own metadata: pack name, author and up to three emojis. */
internal data class StickerTags(val pack: String, val author: String, val emojis: String)

internal enum class StickerShape { ORIGINAL, ROUNDED, CIRCLE }

/**
 * How the picture is cut and drawn. The picture is mirrored, then turned [quarterTurns] clockwise,
 * and [crop] applies to the result. [clip], [quality] and [fps] apply to moving stickers.
 */
internal data class StickerLook(
    val crop: CropFrame = CropFrame(),
    val clip: MediaClip = MediaClip(),
    val quality: Int = 60,
    val fps: Int = 12,
    val mirrored: Boolean = false,
    val quarterTurns: Int = 0,
    val shape: StickerShape = StickerShape.ORIGINAL,
    /** A white border around the picture's visible parts. */
    val border: Boolean = false,
    val texts: List<StickerText> = emptyList()
) {
    /** Whether the picture itself is drawn as it is in the source. */
    val plain: Boolean
        get() = crop == CropFrame() && !mirrored && quarterTurns == 0 && shape == StickerShape.ORIGINAL &&
            !border && texts.isEmpty()
}

internal data class BuiltSticker(val file: File, val animated: Boolean, val bytes: Int)

internal data class SoundSource(val uri: Uri, val name: String, val durationMs: Long)

/** The finished sticker is over WhatsApp's size limit even at the lowest quality. */
internal class StickerTooLargeException : Exception("Sticker is too large")

/** Whether a WebP file is animated, from its first 21 bytes: the VP8X header's animation flag. */
internal fun isAnimatedWebPHeader(head: ByteArray): Boolean =
    head.size >= 21 && String(head, 0, 4, Charsets.US_ASCII) == "RIFF" &&
        String(head, 8, 4, Charsets.US_ASCII) == "WEBP" && String(head, 12, 4, Charsets.US_ASCII) == "VP8X" &&
        head[20].toInt() and 0x02 != 0

private fun readHead(context: Context, uri: Uri, count: Int): ByteArray =
    requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
        val out = ByteArray(count)
        var read = 0
        while (read < count) {
            val n = input.read(out, read, count - read)
            if (n < 0) break
            read += n
        }
        out.copyOf(read)
    }

private inline fun <T> withRetriever(context: Context, uri: Uri, block: (MediaMetadataRetriever) -> T): T {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        block(retriever)
    } finally {
        retriever.release()
    }
}

private fun MediaMetadataRetriever.number(key: Int): Long = extractMetadata(key)?.toLongOrNull() ?: 0L

/** At most [limit] bytes from the start of [uri], or null if it is longer than that. */
private fun readUpTo(context: Context, uri: Uri, limit: Int): ByteArray? =
    requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (out.size() + count > limit) return null
            out.write(buffer, 0, count)
        }
        out.toByteArray()
    }

private fun readAnimation(context: Context, uri: Uri): WebpAnimation {
    val bytes = checkNotNull(readUpTo(context, uri, ANIMATED_SOURCE_LIMIT)) { "Animation is too large" }
    return checkNotNull(parseAnimatedWebp(bytes)) { "Invalid animation" }
}

internal suspend fun inspectStickerSource(context: Context, uri: Uri): StickerSource = withContext(Dispatchers.IO) {
    // a file of the app's own has no type, so the header decides
    val head = if (context.contentResolver.getType(uri)?.startsWith("video/") == true) ByteArray(0)
        else readHead(context, uri, 32)
    val webp = head.size >= 12 && String(head, 0, 4, Charsets.US_ASCII) == "RIFF" &&
        String(head, 8, 4, Charsets.US_ASCII) == "WEBP"
    val mime = context.contentResolver.getType(uri) ?: if (webp) "image/webp" else ""
    if (mime.startsWith("video/")) {
        withRetriever(context, uri) { retriever ->
            val width = retriever.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
            val height = retriever.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
            val turned = retriever.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0L
            val duration = retriever.number(MediaMetadataRetriever.METADATA_KEY_DURATION)
            require(width > 0 && height > 0 && duration > 0) { "Invalid video" }
            StickerSource(
                uri, StickerKind.VIDEO, if (turned) height else width, if (turned) width else height, duration,
                hasSound = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != null
            )
        }
    } else {
        // read the header first, so an animated file is recognised whatever its type says
        if (webp && isAnimatedWebPHeader(head)) {
            val animation = readAnimation(context, uri)
            StickerSource(
                uri, StickerKind.ANIMATED, animation.width, animation.height, animation.durationMs,
                readySticker = animation.width == STICKER_SIZE_PX && animation.height == STICKER_SIZE_PX
            )
        } else {
            val edit = inspectAttachment(context, uri)
            StickerSource(
                uri, StickerKind.IMAGE, edit.size.width, edit.size.height, gif = mime == "image/gif",
                readySticker = webp && edit.size.width == STICKER_SIZE_PX && edit.size.height == STICKER_SIZE_PX
            )
        }
    }
}

internal suspend fun inspectSoundSource(context: Context, uri: Uri): SoundSource = withContext(Dispatchers.IO) {
    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }.orEmpty()
    withRetriever(context, uri) { retriever ->
        val duration = retriever.number(MediaMetadataRetriever.METADATA_KEY_DURATION)
        require(duration > 0 && retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != null) {
            "No audio track"
        }
        SoundSource(uri, name, duration)
    }
}

/** The width of the white border, in sticker pixels. */
private const val BORDER_PX = 10f

private fun Bitmap.oriented(mirrored: Boolean, quarterTurns: Int): Bitmap {
    if (!mirrored && quarterTurns % 4 == 0) return this
    val matrix = Matrix()
    if (mirrored) matrix.postScale(-1f, 1f)
    matrix.postRotate(90f * quarterTurns)
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}

/** A copy of [picture] with a white edge around everything in it that shows. */
private fun bordered(picture: Bitmap): Bitmap {
    val result = Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(result)
    val silhouette = picture.extractAlpha()
    val white = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color = Color.WHITE }
    // stamping the outline of the picture all around it widens it evenly
    for (step in 0 until 32) {
        val angle = 2 * PI * step / 32
        canvas.drawBitmap(silhouette, (cos(angle) * BORDER_PX).toFloat(), (sin(angle) * BORDER_PX).toFloat(), white)
    }
    canvas.drawBitmap(picture, 0f, 0f, null)
    silhouette.recycle()
    return result
}

/**
 * Draws the cut part of [source] centred on a transparent sticker canvas, with its shape and
 * border. Text goes on afterwards, with [drawStickerTexts].
 */
internal fun renderSticker(source: Bitmap, look: StickerLook): Bitmap {
    val turned = source.oriented(look.mirrored, look.quarterTurns)
    try {
        val crop = look.crop
        val from = Rect(
            (crop.left * turned.width).roundToInt(), (crop.top * turned.height).roundToInt(),
            (crop.right * turned.width).roundToInt(), (crop.bottom * turned.height).roundToInt()
        )
        if (from.width() < 1) from.right = from.left + 1
        if (from.height() < 1) from.bottom = from.top + 1
        val margin = if (look.border) BORDER_PX else 0f
        val box = fitInSquare(from.width().toFloat(), from.height().toFloat(), STICKER_SIZE_PX - 2 * margin)
        val to = RectF(box.left, box.top, box.left + box.width, box.top + box.height).apply { offset(margin, margin) }
        val picture = Bitmap.createBitmap(STICKER_SIZE_PX, STICKER_SIZE_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        if (look.shape == StickerShape.ORIGINAL) {
            canvas.drawBitmap(turned, from, to, paint)
        } else {
            val outline = Path().apply {
                if (look.shape == StickerShape.CIRCLE) addOval(to, Path.Direction.CW)
                else {
                    val corner = minOf(to.width(), to.height()) * ROUNDED_CORNER
                    addRoundRect(to, corner, corner, Path.Direction.CW)
                }
            }
            // painting the shape first and the picture into it keeps the edge smooth
            canvas.drawPath(outline, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            val layer = canvas.saveLayer(null, paint)
            canvas.drawBitmap(turned, from, to, null)
            canvas.restoreToCount(layer)
        }
        if (!look.border) return picture
        return bordered(picture).also { picture.recycle() }
    } finally {
        if (turned !== source) turned.recycle()
    }
}

@Suppress("DEPRECATION") // WEBP is the only WebP encoder before Android 11
private fun Bitmap.toWebp(quality: Int): ByteArray {
    val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
    return ByteArrayOutputStream().also { check(compress(format, quality, it)) }.toByteArray()
}

private fun writeSticker(context: Context, bytes: ByteArray, animated: Boolean): BuiltSticker {
    val directory = File(context.cacheDir, "share").apply { mkdirs() }
    val file = File.createTempFile("sticker_", ".webp", directory)
    file.writeBytes(bytes)
    return BuiltSticker(file, animated, bytes.size)
}

/** Makes the sticker file, with its metadata, from a picture, a video clip or an existing sticker. */
internal suspend fun buildSticker(
    context: Context,
    source: StickerSource,
    look: StickerLook,
    tags: StickerTags,
    onProgress: (Float) -> Unit
): BuiltSticker = withContext(Dispatchers.Default) {
    fun tagged(webp: ByteArray): ByteArray = Engine.setStickerMetadata(webp, tags.pack, tags.author, tags.emojis)
    onProgress(0f)
    reusedSticker(context, source, look, ::tagged)?.let { return@withContext it }
    when (source.kind) {
        StickerKind.IMAGE -> {
            val decoded = withContext(Dispatchers.IO) { decodeStickerPicture(context, source) }
            val rendered = try {
                renderSticker(decoded, look)
            } finally {
                decoded.recycle()
            }
            try {
                drawStickerTexts(context, Canvas(rendered), look.texts, STICKER_SIZE_PX.toFloat())
                onProgress(0.5f)
                for (quality in stickerQualities(95)) {
                    ensureActive()
                    val bytes = tagged(rendered.toWebp(quality))
                    if (bytes.size <= STATIC_STICKER_LIMIT) {
                        return@withContext writeSticker(context, bytes, animated = false)
                    }
                }
                throw StickerTooLargeException()
            } finally {
                rendered.recycle()
            }
        }
        StickerKind.VIDEO, StickerKind.ANIMATED ->
            buildAnimatedSticker(context, source, look, ::tagged, onProgress)
    }
}

internal fun decodeStickerPicture(context: Context, source: StickerSource): Bitmap = decodePhoto(
    context, AttachmentEdit(source.uri, Size(source.width, source.height), false, AttachmentQuality.STANDARD)
)

/**
 * An existing sticker whose picture wasn't changed keeps its exact bytes and only gets the new
 * details, so editing those or the sound loses no quality. Null when it has to be drawn again.
 */
private suspend fun reusedSticker(
    context: Context,
    source: StickerSource,
    look: StickerLook,
    tagged: (ByteArray) -> ByteArray
): BuiltSticker? {
    if (!source.readySticker || !look.plain) return null
    val animated = source.kind == StickerKind.ANIMATED
    if (animated && (look.clip.startMs != 0L || look.clip.lengthMs < source.durationMs)) return null
    val limit = if (animated) ANIMATED_STICKER_LIMIT else STATIC_STICKER_LIMIT
    val original = withContext(Dispatchers.IO) { readUpTo(context, source.uri, limit) } ?: return null
    val bytes = tagged(original)
    return if (bytes.size > limit) null else writeSticker(context, bytes, animated)
}

/** The sticker picture for each of [frames] of a video, handed to [add] in turn. */
private suspend fun readVideoFrames(
    context: Context,
    source: StickerSource,
    look: StickerLook,
    frames: List<StickerFrame>,
    add: (Bitmap?) -> Unit
) {
    // Decode just large enough for the cropped part to fill the sticker.
    val sideways = look.quarterTurns % 2 != 0
    val width = if (sideways) source.height else source.width
    val height = if (sideways) source.width else source.height
    val cropEdge = maxOf(look.crop.width * width, look.crop.height * height)
    val scale = minOf(1f, STICKER_SIZE_PX / cropEdge)
    val box = (maxOf(source.width, source.height) * scale).roundToInt().coerceAtLeast(1)
    withRetriever(context, source.uri) { retriever ->
        frames.forEach { frame ->
            coroutineContext.ensureActive()
            val timeUs = frame.timeMs * 1000
            val still = if (Build.VERSION.SDK_INT >= 27) {
                // a square box keeps this right whichever way the video is rotated
                retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST, box, box)
            } else {
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
            }
            add(still?.let { picture -> renderSticker(picture, look).also { picture.recycle() } })
        }
    }
}

/**
 * The same for an animated sticker. Its frames build on one another, so they are drawn in order
 * onto one canvas.
 */
private suspend fun readStickerFrames(
    context: Context,
    animation: WebpAnimation,
    look: StickerLook,
    frames: List<StickerFrame>,
    add: (Bitmap?) -> Unit
) {
    val canvasBitmap = Bitmap.createBitmap(animation.width, animation.height, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(canvasBitmap)
        val clear = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        var drawn = -1
        for (frame in frames) {
            val wanted = animation.frameAt(frame.timeMs)
            while (drawn < wanted) {
                coroutineContext.ensureActive()
                animation.frames.getOrNull(drawn)?.takeIf { it.dispose }?.let { canvas.drawRect(it.area(), clear) }
                val next = animation.frames[++drawn]
                if (!next.blend) canvas.drawRect(next.area(), clear)
                val still = next.still()
                val picture = checkNotNull(BitmapFactory.decodeByteArray(still, 0, still.size)) {
                    "Could not read the animation"
                }
                canvas.drawBitmap(picture, next.x.toFloat(), next.y.toFloat(), null)
                picture.recycle()
            }
            add(renderSticker(canvasBitmap, look))
        }
    } finally {
        canvasBitmap.recycle()
    }
}

private fun WebpFrame.area() = Rect(x, y, x + width, y + height)

private suspend fun buildAnimatedSticker(
    context: Context,
    source: StickerSource,
    look: StickerLook,
    tagged: (ByteArray) -> ByteArray,
    onProgress: (Float) -> Unit
): BuiltSticker {
    val animation = if (source.kind == StickerKind.ANIMATED) {
        withContext(Dispatchers.IO) { readAnimation(context, source.uri) }
    } else null
    val fps = look.fps.coerceIn(STICKER_FPS_RANGE)
    val frames = if (animation == null) stickerFrames(look.clip, fps)
        else animationFrames(animation.frames.map { it.durationMs }, look.clip, fps)
    val pictures = ArrayList<Bitmap>(frames.size)
    try {
        withContext(Dispatchers.IO) {
            val add: (Bitmap?) -> Unit = { picture ->
                pictures += if (picture != null) {
                    picture.also { drawStickerTexts(context, Canvas(it), look.texts, STICKER_SIZE_PX.toFloat()) }
                } else {
                    // a time just past the last frame repeats the one before it
                    checkNotNull(pictures.lastOrNull()) { "Could not read the video" }
                }
                onProgress(0.7f * pictures.size / frames.size)
            }
            if (animation != null) readStickerFrames(context, animation, look, frames, add)
            else readVideoFrames(context, source, look, frames, add)
        }
        val qualities = stickerQualities(look.quality.coerceIn(STICKER_QUALITY_RANGE))
        val attempts = listOf(1, 2, 3).flatMap { step -> qualities.map { step to it } }
        for ((attempt, settings) in attempts.withIndex()) {
            val (step, quality) = settings
            // when the first frame rate can't fit, go straight to low qualities at the thinner ones
            if (step > 1 && quality > qualities.first() * 3 / 4) continue
            val animation = Engine.newStickerAnimation(STICKER_SIZE_PX.toLong(), STICKER_SIZE_PX.toLong())
            var size = 0
            var fits = true
            for ((index, duration) in thinFrames(frames, step)) {
                coroutineContext.ensureActive()
                val webp = pictures[index].toWebp(quality)
                size += webp.size
                if (size > ANIMATED_STICKER_LIMIT) {
                    fits = false
                    break
                }
                animation.addFrame(webp, duration)
            }
            onProgress(0.7f + 0.3f * (attempt + 1) / (attempts.size + 1))
            if (!fits) continue
            val bytes = tagged(animation.encode())
            if (bytes.size <= ANIMATED_STICKER_LIMIT) return writeSticker(context, bytes, animated = true)
        }
        throw StickerTooLargeException()
    } finally {
        // a repeated frame is in the list more than once
        pictures.forEach { if (!it.isRecycled) it.recycle() }
    }
}

/** A sound file kept as it is, copied so that the new sticker owns it. */
internal suspend fun copyStickerSound(context: Context, uri: Uri): File = withContext(Dispatchers.IO) {
    File(checkNotNull(copyUriToCacheFile(context, uri, "ogg")) { "Could not read the sound" })
}

/** Cuts [clip] out of an audio or video file as the Ogg Opus sound of a sticker. */
internal suspend fun buildStickerSound(
    context: Context,
    uri: Uri,
    clip: MediaClip,
    onProgress: (Float) -> Unit
): File = withContext(Dispatchers.IO) {
    val copy = checkNotNull(copyUriToCacheFile(context, uri, "media")) { "Could not read the sound" }
    try {
        val path = convertAudioToOpus(context, copy, clip.startMs, clip.endMs, 64_000, onProgress)
        File(checkNotNull(path) { "Could not convert the sound" })
    } finally {
        File(copy).delete()
    }
}
