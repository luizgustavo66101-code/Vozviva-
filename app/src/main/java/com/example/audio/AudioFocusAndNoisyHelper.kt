package com.example.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Coordinates transient Android AudioFocus for speech playback and listens for
 * [AudioManager.ACTION_AUDIO_BECOMING_NOISY] (headphone/Bluetooth disconnect) so
 * active TTS or Gemini Live PCM playback pauses immediately instead of leaking to speakers.
 */
class AudioFocusAndNoisyHelper(
    context: Context,
    private val onInterruption: () -> Unit
) {

    companion object {
        private const val TAG = "AudioFocusHelper"
    }

    private val appContext: Context = context.applicationContext ?: context
    private val audioManager: AudioManager? = try {
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    } catch (t: Throwable) {
        Log.w(TAG, "AudioManager unavailable in current context", t)
        null
    }

    private var hasFocus: Boolean = false
    private var focusRequest: AudioFocusRequest? = null
    private var isNoisyReceiverRegistered: Boolean = false

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                Log.d(TAG, "AudioFocus lost ($focusChange); interrupting active playback")
                hasFocus = false
                unregisterNoisyReceiver()
                onInterruption()
            }
        }
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                Log.d(TAG, "ACTION_AUDIO_BECOMING_NOISY received; stopping playback")
                abandonPlaybackFocus()
                onInterruption()
            }
        }
    }

    @Synchronized
    fun requestPlaybackFocus(): Boolean {
        registerNoisyReceiver()
        val manager = audioManager ?: return true
        if (hasFocus) return true

        return try {
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build()
                focusRequest = request
                manager.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                manager.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
            hasFocus = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
            if (!hasFocus) {
                Log.w(TAG, "AudioFocus request denied (result=$result)")
            }
            hasFocus
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to request AudioFocus; proceeding safely", t)
            true
        }
    }

    @Synchronized
    fun abandonPlaybackFocus() {
        unregisterNoisyReceiver()
        val manager = audioManager ?: run {
            hasFocus = false
            return
        }
        if (!hasFocus && focusRequest == null) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { manager.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                manager.abandonAudioFocus(focusChangeListener)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to abandon AudioFocus", t)
        } finally {
            hasFocus = false
        }
    }

    @Synchronized
    private fun registerNoisyReceiver() {
        if (isNoisyReceiverRegistered) return
        try {
            val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            ContextCompat.registerReceiver(
                appContext,
                becomingNoisyReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            isNoisyReceiverRegistered = true
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to register ACTION_AUDIO_BECOMING_NOISY receiver", t)
        }
    }

    @Synchronized
    private fun unregisterNoisyReceiver() {
        if (!isNoisyReceiverRegistered) return
        try {
            appContext.unregisterReceiver(becomingNoisyReceiver)
        } catch (t: Throwable) {
            Log.w(TAG, "Error unregistering becoming-noisy receiver", t)
        } finally {
            isNoisyReceiverRegistered = false
        }
    }

    fun release() {
        abandonPlaybackFocus()
    }
}
