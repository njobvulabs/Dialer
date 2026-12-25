package com.whatsgo2.app.core

import androidx.annotation.StringRes
import com.whatsgo2.app.R
import engine.Client
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** Someone waiting for an admin to let them in. [requestId] is what approving or rejecting needs. */
data class JoinRequest(val requestId: String, val jid: String, val name: String, val requestedAt: Long)

data class CommunityGroup(val jid: String, val name: String, val isDefault: Boolean)

/** Someone a member change didn't work for, with WhatsApp's status [code]. */
data class MemberFailure(val jid: String, val code: Int)

enum class MemberAction(val wire: String) { ADD("add"), REMOVE("remove"), PROMOTE("promote"), DEMOTE("demote") }

/**
 * Every change you can make to a group. Each call talks to the server and, when it succeeds, tells
 * [changed] how the saved copy of the group now looks so screens update before the refetch lands.
 */
class GroupAdmin(
    private val client: Client,
    private val changed: suspend (jid: String, local: (GroupInfoData) -> GroupInfoData) -> Unit,
    private val pictureChanged: suspend (jid: String, removed: Boolean) -> Unit
) {
    private suspend fun <T> request(call: () -> T): Result<T> = withContext(Dispatchers.IO) { runCatching(call) }

    private suspend fun change(
        jid: String,
        local: (GroupInfoData) -> GroupInfoData = { it },
        call: () -> Unit
    ): Result<Unit> = request(call).onSuccess { changed(jid, local) }

    suspend fun rename(jid: String, name: String) =
        change(jid, { it.copy(name = name.trim()) }) { client.setGroupName(jid, name) }

    suspend fun setDescription(jid: String, text: String) =
        change(jid, { it.copy(description = text.trim()) }) { client.setGroupDescription(jid, text) }

    /** [jpegPath] must be a square JPEG; "" removes the photo. */
    suspend fun setPhoto(jid: String, jpegPath: String): Result<Unit> =
        change(jid) { client.setGroupPhoto(jid, jpegPath) }
            .onSuccess { pictureChanged(jid, jpegPath.isEmpty()) }

    suspend fun setDisappearingTimer(jid: String, seconds: Long) =
        change(jid, { it.copy(ephemeralSeconds = seconds) }) { client.setGroupDisappearingTimer(jid, seconds) }

    suspend fun setOnlyAdminsEditInfo(jid: String, on: Boolean) =
        change(jid, { it.copy(locked = on) }) { client.setGroupLocked(jid, on) }

    suspend fun setOnlyAdminsSend(jid: String, on: Boolean) =
        change(jid, { it.copy(announce = on) }) { client.setGroupAnnounce(jid, on) }

    suspend fun setOnlyAdminsAdd(jid: String, on: Boolean) =
        change(jid, { it.copy(adminAddOnly = on) }) { client.setGroupAdminAddOnly(jid, on) }

    suspend fun setJoinApproval(jid: String, on: Boolean) =
        change(jid, { it.copy(joinApproval = on) }) { client.setGroupJoinApproval(jid, on) }

    /** Succeeds with the people it didn't work for; everyone else was changed. */
    suspend fun updateMembers(jid: String, members: List<String>, action: MemberAction): Result<List<MemberFailure>> =
        request { parseFailures(client.updateGroupMembers(jid, members.joinToString(","), action.wire)) }
            .onSuccess { failures ->
                val done = members.toSet() - failures.mapTo(HashSet()) { it.jid }
                changed(jid) { it.afterMemberAction(done, action) }
            }

    suspend fun joinRequests(jid: String): Result<List<JoinRequest>> = request {
        parseList(client.getGroupJoinRequestsJSON(jid)) {
            JoinRequest(it.getString("id"), it.getString("jid"), it.optString("name"), it.optLong("requestedAt"))
        }
    }

    suspend fun resolveJoinRequest(jid: String, requestId: String, approve: Boolean) =
        change(jid) { client.resolveGroupJoinRequest(jid, requestId, approve) }

    suspend fun resetInviteLink(jid: String): Result<String> =
        request { client.resetGroupInviteLink(jid) }
            .onSuccess { link -> changed(jid) { it.copy(inviteLink = link) } }

    suspend fun leave(jid: String) =
        change(jid, { group -> group.copy(members = group.members.filterNot { it.isMe }) }) { client.leaveGroup(jid) }

    suspend fun communityGroups(communityJid: String): Result<List<CommunityGroup>> = request {
        parseList(client.getCommunityGroupsJSON(communityJid)) {
            CommunityGroup(it.getString("jid"), it.optString("name"), it.optBoolean("isDefault"))
        }
    }

    suspend fun linkGroup(communityJid: String, groupJid: String) =
        change(communityJid) { client.linkCommunityGroup(communityJid, groupJid) }

    suspend fun unlinkGroup(communityJid: String, groupJid: String) =
        change(communityJid) { client.unlinkCommunityGroup(communityJid, groupJid) }

    private fun <T> parseList(json: String, item: (org.json.JSONObject) -> T): List<T> {
        val list = JSONArray(json)
        return List(list.length()) { item(list.getJSONObject(it)) }
    }

    private fun parseFailures(json: String) =
        parseList(json) { MemberFailure(it.getString("jid"), it.getInt("code")) }
}

/** The message for a failed group change; the engine starts its errors with a stable code. */
@StringRes
fun groupErrorMessage(error: Throwable): Int {
    val code = error.message.orEmpty().substringBefore(':')
    return when (code) {
        "E_NOT_ALLOWED" -> R.string.ui_group_error_not_allowed
        "E_NOT_FOUND" -> R.string.ui_group_error_not_found
        "E_BAD_IMAGE" -> R.string.ui_group_error_bad_photo
        "E_BAD_NAME" -> R.string.ui_group_error_bad_name
        "E_BAD_DESCRIPTION" -> R.string.ui_group_error_long_description
        "E_TIMEOUT" -> R.string.ui_group_error_timeout
        else -> R.string.ui_group_error_generic
    }
}

/** Why someone couldn't be added, removed or changed. */
@StringRes
fun memberFailureReason(code: Int): Int = when (code) {
    401 -> R.string.ui_member_failure_blocked
    403 -> R.string.ui_member_failure_privacy
    408 -> R.string.ui_member_failure_recently_left
    409 -> R.string.ui_member_failure_already_in
    else -> R.string.ui_member_failure_other
}
