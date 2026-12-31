package com.example.ui

import android.graphics.Bitmap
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.ClipboardItemEntity
import com.example.data.ClipboardItemType
import com.example.expression.ExpressionCategory
import com.example.expression.ExpressionPackRepository
import com.example.media.MediaFolderOrganizer
import com.example.media.MediaStickerConverter
import com.example.media.NoteAppExporter
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun PackTargetPickerDialog(
    item: ClipboardItemEntity,
    targetCategory: ExpressionCategory,
    expressionRepo: ExpressionPackRepository,
    onAdded: (packTitle: String, label: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val allPackStates by expressionRepo.packStates.collectAsState(initial = emptyList())
    val matchingPacks = remember(allPackStates, targetCategory) {
        allPackStates.filter { it.pack.category == targetCategory }
    }

    val isVideo = item.itemType == ClipboardItemType.VIDEO.name
    val isGif = item.mimeType == "image/gif"

    var selectedPackId by remember(matchingPacks) {
        mutableStateOf(matchingPacks.firstOrNull { it.pack.isCustom }?.pack?.id ?: matchingPacks.firstOrNull()?.pack?.id.orEmpty())
    }
    var creatingNewPack by remember { mutableStateOf(false) }
    var newPackTitle by remember { mutableStateOf("") }
    var itemLabel by remember {
        val base = item.title.substringBeforeLast('.').replace('_', ' ').take(18)
        mutableStateOf(if (targetCategory == ExpressionCategory.EMOJI) ":${base.lowercase().replace(' ', '_')}:" else base)
    }
    var fallbackEmoji by remember { mutableStateOf("✨") }
    var exportAsAnimatedGif by remember { mutableStateOf(isGif) }
    var framePosMs by remember { mutableFloatStateOf(0f) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val videoDurationMs = item.durationMs.coerceAtLeast(1000L)

    LaunchedEffect(item.localPath, framePosMs, isVideo) {
        if (isVideo && item.localPath.isNotBlank()) {
            val bmp = MediaStickerConverter.extractVideoFrame(
                File(item.localPath),
                positionMs = framePosMs.toLong(),
                maxSide = 320,
            )
            previewBitmap?.let { old -> if (!old.isRecycled && old !== bmp) old.recycle() }
            previewBitmap = bmp
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            previewBitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    val targetSizePx = if (targetCategory == ExpressionCategory.EMOJI) 192 else 320

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(24.dp)),
            color = colors.background,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (targetCategory == ExpressionCategory.EMOJI) {
                                "Add to Emoji Pack"
                            } else {
                                "Add to Sticker Pack"
                            },
                            fontFamily = DisplayFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onBackground,
                        )
                        Text(
                            text = item.title,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { if (!isSaving) onDismiss() }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close")
                    }
                }

                // Preview + Video Frame Scrubber
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(74.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isVideo && previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap!!.asImageBitmap(),
                                contentDescription = "Selected video frame",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize(),
                            )
                        } else if (!isVideo && item.localPath.isNotBlank()) {
                            AsyncImage(
                                model = File(item.localPath),
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = when {
                                isVideo -> "Convert video to ${targetCategory.shortLabel}"
                                isGif -> "Animated GIF preserved"
                                else -> "Center-cropped square ${targetSizePx}px PNG"
                            },
                            fontFamily = DisplayFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        if (isVideo) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CompactModeChip("Still Frame", !exportAsAnimatedGif) { exportAsAnimatedGif = false }
                                CompactModeChip("GIF Loop", exportAsAnimatedGif) { exportAsAnimatedGif = true }
                            }
                        } else if (isGif) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CompactModeChip("Animated GIF", exportAsAnimatedGif) { exportAsAnimatedGif = true }
                                CompactModeChip("Static PNG", !exportAsAnimatedGif) { exportAsAnimatedGif = false }
                            }
                        }
                    }
                }

                if (isVideo) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (exportAsAnimatedGif) "GIF loop start time" else "Pick still frame",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                text = formatDurationMs(framePosMs.toLong()),
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = colors.primary,
                            )
                        }
                        Slider(
                            value = framePosMs,
                            onValueChange = { framePosMs = it },
                            valueRange = 0f..videoDurationMs.toFloat(),
                        )
                    }
                }

                // Label + Optional Fallback Emoji
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = itemLabel,
                        onValueChange = { itemLabel = it.take(24) },
                        label = { Text("Label") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    if (targetCategory == ExpressionCategory.EMOJI) {
                        OutlinedTextField(
                            value = fallbackEmoji,
                            onValueChange = { fallbackEmoji = it.take(4) },
                            label = { Text("Fallback") },
                            singleLine = true,
                            modifier = Modifier.width(86.dp),
                        )
                    }
                }

                // Pack Selector Header + Create New Pack toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Choose Pack",
                        fontFamily = DisplayFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                    TextButton(
                        onClick = { creatingNewPack = !creatingNewPack },
                        modifier = Modifier.testTag("pack_picker_new_toggle"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (creatingNewPack) "Use Existing" else "New Pack")
                    }
                }

                if (creatingNewPack) {
                    OutlinedTextField(
                        value = newPackTitle,
                        onValueChange = { newPackTitle = it.take(32) },
                        label = { Text("New ${targetCategory.label} pack name") },
                        placeholder = { Text(if (targetCategory == ExpressionCategory.EMOJI) "e.g. Reaction Cats" else "e.g. Favorites") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pack_picker_new_name_input"),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 176.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(matchingPacks, key = { it.pack.id }) { state ->
                            val selected = selectedPackId == state.pack.id
                            val accent = Color(state.pack.accentColorHex)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) colors.primaryContainer else colors.surface)
                                    .border(
                                        width = if (selected) 1.5.dp else 0.75.dp,
                                        color = if (selected) colors.primary else colors.outlineVariant,
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .clickable { selectedPackId = state.pack.id }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = state.pack.previewGlyph.take(2),
                                    fontSize = 18.sp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = state.pack.title,
                                        fontFamily = DisplayFontFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (state.pack.isCustom) "Custom · ${state.pack.items.size} items" else "${state.pack.items.size} items",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 9.sp,
                                        color = if (state.pack.isCustom) accent else colors.onSurfaceVariant,
                                    )
                                }
                                if (selected) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                errorMsg?.let { msg ->
                    Text(msg, fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.error)
                }

                Button(
                    onClick = {
                        isSaving = true
                        errorMsg = null
                        scope.launch {
                            try {
                                val srcFile = File(item.localPath)
                                val converted = when {
                                    isVideo && exportAsAnimatedGif -> MediaStickerConverter.convertVideoLoopToGif(
                                        context = context,
                                        videoFile = srcFile,
                                        startMs = framePosMs.toLong(),
                                        durationMs = videoDurationMs,
                                        sizePx = if (targetCategory == ExpressionCategory.EMOJI) 128 else 160,
                                    )
                                    isVideo -> MediaStickerConverter.convertVideoStillToPackMedia(
                                        context = context,
                                        videoFile = srcFile,
                                        positionMs = framePosMs.toLong(),
                                        targetSizePx = targetSizePx,
                                    )
                                    else -> MediaStickerConverter.convertImageToPackMedia(
                                        context = context,
                                        sourceFile = srcFile,
                                        sourceMime = item.mimeType,
                                        keepAnimatedIfGif = exportAsAnimatedGif && isGif,
                                        targetSizePx = targetSizePx,
                                    )
                                }.getOrElse { err ->
                                    errorMsg = err.localizedMessage ?: "Conversion failed."
                                    isSaving = false
                                    return@launch
                                }

                                val (packId, packTitle) = if (creatingNewPack) {
                                    val created = expressionRepo.createCustomPack(
                                        title = newPackTitle,
                                        category = targetCategory,
                                    )
                                    created.id to created.title
                                } else {
                                    val chosen = matchingPacks.firstOrNull { it.pack.id == selectedPackId }?.pack
                                        ?: matchingPacks.firstOrNull()?.pack
                                    if (chosen == null) {
                                        val created = expressionRepo.createCustomPack("My ${targetCategory.label}", targetCategory)
                                        created.id to created.title
                                    } else {
                                        chosen.id to chosen.title
                                    }
                                }

                                val added = expressionRepo.addCustomItemToPack(
                                    packId = packId,
                                    category = targetCategory,
                                    label = itemLabel,
                                    fallbackEmoji = fallbackEmoji,
                                    sourceFile = converted.file,
                                    mimeType = converted.mimeType,
                                    isAnimated = converted.isAnimated,
                                )
                                runCatching { converted.file.delete() }
                                added.onSuccess {
                                    onAdded(packTitle, itemLabel.ifBlank { it.label })
                                }.onFailure { err ->
                                    errorMsg = err.localizedMessage ?: "Could not save to pack."
                                }
                            } finally {
                                isSaving = false
                            }
                        }
                    },
                    enabled = !isSaving && (!creatingNewPack || newPackTitle.isNotBlank()),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("pack_picker_confirm_btn"),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.onPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Converting & Saving…")
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add to ${targetCategory.label} Pack")
                    }
                }
            }
        }
    }
}

@Composable
fun SaveToNoteAppDialog(
    item: ClipboardItemEntity,
    defaultFormat: String,
    onSavedLocalNote: (folderPath: String, savedUri: String, monthBucket: String, dateBucket: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val installedApps = remember(context) { NoteAppExporter.getInstalledNoteApps(context) }

    var noteTitle by remember(item.id) { mutableStateOf(item.title) }
    var format by remember(defaultFormat) { mutableStateOf(defaultFormat) }
    var isSavingLocal by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(24.dp)),
            color = colors.background,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        Icon(Icons.Filled.NoteAlt, contentDescription = null, tint = colors.secondary)
                        Text(
                            text = "Save to Note App",
                            fontFamily = DisplayFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onBackground,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close")
                    }
                }

                OutlinedTextField(
                    value = noteTitle,
                    onValueChange = { noteTitle = it },
                    label = { Text("Note title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = item.textContent,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surface)
                        .padding(10.dp),
                )

                if (installedApps.isNotEmpty()) {
                    Text(
                        text = "Quick Shortcuts",
                        fontFamily = DisplayFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        installedApps.forEach { target ->
                            OutlinedButton(
                                onClick = {
                                    NoteAppExporter.sendToNoteApp(context, target, noteTitle, item.textContent)
                                    onDismiss()
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(target.displayName, fontSize = 12.sp)
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        NoteAppExporter.openShareSheet(context, noteTitle, item.textContent)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("note_export_share_sheet"),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("More Note Apps (Share Sheet)")
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Or save dated note file",
                            fontFamily = DisplayFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CompactModeChip(".txt", format == "txt") { format = "txt" }
                            CompactModeChip(".md", format == "md") { format = "md" }
                        }
                    }
                    Text(
                        text = MediaFolderOrganizer.relativePathFor(ClipboardItemType.TEXT),
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = colors.primary,
                    )
                    OutlinedButton(
                        onClick = {
                            isSavingLocal = true
                            scope.launch {
                                MediaFolderOrganizer.saveTextNoteToDateFolder(
                                    context = context,
                                    title = noteTitle,
                                    content = item.textContent,
                                    format = format,
                                ).onSuccess { saved ->
                                    onSavedLocalNote(
                                        saved.displayFolderPath,
                                        saved.uri.toString(),
                                        saved.monthBucket,
                                        saved.dateBucket,
                                    )
                                    onDismiss()
                                }.onFailure { err ->
                                    statusMsg = err.localizedMessage ?: "Could not save note file."
                                }
                                isSavingLocal = false
                            }
                        },
                        enabled = !isSavingLocal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("note_export_save_dated_file"),
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isSavingLocal) "Saving…" else "Save to KeyScribe / Notes")
                    }
                }

                statusMsg?.let {
                    Text(it, fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.error)
                }
            }
        }
    }
}

@Composable
fun RemoveSavedClipDialog(
    item: ClipboardItemEntity,
    onRemoveVaultOnly: () -> Unit,
    onRemoveVaultAndSaved: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Remove saved item?",
                    fontFamily = DisplayFontFamily,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                )
                Text(
                    text = "This clip is saved in ${item.savedFolderPath}. Keep the folder copy or delete both?",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Button(
                    onClick = onRemoveVaultOnly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Remove from Vault Only")
                }
                OutlinedButton(
                    onClick = onRemoveVaultAndSaved,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Delete Saved Copy Too", color = colors.error)
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
private fun CompactModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
            .border(
                1.dp,
                if (selected) colors.primary else colors.outlineVariant,
                RoundedCornerShape(9.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) colors.primary else colors.onSurfaceVariant,
        )
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format("%d:%02d", min, sec)
}
