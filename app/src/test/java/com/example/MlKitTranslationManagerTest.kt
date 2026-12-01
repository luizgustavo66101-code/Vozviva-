package com.example

import com.example.data.mlkit.MlKitTranslationManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MlKitTranslationManagerTest {

    @Test
    fun `normalizeLanguageCode extracts lowercase base language`() {
        assertEquals("pt", MlKitTranslationManager.normalizeLanguageCode("pt-BR"))
        assertEquals("en", MlKitTranslationManager.normalizeLanguageCode(" EN-us "))
        assertEquals("ja", MlKitTranslationManager.normalizeLanguageCode("ja"))
    }

    @Test
    fun `translate returns fast paths for blank text or same base language without native init`() = runTest {
        val manager = MlKitTranslationManager()

        val blankResult = manager.translate("   ", "pt-BR", "en-US")
        assertTrue(blankResult.isSuccess)
        assertEquals("", blankResult.getOrNull())

        val sameLangResult = manager.translate("Bom dia!", "pt-BR", "pt")
        assertTrue(sameLangResult.isSuccess)
        assertEquals("Bom dia!", sameLangResult.getOrNull())

        val samePrepareResult = manager.prepareModel("en-US", "en-GB")
        assertTrue(samePrepareResult.isSuccess)

        manager.close()
    }
}
