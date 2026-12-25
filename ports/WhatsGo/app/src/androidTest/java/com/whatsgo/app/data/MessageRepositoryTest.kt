package com.whatsgo.app.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.whatsgo.app.core.db.AppDatabase
import com.whatsgo.app.core.db.MessageEntity
import com.whatsgo.app.engine.MessageSender
import com.whatsgo.app.engine.SendReceipt
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MessageRepositoryTest {
    private lateinit var db: AppDatabase

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java
        ).build()
    }

    @After fun tearDown() = db.close()

    @Test fun failedTextCanRetryAndReconcile() = runBlocking {
        var attempts = 0
        val sender = object : MessageSender {
            override suspend fun ownJid() = "me@s.whatsapp.net"
            override suspend fun send(message: MessageEntity, localId: String): SendReceipt {
                attempts++
                if (attempts == 1) error("offline")
                return SendReceipt("remote-id", 123L)
            }
            override fun cancel(localId: String) = Unit
        }
        val repository = MessageRepository(db, sender)
        val localId = repository.newLocalId()
        val message = MessageEntity(localId, "chat", "me@s.whatsapp.net", "hello", 100L, true)

        assertTrue(repository.send(message).isFailure)
        assertEquals("failed", db.messageDao().getById(localId)?.status)
        assertTrue(repository.retry(localId).isSuccess)
        assertNull(db.messageDao().getById(localId))
        val sent = db.messageDao().getById("remote-id")
        assertEquals("sent", sent?.status)
        assertEquals(123L, sent?.timestamp)
    }

    @Test fun retryWhileSendingDoesNotSendAgain() = runBlocking {
        var attempts = 0
        val sender = object : MessageSender {
            override suspend fun ownJid() = "me@s.whatsapp.net"
            override suspend fun send(message: MessageEntity, localId: String): SendReceipt {
                attempts++
                return SendReceipt("remote-id", 123L)
            }
            override fun cancel(localId: String) = Unit
        }
        val repository = MessageRepository(db, sender)
        val localId = repository.newLocalId()
        db.messageDao().insert(MessageEntity(localId, "chat", "me@s.whatsapp.net", "hello", 100L, true, status = "sending"))

        assertTrue(repository.retry(localId).isSuccess)
        assertEquals(0, attempts)
    }

    @Test fun existingEchoWinsReconciliation() = runBlocking {
        val sender = object : MessageSender {
            override suspend fun ownJid() = "me@s.whatsapp.net"
            override suspend fun send(message: MessageEntity, localId: String) = SendReceipt("echo", 123L)
            override fun cancel(localId: String) = Unit
        }
        val repository = MessageRepository(db, sender)
        db.messageDao().insert(MessageEntity("echo", "chat", "me@s.whatsapp.net", "echo text", 123L, true))
        val localId = repository.newLocalId()
        assertTrue(repository.send(MessageEntity(localId, "chat", "me@s.whatsapp.net", "hello", 100L, true)).isSuccess)
        assertNull(db.messageDao().getById(localId))
        assertEquals("echo text", db.messageDao().getById("echo")?.text)
    }

    @Test fun lateDeliveryCannotDowngradeReadReceipt() = runBlocking {
        val dao = db.messageDao()
        dao.insert(MessageEntity("id", "chat", "me@s.whatsapp.net", "hello", 100L, true, status = "sent"))
        dao.advanceStatus("id", "read")
        dao.advanceStatus("id", "delivered")
        assertEquals("read", dao.getById("id")?.status)
    }
}
