package com.example.ime

import com.example.data.KeyboardLayoutMode
import com.example.data.LandscapeLayoutMode

internal const val TABLET_SPLIT_BREAKPOINT_DP = 720f
internal const val MAX_ADAPTIVE_KEYBOARD_WIDTH_DP = 1080f

internal fun shouldUseSplitKeyboardLayout(
    layoutMode: KeyboardLayoutMode,
    isLandscape: Boolean,
    landscapeAutoAdjust: Boolean,
    availableWidthDp: Float,
    landscapeLayoutMode: LandscapeLayoutMode = LandscapeLayoutMode.COMPACT_FULL,
): Boolean {
    val width = availableWidthDp.coerceAtLeast(0f)
    if (isLandscape) {
        return when (landscapeLayoutMode) {
            LandscapeLayoutMode.COMPACT_FULL -> false
            LandscapeLayoutMode.SPLIT -> width >= 520f
            LandscapeLayoutMode.FOLLOW_PORTRAIT ->
                (layoutMode == KeyboardLayoutMode.SPLIT && width >= 520f) ||
                    (landscapeAutoAdjust && width >= TABLET_SPLIT_BREAKPOINT_DP)
        }
    }
    return (layoutMode == KeyboardLayoutMode.SPLIT && width >= 520f) ||
        width >= TABLET_SPLIT_BREAKPOINT_DP
}

internal fun shouldUseCompactLandscape4Row(
    isLandscape: Boolean,
    landscapeAutoAdjust: Boolean,
    landscapeLayoutMode: LandscapeLayoutMode,
): Boolean = isLandscape && landscapeAutoAdjust && landscapeLayoutMode != LandscapeLayoutMode.FOLLOW_PORTRAIT

internal fun adaptiveKeyboardMaxWidthDp(availableWidthDp: Float): Float =
    availableWidthDp.coerceAtLeast(0f).coerceAtMost(MAX_ADAPTIVE_KEYBOARD_WIDTH_DP)
