package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.learn.LearnFeedDao
import com.example.data.learn.LearnFeedEntity

@Database(
    entities = [
        TranslationEntity::class,
        CustomDictionaryEntity::class,
        ChatbotConversationEntity::class,
        ChatbotMessageEntity::class,
        ChannelPostEntity::class,
        LearnFeedEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun translationDao(): TranslationDao
    abstract fun customDictionaryDao(): CustomDictionaryDao
    abstract fun chatbotDao(): ChatbotDao
    abstract fun channelDao(): ChannelDao
    abstract fun learnFeedDao(): LearnFeedDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE translations ADD COLUMN isSaved INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE translations ADD COLUMN pronunciation TEXT")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS custom_dictionary_phrases (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        originalText TEXT NOT NULL,
                        translatedText TEXT NOT NULL,
                        pronunciation TEXT NOT NULL,
                        sourceLanguage TEXT NOT NULL,
                        targetLanguage TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS chatbot_conversations (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS chatbot_messages (
                        id TEXT NOT NULL PRIMARY KEY,
                        conversationId INTEGER NOT NULL,
                        role TEXT NOT NULL,
                        text TEXT NOT NULL,
                        orderIndex INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(conversationId) REFERENCES chatbot_conversations(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_chatbot_messages_conversationId_orderIndex ON chatbot_messages (conversationId, orderIndex)"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE chatbot_conversations ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS channel_posts (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        channelLanguage TEXT NOT NULL,
                        postType TEXT NOT NULL,
                        title TEXT NOT NULL,
                        payloadJson TEXT NOT NULL,
                        caption TEXT NOT NULL,
                        mediaSizeLabel TEXT NOT NULL,
                        isMediaLoaded INTEGER NOT NULL DEFAULT 0,
                        userReactionEmoji TEXT,
                        isStarred INTEGER NOT NULL DEFAULT 0,
                        dayKey TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_channel_posts_channelLanguage_createdAt ON channel_posts (channelLanguage, createdAt)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_channel_posts_channelLanguage_dayKey ON channel_posts (channelLanguage, dayKey)"
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS learn_feed_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        nativeLanguage TEXT NOT NULL,
                        targetLanguage TEXT NOT NULL,
                        languagePairKey TEXT NOT NULL,
                        cefrLevel TEXT NOT NULL,
                        editionDayKey TEXT NOT NULL,
                        editionSlot TEXT NOT NULL,
                        editionSlotKey TEXT NOT NULL,
                        topicId TEXT NOT NULL,
                        blueprintId TEXT NOT NULL,
                        cardKind TEXT NOT NULL,
                        orderInEdition INTEGER NOT NULL,
                        payloadJson TEXT NOT NULL,
                        isSaved INTEGER NOT NULL DEFAULT 0,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_learn_feed_items_languagePairKey_createdAt ON learn_feed_items (languagePairKey, createdAt)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_learn_feed_items_languagePairKey_editionSlotKey ON learn_feed_items (languagePairKey, editionSlotKey)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_learn_feed_items_isSaved_createdAt ON learn_feed_items (isSaved, createdAt)"
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "vozviva_translations.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8
                    )
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
