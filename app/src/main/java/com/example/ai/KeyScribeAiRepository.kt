package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.scanner.ChartSeries
import com.example.scanner.DetectedChart
import com.example.scanner.DetectedTable
import com.example.scanner.LayoutAlignment
import com.example.scanner.LayoutBlock
import com.example.scanner.LayoutBlockType
import com.example.scanner.LayoutSource
import com.example.scanner.PageLayoutAnalysis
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
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "KeyScribeAi"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_BUDGET_MS = 35_000L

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
    val confidence: String = "high",
)

class KeyScribeAiRepository(
    private val apiKeyProvider: () -> String? = { UserApiKeyStore.currentKey() },
    private val directClient: DirectGeminiRestClient = DirectGeminiRestClient(),
) {

    private enum class ModelTaskKind {
        MATH,
        TEXT,
        LAYOUT,
    }

    private val modelCache = ConcurrentHashMap<Pair<ModelTaskKind, String>, GenerativeModel>()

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
            "confidence" to Schema.enumeration(
                values = listOf("high", "medium", "low"),
                description = "Confidence in reading the handwritten expression"
            ),
        ),
        optionalProperties = listOf("handwritingNote", "confidence"),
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

    private val layoutSchema = Schema.obj(
        properties = mapOf(
            "columnCount" to Schema.integer(description = "Detected number of text columns (1, 2, or 3)"),
            "summaryNote" to Schema.string(description = "Short 1-line description of document structure"),
            "blocks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "type" to Schema.enumeration(
                            values = listOf("HEADING", "PARAGRAPH", "LIST_ITEM", "CAPTION"),
                            description = "Semantic block type",
                        ),
                        "text" to Schema.string(description = "Exact text content"),
                        "columnIndex" to Schema.integer(description = "0-based column index"),
                        "alignment" to Schema.enumeration(
                            values = listOf("LEFT", "CENTER", "RIGHT"),
                            description = "Horizontal alignment",
                        ),
                        "fontScale" to Schema.double(description = "Relative text scale where body is 1.0"),
                        "isBold" to Schema.boolean(description = "True if styled bold"),
                    ),
                    optionalProperties = listOf("columnIndex", "alignment", "fontScale", "isBold"),
                ),
                description = "Ordered document text blocks preserving reading order",
            ),
            "tables" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Table title or caption"),
                        "headers" to Schema.array(items = Schema.string(), description = "Column header names"),
                        "rows" to Schema.array(
                            items = Schema.array(items = Schema.string()),
                            description = "Data rows with cell text values",
                        ),
                    ),
                    optionalProperties = listOf("title", "headers"),
                ),
                description = "Detected tables with headers and rows",
            ),
            "charts" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Chart title"),
                        "chartType" to Schema.string(description = "bar, line, pie, area, scatter, etc."),
                        "xLabel" to Schema.string(description = "Horizontal axis label"),
                        "yLabel" to Schema.string(description = "Vertical axis label"),
                        "summary" to Schema.string(description = "Key takeaway or trend summary"),
                        "series" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "name" to Schema.string(description = "Series legend name"),
                                    "labels" to Schema.array(items = Schema.string(), description = "Category/X labels"),
                                    "values" to Schema.array(items = Schema.double(), description = "Numeric Y values"),
                                ),
                                optionalProperties = listOf("labels"),
                            ),
                        ),
                    ),
                    optionalProperties = listOf("xLabel", "yLabel", "summary", "series"),
                ),
                description = "Detected charts/graphs and extracted data points",
            ),
        ),
        optionalProperties = listOf("columnCount", "summaryNote", "tables", "charts"),
    )

    private fun layoutConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = layoutSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun getOrCreateModel(kind: ModelTaskKind, modelName: String): GenerativeModel {
        val level = GeminiModelRegistry.resolveThinkingLevel(modelName)
        return modelCache.getOrPut(kind to modelName) {
            when (kind) {
                ModelTaskKind.MATH -> Firebase.ai.generativeModel(
                    modelName = modelName,
                    generationConfig = mathConfig(level),
                    systemInstruction = content {
                        text(
                            "You are an expert mathematical handwriting decoder and solver. " +
                                "Carefully read messy, slanted, hurried, or low-contrast handwritten math equations, " +
                                "fractions, exponents, radicals, integrals, derivatives, and matrices. " +
                                "Solve accurately and show clean step-by-step derivations."
                        )
                    },
                )
                ModelTaskKind.TEXT -> Firebase.ai.generativeModel(
                    modelName = modelName,
                    generationConfig = textConfig(level),
                )
                ModelTaskKind.LAYOUT -> Firebase.ai.generativeModel(
                    modelName = modelName,
                    generationConfig = layoutConfig(level),
                    systemInstruction = content {
                        text(
                            "You are an expert document layout analyst. Inspect the scanned page image and extract " +
                                "its exact reading-order layout: headings, paragraphs, list items, captions, bold styling, " +
                                "column index, alignment, every table with headers and rows, and every chart/graph with its " +
                                "type, title, axes, summary, and numeric series values. Never invent data not visible on the page."
                        )
                    },
                )
            }
        }
    }

    private fun isRetryableWithNextModel(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg) return false
            if (GeminiModelRegistry.isModelUnavailableError(httpCode = null, rawMessage = msg)) {
                return true
            }
            if (NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        kind: ModelTaskKind,
        block: suspend (GenerativeModel) -> T,
    ): T {
        val candidates = GeminiModelRegistry.resolveCandidateChain().take(4)
        var remainingFallbackBudgetMs = FALLBACK_TIMEOUT_BUDGET_MS
        var lastError: Exception? = null

        for ((index, modelName) in candidates.withIndex()) {
            val isPrimary = index == 0
            val timeoutMs = if (isPrimary) {
                PRIMARY_TIMEOUT_MS
            } else {
                val remainingAttempts = (candidates.size - index).coerceAtLeast(1)
                (remainingFallbackBudgetMs / remainingAttempts).coerceAtLeast(5_000L)
            }
            val startedAt = System.currentTimeMillis()
            val model = getOrCreateModel(kind, modelName)
            try {
                return withTimeout(timeoutMs) { block(model) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = e
                Log.w(TAG, "Model $modelName timed out after ${timeoutMs}ms; trying next candidate", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isRetryableWithNextModel(e)) throw e
                lastError = e
                Log.w(TAG, "Model $modelName unavailable/overloaded; trying next candidate", e)
            } finally {
                if (!isPrimary) {
                    val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
                    remainingFallbackBudgetMs = (remainingFallbackBudgetMs - elapsed).coerceAtLeast(0L)
                }
            }
            if (!isPrimary && remainingFallbackBudgetMs < 5_000L) {
                break
            }
        }
        throw (lastError ?: IllegalStateException("No available Gemini model succeeded."))
    }

    suspend fun solveHandwrittenMath(
        bitmap: Bitmap,
        hintText: String = "",
        digitalInkCandidates: List<String> = emptyList(),
        layoutHints: List<String> = emptyList(),
    ): MathSolutionResult {
        val scaledBitmap = downscaleForInlineMedia(bitmap, maxSide = 1280)
        val promptText = buildString {
            append(
                "Transcribe this handwritten math equation (even if messy, crooked, cramped, or loosely drawn) " +
                    "and solve or simplify it completely with clear step-by-step work. " +
                    "If no math expression is visible, explain that clearly in recognizedEquation and steps."
            )
            if (digitalInkCandidates.isNotEmpty()) {
                append("\nML Kit Digital Ink stroke candidates (use as helpful hints, but trust the image if ink misread a symbol): ")
                append(digitalInkCandidates.take(5).joinToString(" | "))
            }
            if (layoutHints.isNotEmpty()) {
                append("\nDetected stroke geometry hints: ")
                append(layoutHints.joinToString(", "))
            }
            if (hintText.isNotBlank()) {
                append("\nOptional user context: ")
                append(hintText.trim())
            }
        }
        val mathSystemInstruction =
            "You are an expert mathematical handwriting decoder and solver. " +
                "Return ONLY valid JSON with keys: recognizedEquation (string), latex (string), " +
                "finalAnswer (string), subject (string), handwritingNote (string), " +
                "steps (array of strings), confidence ('high'|'medium'|'low')."
        val customKey = apiKeyProvider()?.takeIf { it.isNotBlank() }
        val jsonString = try {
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

                runWithFallback(ModelTaskKind.MATH) { model ->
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

        return parseMathJson(jsonString, stripMarkdownFences = customKey != null)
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
            runWithFallback(ModelTaskKind.MATH) { model ->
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
        return parseMathJson(jsonString, stripMarkdownFences = customKey != null)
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
                runWithFallback(ModelTaskKind.TEXT) { model ->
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

    suspend fun analyzeDocumentLayout(
        bitmap: Bitmap,
        ocrHint: String = "",
    ): PageLayoutAnalysis {
        val scaledBitmap = downscaleForInlineMedia(bitmap, maxSide = 1400)
        val promptText = buildString {
            append(
                "Analyze this scanned document page and return structured JSON capturing layout style " +
                    "(headings, paragraphs, list items, captions, bold, alignment, columns), all tables " +
                    "(headers + rows), and all charts/graphs (chartType, title, axes, series labels & numeric values)."
            )
            if (ocrHint.isNotBlank()) {
                append("\nReference OCR text (verify against image):\n")
                append(ocrHint.take(2500))
            }
        }
        val customKey = apiKeyProvider()?.takeIf { it.isNotBlank() }
        val jsonString = try {
            if (customKey != null) {
                directClient.generateVision(
                    apiKey = customKey,
                    bitmap = scaledBitmap,
                    prompt = promptText,
                    systemInstruction = "Return ONLY valid JSON with keys: columnCount, summaryNote, blocks, tables, charts.",
                    jsonMode = true,
                )
            } else {
                val prompt = content {
                    image(scaledBitmap)
                    text(promptText)
                }
                runWithFallback(ModelTaskKind.LAYOUT) { model ->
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
        return parseLayoutJson(jsonString, stripMarkdownFences = customKey != null)
    }

    private fun parseLayoutJson(raw: String, stripMarkdownFences: Boolean = false): PageLayoutAnalysis {
        val cleaned = if (stripMarkdownFences) {
            raw.trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
        } else {
            raw.trim()
        }
        if (cleaned.isBlank()) {
            throw IllegalStateException("AI layout analyzer returned an empty response.")
        }
        val json = JSONObject(cleaned)
        val columnCount = json.optInt("columnCount", 1).coerceIn(1, 4)

        val blocksArr = json.optJSONArray("blocks")
        val blocks = buildList {
            if (blocksArr != null) {
                for (i in 0 until blocksArr.length()) {
                    val obj = blocksArr.optJSONObject(i) ?: continue
                    val type = runCatching {
                        LayoutBlockType.valueOf(obj.optString("type", "PARAGRAPH").uppercase())
                    }.getOrDefault(LayoutBlockType.PARAGRAPH)
                    val alignment = runCatching {
                        LayoutAlignment.valueOf(obj.optString("alignment", "LEFT").uppercase())
                    }.getOrDefault(LayoutAlignment.LEFT)
                    val text = obj.optString("text", "").trim()
                    if (text.isNotEmpty()) {
                        add(
                            LayoutBlock(
                                type = type,
                                text = text,
                                columnIndex = obj.optInt("columnIndex", 0).coerceIn(0, 3),
                                alignment = alignment,
                                fontScale = obj.optDouble("fontScale", 1.0).toFloat().coerceIn(0.6f, 2.5f),
                                isBold = obj.optBoolean("isBold", type == LayoutBlockType.HEADING),
                            )
                        )
                    }
                }
            }
        }

        val tablesArr = json.optJSONArray("tables")
        val tables = buildList {
            if (tablesArr != null) {
                for (i in 0 until tablesArr.length()) {
                    val obj = tablesArr.optJSONObject(i) ?: continue
                    val headersArr = obj.optJSONArray("headers")
                    val headers = buildList {
                        if (headersArr != null) {
                            for (h in 0 until headersArr.length()) add(headersArr.optString(h, ""))
                        }
                    }
                    val rowsArr = obj.optJSONArray("rows")
                    val rows = buildList {
                        if (rowsArr != null) {
                            for (r in 0 until rowsArr.length()) {
                                val rArr = rowsArr.optJSONArray(r) ?: continue
                                add(List(rArr.length()) { c -> rArr.optString(c, "") })
                            }
                        }
                    }
                    if (headers.isNotEmpty() || rows.isNotEmpty()) {
                        add(
                            DetectedTable(
                                title = obj.optString("title", "Table ${i + 1}"),
                                headers = headers,
                                rows = rows,
                            )
                        )
                    }
                }
            }
        }

        val chartsArr = json.optJSONArray("charts")
        val charts = buildList {
            if (chartsArr != null) {
                for (i in 0 until chartsArr.length()) {
                    val obj = chartsArr.optJSONObject(i) ?: continue
                    val seriesArr = obj.optJSONArray("series")
                    val seriesList = buildList {
                        if (seriesArr != null) {
                            for (s in 0 until seriesArr.length()) {
                                val sObj = seriesArr.optJSONObject(s) ?: continue
                                val lArr = sObj.optJSONArray("labels")
                                val labels = buildList {
                                    if (lArr != null) {
                                        for (k in 0 until lArr.length()) add(lArr.optString(k, ""))
                                    }
                                }
                                val vArr = sObj.optJSONArray("values")
                                val values = buildList {
                                    if (vArr != null) {
                                        for (k in 0 until vArr.length()) add(vArr.optDouble(k, 0.0))
                                    }
                                }
                                add(
                                    ChartSeries(
                                        name = sObj.optString("name", "Series ${s + 1}"),
                                        labels = labels,
                                        values = values,
                                    )
                                )
                            }
                        }
                    }
                    add(
                        DetectedChart(
                            title = obj.optString("title", "Chart ${i + 1}"),
                            chartType = obj.optString("chartType", "bar"),
                            xLabel = obj.optString("xLabel", ""),
                            yLabel = obj.optString("yLabel", ""),
                            series = seriesList,
                            summary = obj.optString("summary", ""),
                        )
                    )
                }
            }
        }

        val summaryNote = json.optString("summaryNote", "").ifBlank {
            buildString {
                append("${blocks.size} blocks")
                if (columnCount > 1) append(" · ${columnCount}-col")
                if (tables.isNotEmpty()) append(" · ${tables.size} table${if (tables.size == 1) "" else "s"}")
                if (charts.isNotEmpty()) append(" · ${charts.size} chart${if (charts.size == 1) "" else "s"}")
            }
        }

        return PageLayoutAnalysis(
            source = LayoutSource.FIREBASE_AI_STRUCTURED,
            columnCount = columnCount,
            blocks = blocks,
            tables = tables,
            charts = charts,
            summaryNote = summaryNote,
        )
    }

    private fun parseMathJson(raw: String, stripMarkdownFences: Boolean = false): MathSolutionResult {
        val cleaned = if (stripMarkdownFences) {
            raw.trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
        } else {
            raw.trim()
        }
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
            confidence = json.optString("confidence", "high").ifBlank { "high" },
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
        val result = runWithFallback(ModelTaskKind.TEXT) { model ->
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
