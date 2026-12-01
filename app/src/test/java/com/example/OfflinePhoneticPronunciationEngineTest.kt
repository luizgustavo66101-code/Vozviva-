package com.example

import com.example.data.ai.OfflinePhoneticPronunciationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflinePhoneticPronunciationEngineTest {

    @Test
    fun `generates readable Portuguese phonetics for common English travel phrases`() {
        val result = OfflinePhoneticPronunciationEngine.generate(
            translatedText = "I am here on vacation for two weeks.",
            targetLanguageCode = "en-US"
        )
        assertTrue(result.contains("ai"))
        assertTrue(result.contains("rír"))
        assertTrue(result.contains("vei-kei-shon"))
        assertTrue(result.contains("tu"))
        assertTrue(result.contains("uíks"))
    }

    @Test
    fun `handles unknown English words via digraph and suffix rules`() {
        val knightResult = OfflinePhoneticPronunciationEngine.generate("knight", "en")
        assertTrue("kn- and -ight rules should yield 'nait'", knightResult.contains("nait"))

        val stationResult = OfflinePhoneticPronunciationEngine.generate("information", "en-GB")
        assertTrue("-tion suffix should phoneticize to -shon", stationResult.contains("shon"))
    }

    @Test
    fun `generates phonetics for Spanish, French, Italian, and German`() {
        val spanish = OfflinePhoneticPronunciationEngine.generate("Muchas gracias por la mañana", "es-ES")
        assertTrue(spanish.contains("mutchas"))
        assertTrue(spanish.contains("manhana"))

        val french = OfflinePhoneticPronunciationEngine.generate("Bonjour beaucoup d'eau", "fr-FR")
        assertTrue(french.contains("ô"))

        val italian = OfflinePhoneticPronunciationEngine.generate("Ciao famiglia", "it-IT")
        assertTrue(italian.contains("tch"))
        assertTrue(italian.contains("lha") || italian.contains("lh"))

        val german = OfflinePhoneticPronunciationEngine.generate("Danke schön, sprechen Sie Deutsch?", "de-DE")
        assertTrue(german.contains("sh"))
        assertTrue(german.contains("ói"))
    }

    @Test
    fun `handles non-Latin Japanese and Cyrillic scripts offline`() {
        val japanese = OfflinePhoneticPronunciationEngine.generate("ありがとう", "ja")
        assertTrue(japanese.isNotBlank())
        assertFalse(japanese.contains('あ'))

        val russian = OfflinePhoneticPronunciationEngine.generate("привет", "ru")
        assertTrue(russian.isNotBlank())
        assertTrue(russian.contains("priviet") || russian.contains("privet"))
    }

    @Test
    fun `blank input returns empty string`() {
        assertEquals("", OfflinePhoneticPronunciationEngine.generate("   ", "en-US"))
    }
}
