package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.KeyboardSettings
import com.example.data.SettingsRepository
import com.example.ui.theme.CustomThemeConfig
import com.example.ui.theme.CustomThemeStarters
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.GradientDirection
import com.example.ui.theme.KeyGlowStyle
import com.example.ui.theme.KeyboardFontStyle
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.THEME_CONTROL_DURATION_MS
import com.example.ui.theme.animateKeyboardPalette
import com.example.ui.theme.animatedKeyboardGradientBackground
import com.example.ui.theme.argbToColor
import com.example.ui.theme.keyCapGlow
import com.example.ui.theme.keyboardGradientBackground
import com.example.ui.theme.rememberAnimatedKeyboardVisualStyle
import com.example.ui.theme.toHexRgb
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class ThemeBuilderTab(val label: String, val icon: ImageVector) {
    GRADIENT("Gradient", Icons.Filled.Gradient),
    FONT("Font", Icons.Filled.FontDownload),
    GLOW("Key Glow", Icons.Filled.LightMode),
    PRESETS("Presets", Icons.Filled.AutoAwesome),
}

private enum class ColorTarget(val label: String) {
    GRADIENT_START("Start Gradient Color"),
    GRADIENT_MID("Middle Gradient Color"),
    GRADIENT_END("End Gradient Color"),
    KEY_SURFACE("Normal Key Color"),
    KEY_SPECIAL("Special Key Color"),
    KEY_PRESSED("Pressed Key Color"),
    KEY_TEXT("Key Label Color"),
    GLOW_COLOR("Key Glow Color"),
}

@Composable
fun ThemeBuilderScreen(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val theme = settings.customTheme
    var activeTab by remember { mutableStateOf(ThemeBuilderTab.GRADIENT) }
    var editingColor by remember { mutableStateOf<ColorTarget?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveNameDraft by remember(theme.name) { mutableStateOf(theme.name) }
    var notice by remember { mutableStateOf<String?>(null) }

    BackHandler(onBack = onBack)

    fun updateTheme(transform: (CustomThemeConfig) -> CustomThemeConfig) {
        val next = transform(theme).copy(enabled = true)
        scope.launch { settingsRepository.setCustomTheme(next) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("theme_builder_back"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to themes")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Theme Builder",
                    fontFamily = DisplayFontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onBackground,
                )
                Text(
                    text = if (theme.enabled) "Active · ${theme.name}" else "Tap Enable or edit to activate",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = if (theme.enabled) colors.primary else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(
                checked = theme.enabled,
                onCheckedChange = { enabled ->
                    scope.launch { settingsRepository.setCustomThemeEnabled(enabled) }
                },
                modifier = Modifier.testTag("theme_builder_enable_switch"),
            )
            IconButton(
                onClick = {
                    saveNameDraft = theme.name
                    showSaveDialog = true
                },
                modifier = Modifier.testTag("theme_builder_save_btn"),
            ) {
                Icon(Icons.Filled.BookmarkAdd, contentDescription = "Save custom theme", tint = colors.primary)
            }
        }

        // Pinned Interactive Live Keyboard Preview
        LiveKeyboardThemePreview(
            config = theme.copy(enabled = true),
            boldLabels = settings.keyFontBold,
            cornerRadiusDp = settings.keyCornerRadiusDp.toFloat(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
        )

        notice?.let { msg ->
            Text(
                text = msg,
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = colors.tertiary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        // Tab Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ThemeBuilderTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val tabBg by animateColorAsState(
                    targetValue = if (selected) colors.primaryContainer else colors.surfaceVariant,
                    animationSpec = tween(durationMillis = THEME_CONTROL_DURATION_MS, easing = FastOutSlowInEasing),
                    label = "themeTabBg",
                )
                val tabBorder by animateColorAsState(
                    targetValue = if (selected) colors.primary else colors.outlineVariant,
                    animationSpec = tween(durationMillis = THEME_CONTROL_DURATION_MS, easing = FastOutSlowInEasing),
                    label = "themeTabBorder",
                )
                val tabContent by animateColorAsState(
                    targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
                    animationSpec = tween(durationMillis = THEME_CONTROL_DURATION_MS, easing = FastOutSlowInEasing),
                    label = "themeTabContent",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tabBg)
                        .border(
                            width = if (selected) 1.5.dp else 0.75.dp,
                            color = tabBorder,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable { activeTab = tab }
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                        .testTag("theme_tab_${tab.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        tint = tabContent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = tab.label,
                        fontFamily = DisplayFontFamily,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = tabContent,
                        maxLines = 1,
                    )
                }
            }
        }

        // Scrollable Builder Controls with animated tab crossfade + subtle horizontal slide
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                val forward = targetState.ordinal >= initialState.ordinal
                val enterOffset: (Int) -> Int = { if (forward) it / 14 else -it / 14 }
                val exitOffset: (Int) -> Int = { if (forward) -it / 16 else it / 16 }
                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(240, easing = FastOutSlowInEasing), enterOffset)) togetherWith
                    (fadeOut(tween(150)) +
                        slideOutHorizontally(tween(180, easing = FastOutSlowInEasing), exitOffset))
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            label = "themeBuilderTabContent",
        ) { tab ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (tab) {
                    ThemeBuilderTab.GRADIENT -> GradientTabPanel(
                        theme = theme,
                        onUpdate = ::updateTheme,
                        onPickColor = { editingColor = it },
                    )
                    ThemeBuilderTab.FONT -> FontTabPanel(
                        theme = theme,
                        bold = settings.keyFontBold,
                        onUpdate = ::updateTheme,
                        onBoldChange = { scope.launch { settingsRepository.setKeyFontBold(it) } },
                        onPickColor = { editingColor = it },
                    )
                    ThemeBuilderTab.GLOW -> KeyGlowTabPanel(
                        theme = theme,
                        onUpdate = ::updateTheme,
                        onPickColor = { editingColor = it },
                    )
                    ThemeBuilderTab.PRESETS -> PresetsTabPanel(
                        activeTheme = theme,
                        savedThemes = settings.savedCustomThemes,
                        onApply = { preset ->
                            scope.launch {
                                settingsRepository.setCustomTheme(preset.copy(enabled = true))
                                notice = "Applied \"${preset.name}\""
                            }
                        },
                        onSaveCurrent = {
                            saveNameDraft = theme.name
                            showSaveDialog = true
                        },
                        onDeleteSaved = { id ->
                            scope.launch {
                                settingsRepository.deleteCustomThemePreset(id)
                                notice = "Removed saved theme"
                            }
                        },
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    editingColor?.let { target ->
        val currentArgb = when (target) {
            ColorTarget.GRADIENT_START -> theme.gradientStartArgb
            ColorTarget.GRADIENT_MID -> theme.gradientMidArgb
            ColorTarget.GRADIENT_END -> theme.gradientEndArgb
            ColorTarget.KEY_SURFACE -> theme.keySurfaceArgb
            ColorTarget.KEY_SPECIAL -> theme.keySpecialArgb
            ColorTarget.KEY_PRESSED -> theme.keyPressedArgb
            ColorTarget.KEY_TEXT -> theme.keyTextArgb
            ColorTarget.GLOW_COLOR -> theme.glowColorArgb
        }
        ThemeColorPickerDialog(
            title = target.label,
            initialArgb = currentArgb,
            onDismiss = { editingColor = null },
            onColorSelected = { argb ->
                updateTheme { cfg ->
                    when (target) {
                        ColorTarget.GRADIENT_START -> cfg.copy(gradientStartArgb = argb)
                        ColorTarget.GRADIENT_MID -> cfg.copy(gradientMidArgb = argb)
                        ColorTarget.GRADIENT_END -> cfg.copy(gradientEndArgb = argb)
                        ColorTarget.KEY_SURFACE -> cfg.copy(keySurfaceArgb = argb)
                        ColorTarget.KEY_SPECIAL -> cfg.copy(keySpecialArgb = argb)
                        ColorTarget.KEY_PRESSED -> cfg.copy(keyPressedArgb = argb)
                        ColorTarget.KEY_TEXT -> cfg.copy(keyTextArgb = argb)
                        ColorTarget.GLOW_COLOR -> cfg.copy(glowColorArgb = argb)
                    }
                }
                editingColor = null
            },
        )
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Custom Theme", fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = saveNameDraft,
                    onValueChange = { saveNameDraft = it.take(28) },
                    label = { Text("Theme name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("theme_save_name_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = saveNameDraft.trim().ifBlank { "Custom Theme" }
                        scope.launch {
                            settingsRepository.saveCustomThemePreset(theme.copy(name = trimmed, enabled = true))
                            notice = "Saved \"$trimmed\""
                        }
                        showSaveDialog = false
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("theme_save_confirm"),
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSaveDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun LiveKeyboardThemePreview(
    config: CustomThemeConfig,
    boldLabels: Boolean,
    cornerRadiusDp: Float,
    modifier: Modifier = Modifier,
) {
    val basePalette = LocalKeyboardPalette.current
    val targetPalette = remember(config, basePalette) { config.toKeyboardPalette(basePalette) }
    val targetStyle = remember(config) { config.toVisualStyle() }
    val previewPalette = animateKeyboardPalette(target = targetPalette, durationMillis = 360)
    val previewStyle = rememberAnimatedKeyboardVisualStyle(
        target = targetStyle,
        fallbackColor = targetPalette.trayBackground,
        durationMillis = 360,
    )
    val corner = cornerRadiusDp.coerceIn(4f, 16f).dp
    val weight = if (boldLabels) FontWeight.Bold else FontWeight.Medium

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, previewPalette.border.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            .animatedKeyboardGradientBackground(previewStyle, previewPalette.trayBackground, durationMillis = 380)
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .testTag("theme_builder_live_preview"),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Mini suggestion strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(previewPalette.toolbarBackground.copy(alpha = 0.4f))
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf("Hello", "Theme", "Preview").forEach { word ->
                Text(
                    text = word,
                    fontFamily = previewStyle.fontFamily,
                    fontSize = 10.sp,
                    letterSpacing = previewStyle.letterSpacingSp.sp,
                    color = previewPalette.keyText.copy(alpha = 0.85f),
                )
            }
        }
        // Interactive mini QWERTY row 1
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P").forEach { ch ->
                PreviewKeyCap(
                    label = ch,
                    palette = previewPalette,
                    style = previewStyle,
                    corner = corner,
                    fontWeight = weight,
                    modifier = Modifier.weight(1f).height(34.dp),
                )
            }
        }
        // Interactive mini QWERTY row 2
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf("A", "S", "D", "F", "G", "H", "J", "K", "L").forEach { ch ->
                PreviewKeyCap(
                    label = ch,
                    palette = previewPalette,
                    style = previewStyle,
                    corner = corner,
                    fontWeight = weight,
                    modifier = Modifier.weight(1f).height(34.dp),
                )
            }
        }
        // Bottom row preview
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PreviewKeyCap(
                label = "?123",
                palette = previewPalette,
                style = previewStyle,
                corner = corner,
                fontWeight = FontWeight.SemiBold,
                isSpecial = true,
                modifier = Modifier.weight(1.4f).height(32.dp),
            )
            PreviewKeyCap(
                label = "KeyScribe",
                palette = previewPalette,
                style = previewStyle,
                corner = corner,
                fontWeight = weight,
                modifier = Modifier.weight(4.2f).height(32.dp),
            )
            PreviewKeyCap(
                label = "Go",
                palette = previewPalette,
                style = previewStyle,
                corner = corner,
                fontWeight = FontWeight.Bold,
                isAccent = true,
                modifier = Modifier.weight(1.6f).height(32.dp),
            )
        }
    }
}

@Composable
private fun PreviewKeyCap(
    label: String,
    palette: com.example.ui.theme.KeyboardPalette,
    style: com.example.ui.theme.KeyboardVisualStyle,
    corner: androidx.compose.ui.unit.Dp,
    fontWeight: FontWeight,
    isSpecial: Boolean = false,
    isAccent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = when {
            pressed -> palette.keyPressed
            isAccent -> palette.accent.copy(alpha = 0.28f)
            isSpecial -> palette.keySpecial
            else -> palette.keyNormal
        },
        animationSpec = tween(durationMillis = if (pressed) 45 else 180),
        label = "previewKeyBg",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                val s = if (pressed) 0.93f else 1f
                scaleX = s
                scaleY = s
            }
            .keyCapGlow(style = style, cornerRadius = corner, pressed = pressed, isAccentKey = isAccent)
            .clip(RoundedCornerShape(corner))
            .background(bg)
            .border(0.75.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(corner))
            .clickable(interactionSource = interactionSource, indication = null, onClick = {}),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = style.fontFamily,
            fontSize = if (label.length > 2) 10.sp else 13.sp,
            letterSpacing = style.letterSpacingSp.sp,
            fontWeight = fontWeight,
            color = if (isAccent) palette.accent else palette.keyText,
            maxLines = 1,
        )
    }
}

@Composable
private fun GradientTabPanel(
    theme: CustomThemeConfig,
    onUpdate: ((CustomThemeConfig) -> CustomThemeConfig) -> Unit,
    onPickColor: (ColorTarget) -> Unit,
) {
    SectionCard(title = "Background Gradient", icon = Icons.Filled.Gradient) {
        ToggleRow(
            title = "Enable gradient background",
            subtitle = "Blend 2 or 3 colors behind keys & toolbars",
            checked = theme.gradientEnabled,
            onCheckedChange = { onUpdate { c -> c.copy(gradientEnabled = it) } },
        )
        if (theme.gradientEnabled) {
            ToggleRow(
                title = "Use 3rd middle color stop",
                subtitle = "Adds deeper mid-tone transitions",
                checked = theme.useMidStop,
                onCheckedChange = { onUpdate { c -> c.copy(useMidStop = it) } },
            )
            ColorSwatchRow("Start color", theme.gradientStartArgb, "pick_grad_start") {
                onPickColor(ColorTarget.GRADIENT_START)
            }
            if (theme.useMidStop) {
                ColorSwatchRow("Middle color", theme.gradientMidArgb, "pick_grad_mid") {
                    onPickColor(ColorTarget.GRADIENT_MID)
                }
            }
            ColorSwatchRow("End color", theme.gradientEndArgb, "pick_grad_end") {
                onPickColor(ColorTarget.GRADIENT_END)
            }
            Text("Gradient direction", style = MaterialTheme.typography.titleSmall)
            val rows = GradientDirection.entries.chunked(3)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowItems.forEach { dir ->
                            OptionChip(
                                label = dir.label,
                                selected = theme.gradientDirection == dir,
                                onClick = { onUpdate { c -> c.copy(gradientDirection = dir) } },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("grad_dir_${dir.name.lowercase()}"),
                            )
                        }
                    }
                }
            }
        } else {
            ColorSwatchRow("Solid background color", theme.gradientStartArgb, "pick_grad_start") {
                onPickColor(ColorTarget.GRADIENT_START)
            }
        }
    }
}

@Composable
private fun FontTabPanel(
    theme: CustomThemeConfig,
    bold: Boolean,
    onUpdate: ((CustomThemeConfig) -> CustomThemeConfig) -> Unit,
    onBoldChange: (Boolean) -> Unit,
    onPickColor: (ColorTarget) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    SectionCard(title = "Keyboard Typography", icon = Icons.Filled.FontDownload) {
        Text(
            text = "All 7 Google Fonts are bundled locally and work 100% offline.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        val rows = KeyboardFontStyle.entries.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowItems.forEach { font ->
                        val selected = theme.fontStyle == font
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 58.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
                                .border(
                                    width = if (selected) 1.5.dp else 0.75.dp,
                                    color = if (selected) colors.primary else colors.outlineVariant,
                                    shape = RoundedCornerShape(14.dp),
                                )
                                .clickable { onUpdate { c -> c.copy(fontStyle = font) } }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("font_style_${font.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = font.sampleGlyph,
                                fontFamily = font.fontFamily(),
                                fontSize = 20.sp,
                                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) colors.primary else colors.onSurface,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = font.label,
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) colors.primary else colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = font.styleHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
        ToggleRow(
            title = "Bold key labels",
            subtitle = "Crisper contrast across all fonts",
            checked = bold,
            onCheckedChange = onBoldChange,
        )
        LabeledFloatSlider(
            label = "Letter spacing",
            value = theme.letterSpacingSp,
            range = -0.5f..2.5f,
            valueText = String.format("%.1f sp", theme.letterSpacingSp),
            testTag = "slider_letter_spacing",
            onValueChange = { next -> onUpdate { c -> c.copy(letterSpacingSp = next) } },
        )
        ColorSwatchRow("Key label color", theme.keyTextArgb, "pick_key_text") {
            onPickColor(ColorTarget.KEY_TEXT)
        }
    }
}

@Composable
private fun KeyGlowTabPanel(
    theme: CustomThemeConfig,
    onUpdate: ((CustomThemeConfig) -> CustomThemeConfig) -> Unit,
    onPickColor: (ColorTarget) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    SectionCard(title = "Key Glow & Keycaps", icon = Icons.Filled.LightMode) {
        val rows = KeyGlowStyle.entries.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowItems.forEach { style ->
                        val selected = theme.glowStyle == style
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 60.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
                                .border(
                                    width = if (selected) 1.5.dp else 0.75.dp,
                                    color = if (selected) colors.primary else colors.outlineVariant,
                                    shape = RoundedCornerShape(14.dp),
                                )
                                .clickable { onUpdate { c -> c.copy(glowStyle = style) } }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("glow_style_${style.name.lowercase()}"),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = style.label,
                                fontFamily = DisplayFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) colors.primary else colors.onSurface,
                            )
                            Text(
                                text = style.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        ColorSwatchRow("Glow color", theme.glowColorArgb, "pick_glow_color") {
            onPickColor(ColorTarget.GLOW_COLOR)
        }
        LabeledFloatSlider(
            label = "Glow intensity",
            value = theme.glowIntensity,
            range = 0f..1f,
            valueText = "${(theme.glowIntensity * 100).roundToInt()}%",
            testTag = "slider_glow_intensity",
            onValueChange = { next -> onUpdate { c -> c.copy(glowIntensity = next) } },
        )
        LabeledFloatSlider(
            label = "Glow spread",
            value = theme.glowRadiusDp,
            range = 2f..24f,
            valueText = "${theme.glowRadiusDp.roundToInt()} dp",
            testTag = "slider_glow_radius",
            onValueChange = { next -> onUpdate { c -> c.copy(glowRadiusDp = next) } },
        )
        LabeledFloatSlider(
            label = "Keycap opacity (glass effect)",
            value = theme.keyOpacity,
            range = 0.25f..1f,
            valueText = "${(theme.keyOpacity * 100).roundToInt()}%",
            testTag = "slider_key_opacity",
            onValueChange = { next -> onUpdate { c -> c.copy(keyOpacity = next) } },
        )
        ColorSwatchRow("Normal key color", theme.keySurfaceArgb, "pick_key_surface") {
            onPickColor(ColorTarget.KEY_SURFACE)
        }
        ColorSwatchRow("Special key color", theme.keySpecialArgb, "pick_key_special") {
            onPickColor(ColorTarget.KEY_SPECIAL)
        }
        ColorSwatchRow("Pressed key color", theme.keyPressedArgb, "pick_key_pressed") {
            onPickColor(ColorTarget.KEY_PRESSED)
        }
    }
}

@Composable
private fun PresetsTabPanel(
    activeTheme: CustomThemeConfig,
    savedThemes: List<CustomThemeConfig>,
    onApply: (CustomThemeConfig) -> Unit,
    onSaveCurrent: () -> Unit,
    onDeleteSaved: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    SectionCard(title = "Starter Recipes", icon = Icons.Filled.AutoAwesome) {
        val rows = CustomThemeStarters.ALL.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowItems.forEach { starter ->
                        ThemeMiniCard(
                            theme = starter,
                            selected = activeTheme.enabled && activeTheme.id == starter.id,
                            onClick = { onApply(starter) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    SectionCard(title = "Your Saved Themes (${savedThemes.size})", icon = Icons.Filled.BookmarkAdd) {
        OutlinedButton(
            onClick = onSaveCurrent,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("theme_save_current_cta"),
        ) {
            Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Save Current Theme")
        }
        if (savedThemes.isEmpty()) {
            Text(
                text = "Customize a gradient, font, or glow and tap Save to build your own library.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        } else {
            savedThemes.forEach { saved ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceVariant)
                        .border(
                            1.dp,
                            if (activeTheme.id == saved.id && activeTheme.enabled) colors.primary else colors.outlineVariant,
                            RoundedCornerShape(14.dp),
                        )
                        .clickable { onApply(saved) }
                        .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .keyboardGradientBackground(saved.toVisualStyle(), argbToColor(saved.gradientStartArgb))
                            .border(1.5.dp, argbToColor(saved.glowColorArgb), RoundedCornerShape(10.dp)),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = saved.name,
                            fontFamily = DisplayFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${saved.fontStyle.label} · ${saved.glowStyle.label}",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onDeleteSaved(saved.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete ${saved.name}", tint = colors.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeMiniCard(
    theme: CustomThemeConfig,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = remember(theme) { theme.toVisualStyle() }
    val borderCol by animateColorAsState(
        targetValue = if (selected) argbToColor(theme.glowColorArgb) else argbToColor(theme.glowColorArgb).copy(alpha = 0.45f),
        animationSpec = tween(durationMillis = THEME_CONTROL_DURATION_MS, easing = FastOutSlowInEasing),
        label = "starterBorder",
    )
    Box(
        modifier = modifier
            .heightIn(min = 78.dp)
            .clip(RoundedCornerShape(14.dp))
            .keyboardGradientBackground(style, argbToColor(theme.gradientStartArgb))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = borderCol,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(10.dp)
            .testTag("starter_theme_${theme.id}"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = theme.fontStyle.sampleGlyph,
                    fontFamily = theme.fontStyle.fontFamily(),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = argbToColor(theme.keyTextArgb),
                )
                AnimatedContent(
                    targetState = selected,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.5f, animationSpec = tween(180))) togetherWith
                            (fadeOut(tween(120)) + scaleOut(targetScale = 0.5f, animationSpec = tween(120)))
                    },
                    label = "starterCheck",
                ) { isSelected ->
                    if (isSelected) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = "Active",
                            tint = argbToColor(theme.glowColorArgb),
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Spacer(modifier = Modifier.size(16.dp))
                    }
                }
            }
            Text(
                text = theme.name,
                fontFamily = DisplayFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = argbToColor(theme.keyTextArgb),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = theme.glowStyle.label,
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = argbToColor(theme.glowColorArgb),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ColorSwatchRow(
    label: String,
    argb: Long,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceVariant)
            .border(0.75.dp, colors.outlineVariant, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = argb.toHexRgb(),
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = colors.onSurfaceVariant,
            )
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(argbToColor(argb))
                    .border(1.5.dp, colors.outline, CircleShape),
            )
        }
    }
}

@Composable
private fun LabeledFloatSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    testTag: String,
    onValueChange: (Float) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            Text(
                text = valueText,
                fontFamily = MonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.testTag(testTag),
        )
    }
}
