package com.whatsgo2.app.ui.updates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whatsgo2.app.core.ChatSession
import com.whatsgo2.app.core.db.ContactEntity
import com.whatsgo2.app.core.db.StatusDao
import com.whatsgo2.app.core.db.StatusEntity
import com.whatsgo2.app.data.visibleStatuses
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class StatusSnapshot(val loaded: Boolean, val statuses: List<StatusEntity>)

class UpdatesViewModel(private val session: ChatSession) : ViewModel() {
    val statusSnapshot: StateFlow<StatusSnapshot> =
        combine(session.observeStatuses(), session.observeKeepDeletedStatuses()) { list, keepDeleted ->
                val now = System.currentTimeMillis()
                StatusSnapshot(true, visibleStatuses(list.filter { it.expiresAt > now }, keepDeleted))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = StatusSnapshot(false, emptyList())
            )
    val allStatuses: StateFlow<List<StatusEntity>> = statusSnapshot
        .map { it.statuses }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** How many people saw each of this account's statuses. */
    val viewerCounts: StateFlow<Map<String, Int>> = session.observeStatusViewerCounts()
        .map { rows -> rows.associate { it.statusId to it.count } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Null until read, so the viewer does not decide its order before knowing who is hidden. */
    val hiddenSenders: StateFlow<Set<String>?> = session.observeHiddenStatusSenders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setHidden(senderJid: String, hidden: Boolean) = session.setStatusHidden(statusPerson(senderJid), hidden)

    val contacts = session.observeContacts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Profile photos by chat address, for the status list. */
    val avatars: StateFlow<Map<String, String>> = session.observeContacts()
        .map { contacts -> contacts.mapNotNull { c -> c.avatarPath?.let { c.jid to it } }.toMap() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Fetches a status poster's profile photo; it shows up in [avatars] once saved. */
    fun requestAvatar(jid: String) = session.requestAvatarRefresh(jid)

    /** Statuses still being uploaded. */
    val posting: StateFlow<Int> = session.postingStatus

    fun viewers(statusId: String): Flow<List<StatusDao.ViewerRow>> = session.observeStatusViewers(statusId)

    fun postTextStatus(text: String, backgroundColor: Long) {
        session.sendTextStatus(text, backgroundColor)
    }

    fun postImageStatus(path: String, caption: String) {
        session.sendImageStatus(path, caption)
    }

    fun postVideoStatus(path: String, caption: String) {
        session.sendVideoStatus(path, caption)
    }

    fun postVoiceStatus(path: String, seconds: Int, waveform: ByteArray, backgroundColor: Long) {
        session.sendVoiceStatus(path, seconds, waveform, backgroundColor)
    }

    suspend fun replyToStatus(status: StatusEntity, text: String): Boolean = session.replyToStatus(status, text)

    fun reaction(statusId: String): Flow<String> = session.observeStatusReaction(statusId)

    suspend fun react(status: StatusEntity, emoji: String): Boolean = session.reactToStatus(status, emoji)

    /** How many statuses from [senderJid] were watched without telling them. */
    fun pendingReceipts(senderJid: String): Flow<Int> =
        combine(session.pendingReceipts.counts, session.observeAnonymousStatusView()) { counts, anonymous ->
            // the button belongs to anonymous watching; with it off, views are sent as they happen
            if (anonymous) counts[com.whatsgo2.app.core.PendingReceipts.statusScope(senderJid)] ?: 0 else 0
        }.distinctUntilChanged()

    fun sendReceipts(senderJid: String) {
        viewModelScope.launch { session.sendPendingStatusReceipts(senderJid) }
    }

    fun markViewed(senderJid: String, statusIds: List<String>) {
        session.markStatusViewed(senderJid, statusIds)
    }

    fun downloadStatus(status: StatusEntity) {
        session.downloadStatusMedia(status)
    }
    fun deleteStatus(status: StatusEntity) {
        session.deleteStatus(status)
    }
}

/** Matches contact records even when a status sender includes a device suffix. */
internal fun statusContact(contacts: List<ContactEntity>, sender: String): ContactEntity? {
    fun normalized(jid: String) = jid.substringBefore("@").substringBefore(":") + "@" + jid.substringAfter("@")
    val key = normalized(sender)
    return contacts.firstOrNull { normalized(it.jid) == key }
}

/** A poster's address without the device number some statuses carry. */
fun statusPerson(senderJid: String): String = senderJid.replace(Regex(":\\d+@"), "@")
