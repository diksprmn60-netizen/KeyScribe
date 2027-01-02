package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.KeyboardSettings
import com.example.data.SettingsRepository
import com.example.ime.HapticPreset
import com.example.ime.KeyHapticCategory
import com.example.ime.computeHapticPulse
import com.example.ime.hapticIntensityFor
import com.example.ime.rememberKeyboardHapticController
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class HapticSliderMeta(
    val category: KeyHapticCategory,
    val title: String,
    val subtitle: String,
)

private val HAPTIC_SLIDER_ITEMS = listOf(
    HapticSliderMeta(
        category = KeyHapticCategory.LETTERS,
        title = "Letters & symbols",
        subtitle = "Alphabet, number row & punctuation",
    ),
    HapticSliderMeta(
        category = KeyHapticCategory.ACTIONS,
        title = "Action keys",
        subtitle = "Shift, ?123, Enter, emoji key & toolbar tabs",
    ),
    HapticSliderMeta(
        category = KeyHapticCategory.BACKSPACE,
        title = "Backspace",
        subtitle = "Firm tap; softened automatically while holding",
    ),
    HapticSliderMeta(
        category = KeyHapticCategory.SPACE,
        title = "Spacebar",
        subtitle = "Tap pulse (cursor scrub uses Trackpad intensity)",
    ),
    HapticSliderMeta(
        category = KeyHapticCategory.TRACKPAD_TICK,
        title = "Trackpad & cursor",
        subtitle = "Micro-ticks for cursor scrubbing, scroll & clicks",
    ),
    HapticSliderMeta(
        category = KeyHapticCategory.EXPRESSION,
        title = "Emoji, stickers & emoticons",
        subtitle = "Expression panel & Last-10 quick-reply bar",
    ),
)

@Composable
fun HapticsSettingsSection(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    onOpenSubPage: (SettingsSubPage) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val haptics = rememberKeyboardHapticController()
    val hasVibrator = remember(haptics) { haptics.hasVibrator }
    val systemMuted = settings.hapticsRespectSystem && !haptics.isSystemAllowed()

    SectionCard(
        title = stringResource(R.string.haptics_section_title),
        icon = Icons.Filled.Vibration,
    ) {
        ToggleRow(
            title = stringResource(R.string.haptics_master_title),
            subtitle = stringResource(R.string.haptics_master_subtitle),
            checked = settings.hapticsEnabled,
            onCheckedChange = { enabled ->
                scope.launch { settingsRepository.setHapticsEnabled(enabled) }
                if (enabled) {
                    haptics.preview(
                        category = KeyHapticCategory.ACTIONS,
                        intensityPercent = settings.hapticActionsIntensity.coerceAtLeast(45),
                        respectSystem = settings.hapticsRespectSystem,
                    )
                }
            },
        )

        AnimatedVisibility(
            visible = settings.hapticsEnabled,
            enter = expandVertically(animationSpec = spring()) + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!hasVibrator) {
                    HapticsNoticeBanner(
                        icon = Icons.Filled.Info,
                        message = stringResource(R.string.haptics_no_vibrator_note),
                    )
                } else if (systemMuted) {
                    HapticsNoticeBanner(
                        icon = Icons.Filled.VolumeOff,
                        message = stringResource(R.string.haptics_system_muted_note),
                    )
                }

                // Preset Tiers
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Feel preset",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurface,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HapticPreset.selectablePresets.forEach { preset ->
                            val selected = settings.hapticPreset == preset
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    scope.launch { settingsRepository.applyHapticPreset(preset) }
                                    if (preset != HapticPreset.OFF && preset != HapticPreset.CUSTOM) {
                                        haptics.preview(
                                            category = KeyHapticCategory.ACTIONS,
                                            intensityPercent = preset.actions,
                                            respectSystem = settings.hapticsRespectSystem,
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = preset.label,
                                        fontFamily = DisplayFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("haptic_preset_${preset.name.lowercase()}"),
                            )
                        }
                    }
                }

                ToggleRow(
                    title = stringResource(R.string.haptics_respect_system_title),
                    subtitle = stringResource(R.string.haptics_respect_system_subtitle),
                    checked = settings.hapticsRespectSystem,
                    onCheckedChange = { scope.launch { settingsRepository.setHapticsRespectSystem(it) } },
                )

                SubSettingNavRow(
                    subPage = SettingsSubPage.HAPTICS_PER_KEY,
                    summaryBadge = "Letters ${settings.hapticLettersIntensity}% · Space ${settings.hapticSpaceIntensity}% · Trackpad ${settings.hapticTrackpadIntensity}%",
                    onClick = { onOpenSubPage(SettingsSubPage.HAPTICS_PER_KEY) },
                )

                HapticTestFeelStrip(settings = settings)

                OutlinedButton(
                    onClick = {
                        scope.launch { settingsRepository.resetHapticsToDefaults() }
                        haptics.preview(
                            category = KeyHapticCategory.ACTIONS,
                            intensityPercent = HapticPreset.MEDIUM.actions,
                            respectSystem = true,
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("haptic_reset_defaults"),
                ) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.haptics_reset_defaults), fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun HapticsPerKeySubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val haptics = rememberKeyboardHapticController()
    val hasVibrator = remember(haptics) { haptics.hasVibrator }
    val hasAmplitudeControl = remember(haptics) { haptics.hasAmplitudeControl }

    SectionCard(
        title = stringResource(R.string.sub_haptics_per_key_title),
        icon = Icons.Filled.Vibration,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HAPTIC_SLIDER_ITEMS.forEach { item ->
                val savedValue = settings.hapticIntensityFor(item.category)
                var sliderPos by remember(savedValue) { mutableFloatStateOf(savedValue.toFloat()) }
                val roundedPct = sliderPos.roundToInt().coerceIn(0, 100)
                val pulseSpec = computeHapticPulse(
                    category = item.category,
                    intensityPercent = roundedPct,
                    hasAmplitudeControl = hasAmplitudeControl,
                )
                val readout = if (pulseSpec == null) {
                    "Muted"
                } else {
                    "$roundedPct% · ${pulseSpec.durationMs} ms"
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.onSurface,
                            )
                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = readout,
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = if (roundedPct == 0) colors.onSurfaceVariant else colors.primary,
                        )
                    }
                    Slider(
                        value = sliderPos,
                        onValueChange = { sliderPos = it },
                        onValueChangeFinished = {
                            val finalVal = sliderPos.roundToInt().coerceIn(0, 100)
                            scope.launch {
                                settingsRepository.setHapticCategoryIntensity(item.category, finalVal)
                            }
                            haptics.preview(
                                category = item.category,
                                intensityPercent = finalVal,
                                respectSystem = settings.hapticsRespectSystem,
                            )
                        },
                        valueRange = 0f..100f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("haptic_slider_${item.category.name.lowercase()}"),
                    )
                }
            }
        }

        if (!hasAmplitudeControl && hasVibrator) {
            Text(
                text = "This motor uses fixed strength; sliders adjust pulse duration for clear feel differences.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }

        HapticTestFeelStrip(settings = settings)

        OutlinedButton(
            onClick = {
                scope.launch { settingsRepository.resetHapticsToDefaults() }
                haptics.preview(
                    category = KeyHapticCategory.ACTIONS,
                    intensityPercent = HapticPreset.MEDIUM.actions,
                    respectSystem = true,
                )
            },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("haptic_reset_defaults"),
        ) {
            Icon(
                Icons.Filled.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.haptics_reset_defaults), fontSize = 13.sp)
        }
    }
}

@Composable
private fun HapticTestFeelStrip(settings: KeyboardSettings) {
    val colors = MaterialTheme.colorScheme
    val palette = LocalKeyboardPalette.current
    val haptics = rememberKeyboardHapticController()

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.haptics_test_strip_label),
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurface,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HapticPreviewKeyCap(
                modifier = Modifier
                    .weight(1f)
                    .testTag("haptic_test_letter"),
                bgColor = palette.keyNormal,
                borderColor = palette.border,
                onClick = { haptics.perform(KeyHapticCategory.LETTERS, settings) },
            ) {
                Text(
                    text = "A",
                    fontFamily = DisplayFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.keyText,
                )
            }
            HapticPreviewKeyCap(
                modifier = Modifier
                    .weight(1f)
                    .testTag("haptic_test_backspace"),
                bgColor = palette.keySpecial,
                borderColor = palette.border,
                onClick = { haptics.perform(KeyHapticCategory.BACKSPACE, settings) },
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Test backspace haptic",
                    tint = palette.keyText,
                    modifier = Modifier.size(18.dp),
                )
            }
            HapticPreviewKeyCap(
                modifier = Modifier
                    .weight(1.4f)
                    .testTag("haptic_test_space"),
                bgColor = palette.keyNormal,
                borderColor = palette.border,
                onClick = { haptics.perform(KeyHapticCategory.SPACE, settings) },
            ) {
                Icon(
                    imageVector = Icons.Filled.SpaceBar,
                    contentDescription = "Test spacebar haptic",
                    tint = palette.keyText,
                    modifier = Modifier.size(18.dp),
                )
            }
            HapticPreviewKeyCap(
                modifier = Modifier
                    .weight(1.1f)
                    .testTag("haptic_test_action"),
                bgColor = colors.primary,
                borderColor = colors.primary,
                onClick = { haptics.perform(KeyHapticCategory.ACTIONS, settings) },
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                    contentDescription = "Test action key haptic",
                    tint = colors.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun HapticsNoticeBanner(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceVariant)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun HapticPreviewKeyCap(
    bgColor: androidx.compose.ui.graphics.Color,
    borderColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.dp, borderColor.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
