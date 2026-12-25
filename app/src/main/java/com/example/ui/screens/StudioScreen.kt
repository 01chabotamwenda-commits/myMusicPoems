package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.LyricsSearchResult
import com.example.data.PoemMood
import com.example.data.PoeticForm
import com.example.data.SampleSong
import com.example.data.SampleSongs
import com.example.ui.CraftUiState
import com.example.ui.LyricsSearchUiState
import com.example.ui.StudioFormState
import com.example.ui.components.TactileButton
import com.example.ui.components.TactileCard
import com.example.ui.components.TactileChip
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.VellumInk
import com.example.ui.theme.WarmGoldPrimary

@Composable
fun StudioScreen(
    form: StudioFormState,
    songSearchQuery: String,
    lyricsSearchState: LyricsSearchUiState,
    craftState: CraftUiState,
    onSongSearchQueryChange: (String) -> Unit,
    onSearchSongsClick: () -> Unit,
    onSelectSearchResult: (LyricsSearchResult) -> Unit,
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
    val scrollState = rememberScrollState()
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val isCrafting = craftState is CraftUiState.Crafting

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_banner_1798194473439)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .imePadding()
                .padding(horizontal = 20.dp)
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // Atmospheric Editorial Banner with tactile lift
            TactileCard(
                depth = 4.dp,
                containerColor = ObsidianSurface,
                shadowColor = Color(0xFF0E0906),
                borderColor = WarmGoldPrimary.copy(alpha = 0.25f),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 7.2f),
                ) {
                    AsyncImage(
                        model = R.drawable.img_studio_banner_1798194473439,
                        contentDescription = stringResource(R.string.cd_studio_banner),
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to ObsidianSurface.copy(alpha = 0.90f),
                                    0.58f to ObsidianSurface.copy(alpha = 0.45f),
                                    1.0f to Color.Transparent,
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(horizontal = 22.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.studio_banner_eyebrow),
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.0.sp),
                            color = WarmGoldPrimary,
                        )
                        Text(
                            text = stringResource(R.string.studio_banner_headline),
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 27.sp,
                                lineHeight = 31.sp,
                            ),
                            color = VellumInk,
                        )
                    }
                }
            }

            // Free Auto-Search for Song Lyrics Card
            TactileCard(depth = 4.dp) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LibraryMusic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.search_song_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.search_song_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = songSearchQuery,
                            onValueChange = onSongSearchQueryChange,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.search_song_hint),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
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
                                        )
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    keyboard?.hide()
                                    onSearchSongsClick()
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                                unfocusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.45f),
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("song_search_input"),
                        )

                        TactileButton(
                            onClick = {
                                keyboard?.hide()
                                onSearchSongsClick()
                            },
                            enabled = lyricsSearchState !is LyricsSearchUiState.Searching,
                            depth = 4.dp,
                            contentPaddingHorizontal = 16.dp,
                            contentPaddingVertical = 12.dp,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .width(102.dp)
                                .testTag("song_search_button"),
                        ) {
                            if (lyricsSearchState is LyricsSearchUiState.Searching) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.search_cta),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }

                    // Search Results / States
                    AnimatedVisibility(visible = lyricsSearchState !is LyricsSearchUiState.Idle) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            when (lyricsSearchState) {
                                LyricsSearchUiState.Idle -> Unit
                                LyricsSearchUiState.Searching -> {
                                    Text(
                                        text = stringResource(R.string.searching_songs),
                                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                LyricsSearchUiState.Empty -> {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.search_no_results),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(12.dp),
                                        )
                                    }
                                }

                                is LyricsSearchUiState.Error -> {
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = lyricsSearchState.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.weight(1f),
                                            )
                                            TextButton(onClick = onDismissSearch) {
                                                Text("OK")
                                            }
                                        }
                                    }
                                }

                                is LyricsSearchUiState.Results -> {
                                    Surface(
                                        color = MaterialTheme.colorScheme.background,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(
                                                1.dp,
                                                MaterialTheme.colorScheme.outlineVariant,
                                                RoundedCornerShape(14.dp)
                                            ),
                                    ) {
                                        Column {
                                            lyricsSearchState.items.forEachIndexed { idx, item ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable { onSelectSearchResult(item) }
                                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                                        .testTag("search_result_$idx"),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.MusicNote,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = item.trackName,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        val sub = listOfNotNull(
                                                            item.artistName.takeIf { it.isNotBlank() },
                                                            item.albumName.takeIf { it.isNotBlank() },
                                                        ).joinToString(" · ")
                                                        if (sub.isNotBlank()) {
                                                            Text(
                                                                text = sub,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                    Column(horizontalAlignment = Alignment.End) {
                                                        if (item.formattedDuration.isNotBlank()) {
                                                            Text(
                                                                text = item.formattedDuration,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            )
                                                        }
                                                        Text(
                                                            text = item.source,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary,
                                                        )
                                                    }
                                                }
                                                if (idx < lyricsSearchState.items.lastIndex) {
                                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick-try sample songs strip
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.try_sample),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SampleSongs.forEach { sample ->
                        val isSelected = form.songTitle == sample.title && form.lyrics == sample.lyrics
                        TactileChip(
                            selected = isSelected,
                            onClick = { onSampleSelect(sample) },
                            modifier = Modifier.testTag("sample_song_${sample.title.lowercase().replace(' ', '_')}"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Column {
                                Text(
                                    text = sample.title,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Text(
                                    text = sample.moodHint,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                }
            }

            // Song Details & Manual Lyrics Card
            TactileCard(depth = 4.dp) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.6f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.4f),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = form.songTitle,
                            onValueChange = onSongTitleChange,
                            label = { Text(stringResource(R.string.song_title_label)) },
                            placeholder = { Text(stringResource(R.string.song_title_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("song_title_input"),
                        )
                        OutlinedTextField(
                            value = form.artist,
                            onValueChange = onArtistChange,
                            label = { Text(stringResource(R.string.artist_label)) },
                            placeholder = { Text(stringResource(R.string.artist_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("artist_input"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.lyrics_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.size(4.dp))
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
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text(stringResource(R.string.clear_lyrics))
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = form.lyrics,
                        onValueChange = onLyricsChange,
                        placeholder = { Text(stringResource(R.string.lyrics_placeholder)) },
                        minLines = 6,
                        maxLines = 12,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lyrics_input"),
                    )

                    Text(
                        text = "${form.lyrics.length} / 12,000 characters · Repeated choruses are distilled gracefully.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Emotional Mood Selector with 3D tactile chips
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.mood_section_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.mood_section_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(mood.color)
                                )
                            }
                            Text(
                                text = mood.label,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                Text(
                    text = form.selectedMood.guidance,
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Poetic Form Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.form_section_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PoeticForm.entries.forEach { poeticForm ->
                        val selected = form.selectedForm == poeticForm
                        TactileChip(
                            selected = selected,
                            onClick = { onFormSelect(poeticForm) },
                            modifier = Modifier.testTag("form_chip_${poeticForm.name.lowercase()}"),
                        ) {
                            Text(
                                text = poeticForm.label,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            // Error Notice
            AnimatedVisibility(visible = craftState is CraftUiState.Error) {
                val msg = (craftState as? CraftUiState.Error)?.message.orEmpty()
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onDismissError) {
                            Text("OK")
                        }
                    }
                }
            }

            // Tactile 3D Primary Craft Button
            TactileButton(
                onClick = onCraftClick,
                enabled = !isCrafting,
                depth = 6.dp,
                contentPaddingVertical = 16.dp,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("craft_poem_button"),
            ) {
                if (isCrafting) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.size(12.dp))
                    Text(
                        text = stringResource(R.string.crafting_poem),
                        style = MaterialTheme.typography.titleMedium,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.size(10.dp))
                    Text(
                        text = stringResource(R.string.extract_poem_cta),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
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
private fun CraftingOverlay() {
    val transition = rememberInfiniteTransition(label = "craft_pulse")
    val scale by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_scale",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.88f))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(
                text = stringResource(R.string.crafting_poem),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.crafting_subtext),
                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
