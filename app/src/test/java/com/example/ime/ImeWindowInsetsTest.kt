package com.example.ime

import org.junit.Assert.assertEquals
import org.junit.Test

class ImeWindowInsetsTest {
    @Test
    fun keepsNavigationBarInsetWhenGestureNavigationHasNoTappableInset() {
        assertEquals(24, resolveImeBottomInsetPx(navigationBarBottomPx = 24, tappableElementBottomPx = 0))
    }

    @Test
    fun usesTheLargerReportedBottomInset() {
        assertEquals(48, resolveImeBottomInsetPx(navigationBarBottomPx = 24, tappableElementBottomPx = 48))
    }

    @Test
    fun ignoresNegativeInsets() {
        assertEquals(0, resolveImeBottomInsetPx(navigationBarBottomPx = -1, tappableElementBottomPx = -1))
    }

    @Test
    fun dropsStaleBottomInsetWhenNavBarIsHiddenInLandscapeGame() {
        assertEquals(
            0,
            resolveEffectiveNavBottomInsetPx(
                navigationBarBottomPx = 72,
                tappableElementBottomPx = 72,
                navBarVisible = false,
                isLandscape = true,
            ),
        )
    }

    @Test
    fun keepsVisibleBottomInsetWhenSystemBarIsShown() {
        assertEquals(
            36,
            resolveEffectiveNavBottomInsetPx(
                navigationBarBottomPx = 36,
                tappableElementBottomPx = 0,
                navBarVisible = true,
                isLandscape = true,
            ),
        )
    }

    @Test
    fun usesZeroLandscapeGapEvenWhenPortraitClearanceIsHigh() {
        assertEquals(
            0,
            resolveEffectiveBottomGapDp(isLandscape = true, portraitGapDp = 42, landscapeGapDp = 0),
        )
        assertEquals(
            42,
            resolveEffectiveBottomGapDp(isLandscape = false, portraitGapDp = 42, landscapeGapDp = 0),
        )
        assertEquals(
            50,
            resolveEffectiveBottomGapDp(isLandscape = true, portraitGapDp = 10, landscapeGapDp = 80),
        )
    }
}

