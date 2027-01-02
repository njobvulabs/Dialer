package com.whatsgo2.app.ui.chat

import com.whatsgo2.app.core.StickerReactResult
import kotlinx.coroutines.NonCancellable
import com.whatsgo2.app.core.PendingReceipts
import com.whatsgo2.app.core.audioSaveName
import com.whatsgo2.app.data.media.PlaybackSource
import com.whatsgo2.app.data.media.generateVideoThumbnail
import com.whatsgo2.app.core.OPENED_BY_ME
import com.whatsgo2.app.core.mentionNumbers
import com.whatsgo2.app.core.Mentioned
import com.whatsgo2.app.core.chatMediaVisibilityKey
import com.whatsgo2.app.core.MEDIA_VISIBILITY_KEY
import com.whatsgo2.app.core.MediaSaver
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import com.whatsgo2.app.data.LinkPreviewFetcher
import com.whatsgo2.app.core.LINK_PREVIEWS_KEY
import com.whatsgo2.app.core.SYSTEM_MESSAGE_TYPE
import com.whatsgo2.app.ui.settings.AutoDownload
import com.whatsgo2.app.core.Quote
import com.whatsgo2.app.core.VIEW_ONCE_UNLIMITED_KEY
import com.whatsgo2.app.core.POLL_MESSAGE_TYPE
import com.whatsgo2.app.core.ViewOnceKind
import com.whatsgo2.app.core.nextPollSelection
import com.whatsgo2.app.core.tallyPoll
import kotlinx.coroutines.flow.getAndUpdate
import com.whatsgo2.app.core.copyDocumentToCache

import com.whatsgo2.app.data.media.convertAudioToOpus

import com.whatsgo2.app.data.media.generateWaveform
import com.whatsgo2.app.data.media.StickerTags

import com.whatsgo2.app.data.media.getAudioDuration







import android.net.Uri

import com.whatsgo2.app.R

import com.whatsgo2.app.data.media.VoicePlayer

import android.app.Application
import com.whatsgo2.app.ui.chat.models.reactionChips
import com.whatsgo2.app.ui.chat.models.stickerChips
import com.whatsgo2.app.core.ViewOnceContent
import com.whatsgo2.app.core.GroupSender
import com.whatsgo2.app.core.EDIT_HISTORY_KEY
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.text.input.clearText
import com.whatsgo2.app.core.canEditContent
import com.whatsgo2.app.core.editWindowSec
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.whatsgo2.app.core.LoginEvent
import com.whatsgo2.app.core.PhoneFormatter
import com.whatsgo2.app.core.ChatSession
import com.whatsgo2.app.core.VoiceRecorder
import com.whatsgo2.app.core.db.AppDatabase
import com.whatsgo2.app.core.db.MessageRow
import com.whatsgo2.app.core.db.StickerEntity
import com.whatsgo2.app.ui.chat.models.ChatMessage
import com.whatsgo2.app.ui.chat.models.MediaAttachment
import com.whatsgo2.app.ui.chat.models.MediaType
import com.whatsgo2.app.ui.chat.models.MessageStatus
import com.whatsgo2.app.ui.chat.models.ReplyKind
import com.whatsgo2.app.ui.chat.models.ReplyPreview
import com.whatsgo2.app.data.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.whatsgo2.app.ui.TimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import com.whatsgo2.app.core.GroupInfoData
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import com.whatsgo2.app.core.db.MessageDao
import com.whatsgo2.app.core.RevokeTarget

private const val TYPING_HEARTBEAT_MS = 3000L
private const val TYPING_IDLE_TIMEOUT_MS = 4000L
private const val PAGE_SIZE = 40
/** An existing sticker's file and, if it has one, its sound. */
internal data class StickerToEdit(val path: String, val soundPath: String?)

private const val STICKER_PACK_KEY = "sticker_pack_name"
private const val STICKER_AUTHOR_KEY = "sticker_pack_author"
private const val STICKER_EMOJIS_KEY = "sticker_emojis"
private const val MAX_JUMP_PAGES = 100   // 100 x 40 = up to 4000 messages back

private class Page(
    val limit: Int,
    val count: Int,
    val hasUnread: Boolean,
    val items: List<ChatMessage>
)

data class AudioFileData(
    val localPath: String,
    val fileName: String,
    val mimeType: String,
    val duration: Int
)

/** Fetching messages older than those on this device from the phone. */
enum class OlderHistory { IDLE, LOADING, NONE, FAILED }

private const val OLDER_TIMEOUT_MS = 30_000L

/** A picked document waiting for the user to add a caption and send it. */
class PendingDocument(val chatJid: String, val localPath: String, val fileName: String, val mimeType: String) {
    var caption by mutableStateOf("")
}

/** An imported audio file waiting for the user to send it as a voice note or as a file. */
data class PendingAudio(val file: AudioFileData, val converting: Boolean = false, val progress: Float? = null)

private const val PREVIEW_DELAY_MS = 700L

class ConversationViewModel(
    app: Application,
    private val db: AppDatabase,
    private val session: ChatSession,
    private val settingsRepo: SettingsRepository,
    val voicePlayer: VoicePlayer
) : AndroidViewModel(app) {
    private fun str(id: Int, vararg args: Any): String = getApplication<Application>().getString(id, *args)
    val draft = TextFieldState()

    private val dismissedPreview = MutableStateFlow<String?>(null)

    /** The preview of the first web link in [draft], once fetched. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val draftPreview: StateFlow<LinkPreview?> = combine(
        settingsRepo.observeBoolean(LINK_PREVIEWS_KEY, true),
        snapshotFlow { draft.text.toString() }.map(::firstWebLink).distinctUntilChanged(),
        dismissedPreview
    ) { enabled, link, dismissed -> link?.takeIf { enabled && it.first != dismissed } }
        .distinctUntilChanged()
        .transformLatest { link ->
            emit(null)
            if (link == null) return@transformLatest
            delay(PREVIEW_DELAY_MS) // the address may still be being typed
            val (written, url) = link
            LinkPreviewFetcher.fetch(url)?.let { emit(LinkPreview(written, it.title, it.description, it.thumbnail)) }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The first web link in [text], as written and as the address to fetch. */
    private fun firstWebLink(text: String): Pair<String, String>? =
        findLinks(text).firstOrNull { it.url.startsWith("http") }?.let { text.substring(it.start, it.end) to it.url }

    fun dismissDraftPreview() { dismissedPreview.value = draftPreview.value?.url }

    /** The message being replied to. Whatever is sent next (text, media, voice, sticker) quotes it. */
    private val _replyingTo = MutableStateFlow<ChatMessage?>(null)
    val replyingTo: StateFlow<ChatMessage?> = _replyingTo.asStateFlow()
    fun setReplyingTo(message: ChatMessage?) {
        // until it is sent a message has only a temporary id, which a reply can't point to
        if (message?.messageId?.startsWith("local_") == true) {
            _toasts.tryEmit(str(R.string.ui_reply_after_sending))
            return
        }
        if (message != null) cancelEdit()
        _replyingTo.value = message
    }

    /** The sent message being changed. While set, the composer edits [editDraft]. */
    private val _editing = MutableStateFlow<ChatMessage?>(null)
    val editing: StateFlow<ChatMessage?> = _editing.asStateFlow()
    /** Separate from [draft] so that editing leaves an unsent message as it was. */
    val editDraft = TextFieldState()
    private var editingChat = ""

    fun startEdit(message: ChatMessage) {
        _replyingTo.value = null
        editingChat = currentChatJid
        editDraft.setTextAndPlaceCursorAtEnd(message.text)
        _editing.value = message
        clearSelection()
    }

    fun cancelEdit() {
        _editing.value = null
        editDraft.clearText()
    }

    fun submitEdit() {
        val target = _editing.value ?: return
        val text = editDraft.text.toString().trim()
        if (text.isEmpty()) return
        cancelEdit()
        if (text == target.text) return
        if (System.currentTimeMillis() / 1000 - target.timestamp > editWindowSec(editingChat)) {
            _toasts.tryEmit(str(R.string.ui_edit_too_late))
            return
        }
        val chatJid = editingChat
        viewModelScope.launch {
            if (!session.editMessage(target.messageId, text)) {
                _toasts.tryEmit(str(R.string.ui_couldn_t_edit_message))
                // put the new words back so they can be sent again
                if (currentChatJid == chatJid && _editing.value == null) {
                    startEdit(target)
                    editDraft.setTextAndPlaceCursorAtEnd(text)
                }
            }
        }
    }

    /** Takes the pending reply (if any) for the message being sent now and clears the reply bar. */
    private fun takeQuote(): Quote? = _replyingTo.getAndUpdate { null }?.let {
        Quote(id = it.messageId, senderJid = it.senderJid, text = it.text)
    }
    private var draftObserver: Job? = null
    private var observedDraft = ""
    private val pendingDrafts = mutableMapOf<String, String>()
    private val draftSaves = mutableMapOf<String, Job>()

    private fun saveDraft(chatJid: String, value: String) {
        pendingDrafts[chatJid] = value
        draftSaves.remove(chatJid)?.cancel()
        draftSaves[chatJid] = viewModelScope.launch {
            delay(300)
            settingsRepo.setString("draft:$chatJid", value)
            pendingDrafts.remove(chatJid)
            draftSaves.remove(chatJid)
        }
    }

    private fun stopObservingDraft(chatJid: String) {
        val value = draft.text.toString()
        if (draftObserver != null && chatJid.isNotEmpty() && value != observedDraft) saveDraft(chatJid, value)
        draftObserver?.cancel()
        draftObserver = null
    }

    private fun observeDraft(chatJid: String) {
        val pending = pendingDrafts[chatJid]
        observedDraft = pending.orEmpty()
        draft.setTextAndPlaceCursorAtEnd(observedDraft)
        draftObserver = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            var edited = false
            if (pending == null) launch {
                val saved = settingsRepo.getString("draft:$chatJid")
                if (currentChatJid == chatJid && !edited && draft.text.isEmpty()) {
                    observedDraft = saved
                    draft.setTextAndPlaceCursorAtEnd(saved)
                }
            }
            snapshotFlow { draft.text.toString() }.drop(1).collect { value ->
                if (value != observedDraft) {
                    edited = true
                    observedDraft = value
                    saveDraft(chatJid, value)
                }
            }
        }
    }
    private val stickerDao = db.stickerDao()
    private val recorder = VoiceRecorder(app)

    /** Whether a voice note you played shows it. Off with played receipts: nothing about plays shows then. */
    val showPlayedByMe: StateFlow<Boolean> = settingsRepo.observeBoolean(com.whatsgo2.app.core.PLAYED_RECEIPTS_KEY, true)
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun observePlayedCount(messageId: String) = db.receiptDao().observePlayedCount(messageId)

    fun observeContact(jid: String) = db.contactDao().observeByJid(jid)
    fun observeChannel(jid: String) = db.channelDao().observeByJid(jid)
    fun ephemeralSeconds(jid: String) = session.ephemeralSeconds(jid)
    suspend fun isBlocked(jid: String) = session.isBlocked(jid)
    suspend fun setBlocked(jid: String, blocked: Boolean) = session.setBlocked(jid, blocked)
    suspend fun setDisappearing(jid: String, seconds: Long) = session.setDisappearing(jid, seconds)
    suspend fun getContactAbout(jid: String) = session.getContactAbout(jid)
    suspend fun refreshChannelInfo(jid: String) = session.refreshChannelInfo(jid)
    suspend fun setChannelMuted(jid: String, muted: Boolean) = session.setChannelMuted(jid, muted).isSuccess
    suspend fun unfollowChannel(jid: String) = session.unfollowChannel(jid).isSuccess
    suspend fun deleteChannel(jid: String) = session.deleteChannel(jid).isSuccess
    fun requestAvatarRefresh(jid: String) = session.requestAvatarRefresh(jid)

    @Volatile private var currentChatJid: String = ""
    /**
     * The chat that was open when [close] last ran. Opening a photo or video tears the chat screen down
     * and builds it again on the way back, so this tells [open] it is the same chat coming back and that
     * the loaded messages should stay: clearing them empties the list and throws away its scroll position.
     */
    private var lastClosedJid: String = ""
    @Volatile private var chatVisible = false
    private val readMutex = Mutex()
    private var collectJob: Job? = null
    private var groupInfoJob: Job? = null

    private val _isGroup = MutableStateFlow(false)
    val isGroup: StateFlow<Boolean> = _isGroup.asStateFlow()
    private val _groupInfo = MutableStateFlow<GroupInfoData?>(null)
    val groupInfo: StateFlow<GroupInfoData?> = _groupInfo.asStateFlow()
    val channelLoading: StateFlow<Boolean> = session.channelLoading

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> =
        combine(_messages, session.uploadProgress, session.downloadProgress) { list, up, down ->
            if (up.isEmpty() && down.isEmpty()) list
            else list.map { m ->
                val u = up[m.messageId]
                val d = down[m.messageId]
                if (u == null && d == null) m else m.copy(sendProgress = u ?: m.sendProgress, downloadProgress = d)
            }
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // ---- selection ----
    private val _selected = MutableStateFlow<Set<String>>(emptySet())
    val selected: StateFlow<Set<String>> = _selected.asStateFlow()
    fun startSelect(id: String) { _selected.value = setOf(id) }
    fun toggleSelect(id: String) { _selected.update { if (id in it) it - id else it + id } }
    fun clearSelection() { _selected.value = emptySet() }

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    // ---- mentions and group invites ----
    private val resolvedMentions = MutableStateFlow<Map<String, Mentioned>>(emptyMap())

    /** What to show after "@" for each number mentioned in this chat. */
    val mentionNames: StateFlow<Map<String, String>> =
        combine(_groupInfo, resolvedMentions) { group, resolved ->
            val me = session.ownMentionName()
            val members = group?.members.orEmpty().associate { member ->
                member.jid.substringBefore("@").substringBefore(":") to
                    (if (member.isMe) me else member.name.ifBlank { member.jid.substringBefore("@") })
            }
            // a mention nobody could name doesn't replace what the member list knows
            members + resolved.filter { (number, who) -> who.known || number !in members }
                .mapValues { (_, who) -> if (who.isMe) me else who.name }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private suspend fun resolveMentions(list: List<ChatMessage>) {
        val known = resolvedMentions.value
        val missing = list.asSequence()
            .flatMap { mentionNumbers(it.text) + mentionNumbers(it.replyTo?.text.orEmpty()) }
            .filter { it !in known }.distinct().toList()
        if (missing.isEmpty()) return
        val found = missing.associateWith { session.mentioned(it, currentChatJid) }
        resolvedMentions.update { it + found }
    }

    private val _mentionSheet = MutableStateFlow<MentionSheetState?>(null)
    val mentionSheet: StateFlow<MentionSheetState?> = _mentionSheet.asStateFlow()
    private var mentionJob: Job? = null

    fun showMention(number: String) = showPerson { session.mentioned(number, currentChatJid) }

    /** The same card as a tapped mention, for the name above a group message. */
    fun showSender(jid: String) = showPerson { session.member(jid, currentChatJid) }

    private fun showPerson(find: suspend () -> Mentioned) {
        mentionJob?.cancel()
        mentionJob = viewModelScope.launch {
            val who = find()
            val member = _groupInfo.value?.members?.firstOrNull { it.jid == who.jid }
            val phone = who.jid.takeIf { it.endsWith("@s.whatsapp.net") }
                ?.let { PhoneFormatter.format(getApplication(), it) }
            val sheet = MentionSheetState(
                jid = who.jid, name = who.name, phone = phone, avatarPath = session.contactAvatar(who.jid),
                about = "", isMe = who.isMe, isAdmin = member?.isAdmin == true
            )
            _mentionSheet.value = sheet
            session.requestAvatarRefresh(who.jid)
            // the rest arrives from the server, and fills in the open sheet
            val about = runCatching { session.getContactAbout(who.jid) }.getOrDefault("")
            _mentionSheet.update { open ->
                if (open?.jid != who.jid) open
                else open.copy(about = about, avatarPath = session.contactAvatar(who.jid) ?: open.avatarPath)
            }
        }
    }

    fun closeMention() {
        mentionJob?.cancel()
        _mentionSheet.value = null
    }

    private val _inviteSheet = MutableStateFlow<InviteSheetState?>(null)
    val inviteSheet: StateFlow<InviteSheetState?> = _inviteSheet.asStateFlow()
    private var inviteJob: Job? = null

    fun showInvite(code: String) {
        inviteJob?.cancel()
        _inviteSheet.value = InviteSheetState(code)
        inviteJob = viewModelScope.launch {
            val result = session.groupInvite(code)
            _inviteSheet.value = result.fold(
                { InviteSheetState(code, invite = it) },
                {
                    val dead = it.message?.contains("E_INVITE_INVALID") == true
                    InviteSheetState(code, error = if (dead) R.string.invite_invalid else R.string.invite_load_failed)
                }
            )
        }
    }

    fun joinInvite() {
        val open = _inviteSheet.value ?: return
        val invite = open.invite ?: return
        if (open.joining) return
        _inviteSheet.value = open.copy(joining = true, error = null)
        inviteJob = viewModelScope.launch {
            val joined = session.joinGroupInvite(invite).isSuccess
            _inviteSheet.update { current ->
                when {
                    current?.code != invite.code -> current
                    !joined -> current.copy(joining = false, error = R.string.invite_join_failed)
                    invite.approval -> current.copy(joining = false, requested = true)
                    else -> current.copy(joining = false, invite = invite.copy(joined = true))
                }
            }
        }
    }

    fun closeInvite() {
        inviteJob?.cancel()
        _inviteSheet.value = null
    }

    // ---- edit history ----
    val editHistoryEnabled: StateFlow<Boolean> = settingsRepo.observeBoolean(EDIT_HISTORY_KEY, false)
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun observeEdits(messageId: String) = db.editHistoryDao().observe(messageId)

    suspend fun statusById(id: String) = session.statusById(id)

    // ---- authors of group messages ----
    private val _senders = MutableStateFlow<Map<String, GroupSender>>(emptyMap())
    /** By sender address, for the names above group messages. */
    val senders: StateFlow<Map<String, GroupSender>> = _senders.asStateFlow()
    /** The name each author had when looked up: a changed one, such as a newly saved contact, is looked up again. */
    private val lookedUpSenders = ConcurrentHashMap<String, String>()

    private suspend fun resolveSenders(messages: List<ChatMessage>) {
        if (!currentChatJid.endsWith("@g.us")) return
        val changed = messages.filter { !it.isMine && !it.isSystem && lookedUpSenders[it.senderJid] != it.senderName }
            .distinctBy { it.senderJid }
        if (changed.isEmpty()) return
        val found = changed.mapNotNull { m ->
            session.groupSender(m.senderJid)?.let {
                lookedUpSenders[m.senderJid] = m.senderName
                m.senderJid to it
            }
        }
        if (found.isNotEmpty()) _senders.update { it + found }
    }

    // after the properties above, which resolving uses
    init {
        viewModelScope.launch(Dispatchers.IO) { _messages.collect { resolveMentions(it) } }
        viewModelScope.launch(Dispatchers.IO) { _messages.collect { resolveSenders(it) } }
    }

    val selfIsAdmin: StateFlow<Boolean> = _groupInfo
        .map { gi -> gi?.members?.any { it.isMe && (it.isAdmin || it.isSuperAdmin) } == true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // ---- pinned ----
    private val pinChat = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    val pinned: StateFlow<List<PinnedMessage>> = pinChat.flatMapLatest { jid ->
        if (jid.isEmpty()) flowOf(emptyList())
        else db.messageDao().observePinned(jid).map { rows ->
            val now = System.currentTimeMillis()
            rows.filter { it.pinExpiresAt == 0L || it.pinExpiresAt > now }
                .map { PinnedMessage(it.messageId, pinPreview(it), it.fromMe, it.pinExpiresAt) }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun pinPreview(r: MessageDao.PinRow): String = when (r.mediaType) {
        null -> r.text
        "image" -> r.mediaCaption?.takeIf { it.isNotBlank() }?.let { str(R.string.ui_photo_x, it) } ?: str(R.string.ui_photo)
        "video" -> r.mediaCaption?.takeIf { it.isNotBlank() }?.let { str(R.string.ui_video_x, it) } ?: str(R.string.ui_video)
        "voice" -> str(R.string.ui_voice_message)
        "audio" -> str(R.string.ui_audio)
        "document" -> r.mediaFileName ?: str(R.string.ui_document)
        else -> str(R.string.ui_sticker)
    }

    private val _presenceSubtitle = MutableStateFlow<String?>(null)
    val presenceSubtitle: StateFlow<String?> = _presenceSubtitle.asStateFlow()
    private val _recording = MutableStateFlow(false)
    val recording: StateFlow<Boolean> = _recording.asStateFlow()
    private val _recordSeconds = MutableStateFlow(0)
    val recordSeconds: StateFlow<Int> = _recordSeconds.asStateFlow()
    private var recordTimerJob: Job? = null

    private var typingResetJob: Job? = null
    private var outgoingTypingJob: Job? = null
    private var presenceCollectJob: Job? = null

    @Volatile private var lastTypingInputAt = 0L
    private var cachedPresenceStatus: String? = null

    private val limitFlow = MutableStateFlow(PAGE_SIZE)
    @Volatile private var hasMore = false

    private val nameCache = ConcurrentHashMap<String, String>()
    val failedStickerIds: StateFlow<Set<String>> get() = session.failedStickers
    val goneStickerIds: StateFlow<Set<String>> get() = session.goneStickers
    val soundStickerIds = stickerDao.observeSoundStickerIds().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val favoriteStickers: StateFlow<List<StickerEntity>> = stickerDao.observeFavorites().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recentStickers: StateFlow<List<StickerEntity>> = stickerDao.observeRecent().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val receivedStickers: StateFlow<List<StickerEntity>> = stickerDao.observeReceived().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val resolving: MutableSet<String> = ConcurrentHashMap.newKeySet()
    @Volatile private var ownUser = ""

    fun cancelSend(m: ChatMessage) = session.cancelSend(m.messageId)
    fun retrySend(m: ChatMessage) = session.retrySend(m.messageId)

    /** The chat's name and picture, as its screen shows them. */
    private var chatTitle: Pair<String, String?> = "" to null

    fun setChatTitle(name: String, avatarPath: String?) { chatTitle = name to avatarPath }

    private val describePlayback: (String) -> PlaybackSource? = { messageId ->
        val message = _messages.value.firstOrNull { it.messageId == messageId }
        val media = message?.media?.takeIf { it.type == MediaType.VOICE || it.type == MediaType.AUDIO }
        if (message == null || media == null) null else PlaybackSource(
            chatJid = currentChatJid,
            chatName = chatTitle.first,
            avatarPath = chatTitle.second,
            isChannel = currentChatJid.endsWith("@newsletter"),
            sender = when {
                message.isMine -> str(R.string.ui_you)
                currentChatJid.endsWith("@g.us") -> message.senderName
                else -> chatTitle.first
            },
            fileName = media.fileName?.takeIf { media.type == MediaType.AUDIO },
            isVoiceNote = media.type == MediaType.VOICE,
            waveform = media.waveform
        )
    }

    /** Playing someone's voice note marks it played, which their bubble shows and, as set, tells them. */
    private val clipStarted: (String) -> Unit = { messageId ->
        val voice = _messages.value.firstOrNull { it.messageId == messageId }
            ?.takeIf { !it.isMine && it.media?.type == MediaType.VOICE && !it.viewOnce }
        if (voice != null) viewModelScope.launch { session.voicePlayed(messageId) }
    }

    /** Sticker sounds end with the screen they are on; voice notes and audio files play on. */
    fun stopStickerSound() {
        stickerSoundJob?.cancel()
        if (voicePlayer.state.value.source == null) voicePlayer.stop()
    }

    fun open(chatJid: String) {
        voicePlayer.describe = describePlayback
        voicePlayer.onClipStarted = clipStarted
        val sameChat = (currentChatJid == chatJid)
        val resumed = !sameChat && lastClosedJid == chatJid
        lastClosedJid = ""
        if (!sameChat) stopObservingDraft(currentChatJid)
        currentChatJid = chatJid
        if (!sameChat) {
            clearPendingAudio()
            _replyingTo.value = null
            cancelViewOnceOpen()
            closeViewOnce()
            olderJob?.cancel()
            olderAskedFrom = null
            _olderHistory.value = OlderHistory.IDLE
            if (editingChat != chatJid) cancelEdit()
            if (_pendingDocument.value?.chatJid != chatJid) dismissPendingDocument()
            observeDraft(chatJid)
            if (chatJid.endsWith("@newsletter")) {
                viewModelScope.launch(Dispatchers.IO) { session.openChannel(chatJid) }
            } else {
                viewModelScope.launch(Dispatchers.IO) { session.watchPresence(chatJid) }
            }
            collectJob?.cancel()
            presenceCollectJob?.cancel()
            typingResetJob?.cancel()
            cachedPresenceStatus = null
            _presenceSubtitle.value = null
            session.cachedPresence(chatJid)?.let {
                val s = statusFrom(it.online, it.lastSeen)
                cachedPresenceStatus = s
                _presenceSubtitle.value = s
            }
            if (!resumed) _messages.value = emptyList()
            lookedUpSenders.clear()
            val group = chatJid.endsWith("@g.us")
            _isGroup.value = group
            _groupInfo.value = if (group) session.cachedGroupInfo(chatJid) else null
            groupInfoJob?.cancel()
            groupInfoJob = if (!group) null else viewModelScope.launch {
                session.observeGroupInfo(chatJid).collect { info ->
                    if (info != null && currentChatJid == chatJid) _groupInfo.value = info
                }
            }
            hasMore = false
            if (!resumed) limitFlow.value = PAGE_SIZE
            startPresenceCollect()
            startMessageCollect(chatJid)
            clearSelection()
            pinChat.value = chatJid
            viewModelScope.launch(Dispatchers.IO) { db.messageDao().expirePins(System.currentTimeMillis()) }
        }
        markIncomingAsRead(chatJid)
    }

    fun loadMore() {
        if (!hasMore) {
            requestOlderFromPhone()
            return
        }
        hasMore = false
        limitFlow.value = limitFlow.value + PAGE_SIZE
    }

    // ---- older history from the phone ----
    private val _olderHistory = MutableStateFlow(OlderHistory.IDLE)
    /** Whether older messages are being fetched from the phone for the open chat. */
    val olderHistory: StateFlow<OlderHistory> = _olderHistory.asStateFlow()
    private var olderJob: Job? = null
    /** The oldest message already asked about, so scrolling doesn't ask twice. */
    private var olderAskedFrom: String? = null

    /** All local messages are showing: ask the phone for earlier ones, as WhatsApp Web does. */
    fun requestOlderFromPhone(retry: Boolean = false) {
        val chatJid = currentChatJid
        val oldest = _messages.value.lastOrNull { !it.isSystem && !it.messageId.startsWith("local_") } ?: return
        if (chatJid.isEmpty() || chatJid.endsWith("@newsletter") || olderJob?.isActive == true) return
        if (!retry && oldest.messageId == olderAskedFrom) return
        olderAskedFrom = oldest.messageId
        _olderHistory.value = OlderHistory.LOADING
        olderJob = viewModelScope.launch {
            val before = _messages.value.size
            val sent = session.requestOlderMessages(chatJid)
            val arrived = sent && withTimeoutOrNull(OLDER_TIMEOUT_MS) { session.olderArrived.first() } != null
            if (currentChatJid != chatJid) return@launch
            // the new rows reach the list a moment after the batch is stored
            if (arrived) withTimeoutOrNull(1500) { _messages.first { it.size > before } }
            val grew = _messages.value.size > before
            _olderHistory.value = when {
                !sent || !arrived -> OlderHistory.FAILED
                grew -> OlderHistory.IDLE
                else -> OlderHistory.NONE
            }
            if (grew) {
                hasMore = false
                limitFlow.value = limitFlow.value + PAGE_SIZE
            }
        }
    }

    // ---- view once ----
    private val _openingViewOnce = MutableStateFlow<ChatMessage?>(null)
    /** The view-once message being fetched, for the progress dialog. */
    val openingViewOnce: StateFlow<ChatMessage?> = _openingViewOnce.asStateFlow()
    /** The message whose view-once content is open. */
    private var viewOnceMessage: ChatMessage? = null
    private val _viewOnce = MutableStateFlow<ViewOnceContent?>(null)
    /** What an opened view-once message showed. Held here so that rotating the phone keeps it. */
    internal val viewOnce: StateFlow<ViewOnceContent?> = _viewOnce.asStateFlow()
    private var viewOnceJob: Job? = null

    fun openViewOnceViewer(message: ChatMessage) {
        if (_openingViewOnce.value != null) return
        _openingViewOnce.value = message
        viewOnceJob = viewModelScope.launch {
            try {
                val content = openViewOnce(message)
                when {
                    content != null && chatVisible -> {
                        closeViewOnce()
                        viewOnceMessage = message
                        _viewOnce.value = content
                        if (!message.isMine) session.markOpenedByMe(message.messageId)
                    }
                    content != null -> content.discard()
                    chatVisible -> _toasts.tryEmit(str(R.string.attachment_view_once_primary_device))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: java.io.IOException) {
                if (chatVisible) _toasts.tryEmit(str(R.string.attachment_view_once_primary_device))
            } finally {
                _openingViewOnce.value = null
                viewOnceJob = null
            }
        }
    }

    fun cancelViewOnceOpen() {
        viewOnceJob?.cancel()
        _openingViewOnce.value?.let { cancelViewOnceDownload(it.messageId) }
    }

    /** Closes the viewer. A one-time copy is deleted; a saved message can be opened again. */
    fun closeViewOnce() { _viewOnce.getAndUpdate { null }?.discard() }

    /**
     * Grows the loaded window page by page until [messageId] is in it (used when a quote points at an
     * older message). Returns false if the chat ends first, or the cap is hit.
     */
    suspend fun loadUntil(messageId: String): Boolean {
        fun loaded() = _messages.value.any { it.messageId == messageId }
        var pages = 0
        while (pages < MAX_JUMP_PAGES) {
            if (loaded()) return true
            val before = _messages.value.size
            if (before < limitFlow.value) return false          // whole chat already loaded
            hasMore = false
            limitFlow.value = limitFlow.value + PAGE_SIZE
            withTimeoutOrNull(3000) { _messages.first { it.size > before || loaded() } }
            pages++
        }
        return loaded()
    }

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    private fun startMessageCollect(chatJid: String) {
        collectJob = viewModelScope.launch {
            val cache = HashMap<String, ChatMessage>()
            combine(
                limitFlow,
                settingsRepo.observeBoolean("anti_delete_messages", false),
                settingsRepo.observeBoolean(VIEW_ONCE_UNLIMITED_KEY, true)
            ) { limit, antiDelete, unlimited ->
                Triple(limit, antiDelete, unlimited)
            }
                .flatMapLatest { (limit, antiDelete, unlimited) ->
                    // the first page shows at once; later updates (receipts, new messages) are batched
                    val first = java.util.concurrent.atomic.AtomicBoolean(true)
                    db.messageDao().observeRecent(chatJid, limit)
                        .debounce { if (first.getAndSet(false)) 0L else 120L }
                        .map { rows -> Triple(limit, antiDelete to unlimited, rows) }
                }
                .map { (limit, settings, rows) ->
                    val (antiDelete, unlimited) = settings
                    Page(
                        limit = limit,
                        count = rows.size,
                        hasUnread = rows.any { !it.fromMe && !it.isRead },
                        items = mapRows(rows, cache, antiDelete, unlimited)
                    )
                }
                .flowOn(Dispatchers.Default)
                .collect { page ->
                    hasMore = page.count >= page.limit
                    _messages.value = page.items
                    if (page.hasUnread && chatVisible && currentChatJid == chatJid) markIncomingAsRead(chatJid)
                    val ids = page.items.mapTo(HashSet()) { it.messageId }
                    _selected.update { s -> if (s.all { it in ids }) s else s.filterTo(HashSet()) { it in ids } }
                }
        }
    }

    private fun startPresenceCollect() {
        presenceCollectJob = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            session.events.collect { event ->
                when (event) {
                    is LoginEvent.ChatPresenceUpdated -> {
                        if (isMatchingChat(event.chatJid, currentChatJid)) {
                            if (event.state == "composing") {
                                typingResetJob?.cancel()
                                _presenceSubtitle.value =
                                    if (event.media == "audio") str(R.string.ui_recording_audio) else str(R.string.ui_typing)
                                typingResetJob = launch {
                                    delay(3000)
                                    _presenceSubtitle.value = cachedPresenceStatus
                                }
                            } else if (event.state == "paused") {
                                typingResetJob?.cancel()
                                _presenceSubtitle.value = cachedPresenceStatus
                            }
                        }
                    }
                    is LoginEvent.PresenceUpdated -> {
                        if (isMatchingChat(event.senderJid, currentChatJid)) {
                            typingResetJob?.cancel()
                            val newStatus = statusFrom(event.online, event.lastSeen)
                                ?: cachedPresenceStatus?.takeIf { it != str(com.whatsgo2.app.R.string.ui_online) }
                            cachedPresenceStatus = newStatus
                            _presenceSubtitle.value = newStatus
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    private suspend fun mapRows(
        rows: List<MessageRow>,
        cache: HashMap<String, ChatMessage>,
        antiDeleteEnabled: Boolean,
        viewOnceUnlimited: Boolean
    ): List<ChatMessage> {
        val out = ArrayList<ChatMessage>(rows.size)
        val ids = HashSet<String>(rows.size * 2)
        // quoted originals that are inside the loaded window give us thumbnail / file name / duration
        val byId = HashMap<String, MessageRow>(rows.size * 2)
        for (r in rows) byId[r.messageId] = r
        val statusById = HashMap<String, com.whatsgo2.app.core.db.StatusEntity>()
        for (r in rows) {
            val qid = r.quotedId ?: continue
            if (qid in byId || qid in statusById) continue
            db.statusDao().getById(qid)?.let { statusById[qid] = it }
        }
        for (r in rows) {
            val fresh = r.toChatMessage(antiDeleteEnabled, viewOnceUnlimited, byId, statusById)
            val old = cache[r.messageId]
            val msg = if (old != null && old == fresh) old else fresh
            cache[r.messageId] = msg
            ids.add(r.messageId)
            out.add(msg)
        }
        cache.keys.retainAll(ids)
        return out
    }

    private fun MessageRow.toChatMessage(
        antiDeleteEnabled: Boolean,
        unlimitedViewOnce: Boolean,
        loaded: Map<String, MessageRow>,
        statuses: Map<String, com.whatsgo2.app.core.db.StatusEntity> = emptyMap()
    ): ChatMessage {
        if (mediaType == SYSTEM_MESSAGE_TYPE) {
            return ChatMessage(
                id = timestamp.toInt() xor messageId.hashCode(), messageId = messageId, senderJid = senderJid,
                text = text, isMine = false, status = MessageStatus.DELIVERED, timestamp = timestamp, isSystem = true
            )
        }
        val name = if (fromMe) "" else displayName(senderJid, senderName)
        val localMediaPath = mediaLocalPath?.takeIf { File(it).isFile }

        val reply = quotedId?.let { qid ->
            val quoter = when {
                origSenderJid != null && origFromMe == true -> str(R.string.ui_you)
                origSenderJid != null -> displayName(origSenderJid, origSenderName)
                quotedSenderJid != null && isOwnJid(quotedSenderJid) -> str(R.string.ui_you)
                quotedSenderJid != null -> displayName(quotedSenderJid, null)
                else -> str(R.string.ui_unknown)
            }
            val src = loaded[qid]?.takeUnless { (it.isDeleted && !antiDeleteEnabled) || it.mediaType?.endsWith("_once") == true }
            val quotedStatus = statuses[qid]
            // known only while the original is on this phone
            val quotedViewOnce = ViewOnceKind.fromWireType(origMediaType)
            val statusKind = quotedStatus?.mediaType?.lowercase()?.let {
                when (it) {
                    "image" -> ReplyKind.IMAGE
                    "video" -> ReplyKind.VIDEO
                    "voice" -> ReplyKind.VOICE
                    "audio" -> ReplyKind.AUDIO
                    else -> ReplyKind.TEXT
                }
            }
            val kind = replyKindOf(origMediaType ?: src?.mediaType ?: quotedStatus?.mediaType)
            val statusReply = !fromMe && (quotedStatus != null || mediaType?.startsWith("status_reply_") == true)
            val statusText = quotedStatus?.let { status ->
                status.text.ifBlank {
                    when (status.mediaType.lowercase()) {
                        "image" -> str(R.string.ui_status_photo)
                        "video" -> str(R.string.ui_status_video)
                        "voice" -> str(R.string.ui_voice_status)
                        else -> str(R.string.ui_status)
                    }
                }
            }
            val statusThumb = quotedStatus?.thumbnail?.takeIf { it.isNotEmpty() }
                ?: quotedStatus?.localPath?.let { path ->
                    when (quotedStatus.mediaType.lowercase()) {
                        "image" -> runCatching { java.io.File(path).takeIf { it.isFile }?.readBytes() }.getOrNull()
                        "video" -> generateVideoThumbnail(path)
                        else -> null
                    }
                }
            ReplyPreview(
                viewOnceKind = quotedViewOnce,
                senderName = quoter.ifBlank { str(R.string.ui_unknown) },
                text = (origText ?: quotedText).takeUnless { statusReply && it.isNullOrBlank() } ?: statusText.orEmpty(),
                hasMedia = kind != ReplyKind.TEXT,
                quotedMessageId = qid,
                kind = if (quotedStatus != null) (statusKind ?: kind) else kind,
                mediaName = src?.mediaFileName,
                durationText = src?.mediaSeconds?.let { formatClock(it) },
                thumbnail = src?.mediaThumbnail ?: if (quotedStatus != null) statusThumb else if (statusReply) mediaThumbnail else null,
                mediaPath = src?.mediaLocalPath?.takeIf { File(it).isFile } ?: if (quotedStatus != null) quotedStatus.localPath?.takeIf { File(it).isFile } else if (statusReply) localMediaPath else null,
                senderJid = if (origFromMe == true || (quotedSenderJid != null && isOwnJid(quotedSenderJid))) ""
                else origSenderJid ?: quotedSenderJid ?: "",
                quotedStatusJid = if (quotedStatus != null) quotedStatus.senderJid else if (statusReply) quotedSenderJid else null,
                quotedStatusFromMe = if (quotedStatus != null) quotedStatus.fromMe else statusReply && quotedSenderJid != null && isOwnJid(quotedSenderJid)
            )
        }

        val viewOnce = ViewOnceKind.fromWireType(mediaType)
        val media = mediaType?.takeUnless { viewOnce != null || it == POLL_MESSAGE_TYPE }?.let { type ->
            MediaAttachment(
                type = when (type) {
                    "video" -> MediaType.VIDEO
                    "voice" -> MediaType.VOICE
                    "audio" -> MediaType.AUDIO
                    "sticker" -> MediaType.STICKER
                    "document" -> MediaType.DOCUMENT
                    else -> MediaType.IMAGE
                },
                urlOrPath = localMediaPath ?: "",
                isDownloaded = localMediaPath != null,
                fileName = mediaFileName,
                thumbnail = mediaThumbnail,
                durationText = mediaSeconds?.let { formatClock(it) },
                waveform = mediaWaveform.takeIf { type == "voice" },
                mimeType = mediaMimetype,
                // sent files have no recorded size until read from the local copy
                fileLength = mediaFileLength ?: localMediaPath?.let { File(it).length() },
                animated = mediaAnimated ?: false,
                hasSound = type == "sticker" && hasSound,
                soundPath = stickerAudioPath?.takeIf { type == "sticker" && File(it).isFile }
            )
        }

        val mapped = when {
            !fromMe -> MessageStatus.DELIVERED
            status == "read" -> MessageStatus.READ
            status == "delivered" -> MessageStatus.DELIVERED
            status == "sending" -> MessageStatus.SENDING
            status == "failed" -> MessageStatus.FAILED
            else -> MessageStatus.SENT
        }

        return ChatMessage(
            id = timestamp.toInt() xor messageId.hashCode(),
            messageId = messageId,
            senderJid = senderJid,
            senderName = name,
            text = when {
                isDeleted && !antiDeleteEnabled -> ""
                viewOnce != null -> str(viewOnce.labelRes())
                media != null -> mediaCaption.orEmpty()
                else -> text
            },
            viewOnceKind = viewOnce,
            viewOnceOpened = mediaType?.endsWith("_once_opened") == true,
            viewOnceUnavailable = ViewOnceKind.isUnavailable(mediaType),
            viewOnceUnlimited = unlimitedViewOnce && viewOnce != null && mediaType == viewOnce.wireType,
            viewOnceSaved = if (viewOnce == ViewOnceKind.TEXT) !mediaCaption.isNullOrBlank()
                else localMediaPath != null,
            isMine = fromMe,
            status = mapped,
            replyTo = if (isDeleted && !antiDeleteEnabled) null else reply,
            media = if (isDeleted && !antiDeleteEnabled) null else media,
            timestamp = timestamp,
            isDeleted = isDeleted,
            showDeletedContent = isDeleted && antiDeleteEnabled,
            deletedAt = deletedAt,
            isForwarded = isForwarded,
            isPinned = isPinned,
            isEdited = isEdited,
            // text messages only, and only while the link is still there to be seen
            linkPreview = previewUrl?.takeIf {
                mediaType == null && (!isDeleted || antiDeleteEnabled) && text.contains(it)
            }?.let { LinkPreview(it, previewTitle.orEmpty(), previewDescription.orEmpty(), previewThumbnail) }
                ?.takeIf { it.target != null },
            poll = if (mediaType == POLL_MESSAGE_TYPE && (!isDeleted || antiDeleteEnabled)) tallyPoll(pollOptions, pollSelectable, pollVotes) else null,
            reactions = if (isDeleted) emptyList() else reactionChips(reactions),
            stickerReactions = if (isDeleted) emptyList() else stickerChips(stickerReactions),
            canEdit = canEditContent(
                chatJid, messageId, fromMe, isDeleted, isForwarded, status, mediaType, mediaCaption, hasEditSource
            )
        )
    }

    private fun replyKindOf(type: String?): ReplyKind = when (type) {
        null -> ReplyKind.TEXT
        "image" -> ReplyKind.IMAGE
        "video" -> ReplyKind.VIDEO
        "voice" -> ReplyKind.VOICE
        "audio" -> ReplyKind.AUDIO
        "document" -> ReplyKind.DOCUMENT
        "sticker" -> ReplyKind.STICKER
        POLL_MESSAGE_TYPE -> ReplyKind.POLL
        else -> ReplyKind.OTHER
    }

    private fun displayName(jid: String, dbName: String?): String {
        if (jid.endsWith("@newsletter")) return ""
        dbName?.takeIf { it.isNotBlank() }?.let { return it }
        nameCache[jid]?.let { return it }
        requestName(jid)
        return PhoneFormatter.format(getApplication(), jid)
    }

    private fun requestName(jid: String) {
        if (!resolving.add(jid)) return
        viewModelScope.launch(Dispatchers.IO) {
            val fetched = runCatching { session.contactName(jid) }.getOrNull()
                ?.takeIf { it.isNotBlank() && !PhoneFormatter.isPhoneLike(it) }
            if (fetched != null) {
                nameCache[jid] = fetched
                // insertNameIfAbsent: no REPLACE, so avatarPath is not wiped.
                // Write triggers re-emit, JOIN then gives the name.
                runCatching { db.contactDao().insertNameIfAbsent(jid, fetched) }
            }
        }
    }

    fun isOwnChat(jid: String): Boolean = isOwnJid(jid)

    private fun isOwnJid(jid: String): Boolean {
        if (ownUser.isBlank()) {
            ownUser = runCatching { session.ownJID().substringBefore(":").substringBefore("@") }
                .getOrDefault("")
        }
        val other = jid.substringBefore(":").substringBefore("@")
        return ownUser.isNotBlank() && ownUser == other
    }

    private suspend fun isMatchingChat(jid1: String, jid2: String): Boolean {
        if (jid1.isBlank() || jid2.isBlank()) return false
        val clean1 = jid1.substringBefore(":").substringBefore("@")
        val clean2 = jid2.substringBefore(":").substringBefore("@")
        if (clean1 == clean2) return true
        // name fallback only for unnormalized LID, off main thread
        if (!jid1.endsWith("@lid") && !jid2.endsWith("@lid")) return false
        return withContext(Dispatchers.IO) {
            val name1 = runCatching { session.contactName(jid1) }.getOrNull()?.trim()
            val name2 = runCatching { session.contactName(jid2) }.getOrNull()?.trim()
            !name1.isNullOrEmpty() && !name2.isNullOrEmpty() && name1.equals(name2, ignoreCase = true)
        }
    }

    private fun statusFrom(online: Boolean, lastSeen: Long): String? {
        val ctx = getApplication<Application>()
        return when {
            online -> ctx.getString(com.whatsgo2.app.R.string.ui_online)
            lastSeen > 0L -> TimeFormatter.lastSeen(ctx, lastSeen * 1000)
            else -> null
        }
    }

    fun onUserTyping(text: String) {
        val chatJid = currentChatJid
        if (chatJid.isEmpty()) return

        if (text.isBlank()) {
            stopOutgoingTyping()
            return
        }

        lastTypingInputAt = System.currentTimeMillis()
        if (outgoingTypingJob?.isActive == true) return

        outgoingTypingJob = viewModelScope.launch(Dispatchers.IO) {
            if (!settingsRepo.getBoolean("send_typing_presence", true)) return@launch
            try {
                session.sendChatPresence(chatJid, "composing")
                var lastSent = System.currentTimeMillis()
                while (isActive) {
                    delay(1000)
                    val now = System.currentTimeMillis()
                    if (now - lastTypingInputAt >= TYPING_IDLE_TIMEOUT_MS) break
                    if (now - lastSent >= TYPING_HEARTBEAT_MS) {      // keep alive WHILE typing
                        session.sendChatPresence(chatJid, "composing")
                        lastSent = now
                    }
                }
            } finally {
                // runs on idle timeout AND on cancel
                session.sendPausedDetached(chatJid)
            }
        }
    }

    private fun stopOutgoingTyping() {
        outgoingTypingJob?.cancel()      // the job's finally{} sends "paused"
        outgoingTypingJob = null
        lastTypingInputAt = 0L
    }

    fun close() {
        chatVisible = false
        finishRecording(send = false)
        stopStickerSound()
        if (voicePlayer.describe === describePlayback) voicePlayer.describe = null
        if (voicePlayer.onClipStarted === clipStarted) voicePlayer.onClipStarted = null
        session.closeChannel()
        session.watchPresence(null)
        stopOutgoingTyping()
        stopObservingDraft(currentChatJid)
        lastClosedJid = currentChatJid
        currentChatJid = ""
        clearPendingAudio()
        collectJob?.cancel()
        collectJob = null
        groupInfoJob?.cancel()
        groupInfoJob = null
        presenceCollectJob?.cancel()
        presenceCollectJob = null
        typingResetJob?.cancel()
        typingResetJob = null
        _presenceSubtitle.value = null
        clearSelection(); pinChat.value = ""
    }

    override fun onCleared() {
        close()
        closeStickerMaker()
        dismissPendingDocument()
        cancelViewOnceOpen()
        closeViewOnce()
        super.onCleared()
    }

    /** How many messages were read in each chat without telling the sender, by chat address. */
    val pendingReceipts: StateFlow<Map<String, Int>> get() = session.pendingReceipts.counts

    private val receiptGate = ReceiptSendGate()
    val sendingReceipts: StateFlow<Set<String>> get() = receiptGate.sending

    /** Sends the read receipts held back while the setting was off, for the open chat. */
    fun sendReadReceipts() {
        val chat = currentChatJid.ifEmpty { return }
        viewModelScope.launch {
            // what could not be sent stays queued, so the button stays for another try
            if (!receiptGate.run(chat) { session.sendPendingChatReceipts(chat) }) {
                _toasts.emit(getApplication<Application>().getString(R.string.ui_couldn_t_send_read_receipt))
            }
        }
    }

    fun setChatVisible(visible: Boolean) {
        chatVisible = visible
        if (visible && currentChatJid.isNotEmpty()) markIncomingAsRead(currentChatJid)
    }

    private fun markIncomingAsRead(chatJid: String) {
        viewModelScope.launch {
            readMutex.withLock {
                if (!chatVisible || currentChatJid != chatJid) return@withLock
                val readReceiptsEnabled = settingsRepo.getBoolean("read_receipts", true)
                val unread = db.withTransaction {
                    val refs = db.messageDao().getUnreadIncoming(chatJid)
                    if (refs.isNotEmpty()) db.messageDao().markReadByIds(chatJid, refs.map { it.messageId })
                    refs
                }
                if (!readReceiptsEnabled && !chatJid.endsWith("@newsletter")) {
                    // read here, but the sender is not told until you reply or choose to send
                    session.pendingReceipts.add(chatJid, unread.map { PendingReceipts.Entry(it.messageId, it.senderJid) })
                }
                if (readReceiptsEnabled && !chatJid.endsWith("@newsletter") && chatVisible && currentChatJid == chatJid) {
                    // anything read silently before the setting was turned on is told now
                    session.sendPendingChatReceipts(chatJid)
                    withContext(Dispatchers.IO) {
                        unread.groupBy { it.senderJid }.forEach { (senderJid, refs) ->
                            if (chatVisible && currentChatJid == chatJid) runCatching {
                                session.markChatReadOnServer(chatJid, refs.map { it.messageId }, senderJid)
                            }
                        }
                    }
                }
            }
        }
    }

    internal suspend fun openViewOnce(message: ChatMessage) = session.openViewOnce(currentChatJid, message.messageId)

    internal fun cancelViewOnceDownload(messageId: String) = session.cancelViewOnceDownload(messageId)

    fun send(text: String, viewOnce: Boolean = false) {
        val recipient = currentChatJid
        if (text.isBlank() || recipient.isEmpty()) return
        val quote = takeQuote()
        val preview = draftPreview.value?.takeIf { text.contains(it.url) }
        dismissedPreview.value = null
        if (viewOnce) {
            draftMentions.clear()
            session.sendViewOnceText(recipient, text, quote)
            return
        }
        // "@Name" picked from the suggestions goes out as "@number", the form WhatsApp reads
        var out = text
        val mentioned = ArrayList<String>()
        draftMentions.forEach { (name, jid) ->
            if (out.contains("@$name")) {
                out = out.replace("@$name", "@" + jid.substringBefore("@").substringBefore(":"))
                mentioned += jid
            }
        }
        draftMentions.clear()
        viewModelScope.launch {
            session.sendMessage(
                chatJid = recipient,
                text = out,
                replyToId = quote?.id,
                replyToSenderJid = quote?.senderJid,
                replyToText = quote?.text,
                mentions = mentioned,
                preview = preview?.takeIf { out.contains(it.url) }
            )
        }
    }

    /** People picked from the @ suggestions for the message being typed, by the name shown. */
    private val draftMentions = LinkedHashMap<String, String>()
    fun addMention(name: String, jid: String) { draftMentions[name] = jid }

    // ---- reactions ----
    fun reactionsFor(messageId: String) = session.observeReactions(messageId)

    /** Reacts with [emoji]; picking the emoji already chosen takes the reaction away. */
    fun react(message: ChatMessage, emoji: String) {
        val current = message.reactions.firstOrNull { it.mine }?.emoji
        val next = if (current == emoji) "" else emoji
        clearSelection()
        viewModelScope.launch {
            if (!session.react(message.messageId, next)) _toasts.tryEmit(str(R.string.ui_couldn_t_react))
        }
    }

    fun stickerReactionsFor(messageId: String) = session.observeStickerReactions(messageId)

    fun sendPoll(question: String, options: List<String>, multiple: Boolean) {
        val jid = currentChatJid
        if (jid.isEmpty()) return
        val quote = takeQuote()
        viewModelScope.launch(Dispatchers.IO) {
            if (!session.sendPoll(jid, question, options, multiple, quote)) _toasts.tryEmit(str(R.string.poll_send_failed))
        }
    }

    fun votePoll(message: ChatMessage, option: String) {
        val poll = message.poll ?: return
        val next = nextPollSelection(poll.options.map { it.name }, poll.mine, option, poll.selectable)
        if (next.toSet() == poll.mine) return
        viewModelScope.launch {
            if (!session.votePoll(message.messageId, next)) _toasts.tryEmit(str(R.string.poll_vote_failed))
        }
    }

    fun pollVotesFor(messageId: String) = session.observePollVotes(messageId)

    fun reactWithSticker(message: ChatMessage, sticker: StickerEntity) {
        viewModelScope.launch {
            when (session.reactWithSticker(message.messageId, sticker)) {
                StickerReactResult.SENT -> Unit
                StickerReactResult.FULL -> _toasts.tryEmit(str(R.string.ui_sticker_reactions_full))
                StickerReactResult.FAILED -> _toasts.tryEmit(str(R.string.ui_couldn_t_react))
            }
        }
    }

    fun removeStickerReaction(message: ChatMessage, reactionId: String) {
        viewModelScope.launch {
            if (!session.removeStickerReaction(message.messageId, reactionId)) _toasts.tryEmit(str(R.string.ui_couldn_t_react))
        }
    }

    fun playReactionSound(stickerId: String) {
        viewModelScope.launch { stickerDao.getById(stickerId)?.let { playPanelStickerSound(it) } }
    }

    fun removeReaction(message: ChatMessage) {
        viewModelScope.launch {
            if (!session.react(message.messageId, "")) _toasts.tryEmit(str(R.string.ui_couldn_t_react))
        }
    }

    private val _pendingAudio = MutableStateFlow<PendingAudio?>(null)
    val pendingAudio: StateFlow<PendingAudio?> = _pendingAudio.asStateFlow()
    private var audioImport: Job? = null
    private var voiceConversion: Job? = null

    /** True while a picked audio file is being copied, before the send options can be shown. */
    private val _importingAudio = MutableStateFlow(false)
    val importingAudio: StateFlow<Boolean> = _importingAudio.asStateFlow()
    fun cancelAudioImport() { audioImport?.cancel() }

    private var editorState: AttachmentEditorState? = null

    /** Edits in progress, kept here so they survive rotation. */
    internal fun attachmentEditorState(uris: List<String>): AttachmentEditorState =
        editorState?.takeIf { it.uris == uris } ?: AttachmentEditorState(uris).also { editorState = it }

    internal fun clearAttachmentEditor() { editorState = null }

    private var stickerState: StickerMakerState? = null

    /** The sticker being made, kept here so it survives rotation. */
    internal fun stickerMakerState(uri: String, soundPath: String?, editing: Boolean): StickerMakerState =
        stickerState?.takeIf { it.uri == uri } ?: StickerMakerState(uri, soundPath, editing).also {
            stickerState?.discardResult()
            stickerState = it
        }

    internal fun closeStickerMaker() {
        stickerState?.discardResult()
        stickerState = null
    }

    /** The pack name, author and emojis used for the last sticker. */
    internal suspend fun stickerTags() = StickerTags(
        pack = settingsRepo.getString(STICKER_PACK_KEY, "WhatsGo2"),
        author = settingsRepo.getString(STICKER_AUTHOR_KEY),
        emojis = settingsRepo.getString(STICKER_EMOJIS_KEY, "\uD83E\uDD70")
    )

    /** A sticker from the chat, with its sound, ready to be opened in the sticker maker. */
    internal suspend fun messageStickerToEdit(message: ChatMessage): StickerToEdit? {
        val media = message.media ?: return null
        val path = media.urlOrPath.takeIf { media.isDownloaded && File(it).isFile } ?: return null
        if (!media.hasSound) return StickerToEdit(path, null)
        val sound = media.soundPath ?: session.stickerSoundPath(message.messageId)
        // opening without its sound would silently drop it
        if (sound == null) _toasts.tryEmit(str(R.string.ui_download_failed))
        return sound?.let { StickerToEdit(path, it) }
    }

    internal suspend fun panelStickerToEdit(sticker: StickerEntity): StickerToEdit? {
        val path = sticker.localPath?.takeIf { File(it).isFile } ?: return null
        if (sticker.id !in soundStickerIds.value) return StickerToEdit(path, null)
        val sound = session.stickerSound(sticker)
        if (sound == null) _toasts.tryEmit(str(R.string.ui_download_failed))
        return sound?.let { StickerToEdit(path, it) }
    }

    /** Keeps a sticker made in the app in the favorites, whether or not it is sent. */
    internal fun saveCreatedSticker(result: StickerResult) {
        viewModelScope.launch {
            if (!session.saveCreatedSticker(result.sticker.file.absolutePath, result.sound?.absolutePath)) {
                _toasts.tryEmit(str(R.string.sticker_save_failed))
            }
        }
    }

    internal fun sendCreatedSticker(result: StickerResult, tags: StickerTags, rememberTags: Boolean) {
        val recipient = currentChatJid
        if (recipient.isEmpty()) {
            result.delete()
            return
        }
        val quote = takeQuote()
        viewModelScope.launch(Dispatchers.IO) {
            session.sendCreatedSticker(
                recipient, result.sticker.file.absolutePath, result.sticker.animated,
                result.sound?.absolutePath, result.soundSeconds, quote
            )
            if (!rememberTags) return@launch
            settingsRepo.setString(STICKER_PACK_KEY, tags.pack)
            settingsRepo.setString(STICKER_AUTHOR_KEY, tags.author)
            settingsRepo.setString(STICKER_EMOJIS_KEY, tags.emojis)
        }
    }

    private var stickerSoundJob: Job? = null
    private val _panelSound = MutableStateFlow<Pair<String, String>?>(null)
    val panelSound: StateFlow<Pair<String, String>?> = _panelSound.asStateFlow()

    /** Starts or toggles a sound sticker, downloading its audio when necessary. */
    fun playStickerSound(message: ChatMessage, autoplay: Boolean = false) {
        stickerSoundJob?.cancel()
        val chatJid = currentChatJid
        stickerSoundJob = viewModelScope.launch {
            val path = message.media?.soundPath ?: session.stickerSoundPath(message.messageId)
            if (!chatVisible || currentChatJid != chatJid) return@launch
            if (path == null) _toasts.tryEmit(str(R.string.ui_download_failed))
            else if (!autoplay || voicePlayer.state.value.let { it.messageId != message.messageId || !it.playing }) {
                voicePlayer.toggleSticker(message.messageId, path)
            }
        }
    }

    fun cancelPendingStickerSound() { stickerSoundJob?.cancel() }

    fun playPanelStickerSound(sticker: StickerEntity, autoplay: Boolean = false) {
        stickerSoundJob?.cancel()
        val chatJid = currentChatJid
        stickerSoundJob = viewModelScope.launch {
            val path = session.stickerSound(sticker)
            if (!chatVisible || currentChatJid != chatJid) return@launch
            val key = "panel:${sticker.id}"
            if (path == null) _toasts.tryEmit(str(R.string.ui_download_failed))
            else {
                _panelSound.value = sticker.id to key
                if (!autoplay || voicePlayer.state.value.let { it.messageId != key || !it.playing }) {
                    voicePlayer.toggleSticker(key, path)
                }
            }
        }
    }

    internal fun sendPreparedAttachments(items: List<PreparedAttachment>) {
        val recipient = currentChatJid
        if (recipient.isEmpty()) {
            items.forEach { it.file.delete() }
            return
        }
        var quote = takeQuote()
        items.forEach { item ->
            val path = item.file.absolutePath
            when {
                item.viewOnce -> session.sendViewOnceMedia(recipient, path, item.video, quote)
                item.video -> session.sendVideoMessage(recipient, path, item.caption, item.thumbnail, quote)
                else -> session.sendImageMessage(recipient, path, item.caption, item.thumbnail, quote)
            }
            quote = null
        }
    }

    private val _pendingDocument = MutableStateFlow<PendingDocument?>(null)
    val pendingDocument: StateFlow<PendingDocument?> = _pendingDocument.asStateFlow()
    private var documentImport: Job? = null

    /** Copies a picked document, then waits for the user to send it. */
    fun importDocument(uri: Uri) {
        if (documentImport?.isActive == true || _pendingDocument.value != null) return
        val app = getApplication<Application>()
        val recipient = currentChatJid
        if (recipient.isEmpty()) return
        documentImport = viewModelScope.launch {
            var unclaimed: String? = null
            try {
                val document = withContext(Dispatchers.IO) {
                    val (path, name) = copyDocumentToCache(app, uri) ?: return@withContext null
                    unclaimed = path
                    val mime = runCatching { app.contentResolver.getType(uri) }.getOrNull() ?: "application/octet-stream"
                    PendingDocument(recipient, path, name, mime)
                }
                if (document == null) {
                    _toasts.tryEmit(str(R.string.ui_couldn_t_prepare_file))
                } else if (currentChatJid == recipient) {
                    _pendingDocument.value = document
                    unclaimed = null
                }
            } finally {
                unclaimed?.let { File(it).delete() }
            }
        }
    }

    fun sendPendingDocument() {
        val document = _pendingDocument.getAndUpdate { null } ?: return
        session.sendDocumentMessage(
            document.chatJid, document.localPath, document.fileName, document.mimeType,
            document.caption.trim(), takeQuote()
        )
    }

    fun dismissPendingDocument() {
        _pendingDocument.getAndUpdate { null }?.let { File(it.localPath).delete() }
    }

    fun importAudio(uri: Uri) {
        if (audioImport?.isActive == true || _pendingAudio.value != null) return
        val app = getApplication<Application>()
        val recipient = currentChatJid
        _importingAudio.value = true
        audioImport = viewModelScope.launch {
            var unclaimed: String? = null
            try {
                val audio = withContext(Dispatchers.IO) {
                    val (path, name) = copyDocumentToCache(app, uri) ?: return@withContext null
                    unclaimed = path
                    val mime = runCatching { app.contentResolver.getType(uri) }.getOrNull() ?: "audio/mpeg"
                    AudioFileData(path, name, mime, getAudioDuration(app, path))
                }
                if (audio == null) {
                    _toasts.tryEmit(str(R.string.ui_couldn_t_prepare_file))
                } else if (currentChatJid == recipient && recipient.isNotEmpty()) {
                    _pendingAudio.value = PendingAudio(audio)
                    unclaimed = null
                }
            } finally {
                unclaimed?.let { File(it).delete() }
                _importingAudio.value = false
            }
        }
    }

    fun sendPendingAudioAsVoice(viewOnce: Boolean, startMs: Long = 0L, endMs: Long = 0L) {
        val pending = _pendingAudio.value ?: return
        val trimmed = endMs > startMs
        val keptSeconds = if (trimmed) (endMs - startMs + 999) / 1000 else pending.file.duration.toLong()
        if (pending.converting || keptSeconds > 300) return
        val recipient = currentChatJid
        if (recipient.isEmpty()) return
        _pendingAudio.value = pending.copy(converting = true)
        val app = getApplication<Application>()
        val audio = pending.file
        voiceConversion = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val ogg = convertAudioToOpus(
                    app, audio.localPath,
                    startMs = if (trimmed) startMs else 0L,
                    endMs = if (trimmed) endMs else Long.MAX_VALUE
                ) { progress ->
                    _pendingAudio.update { current ->
                        if (current?.file === audio) current.copy(progress = progress) else current
                    }
                }
                if (ogg == null) {
                    _toasts.tryEmit(str(R.string.ui_convert_failed))
                    return@launch
                }
                val waveform = try {
                    generateWaveform(ogg) ?: generateWaveform(audio.localPath) ?: ByteArray(64) { 4 }
                } catch (e: CancellationException) {
                    if (ogg != audio.localPath) File(ogg).delete()
                    throw e
                }
                if (currentChatJid == recipient && _pendingAudio.value?.file === audio) {
                    session.sendAudioMessage(
                        recipient, ogg, keptSeconds.toInt().coerceAtLeast(1),
                        waveform, takeQuote(), viewOnce = viewOnce
                    )
                    if (ogg != audio.localPath) File(audio.localPath).delete()
                } else {
                    File(ogg).delete()
                    File(audio.localPath).delete()
                }
                _pendingAudio.update { current -> if (current?.file === audio) null else current }
            } finally {
                _pendingAudio.update { current ->
                    if (current?.file === audio && current.converting) pending else current
                }
            }
        }
    }

    fun cancelVoiceConversion() {
        voiceConversion?.cancel()
    }

    fun sendPendingAudioAsFile(startMs: Long = 0L, endMs: Long = 0L) {
        val pending = _pendingAudio.value ?: return
        if (pending.converting) return
        val audio = pending.file
        if (endMs <= startMs) {
            sendAudioFile(audio.localPath, audio.fileName, audio.mimeType, audio.duration, takeQuote())
            _pendingAudio.value = null
            return
        }
        val recipient = currentChatJid
        if (recipient.isEmpty()) return
        _pendingAudio.value = pending.copy(converting = true)
        val app = getApplication<Application>()
        val seconds = ((endMs - startMs + 999) / 1000).toInt().coerceAtLeast(1)
        voiceConversion = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val ogg = convertAudioToOpus(app, audio.localPath, startMs = startMs, endMs = endMs) { progress ->
                    _pendingAudio.update { current ->
                        if (current?.file === audio) current.copy(progress = progress) else current
                    }
                }
                if (ogg == null) {
                    _toasts.tryEmit(str(R.string.ui_convert_failed))
                    return@launch
                }
                if (currentChatJid == recipient && _pendingAudio.value?.file === audio) {
                    val name = audio.fileName.substringBeforeLast('.', audio.fileName) + ".ogg"
                    sendAudioFile(ogg, name, "audio/ogg", seconds, takeQuote())
                    File(audio.localPath).delete()
                } else {
                    File(ogg).delete()
                    File(audio.localPath).delete()
                }
                _pendingAudio.update { current -> if (current?.file === audio) null else current }
            } finally {
                _pendingAudio.update { current ->
                    if (current?.file === audio && current.converting) pending else current
                }
            }
        }
    }

    fun dismissPendingAudio() {
        if (_pendingAudio.value?.converting == true) return
        clearPendingAudio()
    }

    private fun clearPendingAudio() {
        val pending = _pendingAudio.getAndUpdate { null } ?: return
        cancelVoiceConversion()
        File(pending.file.localPath).delete()
    }

    private fun sendAudioMessage(localPath: String, seconds: Int, waveform: ByteArray, quote: Quote? = null) {
        if (currentChatJid.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) { session.sendAudioMessage(currentChatJid, localPath, seconds, waveform, quote) }
    }

    private fun sendAudioFile(localPath: String, fileName: String, mimeType: String, seconds: Int, quote: Quote? = null) {
        if (currentChatJid.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) { session.sendAudioFileMessage(currentChatJid, localPath, fileName, mimeType, seconds, quote) }
    }

    fun sendSticker(sticker: StickerEntity) {
        val jid = currentChatJid
        if (jid.isEmpty()) return
        val quote = takeQuote()
        viewModelScope.launch(Dispatchers.IO) { session.sendSticker(jid, sticker, quote) }
    }

    fun toggleMessageSticker(message: ChatMessage) {
        viewModelScope.launch(Dispatchers.IO) { session.toggleMessageSticker(message.messageId) }
    }

    fun toggleFavoriteSticker(sticker: StickerEntity) {
        viewModelScope.launch(Dispatchers.IO) { stickerDao.setFavorite(sticker.id, !sticker.isFavorite) }
    }

    fun removePanelSticker(sticker: StickerEntity, section: StickerPanelSection) {
        viewModelScope.launch(Dispatchers.IO) {
            when (section) {
                StickerPanelSection.FAVORITES -> stickerDao.setFavorite(sticker.id, false)
                StickerPanelSection.RECENT -> stickerDao.touch(sticker.id, 0L)
                StickerPanelSection.RECEIVED -> stickerDao.removeReceived(sticker.id)
            }
        }
    }

    fun downloadSticker(sticker: StickerEntity) = session.downloadSticker(sticker)

    fun startRecording(): Boolean {
        if (_recording.value || currentChatJid.isEmpty()) return false
        if (!recorder.start(viewModelScope)) return false
        voicePlayer.stop()
        _recording.value = true
        _recordSeconds.value = 0
        recordTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000)
                _recordSeconds.value += 1
            }
        }
        val chatJid = currentChatJid
        viewModelScope.launch(Dispatchers.IO) {
            session.sendChatPresence(chatJid, "composing", "audio")
        }
        return true
    }

    fun finishRecording(send: Boolean, viewOnce: Boolean = false) {
        if (!_recording.value) return
        recordTimerJob?.cancel()
        recordTimerJob = null
        _recording.value = false
        val chatJid = currentChatJid
        if (chatJid.isNotEmpty()) session.sendPausedDetached(chatJid, "audio")
        if (!send) return recorder.cancel()
        // finished even if the screen goes away: the person asked for it to be sent
        viewModelScope.launch(Dispatchers.Main.immediate + NonCancellable) {
            val result = recorder.stop() ?: return@launch
            if (result.seconds >= 1 && chatJid.isNotEmpty()) {
                val quote = if (currentChatJid == chatJid) takeQuote() else null
                session.sendAudioMessage(chatJid, result.path, result.seconds, result.waveform, quote, viewOnce = viewOnce)
            } else {
                File(result.path).delete()
            }
        }
    }

    fun toggleVoice(message: ChatMessage) {
        val media = message.media ?: return
        if (media.isDownloaded) voicePlayer.toggle(message.messageId, media.urlOrPath)
        else downloadMedia(message)
    }

    /** Auto-download switches, by setting key (see [AutoDownload]). */
    private val autoDownload: StateFlow<Set<String>> =
        combine(AutoDownload.keys.map { key -> settingsRepo.observeBoolean(key, AutoDownload.default(key)).map { key to it } }) { pairs ->
            pairs.filter { it.second }.mapTo(HashSet()) { it.first }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, setOf(AutoDownload.AUDIO))

    /** Messages already auto-downloaded once this session; a failed or cancelled one isn't retried by scrolling. */
    private val autoRequested: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Messages already checked this session for a file the phone has. */
    private val reuseChecked: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /**
     * Called when a message with media scrolls into view. Starts its download when that kind of
     * media is set to auto-download, so only what you actually see gets downloaded.
     */
    fun onMediaVisible(message: ChatMessage) {
        val media = message.media ?: return
        // sound stickers fetch their sound as soon as they are seen, like the sticker itself
        if (media.hasSound && media.soundPath == null && !message.isDeleted &&
            autoRequested.add("sound:${message.messageId}")
        ) {
            viewModelScope.launch { session.stickerSoundPath(message.messageId) }
        }
        if (media.isDownloaded || message.downloadProgress != null || (message.isDeleted && !message.showDeletedContent)) return
        // a file already on the phone is used first, whatever the auto-download setting says
        if (reuseChecked.add(message.messageId)) {
            viewModelScope.launch { if (!session.reuseLocalMedia(message.messageId)) autoDownload(message, media) }
        } else autoDownload(message, media)
    }

    private fun autoDownload(message: ChatMessage, media: MediaAttachment) {
        if (media.type == MediaType.STICKER) {
            if (message.isMine && (message.status == MessageStatus.SENDING || message.status == MessageStatus.FAILED)) return
            session.requestDownload(message.messageId, reportFailure = false)
            return
        }
        // your own media is already on the phone, except channel posts written on another device
        if (message.isMine && !currentChatJid.endsWith("@newsletter")) return
        // audio files, unlike voice notes, wait to be asked for
        if (media.type == MediaType.AUDIO) return
        val key = AutoDownload.keyFor(media.type)
        if (key != null && key !in autoDownload.value) return
        if (autoRequested.add(message.messageId)) session.requestDownload(message.messageId)
    }

    /** Tap on media that isn't downloaded: start it, or cancel it if it is already downloading. */
    fun downloadMedia(message: ChatMessage) {
        val media = message.media ?: return
        if (media.isDownloaded) return
        if (message.downloadProgress != null) session.cancelDownload(message.messageId)
        else session.requestDownload(message.messageId)
    }

    /** Saves the photos, videos and audio among [messages] to the phone's gallery and music. */
    fun saveToGallery(messages: List<ChatMessage>) {
        clearSelection()
        val saving = messages.filter { it.isSavableToGallery }
        if (saving.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val musicNames = mutableListOf<String>()
            val saved = saving.mapIndexed { index, message ->
                val item = checkNotNull(message.media)
                val mime = item.galleryMimeType()
                val name = if (item.isAudio) MediaSaver.audioFileName(
                    audioNameFor(message, item.fileName.takeUnless { item.type == MediaType.VOICE }), mime
                ) else MediaSaver.displayName(
                    "${if (item.type == MediaType.VIDEO) "VID" else "IMG"}_${index + 1}", mime
                )
                val uri = MediaSaver.saveToGallery(getApplication(), item.urlOrPath, mime, name)
                if (uri != null && item.isAudio) musicNames += MediaSaver.savedName(getApplication(), uri) ?: name
                uri != null
            }
            _toasts.tryEmit(
                when {
                    !saved.all { it } -> str(R.string.ui_couldn_t_save)
                    musicNames.size != saving.size -> str(R.string.ui_saved_to_gallery)
                    // more names than this would not fit in the message
                    musicNames.size <= 2 -> str(R.string.audio_saved_as, musicNames.joinToString("\n"))
                    else -> str(R.string.audio_saved_count, musicNames.size)
                }
            )
        }
    }

    /** The name audio from [message] is saved under: who sent it, then [fileName] if it has one. */
    private suspend fun audioNameFor(message: ChatMessage, fileName: String?): String {
        val sender = if (message.isMine) session.ownMentionName()
            // a channel's posts carry no sender of their own
            else message.senderName.ifBlank { chatTitle.first }
        val voice = fileName == null && message.media?.type != MediaType.AUDIO
        return audioSaveName(
            sender, fileName, str(if (voice) R.string.ui_voice_note else R.string.ui_audio), message.timestamp
        )
    }

    /** The name the opened view-once voice note is saved under. */
    internal suspend fun viewOnceAudioName(): String =
        viewOnceMessage?.let { audioNameFor(it, null) } ?: str(R.string.ui_voice_note)

    // ---- media visibility ----
    val mediaVisibleForAll = settingsRepo.observeBoolean(MEDIA_VISIBILITY_KEY, false)
    fun chatMediaVisibility(chatJid: String) = settingsRepo.observeString(chatMediaVisibilityKey(chatJid))
    fun setChatMediaVisibility(chatJid: String, choice: String) {
        viewModelScope.launch { settingsRepo.setString(chatMediaVisibilityKey(chatJid), choice) }
    }

    fun deleteForMe(ids: Set<String>) { session.deleteForMe(ids.toList()); clearSelection() }

    fun deleteForEveryone(msgs: List<ChatMessage>) {
        session.deleteForEveryone(currentChatJid, msgs.map { RevokeTarget(it.messageId, it.senderJid, it.isMine) })
        clearSelection()
    }

    fun forward(ids: Set<String>, chats: List<String>) { session.forwardMessages(ids.toList(), chats); clearSelection() }

    fun pin(m: ChatMessage, secs: Long) {
        val chat = currentChatJid
        clearSelection()
        viewModelScope.launch(Dispatchers.IO) {
            if (db.messageDao().countPinned(chat, System.currentTimeMillis()) >= MAX_PINS) {
                _toasts.tryEmit(str(R.string.ui_you_can_pin_up_to_x, MAX_PINS))
                return@launch
            }
            session.pinMessage(chat, m.messageId, m.senderJid, m.isMine, secs)
        }
    }

    fun unpin(m: ChatMessage) {
        clearSelection()
        session.unpinMessage(currentChatJid, m.messageId, m.senderJid, m.isMine)
    }

    fun observeInfo(messageId: String): kotlinx.coroutines.flow.Flow<List<InfoRow>> =
        combine(db.receiptDao().observe(messageId), db.contactDao().observeAll()) { receipts, contacts ->
            val names = contacts.associate { it.jid to it.name }
            receipts.filter { it.jid != OPENED_BY_ME }.map { r ->
                val saved = names[r.jid]?.takeIf { it.isNotBlank() && !PhoneFormatter.isPhoneLike(it) }
                InfoRow(r.jid, saved ?: PhoneFormatter.format(getApplication(), r.jid), r.deliveredAt, r.readAt, r.playedAt)
            }
        }.flowOn(Dispatchers.Default)

}
