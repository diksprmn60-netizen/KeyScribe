package com.example.ime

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
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.HandwritingRecognizer
import com.example.ai.InkModelState
import com.example.ai.InkPoint
import com.example.ai.InkStrokeData
import com.example.ai.KeyScribeAiRepository
import com.example.ai.MathSolutionResult
import com.example.ai.buildPreviewPath
import com.example.ai.renderStrokesToBitmap
import com.example.data.HistoryRepository
import com.example.data.HistoryType
import com.example.data.ImeEventBus
import com.example.data.KeyboardSettings
import com.example.data.MiniWindowTool
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun InkAndMathPanel(
    isMathMode: Boolean,
    controller: InputController,
    settings: KeyboardSettings,
    sessionInfo: InputSessionInfo,
    handwritingRecognizer: HandwritingRecognizer,
    aiRepository: KeyScribeAiRepository,
    historyRepository: HistoryRepository,
    modifier: Modifier = Modifier,
) {
    if (isMathMode) {
        MathSolverImePanel(
            controller = controller,
            settings = settings,
            sessionInfo = sessionInfo,
            handwritingRecognizer = handwritingRecognizer,
            aiRepository = aiRepository,
            historyRepository = historyRepository,
            modifier = modifier,
        )
        return
    }

    val palette = LocalKeyboardPalette.current
    val scope = rememberCoroutineScope()
    val modelState by handwritingRecognizer.modelState.collectAsState()

    val strokes = remember { mutableStateListOf<InkStrokeData>() }
    val activePoints = remember { mutableStateListOf<InkPoint>() }
    var canvasWidth by remember { mutableFloatStateOf(400f) }
    var canvasHeight by remember { mutableFloatStateOf(200f) }
    var stylusActive by remember { mutableStateOf(false) }

    var candidates by remember { mutableStateOf<List<String>>(emptyList()) }
    var isRecognizing by remember { mutableStateOf(false) }
    var inkError by remember { mutableStateOf<String?>(null) }

    var mathSolution by remember { mutableStateOf<MathSolutionResult?>(null) }
    var isSolvingMath by remember { mutableStateOf(false) }
    var mathError by remember { mutableStateOf<String?>(null) }
    var showSteps by remember { mutableStateOf(false) }

    // Lazily trigger Digital Ink model only when user explicitly taps download in Settings
    // or starts recognizing strokes — never downloads silently on empty open.
    LaunchedEffect(strokes.size, isMathMode, settings.handwritingLanguageTag) {
        if (isMathMode || strokes.isEmpty()) {
            if (strokes.isEmpty()) candidates = emptyList()
            return@LaunchedEffect
        }
        delay(550)
        isRecognizing = true
        inkError = null
        try {
            val found = handwritingRecognizer.recognizeStrokes(
                strokes = strokes.toList(),
                canvasWidth = canvasWidth,
                canvasHeight = canvasHeight,
                languageTag = com.example.data.shortLanguageCode(settings.handwritingLanguageTag),
                preContext = controller.getSelectedOrSurroundingText(),
            )
            candidates = found
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            inkError = e.localizedMessage ?: "Handwriting recognition failed"
        } finally {
            isRecognizing = false
        }
    }

    fun solveMessyMath() {
        if (strokes.isEmpty()) return
        if (!settings.onlineAiEnabled) {
            mathError = "Offline-First mode is active. Turn on Online AI in Settings to solve handwriting with Gemini."
            return
        }
        val bitmap = renderStrokesToBitmap(strokes.toList()) ?: return
        isSolvingMath = true
        mathError = null
        mathSolution = null
        showSteps = false
        ImeEventBus.updateMiniWindow {
            it.copy(
                activeTool = MiniWindowTool.MATH,
                isBusy = true,
                statusMessage = "Solving equation…",
                errorMessage = null,
            )
        }
        scope.launch {
            try {
                val solved = aiRepository.solveHandwrittenMath(bitmap)
                mathSolution = solved
                ImeEventBus.updateMiniWindow {
                    it.copy(
                        activeTool = MiniWindowTool.MATH,
                        isBusy = false,
                        mathEquation = solved.recognizedEquation,
                        mathAnswer = solved.finalAnswer,
                        mathSteps = solved.steps,
                        statusMessage = "Solved",
                        errorMessage = null,
                    )
                }
                if (!sessionInfo.isPasswordField && !sessionInfo.isIncognitoField && !settings.incognitoMode) {
                    val stepsText = solved.steps.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
                    historyRepository.save(
                        type = HistoryType.MATH_SOLVE,
                        title = solved.recognizedEquation,
                        content = "${solved.recognizedEquation}  →  ${solved.finalAnswer}",
                        secondaryText = stepsText,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                mathError = "Math solver timed out. Please try again."
                ImeEventBus.updateMiniWindow { it.copy(isBusy = false, errorMessage = mathError) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mathError = e.localizedMessage ?: "Could not solve equation."
                ImeEventBus.updateMiniWindow { it.copy(isBusy = false, errorMessage = mathError) }
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
                isSolvingMath = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Candidate / Status Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (!isMathMode) {
                val activeHwLangs = settings.activeLanguages
                    .map { com.example.data.shortLanguageCode(it) }
                    .distinct()
                    .ifEmpty { listOf("en") }
                activeHwLangs.forEach { code ->
                    val selected = code == com.example.data.shortLanguageCode(settings.handwritingLanguageTag)
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) palette.accent.copy(alpha = 0.22f) else palette.keySpecial)
                            .border(
                                0.75.dp,
                                if (selected) palette.accent else palette.border,
                                RoundedCornerShape(8.dp),
                            )
                            .clickable { controller.onSelectHandwritingLanguage(code) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("ime_ink_lang_$code"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = code.uppercase(),
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) palette.accent else palette.keySubText,
                        )
                    }
                }
                when {
                    isRecognizing -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = palette.accent,
                        )
                        Text(
                            text = "Reading ink...",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = palette.keySubText,
                        )
                    }
                    modelState is InkModelState.Downloading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = palette.accent,
                        )
                        Text(
                            text = "Downloading ${settings.handwritingLanguageTag} ink pack...",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = palette.keySubText,
                        )
                    }
                    candidates.isNotEmpty() -> {
                        candidates.forEachIndexed { idx, cand ->
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (idx == 0) palette.accent.copy(alpha = 0.22f)
                                        else palette.keySpecial
                                    )
                                    .border(
                                        1.dp,
                                        if (idx == 0) palette.accent else palette.border,
                                        RoundedCornerShape(10.dp),
                                    )
                                    .clickable {
                                        controller.commitText("$cand ")
                                        if (!sessionInfo.isPasswordField && !sessionInfo.isIncognitoField && !settings.incognitoMode) {
                                            scope.launch {
                                                historyRepository.save(HistoryType.HANDWRITING, "Ink", cand)
                                            }
                                        }
                                        strokes.clear()
                                        candidates = emptyList()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = cand,
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Medium,
                                    color = if (idx == 0) palette.accent else palette.keyText,
                                )
                            }
                        }
                    }
                    inkError != null -> {
                        Text(
                            text = inkError.orEmpty(),
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    modelState is InkModelState.Error -> {
                        Text(
                            text = (modelState as InkModelState.Error).message,
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Filled.Draw,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (stylusActive) "Stylus active · write naturally" else "Write with finger or stylus",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = palette.keySubText,
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = Icons.Filled.Functions,
                    contentDescription = null,
                    tint = palette.accentMath,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (isSolvingMath) {
                        "Decoding messy math with AI..."
                    } else {
                        "Messy Math AI · Write fractions, x², √, ∫"
                    },
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = if (isSolvingMath) palette.accentMath else palette.keySubText,
                )
            }
        }

        // Drawing Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (mathSolution != null) 128.dp else 156.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.canvasBg)
                .border(
                    width = 1.dp,
                    color = if (isMathMode) palette.accentMath.copy(alpha = 0.55f) else palette.accent.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(16.dp),
                )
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
                            if (isStylus) stylusActive = true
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
                .testTag(if (isMathMode) "math_ink_canvas" else "handwriting_ink_canvas"),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (isMathMode) {
                    val spacing = 22.dp.toPx()
                    val cols = (size.width / spacing).toInt()
                    val rows = (size.height / spacing).toInt()
                    for (c in 1 until cols) {
                        for (r in 1 until rows) {
                            drawCircle(
                                color = palette.canvasGrid,
                                radius = 1.4.dp.toPx(),
                                center = Offset(c * spacing, r * spacing),
                            )
                        }
                    }
                } else {
                    val lineY1 = size.height * 0.35f
                    val lineY2 = size.height * 0.72f
                    drawLine(
                        color = palette.canvasGrid.copy(alpha = 0.65f),
                        start = Offset(16.dp.toPx(), lineY1),
                        end = Offset(size.width - 16.dp.toPx(), lineY1),
                        strokeWidth = 1.dp.toPx(),
                    )
                    drawLine(
                        color = palette.accent.copy(alpha = 0.28f),
                        start = Offset(16.dp.toPx(), lineY2),
                        end = Offset(size.width - 16.dp.toPx(), lineY2),
                        strokeWidth = 1.4.dp.toPx(),
                    )
                }

                val strokeColor = if (isMathMode) palette.accentMath else palette.inkStroke
                val drawStyle = Stroke(
                    width = if (isMathMode) 4.dp.toPx() else 3.6.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
                for (stroke in strokes) {
                    drawPath(buildPreviewPath(stroke.points), strokeColor, style = drawStyle)
                }
                if (activePoints.isNotEmpty()) {
                    drawPath(buildPreviewPath(activePoints), strokeColor, style = drawStyle)
                }
            }

            if (strokes.isEmpty() && activePoints.isEmpty()) {
                Text(
                    text = if (isMathMode) "e.g.  2x² + 5x - 3 = 0" else "Sketch words here",
                    fontFamily = if (isMathMode) MonoFontFamily else DisplayFontFamily,
                    fontSize = 14.sp,
                    color = palette.keySubText.copy(alpha = 0.4f),
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }

        // Math result preview card when solved
        AnimatedVisibility(visible = mathError != null) {
            Text(
                text = mathError.orEmpty(),
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(10.dp),
            )
        }

        AnimatedVisibility(visible = isMathMode && mathSolution != null) {
            mathSolution?.let { sol ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.toolbarBackground)
                        .border(1.dp, palette.accentMath.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sol.recognizedEquation,
                                fontFamily = MonoFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.keyText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Ans: ${sol.finalAnswer}",
                                fontFamily = MonoFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accentMath,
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
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showSteps = !showSteps }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                    }

                    AnimatedVisibility(visible = showSteps) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 84.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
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

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MiniInsertPill("Insert Eq") { controller.commitText(sol.recognizedEquation) }
                        MiniInsertPill("Insert Ans", highlight = true) { controller.commitText(sol.finalAnswer) }
                        if (sol.steps.isNotEmpty()) {
                            MiniInsertPill("Insert Steps") {
                                val full = buildString {
                                    appendLine(sol.recognizedEquation)
                                    sol.steps.forEachIndexed { i, s -> appendLine("${i + 1}. $s") }
                                    append("Answer: ${sol.finalAnswer}")
                                }
                                controller.commitText(full)
                            }
                        }
                    }
                }
            }
        }

        // Control Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = {
                    if (strokes.isNotEmpty()) {
                        strokes.removeAt(strokes.lastIndex)
                    }
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.keySpecial),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Undo stroke",
                    tint = palette.keyText,
                    modifier = Modifier.size(18.dp),
                )
            }

            IconButton(
                onClick = {
                    strokes.clear()
                    activePoints.clear()
                    candidates = emptyList()
                    mathSolution = null
                    mathError = null
                    inkError = null
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.keySpecial),
            ) {
                Icon(
                    Icons.Filled.Clear,
                    contentDescription = "Clear canvas",
                    tint = palette.keyText,
                    modifier = Modifier.size(18.dp),
                )
            }

            if (isMathMode) {
                IconButton(
                    onClick = { controller.requestPickPhotoForOcr() },
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.keySpecial),
                ) {
                    Icon(
                        Icons.Filled.DocumentScanner,
                        contentDescription = "Scan math photo",
                        tint = palette.keyText,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (strokes.isNotEmpty() && !isSolvingMath) palette.accentMath
                            else palette.keySpecial
                        )
                        .clickable(enabled = strokes.isNotEmpty() && !isSolvingMath) { solveMessyMath() }
                        .padding(horizontal = 16.dp)
                        .testTag("ime_solve_math_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isSolvingMath) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = palette.keyText,
                            )
                        } else {
                            Icon(
                                Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = if (strokes.isNotEmpty()) MaterialTheme.colorScheme.onSecondary else palette.keySubText,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = if (isSolvingMath) "Solving..." else "Solve",
                            fontFamily = DisplayFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (strokes.isNotEmpty() && !isSolvingMath) {
                                MaterialTheme.colorScheme.onSecondary
                            } else {
                                palette.keySubText
                            },
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { controller.commitText(" ") },
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.keySpecial),
                ) {
                    Icon(
                        Icons.Filled.SpaceBar,
                        contentDescription = "Space",
                        tint = palette.keyText,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = { controller.deleteBackward(1) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.keySpecial),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "Backspace",
                        tint = palette.keyText,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniInsertPill(
    label: String,
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlight) palette.accentMath else palette.keySpecial)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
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
