package com.example

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.audio.ListenRecorderState
import com.example.audio.RecitationState
import com.example.audio.RecitationStatus
import com.example.audio.RecitationVoice
import com.example.audio.SongPreviewState
import com.example.data.LyricsSearchResult
import com.example.data.ManualCheckResult
import com.example.data.PoemCheckSuggestion
import com.example.data.PoemRecord
import com.example.ui.AnthologyFilterState
import com.example.ui.AnthologyUiState
import com.example.ui.CraftUiState
import com.example.ui.EditChatMessage
import com.example.ui.EditMode
import com.example.ui.EditUiState
import com.example.ui.LyricsSearchUiState
import com.example.ui.ManualCheckUiState
import com.example.ui.SongListenUiState
import com.example.ui.StudioFormState
import com.example.ui.screens.AnthologyScreen
import com.example.ui.screens.EditPoemScreen
import com.example.ui.screens.ReadingRoomScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.CadenceTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class CadenceScreensRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val samplePoem = PoemRecord(
        id = "poem_1",
        userId = "user_1",
        songTitle = "Love in the Dark",
        artist = "Adele",
        originalLyrics = "Take your eyes off of me so I can leave",
        poemTitle = "Echoes in the Shadow",
        detectedMood = "Melancholic",
        finalMood = "Nostalgic",
        poeticForm = "Classic",
        poemBody = "Take your eyes off of me\nSo I can finally leave.",
        stanzas = listOf("Take your eyes off of me\nSo I can finally leave."),
        liked = false,
        bookmarked = true,
    )

    private val otherPoem = PoemRecord(
        id = "poem_2",
        userId = "user_1",
        songTitle = "Yellow",
        artist = "Coldplay",
        originalLyrics = "Look at the stars",
        poemTitle = "All Golden Skies",
        detectedMood = "Romantic",
        finalMood = "Hopeful",
        poeticForm = "Free Style",
        poemBody = "Look at the stars,\nHow they shine for you.",
        stanzas = listOf("Look at the stars,\nHow they shine for you."),
        liked = true,
        bookmarked = false,
    )

    @Test
    fun editScreen_whenNoPoem_showsGatedEmptyState() {
        var createClicked = false
        var anthologyClicked = false

        composeTestRule.setContent {
            CadenceTheme(darkTheme = true) {
                EditPoemScreen(
                    editablePoem = null,
                    pendingAiPreview = null,
                    isPreviewPlaying = false,
                    editMode = EditMode.ASK_AI,
                    chatMessages = emptyList(),
                    editState = EditUiState.Idle,
                    manualCheckState = ManualCheckUiState.Idle,
                    canUndo = false,
                    onEditModeChange = {},
                    onSendMessage = {},
                    onDismissEditError = {},
                    onApplyAiPreview = {},
                    onDiscardAiPreview = {},
                    onTogglePreviewRead = {},
                    onSaveManualEdit = { _, _ -> },
                    onApplySuggestion = {},
                    onDiscardSuggestion = {},
                    onDismissManualCheck = {},
                    onUndo = {},
                    onReadPoem = {},
                    onGoToCreate = { createClicked = true },
                    onGoToSaved = { anthologyClicked = true },
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Make a poem first").assertIsDisplayed()
        composeTestRule.onNodeWithTag("edit_empty_create_button").performClick()
        composeTestRule.onNodeWithTag("edit_empty_saved_button").performClick()

        assertTrue(createClicked)
        assertTrue(anthologyClicked)
    }

    @Test
    fun editScreen_askAi_showsDraftPreviewAndHandlesApplyDiscardAndInputHeight() {
        var applied = false
        var discarded = false
        var readToggled = false
        val preview = samplePoem.copy(
            poemTitle = "Quiet Departure",
            stanzas = listOf("Close your eyes gently,\nLet the morning carry us."),
            poemBody = "Close your eyes gently,\nLet the morning carry us.",
        )

        composeTestRule.setContent {
            CadenceTheme(darkTheme = true) {
                EditPoemScreen(
                    editablePoem = samplePoem,
                    pendingAiPreview = preview,
                    isPreviewPlaying = false,
                    editMode = EditMode.ASK_AI,
                    chatMessages = listOf(
                        EditChatMessage(1, true, "Make the ending hopeful"),
                        EditChatMessage(2, false, "Here's a softer, hopeful ending."),
                    ),
                    editState = EditUiState.Idle,
                    manualCheckState = ManualCheckUiState.Idle,
                    canUndo = false,
                    onEditModeChange = {},
                    onSendMessage = {},
                    onDismissEditError = {},
                    onApplyAiPreview = { applied = true },
                    onDiscardAiPreview = { discarded = true },
                    onTogglePreviewRead = { readToggled = true },
                    onSaveManualEdit = { _, _ -> },
                    onApplySuggestion = {},
                    onDiscardSuggestion = {},
                    onDismissManualCheck = {},
                    onUndo = {},
                    onReadPoem = {},
                    onGoToCreate = {},
                    onGoToSaved = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("edit_chat_input")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        composeTestRule.onNodeWithTag("ai_draft_preview_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("preview_read_aloud_button").performClick()
        composeTestRule.onNodeWithTag("apply_preview_button").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("discard_preview_button").performScrollTo().performClick()

        assertTrue(readToggled)
        assertTrue(applied)
        assertTrue(discarded)
    }

    @Test
    fun editScreen_manualCheck_appliesAndDiscardsEachSuggestionIndividually() {
        val fix1 = PoemCheckSuggestion("s1", "body", "teh", "the", "Spelling")
        val fix2 = PoemCheckSuggestion("s2", "body", "nigth", "night", "Typo")
        var discardedId: String? = null
        var appliedSuggestion: PoemCheckSuggestion? = null

        composeTestRule.setContent {
            CadenceTheme(darkTheme = false) {
                EditPoemScreen(
                    editablePoem = samplePoem,
                    pendingAiPreview = null,
                    isPreviewPlaying = false,
                    editMode = EditMode.MANUAL,
                    chatMessages = emptyList(),
                    editState = EditUiState.Idle,
                    manualCheckState = ManualCheckUiState.Ready(
                        ManualCheckResult(
                            looksGood = false,
                            summary = "Found 2 quick suggestions:",
                            suggestions = listOf(fix1, fix2),
                        )
                    ),
                    canUndo = true,
                    onEditModeChange = {},
                    onSendMessage = {},
                    onDismissEditError = {},
                    onApplyAiPreview = {},
                    onDiscardAiPreview = {},
                    onTogglePreviewRead = {},
                    onSaveManualEdit = { _, _ -> },
                    onApplySuggestion = { appliedSuggestion = it },
                    onDiscardSuggestion = { discardedId = it },
                    onDismissManualCheck = {},
                    onUndo = {},
                    onReadPoem = {},
                    onGoToCreate = {},
                    onGoToSaved = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("teh").assertIsDisplayed()
        composeTestRule.onNodeWithText("nigth").assertIsDisplayed()

        composeTestRule.onNodeWithTag("discard_fix_0").performClick()
        composeTestRule.onNodeWithTag("apply_fix_1").performClick()

        assertEquals("s1", discardedId)
        assertEquals(fix2, appliedSuggestion)
    }

    @Test
    fun anthologyScreen_filtersSavedBookmarksAndTogglesBookmarkIcon() {
        var bookmarkedPoem: PoemRecord? = null

        composeTestRule.setContent {
            CadenceTheme(darkTheme = true) {
                AnthologyScreen(
                    uiState = AnthologyUiState.Success(listOf(samplePoem, otherPoem)),
                    filterState = AnthologyFilterState(bookmarkedOnly = true),
                    onSearchChange = {},
                    onMoodFilterClick = {},
                    onToggleFavorites = {},
                    onToggleBookmarked = {},
                    onClearFilters = {},
                    onPoemClick = {},
                    onToggleLike = {},
                    onToggleBookmarkPoem = { bookmarkedPoem = it },
                    onGoToStudio = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Your poem collection").assertIsDisplayed()
        composeTestRule.onNodeWithTag("filter_saved_chip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("filter_favorites_chip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("poem_card_poem_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("poem_card_poem_2").assertDoesNotExist()

        composeTestRule.onNodeWithTag("bookmark_card_poem_1").performClick()
        assertEquals("poem_1", bookmarkedPoem?.id)
    }

    @Test
    fun studioScreen_rendersMicListenButtonAndActiveListeningBanner() {
        var stopClicked = false

        composeTestRule.setContent {
            CadenceTheme(darkTheme = true) {
                StudioScreen(
                    form = StudioFormState(),
                    songSearchQuery = "",
                    lyricsSearchState = LyricsSearchUiState.Idle,
                    loadingLyricsId = null,
                    previewState = SongPreviewState(),
                    listenRecorderState = ListenRecorderState(
                        isRecording = true,
                        amplitude = 0.6f,
                        secondsLeft = 7,
                    ),
                    songListenState = SongListenUiState.Idle,
                    craftState = CraftUiState.Idle,
                    onSongSearchQueryChange = {},
                    onSearchSongsClick = {},
                    onStartListening = {},
                    onStopListening = { stopClicked = true },
                    onDismissListenStatus = {},
                    onSelectSearchResult = {},
                    onTogglePreview = {},
                    onDismissSearch = {},
                    onSongTitleChange = {},
                    onArtistChange = {},
                    onLyricsChange = {},
                    onMoodSelect = {},
                    onFormSelect = {},
                    onSampleSelect = {},
                    onClearForm = {},
                    onCraftClick = {},
                    onDismissError = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("listen_song_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("listening_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("Stop").performClick()
        assertTrue(stopClicked)
    }

    @Test
    fun readingRoomScreen_topBarEditBookmarkAndResumeControlsWork() {
        var editClicked = false
        var bookmarkClicked = false
        var resumeClicked = false

        composeTestRule.setContent {
            CadenceTheme(darkTheme = true) {
                ReadingRoomScreen(
                    poem = samplePoem,
                    recitationState = RecitationState(
                        status = RecitationStatus.PAUSED,
                        selectedVoice = RecitationVoice.KORE,
                        isUsingAiAudio = true,
                        positionMs = 12_000,
                        durationMs = 69_000,
                    ),
                    reshapeState = CraftUiState.Idle,
                    isSaving = false,
                    onBack = {},
                    onPlayFromLine = {},
                    onPause = {},
                    onResume = { resumeClicked = true },
                    onStop = {},
                    onSeekFraction = {},
                    onSelectVoice = {},
                    onUseDeviceFallback = {},
                    onPaceChange = {},
                    onToggleLike = {},
                    onToggleBookmark = { bookmarkClicked = true },
                    onSaveIfUnsaved = {},
                    onEdit = { editClicked = true },
                    onDelete = {},
                    onReshape = { _, _ -> },
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("reading_edit_button").performClick()
        composeTestRule.onNodeWithTag("reading_bookmark_button").performClick()
        composeTestRule.onNodeWithTag("reading_favorite_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reading_more_button").performClick()
        composeTestRule.onNodeWithTag("share_poem_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("delete_poem_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("recite_play_pause_button").assertIsDisplayed().performClick()

        assertTrue(editClicked)
        assertTrue(bookmarkClicked)
        assertTrue(resumeClicked)
    }

    @Test
    fun editScreen_manualSaveDisabledUntilChanged() {
        composeTestRule.setContent {
            CadenceTheme(darkTheme = false) {
                EditPoemScreen(
                    editablePoem = samplePoem,
                    pendingAiPreview = null,
                    isPreviewPlaying = false,
                    editMode = EditMode.MANUAL,
                    chatMessages = emptyList(),
                    editState = EditUiState.Idle,
                    manualCheckState = ManualCheckUiState.Idle,
                    canUndo = false,
                    onEditModeChange = {},
                    onSendMessage = {},
                    onDismissEditError = {},
                    onApplyAiPreview = {},
                    onDiscardAiPreview = {},
                    onTogglePreviewRead = {},
                    onSaveManualEdit = { _, _ -> },
                    onApplySuggestion = {},
                    onDiscardSuggestion = {},
                    onDismissManualCheck = {},
                    onUndo = {},
                    onReadPoem = {},
                    onGoToCreate = {},
                    onGoToSaved = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("manual_save_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("manual_edit_title_input").performTextInput("!")
        composeTestRule.onNodeWithTag("manual_save_button").assertIsEnabled()
    }

    @Test
    fun anthologyScreen_emptyFilterShowsClearFiltersButton() {
        var cleared = false
        composeTestRule.setContent {
            CadenceTheme(darkTheme = true) {
                AnthologyScreen(
                    uiState = AnthologyUiState.Success(listOf(samplePoem)),
                    filterState = AnthologyFilterState(favoritesOnly = true),
                    onSearchChange = {},
                    onMoodFilterClick = {},
                    onToggleFavorites = {},
                    onToggleBookmarked = {},
                    onClearFilters = { cleared = true },
                    onPoemClick = {},
                    onToggleLike = {},
                    onToggleBookmarkPoem = {},
                    onGoToStudio = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("clear_anthology_filters_button")
            .assertIsDisplayed()
            .performClick()
        assertTrue(cleared)
    }

    @Test
    fun studioScreen_showsPreviewUnavailableErrorHint() {
        val result = LyricsSearchResult(
            id = "track_1",
            trackName = "Easy On Me",
            artistName = "Adele",
            albumName = "30",
            durationSeconds = 224,
            plainLyrics = "",
            source = "iTunes",
            previewUrl = "https://example.com/preview.m4a",
            isLikelyOriginal = true,
        )
        composeTestRule.setContent {
            CadenceTheme(darkTheme = true) {
                StudioScreen(
                    form = StudioFormState(),
                    songSearchQuery = "Easy On Me",
                    lyricsSearchState = LyricsSearchUiState.Results(listOf(result)),
                    loadingLyricsId = null,
                    previewState = SongPreviewState(errorSongId = "track_1"),
                    listenRecorderState = ListenRecorderState(),
                    songListenState = SongListenUiState.Idle,
                    craftState = CraftUiState.Idle,
                    onSongSearchQueryChange = {},
                    onSearchSongsClick = {},
                    onStartListening = {},
                    onStopListening = {},
                    onDismissListenStatus = {},
                    onSelectSearchResult = {},
                    onTogglePreview = {},
                    onDismissSearch = {},
                    onSongTitleChange = {},
                    onArtistChange = {},
                    onLyricsChange = {},
                    onMoodSelect = {},
                    onFormSelect = {},
                    onSampleSelect = {},
                    onClearForm = {},
                    onCraftClick = {},
                    onDismissError = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Adele · 3:44 · Preview unavailable").assertIsDisplayed()
    }

    @Test
    fun editScreen_chatInputAcceptsMultipleLines() {
        composeTestRule.setContent {
            CadenceTheme(darkTheme = false) {
                EditPoemScreen(
                    editablePoem = samplePoem,
                    pendingAiPreview = null,
                    isPreviewPlaying = false,
                    editMode = EditMode.ASK_AI,
                    chatMessages = emptyList(),
                    editState = EditUiState.Idle,
                    manualCheckState = ManualCheckUiState.Idle,
                    canUndo = false,
                    onEditModeChange = {},
                    onSendMessage = {},
                    onDismissEditError = {},
                    onApplyAiPreview = {},
                    onDiscardAiPreview = {},
                    onTogglePreviewRead = {},
                    onSaveManualEdit = { _, _ -> },
                    onApplySuggestion = {},
                    onDiscardSuggestion = {},
                    onDismissManualCheck = {},
                    onUndo = {},
                    onReadPoem = {},
                    onGoToCreate = {},
                    onGoToSaved = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("edit_chat_input")
            .performTextInput("Make stanza one calmer\nKeep the prayerful tone\nShorten the ending")
        composeTestRule.onNodeWithTag("edit_chat_input").assertIsDisplayed()
    }

    @Test
    fun studioScreen_showsPrayerfulMoodMorningGraceAndHonestFallbackWithoutTopMatch() {
        val fallbackResult = LyricsSearchResult(
            id = "track_fallback",
            trackName = "Goodness of God",
            artistName = "Bethel Music",
            albumName = "Victory",
            durationSeconds = 296,
            plainLyrics = "",
            source = "Original",
            previewUrl = "",
            isLikelyOriginal = false,
            isRelatedFallback = true,
        )
        composeTestRule.setContent {
            CadenceTheme(darkTheme = true) {
                StudioScreen(
                    form = StudioFormState(),
                    songSearchQuery = "fada god",
                    lyricsSearchState = LyricsSearchUiState.Results(
                        items = listOf(fallbackResult),
                        matchNote = "No exact match for \"fada god\" — showing closest songs",
                    ),
                    loadingLyricsId = null,
                    previewState = SongPreviewState(),
                    listenRecorderState = ListenRecorderState(),
                    songListenState = SongListenUiState.Idle,
                    craftState = CraftUiState.Idle,
                    onSongSearchQueryChange = {},
                    onSearchSongsClick = {},
                    onStartListening = {},
                    onStopListening = {},
                    onDismissListenStatus = {},
                    onSelectSearchResult = {},
                    onTogglePreview = {},
                    onDismissSearch = {},
                    onSongTitleChange = {},
                    onArtistChange = {},
                    onLyricsChange = {},
                    onMoodSelect = {},
                    onFormSelect = {},
                    onSampleSelect = {},
                    onClearForm = {},
                    onCraftClick = {},
                    onDismissError = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("search_match_note").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_match_badge").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sample_song_morning_grace").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("mood_chip_devotional").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun lyricsSearchService_honestScoringAndPhoneticMatchWork() {
        val service = com.example.data.LyricsSearchService()
        val fatherSong = LyricsSearchResult(
            id = "1",
            trackName = "Good Good Father",
            artistName = "Chris Tomlin",
            albumName = "Never Lose Sight",
            durationSeconds = 290,
            plainLyrics = "",
            source = "Original",
        )
        val unrelatedSong = LyricsSearchResult(
            id = "2",
            trackName = "Midnight Highway",
            artistName = "Unknown Band",
            albumName = "Vol. 1",
            durationSeconds = 180,
            plainLyrics = "",
            source = "Original",
        )

        assertTrue(service.hasStrongMatch(listOf(fatherSong), "fada"))
        assertTrue(!service.hasStrongMatch(listOf(unrelatedSong), "she used to meet me"))

        val taggedUnrelated = service.rankAndTagForQuery(listOf(unrelatedSong), "she used to meet me", markNonStrongAsRelated = true)
        assertTrue(!taggedUnrelated.first().isLikelyOriginal)
        assertTrue(taggedUnrelated.first().isRelatedFallback)
    }

    @Test
    fun readingRoomScreen_activeLineHighlightRendersCleanly() {
        val multiLinePoem = samplePoem.copy(
            stanzas = listOf(
                "Take your eyes off of me so I can leave,\nWe have stood in this quiet room before,\nRemembering the weight of what we used to touch."
            ),
            poemBody = "Take your eyes off of me so I can leave,\nWe have stood in this quiet room before,\nRemembering the weight of what we used to touch.",
        )
        composeTestRule.setContent {
            CadenceTheme(darkTheme = true) {
                ReadingRoomScreen(
                    poem = multiLinePoem,
                    recitationState = RecitationState(
                        status = RecitationStatus.PLAYING,
                        activeLineIndex = 1,
                        selectedVoice = RecitationVoice.KORE,
                        isUsingAiAudio = true,
                        positionMs = 8_000,
                        durationMs = 45_000,
                    ),
                    reshapeState = CraftUiState.Idle,
                    isSaving = false,
                    onBack = {},
                    onPlayFromLine = {},
                    onPause = {},
                    onResume = {},
                    onStop = {},
                    onSeekFraction = {},
                    onSelectVoice = {},
                    onUseDeviceFallback = {},
                    onPaceChange = {},
                    onToggleLike = {},
                    onToggleBookmark = {},
                    onSaveIfUnsaved = {},
                    onEdit = {},
                    onDelete = {},
                    onReshape = { _, _ -> },
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("We have stood in this quiet room before,").assertIsDisplayed()
        composeTestRule.onNodeWithText("Remembering the weight of what we used to touch.").assertIsDisplayed()
    }
}
