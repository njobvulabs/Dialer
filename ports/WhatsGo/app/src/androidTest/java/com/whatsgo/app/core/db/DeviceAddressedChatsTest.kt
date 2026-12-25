package com.whatsgo.app.core.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceAddressedChatsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "device-addressed-chats-test.db"
    private val own = "10000000001:7@s.whatsapp.net"
    private val other = "10000000002:3@s.whatsapp.net"
    private val ownPlain = "10000000001@s.whatsapp.net"

    @get:Rule val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java
    )

    @After fun cleanUp() {
        context.deleteDatabase(name)
    }

    @Test fun upgradeAndOpenKeepEverythingUnderDeviceAddresses() = runBlocking {
        helper.createDatabase(name, 24).apply {
            insertMessage(this, "only-own-device", own)
            insertMessage(this, "only-other-device", other)
            insertMessage(this, "real-own", ownPlain)
            execSQL("INSERT INTO message_receipts (messageId, jid, deliveredAt, readAt, playedAt) VALUES ('only-own-device', 'peer', 5, 6, 0)")
            execSQL("INSERT INTO message_receipts (messageId, jid, deliveredAt, readAt, playedAt) VALUES ('only-other-device', 'peer', 7, 8, 0)")
            execSQL("INSERT INTO chat_state (chatJid, isPinned, isArchived, pinnedAt) VALUES ('$own', 1, 0, 9)")
            execSQL("INSERT INTO chat_state (chatJid, isPinned, isArchived, pinnedAt) VALUES ('$other', 0, 1, 0)")
            close()
        }
        helper.runMigrationsAndValidate(name, 25, true, AppDatabase.MIGRATION_24_25).close()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_24_25)
            .build()
        try {
            assertEquals("only-own-device", db.messageDao().getById("only-own-device")?.messageId)
            assertEquals(own, db.messageDao().getById("only-own-device")?.chatJid)
            assertEquals(other, db.messageDao().getById("only-other-device")?.chatJid)
            assertEquals(ownPlain, db.messageDao().getById("real-own")?.chatJid)
            assertEquals(1, db.messageDao().messagesForChat(own).first().size)
            assertEquals(1, db.messageDao().messagesForChat(other).first().size)
            val states = db.chatStateDao().observeAll().first()
            assertEquals(setOf(own, other), states.map { it.chatJid }.toSet())
            db.openHelper.readableDatabase.query("SELECT messageId FROM message_receipts ORDER BY messageId").use { cursor ->
                val kept = buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
                assertEquals(listOf("only-other-device", "only-own-device"), kept)
            }
        } finally {
            db.close()
        }
    }

    private fun insertMessage(db: androidx.sqlite.db.SupportSQLiteDatabase, id: String, chat: String) {
        db.execSQL("INSERT INTO messages (messageId, chatJid, senderJid, text, timestamp, fromMe, isRead, status) VALUES ('$id', '$chat', '$chat', 'kept', 1, 0, 1, 'sent')")
    }
}
