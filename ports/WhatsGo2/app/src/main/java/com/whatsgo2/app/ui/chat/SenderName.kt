package com.whatsgo2.app.ui.chat

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whatsgo2.app.R
import com.whatsgo2.app.core.GroupSender
import com.whatsgo2.app.core.PhoneFormatter
import com.whatsgo2.app.ui.chat.models.ChatMessage

/** Authors of the open group's messages, by sender address. */
internal val LocalGroupSenders = compositionLocalOf<Map<String, GroupSender>> { emptyMap() }

/** What the line above a group message says. [phone] is set only for someone not in your contacts. */
internal data class SenderLabel(val name: String, val phone: String? = null)

@Composable
internal fun senderLabel(message: ChatMessage): SenderLabel {
    val sender = LocalGroupSenders.current[message.senderJid] ?: return SenderLabel(message.senderName)
    if (sender.saved) return SenderLabel(sender.name.ifBlank { message.senderName })
    if (sender.phoneJid.isEmpty()) return SenderLabel(message.senderName)
    val phone = PhoneFormatter.format(LocalContext.current, sender.phoneJid)
    // their own name for themselves, unless all that is known is a number
    val ownName = listOf(sender.name, message.senderName)
        .firstOrNull { it.isNotBlank() && it != phone && !PhoneFormatter.isPhoneLike(it) }
    return if (ownName == null) SenderLabel(phone) else SenderLabel("~ $ownName", phone)
}

/** The author above a group message. Tapping it opens the same card as a tapped mention. */
@Composable
internal fun SenderName(
    label: SenderLabel,
    /** Who it is (their address): the same person always gets the same colour. */
    colorKey: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier
            .then(if (label.phone != null) Modifier.fillMaxWidth() else Modifier)
            .clip(RoundedCornerShape(4.dp))
            .combinedClickable(
                role = Role.Button, onClickLabel = stringResource(R.string.mention_view),
                onClick = onClick, onLongClick = onLongClick
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label.name, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = senderColor(colorKey),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = if (label.phone != null) Modifier.weight(1f) else Modifier
        )
        label.phone?.let {
            Spacer(Modifier.width(12.dp))
            Text(it, fontSize = 11.sp, color = cs.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** Twelve hues spaced around the wheel; bubbles always carry white text, so they are light and soft. */
private val SenderHues = floatArrayOf(8f, 32f, 52f, 88f, 128f, 160f, 182f, 205f, 232f, 262f, 292f, 330f)

/**
 * A colour for one author, the same every time. Different people mostly get different hues, and the
 * brightness keeps each readable on the dark bubble behind it.
 */
internal fun senderColor(key: String): Color {
    // mix the bits so addresses that differ in a few digits still land far apart
    var h = key.hashCode() * -1640531535
    h = h xor (h ushr 15)
    val hue = SenderHues[Math.floorMod(h, SenderHues.size)]
    return Color.hsv(hue, 0.45f, 1f)
}
