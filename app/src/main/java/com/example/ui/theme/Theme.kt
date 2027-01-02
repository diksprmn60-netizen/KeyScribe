package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Rich built-in themes covering OLED pitch-black, light paper, and expressive dark palettes.
 */
enum class KeyboardThemePreset(
    val label: String,
    val isDark: Boolean,
    val swatchPrimary: Color,
    val swatchBg: Color,
) {
    AUTO("System", true, CyanElectric, ObsidianBg),
    OBSIDIAN("Obsidian", true, CyanElectric, ObsidianBg),
    PAPER("Paper", false, CyanLightPrimary, PaperBg),
    AMOLED("AMOLED", true, Color(0xFF38BDF8), Color(0xFF000000)),
    OCEAN("Ocean", true, Color(0xFF2DD4BF), Color(0xFF061523)),
    FOREST("Forest", true, Color(0xFF4ADE80), Color(0xFF071610)),
    SUNSET("Sunset", true, Color(0xFFFB923C), Color(0xFF1A0F14)),
    ROSE("Rose", true, Color(0xFFF472B6), Color(0xFF170D16)),
}

@Immutable
data class KeyboardPalette(
    val trayBackground: Color,
    val toolbarBackground: Color,
    val keyNormal: Color,
    val keySpecial: Color,
    val keyPressed: Color,
    val keyText: Color,
    val keySubText: Color,
    val accent: Color,
    val accentMath: Color,
    val accentVoice: Color,
    val border: Color,
    val canvasBg: Color,
    val canvasGrid: Color,
    val inkStroke: Color,
)

private val DarkKeyboardPalette = KeyboardPalette(
    trayBackground = Color(0xFF0A101D),
    toolbarBackground = Color(0xFF111A2E),
    keyNormal = SlateKeyCap,
    keySpecial = SlateKeyCapSpecial,
    keyPressed = SlateKeyCapPressed,
    keyText = TextOnDark,
    keySubText = TextMutedDark,
    accent = CyanElectric,
    accentMath = AmberMath,
    accentVoice = EmeraldReady,
    border = Color(0xFF283652),
    canvasBg = Color(0xFF0F172A),
    canvasGrid = Color(0xFF1E2E4A),
    inkStroke = Color(0xFF7DD3FC),
)

private val LightKeyboardPalette = KeyboardPalette(
    trayBackground = Color(0xFFE6ECF5),
    toolbarBackground = Color(0xFFF3F6FB),
    keyNormal = PaperKeyCap,
    keySpecial = PaperKeyCapSpecial,
    keyPressed = PaperKeyCapPressed,
    keyText = TextOnLight,
    keySubText = TextMutedLight,
    accent = CyanLightPrimary,
    accentMath = AmberLightSecondary,
    accentVoice = Color(0xFF059669),
    border = PaperOutline,
    canvasBg = Color(0xFFFAFCFF),
    canvasGrid = Color(0xFFDCE5F2),
    inkStroke = Color(0xFF0F172A),
)

private val AmoledKeyboardPalette = DarkKeyboardPalette.copy(
    trayBackground = Color(0xFF000000),
    toolbarBackground = Color(0xFF080A0F),
    keyNormal = Color(0xFF14171F),
    keySpecial = Color(0xFF0D1016),
    keyPressed = Color(0xFF232B3A),
    border = Color(0xFF1F2937),
    canvasBg = Color(0xFF05070B),
    canvasGrid = Color(0xFF161D29),
)

private val OceanKeyboardPalette = DarkKeyboardPalette.copy(
    trayBackground = Color(0xFF061523),
    toolbarBackground = Color(0xFF0B2034),
    keyNormal = Color(0xFF12304A),
    keySpecial = Color(0xFF0C2438),
    keyPressed = Color(0xFF1B4568),
    accent = Color(0xFF2DD4BF),
    border = Color(0xFF1E4463),
    canvasBg = Color(0xFF081B2C),
    canvasGrid = Color(0xFF143652),
    inkStroke = Color(0xFF5EEAD4),
)

private val ForestKeyboardPalette = DarkKeyboardPalette.copy(
    trayBackground = Color(0xFF071610),
    toolbarBackground = Color(0xFF0D231A),
    keyNormal = Color(0xFF143326),
    keySpecial = Color(0xFF0E261C),
    keyPressed = Color(0xFF1E4A38),
    accent = Color(0xFF4ADE80),
    border = Color(0xFF1F4D3A),
    canvasBg = Color(0xFF091B14),
    canvasGrid = Color(0xFF163A2B),
    inkStroke = Color(0xFF86EFAC),
)

private val SunsetKeyboardPalette = DarkKeyboardPalette.copy(
    trayBackground = Color(0xFF1A0F14),
    toolbarBackground = Color(0xFF26161D),
    keyNormal = Color(0xFF35202A),
    keySpecial = Color(0xFF291820),
    keyPressed = Color(0xFF4A2C3B),
    accent = Color(0xFFFB923C),
    accentMath = Color(0xFFFBBF24),
    border = Color(0xFF4B2D3B),
    canvasBg = Color(0xFF1F1218),
    canvasGrid = Color(0xFF3B222E),
    inkStroke = Color(0xFFFDBA74),
)

private val RoseKeyboardPalette = DarkKeyboardPalette.copy(
    trayBackground = Color(0xFF170D16),
    toolbarBackground = Color(0xFF231422),
    keyNormal = Color(0xFF321E30),
    keySpecial = Color(0xFF261624),
    keyPressed = Color(0xFF462A44),
    accent = Color(0xFFF472B6),
    border = Color(0xFF4A2A46),
    canvasBg = Color(0xFF1B101A),
    canvasGrid = Color(0xFF3A2037),
    inkStroke = Color(0xFFF9A8D4),
)

val LocalKeyboardPalette = staticCompositionLocalOf { DarkKeyboardPalette }

private val DarkColors = darkColorScheme(
    primary = CyanElectric,
    onPrimary = Color(0xFF052336),
    primaryContainer = CyanContainer,
    onPrimaryContainer = OnCyanContainer,
    secondary = AmberMath,
    onSecondary = Color(0xFF361902),
    secondaryContainer = AmberContainer,
    onSecondaryContainer = OnAmberContainer,
    tertiary = EmeraldReady,
    onTertiary = Color(0xFF022C22),
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = Color(0xFFA7F3D0),
    background = ObsidianBg,
    onBackground = TextOnDark,
    surface = SlateSurface,
    onSurface = TextOnDark,
    surfaceVariant = SlateSurfaceVariant,
    onSurfaceVariant = TextMutedDark,
    outline = SlateOutline,
    outlineVariant = SlateOutlineSubtle,
    error = RoseAlert,
    errorContainer = RoseContainer,
    onErrorContainer = Color(0xFFFFE4E6),
)

private val LightColors = lightColorScheme(
    primary = CyanLightPrimary,
    onPrimary = Color.White,
    primaryContainer = CyanLightContainer,
    onPrimaryContainer = OnCyanLightContainer,
    secondary = AmberLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = AmberLightContainer,
    onSecondaryContainer = OnAmberContainer,
    tertiary = Color(0xFF059669),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1FAE5),
    onTertiaryContainer = Color(0xFF064E3B),
    background = PaperBg,
    onBackground = TextOnLight,
    surface = PaperSurface,
    onSurface = TextOnLight,
    surfaceVariant = PaperSurfaceVariant,
    onSurfaceVariant = TextMutedLight,
    outline = PaperOutline,
    outlineVariant = PaperOutlineSubtle,
    error = Color(0xFFE11D48),
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF4C0519),
)

private fun colorsForPreset(preset: KeyboardThemePreset): ColorScheme = when (preset) {
    KeyboardThemePreset.OBSIDIAN, KeyboardThemePreset.AUTO -> DarkColors
    KeyboardThemePreset.PAPER -> LightColors
    KeyboardThemePreset.AMOLED -> DarkColors.copy(
        background = Color(0xFF000000),
        surface = Color(0xFF0A0D12),
        surfaceVariant = Color(0xFF141821),
        outline = Color(0xFF283140),
        outlineVariant = Color(0xFF171D26),
    )
    KeyboardThemePreset.OCEAN -> DarkColors.copy(
        primary = Color(0xFF2DD4BF),
        primaryContainer = Color(0xFF0D3B46),
        onPrimaryContainer = Color(0xFFCCFBF1),
        background = Color(0xFF061523),
        surface = Color(0xFF0C2135),
        surfaceVariant = Color(0xFF14314B),
        outline = Color(0xFF224D70),
        outlineVariant = Color(0xFF14334C),
    )
    KeyboardThemePreset.FOREST -> DarkColors.copy(
        primary = Color(0xFF4ADE80),
        primaryContainer = Color(0xFF0D3A24),
        onPrimaryContainer = Color(0xFFDCFCE7),
        background = Color(0xFF071610),
        surface = Color(0xFF0D231A),
        surfaceVariant = Color(0xFF153427),
        outline = Color(0xFF22523F),
        outlineVariant = Color(0xFF143628),
    )
    KeyboardThemePreset.SUNSET -> DarkColors.copy(
        primary = Color(0xFFFB923C),
        primaryContainer = Color(0xFF4D2315),
        onPrimaryContainer = Color(0xFFFFEDD5),
        background = Color(0xFF1A0F14),
        surface = Color(0xFF26161D),
        surfaceVariant = Color(0xFF352029),
        outline = Color(0xFF543241),
        outlineVariant = Color(0xFF38202A),
    )
    KeyboardThemePreset.ROSE -> DarkColors.copy(
        primary = Color(0xFFF472B6),
        primaryContainer = Color(0xFF4E1B3A),
        onPrimaryContainer = Color(0xFFFCE7F3),
        background = Color(0xFF170D16),
        surface = Color(0xFF231422),
        surfaceVariant = Color(0xFF321E30),
        outline = Color(0xFF51304D),
        outlineVariant = Color(0xFF351F33),
    )
}

private fun paletteForPreset(preset: KeyboardThemePreset): KeyboardPalette = when (preset) {
    KeyboardThemePreset.OBSIDIAN, KeyboardThemePreset.AUTO -> DarkKeyboardPalette
    KeyboardThemePreset.PAPER -> LightKeyboardPalette
    KeyboardThemePreset.AMOLED -> AmoledKeyboardPalette
    KeyboardThemePreset.OCEAN -> OceanKeyboardPalette
    KeyboardThemePreset.FOREST -> ForestKeyboardPalette
    KeyboardThemePreset.SUNSET -> SunsetKeyboardPalette
    KeyboardThemePreset.ROSE -> RoseKeyboardPalette
}

val KeyScribeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun KeyScribeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themePreset: KeyboardThemePreset = if (darkTheme) KeyboardThemePreset.OBSIDIAN else KeyboardThemePreset.PAPER,
    customTheme: CustomThemeConfig? = null,
    content: @Composable () -> Unit,
) {
    val effectivePreset = if (themePreset == KeyboardThemePreset.AUTO) {
        if (darkTheme) KeyboardThemePreset.OBSIDIAN else KeyboardThemePreset.PAPER
    } else {
        themePreset
    }
    val basePalette = paletteForPreset(effectivePreset)
    val isCustomActive = customTheme?.enabled == true
    val colorScheme = if (isCustomActive && customTheme != null) {
        val baseScheme = if (customTheme.isDark) DarkColors else LightColors
        val accentCol = argbToColor(customTheme.glowColorArgb)
        baseScheme.copy(
            primary = accentCol,
            background = argbToColor(customTheme.gradientStartArgb),
        )
    } else {
        colorsForPreset(effectivePreset)
    }
    val keyboardPalette = if (isCustomActive && customTheme != null) {
        customTheme.toKeyboardPalette(basePalette)
    } else {
        basePalette
    }
    val visualStyle = customTheme?.toVisualStyle() ?: KeyboardVisualStyle()

    val animatedColorScheme = animateKeyboardColorScheme(colorScheme)
    val animatedPalette = animateKeyboardPalette(keyboardPalette)
    val animatedVisualStyle = rememberAnimatedKeyboardVisualStyle(
        target = visualStyle,
        fallbackColor = keyboardPalette.trayBackground,
    )

    CompositionLocalProvider(
        LocalKeyboardPalette provides animatedPalette,
        LocalKeyboardVisualStyle provides animatedVisualStyle,
    ) {
        MaterialTheme(
            colorScheme = animatedColorScheme,
            typography = KeyScribeTypography,
            shapes = KeyScribeShapes,
            content = content,
        )
    }
}
