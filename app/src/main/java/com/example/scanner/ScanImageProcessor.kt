package com.example.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.ExifInterface
import android.util.Log
import com.example.ai.decodeSampledBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TAG = "ScanImageProcessor"

/**
 * Offline document image pipeline:
 * - EXIF orientation correction
 * - 4-corner perspective warp (setPolyToPoly)
 * - Curved book-page mesh de-warp (drawBitmapMesh)
 * - Shadow removal & illumination leveling (downsampled background division)
 * - Balanced Color, Shadow-Free Crisp, B&W Crisp & Grayscale filters
 * - Magic Eraser local paper-tone fill brush
 * - Permanent baking of pen, highlighter, opaque redactions, and signature stamps
 */
object ScanImageProcessor {

    fun scansDir(context: Context): File =
        File(context.filesDir, "scans").apply { if (!exists()) mkdirs() }

    suspend fun processPageToFile(
        context: Context,
        rawFile: File,
        quad: ScanQuad,
        rotationDegrees: Int,
        filter: ScanFilter,
        outputName: String,
        dewarpEnabled: Boolean = false,
        dewarpStrength: Float = 0.5f,
        eraserStrokes: List<MagicEraserStroke> = emptyList(),
        markupStrokes: List<MarkupStroke> = emptyList(),
        redactions: List<RedactionRect> = emptyList(),
        placedSignatures: List<PlacedSignature> = emptyList(),
        savedSignatures: List<SavedSignature> = emptyList(),
    ): File? = withContext(Dispatchers.IO) {
        val rawBitmap = decodeWithExifOrientation(rawFile.absolutePath, maxSide = 1920) ?: return@withContext null
        var warped: Bitmap? = null
        var dewarped: Bitmap? = null
        var rotated: Bitmap? = null
        var filtered: Bitmap? = null
        var erased: Bitmap? = null
        var marked: Bitmap? = null
        try {
            warped = if (!quad.isFullFrame()) perspectiveCrop(rawBitmap, quad) else rawBitmap
            dewarped = if (dewarpEnabled && dewarpStrength > 0.05f) {
                applyBookDewarp(warped, dewarpStrength)
            } else {
                warped
            }
            rotated = if (rotationDegrees % 360 != 0) {
                val m = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                Bitmap.createBitmap(dewarped, 0, 0, dewarped.width, dewarped.height, m, true)
            } else {
                dewarped
            }
            filtered = applyFilter(rotated, filter)
            erased = if (eraserStrokes.isNotEmpty()) applyMagicEraser(filtered, eraserStrokes) else filtered
            marked = if (markupStrokes.isNotEmpty() || redactions.isNotEmpty() || placedSignatures.isNotEmpty()) {
                bakeMarkupsAndSignatures(erased, markupStrokes, redactions, placedSignatures, savedSignatures)
            } else {
                erased
            }

            val outFile = File(scansDir(context), outputName)
            FileOutputStream(outFile).use { fos ->
                marked.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
            outFile
        } catch (e: Exception) {
            Log.e(TAG, "Failed processing page image", e)
            null
        } finally {
            val distinct = linkedSetOf<Bitmap>()
            listOfNotNull(marked, erased, filtered, rotated, dewarped, warped, rawBitmap).forEach {
                if (distinct.add(it) && !it.isRecycled) it.recycle()
            }
        }
    }

    /**
     * Renders a clean, compression-sized bitmap with all edits, redactions, and signature
     * stamps permanently baked in (used for PDF/JPG exports).
     */
    fun renderExportBitmap(
        page: ScannedPage,
        maxSide: Int,
        savedSignatures: List<SavedSignature>,
    ): Bitmap? {
        val base = decodeSampledBitmap(page.processedPath, maxSide = maxSide) ?: return null
        if (!page.hasMarkupsOrRedactions) return base
        return try {
            val baked = bakeMarkupsAndSignatures(
                src = base,
                markupStrokes = page.markupStrokes,
                redactions = page.redactions,
                placedSignatures = page.placedSignatures,
                savedSignatures = savedSignatures,
            )
            if (baked !== base && !base.isRecycled) base.recycle()
            baked
        } catch (e: Exception) {
            Log.e(TAG, "Failed baking export bitmap", e)
            base
        }
    }

    fun decodeWithExifOrientation(filePath: String, maxSide: Int = 1920): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(filePath, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > maxSide) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = BitmapFactory.decodeFile(filePath, opts) ?: return@runCatching null

            val exif = runCatching { ExifInterface(filePath) }.getOrNull()
            val orientation = exif?.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            ) ?: ExifInterface.ORIENTATION_NORMAL

            val rotDeg = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (rotDeg == 0f) return@runCatching decoded
            val matrix = Matrix().apply { postRotate(rotDeg) }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded) decoded.recycle()
            rotated
        }.getOrNull()
    }

    private fun perspectiveCrop(src: Bitmap, quad: ScanQuad): Bitmap {
        val w = src.width.toFloat()
        val h = src.height.toFloat()
        val q = quad.coerceInside()
        val srcPts = floatArrayOf(
            q.topLeft.x * w, q.topLeft.y * h,
            q.topRight.x * w, q.topRight.y * h,
            q.bottomRight.x * w, q.bottomRight.y * h,
            q.bottomLeft.x * w, q.bottomLeft.y * h,
        )
        val widthTop = hypot(srcPts[2] - srcPts[0], srcPts[3] - srcPts[1])
        val widthBottom = hypot(srcPts[4] - srcPts[6], srcPts[5] - srcPts[7])
        val heightLeft = hypot(srcPts[6] - srcPts[0], srcPts[7] - srcPts[1])
        val heightRight = hypot(srcPts[4] - srcPts[2], srcPts[5] - srcPts[3])

        val dstW = max(widthTop, widthBottom).roundToInt().coerceIn(200, 1800)
        val dstH = max(heightLeft, heightRight).roundToInt().coerceIn(200, 2200)
        val dstPts = floatArrayOf(
            0f, 0f,
            dstW.toFloat(), 0f,
            dstW.toFloat(), dstH.toFloat(),
            0f, dstH.toFloat(),
        )

        val matrix = Matrix()
        if (!matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)) return src

        val out = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, matrix, paint)
        return out
    }

    /**
     * Flattens gently arched book pages by un-bowing vertical displacement across a 16x16 mesh.
     */
    private fun applyBookDewarp(src: Bitmap, strength: Float): Bitmap {
        val clamped = strength.coerceIn(0f, 1f)
        if (clamped < 0.05f) return src
        val w = src.width.toFloat()
        val h = src.height.toFloat()
        val cols = 16
        val rows = 16
        val verts = FloatArray((cols + 1) * (rows + 1) * 2)
        val maxLift = h * 0.065f * clamped
        val maxSpread = w * 0.025f * clamped
        var idx = 0
        for (y in 0..rows) {
            val fy = y.toFloat() / rows
            val verticalEnvelope = 1f - abs(fy - 0.5f) * 0.3f
            for (x in 0..cols) {
                val fx = x.toFloat() / cols
                // Arched curve peaks near center-left/right spine transitions
                val arch = sin(fx * Math.PI).toFloat()
                val dy = (if (fy < 0.5f) -1f else 1f) * arch * maxLift * verticalEnvelope * abs(fy - 0.5f) * 2f
                val dx = (fx - 0.5f) * maxSpread * (1f - arch)
                verts[idx++] = (fx * w + dx).coerceIn(0f, w)
                verts[idx++] = (fy * h + dy).coerceIn(0f, h)
            }
        }
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmapMesh(
            src,
            cols,
            rows,
            verts,
            0,
            null,
            0,
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
        )
        return out
    }

    private fun applyFilter(src: Bitmap, filter: ScanFilter): Bitmap {
        return when (filter) {
            ScanFilter.ORIGINAL -> src
            ScanFilter.BALANCED_COLOR -> removeShadowsAndBalance(src, grayscale = false, contrastBoost = 1.08f)
            ScanFilter.ENHANCED -> removeShadowsAndBalance(src, grayscale = false, contrastBoost = 1.24f)
            ScanFilter.GRAYSCALE -> applyColorMatrix(src, ColorMatrix().apply { setSaturation(0f) })
            ScanFilter.BLACK_AND_WHITE -> {
                val leveled = removeShadowsAndBalance(src, grayscale = true, contrastBoost = 2.0f)
                val crisp = applyColorMatrix(
                    leveled,
                    ColorMatrix(
                        floatArrayOf(
                            1.9f, 0f, 0f, 0f, -120f,
                            0f, 1.9f, 0f, 0f, -120f,
                            0f, 0f, 1.9f, 0f, -120f,
                            0f, 0f, 0f, 1f, 0f,
                        )
                    ),
                )
                if (leveled !== src && leveled !== crisp && !leveled.isRecycled) leveled.recycle()
                crisp
            }
        }
    }

    /**
     * Estimates local background illumination via a coarse downsampled copy and divides
     * pixels against it to strip hand shadows, dim lighting gradients, and glare.
     */
    private fun removeShadowsAndBalance(
        src: Bitmap,
        grayscale: Boolean,
        contrastBoost: Float,
    ): Bitmap {
        val w = src.width
        val h = src.height
        val gridW = 32.coerceAtMost(w)
        val gridH = 32.coerceAtMost(h)
        val tiny = Bitmap.createScaledBitmap(src, gridW, gridH, true)
        val bgSmooth = Bitmap.createScaledBitmap(tiny, w, h, true)
        if (tiny !== bgSmooth && !tiny.isRecycled) tiny.recycle()

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val srcPixels = IntArray(w)
        val bgPixels = IntArray(w)
        val outPixels = IntArray(w)

        try {
            for (y in 0 until h) {
                src.getPixels(srcPixels, 0, w, 0, y, w, 1)
                bgSmooth.getPixels(bgPixels, 0, w, 0, y, w, 1)
                for (x in 0 until w) {
                    val p = srcPixels[x]
                    val b = bgPixels[x]

                    val sr = (p shr 16) and 0xFF
                    val sg = (p shr 8) and 0xFF
                    val sb = p and 0xFF

                    val br = max((b shr 16) and 0xFF, 60)
                    val bg = max((b shr 8) and 0xFF, 60)
                    val bb = max(b and 0xFF, 60)

                    var nr = ((sr * 246f) / br).coerceIn(0f, 255f)
                    var ng = ((sg * 246f) / bg).coerceIn(0f, 255f)
                    var nb = ((sb * 246f) / bb).coerceIn(0f, 255f)

                    if (grayscale) {
                        val lum = 0.299f * nr + 0.587f * ng + 0.114f * nb
                        nr = lum
                        ng = lum
                        nb = lum
                    }

                    nr = ((nr - 128f) * contrastBoost + 132f).coerceIn(0f, 255f)
                    ng = ((ng - 128f) * contrastBoost + 132f).coerceIn(0f, 255f)
                    nb = ((nb - 128f) * contrastBoost + 132f).coerceIn(0f, 255f)

                    outPixels[x] = Color.argb(255, nr.toInt(), ng.toInt(), nb.toInt())
                }
                out.setPixels(outPixels, 0, w, 0, y, w, 1)
            }
            return out
        } finally {
            if (!bgSmooth.isRecycled) bgSmooth.recycle()
        }
    }

    private fun applyColorMatrix(src: Bitmap, matrix: ColorMatrix): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    /**
     * Soft Magic Eraser brush: samples the median/bright surrounding paper color along each
     * stroke and paints feathered radial dabs to hide accidental fingers, stains, or creases.
     */
    private fun applyMagicEraser(src: Bitmap, strokes: List<MagicEraserStroke>): Bitmap {
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        val refSize = max(w, h)

        strokes.forEach { stroke ->
            if (stroke.points.isEmpty()) return@forEach
            val radiusPx = (stroke.brushRadiusFrac * refSize).coerceAtLeast(10f)
            val fillColor = sampleLocalPaperTone(src, stroke.points, radiusPx)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            stroke.points.forEach { pt ->
                val cx = (pt.x * w).coerceIn(0f, w)
                val cy = (pt.y * h).coerceIn(0f, h)
                paint.shader = RadialGradient(
                    cx,
                    cy,
                    radiusPx,
                    intArrayOf(
                        fillColor,
                        Color.argb(235, Color.red(fillColor), Color.green(fillColor), Color.blue(fillColor)),
                        Color.argb(0, Color.red(fillColor), Color.green(fillColor), Color.blue(fillColor)),
                    ),
                    floatArrayOf(0f, 0.72f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(cx, cy, radiusPx, paint)
            }
        }
        return out
    }

    private fun sampleLocalPaperTone(src: Bitmap, points: List<NormPoint>, radiusPx: Float): Int {
        val samples = ArrayList<Int>(24)
        val w = src.width
        val h = src.height
        val ring = (radiusPx * 1.65f).coerceAtLeast(16f)
        val step = max(1, points.size / 6)
        var i = 0
        while (i < points.size) {
            val cx = (points[i].x * w).toInt()
            val cy = (points[i].y * h).toInt()
            val offsets = listOf(
                ring.toInt() to 0,
                -ring.toInt() to 0,
                0 to ring.toInt(),
                0 to -ring.toInt(),
            )
            offsets.forEach { (dx, dy) ->
                val sx = (cx + dx).coerceIn(0, w - 1)
                val sy = (cy + dy).coerceIn(0, h - 1)
                samples.add(src.getPixel(sx, sy))
            }
            i += step
        }
        if (samples.isEmpty()) return Color.WHITE
        // Prefer the brightest quartile so fingers/stains don't darken the sampled paper color
        val sortedByLum = samples.sortedBy { p ->
            Color.red(p) * 3 + Color.green(p) * 6 + Color.blue(p)
        }
        val pickIndex = ((sortedByLum.size - 1) * 0.78f).toInt().coerceIn(0, sortedByLum.lastIndex)
        return sortedByLum[pickIndex]
    }

    private fun bakeMarkupsAndSignatures(
        src: Bitmap,
        markupStrokes: List<MarkupStroke>,
        redactions: List<RedactionRect>,
        placedSignatures: List<PlacedSignature>,
        savedSignatures: List<SavedSignature>,
    ): Bitmap {
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        val minDim = minOf(w, h)

        // 1. Highlighters first (under pen & signatures)
        markupStrokes.filter { it.isHighlighter }.forEach { drawMarkupStroke(canvas, it, w, h, minDim) }

        // 2. Pen strokes
        markupStrokes.filterNot { it.isHighlighter }.forEach { drawMarkupStroke(canvas, it, w, h, minDim) }

        // 3. Signature stamps
        val sigMap = savedSignatures.associateBy { it.id }
        placedSignatures.forEach { placed ->
            val sig = sigMap[placed.signatureId] ?: return@forEach
            val stampW = placed.widthFrac * w
            val stampH = stampW * 0.42f
            val cx = placed.centerX * w
            val cy = placed.centerY * h
            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(placed.rotationDeg)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = sig.colorArgb.toInt()
                style = Paint.Style.STROKE
                strokeWidth = (stampW * 0.022f).coerceAtLeast(2.5f)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            sig.strokes.forEach { pts ->
                if (pts.size < 2) return@forEach
                val path = Path().apply {
                    moveTo((pts.first().x - 0.5f) * stampW, (pts.first().y - 0.5f) * stampH)
                    for (idx in 1 until pts.size) {
                        lineTo((pts[idx].x - 0.5f) * stampW, (pts[idx].y - 0.5f) * stampH)
                    }
                }
                canvas.drawPath(path, paint)
            }
            canvas.restore()
        }

        // 4. Redaction boxes last so they ALWAYS permanently obscure everything underneath
        val redactPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
        redactions.forEach { raw ->
            val r = raw.normalized()
            canvas.drawRect(r.left * w, r.top * h, r.right * w, r.bottom * h, redactPaint)
        }

        return out
    }

    private fun drawMarkupStroke(
        canvas: Canvas,
        stroke: MarkupStroke,
        w: Float,
        h: Float,
        minDim: Float,
    ) {
        if (stroke.points.isEmpty()) return
        val baseColor = stroke.colorArgb.toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (stroke.isHighlighter) {
                Color.argb(105, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
            } else {
                baseColor
            }
            style = Paint.Style.STROKE
            strokeWidth = (stroke.widthFrac * minDim).coerceAtLeast(3f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path().apply {
            moveTo(stroke.points.first().x * w, stroke.points.first().y * h)
            for (i in 1 until stroke.points.size) {
                lineTo(stroke.points[i].x * w, stroke.points[i].y * h)
            }
        }
        canvas.drawPath(path, paint)
    }
}
