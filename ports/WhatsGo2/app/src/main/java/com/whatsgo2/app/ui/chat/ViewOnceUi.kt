package com.whatsgo2.app.ui.chat

import android.net.Uri
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import com.whatsgo2.app.core.MediaSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.whatsgo2.app.R
import com.whatsgo2.app.core.ViewOnceContent
import com.whatsgo2.app.core.ViewOnceKind

@Composable
internal fun ViewOnceToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val label = stringResource(R.string.attachment_view_once)
    FilledTonalIconToggleButton(
        checked = checked, onCheckedChange = onCheckedChange,
        modifier = Modifier.size(48.dp).semantics { contentDescription = label },
        shape = CircleShape,
        colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
            checkedContainerColor = MaterialTheme.colorScheme.primary,
            checkedContentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        ViewOnceGlyph(opened = false)
    }
}

@Composable
internal fun ViewOnceGlyph(opened: Boolean, modifier: Modifier = Modifier, diameter: Dp = 24.dp) {
    val ink = LocalContentColor.current
    // the digit grows and shrinks with the ring, whatever the font size setting
    val digit = with(LocalDensity.current) { (diameter / 2).toSp() }
    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val line = 1.5.dp.toPx()
            if (opened) {
                drawCircle(ink, radius = size.minDimension / 2 - line,
                    style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))))
            } else {
                drawArc(ink, -90f, 230f, useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(line, line),
                    size = androidx.compose.ui.geometry.Size(size.width - 2 * line, size.height - 2 * line),
                    style = Stroke(line))
                drawArc(ink, 140f, 130f, useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(line, line),
                    size = androidx.compose.ui.geometry.Size(size.width - 2 * line, size.height - 2 * line),
                    style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))))
            }
        }
        if (!opened) Text(stringResource(R.string.attachment_view_once_glyph),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = digit, lineHeight = digit),
            modifier = Modifier.clearAndSetSemantics { })
    }
}

/** The name shown beside the view-once symbol, which already says it is view once. */
internal fun ViewOnceKind.bubbleLabelRes(): Int = when (this) {
    ViewOnceKind.PHOTO -> R.string.ui_photo
    ViewOnceKind.VIDEO -> R.string.ui_video
    ViewOnceKind.VOICE -> R.string.ui_voice_note
    ViewOnceKind.TEXT -> R.string.attachment_view_once_type_text
    ViewOnceKind.MEDIA -> R.string.ui_media
}

internal fun ViewOnceKind.labelRes(): Int = when (this) {
    ViewOnceKind.PHOTO -> R.string.attachment_view_once_photo
    ViewOnceKind.VIDEO -> R.string.attachment_view_once_video
    ViewOnceKind.TEXT -> R.string.attachment_view_once_text
    ViewOnceKind.VOICE -> R.string.attachment_view_once_voice
    ViewOnceKind.MEDIA -> R.string.attachment_view_once
}

/** A voice note is played; everything else is opened. */
internal fun ViewOnceKind.openedLabelRes(): Int =
    if (this == ViewOnceKind.VOICE) R.string.audio_played else R.string.attachment_view_once_opened

/** The inside of a bubble for a view-once message that stays openable: one compact row. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ViewOnceUnlimitedRow(
    kind: ViewOnceKind,
    saved: Boolean,
    opened: Boolean,
    downloadProgress: Int?,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val saving = downloadProgress != null
    // the symbols show this on screen; screen readers hear it
    val status = stringResource(
        when {
            saving -> R.string.attachment_view_once_saving
            saved -> R.string.attachment_view_once_unlimited
            else -> R.string.attachment_view_once_tap_to_save
        }
    )
    val openedLabel = if (opened) stringResource(kind.openedLabelRes()) else null
    Row(
        modifier.heightIn(min = 32.dp).semantics {
            stateDescription = listOfNotNull(openedLabel, status).joinToString()
        },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val label = stringResource(R.string.attachment_view_once)
        Box(
            Modifier.size(32.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(cs.primary)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center
        ) {
            if (saving) {
                val fraction = downloadProgress?.takeIf { it > 0 }?.div(100f)
                val spinner = Modifier.size(18.dp)
                if (fraction == null) CircularProgressIndicator(spinner, color = cs.onPrimary, strokeWidth = 2.dp)
                else CircularProgressIndicator({ fraction }, spinner, color = cs.onPrimary, strokeWidth = 2.dp)
            } else CompositionLocalProvider(LocalContentColor provides cs.onPrimary) {
                ViewOnceGlyph(opened, diameter = 20.dp)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(kind.bubbleLabelRes()), style = MaterialTheme.typography.labelLarge)
            // already part of the row's state description
            openedLabel?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics { })
            }
        }
        Icon(
            Icons.Filled.AllInclusive, contentDescription = null,
            modifier = Modifier.size(16.dp), tint = cs.onSurfaceVariant
        )
    }
}

/** Copies a saved attachment to the phone's public photos, videos or music. */
@Composable
private fun ViewOnceSaveButton(content: ViewOnceContent.Media, audioName: suspend () -> String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var done by rememberSaveable(content.file.path) { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var savedAs by rememberSaveable(content.file.path) { mutableStateOf<String?>(null) }
    val audio = content.kind == ViewOnceKind.VOICE
    Button(
        onClick = {
            saving = true
            failed = false
            scope.launch {
                val uri = withContext(Dispatchers.IO) {
                    val name = if (audio) MediaSaver.audioFileName(audioName(), content.mimeType)
                    else MediaSaver.displayName(
                        if (content.kind == ViewOnceKind.VIDEO) "VID" else "IMG", content.mimeType
                    )
                    MediaSaver.saveToGallery(context, content.file.path, content.mimeType, name)?.also {
                        if (audio) savedAs = MediaSaver.savedName(context, it) ?: name
                    }
                }
                saving = false
                done = uri != null
                failed = uri == null
            }
        },
        enabled = !saving && !done,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
    ) {
        if (saving) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        else Icon(if (done) Icons.Filled.Check else Icons.Filled.Download, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        val saved = savedAs
        Text(
            if (done && saved != null) stringResource(R.string.audio_saved_as, saved) else stringResource(
                when {
                    done && audio -> R.string.attachment_view_once_saved_to_music
                    done -> R.string.ui_saved_to_gallery
                    failed -> R.string.attachment_view_once_save_retry
                    audio -> R.string.attachment_view_once_save_audio
                    else -> R.string.attachment_view_once_save_gallery
                }
            ),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

@Composable
internal fun ViewOnceViewer(
    content: ViewOnceContent,
    /** The name a voice note is saved under. */
    audioName: suspend () -> String,
    onDismiss: () -> Unit
) {
    val latestDismiss by rememberUpdatedState(onDismiss)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { latestDismiss() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            // screenshots stay blocked only for messages that can be seen once
            securePolicy = if (content.saved) SecureFlagPolicy.Inherit else SecureFlagPolicy.SecureOn
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, stringResource(R.string.ui_close)) }
                    val kind = when (content) {
                        is ViewOnceContent.Text -> ViewOnceKind.TEXT
                        is ViewOnceContent.Media -> content.kind
                    }
                    Column {
                        Text(stringResource(kind.labelRes()), style = MaterialTheme.typography.headlineSmall)
                        if (content.saved) Text(
                            stringResource(R.string.attachment_view_once_unlimited),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    when (content) {
                        is ViewOnceContent.Text -> Text(
                            content.value,
                            Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        is ViewOnceContent.Media -> {
                            val uri = remember(content) { Uri.fromFile(content.file) }
                            if (content.kind == ViewOnceKind.VOICE) {
                                val player = rememberAttachmentPlayer()
                                DisposableEffect(player) {
                                    val listener = object : Player.Listener {
                                        override fun onPlaybackStateChanged(playbackState: Int) {
                                            if (playbackState == Player.STATE_ENDED && !content.saved) latestDismiss()
                                        }
                                    }
                                    player.addListener(listener)
                                    onDispose { player.removeListener(listener) }
                                }
                                LaunchedEffect(player, uri) { player.preview(uri, true) }
                                Surface(
                                    shape = MaterialTheme.shapes.extraLarge,
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    AttachmentPlaybackControls(
                                        player, Modifier.fillMaxWidth().padding(16.dp), seekable = content.saved,
                                        errorLabel = R.string.attachment_view_once_primary_device
                                    )
                                }
                            } else if (content.kind == ViewOnceKind.VIDEO) {
                                val player = rememberAttachmentPlayer()
                                LaunchedEffect(player, uri) { player.preview(uri, true) }
                                var ratio by remember { mutableFloatStateOf(1f) }
                                DisposableEffect(player) {
                                    val listener = object : androidx.media3.common.Player.Listener {
                                        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                                            if (videoSize.width > 0 && videoSize.height > 0) {
                                                ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                                            }
                                        }
                                    }
                                    player.addListener(listener)
                                    onDispose { player.removeListener(listener) }
                                }
                                Column(Modifier.fillMaxSize()) {
                                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        val width = minOf(maxWidth, maxHeight * ratio)
                                        VideoTexture(player, Modifier.size(width, width / ratio))
                                    }
                                    AttachmentPlaybackControls(
                                        player, Modifier.fillMaxWidth(),
                                        errorLabel = R.string.attachment_view_once_primary_device
                                    )
                                }
                            } else {
                                val context = LocalContext.current
                                val image = remember(uri, context) {
                                    ImageRequest.Builder(context).data(uri)
                                        .memoryCachePolicy(CachePolicy.DISABLED)
                                        .diskCachePolicy(CachePolicy.DISABLED).build()
                                }
                                var failed by remember { mutableStateOf(false) }
                                if (failed) Text(stringResource(R.string.attachment_view_once_primary_device))
                                else AsyncImage(image, stringResource(R.string.ui_photo), Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit, onError = { failed = true })
                            }
                        }
                    }
                }
                if (content is ViewOnceContent.Media && content.saved) ViewOnceSaveButton(content, audioName)
            }
        }
    }
}
