package com.example.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "SongPreviewPlayer"

data class SongPreviewState(
    val activeSongId: String? = null,
    val isLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val errorSongId: String? = null,
)

/**
 * Streams free 30-second song previews (from iTunes Search previewUrl) inside the search list.
 */
class SongPreviewPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private val _state = MutableStateFlow(SongPreviewState())
    val state: StateFlow<SongPreviewState> = _state.asStateFlow()

    fun togglePreview(songId: String, previewUrl: String) {
        if (previewUrl.isBlank()) return
        val current = _state.value
        if (current.activeSongId == songId && (current.isPlaying || current.isLoading)) {
            stop()
            return
        }

        stop()
        _state.value = SongPreviewState(activeSongId = songId, isLoading = true)

        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(previewUrl)
                setOnPreparedListener { prepared ->
                    if (_state.value.activeSongId == songId) {
                        prepared.start()
                        _state.value = SongPreviewState(
                            activeSongId = songId,
                            isLoading = false,
                            isPlaying = true,
                        )
                    } else {
                        stop()
                    }
                }
                setOnCompletionListener {
                    if (_state.value.activeSongId == songId) {
                        stop()
                    }
                }
                setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "Preview playback error what=$what extra=$extra")
                    stop()
                    _state.value = SongPreviewState(errorSongId = songId)
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start song preview", e)
            stop()
            _state.value = SongPreviewState(errorSongId = songId)
        }
    }

    fun stop() {
        val old = mediaPlayer
        mediaPlayer = null
        if (old != null) {
            try {
                if (old.isPlaying) old.stop()
            } catch (_: Exception) {
            }
            try {
                old.release()
            } catch (_: Exception) {
            }
        }
        _state.value = SongPreviewState()
    }

    fun release() {
        stop()
    }
}
