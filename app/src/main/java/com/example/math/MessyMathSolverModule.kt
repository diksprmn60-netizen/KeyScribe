package com.example.math

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.HandwritingRecognizer
import com.example.ai.InkStrokeData
import com.example.ai.KeyScribeAiRepository
import com.example.ai.MathSolutionResult
import com.example.ai.renderStrokesToBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val TAG = "MessyMathSolver"
private const val AUTO_EVAL_DEBOUNCE_MS = 550L

enum class MessyMathSource(val badge: String) {
    ON_DEVICE_EXACT("On-Device Exact"),
    ON_DEVICE_PREVIEW("On-Device Preview"),
    ML_KIT_AND_FIREBASE_AI("ML Kit + Firebase AI"),
    FIREBASE_AI_PHOTO("Firebase AI Vision"),
}

data class MessyMathEvalResult(
    val recognizedEquation: String,
    val latex: String,
    val finalAnswer: String,
    val subject: String,
    val handwritingNote: String,
    val steps: List<String>,
    val confidence: String,
    val inkCandidates: List<String>,
    val layoutHints: List<String>,
    val source: MessyMathSource,
    val isExact: Boolean,
    val elapsedMs: Long,
) {
    fun toMathSolutionResult(): MathSolutionResult = MathSolutionResult(
        recognizedEquation = recognizedEquation,
        latex = latex,
        finalAnswer = finalAnswer,
        subject = "$subject · ${source.badge}",
        handwritingNote = handwritingNote,
        steps = steps,
        confidence = confidence,
    )
}

sealed interface MessyMathUiState {
    data object Idle : MessyMathUiState
    data object RecognizingInk : MessyMathUiState
    data class EvaluatingWithAi(
        val inkCandidates: List<String>,
        val layoutHints: List<String>,
        val previewEquation: String? = null,
        val previewAnswer: String? = null,
    ) : MessyMathUiState
    data class Solved(val result: MessyMathEvalResult) : MessyMathUiState
    data class Error(
        val message: String,
        val inkCandidates: List<String> = emptyList(),
    ) : MessyMathUiState
}

/**
 * Orchestrates the hybrid messy-handwriting math solver pipeline:
 * 1. Spatial geometry analysis + ML Kit Digital Ink stroke recognition (`MathInkRecognizer`).
 * 2. Instant Firebase AI Logic multimodal evaluation (`KeyScribeAiRepository`) combining the
 *    rendered ink bitmap with ML Kit Digital Ink candidate hypotheses and layout hints.
 *
 * Pure offline evaluation via [OnDeviceMathEngine] remains available when Online AI is turned off
 * or while Firebase AI Logic is evaluating.
 */
object MessyMathSolverEngine {

    fun buildLayoutHints(strokes: List<InkStrokeData>): List<String> {
        if (strokes.isEmpty()) return emptyList()
        val analysis = MathInkRecognizer.analyzeLayout(strokes)
        return buildList {
            if (analysis.hasFractionBar) add("stacked fraction bar detected")
            if (analysis.hasSuperscript) add("superscript exponent detected")
            if (strokes.size >= 8) add("multi-symbol messy expression (${strokes.size} strokes)")
        }
    }

    suspend fun evaluateInkWithFirebaseAi(
        strokes: List<InkStrokeData>,
        canvasWidth: Float,
        canvasHeight: Float,
        handwritingRecognizer: HandwritingRecognizer,
        aiRepository: KeyScribeAiRepository,
        languageTag: String = "id",
        hintText: String = "",
        precomputedCandidates: List<String>? = null,
    ): MessyMathEvalResult {
        val startedAt = System.currentTimeMillis()
        val layoutHints = buildLayoutHints(strokes)
        val candidates = precomputedCandidates ?: runCatching {
            MathInkRecognizer.recognize(
                strokes = strokes,
                canvasWidth = canvasWidth,
                canvasHeight = canvasHeight,
                handwritingRecognizer = handwritingRecognizer,
                languageTag = languageTag,
            ).candidates
        }.getOrElse { e ->
            if (e is CancellationException) throw e
            Log.w(TAG, "ML Kit Digital Ink hint pass failed; continuing with image only", e)
            emptyList()
        }

        val bitmap = renderStrokesToBitmap(strokes)
            ?: throw IllegalStateException("Could not render handwritten strokes to image.")
        return try {
            val aiResult = aiRepository.solveHandwrittenMath(
                bitmap = bitmap,
                hintText = hintText,
                digitalInkCandidates = candidates,
                layoutHints = layoutHints,
            )
            MessyMathEvalResult(
                recognizedEquation = aiResult.recognizedEquation,
                latex = aiResult.latex,
                finalAnswer = aiResult.finalAnswer,
                subject = aiResult.subject.ifBlank { "Math" },
                handwritingNote = aiResult.handwritingNote,
                steps = aiResult.steps,
                confidence = aiResult.confidence,
                inkCandidates = candidates,
                layoutHints = layoutHints,
                source = MessyMathSource.ML_KIT_AND_FIREBASE_AI,
                isExact = false,
                elapsedMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
            )
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    suspend fun evaluatePhotoWithFirebaseAi(
        bitmap: Bitmap,
        aiRepository: KeyScribeAiRepository,
        hintText: String = "",
    ): MessyMathEvalResult {
        val startedAt = System.currentTimeMillis()
        val aiResult = aiRepository.solveHandwrittenMath(
            bitmap = bitmap,
            hintText = hintText,
        )
        return MessyMathEvalResult(
            recognizedEquation = aiResult.recognizedEquation,
            latex = aiResult.latex,
            finalAnswer = aiResult.finalAnswer,
            subject = aiResult.subject.ifBlank { "Math" },
            handwritingNote = aiResult.handwritingNote,
            steps = aiResult.steps,
            confidence = aiResult.confidence,
            inkCandidates = emptyList(),
            layoutHints = emptyList(),
            source = MessyMathSource.FIREBASE_AI_PHOTO,
            isExact = false,
            elapsedMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
        )
    }
}

/**
 * Lifecycle-aware ViewModel driving the Messy-Handwriting Math Solver with debounced stroke
 * recognition, request cancellation on new strokes, transparent Firebase AI error reporting,
 * and clean UI state transitions.
 */
class MessyMathSolverViewModel : ViewModel() {
    private val _uiState = MutableStateFlow<MessyMathUiState>(MessyMathUiState.Idle)
    val uiState: StateFlow<MessyMathUiState> = _uiState.asStateFlow()

    private val onDeviceRouter = OnDeviceMathEngine.createDefaultRouter(timeoutMs = 3_000L)
    private var activeJob: Job? = null

    fun onStrokesChanged(
        strokes: List<InkStrokeData>,
        canvasWidth: Float,
        canvasHeight: Float,
        handwritingRecognizer: HandwritingRecognizer,
        aiRepository: KeyScribeAiRepository,
        useFirebaseAi: Boolean,
        languageTag: String = "id",
        onResult: ((MessyMathEvalResult) -> Unit)? = null,
    ) {
        activeJob?.cancel()
        if (strokes.isEmpty()) {
            _uiState.value = MessyMathUiState.Idle
            return
        }
        activeJob = viewModelScope.launch {
            delay(AUTO_EVAL_DEBOUNCE_MS)
            runInkPipeline(
                strokes = strokes,
                canvasWidth = canvasWidth,
                canvasHeight = canvasHeight,
                handwritingRecognizer = handwritingRecognizer,
                aiRepository = aiRepository,
                useFirebaseAi = useFirebaseAi,
                languageTag = languageTag,
                onResult = onResult,
            )
        }
    }

    fun solveInkImmediately(
        strokes: List<InkStrokeData>,
        canvasWidth: Float,
        canvasHeight: Float,
        handwritingRecognizer: HandwritingRecognizer,
        aiRepository: KeyScribeAiRepository,
        useFirebaseAi: Boolean,
        languageTag: String = "id",
        hintText: String = "",
        onResult: ((MessyMathEvalResult) -> Unit)? = null,
    ) {
        activeJob?.cancel()
        if (strokes.isEmpty()) {
            _uiState.value = MessyMathUiState.Error("Write an equation on the canvas first.")
            return
        }
        activeJob = viewModelScope.launch {
            runInkPipeline(
                strokes = strokes,
                canvasWidth = canvasWidth,
                canvasHeight = canvasHeight,
                handwritingRecognizer = handwritingRecognizer,
                aiRepository = aiRepository,
                useFirebaseAi = useFirebaseAi,
                languageTag = languageTag,
                hintText = hintText,
                onResult = onResult,
            )
        }
    }

    fun solvePhoto(
        bitmap: Bitmap,
        aiRepository: KeyScribeAiRepository,
        recycleAfter: Boolean = true,
        onResult: ((MessyMathEvalResult) -> Unit)? = null,
    ) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.value = MessyMathUiState.EvaluatingWithAi(
                inkCandidates = emptyList(),
                layoutHints = listOf("photo equation scan"),
            )
            try {
                val res = MessyMathSolverEngine.evaluatePhotoWithFirebaseAi(bitmap, aiRepository)
                _uiState.value = MessyMathUiState.Solved(res)
                onResult?.invoke(res)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Firebase AI photo math timed out", e)
                _uiState.value = MessyMathUiState.Error("Equation evaluation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Firebase AI photo math failed", e)
                _uiState.value = MessyMathUiState.Error(
                    e.localizedMessage ?: "Failed to evaluate math photo with Firebase AI."
                )
            } finally {
                if (recycleAfter && !bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }
    }

    fun clear() {
        activeJob?.cancel()
        _uiState.value = MessyMathUiState.Idle
    }

    private suspend fun runInkPipeline(
        strokes: List<InkStrokeData>,
        canvasWidth: Float,
        canvasHeight: Float,
        handwritingRecognizer: HandwritingRecognizer,
        aiRepository: KeyScribeAiRepository,
        useFirebaseAi: Boolean,
        languageTag: String,
        hintText: String = "",
        onResult: ((MessyMathEvalResult) -> Unit)? = null,
    ) {
        val startedAt = System.currentTimeMillis()
        val layoutHints = MessyMathSolverEngine.buildLayoutHints(strokes)
        _uiState.value = MessyMathUiState.RecognizingInk

        val recog = try {
            MathInkRecognizer.recognize(
                strokes = strokes,
                canvasWidth = canvasWidth,
                canvasHeight = canvasHeight,
                handwritingRecognizer = handwritingRecognizer,
                languageTag = languageTag,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "ML Kit Digital Ink recognition failed", e)
            null
        }

        val candidates = recog?.candidates.orEmpty()
        val primaryExpr = recog?.primaryExpression.orEmpty()

        // Try an instant deterministic on-device preview while Firebase AI runs (or as final answer if offline).
        var previewAnswer: String? = null
        var previewResult: MessyMathEvalResult? = null
        if (primaryExpr.isNotBlank()) {
            try {
                val op = OnDeviceMathEngine.detectOperation(primaryExpr)
                val solved = onDeviceRouter.solve(MathSolveRequest(operation = op, expression = primaryExpr))
                previewAnswer = solved.plainText
                previewResult = MessyMathEvalResult(
                    recognizedEquation = primaryExpr,
                    latex = solved.latex.orEmpty(),
                    finalAnswer = solved.plainText,
                    subject = OnDeviceMathEngine.operationLabel(op),
                    handwritingNote = solved.warnings.joinToString(" · "),
                    steps = solved.steps,
                    confidence = if (recog?.modelMissing == true) "low" else "medium",
                    inkCandidates = candidates,
                    layoutHints = layoutHints,
                    source = if (useFirebaseAi) MessyMathSource.ON_DEVICE_PREVIEW else MessyMathSource.ON_DEVICE_EXACT,
                    isExact = solved.isExact,
                    elapsedMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Messy expression couldn't be parsed strictly on-device — Firebase AI handles it below.
            }
        }

        if (!useFirebaseAi) {
            if (previewResult != null) {
                _uiState.value = MessyMathUiState.Solved(previewResult)
                onResult?.invoke(previewResult)
            } else {
                val msg = when {
                    recog?.modelMissing == true ->
                        "Digital Ink pack '$languageTag' is not downloaded yet. Tap Get Pack or enable Firebase AI to evaluate messy handwriting."
                    primaryExpr.isBlank() ->
                        "Could not read strokes offline. Write more clearly or enable Firebase AI."
                    else ->
                        "Could not solve \"$primaryExpr\" offline. Enable Firebase AI to evaluate messy expressions."
                }
                _uiState.value = MessyMathUiState.Error(msg, inkCandidates = candidates)
            }
            return
        }

        // Stream/evaluate via Firebase AI Logic with ML Kit Digital Ink candidates + rendered stroke bitmap.
        _uiState.value = MessyMathUiState.EvaluatingWithAi(
            inkCandidates = candidates,
            layoutHints = layoutHints,
            previewEquation = primaryExpr.takeIf { it.isNotBlank() },
            previewAnswer = previewAnswer,
        )

        try {
            val aiEval = MessyMathSolverEngine.evaluateInkWithFirebaseAi(
                strokes = strokes,
                canvasWidth = canvasWidth,
                canvasHeight = canvasHeight,
                handwritingRecognizer = handwritingRecognizer,
                aiRepository = aiRepository,
                languageTag = languageTag,
                hintText = hintText,
                precomputedCandidates = candidates,
            )
            _uiState.value = MessyMathUiState.Solved(aiEval)
            onResult?.invoke(aiEval)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Firebase AI messy math timed out", e)
            _uiState.value = MessyMathUiState.Error(
                "Firebase AI timed out while evaluating your handwriting. Please try again.",
                inkCandidates = candidates,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI messy math failed", e)
            _uiState.value = MessyMathUiState.Error(
                e.localizedMessage ?: "Firebase AI could not evaluate this handwritten equation.",
                inkCandidates = candidates,
            )
        }
    }
}
