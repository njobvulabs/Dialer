package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.ui.theme.AppCornerRadius
import com.example.util.AudioTags
import com.example.util.MediaKind
import com.example.util.MediaThumbSource
import com.example.util.MediaThumbnails
import com.example.util.SafDocument
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One preview element for every file row/grid in the app.
 *
 * Images are decoded by Coil, videos show a cached frame plus duration, audio shows
 * embedded album art (or a music-note fallback), APKs delegate to [ApkFileIcon], and
 * everything else keeps the caller's icon/tint. Passing `enabled = false` suppresses
 * all media probing, so the launcher setting can make the lists cheaper immediately.
 */
@Composable
fun MediaPreview(
    fileName: String?,
    mimeType: String?,
    modifier: Modifier = Modifier,
    file: File? = null,
    uri: Uri? = null,
    document: SafDocument? = null,
    lastModified: Long = file?.lastModified() ?: 0L,
    sizeBytes: Long = file?.length() ?: 0L,
    enabled: Boolean = true,
    shape: Shape = AppCornerRadius.sm,
    fallback: ImageVector = AppIcons.InsertDriveFile,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    showPlayBadge: Boolean = true,
    backgroundColor: Color = Color.Transparent
) {
    val context = LocalContext.current
    val kind = MediaThumbnails.kindFor(fileName, mimeType)
    val sourceId = file?.absolutePath ?: uri?.toString().orEmpty()

    val thumb by produceState<ThumbState>(
        initialValue = ThumbState.None,
        sourceId,
        lastModified,
        sizeBytes,
        enabled,
        kind
    ) {
        if (!enabled || sourceId.isBlank()) {
            value = ThumbState.None
            return@produceState
        }
        val source = MediaThumbSource(
            file = file,
            uri = uri,
            name = fileName,
            mimeType = mimeType,
            lastModified = lastModified,
            sizeBytes = sizeBytes
        )
        value = when (kind) {
            MediaKind.VIDEO -> {
                val info = MediaThumbnails.videoInfo(context, source)
                ThumbState.Video(info.frame?.asImageBitmap(), info.durationMs)
            }
            MediaKind.AUDIO -> ThumbState.Audio(
                MediaThumbnails.audioArtwork(context, source)?.asImageBitmap()
            )
            else -> ThumbState.None
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        val shortest = minOf(maxWidth, maxHeight)
        val iconSize = (shortest * 0.62f).coerceIn(12.dp, 64.dp)

        when (kind) {
            MediaKind.APK -> ApkFileIcon(
                fileName = fileName.orEmpty(),
                modifier = Modifier.fillMaxSize(),
                size = iconSize,
                file = file,
                document = document,
                fallback = fallback,
                tint = tint
            )

            MediaKind.IMAGE -> if (enabled && (file != null || uri != null)) {
                SubcomposeAsyncImage(
                    model = file ?: uri,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    loading = { FallbackPreview(fallback, tint, iconSize) },
                    error = { FallbackPreview(fallback, tint, iconSize) }
                )
            } else {
                FallbackPreview(fallback, tint, iconSize)
            }

            MediaKind.VIDEO -> {
                val state = thumb as? ThumbState.Video
                val frame = state?.frame
                if (frame != null) {
                    Image(
                        bitmap = frame,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    FallbackPreview(AppIcons.Movie, tint, iconSize)
                }
                if (showPlayBadge && shortest >= 36.dp) {
                    PlayBadge(
                        durationMs = state?.durationMs ?: 0L,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                    )
                }
            }

            MediaKind.AUDIO -> {
                val art = (thumb as? ThumbState.Audio)?.bitmap
                if (art != null) {
                    Image(
                        bitmap = art,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    FallbackPreview(AppIcons.MusicNote, tint, iconSize)
                }
            }

            else -> FallbackPreview(fallback, tint, iconSize)
        }
    }
}

@Composable
private fun FallbackPreview(
    icon: ImageVector,
    tint: Color,
    iconSize: androidx.compose.ui.unit.Dp
) {
    androidx.compose.material3.Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(iconSize)
    )
}

@Composable
private fun PlayBadge(durationMs: Long, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.62f))
            .padding(horizontal = 5.dp, vertical = 2.dp)
    ) {
        Text(
            text = if (durationMs > 0L) formatMediaDuration(durationMs) else "▶",
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private sealed interface ThumbState {
    data object None : ThumbState
    data class Video(val frame: ImageBitmap?, val durationMs: Long) : ThumbState
    data class Audio(val bitmap: ImageBitmap?) : ThumbState
}

@Immutable
data class MediaRowMeta(
    val kind: MediaKind = MediaKind.OTHER,
    val artist: String? = null,
    val durationMs: Long = 0L
)

/**
 * Reads the extra line metadata for media rows (audio artist/duration, video
 * duration). It honours the same master setting as [MediaPreview], so turning
 * thumbnails off stops these probes too.
 */
@Composable
fun rememberMediaRowMeta(
    file: File,
    mimeType: String?,
    enabled: Boolean
): MediaRowMeta {
    val context = LocalContext.current
    val kind = MediaThumbnails.kindFor(file.name, mimeType)
    if (!enabled || (kind != MediaKind.AUDIO && kind != MediaKind.VIDEO)) {
        return MediaRowMeta(kind = kind)
    }
    val meta by produceState(
        initialValue = MediaRowMeta(),
        file.path,
        file.lastModified(),
        mimeType,
        enabled
    ) {
        if (!enabled) {
            value = MediaRowMeta()
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            when (kind) {
                MediaKind.AUDIO -> {
                    val tags = AudioTags.get(file.path) ?: return@withContext MediaRowMeta()
                    MediaRowMeta(
                        kind = MediaKind.AUDIO,
                        artist = tags.artist,
                        durationMs = tags.durationMs
                    )
                }
                MediaKind.VIDEO -> {
                    val info = MediaThumbnails.videoInfo(
                        context,
                        MediaThumbSource(
                            file = file,
                            name = file.name,
                            mimeType = mimeType,
                            lastModified = file.lastModified(),
                            sizeBytes = file.length()
                        )
                    )
                    MediaRowMeta(kind = MediaKind.VIDEO, durationMs = info.durationMs)
                }
                else -> MediaRowMeta()
            }
        }
    }
    return meta
}

/**
 * Builds the enriched subtitle used by File Manager and Downloads rows. Only the
 * media-specific facts are added; the caller keeps whatever date/folder text it
 * already showed when this returns null.
 */
fun mediaRowSubtitle(
    file: File,
    meta: MediaRowMeta
): String? {
    if (meta.artist.isNullOrBlank() && meta.durationMs <= 0L) return null
    val parts = mutableListOf<String>()
    meta.artist?.takeIf { it.isNotBlank() }?.let { parts += it }
    if (meta.durationMs > 0L) parts += formatMediaDuration(meta.durationMs)
    parts += formatFileSize(file.length())
    if (meta.kind == MediaKind.VIDEO) {
        val date = runCatching {
            DateFormat.getDateInstance(DateFormat.MEDIUM)
                .format(Date(file.lastModified()))
        }.getOrNull()
        if (!date.isNullOrBlank()) parts += date
    }
    return parts.joinToString(" • ")
}

internal fun formatMediaDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
