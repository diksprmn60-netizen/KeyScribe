package com.example.math

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessyOfflineMathTest {

    private val router = OnDeviceMathEngine.createDefaultRouter()

    @Test
    fun stripsTrailingEqualsAndQuestionMarkForArithmetic() = runBlocking {
        assertEquals("2 + 3", MathInkRecognizer.stripTrailingEqualsOrQuestion("2 + 3 ="))
        assertEquals("12 * 4", MathInkRecognizer.stripTrailingEqualsOrQuestion("12 * 4 = ?"))
        assertEquals("2x + 3 = 7", MathInkRecognizer.stripTrailingEqualsOrQuestion("2x + 3 = 7"))

        assertEquals(
            "5",
            router.solve(MathSolveRequest(OnDeviceMathEngine.detectOperation("2 + 3 ="), "2 + 3 =")).plainText,
        )
        assertEquals(
            "48",
            router.solve(MathSolveRequest(OnDeviceMathEngine.detectOperation("12 × 4 = ?"), "12 × 4 = ?")).plainText,
        )
        assertEquals(
            "4",
            router.solve(MathSolveRequest(OnDeviceMathEngine.detectOperation("√16 ="), "√16 =")).plainText,
        )
        assertEquals(
            "3",
            router.solve(MathSolveRequest(OnDeviceMathEngine.detectOperation("∛27 ="), "∛27 =")).plainText,
        )
    }

    @Test
    fun normalizesMessyBracketsRootsAndOcrGlyphs() = runBlocking {
        assertEquals("(2 + 3) * (4 - 1)", MathInkRecognizer.cleanMathCandidate("[2+3]×{4-1} = ?"))
        assertEquals("10 + 1", MathInkRecognizer.cleanMathCandidate("1O + l"))
        assertEquals("52 - 2", MathInkRecognizer.cleanMathCandidate("S2 - Z"))
        assertEquals("8 / 2", MathInkRecognizer.cleanMathCandidate("B ÷ 2"))
        assertEquals("19 + 1", MathInkRecognizer.cleanMathCandidate("1q + 1"))
        assertEquals("16 - 6", MathInkRecognizer.cleanMathCandidate("1b - 6"))
        assertEquals("sin(x) + sqrt(9)", MathInkRecognizer.cleanMathCandidate("sin(x) + √ 9"))
        assertEquals("2 + 3", MathInkRecognizer.cleanMathCandidate("2--3"))
        assertEquals("3^2", MathInkRecognizer.cleanMathCandidate("3**2"))

        val bracketEval = router.solve(
            MathSolveRequest(MathOperation.EVALUATE, MathInkRecognizer.cleanMathCandidate("[2+3]×{4-1} = ?"))
        )
        assertEquals("15", bracketEval.plainText)
        assertTrue(bracketEval.isExact)

        val powerEval = router.solve(
            MathSolveRequest(MathOperation.EVALUATE, MathInkRecognizer.cleanMathCandidate("3**2 + 1"))
        )
        assertEquals("10", powerEval.plainText)
    }

    @Test
    fun ranksArithmeticMultiplicationAheadOfVariableXAndOffersPlusVariant() = runBlocking {
        val mulRanked = MathInkRecognizer.cleanAndRankCandidates(listOf("3x4"))
        assertEquals("3 * 4", mulRanked.first())
        assertTrue(mulRanked.contains("3x4"))

        val solvedMul = router.solve(MathSolveRequest(OnDeviceMathEngine.detectOperation(mulRanked.first()), mulRanked.first()))
        assertEquals("12", solvedMul.plainText)
        assertTrue(solvedMul.isExact)

        val eqRanked = MathInkRecognizer.cleanAndRankCandidates(listOf("2x + 3 = 7"))
        assertEquals("2x + 3 = 7", eqRanked.first())
        assertEquals("x = 2", router.solve(MathSolveRequest(MathOperation.SOLVE_EQUATION, eqRanked.first())).plainText)

        val tPlusRanked = MathInkRecognizer.cleanAndRankCandidates(listOf("3t4"))
        assertTrue(tPlusRanked.contains("3 + 4"))
        assertEquals("7", router.solve(MathSolveRequest(MathOperation.EVALUATE, "3 + 4")).plainText)
    }

    @Test
    fun evaluatesMessyQuadraticAndPreservesExactEquationSteps() = runBlocking {
        val cleaned = MathInkRecognizer.cleanMathCandidate("x² + 5x + 6 == O")
        assertEquals("x^2 + 5x + 6 = 0", cleaned)
        val res = router.solve(MathSolveRequest(OnDeviceMathEngine.detectOperation(cleaned), cleaned))
        assertEquals("x = -3, -2", res.plainText)
        assertTrue(res.isExact)
        assertTrue(res.steps.size >= 3)
    }
}
