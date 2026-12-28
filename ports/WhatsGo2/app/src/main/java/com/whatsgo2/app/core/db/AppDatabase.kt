package com.whatsgo2.app.core.db

import android.content.Context
import com.whatsgo2.app.BuildConfig
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MessageEntity::class,
        ProfileEntity::class,
        ContactEntity::class,
        StatusEntity::class,
        StatusViewerEntity::class,
        ChannelEntity::class,
        StickerEntity::class,
        ReceiptEntity::class,
        ChatStateEntity::class,
        ChatEntity::class,
        CallLogEntity::class,
        GroupInfoEntity::class,
        ReactionEntity::class,
        LinkPreviewEntity::class,
        EditHistoryEntity::class,
        ParkedMessageEntity::class,
        StickerReactionEntity::class,
        PollVoteEntity::class,
        VoicemailEntity::class
    ],
    version = 27,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
    abstract fun profileDao(): ProfileDao
    abstract fun contactDao(): ContactDao
    abstract fun statusDao(): StatusDao
    abstract fun channelDao(): ChannelDao
    abstract fun stickerDao(): StickerDao
    abstract fun receiptDao(): ReceiptDao
    abstract fun chatStateDao(): ChatStateDao
    abstract fun callLogDao(): CallLogDao
    abstract fun groupInfoDao(): GroupInfoDao
    abstract fun reactionDao(): ReactionDao
    abstract fun linkPreviewDao(): LinkPreviewDao
    abstract fun editHistoryDao(): EditHistoryDao
    abstract fun parkedMessageDao(): ParkedMessageDao
    abstract fun stickerReactionDao(): StickerReactionDao
    abstract fun pollVoteDao(): PollVoteDao
    abstract fun voicemailDao(): VoicemailDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `channels` (" +
                            "`jid` TEXT NOT NULL, " +
                            "`name` TEXT NOT NULL, " +
                            "`description` TEXT NOT NULL, " +
                            "`subscribers` INTEGER NOT NULL, " +
                            "`verified` INTEGER NOT NULL, " +
                            "`muted` INTEGER NOT NULL, " +
                            "PRIMARY KEY(`jid`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_messages_chatJid_timestamp` " +
                            "ON `messages` (`chatJid`, `timestamp`)"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_messages_chatJid_fromMe_isRead` " +
                            "ON `messages` (`chatJid`, `fromMe`, `isRead`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_messages_quotedId` " +
                            "ON `messages` (`quotedId`)"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN mediaSeconds INTEGER")
                db.execSQL("ALTER TABLE messages ADD COLUMN mediaWaveform BLOB")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN mediaAnimated INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS `stickers` (`id` TEXT NOT NULL, `url` TEXT NOT NULL, `directPath` TEXT NOT NULL, `mediaKey` BLOB NOT NULL, `fileEncSha256` BLOB NOT NULL, `fileSha256` BLOB NOT NULL, `fileLength` INTEGER NOT NULL, `mimetype` TEXT NOT NULL, `animated` INTEGER NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `localPath` TEXT, `isFavorite` INTEGER NOT NULL, `lastUsed` INTEGER NOT NULL, `receivedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_stickers_isFavorite` ON `stickers` (`isFavorite`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_stickers_lastUsed` ON `stickers` (`lastUsed`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_stickers_receivedAt` ON `stickers` (`receivedAt`)")
            }
        }
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN mediaFileName TEXT")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN isForwarded INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN pinnedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN pinExpiresAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS `message_receipts` (`messageId` TEXT NOT NULL, `jid` TEXT NOT NULL, `deliveredAt` INTEGER NOT NULL, `readAt` INTEGER NOT NULL, PRIMARY KEY(`messageId`, `jid`))")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN deletedAt INTEGER NOT NULL DEFAULT 0")
            }
        }
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `chat_state` (`chatJid` TEXT NOT NULL, `isPinned` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL, `pinnedAt` INTEGER NOT NULL, PRIMARY KEY(`chatJid`))")
            }
        }

        // Version 10 was shipped before the version number was reset to 1. Keep 9->10
        // schema-neutral so both current v9 and early v10 databases can reach v11.
        internal val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }

        internal val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = db.query("PRAGMA table_info(`messages`)").use { cursor ->
                    buildSet {
                        while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
                    }
                }
                fun addColumn(name: String, definition: String) {
                    if (name !in columns) db.execSQL("ALTER TABLE `messages` ADD COLUMN $definition")
                }
                addColumn("mediaFileName", "`mediaFileName` TEXT")
                addColumn("mediaSeconds", "`mediaSeconds` INTEGER")
                addColumn("mediaWaveform", "`mediaWaveform` BLOB")
                addColumn("mediaAnimated", "`mediaAnimated` INTEGER NOT NULL DEFAULT 0")
                addColumn("isDeleted", "`isDeleted` INTEGER NOT NULL DEFAULT 0")
                addColumn("deletedAt", "`deletedAt` INTEGER NOT NULL DEFAULT 0")
                addColumn("isForwarded", "`isForwarded` INTEGER NOT NULL DEFAULT 0")
                addColumn("isPinned", "`isPinned` INTEGER NOT NULL DEFAULT 0")
                addColumn("pinnedAt", "`pinnedAt` INTEGER NOT NULL DEFAULT 0")
                addColumn("pinExpiresAt", "`pinExpiresAt` INTEGER NOT NULL DEFAULT 0")

                db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_chatJid_timestamp` ON `messages` (`chatJid`, `timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_chatJid_fromMe_isRead` ON `messages` (`chatJid`, `fromMe`, `isRead`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_quotedId` ON `messages` (`quotedId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `channels` (`jid` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `subscribers` INTEGER NOT NULL, `verified` INTEGER NOT NULL, `muted` INTEGER NOT NULL, PRIMARY KEY(`jid`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `stickers` (`id` TEXT NOT NULL, `url` TEXT NOT NULL, `directPath` TEXT NOT NULL, `mediaKey` BLOB NOT NULL, `fileEncSha256` BLOB NOT NULL, `fileSha256` BLOB NOT NULL, `fileLength` INTEGER NOT NULL, `mimetype` TEXT NOT NULL, `animated` INTEGER NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `localPath` TEXT, `isFavorite` INTEGER NOT NULL, `lastUsed` INTEGER NOT NULL, `receivedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_stickers_isFavorite` ON `stickers` (`isFavorite`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_stickers_lastUsed` ON `stickers` (`lastUsed`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_stickers_receivedAt` ON `stickers` (`receivedAt`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `message_receipts` (`messageId` TEXT NOT NULL, `jid` TEXT NOT NULL, `deliveredAt` INTEGER NOT NULL, `readAt` INTEGER NOT NULL, PRIMARY KEY(`messageId`, `jid`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `chat_state` (`chatJid` TEXT NOT NULL, `isPinned` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL, `pinnedAt` INTEGER NOT NULL, PRIMARY KEY(`chatJid`))")
            }
        }

        private fun createChatTriggers(db: SupportSQLiteDatabase) {
            db.execSQL("""CREATE TRIGGER IF NOT EXISTS chats_message_insert AFTER INSERT ON messages BEGIN
                INSERT INTO chats(chatJid, latestMessageId) VALUES (NEW.chatJid, NEW.messageId)
                ON CONFLICT(chatJid) DO UPDATE SET latestMessageId =
                    (SELECT messageId FROM messages WHERE chatJid = NEW.chatJid
                     ORDER BY timestamp DESC, rowid DESC LIMIT 1);
            END""")
            db.execSQL("""CREATE TRIGGER IF NOT EXISTS chats_message_update AFTER UPDATE OF messageId, chatJid, timestamp ON messages BEGIN
                DELETE FROM chats WHERE chatJid = OLD.chatJid AND NOT EXISTS
                    (SELECT 1 FROM messages WHERE chatJid = OLD.chatJid);
                INSERT INTO chats(chatJid, latestMessageId)
                SELECT chatJid, messageId FROM messages WHERE chatJid = NEW.chatJid
                ORDER BY timestamp DESC, rowid DESC LIMIT 1
                ON CONFLICT(chatJid) DO UPDATE SET latestMessageId = excluded.latestMessageId;
            END""")
            db.execSQL("""CREATE TRIGGER IF NOT EXISTS chats_message_delete AFTER DELETE ON messages BEGIN
                DELETE FROM chats WHERE chatJid = OLD.chatJid AND NOT EXISTS
                    (SELECT 1 FROM messages WHERE chatJid = OLD.chatJid);
                INSERT INTO chats(chatJid, latestMessageId)
                SELECT chatJid, messageId FROM messages WHERE chatJid = OLD.chatJid
                ORDER BY timestamp DESC, rowid DESC LIMIT 1
                ON CONFLICT(chatJid) DO UPDATE SET latestMessageId = excluded.latestMessageId;
            END""")
        }

        internal val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS chats (chatJid TEXT NOT NULL PRIMARY KEY, latestMessageId TEXT NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_messages_chatJid_isPinned ON messages (chatJid, isPinned)")
                db.execSQL("""INSERT INTO chats(chatJid, latestMessageId)
                    SELECT chatJid, messageId FROM messages m
                    WHERE rowid = (SELECT rowid FROM messages WHERE chatJid = m.chatJid
                                   ORDER BY timestamp DESC, rowid DESC LIMIT 1)""")
                createChatTriggers(db)
            }
        }

        internal val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `call_log` (`callId` TEXT NOT NULL, `peerJid` TEXT NOT NULL, " +
                            "`groupJid` TEXT, `isGroup` INTEGER NOT NULL, `isVideo` INTEGER NOT NULL, " +
                            "`incoming` INTEGER NOT NULL, `outcome` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, " +
                            "`durationSec` INTEGER NOT NULL, PRIMARY KEY(`callId`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_call_log_startedAt` ON `call_log` (`startedAt`)")
            }
        }

        internal val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `group_info` (`jid` TEXT NOT NULL, `json` TEXT NOT NULL, " +
                            "`fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`jid`))"
                )
                // the username column held text typed in the app; it now mirrors your WhatsApp username
                db.execSQL("UPDATE profile SET username = ''")
            }
        }

        internal val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN stickerAudio BLOB")
                db.execSQL("ALTER TABLE messages ADD COLUMN stickerAudioPath TEXT")
            }
        }

        internal val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN isEdited INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE messages ADD COLUMN editSource BLOB")
            }
        }

        internal val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE stickers ADD COLUMN soundRef BLOB")
                db.execSQL("ALTER TABLE stickers ADD COLUMN soundPath TEXT")
            }
        }

        internal val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `reactions` (`messageId` TEXT NOT NULL, `reactorJid` TEXT NOT NULL, `emoji` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`messageId`, `reactorJid`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reactions_messageId` ON `reactions` (`messageId`)")
                db.execSQL("ALTER TABLE messages ADD COLUMN mentions TEXT")
            }
        }

        internal val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE message_receipts ADD COLUMN playedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        internal val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE channels ADD COLUMN role TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE channels ADD COLUMN invite TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE channels ADD COLUMN reactions TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE channels ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        internal val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `link_previews` (`messageId` TEXT NOT NULL, `url` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `thumbnail` BLOB, PRIMARY KEY(`messageId`))")
            }
        }

        internal val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE statuses ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
            }
        }

        internal val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `message_edits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `messageId` TEXT NOT NULL, `text` TEXT NOT NULL, `replacedAt` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_message_edits_messageId` ON `message_edits` (`messageId`)")
            }
        }

        internal val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `parked_messages` (`messageId` TEXT NOT NULL, `payload` BLOB NOT NULL, `error` TEXT NOT NULL, `parkedAt` INTEGER NOT NULL, PRIMARY KEY(`messageId`))")
            }
        }

        internal val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `sticker_reactions` (`reactionId` TEXT NOT NULL, `targetId` TEXT NOT NULL, `reactorJid` TEXT NOT NULL, `stickerId` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `soundRef` BLOB, PRIMARY KEY(`reactionId`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sticker_reactions_targetId` ON `sticker_reactions` (`targetId`)")
            }
        }

        internal val MIGRATION_25_26 = object : Migration(25, 26) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `pollOptions` TEXT")
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `pollSelectable` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS `poll_votes` (`pollId` TEXT NOT NULL, `voterJid` TEXT NOT NULL, `hashes` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`pollId`, `voterJid`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_poll_votes_pollId` ON `poll_votes` (`pollId`)")
            }
        }

        internal val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `voicemails` (`callId` TEXT NOT NULL, `peerJid` TEXT NOT NULL, `path` TEXT NOT NULL, `durationSec` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `heard` INTEGER NOT NULL, PRIMARY KEY(`callId`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_voicemails_createdAt` ON `voicemails` (`createdAt`)")
            }
        }

        private val editHistoryTriggers = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) = createEditHistoryTriggers(db)
            override fun onOpen(db: SupportSQLiteDatabase) = createEditHistoryTriggers(db)
        }

        private val chatTriggers = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) = createChatTriggers(db)
            override fun onOpen(db: SupportSQLiteDatabase) = createChatTriggers(db)
        }

        private val linkPreviewTriggers = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) = createLinkPreviewTriggers(db)
            override fun onOpen(db: SupportSQLiteDatabase) = createLinkPreviewTriggers(db)
        }

        fun get(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "whatsgo2_messages.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27)
                    .addCallback(chatTriggers)
                    .addCallback(linkPreviewTriggers)
                    .addCallback(editHistoryTriggers)
                    .apply { if (BuildConfig.DEBUG) fallbackToDestructiveMigration(true) }
                    .build().also { instance = it }
            }
        }
    }
}
