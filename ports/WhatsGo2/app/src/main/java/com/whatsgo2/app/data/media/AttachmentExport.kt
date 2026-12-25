package com.whatsgo2.app.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Size
import android.webkit.MimeTypeMap
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Crop
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

internal enum class AttachmentQuality(val maxEdge: Int, val jpegQuality: Int, val bitrate: Int) {
    ORIGINAL(Int.MAX_VALUE, 100, 0),
    HIGH(1920, 90, 6_000_000),
    STANDARD(1280, 76, 2_500_000),
    SMALL(720, 62, 900_000)
}

internal data class CropFrame(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val width get() = right - left
    val height get() = bottom - top

    fun rotatedClockwise() = CropFrame(1f - bottom, left, 1f - top, right)

    fun move(dx: Float, dy: Float): CropFrame {
        val x = dx.coerceIn(-left, 1f - right)
        val y = dy.coerceIn(-top, 1f - bottom)
        return CropFrame(left + x, top + y, right + x, bottom + y)
    }

    fun resize(xEdge: Int, yEdge: Int, dx: Float, dy: Float): CropFrame = CropFrame(
        if (xEdge < 0) (left + dx).coerceIn(0f, right - MIN_EDGE) else left,
        if (yEdge < 0) (top + dy).coerceIn(0f, bottom - MIN_EDGE) else top,
        if (xEdge > 0) (right + dx).coerceIn(left + MIN_EDGE, 1f) else right,
        if (yEdge > 0) (bottom + dy).coerceIn(top + MIN_EDGE, 1f) else bottom
    )

    fun zoom(factor: Float, pivot: MediaPoint): CropFrame {
        val maximum = minOf(1f / width, 1f / height)
        val minimum = maxOf(MIN_EDGE / width, MIN_EDGE / height).coerceAtMost(maximum)
        val scale = factor.coerceIn(minimum, maximum)
        val scaledWidth = (width * scale).coerceAtMost(1f)
        val scaledHeight = (height * scale).coerceAtMost(1f)
        val x = (pivot.x + (left - pivot.x) * scale).coerceIn(0f, 1f - scaledWidth)
        val y = (pivot.y + (top - pivot.y) * scale).coerceIn(0f, 1f - scaledHeight)
        return CropFrame(x, y, x + scaledWidth, y + scaledHeight)
    }

    companion object {
        private const val MIN_EDGE = 0.02f
    }
}

internal data class MediaPoint(val x: Float, val y: Float) {
    fun rotatedClockwise() = MediaPoint(1f - y, x)
}

internal enum class OverlayFont(family: String, style: Int) {
    BOLD("sans-serif", Typeface.BOLD),
    CLASSIC("serif", Typeface.NORMAL),
    ITALIC("serif", Typeface.ITALIC),
    MONO("monospace", Typeface.NORMAL),
    CONDENSED("sans-serif-condensed", Typeface.BOLD),
    SCRIPT("cursive", Typeface.NORMAL);

    val typeface: Typeface by lazy { Typeface.create(family, style) }
}

internal sealed interface MediaMark {
    data class Stroke(val points: List<MediaPoint>, val color: Int, val width: Float) : MediaMark
    data class Text(
        val text: String,
        val at: MediaPoint,
        val color: Int,
        val size: Float = 0.085f,
        val font: OverlayFont = OverlayFont.BOLD
    ) : MediaMark

    /** Drawings turn with the picture; words move with it and stay upright. */
    fun rotatedClockwise(): MediaMark = when (this) {
        is Stroke -> copy(points = points.map { it.rotatedClockwise() })
        is Text -> copy(at = at.rotatedClockwise())
    }
}

internal data class AttachmentEdit(
    val uri: Uri,
    val size: Size,
    val video: Boolean,
    val quality: AttachmentQuality = AttachmentQuality.ORIGINAL,
    val crop: CropFrame = CropFrame(),
    val marks: List<MediaMark> = emptyList(),
    val viewOnce: Boolean = false,
    /** Sent with the photo or video; view-once media has none. */
    val caption: String = "",
    /** The part of a video to keep; null keeps all of it. */
    val trim: MediaClip? = null,
    /** Length of a video, 0 for a photo or when unknown. */
    val durationMs: Long = 0L,
    /** Size of the picked file, 0 when unknown. */
    val bytes: Long = 0L,
    /**
     * Quarter turns clockwise, in degrees, applied to the source before anything else: [size],
     * [crop] and [marks] all describe the turned picture.
     */
    val rotation: Int = 0
) {
    /** Nothing to render: the file is sent as it is. */
    val unchanged get() = quality == AttachmentQuality.ORIGINAL && crop == CropFrame() && marks.isEmpty() &&
        trim == null && rotation == 0
    /** A quarter turn clockwise, keeping the same part cropped and the marks on the same spots. */
    fun rotatedClockwise() = copy(
        rotation = (rotation + 90) % 360,
        size = Size(size.height, size.width),
        crop = crop.rotatedClockwise(),
        marks = marks.map { it.rotatedClockwise() }
    )
    fun cropBounds(width: Float, height: Float) =
        RectF(crop.left * width, crop.top * height, crop.right * width, crop.bottom * height)
}

/** The sound track's share of a re-encoded video, for the size estimate. */
private const val ESTIMATED_AUDIO_BITRATE = 128_000

/**
 * What [edit] will weigh when sent: exact when it is untouched, a rough figure for an edited
 * video, and null when there is no telling.
 */
internal fun estimatedBytes(edit: AttachmentEdit): Long? {
    if (edit.unchanged) return edit.bytes.takeIf { it > 0 }
    if (!edit.video || edit.durationMs <= 0) return null
    val kept = edit.trim?.lengthMs ?: edit.durationMs
    if (edit.quality.bitrate > 0) return (edit.quality.bitrate + ESTIMATED_AUDIO_BITRATE) / 8L * kept / 1000
    return (edit.bytes * kept / edit.durationMs).takeIf { it > 0 }
}

private fun exifOrientation(context: Context, uri: Uri): Int =
    runCatching {
        context.contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

internal suspend fun inspectAttachment(context: Context, uri: Uri): AttachmentEdit = withContext(Dispatchers.IO) {
    val mime = context.contentResolver.getType(uri) ?: if (uri.scheme == "file") {
        val extension = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase().orEmpty()
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
    } else null
    val video = mime?.startsWith("video/") == true
    val bytes = runCatching {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
    }.getOrNull()?.takeIf { it > 0 } ?: uri.path?.takeIf { uri.scheme == "file" }?.let { File(it).length() } ?: 0L
    var durationMs = 0L
    val size = if (video) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rotation % 180 != 0) Size(height, width) else Size(width, height)
        } finally {
            retriever.release()
        }
    } else {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        if (exifOrientation(context, uri) in 5..8) Size(options.outHeight, options.outWidth)
        else Size(options.outWidth, options.outHeight)
    }
    require(size.width > 0 && size.height > 0) { "Invalid media dimensions" }
    AttachmentEdit(uri, size, video, durationMs = durationMs, bytes = bytes)
}

/** Marks use normalized source coordinates so changing the crop leaves them anchored to the media. */
internal fun drawMediaMarks(canvas: Canvas, bounds: RectF, marks: List<MediaMark>) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val scale = min(bounds.width(), bounds.height())
    fun x(at: MediaPoint) = bounds.left + bounds.width() * at.x
    fun y(at: MediaPoint) = bounds.top + bounds.height() * at.y
    canvas.save()
    canvas.clipRect(bounds)
    for (mark in marks) {
        when (mark) {
            is MediaMark.Stroke -> {
                paint.color = mark.color
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = scale * mark.width
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeJoin = Paint.Join.ROUND
                val first = mark.points.firstOrNull() ?: continue
                val path = Path().apply {
                    moveTo(x(first), y(first))
                    if (mark.points.size == 1) lineTo(x(first) + 0.1f, y(first))
                    else {
                        var previous = first
                        for (index in 1 until mark.points.size) {
                            val point = mark.points[index]
                            quadTo(x(previous), y(previous), (x(previous) + x(point)) / 2f, (y(previous) + y(point)) / 2f)
                            previous = point
                        }
                        lineTo(x(previous), y(previous))
                    }
                }
                canvas.drawPath(path, paint)
            }
            is MediaMark.Text -> {
                paint.style = Paint.Style.FILL
                paint.typeface = mark.font.typeface
                paint.textSize = scale * mark.size
                // too long for the picture: shrink it to fit, as the editor preview shows
                val room = bounds.width() * 0.94f
                val measured = paint.measureText(mark.text)
                if (measured > room) paint.textSize *= room / measured
                paint.textAlign = Paint.Align.CENTER
                paint.color = mark.color
                paint.setShadowLayer(scale * 0.012f, 0f, scale * 0.003f, Color.BLACK)
                // and keep it inside the edges wherever it was moved
                val half = paint.measureText(mark.text) / 2
                val centerX = if (half * 2 >= bounds.width()) bounds.centerX()
                    else x(mark.at).coerceIn(bounds.left + half, bounds.right - half)
                canvas.drawText(mark.text, centerX, y(mark.at) - (paint.ascent() + paint.descent()) / 2, paint)
                paint.clearShadowLayer()
            }

        }
    }
    canvas.restore()
}

private fun sampleSize(width: Int, height: Int, limit: Int): Int {
    var sample = 1
    while (maxOf(width, height) / sample > limit * 2L ||
        width.toLong() / sample * (height / sample) > 24_000_000L
    ) sample *= 2
    return sample
}

internal fun decodePhoto(context: Context, edit: AttachmentEdit): Bitmap {
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize(edit.size.width, edit.size.height, edit.quality.maxEdge.coerceAtMost(4096))
    }
    val bitmap = requireNotNull(context.contentResolver.openInputStream(edit.uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    })
    val matrix = Matrix().apply {
        when (exifOrientation(context, edit.uri)) {
            2 -> setScale(-1f, 1f)
            3 -> setRotate(180f)
            4 -> setScale(1f, -1f)
            5 -> { setRotate(90f); postScale(-1f, 1f) }
            6 -> setRotate(90f)
            7 -> { setRotate(-90f); postScale(-1f, 1f) }
            8 -> setRotate(-90f)
        }
        postRotate(edit.rotation.toFloat())
    }
    if (matrix.isIdentity) return bitmap
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
        if (it !== bitmap) bitmap.recycle()
    }
}

internal suspend fun exportAttachment(
    context: Context,
    edit: AttachmentEdit,
    onProgress: (Float?) -> Unit
): File {
    var output: File? = null
    return try {
        withContext(Dispatchers.IO) {
            val unchanged = edit.unchanged
            val directory = File(context.cacheDir, "share").apply { mkdirs() }
            val extension = if (unchanged) {
                val mime = context.contentResolver.getType(edit.uri)
                val sourceExtension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                "." + (sourceExtension ?: if (edit.video) "mp4" else "jpg")
            } else when {
                edit.video -> ".mp4"
                edit.quality == AttachmentQuality.ORIGINAL -> ".png"
                else -> ".jpg"
            }
            val file = File.createTempFile("attachment_", extension, directory)
            output = file
            writeAttachment(context, edit, file, unchanged, onProgress)
            file
        }
    } catch (e: Exception) {
        output?.delete()
        throw e
    }
}

private suspend fun writeAttachment(
    context: Context,
    edit: AttachmentEdit,
    output: File,
    unchanged: Boolean,
    onProgress: (Float?) -> Unit
) {
    onProgress(null)
    if (unchanged) {
        val length = runCatching {
            context.contentResolver.openAssetFileDescriptor(edit.uri, "r")?.use { it.length }
        }.getOrNull() ?: -1
        requireNotNull(context.contentResolver.openInputStream(edit.uri)).use { input ->
            output.outputStream().use { stream ->
                val buffer = ByteArray(64 * 1024)
                var copied = 0L
                var reported = -1
                while (true) {
                    coroutineContext.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    stream.write(buffer, 0, count)
                    copied += count
                    if (length > 0) {
                        val percent = (copied.toDouble() / length * 100).toInt().coerceAtMost(99)
                        if (percent > reported) {
                            reported = percent
                            onProgress(percent / 100f)
                        }
                    }
                }
            }
        }
    } else if (edit.video) {
        check(output.delete())
        transformVideo(context, edit, output, onProgress)
    } else {
        onProgress(0f)
        val bitmap = decodePhoto(context, edit)
        try {
            coroutineContext.ensureActive()
            onProgress(0.25f)
            val crop = edit.cropBounds(bitmap.width.toFloat(), bitmap.height.toFloat())
            val scale = min(1f, edit.quality.maxEdge.coerceAtMost(4096) / maxOf(crop.width(), crop.height()))
            val rendered = Bitmap.createBitmap(
                (crop.width() * scale).roundToInt().coerceAtLeast(1),
                (crop.height() * scale).roundToInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888
            )
            try {
                val canvas = Canvas(rendered)
                canvas.save()
                canvas.scale(rendered.width / crop.width(), rendered.height / crop.height())
                canvas.translate(-crop.left, -crop.top)
                canvas.drawBitmap(bitmap, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
                drawMediaMarks(canvas, RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat()), edit.marks)
                canvas.restore()
                coroutineContext.ensureActive()
                onProgress(0.5f)
                val format = if (edit.quality == AttachmentQuality.ORIGINAL) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                output.outputStream().use { check(rendered.compress(format, edit.quality.jpegQuality, it)) }
            } finally {
                rendered.recycle()
            }
        } finally {
            bitmap.recycle()
        }
    }
    coroutineContext.ensureActive()
    check(output.length() > 0)
    onProgress(1f)
}

@OptIn(UnstableApi::class)
private suspend fun transformVideo(context: Context, edit: AttachmentEdit, output: File, onProgress: (Float?) -> Unit) {
    val w = edit.size.width.toFloat()
    val h = edit.size.height.toFloat()
    val crop = edit.cropBounds(w, h)
    val scale = min(1f, edit.quality.maxEdge.coerceAtMost(4096) / maxOf(crop.width(), crop.height()))
    val width = ((crop.width() * scale / 2).roundToInt() * 2).coerceAtLeast(2)
    val height = ((crop.height() * scale / 2).roundToInt() * 2).coerceAtLeast(2)
    val effects = mutableListOf<Effect>()
    // first, so that the crop and the marks apply to the turned frame; this one counts anticlockwise
    if (edit.rotation != 0) {
        effects += ScaleAndRotateTransformation.Builder().setRotationDegrees(360f - edit.rotation).build()
    }
    if (edit.crop != CropFrame()) {
        effects += Crop(2 * crop.left / w - 1, 2 * crop.right / w - 1, 1 - 2 * crop.bottom / h, 1 - 2 * crop.top / h)
    }
    effects += Presentation.createForWidthAndHeight(width, height, Presentation.LAYOUT_STRETCH_TO_FIT)
    val overlay = if (edit.marks.isEmpty()) null else Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
        val canvas = Canvas(it)
        canvas.scale(width / crop.width(), height / crop.height())
        canvas.translate(-crop.left, -crop.top)
        drawMediaMarks(canvas, RectF(0f, 0f, w, h), edit.marks)
        effects += OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(it)))
    }
    try {
        withContext(Dispatchers.Main.immediate) {
            val result = CompletableDeferred<Unit>()
            val builder = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        result.complete(Unit)
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        result.completeExceptionally(exportException)
                    }
                })
            if (edit.quality.bitrate > 0) {
                builder.setEncoderFactory(DefaultEncoderFactory.Builder(context)
                    .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(edit.quality.bitrate).build())
                    .build())
            }
            val transformer = builder.build()
            try {
                val source = MediaItem.Builder().setUri(edit.uri).apply {
                    edit.trim?.let { clip ->
                        setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder()
                                .setStartPositionMs(clip.startMs).setEndPositionMs(clip.endMs).build()
                        )
                    }
                }.build()
                val item = EditedMediaItem.Builder(source)
                    .setEffects(Effects(emptyList(), effects)).build()
                transformer.start(item, output.absolutePath)
                val progress = ProgressHolder()
                while (!result.isCompleted) {
                    if (transformer.getProgress(progress) == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(progress.progress / 100f)
                    }
                    delay(150)
                }
                result.await()
            } finally {
                if (!result.isCompleted) transformer.cancel()
            }
        }
    } finally {
        overlay?.recycle()
    }
}
