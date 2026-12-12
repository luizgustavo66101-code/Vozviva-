package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.BuildConfig
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal interface LocalKeyProtector {
    fun encrypt(plaintext: String): String?
    fun decrypt(ciphertextPayload: String): String?
}

internal object AndroidKeyStoreKeyProtector : LocalKeyProtector {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "vozviva_local_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PAYLOAD_PREFIX = "v1:"
    private const val GCM_TAG_LENGTH_BITS = 128

    // Process-local software AES key used exclusively under Robolectric JVM tests
    // where the AndroidKeyStore security provider is unavailable.
    @Volatile
    private var robolectricFallbackKey: SecretKey? = null

    private fun isRobolectricRuntime(): Boolean =
        Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

    private fun getOrCreateKey(): SecretKey {
        if (isRobolectricRuntime()) {
            robolectricFallbackKey?.let { return it }
            synchronized(this) {
                robolectricFallbackKey?.let { return it }
                val keyGen = KeyGenerator.getInstance("AES")
                keyGen.init(256)
                val generated = keyGen.generateKey()
                robolectricFallbackKey = generated
                return generated
            }
        }

        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existingKey != null) return existingKey

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    override fun encrypt(plaintext: String): String? {
        return try {
            val secretKey = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val encryptedBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val cipherB64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
            "$PAYLOAD_PREFIX$ivB64:$cipherB64"
        } catch (_: Throwable) {
            null
        }
    }

    override fun decrypt(ciphertextPayload: String): String? {
        if (!ciphertextPayload.startsWith(PAYLOAD_PREFIX)) return null
        val parts = ciphertextPayload.removePrefix(PAYLOAD_PREFIX).split(':')
        if (parts.size != 2) return null

        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val encryptedBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val secretKey = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            val plainBytes = cipher.doFinal(encryptedBytes)
            String(plainBytes, Charsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }

    fun isEncryptedPayload(value: String): Boolean = value.startsWith(PAYLOAD_PREFIX)
}

class ApiKeyManager internal constructor(
    context: Context,
    private val keyProtector: LocalKeyProtector
) {

    constructor(context: Context) : this(context, AndroidKeyStoreKeyProtector)

    companion object {
        private const val PREFS_NAME = "vozviva_prefs"
        private const val KEY_GEMINI_API_KEY = "custom_gemini_api_key"
        private const val PLACEHOLDER_KEY = "MY_GEMINI_API_KEY"
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun sanitizeKey(raw: String?): String =
        raw?.filter { !it.isISOControl() }?.trim().orEmpty()

    fun getApiKey(): String {
        val stored = prefs.getString(KEY_GEMINI_API_KEY, "").orEmpty()
        if (stored.isNotBlank()) {
            val customKey = if (AndroidKeyStoreKeyProtector.isEncryptedPayload(stored)) {
                sanitizeKey(keyProtector.decrypt(stored))
            } else {
                // Transparently migrate legacy plaintext key into encrypted storage on first read
                val legacyPlain = sanitizeKey(stored)
                if (legacyPlain.isNotBlank()) {
                    val encrypted = keyProtector.encrypt(legacyPlain)
                    if (encrypted != null) {
                        prefs.edit().putString(KEY_GEMINI_API_KEY, encrypted).apply()
                    }
                }
                legacyPlain
            }
            if (customKey.isNotBlank()) {
                return customKey
            }
        }
        val buildKey = sanitizeKey(BuildConfig.GEMINI_API_KEY)
        if (buildKey.isNotBlank() && buildKey != PLACEHOLDER_KEY) {
            return buildKey
        }
        return ""
    }

    fun hasValidApiKey(): Boolean {
        return getApiKey().isNotBlank()
    }

    fun saveCustomApiKey(key: String) {
        val cleaned = sanitizeKey(key)
        if (cleaned.isNotEmpty()) {
            val encrypted = keyProtector.encrypt(cleaned) ?: return
            prefs.edit().putString(KEY_GEMINI_API_KEY, encrypted).apply()
        }
    }

    fun clearCustomApiKey() {
        prefs.edit().remove(KEY_GEMINI_API_KEY).apply()
    }

    fun isConfiguredViaBuildConfig(): Boolean {
        val buildKey = sanitizeKey(BuildConfig.GEMINI_API_KEY)
        return buildKey.isNotBlank() && buildKey != PLACEHOLDER_KEY
    }

    fun getMaskedKey(): String {
        val key = getApiKey()
        if (key.length <= 8) return if (key.isNotEmpty()) "••••••••" else ""
        return "${key.take(4)}••••••••${key.takeLast(4)}"
    }
}
