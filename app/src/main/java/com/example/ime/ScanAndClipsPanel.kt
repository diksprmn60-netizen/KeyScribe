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
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Translate
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.ai.DocCleanupMode
import com.example.ai.DocumentOcrHelper
import com.example.ai.KeyScribeAiRepository
import com.example.ai.OcrScriptPack
import com.example.ai.OfflineOcrModelManager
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
import kotlinx.coroutines.delay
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
    selectedOcrScript: String = OcrScriptPack.LATIN.name,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = LocalKeyboardPalette.current
    val scope = rememberCoroutineScope()
    val scannedFullText by ImeEventBus.lastScannedFullText.collectAsState()
    val scannedBlocks by ImeEventBus.lastScannedBlocks.collectAsState()
    val lastScanPageCount by ImeEventBus.lastScanPageCount.collectAsState()
    val lastScanSource by ImeEventBus.lastScanSource.collectAsState()
    val isScanProcessing by ImeEventBus.isScanProcessing.collectAsState()
    val scanStatusMessage by ImeEventBus.scanStatusMessage.collectAsState()
    val latestCapture by ImeEventBus.latestCapture.collectAsState()
    val scriptStates by OfflineOcrModelManager.scriptStates.collectAsState()

    val readyScripts = remember(scriptStates) {
        OcrScriptPack.entries.filter { OfflineOcrModelManager.isScriptReadyLocally(it) }
    }
    val activeScriptPack = remember(selectedOcrScript) {
        OcrScriptPack.fromName(selectedOcrScript)
    }

    var isCleaning by remember { mutableStateOf(false) }
    var isProcessingCapture by remember { mutableStateOf(false) }
    var cleanedPreview by remember { mutableStateOf("") }
    var captureStatus by remember { mutableStateOf<String?>(null) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var showCopiedAllHint by remember { mutableStateOf(false) }

    LaunchedEffect(showCopiedAllHint) {
        if (showCopiedAllHint) {
            delay(1800)
            showCopiedAllHint = false
        }
    }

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
                    .weight(1.1f)
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accent)
                    .clickable {
                        scanError = null
                        controller.requestMlKitDocScan(activeScriptPack.name)
                    }
                    .padding(horizontal = 8.dp)
                    .testTag("ime_mlkit_doc_scan_button"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        Icons.Filled.DocumentScanner,
                        contentDescription = stringResource(R.string.scan_action_doc_scan),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.scan_action_doc_scan),
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(0.95f)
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
                        contentDescription = stringResource(R.string.scan_action_capture),
                        tint = palette.accentMath,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.scan_action_capture),
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accentMath,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(0.8f)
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
                        contentDescription = stringResource(R.string.scan_action_photo),
                        tint = palette.keyText,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.scan_action_photo),
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.keyText,
                    )
                }
            }
        }

        // OCR Script selector + Pro Smart Scan Modes Quick Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.accent.copy(alpha = 0.14f))
                    .border(1.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .clickable {
                        if (readyScripts.size > 1) {
                            val idx = readyScripts.indexOf(activeScriptPack).coerceAtLeast(0)
                            val next = readyScripts[(idx + 1) % readyScripts.size]
                            controller.onSelectOcrScript(next.name)
                        } else {
                            controller.openSettingsApp()
                        }
                    }
                    .padding(horizontal = 10.dp)
                    .testTag("ime_ocr_script_chip"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Translate,
                    contentDescription = stringResource(R.string.scan_script_cd),
                    tint = palette.accent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = activeScriptPack.shortChipLabel(),
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent,
                )
            }

            Text(
                text = stringResource(R.string.scan_pro_label),
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = palette.keySubText,
                modifier = Modifier.padding(horizontal = 2.dp),
            )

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

        AnimatedVisibility(visible = isScanProcessing) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.accent.copy(alpha = 0.12f))
                    .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("ime_scan_processing_card"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = palette.accent,
                )
                Text(
                    text = scanStatusMessage.ifBlank { stringResource(R.string.scan_processing_default) },
                    fontFamily = DisplayFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.keyText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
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

        AnimatedVisibility(visible = showCopiedAllHint) {
            Text(
                text = stringResource(R.string.scan_copied_all_toast),
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = palette.accent,
            )
        }

        if (scannedFullText.isBlank()) {
            if (!isScanProcessing) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.canvasBg)
                        .border(1.dp, palette.border.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.scan_empty_hint),
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        color = palette.keySubText,
                    )
                }
            }
        } else {
            val effectiveBlocks = scannedBlocks.ifEmpty { listOf(scannedFullText) }
            val pageSummaryCount = lastScanPageCount.coerceAtLeast(1)
            val sourceLabel = lastScanSource.ifBlank { "Document Scan" }

            // Summary header + fast Insert All / Copy All / Clear actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.canvasBg)
                    .border(1.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$sourceLabel · $pageSummaryCount pg · ${effectiveBlocks.size} blk",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.keyText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.accent)
                        .clickable { controller.commitText(scannedFullText) }
                        .padding(horizontal = 10.dp)
                        .testTag("ime_scan_insert_all_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentPaste,
                        contentDescription = stringResource(R.string.scan_action_insert_all),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.scan_action_insert_all),
                        fontFamily = DisplayFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }

                IconButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("KeyScribe Scan", scannedFullText))
                        showCopiedAllHint = true
                    },
                    modifier = Modifier.testTag("ime_scan_copy_all_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = stringResource(R.string.scan_action_copy_all),
                        tint = palette.keyText,
                        modifier = Modifier.size(17.dp),
                    )
                }

                IconButton(
                    onClick = {
                        ImeEventBus.clearLastScan()
                        cleanedPreview = ""
                        scanError = null
                        captureStatus = null
                        showCopiedAllHint = false
                    },
                    modifier = Modifier.testTag("ime_scan_clear_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.scan_action_clear),
                        tint = palette.keySubText,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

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

private fun OcrScriptPack.shortChipLabel(): String = when (this) {
    OcrScriptPack.LATIN -> "Latin"
    OcrScriptPack.CHINESE -> "ZH"
    OcrScriptPack.JAPANESE -> "JA"
    OcrScriptPack.KOREAN -> "KO"
    OcrScriptPack.DEVANAGARI -> "HI"
}
