package com.whatsgo2.app.core

/** What you may do in a group. Admin-only actions are refused by the server for everyone else. */
val GroupInfoData.me: GroupMember? get() = members.firstOrNull { it.isMe }

val GroupInfoData.isMember: Boolean get() = me != null

val GroupInfoData.removed: Boolean get() = members.isNotEmpty() && me == null

val GroupInfoData.iAmAdmin: Boolean get() = me?.let { it.isAdmin || it.isSuperAdmin } == true

/** Name, photo, description and disappearing messages. */
val GroupInfoData.canEditInfo: Boolean get() = isMember && (iAmAdmin || !locked)

val GroupInfoData.canAddMembers: Boolean get() = isMember && (iAmAdmin || !adminAddOnly)

/** False only when you are known to be a non-admin in an admins-only group, so a gap in data never mutes you. */
val GroupInfoData.canSend: Boolean get() = !announce || !isMember || iAmAdmin

/** Whether you can remove [member] or change their admin role. The group's creator can't be touched. */
fun GroupInfoData.canManage(member: GroupMember): Boolean = iAmAdmin && !member.isMe && !member.isSuperAdmin

/** The group after [action] succeeded for [jids]. Added people appear once the server list is fetched. */
fun GroupInfoData.afterMemberAction(jids: Set<String>, action: MemberAction): GroupInfoData = when (action) {
    MemberAction.ADD -> this
    MemberAction.REMOVE -> copy(members = members.filterNot { it.jid in jids })
    MemberAction.PROMOTE -> copy(members = members.map { if (it.jid in jids) it.copy(isAdmin = true) else it })
    MemberAction.DEMOTE -> copy(members = members.map { if (it.jid in jids) it.copy(isAdmin = false) else it })
}
