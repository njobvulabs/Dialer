package com.whatsgo2.app.core

/*
 * A message you send to a group shows blue ticks only once every other member has read it, or for
 * audio, played it. Until then it stays at double grey.
 */

/** Message types that members report as played. */
internal val PLAYABLE_TYPES = setOf("voice", "audio", "voice_once", "voice_once_opened")

/** Matches your own [PLAYABLE_TYPES] messages in a group, in a query on the messages table. */
internal const val GROUP_AUDIO_SQL =
    "(fromMe = 1 AND chatJid LIKE '%@g.us' AND IFNULL(mediaType, '') IN " +
        "('voice', 'audio', 'voice_once', 'voice_once_opened'))"

/** Matches your own messages in a group, in a query on the messages table. */
internal const val OWN_GROUP_SQL = "(fromMe = 1 AND chatJid LIKE '%@g.us')"

/**
 * Who a group message sent at [sentAt] has to reach before its ticks change: the members other
 * than you. Someone known to have joined later isn't waited for: they are missing from [sentTo],
 * the members noted at the time, or [joinedAt] says so.
 */
internal fun expectedRecipients(
    members: List<GroupMember>,
    sentTo: Set<String>?,
    joinedAt: Map<String, Long> = emptyMap(),
    sentAt: Long = 0L
): List<String> = members.filterNot { it.isMe }.map { it.jid }
    .filter { (sentTo == null || it in sentTo) && (joinedAt[it] ?: 0L) <= sentAt }

/** Where, among the receipts, the times members joined [groupJid] are kept. */
internal fun joinedKey(groupJid: String) = "joined:$groupJid"

/** Whether all of [expected] are in [who]. False when nobody is expected. */
internal fun everyoneIn(expected: List<String>, who: Collection<String>): Boolean =
    expected.isNotEmpty() && expected.all { it in who }

/** Among a received message's receipts, the entry saying this account opened it. */
internal const val OPENED_BY_ME = "self"
/** Marks, among a message's receipts, that the members at the time it was sent are listed. */
internal const val SENT_TO_NOTED = "*"
/** How soon after sending the current members still are the ones it was sent to. */
internal const val SENT_TO_WINDOW_SEC = 10 * 60L
