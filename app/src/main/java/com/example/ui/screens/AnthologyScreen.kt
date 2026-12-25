package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.PoemMood
import com.example.data.PoemRecord
import com.example.ui.AnthologyFilterState
import com.example.ui.AnthologyUiState
import com.example.ui.components.PoemMoodBadge
import com.example.ui.components.TactileButton
import com.example.ui.components.TactileCard
import com.example.ui.components.TactileChip
import com.example.ui.theme.PoemVerseStyle

@Composable
fun AnthologyScreen(
    uiState: AnthologyUiState,
    filterState: AnthologyFilterState,
    onSearchChange: (String) -> Unit,
    onMoodFilterClick: (String?) -> Unit,
    onToggleFavorites: () -> Unit,
    onPoemClick: (PoemRecord) -> Unit,
    onToggleLike: (PoemRecord) -> Unit,
    onGoToStudio: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        when (uiState) {
            AnthologyUiState.Loading -> {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            is AnthologyUiState.Error -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Couldn't load your anthology",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = uiState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            is AnthologyUiState.Success -> {
                val allPoems = uiState.poems
                val availableMoods = remember(allPoems) {
                    allPoems.map { it.finalMood.ifBlank { it.detectedMood } }
                        .filter { it.isNotBlank() }
                        .distinct()
                }
                val filteredPoems = remember(allPoems, filterState) {
                    val q = filterState.searchQuery.trim().lowercase()
                    allPoems.filter { poem ->
                        val matchesFav = !filterState.favoritesOnly || poem.liked
                        val matchesMood = filterState.selectedMoodFilter == null ||
                            poem.finalMood.equals(filterState.selectedMoodFilter, ignoreCase = true)
                        val matchesQuery = q.isEmpty() ||
                            poem.poemTitle.lowercase().contains(q) ||
                            poem.songTitle.lowercase().contains(q) ||
                            poem.artist.lowercase().contains(q) ||
                            poem.poemBody.lowercase().contains(q)
                        matchesFav && matchesMood && matchesQuery
                    }
                }

                if (allPoems.isEmpty()) {
                    EmptyAnthologyState(
                        onGoToStudio = onGoToStudio,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                            .align(Alignment.TopCenter),
                    ) {
                        OutlinedTextField(
                            value = filterState.searchQuery,
                            onValueChange = onSearchChange,
                            placeholder = { Text(stringResource(R.string.anthology_search_hint)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                )
                            },
                            trailingIcon = if (filterState.searchQuery.isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = { onSearchChange("") },
                                        modifier = Modifier.testTag("clear_search_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.cd_clear_search),
                                        )
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 8.dp)
                                .testTag("anthology_search_input"),
                        )

                        // Tactile Filter chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TactileChip(
                                selected = filterState.selectedMoodFilter == null && !filterState.favoritesOnly,
                                onClick = {
                                    onMoodFilterClick(null)
                                    if (filterState.favoritesOnly) onToggleFavorites()
                                },
                                modifier = Modifier.testTag("filter_all_chip"),
                            ) {
                                Text(
                                    text = "${stringResource(R.string.filter_all)} (${allPoems.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                            TactileChip(
                                selected = filterState.favoritesOnly,
                                onClick = onToggleFavorites,
                                modifier = Modifier.testTag("filter_favorites_chip"),
                            ) {
                                Icon(
                                    imageVector = if (filterState.favoritesOnly) Icons.Rounded.Favorite
                                    else Icons.Rounded.FavoriteBorder,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.filter_liked),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                            availableMoods.forEach { moodName ->
                                val mood = PoemMood.fromNameOrDefault(moodName)
                                TactileChip(
                                    selected = filterState.selectedMoodFilter.equals(moodName, ignoreCase = true),
                                    onClick = { onMoodFilterClick(moodName) },
                                    accentLipColor = mood.color,
                                    modifier = Modifier.testTag("filter_mood_${moodName.lowercase()}"),
                                ) {
                                    Text(
                                        text = mood.label,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }

                        if (filteredPoems.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "No poems match that filter yet.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = 10.dp,
                                    bottom = 28.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(filteredPoems, key = { it.id.ifBlank { it.poemTitle + it.songTitle } }) { poem ->
                                    PoemAnthologyCard(
                                        poem = poem,
                                        onClick = { onPoemClick(poem) },
                                        onToggleLike = { onToggleLike(poem) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PoemAnthologyCard(
    poem: PoemRecord,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
) {
    val mood = poem.moodDisplay
    val excerpt = remember(poem.stanzas, poem.poemBody) {
        poem.stanzas.firstOrNull() ?: poem.poemBody
    }

    TactileCard(
        depth = 4.dp,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("poem_card_${poem.id.ifBlank { "draft" }}"),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(152.dp)
                    .background(mood.color.copy(alpha = 0.85f))
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = poem.poemTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val origin = if (poem.artist.isNotBlank()) {
                            "From \"${poem.songTitle}\" · ${poem.artist}"
                        } else {
                            "From \"${poem.songTitle}\""
                        }
                        Text(
                            text = origin,
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onToggleLike,
                        modifier = Modifier.testTag("favorite_card_${poem.id}"),
                    ) {
                        Icon(
                            imageVector = if (poem.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = stringResource(R.string.cd_favorite),
                            tint = if (poem.liked) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }

                Text(
                    text = excerpt,
                    style = PoemVerseStyle.copy(
                        fontSize = TextUnit(15f, TextUnitType.Sp),
                        lineHeight = TextUnit(23f, TextUnitType.Sp),
                    ),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 10.dp),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    PoemMoodBadge(moodName = poem.finalMood.ifBlank { poem.detectedMood })
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            text = poem.poeticForm,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyAnthologyState(
    onGoToStudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_anthology_empty_1798194475005)
    } else {
        null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AsyncImage(
            model = R.drawable.img_anthology_empty_1798194475005,
            contentDescription = stringResource(R.string.cd_empty_anthology),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth(0.82f)
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(24.dp)),
        )
        Text(
            text = stringResource(R.string.anthology_empty_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.anthology_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        TactileButton(
            onClick = onGoToStudio,
            depth = 5.dp,
            contentPaddingHorizontal = 24.dp,
            contentPaddingVertical = 14.dp,
            modifier = Modifier
                .padding(top = 6.dp)
                .testTag("empty_anthology_cta"),
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.anthology_empty_cta),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}
