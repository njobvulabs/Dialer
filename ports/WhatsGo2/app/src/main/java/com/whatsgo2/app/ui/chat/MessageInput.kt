package com.whatsgo2.app.ui.chat

import android.widget.Toast
import androidx.compose.ui.platform.LocalContext

import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialDefault
import com.whatsgo2.app.ui.theme.spatialFast
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.drop
import com.whatsgo2.app.ui.chat.models.ChatMessage
import com.whatsgo2.app.ui.chat.models.ReplyKind
import com.whatsgo2.app.core.db.StickerEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageInput(
    draft: TextFieldState,
    replyingTo: ChatMessage?,
    onDismissReply: () -> Unit,
    onAttachClick: () -> Unit,
    onSend: (String, Boolean) -> Unit,
    onTyping: (String) -> Unit = {},
    isRecording: Boolean = false,
    recordSeconds: Int = 0,
    onVoiceStart: () -> Unit = {},
    onVoiceCancel: () -> Unit = {},
    onVoiceSend: (Boolean) -> Unit = {},
    favoriteStickers: List<StickerEntity> = emptyList(),
    soundStickerIds: Set<String> = emptySet(),
    failedStickerIds: Set<String> = emptySet(),
    goneStickerIds: Set<String> = emptySet(),
    panelSound: Pair<String, String>? = null,
    onPanelStickerSound: (StickerEntity, Boolean) -> Unit = { _, _ -> },
    onCancelStickerSound: () -> Unit = {},
    recentStickers: List<StickerEntity> = emptyList(),
    receivedStickers: List<StickerEntity> = emptyList(),
    onStickerSend: (StickerEntity) -> Unit = {},
    onStickerRemove: (StickerEntity, StickerPanelSection) -> Unit = { _, _ -> },
    onStickerFavorite: (StickerEntity) -> Unit = {},
    onStickerDownload: (StickerEntity) -> Unit = {},
    onStickerEdit: (StickerEntity) -> Unit = {},
    editing: ChatMessage? = null,
    onCancelEdit: () -> Unit = {},
    onSubmitEdit: () -> Unit = {},
    /** Group members to suggest after "@"; empty outside groups. */
    mentionCandidates: List<com.whatsgo2.app.core.GroupMember> = emptyList(),
    onMention: (name: String, jid: String) -> Unit = { _, _ -> },
    /** False in channels, where nothing can be sent as view once. */
    allowViewOnce: Boolean = true,
    /** The card for a link in the message being typed. */
    linkPreview: LinkPreview? = null,
    onDismissLinkPreview: () -> Unit = {}
) {
    val text = draft.text
    val isSendActive = text.isNotBlank()
    val context = LocalContext.current
    val viewOnceHint = stringResource(R.string.attachment_view_once_text_compatibility)
    var viewOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(isSendActive) { if (!isSendActive) viewOnce = false }
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val focusRequester = remember { FocusRequester() }

    val cs = MaterialTheme.colorScheme
    val cancelDistancePx = with(LocalDensity.current) { 80.dp.toPx() }
    val lockDistancePx = with(LocalDensity.current) { 80.dp.toPx() }
    val recordingState = rememberUpdatedState(isRecording)
    var recordingLocked by remember { mutableStateOf(false) }
    var recordingViewOnce by remember { mutableStateOf(false) }
    val latestVoiceSend by rememberUpdatedState(onVoiceSend)
    val latestVoiceStart by rememberUpdatedState(onVoiceStart)
    val latestVoiceCancel by rememberUpdatedState(onVoiceCancel)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var showLockInstruction by remember { mutableStateOf(false) }
    val isEditing = editing != null
    val showSend = isSendActive || isRecording || isEditing
    val action = when {
        isEditing -> ComposerAction.SAVE
        showSend -> ComposerAction.SEND
        else -> ComposerAction.RECORD
    }
    var panelOpen by remember { mutableStateOf(false) }
    // held here so that reopening the picker returns to the same place
    var panelShowsStickers by rememberSaveable { mutableStateOf(false) }
    var stickerSection by rememberSaveable { mutableStateOf(StickerPanelSection.FAVORITES) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    fun toggleEmojiPanel() {
        if (panelOpen) {
            panelOpen = false
            focusRequester.requestFocus()
            keyboard?.show()
        } else {
            focusManager.clearFocus()
            keyboard?.hide()
            panelOpen = true
        }
    }

    LaunchedEffect(isRecording) {
        if (!isRecording) {
            recordingLocked = false
            recordingViewOnce = false
        }
    }
    LaunchedEffect(isRecording, recordingLocked) {
        showLockInstruction = false
        if (isRecording && !recordingLocked) {
            while (true) {
                kotlinx.coroutines.delay(1800)
                showLockInstruction = !showLockInstruction
            }
        }
    }
    fun openAttachments() {
        panelOpen = false
        focusManager.clearFocus()
        keyboard?.hide()
        onAttachClick()
    }

    val latestTyping by rememberUpdatedState(onTyping)
    LaunchedEffect(draft, isFocused) {
        if (isFocused) {
            panelOpen = false
            snapshotFlow { draft.text.toString() }.drop(1).collect { latestTyping(it) }
        }
    }
    LaunchedEffect(editing?.messageId) {
        if (editing != null) {
            panelOpen = false
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    BackHandler(enabled = isEditing) { onCancelEdit() }
    BackHandler(enabled = panelOpen) { panelOpen = false }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        var shownPreview by remember { mutableStateOf(linkPreview) }
        if (linkPreview != null) SideEffect { shownPreview = linkPreview }
        AnimatedVisibility(
            visible = linkPreview != null && editing == null,
            enter = expandVertically(animationSpec = spatialDefault()) + fadeIn(effectsDefault()),
            exit = shrinkVertically(animationSpec = spatialDefault()) + fadeOut(effectsFast())
        ) {
            (linkPreview ?: shownPreview)?.let {
                ComposerLinkPreview(it, onDismissLinkPreview, Modifier.padding(bottom = 6.dp))
            }
        }
        var shownReply by remember { mutableStateOf(replyingTo) }
        if (replyingTo != null) SideEffect { shownReply = replyingTo }
        AnimatedVisibility(
            visible = replyingTo != null,
            enter = expandVertically(animationSpec = spatialDefault()) + fadeIn(effectsDefault()),
            exit = shrinkVertically(animationSpec = spatialDefault()) + fadeOut(effectsFast())
        ) {
            (replyingTo ?: shownReply)?.let { msg ->
                val you = stringResource(R.string.ui_you)
                val preview = remember(msg, you) { msg.toReplyPreview(you) }
                val replyName = if (msg.isMine) you else msg.senderName
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    shape = MaterialTheme.shapes.large,
                    color = cs.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(32.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(cs.primary)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (replyName.isBlank()) stringResource(R.string.ui_reply)
                                else stringResource(R.string.ui_replying_to, replyName),
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            QuoteLabel(
                                reply = preview, fontSize = 13.sp, iconSize = 14.dp,
                                color = cs.onSurfaceVariant
                            )
                        }
                        if (preview.kind == ReplyKind.IMAGE || preview.kind == ReplyKind.VIDEO || preview.kind == ReplyKind.STICKER) {
                            QuoteThumb(reply = preview, size = 40.dp, tint = cs.primary)
                        }
                        IconButton(onClick = onDismissReply) {
                            Icon(Icons.Filled.Close, stringResource(R.string.ui_close), modifier = Modifier.size(20.dp), tint = cs.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        var shownEdit by remember { mutableStateOf(editing) }
        if (editing != null) SideEffect { shownEdit = editing }
        AnimatedVisibility(
            visible = isEditing,
            enter = expandVertically(animationSpec = spatialDefault()) + fadeIn(effectsDefault()),
            exit = shrinkVertically(animationSpec = spatialDefault()) + fadeOut(effectsFast())
        ) {
            (editing ?: shownEdit)?.let { msg ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    shape = MaterialTheme.shapes.large,
                    color = cs.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Edit, null, tint = cs.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.ui_edit_message),
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.primary
                            )
                            Text(
                                msg.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onCancelEdit) {
                            Icon(Icons.Filled.Close, stringResource(R.string.ui_cancel_edit), modifier = Modifier.size(20.dp), tint = cs.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // "@" and part of a name just before the cursor: suggest matching members
        val mentionQuery = remember(text, draft.selection, mentionCandidates) {
            if (mentionCandidates.isEmpty() || !draft.selection.collapsed) null
            else {
                val before = text.substring(0, draft.selection.start.coerceIn(0, text.length))
                val at = before.lastIndexOf('@')
                val query = if (at >= 0) before.substring(at + 1) else null
                if (query != null && (at == 0 || before[at - 1].isWhitespace()) && query.none { it.isWhitespace() }) at to query
                else null
            }
        }
        val suggestions = remember(mentionQuery, mentionCandidates) {
            mentionQuery?.let { (_, q) ->
                mentionCandidates.filter { !it.isMe && it.name.isNotBlank() && it.name.contains(q, ignoreCase = true) }.take(5)
            }.orEmpty()
        }
        AnimatedVisibility(
            visible = suggestions.isNotEmpty() && !isRecording,
            enter = expandVertically(animationSpec = spatialDefault()) + fadeIn(effectsDefault()),
            exit = shrinkVertically(animationSpec = spatialDefault()) + fadeOut(effectsFast())
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                shape = MaterialTheme.shapes.large,
                color = cs.surfaceContainerHigh
            ) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    suggestions.forEach { member ->
                        ListItem(
                            headlineContent = { Text(member.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingContent = {
                                com.whatsgo2.app.ui.components.Avatar(
                                    null, 32.dp, fallback = com.whatsgo2.app.ui.components.AvatarFallback.Initial(member.name)
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                            modifier = Modifier.clickable {
                                val (at, _) = mentionQuery ?: return@clickable
                                val end = draft.selection.start
                                draft.edit {
                                    replace(at, end, "@${member.name} ")
                                    selection = TextRange(at + member.name.length + 2)
                                }
                                onMention(member.name, member.jid)
                            }
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = if (viewOnce && isSendActive && !isEditing) cs.secondaryContainer else cs.surfaceContainerHigh,
                contentColor = if (viewOnce && isSendActive && !isEditing) cs.onSecondaryContainer else cs.onSurface
            ) {
                AnimatedContent(
                    targetState = isRecording,
                    transitionSpec = {
                        if (targetState) {
                            (fadeIn(effectsDefault()) +
                                    slideInHorizontally(spatialDefault()) { it / 8 }) togetherWith
                                    (fadeOut(effectsFast()) +
                                            slideOutHorizontally(effectsDefault()) { -it / 10 })
                        } else {
                            (fadeIn(effectsDefault()) +
                                    slideInHorizontally(spatialDefault()) { -it / 10 }) togetherWith
                                    (fadeOut(effectsFast()) +
                                            slideOutHorizontally(effectsDefault()) { it / 8 })
                        }
                    },
                    label = "voice_recording_controls"
                ) { recording ->
                    if (recording) {
                        val recordingMotion = rememberInfiniteTransition(label = "recording_gesture_hint")
                        val cancelArrowOffset by recordingMotion.animateFloat(
                            initialValue = 0f,
                            targetValue = -5f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(550),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "cancel_arrow_offset"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                recordingLocked = false
                                onVoiceCancel()
                            }) {
                                Icon(
                                    Icons.Filled.Delete,
                                    stringResource(R.string.ui_cancel_recording),
                                    tint = cs.error,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Box(Modifier.size(8.dp).clip(CircleShape).background(cs.error))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                formatClock(recordSeconds),
                                color = cs.onSurface,
                                style = MaterialTheme.typography.labelLarge
                            )
                            Spacer(Modifier.width(12.dp))
                            AnimatedContent(
                                modifier = Modifier.weight(1f),
                                targetState = when {
                                    recordingLocked -> RecordHint.LOCKED
                                    showLockInstruction -> RecordHint.SLIDE_UP
                                    else -> RecordHint.CANCEL
                                },
                                transitionSpec = {
                                    (fadeIn(effectsDefault()) +
                                            slideInHorizontally(spatialDefault()) { it / 4 }) togetherWith
                                            (fadeOut(effectsFast()) +
                                                    slideOutHorizontally(effectsDefault()) { -it / 4 })
                                },
                                label = "recording_gesture_instruction"
                            ) { hint ->
                                Row(
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (hint == RecordHint.LOCKED) {
                                        Icon(Icons.Filled.Lock, null, tint = cs.primary, modifier = Modifier.size(16.dp))
                                    } else if (hint == RecordHint.SLIDE_UP) {
                                        Icon(
                                            Icons.Filled.LockOpen,
                                            null,
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier
                                                .offset(y = cancelArrowOffset.dp)
                                                .size(20.dp)
                                        )
                                    } else {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = null,
                                            tint = cs.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        stringResource(hint.label),
                                        color = when (hint) {
                                            RecordHint.LOCKED -> cs.primary
                                            RecordHint.CANCEL -> cs.error
                                            RecordHint.SLIDE_UP -> cs.onSurfaceVariant
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (allowViewOnce) ViewOnceToggle(recordingViewOnce) { recordingViewOnce = it }
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                            IconButton(onClick = ::toggleEmojiPanel, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    if (panelOpen) Icons.Filled.Keyboard else Icons.Filled.EmojiEmotions,
                                    stringResource(R.string.ui_emoji_and_stickers),
                                    tint = cs.onSurfaceVariant
                                )
                            }

                            BasicTextField(
                                state = draft,
                                modifier = Modifier.weight(1f).focusRequester(focusRequester)
                                    .heightIn(min = 48.dp),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = LocalContentColor.current),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences,
                                    imeAction = ImeAction.Default
                                ),
                                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = MAX_INPUT_LINES),
                                cursorBrush = SolidColor(cs.primary),
                                interactionSource = interactionSource,
                                decorator = { innerTextField ->
                                    Box(
                                        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 10.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (text.isEmpty()) Text(
                                            stringResource(R.string.ui_message),
                                            color = cs.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        innerTextField()
                                    }
                                }
                            )

                            if (!isEditing) IconButton(onClick = ::openAttachments, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    Icons.Filled.AttachFile, stringResource(R.string.ui_add_media),
                                    tint = cs.onSurfaceVariant
                                )
                            }
                            AnimatedVisibility(
                                visible = allowViewOnce && isSendActive && !isEditing,
                                enter = expandHorizontally(spatialDefault()) + fadeIn(effectsDefault()),
                                exit = shrinkHorizontally(spatialDefault()) + fadeOut(effectsFast())
                            ) {
                                ViewOnceToggle(viewOnce) { checked ->
                                    viewOnce = checked
                                    if (checked) Toast.makeText(context, viewOnceHint, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
            }

            // Expressive: the action button changes SHAPE with its role - round mic, squircle send,
            // and it squishes further while pressed. Corners spring (spatial), color eases (effects).
            val fabSource = remember { MutableInteractionSource() }
            val fabPressed by fabSource.collectIsPressedAsState()
            val fabCorner by animateDpAsState(
                targetValue = when {
                    fabPressed -> 14.dp
                    isRecording -> 20.dp
                    showSend -> 18.dp
                    else -> 28.dp
                },
                animationSpec = spatialFast(), label = "fab-corner"
            )
            val haptic = LocalHapticFeedback.current
            // an edit cannot be saved while it is empty
            val actionReady = showSend && !(isEditing && !isSendActive)
            val actionContainerColor by animateColorAsState(
                if (actionReady) cs.primary else cs.surfaceContainer, effectsDefault(), label = "fab-bg"
            )
            val actionContentColor by animateColorAsState(
                if (actionReady) cs.onPrimary else cs.onSurfaceVariant, effectsDefault(), label = "fab-fg"
            )

            FloatingActionButton(
                onClick = {
                    when {
                        isEditing -> if (isSendActive) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSubmitEdit()
                        }
                        isRecording -> {
                            recordingLocked = false
                            latestVoiceSend(recordingViewOnce)
                        }
                        isSendActive -> {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSend(draft.text.toString().trim(), viewOnce)
                            viewOnce = false
                            draft.clearText()
                        }
                        else -> {
                            // Reached without a touch gesture (screen reader, keyboard): hands-free.
                            recordingLocked = true
                            onVoiceStart()
                        }
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .pointerInput(isSendActive, isEditing, rtl) {
                        if (isSendActive || isEditing) return@pointerInput

                        // The Initial pass runs before the button's own click detection, so consuming
                        // the release here stops one touch from also counting as a click.
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            // A hands-free recording is sent by the button's normal click.
                            if (recordingState.value) return@awaitEachGesture
                            var cancelled = false
                            var locked = false
                            recordingLocked = false
                            latestVoiceStart()

                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val deltaX = change.position.x - down.position.x
                                val towardsStart = if (rtl) deltaX else -deltaX
                                val movedUp = down.position.y - change.position.y >= lockDistancePx

                                if (towardsStart >= cancelDistancePx && !cancelled && !locked) {
                                    cancelled = true
                                    latestVoiceCancel()
                                }
                                if (movedUp && !cancelled && !locked) {
                                    locked = true
                                    recordingLocked = true
                                }

                                if (!change.pressed) {
                                    change.consume()
                                    if (!cancelled && !locked) {
                                        if (change.uptimeMillis - down.uptimeMillis >= HOLD_TO_SEND_MILLIS) {
                                            latestVoiceSend(recordingViewOnce)
                                        } else {
                                            // A tap keeps recording until Send or Delete.
                                            recordingLocked = true
                                        }
                                    }
                                    break
                                }
                                if (cancelled || locked) change.consume()
                            }
                        }
                    },
                shape = RoundedCornerShape(fabCorner.coerceAtLeast(0.dp)),
                interactionSource = fabSource,
                containerColor = actionContainerColor,
                contentColor = actionContentColor,
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = if (showSend) 4.dp else 2.dp,
                    pressedElevation = 6.dp
                )
            ) {
                AnimatedContent(
                    targetState = action,
                    transitionSpec = {
                        if (targetState != ComposerAction.RECORD) {
                            scaleIn(initialScale = 0.5f, animationSpec = spatialFast()) +
                                    fadeIn(effectsDefault()) togetherWith
                                    scaleOut(targetScale = 1.5f, animationSpec = effectsDefault()) +
                                    fadeOut(effectsFast())
                        } else {
                            scaleIn(initialScale = 0.5f, animationSpec = spatialDefault()) +
                                    fadeIn(effectsDefault()) togetherWith
                                    scaleOut(targetScale = 1.5f, animationSpec = effectsDefault()) +
                                    fadeOut(effectsFast())
                        }
                    },
                    label = "actionIconMorph"
                ) { shown ->
                    Icon(
                        imageVector = when (shown) {
                            ComposerAction.SAVE -> Icons.Filled.Check
                            ComposerAction.SEND -> Icons.AutoMirrored.Filled.Send
                            ComposerAction.RECORD -> Icons.Filled.Mic
                        },
                        contentDescription = stringResource(
                            when (shown) {
                                ComposerAction.SAVE -> R.string.ui_save_changes
                                ComposerAction.SEND -> R.string.ui_send_message
                                ComposerAction.RECORD -> R.string.ui_record_voice
                            }
                        ),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = panelOpen && !isRecording,
            enter = expandVertically(animationSpec = spatialDefault()) + fadeIn(effectsDefault()),
            exit = shrinkVertically(animationSpec = spatialDefault()) + fadeOut(effectsFast())
        ) {
            EmojiStickerPanel(favorites = favoriteStickers, recent = recentStickers, received = receivedStickers, soundStickerIds = soundStickerIds, failedStickerIds = failedStickerIds, goneStickerIds = goneStickerIds, panelSound = panelSound, onSound = onPanelStickerSound, onCancelSound = onCancelStickerSound,
                onEmoji = { emoji ->
                    draft.edit {
                        val start = selection.min
                        replace(start, selection.max, emoji)
                        selection = TextRange(start + emoji.length)
                    }
                    onTyping(draft.text.toString())
                },
                onSticker = { onStickerSend(it); panelOpen = false },
                onRemove = onStickerRemove, onFavorite = onStickerFavorite, onDownload = onStickerDownload,
                onEdit = { onStickerEdit(it); panelOpen = false },
                showStickers = panelShowsStickers && !isEditing, onShowStickers = { panelShowsStickers = it },
                emojiOnly = isEditing,
                section = stickerSection, onSection = { stickerSection = it })
        }
    }
}

private enum class ComposerAction { RECORD, SEND, SAVE }

private const val MAX_INPUT_LINES = 6
/** Releasing the mic after holding it this long sends; a shorter touch is a tap. */
private const val HOLD_TO_SEND_MILLIS = 300L

/** Hint shown next to the timer while recording a voice note. */
private enum class RecordHint(@androidx.annotation.StringRes val label: Int) {
    LOCKED(R.string.ui_locked),
    SLIDE_UP(R.string.ui_slide_up_to_lock),
    CANCEL(R.string.ui_slide_to_cancel)
}
