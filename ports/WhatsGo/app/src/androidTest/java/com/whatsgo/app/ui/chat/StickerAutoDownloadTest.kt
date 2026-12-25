package com.whatsgo.app.ui.chat

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.whatsgo.app.ui.chat.models.ChatMessage
import com.whatsgo.app.ui.chat.models.MediaAttachment
import com.whatsgo.app.ui.chat.models.MediaType
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StickerAutoDownloadTest {
    @get:Rule val rule = createComposeRule()

    @Test fun visibleStickersRetryAndStopAfterDownload() {
        val sticker = MediaAttachment(type = MediaType.STICKER, urlOrPath = "")
        var messages by mutableStateOf(listOf(
            ChatMessage(id = 1, messageId = "received", senderJid = "a", text = "", isMine = false, media = sticker),
            ChatMessage(id = 2, messageId = "sent", senderJid = "b", text = "", isMine = true, media = sticker)
        ))
        val requests = mutableListOf<String>()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MessageList(
                messages = messages, observePlayedCount = { flowOf(0) },
                listState = rememberLazyListState(), onReplySwipe = {}, showSenderNames = false,
                onMediaClick = {}, onMediaVisible = { requests.add(it.messageId) }
            )
        }
        rule.mainClock.advanceTimeBy(100)
        rule.runOnIdle { assertEquals(setOf("received", "sent"), requests.toSet()) }
        rule.mainClock.advanceTimeBy(5_100)
        rule.runOnIdle {
            assertEquals(2, requests.count { it == "received" })
            assertEquals(2, requests.count { it == "sent" })
            messages = messages.map { it.copy(media = sticker.copy(isDownloaded = true)) }
        }
        rule.mainClock.advanceTimeBy(20_000)
        rule.runOnIdle { assertEquals(4, requests.size) }
    }
}
