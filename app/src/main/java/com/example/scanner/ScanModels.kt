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
    BALANCED_COLOR("Balanced"),
    ENHANCED("Shadow-Free"),
    BLACK_AND_WHITE("B&W Crisp"),
    GRAYSCALE("Gray"),
}

/**
 * Normalized [0f..1f] OCR text line bounding box for Searchable PDF invisible text layers
 * and redaction-safe text filtering.
 */
data class OcrLineBox(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

data class NormPoint(
    val x: Float,
    val y: Float,
)

/**
 * Soft brush stroke used by the Magic Eraser to remove fingers, stains, or creases.
 * Coordinates are normalized [0f..1f] relative to the upright processed page.
 */
data class MagicEraserStroke(
    val points: List<NormPoint>,
    val brushRadiusFrac: Float = 0.032f,
)

enum class MarkupTool(val label: String) {
    PEN("Pen"),
    HIGHLIGHTER("Highlight"),
    REDACT("Redact"),
    SIGNATURE("Sign"),
}

data class MarkupStroke(
    val points: List<NormPoint>,
    val colorArgb: Long,
    val widthFrac: Float,
    val isHighlighter: Boolean = false,
)

/**
 * Opaque blackout rectangle permanently flattened onto pixels AND used to strip
 * intersecting OCR lines from PDF/DOCX/TXT exports.
 */
data class RedactionRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    fun normalized(): RedactionRect = RedactionRect(
        left = minOf(left, right).coerceIn(0f, 1f),
        top = minOf(top, bottom).coerceIn(0f, 1f),
        right = maxOf(left, right).coerceIn(0f, 1f),
        bottom = maxOf(top, bottom).coerceIn(0f, 1f),
    )

    fun intersects(other: OcrLineBox): Boolean {
        val r = normalized()
        return r.left < other.right && r.right > other.left &&
            r.top < other.bottom && r.bottom > other.top
    }
}

data class SavedSignature(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "Signature",
    val strokes: List<List<NormPoint>>,
    val colorArgb: Long = 0xFF0F172A,
    val createdAt: Long = System.currentTimeMillis(),
)

data class PlacedSignature(
    val id: String = UUID.randomUUID().toString(),
    val signatureId: String,
    val centerX: Float = 0.72f,
    val centerY: Float = 0.82f,
    val widthFrac: Float = 0.30f,
    val rotationDeg: Float = 0f,
)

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
    val dewarpEnabled: Boolean = false,
    val dewarpStrength: Float = 0.5f,
    val eraserStrokes: List<MagicEraserStroke> = emptyList(),
    val markupStrokes: List<MarkupStroke> = emptyList(),
    val redactions: List<RedactionRect> = emptyList(),
    val placedSignatures: List<PlacedSignature> = emptyList(),
    val recognizedText: String = "",
    val ocrLines: List<OcrLineBox> = emptyList(),
    val ocrScriptUsed: String = "LATIN",
    val layoutAnalysis: PageLayoutAnalysis? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val hasMarkupsOrRedactions: Boolean
        get() = markupStrokes.isNotEmpty() || redactions.isNotEmpty() || placedSignatures.isNotEmpty()
}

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
