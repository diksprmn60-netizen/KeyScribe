package com.example.math

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/**
 * Routes requests only to explicitly supplied providers. It does not create a fake solver
 * and does not silently switch to an online/AI service.
 */
class MathSolverRouter(
    private val providers: List<MathSolverProvider>,
    private val executionTimeoutMs: Long = DEFAULT_EXECUTION_TIMEOUT_MS,
) {
    init {
        require(executionTimeoutMs in MIN_EXECUTION_TIMEOUT_MS..MAX_EXECUTION_TIMEOUT_MS) {
            "Execution timeout must be between $MIN_EXECUTION_TIMEOUT_MS and $MAX_EXECUTION_TIMEOUT_MS ms."
        }
        require(providers.map { it.id }.distinct().size == providers.size) {
            "Solver provider IDs must be unique."
        }
    }

    suspend fun solve(request: MathSolveRequest): MathSolveResult {
        val candidates = providers.filter { capabilityFor(request.operation) in it.capabilities }
        if (candidates.isEmpty()) throw MathSolverException.NoProvider()

        var lastUnavailable: MathSolverException.ProviderUnavailable? = null
        for (provider in candidates) {
            val available = try {
                provider.isAvailable()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (!available) {
                lastUnavailable = MathSolverException.ProviderUnavailable(provider.id)
                continue
            }

            try {
                return withTimeout(executionTimeoutMs) {
                    provider.solve(request).also { result ->
                        require(result.providerId == provider.id) {
                            "Provider returned a result with a mismatched provider ID."
                        }
                    }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                if (cancelled is TimeoutCancellationException) {
                    throw MathSolverException.ExecutionTimedOut(executionTimeoutMs)
                }
                throw cancelled
            } catch (failure: MathSolverException) {
                throw failure
            } catch (failure: Exception) {
                throw MathSolverException.EngineFailure(provider.id, failure)
            }
        }
        throw lastUnavailable ?: MathSolverException.NoProvider()
    }

    private fun capabilityFor(operation: MathOperation): MathCapability = when (operation) {
        MathOperation.EVALUATE -> MathCapability.ARITHMETIC
        MathOperation.SIMPLIFY, MathOperation.EXPAND, MathOperation.FACTOR -> MathCapability.ALGEBRA
        MathOperation.SOLVE_EQUATION, MathOperation.SOLVE_SYSTEM -> MathCapability.EQUATION_SYSTEMS
        MathOperation.DERIVATIVE, MathOperation.INTEGRATE, MathOperation.LIMIT -> MathCapability.CALCULUS
        MathOperation.MATRIX_OPERATION -> MathCapability.LINEAR_ALGEBRA
        MathOperation.NUMERICAL_APPROXIMATION -> MathCapability.NUMERICAL_METHODS
        MathOperation.PLOT -> MathCapability.PLOTTING
    }

    companion object {
        const val DEFAULT_EXECUTION_TIMEOUT_MS = 10_000L
        const val MIN_EXECUTION_TIMEOUT_MS = 100L
        const val MAX_EXECUTION_TIMEOUT_MS = 120_000L
    }
}
