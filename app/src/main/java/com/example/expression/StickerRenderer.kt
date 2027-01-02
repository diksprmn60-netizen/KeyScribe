package com.example.expression

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates real shareable sticker files offline:
 * - Static stickers -> crisp transparent rounded PNG (`image/png`)
 * - Animated stickers -> multi-frame looping GIF89a (`image/gif`) using pure Kotlin encoding
 *   so stickers animate inside chat apps that accept rich IME commitContent!
 */
object StickerRenderer {

    private const val STATIC_SIZE = 320
    private const val GIF_SIZE = 160
    private const val GIF_FRAMES = 8

    fun packDir(context: Context, packId: String): File =
        File(context.filesDir, "expression_packs/$packId").apply { if (!exists()) mkdirs() }

    fun stickerFile(context: Context, item: ExpressionItem): File {
        val ext = if (item.animated) "gif" else "png"
        val dir = packDir(context, item.packId)
        return File(dir, "${item.id}.$ext")
    }

    suspend fun ensureStickerFile(context: Context, item: ExpressionItem): File =
        withContext(Dispatchers.IO) {
            if (item.customFilePath.isNotBlank()) {
                val custom = File(item.customFilePath)
                if (custom.exists() && custom.length() > 0L) return@withContext custom
            }
            val target = stickerFile(context, item)
            if (target.exists() && target.length() > 0L) return@withContext target
            if (item.animated) {
                val bytes = renderAnimatedGifBytes(context, item)
                FileOutputStream(target).use { it.write(bytes) }
            } else {
                val art = decodeBundledArt(context, item)
                try {
                    val bmp = renderStickerFrame(item, STATIC_SIZE, 0f, art)
                    try {
                        FileOutputStream(target).use { out ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
                        }
                    } finally {
                        bmp.recycle()
                    }
                } finally {
                    art?.recycle()
                }
            }
            target
        }

    private fun decodeBundledArt(context: Context, item: ExpressionItem): Bitmap? {
        if (item.drawableResId == 0) return null
        return runCatching {
            BitmapFactory.decodeResource(context.resources, item.drawableResId)
        }.getOrNull()
    }

    fun writeSquarePng(source: Bitmap, outFile: File, sizePx: Int = STATIC_SIZE) {
        outFile.parentFile?.mkdirs()
        val square = centerCropSquare(source, sizePx)
        try {
            FileOutputStream(outFile).use { out ->
                square.compress(Bitmap.CompressFormat.PNG, 94, out)
            }
        } finally {
            if (square !== source) square.recycle()
        }
    }

    fun writeAnimatedGifFromFrames(
        frames: List<Bitmap>,
        outFile: File,
        sizePx: Int = GIF_SIZE,
        delayCs: Int = 12,
    ) {
        outFile.parentFile?.mkdirs()
        val out = ByteArrayOutputStream()
        val encoder = SimpleGifEncoder(out, sizePx, sizePx, delayCs = delayCs)
        encoder.writeHeader()
        for (raw in frames) {
            val sq = centerCropSquare(raw, sizePx)
            try {
                encoder.addFrame(sq)
            } finally {
                if (sq !== raw) sq.recycle()
            }
        }
        encoder.finish()
        FileOutputStream(outFile).use { it.write(out.toByteArray()) }
    }

    private fun centerCropSquare(source: Bitmap, targetSize: Int): Bitmap {
        val w = source.width.coerceAtLeast(1)
        val h = source.height.coerceAtLeast(1)
        val side = minOf(w, h)
        val x = (w - side) / 2
        val y = (h - side) / 2
        val cropped = Bitmap.createBitmap(source, x, y, side, side)
        return if (side == targetSize) {
            cropped
        } else {
            val scaled = Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true)
            if (scaled !== cropped) cropped.recycle()
            scaled
        }
    }

    fun renderStickerFrame(
        item: ExpressionItem,
        sizePx: Int,
        phase: Float,
        artBitmap: Bitmap? = null,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val pad = sizePx * 0.06f
        val corner = sizePx * 0.22f
        val angleRad = phase * 2f * PI.toFloat()

        // Motion transforms
        var tx = 0f
        var ty = 0f
        var scale = 1f
        var rotDeg = 0f
        when (item.motion) {
            StickerMotion.NONE -> Unit
            StickerMotion.BOUNCE -> ty = -kotlin.math.abs(sin(angleRad)) * sizePx * 0.065f
            StickerMotion.PULSE -> scale = 1f + sin(angleRad) * 0.06f
            StickerMotion.WIGGLE -> rotDeg = sin(angleRad) * 8f
            StickerMotion.FLOAT -> ty = sin(angleRad) * sizePx * 0.04f
            StickerMotion.SPIN -> rotDeg = sin(angleRad) * 14f
            StickerMotion.SPARKLE -> scale = 1f + cos(angleRad) * 0.045f
            StickerMotion.BEAT -> {
                val beat = sin(angleRad).coerceAtLeast(0f)
                scale = 1f + beat * beat * 0.1f
            }
        }

        // Die-cut Telegram/WhatsApp/LINE stickers: render character directly on transparent canvas
        // with NO dark rectangular badge box or caption pill.
        if (item.isDieCut && artBitmap != null && !artBitmap.isRecycled) {
            canvas.save()
            canvas.translate(cx + tx, cy + ty)
            canvas.rotate(rotDeg)
            canvas.scale(scale, scale)
            val artSize = sizePx * 0.90f
            val artRect = RectF(-artSize / 2f, -artSize / 2f, artSize / 2f, artSize / 2f)
            val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(artBitmap, null, artRect, artPaint)
            canvas.restore()
            return bmp
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.bgColorHex.toInt()
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.accentColorHex.toInt()
            style = Paint.Style.STROKE
            strokeWidth = (sizePx * 0.025f).coerceAtLeast(2f)
        }
        val rect = RectF(pad, pad, sizePx - pad, sizePx - pad)
        canvas.drawRoundRect(rect, corner, corner, bgPaint)

        if (artBitmap != null && !artBitmap.isRecycled) {
            canvas.save()
            val clipPath = Path().apply {
                addRoundRect(rect, corner, corner, Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            canvas.translate(cx + tx, cy * 0.90f + ty)
            canvas.rotate(rotDeg)
            canvas.scale(scale, scale)
            val artSize = sizePx * 0.72f
            val artRect = RectF(-artSize / 2f, -artSize / 2f, artSize / 2f, artSize / 2f)
            val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val artClip = Path().apply {
                addRoundRect(artRect, sizePx * 0.14f, sizePx * 0.14f, Path.Direction.CW)
            }
            canvas.clipPath(artClip)
            canvas.drawBitmap(artBitmap, null, artRect, artPaint)
            canvas.restore()

            // Subtle dark bottom pill backing so caption stays crisp over artwork
            val pillW = sizePx * 0.72f
            val pillH = sizePx * 0.16f
            val pillRect = RectF(cx - pillW / 2f, sizePx * 0.74f, cx + pillW / 2f, sizePx * 0.74f + pillH)
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.bgColorHex.toInt()
                alpha = 220
            }
            canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillPaint)
        } else {
            // Subtle sparkle dots for animated sparkle stickers
            if (item.motion == StickerMotion.SPARKLE) {
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = item.accentColorHex.toInt()
                    alpha = (110 + (sin(angleRad) * 110).toInt()).coerceIn(30, 240)
                }
                val r = sizePx * 0.032f
                canvas.drawCircle(sizePx * 0.2f, sizePx * 0.22f, r, dotPaint)
                canvas.drawCircle(sizePx * 0.8f, sizePx * 0.26f, r * 0.8f, dotPaint)
                canvas.drawCircle(sizePx * 0.78f, sizePx * 0.7f, r * 0.65f, dotPaint)
            }

            // Animated symbol
            canvas.save()
            canvas.translate(cx + tx, cy * 0.86f + ty)
            canvas.rotate(rotDeg)
            canvas.scale(scale, scale)
            val symPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textSize = sizePx * 0.42f
                color = Color.WHITE
            }
            val symMetrics = symPaint.fontMetrics
            val symY = -(symMetrics.ascent + symMetrics.descent) / 2f
            canvas.drawText(item.stickerSymbol.ifBlank { item.display }, 0f, symY, symPaint)
            canvas.restore()
        }

        // Sparkle glint overlay on top of bundled art too
        if (artBitmap != null && item.motion == StickerMotion.SPARKLE) {
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                alpha = (110 + (sin(angleRad) * 110).toInt()).coerceIn(30, 245)
            }
            val r = sizePx * 0.028f
            canvas.drawCircle(sizePx * 0.22f, sizePx * 0.2f, r, dotPaint)
            canvas.drawCircle(sizePx * 0.8f, sizePx * 0.24f, r * 0.8f, dotPaint)
        }

        canvas.drawRoundRect(rect, corner, corner, borderPaint)

        // Caption pill text
        val caption = item.display.take(14)
        val baseCapSize = (sizePx * 0.11f).coerceAtLeast(12f)
        val scaledCapSize = when {
            caption.length >= 12 -> baseCapSize * 0.84f
            caption.length >= 10 -> baseCapSize * 0.92f
            else -> baseCapSize
        }
        val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.accentColorHex.toInt()
            textAlign = Paint.Align.CENTER
            textSize = scaledCapSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(caption, cx, sizePx * 0.855f, capPaint)
        return bmp
    }

    private fun renderAnimatedGifBytes(context: Context, item: ExpressionItem): ByteArray {
        val art = decodeBundledArt(context, item)
        val out = ByteArrayOutputStream()
        val encoder = SimpleGifEncoder(out, GIF_SIZE, GIF_SIZE, delayCs = 10)
        encoder.writeHeader()
        try {
            for (i in 0 until GIF_FRAMES) {
                val phase = i.toFloat() / GIF_FRAMES.toFloat()
                val frame = renderStickerFrame(item, GIF_SIZE, phase, art)
                try {
                    encoder.addFrame(frame)
                } finally {
                    frame.recycle()
                }
            }
        } finally {
            art?.recycle()
        }
        encoder.finish()
        return out.toByteArray()
    }
}

/**
 * Compact, zero-dependency pure-Kotlin GIF89a animated encoder.
 * Uses a fast 64-color (2-2-2 bits/channel) quantized palette with uncompressed LZW blocks
 * so encoding 8 sticker frames takes only a few milliseconds offline on any Android device.
 */
private class SimpleGifEncoder(
    private val out: ByteArrayOutputStream,
    private val width: Int,
    private val height: Int,
    private val delayCs: Int = 10,
) {
    private val paletteSize = 64 // 2^6
    private val colorBits = 6

    fun writeHeader() {
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShort(width)
        writeShort(height)
        // Global color table flag = 1, color resolution = 5 (6 bits), sort = 0, GCT size = 5 (64 entries)
        out.write(0x80 or (5 shl 4) or 5)
        out.write(0) // background color index
        out.write(0) // pixel aspect ratio

        // 2-2-2 uniform RGB global palette (64 colors)
        for (i in 0 until paletteSize) {
            val r = ((i shr 4) and 0x03) * 85
            val g = ((i shr 2) and 0x03) * 85
            val b = (i and 0x03) * 85
            out.write(r)
            out.write(g)
            out.write(b)
        }

        // Netscape 2.0 infinite loop application extension
        out.write(0x21)
        out.write(0xFF)
        out.write(11)
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(3)
        out.write(1)
        writeShort(0) // loop forever
        out.write(0)
    }

    fun addFrame(bmp: Bitmap) {
        // Graphic Control Extension
        out.write(0x21)
        out.write(0xF9)
        out.write(4)
        out.write(0x08) // disposal: restore to background (clean transparency)
        writeShort(delayCs)
        out.write(0) // transparent index (unused since frame fills rounded badge)
        out.write(0)

        // Image Descriptor
        out.write(0x2C)
        writeShort(0)
        writeShort(0)
        writeShort(width)
        writeShort(height)
        out.write(0) // use global color table

        val pixels = IntArray(width * height)
        bmp.getPixels(pixels, 0, width, 0, 0, width, height)
        val indexed = ByteArray(pixels.size) { i ->
            val p = pixels[i]
            val a = (p ushr 24) and 0xFF
            if (a < 64) {
                0
            } else {
                val r = ((p ushr 16) and 0xFF) shr 6
                val g = ((p ushr 8) and 0xFF) shr 6
                val b = (p and 0xFF) shr 6
                ((r shl 4) or (g shl 2) or b).toByte()
            }
        }
        writeUncompressedLzw(indexed)
    }

    fun finish() {
        out.write(0x3B) // GIF trailer
    }

    private fun writeShort(value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }

    /**
     * Emits valid GIF LZW code stream using clear codes so every decoder (Android ImageDecoder,
     * Glide, Coil, WhatsApp, Telegram, Chrome) renders it cleanly with zero LZW dictionary overhead.
     */
    private fun writeUncompressedLzw(indices: ByteArray) {
        val minCodeSize = colorBits.coerceAtLeast(2) // 6 -> codeWidth = 7 bits
        val clearCode = 1 shl minCodeSize
        val eoiCode = clearCode + 1
        val codeWidth = minCodeSize + 1
        out.write(minCodeSize)

        val block = ByteArrayOutputStream(255)
        var bitBuf = 0
        var bitCount = 0

        fun emitCode(code: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += codeWidth
            while (bitCount >= 8) {
                block.write(bitBuf and 0xFF)
                bitBuf = bitBuf ushr 8
                bitCount -= 8
                if (block.size() == 255) {
                    out.write(255)
                    out.write(block.toByteArray())
                    block.reset()
                }
            }
        }

        emitCode(clearCode)
        var countSinceClear = 0
        for (b in indices) {
            emitCode(b.toInt() and 0xFF)
            countSinceClear++
            // Reset table before exceeding 2^codeWidth - 1 codes
            if (countSinceClear >= 60) {
                emitCode(clearCode)
                countSinceClear = 0
            }
        }
        emitCode(eoiCode)
        if (bitCount > 0) {
            block.write(bitBuf and 0xFF)
        }
        if (block.size() > 0) {
            val bytes = block.toByteArray()
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0) // block terminator
    }
}
