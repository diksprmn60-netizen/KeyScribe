package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max

// Additional local bundled Google Font families for the Advanced Theme Builder
val OutfitFontFamily = FontFamily(
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold),
    Font(R.font.outfit, FontWeight.Bold),
)

val PlayfairFontFamily = FontFamily(
    Font(R.font.playfair_display, FontWeight.Normal),
    Font(R.font.playfair_display, FontWeight.Medium),
    Font(R.font.playfair_display, FontWeight.SemiBold),
    Font(R.font.playfair_display, FontWeight.Bold),
)

val FredokaFontFamily = FontFamily(
    Font(R.font.fredoka, FontWeight.Normal),
    Font(R.font.fredoka, FontWeight.Medium),
    Font(R.font.fredoka, FontWeight.SemiBold),
    Font(R.font.fredoka, FontWeight.Bold),
)

val OrbitronFontFamily = FontFamily(
    Font(R.font.orbitron, FontWeight.Normal),
    Font(R.font.orbitron, FontWeight.Medium),
    Font(R.font.orbitron, FontWeight.SemiBold),
    Font(R.font.orbitron, FontWeight.Bold),
)

enum class KeyboardFontStyle(
    val label: String,
    val styleHint: String,
    val sampleGlyph: String,
) {
    SPACE_GROTESK("Space Grotesk", "Geometric", "Ag"),
    OUTFIT("Outfit", "Clean Sans", "Aa"),
    PLUS_JAKARTA("Jakarta Sans", "Balanced", "Ab"),
    JETBRAINS_MONO("JetBrains Mono", "Code Mono", "0x"),
    PLAYFAIR("Playfair", "Editorial Serif", "Qq"),
    FREDOKA("Fredoka", "Rounded Soft", "Hi"),
    ORBITRON("Orbitron", "Cyber Sci-Fi", "X9");

    fun fontFamily(): FontFamily = when (this) {
        SPACE_GROTESK -> DisplayFontFamily
        OUTFIT -> OutfitFontFamily
        PLUS_JAKARTA -> BodyFontFamily
        JETBRAINS_MONO -> MonoFontFamily
        PLAYFAIR -> PlayfairFontFamily
        FREDOKA -> FredokaFontFamily
        ORBITRON -> OrbitronFontFamily
    }
}

enum class GradientDirection(val label: String) {
    VERTICAL("Top → Down"),
    HORIZONTAL("Left → Right"),
    DIAGONAL_TL_BR("Diagonal ↘"),
    DIAGONAL_TR_BL("Diagonal ↙"),
    RADIAL_CENTER("Radial Glow"),
    RADIAL_TOP("Spotlight");

    fun createBrush(colors: List<Color>, size: Size): Brush {
        val safeColors = if (colors.size >= 2) colors else listOf(Color.Black, Color.DarkGray)
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        return when (this) {
            VERTICAL -> Brush.linearGradient(safeColors, Offset(w / 2f, 0f), Offset(w / 2f, h))
            HORIZONTAL -> Brush.linearGradient(safeColors, Offset(0f, h / 2f), Offset(w, h / 2f))
            DIAGONAL_TL_BR -> Brush.linearGradient(safeColors, Offset.Zero, Offset(w, h))
            DIAGONAL_TR_BL -> Brush.linearGradient(safeColors, Offset(w, 0f), Offset(0f, h))
            RADIAL_CENTER -> Brush.radialGradient(
                colors = safeColors,
                center = Offset(w / 2f, h / 2f),
                radius = max(w, h) * 0.72f,
            )
            RADIAL_TOP -> Brush.radialGradient(
                colors = safeColors,
                center = Offset(w / 2f, 0f),
                radius = max(w, h) * 0.95f,
            )
        }
    }
}

enum class KeyGlowStyle(val label: String, val subtitle: String) {
    NONE("Off", "Clean crisp borders"),
    BORDER_NEON("Neon Rim", "Luminous outer key edge"),
    INNER_HALO("Inner Halo", "Soft radial bloom inside keys"),
    BOTTOM_UNDERGLOW("Underglow", "Backlit LED strip under keys"),
    PRESS_BURST("Press Burst", "Ignites glow when tapped"),
    FULL_AURA("Full Aura", "Rim + ambient diffused halo"),
}

@Immutable
data class CustomThemeConfig(
    val id: String = "active",
    val enabled: Boolean = false,
    val name: String = "Cyber Neon",
    val gradientEnabled: Boolean = true,
    val gradientStartArgb: Long = 0xFF070B1E,
    val useMidStop: Boolean = true,
    val gradientMidArgb: Long = 0xFF16133B,
    val gradientEndArgb: Long = 0xFF0A2A43,
    val gradientDirection: GradientDirection = GradientDirection.DIAGONAL_TL_BR,
    val fontStyle: KeyboardFontStyle = KeyboardFontStyle.SPACE_GROTESK,
    val letterSpacingSp: Float = 0f,
    val keySurfaceArgb: Long = 0xFF151E36,
    val keySpecialArgb: Long = 0xFF0E1529,
    val keyPressedArgb: Long = 0xFF1E3A5F,
    val keyTextArgb: Long = 0xFFF1F5F9,
    val keyOpacity: Float = 0.84f,
    val glowStyle: KeyGlowStyle = KeyGlowStyle.BORDER_NEON,
    val glowColorArgb: Long = 0xFF38BDF8,
    val glowIntensity: Float = 0.65f,
    val glowRadiusDp: Float = 8f,
) {
    val isDark: Boolean
        get() = Color(gradientStartArgb.toInt()).luminance() < 0.45f

    fun gradientColors(): List<Color> = buildList {
        add(argbToColor(gradientStartArgb))
        if (useMidStop) add(argbToColor(gradientMidArgb))
        add(argbToColor(gradientEndArgb))
    }

    fun toKeyboardPalette(base: KeyboardPalette): KeyboardPalette {
        val textCol = argbToColor(keyTextArgb)
        val glowCol = argbToColor(glowColorArgb)
        val keyBase = argbToColor(keySurfaceArgb).copy(alpha = keyOpacity.coerceIn(0.25f, 1f))
        val keySpec = argbToColor(keySpecialArgb).copy(alpha = (keyOpacity * 0.96f).coerceIn(0.2f, 1f))
        val keyPress = argbToColor(keyPressedArgb)
        return base.copy(
            trayBackground = argbToColor(gradientStartArgb),
            toolbarBackground = argbToColor(gradientStartArgb).copy(alpha = if (gradientEnabled) 0.55f else 0.96f),
            keyNormal = keyBase,
            keySpecial = keySpec,
            keyPressed = keyPress,
            keyText = textCol,
            keySubText = textCol.copy(alpha = 0.68f),
            accent = glowCol,
            border = if (glowStyle == KeyGlowStyle.NONE) {
                textCol.copy(alpha = 0.18f)
            } else {
                glowCol.copy(alpha = (0.35f + glowIntensity * 0.45f).coerceIn(0.2f, 0.95f))
            },
            canvasBg = argbToColor(gradientStartArgb),
            canvasGrid = glowCol.copy(alpha = 0.18f),
            inkStroke = glowCol,
        )
    }

    fun toVisualStyle(): KeyboardVisualStyle = KeyboardVisualStyle(
        isCustomActive = enabled,
        gradientEnabled = enabled && gradientEnabled,
        gradientColors = gradientColors(),
        gradientDirection = gradientDirection,
        fontFamily = if (enabled) fontStyle.fontFamily() else DisplayFontFamily,
        letterSpacingSp = if (enabled) letterSpacingSp.coerceIn(-0.5f, 2.5f) else 0f,
        glowStyle = if (enabled) glowStyle else KeyGlowStyle.NONE,
        glowColor = argbToColor(glowColorArgb),
        glowIntensity = if (enabled) glowIntensity.coerceIn(0f, 1f) else 0f,
        glowRadiusDp = glowRadiusDp.coerceIn(2f, 24f),
    )

    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("id", id)
        put("enabled", enabled)
        put("name", name)
        put("gradientEnabled", gradientEnabled)
        put("gradientStartArgb", gradientStartArgb)
        put("useMidStop", useMidStop)
        put("gradientMidArgb", gradientMidArgb)
        put("gradientEndArgb", gradientEndArgb)
        put("gradientDirection", gradientDirection.name)
        put("fontStyle", fontStyle.name)
        put("letterSpacingSp", letterSpacingSp.toDouble())
        put("keySurfaceArgb", keySurfaceArgb)
        put("keySpecialArgb", keySpecialArgb)
        put("keyPressedArgb", keyPressedArgb)
        put("keyTextArgb", keyTextArgb)
        put("keyOpacity", keyOpacity.toDouble())
        put("glowStyle", glowStyle.name)
        put("glowColorArgb", glowColorArgb)
        put("glowIntensity", glowIntensity.toDouble())
        put("glowRadiusDp", glowRadiusDp.toDouble())
    }

    companion object {
        fun fromJson(raw: String): CustomThemeConfig? = runCatching {
            if (raw.isBlank()) return null
            fromJsonObject(JSONObject(raw))
        }.getOrNull()

        fun fromJsonObject(obj: JSONObject): CustomThemeConfig {
            val base = CustomThemeConfig()
            return CustomThemeConfig(
                id = obj.optString("id", base.id).ifBlank { base.id },
                enabled = obj.optBoolean("enabled", base.enabled),
                name = obj.optString("name", base.name).ifBlank { base.name },
                gradientEnabled = obj.optBoolean("gradientEnabled", base.gradientEnabled),
                gradientStartArgb = obj.optLong("gradientStartArgb", base.gradientStartArgb),
                useMidStop = obj.optBoolean("useMidStop", base.useMidStop),
                gradientMidArgb = obj.optLong("gradientMidArgb", base.gradientMidArgb),
                gradientEndArgb = obj.optLong("gradientEndArgb", base.gradientEndArgb),
                gradientDirection = GradientDirection.entries.find {
                    it.name == obj.optString("gradientDirection")
                } ?: base.gradientDirection,
                fontStyle = KeyboardFontStyle.entries.find {
                    it.name == obj.optString("fontStyle")
                } ?: base.fontStyle,
                letterSpacingSp = obj.optDouble("letterSpacingSp", base.letterSpacingSp.toDouble())
                    .toFloat().coerceIn(-0.5f, 2.5f),
                keySurfaceArgb = obj.optLong("keySurfaceArgb", base.keySurfaceArgb),
                keySpecialArgb = obj.optLong("keySpecialArgb", base.keySpecialArgb),
                keyPressedArgb = obj.optLong("keyPressedArgb", base.keyPressedArgb),
                keyTextArgb = obj.optLong("keyTextArgb", base.keyTextArgb),
                keyOpacity = obj.optDouble("keyOpacity", base.keyOpacity.toDouble())
                    .toFloat().coerceIn(0.25f, 1.0f),
                glowStyle = KeyGlowStyle.entries.find {
                    it.name == obj.optString("glowStyle")
                } ?: base.glowStyle,
                glowColorArgb = obj.optLong("glowColorArgb", base.glowColorArgb),
                glowIntensity = obj.optDouble("glowIntensity", base.glowIntensity.toDouble())
                    .toFloat().coerceIn(0f, 1f),
                glowRadiusDp = obj.optDouble("glowRadiusDp", base.glowRadiusDp.toDouble())
                    .toFloat().coerceIn(2f, 24f),
            )
        }

        fun encodeList(items: List<CustomThemeConfig>): String {
            val arr = JSONArray()
            items.forEach { arr.put(it.toJsonObject()) }
            return arr.toString()
        }

        fun decodeList(raw: String): List<CustomThemeConfig> = runCatching {
            if (raw.isBlank()) return emptyList()
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(fromJsonObject(obj))
                }
            }
        }.getOrDefault(emptyList())
    }
}

@Immutable
data class KeyboardVisualStyle(
    val isCustomActive: Boolean = false,
    val gradientEnabled: Boolean = false,
    val gradientColors: List<Color> = emptyList(),
    val gradientDirection: GradientDirection = GradientDirection.VERTICAL,
    val fontFamily: FontFamily = DisplayFontFamily,
    val letterSpacingSp: Float = 0f,
    val glowStyle: KeyGlowStyle = KeyGlowStyle.NONE,
    val glowColor: Color = CyanElectric,
    val glowIntensity: Float = 0f,
    val glowRadiusDp: Float = 8f,
)

val LocalKeyboardVisualStyle = staticCompositionLocalOf { KeyboardVisualStyle() }

fun argbToColor(argb: Long): Color = Color(argb.toInt())

fun Color.toUnsignedArgb(): Long = this.toArgb().toLong() and 0xFFFFFFFFL

fun Long.toHexRgb(): String = String.format("#%06X", this and 0xFFFFFFL)

fun parseHexRgbToArgb(raw: String): Long? {
    val clean = raw.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return null
    val parsed = clean.toLongOrNull(16) ?: return null
    return if (clean.length == 6) 0xFF000000L or parsed else parsed
}

/**
 * Draws the keyboard container's custom gradient brush behind all keys & strips when active.
 */
fun Modifier.keyboardGradientBackground(
    style: KeyboardVisualStyle,
    fallbackColor: Color,
): Modifier = drawBehind {
    if (style.gradientEnabled && style.gradientColors.size >= 2) {
        drawRect(brush = style.gradientDirection.createBrush(style.gradientColors, size))
    } else {
        drawRect(color = fallbackColor)
    }
}

/**
 * Draws hardware-friendly custom keycap glow effects (outer neon rim, inner halo,
 * bottom LED underglow, press-burst ignition, or full diffused aura).
 */
fun Modifier.keyCapGlow(
    style: KeyboardVisualStyle,
    cornerRadius: Dp,
    pressed: Boolean,
    isAccentKey: Boolean = false,
): Modifier {
    if (!style.isCustomActive || style.glowStyle == KeyGlowStyle.NONE || style.glowIntensity <= 0.01f) {
        return this
    }
    return drawBehind {
        val strength = style.glowIntensity.coerceIn(0f, 1f)
        val radiusPx = style.glowRadiusDp.dp.toPx()
        val cornerPx = cornerRadius.toPx()
        val boost = if (pressed) 1.35f else if (isAccentKey) 1.15f else 1f
        val glow = style.glowColor

        when (style.glowStyle) {
            KeyGlowStyle.NONE -> Unit
            KeyGlowStyle.BORDER_NEON -> {
                val layers = 3
                for (i in layers downTo 1) {
                    val spread = (radiusPx * 0.42f * i / layers)
                    val alpha = (0.14f * strength * boost / i).coerceIn(0f, 0.55f)
                    drawRoundRect(
                        color = glow.copy(alpha = alpha),
                        topLeft = Offset(-spread, -spread),
                        size = Size(size.width + spread * 2f, size.height + spread * 2f),
                        cornerRadius = CornerRadius(cornerPx + spread, cornerPx + spread),
                        style = Stroke(width = spread * 0.9f + 1.dp.toPx()),
                    )
                }
            }
            KeyGlowStyle.INNER_HALO -> {
                val haloAlpha = (0.36f * strength * boost).coerceIn(0f, 0.72f)
                drawRoundRect(
                    brush = Brush.radialGradient(
                        colors = listOf(glow.copy(alpha = haloAlpha), Color.Transparent),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = max(size.width, size.height) * (0.45f + strength * 0.35f),
                    ),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                )
            }
            KeyGlowStyle.BOTTOM_UNDERGLOW -> {
                val barHeight = (3.dp.toPx() + radiusPx * 0.25f).coerceAtMost(size.height * 0.35f)
                val barAlpha = (0.55f * strength * boost).coerceIn(0f, 0.95f)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, glow.copy(alpha = barAlpha * 0.45f), glow.copy(alpha = barAlpha)),
                        startY = size.height - barHeight,
                        endY = size.height + 2.dp.toPx(),
                    ),
                    topLeft = Offset(cornerPx * 0.35f, size.height - barHeight),
                    size = Size(size.width - cornerPx * 0.7f, barHeight + 2.dp.toPx()),
                    cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f),
                )
            }
            KeyGlowStyle.PRESS_BURST -> {
                if (pressed) {
                    val spread = radiusPx * 0.65f
                    drawRoundRect(
                        color = glow.copy(alpha = (0.42f * strength).coerceIn(0f, 0.78f)),
                        topLeft = Offset(-spread, -spread),
                        size = Size(size.width + spread * 2f, size.height + spread * 2f),
                        cornerRadius = CornerRadius(cornerPx + spread, cornerPx + spread),
                    )
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(glow.copy(alpha = 0.5f * strength), Color.Transparent),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = max(size.width, size.height) * 0.85f,
                        ),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                    )
                }
            }
            KeyGlowStyle.FULL_AURA -> {
                val spread = radiusPx * 0.55f
                drawRoundRect(
                    color = glow.copy(alpha = (0.18f * strength * boost).coerceIn(0f, 0.45f)),
                    topLeft = Offset(-spread, -spread),
                    size = Size(size.width + spread * 2f, size.height + spread * 2f),
                    cornerRadius = CornerRadius(cornerPx + spread, cornerPx + spread),
                )
                drawRoundRect(
                    brush = Brush.radialGradient(
                        colors = listOf(glow.copy(alpha = (0.28f * strength * boost).coerceIn(0f, 0.58f)), Color.Transparent),
                        center = Offset(size.width / 2f, size.height * 0.55f),
                        radius = max(size.width, size.height) * 0.8f,
                    ),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                )
            }
        }
    }
}

object CustomThemeStarters {
    val ALL: List<CustomThemeConfig> = listOf(
        CustomThemeConfig(
            id = "starter_cyber_neon",
            enabled = true,
            name = "Cyber Neon",
            gradientEnabled = true,
            gradientStartArgb = 0xFF070B1E,
            useMidStop = true,
            gradientMidArgb = 0xFF16133B,
            gradientEndArgb = 0xFF083344,
            gradientDirection = GradientDirection.DIAGONAL_TL_BR,
            fontStyle = KeyboardFontStyle.ORBITRON,
            letterSpacingSp = 0.8f,
            keySurfaceArgb = 0xFF111936,
            keySpecialArgb = 0xFF0A1026,
            keyPressedArgb = 0xFF164E63,
            keyTextArgb = 0xFFE0F2FE,
            keyOpacity = 0.80f,
            glowStyle = KeyGlowStyle.BORDER_NEON,
            glowColorArgb = 0xFF22D3EE,
            glowIntensity = 0.78f,
            glowRadiusDp = 10f,
        ),
        CustomThemeConfig(
            id = "starter_aurora_glass",
            enabled = true,
            name = "Aurora Glass",
            gradientEnabled = true,
            gradientStartArgb = 0xFF06202B,
            useMidStop = true,
            gradientMidArgb = 0xFF0F3D3E,
            gradientEndArgb = 0xFF1E1B4B,
            gradientDirection = GradientDirection.RADIAL_TOP,
            fontStyle = KeyboardFontStyle.OUTFIT,
            letterSpacingSp = 0.2f,
            keySurfaceArgb = 0xFF134E4A,
            keySpecialArgb = 0xFF0E2F3B,
            keyPressedArgb = 0xFF0F766E,
            keyTextArgb = 0xFFCCFBF1,
            keyOpacity = 0.56f,
            glowStyle = KeyGlowStyle.INNER_HALO,
            glowColorArgb = 0xFF2DD4BF,
            glowIntensity = 0.62f,
            glowRadiusDp = 12f,
        ),
        CustomThemeConfig(
            id = "starter_ember_forge",
            enabled = true,
            name = "Ember Forge",
            gradientEnabled = true,
            gradientStartArgb = 0xFF1A090D,
            useMidStop = true,
            gradientMidArgb = 0xFF2E1118,
            gradientEndArgb = 0xFF451A03,
            gradientDirection = GradientDirection.VERTICAL,
            fontStyle = KeyboardFontStyle.SPACE_GROTESK,
            letterSpacingSp = 0.3f,
            keySurfaceArgb = 0xFF2B1418,
            keySpecialArgb = 0xFF1F0D11,
            keyPressedArgb = 0xFF7C2D12,
            keyTextArgb = 0xFFFFEDD5,
            keyOpacity = 0.88f,
            glowStyle = KeyGlowStyle.BOTTOM_UNDERGLOW,
            glowColorArgb = 0xFFFB923C,
            glowIntensity = 0.82f,
            glowRadiusDp = 9f,
        ),
        CustomThemeConfig(
            id = "starter_sakura_dusk",
            enabled = true,
            name = "Sakura Dusk",
            gradientEnabled = true,
            gradientStartArgb = 0xFF1F102B,
            useMidStop = true,
            gradientMidArgb = 0xFF4A1D4E,
            gradientEndArgb = 0xFF831843,
            gradientDirection = GradientDirection.DIAGONAL_TR_BL,
            fontStyle = KeyboardFontStyle.FREDOKA,
            letterSpacingSp = 0.4f,
            keySurfaceArgb = 0xFF3B1940,
            keySpecialArgb = 0xFF2B1130,
            keyPressedArgb = 0xFF9D174D,
            keyTextArgb = 0xFFFCE7F3,
            keyOpacity = 0.72f,
            glowStyle = KeyGlowStyle.FULL_AURA,
            glowColorArgb = 0xFFF472B6,
            glowIntensity = 0.65f,
            glowRadiusDp = 11f,
        ),
        CustomThemeConfig(
            id = "starter_editorial_serif",
            enabled = true,
            name = "Editorial Serif",
            gradientEnabled = true,
            gradientStartArgb = 0xFFF8F4EC,
            useMidStop = false,
            gradientMidArgb = 0xFFEFE8DA,
            gradientEndArgb = 0xFFE7DEC9,
            gradientDirection = GradientDirection.VERTICAL,
            fontStyle = KeyboardFontStyle.PLAYFAIR,
            letterSpacingSp = 0.25f,
            keySurfaceArgb = 0xFFFFFCF7,
            keySpecialArgb = 0xFFEBE2D1,
            keyPressedArgb = 0xFFD9C9AD,
            keyTextArgb = 0xFF292524,
            keyOpacity = 0.94f,
            glowStyle = KeyGlowStyle.PRESS_BURST,
            glowColorArgb = 0xFFB45309,
            glowIntensity = 0.55f,
            glowRadiusDp = 8f,
        ),
        CustomThemeConfig(
            id = "starter_terminal_mono",
            enabled = true,
            name = "Matrix Mono",
            gradientEnabled = true,
            gradientStartArgb = 0xFF020605,
            useMidStop = false,
            gradientMidArgb = 0xFF041410,
            gradientEndArgb = 0xFF062118,
            gradientDirection = GradientDirection.RADIAL_CENTER,
            fontStyle = KeyboardFontStyle.JETBRAINS_MONO,
            letterSpacingSp = 0.6f,
            keySurfaceArgb = 0xFF081C15,
            keySpecialArgb = 0xFF04110D,
            keyPressedArgb = 0xFF14532D,
            keyTextArgb = 0xFF86EFAC,
            keyOpacity = 0.90f,
            glowStyle = KeyGlowStyle.BORDER_NEON,
            glowColorArgb = 0xFF4ADE80,
            glowIntensity = 0.72f,
            glowRadiusDp = 8f,
        ),
    )

    val QUICK_COLORS: List<Long> = listOf(
        0xFF070B1E, 0xFF0F172A, 0xFF1E1B4B, 0xFF3B0764,
        0xFF4C0519, 0xFF451A03, 0xFF06202B, 0xFF052E16,
        0xFF38BDF8, 0xFF22D3EE, 0xFF2DD4BF, 0xFF4ADE80,
        0xFFA3E635, 0xFFFACC15, 0xFFFB923C, 0xFFFB7185,
        0xFFF472B6, 0xFFC084FC, 0xFF818CF8, 0xFFF8FAFC,
        0xFFE2E8F0, 0xFF94A3B8, 0xFF334155, 0xFF000000,
    )
}
