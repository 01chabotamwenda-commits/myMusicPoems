package com.example.audio

import android.content.Context
import android.util.Log
import com.example.data.PoemMood
import com.example.data.PoemRecord
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

private const val TAG = "GeminiTtsService"
private const val TTS_MODEL_NAME = "gemini-3.1-flash-tts-preview"
private const val TTS_TIMEOUT_MS = 45_000L

enum class VoiceGender(val label: String) {
    FEMALE("Female"),
    MALE("Male"),
    DEVICE("Phone"),
}

enum class RecitationVoice(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val gender: VoiceGender,
    val isAiVoice: Boolean = true,
) {
    // Female AI voices
    AOEDE("Aoede", "Warm", "Female · Warm", VoiceGender.FEMALE),
    KORE("Kore", "Clear", "Female · Clear", VoiceGender.FEMALE),

    // Male AI voices
    CHARON("Charon", "Deep", "Male · Deep", VoiceGender.MALE),
    PUCK("Puck", "Lively", "Male · Lively", VoiceGender.MALE),
    ENCELADUS("Enceladus", "Soft", "Male · Soft", VoiceGender.MALE),

    // Offline Android fallback
    DEVICE("device", "Phone", "Offline phone voice", VoiceGender.DEVICE, isAiVoice = false);

    companion object {
        fun fromId(id: String?): RecitationVoice? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) }

        fun voicesFor(gender: VoiceGender): List<RecitationVoice> =
            entries.filter { it.gender == gender }

        fun defaultForGender(gender: VoiceGender): RecitationVoice = when (gender) {
            VoiceGender.FEMALE -> AOEDE
            VoiceGender.MALE -> CHARON
            VoiceGender.DEVICE -> DEVICE
        }

        fun recommendedForMood(moodName: String): RecitationVoice =
            when (PoemMood.fromNameOrDefault(moodName)) {
                PoemMood.ROMANTIC, PoemMood.NOSTALGIC -> AOEDE
                PoemMood.DEFIANT -> CHARON
                PoemMood.JOYFUL, PoemMood.HOPEFUL -> PUCK
                PoemMood.MELANCHOLIC, PoemMood.SERENE -> ENCELADUS
                PoemMood.DEVOTIONAL -> AOEDE
                PoemMood.BITTERSWEET, PoemMood.MATCH_SONG -> KORE
            }
    }
}

/**
 * Generates natural-sounding poetry audio using Firebase AI Logic
 * (gemini-3.1-flash-tts-preview — free tier) with local WAV caching.
 */
class GeminiTtsService(context: Context) {
    private val cacheDir: File = File(context.applicationContext.cacheDir, "recitations").apply {
        if (!exists()) mkdirs()
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun synthesizePoemAudio(
        poem: PoemRecord,
        voice: RecitationVoice,
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!voice.isAiVoice) {
            return@withContext Result.failure(IllegalArgumentException("Phone voice selected"))
        }

        val cacheFile = buildCacheFile(poem, voice)
        if (cacheFile.exists() && cacheFile.length() > 1000L) {
            return@withContext Result.success(cacheFile)
        }

        val attempts = buildList {
            // Attempt 1: simple, clean tone cue + poem lines (no bracketed stage directions)
            add(voice to buildCleanScript(poem, includeToneCue = true))
            // Attempt 2: plain poem text only (avoids false-positive safety blocks from tone cues)
            add(voice to buildCleanScript(poem, includeToneCue = false))
            // Attempt 3: alternate voice of same gender with plain text if the first voice still blocked
            val fallbackVoice = if (voice.gender == VoiceGender.FEMALE) {
                if (voice == RecitationVoice.KORE) RecitationVoice.AOEDE else RecitationVoice.KORE
            } else {
                if (voice == RecitationVoice.CHARON) RecitationVoice.PUCK else RecitationVoice.CHARON
            }
            add(fallbackVoice to buildCleanScript(poem, includeToneCue = false))
        }

        var lastError: Exception? = null
        for ((attemptVoice, script) in attempts) {
            try {
                val model = Firebase.ai.generativeModel(
                    modelName = TTS_MODEL_NAME,
                    generationConfig = generationConfig {
                        responseModalities = listOf(ResponseModality.AUDIO)
                        speechConfig = SpeechConfig(voice = Voice(attemptVoice.id))
                    },
                )

                val audioBytesAndMime = withTimeout(TTS_TIMEOUT_MS) {
                    val response = model.generateContent(script)
                    extractAudioPayload(response)
                }

                if (audioBytesAndMime != null && audioBytesAndMime.first.isNotEmpty()) {
                    val (rawBytes, mimeType) = audioBytesAndMime
                    val wavBytes = ensureWavContainer(rawBytes, mimeType)
                    cacheFile.writeBytes(wavBytes)
                    pruneOldCacheFiles()
                    return@withContext Result.success(cacheFile)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                val msg = e.message.orEmpty()
                Log.w(TAG, "TTS attempt failed (voice=${attemptVoice.id}): $msg")
                // Only retry on safety/stop/empty responses; fail immediately on App Check / auth / quota errors
                val isRetryableContentIssue = msg.contains("SAFETY", ignoreCase = true) ||
                    msg.contains("OTHER", ignoreCase = true) ||
                    msg.contains("empty", ignoreCase = true) ||
                    msg.contains("no audio", ignoreCase = true) ||
                    msg.contains("stopped", ignoreCase = true)
                if (!isRetryableContentIssue) break
            }
        }

        val friendlyMessage = when {
            lastError?.message?.contains("SAFETY", ignoreCase = true) == true ->
                "The AI voice couldn't read these lines. Tap Use phone voice to listen right now."
            lastError?.message?.contains("App Check", ignoreCase = true) == true ->
                "Verification failed. Please update the app or tap Use phone voice."
            lastError?.message?.contains("quota", ignoreCase = true) == true ||
                lastError?.message?.contains("429") == true ->
                "Free AI voice limit reached for now. Tap Use phone voice to listen offline."
            else ->
                "Couldn't load the AI voice right now. Try again or tap Use phone voice."
        }
        Result.failure(IllegalStateException(friendlyMessage, lastError))
    }

    private fun extractAudioPayload(
        response: com.google.firebase.ai.type.GenerateContentResponse
    ): Pair<ByteArray, String>? {
        val parts = response.candidates
            .firstOrNull()
            ?.content
            ?.parts
            ?: return null

        val out = ByteArrayOutputStream()
        var detectedMime = "audio/l16;rate=24000"
        var foundAny = false

        for (part in parts) {
            if (part is InlineDataPart && part.mimeType.startsWith("audio/")) {
                out.write(part.inlineData)
                detectedMime = part.mimeType
                foundAny = true
            }
        }
        return if (foundAny) out.toByteArray() to detectedMime else null
    }

    private fun buildCleanScript(poem: PoemRecord, includeToneCue: Boolean): String {
        val poemText = buildString {
            if (poem.poemTitle.isNotBlank()) {
                appendLine(poem.poemTitle.trim())
                appendLine()
            }
            poem.stanzas.forEachIndexed { idx, stanza ->
                appendLine(stanza.trim())
                if (idx < poem.stanzas.lastIndex) {
                    appendLine()
                }
            }
        }.trim()

        if (!includeToneCue) return poemText

        val tone = when (PoemMood.fromNameOrDefault(poem.finalMood.ifBlank { poem.detectedMood })) {
            PoemMood.MELANCHOLIC -> "gentle and reflective"
            PoemMood.ROMANTIC -> "warm and soft"
            PoemMood.HOPEFUL -> "warm and uplifting"
            PoemMood.NOSTALGIC -> "warm and calm"
            PoemMood.SERENE -> "calm and peaceful"
            PoemMood.DEFIANT -> "clear and steady"
            PoemMood.BITTERSWEET -> "gentle and warm"
            PoemMood.JOYFUL -> "bright and cheerful"
            PoemMood.DEVOTIONAL -> "reverent, warm, and grateful"
            PoemMood.MATCH_SONG -> "warm and natural"
        }

        return "Please read this poem aloud in a $tone voice, pausing briefly between paragraphs:\n\n$poemText"
    }

    private fun ensureWavContainer(audioBytes: ByteArray, mimeType: String): ByteArray {
        if (audioBytes.size >= 12 &&
            audioBytes[0] == 'R'.code.toByte() &&
            audioBytes[1] == 'I'.code.toByte() &&
            audioBytes[2] == 'F'.code.toByte() &&
            audioBytes[3] == 'F'.code.toByte()
        ) {
            return audioBytes
        }

        val rateMatch = Regex("rate=(\\d+)", RegexOption.IGNORE_CASE).find(mimeType)
        val sampleRate = rateMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24000
        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val dataSize = audioBytes.size
        val chunkSize = 36 + dataSize

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put('R'.code.toByte()); put('I'.code.toByte()); put('F'.code.toByte()); put('F'.code.toByte())
            putInt(chunkSize)
            put('W'.code.toByte()); put('A'.code.toByte()); put('V'.code.toByte()); put('E'.code.toByte())
            put('f'.code.toByte()); put('m'.code.toByte()); put('t'.code.toByte()); put(' '.code.toByte())
            putInt(16)
            putShort(1.toShort())
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put('d'.code.toByte()); put('a'.code.toByte()); put('t'.code.toByte()); put('a'.code.toByte())
            putInt(dataSize)
        }.array()

        return header + audioBytes
    }

    private fun buildCacheFile(poem: PoemRecord, voice: RecitationVoice): File {
        val rawKey = "${TTS_MODEL_NAME}_v2|${voice.id}|${poem.poemTitle}|${poem.poemBody}|${poem.finalMood}"
        val digest = MessageDigest.getInstance("SHA-256").digest(rawKey.toByteArray())
        val hex = digest.joinToString("") { "%02x".format(it) }.take(20)
        return File(cacheDir, "poem_$hex.wav")
    }

    private fun pruneOldCacheFiles() {
        val files = cacheDir.listFiles() ?: return
        if (files.size <= 16) return
        files.sortedBy { it.lastModified() }
            .take(files.size - 12)
            .forEach { it.delete() }
    }
}
