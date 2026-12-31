package com.example.ime

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.HighlightAlt
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.KeyboardSettings
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Floating trackpad confined to the KeyScribe IME window.
 * It moves the active editor caret through InputConnection; it never draws or
 * injects a system-wide mouse pointer.
 */
@Composable
fun TrackpadPanel(
    controller: InputController,
    settings: KeyboardSettings,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var selectMode by remember { mutableStateOf(false) }
    var showContextMenu by remember { mutableStateOf(false) }
    var activeGestureLabel by remember { mutableStateOf("READY · 1 FINGER MOVE · 2 FINGER MENU") }
    var isTouching by remember { mutableStateOf(false) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    var panelOffsetX by remember { mutableFloatStateOf(0f) }
    var panelOffsetY by remember { mutableFloatStateOf(0f) }
    var feedbackPosition by remember { mutableStateOf(Offset.Zero) }
    val clickRipple = remember { Animatable(0f) }
    var totalDx by remember { mutableIntStateOf(0) }
    var totalDy by remember { mutableIntStateOf(0) }
    var accX by remember { mutableFloatStateOf(0f) }
    var accY by remember { mutableFloatStateOf(0f) }

    val stepX = with(density) { (12.dp / settings.trackpadSensitivity).toPx().coerceAtLeast(8f) }
    val stepY = with(density) { (22.dp / settings.trackpadSensitivity).toPx().coerceAtLeast(16f) }
    val dragLimit = with(density) { 56.dp.toPx() }

    fun triggerClickRipple() {
        scope.launch {
            clickRipple.snapTo(1f)
            clickRipple.animateTo(0f, tween(340))
        }
    }

    fun doLeftClick() {
        showContextMenu = false
        if (settings.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        activeGestureLabel = "TAP · COLLAPSE SELECTION"
        triggerClickRipple()
        controller.performTrackpadClick()
    }

    fun doTwoFingerTap() {
        if (settings.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        activeGestureLabel = "2 FINGER TAP · EDIT MENU"
        showContextMenu = !showContextMenu
        triggerClickRipple()
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(settings.trackpadWidthFraction.coerceIn(0.65f, 1.0f))
                .offset { IntOffset(panelOffsetX.roundToInt(), panelOffsetY.roundToInt()) }
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.toolbarBackground)
                    .pointerInput(dragLimit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            panelOffsetX = (panelOffsetX + dragAmount.x).coerceIn(-dragLimit, dragLimit)
                            panelOffsetY = (panelOffsetY + dragAmount.y).coerceIn(-dragLimit, dragLimit)
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Filled.DragHandle, contentDescription = "Move trackpad", tint = palette.keySubText, modifier = Modifier.size(16.dp))
                Text("FLOATING TRACKPAD · DRAG TO MOVE", fontFamily = MonoFontFamily, fontSize = 9.sp, color = palette.keySubText)
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PadActionChip(
                    label = if (selectMode) "Selecting" else "Select",
                    icon = Icons.Filled.HighlightAlt,
                    active = selectMode,
                    onClick = {
                        selectMode = !selectMode
                        activeGestureLabel = if (selectMode) "DRAG TO EXTEND SELECTION" else "CARET NAVIGATION"
                    },
                    testTag = "trackpad_select_toggle",
                )
                PadActionChip("All", Icons.Filled.SelectAll, onClick = { controller.performContextAction(EditContextAction.SELECT_ALL) }, testTag = "trackpad_select_all")
                PadActionChip("Cut", Icons.Filled.ContentCut, onClick = { controller.performContextAction(EditContextAction.CUT) })
                PadActionChip("Copy", Icons.Filled.ContentCopy, onClick = { controller.performContextAction(EditContextAction.COPY) })
                PadActionChip("Paste", Icons.Filled.ContentPaste, onClick = { controller.performContextAction(EditContextAction.PASTE) })
                PadActionChip("Undo", Icons.AutoMirrored.Filled.Undo, onClick = { controller.performContextAction(EditContextAction.UNDO) })
                PadActionChip("Redo", Icons.AutoMirrored.Filled.Redo, onClick = { controller.performContextAction(EditContextAction.REDO) })
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(settings.trackpadHeightDp.coerceIn(140, 280).dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.canvasBg)
                    .border(
                        width = if (selectMode || isTouching) 1.5.dp else 1.dp,
                        color = when {
                            selectMode -> palette.accentMath
                            isTouching -> palette.accent
                            else -> palette.border
                        },
                        shape = RoundedCornerShape(18.dp),
                    )
                    .pointerInput(stepX, stepY, selectMode, settings.trackpadSensitivity, settings.hapticsEnabled) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            feedbackPosition = down.position
                            isTouching = true
                            var maxPointers = 1
                            var movedDistance = 0f
                            var verticalAccumulator = 0f
                            var horizontalAccumulator = 0f
                            val doubleTapDrag = System.currentTimeMillis() - lastTapTimeMs < 320L
                            if (doubleTapDrag) activeGestureLabel = "DOUBLE TAP · DRAG TO SELECT"

                            var previousCentroid = down.position
                            var previousCount = 1
                            accX = 0f
                            accY = 0f
                            totalDx = 0
                            totalDy = 0

                            do {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val pressed = event.changes.filter { it.pressed }
                                maxPointers = maxOf(maxPointers, event.changes.size)
                                if (pressed.isEmpty()) break

                                val count = pressed.size
                                val centroid = Offset(
                                    pressed.map { it.position.x }.average().toFloat(),
                                    pressed.map { it.position.y }.average().toFloat(),
                                )
                                if (count != previousCount) {
                                    previousCentroid = centroid
                                    previousCount = count
                                    continue
                                }

                                val delta = centroid - previousCentroid
                                previousCentroid = centroid
                                movedDistance += abs(delta.x) + abs(delta.y)
                                feedbackPosition = centroid
                                pressed.forEach { it.consume() }

                                if (count >= 2) {
                                    verticalAccumulator += delta.y
                                    horizontalAccumulator += delta.x
                                    val verticalSteps = (verticalAccumulator / (stepY * 1.1f)).toInt()
                                    if (verticalSteps != 0) {
                                        verticalAccumulator -= verticalSteps * (stepY * 1.1f)
                                        activeGestureLabel = if (verticalSteps > 0) "2F CURSOR DOWN" else "2F CURSOR UP"
                                        controller.moveCursor(0, verticalSteps, extendSelection = false)
                                    }
                                    if (abs(horizontalAccumulator) > 110f) {
                                        if (horizontalAccumulator < 0) {
                                            activeGestureLabel = "2F SWIPE · UNDO"
                                            controller.performContextAction(EditContextAction.UNDO)
                                        } else {
                                            activeGestureLabel = "2F SWIPE · REDO"
                                            controller.performContextAction(EditContextAction.REDO)
                                        }
                                        horizontalAccumulator = 0f
                                    }
                                } else {
                                    accX += delta.x
                                    accY += delta.y
                                    val dx = (accX / stepX).toInt()
                                    val dy = (accY / stepY).toInt()
                                    if (dx != 0 || dy != 0) {
                                        accX -= dx * stepX
                                        accY -= dy * stepY
                                        totalDx += dx
                                        totalDy += dy
                                        val extending = selectMode || doubleTapDrag
                                        activeGestureLabel = if (extending) "SELECTING · Δx=$totalDx Δy=$totalDy" else "CARET · Δx=$totalDx Δy=$totalDy"
                                        controller.moveCursor(dx, dy, extendSelection = extending)
                                        if (settings.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            } while (true)

                            isTouching = false
                            if (movedDistance < 18f) {
                                if (maxPointers >= 2) {
                                    doTwoFingerTap()
                                } else {
                                    lastTapTimeMs = System.currentTimeMillis()
                                    doLeftClick()
                                }
                            }
                        }
                    }
                    .testTag("trackpad_surface"),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val spacing = 26.dp.toPx()
                    val cols = (size.width / spacing).toInt()
                    val rows = (size.height / spacing).toInt()
                    for (col in 1 until cols) {
                        for (row in 1 until rows) {
                            drawCircle(palette.canvasGrid, 1.4.dp.toPx(), Offset(col * spacing, row * spacing))
                        }
                    }
                    if (clickRipple.value > 0f) {
                        val radius = (1f - clickRipple.value) * 32.dp.toPx() + 6.dp.toPx()
                        drawCircle(
                            color = palette.accent.copy(alpha = clickRipple.value * 0.8f),
                            radius = radius,
                            center = feedbackPosition,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.toolbarBackground.copy(alpha = 0.9f))
                        .border(0.75.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Filled.TouchApp, contentDescription = null, tint = if (selectMode) palette.accentMath else palette.accent, modifier = Modifier.size(13.dp))
                    Text(activeGestureLabel, fontFamily = MonoFontFamily, fontSize = 10.sp, color = if (selectMode) palette.accentMath else palette.keySubText)
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = showContextMenu,
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                ) {
                    Column(
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(palette.toolbarBackground)
                            .border(1.dp, palette.accent.copy(alpha = 0.7f), RoundedCornerShape(12.dp)).padding(4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ContextMenuRow("Paste") { controller.performContextAction(EditContextAction.PASTE); showContextMenu = false }
                        ContextMenuRow("Cut") { controller.performContextAction(EditContextAction.CUT); showContextMenu = false }
                        ContextMenuRow("Copy") { controller.performContextAction(EditContextAction.COPY); showContextMenu = false }
                        ContextMenuRow("Select All") { controller.performContextAction(EditContextAction.SELECT_ALL); showContextMenu = false }
                        ContextMenuRow("Undo") { controller.performContextAction(EditContextAction.UNDO); showContextMenu = false }
                        ContextMenuRow("Redo") { controller.performContextAction(EditContextAction.REDO); showContextMenu = false }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextMenuRow(label: String, onClick: () -> Unit) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(label, fontFamily = DisplayFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.keyText)
    }
}

@Composable
private fun PadActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    active: Boolean = false,
    testTag: String? = null,
) {
    val palette = LocalKeyboardPalette.current
    val bg = if (active) palette.accentMath.copy(alpha = 0.22f) else palette.keySpecial
    val fg = if (active) palette.accentMath else palette.keyText
    val borderColor = if (active) palette.accentMath else palette.border.copy(alpha = 0.6f)
    Row(
        modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(16.dp))
        Text(label, fontFamily = DisplayFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg)
    }
}
