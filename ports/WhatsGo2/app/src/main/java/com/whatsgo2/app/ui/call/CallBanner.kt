package com.whatsgo2.app.ui.call

import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.core.call.CallStage
import com.whatsgo2.app.core.call.CallUiState
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.spatialFast

/**
 * Pill shown above the home top bar while a call is minimized.
 * Active: caller + running timer. Connecting / ringing: caller + status.
 * Always has mute and end (answer and decline while the call is still incoming).
 * Tapping the pill opens the full call UI.
 *
 * The caller applies `statusBarsPadding()` through [modifier].
 */
@Composable
fun CallBanner(
    state: CallUiState,
    onOpen: () -> Unit,
    onToggleMute: () -> Unit,
    onEnd: () -> Unit,
    onAnswer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val incoming = state.stage == CallStage.INCOMING
    val container by animateColorAsState(
        if (state.stage == CallStage.ACTIVE) scheme.secondaryContainer else scheme.primaryContainer,
        effectsDefault(), label = "banner-bg"
    )
    val content = if (state.stage == CallStage.ACTIVE) scheme.onSecondaryContainer else scheme.onPrimaryContainer

    Box(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(container)
                .clickable(role = Role.Button, onClick = onOpen)
                .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier.size(44.dp).clip(ScallopShape(9, 0.08f)).background(scheme.primary),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.Call, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(22.dp)) }

            Column(Modifier.weight(1f)) {
                Text(
                    state.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = content, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (state.stage == CallStage.ACTIVE && !state.reconnecting) {
                    val sec = rememberElapsedSeconds(state.activeSinceElapsed)
                    DigitRollText(formatDuration(sec), MaterialTheme.typography.labelLarge, content)
                } else {
                    Text(
                        when {
                            state.stage == CallStage.ACTIVE -> stringResource(R.string.ui_reconnecting)
                            state.stage == CallStage.INCOMING -> stringResource(R.string.ui_incoming_call)
                            state.stage == CallStage.CALLING -> stringResource(R.string.ui_calling)
                            state.stage == CallStage.RINGING -> stringResource(R.string.ui_ringing)
                            else -> stringResource(R.string.ui_connecting)
                        },
                        style = MaterialTheme.typography.labelLarge, color = content
                    )
                }
            }

            if (incoming) {
                BannerButton(Icons.Filled.CallEnd, stringResource(R.string.ui_decline_call), scheme.error, scheme.onError, onEnd)
                BannerButton(Icons.Filled.Call, stringResource(R.string.ui_answer_call), scheme.primary, scheme.onPrimary, onAnswer)
            } else {
                BannerButton(
                    if (state.muted) Icons.Filled.MicOff else Icons.Filled.Mic,
                    if (state.muted) stringResource(R.string.ui_unmute) else stringResource(R.string.ui_mute),
                    if (state.muted) scheme.primary else scheme.surface.copy(alpha = 0.55f),
                    if (state.muted) scheme.onPrimary else content,
                    onToggleMute
                )
                BannerButton(Icons.Filled.CallEnd, stringResource(R.string.ui_end_call), scheme.error, scheme.onError, onEnd)
            }
        }
    }
}

/** 48dp round button that tightens its corners while pressed. */
@Composable
private fun BannerButton(icon: ImageVector, description: String, container: Color, content: Color, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 14.dp else 24.dp, spatialFast(), label = "banner-btn")
    val bg by animateColorAsState(container, effectsDefault(), label = "banner-btn-bg")
    Box(
        Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(corner))
            .background(bg)
            .clickable(interactionSource = src, indication = LocalIndication.current, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = description, tint = content) }
}