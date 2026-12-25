package com.whatsgo.app.engine

import com.whatsgo.app.proto.EventKind
import com.whatsgo.app.proto.MessageEvent
import com.whatsgo.app.proto.PollMessageEvent
import com.whatsgo.app.proto.PollVoteEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class ProtoEventSinkTest {
    @Test fun decodesMessageEvent() = runBlocking {
        val received = CompletableDeferred<String>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val callback = object : NoopLoginCallback() {
                override fun onMessage(
                    chatJID: String, senderJID: String, messageID: String,
                    text: String, timestamp: Long, fromMe: Boolean,
                    quotedID: String, quotedText: String, senderPushName: String,
                    quotedSenderJID: String
                ) {
                    received.complete("$chatJID|$messageID|$text")
                }
            }
            val sink = ProtoEventSink(callback, scope)
            val event = MessageEvent.newBuilder()
                .setChatJid("chat").setMessageId("id").setText("hello").build()
            sink.onEvent(EventKind.MESSAGE_VALUE, event.toByteArray())
            assertEquals("chat|id|hello", withTimeout(5_000) { received.await() })
        } finally {
            scope.cancel()
        }
    }

    @Test fun decodesPollMessageEvent() = runBlocking {
        val received = CompletableDeferred<String>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val callback = object : NoopLoginCallback() {
                override fun onPollMessage(
                    chatJID: String, senderJID: String, messageID: String, question: String, options: String,
                    selectableCount: Long, timestamp: Long, fromMe: Boolean, quotedID: String, quotedText: String,
                    quotedSenderJID: String, senderPushName: String
                ) {
                    received.complete("$chatJID|$messageID|$question|$options|$selectableCount|$fromMe|$quotedID")
                }
            }
            val sink = ProtoEventSink(callback, scope)
            val event = PollMessageEvent.newBuilder()
                .setChatJid("chat").setMessageId("id").setQuestion("Where?").setOptions("a\u001Fb")
                .setSelectableCount(1).setFromMe(true).setQuotedId("q").build()
            sink.onEvent(EventKind.POLL_MESSAGE_VALUE, event.toByteArray())
            assertEquals("chat|id|Where?|a\u001Fb|1|true|q", withTimeout(5_000) { received.await() })
        } finally {
            scope.cancel()
        }
    }

    @Test fun decodesPollVoteEvent() = runBlocking {
        val received = CompletableDeferred<String>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val callback = object : NoopLoginCallback() {
                override fun onPollVote(
                    chatJID: String, pollID: String, voterJID: String, fromMe: Boolean,
                    selectedHashes: String, timestamp: Long
                ) {
                    received.complete("$chatJID|$pollID|$voterJID|$fromMe|$selectedHashes|$timestamp")
                }
            }
            val sink = ProtoEventSink(callback, scope)
            val event = PollVoteEvent.newBuilder()
                .setChatJid("chat").setPollId("poll").setVoterJid("voter").setFromMe(false)
                .setSelectedHashes("ab,cd").setTimestamp(42).build()
            sink.onEvent(EventKind.POLL_VOTE_VALUE, event.toByteArray())
            assertEquals("chat|poll|voter|false|ab,cd|42", withTimeout(5_000) { received.await() })
        } finally {
            scope.cancel()
        }
    }
}
