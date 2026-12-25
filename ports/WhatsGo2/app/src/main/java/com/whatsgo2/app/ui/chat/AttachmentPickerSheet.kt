@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.whatsgo2.app.ui.chat

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import android.util.LruCache
import android.util.Size
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.theme.Corner
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialFast
import com.whatsgo2.app.ui.theme.spatialNoBounce
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val GALLERY_SELECTION_LIMIT = 10

@Composable
internal fun GallerySelectionSheet(
    items: List<String>,
    onDismiss: () -> Unit,
    onSend: (List<Uri>) -> Unit
) {
    var previewUri by rememberSaveable(items) { mutableStateOf<String?>(null) }
    var excluded by rememberSaveable(items) { mutableStateOf(arrayListOf<String>()) }
    val included = items.filterNot { it in excluded }
    val count = included.size
    AppBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.72f).padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.attachment_review_gallery),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, stringResource(R.string.ui_close))
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(96.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(items, key = { _, item -> item }) { index, item ->
                    GalleryThumbnail(
                        uri = remember(item) { Uri.parse(item) },
                        index = index,
                        checked = item !in excluded,
                        order = included.indexOf(item).takeIf { it >= 0 }?.plus(1),
                        onPreview = { previewUri = item },
                        onCheckedChange = { checked ->
                            excluded = if (checked) ArrayList(excluded - item) else ArrayList(excluded + item)
                        }
                    )
                }
            }
            Button(
                enabled = count > 0,
                onClick = { onSend(included.map(Uri::parse)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 56.dp)
            ) {
                Text(
                    stringResource(R.string.attachment_review_selection, count)
                )
            }
        }
    }
    previewUri?.let { uri ->
        AttachmentVisualPreview(
            uri = uri,
            selected = uri !in excluded,
            canSelect = true,
            onDismiss = { previewUri = null },
            onSelectionChange = {
                excluded = if (uri in excluded) ArrayList(excluded - uri) else ArrayList(excluded + uri)
                previewUri = null
            }
        )
    }
}

@Composable
internal fun GalleryThumbnail(
    uri: Uri,
    index: Int,
    checked: Boolean,
    /** Position among the selected items, starting at 1; sending follows this order. */
    order: Int?,
    name: String = "",
    knownIsVideo: Boolean? = null,
    durationMillis: Long = 0L,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onPreview: () -> Unit,
    onCheckedChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val isVideo by produceState(knownIsVideo, uri, knownIsVideo) {
        value = knownIsVideo ?: withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.getType(uri)?.startsWith("video/") == true }
                .getOrDefault(false)
        }
    }
    val kind = stringResource(if (isVideo == true) R.string.ui_video else R.string.ui_photo)
    val label = if (name.isBlank()) stringResource(R.string.attachment_preview_item, kind, index + 1)
    else stringResource(R.string.attachment_named_preview_item, kind, name)
    val cs = MaterialTheme.colorScheme
    // A selected picture shrinks inside its tile and rounds off.
    val inset by animateDpAsState(if (checked) 8.dp else 0.dp, spatialNoBounce(), label = "gallery inset")
    val corner by animateDpAsState(
        if (checked) Corner.Large else Corner.Tight, spatialNoBounce(), label = "gallery corner"
    )
    // the tile takes the selection colour, so the shrunken picture sits in a frame of it
    val frame by animateColorAsState(
        if (checked) cs.primaryContainer else cs.surfaceContainerHighest, effectsFast(), label = "gallery frame"
    )
    Box(
        modifier.aspectRatio(1f).clip(RoundedCornerShape(Corner.Large))
            .background(frame)
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
            .semantics { contentDescription = label }
            .alpha(if (enabled) 1f else 0.4f)
    ) {
        Box(Modifier.matchParentSize().padding(inset).clip(RoundedCornerShape(corner))) {
            MediaThumbnail(uri, isVideo, Modifier.matchParentSize())
        }
        if (isVideo == true) {
            Row(
                Modifier.align(Alignment.BottomStart).padding(6.dp)
                    .background(MediaScrim, CircleShape).padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(14.dp), tint = Color.White)
                if (durationMillis > 0) Text(
                    DateUtils.formatElapsedTime(durationMillis / 1000),
                    color = Color.White, style = MaterialTheme.typography.labelSmall
                )
            }
        }
        // an empty ring until chosen; choosing pops a cookie seat in, holding the order number
        Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp), contentAlignment = Alignment.Center) {
            if (!checked) Box(Modifier.matchParentSize().padding(2.dp).border(1.5.dp, Color.White, CircleShape).background(MediaScrim, CircleShape))
            AnimatedVisibility(
                visible = checked,
                enter = scaleIn(spatialFast(), initialScale = 0.4f) + fadeIn(effectsFast()),
                exit = scaleOut(effectsFast(), targetScale = 0.4f) + fadeOut(effectsFast())
            ) {
                Box(
                    Modifier.size(28.dp).background(cs.primary, MaterialShapes.Cookie9Sided.toShape()),
                    contentAlignment = Alignment.Center
                ) {
                    if (order != null) Text("$order", color = cs.onPrimary, style = MaterialTheme.typography.labelMedium)
                    else Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = cs.onPrimary)
                }
            }
        }
        // The visible button stays small so it doesn't cover the picture; the touch target is 48 dp.
        val open = stringResource(R.string.attachment_open_preview, label)
        Box(
            Modifier.align(Alignment.BottomEnd).size(48.dp).clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = open, onClick = onPreview)
                .semantics { contentDescription = open },
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(28.dp).background(MediaScrim, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.OpenInFull, null, Modifier.size(16.dp), tint = Color.White)
            }
        }
    }
}

/** Behind white controls drawn on a photo or video, in both themes. */
private val MediaScrim = Color.Black.copy(alpha = 0.5f)

private val videoThumbnails = LruCache<Uri, Bitmap>(80)

/**
 * A cropped still of a photo or video. Until the picture is ready, which can take a moment for a
 * large library or a video frame, the tile shows the shape loader.
 */
@Composable
internal fun MediaThumbnail(uri: Uri, isVideo: Boolean?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var ready by remember(uri) { mutableStateOf(false) }
    Box(modifier) {
        when (isVideo) {
            true -> {
                val thumbnail by produceState(videoThumbnails.get(uri), uri) {
                    if (value == null) value = withContext(Dispatchers.IO) {
                        loadVideoThumbnail(context, uri)?.also { videoThumbnails.put(uri, it) }
                    }
                    ready = true
                }
                if (thumbnail != null) ready = true
                thumbnail?.let { bitmap ->
                    Image(
                        remember(bitmap) { bitmap.asImageBitmap() }, null,
                        Modifier.matchParentSize(), contentScale = ContentScale.Crop
                    )
                }
            }
            false -> AsyncImage(
                model = uri, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
                // a failed picture stops waiting too: the tile stays plain rather than loading forever
                onState = { ready = it !is AsyncImagePainter.State.Loading && it !is AsyncImagePainter.State.Empty }
            )
            null -> Unit
        }
        AnimatedVisibility(
            visible = !ready,
            modifier = Modifier.align(Alignment.Center),
            enter = fadeIn(effectsFast()),
            exit = fadeOut(effectsFast())
        ) {
            LoadingIndicator(Modifier.size(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun loadVideoThumbnail(context: Context, uri: Uri): Bitmap? = runCatching {
    val thumbnail = if (Build.VERSION.SDK_INT >= 29) {
        runCatching { context.contentResolver.loadThumbnail(uri, Size(192, 192), null) }.getOrNull()
    } else null
    thumbnail ?: run {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val frame = retriever.getFrameAtTime(-1) ?: return@runCatching null
            val scale = 192f / maxOf(frame.width, frame.height)
            if (scale >= 1f) frame else Bitmap.createScaledBitmap(
                frame, (frame.width * scale).toInt().coerceAtLeast(1),
                (frame.height * scale).toInt().coerceAtLeast(1), true
            )
        } finally {
            retriever.release()
        }
    }
}.getOrNull()
