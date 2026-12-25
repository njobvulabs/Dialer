package com.whatsgo.app.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NoAutomaticChatDeletionTest {
    private val sources = File("src/main/java/com/whatsgo/app/core")

    @Test fun deleteChatsIsOnlyDeclaredInTheSessionNeverCalledFromIt() {
        val text = File(sources, "ChatSession.kt").readText()
        assertEquals(1, Regex("""\bdeleteChats\(""").findAll(text).count())
        assertFalse(text.contains("deleteChats(chats)"))
    }

    @Test fun noQuerySelectsChatsByDeviceAddress() {
        val dao = File(sources, "db/MessageDao.kt").readText()
        assertFalse(dao.contains("LIKE '%:%@"))
        assertFalse(dao.contains("deviceAddressedChats"))
    }
}
