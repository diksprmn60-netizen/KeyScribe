package com.example.math

import com.example.ai.InkPoint
import com.example.ai.InkStrokeData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessyMathSolverModuleTest {

    private fun lineStroke(x1: Float, y1: Float, x2: Float, y2: Float, startTime: Long = 0L): InkStrokeData =
        InkStrokeData(
            points = listOf(
                InkPoint(x1, y1, startTime, isStylus = false),
                InkPoint((x1 + x2) / 2f, (y1 + y2) / 2f, startTime + 10L, isStylus = false),
                InkPoint(x2, y2, startTime + 20L, isStylus = false),
            )
        )

    @Test
    fun buildLayoutHintsReturnsEmptyForNoStrokes() {
        assertTrue(MessyMathSolverEngine.buildLayoutHints(emptyList()).isEmpty())
    }

    @Test
    fun buildLayoutHintsDetectsFractionBar() {
        val strokes = listOf(
            // Numerator "1" above bar
            lineStroke(60f, 10f, 60f, 45f, 0L),
            // Wide horizontal fraction bar
            lineStroke(20f, 65f, 120f, 66f, 50L),
            // Denominator "2" below bar
            lineStroke(55f, 85f, 75f, 125f, 100L),
        )
        val hints = MessyMathSolverEngine.buildLayoutHints(strokes)
        assertTrue("Expected fraction bar hint in $hints", hints.any { "fraction bar" in it })
        assertFalse(hints.any { "multi-symbol messy" in it })
    }

    @Test
    fun buildLayoutHintsFlagsMultiStrokeMessyExpression() {
        val strokes = (0 until 9).map { i ->
            val x = 20f + i * 25f
            lineStroke(x, 60f, x + 12f, 100f, i * 30L)
        }
        val hints = MessyMathSolverEngine.buildLayoutHints(strokes)
        assertTrue("Expected multi-symbol hint in $hints", hints.any { "9 strokes" in it })
    }

    @Test
    fun evalResultMapsCleanlyToMathSolutionResult() {
        val eval = MessyMathEvalResult(
            recognizedEquation = "2x² + 5x - 3 = 0",
            latex = "2x^2 + 5x - 3 = 0",
            finalAnswer = "x = 1/2, x = -3",
            subject = "Algebra",
            handwritingNote = "Interpreted slanted loop as '2'",
            steps = listOf("Factor as (2x - 1)(x + 3) = 0", "Solve each factor"),
            confidence = "medium",
            inkCandidates = listOf("2x^2 + 5x - 3 = 0", "2x2 + 5x - 3 = 0"),
            layoutHints = listOf("superscript exponent detected"),
            source = MessyMathSource.ML_KIT_AND_FIREBASE_AI,
            isExact = false,
            elapsedMs = 420L,
        )

        val sol = eval.toMathSolutionResult()
        assertEquals("2x² + 5x - 3 = 0", sol.recognizedEquation)
        assertEquals("2x^2 + 5x - 3 = 0", sol.latex)
        assertEquals("x = 1/2, x = -3", sol.finalAnswer)
        assertEquals("Algebra · ML Kit + Firebase AI", sol.subject)
        assertEquals("Interpreted slanted loop as '2'", sol.handwritingNote)
        assertEquals(2, sol.steps.size)
        assertEquals("medium", sol.confidence)
    }

    @Test
    fun evaluatingStatePreservesPreviewAndHints() {
        val state = MessyMathUiState.EvaluatingWithAi(
            inkCandidates = listOf("3x + 6 = 12"),
            layoutHints = listOf("multi-symbol messy expression (8 strokes)"),
            previewEquation = "3x + 6 = 12",
            previewAnswer = "x = 2",
        )
        assertEquals("3x + 6 = 12", state.previewEquation)
        assertEquals("x = 2", state.previewAnswer)
        assertEquals(1, state.inkCandidates.size)
        assertEquals(1, state.layoutHints.size)
    }
}
