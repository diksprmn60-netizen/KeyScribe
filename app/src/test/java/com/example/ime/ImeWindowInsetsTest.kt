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
}
