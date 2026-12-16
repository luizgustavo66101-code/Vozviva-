package com.example.audio

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.example.data.input.AudioClipRecordingState
import com.example.data.input.SmartInputAttachment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * Lightweight audio clip recorder (.m4a AAC in app cacheDir) strictly for multimodal attachments
 * in the AI assistant composer — independent from speech-to-text dictation and Gemini Live mode.
 */
class ShortAudioClipRecorder(private val context: Context) {

    companion object {
        private const val TAG = "ShortAudioClipRec"
        private const val CLIPS_DIR = "smart_input_clips"
        const val MAX_DURATION_MS = 60_000L
        const val MIN_VALID_DURATION_MS = 600L
        const val MAX_CLIP_BYTES = 8L * 1024L * 1024L
        private const val METER_INTERVAL_MS = 80L
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val stateLock = Any()

    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startedAtElapsedMs: Long = 0L
    private var tickerJob: Job? = null

    private val _recordingState = MutableStateFlow(AudioClipRecordingState())
    val recordingState: StateFlow<AudioClipRecordingState> = _recordingState.asStateFlow()

    var onAutoStoppedMaxDuration: ((SmartInputAttachment.AudioAttachment?) -> Unit)? = null

    private fun clipsDir(): File = File(context.cacheDir, CLIPS_DIR).apply { mkdirs() }

    fun startRecording(): Boolean {
        synchronized(stateLock) {
            if (_recordingState.value.isRecording) return false
            cleanupInternalRecorder()

            val targetFile = File(clipsDir(), "clip_${UUID.randomUUID()}.m4a")
            val mediaRecorder = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(context)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Unable to create MediaRecorder", t)
                _recordingState.value = AudioClipRecordingState(
                    errorMessage = "Gravador de áudio indisponível neste aparelho."
                )
                return false
            }

            return try {
                mediaRecorder.apply {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioChannels(1)
                    setAudioSamplingRate(16000)
                    setAudioEncodingBitRate(64000)
                    setMaxDuration(MAX_DURATION_MS.toInt())
                    setOutputFile(targetFile.absolutePath)
                    prepare()
                    start()
                }

                recorder = mediaRecorder
                currentFile = targetFile
                startedAtElapsedMs = SystemClock.elapsedRealtime()
                _recordingState.value = AudioClipRecordingState(
                    isRecording = true,
                    durationMs = 0L,
                    amplitude = 0f,
                    errorMessage = null
                )
                startMeterLoop()
                true
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to start audio clip recording", t)
                try {
                    mediaRecorder.release()
                } catch (_: Throwable) {
                }
                runCatching { targetFile.delete() }
                recorder = null
                currentFile = null
                _recordingState.value = AudioClipRecordingState(
                    isRecording = false,
                    errorMessage = "Não foi possível iniciar a gravação de áudio."
                )
                false
            }
        }
    }

    private fun startMeterLoop() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            try {
                while (isActive && _recordingState.value.isRecording) {
                    val elapsed = (SystemClock.elapsedRealtime() - startedAtElapsedMs).coerceAtLeast(0L)
                    val amp = synchronized(stateLock) {
                        try {
                            val raw = recorder?.maxAmplitude ?: 0
                            (raw / 32767f).coerceIn(0f, 1f)
                        } catch (_: Throwable) {
                            0f
                        }
                    }
                    _recordingState.update {
                        it.copy(durationMs = elapsed, amplitude = amp)
                    }
                    if (elapsed >= MAX_DURATION_MS) {
                        val completed = stopAndBuildAttachment()
                        scope.launch(Dispatchers.Main) {
                            onAutoStoppedMaxDuration?.invoke(completed)
                        }
                        break
                    }
                    delay(METER_INTERVAL_MS)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Meter loop ended: ${t.message}")
            }
        }
    }

    fun stopAndBuildAttachment(): SmartInputAttachment.AudioAttachment? {
        synchronized(stateLock) {
            tickerJob?.cancel()
            tickerJob = null
            val activeRecorder = recorder
            val file = currentFile
            recorder = null
            currentFile = null

            if (activeRecorder == null || file == null) {
                _recordingState.value = AudioClipRecordingState()
                return null
            }

            val elapsed = (SystemClock.elapsedRealtime() - startedAtElapsedMs).coerceAtLeast(0L)
            try {
                activeRecorder.stop()
            } catch (t: Throwable) {
                Log.w(TAG, "MediaRecorder.stop failed (too short or interrupted): ${t.message}")
            } finally {
                try {
                    activeRecorder.release()
                } catch (_: Throwable) {
                }
            }

            _recordingState.value = AudioClipRecordingState()

            val sizeBytes = file.takeIf { it.exists() }?.length() ?: 0L
            if (elapsed < MIN_VALID_DURATION_MS || sizeBytes <= 0L || sizeBytes > MAX_CLIP_BYTES) {
                runCatching { file.delete() }
                return null
            }

            return SmartInputAttachment.AudioAttachment(
                id = "audio_${UUID.randomUUID()}",
                displayName = "Áudio gravado",
                sizeBytes = sizeBytes,
                filePath = file.absolutePath,
                mimeType = "audio/mp4",
                durationMs = elapsed
            )
        }
    }

    fun cancelRecording() {
        synchronized(stateLock) {
            tickerJob?.cancel()
            tickerJob = null
            cleanupInternalRecorder()
            _recordingState.value = AudioClipRecordingState()
        }
    }

    fun deleteAttachmentFile(filePath: String) {
        scope.launch {
            runCatching { File(filePath).delete() }
        }
    }

    fun purgeAllCachedClips() {
        scope.launch {
            runCatching {
                clipsDir().listFiles()?.forEach { it.delete() }
            }
        }
    }

    private fun cleanupInternalRecorder() {
        try {
            recorder?.stop()
        } catch (_: Throwable) {
        }
        try {
            recorder?.release()
        } catch (_: Throwable) {
        }
        recorder = null
        currentFile?.let { file ->
            runCatching { file.delete() }
        }
        currentFile = null
    }

    fun release() {
        cancelRecording()
        onAutoStoppedMaxDuration = null
        scope.cancel()
    }
}

class ShortAudioClipPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private val _playingAttachmentId = MutableStateFlow<String?>(null)
    val playingAttachmentId: StateFlow<String?> = _playingAttachmentId.asStateFlow()

    fun togglePlayback(attachmentId: String, filePath: String) {
        if (_playingAttachmentId.value == attachmentId) {
            stop()
            return
        }
        stop()
        val file = File(filePath)
        if (!file.exists()) return
        try {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stop()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _playingAttachmentId.value = attachmentId
        } catch (t: Throwable) {
            Log.e("ShortAudioClipPlayer", "Failed to play preview clip", t)
            stop()
        }
    }

    fun stop() {
        try {
            mediaPlayer?.stop()
        } catch (_: Throwable) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Throwable) {
        }
        mediaPlayer = null
        _playingAttachmentId.value = null
    }
}
