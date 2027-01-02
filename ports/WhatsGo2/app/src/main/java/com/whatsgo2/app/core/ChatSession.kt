package com.whatsgo2.app.core

import com.whatsgo2.app.core.crash.CrashLog
import kotlinx.coroutines.CoroutineExceptionHandler
import com.whatsgo2.app.ui.chat.LinkPreview
import com.whatsgo2.app.core.db.LinkPreviewEntity
import android.util.Base64
import com.whatsgo2.app.core.db.OWN_REACTOR
import com.whatsgo2.app.core.db.PollVoteEntity

import com.whatsgo2.app.core.db.ReactionEntity
import com.whatsgo2.app.core.db.StickerReactionEntity

import kotlinx.coroutines.flow.SharedFlow

import kotlinx.coroutines.flow.MutableSharedFlow

import com.whatsgo2.app.data.media.generateVideoThumbnail

import com.whatsgo2.app.data.media.generateImageThumbnail

import com.whatsgo2.app.core.db.GroupInfoEntity
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.CoroutineStart
import com.whatsgo2.app.R
import android.content.Context
import java.io.File
import java.io.IOException
import android.util.Log
import androidx.room.withTransaction
import com.whatsgo2.app.core.db.ParkedMessageEntity
import com.whatsgo2.app.core.ingest.DurableWriter
import com.whatsgo2.app.core.ingest.decodeParked
import com.whatsgo2.app.core.ingest.encodeParked
import com.whatsgo2.app.core.ingest.isStorageFailure
import com.whatsgo2.app.core.call.CallAudioBridge
import com.whatsgo2.app.core.db.AppDatabase
import com.whatsgo2.app.core.db.EditHistoryEntity
import com.whatsgo2.app.core.db.ContactEntity
import com.whatsgo2.app.core.db.MessageEntity
import com.whatsgo2.app.core.db.StatusEntity
import com.whatsgo2.app.core.db.StatusViewerEntity
import com.whatsgo2.app.core.db.StickerEntity
import com.whatsgo2.app.data.media.getAudioDuration
import com.whatsgo2.app.ui.chat.models.ReplyPreview
import engine.Client
import com.whatsgo2.app.engine.LegacyLoginCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.cancel
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import com.whatsgo2.app.core.background.BACKGROUND_MESSAGES_KEY
import com.whatsgo2.app.core.background.PUSH_MESSAGES_KEY
import com.whatsgo2.app.push.PushSetup
import com.whatsgo2.app.core.background.MessageNotifications
import com.whatsgo2.app.ui.home.OpenChat
import com.whatsgo2.app.core.db.UnreadMessageRef
import com.whatsgo2.app.core.HistorySyncService
import com.whatsgo2.app.data.SettingsRepository
import com.whatsgo2.app.data.keepingLocalState
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

import kotlinx.coroutines.Job
import kotlin.time.Duration.Companion.milliseconds

import com.whatsgo2.app.ui.user.data.ProfileLocalEdits

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async

import com.whatsgo2.app.core.call.CallVideoBridge
import com.whatsgo2.app.BuildConfig
import com.whatsgo2.app.data.MessageRepository
import com.whatsgo2.app.data.StatusRepository
import com.whatsgo2.app.data.ContactRepository
import com.whatsgo2.app.engine.EngineGateway
import com.whatsgo2.app.engine.encodeMediaRef

sealed class LoginEvent {
    data object Idle : LoginEvent()
    data class QrReady(val payload: String) : LoginEvent()
    data class PairingReady(val code: String) : LoginEvent()
    data object Connected : LoginEvent()
    data class LoggedOut(val reason: String) : LoginEvent()
    data class Error(val message: String) : LoginEvent()
    data class OwnNameUpdated(val name: String) : LoginEvent()
    data class OwnAboutUpdated(val about: String) : LoginEvent()
    data class OwnAvatarChanged(val removed: Boolean) : LoginEvent()
    data class ChatPresenceUpdated(val chatJid: String, val senderJid: String, val state: String, val media: String) : LoginEvent()
    data class PresenceUpdated(val senderJid: String, val online: Boolean, val lastSeen: Long) : LoginEvent()
    /**
     * An incoming call offer. [ring] is false for offers that should only be logged: ones that
     * arrived late (offline sync) and group voice chats. [timestamp] is the offer time in seconds.
     */
    data class IncomingCall(
        val callId: String, val peerJid: String, val isVideo: Boolean,
        val groupJid: String = "", val isGroup: Boolean = false,
        val timestamp: Long = System.currentTimeMillis() / 1000, val ring: Boolean = true
    ) : LoginEvent()
    data class CallStateChanged(val callId: String, val phase: String) : LoginEvent()
    data class CallEnded(val callId: String, val reason: String) : LoginEvent()
    data class PictureChanged(val jid: String, val removed: Boolean) : LoginEvent()

    data class CallVideoState(val callId: String, val active: Boolean, val upgrade: Boolean, val orientation: Int, val raw: Int) : LoginEvent()
    data class CallReaction(val callId: String, val emoji: String, val senderJid: String, val removed: Boolean) : LoginEvent()
    data class CallParticipants(val callId: String, val json: String) : LoginEvent()
    data class CallPeerMuted(val callId: String, val muted: Boolean) : LoginEvent()
}

data class EngineConnectionState(val state: String, val reason: String = "")

class RevokeTarget(val messageId: String, val senderJid: String, val fromMe: Boolean)
/** Receipts taken from the history sync; the engine sends these kinds. */
private const val HISTORY_READ = "read_history"
private const val HISTORY_DELIVERED = "delivered_history"
private const val LINKED_AT_KEY = "linked_at"
/** Matches channelInvitePrefix in the engine. */
private const val CHANNEL_INVITE_PREFIX = "\u0000channel_admin_invite\u0000"
private const val STATUS_TTL_MS = 24L * 60 * 60 * 1000

private const val HISTORY_RANGE_KEY = "history_range"

private const val GONE_STICKER_KEY = "gone_sticker:"
/** How long a sticker stays hidden before its links are tried once more. */
private const val GONE_STICKER_MEMORY_MS = 7L * 24 * 60 * 60 * 1000

/** How many older messages to ask the phone for at a time. */
private const val OLDER_PAGE = 50

/** Setting: label forwarded messages "Forwarded", as WhatsApp does. On unless turned off. */
const val FORWARDED_LABEL_KEY = "forwarded_label"

enum class StickerReactResult { SENT, FULL, FAILED }

private const val PUSH_IDLE_MILLIS = 5_000L

/** How many sticker reactions WhatsApp allows on one message. */
private const val MAX_STICKER_REACTIONS = 10

class ChatSession(
    dbPath: String,
    context: Context,
    private val http: okhttp3.OkHttpClient,
    private val onWiped: (ChatSession) -> Unit
) {

    private val appContext = context.applicationContext
    private val mediaDir = File(appContext.filesDir, "media").apply { mkdirs() }
    private val viewOnceDir = File(mediaDir, "view_once").apply { deleteRecursively() }
    private val _events = kotlinx.coroutines.flow.MutableSharedFlow<LoginEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    val events: kotlinx.coroutines.flow.SharedFlow<LoginEvent> = _events.asSharedFlow()
    private val _authState = MutableStateFlow<LoginEvent>(LoginEvent.Idle)
    val authState: StateFlow<LoginEvent> = _authState.asStateFlow()
    private val _connectionState = MutableStateFlow(EngineConnectionState("disconnected"))
    val connectionState: StateFlow<EngineConnectionState> = _connectionState.asStateFlow()

    private val db = AppDatabase.get(context)

    /** Finished calls, newest first. Written by CallManager. */
    val callLog get() = db.callLogDao()
    val voicemails get() = db.voicemailDao()
    /** An unexpected error in one piece of background work is recorded, not fatal. */
    private val errors = CoroutineExceptionHandler { _, error -> CrashLog.logUncaught(appContext, "ChatSession", error) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + errors)
    /** Group changes in the order the engine reported them. */
    private val groupChanges = Channel<Triple<String, String, Long>>(Channel.UNLIMITED)
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + errors)
    private val wipeMutex = Mutex()
    private val userLogoutStarted = AtomicBoolean(false)
    private var wiped = false

    private class Incoming(
        val entity: MessageEntity,
        val chatJid: String,
        val senderJid: String,
        val fromMe: Boolean,
        val pushName: String
    )

    private data class IncomingStatus(
        val id: String,
        val senderJid: String,
        val senderName: String,
        val timestamp: Long,
        val fromMe: Boolean,
        val mediaType: String,
        val text: String,
        val backgroundColor: Long,
        val url: String,
        val directPath: String,
        val mediaKey: ByteArray,
        val fileEncSHA256: ByteArray,
        val fileSHA256: ByteArray,
        val fileLength: Long,
        val mimetype: String,
        val thumbnail: ByteArray
    )


    private sealed class Op {
        class Msg(val m: Incoming) : Op()
        class ContactName(val jid: String, val name: String) : Op()
        class Status(val id: String, val status: String) : Op()
        class StatusMsg(val s: IncomingStatus) : Op()
        class StatusViewed(val statusId: String, val viewerJid: String) : Op()
        class StatusRevoked(val id: String) : Op()
        class HistoryChat(val chatJid: String, val name: String, val unread: Int) : Op()
        class ChatRead(val chatJid: String, val ts: Long) : Op()
        /** Queued behind a history part's messages, so reaching it means they are saved. */
        class HistoryApplied(val percent: Int) : Op()
        data object OfflineDone : Op()
        /** Queued behind one message's events; answered once they are stored. */
        class Commit(val token: Long) : Op()
        data object EventLost : Op()

        class Revoke(val id: String) : Op()
        class Pin(val id: String, val pinned: Boolean, val at: Long, val exp: Long) : Op()
        class Forwarded(val id: String) : Op()
        class Edit(val chatJid: String, val id: String, val senderJid: String, val fromMe: Boolean, val text: String) : Op()
        class Reaction(val id: String, val reactor: String, val emoji: String, val ts: Long) : Op()
        class StickerReaction(val reaction: StickerReactionEntity) : Op()
        class PollVote(val vote: PollVoteEntity) : Op()
        class Receipt(val id: String, val jid: String, val kind: String, val ts: Long) : Op() {
            val isHistory: Boolean get() = kind == HISTORY_READ || kind == HISTORY_DELIVERED
        }
        class ChatState(val jid: String, val kind: String, val value: Boolean, val ts: Long) : Op()
        class ChatAction(val jid: String, val id: String, val kind: String, val ts: Long) : Op()
    }

    private val ops = Channel<Op>(Channel.UNLIMITED)
    /** Cuts the batching pause short: the engine waits for this message before sending more. */
    private val commitQueued = Channel<Unit>(Channel.CONFLATED)
    /** Set when something could not be put on disk since the last commit. Ops consumer only. */
    private var unsaved = false
    private val _storageBlocked = MutableStateFlow(false)
    /** True while incoming data cannot be saved, for example because the phone is full. */
    val storageBlocked: StateFlow<Boolean> = _storageBlocked.asStateFlow()
    private val writer = DurableWriter(
        isStorageFailure = ::isStorageFailure,
        onBlocked = { _storageBlocked.value = it },
        onFailure = { Log.w("ChatSession", "storing incoming data failed", it) }
    )
    private val avatarRefreshQueue = Channel<String>(Channel.UNLIMITED)
    private val avatarQueued: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val stickerDownloading: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val statusDownloading: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val _failedStickers = MutableStateFlow<Set<String>>(emptySet())
    /** Panel stickers that couldn't be fetched; they are tried again only when asked. */
    val failedStickers: StateFlow<Set<String>> = _failedStickers.asStateFlow()
    private val _goneStickers = MutableStateFlow<Set<String>>(emptySet())
    /** Panel stickers whose files can no longer be had; the panel leaves them out. */
    val goneStickers: StateFlow<Set<String>> = _goneStickers.asStateFlow()

    private val retrying: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val subscribed: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    @Volatile private var watchedJid: String? = null
    private val presenceMutex = kotlinx.coroutines.sync.Mutex()

    private val presenceOnline = AtomicBoolean(false)
    private val connected = AtomicBoolean(false)
    private var presenceJob: kotlinx.coroutines.Job? = null
    private val appForeground = AtomicBoolean(false)
    private val prefs = appContext.getSharedPreferences("whatsgo2_sync", Context.MODE_PRIVATE)
    private val settingsRepo = SettingsRepository(appContext)

    /** Chats and statuses read while read receipts were off, whose senders have not been told. */
    val pendingReceipts = PendingReceipts(PreferencesReceiptsStore(prefs))

    private val _uploadProgress = MutableStateFlow<Map<String, Int>>(emptyMap())
    val uploadProgress: StateFlow<Map<String, Int>> = _uploadProgress.asStateFlow()

    /** Media downloads in flight: message id -> percent (0 until the first bytes arrive). */
    private val _downloadProgress = MutableStateFlow<Map<String, Int>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, Int>> = _downloadProgress.asStateFlow()
    /** Size in bytes of each download in [downloadProgress], where the message says. */
    val downloadSizes = ConcurrentHashMap<String, Long>()
    /** The same for the uploads in [uploadProgress]. */
    val uploadSizes = ConcurrentHashMap<String, Long>()
    /** Engine download name (path relative to the media dir) -> message id, for progress events. */
    private val downloadNames = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val viewOnceDownloads = ConcurrentHashMap<String, String>()
    private val viewOnceSavedDir = File(mediaDir, VIEW_ONCE_SAVED_DIR)
    /** One save at a time per message, so opening one that is being saved waits for it. */
    private val viewOnceSaveLocks = ConcurrentHashMap<String, Mutex>()
    /** Held while a finished download is recorded, so cleanup can't delete it in between. */
    private val viewOnceFiles = Mutex()
    private val downloadSlots = kotlinx.coroutines.sync.Semaphore(3)
    private val cancelledDownloads = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>())
    private val cancelledUploads: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private val fetchStarted = AtomicBoolean(false)

    private val _historyProgress = MutableStateFlow<Int?>(null)
    val historyProgress: StateFlow<Int?> = _historyProgress

    private val _historyImport = MutableStateFlow(HistoryImport())
    val historyImport: StateFlow<HistoryImport> = _historyImport.asStateFlow()
    private val importedChats: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** When linking began, in seconds. Anything older arrives as history. */
    private val linkedAt: Long get() = prefs.getLong(LINKED_AT_KEY, 0L)

    // ---- mentions and group invites ----
    private val mentionCache = ConcurrentHashMap<String, Mentioned>()

    /**
     * Who "@[number]" stands for: your saved name for them, else theirs, else their number.
     * [groupJid] is the group it was said in, whose member list can tie a hidden id to a number.
     */
    suspend fun mentioned(number: String, groupJid: String = ""): Mentioned =
        mentionCache[number] ?: withContext(Dispatchers.IO) {
            var found = lookUpMention(number, groupJid)
            if (!found.known && groupJid.endsWith("@g.us") && fetchGroupInfo(groupJid) != null) {
                found = lookUpMention(number, groupJid)
            }
            // an unknown one is looked up again later, when more may be known
            found.also { if (it.known) mentionCache[number] = it }
        }

    private suspend fun lookUpMention(number: String, groupJid: String): Mentioned {
        val found = runCatching { org.json.JSONObject(client.resolveMentionJSON(number)) }.getOrNull()
        val jid = found?.optString("jid").orEmpty().ifBlank { "$number@lid" }
        fun named(name: String?) = name?.takeIf { it.isNotBlank() && !PhoneFormatter.isPhoneLike(it) }
        val name = named(db.contactDao().getName(jid))
            ?: named(found?.optString("name"))
            ?: named(db.groupInfoDao().get(groupJid)?.let(::decodeGroupInfo)
                ?.members?.firstOrNull { it.jid == jid }?.name)
            // a hidden id isn't a phone number, so it can't be shown as one
            ?: PhoneFormatter.format(appContext, jid).takeUnless { jid.endsWith("@lid") }
        return Mentioned(
            number, jid, name ?: appContext.getString(R.string.ui_unknown),
            isMe = found?.optBoolean("me") == true, known = name != null
        )
    }

    suspend fun contactAvatar(jid: String): String? = db.contactDao().getByJid(jid)?.avatarPath

    /** Who wrote a group message, or null while the engine cannot say. */
    suspend fun groupSender(jid: String): GroupSender? = withContext(Dispatchers.IO) {
        runCatching {
            val o = org.json.JSONObject(client.getSenderJSON(jid))
            GroupSender(o.optString("name"), o.optBoolean("saved"), o.optString("phone"))
        }.getOrNull()
    }

    /** The mention card for the author of a message, whose full address is already known. */
    suspend fun member(jid: String, groupJid: String): Mentioned {
        if (jid.endsWith("@lid")) return mentioned(userOf(jid), groupJid)
        val sender = groupSender(jid)
        val name = db.contactDao().getName(jid)?.takeIf { it.isNotBlank() && !PhoneFormatter.isPhoneLike(it) }
            ?: sender?.name?.takeIf { it.isNotBlank() }
            ?: PhoneFormatter.format(appContext, jid)
        return Mentioned(userOf(jid), jid, name, isMe = false)
    }

    suspend fun groupInvite(code: String): Result<GroupInvite> = withContext(Dispatchers.IO) {
        runCatching {
            val o = org.json.JSONObject(client.getGroupInviteJSON(code))
            GroupInvite(
                code = code, jid = o.getString("jid"), name = o.optString("name"),
                description = o.optString("description"), members = o.optInt("members"),
                approval = o.optBoolean("approval"), joined = o.optBoolean("joined"),
                pictureUrl = o.optString("pictureUrl")
            )
        }.onFailure { Log.w("ChatSession", "group invite lookup failed: ${it.message}") }
    }

    /** Joins the group, or asks to. Runs on the session scope so closing the sheet doesn't stop it. */
    suspend fun joinGroupInvite(invite: GroupInvite): Result<Unit> = scope.async(Dispatchers.IO) {
        runCatching {
            client.joinGroupInvite(invite.code)
            if (!invite.approval) {
                if (invite.name.isNotBlank()) db.contactDao().upsertName(invite.jid, invite.name)
                fetchGroupInfo(invite.jid)
                enqueueAvatar(invite.jid)
            }
            Unit
        }.onFailure { Log.w("ChatSession", "joining by invite failed: ${it.message}") }
    }.await()

    data class PresenceInfo(val online: Boolean, val lastSeen: Long)
    private val presenceCache = ConcurrentHashMap<String, PresenceInfo>()

    private fun presenceKey(jid: String) = jid.substringBefore(":").substringBefore("@")

    private val callback = object : LegacyLoginCallback {
        override fun onQrCode(payload: String) { _events.tryEmit(LoginEvent.QrReady(payload)) }
        override fun onPairingCode(code: String) { _events.tryEmit(LoginEvent.PairingReady(code)) }
        override fun onConnected() {
            connected.set(true)
			_connectionState.value = EngineConnectionState("connected")
            presenceOnline.set(false);
            _authState.value = LoginEvent.Connected
            subscribed.clear()
            HistorySyncService.markConnected()
            refreshPresence()
            savePendingViewOnce()
            if (!pushSyncing.get() && fetchStarted.compareAndSet(false, true)) {
                runPostConnectTasks()
                scope.launch {
                    if (db.stickerDao().hasFavoritesMissingHash()) {
                        runCatching { client.refreshFavoriteStickers() }
                            .onFailure { Log.w("ChatSession", "favorite sticker refresh failed", it) }
                    }
                }
            }
        }
        override fun onOwnName(name: String) {
            _events.tryEmit(LoginEvent.OwnNameUpdated(name))
            // Save it now: Profile settings may not be open to hear the event.
            if (name.isNotBlank() && !ProfileLocalEdits.isEdited(appContext, ProfileLocalEdits.Field.NAME)) {
                scope.launch {
                    runCatching { db.profileDao().insertIfAbsent(); db.profileDao().updateName(name) }
                        .onFailure { Log.w("ChatSession", "saving own name failed", it) }
                }
            }
        }
        override fun onOwnAbout(about: String) { _events.tryEmit(LoginEvent.OwnAboutUpdated(about)) }
        override fun onOwnAvatarChanged(pictureID: String, removed: Boolean) {
            forgetOwnAvatar()
            _events.tryEmit(LoginEvent.OwnAvatarChanged(removed))
        }
        override fun onPictureChanged(jid: String, pictureID: String, removed: Boolean) {
            scope.launch { handlePictureChanged(jid, removed) }
        }
        override fun onLoggedOut(reason: String) {
            connected.set(false)
			_connectionState.value = EngineConnectionState("logged_out", reason)
            fetchStarted.set(false)
            presenceOnline.set(false)
            subscribed.clear()
            if (!userLogoutStarted.get()) cleanupScope.launch {
                repeat(3) { attempt ->
                    try {
                        wipeLocalData(reason)
                        return@launch
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("ChatSession", "server logout cleanup attempt ${attempt + 1} failed", e)
                        delay(1000)
                    }
                }
                _events.tryEmit(LoginEvent.Error("Could not clear local data after logout"))
            }
        }
        override fun onError(msg: String) { _events.tryEmit(LoginEvent.Error(msg)) }
        override fun onConnectionState(state: String, reason: String) {
            _connectionState.value = EngineConnectionState(state, reason)
            if (state == "banned" || state == "client_outdated" || state == "connection_failed") {
                _events.tryEmit(LoginEvent.Error("$state: $reason"))
            }
        }
        override fun onMessageStatus(messageID: String, status: String) { ops.trySend(Op.Status(messageID, status)) }

        override fun onGroupChange(groupJID: String, changeJSON: String, timestamp: Long) {
            groupChanges.trySend(Triple(groupJID, changeJSON, timestamp))
        }

        override fun onDownloadProgress(name: String, percent: Long) {
            val id = downloadNames[name] ?: return
            _downloadProgress.update { if (it.containsKey(id)) it + (id to percent.toInt()) else it }
        }

        override fun onUploadProgress(localID: String, percent: Long) {
            if (localID in cancelledUploads) return
            _uploadProgress.update { if (it.containsKey(localID)) it + (localID to percent.toInt()) else it }
        }

        override fun onOfflineSyncPreview(total: Long, messages: Long, notifications: Long, receipts: Long) {
            if (!pushSyncing.get()) HistorySyncService.startOffline(appContext, messages.toInt())
        }

        override fun onOfflineSyncCompleted(count: Long) {
            ops.trySend(Op.OfflineDone)
        }

        override fun onChannelEvent(kind: String, jid: String) {
            scope.launch { syncChannels() }
        }

        override fun onContactName(jid: String, name: String) {
            mentionCache.clear()
            ops.trySend(Op.ContactName(jid, name))
        }

        override fun onChatRead(chatJid: String, timestamp: Long) {
            ops.trySend(Op.ChatRead(chatJid, timestamp))
        }

        override fun onChatPresence(chatJid: String, senderJid: String, state: String, media: String) {
            _events.tryEmit(LoginEvent.ChatPresenceUpdated(chatJid, senderJid, state, media))
        }

        override fun onPresence(senderJid: String, online: Boolean, lastSeen: Long) {
            val key = presenceKey(senderJid)
            val prevSeen = presenceCache[key]?.lastSeen ?: prefs.getLong("last_seen_$key", 0L)
            val seen = if (lastSeen > 0L) lastSeen else prevSeen
            if (lastSeen > 0L) prefs.edit().putLong("last_seen_$key", lastSeen).apply()
            presenceCache[key] = PresenceInfo(online, seen)
            _events.tryEmit(LoginEvent.PresenceUpdated(senderJid, online, lastSeen))
        }

        override fun onIncomingCall(
            callId: String, peerJid: String, isVideo: Boolean,
            groupJid: String, isGroup: Boolean, timestamp: Long, ring: Boolean
        ) {
            com.whatsgo2.app.core.call.CallManager.onEngineEvent(
                LoginEvent.IncomingCall(callId, peerJid, isVideo, groupJid, isGroup, timestamp, ring)
            )
        }


        override fun onCallStateChanged(callId: String, phase: String) {
            com.whatsgo2.app.core.call.CallManager.onEngineEvent(LoginEvent.CallStateChanged(callId, phase))
        }

        override fun onCallAudioFrame(callId: String, pcm: ByteArray) {
            if (com.whatsgo2.app.core.call.CallManager.isCurrentCall(callId)) CallAudioBridge.playbackFrame(pcm)
        }

        override fun onCallEnded(callId: String, reason: String) {
            com.whatsgo2.app.core.call.CallManager.onEngineEvent(LoginEvent.CallEnded(callId, reason))
        }

        override fun onCallVideoFrame(callID: String, senderJID: String, orientation: Long, data: ByteArray) {
            if (com.whatsgo2.app.core.call.CallManager.isCurrentCall(callID))
                CallVideoBridge.onRemoteFrame(senderJID, orientation.toInt(), data)
        }
        override fun onCallVideoState(callID: String, active: Boolean, upgrade: Boolean, orientation: Long, raw: Long) {
            com.whatsgo2.app.core.call.CallManager.onEngineEvent(LoginEvent.CallVideoState(callID, active, upgrade, orientation.toInt(), raw.toInt()))
        }
        override fun onCallKeyframeRequest(callID: String) {
            if (com.whatsgo2.app.core.call.CallManager.isCurrentCall(callID)) CallVideoBridge.requestKeyFrame()
        }
        override fun onCallPeerMuted(callID: String, muted: Boolean) { com.whatsgo2.app.core.call.CallManager.onEngineEvent(LoginEvent.CallPeerMuted(callID, muted)) }
        override fun onCallReaction(callID: String, emoji: String, senderJID: String, removed: Boolean) {
            com.whatsgo2.app.core.call.CallManager.onEngineEvent(LoginEvent.CallReaction(callID, emoji, senderJID, removed))
        }
        override fun onCallParticipants(callID: String, participantsJSON: String) {
            com.whatsgo2.app.core.call.CallManager.onEngineEvent(LoginEvent.CallParticipants(callID, participantsJSON))
        }

        override fun onMessage(
            chatJid: String, senderJid: String, messageId: String, text: String,
            timestamp: Long, fromMe: Boolean, quotedId: String, quotedText: String,
            senderPushName: String, quotedSenderJid: String
        ) {
            saveReceivedLinkPreview(messageId)
            ops.trySend(
                Op.Msg(
                    Incoming(
                        MessageEntity(
                            messageId = messageId, chatJid = chatJid, senderJid = senderJid,
                            text = readableText(text), timestamp = timestamp, fromMe = fromMe, isRead = fromMe,
                            quotedId = quotedId.ifBlank { null },
                            quotedText = quotedText.ifBlank { null },
                            quotedSenderJid = quotedSenderJid.ifBlank { null }
                        ),
                        chatJid, senderJid, fromMe, senderPushName
                    )
                )
            )
        }

        override fun onHistoryContact(jid: String, name: String) {
            scope.launch { db.contactDao().insertNameIfAbsent(jid, name) }
        }

        override fun onHistoryChat(chatJid: String, name: String, unreadCount: Long) {
            HistorySyncService.report(_historyProgress.value, chatDone = true)
            ops.trySend(Op.HistoryChat(chatJid, name, unreadCount.toInt()))
        }

        override fun onHistorySync(syncType: String, progress: Long) {
            // older messages fetched for one chat: not part of the first sync's progress
            if (syncType == "ON_DEMAND") { _olderArrived.tryEmit(Unit); return }
            _historyProgress.update { advanceHistoryProgress(it, progress) }
            HistorySyncService.report(_historyProgress.value)
            if (progress in 0L..100L) ops.trySend(Op.HistoryApplied(progress.toInt()))
        }

        override fun onMediaMessage(
            chatJid: String, senderJid: String, messageId: String,
            mediaType: String, caption: String, timestamp: Long, fromMe: Boolean,
            url: String, directPath: String,
            mediaKey: ByteArray?, fileEncSHA256: ByteArray?, fileSHA256: ByteArray?,
            fileLength: Long, mimetype: String, thumbnail: ByteArray?,
            quotedId: String, quotedText: String, quotedSenderJid: String,
            senderPushName: String, seconds: Long
        ) {
            ops.trySend(Op.Msg(
                Incoming(
                    MessageEntity(
                        messageId = messageId, chatJid = chatJid, senderJid = senderJid,
                        text = if (ViewOnceKind.fromWireType(mediaType) != null) "" else caption, timestamp = timestamp, fromMe = fromMe, isRead = fromMe,
                        quotedId = quotedId.ifBlank { null },
                        quotedText = quotedText.ifBlank { null },
                        quotedSenderJid = quotedSenderJid.ifBlank { null },
                        mediaType = mediaType,
                        mediaCaption = caption.ifBlank { null },
                        mediaMimetype = mimetype,
                        mediaUrl = url,
                        mediaDirectPath = directPath,
                        mediaKey = mediaKey ?: ByteArray(0),
                        mediaFileEncSha256 = fileEncSHA256 ?: ByteArray(0),
                        mediaFileSha256 = fileSHA256 ?: ByteArray(0),
                        mediaFileLength = fileLength,
                        mediaThumbnail = thumbnail?.takeIf { it.isNotEmpty() },
                        mediaSeconds = seconds.takeIf { it > 0 },
                        mediaLocalPath = null
                    ),
                    chatJid, senderJid, fromMe, senderPushName
                )
            ))
        }

        override fun onDocumentMessage(
            chatJid: String, senderJid: String, messageId: String,
            caption: String, fileName: String, timestamp: Long, fromMe: Boolean,
            url: String, directPath: String,
            mediaKey: ByteArray?, fileEncSHA256: ByteArray?, fileSHA256: ByteArray?,
            fileLength: Long, mimetype: String,
            quotedId: String, quotedText: String, quotedSenderJid: String,
            senderPushName: String
        ) {
            ops.trySend(Op.Msg(
                Incoming(
                    MessageEntity(
                        messageId = messageId, chatJid = chatJid, senderJid = senderJid,
                        text = caption, timestamp = timestamp, fromMe = fromMe, isRead = fromMe,
                        quotedId = quotedId.ifBlank { null },
                        quotedText = quotedText.ifBlank { null },
                        quotedSenderJid = quotedSenderJid.ifBlank { null },
                        mediaType = "document",
                        mediaCaption = caption.ifBlank { null },
                        mediaMimetype = mimetype,
                        mediaUrl = url,
                        mediaDirectPath = directPath,
                        mediaKey = mediaKey ?: ByteArray(0),
                        mediaFileEncSha256 = fileEncSHA256 ?: ByteArray(0),
                        mediaFileSha256 = fileSHA256 ?: ByteArray(0),
                        mediaFileLength = fileLength,
                        mediaFileName = fileName.ifBlank { "Document" },
                        mediaLocalPath = null
                    ),
                    chatJid, senderJid, fromMe, senderPushName
                )
            ))
        }

        override fun onAudioMessage(
            chatJid: String, senderJid: String, messageId: String,
            timestamp: Long, fromMe: Boolean, url: String, directPath: String,
            mediaKey: ByteArray?, fileEncSHA256: ByteArray?, fileSHA256: ByteArray?,
            fileLength: Long, mimetype: String, seconds: Long, ptt: Boolean, waveform: ByteArray?,
            quotedId: String, quotedText: String, quotedSenderJid: String, senderPushName: String
        ) {
            ops.trySend(Op.Msg(
                Incoming(
                    MessageEntity(
                        messageId = messageId, chatJid = chatJid, senderJid = senderJid,
                        text = "", timestamp = timestamp, fromMe = fromMe, isRead = fromMe,
                        quotedId = quotedId.ifBlank { null },
                        quotedText = quotedText.ifBlank { null },
                        quotedSenderJid = quotedSenderJid.ifBlank { null },
                        mediaType = if (ptt) "voice" else "audio",
                        mediaMimetype = mimetype,
                        mediaUrl = url,
                        mediaDirectPath = directPath,
                        mediaKey = mediaKey ?: ByteArray(0),
                        mediaFileEncSha256 = fileEncSHA256 ?: ByteArray(0),
                        mediaFileSha256 = fileSHA256 ?: ByteArray(0),
                        mediaFileLength = fileLength,
                        mediaSeconds = seconds,
                        mediaWaveform = waveform?.takeIf { ptt && it.isNotEmpty() }
                    ),
                    chatJid, senderJid, fromMe, senderPushName
                )
            ))
        }

        override fun onStickerMessage(
            chatJid: String, senderJid: String, messageId: String, timestamp: Long, fromMe: Boolean,
            url: String, directPath: String, mediaKey: ByteArray?, fileEncSHA256: ByteArray?, fileSHA256: ByteArray?,
            fileLength: Long, mimetype: String, animated: Boolean, width: Long, height: Long,
            quotedId: String, quotedText: String, quotedSenderJid: String, senderPushName: String
        ) {
            val sound = runCatching { client.takeStickerSound(messageId) }.getOrNull()?.takeIf { it.isNotEmpty() }
            ops.trySend(Op.Msg(Incoming(MessageEntity(
                messageId = messageId, chatJid = chatJid, senderJid = senderJid, text = "", timestamp = timestamp,
                fromMe = fromMe, isRead = fromMe, quotedId = quotedId.ifBlank { null }, quotedText = quotedText.ifBlank { null },
                quotedSenderJid = quotedSenderJid.ifBlank { null }, mediaType = "sticker", mediaMimetype = mimetype,
                mediaUrl = url, mediaDirectPath = directPath, mediaKey = mediaKey ?: ByteArray(0),
                mediaFileEncSha256 = fileEncSHA256 ?: ByteArray(0), mediaFileSha256 = fileSHA256 ?: ByteArray(0),
                mediaFileLength = fileLength, mediaAnimated = animated,
                stickerAudio = sound
            ), chatJid, senderJid, fromMe, senderPushName)))
            if (!fromMe) saveSticker(url, directPath, mediaKey, fileEncSHA256, fileSHA256, fileLength, mimetype, animated, width, height, false, sound)
        }

        override fun onStickerReupload(
            url: String, directPath: String, mediaKey: ByteArray?, fileEncSHA256: ByteArray?,
            fileSHA256: ByteArray?, fileLength: Long
        ) = stickerReuploaded(url, directPath, mediaKey, fileEncSHA256, fileSHA256, fileLength)

        override fun onFavoriteSticker(
            url: String, directPath: String, mediaKey: ByteArray?, fileEncSHA256: ByteArray?,
            fileLength: Long, mimetype: String, animated: Boolean, width: Long, height: Long, fileSHA256: ByteArray?
        ) = saveSticker(url, directPath, mediaKey, fileEncSHA256, fileSHA256, fileLength, mimetype, animated, width, height, true)

        override fun onStatusMessage(
            statusID: String, senderJID: String, senderName: String, timestamp: Long,
            fromMe: Boolean, mediaType: String, text: String, backgroundColor: Long,
            url: String, directPath: String, mediaKey: ByteArray?, fileEncSHA256: ByteArray?,
            fileSHA256: ByteArray?, fileLength: Long, mimetype: String, thumbnail: ByteArray?
        ) {
            ops.trySend(
                Op.StatusMsg(
                    IncomingStatus(
                        id = statusID,
                        senderJid = senderJID,
                        senderName = senderName,
                        timestamp = timestamp,
                        fromMe = fromMe,
                        mediaType = mediaType,
                        text = text,
                        backgroundColor = backgroundColor,
                        url = url,
                        directPath = directPath,
                        mediaKey = mediaKey ?: ByteArray(0),
                        fileEncSHA256 = fileEncSHA256 ?: ByteArray(0),
                        fileSHA256 = fileSHA256 ?: ByteArray(0),
                        fileLength = fileLength,
                        mimetype = mimetype,
                        thumbnail = thumbnail ?: ByteArray(0)
                    )
                )
            )
        }

        override fun onStatusViewed(statusID: String, viewerJID: String) {
            ops.trySend(Op.StatusViewed(statusID, viewerJID))
        }
        override fun onMessageRevoked(chatJID: String, messageID: String, byJID: String) {
            if (chatJID == "status@broadcast") ops.trySend(Op.StatusRevoked(messageID))
            else ops.trySend(Op.Revoke(messageID))
        }
        override fun onMessagePinned(chatJID: String, messageID: String, pinned: Boolean, pinnedAt: Long, expiresAt: Long) {
            ops.trySend(Op.Pin(messageID, pinned, pinnedAt, expiresAt))
        }
        override fun onCommitRequest(token: Long) {
            if (ops.trySend(Op.Commit(token)).isSuccess) commitQueued.trySend(Unit)
            else client.confirmStored(token, false)
        }
        override fun onEventLost() { ops.trySend(Op.EventLost) }
        override fun onMessageForwarded(messageID: String) { ops.trySend(Op.Forwarded(messageID)) }
        override fun onMessageEdited(chatJID: String, messageID: String, senderJID: String, fromMe: Boolean, text: String, timestamp: Long) {
            ops.trySend(Op.Edit(chatJID, messageID, senderJID, fromMe, text))
        }
        override fun onMessageReaction(chatJID: String, messageID: String, reactorJID: String, fromMe: Boolean, emoji: String, timestamp: Long) {
            ops.trySend(Op.Reaction(messageID, if (fromMe) OWN_REACTOR else reactorJID, emoji, timestamp))
        }
        override fun onStickerReaction(
            chatJID: String, targetID: String, reactionID: String, reactorJID: String, timestamp: Long, fromMe: Boolean,
            url: String, directPath: String, mediaKey: ByteArray, fileEncSHA256: ByteArray, fileSHA256: ByteArray,
            fileLength: Long, mimetype: String, animated: Boolean, width: Long, height: Long
        ) {
            val sound = runCatching { client.takeStickerSound(reactionID) }.getOrNull()?.takeIf { it.isNotEmpty() }
            if (fileEncSHA256.isEmpty()) return
            saveSticker(url, directPath, mediaKey, fileEncSHA256, fileSHA256, fileLength, mimetype, animated, width, height, false, sound, fetch = true)
            ops.trySend(Op.StickerReaction(StickerReactionEntity(
                reactionID, targetID, if (fromMe) OWN_REACTOR else reactorJID, fileEncSHA256.toHex(), timestamp, sound
            )))
        }
        override fun onPollMessage(
            chatJID: String, senderJID: String, messageID: String, question: String, options: String,
            selectableCount: Long, timestamp: Long, fromMe: Boolean, quotedID: String, quotedText: String,
            quotedSenderJID: String, senderPushName: String
        ) {
            ops.trySend(Op.Msg(
                Incoming(
                    MessageEntity(
                        messageId = messageID, chatJid = chatJID, senderJid = senderJID,
                        text = question, timestamp = timestamp, fromMe = fromMe, isRead = fromMe,
                        quotedId = quotedID.ifBlank { null },
                        quotedText = quotedText.ifBlank { null },
                        quotedSenderJid = quotedSenderJID.ifBlank { null },
                        mediaType = POLL_MESSAGE_TYPE,
                        pollOptions = options,
                        pollSelectable = selectableCount.toInt()
                    ),
                    chatJID, senderJID, fromMe, senderPushName
                )
            ))
        }
        override fun onPollVote(chatJID: String, pollID: String, voterJID: String, fromMe: Boolean, selectedHashes: String, timestamp: Long) {
            ops.trySend(Op.PollVote(PollVoteEntity(pollID, if (fromMe) OWN_REACTOR else voterJID, selectedHashes, timestamp)))
        }

        override fun onContactMessage(
            chatJID: String, senderJID: String, messageID: String, displayName: String, vcard: String,
            timestamp: Long, fromMe: Boolean, quotedID: String, quotedText: String, quotedSenderJID: String, senderPushName: String
        ) {
            ops.trySend(Op.Msg(Incoming(MessageEntity(
                messageId = messageID, chatJid = chatJID, senderJid = senderJID, text = vcard,
                timestamp = timestamp, fromMe = fromMe, isRead = fromMe,
                quotedId = quotedID.ifBlank { null }, quotedText = quotedText.ifBlank { null }, quotedSenderJid = quotedSenderJID.ifBlank { null },
                mediaType = "contact", mediaFileName = displayName.ifBlank { "Contact" }, mediaCaption = displayName.ifBlank { null }
            ), chatJID, senderJID, fromMe, senderPushName)))
        }

        override fun onLocationMessage(
            chatJID: String, senderJID: String, messageID: String, latitude: Double, longitude: Double, name: String, address: String,
            url: String, timestamp: Long, fromMe: Boolean, live: Boolean, expiresAt: Long,
            quotedID: String, quotedText: String, quotedSenderJID: String, senderPushName: String
        ) {
            val label = listOf(name, address).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "$latitude,$longitude" }
            val body = buildString {
                append(latitude); append(','); append(longitude)
                if (name.isNotBlank()) append("\n").append(name)
                if (address.isNotBlank()) append("\n").append(address)
                if (url.isNotBlank()) append("\n").append(url)
            }
            ops.trySend(Op.Msg(Incoming(MessageEntity(
                messageId = messageID, chatJid = chatJID, senderJid = senderJID, text = body,
                timestamp = timestamp, fromMe = fromMe, isRead = fromMe,
                quotedId = quotedID.ifBlank { null }, quotedText = quotedText.ifBlank { null }, quotedSenderJid = quotedSenderJID.ifBlank { null },
                mediaType = if (live) "live_location" else "location", mediaFileName = label,
                mediaCaption = name.ifBlank { address }, mediaMimetype = if (live) "location/live" else "location/static",
                mediaSeconds = expiresAt.takeIf { it > 0 }
            ), chatJID, senderJID, fromMe, senderPushName)))
        }

        override fun onUnsupportedMessage(
            chatJID: String, senderJID: String, messageID: String, kind: String,
            timestamp: Long, fromMe: Boolean, quotedID: String, quotedText: String, quotedSenderJID: String, senderPushName: String
        ) {
            ops.trySend(Op.Msg(Incoming(MessageEntity(
                messageId = messageID, chatJid = chatJID, senderJid = senderJID,
                text = appContext.getString(R.string.unsupported_message, kind.ifBlank { "unknown" }),
                timestamp = timestamp, fromMe = fromMe, isRead = fromMe,
                quotedId = quotedID.ifBlank { null }, quotedText = quotedText.ifBlank { null }, quotedSenderJid = quotedSenderJID.ifBlank { null },
                mediaType = "unsupported", mediaFileName = kind
            ), chatJID, senderJID, fromMe, senderPushName)))
        }
        override fun onReceiptInfo(messageID: String, jid: String, kind: String, timestamp: Long) {
            ops.trySend(Op.Receipt(messageID, jid, kind, timestamp))
        }
        override fun onChatState(chatJID: String, kind: String, value: Boolean, timestamp: Long) {
            ops.trySend(Op.ChatState(chatJID, kind, value, timestamp))
        }
        override fun onChatAction(chatJID: String, messageID: String, kind: String, timestamp: Long) {
            ops.trySend(Op.ChatAction(chatJID, messageID, kind, timestamp))
        }
    }

    private val gateway = EngineGateway(
        dbPath, mediaDir.absolutePath, callback, scope, BuildConfig.DEBUG,
        previewFor = { db.linkPreviewDao().get(it) },
        prepareQuote = ::prepareQuote
    )
    private val client: Client = gateway.client
    private val messageRepository = MessageRepository(db, gateway, ::keepSentViewOnce) { chat, quoted -> replied(chat, quoted) }
    private val statusRepository = StatusRepository(db, appContext.filesDir)
    private val contactRepository = ContactRepository(db)

    init { com.whatsgo2.app.core.call.CallManager.attach(appContext, this) }

    init {

        scope.launch { loadGoneStickers() }
        scope.launch { runCatching { db.messageDao().failStaleSending() } }
        scope.launch { runCatching { db.messageDao().removeSecurityCodeNotices() } }
        scope.launch {
            viewOnceSavedDir.listFiles()?.filter { it.name.endsWith(VIEW_ONCE_PARTIAL_SUFFIX) }?.forEach { it.delete() }
            // turning the setting on also saves what arrived while it was off
            settingsRepo.observeBoolean(VIEW_ONCE_UNLIMITED_KEY, true).collect { unlimited ->
                if (unlimited) savePendingViewOnce()
                else {
                    // what you sent can be seen again only while the setting is on
                    db.messageDao().clearAllSentViewOncePayloads()
                    sweepViewOnceFiles()
                }
            }
        }
        scope.launch {
            settingsRepo.observeBoolean("anti_delete_messages", false).collect { sweepViewOnceFiles() }
        }
        scope.launch { settingsRepo.observeBoolean(PUSH_MESSAGES_KEY, false).collect(::setPushMode) }
        if (com.whatsgo2.app.push.PushSetup.supported) scope.launch {
            if (settingsRepo.getBoolean(BACKGROUND_MESSAGES_KEY)) {
                settingsRepo.setBoolean(BACKGROUND_MESSAGES_KEY, false)
                com.whatsgo2.app.core.background.ConnectionService.stop(context)
            }
        }
        scope.launch {
            kotlinx.coroutines.flow.combine(
                settingsRepo.observeBoolean(CALLS_ENABLED_KEY, false),
                settingsRepo.observeString(CALL_VM_MODE_KEY, CALL_RULE_OFF),
                connectionState
            ) { calls, vm, conn -> (calls || vm != CALL_RULE_OFF) && conn.state == "connected" }
                .distinctUntilChanged()
                .collect { ready -> if (ready) com.whatsgo2.app.push.PushSetup.enableForCalls(context, userAction = false) }
        }
        scope.launch { settingsRepo.observeBoolean(FAKE_VOICE_SECONDS_KEY, false).collect { fakeVoiceOn = it } }
        scope.launch {
            settingsRepo.observeString(FAKE_VOICE_SECONDS_VALUE_KEY, "").collect { fakeVoiceSeconds = parseFakeVoiceSeconds(it) }
        }
        scope.launch {
            combine(
                settingsRepo.observeString(CALL_REJECT_MODE_KEY, CALL_RULE_OFF),
                settingsRepo.observeStringSet(CALL_REJECT_USERS_KEY),
                settingsRepo.observeString(CALL_BUSY_MODE_KEY, CALL_RULE_OFF),
                settingsRepo.observeStringSet(CALL_BUSY_USERS_KEY)
            ) { rm, ru, bm, bu -> callRulesJson(CallRule(rm, ru), CallRule(bm, bu)) }
                .collect { json -> withContext(Dispatchers.IO) { runCatching { client.javaClass.getMethod("setCallRules", String::class.java).invoke(client, json) } } }
        }
        scope.launch {
            settingsRepo.observeBoolean(CALLS_ENABLED_KEY, false).collect { on ->
                callsEnabled = on
                runCatching { client.setCallsEnabled(on) }
            }
        }

        scope.launch {
            val batch = ArrayList<Incoming>(500)
            val history = ArrayList<Op.HistoryChat>()
            val statuses = ArrayList<Op.Status>()
            val contacts = ArrayList<Op.ContactName>()
            replayParked()
            for (first in ops) {
                var cur: Op? = first
                while (true) {
                  try {
                    if (cur is Op.Msg || cur is Op.Status || cur is Op.ContactName) {
                        if (!pushSyncing.get()) withTimeoutOrNull(250) { commitQueued.receive() }
                    }
                    while (cur != null) {
                        if (batch.size >= 500) flush(batch)
                        when (cur) {
                            is Op.HistoryChat -> history.add(cur)
                            is Op.ContactName -> contacts.add(cur)
                            is Op.HistoryApplied -> {
                                flush(batch); flushStatuses(statuses); flushContacts(contacts)
                                applyHistory(history)
                                val percent = cur.percent
                                _historyImport.update { it.copy(percent = maxOf(percent, it.percent ?: 0)) }
                            }
                            is Op.Status -> statuses.add(cur)
                            is Op.Msg -> {
                                batch.add(cur.m)
                                cur = ops.tryReceive().getOrNull()
                                if (batch.size >= 500) {
                                    flush(batch); flushStatuses(statuses); flushContacts(contacts)
                                }
                                continue
                            }
                            is Op.ChatRead -> {
                                flush(batch); flushStatuses(statuses); flushContacts(contacts)
                                applyHistory(history)
                                val read = cur
                                MessageNotifications.cancel(appContext, read.chatJid)
                                store("chat read") { db.messageDao().markChatReadUpTo(read.chatJid, read.ts) }
                            }
                            is Op.StatusMsg -> {
                                flush(batch)
                                val status = cur.s
                                store("status") { handleStatusMessage(status) }
                            }
                            is Op.StatusRevoked -> {
                                flush(batch)
                                val id = cur.id
                                store("status removal") { db.statusDao().markDeleted(id) }
                            }
                            is Op.StatusViewed -> {
                                flush(batch)
                                val viewer = StatusViewerEntity(
                                    key = "${cur.statusId}|${cur.viewerJid}",
                                    statusId = cur.statusId,
                                    viewerJid = cur.viewerJid,
                                    viewedAt = System.currentTimeMillis()
                                )
                                store("status viewer") { db.statusDao().insertViewer(viewer) }
                            }
                            is Op.Commit -> {
                                flush(batch); flushStatuses(statuses); flushContacts(contacts)
                                applyHistory(history)
                                commitQueued.tryReceive()
                                client.confirmStored(cur.token, !unsaved)
                                unsaved = false
                            }
                            Op.EventLost -> unsaved = true
                            Op.OfflineDone -> {
                                flush(batch); flushStatuses(statuses); flushContacts(contacts)
                                applyHistory(history)
                                HistorySyncService.finishOffline()
                                if (!pushSyncing.get()) scope.launch { syncGroupNames() }
                            }
                            is Op.Revoke -> {
                                flush(batch)
                                val id = cur.id
                                store("revoke") {
                                    // a deleted message must not stay readable in its notification
                                    if (!settingsRepo.getBoolean("anti_delete_messages", false)) {
                                        db.messageDao().getById(id)?.let { MessageNotifications.cancel(appContext, it.chatJid) }
                                    }
                                    db.messageDao().markDeleted(id, System.currentTimeMillis() / 1000)
                                    db.receiptDao().deleteFor(listOf(id))
                                    // a sticker reaction is taken back the same way as a message
                                    db.stickerReactionDao().remove(id)
                                    sweepViewOnceFiles()
                                }
                            }
                            is Op.Pin -> {
                                flush(batch)
                                val pin = cur
                                store("pin") {
                                    db.messageDao().setPinned(pin.id, pin.pinned, if (pin.pinned) pin.at * 1000 else 0L, pin.exp * 1000)
                                }
                            }
                            is Op.StickerReaction -> {
                                flush(batch)
                                val reaction = cur.reaction
                                store("sticker reaction") { db.stickerReactionDao().upsert(reaction) }
                            }
                            is Op.PollVote -> {
                                flush(batch)
                                val vote = cur.vote
                                store("poll vote") { applyPollVote(vote) }
                            }
                            is Op.Forwarded -> {
                                flush(batch)
                                val id = cur.id
                                store("forwarded mark") { db.messageDao().setForwarded(id) }
                            }
                            is Op.Edit -> {
                                flush(batch)
                                val edit = cur
                                store("edit") { applyIncomingEdit(edit) }
                            }
                            is Op.Reaction -> {
                                // history brings many together: one write for the run
                                val run = arrayListOf<Op.Reaction>(cur)
                                var next = ops.tryReceive().getOrNull()
                                while (next is Op.Reaction && run.size < 1000) {
                                    run.add(next)
                                    next = ops.tryReceive().getOrNull()
                                }
                                val dao = db.reactionDao()
                                writer.writeAll(run, write = { part ->
                                    db.withTransaction {
                                        for (r in part) {
                                            val old = dao.get(r.id, r.reactor)
                                            // reactions can arrive out of order: an older one never replaces a newer
                                            if (old == null || old.timestamp <= r.ts) {
                                                if (r.emoji.isEmpty()) dao.remove(r.id, r.reactor)
                                                else dao.upsert(ReactionEntity(r.id, r.reactor, r.emoji, r.ts))
                                            }
                                        }
                                    }
                                }, reject = { r, e -> Log.e("ChatSession", "reaction to ${r.id} not stored", e) })
                                cur = next
                                continue
                            }
                            is Op.Receipt -> if (cur.isHistory) {
                                // history brings thousands of these together: one write for the run
                                val run = arrayListOf<Op.Receipt>(cur)
                                var next = ops.tryReceive().getOrNull()
                                while (next is Op.Receipt && next.isHistory && run.size < 1000) {
                                    run.add(next)
                                    next = ops.tryReceive().getOrNull()
                                }
                                // they only record who it reached; the phone already gave the ticks
                                writer.writeAll(run, write = { part ->
                                    db.withTransaction {
                                        for (r in part) db.receiptDao().upsert(
                                            r.id, r.jid, r.ts, if (r.kind == HISTORY_READ) r.ts else 0L, 0L
                                        )
                                    }
                                }, reject = { r, e -> Log.e("ChatSession", "receipt for ${r.id} not stored", e) })
                                cur = next
                                continue
                            } else {
                                val played = cur.kind == "played"
                                // a message sent from the phone may still be waiting in the batch
                                flush(batch)
                                val receipt = cur
                                store("receipt") {
                                    if (receipt.kind == "played_self") markOpenedByMe(receipt.id, receipt.ts)
                                    else db.receiptDao().upsert(
                                        receipt.id, receipt.jid, if (!played) receipt.ts else 0L,
                                        if (receipt.kind == "read") receipt.ts else 0L, if (played) receipt.ts else 0L
                                    )
                                }
                                val messageId = cur.id
                                // may ask the server for the members, so it runs outside this queue
                                scope.launch {
                                    runCatching { updateGroupTicks(messageId) }
                                        .onFailure { Log.w("ChatSession", "checking group receipts failed", it) }
                                }
                            }
                            is Op.ChatAction -> {
                                flush(batch)
                                val action = cur
                                store("chat action") { applyChatAction(action.jid, action.id, action.kind, action.ts) }
                            }
                            is Op.ChatState -> {
                                flush(batch)
                                val change = cur
                                store("chat state") {
                                    val d = db.chatStateDao()
                                    if (change.kind == "archive") {
                                        d.setArchived(change.jid, change.value)
                                        if (change.value) d.setPinned(change.jid, false, 0L)
                                    } else {
                                        d.setPinned(change.jid, change.value, if (change.value) change.ts * 1000 else 0L)
                                    }
                                }
                            }
                        }
                        cur = ops.tryReceive().getOrNull()
                    }
                    flush(batch); flushStatuses(statuses); flushContacts(contacts)
                    applyHistory(history)
                    break
                  } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    // writes retry or give up on their own; skip what failed rather than repeat it
                    Log.e("ChatSession", "ops failed", t)
                    unsaved = true
                    cur = ops.tryReceive().getOrNull()
                  }
                }
            }
        }

        scope.launch {
            for (jid in avatarRefreshQueue) {
                avatarQueued.remove(jid)
                if (jid.isBlank() ||
                    jid.endsWith("@broadcast") ||
                    jid.endsWith("@newsletter")
                ) continue

                val existing = runCatching { db.contactDao().getByJid(jid) }.getOrNull()
                val existingPath = existing?.avatarPath
                if (existingPath != null && File(existingPath).exists()) continue

                val lastTry = existing?.avatarUpdatedAt ?: 0L
                if (existingPath == null && lastTry > 0 &&
                    System.currentTimeMillis() - lastTry < 7L * 24 * 60 * 60 * 1000) continue

                runCatching {
                    // someone who isn't a saved contact, such as a status poster, has no row yet
                    db.contactDao().ensureRow(jid)
                    val url = client.getProfilePictureURL(jid)
                    if (url.isNullOrBlank()) {
                        db.contactDao().updateAvatarPath(jid, null)
                        return@runCatching
                    }
                    val file = writeAvatar(avatarDir("avatars"), jid, downloadBytes(url))
                    db.contactDao().updateAvatarPath(jid, file.absolutePath)
                }
            }
        }

        scope.launch {
            while (isActive) {
                runCatching { statusRepository.deleteExpired() }
                delay(60L * 60 * 1000)
            }
        }
    }

    private suspend fun handleStatusMessage(s: IncomingStatus) {
        val incoming = StatusEntity(
            id = s.id,
            senderJid = s.senderJid,
            senderName = s.senderName.ifBlank {
                if (s.fromMe) client.getOwnName().ifBlank { "You" }
                else runCatching { client.getContactName(s.senderJid) }.getOrDefault("")
            },
            timestamp = s.timestamp,
            fromMe = s.fromMe,
            mediaType = s.mediaType,
            text = s.text,
            backgroundColor = s.backgroundColor,
            url = s.url,
            directPath = s.directPath,
            mediaKey = s.mediaKey,
            fileEncSHA256 = s.fileEncSHA256,
            fileSHA256 = s.fileSHA256,
            fileLength = s.fileLength,
            mimetype = s.mimetype,
            thumbnail = s.thumbnail,
            localPath = null,
            viewed = s.fromMe,
            expiresAt = s.timestamp * 1000L + STATUS_TTL_MS
        )
        db.withTransaction {
            db.statusDao().upsert(incoming.keepingLocalState(db.statusDao().getById(s.id)))
        }
        if (!s.fromMe && settingsRepo.getBoolean("anti_delete_messages", false)) {
            db.statusDao().getById(s.id)?.let(::downloadStatusMedia)
        }
        if (!s.fromMe && s.senderName.isNotBlank()) {
            runCatching { db.contactDao().insertNameIfAbsent(s.senderJid, s.senderName) }
        }
    }

    private suspend fun applyIncomingEdit(edit: Op.Edit) {
        val message = db.messageDao().getById(edit.id) ?: return
        // only the author may change a message
        if (message.chatJid != edit.chatJid || message.fromMe != edit.fromMe) return
        if (!edit.fromMe && userOf(message.senderJid) != userOf(edit.senderJid)) return
        applyEdit(edit.id, edit.text)
    }

    /** Puts the new words in place, keeping the old ones where edit history is on. */
    private suspend fun applyEdit(messageId: String, text: String) {
        val keep = settingsRepo.getBoolean(EDIT_HISTORY_KEY, false)
        db.withTransaction {
            val old = if (keep) db.messageDao().getById(messageId)?.takeUnless { it.isDeleted } else null
            if (old != null) {
                val before = if (old.mediaType == null) old.text else old.mediaCaption.orEmpty()
                if (before != text) {
                    db.editHistoryDao().insert(
                        EditHistoryEntity(messageId = messageId, text = before, replacedAt = System.currentTimeMillis())
                    )
                }
            }
            db.messageDao().applyEdit(messageId, text)
        }
    }

    /**
     * Moves the ticks of your group message to double grey once every member has received it, and
     * to blue once every member has read it, or for audio, played it.
     */
    private suspend fun updateGroupTicks(messageId: String) {
        val message = db.messageDao().getById(messageId) ?: return
        if (!message.fromMe || !message.chatJid.endsWith("@g.us") || message.status == "read") return
        // an old member list could miss someone, so refresh it first; without one the ticks stay
        val saved = db.groupInfoDao().get(message.chatJid)
        val info = saved?.takeUnless(::isStale)?.let(::decodeGroupInfo)
            ?: fetchGroupInfo(message.chatJid) ?: return
        val dao = db.receiptDao()
        var rows = dao.forMessage(messageId)
        val isNew = nowSec() - message.timestamp <= SENT_TO_WINDOW_SEC
        if (isNew && rows.none { it.jid == SENT_TO_NOTED }) {
            db.withTransaction {
                for (jid in expectedRecipients(info.members, null) + SENT_TO_NOTED) dao.upsert(messageId, jid, 0L, 0L, 0L)
            }
            rows = dao.forMessage(messageId)
        }
        val sentTo = rows.mapTo(HashSet()) { it.jid }.takeIf { SENT_TO_NOTED in it }
        val joinedAt = dao.forMessage(joinedKey(message.chatJid)).associate { it.jid to it.deliveredAt }
        val expected = expectedRecipients(info.members, sentTo, joinedAt, message.timestamp)
        val playable = message.mediaType in PLAYABLE_TYPES
        val seen = rows.filter { if (playable) it.playedAt > 0 else it.readAt > 0 || it.playedAt > 0 }.map { it.jid }
        val reached = rows.filter { it.deliveredAt > 0 || it.readAt > 0 || it.playedAt > 0 }.map { it.jid }
        if (everyoneIn(expected, reached)) db.messageDao().markDeliveredByAll(messageId)
        if (everyoneIn(expected, seen)) db.messageDao().markSeenByAll(messageId)
    }

    /** Notes that this account played or opened a message it received, here or on another device. */
    internal suspend fun markOpenedByMe(messageId: String, timestamp: Long = nowSec()) {
        if (db.messageDao().getById(messageId)?.fromMe != false) return
        db.receiptDao().upsert(messageId, OPENED_BY_ME, 0L, 0L, timestamp)
    }

    private fun userOf(jid: String) = jid.substringBefore("@").substringBefore(":")

    private suspend fun applyHistory(list: ArrayList<Op.HistoryChat>) {
        if (list.isEmpty()) return
        writer.writeAll(list.toList(), write = { part ->
            db.withTransaction {
                for (h in part) {
                    if (h.name.isNotBlank()) db.contactDao().insertNameIfAbsent(h.chatJid, h.name)
                    // a later part of the history may not say how many are unread
                    if (h.unread >= 0) db.messageDao().applyHistoryUnread(h.chatJid, h.unread)
                    if (h.unread > 0) db.messageDao().markNewestUnread(h.chatJid, h.unread)
                }
            }
        }, reject = { _, e -> Log.e("ChatSession", "history state of a chat not stored", e) })
        list.forEach { importedChats.add(it.chatJid) }
        _historyImport.update { it.copy(chats = importedChats.size) }
        list.clear()
    }

    private suspend fun flushStatuses(list: ArrayList<Op.Status>) {
        if (list.isEmpty()) return
        writer.writeAll(list.toList(), write = { part ->
            db.withTransaction {
                for (s in part) {
                    when (s.status) {
                        "read_self" -> db.messageDao().markReadUpTo(s.id)
                        "delivered_to_all" -> db.messageDao().markDeliveredByAll(s.id)
                        "read_by_all" -> {
                            // group audio read but not played still reached everyone
                            db.messageDao().markDeliveredByAll(s.id)
                            db.messageDao().markReadByAll(s.id)
                        }
                        "played_by_all" -> db.messageDao().markSeenByAll(s.id)
                        else -> db.messageDao().advanceStatus(s.id, s.status)
                    }
                }
            }
        }, reject = { s, e -> Log.e("ChatSession", "status of ${s.id} not stored", e) })
        list.clear()
    }

    private suspend fun flushContacts(list: ArrayList<Op.ContactName>) {
        if (list.isEmpty()) return
        writer.writeAll(
            list.toList(),
            write = { part -> contactRepository.upsertNames(part.map { it.jid to it.name }) },
            reject = { _, e -> Log.e("ChatSession", "a contact name was not stored", e) }
        )
        list.clear()
    }

    /** One write that is waited for while storage fails, and skipped if it is itself refused. */
    private suspend fun store(what: String, write: suspend () -> Unit): Boolean {
        val error = writer.attempt(write) ?: return true
        Log.e("ChatSession", "$what not stored", error)
        return false
    }

    private suspend fun flush(batch: ArrayList<Incoming>) {
        if (batch.isEmpty()) return
        val pending = batch.toList()
        val parked = HashSet<Incoming>()
        writer.writeAll(pending, write = { persistIncoming(it) }, reject = { message, error ->
            parked.add(message)
            park(message, error)
        })
        batch.clear()
        val stored = pending.filterNot { it in parked }
        store("sender names") { saveNames(stored) }
        HistorySyncService.reportOffline(pending.size)
        countImported(stored)
    }

    private suspend fun park(message: Incoming, error: Throwable) {
        val id = message.entity.messageId
        Log.e("ChatSession", "message $id could not be stored; parking it", error)
        val parked = store("parked message $id") {
            db.parkedMessageDao().put(
                ParkedMessageEntity(id, encodeParked(message.entity, message.pushName), error.toString(), System.currentTimeMillis())
            )
        }
        if (!parked) unsaved = true
    }

    /** Tries parked messages again: an app update may have fixed what refused them. */
    private suspend fun replayParked() {
        val dao = db.parkedMessageDao()
        val ids = runCatching { dao.ids() }
            .onFailure { Log.w("ChatSession", "reading parked messages failed", it) }
            .getOrDefault(emptyList())
        for (id in ids) {
            try {
                val (entity, pushName) = decodeParked(dao.get(id)?.payload ?: continue)
                val message = Incoming(entity, entity.chatJid, entity.senderJid, entity.fromMe, pushName)
                persistIncoming(listOf(message))
                saveNames(listOf(message))
                dao.delete(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ChatSession", "parked message $id still cannot be stored", e)
            }
        }
    }

    /** Writes out, in your language, the messages the engine only describes. */
    private fun readableText(text: String): String {
        if (!text.startsWith(CHANNEL_INVITE_PREFIX)) return text
        val parts = text.removePrefix(CHANNEL_INVITE_PREFIX).split('\u0000')
        val invite = appContext.getString(R.string.channel_admin_invite, parts[0])
        val note = parts.getOrNull(1).orEmpty()
        return if (note.isBlank()) invite else "$invite\n\n$note"
    }

    private fun countImported(messages: List<Incoming>) {
        val before = linkedAt
        val older = messages.count { it.entity.timestamp < before }
        if (older > 0) _historyImport.update { it.copy(messages = it.messages + older) }
    }

    private suspend fun persistIncoming(messages: List<Incoming>) {
        val historyBefore = linkedAt
        val unlimitedViewOnce = settingsRepo.getBoolean(VIEW_ONCE_UNLIMITED_KEY, true)
        val arrived = ArrayList<Pair<MessageEntity, String>>()
        db.withTransaction {
            arrived.clear()
            val existing = db.messageDao()
                .localState(messages.map { it.entity.messageId })
                .associateBy { it.messageId }
            // posts of a channel this account runs are its own, whichever device wrote them
            val ownChannels = messages.map { it.entity.chatJid }.filter { it.endsWith("@newsletter") }.distinct()
                .filter { db.channelDao().getByJid(it)?.canPost == true }.toSet()
            val viewOnceIds = messages.asSequence().map { it.entity }
                .filter { ViewOnceKind.fromWireType(it.mediaType) != null }
                .map { it.messageId }
                .toSet()
            messages.forEach { incoming ->
                val original = incoming.entity
                val old = existing[original.messageId]
                val knownViewOnce = ViewOnceKind.fromWireType(old?.mediaType) != null || original.messageId in viewOnceIds
                val protected = original.protectRecoveredViewOnceMedia(knownViewOnce)
                // sent from another of your devices: kept only while view-once can be reopened
                val eraseOwn = !unlimitedViewOnce && protected.fromMe &&
                    ViewOnceKind.fromWireType(protected.mediaType) != null
                var e = if (eraseOwn) protected.withoutViewOncePayload() else protected
                // history starts out read, so no badge shows before its chat's unread count is applied
                if (e.timestamp < historyBefore && !e.chatJid.endsWith("@newsletter")) e = e.copy(isRead = true)
                if (e.chatJid in ownChannels || (e.chatJid.endsWith("@newsletter") && old?.fromMe == true)) {
                    e = e.copy(fromMe = true, isRead = true)
                }
                if (old == null && !e.fromMe && !e.isRead) arrived.add(e to incoming.pushName)
                when {
                    ViewOnceKind.isUnavailable(e.mediaType) -> db.messageDao().insertIgnore(e)
                    old == null -> db.messageDao().insert(e)
                    old.isDeleted || old.mediaType?.endsWith("_once_opened") == true -> Unit
                    e.mediaType == null -> Unit
                    else -> db.messageDao().insert(
                        e.copy(
                            isRead = old.isRead || e.isRead,
                            // keeps a saved view-once copy, unless it may no longer be seen again
                            mediaLocalPath = if (eraseOwn) null else old.mediaLocalPath ?: e.mediaLocalPath,
                            status = old.status,
                            isForwarded = e.isForwarded || old.isForwarded,
                            isPinned = old.isPinned, pinnedAt = old.pinnedAt, pinExpiresAt = old.pinExpiresAt,
                            stickerAudioPath = old.stickerAudioPath ?: e.stickerAudioPath,
                            stickerAudio = e.stickerAudio ?: old.stickerAudio,
                            // a resent original must not undo an edit
                            text = if (old.isEdited) old.text else e.text,
                            mediaCaption = if (old.isEdited) old.mediaCaption else e.mediaCaption,
                            isEdited = old.isEdited, editSource = old.editSource
                        )
                    )
                }
            }
        }
        saveInBackground(messages.map { it.entity }.filter {
            it.mediaType?.endsWith("_once") == true && it.mediaType != ViewOnceKind.TEXT.wireType
        }.map { it.messageId })
        // a failed notification must never make a stored message look unsaved
        runCatching { notifyArrived(arrived) }
            .onFailure { Log.w("ChatSession", "message notification failed: ${it.message}") }
    }

    private suspend fun notifyArrived(arrived: List<Pair<MessageEntity, String>>) {
        if (arrived.isEmpty() || appForeground.get()) return
        if (!settingsRepo.getBoolean(com.whatsgo2.app.core.background.CHAT_NOTIFICATIONS_KEY, true)) return
        if (!pushSyncing.get() && !settingsRepo.getBoolean(BACKGROUND_MESSAGES_KEY) &&
            !settingsRepo.getBoolean(PUSH_MESSAGES_KEY)
        ) return
        val oldest = nowSec() - 24 * 60 * 60
        for ((message, pushName) in arrived.sortedBy { it.first.timestamp }) {
            val chat = message.chatJid
            if (message.timestamp < oldest || chat.endsWith("@newsletter") || chat.endsWith("@broadcast") ||
                message.mediaType == "system" || db.chatStateDao().isArchived(chat)
            ) continue
            val sender = db.contactDao().getName(message.senderJid)?.takeIf { it.isNotBlank() }
                ?: pushName.ifBlank { message.senderJid.substringBefore('@') }
            val group = chat.endsWith("@g.us")
            val title = db.contactDao().getName(chat)?.takeIf { it.isNotBlank() }
                ?: if (group) appContext.getString(R.string.app_name) else sender
            val body = notificationBody(message)
            val picture = savedPicture(chat) ?: if (group) savedPicture(message.senderJid) else null
            MessageNotifications.show(appContext, chat, title, if (group) "$sender: $body" else body, picture)
            if (pushSyncing.get()) com.whatsgo2.app.push.PushLog.write(appContext, "notification posted")
        }
    }

    suspend fun openableChat(jid: String): OpenChat? = withContext(Dispatchers.IO) {
        if (!db.messageDao().hasChat(jid)) return@withContext null
        val name = db.contactDao().getName(jid)?.takeIf { it.isNotBlank() }
            ?: if (jid.endsWith("@g.us")) appContext.getString(R.string.app_name)
            else PhoneFormatter.format(appContext, jid)
        OpenChat(jid, name, savedPicture(jid))
    }

    private suspend fun savedPicture(jid: String): String? {
        cachedFullAvatar(jid)?.let { return it }
        val preview = db.contactDao().getByJid(jid)?.avatarPath?.takeIf { File(it).exists() }
        val full = withTimeoutOrNull(1_500L) { fetchFullAvatar(jid) }
        return full ?: preview
    }

    suspend fun qualityAvatar(jid: String): String? {
        cachedFullAvatar(jid)?.let { return it }
        val preview = db.contactDao().getByJid(jid)?.avatarPath?.takeIf { File(it).exists() }
        return runCatching { fetchFullAvatar(jid) }.getOrNull() ?: preview
    }

    /** What a notification says. View-once content is never shown in it. */
    private fun notificationBody(message: MessageEntity): String {
        val type = message.mediaType
        return appContext.getString(
            when {
                ViewOnceKind.fromWireType(type) != null -> R.string.attachment_view_once
                type == null -> return message.text
                type == POLL_MESSAGE_TYPE -> return appContext.getString(R.string.poll_notification, message.text)
                else -> {
                    message.mediaCaption?.takeIf { it.isNotBlank() }?.let { return it }
                    when (type) {
                        "image" -> R.string.ui_photo
                        "video" -> R.string.notification_video
                        "audio", "voice" -> R.string.notification_audio
                        "sticker" -> R.string.notification_sticker
                        "document" -> R.string.notification_document
                        else -> R.string.notification_message
                    }
                }
            }
        )
    }

    private fun savePendingViewOnce() {
        scope.launch {
            val keepDeleted = settingsRepo.getBoolean("anti_delete_messages", false)
            saveInBackground(db.messageDao().unsavedViewOnce(50, keepDeleted))
        }
    }

    /** Saves each attachment while unlimited viewing is on. A failure is retried on the next connection. */
    private fun saveInBackground(messageIds: List<String>) {
        if (messageIds.isEmpty()) return
        scope.launch {
            if (!settingsRepo.getBoolean(VIEW_ONCE_UNLIMITED_KEY, true)) return@launch
            for (id in messageIds) {
                downloadSlots.acquire()
                try {
                    saveViewOnce(id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("ChatSession", "view-once attachment not saved: ${e.message}")
                } finally {
                    downloadSlots.release()
                }
            }
        }
    }

    /** Keeps a copy of what you sent as view once, so you can open it again while the setting is on. */
    private suspend fun keepSentViewOnce(
        message: MessageEntity,
        id: String,
        commit: suspend (keep: Boolean, path: String?) -> Unit
    ) {
        val kind = ViewOnceKind.fromWireType(message.mediaType)
        if (kind == null || !settingsRepo.getBoolean(VIEW_ONCE_UNLIMITED_KEY, true)) return commit(false, null)
        if (kind == ViewOnceKind.TEXT) return commit(true, null)
        viewOnceFiles.withLock {
            val copy = withContext(Dispatchers.IO) {
                runCatching {
                    val source = File(checkNotNull(message.mediaLocalPath))
                    viewOnceSavedDir.mkdirs()
                    File(viewOnceSavedDir, safeFileName(id) + viewOnceFileSuffix(kind, message.mediaMimetype))
                        .also { source.copyTo(it, overwrite = true) }
                }.onFailure { Log.w("ChatSession", "sent view-once attachment not kept: ${it.message}") }.getOrNull()
            }
            commit(copy != null, copy?.path)
        }
    }

    private suspend fun sweepViewOnceFiles() {
        val keepDeleted = settingsRepo.getBoolean("anti_delete_messages", false)
        viewOnceFiles.withLock {
            val referenced = db.messageDao().viewOnceSavedPaths(keepDeleted).toHashSet()
            orphanedViewOnceFiles(viewOnceSavedDir.listFiles()?.toList().orEmpty(), referenced).forEach { it.delete() }
        }
    }

    private fun MessageEntity.savedViewOnceFile(): File? =
        mediaLocalPath?.let(::File)?.takeIf { it.parentFile == viewOnceSavedDir && it.isFile }

    /** The saved copy of a received view-once attachment, downloading it first if there is none. */
    private suspend fun saveViewOnce(messageId: String): File? = withContext(Dispatchers.IO) {
        viewOnceSaveLocks.getOrPut(messageId) { Mutex() }.withLock {
            val dao = db.messageDao()
            val entry = dao.getById(messageId) ?: return@withLock null
            entry.savedViewOnceFile()?.let { return@withLock it }
            val kind = ViewOnceKind.fromWireType(entry.mediaType) ?: return@withLock null
            // one the sender deleted is still saved while deleted messages are kept
            val keepDeleted = settingsRepo.getBoolean("anti_delete_messages", false)
            if ((entry.isDeleted && !keepDeleted) || entry.mediaType != kind.wireType || kind == ViewOnceKind.TEXT ||
                !entry.hasViewOncePayload()
            ) return@withLock null
            viewOnceSavedDir.mkdirs()
            val base = safeFileName(messageId)
            val partial = File(viewOnceSavedDir, base + VIEW_ONCE_PARTIAL_SUFFIX)
            try {
                downloadViewOnce(entry, kind, partial)
                viewOnceFiles.withLock {
                    val target = File(viewOnceSavedDir, base + viewOnceFileSuffix(kind, entry.mediaMimetype))
                    check(partial.renameTo(target)) { "could not keep the download" }
                    if (dao.keepViewOnce(messageId, kind.wireType, target.path, keepDeleted) == 1) target
                    else { target.delete(); null }
                }
            } finally {
                partial.delete()
            }
        }
    }

    /** Downloads a view-once attachment into [target], a file inside the media directory. */
    private suspend fun downloadViewOnce(entry: MessageEntity, kind: ViewOnceKind, target: File) {
        val key = checkNotNull(entry.mediaKey?.takeIf { it.isNotEmpty() })
        val directPath = checkNotNull(viewOnceDownloadPath(entry.mediaDirectPath, entry.mediaUrl))
        val messageId = entry.messageId
        val name = target.relativeTo(mediaDir).invariantSeparatorsPath
        check(viewOnceDownloads.putIfAbsent(messageId, name) == null) { "already downloading" }
        downloadNames[name] = messageId
        entry.mediaFileLength?.takeIf { it > 0 }?.let { downloadSizes[messageId] = it }
        _downloadProgress.update { it + (messageId to 0) }
        try {
            currentCoroutineContext().ensureActive()
            client.downloadMedia(encodeMediaRef(
                kind.mediaType, entry.mediaUrl.orEmpty(), directPath, key,
                entry.mediaFileEncSha256 ?: ByteArray(0), entry.mediaFileSha256 ?: ByteArray(0),
                entry.mediaFileLength ?: 0
            ), name)
            currentCoroutineContext().ensureActive()
            check(target.length() > 0L)
        } finally {
            _downloadProgress.update { it - messageId }
            downloadSizes.remove(messageId)
            downloadNames.remove(name)
            viewOnceDownloads.remove(messageId, name)
        }
    }

    private suspend fun saveNames(batch: List<Incoming>) {
        val pushNames = HashMap<String, String>()
        for (m in batch) {
            if (m.fromMe || m.pushName.isBlank()) continue
            val isGroup = m.chatJid.endsWith("@g.us")   // no JNI
            if (isGroup) pushNames[m.senderJid] = m.pushName
            else pushNames[m.chatJid] = m.pushName
        }
        if (pushNames.isEmpty()) return
        contactRepository.insertPushNamesIfAbsent(pushNames)
    }

    private suspend fun syncGroupNames() {
        runCatching {
            val json = withContext(Dispatchers.IO) { client.getJoinedGroupsJSON() }
            val arr = org.json.JSONArray(json)
            contactRepository.upsertNames((0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                o.optString("jid") to o.optString("name")
            })
        }
    }

    private suspend fun syncSavedContacts() {
        runCatching {
            val json = withContext(Dispatchers.IO) { client.getSavedContactsJSON() }
            val arr = org.json.JSONArray(json)
            contactRepository.upsertNames((0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                o.optString("jid") to o.optString("name")
            })
        }.onFailure { Log.e("ChatSession", "syncSavedContacts failed: ${it.message}") }
    }

    fun messagesForChat(chatJid: String) = db.messageDao().messagesForChat(chatJid)
    fun allChatJids() = db.messageDao().allChatJids()

    /** The history to ask for at the next link. Kept on this device, read when linking starts. */
    var historyRange: HistoryRange
        get() = HistoryRange.fromKey(prefs.getString(HISTORY_RANGE_KEY, null))
        set(value) { prefs.edit().putString(HISTORY_RANGE_KEY, value.key).apply() }

    private fun applyHistoryRange() {
        val range = historyRange
        runCatching { client.setHistoryRange(range.full, range.days.toLong()) }
    }

    private fun markLinkingStarted() {
        prefs.edit().putLong(LINKED_AT_KEY, System.currentTimeMillis() / 1000).apply()
    }

    fun beginQrLogin() {
        markLinkingStarted()
        applyHistoryRange()
        try { client.startQrLogin() } catch (e: Exception) { _events.tryEmit(LoginEvent.Error(e.message ?: "qr_login_failed")) }
    }
    fun beginPairingLogin(phoneDigits: String) {
        markLinkingStarted()
        applyHistoryRange()
        try { client.startPairingLogin(phoneDigits) } catch (e: Exception) { _events.tryEmit(LoginEvent.Error(e.message ?: "pairing_failed")) }
    }
    fun cancelLogin() = client.cancelLogin()
    fun isLoggedIn(): Boolean = client.isLoggedIn()
    fun reconnectIfNeeded() {
        try { client.reconnect() } catch (e: Exception) { _events.tryEmit(LoginEvent.Error(e.message ?: "reconnect_failed")) }
    }

    fun logout(onComplete: (Boolean) -> Unit) {
        userLogoutStarted.set(true)
        cleanupScope.launch {
            val serverOk = runCatching { client.logout() }
                .onFailure { Log.e("ChatSession", "server logout failed", it) }
                .isSuccess
            val localOk = runCatching { wipeLocalData("user_requested") }
                .onFailure { Log.e("ChatSession", "local logout cleanup failed", it) }
                .isSuccess
            onComplete(serverOk && localOk)
        }
    }

    private suspend fun wipeLocalData(reason: String) {
        wipeMutex.withLock {
            if (wiped) return@withLock
            withContext(Dispatchers.Main.immediate) { com.whatsgo2.app.core.call.CallManager.hangup() }
            ops.close()
            val children = scope.coroutineContext[Job]?.children?.toList().orEmpty()
            children.forEach { it.cancel() }
            gateway.close()
            if (withTimeoutOrNull(5000) { children.joinAll(); true } != true) {
                Log.w("ChatSession", "Timed out stopping background work during logout")
            }

            // Every step runs, and the session is always let go: its engine is already closed, so
            // keeping it would leave an app that can do nothing.
            val failed = runAll(
                // The database stays open: screens still observe it until the activity restarts, and a
                // query against a closed database crashes the app. Vacuuming removes the old rows
                // from the file.
                "messages" to {
                    db.clearAllTables()
                    db.openHelper.writableDatabase.run {
                        execSQL("VACUUM")
                        query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
                    }
                },
                "link" to { deleteEngineFiles(appContext) },
                "media" to { deleteDataDirs(appContext) },
                "cache" to {
                    appContext.cacheDir.listFiles()?.forEach { if (!it.deleteRecursively()) error("Could not clear cache") }
                },
                "sync preferences" to { check(prefs.edit().clear().commit()) },
                "profile preferences" to {
                    check(appContext.getSharedPreferences("whatsgo2_profile_edits", Context.MODE_PRIVATE).edit().clear().commit())
                },
                "settings" to { settingsRepo.clearAll() },
                "push registration" to { PushSetup.forget(appContext) },
                onFailure = { name, e -> Log.e("ChatSession", "logout could not clear $name", e) }
            )
            if (failed.isNotEmpty()) markWipePending(appContext)
            fetchStarted.set(false)
            onWiped(this@ChatSession)
            wiped = true
            _authState.value = LoginEvent.LoggedOut(reason)
            check(failed.isEmpty()) { "could not clear: ${failed.joinToString()}" }
        }
    }

    fun disconnect() = client.disconnect()
    fun registerPushToken(token: String) {
        runCatching { client.javaClass.getMethod("registerPushToken", String::class.java).invoke(client, token) }
    }

    private val pushMutex = Mutex()
    private val pushSyncing = AtomicBoolean(false)

    suspend fun fetchOnPush(pn: String): Long = onPushConnection(pn) { it.getOrThrow() }

    suspend fun replyFromNotification(chatJid: String, text: String): Boolean {
        val unread = markReadLocally(chatJid)
        return onPushConnection("") {
            tellRead(chatJid, unread)
            messageRepository.inOrder(chatJid) {
                messageRepository.send(
                    MessageEntity(
                        messageId = messageRepository.newLocalId(), chatJid = chatJid, senderJid = client.getOwnJID(),
                        text = text, timestamp = nowSec(), fromMe = true, isRead = true, status = "sending"
                    )
                )
            }.isSuccess
        }
    }

    suspend fun markReadFromNotification(chatJid: String) {
        val unread = markReadLocally(chatJid)
        onPushConnection("") { tellRead(chatJid, unread) }
    }

    private suspend fun markReadLocally(chatJid: String) = db.withTransaction {
        val unread = db.messageDao().getUnreadIncoming(chatJid)
        if (unread.isNotEmpty()) db.messageDao().markReadByIds(chatJid, unread.map { it.messageId })
        unread
    }

    private suspend fun tellRead(chatJid: String, unread: List<UnreadMessageRef>) {
        if (!settingsRepo.getBoolean("read_receipts", true)) {
            pendingReceipts.add(chatJid, unread.map { PendingReceipts.Entry(it.messageId, it.senderJid) })
            return
        }
        sendPendingChatReceipts(chatJid)
        unread.groupBy { it.senderJid }.forEach { (sender, refs) ->
            if (!markChatReadOnServer(chatJid, refs.map { it.messageId }, sender)) {
                pendingReceipts.add(chatJid, refs.map { PendingReceipts.Entry(it.messageId, it.senderJid) })
            }
        }
    }

    private suspend fun <T> onPushConnection(pn: String, work: suspend (Result<Long>) -> T): T = pushMutex.withLock {
        withContext(Dispatchers.IO) {
            pushSyncing.set(true)
            try {
                work(runCatching {
                    val calls = settingsRepo.getBoolean(CALLS_ENABLED_KEY)
                    client.setCallsEnabled(calls && settingsRepo.getBoolean(CALL_WAKE_KEY, true))
                    try {
                        client.javaClass.getMethod("syncForPush", String::class.java).invoke(client, pn) as? Long ?: 0L
                    } finally {
                        client.setCallsEnabled(calls)
                    }
                })
            } finally {
                val released = releasePushConnection()
                pushSyncing.set(false)
                if (!released) schedulePushIdle()
            }
        }
    }

    @Synchronized
    private fun releasePushConnection(): Boolean {
        val inUse = appForeground.get() || stayConnected || _uploadProgress.value.isNotEmpty() ||
            com.whatsgo2.app.core.call.CallManager.state.value != null
        if (inUse) {
            if (connected.get() && fetchStarted.compareAndSet(false, true)) runPostConnectTasks()
            return false
        }
        client.disconnect()
        connected.set(false)
        presenceOnline.set(false)
        subscribed.clear()
        _connectionState.value = EngineConnectionState("disconnected")
        return true
    }

    private var pushMode = false
    private var pushIdleJob: Job? = null

    @Synchronized
    private fun setPushMode(on: Boolean) {
        pushMode = on && PushSetup.supported
        schedulePushIdle()
    }

    @Synchronized
    private fun schedulePushIdle() {
        pushIdleJob?.cancel()
        pushIdleJob = if (!pushMode || appForeground.get() || stayConnected) null else scope.launch {
            do delay(PUSH_IDLE_MILLIS) while (pushSyncing.get() || !releasePushConnection())
        }
    }

    fun ownPhone(): String = client.getOwnPhone()
    fun ownName(): String = client.getOwnName()
    /** What follows "@" where you are mentioned: your WhatsApp name, or "You" while it is unknown. */
    suspend fun ownMentionName(): String = withContext(Dispatchers.IO) {
        runCatching { client.getOwnName() }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: appContext.getString(R.string.ui_you)
    }
    fun fetchOwnAvatarUrl(): String = client.fetchOwnProfilePictureURL()

    fun contactName(jid: String): String = client.getContactName(jid)
    fun isGroupJID(jid: String): Boolean = client.isGroupJID(jid)
    fun groupName(jid: String): String = client.getGroupName(jid)

    /** The "Allow calls" setting, kept up to date for code that can't wait for the settings store. */
    @Volatile var callsEnabled = false
        private set
    /** The experimental custom voice note length: on or off, and the seconds to send while on. */
    @Volatile private var fakeVoiceOn = false
    @Volatile private var fakeVoiceSeconds: Long? = null

    fun initiateCall(jid: String, isVideo: Boolean): String? = runCatching {
        client.initiateCall(jid, isVideo)
    }.getOrNull()

    fun answerCall(callId: String): Boolean = runCatching { client.answerCall(callId) }.isSuccess
    fun rejectCall(callId: String): Boolean = runCatching { client.rejectCall(callId) }.isSuccess
    fun hangupCall(callId: String): Boolean = runCatching { client.hangupCall(callId) }.isSuccess
    fun startCallVideo(id: String) = runCatching { client.startCallVideo(id) }.isSuccess
    fun stopCallVideo(id: String) = runCatching { client.stopCallVideo(id) }.isSuccess
    fun acceptCallVideo(id: String) = runCatching { client.acceptCallVideo(id) }.isSuccess
    fun setCallVideoEnabled(id: String, on: Boolean) =
        runCatching { client.setCallVideoEnabled(id, on) }.isSuccess
    fun setCallVideoOrientation(id: String, quarterTurns: Int) =
        runCatching { client.setCallVideoOrientation(id, quarterTurns.toLong()) }.isSuccess
    fun pushCallVideoFrame(id: String, au: ByteArray, durationMs: Long) {
        runCatching { client.pushCallVideoFrame(id, au, durationMs) }
    }
    fun sendCallReaction(id: String, emoji: String) =
        runCatching { client.sendCallReaction(id, emoji) }.isSuccess
    fun addCallParticipant(id: String, jid: String) =
        runCatching { client.addCallParticipant(id, jid) }
            .onFailure { Log.w("ChatSession", "addCallParticipant failed: ${it.message}") }
            .isSuccess
    fun pushCallAudioFrame(callId: String, pcm: ByteArray) {
        runCatching { client.pushCallAudioFrame(callId, pcm) }
            .onFailure { Log.w("ChatSession", "pushCallAudioFrame failed: ${it.message}") }
    }

    fun ownJID(): String = client.getOwnJID()

    private val fullInflight = ConcurrentHashMap<String, Deferred<String?>>()
    private val previewInflight = ConcurrentHashMap<String, Deferred<String?>>()
    private val HALF_DAY = 12L * 60 * 60 * 1000
    private val DAY = 24L * 60 * 60 * 1000

    private fun safeJid(jid: String) = jid.replace("@", "_at_").replace(".", "_dot_")
    private fun avatarDir(sub: String) = File(appContext.filesDir, sub).apply { mkdirs() }

    private fun avatarFiles(dir: File, jid: String): List<File> =
        dir.listFiles { f -> f.name.startsWith(safeJid(jid) + "_") && !f.name.endsWith(".tmp") }?.toList().orEmpty()

    private fun latestAvatar(dir: File, jid: String): File? =
        avatarFiles(dir, jid).filter { it.length() > 0 }.maxByOrNull { it.lastModified() }

    private fun writeAvatar(dir: File, jid: String, bytes: ByteArray): File {
        val old = avatarFiles(dir, jid)
        val f = File(dir, "${safeJid(jid)}_${System.currentTimeMillis()}.jpg")
        f.writeBytes(bytes)
        old.forEach { it.delete() }
        return f
    }

    private fun downloadBytes(url: String): ByteArray =
        http.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { r ->
            if (r.code != 200) error("avatar ${r.code}")
            r.body?.bytes() ?: error("empty")
        }

    fun cachedFullAvatar(jid: String): String? =
        latestAvatar(avatarDir("avatars_full"), jid)?.absolutePath

    suspend fun fetchPreviewAvatar(jid: String, force: Boolean = false): String? {
        db.contactDao().ensureRow(jid)
        val row = db.contactDao().getByJid(jid)
        val existing = row?.avatarPath?.takeIf { File(it).exists() }
        val stale = System.currentTimeMillis() - (row?.avatarUpdatedAt ?: 0L) > DAY
        if (existing != null && !stale && !force) return existing
        return previewInflight.computeIfAbsent(jid) {
            scope.async {
                try {
                    runCatching {
                        val url = client.getProfilePictureURL(jid)
                        if (url.isNullOrBlank()) {
                            existing?.let { File(it).delete() }
                            db.contactDao().updateAvatarPath(jid, null)
                            null
                        } else {
                            val f = writeAvatar(avatarDir("avatars"), jid, downloadBytes(url))
                            db.contactDao().updateAvatarPath(jid, f.absolutePath)
                            existing?.takeIf { it != f.absolutePath }?.let { File(it).delete() }
                            f.absolutePath
                        }
                    }.getOrElse { existing }
                } finally { previewInflight.remove(jid) }
            }
        }.await()
    }

    suspend fun fetchFullAvatar(jid: String, force: Boolean = false): String? {
        val dir = avatarDir("avatars_full")
        val current = latestAvatar(dir, jid)
        val fresh = current != null && System.currentTimeMillis() - current.lastModified() < HALF_DAY
        if (fresh && !force) return current!!.absolutePath
        return fullInflight.computeIfAbsent(jid) {
            scope.async {
                try {
                    runCatching {
                        val url = client.getProfilePictureURLFull(jid)
                        if (url.isNullOrBlank()) { avatarFiles(dir, jid).forEach { it.delete() }; null }
                        else writeAvatar(dir, jid, downloadBytes(url)).absolutePath
                    }.getOrElse { latestAvatar(dir, jid)?.absolutePath }
                } finally { fullInflight.remove(jid) }
            }
        }.await()
    }

    private suspend fun handlePictureChanged(jid: String, removed: Boolean) {
        if (jid.isBlank() || jid.endsWith("@newsletter") || jid.endsWith("@broadcast")) return
        avatarFiles(avatarDir("avatars_full"), jid).forEach { it.delete() }
        if (removed) {
            db.contactDao().getByJid(jid)?.avatarPath?.let { runCatching { File(it).delete() } }
            db.contactDao().updateAvatarPath(jid, null)
        } else {
            fetchPreviewAvatar(jid, force = true)
        }
        _events.tryEmit(LoginEvent.PictureChanged(jid, removed))
    }

    fun requestAvatarRefresh(jid: String) = enqueueAvatar(jid)

    fun markChatReadOnServer(chatJid: String, messageIds: List<String>, senderJid: String): Boolean {
        return try {
            client.markChatRead(chatJid, messageIds.joinToString(","), senderJid)
            true
        } catch (e: Exception) {
            Log.w("ChatSession", "markChatRead failed for $chatJid: ${e.message}")
            false
        }
    }

    private var reconnectJob: Job? = null

    @Synchronized
    fun setAppForeground(foreground: Boolean) {
        appForeground.set(foreground)
        if (foreground) MessageNotifications.cancelAll(appContext)
        restartReconnect()
        refreshPresence()
        schedulePushIdle()
    }

    private var stayConnected = false

    /** Set while the background service runs: the connection is kept up with the app off screen. */
    @Synchronized
    fun setStayConnected(stay: Boolean) {
        stayConnected = stay
        restartReconnect()
        schedulePushIdle()
    }

    @Synchronized
    private fun restartReconnect() {
        reconnectJob?.cancel()
        reconnectJob = if (!appForeground.get() && !stayConnected) null else scope.launch {
            keepConnected(connectionState, ::isLoggedIn, reconnect = {
                runCatching { client.reconnect() }
                    .onFailure { Log.w("ChatSession", "reconnect failed: ${it.message}") }
            })
        }
    }

    fun refreshPresence() {
        val immediate = !appForeground.get() || connected.get()
        presenceJob?.cancel()
        presenceJob = scope.launch {
            if (!immediate) delay(1200)       // only cold start needs coalescing
            repeat(5) { attempt ->
                if (applyPresence().isSuccess) return@launch
                delay((attempt + 1) * 1000L)
            }
        }
    }

    fun cachedPresence(jid: String): PresenceInfo? {
        val key = presenceKey(jid)
        presenceCache[key]?.let { return it }
        val saved = prefs.getLong("last_seen_$key", 0L)
        return if (saved > 0L) PresenceInfo(false, saved) else null
    }

    private suspend fun applyPresence(): Result<Unit> = runCatching {
        if (!connected.get()) error("not connected yet")
        presenceMutex.withLock {
            val wantOnline = appForeground.get() &&
                    settingsRepo.getBoolean("send_online_presence", true)
            withContext(Dispatchers.IO) {
                if (wantOnline && !presenceOnline.get()) {
                    client.sendPresenceAvailable()
                    presenceOnline.set(true)
                } else if (!wantOnline && presenceOnline.get()) {
                    client.sendPresenceUnavailable()
                    presenceOnline.set(false)
                    subscribed.clear()          // resubscribe once when back online
                }
                if (presenceOnline.get()) subscribeWatchedLocked()
            }
        }
    }.onFailure {
        if (it.message?.contains("not connected", ignoreCase = true) == true) {
            connected.set(false)
        }
        Log.w("ChatSession", "applyPresence failed: ${it.message}")
    }

    private fun subscribeWatchedLocked() {
        val jid = watchedJid ?: return
        if (!subscribed.add(jid)) return
        try {
            client.subscribePresence(jid)
        } catch (e: Exception) {
            subscribed.remove(jid)
            throw e
        }
    }

    fun watchPresence(jid: String?) {
        watchedJid = jid?.takeUnless { isGroupJID(it) || it.endsWith("@broadcast") || it.endsWith("@newsletter") }
        if (watchedJid != null) refreshPresence()
    }

    fun sendChatPresence(chatJid: String, state: String, media: String = "") =
        runCatching {
            if (chatJid.endsWith("@newsletter")) return@runCatching
            // never drop "paused", or the other side shows typing until its own timeout
            if (state == "composing" && !presenceOnline.get()) return@runCatching
            client.sendChatPresence(chatJid, state, media)
        }.onFailure {
            Log.w("ChatSession", "sendChatPresence failed for $chatJid: ${it.message}")
        }

    /** Fire and forget on session scope. Survives ViewModel cancel. */
    fun sendPausedDetached(chatJid: String, media: String = "") {
        scope.launch { sendChatPresence(chatJid, "paused", media) }
    }

    fun sendMessage(chatJid: String, text: String, replyToId: String? = null, replyToSenderJid: String? = null, replyToText: String? = null, mentions: List<String> = emptyList(), preview: LinkPreview? = null): Boolean {
        val tempId = messageRepository.newLocalId()
        val nowSeconds = System.currentTimeMillis() / 1000
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            messageRepository.inOrder(chatJid) {
                val message = MessageEntity(
                    messageId = tempId, chatJid = chatJid, senderJid = client.getOwnJID(),
                    text = text, timestamp = nowSeconds, fromMe = true, isRead = true,
                    quotedId = replyToId, quotedText = replyToText, quotedSenderJid = replyToSenderJid,
                    status = "sending", mentions = mentions.takeIf { it.isNotEmpty() }?.joinToString(",")
                )
                if (preview != null) db.linkPreviewDao().upsert(
                    LinkPreviewEntity(tempId, preview.url, preview.title, preview.description, preview.thumbnail)
                )
                messageRepository.send(message).exceptionOrNull()?.let {
                    _events.tryEmit(LoginEvent.Error(it.message ?: "send_failed"))
                }
            }
        }
        return true
    }

    private fun newLocalId() = "local_${System.nanoTime()}"

    /** Describes the message being replied to, so the reply quotes its media and not just words. */
    private suspend fun prepareQuote(quotedId: String) {
        val quoted = db.messageDao().getById(quotedId) ?: return
        quotedDescriptor(quoted)?.let { client.setQuotedMessage(quotedId, it) }
    }

    /** Stores the link preview that came with a text message, if it had one. */
    private fun saveReceivedLinkPreview(messageId: String) {
        val data = client.takeLinkPreview(messageId)?.takeIf { it.isNotEmpty() } ?: return
        scope.launch {
            runCatching {
                val json = org.json.JSONObject(String(data))
                val thumbnail = json.optString("thumbnail").takeIf { it.isNotEmpty() }
                db.linkPreviewDao().upsert(
                    LinkPreviewEntity(
                        messageId, json.getString("url"), json.getString("title"), json.optString("description"),
                        thumbnail?.let { Base64.decode(it, Base64.DEFAULT) }
                    )
                )
            }.onFailure { Log.w("ChatSession", "unreadable link preview", it) }
        }
    }
    private fun nowSec() = System.currentTimeMillis() / 1000

    private suspend fun runUpload(tempId: String, tag: String, send: suspend () -> String) {
        cancelledUploads.remove(tempId)
        _uploadProgress.update { it + (tempId to 0) }          // before service start
        SendProgressService.start(appContext)
        try {
            db.messageDao().getById(tempId)?.mediaLocalPath?.let { File(it).length() }
                ?.takeIf { it > 0 }?.let { uploadSizes[tempId] = it }
            val parts = send().split("|")
            val realId = parts.getOrNull(0)
            val ts = parts.getOrNull(1)?.toLongOrNull()
            if (realId != null && ts != null) {
                db.messageDao().reconcileMessageId(tempId, realId, ts)
                db.messageDao().advanceStatus(realId, "sent")
                client.takeSentMedia(realId) // forwarded messages cannot be edited
                db.messageDao().getById(realId)?.let { replied(it.chatJid, it.quotedId) }
            }
        } catch (e: Exception) {
            if (cancelledUploads.remove(tempId)) {
                db.messageDao().deleteById(tempId)              // user cancelled → remove bubble
            } else {
                Log.e("ChatSession", "$tag failed", e)
                db.messageDao().setStatus(tempId, "failed")
                _events.tryEmit(LoginEvent.Error(e.message ?: tag))
            }
        } finally {
            _uploadProgress.update { it - tempId }
            uploadSizes.remove(tempId)
        }
    }

    fun cancelSend(messageId: String) {
        if (_uploadProgress.value.containsKey(messageId)) {
            cancelledUploads.add(messageId)
            client.cancelUpload(messageId)
        } else {
            scope.launch { db.messageDao().setStatus(messageId, "failed") }  // stuck "sending" → allow retry
        }
    }

    fun cancelAllUploads() { _uploadProgress.value.keys.toList().forEach { cancelSend(it) } }

    fun retrySend(messageId: String) {
        if (!messageId.startsWith("local_") || !retrying.add(messageId)) return
        scope.launch {
            val e = db.messageDao().getById(messageId) ?: return@launch
            if (e.isForwarded) client.markForwarded(messageId)
            if (e.mediaLocalPath != null) {
                _uploadProgress.update { it + (messageId to 0) }
                SendProgressService.start(appContext)
            }
            try {
                messageRepository.retry(messageId).exceptionOrNull()?.let {
                    _events.tryEmit(LoginEvent.Error(it.message ?: "retry_failed"))
                }
            } finally { _uploadProgress.update { it - messageId } }
        }.invokeOnCompletion { retrying.remove(messageId) }
    }

    private fun enqueueMedia(quote: Quote?, entity: MessageEntity): Boolean {
        val message = entity.withQuote(quote)
        val localId = message.messageId
        scope.launch {
            if (message.mediaLocalPath != null) {
                _uploadProgress.update { it + (localId to 0) }
                SendProgressService.start(appContext)
            }
            try {
                messageRepository.send(message).exceptionOrNull()?.let {
                    _events.tryEmit(LoginEvent.Error(it.message ?: "send_failed"))
                }
            } finally { _uploadProgress.update { it - localId } }
        }
        return true
    }

    fun sendImageMessage(chatJid: String, localFilePath: String, caption: String, thumbnail: ByteArray?, quote: Quote? = null): Boolean =
        enqueueMedia(quote, MessageEntity(
            messageId = messageRepository.newLocalId(), chatJid = chatJid, senderJid = client.getOwnJID(),
            text = caption, timestamp = nowSec(), fromMe = true, isRead = true,
            mediaType = "image", mediaCaption = caption.ifBlank { null },
            mediaLocalPath = localFilePath, mediaThumbnail = thumbnail, status = "sending"
        ))

    fun sendVideoMessage(chatJid: String, localFilePath: String, caption: String, thumbnail: ByteArray?, quote: Quote? = null): Boolean =
        enqueueMedia(quote, MessageEntity(
            messageId = messageRepository.newLocalId(), chatJid = chatJid, senderJid = client.getOwnJID(),
            text = caption, timestamp = nowSec(), fromMe = true, isRead = true,
            mediaType = "video", mediaCaption = caption.ifBlank { null },
            mediaLocalPath = localFilePath, mediaThumbnail = thumbnail, status = "sending"
        ))

    fun sendViewOnceMedia(chatJid: String, localFilePath: String, video: Boolean, quote: Quote?): Boolean =
        enqueueMedia(quote, MessageEntity(
            messageId = messageRepository.newLocalId(), chatJid = chatJid, senderJid = client.getOwnJID(),
            text = "", timestamp = nowSec(), fromMe = true, isRead = true,
            mediaType = if (video) "video_once" else "image_once", mediaLocalPath = localFilePath, status = "sending"
        ))

    fun sendViewOnceText(chatJid: String, content: String, quote: Quote?): Boolean =
        enqueueMedia(quote, MessageEntity(
            messageId = messageRepository.newLocalId(), chatJid = chatJid, senderJid = client.getOwnJID(),
            text = "", timestamp = nowSec(), fromMe = true, isRead = true,
            mediaType = ViewOnceKind.TEXT.wireType, mediaCaption = content, status = "sending"
        ))

    /** [allowOwn] lets a message you have sent be opened too. */
    private fun MessageEntity.isUnopenedViewOnce(
        chatJid: String,
        allowDeleted: Boolean = false,
        allowOwn: Boolean = false
    ): Boolean =
        (!fromMe || (allowOwn && status != "sending" && status != "failed")) && (allowDeleted || !isDeleted) && this.chatJid == chatJid && ViewOnceKind.fromWireType(mediaType) != null &&
            mediaType?.endsWith("_opened") == false

    private fun MessageEntity.hasViewOncePayload(): Boolean = when (ViewOnceKind.fromWireType(mediaType)) {
        ViewOnceKind.TEXT -> !mediaCaption.isNullOrBlank()
        ViewOnceKind.PHOTO, ViewOnceKind.VIDEO, ViewOnceKind.VOICE -> savedViewOnceFile() != null ||
            (mediaKey?.isNotEmpty() == true && viewOnceDownloadPath(mediaDirectPath, mediaUrl) != null)
        else -> false
    }

    private suspend fun resolveViewOnce(
        chatJid: String,
        messageId: String,
        allowDeleted: Boolean,
        allowOwn: Boolean
    ): MessageEntity? {
        val dao = db.messageDao()
        fun MessageEntity.openable() = isUnopenedViewOnce(chatJid, allowDeleted, allowOwn)
        val entry = dao.getById(messageId)?.takeIf { it.openable() } ?: return null
        if (entry.hasViewOncePayload()) return entry
        // only a received message can be asked for again
        if (entry.fromMe) return null

        client.requestMissingMessage(chatJid, entry.senderJid, messageId)
        return withTimeoutOrNull(8_000) {
            dao.observeById(messageId).first { updated ->
                updated == null || !updated.openable() || updated.hasViewOncePayload()
            }?.takeIf { it.openable() && it.hasViewOncePayload() }
        }
    }

    /**
     * What a view-once message shows. With unlimited viewing the message is kept, and your own can
     * be opened too; otherwise a received one is consumed here and the returned copy is the only one left.
     */
    internal suspend fun openViewOnce(chatJid: String, messageId: String): ViewOnceContent? {
        var temporaryFile: File? = null
        return try {
            val content = withContext(Dispatchers.IO) {
                val dao = db.messageDao()
                val unlimited = settingsRepo.getBoolean(VIEW_ONCE_UNLIMITED_KEY, true)
                // a message the sender deleted stays readable only if deleted messages are kept
                val allowDeleted = unlimited && settingsRepo.getBoolean("anti_delete_messages", false)
                val entry = resolveViewOnce(chatJid, messageId, allowDeleted, allowOwn = unlimited)
                    ?: return@withContext null
                val kind = ViewOnceKind.fromWireType(entry.mediaType) ?: return@withContext null
                if (entry.mediaType != kind.wireType) return@withContext null
                val mimeType = viewOnceMimeType(kind, entry.mediaMimetype)
                if (kind == ViewOnceKind.TEXT) {
                    val value = entry.mediaCaption?.takeIf { it.isNotBlank() } ?: return@withContext null
                    return@withContext if (unlimited) ViewOnceContent.Text(value, saved = true)
                    else ViewOnceContent.Text(value)
                        .takeIf { dao.consumeViewOnce(messageId, chatJid, kind.wireType) == 1 }
                }
                if (unlimited) {
                    return@withContext saveViewOnce(messageId)
                        ?.let { ViewOnceContent.Media(it, kind, mimeType, saved = true) }
                }
                viewOnceDir.mkdirs()
                val file = File.createTempFile("view_", viewOnceFileSuffix(kind, mimeType), viewOnceDir)
                temporaryFile = file
                val saved = entry.savedViewOnceFile()
                if (saved != null) saved.copyTo(file, overwrite = true) else downloadViewOnce(entry, kind, file)
                if (dao.consumeViewOnce(messageId, chatJid, kind.wireType) != 1) return@withContext null
                saved?.delete()
                ViewOnceContent.Media(file, kind, mimeType)
            }
            if (content != null) temporaryFile = null
            content
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            throw IOException("View-once preparation failed", e)
        } finally {
            temporaryFile?.delete()
        }
    }

    internal fun cancelViewOnceDownload(messageId: String) {
        viewOnceDownloads[messageId]?.let(client::cancelDownload)
    }

    fun sendDocumentMessage(chatJid: String, localFilePath: String, fileName: String, mimeType: String, caption: String, quote: Quote? = null): Boolean =
        enqueueMedia(quote, MessageEntity(
            messageId = messageRepository.newLocalId(), chatJid = chatJid, senderJid = client.getOwnJID(),
            text = caption, timestamp = nowSec(), fromMe = true, isRead = true,
            mediaType = "document", mediaCaption = caption.ifBlank { null },
            mediaMimetype = mimeType.ifBlank { null }, mediaLocalPath = localFilePath,
            mediaFileName = fileName, status = "sending"
        ))

    fun sendAudioMessage(
        chatJid: String, localFilePath: String, seconds: Int, waveform: ByteArray, quote: Quote? = null,
        viewOnce: Boolean = false
    ): Boolean =
        enqueueMedia(quote, MessageEntity(
            messageId = messageRepository.newLocalId(), chatJid = chatJid, senderJid = client.getOwnJID(),
            text = "", timestamp = nowSec(), fromMe = true, isRead = true,
            mediaType = if (viewOnce) ViewOnceKind.VOICE.wireType else "voice", mediaLocalPath = localFilePath,
            mediaMimetype = "audio/ogg; codecs=opus",
            // the experimental custom length, for voice notes only: audio files keep their real one
            mediaSeconds = voiceSecondsToSend(seconds.toLong(), fakeVoiceOn, fakeVoiceSeconds),
            mediaWaveform = waveform, status = "sending"
        ))

    fun sendAudioFileMessage(chatJid: String, localFilePath: String, fileName: String, mimeType: String, seconds: Int, quote: Quote? = null): Boolean =
        enqueueMedia(quote, MessageEntity(
            messageId = messageRepository.newLocalId(), chatJid = chatJid, senderJid = client.getOwnJID(),
            text = "", timestamp = nowSec(), fromMe = true, isRead = true,
            mediaType = "audio", mediaLocalPath = localFilePath,
            mediaMimetype = mimeType.ifBlank { "audio/mpeg" }, mediaFileName = fileName.ifBlank { "audio" },
            mediaSeconds = seconds.toLong(), status = "sending"
        ))

    fun downloadMedia(
        mediaType: String, url: String, directPath: String,
        mediaKey: ByteArray, fileEncSha256: ByteArray, fileSha256: ByteArray,
        fileLength: Long, messageId: String, outPath: String
    ): Boolean {
        return try {
            val mediaFile = File(outPath).canonicalFile
            val relativeName = mediaFile.relativeTo(mediaDir.canonicalFile).path
            client.downloadMedia(encodeMediaRef(mediaType, url, directPath, mediaKey,
                fileEncSha256, fileSha256, fileLength), relativeName)
            scope.launch {
                db.messageDao().setLocalPath(messageId, outPath)
                if (mediaType == "sticker") db.stickerDao().setLocalPath(fileEncSha256.toHex(), outPath)
            }
            true
        } catch (e: Exception) {
            Log.w("ChatSession", "$mediaType download failed: ${e.message}")
            false
        }
    }

    private suspend fun askSenderForMedia(e: MessageEntity): String? {
        val key = e.mediaKey?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { client.retryMedia(e.chatJid, e.senderJid, e.messageId, e.fromMe, key) }
            .onFailure { Log.w("ChatSession", "media retry failed: ${it.message}") }
            .getOrNull()?.takeIf { it.isNotBlank() }
            ?.also { db.messageDao().setDirectPath(e.messageId, it) }
    }

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

    /**
     * Points a message at a file this phone already has with the same content, whichever chat it
     * came from or was sent to, so that it isn't downloaded again. True if the message has its file.
     */
    suspend fun reuseLocalMedia(messageId: String): Boolean = withContext(Dispatchers.IO) {
        val dao = db.messageDao()
        val e = dao.getById(messageId) ?: return@withContext false
        if (e.mediaLocalPath?.let { File(it).isFile } == true) return@withContext true
        val type = e.mediaType
        val sha = e.mediaFileSha256?.takeIf { it.isNotEmpty() }
        if (type == null || sha == null || (e.isDeleted && !settingsRepo.getBoolean("anti_delete_messages", false)) || ViewOnceKind.fromWireType(type) != null) {
            return@withContext false
        }
        val found = dao.localCopies(sha).map(::File).firstOrNull { it.isFile && it.length() > 0 }
            ?: fileWithContent(dao.unhashedSentFiles(type), e.mediaFileLength ?: 0L, sha)
            ?: return@withContext false
        runCatching {
            // only the media folder is permanent: anything elsewhere gets a copy of its own
            val permanent = found.canonicalPath.startsWith(mediaDir.canonicalPath + File.separator)
            val path = if (permanent) found.absolutePath
                else found.copyTo(receivedMediaFile(e), overwrite = true).absolutePath
            dao.setLocalPath(messageId, path)
            saveToGalleryIfVisible(e, File(path))
        }.onFailure { Log.w("ChatSession", "could not reuse a downloaded file: ${it.message}") }.isSuccess
    }

    /**
     * Downloads a received message's media in the background, with progress in [downloadProgress]
     * and an ongoing notification, so it finishes even if you leave the chat or close the app.
     * Asking again for a message already downloading does nothing.
     */
    fun requestDownload(messageId: String, reportFailure: Boolean = true) {
        if (_downloadProgress.value.containsKey(messageId)) return
        _downloadProgress.update { if (it.containsKey(messageId)) it else it + (messageId to 0) }
        cancelledDownloads.remove(messageId)
        DownloadProgressService.start(appContext)
        scope.launch(Dispatchers.IO) {
            try {
                // known before waiting for a free slot, so that the total covers queued files too
                db.messageDao().getById(messageId)?.mediaFileLength?.takeIf { it > 0 }
                    ?.let { downloadSizes[messageId] = it }
                if (reuseLocalMedia(messageId)) return@launch
                downloadSlots.acquire()
                try {
                    if (messageId in cancelledDownloads) return@launch
                    val e = db.messageDao().getById(messageId) ?: return@launch
                    if (ViewOnceKind.fromWireType(e.mediaType) != null) return@launch
                    if (e.mediaLocalPath?.let { File(it).isFile } == true) return@launch
                    val out = receivedMediaFile(e)
                    val name = out.canonicalFile.relativeTo(mediaDir.canonicalFile).path
                    downloadNames[name] = messageId
                    try {
                        fun attempt(url: String, directPath: String) = downloadMedia(
                            mediaType = e.mediaType ?: "image", url = url,
                            directPath = directPath, mediaKey = e.mediaKey ?: ByteArray(0),
                            fileEncSha256 = e.mediaFileEncSha256 ?: ByteArray(0),
                            fileSha256 = e.mediaFileSha256 ?: ByteArray(0),
                            fileLength = e.mediaFileLength ?: 0L, messageId = messageId, outPath = out.absolutePath
                        )
                        var ok = attempt(e.mediaUrl ?: "", e.mediaDirectPath ?: "")
                        if (!ok && messageId !in cancelledDownloads) {
                            askSenderForMedia(e)?.let { ok = attempt("", it) }
                        }
                        if (ok) {
                            saveToGalleryIfVisible(e, out)
                            e.mediaFileSha256?.takeIf { it.isNotEmpty() }
                                ?.let { db.messageDao().shareLocalCopy(it, out.absolutePath) }
                        }
                        if (!ok && reportFailure && messageId !in cancelledDownloads) {
                            _events.tryEmit(LoginEvent.Error(appContext.getString(R.string.ui_download_failed)))
                        }
                    } finally {
                        downloadNames.remove(name)
                    }
                } finally {
                    downloadSlots.release()
                }
            } finally {
                cancelledDownloads.remove(messageId)
                _downloadProgress.update { it - messageId }
                downloadSizes.remove(messageId)
            }
        }
    }

    /** Copies a newly downloaded photo or video to the gallery, where media visibility allows it. */
    private suspend fun saveToGalleryIfVisible(e: MessageEntity, file: File) {
        val video = e.mediaType == "video"
        if (e.fromMe || (!video && e.mediaType != "image")) return
        val visible = isMediaVisible(
            settingsRepo.getBoolean(MEDIA_VISIBILITY_KEY, false),
            settingsRepo.getString(chatMediaVisibilityKey(e.chatJid))
        )
        if (!visible) return
        val mime = e.mediaMimetype?.substringBefore(';') ?: if (video) "video/mp4" else "image/jpeg"
        // the id keeps names apart when several downloads finish at once
        val name = MediaSaver.displayName("${if (video) "VID" else "IMG"}_${e.messageId.takeLast(6)}", mime)
        if (MediaSaver.saveToGallery(appContext, file.absolutePath, mime, name) == null) {
            Log.w("ChatSession", "could not save downloaded media to the gallery")
        }
    }

    /** Stops a download started with [requestDownload]; the partial file is discarded. */
    fun cancelDownload(messageId: String) {
        if (!_downloadProgress.value.containsKey(messageId)) return
        cancelledDownloads.add(messageId)
        downloadNames.entries.firstOrNull { it.value == messageId }?.key?.let { client.cancelDownload(it) }
    }

    fun cancelAllDownloads() { _downloadProgress.value.keys.toList().forEach(::cancelDownload) }

    private fun receivedMediaFile(e: MessageEntity): File {
        val ext = when (e.mediaType) {
            "video" -> "mp4"
            "voice", "audio" -> "ogg"
            "sticker" -> "webp"
            "document" -> safeMediaExtension(e.mediaFileName, "bin")
            else -> "jpg"
        }
        val dir = File(appContext.filesDir, "media/received").apply { mkdirs() }
        return File(dir, "dl_${safeFileName(e.messageId)}.$ext")
    }

    // ---- delete ----
    fun setChatArchived(jids: Collection<String>, archived: Boolean) {
        scope.launch {
            for (jid in jids) {
                db.withTransaction {
                    db.chatStateDao().setArchived(jid, archived)
                    if (archived) db.chatStateDao().setPinned(jid, false, 0L)
                }
                val last = db.messageDao().lastTimestamp(jid) ?: 0L
                runCatching { client.archiveChat(jid, archived, last) }
                    .onFailure {
                        Log.w("ChatSession", "archive sync failed: ${it.message}")
                        _events.tryEmit(LoginEvent.Error("Couldn't sync archive"))
                    }
            }
        }
    }

    fun setChatPinned(jids: Collection<String>, pinned: Boolean) {
        scope.launch {
            for (jid in jids) {
                db.chatStateDao().setPinned(jid, pinned, if (pinned) System.currentTimeMillis() else 0L)
                runCatching { client.pinChat(jid, pinned) }
                    .onFailure {
                        Log.w("ChatSession", "pin sync failed: ${it.message}")
                        _events.tryEmit(LoginEvent.Error("Couldn't sync pin"))
                    }
            }
        }
    }

    /** Local only. Phone untouched. */
    fun deleteChats(jids: Collection<String>) {
        scope.launch {
            db.withTransaction {
                for (jid in jids) {
                    db.messageDao().deleteReceiptsForChat(jid)
                    db.messageDao().deleteChat(jid)
                    db.chatStateDao().clear(jid)
                }
            }
            sweepViewOnceFiles()
        }
    }

    fun deleteForMe(ids: List<String>) {
        if (ids.isEmpty()) return
        scope.launch {
            removeMessagesLocally(ids)
            sweepViewOnceFiles()
        }
    }

    private suspend fun removeMessagesLocally(ids: List<String>) = db.withTransaction {
        ids.chunked(500).forEach { chunk ->
            db.messageDao().deleteByIds(chunk)
            db.receiptDao().deleteFor(chunk)
            db.reactionDao().deleteFor(chunk)
            db.stickerReactionDao().deleteFor(chunk)
            db.pollVoteDao().deleteFor(chunk)
        }
    }

    private suspend fun applyChatAction(chatJid: String, messageId: String, kind: String, timestamp: Long) {
        when (kind) {
            "delete_message" -> removeMessagesLocally(listOf(messageId))
            "clear_chat" -> removeMessagesLocally(db.messageDao().idsUpTo(chatJid, timestamp))
            "delete_chat" -> {
                removeMessagesLocally(db.messageDao().idsUpTo(chatJid, timestamp))
                if (!db.messageDao().chatExists(chatJid)) db.chatStateDao().clear(chatJid)
            }
            else -> return
        }
        sweepViewOnceFiles()
    }

    fun deleteForEveryone(chatJid: String, targets: List<RevokeTarget>) {
        scope.launch {
            var failed = 0
            for (t in targets) {
                if (t.messageId.startsWith("local_")) { db.messageDao().deleteByIds(listOf(t.messageId)); continue }
                try {
                    client.deleteForEveryone(chatJid, if (t.fromMe) "" else t.senderJid, t.messageId)
                    db.messageDao().markDeleted(t.messageId, System.currentTimeMillis() / 1000)
                } catch (e: Exception) {
                    failed++
                    Log.e("ChatSession", "revoke failed", e)
                }
            }
            if (failed > 0) _events.tryEmit(LoginEvent.Error("Couldn't delete $failed message(s)"))
            sweepViewOnceFiles()
        }
    }

    // ---- reactions ----
    fun observeReactions(messageId: String) = db.reactionDao().observe(messageId)

    /**
     * Reacts to a message with [emoji], or takes this account's reaction away when [emoji] is
     * empty. Shown at once, and put back if WhatsApp can't be told.
     */
    suspend fun react(messageId: String, emoji: String): Boolean = withContext(Dispatchers.IO) {
        val message = db.messageDao().getById(messageId) ?: return@withContext false
        val dao = db.reactionDao()
        val previous = dao.get(messageId, OWN_REACTOR)
        if (emoji.isEmpty()) dao.remove(messageId, OWN_REACTOR)
        else dao.upsert(ReactionEntity(messageId, OWN_REACTOR, emoji, nowSec()))
        try {
            client.sendReaction(message.chatJid, if (message.fromMe) "" else message.senderJid, messageId, emoji)
            if (emoji.isNotEmpty()) replied(message.chatJid)
            true
        } catch (e: Exception) {
            Log.w("ChatSession", "reaction failed", e)
            if (previous != null) dao.upsert(previous) else dao.remove(messageId, OWN_REACTOR)
            false
        }
    }

    // ---- polls ----
    private val pollVoteLock = Mutex()

    private suspend fun applyPollVote(vote: PollVoteEntity) {
        val dao = db.pollVoteDao()
        val old = dao.get(vote.pollId, vote.voterJid)
        if (old != null && old.timestamp > vote.timestamp) return
        if (vote.hashes.isEmpty()) dao.remove(vote.pollId, vote.voterJid) else dao.upsert(vote)
    }

    fun sendPoll(chatJid: String, question: String, options: List<String>, multiple: Boolean, quote: Quote? = null): Boolean {
        val cleaned = cleanPollOptions(options)
        if (!pollCanBeSent(question, options) || chatJid.endsWith("@newsletter")) return false
        val tempId = messageRepository.newLocalId()
        val nowSeconds = nowSec()
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            messageRepository.inOrder(chatJid) {
                val message = MessageEntity(
                    messageId = tempId, chatJid = chatJid, senderJid = client.getOwnJID(),
                    text = question.trim(), timestamp = nowSeconds, fromMe = true, isRead = true,
                    status = "sending", mediaType = POLL_MESSAGE_TYPE,
                    pollOptions = joinPollOptions(cleaned), pollSelectable = if (multiple) 0 else 1
                ).withQuote(quote)
                messageRepository.send(message).exceptionOrNull()?.let {
                    _events.tryEmit(LoginEvent.Error(it.message ?: "send_failed"))
                }
            }
        }
        return true
    }

    suspend fun votePoll(messageId: String, selected: List<String>): Boolean = withContext(Dispatchers.IO) {
        pollVoteLock.withLock {
            val message = db.messageDao().getById(messageId) ?: return@withLock false
            if (message.mediaType != POLL_MESSAGE_TYPE || message.messageId.startsWith("local_") || message.isDeleted) {
                return@withLock false
            }
            val dao = db.pollVoteDao()
            val previous = dao.get(messageId, OWN_REACTOR)
            val hashes = selected.joinToString(",") { pollOptionHash(it) }
            if (hashes.isEmpty()) dao.remove(messageId, OWN_REACTOR)
            else dao.upsert(PollVoteEntity(messageId, OWN_REACTOR, hashes, nowSec()))
            try {
                client.sendPollVote(
                    message.chatJid, if (message.fromMe) "" else message.senderJid, messageId,
                    message.fromMe, joinPollOptions(selected)
                )
                if (selected.isNotEmpty()) replied(message.chatJid)
                true
            } catch (e: Exception) {
                Log.w("ChatSession", "poll vote failed", e)
                if (previous != null) dao.upsert(previous) else dao.remove(messageId, OWN_REACTOR)
                false
            }
        }
    }

    fun observePollVotes(messageId: String) = db.pollVoteDao().observe(messageId)

    // ---- sticker reactions ----
    fun observeStickerReactions(messageId: String) = db.stickerReactionDao().observe(messageId)

    /** Reacts to a message with a sticker, with its sound if it has one. */
    suspend fun reactWithSticker(messageId: String, sticker: StickerEntity): StickerReactResult = withContext(Dispatchers.IO) {
        val dao = db.stickerReactionDao()
        val message = db.messageDao().getById(messageId) ?: return@withContext StickerReactResult.FAILED
        if (dao.count(messageId) >= MAX_STICKER_REACTIONS) return@withContext StickerReactResult.FULL
        try {
            val path = ensureStickerFile(sticker) ?: return@withContext StickerReactResult.FAILED
            val info = StickerFiles.info(path)
            val hasSound = sticker.soundRef != null || sticker.soundPath != null ||
                db.messageDao().findSoundSticker(sticker.fileEncSha256, path) != null
            // never sent silently when it is meant to have a sound
            val sound = if (hasSound) stickerSound(sticker) ?: return@withContext StickerReactResult.FAILED else null
            val parts = client.sendStickerReaction(
                message.chatJid, if (message.fromMe) "" else message.senderJid, messageId, path, sound.orEmpty(),
                info.animated, info.width.toLong(), info.height.toLong(),
                sound?.let { getAudioDuration(appContext, it).toLong() } ?: 0L
            ).split("|")
            val reactionId = parts.getOrNull(0)?.takeIf { it.isNotEmpty() } ?: return@withContext StickerReactResult.FAILED
            dao.upsert(StickerReactionEntity(reactionId, messageId, OWN_REACTOR, sticker.id,
                parts.getOrNull(1)?.toLongOrNull() ?: nowSec(), sticker.soundRef))
            db.stickerDao().touch(sticker.id, System.currentTimeMillis())
            replied(message.chatJid)
            StickerReactResult.SENT
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ChatSession", "sticker reaction failed", e)
            StickerReactResult.FAILED
        }
    }

    /** Takes one of this account's sticker reactions back. False when WhatsApp couldn't be told. */
    suspend fun removeStickerReaction(messageId: String, reactionId: String): Boolean = withContext(Dispatchers.IO) {
        val message = db.messageDao().getById(messageId) ?: return@withContext false
        try {
            client.deleteForEveryone(message.chatJid, "", reactionId)
            db.stickerReactionDao().remove(reactionId)
            true
        } catch (e: Exception) {
            Log.w("ChatSession", "removing a sticker reaction failed", e)
            false
        }
    }

    // ---- status reactions ----
    /** The emoji you reacted to a status with, or empty. */
    fun observeStatusReaction(statusId: String): Flow<String> = db.reactionDao().observe(statusId)
        .map { rows -> rows.firstOrNull { it.reactorJid == OWN_REACTOR }?.emoji.orEmpty() }
        .distinctUntilChanged()

    /** Reacts to a contact's status; an empty emoji takes the reaction away. False when it couldn't be sent. */
    suspend fun reactToStatus(status: StatusEntity, emoji: String): Boolean = withContext(Dispatchers.IO) {
        val dao = db.reactionDao()
        val previous = dao.get(status.id, OWN_REACTOR)
        if (emoji.isEmpty()) dao.remove(status.id, OWN_REACTOR)
        else dao.upsert(ReactionEntity(status.id, OWN_REACTOR, emoji, nowSec()))
        try {
            client.sendStatusReaction(status.senderJid, status.id, emoji)
            if (emoji.isNotEmpty()) replied(status.senderJid.replace(Regex(":\\d+@"), "@"))
            true
        } catch (e: Exception) {
            Log.w("ChatSession", "status reaction failed", e)
            if (previous != null) dao.upsert(previous) else dao.remove(status.id, OWN_REACTOR)
            false
        }
    }

    // ---- status replies ----
    /** Replies to a contact's status in your chat with them. False when it couldn't be sent. */
    suspend fun replyToStatus(status: StatusEntity, text: String): Boolean = withContext(Dispatchers.IO) {
        val quoted = status.text.ifBlank {
            appContext.getString(
                when (status.mediaType.lowercase()) {
                    "image" -> R.string.ui_status_photo
                    "video" -> R.string.ui_status_video
                    "voice" -> R.string.ui_voice_status
                    else -> R.string.ui_status
                }
            )
        }
        // the chat with the status's owner, without any device number in their address
        val chat = status.senderJid.replace(Regex(":\\d+@"), "@")
        val tempId = newLocalId()
        db.messageDao().insert(
            MessageEntity(
                messageId = tempId, chatJid = chat, senderJid = client.getOwnJID(), text = text,
                timestamp = nowSec(), fromMe = true, isRead = true, quotedId = status.id,
                quotedText = appContext.getString(R.string.ui_status_quote, quoted), quotedSenderJid = status.senderJid,
                status = "sending"
            )
        )
        try {
            quotedDescriptor(status)?.let { client.setQuotedMessage(status.id, it) }
            val parts = client.sendStatusReply(status.senderJid, status.id, text, quoted).split("|")
            val realId = parts.getOrNull(0)
            val ts = parts.getOrNull(1)?.toLongOrNull()
            if (realId != null && ts != null) {
                db.messageDao().reconcileMessageId(tempId, realId, ts)
                db.messageDao().advanceStatus(realId, "sent")
            }
            replied(chat)
            true
        } catch (e: Exception) {
            Log.w("ChatSession", "status reply failed", e)
            db.messageDao().setStatus(tempId, "failed")
            false
        }
    }

    // ---- older history ----
    private val _olderArrived = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    /** Emits when older messages asked for with [requestOlderMessages] have arrived. */
    val olderArrived: SharedFlow<Unit> = _olderArrived.asSharedFlow()

    /**
     * Asks the phone for the messages before the oldest one this device has for [chatJid], as
     * WhatsApp Web does when you scroll to the top. False when there's nothing to start from or
     * the request couldn't be sent.
     */
    suspend fun requestOlderMessages(chatJid: String): Boolean = withContext(Dispatchers.IO) {
        val oldest = db.messageDao().oldestRemote(chatJid) ?: return@withContext false
        runCatching {
            client.requestOlderMessages(chatJid, oldest.messageId, oldest.fromMe, oldest.timestamp, OLDER_PAGE.toLong())
        }.onFailure { Log.w("ChatSession", "older messages request failed", it) }.isSuccess
    }

    // ---- edit ----
    /** Changes the text or caption of a sent message. False when WhatsApp could not be told. */
    suspend fun editMessage(messageId: String, text: String): Boolean = scope.async(Dispatchers.IO) {
        val message = db.messageDao().getById(messageId) ?: return@async false
        val editable = canEditContent(
            message.chatJid, message.messageId, message.fromMe, message.isDeleted, message.isForwarded,
            message.status, message.mediaType, message.mediaCaption,
            message.editSource != null || message.mediaKey?.isNotEmpty() == true
        )
        if (!editable || nowSec() - message.timestamp > editWindowSec(message.chatJid)) return@async false
        val quotedId = message.quotedId.orEmpty()
        val quotedSender = message.quotedSenderJid.orEmpty()
        val quotedText = message.quotedText.orEmpty()
        try {
            message.quotedId?.let { prepareQuote(it) }
            if (message.mediaType == null) {
                client.editMessage(message.chatJid, messageId, text, quotedId, quotedSender, quotedText)
            } else {
                client.editCaption(
                    message.chatJid, messageId, text, message.editSource ?: ByteArray(0), message.mediaType,
                    message.mediaFileName.orEmpty(),
                    message.mediaUrl.orEmpty(), message.mediaDirectPath.orEmpty(), message.mediaKey ?: ByteArray(0),
                    message.mediaFileEncSha256 ?: ByteArray(0), message.mediaFileSha256 ?: ByteArray(0),
                    message.mediaFileLength ?: 0L, message.mediaMimetype.orEmpty(),
                    message.mediaThumbnail ?: ByteArray(0), quotedId, quotedSender, quotedText
                )
            }
            applyEdit(messageId, text)
            true
        } catch (e: Exception) {
            Log.e("ChatSession", "edit failed", e)
            false
        }
    }.await()

    // ---- pin ----
    fun pinMessage(chatJid: String, messageId: String, senderJid: String, fromMe: Boolean, durationSecs: Long) {
        scope.launch {
            try {
                client.pinMessage(chatJid, if (fromMe) "" else senderJid, messageId, true, durationSecs)
                val now = System.currentTimeMillis()
                db.messageDao().setPinned(messageId, true, now, now + durationSecs * 1000)
            } catch (e: Exception) {
                Log.e("ChatSession", "pin failed", e)
                _events.tryEmit(LoginEvent.Error("Couldn't pin message"))
            }
        }
    }

    fun unpinMessage(chatJid: String, messageId: String, senderJid: String, fromMe: Boolean) {
        scope.launch {
            try {
                client.pinMessage(chatJid, if (fromMe) "" else senderJid, messageId, false, 0L)
                db.messageDao().setPinned(messageId, false, 0L, 0L)
            } catch (e: Exception) {
                Log.e("ChatSession", "unpin failed", e)
                _events.tryEmit(LoginEvent.Error("Couldn't unpin message"))
            }
        }
    }

    // ---- forward ----
    fun forwardMessages(ids: List<String>, targets: List<String>) {
        if (ids.isEmpty() || targets.isEmpty()) return
        scope.launch {
            // off: forwards go out as ordinary new messages, with no "Forwarded" label anywhere
            val label = settingsRepo.getBoolean(FORWARDED_LABEL_KEY, true)
            val sources = ids.chunked(500).flatMap { db.messageDao().getByIds(it) }
                .sortedBy { it.timestamp }
            for (target in targets) for (src in sources) {
                if (src.isDeleted || ViewOnceKind.fromWireType(src.mediaType) != null || src.mediaType == POLL_MESSAGE_TYPE) continue
                if (src.mediaType == null) forwardText(src, target, label) else forwardMedia(src, target, label)
            }
        }
    }

    private suspend fun forwardText(src: MessageEntity, target: String, label: Boolean) {
        val tempId = newLocalId()
        db.messageDao().insert(
            MessageEntity(
                messageId = tempId, chatJid = target, senderJid = client.getOwnJID(),
                text = src.text, timestamp = nowSec(), fromMe = true, isRead = true,
                status = "sending", isForwarded = label
            )
        )
        try {
            val sent = if (label) client.sendForwardedText(target, src.text) else client.sendTextMessage(target, src.text)
            val parts = sent.split("|")
            val realId = parts.getOrNull(0)
            val ts = parts.getOrNull(1)?.toLongOrNull()
            if (realId != null && ts != null) {
                db.messageDao().reconcileMessageId(tempId, realId, ts)
                db.messageDao().advanceStatus(realId, "sent")
            }
            replied(target)
        } catch (e: Exception) {
            db.messageDao().setStatus(tempId, "failed")
            _events.tryEmit(LoginEvent.Error(e.message ?: "forward_failed"))
        }
    }

    private fun extFor(type: String?, fileName: String?): String = when (type) {
        "video" -> "mp4"
        "voice" -> "ogg"
        "sticker" -> "webp"
        "audio", "document" ->
            safeMediaExtension(fileName, if (type == "audio") "ogg" else "bin")
        else -> "jpg"
    }

    private fun ensureLocalMedia(src: MessageEntity): String? {
        src.mediaLocalPath?.takeIf { File(it).exists() }?.let { return it }
        val type = src.mediaType ?: return null
        val key = src.mediaKey ?: return null
        val out = File(mediaDir, "forwarded_src/fwd_src_${safeFileName(src.messageId)}.${extFor(type, src.mediaFileName)}")
        val ok = downloadMedia(
            type, src.mediaUrl ?: "", src.mediaDirectPath ?: "", key,
            src.mediaFileEncSha256 ?: ByteArray(0), src.mediaFileSha256 ?: ByteArray(0),
            src.mediaFileLength ?: 0L, src.messageId, out.absolutePath
        )
        return if (ok) out.absolutePath else null
    }

    private suspend fun forwardMedia(src: MessageEntity, target: String, label: Boolean) {
        if (src.mediaType == "sticker") { forwardSticker(src, target, label); return }

        val source = ensureLocalMedia(src)
        if (source == null) {
            _events.tryEmit(LoginEvent.Error("Media is no longer available to forward"))
            return
        }
        val copy = File(mediaDir, "forwarded/fwd_${System.nanoTime()}.${extFor(src.mediaType, src.mediaFileName)}")
        copy.parentFile?.mkdirs()
        runCatching { File(source).copyTo(copy, overwrite = true) }
            .onFailure { _events.tryEmit(LoginEvent.Error("Couldn't prepare file")); return }

        val tempId = newLocalId()
        db.messageDao().insert(
            MessageEntity(
                messageId = tempId, chatJid = target, senderJid = client.getOwnJID(),
                text = src.mediaCaption ?: "", timestamp = nowSec(), fromMe = true, isRead = true,
                mediaType = src.mediaType, mediaCaption = src.mediaCaption, mediaMimetype = src.mediaMimetype,
                mediaLocalPath = copy.absolutePath, mediaThumbnail = src.mediaThumbnail,
                mediaFileName = src.mediaFileName, mediaSeconds = src.mediaSeconds,
                mediaWaveform = src.mediaWaveform.takeIf { src.mediaType == "voice" }, status = "sending", isForwarded = label
            )
        )
        val path = copy.absolutePath
        val thumb = src.mediaThumbnail ?: ByteArray(0)
        runUpload(tempId, "forward") {
            if (label) client.markForwarded(tempId)
            when (src.mediaType) {
                "image" -> client.sendImageMessage(target, path, src.mediaCaption ?: "", thumb, tempId)
                "video" -> client.sendVideoMessage(target, path, src.mediaCaption ?: "", thumb, tempId)
                "document" -> client.sendDocumentMessage(target, path, src.mediaFileName ?: "document", src.mediaMimetype ?: "", src.mediaCaption ?: "", tempId)
                "voice" -> client.sendAudioMessage(target, path, (src.mediaSeconds ?: 1).toLong(), true, src.mediaWaveform ?: ByteArray(0), "audio/ogg; codecs=opus", tempId)
                "audio" -> client.sendAudioMessage(target, path, (src.mediaSeconds ?: 0).toLong(), false, ByteArray(0), src.mediaMimetype ?: "", tempId)
                else -> error("unsupported media type")
            }
        }
    }

    private suspend fun forwardSticker(src: MessageEntity, target: String, label: Boolean) {
        val path = ensureLocalMedia(src)
        val hasSound = src.stickerAudio != null || src.stickerAudioPath != null
        val sound = if (hasSound) stickerSoundPath(src.messageId) else null
        if (path == null || (hasSound && sound == null)) {
            _events.tryEmit(LoginEvent.Error("Sticker is no longer available to forward"))
            return
        }
        if (sound != null) {
            val forwarded = createdStickerEntity(
                target, path, StickerFiles.info(path).animated, sound, getAudioDuration(appContext, sound)
            ).copy(isForwarded = label)
            if (label) client.markForwarded(forwarded.messageId)
            enqueueMedia(null, forwarded)
            return
        }
        val info = StickerFiles.info(path)
        val tempId = newLocalId()
        db.messageDao().insert(
            MessageEntity(
                messageId = tempId, chatJid = target, senderJid = client.getOwnJID(),
                text = "", timestamp = nowSec(), fromMe = true, isRead = true,
                mediaType = "sticker", mediaMimetype = "image/webp",
                mediaLocalPath = path, mediaAnimated = info.animated, status = "sending"
            )
        )
        try {
            val parts = client.sendStickerMessage(
                target, path, info.animated, info.width.toLong(), info.height.toLong(), tempId
            ).split("|")
            val realId = parts.getOrNull(0)
            val ts = parts.getOrNull(1)?.toLongOrNull()
            if (realId != null && ts != null) {
                db.messageDao().reconcileMessageId(tempId, realId, ts)
                db.messageDao().advanceStatus(realId, "sent")
            }
            replied(target)
        } catch (e: Exception) {
            db.messageDao().setStatus(tempId, "failed")
            _events.tryEmit(LoginEvent.Error(e.message ?: "forward_failed"))
        }
    }

    private fun saveSticker(
        url: String, directPath: String, mediaKey: ByteArray?, encSha: ByteArray?, sha: ByteArray?,
        fileLength: Long, mimetype: String, animated: Boolean, width: Long, height: Long, favorite: Boolean,
        soundRef: ByteArray? = null, fetch: Boolean = false
    ) {
        if (encSha == null || encSha.isEmpty()) return
        val id = encSha.toHex()
        scope.launch {
            runCatching {
                db.stickerDao().insertIgnore(StickerEntity(
                    id, url, directPath, mediaKey ?: ByteArray(0), encSha, sha ?: ByteArray(0), fileLength,
                    mimetype.ifBlank { "image/webp" }, animated, width.toInt(), height.toInt(),
                    isFavorite = favorite, receivedAt = System.currentTimeMillis()
                ))
                if (sha != null && sha.isNotEmpty()) db.stickerDao().updateDownloadDetails(id, url, directPath, mediaKey ?: ByteArray(0), sha, fileLength)
                if (favorite) db.stickerDao().setFavorite(id, true)
                soundRef?.let { db.stickerDao().setSoundRefIfMissing(id, it) }
                // shown straight away under a message, so it can't wait until someone opens the panel
                if (fetch) db.stickerDao().getById(id)?.takeIf { it.localPath == null }?.let(::downloadSticker)
                // a fresh copy of a picture that failed is a new chance to fetch it
                if (sha != null && (_failedStickers.value.isNotEmpty() || _goneStickers.value.isNotEmpty())) {
                    val same = db.stickerDao().findByContent(sha).mapTo(HashSet()) { it.id }
                    _failedStickers.update { it - same }
                    forgetGoneStickers(same)
                }
            }.onFailure { Log.w("ChatSession", "saveSticker failed", it) }
        }
    }

    private val STICKER_FETCH_PATIENCE_MS = 45_000L
    private val reuploadAsked: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private fun askPhoneForSticker(sha: ByteArray) {
        if (sha.size != 32 || !reuploadAsked.add(sha.toHex())) return
        scope.launch {
            runCatching { client.requestStickerReupload(sha.toHex()) }
                .onFailure { Log.w("ChatSession", "sticker re-upload request failed: ${it.message}") }
        }
    }

    private fun stickerReuploaded(
        url: String, directPath: String, mediaKey: ByteArray?, encSha: ByteArray?, sha: ByteArray?, fileLength: Long
    ) {
        if (sha == null || sha.isEmpty() || encSha == null || encSha.isEmpty() || directPath.isBlank()) return
        scope.launch {
            runCatching {
                db.stickerDao().refreshLink(sha, url, directPath, mediaKey ?: ByteArray(0), encSha, fileLength)
                val same = db.stickerDao().findByContent(sha)
                val ids = same.mapTo(HashSet()) { it.id }
                _failedStickers.update { it - ids }
                forgetGoneStickers(ids)
                same.filter { it.localPath == null || !File(it.localPath).exists() }.forEach(::downloadSticker)
            }.onFailure { Log.w("ChatSession", "sticker re-upload not applied", it) }
        }
    }

    private val stickerFetcher = StickerFetcher { link, target ->
        try {
            client.downloadMedia(
                encodeMediaRef("sticker", link.url, link.directPath, link.mediaKey, link.fileEncSha256,
                    link.fileSha256, link.fileLength),
                target.relativeTo(mediaDir).invariantSeparatorsPath
            )
            null
        } catch (e: Exception) {
            Log.w("ChatSession", "sticker download failed: ${e.message}")
            e.message.orEmpty()
        }
    }

    /** Reads which stickers were found to be gone, letting old findings be checked again. */
    private fun loadGoneStickers() {
        val oldest = System.currentTimeMillis() - GONE_STICKER_MEMORY_MS
        _goneStickers.value = prefs.all.filter { (key, since) ->
            key.startsWith(GONE_STICKER_KEY) && since is Long && since > oldest
        }.keys.mapTo(HashSet()) { it.removePrefix(GONE_STICKER_KEY) }
    }

    private fun rememberGoneSticker(id: String) {
        prefs.edit().putLong(GONE_STICKER_KEY + id, System.currentTimeMillis()).apply()
        _goneStickers.update { it + id }
    }

    private fun forgetGoneStickers(ids: Set<String>) {
        val found = ids.filter { it in _goneStickers.value }
        if (found.isEmpty()) return
        prefs.edit().apply { found.forEach { remove(GONE_STICKER_KEY + it) } }.apply()
        _goneStickers.update { it - found.toSet() }
    }

    private suspend fun ensureStickerFile(sticker: StickerEntity): String? {
        sticker.localPath?.let { if (File(it).exists()) return it }
        val dir = File(mediaDir, "stickers").apply { mkdirs() }
        val file = File(dir, "${safeFileName(sticker.id)}.webp")
        if (!file.exists() || file.length() == 0L) {
            val same = db.stickerDao().findByContent(sticker.fileSha256)
            val messages = db.messageDao().findStickerMessages(sticker.fileSha256, sticker.fileEncSha256)
            val copies = same.mapNotNull { it.localPath } + messages.mapNotNull { it.mediaLocalPath }
            // the sticker's own link first, then those of other uploads of the same picture
            val links = (listOf(sticker) + same).map { it.link() } + messages.mapNotNull { it.stickerLink() }
            val fetched = stickerFetcher.fetch(file, sticker.fileSha256, copies, links)
            if (fetched == StickerFetch.GONE) {
                rememberGoneSticker(sticker.id)
                askPhoneForSticker(sticker.fileSha256)
            }
            if (fetched != StickerFetch.FETCHED) return null
        }
        db.stickerDao().setLocalPath(sticker.id, file.absolutePath)
        return file.absolutePath
    }

    /** Adds or removes a sticker in the local picker, including stickers created on this device. */
    suspend fun toggleMessageSticker(messageId: String) {
        val message = db.messageDao().getById(messageId) ?: return
        val path = ensureLocalMedia(message) ?: return
        val enc = message.mediaFileEncSha256 ?: ByteArray(0)
        val id = if (enc.isNotEmpty()) enc.toHex() else "local_" + java.security.MessageDigest.getInstance("SHA-256").digest(File(path).readBytes()).toHex()
        val dao = db.stickerDao()
        val existing = dao.getById(id) ?: dao.getByPath(path)
        val stickerId = existing?.id ?: id
        if (existing != null) {
            dao.setFavorite(existing.id, !existing.isFavorite)
        } else {
            val info = StickerFiles.info(path)
            dao.insertIgnore(StickerEntity(id, message.mediaUrl.orEmpty(), message.mediaDirectPath.orEmpty(),
                message.mediaKey ?: ByteArray(0), enc, message.mediaFileSha256 ?: ByteArray(0),
                message.mediaFileLength ?: 0L, message.mediaMimetype ?: "image/webp", info.animated,
                info.width, info.height, localPath = path, isFavorite = true, receivedAt = System.currentTimeMillis()))
        }
        // the sticker keeps its sound, so it still plays after this message is deleted
        message.stickerAudio?.let { dao.setSoundRefIfMissing(stickerId, it) }
        if (message.stickerAudio == null && message.stickerAudioPath != null) {
            stickerSoundPath(message.messageId)?.let { keepStickerSound(stickerId, it) }
        }
    }

    /**
     * The sound of a sticker from the panel, downloading it if needed. It comes from the sticker
     * itself where possible, otherwise from a message it arrived in, and is then kept with the sticker.
     */
    suspend fun stickerSound(sticker: StickerEntity): String? = withContext(Dispatchers.IO) {
        val current = db.stickerDao().getById(sticker.id) ?: sticker
        current.soundPath?.takeIf { File(it).isFile }?.let { return@withContext it }
        current.soundRef?.let { ref ->
            val file = File(mediaDir, "stickers/sound_${safeFileName(current.id)}.ogg")
            val ok = runCatching {
                client.downloadMedia(ref, file.relativeTo(mediaDir).invariantSeparatorsPath)
            }.onFailure { Log.w("ChatSession", "sticker sound download failed", it) }.isSuccess
            if (ok && file.isFile) {
                db.stickerDao().setSoundPath(current.id, file.absolutePath)
                return@withContext file.absolutePath
            }
        }
        val message = db.messageDao().findSoundSticker(current.fileEncSha256, current.localPath.orEmpty())
            ?: return@withContext null
        val path = stickerSoundPath(message.messageId) ?: return@withContext null
        keepStickerSound(current.id, path)
    }

    /** Copies a sound into the sticker folder, so that it outlives its message. */
    private suspend fun keepStickerSound(stickerId: String, path: String): String {
        val target = File(mediaDir, "stickers/sound_${safeFileName(stickerId)}.ogg")
        return runCatching {
            target.parentFile?.mkdirs()
            File(path).copyTo(target, overwrite = true)
            db.stickerDao().setSoundPath(stickerId, target.absolutePath)
            target.absolutePath
        }.getOrDefault(path)
    }

    fun downloadSticker(sticker: StickerEntity) {
        if (!stickerDownloading.add(sticker.id)) return
        _failedStickers.update { it - sticker.id }
        if (sticker.id in _goneStickers.value) reuploadAsked.remove(sticker.fileSha256.toHex())
        scope.launch {
            val watchdog = launch {
                delay(STICKER_FETCH_PATIENCE_MS)
                if (sticker.id !in _goneStickers.value) _failedStickers.update { it + sticker.id }
            }
            var path: String? = null
            try {
                path = ensureStickerFile(sticker)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ChatSession", "could not fetch the sticker", e)
            } finally {
                watchdog.cancel()
                stickerDownloading.remove(sticker.id)
                if (path == null) {
                    if (sticker.id !in _goneStickers.value) _failedStickers.update { it + sticker.id }
                } else {
                    _failedStickers.update { it - sticker.id }
                }
            }
        }
    }

    fun sendSticker(chatJid: String, sticker: StickerEntity, quote: Quote? = null): Boolean {
        scope.launch {
            val path = ensureStickerFile(sticker)
            if (path == null) { _events.tryEmit(LoginEvent.Error("sticker_unavailable")); return@launch }
            val info = StickerFiles.info(path)
            val hasSound = sticker.soundRef != null || sticker.soundPath != null ||
                db.messageDao().findSoundSticker(sticker.fileEncSha256, path) != null
            if (hasSound) {
                val sound = stickerSound(sticker)
                if (sound == null) { _events.tryEmit(LoginEvent.Error("sticker_unavailable")); return@launch }
                if (enqueueMedia(quote, createdStickerEntity(chatJid, path, info.animated, sound, getAudioDuration(appContext, sound)))) {
                    db.stickerDao().touch(sticker.id, System.currentTimeMillis())
                }
                return@launch
            }
            val tempId = "local_${System.nanoTime()}"
            val now = System.currentTimeMillis() / 1000
            db.messageDao().insert(MessageEntity(messageId = tempId, chatJid = chatJid, senderJid = client.getOwnJID(),
                text = "", timestamp = now, fromMe = true, isRead = true, mediaType = "sticker", mediaMimetype = "image/webp",
                mediaLocalPath = path, mediaAnimated = info.animated, status = "sending").withQuote(quote))
            try {
                quote?.let {
                    prepareQuote(it.id)
                    client.setReplyContext(tempId, it.id, it.senderJid, it.text)
                }
                val result = client.sendStickerMessage(
                    chatJid, path, info.animated, info.width.toLong(), info.height.toLong(), tempId
                )
                val parts = result.split("|")
                val realId = parts.getOrNull(0)
                val realTimestamp = parts.getOrNull(1)?.toLongOrNull()
                if (realId != null && realTimestamp != null) {
                    db.messageDao().reconcileMessageId(tempId, realId, realTimestamp)
                    db.messageDao().advanceStatus(realId, "sent")
                }
                db.stickerDao().touch(sticker.id, System.currentTimeMillis())
                replied(chatJid, quote?.id)
            } catch (e: Exception) {
                db.messageDao().setStatus(tempId, "failed")
                _events.tryEmit(LoginEvent.Error(e.message ?: "send_sticker_failed"))
            }
        }
        return true
    }

    private fun createdStickerEntity(
        chatJid: String, path: String, animated: Boolean, soundPath: String?, soundSeconds: Int
    ) = MessageEntity(
        messageId = messageRepository.newLocalId(), chatJid = chatJid, senderJid = client.getOwnJID(),
        text = "", timestamp = nowSec(), fromMe = true, isRead = true, mediaType = "sticker",
        mediaMimetype = "image/webp", mediaLocalPath = path, mediaAnimated = animated,
        stickerAudioPath = soundPath, mediaSeconds = soundSeconds?.toLong().takeIf { soundPath != null }, status = "sending"
    )

    /**
     * Sends a sticker made in the app; [soundPath] makes it a sound sticker. Takes ownership of both
     * files, moving them out of the cache so the chat can keep showing and replaying them.
     */
    fun sendCreatedSticker(
        chatJid: String, stickerPath: String, animated: Boolean, soundPath: String?, soundSeconds: Int,
        quote: Quote? = null
    ): Boolean {
        val directory = File(mediaDir, "stickers_created").apply { mkdirs() }
        fun keep(path: String): String {
            val source = File(path)
            val target = File(directory, source.name)
            if (!source.renameTo(target)) {
                source.copyTo(target, overwrite = true)
                source.delete()
            }
            return target.absolutePath
        }
        val entity = try {
            createdStickerEntity(chatJid, keep(stickerPath), animated, soundPath?.let(::keep), soundSeconds)
        } catch (e: IOException) {
            Log.e("ChatSession", "could not keep the new sticker", e)
            _events.tryEmit(LoginEvent.Error("send_sticker_failed"))
            return false
        }
        return enqueueMedia(quote, entity)
    }

    /**
     * Adds a sticker made in the app to the favorites, keeping its own copies of the files. A copy
     * is taken at once, so the caller may go on to send the originals.
     */
    suspend fun saveCreatedSticker(stickerPath: String, soundPath: String?): Boolean {
        // read before suspending: sending moves these files away
        val picture = runCatching { File(stickerPath).readBytes() }.getOrNull() ?: return false
        val sound = soundPath?.let { runCatching { File(it).readBytes() }.getOrNull() ?: return false }
        return withContext(Dispatchers.IO) {
            runCatching {
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                digest.update(picture)
                sound?.let(digest::update)
                val id = "local_" + digest.digest().toHex()
                val directory = File(mediaDir, "stickers").apply { mkdirs() }
                val file = File(directory, "$id.webp").apply { writeBytes(picture) }
                val soundFile = sound?.let { bytes -> File(directory, "sound_$id.ogg").apply { writeBytes(bytes) } }
                val info = StickerFiles.info(file.absolutePath)
                val dao = db.stickerDao()
                dao.insertIgnore(StickerEntity(
                    id, "", "", ByteArray(0), ByteArray(0), ByteArray(0), file.length(), "image/webp",
                    info.animated, info.width, info.height, localPath = file.absolutePath, isFavorite = true,
                    receivedAt = System.currentTimeMillis(), soundPath = soundFile?.absolutePath
                ))
                dao.setFavorite(id, true)
            }.onFailure { Log.w("ChatSession", "could not save the sticker", it) }.isSuccess
        }
    }

    private val soundDownloads = ConcurrentHashMap<String, Deferred<String?>>()

    /** The local audio file of a sound sticker, downloading it first if needed; null if it can't be had. */
    suspend fun stickerSoundPath(messageId: String): String? {
        val download = soundDownloads.computeIfAbsentCompat(messageId) {
            scope.async(Dispatchers.IO, start = CoroutineStart.LAZY) {
                try {
                    val message = db.messageDao().getById(messageId) ?: return@async null
                    message.stickerAudioPath?.takeIf { File(it).isFile }?.let { return@async it }
                    val reference = message.stickerAudio ?: return@async null
                    val file = File(mediaDir, "received/sound_${safeFileName(messageId)}.ogg")
                    client.downloadMedia(reference, file.relativeTo(mediaDir).invariantSeparatorsPath)
                    db.messageDao().setStickerAudioPath(messageId, file.absolutePath)
                    file.absolutePath
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("ChatSession", "sticker sound download failed", e)
                    null
                } finally {
                    soundDownloads.remove(messageId)
                }
            }
        }
        return download.await()
    }

    private fun <K : Any, V : Any> ConcurrentHashMap<K, V>.computeIfAbsentCompat(key: K, create: () -> V): V =
        synchronized(this) { get(key) ?: create().also { put(key, it) } }

    fun observeStatuses(): Flow<List<StatusEntity>> = db.statusDao().observeAll()
    fun observeKeepDeletedStatuses(): Flow<Boolean> = settingsRepo.observeBoolean("anti_delete_messages", false)

    /** People whose status updates are tucked into the Hidden section, on this phone only. */
    fun observeHiddenStatusSenders(): Flow<Set<String>> = settingsRepo.observeStringSet("hidden_status_senders")

    fun setStatusHidden(person: String, hidden: Boolean) {
        scope.launch { settingsRepo.setInStringSet("hidden_status_senders", person, hidden) }
    }

    fun sendTextStatus(text: String, backgroundColor: Long): Boolean {
        if (text.isBlank()) return false
        postStatus("text", text, backgroundColor, null) { client.sendTextStatus(text, backgroundColor) }
        return true
    }

    fun sendImageStatus(localFilePath: String, caption: String): Boolean {
        postStatus("image", caption, 0L, localFilePath) { client.sendImageStatus(localFilePath, caption) }
        return true
    }

    fun sendVideoStatus(localFilePath: String, caption: String): Boolean {
        postStatus("video", caption, 0L, localFilePath) { client.sendVideoStatus(localFilePath, caption) }
        return true
    }

    fun sendVoiceStatus(localFilePath: String, seconds: Int, waveform: ByteArray, backgroundColor: Long): Boolean {
        postStatus("voice", "", backgroundColor, localFilePath) {
            client.sendVoiceStatus(localFilePath, seconds.toLong(), waveform, backgroundColor)
        }
        return true
    }

    private val _postingStatus = MutableStateFlow(0)
    /** How many statuses are still being posted. */
    val postingStatus: StateFlow<Int> = _postingStatus.asStateFlow()

    private fun postStatus(mediaType: String, text: String, backgroundColor: Long, localPath: String?, send: () -> String) {
        _postingStatus.update { it + 1 }
        scope.launch {
            try {
                val parts = withContext(Dispatchers.IO) { send() }.split("|")
                val realId = parts.getOrNull(0)
                val realTimestamp = parts.getOrNull(1)?.toLongOrNull()
                if (realId != null && realTimestamp != null) {
                    val thumbnail = localPath?.let { path ->
                        withContext(Dispatchers.IO) {
                            when (mediaType) {
                                "image" -> generateImageThumbnail(path)
                                "video" -> generateVideoThumbnail(path)
                                else -> null
                            }
                        }
                    }
                    db.statusDao().upsert(
                        StatusEntity(
                            id = realId,
                            senderJid = client.getOwnJID(),
                            senderName = client.getOwnName().ifBlank { "You" },
                            timestamp = realTimestamp,
                            fromMe = true,
                            mediaType = mediaType,
                            text = text,
                            backgroundColor = backgroundColor,
                            url = "", directPath = "",
                            mediaKey = ByteArray(0),
                            fileEncSHA256 = ByteArray(0),
                            fileSHA256 = ByteArray(0),
                            fileLength = 0,
                            mimetype = "",
                            thumbnail = thumbnail ?: ByteArray(0),
                            localPath = localPath,
                            viewed = true,
                            expiresAt = realTimestamp * 1000L + STATUS_TTL_MS
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ChatSession", "posting a $mediaType status failed", e)
                _events.tryEmit(LoginEvent.Error(appContext.getString(R.string.ui_couldn_t_post_status)))
            } finally {
                _postingStatus.update { it - 1 }
            }
        }
    }

    fun observeStatusViewers(statusId: String) = db.statusDao().observeViewerRows(statusId)
    fun observeStatusViewerCounts() = db.statusDao().observeViewerCounts()
    suspend fun statusById(id: String) = db.statusDao().getById(id)
    fun observeContacts() = db.contactDao().observeAll()

    /** Address-book contacts that are on WhatsApp, by phone-number chat address, sorted by name. */
    suspend fun chatableContacts(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val arr = org.json.JSONArray(client.getSavedContactsJSON())
            (0 until arr.length()).map { arr.getJSONObject(it) }
                .map { it.optString("jid") to it.optString("name") }
                // a contact listed under both addresses is shown once, by phone number
                .filter { (jid, name) -> jid.endsWith("@s.whatsapp.net") && name.isNotBlank() }
                .distinctBy { it.first }
                .sortedBy { it.second.lowercase() }
        }.getOrElse {
            Log.w("ChatSession", "saved contacts failed", it)
            emptyList()
        }
    }

    /** The chat address of a phone number, null when it isn't on WhatsApp. Throws when it can't be checked. */
    suspend fun lookUpPhoneNumber(phone: String): String? = withContext(Dispatchers.IO) {
        client.lookUpPhoneNumber(phone).ifBlank { null }
    }

    fun markStatusViewed(senderJid: String, statusIds: List<String>) {
        if (statusIds.isEmpty()) return
        if (senderJid == client.getOwnJID()) return
        scope.launch {
            // watching anonymously: the status is marked as watched here, but its poster is not told
            if (settingsRepo.getBoolean(ANONYMOUS_STATUS_KEY, false)) {
                statusIds.forEach { db.statusDao().markViewed(it) }
                pendingReceipts.add(PendingReceipts.statusScope(senderJid), statusIds.map { PendingReceipts.Entry(it, senderJid) })
                return@launch
            }
            try {
                client.markStatusViewed(senderJid, statusIds.joinToString(","))
                statusIds.forEach { db.statusDao().markViewed(it) }
                // anything watched silently earlier from this person is told now too
                sendPendingStatusReceipts(senderJid)
            } catch (e: Exception) {
                Log.e("ChatSession", "markStatusViewed failed: ${e.message}")
            }
        }
    }

    fun observeAnonymousStatusView(): kotlinx.coroutines.flow.Flow<Boolean> = settingsRepo.observeBoolean(ANONYMOUS_STATUS_KEY, false)

    /** Tells a status poster about the statuses of theirs watched while read receipts were off. */
    suspend fun sendPendingStatusReceipts(senderJid: String): Boolean = withContext(Dispatchers.IO) {
        val scopeKey = PendingReceipts.statusScope(senderJid)
        val waiting = pendingReceipts.entries(scopeKey)
        if (waiting.isEmpty()) return@withContext true
        try {
            client.markStatusViewed(senderJid, waiting.joinToString(",") { it.id })
            pendingReceipts.remove(scopeKey, waiting.mapTo(HashSet()) { it.id })
            true
        } catch (e: Exception) {
            Log.w("ChatSession", "sending status receipts failed: ${e.message}")
            false
        }
    }

    /**
     * Something of yours went out to [chatJid]. This is what sends the read receipts held back
     * there when they are to follow a reply; opening the chat never does.
     */
    private fun replied(chatJid: String, quotedId: String? = null) {
        scope.launch {
            if (settingsRepo.getBoolean(RECEIPTS_ON_REPLY_KEY, false)) sendPendingChatReceipts(chatJid)
            // replying to a voice note is what tells its sender that it was played, when that was held back
            if (quotedId != null) sendPendingPlayed(chatJid, quotedId)
        }
    }

    /**
     * A voice note you received has started playing. It is marked played here, which the voice
     * bubble shows; its sender is told now, or when you reply to it if played receipts are off.
     */
    suspend fun voicePlayed(messageId: String) = withContext(Dispatchers.IO) {
        val message = db.messageDao().getById(messageId) ?: return@withContext
        if (message.fromMe || message.mediaType != "voice" || message.chatJid.endsWith("@newsletter")) return@withContext
        val before = db.receiptDao().forMessage(messageId).any { it.jid == OPENED_BY_ME && it.playedAt > 0 }
        markOpenedByMe(messageId)
        if (settingsRepo.getBoolean(PLAYED_RECEIPTS_KEY, true)) {
            // told once; and anything held back earlier in this chat goes out with it
            if (!before) markPlayedOnServer(message.chatJid, listOf(messageId), message.senderJid)
            sendPendingPlayed(message.chatJid, null)
        } else if (!before) {
            pendingReceipts.add(playedScope(message.chatJid), listOf(PendingReceipts.Entry(messageId, message.senderJid)))
        }
    }

    /** Tells the senders of the voice notes in [chatJid] played while played receipts were off: only [only], or all. */
    private suspend fun sendPendingPlayed(chatJid: String, only: String?) {
        val scopeKey = playedScope(chatJid)
        pendingReceipts.entries(scopeKey).filter { only == null || it.id == only }
            .groupBy { it.sender }.forEach { (sender, list) ->
                if (markPlayedOnServer(chatJid, list.map { it.id }, sender)) {
                    pendingReceipts.remove(scopeKey, list.mapTo(HashSet()) { it.id })
                }
            }
    }

    private fun markPlayedOnServer(chatJid: String, messageIds: List<String>, senderJid: String): Boolean {
        return try {
            client.markPlayed(chatJid, messageIds.joinToString(","), senderJid)
            true
        } catch (e: Exception) {
            Log.w("ChatSession", "markPlayed failed for $chatJid: ${e.message}")
            false
        }
    }

    /** Tells the senders of messages in [chatJid] read while read receipts were off. */
    suspend fun sendPendingChatReceipts(chatJid: String): Boolean = withContext(Dispatchers.IO) {
        val waiting = pendingReceipts.entries(chatJid)
        var allSent = true
        waiting.groupBy { it.sender }.forEach { (sender, list) ->
            if (markChatReadOnServer(chatJid, list.map { it.id }, sender)) {
                pendingReceipts.remove(chatJid, list.mapTo(HashSet()) { it.id })
            } else allSent = false
        }
        allSent
    }

    fun downloadStatusMedia(status: StatusEntity) {
        if (status.mediaType.lowercase() !in setOf("image", "video", "voice")) return
        status.localPath?.let { if (File(it).exists()) return }
        if (!statusDownloading.add(status.id)) return
        scope.launch {
            val outDir = File(mediaDir, "status").apply { mkdirs() }
            val ext = when (status.mediaType.lowercase()) {
                "image" -> "jpg"
                "voice" -> "ogg"
                else -> "mp4"
            }
            val outFile = File(outDir, "${safeFileName(status.id)}.$ext")
            try {
                client.downloadMedia(encodeMediaRef(status.mediaType, status.url, status.directPath,
                    status.mediaKey, status.fileEncSHA256, status.fileSHA256, status.fileLength),
                    outFile.canonicalFile.relativeTo(mediaDir.canonicalFile).path)
                db.statusDao().setLocalPath(status.id, outFile.absolutePath)
            } catch (e: Exception) {
                Log.e("ChatSession", "downloadStatusMedia failed: ${e.message}")
            } finally {
                statusDownloading.remove(status.id)
            }
        }
    }

    fun deleteStatus(status: StatusEntity) {
        scope.launch {
            if (status.fromMe) {
                runCatching { client.revokeStatus(status.id) }
                    .onFailure { Log.e("ChatSession", "revokeStatus failed: ${it.message}", it) }
            }
            statusRepository.deleteLocal(status)
        }
    }

    private var channelJob: Job? = null

    private val channelFetchedAt = ConcurrentHashMap<String, Long>()
    private val channelInfoAt = ConcurrentHashMap<String, Long>()

    suspend fun refreshChannelInfo(jid: String) {
        val last = channelInfoAt[jid] ?: 0L
        if (System.currentTimeMillis() - last < 5 * 60_000L) return
        withContext(Dispatchers.IO) {
            runCatching {
                saveChannel(org.json.JSONObject(client.getChannelInfoJSON(jid)))
                channelInfoAt[jid] = System.currentTimeMillis()
            }.onFailure { Log.w("ChatSession", "channel info failed: ${it.message}") }
        }
    }

    /** Stores what WhatsApp said about a channel, keeping what it left out this time. */
    private suspend fun saveChannel(o: org.json.JSONObject, withPicture: Boolean = true) {
        val jid = o.optString("jid")
        if (jid.isBlank()) return
        db.withTransaction {
            val old = db.channelDao().getByJid(jid)
            val name = o.optString("name").ifBlank { old?.name ?: "Channel" }
            val channel = com.whatsgo2.app.core.db.ChannelEntity(
                jid = jid, name = name,
                description = o.optString("description").ifBlank { old?.description.orEmpty() },
                subscribers = o.optLong("subscribers").takeIf { it > 0 } ?: old?.subscribers ?: 0L,
                verified = o.optBoolean("verified"),
                muted = o.optBoolean("muted"),
                role = o.optString("role").ifBlank { old?.role.orEmpty() },
                invite = o.optString("invite").ifBlank { old?.invite.orEmpty() },
                reactions = o.optString("reactions").ifBlank { old?.reactions.orEmpty() },
                createdAt = o.optLong("createdAt").takeIf { it > 0 } ?: old?.createdAt ?: 0L
            )
            db.contactDao().upsertName(jid, name)
            db.channelDao().upsert(channel)
            if (channel.canPost) db.messageDao().claimChannelPosts(jid)
        }
        val picture = o.optString("pictureUrl")
        if (withPicture && picture.isNotBlank()) saveChannelAvatar(jid, picture)
    }

    // ---- channel settings ----
    suspend fun setChannelMuted(jid: String, muted: Boolean): Result<Unit> = channelCall("mute") {
        client.setChannelMuted(jid, muted)
        db.channelDao().setMuted(jid, muted)
    }

    suspend fun unfollowChannel(jid: String): Result<Unit> = channelCall("unfollow") {
        client.unfollowChannel(jid)
        forgetChannel(jid)
    }

    /** Permanently deletes a channel this account owns. */
    suspend fun deleteChannel(jid: String): Result<Unit> = channelCall("delete") {
        client.deleteChannel(jid)
        forgetChannel(jid)
    }

    /** What a channel link points to, without following it. */
    suspend fun previewChannel(link: String): Result<ChannelPreview> = channelCall("lookup") {
        val o = org.json.JSONObject(client.getChannelByInviteJSON(link))
        val jid = o.getString("jid")
        ChannelPreview(
            jid = jid,
            name = o.optString("name"),
            description = o.optString("description"),
            subscribers = o.optLong("subscribers"),
            verified = o.optBoolean("verified"),
            followed = db.channelDao().getByJid(jid) != null
        )
    }

    suspend fun followChannel(jid: String): Result<Unit> = channelCall("follow") {
        client.followChannel(jid)
        // the follow worked: a failed refresh only delays the details
        runCatching { saveChannel(org.json.JSONObject(client.getChannelInfoJSON(jid))) }
        syncChannels()
    }

    /**
     * Creates a channel, accepting WhatsApp's channel terms, which the person must have agreed to.
     * [picturePath] is a square JPEG. Returns the new channel's address.
     */
    suspend fun createChannel(name: String, description: String, picturePath: String?): Result<String> = channelCall("create") {
        val picture = picturePath?.let { File(it).readBytes() } ?: ByteArray(0)
        val o = org.json.JSONObject(client.createChannel(name, description, picture))
        if (o.optString("role").isBlank()) o.put("role", "owner")
        saveChannel(o)
        o.getString("jid")
    }

    private suspend fun forgetChannel(jid: String) {
        channelInfoAt.remove(jid)
        channelFetchedAt.remove(jid)
        db.withTransaction {
            db.channelDao().deleteByJids(listOf(jid))
            db.messageDao().deleteReceiptsForChat(jid)
            db.messageDao().deleteChat(jid)
            db.chatStateDao().clear(jid)
        }
    }

    /** Runs a channel change on the session scope, so that leaving the screen doesn't stop it halfway. */
    private suspend fun <T> channelCall(what: String, block: suspend () -> T): Result<T> =
        scope.async(Dispatchers.IO) {
            try {
                Result.success(block())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ChatSession", "channel $what failed: ${e.message}")
                Result.failure(e)
            }
        }.await()

    private val _channelLoading = MutableStateFlow(false)
    val channelLoading: StateFlow<Boolean> = _channelLoading

    fun openChannel(jid: String) {
        channelJob?.cancel()
        channelJob = scope.launch {
            // wait for Go connect (cold start). max ~20s
            var waited = 0
            while (isActive && !connected.get() && waited < 20_000) {
                _channelLoading.value = true
                delay(300); waited += 300
            }

            val stale = System.currentTimeMillis() - (channelFetchedAt[jid] ?: 0L) > 60_000L
            if (stale) {
                launch {
                    _channelLoading.value = true
                    var attempt = 0
                    while (isActive && attempt < 3) {
                        val ok = runCatching { client.loadChannelHistory(jid, 30L) }
                            .onFailure { Log.w("ChatSession", "channel history failed: ${it.message}") }
                            .isSuccess
                        if (ok) { channelFetchedAt[jid] = System.currentTimeMillis(); break }
                        attempt++
                        delay(2000L * attempt)
                    }
                    _channelLoading.value = false
                }
            } else {
                _channelLoading.value = false
            }

            while (isActive) {
                val secs = runCatching { client.subscribeChannelLive(jid) }
                    .onFailure { Log.w("ChatSession", "channel live failed: ${it.message}") }
                    .getOrDefault(0L)
                delay(if (secs > 15) (secs - 10) * 1000L else 30_000L)
            }
        }
    }

    fun closeChannel() {
        channelJob?.cancel()
        channelJob = null
        _channelLoading.value = false
    }

    private suspend fun syncChannels() {
        runCatching {
            val json = withContext(Dispatchers.IO) { client.getSubscribedChannelsJSON() }
            val arr = org.json.JSONArray(json)
            val keep = ArrayList<String>(arr.length())
            val pics = ArrayList<Pair<String, String>>()
            db.withTransaction {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val jid = o.optString("jid")
                    if (jid.isBlank()) continue
                    saveChannel(o, withPicture = false)
                    keep.add(jid)
                    val pic = o.optString("pictureUrl")
                    if (pic.isNotBlank()) pics.add(jid to pic)
                }
                val keepSet = keep.toHashSet()
                db.channelDao().allJids().filterNot { it in keepSet }
                    .chunked(400).forEach { db.channelDao().deleteByJids(it) }
            }
            for ((jid, url) in pics) saveChannelAvatar(jid, url)

            val missing = keep.filter { j ->
                val p = db.contactDao().getByJid(j)?.avatarPath
                p == null || !File(p).exists()
            }.take(20)
            if (missing.isNotEmpty()) {
                scope.launch {
                    for (j in missing) {
                        refreshChannelInfo(j)
                        delay(500)
                    }
                }
            }
        }.onFailure { Log.e("ChatSession", "syncChannels failed: ${it.message}") }
    }

    private suspend fun saveChannelAvatar(jid: String, url: String) {
        val existing = db.contactDao().getByJid(jid)?.avatarPath
        if (existing != null && File(existing).exists()) return
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = http.newCall(okhttp3.Request.Builder().url(url).build())
                    .execute().use { r ->
                        if (r.code != 200) error("avatar ${r.code}")
                        r.body?.bytes() ?: error("empty")
                    }
                val dir = File(appContext.filesDir, "avatars").apply { mkdirs() }
                val f = File(dir, jid.replace("@", "_at_").replace(".", "_dot_") + ".jpg")
                f.writeBytes(bytes)
                db.contactDao().updateAvatarPath(jid, f.absolutePath)
            }.onFailure { Log.w("ChatSession", "channel avatar failed: ${it.message}") }
        }
    }


    private fun enqueueAvatar(jid: String) {
        if (jid.isBlank()) return
        if (jid.endsWith("@broadcast")) return
        if (jid.endsWith("@newsletter")) return
        if (!avatarQueued.add(jid)) return
        avatarRefreshQueue.trySend(jid)
    }


    private fun runPostConnectTasks() {
        scope.launch {
            delay(3000)
            prefetchProfile()
            syncSavedContacts()
            syncChannels()
            syncGroupsWithRetry()
        }
    }

    private suspend fun syncGroupsWithRetry() {
        if (prefs.getLong("groups_synced_at", 0L) > 0L) return
        repeat(4) { attempt ->
            val ok = runCatching {
                val json = withContext(Dispatchers.IO) { client.getJoinedGroupsJSON() }
                val arr = org.json.JSONArray(json)
                val ids = ArrayList<String>(arr.length())
                db.withTransaction {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val jid = obj.optString("jid")
                        val name = obj.optString("name")
                        if (jid.isNotBlank()) {
                            db.contactDao().upsertName(jid, name)
                            ids.add(jid)
                        }
                    }
                }
                prefs.edit().putLong("groups_synced_at", System.currentTimeMillis()).apply()
                Log.i("ChatSession", "Synced ${ids.size} groups")
            }.onFailure {
                Log.e("ChatSession", "syncGroups attempt $attempt failed: ${it.message}")
            }.isSuccess
            if (ok) return
            delay(5000L * (attempt + 1))
        }
    }

    suspend fun getContactAbout(jid: String): String = withContext(Dispatchers.IO) {
        runCatching { client.getContactAbout(jid) }.getOrDefault("")
    }

    fun ephemeralSeconds(jid: String): Long =
        prefs.getLong("ephemeral_${presenceKey(jid)}", 0L)

    suspend fun setDisappearing(jid: String, seconds: Long): Boolean = withContext(Dispatchers.IO) {
        runCatching { client.setDisappearing(jid, seconds) }
            .onSuccess { prefs.edit().putLong("ephemeral_${presenceKey(jid)}", seconds).apply() }
            .onFailure { Log.w("ChatSession", "setDisappearing failed: ${it.message}") }
            .isSuccess
    }

    suspend fun isBlocked(jid: String): Boolean = withContext(Dispatchers.IO) {
        val key = presenceKey(jid)
        runCatching {
            val arr = org.json.JSONArray(client.getBlockedJSON())
            var match = false
            var hasLid = false
            for (i in 0 until arr.length()) {
                val j = arr.getString(i)
                if (presenceKey(j) == key) match = true
                if (j.endsWith("@lid")) hasLid = true
            }
            (match || (hasLid && prefs.getBoolean("blocked_$key", false)))
                .also { prefs.edit().putBoolean("blocked_$key", it).apply() }
        }.getOrElse { prefs.getBoolean("blocked_$key", false) }
    }

    suspend fun setBlocked(jid: String, blocked: Boolean): Boolean = withContext(Dispatchers.IO) {
        runCatching { if (blocked) client.blockUser(jid) else client.unblockUser(jid) }
            .onSuccess { prefs.edit().putBoolean("blocked_${presenceKey(jid)}", blocked).apply() }
            .onFailure { Log.w("ChatSession", "setBlocked failed: ${it.message}") }
            .isSuccess
    }

    private fun prefetchProfile() {
        scope.launch {
            val name = runCatching { client.getOwnName() }.getOrNull()
            val phone = runCatching { client.getOwnPhone() }.getOrNull()
            val avatarUrl = runCatching { client.fetchOwnProfilePictureURL() }.getOrNull()
            val nameEdited = ProfileLocalEdits.isEdited(appContext, ProfileLocalEdits.Field.NAME)
            val avatarEdited = ProfileLocalEdits.isEdited(appContext, ProfileLocalEdits.Field.AVATAR)
            val profile = db.profileDao()
            profile.insertIfAbsent()
            if (!nameEdited) name?.takeIf(String::isNotBlank)?.let { profile.updateName(it) }
            phone?.takeIf(String::isNotBlank)?.let { profile.updatePhone(it) }
            if (!avatarEdited) avatarUrl?.takeIf(String::isNotBlank)?.let { profile.updateAvatar(it) }
        }
    }

    /** Your WhatsApp username, "" if you haven't set one. Fails when offline. */
    suspend fun fetchOwnUsername(): Result<String> = withContext(Dispatchers.IO) {
        runCatching { client.getOwnUsername() }
            .onFailure { Log.w("ChatSession", "fetching own username failed: ${it.message}") }
    }

    suspend fun setOwnName(name: String) = withContext(Dispatchers.IO) {
        client.setOwnName(name)
    }

    suspend fun setOwnAbout(about: String) = withContext(Dispatchers.IO) {
        client.setOwnAbout(about)
    }

    /** Who can see your last seen, online status, profile photo and about, and who can add you to groups. */
    suspend fun privacySettings(): Map<String, String> = withContext(Dispatchers.IO) {
        val json = org.json.JSONObject(client.getPrivacySettings())
        json.keys().asSequence().associateWith { json.getString(it) }
    }

    suspend fun setPrivacySetting(name: String, value: String) = withContext(Dispatchers.IO) {
        client.setPrivacySetting(name, value)
    }

    suspend fun setOwnAvatar(jpegPath: String) = withContext(Dispatchers.IO) {
        client.setOwnAvatar(jpegPath)
        forgetOwnAvatar()
    }

    private fun forgetOwnAvatar() {
        val own = runCatching { client.getOwnJID() }.getOrNull()?.takeIf { it.isNotBlank() } ?: return
        avatarFiles(avatarDir("avatars_full"), own).forEach { it.delete() }
        scope.launch { fetchPreviewAvatar(own, force = true) }
    }

    private val groupInfoCache = ConcurrentHashMap<String, GroupInfoData>()
    /** Bumped when a group changes, so a fetch that started before the change is run again. */
    private val groupInfoGeneration = ConcurrentHashMap<String, Int>()
    private val groupInfoFetches = HashMap<String, Deferred<GroupInfoData?>>()

    /** The group as last seen by this process; [observeGroupInfo] also reads the copy on disk. */
    fun cachedGroupInfo(jid: String): GroupInfoData? = groupInfoCache[jid]

    /**
     * A group's details: the saved copy at once, then whatever changes it. The server is asked only
     * when there is no copy, it is older than [GROUP_INFO_MAX_AGE_MS], or the group changed since.
     */
    fun observeGroupInfo(jid: String): Flow<GroupInfoData?> = channelFlow {
        db.groupInfoDao().observe(jid).distinctUntilChanged().collect { row ->
            val info = row?.let(::decodeGroupInfo)
            if (info != null) groupInfoCache[jid] = info
            send(info)
            if (info == null || isStale(row)) launch { fetchGroupInfo(jid) }
        }
    }.flowOn(Dispatchers.IO)

    /** Changes to groups: name, photo, members, permissions and the rest. */
    val groupAdmin by lazy { GroupAdmin(client, ::groupChangedByMe, ::handlePictureChanged) }

    private suspend fun groupChangedByMe(jid: String, local: (GroupInfoData) -> GroupInfoData) {
        groupInfoGeneration.merge(jid, 1, Int::plus)
        db.groupInfoDao().get(jid)?.let(::decodeGroupInfo)?.let { old ->
            val updated = local(old)
            groupInfoCache[jid] = updated
            db.groupInfoDao().upsert(GroupInfoEntity(jid, updated.toJson(), fetchedAt = 0L))
            if (updated.name != old.name) db.contactDao().upsertName(jid, updated.name)
        }
        scope.launch { fetchGroupInfo(jid) }
    }

    /** The people in your phone's contacts, as (JID, saved name). */
    suspend fun savedContacts(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val list = org.json.JSONArray(client.getSavedContactsJSON())
            List(list.length()) { i -> list.getJSONObject(i).let { it.optString("jid") to it.optString("name") } }
        }.onFailure { Log.w("ChatSession", "reading saved contacts failed: ${it.message}") }.getOrDefault(emptyList())
    }

    private fun isStale(row: GroupInfoEntity) = System.currentTimeMillis() - row.fetchedAt > GROUP_INFO_MAX_AGE_MS

    private fun decodeGroupInfo(row: GroupInfoEntity): GroupInfoData? =
        runCatching { GroupInfoData.fromJson(row.json) }
            .onFailure { Log.w("ChatSession", "saved group info is unreadable", it) }
            .getOrNull()

    /** Fetches a group from the server and saves it. Callers asking at the same time share one request. */
    suspend fun fetchGroupInfo(jid: String): GroupInfoData? {
        val fetch = synchronized(groupInfoFetches) {
            groupInfoFetches[jid] ?: scope.async(Dispatchers.IO, start = CoroutineStart.LAZY) {
                try {
                    var info: GroupInfoData?
                    var attempts = 0
                    do {
                        val generation = groupInfoGeneration[jid] ?: 0
                        info = requestGroupInfo(jid)
                        val changed = (groupInfoGeneration[jid] ?: 0) != generation
                        if (info != null) {
                            groupInfoCache[jid] = info
                            val fetchedAt = if (changed) 0L else System.currentTimeMillis()
                            runCatching { db.groupInfoDao().upsert(GroupInfoEntity(jid, info.toJson(), fetchedAt)) }
                                .onFailure { Log.w("ChatSession", "saving group info failed", it) }
                        }
                    } while (changed && ++attempts < 3)
                    info
                } finally {
                    synchronized(groupInfoFetches) { groupInfoFetches.remove(jid) }
                }
            }.also { groupInfoFetches[jid] = it }
        }
        return fetch.await()
    }

    init {
        scope.launch(Dispatchers.IO) {
            for ((jid, json, timestamp) in groupChanges) {
                runCatching { applyGroupChange(jid, GroupChange.parse(json), timestamp) }
                    .onFailure { Log.e("ChatSession", "group change could not be applied", it) }
            }
        }
    }

    /** Writes the notice into the chat and brings the saved group up to date. */
    private suspend fun applyGroupChange(jid: String, change: GroupChange, timestamp: Long) {
        if (!change.past) groupInfoGeneration.merge(jid, 1, Int::plus)
        val saved = db.groupInfoDao().get(jid)
        val old = saved?.let(::decodeGroupInfo)
        // names are looked up before the change is applied: someone who left is still listed
        val names = (listOfNotNull(change.actor) + change.targets).associate { it.jid to noticeName(it, old) }
        val text = GroupNoticeText.render(
            change,
            strings = { id, args -> appContext.getString(id, *args) },
            nameOf = { names[it.jid].orEmpty() },
            durationOf = ::disappearingDuration
        )
        if (old != null && !change.past) {
            val updated = old.applying(change)
            groupInfoCache[jid] = updated
            db.groupInfoDao().upsert(GroupInfoEntity(jid, updated.toJson(), fetchedAt = 0L))
        }
        // these kinds carry the group's name
        if (!change.past && change.kind in setOf("name", "created", "add", "join", "join_link") && change.value.isNotBlank()) {
            db.contactDao().upsertName(jid, change.value)
        }
        if (change.kind in setOf("add", "join", "join_link")) {
            for (who in change.targets) db.receiptDao().noteJoined(joinedKey(jid), who.jid, timestamp)
        }
        if (text != null) {
            db.messageDao().insertIgnore(
                MessageEntity(
                    messageId = change.id, chatJid = jid, senderJid = change.actor?.jid ?: jid,
                    text = text, timestamp = timestamp, fromMe = false, isRead = true,
                    mediaType = SYSTEM_MESSAGE_TYPE
                )
            )
        }
    }

    /** Your saved name for them, else the one the engine or the group list knows, else their number. */
    private suspend fun noticeName(person: NoticePerson, group: GroupInfoData?): String {
        val saved = db.contactDao().getName(person.jid)
            ?.takeIf { it.isNotBlank() && !PhoneFormatter.isPhoneLike(it) }
        return saved
            ?: person.name.takeIf { it.isNotBlank() && !PhoneFormatter.isPhoneLike(it) }
            ?: group?.members?.firstOrNull { it.jid == person.jid }?.name?.takeIf { it.isNotBlank() }
            ?: if (person.jid.endsWith("@lid")) appContext.getString(R.string.ui_notice_someone)
            else PhoneFormatter.format(appContext, person.jid)
    }

    private fun disappearingDuration(seconds: Long): String {
        val days = (seconds / 86_400).toInt()
        return if (days >= 1) appContext.resources.getQuantityString(R.plurals.ui_days, days, days)
        else android.text.format.DateUtils.formatElapsedTime(seconds)
    }

    private suspend fun displayMember(jid: String, goName: String): String {
        if (goName.isNotBlank()) return goName
        db.contactDao().getName(jid)?.takeIf { it.isNotBlank() }?.let { return it }
        return if (jid.endsWith("@lid")) "Unknown" else PhoneFormatter.format(appContext, jid)
    }

    private class ResolvedMember(val name: String, val kind: Int)

    private fun resolveMember(
        jid: String,
        goName: String,
        saved: Boolean,
        dbNames: Map<String, String>
    ): ResolvedMember {
        if (saved && goName.isNotBlank() && !PhoneFormatter.isPhoneLike(goName)) {
            return ResolvedMember(goName, 2)
        }
        dbNames[jid]?.takeIf { it.isNotBlank() && !PhoneFormatter.isPhoneLike(it) }?.let {
            return ResolvedMember(it, 3)
        }
        if (goName.isNotBlank() && !PhoneFormatter.isPhoneLike(goName)) {
            return ResolvedMember(goName, 3)
        }
        val shown = if (jid.endsWith("@lid")) "Unknown" else PhoneFormatter.format(appContext, jid)
        return ResolvedMember(shown, 4)
    }

    private suspend fun requestGroupInfo(jid: String): GroupInfoData? = withContext(Dispatchers.IO) {
        runCatching {
            val o = org.json.JSONObject(client.getGroupInfoJSON(jid))
            val own = client.getOwnJID().substringBefore(":").substringBefore("@")
            val arr = o.optJSONArray("members") ?: org.json.JSONArray()

            val dbNames = HashMap<String, String>()
            (0 until arr.length())
                .map { arr.getJSONObject(it).optString("jid") }
                .chunked(500)
                .forEach { chunk ->
                    db.contactDao().namesFor(chunk).forEach { dbNames[it.jid] = it.name }
                }

            val rows = ArrayList<Triple<GroupMember, Int, Long>>(arr.length())
            for (i in 0 until arr.length()) {
                val m = arr.getJSONObject(i)
                val mj = m.optString("jid")
                val user = mj.substringBefore(":").substringBefore("@")
                val isMe = m.optBoolean("me") || (own.isNotBlank() && user == own)
                val admin = m.optBoolean("admin")
                val superAdmin = m.optBoolean("superAdmin")
                val r = resolveMember(mj, m.optString("name"), m.optBoolean("saved"), dbNames)
                val tier = when {
                    isMe -> 0
                    admin || superAdmin -> 1
                    else -> r.kind
                }
                rows.add(
                    Triple(
                        GroupMember(
                            jid = mj,
                            name = r.name,
                            isAdmin = admin,
                            isSuperAdmin = superAdmin,
                            isMe = isMe
                        ),
                        tier,
                        user.toLongOrNull() ?: Long.MAX_VALUE
                    )
                )
            }
            rows.sortWith(
                compareBy<Triple<GroupMember, Int, Long>> { it.second }
                    .thenByDescending { it.second == 1 && it.first.isSuperAdmin }
                    .thenBy { if (it.second == 4) "" else it.first.name.lowercase() }
                    .thenBy { it.third }
            )
            val members = ArrayList(rows.map { it.first })

            val owner = o.optString("owner")
            val topicBy = o.optString("topicSetBy")
            val ownerName = if (owner.isBlank()) "" else
                members.firstOrNull { it.jid == owner }?.name
                    ?: displayMember(owner, runCatching { client.getContactName(owner) }.getOrDefault(""))
            val topicByName = if (topicBy.isBlank()) "" else
                members.firstOrNull { it.jid == topicBy }?.name
                    ?: displayMember(topicBy, runCatching { client.getContactName(topicBy) }.getOrDefault(""))

            val name = o.optString("name")
            if (name.isNotBlank()) runCatching { db.contactDao().upsertName(jid, name) }

            GroupInfoData(
                jid = jid,
                name = name,
                description = o.optString("topic"),
                descriptionBy = topicByName,
                descriptionAt = o.optLong("topicSetAt"),
                createdAt = o.optLong("created"),
                createdBy = ownerName,
                locked = o.optBoolean("locked"),
                announce = o.optBoolean("announce"),
                adminAddOnly = o.optBoolean("adminAddOnly"),
                ephemeralSeconds = if (o.optBoolean("ephemeral")) o.optLong("timer") else 0L,
                isCommunity = o.optBoolean("isParent"),
                inviteLink = o.optString("invite"),
                members = members,
                joinApproval = o.optBoolean("approval"),
                linkedParent = o.optString("linkedParent"),
                isDefaultSubGroup = o.optBoolean("defaultSub")
            )
        }.onFailure { Log.w("ChatSession", "fetchGroupInfo failed: ${it.message}") }
            .getOrNull()
    }
}

private const val GROUP_INFO_MAX_AGE_MS = 10 * 60 * 1000L

/** The message an outgoing message replies to. */
data class Quote(val id: String, val senderJid: String, val text: String)

private fun MessageEntity.withQuote(quote: Quote?): MessageEntity =
    if (quote == null) this
    else copy(quotedId = quote.id, quotedSenderJid = quote.senderJid, quotedText = quote.text)
