package com.example.math

import kotlinx.coroutines.delay\nimport kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MathSolverRouterTest {
    private val request = MathSolveRequest(MathOperation.SIMPLIFY, "x + x")

    @Test fun routesToProviderWithMatchingCapability() = runBlocking {
        val provider = FakeProvider("test-algebra", setOf(MathCapability.ALGEBRA))
        val result = MathSolverRouter(listOf(provider)).solve(request)
        assertEquals("2*x", result.plainText)
        assertEquals("test-algebra", result.providerId)
    }

    @Test fun doesNotCallProviderForUnsupportedCapability() = runBlocking {
        val provider = FakeProvider("test-calculus", setOf(MathCapability.CALCULUS))
        assertThrows(MathSolverException.NoProvider::class.java) {
            runBlocking { MathSolverRouter(listOf(provider)).solve(request) }
        }
        assertEquals(0, provider.solveCalls)
    }

    @Test fun reportsUnavailableProvider() = runBlocking {
        val provider = FakeProvider("offline-engine", setOf(MathCapability.ALGEBRA), available = false)
        assertThrows(MathSolverException.ProviderUnavailable::class.java) {
            runBlocking { MathSolverRouter(listOf(provider)).solve(request) }
        }
    }

    @Test fun rejectsResultFromWrongProvider() = runBlocking {
        val provider = FakeProvider(
            "provider-a", setOf(MathCapability.ALGEBRA), resultProviderId = "provider-b"
        )
        assertThrows(MathSolverException.EngineFailure::class.java) {
            runBlocking { MathSolverRouter(listOf(provider)).solve(request) }
        }
    }

    @Test fun convertsExecutionTimeoutToTypedFailure() = runBlocking {\n        val slowProvider = object : MathSolverProvider {\n            override val id = "slow-engine"\n            override val displayName = "Slow engine"\n            override val capabilities = setOf(MathCapability.ALGEBRA)\n            override suspend fun isAvailable() = true\n            override suspend fun solve(request: MathSolveRequest): MathSolveResult {\n                delay(500)\n                return MathSolveResult(plainText = "2*x", providerId = id)\n            }\n        }\n        assertThrows(MathSolverException.ExecutionTimedOut::class.java) {\n            runBlocking {\n                MathSolverRouter(providers = listOf(slowProvider), executionTimeoutMs = 100)\n                    .solve(request)\n            }\n        }\n    }\n\n    @Test fun validatesExpressionLength() {
        assertThrows(IllegalArgumentException::class.java) {
            MathSolveRequest(
                MathOperation.EVALUATE,
                "x".repeat(MathSolveRequest.MAX_EXPRESSION_LENGTH + 1),
            )
        }
    }

    private class FakeProvider(
        override val id: String,
        override val capabilities: Set<MathCapability>,
        private val available: Boolean = true,
        private val resultProviderId: String = id,
    ) : MathSolverProvider {
        override val displayName: String = id
        var solveCalls: Int = 0
            private set
        override suspend fun isAvailable(): Boolean = available
        override suspend fun solve(request: MathSolveRequest): MathSolveResult {
            solveCalls++
            return MathSolveResult(plainText = "2*x", providerId = resultProviderId)
        }
    }
}
