package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    onToggleBookmarked: () -> Unit,
    onClearFilters: () -> Unit,
    onPoemClick: (PoemRecord) -> Unit,
    onToggleLike: (PoemRecord) -> Unit,
    onToggleBookmarkPoem: (PoemRecord) -> Unit,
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
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Couldn't load your anthology",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = uiState.message,
                        style = MaterialTheme.typography.bodySmall,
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
                        val matchesSaved = !filterState.bookmarkedOnly || poem.bookmarked
                        val matchesMood = filterState.selectedMoodFilter == null ||
                            poem.finalMood.ifBlank { poem.detectedMood }
                                .equals(filterState.selectedMoodFilter, ignoreCase = true)
                        val matchesQuery = q.isEmpty() ||
                            poem.poemTitle.lowercase().contains(q) ||
                            poem.songTitle.lowercase().contains(q) ||
                            poem.artist.lowercase().contains(q) ||
                            poem.poemBody.lowercase().contains(q)
                        matchesFav && matchesSaved && matchesMood && matchesQuery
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
                            .widthIn(max = 680.dp)
                            .align(Alignment.TopCenter),
                    ) {
                        Text(
                            text = "Your poem collection",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
                        )

                        OutlinedTextField(
                            value = filterState.searchQuery,
                            onValueChange = onSearchChange,
                            placeholder = { Text(stringResource(R.string.anthology_search_hint)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(19.dp),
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
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 6.dp)
                                .testTag("anthology_search_input"),
                        )

                        // Compact filter chips: All | Saved (bookmark) | Liked (heart) | Moods
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 18.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            val isAllSelected = filterState.selectedMoodFilter == null &&
                                !filterState.favoritesOnly && !filterState.bookmarkedOnly
                            TactileChip(
                                selected = isAllSelected,
                                onClick = onClearFilters,
                                modifier = Modifier.testTag("filter_all_chip"),
                            ) {
                                Text(
                                    text = "${stringResource(R.string.filter_all)} (${allPoems.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            TactileChip(
                                selected = filterState.bookmarkedOnly,
                                onClick = onToggleBookmarked,
                                modifier = Modifier.testTag("filter_saved_chip"),
                            ) {
                                Icon(
                                    imageVector = if (filterState.bookmarkedOnly) Icons.Rounded.Bookmark
                                    else Icons.Rounded.BookmarkBorder,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(R.string.filter_saved),
                                    style = MaterialTheme.typography.labelMedium,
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
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(R.string.filter_liked),
                                    style = MaterialTheme.typography.labelMedium,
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
                                        style = MaterialTheme.typography.labelMedium,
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
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = when {
                                            filterState.bookmarkedOnly -> "No saved poems yet. Tap the bookmark icon on any poem."
                                            filterState.favoritesOnly -> "No liked poems yet. Tap the heart icon on any poem."
                                            else -> "No poems match that filter."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                    TextButton(
                                        onClick = {
                                            onSearchChange("")
                                            onClearFilters()
                                        },
                                        modifier = Modifier.testTag("clear_anthology_filters_button"),
                                    ) {
                                        Text("Clear filters")
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    start = 18.dp,
                                    end = 18.dp,
                                    top = 8.dp,
                                    bottom = 24.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(filteredPoems, key = { it.id.ifBlank { it.poemTitle + it.songTitle } }) { poem ->
                                    PoemAnthologyCard(
                                        poem = poem,
                                        onClick = { onPoemClick(poem) },
                                        onToggleLike = { onToggleLike(poem) },
                                        onToggleBookmark = { onToggleBookmarkPoem(poem) },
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
    onToggleBookmark: () -> Unit,
) {
    val mood = poem.moodDisplay
    val excerpt = remember(poem.stanzas, poem.poemBody) {
        poem.stanzas.firstOrNull() ?: poem.poemBody
    }

    TactileCard(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("poem_card_${poem.id.ifBlank { "draft" }}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(mood.color.copy(alpha = 0.85f))
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = poem.poemTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val origin = if (poem.artist.isNotBlank()) {
                            "${poem.songTitle} · ${poem.artist}"
                        } else {
                            poem.songTitle
                        }
                        Text(
                            text = origin,
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row {
                        IconButton(
                            onClick = onToggleLike,
                            modifier = Modifier.testTag("favorite_card_${poem.id}"),
                        ) {
                            Icon(
                                imageVector = if (poem.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (poem.liked) "Unlike poem" else stringResource(R.string.cd_favorite),
                                tint = if (poem.liked) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        IconButton(
                            onClick = onToggleBookmark,
                            modifier = Modifier.testTag("bookmark_card_${poem.id}"),
                        ) {
                            Icon(
                                imageVector = if (poem.bookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = if (poem.bookmarked) "Remove saved bookmark"
                                else stringResource(R.string.cd_bookmark),
                                tint = if (poem.bookmarked) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }

                Text(
                    text = excerpt,
                    style = PoemVerseStyle.copy(
                        fontSize = TextUnit(14f, TextUnitType.Sp),
                        lineHeight = TextUnit(20f, TextUnitType.Sp),
                    ),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 10.dp),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PoemMoodBadge(moodName = poem.finalMood.ifBlank { poem.detectedMood })
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(5.dp),
                    ) {
                        Text(
                            text = poem.poeticForm,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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
            .widthIn(max = 380.dp)
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(
            model = R.drawable.img_anthology_empty_1798194475005,
            contentDescription = stringResource(R.string.cd_empty_anthology),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(12.dp)),
        )
        Text(
            text = stringResource(R.string.anthology_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.anthology_empty_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        TactileButton(
            onClick = onGoToStudio,
            depth = 2.dp,
            contentPaddingHorizontal = 22.dp,
            contentPaddingVertical = 12.dp,
            modifier = Modifier
                .padding(top = 4.dp)
                .testTag("empty_anthology_cta"),
        ) {
            Icon(
                imageVector = Icons.Rounded.HistoryEdu,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.anthology_empty_cta),
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }
}
