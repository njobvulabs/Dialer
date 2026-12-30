package com.wirelessalien.zipxtract

import com.wirelessalien.zipxtract.helper.OpenFileHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenFileHelperTest {

    @Test
    fun bridgeContractMatchesHostLiterals() {
        assertEquals("com.example.OPEN_MEDIA", OpenFileHelper.ACTION_OPEN_MEDIA)
        assertEquals("com.example.extra.MEDIA_PATH", OpenFileHelper.EXTRA_MEDIA_PATH)
        assertEquals("com.example.extra.MEDIA_MIME", OpenFileHelper.EXTRA_MEDIA_MIME)
        assertEquals("com.example.MainActivity", OpenFileHelper.HOST_MAIN_ACTIVITY)
    }

    @Test
    fun mediaKindMatchesHostClassification() {
        assertEquals("image", OpenFileHelper.mediaKind("PNG"))
        assertEquals("image", OpenFileHelper.mediaKind(".jpg"))
        assertEquals("video", OpenFileHelper.mediaKind("mkv"))
        assertEquals("video", OpenFileHelper.mediaKind(".M4V"))
        assertEquals("audio", OpenFileHelper.mediaKind("MP3"))
        assertEquals("audio", OpenFileHelper.mediaKind(".m4a"))
        assertEquals("image", OpenFileHelper.mediaKind("weird", "image/avif"))
        assertEquals("video", OpenFileHelper.mediaKind("weird", "video/webm"))
        assertEquals("audio", OpenFileHelper.mediaKind("weird", "audio/opus"))
        assertNull(OpenFileHelper.mediaKind("zip", "application/zip"))
        assertNull(OpenFileHelper.mediaKind("pdf", "application/pdf"))
        assertNull(OpenFileHelper.mediaKind("txt", "text/plain"))
        assertNull(OpenFileHelper.mediaKind("", null))
    }
}
