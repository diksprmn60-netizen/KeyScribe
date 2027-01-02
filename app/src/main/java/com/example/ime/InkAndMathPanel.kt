package com.example.ime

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Draw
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.HandwritingRecognizer
import com.example.ai.InkModelState
import com.example.ai.InkPoint
import com.example.ai.InkStrokeData
import com.example.ai.KeyScribeAiRepository
import com.example.ai.buildPreviewPath
import com.example.data.HistoryRepository
import com.example.data.HistoryType
import com.example.data.KeyboardSettings
import com.example.data.shortLanguageCode
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Dispatcher panel for Ink Handwriting & Offline Math Solver.
 * Math mode delegates immediately to [MathSolverImePanel]; handwriting mode
 * uses on-device ML Kit Digital Ink recognition with stylus/finger support.
 */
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

    // Lazily trigger Digital Ink recognition only after user draws strokes.
    LaunchedEffect(strokes.size, settings.handwritingLanguageTag) {
        if (strokes.isEmpty()) {
            candidates = emptyList()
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
                languageTag = shortLanguageCode(settings.handwritingLanguageTag),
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

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Language selector + candidate / status strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val activeHwLangs = settings.activeLanguages
                    .map(::shortLanguageCode)
                    .distinct()
                    .ifEmpty { listOf("en") }
                activeHwLangs.forEach { code ->
                    val selected = code == shortLanguageCode(settings.handwritingLanguageTag)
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
                            .padding(horizontal = 10.dp, vertical = 4.dp)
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
            }

            // Drawing Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.canvasBg)
                    .border(
                        width = 1.dp,
                        color = palette.accent.copy(alpha = 0.45f),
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
                    .testTag("handwriting_ink_canvas"),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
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

                    val drawStyle = Stroke(
                        width = 3.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    )
                    for (stroke in strokes) {
                        drawPath(buildPreviewPath(stroke.points), palette.inkStroke, style = drawStyle)
                    }
                    if (activePoints.isNotEmpty()) {
                        drawPath(buildPreviewPath(activePoints), palette.inkStroke, style = drawStyle)
                    }
                }

                if (strokes.isEmpty() && activePoints.isEmpty()) {
                    Text(
                        text = "Sketch words here",
                        fontFamily = DisplayFontFamily,
                        fontSize = 14.sp,
                        color = palette.keySubText.copy(alpha = 0.4f),
                        modifier = Modifier.align(Alignment.Center),
                    )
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
                        .background(palette.keySpecial)
                        .testTag("ink_undo_btn"),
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
                        inkError = null
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.keySpecial)
                        .testTag("ink_clear_btn"),
                ) {
                    Icon(
                        Icons.Filled.Clear,
                        contentDescription = "Clear canvas",
                        tint = palette.keyText,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                IconButton(
                    onClick = { controller.commitText(" ") },
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.keySpecial)
                        .testTag("ink_space_btn"),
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
                        .background(palette.keySpecial)
                        .testTag("ink_backspace_btn"),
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
