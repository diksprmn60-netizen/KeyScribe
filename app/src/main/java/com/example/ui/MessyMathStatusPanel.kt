package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.math.MessyMathEvalResult
import com.example.math.MessyMathUiState
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily

@Composable
fun MessyMathPipelineBar(
    onlineAiEnabled: Boolean,
    autoEvaluateWithAi: Boolean,
    onToggleAutoEvaluate: () -> Unit,
    onEnableOnlineAi: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PipelineChip(
            icon = Icons.Filled.Draw,
            label = "ML Kit Ink",
            active = true,
            activeColor = colors.secondary,
        )
        PipelineChip(
            icon = Icons.Filled.AutoAwesome,
            label = if (onlineAiEnabled) "Firebase AI Ready" else "Firebase AI Off",
            active = onlineAiEnabled,
            activeColor = colors.primary,
            onClick = if (onlineAiEnabled) null else onEnableOnlineAi,
            testTag = "messy_math_ai_status_chip",
        )
        if (onlineAiEnabled) {
            PipelineChip(
                icon = if (autoEvaluateWithAi) Icons.Filled.CheckCircle else Icons.Filled.AutoAwesome,
                label = if (autoEvaluateWithAi) "Auto-Eval On" else "Auto-Eval Off",
                active = autoEvaluateWithAi,
                activeColor = colors.tertiary,
                onClick = onToggleAutoEvaluate,
                testTag = "messy_math_auto_eval_toggle",
            )
        }
    }
}

@Composable
private fun PipelineChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    activeColor: androidx.compose.ui.graphics.Color,
    onClick: (() -> Unit)? = null,
    testTag: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val baseModifier = Modifier
        .heightIn(min = if (onClick != null) 48.dp else 32.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(if (active) activeColor.copy(alpha = 0.14f) else colors.surfaceVariant)
        .border(
            1.dp,
            if (active) activeColor.copy(alpha = 0.45f) else colors.outlineVariant,
            RoundedCornerShape(12.dp),
        )
    val interactiveModifier = if (onClick != null) {
        baseModifier.clickable(onClick = onClick)
    } else {
        baseModifier
    }
    Row(
        modifier = (if (testTag != null) interactiveModifier.testTag(testTag) else interactiveModifier)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) activeColor else colors.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (active) activeColor else colors.onSurfaceVariant,
        )
    }
}

@Composable
fun MessyMathLiveStatusBanner(
    state: MessyMathUiState,
    canRetry: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val showBanner = state is MessyMathUiState.RecognizingInk ||
        state is MessyMathUiState.EvaluatingWithAi ||
        state is MessyMathUiState.Error

    AnimatedVisibility(visible = showBanner, modifier = modifier) {
        when (state) {
            is MessyMathUiState.RecognizingInk -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.secondaryContainer.copy(alpha = 0.65f))
                        .border(1.dp, colors.secondary.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("messy_math_recognizing_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.secondary,
                    )
                    Text(
                        text = "ML Kit Digital Ink reading strokes...",
                        fontFamily = MonoFontFamily,
                        fontSize = 12.sp,
                        color = colors.onSecondaryContainer,
                    )
                }
            }

            is MessyMathUiState.EvaluatingWithAi -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.primaryContainer.copy(alpha = 0.65f))
                        .border(1.dp, colors.primary.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(12.dp)
                        .testTag("messy_math_evaluating_banner"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary,
                        )
                        Text(
                            text = "Evaluating with Firebase AI Logic...",
                            fontFamily = DisplayFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onPrimaryContainer,
                        )
                    }
                    if (!state.previewEquation.isNullOrBlank() && !state.previewAnswer.isNullOrBlank()) {
                        Text(
                            text = "On-device preview: ${state.previewEquation} → ${state.previewAnswer}",
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.onPrimaryContainer,
                        )
                    }
                    if (state.layoutHints.isNotEmpty()) {
                        Text(
                            text = "Hints: ${state.layoutHints.joinToString(" · ")}",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = colors.onPrimaryContainer.copy(alpha = 0.8f),
                        )
                    }
                }
            }

            is MessyMathUiState.Error -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.errorContainer)
                        .border(1.dp, colors.error.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(12.dp)
                        .testTag("messy_math_error_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = colors.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = state.message,
                        fontFamily = MonoFontFamily,
                        fontSize = 12.sp,
                        color = colors.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    if (canRetry) {
                        OutlinedButton(
                            onClick = onRetry,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("messy_math_retry_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Retry", fontSize = 12.sp)
                        }
                    }
                }
            }

            else -> Unit
        }
    }
}

@Composable
fun MessyMathMetadataRow(
    eval: MessyMathEvalResult,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val confLabel = eval.confidence.replaceFirstChar { it.uppercase() }
    val confColor = when (eval.confidence.lowercase()) {
        "high" -> colors.tertiary
        "medium" -> colors.secondary
        else -> colors.error
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Confidence: $confLabel",
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = confColor,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(confColor.copy(alpha = 0.14f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
        Text(
            text = "${eval.elapsedMs} ms",
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            color = colors.onSurfaceVariant,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceVariant)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
        eval.layoutHints.forEach { hint ->
            Text(
                text = hint,
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = colors.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceVariant)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}
