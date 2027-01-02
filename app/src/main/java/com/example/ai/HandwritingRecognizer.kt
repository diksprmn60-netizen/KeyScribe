package com.example.ai

import android.util.Log
import com.example.data.awaitTask
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "HandwritingRecog"

sealed interface InkModelState {
    data object Idle : InkModelState
    data class Downloading(val languageTag: String) : InkModelState
    data class Ready(val languageTag: String) : InkModelState
    data class Error(val message: String) : InkModelState
}

class HandwritingRecognizer {
    private val modelManager = RemoteModelManager.getInstance()
    private var currentModelTag: String? = null
    private var recognizer: DigitalInkRecognizer? = null

    private val _modelState = MutableStateFlow<InkModelState>(InkModelState.Idle)
    val modelState: StateFlow<InkModelState> = _modelState.asStateFlow()

    suspend fun ensureModelDownloaded(
        languageTag: String = "id",
        requireWifi: Boolean = false,
    ): Boolean {
        if (currentModelTag == languageTag && recognizer != null) {
            _modelState.value = InkModelState.Ready(languageTag)
            return true
        }
        return try {
            // `id` is the Indonesian text-recognition model. The `id-x-gesture`
            // identifier is for gesture classification and must not be used here.
            val identifier = DigitalInkRecognitionModelIdentifier.fromLanguageTag(languageTag)
                ?: throw IllegalStateException("Handwriting text model unavailable for $languageTag")

            val model = DigitalInkRecognitionModel.builder(identifier).build()
            val downloaded = modelManager.isModelDownloaded(model).awaitTask()
            if (!downloaded) {
                _modelState.value = InkModelState.Downloading(languageTag)
                val conditions = DownloadConditions.Builder()
                    .apply { if (requireWifi) requireWifi() }
                    .build()
                modelManager.download(model, conditions).awaitTask()
            }

            recognizer?.close()
            recognizer = DigitalInkRecognition.getClient(
                DigitalInkRecognizerOptions.builder(model).build()
            )
            currentModelTag = languageTag
            _modelState.value = InkModelState.Ready(languageTag)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to download Digital Ink model for $languageTag", e)
            _modelState.value = InkModelState.Error(
                e.localizedMessage ?: "Model download failed. Check network connection."
            )
            false
        }
    }

    suspend fun recognizeStrokes(
        strokes: List<InkStrokeData>,
        canvasWidth: Float,
        canvasHeight: Float,
        languageTag: String = "en-US",
        preContext: String = "",
    ): List<String> {
        if (strokes.isEmpty()) return emptyList()
        if (!ensureModelDownloaded(languageTag)) return emptyList()
        val activeRecognizer = recognizer ?: return emptyList()

        val inkBuilder = Ink.builder()
        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            val strokeBuilder = Ink.Stroke.builder()
            for (pt in stroke.points) {
                strokeBuilder.addPoint(Ink.Point.create(pt.x, pt.y, pt.timestampMs))
            }
            inkBuilder.addStroke(strokeBuilder.build())
        }

        val recognitionContext = RecognitionContext.builder()
            .setPreContext(preContext.takeLast(20))
            .setWritingArea(WritingArea(canvasWidth.coerceAtLeast(100f), canvasHeight.coerceAtLeast(100f)))
            .build()

        val result = activeRecognizer.recognize(inkBuilder.build(), recognitionContext).awaitTask()
        return result.candidates
            .map { it.text.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(5)
    }

    suspend fun isModelDownloaded(languageTag: String = "id"): Boolean {
        if (currentModelTag == languageTag && recognizer != null) return true
        return try {
            val identifier = DigitalInkRecognitionModelIdentifier.fromLanguageTag(languageTag)
                ?: return false
            val model = DigitalInkRecognitionModel.builder(identifier).build()
            modelManager.isModelDownloaded(model).awaitTask()
        } catch (_: Exception) {
            false
        }
    }

    suspend fun recognizeIfDownloaded(
        strokes: List<InkStrokeData>,
        canvasWidth: Float,
        canvasHeight: Float,
        languageTag: String = "id",
        preContext: String = "",
    ): List<String> {
        if (strokes.isEmpty()) return emptyList()
        if (!isModelDownloaded(languageTag)) return emptyList()
        return recognizeStrokes(
            strokes = strokes,
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            languageTag = languageTag,
            preContext = preContext,
        )
    }

    fun close() {
        recognizer?.close()
        recognizer = null
        currentModelTag = null
    }
}
