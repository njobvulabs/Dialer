package com.whatsgo.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayedReceiptsTest {
    private fun member(jid: String, isMe: Boolean = false) =
        GroupMember(jid, jid, isAdmin = false, isSuperAdmin = false, isMe = isMe)

    private val group = listOf(member("me", isMe = true), member("asha"), member("ben"))

    private fun seenByAll(who: List<String>) = everyoneIn(expectedRecipients(group, null), who)

    @Test fun someoneWhoJoinedLaterIsNotWaitedFor() =
        assertTrue(everyoneIn(expectedRecipients(group, setOf("asha", SENT_TO_NOTED)), listOf("asha")))

    @Test fun someoneKnownToHaveJoinedAfterwardsIsNotWaitedFor() {
        assertTrue(everyoneIn(expectedRecipients(group, null, mapOf("ben" to 200L), sentAt = 100L), listOf("asha")))
        assertFalse(everyoneIn(expectedRecipients(group, null, mapOf("ben" to 50L), sentAt = 100L), listOf("asha")))
    }

    @Test fun nobodyHasPlayed() = assertFalse(seenByAll(emptyList()))

    @Test fun someHavePlayed() = assertFalse(seenByAll(listOf("asha")))

    @Test fun everyoneElseHasPlayed() = assertTrue(seenByAll(listOf("ben", "asha")))

    @Test fun someoneWhoLeftDoesNotStandInForAMember() =
        assertFalse(seenByAll(listOf("asha", "former")))

    @Test fun noOtherMembersKnown() {
        assertFalse(everyoneIn(expectedRecipients(emptyList(), null), listOf("asha")))
        assertFalse(everyoneIn(expectedRecipients(listOf(member("me", isMe = true)), null), listOf("asha")))
    }

    @Test fun querySelectsTheSameTypes() =
        PLAYABLE_TYPES.forEach { assertTrue(it, "'$it'" in GROUP_AUDIO_SQL) }
}
