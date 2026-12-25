package com.example.audio

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.PoemRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "RecitationPlayer"

enum class RecitationStatus {
    IDLE,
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
    val activeLineIndex: Int = -1,
    val activeStanzaIndex: Int = -1,
    val paceMultiplier: Float = 1.0f,
    val lines: List<RecitationLine> = emptyList(),
    val statusMessage: String? = null,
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
 * Expressive on-device poetry reader built with Android TextToSpeech.
 * Uses natural poetic breath pauses (playSilentUtterance) and mood-calibrated pitch/rate.
 */
class RecitationPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var currentPoem: PoemRecord? = null
    private var queuedLines: List<RecitationLine> = emptyList()
    private var pendingStartIndex: Int? = null
    private var currentPositionIndex: Int = 0
    private var currentSessionId: Long = 0L

    private val _state = MutableStateFlow(RecitationState())
    val state: StateFlow<RecitationState> = _state.asStateFlow()

    private var fallbackTimerRunnable: Runnable? = null

    init {
        initTts()
    }

    private fun initTts() {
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
                                        _state.value = _state.value.copy(
                                            status = RecitationStatus.PLAYING,
                                            activeLineIndex = parsed.lineIndex,
                                            activeStanzaIndex = line?.stanzaIndex ?: -1,
                                            statusMessage = null,
                                        )
                                    }
                                }
                            }

                            override fun onDone(utteranceId: String?) {
                                val parsed = parseUtteranceId(utteranceId) ?: return
                                if (parsed.sessionId != currentSessionId) return
                                if (parsed.isLine && parsed.lineIndex >= queuedLines.lastIndex) {
                                    mainHandler.post {
                                        if (parsed.sessionId == currentSessionId) {
                                            stop()
                                        }
                                    }
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                Log.w(TAG, "TTS utterance error: $utteranceId")
                            }
                        })

                        val pending = pendingStartIndex
                        if (pending != null && currentPoem != null) {
                            pendingStartIndex = null
                            enqueueFrom(pending)
                        }
                    } else {
                        isTtsReady = false
                        Log.w(TAG, "TextToSpeech init returned status $status")
                        _state.value = _state.value.copy(
                            status = RecitationStatus.UNAVAILABLE,
                            statusMessage = "Speech engine unavailable. Visual cadence guide will advance automatically.",
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TextToSpeech", e)
            isTtsReady = false
            _state.value = _state.value.copy(
                status = RecitationStatus.UNAVAILABLE,
                statusMessage = "Speech engine unavailable. Visual cadence guide will advance automatically.",
            )
        }
    }

    fun loadPoem(poem: PoemRecord) {
        val lines = buildRecitationLines(poem.stanzas)
        if (currentPoem?.id != poem.id || queuedLines.map { it.text } != lines.map { it.text }) {
            stop()
            currentPoem = poem
            queuedLines = lines
            _state.value = _state.value.copy(
                lines = lines,
                activeLineIndex = -1,
                activeStanzaIndex = -1,
            )
        }
    }

    fun play(poem: PoemRecord, startLineIndex: Int = 0) {
        loadPoem(poem)
        val lines = queuedLines
        if (lines.isEmpty()) return
        val safeStart = startLineIndex.coerceIn(0, lines.lastIndex)

        if (!isTtsReady) {
            if (_state.value.status == RecitationStatus.UNAVAILABLE) {
                startVisualTeleprompter(safeStart)
            } else {
                pendingStartIndex = safeStart
                _state.value = _state.value.copy(
                    status = RecitationStatus.PREPARING,
                    activeLineIndex = safeStart,
                    activeStanzaIndex = lines[safeStart].stanzaIndex,
                )
            }
            return
        }

        enqueueFrom(safeStart)
    }

    fun pause() {
        cancelVisualTeleprompter()
        currentSessionId++
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS on pause", e)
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
        val poem = currentPoem ?: return
        play(poem, currentPositionIndex.coerceAtLeast(0))
    }

    fun stop() {
        cancelVisualTeleprompter()
        pendingStartIndex = null
        currentSessionId++
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        }
        currentPositionIndex = 0
        _state.value = _state.value.copy(
            status = if (_state.value.status == RecitationStatus.UNAVAILABLE) {
                RecitationStatus.UNAVAILABLE
            } else {
                RecitationStatus.IDLE
            },
            activeLineIndex = -1,
            activeStanzaIndex = -1,
        )
    }

    fun setPaceMultiplier(multiplier: Float) {
        val clamped = multiplier.coerceIn(0.75f, 1.25f)
        val wasPlaying = _state.value.status == RecitationStatus.PLAYING
        val resumeIndex = currentPositionIndex
        _state.value = _state.value.copy(paceMultiplier = clamped)
        val poem = currentPoem
        if (wasPlaying && poem != null) {
            play(poem, resumeIndex)
        }
    }

    private fun enqueueFrom(startIndex: Int) {
        val engine = tts ?: return
        val poem = currentPoem ?: return
        cancelVisualTeleprompter()
        val sessionId = ++currentSessionId

        val rate = (poem.suggestedRate.toFloat() * _state.value.paceMultiplier).coerceIn(0.55f, 1.35f)
        val pitch = poem.suggestedPitch.toFloat().coerceIn(0.75f, 1.25f)
        engine.setSpeechRate(rate)
        engine.setPitch(pitch)

        engine.stop()

        _state.value = _state.value.copy(
            status = RecitationStatus.PLAYING,
            activeLineIndex = startIndex,
            activeStanzaIndex = queuedLines.getOrNull(startIndex)?.stanzaIndex ?: -1,
            statusMessage = null,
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
            line.isLastInStanza -> 1150L
            line.text.endsWith("...") || line.text.endsWith("…") -> 900L
            line.text.endsWith(".") || line.text.endsWith("?") || line.text.endsWith("!") -> 680L
            line.text.endsWith("—") || line.text.endsWith("–") || line.text.endsWith(";") || line.text.endsWith(":") -> 540L
            line.text.endsWith(",") -> 380L
            else -> 260L
        }
        return (base / effectiveRate.coerceIn(0.7f, 1.2f)).toLong().coerceIn(180L, 1700L)
    }

    /**
     * Gentle visual cadence teleprompter fallback when a device has no TTS voice engine installed.
     */
    private fun startVisualTeleprompter(startIndex: Int) {
        cancelVisualTeleprompter()
        var index = startIndex
        fun step() {
            val line = queuedLines.getOrNull(index) ?: run {
                stop()
                return
            }
            currentPositionIndex = index
            _state.value = _state.value.copy(
                status = RecitationStatus.PLAYING,
                activeLineIndex = index,
                activeStanzaIndex = line.stanzaIndex,
            )
            val wordCount = line.text.split(Regex("\\s+")).size.coerceAtLeast(3)
            val durationMs = ((wordCount * 420L) / _state.value.paceMultiplier)
                .toLong()
                .plus(if (line.isLastInStanza) 900L else 280L)
            index++
            val runnable = Runnable { step() }
            fallbackTimerRunnable = runnable
            mainHandler.postDelayed(runnable, durationMs)
        }
        step()
    }

    private fun cancelVisualTeleprompter() {
        fallbackTimerRunnable?.let { mainHandler.removeCallbacks(it) }
        fallbackTimerRunnable = null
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

    fun release() {
        cancelVisualTeleprompter()
        currentSessionId++
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing TTS", e)
        }
        tts = null
    }
}
