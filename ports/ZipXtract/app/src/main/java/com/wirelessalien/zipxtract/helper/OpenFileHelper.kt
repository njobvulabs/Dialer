/*
 *  Copyright (C) 2023  WirelessAlien <https://github.com/WirelessAlien>
 *
 *     This program is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     any later version.
 *
 *     This program is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.wirelessalien.zipxtract.helper

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.wirelessalien.zipxtract.R
import java.io.File
import java.util.Locale

object OpenFileHelper {
    const val ACTION_OPEN_MEDIA = "com.example.OPEN_MEDIA"
    const val EXTRA_MEDIA_PATH = "com.example.extra.MEDIA_PATH"
    const val EXTRA_MEDIA_MIME = "com.example.extra.MEDIA_MIME"
    const val HOST_MAIN_ACTIVITY = "com.example.MainActivity"

    private const val KIND_IMAGE = "image"
    private const val KIND_VIDEO = "video"
    private const val KIND_AUDIO = "audio"

    private val imageExtensions = setOf(
        "jpg", "jpeg", "jpe", "png", "gif", "webp", "bmp", "svg", "heic", "heif", "ico", "tif", "tiff", "avif"
    )
    private val videoExtensions = setOf(
        "mp4", "mkv", "webm", "avi", "3gp", "mov", "flv", "ts", "m4v", "mpg", "mpeg"
    )
    private val audioExtensions = setOf(
        "mp3", "wav", "ogg", "m4a", "flac", "opus", "wma", "aac", "amr", "mid", "midi"
    )

    fun mediaKind(extension: String, mimeType: String? = null): String? {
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

    fun open(context: Context, file: File, mimeType: String) {
        val kind = mediaKind(file.extension, mimeType)
        if (kind != null && file.isFile) {
            val normalizedMime = mimeType.trim()
            val mediaMime = if (normalizedMime.lowercase(Locale.ROOT).startsWith("$kind/")) {
                normalizedMime
            } else {
                MimeTypeMap.getSingleton()
                    .getMimeTypeFromExtension(file.extension.lowercase(Locale.ROOT))
                    .orEmpty()
            }
            val intent = Intent(ACTION_OPEN_MEDIA)
                .setClassName(context.packageName, HOST_MAIN_ACTIVITY)
                .putExtra(EXTRA_MEDIA_PATH, file.absolutePath)
                .putExtra(EXTRA_MEDIA_MIME, mediaMime)
            if (runCatching { context.startActivity(intent) }.isSuccess) return
        }

        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .setDataAndType(uri, mimeType)
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.zipxtract_open_with)))
    }
}
