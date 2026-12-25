package com.example.audio

import android.content.Context
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.PoemRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private const val TAG = "RecitationPlayer"

enum class RecitationStatus {
    IDLE,
    SYNTHESIZING,
    PREPARING,
    PLAYING,
    PAUSED,
    UNAVAILABLE,
}

data class RecitationLine(
    val stanzaIndex: Int,
    val lineIndexInStanza: Int,
    val globalIndex: Int,
    val text: String,
    val isLastInStanza: Boolean,
)

data class RecitationState(
    val status: RecitationStatus = RecitationStatus.IDLE,
    val selectedVoice: RecitationVoice = RecitationVoice.AOEDE,
    val activeLineIndex: Int = -1,
    val activeStanzaIndex: Int = -1,
    val paceMultiplier: Float = 1.0f,
    val progressFraction: Float = 0f,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val isUsingAiAudio: Boolean = false,
    val lines: List<RecitationLine> = emptyList(),
    val statusMessage: String? = null,
    val errorBanner: String? = null,
)

fun buildRecitationLines(stanzas: List<String>): List<RecitationLine> {
    val result = mutableListOf<RecitationLine>()
    var global = 0
    stanzas.forEachIndexed { sIdx, stanza ->
        val rawLines = stanza.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        rawLines.forEachIndexed { lIdx, text ->
            result.add(
                RecitationLine(
                    stanzaIndex = sIdx,
                    lineIndexInStanza = lIdx,
                    globalIndex = global++,
                    text = text,
                    isLastInStanza = lIdx == rawLines.lastIndex,
                )
            )
        }
    }
    return result
}

/**
 * Dual-engine expressive poetry reader:
 *  - Primary: Gemini AI expressive voice (gemini-3.1-flash-tts-preview via Firebase AI Logic, cached WAV + MediaPlayer)
 *  - Optional fallback: Android on-device TextToSpeech with poetic breath pauses
 */
class RecitationPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val geminiTts = GeminiTtsService(appContext)

    private var mediaPlayer: MediaPlayer? = null
    private var activeWavFile: File? = null
    private var activeAudioVoiceId: String? = null
    private var progressTicker: Runnable? = null
    private var synthJob: Job? = null
    private var titleEndFraction: Float = 0f
    private var lineEndFractions: List<Float> = emptyList()

    // Fallback on-device TextToSpeech
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var pendingDeviceStartIndex: Int? = null
    private var currentPositionIndex = 0
    private var currentSessionId = 0L
    private var currentPoem: PoemRecord? = null
    private var queuedLines: List<RecitationLine> = emptyList()
    private var preferredVoiceOverride: RecitationVoice? = null

    private val _state = MutableStateFlow(RecitationState())
    val state: StateFlow<RecitationState> = _state.asStateFlow()

    init {
        initDeviceTts()
    }

    private fun initDeviceTts() {
        try {
            tts = TextToSpeech(appContext) { status ->
                mainHandler.post {
                    if (status == TextToSpeech.SUCCESS) {
                        val engine = tts
                        val langResult = engine?.setLanguage(Locale.getDefault())
                        if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                            langResult == TextToSpeech.LANG_NOT_SUPPORTED
                        ) {
                            engine?.setLanguage(Locale.US)
                        }
                        isTtsReady = true
                        engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                val parsed = parseUtteranceId(utteranceId) ?: return
                                if (parsed.sessionId != currentSessionId) return
                                if (parsed.isLine) {
                                    mainHandler.post {
                                        val line = queuedLines.getOrNull(parsed.lineIndex)
                                        currentPositionIndex = parsed.lineIndex
                                        val frac = if (queuedLines.isNotEmpty()) {
                                            (parsed.lineIndex + 1).toFloat() / queuedLines.size.toFloat()
                                        } else 0f
                                        _state.value = _state.value.copy(
                                            status = RecitationStatus.PLAYING,
                                            activeLineIndex = parsed.lineIndex,
                                            activeStanzaIndex = line?.stanzaIndex ?: -1,
                                            progressFraction = frac,
                                            isUsingAiAudio = false,
                                        )
                                    }
                                }
                            }

                            override fun onDone(utteranceId: String?) {
                                val parsed = parseUtteranceId(utteranceId) ?: return
                                if (parsed.sessionId != currentSessionId) return
                                if (parsed.isLine && parsed.lineIndex >= queuedLines.lastIndex) {
                                    mainHandler.post {
                                        if (parsed.sessionId == currentSessionId) stop()
                                    }
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                Log.w(TAG, "Device TTS error: $utteranceId")
                            }
                        })
                        val pending = pendingDeviceStartIndex
                        if (pending != null && currentPoem != null) {
                            pendingDeviceStartIndex = null
                            playWithDeviceTts(pending)
                        }
                    } else {
                        isTtsReady = false
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Device TTS init failed", e)
            isTtsReady = false
        }
    }

    fun loadPoem(poem: PoemRecord, savedVoiceId: String? = null) {
        val lines = buildRecitationLines(poem.stanzas)
        val recommended = savedVoiceId?.let { RecitationVoice.fromId(it) }
            ?: preferredVoiceOverride
            ?: RecitationVoice.recommendedForMood(poem.finalMood.ifBlank { poem.detectedMood })

        if (currentPoem?.id != poem.id || queuedLines.map { it.text } != lines.map { it.text }) {
            stop()
            releaseMediaPlayer()
            currentPoem = poem
            queuedLines = lines
            val timing = computeTimingMap(poem.poemTitle, lines)
            titleEndFraction = timing.first
            lineEndFractions = timing.second
            activeWavFile = null
            activeAudioVoiceId = null
            _state.value = _state.value.copy(
                lines = lines,
                selectedVoice = recommended,
                activeLineIndex = -1,
                activeStanzaIndex = -1,
                progressFraction = 0f,
                positionMs = 0,
                durationMs = 0,
                isUsingAiAudio = false,
                errorBanner = null,
                statusMessage = null,
            )
        }
    }

    fun selectVoice(voice: RecitationVoice) {
        val previousVoice = _state.value.selectedVoice
        preferredVoiceOverride = voice
        if (previousVoice == voice) return

        val wasActive = _state.value.status == RecitationStatus.PLAYING ||
            _state.value.status == RecitationStatus.SYNTHESIZING
        val resumeLine = _state.value.activeLineIndex.coerceAtLeast(0)

        // Always discard the previous voice's MediaPlayer & cached audio handle so the new voice plays
        synthJob?.cancel()
        synthJob = null
        releaseMediaPlayer()
        activeWavFile = null
        activeAudioVoiceId = null
        currentSessionId++
        try {
            tts?.stop()
        } catch (_: Exception) {
        }

        _state.value = _state.value.copy(
            selectedVoice = voice,
            status = RecitationStatus.IDLE,
            progressFraction = 0f,
            positionMs = 0,
            durationMs = 0,
            isUsingAiAudio = false,
            errorBanner = null,
            statusMessage = if (!wasActive) "Voice set to ${voice.subtitle}. Tap Read aloud." else null,
        )

        if (wasActive) {
            val poem = currentPoem ?: return
            play(poem, resumeLine)
        }
    }

    fun play(poem: PoemRecord, startLineIndex: Int = 0) {
        loadPoem(poem)
        val lines = queuedLines
        if (lines.isEmpty()) return
        val voice = _state.value.selectedVoice

        _state.value = _state.value.copy(errorBanner = null)

        if (!voice.isAiVoice) {
            playWithDeviceTts(startLineIndex.coerceIn(0, lines.lastIndex))
            return
        }

        // Reuse MediaPlayer ONLY if it belongs to the exact currently selected voice
        val player = mediaPlayer
        if (player != null &&
            activeWavFile != null &&
            activeAudioVoiceId == voice.id &&
            _state.value.isUsingAiAudio
        ) {
            val targetMs = estimateMsForLine(startLineIndex, player.duration)
            try {
                player.seekTo(targetMs)
                applyPlaybackSpeed(player, _state.value.paceMultiplier)
                player.start()
                startProgressTicker()
                _state.value = _state.value.copy(
                    status = RecitationStatus.PLAYING,
                    activeLineIndex = startLineIndex,
                    activeStanzaIndex = lines.getOrNull(startLineIndex)?.stanzaIndex ?: -1,
                )
                return
            } catch (e: Exception) {
                Log.w(TAG, "Error reusing MediaPlayer", e)
            }
        }

        // Synthesize human-like expressive voice via Gemini TTS
        synthJob?.cancel()
        releaseMediaPlayer()
        currentSessionId++
        _state.value = _state.value.copy(
            status = RecitationStatus.SYNTHESIZING,
            statusMessage = "Preparing ${voice.subtitle.lowercase()} voice…",
            activeLineIndex = startLineIndex,
            activeStanzaIndex = lines.getOrNull(startLineIndex)?.stanzaIndex ?: -1,
            isUsingAiAudio = true,
        )

        synthJob = scope.launch {
            try {
                val result = geminiTts.synthesizePoemAudio(poem, voice)
                result.onSuccess { wavFile ->
                    activeWavFile = wavFile
                    activeAudioVoiceId = voice.id
                    startMediaPlayback(wavFile, startLineIndex)
                }.onFailure { err ->
                    Log.w(TAG, "Gemini AI voice failed", err)
                    _state.value = _state.value.copy(
                        status = RecitationStatus.IDLE,
                        statusMessage = null,
                        isUsingAiAudio = false,
                        errorBanner = err.localizedMessage
                            ?: "AI voice isn't available right now. Tap Use phone voice to listen.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun playDeviceFallbackNow() {
        val poem = currentPoem ?: return
        _state.value = _state.value.copy(
            selectedVoice = RecitationVoice.DEVICE,
            errorBanner = null,
        )
        play(poem, 0)
    }

    private fun startMediaPlayback(wavFile: File, startLineIndex: Int) {
        releaseMediaPlayer()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(wavFile.absolutePath)
                setOnPreparedListener { prepared ->
                    val duration = prepared.duration.coerceAtLeast(1)
                    val targetMs = estimateMsForLine(startLineIndex, duration)
                    if (targetMs > 0) prepared.seekTo(targetMs)
                    applyPlaybackSpeed(prepared, _state.value.paceMultiplier)
                    prepared.start()
                    _state.value = _state.value.copy(
                        status = RecitationStatus.PLAYING,
                        durationMs = duration,
                        positionMs = targetMs,
                        isUsingAiAudio = true,
                        statusMessage = "Reading · ${_state.value.selectedVoice.subtitle}",
                        errorBanner = null,
                    )
                    startProgressTicker()
                }
                setOnCompletionListener {
                    mainHandler.post {
                        stopProgressTicker()
                        _state.value = _state.value.copy(
                            status = RecitationStatus.IDLE,
                            activeLineIndex = -1,
                            activeStanzaIndex = -1,
                            progressFraction = 0f,
                            positionMs = 0,
                        )
                    }
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra")
                    mainHandler.post {
                        stop()
                        _state.value = _state.value.copy(
                            errorBanner = "Couldn't play audio. Try again or tap Use phone voice.",
                        )
                    }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaPlayer", e)
            _state.value = _state.value.copy(
                status = RecitationStatus.IDLE,
                statusMessage = null,
                errorBanner = "Couldn't start audio. Try again or switch voice.",
            )
        }
    }

    fun seekToFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val mp = mediaPlayer ?: return
        if (!_state.value.isUsingAiAudio) return
        val duration = mp.duration.coerceAtLeast(1)
        val targetMs = (duration * clamped).toInt()
        try {
            mp.seekTo(targetMs)
            val lineIdx = lineIndexForFraction(clamped)
            _state.value = _state.value.copy(
                progressFraction = clamped,
                positionMs = targetMs,
                activeLineIndex = lineIdx,
                activeStanzaIndex = queuedLines.getOrNull(lineIdx)?.stanzaIndex ?: -1,
            )
        } catch (_: Exception) {
        }
    }

    fun pause() {
        stopProgressTicker()
        synthJob?.cancel()
        synthJob = null
        val mp = mediaPlayer
        if (mp != null && _state.value.isUsingAiAudio) {
            try {
                if (mp.isPlaying) mp.pause()
                _state.value = _state.value.copy(status = RecitationStatus.PAUSED)
            } catch (_: Exception) {
            }
            return
        }

        currentSessionId++
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        val active = _state.value.activeLineIndex
        if (active >= 0) {
            currentPositionIndex = active
            _state.value = _state.value.copy(status = RecitationStatus.PAUSED)
        } else {
            _state.value = _state.value.copy(status = RecitationStatus.IDLE)
        }
    }

    fun resume() {
        val mp = mediaPlayer
        if (mp != null && _state.value.isUsingAiAudio) {
            try {
                applyPlaybackSpeed(mp, _state.value.paceMultiplier)
                mp.start()
                startProgressTicker()
                _state.value = _state.value.copy(status = RecitationStatus.PLAYING)
                return
            } catch (_: Exception) {
            }
        }
        val poem = currentPoem ?: return
        play(poem, currentPositionIndex.coerceAtLeast(0))
    }

    fun stop() {
        synthJob?.cancel()
        synthJob = null
        stopProgressTicker()
        pendingDeviceStartIndex = null
        currentSessionId++
        val mp = mediaPlayer
        if (mp != null) {
            try {
                if (mp.isPlaying) mp.pause()
                mp.seekTo(0)
            } catch (_: Exception) {
            }
        }
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        currentPositionIndex = 0
        _state.value = _state.value.copy(
            status = RecitationStatus.IDLE,
            activeLineIndex = -1,
            activeStanzaIndex = -1,
            progressFraction = 0f,
            positionMs = 0,
            statusMessage = null,
        )
    }

    fun setPaceMultiplier(multiplier: Float) {
        val clamped = multiplier.coerceIn(0.75f, 1.25f)
        _state.value = _state.value.copy(paceMultiplier = clamped)
        val mp = mediaPlayer
        if (mp != null && _state.value.isUsingAiAudio) {
            applyPlaybackSpeed(mp, clamped)
            return
        }
        val wasPlaying = _state.value.status == RecitationStatus.PLAYING
        if (wasPlaying) {
            playWithDeviceTts(currentPositionIndex)
        }
    }

    private fun applyPlaybackSpeed(mp: MediaPlayer, speed: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val params = mp.playbackParams ?: PlaybackParams()
                params.speed = speed.coerceIn(0.75f, 1.25f)
                mp.playbackParams = params
            } catch (e: Exception) {
                Log.w(TAG, "Failed to update playback speed", e)
            }
        }
    }

    private fun startProgressTicker() {
        stopProgressTicker()
        val runnable = object : Runnable {
            override fun run() {
                val mp = mediaPlayer ?: return
                try {
                    if (mp.isPlaying) {
                        val pos = mp.currentPosition
                        val dur = mp.duration.coerceAtLeast(1)
                        val frac = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                        val lineIdx = lineIndexForFraction(frac)
                        _state.value = _state.value.copy(
                            positionMs = pos,
                            durationMs = dur,
                            progressFraction = frac,
                            activeLineIndex = lineIdx,
                            activeStanzaIndex = queuedLines.getOrNull(lineIdx)?.stanzaIndex ?: -1,
                        )
                        mainHandler.postDelayed(this, 120L)
                    }
                } catch (_: Exception) {
                }
            }
        }
        progressTicker = runnable
        mainHandler.post(runnable)
    }

    private fun stopProgressTicker() {
        progressTicker?.let { mainHandler.removeCallbacks(it) }
        progressTicker = null
    }

    private fun computeTimingMap(poemTitle: String, lines: List<RecitationLine>): Pair<Float, List<Float>> {
        if (lines.isEmpty()) return 0f to emptyList()

        // Match GeminiTtsService.buildCleanScript(), which reads the title first before line 0
        val titleWeight = if (poemTitle.isNotBlank()) {
            spokenWeightOf(poemTitle) + 1.4f
        } else 0f

        val lineWeights = lines.map { line ->
            val pause = when {
                line.isLastInStanza -> 1.5f
                line.text.endsWith("...") || line.text.endsWith("…") -> 1.0f
                line.text.endsWith(".") || line.text.endsWith("?") || line.text.endsWith("!") -> 0.8f
                line.text.endsWith("—") || line.text.endsWith(";") || line.text.endsWith(":") -> 0.55f
                line.text.endsWith(",") -> 0.35f
                else -> 0.25f
            }
            spokenWeightOf(line.text) + pause
        }

        val total = (titleWeight + lineWeights.sum()).coerceAtLeast(1f)
        val titleEnd = (titleWeight / total).coerceIn(0f, 0.35f)
        var acc = titleWeight
        val ends = lineWeights.map { w ->
            acc += w
            (acc / total).coerceAtMost(1f)
        }
        return titleEnd to ends
    }

    private fun spokenWeightOf(text: String): Float {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return 1f
        val words = cleaned.split(Regex("\\s+")).count { it.isNotBlank() }.toFloat()
        val letters = cleaned.count { it.isLetterOrDigit() }.toFloat()
        return (words * 0.65f + letters * 0.14f).coerceAtLeast(1.2f)
    }

    private fun lineIndexForFraction(fraction: Float): Int {
        if (lineEndFractions.isEmpty()) return -1
        // Small forward offset prevents the highlight from trailing behind the reader's voice
        val adjusted = (fraction + 0.015f).coerceIn(0f, 1f)
        if (adjusted < titleEndFraction) return -1
        val idx = lineEndFractions.indexOfFirst { adjusted < it }
        return if (idx >= 0) idx else queuedLines.lastIndex
    }

    private fun estimateMsForLine(lineIndex: Int, durationMs: Int): Int {
        if (lineEndFractions.isEmpty() || lineIndex <= 0) return 0
        val prevFraction = lineEndFractions.getOrElse(lineIndex - 1) { titleEndFraction }
        return (durationMs * prevFraction).toInt().coerceIn(0, durationMs)
    }

    private fun playWithDeviceTts(startIndex: Int) {
        val poem = currentPoem ?: return
        val engine = tts
        if (!isTtsReady || engine == null) {
            pendingDeviceStartIndex = startIndex
            _state.value = _state.value.copy(
                status = RecitationStatus.PREPARING,
                isUsingAiAudio = false,
                statusMessage = "Loading phone voice…",
            )
            return
        }

        val sessionId = ++currentSessionId
        val rate = (poem.suggestedRate.toFloat() * _state.value.paceMultiplier).coerceIn(0.6f, 1.35f)
        val pitch = poem.suggestedPitch.toFloat().coerceIn(0.8f, 1.2f)
        engine.setSpeechRate(rate)
        engine.setPitch(pitch)
        engine.stop()

        _state.value = _state.value.copy(
            status = RecitationStatus.PLAYING,
            isUsingAiAudio = false,
            statusMessage = "Reading · Phone voice",
            activeLineIndex = startIndex,
            activeStanzaIndex = queuedLines.getOrNull(startIndex)?.stanzaIndex ?: -1,
        )

        for (i in startIndex until queuedLines.size) {
            val line = queuedLines[i]
            val mode = if (i == startIndex) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(line.text, mode, null, "L_${sessionId}_$i")
            if (i < queuedLines.lastIndex) {
                val pauseMs = computeBreathPauseMs(line, rate)
                engine.playSilentUtterance(pauseMs, TextToSpeech.QUEUE_ADD, "P_${sessionId}_$i")
            }
        }
    }

    private fun computeBreathPauseMs(line: RecitationLine, effectiveRate: Float): Long {
        val base = when {
            line.isLastInStanza -> 1100L
            line.text.endsWith("...") || line.text.endsWith("…") -> 880L
            line.text.endsWith(".") || line.text.endsWith("?") || line.text.endsWith("!") -> 650L
            line.text.endsWith("—") || line.text.endsWith(";") || line.text.endsWith(":") -> 520L
            line.text.endsWith(",") -> 350L
            else -> 240L
        }
        return (base / effectiveRate.coerceIn(0.7f, 1.2f)).toLong().coerceIn(180L, 1650L)
    }

    private data class ParsedUtterance(val isLine: Boolean, val sessionId: Long, val lineIndex: Int)

    private fun parseUtteranceId(id: String?): ParsedUtterance? {
        if (id == null) return null
        val parts = id.split("_")
        if (parts.size != 3) return null
        val isLine = parts[0] == "L"
        val sessionId = parts[1].toLongOrNull() ?: return null
        val lineIndex = parts[2].toIntOrNull() ?: return null
        return ParsedUtterance(isLine, sessionId, lineIndex)
    }

    private fun releaseMediaPlayer() {
        stopProgressTicker()
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    fun release() {
        synthJob?.cancel()
        releaseMediaPlayer()
        currentSessionId++
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        scope.cancel()
    }
}
