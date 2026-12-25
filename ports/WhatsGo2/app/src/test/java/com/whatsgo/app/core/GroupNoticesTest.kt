package com.whatsgo.app.core

import com.whatsgo.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class GroupNoticesTest {
    private val me = NoticePerson("1@s.whatsapp.net", isMe = true)
    private val asha = NoticePerson("2@s.whatsapp.net", name = "Asha")
    private val ben = NoticePerson("3@s.whatsapp.net", name = "Ben")
    private val cara = NoticePerson("4@s.whatsapp.net", name = "Cara")

    // the real English strings, so a wrong placeholder in strings.xml fails here
    private val templates: Map<Int, String> by lazy {
        val xml = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/values/strings.xml"))
        val nodes = xml.getElementsByTagName("string")
        val byName = (0 until nodes.length).map { nodes.item(it) as Element }
            .associate { it.getAttribute("name") to it.textContent.replace("\\\"", "\"").replace("\\'", "'") }
        R.string::class.java.fields.mapNotNull { f -> byName[f.name]?.let { f.getInt(null) to it } }.toMap()
    }

    private fun render(kind: String, actor: NoticePerson? = null, vararg targets: NoticePerson, value: String = "") =
        GroupNoticeText.render(
            GroupChange("id", kind, actor, targets.toList(), value),
            strings = { id, args -> String.format(templates.getValue(id), *args) },
            nameOf = { it.name },
            durationOf = { "$it s" }
        )

    @Test fun addingAndRemovingNamesWhoDidIt() {
        assertEquals("Asha added Ben", render("add", asha, ben))
        assertEquals("You added Ben and Cara", render("add", me, ben, cara))
        assertEquals("Asha added you", render("add", asha, me))
        assertEquals("Ben was added", render("add", null, ben))
        assertEquals("You were added", render("add", null, me))
        assertEquals("Asha removed Ben", render("remove", asha, ben))
        assertEquals("Asha removed you", render("remove", asha, me))
    }

    @Test fun joiningAndLeaving() {
        assertEquals("Ben left", render("leave", null, ben))
        assertEquals("You left", render("leave", null, me))
        assertEquals("Ben joined using an invite link", render("join_link", null, ben))
        assertEquals("Asha, Ben and Cara joined", render("join", null, asha, ben, cara))
    }

    @Test fun adminAndSettingChanges() {
        assertEquals("Asha made Ben an admin", render("promote", asha, ben))
        assertEquals("Asha made you an admin", render("promote", asha, me))
        assertEquals("You made Ben an admin", render("promote", me, ben))
        assertEquals("Asha removed you as admin", render("demote", asha, me))
        assertEquals("Asha made you and Ben admins", render("promote", asha, me, ben))
        // nobody named, or someone stepping down
        assertEquals("Ben is now an admin", render("promote", null, ben))
        assertEquals("Ben is no longer an admin", render("demote", ben, ben))
        assertEquals("Asha changed the group name to \"Trip\"", render("name", asha, value = "Trip"))
        assertEquals("You allowed only admins to send messages", render("announce_on", me))
        assertEquals("Asha turned on disappearing messages: 60 s", render("ephemeral_on", asha, value = "60"))
        assertEquals("An admin changed the group description", render("description", null))
    }

    @Test fun unknownKindsAndEmptyListsShowNothing() {
        assertNull(render("something_new", asha))
        assertNull(render("add", asha))
    }

    private fun member(person: NoticePerson, admin: Boolean = false) =
        GroupMember(person.jid, person.name, isAdmin = admin, isSuperAdmin = false, isMe = person.isMe)

    private val group = GroupInfoData(
        jid = "g@g.us", name = "Old", description = "", descriptionBy = "", descriptionAt = 0, createdAt = 0,
        createdBy = "", locked = false, announce = false, adminAddOnly = false, ephemeralSeconds = 0,
        isCommunity = false, inviteLink = "", members = listOf(member(me), member(asha, admin = true), member(ben))
    )

    @Test fun savedGroupFollowsChanges() {
        fun change(kind: String, vararg targets: NoticePerson, value: String = "") =
            group.applying(GroupChange("id", kind, targets = targets.toList(), value = value))

        assertEquals(listOf(asha.jid, ben.jid), change("leave", me).members.map { it.jid })
        assertEquals(listOf(me.jid, asha.jid), change("remove", ben).members.map { it.jid })
        assertEquals(true, change("promote", ben).members.last().isAdmin)
        assertEquals(false, change("demote", asha).members[1].isAdmin)
        assertEquals("New", change("name", value = "New").name)
        assertEquals(true, change("announce_on").announce)
    }
}
