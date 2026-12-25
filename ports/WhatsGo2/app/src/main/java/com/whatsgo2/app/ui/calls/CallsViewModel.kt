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

class CallsViewModel(app: Application, private val session: ChatSession) : AndroidViewModel(app) {
    /** Names and photos by JID, filled in the background as rows appear. */
    private val contacts = MutableStateFlow<Map<String, Pair<String, String?>>>(emptyMap())
    private val resolving = HashSet<String>()

    init { CallManager.attach(app) }

    val calls: StateFlow<List<CallRow>> = combine(session.callLog.observeRecent(), contacts) { entries, names ->
        entries.forEach(::resolve)
        entries.map { it.toRow(names[it.peerJid]) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun delete(callIds: Collection<String>) {
        if (callIds.isEmpty()) return
        viewModelScope.launch { session.callLog.delete(callIds.toList()) }
    }

    private fun resolve(entry: CallLogEntity) {
        val jid = entry.peerJid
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
