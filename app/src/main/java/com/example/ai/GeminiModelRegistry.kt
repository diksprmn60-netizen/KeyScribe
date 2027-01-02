package com.example.ai

import com.google.firebase.ai.type.ThinkingLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Curated Gemini model presets plus an optional Custom override so KeyScribe adapts
 * smoothly as Google ships or retires Gemini model IDs (e.g. hydrogen, helium, flash-lite).
 */
enum class GeminiModelPreset(
    val id: String,
    val modelName: String?,
    val displayName: String,
    val subtitle: String,
) {
    AUTO(
        id = "auto",
        modelName = null,
        displayName = "Auto (Resilient)",
        subtitle = "Default: gemini-4-hydrogen with automatic fallback to 3.5-flash-lite, helium & 3.8-flash",
    ),
    HYDROGEN(
        id = "gemini-4-hydrogen",
        modelName = "gemini-4-hydrogen",
        displayName = "4 Hydrogen",
        subtitle = "Balanced flagship efficiency model (Thinking LOW)",
    ),
    HELIUM(
        id = "gemini-4-helium",
        modelName = "gemini-4-helium",
        displayName = "4 Helium",
        subtitle = "High-speed Gemini 4 family model (Thinking LOW)",
    ),
    FLASH_38(
        id = "gemini-3.8-flash",
        modelName = "gemini-3.8-flash",
        displayName = "3.8 Flash",
        subtitle = "Supported general-use Flash alternative (Thinking LOW)",
    ),
    FLASH_LITE_35(
        id = "gemini-3.5-flash-lite",
        modelName = "gemini-3.5-flash-lite",
        displayName = "3.5 Flash-Lite",
        subtitle = "Ultra-fast lightweight model (Thinking MINIMAL)",
    ),
    CUSTOM(
        id = "custom",
        modelName = null,
        displayName = "Custom ID",
        subtitle = "Use any live or newly released Gemini model ID without waiting for an APK update",
    );

    companion object {
        fun fromId(raw: String?): GeminiModelPreset {
            val normalized = raw?.trim().orEmpty()
            return entries.firstOrNull { it.id.equals(normalized, ignoreCase = true) } ?: AUTO
        }
    }
}

data class GeminiModelSelection(
    val preset: GeminiModelPreset = GeminiModelPreset.AUTO,
    val customModelId: String = "",
)

/**
 * Process-wide reactive holder for the user's selected Gemini model preset, custom override,
 * and any live models discovered via the REST API, plus resilient failover ordering.
 */
object GeminiModelRegistry {
    const val DEFAULT_PRIMARY_MODEL = "gemini-4-hydrogen"
    const val DEFAULT_FALLBACK_MODEL = "gemini-3.5-flash-lite"

    val ORDERED_RESILIENT_CHAIN: List<String> = listOf(
        "gemini-4-hydrogen",
        "gemini-3.5-flash-lite",
        "gemini-4-helium",
        "gemini-3.8-flash",
    )

    private val MODEL_ID_REGEX = Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]{1,79}$")
    private val DEPRECATED_PREFIXES = listOf(
        "gemini-1.0",
        "gemini-1.5",
        "gemini-pro",
        "gemini-2.0",
        "gemini-2.5",
    )

    private val _selection = MutableStateFlow(GeminiModelSelection())
    val selection: StateFlow<GeminiModelSelection> = _selection.asStateFlow()

    private val _discoveredModels = MutableStateFlow<List<String>>(emptyList())
    val discoveredModels: StateFlow<List<String>> = _discoveredModels.asStateFlow()

    fun normalizeModelId(raw: String?): String {
        val trimmed = raw.orEmpty().trim()
        val stripped = if (trimmed.startsWith("models/", ignoreCase = true)) {
            trimmed.substringAfter('/')
        } else {
            trimmed
        }
        return stripped.trim()
    }

    fun isValidModelId(raw: String?): Boolean {
        val normalized = normalizeModelId(raw)
        if (!MODEL_ID_REGEX.matches(normalized)) return false
        return DEPRECATED_PREFIXES.none { normalized.startsWith(it, ignoreCase = true) }
    }

    fun updateSelection(preset: GeminiModelPreset, customModelId: String) {
        _selection.value = GeminiModelSelection(
            preset = preset,
            customModelId = normalizeModelId(customModelId),
        )
    }

    fun updateDiscoveredModels(models: List<String>) {
        _discoveredModels.value = models
            .map(::normalizeModelId)
            .filter(::isValidModelId)
            .distinct()
    }

    fun resolveCandidateChain(
        selection: GeminiModelSelection = _selection.value,
        discovered: List<String> = _discoveredModels.value,
    ): List<String> {
        val preferred = when (selection.preset) {
            GeminiModelPreset.AUTO -> null
            GeminiModelPreset.CUSTOM -> normalizeModelId(selection.customModelId).takeIf(::isValidModelId)
            else -> selection.preset.modelName
        }

        return buildList {
            if (preferred != null) add(preferred)
            ORDERED_RESILIENT_CHAIN.forEach { if (it !in this) add(it) }
            discovered.forEach { model ->
                if (isValidModelId(model) && model !in this) add(model)
            }
        }
    }

    fun primaryModel(selection: GeminiModelSelection = _selection.value): String =
        resolveCandidateChain(selection).firstOrNull() ?: DEFAULT_PRIMARY_MODEL

    fun activeSummaryLabel(selection: GeminiModelSelection = _selection.value): String {
        val chain = resolveCandidateChain(selection)
        val primary = chain.firstOrNull() ?: DEFAULT_PRIMARY_MODEL
        val next = chain.getOrNull(1) ?: DEFAULT_FALLBACK_MODEL
        return "$primary → $next"
    }

    /**
     * Match ThinkingLevel safely to each model family:
     * - `gemini-3.5-flash-lite` / `*lite*` supports `MINIMAL` for lowest latency.
     * - `gemini-4-hydrogen`, `gemini-4-helium`, `gemini-3.8-flash`, and newer models use `LOW`
     *   (never `MINIMAL`, which fails with HTTP 400 on hydrogen and 3.8-flash).
     */
    fun resolveThinkingLevel(modelName: String): ThinkingLevel {
        val normalized = normalizeModelId(modelName).lowercase()
        return if ("lite" in normalized) {
            ThinkingLevel.MINIMAL
        } else {
            ThinkingLevel.LOW
        }
    }

    /**
     * Returns true when a REST or Firebase AI error message indicates the requested model ID
     * was deprecated, retired, renamed, or unavailable on this endpoint so failover can try
     * the next live candidate in the chain.
     */
    fun isModelUnavailableError(httpCode: Int?, rawMessage: String?): Boolean {
        val msg = rawMessage.orEmpty().lowercase()
        if ("app check" in msg || httpCode == 401 || httpCode == 403) return false
        if (httpCode == 404) return true
        return "not found" in msg ||
            "is not supported" in msg ||
            "not supported for generatecontent" in msg ||
            "deprecated" in msg ||
            "retired" in msg ||
            "shutdown" in msg ||
            "shut down" in msg ||
            "model_not_found" in msg ||
            "no longer available" in msg ||
            "unknown model" in msg ||
            ("404" in msg && "model" in msg)
    }

    /**
     * Filters and prioritizes raw model IDs returned by the Gemini `v1beta/models` endpoint.
     */
    fun prioritizeDiscoveredModels(rawModels: List<String>): List<String> {
        val cleaned = rawModels
            .map(::normalizeModelId)
            .filter { it.startsWith("gemini-", ignoreCase = true) && isValidModelId(it) }
            .filterNot {
                val lower = it.lowercase()
                "embedding" in lower || "aqa" in lower || "imagen" in lower || "tts" in lower
            }
            .distinct()

        return cleaned.sortedWith(
            compareBy<String>(
                {
                    val idx = ORDERED_RESILIENT_CHAIN.indexOf(it)
                    if (idx >= 0) idx else 100
                },
                { if ("hydrogen" in it.lowercase() || "helium" in it.lowercase()) 0 else 1 },
                { it },
            )
        )
    }
}
