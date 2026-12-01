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

private val Context.historyAppearanceDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "history_appearance_prefs"
)

class HistoryAppearancePreferences(context: Context) {

    private val appContext: Context = context.applicationContext ?: context

    private val dataStoreOrNull: DataStore<Preferences>? by lazy {
        try {
            appContext.historyAppearanceDataStore
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize DataStore for history appearance preferences", t)
            null
        }
    }

    companion object {
        private const val TAG = "HistoryAppearancePrefs"
        val KEY_HISTORY_GLASS_ENABLED = booleanPreferencesKey("history_glass_enabled")
    }

    val isHistoryGlassEnabled: Flow<Boolean> = flow {
        val store = dataStoreOrNull
        if (store == null) {
            emit(false)
            return@flow
        }
        store.data
            .catch { exception ->
                if (exception is CancellationException) throw exception
                if (exception !is IOException) {
                    Log.e(TAG, "Unexpected error reading history appearance preferences", exception)
                }
                emit(emptyPreferences())
            }
            .map { preferences ->
                preferences[KEY_HISTORY_GLASS_ENABLED] ?: false
            }
            .collect { value ->
                emit(value)
            }
    }.flowOn(Dispatchers.IO)

    suspend fun setHistoryGlassEnabled(enabled: Boolean) {
        val store = dataStoreOrNull ?: return
        try {
            store.edit { preferences ->
                preferences[KEY_HISTORY_GLASS_ENABLED] = enabled
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to persist history glass preference", t)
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
            Log.e(TAG, "Failed to clear history appearance preferences", t)
        }
    }
}

