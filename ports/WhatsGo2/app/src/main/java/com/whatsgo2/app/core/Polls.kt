package com.whatsgo2.app.core

import androidx.compose.runtime.Immutable
import java.security.MessageDigest

const val POLL_MESSAGE_TYPE = "poll"
const val POLL_OPTION_SEPARATOR = '\u001F'
const val POLL_MIN_OPTIONS = 2
const val POLL_MAX_OPTIONS = 12
const val POLL_MAX_QUESTION = 255
const val POLL_MAX_OPTION = 100

fun pollOptionHash(option: String): String =
    MessageDigest.getInstance("SHA-256").digest(option.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

fun splitPollOptions(raw: String?): List<String> =
    if (raw.isNullOrEmpty()) emptyList() else raw.split(POLL_OPTION_SEPARATOR)

fun joinPollOptions(options: List<String>): String = options.joinToString(POLL_OPTION_SEPARATOR.toString())

fun cleanPollOption(text: String): String =
    text.replace(POLL_OPTION_SEPARATOR, ' ').replace(Regex("\\s+"), " ").trim()

fun cleanPollOptions(options: List<String>): List<String> =
    options.map(::cleanPollOption).filter { it.isNotEmpty() }

fun pollCanBeSent(question: String, options: List<String>): Boolean {
    val cleaned = cleanPollOptions(options)
    return question.trim().isNotEmpty() && question.trim().length <= POLL_MAX_QUESTION &&
        cleaned.size in POLL_MIN_OPTIONS..POLL_MAX_OPTIONS &&
        cleaned.toSet().size == cleaned.size &&
        cleaned.all { it.length <= POLL_MAX_OPTION }
}

@Immutable
data class PollVoter(val jid: String, val name: String, val avatarPath: String?)

@Immutable
data class PollOptionTally(
    val name: String,
    val votes: Int,
    val mine: Boolean,
    val voters: List<PollVoter> = emptyList()
)

@Immutable
data class PollTally(
    val options: List<PollOptionTally>,
    val voters: Int,
    val selectable: Int
) {
    val single get() = selectable == 1
    val mine: Set<String> get() = options.filter { it.mine }.mapTo(LinkedHashSet()) { it.name }
}

private class TallyVote(val hashes: Set<String>, val mine: Boolean, val voter: PollVoter)

fun tallyPoll(optionsRaw: String?, selectable: Int, votesRaw: String?): PollTally {
    val names = splitPollOptions(optionsRaw)
    val votes = votesRaw.orEmpty().split('\u001E').mapNotNull { entry ->
        val parts = entry.split('\u001F')
        if (parts.size < 3) null
        else TallyVote(
            parts[1].split(',').filter { it.isNotEmpty() }.toSet(), parts[2] == "1",
            PollVoter(parts[0], parts.getOrElse(3) { "" }, parts.getOrNull(4)?.takeIf { it.isNotEmpty() })
        )
    }.filter { it.hashes.isNotEmpty() }
    val options = names.map { name ->
        val hash = pollOptionHash(name)
        val chosen = votes.filter { hash in it.hashes }
        PollOptionTally(
            name = name,
            votes = chosen.size,
            mine = chosen.any { it.mine },
            voters = chosen.sortedByDescending { it.mine }.map { it.voter }
        )
    }
    val hashes = options.map { pollOptionHash(it.name) }
    return PollTally(options, votes.count { vote -> hashes.any { it in vote.hashes } }, selectable)
}

fun nextPollSelection(options: List<String>, current: Set<String>, tapped: String, selectable: Int): List<String> {
    val next = when {
        tapped in current -> current - tapped
        selectable == 1 -> setOf(tapped)
        selectable > 1 && current.size >= selectable -> current
        else -> current + tapped
    }
    return options.filter { it in next }
}
