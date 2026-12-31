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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.ClipboardItemEntity
import com.example.data.ClipboardItemType
import com.example.data.ClipboardReadResult
import com.example.data.ClipboardVaultRepository
import com.example.data.HistoryRepository
import com.example.data.formatFileSize
import com.example.media.DirectMediaDownloader
import com.example.media.MediaDownloadState
import com.example.media.NoteAppExporter
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/**
 * Gboard-style multi-clip manager:
 * - Prominent ON/OFF auto-save history toggle
 * - Separate Pinned and Recent sections in a compact 2-column snippet grid
 * - Live search filter, Clear Unpinned confirmation, and single-item Delete with Undo
 * - Full offline media/file vault compatibility (+ Image, + File, Get Link, Save to Note)
 */
@Composable
fun ClipsHistoryPanel(
    controller: InputController,
    clipboardVault: ClipboardVaultRepository,
    historyRepository: HistoryRepository,
    clipboardHistoryEnabled: Boolean = true,
    onToggleClipboardHistory: (Boolean) -> Unit = {},
    onClipPasted: () -> Unit = {},
    showDownloaderAction: Boolean = true,
    showNoteAction: Boolean = true,
    autoSaveDownloadsToFolders: Boolean = false,
    totalVaultLimitMb: Int = 250,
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

    var filterType by remember { mutableStateOf<ClipboardItemType?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var confirmClearOpen by remember { mutableStateOf(false) }
    var recentlyDeleted by remember { mutableStateOf<ClipboardItemEntity?>(null) }
    var pasteNotice by remember { mutableStateOf<String?>(null) }

    val filteredClips = remember(clipItems, filterType, searchQuery) {
        val byType = if (filterType == null) clipItems else clipItems.filter { it.itemType == filterType?.name }
        val q = searchQuery.trim()
        if (q.isEmpty()) byType
        else byType.filter {
            it.title.contains(q, ignoreCase = true) || it.textContent.contains(q, ignoreCase = true)
        }
    }
    val pinnedClips = remember(filteredClips) { filteredClips.filter { it.isPinned } }
    val recentClips = remember(filteredClips) { filteredClips.filter { !it.isPinned } }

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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Gboard-style Header: History ON/OFF toggle + Search + Clear Unpinned
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.canvasBg)
                .border(0.75.dp, palette.border.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = if (clipboardHistoryEnabled) "Clipboard ON" else "Clipboard OFF",
                fontFamily = DisplayFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (clipboardHistoryEnabled) palette.accent else palette.keySubText,
            )
            Switch(
                checked = clipboardHistoryEnabled,
                onCheckedChange = onToggleClipboardHistory,
                modifier = Modifier.testTag("clips_history_toggle"),
            )
            Spacer(modifier = Modifier.weight(1f))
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

        // Inline search bar
        AnimatedVisibility(visible = searchOpen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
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
                                text = "Filter saved clips…",
                                fontFamily = MonoFontFamily,
                                fontSize = 12.sp,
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

        // Quick Capture & Type Filter Row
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
            ClipTypeFilterPill("All", filterType == null) { filterType = null }
            ClipTypeFilterPill("Text", filterType == ClipboardItemType.TEXT) { filterType = ClipboardItemType.TEXT }
            ClipTypeFilterPill("Img", filterType == ClipboardItemType.IMAGE) { filterType = ClipboardItemType.IMAGE }
            ClipTypeFilterPill("Vid", filterType == ClipboardItemType.VIDEO) { filterType = ClipboardItemType.VIDEO }
            ClipTypeFilterPill("File", filterType == ClipboardItemType.FILE) { filterType = ClipboardItemType.FILE }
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
        if (filteredClips.isEmpty() && historyEntries.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 128.dp)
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
                    } else {
                        "Copied text auto-saves here. Tap any clip to paste or pin favorites."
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
                            onPaste = { item ->
                                val ok = controller.commitRichContent(item)
                                onClipPasted()
                                pasteNotice = if (ok) "Pasted ${item.title}" else "Copied ${item.title} to clipboard"
                            },
                            onTogglePin = { item -> scope.launch { clipboardVault.togglePin(item) } },
                            onDelete = { item ->
                                recentlyDeleted = item
                                scope.launch { clipboardVault.delete(item) }
                            },
                            onSaveNote = { item ->
                                NoteAppExporter.openShareSheet(context, item.title, item.textContent)
                            },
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
                            onPaste = { item ->
                                val ok = controller.commitRichContent(item)
                                onClipPasted()
                                pasteNotice = if (ok) "Pasted ${item.title}" else "Copied ${item.title} to clipboard"
                            },
                            onTogglePin = { item -> scope.launch { clipboardVault.togglePin(item) } },
                            onDelete = { item ->
                                recentlyDeleted = item
                                scope.launch { clipboardVault.delete(item) }
                            },
                            onSaveNote = { item ->
                                NoteAppExporter.openShareSheet(context, item.title, item.textContent)
                            },
                        )
                    }
                }

                if (filterType == null && searchQuery.isBlank() && historyEntries.isNotEmpty()) {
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
    onTogglePin: (ClipboardItemEntity) -> Unit,
    onDelete: (ClipboardItemEntity) -> Unit,
    onSaveNote: (ClipboardItemEntity) -> Unit,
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
                onTogglePin = { onTogglePin(item) },
                onDelete = { onDelete(item) },
                onSaveNote = { onSaveNote(item) },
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
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onSaveNote: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val type = ClipboardItemType.entries.find { it.name == item.itemType } ?: ClipboardItemType.TEXT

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
        // Snippet preview body
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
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
                fontFamily = DisplayFontFamily,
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
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) palette.accentMath.copy(alpha = 0.2f) else palette.canvasBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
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
