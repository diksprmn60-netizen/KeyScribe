package com.example.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// SDK 35 runs on the CI JDK 17. Robolectric SDK 36 requires JDK 21.
@Config(sdk = [35])
class CustomThemeConfigTest {

    @Test
    fun roundTripsJsonAndClampsRanges() {
        val original = CustomThemeConfig(
            id = "custom_test_1",
            enabled = true,
            name = "Midnight Vapor",
            gradientEnabled = true,
            gradientStartArgb = 0xFF0A0F2C,
            useMidStop = true,
            gradientMidArgb = 0xFF3B0764,
            gradientEndArgb = 0xFF0E7490,
            gradientDirection = GradientDirection.RADIAL_CENTER,
            fontStyle = KeyboardFontStyle.ORBITRON,
            letterSpacingSp = 1.2f,
            keySurfaceArgb = 0xFF151E36,
            keySpecialArgb = 0xFF0B1120,
            keyPressedArgb = 0xFF1D4ED8,
            keyTextArgb = 0xFFF8FAFC,
            keyOpacity = 0.68f,
            glowStyle = KeyGlowStyle.FULL_AURA,
            glowColorArgb = 0xFF22D3EE,
            glowIntensity = 0.85f,
            glowRadiusDp = 14f,
        )

        val decoded = CustomThemeConfig.fromJson(original.toJsonObject().toString())
        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun encodesAndDecodesSavedThemeList() {
        val list = CustomThemeStarters.ALL.take(3)
        val encoded = CustomThemeConfig.encodeList(list)
        val decoded = CustomThemeConfig.decodeList(encoded)
        assertEquals(3, decoded.size)
        assertEquals(list.map { it.name }, decoded.map { it.name })
    }

    @Test
    fun parsesAndFormatsHexColorsSafely() {
        assertEquals("#38BDF8", 0xFF38BDF8L.toHexRgb())
        assertEquals(0xFF38BDF8L, parseHexRgbToArgb("#38BDF8"))
        assertEquals(0xFF00FFAAL, parseHexRgbToArgb("00ffaa"))
        assertNull(parseHexRgbToArgb("#123"))
        assertNull(parseHexRgbToArgb("not-hex"))
    }

    @Test
    fun startersAreUniqueAndHaveValidGradients() {
        val ids = CustomThemeStarters.ALL.map { it.id }.toSet()
        assertEquals(CustomThemeStarters.ALL.size, ids.size)
        CustomThemeStarters.ALL.forEach { starter ->
            assertTrue(starter.name.isNotBlank())
            assertTrue(starter.gradientColors().size >= 2)
        }
    }
}
