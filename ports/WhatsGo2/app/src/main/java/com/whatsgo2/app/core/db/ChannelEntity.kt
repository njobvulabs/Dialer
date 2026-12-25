package com.whatsgo2.app.core.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "channels")
data class ChannelEntity(
    @PrimaryKey val jid: String,
    val name: String,
    val description: String = "",
    val subscribers: Long = 0L,
    val verified: Boolean = false,
    val muted: Boolean = false,
    /** "owner", "admin", "subscriber" or "guest"; empty until WhatsApp says. */
    @ColumnInfo(defaultValue = "") val role: String = "",
    /** The code at the end of the channel's share link. */
    @ColumnInfo(defaultValue = "") val invite: String = "",
    /** Which reactions followers may use: "all", "basic", "none" or "blocklist". */
    @ColumnInfo(defaultValue = "") val reactions: String = "",
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L
) {
    /** Whether this account may post here. */
    val canPost: Boolean get() = role == "owner" || role == "admin"
    val isOwner: Boolean get() = role == "owner"
}
