package com.example.math

import com.example.ai.InkPoint
import com.example.ai.InkStrokeData
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PemdasAndOperatorTest {

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float): InkStrokeData = InkStrokeData(
        listOf(
            InkPoint(x1, y1, 0L),
            InkPoint((x1 + x2) / 2f, (y1 + y2) / 2f, 16L),
            InkPoint(x2, y2, 32L),
        )
    )

    private fun solve(expr: String): MathSolveResult = runBlocking {
        val engine = OnDeviceMathEngine()
        engine.solve(MathSolveRequest(operation = MathOperation.EVALUATE, expression = expr))
    }

    @Test
    fun twoPlusTwoTimesFour_returnsTenWithMultiplyBeforeAdd() {
        val result = solve("2 + 2 * 4")
        assertEquals("10", result.plainText)
        assertTrue(result.isExact)
        val mulIdx = result.steps.indexOfFirst { it.contains("Multiply") && it.contains("2 * 4 = 8") }
        val addIdx = result.steps.indexOfFirst { it.contains("Add") && it.contains("2 + 8 = 10") }
        assertTrue("Expected Multiply step before Add step, got: ${result.steps}", mulIdx >= 0 && addIdx > mulIdx)
    }

    @Test
    fun parenthesesOverridePrecedence_returnsSixteen() {
        val result = solve("(2 + 2) * 4")
        assertEquals("16", result.plainText)
        assertTrue(result.steps.any { it.contains("Parentheses") && it.contains("2 + 2 = 4") })
        assertTrue(result.steps.any { it.contains("Multiply") && it.contains("4 * 4 = 16") })
    }

    @Test
    fun exponentsMultiplyAddSubtract_followsPemdas() {
        val result = solve("2 + 3^2 * 4 - 5")
        assertEquals("33", result.plainText)
        val expIdx = result.steps.indexOfFirst { it.contains("Exponent") && it.contains("3^2 = 9") }
        val mulIdx = result.steps.indexOfFirst { it.contains("Multiply") && it.contains("9 * 4 = 36") }
        val addIdx = result.steps.indexOfFirst { it.contains("Add") && it.contains("2 + 36 = 38") }
        val subIdx = result.steps.indexOfFirst { it.contains("Subtract") && it.contains("38 - 5 = 33") }
        assertTrue(
            "Expected Exponent < Multiply < Add < Subtract, got: ${result.steps}",
            expIdx >= 0 && mulIdx > expIdx && addIdx > mulIdx && subIdx > addIdx,
        )
    }

    @Test
    fun mixedMultiplyDivideAddSubtract_evaluatesLeftToRightPerTier() {
        val result = solve("10 - 2 * 3 + 4 / 2")
        assertEquals("6", result.plainText)
        val mulIdx = result.steps.indexOfFirst { it.contains("Multiply") && it.contains("2 * 3 = 6") }
        val divIdx = result.steps.indexOfFirst { it.contains("Divide") && it.contains("4 / 2 = 2") }
        val subIdx = result.steps.indexOfFirst { it.contains("Subtract") && it.contains("10 - 6 = 4") }
        val addIdx = result.steps.indexOfFirst { it.contains("Add") && it.contains("4 + 2 = 6") }
        assertTrue(
            "Expected Multiply < Divide < Subtract < Add, got: ${result.steps}",
            mulIdx >= 0 && divIdx > mulIdx && subIdx > divIdx && addIdx > subIdx,
        )
    }

    @Test
    fun applyMultiplyCrossCheck_fixesSecondPlusToMultiply() {
        val fixed = MathInkRecognizer.applyMultiplyCrossCheck("2 + 2 + 4", listOf("+", "*"))
        assertEquals("2 + 2 * 4", fixed)
    }

    @Test
    fun cleanAndRankCandidates_prioritizesMultiplyOverMisreadPlus() {
        val ranked = MathInkRecognizer.cleanAndRankCandidates(
            rawCandidates = listOf("2 + 2 + 4", "2 + 244"),
            operatorHints = listOf("+", "*"),
        )
        assertEquals("2 + 2 * 4", ranked.first())
        assertTrue(ranked.contains("2 + 2 + 4"))
    }

    @Test
    fun classifyOperatorCluster_distinguishesTiltedMultiplyFromPlus() {
        val tiltedMultiply = listOf(
            line(10f, 10f, 50f, 50f),
            line(50f, 12f, 12f, 48f),
        )
        val orthogonalPlus = listOf(
            line(10f, 30f, 50f, 30f),
            line(30f, 10f, 30f, 50f),
        )
        assertEquals("*", MathInkRecognizer.classifyOperatorCluster(tiltedMultiply))
        assertEquals("+", MathInkRecognizer.classifyOperatorCluster(orthogonalPlus))
    }
}
