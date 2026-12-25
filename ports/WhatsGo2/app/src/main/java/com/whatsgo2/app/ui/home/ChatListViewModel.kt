package com.whatsgo2.app.ui.home

import com.whatsgo2.app.ui.chat.formatClock
import com.whatsgo2.app.core.nameMentions
import com.whatsgo2.app.core.mentionNumbers
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.Flow
import com.whatsgo2.app.core.POLL_MESSAGE_TYPE
import com.whatsgo2.app.core.SYSTEM_MESSAGE_TYPE
import com.whatsgo2.app.R
import com.whatsgo2.app.core.ViewOnceKind
import com.whatsgo2.app.ui.chat.bubbleLabelRes

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.whatsgo2.app.core.PhoneFormatter
import com.whatsgo2.app.core.ChatSession
import com.whatsgo2.app.core.db.AppDatabase
import com.whatsgo2.app.core.db.ContactEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import com.whatsgo2.app.ui.chat.models.MessageStatus
import com.whatsgo2.app.ui.chat.models.ReplyKind
import com.whatsgo2.app.data.SettingsRepository
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

private const val TYPING_TIMEOUT_MS = 7_000L
private const val MAX_PINNED = 3

private data class TypingPreview(
    val chatKey: String,
    val senderJid: String,
    val audio: Boolean,
    val token: Long,
    val startedAtMs: Long
)

@OptIn(FlowPreview::class)
class ChatListViewModel(
    app: Application,
    private val db: AppDatabase,
    private val session: ChatSession,
    private val settingsRepo: SettingsRepository
) : AndroidViewModel(app) {
    private fun str(id: Int, vararg args: Any): String = getApplication<Application>().getString(id, *args)

    /** Percent of the first history sync done, null when none is running. */
    val historyProgress: kotlinx.coroutines.flow.StateFlow<Int?> = session.historyProgress

    /** Address-book contacts on WhatsApp, with profile photos where known. */
    suspend fun newChatContacts(): List<NewChatContact> {
        val contacts = session.chatableContacts()
        val photos = contacts.map { it.first }.chunked(500).flatMap { db.contactDao().avatarsFor(it) }.associate { it.jid to it.avatarPath }
        return contacts.map { (jid, name) -> NewChatContact(jid, name, photos[jid]) }
    }

    suspend fun lookUpPhoneNumber(phone: String): String? = session.lookUpPhoneNumber(phone)
    fun requestAvatarRefresh(jid: String) = session.requestAvatarRefresh(jid)
    suspend fun previewChannel(link: String) = session.previewChannel(link)
    suspend fun followChannel(jid: String) = session.followChannel(jid)
    suspend fun createChannel(name: String, description: String, picturePath: String?) =
        session.createChannel(name, description, picturePath)
    fun logout(onComplete: (Boolean) -> Unit) = session.logout(onComplete)

    private val nameCache = ConcurrentHashMap<String, String>()
    private val missCache = ConcurrentHashMap<String, Long>()
    private val missTtlMs = 30_000L
    // the first read goes straight through; only later changes are gathered up
    private val summariesFlow = db.messageDao().observeChatSummaries()
        .debounceAfterFirst(200)
        .shareIn(viewModelScope, SharingStarted.Eagerly, 1)
    private val contactsFlow = db.contactDao().observeAll()
        .debounceAfterFirst(200)
        .shareIn(viewModelScope, SharingStarted.Eagerly, 1)
    /** Profile photos by chat address, kept up to date as they are fetched. */
    val contactAvatars: StateFlow<Map<String, String>> = contactsFlow
        .map { list -> list.mapNotNull { c -> c.avatarPath?.let { c.jid to it } }.toMap() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    private val _chats = MutableStateFlow<List<ChatItem>>(emptyList())
    val chats: StateFlow<List<ChatItem>> = _chats.asStateFlow()
    private val _chatsLoaded = MutableStateFlow(false)
    /** False until the stored chats have been read, when an empty list doesn't yet mean none. */
    val chatsLoaded: StateFlow<Boolean> = _chatsLoaded.asStateFlow()
    private val _channelsLoaded = MutableStateFlow(false)
    val channelsLoaded: StateFlow<Boolean> = _channelsLoaded.asStateFlow()
    val unreadChats: StateFlow<List<ChatItem>> = chats
        .map { list -> list.filter { it.unread > 0 && !it.isChannel } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val channels: StateFlow<List<ChatItem>> = combine(
        db.channelDao().observeAll(),
        summariesFlow,
        contactsFlow,
        settingsRepo.observeBoolean("anti_delete_messages", false)
    ) { chans, sums, contacts, antiDelete ->
        val sumBy = sums.associateBy { it.chatJid }
        val avatarBy = contacts.associate { it.jid to it.avatarPath }
        chans.map { ch ->
            val s = sumBy[ch.jid]
            val gone = s?.isDeleted == true && !antiDelete
            val icon = s?.takeUnless { gone }?.let { previewIcon(it.mediaType) }
            ChatItem(
                id = ch.jid,
                name = ch.name,
                // a post without a caption is named by its kind
                lastMessage = s?.let { it.lastMessage.ifBlank { mediaLabel(it.mediaType, it.mediaSeconds).orEmpty() } }
                    ?: ch.description.ifBlank { str(R.string.ui_tap_to_view) },
                previewIcon = icon,
                timestampMs = (s?.timestamp ?: 0L) * 1000L,
                unread = s?.unread ?: 0,
                isChannel = true,
                avatarPath = avatarBy[ch.jid],
                lastMessageDeleted = antiDelete && s?.isDeleted == true
            ) to (s?.timestamp ?: 0L)
        }.sortedByDescending { it.second }.map { it.first }
    }.onEach { _channelsLoaded.value = true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val liveTypingState = MutableStateFlow<Map<String, TypingPreview>>(emptyMap())
    private val livePresenceState = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val chatStatesFlow = db.chatStateDao().observeAll()
        .shareIn(viewModelScope, SharingStarted.Eagerly, 1)
    private val liveFlow = combine(liveTypingState, livePresenceState) { t, p -> t to p }
    private val _archivedChats = MutableStateFlow<List<ChatItem>>(emptyList())
    val archivedChats: StateFlow<List<ChatItem>> = _archivedChats.asStateFlow()

    init {
        viewModelScope.launch {
            session.events.collect { event ->
                when (event) {
                    is com.whatsgo2.app.core.LoginEvent.ChatPresenceUpdated -> {
                        val chatKey = presenceKey(event.chatJid)
                        val isGroup = event.chatJid.endsWith("@g.us")
                        val key = if (isGroup) "$chatKey|${presenceKey(event.senderJid)}" else chatKey
                        if (event.state == "composing") {
                            val token = System.nanoTime()
                            liveTypingState.update {
                                it + (key to TypingPreview(
                                    chatKey = chatKey,
                                    senderJid = event.senderJid,
                                    audio = event.media == "audio",
                                    token = token,
                                    startedAtMs = System.currentTimeMillis()
                                ))
                            }
                            launch {
                                kotlinx.coroutines.delay(TYPING_TIMEOUT_MS)
                                liveTypingState.update { m -> if (m[key]?.token == token) m - key else m }
                            }
                        } else if (event.state == "paused") {
                            liveTypingState.update { it - key }
                        }
                    }
                    is com.whatsgo2.app.core.LoginEvent.PresenceUpdated -> {
                        val key = presenceKey(event.senderJid)
                        // repeated "still online" pings are common; only a real change re-maps the list
                        livePresenceState.update { if (it[key] == event.online) it else it + (key to event.online) }
                    }
                    else -> Unit
                }
            }
        }

        viewModelScope.launch {
            val baseChats = combine(
                summariesFlow,
                contactsFlow,
                settingsRepo.observeBoolean("anti_delete_messages", false),
                chatStatesFlow
            ) { allSummaries, contacts, antiDelete, states ->
                val summaries = allSummaries.filter { !it.chatJid.endsWith("@newsletter") }
                val byJid = contacts.associateBy { it.jid }
                val messageChats = summaries.map { s -> toChatItem(s, byJid[s.chatJid], antiDelete) }
                val messageJids = summaries.mapTo(HashSet()) { it.chatJid }
                val orphanGroups = contacts.asSequence()
                    .filter { it.jid.endsWith("@g.us") && it.jid !in messageJids }
                    .sortedBy { it.name.lowercase() }
                    .map { contact ->
                        ChatItem(
                            id = contact.jid,
                            name = contact.name.ifBlank { contact.jid.substringBefore("@") },
                            lastMessage = str(R.string.ui_tap_to_view), unread = 0,
                            isGroup = true, avatarPath = contact.avatarPath
                        )
                    }.toList()
                val stateBy = states.associateBy { it.chatJid }
                val list = (messageChats + orphanGroups)
                    .map { chat ->
                        val state = stateBy[chat.id]
                        chat.copy(
                            isPinned = state?.isPinned == true,
                            pinnedAt = state?.pinnedAt ?: 0L,
                            isArchived = state?.isArchived == true
                        )
                    }.sortedWith(
                        compareByDescending<ChatItem> { it.isPinned }
                            .thenByDescending { if (it.isPinned) it.pinnedAt else 0L }
                    )
                list to byJid
            }.distinctUntilChanged().flowOn(Dispatchers.Default)
            combine(baseChats, liveFlow) { (base, byJid), (typingMap, presenceMap) ->
                val typingByChat = typingMap.values.groupBy { it.chatKey }
                base.map { item ->
                    val key = presenceKey(item.id)
                    val typers = typingByChat[key].orEmpty().filter { item.timestampMs < it.startedAtMs }
                    val typingText = if (typers.isEmpty()) null else typingLabel(typers, item.isGroup, byJid)
                    item.copy(
                        lastMessage = typingText ?: item.lastMessage,
                        lastStatus = if (typingText != null) null else item.lastStatus,
                        isTyping = typingText != null,
                        previewIcon = item.previewIcon.takeIf { typingText == null },
                        isOnline = presenceMap[key] == true
                    )
                }
            }.distinctUntilChanged().flowOn(Dispatchers.Default).collect { list ->
                _chats.value = list.filter { !it.isArchived }
                _archivedChats.value = list.filter { it.isArchived }
                _chatsLoaded.value = true
            }
        }
    }

    private suspend fun toChatItem(
        s: com.whatsgo2.app.core.db.ChatSummary,
        contact: ContactEntity?,
        antiDeleteEnabled: Boolean
    ): ChatItem {
        val isGroup = s.chatJid.endsWith("@g.us")
        val saved = contact?.name?.takeIf { it.isNotBlank() }
        val name = when {
            saved != null && PhoneFormatter.isPhoneLike(saved) ->
                withContext(Dispatchers.Default) { PhoneFormatter.format(getApplication(), s.chatJid) }
            saved != null -> saved
            else -> resolveName(s.chatJid)
        }.let { if (!isGroup && !s.chatJid.endsWith("@newsletter") && isOwnChat(s.chatJid)) str(R.string.ui_x_you, it) else it }

        val viewOnce = ViewOnceKind.fromWireType(s.mediaType)
        val raw = when {
            s.isDeleted && !antiDeleteEnabled ->
                if (s.fromMe) str(R.string.ui_you_deleted_this_message) else str(R.string.ui_this_message_was_deleted)
            // the symbol before it already says view once
            viewOnce != null -> str(viewOnce.bubbleLabelRes())
            else -> mediaLabel(s.mediaType, s.mediaSeconds) ?: s.lastMessage
        }
        val icon = if (s.isDeleted && !antiDeleteEnabled) null else previewIcon(s.mediaType)
        val numbers = mentionNumbers(raw)
        val body = if (numbers.isEmpty()) raw else nameMentions(raw, numbers.associateWith {
            val who = session.mentioned(it, s.chatJid)
            if (who.isMe) session.ownMentionName() else who.name
        })

        val lastText = when {
            !isGroup || s.mediaType == SYSTEM_MESSAGE_TYPE -> body
            s.fromMe -> str(R.string.ui_you_x, body)
            else -> {
                val who = s.senderName?.takeIf { it.isNotBlank() && !PhoneFormatter.isPhoneLike(it) }
                    ?: withContext(Dispatchers.Default) { PhoneFormatter.format(getApplication(), s.senderJid) }
                "$who: $body"
            }
        }

        val lastStatus = if (s.fromMe) when (s.status) {
            "read" -> MessageStatus.READ
            "delivered" -> MessageStatus.DELIVERED
            "sending" -> MessageStatus.SENDING
            else -> MessageStatus.SENT
        } else null

        return ChatItem(
            id = s.chatJid,
            name = name,
            lastMessage = lastText,
            timestampMs = s.timestamp * 1000L,
            unread = s.unread,
            isOnline = false,
            isGroup = isGroup,
            avatarPath = contact?.avatarPath,
            lastStatus = lastStatus,
            lastMessageDeleted = antiDeleteEnabled && s.isDeleted,
            // the words it belongs to end the preview, after any "Name: "
            previewIcon = icon?.copy(at = (lastText.length - body.length).coerceAtLeast(0))
        )
    }

    private fun mediaLabel(type: String?, seconds: Long? = null): String? = when (type) {
        "image" -> str(R.string.ui_photo)
        "video", "" -> str(R.string.ui_video)
        // a voice note says how long it is: "Voice message (0:08)"
        "voice" -> seconds?.takeIf { it > 0 }
            ?.let { str(R.string.ui_voice_message_length, formatClock(it)) } ?: str(R.string.ui_voice_message)
        "audio" -> str(R.string.ui_audio)
        "sticker" -> str(R.string.ui_sticker)
        "document" -> str(R.string.ui_document)
        else -> null
    }

    private fun previewIcon(type: String?): PreviewIcon? {
        if (ViewOnceKind.fromWireType(type) != null) return PreviewIcon(0, viewOnce = true)
        val kind = when (type) {
            "image" -> ReplyKind.IMAGE
            "video", "" -> ReplyKind.VIDEO
            "voice" -> ReplyKind.VOICE
            "audio" -> ReplyKind.AUDIO
            "sticker" -> ReplyKind.STICKER
            "document" -> ReplyKind.DOCUMENT
            POLL_MESSAGE_TYPE -> ReplyKind.POLL
            else -> return null
        }
        return PreviewIcon(0, kind)
    }

    private var ownUser = ""

    private fun isOwnChat(jid: String): Boolean {
        if (ownUser.isBlank()) {
            ownUser = runCatching { session.ownJID().substringBefore(":").substringBefore("@") }.getOrDefault("")
        }
        return ownUser.isNotBlank() && ownUser == jid.substringBefore(":").substringBefore("@")
    }

    private suspend fun resolveName(jid: String): String {
        nameCache[jid]?.let { return it }

        val missAt = missCache[jid]
        if (missAt != null && System.currentTimeMillis() - missAt < missTtlMs) {
            return withContext(Dispatchers.Default) { PhoneFormatter.format(getApplication(), jid) }
        }

        db.contactDao().getName(jid)?.takeIf { it.isNotBlank() }?.let {
            nameCache[jid] = it
            return it
        }

        val isGroup = jid.endsWith("@g.us")
        val fetched = withContext(Dispatchers.IO) {
            runCatching {
                if (isGroup) session.groupName(jid) else session.contactName(jid)
            }.getOrNull()
        }?.takeIf { it.isNotBlank() }

        if (fetched != null && !PhoneFormatter.isPhoneLike(fetched)) {
            nameCache[jid] = fetched
            missCache.remove(jid)
            db.contactDao().insertNameIfAbsent(jid, fetched)
            return fetched
        }

        missCache[jid] = System.currentTimeMillis()
        return withContext(Dispatchers.Default) { PhoneFormatter.format(getApplication(), jid) }
    }

    private suspend fun typingLabel(
        typers: List<TypingPreview>,
        isGroup: Boolean,
        byJid: Map<String, ContactEntity>
    ): String {
        val action = if (typers.all { it.audio }) str(R.string.ui_recording_audio) else str(R.string.ui_typing)
        if (!isGroup) return action
        val names = typers.sortedBy { it.startedAtMs }
            .map { typerName(it.senderJid, byJid) }
            .distinct()
        return when (names.size) {
            0 -> action
            1 -> "${names[0]} is $action"
            2 -> str(R.string.ui_x_and_x_are_x, names[0], names[1], action)
            else -> str(R.string.ui_x_people_are_x, names.size, action)
        }
    }

    private suspend fun typerName(jid: String, byJid: Map<String, ContactEntity>): String {
        val saved = byJid[jid]?.name?.takeIf { it.isNotBlank() && !PhoneFormatter.isPhoneLike(it) }
            ?: nameCache[jid]
        if (saved != null) return saved.trim()
        return if (jid.endsWith("@lid")) str(R.string.ui_someone)
        else withContext(Dispatchers.Default) { PhoneFormatter.format(getApplication(), jid) }
    }

    private fun presenceKey(jid: String): String =
        jid.substringBefore(":").substringBefore("@")


    fun setPinned(jids: Set<String>, pin: Boolean): Boolean {
        if (pin) {
            val pinned = _chats.value.filter { it.isPinned }.map { it.id }.toSet()
            if ((pinned + jids).size > MAX_PINNED) return false
        }
        session.setChatPinned(jids, pin)
        return true
    }
    fun setArchived(jids: Set<String>, archived: Boolean) = session.setChatArchived(jids, archived)
    fun deleteChats(jids: Set<String>) = session.deleteChats(jids)
}

/** Like debounce, without holding back the first value. */
@OptIn(FlowPreview::class)
private fun <T> Flow<T>.debounceAfterFirst(millis: Long): Flow<T> =
    withIndex().debounce { if (it.index == 0) 0L else millis }.map { it.value }
