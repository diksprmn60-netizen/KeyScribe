package com.example.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrecisionTrackpadMathTest {

    @Test
    fun accelerationDampsSlowMotionAndBoostsFlicks() {
        val slow = PrecisionTrackpadMath.accelerationFactor(3f, userSensitivity = 1.0f)
        val medium = PrecisionTrackpadMath.accelerationFactor(12f, userSensitivity = 1.0f)
        val fast = PrecisionTrackpadMath.accelerationFactor(60f, userSensitivity = 1.0f)
        assertTrue(slow < medium)
        assertTrue(medium < fast)
        assertTrue(slow < 1.0f)
        assertTrue(fast > 2.0f)
    }

    @Test
    fun axisLockSuppressesOffAxisJitterAndPreservesRemainders() {
        val res1 = PrecisionTrackpadMath.accumulateSteps(
            rawDeltaX = 18f,
            rawDeltaY = 3f,
            prevAccX = 0f,
            prevAccY = 0f,
            stepSizeX = 10f,
            stepSizeY = 20f,
            userSensitivity = 1.0f,
            currentLock = PrecisionAxisLock.NONE,
        )
        assertEquals(PrecisionAxisLock.HORIZONTAL, res1.axisLock)
        assertTrue(res1.dxSteps >= 1)
        assertEquals(0, res1.dySteps)
        assertEquals(0f, res1.remainderY, 0.001f)

        val res2 = PrecisionTrackpadMath.accumulateSteps(
            rawDeltaX = 4f,
            rawDeltaY = 0f,
            prevAccX = 8f,
            prevAccY = 0f,
            stepSizeX = 10f,
            stepSizeY = 20f,
            userSensitivity = 1.0f,
            currentLock = res1.axisLock,
            useAcceleration = false,
        )
        assertEquals(1, res2.dxSteps)
        assertEquals(2f, res2.remainderX, 0.001f)
    }

    @Test
    fun findsWordBoundsAndMovesByWordAccurately() {
        val text = "Hello, world! KeyScribe_2 is fast."
        assertEquals(0 to 5, PrecisionTrackpadMath.findWordBounds(text, 2))
        assertEquals(7 to 12, PrecisionTrackpadMath.findWordBounds(text, 12))
        assertEquals(14 to 25, PrecisionTrackpadMath.findWordBounds(text, 18))
        assertEquals(0 to 0, PrecisionTrackpadMath.findWordBounds("", 0))

        assertEquals(5, PrecisionTrackpadMath.moveByWord(text, 0, 1))
        assertEquals(12, PrecisionTrackpadMath.moveByWord(text, 5, 1))
        assertEquals(0, PrecisionTrackpadMath.moveByWord(text, 5, -1))
        assertEquals(7, PrecisionTrackpadMath.moveByWord(text, 12, -1))
        assertEquals(25, PrecisionTrackpadMath.moveByWord(text, 7, 2))
    }

    @Test
    fun movesToLineBoundariesAcrossMultilineText() {
        val text = "first line\nsecond line\nthird"
        assertEquals(0, PrecisionTrackpadMath.moveToLineBoundary(text, 6, toEnd = false))
        assertEquals(10, PrecisionTrackpadMath.moveToLineBoundary(text, 6, toEnd = true))
        assertEquals(11, PrecisionTrackpadMath.moveToLineBoundary(text, 15, toEnd = false))
        assertEquals(22, PrecisionTrackpadMath.moveToLineBoundary(text, 15, toEnd = true))
        assertEquals(23, PrecisionTrackpadMath.moveToLineBoundary(text, 28, toEnd = false))
        assertEquals(28, PrecisionTrackpadMath.moveToLineBoundary(text, 23, toEnd = true))
    }

    @Test
    fun formatsSelectionCountLabel() {
        assertNull(PrecisionTrackpadMath.selectionCountLabel(5, 5))
        assertEquals("1 char selected", PrecisionTrackpadMath.selectionCountLabel(5, 6))
        assertEquals("7 chars selected", PrecisionTrackpadMath.selectionCountLabel(12, 5))
    }
}
