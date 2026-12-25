package com.whatsgo2.app.core

import androidx.annotation.StringRes
import com.whatsgo2.app.R
import org.json.JSONObject

/** [MessageEntity.mediaType] of a notice shown in the middle of a chat, such as "Asha added Ben". */
const val SYSTEM_MESSAGE_TYPE = "system"

/** Someone named in a group notice. [name] may be blank when the engine doesn't know one. */
data class NoticePerson(val jid: String, val isMe: Boolean = false, val name: String = "")

/** One thing that happened in a group, as reported by the engine. */
data class GroupChange(
    val id: String,
    val kind: String,
    val actor: NoticePerson? = null,
    val targets: List<NoticePerson> = emptyList(),
    val value: String = "",
    /** Read from a synced history: shown in the chat, without changing what is known of the group. */
    val past: Boolean = false
) {
    companion object {
        fun parse(json: String): GroupChange {
            val o = JSONObject(json)
            fun person(p: JSONObject) = NoticePerson(p.getString("jid"), p.optBoolean("me"), p.optString("name"))
            val targets = o.optJSONArray("targets")
            return GroupChange(
                id = o.getString("id"),
                kind = o.getString("kind"),
                actor = o.optJSONObject("actor")?.let(::person),
                targets = List(targets?.length() ?: 0) { person(targets!!.getJSONObject(it)) },
                value = o.optString("value"),
                past = o.optBoolean("past")
            )
        }
    }
}

/** Turns a [GroupChange] into the sentence shown in the chat. */
object GroupNoticeText {
    fun interface Strings {
        fun get(@StringRes id: Int, vararg args: Any): String
    }

    /** Null for changes that aren't shown (an unknown kind, or a notice with nobody to name). */
    fun render(
        change: GroupChange,
        strings: Strings,
        nameOf: (NoticePerson) -> String,
        durationOf: (Long) -> String
    ): String? {
        val you = strings.get(R.string.ui_you)
        val actor = change.actor
        // "" when nobody is known to have done it
        val by = when {
            actor == null -> strings.get(R.string.ui_notice_an_admin)
            actor.isMe -> you
            else -> nameOf(actor)
        }
        val me = change.targets.any { it.isMe }
        val names = change.targets.map { if (it.isMe) strings.get(R.string.ui_notice_you_object) else nameOf(it) }
        val who = joinNames(names, strings)
        /** For sentences where the people are the subject: "You and Asha". */
        val subject = joinNames(change.targets.map { if (it.isMe) you else nameOf(it) }, strings)
        val single = change.targets.size == 1

        fun needsPeople(text: () -> String) = if (change.targets.isEmpty()) null else text()
        /** "Asha left" / "You left" / "Asha and Ben left". */
        fun theyDid(@StringRes id: Int) = needsPeople { strings.get(id, subject) }

        return when (change.kind) {
            "add" -> needsPeople {
                if (actor != null) strings.get(R.string.ui_notice_x_added_y, by, who)
                else strings.get(
                    if (single && !me) R.string.ui_notice_x_was_added else R.string.ui_notice_x_were_added, subject
                )
            }
            "remove" -> needsPeople { strings.get(R.string.ui_notice_x_removed_y, by, who) }
            "join" -> theyDid(R.string.ui_notice_x_joined)
            "join_link" -> theyDid(R.string.ui_notice_x_joined_link)
            "leave" -> theyDid(R.string.ui_notice_x_left)
            "promote" -> needsPeople {
                when {
                    // names who did it, whenever that is someone else
                    actor != null && change.targets.none { it.jid == actor.jid } ->
                        if (single) strings.get(R.string.ui_notice_x_made_y_admin, by, who)
                        else strings.get(R.string.ui_notice_x_made_y_admins, by, who)
                    !single -> strings.get(R.string.ui_notice_x_are_admins, subject)
                    me -> strings.get(R.string.ui_notice_you_are_admin)
                    else -> strings.get(R.string.ui_notice_x_is_admin, subject)
                }
            }
            "demote" -> needsPeople {
                when {
                    actor != null && change.targets.none { it.jid == actor.jid } ->
                        strings.get(R.string.ui_notice_x_removed_y_admin, by, who)
                    !single -> strings.get(R.string.ui_notice_x_are_not_admins, subject)
                    me -> strings.get(R.string.ui_notice_you_are_not_admin)
                    else -> strings.get(R.string.ui_notice_x_is_not_admin, subject)
                }
            }
            "created" -> strings.get(R.string.ui_notice_x_created_group, by)
            "name" -> strings.get(R.string.ui_notice_x_renamed_group, by, change.value)
            "description" -> strings.get(R.string.ui_notice_x_changed_description, by)
            "photo" -> strings.get(R.string.ui_notice_x_changed_photo, by)
            "photo_removed" -> strings.get(R.string.ui_notice_x_removed_photo, by)
            "locked_on" -> strings.get(R.string.ui_notice_x_locked_info, by)
            "locked_off" -> strings.get(R.string.ui_notice_x_unlocked_info, by)
            "announce_on" -> strings.get(R.string.ui_notice_x_admins_send, by)
            "announce_off" -> strings.get(R.string.ui_notice_x_everyone_sends, by)
            "ephemeral_on" -> strings.get(
                R.string.ui_notice_x_disappearing_on, by, durationOf(change.value.toLongOrNull() ?: 0L)
            )
            "ephemeral_off" -> strings.get(R.string.ui_notice_x_disappearing_off, by)
            "approval_on" -> strings.get(R.string.ui_notice_x_approval_on, by)
            "approval_off" -> strings.get(R.string.ui_notice_x_approval_off, by)
            "invite_link" -> strings.get(R.string.ui_notice_x_reset_link, by)
            else -> null
        }
    }

    private fun joinNames(names: List<String>, strings: Strings): String = when (names.size) {
        0 -> ""
        1 -> names[0]
        else -> strings.get(R.string.ui_notice_x_and_y, names.dropLast(1).joinToString(", "), names.last())
    }
}

/**
 * The cached group as it looks after [change]. Covers what can be applied without asking the server,
 * so the cache stays right even when you can no longer fetch it (you left or were removed).
 */
fun GroupInfoData.applying(change: GroupChange): GroupInfoData {
    val users = change.targets.mapTo(HashSet()) { it.jid }
    return when (change.kind) {
        "leave", "remove" -> copy(members = members.filterNot { it.jid in users })
        "add", "join", "join_link" -> {
            val me = change.targets.firstOrNull { it.isMe }
            if (me == null || members.any { it.isMe }) this
            else copy(members = members + GroupMember(me.jid, me.name, isAdmin = false, isSuperAdmin = false, isMe = true))
        }
        "promote" -> copy(members = members.map { if (it.jid in users) it.copy(isAdmin = true) else it })
        "demote" -> copy(members = members.map {
            if (it.jid in users) it.copy(isAdmin = false, isSuperAdmin = false) else it
        })
        "name" -> copy(name = change.value)
        "description" -> copy(description = change.value)
        "locked_on", "locked_off" -> copy(locked = change.kind == "locked_on")
        "announce_on", "announce_off" -> copy(announce = change.kind == "announce_on")
        "ephemeral_on" -> copy(ephemeralSeconds = change.value.toLongOrNull() ?: ephemeralSeconds)
        "ephemeral_off" -> copy(ephemeralSeconds = 0L)
        "approval_on", "approval_off" -> copy(joinApproval = change.kind == "approval_on")
        else -> this
    }
}
