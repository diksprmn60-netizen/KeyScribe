package com.example.math

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OnDeviceMathEngineTest {

    private val router = OnDeviceMathEngine.createDefaultRouter()

    @Test
    fun evaluatesExactArithmeticAndFractions(): Unit = runBlocking {
        assertEquals("14", router.solve(MathSolveRequest(MathOperation.EVALUATE, "2 + 3 × 4")).plainText)
        assertEquals("5/6", router.solve(MathSolveRequest(MathOperation.EVALUATE, "1/2 + 1/3")).plainText)
        assertEquals("120", router.solve(MathSolveRequest(MathOperation.EVALUATE, "5!")).plainText)
        assertEquals("25", router.solve(MathSolveRequest(MathOperation.EVALUATE, "200 * 12.5%")).plainText)
        assertEquals("9", router.solve(MathSolveRequest(MathOperation.EVALUATE, "√81")).plainText)
        assertEquals("512", router.solve(MathSolveRequest(MathOperation.EVALUATE, "2^3^2")).plainText)
    }

    @Test
    fun evaluatesTranscendentalFunctionsAsApproximate(): Unit = runBlocking {
        val sinRes = router.solve(MathSolveRequest(MathOperation.EVALUATE, "sin(pi/2)"))
        assertEquals("1", sinRes.plainText)
        assertFalse(sinRes.isExact)

        val sqrt2 = router.solve(MathSolveRequest(MathOperation.EVALUATE, "sqrt(2)"))
        assertTrue(sqrt2.plainText.startsWith("1.41421"))
        assertFalse(sqrt2.isExact)
    }

    @Test
    fun simplifiesAndExpandsPolynomials(): Unit = runBlocking {
        val res = router.solve(MathSolveRequest(MathOperation.SIMPLIFY, "2(x + 3) + x"))
        assertEquals("3x + 6", res.plainText)
        assertTrue(res.isExact)

        val expanded = router.solve(MathSolveRequest(MathOperation.EXPAND, "(x + 2)(x - 3)"))
        assertEquals("x^2 - x - 6", expanded.plainText)
    }

    @Test
    fun factorsQuadraticsAndCommonFactors(): Unit = runBlocking {
        assertEquals("(2x - 1)(x + 3)", router.solve(MathSolveRequest(MathOperation.FACTOR, "2x² + 5x - 3")).plainText)
        assertEquals("x(x + 5)", router.solve(MathSolveRequest(MathOperation.FACTOR, "x^2 + 5x")).plainText)
    }

    @Test
    fun solvesLinearAndQuadraticEquations(): Unit = runBlocking {
        val linear = router.solve(MathSolveRequest(MathOperation.SOLVE_EQUATION, "2x + 3 = 7"))
        assertEquals("x = 2", linear.plainText)
        assertTrue(linear.steps.size >= 3)

        val quadRational = router.solve(MathSolveRequest(MathOperation.SOLVE_EQUATION, "2x² + 5x - 3 = 0"))
        assertEquals("x = -3, 1/2", quadRational.plainText)
        assertTrue(quadRational.isExact)

        val quadRepeated = router.solve(MathSolveRequest(MathOperation.SOLVE_EQUATION, "x^2 - 6x + 9 = 0"))
        assertEquals("x = 3", quadRepeated.plainText)

        val quadComplex = router.solve(MathSolveRequest(MathOperation.SOLVE_EQUATION, "x^2 + 1 = 0"))
        assertEquals("x = ±1i", quadComplex.plainText)
        assertFalse(quadComplex.isExact)

        val identity = router.solve(MathSolveRequest(MathOperation.SOLVE_EQUATION, "x + 5 = x + 5"))
        assertEquals("All real numbers (identity)", identity.plainText)

        val contradiction = router.solve(MathSolveRequest(MathOperation.SOLVE_EQUATION, "x + 5 = x + 3"))
        assertEquals("No solution", contradiction.plainText)
    }

    @Test
    fun computesDerivativesAndIntegrals(): Unit = runBlocking {
        val deriv = router.solve(MathSolveRequest(MathOperation.DERIVATIVE, "d/dx(x^3 + 2x^2 - 5x + 1)"))
        assertEquals("3x^2 + 4x - 5", deriv.plainText)

        val indef = router.solve(MathSolveRequest(MathOperation.INTEGRATE, "int(3x^2 + 2x)"))
        assertEquals("x^3 + x^2 + C", indef.plainText)

        val def = router.solve(MathSolveRequest(MathOperation.INTEGRATE, "int(3x^2, 0, 2)"))
        assertEquals("8", def.plainText)
        assertTrue(def.isExact)
    }

    @Test
    fun detectsOperationAutomatically(): Unit {
        assertEquals(MathOperation.EVALUATE, OnDeviceMathEngine.detectOperation("12 × 4 + 8"))
        assertEquals(MathOperation.SIMPLIFY, OnDeviceMathEngine.detectOperation("2x + 3x"))
        assertEquals(MathOperation.SOLVE_EQUATION, OnDeviceMathEngine.detectOperation("3x - 9 = 0"))
        assertEquals(MathOperation.DERIVATIVE, OnDeviceMathEngine.detectOperation("d/dx(x^2)"))
        assertEquals(MathOperation.INTEGRATE, OnDeviceMathEngine.detectOperation("int(2x, 0, 3)"))
        assertEquals(MathOperation.FACTOR, OnDeviceMathEngine.detectOperation("factor(x^2 - 1)"))
    }

    @Test
    fun rejectsInvalidAndDomainErrorsExplicitly(): Unit {
        assertThrows(MathSolverException.InvalidRequest::class.java) {
            runBlocking { router.solve(MathSolveRequest(MathOperation.EVALUATE, "5 / 0")) }
        }
        assertThrows(MathSolverException.InvalidRequest::class.java) {
            runBlocking { router.solve(MathSolveRequest(MathOperation.EVALUATE, "sqrt(-4)")) }
        }
        assertThrows(MathSolverException.InvalidRequest::class.java) {
            runBlocking { router.solve(MathSolveRequest(MathOperation.EVALUATE, "ln(-1)")) }
        }
        assertThrows(MathSolverException.InvalidRequest::class.java) {
            runBlocking { router.solve(MathSolveRequest(MathOperation.EVALUATE, "(2 + 3")) }
        }
        assertThrows(MathSolverException.NoProvider::class.java) {
            runBlocking { router.solve(MathSolveRequest(MathOperation.MATRIX_OPERATION, "[[1,0],[0,1]]")) }
        }
        assertThrows(MathSolverException.UnsupportedOperation::class.java) {
            runBlocking { OnDeviceMathEngine().solve(MathSolveRequest(MathOperation.MATRIX_OPERATION, "[[1,0],[0,1]]")) }
        }
    }
}
