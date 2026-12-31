package com.example.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MathInputNormalizerTest {
    @Test fun normalizesCommonOperators() {
        assertEquals("2*x/3 - 4", MathInputNormalizer.normalize("2×x÷3 − 4"))
    }

    @Test fun convertsSuperscriptsToPowers() {
        assertEquals("x^2 + y^3", MathInputNormalizer.normalize("x² + y³"))
    }

    @Test fun preservesNegativeSuperscriptExponent() {
        assertEquals("10^-2", MathInputNormalizer.normalize("10⁻²"))
    }

    @Test fun normalizesGreekAndRelationSymbols() {
        assertEquals("pi*r^2 >= 0", MathInputNormalizer.normalize("π×r² ≥ 0"))
    }

    @Test fun rejectsBlankInput() {
        assertThrows(IllegalArgumentException::class.java) {
            MathInputNormalizer.normalize("   ")
        }
    }

    @Test fun rejectsOversizedInput() {
        assertThrows(IllegalArgumentException::class.java) {
            MathInputNormalizer.normalize("x".repeat(MathInputNormalizer.MAX_INPUT_LENGTH + 1))
        }
    }
}
