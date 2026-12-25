package com.whatsgo2.app.core

/** "@number" in message text. The number is a phone number or a hidden WhatsApp id. */
internal val MENTION_PATTERN = Regex("@(\\d{5,})")

/** The numbers mentioned in [text]. */
internal fun mentionNumbers(text: String): List<String> =
    if ('@' !in text) emptyList() else MENTION_PATTERN.findAll(text).map { it.groupValues[1] }.toList()

/** [text] with each mention the app can name shown as "@Name". */
internal fun nameMentions(text: String, names: Map<String, String>): String =
    MENTION_PATTERN.replace(text) { "@" + (names[it.groupValues[1]] ?: it.groupValues[1]) }

/** Who a mention stands for. [name] is the saved name, their own name, or their number. */
data class Mentioned(
    val number: String,
    val jid: String,
    val name: String,
    val isMe: Boolean,
    /** False when neither a name nor a number is known; [name] then only says so. */
    val known: Boolean = true
)

/** How the author of a group message is introduced above it. */
data class GroupSender(
    val name: String,
    /** In your contacts. Their name is then enough; otherwise the number is shown beside it. */
    val saved: Boolean,
    /** Their phone-number address, empty while only a hidden id is known. */
    val phoneJid: String
)

private val INVITE_PATTERN = Regex(
    "^(?:https?://)?(?:www\\.)?chat\\.whatsapp\\.com/(?:invite/)?([A-Za-z0-9_-]{10,})/?(?:[?#].*)?$",
    RegexOption.IGNORE_CASE
)

/** The invite code in a group invite link, or null for any other address. */
internal fun groupInviteCode(url: String): String? = INVITE_PATTERN.find(url.trim())?.groupValues?.get(1)

/** A group as its invite link describes it, before joining. */
data class GroupInvite(
    val code: String,
    val jid: String,
    val name: String,
    val description: String,
    val members: Int,
    /** An admin must approve people before they join. */
    val approval: Boolean,
    val joined: Boolean,
    val pictureUrl: String
)
