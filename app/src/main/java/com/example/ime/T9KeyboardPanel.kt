package com.example.ime

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.KeyboardSettings
import com.example.data.KeyboardWidthMode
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
import kotlin.math.roundToInt

/**
 * Input mode cycle for the classic T9 9-key phone keypad.
 */
enum class T9InputMode(val badge: String) {
    TITLE("Abc"),
    LOWER("abc"),
    UPPER("ABC"),
    NUMBERS("123");

    fun next(): T9InputMode = when (this) {
        TITLE -> LOWER
        LOWER -> UPPER
        UPPER -> NUMBERS
        NUMBERS -> TITLE
    }
}

/**
 * Descriptor for a single T9 keypad button.
 */
data class T9KeySpec(
    val primary: String,
    val subLetters: String,
    val sequence: String,
)

/**
 * Pure multi-tap mapping & cycling helper for classic 3x4 T9 phone keypads.
 */
object T9MultiTap {
    const val COMMIT_TIMEOUT_MS: Long = 750L

    val GRID_ROWS: List<List<T9KeySpec>> = listOf(
        listOf(
            T9KeySpec("1", ".,?!", ".,?!'-1"),
            T9KeySpec("2", "ABC", "abc2"),
            T9KeySpec("3", "DEF", "def3"),
        ),
        listOf(
            T9KeySpec("4", "GHI", "ghi4"),
            T9KeySpec("5", "JKL", "jkl5"),
            T9KeySpec("6", "MNO", "mno6"),
        ),
        listOf(
            T9KeySpec("7", "PQRS", "pqrs7"),
            T9KeySpec("8", "TUV", "tuv8"),
            T9KeySpec("9", "WXYZ", "wxyz9"),
        ),
        listOf(
            T9KeySpec("*", "+()", "*+()/@"),
            T9KeySpec("0", "␣", " 0"),
            T9KeySpec("#", "#&=", "#&%=$:"),
        ),
    )

    fun resolveChar(key: T9KeySpec, tapIndex: Int, mode: T9InputMode): String {
        if (mode == T9InputMode.NUMBERS) return key.primary
        val seq = key.sequence
        val safeIdx = ((tapIndex % seq.length) + seq.length) % seq.length
        val raw = seq[safeIdx].toString()
        return when (mode) {
            T9InputMode.TITLE, T9InputMode.UPPER -> raw.uppercase()
            T9InputMode.LOWER -> raw.lowercase()
            T9InputMode.NUMBERS -> key.primary
        }
    }
}

/**
 * Functional classic 3x4 T9 multi-tap keypad with live theme colors, customizable
 * button height/spacing/radius/boldness, smart shortcut expansion, and a side action rail.
 */
@Composable
fun T9KeyboardPanel(
    controller: InputController,
    settings: KeyboardSettings,
    sessionInfo: InputSessionInfo,
    shortcuts: List<TextShortcut> = emptyList(),
    autoCorrectRules: List<AutoCorrectRule> = emptyList(),
    onWordCommitted: (String) -> Unit = {},
    onShortcutExpanded: (String, String) -> Unit = { _, _ -> },
    onMacroExpanded: ((trigger: String, originalTyped: String, insertedText: String) -> Unit)? = null,
    onResolveClipboard: () -> String = { "" },
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val haptics = rememberKeyboardHapticController()
    val latestSettings by rememberUpdatedState(settings)
    val latestShortcuts by rememberUpdatedState(shortcuts)
    val latestAutoCorrectRules by rememberUpdatedState(autoCorrectRules)
    var inputMode by remember { mutableStateOf(T9InputMode.TITLE) }
    var activeKeyPrimary by remember { mutableStateOf<String?>(null) }
    var activeTapIndex by remember { mutableIntStateOf(0) }
    var pendingCommitToken by remember { mutableIntStateOf(0) }
    var widthOverride by remember(settings.keyboardWidthMode) {
        mutableStateOf<KeyboardWidthMode?>(null)
    }
    val effectiveWidthMode = widthOverride ?: settings.keyboardWidthMode
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    fun tapHaptic(category: KeyHapticCategory) {
        haptics.perform(category, latestSettings)
    }

    fun flushPendingComposing() {
        if (activeKeyPrimary != null) {
            controller.finishComposingText()
            activeKeyPrimary = null
            activeTapIndex = 0
            if (inputMode == T9InputMode.TITLE) {
                inputMode = T9InputMode.LOWER
            }
        }
    }

    // Auto-commit pending multi-tap letter after pause
    LaunchedEffect(pendingCommitToken, activeKeyPrimary) {
        if (activeKeyPrimary != null) {
            delay(T9MultiTap.COMMIT_TIMEOUT_MS)
            flushPendingComposing()
        }
    }

    fun commitSpaceWithExpansion() {
        tapHaptic(KeyHapticCategory.SPACE)
        flushPendingComposing()
        val isPrivate = sessionInfo.isPasswordField || sessionInfo.isIncognitoField
        val canExpand = latestSettings.autoExpandShortcuts && !isPrivate
        val (_, activeWord) = if (!isPrivate) {
            controller.getWordContext()
        } else {
            "" to ""
        }
        if (canExpand) {
            val macroToken = TextShortcutsRepository.extractMacroTokenBeforeCursor(
                controller.getTextBeforeCursor(48)
            )
            val matchedTokenAndShortcut = macroToken.takeIf { it.isNotEmpty() }?.let { tok ->
                TextShortcutsRepository.matchExpansion(tok, latestShortcuts)?.let { tok to it }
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
                customAutoCorrectRules = latestAutoCorrectRules,
            )
            if (fix != null && fix.text != activeWord) {
                controller.replaceWordBeforeCursor(activeWord.length, "${fix.text} ")
                return
            }
        }
        controller.commitText(" ")
        if (activeWord.length >= 2 && !sessionInfo.isPasswordField && !sessionInfo.isIncognitoField) {
            onWordCommitted(activeWord)
        }
    }

    fun handleT9Press(spec: T9KeySpec) {
        if (inputMode == T9InputMode.NUMBERS) {
            tapHaptic(KeyHapticCategory.LETTERS)
            flushPendingComposing()
            controller.commitText(spec.primary)
            return
        }
        if (spec.primary == "0") {
            commitSpaceWithExpansion()
            return
        }
        tapHaptic(KeyHapticCategory.LETTERS)
        if (activeKeyPrimary == spec.primary) {
            activeTapIndex = (activeTapIndex + 1) % spec.sequence.length
            val nextChar = T9MultiTap.resolveChar(spec, activeTapIndex, inputMode)
            controller.setComposingText(nextChar)
            pendingCommitToken++
        } else {
            flushPendingComposing()
            activeKeyPrimary = spec.primary
            activeTapIndex = 0
            val firstChar = T9MultiTap.resolveChar(spec, 0, inputMode)
            controller.setComposingText(firstChar)
            pendingCommitToken++
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag("t9_keyboard_panel"),
    ) {
        val availableWidth = maxWidth
        val keyboardMaxWidth = adaptiveKeyboardMaxWidthDp(availableWidth.value).dp
        val keyboardWidthFraction = settings.keyboardWidthPercent.coerceIn(80, 100) / 100f
        val keyHeight = when {
            settings.landscapeAutoAdjust && isLandscape ->
                (settings.keyHeightDp * 0.72f).roundToInt().coerceIn(38, 50).dp
            availableWidth >= 600.dp -> (settings.keyHeightDp + 4).coerceAtMost(76).dp
            else -> settings.keyHeightDp.coerceIn(44, 72).dp
        }
        val keyGap = settings.keyGapDp.coerceIn(2, 12).dp
        val rowGap = if (settings.landscapeAutoAdjust && isLandscape) {
            (settings.keyRowGapDp * 0.65f).roundToInt().coerceIn(2, 8).dp
        } else {
            settings.keyRowGapDp.coerceIn(2, 12).dp
        }
        val bottomRowHeight = (keyHeight.value * settings.bottomRowScalePercent.coerceIn(85, 120) / 100f)
            .roundToInt()
            .coerceIn(40, 82)
            .dp
        val cornerRadius = settings.keyCornerRadiusDp.coerceIn(4, 16).dp
        val primaryFontSize = if (settings.landscapeAutoAdjust && isLandscape) {
            (settings.keyFontSizeSp - 2).coerceIn(14, 24).sp
        } else {
            settings.keyFontSizeSp.coerceIn(15, 26).sp
        }
        val fontWeight = if (settings.keyFontBold) FontWeight.Bold else FontWeight.SemiBold

        val padContent: @Composable (Modifier) -> Unit = { colMod ->
            Row(
                modifier = colMod,
                horizontalArrangement = Arrangement.spacedBy(keyGap),
                verticalAlignment = Alignment.Top,
            ) {
                // 3x4 classic numeric/letter grid
                Column(
                    modifier = Modifier.weight(3.3f),
                    verticalArrangement = Arrangement.spacedBy(rowGap),
                ) {
                    T9MultiTap.GRID_ROWS.forEachIndexed { rowIdx, row ->
                        val rowHeight = if (rowIdx == 3) bottomRowHeight else keyHeight
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(keyGap),
                        ) {
                            row.forEach { spec ->
                                val isActiveKey = activeKeyPrimary == spec.primary
                                val isBottomAction = spec.primary == "*" || spec.primary == "#"
                                val subLabel = if (inputMode == T9InputMode.NUMBERS) {
                                    ""
                                } else if (inputMode == T9InputMode.LOWER) {
                                    spec.subLetters.lowercase()
                                } else {
                                    spec.subLetters
                                }
                                T9DigitKey(
                                    primary = spec.primary,
                                    subLabel = subLabel,
                                    highlighted = isActiveKey,
                                    isSpecial = isBottomAction,
                                    cornerRadius = cornerRadius,
                                    primaryFontSize = primaryFontSize,
                                    fontWeight = fontWeight,
                                    onClick = { handleT9Press(spec) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(rowHeight)
                                        .testTag("t9_key_${spec.primary}"),
                                )
                            }
                        }
                    }
                }

                // Classic right action rail (Backspace, Mode, Space, Enter)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(rowGap),
                ) {
                    BackspaceKeyCap(
                        cornerRadius = cornerRadius,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(keyHeight)
                            .testTag("key_backspace"),
                        onDelete = {
                            tapHaptic(KeyHapticCategory.BACKSPACE)
                            if (activeKeyPrimary != null) {
                                controller.setComposingText("")
                                activeKeyPrimary = null
                                activeTapIndex = 0
                            } else {
                                controller.deleteBackward(1)
                            }
                        },
                        onRepeatDelete = {
                            tapHaptic(KeyHapticCategory.BACKSPACE_REPEAT)
                            activeKeyPrimary = null
                            activeTapIndex = 0
                            controller.deleteBackward(1)
                        },
                    )
                    SpecialKeyCap(
                        cornerRadius = cornerRadius,
                        highlighted = inputMode == T9InputMode.NUMBERS || inputMode == T9InputMode.UPPER,
                        onClick = {
                            tapHaptic(KeyHapticCategory.ACTIONS)
                            flushPendingComposing()
                            inputMode = inputMode.next()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(keyHeight)
                            .testTag("t9_mode_toggle"),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = inputMode.badge,
                                fontFamily = MonoFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (inputMode == T9InputMode.NUMBERS || inputMode == T9InputMode.UPPER) {
                                    palette.accent
                                } else {
                                    palette.keyText
                                },
                            )
                            Text(
                                text = "mode",
                                fontSize = 9.sp,
                                color = palette.keySubText,
                            )
                        }
                    }
                    SpecialKeyCap(
                        cornerRadius = cornerRadius,
                        onClick = { commitSpaceWithExpansion() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(keyHeight)
                            .testTag("key_spacebar"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SpaceBar,
                            contentDescription = "Space",
                            tint = palette.keyText,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(bottomRowHeight)
                            .clip(RoundedCornerShape(cornerRadius))
                            .background(palette.accent)
                            .clickable {
                                tapHaptic(KeyHapticCategory.ACTIONS)
                                flushPendingComposing()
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
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (effectiveWidthMode == KeyboardWidthMode.FULL || isLandscape) {
            padContent(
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
                    padContent(Modifier.fillMaxWidth(keyboardWidthFraction))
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
private fun T9DigitKey(
    primary: String,
    subLabel: String,
    highlighted: Boolean,
    isSpecial: Boolean,
    cornerRadius: Dp,
    primaryFontSize: TextUnit,
    fontWeight: FontWeight,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val visualStyle = LocalKeyboardVisualStyle.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = when {
            pressed -> palette.keyPressed
            highlighted -> palette.accent.copy(alpha = 0.22f)
            isSpecial -> palette.keySpecial
            else -> palette.keyNormal
        },
        animationSpec = tween(durationMillis = if (pressed) 45 else 140),
        label = "t9KeyBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) palette.accent else palette.border.copy(alpha = 0.55f),
        animationSpec = tween(durationMillis = 160),
        label = "t9KeyBorder",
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
            .border(if (highlighted) 1.5.dp else 0.75.dp, borderColor, RoundedCornerShape(cornerRadius))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = primary,
                fontFamily = if (visualStyle.isCustomActive) visualStyle.fontFamily else DisplayFontFamily,
                fontSize = primaryFontSize,
                letterSpacing = visualStyle.letterSpacingSp.sp,
                fontWeight = fontWeight,
                color = if (highlighted) palette.accent else palette.keyText,
                lineHeight = (primaryFontSize.value + 1f).sp,
            )
            if (subLabel.isNotEmpty()) {
                Text(
                    text = subLabel,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (highlighted) palette.accent else palette.keySubText,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                )
            }
        }
    }
}
