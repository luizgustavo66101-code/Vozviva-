package com.example.data.local

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.translationNaturalizationDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "translation_naturalization_prefs"
)

class TranslationNaturalizationPreferences(context: Context) {

    private val appContext: Context = context.applicationContext ?: context

    private val dataStoreOrNull: DataStore<Preferences>? by lazy {
        try {
            appContext.translationNaturalizationDataStore
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize DataStore for translation naturalization preferences", t)
            null
        }
    }

    companion object {
        private const val TAG = "TranslationNaturalPrefs"
        const val DEFAULT_ENABLED = true
        val KEY_NATURALIZE_TRANSLATION_ENABLED = booleanPreferencesKey("naturalize_translation_enabled")
    }

    val isNaturalizeTranslationEnabled: Flow<Boolean> = flow {
        val store = dataStoreOrNull
        if (store == null) {
            emit(DEFAULT_ENABLED)
            return@flow
        }
        store.data
            .catch { exception ->
                if (exception is CancellationException) throw exception
                if (exception !is IOException) {
                    Log.e(TAG, "Unexpected error reading naturalization preferences", exception)
                }
                emit(emptyPreferences())
            }
            .map { preferences ->
                preferences[KEY_NATURALIZE_TRANSLATION_ENABLED] ?: DEFAULT_ENABLED
            }
            .collect { value ->
                emit(value)
            }
    }.flowOn(Dispatchers.IO)

    suspend fun setNaturalizeTranslationEnabled(enabled: Boolean) {
        val store = dataStoreOrNull ?: return
        try {
            store.edit { preferences ->
                preferences[KEY_NATURALIZE_TRANSLATION_ENABLED] = enabled
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to persist naturalization preference", t)
        }
    }

    internal suspend fun clear() {
        val store = dataStoreOrNull ?: return
        try {
            store.edit { preferences ->
                preferences.clear()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to clear naturalization preferences", t)
        }
    }
}
