package com.example.ime

import com.example.data.KeyboardLayoutMode
import com.example.data.LandscapeLayoutMode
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
    fun landscapeDefaultsToGboardCompactFullWidthAndRespectsUserChoice() {
        // Default COMPACT_FULL keeps wide landscape full-width (no forced split gap)
        assertFalse(
            shouldUseSplitKeyboardLayout(
                layoutMode = KeyboardLayoutMode.STANDARD,
                isLandscape = true,
                landscapeAutoAdjust = true,
                availableWidthDp = 900f,
                landscapeLayoutMode = LandscapeLayoutMode.COMPACT_FULL,
            )
        )
        assertTrue(
            shouldUseCompactLandscape4Row(
                isLandscape = true,
                landscapeAutoAdjust = true,
                landscapeLayoutMode = LandscapeLayoutMode.COMPACT_FULL,
            )
        )
        // Explicit user choice SPLIT enables split 4-row landscape
        assertTrue(
            shouldUseSplitKeyboardLayout(
                layoutMode = KeyboardLayoutMode.STANDARD,
                isLandscape = true,
                landscapeAutoAdjust = true,
                availableWidthDp = 560f,
                landscapeLayoutMode = LandscapeLayoutMode.SPLIT,
            )
        )
        assertTrue(
            shouldUseCompactLandscape4Row(
                isLandscape = true,
                landscapeAutoAdjust = true,
                landscapeLayoutMode = LandscapeLayoutMode.SPLIT,
            )
        )
        // FOLLOW_PORTRAIT mirrors portrait setting and keeps optional 5-row number row
        assertFalse(
            shouldUseSplitKeyboardLayout(
                layoutMode = KeyboardLayoutMode.STANDARD,
                isLandscape = true,
                landscapeAutoAdjust = false,
                availableWidthDp = 640f,
                landscapeLayoutMode = LandscapeLayoutMode.FOLLOW_PORTRAIT,
            )
        )
        assertFalse(
            shouldUseCompactLandscape4Row(
                isLandscape = true,
                landscapeAutoAdjust = true,
                landscapeLayoutMode = LandscapeLayoutMode.FOLLOW_PORTRAIT,
            )
        )
    }

    @Test
    fun explicitPortraitSplitKeepsItsThreshold() {
        assertTrue(
            shouldUseSplitKeyboardLayout(
                layoutMode = KeyboardLayoutMode.SPLIT,
                isLandscape = false,
                landscapeAutoAdjust = false,
                availableWidthDp = 520f,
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
