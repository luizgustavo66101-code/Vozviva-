package com.example

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.TranslationEntity
import com.example.data.local.TranslationHistoryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppDatabaseMigrationAndFilterTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private lateinit var repository: TranslationHistoryRepository

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = TranslationHistoryRepository(db.translationDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `filtered DAO and repository queries separate saved and unsaved items with pronunciations`() = runTest {
        val savedId = repository.saveTranslation(
            originalText = "Estou aqui de férias",
            translatedText = "I am here on vacation",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            isSaved = true,
            pronunciation = "ai ém rír on vei-kei-shon"
        )
        val unsavedId = repository.saveTranslation(
            originalText = "Bom dia",
            translatedText = "Good morning",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            isSaved = false,
            pronunciation = "gud mór-nin"
        )

        val savedOnly = repository.savedTranslations.first()
        val unsavedOnly = repository.unsavedTranslations.first()
        val filterTrue = repository.observeTranslationsBySavedStatus(true).first()
        val filterFalse = repository.observeTranslationsBySavedStatus(false).first()

        assertEquals(listOf(savedId), savedOnly.map { it.databaseId })
        assertEquals("ai ém rír on vei-kei-shon", savedOnly.first().pronunciation)
        assertEquals(listOf(unsavedId), unsavedOnly.map { it.databaseId })
        assertEquals("gud mór-nin", unsavedOnly.first().pronunciation)
        assertEquals(savedOnly, filterTrue)
        assertEquals(unsavedOnly, filterFalse)

        // Toggling saved moves item cleanly across filtered Room queries
        repository.toggleSaved(unsavedId, true)
        val savedAfterToggle = repository.savedTranslations.first()
        val unsavedAfterToggle = repository.unsavedTranslations.first()

        assertEquals(2, savedAfterToggle.size)
        assertTrue(unsavedAfterToggle.isEmpty())
    }

    @Test
    fun `migration from v1 through v3 preserves rows and supports saved vs unsaved filters`() = runTest {
        val dbName = "migration_v1_v3_${System.nanoTime()}.db"
        val dbFile = app.getDatabasePath(dbName).apply { parentFile?.mkdirs() }

        SQLiteDatabase.openOrCreateDatabase(dbFile, null).apply {
            execSQL(
                """
                CREATE TABLE IF NOT EXISTS translations (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    originalText TEXT NOT NULL,
                    translatedText TEXT NOT NULL,
                    sourceLanguage TEXT NOT NULL,
                    targetLanguage TEXT NOT NULL,
                    detectedLanguage TEXT NOT NULL,
                    timestamp INTEGER NOT NULL
                )
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO translations (originalText, translatedText, sourceLanguage, targetLanguage, detectedLanguage, timestamp)
                VALUES ('Olá', 'Hello', 'pt-BR', 'en-US', 'PT → EN', 1700000000000)
                """.trimIndent()
            )
            version = 1
            close()
        }

        val migratedDb = Room.databaseBuilder(app, AppDatabase::class.java, dbName)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8
            )
            .allowMainThreadQueries()
            .build()

        val dao = migratedDb.translationDao()
        val unsaved = dao.getUnsavedTranslations().first()
        assertEquals(1, unsaved.size)
        assertEquals("Hello", unsaved.first().translatedText)
        assertEquals(null, unsaved.first().pronunciation)

        dao.updatePronunciation(unsaved.first().id, "rê-lou")
        dao.updateSavedStatus(unsaved.first().id, true)

        val saved = dao.getSavedTranslations().first()
        assertEquals(1, saved.size)
        assertEquals("rê-lou", saved.first().pronunciation)
        assertTrue(dao.getUnsavedTranslations().first().isEmpty())

        val chatRepo = com.example.data.local.ChatbotHistoryRepository(migratedDb.chatbotDao())
        val convId = chatRepo.createConversation("Teste migração")
        chatRepo.saveMessage(
            conversationId = convId,
            message = com.example.data.ai.ChatbotMessage("m1", com.example.data.ai.ChatbotRole.USER, "Oi"),
            updateTitleIfFirstUserTurn = true
        )
        assertEquals(1, chatRepo.loadMessages(convId).size)
        assertFalse(chatRepo.observeConversations().first().first().isPinned)
        chatRepo.setConversationPinned(convId, true)
        assertTrue(chatRepo.observeConversations().first().first().isPinned)

        val channelRepo = com.example.data.local.ChannelRepository(migratedDb.channelDao())
        assertTrue(channelRepo.ensureStarterPostsIfEmpty("en-US"))
        assertTrue(channelRepo.getPostsOnce("en-US").isNotEmpty())

        val learnRepo = com.example.data.learn.LearnFeedRepository(migratedDb.learnFeedDao())
        val starterLearn = com.example.data.learn.LearnOfflineFallbackCatalog.buildStarterEdition(
            nativeLanguage = "pt-BR",
            targetLanguage = "en-US",
            level = com.example.data.learn.LearnLevel.BEGINNER
        )
        assertTrue(learnRepo.insertEditionItems(starterLearn).isNotEmpty())
        assertTrue(learnRepo.hasAnyItems("pt-BR", "en-US"))

        migratedDb.close()
    }

    @Test
    fun `temporary unsaved translations expire after 24h while saved translations stay permanent until unstarring`() = runTest {
        val nowMs = 1_800_000_000_000L
        val hourMs = 60L * 60L * 1000L
        val dao = db.translationDao()

        val expiredUnsavedId = dao.insertTranslation(
            TranslationEntity(
                originalText = "Frase expirada",
                translatedText = "Expired phrase",
                timestamp = nowMs - (25L * hourMs),
                isSaved = false
            )
        )
        val freshUnsavedId = dao.insertTranslation(
            TranslationEntity(
                originalText = "Frase recente",
                translatedText = "Recent phrase",
                timestamp = nowMs - (23L * hourMs),
                isSaved = false
            )
        )
        val oldSavedId = dao.insertTranslation(
            TranslationEntity(
                originalText = "Frase salva antiga",
                translatedText = "Old saved phrase",
                timestamp = nowMs - (48L * hourMs),
                isSaved = true
            )
        )

        val fixedNowRepo = TranslationHistoryRepository(
            translationDao = dao,
            nowProvider = { nowMs }
        )

        fixedNowRepo.pruneExpiredTemporaryTranslations(nowMs)

        val allRemaining = fixedNowRepo.recentTranslations.first().map { it.databaseId }
        assertTrue("25h unsaved item must expire", expiredUnsavedId !in allRemaining)
        assertTrue("23h unsaved item must remain", freshUnsavedId in allRemaining)
        assertTrue("48h saved item must stay permanent", oldSavedId in allRemaining)

        val savedOnly = fixedNowRepo.savedTranslations.first().map { it.databaseId }
        assertEquals(listOf(oldSavedId), savedOnly)

        // Manually unstarring a >24h item expires it immediately from temporary history
        fixedNowRepo.toggleSaved(oldSavedId, false)
        val afterUnstar = fixedNowRepo.recentTranslations.first().map { it.databaseId }
        assertEquals(listOf(freshUnsavedId), afterUnstar)
    }
}
