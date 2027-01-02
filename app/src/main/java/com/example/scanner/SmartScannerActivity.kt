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
import androidx.compose.runtime.LaunchedEffect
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
import com.example.ai.KeyScribeAiRepository
import com.example.ai.OcrScriptPack
import com.example.ai.UserApiKeyStore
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
    MAGIC_ERASER,
    MARKUP_SIGN,
}

/**
 * Full offline-first Pro Scanner-to-PDF Studio:
 * - Real-time edge detection, auto-focus, stability lock, rapid batch scanning
 * - 4-corner perspective crop, curved book-page de-warp, shadow removal & B&W filters
 * - Magic Eraser brush for fingers, stains & creases
 * - Markup (Pen, Highlighter, Redaction Box) & reusable Drawable Signature Stamp
 * - Built-in Latin + downloadable offline AI OCR script & handwriting packs
 * - Smart date/invoice/title filename suggestions & category tags
 * - Watermark-free Searchable PDF (with optional AES-128 password lock), DOCX, TXT, JPG
 * - Optional AES-256-GCM encrypted local scan vault + Share sheet & SAF Save As cloud routing
 */
class SmartScannerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialMode = intent?.getStringExtra(EXTRA_INITIAL_MODE)
            ?.let { name -> ScanMode.entries.find { it.name == name } }
            ?: ScanMode.OCR

        setContent {
            val settingsRepo = remember { SettingsRepository(this) }
            val settings by settingsRepo.settingsFlow.collectAsState(initial = KeyboardSettings())
            val localizedContext = com.example.data.rememberLocalizedContext(settings.appLanguage)
            androidx.compose.runtime.CompositionLocalProvider(LocalContext provides localizedContext) {
                KeyScribeTheme(darkTheme = true) {
                    SmartScannerHost(
                        initialMode = initialMode,
                        onExit = { finish() },
                    )
                }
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
    val aiRepo = remember(context) {
        UserApiKeyStore.initialize(context)
        KeyScribeAiRepository()
    }

    var activeMode by remember { mutableStateOf(initialMode) }
    var screenState by remember { mutableStateOf(ScannerScreenState.CAMERA) }
    val pages = remember { mutableStateListOf<ScannedPage>() }
    var selectedPageIndex by remember { mutableIntStateOf(0) }
    var retakeTargetIndex by remember { mutableStateOf<Int?>(null) }

    var savedSignatures by remember { mutableStateOf<List<SavedSignature>>(emptyList()) }
    var showOfflineModelsSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }

    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var pendingSafSourceFile by remember { mutableStateOf<File?>(null) }

    val activeOcrPack = remember(settings.selectedOcrScript) {
        OcrScriptPack.fromName(settings.selectedOcrScript)
    }

    LaunchedEffect(Unit) {
        savedSignatures = SignatureStore.loadAll(context)
    }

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

    val saveAnyDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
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
                    statusMessage = "Saved ${src.name} to your chosen folder or cloud drive"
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

    fun reprocessPage(
        index: Int,
        quad: ScanQuad? = null,
        filter: ScanFilter? = null,
        rotation: Int? = null,
        dewarpEnabled: Boolean? = null,
        dewarpStrength: Float? = null,
        eraserStrokes: List<MagicEraserStroke>? = null,
        markupStrokes: List<MarkupStroke>? = null,
        redactions: List<RedactionRect>? = null,
        placedSignatures: List<PlacedSignature>? = null,
        statusLabel: String = "Processing page…",
        returnToReview: Boolean = false,
        rerunOcr: Boolean = false,
    ) {
        val page = pages.getOrNull(index) ?: return
        val nextQuad = quad ?: page.quad
        val nextFilter = filter ?: page.filter
        val nextRot = rotation ?: page.rotationDegrees
        val nextDewarp = dewarpEnabled ?: page.dewarpEnabled
        val nextDewarpStr = dewarpStrength ?: page.dewarpStrength
        val nextEraser = eraserStrokes ?: page.eraserStrokes
        val nextMarkup = markupStrokes ?: page.markupStrokes
        val nextRedactions = redactions ?: page.redactions
        val nextSigs = placedSignatures ?: page.placedSignatures

        isBusy = true
        statusMessage = statusLabel
        scope.launch {
            val updated = ScanImageProcessor.processPageToFile(
                context = context,
                rawFile = File(page.rawPath),
                quad = nextQuad,
                rotationDegrees = nextRot,
                filter = nextFilter,
                outputName = "page_${System.currentTimeMillis()}.jpg",
                dewarpEnabled = nextDewarp,
                dewarpStrength = nextDewarpStr,
                eraserStrokes = nextEraser,
                markupStrokes = nextMarkup,
                redactions = nextRedactions,
                placedSignatures = nextSigs,
                savedSignatures = savedSignatures,
            )
            if (updated != null) {
                var ocrText = page.recognizedText
                var ocrLines = page.ocrLines
                var ocrScript = page.ocrScriptUsed
                if (rerunOcr) {
                    val ocr = DocumentOcrHelper.recognizeFromFile(context, updated, activeOcrPack)
                    ocrText = ocr.fullText
                    ocrLines = ocr.lines
                    ocrScript = ocr.scriptUsed
                }
                if (index in pages.indices) {
                    pages[index] = page.copy(
                        processedPath = updated.absolutePath,
                        quad = nextQuad,
                        filter = nextFilter,
                        rotationDegrees = nextRot,
                        dewarpEnabled = nextDewarp,
                        dewarpStrength = nextDewarpStr,
                        eraserStrokes = nextEraser,
                        markupStrokes = nextMarkup,
                        redactions = nextRedactions,
                        placedSignatures = nextSigs,
                        recognizedText = ocrText,
                        ocrLines = ocrLines,
                        ocrScriptUsed = ocrScript,
                        layoutAnalysis = if (rerunOcr) {
                            DocumentLayoutAnalyzer.analyzeOffline(ocrLines)
                        } else {
                            page.layoutAnalysis
                        },
                    )
                }
            }
            statusMessage = null
            isBusy = false
            if (returnToReview) screenState = ScannerScreenState.REVIEW
        }
    }

    fun ingestRawFile(rawFile: File, detectedQuad: ScanQuad?) {
        val quadToUse = detectedQuad ?: ScanQuad.DEFAULT
        isBusy = true
        statusMessage = "Removing shadows & optimizing edges…"
        scope.launch {
            val initialFilter = if (activeMode == ScanMode.IMAGE) ScanFilter.ORIGINAL else ScanFilter.ENHANCED
            val processed = ScanImageProcessor.processPageToFile(
                context = context,
                rawFile = rawFile,
                quad = quadToUse,
                rotationDegrees = 0,
                filter = initialFilter,
                outputName = "page_${System.currentTimeMillis()}.jpg",
            )
            if (processed != null) {
                val newPage = ScannedPage(
                    rawPath = rawFile.absolutePath,
                    processedPath = processed.absolutePath,
                    quad = quadToUse,
                    filter = initialFilter,
                )
                val target = retakeTargetIndex
                val insertedIdx = if (target != null && target in pages.indices) {
                    pages[target] = newPage
                    retakeTargetIndex = null
                    target
                } else {
                    pages.add(newPage)
                    pages.lastIndex
                }
                selectedPageIndex = insertedIdx
                screenState = ScannerScreenState.REVIEW
                statusMessage = "Indexing OCR offline…"

                // Background offline OCR for searchable PDF + smart filename suggestions
                scope.launch {
                    val ocr = DocumentOcrHelper.recognizeFromFile(context, processed, activeOcrPack)
                    val curIdx = pages.indexOfFirst { it.id == newPage.id }
                    if (curIdx >= 0) {
                        val offlineLayout = DocumentLayoutAnalyzer.analyzeOffline(ocr.lines)
                        pages[curIdx] = pages[curIdx].copy(
                            recognizedText = ocr.fullText,
                            ocrLines = ocr.lines,
                            ocrScriptUsed = ocr.scriptUsed,
                            layoutAnalysis = offlineLayout,
                        )
                    }
                    if (statusMessage == "Indexing OCR offline…") statusMessage = null
                }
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
            ScannerScreenState.EDIT_CROP,
            ScannerScreenState.MAGIC_ERASER,
            ScannerScreenState.MARKUP_SIGN,
            -> screenState = ScannerScreenState.REVIEW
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
            context.startActivity(Intent.createChooser(share, "Share / Upload to Cloud"))
        }
    }

    fun runOcrAllPages(useHandwritingAi: Boolean) {
        if (pages.isEmpty()) return
        isBusy = true
        statusMessage = if (useHandwritingAi && settings.onlineAiEnabled) {
            "Transcribing handwriting with Gemini…"
        } else {
            "Reading text offline (${activeOcrPack.displayName})…"
        }
        scope.launch {
            try {
                val pageTexts = mutableListOf<String>()
                val allBlocks = mutableListOf<String>()
                pages.forEachIndexed { idx, p ->
                    val file = File(p.processedPath)
                    if (useHandwritingAi && settings.onlineAiEnabled) {
                        val bmp = decodeSampledBitmap(file.absolutePath, maxSide = 1400)
                        if (bmp != null) {
                            try {
                                val transcribed = aiRepo.transcribeHandwritingImage(bmp)
                                if (transcribed.isNotBlank()) {
                                    pageTexts.add(transcribed)
                                    allBlocks.addAll(transcribed.lines().filter { it.isNotBlank() })
                                    pages[idx] = p.copy(recognizedText = transcribed)
                                }
                            } finally {
                                if (!bmp.isRecycled) bmp.recycle()
                            }
                        }
                    } else {
                        val ocr = DocumentOcrHelper.recognizeFromFile(context, file, activeOcrPack)
                        val updatedPage = p.copy(
                            recognizedText = ocr.fullText,
                            ocrLines = ocr.lines,
                            ocrScriptUsed = ocr.scriptUsed,
                        )
                        pages[idx] = updatedPage
                        val safe = SmartNamingHelper.filterRedactedPageText(updatedPage)
                        if (safe.isNotBlank()) pageTexts.add(safe)
                        allBlocks.addAll(ocr.blocks)
                    }
                }
                val combined = pageTexts.joinToString("\n\n")
                val sourceLabel = if (useHandwritingAi) {
                    if (settings.onlineAiEnabled) "Handwriting AI Scan" else "Handwriting OCR (Offline)"
                } else {
                    "Smart OCR (${activeOcrPack.name})"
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
                    statusMessage = "No readable text detected. Try Shadow-Free or B&W Crisp filter."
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

    fun analyzeCurrentPageLayoutAi() {
        val idx = selectedPageIndex
        val page = pages.getOrNull(idx) ?: return
        if (!settings.onlineAiEnabled) {
            statusMessage = "Turn on Online AI in Settings for chart/table AI layout mapping (offline layout stays active)."
            return
        }
        isBusy = true
        statusMessage = "Mapping columns, tables & charts with AI…"
        scope.launch {
            try {
                val bmp = decodeSampledBitmap(page.processedPath, maxSide = 1400)
                if (bmp == null) {
                    statusMessage = "Could not load page image for AI layout analysis."
                    return@launch
                }
                val analysis = try {
                    aiRepo.analyzeDocumentLayout(bmp, page.recognizedText)
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
                if (idx in pages.indices) {
                    pages[idx] = pages[idx].copy(layoutAnalysis = analysis)
                }
                statusMessage = "AI Layout ready: ${analysis.summaryNote}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                statusMessage = "AI Layout failed: ${e.localizedMessage ?: "Try again"}"
            } finally {
                isBusy = false
            }
        }
    }

    fun executeExport(request: ExportRequest, openShareSheet: Boolean) {
        if (pages.isEmpty()) return
        isBusy = true
        statusMessage = "Building ${request.format.label}…"
        scope.launch {
            val result = DocumentExportEngine.export(
                context = context,
                pages = pages.toList(),
                savedSignatures = savedSignatures,
                request = request,
            )
            result.onSuccess { out ->
                showExportSheet = false
                if (!request.saveEncryptedLocally) {
                    clipboardVault.importLocalFile(
                        sourceFile = out.file,
                        displayName = out.displayFileName,
                        mimeType = out.mimeType,
                        itemType = if (request.format == ScanExportFormat.JPG && pages.size == 1) {
                            ClipboardItemType.IMAGE
                        } else {
                            ClipboardItemType.FILE
                        },
                        totalLimitMb = settings.totalVaultLimitMb,
                    ).onSuccess { item ->
                        ImeEventBus.emit(ImeBridgeEvent.ClipboardItemImported(item))
                    }
                }
                if (openShareSheet) {
                    shareFile(out.file, out.mimeType)
                    statusMessage = if (out.encryptedVaultPath != null) {
                        "Shared & saved encrypted copy in KeyScribe Vault"
                    } else {
                        "Ready to share to Drive, OneDrive, Dropbox & more"
                    }
                } else {
                    pendingSafSourceFile = out.file
                    saveAnyDocLauncher.launch(out.displayFileName)
                    statusMessage = if (out.encryptedVaultPath != null) {
                        "Encrypted Vault copy saved — choose folder to export"
                    } else {
                        "Choose folder or cloud drive to save ${out.displayFileName}"
                    }
                }
            }.onFailure { err ->
                statusMessage = "Export failed: ${err.localizedMessage}"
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

    if (showOfflineModelsSheet) {
        OfflineOcrModelsSheet(
            selectedScript = activeOcrPack,
            onSelectScript = { pack ->
                scope.launch { settingsRepo.setSelectedOcrScript(pack.name) }
                statusMessage = "Active OCR pack: ${pack.displayName}"
            },
            onDismiss = { showOfflineModelsSheet = false },
        )
    }

    if (showExportSheet && pages.isNotEmpty()) {
        val combinedText = remember(pages.toList()) {
            pages.joinToString("\n") { SmartNamingHelper.filterRedactedPageText(it) }
        }
        val suggestion = remember(combinedText) {
            SmartNamingHelper.suggestFromText(combinedText)
        }
        ExportDocumentSheet(
            pages = pages.toList(),
            smartSuggestion = suggestion,
            defaultEncryptLocally = settings.encryptScansOnDevice,
            isExporting = isBusy,
            onDismiss = { showExportSheet = false },
            onExportAndSaveAs = { req -> executeExport(req, openShareSheet = false) },
            onExportAndShare = { req -> executeExport(req, openShareSheet = true) },
        )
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
                    activeOcrLabel = activeOcrPack.name.lowercase().replaceFirstChar { it.uppercase() },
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
                    onOpenMagicEraser = { screenState = ScannerScreenState.MAGIC_ERASER },
                    onOpenMarkupSign = { screenState = ScannerScreenState.MARKUP_SIGN },
                    onOpenOfflineModels = { showOfflineModelsSheet = true },
                    onRotateCurrent = {
                        val page = pages.getOrNull(selectedPageIndex) ?: return@PageReviewPane
                        reprocessPage(
                            index = selectedPageIndex,
                            rotation = (page.rotationDegrees + 90) % 360,
                            statusLabel = "Rotating…",
                            rerunOcr = true,
                        )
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
                    onAnalyzeLayoutAi = { analyzeCurrentPageLayoutAi() },
                    onExportPdf = { showExportSheet = true },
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
                            onApply = { newQuad, newFilter, newRot, dewarpOn, dewarpStrength ->
                                reprocessPage(
                                    index = selectedPageIndex,
                                    quad = newQuad,
                                    filter = newFilter,
                                    rotation = newRot,
                                    dewarpEnabled = dewarpOn,
                                    dewarpStrength = dewarpStrength,
                                    statusLabel = "Applying crop, de-warp & filter…",
                                    returnToReview = true,
                                    rerunOcr = true,
                                )
                            },
                        )
                    }
                }

                ScannerScreenState.MAGIC_ERASER -> {
                    val page = pages.getOrNull(selectedPageIndex)
                    if (page == null) {
                        screenState = ScannerScreenState.CAMERA
                    } else {
                        MagicEraserEditorPane(
                            page = page,
                            isApplying = isBusy,
                            onCancel = { screenState = ScannerScreenState.REVIEW },
                            onApply = { strokes ->
                                reprocessPage(
                                    index = selectedPageIndex,
                                    eraserStrokes = strokes,
                                    statusLabel = "Blending erased regions…",
                                    returnToReview = true,
                                    rerunOcr = false,
                                )
                            },
                        )
                    }
                }

                ScannerScreenState.MARKUP_SIGN -> {
                    val page = pages.getOrNull(selectedPageIndex)
                    if (page == null) {
                        screenState = ScannerScreenState.CAMERA
                    } else {
                        MarkupAndSignatureEditorPane(
                            page = page,
                            savedSignatures = savedSignatures,
                            onCreateSignature = { newSig ->
                                scope.launch {
                                    savedSignatures = SignatureStore.save(context, newSig)
                                }
                            },
                            onDeleteSignature = { id ->
                                scope.launch {
                                    savedSignatures = SignatureStore.delete(context, id)
                                }
                            },
                            onCancel = { screenState = ScannerScreenState.REVIEW },
                            onApply = { strokes, redacts, sigs ->
                                reprocessPage(
                                    index = selectedPageIndex,
                                    markupStrokes = strokes,
                                    redactions = redacts,
                                    placedSignatures = sigs,
                                    statusLabel = "Saving markup & signatures…",
                                    returnToReview = true,
                                    rerunOcr = false,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}
