package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class OrientationLayoutProfileTest {

    @Test
    fun portraitAndLandscapeProfilesStayIndependent() {
        val base = KeyboardSettings()
        val customPortrait = base.portraitProfile().copy(
            keyHeightDp = 56,
            keyboardWidthPercent = 94,
            toolbarHeightDp = 52,
            stripOrder = listOf(
                KeyboardStrip.TOOLBAR,
                KeyboardStrip.PREDICTION,
                KeyboardStrip.PROMPTER,
                KeyboardStrip.KEYBOARD,
            ),
        )
        val customLandscape = base.landscapeProfile().copy(
            keyHeightDp = 29,
            keyboardWidthPercent = 82,
            toolbarHeightDp = 30,
            showNumberRow = false,
            stripOrder = KeyboardStripOrder.DEFAULT,
        )

        val updated = base
            .withActiveProfile(customPortrait, isLandscape = false)
            .withActiveProfile(customLandscape, isLandscape = true)

        assertEquals(29, updated.landscapeProfile().keyHeightDp)
        assertEquals(82, updated.landscapeProfile().keyboardWidthPercent)
        assertEquals(30, updated.landscapeProfile().toolbarHeightDp)
        assertEquals(false, updated.landscapeProfile().showNumberRow)
        assertEquals(KeyboardStripOrder.DEFAULT, updated.landscapeProfile().stripOrder)

        // Ensure applying landscape did NOT corrupt portrait profile fields on dedicated landscape keys
        assertNotEquals(updated.landscapeStripOrder, customPortrait.stripOrder)
        val portOnly = base.withActiveProfile(customPortrait, isLandscape = false)
        assertEquals(56, portOnly.portraitProfile().keyHeightDp)
        assertEquals(OrientationLayoutProfile.DEFAULT_LANDSCAPE.keyHeightDp, portOnly.landscapeProfile().keyHeightDp)
    }

    @Test
    fun clampingRespectsOrientationSpecificRanges() {
        val extreme = OrientationLayoutProfile(
            keyHeightDp = 12,
            keyboardWidthPercent = 20,
            toolbarHeightDp = 200,
            toolbarIconSizeDp = 2,
            predictionBarHeightDp = 99,
            keyGapDp = 0,
            keyRowGapDp = 40,
            keyCornerRadiusDp = 30,
            keyFontSizeSp = 40,
            keyIconSizeDp = 3,
            bottomRowScalePercent = 50,
            horizontalOffsetDp = 999,
            verticalOffsetDp = -10,
            showNumberRow = false,
            stripOrder = emptyList(),
        )

        val port = extreme.clamped(isLandscape = false)
        assertEquals(32, port.keyHeightDp)
        assertEquals(65, port.keyboardWidthPercent)
        assertEquals(76, port.toolbarHeightDp)
        assertEquals(12, port.toolbarIconSizeDp)
        assertEquals(64, port.predictionBarHeightDp)
        assertEquals(1, port.keyGapDp)
        assertEquals(12, port.keyRowGapDp)
        assertEquals(16, port.keyCornerRadiusDp)
        assertEquals(26, port.keyFontSizeSp)
        assertEquals(13, port.keyIconSizeDp)
        assertEquals(85, port.bottomRowScalePercent)
        assertEquals(48, port.horizontalOffsetDp)
        assertEquals(0, port.verticalOffsetDp)
        assertEquals(KeyboardStripOrder.DEFAULT, port.stripOrder)

        val land = extreme.clamped(isLandscape = true)
        assertEquals(24, land.keyHeightDp)
    }
}
