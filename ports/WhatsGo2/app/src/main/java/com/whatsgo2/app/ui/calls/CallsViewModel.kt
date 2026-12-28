package com.whatsgo2.app.ui.calls

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.whatsgo2.app.core.ChatSession
import com.whatsgo2.app.core.call.CallManager
import com.whatsgo2.app.core.db.CallLogEntity
import com.whatsgo2.app.core.db.CallOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One row of the Calls tab: a log entry plus the caller's resolved name and photo. */
@Immutable
data class CallRow(
    val callId: String,
    val peerJid: String,
    val groupJid: String?,
    val isGroup: Boolean,
    val isVideo: Boolean,
    val incoming: Boolean,
    val outcome: CallOutcome,
    val startedAt: Long,
    val durationSec: Long,
    /** The caller's name; for a group call, the group view swaps in the group's name. */
    val peerName: String,
    val peerAvatar: String?
)

@Immutable
data class VoicemailRow(
    val callId: String,
    val peerJid: String,
    val path: String,
    val durationSec: Int,
    val createdAt: Long,
    val heard: Boolean,
    val peerName: String,
    val peerAvatar: String?,
    val recording: Boolean = false
)

class CallsViewModel(app: Application, private val session: ChatSession) : AndroidViewModel(app) {
    /** Names and photos by JID, filled in the background as rows appear. */
    private val contacts = MutableStateFlow<Map<String, Pair<String, String?>>>(emptyMap())
    private val resolving = HashSet<String>()

    init { CallManager.attach(app) }

    val calls: StateFlow<List<CallRow>> = combine(session.callLog.observeRecent(), contacts) { entries, names ->
        entries.forEach(::resolve)
        entries.map { it.toRow(names[it.peerJid]) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val voicemails: StateFlow<List<VoicemailRow>> = combine(session.voicemails.observeAll(), contacts) { entries, names ->
        entries.forEach { resolveJid(it.peerJid) }
        entries.map {
            val c = names[it.peerJid]
            VoicemailRow(
                it.callId, it.peerJid, it.path, it.durationSec, it.createdAt, it.heard,
                c?.first ?: it.peerJid.substringBefore('@').takeUnless { _ -> it.peerJid.endsWith("@lid") } ?: "",
                c?.second
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recordings: StateFlow<List<VoicemailRow>> = combine(
        com.whatsgo2.app.core.call.CallRecordings.version, contacts
    ) { _, names -> names }
        .let { flow ->
            kotlinx.coroutines.flow.flow {
                flow.collect { names ->
                    val items = com.whatsgo2.app.core.call.CallRecordings.list(getApplication())
                    items.forEach { resolveJid(it.peerJid) }
                    emit(items.map {
                        val c = names[it.peerJid]
                        VoicemailRow(
                            it.path, it.peerJid, it.path, it.durationSec, it.createdAt, true,
                            c?.first ?: it.peerJid.substringBefore('@').takeUnless { _ -> it.peerJid.endsWith("@lid") } ?: "",
                            c?.second, recording = true
                        )
                    })
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun deleteRecording(path: String) {
        viewModelScope.launch { com.whatsgo2.app.core.call.CallRecordings.delete(path) }
    }

    fun markHeard(callId: String) {
        viewModelScope.launch { session.voicemails.markHeard(callId) }
    }

    fun deleteVoicemails(callIds: Collection<String>) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val ids = callIds.toList()
            val paths = session.voicemails.paths(ids)
            session.voicemails.delete(ids)
            paths.forEach { java.io.File(it).delete() }
        }
    }

    fun deleteRecordings(paths: Collection<String>) {
        viewModelScope.launch { paths.forEach { com.whatsgo2.app.core.call.CallRecordings.delete(it) } }
    }

    fun deleteVoicemail(callId: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val paths = session.voicemails.paths(listOf(callId))
            session.voicemails.delete(listOf(callId))
            paths.forEach { java.io.File(it).delete() }
        }
    }

    fun delete(callIds: Collection<String>) {
        if (callIds.isEmpty()) return
        viewModelScope.launch { session.callLog.delete(callIds.toList()) }
    }

    private fun resolve(entry: CallLogEntity) = resolveJid(entry.peerJid)

    private fun resolveJid(jid: String) {
        if (!resolving.add(jid)) return
        viewModelScope.launch {
            val contact = runCatching { CallManager.resolveContact(jid) }.getOrNull() ?: return@launch
            contacts.update { it + (jid to contact) }
        }
    }

    private fun CallLogEntity.toRow(contact: Pair<String, String?>?) = CallRow(
        callId = callId, peerJid = peerJid, groupJid = groupJid, isGroup = isGroup, isVideo = isVideo,
        incoming = incoming, outcome = CallOutcome.of(outcome), startedAt = startedAt,
        durationSec = durationSec,
        peerName = contact?.first ?: peerJid.substringBefore('@').takeUnless { peerJid.endsWith("@lid") } ?: "",
        peerAvatar = contact?.second
    )
}
