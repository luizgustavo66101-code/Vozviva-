package com.example.data.mlkit

import android.util.Log
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private suspend inline fun <T> runSuspendCatching(block: () -> T): Result<T> {
    return try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        Result.failure(t)
    }
}

class MlKitTranslationManager {

    companion object {
        private const val TAG = "MlKitTranslationManager"

        fun normalizeLanguageCode(code: String): String =
            code.substringBefore('-').lowercase().trim()
    }

    private val cachedTranslators = ConcurrentHashMap<String, Translator>()
    private val translatorMutexes = ConcurrentHashMap<String, Mutex>()
    private val readyModelKeys = ConcurrentHashMap.newKeySet<String>()
    private val locallyDownloadedLanguages = ConcurrentHashMap.newKeySet<String>()

    private fun mutexForPair(key: String): Mutex =
        translatorMutexes.computeIfAbsent(key) { Mutex() }

    private fun getModelManager(): RemoteModelManager? {
        return try {
            RemoteModelManager.getInstance()
        } catch (e: Throwable) {
            Log.w(TAG, "RemoteModelManager not available in this environment: ${e.message}")
            null
        }
    }

    private fun getOrCreateTranslator(sourceLang: String, targetLang: String): Translator? {
        val normSource = normalizeLanguageCode(sourceLang)
        val normTarget = normalizeLanguageCode(targetLang)
        val key = "$normSource->$normTarget"
        cachedTranslators[key]?.let { return it }

        return synchronized(cachedTranslators) {
            cachedTranslators[key]?.let { return@synchronized it }
            try {
                val options = TranslatorOptions.Builder()
                    .setSourceLanguage(normSource)
                    .setTargetLanguage(normTarget)
                    .build()
                val client = Translation.getClient(options)
                cachedTranslators[key] = client
                client
            } catch (e: Throwable) {
                Log.w(TAG, "Translation client not available in this environment: ${e.message}")
                null
            }
        }
    }

    /**
     * Retrieves the set of language codes whose translation models are currently downloaded.
     */
    suspend fun getDownloadedLanguages(): Result<Set<String>> = runSuspendCatching {
        val manager = getModelManager()
        if (manager == null) {
            return@runSuspendCatching locallyDownloadedLanguages.toSet()
        }

        suspendCancellableCoroutine { continuation ->
            manager.getDownloadedModels(TranslateRemoteModel::class.java)
                .addOnSuccessListener { models ->
                    val languageCodes = models.map { it.language }.toSet()
                    locallyDownloadedLanguages.retainAll(languageCodes)
                    locallyDownloadedLanguages.addAll(languageCodes)
                    if (continuation.isActive) {
                        continuation.resume(languageCodes)
                    }
                }
                .addOnFailureListener { exception ->
                    Log.e(TAG, "Failed to fetch downloaded models", exception)
                    if (continuation.isActive) {
                        continuation.resume(locallyDownloadedLanguages.toSet())
                    }
                }
        }
    }

    /**
     * Downloads an offline language model package explicitly.
     */
    suspend fun downloadLanguageModel(languageCode: String): Result<Unit> = runSuspendCatching {
        val norm = normalizeLanguageCode(languageCode)
        val manager = getModelManager()
            ?: throw IllegalStateException("Gerenciador de modelos ML Kit não disponível no dispositivo")

        val model = TranslateRemoteModel.Builder(norm).build()
        val conditions = DownloadConditions.Builder().build()
        suspendCancellableCoroutine { continuation ->
            manager.download(model, conditions)
                .addOnSuccessListener {
                    Log.d(TAG, "Successfully downloaded model for $norm ($languageCode)")
                    locallyDownloadedLanguages.add(norm)
                    if (continuation.isActive) {
                        continuation.resume(Unit)
                    }
                }
                .addOnFailureListener { exception ->
                    Log.e(TAG, "Failed to download model for $norm ($languageCode)", exception)
                    if (continuation.isActive) {
                        continuation.resumeWithException(exception)
                    }
                }
        }
    }

    /**
     * Deletes a downloaded offline language model package to free storage space.
     */
    suspend fun deleteLanguageModel(languageCode: String): Result<Unit> = runSuspendCatching {
        val norm = normalizeLanguageCode(languageCode)
        val manager = getModelManager()
            ?: throw IllegalStateException("Gerenciador de modelos ML Kit não disponível no dispositivo")

        val model = TranslateRemoteModel.Builder(norm).build()
        suspendCancellableCoroutine { continuation ->
            manager.deleteDownloadedModel(model)
                .addOnSuccessListener {
                    Log.d(TAG, "Successfully deleted model for $norm ($languageCode)")
                    locallyDownloadedLanguages.remove(norm)
                    readyModelKeys.removeIf { it.startsWith("$norm->") || it.endsWith("->$norm") }
                    closeTranslatorsForLanguage(norm)
                    if (continuation.isActive) {
                        continuation.resume(Unit)
                    }
                }
                .addOnFailureListener { exception ->
                    Log.e(TAG, "Failed to delete model for $norm ($languageCode)", exception)
                    if (continuation.isActive) {
                        continuation.resumeWithException(exception)
                    }
                }
        }
    }

    private fun closeTranslatorsForLanguage(normLang: String) {
        synchronized(cachedTranslators) {
            val matchingKeys = cachedTranslators.keys.filter {
                it.startsWith("$normLang->") || it.endsWith("->$normLang")
            }
            matchingKeys.forEach { key ->
                cachedTranslators.remove(key)?.let { translator ->
                    try {
                        translator.close()
                    } catch (e: Exception) {
                        Log.w(TAG, "Error closing translator for $key", e)
                    }
                }
            }
        }
    }

    fun isLanguageModelDownloaded(languageCode: String): Boolean {
        val norm = normalizeLanguageCode(languageCode)
        return locallyDownloadedLanguages.contains(norm)
    }

    /**
     * Ensures offline translation models for [sourceLang] and [targetLang] are downloaded via
     * [RemoteModelManager] without eagerly initializing the native TranslateJni engine (which
     * attempts `mlock()` on filter buffers and logs `varwidtharray.h: Unable to mlock filter data`
     * in unprivileged/emulator environments).
     */
    suspend fun prepareModel(sourceLang: String, targetLang: String): Result<Unit> = runSuspendCatching {
        val normSource = normalizeLanguageCode(sourceLang)
        val normTarget = normalizeLanguageCode(targetLang)
        if (normSource == normTarget) return@runSuspendCatching

        val key = "$normSource->$normTarget"
        if (readyModelKeys.contains(key)) {
            return@runSuspendCatching
        }

        val requiredLanguages = listOf(normSource, normTarget, "en")
            .filter { it.isNotBlank() }
            .distinct()

        if (locallyDownloadedLanguages.containsAll(requiredLanguages)) {
            readyModelKeys.add(key)
            return@runSuspendCatching
        }

        if (getModelManager() == null) {
            throw IllegalStateException("Gerenciador de modelos ML Kit não disponível no dispositivo")
        }

        val downloadedSet = getDownloadedLanguages().getOrElse { emptySet() }
        val missingLanguages = requiredLanguages.filter { !downloadedSet.contains(it) }
        for (lang in missingLanguages) {
            downloadLanguageModel(lang).getOrThrow()
        }

        locallyDownloadedLanguages.addAll(requiredLanguages)
        readyModelKeys.add(key)
    }

    /**
     * Translates given text from source language to target language.
     * Serializes native TranslateJni initialization per language pair to prevent concurrent
     * model-loading contention and reuses prepared models lazily on actual translation.
     */
    suspend fun translate(text: String, sourceLang: String, targetLang: String): Result<String> = runSuspendCatching {
        if (text.isBlank()) return@runSuspendCatching ""
        val normSource = normalizeLanguageCode(sourceLang)
        val normTarget = normalizeLanguageCode(targetLang)
        if (normSource == normTarget) return@runSuspendCatching text

        val key = "$normSource->$normTarget"
        mutexForPair(key).withLock {
            if (!readyModelKeys.contains(key)) {
                prepareModel(normSource, normTarget).getOrThrow()
            }

            val translator = getOrCreateTranslator(normSource, normTarget)
                ?: throw IllegalStateException("Cliente de tradução não inicializado")

            try {
                translateWithClient(translator, text)
            } catch (e: CancellationException) {
                throw e
            } catch (firstErr: Exception) {
                Log.w(TAG, "Direct translate failed for $key; verifying model readiness via downloadModelIfNeeded", firstErr)
                ensureTranslatorModelReady(translator, key)
                try {
                    translateWithClient(translator, text)
                } catch (e: CancellationException) {
                    throw e
                } catch (retryErr: Exception) {
                    Log.e(TAG, "Translation failed for $key (length=${text.length}), resetting ready state", retryErr)
                    readyModelKeys.remove(key)
                    throw retryErr
                }
            }
        }
    }

    private suspend fun ensureTranslatorModelReady(translator: Translator, key: String) {
        val conditions = DownloadConditions.Builder().build()
        suspendCancellableCoroutine { continuation ->
            translator.downloadModelIfNeeded(conditions)
                .addOnSuccessListener {
                    readyModelKeys.add(key)
                    if (continuation.isActive) {
                        continuation.resume(Unit)
                    }
                }
                .addOnFailureListener { exception ->
                    readyModelKeys.remove(key)
                    if (continuation.isActive) {
                        continuation.resumeWithException(exception)
                    }
                }
        }
    }

    private suspend fun translateWithClient(translator: Translator, text: String): String =
        suspendCancellableCoroutine { continuation ->
            translator.translate(text)
                .addOnSuccessListener { translatedText ->
                    if (continuation.isActive) {
                        continuation.resume(translatedText)
                    }
                }
                .addOnFailureListener { exception ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(exception)
                    }
                }
        }

    /**
     * Release all cached translators to prevent memory leaks.
     */
    fun close() {
        readyModelKeys.clear()
        synchronized(cachedTranslators) {
            cachedTranslators.values.forEach { translator ->
                try {
                    translator.close()
                } catch (e: Exception) {
                    Log.w(TAG, "Error closing translator", e)
                }
            }
            cachedTranslators.clear()
        }
        translatorMutexes.clear()
    }
}
