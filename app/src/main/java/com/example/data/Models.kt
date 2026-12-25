package com.example.data

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.MoodBittersweet
import com.example.ui.theme.MoodDefiant
import com.example.ui.theme.MoodDevotional
import com.example.ui.theme.MoodHopeful
import com.example.ui.theme.MoodJoyful
import com.example.ui.theme.MoodMelancholic
import com.example.ui.theme.MoodNostalgic
import com.example.ui.theme.MoodRomantic
import com.example.ui.theme.MoodSerene
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val MOOD_MATCH_SONG = "MATCH_SONG"

enum class PoemMood(
    val id: String,
    val label: String,
    val guidance: String,
    val color: Color,
) {
    MATCH_SONG(
        id = MOOD_MATCH_SONG,
        label = "Match song",
        guidance = "Keeps the song's natural feeling.",
        color = MoodNostalgic,
    ),
    MELANCHOLIC(
        id = "Melancholic",
        label = "Sad",
        guidance = "Quiet, gentle, and heartfelt.",
        color = MoodMelancholic,
    ),
    ROMANTIC(
        id = "Romantic",
        label = "Romantic",
        guidance = "Warm, close, and loving.",
        color = MoodRomantic,
    ),
    HOPEFUL(
        id = "Hopeful",
        label = "Hopeful",
        guidance = "Brighter lines that look ahead.",
        color = MoodHopeful,
    ),
    NOSTALGIC(
        id = "Nostalgic",
        label = "Nostalgic",
        guidance = "Warm memories of the past.",
        color = MoodNostalgic,
    ),
    SERENE(
        id = "Serene",
        label = "Calm",
        guidance = "Soft, peaceful, and relaxed.",
        color = MoodSerene,
    ),
    DEFIANT(
        id = "Defiant",
        label = "Strong",
        guidance = "Bold, confident, and steady.",
        color = MoodDefiant,
    ),
    BITTERSWEET(
        id = "Bittersweet",
        label = "Bittersweet",
        guidance = "A mix of happy and sad feelings.",
        color = MoodBittersweet,
    ),
    JOYFUL(
        id = "Joyful",
        label = "Happy",
        guidance = "Light, warm, and upbeat.",
        color = MoodJoyful,
    ),
    DEVOTIONAL(
        id = "Devotional",
        label = "Prayerful",
        guidance = "Reverent, grateful, and faithful.",
        color = MoodDevotional,
    );

    companion object {
        fun fromNameOrDefault(raw: String): PoemMood {
            return entries.firstOrNull {
                it.id.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true)
            } ?: NOSTALGIC
        }

        val selectableMoods: List<PoemMood> = entries
        val reshapeMoods: List<PoemMood> = entries.filter { it != MATCH_SONG }
    }
}

enum class PoeticForm(val label: String, val hint: String) {
    AUTO("Auto", "Best fit for the song"),
    LYRIC_STANZAS("Classic", "Neat, even poem blocks"),
    FREE_VERSE("Free Style", "Natural flowing lines"),
    REFRAIN_ECHO("Chorus Repeat", "Keeps the main hook as a soft echo"),
    ELEGY("Short & Simple", "Fewer lines, straight to the heart"),
}

@Keep
@IgnoreExtraProperties
data class PoemRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val songTitle: String = "",
    val artist: String = "",
    val originalLyrics: String = "",
    val poemTitle: String = "",
    val detectedMood: String = "",
    val selectedMood: String = MOOD_MATCH_SONG,
    val finalMood: String = "",
    val poeticForm: String = "",
    val poemBody: String = "",
    val stanzas: List<String> = emptyList(),
    val repetitionNote: String = "",
    val recitationNotes: String = "",
    val pauseMarks: List<String> = emptyList(),
    val suggestedRate: Double = 0.90,
    val suggestedPitch: Double = 0.98,
    val liked: Boolean = false,
    val bookmarked: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val moodDisplay: PoemMood
        get() = PoemMood.fromNameOrDefault(finalMood.ifBlank { detectedMood })

    val isMoodShaped: Boolean
        get() = selectedMood != MOOD_MATCH_SONG &&
            !selectedMood.equals(detectedMood, ignoreCase = true)
}

data class GeneratedPoemDraft(
    val poemTitle: String,
    val detectedMood: String,
    val finalMood: String,
    val poeticForm: String,
    val stanzas: List<String>,
    val repetitionNote: String,
    val recitationNotes: String,
    val pauseMarks: List<String>,
    val suggestedRate: Double,
    val suggestedPitch: Double,
) {
    val poemBody: String
        get() = stanzas.joinToString("\n\n")
}

data class SampleSong(
    val title: String,
    val artist: String,
    val moodHint: String,
    val lyrics: String,
)

/**
 * Original sample song snippets crafted specifically for trying Cadence on first launch.
 */
val SampleSongs: List<SampleSong> = listOf(
    SampleSong(
        title = "Harbor Lanterns",
        artist = "Original Demo Verse",
        moodHint = "Nostalgic",
        lyrics = """
            Golden light folds across the bay
            I kept your jacket by the cedar door
            The ferries fold their wings for night
            And still I listen for the oar

            Hold the lantern, hold the lantern
            Till the harbor knows our name
            Hold the lantern, hold the lantern
            Even silence keeps the flame

            Salt on the windows, tea gone cold
            We counted buoys like passing years
            You said the tide returns what's owed
            I watched it carry out our fears

            Hold the lantern, hold the lantern
            Till the harbor knows our name
            Hold the lantern, hold the lantern
            Even silence keeps the flame
        """.trimIndent(),
    ),
    SampleSong(
        title = "First Train East",
        artist = "Original Demo Verse",
        moodHint = "Hopeful",
        lyrics = """
            Blue station clock strikes half past five
            The coffee steams against the glass
            Every bruise I carried here
            Looks smaller through the morning mist

            Keep on moving, keep on moving
            Morning opens wide and bright
            Keep on moving, keep on moving
            Nothing lost stays out of sight

            Steel rails hum a quiet hymn
            Past orchards waking row by row
            I don't know where the tracks will bend
            Only that I'm glad to go
        """.trimIndent(),
    ),
    SampleSong(
        title = "Glass Rain",
        artist = "Original Demo Verse",
        moodHint = "Melancholic",
        lyrics = """
            Rain writes letters on my sleeve
            Your chair still faces toward the street
            Half a promise in a cup
            Slowly cooling at my feet

            Why did we say nothing, say nothing
            When the clock was loud between us
            Why did we say nothing, say nothing
            With a whole sky left to keep us

            Every song plays back in slow
            Like footprints fading in the lane
            I fold the evening into gray
            And learn to spell your name in rain
        """.trimIndent(),
    ),
    SampleSong(
        title = "Morning Grace",
        artist = "Original Demo Verse",
        moodHint = "Devotional",
        lyrics = """
            Before the sun has climbed the hill
            Your mercy waits outside my door
            When every plan I made fell still
            You held me closer than before

            Lord You are faithful, Lord You are good
            Through every valley, through the night
            Lord You are faithful, Lord You are good
            You turn my shadows into light

            No storm can steal the peace You give
            No quiet tear goes unseen here
            With open hands I rise to live
            And thank You for another year
        """.trimIndent(),
    ),
)

fun PoemRecord.toShareableText(): String {
    val origin = if (artist.isNotBlank()) "From \"$songTitle\" by $artist" else "From \"$songTitle\""
    return buildString {
        appendLine(poemTitle)
        appendLine(origin)
        appendLine("Mood: $finalMood · Form: $poeticForm")
        appendLine()
        appendLine(poemBody)
        appendLine()
        appendLine("— Shaped with Cadence")
    }.trim()
}
