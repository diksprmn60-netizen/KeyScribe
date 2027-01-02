package com.example.ime

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.InkPoint
import com.example.ai.InkStrokeData
import com.example.ai.buildPreviewPath
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily

/**
 * Reusable dot-grid math handwriting canvas with:
 * - Stylus & finger multi-stroke drawing
 * - Top-right Expand / Collapse toggle (stays inside the IME window safely)
 * - Subtle scribble-erase feedback banner
 * - Optional bottom-edge drag handle to resize canvas height (`120..360.dp`)
 */
@Composable
internal fun MathInkCanvasSection(
    strokes: List<InkStrokeData>,
    activePoints: MutableList<InkPoint>,
    canvasHeightDp: Dp,
    isExpanded: Boolean,
    scribbleNotice: String?,
    showResizeHandle: Boolean,
    liveHeightDpLabel: Int,
    onSizeChanged: (width: Float, height: Float) -> Unit,
    onStrokeCompleted: (InkStrokeData) -> Unit,
    onToggleExpand: () -> Unit,
    onDismissNotice: () -> Unit,
    onHeightDragDeltaDp: (Int) -> Unit,
    onHeightDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val density = LocalDensity.current
    var dragAccumPx by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(canvasHeightDp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.canvasBg)
                .border(
                    width = 1.dp,
                    color = palette.accentMath.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(16.dp),
                )
                .onSizeChanged {
                    onSizeChanged(
                        it.width.toFloat().coerceAtLeast(100f),
                        it.height.toFloat().coerceAtLeast(100f),
                    )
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
                                    activePoints.add(
                                        InkPoint(change.position.x, change.position.y, now, isStylus)
                                    )
                                }
                                PointerEventType.Move -> {
                                    if (change.pressed) {
                                        change.consume()
                                        activePoints.add(
                                            InkPoint(change.position.x, change.position.y, now, isStylus)
                                        )
                                    }
                                }
                                PointerEventType.Release -> {
                                    change.consume()
                                    if (activePoints.isNotEmpty()) {
                                        val completed = InkStrokeData(activePoints.toList())
                                        activePoints.clear()
                                        onStrokeCompleted(completed)
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }
                }
                .testTag(if (isExpanded) "math_ink_canvas_expanded" else "math_ink_canvas"),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val spacing = 22.dp.toPx()
                val cols = (size.width / spacing).toInt()
                val rows = (size.height / spacing).toInt()
                for (c in 1 until cols) {
                    for (r in 1 until rows) {
                        drawCircle(
                            color = palette.canvasGrid,
                            radius = 1.3.dp.toPx(),
                            center = Offset(c * spacing, r * spacing),
                        )
                    }
                }
                val baseLineY = size.height * 0.68f
                drawLine(
                    color = palette.accentMath.copy(alpha = 0.22f),
                    start = Offset(14.dp.toPx(), baseLineY),
                    end = Offset(size.width - 14.dp.toPx(), baseLineY),
                    strokeWidth = 1.dp.toPx(),
                )

                val drawStyle = Stroke(
                    width = 3.8.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
                for (stroke in strokes) {
                    drawPath(buildPreviewPath(stroke.points), palette.accentMath, style = drawStyle)
                }
                if (activePoints.isNotEmpty()) {
                    drawPath(buildPreviewPath(activePoints), palette.accentMath, style = drawStyle)
                }
            }

            if (strokes.isEmpty() && activePoints.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "e.g.  2 + 2 × 4   •   (3/4) + (1/2)   •   2x² + 5x - 3 = 0",
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = palette.keySubText.copy(alpha = 0.45f),
                    )
                    Text(
                        text = "Scribble zig-zag over a stroke to erase",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = palette.keySubText.copy(alpha = 0.34f),
                    )
                }
            }

            // Scribble-erase subtle pill banner
            androidx.compose.animation.AnimatedVisibility(
                visible = scribbleNotice != null,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.toolbarBackground.copy(alpha = 0.92f))
                        .border(0.75.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                        .clickable { onDismissNotice() }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("math_scribble_notice"),
                ) {
                    Text(
                        text = scribbleNotice.orEmpty(),
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent,
                    )
                }
            }

            // Expand / Collapse button (48.dp touch target)
            IconButton(
                onClick = onToggleExpand,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .testTag(if (isExpanded) "math_canvas_collapse_btn" else "math_canvas_fullscreen_btn"),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.toolbarBackground.copy(alpha = 0.78f))
                        .border(0.75.dp, palette.border, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Filled.CloseFullscreen else Icons.Filled.OpenInFull,
                        contentDescription = if (isExpanded) "Collapse math pad" else "Expand math pad",
                        tint = palette.accentMath,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        if (showResizeHandle) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 28.dp)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { dragAccumPx = 0f },
                            onDragEnd = {
                                dragAccumPx = 0f
                                onHeightDragEnd()
                            },
                            onDragCancel = {
                                dragAccumPx = 0f
                                onHeightDragEnd()
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragAccumPx += dragAmount.y
                                val dpDelta = with(density) { dragAccumPx.toDp().value }.toInt()
                                if (dpDelta != 0) {
                                    dragAccumPx -= with(density) { dpDelta.dp.toPx() }
                                    onHeightDragDeltaDp(dpDelta)
                                }
                            },
                        )
                    }
                    .testTag("math_canvas_resize_handle"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.keySpecial.copy(alpha = 0.7f))
                        .border(0.5.dp, palette.border.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DragHandle,
                        contentDescription = "Drag to resize math canvas height",
                        tint = palette.keySubText,
                        modifier = Modifier.width(16.dp).height(12.dp),
                    )
                    Text(
                        text = "${liveHeightDpLabel}dp",
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.keySubText,
                    )
                }
            }
        }
    }
}
