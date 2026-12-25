package com.whatsgo2.app.core

import org.json.JSONArray
import org.json.JSONObject

data class GroupMember(
    val jid: String,
    val name: String,
    val isAdmin: Boolean,
    val isSuperAdmin: Boolean,
    val isMe: Boolean
)

data class GroupInfoData(
    val jid: String,
    val name: String,
    val description: String,
    val descriptionBy: String,
    val descriptionAt: Long,
    val createdAt: Long,
    val createdBy: String,
    val locked: Boolean,
    val announce: Boolean,
    val adminAddOnly: Boolean,
    val ephemeralSeconds: Long,
    val isCommunity: Boolean,
    val inviteLink: String,
    val members: List<GroupMember>,
    /** An admin must approve people before they join. */
    val joinApproval: Boolean = false,
    /** The community this group belongs to, or "". */
    val linkedParent: String = "",
    /** A community's announcement group. */
    val isDefaultSubGroup: Boolean = false
) {
    val memberCount: Int get() = members.size

    /** The form stored in the group_info table. */
    fun toJson(): String = JSONObject()
        .put("jid", jid).put("name", name).put("description", description)
        .put("descriptionBy", descriptionBy).put("descriptionAt", descriptionAt)
        .put("createdAt", createdAt).put("createdBy", createdBy)
        .put("locked", locked).put("announce", announce).put("adminAddOnly", adminAddOnly)
        .put("ephemeralSeconds", ephemeralSeconds).put("isCommunity", isCommunity)
        .put("inviteLink", inviteLink)
        .put("joinApproval", joinApproval).put("linkedParent", linkedParent)
        .put("defaultSub", isDefaultSubGroup)
        .put("members", JSONArray().also { list ->
            members.forEach {
                list.put(
                    JSONObject().put("jid", it.jid).put("name", it.name).put("admin", it.isAdmin)
                        .put("superAdmin", it.isSuperAdmin).put("me", it.isMe)
                )
            }
        })
        .toString()

    companion object {
        fun fromJson(json: String): GroupInfoData {
            val o = JSONObject(json)
            val list = o.getJSONArray("members")
            return GroupInfoData(
                jid = o.getString("jid"), name = o.optString("name"), description = o.optString("description"),
                descriptionBy = o.optString("descriptionBy"), descriptionAt = o.optLong("descriptionAt"),
                createdAt = o.optLong("createdAt"), createdBy = o.optString("createdBy"),
                locked = o.optBoolean("locked"), announce = o.optBoolean("announce"),
                adminAddOnly = o.optBoolean("adminAddOnly"), ephemeralSeconds = o.optLong("ephemeralSeconds"),
                isCommunity = o.optBoolean("isCommunity"), inviteLink = o.optString("inviteLink"),
                joinApproval = o.optBoolean("joinApproval"), linkedParent = o.optString("linkedParent"),
                isDefaultSubGroup = o.optBoolean("defaultSub"),
                members = List(list.length()) { i ->
                    val m = list.getJSONObject(i)
                    GroupMember(
                        m.getString("jid"), m.optString("name"), m.optBoolean("admin"),
                        m.optBoolean("superAdmin"), m.optBoolean("me")
                    )
                }
            )
        }
    }
}
