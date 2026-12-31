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
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.util.Log
import com.example.ai.decodeSampledBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "ScanImageProcessor"

/**
 * Handles EXIF orientation correction, perspective quad cropping (setPolyToPoly),
 * rotation, document contrast/B&W filters, JPEG saving, and multi-page PDF export.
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
    ): File? = withContext(Dispatchers.IO) {
        val rawBitmap = decodeWithExifOrientation(rawFile.absolutePath, maxSide = 1920) ?: return@withContext null
        var warped: Bitmap? = null
        var rotated: Bitmap? = null
        var filtered: Bitmap? = null
        try {
            warped = if (!quad.isFullFrame()) {
                perspectiveCrop(rawBitmap, quad)
            } else {
                rawBitmap
            }
            rotated = if (rotationDegrees % 360 != 0) {
                val m = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                Bitmap.createBitmap(warped, 0, 0, warped.width, warped.height, m, true)
            } else {
                warped
            }
            filtered = applyFilter(rotated, filter)

            val outFile = File(scansDir(context), outputName)
            FileOutputStream(outFile).use { fos ->
                filtered.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
            outFile
        } catch (e: Exception) {
            Log.e(TAG, "Failed processing page image", e)
            null
        } finally {
            if (filtered != null && filtered !== rotated && !filtered.isRecycled) filtered.recycle()
            if (rotated != null && rotated !== warped && !rotated.isRecycled) rotated.recycle()
            if (warped != null && warped !== rawBitmap && !warped.isRecycled) warped.recycle()
            if (!rawBitmap.isRecycled) rawBitmap.recycle()
        }
    }

    suspend fun exportPagesToPdf(
        context: Context,
        pages: List<ScannedPage>,
        fileName: String = "keyscribe_scan_${System.currentTimeMillis()}.pdf",
    ): File? = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) return@withContext null
        val pdf = PdfDocument()
        try {
            val a4Width = 1240 // ~150 DPI crisp A4 portrait
            val a4Height = 1754
            pages.forEachIndexed { idx, page ->
                val bmp = decodeSampledBitmap(page.processedPath, maxSide = 1800) ?: return@forEachIndexed
                try {
                    val isLandscape = bmp.width > bmp.height
                    val pageW = if (isLandscape) a4Height else a4Width
                    val pageH = if (isLandscape) a4Width else a4Height
                    val info = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                    val pdfPage = pdf.startPage(info)
                    val canvas = pdfPage.canvas
                    canvas.drawColor(Color.WHITE)

                    val margin = 24f
                    val availW = pageW - margin * 2f
                    val availH = pageH - margin * 2f
                    val scale = minOf(availW / bmp.width, availH / bmp.height)
                    val drawW = bmp.width * scale
                    val drawH = bmp.height * scale
                    val left = (pageW - drawW) / 2f
                    val top = (pageH - drawH) / 2f
                    val dst = Rect(
                        left.roundToInt(),
                        top.roundToInt(),
                        (left + drawW).roundToInt(),
                        (top + drawH).roundToInt(),
                    )
                    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
                    canvas.drawBitmap(bmp, null, dst, paint)
                    pdf.finishPage(pdfPage)
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
            val outFile = File(scansDir(context), fileName)
            FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
            outFile
        } catch (e: Exception) {
            Log.e(TAG, "Failed exporting PDF", e)
            null
        } finally {
            pdf.close()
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
        val ok = matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
        if (!ok) return src

        val out = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, matrix, paint)
        return out
    }

    private fun applyFilter(src: Bitmap, filter: ScanFilter): Bitmap {
        if (filter == ScanFilter.ORIGINAL) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val matrix = when (filter) {
            ScanFilter.ORIGINAL -> ColorMatrix()
            ScanFilter.ENHANCED -> ColorMatrix(
                floatArrayOf(
                    1.22f, 0f, 0f, 0f, -12f,
                    0f, 1.22f, 0f, 0f, -12f,
                    0f, 0f, 1.22f, 0f, -12f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
            ScanFilter.GRAYSCALE -> ColorMatrix().apply { setSaturation(0f) }
            ScanFilter.BLACK_AND_WHITE -> {
                val gray = ColorMatrix().apply { setSaturation(0f) }
                val contrast = ColorMatrix(
                    floatArrayOf(
                        2.1f, 0f, 0f, 0f, -110f,
                        0f, 2.1f, 0f, 0f, -110f,
                        0f, 0f, 2.1f, 0f, -110f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
                gray.postConcat(contrast)
                gray
            }
        }
        paint.colorFilter = ColorMatrixColorFilter(matrix)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }
}
