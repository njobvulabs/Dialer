package com.whatsgo2.app.ui.group

import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.whatsgo2.app.R
import com.whatsgo2.app.core.ChatSession
import com.whatsgo2.app.core.CommunityGroup
import com.whatsgo2.app.core.GroupAdmin
import com.whatsgo2.app.core.GroupInfoData
import com.whatsgo2.app.core.JoinRequest
import com.whatsgo2.app.core.MemberAction
import com.whatsgo2.app.core.MemberFailure
import com.whatsgo2.app.core.PhoneFormatter
import com.whatsgo2.app.core.db.AppDatabase
import com.whatsgo2.app.core.groupErrorMessage
import com.whatsgo2.app.core.iAmAdmin
import com.whatsgo2.app.ui.home.ChatItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** A member change that failed for someone, ready to show. */
@Immutable
data class NamedFailure(val name: String, val code: Int)

@Immutable
data class GroupScreenState(
    val info: GroupInfoData? = null,
    val loading: Boolean = true,
    /** A change is on its way to the server; controls wait for it. */
    val busy: Boolean = false,
    val avatars: Map<String, String> = emptyMap(),
    val communityName: String = "",
    val requests: List<JoinRequest> = emptyList(),
    val communityGroups: List<CommunityGroup> = emptyList(),
    val failures: List<NamedFailure> = emptyList()
)

class GroupInfoViewModel(
    app: Application,
    private val db: AppDatabase,
    private val session: ChatSession
) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(GroupScreenState())
    val state: StateFlow<GroupScreenState> = _state.asStateFlow()

    private val messageChannel = Channel<Int>(Channel.BUFFERED)
    /** One-off messages (string ids) to show as toasts. */
    val messages = messageChannel.receiveAsFlow()

    private var jid = ""
    private val admin: GroupAdmin get() = session.groupAdmin

    /** Called each time the screen opens. */
    fun load(groupJid: String) {
        // opening group info always asks the server: you're about to act on what it shows
        viewModelScope.launch {
            session.fetchGroupInfo(groupJid)
            _state.update { it.copy(loading = false) }
        }
        if (jid == groupJid) {
            if (_state.value.info?.let { it.iAmAdmin && it.joinApproval } == true) refreshRequests()
            return
        }
        jid = groupJid
        viewModelScope.launch {
            var requestsFor: Boolean? = null
            var communityLoaded = false
            session.observeGroupInfo(groupJid).collect { info ->
                if (info == null) return@collect
                _state.update { it.copy(info = info, loading = false) }
                val wantsRequests = info.iAmAdmin && info.joinApproval
                if (wantsRequests != requestsFor) {
                    requestsFor = wantsRequests
                    if (wantsRequests) refreshRequests() else _state.update { it.copy(requests = emptyList()) }
                }
                if (info.isCommunity && !communityLoaded) {
                    communityLoaded = true
                    refreshCommunity()
                }
                if (info.linkedParent.isNotBlank()) {
                    val name = db.contactDao().getName(info.linkedParent).orEmpty()
                    _state.update { it.copy(communityName = name) }
                }
            }
        }
        viewModelScope.launch {
            db.contactDao().observeAll().collect { contacts ->
                val avatars = contacts.mapNotNull { c -> c.avatarPath?.let { c.jid to it } }.toMap()
                _state.update { it.copy(avatars = avatars) }
            }
        }
    }

    fun requestAvatar(memberJid: String) = session.requestAvatarRefresh(memberJid)

    fun refreshRequests() {
        viewModelScope.launch {
            admin.joinRequests(jid).onSuccess { list -> _state.update { it.copy(requests = list) } }
        }
    }

    private fun refreshCommunity() {
        viewModelScope.launch {
            admin.communityGroups(jid).onSuccess { list -> _state.update { it.copy(communityGroups = list) } }
        }
    }

    /** Runs one change at a time and reports why it failed. */
    private fun run(action: suspend () -> Result<*>) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                action().onFailure { messageChannel.trySend(groupErrorMessage(it)) }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun report(@StringRes message: Int) {
        messageChannel.trySend(message)
    }

    fun rename(name: String) = run { admin.rename(jid, name) }
    fun setDescription(text: String) = run { admin.setDescription(jid, text) }
    fun setDisappearing(seconds: Long) = run { admin.setDisappearingTimer(jid, seconds) }
    fun setOnlyAdminsEditInfo(on: Boolean) = run { admin.setOnlyAdminsEditInfo(jid, on) }
    fun setOnlyAdminsSend(on: Boolean) = run { admin.setOnlyAdminsSend(jid, on) }
    fun setOnlyAdminsAdd(on: Boolean) = run { admin.setOnlyAdminsAdd(jid, on) }
    fun setJoinApproval(on: Boolean) = run { admin.setJoinApproval(jid, on) }
    fun resetInviteLink() = run { admin.resetInviteLink(jid).onSuccess { report(R.string.ui_invite_link_reset_done) } }
    fun leave() = run { admin.leave(jid) }

    fun setPhoto(jpeg: File) = run {
        try {
            admin.setPhoto(jid, jpeg.absolutePath).onSuccess { report(R.string.ui_group_photo_updated) }
        } finally {
            withContext(Dispatchers.IO) { jpeg.delete() }
        }
    }

    fun removePhoto() = run { admin.setPhoto(jid, "") }

    fun updateMembers(members: Map<String, String>, action: MemberAction) = run {
        admin.updateMembers(jid, members.keys.toList(), action).onSuccess { failures ->
            if (failures.isNotEmpty()) {
                _state.update { s -> s.copy(failures = failures.map { it.named(members) }) }
            }
        }
    }

    private fun MemberFailure.named(names: Map<String, String>) =
        NamedFailure(names[jid] ?: PhoneFormatter.format(getApplication(), jid), code)

    fun dismissFailures() = _state.update { it.copy(failures = emptyList()) }

    fun resolveRequest(request: JoinRequest, approve: Boolean) = run {
        admin.resolveJoinRequest(jid, request.requestId, approve).onSuccess {
            _state.update { s -> s.copy(requests = s.requests - request) }
        }
    }

    fun linkGroup(groupJid: String) = run { admin.linkGroup(jid, groupJid).onSuccess { refreshCommunity() } }
    fun unlinkGroup(groupJid: String) = run { admin.unlinkGroup(jid, groupJid).onSuccess { refreshCommunity() } }

    /** Saved contacts and people you chat with who aren't in the group yet, by name. */
    suspend fun addCandidates(): List<ChatItem> = withContext(Dispatchers.IO) {
        val taken = _state.value.info?.members.orEmpty().mapTo(HashSet()) { it.jid }
        val contacts = db.contactDao().observeAll().first().associateBy { it.jid }
        val names = LinkedHashMap<String, String>()
        session.savedContacts().forEach { (jid, name) -> names[jid] = name }
        db.messageDao().allChatJids().first().forEach { chat ->
            if (chat !in names) contacts[chat]?.name?.let { names[chat] = it }
        }
        names.entries
            .filter { (jid, name) -> jid.endsWith("@s.whatsapp.net") && jid !in taken && name.isNotBlank() }
            .map { (jid, name) -> ChatItem(jid, name, "", avatarPath = contacts[jid]?.avatarPath) }
            .sortedBy { it.name.lowercase() }
    }

    /** Your groups that could be added to this community. */
    suspend fun communityCandidates(): List<ChatItem> = withContext(Dispatchers.IO) {
        val linked = _state.value.communityGroups.mapTo(HashSet()) { it.jid }
        val contacts = db.contactDao().observeAll().first().associateBy { it.jid }
        db.messageDao().allChatJids().first()
            .filter { it.endsWith("@g.us") && it != jid && it !in linked }
            .mapNotNull { g ->
                val contact = contacts[g] ?: return@mapNotNull null
                ChatItem(g, contact.name, "", isGroup = true, avatarPath = contact.avatarPath)
            }
            .sortedBy { it.name.lowercase() }
    }
}
