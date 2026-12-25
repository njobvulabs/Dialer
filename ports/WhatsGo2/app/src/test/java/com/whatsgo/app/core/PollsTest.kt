package com.whatsgo.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PollsTest {
    private val options = listOf("Beach", "Hills", "City")
    private val raw = joinPollOptions(options)

    private fun vote(voter: String, mine: Boolean, vararg chosen: String) =
        listOf(voter, chosen.joinToString(",") { pollOptionHash(it) }, if (mine) "1" else "0").joinToString("\u001F")

    @Test fun hashIsSha256OfTheOptionName() {
        assertEquals("c1624a26107e1a301a54e536e1313c121b4db310913fe9c653caf352645821a2", pollOptionHash("Beach"))
        assertEquals("0c3eecb944c2e450fd5306f55518b2c6bc0bd710732cf11c2baf282f95d594d4", pollOptionHash("Café ☕"))
    }

    @Test fun optionsRoundTrip() {
        assertEquals(options, splitPollOptions(raw))
        assertEquals(emptyList<String>(), splitPollOptions(null))
        assertEquals(emptyList<String>(), splitPollOptions(""))
    }

    @Test fun cleaningKeepsWordsAndDropsTheSeparator() {
        assertEquals("a b c", cleanPollOption("  a\u001Fb \n c  "))
        assertEquals(listOf("x"), cleanPollOptions(listOf(" x ", "  ", "")))
    }

    @Test fun rulesForASendablePoll() {
        assertTrue(pollCanBeSent("Where?", options))
        assertFalse(pollCanBeSent("  ", options))
        assertFalse(pollCanBeSent("Where?", listOf("Beach")))
        assertFalse(pollCanBeSent("Where?", listOf("Beach", "Beach")))
        assertFalse(pollCanBeSent("Where?", listOf("Beach", " ")))
        assertFalse(pollCanBeSent("Where?", List(POLL_MAX_OPTIONS + 1) { "option $it" }))
        assertTrue(pollCanBeSent("Where?", List(POLL_MAX_OPTIONS) { "option $it" }))
        assertFalse(pollCanBeSent("q".repeat(POLL_MAX_QUESTION + 1), options))
        assertFalse(pollCanBeSent("Where?", listOf("Beach", "x".repeat(POLL_MAX_OPTION + 1))))
    }

    @Test fun talliesVotesPerOptionAndMarksYours() {
        val votes = listOf(
            vote("a@s.whatsapp.net", false, "Beach"),
            vote("b@s.whatsapp.net", false, "Beach", "City"),
            vote("me", true, "City")
        ).joinToString("\u001E")
        val tally = tallyPoll(raw, 0, votes)
        assertEquals(3, tally.voters)
        assertEquals(listOf(2, 0, 2), tally.options.map { it.votes })
        assertEquals(setOf("City"), tally.mine)
        assertFalse(tally.single)
    }

    @Test fun optionsListWhoVotedWithTheirNameAndPhoto() {
        val entry = listOf("a@s.whatsapp.net", pollOptionHash("Beach"), "0", "Asha", "/photos/a.jpg").joinToString("\u001F")
        val noPhoto = listOf("b@s.whatsapp.net", pollOptionHash("Beach"), "0", "", "").joinToString("\u001F")
        val mine = listOf("me", pollOptionHash("Beach"), "1", "", "").joinToString("\u001F")
        val tally = tallyPoll(raw, 0, listOf(entry, noPhoto, mine).joinToString("\u001E"))
        val beach = tally.options.first { it.name == "Beach" }
        assertEquals(listOf("me", "a@s.whatsapp.net", "b@s.whatsapp.net"), beach.voters.map { it.jid })
        assertEquals("Asha", beach.voters[1].name)
        assertEquals("/photos/a.jpg", beach.voters[1].avatarPath)
        assertEquals(null, beach.voters[2].avatarPath)
    }

    @Test fun noVotesMeansZeroEverywhere() {
        val tally = tallyPoll(raw, 1, null)
        assertEquals(0, tally.voters)
        assertEquals(listOf(0, 0, 0), tally.options.map { it.votes })
        assertTrue(tally.mine.isEmpty())
        assertTrue(tally.single)
    }

    @Test fun aVoteForAnUnknownOptionDoesNotCountAsAVoter() {
        val stray = listOf("c@s.whatsapp.net", pollOptionHash("Mountains"), "0").joinToString("\u001F")
        val tally = tallyPoll(raw, 1, stray)
        assertEquals(0, tally.voters)
        assertEquals(listOf(0, 0, 0), tally.options.map { it.votes })
    }

    @Test fun singleChoiceReplacesTheSelection() {
        assertEquals(listOf("Hills"), nextPollSelection(options, setOf("Beach"), "Hills", 1))
        assertEquals(emptyList<String>(), nextPollSelection(options, setOf("Beach"), "Beach", 1))
        assertEquals(listOf("Beach"), nextPollSelection(options, emptySet(), "Beach", 1))
    }

    @Test fun multipleChoiceAddsAndRemovesInOptionOrder() {
        assertEquals(listOf("Beach", "City"), nextPollSelection(options, setOf("City"), "Beach", 0))
        assertEquals(listOf("City"), nextPollSelection(options, setOf("Beach", "City"), "Beach", 0))
    }

    @Test fun aLimitStopsFurtherPicksButStillAllowsRemoving() {
        val full = setOf("Beach", "Hills")
        assertEquals(listOf("Beach", "Hills"), nextPollSelection(options, full, "City", 2))
        assertEquals(listOf("Hills"), nextPollSelection(options, full, "Beach", 2))
    }
}
