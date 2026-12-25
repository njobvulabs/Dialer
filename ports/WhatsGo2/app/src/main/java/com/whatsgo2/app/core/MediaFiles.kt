package com.whatsgo2.app.core

import java.security.MessageDigest

private val SAFE_MEDIA_COMPONENT = Regex("[A-Za-z0-9_-]{1,128}")
private val SAFE_EXTENSION = Regex("[A-Za-z0-9]{1,10}")

fun safeFileName(id: String): String {
    if (SAFE_MEDIA_COMPONENT.matches(id)) return id
    return MessageDigest.getInstance("SHA-1")
        .digest(id.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

fun safeMediaExtension(fileName: String?, fallback: String): String =
    fileName?.substringAfterLast('.', "")
        ?.takeIf { SAFE_EXTENSION.matches(it) }
        ?: fallback
