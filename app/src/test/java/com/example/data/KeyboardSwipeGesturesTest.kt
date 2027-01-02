package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardSwipeGesturesTest {
    @Test
    fun defaultSettingsMatchSwipeLeftDeleteWordAndSwipeDownMinimizeIsland() {
        val defaults = KeyboardSettings()
        assertTrue(defaults.swipeGesturesEnabled)
        assertTrue(defaults.backspaceSwipeDeleteWord)
        assertEquals(SwipeGestureSensitivity.BALANCED, defaults.swipeGestureSensitivity)
        assertEquals(SwipeGestureAction.DELETE_WORD, defaults.swipeLeftAction)
        assertEquals(SwipeGestureAction.NONE, defaults.swipeRightAction)
        assertEquals(SwipeGestureAction.NONE, defaults.swipeUpAction)
        assertEquals(SwipeGestureAction.MINIMIZE_ISLAND, defaults.swipeDownAction)
    }

    @Test
    fun resolveDirectionIgnoresShortOrDiagonalDrags() {
        assertNull(SwipeGestureDetectorLogic.resolveDirection(dx = -59f, dy = 0f, triggerDistancePx = 64f))
        assertNull(SwipeGestureDetectorLogic.resolveDirection(dx = 0f, dy = 63.9f, triggerDistancePx = 64f))
        // Diagonal (70, 65): 70 < 65 * 1.25 (81.25), so must remain ambiguous
        assertNull(SwipeGestureDetectorLogic.resolveDirection(dx = -70f, dy = 65f, triggerDistancePx = 64f))
    }

    @Test
    fun resolveDirectionIdentifiesAllFourCardinalSwipes() {
        assertEquals(
            SwipeGestureDirection.LEFT,
            SwipeGestureDetectorLogic.resolveDirection(dx = -90f, dy = 12f, triggerDistancePx = 64f),
        )
        assertEquals(
            SwipeGestureDirection.RIGHT,
            SwipeGestureDetectorLogic.resolveDirection(dx = 90f, dy = -15f, triggerDistancePx = 64f),
        )
        assertEquals(
            SwipeGestureDirection.UP,
            SwipeGestureDetectorLogic.resolveDirection(dx = 10f, dy = -95f, triggerDistancePx = 64f),
        )
        assertEquals(
            SwipeGestureDirection.DOWN,
            SwipeGestureDetectorLogic.resolveDirection(dx = -10f, dy = 95f, triggerDistancePx = 64f),
        )
    }

    @Test
    fun sensitivityThresholdsDecreaseFromPreciseToResponsive() {
        assertTrue(
            SwipeGestureSensitivity.PRECISE.triggerDistanceDp >
                SwipeGestureSensitivity.BALANCED.triggerDistanceDp &&
                SwipeGestureSensitivity.BALANCED.triggerDistanceDp >
                SwipeGestureSensitivity.RESPONSIVE.triggerDistanceDp
        )
    }
}
