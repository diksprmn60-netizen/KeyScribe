package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.DocCleanupMode
import com.example.ai.DocumentOcrHelper
import com.example.ai.HandwritingRecognizer
import com.example.ai.InkPoint
import com.example.ai.InkStrokeData
import com.example.ai.KeyScribeAiRepository
import com.example.ai.MathSolutionResult
import com.example.ai.UserApiKeyStore
import com.example.ai.buildPreviewPath
import com.example.ai.decodeSampledBitmap
import com.example.data.HistoryRepository
import com.example.data.HistoryType
import com.example.data.ImeBridgeEvent
import com.example.data.ImeEventBus
import com.example.data.MiniWindowTool
import com.example.math.MathSolveRequest
import com.example.math.MathSolverException
import com.example.math.MessyMathEvalResult
import com.example.math.MessyMathSolverViewModel
import com.example.math.MessyMathUiState
import com.example.math.OnDeviceMathEngine
import com.example.scanner.ScanMode
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class StudioTab(val label: String) {
    MATH_SOLVER("Math Solver"),
    DOC_SCANNER("Doc Scanner"),
}

@Composable
fun MathAndScanStudioScreen(
    historyRepository: HistoryRepository,
    onlineAiEnabled: Boolean,
    activeLanguages: Set<String> = setOf("en-US", "id-ID"),
    handwritingLanguageTag: String = "en",
    onSelectHandwritingLanguage: (String) -> Unit = {},
    onEnableOnlineAi: () -> Unit,
    onRequestDocumentScan: () -> Unit,
    onRequestSmartScan: (ScanMode) -> Unit = { onRequestDocumentScan() },
    onRequestCaptureScreen: () -> Unit = {},
    incomingMathText: String? = null,
    onClearIncomingMathText: () -> Unit = {},
    onSendToPlayground: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val palette = LocalKeyboardPalette.current
    val scope = rememberCoroutineScope()
    val aiRepository = remember(context) {
        UserApiKeyStore.initialize(context)
        KeyScribeAiRepository()
    }

    var activeTab by remember { mutableStateOf(StudioTab.MATH_SOLVER) }

    // Math state (hybrid ML Kit Digital Ink + On-Device CAS + Firebase AI Logic)
    val messyMathViewModel: MessyMathSolverViewModel = viewModel()
    val messyState by messyMathViewModel.uiState.collectAsStateWithLifecycle()
    val strokes = remember { mutableStateListOf<InkStrokeData>() }
    val activePoints = remember { mutableStateListOf<InkPoint>() }
    var canvasWidth by remember { mutableFloatStateOf(400f) }
    var canvasHeight by remember { mutableFloatStateOf(250f) }
    val handwritingRecognizer = remember { HandwritingRecognizer() }
    val mathRouter = remember { OnDeviceMathEngine.createDefaultRouter(timeoutMs = 3_000L) }
    DisposableEffect(handwritingRecognizer) {
        onDispose { handwritingRecognizer.close() }
    }
    var exprInput by remember { mutableStateOf("") }
    var inkCandidates by remember { mutableStateOf<List<String>>(emptyList()) }
    var recogHint by remember { mutableStateOf("") }
    var isSolving by remember { mutableStateOf(false) }
    var mathResult by remember { mutableStateOf<MathSolutionResult?>(null) }
    var lastMessyEval by remember { mutableStateOf<MessyMathEvalResult?>(null) }
    var mathError by remember { mutableStateOf<String?>(null) }
    var autoEvaluateWithAi by remember { mutableStateOf(true) }
    var pendingAiSolveAfterEnable by remember { mutableStateOf(false) }

    // Scan state
    val scannedFullText by ImeEventBus.lastScannedFullText.collectAsState()
    val scannedBlocks by ImeEventBus.lastScannedBlocks.collectAsState()
    var aiDocOutput by remember { mutableStateOf("") }
    var isCleaningDoc by remember { mutableStateOf(false) }
    var docError by remember { mutableStateOf<String?>(null) }

    suspend fun solveTextOnDevice(rawExpr: String, saveHistory: Boolean = true) {
        val cleaned = rawExpr.trim()
        if (cleaned.isEmpty()) {
            mathResult = null
            mathError = null
            return
        }
        val activeLangCode = com.example.data.shortLanguageCode(handwritingLanguageTag)
        val normalized = com.example.data.normalizeDecimalForMath(cleaned, activeLangCode)
        isSolving = true
        mathError = null
        try {
            val op = OnDeviceMathEngine.detectOperation(normalized)
            val res = mathRouter.solve(MathSolveRequest(operation = op, expression = normalized))
            val notes = buildList {
                if (normalized != cleaned) add("Decimal normalized (${activeLangCode.uppercase()}): $normalized")
                addAll(res.warnings)
            }
            val uiRes = MathSolutionResult(
                recognizedEquation = cleaned,
                finalAnswer = res.plainText,
                latex = res.latex.orEmpty(),
                subject = "${OnDeviceMathEngine.operationLabel(op)} · ${if (res.isExact) "Exact" else "Approx"}",
                steps = res.steps,
                handwritingNote = notes.joinToString(" · "),
            )
            mathResult = uiRes
            ImeEventBus.updateMiniWindow {
                it.copy(
                    activeTool = MiniWindowTool.MATH,
                    mathEquation = uiRes.recognizedEquation,
                    mathAnswer = uiRes.finalAnswer,
                    mathSteps = uiRes.steps,
                    isBusy = false,
                    statusMessage = "Solved (On-Device)",
                )
            }
            if (saveHistory) {
                historyRepository.save(
                    type = HistoryType.MATH_SOLVE,
                    title = uiRes.recognizedEquation,
                    content = "${uiRes.recognizedEquation}  →  ${uiRes.finalAnswer}",
                    secondaryText = uiRes.steps.mapIndexed { idx, s -> "${idx + 1}. $s" }.joinToString("\n"),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: MathSolverException) {
            mathResult = null
            mathError = e.message ?: "Could not solve expression offline."
        } catch (e: Exception) {
            mathResult = null
            mathError = e.localizedMessage ?: "Invalid math expression."
        } finally {
            isSolving = false
        }
    }

    fun handleMessyEvalSolved(res: MessyMathEvalResult, saveHistory: Boolean) {
        lastMessyEval = res
        val uiRes = res.toMathSolutionResult()
        exprInput = uiRes.recognizedEquation
        inkCandidates = res.inkCandidates
        mathResult = uiRes
        mathError = null
        ImeEventBus.updateMiniWindow {
            it.copy(
                activeTool = MiniWindowTool.MATH,
                mathEquation = uiRes.recognizedEquation,
                mathAnswer = uiRes.finalAnswer,
                mathSteps = uiRes.steps,
                isBusy = false,
                statusMessage = "Solved (${res.source.badge})",
            )
        }
        if (saveHistory) {
            scope.launch {
                val stepsStr = uiRes.steps.mapIndexed { idx, s -> "${idx + 1}. $s" }.joinToString("\n")
                historyRepository.save(
                    type = HistoryType.MATH_SOLVE,
                    title = uiRes.recognizedEquation,
                    content = "${uiRes.recognizedEquation}  →  ${uiRes.finalAnswer}",
                    secondaryText = stepsStr,
                )
            }
        }
    }

    LaunchedEffect(messyState) {
        when (val state = messyState) {
            is MessyMathUiState.EvaluatingWithAi -> {
                if (state.inkCandidates.isNotEmpty()) {
                    inkCandidates = state.inkCandidates
                }
                if (!state.previewEquation.isNullOrBlank()) {
                    exprInput = state.previewEquation
                }
                mathError = null
            }
            is MessyMathUiState.Error -> {
                if (state.inkCandidates.isNotEmpty()) {
                    inkCandidates = state.inkCandidates
                }
            }
            else -> Unit
        }
    }

    LaunchedEffect(strokes.size, onlineAiEnabled, autoEvaluateWithAi, handwritingLanguageTag) {
        if (strokes.isEmpty()) {
            inkCandidates = emptyList()
            recogHint = ""
            messyMathViewModel.clear()
            return@LaunchedEffect
        }
        messyMathViewModel.onStrokesChanged(
            strokes = strokes.toList(),
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            handwritingRecognizer = handwritingRecognizer,
            aiRepository = aiRepository,
            useFirebaseAi = onlineAiEnabled && autoEvaluateWithAi,
            languageTag = com.example.data.shortLanguageCode(handwritingLanguageTag),
            onResult = { res ->
                handleMessyEvalSolved(res, saveHistory = onlineAiEnabled && autoEvaluateWithAi)
            },
        )
    }

    LaunchedEffect(onlineAiEnabled, pendingAiSolveAfterEnable) {
        if (onlineAiEnabled && pendingAiSolveAfterEnable) {
            pendingAiSolveAfterEnable = false
            if (strokes.isNotEmpty()) {
                messyMathViewModel.solveInkImmediately(
                    strokes = strokes.toList(),
                    canvasWidth = canvasWidth,
                    canvasHeight = canvasHeight,
                    handwritingRecognizer = handwritingRecognizer,
                    aiRepository = aiRepository,
                    useFirebaseAi = true,
                    languageTag = com.example.data.shortLanguageCode(handwritingLanguageTag),
                    hintText = exprInput.takeIf { it.isNotBlank() }.orEmpty(),
                    onResult = { res -> handleMessyEvalSolved(res, saveHistory = true) },
                )
            }
        }
    }

    fun triggerAiSolveInk() {
        if (strokes.isEmpty()) return
        if (!onlineAiEnabled) {
            pendingAiSolveAfterEnable = true
            onEnableOnlineAi()
            return
        }
        mathError = null
        messyMathViewModel.solveInkImmediately(
            strokes = strokes.toList(),
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            handwritingRecognizer = handwritingRecognizer,
            aiRepository = aiRepository,
            useFirebaseAi = true,
            languageTag = com.example.data.shortLanguageCode(handwritingLanguageTag),
            hintText = exprInput.takeIf { it.isNotBlank() }.orEmpty(),
            onResult = { res -> handleMessyEvalSolved(res, saveHistory = true) },
        )
    }

    fun solveBitmap(bitmap: android.graphics.Bitmap, recycleAfter: Boolean = true) {
        if (!onlineAiEnabled) {
            if (recycleAfter && !bitmap.isRecycled) bitmap.recycle()
            mathError = "Enable Online AI to evaluate math photos with Firebase AI Logic."
            return
        }
        mathError = null
        mathResult = null
        lastMessyEval = null
        messyMathViewModel.solvePhoto(
            bitmap = bitmap,
            aiRepository = aiRepository,
            recycleAfter = recycleAfter,
            onResult = { res -> handleMessyEvalSolved(res, saveHistory = true) },
        )
    }

    LaunchedEffect(incomingMathText, onlineAiEnabled) {
        val text = incomingMathText?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        activeTab = StudioTab.MATH_SOLVER
        onClearIncomingMathText()
        exprInput = text
        solveTextOnDevice(text, saveHistory = true)
    }

    val mathPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bmp = decodeSampledBitmap(context, uri, maxSide = 1280)
                if (bmp != null) {
                    solveBitmap(bmp, recycleAfter = true)
                } else {
                    mathError = "Could not decode the selected image."
                }
            }
        }
    }

    val docImportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            docError = null
            scope.launch {
                val ocr = DocumentOcrHelper.recognizeFromUris(context, listOf(uri))
                if (ocr.fullText.isNotBlank()) {
                    ImeEventBus.emit(
                        ImeBridgeEvent.ScannedTextReady(
                            fullText = ocr.fullText,
                            blocks = ocr.blocks,
                            pageCount = 1,
                            source = "Photo Import",
                        )
                    )
                } else {
                    docError = "No readable text found in that photo."
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "AI Studio",
                fontFamily = DisplayFontFamily,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onBackground,
            )
            Text(
                text = "Decode messy handwritten math or scan & structure documents.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }

        if (!onlineAiEnabled) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceVariant)
                    .border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Offline-First Mode",
                        fontFamily = DisplayFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                    Text(
                        text = "On-device math solver & ML Kit OCR run offline. Enable optional Online AI for Gemini photo math & doc cleanup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = onEnableOnlineAi,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Turn On", fontSize = 12.sp)
                }
            }
        }

        // Segmented Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surfaceVariant)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            StudioTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) colors.surface else colors.surfaceVariant)
                        .clickable { activeTab = tab }
                        .testTag("studio_tab_${tab.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (tab == StudioTab.MATH_SOLVER) Icons.Filled.Functions else Icons.Filled.DocumentScanner,
                        contentDescription = null,
                        tint = if (selected) {
                            if (tab == StudioTab.MATH_SOLVER) colors.secondary else colors.primary
                        } else {
                            colors.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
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

        if (activeTab == StudioTab.MATH_SOLVER) {
            MessyMathPipelineBar(
                onlineAiEnabled = onlineAiEnabled,
                autoEvaluateWithAi = autoEvaluateWithAi,
                onToggleAutoEvaluate = { autoEvaluateWithAi = !autoEvaluateWithAi },
                onEnableOnlineAi = onEnableOnlineAi,
            )

            // Active multi-language pill selector for Handwriting & Decimal handling
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                activeLanguages
                    .map { com.example.data.shortLanguageCode(it) }
                    .distinct()
                    .ifEmpty { listOf("en") }
                    .forEach { code ->
                        val selected = code == com.example.data.shortLanguageCode(handwritingLanguageTag)
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selected) colors.secondary else colors.surfaceVariant)
                                .border(
                                    1.dp,
                                    if (selected) colors.secondary else colors.outlineVariant,
                                    RoundedCornerShape(999.dp),
                                )
                                .clickable { onSelectHandwritingLanguage(code) }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("studio_math_lang_$code"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = code.uppercase(),
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) colors.onSecondary else colors.onSurface,
                            )
                        }
                    }
            }

            OutlinedTextField(
                value = exprInput,
                onValueChange = { exprInput = it },
                label = { Text("Expression or equation (on-device solver)") },
                placeholder = { Text("e.g. 2x² + 5x - 3 = 0  or  d/dx(x^3 + 2x)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_math_expression_input"),
            )

            if (inkCandidates.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    inkCandidates.forEach { cand ->
                        OutlinedButton(
                            onClick = {
                                exprInput = cand
                                scope.launch { solveTextOnDevice(cand, saveHistory = false) }
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(cand, fontFamily = MonoFontFamily, fontSize = 12.sp)
                        }
                    }
                }
            } else if (recogHint.isNotBlank()) {
                Text(
                    text = recogHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }

            // Large Engineering Dot-Grid Math Pad
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.canvasBg)
                    .border(1.5.dp, colors.secondary.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    .onSizeChanged {
                        canvasWidth = it.width.toFloat().coerceAtLeast(100f)
                        canvasHeight = it.height.toFloat().coerceAtLeast(100f)
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull() ?: continue
                                val isStylus = change.type == PointerType.Stylus
                                val now = System.currentTimeMillis()
                                when (event.type) {
                                    PointerEventType.Press -> {
                                        change.consume()
                                        activePoints.clear()
                                        activePoints.add(InkPoint(change.position.x, change.position.y, now, isStylus))
                                    }
                                    PointerEventType.Move -> {
                                        if (change.pressed) {
                                            change.consume()
                                            activePoints.add(InkPoint(change.position.x, change.position.y, now, isStylus))
                                        }
                                    }
                                    PointerEventType.Release -> {
                                        change.consume()
                                        if (activePoints.isNotEmpty()) {
                                            strokes.add(InkStrokeData(activePoints.toList()))
                                            activePoints.clear()
                                        }
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }
                    .testTag("studio_math_canvas"),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = 24.dp.toPx()
                    val cols = (size.width / step).toInt()
                    val rows = (size.height / step).toInt()
                    for (c in 1 until cols) {
                        for (r in 1 until rows) {
                            drawCircle(
                                color = palette.canvasGrid,
                                radius = 1.5.dp.toPx(),
                                center = Offset(c * step, r * step),
                            )
                        }
                    }
                    val strokeStyle = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    strokes.forEach { drawPath(buildPreviewPath(it.points), palette.accentMath, style = strokeStyle) }
                    if (activePoints.isNotEmpty()) {
                        drawPath(buildPreviewPath(activePoints), palette.accentMath, style = strokeStyle)
                    }
                }
                if (strokes.isEmpty() && activePoints.isEmpty()) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Sketch messy math here",
                            fontFamily = DisplayFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.keySubText.copy(alpha = 0.55f),
                        )
                        Text(
                            text = "∫ 3x² dx   •   √(16+x) = 5   •   dy/dx",
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            color = palette.keySubText.copy(alpha = 0.4f),
                        )
                    }
                }
            }

            val isMessyBusy = messyState is MessyMathUiState.RecognizingInk ||
                messyState is MessyMathUiState.EvaluatingWithAi
            val anySolving = isSolving || isMessyBusy

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceVariant),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo stroke")
                }
                IconButton(
                    onClick = {
                        strokes.clear()
                        activePoints.clear()
                        inkCandidates = emptyList()
                        exprInput = ""
                        recogHint = ""
                        mathResult = null
                        lastMessyEval = null
                        mathError = null
                        messyMathViewModel.clear()
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceVariant),
                ) {
                    Icon(Icons.Filled.Clear, contentDescription = "Clear canvas")
                }
                OutlinedButton(
                    onClick = {
                        mathPhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("studio_pick_math_photo"),
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Photo")
                }
                Button(
                    onClick = {
                        if (strokes.isNotEmpty()) {
                            triggerAiSolveInk()
                        } else if (exprInput.isNotBlank()) {
                            lastMessyEval = null
                            scope.launch { solveTextOnDevice(exprInput, saveHistory = true) }
                        }
                    },
                    enabled = (exprInput.isNotBlank() || strokes.isNotEmpty()) && !anySolving,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.secondary),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("studio_solve_math_button"),
                ) {
                    if (anySolving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.onSecondary,
                        )
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        when {
                            anySolving -> "Solving..."
                            strokes.isNotEmpty() && onlineAiEnabled -> "AI Solve"
                            strokes.isNotEmpty() -> "Enable & AI Solve"
                            else -> "Solve"
                        }
                    )
                }
            }

            MessyMathLiveStatusBanner(
                state = messyState,
                canRetry = strokes.isNotEmpty(),
                onRetry = { triggerAiSolveInk() },
            )

            AnimatedVisibility(visible = mathError != null) {
                Text(
                    text = mathError.orEmpty(),
                    color = colors.error,
                    fontFamily = MonoFontFamily,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.errorContainer)
                        .padding(12.dp),
                )
            }

            AnimatedVisibility(visible = mathResult != null) {
                mathResult?.let { sol ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.secondary.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = sol.subject.uppercase(),
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = colors.secondary,
                            )
                            if (sol.latex.isNotBlank()) {
                                Text(
                                    text = "LaTeX: ${sol.latex}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }

                        if (lastMessyEval != null) {
                            MessyMathMetadataRow(eval = lastMessyEval!!)
                        }

                        Text(
                            text = sol.recognizedEquation,
                            fontFamily = MonoFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.secondaryContainer)
                                .padding(12.dp),
                        ) {
                            Text(
                                text = sol.finalAnswer,
                                fontFamily = MonoFontFamily,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.onSecondaryContainer,
                            )
                        }

                        if (sol.handwritingNote.isNotBlank()) {
                            Text(
                                text = "Read note: ${sol.handwritingNote}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }

                        sol.steps.forEachIndexed { idx, step ->
                            Text(
                                text = "${idx + 1}. $step",
                                fontFamily = MonoFontFamily,
                                fontSize = 12.sp,
                                color = colors.onSurface,
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { copyText(context, "${sol.recognizedEquation} = ${sol.finalAnswer}") },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Copy")
                            }
                            Button(
                                onClick = {
                                    onSendToPlayground("${sol.recognizedEquation}  →  ${sol.finalAnswer}")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Send to Keyboard")
                            }
                        }
                    }
                }
            }
        } else {
            // Quick Scan Menu (Document to PDF, Take Photo, QR Code, Barcode)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = androidx.compose.ui.res.stringResource(com.example.R.string.scan_menu_title),
                    fontFamily = DisplayFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onBackground,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickScanTile(
                        label = androidx.compose.ui.res.stringResource(com.example.R.string.scan_menu_pdf),
                        icon = Icons.Filled.PictureAsPdf,
                        tint = colors.primary,
                        testTag = "scan_menu_pdf",
                        onClick = { onRequestSmartScan(ScanMode.PDF) },
                        modifier = Modifier.weight(1f),
                    )
                    QuickScanTile(
                        label = androidx.compose.ui.res.stringResource(com.example.R.string.scan_menu_photo),
                        icon = Icons.Filled.Image,
                        tint = colors.tertiary,
                        testTag = "scan_menu_photo",
                        onClick = { onRequestSmartScan(ScanMode.IMAGE) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickScanTile(
                        label = androidx.compose.ui.res.stringResource(com.example.R.string.scan_menu_qr),
                        icon = Icons.Filled.QrCodeScanner,
                        tint = colors.secondary,
                        testTag = "scan_menu_qr",
                        onClick = { onRequestSmartScan(ScanMode.BARCODE) },
                        modifier = Modifier.weight(1f),
                    )
                    QuickScanTile(
                        label = androidx.compose.ui.res.stringResource(com.example.R.string.scan_menu_barcode),
                        icon = Icons.Filled.DocumentScanner,
                        tint = colors.primary,
                        testTag = "scan_menu_barcode",
                        onClick = { onRequestSmartScan(ScanMode.BARCODE) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Document Scanner & AI Cleanup Studio
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onRequestSmartScan(ScanMode.OCR) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("studio_scan_doc_button"),
                ) {
                    Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Smart Scan", fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = onRequestCaptureScreen,
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("studio_capture_screen_button"),
                ) {
                    Icon(Icons.Filled.Screenshot, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(5.dp))
                    Text("Screen", fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = {
                        docImportPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("studio_import_photo_button"),
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(5.dp))
                    Text("Import", fontSize = 13.sp)
                }
            }

            // Quick Scan Mode Shortcuts
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ScanMode.entries.forEach { mode ->
                    val icon = when (mode) {
                        ScanMode.OCR -> Icons.Filled.DocumentScanner
                        ScanMode.HANDWRITING -> Icons.Filled.Draw
                        ScanMode.BARCODE -> Icons.Filled.QrCodeScanner
                        ScanMode.PDF -> Icons.Filled.PictureAsPdf
                        ScanMode.IMAGE -> Icons.Filled.Image
                    }
                    OutlinedButton(
                        onClick = { onRequestSmartScan(mode) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("studio_scan_mode_${mode.name.lowercase()}"),
                    ) {
                        Icon(icon, contentDescription = mode.label, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(5.dp))
                        Text(mode.shortLabel, fontSize = 12.sp)
                    }
                }
            }

            if (scannedFullText.isBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.outlineVariant, RoundedCornerShape(20.dp))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Filled.DocumentScanner,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = "No document scanned yet",
                            fontFamily = DisplayFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        Text(
                            text = "Auto edge detection & autofocus capture with retake, perspective crop, filters, multi-page PDF, image export, QR/barcode, OCR & handwriting.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DocCleanupMode.entries.forEach { mode ->
                        OutlinedButton(
                            onClick = {
                                if (!onlineAiEnabled) {
                                    docError = "Enable optional Online AI above to run AI document cleanup."
                                    return@OutlinedButton
                                }
                                isCleaningDoc = true
                                docError = null
                                aiDocOutput = ""
                                scope.launch {
                                    try {
                                        aiRepository.cleanupDocumentStream(scannedFullText, mode)
                                            .collect { aiDocOutput = it }
                                        if (aiDocOutput.isNotBlank()) {
                                            historyRepository.save(
                                                type = HistoryType.SCAN_OCR,
                                                title = "Scan · ${mode.label}",
                                                content = aiDocOutput,
                                            )
                                        }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        docError = e.localizedMessage ?: "AI cleanup failed."
                                    } finally {
                                        isCleaningDoc = false
                                    }
                                }
                            },
                            enabled = !isCleaningDoc,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(mode.label, fontSize = 12.sp)
                        }
                    }
                }

                if (isCleaningDoc) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Streaming AI cleanup...", fontFamily = MonoFontFamily, fontSize = 12.sp)
                    }
                }

                docError?.let {
                    Text(it, color = colors.error, fontFamily = MonoFontFamily, fontSize = 12.sp)
                }

                if (aiDocOutput.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.primaryContainer)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "AI FORMATTED",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = colors.primary,
                        )
                        Text(
                            text = aiDocOutput,
                            fontFamily = MonoFontFamily,
                            fontSize = 13.sp,
                            color = colors.onPrimaryContainer,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { copyText(context, aiDocOutput) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Copy") }
                            Button(
                                onClick = { onSendToPlayground(aiDocOutput) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Send to Keyboard") }
                        }
                    }
                }

                Text(
                    text = "Extracted OCR Blocks (${scannedBlocks.size})",
                    fontFamily = DisplayFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                scannedBlocks.ifEmpty { listOf(scannedFullText) }.forEach { block ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp))
                            .clickable { onSendToPlayground(block) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = block,
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { copyText(context, block) }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy block", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun copyText(context: Context, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("KeyScribe", value))
}

@Composable
private fun QuickScanTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        }
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
    }
}

