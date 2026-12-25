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

enum class RecitationVoice(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val isAiVoice: Boolean = true,
) {
    AOEDE("Aoede", "Aoede", "Warm & lyrical"),
    ENCELADUS("Enceladus", "Enceladus", "Breathy & intimate"),
    KORE("Kore", "Kore", "Clear & poised"),
    CHARON("Charon", "Charon", "Deep & resonant"),
    PUCK("Puck", "Puck", "Bright & lively"),
    DEVICE("device", "Device", "Offline fallback", isAiVoice = false);

    companion object {
        fun fromId(id: String?): RecitationVoice? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) }

        fun recommendedForMood(moodName: String): RecitationVoice =
            when (PoemMood.fromNameOrDefault(moodName)) {
                PoemMood.ROMANTIC, PoemMood.NOSTALGIC -> AOEDE
                PoemMood.MELANCHOLIC, PoemMood.SERENE -> ENCELADUS
                PoemMood.DEFIANT -> CHARON
                PoemMood.JOYFUL, PoemMood.HOPEFUL -> PUCK
                PoemMood.BITTERSWEET, PoemMood.MATCH_SONG -> KORE
            }
    }
}

/**
 * Generates expressive, human-sounding poetry recitation audio using Firebase AI Logic
 * (gemini-3.1-flash-tts-preview — free tier, no billing required) and caches WAV files locally.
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
            return@withContext Result.failure(IllegalArgumentException("Device voice selected"))
        }

        val cacheFile = buildCacheFile(poem, voice)
        if (cacheFile.exists() && cacheFile.length() > 1000L) {
            return@withContext Result.success(cacheFile)
        }

        try {
            val model = Firebase.ai.generativeModel(
                modelName = TTS_MODEL_NAME,
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(voice = Voice(voice.id))
                },
            )

            val script = buildExpressiveScript(poem)

            val audioBytesAndMime = withTimeout(TTS_TIMEOUT_MS) {
                val response = model.generateContent(script)
                extractAudioPayload(response)
            }

            if (audioBytesAndMime == null || audioBytesAndMime.first.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("AI voice returned no audio. Try again or switch to Device voice.")
                )
            }

            val (rawBytes, mimeType) = audioBytesAndMime
            val wavBytes = ensureWavContainer(rawBytes, mimeType)
            cacheFile.writeBytes(wavBytes)
            pruneOldCacheFiles()
            Result.success(cacheFile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini TTS synthesis failed for voice=${voice.id}", e)
            Result.failure(e)
        }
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

    private fun buildExpressiveScript(poem: PoemRecord): String {
        val mood = poem.finalMood.ifBlank { poem.detectedMood }.ifBlank { "warm" }
        val direction = poem.recitationNotes.ifBlank {
            "Read aloud as an intimate spoken-word poem with natural breathing, warmth, and unhurried pauses between stanzas."
        }
        return buildString {
            appendLine("Read ONLY the poem title and stanzas below aloud. Do NOT read stage directions, headers, or instructions.")
            appendLine("Performance style: $mood. $direction")
            appendLine("Pause naturally after punctuation and leave a gentle, reflective breath between stanzas.")
            appendLine()
            appendLine(poem.poemTitle)
            appendLine()
            poem.stanzas.forEachIndexed { idx, stanza ->
                val cue = poem.pauseMarks.getOrNull(idx)
                if (!cue.isNullOrBlank()) {
                    appendLine("[$cue]")
                }
                appendLine(stanza)
                if (idx < poem.stanzas.lastIndex) {
                    appendLine()
                }
            }
        }.trim()
    }

    private fun ensureWavContainer(audioBytes: ByteArray, mimeType: String): ByteArray {
        // Already RIFF/WAVE?
        if (audioBytes.size >= 12 &&
            audioBytes[0] == 'R'.code.toByte() &&
            audioBytes[1] == 'I'.code.toByte() &&
            audioBytes[2] == 'F'.code.toByte() &&
            audioBytes[3] == 'F'.code.toByte()
        ) {
            return audioBytes
        }

        // Parse sample rate from mimeType like "audio/L16;codec=pcm;rate=24000"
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
            putInt(16) // PCM subchunk size
            putShort(1.toShort()) // PCM format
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
        val rawKey = "${TTS_MODEL_NAME}|${voice.id}|${poem.poemTitle}|${poem.poemBody}|${poem.finalMood}"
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
