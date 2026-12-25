package com.whatsgo2.app.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.whatsgo2.app.R
import java.net.URI

/**
 * A link's card: [title], [description] and the site it leads to. [url] is the link as written.
 * A preview that arrived with a message is the sender's claim, so the site shown is always taken
 * from the link itself.
 */
class LinkPreview(val url: String, val title: String, val description: String, val thumbnail: ByteArray?) {
    /** Where tapping goes, or null when [url] is not a web address. */
    val target: String? = findLinks(url).singleOrNull()?.url?.takeIf { it.startsWith("http") }
    val site: String = target?.let { runCatching { URI(it).host }.getOrNull() }?.removePrefix("www.").orEmpty()

    override fun equals(other: Any?) = other is LinkPreview && url == other.url && title == other.title &&
        description == other.description && thumbnail.contentEquals(other.thumbnail)

    override fun hashCode() = 31 * (31 * url.hashCode() + title.hashCode()) + thumbnail.contentHashCode()
}

/** The card above a message's text. */
@Composable
internal fun MessageLinkPreview(preview: LinkPreview, accent: Color, onClick: () -> Unit, onLongClick: () -> Unit) {
    LinkPreviewRow(
        preview,
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.08f))
            .combinedClickable(
                onClickLabel = stringResource(R.string.ui_open_link_x, preview.site),
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(8.dp)
    )
}

/** The card above the message box for the link being typed. */
@Composable
internal fun ComposerLinkPreview(preview: LinkPreview, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 8.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LinkPreviewRow(preview, Modifier.weight(1f))
        IconButton(onClick = onDismiss) {
            Icon(Icons.Filled.Close, stringResource(R.string.ui_remove_link_preview))
        }
    }
}

@Composable
private fun LinkPreviewRow(preview: LinkPreview, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val thumbnail = remember(preview) { preview.thumbnail?.takeIf { it.isNotEmpty() } }
        if (thumbnail != null) {
            AsyncImage(
                model = thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.padding(end = 10.dp).size(56.dp).clip(RoundedCornerShape(8.dp))
            )
        }
        Column {
            Text(
                preview.title, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (preview.description.isNotBlank()) {
                Text(
                    preview.description, fontSize = 12.sp, lineHeight = 16.sp, color = cs.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                preview.site, fontSize = 12.sp, color = cs.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}
