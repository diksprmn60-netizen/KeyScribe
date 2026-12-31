package com.example.scanner

import android.graphics.PointF
import androidx.camera.core.ImageProxy
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin lightweight edge/quad detector + Laplacian focus-sharpness scorer
 * running directly on the CameraX Y-luminance plane (zero OpenCV binary bloat).
 */
class DocumentEdgeAndFocusAnalyzer {

    private var smoothedQuad: ScanQuad? = null
    private var previousRawQuad: ScanQuad? = null
    private var lastEdgeConfidence = 0f

    fun analyze(image: ImageProxy): FrameQualityMetrics {
        val plane = image.planes.firstOrNull() ?: return FrameQualityMetrics()
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val srcW = image.width
        val srcH = image.height
        val rotation = image.imageInfo.rotationDegrees

        if (srcW < 40 || srcH < 40) return FrameQualityMetrics()

        // Downsample to a fast working grid (~120px long edge) in upright orientation
        val targetLong = 120
        val uprightW = if (rotation == 90 || rotation == 270) srcH else srcW
        val uprightH = if (rotation == 90 || rotation == 270) srcW else srcH
        val scale = targetLong.toFloat() / max(uprightW, uprightH).toFloat()
        val gridW = (uprightW * scale).toInt().coerceIn(48, 128)
        val gridH = (uprightH * scale).toInt().coerceIn(48, 128)

        val luma = IntArray(gridW * gridH)
        for (gy in 0 until gridH) {
            val ny = gy.toFloat() / (gridH - 1).coerceAtLeast(1)
            for (gx in 0 until gridW) {
                val nx = gx.toFloat() / (gridW - 1).coerceAtLeast(1)
                val (sx, sy) = mapUprightToSensor(nx, ny, srcW, srcH, rotation)
                val idx = sy * rowStride + sx * pixelStride
                luma[gy * gridW + gx] = if (idx in 0 until buffer.limit()) {
                    buffer.get(idx).toInt() and 0xFF
                } else {
                    0
                }
            }
        }

        // Compute horizontal & vertical Sobel gradient magnitude map
        val edgeMag = IntArray(gridW * gridH)
        var gradSum = 0L
        var gradCount = 0
        for (y in 1 until gridH - 1) {
            val row = y * gridW
            for (x in 1 until gridW - 1) {
                val tl = luma[row - gridW + x - 1]
                val tc = luma[row - gridW + x]
                val tr = luma[row - gridW + x + 1]
                val ml = luma[row + x - 1]
                val mr = luma[row + x + 1]
                val bl = luma[row + gridW + x - 1]
                val bc = luma[row + gridW + x]
                val br = luma[row + gridW + x + 1]

                val gx = -tl + tr - 2 * ml + 2 * mr - bl + br
                val gy = -tl - 2 * tc - tr + bl + 2 * bc + br
                val mag = abs(gx) + abs(gy)
                edgeMag[row + x] = mag
                gradSum += mag
                gradCount++
            }
        }

        val meanGrad = if (gradCount > 0) gradSum.toFloat() / gradCount else 0f
        val threshold = (meanGrad * 2.25f).coerceIn(55f, 220f).toInt()

        val rawQuad = estimateQuadFromEdges(edgeMag, gridW, gridH, threshold)

        // Focus sharpness score via Laplacian variance inside the central/detected area
        val focusQuad = rawQuad ?: ScanQuad.DEFAULT
        val sharpness = computeLaplacianVariance(luma, gridW, gridH, focusQuad)

        val smoothed: ScanQuad?
        val stability: Float
        val edgeLocked: Boolean

        if (rawQuad != null && rawQuad.areaFraction() in 0.14f..0.94f) {
            val prev = previousRawQuad
            val delta = if (prev != null) rawQuad.distanceTo(prev) else 0.15f
            previousRawQuad = rawQuad
            stability = (1f - (delta / 0.08f)).coerceIn(0f, 1f)
            smoothed = smoothedQuad?.lerp(rawQuad, 0.34f) ?: rawQuad
            smoothedQuad = smoothed
            lastEdgeConfidence = (lastEdgeConfidence * 0.6f + 0.4f).coerceIn(0f, 1f)
            edgeLocked = stability >= 0.62f && lastEdgeConfidence >= 0.55f
        } else {
            lastEdgeConfidence = (lastEdgeConfidence * 0.7f).coerceIn(0f, 1f)
            smoothed = if (lastEdgeConfidence > 0.25f) smoothedQuad else null
            if (smoothed == null) smoothedQuad = null
            previousRawQuad = null
            stability = 0f
            edgeLocked = false
        }

        val normalizedSharpness = (sharpness / 520f).coerceIn(0f, 1f)
        val isFocusOptimized = sharpness >= 180f

        val hint = when {
            rawQuad == null -> "Align document edges inside frame"
            rawQuad.areaFraction() < 0.14f -> "Move closer to the document"
            !isFocusOptimized -> "Focusing… hold steady"
            !edgeLocked -> "Hold steady — locking edges"
            else -> "Locked & focused — capturing…"
        }

        return FrameQualityMetrics(
            detectedQuad = smoothed,
            sharpnessScore = normalizedSharpness,
            stabilityScore = stability,
            isEdgeLocked = edgeLocked,
            isFocusOptimized = isFocusOptimized,
            statusHint = hint,
        )
    }

    fun reset() {
        smoothedQuad = null
        previousRawQuad = null
        lastEdgeConfidence = 0f
    }

    private fun estimateQuadFromEdges(
        edgeMag: IntArray,
        w: Int,
        h: Int,
        threshold: Int,
    ): ScanQuad? {
        val marginX = max(2, (w * 0.03f).toInt())
        val marginY = max(2, (h * 0.03f).toInt())

        // Use strong edge band projections from each border inward, then fit corners in 4 quadrants
        val rowScores = IntArray(h)
        val colScores = IntArray(w)
        var strongCount = 0

        for (y in marginY until h - marginY) {
            val row = y * w
            for (x in marginX until w - marginX) {
                if (edgeMag[row + x] >= threshold) {
                    rowScores[y]++
                    colScores[x]++
                    strongCount++
                }
            }
        }

        if (strongCount < (w * h) * 0.015f) return null

        val minRowHits = max(4, (w * 0.14f).toInt())
        val minColHits = max(4, (h * 0.14f).toInt())

        val topY = (marginY until h / 2).firstOrNull { rowScores[it] >= minRowHits } ?: return null
        val bottomY = (h - marginY - 1 downTo h / 2).firstOrNull { rowScores[it] >= minRowHits } ?: return null
        val leftX = (marginX until w / 2).firstOrNull { colScores[it] >= minColHits } ?: return null
        val rightX = (w - marginX - 1 downTo w / 2).firstOrNull { colScores[it] >= minColHits } ?: return null

        val boxW = rightX - leftX
        val boxH = bottomY - topY
        if (boxW < w * 0.30f || boxH < h * 0.25f) return null

        // Refine each corner to the strongest outer edge point in its quadrant corner zone
        val tl = refineCorner(edgeMag, w, h, threshold, leftX, topY, leftX + boxW / 3, topY + boxH / 3, 0f, 0f)
        val tr = refineCorner(edgeMag, w, h, threshold, rightX - boxW / 3, topY, rightX, topY + boxH / 3, w.toFloat(), 0f)
        val br = refineCorner(edgeMag, w, h, threshold, rightX - boxW / 3, bottomY - boxH / 3, rightX, bottomY, w.toFloat(), h.toFloat())
        val bl = refineCorner(edgeMag, w, h, threshold, leftX, bottomY - boxH / 3, leftX + boxW / 3, bottomY, 0f, h.toFloat())

        return ScanQuad(
            topLeft = PointF(tl.x / (w - 1f), tl.y / (h - 1f)),
            topRight = PointF(tr.x / (w - 1f), tr.y / (h - 1f)),
            bottomRight = PointF(br.x / (w - 1f), br.y / (h - 1f)),
            bottomLeft = PointF(bl.x / (w - 1f), bl.y / (h - 1f)),
        ).coerceInside()
    }

    private fun refineCorner(
        edgeMag: IntArray,
        w: Int,
        h: Int,
        threshold: Int,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        anchorX: Float,
        anchorY: Float,
    ): PointF {
        var bestDist = Float.MAX_VALUE
        var bestX = ((x0 + x1) * 0.5f).coerceIn(1f, w - 2f)
        var bestY = ((y0 + y1) * 0.5f).coerceIn(1f, h - 2f)
        val safeX0 = x0.coerceIn(1, w - 2)
        val safeX1 = x1.coerceIn(safeX0, w - 2)
        val safeY0 = y0.coerceIn(1, h - 2)
        val safeY1 = y1.coerceIn(safeY0, h - 2)

        for (y in safeY0..safeY1) {
            val row = y * w
            for (x in safeX0..safeX1) {
                if (edgeMag[row + x] >= threshold) {
                    val dx = x - anchorX
                    val dy = y - anchorY
                    val d2 = dx * dx + dy * dy
                    if (d2 < bestDist) {
                        bestDist = d2
                        bestX = x.toFloat()
                        bestY = y.toFloat()
                    }
                }
            }
        }
        return PointF(bestX, bestY)
    }

    private fun computeLaplacianVariance(
        luma: IntArray,
        w: Int,
        h: Int,
        quad: ScanQuad,
    ): Float {
        val minX = (min(quad.topLeft.x, quad.bottomLeft.x) * (w - 1)).toInt().coerceIn(2, w - 3)
        val maxX = (max(quad.topRight.x, quad.bottomRight.x) * (w - 1)).toInt().coerceIn(minX + 1, w - 2)
        val minY = (min(quad.topLeft.y, quad.topRight.y) * (h - 1)).toInt().coerceIn(2, h - 3)
        val maxY = (max(quad.bottomLeft.y, quad.bottomRight.y) * (h - 1)).toInt().coerceIn(minY + 1, h - 2)

        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        for (y in minY..maxY) {
            val row = y * w
            for (x in minX..maxX) {
                val lap = 4 * luma[row + x] -
                    luma[row + x - 1] -
                    luma[row + x + 1] -
                    luma[row - w + x] -
                    luma[row + w + x]
                val v = lap.toDouble()
                sum += v
                sumSq += v * v
                count++
            }
        }
        if (count == 0) return 0f
        val mean = sum / count
        return (sumSq / count - mean * mean).coerceAtLeast(0.0).toFloat()
    }

    private fun mapUprightToSensor(
        nx: Float,
        ny: Float,
        srcW: Int,
        srcH: Int,
        rotation: Int,
    ): Pair<Int, Int> {
        val (rx, ry) = when (rotation) {
            90 -> ny to (1f - nx)
            180 -> (1f - nx) to (1f - ny)
            270 -> (1f - ny) to nx
            else -> nx to ny
        }
        val sx = (rx * (srcW - 1)).toInt().coerceIn(0, srcW - 1)
        val sy = (ry * (srcH - 1)).toInt().coerceIn(0, srcH - 1)
        return sx to sy
    }
}
