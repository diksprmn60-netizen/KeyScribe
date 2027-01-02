package com.example.math

import com.example.ai.InkStrokeData
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Result of analyzing a completed ink stroke for a scribble-to-erase gesture.
 */
data class ScribbleEraseResult(
    val isScribble: Boolean,
    val hitIndices: List<Int> = emptyList(),
)

/**
 * Pure-Kotlin detector for natural scribble-to-erase gestures on the handwriting math canvas.
 *
 * A stroke qualifies as a scribble-to-erase ONLY when:
 * 1. It overlaps at least one existing stroke's bounding box.
 * 2. It contains >= 3 sharp direction reversals along its dominant axis (ignoring micro-jitter).
 * 3. Its total path length is >= 2.25× its dominant bounding span, preventing normal digits/symbols
 *    (like `2`, `3`, `5`, `8`, `+`, or `×`) from accidentally triggering deletion.
 */
object ScribbleEraseDetector {

    private const val MIN_POINTS = 8
    private const val MIN_SEGMENT_PX = 10f
    private const val MIN_REVERSALS = 3
    private const val MIN_LENGTH_PX = 110f
    private const val MIN_DENSITY_RATIO = 2.25f
    private const val HIT_PADDING_PX = 10f

    fun detect(
        candidateStroke: InkStrokeData,
        existingStrokes: List<InkStrokeData>,
    ): ScribbleEraseResult {
        if (existingStrokes.isEmpty() || candidateStroke.points.size < MIN_POINTS) {
            return ScribbleEraseResult(isScribble = false)
        }

        val pts = candidateStroke.points
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var totalLen = 0f

        for (i in pts.indices) {
            val p = pts[i]
            minX = min(minX, p.x)
            minY = min(minY, p.y)
            maxX = max(maxX, p.x)
            maxY = max(maxY, p.y)
            if (i > 0) {
                totalLen += hypot(p.x - pts[i - 1].x, p.y - pts[i - 1].y)
            }
        }

        val width = (maxX - minX).coerceAtLeast(1f)
        val height = (maxY - minY).coerceAtLeast(1f)
        val dominantSpan = max(width, height)

        if (dominantSpan < 36f || totalLen < max(MIN_LENGTH_PX, dominantSpan * MIN_DENSITY_RATIO)) {
            return ScribbleEraseResult(isScribble = false)
        }

        val xReversals = countAxisReversals(pts.map { it.x })
        val yReversals = countAxisReversals(pts.map { it.y })
        val maxReversals = max(xReversals, yReversals)
        if (maxReversals < MIN_REVERSALS) {
            return ScribbleEraseResult(isScribble = false)
        }

        val candidateBox = StrokeBounds(minX, minY, maxX, maxY)
        val hitIndices = buildList {
            existingStrokes.forEachIndexed { idx, stroke ->
                if (stroke.points.isEmpty()) return@forEachIndexed
                val sb = MathInkRecognizer.boundsOf(stroke)
                if (boxesIntersect(candidateBox, sb, HIT_PADDING_PX)) {
                    add(idx)
                }
            }
        }

        return if (hitIndices.isNotEmpty()) {
            ScribbleEraseResult(isScribble = true, hitIndices = hitIndices)
        } else {
            ScribbleEraseResult(isScribble = false)
        }
    }

    private fun countAxisReversals(values: List<Float>): Int {
        var lastDir = 0
        var anchor = values.first()
        var reversals = 0
        for (i in 1 until values.size) {
            val delta = values[i] - anchor
            if (abs(delta) < MIN_SEGMENT_PX) continue
            val dir = if (delta > 0f) 1 else -1
            if (lastDir != 0 && dir != lastDir) {
                reversals++
            }
            lastDir = dir
            anchor = values[i]
        }
        return reversals
    }

    private fun boxesIntersect(a: StrokeBounds, b: StrokeBounds, pad: Float): Boolean =
        a.minX <= b.maxX + pad && a.maxX + pad >= b.minX &&
            a.minY <= b.maxY + pad && a.maxY + pad >= b.minY
}
