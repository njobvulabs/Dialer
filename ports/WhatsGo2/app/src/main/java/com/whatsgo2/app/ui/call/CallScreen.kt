package com.whatsgo2.app.ui.call

import androidx.compose.ui.semantics.Role

import androidx.compose.runtime.saveable.rememberSaveable

import com.whatsgo2.app.ui.components.AvatarFallback

import com.whatsgo2.app.ui.components.Avatar

import androidx.compose.ui.platform.LocalContext

import com.whatsgo2.app.R

import com.whatsgo2.app.di.appViewModel

import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PhoneMissed
import androidx.compose.material.icons.filled.SignalWifiOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whatsgo2.app.core.call.AudioRoute
import com.whatsgo2.app.core.call.AudioRouteType
import com.whatsgo2.app.core.call.CallManager
import com.whatsgo2.app.core.call.CallMessage
import com.whatsgo2.app.core.call.CallStage
import com.whatsgo2.app.core.call.CallUiState
import com.whatsgo2.app.core.call.CallVideoBridge
import com.whatsgo2.app.core.call.VideoRequest
import com.whatsgo2.app.ui.home.ChatItem
import com.whatsgo2.app.ui.home.ChatListViewModel
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialDefault
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun CallOverlay(onOpenChat: (jid: String, name: String, avatarPath: String?) -> Unit) {
    val callViewModel: CallViewModel = appViewModel()
    val state by callViewModel.state.collectAsStateWithLifecycle()
    var last by remember { mutableStateOf<CallUiState?>(null) }
    if (state != null) last = state
    val visible = state?.expanded == true

    BackHandler(enabled = visible) { callViewModel.minimizeOrDismiss() }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(callViewModel) {
        callViewModel.messages.collect { message ->
            when (message) {
                is CallMessage.Notice -> snackbar.showSnackbar(message.text)
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        callViewModel.onMicPermissionResult(it[Manifest.permission.RECORD_AUDIO] == true)
    }
    val needsMic = state?.needsMicPermission == true
    LaunchedEffect(needsMic) { if (needsMic) permissionLauncher.launch(callPermissions(state?.isVideo == true)) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        callViewModel.onCameraPermissionResult(it)
    }
    val needsCamera = state?.needsCameraPermission == true
    LaunchedEffect(needsCamera) { if (needsCamera) cameraLauncher.launch(Manifest.permission.CAMERA) }

    // keeps sending video while the call UI is minimized
    CameraHost(active = state?.localVideoOn == true, front = state?.frontCamera != false)

    val chatList: ChatListViewModel = appViewModel()
    val chats by chatList.chats.collectAsStateWithLifecycle()

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(spatialDefault()) { it / 6 } + scaleIn(spatialDefault(), initialScale = 0.92f) + fadeIn(effectsDefault()),
        exit = slideOutVertically(spatialDefault()) { it / 6 } + fadeOut(effectsFast()),
        modifier = Modifier.fillMaxSize()
    ) {
        last?.let { s ->
            CallScreen(
                state = s,
                chats = chats,
                snackbar = snackbar,
                onMinimize = callViewModel::minimizeOrDismiss,
                onAnswer = callViewModel::accept,
                onDecline = callViewModel::reject,
                onEnd = callViewModel::hangup,
                onTakeOver = callViewModel::takeOver,
                onToggleRecording = callViewModel::toggleRecording,
                onToggleMute = callViewModel::toggleMute,
                onSelectRoute = callViewModel::selectRoute,
                onToggleCamera = callViewModel::toggleCamera,
                onFlipCamera = callViewModel::switchCamera,
                onAcceptVideo = callViewModel::acceptVideoUpgrade,
                onDeclineVideo = callViewModel::declineVideoUpgrade,
                onReact = callViewModel::sendReaction,
                onAddPeople = { picked -> callViewModel.addParticipants(picked.map { it.id }) },
                onCallAgain = callViewModel::callAgain,
                onMessage = {
                    callViewModel.dismiss()
                    onOpenChat(s.peerJid, s.displayName, s.avatarPath)
                }
            )
        }
    }
}

private enum class Controls { INCOMING, ONGOING, TERMINAL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallScreen(
    state: CallUiState,
    chats: List<ChatItem>,
    snackbar: SnackbarHostState,
    onMinimize: () -> Unit,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onEnd: () -> Unit,
    onTakeOver: () -> Unit,
    onToggleRecording: () -> Unit,
    onToggleMute: () -> Unit,
    onSelectRoute: (AudioRoute) -> Unit,
    onToggleCamera: () -> Unit,
    onFlipCamera: () -> Unit,
    onAcceptVideo: () -> Unit,
    onDeclineVideo: () -> Unit,
    onReact: (String) -> Unit,
    onAddPeople: (List<ChatItem>) -> Unit,
    onCallAgain: () -> Unit,
    onMessage: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    var showRoutes by rememberSaveable { mutableStateOf(false) }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var showReactions by remember { mutableStateOf(false) }
    val reduced = rememberReducedMotion()
    val remote by CallVideoBridge.remoteState.collectAsStateWithLifecycle()
    val remoteKeys = remote.remoteKeys

    LaunchedEffect(state.stage) {
        if (state.stage == CallStage.ACTIVE || (state.isTerminal && state.stage != CallStage.ENDED)) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    LaunchedEffect(state.isTerminal) { if (state.isTerminal) { showReactions = false; showAdd = false } }

    val onVideo = state.stage == CallStage.ACTIVE &&
            (state.remoteVideoOn || (state.isGroup && remoteKeys.any { it.isNotEmpty() }))

    Surface(
        color = if (onVideo) Color.Black else scheme.surface,
        modifier = Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }
    ) {
        Box(Modifier.fillMaxSize()) {
            if (onVideo) VideoStage(state, Modifier.fillMaxSize())

            Column(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(horizontal = 20.dp)
            ) {
                TopRow(state, onMinimize, overVideo = onVideo)
                if (onVideo) {
                    Spacer(Modifier.height(8.dp))
                    CompactIdentity(state)
                    Spacer(Modifier.weight(1f))
                } else {
                    Spacer(Modifier.weight(1f))
                    Hero(state)
                    Spacer(Modifier.height(28.dp))
                    Identity(state)
                    Spacer(Modifier.weight(1.2f))
                }

                AnimatedVisibility(
                    visible = state.videoRequest == VideoRequest.INCOMING,
                    enter = expandVertically(spatialDefault()) + fadeIn(effectsDefault()),
                    exit = shrinkVertically(spatialDefault()) + fadeOut(effectsFast())
                ) {
                    Column {
                        VideoRequestCard(state.displayName, onAcceptVideo, onDeclineVideo)
                        Spacer(Modifier.height(12.dp))
                    }
                }

                val group = when {
                    state.stage == CallStage.INCOMING -> Controls.INCOMING
                    state.isTerminal && state.stage != CallStage.ENDED -> Controls.TERMINAL
                    else -> Controls.ONGOING
                }
                AnimatedVisibility(
                    visible = showReactions && group == Controls.ONGOING,
                    enter = expandVertically(spatialDefault()) + fadeIn(effectsDefault()),
                    exit = shrinkVertically(spatialDefault()) + fadeOut(effectsFast()),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ReactionPicker(onPick = { onReact(it); showReactions = false })
                        Spacer(Modifier.height(12.dp))
                    }
                }

                Box(
                    Modifier.fillMaxWidth().then(
                        if (onVideo && group == Controls.ONGOING)
                            Modifier.clip(RoundedCornerShape(32.dp)).background(scheme.surfaceContainer.copy(alpha = 0.92f)).padding(16.dp)
                        else Modifier
                    )
                ) {
                    AnimatedContent(
                        targetState = group,
                        transitionSpec = {
                            (slideInVertically(spatialDefault()) { it / 4 } + fadeIn(effectsDefault())) togetherWith fadeOut(effectsFast())
                        },
                        label = "controls",
                        modifier = Modifier.fillMaxWidth()
                    ) { g ->
                        when (g) {
                            Controls.INCOMING -> IncomingControls(state.isVideo, onAnswer, onDecline)
                            Controls.ONGOING -> OngoingControls(
                                state, showReactions,
                                onToggleMute, onEnd, onTakeOver, onToggleRecording, onToggleCamera,
                                onAddPerson = { showAdd = true },
                                onToggleReactions = { showReactions = !showReactions },
                                onRouteClick = {
                                    val routes = state.availableRoutes
                                    val current = state.route
                                    if (routes.size == 2 && current != null) routes.firstOrNull { it != current }?.let(onSelectRoute)
                                    else showRoutes = true
                                }
                            )
                            Controls.TERMINAL -> TerminalControls(onCallAgain, onMessage, onMinimize)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            if (state.localVideoOn && state.stage == CallStage.ACTIVE) {
                LocalPreview(
                    onFlip = onFlipCamera,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(top = 64.dp, end = 20.dp)
                        .size(width = 104.dp, height = 148.dp)
                )
            }

            ReactionFloaters(
                state.reactions, reduced,
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 260.dp)
            )

            SnackbarHost(
                snackbar,
                Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 140.dp)
            )
        }
    }

    if (showRoutes) {
        RouteSheet(
            routes = state.availableRoutes, selected = state.route,
            onSelect = { onSelectRoute(it); showRoutes = false },
            onDismiss = { showRoutes = false }
        )
    }
    if (showAdd) {
        AddParticipantSheet(
            chats = chats,
            alreadyInCall = buildSet { add(state.peerJid); state.participants.forEach { add(it.jid) } },
            onAdd = { picked -> onAddPeople(picked); showAdd = false },
            onDismiss = { showAdd = false }
        )
    }
}

@Composable
private fun TopRow(state: CallUiState, onMinimize: () -> Unit, overVideo: Boolean) {
    val tint = if (overVideo) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = onMinimize,
            modifier = if (overVideo) Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)) else Modifier
        ) {
            Icon(
                if (state.isTerminal) Icons.Filled.Close else Icons.Filled.KeyboardArrowDown,
                contentDescription = if (state.isTerminal) stringResource(R.string.ui_close) else stringResource(R.string.ui_minimize_call), tint = tint
            )
        }
        Text(
            when {
                state.isGroup -> stringResource(R.string.ui_group_call)
                state.isVideo || state.localVideoOn || state.remoteVideoOn -> stringResource(R.string.ui_video_call_2)
                else -> stringResource(R.string.ui_voice_call_2)
            },
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.6.sp,
            color = tint
        )
        Spacer(Modifier.size(48.dp))
    }
}

/** Name + timer chip that stays readable on top of a video picture. */
@Composable
private fun CompactIdentity(state: CallUiState) {
    val seconds = rememberElapsedSeconds(if (state.stage == CallStage.ACTIVE) state.activeSinceElapsed else 0L)
    Row(
        Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color.Black.copy(alpha = 0.45f))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column {
            Text(titleFor(state), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (state.reconnecting) Text(stringResource(R.string.ui_reconnecting), style = MaterialTheme.typography.labelLarge, color = Color.White)
            else DigitRollText(formatDuration(seconds), MaterialTheme.typography.labelLarge, Color.White)
        }
        if (state.peerMuted && !state.isGroup) Icon(Icons.Filled.MicOff, contentDescription = stringResource(R.string.ui_x_is_muted, state.displayName), tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

private fun titleFor(s: CallUiState): String =
    if (s.isGroup) "${s.displayName} +${s.participants.size - 1}" else s.displayName

@Composable
private fun Hero(state: CallUiState) {
    val scheme = MaterialTheme.colorScheme
    val reduced = rememberReducedMotion()
    val settled = state.stage == CallStage.ACTIVE || state.isTerminal
    val amplitude by animateFloatAsState(if (settled) 0f else 0.075f, spatialDefault(), label = "halo-shape")
    val haloColor by animateColorAsState(
        when {
            state.stage == CallStage.NO_ANSWER || state.stage == CallStage.DECLINED ||
                    state.stage == CallStage.BUSY || state.stage == CallStage.FAILED -> scheme.errorContainer
            state.stage == CallStage.ACTIVE -> scheme.secondaryContainer
            else -> scheme.primaryContainer
        },
        effectsDefault(), label = "halo-color"
    )
    val rotation = if (!settled && !reduced) {
        val t = rememberInfiniteTransition(label = "halo-spin")
        val r by t.animateFloat(
            0f, 360f,
            infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Restart),
            label = "rot"
        )
        r
    } else 0f

    Box(Modifier.fillMaxWidth().height(248.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(240.dp)
                .graphicsLayer { rotationZ = rotation }
                .clip(ScallopShape(9, amplitude))
                .background(haloColor)
        )
        CallAvatar(state)
        if (state.stage == CallStage.NO_ANSWER) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .padding(start = 130.dp, top = 130.dp)
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(scheme.error),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.PhoneMissed, contentDescription = null, tint = scheme.onError) }
        }
    }
}

@Composable
private fun CallAvatar(state: CallUiState) {
    Avatar(
        image = state.avatarPath,
        size = 168.dp,
        fallback = AvatarFallback.Initial(state.displayName),
        container = MaterialTheme.colorScheme.tertiaryContainer,
        content = MaterialTheme.colorScheme.onTertiaryContainer
    )
}

@Composable
private fun Identity(state: CallUiState) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            titleFor(state),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )

        if (state.recording) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.FiberManualRecord, null, tint = scheme.error, modifier = Modifier.size(12.dp))
                Text(stringResource(R.string.call_recording_status), style = MaterialTheme.typography.labelLarge, color = scheme.error)
            }
        }
        val seconds = rememberElapsedSeconds(if (state.stage == CallStage.ACTIVE) state.activeSinceElapsed else 0L)
        val showTimer = state.stage == CallStage.ACTIVE && !state.reconnecting && !state.voicemail
        val key = if (showTimer) "timer" else statusLabel(state)
        AnimatedContent(
            targetState = key,
            transitionSpec = { fadeIn(effectsDefault()) togetherWith fadeOut(effectsFast()) },
            label = "status"
        ) { k ->
            when {
                k == "timer" -> DigitRollText(
                    formatDuration(seconds),
                    MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                    scheme.onSurface
                )
                state.reconnecting && state.stage == CallStage.ACTIVE -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.SignalWifiOff, null, tint = scheme.tertiary, modifier = Modifier.size(20.dp))
                    Text(k, style = MaterialTheme.typography.titleLarge, color = scheme.tertiary)
                }
                else -> Text(
                    k,
                    style = MaterialTheme.typography.titleLarge,
                    color = when (state.stage) {
                        CallStage.NO_ANSWER, CallStage.DECLINED, CallStage.BUSY, CallStage.FAILED -> scheme.error
                        else -> scheme.onSurfaceVariant
                    }
                )
            }
        }

        if (state.peerMuted && state.stage == CallStage.ACTIVE && !state.isGroup) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.MicOff, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.ui_x_is_muted, state.displayName), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
            }
        }

        supportLine(state)?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
private fun statusLabel(s: CallUiState): String = if (s.voicemail && !s.isTerminal) stringResource(R.string.voicemail_taking_message) else when (s.stage) {
    CallStage.CALLING -> stringResource(R.string.ui_calling)
    CallStage.RINGING -> stringResource(R.string.ui_ringing)
    CallStage.INCOMING -> if (s.isVideo) stringResource(R.string.ui_incoming_video_call) else stringResource(R.string.ui_incoming_voice_call)
    CallStage.CONNECTING -> stringResource(R.string.ui_connecting)
    CallStage.ACTIVE -> if (s.reconnecting) stringResource(R.string.ui_reconnecting) else formatDuration(0)
    CallStage.ENDED -> if (s.durationSeconds > 0) stringResource(R.string.ui_call_ended_x, formatDuration(s.durationSeconds)) else stringResource(R.string.ui_call_ended)
    CallStage.NO_ANSWER -> stringResource(R.string.ui_no_answer)
    CallStage.DECLINED -> stringResource(R.string.ui_call_declined)
    CallStage.BUSY -> stringResource(R.string.ui_line_busy)
    CallStage.FAILED -> stringResource(R.string.ui_couldn_t_connect)
}

@Composable
private fun supportLine(s: CallUiState): String? = when {
    s.stage == CallStage.NO_ANSWER -> stringResource(R.string.ui_x_didn_t_pick_up_call, s.displayName)
    s.stage == CallStage.DECLINED -> stringResource(R.string.ui_x_declined_the_call, s.displayName)
    s.stage == CallStage.BUSY -> stringResource(R.string.ui_x_is_on_another_call_try, s.displayName)
    s.stage == CallStage.FAILED -> stringResource(R.string.ui_check_your_connection_and_try_again)
    s.stage == CallStage.ACTIVE && s.isGroup -> stringResource(R.string.ui_you_2) + s.participants.joinToString { it.name }
    else -> null
}

@Composable
private fun VideoRequestCard(name: String, onAccept: () -> Unit, onDecline: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(scheme.tertiaryContainer).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(44.dp).clip(ScallopShape(9, 0.08f)).background(scheme.tertiary), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Videocam, null, tint = scheme.onTertiary)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.ui_x_wants_to_switch_to_video, name), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = scheme.onTertiaryContainer)
                Text(stringResource(R.string.ui_your_camera_turns_on_when_you), style = MaterialTheme.typography.bodyMedium, color = scheme.onTertiaryContainer)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CallPillButton(stringResource(R.string.ui_not_now), Icons.Filled.Close, scheme.surfaceContainerHighest, scheme.onSurface, onDecline, Modifier.weight(1f), height = 52.dp)
            CallPillButton(stringResource(R.string.ui_switch), Icons.Filled.Videocam, scheme.primary, scheme.onPrimary, onAccept, Modifier.weight(1f), height = 52.dp)
        }
    }
}

@Composable
private fun IncomingControls(isVideo: Boolean, onAnswer: () -> Unit, onDecline: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CallPillButton(stringResource(R.string.ui_decline), Icons.Filled.CallEnd, scheme.error, scheme.onError, onDecline, Modifier.weight(1f), height = 80.dp)
        CallPillButton(stringResource(R.string.ui_answer), if (isVideo) Icons.Filled.Videocam else Icons.Filled.Call, scheme.primary, scheme.onPrimary, onAnswer, Modifier.weight(1f), height = 80.dp)
    }
}

@Composable
private fun OngoingControls(
    state: CallUiState,
    reactionsOpen: Boolean,
    onToggleMute: () -> Unit,
    onEnd: () -> Unit,
    onTakeOver: () -> Unit,
    onToggleRecording: () -> Unit,
    onToggleCamera: () -> Unit,
    onAddPerson: () -> Unit,
    onToggleReactions: () -> Unit,
    onRouteClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val route = state.route
    val (routeIcon, routeLabel) = when (route?.type) {
        AudioRouteType.SPEAKER -> Icons.Filled.VolumeUp to stringResource(R.string.ui_speaker)
        AudioRouteType.BLUETOOTH -> Icons.Filled.Bluetooth to route.label
        AudioRouteType.WIRED -> Icons.Filled.Headset to stringResource(R.string.ui_headset)
        else -> Icons.Filled.PhoneInTalk to stringResource(R.string.ui_phone)
    }
    val active = state.stage == CallStage.ACTIVE
    if (state.voicemail) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CallPillButton(stringResource(R.string.voicemail_take_over), Icons.Filled.Call, scheme.primary, scheme.onPrimary, onTakeOver, Modifier.fillMaxWidth(), height = 72.dp)
            CallPillButton(stringResource(R.string.ui_end_call), Icons.Filled.CallEnd, scheme.error, scheme.onError, onEnd, Modifier.fillMaxWidth(), height = 72.dp)
        }
        return
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CallControlButton(
                routeIcon, routeLabel, checked = route != null && route.type != AudioRouteType.EARPIECE,
                onClick = onRouteClick, modifier = Modifier.weight(1f), description = stringResource(R.string.ui_audio_output_x, routeLabel)
            )
            CallControlButton(
                if (state.localVideoOn) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                when {
                    state.videoRequest == VideoRequest.OUTGOING -> stringResource(R.string.ui_asking)
                    state.localVideoOn -> stringResource(R.string.ui_camera)
                    else -> stringResource(R.string.ui_video)
                },
                checked = state.localVideoOn, onClick = onToggleCamera, modifier = Modifier.weight(1f),
                enabled = active && state.videoRequest != VideoRequest.OUTGOING,
                description = if (state.localVideoOn) stringResource(R.string.ui_turn_camera_off) else if (state.isVideo) stringResource(R.string.ui_turn_camera_on) else stringResource(R.string.ui_switch_to_video_call)
            )
            CallControlButton(
                if (state.muted) Icons.Filled.MicOff else Icons.Filled.Mic,
                if (state.muted) stringResource(R.string.ui_muted) else stringResource(R.string.ui_mute), checked = state.muted,
                onClick = onToggleMute, modifier = Modifier.weight(1f)
            )
            CallControlButton(
                Icons.Filled.AddReaction, stringResource(R.string.ui_react), checked = reactionsOpen, onClick = onToggleReactions,
                modifier = Modifier.weight(1f), enabled = active, description = stringResource(R.string.ui_send_a_reaction)
            )
            CallControlButton(
                Icons.Filled.PersonAdd, stringResource(R.string.ui_add), checked = false, onClick = onAddPerson,
                modifier = Modifier.weight(1f), enabled = active, description = stringResource(R.string.ui_add_people_to_the_call)
            )
        }
        if (active) {
            CallPillButton(
                stringResource(if (state.recording) R.string.call_recording_stop else R.string.call_recording_start),
                if (state.recording) Icons.Filled.Stop else Icons.Filled.FiberManualRecord,
                if (state.recording) scheme.errorContainer else scheme.surfaceContainerHighest,
                if (state.recording) scheme.onErrorContainer else scheme.onSurface,
                onToggleRecording, Modifier.fillMaxWidth(), height = 56.dp
            )
        }
        CallPillButton(stringResource(R.string.ui_end_call), Icons.Filled.CallEnd, scheme.error, scheme.onError, onEnd, Modifier.fillMaxWidth(), height = 72.dp)
    }
}

@Composable
private fun TerminalControls(onCallAgain: () -> Unit, onMessage: () -> Unit, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CallPillButton(stringResource(R.string.ui_call_again), Icons.Filled.Call, scheme.primary, scheme.onPrimary, onCallAgain, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CallPillButton(
                stringResource(R.string.ui_message), Icons.AutoMirrored.Filled.Message,
                scheme.secondaryContainer, scheme.onSecondaryContainer, onMessage, Modifier.weight(1f), height = 64.dp
            )
            CallPillButton(
                stringResource(R.string.ui_close), Icons.Filled.Close,
                scheme.surfaceContainerHighest, scheme.onSurface, onClose, Modifier.weight(1f), height = 64.dp
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RouteSheet(
    routes: List<AudioRoute>,
    selected: AudioRoute?,
    onSelect: (AudioRoute) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(
                stringResource(R.string.ui_audio_output),
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.6.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.ui_hear_the_call_on), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                routes.forEachIndexed { i, route ->
                    val shape = RoundedCornerShape(
                        topStart = if (i == 0) 24.dp else 6.dp, topEnd = if (i == 0) 24.dp else 6.dp,
                        bottomStart = if (i == routes.lastIndex) 24.dp else 6.dp,
                        bottomEnd = if (i == routes.lastIndex) 24.dp else 6.dp
                    )
                    RouteRow(
                        route = route,
                        isSelected = selected?.type == route.type && selected.deviceId == route.deviceId,
                        shape = shape,
                        onClick = {
                            onSelect(route)
                            scope.launch { sheetState.hide() }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun RouteRow(route: AudioRoute, isSelected: Boolean, shape: RoundedCornerShape, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (isSelected) scheme.primaryContainer else scheme.surfaceContainerHigh, effectsDefault(), label = "row-bg"
    )
    val content = if (isSelected) scheme.onPrimaryContainer else scheme.onSurface
    val icon: ImageVector = when (route.type) {
        AudioRouteType.EARPIECE -> Icons.Filled.PhoneInTalk
        AudioRouteType.SPEAKER -> Icons.Filled.VolumeUp
        AudioRouteType.BLUETOOTH -> Icons.Filled.Bluetooth
        AudioRouteType.WIRED -> Icons.Filled.Headset
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(shape)
            .background(container)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(icon, contentDescription = null, tint = content)
        Text(route.label, style = MaterialTheme.typography.titleMedium, color = content, modifier = Modifier.weight(1f))
        if (isSelected) Icon(Icons.Filled.Check, contentDescription = stringResource(com.whatsgo2.app.R.string.ui_selected), tint = content)
    }
}
