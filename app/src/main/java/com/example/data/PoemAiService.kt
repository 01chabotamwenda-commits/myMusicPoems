package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "PoemAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val POET_SYSTEM_INSTRUCTION = """
You are Cadence, a master literary editor and spoken-word poetry coach who reveals the hidden poem inside song lyrics.

CORE CRAFT PRINCIPLES:
1. Respect the song's heart: Do NOT throw away the songwriter's voice or invent an unrelated story. Reuse, preserve, and lovingly refine the song's own images, lines, metaphors, and emotional core so the listener still recognizes their favorite song — elevated into a cohesive, moving poem.
2. Transform repetition gracefully: Songs rely on repeated choruses, hooks, and chants. Never copy-paste the same chorus verbatim three times. Instead, distill repeated lines into evocative imagery, let the strongest phrase appear once as an anchor or at most twice as a haunting refrain/echo, and smooth filler vocalizations ("oh", "yeah", "la la") unless one brief sigh serves the verse.
3. Mood fidelity & shaping:
   - First, honestly identify the song's natural dominant mood as `detectedMood` from this vocabulary: Melancholic, Romantic, Hopeful, Nostalgic, Serene, Defiant, Bittersweet, Joyful.
   - If the user asks to match the song's mood (`MATCH_SONG`), set `finalMood` equal to `detectedMood` and honor that feeling fully.
   - If the user selects a specific target mood (e.g., Melancholic, Joyful, Romantic), set `finalMood` to that mood and subtly reshape cadence, line breaks, diction, and emphasis so the same song lyrics live naturally in that emotional light.
4. Poetic form: Shape clean, readable stanzas (typically 3 to 5 stanzas of 3 to 6 lines each) with deliberate punctuation (commas, em-dashes, periods) that creates natural breathing rhythm when read aloud.
5. Spoken-word recitation coaching:
   - `recitationNotes`: Give warm, practical 2–3 sentence guidance on how to read the poem aloud — voice texture, breath, emotional turn, and pacing.
   - `pauseMarks`: Provide exactly one short delivery cue per stanza (same length as `stanzas`), e.g. "Hushed and unhurried; pause softly after 'cedar door'".
   - `suggestedRate`: Number between 0.75 and 1.08 suited to the mood (slower for Melancholic/Serene/Nostalgic, slightly brisker for Joyful/Defiant).
   - `suggestedPitch`: Number between 0.88 and 1.08 suited to the mood.
   - `repetitionNote`: One clear, friendly sentence telling the user how you handled the song's repeated hooks/choruses.
"""

class PoemAiService {
    private val poemSchema = Schema.obj(
        properties = mapOf(
            "poemTitle" to Schema.string(description = "An evocative poetic title inspired by the song (3 to 8 words)."),
            "detectedMood" to Schema.enumeration(
                values = listOf(
                    "Melancholic", "Romantic", "Hopeful", "Nostalgic",
                    "Serene", "Defiant", "Bittersweet", "Joyful"
                ),
                description = "The primary mood naturally present in the original song lyrics."
            ),
            "finalMood" to Schema.enumeration(
                values = listOf(
                    "Melancholic", "Romantic", "Hopeful", "Nostalgic",
                    "Serene", "Defiant", "Bittersweet", "Joyful"
                ),
                description = "The mood realized in the resulting poem."
            ),
            "poeticForm" to Schema.string(description = "Name of the poetic form used (e.g. Lyric Stanzas, Free Verse, Refrain & Echo, Minimalist)."),
            "stanzas" to Schema.array(
                items = Schema.string(description = "A single stanza with individual lines separated by newline characters (\\n)."),
                description = "Ordered list of 2 to 8 stanzas forming the complete poem."
            ),
            "repetitionNote" to Schema.string(description = "A concise sentence explaining how repeated lyrics or choruses were refined into poetic structure."),
            "recitationNotes" to Schema.string(description = "Warm 2 to 3 sentence guidance explaining how to read this poem aloud."),
            "pauseMarks" to Schema.array(
                items = Schema.string(description = "Short delivery cue for the matching stanza (under 14 words)."),
                description = "One delivery cue per stanza, matching the order and count of stanzas."
            ),
            "suggestedRate" to Schema.double(description = "Recommended Text-to-Speech rate between 0.72 and 1.10."),
            "suggestedPitch" to Schema.double(description = "Recommended Text-to-Speech pitch between 0.86 and 1.10."),
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = poemSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = buildConfig(level),
            systemInstruction = content { text(POET_SYSTEM_INSTRUCTION) },
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun craftPoemFromLyrics(
        songTitle: String,
        artist: String,
        lyrics: String,
        selectedMoodId: String,
        preferredForm: PoeticForm,
    ): GeneratedPoemDraft {
        val moodInstruction = if (selectedMoodId == MOOD_MATCH_SONG) {
            "Match the song's natural mood automatically."
        } else {
            "Shape the poem toward the mood: $selectedMoodId."
        }
        val formInstruction = if (preferredForm == PoeticForm.AUTO) {
            "Choose whichever poetic form best serves the lyrics' natural rhythm."
        } else {
            "Use the poetic form: ${preferredForm.label} (${preferredForm.hint})."
        }

        val prompt = buildString {
            appendLine("Transform the following song lyrics into a refined, readable, emotionally resonant poem.")
            appendLine("Song title: ${songTitle.trim().ifBlank { "Untitled Song" }}")
            if (artist.isNotBlank()) {
                appendLine("Artist: ${artist.trim()}")
            }
            appendLine("Mood instruction: $moodInstruction")
            appendLine("Form instruction: $formInstruction")
            appendLine()
            appendLine("Lyrics:")
            appendLine(lyrics.trim().take(12000))
        }

        val jsonText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("The AI returned an empty response. Please try again.")
        }

        return parsePoemJson(jsonText)
    }

    private fun parsePoemJson(rawJson: String): GeneratedPoemDraft {
        val json = JSONObject(rawJson)
        val poemTitle = json.optString("poemTitle", "Untitled Verse").trim().ifBlank { "Untitled Verse" }
        val detectedMood = json.optString("detectedMood", "Nostalgic").trim().ifBlank { "Nostalgic" }
        val finalMood = json.optString("finalMood", detectedMood).trim().ifBlank { detectedMood }
        val poeticForm = json.optString("poeticForm", "Lyric Stanzas").trim().ifBlank { "Lyric Stanzas" }

        val stanzasArray = json.optJSONArray("stanzas")
        val stanzas = buildList {
            if (stanzasArray != null) {
                for (i in 0 until stanzasArray.length()) {
                    val stanza = stanzasArray.optString(i).trim()
                    if (stanza.isNotEmpty()) add(stanza)
                }
            }
        }
        if (stanzas.isEmpty()) {
            throw IllegalStateException("Could not shape valid stanzas from those lyrics. Please try again.")
        }

        val pauseMarksArray = json.optJSONArray("pauseMarks")
        val pauseMarks = buildList {
            if (pauseMarksArray != null) {
                for (i in 0 until pauseMarksArray.length()) {
                    val mark = pauseMarksArray.optString(i).trim()
                    if (mark.isNotEmpty()) add(mark)
                }
            }
        }

        val repetitionNote = json.optString("repetitionNote", "").trim()
        val recitationNotes = json.optString("recitationNotes", "").trim()
        val suggestedRate = json.optDouble("suggestedRate", 0.88).let {
            if (it.isNaN()) 0.88 else it.coerceIn(0.65, 1.25)
        }
        val suggestedPitch = json.optDouble("suggestedPitch", 0.96).let {
            if (it.isNaN()) 0.96 else it.coerceIn(0.75, 1.20)
        }

        return GeneratedPoemDraft(
            poemTitle = poemTitle,
            detectedMood = detectedMood,
            finalMood = finalMood,
            poeticForm = poeticForm,
            stanzas = stanzas,
            repetitionNote = repetitionNote,
            recitationNotes = recitationNotes,
            pauseMarks = pauseMarks,
            suggestedRate = suggestedRate,
            suggestedPitch = suggestedPitch,
        )
    }
}
