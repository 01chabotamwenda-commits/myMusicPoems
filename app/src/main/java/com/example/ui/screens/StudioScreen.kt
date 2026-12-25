package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.audio.ListenRecorderState
import com.example.audio.SongPreviewState
import com.example.data.LyricsSearchResult
import com.example.data.PoemMood
import com.example.data.PoeticForm
import com.example.data.SampleSong
import com.example.data.SampleSongs
import com.example.ui.CraftUiState
import com.example.ui.LyricsSearchUiState
import com.example.ui.SongListenUiState
import com.example.ui.StudioFormState
import com.example.ui.components.TactileButton
import com.example.ui.components.TactileChip
import com.example.ui.components.TactileIconButton

@Composable
fun StudioScreen(
    form: StudioFormState,
    songSearchQuery: String,
    lyricsSearchState: LyricsSearchUiState,
    loadingLyricsId: String?,
    previewState: SongPreviewState,
    listenRecorderState: ListenRecorderState,
    songListenState: SongListenUiState,
    craftState: CraftUiState,
    onSongSearchQueryChange: (String) -> Unit,
    onSearchSongsClick: () -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onDismissListenStatus: () -> Unit,
    onSelectSearchResult: (LyricsSearchResult) -> Unit,
    onTogglePreview: (LyricsSearchResult) -> Unit,
    onDismissSearch: () -> Unit,
    onSongTitleChange: (String) -> Unit,
    onArtistChange: (String) -> Unit,
    onLyricsChange: (String) -> Unit,
    onMoodSelect: (PoemMood) -> Unit,
    onFormSelect: (PoeticForm) -> Unit,
    onSampleSelect: (SampleSong) -> Unit,
    onClearForm: () -> Unit,
    onCraftClick: () -> Unit,
    onDismissError: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val isCrafting = craftState is CraftUiState.Crafting
    val isListening = listenRecorderState.isRecording
    val isIdentifying = songListenState is SongListenUiState.Identifying

    var micDeniedMessage by remember { mutableStateOf<String?>(null) }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            micDeniedMessage = null
            onStartListening()
        } else {
            micDeniedMessage = context.getString(R.string.listen_mic_denied)
        }
    }

    val triggerListen = {
        keyboard?.hide()
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            micDeniedMessage = null
            onStartListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val openFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 18.dp)
                .widthIn(max = 620.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. PRIMARY HERO: Compact minimalist song search + Shazam-style Listen button
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.create_search_heading),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.search_song_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = songSearchQuery,
                        onValueChange = onSongSearchQueryChange,
                        placeholder = {
                            Text(
                                text = "Song or artist…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp),
                            )
                        },
                        trailingIcon = if (songSearchQuery.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { onSongSearchQueryChange("") },
                                    modifier = Modifier.testTag("clear_song_search_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.cd_clear_search),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboard?.hide()
                                onSearchSongsClick()
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("song_search_input"),
                    )

                    // Shazam-style Listen / Voice Song Finder Button
                    TactileIconButton(
                        onClick = {
                            if (isListening) onStopListening() else triggerListen()
                        },
                        containerColor = if (isListening) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (isListening) MaterialTheme.colorScheme.onError
                        else MaterialTheme.colorScheme.onPrimaryContainer,
                        borderColor = if (isListening) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                        visualSize = 42.dp,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("listen_song_button"),
                    ) {
                        if (isIdentifying) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Icon(
                                imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = if (isListening) stringResource(R.string.listen_stop)
                                else stringResource(R.string.cd_listen_song),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    TactileButton(
                        onClick = {
                            keyboard?.hide()
                            onSearchSongsClick()
                        },
                        enabled = lyricsSearchState !is LyricsSearchUiState.Searching,
                        depth = 2.dp,
                        contentPaddingHorizontal = 14.dp,
                        contentPaddingVertical = 12.dp,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("song_search_button"),
                    ) {
                        if (lyricsSearchState is LyricsSearchUiState.Searching) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(17.dp),
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.search_cta),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                // Live Listening / Audio Match Status
                AnimatedVisibility(visible = isListening || songListenState !is SongListenUiState.Idle || micDeniedMessage != null) {
                    when {
                        isListening -> {
                            ListeningBanner(
                                amplitude = listenRecorderState.amplitude,
                                secondsLeft = listenRecorderState.secondsLeft,
                                onStop = onStopListening,
                            )
                        }

                        songListenState is SongListenUiState.Identifying -> {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.listen_identifying),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }

                        songListenState is SongListenUiState.Found -> {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = songListenState.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = onDismissListenStatus) { Text("OK") }
                                }
                            }
                        }

                        songListenState is SongListenUiState.NotFound -> {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = songListenState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = onDismissListenStatus) { Text("OK") }
                                }
                            }
                        }

                        micDeniedMessage != null -> {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = micDeniedMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = { micDeniedMessage = null }) { Text("OK") }
                                }
                            }
                        }
                    }
                }

                // Search Results / States
                AnimatedVisibility(visible = lyricsSearchState !is LyricsSearchUiState.Idle) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (lyricsSearchState) {
                            LyricsSearchUiState.Idle -> Unit
                            LyricsSearchUiState.Searching -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(vertical = 2.dp),
                                ) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.searching_songs),
                                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            LyricsSearchUiState.Empty -> {
                                Text(
                                    text = stringResource(R.string.search_no_results),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 2.dp),
                                )
                            }

                            is LyricsSearchUiState.Error -> {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = lyricsSearchState.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(onClick = onDismissSearch) { Text("OK") }
                                    }
                                }
                            }

                            is LyricsSearchUiState.Results -> {
                                val matchNote = lyricsSearchState.matchNote
                                if (!matchNote.isNullOrBlank()) {
                                    Text(
                                        text = matchNote,
                                        style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(horizontal = 2.dp)
                                            .testTag("search_match_note"),
                                    )
                                }

                                if (loadingLyricsId != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.primary,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.loading_lyrics),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }

                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column {
                                        lyricsSearchState.items.forEachIndexed { idx, item ->
                                            val isRowLoading = loadingLyricsId == item.id
                                            val isPreviewActive = previewState.activeSongId == item.id
                                            val isPreviewPlaying = isPreviewActive && previewState.isPlaying
                                            val isPreviewLoading = isPreviewActive && previewState.isLoading

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable(enabled = loadingLyricsId == null) {
                                                        onSelectSearchResult(item)
                                                    }
                                                    .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp)
                                                    .testTag("search_result_$idx"),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                if (item.artworkUrl.isNotBlank()) {
                                                    AsyncImage(
                                                        model = item.artworkUrl,
                                                        contentDescription = item.trackName,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .size(40.dp)
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                                    )
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(40.dp)
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.MusicNote,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                }

                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        Text(
                                                            text = item.trackName,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false),
                                                        )
                                                        if (idx == 0 && item.isLikelyOriginal && !item.isRelatedFallback && matchNote.isNullOrBlank()) {
                                                            Surface(
                                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                                shape = RoundedCornerShape(4.dp),
                                                                modifier = Modifier.testTag("top_match_badge"),
                                                            ) {
                                                                Text(
                                                                    text = "Top match",
                                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                                )
                                                            }
                                                        }
                                                    }
                                                    val hasPreviewError = previewState.errorSongId == item.id
                                                    val sub = listOfNotNull(
                                                        item.artistName.takeIf { it.isNotBlank() },
                                                        item.formattedDuration.takeIf { it.isNotBlank() },
                                                        "Preview unavailable".takeIf { hasPreviewError },
                                                    ).joinToString(" · ")
                                                    if (sub.isNotBlank()) {
                                                        Text(
                                                            text = sub,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = if (hasPreviewError) MaterialTheme.colorScheme.error
                                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }

                                                if (isRowLoading) {
                                                    Box(
                                                        modifier = Modifier.size(48.dp),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        CircularProgressIndicator(
                                                            color = MaterialTheme.colorScheme.primary,
                                                            strokeWidth = 2.dp,
                                                            modifier = Modifier.size(17.dp),
                                                        )
                                                    }
                                                } else if (item.previewUrl.isNotBlank()) {
                                                    TactileIconButton(
                                                        onClick = { onTogglePreview(item) },
                                                        containerColor = if (isPreviewPlaying) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.surface,
                                                        contentColor = if (isPreviewPlaying) MaterialTheme.colorScheme.onPrimary
                                                        else MaterialTheme.colorScheme.primary,
                                                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                                        visualSize = 34.dp,
                                                        modifier = Modifier.testTag("preview_song_$idx"),
                                                    ) {
                                                        if (isPreviewLoading) {
                                                            CircularProgressIndicator(
                                                                color = MaterialTheme.colorScheme.primary,
                                                                strokeWidth = 2.dp,
                                                                modifier = Modifier.size(15.dp),
                                                            )
                                                        } else {
                                                            Icon(
                                                                imageVector = if (isPreviewPlaying) Icons.Rounded.Pause
                                                                else Icons.Rounded.PlayArrow,
                                                                contentDescription = stringResource(
                                                                    if (isPreviewPlaying) R.string.cd_preview_pause
                                                                    else R.string.cd_preview_play
                                                                ),
                                                                modifier = Modifier.size(17.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            if (idx < lyricsSearchState.items.lastIndex) {
                                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Subtle compact sample pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Try:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SampleSongs.forEach { sample ->
                        val isSelected = form.songTitle == sample.title && form.lyrics == sample.lyrics
                        Surface(
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(7.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(7.dp))
                                .clickable { onSampleSelect(sample) }
                                .testTag("sample_song_${sample.title.lowercase().replace(' ', '_')}"),
                        ) {
                            Text(
                                text = sample.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            // Hairline Editorial Divider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.create_or_paste),
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.1.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f),
                )
            }

            // 2. COMPACT OPEN-CANVAS INPUTS
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = form.songTitle,
                        onValueChange = onSongTitleChange,
                        label = { Text(stringResource(R.string.song_title_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = openFieldColors,
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("song_title_input"),
                    )
                    OutlinedTextField(
                        value = form.artist,
                        onValueChange = onArtistChange,
                        label = { Text("Artist") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = openFieldColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("artist_input"),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.lyrics_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Row {
                            TextButton(
                                onClick = {
                                    clipboard.getText()?.text?.let { pasted ->
                                        onLyricsChange(pasted)
                                    }
                                },
                                modifier = Modifier.testTag("paste_lyrics_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(stringResource(R.string.paste_lyrics))
                            }
                            if (form.lyrics.isNotBlank() || form.songTitle.isNotBlank()) {
                                TextButton(
                                    onClick = onClearForm,
                                    modifier = Modifier.testTag("clear_lyrics_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(stringResource(R.string.clear_lyrics))
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = form.lyrics,
                        onValueChange = onLyricsChange,
                        placeholder = { Text(stringResource(R.string.lyrics_placeholder)) },
                        minLines = 4,
                        maxLines = 9,
                        shape = RoundedCornerShape(10.dp),
                        colors = openFieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lyrics_input"),
                    )
                    Text(
                        text = "${form.lyrics.length} / 12,000 · Repeated choruses cleaned automatically",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 3. COMPACT MOOD & STYLE ROWS
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.mood_section_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = form.selectedMood.guidance,
                            style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PoemMood.selectableMoods.forEach { mood ->
                            val selected = form.selectedMood == mood
                            TactileChip(
                                selected = selected,
                                onClick = { onMoodSelect(mood) },
                                accentLipColor = if (mood == PoemMood.MATCH_SONG) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    mood.color
                                },
                                modifier = Modifier.testTag("mood_chip_${mood.id.lowercase()}"),
                            ) {
                                if (mood == PoemMood.MATCH_SONG) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(mood.color)
                                    )
                                }
                                Text(
                                    text = mood.label,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.form_section_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PoeticForm.entries.forEach { poeticForm ->
                            TactileChip(
                                selected = form.selectedForm == poeticForm,
                                onClick = { onFormSelect(poeticForm) },
                                modifier = Modifier.testTag("form_chip_${poeticForm.name.lowercase()}"),
                            ) {
                                Text(
                                    text = poeticForm.label,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = craftState is CraftUiState.Error) {
                val msg = (craftState as? CraftUiState.Error)?.message.orEmpty()
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onDismissError) { Text("OK") }
                    }
                }
            }

            // 4. SINGLE PRIMARY CTA
            TactileButton(
                onClick = onCraftClick,
                enabled = !isCrafting,
                fullWidth = true,
                depth = 2.dp,
                contentPaddingVertical = 13.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("craft_poem_button"),
            ) {
                if (isCrafting) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.crafting_poem),
                        style = MaterialTheme.typography.titleSmall,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.HistoryEdu,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = stringResource(R.string.extract_poem_cta),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }

        AnimatedVisibility(
            visible = isCrafting,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            CraftingOverlay()
        }
    }
}

@Composable
private fun ListeningBanner(
    amplitude: Float,
    secondsLeft: Int,
    onStop: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("listening_banner"),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(22.dp),
            ) {
                val multipliers = listOf(0.55f, 1.0f, 0.72f, 0.88f)
                multipliers.forEach { m ->
                    val h = (6f + 16f * (amplitude * m).coerceIn(0f, 1f)).dp
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(h)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${stringResource(R.string.listen_listening_title)} ${secondsLeft}s",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = stringResource(R.string.listen_listening_body),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = onStop) {
                Text(stringResource(R.string.listen_stop))
            }
        }
    }
}

@Composable
private fun CraftingOverlay() {
    val transition = rememberInfiniteTransition(label = "create_pulse")
    val scale by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_scale",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.92f))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.HistoryEdu,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = stringResource(R.string.crafting_poem),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.crafting_subtext),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
