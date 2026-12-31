package com.example.scanner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import java.io.File
import kotlin.math.max

/**
 * Interactive Magic Eraser brush editor to paint away fingers, stains, or creases.
 */
@Composable
fun MagicEraserEditorPane(
    page: ScannedPage,
    isApplying: Boolean,
    onCancel: () -> Unit,
    onApply: (List<MagicEraserStroke>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strokes = remember(page.id) { mutableStateListOf<MagicEraserStroke>().apply { addAll(page.eraserStrokes) } }
    val redoStack = remember(page.id) { mutableStateListOf<MagicEraserStroke>() }
    var activePoints by remember { mutableStateOf<List<NormPoint>>(emptyList()) }
    var brushRadiusFrac by remember { mutableFloatStateOf(0.036f) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF070C17))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onCancel) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cancel magic eraser", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Magic Eraser",
                    fontFamily = DisplayFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = "Brush over fingers, stains, or margin creases",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = Color(0xFF94A3B8),
                )
            }
            IconButton(
                onClick = {
                    if (strokes.isNotEmpty()) {
                        redoStack.add(strokes.removeAt(strokes.lastIndex))
                    }
                },
                enabled = strokes.isNotEmpty(),
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo stroke", tint = if (strokes.isNotEmpty()) Color.White else Color(0x55FFFFFF))
            }
            IconButton(
                onClick = {
                    if (redoStack.isNotEmpty()) {
                        strokes.add(redoStack.removeAt(redoStack.lastIndex))
                    }
                },
                enabled = redoStack.isNotEmpty(),
            ) {
                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo stroke", tint = if (redoStack.isNotEmpty()) Color.White else Color(0x55FFFFFF))
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black),
        ) {
            val areaW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val areaH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            AsyncImage(
                model = File(page.processedPath),
                contentDescription = "Page to clean with magic eraser",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(brushRadiusFrac, areaW, areaH) {
                        detectDragGestures(
                            onDragStart = { start ->
                                redoStack.clear()
                                activePoints = listOf(
                                    NormPoint(
                                        (start.x / areaW).coerceIn(0f, 1f),
                                        (start.y / areaH).coerceIn(0f, 1f),
                                    )
                                )
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                activePoints = activePoints + NormPoint(
                                    (change.position.x / areaW).coerceIn(0f, 1f),
                                    (change.position.y / areaH).coerceIn(0f, 1f),
                                )
                            },
                            onDragEnd = {
                                if (activePoints.isNotEmpty()) {
                                    strokes.add(MagicEraserStroke(activePoints, brushRadiusFrac))
                                    activePoints = emptyList()
                                }
                            },
                            onDragCancel = { activePoints = emptyList() },
                        )
                    },
            ) {
                val maxDim = max(size.width, size.height)
                fun drawEraserPreview(stroke: MagicEraserStroke) {
                    val r = stroke.brushRadiusFrac * maxDim
                    stroke.points.forEach { pt ->
                        drawCircle(
                            color = Color(0xAA38BDF8),
                            radius = r,
                            center = Offset(pt.x * size.width, pt.y * size.height),
                        )
                    }
                }
                strokes.forEach(::drawEraserPreview)
                if (activePoints.isNotEmpty()) {
                    drawEraserPreview(MagicEraserStroke(activePoints, brushRadiusFrac))
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
            Text("Brush", fontFamily = MonoFontFamily, fontSize = 11.sp, color = Color.White)
            Slider(
                value = brushRadiusFrac,
                onValueChange = { brushRadiusFrac = it },
                valueRange = 0.015f..0.085f,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = {
                    strokes.clear()
                    redoStack.clear()
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Clear", color = Color.White, fontSize = 12.sp)
            }
        }

        Button(
            onClick = { onApply(strokes.toList()) },
            enabled = !isApplying,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("magic_eraser_apply_btn"),
        ) {
            if (isApplying) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
            } else {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isApplying) "Erasing…" else "Apply Magic Eraser")
        }
    }
}

/**
 * Built-in markup editor supporting:
 * - Pen drawing
 * - Translucent Highlighter
 * - Permanent Redaction Box (strips pixels AND intersecting OCR text on export!)
 * - Reusable Drawable Signature Stamp placement & scaling
 */
@Composable
fun MarkupAndSignatureEditorPane(
    page: ScannedPage,
    savedSignatures: List<SavedSignature>,
    onCreateSignature: (SavedSignature) -> Unit,
    onDeleteSignature: (String) -> Unit,
    onCancel: () -> Unit,
    onApply: (List<MarkupStroke>, List<RedactionRect>, List<PlacedSignature>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeTool by remember { mutableStateOf(MarkupTool.PEN) }
    var penColor by remember { mutableStateOf(0xFF1E293BL) }
    var highlightColor by remember { mutableStateOf(0xFFFDE047L) }

    val markupStrokes = remember(page.id) { mutableStateListOf<MarkupStroke>().apply { addAll(page.markupStrokes) } }
    val redactions = remember(page.id) { mutableStateListOf<RedactionRect>().apply { addAll(page.redactions) } }
    val placedSignatures = remember(page.id) { mutableStateListOf<PlacedSignature>().apply { addAll(page.placedSignatures) } }

    var activePoints by remember { mutableStateOf<List<NormPoint>>(emptyList()) }
    var activeRedaction by remember { mutableStateOf<RedactionRect?>(null) }
    var selectedSigId by remember { mutableStateOf<String?>(placedSignatures.lastOrNull()?.id) }
    var showSignaturePad by remember { mutableStateOf(false) }

    val sigMap = remember(savedSignatures) { savedSignatures.associateBy { it.id } }

    if (showSignaturePad) {
        SignaturePadDialog(
            onDismiss = { showSignaturePad = false },
            onSave = { newSig ->
                onCreateSignature(newSig)
                val placed = PlacedSignature(signatureId = newSig.id)
                placedSignatures.add(placed)
                selectedSigId = placed.id
                activeTool = MarkupTool.SIGNATURE
                showSignaturePad = false
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF070C17))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onCancel) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cancel markup", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Markup & Sign",
                    fontFamily = DisplayFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = when (activeTool) {
                        MarkupTool.PEN -> "Draw notes or fill forms"
                        MarkupTool.HIGHLIGHTER -> "Highlight important lines"
                        MarkupTool.REDACT -> "Drag box to permanently blackout & strip OCR"
                        MarkupTool.SIGNATURE -> "Drag stamp to move · Adjust size below"
                    },
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    color = Color(0xFF94A3B8),
                )
            }
            IconButton(
                onClick = {
                    when (activeTool) {
                        MarkupTool.REDACT -> if (redactions.isNotEmpty()) redactions.removeAt(redactions.lastIndex)
                        MarkupTool.SIGNATURE -> if (placedSignatures.isNotEmpty()) placedSignatures.removeAt(placedSignatures.lastIndex)
                        else -> if (markupStrokes.isNotEmpty()) markupStrokes.removeAt(markupStrokes.lastIndex)
                    }
                },
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo last mark", tint = Color.White)
            }
        }

        // Tool Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MarkupTool.entries.forEach { tool ->
                val selected = activeTool == tool
                val icon = when (tool) {
                    MarkupTool.PEN -> Icons.Filled.Edit
                    MarkupTool.HIGHLIGHTER -> Icons.Filled.BorderColor
                    MarkupTool.REDACT -> Icons.Filled.VisibilityOff
                    MarkupTool.SIGNATURE -> Icons.Filled.Draw
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) Color(0xFF38BDF8) else Color(0x22FFFFFF))
                        .clickable {
                            activeTool = tool
                            if (tool == MarkupTool.SIGNATURE && savedSignatures.isEmpty()) {
                                showSignaturePad = true
                            }
                        }
                        .padding(horizontal = 12.dp)
                        .testTag("markup_tool_${tool.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        icon,
                        contentDescription = tool.label,
                        tint = if (selected) Color(0xFF04131D) else Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = tool.label,
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Color(0xFF04131D) else Color.White,
                    )
                }
            }
        }

        // Interactive Markup Canvas
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black),
        ) {
            val areaW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val areaH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            AsyncImage(
                model = File(page.processedPath),
                contentDescription = "Page markup preview",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(activeTool, penColor, highlightColor, selectedSigId, areaW, areaH) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val nx = (start.x / areaW).coerceIn(0f, 1f)
                                val ny = (start.y / areaH).coerceIn(0f, 1f)
                                when (activeTool) {
                                    MarkupTool.PEN, MarkupTool.HIGHLIGHTER -> {
                                        activePoints = listOf(NormPoint(nx, ny))
                                    }
                                    MarkupTool.REDACT -> {
                                        activeRedaction = RedactionRect(nx, ny, nx, ny)
                                    }
                                    MarkupTool.SIGNATURE -> {
                                        val hit = placedSignatures.lastOrNull { s ->
                                            kotlin.math.abs(s.centerX - nx) < s.widthFrac * 0.65f &&
                                                kotlin.math.abs(s.centerY - ny) < s.widthFrac * 0.35f
                                        }
                                        selectedSigId = hit?.id ?: placedSignatures.lastOrNull()?.id
                                    }
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val nx = (change.position.x / areaW).coerceIn(0f, 1f)
                                val ny = (change.position.y / areaH).coerceIn(0f, 1f)
                                when (activeTool) {
                                    MarkupTool.PEN, MarkupTool.HIGHLIGHTER -> {
                                        activePoints = activePoints + NormPoint(nx, ny)
                                    }
                                    MarkupTool.REDACT -> {
                                        activeRedaction = activeRedaction?.copy(right = nx, bottom = ny)
                                    }
                                    MarkupTool.SIGNATURE -> {
                                        val targetId = selectedSigId ?: return@detectDragGestures
                                        val idx = placedSignatures.indexOfFirst { it.id == targetId }
                                        if (idx >= 0) {
                                            val cur = placedSignatures[idx]
                                            placedSignatures[idx] = cur.copy(
                                                centerX = (cur.centerX + dragAmount.x / areaW).coerceIn(0.05f, 0.95f),
                                                centerY = (cur.centerY + dragAmount.y / areaH).coerceIn(0.05f, 0.95f),
                                            )
                                        }
                                    }
                                }
                            },
                            onDragEnd = {
                                when (activeTool) {
                                    MarkupTool.PEN -> if (activePoints.size >= 2) {
                                        markupStrokes.add(
                                            MarkupStroke(activePoints, penColor, widthFrac = 0.008f, isHighlighter = false)
                                        )
                                    }
                                    MarkupTool.HIGHLIGHTER -> if (activePoints.size >= 2) {
                                        markupStrokes.add(
                                            MarkupStroke(activePoints, highlightColor, widthFrac = 0.040f, isHighlighter = true)
                                        )
                                    }
                                    MarkupTool.REDACT -> activeRedaction?.normalized()?.let { r ->
                                        if (r.right - r.left > 0.015f && r.bottom - r.top > 0.01f) {
                                            redactions.add(r)
                                        }
                                    }
                                    MarkupTool.SIGNATURE -> Unit
                                }
                                activePoints = emptyList()
                                activeRedaction = null
                            },
                            onDragCancel = {
                                activePoints = emptyList()
                                activeRedaction = null
                            },
                        )
                    },
            ) {
                val minDim = minOf(size.width, size.height)
                fun drawStroke(s: MarkupStroke) {
                    if (s.points.size < 2) return
                    val base = Color(s.colorArgb.toInt())
                    val path = Path().apply {
                        moveTo(s.points.first().x * size.width, s.points.first().y * size.height)
                        for (i in 1 until s.points.size) {
                            lineTo(s.points[i].x * size.width, s.points[i].y * size.height)
                        }
                    }
                    drawPath(
                        path = path,
                        color = if (s.isHighlighter) base.copy(alpha = 0.42f) else base,
                        style = Stroke(
                            width = (s.widthFrac * minDim).coerceAtLeast(3f),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }

                markupStrokes.filter { it.isHighlighter }.forEach(::drawStroke)
                markupStrokes.filterNot { it.isHighlighter }.forEach(::drawStroke)

                if (activePoints.size >= 2) {
                    val isHi = activeTool == MarkupTool.HIGHLIGHTER
                    drawStroke(
                        MarkupStroke(
                            points = activePoints,
                            colorArgb = if (isHi) highlightColor else penColor,
                            widthFrac = if (isHi) 0.040f else 0.008f,
                            isHighlighter = isHi,
                        )
                    )
                }

                placedSignatures.forEach { placed ->
                    val sig = sigMap[placed.signatureId] ?: return@forEach
                    val stampW = placed.widthFrac * size.width
                    val stampH = stampW * 0.42f
                    val cx = placed.centerX * size.width
                    val cy = placed.centerY * size.height
                    if (placed.id == selectedSigId && activeTool == MarkupTool.SIGNATURE) {
                        drawRect(
                            color = Color(0xFF38BDF8),
                            topLeft = Offset(cx - stampW / 2f, cy - stampH / 2f),
                            size = Size(stampW, stampH),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                    sig.strokes.forEach { pts ->
                        if (pts.size < 2) return@forEach
                        val path = Path().apply {
                            moveTo(cx + (pts.first().x - 0.5f) * stampW, cy + (pts.first().y - 0.5f) * stampH)
                            for (i in 1 until pts.size) {
                                lineTo(cx + (pts[i].x - 0.5f) * stampW, cy + (pts[i].y - 0.5f) * stampH)
                            }
                        }
                        drawPath(
                            path = path,
                            color = Color(sig.colorArgb.toInt()),
                            style = Stroke(
                                width = (stampW * 0.022f).coerceAtLeast(2.5f),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                    }
                }

                redactions.forEach { raw ->
                    val r = raw.normalized()
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(r.left * size.width, r.top * size.height),
                        size = Size((r.right - r.left) * size.width, (r.bottom - r.top) * size.height),
                    )
                }
                activeRedaction?.normalized()?.let { r ->
                    drawRect(
                        color = Color(0xCC000000),
                        topLeft = Offset(r.left * size.width, r.top * size.height),
                        size = Size((r.right - r.left) * size.width, (r.bottom - r.top) * size.height),
                    )
                }
            }
        }

        // Contextual Tool Controls (Colors or Signature Library/Size)
        when (activeTool) {
            MarkupTool.PEN -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Ink", fontFamily = MonoFontFamily, fontSize = 11.sp, color = Color.White)
                    listOf(0xFF0F172AL, 0xFF1D4ED8L, 0xFFDC2626L, 0xFF15803DL).forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { penColor = c },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(c.toInt()))
                                    .border(if (penColor == c) 3.dp else 1.dp, Color.White, CircleShape),
                            )
                        }
                    }
                }
            }
            MarkupTool.HIGHLIGHTER -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Glow", fontFamily = MonoFontFamily, fontSize = 11.sp, color = Color.White)
                    listOf(0xFFFDE047L, 0xFF38BDF8L, 0xFF4ADE80L, 0xFFF472B6L).forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { highlightColor = c },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(c.toInt()))
                                    .border(if (highlightColor == c) 3.dp else 1.dp, Color.White, CircleShape),
                            )
                        }
                    }
                }
            }
            MarkupTool.SIGNATURE -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = { showSignaturePad = true },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("new_signature_btn"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Draw New", color = Color.White, fontSize = 12.sp)
                        }
                        savedSignatures.forEachIndexed { idx, sig ->
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x22FFFFFF))
                                    .clickable {
                                        val placed = PlacedSignature(signatureId = sig.id)
                                        placedSignatures.add(placed)
                                        selectedSigId = placed.id
                                    }
                                    .padding(start = 10.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Sig ${idx + 1}", fontFamily = MonoFontFamily, fontSize = 11.sp, color = Color.White)
                                IconButton(onClick = {
                                    placedSignatures.removeAll { it.signatureId == sig.id }
                                    onDeleteSignature(sig.id)
                                }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete saved signature", tint = Color(0xFF94A3B8), modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                    val selIdx = placedSignatures.indexOfFirst { it.id == selectedSigId }
                    if (selIdx >= 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Size", fontFamily = MonoFontFamily, fontSize = 11.sp, color = Color.White)
                            Slider(
                                value = placedSignatures[selIdx].widthFrac,
                                onValueChange = { nextW ->
                                    placedSignatures[selIdx] = placedSignatures[selIdx].copy(widthFrac = nextW)
                                },
                                valueRange = 0.14f..0.68f,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = {
                                placedSignatures.removeAt(selIdx)
                                selectedSigId = placedSignatures.lastOrNull()?.id
                            }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove stamp", tint = Color(0xFFF87171))
                            }
                        }
                    }
                }
            }
            MarkupTool.REDACT -> {
                Text(
                    text = "${redactions.size} redaction box(es) · Masked text will be stripped from PDF/DOCX/TXT exports.",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = Color(0xFFFBBF24),
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        Button(
            onClick = { onApply(markupStrokes.toList(), redactions.toList(), placedSignatures.toList()) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("markup_apply_btn"),
        ) {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Save Markup & Signatures")
        }
    }
}

@Composable
private fun SignaturePadDialog(
    onDismiss: () -> Unit,
    onSave: (SavedSignature) -> Unit,
) {
    val strokes = remember { mutableStateListOf<List<NormPoint>>() }
    var activePoints by remember { mutableStateOf<List<NormPoint>>(emptyList()) }
    var inkColor by remember { mutableStateOf(0xFF0F172AL) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Draw Your Signature",
                        fontFamily = DisplayFontFamily,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close signature pad")
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
                ) {
                    val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(w, h) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        activePoints = listOf(
                                            NormPoint((start.x / w).coerceIn(0f, 1f), (start.y / h).coerceIn(0f, 1f))
                                        )
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        activePoints = activePoints + NormPoint(
                                            (change.position.x / w).coerceIn(0f, 1f),
                                            (change.position.y / h).coerceIn(0f, 1f),
                                        )
                                    },
                                    onDragEnd = {
                                        if (activePoints.size >= 2) {
                                            strokes.add(activePoints)
                                        }
                                        activePoints = emptyList()
                                    },
                                    onDragCancel = { activePoints = emptyList() },
                                )
                            },
                    ) {
                        // Subtle signing guide line
                        drawLine(
                            color = Color(0xFFE2E8F0),
                            start = Offset(24.dp.toPx(), size.height * 0.78f),
                            end = Offset(size.width - 24.dp.toPx(), size.height * 0.78f),
                            strokeWidth = 1.5.dp.toPx(),
                        )
                        val color = Color(inkColor.toInt())
                        fun drawList(pts: List<NormPoint>) {
                            if (pts.size < 2) return
                            val path = Path().apply {
                                moveTo(pts.first().x * size.width, pts.first().y * size.height)
                                for (i in 1 until pts.size) {
                                    lineTo(pts[i].x * size.width, pts[i].y * size.height)
                                }
                            }
                            drawPath(
                                path,
                                color,
                                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                        strokes.forEach(::drawList)
                        if (activePoints.isNotEmpty()) drawList(activePoints)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0xFF0F172AL, 0xFF1D4ED8L).forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { inkColor = c },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(c.toInt()))
                                    .border(if (inkColor == c) 3.dp else 1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    OutlinedButton(
                        onClick = { strokes.clear() },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Clear")
                    }
                    Button(
                        onClick = {
                            if (strokes.isNotEmpty()) {
                                onSave(SavedSignature(strokes = strokes.toList(), colorArgb = inkColor))
                            }
                        },
                        enabled = strokes.isNotEmpty(),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("signature_pad_save_btn"),
                    ) {
                        Text("Save Stamp")
                    }
                }
            }
        }
    }
}
