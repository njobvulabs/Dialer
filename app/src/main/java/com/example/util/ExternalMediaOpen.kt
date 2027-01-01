package com.example.util

import java.util.Locale

object ExternalMediaOpen {
    const val ACTION_OPEN_MEDIA = "com.example.OPEN_MEDIA"
    const val EXTRA_MEDIA_PATH = "com.example.extra.MEDIA_PATH"
    const val EXTRA_MEDIA_URI = "com.example.extra.MEDIA_URI"
    const val EXTRA_MEDIA_MIME = "com.example.extra.MEDIA_MIME"
    const val HOST_MAIN_ACTIVITY = "com.example.MainActivity"

    const val KIND_IMAGE = "image"
    const val KIND_VIDEO = "video"
    const val KIND_AUDIO = "audio"

    private val imageExtensions = setOf(
        "jpg", "jpeg", "jpe", "png", "gif", "webp", "bmp", "svg", "heic", "heif", "ico", "tif", "tiff", "avif"
    )
    private val videoExtensions = setOf(
        "mp4", "mkv", "webm", "avi", "3gp", "mov", "flv", "ts", "m4v", "mpg", "mpeg"
    )
    private val audioExtensions = setOf(
        "mp3", "wav", "ogg", "m4a", "flac", "opus", "wma", "aac", "amr", "mid", "midi"
    )

    fun kindFor(extension: String, mimeType: String? = null): String? {
        val ext = extension.trim().removePrefix(".").lowercase(Locale.ROOT)
        when {
            ext in imageExtensions -> return KIND_IMAGE
            ext in videoExtensions -> return KIND_VIDEO
            ext in audioExtensions -> return KIND_AUDIO
        }
        val mime = mimeType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when {
            mime.startsWith("image/") -> KIND_IMAGE
            mime.startsWith("video/") -> KIND_VIDEO
            mime.startsWith("audio/") -> KIND_AUDIO
            else -> null
        }
    }
}
