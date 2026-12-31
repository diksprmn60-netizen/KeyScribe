package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardStylePresetTest {

    @Test
    fun selectablePresets_containsExpectedSixStyles() {
        val expected = listOf(
            KeyboardStylePreset.KEYSCRIBE,
            KeyboardStylePreset.SAMSUNG,
            KeyboardStylePreset.GOOGLE,
            KeyboardStylePreset.IOS,
            KeyboardStylePreset.FLEKSY,
            KeyboardStylePreset.T9,
        )
        assertEquals(expected, KeyboardStylePreset.SELECTABLE_PRESETS)
    }

    @Test
    fun infer_matchesEverySelectablePresetExactly() {
        for (preset in KeyboardStylePreset.SELECTABLE_PRESETS) {
            val inferred = KeyboardStylePreset.infer(
                keyHeightDp = preset.keyHeightDp,
                keyFontSizeSp = preset.keyFontSizeSp,
                keyGapDp = preset.keyGapDp,
                keyRowGapDp = preset.keyRowGapDp,
                keyCornerRadiusDp = preset.keyCornerRadiusDp,
                toolbarHeightDp = preset.toolbarHeightDp,
                toolbarIconSizeDp = preset.toolbarIconSizeDp,
                predictionBarHeightDp = preset.predictionBarHeightDp,
                bottomRowScalePercent = preset.bottomRowScalePercent,
            )
            assertEquals("Expected $preset to infer cleanly", preset, inferred)
        }
    }

    @Test
    fun infer_returnsCustomWhenAnySingleDimensionChanges() {
        val base = KeyboardStylePreset.SAMSUNG
        assertEquals(
            KeyboardStylePreset.CUSTOM,
            KeyboardStylePreset.infer(
                keyHeightDp = base.keyHeightDp + 1,
                keyFontSizeSp = base.keyFontSizeSp,
                keyGapDp = base.keyGapDp,
                keyRowGapDp = base.keyRowGapDp,
                keyCornerRadiusDp = base.keyCornerRadiusDp,
                toolbarHeightDp = base.toolbarHeightDp,
                toolbarIconSizeDp = base.toolbarIconSizeDp,
                predictionBarHeightDp = base.predictionBarHeightDp,
                bottomRowScalePercent = base.bottomRowScalePercent,
            ),
        )
        assertEquals(
            KeyboardStylePreset.CUSTOM,
            KeyboardStylePreset.infer(
                keyHeightDp = base.keyHeightDp,
                keyFontSizeSp = base.keyFontSizeSp,
                keyGapDp = base.keyGapDp,
                keyRowGapDp = base.keyRowGapDp,
                keyCornerRadiusDp = base.keyCornerRadiusDp,
                toolbarHeightDp = base.toolbarHeightDp - 2,
                toolbarIconSizeDp = base.toolbarIconSizeDp,
                predictionBarHeightDp = base.predictionBarHeightDp,
                bottomRowScalePercent = base.bottomRowScalePercent,
            ),
        )
        assertEquals(
            KeyboardStylePreset.CUSTOM,
            KeyboardStylePreset.infer(
                keyHeightDp = base.keyHeightDp,
                keyFontSizeSp = base.keyFontSizeSp,
                keyGapDp = base.keyGapDp,
                keyRowGapDp = base.keyRowGapDp,
                keyCornerRadiusDp = base.keyCornerRadiusDp,
                toolbarHeightDp = base.toolbarHeightDp,
                toolbarIconSizeDp = base.toolbarIconSizeDp,
                predictionBarHeightDp = base.predictionBarHeightDp,
                bottomRowScalePercent = base.bottomRowScalePercent + 4,
            ),
        )
    }

    @Test
    fun keyboardSettingsDefaults_matchKeyScribePreset() {
        val defaults = KeyboardSettings()
        val preset = KeyboardStylePreset.KEYSCRIBE
        assertEquals(preset, defaults.stylePreset)
        assertEquals(preset.keyHeightDp, defaults.keyHeightDp)
        assertEquals(preset.keyFontSizeSp, defaults.keyFontSizeSp)
        assertEquals(preset.keyGapDp, defaults.keyGapDp)
        assertEquals(preset.keyRowGapDp, defaults.keyRowGapDp)
        assertEquals(preset.keyCornerRadiusDp, defaults.keyCornerRadiusDp)
        assertEquals(preset.toolbarHeightDp, defaults.toolbarHeightDp)
        assertEquals(preset.toolbarIconSizeDp, defaults.toolbarIconSizeDp)
        assertEquals(preset.predictionBarHeightDp, defaults.predictionBarHeightDp)
        assertEquals(preset.bottomRowScalePercent, defaults.bottomRowScalePercent)
        assertEquals(preset.showNumberRow, defaults.showNumberRow)
        assertEquals(preset.keyFontBold, defaults.keyFontBold)
    }

    @Test
    fun allSelectablePresets_stayWithinSliderBounds() {
        for (p in KeyboardStylePreset.SELECTABLE_PRESETS) {
            assertTrue(p.keyHeightDp in 40..62)
            assertTrue(p.keyFontSizeSp in 13..22)
            assertTrue(p.keyGapDp in 2..8)
            assertTrue(p.keyRowGapDp in 2..10)
            assertTrue(p.keyCornerRadiusDp in 4..16)
            assertTrue(p.toolbarHeightDp in 36..64)
            assertTrue(p.toolbarIconSizeDp in 14..26)
            assertTrue(p.predictionBarHeightDp in 28..48)
            assertTrue(p.bottomRowScalePercent in 85..120)
        }
    }
}
