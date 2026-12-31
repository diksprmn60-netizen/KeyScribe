package com.example.scanner

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.R
import com.example.ai.DocumentOcrHelper
import com.example.ai.OcrScript
import com.example.ai.KeyScribeAiRepository
import com.example.ai.decodeSampledBitmap
import com.example.data.ClipboardItemType
import com.example.data.ClipboardVaultRepository
import com.example.data.HistoryRepository
import com.example.data.HistoryType
import com.example.data.ImeBridgeEvent
import com.example.data.ImeEventBus
import com.example.data.KeyScribeDatabase
import com.example.data.KeyboardSettings
import com.example.data.SettingsRepository
import com.example.ime.TrampolineActivity
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.KeyScribeTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

private enum class ScannerScreenState {
    CAMERA,
    REVIEW,
    EDIT_CROP,
}

/**
 * Full-featured smart document scanner supporting:
 * - Real-time edge detection, continuous autofocus, stability lock & auto-capture
 * - Modes: OCR, Handwriting (offline OCR + optional Gemini Vision), QR/Barcode, PDF, Image
 * - Multi-page review: Retake, Add Page, Edit (4-corner perspective crop, rotate, filters), Reorder, Delete
 * - Zero broad storage permission exports via SAF CreateDocument, offline Vault & FileProvider share
 */
class SmartScannerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialMode = intent?.getStringExtra(EXTRA_INITIAL_MODE)
            ?.let { name -> ScanMode.entries.find { it.name == name } }
            ?: ScanMode.OCR

        setContent {
            KeyScribeTheme(darkTheme = true) {
                SmartScannerHost(
                    initialMode = initialMode,
                    onExit = { finish() },
                )
            }
        }
    }

    companion object {
        const val EXTRA_INITIAL_MODE = "extra_initial_scan_mode"

        fun start(context: Context, mode: ScanMode = ScanMode.OCR) {
            val intent = Intent(context, SmartScannerActivity::class.java).apply {
                putExtra(EXTRA_INITIAL_MODE, mode.name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}

@Composable
private fun SmartScannerHost(
    initialMode: ScanMode,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { KeyScribeDatabase.getInstance(context) }
    val settingsRepo = remember { SettingsRepository(context) }
    val settings by settingsRepo.settingsFlow.collectAsState(initial = KeyboardSettings())
    val clipboardVault = remember { ClipboardVaultRepository(context, db.clipboardDao()) }
    val historyRepo = remember { HistoryRepository(db.historyDao()) }
    val aiRepo = remember { KeyScribeAiRepository() }

    var activeMode by remember { mutableStateOf(initialMode) }
    var screenState by remember { mutableStateOf(ScannerScreenState.CAMERA) }
    val pages = remember { mutableStateListOf<ScannedPage>() }
    var selectedPageIndex by remember { mutableIntStateOf(0) }
    var retakeTargetIndex by remember { mutableStateOf<Int?>(null) }

    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var pendingSafSourceFile by remember { mutableStateOf<File?>(null) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        val src = pendingSafSourceFile
        pendingSafSourceFile = null
        if (uri != null && src != null && src.exists()) {
            scope.launch {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        src.inputStream().use { input -> input.copyTo(out) }
                    }
                }.onSuccess {
                    statusMessage = "PDF saved to your chosen folder & Vault"
                }.onFailure { err ->
                    statusMessage = "Save failed: ${err.localizedMessage}"
                }
            }
        }
    }

    val saveImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/jpeg")
    ) { uri: Uri? ->
        val src = pendingSafSourceFile
        pendingSafSourceFile = null
        if (uri != null && src != null && src.exists()) {
            scope.launch {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        src.inputStream().use { input -> input.copyTo(out) }
                    }
                }.onSuccess {
                    statusMessage = "Image saved to your chosen folder & Vault"
                }.onFailure { err ->
                    statusMessage = "Save failed: ${err.localizedMessage}"
                }
            }
        }
    }

    fun ingestRawFile(rawFile: File, detectedQuad: ScanQuad?) {
        val quadToUse = detectedQuad ?: ScanQuad.DEFAULT
        isBusy = true
        statusMessage = "Optimizing edges & contrast…"
        scope.launch {
            val outName = "page_${System.currentTimeMillis()}.jpg"
            val processed = ScanImageProcessor.processPageToFile(
                context = context,
                rawFile = rawFile,
                quad = quadToUse,
                rotationDegrees = 0,
                filter = if (activeMode == ScanMode.IMAGE) ScanFilter.ORIGINAL else ScanFilter.ENHANCED,
                outputName = outName,
            )
            if (processed != null) {
                val newPage = ScannedPage(
                    rawPath = rawFile.absolutePath,
                    processedPath = processed.absolutePath,
                    quad = quadToUse,
                    filter = if (activeMode == ScanMode.IMAGE) ScanFilter.ORIGINAL else ScanFilter.ENHANCED,
                )
                val target = retakeTargetIndex
                if (target != null && target in pages.indices) {
                    pages[target] = newPage
                    selectedPageIndex = target
                    retakeTargetIndex = null
                } else {
                    pages.add(newPage)
                    selectedPageIndex = pages.lastIndex
                }
                screenState = ScannerScreenState.REVIEW
                statusMessage = null
            } else {
                statusMessage = "Could not process captured photo."
            }
            isBusy = false
        }
    }

    val galleryImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val rawFile = File(context.cacheDir, "scan_import_${System.currentTimeMillis()}.jpg")
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(rawFile).use { out -> input.copyTo(out) }
                    }
                }.onSuccess {
                    if (activeMode == ScanMode.BARCODE) {
                        val codes = BarcodeScannerHelper.scanFile(context, rawFile)
                        val first = codes.firstOrNull()
                        if (first != null) {
                            ImeEventBus.emit(
                                ImeBridgeEvent.ScannedTextReady(
                                    fullText = first.rawValue,
                                    blocks = codes.map { "${it.formatLabel}: ${it.displayValue}" },
                                    pageCount = 1,
                                    source = "Barcode / QR",
                                )
                            )
                            onExit()
                        } else {
                            statusMessage = "No QR code or barcode found in selected photo."
                        }
                    } else {
                        ingestRawFile(rawFile, null)
                    }
                }
            }
        }
    }

    BackHandler {
        when (screenState) {
            ScannerScreenState.EDIT_CROP -> screenState = ScannerScreenState.REVIEW
            ScannerScreenState.REVIEW -> {
                screenState = ScannerScreenState.CAMERA
                retakeTargetIndex = null
            }
            ScannerScreenState.CAMERA -> onExit()
        }
    }

    fun shareFile(file: File, mimeType: String) {
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull() ?: return
        val share = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(share, "Share scanned file"))
        }
    }

    fun runOcrAllPages(useHandwritingAi: Boolean) {
        if (pages.isEmpty()) return
        isBusy = true
        statusMessage = if (useHandwritingAi && settings.onlineAiEnabled) {
            "Transcribing handwriting with Gemini…"
        } else {
            "Reading text offline with ML Kit…"
        }
        scope.launch {
            try {
                val pageTexts = mutableListOf<String>()
                val allBlocks = mutableListOf<String>()
                var ocrModelError: String? = null
                pages.forEach { p ->
                    val file = File(p.processedPath)
                    if (useHandwritingAi && settings.onlineAiEnabled) {
                        val bmp = decodeSampledBitmap(file.absolutePath, maxSide = 1400)
                        if (bmp != null) {
                            try {
                                val transcribed = aiRepo.transcribeHandwritingImage(bmp)
                                if (transcribed.isNotBlank()) {
                                    pageTexts.add(transcribed)
                                    allBlocks.addAll(transcribed.lines().filter { it.isNotBlank() })
                                }
                            } finally {
                                if (!bmp.isRecycled) bmp.recycle()
                            }
                        }
                    } else {
                        val ocr = DocumentOcrHelper.recognizeFromFile(context, file, OcrScript.fromStorageTag(settings.ocrScriptTag))
                        if (ocr.fullText.isNotBlank()) pageTexts.add(ocr.fullText)
                        if (ocr.errorMessage != null) ocrModelError = ocr.errorMessage
                        allBlocks.addAll(ocr.blocks)
                    }
                }
                val combined = pageTexts.joinToString("\n\n")
                val sourceLabel = if (useHandwritingAi) {
                    if (settings.onlineAiEnabled) "Handwriting AI Scan" else "Handwriting OCR (Offline)"
                } else {
                    "Smart OCR Scan"
                }
                if (combined.isNotBlank()) {
                    ImeEventBus.emit(
                        ImeBridgeEvent.ScannedTextReady(
                            fullText = combined,
                            blocks = allBlocks.ifEmpty { listOf(combined) },
                            pageCount = pages.size,
                            source = sourceLabel,
                        )
                    )
                    if (!settings.incognitoMode) {
                        historyRepo.save(
                            type = if (useHandwritingAi) HistoryType.HANDWRITING else HistoryType.SCAN_OCR,
                            title = "$sourceLabel (${pages.size}p)",
                            content = combined,
                        )
                    }
                    onExit()
                } else {
                    statusMessage = ocrModelError ?: "No readable text detected. Try Enhanced or B&W Doc filter."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                statusMessage = e.localizedMessage ?: "Text recognition failed."
            } finally {
                isBusy = false
            }
        }
    }

    fun exportMultiPagePdf() {
        if (pages.isEmpty()) return
        isBusy = true
        statusMessage = "Building ${pages.size}-page PDF…"
        scope.launch {
            val pdfName = "keyscribe_scan_${System.currentTimeMillis()}.pdf"
            val pdfFile = ScanImageProcessor.exportPagesToPdf(context, pages.toList(), pdfName)
            if (pdfFile != null) {
                clipboardVault.importLocalFile(
                    sourceFile = pdfFile,
                    displayName = pdfName,
                    mimeType = "application/pdf",
                    itemType = ClipboardItemType.FILE,
                    totalLimitMb = settings.totalVaultLimitMb,
                ).onSuccess { item ->
                    ImeEventBus.emit(ImeBridgeEvent.ClipboardItemImported(item))
                }
                pendingSafSourceFile = pdfFile
                savePdfLauncher.launch(pdfName)
                statusMessage = "Saved PDF to offline Vault — choose folder to export"
            } else {
                statusMessage = "Failed creating PDF."
            }
            isBusy = false
        }
    }

    fun saveCurrentPageAsImage() {
        val page = pages.getOrNull(selectedPageIndex) ?: return
        val file = File(page.processedPath)
        if (!file.exists()) return
        isBusy = true
        statusMessage = "Saving image…"
        scope.launch {
            val fileName = "keyscribe_page_${System.currentTimeMillis()}.jpg"
            clipboardVault.importLocalFile(
                sourceFile = file,
                displayName = fileName,
                mimeType = "image/jpeg",
                itemType = ClipboardItemType.IMAGE,
                totalLimitMb = settings.totalVaultLimitMb,
            ).onSuccess { item ->
                ImeEventBus.emit(ImeBridgeEvent.ClipboardItemImported(item))
            }
            pendingSafSourceFile = file
            saveImageLauncher.launch(fileName)
            statusMessage = "Saved image to offline Vault — choose folder to export"
            isBusy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        if (!hasCameraPermission && screenState == ScannerScreenState.CAMERA) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF070C17))
                    .padding(28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    Icons.Filled.CameraAlt,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(56.dp),
                )
                Spacer(modifier = Modifier.size(16.dp))
                Text(
                    text = stringResource(R.string.scanner_camera_permission_title),
                    fontFamily = DisplayFontFamily,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.scanner_camera_permission_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFCBD5E1),
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.size(24.dp))
                Button(
                    onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Allow Camera")
                }
                Spacer(modifier = Modifier.size(10.dp))
                OutlinedButton(
                    onClick = {
                        galleryImportLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import Photo Instead", color = Color.White)
                }
            }
        } else {
            when (screenState) {
                ScannerScreenState.CAMERA -> SmartCameraPane(
                    activeMode = activeMode,
                    onModeChange = { activeMode = it },
                    pageCount = pages.size,
                    lastPageThumbPath = pages.lastOrNull()?.processedPath,
                    onCapturedRawFile = { file, quad -> ingestRawFile(file, quad) },
                    onBarcodeInsert = { code ->
                        ImeEventBus.emit(
                            ImeBridgeEvent.ScannedTextReady(
                                fullText = code.rawValue,
                                blocks = listOf(code.rawValue, "${code.formatLabel} · ${code.typeLabel}"),
                                pageCount = 1,
                                source = code.formatLabel,
                            )
                        )
                        scope.launch {
                            if (!settings.incognitoMode) {
                                historyRepo.save(
                                    type = HistoryType.SCAN_OCR,
                                    title = "${code.formatLabel} (${code.typeLabel})",
                                    content = code.rawValue,
                                )
                            }
                        }
                        onExit()
                    },
                    onOpenReview = { screenState = ScannerScreenState.REVIEW },
                    onImportGallery = {
                        galleryImportLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onFallbackMlKitScanner = {
                        TrampolineActivity.start(context, TrampolineActivity.ACTION_SCAN_DOCUMENT)
                        onExit()
                    },
                    onClose = onExit,
                )

                ScannerScreenState.REVIEW -> PageReviewPane(
                    pages = pages,
                    selectedIndex = selectedPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0)),
                    activeMode = activeMode,
                    isBusy = isBusy,
                    statusMessage = statusMessage,
                    onSelectPage = { selectedPageIndex = it },
                    onRetakeCurrent = {
                        retakeTargetIndex = selectedPageIndex
                        screenState = ScannerScreenState.CAMERA
                    },
                    onAddPage = {
                        retakeTargetIndex = null
                        screenState = ScannerScreenState.CAMERA
                    },
                    onEditCurrent = { screenState = ScannerScreenState.EDIT_CROP },
                    onRotateCurrent = {
                        val page = pages.getOrNull(selectedPageIndex) ?: return@PageReviewPane
                        isBusy = true
                        statusMessage = "Rotating…"
                        scope.launch {
                            val nextRot = (page.rotationDegrees + 90) % 360
                            val updated = ScanImageProcessor.processPageToFile(
                                context = context,
                                rawFile = File(page.rawPath),
                                quad = page.quad,
                                rotationDegrees = nextRot,
                                filter = page.filter,
                                outputName = "page_${System.currentTimeMillis()}.jpg",
                            )
                            if (updated != null) {
                                pages[selectedPageIndex] = page.copy(
                                    processedPath = updated.absolutePath,
                                    rotationDegrees = nextRot,
                                )
                            }
                            statusMessage = null
                            isBusy = false
                        }
                    },
                    onDeleteCurrent = {
                        if (pages.isNotEmpty() && selectedPageIndex in pages.indices) {
                            pages.removeAt(selectedPageIndex)
                            if (pages.isEmpty()) {
                                screenState = ScannerScreenState.CAMERA
                            } else {
                                selectedPageIndex = selectedPageIndex.coerceAtMost(pages.lastIndex)
                            }
                        }
                    },
                    onMovePage = { from, to ->
                        if (from in pages.indices && to in pages.indices) {
                            val item = pages.removeAt(from)
                            pages.add(to, item)
                            selectedPageIndex = to
                        }
                    },
                    onRunOcr = { runOcrAllPages(useHandwritingAi = false) },
                    onRunHandwriting = { runOcrAllPages(useHandwritingAi = true) },
                    onExportPdf = { exportMultiPagePdf() },
                    onSaveImage = { saveCurrentPageAsImage() },
                    onShareCurrent = {
                        pages.getOrNull(selectedPageIndex)?.let { p ->
                            shareFile(File(p.processedPath), "image/jpeg")
                        }
                    },
                    onClose = onExit,
                )

                ScannerScreenState.EDIT_CROP -> {
                    val page = pages.getOrNull(selectedPageIndex)
                    if (page == null) {
                        screenState = ScannerScreenState.CAMERA
                    } else {
                        CropAndFilterEditorPane(
                            page = page,
                            isApplying = isBusy,
                            onCancel = { screenState = ScannerScreenState.REVIEW },
                            onApply = { newQuad, newFilter, newRot ->
                                isBusy = true
                                statusMessage = "Applying crop & filter…"
                                scope.launch {
                                    val updated = ScanImageProcessor.processPageToFile(
                                        context = context,
                                        rawFile = File(page.rawPath),
                                        quad = newQuad,
                                        rotationDegrees = newRot,
                                        filter = newFilter,
                                        outputName = "page_${System.currentTimeMillis()}.jpg",
                                    )
                                    if (updated != null) {
                                        pages[selectedPageIndex] = page.copy(
                                            processedPath = updated.absolutePath,
                                            quad = newQuad,
                                            filter = newFilter,
                                            rotationDegrees = newRot,
                                        )
                                    }
                                    statusMessage = null
                                    isBusy = false
                                    screenState = ScannerScreenState.REVIEW
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
