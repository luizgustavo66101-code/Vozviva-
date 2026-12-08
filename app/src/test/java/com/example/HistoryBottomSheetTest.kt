package com.example

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import com.example.data.dictionary.DictionaryPhraseItem
import com.example.data.dictionary.PhraseCategory
import com.example.data.model.TranslationItem
import com.example.ui.PronunciationStatus
import com.example.ui.components.BottomFadingEdgeVisibleKey
import com.example.ui.components.HistoryBottomSheet
import com.example.ui.components.HistoryCardScrollableKey
import com.example.ui.components.HistoryGlassActiveKey
import com.example.ui.components.HistoryItemAlphaKey
import com.example.ui.components.HistoryItemTranslationYKey
import com.example.ui.components.HistoryVisualTokens
import com.example.ui.components.TopFadingEdgeVisibleKey
import com.example.ui.theme.VozVivaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class HistoryBottomSheetTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `chunk cards display translation first, original with flag, and full pronunciation below`() {
        val fullPronunciation = "ai ém rír on vei-kei-shon fór tu uíks énd uód laík tu it sâm-fim"
        val items = listOf(
            TranslationItem(
                databaseId = 1L,
                originalText = "Estou aqui de férias por duas semanas e gostaria de comer algo.",
                translatedText = "I am here on vacation for two weeks and would like to eat something.",
                pronunciation = fullPronunciation,
                sourceLanguage = "pt-BR",
                targetLanguage = "en-US",
                isSaved = true
            )
        )

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = items,
                    onDismiss = {},
                    onClearHistory = {}
                )
            }
        }

        val translatedNode = composeTestRule.onNodeWithText(
            "I am here on vacation for two weeks and would like to eat something."
        ).assertIsDisplayed()
        val originalNode = composeTestRule.onNodeWithText(
            "🇧🇷 Estou aqui de férias por duas semanas e gostaria de comer algo."
        ).assertIsDisplayed()
        val pronunciationNode = composeTestRule.onNodeWithText(fullPronunciation).assertIsDisplayed()

        val translatedBounds = translatedNode.getUnclippedBoundsInRoot()
        val originalBounds = originalNode.getUnclippedBoundsInRoot()
        val pronunciationBounds = pronunciationNode.getUnclippedBoundsInRoot()

        assertTrue(
            "Translation (${translatedBounds.top}) must appear above original (${originalBounds.top})",
            translatedBounds.top < originalBounds.top
        )
        assertTrue(
            "Original (${originalBounds.top}) must appear above pronunciation (${pronunciationBounds.top})",
            originalBounds.top < pronunciationBounds.top
        )
    }

    @Test
    fun `filter chips toggle between Todas and Salvas and show empty state when nothing saved`() {
        val unsavedItem = TranslationItem(
            databaseId = 10L,
            originalText = "Olá",
            translatedText = "Bonjour",
            pronunciation = "bon-júr",
            sourceLanguage = "pt-BR",
            targetLanguage = "fr-FR",
            isSaved = false
        )
        val savedItem = TranslationItem(
            databaseId = 11L,
            originalText = "Obrigado",
            translatedText = "Thank you",
            pronunciation = "thénk iú",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            isSaved = true
        )

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = listOf(unsavedItem, savedItem),
                    onDismiss = {},
                    onClearHistory = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("history_filter_all").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_filter_saved").assertIsDisplayed()
        composeTestRule.onNodeWithText("Bonjour").assertIsDisplayed()
        composeTestRule.onNodeWithText("Thank you").assertIsDisplayed()

        // Switch to Salvas filter -> only saved chunks visible
        composeTestRule.onNodeWithTag("history_filter_saved").performClick()
        composeTestRule.onNodeWithText("Thank you").assertIsDisplayed()
        composeTestRule.onNodeWithText("Bonjour").assertDoesNotExist()

        // Switch back to Todas
        composeTestRule.onNodeWithTag("history_filter_all").performClick()
        composeTestRule.onNodeWithText("Bonjour").assertIsDisplayed()
    }

    @Test
    fun `loading, error retry, and speak audio callbacks work per chunk item`() {
        var retriedId = -1L
        var spokenText = ""
        val items = listOf(
            TranslationItem(
                databaseId = 21L,
                originalText = "Bom dia",
                translatedText = "Ohayou gozaimasu",
                pronunciation = null,
                sourceLanguage = "pt-BR",
                targetLanguage = "ja"
            ),
            TranslationItem(
                databaseId = 22L,
                originalText = "Boa noite",
                translatedText = "Konbanwa",
                pronunciation = null,
                sourceLanguage = "pt-BR",
                targetLanguage = "ja"
            )
        )

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = items,
                    pronunciationStates = mapOf(
                        21L to PronunciationStatus.Loading,
                        22L to PronunciationStatus.Error("Sem conexão.")
                    ),
                    onDismiss = {},
                    onClearHistory = {},
                    onSpeakItem = { text, _ -> spokenText = text },
                    onRetryPronunciation = { retriedId = it.databaseId }
                )
            }
        }

        composeTestRule.onNodeWithTag("history_pronunciation_loading_21").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_retry_pronunciation_22").assertIsDisplayed().performClick()
        assertEquals(22L, retriedId)

        composeTestRule.onNodeWithTag("history_speak_21").assertIsDisplayed().performClick()
        assertEquals("Ohayou gozaimasu", spokenText)
    }

    @Test
    fun `offline fallback displays full local pronunciation and clickable AI refine actions`() {
        var refinedItemId = -1L
        var refineAllClicked = false
        val item = TranslationItem(
            databaseId = 31L,
            originalText = "Bom dia",
            translatedText = "Good morning",
            pronunciation = "gud mór-nin",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US"
        )

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = listOf(item),
                    pronunciationStates = mapOf(
                        31L to PronunciationStatus.OfflineFallback("Modo offline • Toque para refinar com IA")
                    ),
                    onDismiss = {},
                    onClearHistory = {},
                    onRetryPronunciation = { refinedItemId = it.databaseId },
                    onRetryAllPronunciations = { refineAllClicked = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("history_pronunciation_text_31").assertIsDisplayed()
        composeTestRule.onNodeWithText("gud mór-nin").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_refine_ai_31").assertIsDisplayed().performClick()
        assertEquals(31L, refinedItemId)

        composeTestRule.onNodeWithTag("history_retry_all_pronunciations").assertIsDisplayed().performClick()
        assertTrue(refineAllClicked)
    }

    @Test
    fun `search bar filters Todas and Salvas in real time ignoring accents`() {
        val item1 = TranslationItem(
            databaseId = 41L,
            originalText = "Estou de férias na praia",
            translatedText = "I am on vacation at the beach",
            pronunciation = "ai ém on vei-kei-shon",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            isSaved = true
        )
        val item2 = TranslationItem(
            databaseId = 42L,
            originalText = "Onde fica o hotel?",
            translatedText = "Where is the hotel?",
            pronunciation = "uér iz dâ rou-tél",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            isSaved = false
        )

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = listOf(item1, item2),
                    onDismiss = {},
                    onClearHistory = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("history_search_input").assertIsDisplayed().performTextInput("ferias")
        composeTestRule.onNodeWithText("I am on vacation at the beach").assertIsDisplayed()
        composeTestRule.onNodeWithText("Where is the hotel?").assertDoesNotExist()

        // Clear search restores all items
        composeTestRule.onNodeWithTag("history_search_clear").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Where is the hotel?").assertIsDisplayed()

        // Search with no matches shows empty search state
        composeTestRule.onNodeWithTag("history_search_input").performTextInput("zzzzinexistente")
        composeTestRule.onNodeWithTag("history_search_empty_state").assertIsDisplayed()
    }

    @Test
    fun `dictionary tab shows Top 20, category filters, search, speak and star-to-save copy actions`() {
        var savedPhraseId = ""
        var spokenText = ""
        val phrases = listOf(
            DictionaryPhraseItem(
                id = "p001",
                rank = 1,
                category = PhraseCategory.GREETINGS,
                sourceLanguage = "pt-BR",
                targetLanguage = "en-US",
                originalText = "Olá!",
                translatedText = "Hello!",
                pronunciation = "rê-lou!"
            ),
            DictionaryPhraseItem(
                id = "p055",
                rank = 55,
                category = PhraseCategory.RESTAURANT,
                sourceLanguage = "pt-BR",
                targetLanguage = "en-US",
                originalText = "Posso ver o cardápio?",
                translatedText = "Can I see the menu?",
                pronunciation = "kén ai sí dâ mé-niú?"
            )
        )

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = emptyList(),
                    dictionaryPhrases = phrases,
                    onDismiss = {},
                    onClearHistory = {},
                    onSpeakItem = { text, _ -> spokenText = text },
                    onToggleSaveDictionaryPhrase = { savedPhraseId = it.id }
                )
            }
        }

        // Dictionary tab accessible even when history is empty
        composeTestRule.onNodeWithTag("history_filter_dictionary").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Hello!").assertIsDisplayed()
        composeTestRule.onNodeWithText("Can I see the menu?").assertIsDisplayed()

        // Top 20 category filter shows only rank <= 20
        composeTestRule.onNodeWithTag("dictionary_cat_top20").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Hello!").assertIsDisplayed()
        composeTestRule.onNodeWithText("Can I see the menu?").assertDoesNotExist()

        // Switch back to all categories and filter by search
        composeTestRule.onNodeWithTag("dictionary_cat_all").performClick()
        composeTestRule.onNodeWithTag("history_search_input").performTextInput("cardapio")
        composeTestRule.onNodeWithText("Can I see the menu?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Hello!").assertDoesNotExist()

        // Star saves copy and speak button triggers TTS
        composeTestRule.onNodeWithTag("dictionary_save_p055").assertIsDisplayed().performClick()
        assertEquals("p055", savedPhraseId)

        composeTestRule.onNodeWithTag("dictionary_speak_p055").assertIsDisplayed().performClick()
        assertEquals("Can I see the menu?", spokenText)
    }

    @Test
    fun `plus button adds history card to dictionary, flips to check state, and allows deleting only user-added phrases in Dicionario`() {
        var addedToDictId = -1L
        var deletedCustomId = -1L
        val itemToAdd = TranslationItem(
            databaseId = 71L,
            originalText = "Onde fica o metrô?",
            translatedText = "Where is the subway?",
            pronunciation = "uér iz dâ sâb-uei?",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            isSaved = true
        )
        val alreadyAddedItem = TranslationItem(
            databaseId = 72L,
            originalText = "Quanto custa?",
            translatedText = "How much is it?",
            pronunciation = "rau mâtch iz it?",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            isSaved = false
        )
        val customDictPhrase = DictionaryPhraseItem(
            id = "custom_5",
            rank = 0,
            category = PhraseCategory.DAILY,
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            originalText = "Quanto custa?",
            translatedText = "How much is it?",
            pronunciation = "rau mâtch iz it?",
            isUserAdded = true,
            customDatabaseId = 5L
        )
        val builtInPhrase = DictionaryPhraseItem(
            id = "p001",
            rank = 1,
            category = PhraseCategory.GREETINGS,
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            originalText = "Olá!",
            translatedText = "Hello!",
            pronunciation = "rê-lou!"
        )

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = listOf(itemToAdd, alreadyAddedItem),
                    dictionaryPhrases = listOf(builtInPhrase, customDictPhrase),
                    dictionaryPhraseSignatures = setOf(
                        com.example.data.dictionary.dictionaryPairSignature("Quanto custa?", "How much is it?")
                    ),
                    onDismiss = {},
                    onClearHistory = {},
                    onAddToDictionary = { addedToDictId = it.databaseId },
                    onDeleteCustomDictionaryPhrase = { deletedCustomId = it }
                )
            }
        }

        // + button visible in Todas and triggers callback for non-added item
        composeTestRule.onNodeWithTag("history_add_dict_71").assertIsDisplayed().performClick()
        assertEquals(71L, addedToDictId)

        // Checkmark accessibility description is present for already-added item and + exists in Salvas tab too
        composeTestRule.onNodeWithTag("history_add_dict_72").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_filter_saved").performClick()
        composeTestRule.onNodeWithTag("history_add_dict_71").assertIsDisplayed()

        // Switch to Dicionário: user-added shows badge + Adicionadas filter chip + delete button, built-in has no delete
        composeTestRule.onNodeWithTag("history_filter_dictionary").performClick()
        composeTestRule.onNodeWithTag("dictionary_cat_user_added").assertIsDisplayed()
        composeTestRule.onNodeWithText("📌 Adicionada").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dictionary_delete_p001").assertDoesNotExist()
        composeTestRule.onNodeWithTag("dictionary_delete_custom_5").assertIsDisplayed().performClick()
        assertEquals(5L, deletedCustomId)
    }

    @Test
    fun `simplified header displays short title without helper subtitle and clears history via icon-only button`() {
        var cleared = false
        val item = TranslationItem(
            databaseId = 81L,
            originalText = "Bom dia",
            translatedText = "Good morning",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US"
        )

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = listOf(item),
                    onDismiss = {},
                    onClearHistory = { cleared = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("history_header").assertIsDisplayed()
        composeTestRule.onNodeWithText("Traduções").assertIsDisplayed()
        composeTestRule.onNodeWithText("Histórico de Traduções").assertDoesNotExist()
        composeTestRule.onNodeWithText("Chunks de estudo • Salvas permanecem fixas").assertDoesNotExist()
        composeTestRule.onNodeWithText("Limpar Histórico").assertDoesNotExist()

        composeTestRule.onNodeWithTag("history_clear_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Limpar Histórico Local").assertIsDisplayed()
        composeTestRule.onNodeWithText("Apagar Tudo").performClick()
        assertTrue(cleared)
    }

    @Test
    fun `saved card omits redundant Salva badge and preserves star button as sole save toggle`() {
        var toggledId = -1L
        var toggledState = true
        val savedItem = TranslationItem(
            databaseId = 91L,
            originalText = "Com licença",
            translatedText = "Excuse me",
            pronunciation = "eks-kiúz mi",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            isSaved = true
        )

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = listOf(savedItem),
                    onDismiss = {},
                    onClearHistory = {},
                    onToggleSave = { id, next ->
                        toggledId = id
                        toggledState = next
                    }
                )
            }
        }

        composeTestRule.onNodeWithText("★ Salva").assertDoesNotExist()
        composeTestRule.onNodeWithTag("history_save_91").assertIsDisplayed().performClick()
        assertEquals(91L, toggledId)
        assertEquals(false, toggledState)
        composeTestRule.onNodeWithTag("history_add_dict_91").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_copy_91").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_delete_91").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_speak_91").assertIsDisplayed()
    }

    @Test
    fun `card top row aligns language pair, timestamp, and all four action controls in balanced order without overlap`() {
        val item = TranslationItem(
            databaseId = 105L,
            originalText = "Quanto custa o ingresso?",
            translatedText = "How much is the ticket?",
            pronunciation = "rau mâtch iz dâ tí-ket?",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            isSaved = false
        )

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = listOf(item),
                    onDismiss = {},
                    onClearHistory = {}
                )
            }
        }

        val pairBounds = composeTestRule.onNodeWithText("🇧🇷 PT → 🇺🇸 EN")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val saveBounds = composeTestRule.onNodeWithTag("history_save_105")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val addBounds = composeTestRule.onNodeWithTag("history_add_dict_105")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val copyBounds = composeTestRule.onNodeWithTag("history_copy_105")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val deleteBounds = composeTestRule.onNodeWithTag("history_delete_105")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        assertTrue("Language badge must stay cleanly to the left of actions", pairBounds.right < saveBounds.left)
        assertTrue("Save icon must sit left of Add icon", saveBounds.right <= addBounds.left)
        assertTrue("Add icon must sit left of Copy icon", addBounds.right < copyBounds.left)
        assertTrue("Copy icon must sit left of Delete icon", copyBounds.right <= deleteBounds.left)
    }

    @Test
    fun `Todas expires items after 24h while Salvas keeps starred items permanently and Dicionario stays intact`() {
        val fixedNowMs = 1_800_000_000_000L
        val hourMs = 60L * 60L * 1000L

        val recentUnsaved = TranslationItem(
            databaseId = 201L,
            originalText = "Oi",
            translatedText = "Recent temporary",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            timestamp = fixedNowMs - (2L * hourMs),
            isSaved = false
        )
        val recentSaved = TranslationItem(
            databaseId = 202L,
            originalText = "Tudo bem?",
            translatedText = "Recent saved",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            timestamp = fixedNowMs - hourMs,
            isSaved = true
        )
        val expiredUnsaved = TranslationItem(
            databaseId = 203L,
            originalText = "Ontem",
            translatedText = "Expired temporary",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            timestamp = fixedNowMs - (25L * hourMs),
            isSaved = false
        )
        val oldPermanentSaved = TranslationItem(
            databaseId = 204L,
            originalText = "Semana passada",
            translatedText = "Permanent saved",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            timestamp = fixedNowMs - (48L * hourMs),
            isSaved = true
        )
        val dictPhrase = DictionaryPhraseItem(
            id = "p001",
            rank = 1,
            category = PhraseCategory.GREETINGS,
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            originalText = "Olá!",
            translatedText = "Hello!",
            pronunciation = "rê-lou!"
        )

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = listOf(recentUnsaved, recentSaved, expiredUnsaved, oldPermanentSaved),
                    dictionaryPhrases = listOf(dictPhrase),
                    onDismiss = {},
                    onClearHistory = {},
                    currentTimeProvider = { fixedNowMs }
                )
            }
        }

        // Todas shows only active items within 24h (recentUnsaved + recentSaved)
        composeTestRule.onNodeWithText("Todas (2)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Salvas (2)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Recent temporary").assertIsDisplayed()
        composeTestRule.onNodeWithText("Recent saved").assertIsDisplayed()
        composeTestRule.onNodeWithText("Expired temporary").assertDoesNotExist()
        composeTestRule.onNodeWithText("Permanent saved").assertDoesNotExist()

        // Salvas preserves all starred items permanently regardless of 24h expiration
        composeTestRule.onNodeWithTag("history_filter_saved").performClick()
        composeTestRule.onNodeWithText("Recent saved").assertIsDisplayed()
        composeTestRule.onNodeWithText("Permanent saved").assertIsDisplayed()
        composeTestRule.onNodeWithText("Recent temporary").assertDoesNotExist()
        composeTestRule.onNodeWithText("Expired temporary").assertDoesNotExist()

        // Dicionário continues working independently
        composeTestRule.onNodeWithTag("history_filter_dictionary").performClick()
        composeTestRule.onNodeWithText("Hello!").assertIsDisplayed()
    }

    @Test
    fun `Todas shows temporary empty state when only older-than-24h saved items remain`() {
        val fixedNowMs = 1_800_000_000_000L
        val hourMs = 60L * 60L * 1000L

        val oldPermanentSaved = TranslationItem(
            databaseId = 301L,
            originalText = "Guardada há dias",
            translatedText = "Saved days ago",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            timestamp = fixedNowMs - (72L * hourMs),
            isSaved = true
        )

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = listOf(oldPermanentSaved),
                    onDismiss = {},
                    onClearHistory = {},
                    currentTimeProvider = { fixedNowMs }
                )
            }
        }

        composeTestRule.onNodeWithText("Todas (0)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Salvas (1)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_temporary_empty_state").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_saved_empty_state").assertDoesNotExist()

        composeTestRule.onNodeWithTag("history_filter_saved").performClick()
        composeTestRule.onNodeWithText("Saved days ago").assertIsDisplayed()
    }

    @Test
    fun `vertical fading edges activate dynamically on overflow scroll across Todas, Salvas, and Dicionario without blocking clicks`() {
        var spokenText = ""
        val manyHistoryItems = (1..12).map { index ->
            TranslationItem(
                databaseId = 400L + index,
                originalText = "Frase original numero $index para teste de rolagem",
                translatedText = "Translated phrase number $index for scrolling",
                pronunciation = "pronun-cia-$index",
                sourceLanguage = "pt-BR",
                targetLanguage = "en-US",
                isSaved = true
            )
        }
        val manyDictionaryPhrases = (1..12).map { index ->
            DictionaryPhraseItem(
                id = "dict_$index",
                rank = index,
                category = PhraseCategory.GREETINGS,
                sourceLanguage = "pt-BR",
                targetLanguage = "en-US",
                originalText = "Dicionario frase $index",
                translatedText = "Dictionary phrase $index",
                pronunciation = "dik-$index"
            )
        }

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = manyHistoryItems,
                    dictionaryPhrases = manyDictionaryPhrases,
                    onDismiss = {},
                    onClearHistory = {},
                    onSpeakItem = { text, _ -> spokenText = text }
                )
            }
        }

        // Todas starts at top: no top fade, bottom fade active due to overflow
        composeTestRule.onNodeWithTag("history_lazy_list")
            .assert(SemanticsMatcher.expectValue(TopFadingEdgeVisibleKey, false))
            .assert(SemanticsMatcher.expectValue(BottomFadingEdgeVisibleKey, true))

        // Scroll mid-list: both top and bottom fades active
        composeTestRule.onNodeWithTag("history_lazy_list").performScrollToIndex(5)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_lazy_list")
            .assert(SemanticsMatcher.expectValue(TopFadingEdgeVisibleKey, true))
            .assert(SemanticsMatcher.expectValue(BottomFadingEdgeVisibleKey, true))

        // Scroll to bottom: top fade active, bottom fade disappears cleanly
        composeTestRule.onNodeWithTag("history_lazy_list").performScrollToIndex(11)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_lazy_list")
            .assert(SemanticsMatcher.expectValue(TopFadingEdgeVisibleKey, true))
            .assert(SemanticsMatcher.expectValue(BottomFadingEdgeVisibleKey, false))

        // Interactions inside scrolled cards continue working
        composeTestRule.onNodeWithTag("history_speak_412").performClick()
        assertEquals("Translated phrase number 12 for scrolling", spokenText)

        // Salvas tab keeps independent scroll state (starts fresh at top)
        composeTestRule.onNodeWithTag("history_filter_saved").performClick()
        composeTestRule.onNodeWithTag("history_lazy_list")
            .assert(SemanticsMatcher.expectValue(TopFadingEdgeVisibleKey, false))
            .assert(SemanticsMatcher.expectValue(BottomFadingEdgeVisibleKey, true))
        composeTestRule.onNodeWithTag("history_lazy_list").performScrollToIndex(6)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_lazy_list")
            .assert(SemanticsMatcher.expectValue(TopFadingEdgeVisibleKey, true))

        // Dicionário tab also applies scroll-aware fading edges and preserves clicks
        composeTestRule.onNodeWithTag("history_filter_dictionary").performClick()
        composeTestRule.onNodeWithTag("dictionary_lazy_list")
            .assert(SemanticsMatcher.expectValue(TopFadingEdgeVisibleKey, false))
            .assert(SemanticsMatcher.expectValue(BottomFadingEdgeVisibleKey, true))
        composeTestRule.onNodeWithTag("dictionary_lazy_list").performScrollToIndex(11)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dictionary_lazy_list")
            .assert(SemanticsMatcher.expectValue(TopFadingEdgeVisibleKey, true))
            .assert(SemanticsMatcher.expectValue(BottomFadingEdgeVisibleKey, false))
        composeTestRule.onNodeWithTag("dictionary_speak_dict_12").performClick()
        assertEquals("Dictionary phrase 12", spokenText)
    }

    @Test
    fun `short non-scrollable list shows neither top nor bottom fading edge`() {
        val singleItem = listOf(
            TranslationItem(
                databaseId = 501L,
                originalText = "Curta",
                translatedText = "Short item",
                pronunciation = "short",
                sourceLanguage = "pt-BR",
                targetLanguage = "en-US",
                isSaved = false
            )
        )

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = singleItem,
                    onDismiss = {},
                    onClearHistory = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("history_lazy_list")
            .assert(SemanticsMatcher.expectValue(TopFadingEdgeVisibleKey, false))
            .assert(SemanticsMatcher.expectValue(BottomFadingEdgeVisibleKey, false))
    }

    @Test
    fun `history Glass visual base defaults to off, preserves standard theme, and supports full smoked-glass rendering with edge fade intact`() {
        val standard = HistoryVisualTokens.forStyle(useGlass = false)
        val glass = HistoryVisualTokens.forStyle(useGlass = true)
        assertFalse(standard.isGlass)
        assertNull(standard.sheetOverlayBrush)
        assertNull(standard.cardSheenBrush)
        assertEquals(0f, standard.cardShadowElevation.value, 0.01f)

        assertTrue(glass.isGlass)
        assertNotNull(glass.sheetOverlayBrush)
        assertNotNull(glass.cardSheenBrush)
        assertTrue(glass.sheetContainerColor.alpha < 1f)
        assertTrue(glass.cardContainerDefault.alpha < 1f)
        assertTrue(glass.cardShadowElevation.value > 0f)

        var spokenText = ""
        val items = (1..10).map { index ->
            TranslationItem(
                databaseId = 600L + index,
                originalText = "Frase glass $index",
                translatedText = "Glass phrase $index",
                pronunciation = "glés-$index",
                sourceLanguage = "pt-BR",
                targetLanguage = "en-US",
                isSaved = index % 2 == 0
            )
        }
        val dictPhrase = DictionaryPhraseItem(
            id = "g001",
            rank = 1,
            category = PhraseCategory.GREETINGS,
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            originalText = "Olá!",
            translatedText = "Hello!",
            pronunciation = "rê-lou!"
        )

        // Default call keeps Glass disabled
        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = items,
                    dictionaryPhrases = listOf(dictPhrase),
                    onDismiss = {},
                    onClearHistory = {},
                    onSpeakItem = { text, _ -> spokenText = text },
                    useGlass = true
                )
            }
        }

        composeTestRule.onNodeWithTag("history_bottom_sheet")
            .assert(SemanticsMatcher.expectValue(HistoryGlassActiveKey, true))
        composeTestRule.onNodeWithText("Traduções").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_lazy_list")
            .assert(SemanticsMatcher.expectValue(BottomFadingEdgeVisibleKey, true))

        composeTestRule.onNodeWithTag("history_speak_601").performClick()
        assertEquals("Glass phrase 1", spokenText)

        composeTestRule.onNodeWithTag("history_filter_saved").performClick()
        composeTestRule.onNodeWithText("Glass phrase 2").assertIsDisplayed()

        composeTestRule.onNodeWithTag("history_filter_dictionary").performClick()
        composeTestRule.onNodeWithText("Hello!").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dictionary_speak_g001").performClick()
        assertEquals("Hello!", spokenText)
    }

    @Test
    fun `HistoryBottomSheet defaults to standard non-Glass appearance`() {
        val item = TranslationItem(
            databaseId = 701L,
            originalText = "Padrão",
            translatedText = "Standard",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US"
        )

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = listOf(item),
                    onDismiss = {},
                    onClearHistory = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("history_bottom_sheet")
            .assert(SemanticsMatcher.expectValue(HistoryGlassActiveKey, false))
    }

    @Test
    fun `newly added history item animates with slide and fade-in while existing items remain settled`() {
        val now = System.currentTimeMillis()
        val initialItem = TranslationItem(
            databaseId = 801L,
            originalText = "Frase existente",
            translatedText = "Existing phrase",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            timestamp = now - 5_000L
        )
        val historyState = mutableStateOf(listOf(initialItem))

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = historyState.value,
                    onDismiss = {},
                    onClearHistory = {},
                    currentTimeProvider = { now }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Existing baseline item must already be fully settled at alpha = 1f, translationY = 0f
        composeTestRule.onNodeWithTag("history_animated_entry_801")
            .assert(SemanticsMatcher.expectValue(HistoryItemAlphaKey, 1f))
            .assert(SemanticsMatcher.expectValue(HistoryItemTranslationYKey, 0f))

        // Pause clock to inspect the initial frame of a newly inserted item
        composeTestRule.mainClock.autoAdvance = false
        val newItem = TranslationItem(
            databaseId = 802L,
            originalText = "Frase recém adicionada",
            translatedText = "Newly added phrase",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            timestamp = now
        )
        composeTestRule.runOnUiThread {
            historyState.value = listOf(newItem, initialItem)
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()

        val newEntryNode = composeTestRule.onNodeWithTag("history_animated_entry_802").fetchSemanticsNode()
        val startAlpha = newEntryNode.config[HistoryItemAlphaKey]
        val startTranslationY = newEntryNode.config[HistoryItemTranslationYKey]
        assertTrue("New item should start faded out (< 1f), was $startAlpha", startAlpha < 1f)
        assertTrue("New item should start slightly offset upward (< 0f), was $startTranslationY", startTranslationY < 0f)

        // Existing item should not flash/fade out
        composeTestRule.onNodeWithTag("history_animated_entry_801")
            .assert(SemanticsMatcher.expectValue(HistoryItemAlphaKey, 1f))

        // Advance past entrance duration and spring settle
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.mainClock.advanceTimeBy(450L)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("history_animated_entry_802")
            .assert(SemanticsMatcher.expectValue(HistoryItemAlphaKey, 1f))
            .assert(SemanticsMatcher.expectValue(HistoryItemTranslationYKey, 0f))
        composeTestRule.onNodeWithText("Newly added phrase").assertIsDisplayed()
    }

    @Test
    fun `horizontal swipe navigates between Todas, Salvas, and Dicionario while keeping tabs visible`() {
        val now = System.currentTimeMillis()
        val tempItem = TranslationItem(
            databaseId = 901L,
            originalText = "Bom dia",
            translatedText = "Good morning",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            timestamp = now,
            isSaved = false
        )
        val savedItem = TranslationItem(
            databaseId = 902L,
            originalText = "Com licença",
            translatedText = "Excuse me",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US",
            timestamp = now - 1000L,
            isSaved = true
        )
        val dictPhrase = DictionaryPhraseItem(
            id = "dict_swipe_1",
            category = PhraseCategory.GREETINGS,
            rank = 1,
            originalText = "Onde fica o metrô?",
            translatedText = "Where is the subway?",
            pronunciation = "uér iz dâ sâb-uei",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US"
        )
        var dictionaryOpenedCount = 0

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = listOf(tempItem, savedItem),
                    dictionaryPhrases = listOf(dictPhrase),
                    onDismiss = {},
                    onClearHistory = {},
                    onOpenDictionaryTab = { dictionaryOpenedCount++ },
                    currentTimeProvider = { now }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Initial tab is Todas
        composeTestRule.onNodeWithTag("history_filter_all").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_filter_saved").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_filter_dictionary").assertIsDisplayed()
        composeTestRule.onNodeWithText("Good morning").assertIsDisplayed()

        // Swipe left -> Salvas
        composeTestRule.onNodeWithTag("history_tab_pager").performTouchInput {
            swipeLeft()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Excuse me").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_filter_saved").assertIsSelected()

        // Swipe left -> Dicionário (also triggers onOpenDictionaryTab)
        composeTestRule.onNodeWithTag("history_tab_pager").performTouchInput {
            swipeLeft()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Where is the subway?").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_filter_dictionary").assertIsSelected()
        assertTrue("onOpenDictionaryTab should be triggered on swipe to Dicionario", dictionaryOpenedCount >= 1)

        // Swipe right -> back to Salvas
        composeTestRule.onNodeWithTag("history_tab_pager").performTouchInput {
            swipeRight()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_filter_saved").assertIsSelected()
        composeTestRule.onNodeWithText("Excuse me").assertIsDisplayed()

        // Swipe right -> back to Todas
        composeTestRule.onNodeWithTag("history_tab_pager").performTouchInput {
            swipeRight()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_filter_all").assertIsSelected()
        composeTestRule.onNodeWithText("Good morning").assertIsDisplayed()
    }

    @Test
    fun `dictionary category LazyRow scrolls horizontally first without switching tabs`() {
        val dictPhrase = DictionaryPhraseItem(
            id = "dict_scroll_1",
            category = PhraseCategory.GREETINGS,
            rank = 1,
            originalText = "Preciso de ajuda",
            translatedText = "I need help",
            pronunciation = "ai níd rélp",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US"
        )

        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = emptyList(),
                    dictionaryPhrases = listOf(dictPhrase),
                    onDismiss = {},
                    onClearHistory = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("history_filter_dictionary").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_filter_dictionary").assertIsSelected()

        // Swipe left on category LazyRow to reveal further categories -> stays on Dicionário tab
        composeTestRule.onNodeWithTag("dictionary_category_row").performTouchInput {
            swipeLeft()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_filter_dictionary").assertIsSelected()

        // Full right swipe inside category LazyRow is strictly absorbed by categories -> stays on Dicionário
        composeTestRule.onNodeWithTag("dictionary_category_row").performTouchInput {
            swipeRight()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_filter_dictionary").assertIsSelected()
        composeTestRule.onNodeWithText("I need help").assertIsDisplayed()

        // Swiping right on the dictionary list below switches back to Salvas cleanly
        composeTestRule.onNodeWithTag("dictionary_lazy_list").performTouchInput {
            swipeRight()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_filter_saved").assertIsSelected()
    }

    @Test
    fun `short history card keeps compact natural height while long translation caps card height and scrolls internally`() {
        val longParagraphTranslated = (1..14).joinToString("\n") { index ->
            "Sentence $index explaining a detailed travel itinerary through São Paulo."
        }
        val longParagraphOriginal = (1..10).joinToString("\n") { index ->
            "Frase original $index detalhando o roteiro completo da viagem pelo Brasil."
        }
        val shortItem = TranslationItem(
            databaseId = 701L,
            originalText = "Bom dia!",
            translatedText = "Good morning!",
            pronunciation = "gud mór-nin",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US"
        )
        val longItem = TranslationItem(
            databaseId = 702L,
            originalText = longParagraphOriginal,
            translatedText = longParagraphTranslated,
            pronunciation = "sén-têns uân... end of long pronunciation marker",
            sourceLanguage = "pt-BR",
            targetLanguage = "en-US"
        )

        var spokenText = ""
        composeTestRule.setContent {
            VozVivaTheme {
                HistoryBottomSheet(
                    history = listOf(shortItem, longItem),
                    onDismiss = {},
                    onClearHistory = {},
                    onSpeakItem = { text, _ -> spokenText = text }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Short card stays naturally sized without internal scroll
        val shortScrollNode = composeTestRule.onNodeWithTag("history_card_scroll_701")
        shortScrollNode.assert(SemanticsMatcher.expectValue(HistoryCardScrollableKey, false))
        val shortBounds = shortScrollNode.getUnclippedBoundsInRoot()
        val shortHeightDp = shortBounds.bottom.value - shortBounds.top.value
        assertTrue("Short card text height ($shortHeightDp dp) should stay compact", shortHeightDp < 150f)

        // Long card caps text area height (<= 210dp) and enables internal vertical scroll
        val longScrollNode = composeTestRule.onNodeWithTag("history_card_scroll_702")
        longScrollNode.assert(SemanticsMatcher.expectValue(HistoryCardScrollableKey, true))
        val longBounds = longScrollNode.getUnclippedBoundsInRoot()
        val longHeightDp = longBounds.bottom.value - longBounds.top.value
        assertTrue(
            "Long card text area ($longHeightDp dp) must be capped near 210dp without blowing up card height",
            longHeightDp in 195f..212f
        )

        // Top bar and speaker CTA remain visible and clickable on the capped long card
        composeTestRule.onNodeWithTag("history_card_top_bar_702").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_speak_702").assertIsDisplayed().performClick()
        assertEquals(longParagraphTranslated, spokenText)

        // Internal vertical swipe reveals pronunciation at the end of the long card
        longScrollNode.performTouchInput {
            swipeUp()
            swipeUp()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_pronunciation_text_702").assertIsDisplayed()
    }
}
