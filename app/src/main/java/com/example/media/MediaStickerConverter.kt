package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import com.example.ai.decodeSampledBitmap
import com.example.expression.StickerRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class ConvertedPackMedia(
    val file: File,
    val mimeType: String,
    val isAnimated: Boolean,
)

/**
 * Offline converter turning downloaded images, animated GIFs, or video clips
 * into ready-to-paste square PNG stickers/emoji or looping GIF89a animated stickers.
 */
object MediaStickerConverter {

    suspend fun extractVideoFrame(
        videoFile: File,
        positionMs: Long,
        maxSide: Int = 480,
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (!videoFile.exists()) return@withContext null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(videoFile.absolutePath)
            val raw = retriever.getFrameAtTime(
                positionMs.coerceAtLeast(0L) * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            ) ?: return@withContext null
            val scale = minOf(1f, maxSide.toFloat() / maxOf(raw.width, raw.height).coerceAtLeast(1))
            if (scale < 1f) {
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
                if (scaled !== raw) raw.recycle()
                scaled
            } else {
                raw
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun convertImageToPackMedia(
        context: Context,
        sourceFile: File,
        sourceMime: String,
        keepAnimatedIfGif: Boolean,
        targetSizePx: Int,
    ): Result<ConvertedPackMedia> = withContext(Dispatchers.IO) {
        try {
            if (!sourceFile.exists()) {
                return@withContext Result.failure(IllegalStateException("Source image missing."))
            }
            val tempDir = File(context.cacheDir, "converted_media").apply { mkdirs() }
            if (keepAnimatedIfGif && sourceMime == "image/gif") {
                val out = File(tempDir, "gif_${UUID.randomUUID().toString().take(8)}.gif")
                sourceFile.copyTo(out, overwrite = true)
                return@withContext Result.success(
                    ConvertedPackMedia(file = out, mimeType = "image/gif", isAnimated = true)
                )
            }
            val decoded = decodeSampledBitmap(sourceFile.absolutePath, maxSide = targetSizePx * 2)
                ?: return@withContext Result.failure(IllegalStateException("Could not decode image."))
            val out = File(tempDir, "png_${UUID.randomUUID().toString().take(8)}.png")
            try {
                StickerRenderer.writeSquarePng(decoded, out, sizePx = targetSizePx)
            } finally {
                if (!decoded.isRecycled) decoded.recycle()
            }
            Result.success(ConvertedPackMedia(file = out, mimeType = "image/png", isAnimated = false))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun convertVideoStillToPackMedia(
        context: Context,
        videoFile: File,
        positionMs: Long,
        targetSizePx: Int,
    ): Result<ConvertedPackMedia> = withContext(Dispatchers.IO) {
        val frame = extractVideoFrame(videoFile, positionMs, maxSide = targetSizePx * 2)
            ?: return@withContext Result.failure(IllegalStateException("Could not extract video frame."))
        try {
            val tempDir = File(context.cacheDir, "converted_media").apply { mkdirs() }
            val out = File(tempDir, "vframe_${UUID.randomUUID().toString().take(8)}.png")
            StickerRenderer.writeSquarePng(frame, out, sizePx = targetSizePx)
            Result.success(ConvertedPackMedia(file = out, mimeType = "image/png", isAnimated = false))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            if (!frame.isRecycled) frame.recycle()
        }
    }

    suspend fun convertVideoLoopToGif(
        context: Context,
        videoFile: File,
        startMs: Long,
        durationMs: Long,
        frameCount: Int = 8,
        stepMs: Long = 240L,
        sizePx: Int = 160,
    ): Result<ConvertedPackMedia> = withContext(Dispatchers.IO) {
        if (!videoFile.exists()) {
            return@withContext Result.failure(IllegalStateException("Video file missing."))
        }
        val frames = mutableListOf<Bitmap>()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(videoFile.absolutePath)
            val safeDuration = durationMs.coerceAtLeast(1000L)
            for (i in 0 until frameCount) {
                val tsMs = (startMs + i * stepMs).coerceIn(0L, safeDuration - 50L)
                val raw = retriever.getFrameAtTime(
                    tsMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                ) ?: continue
                frames.add(raw)
            }
            if (frames.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Could not read frames from video."))
            }
            val tempDir = File(context.cacheDir, "converted_media").apply { mkdirs() }
            val out = File(tempDir, "vgif_${UUID.randomUUID().toString().take(8)}.gif")
            StickerRenderer.writeAnimatedGifFromFrames(
                frames = frames,
                outFile = out,
                sizePx = sizePx,
                delayCs = (stepMs / 10L).toInt().coerceIn(6, 40),
            )
            Result.success(ConvertedPackMedia(file = out, mimeType = "image/gif", isAnimated = true))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            frames.forEach { if (!it.isRecycled) it.recycle() }
            runCatching { retriever.release() }
        }
    }
}
