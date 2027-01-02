package com.example.math

import com.example.ai.InkPoint
import com.example.ai.InkStrokeData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MathInkRecognizerTest {

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float): InkStrokeData =
        InkStrokeData(
            listOf(
                InkPoint(x1, y1, 0L),
                InkPoint((x1 + x2) / 2f, (y1 + y2) / 2f, 10L),
                InkPoint(x2, y2, 20L),
            )
        )

    @Test
    fun cleansCommonMathHandwritingMistakes() {
        assertEquals("2 * x + 3 = 7", MathInkRecognizer.cleanMathCandidate("2×x+3==7"))
        assertEquals("10 / 2 - 4", MathInkRecognizer.cleanMathCandidate("1O ÷ 2 − 4"))
        assertEquals("x^2 + 1", MathInkRecognizer.cleanMathCandidate("x² + l"))
        assertEquals("sin(x) + sqrt(9)", MathInkRecognizer.cleanMathCandidate("sin(x) + √(9)"))
    }

    @Test
    fun convertsDigitXDigitToMultiplicationVariant() {
        assertEquals("3 * 4", MathInkRecognizer.convertDigitXToMultiply("3x4"))
        assertEquals("12 * 5 + 1", MathInkRecognizer.convertDigitXToMultiply("12 x 5 + 1"))
        assertEquals("2x + 3", MathInkRecognizer.convertDigitXToMultiply("2x + 3"))
    }

    @Test
    fun detectsFractionBarLayout() {
        val bar = line(20f, 80f, 140f, 80f)
        val numStroke = line(70f, 30f, 90f, 65f)
        val denStroke = line(65f, 95f, 95f, 135f)
        val analysis = MathInkRecognizer.analyzeLayout(listOf(numStroke, bar, denStroke))
        assertTrue(analysis.hasFractionBar)
        assertNotNull(analysis.fractionSplit)
    }

    @Test
    fun doesNotConfuseEqualsSignWithFractionBar() {
        val top = line(20f, 60f, 100f, 60f)
        val bottom = line(20f, 80f, 100f, 80f)
        val analysis = MathInkRecognizer.analyzeLayout(listOf(top, bottom))
        assertFalse(analysis.hasFractionBar)
        assertEquals("=", MathInkRecognizer.recognizeGeometricFallback(listOf(top, bottom)))
    }

    @Test
    fun detectsSuperscriptPosition() {
        // Tall 'x'-sized base cluster followed by a small raised '2'-sized cluster
        val base1 = line(10f, 50f, 45f, 110f)
        val base2 = line(45f, 50f, 10f, 110f)
        val exp = line(55f, 32f, 75f, 58f)
        val analysis = MathInkRecognizer.analyzeLayout(listOf(base1, base2, exp))
        assertTrue(analysis.hasSuperscript)
    }

    @Test
    fun classifiesBasicOperatorsOffline() {
        assertEquals("+", MathInkRecognizer.classifyOperatorCluster(listOf(line(20f, 50f, 80f, 50f), line(50f, 20f, 50f, 80f))))
        assertEquals("-", MathInkRecognizer.classifyOperatorCluster(listOf(line(20f, 50f, 80f, 50f))))
        assertEquals("/", MathInkRecognizer.classifyOperatorCluster(listOf(line(20f, 80f, 60f, 20f))))
        assertEquals("*", MathInkRecognizer.classifyOperatorCluster(listOf(line(20f, 20f, 60f, 60f), line(60f, 20f, 20f, 60f))))
    }
}
