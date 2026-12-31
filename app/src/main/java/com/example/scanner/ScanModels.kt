package com.example.scanner

import android.graphics.PointF
import java.util.UUID

enum class ScanMode(val label: String, val shortLabel: String) {
    OCR("OCR Text", "OCR"),
    HANDWRITING("Handwriting", "Ink OCR"),
    BARCODE("QR / Barcode", "QR / Bar"),
    PDF("Scan to PDF", "PDF"),
    IMAGE("Save Image", "Image"),
}

enum class ScanFilter(val label: String) {
    ORIGINAL("Original"),
    ENHANCED("Enhanced"),
    BLACK_AND_WHITE("B&W Doc"),
    GRAYSCALE("Gray"),
}

/**
 * Normalized quad coordinates in [0f..1f] relative to the upright preview/image frame.
 */
data class ScanQuad(
    val topLeft: PointF = PointF(0.08f, 0.08f),
    val topRight: PointF = PointF(0.92f, 0.08f),
    val bottomRight: PointF = PointF(0.92f, 0.92f),
    val bottomLeft: PointF = PointF(0.08f, 0.92f),
) {
    fun center(): PointF = PointF(
        (topLeft.x + topRight.x + bottomRight.x + bottomLeft.x) / 4f,
        (topLeft.y + topRight.y + bottomRight.y + bottomLeft.y) / 4f,
    )

    fun isFullFrame(): Boolean {
        return topLeft.x <= 0.09f && topLeft.y <= 0.09f &&
            topRight.x >= 0.91f && topRight.y <= 0.09f &&
            bottomRight.x >= 0.91f && bottomRight.y >= 0.91f &&
            bottomLeft.x <= 0.09f && bottomLeft.y >= 0.91f
    }

    fun areaFraction(): Float {
        // Shoelace formula
        val pts = listOf(topLeft, topRight, bottomRight, bottomLeft)
        var sum = 0f
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            sum += a.x * b.y - b.x * a.y
        }
        return kotlin.math.abs(sum) * 0.5f
    }

    fun distanceTo(other: ScanQuad): Float {
        fun d(a: PointF, b: PointF) = kotlin.math.hypot(a.x - b.x, a.y - b.y)
        return (d(topLeft, other.topLeft) +
            d(topRight, other.topRight) +
            d(bottomRight, other.bottomRight) +
            d(bottomLeft, other.bottomLeft)) / 4f
    }

    fun lerp(target: ScanQuad, alpha: Float): ScanQuad {
        fun l(a: PointF, b: PointF) = PointF(a.x + (b.x - a.x) * alpha, a.y + (b.y - a.y) * alpha)
        return ScanQuad(
            topLeft = l(topLeft, target.topLeft),
            topRight = l(topRight, target.topRight),
            bottomRight = l(bottomRight, target.bottomRight),
            bottomLeft = l(bottomLeft, target.bottomLeft),
        )
    }

    fun coerceInside(): ScanQuad {
        fun c(p: PointF) = PointF(p.x.coerceIn(0.02f, 0.98f), p.y.coerceIn(0.02f, 0.98f))
        return ScanQuad(c(topLeft), c(topRight), c(bottomRight), c(bottomLeft))
    }

    companion object {
        val DEFAULT = ScanQuad(
            PointF(0.08f, 0.08f),
            PointF(0.92f, 0.08f),
            PointF(0.92f, 0.92f),
            PointF(0.08f, 0.92f),
        )
    }
}

data class ScannedPage(
    val id: String = UUID.randomUUID().toString(),
    val rawPath: String,
    val processedPath: String,
    val quad: ScanQuad = ScanQuad.DEFAULT,
    val rotationDegrees: Int = 0,
    val filter: ScanFilter = ScanFilter.ENHANCED,
    val recognizedText: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

data class DetectedBarcode(
    val rawValue: String,
    val displayValue: String,
    val formatLabel: String,
    val typeLabel: String,
)

data class FrameQualityMetrics(
    val detectedQuad: ScanQuad? = null,
    val sharpnessScore: Float = 0f,
    val stabilityScore: Float = 0f,
    val isEdgeLocked: Boolean = false,
    val isFocusOptimized: Boolean = false,
    val statusHint: String = "Align document in frame",
) {
    val isReadyForAutoCapture: Boolean
        get() = isEdgeLocked && isFocusOptimized
}
