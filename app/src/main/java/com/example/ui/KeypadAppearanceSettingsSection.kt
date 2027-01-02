package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.KeyboardSettings
import com.example.data.KeyboardThemeMode
import com.example.data.KeyboardWidthMode
import com.example.data.SettingsRepository
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.KeyboardThemePreset
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.THEME_CONTROL_DURATION_MS
import com.example.ui.theme.animatedKeyboardGradientBackground
import com.example.ui.theme.argbToColor
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Settings section for keyboard color theme presets, one-handed width mode,
 * bottom navigation clearance, and portrait/landscape auto-adjustment.
 * Button/toolbar resizing and style presets live in [KeyboardLayoutTweaksSection].
 */
@Composable
fun KeypadAppearanceSettingsSection(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    onOpenThemeBuilder: (() -> Unit)? = null,
    onOpenSubPage: (SettingsSubPage) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    if (onOpenThemeBuilder != null) {
        val custom = settings.customTheme
        val previewStyle = custom.copy(enabled = true).toVisualStyle()
        val glowCol by animateColorAsState(
            targetValue = argbToColor(custom.glowColorArgb),
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            label = "builderCardGlow",
        )
        val borderCol by animateColorAsState(
            targetValue = argbToColor(custom.glowColorArgb).copy(alpha = if (custom.enabled) 0.9f else 0.5f),
            animationSpec = tween(durationMillis = THEME_CONTROL_DURATION_MS, easing = FastOutSlowInEasing),
            label = "builderCardBorder",
        )
        val textCol by animateColorAsState(
            targetValue = argbToColor(custom.keyTextArgb),
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            label = "builderCardText",
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .clip(RoundedCornerShape(20.dp))
                .animatedKeyboardGradientBackground(previewStyle, argbToColor(custom.gradientStartArgb))
                .border(
                    width = if (custom.enabled) 1.5.dp else 1.dp,
                    color = borderCol,
                    shape = RoundedCornerShape(20.dp),
                )
                .clickable(onClick = onOpenThemeBuilder)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("open_theme_builder_card"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(glowCol.copy(alpha = 0.22f))
                    .border(1.dp, glowCol.copy(alpha = 0.7f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = glowCol,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Advanced Theme Builder",
                    fontFamily = DisplayFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = textCol,
                )
                Text(
                    text = if (custom.enabled) {
                        "Active: ${custom.name} · ${custom.fontStyle.label} · ${custom.glowStyle.label}"
                    } else {
                        "Custom gradients, 7 local fonts & key glow effects"
                    },
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = textCol.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open Theme Builder",
                tint = textCol,
            )
        }
    }

    SectionCard(
        title = stringResource(R.string.keypad_theme_label),
        icon = Icons.Filled.AspectRatio,
    ) {
        // Theme preset swatch grid (2 rows x 4 columns)
        val presetRows = KeyboardThemePreset.entries.chunked(4)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            presetRows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowItems.forEach { preset ->
                        ThemePresetTile(
                            preset = preset,
                            selected = settings.themePreset == preset,
                            onClick = {
                                scope.launch {
                                    settingsRepository.setThemePreset(preset)
                                    val legacyMode = when (preset) {
                                        KeyboardThemePreset.AUTO -> KeyboardThemeMode.AUTO
                                        KeyboardThemePreset.PAPER -> KeyboardThemeMode.LIGHT
                                        else -> KeyboardThemeMode.DARK
                                    }
                                    settingsRepository.setThemeMode(legacyMode)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(4 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
        SubSettingNavRow(
            subPage = SettingsSubPage.THEME_POSITION,
            summaryBadge = "${settings.keyboardWidthMode.label} · Portrait ${settings.bottomExtraGapDp}dp · Landscape ${settings.landscapeBottomExtraGapDp}dp",
            onClick = { onOpenSubPage(SettingsSubPage.THEME_POSITION) },
        )
    }
}

@Composable
fun ThemePositionSubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    SectionCard(
        title = stringResource(R.string.sub_theme_position_title),
        icon = Icons.Filled.AspectRatio,
    ) {
        Text(
            text = stringResource(R.string.keypad_width_mode_label),
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurface,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KeyboardWidthMode.entries.forEach { mode ->
                OptionChip(
                    label = mode.label,
                    selected = settings.keyboardWidthMode == mode,
                    onClick = { scope.launch { settingsRepository.setKeyboardWidthMode(mode) } },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("width_mode_${mode.name.lowercase()}"),
                )
            }
        }

        KeypadIntSliderRow(
            label = "Portrait bottom clearance",
            value = settings.bottomExtraGapDp,
            range = 0..50,
            unit = "dp",
            hint = "Extra lift below keys in portrait mode only. Automatic system navigation spacing is applied first.",
            testTag = "slider_bottom_clearance",
            onValueChange = { scope.launch { settingsRepository.setBottomExtraGapDp(it) } },
        )

        KeypadIntSliderRow(
            label = "Landscape bottom clearance",
            value = settings.landscapeBottomExtraGapDp,
            range = 0..50,
            unit = "dp",
            hint = "Keep at 0 dp for full screen room in landscape games; increase only if needed.",
            testTag = "slider_landscape_bottom_clearance",
            onValueChange = { scope.launch { settingsRepository.setLandscapeBottomExtraGapDp(it) } },
        )

        ToggleRow(
            title = com.example.data.appStr(
                "keypad_landscape_auto_title",
                stringResource(R.string.keypad_landscape_auto_title),
            ),
            subtitle = com.example.data.appStr(
                "keypad_landscape_auto_subtitle",
                stringResource(R.string.keypad_landscape_auto_subtitle),
            ),
            checked = settings.landscapeAutoAdjust,
            onCheckedChange = { scope.launch { settingsRepository.setLandscapeAutoAdjust(it) } },
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = com.example.data.appStr("landscape_layout_label", "Landscape Keyboard Layout"),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = com.example.data.appStr(
                    "landscape_layout_hint",
                    "Gboard-compact folds numbers 1–0 into Q–P corners and collapses banners for maximum screen visibility.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                com.example.data.LandscapeLayoutMode.entries.forEach { mode ->
                    val labelKey = when (mode) {
                        com.example.data.LandscapeLayoutMode.COMPACT_FULL -> "landscape_mode_compact_full"
                        com.example.data.LandscapeLayoutMode.SPLIT -> "landscape_mode_split"
                        com.example.data.LandscapeLayoutMode.FOLLOW_PORTRAIT -> "landscape_mode_follow"
                    }
                    OptionChip(
                        label = com.example.data.appStr(labelKey, mode.label),
                        selected = settings.landscapeLayoutMode == mode,
                        onClick = { scope.launch { settingsRepository.setLandscapeLayoutMode(mode) } },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("landscape_layout_mode_${mode.name.lowercase()}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemePresetTile(
    preset: KeyboardThemePreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tileBg by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else colors.surfaceVariant,
        animationSpec = tween(durationMillis = THEME_CONTROL_DURATION_MS, easing = FastOutSlowInEasing),
        label = "presetTileBg",
    )
    val tileBorder by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.outlineVariant,
        animationSpec = tween(durationMillis = THEME_CONTROL_DURATION_MS, easing = FastOutSlowInEasing),
        label = "presetTileBorder",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
        animationSpec = tween(durationMillis = THEME_CONTROL_DURATION_MS, easing = FastOutSlowInEasing),
        label = "presetTileLabel",
    )
    Column(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(tileBg)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = tileBorder,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag("theme_preset_${preset.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(preset.swatchBg)
                .border(2.dp, preset.swatchPrimary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = selected,
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.6f, animationSpec = tween(180))) togetherWith
                        (fadeOut(tween(140)) + scaleOut(targetScale = 0.6f, animationSpec = tween(140)))
                },
                label = "presetTileCheck",
            ) { isSelected ->
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Selected theme",
                        tint = preset.swatchPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(preset.swatchPrimary),
                    )
                }
            }
        }
        Text(
            text = preset.label,
            fontFamily = DisplayFontFamily,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun KeypadIntSliderRow(
    label: String,
    value: Int,
    range: IntRange,
    unit: String,
    hint: String? = null,
    testTag: String,
    onValueChange: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
            )
            Text(
                text = "$value $unit",
                fontFamily = MonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary,
            )
        }
        if (hint != null) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            modifier = Modifier.testTag(testTag),
        )
    }
}
