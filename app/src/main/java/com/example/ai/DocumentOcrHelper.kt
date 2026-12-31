package com.example.ai

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.awaitTask
import kotlinx.coroutines.CancellationException
import com.google.mlkit.vision.common.InputImage

private const val TAG = "DocumentOcrHelper"

data class OcrResult(
    val fullText: String,
    val blocks: List<String>,
    val errorMessage: String? = null,
)

object DocumentOcrHelper {
    suspend fun recognizeFromUris(
        context: Context,
        uris: List<Uri>,
        script: OcrScript = OcrScript.LATIN,
    ): OcrResult {
        // Install only the selected script model. The payload is supplied by Google Play services.
        if (!OcrLanguageManager.download(context, script)) {
            Log.w(TAG, "OCR model unavailable for script=$script")
            return OcrResult(
                fullText = "",
                blocks = emptyList(),
                errorMessage = "Could not install the $script OCR model. Check Google Play services and your internet connection.",
            )
        }

        val recognizer = OcrLanguageManager.createRecognizer(script)
        try {
            val allBlocks = mutableListOf<String>()
            val pageTexts = mutableListOf<String>()

            for (uri in uris) {
                try {
                    val inputImage = InputImage.fromFilePath(context, uri)
                    val visionText = recognizer.process(inputImage).awaitTask()
                    val text = visionText.text.trim()
                    if (text.isNotEmpty()) pageTexts.add(text)
                    visionText.textBlocks.forEach { block ->
                        val blockText = block.text.trim()
                        if (blockText.isNotEmpty()) allBlocks.add(blockText)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "OCR failed for uri=$uri", e)
                }
            }

            return OcrResult(
                fullText = pageTexts.joinToString("\n\n"),
                blocks = allBlocks,
            )
        } finally {
            recognizer.close()
        }
    }

    suspend fun recognizeFromFile(
        context: Context,
        file: java.io.File,
        script: OcrScript = OcrScript.LATIN,
    ): OcrResult = recognizeFromUris(context, listOf(Uri.fromFile(file)), script)
}

fun decodeSampledBitmap(
    context: Context,
    uri: Uri,
    maxSide: Int = 1280,
): android.graphics.Bitmap? {
    return runCatching {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > maxSide) {
            sample *= 2
        }
        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, opts)
        }
    }.getOrNull()
}

fun decodeSampledBitmap(
    filePath: String,
    maxSide: Int = 1280,
): android.graphics.Bitmap? {
    return runCatching {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(filePath, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > maxSide) {
            sample *= 2
        }
        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        android.graphics.BitmapFactory.decodeFile(filePath, opts)
    }.getOrNull()
}
