package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Lightweight HTTPS client for the public Gemini REST API (`generativelanguage.googleapis.com`)
 * used ONLY when the user opts to supply their own Gemini API key instead of Firebase AI Logic.
 *
 * Uses `GeminiModelRegistry` for resilient multi-model failover across deprecated/404 or
 * transiently overloaded models, and supports live model discovery (`v1beta/models`) so users
 * can adapt immediately when Google releases or renames Gemini models.
 */
class DirectGeminiRestClient {

    companion object {
        const val PRIMARY_MODEL = GeminiModelRegistry.DEFAULT_PRIMARY_MODEL
        const val FALLBACK_MODEL = GeminiModelRegistry.DEFAULT_FALLBACK_MODEL
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val READ_TIMEOUT_MS = 28_000
    }

    suspend fun generateText(
        apiKey: String,
        prompt: String,
        systemInstruction: String? = null,
    ): String = generateWithFallback(
        apiKey = apiKey,
        parts = JSONArray().put(JSONObject().put("text", prompt)),
        systemInstruction = systemInstruction,
        jsonMode = false,
    ).second

    suspend fun generateJson(
        apiKey: String,
        prompt: String,
        systemInstruction: String? = null,
    ): String = generateWithFallback(
        apiKey = apiKey,
        parts = JSONArray().put(JSONObject().put("text", prompt)),
        systemInstruction = systemInstruction,
        jsonMode = true,
    ).second

    suspend fun generateVision(
        apiKey: String,
        bitmap: Bitmap,
        prompt: String,
        systemInstruction: String? = null,
        jsonMode: Boolean = false,
    ): String {
        val jpegBytes = ByteArrayOutputStream().use { baos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, baos)
            baos.toByteArray()
        }
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val parts = JSONArray()
            .put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", b64),
                )
            )
            .put(JSONObject().put("text", prompt))
        return generateWithFallback(
            apiKey = apiKey,
            parts = parts,
            systemInstruction = systemInstruction,
            jsonMode = jsonMode,
        ).second
    }

    suspend fun testApiKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val validationError = UserApiKeyStore.validateKeyFormat(apiKey)
        if (validationError != null) {
            return@withContext Result.failure(IllegalArgumentException(validationError))
        }
        runCatching {
            val (usedModel, reply) = generateWithFallback(
                apiKey = apiKey.trim(),
                parts = JSONArray().put(JSONObject().put("text", "Reply with OK.")),
                systemInstruction = null,
                jsonMode = false,
            )
            if (reply.isBlank()) error("Empty response from Gemini API.")
            "Connected · $usedModel"
        }
    }

    /**
     * Fetches live available Gemini `generateContent` model IDs directly from Google's REST endpoint
     * so users can pick newly released models (e.g. hydrogen, helium, etc.) without an APK update.
     */
    suspend fun fetchAvailableModels(apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        val validationError = UserApiKeyStore.validateKeyFormat(apiKey)
        if (validationError != null) {
            return@withContext Result.failure(IllegalArgumentException(validationError))
        }
        runCatching {
            val conn = (URL("$BASE_URL?pageSize=100").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = 15_000
                instanceFollowRedirects = false
                setRequestProperty("x-goog-api-key", apiKey.trim())
            }
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val rawResponse = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    throw IllegalStateException(extractErrorMessage(rawResponse, apiKey, code))
                }
                val modelsArr = JSONObject(rawResponse).optJSONArray("models") ?: JSONArray()
                val rawIds = buildList {
                    for (i in 0 until modelsArr.length()) {
                        val entry = modelsArr.optJSONObject(i) ?: continue
                        val methods = entry.optJSONArray("supportedGenerationMethods")
                        val supportsGenerate = if (methods != null) {
                            (0 until methods.length()).any { idx ->
                                methods.optString(idx) == "generateContent"
                            }
                        } else {
                            false
                        }
                        if (supportsGenerate) {
                            val name = entry.optString("name", "")
                            if (name.isNotBlank()) add(name)
                        }
                    }
                }
                val prioritized = GeminiModelRegistry.prioritizeDiscoveredModels(rawIds)
                GeminiModelRegistry.updateDiscoveredModels(prioritized)
                prioritized
            } finally {
                conn.disconnect()
            }
        }
    }

    private suspend fun generateWithFallback(
        apiKey: String,
        parts: JSONArray,
        systemInstruction: String?,
        jsonMode: Boolean,
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val candidates = GeminiModelRegistry.resolveCandidateChain().take(4)
        var lastRetryableError: Exception? = null
        for (model in candidates) {
            try {
                val text = callModel(apiKey, model, parts, systemInstruction, jsonMode)
                return@withContext model to text
            } catch (e: RetryableModelException) {
                lastRetryableError = e
            }
        }
        throw (lastRetryableError ?: IllegalStateException("No compatible Gemini model responded."))
    }

    private fun callModel(
        apiKey: String,
        model: String,
        parts: JSONArray,
        systemInstruction: String?,
        jsonMode: Boolean,
    ): String {
        val endpoint = "$BASE_URL/$model:generateContent"
        val body = JSONObject().apply {
            if (!systemInstruction.isNullOrBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemInstruction)),
                    ),
                )
            }
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", parts),
                ),
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("maxOutputTokens", 4096)
                    if (jsonMode) {
                        put("responseMimeType", "application/json")
                    }
                },
            )
        }

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey.trim())
        }

        return try {
            conn.outputStream.use { out ->
                out.write(body.toString().toByteArray(StandardCharsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val rawResponse = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                val safeMessage = extractErrorMessage(rawResponse, apiKey, code)
                val isRetryable = code == 429 ||
                    code == 503 ||
                    code == 504 ||
                    GeminiModelRegistry.isModelUnavailableError(code, safeMessage)
                if (isRetryable) {
                    throw RetryableModelException(safeMessage)
                }
                throw IllegalStateException(safeMessage)
            }

            extractText(rawResponse)
                .takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Gemini API returned an empty response.")
        } catch (e: SocketTimeoutException) {
            throw RetryableModelException("Timed out waiting for $model.", e)
        } catch (e: IOException) {
            throw RetryableModelException(
                sanitizeError(e.message ?: "Network error contacting $model.", apiKey),
                e,
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun extractText(rawJson: String): String {
        val root = JSONObject(rawJson)
        val candidates = root.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val parts = candidates.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val text = parts.optJSONObject(i)?.optString("text").orEmpty()
            if (text.isNotEmpty()) sb.append(text)
        }
        return sb.toString().trim()
    }

    private fun extractErrorMessage(rawError: String, apiKey: String, code: Int): String {
        val extracted = runCatching {
            JSONObject(rawError).optJSONObject("error")?.optString("message")
        }.getOrNull()?.takeIf { it.isNotBlank() }
        val fallback = when (code) {
            400 -> "Invalid request or API key format (HTTP 400)."
            401, 403 -> "API key rejected or lacks Gemini API permission (HTTP $code)."
            404 -> "Model not available for this API key (HTTP 404)."
            429 -> "Rate limit or quota reached for this API key (HTTP 429)."
            else -> "Gemini API request failed (HTTP $code)."
        }
        return sanitizeError(extracted ?: fallback, apiKey)
    }

    private fun sanitizeError(message: String, apiKey: String): String {
        val trimmedKey = apiKey.trim()
        return if (trimmedKey.isNotEmpty()) message.replace(trimmedKey, "[redacted]") else message
    }

    private class RetryableModelException(message: String, cause: Throwable? = null) : Exception(message, cause)
}
