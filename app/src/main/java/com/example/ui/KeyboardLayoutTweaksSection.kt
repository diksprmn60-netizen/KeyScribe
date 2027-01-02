package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.KeyboardLayoutMode
import com.example.data.KeyboardSettings
import com.example.data.KeyboardStylePreset
import com.example.data.SettingsRepository
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Dedicated Settings section for tweaking keyboard layout mode, resizing buttons and
 * toolbar bars live, and switching between familiar keyboard style presets
 * (KeyScribe, Samsung, Google, iOS, Fleksy, plus auto-detected Custom).
 */
@Composable
fun KeyboardLayoutTweaksSection(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    onOpenSubPage: (SettingsSubPage) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    SectionCard(
        title = stringResource(R.string.layout_tweaks_section_title),
        icon = Icons.Filled.Tune,
    ) {
        // Active preset header row + pill badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.layout_style_presets_label),
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
            )
            val isCustom = settings.stylePreset == KeyboardStylePreset.CUSTOM
            val badgeBg by animateColorAsState(
                targetValue = if (isCustom) colors.secondaryContainer else colors.primaryContainer,
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                label = "styleBadgeBg",
            )
            val badgeBorder by animateColorAsState(
                targetValue = if (isCustom) colors.secondary else colors.primary,
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                label = "styleBadgeBorder",
            )
            val badgeText by animateColorAsState(
                targetValue = if (isCustom) colors.onSecondaryContainer else colors.onPrimaryContainer,
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                label = "styleBadgeText",
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(badgeBg)
                    .border(
                        1.dp,
                        badgeBorder,
                        RoundedCornerShape(999.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 3.dp)
                    .testTag("active_style_preset_badge"),
            ) {
                Text(
                    text = settings.stylePreset.label,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeText,
                )
            }
        }

        // Selectable keyboard style presets grid (2 columns)
        val presetRows = KeyboardStylePreset.SELECTABLE_PRESETS.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            presetRows.forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowPresets.forEach { preset ->
                        StylePresetCard(
                            preset = preset,
                            selected = settings.stylePreset == preset,
                            onClick = { scope.launch { settingsRepository.applyStylePreset(preset) } },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowPresets.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Live scaled mini keyboard preview synced to active theme palette & sliders
        LiveMiniKeyboardPreview(settings = settings)

        // Layout Mode selector (Standard / Split / Floating)
        Text(
            text = stringResource(R.string.layout_mode_label),
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurface,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KeyboardLayoutMode.entries.forEach { mode ->
                OptionChip(
                    label = mode.label,
                    selected = settings.layoutMode == mode,
                    onClick = { scope.launch { settingsRepository.setLayoutMode(mode) } },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("layout_mode_${mode.name.lowercase()}"),
                )
            }
        }

        // Landscape Layout Mode selector (Gboard Full Compact / Split 4-Row / Follow Portrait)
        Text(
            text = com.example.data.appStr("landscape_layout_label", "Landscape Keyboard Layout"),
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurface,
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
                        .testTag("tweaks_landscape_mode_${mode.name.lowercase()}"),
                )
            }
        }

        HorizontalDivider(color = colors.outlineVariant)

        Text(
            text = stringResource(R.string.settings_subpages_section_title),
            fontFamily = DisplayFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.primary,
        )
        SubSettingNavRow(
            subPage = SettingsSubPage.STYLE_LAYOUT_STUDIO,
            summaryBadge = "${settings.keyHeightDp}dp port · ${settings.landscapeKeyHeightDp}dp land",
            onClick = { onOpenSubPage(SettingsSubPage.STYLE_LAYOUT_STUDIO) },
        )
        SubSettingNavRow(
            subPage = SettingsSubPage.STYLE_TOOLBAR_STRIP,
            summaryBadge = "${settings.toolbarHeightDp}dp bar · ${settings.toolbarIconSizeDp}dp icon · ${settings.predictionBarHeightDp}dp strip",
            onClick = { onOpenSubPage(SettingsSubPage.STYLE_TOOLBAR_STRIP) },
        )
        SubSettingNavRow(
            subPage = SettingsSubPage.STYLE_KEYS_SPACING,
            summaryBadge = "${settings.keyboardWidthPercent}% width · ${settings.keyHeightDp}dp key · ${settings.keyFontSizeSp}sp",
            onClick = { onOpenSubPage(SettingsSubPage.STYLE_KEYS_SPACING) },
        )

        OutlinedButton(
            onClick = { scope.launch { settingsRepository.resetKeypadSizeAndLayout() } },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("settings_reset_layout_tweaks"),
        ) {
            Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.size(6.dp))
            Text(stringResource(R.string.layout_reset_tweaks), fontSize = 12.sp)
        }
    }
}

@Composable
fun StyleToolbarStripSubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
) {
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LiveMiniKeyboardPreview(settings = settings)
        SectionCard(
            title = stringResource(R.string.layout_toolbar_sizing_label),
            icon = Icons.Filled.ViewAgenda,
        ) {
            LayoutIntSliderRow(
                label = "Toolbar height",
                value = settings.toolbarHeightDp,
                range = 28..76,
                unit = "dp",
                testTag = "slider_toolbar_height",
                onValueChange = { scope.launch { settingsRepository.setToolbarHeightDp(it) } },
            )
            LayoutIntSliderRow(
                label = "Toolbar icon size",
                value = settings.toolbarIconSizeDp,
                range = 12..32,
                unit = "dp",
                testTag = "slider_toolbar_icon_size",
                onValueChange = { scope.launch { settingsRepository.setToolbarIconSizeDp(it) } },
            )
            LayoutIntSliderRow(
                label = "Prediction bar height",
                value = settings.predictionBarHeightDp,
                range = 24..64,
                unit = "dp",
                testTag = "slider_prediction_bar_height",
                onValueChange = { scope.launch { settingsRepository.setPredictionBarHeightDp(it) } },
            )
        }
    }
}

@Composable
fun StyleKeysGeometrySubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
) {
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LiveMiniKeyboardPreview(settings = settings)
        SectionCard(
            title = stringResource(R.string.layout_button_sizing_label),
            icon = Icons.Filled.Tune,
        ) {
            LayoutIntSliderRow(
                label = "Keyboard pad width",
                value = settings.keyboardWidthPercent,
                range = 70..100,
                unit = "%",
                testTag = "slider_keyboard_width",
                onValueChange = { scope.launch { settingsRepository.setKeyboardWidthPercent(it) } },
            )
            LayoutIntSliderRow(
                label = "Key height",
                value = settings.keyHeightDp,
                range = 32..80,
                unit = "dp",
                testTag = "slider_key_height",
                onValueChange = { scope.launch { settingsRepository.setKeyHeightDp(it) } },
            )
            LayoutIntSliderRow(
                label = "Bottom row scale",
                value = settings.bottomRowScalePercent,
                range = 85..120,
                unit = "%",
                testTag = "slider_bottom_row_scale",
                onValueChange = { scope.launch { settingsRepository.setBottomRowScalePercent(it) } },
            )
            LayoutIntSliderRow(
                label = "Key font size",
                value = settings.keyFontSizeSp,
                range = 13..26,
                unit = "sp",
                testTag = "slider_key_font",
                onValueChange = { scope.launch { settingsRepository.setKeyFontSizeSp(it) } },
            )
            LayoutIntSliderRow(
                label = "Button horizontal gap",
                value = settings.keyGapDp,
                range = 2..12,
                unit = "dp",
                testTag = "slider_key_gap",
                onValueChange = { scope.launch { settingsRepository.setKeyGapDp(it) } },
            )
            LayoutIntSliderRow(
                label = "Row vertical gap",
                value = settings.keyRowGapDp,
                range = 2..12,
                unit = "dp",
                testTag = "slider_key_row_gap",
                onValueChange = { scope.launch { settingsRepository.setKeyRowGapDp(it) } },
            )
            LayoutIntSliderRow(
                label = "Corner radius",
                value = settings.keyCornerRadiusDp,
                range = 4..16,
                unit = "dp",
                testTag = "slider_key_radius",
                onValueChange = { scope.launch { settingsRepository.setKeyCornerRadiusDp(it) } },
            )

            ToggleRow(
                title = stringResource(R.string.layout_show_number_row_title),
                subtitle = stringResource(R.string.layout_show_number_row_subtitle),
                checked = settings.showNumberRow,
                onCheckedChange = { scope.launch { settingsRepository.setShowNumberRow(it) } },
            )

            ToggleRow(
                title = stringResource(R.string.layout_bold_keys_title),
                subtitle = stringResource(R.string.layout_bold_keys_subtitle),
                checked = settings.keyFontBold,
                onCheckedChange = { scope.launch { settingsRepository.setKeyFontBold(it) } },
            )

            OutlinedButton(
                onClick = { scope.launch { settingsRepository.resetKeypadSizeAndLayout() } },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_reset_layout_tweaks"),
            ) {
                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text(stringResource(R.string.layout_reset_tweaks), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun StylePresetCard(
    preset: KeyboardStylePreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val icon: ImageVector = when (preset) {
        KeyboardStylePreset.KEYSCRIBE -> Icons.Filled.AutoAwesome
        KeyboardStylePreset.SAMSUNG -> Icons.Filled.GridView
        KeyboardStylePreset.GOOGLE -> Icons.Filled.Keyboard
        KeyboardStylePreset.IOS -> Icons.Filled.Smartphone
        KeyboardStylePreset.FLEKSY -> Icons.Filled.Speed
        KeyboardStylePreset.LARGE_THUMB -> Icons.Filled.TouchApp
        KeyboardStylePreset.T9 -> Icons.Filled.Dialpad
        KeyboardStylePreset.CUSTOM -> Icons.Filled.ViewAgenda
    }

    Row(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) colors.primary else colors.outlineVariant,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp)
            .testTag("style_preset_${preset.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (selected) colors.primary else colors.surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (selected) Icons.Filled.Check else icon,
                contentDescription = preset.label,
                tint = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = preset.label,
                fontFamily = DisplayFontFamily,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = preset.subtitle,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                color = if (selected) colors.onPrimaryContainer.copy(alpha = 0.85f) else colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LiveMiniKeyboardPreview(settings: KeyboardSettings) {
    val palette = LocalKeyboardPalette.current
    val scale = 0.56f
    val previewToolbarHeight = (settings.toolbarHeightDp.coerceIn(28, 76) * scale).dp
    val previewIconSize = (settings.toolbarIconSizeDp.coerceIn(12, 32) * 0.72f).dp
    val previewPredHeight = (settings.predictionBarHeightDp.coerceIn(24, 64) * scale).dp
    val previewKeyHeight = (settings.keyHeightDp.coerceIn(32, 80) * scale).dp
    val previewBottomHeight = (
        settings.keyHeightDp.coerceIn(32, 80) *
            settings.bottomRowScalePercent.coerceIn(85, 120) / 100f * scale
        ).dp
    val previewKeyGap = (settings.keyGapDp.coerceIn(2, 12) * 0.75f).coerceAtLeast(1.5f).dp
    val previewRowGap = (settings.keyRowGapDp.coerceIn(2, 12) * 0.75f).coerceAtLeast(1.5f).dp
    val previewRadius = (settings.keyCornerRadiusDp.coerceIn(4, 16) * 0.65f).dp
    val previewFontSize = (settings.keyFontSizeSp.coerceIn(13, 26) * 0.58f).sp
    val keyWeight = if (settings.keyFontBold) FontWeight.Bold else FontWeight.Medium
    val keyShape = RoundedCornerShape(previewRadius)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.trayBackground)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .testTag("live_layout_preview"),
    ) {
        // Preview toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(previewToolbarHeight)
                .background(palette.toolbarBackground)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val toolbarIcons = listOf(
                Icons.Filled.Keyboard,
                Icons.Filled.SentimentSatisfiedAlt,
                Icons.Filled.ContentPaste,
                Icons.Filled.Mic,
                Icons.Filled.AutoAwesome,
            )
            toolbarIcons.forEachIndexed { index, icon ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (index == 0) palette.accent.copy(alpha = 0.2f) else palette.toolbarBackground)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (index == 0) palette.accent else palette.keySubText,
                        modifier = Modifier.size(previewIconSize),
                    )
                }
            }
        }

        // Preview prediction strip
        if (settings.showPredictionBar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(previewPredHeight)
                    .background(palette.toolbarBackground.copy(alpha = 0.72f))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                listOf("hello", "thanks", "tomorrow").forEachIndexed { idx, word ->
                    Text(
                        text = word,
                        fontSize = 10.sp,
                        fontWeight = if (idx == 1) FontWeight.Bold else FontWeight.Normal,
                        color = if (idx == 1) palette.accent else palette.keyText.copy(alpha = 0.85f),
                        maxLines = 1,
                    )
                }
            }
        }

        // Preview key grid (renders authentic 3x4 T9 pad when T9 preset is active)
        Column(
            modifier = Modifier
                .fillMaxWidth(settings.keyboardWidthPercent.coerceIn(70, 100) / 100f)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(previewRowGap),
        ) {
            if (settings.stylePreset == KeyboardStylePreset.T9) {
                val t9Rows = listOf(
                    listOf("1" to ".,?", "2" to "ABC", "3" to "DEF"),
                    listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
                    listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
                    listOf("*" to "+()", "0" to "␣", "#" to "#&="),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(previewKeyGap),
                ) {
                    Column(
                        modifier = Modifier.weight(3.2f),
                        verticalArrangement = Arrangement.spacedBy(previewRowGap),
                    ) {
                        t9Rows.forEachIndexed { rowIdx, rowItems ->
                            val rHeight = if (rowIdx == 3) previewBottomHeight else (previewKeyHeight * 0.85f).coerceAtLeast(18.dp)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(previewKeyGap),
                            ) {
                                rowItems.forEach { (num, letters) ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(rHeight)
                                            .clip(keyShape)
                                            .background(palette.keyNormal),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = num,
                                                fontSize = previewFontSize,
                                                fontWeight = keyWeight,
                                                color = palette.keyText,
                                                lineHeight = (previewFontSize.value + 1f).sp,
                                            )
                                            Text(
                                                text = letters,
                                                fontSize = 6.5.sp,
                                                color = palette.keySubText,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(previewRowGap),
                    ) {
                        val railKeyH = (previewKeyHeight * 0.85f).coerceAtLeast(18.dp)
                        listOf("⌫", "Abc", "␣").forEach { lbl ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(railKeyH)
                                    .clip(keyShape)
                                    .background(palette.keySpecial),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(lbl, fontSize = 9.sp, color = palette.keyText, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(previewBottomHeight)
                                .clip(keyShape)
                                .background(palette.accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                                contentDescription = null,
                                tint = palette.trayBackground,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                }
            } else {
                if (settings.showNumberRow) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(previewKeyGap),
                ) {
                    listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").forEach { d ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height((previewKeyHeight * 0.76f).coerceAtLeast(15.dp))
                                .clip(keyShape)
                                .background(palette.keySpecial),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = d,
                                fontSize = (previewFontSize.value * 0.85f).sp,
                                fontWeight = keyWeight,
                                color = palette.keySubText,
                            )
                        }
                    }
                }
            }

            // Sample QWERTY rows (with subtle center split gap when layoutMode == SPLIT)
            val splitSpacer = settings.layoutMode == KeyboardLayoutMode.SPLIT
            PreviewLetterRow(
                left = listOf("Q", "W", "E", "R", "T"),
                right = listOf("Y", "U", "I", "O", "P"),
                keyHeight = previewKeyHeight,
                keyGap = previewKeyGap,
                keyShape = keyShape,
                fontSize = previewFontSize,
                fontWeight = keyWeight,
                splitCenter = splitSpacer,
            )
            PreviewLetterRow(
                left = listOf("A", "S", "D", "F"),
                right = listOf("G", "H", "J", "K", "L"),
                keyHeight = previewKeyHeight,
                keyGap = previewKeyGap,
                keyShape = keyShape,
                fontSize = previewFontSize,
                fontWeight = keyWeight,
                splitCenter = splitSpacer,
            )

            // Bottom action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(previewKeyGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1.3f)
                        .height(previewBottomHeight)
                        .clip(keyShape)
                        .background(palette.keySpecial),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "?123",
                        fontSize = (previewFontSize.value * 0.82f).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.keyText,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(3.8f)
                        .height(previewBottomHeight)
                        .clip(keyShape)
                        .background(palette.keyNormal)
                        .border(0.5.dp, palette.border, keyShape),
                    contentAlignment = Alignment.Center,
                ) {
                    val spaceLabel = settings.stylePreset.spacebarLabel
                    if (spaceLabel.isNotBlank()) {
                        Text(
                            text = spaceLabel,
                            fontSize = 8.5.sp,
                            color = palette.keySubText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1.1f)
                        .height(previewBottomHeight)
                        .clip(keyShape)
                        .background(palette.keySpecial),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = null,
                        tint = palette.keyText,
                        modifier = Modifier.size(12.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1.25f)
                        .height(previewBottomHeight)
                        .clip(keyShape)
                        .background(palette.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                        contentDescription = null,
                        tint = palette.trayBackground,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun PreviewLetterRow(
    left: List<String>,
    right: List<String>,
    keyHeight: androidx.compose.ui.unit.Dp,
    keyGap: androidx.compose.ui.unit.Dp,
    keyShape: RoundedCornerShape,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight,
    splitCenter: Boolean,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(keyGap),
    ) {
        left.forEach { label ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(keyHeight)
                    .clip(keyShape)
                    .background(palette.keyNormal),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = label, fontSize = fontSize, fontWeight = fontWeight, color = palette.keyText)
            }
        }
        if (splitCenter) {
            Spacer(modifier = Modifier.weight(0.9f))
        }
        right.forEach { label ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(keyHeight)
                    .clip(keyShape)
                    .background(palette.keyNormal),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = label, fontSize = fontSize, fontWeight = fontWeight, color = palette.keyText)
            }
        }
    }
}

@Composable
private fun LayoutIntSliderRow(
    label: String,
    value: Int,
    range: IntRange,
    unit: String,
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
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            modifier = Modifier.testTag(testTag),
        )
    }
}
