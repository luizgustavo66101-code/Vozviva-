package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ApiKeyManager
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ApiKeyManagerTest {

    private lateinit var context: Context
    private lateinit var apiKeyManager: ApiKeyManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        apiKeyManager = ApiKeyManager(context)
        apiKeyManager.clearCustomApiKey()
    }

    @Test
    fun `save and retrieve custom api key`() {
        val testKey = "AIzaSyTest1234567890ABCDEF"
        apiKeyManager.saveCustomApiKey(testKey)

        assertTrue(apiKeyManager.hasValidApiKey())
        assertEquals(testKey, apiKeyManager.getApiKey())
    }

    @Test
    fun `clear custom api key removes it`() {
        apiKeyManager.saveCustomApiKey("AIzaSyTempKey")
        assertTrue(apiKeyManager.hasValidApiKey())

        apiKeyManager.clearCustomApiKey()
        if (apiKeyManager.isConfiguredViaBuildConfig()) {
            assertEquals(BuildConfig.GEMINI_API_KEY.trim(), apiKeyManager.getApiKey())
            assertTrue(apiKeyManager.hasValidApiKey())
        } else {
            assertEquals("", apiKeyManager.getApiKey())
            assertFalse(apiKeyManager.hasValidApiKey())
        }
    }

    @Test
    fun `getMaskedKey masks correctly`() {
        val testKey = "AIzaSy1234567890ABC"
        apiKeyManager.saveCustomApiKey(testKey)

        val masked = apiKeyManager.getMaskedKey()
        assertTrue(masked.startsWith("AIza"))
        assertTrue(masked.endsWith("0ABC"))
        assertTrue(masked.contains("••••••••"))
    }
}
