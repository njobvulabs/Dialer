package com.whatsgo.app.core

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MediaReuseTest {
    @get:Rule val folder = TemporaryFolder()

    private fun file(name: String, content: String): File = folder.newFile(name).apply { writeText(content) }
    private fun sha(content: String) = MessageDigest.getInstance("SHA-256").digest(content.toByteArray())

    @Test fun findsTheFileWithTheSameContent() {
        val other = file("other", "abcd")
        val same = file("same", "wxyz")
        val found = fileWithContent(listOf("/missing", other.path, same.path), 4, sha("wxyz"))
        assertEquals(same, found)
    }

    @Test fun ignoresFilesOfAnotherSizeOrContent() {
        val files = listOf(file("short", "wx").path, file("different", "abcd").path)
        assertNull(fileWithContent(files, 4, sha("wxyz")))
    }

    @Test fun matchesNothingWithoutASizeOrHash() {
        val files = listOf(file("empty", "").path)
        assertNull(fileWithContent(files, 0, sha("")))
        assertNull(fileWithContent(files, 4, ByteArray(0)))
    }
}
