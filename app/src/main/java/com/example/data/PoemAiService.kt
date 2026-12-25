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
   - First, honestly identify the song's natural dominant mood as `detectedMood` from this vocabulary: Melancholic, Romantic, Hopeful, Nostalgic, Serene, Defiant, Bittersweet, Joyful, Devotional.
   - If the user asks to match the song's mood (`MATCH_SONG`), set `finalMood` equal to `detectedMood` and honor that feeling fully.
   - If the user selects a specific target mood (e.g., Melancholic, Joyful, Romantic, Devotional), set `finalMood` to that mood and subtly reshape cadence, line breaks, diction, and emphasis so the same song lyrics live naturally in that emotional light.
4. Faith, Christian, Gospel & Worship songs:
   - When lyrics are Christian, gospel, hymn, or worship music (or when `Devotional` mood is chosen), write with quiet reverence, warmth, and scriptural dignity.
   - Preserve sacred names, reverent pronouns (God, Lord, Jesus, Father, Spirit, Grace, Cross, Mercy), and authentic African, Nigerian, or global praise expressions (e.g., "Fada", "Baba", "Oluwa", "Chineke", "Imela", "Eze", "Hallelujah", "Hosanna", "Amen") without replacing or diluting their meaning.
   - Shape repeated worship refrains and declarations into psalm-like, meditative stanzas rather than flattening them into generic pop imagery.
5. Poetic form: Shape clean, readable stanzas (typically 3 to 5 stanzas of 3 to 6 lines each) with deliberate punctuation (commas, em-dashes, periods) that creates natural breathing rhythm when read aloud.
6. Simple reading tips (write in plain, everyday English anyone can understand — avoid poetry jargon like meter, cadence, diction, or tercet):
   - `recitationNotes`: Give warm, simple 2-sentence advice on how to read the poem aloud — tone, pauses, and speed.
   - `pauseMarks`: Provide exactly one short, plain reading tip per stanza (same length as `stanzas`), e.g. "Read softly and pause after the last line."
   - `suggestedRate`: Number between 0.78 and 1.06 suited to the mood.
   - `suggestedPitch`: Number between 0.90 and 1.06 suited to the mood.
   - `repetitionNote`: One short, plain sentence explaining how you cleaned up repeated choruses or lines.
"""

class PoemAiService {
    private val poemSchema = Schema.obj(
        properties = mapOf(
            "poemTitle" to Schema.string(description = "An evocative poetic title inspired by the song (3 to 8 words)."),
            "detectedMood" to Schema.enumeration(
                values = listOf(
                    "Melancholic", "Romantic", "Hopeful", "Nostalgic",
                    "Serene", "Defiant", "Bittersweet", "Joyful", "Devotional"
                ),
                description = "The primary mood naturally present in the original song lyrics."
            ),
            "finalMood" to Schema.enumeration(
                values = listOf(
                    "Melancholic", "Romantic", "Hopeful", "Nostalgic",
                    "Serene", "Defiant", "Bittersweet", "Joyful", "Devotional"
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

    private val editSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(description = "A short, friendly 1-2 sentence reply in plain everyday English explaining what you changed."),
            "poemTitle" to Schema.string(description = "The updated poem title (keep the existing title unless asked to change it)."),
            "detectedMood" to Schema.enumeration(
                values = listOf(
                    "Melancholic", "Romantic", "Hopeful", "Nostalgic",
                    "Serene", "Defiant", "Bittersweet", "Joyful", "Devotional"
                ),
                description = "The original song's mood."
            ),
            "finalMood" to Schema.enumeration(
                values = listOf(
                    "Melancholic", "Romantic", "Hopeful", "Nostalgic",
                    "Serene", "Defiant", "Bittersweet", "Joyful", "Devotional"
                ),
                description = "The mood of the updated poem."
            ),
            "poeticForm" to Schema.string(description = "Style of the poem (e.g. Classic, Free Style, Chorus Repeat, Short & Simple)."),
            "stanzas" to Schema.array(
                items = Schema.string(description = "A single section with individual lines separated by \\n."),
                description = "Ordered list of 1 to 12 sections forming the updated poem."
            ),
            "repetitionNote" to Schema.string(description = "One short plain sentence about the edit."),
            "recitationNotes" to Schema.string(description = "Simple 1-2 sentence advice on how to read the poem aloud."),
            "pauseMarks" to Schema.array(
                items = Schema.string(description = "Short plain reading tip for each section."),
                description = "One tip per section."
            ),
            "suggestedRate" to Schema.double(description = "Recommended speed between 0.78 and 1.06."),
            "suggestedPitch" to Schema.double(description = "Recommended pitch between 0.90 and 1.06."),
        )
    )

    private val primaryEditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = editSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = content {
                text("You are a friendly, helpful poem editor inside Cadence. Revise the user's current poem based strictly on what they ask, keeping lines they didn't ask to change intact whenever possible. Respect sacred names, faith themes, and cultural praise words (e.g., Fada, Baba, Oluwa, Chineke) when editing Christian or gospel poems. Write your reply and notes in simple, everyday English with no jargon.")
            },
        )
    }

    private val fallbackEditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = editSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text("You are a friendly, helpful poem editor inside Cadence. Revise the user's current poem based strictly on what they ask, keeping lines they didn't ask to change intact whenever possible. Respect sacred names, faith themes, and cultural praise words (e.g., Fada, Baba, Oluwa, Chineke) when editing Christian or gospel poems. Write your reply and notes in simple, everyday English with no jargon.")
            },
        )
    }

    private val checkSchema = Schema.obj(
        properties = mapOf(
            "looksGood" to Schema.boolean(description = "True if there are no clear spelling mistakes, typos, or accidental errors."),
            "summary" to Schema.string(description = "One short friendly sentence summarizing the check."),
            "suggestions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "target" to Schema.enumeration(
                            values = listOf("title", "body"),
                            description = "Whether the text appears in the poem title or poem body."
                        ),
                        "originalText" to Schema.string(description = "Exact short word or phrase as it currently appears in the poem (1 to 8 words)."),
                        "suggestedText" to Schema.string(description = "The corrected spelling or phrasing to replace originalText."),
                        "reason" to Schema.string(description = "Very short plain label such as 'Spelling', 'Typo', or 'Clarity' (2 to 6 words)."),
                    )
                ),
                description = "0 to 5 separate optional fixes, one item per typo/issue so the user can accept or ignore each one individually."
            ),
        )
    )

    private val checkModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = checkSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text("You are a gentle proofreader. Check a user's poem for clear spelling mistakes, accidental typos, or confusing wording while respecting intentional creative choices. Return each mistake as its own separate entry in `suggestions` with exact `originalText` copied verbatim from the poem and `suggestedText` as the clean replacement. If there are no real mistakes, set looksGood=true and leave suggestions empty.")
            },
        )
    }

    private val songRecognitionSchema = Schema.obj(
        properties = mapOf(
            "found" to Schema.boolean(description = "True if you recognize a song playing OR if the user spoke a song title or lyrics clearly."),
            "songTitle" to Schema.string(description = "The recognized or spoken song title (empty if not found)."),
            "artist" to Schema.string(description = "The original artist name if known (empty if unknown)."),
            "heardLyrics" to Schema.string(description = "A short snippet of lyrics or words heard in the clip."),
            "confidence" to Schema.enumeration(
                values = listOf("high", "medium", "low"),
                description = "How sure you are about the match."
            ),
            "note" to Schema.string(description = "Short friendly plain-English message if unsure or noisy."),
        )
    )

    private val primaryAudioModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = songRecognitionSchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = content {
                text("You are a song finder. Listen carefully to the audio clip. It may be a song playing from a speaker, someone singing/humming, or someone speaking a song title/artist/lyrics aloud. Identify the exact official song title and original artist if you can tell. Do not guess wildly if the clip is silent or pure noise; set found=false with a friendly short note.")
            },
        )
    }

    private val searchIntentSchema = Schema.obj(
        properties = mapOf(
            "queries" to Schema.array(
                items = Schema.string(description = "A clean 'Song Title Artist' search query for iTunes/LRCLIB."),
                description = "Up to 3 best real song search queries matching the user's intent, ordered most likely first."
            ),
        )
    )

    private val primarySearchIntentModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = searchIntentSchema
                maxOutputTokens = 512
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = content {
                text(
                    "You are a smart music search helper. Given a user's rough song search — which may include misspellings, remembered lyric fragments (e.g. 'she used to meet me' -> 'Eastside benny blanco Halsey'), plain-English spellings, or Nigerian/African English and accent spellings (e.g. 'fada' <-> 'Fada'/'Father', 'oluwa', 'gospel worship') — return up to 3 likely real song queries as 'Song Title Artist' (or exact styled title). Include Christian/gospel/worship songs whenever the words hint at faith, God, Father, Fada, or praise. If unsure, suggest the closest well-known original songs. Never invent fake songs."
                )
            },
        )
    }

    private val fallbackSearchIntentModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = searchIntentSchema
                maxOutputTokens = 512
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text(
                    "You are a smart music search helper. Given a user's rough song search — which may include misspellings, remembered lyric fragments, plain-English spellings, or Nigerian/African English and accent spellings (e.g. 'fada' <-> 'Fada'/'Father', 'oluwa', 'gospel worship') — return up to 3 likely real song queries as 'Song Title Artist' (or exact styled title). Include Christian/gospel/worship songs whenever the words hint at faith, God, Father, Fada, or praise. Never invent fake songs."
                )
            },
        )
    }

    private val fallbackAudioModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = songRecognitionSchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text("You are a song finder. Listen carefully to the audio clip. It may be a song playing from a speaker, someone singing/humming, or someone speaking a song title/artist/lyrics aloud. Identify the exact official song title and original artist if you can tell. Do not guess wildly if the clip is silent or pure noise; set found=false with a friendly short note.")
            },
        )
    }

    suspend fun editPoemWithChat(
        poem: PoemRecord,
        instruction: String,
    ): PoemEditResponse {
        val prompt = buildString {
            appendLine("Current poem title: ${poem.poemTitle}")
            appendLine("Original song: ${poem.songTitle}" + if (poem.artist.isNotBlank()) " by ${poem.artist}" else "")
            appendLine("Current mood: ${poem.finalMood.ifBlank { poem.detectedMood }}")
            appendLine("Current style: ${poem.poeticForm}")
            appendLine()
            appendLine("Current poem:")
            appendLine(poem.stanzas.joinToString("\n\n"))
            appendLine()
            appendLine("User request: ${instruction.trim()}")
        }

        val jsonText = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val buf = StringBuilder()
                primaryEditModel.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { buf.append(it) }
                }
                buf.toString()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary edit model timed out; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val buf = StringBuilder()
                fallbackEditModel.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { buf.append(it) }
                }
                buf.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary edit model transient failure; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val buf = StringBuilder()
                fallbackEditModel.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { buf.append(it) }
                }
                buf.toString()
            }
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("The AI returned an empty response. Please try again.")
        }

        val json = JSONObject(jsonText)
        val reply = json.optString("reply", "Done — I updated your poem.").trim()
            .ifBlank { "Done — I updated your poem." }
        val draft = parsePoemJson(jsonText)
        return PoemEditResponse(reply = reply, draft = draft)
    }

    suspend fun checkManualPoemEdit(
        songTitle: String,
        poemTitle: String,
        stanzas: List<String>,
    ): ManualCheckResult {
        val prompt = buildString {
            appendLine("Original song: $songTitle")
            appendLine("Poem title: $poemTitle")
            appendLine()
            appendLine("Poem:")
            appendLine(stanzas.joinToString("\n\n"))
        }

        val jsonText = withTimeout(25_000L) {
            val buf = StringBuilder()
            checkModel.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buf.append(it) }
            }
            buf.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Couldn't run the quick check right now.")
        }

        val json = JSONObject(jsonText)
        val looksGood = json.optBoolean("looksGood", true)
        val fullBody = stanzas.joinToString("\n\n")
        val suggestionsArr = json.optJSONArray("suggestions")
        val suggestions = buildList {
            if (suggestionsArr != null) {
                for (i in 0 until suggestionsArr.length()) {
                    val obj = suggestionsArr.optJSONObject(i) ?: continue
                    val target = obj.optString("target", "body").trim().lowercase()
                    val orig = obj.optString("originalText", "").trim()
                    val repl = obj.optString("suggestedText", "").trim()
                    val reason = obj.optString("reason", "Spelling").trim().ifBlank { "Suggestion" }
                    if (orig.isEmpty() || repl.isEmpty() || orig == repl) continue
                    // Only keep suggestions whose exact snippet actually exists in the poem
                    val exists = if (target == "title") {
                        poemTitle.contains(orig, ignoreCase = true)
                    } else {
                        fullBody.contains(orig, ignoreCase = true)
                    }
                    if (!exists) continue
                    add(
                        PoemCheckSuggestion(
                            id = "${target}_${i}_${orig.hashCode()}",
                            target = if (target == "title") "title" else "body",
                            originalText = orig,
                            suggestedText = repl,
                            reason = reason,
                        )
                    )
                }
            }
        }
        val cleanLooksGood = looksGood || suggestions.isEmpty()
        val defaultSummary = if (cleanLooksGood) {
            "Everything looks great!"
        } else if (suggestions.size == 1) {
            "Found 1 quick suggestion:"
        } else {
            "Found ${suggestions.size} quick suggestions:"
        }
        val summary = json.optString("summary", defaultSummary).trim().ifBlank { defaultSummary }

        return ManualCheckResult(
            looksGood = cleanLooksGood,
            summary = if (cleanLooksGood) "Everything looks great!" else summary,
            suggestions = suggestions,
        )
    }

    suspend fun identifySongFromAudio(
        audioBytes: ByteArray,
        mimeType: String = "audio/mp4",
    ): SongRecognitionResult {
        val promptContent = content {
            inlineData(audioBytes, mimeType)
            text(
                "Listen to this audio clip. If a song is playing, sung, or someone says a song title, artist, or lyrics, identify the song title and original artist."
            )
        }

        val jsonText = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val buf = StringBuilder()
                primaryAudioModel.generateContentStream(promptContent).collect { chunk ->
                    chunk.text?.let { buf.append(it) }
                }
                buf.toString()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary audio model timed out; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val buf = StringBuilder()
                fallbackAudioModel.generateContentStream(promptContent).collect { chunk ->
                    chunk.text?.let { buf.append(it) }
                }
                buf.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary audio model hit transient error; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val buf = StringBuilder()
                fallbackAudioModel.generateContentStream(promptContent).collect { chunk ->
                    chunk.text?.let { buf.append(it) }
                }
                buf.toString()
            }
        }

        if (jsonText.isBlank()) {
            return SongRecognitionResult(
                found = false,
                songTitle = "",
                artist = "",
                heardLyrics = "",
                confidence = "low",
                note = "Couldn't hear a song clearly. Try again closer to the music.",
            )
        }

        val json = JSONObject(jsonText)
        val songTitle = json.optString("songTitle", "").trim()
        val artist = json.optString("artist", "").trim()
        val heardLyrics = json.optString("heardLyrics", "").trim()
        val confidence = json.optString("confidence", "low").trim().lowercase()
        val found = json.optBoolean("found", false) && (songTitle.isNotBlank() || heardLyrics.length >= 12)
        val note = json.optString("note", "").trim().ifBlank {
            if (found) "" else "Couldn't recognize that song. Try holding closer or saying the title."
        }

        return SongRecognitionResult(
            found = found,
            songTitle = songTitle,
            artist = artist,
            heardLyrics = heardLyrics,
            confidence = confidence,
            note = note,
        )
    }

    suspend fun resolveSongSearchIntent(
        query: String,
        artistHint: String = "",
    ): List<String> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        val prompt = buildString {
            appendLine("User searched for: \"$clean\"")
            if (artistHint.isNotBlank()) {
                appendLine("Artist hint: \"${artistHint.trim()}\"")
            }
            appendLine("Return up to 3 likely real original song search queries (exact title + artist, handling typos, lyric fragments, or accent/dialect spellings like 'fada' vs 'father').")
        }

        return try {
            val jsonText = try {
                withTimeout(12_000L) {
                    val buf = StringBuilder()
                    primarySearchIntentModel.generateContentStream(prompt).collect { chunk ->
                        chunk.text?.let { buf.append(it) }
                    }
                    buf.toString()
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary search intent model timed out; falling back", e)
                withTimeout(15_000L) {
                    val buf = StringBuilder()
                    fallbackSearchIntentModel.generateContentStream(prompt).collect { chunk ->
                        chunk.text?.let { buf.append(it) }
                    }
                    buf.toString()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) throw e
                Log.w(TAG, "Primary search intent model hit transient error; falling back", e)
                withTimeout(15_000L) {
                    val buf = StringBuilder()
                    fallbackSearchIntentModel.generateContentStream(prompt).collect { chunk ->
                        chunk.text?.let { buf.append(it) }
                    }
                    buf.toString()
                }
            }

            if (jsonText.isBlank()) return emptyList()
            val arr = JSONObject(jsonText).optJSONArray("queries") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val q = arr.optString(i).trim()
                    if (q.length >= 2 && !q.equals(clean, ignoreCase = true) && none { it.equals(q, ignoreCase = true) }) {
                        add(q)
                    }
                    if (size >= 3) break
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Search intent lookup skipped", e)
            emptyList()
        }
    }
}

data class PoemEditResponse(
    val reply: String,
    val draft: GeneratedPoemDraft,
)

data class PoemCheckSuggestion(
    val id: String,
    val target: String,
    val originalText: String,
    val suggestedText: String,
    val reason: String,
)

data class ManualCheckResult(
    val looksGood: Boolean,
    val summary: String,
    val suggestions: List<PoemCheckSuggestion>,
)

data class SongRecognitionResult(
    val found: Boolean,
    val songTitle: String,
    val artist: String,
    val heardLyrics: String,
    val confidence: String,
    val note: String,
)
