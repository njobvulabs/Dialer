package com.whatsgo2.app.core

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/** Saves a local image, video or audio file under Pictures|Movies|Music/WhatsGo2. Call off the main thread. */
object MediaSaver {

    private const val FOLDER = "WhatsGo2"

    fun displayName(prefix: String, mime: String): String {
        val ext = when {
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            mime.contains("gif") -> "gif"
            mime.startsWith("audio") -> audioExtension(mime)
            mime.startsWith("video") -> if (mime.contains("webm")) "webm" else "mp4"
            else -> "jpg"
        }
        return "${prefix}_${System.currentTimeMillis()}.$ext"
    }

    /** "[name].ext", with the extension that matches an audio type. */
    fun audioFileName(name: String, mime: String): String = "$name.${audioExtension(mime)}"

    /** The name a saved file ended up with, which differs if another already had the one asked for. */
    fun savedName(context: Context, uri: Uri): String? =
        if (uri.scheme == "file") uri.lastPathSegment
        else runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()

    /** [displayName] in [directory], numbered if a file is already called that. */
    private fun unusedFile(directory: File, displayName: String): File {
        val stem = displayName.substringBeforeLast('.')
        val extension = displayName.substringAfterLast('.', "")
        return generateSequence(0) { it + 1 }
            .map { File(directory, if (it == 0) displayName else "$stem ($it).$extension") }
            .first { !it.exists() }
    }

    /** The extension for an audio type, so that the saved file opens as what it is. */
    private fun audioExtension(mime: String): String = when (mime.substringAfter('/').substringBefore(';').trim()) {
        "ogg", "opus" -> "ogg"
        "mpeg", "mp3" -> "mp3"
        "aac" -> "aac"
        "wav", "x-wav", "wave" -> "wav"
        "flac", "x-flac" -> "flac"
        "amr" -> "amr"
        else -> "m4a"
    }

    fun saveToGallery(context: Context, srcPath: String, mime: String, displayName: String): Uri? {
        val src = File(srcPath)
        if (!src.exists()) return null
        val isVideo = mime.startsWith("video")
        val isAudio = mime.startsWith("audio")
        val directory = when {
            isVideo -> Environment.DIRECTORY_MOVIES
            isAudio -> Environment.DIRECTORY_MUSIC
            else -> Environment.DIRECTORY_PICTURES
        }
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
                val collection = when {
                    isVideo -> MediaStore.Video.Media.getContentUri(volume)
                    isAudio -> MediaStore.Audio.Media.getContentUri(volume)
                    else -> MediaStore.Images.Media.getContentUri(volume)
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "$directory/$FOLDER")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(collection, values) ?: error("insert failed")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        src.inputStream().use { it.copyTo(out) }
                    } ?: error("no output stream")
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (t: Throwable) {
                    resolver.delete(uri, null, null)
                    throw t
                }
                uri
            } else {
                // API 28 and below: needs WRITE_EXTERNAL_STORAGE (maxSdkVersion=28) in the manifest
                val root = Environment.getExternalStoragePublicDirectory(directory)
                val dir = File(root, FOLDER).apply { mkdirs() }
                val dest = unusedFile(dir, displayName)
                src.copyTo(dest)
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mime), null)
                Uri.fromFile(dest)
            }
        }.getOrNull()
    }
}