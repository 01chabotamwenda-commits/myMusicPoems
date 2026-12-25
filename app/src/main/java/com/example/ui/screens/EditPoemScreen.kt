package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.PoemCheckSuggestion
import com.example.data.PoemRecord
import com.example.ui.EditChatMessage
import com.example.ui.EditMode
import com.example.ui.EditUiState
import com.example.ui.ManualCheckUiState
import com.example.ui.components.TactileButton
import com.example.ui.components.TactileIconButton
import com.example.ui.theme.PoemVerseStyle

private val QUICK_EDIT_PROMPTS = listOf(
    "Make the ending hopeful",
    "Make it shorter",
    "Use simpler words",
    "Make it calmer",
)

@Composable
fun EditPoemScreen(
    editablePoem: PoemRecord?,
    pendingAiPreview: PoemRecord?,
    isPreviewPlaying: Boolean,
    editMode: EditMode,
    chatMessages: List<EditChatMessage>,
    editState: EditUiState,
    manualCheckState: ManualCheckUiState,
    canUndo: Boolean,
    onEditModeChange: (EditMode) -> Unit,
    onSendMessage: (String) -> Unit,
    onDismissEditError: () -> Unit,
    onApplyAiPreview: () -> Unit,
    onDiscardAiPreview: () -> Unit,
    onTogglePreviewRead: (PoemRecord) -> Unit,
    onSaveManualEdit: (String, String) -> Unit,
    onApplySuggestion: (PoemCheckSuggestion) -> Unit,
    onDiscardSuggestion: (String) -> Unit,
    onDismissManualCheck: () -> Unit,
    onUndo: () -> Unit,
    onReadPoem: (PoemRecord) -> Unit,
    onGoToCreate: () -> Unit,
    onGoToSaved: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    if (editablePoem == null) {
        EditEmptyState(
            onGoToCreate = onGoToCreate,
            onGoToSaved = onGoToSaved,
            contentPadding = contentPadding,
        )
        return
    }

    val density = LocalDensity.current
    val isKeyboardOpen = WindowInsets.ime.getBottom(density) > 0

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp),
        ) {
            // Compact Poem Context Header (tucked tightly when keyboard is up)
            if (!isKeyboardOpen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = editablePoem.poemTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle = if (editablePoem.artist.isNotBlank()) {
                            "${editablePoem.songTitle} · ${editablePoem.artist}"
                        } else {
                            editablePoem.songTitle
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (canUndo) {
                        TextButton(
                            onClick = onUndo,
                            modifier = Modifier.testTag("edit_undo_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = stringResource(R.string.edit_undo),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }

                    TactileIconButton(
                        onClick = { onReadPoem(editablePoem) },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        visualSize = 34.dp,
                        modifier = Modifier.testTag("edit_open_reader_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.edit_open_reader),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            // Sleek compact 2-way toggle
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (isKeyboardOpen) 8.dp else 10.dp),
            ) {
                SegmentedButton(
                    selected = editMode == EditMode.ASK_AI,
                    onClick = { onEditModeChange(EditMode.ASK_AI) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = 0,
                        count = 2,
                        baseShape = RoundedCornerShape(8.dp),
                    ),
                    icon = {},
                    modifier = Modifier.testTag("edit_mode_ai_tab"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubbleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(R.string.edit_mode_ai),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                SegmentedButton(
                    selected = editMode == EditMode.MANUAL,
                    onClick = { onEditModeChange(EditMode.MANUAL) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = 1,
                        count = 2,
                        baseShape = RoundedCornerShape(8.dp),
                    ),
                    icon = {},
                    modifier = Modifier.testTag("edit_mode_manual_tab"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.edit_mode_manual),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            when (editMode) {
                EditMode.ASK_AI -> AskAiEditPane(
                    poem = editablePoem,
                    pendingPreview = pendingAiPreview,
                    isPreviewPlaying = isPreviewPlaying,
                    isKeyboardOpen = isKeyboardOpen,
                    chatMessages = chatMessages,
                    editState = editState,
                    manualCheckState = manualCheckState,
                    onSendMessage = onSendMessage,
                    onDismissError = onDismissEditError,
                    onApplyPreview = onApplyAiPreview,
                    onDiscardPreview = onDiscardAiPreview,
                    onTogglePreviewRead = onTogglePreviewRead,
                    onApplySuggestion = onApplySuggestion,
                    onDiscardSuggestion = onDiscardSuggestion,
                    onDismissCheck = onDismissManualCheck,
                    modifier = Modifier.weight(1f),
                )

                EditMode.MANUAL -> ManualEditPane(
                    poem = editablePoem,
                    manualCheckState = manualCheckState,
                    onSave = onSaveManualEdit,
                    onApplySuggestion = onApplySuggestion,
                    onDiscardSuggestion = onDiscardSuggestion,
                    onDismissCheck = onDismissManualCheck,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun EditEmptyState(
    onGoToCreate: () -> Unit,
    onGoToSaved: () -> Unit,
    contentPadding: PaddingValues,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 340.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = stringResource(R.string.edit_empty_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.edit_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            TactileButton(
                onClick = onGoToCreate,
                fullWidth = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_empty_create_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.HistoryEdu,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.edit_empty_create_cta),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            OutlinedButton(
                onClick = onGoToSaved,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("edit_empty_saved_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.LibraryBooks,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.edit_empty_saved_cta))
            }
        }
    }
}

@Composable
private fun AskAiEditPane(
    poem: PoemRecord,
    pendingPreview: PoemRecord?,
    isPreviewPlaying: Boolean,
    isKeyboardOpen: Boolean,
    chatMessages: List<EditChatMessage>,
    editState: EditUiState,
    manualCheckState: ManualCheckUiState,
    onSendMessage: (String) -> Unit,
    onDismissError: () -> Unit,
    onApplyPreview: () -> Unit,
    onDiscardPreview: () -> Unit,
    onTogglePreviewRead: (PoemRecord) -> Unit,
    onApplySuggestion: (PoemCheckSuggestion) -> Unit,
    onDiscardSuggestion: (String) -> Unit,
    onDismissCheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draftMessage by remember { mutableStateOf("") }
    var showPoemExpanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    val isApplying = editState is EditUiState.Applying

    val itemCount = (if (chatMessages.isEmpty() && !isApplying) 1 else 0) +
        chatMessages.size +
        (if (pendingPreview != null) 1 else 0) +
        (if (isApplying) 1 else 0) +
        (if (manualCheckState !is ManualCheckUiState.Idle) 1 else 0)

    LaunchedEffect(itemCount) {
        if (itemCount > 0) {
            listState.animateScrollToItem((itemCount - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Collapsible current poem bar (auto-hidden when keyboard opens to avoid squeezing!)
        if (!isKeyboardOpen) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPoemExpanded = !showPoemExpanded }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("edit_preview_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (showPoemExpanded) "Current saved poem" else "View current poem",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            imageVector = if (showPoemExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    AnimatedVisibility(visible = showPoemExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 150.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            poem.stanzas.forEach { stanza ->
                                Text(
                                    text = stanza,
                                    style = PoemVerseStyle.copy(fontSize = 14.sp, lineHeight = 21.sp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Scrollable chat + inline draft preview + post-apply check
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            if (chatMessages.isEmpty() && !isApplying) {
                item(key = "intro") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Ask for any change. You'll get a preview to read and listen to before saving.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            QUICK_EDIT_PROMPTS.forEach { prompt ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onSendMessage(prompt) }
                                        .testTag("quick_prompt_${prompt.lowercase().replace(' ', '_')}"),
                                ) {
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(chatMessages, key = { it.id }) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
                ) {
                    Surface(
                        color = if (msg.isUser) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(
                            topStart = 12.dp,
                            topEnd = 12.dp,
                            bottomStart = if (msg.isUser) 12.dp else 4.dp,
                            bottomEnd = if (msg.isUser) 4.dp else 12.dp,
                        ),
                        modifier = Modifier.widthIn(max = 290.dp),
                    ) {
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (msg.isUser) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            // Draft Preview Card (does NOT overwrite saved poem until Apply & Save is tapped!)
            if (pendingPreview != null) {
                item(key = "draft_preview") {
                    DraftPreviewCard(
                        preview = pendingPreview,
                        isPlaying = isPreviewPlaying,
                        onToggleRead = { onTogglePreviewRead(pendingPreview) },
                        onDiscard = onDiscardPreview,
                        onApply = onApplyPreview,
                    )
                }
            }

            // Post-apply optional spelling check with per-item Apply / Discard
            if (manualCheckState !is ManualCheckUiState.Idle) {
                item(key = "ai_check_card") {
                    PoemCheckCard(
                        state = manualCheckState,
                        onApplySuggestion = onApplySuggestion,
                        onDiscardSuggestion = onDiscardSuggestion,
                        onDismissAll = onDismissCheck,
                    )
                }
            }

            if (isApplying) {
                item(key = "applying") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Drafting preview…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Error banner
        AnimatedVisibility(visible = editState is EditUiState.Error) {
            val msg = (editState as? EditUiState.Error)?.message.orEmpty()
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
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

        // Bottom chat input bar: grows from 1 line up to 5 lines, then scrolls inside
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draftMessage,
                onValueChange = { draftMessage = it },
                placeholder = {
                    Text(
                        text = if (pendingPreview != null) "Ask for another tweak…"
                        else stringResource(R.string.edit_chat_placeholder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                singleLine = false,
                minLines = 1,
                maxLines = 5,
                enabled = !isApplying,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Default,
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .testTag("edit_chat_input"),
            )
            TactileIconButton(
                onClick = {
                    if (draftMessage.trim().length >= 3 && !isApplying) {
                        val toSend = draftMessage
                        draftMessage = ""
                        keyboard?.hide()
                        onSendMessage(toSend)
                    }
                },
                containerColor = if (draftMessage.trim().length >= 3 && !isApplying) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                contentColor = if (draftMessage.trim().length >= 3 && !isApplying) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                borderColor = MaterialTheme.colorScheme.outlineVariant,
                visualSize = 42.dp,
                modifier = Modifier
                    .padding(bottom = 2.dp)
                    .testTag("edit_chat_send_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = stringResource(R.string.cd_send_message),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun DraftPreviewCard(
    preview: PoemRecord,
    isPlaying: Boolean,
    onToggleRead: () -> Unit,
    onDiscard: () -> Unit,
    onApply: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_draft_preview_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.edit_preview_label),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }

                TextButton(
                    onClick = onToggleRead,
                    modifier = Modifier.testTag("preview_read_aloud_button"),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isPlaying) "Stop" else "Listen",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Text(
                text = preview.poemTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                preview.stanzas.forEach { stanza ->
                    Text(
                        text = stanza,
                        style = PoemVerseStyle.copy(fontSize = 15.sp, lineHeight = 23.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onDiscard,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp)
                        .testTag("discard_preview_button"),
                ) {
                    Text(
                        text = stringResource(R.string.edit_discard),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TactileButton(
                    onClick = onApply,
                    depth = 2.dp,
                    contentPaddingHorizontal = 10.dp,
                    contentPaddingVertical = 9.dp,
                    modifier = Modifier
                        .weight(1.35f)
                        .testTag("apply_preview_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.edit_apply_save),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ManualEditPane(
    poem: PoemRecord,
    manualCheckState: ManualCheckUiState,
    onSave: (String, String) -> Unit,
    onApplySuggestion: (PoemCheckSuggestion) -> Unit,
    onDiscardSuggestion: (String) -> Unit,
    onDismissCheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val joinedBody = remember(poem.stanzas) { poem.stanzas.joinToString("\n\n") }
    var titleText by remember(poem.id, poem.poemTitle, poem.poemBody) { mutableStateOf(poem.poemTitle) }
    var bodyText by remember(poem.id, poem.poemTitle, poem.poemBody) { mutableStateOf(joinedBody) }
    val hasChanges = (titleText != poem.poemTitle || bodyText != joinedBody) && bodyText.isNotBlank()
    val keyboard = LocalSoftwareKeyboardController.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AnimatedVisibility(visible = manualCheckState !is ManualCheckUiState.Idle) {
            PoemCheckCard(
                state = manualCheckState,
                onApplySuggestion = onApplySuggestion,
                onDiscardSuggestion = onDiscardSuggestion,
                onDismissAll = onDismissCheck,
            )
        }

        OutlinedTextField(
            value = titleText,
            onValueChange = { titleText = it.take(120) },
            label = { Text("Poem title") },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("manual_edit_title_input"),
        )

        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            OutlinedTextField(
                value = bodyText,
                onValueChange = { bodyText = it },
                label = { Text("Your poem") },
                textStyle = PoemVerseStyle.copy(fontSize = 15.sp, lineHeight = 24.sp),
                minLines = 8,
                maxLines = 22,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("manual_edit_body_input"),
            )
            Text(
                text = if (hasChanges) {
                    "Unsaved edits · Blank line between sections."
                } else {
                    "All changes saved · Blank line between sections."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (hasChanges) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        TactileButton(
            onClick = {
                keyboard?.hide()
                onSave(titleText, bodyText)
            },
            enabled = hasChanges,
            fullWidth = true,
            depth = 2.dp,
            contentPaddingVertical = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("manual_save_button"),
        ) {
            Text(
                text = stringResource(R.string.edit_save_changes),
                style = MaterialTheme.typography.titleSmall,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
    }
}

@Composable
private fun PoemCheckCard(
    state: ManualCheckUiState,
    onApplySuggestion: (PoemCheckSuggestion) -> Unit,
    onDiscardSuggestion: (String) -> Unit,
    onDismissAll: () -> Unit,
) {
    when (state) {
        ManualCheckUiState.Idle, is ManualCheckUiState.Error -> Unit
        ManualCheckUiState.Checking -> {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "Checking spelling & flow…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        is ManualCheckUiState.Ready -> {
            val result = state.result
            Surface(
                color = if (result.looksGood) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    0.75.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = if (result.looksGood) 0.3f else 0.4f),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (result.looksGood) Icons.Rounded.CheckCircleOutline
                            else Icons.Rounded.Spellcheck,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = result.summary,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onDismissAll,
                            modifier = Modifier.testTag("manual_check_dismiss_all_button"),
                        ) {
                            Text(if (result.looksGood) "OK" else "Dismiss")
                        }
                    }

                    if (!result.looksGood && result.suggestions.isNotEmpty()) {
                        result.suggestions.forEachIndexed { idx, suggestion ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = suggestion.originalText,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            textDecoration = TextDecoration.LineThrough,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = suggestion.suggestedText,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Medium,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = "${suggestion.reason} · ${if (suggestion.target == "title") "Title" else "Poem"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    TactileIconButton(
                                        onClick = { onDiscardSuggestion(suggestion.id) },
                                        visualSize = 32.dp,
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag("discard_fix_$idx"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.edit_discard),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    TactileIconButton(
                                        onClick = { onApplySuggestion(suggestion) },
                                        visualSize = 32.dp,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                        modifier = Modifier.testTag("apply_fix_$idx"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = stringResource(R.string.edit_apply_fix),
                                            modifier = Modifier.size(16.dp),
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
}
