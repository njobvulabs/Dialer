package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

enum class MediaKind { IMAGE, VIDEO, AUDIO, APK, OTHER }

/**
 * Everything a preview needs about one media item. Both a plain [File] (File
 * Manager, Downloads) and a SAF [Uri] (Wi-Fi Transfer) are supported because the
 * same element is reused across those screens.
 */
data class MediaThumbSource(
    val file: File? = null,
    val uri: Uri? = null,
    val name: String? = null,
    val mimeType: String? = null,
    val lastModified: Long = 0L,
    val sizeBytes: Long = 0L
) {
    val id: String get() = file?.absolutePath ?: uri?.toString().orEmpty()
    val displayName: String? get() = name ?: file?.name
    val resolvedMime: String get() = mimeType ?: displayName?.let { StorageHelper.getMimeType(it) }.orEmpty()
}

data class VideoInfo(val frame: Bitmap?, val durationMs: Long)

/**
 * Bounded thumbnail cache shared by every list in the app.
 *
 * Images are decoded by Coil (the caller keeps using AsyncImage); this helper owns
 * only the cases Coil cannot do offline: a frame out of a video and embedded album
 * art. Memory is an [LruCache] capped by bytes (never by count, so one large frame
 * cannot pin hundreds of small ones), and frames/art also go to a small disk cache
 * under `cacheDir/media_thumbs`. All work runs on IO with at most two concurrent
 * MediaMetadataRetriever sessions. Bitmaps handed out are never recycled here —
 * callers may still be drawing them.
 */
object MediaThumbnails {
    const val TARGET_PX = 256
    private const val MEMORY_BYTES = 16 * 1024 * 1024
    private const val DISK_BYTES = 64L * 1024 * 1024
    private const val MAX_FAILURES = 128
    private const val CACHE_DIR = "media_thumbs"
    private const val PRUNE_INTERVAL_MS = 10 * 60 * 1000L

    private val imageExts = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif", "svg"
    )
    private val videoExts = setOf(
        "mp4", "mkv", "webm", "avi", "3gp", "mov", "flv", "m4v", "ts", "mts", "m2ts"
    )
    private val audioExts = setOf(
        "mp3", "m4a", "aac", "wav", "ogg", "oga", "opus", "flac", "amr", "mid", "midi", "wma"
    )

    private class Entry(val bitmap: Bitmap?, val durationMs: Long)

    private val memory = object : LruCache<String, Entry>(MEMORY_BYTES) {
        override fun sizeOf(key: String, value: Entry): Int =
            value.bitmap?.byteCount?.coerceAtLeast(1) ?: 256
    }

    private val failures = object : LinkedHashMap<String, Boolean>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean =
            size > MAX_FAILURES
    }

    private val semaphore = Semaphore(2)
    private val keyLocks = ConcurrentHashMap<String, Mutex>()
    private val diskLock = Any()

    @Volatile
    private var lastPrune = 0L

    fun kindFor(fileName: String?, mimeType: String?): MediaKind {
        val mime = mimeType.orEmpty().lowercase()
        val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return when {
            mime.startsWith("image/") || ext in imageExts -> MediaKind.IMAGE
            mime.startsWith("video/") || ext in videoExts -> MediaKind.VIDEO
            mime.startsWith("audio/") || ext in audioExts -> MediaKind.AUDIO
            mime == "application/vnd.android.package-archive" ||
                ext == "apk" || ext == "apks" || ext == "xapk" -> MediaKind.APK
            else -> MediaKind.OTHER
        }
    }

    suspend fun videoInfo(
        context: Context,
        source: MediaThumbSource,
        sizePx: Int = TARGET_PX
    ): VideoInfo {
        if (source.id.isBlank()) return VideoInfo(null, 0L)
        val key = "v:${cacheKey(source, sizePx)}"
        memory.get(key)?.let { return VideoInfo(it.bitmap, it.durationMs) }
        if (isFailed(key)) return VideoInfo(null, 0L)
        val lock = lockFor(key)
        return lock.withLock {
            memory.get(key)?.let { return@withLock VideoInfo(it.bitmap, it.durationMs) }
            withContext(Dispatchers.IO) {
                semaphore.withPermit {
                    runCatching { loadVideo(context, source, sizePx, key) }
                        .getOrElse {
                            markFailed(key)
                            VideoInfo(null, 0L)
                        }
                }
            }
        }
    }

    suspend fun audioArtwork(
        context: Context,
        source: MediaThumbSource,
        sizePx: Int = TARGET_PX
    ): Bitmap? {
        if (source.id.isBlank()) return null
        val key = "a:${cacheKey(source, sizePx)}"
        memory.get(key)?.let { return it.bitmap }
        if (isFailed(key)) return null
        val lock = lockFor(key)
        return lock.withLock {
            memory.get(key)?.let { return@withLock it.bitmap }
            withContext(Dispatchers.IO) {
                semaphore.withPermit {
                    runCatching { loadAudioArtwork(context, source, sizePx, key) }
                        .getOrElse {
                            markFailed(key)
                            null
                        }
                }
            }
        }
    }

    fun clear(context: Context) {
        synchronized(memory) { memory.evictAll() }
        synchronized(failures) { failures.clear() }
        keyLocks.clear()
        synchronized(diskLock) {
            runCatching { cacheDir(context).deleteRecursively() }
        }
        lastPrune = 0L
    }

    fun cacheSizeBytes(context: Context): Long = runCatching {
        cacheDir(context).listFiles()?.sumOf { it.length() } ?: 0L
    }.getOrDefault(0L)

    private fun loadVideo(
        context: Context,
        source: MediaThumbSource,
        sizePx: Int,
        key: String
    ): VideoInfo {
        val base = cacheKey(source, sizePx)
        val dir = cacheDir(context)
        val jpg = File(dir, "$base.jpg")
        val meta = File(dir, "$base.meta")

        if (meta.exists()) {
            val duration = runCatching { meta.readText().trim().toLong() }.getOrDefault(-1L)
            val frame = if (jpg.exists()) decodeSample(jpg, sizePx) else null
            if (frame != null || duration >= 0L) {
                val info = VideoInfo(frame, duration.coerceAtLeast(0L))
                memory.put(key, Entry(frame, info.durationMs))
                return info
            }
        }

        val retriever = MediaMetadataRetriever()
        try {
            openSource(context, retriever, source)
            val duration = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val frame = extractFrame(retriever, sizePx)
            if (frame != null) writeBitmap(jpg, frame, quality = 85)
            writeTextAtomic(meta, duration.toString())
            pruneIfDue(context)
            val info = VideoInfo(frame, duration)
            memory.put(key, Entry(frame, duration))
            return info
        } catch (t: Throwable) {
            runCatching { if (jpg.exists()) jpg.delete() }
            throw t
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun loadAudioArtwork(
        context: Context,
        source: MediaThumbSource,
        sizePx: Int,
        key: String
    ): Bitmap? {
        val base = cacheKey(source, sizePx)
        val dir = cacheDir(context)
        val jpg = File(dir, "$base.jpg")
        val meta = File(dir, "$base.meta")

        if (meta.exists()) {
            val art = if (jpg.exists()) decodeSample(jpg, sizePx) else null
            memory.put(key, Entry(art, -1L))
            return art
        }

        val retriever = MediaMetadataRetriever()
        try {
            openSource(context, retriever, source)
            val picture = retriever.embeddedPicture
            val art = picture?.takeIf { it.isNotEmpty() }?.let { decodeScaled(it, sizePx) }
            if (art != null) {
                writeBitmap(jpg, art, quality = 88)
                writeTextAtomic(meta, "art")
            } else {
                writeTextAtomic(meta, "none")
            }
            pruneIfDue(context)
            memory.put(key, Entry(art, -1L))
            return art
        } catch (t: Throwable) {
            runCatching { if (jpg.exists()) jpg.delete() }
            throw t
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun openSource(
        context: Context,
        retriever: MediaMetadataRetriever,
        source: MediaThumbSource
    ) {
        val file = source.file
        if (file != null) {
            retriever.setDataSource(file.absolutePath)
        } else {
            val uri = source.uri ?: error("No media source")
            retriever.setDataSource(context, uri)
        }
    }

    private fun extractFrame(retriever: MediaMetadataRetriever, sizePx: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val width = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val height = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            if (width > 0 && height > 0) {
                // Rotation 90/270 swaps the displayed axes; keeping that in mind here
                // just means the bitmap is requested at the right aspect ratio.
                val w = if (rotation == 90 || rotation == 270) height else width
                val h = if (rotation == 90 || rotation == 270) width else height
                val (dw, dh) = fitWithin(w, h, sizePx)
                retriever.getScaledFrameAtTime(
                    1_000_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    dw,
                    dh
                )?.let { return it }
            }
            retriever.getScaledFrameAtTime(
                1_000_000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                sizePx,
                sizePx
            )?.let { return it }
        }
        val frame = retriever.getFrameAtTime(
            1_000_000L,
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        ) ?: return null
        return scaleToFit(frame, sizePx)
    }

    private fun fitWithin(width: Int, height: Int, max: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return max to max
        val scale = max.toFloat() / maxOf(width, height).toFloat()
        return maxOf(1, (width * scale).toInt()) to maxOf(1, (height * scale).toInt())
    }

    private fun scaleToFit(bitmap: Bitmap, max: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= max) return bitmap
        val (w, h) = fitWithin(bitmap.width, bitmap.height, max)
        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun decodeSample(file: File, max: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val sample = sampleSize(bounds.outWidth, bounds.outHeight, max)
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(file.absolutePath, options)
    }.getOrNull()

    private fun decodeScaled(bytes: ByteArray, max: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val sample = sampleSize(bounds.outWidth, bounds.outHeight, max)
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }.getOrNull()

    private fun sampleSize(width: Int, height: Int, max: Int): Int {
        var sample = 1
        if (width <= 0 || height <= 0) return sample
        while (width / (sample * 2) >= max || height / (sample * 2) >= max) {
            sample *= 2
        }
        return sample
    }

    private fun writeBitmap(file: File, bitmap: Bitmap, quality: Int) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            FileOutputStream(tmp).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                out.flush()
            }
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun writeTextAtomic(file: File, text: String) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun pruneIfDue(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastPrune < PRUNE_INTERVAL_MS) return
        lastPrune = now
        synchronized(diskLock) {
            runCatching {
                val files = cacheDir(context).listFiles() ?: return
                var total = files.sumOf { it.length() }
                if (total <= DISK_BYTES) return
                files.sortedBy { it.lastModified() }.forEach { file ->
                    if (total <= DISK_BYTES) return@forEach
                    val size = file.length()
                    if (file.delete()) total -= size
                }
            }
        }
    }

    private fun cacheDir(context: Context): File =
        File(context.cacheDir, CACHE_DIR).apply { runCatching { mkdirs() } }

    private fun cacheKey(source: MediaThumbSource, sizePx: Int): String {
        val raw = "${source.id}|${source.lastModified}|${source.sizeBytes}|$sizePx"
        val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun lockFor(key: String): Mutex {
        if (keyLocks.size > 256) keyLocks.clear()
        return keyLocks.getOrPut(key) { Mutex() }
    }

    private fun isFailed(key: String): Boolean =
        synchronized(failures) { failures.containsKey(key) }

    private fun markFailed(key: String) {
        synchronized(failures) { failures[key] = true }
    }
}
