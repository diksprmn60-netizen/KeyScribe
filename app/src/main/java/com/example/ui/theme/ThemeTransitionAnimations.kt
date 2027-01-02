package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

const val THEME_COLOR_DURATION_MS = 420
const val GRADIENT_TRANSITION_DURATION_MS = 460
const val THEME_CONTROL_DURATION_MS = 220

/**
 * Normalizes any 0..N stop gradient list into exactly 3 stops `(start, mid, end)` so
 * 2-stop, 3-stop, and solid themes interpolate smoothly without popping mid-animation.
 */
fun normalizeGradientStops(
    colors: List<Color>,
    fallback: Color,
): Triple<Color, Color, Color> = when (colors.size) {
    0 -> Triple(fallback, fallback, fallback)
    1 -> Triple(colors[0], colors[0], colors[0])
    2 -> Triple(colors[0], lerp(colors[0], colors[1], 0.5f), colors[1])
    else -> Triple(colors.first(), colors[colors.size / 2], colors.last())
}

private data class GradientSnapshot(
    val gradientEnabled: Boolean,
    val direction: GradientDirection,
    val colors: List<Color>,
    val fallbackColor: Color,
)

/**
 * Smoothly animates a keyboard or preview card background across color changes,
 * solid-to-gradient toggles, and gradient direction changes using a GPU-friendly
 * `drawBehind` crossfade with zero extra allocations while idle.
 */
fun Modifier.animatedKeyboardGradientBackground(
    style: KeyboardVisualStyle,
    fallbackColor: Color,
    durationMillis: Int = GRADIENT_TRANSITION_DURATION_MS,
): Modifier = composed {
    val targetStops = normalizeGradientStops(style.gradientColors, fallbackColor)
    val animFallback by animateColorAsState(
        targetValue = fallbackColor,
        animationSpec = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing),
        label = "gradFallback",
    )
    val animStart by animateColorAsState(
        targetValue = if (style.gradientEnabled) targetStops.first else fallbackColor,
        animationSpec = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing),
        label = "gradStart",
    )
    val animMid by animateColorAsState(
        targetValue = if (style.gradientEnabled) targetStops.second else fallbackColor,
        animationSpec = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing),
        label = "gradMid",
    )
    val animEnd by animateColorAsState(
        targetValue = if (style.gradientEnabled) targetStops.third else fallbackColor,
        animationSpec = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing),
        label = "gradEnd",
    )

    val currentSnapshot = remember(style.gradientEnabled, style.gradientDirection, animStart, animMid, animEnd, animFallback) {
        GradientSnapshot(
            gradientEnabled = style.gradientEnabled,
            direction = style.gradientDirection,
            colors = listOf(animStart, animMid, animEnd),
            fallbackColor = animFallback,
        )
    }

    var previousSnapshot by remember { mutableStateOf<GradientSnapshot?>(null) }
    var lastDirection by remember { mutableStateOf(style.gradientDirection) }
    var lastEnabled by remember { mutableStateOf(style.gradientEnabled) }
    val crossfade = remember { Animatable(1f) }

    LaunchedEffect(style.gradientDirection, style.gradientEnabled) {
        if (lastDirection != style.gradientDirection || lastEnabled != style.gradientEnabled) {
            previousSnapshot = GradientSnapshot(
                gradientEnabled = lastEnabled,
                direction = lastDirection,
                colors = listOf(animStart, animMid, animEnd),
                fallbackColor = animFallback,
            )
            lastDirection = style.gradientDirection
            lastEnabled = style.gradientEnabled
            crossfade.snapTo(0f)
            crossfade.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing),
            )
            previousSnapshot = null
        }
    }

    drawBehind {
        val progress = crossfade.value
        val prev = previousSnapshot
        if (prev != null && progress < 0.999f) {
            if (prev.gradientEnabled && prev.colors.size >= 2) {
                drawRect(brush = prev.direction.createBrush(prev.colors, size))
            } else {
                drawRect(color = prev.fallbackColor)
            }
            if (currentSnapshot.gradientEnabled && currentSnapshot.colors.size >= 2) {
                drawRect(
                    brush = currentSnapshot.direction.createBrush(currentSnapshot.colors, size),
                    alpha = progress,
                )
            } else {
                drawRect(color = currentSnapshot.fallbackColor, alpha = progress)
            }
        } else {
            if (currentSnapshot.gradientEnabled && currentSnapshot.colors.size >= 2) {
                drawRect(brush = currentSnapshot.direction.createBrush(currentSnapshot.colors, size))
            } else {
                drawRect(color = currentSnapshot.fallbackColor)
            }
        }
    }
}

@Composable
fun rememberAnimatedKeyboardVisualStyle(
    target: KeyboardVisualStyle,
    fallbackColor: Color = ObsidianBg,
    durationMillis: Int = THEME_COLOR_DURATION_MS,
): KeyboardVisualStyle {
    val spec = remember(durationMillis) {
        tween<Color>(durationMillis = durationMillis, easing = FastOutSlowInEasing)
    }
    val floatSpec = remember(durationMillis) {
        tween<Float>(durationMillis = durationMillis, easing = FastOutSlowInEasing)
    }
    val stops = normalizeGradientStops(target.gradientColors, fallbackColor)
    val start by animateColorAsState(stops.first, spec, label = "vsStart")
    val mid by animateColorAsState(stops.second, spec, label = "vsMid")
    val end by animateColorAsState(stops.third, spec, label = "vsEnd")
    val glowColor by animateColorAsState(target.glowColor, spec, label = "vsGlowColor")
    val glowIntensity by animateFloatAsState(target.glowIntensity, floatSpec, label = "vsGlowIntensity")
    val glowRadiusDp by animateFloatAsState(target.glowRadiusDp, floatSpec, label = "vsGlowRadius")
    val letterSpacingSp by animateFloatAsState(target.letterSpacingSp, floatSpec, label = "vsLetterSpacing")

    return remember(target, start, mid, end, glowColor, glowIntensity, glowRadiusDp, letterSpacingSp) {
        target.copy(
            gradientColors = listOf(start, mid, end),
            glowColor = glowColor,
            glowIntensity = glowIntensity,
            glowRadiusDp = glowRadiusDp,
            letterSpacingSp = letterSpacingSp,
        )
    }
}

@Composable
fun animateKeyboardPalette(
    target: KeyboardPalette,
    durationMillis: Int = THEME_COLOR_DURATION_MS,
): KeyboardPalette {
    val spec = remember(durationMillis) {
        tween<Color>(durationMillis = durationMillis, easing = FastOutSlowInEasing)
    }
    val trayBackground by animateColorAsState(target.trayBackground, spec, label = "palTray")
    val toolbarBackground by animateColorAsState(target.toolbarBackground, spec, label = "palToolbar")
    val keyNormal by animateColorAsState(target.keyNormal, spec, label = "palKeyNormal")
    val keySpecial by animateColorAsState(target.keySpecial, spec, label = "palKeySpecial")
    val keyPressed by animateColorAsState(target.keyPressed, spec, label = "palKeyPressed")
    val keyText by animateColorAsState(target.keyText, spec, label = "palKeyText")
    val keySubText by animateColorAsState(target.keySubText, spec, label = "palKeySubText")
    val accent by animateColorAsState(target.accent, spec, label = "palAccent")
    val accentMath by animateColorAsState(target.accentMath, spec, label = "palAccentMath")
    val accentVoice by animateColorAsState(target.accentVoice, spec, label = "palAccentVoice")
    val border by animateColorAsState(target.border, spec, label = "palBorder")
    val canvasBg by animateColorAsState(target.canvasBg, spec, label = "palCanvasBg")
    val canvasGrid by animateColorAsState(target.canvasGrid, spec, label = "palCanvasGrid")
    val inkStroke by animateColorAsState(target.inkStroke, spec, label = "palInkStroke")

    return remember(
        trayBackground, toolbarBackground, keyNormal, keySpecial, keyPressed,
        keyText, keySubText, accent, accentMath, accentVoice, border,
        canvasBg, canvasGrid, inkStroke,
    ) {
        KeyboardPalette(
            trayBackground = trayBackground,
            toolbarBackground = toolbarBackground,
            keyNormal = keyNormal,
            keySpecial = keySpecial,
            keyPressed = keyPressed,
            keyText = keyText,
            keySubText = keySubText,
            accent = accent,
            accentMath = accentMath,
            accentVoice = accentVoice,
            border = border,
            canvasBg = canvasBg,
            canvasGrid = canvasGrid,
            inkStroke = inkStroke,
        )
    }
}

@Composable
fun animateKeyboardColorScheme(
    target: ColorScheme,
    durationMillis: Int = THEME_COLOR_DURATION_MS,
): ColorScheme {
    val spec = remember(durationMillis) {
        tween<Color>(durationMillis = durationMillis, easing = FastOutSlowInEasing)
    }
    val primary by animateColorAsState(target.primary, spec, label = "csPrimary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "csOnPrimary")
    val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "csPrimaryContainer")
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, spec, label = "csOnPrimaryContainer")
    val secondary by animateColorAsState(target.secondary, spec, label = "csSecondary")
    val onSecondary by animateColorAsState(target.onSecondary, spec, label = "csOnSecondary")
    val secondaryContainer by animateColorAsState(target.secondaryContainer, spec, label = "csSecondaryContainer")
    val onSecondaryContainer by animateColorAsState(target.onSecondaryContainer, spec, label = "csOnSecondaryContainer")
    val tertiary by animateColorAsState(target.tertiary, spec, label = "csTertiary")
    val onTertiary by animateColorAsState(target.onTertiary, spec, label = "csOnTertiary")
    val tertiaryContainer by animateColorAsState(target.tertiaryContainer, spec, label = "csTertiaryContainer")
    val onTertiaryContainer by animateColorAsState(target.onTertiaryContainer, spec, label = "csOnTertiaryContainer")
    val background by animateColorAsState(target.background, spec, label = "csBackground")
    val onBackground by animateColorAsState(target.onBackground, spec, label = "csOnBackground")
    val surface by animateColorAsState(target.surface, spec, label = "csSurface")
    val onSurface by animateColorAsState(target.onSurface, spec, label = "csOnSurface")
    val surfaceVariant by animateColorAsState(target.surfaceVariant, spec, label = "csSurfaceVariant")
    val onSurfaceVariant by animateColorAsState(target.onSurfaceVariant, spec, label = "csOnSurfaceVariant")
    val outline by animateColorAsState(target.outline, spec, label = "csOutline")
    val outlineVariant by animateColorAsState(target.outlineVariant, spec, label = "csOutlineVariant")
    val error by animateColorAsState(target.error, spec, label = "csError")
    val errorContainer by animateColorAsState(target.errorContainer, spec, label = "csErrorContainer")
    val onErrorContainer by animateColorAsState(target.onErrorContainer, spec, label = "csOnErrorContainer")

    return remember(
        target, primary, onPrimary, primaryContainer, onPrimaryContainer,
        secondary, onSecondary, secondaryContainer, onSecondaryContainer,
        tertiary, onTertiary, tertiaryContainer, onTertiaryContainer,
        background, onBackground, surface, onSurface,
        surfaceVariant, onSurfaceVariant, outline, outlineVariant,
        error, errorContainer, onErrorContainer,
    ) {
        target.copy(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            background = background,
            onBackground = onBackground,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            outline = outline,
            outlineVariant = outlineVariant,
            error = error,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
        )
    }
}
