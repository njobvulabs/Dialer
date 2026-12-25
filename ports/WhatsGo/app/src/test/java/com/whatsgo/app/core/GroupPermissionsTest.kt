package com.whatsgo.app.core

import com.whatsgo.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupPermissionsTest {
    private fun member(jid: String, me: Boolean = false, admin: Boolean = false, owner: Boolean = false) =
        GroupMember(jid, jid, isAdmin = admin, isSuperAdmin = owner, isMe = me)

    private val owner = member("owner", admin = true, owner = true)
    private val admin = member("admin", admin = true)
    private val other = member("other")

    private fun group(
        vararg members: GroupMember, locked: Boolean = false, announce: Boolean = false, adminAdd: Boolean = false
    ) = GroupInfoData(
        jid = "g@g.us", name = "g", description = "", descriptionBy = "", descriptionAt = 0, createdAt = 0,
        createdBy = "", locked = locked, announce = announce, adminAddOnly = adminAdd, ephemeralSeconds = 0,
        isCommunity = false, inviteLink = "", members = members.toList()
    )

    @Test fun openGroupLetsMembersEditSendAndAdd() {
        val g = group(member("me", me = true), owner, other)
        assertTrue(g.canEditInfo)
        assertTrue(g.canSend)
        assertTrue(g.canAddMembers)
        assertFalse(g.canManage(other))
    }

    @Test fun restrictedGroupStopsMembers() {
        val g = group(member("me", me = true), owner, locked = true, announce = true, adminAdd = true)
        assertFalse(g.canEditInfo)
        assertFalse(g.canSend)
        assertFalse(g.canAddMembers)
    }

    @Test fun adminsKeepEveryPermissionButCannotTouchTheCreatorOrThemselves() {
        val me = member("me", me = true, admin = true)
        val g = group(me, owner, admin, other, locked = true, announce = true, adminAdd = true)
        assertTrue(g.canEditInfo && g.canSend && g.canAddMembers)
        assertTrue(g.canManage(other))
        assertTrue(g.canManage(admin))
        assertFalse(g.canManage(owner))
        assertFalse(g.canManage(me))
    }

    @Test fun nonMembersCannotChangeAnythingButAreNeverMutedByMissingData() {
        val g = group(owner, other, announce = true)
        assertFalse(g.canEditInfo)
        assertFalse(g.canAddMembers)
        assertTrue(g.canSend)
    }

    @Test fun memberActionsUpdateOnlyThePeopleItWorkedFor() {
        val g = group(member("me", me = true, admin = true), admin, other)
        assertEquals(listOf("me", "admin"), g.afterMemberAction(setOf("other"), MemberAction.REMOVE).members.map { it.jid })
        assertTrue(g.afterMemberAction(setOf("other"), MemberAction.PROMOTE).members.last().isAdmin)
        assertFalse(g.afterMemberAction(setOf("admin"), MemberAction.DEMOTE).members[1].isAdmin)
        assertEquals(g, g.afterMemberAction(setOf("new"), MemberAction.ADD))
    }

    @Test fun engineErrorCodesBecomeMessages() {
        fun message(text: String) = groupErrorMessage(RuntimeException(text))
        assertEquals(R.string.ui_group_error_not_allowed, message("E_NOT_ALLOWED: you don't have permission: 403"))
        assertEquals(R.string.ui_group_error_timeout, message("E_TIMEOUT: operation timed out"))
        assertEquals(R.string.ui_group_error_generic, message("server returned error 500"))
        assertEquals(R.string.ui_member_failure_privacy, memberFailureReason(403))
    }
}
