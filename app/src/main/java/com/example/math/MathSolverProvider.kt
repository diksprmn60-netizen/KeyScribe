package com.example.math

/**
 * Provider-neutral boundary for deterministic mathematics engines.
 *
 * Implementations must not perform network I/O implicitly. A remote/AI provider must be
 * separately opted into by the caller and must disclose data transfer before execution.
 */
interface MathSolverProvider {
    val id: String
    val displayName: String
    val capabilities: Set<MathCapability>
    suspend fun isAvailable(): Boolean
    suspend fun solve(request: MathSolveRequest): MathSolveResult
}

enum class MathCapability {
    ARITHMETIC, ALGEBRA, EQUATION_SYSTEMS, POLYNOMIALS, TRIGONOMETRY, CALCULUS,
    LINEAR_ALGEBRA, ANALYTIC_GEOMETRY, NUMERICAL_METHODS, PLOTTING,
}

enum class MathOperation {
    EVALUATE, SIMPLIFY, EXPAND, FACTOR, SOLVE_EQUATION, SOLVE_SYSTEM,
    DERIVATIVE, INTEGRATE, LIMIT, MATRIX_OPERATION, NUMERICAL_APPROXIMATION, PLOT,
}

data class MathSolveRequest(
    val operation: MathOperation,
    val expression: String,
    val variables: List<String> = emptyList(),
    val assumptions: List<String> = emptyList(),
    val inputFormat: MathInputFormat = MathInputFormat.NORMALIZED_TEXT,
) {
    init {
        require(expression.isNotBlank()) { "Math expression must not be blank." }
        require(expression.none { it.isISOControl() && it != '\n' && it != '\t' }) {\n            "Math expression contains unsupported control characters."\n        }\n        require(expression.length <= MAX_EXPRESSION_LENGTH) {
            "Math expression exceeds the $MAX_EXPRESSION_LENGTH character limit."
        }
        require(variables.size <= MAX_VARIABLES) { "Too many variables." }
        require(assumptions.size <= MAX_ASSUMPTIONS) { "Too many assumptions." }
        require((variables + assumptions).all { it.length <= MAX_METADATA_ITEM_LENGTH }) {
            "Math request metadata item is too long."
        }
    }

    companion object {
        const val MAX_EXPRESSION_LENGTH = 512
        const val MAX_VARIABLES = 16
        const val MAX_ASSUMPTIONS = 16
        const val MAX_METADATA_ITEM_LENGTH = 128
    }
}

enum class MathInputFormat { NORMALIZED_TEXT, LATEX }

data class MathSolveResult(
    val plainText: String,
    val latex: String? = null,
    val steps: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val isExact: Boolean = true,
    val providerId: String,
) {
    init {
        require(plainText.isNotBlank()) { "Solver result must contain plain text." }
        require(steps.size <= MAX_RESULT_STEPS) { "Solver returned too many steps." }
        require(warnings.size <= MAX_RESULT_WARNINGS) { "Solver returned too many warnings." }
    }

    companion object {
        const val MAX_RESULT_STEPS = 100
        const val MAX_RESULT_WARNINGS = 32
    }
}

sealed class MathSolverException(message: String, cause: Throwable? = null) :
    Exception(message, cause) {
    class NoProvider(message: String = "No configured solver supports this operation.") :
        MathSolverException(message)
    class ProviderUnavailable(providerId: String) :
        MathSolverException("Solver provider '$providerId' is not available.")
    class UnsupportedOperation(providerId: String, operation: MathOperation) :
        MathSolverException("Provider '$providerId' does not support '$operation'.")
    class ExecutionTimedOut(timeoutMs: Long) :
        MathSolverException("Math solver exceeded the ${timeoutMs} ms execution limit.")
    class InvalidRequest(message: String) : MathSolverException(message)
    class EngineFailure(providerId: String, cause: Throwable) :
        MathSolverException("Solver provider '$providerId' failed.", cause)
}
