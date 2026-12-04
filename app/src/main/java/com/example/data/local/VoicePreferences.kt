package com.example.data.local

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.TtsEngine
import com.example.audio.VoiceGender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException

private val Context.voicePreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voice_synthesis_prefs"
)

data class VoiceSettingsSnapshot(
    val ttsEngine: TtsEngine = TtsEngine.NATURAL_NEURAL,
    val voiceGender: VoiceGender = VoiceGender.FEMALE,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val autoSpeakVoiceTranslation: Boolean = false
)

class VoicePreferences(context: Context) {

    private val appContext: Context = context.applicationContext ?: context

    private val dataStoreOrNull: DataStore<Preferences>? by lazy {
        try {
            appContext.voicePreferencesDataStore
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize DataStore for voice synthesis preferences", t)
            null
        }
    }

    companion object {
        private const val TAG = "VoicePreferences"
        val KEY_TTS_ENGINE = stringPreferencesKey("tts_engine")
        val KEY_VOICE_GENDER = stringPreferencesKey("voice_gender")
        val KEY_SPEECH_RATE = floatPreferencesKey("speech_rate")
        val KEY_SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val KEY_AUTO_SPEAK = booleanPreferencesKey("auto_speak_voice_translation")

        @Suppress("DEPRECATION")
        private fun parseTtsEngine(raw: String?): TtsEngine {
            if (raw.isNullOrBlank()) return TtsEngine.NATURAL_NEURAL
            return when (raw) {
                TtsEngine.SYSTEM_DEFAULT.name -> TtsEngine.SYSTEM_DEFAULT
                TtsEngine.NATURAL_NEURAL.name, TtsEngine.SHERPA_ONNX_VITS.name -> TtsEngine.NATURAL_NEURAL
                else -> TtsEngine.NATURAL_NEURAL
            }
        }

        private fun parseVoiceGender(raw: String?): VoiceGender {
            if (raw.isNullOrBlank()) return VoiceGender.FEMALE
            return VoiceGender.entries.firstOrNull { it.name == raw } ?: VoiceGender.FEMALE
        }
    }

    val voiceSettings: Flow<VoiceSettingsSnapshot> = flow {
        val store = dataStoreOrNull
        if (store == null) {
            emit(VoiceSettingsSnapshot())
            return@flow
        }
        store.data
            .catch { exception ->
                if (exception is CancellationException) throw exception
                if (exception !is IOException) {
                    Log.e(TAG, "Unexpected error reading voice synthesis preferences", exception)
                }
                emit(emptyPreferences())
            }
            .map { preferences ->
                VoiceSettingsSnapshot(
                    ttsEngine = parseTtsEngine(preferences[KEY_TTS_ENGINE]),
                    voiceGender = parseVoiceGender(preferences[KEY_VOICE_GENDER]),
                    speechRate = (preferences[KEY_SPEECH_RATE] ?: 1.0f).coerceIn(0.5f, 2.0f),
                    speechPitch = (preferences[KEY_SPEECH_PITCH] ?: 1.0f).coerceIn(0.5f, 1.5f),
                    autoSpeakVoiceTranslation = preferences[KEY_AUTO_SPEAK] ?: false
                )
            }
            .collect { snapshot ->
                emit(snapshot)
            }
    }.flowOn(Dispatchers.IO)

    @Suppress("DEPRECATION")
    suspend fun setTtsEngine(engine: TtsEngine) {
        val store = dataStoreOrNull ?: return
        val normalized = if (engine == TtsEngine.SHERPA_ONNX_VITS) TtsEngine.NATURAL_NEURAL else engine
        try {
            withContext(Dispatchers.IO) {
                store.edit { preferences ->
                    preferences[KEY_TTS_ENGINE] = normalized.name
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to persist tts engine", t)
        }
    }

    suspend fun setVoiceGender(gender: VoiceGender) {
        val store = dataStoreOrNull ?: return
        try {
            withContext(Dispatchers.IO) {
                store.edit { preferences ->
                    preferences[KEY_VOICE_GENDER] = gender.name
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to persist voice gender", t)
        }
    }

    suspend fun setSpeechRate(rate: Float) {
        val store = dataStoreOrNull ?: return
        try {
            withContext(Dispatchers.IO) {
                store.edit { preferences ->
                    preferences[KEY_SPEECH_RATE] = rate.coerceIn(0.5f, 2.0f)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to persist speech rate", t)
        }
    }

    suspend fun setSpeechPitch(pitch: Float) {
        val store = dataStoreOrNull ?: return
        try {
            withContext(Dispatchers.IO) {
                store.edit { preferences ->
                    preferences[KEY_SPEECH_PITCH] = pitch.coerceIn(0.5f, 1.5f)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to persist speech pitch", t)
        }
    }

    suspend fun resetSpeechTuning() {
        val store = dataStoreOrNull ?: return
        try {
            withContext(Dispatchers.IO) {
                store.edit { preferences ->
                    preferences[KEY_SPEECH_RATE] = 1.0f
                    preferences[KEY_SPEECH_PITCH] = 1.0f
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to reset speech tuning", t)
        }
    }

    suspend fun setAutoSpeakVoiceTranslation(enabled: Boolean) {
        val store = dataStoreOrNull ?: return
        try {
            withContext(Dispatchers.IO) {
                store.edit { preferences ->
                    preferences[KEY_AUTO_SPEAK] = enabled
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to persist autoSpeak setting", t)
        }
    }

    internal suspend fun clear() {
        val store = dataStoreOrNull ?: return
        try {
            withContext(Dispatchers.IO) {
                store.edit { preferences ->
                    preferences.clear()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to clear voice synthesis preferences", t)
        }
    }
}
