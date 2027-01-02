package com.example.math

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

/**
 * Pure-Kotlin, zero-dependency, 100% on-device deterministic math engine.
 *
 * Implements [MathSolverProvider] cleanly with no network calls, exact rational arithmetic
 * where representable, step-by-step explanations, LaTeX output, and explicit domain/parse
 * error reporting (never fabricates answers for invalid or unsupported input).
 */
class OnDeviceMathEngine : MathSolverProvider {

    override val id: String = PROVIDER_ID
    override val displayName: String = "KeyScribe On-Device Math"
    override val capabilities: Set<MathCapability> = setOf(
        MathCapability.ARITHMETIC,
        MathCapability.ALGEBRA,
        MathCapability.EQUATION_SYSTEMS,
        MathCapability.POLYNOMIALS,
        MathCapability.TRIGONOMETRY,
        MathCapability.CALCULUS,
        MathCapability.NUMERICAL_METHODS,
    )

    override suspend fun isAvailable(): Boolean = true

    override suspend fun solve(request: MathSolveRequest): MathSolveResult {
        val raw = request.expression.trim()
        val normalized = try {
            normalizeForEngine(raw)
        } catch (e: IllegalArgumentException) {
            throw MathSolverException.InvalidRequest(e.message ?: "Invalid math expression.")
        }

        val varName = request.variables.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: detectPrimaryVariable(normalized)
            ?: "x"

        return when (request.operation) {
            MathOperation.EVALUATE -> solveEvaluate(normalized)
            MathOperation.SIMPLIFY, MathOperation.EXPAND -> solveSimplify(normalized, varName)
            MathOperation.FACTOR -> solveFactor(normalized, varName)
            MathOperation.SOLVE_EQUATION -> solveEquation(normalized, varName)
            MathOperation.DERIVATIVE -> solveDerivative(normalized, varName)
            MathOperation.INTEGRATE -> solveIntegrate(normalized, varName)
            MathOperation.NUMERICAL_APPROXIMATION -> solveNumerical(normalized, varName)
            MathOperation.SOLVE_SYSTEM,
            MathOperation.LIMIT,
            MathOperation.MATRIX_OPERATION,
            MathOperation.PLOT,
            -> throw MathSolverException.UnsupportedOperation(id, request.operation)
        }
    }

    private fun solveEvaluate(expr: String): MathSolveResult {
        val ast = parseOrThrow(expr)
        val vars = collectVariables(ast)
        if (vars.isNotEmpty()) {
            return solveSimplify(expr, vars.first())
        }
        val exact = tryEvalRational(ast)
        val pemdasSteps = runCatching { buildPemdasSteps(ast, expr) }.getOrDefault(emptyList())
        if (exact != null) {
            val formatted = exact.toDisplayString()
            val latex = exact.toLatex()
            val isFraction = exact.den != BigInteger.ONE
            val steps = mutableListOf<String>()
            if (pemdasSteps.isNotEmpty()) {
                steps.addAll(pemdasSteps)
            } else {
                steps.add("Parsed expression: $expr")
            }
            if (isFraction) {
                val approx = formatDouble(exact.toDouble())
                steps.add("Reduced exact fraction: $formatted (≈ $approx)")
                return MathSolveResult(
                    plainText = formatted,
                    latex = latex,
                    steps = steps,
                    warnings = listOf("Decimal approximation: ≈ $approx"),
                    isExact = true,
                    providerId = id,
                )
            }
            if (pemdasSteps.isEmpty()) {
                steps.add("Evaluated exact value: $formatted")
            }
            return MathSolveResult(
                plainText = formatted,
                latex = latex,
                steps = steps,
                isExact = true,
                providerId = id,
            )
        }
        val value = evalDouble(ast, emptyMap())
        val formatted = formatDouble(value)
        val fallbackSteps = if (pemdasSteps.isNotEmpty()) {
            pemdasSteps
        } else {
            listOf(
                "Parsed expression: $expr",
                "Computed numerical value: $formatted",
            )
        }
        return MathSolveResult(
            plainText = formatted,
            latex = formatted,
            steps = fallbackSteps,
            warnings = listOf("Numerical approximation (transcendental or irrational result)."),
            isExact = false,
            providerId = id,
        )
    }

    private fun solveSimplify(expr: String, variable: String): MathSolveResult {
        val ast = parseOrThrow(expr)
        val vars = collectVariables(ast)
        if (vars.isEmpty()) return solveEvaluate(expr)
        if (vars.size == 1) {
            val v = vars.first()
            val poly = tryToPolynomial(ast, v)
            if (poly != null) {
                val text = poly.toDisplayString(v)
                val latex = poly.toLatex(v)
                return MathSolveResult(
                    plainText = text,
                    latex = latex,
                    steps = listOf(
                        "Parsed expression: $expr",
                        "Expanded and combined like terms in $v: $text",
                    ),
                    isExact = true,
                    providerId = id,
                )
            }
        }
        val simplified = simplifyAst(ast)
        val text = astToString(simplified)
        return MathSolveResult(
            plainText = text,
            latex = astToLatex(simplified),
            steps = listOf(
                "Parsed expression: $expr",
                "Applied algebraic simplification rules: $text",
            ),
            isExact = true,
            providerId = id,
        )
    }

    private fun solveFactor(expr: String, variable: String): MathSolveResult {
        val ast = parseOrThrow(expr)
        val vars = collectVariables(ast)
        val v = vars.singleOrNull() ?: variable
        if (vars.size > 1) {
            throw MathSolverException.InvalidRequest("On-device factoring currently supports a single variable.")
        }
        val poly = tryToPolynomial(ast, v)
            ?: throw MathSolverException.InvalidRequest("Could not express '$expr' as a polynomial in $v to factor.")

        val deg = poly.degree
        if (deg <= 0) {
            val text = poly.toDisplayString(v)
            return MathSolveResult(
                plainText = text,
                latex = poly.toLatex(v),
                steps = listOf("Constant polynomial: $text"),
                isExact = true,
                providerId = id,
            )
        }

        // Factor out common power of v and GCD of rational coefficients (if all integers)
        val minPower = poly.coeffs.keys.minOrNull() ?: 0
        val reduced = if (minPower > 0) {
            Polynomial(poly.coeffs.mapKeys { it.key - minPower })
        } else {
            poly
        }

        if (reduced.degree == 2 && reduced.allIntegerCoeffs()) {
            val a = reduced.coeff(2).num
            val b = reduced.coeff(1).num
            val c = reduced.coeff(0).num
            val disc = b * b - BigInteger.valueOf(4) * a * c
            val sqrtDisc = exactIntSqrt(disc)
            if (sqrtDisc != null) {
                val twoA = BigInteger.valueOf(2) * a
                val r1 = Rational.of(-b + sqrtDisc, twoA)
                val r2 = Rational.of(-b - sqrtDisc, twoA)
                val factoredStr = buildFactoredQuadratic(a, minPower, r1, r2, v)
                return MathSolveResult(
                    plainText = factoredStr,
                    latex = factoredStr.replace("*", "\\cdot "),
                    steps = listOf(
                        "Standard form: ${poly.toDisplayString(v)}",
                        "Discriminant Δ = b² - 4ac = $disc (perfect square: $sqrtDisc²)",
                        "Roots: $v = ${r1.toDisplayString()}, ${r2.toDisplayString()}",
                        "Factored form: $factoredStr",
                    ),
                    isExact = true,
                    providerId = id,
                )
            }
        }

        if (minPower > 0) {
            val prefix = if (minPower == 1) v else "$v^$minPower"
            val inner = reduced.toDisplayString(v)
            val factored = "$prefix($inner)"
            return MathSolveResult(
                plainText = factored,
                latex = "$prefix($inner)",
                steps = listOf(
                    "Extracted common factor $prefix",
                    "Remaining factor: $inner",
                ),
                isExact = true,
                providerId = id,
            )
        }

        val canonical = poly.toDisplayString(v)
        return MathSolveResult(
            plainText = canonical,
            latex = poly.toLatex(v),
            steps = listOf("No simple integer factorization found for $canonical"),
            warnings = listOf("Irreducible over simple rational factors."),
            isExact = true,
            providerId = id,
        )
    }

    private fun solveEquation(raw: String, variable: String): MathSolveResult {
        val parts = raw.split("=")
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            throw MathSolverException.InvalidRequest("Equation must contain a single '=' with left and right expressions.")
        }
        val lhsAst = parseOrThrow(parts[0])
        val rhsAst = parseOrThrow(parts[1])
        val vars = (collectVariables(lhsAst) + collectVariables(rhsAst)).distinct()
        if (vars.size > 1) {
            throw MathSolverException.InvalidRequest(
                "On-device equation solver supports 1 variable at a time (found: ${vars.joinToString(", ")})."
            )
        }
        val v = vars.firstOrNull() ?: variable

        val diffAst = AstNode.Binary('-', lhsAst, rhsAst)
        val poly = tryToPolynomial(diffAst, v)
            ?: throw MathSolverException.InvalidRequest(
                "On-device solver handles linear and quadratic equations in '$v'. Enable Online AI for non-polynomial equations."
            )

        val steps = mutableListOf(
            "Equation: ${parts[0].trim()} = ${parts[1].trim()}",
            "Move all terms to one side: ${poly.toDisplayString(v)} = 0",
        )

        return when (poly.degree) {
            -1, 0 -> {
                if (poly.isZero()) {
                    steps.add("Both sides are identically equal for all real $v.")
                    MathSolveResult(
                        plainText = "All real numbers (identity)",
                        latex = "$v \\in \\mathbb{R}",
                        steps = steps,
                        isExact = true,
                        providerId = id,
                    )
                } else {
                    steps.add("Simplified to contradiction ${poly.coeff(0).toDisplayString()} = 0.")
                    MathSolveResult(
                        plainText = "No solution",
                        latex = "\\varnothing",
                        steps = steps,
                        warnings = listOf("Contradiction: left and right sides can never be equal."),
                        isExact = true,
                        providerId = id,
                    )
                }
            }
            1 -> {
                val a = poly.coeff(1)
                val b = poly.coeff(0)
                val sol = -b / a
                steps.add("Isolate $v: ${a.toDisplayString()}*$v = ${(-b).toDisplayString()}")
                steps.add("Divide by ${a.toDisplayString()}: $v = ${sol.toDisplayString()}")
                val warnings = if (sol.den != BigInteger.ONE) {
                    listOf("Decimal approximation: $v ≈ ${formatDouble(sol.toDouble())}")
                } else emptyList()
                MathSolveResult(
                    plainText = "$v = ${sol.toDisplayString()}",
                    latex = "$v = ${sol.toLatex()}",
                    steps = steps,
                    warnings = warnings,
                    isExact = true,
                    providerId = id,
                )
            }
            2 -> {
                val a = poly.coeff(2)
                val b = poly.coeff(1)
                val c = poly.coeff(0)
                val disc = b * b - Rational.of(4) * a * c
                steps.add("Identify coefficients: a = ${a.toDisplayString()}, b = ${b.toDisplayString()}, c = ${c.toDisplayString()}")
                steps.add("Discriminant Δ = b² - 4ac = ${disc.toDisplayString()}")

                when {
                    disc.isZero() -> {
                        val root = -b / (Rational.of(2) * a)
                        steps.add("Δ = 0, so there is one repeated root: $v = -b / (2a) = ${root.toDisplayString()}")
                        MathSolveResult(
                            plainText = "$v = ${root.toDisplayString()}",
                            latex = "$v = ${root.toLatex()}",
                            steps = steps,
                            isExact = true,
                            providerId = id,
                        )
                    }
                    disc.isPositive() -> {
                        val exactRoot = disc.exactSqrt()
                        if (exactRoot != null) {
                            val twoA = Rational.of(2) * a
                            val r1 = (-b + exactRoot) / twoA
                            val r2 = (-b - exactRoot) / twoA
                            val sorted = listOf(r1, r2).sortedBy { it.toDouble() }
                            steps.add("√Δ = ${exactRoot.toDisplayString()} (exact rational root)")
                            steps.add("$v = (-b ± √Δ) / (2a) → ${sorted[0].toDisplayString()}, ${sorted[1].toDisplayString()}")
                            MathSolveResult(
                                plainText = "$v = ${sorted[0].toDisplayString()}, ${sorted[1].toDisplayString()}",
                                latex = "${v}_1 = ${sorted[0].toLatex()},\\; ${v}_2 = ${sorted[1].toLatex()}",
                                steps = steps,
                                isExact = true,
                                providerId = id,
                            )
                        } else {
                            val sd = sqrt(disc.toDouble())
                            val twoAd = 2.0 * a.toDouble()
                            val r1 = (-b.toDouble() + sd) / twoAd
                            val r2 = (-b.toDouble() - sd) / twoAd
                            val lo = minOf(r1, r2)
                            val hi = maxOf(r1, r2)
                            val plain = "$v ≈ ${formatDouble(lo)}, ${formatDouble(hi)}"
                            steps.add("√Δ ≈ ${formatDouble(sd)}")
                            steps.add("$v = (-b ± √Δ) / (2a) ≈ ${formatDouble(lo)}, ${formatDouble(hi)}")
                            MathSolveResult(
                                plainText = plain,
                                latex = "$v \\approx ${formatDouble(lo)},\\; ${formatDouble(hi)}",
                                steps = steps,
                                warnings = listOf("Roots are irrational; rounded to 6 decimal digits."),
                                isExact = false,
                                providerId = id,
                            )
                        }
                    }
                    else -> {
                        val realPart = -b / (Rational.of(2) * a)
                        val absDisc = -disc
                        val imagApprox = sqrt(absDisc.toDouble()) / abs(2.0 * a.toDouble())
                        val rpStr = formatDouble(realPart.toDouble())
                        val ipStr = formatDouble(imagApprox)
                        val plain = if (realPart.isZero()) {
                            "$v = ±${ipStr}i"
                        } else {
                            "$v = $rpStr ± ${ipStr}i"
                        }
                        steps.add("Δ < 0, so roots are complex conjugates.")
                        steps.add("$v = (-b ± i√|Δ|) / (2a) = $plain")
                        MathSolveResult(
                            plainText = plain,
                            latex = plain.replace("±", "\\pm "),
                            steps = steps,
                            warnings = listOf("No real roots (complex solutions shown)."),
                            isExact = false,
                            providerId = id,
                        )
                    }
                }
            }
            else -> throw MathSolverException.InvalidRequest(
                "Degree-${poly.degree} polynomial equations aren't solved offline yet. Enable Online AI for higher-degree algebra."
            )
        }
    }

    private fun solveDerivative(raw: String, variable: String): MathSolveResult {
        val inner = unwrapCommand(raw, listOf("d/d$variable", "d/dx", "derivative", "diff", "deriv"))
        val ast = parseOrThrow(inner)
        val vars = collectVariables(ast)
        val v = if (variable in vars) variable else (vars.firstOrNull() ?: variable)
        val derivAst = simplifyAst(differentiate(ast, v))
        val poly = tryToPolynomial(derivAst, v)
        val plain = poly?.toDisplayString(v) ?: astToString(derivAst)
        val latex = poly?.toLatex(v) ?: astToLatex(derivAst)
        return MathSolveResult(
            plainText = plain,
            latex = "\\frac{d}{d$v}\\left(${astToLatex(ast)}\\right) = $latex",
            steps = listOf(
                "Differentiate with respect to $v: d/d$v($inner)",
                "Apply power / sum / product / chain rules",
                "Simplified derivative: $plain",
            ),
            isExact = true,
            providerId = id,
        )
    }

    private fun solveIntegrate(raw: String, variable: String): MathSolveResult {
        val inner = unwrapCommand(raw, listOf("integrate", "integral", "int", "∫"))
        // Check for definite integral syntax: "expr, a, b"
        val args = splitTopLevelArgs(inner)
        if (args.size == 3) {
            val exprAst = parseOrThrow(args[0])
            val a = evalDouble(parseOrThrow(args[1]), emptyMap())
            val b = evalDouble(parseOrThrow(args[2]), emptyMap())
            val v = collectVariables(exprAst).firstOrNull() ?: variable
            val poly = tryToPolynomial(exprAst, v)
            if (poly != null) {
                val anti = poly.antiderivative()
                val exactA = tryEvalRational(parseOrThrow(args[1]))
                val exactB = tryEvalRational(parseOrThrow(args[2]))
                if (exactA != null && exactB != null) {
                    val value = anti.eval(exactB) - anti.eval(exactA)
                    val formatted = value.toDisplayString()
                    return MathSolveResult(
                        plainText = formatted,
                        latex = "\\int_{${args[1].trim()}}^{${args[2].trim()}} (${poly.toLatex(v)})\\,d$v = ${value.toLatex()}",
                        steps = listOf(
                            "Antiderivative: F($v) = ${anti.toDisplayString(v)}",
                            "Evaluate F(${args[2].trim()}) - F(${args[1].trim()}) = $formatted",
                        ),
                        isExact = true,
                        providerId = id,
                    )
                }
            }
            val approx = simpsonIntegral(exprAst, v, a, b, intervals = 200)
            val formatted = formatDouble(approx)
            return MathSolveResult(
                plainText = formatted,
                latex = "\\int_{${args[1].trim()}}^{${args[2].trim()}} (${astToLatex(exprAst)})\\,d$v \\approx $formatted",
                steps = listOf(
                    "Applied composite Simpson's rule (200 subintervals) on [${args[1].trim()}, ${args[2].trim()}]",
                    "Numerical approximation: ≈ $formatted",
                ),
                warnings = listOf("Numerical approximation via Simpson's rule."),
                isExact = false,
                providerId = id,
            )
        }

        val cleanedInner = inner.removeSuffix("d$variable").removeSuffix("dx").trim()
        val ast = parseOrThrow(cleanedInner)
        val v = collectVariables(ast).firstOrNull() ?: variable
        val poly = tryToPolynomial(ast, v)
            ?: throw MathSolverException.InvalidRequest(
                "Indefinite integration offline supports polynomials in $v. For definite integrals use int(expr, a, b)."
            )
        val anti = poly.antiderivative()
        val plain = "${anti.toDisplayString(v)} + C"
        return MathSolveResult(
            plainText = plain,
            latex = "\\int (${poly.toLatex(v)})\\,d$v = ${anti.toLatex(v)} + C",
            steps = listOf(
                "Apply power rule ∫ ${v}ⁿ d$v = $v^(n+1)/(n+1) term-by-term",
                "Add constant of integration C: $plain",
            ),
            isExact = true,
            providerId = id,
        )
    }

    private fun solveNumerical(expr: String, variable: String): MathSolveResult {
        val ast = parseOrThrow(expr)
        if (collectVariables(ast).isNotEmpty()) {
            throw MathSolverException.InvalidRequest("Numerical evaluation requires no unbound variables.")
        }
        val value = evalDouble(ast, emptyMap())
        val formatted = formatDouble(value)
        return MathSolveResult(
            plainText = formatted,
            latex = formatted,
            steps = listOf("Evaluated numerically: $expr ≈ $formatted"),
            warnings = if (tryEvalRational(ast) == null) listOf("Floating-point approximation.") else emptyList(),
            isExact = false,
            providerId = id,
        )
    }

    companion object {
        const val PROVIDER_ID = "keyscribe-on-device-math"

        fun createDefaultRouter(timeoutMs: Long = 3_000L): MathSolverRouter =
            MathSolverRouter(
                providers = listOf(OnDeviceMathEngine()),
                executionTimeoutMs = timeoutMs,
            )

        /**
         * Normalizes Unicode glyphs and common handwriting shorthand (e.g. `∫`, `√25`, `²`, `×`, `÷`).
         */
        fun normalizeForEngine(raw: String): String {
            val base = MathInputNormalizer.normalize(raw)
            val cleaned = base
                .replace("∫", "int")
                .replace("∞", "inf")
                .replace("−", "-")
                .replace("–", "-")
                .replace("—", "-")
                .replace("`", "")
                .replace("′", "'")
                .replace("==", "=")
                .replace("**", "^")
                .replace(Regex("""\b(sqrt|cbrt)\s+(\d+(?:\.\d+)?)""")) { m -> "${m.groupValues[1]}(${m.groupValues[2]})" }
                .replace(Regex("""sqrt(\d+(?:\.\d+)?)""")) { m -> "sqrt(${m.groupValues[1]})" }
                .replace(Regex("""sqrt([a-zA-Z])(?![a-zA-Z(])""")) { m -> "sqrt(${m.groupValues[1]})" }
                .replace(Regex("""cbrt(\d+(?:\.\d+)?)""")) { m -> "cbrt(${m.groupValues[1]})" }
                .replace(Regex("""\s+"""), " ")
                .trim()
            return MathInkRecognizer.stripTrailingEqualsOrQuestion(cleaned)
        }

        /**
         * Detects the most appropriate [MathOperation] from a normalized or raw math string.
         */
        fun detectOperation(raw: String): MathOperation {
            val norm = runCatching { normalizeForEngine(raw) }.getOrElse { raw.trim() }
            val lower = norm.lowercase()
            return when {
                lower.startsWith("d/d") ||
                    lower.startsWith("derivative(") ||
                    lower.startsWith("diff(") ||
                    lower.startsWith("deriv(")
                -> MathOperation.DERIVATIVE
                lower.startsWith("int(") ||
                    lower.startsWith("integrate(") ||
                    lower.startsWith("integral(")
                -> MathOperation.INTEGRATE
                lower.startsWith("factor(") -> MathOperation.FACTOR
                lower.startsWith("expand(") -> MathOperation.EXPAND
                lower.startsWith("simplify(") -> MathOperation.SIMPLIFY
                '=' in norm -> MathOperation.SOLVE_EQUATION
                else -> {
                    val hasVar = runCatching {
                        val engine = OnDeviceMathEngine()
                        val ast = Parser(engine.tokenize(norm)).parse()
                        engine.collectVariables(ast).isNotEmpty()
                    }.getOrDefault(false)
                    if (hasVar) MathOperation.SIMPLIFY else MathOperation.EVALUATE
                }
            }
        }

        fun operationLabel(operation: MathOperation): String = when (operation) {
            MathOperation.EVALUATE -> "Arithmetic"
            MathOperation.SIMPLIFY -> "Simplify"
            MathOperation.EXPAND -> "Expand"
            MathOperation.FACTOR -> "Factor"
            MathOperation.SOLVE_EQUATION -> "Equation"
            MathOperation.DERIVATIVE -> "Derivative"
            MathOperation.INTEGRATE -> "Integral"
            MathOperation.NUMERICAL_APPROXIMATION -> "Approx"
            MathOperation.SOLVE_SYSTEM -> "System"
            MathOperation.LIMIT -> "Limit"
            MathOperation.MATRIX_OPERATION -> "Matrix"
            MathOperation.PLOT -> "Plot"
        }

        fun stripCommandWrapper(raw: String): String =
            unwrapCommand(raw, listOf("factor", "expand", "simplify"))

        private fun unwrapCommand(raw: String, prefixes: List<String>): String {
            val t = raw.trim()
            val lower = t.lowercase()
            for (prefix in prefixes) {
                if (lower.startsWith(prefix)) {
                    val rest = t.substring(prefix.length).trim()
                    if (rest.startsWith("(") && rest.endsWith(")") && matchingCloseParen(rest, 0) == rest.lastIndex) {
                        return rest.substring(1, rest.lastIndex).trim()
                    }
                    return rest.trim()
                }
            }
            return t
        }

        private fun matchingCloseParen(s: String, openIdx: Int): Int {
            var depth = 0
            for (i in openIdx until s.length) {
                if (s[i] == '(') depth++
                else if (s[i] == ')') {
                    depth--
                    if (depth == 0) return i
                }
            }
            return -1
        }

        private fun splitTopLevelArgs(input: String): List<String> {
            val parts = mutableListOf<String>()
            var depth = 0
            var start = 0
            for (i in input.indices) {
                when (input[i]) {
                    '(' -> depth++
                    ')' -> depth--
                    ',' -> if (depth == 0) {
                        parts.add(input.substring(start, i).trim())
                        start = i + 1
                    }
                }
            }
            parts.add(input.substring(start).trim())
            return parts.filter { it.isNotEmpty() }
        }

        private fun detectPrimaryVariable(expr: String): String? =
            runCatching {
                val engine = OnDeviceMathEngine()
                engine.collectVariables(Parser(engine.tokenize(expr)).parse()).firstOrNull()
            }.getOrNull()

        private fun parseOrThrow(expr: String): AstNode {
            val cleaned = stripCommandWrapper(expr)
            val engine = OnDeviceMathEngine()
            val tokens = engine.tokenize(cleaned)
            return Parser(tokens).parse()
        }

        private fun buildFactoredQuadratic(
            a: BigInteger,
            minPower: Int,
            r1: Rational,
            r2: Rational,
            v: String,
        ): String {
            val sb = StringBuilder()
            // Absorb denominators cleanly into factors so e.g. 2x^2 + 5x - 3 => (2x - 1)(x + 3)
            var lead = Rational.of(a, BigInteger.ONE)
            val f1 = formatLinearFactor(r1, v) { denom -> lead /= Rational.of(denom) }
            val f2 = formatLinearFactor(r2, v) { denom -> lead /= Rational.of(denom) }
            if (lead != Rational.ONE) {
                if (lead == -Rational.ONE) sb.append("-")
                else sb.append(lead.toDisplayString())
            }
            if (minPower == 1) sb.append(v)
            else if (minPower > 1) sb.append("$v^$minPower")
            if (f1 == f2) {
                sb.append("($f1)^2")
            } else {
                sb.append("($f1)($f2)")
            }
            return sb.toString()
        }

        private fun formatLinearFactor(root: Rational, v: String, absorbDenom: (BigInteger) -> Unit): String {
            val d = root.den
            val n = root.num
            absorbDenom(d)
            val coef = if (d == BigInteger.ONE) v else "${d}$v"
            return when {
                n == BigInteger.ZERO -> coef
                n > BigInteger.ZERO -> "$coef - $n"
                else -> "$coef + ${n.abs()}"
            }
        }

        private fun exactIntSqrt(n: BigInteger): BigInteger? {
            if (n < BigInteger.ZERO) return null
            if (n == BigInteger.ZERO || n == BigInteger.ONE) return n
            var x = n
            var y = (x + BigInteger.ONE).shiftRight(1)
            while (y < x) {
                x = y
                y = (x + n / x).shiftRight(1)
            }
            return if (x * x == n) x else null
        }

        private fun formatDouble(value: Double): String {
            if (value.isNaN() || value.isInfinite()) {
                throw MathSolverException.InvalidRequest("Result is undefined or infinite.")
            }
            val cleaned = if (abs(value) < 1e-12) 0.0 else value
            val roundedInt = round(cleaned)
            if (abs(cleaned - roundedInt) < 1e-10 && abs(roundedInt) < 1e15) {
                return roundedInt.toLong().toString()
            }
            return BigDecimal.valueOf(cleaned)
                .round(MathContext(7))
                .stripTrailingZeros()
                .toPlainString()
        }
    }

    // -----------------------------------------------------------------------------------------
    // Tokenizer with implicit multiplication insertion
    // -----------------------------------------------------------------------------------------

    private sealed interface Token {
        data class Num(val raw: String) : Token
        data class Ident(val name: String) : Token
        data class Op(val symbol: Char) : Token
        data object LParen : Token
        data object RParen : Token
        data object Factorial : Token
        data object Percent : Token
    }

    private fun isKnownFunction(name: String): Boolean = name.lowercase() in KNOWN_FUNCTIONS

    private fun isKnownConstant(name: String): Boolean = name.lowercase() in setOf("pi", "e")

    private fun tokenize(input: String): List<Token> {
        val rawTokens = mutableListOf<Token>()
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    val start = i
                    var seenDot = false
                    while (i < input.length && (input[i].isDigit() || (input[i] == '.' && !seenDot))) {
                        if (input[i] == '.') seenDot = true
                        i++
                    }
                    val numStr = input.substring(start, i)
                    if (numStr == ".") throw MathSolverException.InvalidRequest("Unexpected decimal point '.'.")
                    rawTokens.add(Token.Num(numStr))
                }
                c.isLetter() -> {
                    val start = i
                    while (i < input.length && input[i].isLetter()) i++
                    val word = input.substring(start, i)
                    val lower = word.lowercase()
                    if (isKnownFunction(lower) || isKnownConstant(lower) || word.length == 1) {
                        rawTokens.add(Token.Ident(lower))
                    } else {
                        // Split multi-letter variable runs like "xy" or "ax" into implicit-multiplied single vars.
                        word.forEach { ch -> rawTokens.add(Token.Ident(ch.lowercase())) }
                    }
                }
                c in charArrayOf('+', '-', '*', '/', '^') -> {
                    rawTokens.add(Token.Op(c))
                    i++
                }
                c == '(' -> { rawTokens.add(Token.LParen); i++ }
                c == ')' -> { rawTokens.add(Token.RParen); i++ }
                c == '!' -> { rawTokens.add(Token.Factorial); i++ }
                c == '%' -> { rawTokens.add(Token.Percent); i++ }
                else -> throw MathSolverException.InvalidRequest("Unsupported symbol '$c' in expression.")
            }
        }
        if (rawTokens.isEmpty()) throw MathSolverException.InvalidRequest("Math expression is empty.")

        // Insert implicit multiplication tokens where standard math omits '*'
        val out = mutableListOf<Token>()
        for (idx in rawTokens.indices) {
            val cur = rawTokens[idx]
            if (idx > 0) {
                val prev = rawTokens[idx - 1]
                val prevIsVal = prev is Token.Num ||
                    prev is Token.RParen ||
                    prev is Token.Factorial ||
                    prev is Token.Percent ||
                    (prev is Token.Ident && !isKnownFunction(prev.name))
                val curStartsVal = cur is Token.LParen || cur is Token.Ident || cur is Token.Num
                if (prevIsVal && curStartsVal && !(prev is Token.Num && cur is Token.Num)) {
                    out.add(Token.Op('*'))
                }
            }
            out.add(cur)
        }
        return out
    }

    // -----------------------------------------------------------------------------------------
    // Recursive-descent AST parser
    // -----------------------------------------------------------------------------------------

    private sealed interface AstNode {
        data class Number(val raw: String, val value: Double) : AstNode
        data class Const(val name: String) : AstNode
        data class Var(val name: String) : AstNode
        data class UnaryMinus(val operand: AstNode) : AstNode
        data class Factorial(val operand: AstNode) : AstNode
        data class Percent(val operand: AstNode) : AstNode
        data class Binary(val op: Char, val left: AstNode, val right: AstNode) : AstNode
        data class Call(val fn: String, val arg: AstNode) : AstNode
    }

    private class Parser(private val tokens: List<Token>) {
        private var pos = 0

        fun parse(): AstNode {
            val node = parseAddSub()
            if (pos < tokens.size) {
                throw MathSolverException.InvalidRequest("Unexpected token near '${tokenLabel(tokens[pos])}'.")
            }
            return node
        }

        private fun parseAddSub(): AstNode {
            var left = parseMulDiv()
            while (pos < tokens.size) {
                val t = tokens[pos]
                if (t is Token.Op && (t.symbol == '+' || t.symbol == '-')) {
                    pos++
                    val right = parseMulDiv()
                    left = AstNode.Binary(t.symbol, left, right)
                } else break
            }
            return left
        }

        private fun parseMulDiv(): AstNode {
            var left = parseUnary()
            while (pos < tokens.size) {
                val t = tokens[pos]
                if (t is Token.Op && (t.symbol == '*' || t.symbol == '/')) {
                    pos++
                    val right = parseUnary()
                    left = AstNode.Binary(t.symbol, left, right)
                } else break
            }
            return left
        }

        private fun parseUnary(): AstNode {
            if (pos < tokens.size) {
                val t = tokens[pos]
                if (t is Token.Op && t.symbol == '-') {
                    pos++
                    return AstNode.UnaryMinus(parseUnary())
                }
                if (t is Token.Op && t.symbol == '+') {
                    pos++
                    return parseUnary()
                }
            }
            return parsePower()
        }

        private fun parsePower(): AstNode {
            var base = parsePostfix()
            if (pos < tokens.size) {
                val t = tokens[pos]
                if (t is Token.Op && t.symbol == '^') {
                    pos++
                    val exponent = parseUnary()
                    base = AstNode.Binary('^', base, exponent)
                }
            }
            return base
        }

        private fun parsePostfix(): AstNode {
            var node = parsePrimary()
            while (pos < tokens.size) {
                when (tokens[pos]) {
                    is Token.Factorial -> { pos++; node = AstNode.Factorial(node) }
                    is Token.Percent -> { pos++; node = AstNode.Percent(node) }
                    else -> break
                }
            }
            return node
        }

        private fun parsePrimary(): AstNode {
            if (pos >= tokens.size) {
                throw MathSolverException.InvalidRequest("Incomplete math expression.")
            }
            return when (val t = tokens[pos++]) {
                is Token.Num -> {
                    val v = t.raw.toDoubleOrNull()
                        ?: throw MathSolverException.InvalidRequest("Invalid number '${t.raw}'.")
                    AstNode.Number(t.raw, v)
                }
                is Token.Ident -> when {
                    t.name in KNOWN_FUNCTIONS -> {
                        val arg = if (pos < tokens.size && tokens[pos] is Token.LParen) {
                            pos++
                            val inner = parseAddSub()
                            if (pos >= tokens.size || tokens[pos] !is Token.RParen) {
                                throw MathSolverException.InvalidRequest("Missing closing ')' for ${t.name}(...).")
                            }
                            pos++
                            inner
                        } else {
                            parsePower()
                        }
                        AstNode.Call(t.name, arg)
                    }
                    t.name == "pi" || t.name == "e" -> AstNode.Const(t.name)
                    else -> AstNode.Var(t.name)
                }
                is Token.LParen -> {
                    val inner = parseAddSub()
                    if (pos >= tokens.size || tokens[pos] !is Token.RParen) {
                        throw MathSolverException.InvalidRequest("Unbalanced parentheses: missing ')'.")
                    }
                    pos++
                    inner
                }
                else -> throw MathSolverException.InvalidRequest("Unexpected '${tokenLabel(t)}' in expression.")
            }
        }

        private fun tokenLabel(t: Token): String = when (t) {
            is Token.Num -> t.raw
            is Token.Ident -> t.name
            is Token.Op -> t.symbol.toString()
            Token.LParen -> "("
            Token.RParen -> ")"
            Token.Factorial -> "!"
            Token.Percent -> "%"
        }
    }

    // -----------------------------------------------------------------------------------------
    // Exact rational arithmetic
    // -----------------------------------------------------------------------------------------

    private data class Rational private constructor(val num: BigInteger, val den: BigInteger) {
        operator fun plus(o: Rational): Rational = of(num * o.den + o.num * den, den * o.den)
        operator fun minus(o: Rational): Rational = of(num * o.den - o.num * den, den * o.den)
        operator fun times(o: Rational): Rational = of(num * o.num, den * o.den)
        operator fun div(o: Rational): Rational {
            if (o.num == BigInteger.ZERO) throw MathSolverException.InvalidRequest("Division by zero.")
            return of(num * o.den, den * o.num)
        }
        operator fun unaryMinus(): Rational = Rational(-num, den)

        fun pow(exp: Int): Rational {
            if (exp == 0) return ONE
            return if (exp > 0) {
                Rational(num.pow(exp), den.pow(exp))
            } else {
                if (num == BigInteger.ZERO) throw MathSolverException.InvalidRequest("Division by zero in negative power.")
                of(den.pow(-exp), num.pow(-exp))
            }
        }

        fun exactSqrt(): Rational? {
            if (num < BigInteger.ZERO) return null
            val sn = exactIntSqrt(num) ?: return null
            val sd = exactIntSqrt(den) ?: return null
            return of(sn, sd)
        }

        fun isZero(): Boolean = num == BigInteger.ZERO
        fun isPositive(): Boolean = num > BigInteger.ZERO
        fun isNegative(): Boolean = num < BigInteger.ZERO
        fun isInteger(): Boolean = den == BigInteger.ONE
        fun toDouble(): Double = num.toDouble() / den.toDouble()

        fun toDisplayString(): String =
            if (den == BigInteger.ONE) num.toString() else "$num/$den"

        fun toLatex(): String =
            if (den == BigInteger.ONE) num.toString()
            else if (num < BigInteger.ZERO) "-\\frac{${num.abs()}}{$den}"
            else "\\frac{$num}{$den}"

        companion object {
            val ZERO = Rational(BigInteger.ZERO, BigInteger.ONE)
            val ONE = Rational(BigInteger.ONE, BigInteger.ONE)

            fun of(n: Long): Rational = Rational(BigInteger.valueOf(n), BigInteger.ONE)
            fun of(n: BigInteger, d: BigInteger = BigInteger.ONE): Rational {
                require(d != BigInteger.ZERO) { "Division by zero." }
                if (n == BigInteger.ZERO) return ZERO
                val sign = if (d < BigInteger.ZERO) -BigInteger.ONE else BigInteger.ONE
                val sn = n * sign
                val sd = d * sign
                val g = sn.gcd(sd)
                return Rational(sn / g, sd / g)
            }

            fun parseDecimal(raw: String): Rational? = runCatching {
                val bd = BigDecimal(raw).stripTrailingZeros()
                val scale = bd.scale()
                if (scale <= 0) {
                    of(bd.toBigIntegerExact())
                } else if (scale <= 12) {
                    of(bd.unscaledValue(), BigInteger.TEN.pow(scale))
                } else null
            }.getOrNull()
        }
    }

    // -----------------------------------------------------------------------------------------
    // Single-variable polynomial over exact Rationals
    // -----------------------------------------------------------------------------------------

    private class Polynomial(rawCoeffs: Map<Int, Rational>) {
        val coeffs: Map<Int, Rational> = rawCoeffs.filterValues { !it.isZero() }
        val degree: Int get() = coeffs.keys.maxOrNull() ?: -1

        fun coeff(power: Int): Rational = coeffs[power] ?: Rational.ZERO
        fun isZero(): Boolean = coeffs.isEmpty()
        fun allIntegerCoeffs(): Boolean = coeffs.values.all { it.isInteger() }

        operator fun plus(o: Polynomial): Polynomial {
            val m = coeffs.toMutableMap()
            o.coeffs.forEach { (p, c) -> m[p] = (m[p] ?: Rational.ZERO) + c }
            return Polynomial(m)
        }

        operator fun minus(o: Polynomial): Polynomial {
            val m = coeffs.toMutableMap()
            o.coeffs.forEach { (p, c) -> m[p] = (m[p] ?: Rational.ZERO) - c }
            return Polynomial(m)
        }

        operator fun times(o: Polynomial): Polynomial {
            if (isZero() || o.isZero()) return ZERO
            if (degree + o.degree > MAX_POLY_DEGREE) {
                throw MathSolverException.InvalidRequest("Polynomial degree exceeds $MAX_POLY_DEGREE.")
            }
            val m = mutableMapOf<Int, Rational>()
            coeffs.forEach { (p1, c1) ->
                o.coeffs.forEach { (p2, c2) ->
                    val p = p1 + p2
                    m[p] = (m[p] ?: Rational.ZERO) + c1 * c2
                }
            }
            return Polynomial(m)
        }

        fun pow(exp: Int): Polynomial {
            if (exp == 0) return ONE
            var res = ONE
            repeat(exp) { res *= this }
            return res
        }

        fun antiderivative(): Polynomial {
            val m = mutableMapOf<Int, Rational>()
            coeffs.forEach { (p, c) ->
                val np = p + 1
                m[np] = c / Rational.of(np.toLong())
            }
            return Polynomial(m)
        }

        fun eval(x: Rational): Rational {
            var total = Rational.ZERO
            coeffs.forEach { (p, c) -> total += c * x.pow(p) }
            return total
        }

        fun toDisplayString(v: String): String {
            if (isZero()) return "0"
            val terms = coeffs.entries.sortedByDescending { it.key }
            val sb = StringBuilder()
            terms.forEachIndexed { idx, (p, c) ->
                val neg = c.isNegative()
                val absC = if (neg) -c else c
                if (idx == 0) {
                    if (neg) sb.append("-")
                } else {
                    sb.append(if (neg) " - " else " + ")
                }
                when {
                    p == 0 -> sb.append(absC.toDisplayString())
                    p == 1 && absC == Rational.ONE -> sb.append(v)
                    p == 1 -> sb.append("${absC.toDisplayString()}$v")
                    absC == Rational.ONE -> sb.append("$v^$p")
                    else -> sb.append("${absC.toDisplayString()}$v^$p")
                }
            }
            return sb.toString()
        }

        fun toLatex(v: String): String {
            if (isZero()) return "0"
            val terms = coeffs.entries.sortedByDescending { it.key }
            val sb = StringBuilder()
            terms.forEachIndexed { idx, (p, c) ->
                val neg = c.isNegative()
                val absC = if (neg) -c else c
                if (idx == 0) {
                    if (neg) sb.append("-")
                } else {
                    sb.append(if (neg) " - " else " + ")
                }
                when {
                    p == 0 -> sb.append(absC.toLatex())
                    p == 1 && absC == Rational.ONE -> sb.append(v)
                    p == 1 -> sb.append("${absC.toLatex()}$v")
                    absC == Rational.ONE -> sb.append("$v^{$p}")
                    else -> sb.append("${absC.toLatex()}$v^{$p}")
                }
            }
            return sb.toString()
        }

        companion object {
            val ZERO = Polynomial(emptyMap())
            val ONE = Polynomial(mapOf(0 to Rational.ONE))
            fun constant(c: Rational): Polynomial = if (c.isZero()) ZERO else Polynomial(mapOf(0 to c))
            fun variable(): Polynomial = Polynomial(mapOf(1 to Rational.ONE))
        }
    }

    // -----------------------------------------------------------------------------------------
    // Evaluation, Polynomial Conversion, Differentiation & Simplification
    // -----------------------------------------------------------------------------------------

    private fun tryEvalRational(node: AstNode): Rational? = when (node) {
        is AstNode.Number -> Rational.parseDecimal(node.raw)
        is AstNode.Const -> null
        is AstNode.Var -> null
        is AstNode.UnaryMinus -> tryEvalRational(node.operand)?.unaryMinus()
        is AstNode.Percent -> tryEvalRational(node.operand)?.div(Rational.of(100))
        is AstNode.Factorial -> {
            val inner = tryEvalRational(node.operand) ?: return null
            if (!inner.isInteger() || inner.isNegative() || inner.num > BigInteger.valueOf(20)) return null
            val n = inner.num.toInt()
            var acc = BigInteger.ONE
            for (k in 2..n) acc *= BigInteger.valueOf(k.toLong())
            Rational.of(acc)
        }
        is AstNode.Binary -> {
            val l = tryEvalRational(node.left) ?: return null
            val r = tryEvalRational(node.right) ?: return null
            when (node.op) {
                '+' -> l + r
                '-' -> l - r
                '*' -> l * r
                '/' -> l / r
                '^' -> if (r.isInteger() && r.num.abs() <= BigInteger.valueOf(20)) {
                    l.pow(r.num.toInt())
                } else null
                else -> null
            }
        }
        is AstNode.Call -> {
            if (node.fn == "sqrt") {
                val inner = tryEvalRational(node.arg) ?: return null
                if (inner.isNegative()) {
                    throw MathSolverException.InvalidRequest("Square root of a negative number is not real.")
                }
                inner.exactSqrt()
            } else null
        }
    }

    // -----------------------------------------------------------------------------------------
    // PEMDAS / BODMAS Step-by-Step Reduction
    // -----------------------------------------------------------------------------------------

    private sealed interface StepNode {
        data class Lit(val display: String, val rational: Rational?, val value: Double) : StepNode
        data class Neg(val operand: StepNode) : StepNode
        data class Fact(val operand: StepNode) : StepNode
        data class Pct(val operand: StepNode) : StepNode
        data class Bin(val op: Char, val left: StepNode, val right: StepNode, val inParens: Boolean = false) : StepNode
        data class Fn(val fn: String, val arg: StepNode) : StepNode
    }

    private fun astPrec(node: AstNode): Int = when (node) {
        is AstNode.Binary -> when (node.op) {
            '+', '-' -> 1
            '*', '/' -> 2
            '^' -> 4
            else -> 1
        }
        is AstNode.UnaryMinus -> 3
        is AstNode.Factorial, is AstNode.Percent -> 5
        is AstNode.Number, is AstNode.Const, is AstNode.Var, is AstNode.Call -> 6
    }

    private fun toStepNode(node: AstNode, parentPrec: Int = 0, isRightChildOfSubDiv: Boolean = false): StepNode {
        val myPrec = astPrec(node)
        return when (node) {
            is AstNode.Number -> {
                val r = Rational.parseDecimal(node.raw)
                val disp = r?.toDisplayString() ?: formatDouble(node.value)
                StepNode.Lit(disp, r, node.value)
            }
            is AstNode.Const -> when (node.name) {
                "pi" -> StepNode.Lit("π", null, PI)
                "e" -> StepNode.Lit("e", null, kotlin.math.E)
                else -> StepNode.Lit(node.name, null, evalDouble(node, emptyMap()))
            }
            is AstNode.Var -> StepNode.Lit(node.name, null, 0.0)
            is AstNode.UnaryMinus -> StepNode.Neg(toStepNode(node.operand, parentPrec = 3))
            is AstNode.Factorial -> StepNode.Fact(toStepNode(node.operand, parentPrec = 5))
            is AstNode.Percent -> StepNode.Pct(toStepNode(node.operand, parentPrec = 5))
            is AstNode.Call -> StepNode.Fn(node.fn, toStepNode(node.arg, parentPrec = 0))
            is AstNode.Binary -> {
                val wrapped = myPrec < parentPrec || (isRightChildOfSubDiv && myPrec == parentPrec)
                val subDivRight = node.op == '-' || node.op == '/'
                val leftNode = toStepNode(node.left, parentPrec = if (node.op == '^') 5 else myPrec)
                val rightNode = toStepNode(
                    node.right,
                    parentPrec = if (node.op == '^') 3 else myPrec,
                    isRightChildOfSubDiv = subDivRight,
                )
                StepNode.Bin(node.op, leftNode, rightNode, inParens = wrapped)
            }
        }
    }

    private fun stepNodePrec(node: StepNode): Int = when (node) {
        is StepNode.Bin -> when (node.op) {
            '+', '-' -> 1
            '*', '/' -> 2
            '^' -> 4
            else -> 1
        }
        is StepNode.Neg -> 3
        is StepNode.Fact, is StepNode.Pct -> 5
        is StepNode.Lit, is StepNode.Fn -> 6
    }

    private fun formatStepNode(node: StepNode): String = when (node) {
        is StepNode.Lit -> {
            val isFrac = node.rational != null && node.rational.den != BigInteger.ONE
            if (isFrac) "(${node.display})" else node.display
        }
        is StepNode.Neg -> {
            val inner = formatStepNode(node.operand)
            if (node.operand is StepNode.Bin) "-($inner)" else "-$inner"
        }
        is StepNode.Fact -> "${formatStepNode(node.operand)}!"
        is StepNode.Pct -> "${formatStepNode(node.operand)}%"
        is StepNode.Fn -> "${node.fn}(${formatStepNode(node.arg)})"
        is StepNode.Bin -> {
            val l = formatStepNode(node.left)
            val r = formatStepNode(node.right)
            val core = if (node.op == '^') "$l^$r" else "$l ${node.op} $r"
            if (node.inParens) "($core)" else core
        }
    }

    private fun stepLeafValue(node: StepNode): StepNode.Lit? = when (node) {
        is StepNode.Lit -> node
        is StepNode.Neg -> {
            val inner = node.operand as? StepNode.Lit ?: return null
            val negR = inner.rational?.unaryMinus()
            val negD = -inner.value
            val disp = negR?.toDisplayString() ?: formatDouble(negD)
            StepNode.Lit(disp, negR, negD)
        }
        else -> null
    }

    private fun evalStepBinary(op: Char, left: StepNode.Lit, right: StepNode.Lit): StepNode.Lit? {
        val r = if (left.rational != null && right.rational != null) {
            runCatching {
                when (op) {
                    '+' -> left.rational + right.rational
                    '-' -> left.rational - right.rational
                    '*' -> left.rational * right.rational
                    '/' -> left.rational / right.rational
                    '^' -> if (right.rational.isInteger() && right.rational.num.abs() <= BigInteger.valueOf(20)) {
                        left.rational.pow(right.rational.num.toInt())
                    } else null
                    else -> null
                }
            }.getOrNull()
        } else null
        if (r != null) {
            return StepNode.Lit(r.toDisplayString(), r, r.toDouble())
        }
        val d = when (op) {
            '+' -> left.value + right.value
            '-' -> left.value - right.value
            '*' -> left.value * right.value
            '/' -> if (abs(right.value) == 0.0) return null else left.value / right.value
            '^' -> left.value.pow(right.value)
            else -> return null
        }
        if (d.isNaN() || d.isInfinite()) return null
        return StepNode.Lit(formatDouble(d), null, d)
    }

    private fun formatOperand(lit: StepNode.Lit): String =
        if ((lit.rational != null && lit.rational.den != BigInteger.ONE) || lit.display.startsWith("-")) {
            "(${lit.display})"
        } else {
            lit.display
        }

    private data class StepReduction(
        val priority: Int,
        val order: Int,
        val label: String,
        val detail: String,
        val nextRoot: StepNode,
    )

    private fun buildPemdasSteps(ast: AstNode, rawExpr: String): List<String> {
        var current = toStepNode(ast)
        if (current is StepNode.Lit || (current is StepNode.Neg && current.operand is StepNode.Lit)) {
            return emptyList()
        }
        val steps = mutableListOf<String>()
        val startDisplay = formatStepNode(current)
        steps.add("Expression: $startDisplay")
        var iterations = 0
        while (iterations < 24) {
            iterations++
            var orderCounter = 0
            var best: StepReduction? = null

            fun consider(cand: StepReduction) {
                if (best == null || cand.priority < best!!.priority ||
                    (cand.priority == best!!.priority && cand.order < best!!.order)
                ) {
                    best = cand
                }
            }

            fun visit(node: StepNode, parenDepth: Int, rebuild: (StepNode) -> StepNode) {
                val myOrder = orderCounter++
                val nextDepth = if (node is StepNode.Bin && node.inParens) parenDepth + 1 else parenDepth
                val depthBoost = -parenDepth * 10

                when (node) {
                    is StepNode.Lit -> Unit
                    is StepNode.Neg -> {
                        val innerLit = node.operand as? StepNode.Lit
                        if (innerLit != null) {
                            // Standalone negation of a computed value (e.g. -2^2 after 2^2 = 4)
                            return
                        }
                        visit(node.operand, nextDepth) { rebuild(node.copy(operand = it)) }
                    }
                    is StepNode.Fact -> {
                        val leaf = stepLeafValue(node.operand)
                        if (leaf != null) {
                            val v = leaf.value
                            if (v >= 0 && abs(v - round(v)) <= 1e-9 && v <= 20) {
                                val n = round(v).toInt()
                                var acc = BigInteger.ONE
                                for (k in 2..n) acc *= BigInteger.valueOf(k.toLong())
                                val res = StepNode.Lit(acc.toString(), Rational.of(acc), acc.toDouble())
                                consider(
                                    StepReduction(
                                        priority = depthBoost + 1,
                                        order = myOrder,
                                        label = "Factorial (PEMDAS)",
                                        detail = "${formatOperand(leaf)}! = ${res.display}",
                                        nextRoot = rebuild(res),
                                    )
                                )
                            }
                        } else {
                            visit(node.operand, nextDepth) { rebuild(node.copy(operand = it)) }
                        }
                    }
                    is StepNode.Pct -> {
                        val leaf = stepLeafValue(node.operand)
                        if (leaf != null) {
                            val r = leaf.rational?.div(Rational.of(100))
                            val d = leaf.value / 100.0
                            val res = StepNode.Lit(r?.toDisplayString() ?: formatDouble(d), r, d)
                            consider(
                                StepReduction(
                                    priority = depthBoost + 1,
                                    order = myOrder,
                                    label = "Percent (PEMDAS)",
                                    detail = "${formatOperand(leaf)}% = ${res.display}",
                                    nextRoot = rebuild(res),
                                )
                            )
                        } else {
                            visit(node.operand, nextDepth) { rebuild(node.copy(operand = it)) }
                        }
                    }
                    is StepNode.Fn -> {
                        val leaf = stepLeafValue(node.arg)
                        if (leaf != null) {
                            val res = runCatching {
                                val r = if (node.fn == "sqrt" && leaf.rational != null && !leaf.rational.isNegative()) {
                                    leaf.rational.exactSqrt()
                                } else null
                                if (r != null) {
                                    StepNode.Lit(r.toDisplayString(), r, r.toDouble())
                                } else {
                                    val d = evalDouble(AstNode.Call(node.fn, AstNode.Number(leaf.display, leaf.value)), emptyMap())
                                    StepNode.Lit(formatDouble(d), null, d)
                                }
                            }.getOrNull()
                            if (res != null) {
                                consider(
                                    StepReduction(
                                        priority = depthBoost + 0,
                                        order = myOrder,
                                        label = "Function (${node.fn})",
                                        detail = "${node.fn}(${leaf.display}) = ${res.display}",
                                        nextRoot = rebuild(res),
                                    )
                                )
                            }
                        } else {
                            visit(node.arg, nextDepth + 1) { rebuild(node.copy(arg = it)) }
                        }
                    }
                    is StepNode.Bin -> {
                        val lLeaf = stepLeafValue(node.left)
                        val rLeaf = stepLeafValue(node.right)
                        val canReduce = lLeaf != null && rLeaf != null &&
                            !(node.op == '^' && node.left is StepNode.Neg) // keep -2^2 as -(2^2)
                        if (canReduce && lLeaf != null && rLeaf != null) {
                            val res = evalStepBinary(node.op, lLeaf, rLeaf)
                            if (res != null) {
                                val opRank = when (node.op) {
                                    '^' -> 2
                                    '*', '/' -> 3
                                    else -> 4
                                }
                                val opLabel = when {
                                    node.inParens -> "Parentheses (PEMDAS)"
                                    node.op == '^' -> "Exponent (Orders)"
                                    node.op == '*' -> "Multiply (PEMDAS)"
                                    node.op == '/' -> "Divide (PEMDAS)"
                                    node.op == '+' -> "Add (PEMDAS)"
                                    else -> "Subtract (PEMDAS)"
                                }
                                val detail = if (node.op == '^') {
                                    "${formatOperand(lLeaf)}^${formatOperand(rLeaf)} = ${res.display}"
                                } else {
                                    "${formatOperand(lLeaf)} ${node.op} ${formatOperand(rLeaf)} = ${res.display}"
                                }
                                consider(
                                    StepReduction(
                                        priority = -nextDepth * 10 + opRank,
                                        order = myOrder,
                                        label = opLabel,
                                        detail = detail,
                                        nextRoot = rebuild(res),
                                    )
                                )
                            }
                        } else {
                            visit(node.left, nextDepth) { rebuild(node.copy(left = it)) }
                            visit(node.right, nextDepth) { rebuild(node.copy(right = it)) }
                        }
                    }
                }
            }

            visit(current, 0) { it }
            val chosen = best ?: break
            current = chosen.nextRoot
            val afterDisplay = formatStepNode(current)
            val isDone = current is StepNode.Lit ||
                (current is StepNode.Neg && current.operand is StepNode.Lit)
            if (isDone) {
                steps.add("${chosen.label}: ${chosen.detail}")
                break
            } else {
                steps.add("${chosen.label}: ${chosen.detail} → $afterDisplay")
            }
        }
        // Only emit PEMDAS steps when there was at least one actual reduction step
        return if (steps.size >= 2) steps else emptyList()
    }

    private fun evalDouble(node: AstNode, vars: Map<String, Double>): Double = when (node) {
        is AstNode.Number -> node.value
        is AstNode.Const -> when (node.name) {
            "pi" -> PI
            "e" -> kotlin.math.E
            else -> throw MathSolverException.InvalidRequest("Unknown constant '${node.name}'.")
        }
        is AstNode.Var -> vars[node.name]
            ?: throw MathSolverException.InvalidRequest("Unknown variable '${node.name}'.")
        is AstNode.UnaryMinus -> -evalDouble(node.operand, vars)
        is AstNode.Percent -> evalDouble(node.operand, vars) / 100.0
        is AstNode.Factorial -> {
            val v = evalDouble(node.operand, vars)
            if (v < 0 || abs(v - round(v)) > 1e-9 || v > 170) {
                throw MathSolverException.InvalidRequest("Factorial requires an integer from 0 to 170.")
            }
            val n = round(v).toInt()
            var acc = 1.0
            for (k in 2..n) acc *= k
            acc
        }
        is AstNode.Binary -> {
            val l = evalDouble(node.left, vars)
            val r = evalDouble(node.right, vars)
            when (node.op) {
                '+' -> l + r
                '-' -> l - r
                '*' -> l * r
                '/' -> {
                    if (abs(r) == 0.0) throw MathSolverException.InvalidRequest("Division by zero.")
                    l / r
                }
                '^' -> {
                    val p = l.pow(r)
                    if (p.isNaN()) throw MathSolverException.InvalidRequest("Undefined real power ($l ^ $r).")
                    p
                }
                else -> throw MathSolverException.InvalidRequest("Unsupported operator '${node.op}'.")
            }
        }
        is AstNode.Call -> {
            val x = evalDouble(node.arg, vars)
            when (node.fn) {
                "sqrt" -> {
                    if (x < 0.0) throw MathSolverException.InvalidRequest("Square root of a negative number is not real.")
                    sqrt(x)
                }
                "cbrt" -> kotlin.math.cbrt(x)
                "abs" -> abs(x)
                "sin" -> sin(x)
                "cos" -> cos(x)
                "tan" -> tan(x)
                "asin" -> {
                    if (x < -1.0 || x > 1.0) throw MathSolverException.InvalidRequest("asin domain is [-1, 1].")
                    asin(x)
                }
                "acos" -> {
                    if (x < -1.0 || x > 1.0) throw MathSolverException.InvalidRequest("acos domain is [-1, 1].")
                    acos(x)
                }
                "atan" -> atan(x)
                "sinh" -> sinh(x)
                "cosh" -> cosh(x)
                "tanh" -> tanh(x)
                "ln" -> {
                    if (x <= 0.0) throw MathSolverException.InvalidRequest("ln domain is x > 0.")
                    ln(x)
                }
                "log", "log10" -> {
                    if (x <= 0.0) throw MathSolverException.InvalidRequest("log domain is x > 0.")
                    log10(x)
                }
                "exp" -> exp(x)
                "floor" -> floor(x)
                "ceil" -> ceil(x)
                "round" -> round(x)
                else -> throw MathSolverException.InvalidRequest("Unsupported function '${node.fn}'.")
            }
        }
    }

    private fun tryToPolynomial(node: AstNode, variable: String): Polynomial? = when (node) {
        is AstNode.Number -> Rational.parseDecimal(node.raw)?.let { Polynomial.constant(it) }
        is AstNode.Var -> if (node.name == variable) Polynomial.variable() else null
        is AstNode.Const -> null
        is AstNode.UnaryMinus -> tryToPolynomial(node.operand, variable)?.let { Polynomial.ZERO - it }
        is AstNode.Percent -> tryToPolynomial(node.operand, variable)?.let {
            it * Polynomial.constant(Rational.of(BigInteger.ONE, BigInteger.valueOf(100)))
        }
        is AstNode.Factorial -> tryEvalRational(node)?.let { Polynomial.constant(it) }
        is AstNode.Call -> tryEvalRational(node)?.let { Polynomial.constant(it) }
        is AstNode.Binary -> {
            val l = tryToPolynomial(node.left, variable) ?: return null
            val r = tryToPolynomial(node.right, variable) ?: return null
            when (node.op) {
                '+' -> l + r
                '-' -> l - r
                '*' -> l * r
                '/' -> if (r.degree == 0 && !r.isZero()) {
                    l * Polynomial.constant(Rational.ONE / r.coeff(0))
                } else null
                '^' -> if (r.degree == 0 && r.coeff(0).isInteger() && !r.coeff(0).isNegative()) {
                    val e = r.coeff(0).num.toInt()
                    if (e <= MAX_POLY_DEGREE) l.pow(e) else null
                } else null
                else -> null
            }
        }
    }

    private fun differentiate(node: AstNode, v: String): AstNode = when (node) {
        is AstNode.Number, is AstNode.Const -> AstNode.Number("0", 0.0)
        is AstNode.Var -> if (node.name == v) AstNode.Number("1", 1.0) else AstNode.Number("0", 0.0)
        is AstNode.UnaryMinus -> AstNode.UnaryMinus(differentiate(node.operand, v))
        is AstNode.Percent -> AstNode.Binary('/', differentiate(node.operand, v), AstNode.Number("100", 100.0))
        is AstNode.Factorial -> throw MathSolverException.InvalidRequest("Cannot differentiate factorial offline.")
        is AstNode.Binary -> {
            val u = node.left
            val w = node.right
            val du = differentiate(u, v)
            val dw = differentiate(w, v)
            when (node.op) {
                '+' -> AstNode.Binary('+', du, dw)
                '-' -> AstNode.Binary('-', du, dw)
                '*' -> AstNode.Binary('+', AstNode.Binary('*', du, w), AstNode.Binary('*', u, dw))
                '/' -> AstNode.Binary(
                    '/',
                    AstNode.Binary('-', AstNode.Binary('*', du, w), AstNode.Binary('*', u, dw)),
                    AstNode.Binary('^', w, AstNode.Number("2", 2.0)),
                )
                '^' -> {
                    if (v !in collectVariables(w)) {
                        AstNode.Binary(
                            '*',
                            AstNode.Binary(
                                '*',
                                w,
                                AstNode.Binary('^', u, AstNode.Binary('-', w, AstNode.Number("1", 1.0))),
                            ),
                            du,
                        )
                    } else if (v !in collectVariables(u)) {
                        AstNode.Binary('*', AstNode.Binary('*', node, AstNode.Call("ln", u)), dw)
                    } else {
                        throw MathSolverException.InvalidRequest("Enable Online AI for variable-base/variable-exponent derivatives.")
                    }
                }
                else -> throw MathSolverException.InvalidRequest("Cannot differentiate operator '${node.op}'.")
            }
        }
        is AstNode.Call -> {
            val u = node.arg
            val du = differentiate(u, v)
            val outer = when (node.fn) {
                "sin" -> AstNode.Call("cos", u)
                "cos" -> AstNode.UnaryMinus(AstNode.Call("sin", u))
                "tan" -> AstNode.Binary('/', AstNode.Number("1", 1.0), AstNode.Binary('^', AstNode.Call("cos", u), AstNode.Number("2", 2.0)))
                "exp" -> AstNode.Call("exp", u)
                "ln" -> AstNode.Binary('/', AstNode.Number("1", 1.0), u)
                "sqrt" -> AstNode.Binary('/', AstNode.Number("1", 1.0), AstNode.Binary('*', AstNode.Number("2", 2.0), AstNode.Call("sqrt", u)))
                else -> throw MathSolverException.InvalidRequest("Derivative of '${node.fn}' is not supported offline.")
            }
            AstNode.Binary('*', outer, du)
        }
    }

    private fun simplifyAst(node: AstNode): AstNode = when (node) {
        is AstNode.Number, is AstNode.Const, is AstNode.Var -> node
        is AstNode.UnaryMinus -> {
            val inner = simplifyAst(node.operand)
            when (inner) {
                is AstNode.UnaryMinus -> inner.operand
                is AstNode.Number -> if (inner.value == 0.0) inner else AstNode.UnaryMinus(inner)
                else -> AstNode.UnaryMinus(inner)
            }
        }
        is AstNode.Factorial -> AstNode.Factorial(simplifyAst(node.operand))
        is AstNode.Percent -> AstNode.Percent(simplifyAst(node.operand))
        is AstNode.Call -> AstNode.Call(node.fn, simplifyAst(node.arg))
        is AstNode.Binary -> {
            val l = simplifyAst(node.left)
            val r = simplifyAst(node.right)
            val combined = AstNode.Binary(node.op, l, r)
            val rat = runCatching { tryEvalRational(combined) }.getOrNull()
            if (rat != null && rat.isInteger()) {
                return AstNode.Number(rat.toDisplayString(), rat.toDouble())
            }
            when (node.op) {
                '+' -> when {
                    isZeroNode(l) -> r
                    isZeroNode(r) -> l
                    else -> combined
                }
                '-' -> when {
                    isZeroNode(r) -> l
                    isZeroNode(l) -> simplifyAst(AstNode.UnaryMinus(r))
                    else -> combined
                }
                '*' -> when {
                    isZeroNode(l) || isZeroNode(r) -> AstNode.Number("0", 0.0)
                    isOneNode(l) -> r
                    isOneNode(r) -> l
                    else -> combined
                }
                '/' -> when {
                    isZeroNode(l) -> AstNode.Number("0", 0.0)
                    isOneNode(r) -> l
                    else -> combined
                }
                '^' -> when {
                    isZeroNode(r) -> AstNode.Number("1", 1.0)
                    isOneNode(r) -> l
                    else -> combined
                }
                else -> combined
            }
        }
    }

    private fun simpsonIntegral(ast: AstNode, variable: String, a: Double, b: Double, intervals: Int): Double {
        val n = if (intervals % 2 == 0) intervals else intervals + 1
        val h = (b - a) / n
        var sum = evalDouble(ast, mapOf(variable to a)) + evalDouble(ast, mapOf(variable to b))
        for (i in 1 until n) {
            val x = a + i * h
            val weight = if (i % 2 == 0) 2.0 else 4.0
            sum += weight * evalDouble(ast, mapOf(variable to x))
        }
        return sum * h / 3.0
    }

    private fun isZeroNode(node: AstNode): Boolean = node is AstNode.Number && node.value == 0.0
    private fun isOneNode(node: AstNode): Boolean = node is AstNode.Number && node.value == 1.0

    private fun collectVariables(node: AstNode): Set<String> = when (node) {
        is AstNode.Number, is AstNode.Const -> emptySet()
        is AstNode.Var -> setOf(node.name)
        is AstNode.UnaryMinus -> collectVariables(node.operand)
        is AstNode.Factorial -> collectVariables(node.operand)
        is AstNode.Percent -> collectVariables(node.operand)
        is AstNode.Call -> collectVariables(node.arg)
        is AstNode.Binary -> collectVariables(node.left) + collectVariables(node.right)
    }

    private fun astToString(node: AstNode): String = when (node) {
        is AstNode.Number -> node.raw
        is AstNode.Const -> node.name
        is AstNode.Var -> node.name
        is AstNode.UnaryMinus -> "-${wrapIfNeeded(node.operand)}"
        is AstNode.Factorial -> "${wrapIfNeeded(node.operand)}!"
        is AstNode.Percent -> "${wrapIfNeeded(node.operand)}%"
        is AstNode.Call -> "${node.fn}(${astToString(node.arg)})"
        is AstNode.Binary -> {
            val l = astToString(node.left)
            val r = astToString(node.right)
            when (node.op) {
                '+' -> "$l + $r"
                '-' -> "$l - ${if (node.right is AstNode.Binary && node.right.op in charArrayOf('+', '-')) "($r)" else r}"
                '*' -> "${wrapForMul(node.left)}*${wrapForMul(node.right)}"
                '/' -> "${wrapForMul(node.left)} / ${wrapIfNeeded(node.right)}"
                '^' -> "${wrapIfNeeded(node.left)}^${wrapIfNeeded(node.right)}"
                else -> "$l ${node.op} $r"
            }
        }
    }

    private fun astToLatex(node: AstNode): String = when (node) {
        is AstNode.Number -> node.raw
        is AstNode.Const -> if (node.name == "pi") "\\pi" else node.name
        is AstNode.Var -> node.name
        is AstNode.UnaryMinus -> "-${astToLatex(node.operand)}"
        is AstNode.Factorial -> "${astToLatex(node.operand)}!"
        is AstNode.Percent -> "${astToLatex(node.operand)}\\%"
        is AstNode.Call -> if (node.fn == "sqrt") "\\sqrt{${astToLatex(node.arg)}}" else "\\${node.fn}(${astToLatex(node.arg)})"
        is AstNode.Binary -> when (node.op) {
            '/' -> "\\frac{${astToLatex(node.left)}}{${astToLatex(node.right)}}"
            '*' -> "${astToLatex(node.left)} \\cdot ${astToLatex(node.right)}"
            '^' -> "{${astToLatex(node.left)}}^{${astToLatex(node.right)}}"
            else -> "${astToLatex(node.left)} ${node.op} ${astToLatex(node.right)}"
        }
    }

    private fun wrapForMul(n: AstNode): String =
        if (n is AstNode.Binary && n.op in charArrayOf('+', '-')) "(${astToString(n)})" else astToString(n)

    private fun wrapIfNeeded(n: AstNode): String =
        if (n is AstNode.Binary) "(${astToString(n)})" else astToString(n)
}

private const val MAX_POLY_DEGREE = 10
private val KNOWN_FUNCTIONS = setOf(
    "sqrt", "cbrt", "abs", "sin", "cos", "tan",
    "asin", "acos", "atan", "sinh", "cosh", "tanh",
    "ln", "log", "log10", "exp", "floor", "ceil", "round",
)
