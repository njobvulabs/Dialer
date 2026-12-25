package com.whatsgo.app.data

import java.net.InetAddress
import java.net.URL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkPreviewFetcherTest {
    private val base = URL("https://example.com/a/page")

    @Test fun readsOpenGraphTags() {
        val html = """<head><title>Plain</title>
            <meta property="og:title" content="Rock &amp; Roll &#8211; &#x41;">
            <meta content='Two
              lines' property='og:description'/>
            <meta property="og:image" content="/pic.png?a=1&amp;b=2"></head>"""
        assertEquals(
            PageInfo("Rock & Roll – A", "Two lines", "https://example.com/pic.png?a=1&b=2"),
            parsePage(html, base)
        )
    }

    @Test fun fallsBackToPlainTags() {
        val html = """<TITLE> Plain </TITLE><meta name="description" content="a > b">"""
        assertEquals(PageInfo("Plain", "a > b", null), parsePage(html, base))
    }

    @Test fun nothingWithoutATitle() {
        assertNull(parsePage("""<meta name="description" content="x">""", base))
    }

    @Test fun refusesLocalAddresses() {
        for (host in listOf("127.0.0.1", "10.0.0.1", "192.168.1.1", "169.254.1.1", "100.64.0.1", "0.0.0.0", "::1", "fd00::1")) {
            assertFalse(host, LinkPreviewFetcher.isPublicAddress(InetAddress.getByName(host)))
        }
        for (host in listOf("93.184.216.34", "100.128.0.1", "2606:4700::1111")) {
            assertTrue(host, LinkPreviewFetcher.isPublicAddress(InetAddress.getByName(host)))
        }
    }
}
