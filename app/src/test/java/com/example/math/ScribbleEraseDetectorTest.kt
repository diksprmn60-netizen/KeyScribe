package com.example.math

import com.example.ai.InkPoint
import com.example.ai.InkStrokeData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScribbleEraseDetectorTest {

    private fun stroke(vararg coords: Pair<Float, Float>): InkStrokeData = InkStrokeData(
        coords.mapIndexed { i, (x, y) -> InkPoint(x, y, timestampMs = i * 16L, isStylus = false) }
    )

    @Test
    fun zigZagOverExistingStroke_erasesOnlyOverlappingStroke() {
        val leftDigit = stroke(10f to 20f, 30f to 20f, 30f to 60f)
        val rightDigit = stroke(150f to 20f, 170f to 20f, 170f to 60f)
        val scribble = stroke(
            5f to 25f,
            45f to 30f,
            5f to 38f,
            45f to 44f,
            5f to 52f,
            45f to 58f,
            5f to 64f,
            45f to 68f,
        )

        val result = ScribbleEraseDetector.detect(scribble, listOf(leftDigit, rightDigit))

        assertTrue(result.isScribble)
        assertEquals(listOf(0), result.hitIndices)
    }

    @Test
    fun zigZagInEmptySpace_doesNotEraseAnything() {
        val digit = stroke(10f to 20f, 30f to 20f, 30f to 60f)
        val scribbleElsewhere = stroke(
            200f to 20f,
            245f to 28f,
            200f to 36f,
            245f to 44f,
            200f to 52f,
            245f to 60f,
            200f to 68f,
            245f to 76f,
        )

        val result = ScribbleEraseDetector.detect(scribbleElsewhere, listOf(digit))

        assertFalse(result.isScribble)
        assertTrue(result.hitIndices.isEmpty())
    }

    @Test
    fun normalDigitAndOperatorStrokes_doNotTriggerErase() {
        val existing = listOf(stroke(20f to 20f, 40f to 60f))
        val digitTwo = stroke(
            15f to 25f, 25f to 15f, 40f to 18f, 42f to 32f,
            28f to 46f, 15f to 60f, 32f to 60f, 46f to 60f,
        )
        val plusBar = stroke(
            10f to 40f, 20f to 40f, 30f to 40f, 40f to 40f,
            50f to 40f, 60f to 40f, 70f to 40f, 80f to 40f,
        )
        val diagonalCrossStroke = stroke(
            15f to 15f, 22f to 22f, 29f to 29f, 36f to 36f,
            43f to 43f, 50f to 50f, 57f to 57f, 64f to 64f,
        )

        assertFalse(ScribbleEraseDetector.detect(digitTwo, existing).isScribble)
        assertFalse(ScribbleEraseDetector.detect(plusBar, existing).isScribble)
        assertFalse(ScribbleEraseDetector.detect(diagonalCrossStroke, existing).isScribble)
    }

    @Test
    fun emptyExistingList_neverTriggersErase() {
        val scribble = stroke(
            5f to 25f, 45f to 30f, 5f to 38f, 45f to 44f,
            5f to 52f, 45f to 58f, 5f to 64f, 45f to 68f,
        )
        assertFalse(ScribbleEraseDetector.detect(scribble, emptyList()).isScribble)
    }
}
