package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.appcheck.configureAppCheck
import com.example.audio.RecitationPlayer
import com.example.audio.RecitationStatus
import com.example.audio.SongListenRecorder
import com.example.audio.SongPreviewPlayer
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.LyricsSearchService
import com.example.data.PoemAiService
import com.example.data.PoemRepository
import com.example.data.ThemeMode
import com.example.data.ThemePreferences
import com.example.ui.AnthologyUiState
import com.example.ui.CadenceViewModel
import com.example.ui.components.AccountDialog
import com.example.ui.components.TactileIconButton
import com.example.ui.screens.AnthologyScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.EditPoemScreen
import com.example.ui.screens.ReadingRoomScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.CadenceTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels.
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge display and mount Compose hierarchy.
        enableEdgeToEdge()
        setContent {
            val prefs = remember { ThemePreferences(applicationContext) }
            val themeMode by prefs.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val isSystemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemDark
            }

            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
                onDispose {}
            }

            CadenceTheme(darkTheme = darkTheme) {
                AppContent(
                    themeMode = themeMode,
                    isDarkActive = darkTheme,
                    preferences = prefs,
                )
            }
        }
    }
}

private enum class CadenceTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    STUDIO(
        labelRes = R.string.nav_studio,
        selectedIcon = Icons.Rounded.HistoryEdu,
        unselectedIcon = Icons.Outlined.HistoryEdu,
        tag = "nav_studio_tab",
    ),
    EDIT(
        labelRes = R.string.nav_edit,
        selectedIcon = Icons.Rounded.EditNote,
        unselectedIcon = Icons.Outlined.EditNote,
        tag = "nav_edit_tab",
    ),
    ANTHOLOGY(
        labelRes = R.string.nav_anthology,
        selectedIcon = Icons.Rounded.LibraryBooks,
        unselectedIcon = Icons.Outlined.LibraryBooks,
        tag = "nav_anthology_tab",
    ),
}

@Composable
fun AppContent(
    themeMode: ThemeMode,
    isDarkActive: Boolean,
    preferences: ThemePreferences,
    auth: FirebaseAuth = Firebase.auth,
) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedCadenceApp(
                user = user,
                themeMode = themeMode,
                isDarkActive = isDarkActive,
                preferences = preferences,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedCadenceApp(
    user: FirebaseUser,
    themeMode: ThemeMode,
    isDarkActive: Boolean,
    preferences: ThemePreferences,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: CadenceViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CadenceViewModel(
                    repository = PoemRepository(db),
                    aiService = PoemAiService(),
                    lyricsSearchService = LyricsSearchService(),
                    currentUserId = user.uid,
                )
            }
        },
    )

    val recitationPlayer = remember(context) { RecitationPlayer(context) }
    val songPreviewPlayer = remember { SongPreviewPlayer() }
    val songListenRecorder = remember(context) { SongListenRecorder(context) }
    DisposableEffect(recitationPlayer, songPreviewPlayer, songListenRecorder) {
        onDispose {
            recitationPlayer.release()
            songPreviewPlayer.release()
            songListenRecorder.release()
        }
    }

    val preferredVoiceId by preferences.preferredVoiceId.collectAsStateWithLifecycle(initialValue = null)
    val anthologyState by viewModel.anthologyState.collectAsStateWithLifecycle()
    val studioForm by viewModel.studioForm.collectAsStateWithLifecycle()
    val songSearchQuery by viewModel.songSearchQuery.collectAsStateWithLifecycle()
    val lyricsSearchState by viewModel.lyricsSearchState.collectAsStateWithLifecycle()
    val loadingLyricsId by viewModel.loadingLyricsId.collectAsStateWithLifecycle()
    val craftState by viewModel.craftState.collectAsStateWithLifecycle()
    val reshapeState by viewModel.reshapeState.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val activePoem by viewModel.activePoem.collectAsStateWithLifecycle()
    val editablePoem by viewModel.editablePoem.collectAsStateWithLifecycle()
    val pendingAiPreview by viewModel.pendingAiPreview.collectAsStateWithLifecycle()
    val canUndoEdit by viewModel.canUndoEdit.collectAsStateWithLifecycle()
    val editMode by viewModel.editMode.collectAsStateWithLifecycle()
    val editChatMessages by viewModel.editChatMessages.collectAsStateWithLifecycle()
    val editState by viewModel.editState.collectAsStateWithLifecycle()
    val manualCheckState by viewModel.manualCheckState.collectAsStateWithLifecycle()
    val songListenState by viewModel.songListenState.collectAsStateWithLifecycle()
    val listenRecorderState by songListenRecorder.state.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val recitationState by recitationPlayer.state.collectAsStateWithLifecycle()
    val previewState by songPreviewPlayer.state.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(CadenceTab.STUDIO) }
    var showAccountDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val isKeyboardOpen = WindowInsets.ime.getBottom(density) > 0

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    LaunchedEffect(previewState.errorSongId) {
        if (previewState.errorSongId != null) {
            snackbarHostState.showSnackbar("Couldn't play preview for this song.")
        }
    }

    LaunchedEffect(activePoem?.id, activePoem?.stanzas, preferredVoiceId) {
        val poem = activePoem
        if (poem != null) {
            songPreviewPlayer.stop()
            songListenRecorder.cancel()
            recitationPlayer.loadPoem(poem, preferredVoiceId)
        } else {
            recitationPlayer.stop()
        }
    }

    val isPreviewPlaying = recitationState.status == RecitationStatus.PLAYING ||
        recitationState.status == RecitationStatus.SYNTHESIZING ||
        recitationState.status == RecitationStatus.PREPARING

    val poemCount = (anthologyState as? AnthologyUiState.Success)?.poems?.size ?: 0
    val userInitial = (user.displayName?.firstOrNull() ?: user.email?.firstOrNull() ?: 'C').uppercaseChar()

    val poemToRead = activePoem
    if (poemToRead != null) {
        ReadingRoomScreen(
            poem = poemToRead,
            recitationState = recitationState,
            reshapeState = reshapeState,
            isSaving = isSaving,
            onBack = { viewModel.closeActivePoem() },
            onPlayFromLine = { lineIndex -> recitationPlayer.play(poemToRead, lineIndex) },
            onPause = { recitationPlayer.pause() },
            onResume = { recitationPlayer.resume() },
            onStop = { recitationPlayer.stop() },
            onSeekFraction = { frac -> recitationPlayer.seekToFraction(frac) },
            onSelectVoice = { voice ->
                recitationPlayer.selectVoice(voice)
                scope.launch { preferences.setPreferredVoiceId(voice.id) }
            },
            onUseDeviceFallback = { recitationPlayer.playDeviceFallbackNow() },
            onPaceChange = { pace -> recitationPlayer.setPaceMultiplier(pace) },
            onToggleLike = { viewModel.toggleLike(poemToRead) },
            onToggleBookmark = { viewModel.toggleBookmarked(poemToRead) },
            onSaveIfUnsaved = { viewModel.saveActivePoemIfUnsaved() },
            onEdit = {
                viewModel.openEditorForCurrentPoem(poemToRead)
                currentTab = CadenceTab.EDIT
            },
            onDelete = { viewModel.deletePoem(poemToRead) },
            onReshape = { mood, form -> viewModel.reshapeActivePoem(mood, form) },
        )
    } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        CadenceTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (tab != CadenceTab.STUDIO) {
                                        songPreviewPlayer.stop()
                                        songListenRecorder.cancel()
                                    }
                                    if (tab != CadenceTab.EDIT) recitationPlayer.stop()
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(0.5.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    )
                }

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                            ),
                            title = {
                                Text(
                                    text = when (currentTab) {
                                        CadenceTab.STUDIO -> stringResource(R.string.studio_title)
                                        CadenceTab.EDIT -> stringResource(R.string.edit_title)
                                        CadenceTab.ANTHOLOGY -> stringResource(R.string.anthology_title)
                                    },
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            },
                            actions = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                                    modifier = Modifier.padding(end = 4.dp),
                                ) {
                                    TactileIconButton(
                                        onClick = {
                                            val nextMode = if (isDarkActive) ThemeMode.LIGHT else ThemeMode.DARK
                                            scope.launch { preferences.setThemeMode(nextMode) }
                                        },
                                        visualSize = 34.dp,
                                        modifier = Modifier.testTag("toggle_theme_button"),
                                    ) {
                                        Icon(
                                            imageVector = if (isDarkActive) Icons.Rounded.LightMode
                                            else Icons.Rounded.DarkMode,
                                            contentDescription = stringResource(R.string.cd_toggle_theme),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    TactileIconButton(
                                        onClick = { showAccountDialog = true },
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                        visualSize = 34.dp,
                                        modifier = Modifier.testTag("account_menu_button"),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = userInitial.toString(),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    },
                    bottomBar = {
                        // Hide bottom NavigationBar when keyboard is open so typing fields never get squeezed
                        if (!useNavRail && !isKeyboardOpen) {
                            Column {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                )
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 0.dp,
                                ) {
                                    CadenceTab.entries.forEach { tab ->
                                        val selected = currentTab == tab
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = {
                                                if (tab != CadenceTab.STUDIO) {
                                                    songPreviewPlayer.stop()
                                                    songListenRecorder.cancel()
                                                }
                                                if (tab != CadenceTab.EDIT) recitationPlayer.stop()
                                                currentTab = tab
                                            },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = stringResource(tab.labelRes),
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = stringResource(tab.labelRes),
                                                    style = MaterialTheme.typography.labelSmall,
                                                )
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                            ),
                                            modifier = Modifier.testTag(tab.tag),
                                        )
                                    }
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    when (currentTab) {
                        CadenceTab.STUDIO -> StudioScreen(
                            form = studioForm,
                            songSearchQuery = songSearchQuery,
                            lyricsSearchState = lyricsSearchState,
                            loadingLyricsId = loadingLyricsId,
                            previewState = previewState,
                            listenRecorderState = listenRecorderState,
                            songListenState = songListenState,
                            craftState = craftState,
                            onSongSearchQueryChange = { q ->
                                if (q.isBlank()) songPreviewPlayer.stop()
                                viewModel.updateSongSearchQuery(q)
                            },
                            onSearchSongsClick = {
                                songPreviewPlayer.stop()
                                viewModel.searchSongLyrics()
                            },
                            onStartListening = {
                                songPreviewPlayer.stop()
                                recitationPlayer.stop()
                                viewModel.dismissSongListenStatus()
                                scope.launch {
                                    val clip = songListenRecorder.recordClip()
                                    if (clip != null) {
                                        viewModel.identifySongClip(clip)
                                    }
                                }
                            },
                            onStopListening = { songListenRecorder.stopEarly() },
                            onDismissListenStatus = viewModel::dismissSongListenStatus,
                            onSelectSearchResult = { item ->
                                songPreviewPlayer.stop()
                                viewModel.selectLyricsSearchResult(item)
                            },
                            onTogglePreview = { item ->
                                songPreviewPlayer.togglePreview(item.id, item.previewUrl)
                            },
                            onDismissSearch = {
                                songPreviewPlayer.stop()
                                viewModel.dismissLyricsSearch()
                            },
                            onSongTitleChange = viewModel::updateSongTitle,
                            onArtistChange = viewModel::updateArtist,
                            onLyricsChange = viewModel::updateLyrics,
                            onMoodSelect = viewModel::updateSelectedMood,
                            onFormSelect = viewModel::updateSelectedForm,
                            onSampleSelect = { sample ->
                                songPreviewPlayer.stop()
                                viewModel.applySampleSong(sample)
                            },
                            onClearForm = {
                                songPreviewPlayer.stop()
                                viewModel.clearStudioForm()
                            },
                            onCraftClick = {
                                songPreviewPlayer.stop()
                                songListenRecorder.cancel()
                                viewModel.craftPoem(onPoemReady = {})
                            },
                            onDismissError = viewModel::dismissCraftError,
                            contentPadding = innerPadding,
                        )

                        CadenceTab.EDIT -> EditPoemScreen(
                            editablePoem = editablePoem,
                            pendingAiPreview = pendingAiPreview,
                            isPreviewPlaying = isPreviewPlaying,
                            editMode = editMode,
                            chatMessages = editChatMessages,
                            editState = editState,
                            manualCheckState = manualCheckState,
                            canUndo = canUndoEdit,
                            onEditModeChange = {
                                recitationPlayer.stop()
                                viewModel.setEditMode(it)
                            },
                            onSendMessage = {
                                recitationPlayer.stop()
                                viewModel.sendEditInstruction(it)
                            },
                            onDismissEditError = viewModel::dismissEditError,
                            onApplyAiPreview = {
                                recitationPlayer.stop()
                                viewModel.applyPendingAiPreview()
                            },
                            onDiscardAiPreview = {
                                recitationPlayer.stop()
                                viewModel.discardPendingAiPreview()
                            },
                            onTogglePreviewRead = { preview ->
                                if (isPreviewPlaying) {
                                    recitationPlayer.stop()
                                } else {
                                    recitationPlayer.loadPoem(preview, preferredVoiceId)
                                    recitationPlayer.play(preview, 0)
                                }
                            },
                            onSaveManualEdit = viewModel::saveManualEdit,
                            onApplySuggestion = viewModel::applySingleSuggestion,
                            onDiscardSuggestion = viewModel::discardSingleSuggestion,
                            onDismissManualCheck = viewModel::dismissManualCheck,
                            onUndo = {
                                recitationPlayer.stop()
                                viewModel.undoLastEdit()
                            },
                            onReadPoem = {
                                recitationPlayer.stop()
                                viewModel.openPoem(it)
                            },
                            onGoToCreate = {
                                recitationPlayer.stop()
                                currentTab = CadenceTab.STUDIO
                            },
                            onGoToSaved = {
                                recitationPlayer.stop()
                                currentTab = CadenceTab.ANTHOLOGY
                            },
                            contentPadding = innerPadding,
                        )

                        CadenceTab.ANTHOLOGY -> AnthologyScreen(
                            uiState = anthologyState,
                            filterState = filterState,
                            onSearchChange = viewModel::updateSearchQuery,
                            onMoodFilterClick = viewModel::updateMoodFilter,
                            onToggleFavorites = viewModel::toggleFavoritesOnly,
                            onToggleBookmarked = viewModel::toggleBookmarkedOnly,
                            onClearFilters = viewModel::clearAnthologyFilters,
                            onPoemClick = viewModel::openPoem,
                            onToggleLike = viewModel::toggleLike,
                            onToggleBookmarkPoem = viewModel::toggleBookmarked,
                            onGoToStudio = { currentTab = CadenceTab.STUDIO },
                            contentPadding = innerPadding,
                        )
                    }
                }
            }
        }
    }

    if (showAccountDialog) {
        AccountDialog(
            user = user,
            poemCount = poemCount,
            themeMode = themeMode,
            onThemeModeChange = { mode ->
                scope.launch { preferences.setThemeMode(mode) }
            },
            onDismiss = { showAccountDialog = false },
            onSignOut = {
                showAccountDialog = false
                songPreviewPlayer.stop()
                songListenRecorder.cancel()
                recitationPlayer.stop()
                signOut(credentialManager = credentialManager, scope = scope)
            },
        )
    }
}
