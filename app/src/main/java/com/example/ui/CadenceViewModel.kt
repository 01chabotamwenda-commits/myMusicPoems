package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GeneratedPoemDraft
import com.example.data.LyricsSearchResult
import com.example.data.LyricsSearchService
import com.example.data.MOOD_MATCH_SONG
import com.example.data.PoemAiService
import com.example.data.PoemMood
import com.example.data.PoemRecord
import com.example.data.PoemRepository
import com.example.data.PoeticForm
import com.example.data.SampleSong
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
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
    data class Results(val items: List<LyricsSearchResult>) : LyricsSearchUiState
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
)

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
            Log.w(TAG, "Error observing anthology", rootError)
            emit(AnthologyUiState.Error(rootError.message ?: "Unable to load your anthology."))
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

    private val _craftState = MutableStateFlow<CraftUiState>(CraftUiState.Idle)
    val craftState: StateFlow<CraftUiState> = _craftState.asStateFlow()

    private val _reshapeState = MutableStateFlow<CraftUiState>(CraftUiState.Idle)
    val reshapeState: StateFlow<CraftUiState> = _reshapeState.asStateFlow()

    private val _filterState = MutableStateFlow(AnthologyFilterState())
    val filterState: StateFlow<AnthologyFilterState> = _filterState.asStateFlow()

    private val _activePoem = MutableStateFlow<PoemRecord?>(null)
    val activePoem: StateFlow<PoemRecord?> = _activePoem.asStateFlow()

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

        viewModelScope.launch {
            _lyricsSearchState.value = LyricsSearchUiState.Searching
            val result = lyricsSearchService.searchSongs(
                query = query,
                artistHint = _studioForm.value.artist,
            )
            result.onSuccess { items ->
                _lyricsSearchState.value = if (items.isEmpty()) {
                    LyricsSearchUiState.Empty
                } else {
                    LyricsSearchUiState.Results(items)
                }
            }.onFailure { err ->
                _lyricsSearchState.value = LyricsSearchUiState.Error(
                    err.localizedMessage ?: "Couldn't reach lyrics search. Check your connection or paste manually."
                )
            }
        }
    }

    fun selectLyricsSearchResult(item: LyricsSearchResult) {
        _studioForm.value = _studioForm.value.copy(
            songTitle = item.trackName.take(120),
            artist = item.artistName.take(120),
            lyrics = item.plainLyrics.take(12000),
        )
        _lyricsSearchState.value = LyricsSearchUiState.Idle
        _craftState.value = CraftUiState.Idle
        _toastMessage.value = "Loaded lyrics for \"${item.trackName}\""
    }

    fun dismissLyricsSearch() {
        _lyricsSearchState.value = LyricsSearchUiState.Idle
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
            favoritesOnly = !_filterState.value.favoritesOnly
        )
    }

    fun openPoem(poem: PoemRecord) {
        _activePoem.value = poem
        _reshapeState.value = CraftUiState.Idle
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
                        _toastMessage.value = "Saved to your anthology"
                        previewPoem.copy(id = newId)
                    },
                    onFailure = { err ->
                        Log.w(TAG, "Auto-save failed; opening unsaved draft", err)
                        _toastMessage.value = "Poem ready. Tap Save to sync when online."
                        previewPoem
                    }
                )

                _activePoem.value = finalPoem
                _craftState.value = CraftUiState.Idle
                onPoemReady()
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Poem crafting timed out", e)
                _craftState.value = CraftUiState.Error(
                    "Crafting took a little too long. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Poem crafting failed", e)
                _craftState.value = CraftUiState.Error(
                    e.localizedMessage ?: "Couldn't craft a poem right now. Please try again."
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
                        _toastMessage.value = "Updated view, but failed to sync changes."
                    }.onSuccess {
                        _toastMessage.value = "Reshaped to ${draft.finalMood}"
                    }
                } else {
                    _toastMessage.value = "Reshaped to ${draft.finalMood}"
                }

                _activePoem.value = updated
                _reshapeState.value = CraftUiState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Reshape timed out", e)
                _reshapeState.value = CraftUiState.Error("Reshaping timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Reshape failed", e)
                _reshapeState.value = CraftUiState.Error(
                    e.localizedMessage ?: "Couldn't reshape poem right now."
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
                    _activePoem.value = current.copy(id = newId)
                    _toastMessage.value = "Saved to your anthology"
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
        if (poem.id.isBlank()) return
        viewModelScope.launch {
            val result = repository.toggleLiked(currentUserId, poem.id, nextLiked)
            result.onFailure {
                if (_activePoem.value?.id == poem.id) {
                    _activePoem.value = _activePoem.value?.copy(liked = !nextLiked)
                }
                _toastMessage.value = "Couldn't update favorite status."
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
                _toastMessage.value = "Removed from anthology"
                onDeleted()
            }.onFailure {
                _toastMessage.value = "Couldn't delete poem. Please try again."
            }
        }
    }
}
