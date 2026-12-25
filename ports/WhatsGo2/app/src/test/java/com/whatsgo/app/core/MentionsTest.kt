package com.whatsgo.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MentionsTest {
    @Test fun findsMentionedNumbers() =
        assertEquals(listOf("919876543210", "123456789012345"), mentionNumbers("hi @919876543210 and @123456789012345!"))

    @Test fun ignoresShortNumbersAndPlainText() = assertEquals(emptyList<String>(), mentionNumbers("meet @1234 at 5"))

    @Test fun namesKnownMentionsOnly() =
        assertEquals("@Asha and @22222222", nameMentions("@11111111 and @22222222", mapOf("11111111" to "Asha")))

    @Test fun readsInviteCodes() {
        for (link in listOf(
            "https://chat.whatsapp.com/AbCdEf123456", "chat.whatsapp.com/invite/AbCdEf123456",
            "http://www.chat.whatsapp.com/AbCdEf123456?mode=x", "https://chat.whatsapp.com/AbCdEf123456/"
        )) assertEquals(link, "AbCdEf123456", groupInviteCode(link))
    }

    @Test fun ignoresOtherAddresses() {
        assertNull(groupInviteCode("https://example.com/chat.whatsapp.com/AbCdEf123456"))
        assertNull(groupInviteCode("https://whatsapp.com/channel/0029VaAbCdEf"))
        assertNull(groupInviteCode("https://chat.whatsapp.com/"))
    }
}
