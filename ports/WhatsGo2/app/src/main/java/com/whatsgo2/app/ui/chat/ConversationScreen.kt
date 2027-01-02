package com.whatsgo2.app.ui.chat

import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.ui.layout.layout
import com.whatsgo2.app.ui.home.ProfilePhotoViewer
import com.whatsgo2.app.ui.home.ProfileInfoLayer
import com.whatsgo2.app.ui.home.ChatItem
import androidx.compose.material.icons.filled.PhotoLibrary
import com.whatsgo2.app.ui.components.rememberGalleryAccess
import com.whatsgo2.app.core.MEDIA_VISIBILITY_ON
import android.util.Log
import android.os.Build
import android.content.ClipboardManager
import android.content.ClipData
import com.whatsgo2.app.core.ViewOnceContent
import com.whatsgo2.app.core.ViewOnceKind
import com.whatsgo2.app.core.canSend
import com.whatsgo2.app.core.removed
import com.whatsgo2.app.ui.theme.PredictiveBackLayer
import com.whatsgo2.app.ui.group.GroupInfoScreen
import androidx.compose.ui.semantics.Role

import com.whatsgo2.app.ui.components.PersonPhotoContent
import com.whatsgo2.app.ui.components.PhotoViewerDialog

import com.whatsgo2.app.ui.components.Avatar
import com.whatsgo2.app.ui.components.AvatarFallback

import com.whatsgo2.app.data.media.generateImageThumbnail
import com.whatsgo2.app.data.media.generateVideoThumbnail

import com.whatsgo2.app.R

import com.whatsgo2.app.di.appViewModel

import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialDefault
import com.whatsgo2.app.ui.theme.topBarModeTransition
import androidx.activity.compose.PredictiveBackHandler
import com.whatsgo2.app.core.CHANNEL_POST_WINDOW_SEC
import com.whatsgo2.app.core.editWindowSec
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import com.whatsgo2.app.ui.call.CallScreen
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.whatsgo2.app.core.PhoneFormatter
import com.whatsgo2.app.data.media.getAudioDuration
import com.whatsgo2.app.data.media.generateWaveform
import com.whatsgo2.app.ui.chat.models.*
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import android.widget.Toast
import kotlinx.coroutines.cancel
import java.io.ByteArrayOutputStream
import androidx.compose.animation.Crossfade
import com.whatsgo2.app.ui.home.ChatListViewModel

import com.whatsgo2.app.ui.theme.ThemeViewModel
import com.whatsgo2.app.ui.theme.WallpaperBackground



@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConversationScreen(
    chatJid: String,
    contactName: String,
    contactStatus: String,
    contactAvatarPath: String? = null,
    /** A channel: only its owner and admins can post. */
    isChannel: Boolean = false,
    isVisible: Boolean = true,
    onBack: () -> Unit = {},
    onOpenMedia: (MediaType, String) -> Unit,
    /** Opens another chat, e.g. messaging someone from group info. */
    onOpenChat: ((jid: String, name: String, avatarPath: String?) -> Unit)? = null,
    onOpenStatus: (String, Boolean) -> Unit = { _, _ -> },
    onChatScreenSettings: () -> Unit = {},
    viewModel: ConversationViewModel = appViewModel(),
    themeViewModel: ThemeViewModel = appViewModel()
) {
    val mentionNames by viewModel.mentionNames.collectAsStateWithLifecycle()
    val senders by viewModel.senders.collectAsStateWithLifecycle()
    val editHistory by viewModel.editHistoryEnabled.collectAsStateWithLifecycle()
    var historyFor by remember(chatJid) { mutableStateOf<ChatMessage?>(null) }
    var pollVotesFor by remember(chatJid) { mutableStateOf<ChatMessage?>(null) }
    var showPollSheet by rememberSaveable(chatJid) { mutableStateOf(false) }
    val messageActions = remember(viewModel, chatJid, editHistory) {
        MessageActions(
            onMention = viewModel::showMention, onSender = viewModel::showSender,
            onGroupInvite = viewModel::showInvite,
            onEditHistory = if (editHistory) { message: ChatMessage -> historyFor = message } else null,
            onPollVote = viewModel::votePoll,
            onPollVotes = { message -> pollVotesFor = message }
        )
    }
    CompositionLocalProvider(
        LocalVoicePlayer provides viewModel.voicePlayer,
        LocalMentionNames provides mentionNames,
        LocalGroupSenders provides senders,
        LocalMessageActions provides messageActions
    ) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val startCall = com.whatsgo2.app.ui.call.rememberCallStarter()
    val callsEnabled by com.whatsgo2.app.ui.calls.rememberCallsEnabled()
    val liveContact by remember(chatJid) {
        viewModel.observeContact(chatJid)
    }.collectAsStateWithLifecycle(initialValue = null)

    val channel by remember(chatJid, isChannel) {
        if (isChannel) viewModel.observeChannel(chatJid) else flowOf(null)
    }.collectAsStateWithLifecycle(initialValue = null)
    val canPost = channel?.canPost == true

    val groupInfo by viewModel.groupInfo.collectAsStateWithLifecycle()
    val pendingReceipts by viewModel.pendingReceipts.collectAsStateWithLifecycle()
    val sendingReceipts by viewModel.sendingReceipts.collectAsStateWithLifecycle()
    val soundStickerIds by viewModel.soundStickerIds.collectAsStateWithLifecycle()
    val panelSound by viewModel.panelSound.collectAsStateWithLifecycle()
    val favoriteStickers by viewModel.favoriteStickers.collectAsStateWithLifecycle()
    val failedStickerIds by viewModel.failedStickerIds.collectAsStateWithLifecycle()
    val goneStickerIds by viewModel.goneStickerIds.collectAsStateWithLifecycle()
    val recentStickers by viewModel.recentStickers.collectAsStateWithLifecycle()
    val receivedStickers by viewModel.receivedStickers.collectAsStateWithLifecycle()

    var ephemeral by remember(chatJid) { mutableLongStateOf(viewModel.ephemeralSeconds(chatJid)) }
    var blocked by remember(chatJid) { mutableStateOf(false) }
    var showPhoto by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(chatJid, isChannel) {
        if (!isChannel && chatJid.endsWith("@s.whatsapp.net")) blocked = viewModel.isBlocked(chatJid)
    }

    LaunchedEffect(chatJid, isChannel) {
        if (isChannel) viewModel.refreshChannelInfo(chatJid)
    }

    val avatarPath = liveContact?.avatarPath ?: contactAvatarPath

    val keyboardController = LocalSoftwareKeyboardController.current
    val coroutineScope = rememberCoroutineScope()
    val isKeyboardOpen = WindowInsets.isImeVisible

    DisposableEffect(chatJid) {
        viewModel.open(chatJid)
        runCatching { viewModel.requestAvatarRefresh(chatJid) }
        onDispose {
            viewModel.close()
        }
    }

    DisposableEffect(lifecycleOwner, isVisible, chatJid) {
        fun updateVisibility() {
            viewModel.setChatVisible(isVisible && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        }
        val observer = LifecycleEventObserver { _, _ -> updateVisibility() }
        lifecycleOwner.lifecycle.addObserver(observer)
        updateVisibility()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setChatVisible(false)
        }
    }

    val phone by produceState(initialValue = "", chatJid) {
        value = if (chatJid.endsWith("@s.whatsapp.net")) {
            withContext(Dispatchers.Default) { PhoneFormatter.format(context, chatJid) }
        } else ""
    }

    val liveSubtitle by viewModel.presenceSubtitle.collectAsStateWithLifecycle()
    val channelStatus = channel?.let { stringResource(R.string.ui_channel_x_followers, formatCount(it.subscribers)) }
    val youLabel = stringResource(R.string.ui_you)
    val groupStatus = groupInfo?.takeUnless { it.removed }?.let { info ->
        val listed = if (info.memberCount < GROUP_SUBTITLE_YOU_BELOW) info.members else info.members.filterNot { it.isMe }
        val names = listed.take(GROUP_SUBTITLE_MEMBERS)
            .map { if (it.isMe) youLabel else it.name }.filter { it.isNotBlank() }
        if (names.isEmpty()) stringResource(R.string.ui_x_members, info.memberCount) else names.joinToString(", ")
    }
    val displayStatus = liveSubtitle ?: channelStatus ?: groupStatus ?: ""
    val activeLabels = listOf(
        stringResource(R.string.ui_online), stringResource(R.string.ui_typing), stringResource(R.string.ui_recording_audio)
    )
    val isOnline = liveSubtitle != null && activeLabels.any { displayStatus.endsWith(it, ignoreCase = true) }

    val baseName = channel?.name
        ?: groupInfo?.name?.takeIf { it.isNotBlank() }
        ?: contactName
    val selfName = stringResource(R.string.ui_x_you, baseName)
    val selfSuffix = stringResource(R.string.ui_x_you, "")
    val shownName = when {
        chatJid.endsWith("@g.us") || channel != null || !viewModel.isOwnChat(chatJid) -> baseName
        baseName.endsWith(selfSuffix) -> baseName
        else -> selfName
    }
    SideEffect { viewModel.setChatTitle(shownName, avatarPath) }
    val playingElsewhere = rememberNowPlaying(viewModel.voicePlayer, exceptChat = chatJid)
    val profile = remember(shownName, displayStatus, isOnline, avatarPath, phone) {
        ChatProfile(
            name = shownName,
            avatarLetter = shownName.take(1).uppercase(),
            statusText = displayStatus,
            isOnline = isOnline,
            phone = phone,
            avatarPath = avatarPath
        )
    }

    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val themeSettings by themeViewModel.settings.collectAsStateWithLifecycle()
    val ownWallpaper = themeSettings.chatWallpapers[chatJid]
    var showWallpaperSheet by rememberSaveable(chatJid) { mutableStateOf(false) }
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val selectionMode = selected.isNotEmpty()
    val pinned by viewModel.pinned.collectAsStateWithLifecycle()
    val selfIsAdmin by viewModel.selfIsAdmin.collectAsStateWithLifecycle()
    val selectedMsgs = remember(messages, selected) { messages.filter { it.messageId in selected } }
    /** Whose contact page is open from a mention: their address, name and picture. */
    var profileOf by remember(chatJid) { mutableStateOf<Triple<String, String, String?>?>(null) }
    val withGalleryAccess = rememberGalleryAccess()
    var showMediaVisibility by rememberSaveable(chatJid) { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showPinDialog by rememberSaveable { mutableStateOf(false) }
    var showForwardSheet by rememberSaveable { mutableStateOf(false) }
    var infoFor by remember { mutableStateOf<ChatMessage?>(null) }
    var stickerDetailsFor by remember(chatJid) { mutableStateOf<ChatMessage?>(null) }
    var reactionsFor by remember(chatJid) { mutableStateOf<ChatMessage?>(null) }
    var pickingReactionFor by remember(chatJid) { mutableStateOf<ChatMessage?>(null) }
    var pickingStickerFor by remember(chatJid) { mutableStateOf<ChatMessage?>(null) }

    LaunchedEffect(Unit) {
        viewModel.toasts.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    val replyingTo by viewModel.replyingTo.collectAsStateWithLifecycle()
    val draftPreview by viewModel.draftPreview.collectAsStateWithLifecycle()
    val editing by viewModel.editing.collectAsStateWithLifecycle()
    val pendingDocument by viewModel.pendingDocument.collectAsStateWithLifecycle()
    var showMediaSheet by rememberSaveable { mutableStateOf(false) }
    var attachmentLibrary by rememberSaveable(chatJid) { mutableStateOf<AttachmentLibrary?>(null) }
    // held by the view model, so that turning the phone doesn't throw away an opened view-once item
    val activeViewOnce by viewModel.viewOnce.collectAsStateWithLifecycle()
    val openingViewOnce by viewModel.openingViewOnce.collectAsStateWithLifecycle()
    val olderHistory by viewModel.olderHistory.collectAsStateWithLifecycle()
    fun cancelViewOnceOpen() = viewModel.cancelViewOnceOpen()
    // close it when the chat is left, not when the screen is rebuilt after rotation
    var shownWhileVisible by remember { mutableStateOf(false) }
    LaunchedEffect(isVisible) {
        if (isVisible) shownWhileVisible = true
        else if (shownWhileVisible) {
            cancelViewOnceOpen()
            viewModel.closeViewOnce()
        }
    }
    val activity = androidx.activity.compose.LocalActivity.current
    DisposableEffect(lifecycleOwner, activity) {
        // and when the app really goes to the background
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && activity?.isChangingConfigurations != true) {
                viewModel.closeViewOnce()
                viewModel.stopStickerSound()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var editingAttachments by rememberSaveable(chatJid) { mutableStateOf<List<String>>(emptyList()) }
    var gallerySelection by rememberSaveable(chatJid) { mutableStateOf(arrayListOf<String>()) }
    var cameraOpen by rememberSaveable(chatJid) { mutableStateOf(false) }
    /** The photo or video just taken, while it is in the editor. */
    var cameraCapture by rememberSaveable(chatJid) { mutableStateOf<String?>(null) }
    var stickerSource by rememberSaveable(chatJid) { mutableStateOf<String?>(null) }
    // set when the sticker maker is editing a sticker rather than making a new one
    var editingSticker by rememberSaveable(chatJid) { mutableStateOf(false) }
    var editingStickerSound by rememberSaveable(chatJid) { mutableStateOf<String?>(null) }
    val stickerEditScope = rememberCoroutineScope()
    fun editSticker(load: suspend () -> StickerToEdit?) {
        stickerEditScope.launch {
            val sticker = load() ?: return@launch
            editingSticker = true
            editingStickerSound = sticker.soundPath
            stickerSource = Uri.fromFile(File(sticker.path)).toString()
        }
    }
    var showProfile by rememberSaveable { mutableStateOf(false) }
    var showChannelProfile by rememberSaveable { mutableStateOf(false) }
    var showGroupProfile by rememberSaveable { mutableStateOf(false) }
    var searchOpen by rememberSaveable(chatJid) { mutableStateOf(false) }
    var searchQuery by rememberSaveable(chatJid) { mutableStateOf("") }

    val visibleMessages = remember(messages, searchQuery) {
        if (searchQuery.isBlank()) messages
        else messages.filter { it.text.contains(searchQuery, ignoreCase = true) }
    }

    val listState = rememberLazyListState()

    // ---- tap on a quoted message: scroll to the original and flash it ----
    var flashId by remember { mutableStateOf<String?>(null) }
    val latestVisible by rememberUpdatedState(visibleMessages)
    val jumpToQuoted: (String) -> Unit = { targetId ->
        coroutineScope.launch {
            val status = runCatching { viewModel.statusById(targetId) }.getOrNull()
            if (status != null) {
                onOpenStatus(if (status.fromMe) "" else status.senderJid, status.fromMe)
                return@launch
            }
            if (latestVisible.none { it.messageId == targetId }) {
                // an active search filter can hide it: clear the search first
                if (searchQuery.isNotBlank()) { searchOpen = false; searchQuery = "" }
                // original may be older than the loaded window: page back until it shows up
                if (!viewModel.loadUntil(targetId)) {
                    Toast.makeText(context, resources.getString(R.string.ui_original_message_is_no_longer_available), Toast.LENGTH_SHORT).show()
                    return@launch
                }
            }
            val idx = withTimeoutOrNull(2000) {
                snapshotFlow { latestVisible.indexOfFirst { it.messageId == targetId } }.first { it >= 0 }
            }
            if (idx == null) {
                Toast.makeText(context, resources.getString(R.string.ui_original_message_is_no_longer_available), Toast.LENGTH_SHORT).show()
                return@launch
            }
            // reverseLayout: a negative offset lifts the item up from the bottom edge, towards the middle
            listState.animateScrollToItem(idx, -(listState.layoutInfo.viewportSize.height / 3))
            flashId = targetId
            delay(1400)
            if (flashId == targetId) flashId = null
        }
    }

    // entering the chat whose audio is playing goes to that message, once per visit
    var wentToPlaying by rememberSaveable(chatJid) { mutableStateOf(false) }
    LaunchedEffect(chatJid) {
        if (wentToPlaying) return@LaunchedEffect
        wentToPlaying = true
        val playback = viewModel.voicePlayer.state.value
        val playingId = playback.messageId?.takeIf { playback.source?.chatJid == chatJid }
            ?: return@LaunchedEffect
        snapshotFlow { latestVisible }.first { it.isNotEmpty() }
        // after the screen has slid in and the list has settled at its newest message
        delay(400)
        jumpToQuoted(playingId)
    }

    var backProgress by remember { mutableStateOf(0f) }
    var isBackInProgress by remember { mutableStateOf(false) }
    val isGroup by viewModel.isGroup.collectAsStateWithLifecycle()

    PredictiveBackHandler(enabled = !selectionMode && !searchOpen) { progressFlow ->
        try {
            isBackInProgress = true
            progressFlow.collect { backEvent -> backProgress = backEvent.progress }
            onBack()
        } catch (_: CancellationException) {
            backProgress = 0f
        } finally {
            isBackInProgress = false
        }
    }
    BackHandler(enabled = selectionMode) { viewModel.clearSelection() }
    BackHandler(enabled = searchOpen) {
        searchOpen = false
        searchQuery = ""
    }

    val newest = messages.firstOrNull()
    val newestId = newest?.messageId
    val newestIsMine = newest?.isMine == true

    LaunchedEffect(newestId) {
        if (newestId != null && (newestIsMine || listState.firstVisibleItemIndex < 2)) {
            // single source of list motion: no animateItem / layout animation runs on top of this
            listState.animateScrollToItem(0)
        }
    }

    val scaleFactor = 1f - (backProgress * 0.06f)
    val translationXFactor = backProgress * 80f
    val cornerRadius = (backProgress * 32).dp
    val recording by viewModel.recording.collectAsStateWithLifecycle()
    val pendingAudio by viewModel.pendingAudio.collectAsStateWithLifecycle()
    val importingAudio by viewModel.importingAudio.collectAsStateWithLifecycle()

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = GALLERY_SELECTION_LIMIT)
    ) { uris ->
        if (uris.isNotEmpty()) {
            gallerySelection = ArrayList(uris.map(Uri::toString).distinct().take(GALLERY_SELECTION_LIMIT))
        }
    }

    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importAudio)
    }

    val stickerSourceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        editingSticker = false
        editingStickerSound = null
        stickerSource = uri?.toString()
    }

    val documentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importDocument)
    }

    val recordSeconds by viewModel.recordSeconds.collectAsStateWithLifecycle()
    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) viewModel.startRecording() }
    val startVoice = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.startRecording()
        } else {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .graphicsLayer {
                scaleX = scaleFactor
                scaleY = scaleFactor
                translationX = translationXFactor
                shape = RoundedCornerShape(cornerRadius)
                clip = backProgress > 0f
            }
    ) {
        // ---- Wallpaper spans the WHOLE screen: behind top bar, message area, and input bar ----
        // Renders nothing when no wallpaper is set, so surfaceContainerLowest (Box background) shows.
        // a chat's own wallpaper wins; then the pattern if it is on; then the default image
        if (ownWallpaper == null && themeSettings.chatPattern.enabled) {
            com.whatsgo2.app.ui.theme.PatternWallpaper(themeSettings.chatPattern)
        } else WallpaperBackground(
            uri = ownWallpaper?.uri ?: themeSettings.wallpaperUri,
            dim = ownWallpaper?.dim ?: themeSettings.wallpaperDim
        )

        Scaffold(
            // Transparent so the wallpaper shows through the bottomBar slot and between bubbles.
            // Top bar stays opaque because ConversationTopBar has its own Surface(surfaceContainer).
            containerColor = Color.Transparent,
            topBar = {
                Column {
                    // audio started in another chat can still be paused or closed from here
                    NowPlayingBar(
                        playingElsewhere, viewModel.voicePlayer,
                        onOpen = { onOpenChat?.invoke(it.chatJid, it.chatName, it.avatarPath) },
                        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer).statusBarsPadding()
                    )
                    AnimatedContent(
                        targetState = selectionMode, transitionSpec = { topBarModeTransition() }, label = "topbar",
                        modifier = if (playingElsewhere != null) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier
                    ) { selecting ->
                        if (selecting) {
                            val single = selectedMsgs.singleOrNull()
                            val liveOk = selectedMsgs.none { it.messageId.startsWith("local_") }
                            SelectionTopBar(
                                count = selected.size,
                                canPin = !isChannel && single != null && !single.isDeleted && !single.viewOnce && liveOk,
                                isPinned = single?.isPinned == true,
                                canInfo = single != null && (single.isMine || single.isDeleted) && liveOk && !isChannel,
                                canForward = selectedMsgs.isNotEmpty() && liveOk &&
                                        selectedMsgs.all { !it.isDeleted && !it.viewOnce },
                                canEdit = (!isChannel || canPost) && !blocked && !(isGroup && (groupInfo?.canSend == false || groupInfo?.removed == true)) &&
                                        !recording && single?.canEdit == true &&
                                        System.currentTimeMillis() / 1000 - single.timestamp <= editWindowSec(chatJid),
                                onEdit = { single?.let(viewModel::startEdit) },
                                onClose = { viewModel.clearSelection() },
                                onPin = {
                                    single?.let { if (it.isPinned) viewModel.unpin(it) else showPinDialog = true }
                                },
                                onInfo = { infoFor = single; viewModel.clearSelection() },
                                onForward = { showForwardSheet = true },
                                onDelete = { showDeleteDialog = true },
                                canCopy = selectedMsgs.any { it.copyableText != null },
                                canShare = selectedMsgs.isNotEmpty() && selectedMsgs.all { it.isShareable },
                                canSave = selectedMsgs.isNotEmpty() && selectedMsgs.all { it.isSavableToGallery },
                                savesToMusic = selectedMsgs.all { it.media?.isAudio == true },
                                onCopy = {
                                    copyMessages(context, selectedMsgs, mentionNames)
                                    viewModel.clearSelection()
                                },
                                onShare = {
                                    val sharing = selectedMsgs.sortedBy { it.timestamp }
                                    val words = joinedText(sharing, mentionNames)
                                    viewModel.clearSelection()
                                    coroutineScope.launch {
                                        runCatching {
                                            val intent = withContext(Dispatchers.IO) { shareIntent(context, sharing, words) }
                                            context.startActivity(intent)
                                        }.onFailure {
                                            if (it is CancellationException) throw it
                                            Log.w("ConversationScreen", "share failed", it)
                                            Toast.makeText(context, resources.getString(R.string.ui_couldn_t_share), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onSave = {
                                    val saving = selectedMsgs
                                    withGalleryAccess { viewModel.saveToGallery(saving) }
                                },
                            )
                        } else {
                            ConversationTopBar(
                                onChatScreenSettings = onChatScreenSettings,
                                profile = profile,
                                chatJid = chatJid,
                                isGroup = isGroup,
                                onBack = onBack,
                                onProfileClick = {
                                    coroutineScope.launch {
                                        if (isKeyboardOpen) {
                                            keyboardController?.hide()
                                            delay(290.milliseconds)
                                        }
                                        when {
                                            isChannel -> showChannelProfile = true
                                            isGroup -> showGroupProfile = true
                                            else -> showProfile = true
                                        }
                                    }
                                },
                                callsEnabled = callsEnabled,
                                // read with read receipts off: the sender is told on reply, or from here
                                receiptsPending = (pendingReceipts[chatJid] ?: 0) > 0,
                                receiptsSending = chatJid in sendingReceipts,
                                onSendReceipts = viewModel::sendReadReceipts,
                                onVoiceCall = {
                                    startCall(chatJid, contactName, avatarPath, false)
                                },
                                onVideoCall = {
                                    startCall(chatJid, contactName, avatarPath, true)
                                },
                                onMediaVisibilityClick = {
                                    keyboardController?.hide()
                                    showMediaVisibility = true
                                },
                                onWallpaperClick = {
                                    keyboardController?.hide()
                                    showWallpaperSheet = true
                                },
                                searchOpen = searchOpen,
                                searchQuery = searchQuery,
                                onSearchQueryChange = { searchQuery = it },
                                onSearchClick = { searchOpen = true },
                                onCloseSearch = {
                                    searchOpen = false
                                    searchQuery = ""
                                }
                            )
                        }
                    }
                    // same path as tapping a quote: clears a hiding search, pages back if needed, flashes the row
                    PinnedBanner(pinned) { p -> jumpToQuoted(p.messageId) }
                }
            },
            bottomBar = {
                if (!isChannel || canPost) {
                    if (blocked) {
                        BlockedBar(shownName) {
                            coroutineScope.launch {
                                if (viewModel.setBlocked(chatJid, false)) blocked = false
                                else Toast.makeText(context, resources.getString(R.string.ui_couldn_t_unblock), Toast.LENGTH_SHORT)
                                    .show()
                            }
                        }
                    } else if (isGroup && groupInfo?.removed == true) {
                        Notice(stringResource(R.string.ui_not_in_group))
                    } else if (isGroup && groupInfo?.canSend == false) {
                        Notice(stringResource(R.string.ui_only_admins_can_send))
                    } else {
                        MessageInput(
                            allowViewOnce = !isChannel,
                            linkPreview = draftPreview,
                            onDismissLinkPreview = viewModel::dismissDraftPreview,
                            draft = if (editing != null) viewModel.editDraft else viewModel.draft,
                            editing = editing,
                            onCancelEdit = viewModel::cancelEdit,
                            onSubmitEdit = viewModel::submitEdit,
                            favoriteStickers = favoriteStickers,
                            failedStickerIds = failedStickerIds,
                            goneStickerIds = goneStickerIds,
                            soundStickerIds = soundStickerIds.toSet(),
                            panelSound = panelSound,
                            onPanelStickerSound = viewModel::playPanelStickerSound,
                            onCancelStickerSound = viewModel::cancelPendingStickerSound,
                            recentStickers = recentStickers,
                            receivedStickers = receivedStickers,
                            onStickerSend = viewModel::sendSticker,
                            onStickerRemove = viewModel::removePanelSticker,
                            onStickerFavorite = viewModel::toggleFavoriteSticker,
                            onStickerDownload = viewModel::downloadSticker,
                            onStickerEdit = { sticker -> editSticker { viewModel.panelStickerToEdit(sticker) } },
                            replyingTo = replyingTo,
                            onDismissReply = { viewModel.setReplyingTo(null) },
                            mentionCandidates = if (isGroup && groupInfo?.removed != true) groupInfo?.members.orEmpty() else emptyList(),
                            onMention = viewModel::addMention,
                            isRecording = recording,
                            recordSeconds = recordSeconds,
                            onVoiceStart = { startVoice() },
                            onVoiceCancel = { viewModel.finishRecording(send = false) },
                            onVoiceSend = { viewModel.finishRecording(send = true, viewOnce = it) },
                            onAttachClick = {
                                coroutineScope.launch {
                                    if (isKeyboardOpen) {
                                        keyboardController?.hide()
                                        delay(290.milliseconds)
                                    }
                                    showMediaSheet = true
                                }
                            },
                            onTyping = { text ->
                                if (editing == null) viewModel.onUserTyping(text)
                            },
                            onSend = { text, viewOnce ->
                                viewModel.send(text, viewOnce)
                                viewModel.onUserTyping("")
                                coroutineScope.launch { listState.animateScrollToItem(0) }
                            }
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.padding(padding)) {
              CompositionLocalProvider(LocalMentionNames provides mentionNames) {
                MessageList(
                    messages = visibleMessages,
                    observePlayedCount = viewModel::observePlayedCount,
                    showPlayedByMe = viewModel.showPlayedByMe.collectAsStateWithLifecycle().value,
                    listState = listState,
                    onReplySwipe = viewModel::setReplyingTo,
                    showSenderNames = isGroup,
                    channelPosts = isChannel,
                    onLoadMore = viewModel::loadMore,
                    olderHistory = if (isChannel) OlderHistory.IDLE else olderHistory,
                    onRetryOlder = { viewModel.requestOlderFromPhone(retry = true) },
                    onReactionsClick = { reactionsFor = it },
                    selected = selected,
                    onLongPress = { if (!isChannel || canPost) viewModel.startSelect(it.messageId) },
                    onToggle = { viewModel.toggleSelect(it.messageId) },
                    onQuoteClick = jumpToQuoted,
                    highlightedId = flashId,
                    onMediaVisible = viewModel::onMediaVisible,
                    onStickerSound = { viewModel.playStickerSound(it) },
                    onMediaClick = { msg ->
                        val media = msg.media
                        when {
                            msg.isMine && msg.status == MessageStatus.SENDING -> viewModel.cancelSend(msg)
                            msg.status == MessageStatus.FAILED -> viewModel.retrySend(msg)
                            msg.viewOnceOpenable && openingViewOnce == null ->
                                viewModel.openViewOnceViewer(msg)
                            media == null -> Unit
                            media.type == MediaType.VOICE || media.type == MediaType.AUDIO -> viewModel.toggleVoice(msg)
                            media.type == MediaType.STICKER -> {
                                // downloadMedia cancels a download that is already running
                                if (!media.isDownloaded && msg.downloadProgress == null) viewModel.downloadMedia(msg)
                                stickerDetailsFor = msg
                                if (media.hasSound) viewModel.playStickerSound(msg, autoplay = true)
                            }
                            media.isDownloaded -> onOpenMedia(media.type, media.urlOrPath)
                            else -> viewModel.downloadMedia(msg)
                        }
                    },
                    modifier = Modifier
                )
              }
                ScrollToBottomButton(listState)
                // one message held: offer quick reactions above the list
                val reactable = selectedMsgs.singleOrNull()?.takeIf {
                    !isChannel && !blocked && !it.isDeleted && !it.isSystem && !it.viewOnce &&
                        !it.messageId.startsWith("local_") && !(isGroup && (groupInfo?.canSend == false || groupInfo?.removed == true))
                }
                // kept after deselecting, so the bar leaves from where it was
                var lastReactable by remember { mutableStateOf(reactable) }
                if (reactable != null) lastReactable = reactable
                val barMessage = reactable ?: lastReactable
                androidx.compose.animation.AnimatedVisibility(
                    visible = reactable != null,
                    enter = androidx.compose.animation.scaleIn(com.whatsgo2.app.ui.theme.spatialFast(), initialScale = 0.8f) +
                        androidx.compose.animation.fadeIn(com.whatsgo2.app.ui.theme.effectsDefault()),
                    exit = androidx.compose.animation.scaleOut(com.whatsgo2.app.ui.theme.effectsFast(), targetScale = 0.8f) +
                        androidx.compose.animation.fadeOut(com.whatsgo2.app.ui.theme.effectsFast()),
                    modifier = Modifier.besideMessage(listState, { barMessage?.messageId }, barMessage?.isMine == true)
                ) {
                    barMessage?.let { msg ->
                        QuickReactionBar(
                            current = msg.reactions.firstOrNull { it.mine }?.emoji,
                            onReact = { viewModel.react(msg, it) },
                            onMore = { pickingReactionFor = msg; viewModel.clearSelection() }
                        )
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = reactable != null,
                    enter = androidx.compose.animation.scaleIn(com.whatsgo2.app.ui.theme.spatialFast(), initialScale = 0.6f) +
                        androidx.compose.animation.fadeIn(com.whatsgo2.app.ui.theme.effectsDefault()),
                    exit = androidx.compose.animation.scaleOut(com.whatsgo2.app.ui.theme.effectsFast(), targetScale = 0.6f) +
                        androidx.compose.animation.fadeOut(com.whatsgo2.app.ui.theme.effectsFast()),
                    modifier = Modifier.acrossFromMessage(listState, { barMessage?.messageId }, barMessage?.isMine == true)
                ) {
                    barMessage?.let { msg ->
                        StickerReactionButton(onClick = { pickingStickerFor = msg; viewModel.clearSelection() })
                    }
                }
            }
        }

        val channelLoading by viewModel.channelLoading.collectAsStateWithLifecycle()
        if (isChannel && messages.isEmpty() && channelLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        if (showMediaSheet) {
            MediaPickerSheet(
                onDismiss = { showMediaSheet = false },
                offerPoll = !isChannel,
                onOptionSelected = { option ->
                    showMediaSheet = false
                    when (option) {
                        MediaOption.CAMERA -> {
                            viewModel.voicePlayer.pause()
                            cameraOpen = true
                        }
                        MediaOption.GALLERY -> attachmentLibrary = AttachmentLibrary.GALLERY
                        MediaOption.AUDIO -> attachmentLibrary = AttachmentLibrary.AUDIO
                        MediaOption.STICKER -> stickerSourceLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                        MediaOption.DOCUMENT -> documentLauncher.launch(arrayOf("*/*"))
                        MediaOption.POLL -> showPollSheet = true
                        else -> Unit
                    }
                }
            )
        }

        if (isVisible) attachmentLibrary?.let { library ->
            AttachmentLibrarySheet(
                library = library,
                onDismiss = { attachmentLibrary = null },
                onOpenSystemPicker = {
                    attachmentLibrary = null
                    when (library) {
                        AttachmentLibrary.GALLERY -> galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                        AttachmentLibrary.AUDIO -> audioLauncher.launch(arrayOf("audio/*"))
                    }
                },
                onConfirm = { uris ->
                    when (library) {
                        AttachmentLibrary.GALLERY -> editingAttachments = uris.map(Uri::toString)
                        AttachmentLibrary.AUDIO -> {
                            attachmentLibrary = null
                            viewModel.importAudio(uris.single())
                        }
                    }
                }
            )
        }

        if (isVisible && gallerySelection.isNotEmpty()) {
            GallerySelectionSheet(
                items = gallerySelection,
                onDismiss = { gallerySelection = arrayListOf() },
                onSend = { uris -> editingAttachments = uris.map(Uri::toString) }
            )
        }

        if (isVisible && cameraOpen) {
            CameraCapture(
                onDismiss = { cameraOpen = false },
                onCaptured = { file ->
                    cameraOpen = false
                    cameraCapture = file.absolutePath
                    editingAttachments = listOf(Uri.fromFile(file).toString())
                }
            )
        }

        if (isVisible && editingAttachments.isNotEmpty()) {
            AttachmentEditor(
                allowViewOnce = !isChannel,
                state = viewModel.attachmentEditorState(editingAttachments),
                onDismiss = {
                    viewModel.clearAttachmentEditor()
                    editingAttachments = emptyList()
                    // closing the editor on something just taken goes back to the camera to retake it
                    cameraCapture?.let {
                        File(it).delete()
                        cameraCapture = null
                        cameraOpen = true
                    }
                },
                onSend = { prepared ->
                    viewModel.sendPreparedAttachments(prepared)
                    // what is sent is the editor's own copy
                    cameraCapture?.let { File(it).delete() }
                    cameraCapture = null
                    viewModel.clearAttachmentEditor()
                    editingAttachments = emptyList()
                    attachmentLibrary = null
                    gallerySelection = arrayListOf()
                }
            )
        }

        if (isVisible) {
            openingViewOnce?.let { opening ->
                val current = messages.firstOrNull { it.messageId == opening.messageId } ?: opening
                val media = current.viewOnceKind != ViewOnceKind.TEXT
                val progress = current.downloadProgress
                val progressLabel = when {
                    current.viewOnceUnavailable -> R.string.attachment_view_once_retrieving
                    media -> R.string.attachment_view_once_downloading
                    else -> R.string.attachment_loading_preview
                }
                // a saved message opens at once: only a real wait shows the dialog
                var waited by remember(opening.messageId) { mutableStateOf(false) }
                LaunchedEffect(opening.messageId) {
                    kotlinx.coroutines.delay(250)
                    waited = true
                }
                if (waited) AlertDialog(
                    onDismissRequest = ::cancelViewOnceOpen,
                    text = {
                        AttachmentProcessingProgress(
                            stringResource(progressLabel),
                            progress?.takeIf { it > 0 }?.div(100f)
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = ::cancelViewOnceOpen) {
                            Text(stringResource(if (media) R.string.ui_cancel_download else R.string.ui_cancel))
                        }
                    }
                )
            }
            activeViewOnce?.let {
                ViewOnceViewer(it, audioName = viewModel::viewOnceAudioName) { viewModel.closeViewOnce() }
            }
        }

        if (showMediaVisibility) {
            val visibleForAll by viewModel.mediaVisibleForAll.collectAsStateWithLifecycle(false)
            val forChat by remember(chatJid) { viewModel.chatMediaVisibility(chatJid) }.collectAsStateWithLifecycle("")
            MediaVisibilityDialog(
                visibleForAll = visibleForAll,
                selected = forChat,
                onSelect = { choice ->
                    val save = {
                        viewModel.setChatMediaVisibility(chatJid, choice)
                        showMediaVisibility = false
                    }
                    if (choice == MEDIA_VISIBILITY_ON) withGalleryAccess(save) else save()
                },
                onDismiss = { showMediaVisibility = false }
            )
        }

        if (showWallpaperSheet) {
            ChatWallpaperSheet(
                chatJid = chatJid,
                wallpaper = ownWallpaper,
                onWallpaperChange = { themeViewModel.setChatWallpaper(chatJid, it) },
                onDimChange = { themeViewModel.setChatWallpaperDim(chatJid, it) },
                onDismiss = { showWallpaperSheet = false }
            )
        }

        if (showProfile) {
            val fetchAbout: suspend () -> String = remember(chatJid, viewModel) {
                { viewModel.getContactAbout(chatJid) }
            }
            ChatProfileSheet(
                profile = profile,
                ephemeralSeconds = ephemeral,
                isBlocked = blocked,
                onSetDisappearing = { secs ->
                    coroutineScope.launch {
                        if (viewModel.setDisappearing(chatJid, secs)) {
                            ephemeral = secs
                            Toast.makeText(context, resources.getString(R.string.ui_disappearing_messages_x, timerLabel(resources, secs)), Toast.LENGTH_SHORT).show()
                        } else Toast.makeText(context, resources.getString(R.string.ui_couldn_t_update_timer), Toast.LENGTH_SHORT).show()
                    }
                },
                onSetBlocked = { b ->
                    coroutineScope.launch {
                        if (viewModel.setBlocked(chatJid, b)) {
                            blocked = b
                            Toast.makeText(context, resources.getString(if (b) R.string.ui_blocked_2 else R.string.ui_unblocked), Toast.LENGTH_SHORT).show()
                        } else Toast.makeText(context, resources.getString(R.string.ui_couldn_t_update_block), Toast.LENGTH_SHORT).show()
                    }
                },
                onOpenPhoto = { showPhoto = true },
                onDismiss = { showProfile = false },
                fetchAbout = fetchAbout
            )
        }

        if (showPhoto) {
            PhotoViewerDialog(onDismiss = { showPhoto = false }) {
                PersonPhotoContent(chatJid, shownName, avatarPath, onDismiss = { showPhoto = false })
            }
        }

        if (showChannelProfile) {
            ChannelProfileSheet(
                name = shownName,
                avatarPath = avatarPath,
                channel = channel,
                onSetMuted = { muted ->
                    coroutineScope.launch {
                        if (!viewModel.setChannelMuted(chatJid, muted)) {
                            Toast.makeText(context, resources.getString(R.string.channel_mute_failed), Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onLeave = { delete ->
                    coroutineScope.launch {
                        val done = if (delete) viewModel.deleteChannel(chatJid) else viewModel.unfollowChannel(chatJid)
                        if (done) {
                            showChannelProfile = false
                            onBack()
                        } else Toast.makeText(
                            context,
                            resources.getString(if (delete) R.string.channel_delete_failed else R.string.channel_unfollow_failed),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                onDismiss = { showChannelProfile = false }
            )
        }

        PredictiveBackLayer(visible = showGroupProfile, onBack = { showGroupProfile = false }) {
            GroupInfoScreen(
                jid = chatJid,
                fallbackName = shownName,
                fallbackAvatar = avatarPath,
                onBack = { showGroupProfile = false },
                onOpenChat = onOpenChat?.let { open ->
                    { member -> showGroupProfile = false; open(member.id, member.name, member.avatarPath) }
                }
            )
        }

        val mentionSheet by viewModel.mentionSheet.collectAsStateWithLifecycle()
        mentionSheet?.let { who ->
            // no "Message" for yourself, someone whose number isn't known, or the chat you're in
            val canMessage = !who.isMe && who.phone != null && who.jid != chatJid
            MentionSheet(
                state = who,
                onDismiss = viewModel::closeMention,
                onMessage = onOpenChat?.takeIf { canMessage }?.let { open ->
                    { viewModel.closeMention(); open(who.jid, who.name, who.avatarPath) }
                },
                onViewProfile = if (who.isMe) null else ({
                    viewModel.closeMention()
                    profileOf = Triple(who.jid, who.name, who.avatarPath)
                })
            )
        }
        // the same contact page the chat list opens, over this chat
        val profileChat = profileOf?.let { (jid, name, avatar) -> ChatItem(id = jid, name = name, lastMessage = "", avatarPath = avatar) }
        var profilePhoto by remember { mutableStateOf<ChatItem?>(null) }
        ProfileInfoLayer(
            chat = profileChat,
            onDismiss = { profileOf = null },
            onOpenPhoto = { profilePhoto = it },
            onMessage = { person ->
                profileOf = null
                if (person.id != chatJid) onOpenChat?.invoke(person.id, person.name, person.avatarPath)
            }
        )
        ProfilePhotoViewer(chat = profilePhoto, onDismiss = { profilePhoto = null })
        val inviteSheet by viewModel.inviteSheet.collectAsStateWithLifecycle()
        inviteSheet?.let { state ->
            GroupInviteSheet(
                state = state,
                onDismiss = viewModel::closeInvite,
                onRetry = { viewModel.showInvite(state.code) },
                onJoin = viewModel::joinInvite,
                onOpen = { invite ->
                    viewModel.closeInvite()
                    if (invite.jid != chatJid) onOpenChat?.invoke(invite.jid, invite.name, null)
                }
            )
        }

        if (showDeleteDialog) {
            val nowSec = System.currentTimeMillis() / 1000
            val canEveryone = selectedMsgs.isNotEmpty() && selectedMsgs.all { m ->
                !m.isDeleted && !m.messageId.startsWith("local_") && when {
                    isChannel -> canPost && m.isMine && nowSec - m.timestamp <= CHANNEL_POST_WINDOW_SEC
                    m.isMine -> nowSec - m.timestamp <= DELETE_WINDOW_SEC
                    else -> isGroup && selfIsAdmin
                }
            }
            DeleteMessagesDialog(
                count = selected.size,
                canForEveryone = canEveryone,
                onForMe = { showDeleteDialog = false; viewModel.deleteForMe(selected) },
                onForEveryone = { showDeleteDialog = false; viewModel.deleteForEveryone(selectedMsgs) },
                onDismiss = { showDeleteDialog = false }
            )
        }

        if (showPinDialog) {
            PinDurationDialog(
                onPin = { secs ->
                    showPinDialog = false
                    selectedMsgs.singleOrNull()?.let { viewModel.pin(it, secs) }
                },
                onDismiss = { showPinDialog = false }
            )
        }

        if (showForwardSheet) {
            val listVm: ChatListViewModel = appViewModel()
            val allChats by listVm.chats.collectAsStateWithLifecycle()
            ForwardSheet(
                chats = allChats,
                count = selected.size,
                onDismiss = { showForwardSheet = false },
                onSend = { targets ->
                    showForwardSheet = false
                    viewModel.forward(selected, targets)
                }
            )
        }

        stickerDetailsFor?.let { selectedSticker ->
            val live = messages.firstOrNull { it.messageId == selectedSticker.messageId } ?: selectedSticker
            StickerMessageSheet(live, favoriteStickers, onDismiss = { stickerDetailsFor = null },
                onFavorite = { viewModel.toggleMessageSticker(live) },
                onEdit = { editSticker { viewModel.messageStickerToEdit(live) } },
                onPlaySound = { viewModel.playStickerSound(live) },
                onClose = viewModel::cancelPendingStickerSound)
        }

        pickingStickerFor?.let { msg ->
            StickerReactionSheet(
                stickers = remember(favoriteStickers, recentStickers, receivedStickers) {
                    (favoriteStickers + recentStickers + receivedStickers).distinctBy { it.id }
                },
                soundStickerIds = soundStickerIds.toSet(),
                onDownload = viewModel::downloadSticker,
                onPick = { sticker -> pickingStickerFor = null; viewModel.reactWithSticker(msg, sticker) },
                onDismiss = { pickingStickerFor = null }
            )
        }

        pickingReactionFor?.let { msg ->
            ReactionPickerSheet(
                onPick = { emoji -> pickingReactionFor = null; viewModel.react(msg, emoji) },
                onDismiss = { pickingReactionFor = null }
            )
        }

        if (showPollSheet) CreatePollSheet(
            onDismiss = { showPollSheet = false },
            onSend = { question, options, multiple ->
                showPollSheet = false
                viewModel.sendPoll(question, options, multiple)
            }
        )

        pollVotesFor?.let { msg ->
            val live = messages.firstOrNull { it.messageId == msg.messageId } ?: msg
            PollVotesSheet(
                question = live.text,
                poll = live.poll ?: return@let,
                votes = remember(msg.messageId) { viewModel.pollVotesFor(msg.messageId) },
                onDismiss = { pollVotesFor = null }
            )
        }

        reactionsFor?.let { msg ->
            val live = messages.firstOrNull { it.messageId == msg.messageId } ?: msg
            ReactionsSheet(
                reactions = remember(msg.messageId) { viewModel.reactionsFor(msg.messageId) },
                onRemoveMine = { viewModel.removeReaction(live) },
                stickers = remember(msg.messageId) { viewModel.stickerReactionsFor(msg.messageId) },
                onRemoveSticker = { viewModel.removeStickerReaction(live, it) },
                onPlaySticker = viewModel::playReactionSound,
                onDismiss = { reactionsFor = null }
            )
        }

        historyFor?.let { m ->
            // the live message, so that an edit arriving now shows at once
            val live = messages.firstOrNull { it.messageId == m.messageId } ?: m
            val earlier by remember(m.messageId) { viewModel.observeEdits(m.messageId) }
                .collectAsStateWithLifecycle(initialValue = null)
            if (live.isDeleted) LaunchedEffect(Unit) { historyFor = null }
            else EditHistorySheet(current = live.text, earlier = earlier, onDismiss = { historyFor = null })
        }

        infoFor?.let { m ->
            val live = messages.firstOrNull { it.messageId == m.messageId } ?: m
            val rows by remember(m.messageId) { viewModel.observeInfo(m.messageId) }
                .collectAsStateWithLifecycle(initialValue = emptyList())
            MessageInfoSheet(message = live, isGroup = isGroup, rows = rows, onDismiss = { infoFor = null })
        }

        if (isVisible) stickerSource?.let { uri ->
            StickerMaker(
                state = viewModel.stickerMakerState(uri, editingStickerSound, editingSticker),
                savedTags = viewModel::stickerTags,
                onDismiss = {
                    viewModel.closeStickerMaker()
                    stickerSource = null
                },
                onSave = viewModel::saveCreatedSticker,
                onSend = { result, tags ->
                    // an edited sticker keeps someone else's details, which aren't yours to reuse
                    viewModel.sendCreatedSticker(result, tags, rememberTags = !editingSticker)
                    viewModel.closeStickerMaker()
                    stickerSource = null
                }
            )
        }

        if (isVisible && importingAudio) {
            AlertDialog(
                onDismissRequest = viewModel::cancelAudioImport,
                text = { AttachmentProcessingProgress(stringResource(R.string.attachment_preparing_audio), null) },
                confirmButton = {
                    TextButton(onClick = viewModel::cancelAudioImport) { Text(stringResource(R.string.ui_cancel)) }
                }
            )
        }

        if (isVisible) pendingDocument?.let { document ->
            DocumentAttachmentSheet(
                document = document,
                onDismiss = viewModel::dismissPendingDocument,
                onSend = viewModel::sendPendingDocument
            )
        }

        if (isVisible) pendingAudio?.let { pending ->
            AudioAttachmentSheet(
                allowViewOnce = !isChannel,
                pending = pending,
                onDismiss = viewModel::dismissPendingAudio,
                onVoice = viewModel::sendPendingAudioAsVoice,
                onCancelConversion = viewModel::cancelVoiceConversion,
                onFile = viewModel::sendPendingAudioAsFile
            )
        }
    }
    }
}

/** Shown instead of the composer in a group where only admins can send. */
@Composable
private fun Notice(text: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp)
        )
    }
}

/** Line heights of the chat top bar's two lines; together they fit beside the avatar. */
private val NAME_LINE = 22.sp
private val STATUS_LINE = 18.sp

@Composable
fun ConversationTopBar(
    profile: ChatProfile,
    chatJid: String,
    isGroup: Boolean,
    onBack: () -> Unit,
    onProfileClick: () -> Unit,
    onVoiceCall: () -> Unit = {},
    onVideoCall: () -> Unit = {},
    /** False while calls are turned off: the call entries leave the menu. */
    callsEnabled: Boolean = true,
    onWallpaperClick: () -> Unit = {},
    onMediaVisibilityClick: () -> Unit = {},
    onChatScreenSettings: () -> Unit = {},
    searchOpen: Boolean = false,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    onSearchClick: () -> Unit = {},
    onCloseSearch: () -> Unit = {},
    receiptsPending: Boolean = false,
    receiptsSending: Boolean = false,
    onSendReceipts: () -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme
    var moreExpanded by remember { mutableStateOf(false) }
    Surface(color = cs.surfaceContainer, tonalElevation = 2.dp, shadowElevation = 0.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back))
            }
            AnimatedContent(
                targetState = searchOpen,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    (fadeIn(effectsDefault()) +
                            slideInHorizontally(spatialDefault()) { width ->
                                if (targetState) width / 8 else -width / 8
                            }) togetherWith
                            (fadeOut(effectsFast()) +
                                    slideOutHorizontally(effectsDefault()) { width ->
                                        if (targetState) -width / 8 else width / 8
                                    })
                },
                label = "chat_topbar_search"
            ) { searching ->
                if (searching) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            placeholder = { Text(stringResource(com.whatsgo2.app.R.string.ui_search_messages)) },
                            leadingIcon = {
                                Icon(Icons.Filled.Search, contentDescription = null)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchQueryChange("") }) {
                                        Icon(Icons.Filled.Close, contentDescription = stringResource(com.whatsgo2.app.R.string.ui_clear_search))
                                    }
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = cs.surfaceContainerHighest,
                                unfocusedContainerColor = cs.surfaceContainerHighest,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            )
                        )
                        IconButton(onClick = onCloseSearch, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Close, stringResource(R.string.ui_close_search))
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.ui_contact_info), onClick = onProfileClick)
                                .padding(vertical = 8.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                Avatar(
                                    image = profile.avatarPath, size = 44.dp,
                                    fallback = if (isGroup) AvatarFallback.Group else AvatarFallback.Person,
                                    container = cs.secondaryContainer, content = cs.onSecondaryContainer
                                )
                                if (profile.isOnline) {
                                    PulsingOnlineIndicator(
                                        color = cs.tertiary,
                                        backgroundColor = cs.surfaceContainer,
                                        modifier = Modifier.align(Alignment.BottomEnd)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            var lastStatus by remember { mutableStateOf("") }
                            if (profile.statusText.isNotBlank()) lastStatus = profile.statusText

                            // room for both lines from the start, so the bar doesn't grow when the
                            // status or last seen line arrives
                            val twoLines = with(LocalDensity.current) { NAME_LINE.toDp() + STATUS_LINE.toDp() }
                            Column(
                                modifier = Modifier.heightIn(min = twoLines).animateContentSize(),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    profile.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    lineHeight = NAME_LINE,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                AnimatedVisibility(
                                    visible = profile.statusText.isNotBlank(),
                                    enter = fadeIn(effectsDefault()) + expandVertically(spatialDefault()),
                                    exit = fadeOut(effectsFast()) + shrinkVertically(spatialDefault())
                                ) {
                                    Text(
                                        lastStatus,
                                        fontSize = 13.sp,
                                        lineHeight = STATUS_LINE,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (profile.isOnline) cs.primary else cs.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        ReadReceiptAction(receiptsPending, receiptsSending, onSendReceipts)

                        Box {
                            IconButton(
                                onClick = { moreExpanded = true },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.MoreVert, stringResource(R.string.ui_more_options))
                            }
                            DropdownMenu(
                                expanded = moreExpanded,
                                onDismissRequest = { moreExpanded = false },
                                modifier = Modifier.width(240.dp),
                                offset = DpOffset(0.dp, 6.dp),
                                shape = RoundedCornerShape(28.dp),
                                containerColor = cs.surfaceContainerHigh,
                                tonalElevation = 3.dp,
                                shadowElevation = 2.dp
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.ui_search),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Search,
                                            contentDescription = stringResource(com.whatsgo2.app.R.string.ui_search_messages)
                                        )
                                    },
                                    onClick = {
                                        moreExpanded = false
                                        onSearchClick()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.ui_view_profile),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Person,
                                            contentDescription = stringResource(com.whatsgo2.app.R.string.ui_view_profile)
                                        )
                                    },
                                    onClick = {
                                        moreExpanded = false
                                        onProfileClick()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.ui_wallpaper),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Filled.Wallpaper, contentDescription = null) },
                                    onClick = {
                                        moreExpanded = false
                                        onWallpaperClick()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.ui_media_visibility),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = null) },
                                    onClick = {
                                        moreExpanded = false
                                        onMediaVisibilityClick()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.ui_chat_screen_settings),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                                    onClick = {
                                        moreExpanded = false
                                        onChatScreenSettings()
                                    }
                                )
                                if (callsEnabled && !isGroup && !chatJid.endsWith("@newsletter")) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        color = cs.outlineVariant.copy(alpha = 0.45f)
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.ui_voice_call), style = MaterialTheme.typography.labelLarge) },
                                        leadingIcon = { Icon(Icons.Filled.Call, contentDescription = null) },
                                        onClick = {
                                            moreExpanded = false
                                            onVoiceCall()
                                        })
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.ui_video_call), style = MaterialTheme.typography.labelLarge) },
                                        leadingIcon = { Icon(Icons.Filled.Videocam, contentDescription = null) },
                                        onClick = {
                                            moreExpanded = false
                                            onVideoCall()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PulsingOnlineIndicator(
    color: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )
    Box(
        modifier = modifier
            .size(14.dp)
            .clip(CircleShape)
            .background(backgroundColor)
            .padding(2.dp)
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(CircleShape)
                .background(color)
                .scale(scale)
        )
    }
}

/** The selected messages' words, oldest first, with mentions shown by name. */
private fun joinedText(messages: List<ChatMessage>, mentionNames: Map<String, String>): String =
    messages.sortedBy { it.timestamp }.mapNotNull { it.copyableText }
        .joinToString("\n") { withMentions(it, mentionNames, Color.Unspecified).text }

private fun copyMessages(context: Context, messages: List<ChatMessage>, mentionNames: Map<String, String>) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(
        ClipData.newPlainText(context.getString(R.string.ui_message), joinedText(messages, mentionNames))
    )
    // Android 13 and later confirm a copy themselves
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, R.string.ui_copied, Toast.LENGTH_SHORT).show()
    }
}

/** Places a button level with the held message, on the other side of the screen from it. */
private fun Modifier.acrossFromMessage(
    list: androidx.compose.foundation.lazy.LazyListState,
    messageId: () -> String?,
    mine: Boolean
): Modifier = layout { measurable, constraints ->
    val margin = 8.dp.roundToPx()
    // further in from the screen edge than the bar, nearer the message
    val side = 48.dp.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(constraints.maxWidth, constraints.maxHeight) {
        val info = list.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.key == messageId() }
        val lowest = (constraints.maxHeight - placeable.height - margin).coerceAtLeast(margin)
        val y = if (item == null) margin else {
            val top = info.viewportSize.height - (item.offset - info.viewportStartOffset + item.size)
            top + (item.size - placeable.height) / 2
        }
        val x = if (mine) side else constraints.maxWidth - placeable.width - side
        placeable.placeRelative(x.coerceAtLeast(0), y.coerceIn(margin, lowest))
    }
}

/**
 * Places the quick reactions just above the held message, on its side of the screen, or below it
 * when there is no room above. It follows the message as the list scrolls.
 */
private fun Modifier.besideMessage(
    list: androidx.compose.foundation.lazy.LazyListState,
    messageId: () -> String?,
    mine: Boolean
): Modifier = layout { measurable, constraints ->
    val margin = 8.dp.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(constraints.maxWidth, constraints.maxHeight) {
        val info = list.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.key == messageId() }
        val lowest = (constraints.maxHeight - placeable.height - margin).coerceAtLeast(margin)
        val y = if (item == null) margin else {
            // the list runs upwards: offsets are measured from its bottom edge
            val top = info.viewportSize.height - (item.offset - info.viewportStartOffset + item.size)
            val above = top - placeable.height
            if (above >= margin) above else (top + item.size).coerceAtMost(lowest).coerceAtLeast(margin)
        }
        val x = if (mine) constraints.maxWidth - placeable.width - margin else margin
        placeable.placeRelative(x.coerceAtLeast(0), y.coerceIn(margin, lowest))
    }
}

private const val GROUP_SUBTITLE_MEMBERS = 12
private const val GROUP_SUBTITLE_YOU_BELOW = 3
