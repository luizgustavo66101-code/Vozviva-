package com.example.data.local

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException

private val Context.languagePreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "language_pair_prefs"
)

data class LanguagePreferencesSnapshot(
    val voiceSource: String? = null,
    val voiceTarget: String? = null,
    val voiceAnchor: String? = null,
    val voiceLastPartner: String? = null,
    val textSource: String? = null,
    val textTarget: String? = null,
    val textAnchor: String? = null,
    val textLastPartner: String? = null
)

class LanguagePreferences(context: Context) {

    private val appContext: Context = context.applicationContext ?: context

    private val dataStoreOrNull: DataStore<Preferences>? by lazy {
        try {
            appContext.languagePreferencesDataStore
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize DataStore for language preferences", t)
            null
        }
    }

    companion object {
        private const val TAG = "LanguagePreferences"
        val KEY_VOICE_SOURCE = stringPreferencesKey("voice_source")
        val KEY_VOICE_TARGET = stringPreferencesKey("voice_target")
        val KEY_VOICE_ANCHOR = stringPreferencesKey("voice_anchor")
        val KEY_VOICE_LAST_PARTNER = stringPreferencesKey("voice_last_partner")
        val KEY_TEXT_SOURCE = stringPreferencesKey("text_source")
        val KEY_TEXT_TARGET = stringPreferencesKey("text_target")
        val KEY_TEXT_ANCHOR = stringPreferencesKey("text_anchor")
        val KEY_TEXT_LAST_PARTNER = stringPreferencesKey("text_last_partner")
    }

    val languageSettings: Flow<LanguagePreferencesSnapshot> = flow {
        val store = dataStoreOrNull
        if (store == null) {
            emit(LanguagePreferencesSnapshot())
            return@flow
        }
        store.data
            .catch { exception ->
                if (exception is CancellationException) throw exception
                if (exception !is IOException) {
                    Log.e(TAG, "Unexpected error reading language preferences", exception)
                }
                emit(emptyPreferences())
            }
            .map { prefs ->
                LanguagePreferencesSnapshot(
                    voiceSource = prefs[KEY_VOICE_SOURCE]?.takeIf { it.isNotBlank() },
                    voiceTarget = prefs[KEY_VOICE_TARGET]?.takeIf { it.isNotBlank() },
                    voiceAnchor = prefs[KEY_VOICE_ANCHOR]?.takeIf { it.isNotBlank() },
                    voiceLastPartner = prefs[KEY_VOICE_LAST_PARTNER]?.takeIf { it.isNotBlank() },
                    textSource = prefs[KEY_TEXT_SOURCE]?.takeIf { it.isNotBlank() },
                    textTarget = prefs[KEY_TEXT_TARGET]?.takeIf { it.isNotBlank() },
                    textAnchor = prefs[KEY_TEXT_ANCHOR]?.takeIf { it.isNotBlank() },
                    textLastPartner = prefs[KEY_TEXT_LAST_PARTNER]?.takeIf { it.isNotBlank() }
                )
            }
            .collect { emit(it) }
    }.flowOn(Dispatchers.IO)

    suspend fun saveVoiceLanguages(
        source: String,
        target: String,
        anchor: String,
        lastPartner: String
    ) {
        val store = dataStoreOrNull ?: return
        try {
            withContext(Dispatchers.IO) {
                store.edit { prefs ->
                    prefs[KEY_VOICE_SOURCE] = source
                    prefs[KEY_VOICE_TARGET] = target
                    prefs[KEY_VOICE_ANCHOR] = anchor
                    prefs[KEY_VOICE_LAST_PARTNER] = lastPartner
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to persist voice language pair", t)
        }
    }

    suspend fun saveTextLanguages(
        source: String,
        target: String,
        anchor: String,
        lastPartner: String
    ) {
        val store = dataStoreOrNull ?: return
        try {
            withContext(Dispatchers.IO) {
                store.edit { prefs ->
                    prefs[KEY_TEXT_SOURCE] = source
                    prefs[KEY_TEXT_TARGET] = target
                    prefs[KEY_TEXT_ANCHOR] = anchor
                    prefs[KEY_TEXT_LAST_PARTNER] = lastPartner
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to persist text language pair", t)
        }
    }

    internal suspend fun clear() {
        val store = dataStoreOrNull ?: return
        try {
            withContext(Dispatchers.IO) {
                store.edit { prefs ->
                    prefs.clear()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to clear language preferences", t)
        }
    }
}
