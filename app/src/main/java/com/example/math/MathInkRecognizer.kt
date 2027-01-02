package com.example.math

import com.example.ai.HandwritingRecognizer
import com.example.ai.InkPoint
import com.example.ai.InkStrokeData
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Result of recognizing handwritten math strokes on-device.
 */
data class MathRecognitionResult(
    val primaryExpression: String,
    val candidates: List<String>,
    val usedMlKit: Boolean,
    val modelMissing: Boolean,
    val detectedFraction: Boolean = false,
    val detectedSuperscript: Boolean = false,
    val statusNote: String = "",
)

/**
 * Geometric bounding box for a single stroke or grouped math symbol.
 */
data class StrokeBounds(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
) {
    val width: Float get() = (maxX - minX).coerceAtLeast(1f)
    val height: Float get() = (maxY - minY).coerceAtLeast(1f)
    val centerX: Float get() = (minX + maxX) / 2f
    val centerY: Float get() = (minY + maxY) / 2f
}

/**
 * Specialized math handwriting recognizer that layers:
 * 1. Pure-Kotlin spatial layout analysis (fraction bars, superscript exponents, `=`, `+`, `−`, `×`, `/`).
 * 2. On-device ML Kit Digital Ink recognition (only when the model is already downloaded — never
 *    downloads silently or swaps language away from the user's configured tag).
 * 3. Math-specific lexical cleanup & candidate ranking (`O`->`0`, `l`->`1`, `×`->`*`, `²`->`^2`).
 */
object MathInkRecognizer {

    suspend fun recognize(
        strokes: List<InkStrokeData>,
        canvasWidth: Float,
        canvasHeight: Float,
        handwritingRecognizer: HandwritingRecognizer,
        languageTag: String = "id",
    ): MathRecognitionResult {
        if (strokes.isEmpty()) {
            return MathRecognitionResult(
                primaryExpression = "",
                candidates = emptyList(),
                usedMlKit = false,
                modelMissing = false,
            )
        }

        val layout = analyzeLayout(strokes)
        val modelReady = handwritingRecognizer.isModelDownloaded(languageTag)

        if (!modelReady) {
            val geoGuess = recognizeGeometricFallback(strokes)
            val candidates = listOfNotNull(geoGuess.takeIf { it.isNotBlank() }).distinct()
            return MathRecognitionResult(
                primaryExpression = candidates.firstOrNull().orEmpty(),
                candidates = candidates,
                usedMlKit = false,
                modelMissing = true,
                detectedFraction = layout.hasFractionBar,
                detectedSuperscript = layout.hasSuperscript,
                statusNote = "Download '$languageTag' ink pack for full digit/letter recognition, or edit below.",
            )
        }

        val structuredCandidates = mutableListOf<String>()

        // If a clean fraction bar was drawn, recognize numerator & denominator separately!
        if (layout.fractionSplit != null) {
            val split = layout.fractionSplit
            val numRaw = handwritingRecognizer.recognizeIfDownloaded(
                strokes = split.numeratorStrokes,
                canvasWidth = canvasWidth,
                canvasHeight = canvasHeight,
                languageTag = languageTag,
            ).firstOrNull().orEmpty()
            val denRaw = handwritingRecognizer.recognizeIfDownloaded(
                strokes = split.denominatorStrokes,
                canvasWidth = canvasWidth,
                canvasHeight = canvasHeight,
                languageTag = languageTag,
            ).firstOrNull().orEmpty()
            if (numRaw.isNotBlank() && denRaw.isNotBlank()) {
                val nClean = cleanMathCandidate(numRaw)
                val dClean = cleanMathCandidate(denRaw)
                val numWrapped = if (nClean.any { it in "+-" }) "($nClean)" else nClean
                val denWrapped = if (dClean.any { it in "+-*/" }) "($dClean)" else dClean
                val prefix = if (split.leftStrokes.isNotEmpty()) {
                    cleanMathCandidate(
                        handwritingRecognizer.recognizeIfDownloaded(
                            split.leftStrokes, canvasWidth, canvasHeight, languageTag
                        ).firstOrNull().orEmpty()
                    )
                } else ""
                val suffix = if (split.rightStrokes.isNotEmpty()) {
                    cleanMathCandidate(
                        handwritingRecognizer.recognizeIfDownloaded(
                            split.rightStrokes, canvasWidth, canvasHeight, languageTag
                        ).firstOrNull().orEmpty()
                    )
                } else ""
                val assembled = listOf(prefix, "$numWrapped/$denWrapped", suffix)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                structuredCandidates.add(assembled)
            }
        }

        // Standard full-canvas ML Kit recognition + superscript hint cleanup
        val rawMlCandidates = handwritingRecognizer.recognizeIfDownloaded(
            strokes = strokes,
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            languageTag = languageTag,
        )

        val operatorHints = detectOperatorHints(layout.clusters)
        val cleanedList = cleanAndRankCandidates(
            rawCandidates = rawMlCandidates,
            structuredCandidates = structuredCandidates,
            hasSuperscript = layout.hasSuperscript,
            operatorHints = operatorHints,
        )

        val note = when {
            layout.hasFractionBar -> "Fraction layout detected"
            layout.hasSuperscript -> "Exponent layout detected"
            else -> ""
        }

        return MathRecognitionResult(
            primaryExpression = cleanedList.firstOrNull().orEmpty(),
            candidates = cleanedList,
            usedMlKit = true,
            modelMissing = false,
            detectedFraction = layout.hasFractionBar,
            detectedSuperscript = layout.hasSuperscript,
            statusNote = note,
        )
    }

    /**
     * Cleans and ranks candidate hypotheses from on-device ink recognition so messy handwriting
     * variants (e.g. `3x4` vs `3 * 4`, `3t4` vs `3 + 4`, raised exponents) are prioritized for
     * offline evaluation without hiding alternate interpretations.
     */
    fun cleanAndRankCandidates(
        rawCandidates: List<String>,
        structuredCandidates: List<String> = emptyList(),
        hasSuperscript: Boolean = false,
        operatorHints: List<String> = emptyList(),
        maxCandidates: Int = 5,
    ): List<String> = buildList {
        structuredCandidates.forEach { raw ->
            val cleaned = cleanMathCandidate(raw)
            if (cleaned.isNotBlank()) add(cleaned)
        }
        val baseList = mutableListOf<String>()
        rawCandidates.forEach { raw ->
            val cleaned = cleanMathCandidate(raw)
            if (cleaned.isBlank()) return@forEach
            val mulVariant = convertDigitXToMultiply(cleaned)
            val looksPureArithmeticMul = mulVariant != cleaned &&
                '=' !in cleaned &&
                Regex("""[a-wyzA-WYZ]""").find(cleaned.replace(Regex("""\b(sin|cos|tan|asin|acos|atan|sqrt|cbrt|log|ln|exp|abs|pi)\b"""), "")) == null
            if (looksPureArithmeticMul) {
                baseList.add(mulVariant)
                baseList.add(cleaned)
            } else {
                baseList.add(cleaned)
                if (mulVariant != cleaned && mulVariant.isNotBlank()) baseList.add(mulVariant)
            }
            val plusVariant = convertDigitTToPlus(cleaned)
            if (plusVariant != cleaned && plusVariant.isNotBlank()) baseList.add(plusVariant)
        }
        if (hasSuperscript && rawCandidates.isNotEmpty()) {
            val superVariant = applySingleDigitSuperscriptHint(cleanMathCandidate(rawCandidates.first()))
            if (superVariant != null) baseList.add(superVariant)
        }

        // Cross-check stroke geometry: if a diagonal '×' cluster was drawn where ML Kit returned '+',
        // promote the corrected '*' candidate first (fixes e.g. handwritten "2 + 2 × 4" -> "2 + 2 + 4").
        if (operatorHints.contains("*")) {
            val corrected = baseList.mapNotNull { candidate ->
                applyMultiplyCrossCheck(candidate, operatorHints)
            }
            addAll(corrected)
        }
        addAll(baseList)
    }.distinct().take(maxCandidates)

    /**
     * Scans stroke clusters left-to-right and returns recognized binary cross operators (`"+"` or `"*"`)
     * so ML Kit's text output can be cross-checked against actual written stroke angles.
     */
    fun detectOperatorHints(clusters: List<List<InkStrokeData>>): List<String> = buildList {
        clusters.forEach { cluster ->
            val op = classifyOperatorCluster(cluster)
            if (op == "+" || op == "*") {
                add(op)
            }
        }
    }

    /**
     * If [operatorHints] matches the count of `+`/`*` binary operators in [candidate] and contains
     * `*` at a position where [candidate] has `+`, returns the corrected expression string.
     */
    fun applyMultiplyCrossCheck(candidate: String, operatorHints: List<String>): String? {
        if (operatorHints.isEmpty() || '=' in candidate) return null
        val ops = Regex("""(?<=\d|\))\s*([+*])\s*(?=\d|\(|-)""").findAll(candidate).toList()
        if (ops.isEmpty()) return null
        if (ops.size == operatorHints.size) {
            var changed = false
            val sb = StringBuilder(candidate)
            for (i in ops.indices.reversed()) {
                val match = ops[i]
                val hint = operatorHints[i]
                val found = match.groupValues[1]
                if (hint == "*" && found == "+") {
                    val opRange = match.groups[1]!!.range
                    sb.replace(opRange.first, opRange.last + 1, "*")
                    changed = true
                }
            }
            return if (changed) sb.toString().replace(Regex("""\s+"""), " ").trim() else null
        }
        // Single strong '×' hint when candidate has a lone '+'
        if (operatorHints.size == 1 && operatorHints[0] == "*" && ops.size == 1 && ops[0].groupValues[1] == "+") {
            val opRange = ops[0].groups[1]!!.range
            return candidate.replaceRange(opRange, "*").replace(Regex("""\s+"""), " ").trim()
        }
        return null
    }

    /**
     * Strips trailing `=`, `=?`, `= ?`, `?`, or `≈` commonly written at the end of arithmetic formulas.
     * Leaves internal `=` untouched so equations like `2x + 3 = 7` remain equations.
     */
    fun stripTrailingEqualsOrQuestion(raw: String): String =
        raw.trim().replace(Regex("""(?:\s*(?:=|≈)\s*\?*|\s*\?+)\s*$"""), "").trim()

    /**
     * Cleans common handwriting recognition mistakes into predictable math syntax.
     */
    fun cleanMathCandidate(raw: String): String {
        if (raw.isBlank()) return ""
        val trimmed = raw.trim()
            .replace("\n", " ")
            .replace("×", "*")
            .replace("✕", "*")
            .replace("✖", "*")
            .replace("∗", "*")
            .replace("·", "*")
            .replace("⋅", "*")
            .replace("÷", "/")
            .replace("∶", "/")
            .replace("⁄", "/")
            .replace("−", "-")
            .replace("–", "-")
            .replace("—", "-")
            .replace("~", "-")
            .replace("[", "(")
            .replace("{", "(")
            .replace("]", ")")
            .replace("}", ")")
            .replace("≤", "<=")
            .replace("≥", ">=")
            .replace("≠", "!=")
            .replace("³√", "cbrt")
            .replace("∛", "cbrt")
            .replace("√", "sqrt")
            .replace("π", "pi")
            .replace("∫", "int")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace("¹", "^1")
            .replace("⁰", "^0")
            .replace("⁴", "^4")
            .replace("⁵", "^5")
            .replace("⁶", "^6")
            .replace("⁷", "^7")
            .replace("⁸", "^8")
            .replace("⁹", "^9")
            .replace("**", "^")
            .replace("==", "=")
            .replace("++", "+")
            .replace("--", "+")
            .replace("+-", "-")
            .replace("-+", "-")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trimEnd(',', ';', ':')
            .let { stripTrailingEqualsOrQuestion(it) }

        // Skip letter-to-digit swaps inside known function words like sin, cos, sqrt, log, ln, pi.
        val chars = trimmed.toCharArray()
        for (i in chars.indices) {
            if (isPartOfMathWord(trimmed, i)) continue
            val prevIsMath = i > 0 && (chars[i - 1].isDigit() || chars[i - 1] in "+-*/^=(). ")
            val nextIsMath = i < chars.lastIndex && (chars[i + 1].isDigit() || chars[i + 1] in "+-*/^=(). ")
            val hasDigitNeighbor = (i > 0 && chars[i - 1].isDigit()) || (i < chars.lastIndex && chars[i + 1].isDigit())
            val isStandaloneMathChar = (i == 0 || prevIsMath) && (i == chars.lastIndex || nextIsMath)
            chars[i] = when (chars[i]) {
                'O' -> if (hasDigitNeighbor || isStandaloneMathChar) '0' else chars[i]
                'o' -> if (hasDigitNeighbor || (prevIsMath && nextIsMath)) '0' else chars[i]
                'l', 'I', '|' -> if (hasDigitNeighbor || isStandaloneMathChar) '1' else chars[i]
                'S' -> if (hasDigitNeighbor || isStandaloneMathChar) '5' else chars[i]
                's' -> if (hasDigitNeighbor) '5' else chars[i]
                'Z' -> if (hasDigitNeighbor || isStandaloneMathChar) '2' else chars[i]
                'z' -> if (hasDigitNeighbor) '2' else chars[i]
                'B' -> if (hasDigitNeighbor || isStandaloneMathChar) '8' else chars[i]
                'b' -> if (hasDigitNeighbor) '6' else chars[i]
                'g', 'q' -> if (hasDigitNeighbor) '9' else chars[i]
                'X' -> '*'
                else -> chars[i]
            }
        }
        return String(chars)
            .replace(Regex("""\b(sqrt|cbrt)\s+(\d+(?:\.\d+)?)""")) { m -> "${m.groupValues[1]}(${m.groupValues[2]})" }
            .replace(Regex("""\s*([=+\-*/^])\s*""")) { m ->
                val op = m.groupValues[1]
                if (op == "^") "^" else " $op "
            }
            .replace(Regex("""\s+"""), " ")
            .replace("( ", "(")
            .replace(" )", ")")
            .trim()
    }

    /**
     * Converts `3 x 4` or `12x5` to `3 * 4` / `12 * 5` as an alternate multiplication candidate.
     */
    fun convertDigitXToMultiply(expr: String): String =
        expr.replace(Regex("""(\d)\s*x\s*(\d)""")) { m -> "${m.groupValues[1]} * ${m.groupValues[2]}" }

    /**
     * Converts messy handwritten `3 t 4` (where `+` is misread as `t`/`T`) to `3 + 4`.
     */
    fun convertDigitTToPlus(expr: String): String =
        expr.replace(Regex("""(\d)\s*[tT]\s*(\d)""")) { m -> "${m.groupValues[1]} + ${m.groupValues[2]}" }

    private fun isPartOfMathWord(s: String, idx: Int): Boolean {
        val known = listOf("sqrt", "cbrt", "sin", "cos", "tan", "asin", "acos", "atan", "sinh", "cosh", "tanh", "log", "ln", "exp", "abs", "pi", "int", "diff", "factor", "expand", "simplify")
        val lower = s.lowercase()
        for (word in known) {
            var pos = lower.indexOf(word)
            while (pos >= 0) {
                if (idx in pos until pos + word.length) return true
                pos = lower.indexOf(word, pos + 1)
            }
        }
        return false
    }

    private fun applySingleDigitSuperscriptHint(expr: String): String? {
        // E.g. "x2 + 1" -> "x^2 + 1" when spatial layout detected a raised small exponent
        val replaced = expr.replace(Regex("""([a-zA-Z)])(\d)(?![\d])""")) { m ->
            "${m.groupValues[1]}^${m.groupValues[2]}"
        }
        return replaced.takeIf { it != expr }
    }

    // -----------------------------------------------------------------------------------------
    // Spatial Layout Analysis (Pure Kotlin)
    // -----------------------------------------------------------------------------------------

    data class FractionSplit(
        val barStroke: InkStrokeData,
        val leftStrokes: List<InkStrokeData>,
        val numeratorStrokes: List<InkStrokeData>,
        val denominatorStrokes: List<InkStrokeData>,
        val rightStrokes: List<InkStrokeData>,
    )

    data class MathLayoutAnalysis(
        val hasFractionBar: Boolean,
        val hasSuperscript: Boolean,
        val fractionSplit: FractionSplit?,
        val clusters: List<List<InkStrokeData>>,
    )

    fun boundsOf(stroke: InkStrokeData): StrokeBounds {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (p in stroke.points) {
            minX = min(minX, p.x)
            minY = min(minY, p.y)
            maxX = max(maxX, p.x)
            maxY = max(maxY, p.y)
        }
        return StrokeBounds(minX, minY, maxX, maxY)
    }

    fun boundsOfGroup(strokes: List<InkStrokeData>): StrokeBounds {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (s in strokes) {
            val b = boundsOf(s)
            minX = min(minX, b.minX)
            minY = min(minY, b.minY)
            maxX = max(maxX, b.maxX)
            maxY = max(maxY, b.maxY)
        }
        return StrokeBounds(minX, minY, maxX, maxY)
    }

    fun isHorizontalLine(stroke: InkStrokeData): Boolean {
        if (stroke.points.size < 2) return false
        val b = boundsOf(stroke)
        return b.width >= 20f && (b.height / b.width) <= 0.30f
    }

    fun isVerticalLine(stroke: InkStrokeData): Boolean {
        if (stroke.points.size < 2) return false
        val b = boundsOf(stroke)
        return b.height >= 16f && (b.width / b.height) <= 0.35f
    }

    fun analyzeLayout(strokes: List<InkStrokeData>): MathLayoutAnalysis {
        if (strokes.isEmpty()) {
            return MathLayoutAnalysis(false, false, null, emptyList())
        }
        val fractionSplit = detectFractionBar(strokes)
        val clusters = clusterStrokesLeftToRight(strokes)
        val hasSuperscript = detectSuperscript(clusters)
        return MathLayoutAnalysis(
            hasFractionBar = fractionSplit != null,
            hasSuperscript = hasSuperscript,
            fractionSplit = fractionSplit,
            clusters = clusters,
        )
    }

    private fun detectFractionBar(strokes: List<InkStrokeData>): FractionSplit? {
        if (strokes.size < 3) return null
        val allBounds = boundsOfGroup(strokes)
        var bestBar: InkStrokeData? = null
        var bestScore = 0f

        for (candidate in strokes) {
            if (!isHorizontalLine(candidate)) continue
            val bb = boundsOf(candidate)
            // Must be wide enough relative to overall expression height to be a fraction bar (not a minus or '=').
            if (bb.width < max(36f, allBounds.height * 0.45f)) continue

            val above = mutableListOf<InkStrokeData>()
            val below = mutableListOf<InkStrokeData>()
            for (other in strokes) {
                if (other === candidate) continue
                val ob = boundsOf(other)
                val horizOverlap = ob.centerX in (bb.minX - bb.width * 0.1f)..(bb.maxX + bb.width * 0.1f)
                if (!horizOverlap) continue
                if (ob.maxY < bb.centerY + 4f) above.add(other)
                else if (ob.minY > bb.centerY - 4f) below.add(other)
            }
            // Reject '=' sign: two bare horizontal strokes with nothing taller above/below.
            if (above.isEmpty() || below.isEmpty()) continue
            val aboveFlatOnly = above.size == 1 && isHorizontalLine(above.first())
            val belowFlatOnly = below.size == 1 && isHorizontalLine(below.first())
            if (aboveFlatOnly && belowFlatOnly) continue
            if (aboveFlatOnly && below.isEmpty()) continue

            val aboveBounds = boundsOfGroup(above)
            val belowBounds = boundsOfGroup(below)
            // A true fraction bar sits clearly between a numerator and denominator with meaningful total height.
            val verticalSpan = belowBounds.maxY - aboveBounds.minY
            if (above.size == 1 && isHorizontalLine(above.first()) && belowBounds.height < 22f) continue
            if (verticalSpan < 34f) continue

            val score = bb.width * (above.size + below.size)
            if (score > bestScore) {
                bestScore = score
                bestBar = candidate
            }
        }

        val bar = bestBar ?: return null
        val bb = boundsOf(bar)
        val left = mutableListOf<InkStrokeData>()
        val right = mutableListOf<InkStrokeData>()
        val num = mutableListOf<InkStrokeData>()
        val den = mutableListOf<InkStrokeData>()

        for (s in strokes) {
            if (s === bar) continue
            val sb = boundsOf(s)
            when {
                sb.maxX < bb.minX - 6f -> left.add(s)
                sb.minX > bb.maxX + 6f -> right.add(s)
                sb.centerY < bb.centerY -> num.add(s)
                else -> den.add(s)
            }
        }
        if (num.isEmpty() || den.isEmpty()) return null
        return FractionSplit(bar, left, num, den, right)
    }

    private fun clusterStrokesLeftToRight(strokes: List<InkStrokeData>): List<List<InkStrokeData>> {
        val sorted = strokes.sortedBy { boundsOf(it).minX }
        val clusters = mutableListOf<MutableList<InkStrokeData>>()
        for (s in sorted) {
            val sb = boundsOf(s)
            val match = clusters.lastOrNull { group ->
                val gb = boundsOfGroup(group)
                val overlap = min(gb.maxX, sb.maxX) - max(gb.minX, sb.minX)
                val gap = sb.minX - gb.maxX
                overlap > -4f || gap < 6f
            }
            if (match != null) {
                match.add(s)
            } else {
                clusters.add(mutableListOf(s))
            }
        }
        return clusters
    }

    private fun detectSuperscript(clusters: List<List<InkStrokeData>>): Boolean {
        if (clusters.size < 2) return false
        for (i in 1 until clusters.size) {
            val prev = boundsOfGroup(clusters[i - 1])
            val cur = boundsOfGroup(clusters[i])
            if (prev.height < 26f) continue
            val isSmaller = cur.height < prev.height * 0.72f
            val isRaised = cur.centerY < prev.minY + prev.height * 0.44f
            if (isSmaller && isRaised) return true
        }
        return false
    }

    /**
     * Lightweight offline geometric fallback for basic operators & structure when no ML Kit
     * Digital Ink model has been downloaded yet. Never pretends to read ambiguous digits.
     */
    fun recognizeGeometricFallback(strokes: List<InkStrokeData>): String {
        val clusters = clusterStrokesLeftToRight(strokes)
        if (clusters.isEmpty()) return ""
        val tokens = clusters.mapNotNull { classifyOperatorCluster(it) }
        return if (tokens.size == clusters.size) {
            tokens.joinToString(" ")
        } else {
            ""
        }
    }

    internal fun classifyOperatorCluster(cluster: List<InkStrokeData>): String? {
        if (cluster.size == 1) {
            val s = cluster.first()
            val b = boundsOf(s)
            if (isHorizontalLine(s)) return "-"
            if (isDiagonalSlash(s)) return "/"
            if (b.width <= 12f && b.height <= 12f && s.points.size <= 4) return "."
            return null
        }
        if (cluster.size == 2) {
            val a = cluster[0]
            val b = cluster[1]
            val ba = boundsOf(a)
            val bb = boundsOf(b)
            // '=': two stacked horizontal lines
            if (isHorizontalLine(a) && isHorizontalLine(b)) {
                val overlapX = min(ba.maxX, bb.maxX) - max(ba.minX, bb.minX)
                val sepY = abs(ba.centerY - bb.centerY)
                if (overlapX > 0f && sepY >= 6f) return "="
            }
            // '+': one horizontal intersecting one vertical
            val oneHOneV = (isHorizontalLine(a) && isVerticalLine(b)) || (isVerticalLine(a) && isHorizontalLine(b))
            if (oneHOneV && boxesOverlap(ba, bb)) return "+"
            // '×': two opposite diagonals intersecting
            if (isDiagonal(a) && isDiagonal(b) && boxesOverlap(ba, bb)) {
                val s1 = strokeSlopeSign(a)
                val s2 = strokeSlopeSign(b)
                if (s1 != 0 && s2 != 0 && s1 != s2) return "*"
            }
        }
        return null
    }

    private fun isDiagonalSlash(s: InkStrokeData): Boolean {
        if (s.points.size < 2) return false
        val first = s.points.first()
        val last = s.points.last()
        val dx = last.x - first.x
        val dy = last.y - first.y
        val b = boundsOf(s)
        return b.height > 20f && b.width > 8f && (dx * dy < 0f)
    }

    private fun isDiagonal(s: InkStrokeData): Boolean {
        if (s.points.size < 2) return false
        val f = s.points.first()
        val l = s.points.last()
        val dx = abs(l.x - f.x)
        val dy = abs(l.y - f.y)
        if (dx < 8f || dy < 8f) return false
        val angleDeg = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble()))
        // Handwritten '×' strokes typically slant 18°–72°; orthogonal '+' strokes sit near 0°/90°.
        return angleDeg in 18.0..72.0
    }

    private fun strokeSlopeSign(s: InkStrokeData): Int {
        val f = s.points.first()
        val l = s.points.last()
        val p = (l.x - f.x) * (l.y - f.y)
        return when {
            p > 0f -> 1
            p < 0f -> -1
            else -> 0
        }
    }

    private fun boxesOverlap(a: StrokeBounds, b: StrokeBounds): Boolean =
        a.minX <= b.maxX + 6f && a.maxX + 6f >= b.minX &&
            a.minY <= b.maxY + 6f && a.maxY + 6f >= b.minY
}
