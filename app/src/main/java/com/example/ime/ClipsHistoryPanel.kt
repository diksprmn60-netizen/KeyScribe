package com.example.ime

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ClipManagerFilter
import com.example.data.ClipboardItemEntity
import com.example.data.ClipboardItemType
import com.example.data.ClipboardReadResult
import com.example.data.ClipboardVaultRepository
import com.example.data.HistoryRepository
import com.example.data.SmartClipboardClassifier
import com.example.data.SmartSnippetKind
import com.example.data.formatFileSize
import com.example.media.DirectMediaDownloader
import com.example.media.MediaDownloadState
import com.example.media.NoteAppExporter
import com.example.text.TextShortcut
import com.example.text.TextShortcutsRepository
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/**
 * Smart in-keyboard clipboard history manager:
 * - Auto-syncs recent copied text snippets (respecting ON/OFF toggle, incognito, & OS sensitive flags)
 * - Classifies text into Link, Email, Phone, Code, and Text with dynamic smart filter pills
 * - Supports quick re-insertion (auto-promoting used clips), inline preview, add/edit snippets,
 *   pinning, search, Clear Unpinned confirmation, and Delete with Undo
 * - Full offline media/file vault compatibility (+ Img, + File, Get Link, Save to Note)
 */
@Composable
fun ClipsHistoryPanel(
    controller: InputController,
    clipboardVault: ClipboardVaultRepository,
    historyRepository: HistoryRepository,
    clipboardHistoryEnabled: Boolean = true,
    canSaveHistory: Boolean = true,
    onToggleClipboardHistory: (Boolean) -> Unit = {},
    onClipPasted: () -> Unit = {},
    showDownloaderAction: Boolean = true,
    showNoteAction: Boolean = true,
    autoSaveDownloadsToFolders: Boolean = false,
    totalVaultLimitMb: Int = 250,
    shortcuts: List<TextShortcut> = emptyList(),
    shortcutsRepository: TextShortcutsRepository? = null,
    isPrivateField: Boolean = false,
    onResolveClipboard: () -> String = { "" },
    onMacroInserted: (trigger: String, resolved: String) -> Unit = { _, _ -> },
    onTranslateText: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = LocalKeyboardPalette.current
    val scope = rememberCoroutineScope()
    val clipItems by clipboardVault.allItems.collectAsState(initial = emptyList())
    val historyEntries by historyRepository.recentEntries.collectAsState(initial = emptyList())
    val downloader = remember(context, clipboardVault) { DirectMediaDownloader(context, clipboardVault) }
    val downloadState by downloader.state.collectAsState()
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var showMacrosTab by remember { mutableStateOf(false) }

    var activeFilter by remember { mutableStateOf(ClipManagerFilter.ALL) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var confirmClearOpen by remember { mutableStateOf(false) }
    var recentlyDeleted by remember { mutableStateOf<ClipboardItemEntity?>(null) }
    var pasteNotice by remember { mutableStateOf<String?>(null) }

    var composerOpen by remember { mutableStateOf(false) }
    var editingClip by remember { mutableStateOf<ClipboardItemEntity?>(null) }
    var draftSnippetText by remember { mutableStateOf("") }
    var draftSnippetPinned by remember { mutableStateOf(false) }
    var previewClip by remember { mutableStateOf<ClipboardItemEntity?>(null) }

    // Auto-sync the latest non-sensitive copied clip whenever the panel opens
    LaunchedEffect(clipboardHistoryEnabled, canSaveHistory) {
        if (!clipboardHistoryEnabled || !canSaveHistory) return@LaunchedEffect
        val result = clipboardVault.captureFromSystemClipboardDetailed()
        if (result is ClipboardReadResult.Text) {
            clipboardVault.saveTextAuto(
                rawText = result.value,
                historyEnabled = true,
                isSensitive = false,
            )
        }
    }

    val availableFilters = remember(clipItems) {
        SmartClipboardClassifier.availableFilters(clipItems)
    }
    LaunchedEffect(availableFilters) {
        if (activeFilter !in availableFilters) {
            activeFilter = ClipManagerFilter.ALL
        }
    }

    val filteredClips = remember(clipItems, activeFilter, searchQuery) {
        clipItems.filter { SmartClipboardClassifier.matchesFilter(it, activeFilter, searchQuery) }
    }
    val pinnedClips = remember(filteredClips) { filteredClips.filter { it.isPinned } }
    val recentClips = remember(filteredClips) { filteredClips.filter { !it.isPinned } }
    val totalPinnedCount = remember(clipItems) { clipItems.count { it.isPinned } }

    fun openNewSnippetComposer() {
        editingClip = null
        draftSnippetText = ""
        draftSnippetPinned = false
        previewClip = null
        composerOpen = true
    }

    fun openEditSnippetComposer(item: ClipboardItemEntity) {
        editingClip = item
        draftSnippetText = item.textContent
        draftSnippetPinned = item.isPinned
        previewClip = null
        composerOpen = true
    }

    fun pasteClip(item: ClipboardItemEntity) {
        val ok = controller.commitRichContent(item)
        if (!item.isPinned) {
            scope.launch { clipboardVault.touchClip(item.id) }
        }
        onClipPasted()
        pasteNotice = if (ok) "Pasted ${item.title}" else "Copied ${item.title} to clipboard"
    }

    fun downloadFromSystemClipboard() {
        val cb = clipboardVault.captureFromSystemClipboardDetailed()
        val url = when (cb) {
            is ClipboardReadResult.Text -> cb.value.trim()
            ClipboardReadResult.SensitiveBlocked -> {
                pasteNotice = "Skipped sensitive clipboard content"
                return
            }
            ClipboardReadResult.Empty -> {
                pasteNotice = "Copy a direct https:// image or video link first"
                return
            }
        }
        if (!url.startsWith("https://", ignoreCase = true)) {
            pasteNotice = "Clipboard text is not a direct https:// media link"
            return
        }
        downloadJob?.cancel()
        downloadJob = scope.launch {
            downloader.downloadToVault(
                rawUrl = url,
                autoSaveToFolder = autoSaveDownloadsToFolders,
                totalLimitMb = totalVaultLimitMb,
            ).onSuccess { item ->
                pasteNotice = if (item.savedFolderPath.isNotBlank()) {
                    "Saved ${item.title} to ${item.savedFolderPath}"
                } else {
                    "Downloaded ${item.title} into Vault"
                }
            }.onFailure { err ->
                pasteNotice = err.localizedMessage ?: "Download failed"
            }
        }
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
        if (shortcutsRepository != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.canvasBg)
                    .border(0.75.dp, palette.border.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(false to stringResource(R.string.macros_tab_clips), true to stringResource(R.string.macros_tab_macros))
                    .forEach { (isMacros, label) ->
                        val selected = showMacrosTab == isMacros
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) palette.accent else palette.canvasBg)
                                .clickable { showMacrosTab = isMacros }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag(if (isMacros) "panel_tab_macros" else "panel_tab_clips"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                fontFamily = DisplayFontFamily,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else palette.keySubText,
                                maxLines = 1,
                            )
                        }
                    }
            }
        }
        if (showMacrosTab && shortcutsRepository != null) {
            MacrosQuickPanel(
                controller = controller,
                shortcuts = shortcuts,
                shortcutsRepository = shortcutsRepository,
                isPrivateField = isPrivateField,
                onResolveClipboard = onResolveClipboard,
                onMacroInserted = onMacroInserted,
                onTranslateText = onTranslateText,
            )
            return@Column
        }
        // Header: Auto-save ON/OFF toggle + summary count + Add Snippet + Search + Clear
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.canvasBg)
                .border(0.75.dp, palette.border.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column {
                Text(
                    text = if (clipboardHistoryEnabled) "Clipboard ON" else "Clipboard OFF",
                    fontFamily = DisplayFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (clipboardHistoryEnabled) palette.accent else palette.keySubText,
                )
                Text(
                    text = "${clipItems.size} · $totalPinnedCount pin",
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    color = palette.keySubText,
                )
            }
            Switch(
                checked = clipboardHistoryEnabled,
                onCheckedChange = onToggleClipboardHistory,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .testTag("clips_history_toggle"),
            )
            Spacer(modifier = Modifier.weight(1f))
            IconButton(
                onClick = {
                    if (composerOpen && editingClip == null) {
                        composerOpen = false
                    } else {
                        openNewSnippetComposer()
                    }
                },
                modifier = Modifier.testTag("clips_add_snippet_btn"),
            ) {
                Icon(
                    imageVector = if (composerOpen && editingClip == null) Icons.Filled.Close else Icons.Filled.Add,
                    contentDescription = stringResource(R.string.clips_new_snippet_cd),
                    tint = if (composerOpen) palette.accent else palette.keyText,
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(
                onClick = {
                    searchOpen = !searchOpen
                    if (!searchOpen) searchQuery = ""
                },
                modifier = Modifier.testTag("clips_search_toggle"),
            ) {
                Icon(
                    imageVector = if (searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                    contentDescription = "Search clips",
                    tint = if (searchOpen) palette.accent else palette.keyText,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (recentClips.isNotEmpty()) {
                IconButton(
                    onClick = { confirmClearOpen = !confirmClearOpen },
                    modifier = Modifier.testTag("clips_clear_unpinned_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = "Clear unpinned clips",
                        tint = palette.keySubText,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Inline Add / Edit Reusable Snippet Composer
        AnimatedVisibility(visible = composerOpen) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.keySpecial)
                    .border(1.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BasicTextField(
                    value = draftSnippetText,
                    onValueChange = { draftSnippetText = it },
                    maxLines = 3,
                    textStyle = TextStyle(
                        fontFamily = MonoFontFamily,
                        fontSize = 12.sp,
                        color = palette.keyText,
                    ),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 36.dp)
                        .testTag("clips_snippet_input"),
                    decorationBox = { inner ->
                        if (draftSnippetText.isEmpty()) {
                            Text(
                                text = stringResource(R.string.clips_snippet_placeholder),
                                fontFamily = DisplayFontFamily,
                                fontSize = 11.sp,
                                color = palette.keySubText,
                            )
                        }
                        inner()
                    },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (draftSnippetPinned) palette.accentMath.copy(alpha = 0.22f)
                                else palette.canvasBg
                            )
                            .border(
                                0.75.dp,
                                if (draftSnippetPinned) palette.accentMath else palette.border.copy(alpha = 0.5f),
                                RoundedCornerShape(8.dp),
                            )
                            .clickable { draftSnippetPinned = !draftSnippetPinned }
                            .padding(horizontal = 8.dp)
                            .testTag("clips_snippet_pin_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (draftSnippetPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = stringResource(R.string.clips_pin_snippet),
                            tint = if (draftSnippetPinned) palette.accentMath else palette.keySubText,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.clips_pin_snippet),
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = if (draftSnippetPinned) palette.accentMath else palette.keySubText,
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            composerOpen = false
                            editingClip = null
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Cancel", fontSize = 11.sp, color = palette.keySubText)
                    }
                    val canSaveDraft = draftSnippetText.isNotBlank()
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (canSaveDraft) palette.accent else palette.canvasBg)
                            .clickable(enabled = canSaveDraft) {
                                val target = editingClip
                                val textToSave = draftSnippetText
                                val pinState = draftSnippetPinned
                                composerOpen = false
                                editingClip = null
                                scope.launch {
                                    if (target != null) {
                                        val ok = clipboardVault.updateTextSnippet(target, textToSave, pinState)
                                        if (ok) pasteNotice = context.getString(R.string.clips_updated_notice)
                                    } else {
                                        clipboardVault.saveText(textToSave, pinned = pinState)
                                        pasteNotice = context.getString(R.string.clips_saved_notice)
                                    }
                                }
                            }
                            .padding(horizontal = 12.dp)
                            .testTag("clips_snippet_save_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(
                                if (editingClip != null) R.string.clips_update_snippet
                                else R.string.clips_save_snippet
                            ),
                            fontFamily = DisplayFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (canSaveDraft) MaterialTheme.colorScheme.onPrimary else palette.keySubText,
                        )
                    }
                }
            }
        }

        // Inline search bar
        AnimatedVisibility(visible = searchOpen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.keySpecial)
                    .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = MonoFontFamily,
                        fontSize = 12.sp,
                        color = palette.keyText,
                    ),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("clips_search_input"),
                    decorationBox = { inner ->
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search text, links, emails, code…",
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = palette.keySubText,
                            )
                        }
                        inner()
                    },
                )
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = palette.keySubText, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Inline Clear Unpinned confirmation strip
        AnimatedVisibility(visible = confirmClearOpen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f))
                    .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Clear unpinned? Pinned stay safe.",
                    fontFamily = DisplayFontFamily,
                    fontSize = 11.sp,
                    color = palette.keyText,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { confirmClearOpen = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Cancel", fontSize = 11.sp, color = palette.keySubText)
                }
                TextButton(
                    onClick = {
                        confirmClearOpen = false
                        previewClip = null
                        scope.launch {
                            clipboardVault.clearUnpinned()
                            pasteNotice = "Cleared unpinned clips"
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("clips_confirm_clear_btn"),
                ) {
                    Text("Clear", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        // Inline Full Snippet Preview Strip
        AnimatedVisibility(visible = previewClip != null) {
            previewClip?.let { item ->
                val kind = SmartClipboardClassifier.classify(item.textContent)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.canvasBg)
                        .border(1.dp, palette.accent.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("clips_preview_card"),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${kind.label} · ${item.textContent.length} chars · ${SmartClipboardClassifier.formatRelativeAge(item.createdAt)}",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { previewClip = null },
                            modifier = Modifier.testTag("clips_preview_close_btn"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close preview", tint = palette.keySubText, modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(
                        text = item.textContent,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = palette.keyText,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 76.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.accent)
                                .clickable {
                                    pasteClip(item)
                                    previewClip = null
                                }
                                .padding(horizontal = 12.dp)
                                .testTag("clips_preview_insert_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
                            Text(
                                text = stringResource(R.string.clips_insert_btn),
                                fontFamily = DisplayFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                        IconButton(
                            onClick = {
                                val ok = clipboardVault.copyItemToSystemClipboard(item)
                                if (ok) pasteNotice = context.getString(R.string.clips_copied_notice)
                            },
                            modifier = Modifier.testTag("clips_preview_copy_btn"),
                        ) {
                            Icon(
                                Icons.Filled.ContentCopy,
                                contentDescription = stringResource(R.string.clips_copy_cd),
                                tint = palette.keyText,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        if (onTranslateText != null && item.textContent.isNotBlank()) {
                            IconButton(
                                onClick = { onTranslateText(item.textContent) },
                                modifier = Modifier.testTag("clips_preview_translate_btn"),
                            ) {
                                Icon(
                                    Icons.Filled.Translate,
                                    contentDescription = stringResource(R.string.translate_action_cd),
                                    tint = palette.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = { openEditSnippetComposer(item) },
                            modifier = Modifier.testTag("clips_preview_edit_btn"),
                        ) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.clips_edit_cd),
                                tint = palette.accentMath,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        // Quick Capture & Dynamic Smart Type Filter Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ClipActionChip("+ Img", Icons.Filled.AddPhotoAlternate, true, "clip_add_image_btn") {
                controller.requestAddClipboardImage()
            }
            ClipActionChip("+ File", Icons.Filled.AttachFile, true, "clip_add_file_btn") {
                controller.requestAddClipboardFile()
            }
            if (showDownloaderAction) {
                val isDownloading = downloadState is MediaDownloadState.Downloading
                ClipActionChip(
                    label = if (isDownloading) "Cancel" else "Link",
                    icon = if (isDownloading) Icons.Filled.Close else Icons.Filled.Link,
                    highlight = true,
                    testTag = "clip_download_link_btn",
                ) {
                    if (isDownloading) downloadJob?.cancel() else downloadFromSystemClipboard()
                }
            }
            ClipActionChip("Save Now", Icons.Filled.ContentPaste, false, "clip_capture_system_btn") {
                when (val result = clipboardVault.captureFromSystemClipboardDetailed()) {
                    is ClipboardReadResult.Text -> {
                        scope.launch { clipboardVault.saveText(result.value) }
                        pasteNotice = "Saved clip from system clipboard"
                    }
                    ClipboardReadResult.SensitiveBlocked -> {
                        pasteNotice = "Skipped sensitive clipboard (password/OTP)"
                    }
                    ClipboardReadResult.Empty -> {
                        pasteNotice = "System clipboard text is empty"
                    }
                }
            }
            Spacer(modifier = Modifier.width(2.dp))
            availableFilters.forEach { filter ->
                ClipTypeFilterPill(
                    label = filter.label,
                    selected = activeFilter == filter,
                    testTag = "clip_filter_${filter.name.lowercase()}",
                ) {
                    activeFilter = filter
                }
            }
        }

        // Download / Undo / Status Notices
        val activeDl = downloadState as? MediaDownloadState.Downloading
        AnimatedVisibility(visible = activeDl != null) {
            if (activeDl != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, tint = palette.accent, modifier = Modifier.size(13.dp))
                    Text(
                        text = "Downloading ${activeDl.detectedType?.label ?: "media"} · ${formatFileSize(activeDl.bytesRead)}",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = palette.accent,
                    )
                }
            }
        }

        AnimatedVisibility(visible = recentlyDeleted != null || pasteNotice != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.accent.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (recentlyDeleted != null) "Clip removed" else pasteNotice.orEmpty(),
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = palette.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            pasteNotice = null
                            recentlyDeleted = null
                        },
                )
                recentlyDeleted?.let { deleted ->
                    TextButton(
                        onClick = {
                            recentlyDeleted = null
                            scope.launch {
                                clipboardVault.restore(deleted)
                                pasteNotice = "Restored clip"
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("clips_undo_delete_btn"),
                    ) {
                        Text("Undo", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.accent)
                    }
                }
            }
        }

        // Empty or Paused states
        if (filteredClips.isEmpty() && (activeFilter != ClipManagerFilter.ALL || historyEntries.isEmpty())) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 118.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.canvasBg)
                    .border(1.dp, palette.border.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = if (!clipboardHistoryEnabled) {
                        "Clipboard history is turned off. New copies won't be saved."
                    } else if (searchQuery.isNotBlank()) {
                        "No clips match \"$searchQuery\""
                    } else if (activeFilter != ClipManagerFilter.ALL) {
                        "No ${activeFilter.label.lowercase()} clips saved yet."
                    } else {
                        "Copied text auto-saves here. Tap any clip to paste or + to add a reusable snippet."
                    },
                    fontFamily = DisplayFontFamily,
                    fontSize = 12.sp,
                    color = palette.keySubText,
                )
                if (!clipboardHistoryEnabled) {
                    TextButton(
                        onClick = { onToggleClipboardHistory(true) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("clips_turn_on_btn"),
                    ) {
                        Text("Turn On Clipboard History", color = palette.accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 176.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!clipboardHistoryEnabled) {
                    item(key = "paused_banner") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.keySpecial)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Auto-save paused · Pinned clips remain ready",
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = palette.keySubText,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "Turn ON",
                                fontFamily = DisplayFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                                modifier = Modifier
                                    .clickable { onToggleClipboardHistory(true) }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                if (pinnedClips.isNotEmpty()) {
                    item(key = "pinned_header") {
                        ClipsSectionLabel("PINNED (${pinnedClips.size})", accent = true)
                    }
                    items(pinnedClips.chunked(2), key = { row -> "pin_row_${row.first().id}" }) { pair ->
                        ClipsGridRow(
                            pair = pair,
                            showNoteAction = showNoteAction,
                            onPaste = ::pasteClip,
                            onPreview = { item -> previewClip = item },
                            onTogglePin = { item -> scope.launch { clipboardVault.togglePin(item) } },
                            onDelete = { item ->
                                if (previewClip?.id == item.id) previewClip = null
                                recentlyDeleted = item
                                scope.launch { clipboardVault.delete(item) }
                            },
                            onSaveNote = { item ->
                                NoteAppExporter.openShareSheet(context, item.title, item.textContent)
                            },
                            onTranslate = onTranslateText?.let { cb -> { item -> cb(item.textContent) } },
                        )
                    }
                }

                if (recentClips.isNotEmpty()) {
                    item(key = "recent_header") {
                        ClipsSectionLabel("RECENT (${recentClips.size})", accent = false)
                    }
                    items(recentClips.chunked(2), key = { row -> "rec_row_${row.first().id}" }) { pair ->
                        ClipsGridRow(
                            pair = pair,
                            showNoteAction = showNoteAction,
                            onPaste = ::pasteClip,
                            onPreview = { item -> previewClip = item },
                            onTogglePin = { item -> scope.launch { clipboardVault.togglePin(item) } },
                            onDelete = { item ->
                                if (previewClip?.id == item.id) previewClip = null
                                recentlyDeleted = item
                                scope.launch { clipboardVault.delete(item) }
                            },
                            onSaveNote = { item ->
                                NoteAppExporter.openShareSheet(context, item.title, item.textContent)
                            },
                            onTranslate = onTranslateText?.let { cb -> { item -> cb(item.textContent) } },
                        )
                    }
                }

                if (activeFilter == ClipManagerFilter.ALL && searchQuery.isBlank() && historyEntries.isNotEmpty()) {
                    item(key = "history_header") {
                        ClipsSectionLabel("SCAN & AI HISTORY", accent = false)
                    }
                    items(historyEntries.take(4), key = { "hist_${it.id}" }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.canvasBg)
                                .border(0.75.dp, palette.border.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .clickable {
                                    controller.commitText(entry.content)
                                    onClipPasted()
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = palette.accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = entry.content,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = palette.keyText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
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
private fun ClipsSectionLabel(text: String, accent: Boolean) {
    val palette = LocalKeyboardPalette.current
    Text(
        text = text,
        fontFamily = MonoFontFamily,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = if (accent) palette.accentMath else palette.keySubText,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

@Composable
private fun ClipsGridRow(
    pair: List<ClipboardItemEntity>,
    showNoteAction: Boolean,
    onPaste: (ClipboardItemEntity) -> Unit,
    onPreview: (ClipboardItemEntity) -> Unit,
    onTogglePin: (ClipboardItemEntity) -> Unit,
    onDelete: (ClipboardItemEntity) -> Unit,
    onSaveNote: (ClipboardItemEntity) -> Unit,
    onTranslate: ((ClipboardItemEntity) -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        pair.forEach { item ->
            GboardClipTile(
                item = item,
                showNoteAction = showNoteAction,
                onPaste = { onPaste(item) },
                onPreview = { onPreview(item) },
                onTogglePin = { onTogglePin(item) },
                onDelete = { onDelete(item) },
                onSaveNote = { onSaveNote(item) },
                onTranslate = onTranslate?.let { cb -> { cb(item) } },
                modifier = Modifier.weight(1f),
            )
        }
        if (pair.size == 1) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun GboardClipTile(
    item: ClipboardItemEntity,
    showNoteAction: Boolean,
    onPaste: () -> Unit,
    onPreview: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onSaveNote: () -> Unit,
    onTranslate: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val type = ClipboardItemType.entries.find { it.name == item.itemType } ?: ClipboardItemType.TEXT
    val snippetKind = remember(item.textContent, type) {
        if (type == ClipboardItemType.TEXT) SmartClipboardClassifier.classify(item.textContent)
        else SmartSnippetKind.TEXT
    }
    val ageLabel = remember(item.createdAt) {
        SmartClipboardClassifier.formatRelativeAge(item.createdAt)
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.keySpecial)
            .border(
                width = if (item.isPinned) 1.25.dp else 0.75.dp,
                color = if (item.isPinned) palette.accentMath else palette.border.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onPaste)
            .testTag("clip_tile_${item.id}"),
    ) {
        // Smart badge + relative age header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (type == ClipboardItemType.TEXT && snippetKind != SmartSnippetKind.TEXT) {
                val badgeIcon = when (snippetKind) {
                    SmartSnippetKind.LINK -> Icons.Filled.Link
                    SmartSnippetKind.EMAIL -> Icons.Filled.Email
                    SmartSnippetKind.PHONE -> Icons.Filled.Phone
                    SmartSnippetKind.CODE -> Icons.Filled.Code
                    SmartSnippetKind.TEXT -> null
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(palette.accent.copy(alpha = 0.14f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (badgeIcon != null) {
                        Icon(badgeIcon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(10.dp))
                    }
                    Text(
                        text = snippetKind.label,
                        fontFamily = MonoFontFamily,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.accent,
                        maxLines = 1,
                    )
                }
            } else if (type != ClipboardItemType.TEXT) {
                Text(
                    text = type.label,
                    fontFamily = MonoFontFamily,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = ageLabel,
                fontFamily = MonoFontFamily,
                fontSize = 8.sp,
                color = palette.keySubText.copy(alpha = 0.8f),
            )
        }

        // Snippet preview body
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 3.dp, bottom = 1.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (type == ClipboardItemType.IMAGE && item.localPath.isNotBlank()) {
                AsyncImage(
                    model = File(item.localPath),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .border(0.75.dp, palette.border, RoundedCornerShape(7.dp)),
                )
            } else if (type != ClipboardItemType.TEXT) {
                Icon(
                    imageVector = when (type) {
                        ClipboardItemType.VIDEO -> Icons.Filled.Videocam
                        ClipboardItemType.FILE -> Icons.Filled.Description
                        else -> Icons.Filled.Image
                    },
                    contentDescription = type.label,
                    tint = palette.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = if (type == ClipboardItemType.TEXT) {
                    item.textContent
                } else {
                    "${item.title}\n${formatFileSize(item.sizeBytes)}"
                },
                fontFamily = if (snippetKind == SmartSnippetKind.CODE) MonoFontFamily else DisplayFontFamily,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = palette.keyText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        // Bottom quick-action bar preserving 48.dp minimum touch targets
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (type == ClipboardItemType.TEXT) {
                if (onTranslate != null) {
                    IconButton(
                        onClick = onTranslate,
                        modifier = Modifier.testTag("clip_translate_${item.id}"),
                    ) {
                        Icon(
                            Icons.Filled.Translate,
                            contentDescription = stringResource(R.string.translate_action_cd),
                            tint = palette.accent,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onPreview,
                    modifier = Modifier.testTag("clip_preview_${item.id}"),
                ) {
                    Icon(
                        Icons.Filled.Visibility,
                        contentDescription = stringResource(R.string.clips_preview_cd),
                        tint = palette.keySubText,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            if (type == ClipboardItemType.TEXT && showNoteAction) {
                IconButton(onClick = onSaveNote) {
                    Icon(
                        Icons.Filled.NoteAlt,
                        contentDescription = "Save to note app",
                        tint = palette.accent,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.testTag("clip_pin_${item.id}"),
            ) {
                Icon(
                    imageVector = if (item.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (item.isPinned) "Unpin clip" else "Pin clip",
                    tint = if (item.isPinned) palette.accentMath else palette.keySubText,
                    modifier = Modifier.size(15.dp),
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("clip_delete_${item.id}"),
            ) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = "Delete clip",
                    tint = palette.keySubText,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
private fun ClipActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlight: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlight) palette.accent.copy(alpha = 0.18f) else palette.keySpecial)
            .border(
                1.dp,
                if (highlight) palette.accent.copy(alpha = 0.55f) else palette.border.copy(alpha = 0.55f),
                RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (highlight) palette.accent else palette.keyText,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) palette.accent else palette.keyText,
        )
    }
}

@Composable
private fun ClipTypeFilterPill(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) palette.accentMath.copy(alpha = 0.2f) else palette.canvasBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 11.sp,
            color = if (selected) palette.accentMath else palette.keySubText,
        )
    }
}
