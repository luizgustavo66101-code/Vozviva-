package com.example

import android.content.Context
import androidx.compose.ui.text.LinkAnnotation
import androidx.test.core.app.ApplicationProvider
import com.example.data.ApiKeyManager
import com.example.data.ExternalUrlValidator
import com.example.ui.components.ChatbotMarkdownFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityHardeningTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("vozviva_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun `external url validator allows well-formed https urls and rejects insecure schemes`() {
        assertEquals(
            "https://commons.wikimedia.org/wiki/File:Example.jpg",
            ExternalUrlValidator.parseSafeHttpsUrl("  https://commons.wikimedia.org/wiki/File:Example.jpg  ")
        )
        assertEquals(
            "https://example.org/watch?v=123",
            ExternalUrlValidator.parseSafeHttpsUrl("HTTPS://example.org/watch?v=123")
        )

        val rejectedUrls = listOf(
            null,
            "",
            "   ",
            "http://example.com/insecure",
            "HTTP://example.com/insecure",
            "javascript:alert(1)",
            "file:///data/local/tmp/secret",
            "content://com.example.provider/1",
            "intent://scan/#Intent;scheme=zxing;end",
            "https:///missing-host",
            "https://trusted.com@evil.example/login",
            "https://example.com/has space",
            "https://example.com/\ninjected"
        )
        rejectedUrls.forEach { candidate ->
            assertNull("Expected unsafe URL to be rejected: $candidate", ExternalUrlValidator.parseSafeHttpsUrl(candidate))
            assertFalse(ExternalUrlValidator.isSafeHttpsUrl(candidate))
        }
    }

    @Test
    fun `markdown formatter blocks http and non-https links while keeping https links`() {
        val raw = """
            Confira [Wiki Segura](https://pt.wikipedia.org/wiki/Idioma),
            [Site HTTP](http://example.com/plain),
            [Script](javascript:alert(1)) e
            [Intent](intent://open/#Intent;end).
        """.trimIndent()

        val annotated = ChatbotMarkdownFormatter.parseToAnnotatedString(raw)
        val links = annotated.getLinkAnnotations(0, annotated.length)

        assertEquals(1, links.size)
        val url = (links.first().item as LinkAnnotation.Url).url
        assertEquals("https://pt.wikipedia.org/wiki/Idioma", url)
        assertTrue(annotated.text.contains("Site HTTP"))
        assertTrue(annotated.text.contains("Script"))
        assertTrue(annotated.text.contains("Intent"))

        val stripped = ChatbotMarkdownFormatter.stripMarkdownForClipboard(raw)
        assertTrue(stripped.contains("Wiki Segura (https://pt.wikipedia.org/wiki/Idioma)"))
        assertFalse(stripped.contains("http://example.com"))
        assertFalse(stripped.contains("javascript:"))
        assertFalse(stripped.contains("intent://"))
    }

    @Test
    fun `api key manager stores encrypted payload in shared preferences and decrypts across instances`() {
        val secretKey = "AIzaSySecretUnitKey987654321"
        val writer = ApiKeyManager(context)
        writer.saveCustomApiKey(secretKey)

        val prefs = context.getSharedPreferences("vozviva_prefs", Context.MODE_PRIVATE)
        val rawStored = prefs.getString("custom_gemini_api_key", "") ?: ""

        assertTrue("Stored key must use encrypted v1 prefix", rawStored.startsWith("v1:"))
        assertFalse("Stored preference must never contain plaintext key", rawStored.contains(secretKey))

        val reader = ApiKeyManager(context)
        assertEquals(secretKey, reader.getApiKey())
        assertTrue(reader.hasValidApiKey())
    }

    @Test
    fun `api key manager migrates legacy plaintext key to encrypted storage on read`() {
        val legacyKey = "AIzaSyLegacyPlaintextKey55555"
        val prefs = context.getSharedPreferences("vozviva_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("custom_gemini_api_key", legacyKey).commit()

        val manager = ApiKeyManager(context)
        val loaded = manager.getApiKey()

        assertEquals(legacyKey, loaded)
        val migratedRaw = prefs.getString("custom_gemini_api_key", "") ?: ""
        assertTrue("Legacy key must be migrated in-place to v1 ciphertext", migratedRaw.startsWith("v1:"))
        assertFalse(migratedRaw.contains(legacyKey))
        assertEquals(legacyKey, ApiKeyManager(context).getApiKey())
    }

    @Test
    fun `api key manager rejects tampered encrypted payload instead of returning raw ciphertext`() {
        val prefs = context.getSharedPreferences("vozviva_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("custom_gemini_api_key", "v1:notbase64:tampered").commit()

        val manager = ApiKeyManager(context)
        val resolved = manager.getApiKey()

        assertFalse(resolved.startsWith("v1:"))
        assertFalse(resolved.contains("tampered"))
        assertNotNull(resolved)
    }
}
