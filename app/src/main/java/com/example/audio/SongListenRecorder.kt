package com.example.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min

private const val TAG = "SongListenRecorder"
private const val SAMPLE_DURATION_MS = 9_000L
private const val POLL_INTERVAL_MS = 120L

data class ListenRecorderState(
    val isRecording: Boolean = false,
    val amplitude: Float = 0f,
    val secondsLeft: Int = 9,
)

/**
 * Captures a short AAC/M4A clip (~9s, ~120 KB) from the microphone so Cadence can
 * identify a song playing nearby or catch a spoken song title/artist.
 */
class SongListenRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    @Volatile private var stopRequested = false
    @Volatile private var cancelRequested = false

    private val _state = MutableStateFlow(ListenRecorderState())
    val state: StateFlow<ListenRecorderState> = _state.asStateFlow()

    suspend fun recordClip(): ByteArray? = withContext(Dispatchers.IO) {
        releaseRecorder()
        stopRequested = false
        cancelRequested = false
        val file = File(context.cacheDir, "cadence_listen_${System.currentTimeMillis()}.m4a")
        outputFile = file

        val mediaRecorder = try {
            createRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16_000)
                setAudioEncodingBitRate(48_000)
                setAudioChannels(1)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start audio capture", e)
            runCatching { file.delete() }
            outputFile = null
            _state.value = ListenRecorderState()
            return@withContext null
        }

        recorder = mediaRecorder
        val startMs = System.currentTimeMillis()
        _state.value = ListenRecorderState(
            isRecording = true,
            amplitude = 0.08f,
            secondsLeft = (SAMPLE_DURATION_MS / 1000L).toInt(),
        )

        try {
            while (!stopRequested) {
                val elapsed = System.currentTimeMillis() - startMs
                if (elapsed >= SAMPLE_DURATION_MS) break
                val rawAmp = runCatching { mediaRecorder.maxAmplitude }.getOrDefault(0)
                val normalized = min(1f, (rawAmp / 18_000f).coerceAtLeast(0.06f))
                val secsLeft = (((SAMPLE_DURATION_MS - elapsed) + 999L) / 1000L).toInt().coerceAtLeast(1)
                _state.value = ListenRecorderState(
                    isRecording = true,
                    amplitude = normalized,
                    secondsLeft = secsLeft,
                )
                delay(POLL_INTERVAL_MS)
            }
        } finally {
            runCatching { mediaRecorder.stop() }
            runCatching { mediaRecorder.reset() }
            runCatching { mediaRecorder.release() }
            recorder = null
            _state.value = ListenRecorderState()
        }

        val bytes = try {
            if (!cancelRequested && file.exists() && file.length() > 1_024L) {
                file.readBytes()
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read recorded audio", e)
            null
        } finally {
            runCatching { file.delete() }
            outputFile = null
        }

        bytes
    }

    fun stopEarly() {
        stopRequested = true
    }

    fun cancel() {
        cancelRequested = true
        stopRequested = true
    }

    fun release() {
        cancelRequested = true
        stopRequested = true
        releaseRecorder()
        outputFile?.let { runCatching { it.delete() } }
        outputFile = null
        _state.value = ListenRecorderState()
    }

    private fun releaseRecorder() {
        recorder?.let { r ->
            runCatching { r.stop() }
            runCatching { r.reset() }
            runCatching { r.release() }
        }
        recorder = null
    }

    @Suppress("DEPRECATION")
    private fun createRecorder(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            MediaRecorder()
        }
    }
}
