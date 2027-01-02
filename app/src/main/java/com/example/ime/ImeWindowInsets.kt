package com.example.ime

internal fun resolveImeBottomInsetPx(
    navigationBarBottomPx: Int,
    tappableElementBottomPx: Int,
): Int = maxOf(0, navigationBarBottomPx, tappableElementBottomPx)

/**
 * Returns the bottom navigation inset to reserve inside the IME window.
 * Ignores stale reported insets when the system navigation bar is hidden (for example
 * in fullscreen landscape games) or moved to a side edge where bottom insets are zero.
 */
internal fun resolveEffectiveNavBottomInsetPx(
    navigationBarBottomPx: Int,
    tappableElementBottomPx: Int,
    navBarVisible: Boolean,
    isLandscape: Boolean,
): Int {
    if (!navBarVisible) return 0
    val raw = resolveImeBottomInsetPx(navigationBarBottomPx, tappableElementBottomPx)
    if (isLandscape && navigationBarBottomPx <= 0 && tappableElementBottomPx <= 0) {
        return 0
    }
    return raw
}

/**
 * Uses independent bottom clearance for portrait vs. landscape so portrait thumb lift
 * never eats vertical space on landscape screens.
 */
internal fun resolveEffectiveBottomGapDp(
    isLandscape: Boolean,
    portraitGapDp: Int,
    landscapeGapDp: Int,
): Int = (if (isLandscape) landscapeGapDp else portraitGapDp).coerceIn(0, 50)

