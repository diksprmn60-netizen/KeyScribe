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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ai.DocCleanupMode
import com.example.ai.DocumentOcrHelper
import com.example.ai.KeyScribeAiRepository
import com.example.ai.decodeSampledBitmap
import com.example.data.ClipboardItemType
import com.example.data.ClipboardReadResult
import com.example.data.ClipboardVaultRepository
import com.example.data.HistoryRepository
import com.example.data.HistoryType
import com.example.data.ImeBridgeEvent
import com.example.data.ImeEventBus
import com.example.data.MiniWindowTool
import com.example.data.formatFileSize
import com.example.media.DirectMediaDownloader
import com.example.media.MediaDownloadState
import com.example.media.NoteAppExporter
import com.example.scanner.ScanMode
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ScanPanel(
    controller: InputController,
    aiRepository: KeyScribeAiRepository,
    historyRepository: HistoryRepository,
    clipboardVault: ClipboardVaultRepository,
    canSaveHistory: Boolean,
    onlineAiEnabled: Boolean,
    totalVaultLimitMb: Int = 250,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = LocalKeyboardPalette.current
    val scope = rememberCoroutineScope()
    val scannedFullText by ImeEventBus.lastScannedFullText.collectAsState()
    val scannedBlocks by ImeEventBus.lastScannedBlocks.collectAsState()
    val latestCapture by ImeEventBus.latestCapture.collectAsState()

    var isCleaning by remember { mutableStateOf(false) }
    var isProcessingCapture by remember { mutableStateOf(false) }
    var cleanedPreview by remember { mutableStateOf("") }
    var captureStatus by remember { mutableStateOf<String?>(null) }
    var scanError by remember { mutableStateOf<String?>(null) }

    fun runCleanup(mode: DocCleanupMode) {
        if (!onlineAiEnabled) {
            scanError = "Online AI is off (Offline-First mode). Enable it in Settings to use AI cleanup."
            return
        }
        if (scannedFullText.isBlank()) return
        isCleaning = true
        scanError = null
        cleanedPreview = ""
        scope.launch {
            try {
                aiRepository.cleanupDocumentStream(scannedFullText, mode)
                    .collect { partial -> cleanedPreview = partial }
                if (canSaveHistory && cleanedPreview.isNotBlank()) {
                    historyRepository.save(
                        type = HistoryType.SCAN_OCR,
                        title = "Scan · ${mode.label}",
                        content = cleanedPreview,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                scanError = e.localizedMessage ?: "AI cleanup failed."
            } finally {
                isCleaning = false
            }
        }
    }

    fun ocrCapture(filePath: String) {
        val file = File(filePath)
        if (!file.exists()) {
            scanError = "Captured screenshot file not found."
            return
        }
        isProcessingCapture = true
        scanError = null
        captureStatus = "Running offline OCR…"
        scope.launch {
            try {
                val ocr = DocumentOcrHelper.recognizeFromFile(context, file)
                ImeEventBus.emit(
                    ImeBridgeEvent.ScannedTextReady(
                        fullText = ocr.fullText,
                        blocks = ocr.blocks,
                        pageCount = 1,
                        source = "Screen Capture",
                    )
                )
                captureStatus = if (ocr.blocks.isNotEmpty()) {
                    "Extracted ${ocr.blocks.size} text block(s)"
                } else {
                    "No text detected on screen"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                scanError = e.localizedMessage ?: "Screen OCR failed."
                captureStatus = null
            } finally {
                isProcessingCapture = false
            }
        }
    }

    fun solveMathCapture(filePath: String) {
        if (!onlineAiEnabled) {
            scanError = "Online AI is off. Enable Online AI in Settings to solve math from screenshots."
            return
        }
        isProcessingCapture = true
        scanError = null
        captureStatus = "Solving math…"
        ImeEventBus.updateMiniWindow {
            it.copy(
                activeTool = MiniWindowTool.MATH,
                isBusy = true,
                statusMessage = "Solving captured math…",
                errorMessage = null,
            )
        }
        scope.launch {
            val bmp = decodeSampledBitmap(filePath, maxSide = 1280)
            if (bmp == null) {
                scanError = "Could not decode captured screenshot."
                captureStatus = null
                isProcessingCapture = false
                return@launch
            }
            try {
                val res = aiRepository.solveHandwrittenMath(bmp)
                ImeEventBus.updateMiniWindow {
                    it.copy(
                        activeTool = MiniWindowTool.MATH,
                        isBusy = false,
                        mathEquation = res.recognizedEquation,
                        mathAnswer = res.finalAnswer,
                        mathSteps = res.steps,
                        statusMessage = "Solved",
                    )
                }
                cleanedPreview = "${res.recognizedEquation}  →  ${res.finalAnswer}"
                captureStatus = "Math solved: ${res.finalAnswer}"
                if (canSaveHistory) {
                    historyRepository.save(
                        type = HistoryType.MATH_SOLVE,
                        title = res.recognizedEquation,
                        content = cleanedPreview,
                        secondaryText = res.steps.joinToString("\n"),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                scanError = e.localizedMessage ?: "Failed solving screenshot math."
                captureStatus = null
                ImeEventBus.updateMiniWindow {
                    it.copy(isBusy = false, errorMessage = scanError)
                }
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
                isProcessingCapture = false
            }
        }
    }

    fun saveCaptureToVault(filePath: String) {
        val file = File(filePath)
        if (!file.exists()) return
        isProcessingCapture = true
        scanError = null
        scope.launch {
            try {
                val res = clipboardVault.importLocalFile(
                    sourceFile = file,
                    displayName = "screen_${System.currentTimeMillis()}.jpg",
                    mimeType = "image/jpeg",
                    itemType = ClipboardItemType.IMAGE,
                    totalLimitMb = totalVaultLimitMb,
                )
                res.onSuccess {
                    captureStatus = "Saved screenshot to offline Vault"
                }.onFailure { err ->
                    scanError = err.localizedMessage ?: "Failed saving screenshot"
                }
            } finally {
                isProcessingCapture = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accent)
                    .clickable { controller.requestSmartScan(ScanMode.OCR) }
                    .padding(horizontal = 8.dp)
                    .testTag("ime_scan_doc_button"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        Icons.Filled.DocumentScanner,
                        contentDescription = "Scan Document",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Scan Doc",
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accentMath.copy(alpha = 0.2f))
                    .border(1.dp, palette.accentMath.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .clickable { controller.requestCaptureScreen() }
                    .padding(horizontal = 8.dp)
                    .testTag("ime_capture_screen_button"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        Icons.Filled.Screenshot,
                        contentDescription = "Capture Screen",
                        tint = palette.accentMath,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Capture",
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accentMath,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(0.85f)
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.keySpecial)
                    .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                    .clickable { controller.requestPickPhotoForOcr() }
                    .padding(horizontal = 8.dp)
                    .testTag("ime_pick_photo_button"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        Icons.Filled.PhotoLibrary,
                        contentDescription = "Pick Photo",
                        tint = palette.keyText,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Photo",
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.keyText,
                    )
                }
            }
        }

        // Smart Scan Modes Quick Strip (OCR, Handwriting, QR/Barcode, PDF, Image)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScanMode.entries.forEach { mode ->
                val icon = when (mode) {
                    ScanMode.OCR -> Icons.Filled.DocumentScanner
                    ScanMode.HANDWRITING -> Icons.Filled.Draw
                    ScanMode.BARCODE -> Icons.Filled.QrCodeScanner
                    ScanMode.PDF -> Icons.Filled.PictureAsPdf
                    ScanMode.IMAGE -> Icons.Filled.Image
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.keySpecial)
                        .border(0.75.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .clickable { controller.requestSmartScan(mode) }
                        .padding(horizontal = 10.dp)
                        .testTag("ime_scan_mode_${mode.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = mode.label,
                        tint = palette.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = mode.shortLabel,
                        fontFamily = DisplayFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.keyText,
                    )
                }
            }
        }

        // Latest Screen Capture Action Strip
        latestCapture?.let { cap ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.canvasBg)
                    .border(
                        1.dp,
                        if (cap.isLikelySecureBlank) MaterialTheme.colorScheme.error else palette.accent.copy(alpha = 0.55f),
                        RoundedCornerShape(12.dp),
                    )
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AsyncImage(
                        model = File(cap.filePath),
                        contentDescription = "Latest screen capture",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(0.75.dp, palette.border, RoundedCornerShape(8.dp)),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (cap.isLikelySecureBlank) {
                                Icon(
                                    Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                            Text(
                                text = if (cap.isLikelySecureBlank) {
                                    "Protected screen (FLAG_SECURE)"
                                } else {
                                    "Screen · ${cap.width}×${cap.height}"
                                },
                                fontFamily = DisplayFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (cap.isLikelySecureBlank) MaterialTheme.colorScheme.error else palette.keyText,
                            )
                        }
                        Text(
                            text = captureStatus ?: if (cap.isLikelySecureBlank) {
                                "This app blocks screen capture."
                            } else {
                                "Choose OCR, Math AI, or Vault"
                            },
                            fontFamily = MonoFontFamily,
                            fontSize = 9.sp,
                            color = palette.keySubText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (isProcessingCapture) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = palette.accent,
                        )
                    }
                    IconButton(onClick = {
                        ImeEventBus.clearLatestCapture()
                        captureStatus = null
                    }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Discard capture",
                            tint = palette.keySubText,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                if (!cap.isLikelySecureBlank) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CaptureActionChip("OCR", Icons.Filled.DocumentScanner, !isProcessingCapture) {
                            ocrCapture(cap.filePath)
                        }
                        CaptureActionChip("Solve Math", Icons.Filled.Functions, !isProcessingCapture) {
                            solveMathCapture(cap.filePath)
                        }
                        CaptureActionChip("Save Vault", Icons.Filled.SaveAlt, !isProcessingCapture) {
                            saveCaptureToVault(cap.filePath)
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = scanError != null) {
            Text(
                text = scanError.orEmpty(),
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (scannedFullText.isBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 110.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.canvasBg)
                    .border(1.dp, palette.border.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Auto edge detection & autofocus capture. Scan OCR, handwriting, QR/barcodes, multi-page PDFs, or images right into any app.",
                    fontFamily = DisplayFontFamily,
                    fontSize = 12.sp,
                    color = palette.keySubText,
                )
            }
        } else {
            // Optional Online AI Cleanup Action Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!onlineAiEnabled) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.keySpecial)
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                            .clickable { controller.openSettingsApp() }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Filled.CloudOff, contentDescription = null, tint = palette.keySubText, modifier = Modifier.size(14.dp))
                        Text("Offline OCR · AI Optional", fontFamily = MonoFontFamily, fontSize = 10.sp, color = palette.keySubText)
                    }
                } else {
                    DocCleanupMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.accent.copy(alpha = 0.14f))
                                .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .clickable(enabled = !isCleaning) { runCleanup(mode) }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = mode.label,
                                fontFamily = DisplayFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accent,
                            )
                        }
                    }
                }
                if (isCleaning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = palette.accent,
                    )
                }
            }

            if (cleanedPreview.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.accent.copy(alpha = 0.14f))
                        .border(1.dp, palette.accent, RoundedCornerShape(12.dp))
                        .clickable { controller.commitText(cleanedPreview) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = cleanedPreview,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = palette.keyText,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Insert",
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.accent,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 118.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                items(scannedBlocks.ifEmpty { listOf(scannedFullText) }) { block ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.keySpecial)
                            .border(0.75.dp, palette.border.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .clickable { controller.commitText("$block ") }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = block,
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = palette.keyText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.Filled.ContentPaste,
                            contentDescription = "Insert block",
                            tint = palette.accent,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ClipsHistoryPanel(
    controller: InputController,
    clipboardVault: ClipboardVaultRepository,
    historyRepository: HistoryRepository,
    showDownloaderAction: Boolean = true,
    showNoteAction: Boolean = true,
    autoSaveDownloadsToFolders: Boolean = false,
    totalVaultLimitMb: Int = 250,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = LocalKeyboardPalette.current
    val scope = rememberCoroutineScope()
    val clipItems by clipboardVault.recentItems.collectAsState(initial = emptyList())
    val historyEntries by historyRepository.recentEntries.collectAsState(initial = emptyList())
    val downloader = remember(context, clipboardVault) { DirectMediaDownloader(context, clipboardVault) }
    val downloadState by downloader.state.collectAsState()
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    var filterType by remember { mutableStateOf<ClipboardItemType?>(null) }
    var pasteNotice by remember { mutableStateOf<String?>(null) }

    val filteredClips = remember(clipItems, filterType) {
        if (filterType == null) clipItems else clipItems.filter { it.itemType == filterType?.name }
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Quick Capture Bar: Add Image, Add Any File, Download Link, Grab System Clipboard
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ClipToolbarButton(
                label = "+ Image",
                icon = Icons.Filled.AddPhotoAlternate,
                highlight = true,
                onClick = { controller.requestAddClipboardImage() },
                testTag = "clip_add_image_btn",
            )
            ClipToolbarButton(
                label = "+ File",
                icon = Icons.Filled.AttachFile,
                highlight = true,
                onClick = { controller.requestAddClipboardFile() },
                testTag = "clip_add_file_btn",
            )
            if (showDownloaderAction) {
                val isDownloading = downloadState is MediaDownloadState.Downloading
                ClipToolbarButton(
                    label = if (isDownloading) "Cancel" else "Get Link",
                    icon = if (isDownloading) Icons.Filled.Close else Icons.Filled.Link,
                    highlight = true,
                    onClick = {
                        if (isDownloading) downloadJob?.cancel() else downloadFromSystemClipboard()
                    },
                    testTag = "clip_download_link_btn",
                )
            }
            ClipToolbarButton(
                label = "Save Clip",
                icon = Icons.Filled.ContentPaste,
                highlight = false,
                onClick = {
                    when (val result = clipboardVault.captureFromSystemClipboardDetailed()) {
                        is ClipboardReadResult.Text -> {
                            scope.launch { clipboardVault.saveText(result.value) }
                            pasteNotice = "Saved text from system clipboard"
                        }
                        ClipboardReadResult.SensitiveBlocked -> {
                            pasteNotice = "Skipped sensitive clipboard content (password/OTP)"
                        }
                        ClipboardReadResult.Empty -> {
                            pasteNotice = "System clipboard text is empty"
                        }
                    }
                },
                testTag = "clip_capture_system_btn",
            )
            Spacer(modifier = Modifier.width(4.dp))
            ClipFilterPill("All", filterType == null) { filterType = null }
            ClipFilterPill("Text", filterType == ClipboardItemType.TEXT) { filterType = ClipboardItemType.TEXT }
            ClipFilterPill("Img", filterType == ClipboardItemType.IMAGE) { filterType = ClipboardItemType.IMAGE }
            ClipFilterPill("Vid", filterType == ClipboardItemType.VIDEO) { filterType = ClipboardItemType.VIDEO }
            ClipFilterPill("File", filterType == ClipboardItemType.FILE) { filterType = ClipboardItemType.FILE }
        }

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

        AnimatedVisibility(visible = pasteNotice != null) {
            Text(
                text = pasteNotice.orEmpty(),
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = palette.accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { pasteNotice = null }
                    .padding(horizontal = 4.dp),
            )
        }

        if (filteredClips.isEmpty() && historyEntries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 136.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.canvasBg)
                    .border(1.dp, palette.border.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Save text, images, or any file offline with + Image / + File. Tap any clip to paste into apps.",
                    fontFamily = DisplayFontFamily,
                    fontSize = 12.sp,
                    color = palette.keySubText,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 172.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                items(filteredClips, key = { "clip_${it.id}" }) { item ->
                    val type = ClipboardItemType.entries.find { it.name == item.itemType } ?: ClipboardItemType.TEXT
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.keySpecial)
                            .border(
                                width = if (item.isPinned) 1.dp else 0.75.dp,
                                color = if (item.isPinned) palette.accentMath else palette.border.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable {
                                val ok = controller.commitRichContent(item)
                                pasteNotice = if (ok) "Pasted ${item.title}" else "Copied ${item.title} to clipboard"
                            }
                            .padding(start = 8.dp, top = 4.dp, bottom = 4.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (type == ClipboardItemType.IMAGE && item.localPath.isNotBlank()) {
                            AsyncImage(
                                model = File(item.localPath),
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(0.75.dp, palette.border, RoundedCornerShape(8.dp)),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.canvasBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = when (type) {
                                        ClipboardItemType.IMAGE -> Icons.Filled.Image
                                        ClipboardItemType.VIDEO -> Icons.Filled.Videocam
                                        ClipboardItemType.FILE -> Icons.Filled.Description
                                        ClipboardItemType.TEXT -> Icons.Filled.ContentPaste
                                    },
                                    contentDescription = type.label,
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp),
                        ) {
                            Text(
                                text = item.title,
                                fontFamily = DisplayFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.keyText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (type == ClipboardItemType.TEXT) {
                                    item.textContent
                                } else {
                                    "${type.label} · ${formatFileSize(item.sizeBytes)} · ${item.mimeType.substringAfter('/')}"
                                },
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = palette.keySubText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (type == ClipboardItemType.TEXT && showNoteAction) {
                            IconButton(
                                onClick = {
                                    NoteAppExporter.openShareSheet(context, item.title, item.textContent)
                                },
                            ) {
                                Icon(
                                    Icons.Filled.NoteAlt,
                                    contentDescription = "Save to note app",
                                    tint = palette.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        IconButton(onClick = { scope.launch { clipboardVault.togglePin(item) } }) {
                            Icon(
                                imageVector = if (item.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (item.isPinned) "Unpin clip" else "Pin clip",
                                tint = if (item.isPinned) palette.accentMath else palette.keySubText,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        IconButton(onClick = { scope.launch { clipboardVault.delete(item) } }) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "Delete clip",
                                tint = palette.keySubText,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                if (filterType == null) {
                    items(historyEntries.take(6), key = { "hist_${it.id}" }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.canvasBg)
                                .border(0.75.dp, palette.border.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .clickable { controller.commitText(entry.content) }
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
private fun ClipToolbarButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlight: Boolean,
    onClick: () -> Unit,
    testTag: String,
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
            modifier = Modifier.size(16.dp),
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
private fun ClipFilterPill(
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

@Composable
private fun CaptureActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.accent.copy(alpha = 0.16f))
            .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = label, tint = palette.accent, modifier = Modifier.size(14.dp))
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.accent,
        )
    }
}
