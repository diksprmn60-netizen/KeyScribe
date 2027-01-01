package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ClipboardItemEntity
import com.example.data.ClipboardItemType
import com.example.data.ClipboardReadResult
import com.example.data.ClipboardSaveState
import com.example.data.ClipboardVaultRepository
import com.example.data.HistoryRepository
import com.example.data.HistoryType
import com.example.data.formatFileSize
import com.example.expression.ExpressionCategory
import com.example.expression.ExpressionPackRepository
import com.example.media.DirectMediaDownloader
import com.example.media.MediaDownloadState
import com.example.media.MediaFolderOrganizer
import com.example.media.MediaStickerConverter
import com.example.media.NoteAppExporter
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

private enum class VaultTab(val label: String) {
    CLIPBOARD("Clipboard Vault"),
    HISTORY("Activity History"),
}

private enum class StateFilter(val label: String) {
    ALL("All"),
    STAGED("Staged"),
    SAVED("Saved"),
}

@Composable
fun HistoryScreen(
    historyRepository: HistoryRepository,
    clipboardVault: ClipboardVaultRepository,
    expressionRepository: ExpressionPackRepository? = null,
    totalVaultLimitMb: Int = 250,
    autoSaveDownloadsToFolders: Boolean = false,
    defaultNoteExportFormat: String = "txt",
    showClipboardNoteAction: Boolean = true,
    onRequestAddImage: () -> Unit,
    onRequestAddFile: () -> Unit,
    onSendToPlayground: (String) -> Unit,
    onPasteRichItemToPlayground: (ClipboardItemEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    val downloader = remember(context, clipboardVault) {
        DirectMediaDownloader(context, clipboardVault)
    }
    val downloadState by downloader.state.collectAsState()
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    val allClips by clipboardVault.allItems.collectAsState(initial = emptyList())
    val allEntries by historyRepository.allEntries.collectAsState(initial = emptyList())
    val totalVaultBytes = remember(allClips) { allClips.sumOf { it.sizeBytes.coerceAtLeast(0L) } }

    var activeTab by remember { mutableStateOf(VaultTab.CLIPBOARD) }
    var stateFilter by remember { mutableStateOf(StateFilter.ALL) }
    var clipFilter by remember { mutableStateOf<ClipboardItemType?>(null) }
    var selectedMonth by remember { mutableStateOf<String?>(null) }
    var selectedDay by remember { mutableStateOf<String?>(null) }
    var histFilter by remember { mutableStateOf<HistoryType?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var urlDraft by remember { mutableStateOf("") }
    var clipNotice by remember { mutableStateOf<String?>(null) }
    var deletedUndoItem by remember { mutableStateOf<ClipboardItemEntity?>(null) }
    var isSelectingClips by remember { mutableStateOf(false) }
    var selectedClipIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var pendingExportItems by remember { mutableStateOf<List<ClipboardItemEntity>?>(null) }
    var showExportCleanupChoice by remember { mutableStateOf(false) }

    var packPickerRequest by remember { mutableStateOf<Pair<ClipboardItemEntity, ExpressionCategory>?>(null) }
    var noteExportItem by remember { mutableStateOf<ClipboardItemEntity?>(null) }
    var removeConfirmItem by remember { mutableStateOf<ClipboardItemEntity?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (!pendingExportItems.isNullOrEmpty()) {
            showExportCleanupChoice = true
        }
    }

    val availableMonths = remember(allClips) {
        allClips.mapNotNull { it.monthBucket.takeIf(String::isNotBlank) }.distinct().sortedDescending()
    }
    val availableDays = remember(allClips, selectedMonth) {
        allClips
            .filter { selectedMonth == null || it.monthBucket == selectedMonth }
            .mapNotNull { it.dateBucket.takeIf(String::isNotBlank) }
            .distinct()
            .sortedDescending()
    }

    val filteredClips by remember(allClips, stateFilter, clipFilter, selectedMonth, selectedDay, searchQuery) {
        derivedStateOf {
            allClips.filter { item ->
                val matchesState = when (stateFilter) {
                    StateFilter.ALL -> true
                    StateFilter.STAGED -> item.saveState != ClipboardSaveState.SAVED
                    StateFilter.SAVED -> item.saveState == ClipboardSaveState.SAVED
                }
                val matchesType = clipFilter == null || item.itemType == clipFilter?.name
                val matchesMonth = selectedMonth == null || item.monthBucket == selectedMonth
                val matchesDay = selectedDay == null || item.dateBucket == selectedDay
                val q = searchQuery.trim().lowercase()
                val matchesQuery = q.isEmpty() ||
                    item.title.lowercase().contains(q) ||
                    item.textContent.lowercase().contains(q) ||
                    item.savedFolderPath.lowercase().contains(q) ||
                    item.mimeType.lowercase().contains(q)
                matchesState && matchesType && matchesMonth && matchesDay && matchesQuery
            }
        }
    }

    val groupedSavedClips = remember(filteredClips, stateFilter, selectedMonth, selectedDay) {
        if (stateFilter == StateFilter.SAVED || selectedMonth != null || selectedDay != null) {
            filteredClips.groupBy { it.savedFolderPath.ifBlank { "Staged in Vault" } }
        } else {
            emptyMap()
        }
    }

    val filteredHistory by remember(allEntries, histFilter, searchQuery) {
        derivedStateOf {
            allEntries.filter { entry ->
                val matchesType = histFilter == null || entry.type == histFilter?.name
                val q = searchQuery.trim().lowercase()
                val matchesQuery = q.isEmpty() ||
                    entry.title.lowercase().contains(q) ||
                    entry.content.lowercase().contains(q) ||
                    entry.secondaryText.lowercase().contains(q)
                matchesType && matchesQuery
            }
        }
    }

    val selectedClipboardItems = allClips.filter { it.id in selectedClipIds }

    fun exportClipboardItems(items: List<ClipboardItemEntity>) {
        NoteAppExporter.createClipboardShareIntent(
            context = context,
            title = "Send clipboard items to a note app",
            items = items,
            clipboardVault = clipboardVault,
        ).onSuccess { chooser ->
            pendingExportItems = items.distinctBy { it.id }
            exportLauncher.launch(chooser)
        }.onFailure { error ->
            clipNotice = "Export failed: ${error.localizedMessage ?: "selected items could not be shared."}"
        }
    }

    fun cancelClipSelection() {
        selectedClipIds = emptySet()
        isSelectingClips = false
    }

    fun keepExportedItems() {
        showExportCleanupChoice = false
        pendingExportItems = null
        cancelClipSelection()
    }

    fun removeExportedItems() {
        val items = pendingExportItems ?: return
        scope.launch {
            var removedCount = 0
            try {
                items.forEach { item ->
                    clipboardVault.delete(item)
                    removedCount++
                }
                clipNotice = "Removed $removedCount item(s) from KeyScribe. Saved folder copies remain."
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                clipNotice = "Cleanup removed $removedCount of ${items.size} item(s): ${e.localizedMessage ?: "storage error"}"
            } finally {
                showExportCleanupChoice = false
                pendingExportItems = null
                selectedClipIds = emptySet()
                isSelectingClips = false
            }
        }
    }

    fun startDownload(rawUrl: String) {
        val url = rawUrl.trim()
        if (url.isEmpty()) return
        downloadJob?.cancel()
        deletedUndoItem = null
        clipNotice = null
        downloadJob = scope.launch {
            downloader.downloadToVault(
                rawUrl = url,
                autoSaveToFolder = autoSaveDownloadsToFolders,
                totalLimitMb = totalVaultLimitMb,
            ).onSuccess { item ->
                urlDraft = ""
                clipNotice = if (item.saveState == ClipboardSaveState.SAVED) {
                    "Downloaded & saved to ${item.savedFolderPath}"
                } else {
                    "Downloaded ${item.title} — staged in Vault"
                }
            }
        }
    }

    fun saveItemToDateFolder(item: ClipboardItemEntity) {
        scope.launch {
            MediaFolderOrganizer.saveClipboardMediaToDateFolder(context, item)
                .onSuccess { saved ->
                    clipboardVault.markSavedToFolder(
                        itemId = item.id,
                        folderPath = saved.displayFolderPath,
                        savedUri = saved.uri.toString(),
                        monthBucket = saved.monthBucket,
                        dateBucket = saved.dateBucket,
                    )
                    clipNotice = "Saved to ${saved.displayFolderPath}"
                }
                .onFailure { err ->
                    clipNotice = "Save failed: ${err.localizedMessage}"
                }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Vault & History",
                    fontFamily = DisplayFontFamily,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onBackground,
                )
                Text(
                    text = "${formatFileSize(totalVaultBytes)} / $totalVaultLimitMb MB · ${allClips.size} clips · ${allEntries.size} logs",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (activeTab == VaultTab.CLIPBOARD && allClips.any { !it.isPinned }) {
                TextButton(
                    onClick = { scope.launch { clipboardVault.clearUnpinned() } },
                    modifier = Modifier.testTag("clips_clear_unpinned"),
                ) {
                    Text("Clear")
                }
            } else if (activeTab == VaultTab.HISTORY && allEntries.isNotEmpty()) {
                TextButton(
                    onClick = { scope.launch { historyRepository.clearAll() } },
                    modifier = Modifier.testTag("history_clear_all"),
                ) {
                    Text("Clear All")
                }
            }
        }

        // Tab Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surfaceVariant)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            VaultTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) colors.surface else colors.surfaceVariant)
                        .clickable {
                            activeTab = tab
                            if (tab != VaultTab.CLIPBOARD) {
                                isSelectingClips = false
                                selectedClipIds = emptySet()
                            }
                        }
                        .testTag("vault_tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab.label,
                        fontFamily = DisplayFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                    )
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(if (activeTab == VaultTab.CLIPBOARD) "Search clips, folders, videos..." else "Search math, scans, voice...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("history_search_input"),
        )

        if (activeTab == VaultTab.CLIPBOARD) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isSelectingClips) {
                    Text(
                        text = "${selectedClipboardItems.size} selected",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    val allSelected = allClips.isNotEmpty() && allClips.all { it.id in selectedClipIds }
                    TextButton(
                        onClick = {
                            selectedClipIds = if (allSelected) {
                                emptySet()
                            } else {
                                allClips.mapTo(mutableSetOf()) { it.id }
                            }
                        },
                        modifier = Modifier.testTag("clips_select_all"),
                    ) {
                        Text(if (allSelected) "Deselect all" else "Select all")
                    }
                    TextButton(onClick = ::cancelClipSelection, modifier = Modifier.testTag("clips_cancel_select")) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = { exportClipboardItems(selectedClipboardItems) },
                        enabled = selectedClipboardItems.isNotEmpty(),
                        modifier = Modifier.testTag("clips_export_selected"),
                    ) {
                        Text("Export selected")
                    }
                } else {
                    Text(
                        text = "${allClips.size} clipboard item(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = { isSelectingClips = true },
                        enabled = allClips.isNotEmpty(),
                        modifier = Modifier.testTag("clips_select_items"),
                    ) {
                        Text("Select")
                    }
                    Button(
                        onClick = { exportClipboardItems(allClips) },
                        enabled = allClips.isNotEmpty(),
                        modifier = Modifier.testTag("clips_export_all"),
                    ) {
                        Text("Export all")
                    }
                }
            }
        }

        if (activeTab == VaultTab.CLIPBOARD) {
            // Direct Media Link Downloader Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = urlDraft,
                        onValueChange = { urlDraft = it },
                        placeholder = { Text("https://... image or video link", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vault_download_url_input"),
                    )
                    IconButton(
                        onClick = {
                            when (val res = clipboardVault.captureFromSystemClipboardDetailed()) {
                                is ClipboardReadResult.Text -> {
                                    urlDraft = res.value.trim()
                                    if (DirectMediaDownloader.looksLikeDirectMediaUrl(urlDraft)) {
                                        clipNotice = "Detected direct media link — tap Get"
                                    }
                                }
                                ClipboardReadResult.SensitiveBlocked -> clipNotice = "Skipped sensitive clipboard item."
                                ClipboardReadResult.Empty -> clipNotice = "System clipboard is empty."
                            }
                        },
                        modifier = Modifier.testTag("vault_paste_url_btn"),
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = "Paste link from clipboard")
                    }
                    val isDownloading = downloadState is MediaDownloadState.Downloading
                    Button(
                        onClick = {
                            if (isDownloading) {
                                downloadJob?.cancel()
                            } else {
                                startDownload(urlDraft)
                            }
                        },
                        enabled = isDownloading || urlDraft.isNotBlank(),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("vault_download_btn"),
                    ) {
                        if (isDownloading) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancel", modifier = Modifier.size(16.dp))
                        } else {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Get", fontSize = 12.sp)
                        }
                    }
                }

                when (val st = downloadState) {
                    is MediaDownloadState.Downloading -> {
                        val p = st.progress
                        if (p != null) {
                            LinearProgressIndicator(
                                progress = { p },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                            )
                        }
                        val sizeText = if (st.totalBytes > 0L) {
                            "${formatFileSize(st.bytesRead)} / ${formatFileSize(st.totalBytes)}"
                        } else {
                            formatFileSize(st.bytesRead)
                        }
                        Text(
                            text = "Downloading ${st.detectedType?.label ?: "media"} · $sizeText",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = colors.primary,
                        )
                    }
                    is MediaDownloadState.Error -> {
                        Text(
                            text = st.message,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = colors.error,
                            modifier = Modifier.clickable { downloader.reset() },
                        )
                    }
                    MediaDownloadState.Cancelled -> {
                        Text(
                            text = "Download cancelled.",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    else -> Unit
                }
            }

            // Capture Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onRequestAddImage,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("vault_add_image_btn"),
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Add Image", fontSize = 12.sp)
                }
                Button(
                    onClick = onRequestAddFile,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("vault_add_file_btn"),
                ) {
                    Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Add File", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        when (val res = clipboardVault.captureFromSystemClipboardDetailed()) {
                            is ClipboardReadResult.Text -> {
                                scope.launch { clipboardVault.saveText(res.value) }
                                clipNotice = "Saved text from system clipboard."
                            }
                            ClipboardReadResult.SensitiveBlocked -> {
                                clipNotice = "Blocked sensitive clipboard item (password or OTP)."
                            }
                            ClipboardReadResult.Empty -> {
                                clipNotice = "System clipboard text is empty."
                            }
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = "Save system clipboard", modifier = Modifier.size(16.dp))
                }
            }

            // Inline Notice / Undo Banner
            AnimatedVisibility(visible = clipNotice != null || deletedUndoItem != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.primaryContainer.copy(alpha = 0.55f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = clipNotice ?: "Removed ${deletedUndoItem?.title.orEmpty()}",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = colors.primary,
                        modifier = Modifier.weight(1f).clickable {
                            clipNotice = null
                            deletedUndoItem = null
                        },
                    )
                    deletedUndoItem?.let { undoTarget ->
                        TextButton(
                            onClick = {
                                scope.launch {
                                    clipboardVault.restore(undoTarget)
                                    deletedUndoItem = null
                                    clipNotice = "Restored ${undoTarget.title}"
                                }
                            },
                        ) {
                            Text("Undo", fontSize = 11.sp)
                        }
                    }
                }
            }

            // State + Media Type Filters
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StateFilter.entries.forEach { sf ->
                    FilterPill(sf.label, stateFilter == sf) {
                        stateFilter = sf
                        if (sf == StateFilter.STAGED) {
                            selectedMonth = null
                            selectedDay = null
                        }
                    }
                }
                ClipboardItemType.entries.forEach { t ->
                    FilterPill(t.label, clipFilter == t) {
                        clipFilter = if (clipFilter == t) null else t
                    }
                }
            }

            // Dynamic YYYY-MM & YYYY-MM-DD Folder Chips
            if (availableMonths.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterPill("All Dates", selectedMonth == null && selectedDay == null) {
                        selectedMonth = null
                        selectedDay = null
                    }
                    availableMonths.forEach { month ->
                        FilterPill(month, selectedMonth == month) {
                            if (selectedMonth == month) {
                                selectedMonth = null
                                selectedDay = null
                            } else {
                                selectedMonth = month
                                selectedDay = null
                            }
                        }
                    }
                    availableDays.forEach { day ->
                        FilterPill(day.substringAfter('-'), selectedDay == day) {
                            selectedDay = if (selectedDay == day) null else day
                        }
                    }
                }
            }

            if (filteredClips.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Icon(
                            Icons.Filled.ContentPaste,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = "Offline Clipboard is empty",
                            fontFamily = DisplayFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        Text(
                            text = "Paste a direct HTTPS image/video link above, share media to KeyScribe, or tap + Image / + File.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (groupedSavedClips.isNotEmpty()) {
                        groupedSavedClips.forEach { (folder, itemsInFolder) ->
                            item(key = "hdr_$folder") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(top = 4.dp, start = 2.dp),
                                ) {
                                    Icon(Icons.Filled.Folder, contentDescription = null, tint = colors.primary, modifier = Modifier.size(15.dp))
                                    Text(
                                        text = "$folder · ${itemsInFolder.size}",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        color = colors.primary,
                                    )
                                }
                            }
                            items(itemsInFolder, key = { it.id }) { item ->
                                ClipboardVaultCard(
                                    item = item,
                                    selectionMode = isSelectingClips,
                                    isSelected = item.id in selectedClipIds,
                                    onToggleSelection = {
                                        selectedClipIds = if (item.id in selectedClipIds) {
                                            selectedClipIds - item.id
                                        } else {
                                            selectedClipIds + item.id
                                        }
                                    },
                                    canAddToPacks = expressionRepository != null,
                                    showNoteAction = showClipboardNoteAction,
                                    onPaste = { onPasteRichItemToPlayground(item) },
                                    onSaveToFolder = { saveItemToDateFolder(item) },
                                    onAddSticker = { packPickerRequest = item to ExpressionCategory.STICKER },
                                    onAddEmoji = { packPickerRequest = item to ExpressionCategory.EMOJI },
                                    onSaveToNote = { noteExportItem = item },
                                    onPin = { scope.launch { clipboardVault.togglePin(item) } },
                                    onCopy = {
                                        clipboardVault.copyItemToSystemClipboard(item)
                                        clipNotice = "Copied ${item.title}"
                                    },
                                    onRemove = {
                                        if (item.saveState == ClipboardSaveState.SAVED && item.savedUri.isNotBlank()) {
                                            removeConfirmItem = item
                                        } else {
                                            scope.launch {
                                                clipboardVault.delete(item)
                                                deletedUndoItem = item
                                                clipNotice = null
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    } else {
                        items(filteredClips, key = { it.id }) { item ->
                            ClipboardVaultCard(
                                item = item,
                                selectionMode = isSelectingClips,
                                isSelected = item.id in selectedClipIds,
                                onToggleSelection = {
                                    selectedClipIds = if (item.id in selectedClipIds) {
                                        selectedClipIds - item.id
                                    } else {
                                        selectedClipIds + item.id
                                    }
                                },
                                canAddToPacks = expressionRepository != null,
                                showNoteAction = showClipboardNoteAction,
                                onPaste = { onPasteRichItemToPlayground(item) },
                                onSaveToFolder = { saveItemToDateFolder(item) },
                                onAddSticker = { packPickerRequest = item to ExpressionCategory.STICKER },
                                onAddEmoji = { packPickerRequest = item to ExpressionCategory.EMOJI },
                                onSaveToNote = { noteExportItem = item },
                                onPin = { scope.launch { clipboardVault.togglePin(item) } },
                                onCopy = {
                                    clipboardVault.copyItemToSystemClipboard(item)
                                    clipNotice = "Copied ${item.title}"
                                },
                                onRemove = {
                                    if (item.saveState == ClipboardSaveState.SAVED && item.savedUri.isNotBlank()) {
                                        removeConfirmItem = item
                                    } else {
                                        scope.launch {
                                            clipboardVault.delete(item)
                                            deletedUndoItem = item
                                            clipNotice = null
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterPill("All", histFilter == null) { histFilter = null }
                HistoryType.entries.forEach { type ->
                    FilterPill(type.label, histFilter == type) { histFilter = type }
                }
            }

            if (filteredHistory.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Icon(
                            Icons.Filled.History,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = stringResource(R.string.empty_history_title),
                            fontFamily = DisplayFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.empty_history_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filteredHistory, key = { it.id }) { item ->
                        val type = HistoryType.entries.find { it.name == item.type } ?: HistoryType.CLIPBOARD_PIN
                        val icon = when (type) {
                            HistoryType.MATH_SOLVE -> Icons.Filled.Functions
                            HistoryType.SCAN_OCR -> Icons.Filled.DocumentScanner
                            HistoryType.HANDWRITING -> Icons.Filled.Draw
                            HistoryType.VOICE_TRANSCRIPT -> Icons.Filled.Mic
                            HistoryType.CLIPBOARD_PIN -> Icons.Filled.History
                        }
                        val accent = when (type) {
                            HistoryType.MATH_SOLVE -> colors.secondary
                            HistoryType.VOICE_TRANSCRIPT -> colors.tertiary
                            else -> colors.primary
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.surface)
                                .border(1.dp, colors.outlineVariant, RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(icon, contentDescription = type.label, tint = accent, modifier = Modifier.size(16.dp))
                                Text(
                                    text = type.label.uppercase(),
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = accent,
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cb.setPrimaryClip(ClipData.newPlainText("KeyScribe", item.content))
                                    },
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onSendToPlayground(item.content) }) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send to keyboard",
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(onClick = { scope.launch { historyRepository.delete(item) } }) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete",
                                        tint = colors.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Text(
                                text = item.content,
                                fontFamily = if (type == HistoryType.MATH_SOLVE) MonoFontFamily else DisplayFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.onSurface,
                            )
                            if (item.secondaryText.isNotBlank()) {
                                Text(
                                    text = item.secondaryText,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 4,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialogs
    packPickerRequest?.let { (item, category) ->
        if (expressionRepository != null) {
            PackTargetPickerDialog(
                item = item,
                targetCategory = category,
                expressionRepo = expressionRepository,
                onAdded = { packTitle, label ->
                    clipNotice = "Added \"$label\" to $packTitle"
                    packPickerRequest = null
                },
                onDismiss = { packPickerRequest = null },
            )
        }
    }

    if (showExportCleanupChoice && !pendingExportItems.isNullOrEmpty()) {
        val exportCount = pendingExportItems?.size ?: 0
        AlertDialog(
            onDismissRequest = ::keepExportedItems,
            title = { Text("Choose what to do with these clips") },
            text = {
                Text(
                    "The share sheet closed. Keep the $exportCount original item(s) in KeyScribe, " +
                        "or remove them from KeyScribe? Any saved folder copies will remain."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = ::keepExportedItems,
                    modifier = Modifier.testTag("clips_keep_after_export"),
                ) {
                    Text("Keep in KeyScribe")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = ::removeExportedItems,
                    modifier = Modifier.testTag("clips_remove_after_export"),
                ) {
                    Text("Remove from KeyScribe", color = colors.error)
                }
            },
        )
    }

    noteExportItem?.let { item ->
        SaveToNoteAppDialog(
            item = item,
            defaultFormat = defaultNoteExportFormat,
            onSavedLocalNote = { folderPath, savedUri, monthBucket, dateBucket ->
                scope.launch {
                    clipboardVault.markSavedToFolder(item.id, folderPath, savedUri, monthBucket, dateBucket)
                    clipNotice = "Saved note to $folderPath"
                }
            },
            onDismiss = { noteExportItem = null },
        )
    }

    removeConfirmItem?.let { item ->
        RemoveSavedClipDialog(
            item = item,
            onRemoveVaultOnly = {
                scope.launch {
                    clipboardVault.delete(item, deleteSavedCopy = false)
                    clipNotice = "Removed from Vault (folder copy kept)"
                    removeConfirmItem = null
                }
            },
            onRemoveVaultAndSaved = {
                scope.launch {
                    clipboardVault.delete(item, deleteSavedCopy = true)
                    clipNotice = "Deleted from Vault and folder"
                    removeConfirmItem = null
                }
            },
            onDismiss = { removeConfirmItem = null },
        )
    }
}

@Composable
private fun ClipboardVaultCard(
    item: ClipboardItemEntity,
    selectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelection: () -> Unit,
    canAddToPacks: Boolean,
    showNoteAction: Boolean,
    onPaste: () -> Unit,
    onSaveToFolder: () -> Unit,
    onAddSticker: () -> Unit,
    onAddEmoji: () -> Unit,
    onSaveToNote: () -> Unit,
    onPin: () -> Unit,
    onCopy: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val type = ClipboardItemType.entries.find { it.name == item.itemType } ?: ClipboardItemType.TEXT
    val isSaved = item.saveState == ClipboardSaveState.SAVED
    var videoThumb by remember(item.localPath, type) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.localPath, type) {
        if (type == ClipboardItemType.VIDEO && item.localPath.isNotBlank()) {
            videoThumb = MediaStickerConverter.extractVideoFrame(File(item.localPath), 0L, maxSide = 160)
        }
    }
    DisposableEffect(item.localPath) {
        onDispose {
            videoThumb?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(
                width = if (item.isPinned) 1.5.dp else 1.dp,
                color = if (item.isPinned) colors.secondary else colors.outlineVariant,
                shape = RoundedCornerShape(16.dp),
            )
            .clickable {
                if (selectionMode) onToggleSelection() else onPaste()
            }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelection() },
                    modifier = Modifier.testTag("clip_select_${item.id}"),
                )
            }
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    type == ClipboardItemType.IMAGE && item.localPath.isNotBlank() -> {
                        AsyncImage(
                            model = File(item.localPath),
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    type == ClipboardItemType.VIDEO && videoThumb != null -> {
                        Image(
                            bitmap = videoThumb!!.asImageBitmap(),
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = when (type) {
                                ClipboardItemType.IMAGE -> Icons.Filled.Image
                                ClipboardItemType.VIDEO -> Icons.Filled.Videocam
                                ClipboardItemType.FILE -> Icons.Filled.Description
                                ClipboardItemType.TEXT -> Icons.Filled.ContentPaste
                            },
                            contentDescription = type.label,
                            tint = colors.primary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                if (type == ClipboardItemType.VIDEO && item.durationMs > 0L) {
                    Text(
                        text = formatDurationMs(item.durationMs),
                        fontFamily = MonoFontFamily,
                        fontSize = 8.sp,
                        color = colors.onPrimary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .background(colors.primary.copy(alpha = 0.85f))
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = item.title,
                        fontFamily = DisplayFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (type != ClipboardItemType.TEXT || isSaved) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (isSaved) colors.tertiaryContainer else colors.secondaryContainer
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = if (isSaved) "SAVED" else "STAGED",
                                fontFamily = MonoFontFamily,
                                fontSize = 8.sp,
                                color = if (isSaved) colors.tertiary else colors.secondary,
                            )
                        }
                    }
                }
                Text(
                    text = if (type == ClipboardItemType.TEXT) {
                        item.textContent
                    } else {
                        "${type.label} · ${formatFileSize(item.sizeBytes)} · ${item.mimeType.substringAfter('/')}"
                    },
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.savedFolderPath.isNotBlank()) {
                    Text(
                        text = item.savedFolderPath,
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (type != ClipboardItemType.TEXT) {
                SmallActionChip(
                    label = if (isSaved) "Save Again" else "Save",
                    icon = Icons.Filled.SaveAlt,
                    highlight = !isSaved,
                    onClick = onSaveToFolder,
                )
                if (canAddToPacks && (type == ClipboardItemType.IMAGE || type == ClipboardItemType.VIDEO)) {
                    SmallActionChip("Sticker", Icons.Filled.AutoAwesome, false, onAddSticker)
                    SmallActionChip("Emoji", Icons.Filled.SentimentSatisfiedAlt, false, onAddEmoji)
                }
            } else if (showNoteAction) {
                SmallActionChip("Note App", Icons.Filled.NoteAlt, true, onSaveToNote)
            }
            SmallActionChip("Copy", Icons.Filled.ContentCopy, false, onCopy)
            IconButton(onClick = onPin) {
                Icon(
                    imageVector = if (item.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (item.isPinned) "Unpin" else "Pin",
                    tint = if (item.isPinned) colors.secondary else colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = "Remove",
                    tint = colors.error.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun SmallActionChip(
    label: String,
    icon: ImageVector,
    highlight: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlight) colors.primaryContainer else colors.surfaceVariant)
            .border(
                width = 0.75.dp,
                color = if (highlight) colors.primary else colors.outlineVariant,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlight) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) colors.primary else colors.onSurface,
        )
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
            .border(
                1.dp,
                if (selected) colors.primary else colors.outlineVariant,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) colors.primary else colors.onSurfaceVariant,
        )
    }
}
