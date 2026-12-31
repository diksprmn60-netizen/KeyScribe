package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "KeyScribeAi"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class DocCleanupMode(val label: String, val instruction: String) {
    CLEAN(
        "Clean OCR",
        "Fix broken OCR line wraps, stray symbols, and typos while preserving all original facts and structure. Return only the cleaned text."
    ),
    FORMAT_TABLE(
        "Structured",
        "Organize this scanned text (receipt, form, notes, or table) into crisp, readable structured lines with clear labels or columns. Return only the formatted result."
    ),
    SUMMARIZE(
        "Summarize",
        "Summarize this scanned document into concise bullet points preserving key numbers, dates, and action items."
    ),
    PROOFREAD(
        "Proofread",
        "Fix grammar, spelling, and punctuation without changing the author's tone or meaning. Return only the corrected text."
    ),
}

data class MathSolutionResult(
    val recognizedEquation: String,
    val latex: String,
    val finalAnswer: String,
    val subject: String,
    val handwritingNote: String,
    val steps: List<String>,
)

class KeyScribeAiRepository(
    private val apiKeyProvider: () -> String? = { UserApiKeyStore.currentKey() },
    private val directClient: DirectGeminiRestClient = DirectGeminiRestClient(),
) {

    private val mathSchema = Schema.obj(
        properties = mapOf(
            "recognizedEquation" to Schema.string(
                description = "Clean readable Unicode equation read from the handwriting, e.g. 2x² + 5x - 3 = 0"
            ),
            "latex" to Schema.string(
                description = "LaTeX representation of the equation"
            ),
            "finalAnswer" to Schema.string(
                description = "Concise final solved result or simplified expression, e.g. x = 1/2, x = -3"
            ),
            "subject" to Schema.string(
                description = "Math category such as Algebra, Calculus, Arithmetic, Geometry, Trigonometry, or Linear Algebra"
            ),
            "handwritingNote" to Schema.string(
                description = "Brief note on any ambiguous messy characters interpreted"
            ),
            "steps" to Schema.array(
                items = Schema.string(),
                description = "Ordered, clear step-by-step derivation leading to the final answer"
            ),
        ),
        optionalProperties = listOf("handwritingNote"),
    )

    private fun mathConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = mathSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun textConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryMathModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = mathConfig(ThinkingLevel.LOW),
            systemInstruction = content {
                text(
                    "You are an expert mathematical handwriting decoder and solver. " +
                        "Carefully read messy, slanted, hurried, or low-contrast handwritten math equations, " +
                        "fractions, exponents, radicals, integrals, derivatives, and matrices. " +
                        "Solve accurately and show clean step-by-step derivations."
                )
            },
        )
    }

    private val fallbackMathModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = mathConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(
                    "You are an expert mathematical handwriting decoder and solver. " +
                        "Carefully read messy, slanted, hurried, or low-contrast handwritten math equations, " +
                        "fractions, exponents, radicals, integrals, derivatives, and matrices. " +
                        "Solve accurately and show clean step-by-step derivations."
                )
            },
        )
    }

    private val primaryTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = textConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = textConfig(ThinkingLevel.MINIMAL),
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; trying fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; trying fallback", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun solveHandwrittenMath(
        bitmap: Bitmap,
        hintText: String = "",
    ): MathSolutionResult {
        val scaledBitmap = downscaleForInlineMedia(bitmap, maxSide = 1280)
        val promptText = buildString {
            append(
                "Transcribe this handwritten math equation (even if messy, crooked, or loosely drawn) " +
                    "and solve or simplify it completely with step-by-step work. " +
                    "If no math expression is visible, state that clearly in recognizedEquation and steps."
            )
            if (hintText.isNotBlank()) {
                append("\nOptional user context: ")
                append(hintText.trim())
            }
        }
        val mathSystemInstruction =
            "You are an expert mathematical handwriting decoder and solver. " +
                "Return ONLY valid JSON with keys: recognizedEquation (string), latex (string), " +
                "finalAnswer (string), subject (string), handwritingNote (string), steps (array of strings)."
        val jsonString = try {
            val customKey = apiKeyProvider()?.takeIf { it.isNotBlank() }
            if (customKey != null) {
                directClient.generateVision(
                    apiKey = customKey,
                    bitmap = scaledBitmap,
                    prompt = promptText,
                    systemInstruction = mathSystemInstruction,
                    jsonMode = true,
                )
            } else {
                val prompt = content {
                    image(scaledBitmap)
                    text(promptText)
                }

                runWithFallback(primaryMathModel, fallbackMathModel) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) buffer.append(delta)
                    }
                    buffer.toString()
                }
            }
        } finally {
            if (scaledBitmap !== bitmap && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
        }

        return parseMathJson(jsonString)
    }

    suspend fun solveMathFromText(equationText: String): MathSolutionResult {
        val customKey = apiKeyProvider()?.takeIf { it.isNotBlank() }
        val jsonString = if (customKey != null) {
            directClient.generateJson(
                apiKey = customKey,
                prompt = "Solve or simplify this math expression with step-by-step work:\n$equationText",
                systemInstruction = "Return ONLY valid JSON with keys: recognizedEquation, latex, finalAnswer, subject, handwritingNote, steps (array of strings).",
            )
        } else {
            runWithFallback(primaryMathModel, fallbackMathModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(
                    "Solve or simplify this math expression with step-by-step work:\n$equationText"
                ).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) buffer.append(delta)
                }
                buffer.toString()
            }
        }
        return parseMathJson(jsonString)
    }

    suspend fun transcribeHandwritingImage(bitmap: Bitmap): String {
        val scaledBitmap = downscaleForInlineMedia(bitmap, maxSide = 1400)
        val instruction =
            "Accurately transcribe all handwritten or cursive text visible in this scanned page. " +
                "Preserve line breaks, paragraphs, headings, and lists. " +
                "Return ONLY the transcribed text with no preamble or commentary."
        return try {
            val customKey = apiKeyProvider()?.takeIf { it.isNotBlank() }
            if (customKey != null) {
                directClient.generateVision(
                    apiKey = customKey,
                    bitmap = scaledBitmap,
                    prompt = instruction,
                    jsonMode = false,
                ).trim()
            } else {
                val prompt = content {
                    image(scaledBitmap)
                    text(instruction)
                }
                runWithFallback(primaryTextModel, fallbackTextModel) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) buffer.append(delta)
                    }
                    buffer.toString().trim()
                }
            }
        } finally {
            if (scaledBitmap !== bitmap && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
        }
    }

    private fun parseMathJson(raw: String): MathSolutionResult {
        val cleaned = raw
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        if (cleaned.isBlank()) {
            throw IllegalStateException("AI returned an empty response.")
        }

        val json = JSONObject(cleaned)
        val stepsArray = json.optJSONArray("steps")
        val steps = if (stepsArray != null) {
            (0 until stepsArray.length()).map { stepsArray.getString(it) }
        } else {
            emptyList()
        }

        return MathSolutionResult(
            recognizedEquation = json.optString("recognizedEquation", "Unrecognized expression"),
            latex = json.optString("latex", ""),
            finalAnswer = json.optString("finalAnswer", ""),
            subject = json.optString("subject", "Math"),
            handwritingNote = json.optString("handwritingNote", ""),
            steps = steps,
        )
    }

    fun cleanupDocumentStream(
        rawOcr: String,
        mode: DocCleanupMode,
    ): Flow<String> = streamTextPrompt(
        promptText = "${mode.instruction}\n\n---\n$rawOcr"
    )

    fun polishVoiceStream(rawTranscript: String): Flow<String> = streamTextPrompt(
        promptText = "Clean up this dictated speech transcript: fix punctuation, capitalization, " +
            "and obvious homophones, remove filler words (um, uh), and preserve the exact meaning. " +
            "Return only the polished text.\n\nTranscript:\n$rawTranscript"
    )

    fun smartRewriteStream(text: String, styleInstruction: String): Flow<String> = streamTextPrompt(
        promptText = "$styleInstruction Return only the rewritten text.\n\nText:\n$text"
    )

    private fun streamTextPrompt(promptText: String): Flow<String> = flow {
        val customKey = apiKeyProvider()?.takeIf { it.isNotBlank() }
        if (customKey != null) {
            val text = directClient.generateText(apiKey = customKey, prompt = promptText)
            if (text.isBlank()) {
                throw IllegalStateException("Model returned an empty response.")
            }
            emit(text)
            return@flow
        }
        val result = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (result.isBlank()) {
            throw IllegalStateException("Model returned an empty response.")
        }
    }

    private fun downscaleForInlineMedia(source: Bitmap, maxSide: Int): Bitmap {
        val width = source.width
        val height = source.height
        val longest = maxOf(width, height)
        if (longest <= maxSide) return source
        val scale = maxSide.toFloat() / longest.toFloat()
        return Bitmap.createScaledBitmap(
            source,
            (width * scale).toInt().coerceAtLeast(1),
            (height * scale).toInt().coerceAtLeast(1),
            true,
        )
    }
}
