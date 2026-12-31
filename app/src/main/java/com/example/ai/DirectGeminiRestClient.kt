package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Lightweight HTTPS client for the public Gemini REST API (`generativelanguage.googleapis.com`)
 * used ONLY when the user opts to supply their own Gemini API key instead of Firebase AI Logic.
 *
 * The API key is sent strictly via the `x-goog-api-key` HTTP header (never in the URL query string)
 * and scrubbed from all thrown error messages so it cannot leak into logs or UI banners.
 */
class DirectGeminiRestClient {

    companion object {
        const val PRIMARY_MODEL = "gemini-3.8-flash"
        const val FALLBACK_MODEL = "gemini-3.1-flash-lite"
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 35_000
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
    )

    suspend fun generateJson(
        apiKey: String,
        prompt: String,
        systemInstruction: String? = null,
    ): String = generateWithFallback(
        apiKey = apiKey,
        parts = JSONArray().put(JSONObject().put("text", prompt)),
        systemInstruction = systemInstruction,
        jsonMode = true,
    )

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
        )
    }

    suspend fun testApiKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val validationError = UserApiKeyStore.validateKeyFormat(apiKey)
        if (validationError != null) {
            return@withContext Result.failure(IllegalArgumentException(validationError))
        }
        runCatching {
            val reply = generateWithFallback(
                apiKey = apiKey.trim(),
                parts = JSONArray().put(JSONObject().put("text", "Reply with OK.")),
                systemInstruction = null,
                jsonMode = false,
            )
            if (reply.isBlank()) error("Empty response from Gemini API.")
            "Connected · $PRIMARY_MODEL"
        }
    }

    private suspend fun generateWithFallback(
        apiKey: String,
        parts: JSONArray,
        systemInstruction: String?,
        jsonMode: Boolean,
    ): String = withContext(Dispatchers.IO) {
        try {
            callModel(apiKey, PRIMARY_MODEL, parts, systemInstruction, jsonMode)
        } catch (e: TransientRestException) {
            callModel(apiKey, FALLBACK_MODEL, parts, systemInstruction, jsonMode)
        }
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
                if (code == 429 || code == 503 || code == 504) {
                    throw TransientRestException(safeMessage)
                }
                throw IllegalStateException(safeMessage)
            }

            extractText(rawResponse)
                .takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Gemini API returned an empty response.")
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
        val clean = (extracted ?: fallback)
        return if (apiKey.isNotBlank()) clean.replace(apiKey.trim(), "[redacted]") else clean
    }

    private class TransientRestException(message: String) : Exception(message)
}
