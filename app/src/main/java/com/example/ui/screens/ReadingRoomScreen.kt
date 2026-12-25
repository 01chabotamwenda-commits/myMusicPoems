package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.RecitationState
import com.example.audio.RecitationStatus
import com.example.audio.buildRecitationLines
import com.example.data.PoemMood
import com.example.data.PoemRecord
import com.example.data.PoeticForm
import com.example.data.toShareableText
import com.example.ui.CraftUiState
import com.example.ui.components.PoemMoodBadge
import com.example.ui.theme.PoemVerseStyle

@OptIn(ExperimentalMaterial3Api::class)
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
    onPaceChange: (Float) -> Unit,
    onToggleLike: () -> Unit,
    onSaveIfUnsaved: () -> Unit,
    onDelete: () -> Unit,
    onReshape: (PoemMood, PoeticForm) -> Unit,
) {
    val context = LocalContext.current
    var showOriginalLyrics by remember { mutableStateOf(false) }
    var showDeliveryCues by remember { mutableStateOf(true) }
    var showCraftNotes by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showReshapeSheet by remember { mutableStateOf(false) }

    val structuredLines = remember(poem.stanzas) { buildRecitationLines(poem.stanzas) }
    val linesByStanza = remember(structuredLines) { structuredLines.groupBy { it.stanzaIndex } }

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
                    IconButton(
                        onClick = {
                            onStop()
                            onBack()
                        },
                        modifier = Modifier.testTag("reading_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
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
                    IconButton(
                        onClick = onToggleLike,
                        modifier = Modifier.testTag("reading_favorite_button"),
                    ) {
                        Icon(
                            imageVector = if (poem.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = stringResource(R.string.cd_favorite),
                            tint = if (poem.liked) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = {
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, poem.toShareableText())
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, poem.poemTitle))
                        },
                        modifier = Modifier.testTag("share_poem_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.cd_share),
                        )
                    }
                    IconButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier.testTag("delete_poem_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete),
                        )
                    }
                },
            )
        },
        bottomBar = {
            RecitationConsole(
                recitationState = recitationState,
                onPlay = { onPlayFromLine(0) },
                onPause = onPause,
                onResume = onResume,
                onStop = onStop,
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
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 640.dp)
                    .align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Header: Title + Song Origin + Mood pills
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = poem.poemTitle,
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontSize = 34.sp,
                            lineHeight = 38.sp,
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
                            prefix = if (poem.isMoodShaped) "Shaped:" else "Mood:",
                        )
                        if (poem.isMoodShaped && poem.detectedMood.isNotBlank()) {
                            PoemMoodBadge(
                                moodName = poem.detectedMood,
                                prefix = "Song was:",
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(50),
                        ) {
                            Text(
                                text = poem.poeticForm,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                // Segmented View Toggle + Reshape mood action
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                        SegmentedButton(
                            selected = !showOriginalLyrics,
                            onClick = { showOriginalLyrics = false },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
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
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            modifier = Modifier.testTag("tab_lyrics_button"),
                        ) {
                            Text(stringResource(R.string.tab_lyrics))
                        }
                    }
                    OutlinedButton(
                        onClick = { showReshapeSheet = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("reshape_mood_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Mood",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                if (!showOriginalLyrics) {
                    // Subtle Delivery Cues toggle & hint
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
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

                    // Poem Stanzas with Interactive Teleprompter Lines
                    Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
                        poem.stanzas.forEachIndexed { stanzaIdx, _ ->
                            val stanzaLines = linesByStanza[stanzaIdx].orEmpty()
                            val pauseCue = poem.pauseMarks.getOrNull(stanzaIdx)
                            val isActiveStanza = recitationState.activeStanzaIndex == stanzaIdx

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        if (isActiveStanza) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                        else Color.Transparent
                                    )
                                    .padding(horizontal = if (isActiveStanza) 14.dp else 4.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                AnimatedVisibility(visible = showDeliveryCues && !pauseCue.isNullOrBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.RecordVoiceOver,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = pauseCue.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                        )
                                    }
                                }

                                stanzaLines.forEach { line ->
                                    val isActiveLine = recitationState.activeLineIndex == line.globalIndex
                                    val bgColor by animateColorAsState(
                                        targetValue = if (isActiveLine) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)
                                        } else {
                                            Color.Transparent
                                        },
                                        animationSpec = tween(220),
                                        label = "active_line_bg",
                                    )
                                    val textColor by animateColorAsState(
                                        targetValue = when {
                                            isActiveLine -> MaterialTheme.colorScheme.onPrimaryContainer
                                            recitationState.activeLineIndex >= 0 ->
                                                MaterialTheme.colorScheme.onBackground.copy(alpha = 0.56f)
                                            else -> MaterialTheme.colorScheme.onBackground
                                        },
                                        animationSpec = tween(220),
                                        label = "active_line_text",
                                    )

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(bgColor)
                                            .clickable { onPlayFromLine(line.globalIndex) }
                                            .padding(horizontal = 8.dp, vertical = 5.dp)
                                            .testTag("poem_line_${line.globalIndex}"),
                                    ) {
                                        Text(
                                            text = line.text,
                                            style = PoemVerseStyle.copy(
                                                fontWeight = if (isActiveLine) FontWeight.SemiBold else FontWeight.Normal,
                                                fontSize = if (isActiveLine) 19.sp else 18.sp,
                                                lineHeight = 30.sp,
                                            ),
                                            color = textColor,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Editorial Coaching & Repetition Distillation Notes Card
                    if (poem.recitationNotes.isNotBlank() || poem.repetitionNote.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showCraftNotes = !showCraftNotes }
                                .testTag("craft_notes_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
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
                    // Original Lyrics comparison view
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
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

                Spacer(modifier = Modifier.height(24.dp))
            }

            if (reshapeState is CraftUiState.Crafting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Reshaping verse & cadence…",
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
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                        FilterChip(
                            selected = pickedMood == mood,
                            onClick = { pickedMood = mood },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(mood.color)
                                )
                            },
                            label = { Text(mood.label) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.testTag("reshape_mood_chip_${mood.id.lowercase()}"),
                        )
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
                        FilterChip(
                            selected = pickedForm == formOption,
                            onClick = { pickedForm = formOption },
                            label = { Text(formOption.label) },
                            shape = RoundedCornerShape(12.dp),
                        )
                    }
                }

                Button(
                    onClick = {
                        showReshapeSheet = false
                        onStop()
                        onReshape(pickedMood, pickedForm)
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("apply_reshape_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.apply_mood_cta))
                }
            }
        }
    }
}

@Composable
private fun RecitationConsole(
    recitationState: RecitationState,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onPaceChange: (Float) -> Unit,
) {
    val isPlaying = recitationState.status == RecitationStatus.PLAYING
    val isPaused = recitationState.status == RecitationStatus.PAUSED
    val isPreparing = recitationState.status == RecitationStatus.PREPARING

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!recitationState.statusMessage.isNullOrBlank()) {
                Text(
                    text = recitationState.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = {
                        when {
                            isPlaying -> onPause()
                            isPaused -> onResume()
                            else -> onPlay()
                        }
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("recite_play_pause_button"),
                ) {
                    if (isPreparing) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) stringResource(R.string.cd_pause_recitation)
                            else stringResource(R.string.cd_play_recitation),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            isPlaying -> stringResource(R.string.pause_label)
                            isPaused -> stringResource(R.string.resume_label)
                            isPreparing -> stringResource(R.string.tts_preparing)
                            else -> stringResource(R.string.recite_label)
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                if (isPlaying || isPaused) {
                    IconButton(
                        onClick = onStop,
                        modifier = Modifier.testTag("recite_stop_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.cd_stop_recitation),
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.pace_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = String.format("%.2fx", recitationState.paceMultiplier),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = recitationState.paceMultiplier,
                        onValueChange = onPaceChange,
                        valueRange = 0.75f..1.25f,
                        modifier = Modifier.testTag("recite_pace_slider"),
                    )
                }
            }
        }
    }
}
