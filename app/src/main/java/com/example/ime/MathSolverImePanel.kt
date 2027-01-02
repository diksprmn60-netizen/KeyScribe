package com.example.ime

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ai.HandwritingRecognizer
import com.example.ai.InkModelState
import com.example.ai.InkPoint
import com.example.ai.InkStrokeData
import com.example.ai.KeyScribeAiRepository
import com.example.data.HistoryRepository
import com.example.data.HistoryType
import com.example.data.ImeEventBus
import com.example.data.KeyboardSettings
import com.example.data.MiniWindowTool
import com.example.data.SettingsRepository
import com.example.math.MathInkRecognizer
import com.example.math.MathOperation
import com.example.math.MathSolveRequest
import com.example.math.MathSolveResult
import com.example.math.MathSolverException
import com.example.math.MessyMathSolverEngine
import com.example.math.OnDeviceMathEngine
import com.example.math.ScribbleEraseDetector
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val QUICK_MATH_SYMBOLS = listOf(
    "x", "y", "+", "-", "*", "/", "=", "(", ")", "^", "²", "√", "π", ".", ",",
    "0", "1", "2", "3", "4", "5", "6", "7", "8", "9",
    "%", "!", "sin(", "cos(", "log(", "cbrt(", "d/dx(", "int(", "factor(",
)

private data class MathDisplaySolution(
    val equation: String,
    val answer: String,
    val latex: String,
    val operationLabel: String,
    val steps: List<String>,
    val warnings: List<String>,
    val isExact: Boolean,
    val sourceLabel: String,
)

/**
 * Specialized offline-first math handwriting recognition & solver panel for the IME.
 *
 * - Captures multi-stroke equations on a dot-grid canvas.
 * - Recognizes strokes on-device via [MathInkRecognizer] (spatial layout + local ML Kit Digital Ink
 *   when already downloaded — never downloads silently over the network).
 * - Lets users pick candidate interpretations or fine-tune tokens via quick math symbol chips.
 * - Solves deterministically on-device via [OnDeviceMathEngine] inside `MathSolverRouter`.
 * - Optionally exposes an explicit Gemini Vision "AI Read" trigger when Online AI is enabled.
 */
@Composable
fun MathSolverImePanel(
    controller: InputController,
    settings: KeyboardSettings,
    sessionInfo: InputSessionInfo,
    handwritingRecognizer: HandwritingRecognizer,
    aiRepository: KeyScribeAiRepository,
    historyRepository: HistoryRepository,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsRepo = remember(context) { SettingsRepository(context) }
    val haptics = rememberKeyboardHapticController()
    val modelState by handwritingRecognizer.modelState.collectAsState()
    val router = remember { OnDeviceMathEngine.createDefaultRouter(timeoutMs = 3_000L) }

    val strokes = remember { mutableStateListOf<InkStrokeData>() }
    val activePoints = remember { mutableStateListOf<InkPoint>() }
    val undoSnapshots = remember { mutableStateListOf<List<InkStrokeData>>() }
    var strokeRevision by remember { mutableIntStateOf(0) }
    var canvasWidth by remember { mutableFloatStateOf(400f) }
    var canvasHeight by remember { mutableFloatStateOf(180f) }
    var liveCanvasHeightDp by remember(settings.mathCanvasHeightDp) {
        mutableIntStateOf(settings.mathCanvasHeightDp.coerceIn(120, 360))
    }
    var isExpandedPad by remember { mutableStateOf(false) }
    var scribbleNotice by remember { mutableStateOf<String?>(null) }

    var expressionText by remember { mutableStateOf("") }
    var candidates by remember { mutableStateOf<List<String>>(emptyList()) }
    var recognizeNote by remember { mutableStateOf("") }
    var modelMissing by remember { mutableStateOf(false) }
    var isRecognizing by remember { mutableStateOf(false) }

    var solution by remember { mutableStateOf<MathDisplaySolution?>(null) }
    var isSolving by remember { mutableStateOf(false) }
    var mathError by remember { mutableStateOf<String?>(null) }
    var showSteps by remember { mutableStateOf(false) }
    var showQuickKeys by remember { mutableStateOf(false) }

    BackHandler(enabled = isExpandedPad) {
        isExpandedPad = false
    }

    fun pushUndoSnapshot() {
        undoSnapshots.add(strokes.toList())
        if (undoSnapshots.size > 24) {
            undoSnapshots.removeAt(0)
        }
    }

    fun clearCanvas() {
        strokes.clear()
        activePoints.clear()
        undoSnapshots.clear()
        candidates = emptyList()
        expressionText = ""
        solution = null
        mathError = null
        recognizeNote = ""
        modelMissing = false
        scribbleNotice = null
        showSteps = false
        strokeRevision++
    }

    fun handleStrokeCompleted(completed: InkStrokeData) {
        val erase = ScribbleEraseDetector.detect(completed, strokes.toList())
        if (erase.isScribble) {
            pushUndoSnapshot()
            for (idx in erase.hitIndices.sortedDescending()) {
                if (idx in strokes.indices) {
                    strokes.removeAt(idx)
                }
            }
            haptics.perform(KeyHapticCategory.BACKSPACE, settings)
            val count = erase.hitIndices.size
            scribbleNotice = "Erased $count stroke${if (count == 1) "" else "s"} · Tap Undo to restore"
            if (strokes.isEmpty()) {
                expressionText = ""
                candidates = emptyList()
                solution = null
                mathError = null
                showSteps = false
            }
            strokeRevision++
        } else {
            pushUndoSnapshot()
            scribbleNotice = null
            strokes.add(completed)
            strokeRevision++
        }
    }

    fun handleUndo() {
        scribbleNotice = null
        if (undoSnapshots.isNotEmpty()) {
            val prev = undoSnapshots.removeAt(undoSnapshots.lastIndex)
            strokes.clear()
            strokes.addAll(prev)
            if (strokes.isEmpty()) {
                expressionText = ""
                candidates = emptyList()
                solution = null
                mathError = null
                showSteps = false
            }
            strokeRevision++
        } else if (strokes.isNotEmpty()) {
            strokes.removeAt(strokes.lastIndex)
            strokeRevision++
        }
    }

    fun publishToMiniAndHistory(sol: MathDisplaySolution) {
        ImeEventBus.updateMiniWindow {
            it.copy(
                activeTool = MiniWindowTool.MATH,
                isBusy = false,
                mathEquation = sol.equation,
                mathAnswer = sol.answer,
                mathSteps = sol.steps,
                statusMessage = "Solved (${sol.sourceLabel})",
                errorMessage = null,
            )
        }
        if (!sessionInfo.isPasswordField && !sessionInfo.isIncognitoField && !settings.incognitoMode) {
            scope.launch {
                val stepsText = sol.steps.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
                historyRepository.save(
                    type = HistoryType.MATH_SOLVE,
                    title = sol.equation,
                    content = "${sol.equation}  →  ${sol.answer}",
                    secondaryText = stepsText,
                )
            }
        }
    }

    suspend fun trySolveCandidate(rawExpr: String): Pair<MathDisplaySolution, String>? {
        val cleaned = rawExpr.trim()
        if (cleaned.isEmpty()) return null
        val displayEq = MathInkRecognizer.stripTrailingEqualsOrQuestion(cleaned).ifBlank { cleaned }
        val activeLangCode = com.example.data.shortLanguageCode(settings.handwritingLanguageTag)
        val normalized = com.example.data.normalizeDecimalForMath(cleaned, activeLangCode)
        val op: MathOperation = OnDeviceMathEngine.detectOperation(normalized)
        val result: MathSolveResult = router.solve(
            MathSolveRequest(
                operation = op,
                expression = normalized,
            )
        )
        val warnings = buildList {
            if (normalized != cleaned) {
                add("Decimal comma normalized (${activeLangCode.uppercase()}): $normalized")
            }
            addAll(result.warnings)
        }
        val display = MathDisplaySolution(
            equation = displayEq,
            answer = result.plainText,
            latex = result.latex.orEmpty(),
            operationLabel = OnDeviceMathEngine.operationLabel(op),
            steps = result.steps,
            warnings = warnings,
            isExact = result.isExact,
            sourceLabel = "On-Device",
        )
        return display to cleaned
    }

    suspend fun solveOnDevice(rawExpr: String, saveToHistory: Boolean) {
        val cleaned = rawExpr.trim()
        if (cleaned.isEmpty()) {
            solution = null
            mathError = null
            return
        }
        isSolving = true
        mathError = null
        try {
            val solved = trySolveCandidate(cleaned)
            if (solved != null) {
                solution = solved.first
                showSteps = solved.first.steps.size >= 3
                if (saveToHistory) {
                    publishToMiniAndHistory(solved.first)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: MathSolverException) {
            solution = null
            mathError = e.message ?: "Could not evaluate expression."
        } catch (e: Exception) {
            solution = null
            mathError = e.localizedMessage ?: "Invalid math expression."
        } finally {
            isSolving = false
        }
    }

    /**
     * Evaluates ranked messy-handwriting candidates strictly offline and picks the first
     * solvable candidate, falling back to showing the primary candidate error if none parse.
     */
    suspend fun solveBestCandidateOffline(candidateList: List<String>, fallbackPrimary: String) {
        if (candidateList.isEmpty() && fallbackPrimary.isBlank()) return
        val ordered = (candidateList + listOf(fallbackPrimary)).filter { it.isNotBlank() }.distinct()
        isSolving = true
        mathError = null
        try {
            var bestError: String? = null
            for (cand in ordered) {
                try {
                    val solved = trySolveCandidate(cand)
                    if (solved != null) {
                        expressionText = solved.second
                        solution = solved.first
                        showSteps = solved.first.steps.size >= 3
                        mathError = null
                        return
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: MathSolverException) {
                    if (bestError == null) bestError = e.message
                } catch (e: Exception) {
                    if (bestError == null) bestError = e.localizedMessage
                }
            }
            expressionText = fallbackPrimary
            solution = null
            mathError = bestError ?: "Could not evaluate expression."
        } finally {
            isSolving = false
        }
    }

    // Automatically recognize strokes on-device (debounced) without triggering hidden downloads.
    LaunchedEffect(strokeRevision, settings.handwritingLanguageTag) {
        if (strokes.isEmpty()) {
            candidates = emptyList()
            recognizeNote = ""
            modelMissing = false
            return@LaunchedEffect
        }
        delay(420)
        isRecognizing = true
        try {
            val recog = MathInkRecognizer.recognize(
                strokes = strokes.toList(),
                canvasWidth = canvasWidth,
                canvasHeight = canvasHeight,
                handwritingRecognizer = handwritingRecognizer,
                languageTag = com.example.data.shortLanguageCode(settings.handwritingLanguageTag),
            )
            candidates = recog.candidates
            modelMissing = recog.modelMissing
            recognizeNote = recog.statusNote
            if (recog.primaryExpression.isNotBlank()) {
                solveBestCandidateOffline(recog.candidates, recog.primaryExpression)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            recognizeNote = e.localizedMessage ?: "Recognition error"
        } finally {
            isRecognizing = false
        }
    }

    fun triggerOnlineAiRead() {
        if (strokes.isEmpty() || !settings.onlineAiEnabled) return
        isSolving = true
        mathError = null
        showSteps = false
        val strokeSnapshot = strokes.toList()
        val candidateSnapshot = candidates
        scope.launch {
            try {
                val solved = MessyMathSolverEngine.evaluateInkWithFirebaseAi(
                    strokes = strokeSnapshot,
                    canvasWidth = canvasWidth,
                    canvasHeight = canvasHeight,
                    handwritingRecognizer = handwritingRecognizer,
                    aiRepository = aiRepository,
                    languageTag = com.example.data.shortLanguageCode(settings.handwritingLanguageTag),
                    precomputedCandidates = candidateSnapshot.takeIf { it.isNotEmpty() },
                )
                expressionText = solved.recognizedEquation
                val notes = buildList {
                    if (solved.handwritingNote.isNotBlank()) add(solved.handwritingNote)
                    if (solved.confidence.lowercase() != "high") add("Confidence: ${solved.confidence}")
                    add("${solved.elapsedMs} ms")
                }
                val display = MathDisplaySolution(
                    equation = solved.recognizedEquation,
                    answer = solved.finalAnswer,
                    latex = solved.latex,
                    operationLabel = solved.subject.ifBlank { "AI Math" },
                    steps = solved.steps,
                    warnings = notes,
                    isExact = false,
                    sourceLabel = solved.source.badge,
                )
                solution = display
                publishToMiniAndHistory(display)
            } catch (e: TimeoutCancellationException) {
                mathError = "Firebase AI timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mathError = e.localizedMessage ?: "Firebase AI could not evaluate this handwritten equation."
            } finally {
                isSolving = false
            }
        }
    }

    fun downloadInkPackExplicitly() {
        scope.launch {
            val ok = handwritingRecognizer.ensureModelDownloaded(settings.handwritingLanguageTag)
            if (ok) {
                modelMissing = false
                recognizeNote = "Ink pack ready"
                if (strokes.isNotEmpty()) {
                    val recog = MathInkRecognizer.recognize(
                        strokes = strokes.toList(),
                        canvasWidth = canvasWidth,
                        canvasHeight = canvasHeight,
                        handwritingRecognizer = handwritingRecognizer,
                        languageTag = settings.handwritingLanguageTag,
                    )
                    candidates = recog.candidates
                    recognizeNote = recog.statusNote
                    if (recog.primaryExpression.isNotBlank()) {
                        expressionText = recog.primaryExpression
                        solveOnDevice(recog.primaryExpression, saveToHistory = false)
                    }
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Status & Recognition Candidates Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Functions,
                contentDescription = null,
                tint = palette.accentMath,
                modifier = Modifier.size(16.dp),
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.accentMath.copy(alpha = 0.14f))
                    .border(0.75.dp, palette.accentMath.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("math_offline_badge"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.OfflineBolt,
                    contentDescription = stringResource(R.string.math_offline_badge),
                    tint = palette.accentMath,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = stringResource(R.string.math_offline_badge),
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accentMath,
                )
            }
            val activeMathLangs = settings.activeLanguages
                .map { com.example.data.shortLanguageCode(it) }
                .distinct()
                .ifEmpty { listOf("en") }
            activeMathLangs.forEach { code ->
                val isSelected = code == com.example.data.shortLanguageCode(settings.handwritingLanguageTag)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) palette.accentMath.copy(alpha = 0.22f) else palette.keySpecial)
                        .border(
                            0.75.dp,
                            if (isSelected) palette.accentMath else palette.border,
                            RoundedCornerShape(8.dp),
                        )
                        .clickable { controller.onSelectHandwritingLanguage(code) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("math_lang_$code"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = code.uppercase(),
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) palette.accentMath else palette.keySubText,
                    )
                }
            }
            val autoClear = settings.mathAutoClearOnInsert
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (autoClear) palette.accent.copy(alpha = 0.22f) else palette.keySpecial)
                    .border(
                        0.75.dp,
                        if (autoClear) palette.accent else palette.border,
                        RoundedCornerShape(8.dp),
                    )
                    .clickable {
                        scope.launch { settingsRepo.setMathAutoClearOnInsert(!autoClear) }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("math_auto_clear_toggle"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (autoClear) "Auto-Clear ON" else "Auto-Clear",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = if (autoClear) FontWeight.Bold else FontWeight.Medium,
                    color = if (autoClear) palette.accent else palette.keySubText,
                )
            }
            when {
                isRecognizing -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = palette.accentMath,
                    )
                    Text(
                        text = "Reading math…",
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = palette.accentMath,
                    )
                }
                modelState is InkModelState.Downloading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = palette.accent,
                    )
                    Text(
                        text = "Downloading ${settings.handwritingLanguageTag} ink pack…",
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = palette.keySubText,
                    )
                }
                candidates.isNotEmpty() -> {
                    candidates.forEachIndexed { idx, cand ->
                        val selected = cand == expressionText
                        val candCd = stringResource(R.string.math_candidate_cd, cand)
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) palette.accentMath.copy(alpha = 0.22f)
                                    else palette.keySpecial
                                )
                                .border(
                                    1.dp,
                                    if (selected) palette.accentMath else palette.border,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    expressionText = cand
                                    scope.launch { solveOnDevice(cand, saveToHistory = false) }
                                }
                                .padding(horizontal = 10.dp)
                                .semantics { contentDescription = candCd }
                                .testTag("math_candidate_$idx"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = cand,
                                fontFamily = MonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) palette.accentMath else palette.keyText,
                            )
                        }
                    }
                }
                modelMissing -> {
                    Text(
                        text = "Ink pack '${settings.handwritingLanguageTag}' needed",
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = palette.keySubText,
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accent.copy(alpha = 0.18f))
                            .border(1.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .clickable { downloadInkPackExplicitly() }
                            .padding(horizontal = 10.dp)
                            .testTag("math_download_ink_pack_btn"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                Icons.Filled.Download,
                                contentDescription = "Download ink pack",
                                tint = palette.accent,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Get Pack",
                                fontFamily = DisplayFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accent,
                            )
                        }
                    }
                    val typeCd = stringResource(R.string.math_type_formula_cd)
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accentMath.copy(alpha = 0.18f))
                            .border(1.dp, palette.accentMath.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .clickable { showQuickKeys = true }
                            .padding(horizontal = 10.dp)
                            .semantics { contentDescription = typeCd }
                            .testTag("math_type_formula_btn"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.math_type_formula),
                            fontFamily = DisplayFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accentMath,
                        )
                    }
                }
                else -> {
                    Text(
                        text = recognizeNote.ifBlank { stringResource(R.string.math_offline_hint) },
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = palette.keySubText,
                    )
                }
            }
        }

        // Expression Readout & Quick-Edit Bar (safe inside IME without nested BasicTextField focus loss)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.toolbarBackground)
                .border(
                    1.dp,
                    if (mathError != null) MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                    else palette.border,
                    RoundedCornerShape(12.dp),
                )
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = expressionText.ifBlank { "Write below or tap Symbols…" },
                fontFamily = MonoFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (expressionText.isBlank()) palette.keySubText.copy(alpha = 0.55f) else palette.keyText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clickable { showQuickKeys = !showQuickKeys }
                    .testTag("math_expression_readout"),
            )
            Text(
                text = if (showQuickKeys) "Hide" else "Sym",
                fontFamily = DisplayFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.accent,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showQuickKeys = !showQuickKeys }
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .testTag("math_toggle_symbols_btn"),
            )
            if (expressionText.isNotEmpty()) {
                IconButton(
                    onClick = {
                        expressionText = expressionText.dropLast(1)
                        scope.launch { solveOnDevice(expressionText, saveToHistory = false) }
                    },
                    modifier = Modifier.testTag("math_expr_backspace_btn"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "Delete last math character",
                        tint = palette.keyText,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Collapsible Math Symbol Correction Pad
        AnimatedVisibility(visible = showQuickKeys) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                QUICK_MATH_SYMBOLS.forEach { sym ->
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.keySpecial)
                            .border(0.75.dp, palette.border, RoundedCornerShape(10.dp))
                            .clickable {
                                expressionText += sym
                                scope.launch { solveOnDevice(expressionText, saveToHistory = false) }
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = sym,
                            fontFamily = MonoFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.keyText,
                        )
                    }
                }
            }
        }

        // Resizable Dot-Grid Math Canvas (with scribble-to-erase & in-place expand mode)
        val effectiveHeightDp = if (isExpandedPad) {
            maxOf(liveCanvasHeightDp, 320).dp
        } else {
            liveCanvasHeightDp.dp
        }
        MathInkCanvasSection(
            strokes = strokes,
            activePoints = activePoints,
            canvasHeightDp = effectiveHeightDp,
            isExpanded = isExpandedPad,
            scribbleNotice = scribbleNotice,
            showResizeHandle = !isExpandedPad,
            liveHeightDpLabel = liveCanvasHeightDp,
            onSizeChanged = { w, h ->
                canvasWidth = w
                canvasHeight = h
            },
            onStrokeCompleted = ::handleStrokeCompleted,
            onToggleExpand = { isExpandedPad = !isExpandedPad },
            onDismissNotice = { scribbleNotice = null },
            onHeightDragDeltaDp = { delta ->
                liveCanvasHeightDp = (liveCanvasHeightDp + delta).coerceIn(120, 360)
            },
            onHeightDragEnd = {
                scope.launch { settingsRepo.setMathCanvasHeightDp(liveCanvasHeightDp) }
            },
        )

        // Error / Domain Restriction Banner
        AnimatedVisibility(visible = mathError != null) {
            Text(
                text = mathError.orEmpty(),
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("math_error_banner"),
            )
        }

        // Solved Result Card
        AnimatedVisibility(visible = solution != null) {
            solution?.let { sol ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.toolbarBackground)
                        .border(1.dp, palette.accentMath.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .padding(10.dp)
                        .testTag("math_solution_card"),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "${sol.operationLabel} · ${if (sol.isExact) "Exact" else "Approx"}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = palette.accent,
                                )
                                Text(
                                    text = sol.sourceLabel,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = palette.keySubText,
                                )
                            }
                            Text(
                                text = sol.answer,
                                fontFamily = MonoFontFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accentMath,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("math_answer_text"),
                            )
                        }
                        if (sol.steps.isNotEmpty()) {
                            Text(
                                text = if (showSteps) "Hide" else "Steps",
                                fontFamily = DisplayFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accent,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showSteps = !showSteps }
                                    .padding(horizontal = 8.dp, vertical = 10.dp)
                                    .testTag("math_toggle_steps_btn"),
                            )
                        }
                    }

                    if (sol.warnings.isNotEmpty()) {
                        Text(
                            text = sol.warnings.joinToString(" · "),
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = palette.keySubText,
                        )
                    }

                    AnimatedVisibility(visible = showSteps) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 108.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            sol.steps.forEachIndexed { i, step ->
                                Text(
                                    text = "${i + 1}. $step",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = palette.keySubText,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MathInsertPill(stringResource(R.string.math_insert_ans), highlight = true, testTag = "math_insert_ans_btn") {
                            controller.commitText(sol.answer)
                            publishToMiniAndHistory(sol)
                            if (settings.mathAutoClearOnInsert) clearCanvas()
                        }
                        MathInsertPill(stringResource(R.string.math_insert_eq_ans), testTag = "math_insert_full_btn") {
                            controller.commitText("${sol.equation} = ${sol.answer}")
                            publishToMiniAndHistory(sol)
                            if (settings.mathAutoClearOnInsert) clearCanvas()
                        }
                        MathInsertPill(stringResource(R.string.math_insert_eq), testTag = "math_insert_eq_btn") {
                            controller.commitText(sol.equation)
                            if (settings.mathAutoClearOnInsert) clearCanvas()
                        }
                        if (sol.steps.isNotEmpty()) {
                            MathInsertPill(stringResource(R.string.math_insert_steps), testTag = "math_insert_steps_btn") {
                                val full = buildString {
                                    appendLine(sol.equation)
                                    sol.steps.forEachIndexed { i, s -> appendLine("${i + 1}. $s") }
                                    append("Answer: ${sol.answer}")
                                }
                                controller.commitText(full)
                                publishToMiniAndHistory(sol)
                                if (settings.mathAutoClearOnInsert) clearCanvas()
                            }
                        }
                    }
                }
            }
        }

        // Control Action Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = ::handleUndo,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.keySpecial)
                    .testTag("math_undo_btn"),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Undo stroke or scribble erase",
                    tint = palette.keyText,
                    modifier = Modifier.size(18.dp),
                )
            }

            IconButton(
                onClick = ::clearCanvas,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.keySpecial)
                    .testTag("math_clear_btn"),
            ) {
                Icon(
                    Icons.Filled.Clear,
                    contentDescription = "Clear math canvas",
                    tint = palette.keyText,
                    modifier = Modifier.size(18.dp),
                )
            }

            IconButton(
                onClick = { controller.requestPickPhotoForOcr() },
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.keySpecial)
                    .testTag("math_scan_photo_btn"),
            ) {
                Icon(
                    Icons.Filled.DocumentScanner,
                    contentDescription = "Scan math photo",
                    tint = palette.keyText,
                    modifier = Modifier.size(18.dp),
                )
            }

            if (settings.onlineAiEnabled && strokes.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.accent.copy(alpha = 0.16f))
                        .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable(enabled = !isSolving) { triggerOnlineAiRead() }
                        .padding(horizontal = 10.dp)
                        .testTag("math_ai_read_btn"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "AI Solve",
                        fontFamily = DisplayFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent,
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            val canSolve = expressionText.isNotBlank() && !isSolving
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (canSolve) palette.accentMath else palette.keySpecial)
                    .clickable(enabled = canSolve) {
                        scope.launch { solveOnDevice(expressionText, saveToHistory = true) }
                    }
                    .padding(horizontal = 16.dp)
                    .testTag("ime_solve_math_button"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isSolving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = palette.keyText,
                        )
                    } else {
                        Icon(
                            Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = if (canSolve) MaterialTheme.colorScheme.onSecondary else palette.keySubText,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = if (isSolving) stringResource(R.string.math_solving) else stringResource(R.string.math_solve_offline),
                        fontFamily = DisplayFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (canSolve) MaterialTheme.colorScheme.onSecondary else palette.keySubText,
                    )
                }
            }
        }
    }
}

@Composable
private fun MathInsertPill(
    label: String,
    highlight: Boolean = false,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlight) palette.accentMath else palette.keySpecial)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) MaterialTheme.colorScheme.onSecondary else palette.keyText,
        )
    }
}
