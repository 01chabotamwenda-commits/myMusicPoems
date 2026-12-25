package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.RecitationState
import com.example.audio.RecitationStatus
import com.example.audio.RecitationVoice
import com.example.audio.VoiceGender
import com.example.audio.buildRecitationLines
import com.example.data.PoemMood
import com.example.data.PoemRecord
import com.example.data.PoeticForm
import com.example.data.toShareableText
import com.example.ui.CraftUiState
import com.example.ui.components.PoemMoodBadge
import com.example.ui.components.TactileButton
import com.example.ui.components.TactileCard
import com.example.ui.components.TactileChip
import com.example.ui.components.TactileIconButton
import com.example.ui.theme.PoemVerseStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ReadingRoomScreen(
    poem: PoemRecord,
    recitationState: RecitationState,
    reshapeState: CraftUiState,
    isSaving: Boolean,
    onBack: () -> Unit,
    onPlayFromLine: (Int) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onSelectVoice: (RecitationVoice) -> Unit,
    onUseDeviceFallback: () -> Unit,
    onPaceChange: (Float) -> Unit,
    onToggleLike: () -> Unit,
    onToggleBookmark: () -> Unit,
    onSaveIfUnsaved: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReshape: (PoemMood, PoeticForm) -> Unit,
) {
    val context = LocalContext.current
    var showOriginalLyrics by remember { mutableStateOf(false) }
    var showDeliveryCues by remember { mutableStateOf(true) }
    var showCraftNotes by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showReshapeSheet by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    val structuredLines = remember(poem.stanzas) { buildRecitationLines(poem.stanzas) }
    val linesByStanza = remember(structuredLines) { structuredLines.groupBy { it.stanzaIndex } }

    // Keep the phone screen awake while preparing or reading the poem aloud
    val view = LocalView.current
    val keepScreenAwake = recitationState.status == RecitationStatus.PLAYING ||
        recitationState.status == RecitationStatus.SYNTHESIZING ||
        recitationState.status == RecitationStatus.PREPARING
    DisposableEffect(view, keepScreenAwake) {
        view.keepScreenOn = keepScreenAwake
        onDispose { view.keepScreenOn = false }
    }

    BackHandler {
        onStop()
        onBack()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    TactileIconButton(
                        onClick = {
                            onStop()
                            onBack()
                        },
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .testTag("reading_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
                title = {},
                actions = {
                    if (poem.id.isBlank()) {
                        TextButton(
                            onClick = onSaveIfUnsaved,
                            enabled = !isSaving,
                            modifier = Modifier.testTag("save_poem_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.save_to_anthology))
                        }
                    }
                    TactileIconButton(
                        onClick = {
                            onStop()
                            onEdit()
                        },
                        modifier = Modifier.testTag("reading_edit_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.cd_edit_poem),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    TactileIconButton(
                        onClick = onToggleLike,
                        contentColor = if (poem.liked) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("reading_favorite_button"),
                    ) {
                        Icon(
                            imageVector = if (poem.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (poem.liked) "Unlike poem" else stringResource(R.string.cd_favorite),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    TactileIconButton(
                        onClick = onToggleBookmark,
                        contentColor = if (poem.bookmarked) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("reading_bookmark_button"),
                    ) {
                        Icon(
                            imageVector = if (poem.bookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = if (poem.bookmarked) "Remove saved bookmark"
                            else stringResource(R.string.cd_bookmark),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Box {
                        TactileIconButton(
                            onClick = { showMoreMenu = true },
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .testTag("reading_more_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options",
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.share_poem)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    val sendIntent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        putExtra(Intent.EXTRA_TEXT, poem.toShareableText())
                                        type = "text/plain"
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, poem.poemTitle))
                                },
                                modifier = Modifier.testTag("share_poem_button"),
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.delete_poem),
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showDeleteDialog = true
                                },
                                modifier = Modifier.testTag("delete_poem_button"),
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            AudioReaderBar(
                recitationState = recitationState,
                onPlay = { onPlayFromLine(0) },
                onPause = onPause,
                onResume = onResume,
                onStop = onStop,
                onSeekFraction = onSeekFraction,
                onSelectVoice = onSelectVoice,
                onUseDeviceFallback = onUseDeviceFallback,
                onPaceChange = onPaceChange,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .widthIn(max = 640.dp)
                    .align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Header
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = poem.poemTitle,
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontSize = 32.sp,
                            lineHeight = 36.sp,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    val origin = if (poem.artist.isNotBlank()) {
                        "From \"${poem.songTitle}\" by ${poem.artist}"
                    } else {
                        "From \"${poem.songTitle}\""
                    }
                    Text(
                        text = origin,
                        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PoemMoodBadge(
                            moodName = poem.finalMood.ifBlank { poem.detectedMood },
                            prefix = "Mood:",
                        )
                        if (poem.isMoodShaped && poem.detectedMood.isNotBlank()) {
                            PoemMoodBadge(
                                moodName = poem.detectedMood,
                                prefix = "Song was:",
                            )
                        }
                        if (poem.poeticForm.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(5.dp),
                            ) {
                                Text(
                                    text = poem.poeticForm,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }

                // Segmented Toggle + Mood Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                        SegmentedButton(
                            selected = !showOriginalLyrics,
                            onClick = { showOriginalLyrics = false },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = 0,
                                count = 2,
                                baseShape = RoundedCornerShape(7.dp),
                            ),
                            modifier = Modifier.testTag("tab_poem_button"),
                        ) {
                            Text(stringResource(R.string.tab_poem))
                        }
                        SegmentedButton(
                            selected = showOriginalLyrics,
                            onClick = {
                                showOriginalLyrics = true
                                onStop()
                            },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = 1,
                                count = 2,
                                baseShape = RoundedCornerShape(7.dp),
                            ),
                            modifier = Modifier.testTag("tab_lyrics_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.tab_lyrics),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    TactileChip(
                        selected = true,
                        onClick = { showReshapeSheet = true },
                        modifier = Modifier.testTag("reshape_mood_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.reshape_mood_button),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                if (!showOriginalLyrics) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.tap_line_hint),
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.delivery_cues_toggle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Switch(
                                checked = showDeliveryCues,
                                onCheckedChange = { showDeliveryCues = it },
                                modifier = Modifier.testTag("delivery_cues_switch"),
                            )
                        }
                    }

                    // Poem sections with clickable lines
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        poem.stanzas.forEachIndexed { stanzaIdx, _ ->
                            val stanzaLines = linesByStanza[stanzaIdx].orEmpty()
                            val pauseCue = poem.pauseMarks.getOrNull(stanzaIdx)
                            val isActiveStanza = recitationState.activeStanzaIndex == stanzaIdx

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isActiveStanza) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                                        else Color.Transparent
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                AnimatedVisibility(visible = showDeliveryCues && !pauseCue.isNullOrBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(bottom = 5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.RecordVoiceOver,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = pauseCue.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }

                                stanzaLines.forEach { line ->
                                    val isActiveLine = recitationState.activeLineIndex == line.globalIndex
                                    val lineRequester = remember(line.globalIndex) { BringIntoViewRequester() }
                                    LaunchedEffect(isActiveLine, recitationState.status) {
                                        if (isActiveLine && recitationState.status == RecitationStatus.PLAYING) {
                                            lineRequester.bringIntoView()
                                        }
                                    }
                                    val bgColor by animateColorAsState(
                                        targetValue = if (isActiveLine) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                        } else {
                                            Color.Transparent
                                        },
                                        animationSpec = tween(200),
                                        label = "active_line_bg",
                                    )
                                    val indicatorColor by animateColorAsState(
                                        targetValue = if (isActiveLine) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color.Transparent
                                        },
                                        animationSpec = tween(200),
                                        label = "active_line_bar",
                                    )
                                    val textColor by animateColorAsState(
                                        targetValue = when {
                                            isActiveLine -> MaterialTheme.colorScheme.onPrimaryContainer
                                            recitationState.activeLineIndex >= 0 ->
                                                MaterialTheme.colorScheme.onBackground.copy(alpha = 0.68f)
                                            else -> MaterialTheme.colorScheme.onBackground
                                        },
                                        animationSpec = tween(200),
                                        label = "active_line_text",
                                    )

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .bringIntoViewRequester(lineRequester)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(bgColor)
                                            .clickable { onPlayFromLine(line.globalIndex) }
                                            .padding(horizontal = 6.dp, vertical = 5.dp)
                                            .testTag("poem_line_${line.globalIndex}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(3.dp)
                                                .height(18.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(indicatorColor)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = line.text,
                                            // Keep font size & weight constant to prevent line reflow, clipping, or overlap
                                            style = PoemVerseStyle.copy(
                                                fontSize = 18.sp,
                                                lineHeight = 28.sp,
                                            ),
                                            color = textColor,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (poem.recitationNotes.isNotBlank() || poem.repetitionNote.isNotBlank()) {
                        TactileCard(
                            depth = 3.dp,
                            onClick = { showCraftNotes = !showCraftNotes },
                            modifier = Modifier.testTag("craft_notes_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.GraphicEq,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.recitation_guide_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Icon(
                                        imageVector = if (showCraftNotes) Icons.Rounded.ExpandLess
                                        else Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                if (poem.recitationNotes.isNotBlank()) {
                                    Text(
                                        text = poem.recitationNotes,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                    )
                                }

                                AnimatedVisibility(visible = showCraftNotes && poem.repetitionNote.isNotBlank()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                            modifier = Modifier.padding(vertical = 4.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.repetition_note_title),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = poem.repetitionNote,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    TactileCard(depth = 3.dp) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Original Song Lyrics",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = poem.originalLyrics,
                                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            if (reshapeState is CraftUiState.Crafting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.88f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Updating your poem…",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            shape = RoundedCornerShape(10.dp),
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onStop()
                        onDelete()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_button"),
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showReshapeSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var pickedMood by remember(poem.finalMood) {
            mutableStateOf(PoemMood.fromNameOrDefault(poem.finalMood.ifBlank { poem.detectedMood }))
        }
        var pickedForm by remember { mutableStateOf(PoeticForm.AUTO) }

        ModalBottomSheet(
            onDismissRequest = { showReshapeSheet = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stringResource(R.string.reshape_sheet_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.reshape_sheet_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PoemMood.reshapeMoods.forEach { mood ->
                        TactileChip(
                            selected = pickedMood == mood,
                            onClick = { pickedMood = mood },
                            accentLipColor = mood.color,
                            modifier = Modifier.testTag("reshape_mood_chip_${mood.id.lowercase()}"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(mood.color)
                            )
                            Text(mood.label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                Text(
                    text = pickedMood.guidance,
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PoeticForm.entries.forEach { formOption ->
                        TactileChip(
                            selected = pickedForm == formOption,
                            onClick = { pickedForm = formOption },
                        ) {
                            Text(formOption.label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                TactileButton(
                    onClick = {
                        showReshapeSheet = false
                        onStop()
                        onReshape(pickedMood, pickedForm)
                    },
                    fullWidth = true,
                    depth = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("apply_reshape_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.apply_mood_cta),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioReaderBar(
    recitationState: RecitationState,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onSelectVoice: (RecitationVoice) -> Unit,
    onUseDeviceFallback: () -> Unit,
    onPaceChange: (Float) -> Unit,
) {
    val isPlaying = recitationState.status == RecitationStatus.PLAYING
    val isPaused = recitationState.status == RecitationStatus.PAUSED
    val isBusy = recitationState.status == RecitationStatus.SYNTHESIZING ||
        recitationState.status == RecitationStatus.PREPARING
    val activeGender = recitationState.selectedVoice.gender
    val genderToneVoices = remember(activeGender) { RecitationVoice.voicesFor(activeGender) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Row 1: Clear Female / Male / Phone selector + optional tone chip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VoiceGender.entries.forEach { gender ->
                    val selected = activeGender == gender
                    TactileChip(
                        selected = selected,
                        onClick = {
                            if (!selected) {
                                onSelectVoice(RecitationVoice.defaultForGender(gender))
                            }
                        },
                        contentPaddingHorizontal = 11.dp,
                        contentPaddingVertical = 6.dp,
                        minHeight = 36.dp,
                        modifier = Modifier.testTag("voice_gender_${gender.name.lowercase()}"),
                    ) {
                        if (gender == VoiceGender.DEVICE) {
                            Icon(
                                imageVector = Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = gender.label,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                if (activeGender != VoiceGender.DEVICE && genderToneVoices.size > 1) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    genderToneVoices.forEach { voice ->
                        val selected = recitationState.selectedVoice == voice
                        TactileChip(
                            selected = selected,
                            onClick = { onSelectVoice(voice) },
                            contentPaddingHorizontal = 10.dp,
                            contentPaddingVertical = 6.dp,
                            minHeight = 36.dp,
                            modifier = Modifier.testTag("voice_chip_${voice.id.lowercase()}"),
                        ) {
                            Text(
                                text = voice.displayName,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }

            // Status / Live Waveform Row (only shown when active)
            AnimatedVisibility(
                visible = !recitationState.statusMessage.isNullOrBlank() || isPlaying,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isPlaying) {
                        MiniWaveformIndicator()
                    }
                    Text(
                        text = recitationState.statusMessage ?: recitationState.selectedVoice.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (recitationState.isUsingAiAudio && recitationState.durationMs > 0) {
                        Text(
                            text = "${formatMs(recitationState.positionMs)} / ${formatMs(recitationState.durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Progress Scrubber (only while playing AI audio)
            if (recitationState.isUsingAiAudio && recitationState.durationMs > 0) {
                Slider(
                    value = recitationState.progressFraction,
                    onValueChange = onSeekFraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recite_seek_slider"),
                )
            }

            // Error banner with one-tap phone voice fallback
            if (!recitationState.errorBanner.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = recitationState.errorBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onUseDeviceFallback,
                            modifier = Modifier.testTag("use_device_voice_button"),
                        ) {
                            Text(stringResource(R.string.use_device_voice))
                        }
                    }
                }
            }

            // Compact Controls Row: Play/Pause + optional Stop + Speed slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TactileButton(
                    onClick = {
                        when {
                            isPlaying -> onPause()
                            isPaused -> onResume()
                            else -> onPlay()
                        }
                    },
                    enabled = !isBusy,
                    fullWidth = false,
                    depth = 2.dp,
                    contentPaddingHorizontal = 16.dp,
                    contentPaddingVertical = 9.dp,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .widthIn(min = 112.dp)
                        .testTag("recite_play_pause_button"),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            isPlaying -> stringResource(R.string.pause_label)
                            isPaused -> stringResource(R.string.resume_label)
                            isBusy -> "Preparing…"
                            else -> stringResource(R.string.recite_label)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }

                if (isPlaying || isPaused || isBusy) {
                    TactileIconButton(
                        onClick = onStop,
                        visualSize = 38.dp,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("recite_stop_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.cd_stop_recitation),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.pace_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Text(
                            text = String.format(Locale.US, "%.2fx", recitationState.paceMultiplier),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                    }
                    Slider(
                        value = recitationState.paceMultiplier,
                        onValueChange = onPaceChange,
                        valueRange = 0.75f..1.25f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recite_pace_slider"),
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniWaveformIndicator() {
    val transition = rememberInfiniteTransition(label = "eq")
    val bars = listOf(0, 150, 300, 100)
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(14.dp),
    ) {
        bars.forEachIndexed { idx, delay ->
            val heightFrac by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = 480 + delay,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                    ),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "bar_$idx",
            )
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((14f * heightFrac).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

private fun formatMs(ms: Int): String {
    val totalSecs = (ms / 1000).coerceAtLeast(0)
    val mins = totalSecs / 60
    val secs = totalSecs % 60
    return String.format(Locale.US, "%d:%02d", mins, secs)
}
