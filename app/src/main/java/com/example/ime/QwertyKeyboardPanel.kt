package com.example.ime

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.KeyboardCapslock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material.icons.outlined.KeyboardCapslock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.KeyboardLayoutMode
import com.example.data.KeyboardSettings
import com.example.data.KeyboardStylePreset
import com.example.data.KeyboardWidthMode
import com.example.data.SwipeGestureAction
import com.example.data.SwipeGestureDetectorLogic
import com.example.data.SwipeGestureDirection
import com.example.text.AutoCorrectRule
import com.example.text.TextPredictionEngine
import com.example.text.TextShortcut
import com.example.text.TextShortcutsRepository
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.LocalKeyboardVisualStyle
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.keyCapGlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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
    shortcuts: List<TextShortcut> = emptyList(),
    autoCorrectRules: List<AutoCorrectRule> = emptyList(),
    learnedWords: Map<String, Int> = emptyMap(),
    onWordCommitted: (String) -> Unit = {},
    onAutoCorrected: (original: String, corrected: String) -> Unit = { _, _ -> },
    onShortcutExpanded: (String, String) -> Unit = { _, _ -> },
    onMacroExpanded: ((trigger: String, originalTyped: String, insertedText: String) -> Unit)? = null,
    onResolveClipboard: () -> String = { "" },
    onStylusDetected: () -> Unit,
    onOpenTrackpad: () -> Unit,
    onOpenEmoji: (() -> Unit)? = null,
    onOpenVoice: (() -> Unit)? = null,
    onEnterEditMode: () -> Unit = {},
    isEditMode: Boolean = false,
    onSwipeGesture: (SwipeGestureDirection, SwipeGestureAction) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    if (settings.stylePreset == KeyboardStylePreset.T9) {
        T9KeyboardPanel(
            controller = controller,
            settings = settings,
            sessionInfo = sessionInfo,
            shortcuts = shortcuts,
            autoCorrectRules = autoCorrectRules,
            onWordCommitted = onWordCommitted,
            onShortcutExpanded = onShortcutExpanded,
            onMacroExpanded = onMacroExpanded,
            onResolveClipboard = onResolveClipboard,
            modifier = modifier,
        )
        return
    }
    val palette = LocalKeyboardPalette.current
    val haptics = rememberKeyboardHapticController()
    val density = LocalDensity.current
    val latestSettings by rememberUpdatedState(settings)
    val latestOnSwipeGesture by rememberUpdatedState(onSwipeGesture)
    val latestShortcuts by rememberUpdatedState(shortcuts)
    val latestAutoCorrectRules by rememberUpdatedState(autoCorrectRules)
    val latestLearnedWords by rememberUpdatedState(learnedWords)
    var shiftState by remember { mutableStateOf(ShiftState.ONCE) }
    var keyPage by remember { mutableStateOf(KeyPage.LETTERS) }
    var scrubHint by remember { mutableStateOf(false) }
    // Allows instant one-tap hand flip or full-width expand right on the keyboard
    var widthOverride by remember(settings.keyboardWidthMode) {
        mutableStateOf<KeyboardWidthMode?>(null)
    }
    val effectiveWidthMode = widthOverride ?: settings.keyboardWidthMode

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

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

    fun commitSpaceWithExpansion() {
        tapHaptic(KeyHapticCategory.SPACE)
        val isPrivate = sessionInfo.isPasswordField || sessionInfo.isIncognitoField
        val canExpand = latestSettings.autoExpandShortcuts && !isPrivate
        val (_, activeWord) = if (!isPrivate) {
            controller.getWordContext()
        } else {
            "" to ""
        }
        if (canExpand) {
            val rawBefore = controller.getTextBeforeCursor(48)
            val macroToken = TextShortcutsRepository.extractMacroTokenBeforeCursor(rawBefore)
            val matchedTokenAndShortcut = when {
                macroToken.isNotEmpty() -> {
                    TextShortcutsRepository.matchExpansion(macroToken, latestShortcuts)?.let { macroToken to it }
                }
                else -> null
            } ?: activeWord.takeIf { it.isNotEmpty() }?.let { word ->
                TextShortcutsRepository.matchExpansion(word, latestShortcuts)?.let { word to it }
            }
            if (matchedTokenAndShortcut != null) {
                val (typedToken, match) = matchedTokenAndShortcut
                val safeClipboard = if (!latestSettings.incognitoMode &&
                    TextShortcutsRepository.hasDynamicVariables(match.expansion)
                ) {
                    onResolveClipboard()
                } else {
                    ""
                }
                val resolved = TextShortcutsRepository.resolveMacros(
                    template = match.expansion,
                    clipboardText = safeClipboard,
                )
                val inserted = if (match.appendSpace) "$resolved " else resolved
                controller.replaceWordBeforeCursor(typedToken.length, inserted)
                onShortcutExpanded(match.trigger, resolved)
                onMacroExpanded?.invoke(match.trigger, typedToken, inserted)
                if (shiftState == ShiftState.ONCE) shiftState = ShiftState.OFF
                return
            }
        }
        val canAutoCorrect = latestSettings.autocorrectEnabled &&
            latestSettings.autoApplyAutocorrectOnSpace &&
            !sessionInfo.isPasswordField &&
            !sessionInfo.isIncognitoField
        if (canAutoCorrect && activeWord.length >= 2) {
            val fix = TextPredictionEngine.bestAutoCorrect(
                currentWord = activeWord,
                activeLanguages = latestSettings.activeLanguages,
                learnedWords = latestLearnedWords,
                customAutoCorrectRules = latestAutoCorrectRules,
            )
            if (fix != null && fix.text != activeWord) {
                controller.replaceWordBeforeCursor(activeWord.length, "${fix.text} ")
                onAutoCorrected(activeWord, fix.text)
                if (shiftState == ShiftState.ONCE) shiftState = ShiftState.OFF
                return
            }
        }
        controller.commitText(" ")
        if (activeWord.length >= 2 && !sessionInfo.isPasswordField && !sessionInfo.isIncognitoField) {
            onWordCommitted(activeWord)
        }
        if (shiftState == ShiftState.ONCE) shiftState = ShiftState.OFF
    }

    // Cache transformed key rows to minimize allocations & recomposition latency during fast typing
    val row1 = remember(keyPage, shiftState) {
        when (keyPage) {
            KeyPage.LETTERS -> if (shiftState != ShiftState.OFF) ALPHA_ROW_1.map { it.uppercase() } else ALPHA_ROW_1
            KeyPage.SYMBOLS_1 -> SYM1_ROW_1
            KeyPage.SYMBOLS_2 -> SYM2_ROW_1
        }
    }
    val row2 = remember(keyPage, shiftState) {
        when (keyPage) {
            KeyPage.LETTERS -> if (shiftState != ShiftState.OFF) ALPHA_ROW_2.map { it.uppercase() } else ALPHA_ROW_2
            KeyPage.SYMBOLS_1 -> SYM1_ROW_2
            KeyPage.SYMBOLS_2 -> SYM2_ROW_2
        }
    }
    val row3 = remember(keyPage, shiftState) {
        when (keyPage) {
            KeyPage.LETTERS -> if (shiftState != ShiftState.OFF) ALPHA_ROW_3.map { it.uppercase() } else ALPHA_ROW_3
            KeyPage.SYMBOLS_1 -> SYM1_ROW_3
            KeyPage.SYMBOLS_2 -> SYM2_ROW_3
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
            .pointerInput(isEditMode, settings.swipeGesturesEnabled, settings.swipeGestureSensitivity) {
                if (!isEditMode && latestSettings.swipeGesturesEnabled) {
                    val triggerPx = with(density) {
                        latestSettings.swipeGestureSensitivity.triggerDistanceDp.dp.toPx()
                    }
                    awaitEachGesture {
                        val firstDownEvent = awaitPointerEvent(PointerEventPass.Main)
                        val down = firstDownEvent.changes.firstOrNull { it.changedToDown() } ?: return@awaitEachGesture
                        if (firstDownEvent.changes.count { it.pressed } > 1) return@awaitEachGesture
                        val pointerId = down.id
                        val startPos = down.position
                        var triggered = false
                        while (true) {
                            val pass = if (triggered) PointerEventPass.Initial else PointerEventPass.Main
                            val event = awaitPointerEvent(pass)
                            if (event.changes.count { it.pressed } > 1) {
                                break
                            }
                            val tracked = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!triggered && tracked.isConsumed) {
                                break
                            }
                            if (!tracked.pressed || tracked.changedToUp()) {
                                if (triggered) tracked.consume()
                                break
                            }
                            if (!triggered) {
                                val dx = tracked.position.x - startPos.x
                                val dy = tracked.position.y - startPos.y
                                val direction = SwipeGestureDetectorLogic.resolveDirection(
                                    dx = dx,
                                    dy = dy,
                                    triggerDistancePx = triggerPx,
                                )
                                if (direction != null) {
                                    val action = when (direction) {
                                        SwipeGestureDirection.LEFT -> latestSettings.swipeLeftAction
                                        SwipeGestureDirection.RIGHT -> latestSettings.swipeRightAction
                                        SwipeGestureDirection.UP -> latestSettings.swipeUpAction
                                        SwipeGestureDirection.DOWN -> latestSettings.swipeDownAction
                                    }
                                    if (action != SwipeGestureAction.NONE) {
                                        triggered = true
                                        tracked.consume()
                                        if (action == SwipeGestureAction.TOGGLE_CAPS) {
                                            tapHaptic(KeyHapticCategory.ACTIONS)
                                            if (keyPage != KeyPage.LETTERS) {
                                                keyPage = KeyPage.LETTERS
                                            }
                                            shiftState = when (shiftState) {
                                                ShiftState.OFF -> ShiftState.ONCE
                                                ShiftState.ONCE -> ShiftState.LOCKED
                                                ShiftState.LOCKED -> ShiftState.OFF
                                            }
                                        } else {
                                            latestOnSwipeGesture(direction, action)
                                        }
                                    } else {
                                        break
                                    }
                                }
                            } else {
                                tracked.consume()
                            }
                        }
                    }
                }
            }
            .padding(horizontal = 4.dp, vertical = if (isLandscape) 1.dp else 3.dp)
    ) {
        val availableWidth = maxWidth
        val compactLandscape4Row = shouldUseCompactLandscape4Row(
            isLandscape = isLandscape,
            landscapeAutoAdjust = settings.landscapeAutoAdjust,
            landscapeLayoutMode = settings.landscapeLayoutMode,
        )
        val isSplit = shouldUseSplitKeyboardLayout(
            layoutMode = settings.layoutMode,
            isLandscape = isLandscape,
            landscapeAutoAdjust = settings.landscapeAutoAdjust,
            availableWidthDp = availableWidth.value,
            landscapeLayoutMode = settings.landscapeLayoutMode,
        )
        val keyboardMaxWidth = adaptiveKeyboardMaxWidthDp(availableWidth.value).dp
        val splitGapWidth = if (availableWidth >= 680.dp) 60.dp else 44.dp
        val keyboardWidthFraction = settings.keyboardWidthPercent.coerceIn(70, 100) / 100f
        val keyHeight = when {
            compactLandscape4Row ->
                (settings.keyHeightDp * 0.62f).roundToInt().coerceIn(28, 38).dp
            settings.landscapeAutoAdjust && isLandscape ->
                (settings.keyHeightDp * 0.72f).roundToInt().coerceIn(28, 46).dp
            availableWidth >= 600.dp -> (settings.keyHeightDp + 4).coerceAtMost(84).dp
            else -> settings.keyHeightDp.coerceIn(32, 80).dp
        }
        val numRowHeight = if (settings.landscapeAutoAdjust && isLandscape) {
            (keyHeight.value * 0.72f).roundToInt().coerceIn(24, 34).dp
        } else {
            (keyHeight.value * 0.78f).roundToInt().coerceIn(28, 46).dp
        }
        val keyIconSize = if (compactLandscape4Row) {
            settings.keyIconSizeDp.coerceIn(14, 20).dp
        } else {
            settings.keyIconSizeDp.coerceIn(14, 28).dp
        }
        val keyGap = if (compactLandscape4Row) {
            settings.keyGapDp.coerceIn(2, 6).dp
        } else {
            settings.keyGapDp.coerceIn(2, 12).dp
        }
        val rowGap = if (compactLandscape4Row) {
            3.dp
        } else if (settings.landscapeAutoAdjust && isLandscape) {
            (settings.keyRowGapDp * 0.6f).roundToInt().coerceIn(2, 6).dp
        } else {
            settings.keyRowGapDp.coerceIn(2, 12).dp
        }
        val bottomRowHeight = if (compactLandscape4Row) {
            (keyHeight.value * 1.04f).roundToInt().coerceIn(30, 40).dp
        } else {
            (keyHeight.value * settings.bottomRowScalePercent.coerceIn(85, 120) / 100f)
                .roundToInt()
                .coerceIn(34, 82)
                .dp
        }
        val cornerRadius = settings.keyCornerRadiusDp.coerceIn(4, 16).dp
        val keyFontSize = if (compactLandscape4Row) {
            (settings.keyFontSizeSp - 3).coerceIn(13, 18).sp
        } else if (settings.landscapeAutoAdjust && isLandscape) {
            (settings.keyFontSizeSp - 2).coerceIn(13, 22).sp
        } else {
            settings.keyFontSizeSp.coerceIn(13, 26).sp
        }
        val numFontSize = (keyFontSize.value - 3f).coerceIn(11f, 16f).sp
        val keyFontWeight = if (settings.keyFontBold) FontWeight.Bold else FontWeight.Medium
        val showInlineNumberHints = compactLandscape4Row && keyPage == KeyPage.LETTERS

        val keysContent: @Composable (Modifier) -> Unit = { colMod ->
            Column(
                modifier = colMod,
                verticalArrangement = Arrangement.spacedBy(rowGap),
            ) {
                if (settings.showNumberRow && keyPage == KeyPage.LETTERS && !compactLandscape4Row) {
                    KeyRow(
                        keys = NUMBER_ROW,
                        splitGap = isSplit,
                        keyHeight = numRowHeight,
                        keyGap = keyGap,
                        cornerRadius = cornerRadius,
                        fontSize = numFontSize,
                        fontWeight = keyFontWeight,
                        isMono = true,
                        onKey = { emitChar(it) },
                    )
                }

                KeyRow(
                    keys = row1,
                    splitGap = isSplit,
                    keyHeight = keyHeight,
                    keyGap = keyGap,
                    cornerRadius = cornerRadius,
                    fontSize = keyFontSize,
                    fontWeight = keyFontWeight,
                    cornerHints = if (showInlineNumberHints) NUMBER_ROW else emptyList(),
                    onKeyLongPress = if (showInlineNumberHints) {
                        { idx -> NUMBER_ROW.getOrNull(idx)?.let { digit -> emitChar(digit) } }
                    } else null,
                    onKey = { emitChar(it) },
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (keyPage == KeyPage.LETTERS) 12.dp else 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(keyGap),
                ) {
                    val mid = row2.size / 2
                    row2.forEachIndexed { idx, label ->
                        if (isSplit && idx == mid) {
                            Spacer(modifier = Modifier.width(splitGapWidth))
                        }
                        KeyCap(
                            label = label,
                            cornerRadius = cornerRadius,
                            fontSize = keyFontSize,
                            fontWeight = keyFontWeight,
                            onClick = { emitChar(label) },
                            modifier = Modifier
                                .weight(1f)
                                .height(keyHeight),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(keyGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SpecialKeyCap(
                        cornerRadius = cornerRadius,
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
                                modifier = Modifier.size(keyIconSize),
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
                            Spacer(modifier = Modifier.width(splitGapWidth))
                        }
                        KeyCap(
                            label = label,
                            cornerRadius = cornerRadius,
                            fontSize = keyFontSize,
                            fontWeight = keyFontWeight,
                            onClick = { emitChar(label) },
                            modifier = Modifier
                                .weight(1f)
                                .height(keyHeight),
                        )
                    }

                    BackspaceKeyCap(
                        cornerRadius = cornerRadius,
                        iconSize = keyIconSize,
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
                        onSwipeLeftDeleteWord = if (settings.swipeGesturesEnabled && settings.backspaceSwipeDeleteWord) {
                            {
                                tapHaptic(KeyHapticCategory.BACKSPACE)
                                controller.deleteLastWord()
                            }
                        } else {
                            null
                        },
                    )
                }

                // Bottom action row with scrubbing Spacebar & smart shortcut expansion
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(keyGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SpecialKeyCap(
                        cornerRadius = cornerRadius,
                        modifier = Modifier
                            .weight(1.45f)
                            .height(bottomRowHeight)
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
                            cornerRadius = cornerRadius,
                            modifier = Modifier
                                .weight(0.95f)
                                .height(bottomRowHeight)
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
                                modifier = Modifier.size((keyIconSize.value - 1f).coerceAtLeast(14f).dp),
                            )
                        }
                    }

                    KeyCap(
                        label = ",",
                        cornerRadius = cornerRadius,
                        fontSize = keyFontSize,
                        fontWeight = keyFontWeight,
                        onClick = { emitChar(",") },
                        modifier = Modifier
                            .weight(0.9f)
                            .height(bottomRowHeight),
                        isSpecial = true,
                    )

                    SpacebarTrackpadKey(
                        sensitivity = settings.trackpadSensitivity,
                        haptics = haptics,
                        settings = latestSettings,
                        cornerRadius = cornerRadius,
                        spacebarLabel = settings.stylePreset.spacebarLabel,
                        scrubActive = scrubHint,
                        onScrubChange = { scrubHint = it },
                        onSpace = { commitSpaceWithExpansion() },
                        onMoveCursor = { dx, dy ->
                            controller.moveCursor(dx, dy, extendSelection = false)
                        },
                        onLongPressPad = onOpenTrackpad,
                        modifier = Modifier
                            .weight(if (onOpenVoice != null && !sessionInfo.isPasswordField) (if (isSplit) 3.9f else 3.55f) else (if (isSplit) 4.6f else 4.2f))
                            .height(bottomRowHeight)
                            .testTag("key_spacebar"),
                    )

                    if (!sessionInfo.isPasswordField && onOpenVoice != null) {
                        val voiceCd = androidx.compose.ui.res.stringResource(com.example.R.string.voice_open_dictation_cd)
                        SpecialKeyCap(
                            cornerRadius = cornerRadius,
                            modifier = Modifier
                                .weight(0.95f)
                                .height(bottomRowHeight)
                                .testTag("key_open_voice"),
                            onClick = {
                                tapHaptic(KeyHapticCategory.ACTIONS)
                                onOpenVoice()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = voiceCd,
                                tint = palette.accentVoice,
                                modifier = Modifier.size((keyIconSize.value - 1f).coerceAtLeast(14f).dp),
                            )
                        }
                    }

                    KeyCap(
                        label = ".",
                        cornerRadius = cornerRadius,
                        fontSize = keyFontSize,
                        fontWeight = keyFontWeight,
                        onClick = { emitChar(".") },
                        onLongPress = {
                            tapHaptic(KeyHapticCategory.LONG_PRESS)
                            onEnterEditMode()
                        },
                        showCornerCue = true,
                        modifier = Modifier
                            .weight(0.9f)
                            .height(bottomRowHeight)
                            .testTag("key_period"),
                        isSpecial = true,
                    )

                    Box(
                        modifier = Modifier
                            .weight(1.55f)
                            .height(bottomRowHeight)
                            .clip(RoundedCornerShape(cornerRadius))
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
                                modifier = Modifier.size(keyIconSize),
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

        if (effectiveWidthMode == KeyboardWidthMode.FULL || isLandscape) {
            keysContent(
                Modifier
                    .widthIn(max = keyboardMaxWidth)
                    .fillMaxWidth(keyboardWidthFraction)
                    .align(Alignment.Center)
            )
        } else {
            val isLeft = effectiveWidthMode == KeyboardWidthMode.ONE_HAND_LEFT
            Row(
                modifier = Modifier
                    .widthIn(max = keyboardMaxWidth)
                    .fillMaxWidth()
                    .align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!isLeft) {
                    OneHandRail(
                        pointingRight = true,
                        onFlipHand = { widthOverride = KeyboardWidthMode.ONE_HAND_LEFT },
                        onExpandFull = { widthOverride = KeyboardWidthMode.FULL },
                        modifier = Modifier.weight(0.18f),
                    )
                }
                Box(
                    modifier = Modifier.weight(0.82f),
                    contentAlignment = Alignment.Center,
                ) {
                    keysContent(Modifier.fillMaxWidth(keyboardWidthFraction))
                }
                if (isLeft) {
                    OneHandRail(
                        pointingRight = false,
                        onFlipHand = { widthOverride = KeyboardWidthMode.ONE_HAND_RIGHT },
                        onExpandFull = { widthOverride = KeyboardWidthMode.FULL },
                        modifier = Modifier.weight(0.18f),
                    )
                }
            }
        }
    }
}

@Composable
internal fun OneHandRail(
    pointingRight: Boolean,
    onFlipHand: () -> Unit,
    onExpandFull: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.toolbarBackground.copy(alpha = 0.7f))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconButton(onClick = onFlipHand, modifier = Modifier.testTag("one_hand_flip_btn")) {
            Icon(
                imageVector = if (pointingRight) {
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft
                } else {
                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                },
                contentDescription = "Switch one-handed side",
                tint = palette.accent,
            )
        }
        IconButton(onClick = onExpandFull, modifier = Modifier.testTag("one_hand_expand_btn")) {
            Icon(
                imageVector = Icons.Filled.OpenInFull,
                contentDescription = "Expand keyboard to full width",
                tint = palette.keySubText,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun KeyRow(
    keys: List<String>,
    splitGap: Boolean,
    keyHeight: Dp,
    keyGap: Dp,
    cornerRadius: Dp,
    fontSize: TextUnit,
    fontWeight: FontWeight = FontWeight.Medium,
    isMono: Boolean = false,
    cornerHints: List<String> = emptyList(),
    onKeyLongPress: ((Int) -> Unit)? = null,
    onKey: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(keyGap),
    ) {
        val mid = keys.size / 2
        keys.forEachIndexed { index, key ->
            if (splitGap && index == mid) {
                Spacer(modifier = Modifier.width(44.dp))
            }
            KeyCap(
                label = key,
                cornerRadius = cornerRadius,
                fontSize = fontSize,
                fontWeight = fontWeight,
                isMono = isMono,
                cornerHint = cornerHints.getOrNull(index),
                onLongPress = if (onKeyLongPress != null) {
                    { onKeyLongPress(index) }
                } else null,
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
    cornerRadius: Dp,
    fontSize: TextUnit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Medium,
    isSpecial: Boolean = false,
    isMono: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    showCornerCue: Boolean = false,
    cornerHint: String? = null,
) {
    val palette = LocalKeyboardPalette.current
    val visualStyle = LocalKeyboardVisualStyle.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    var longPressPressed by remember { mutableStateOf(false) }
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnLongPress by rememberUpdatedState(onLongPress)
    val visuallyPressed = pressed || longPressPressed
    val bg by animateColorAsState(
        targetValue = when {
            visuallyPressed -> palette.keyPressed
            isSpecial -> palette.keySpecial
            else -> palette.keyNormal
        },
        animationSpec = tween(durationMillis = 45),
        label = "keyBg",
    )

    val clickModifier = if (onLongPress != null) {
        Modifier.pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    longPressPressed = true
                    tryAwaitRelease()
                    longPressPressed = false
                },
                onTap = { latestOnClick() },
                onLongPress = { latestOnLongPress?.invoke() },
            )
        }
    } else {
        Modifier.clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                val s = if (visuallyPressed) 0.94f else 1f
                scaleX = s
                scaleY = s
            }
            .keyCapGlow(
                style = visualStyle,
                cornerRadius = cornerRadius,
                pressed = visuallyPressed,
                isAccentKey = isSpecial,
            )
            .clip(RoundedCornerShape(cornerRadius))
            .background(bg)
            .border(0.75.dp, palette.border.copy(alpha = 0.55f), RoundedCornerShape(cornerRadius))
            .then(clickModifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = when {
                visualStyle.isCustomActive -> visualStyle.fontFamily
                isMono -> MonoFontFamily
                else -> DisplayFontFamily
            },
            fontSize = fontSize,
            letterSpacing = visualStyle.letterSpacingSp.sp,
            fontWeight = fontWeight,
            color = palette.keyText,
            textAlign = TextAlign.Center,
        )
        if (!cornerHint.isNullOrBlank()) {
            Text(
                text = cornerHint,
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                color = palette.keySubText.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 4.dp),
            )
        } else if (showCornerCue) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 4.dp)
                    .size(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(palette.accent.copy(alpha = 0.65f)),
            )
        }
    }
}

@Composable
internal fun SpecialKeyCap(
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    val visualStyle = LocalKeyboardVisualStyle.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = when {
            pressed -> palette.keyPressed
            highlighted -> palette.accent.copy(alpha = 0.22f)
            else -> palette.keySpecial
        },
        animationSpec = tween(durationMillis = if (pressed) 45 else 140),
        label = "specialKeyBg",
    )
    val border by animateColorAsState(
        targetValue = if (highlighted) palette.accent.copy(alpha = 0.7f) else palette.border.copy(alpha = 0.55f),
        animationSpec = tween(durationMillis = 160),
        label = "specialKeyBorder",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                val s = if (pressed) 0.95f else 1f
                scaleX = s
                scaleY = s
            }
            .keyCapGlow(
                style = visualStyle,
                cornerRadius = cornerRadius,
                pressed = pressed,
                isAccentKey = highlighted,
            )
            .clip(RoundedCornerShape(cornerRadius))
            .background(bg)
            .border(0.75.dp, border, RoundedCornerShape(cornerRadius))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
internal fun BackspaceKeyCap(
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
    onDelete: () -> Unit,
    onRepeatDelete: () -> Unit,
    onSwipeLeftDeleteWord: (() -> Unit)? = null,
) {
    val palette = LocalKeyboardPalette.current
    val visualStyle = LocalKeyboardVisualStyle.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val latestOnSwipeLeftWord by rememberUpdatedState(onSwipeLeftDeleteWord)
    var isHolding by remember { mutableStateOf(false) }
    var isSwipingWord by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .graphicsLayer {
                val s = if (isHolding || isSwipingWord) 0.94f else 1f
                scaleX = s
                scaleY = s
            }
            .keyCapGlow(
                style = visualStyle,
                cornerRadius = cornerRadius,
                pressed = isHolding || isSwipingWord,
                isAccentKey = isSwipingWord,
            )
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                when {
                    isSwipingWord -> palette.accent.copy(alpha = 0.24f)
                    isHolding -> palette.keyPressed
                    else -> palette.keySpecial
                }
            )
            .border(
                width = if (isSwipingWord) 1.dp else 0.75.dp,
                color = if (isSwipingWord) palette.accent else palette.border.copy(alpha = 0.55f),
                shape = RoundedCornerShape(cornerRadius),
            )
            .pointerInput(onSwipeLeftDeleteWord != null) {
                if (onSwipeLeftDeleteWord != null) {
                    val firstTriggerPx = with(density) { 28.dp.toPx() }
                    val repeatStepPx = with(density) { 32.dp.toPx() }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var totalDx = 0f
                        var deletedInitial = false
                        val dragResult = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
                            if (overSlop < 0f) {
                                change.consume()
                                totalDx += overSlop
                            }
                        }
                        if (dragResult != null) {
                            isSwipingWord = true
                            isHolding = false
                            try {
                                horizontalDrag(dragResult.id) { change ->
                                    val dx = change.positionChange().x
                                    change.consume()
                                    totalDx += dx
                                    if (!deletedInitial && totalDx <= -firstTriggerPx) {
                                        deletedInitial = true
                                        totalDx += firstTriggerPx
                                        latestOnSwipeLeftWord?.invoke()
                                    } else if (deletedInitial && totalDx <= -repeatStepPx) {
                                        totalDx += repeatStepPx
                                        latestOnSwipeLeftWord?.invoke()
                                    }
                                }
                            } finally {
                                isSwipingWord = false
                            }
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { if (!isSwipingWord) onDelete() },
                    onPress = {
                        isHolding = true
                        val repeatJob = scope.launch {
                            delay(340)
                            while (isHolding && !isSwipingWord) {
                                onRepeatDelete()
                                delay(48)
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
            tint = if (isSwipingWord) palette.accent else palette.keyText,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun SpacebarTrackpadKey(
    sensitivity: Float,
    haptics: KeyboardHapticController,
    settings: KeyboardSettings,
    cornerRadius: Dp,
    spacebarLabel: String,
    scrubActive: Boolean,
    onScrubChange: (Boolean) -> Unit,
    onSpace: () -> Unit,
    onMoveCursor: (Int, Int) -> Unit,
    onLongPressPad: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val visualStyle = LocalKeyboardVisualStyle.current
    val density = LocalDensity.current
    val latestSettings by rememberUpdatedState(settings)
    val stepX = with(density) { (14.dp / sensitivity).toPx().coerceAtLeast(10f) }
    val stepY = with(density) { (26.dp / sensitivity).toPx().coerceAtLeast(20f) }
    var accX by remember { mutableFloatStateOf(0f) }
    var accY by remember { mutableFloatStateOf(0f) }
    var axisLock by remember { mutableStateOf(PrecisionAxisLock.NONE) }

    Box(
        modifier = modifier
            .keyCapGlow(
                style = visualStyle,
                cornerRadius = cornerRadius,
                pressed = scrubActive,
                isAccentKey = scrubActive,
            )
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (scrubActive) palette.accent.copy(alpha = 0.22f) else palette.keyNormal)
            .border(
                width = if (scrubActive) 1.dp else 0.75.dp,
                color = if (scrubActive) palette.accent else palette.border.copy(alpha = 0.55f),
                shape = RoundedCornerShape(cornerRadius),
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
            .pointerInput(stepX, stepY, sensitivity) {
                detectDragGestures(
                    onDragStart = {
                        accX = 0f
                        accY = 0f
                        axisLock = PrecisionAxisLock.NONE
                        onScrubChange(true)
                    },
                    onDragEnd = {
                        onScrubChange(false)
                        accX = 0f
                        accY = 0f
                        axisLock = PrecisionAxisLock.NONE
                    },
                    onDragCancel = {
                        onScrubChange(false)
                        accX = 0f
                        accY = 0f
                        axisLock = PrecisionAxisLock.NONE
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val res = PrecisionTrackpadMath.accumulateSteps(
                            rawDeltaX = dragAmount.x,
                            rawDeltaY = dragAmount.y,
                            prevAccX = accX,
                            prevAccY = accY,
                            stepSizeX = stepX,
                            stepSizeY = stepY,
                            userSensitivity = sensitivity,
                            currentLock = axisLock,
                            useAcceleration = true,
                        )
                        accX = res.remainderX
                        accY = res.remainderY
                        axisLock = res.axisLock
                        if (res.dxSteps != 0 || res.dySteps != 0) {
                            haptics.perform(KeyHapticCategory.TRACKPAD_TICK, latestSettings)
                            onMoveCursor(res.dxSteps, res.dySteps)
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
            } else if (spacebarLabel.isNotBlank()) {
                Text(
                    text = spacebarLabel,
                    fontFamily = if (visualStyle.isCustomActive) visualStyle.fontFamily else DisplayFontFamily,
                    fontSize = 11.sp,
                    letterSpacing = visualStyle.letterSpacingSp.sp,
                    color = palette.keySubText,
                )
            }
        }
    }
}
