package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeTransitionAnimationsTest {

    @Test
    fun normalizeGradientStopsHandlesEmptyListWithFallback() {
        val fallback = Color(0xFF102030)
        val (start, mid, end) = normalizeGradientStops(emptyList(), fallback)
        assertEquals(fallback, start)
        assertEquals(fallback, mid)
        assertEquals(fallback, end)
    }

    @Test
    fun normalizeGradientStopsRepeatsSingleColor() {
        val single = Color(0xFF22D3EE)
        val (start, mid, end) = normalizeGradientStops(listOf(single), Color.Black)
        assertEquals(single, start)
        assertEquals(single, mid)
        assertEquals(single, end)
    }

    @Test
    fun normalizeGradientStopsInterpolatesTwoColorsAtMidpoint() {
        val c1 = Color.Black
        val c2 = Color.White
        val (start, mid, end) = normalizeGradientStops(listOf(c1, c2), Color.Red)
        assertEquals(c1, start)
        assertEquals(c2, end)
        assertEquals(mid.red, mid.green, 0.001f)
        assertEquals(mid.green, mid.blue, 0.001f)
        assert(mid.red > 0.2f && mid.red < 0.8f) { "Expected neutral midpoint between black and white, got ${mid.red}" }
    }

    @Test
    fun normalizeGradientStopsPreservesThreeStops() {
        val c1 = Color(0xFF070B1E)
        val c2 = Color(0xFF16133B)
        val c3 = Color(0xFF083344)
        val (start, mid, end) = normalizeGradientStops(listOf(c1, c2, c3), Color.Black)
        assertEquals(c1, start)
        assertEquals(c2, mid)
        assertEquals(c3, end)
    }
}
