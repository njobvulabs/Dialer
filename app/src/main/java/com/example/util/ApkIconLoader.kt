package com.example.util

import android.content.Context
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Loads and caches the real launcher icon out of directly selected .apk files. */
object ApkIconLoader {
    private const val MAX_CACHE = 64
    private const val MAX_APK_BYTES = 512L * 1024L * 1024L

    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE) {}
    private val failed = mutableSetOf<String>()

    fun isDirectApk(name: String?): Boolean =
        name?.substringAfterLast('.', "")?.equals("apk", ignoreCase = true) == true

    fun loadForFile(context: Context, file: File): ImageBitmap? {
        if (!isDirectApk(file.name)) return null
        val key = "${file.canonicalPath}|${file.length()}|${file.lastModified()}"
        return loadCached(key) { loadFromPath(context, file.absolutePath) }
    }

    fun loadForUri(
        context: Context,
        uri: Uri,
        displayName: String?,
        length: Long = 0L,
        lastModified: Long = 0L
    ): ImageBitmap? {
        if (!isDirectApk(displayName)) return null
        val key = "$uri|$length|$lastModified|${displayName.orEmpty()}"
        return loadCached(key) { loadFromUri(context, uri, length) }
    }

    private fun loadCached(key: String, loader: () -> ImageBitmap?): ImageBitmap? {
        cache.get(key)?.let { return it }
        synchronized(failed) { if (key in failed) return null }
        val loaded = loader()
        if (loaded != null) {
            cache.put(key, loaded)
        } else {
            synchronized(failed) {
                if (failed.size > 256) failed.clear()
                failed.add(key)
            }
        }
        return loaded
    }

    private fun loadFromUri(context: Context, uri: Uri, knownLength: Long): ImageBitmap? {
        if (knownLength > MAX_APK_BYTES) return null
        val dir = File(context.cacheDir, "apkicon").apply { mkdirs() }
        val temp = File(dir, "${UUID.randomUUID()}.apk")
        return try {
            var copied = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        copied += read
                        if (copied > MAX_APK_BYTES) return null
                        output.write(buf, 0, read)
                    }
                }
            } ?: return null
            if (copied == 0L) return null
            loadFromPath(context, temp.absolutePath)
        } catch (_: Throwable) {
            null
        } finally {
            temp.delete()
        }
    }

    private fun loadFromPath(context: Context, path: String): ImageBitmap? = runCatching {
        val pm = context.packageManager
        val info = pm.getPackageArchiveInfo(path, 0) ?: return null
        val app = info.applicationInfo ?: return null
        app.sourceDir = path
        app.publicSourceDir = path
        val drawable = runCatching { app.loadIcon(pm) }.getOrNull() ?: return null
        drawable.toIconBitmap(96)
    }.getOrNull()

    fun loadForDocument(context: Context, document: SafDocument): ImageBitmap? = withDocument(context, document)

    private fun withDocument(context: Context, document: SafDocument): ImageBitmap? {
        val name = document.name
        if (!isDirectApk(name)) return null
        return runCatching { loadForUri(context, document.uri, name, document.length, document.lastModified) }
            .getOrNull()
    }

    /** Preload helper for list screens; consumers render a generic icon while this runs. */
    suspend fun loadForFileAsync(context: Context, file: File): ImageBitmap? =
        withContext(Dispatchers.IO) { loadForFile(context.applicationContext, file) }

    suspend fun loadForDocumentAsync(context: Context, document: SafDocument): ImageBitmap? =
        withContext(Dispatchers.IO) { loadForDocument(context.applicationContext, document) }
}
