package com.example

import com.example.data.dictionary.PhrasebookCatalog
import com.example.data.dictionary.PhrasebookRepository
import com.example.data.mlkit.MlKitTranslationManager
import com.example.data.model.TranslationItem
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhrasebookRepositoryTest {

    @Test
    fun `catalog contains 150 uniquely ranked phrases across all 6 built-in languages with Top 20 at top`() {
        val entries = PhrasebookCatalog.allEntries
        assertEquals(150, entries.size)
        assertEquals((1..150).toList(), entries.map { it.rank })
        assertEquals(20, entries.count { it.isTop20 })
        assertTrue(entries.take(20).all { it.isTop20 })
        assertTrue(entries.drop(20).none { it.isTop20 })

        val requiredLanguages = setOf("pt", "en", "es", "fr", "it", "de")
        entries.forEach { entry ->
            assertTrue(
                "Entry ${entry.id} must include all built-in languages",
                entry.translations.keys.containsAll(requiredLanguages)
            )
            requiredLanguages.forEach { lang ->
                assertTrue(
                    "Entry ${entry.id} translation for $lang must be non-blank",
                    !entry.translations[lang].isNullOrBlank()
                )
            }
        }
    }

    @Test
    fun `buildSnapshot adapts pair dynamically, includes offline phonetics, and syncs saved status`() {
        val repo = PhrasebookRepository(MlKitTranslationManager())
        val saved = listOf(
            TranslationItem(
                databaseId = 1L,
                originalText = "Hello!",
                translatedText = "Bonjour !",
                sourceLanguage = "en-US",
                targetLanguage = "fr-FR",
                isSaved = true
            )
        )

        val snapshot = repo.buildSnapshot(
            sourceLanguage = "en-US",
            targetLanguage = "fr-FR",
            savedHistoryItems = saved
        )

        assertEquals(150, snapshot.size)
        val first = snapshot.first()
        assertEquals(1, first.rank)
        assertTrue(first.isTop20)
        assertEquals("Hello!", first.originalText)
        assertEquals("Bonjour !", first.translatedText)
        assertTrue(first.pronunciation.isNotBlank())
        assertTrue("Matching saved item must mark dictionary phrase as saved", first.isSaved)
        assertFalse(snapshot[1].isSaved)
        assertFalse(first.isTranslatingOffline)
    }

    @Test
    fun `prepareTranslationsForPair translates non-built-in languages via ML Kit offline pipeline prioritizing Top 20`() = runTest {
        val subsetEntries = PhrasebookCatalog.allEntries.take(25)
        val repo = PhrasebookRepository(MlKitTranslationManager(), subsetEntries)
        val batchCallbacks = mutableListOf<Int>()
        val preparedPairs = mutableListOf<String>()

        repo.prepareModelFn = { src, tgt ->
            preparedPairs.add("$src->$tgt")
            Result.success(Unit)
        }
        repo.translateFn = { text, _, target ->
            Result.success("[$target] $text")
        }

        val initial = repo.buildSnapshot("pt-BR", "ja", emptyList())
        assertTrue(initial.first().isTranslatingOffline)

        val res = repo.prepareTranslationsForPair("pt-BR", "ja") {
            batchCallbacks.add(1)
        }
        assertTrue(res.isSuccess)
        assertEquals(listOf("en->ja"), preparedPairs)
        assertTrue("Batches should notify incrementally", batchCallbacks.size >= 2)

        val resolved = repo.buildSnapshot("pt-BR", "ja", emptyList())
        assertEquals("Olá!", resolved.first().originalText)
        assertEquals("[ja] Hello!", resolved.first().translatedText)
        assertTrue(resolved.first().pronunciation.isNotBlank())
        assertFalse(resolved.first().isTranslatingOffline)
    }

    @Test
    fun `buildSnapshot places user-added custom phrases strictly right after Top 20 and syncs saved status`() {
        val repo = PhrasebookRepository(MlKitTranslationManager())
        val customPhrase = com.example.data.dictionary.DictionaryPhraseItem(
            id = "custom_7",
            rank = 0,
            category = com.example.data.dictionary.PhraseCategory.DAILY,
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            originalText = "Minha frase personalizada",
            translatedText = "My custom phrase",
            pronunciation = "mai kâs-tâm freiz",
            isUserAdded = true,
            customDatabaseId = 7L
        )
        val savedCopy = TranslationItem(
            databaseId = 10L,
            originalText = "Minha frase personalizada",
            translatedText = "My custom phrase",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            isSaved = true
        )

        val snapshot = repo.buildSnapshot(
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            savedHistoryItems = listOf(savedCopy),
            customUserPhrases = listOf(customPhrase)
        )

        assertEquals(151, snapshot.size)
        assertTrue(snapshot.take(20).all { it.isTop20 && !it.isUserAdded })
        assertTrue(snapshot[20].isUserAdded)
        assertEquals("custom_7", snapshot[20].id)
        assertTrue("Saved status on user-added phrase should sync with Salvas", snapshot[20].isSaved)
        assertEquals(21, snapshot[21].rank)
    }
}
