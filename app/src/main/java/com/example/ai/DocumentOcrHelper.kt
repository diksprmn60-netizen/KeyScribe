package com.example.ai

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.awaitTask
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

private const val TAG = "DocumentOcrHelper"

data class OcrResult(
    val fullText: String,
    val blocks: List<String>,
)

object DocumentOcrHelper {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognizeFromUris(
        context: Context,
        uris: List<Uri>,
    ): OcrResult {
        val allBlocks = mutableListOf<String>()
        val pageTexts = mutableListOf<String>()

        for (uri in uris) {
            try {
                val inputImage = InputImage.fromFilePath(context, uri)
                val visionText = recognizer.process(inputImage).awaitTask()
                val text = visionText.text.trim()
                if (text.isNotEmpty()) {
                    pageTexts.add(text)
                }
                visionText.textBlocks.forEach { block ->
                    val blockText = block.text.trim()
                    if (blockText.isNotEmpty()) {
                        allBlocks.add(blockText)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "OCR failed for uri=$uri", e)
            }
        }

        return OcrResult(
            fullText = pageTexts.joinToString("\n\n"),
            blocks = allBlocks,
        )
    }

    suspend fun recognizeFromFile(context: Context, file: java.io.File): OcrResult {
        return recognizeFromUris(context, listOf(Uri.fromFile(file)))
    }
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
