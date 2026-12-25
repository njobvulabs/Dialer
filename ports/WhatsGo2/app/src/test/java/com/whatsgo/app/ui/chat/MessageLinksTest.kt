package com.whatsgo.app.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageLinksTest {
    private fun urls(text: String) = findLinks(text).map { it.url }
    private fun shown(text: String) = findLinks(text).map { text.substring(it.start, it.end) }

    @Test fun findsSchemeWwwAndBareDomains() {
        assertEquals(listOf("https://example.com/a?b=1#c"), urls("see https://example.com/a?b=1#c now"))
        assertEquals(listOf("http://192.168.0.1:8080/x"), urls("http://192.168.0.1:8080/x"))
        assertEquals(listOf("https://www.example.org"), urls("www.example.org"))
        assertEquals(listOf("https://github.com/adithyanlabs"), urls("at github.com/adithyanlabs"))
        assertEquals(listOf("https://Example.com"), urls("Https://Example.com"))
    }

    @Test fun leavesSentencePunctuationOut() {
        assertEquals(listOf("example.com"), shown("Go to example.com."))
        assertEquals(listOf("https://example.com/a"), shown("(https://example.com/a), ok?"))
        assertEquals(
            listOf("https://en.wikipedia.org/wiki/Go_(game)"),
            shown("(https://en.wikipedia.org/wiki/Go_(game))")
        )
    }

    @Test fun findsEmailAddresses() {
        assertEquals(listOf("mailto:a.b+c@mail.example.com"), urls("write a.b+c@mail.example.com."))
    }

    @Test fun findsPhoneNumbers() {
        assertEquals(listOf("tel:+919876543210"), urls("call +91 98765 43210."))
        assertEquals(listOf("tel:+15551234567"), urls("+1 (555) 123-4567"))
        assertEquals(listOf("tel:+442079460958"), urls("+44 (0)20 7946 0958"))
        assertEquals(listOf("tel:9876543210"), urls("my number:9876543210"))
        assertEquals(listOf("tel:5551234567"), urls("(555) 123-4567"))
        assertEquals(listOf("(555) 123-4567"), shown("Office (555) 123-4567, ask for me"))
        assertEquals(listOf("tel:9876543210", "tel:9123456780"), urls("9876543210, 9123456780"))
    }

    @Test fun ignoresOtherNumbers() {
        for (text in listOf(
            "OTP 482913", "2026-11-28 10:30", "28-11-2026 1030", "192.168.100.200", "Rs 1,250,000,000",
            "4111 1111 1111 1111", "1732800000000", "order#9876543210", "id_9876543210", "9876543210kg",
            "+12345", "3.14159265358979", "100 200 300 400 500"
        )) {
            assertEquals(text, emptyList<String>(), urls(text))
        }
    }

    @Test fun keepsNumbersInsideAddresses() {
        assertEquals(listOf("https://example.com/9876543210"), urls("https://example.com/9876543210"))
    }

    @Test fun ignoresOrdinaryText() {
        for (text in listOf("file.txt", "e.g. this", "end.In the", "version 1.2.3", "@15551234567", "https://", "a.company")) {
            assertEquals(text, emptyList<String>(), urls(text))
        }
    }

    @Test fun neverYieldsOtherSchemes() {
        assertEquals(emptyList<String>(), urls("javascript:alert(1) file:///sdcard/x intent://y"))
    }

    @Test fun findsSeveralInOrder() {
        assertEquals(listOf("https://a.com", "https://b.io"), urls("a.com and\nb.io"))
    }
}
