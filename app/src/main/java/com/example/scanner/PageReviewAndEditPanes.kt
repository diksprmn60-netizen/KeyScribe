package com.example.scanner

import android.graphics.PointF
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import coil.compose.AsyncImage
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import java.io.File
import kotlin.math.hypot

@Composable
fun PageReviewPane(
    pages: List<ScannedPage>,
    selectedIndex: Int,
    activeMode: ScanMode,
    activeOcrLabel: String = "Latin Built-In",
    isBusy: Boolean,
    statusMessage: String?,
    onSelectPage: (Int) -> Unit,
    onRetakeCurrent: () -> Unit,
    onAddPage: () -> Unit,
    onEditCurrent: () -> Unit,
    onOpenMagicEraser: () -> Unit,
    onOpenMarkupSign: () -> Unit,
    onOpenOfflineModels: () -> Unit,
    onRotateCurrent: () -> Unit,
    onDeleteCurrent: () -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onRunOcr: () -> Unit,
    onRunHandwriting: () -> Unit,
    onAnalyzeLayoutAi: () -> Unit = {},
    onExportPdf: () -> Unit,
    onSaveImage: () -> Unit,
    onShareCurrent: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val page = pages.getOrNull(selectedIndex) ?: pages.firstOrNull()
    var showTextOverlay by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF070C17))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Page ${selectedIndex + 1} of ${pages.size}",
                    fontFamily = DisplayFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = "${page?.filter?.label ?: "Shadow-Free"} · OCR: $activeOcrLabel",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = Color(0xFF94A3B8),
                )
            }
            IconButton(onClick = onShareCurrent, enabled = page != null && !isBusy) {
                Icon(Icons.Filled.Share, contentDescription = "Share page", tint = Color.White)
            }
        }

        // Main Preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0F172A))
                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (page != null) {
                AsyncImage(
                    model = File(page.processedPath),
                    contentDescription = "Scanned page ${selectedIndex + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                )
                if (showTextOverlay && page.ocrLines.isNotEmpty()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                            .testTag("review_text_overlay_canvas"),
                    ) {
                        page.ocrLines.forEach { line ->
                            val x = line.left.coerceIn(0f, 1f) * size.width
                            val y = line.top.coerceIn(0f, 1f) * size.height
                            val w = ((line.right - line.left).coerceAtLeast(0.01f)) * size.width
                            val h = ((line.bottom - line.top).coerceAtLeast(0.01f)) * size.height
                            drawRect(
                                color = Color(0x4438BDF8),
                                topLeft = Offset(x, y),
                                size = androidx.compose.ui.geometry.Size(w, h),
                            )
                            drawRect(
                                color = Color(0xFF38BDF8),
                                topLeft = Offset(x, y),
                                size = androidx.compose.ui.geometry.Size(w, h),
                                style = Stroke(width = 1.5.dp.toPx()),
                            )
                        }
                    }
                }
                val layout = page.layoutAnalysis
                if (layout != null && (layout.hasStructuredData || layout.columnCount > 1)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xCC0F172A))
                            .border(1.dp, Color(0xFF38BDF8), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "${layout.source.badge} · ${layout.summaryNote.ifBlank { "${layout.tables.size} tbl · ${layout.charts.size} chart" }}",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = Color(0xFF7DD3FC),
                        )
                    }
                }
            }
            if (isBusy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xAA000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(color = Color(0xFF38BDF8))
                        Text(
                            text = statusMessage ?: "Processing…",
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            color = Color.White,
                        )
                    }
                }
            }
        }

        statusMessage?.takeIf { !isBusy }?.let { msg ->
            Text(
                text = msg,
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = Color(0xFF34D399),
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        // Page Edit Actions: Retake, Edit Crop/Filter, Rotate, Delete, Add Page
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ReviewActionChip("Crop", Icons.Filled.Crop, !isBusy, onEditCurrent)
            ReviewActionChip(
                label = if (showTextOverlay) "Hide Text" else "Text Layer",
                icon = Icons.Filled.DocumentScanner,
                enabled = !isBusy && (page?.ocrLines?.isNotEmpty() == true),
                onClick = { showTextOverlay = !showTextOverlay },
                highlight = showTextOverlay,
            )
            ReviewActionChip("Layout AI", Icons.Filled.AutoFixHigh, !isBusy && page != null, onAnalyzeLayoutAi, highlight = true)
            ReviewActionChip("Eraser", Icons.Filled.AutoFixHigh, !isBusy, onOpenMagicEraser)
            ReviewActionChip("Sign/Mark", Icons.Filled.Edit, !isBusy, onOpenMarkupSign, highlight = true)
            ReviewActionChip("AI Packs", Icons.Filled.OfflineBolt, !isBusy, onOpenOfflineModels)
            ReviewActionChip("Retake", Icons.Filled.Refresh, !isBusy, onRetakeCurrent)
            ReviewActionChip("Rotate", Icons.AutoMirrored.Filled.RotateRight, !isBusy, onRotateCurrent)
            ReviewActionChip("Add Page", Icons.Filled.AddAPhoto, !isBusy, onAddPage, highlight = true)
            if (selectedIndex > 0) {
                ReviewActionChip("Move L", Icons.AutoMirrored.Filled.ArrowBack, !isBusy, onClick = {
                    onMovePage(selectedIndex, selectedIndex - 1)
                })
            }
            if (selectedIndex < pages.lastIndex) {
                ReviewActionChip("Move R", Icons.AutoMirrored.Filled.ArrowForward, !isBusy, onClick = {
                    onMovePage(selectedIndex, selectedIndex + 1)
                })
            }
            ReviewActionChip("Delete", Icons.Filled.DeleteOutline, !isBusy, onDeleteCurrent)
        }

        // Multi-Page Thumbnail Strip
        if (pages.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pages.forEachIndexed { idx, p ->
                    val selected = idx == selectedIndex
                    Box(
                        modifier = Modifier
                            .size(width = 56.dp, height = 74.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) Color(0xFF38BDF8) else Color(0x44FFFFFF),
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { onSelectPage(idx) },
                    ) {
                        AsyncImage(
                            model = File(p.processedPath),
                            contentDescription = "Page ${idx + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(Color(0xAA000000))
                                .padding(vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${idx + 1}",
                                fontFamily = MonoFontFamily,
                                fontSize = 9.sp,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }

        // Output / Save Action Bar: OCR, Handwriting, PDF, Save Image
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onRunOcr,
                    enabled = !isBusy && pages.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("review_action_ocr"),
                ) {
                    Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Read OCR", fontSize = 12.sp)
                }
                Button(
                    onClick = onRunHandwriting,
                    enabled = !isBusy && pages.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("review_action_handwriting"),
                ) {
                    Icon(Icons.Filled.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Handwriting", fontSize = 12.sp)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onExportPdf,
                    enabled = !isBusy && pages.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("review_action_pdf"),
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Export PDF/DOCX", color = Color.White, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onSaveImage,
                    enabled = !isBusy && page != null,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("review_action_image"),
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Save Image", color = Color.White, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun CropAndFilterEditorPane(
    page: ScannedPage,
    isApplying: Boolean,
    onCancel: () -> Unit,
    onApply: (ScanQuad, ScanFilter, Int, Boolean, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var quad by remember(page.id) { mutableStateOf(page.quad) }
    var filter by remember(page.id) { mutableStateOf(page.filter) }
    var rotation by remember(page.id) { mutableStateOf(page.rotationDegrees) }
    var dewarpEnabled by remember(page.id) { mutableStateOf(page.dewarpEnabled) }
    var dewarpStrength by remember(page.id) { mutableStateOf(page.dewarpStrength) }
    var draggingCorner by remember { mutableStateOf<Int?>(null) }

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
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onCancel) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cancel edit", tint = Color.White)
            }
            Text(
                text = "Adjust Corners & Filter",
                fontFamily = DisplayFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            IconButton(
                onClick = { rotation = (rotation + 90) % 360 },
                modifier = Modifier.testTag("edit_rotate_btn"),
            ) {
                Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate 90 degrees", tint = Color.White)
            }
        }

        // Interactive 4-corner perspective crop canvas over raw photo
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
                model = File(page.rawPath),
                contentDescription = "Raw page to crop",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(areaW, areaH) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val corners = listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
                                val idx = corners.indices.minByOrNull { i ->
                                    hypot(corners[i].x * areaW - start.x, corners[i].y * areaH - start.y)
                                }
                                if (idx != null) {
                                    val d = hypot(corners[idx].x * areaW - start.x, corners[idx].y * areaH - start.y)
                                    draggingCorner = if (d < 120f) idx else null
                                }
                            },
                            onDragEnd = { draggingCorner = null },
                            onDragCancel = { draggingCorner = null },
                            onDrag = { change, _ ->
                                val idx = draggingCorner ?: return@detectDragGestures
                                change.consume()
                                val nx = (change.position.x / areaW).coerceIn(0.02f, 0.98f)
                                val ny = (change.position.y / areaH).coerceIn(0.02f, 0.98f)
                                val pt = PointF(nx, ny)
                                quad = when (idx) {
                                    0 -> quad.copy(topLeft = pt)
                                    1 -> quad.copy(topRight = pt)
                                    2 -> quad.copy(bottomRight = pt)
                                    else -> quad.copy(bottomLeft = pt)
                                }
                            },
                        )
                    },
            ) {
                val tl = Offset(quad.topLeft.x * size.width, quad.topLeft.y * size.height)
                val tr = Offset(quad.topRight.x * size.width, quad.topRight.y * size.height)
                val br = Offset(quad.bottomRight.x * size.width, quad.bottomRight.y * size.height)
                val bl = Offset(quad.bottomLeft.x * size.width, quad.bottomLeft.y * size.height)

                val path = Path().apply {
                    moveTo(tl.x, tl.y)
                    lineTo(tr.x, tr.y)
                    lineTo(br.x, br.y)
                    lineTo(bl.x, bl.y)
                    close()
                }
                drawPath(path, Color(0x2838BDF8))
                drawPath(
                    path,
                    Color(0xFF38BDF8),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                listOf(tl, tr, br, bl).forEachIndexed { i, pt ->
                    val active = draggingCorner == i
                    drawCircle(
                        color = if (active) Color(0xFF34D399) else Color.White,
                        radius = if (active) 16.dp.toPx() else 12.dp.toPx(),
                        center = pt,
                    )
                    drawCircle(
                        color = Color(0xFF04131D),
                        radius = 5.dp.toPx(),
                        center = pt,
                    )
                }
            }
        }

        // Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ScanFilter.entries.forEach { f ->
                val selected = filter == f
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) Color(0xFF38BDF8) else Color(0x22FFFFFF))
                        .clickable { filter = f }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = f.label,
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Color(0xFF04131D) else Color.White,
                    )
                }
            }
        }

        // Book Page De-warp Toggle + Intensity Slider
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0x18FFFFFF))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Book De-warp",
                fontFamily = DisplayFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Switch(
                checked = dewarpEnabled,
                onCheckedChange = { dewarpEnabled = it },
                modifier = Modifier.testTag("edit_dewarp_toggle"),
            )
            if (dewarpEnabled) {
                Slider(
                    value = dewarpStrength,
                    onValueChange = { dewarpStrength = it },
                    valueRange = 0.2f..1.0f,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "Flattens curved pages",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = Color(0xFF94A3B8),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = { quad = ScanQuad.DEFAULT },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Full Frame", color = Color.White, fontSize = 12.sp)
            }
            Button(
                onClick = { onApply(quad, filter, rotation, dewarpEnabled, dewarpStrength) },
                enabled = !isApplying,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("edit_apply_btn"),
            ) {
                if (isApplying) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
                } else {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isApplying) "Applying…" else "Apply Changes")
            }
        }
    }
}

@Composable
private fun ReviewActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    highlight: Boolean = false,
) {
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlight) Color(0x3338BDF8) else Color(0x22FFFFFF))
            .border(
                1.dp,
                if (highlight) Color(0xFF38BDF8) else Color(0x33FFFFFF),
                RoundedCornerShape(12.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (highlight) Color(0xFF38BDF8) else Color.White,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) Color(0xFF38BDF8) else Color.White,
        )
    }
}
