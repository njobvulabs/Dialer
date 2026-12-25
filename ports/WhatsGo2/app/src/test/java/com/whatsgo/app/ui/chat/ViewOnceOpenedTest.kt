package com.whatsgo.app.ui.chat

import com.whatsgo.app.core.ViewOnceKind
import com.whatsgo.app.ui.chat.models.ChatMessage
import com.whatsgo.app.ui.chat.models.MessageStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewOnceOpenedTest {

    private fun message(plays: Int, kind: ViewOnceKind? = ViewOnceKind.PHOTO) = ChatMessage(
        id = 1, messageId = "m", senderJid = "a@s.whatsapp.net", text = "", isMine = true,
        status = MessageStatus.READ, viewOnceKind = kind, viewOnceUnlimited = true,
        viewOnceSaved = true, playedCount = plays
    )

    @Test
    fun showsOpenedOnceSomeoneOpensItAndStaysOpenableWhenUnlimited() {
        assertFalse(message(0).viewOnceShownOpened)
        assertTrue(message(1).viewOnceShownOpened)
        assertTrue(message(1).viewOnceOpenable)
    }

    @Test
    fun playedAudioThatIsNotViewOnceIsNotMarkedOpened() {
        assertFalse(message(1, kind = null).viewOnceShownOpened)
    }
}
