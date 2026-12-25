package com.whatsgo2.app.ui.chat

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.whatsgo2.app.R
import com.whatsgo2.app.data.media.AttachmentEdit
import com.whatsgo2.app.data.media.inspectAttachment
import kotlinx.coroutines.CancellationException

@Composable
internal fun AttachmentVisualPreview(
    uri: String,
    selected: Boolean,
    canSelect: Boolean,
    onDismiss: () -> Unit,
    onSelectionChange: () -> Unit
) {
    val context = LocalContext.current
    val result by produceState<Result<AttachmentEdit>?>(null, uri) {
        value = try {
            Result.success(inspectAttachment(context, Uri.parse(uri)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    val media = result?.getOrNull()
    val player = if (media?.video == true) rememberAttachmentPlayer() else null
    val mediaUri = media?.uri
    LaunchedEffect(player, mediaUri) {
        if (mediaUri != null) player?.preview(mediaUri, false)
    }
    var imageFailed by remember(uri) { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(
                Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, stringResource(R.string.ui_close))
                    }
                    Text(stringResource(R.string.attachment_preview_title), style = MaterialTheme.typography.headlineSmall)
                }
                Surface(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    BoxWithConstraints(contentAlignment = Alignment.Center) {
                        when {
                            result == null -> AttachmentProcessingProgress(
                                stringResource(R.string.attachment_loading_preview), null,
                                modifier = Modifier.padding(16.dp)
                            )
                            media == null || imageFailed -> Text(
                                stringResource(R.string.attachment_preview_failed),
                                Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            player != null -> {
                                val ratio = media.size.width.toFloat() / media.size.height
                                val width = minOf(maxWidth, maxHeight * ratio)
                                VideoTexture(player, Modifier.size(width, width / ratio).clip(MaterialTheme.shapes.medium))
                            }
                            else -> AsyncImage(
                                model = media.uri,
                                contentDescription = stringResource(R.string.ui_photo),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                                onError = { imageFailed = true }
                            )
                        }
                    }
                }
                if (player != null) AttachmentPlaybackControls(player)
                if (!selected && !canSelect) Text(
                    stringResource(R.string.attachment_gallery_limit, GALLERY_SELECTION_LIMIT),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    onClick = onSelectionChange,
                    enabled = selected || (canSelect && media != null && !imageFailed),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                ) {
                    Text(stringResource(if (selected) R.string.attachment_remove_selection else R.string.attachment_add_selection))
                }
            }
        }
    }
}
