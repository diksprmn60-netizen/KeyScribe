package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.DirectGeminiRestClient
import com.example.ai.GeminiModelPreset
import com.example.ai.GeminiModelRegistry
import com.example.ai.GeminiModelSelection
import com.example.ai.UserApiKeyStore
import com.example.data.KeyboardSettings
import com.example.data.SettingsRepository
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeminiModelSelectorCard(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val restClient = remember { DirectGeminiRestClient() }

    val selectedPreset = remember(settings.aiModelPresetId) {
        GeminiModelPreset.fromId(settings.aiModelPresetId)
    }
    var customDraft by remember(settings.customAiModelId) {
        mutableStateOf(settings.customAiModelId)
    }
    val savedKey by UserApiKeyStore.apiKeyFlow.collectAsState()
    val discoveredModels by GeminiModelRegistry.discoveredModels.collectAsState()

    var isRefreshingModels by remember { mutableStateOf(false) }
    var statusNote by remember { mutableStateOf<String?>(null) }
    var isErrorNote by remember { mutableStateOf(false) }

    val resolvedChain = remember(selectedPreset, settings.customAiModelId, discoveredModels) {
        GeminiModelRegistry.resolveCandidateChain(
            selection = GeminiModelSelection(selectedPreset, settings.customAiModelId),
            discovered = discoveredModels,
        )
    }

    SectionCard(title = "Gemini Model & Auto-Fallback", icon = Icons.Filled.AutoAwesome) {
        Text(
            text = "Gemini model IDs update frequently (e.g. hydrogen, helium, flash-lite). Auto mode cascades through active models on 404/retired, timeout, or quota errors.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceVariant.copy(alpha = 0.5f))
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Active Failover Chain",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
            )
            Text(
                text = resolvedChain.joinToString(" → "),
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = colors.onSurface,
                modifier = Modifier.testTag("gemini_active_chain_label"),
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            GeminiModelPreset.entries.forEach { preset ->
                FilterChip(
                    selected = selectedPreset == preset,
                    onClick = {
                        statusNote = null
                        scope.launch {
                            settingsRepository.setGeminiModelSelection(preset, customDraft)
                        }
                    },
                    label = { Text(preset.displayName, fontSize = 12.sp) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("gemini_preset_${preset.id}"),
                )
            }
        }

        Text(
            text = selectedPreset.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )

        AnimatedVisibility(visible = selectedPreset == GeminiModelPreset.CUSTOM) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = customDraft,
                    onValueChange = {
                        customDraft = it
                        statusNote = null
                    },
                    label = { Text("Custom Gemini model ID") },
                    placeholder = { Text("e.g. gemini-4-helium or gemini-4.5-flash") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gemini_custom_model_input"),
                )
                Button(
                    onClick = {
                        val normalized = GeminiModelRegistry.normalizeModelId(customDraft)
                        if (!GeminiModelRegistry.isValidModelId(normalized)) {
                            statusNote = "Enter a valid non-deprecated Gemini model ID (e.g. gemini-4-helium)."
                            isErrorNote = true
                        } else {
                            customDraft = normalized
                            scope.launch {
                                settingsRepository.setGeminiModelSelection(GeminiModelPreset.CUSTOM, normalized)
                            }
                            statusNote = "Primary model set to $normalized (with automatic fallback)."
                            isErrorNote = false
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("gemini_apply_custom_model"),
                ) {
                    Text("Apply Custom Model", fontSize = 12.sp)
                }
            }
        }

        val activeKey = savedKey?.takeIf { it.isNotBlank() }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = {
                    val key = activeKey ?: return@OutlinedButton
                    isRefreshingModels = true
                    statusNote = null
                    scope.launch {
                        restClient.fetchAvailableModels(key)
                            .onSuccess { models ->
                                statusNote = if (models.isEmpty()) {
                                    "No generateContent Gemini models returned for this key."
                                } else {
                                    "Discovered ${models.size} live models from Google API."
                                }
                                isErrorNote = models.isEmpty()
                            }
                            .onFailure { err ->
                                statusNote = err.message ?: "Unable to fetch live model list."
                                isErrorNote = true
                            }
                        isRefreshingModels = false
                    }
                },
                enabled = !isRefreshingModels && activeKey != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("gemini_fetch_live_models"),
            ) {
                if (isRefreshingModels) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh live Gemini models",
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = if (activeKey != null) {
                        if (isRefreshingModels) "Fetching Live Gemini Models..." else "Fetch Live Models from API Key"
                    } else {
                        "Save a Custom API Key Below to Fetch Live Models"
                    },
                    fontSize = 12.sp,
                )
            }
        }

        AnimatedVisibility(visible = discoveredModels.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Tap any live model to use it immediately:",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    discoveredModels.take(10).forEach { modelId ->
                        val isActive = resolvedChain.firstOrNull() == modelId
                        FilterChip(
                            selected = isActive,
                            onClick = {
                                customDraft = modelId
                                scope.launch {
                                    settingsRepository.setGeminiModelSelection(
                                        GeminiModelPreset.CUSTOM,
                                        modelId,
                                    )
                                }
                                statusNote = "Switched primary model to $modelId."
                                isErrorNote = false
                            },
                            label = {
                                Text(modelId, fontFamily = MonoFontFamily, fontSize = 11.sp)
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = statusNote != null) {
            Text(
                text = statusNote.orEmpty(),
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = if (isErrorNote) colors.error else colors.tertiary,
            )
        }
    }
}
