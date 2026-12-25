package com.whatsgo2.app.ui.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.whatsgo2.app.ui.theme.spatialFast
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.core.GroupInvite
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.components.Avatar
import com.whatsgo2.app.ui.components.AvatarFallback

/** Where the invite sheet is: looking the group up, showing it, or saying why it can't. */
data class InviteSheetState(
    val code: String,
    val invite: GroupInvite? = null,
    /** A message to show instead of the group, or beside it after a failed join. */
    val error: Int? = null,
    val joining: Boolean = false,
    /** The request to join waits for an admin. */
    val requested: Boolean = false
)

/** The person a tapped mention stands for. */
data class MentionSheetState(
    val jid: String,
    val name: String,
    val phone: String?,
    val avatarPath: String?,
    val about: String,
    val isMe: Boolean,
    val isAdmin: Boolean
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GroupInviteSheet(
    state: InviteSheetState,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onJoin: () -> Unit,
    onOpen: (GroupInvite) -> Unit
) {
    AppBottomSheet(onDismiss = onDismiss) {
        SheetColumn {
            val invite = state.invite
            when {
                invite != null -> {
                    Avatar(
                        image = invite.pictureUrl, size = 96.dp, fallback = AvatarFallback.Group,
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Title(invite.name)
                    Quiet(stringResource(R.string.invite_group_members, formatCount(invite.members.toLong())))
                    if (invite.description.isNotBlank()) Detail(invite.description)
                    state.error?.let { Quiet(stringResource(it)) }
                    when {
                        state.requested -> Detail(stringResource(R.string.invite_requested))
                        invite.joined -> MainButton(stringResource(R.string.invite_open)) { onOpen(invite) }
                        else -> MainButton(
                            stringResource(if (invite.approval) R.string.invite_ask else R.string.invite_join),
                            busy = state.joining, onClick = onJoin
                        )
                    }
                }
                state.error != null -> {
                    // there is no picture to be had, so the group's usual stand-in
                    Avatar(
                        image = null, size = 96.dp,
                        fallback = if (state.error == R.string.invite_invalid) {
                            AvatarFallback.Glyph(Icons.Filled.LinkOff)
                        } else AvatarFallback.Group,
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Detail(stringResource(state.error))
                    // a dead link stays dead, so only a failed lookup can be tried again
                    if (state.error != R.string.invite_invalid) {
                        MainButton(stringResource(R.string.ui_retry), onClick = onRetry)
                    }
                }
                else -> LoadingIndicator(Modifier.padding(32.dp).size(72.dp))
            }
        }
    }
}

/** A mentioned person: one card that opens their profile, and what you can do right away. */
@Composable
internal fun MentionSheet(
    state: MentionSheetState,
    onDismiss: () -> Unit,
    onMessage: (() -> Unit)?,
    onViewProfile: (() -> Unit)?
) {
    val context = LocalContext.current
    val phone = state.phone
    AppBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PersonCard(state, onViewProfile)
            if (onMessage == null && phone == null) return@Column
            // joined like a button group: round outside, tight where they meet
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                val both = onMessage != null && phone != null
                if (onMessage != null) SheetAction(
                    Icons.AutoMirrored.Filled.Chat, stringResource(R.string.mention_message), primary = true,
                    roundStart = true, roundEnd = !both, modifier = Modifier.weight(1f), onClick = onMessage
                )
                if (phone != null) SheetAction(
                    Icons.Filled.ContentCopy, stringResource(R.string.mention_copy_number), primary = false,
                    roundStart = !both, roundEnd = true, modifier = Modifier.weight(1f),
                    onClick = { copyNumber(context, phone) }
                )
            }
        }
    }
}

@Composable
private fun PersonCard(state: MentionSheetState, onViewProfile: (() -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 16.dp else 28.dp, spatialFast(), label = "person-corner")
    val viewProfile = stringResource(R.string.ui_view_profile)
    Surface(
        color = cs.surfaceContainerHigh,
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier
                .then(
                    if (onViewProfile == null) Modifier else Modifier.clickable(
                        interactionSource = source, indication = LocalIndication.current,
                        role = Role.Button, onClickLabel = viewProfile, onClick = onViewProfile
                    )
                )
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Avatar(
                image = state.avatarPath, size = 56.dp,
                container = cs.secondaryContainer, content = cs.onSecondaryContainer
            )
            Column(Modifier.weight(1f)) {
                Text(
                    state.name, style = MaterialTheme.typography.titleLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
                // the number is already the title for someone with no name
                val line = when {
                    state.isMe -> stringResource(R.string.mention_you)
                    state.phone != null && state.phone != state.name -> state.phone
                    else -> null
                }
                if (line != null) Text(line, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                if (state.about.isNotBlank()) Text(
                    state.about, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (state.isAdmin) Text(
                    stringResource(R.string.mention_admin),
                    style = MaterialTheme.typography.labelMedium, color = cs.primary
                )
            }
            if (onViewProfile != null) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SheetAction(
    icon: ImageVector,
    label: String,
    primary: Boolean,
    roundStart: Boolean,
    roundEnd: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val outer by animateDpAsState(if (pressed) 12.dp else 24.dp, spatialFast(), label = "action-outer")
    val start = if (roundStart) outer.coerceAtLeast(0.dp) else 8.dp
    val end = if (roundEnd) outer.coerceAtLeast(0.dp) else 8.dp
    Surface(
        onClick = onClick,
        interactionSource = source,
        shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end),
        color = if (primary) cs.primary else cs.secondaryContainer,
        contentColor = if (primary) cs.onPrimary else cs.onSecondaryContainer,
        modifier = modifier.heightIn(min = 48.dp).semantics { role = Role.Button }
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SheetColumn(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
private fun Title(text: String) = Text(
    text, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
    modifier = Modifier.semantics { heading() }
)

@Composable
private fun Quiet(text: String) = Text(
    text, style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
)

@Composable
private fun Detail(text: String) = Text(
    text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
    maxLines = 6, overflow = TextOverflow.Ellipsis
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MainButton(label: String, busy: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = !busy, shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(24.dp)) else Text(label)
    }
}

private fun copyNumber(context: Context, number: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Phone number", number))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, context.getString(R.string.ui_copied), Toast.LENGTH_SHORT).show()
    }
}
