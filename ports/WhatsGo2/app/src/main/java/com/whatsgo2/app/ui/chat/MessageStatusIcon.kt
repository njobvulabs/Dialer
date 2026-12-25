package com.whatsgo2.app.ui.chat

import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.ui.chat.models.MessageStatus
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.extraColors

@Composable
fun MessageStatusIcon(
    status: MessageStatus,
    modifier: Modifier = Modifier,
    /** Tint for the not-yet-read states; null uses onSurfaceVariant. Used for ticks drawn on top of media. */
    unreadTint: Color? = null
) {
    val cs = MaterialTheme.colorScheme
    val readTick = MaterialTheme.extraColors.readTick

    val tint by animateColorAsState(
        targetValue = when (status) {
            MessageStatus.FAILED -> cs.error
            MessageStatus.READ -> readTick
            else -> unreadTint ?: cs.onSurfaceVariant
        },
        animationSpec = effectsFast(),
        label = "status-tint"
    )

    val icon = when (status) {
        MessageStatus.SENDING -> Icons.Filled.Schedule
        MessageStatus.SENT -> Icons.Rounded.Check
        MessageStatus.DELIVERED -> Icons.Rounded.DoneAll
        MessageStatus.READ -> Icons.Rounded.DoneAll
        MessageStatus.FAILED -> Icons.Filled.ErrorOutline
    }
    val description = when (status) {
        MessageStatus.SENDING -> stringResource(R.string.ui_sending_2)
        MessageStatus.SENT -> stringResource(R.string.ui_sent)
        MessageStatus.DELIVERED -> stringResource(R.string.ui_delivered)
        MessageStatus.READ -> stringResource(R.string.ui_read)
        MessageStatus.FAILED -> stringResource(R.string.ui_failed_to_send)
    }

    Crossfade(
        targetState = icon,
        animationSpec = effectsFast(),
        label = "status-icon"
    ) { ic ->
        Icon(
            imageVector = ic,
            contentDescription = description,
            tint = tint,
            modifier = modifier.size(16.dp)
        )
    }
}