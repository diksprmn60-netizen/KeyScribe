package com.example.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import kotlin.math.max
import kotlin.math.min

@Immutable
data class InkPoint(
    val x: Float,
    val y: Float,
    val timestampMs: Long,
    val isStylus: Boolean = false,
)

@Immutable
data class InkStrokeData(
    val points: List<InkPoint>,
)

/**
 * Renders captured strokes onto a crisp white background with thick dark ink so
 * multimodal Gemini vision reads even messy handwritten math equations clearly.
 */
fun renderStrokesToBitmap(
    strokes: List<InkStrokeData>,
    targetWidth: Int = 1024,
    targetHeight: Int = 512,
    paddingPx: Float = 56f,
): Bitmap? {
    val allPoints = strokes.flatMap { it.points }
    if (allPoints.isEmpty()) return null

    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY

    for (p in allPoints) {
        minX = min(minX, p.x)
        minY = min(minY, p.y)
        maxX = max(maxX, p.x)
        maxY = max(maxY, p.y)
    }

    val contentW = (maxX - minX).coerceAtLeast(24f)
    val contentH = (maxY - minY).coerceAtLeast(24f)
    val availW = (targetWidth - paddingPx * 2).coerceAtLeast(64f)
    val availH = (targetHeight - paddingPx * 2).coerceAtLeast(64f)
    val scale = min(availW / contentW, availH / contentH)

    val offsetX = (targetWidth - contentW * scale) / 2f - minX * scale
    val offsetY = (targetHeight - contentH * scale) / 2f - minY * scale

    val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = (10f * scale.coerceIn(0.6f, 1.8f)).coerceIn(6f, 18f)
    }

    for (stroke in strokes) {
        if (stroke.points.isEmpty()) continue
        if (stroke.points.size == 1) {
            val pt = stroke.points.first()
            canvas.drawCircle(
                pt.x * scale + offsetX,
                pt.y * scale + offsetY,
                paint.strokeWidth * 0.55f,
                paint.apply { style = Paint.Style.FILL },
            )
            paint.style = Paint.Style.STROKE
            continue
        }
        val path = Path()
        val first = stroke.points.first()
        path.moveTo(first.x * scale + offsetX, first.y * scale + offsetY)
        for (i in 1 until stroke.points.size) {
            val prev = stroke.points[i - 1]
            val curr = stroke.points[i]
            val midX = ((prev.x + curr.x) / 2f) * scale + offsetX
            val midY = ((prev.y + curr.y) / 2f) * scale + offsetY
            path.quadTo(
                prev.x * scale + offsetX,
                prev.y * scale + offsetY,
                midX,
                midY,
            )
        }
        val last = stroke.points.last()
        path.lineTo(last.x * scale + offsetX, last.y * scale + offsetY)
        canvas.drawPath(path, paint)
    }
    return bitmap
}

fun buildPreviewPath(points: List<InkPoint>): androidx.compose.ui.graphics.Path {
    val path = androidx.compose.ui.graphics.Path()
    if (points.isEmpty()) return path
    path.moveTo(points.first().x, points.first().y)
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val mid = Offset((prev.x + curr.x) / 2f, (prev.y + curr.y) / 2f)
        path.quadraticTo(prev.x, prev.y, mid.x, mid.y)
    }
    val last = points.last()
    path.lineTo(last.x, last.y)
    return path
}
