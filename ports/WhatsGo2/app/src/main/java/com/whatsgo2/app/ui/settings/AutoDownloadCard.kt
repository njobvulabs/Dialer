package com.whatsgo2.app.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.settings.components.TonalIcon
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.spatialFast

private class MediaKind(val key: String, val label: Int, val icon: ImageVector)

private val kinds = listOf(
    MediaKind(AutoDownload.IMAGE, R.string.ui_photos, Icons.Filled.Image),
    MediaKind(AutoDownload.VIDEO, R.string.ui_videos, Icons.Filled.Videocam),
    MediaKind(AutoDownload.AUDIO, R.string.ui_voice_short, Icons.Filled.Mic),
    MediaKind(AutoDownload.DOCUMENT, R.string.ui_documents, Icons.Filled.Description)
)

/**
 * Media auto-download as one card: a heading, a sentence saying what happens now, and a row of
 * tiles to pick the kinds of media. Replaces four "Auto-download ..." switches.
 */
@Composable
internal fun AutoDownloadCard(enabled: (String) -> Boolean, onChange: (String, Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TonalIcon(Icons.Filled.Download)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.ui_media_auto_download),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        summary(kinds.filter { enabled(it.key) }),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            // grouped tiles: round outer corners, small inner ones
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                kinds.forEachIndexed { i, kind ->
                    KindTile(kind, enabled(kind.key), first = i == 0, last = i == kinds.lastIndex) { onChange(kind.key, it) }
                }
            }
            Text(
                stringResource(R.string.ui_auto_download_explained),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
}

@Composable
private fun summary(on: List<MediaKind>): String = when (on.size) {
    0 -> stringResource(R.string.ui_auto_download_nothing)
    kinds.size -> stringResource(R.string.ui_auto_download_everything)
    else -> stringResource(R.string.ui_auto_download_some, on.map { stringResource(it.label) }.joinToString(", "))
}

@Composable
private fun RowScope.KindTile(kind: MediaKind, on: Boolean, first: Boolean, last: Boolean, onChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    // a selected tile rounds off fully on its inner corners too
    val inner by animateDpAsState(if (on) 20.dp else 6.dp, spatialFast(), label = "tile-corner")
    val outer = 20.dp
    val shape = RoundedCornerShape(
        topStart = if (first) outer else inner, bottomStart = if (first) outer else inner,
        topEnd = if (last) outer else inner, bottomEnd = if (last) outer else inner
    )
    val container by animateColorAsState(if (on) cs.primaryContainer else cs.surfaceContainerHighest, effectsDefault(), label = "tile-bg")
    val content by animateColorAsState(if (on) cs.onPrimaryContainer else cs.onSurfaceVariant, effectsDefault(), label = "tile-fg")
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(shape).background(container)
            .toggleable(value = on, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(if (on) Icons.Filled.Check else kind.icon, null, tint = content)
        Text(
            stringResource(kind.label),
            style = MaterialTheme.typography.labelMedium,
            color = content,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
