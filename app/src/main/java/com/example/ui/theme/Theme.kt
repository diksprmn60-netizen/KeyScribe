package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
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

val KeyScribeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun KeyScribeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val keyboardPalette = if (darkTheme) DarkKeyboardPalette else LightKeyboardPalette

    CompositionLocalProvider(LocalKeyboardPalette provides keyboardPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = KeyScribeTypography,
            shapes = KeyScribeShapes,
            content = content,
        )
    }
}
