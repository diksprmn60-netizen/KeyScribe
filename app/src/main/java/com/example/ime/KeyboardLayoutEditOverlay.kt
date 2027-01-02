package com.example.ime

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPasteGo
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.KeyboardSettings
import com.example.data.KeyboardStrip
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlin.math.roundToInt

/**
 * Callbacks invoked by the in-keyboard Layout Edit Mode (launched via long-press on ".").
 */
data class KeyboardLayoutEditActions(
    val onUpdateStripOrder: (List<KeyboardStrip>) -> Unit = {},
    val onUpdateKeyHeightDp: (Int) -> Unit = {},
    val onUpdateKeyboardWidthPercent: (Int) -> Unit = {},
    val onUpdateToolbarHeightDp: (Int) -> Unit = {},
    val onUpdateToolbarIconSizeDp: (Int) -> Unit = {},
    val onUpdatePredictionBarHeightDp: (Int) -> Unit = {},
    val onUpdateKeyIconSizeDp: (Int) -> Unit = {},
    val onUpdateBottomExtraGapDp: (Int) -> Unit = {},
    val onUpdateLandscapeBottomExtraGapDp: (Int) -> Unit = {},
    val onUpdateHorizontalOffsetDp: (Int) -> Unit = {},
    val onUpdateVerticalOffsetDp: (Int) -> Unit = {},
    val onResetLayout: () -> Unit = {},
) {
    val isConfigured: Boolean
        get() = this != DEFAULT

    companion object {
        val DEFAULT = KeyboardLayoutEditActions()
    }
}

enum class EditModePart(val label: String) {
    KEYBOARD("Keys"),
    TOOLBAR("Toolbar"),
    PREDICTION("Predict"),
    ICONS("Icons"),
    POSITION("Position"),
}

@Composable
internal fun EditModeHeaderBar(
    settings: KeyboardSettings,
    isLandscape: Boolean,
    selectedPart: EditModePart,
    pinchReadout: String?,
    actions: KeyboardLayoutEditActions,
    onSelectPart: (EditModePart) -> Unit,
    onOpenStudio: () -> Unit = {},
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val density = LocalDensity.current
    val compact = isLandscape
    val latestHeightDp by rememberUpdatedState(settings.keyHeightDp)
    val latestIsLandscape by rememberUpdatedState(isLandscape)
    var dragAccumPx by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.toolbarBackground)
            .border(1.dp, palette.accent.copy(alpha = 0.55f))
            .padding(horizontal = 6.dp, vertical = if (compact) 3.dp else 5.dp)
            .testTag("edit_mode_header"),
        verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp),
    ) {
        // Top-edge drag up/down resize grab handle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 22.dp else 26.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(palette.accent.copy(alpha = 0.14f))
                .pointerInput(actions) {
                    detectDragGestures(
                        onDragStart = { dragAccumPx = 0f },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragAccumPx += dragAmount.y
                            val stepPx = with(density) { 4.dp.toPx() }.coerceAtLeast(6f)
                            if (abs(dragAccumPx) >= stepPx) {
                                val steps = (-dragAccumPx / stepPx).toInt()
                                if (steps != 0) {
                                    dragAccumPx += steps * stepPx
                                    val minH = if (latestIsLandscape) 24 else 32
                                    val maxH = if (latestIsLandscape) 58 else 80
                                    val nextH = (latestHeightDp + steps).coerceIn(minH, maxH)
                                    if (nextH != latestHeightDp) {
                                        actions.onUpdateKeyHeightDp(nextH)
                                    }
                                }
                            }
                        },
                    )
                }
                .testTag("edit_mode_height_drag_handle"),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.DragHandle,
                    contentDescription = "Drag up or down to resize keyboard height",
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Drag height · ${settings.keyHeightDp}dp (${if (isLandscape) "Land" else "Port"})",
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent,
                )
            }
        }
        // Top row: badge, scrollable part selector pills, Reset & Done
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp),
                )
                EditModePart.entries.forEach { part ->
                    val active = selectedPart == part
                    val bg by animateColorAsState(
                        targetValue = if (active) palette.accent.copy(alpha = 0.24f) else palette.keySpecial.copy(alpha = 0.7f),
                        animationSpec = tween(120),
                        label = "editPartBg",
                    )
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(if (compact) 30.dp else 34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg)
                            .border(
                                width = if (active) 1.dp else 0.5.dp,
                                color = if (active) palette.accent else palette.border.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(8.dp),
                            )
                            .clickable { onSelectPart(part) }
                            .padding(horizontal = 9.dp)
                            .testTag("edit_part_${part.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = part.label,
                            fontFamily = DisplayFontFamily,
                            fontSize = if (compact) 11.sp else 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) palette.accent else palette.keyText,
                            maxLines = 1,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(if (compact) 30.dp else 34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.accent.copy(alpha = 0.16f))
                    .clickable(onClick = onOpenStudio)
                    .padding(horizontal = 8.dp)
                    .testTag("edit_mode_open_studio"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.DashboardCustomize,
                    contentDescription = com.example.data.appStr("studio_open_cd", "Open Keyboard Layout Studio"),
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp),
                )
            }

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(if (compact) 30.dp else 34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.keySpecial.copy(alpha = 0.8f))
                    .clickable { actions.onResetLayout() }
                    .padding(horizontal = 8.dp)
                    .testTag("edit_mode_reset"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.RestartAlt,
                    contentDescription = "Reset keyboard layout",
                    tint = palette.keySubText,
                    modifier = Modifier.size(16.dp),
                )
            }

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(if (compact) 30.dp else 34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.accent)
                    .clickable(onClick = onDone)
                    .padding(horizontal = 10.dp)
                    .testTag("edit_mode_done"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Finish editing layout",
                    tint = palette.trayBackground,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "Done",
                    fontFamily = DisplayFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.trayBackground,
                    maxLines = 1,
                )
            }
        }

        // Hint / pinch readout row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = pinchReadout ?: "Drag strip handles to swap · Pinch keyboard to resize",
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                color = if (pinchReadout != null) palette.accent else palette.keySubText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (selectedPart == EditModePart.POSITION) Icons.Filled.OpenWith else Icons.Filled.UnfoldMore,
                contentDescription = null,
                tint = palette.accent.copy(alpha = 0.8f),
                modifier = Modifier.size(13.dp),
            )
        }

        // Contextual live tuner row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (selectedPart) {
                EditModePart.KEYBOARD -> {
                    CompactStepperControl(
                        label = "Key H",
                        value = settings.keyHeightDp,
                        unit = "dp",
                        range = 32..80,
                        step = 2,
                        testTag = "edit_key_height",
                        onChange = actions.onUpdateKeyHeightDp,
                    )
                    CompactStepperControl(
                        label = "Width",
                        value = settings.keyboardWidthPercent,
                        unit = "%",
                        range = 70..100,
                        step = 2,
                        testTag = "edit_keyboard_width",
                        onChange = actions.onUpdateKeyboardWidthPercent,
                    )
                }
                EditModePart.TOOLBAR -> {
                    CompactStepperControl(
                        label = "Bar H",
                        value = settings.toolbarHeightDp,
                        unit = "dp",
                        range = 28..76,
                        step = 2,
                        testTag = "edit_toolbar_height",
                        onChange = actions.onUpdateToolbarHeightDp,
                    )
                }
                EditModePart.PREDICTION -> {
                    CompactStepperControl(
                        label = "Predict H",
                        value = settings.predictionBarHeightDp,
                        unit = "dp",
                        range = 24..64,
                        step = 2,
                        testTag = "edit_prediction_height",
                        onChange = actions.onUpdatePredictionBarHeightDp,
                    )
                }
                EditModePart.ICONS -> {
                    CompactStepperControl(
                        label = "Bar Icon",
                        value = settings.toolbarIconSizeDp,
                        unit = "dp",
                        range = 12..32,
                        step = 1,
                        testTag = "edit_toolbar_icon",
                        onChange = actions.onUpdateToolbarIconSizeDp,
                    )
                    CompactStepperControl(
                        label = "Key Icon",
                        value = settings.keyIconSizeDp,
                        unit = "dp",
                        range = 14..28,
                        step = 1,
                        testTag = "edit_key_icon",
                        onChange = actions.onUpdateKeyIconSizeDp,
                    )
                }
                EditModePart.POSITION -> {
                    if (isLandscape) {
                        CompactStepperControl(
                            label = "Gap(Land)",
                            value = settings.landscapeBottomExtraGapDp,
                            unit = "dp",
                            range = 0..50,
                            step = 2,
                            testTag = "edit_landscape_gap",
                            onChange = actions.onUpdateLandscapeBottomExtraGapDp,
                        )
                    } else {
                        CompactStepperControl(
                            label = "Gap(Port)",
                            value = settings.bottomExtraGapDp,
                            unit = "dp",
                            range = 0..50,
                            step = 2,
                            testTag = "edit_portrait_gap",
                            onChange = actions.onUpdateBottomExtraGapDp,
                        )
                    }
                    CompactStepperControl(
                        label = "Lift Y",
                        value = settings.keyboardVerticalOffsetDp,
                        unit = "dp",
                        range = 0..40,
                        step = 2,
                        testTag = "edit_offset_y",
                        onChange = actions.onUpdateVerticalOffsetDp,
                    )
                    CompactStepperControl(
                        label = "Shift X",
                        value = settings.keyboardHorizontalOffsetDp,
                        unit = "dp",
                        range = -48..48,
                        step = 4,
                        testTag = "edit_offset_x",
                        onChange = actions.onUpdateHorizontalOffsetDp,
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactStepperControl(
    label: String,
    value: Int,
    unit: String,
    range: IntRange,
    step: Int,
    testTag: String,
    onChange: (Int) -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.trayBackground.copy(alpha = 0.72f))
            .border(0.6.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "$label: $value$unit",
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.keyText,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(palette.keySpecial)
                .clickable(enabled = value > range.first) {
                    onChange((value - step).coerceIn(range))
                }
                .testTag("${testTag}_minus"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Remove,
                contentDescription = "Decrease $label",
                tint = if (value > range.first) palette.keyText else palette.keySubText.copy(alpha = 0.35f),
                modifier = Modifier.size(15.dp),
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(range)) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = palette.accent,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.border,
            ),
            modifier = Modifier
                .width(86.dp)
                .height(26.dp)
                .testTag("${testTag}_slider"),
        )
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(palette.keySpecial)
                .clickable(enabled = value < range.last) {
                    onChange((value + step).coerceIn(range))
                }
                .testTag("${testTag}_plus"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "Increase $label",
                tint = if (value < range.last) palette.keyText else palette.keySubText.copy(alpha = 0.35f),
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

/**
 * Wraps each reorderable keyboard strip in Edit Mode with a visible border,
 * vertical drag-and-drop handle, and accessible move-up / move-down arrows.
 */
@Composable
internal fun EditableStripFrame(
    strip: KeyboardStrip,
    index: Int,
    count: Int,
    isDragging: Boolean,
    dragOffsetY: Float,
    onDragStart: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onTapSelect: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    val borderColor by animateColorAsState(
        targetValue = if (isDragging) palette.accent else palette.accent.copy(alpha = 0.38f),
        animationSpec = tween(100),
        label = "stripBorderColor",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 10f else 0f)
            .offset { IntOffset(0, if (isDragging) dragOffsetY.roundToInt() else 0) }
            .graphicsLayer {
                if (isDragging) {
                    scaleX = 1.015f
                    scaleY = 1.015f
                    alpha = 0.94f
                }
            }
            .padding(horizontal = 2.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(
                width = if (isDragging) 1.5.dp else 0.8.dp,
                color = borderColor,
                shape = RoundedCornerShape(8.dp),
            )
            .testTag("editable_strip_${strip.name.lowercase()}"),
    ) {
        // Slim drag handle & reorder row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .background(
                    if (isDragging) palette.accent.copy(alpha = 0.24f)
                    else palette.toolbarBackground.copy(alpha = 0.88f)
                )
                .pointerInput(strip) {
                    detectDragGestures(
                        onDragStart = { onDragStart() },
                        onDragEnd = { onDragEnd() },
                        onDragCancel = { onDragEnd() },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            onDragDelta(dragAmount.y)
                        },
                    )
                }
                .clickable(onClick = onTapSelect)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.DragIndicator,
                contentDescription = "Drag to reorder ${strip.label}",
                tint = palette.accent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = strip.label,
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (isDragging) palette.accent else palette.keyText,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .widthIn(min = 28.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(palette.keySpecial.copy(alpha = if (index > 0) 0.9f else 0.3f))
                    .clickable(enabled = index > 0, onClick = onMoveUp)
                    .testTag("strip_move_up_${strip.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowUp,
                    contentDescription = "Move ${strip.label} up",
                    tint = if (index > 0) palette.keyText else palette.keySubText.copy(alpha = 0.3f),
                    modifier = Modifier.size(16.dp),
                )
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .widthIn(min = 28.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(palette.keySpecial.copy(alpha = if (index < count - 1) 0.9f else 0.3f))
                    .clickable(enabled = index < count - 1, onClick = onMoveDown)
                    .testTag("strip_move_down_${strip.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Move ${strip.label} down",
                    tint = if (index < count - 1) palette.keyText else palette.keySubText.copy(alpha = 0.3f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        content()
    }
}

@Composable
internal fun PrompterEditPlaceholder(
    barHeight: androidx.compose.ui.unit.Dp,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = barHeight)
            .background(palette.toolbarBackground.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.ContentPasteGo,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = "Clipboard Prompter · appears when text is copied",
            fontFamily = DisplayFontFamily,
            fontSize = 11.sp,
            color = palette.keySubText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
