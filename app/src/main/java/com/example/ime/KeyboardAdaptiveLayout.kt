package com.example.ime

import com.example.data.KeyboardLayoutMode

internal const val TABLET_SPLIT_BREAKPOINT_DP = 720f
internal const val MAX_ADAPTIVE_KEYBOARD_WIDTH_DP = 1080f

internal fun shouldUseSplitKeyboardLayout(
    layoutMode: KeyboardLayoutMode,
    isLandscape: Boolean,
    landscapeAutoAdjust: Boolean,
    availableWidthDp: Float,
): Boolean {
    val width = availableWidthDp.coerceAtLeast(0f)
    return (layoutMode == KeyboardLayoutMode.SPLIT && width >= 520f) ||
        (landscapeAutoAdjust && isLandscape && width >= 560f) ||
        width >= TABLET_SPLIT_BREAKPOINT_DP
}

internal fun adaptiveKeyboardMaxWidthDp(availableWidthDp: Float): Float =
    availableWidthDp.coerceAtLeast(0f).coerceAtMost(MAX_ADAPTIVE_KEYBOARD_WIDTH_DP)
