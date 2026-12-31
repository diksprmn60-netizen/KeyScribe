package com.example.ime

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.HighlightAlt
import androidx.compose.material.icons.filled.Mouse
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.KeyboardSettings
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch
import kotlin.math.abs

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
    var padSize by remember { mutableStateOf(IntSize(400, 200)) }

    // Virtual laptop-style mouse pointer coordinates within trackpad bounds
    var pointerPos by remember { mutableStateOf(Offset(200f, 100f)) }
    var pointerInitialized by remember { mutableStateOf(false) }
    var activeGestureLabel by remember { mutableStateOf("MOUSE READY · 1F MOVE · 2F SCROLL/MENU") }
    var isTouching by remember { mutableStateOf(false) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }

    val clickRipple = remember { Animatable(0f) }

    var totalDx by remember { mutableIntStateOf(0) }
    var totalDy by remember { mutableIntStateOf(0) }
    var accX by remember { mutableFloatStateOf(0f) }
    var accY by remember { mutableFloatStateOf(0f) }

    val stepX = with(density) { (12.dp / settings.trackpadSensitivity).toPx().coerceAtLeast(8f) }
    val stepY = with(density) { (22.dp / settings.trackpadSensitivity).toPx().coerceAtLeast(16f) }

    fun triggerClickRipple() {
        scope.launch {
            clickRipple.snapTo(1f)
            clickRipple.animateTo(0f, tween(340))
        }
    }

    fun doLeftClick() {
        showContextMenu = false
        if (settings.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        activeGestureLabel = "LEFT CLICK"
        triggerClickRipple()
        controller.performTrackpadClick()
    }

    fun doRightClick() {
        if (settings.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        activeGestureLabel = "RIGHT CLICK · MENU"
        showContextMenu = !showContextMenu
        triggerClickRipple()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Quick edit + gesture shortcut strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PadActionChip(
                label = if (selectMode) "Selecting" else "Select",
                icon = Icons.Filled.HighlightAlt,
                active = selectMode,
                onClick = {
                    selectMode = !selectMode
                    activeGestureLabel = if (selectMode) "DRAG TO SELECT TEXT" else "MOUSE READY"
                },
                testTag = "trackpad_select_toggle",
            )
            PadActionChip(
                label = "Click",
                icon = Icons.Filled.TouchApp,
                onClick = { doLeftClick() },
                testTag = "trackpad_click_btn",
            )
            PadActionChip(
                label = "All",
                icon = Icons.Filled.SelectAll,
                onClick = { controller.performContextAction(EditContextAction.SELECT_ALL) },
                testTag = "trackpad_select_all",
            )
            PadActionChip(
                label = "Cut",
                icon = Icons.Filled.ContentCut,
                onClick = { controller.performContextAction(EditContextAction.CUT) },
            )
            PadActionChip(
                label = "Copy",
                icon = Icons.Filled.ContentCopy,
                onClick = { controller.performContextAction(EditContextAction.COPY) },
            )
            PadActionChip(
                label = "Paste",
                icon = Icons.Filled.ContentPaste,
                onClick = { controller.performContextAction(EditContextAction.PASTE) },
            )
            PadActionChip(
                label = "Undo",
                icon = Icons.AutoMirrored.Filled.Undo,
                onClick = { controller.performContextAction(EditContextAction.UNDO) },
            )
            PadActionChip(
                label = "Redo",
                icon = Icons.AutoMirrored.Filled.Redo,
                onClick = { controller.performContextAction(EditContextAction.REDO) },
            )
        }

        // Precision Mouse & Multi-Touch Gesture Surface
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(198.dp)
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
                .onSizeChanged { size ->
                    padSize = size
                    if (!pointerInitialized && size.width > 0 && size.height > 0) {
                        pointerPos = Offset(size.width / 2f, size.height / 2f)
                        pointerInitialized = true
                    }
                }
                .pointerInput(stepX, stepY, selectMode, settings.trackpadSensitivity, settings.hapticsEnabled) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        isTouching = true
                        var maxPointers = 1
                        var movedDistance = 0f
                        var scrollAccY = 0f
                        var swipeAccX = 0f
                        var doubleTapDrag = false
                        val now = System.currentTimeMillis()
                        if (now - lastTapTimeMs < 320L) {
                            doubleTapDrag = true
                            activeGestureLabel = "DOUBLE-TAP DRAG SELECT"
                        }

                        var prevCentroid = firstDown.position
                        var prevPointerCount = 1
                        accX = 0f
                        accY = 0f
                        totalDx = 0
                        totalDy = 0

                        do {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            val count = pressed.size
                            if (count > maxPointers) maxPointers = count

                            val centroid = Offset(
                                x = pressed.map { it.position.x }.average().toFloat(),
                                y = pressed.map { it.position.y }.average().toFloat(),
                            )

                            if (count != prevPointerCount) {
                                prevCentroid = centroid
                                prevPointerCount = count
                                continue
                            }

                            val delta = centroid - prevCentroid
                            prevCentroid = centroid
                            movedDistance += abs(delta.x) + abs(delta.y)

                            pressed.forEach { it.consume() }

                            if (count >= 2) {
                                // Two-finger gestures: vertical scroll OR horizontal undo/redo swipe
                                scrollAccY += delta.y
                                swipeAccX += delta.x

                                val scrollSteps = (scrollAccY / (stepY * 1.1f)).toInt()
                                if (scrollSteps != 0) {
                                    scrollAccY -= scrollSteps * (stepY * 1.1f)
                                    val dir = if (scrollSteps > 0) "↓" else "↑"
                                    activeGestureLabel = "2F SCROLL $dir"
                                    if (settings.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    controller.moveCursor(0, scrollSteps, extendSelection = false)
                                }

                                if (abs(swipeAccX) > 110f) {
                                    if (swipeAccX < 0) {
                                        activeGestureLabel = "2F SWIPE ← UNDO"
                                        controller.performContextAction(EditContextAction.UNDO)
                                    } else {
                                        activeGestureLabel = "2F SWIPE → REDO"
                                        controller.performContextAction(EditContextAction.REDO)
                                    }
                                    if (settings.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    swipeAccX = 0f
                                }
                            } else {
                                // Single-finger laptop pointer movement
                                val gain = 1.15f * settings.trackpadSensitivity
                                val newX = (pointerPos.x + delta.x * gain).coerceIn(10f, (padSize.width - 14f).coerceAtLeast(20f))
                                val newY = (pointerPos.y + delta.y * gain).coerceIn(10f, (padSize.height - 14f).coerceAtLeast(20f))
                                pointerPos = Offset(newX, newY)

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
                                    activeGestureLabel = if (extending) "SELECTING  Δx=$totalDx Δy=$totalDy" else "POINTER  Δx=$totalDx Δy=$totalDy"
                                    if (settings.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    controller.moveCursor(dx, dy, extendSelection = extending)
                                }
                            }
                        } while (true)

                        isTouching = false
                        if (movedDistance < 18f) {
                            if (maxPointers >= 2) {
                                doRightClick()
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
                // Subtle engineering coordinate dot matrix
                val dotSpacing = 26.dp.toPx()
                val cols = (size.width / dotSpacing).toInt()
                val rows = (size.height / dotSpacing).toInt()
                for (c in 1 until cols) {
                    for (r in 1 until rows) {
                        drawCircle(
                            color = palette.canvasGrid,
                            radius = 1.4.dp.toPx(),
                            center = Offset(c * dotSpacing, r * dotSpacing),
                        )
                    }
                }

                // Visible virtual laptop mouse pointer arrow
                if (settings.showMousePointer) {
                    val accent = if (selectMode) palette.accentMath else palette.accent

                    // Soft radial halo behind pointer tip
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = if (isTouching) 0.45f else 0.2f),
                                Color.Transparent,
                            ),
                            center = pointerPos,
                            radius = 36.dp.toPx(),
                        ),
                        radius = 36.dp.toPx(),
                        center = pointerPos,
                    )

                    // Click ripple expansion
                    if (clickRipple.value > 0f) {
                        val r = (1f - clickRipple.value) * 32.dp.toPx() + 6.dp.toPx()
                        drawCircle(
                            color = accent.copy(alpha = clickRipple.value * 0.85f),
                            radius = r,
                            center = pointerPos,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }

                    // Crisp classic mouse arrow cursor
                    val arrow = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(0f, 22.dp.toPx())
                        lineTo(5.6.dp.toPx(), 17.dp.toPx())
                        lineTo(10.dp.toPx(), 25.dp.toPx())
                        lineTo(13.2.dp.toPx(), 23.4.dp.toPx())
                        lineTo(8.8.dp.toPx(), 15.5.dp.toPx())
                        lineTo(15.5.dp.toPx(), 15.5.dp.toPx())
                        close()
                    }
                    translate(left = pointerPos.x, top = pointerPos.y) {
                        drawPath(arrow, color = Color.White)
                        drawPath(
                            arrow,
                            color = if (selectMode) palette.accentMath else Color(0xFF0B1120),
                            style = Stroke(width = 1.6.dp.toPx()),
                        )
                    }
                }
            }

            // Bottom status pill showing live mouse coordinates & gesture state
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.toolbarBackground.copy(alpha = 0.88f))
                    .border(0.75.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Filled.Mouse,
                    contentDescription = null,
                    tint = if (selectMode) palette.accentMath else palette.accent,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = activeGestureLabel,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = if (selectMode) palette.accentMath else palette.keySubText,
                )
            }

            // Right-Click Context Menu overlay triggered by 2-finger tap
            androidx.compose.animation.AnimatedVisibility(
                visible = showContextMenu,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.toolbarBackground)
                        .border(1.dp, palette.accent.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ContextMenuRow("Paste") {
                        controller.performContextAction(EditContextAction.PASTE)
                        showContextMenu = false
                    }
                    ContextMenuRow("Copy") {
                        controller.performContextAction(EditContextAction.COPY)
                        showContextMenu = false
                    }
                    ContextMenuRow("Select All") {
                        controller.performContextAction(EditContextAction.SELECT_ALL)
                        showContextMenu = false
                    }
                    ContextMenuRow("Undo") {
                        controller.performContextAction(EditContextAction.UNDO)
                        showContextMenu = false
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
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = palette.keyText,
        )
    }
}

@Composable
private fun PadActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    active: Boolean = false,
    testTag: String? = null,
) {
    val palette = LocalKeyboardPalette.current
    val bg = if (active) palette.accentMath.copy(alpha = 0.22f) else palette.keySpecial
    val fg = if (active) palette.accentMath else palette.keyText
    val border = if (active) palette.accentMath else palette.border.copy(alpha = 0.6f)

    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
        )
    }
}
