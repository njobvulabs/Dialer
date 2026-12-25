package com.whatsgo2.app.ui.settings

import com.whatsgo2.app.ui.chat.models.MediaType

/**
 * Which received media downloads by itself when its message scrolls into view in a chat.
 * Stored as ordinary toggles in SettingsRepository; voice notes are on by default.
 * Stickers are always fetched: they are tiny and unreadable without the file.
 * Audio files are never fetched by themselves.
 */
object AutoDownload {
    const val IMAGE = "auto_download_image"
    const val VIDEO = "auto_download_video"
    const val AUDIO = "auto_download_audio"
    const val DOCUMENT = "auto_download_document"

    val keys = listOf(IMAGE, VIDEO, AUDIO, DOCUMENT)

    fun default(key: String): Boolean = key == AUDIO

    /** The setting that controls [type], or null when none does (stickers and audio files). */
    fun keyFor(type: MediaType): String? = when (type) {
        MediaType.IMAGE -> IMAGE
        MediaType.VIDEO -> VIDEO
        MediaType.VOICE -> AUDIO
        MediaType.DOCUMENT -> DOCUMENT
        MediaType.AUDIO, MediaType.STICKER -> null
    }
}
