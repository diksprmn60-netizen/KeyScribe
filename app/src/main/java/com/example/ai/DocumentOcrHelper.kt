package com.example.ai

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.awaitTask
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

import android.graphics.BitmapFactory
import com.example.scanner.OcrLineBox
import com.google.mlkit.vision.text.TextRecognizer

private const val TAG = "DocumentOcrHelper"

data class OcrResult(
    val fullText: String,
    val blocks: List<String>,
    val lines: List<OcrLineBox> = emptyList(),
    val scriptUsed: String = OcrScriptPack.LATIN.name,
)

object DocumentOcrHelper {
    private val latinRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognizeFromUris(
        context: Context,
        uris: List<Uri>,
        scriptPack: OcrScriptPack = OcrScriptPack.LATIN,
    ): OcrResult {
        val allBlocks = mutableListOf<String>()
        val pageTexts = mutableListOf<String>()
        val allLines = mutableListOf<OcrLineBox>()

        val activePack = if (scriptPack.isBuiltIn || OfflineOcrModelManager.isScriptReadyLocally(scriptPack)) {
            scriptPack
        } else {
            OcrScriptPack.LATIN
        }
        val dynamicRecognizer: TextRecognizer? = if (activePack == OcrScriptPack.LATIN) {
            null
        } else {
            runCatching { OfflineOcrModelManager.buildRecognizer(activePack) }.getOrNull()
        }
        val recognizer = dynamicRecognizer ?: latinRecognizer
        val effectiveScriptName = if (dynamicRecognizer != null) activePack.name else OcrScriptPack.LATIN.name

        try {
            for (uri in uris) {
                try {
                    val imgBounds = readImageDimensions(context, uri)
                    val inputImage = InputImage.fromFilePath(context, uri)
                    val visionText = recognizer.process(inputImage).awaitTask()
                    val text = visionText.text.trim()
                    if (text.isNotEmpty()) {
                        pageTexts.add(text)
                    }
                    val imgW = imgBounds.first.coerceAtLeast(1).toFloat()
                    val imgH = imgBounds.second.coerceAtLeast(1).toFloat()
                    visionText.textBlocks.forEach { block ->
                        val blockText = block.text.trim()
                        if (blockText.isNotEmpty()) {
                            allBlocks.add(blockText)
                        }
                        block.lines.forEach { line ->
                            val lineText = line.text.trim()
                            val box = line.boundingBox
                            if (lineText.isNotEmpty() && box != null) {
                                allLines.add(
                                    OcrLineBox(
                                        text = lineText,
                                        left = (box.left / imgW).coerceIn(0f, 1f),
                                        top = (box.top / imgH).coerceIn(0f, 1f),
                                        right = (box.right / imgW).coerceIn(0f, 1f),
                                        bottom = (box.bottom / imgH).coerceIn(0f, 1f),
                                    )
                                )
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "OCR failed for uri=$uri script=$effectiveScriptName", e)
                }
            }
        } finally {
            dynamicRecognizer?.let { runCatching { it.close() } }
        }

        return OcrResult(
            fullText = pageTexts.joinToString("\n\n"),
            blocks = allBlocks,
            lines = allLines,
            scriptUsed = effectiveScriptName,
        )
    }

    suspend fun recognizeFromFile(
        context: Context,
        file: java.io.File,
        scriptPack: OcrScriptPack = OcrScriptPack.LATIN,
    ): OcrResult {
        return recognizeFromUris(context, listOf(Uri.fromFile(file)), scriptPack)
    }

    private fun readImageDimensions(context: Context, uri: Uri): Pair<Int, Int> {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                BitmapFactory.decodeFile(uri.path, opts)
            } else {
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            }
            opts.outWidth.coerceAtLeast(1) to opts.outHeight.coerceAtLeast(1)
        }.getOrDefault(1 to 1)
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
