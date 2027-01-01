package com.example.ime

import com.example.data.KeyboardLayoutMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardAdaptiveLayoutTest {
    @Test
    fun widePortraitUsesSplitKeyboardWithoutChangingPhoneLayout() {
        assertFalse(
            shouldUseSplitKeyboardLayout(
                layoutMode = KeyboardLayoutMode.STANDARD,
                isLandscape = false,
                landscapeAutoAdjust = true,
                availableWidthDp = 719f,
            )
        )
        assertTrue(
            shouldUseSplitKeyboardLayout(
                layoutMode = KeyboardLayoutMode.STANDARD,
                isLandscape = false,
                landscapeAutoAdjust = true,
                availableWidthDp = TABLET_SPLIT_BREAKPOINT_DP,
            )
        )
    }

    @Test
    fun explicitSplitAndLandscapeAutoAdjustKeepTheirExistingThresholds() {
        assertTrue(
            shouldUseSplitKeyboardLayout(
                layoutMode = KeyboardLayoutMode.SPLIT,
                isLandscape = false,
                landscapeAutoAdjust = false,
                availableWidthDp = 520f,
            )
        )
        assertTrue(
            shouldUseSplitKeyboardLayout(
                layoutMode = KeyboardLayoutMode.STANDARD,
                isLandscape = true,
                landscapeAutoAdjust = true,
                availableWidthDp = 560f,
            )
        )
    }

    @Test
    fun extraWideKeyboardIsCappedWithoutExceedingAvailableWidth() {
        assertEquals(1080f, adaptiveKeyboardMaxWidthDp(1400f), 0f)
        assertEquals(800f, adaptiveKeyboardMaxWidthDp(800f), 0f)
        assertEquals(0f, adaptiveKeyboardMaxWidthDp(-10f), 0f)
    }
}
