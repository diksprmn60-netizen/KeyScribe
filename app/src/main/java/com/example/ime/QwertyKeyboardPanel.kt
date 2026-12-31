package com.example.ime

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.KeyboardCapslock
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material.icons.outlined.KeyboardCapslock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.KeyboardLayoutMode
import com.example.data.KeyboardSettings
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class ShiftState { OFF, ONCE, LOCKED }
private enum class KeyPage { LETTERS, SYMBOLS_1, SYMBOLS_2 }

private val NUMBER_ROW = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
private val ALPHA_ROW_1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
private val ALPHA_ROW_2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
private val ALPHA_ROW_3 = listOf("z", "x", "c", "v", "b", "n", "m")

private val SYM1_ROW_1 = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
private val SYM1_ROW_2 = listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/")
private val SYM1_ROW_3 = listOf("*", "\"", "'", ":", ";", "!", "?")

private val SYM2_ROW_1 = listOf("π", "√", "∑", "∫", "∞", "≠", "≤", "≥", "÷", "×")
private val SYM2_ROW_2 = listOf("^", "°", "±", "{", "}", "[", "]", "<", ">", "=")
private val SYM2_ROW_3 = listOf("~", "`", "|", "\\", "%", "€", "£")

@Composable
fun QwertyKeyboardPanel(
    controller: InputController,
    settings: KeyboardSettings,
    sessionInfo: InputSessionInfo,
    onStylusDetected: () -> Unit,
    onOpenTrackpad: () -> Unit,
    onOpenEmoji: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val haptics = rememberKeyboardHapticController()
    val latestSettings by rememberUpdatedState(settings)
    var shiftState by remember { mutableStateOf(ShiftState.ONCE) }
    var keyPage by remember { mutableStateOf(KeyPage.LETTERS) }
    var scrubHint by remember { mutableStateOf(false) }

    fun tapHaptic(category: KeyHapticCategory) {
        haptics.perform(category, latestSettings)
    }

    fun emitChar(raw: String) {
        tapHaptic(KeyHapticCategory.LETTERS)
        val output = if (keyPage == KeyPage.LETTERS && shiftState != ShiftState.OFF) {
            raw.uppercase()
        } else {
            raw
        }
        controller.commitText(output)
        if (shiftState == ShiftState.ONCE && keyPage == KeyPage.LETTERS) {
            shiftState = ShiftState.OFF
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(settings.autoSwitchStylus, sessionInfo.isPasswordField) {
                if (settings.autoSwitchStylus && !sessionInfo.isPasswordField) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.any { it.type == PointerType.Stylus && it.pressed }) {
                                onStylusDetected()
                            }
                        }
                    }
                }
            }
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        val isSplit = settings.layoutMode == KeyboardLayoutMode.SPLIT && maxWidth >= 520.dp
        val keyHeight = if (maxWidth >= 600.dp) 52.dp else 48.dp

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (settings.showNumberRow && keyPage == KeyPage.LETTERS) {
                KeyRow(
                    keys = NUMBER_ROW,
                    splitGap = isSplit,
                    keyHeight = 38.dp,
                    isMono = true,
                    onKey = { emitChar(it) },
                )
            }

            val row1 = when (keyPage) {
                KeyPage.LETTERS -> ALPHA_ROW_1.map { if (shiftState != ShiftState.OFF) it.uppercase() else it }
                KeyPage.SYMBOLS_1 -> SYM1_ROW_1
                KeyPage.SYMBOLS_2 -> SYM2_ROW_1
            }
            KeyRow(
                keys = row1,
                splitGap = isSplit,
                keyHeight = keyHeight,
                onKey = { emitChar(it) },
            )

            val row2 = when (keyPage) {
                KeyPage.LETTERS -> ALPHA_ROW_2.map { if (shiftState != ShiftState.OFF) it.uppercase() else it }
                KeyPage.SYMBOLS_1 -> SYM1_ROW_2
                KeyPage.SYMBOLS_2 -> SYM2_ROW_2
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (keyPage == KeyPage.LETTERS) 12.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val mid = row2.size / 2
                row2.forEachIndexed { idx, label ->
                    if (isSplit && idx == mid) {
                        Spacer(modifier = Modifier.width(44.dp))
                    }
                    KeyCap(
                        label = label,
                        onClick = { emitChar(label) },
                        modifier = Modifier
                            .weight(1f)
                            .height(keyHeight),
                    )
                }
            }

            val row3 = when (keyPage) {
                KeyPage.LETTERS -> ALPHA_ROW_3.map { if (shiftState != ShiftState.OFF) it.uppercase() else it }
                KeyPage.SYMBOLS_1 -> SYM1_ROW_3
                KeyPage.SYMBOLS_2 -> SYM2_ROW_3
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpecialKeyCap(
                    modifier = Modifier
                        .weight(1.4f)
                        .height(keyHeight)
                        .testTag("key_shift_or_sym"),
                    highlighted = shiftState != ShiftState.OFF && keyPage == KeyPage.LETTERS,
                    onClick = {
                        tapHaptic(KeyHapticCategory.ACTIONS)
                        when (keyPage) {
                            KeyPage.LETTERS -> {
                                shiftState = when (shiftState) {
                                    ShiftState.OFF -> ShiftState.ONCE
                                    ShiftState.ONCE -> ShiftState.LOCKED
                                    ShiftState.LOCKED -> ShiftState.OFF
                                }
                            }
                            KeyPage.SYMBOLS_1 -> keyPage = KeyPage.SYMBOLS_2
                            KeyPage.SYMBOLS_2 -> keyPage = KeyPage.SYMBOLS_1
                        }
                    },
                ) {
                    if (keyPage == KeyPage.LETTERS) {
                        Icon(
                            imageVector = when (shiftState) {
                                ShiftState.LOCKED -> Icons.Filled.KeyboardCapslock
                                ShiftState.ONCE -> Icons.Filled.KeyboardCapslock
                                ShiftState.OFF -> Icons.Outlined.KeyboardCapslock
                            },
                            contentDescription = "Shift",
                            tint = if (shiftState == ShiftState.LOCKED) palette.accent else palette.keyText,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Text(
                            text = if (keyPage == KeyPage.SYMBOLS_1) "=\\<" else "?123",
                            fontFamily = DisplayFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.keyText,
                        )
                    }
                }

                val mid = row3.size / 2
                row3.forEachIndexed { idx, label ->
                    if (isSplit && idx == mid) {
                        Spacer(modifier = Modifier.width(44.dp))
                    }
                    KeyCap(
                        label = label,
                        onClick = { emitChar(label) },
                        modifier = Modifier
                            .weight(1f)
                            .height(keyHeight),
                    )
                }

                BackspaceKeyCap(
                    modifier = Modifier
                        .weight(1.4f)
                        .height(keyHeight)
                        .testTag("key_backspace"),
                    onDelete = {
                        tapHaptic(KeyHapticCategory.BACKSPACE)
                        controller.deleteBackward(1)
                    },
                    onRepeatDelete = {
                        tapHaptic(KeyHapticCategory.BACKSPACE_REPEAT)
                        controller.deleteBackward(1)
                    },
                )
            }

            // Bottom action row with scrubbing Spacebar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpecialKeyCap(
                    modifier = Modifier
                        .weight(1.45f)
                        .height(keyHeight)
                        .testTag("key_toggle_symbols"),
                    onClick = {
                        tapHaptic(KeyHapticCategory.ACTIONS)
                        keyPage = if (keyPage == KeyPage.LETTERS) KeyPage.SYMBOLS_1 else KeyPage.LETTERS
                    },
                ) {
                    Text(
                        text = if (keyPage == KeyPage.LETTERS) "?123" else "ABC",
                        fontFamily = DisplayFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.keyText,
                    )
                }

                if (settings.showEmojiKeyOnQwerty && !sessionInfo.isPasswordField && onOpenEmoji != null) {
                    SpecialKeyCap(
                        modifier = Modifier
                            .weight(0.95f)
                            .height(keyHeight)
                            .testTag("key_open_emoji"),
                        onClick = {
                            tapHaptic(KeyHapticCategory.ACTIONS)
                            onOpenEmoji()
                        },
                    ) {
                        Icon(
                            Icons.Filled.SentimentSatisfiedAlt,
                            contentDescription = "Open emoji, stickers and emoticons",
                            tint = palette.accent,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }

                KeyCap(
                    label = ",",
                    onClick = { emitChar(",") },
                    modifier = Modifier
                        .weight(0.9f)
                        .height(keyHeight),
                    isSpecial = true,
                )

                SpacebarTrackpadKey(
                    sensitivity = settings.trackpadSensitivity,
                    haptics = haptics,
                    settings = latestSettings,
                    scrubActive = scrubHint,
                    onScrubChange = { scrubHint = it },
                    onSpace = {
                        tapHaptic(KeyHapticCategory.SPACE)
                        controller.commitText(" ")
                        if (shiftState == ShiftState.ONCE) shiftState = ShiftState.OFF
                    },
                    onMoveCursor = { dx, dy ->
                        controller.moveCursor(dx, dy, extendSelection = false)
                    },
                    onLongPressPad = onOpenTrackpad,
                    modifier = Modifier
                        .weight(if (isSplit) 4.6f else 4.2f)
                        .height(keyHeight)
                        .testTag("key_spacebar"),
                )

                KeyCap(
                    label = ".",
                    onClick = { emitChar(".") },
                    modifier = Modifier
                        .weight(0.9f)
                        .height(keyHeight),
                    isSpecial = true,
                )

                Box(
                    modifier = Modifier
                        .weight(1.55f)
                        .height(keyHeight)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.accent)
                        .clickable {
                            tapHaptic(KeyHapticCategory.ACTIONS)
                            controller.performEnterOrAction()
                        }
                        .testTag("key_enter"),
                    contentAlignment = Alignment.Center,
                ) {
                    if (sessionInfo.imeActionLabel == "Enter") {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                            contentDescription = "Enter",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Text(
                            text = sessionInfo.imeActionLabel,
                            fontFamily = DisplayFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyRow(
    keys: List<String>,
    splitGap: Boolean,
    keyHeight: androidx.compose.ui.unit.Dp,
    isMono: Boolean = false,
    onKey: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val mid = keys.size / 2
        keys.forEachIndexed { index, key ->
            if (splitGap && index == mid) {
                Spacer(modifier = Modifier.width(44.dp))
            }
            KeyCap(
                label = key,
                isMono = isMono,
                onClick = { onKey(key) },
                modifier = Modifier
                    .weight(1f)
                    .height(keyHeight),
            )
        }
    }
}

@Composable
private fun KeyCap(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSpecial: Boolean = false,
    isMono: Boolean = false,
) {
    val palette = LocalKeyboardPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = when {
            pressed -> palette.keyPressed
            isSpecial -> palette.keySpecial
            else -> palette.keyNormal
        },
        animationSpec = tween(70),
        label = "keyBg",
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(0.75.dp, palette.border.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = if (isMono) MonoFontFamily else DisplayFontFamily,
            fontSize = if (isMono) 15.sp else 18.sp,
            fontWeight = FontWeight.Medium,
            color = palette.keyText,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SpecialKeyCap(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    val bg = if (highlighted) palette.accent.copy(alpha = 0.22f) else palette.keySpecial
    val border = if (highlighted) palette.accent.copy(alpha = 0.7f) else palette.border.copy(alpha = 0.55f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(0.75.dp, border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun BackspaceKeyCap(
    modifier: Modifier = Modifier,
    onDelete: () -> Unit,
    onRepeatDelete: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    val scope = rememberCoroutineScope()
    var isHolding by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (isHolding) palette.keyPressed else palette.keySpecial)
            .border(0.75.dp, palette.border.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onDelete() },
                    onPress = {
                        isHolding = true
                        val repeatJob = scope.launch {
                            delay(380)
                            while (isHolding) {
                                onRepeatDelete()
                                delay(55)
                            }
                        }
                        tryAwaitRelease()
                        isHolding = false
                        repeatJob.cancel()
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.Backspace,
            contentDescription = "Backspace",
            tint = palette.keyText,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SpacebarTrackpadKey(
    sensitivity: Float,
    haptics: KeyboardHapticController,
    settings: KeyboardSettings,
    scrubActive: Boolean,
    onScrubChange: (Boolean) -> Unit,
    onSpace: () -> Unit,
    onMoveCursor: (Int, Int) -> Unit,
    onLongPressPad: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val density = LocalDensity.current
    val latestSettings by rememberUpdatedState(settings)
    val stepX = with(density) { (14.dp / sensitivity).toPx().coerceAtLeast(10f) }
    val stepY = with(density) { (26.dp / sensitivity).toPx().coerceAtLeast(20f) }
    var accX by remember { mutableFloatStateOf(0f) }
    var accY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (scrubActive) palette.accent.copy(alpha = 0.22f) else palette.keyNormal)
            .border(
                width = if (scrubActive) 1.dp else 0.75.dp,
                color = if (scrubActive) palette.accent else palette.border.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp),
            )
            .pointerInput(stepX, stepY) {
                detectTapGestures(
                    onTap = { onSpace() },
                    onLongPress = {
                        haptics.perform(KeyHapticCategory.LONG_PRESS, latestSettings)
                        onLongPressPad()
                    },
                )
            }
            .pointerInput(stepX, stepY) {
                detectDragGestures(
                    onDragStart = {
                        accX = 0f
                        accY = 0f
                        onScrubChange(true)
                    },
                    onDragEnd = {
                        onScrubChange(false)
                        accX = 0f
                        accY = 0f
                    },
                    onDragCancel = {
                        onScrubChange(false)
                        accX = 0f
                        accY = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accX += dragAmount.x
                        accY += dragAmount.y
                        val dxSteps = (accX / stepX).toInt()
                        val dySteps = (accY / stepY).toInt()
                        if (dxSteps != 0 || dySteps != 0) {
                            accX -= dxSteps * stepX
                            accY -= dySteps * stepY
                            haptics.perform(KeyHapticCategory.TRACKPAD_TICK, latestSettings)
                            onMoveCursor(dxSteps, dySteps)
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (scrubActive) {
                Icon(
                    imageVector = Icons.Filled.SpaceBar,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Cursor Scrub",
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = palette.accent,
                )
            } else {
                Text(
                    text = "KeyScribe · Slide for cursor",
                    fontFamily = DisplayFontFamily,
                    fontSize = 11.sp,
                    color = palette.keySubText,
                )
            }
        }
    }
}
