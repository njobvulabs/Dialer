package com.whatsgo2.app.ui.chat

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.BaseColumns
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.whatsgo2.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal enum class AttachmentLibrary(
    @param:StringRes val title: Int,
    @param:StringRes val permissionMessage: Int,
    @param:StringRes val emptyMessage: Int,
    @param:StringRes val systemPickerLabel: Int,
    private val kinds: Set<LibraryMediaKind>
) {
    GALLERY(
        R.string.ui_gallery,
        R.string.attachment_gallery_permission,
        R.string.attachment_gallery_empty,
        R.string.attachment_open_photo_picker,
        setOf(LibraryMediaKind.PHOTO, LibraryMediaKind.VIDEO)
    ),
    AUDIO(
        R.string.ui_audio,
        R.string.attachment_audio_permission,
        R.string.attachment_audio_empty,
        R.string.attachment_browse_files,
        setOf(LibraryMediaKind.AUDIO)
    );

    fun permissions(): Array<String> = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ->
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        this == GALLERY && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
        else -> kinds.map { it.permission() }.toTypedArray()
    }

    fun access(context: Context): LibraryAccess {
        fun granted(permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

        val fullAccess = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            if (granted(Manifest.permission.READ_EXTERNAL_STORAGE)) kinds else emptySet()
        } else {
            kinds.filterTo(mutableSetOf()) { granted(it.permission()) }
        }
        // MediaStore filters the results to the user's selected items on Android 14+.
        val selectedVisuals = this == GALLERY &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            fullAccess != kinds && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        return LibraryAccess(
            readableKinds = if (selectedVisuals) kinds else fullAccess,
            limited = fullAccess != kinds && (fullAccess.isNotEmpty() || selectedVisuals),
            canReselect = selectedVisuals
        )
    }
}

internal enum class LibraryMediaKind {
    PHOTO, VIDEO, AUDIO;

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun permission(): String = when (this) {
        PHOTO -> Manifest.permission.READ_MEDIA_IMAGES
        VIDEO -> Manifest.permission.READ_MEDIA_VIDEO
        AUDIO -> Manifest.permission.READ_MEDIA_AUDIO
    }

    fun collection(): Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        when (this) {
            PHOTO -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            AUDIO -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        }
    } else {
        when (this) {
            PHOTO -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
    }
}

internal data class LibraryAccess(
    val readableKinds: Set<LibraryMediaKind>,
    val limited: Boolean,
    val canReselect: Boolean
) {
    val granted: Boolean get() = readableKinds.isNotEmpty()
}

internal data class LibraryMedia(
    val uri: Uri,
    val name: String,
    val kind: LibraryMediaKind,
    val dateAdded: Long,
    val durationMillis: Long,
    /** The folder it is in, such as "Camera" or "Screenshots"; empty for audio and where unknown. */
    val folder: String = ""
)

internal suspend fun readAttachmentLibrary(context: Context, access: LibraryAccess): List<LibraryMedia> =
    withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val entries = mutableListOf<LibraryMedia>()
        for (kind in access.readableKinds) {
            ensureActive()
            val collection = kind.collection()
            // DURATION shares one column name for audio and video on every supported version.
            val timed = kind != LibraryMediaKind.PHOTO
            val visual = kind != LibraryMediaKind.AUDIO
            val projection = arrayOf(BaseColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_ADDED) +
                (if (timed) arrayOf(MediaStore.Video.VideoColumns.DURATION) else emptyArray()) +
                // the folder column is the same for photos and videos on every supported version
                (if (visual) arrayOf(MediaStore.Images.Media.BUCKET_DISPLAY_NAME) else emptyArray())
            val cursor = checkNotNull(resolver.query(collection, projection, null, null, null))
            cursor.use {
                val folderColumn = if (visual) it.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME) else -1
                while (it.moveToNext()) {
                    ensureActive()
                    entries += LibraryMedia(
                        uri = ContentUris.withAppendedId(collection, it.getLong(0)),
                        name = it.getString(1).orEmpty(),
                        kind = kind,
                        dateAdded = it.getLong(2),
                        durationMillis = if (timed) it.getLong(3) else 0L,
                        folder = if (folderColumn >= 0) it.getString(folderColumn).orEmpty() else ""
                    )
                }
            }
        }
        if (LibraryMediaKind.AUDIO in access.readableKinds) {
            entries.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        } else {
            entries.sortedByDescending { it.dateAdded }
        }
    }
