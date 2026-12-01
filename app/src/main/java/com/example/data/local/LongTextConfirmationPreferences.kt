package com.example.data.local

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.longTextConfirmationDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "long_text_confirmation_prefs"
)

class LongTextConfirmationPreferences(context: Context) {

    private val appContext: Context = context.applicationContext ?: context

    private val dataStoreOrNull: DataStore<Preferences>? by lazy {
        try {
            appContext.longTextConfirmationDataStore
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize DataStore for long text confirmation preferences", t)
            null
        }
    }

    companion object {
        private const val TAG = "LongTextConfirmPrefs"
        const val DEFAULT_CHAR_LIMIT = 300
        const val MIN_CHAR_LIMIT = 100
        const val MAX_CHAR_LIMIT = 1000
        val KEY_CONFIRM_LONG_TEXT_ENABLED = booleanPreferencesKey("confirm_long_text_enabled")
        val KEY_CONFIRM_LONG_TEXT_LIMIT = intPreferencesKey("confirm_long_text_limit")
    }

    val isConfirmLongTextEnabled: Flow<Boolean> = flow {
        val store = dataStoreOrNull
        if (store == null) {
            emit(false)
            return@flow
        }
        store.data
            .catch { exception ->
                if (exception is CancellationException) throw exception
                if (exception !is IOException) {
                    Log.e(TAG, "Unexpected error reading long text confirmation preferences", exception)
                }
                emit(emptyPreferences())
            }
            .map { preferences ->
                preferences[KEY_CONFIRM_LONG_TEXT_ENABLED] ?: false
            }
            .collect { value ->
                emit(value)
            }
    }.flowOn(Dispatchers.IO)

    val confirmLongTextLimit: Flow<Int> = flow {
        val store = dataStoreOrNull
        if (store == null) {
            emit(DEFAULT_CHAR_LIMIT)
            return@flow
        }
        store.data
            .catch { exception ->
                if (exception is CancellationException) throw exception
                if (exception !is IOException) {
                    Log.e(TAG, "Unexpected error reading long text limit preference", exception)
                }
                emit(emptyPreferences())
            }
            .map { preferences ->
                (preferences[KEY_CONFIRM_LONG_TEXT_LIMIT] ?: DEFAULT_CHAR_LIMIT)
                    .coerceIn(MIN_CHAR_LIMIT, MAX_CHAR_LIMIT)
            }
            .collect { value ->
                emit(value)
            }
    }.flowOn(Dispatchers.IO)

    suspend fun setConfirmLongTextEnabled(enabled: Boolean) {
        val store = dataStoreOrNull ?: return
        try {
            store.edit { preferences ->
                preferences[KEY_CONFIRM_LONG_TEXT_ENABLED] = enabled
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to persist long text confirmation preference", t)
        }
    }

    suspend fun setConfirmLongTextLimit(limit: Int) {
        val store = dataStoreOrNull ?: return
        val clamped = limit.coerceIn(MIN_CHAR_LIMIT, MAX_CHAR_LIMIT)
        try {
            store.edit { preferences ->
                preferences[KEY_CONFIRM_LONG_TEXT_LIMIT] = clamped
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to persist long text limit preference", t)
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
            Log.e(TAG, "Failed to clear long text confirmation preferences", t)
        }
    }
}
