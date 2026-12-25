package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GeneratedPoemDraft
import com.example.data.LyricsSearchResult
import com.example.data.LyricsSearchService
import com.example.data.MOOD_MATCH_SONG
import com.example.data.ManualCheckResult
import com.example.data.PoemAiService
import com.example.data.PoemCheckSuggestion
import com.example.data.PoemMood
import com.example.data.PoemRecord
import com.example.data.PoemRepository
import com.example.data.PoeticForm
import com.example.data.SampleSong
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "CadenceVM"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface AnthologyUiState {
    data object Loading : AnthologyUiState
    data class Success(val poems: List<PoemRecord>) : AnthologyUiState
    data class Error(val message: String) : AnthologyUiState
}

sealed interface CraftUiState {
    data object Idle : CraftUiState
    data object Crafting : CraftUiState
    data class Error(val message: String) : CraftUiState
}

sealed interface LyricsSearchUiState {
    data object Idle : LyricsSearchUiState
    data object Searching : LyricsSearchUiState
    data class Results(
        val items: List<LyricsSearchResult>,
        val matchNote: String? = null,
    ) : LyricsSearchUiState
    data object Empty : LyricsSearchUiState
    data class Error(val message: String) : LyricsSearchUiState
}

data class StudioFormState(
    val songTitle: String = "",
    val artist: String = "",
    val lyrics: String = "",
    val selectedMood: PoemMood = PoemMood.MATCH_SONG,
    val selectedForm: PoeticForm = PoeticForm.AUTO,
)

data class AnthologyFilterState(
    val searchQuery: String = "",
    val selectedMoodFilter: String? = null,
    val favoritesOnly: Boolean = false,
    val bookmarkedOnly: Boolean = false,
)

enum class EditMode {
    ASK_AI,
    MANUAL,
}

data class EditChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
)

sealed interface EditUiState {
    data object Idle : EditUiState
    data object Applying : EditUiState
    data class Error(val message: String) : EditUiState
}

sealed interface ManualCheckUiState {
    data object Idle : ManualCheckUiState
    data object Checking : ManualCheckUiState
    data class Ready(val result: ManualCheckResult) : ManualCheckUiState
    data class Error(val message: String) : ManualCheckUiState
}

sealed interface SongListenUiState {
    data object Idle : SongListenUiState
    data object Identifying : SongListenUiState
    data class Found(val summary: String) : SongListenUiState
    data class NotFound(val message: String) : SongListenUiState
}

class CadenceViewModel(
    private val repository: PoemRepository,
    private val aiService: PoemAiService,
    private val lyricsSearchService: LyricsSearchService,
    private val currentUserId: String,
) : ViewModel() {

    val anthologyState: StateFlow<AnthologyUiState> = repository.observePoems(currentUserId)
        .map<List<PoemRecord>, AnthologyUiState> { AnthologyUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing saved poems", rootError)
            emit(AnthologyUiState.Error(rootError.message ?: "Couldn't load your saved poems."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = AnthologyUiState.Loading,
        )

    private val _studioForm = MutableStateFlow(StudioFormState())
    val studioForm: StateFlow<StudioFormState> = _studioForm.asStateFlow()

    private val _songSearchQuery = MutableStateFlow("")
    val songSearchQuery: StateFlow<String> = _songSearchQuery.asStateFlow()

    private val _lyricsSearchState = MutableStateFlow<LyricsSearchUiState>(LyricsSearchUiState.Idle)
    val lyricsSearchState: StateFlow<LyricsSearchUiState> = _lyricsSearchState.asStateFlow()

    private val _loadingLyricsId = MutableStateFlow<String?>(null)
    val loadingLyricsId: StateFlow<String?> = _loadingLyricsId.asStateFlow()

    private val _craftState = MutableStateFlow<CraftUiState>(CraftUiState.Idle)
    val craftState: StateFlow<CraftUiState> = _craftState.asStateFlow()

    private val _reshapeState = MutableStateFlow<CraftUiState>(CraftUiState.Idle)
    val reshapeState: StateFlow<CraftUiState> = _reshapeState.asStateFlow()

    private val _filterState = MutableStateFlow(AnthologyFilterState())
    val filterState: StateFlow<AnthologyFilterState> = _filterState.asStateFlow()

    private val _activePoem = MutableStateFlow<PoemRecord?>(null)
    val activePoem: StateFlow<PoemRecord?> = _activePoem.asStateFlow()

    private val _editablePoem = MutableStateFlow<PoemRecord?>(null)
    val editablePoem: StateFlow<PoemRecord?> = _editablePoem.asStateFlow()

    private val _previousPoemSnapshot = MutableStateFlow<PoemRecord?>(null)
    val canUndoEdit: StateFlow<Boolean> = _previousPoemSnapshot
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    private val _editMode = MutableStateFlow(EditMode.ASK_AI)
    val editMode: StateFlow<EditMode> = _editMode.asStateFlow()

    private val _editChatMessages = MutableStateFlow<List<EditChatMessage>>(emptyList())
    val editChatMessages: StateFlow<List<EditChatMessage>> = _editChatMessages.asStateFlow()

    private val _editState = MutableStateFlow<EditUiState>(EditUiState.Idle)
    val editState: StateFlow<EditUiState> = _editState.asStateFlow()

    private val _manualCheckState = MutableStateFlow<ManualCheckUiState>(ManualCheckUiState.Idle)
    val manualCheckState: StateFlow<ManualCheckUiState> = _manualCheckState.asStateFlow()

    private val _pendingAiPreview = MutableStateFlow<PoemRecord?>(null)
    val pendingAiPreview: StateFlow<PoemRecord?> = _pendingAiPreview.asStateFlow()

    private val _songListenState = MutableStateFlow<SongListenUiState>(SongListenUiState.Idle)
    val songListenState: StateFlow<SongListenUiState> = _songListenState.asStateFlow()

    private var chatMessageCounter = 0L
    private var searchJob: Job? = null
    private var checkJob: Job? = null

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    fun updateSongTitle(value: String) {
        _studioForm.value = _studioForm.value.copy(songTitle = value.take(120))
    }

    fun updateArtist(value: String) {
        _studioForm.value = _studioForm.value.copy(artist = value.take(120))
    }

    fun updateLyrics(value: String) {
        _studioForm.value = _studioForm.value.copy(lyrics = value.take(12000))
        if (_craftState.value is CraftUiState.Error) {
            _craftState.value = CraftUiState.Idle
        }
    }

    fun updateSelectedMood(mood: PoemMood) {
        _studioForm.value = _studioForm.value.copy(selectedMood = mood)
    }

    fun updateSelectedForm(form: PoeticForm) {
        _studioForm.value = _studioForm.value.copy(selectedForm = form)
    }

    fun updateSongSearchQuery(value: String) {
        _songSearchQuery.value = value
        if (value.isBlank()) {
            _lyricsSearchState.value = LyricsSearchUiState.Idle
        }
    }

    fun searchSongLyrics() {
        val query = _songSearchQuery.value.trim()
        if (query.length < 2) {
            _lyricsSearchState.value = LyricsSearchUiState.Error(
                "Type at least 2 characters of a song title or artist."
            )
            return
        }

        val artistHint = _studioForm.value.artist
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _lyricsSearchState.value = LyricsSearchUiState.Searching
            val directResult = lyricsSearchService.searchSongs(
                query = query,
                artistHint = artistHint,
            )

            val directItems = directResult.getOrNull().orEmpty()
            if (directItems.isNotEmpty() && lyricsSearchService.hasStrongMatch(directItems, query)) {
                _lyricsSearchState.value = LyricsSearchUiState.Results(
                    items = directItems,
                    matchNote = null,
                )
                return@launch
            }

            // No exact/strong match: ask AI to interpret typos, lyric fragments, or accent/dialect spellings (e.g. "fada" <-> "father")
            val intentQueries = aiService.resolveSongSearchIntent(
                query = query,
                artistHint = artistHint,
            )
            if (intentQueries.isNotEmpty()) {
                val combined = mutableListOf<LyricsSearchResult>()
                for (candidate in intentQueries) {
                    val res = lyricsSearchService.searchSongs(candidate)
                    combined.addAll(res.getOrNull().orEmpty().take(4))
                }
                if (combined.isNotEmpty()) {
                    val merged = lyricsSearchService.rankAndTagForQuery(
                        items = combined + directItems,
                        rawQuery = query,
                        markNonStrongAsRelated = true,
                    ).map { it.copy(isLikelyOriginal = false, isRelatedFallback = true) }
                        .take(10)
                    _lyricsSearchState.value = LyricsSearchUiState.Results(
                        items = merged,
                        matchNote = "No exact match for \"$query\" — showing closest songs",
                    )
                    return@launch
                }
            }

            if (directItems.isNotEmpty()) {
                val honestFallback = directItems.map {
                    it.copy(isLikelyOriginal = false, isRelatedFallback = true)
                }
                _lyricsSearchState.value = LyricsSearchUiState.Results(
                    items = honestFallback,
                    matchNote = "No exact match for \"$query\" — showing related results",
                )
            } else {
                directResult.onSuccess {
                    _lyricsSearchState.value = LyricsSearchUiState.Empty
                }.onFailure { err ->
                    _lyricsSearchState.value = LyricsSearchUiState.Error(
                        err.localizedMessage ?: "Couldn't search right now. Check your connection or paste lyrics below."
                    )
                }
            }
        }
    }

    fun selectLyricsSearchResult(item: LyricsSearchResult) {
        if (item.plainLyrics.length >= 20) {
            _studioForm.value = _studioForm.value.copy(
                songTitle = item.trackName.take(120),
                artist = item.artistName.take(120),
                lyrics = item.plainLyrics.take(12000),
            )
            _lyricsSearchState.value = LyricsSearchUiState.Idle
            _craftState.value = CraftUiState.Idle
            _toastMessage.value = "Loaded \"${item.trackName}\""
            return
        }

        if (_loadingLyricsId.value != null) return
        viewModelScope.launch {
            _loadingLyricsId.value = item.id
            val lyricsResult = lyricsSearchService.fetchLyricsForSong(item)
            _loadingLyricsId.value = null

            // Always fill in the verified original song title and artist
            _studioForm.value = _studioForm.value.copy(
                songTitle = item.trackName.take(120),
                artist = item.artistName.take(120),
            )
            lyricsResult.onSuccess { lyrics ->
                _studioForm.value = _studioForm.value.copy(lyrics = lyrics.take(12000))
                _lyricsSearchState.value = LyricsSearchUiState.Idle
                _craftState.value = CraftUiState.Idle
                _toastMessage.value = "Loaded lyrics for \"${item.trackName}\""
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage
                    ?: "Couldn't find lyrics for \"${item.trackName}\". Paste them below."
            }
        }
    }

    fun dismissLyricsSearch() {
        _lyricsSearchState.value = LyricsSearchUiState.Idle
        _loadingLyricsId.value = null
        _songListenState.value = SongListenUiState.Idle
    }

    fun dismissSongListenStatus() {
        _songListenState.value = SongListenUiState.Idle
    }

    fun identifySongClip(audioBytes: ByteArray) {
        viewModelScope.launch {
            _songListenState.value = SongListenUiState.Identifying
            try {
                val result = aiService.identifySongFromAudio(audioBytes = audioBytes)
                if (!result.found) {
                    _songListenState.value = SongListenUiState.NotFound(
                        result.note.ifBlank { "Couldn't hear the song clearly. Try again closer to the music." }
                    )
                    return@launch
                }

                val query = buildString {
                    if (result.songTitle.isNotBlank()) append(result.songTitle)
                    if (result.artist.isNotBlank()) {
                        if (isNotEmpty()) append(' ')
                        append(result.artist)
                    }
                    if (isEmpty() && result.heardLyrics.isNotBlank()) {
                        append(result.heardLyrics.take(80))
                    }
                }.trim()

                if (query.length < 2) {
                    _songListenState.value = SongListenUiState.NotFound(
                        "Couldn't make out the song title. Try saying the song name clearly."
                    )
                    return@launch
                }

                _songSearchQuery.value = query
                val label = if (result.songTitle.isNotBlank() && result.artist.isNotBlank()) {
                    "Heard \"${result.songTitle}\" by ${result.artist}"
                } else if (result.songTitle.isNotBlank()) {
                    "Heard \"${result.songTitle}\""
                } else {
                    "Searching for heard lyrics…"
                }
                _songListenState.value = SongListenUiState.Found(label)

                _lyricsSearchState.value = LyricsSearchUiState.Searching
                val searchRes = lyricsSearchService.searchSongs(
                    query = result.songTitle.ifBlank { query },
                    artistHint = result.artist,
                )
                searchRes.onSuccess { items ->
                    _lyricsSearchState.value = if (items.isEmpty()) {
                        LyricsSearchUiState.Empty
                    } else {
                        LyricsSearchUiState.Results(items)
                    }
                }.onFailure { err ->
                    _lyricsSearchState.value = LyricsSearchUiState.Error(
                        err.localizedMessage ?: "Couldn't search right now."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Song identification timed out", e)
                _songListenState.value = SongListenUiState.NotFound("Listening timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Song identification failed", e)
                _songListenState.value = SongListenUiState.NotFound(
                    e.localizedMessage ?: "Couldn't identify that song right now."
                )
            }
        }
    }

    fun applySampleSong(sample: SampleSong) {
        _studioForm.value = _studioForm.value.copy(
            songTitle = sample.title,
            artist = sample.artist,
            lyrics = sample.lyrics,
            selectedMood = PoemMood.MATCH_SONG,
            selectedForm = PoeticForm.AUTO,
        )
        _lyricsSearchState.value = LyricsSearchUiState.Idle
        _craftState.value = CraftUiState.Idle
    }

    fun clearStudioForm() {
        _studioForm.value = StudioFormState()
        _songSearchQuery.value = ""
        _lyricsSearchState.value = LyricsSearchUiState.Idle
        _craftState.value = CraftUiState.Idle
    }

    fun updateSearchQuery(query: String) {
        _filterState.value = _filterState.value.copy(searchQuery = query)
    }

    fun updateMoodFilter(moodId: String?) {
        _filterState.value = _filterState.value.copy(
            selectedMoodFilter = if (_filterState.value.selectedMoodFilter == moodId) null else moodId
        )
    }

    fun toggleFavoritesOnly() {
        _filterState.value = _filterState.value.copy(
            favoritesOnly = !_filterState.value.favoritesOnly,
        )
    }

    fun toggleBookmarkedOnly() {
        _filterState.value = _filterState.value.copy(
            bookmarkedOnly = !_filterState.value.bookmarkedOnly,
        )
    }

    fun clearAnthologyFilters() {
        _filterState.value = _filterState.value.copy(
            selectedMoodFilter = null,
            favoritesOnly = false,
            bookmarkedOnly = false,
        )
    }

    fun openPoem(poem: PoemRecord) {
        if (_editablePoem.value?.id != poem.id || _editablePoem.value?.poemTitle != poem.poemTitle) {
            checkJob?.cancel()
            _editChatMessages.value = emptyList()
            _previousPoemSnapshot.value = null
            _pendingAiPreview.value = null
            _manualCheckState.value = ManualCheckUiState.Idle
            _editState.value = EditUiState.Idle
        }
        _activePoem.value = poem
        _editablePoem.value = poem
        _reshapeState.value = CraftUiState.Idle
    }

    fun openEditorForCurrentPoem(poem: PoemRecord) {
        if (_editablePoem.value?.id != poem.id || _editablePoem.value?.poemTitle != poem.poemTitle) {
            checkJob?.cancel()
            _editChatMessages.value = emptyList()
            _previousPoemSnapshot.value = null
            _pendingAiPreview.value = null
            _manualCheckState.value = ManualCheckUiState.Idle
            _editState.value = EditUiState.Idle
        }
        _editablePoem.value = poem
        _activePoem.value = null
    }

    fun setEditMode(mode: EditMode) {
        _editMode.value = mode
        _editState.value = EditUiState.Idle
    }

    fun closeActivePoem() {
        _activePoem.value = null
        _reshapeState.value = CraftUiState.Idle
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun dismissCraftError() {
        _craftState.value = CraftUiState.Idle
    }

    fun craftPoem(onPoemReady: () -> Unit) {
        val form = _studioForm.value
        val trimmedLyrics = form.lyrics.trim()
        if (trimmedLyrics.length < 16) {
            _craftState.value = CraftUiState.Error(
                "Please search for a song or add at least a short verse of lyrics."
            )
            return
        }

        viewModelScope.launch {
            _craftState.value = CraftUiState.Crafting
            try {
                val safeTitle = form.songTitle.trim().ifBlank { "Untitled Song" }
                val draft = aiService.craftPoemFromLyrics(
                    songTitle = safeTitle,
                    artist = form.artist.trim(),
                    lyrics = trimmedLyrics,
                    selectedMoodId = form.selectedMood.id,
                    preferredForm = form.selectedForm,
                )

                val previewPoem = PoemRecord(
                    id = "",
                    userId = currentUserId,
                    songTitle = safeTitle,
                    artist = form.artist.trim(),
                    originalLyrics = trimmedLyrics,
                    poemTitle = draft.poemTitle,
                    detectedMood = draft.detectedMood,
                    selectedMood = form.selectedMood.id,
                    finalMood = draft.finalMood,
                    poeticForm = draft.poeticForm,
                    poemBody = draft.poemBody,
                    stanzas = draft.stanzas,
                    repetitionNote = draft.repetitionNote,
                    recitationNotes = draft.recitationNotes,
                    pauseMarks = draft.pauseMarks,
                    suggestedRate = draft.suggestedRate,
                    suggestedPitch = draft.suggestedPitch,
                    liked = false,
                )

                val saveResult = repository.saveNewPoem(
                    userId = currentUserId,
                    songTitle = safeTitle,
                    artist = form.artist.trim(),
                    originalLyrics = trimmedLyrics,
                    selectedMood = form.selectedMood.id,
                    draft = draft,
                    liked = false,
                )
                val finalPoem = saveResult.fold(
                    onSuccess = { newId ->
                        _toastMessage.value = "Saved to your poems"
                        previewPoem.copy(id = newId)
                    },
                    onFailure = { err ->
                        Log.w(TAG, "Auto-save failed; opening unsaved draft", err)
                        _toastMessage.value = "Poem ready. Tap Save when online."
                        previewPoem
                    }
                )

                _activePoem.value = finalPoem
                _editablePoem.value = finalPoem
                _editChatMessages.value = emptyList()
                _previousPoemSnapshot.value = null
                _pendingAiPreview.value = null
                _manualCheckState.value = ManualCheckUiState.Idle
                _craftState.value = CraftUiState.Idle
                onPoemReady()
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Poem creation timed out", e)
                _craftState.value = CraftUiState.Error(
                    "That took too long. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Poem creation failed", e)
                _craftState.value = CraftUiState.Error(
                    e.localizedMessage ?: "Couldn't create the poem right now. Please try again."
                )
            }
        }
    }

    fun reshapeActivePoem(targetMood: PoemMood, targetForm: PoeticForm) {
        val current = _activePoem.value ?: return
        viewModelScope.launch {
            _reshapeState.value = CraftUiState.Crafting
            try {
                val selectedMoodId = targetMood.id
                val draft = aiService.craftPoemFromLyrics(
                    songTitle = current.songTitle,
                    artist = current.artist,
                    lyrics = current.originalLyrics,
                    selectedMoodId = selectedMoodId,
                    preferredForm = targetForm,
                )

                val updated = current.copy(
                    poemTitle = draft.poemTitle,
                    detectedMood = draft.detectedMood,
                    selectedMood = selectedMoodId,
                    finalMood = draft.finalMood,
                    poeticForm = draft.poeticForm,
                    poemBody = draft.poemBody,
                    stanzas = draft.stanzas,
                    repetitionNote = draft.repetitionNote,
                    recitationNotes = draft.recitationNotes,
                    pauseMarks = draft.pauseMarks,
                    suggestedRate = draft.suggestedRate,
                    suggestedPitch = draft.suggestedPitch,
                )

                if (current.id.isNotBlank()) {
                    val result = repository.updateReshapedPoem(
                        userId = currentUserId,
                        poemId = current.id,
                        selectedMood = selectedMoodId,
                        draft = draft,
                    )
                    result.onFailure {
                        _toastMessage.value = "Updated, but couldn't save changes online."
                    }.onSuccess {
                        _toastMessage.value = "Updated to ${draft.finalMood}"
                    }
                } else {
                    _toastMessage.value = "Updated to ${draft.finalMood}"
                }

                _activePoem.value = updated
                _editablePoem.value = updated
                _reshapeState.value = CraftUiState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Update timed out", e)
                _reshapeState.value = CraftUiState.Error("That took too long. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Update failed", e)
                _reshapeState.value = CraftUiState.Error(
                    e.localizedMessage ?: "Couldn't update the poem right now."
                )
            }
        }
    }

    fun saveActivePoemIfUnsaved() {
        val current = _activePoem.value ?: return
        if (current.id.isNotBlank() || _isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            try {
                val draft = GeneratedPoemDraft(
                    poemTitle = current.poemTitle,
                    detectedMood = current.detectedMood,
                    finalMood = current.finalMood,
                    poeticForm = current.poeticForm,
                    stanzas = current.stanzas,
                    repetitionNote = current.repetitionNote,
                    recitationNotes = current.recitationNotes,
                    pauseMarks = current.pauseMarks,
                    suggestedRate = current.suggestedRate,
                    suggestedPitch = current.suggestedPitch,
                )
                val result = repository.saveNewPoem(
                    userId = currentUserId,
                    songTitle = current.songTitle,
                    artist = current.artist,
                    originalLyrics = current.originalLyrics,
                    selectedMood = current.selectedMood.ifBlank { MOOD_MATCH_SONG },
                    draft = draft,
                    liked = current.liked,
                )
                result.onSuccess { newId ->
                    val saved = current.copy(id = newId)
                    _activePoem.value = saved
                    if (_editablePoem.value?.id.isNullOrBlank()) {
                        _editablePoem.value = saved
                    }
                    _toastMessage.value = "Saved to your poems"
                }.onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "Failed to save poem."
                }
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun toggleLike(poem: PoemRecord) {
        val nextLiked = !poem.liked
        if (_activePoem.value?.id == poem.id) {
            _activePoem.value = _activePoem.value?.copy(liked = nextLiked)
        }
        if (_editablePoem.value?.id == poem.id) {
            _editablePoem.value = _editablePoem.value?.copy(liked = nextLiked)
        }
        if (poem.id.isBlank()) return
        viewModelScope.launch {
            val result = repository.toggleLiked(currentUserId, poem.id, nextLiked)
            result.onFailure {
                if (_activePoem.value?.id == poem.id) {
                    _activePoem.value = _activePoem.value?.copy(liked = !nextLiked)
                }
                if (_editablePoem.value?.id == poem.id) {
                    _editablePoem.value = _editablePoem.value?.copy(liked = !nextLiked)
                }
                _toastMessage.value = "Couldn't update like status."
            }
        }
    }

    fun toggleBookmarked(poem: PoemRecord) {
        val nextBookmarked = !poem.bookmarked
        if (_activePoem.value?.id == poem.id) {
            _activePoem.value = _activePoem.value?.copy(bookmarked = nextBookmarked)
        }
        if (_editablePoem.value?.id == poem.id) {
            _editablePoem.value = _editablePoem.value?.copy(bookmarked = nextBookmarked)
        }
        if (poem.id.isBlank()) return
        viewModelScope.launch {
            val result = repository.toggleBookmarked(currentUserId, poem.id, nextBookmarked)
            result.onSuccess {
                _toastMessage.value = if (nextBookmarked) "Saved to bookmarks" else "Removed from saved"
            }.onFailure {
                if (_activePoem.value?.id == poem.id) {
                    _activePoem.value = _activePoem.value?.copy(bookmarked = !nextBookmarked)
                }
                if (_editablePoem.value?.id == poem.id) {
                    _editablePoem.value = _editablePoem.value?.copy(bookmarked = !nextBookmarked)
                }
                _toastMessage.value = "Couldn't update saved status."
            }
        }
    }

    fun deletePoem(poem: PoemRecord, onDeleted: () -> Unit = {}) {
        if (poem.id.isBlank()) {
            _activePoem.value = null
            onDeleted()
            return
        }
        viewModelScope.launch {
            val result = repository.deletePoem(currentUserId, poem.id)
            result.onSuccess {
                if (_activePoem.value?.id == poem.id) {
                    _activePoem.value = null
                }
                if (_editablePoem.value?.id == poem.id) {
                    checkJob?.cancel()
                    _editablePoem.value = null
                    _pendingAiPreview.value = null
                    _editState.value = EditUiState.Idle
                    _editChatMessages.value = emptyList()
                    _previousPoemSnapshot.value = null
                    _manualCheckState.value = ManualCheckUiState.Idle
                }
                _toastMessage.value = "Poem deleted"
                onDeleted()
            }.onFailure {
                _toastMessage.value = "Couldn't delete poem. Please try again."
            }
        }
    }

    fun sendEditInstruction(rawInstruction: String) {
        val basePoem = _pendingAiPreview.value ?: _editablePoem.value ?: return
        val instruction = rawInstruction.trim()
        if (instruction.length < 3 || _editState.value is EditUiState.Applying) return

        val userMsg = EditChatMessage(id = ++chatMessageCounter, isUser = true, text = instruction)
        _editChatMessages.value = _editChatMessages.value + userMsg
        _editState.value = EditUiState.Applying

        viewModelScope.launch {
            try {
                val response = aiService.editPoemWithChat(poem = basePoem, instruction = instruction)
                val draft = response.draft
                val previewPoem = basePoem.copy(
                    poemTitle = draft.poemTitle,
                    finalMood = draft.finalMood,
                    poeticForm = draft.poeticForm,
                    poemBody = draft.poemBody,
                    stanzas = draft.stanzas,
                    repetitionNote = draft.repetitionNote,
                    recitationNotes = draft.recitationNotes,
                    pauseMarks = draft.pauseMarks,
                    suggestedRate = draft.suggestedRate,
                    suggestedPitch = draft.suggestedPitch,
                )

                // Keep main poem untouched until the user taps Apply & Save
                _pendingAiPreview.value = previewPoem
                _editChatMessages.value = _editChatMessages.value + EditChatMessage(
                    id = ++chatMessageCounter,
                    isUser = false,
                    text = response.reply,
                )
                _editState.value = EditUiState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI edit timed out", e)
                _editState.value = EditUiState.Error("That took too long. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI edit failed", e)
                _editState.value = EditUiState.Error(
                    e.localizedMessage ?: "Couldn't update the poem right now. Please try again."
                )
            }
        }
    }

    fun applyPendingAiPreview() {
        val original = _editablePoem.value ?: return
        val preview = _pendingAiPreview.value ?: return

        _previousPoemSnapshot.value = original
        _pendingAiPreview.value = null
        _editablePoem.value = preview
        if (_activePoem.value?.id == preview.id) {
            _activePoem.value = preview
        }
        _editChatMessages.value = _editChatMessages.value + EditChatMessage(
            id = ++chatMessageCounter,
            isUser = false,
            text = "Saved! Your poem has been updated.",
        )
        _toastMessage.value = "Changes saved"

        val draft = GeneratedPoemDraft(
            poemTitle = preview.poemTitle,
            detectedMood = preview.detectedMood.ifBlank { "Nostalgic" },
            finalMood = preview.finalMood.ifBlank { preview.detectedMood }.ifBlank { "Nostalgic" },
            poeticForm = preview.poeticForm.ifBlank { "Free Style" },
            stanzas = preview.stanzas,
            repetitionNote = preview.repetitionNote,
            recitationNotes = preview.recitationNotes,
            pauseMarks = preview.pauseMarks,
            suggestedRate = preview.suggestedRate,
            suggestedPitch = preview.suggestedPitch,
        )
        checkJob?.cancel()
        checkJob = viewModelScope.launch {
            if (preview.id.isNotBlank()) {
                repository.updateReshapedPoem(
                    userId = currentUserId,
                    poemId = preview.id,
                    selectedMood = preview.selectedMood.ifBlank { MOOD_MATCH_SONG },
                    draft = draft,
                ).onFailure {
                    _toastMessage.value = "Saved on screen, couldn't sync online right now."
                }
            }
            runOptionalCheck(preview)
        }
    }

    fun discardPendingAiPreview() {
        if (_pendingAiPreview.value == null) return
        _pendingAiPreview.value = null
        _toastMessage.value = "Draft discarded"
    }

    fun dismissEditError() {
        _editState.value = EditUiState.Idle
    }

    fun saveManualEdit(newTitle: String, newBodyText: String) {
        val poem = _editablePoem.value ?: return
        val safeTitle = newTitle.trim().ifBlank { poem.poemTitle }.take(120)
        val parsedStanzas = newBodyText
            .replace("\r\n", "\n")
            .split(Regex("\\n\\s*\\n"))
            .map { block -> block.lines().map { it.trimEnd() }.joinToString("\n").trim() }
            .filter { it.isNotEmpty() }
            .take(24)

        if (parsedStanzas.isEmpty()) {
            _toastMessage.value = "Write at least one line before saving."
            return
        }

        _previousPoemSnapshot.value = poem
        val draft = GeneratedPoemDraft(
            poemTitle = safeTitle,
            detectedMood = poem.detectedMood.ifBlank { "Nostalgic" },
            finalMood = poem.finalMood.ifBlank { poem.detectedMood }.ifBlank { "Nostalgic" },
            poeticForm = poem.poeticForm.ifBlank { "Free Style" },
            stanzas = parsedStanzas,
            repetitionNote = poem.repetitionNote,
            recitationNotes = poem.recitationNotes,
            pauseMarks = poem.pauseMarks.take(parsedStanzas.size),
            suggestedRate = poem.suggestedRate,
            suggestedPitch = poem.suggestedPitch,
        )

        val updated = poem.copy(
            poemTitle = safeTitle,
            poemBody = draft.poemBody,
            stanzas = parsedStanzas,
        )
        _editablePoem.value = updated
        if (_activePoem.value?.id == poem.id) {
            _activePoem.value = updated
        }
        _toastMessage.value = "Changes saved"

        checkJob?.cancel()
        checkJob = viewModelScope.launch {
            if (poem.id.isNotBlank()) {
                repository.updateReshapedPoem(
                    userId = currentUserId,
                    poemId = poem.id,
                    selectedMood = updated.selectedMood.ifBlank { MOOD_MATCH_SONG },
                    draft = draft,
                ).onFailure {
                    _toastMessage.value = "Saved on screen, couldn't sync online right now."
                }
            }
            runOptionalCheck(updated)
        }
    }

    private suspend fun runOptionalCheck(poem: PoemRecord) {
        _manualCheckState.value = ManualCheckUiState.Checking
        try {
            val result = aiService.checkManualPoemEdit(
                songTitle = poem.songTitle,
                poemTitle = poem.poemTitle,
                stanzas = poem.stanzas,
            )
            _manualCheckState.value = ManualCheckUiState.Ready(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Optional spelling check failed", e)
            _manualCheckState.value = ManualCheckUiState.Idle
        }
    }

    fun applySingleSuggestion(suggestion: PoemCheckSuggestion) {
        val poem = _editablePoem.value ?: return
        val currentCheck = (_manualCheckState.value as? ManualCheckUiState.Ready)?.result ?: return

        val regex = Regex(Regex.escape(suggestion.originalText), RegexOption.IGNORE_CASE)
        val newTitle: String
        val newStanzas: List<String>

        val escapedReplacement = Regex.escapeReplacement(suggestion.suggestedText)
        if (suggestion.target == "title") {
            newTitle = if (poem.poemTitle.contains(suggestion.originalText)) {
                poem.poemTitle.replaceFirst(suggestion.originalText, suggestion.suggestedText)
            } else {
                poem.poemTitle.replaceFirst(regex, escapedReplacement)
            }
            newStanzas = poem.stanzas
        } else {
            newTitle = poem.poemTitle
            var replaced = false
            newStanzas = poem.stanzas.map { stanza ->
                if (replaced) {
                    stanza
                } else if (stanza.contains(suggestion.originalText)) {
                    replaced = true
                    stanza.replaceFirst(suggestion.originalText, suggestion.suggestedText)
                } else if (regex.containsMatchIn(stanza)) {
                    replaced = true
                    stanza.replaceFirst(regex, escapedReplacement)
                } else {
                    stanza
                }
            }
        }

        val remaining = currentCheck.suggestions.filterNot { it.id == suggestion.id }
        val didChange = newTitle != poem.poemTitle || newStanzas != poem.stanzas
        _manualCheckState.value = if (remaining.isEmpty()) {
            ManualCheckUiState.Idle
        } else {
            ManualCheckUiState.Ready(
                currentCheck.copy(
                    looksGood = false,
                    summary = if (remaining.size == 1) "1 suggestion left:" else "${remaining.size} suggestions left:",
                    suggestions = remaining,
                )
            )
        }

        if (!didChange) {
            _toastMessage.value = "Already updated"
            return
        }

        _previousPoemSnapshot.value = poem
        val draft = GeneratedPoemDraft(
            poemTitle = newTitle,
            detectedMood = poem.detectedMood.ifBlank { "Nostalgic" },
            finalMood = poem.finalMood.ifBlank { poem.detectedMood }.ifBlank { "Nostalgic" },
            poeticForm = poem.poeticForm.ifBlank { "Free Style" },
            stanzas = newStanzas,
            repetitionNote = poem.repetitionNote,
            recitationNotes = poem.recitationNotes,
            pauseMarks = poem.pauseMarks.take(newStanzas.size),
            suggestedRate = poem.suggestedRate,
            suggestedPitch = poem.suggestedPitch,
        )
        val updated = poem.copy(
            poemTitle = newTitle,
            poemBody = draft.poemBody,
            stanzas = newStanzas,
        )
        _editablePoem.value = updated
        if (_activePoem.value?.id == poem.id) {
            _activePoem.value = updated
        }
        _toastMessage.value = "Fixed \"${suggestion.originalText}\""

        viewModelScope.launch {
            if (poem.id.isNotBlank()) {
                repository.updateReshapedPoem(
                    userId = currentUserId,
                    poemId = poem.id,
                    selectedMood = updated.selectedMood.ifBlank { MOOD_MATCH_SONG },
                    draft = draft,
                )
            }
        }
    }

    fun discardSingleSuggestion(suggestionId: String) {
        val currentCheck = (_manualCheckState.value as? ManualCheckUiState.Ready)?.result ?: return
        val remaining = currentCheck.suggestions.filterNot { it.id == suggestionId }
        _manualCheckState.value = if (remaining.isEmpty()) {
            ManualCheckUiState.Idle
        } else {
            ManualCheckUiState.Ready(
                currentCheck.copy(
                    looksGood = false,
                    summary = if (remaining.size == 1) "1 suggestion left:" else "${remaining.size} suggestions left:",
                    suggestions = remaining,
                )
            )
        }
    }

    fun dismissManualCheck() {
        checkJob?.cancel()
        _manualCheckState.value = ManualCheckUiState.Idle
    }

    fun undoLastEdit() {
        val previous = _previousPoemSnapshot.value ?: return
        checkJob?.cancel()
        _previousPoemSnapshot.value = null
        _editablePoem.value = previous
        if (_activePoem.value?.id == previous.id) {
            _activePoem.value = previous
        }
        _manualCheckState.value = ManualCheckUiState.Idle
        _toastMessage.value = "Undid last change"

        if (previous.id.isNotBlank()) {
            viewModelScope.launch {
                val draft = GeneratedPoemDraft(
                    poemTitle = previous.poemTitle,
                    detectedMood = previous.detectedMood.ifBlank { "Nostalgic" },
                    finalMood = previous.finalMood.ifBlank { previous.detectedMood }.ifBlank { "Nostalgic" },
                    poeticForm = previous.poeticForm.ifBlank { "Free Style" },
                    stanzas = previous.stanzas,
                    repetitionNote = previous.repetitionNote,
                    recitationNotes = previous.recitationNotes,
                    pauseMarks = previous.pauseMarks,
                    suggestedRate = previous.suggestedRate,
                    suggestedPitch = previous.suggestedPitch,
                )
                repository.updateReshapedPoem(
                    userId = currentUserId,
                    poemId = previous.id,
                    selectedMood = previous.selectedMood.ifBlank { MOOD_MATCH_SONG },
                    draft = draft,
                )
            }
        }
    }
}
