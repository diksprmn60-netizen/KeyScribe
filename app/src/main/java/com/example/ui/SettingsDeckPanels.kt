package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewQuilt
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ClipboardPrompterPosition
import com.example.data.KeyboardSettings
import com.example.data.SettingsRepository
import com.example.data.UpdateCenterRepository
import com.example.expression.ExpressionCategory
import com.example.expression.ExpressionPackCatalog
import com.example.expression.ExpressionPackRepository
import com.example.expression.ExpressionPackState
import com.example.text.TextShortcutsRepository
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Organized card-deck categories so Settings feels calm, scannable, and focused.
 */
enum class SettingsDeck(
    val title: String,
    val shortLabel: String,
    val description: String,
    val icon: ImageVector,
) {
    SETUP("Setup & Privacy", "Setup", "Enable keyboard, mic & incognito", Icons.Filled.Keyboard),
    STYLE("Layout & Style", "Layout", "Presets, T9 nine-key & button sizing", Icons.Filled.Tune),
    THEME("Themes & Width", "Themes", "Palettes, one-handed & landscape", Icons.Filled.Palette),
    TYPING("Typing & AI", "Typing", "Predictions, shortcuts, trackpad & AI", Icons.Filled.AutoAwesome),
    HAPTICS("Haptics", "Haptics", "Per-key vibration intensity & test pad", Icons.Filled.Vibration),
    TOOLBAR("Toolbar & Packs", "Toolbar", "Buttons, tabs & 44 expression packs", Icons.AutoMirrored.Filled.ViewQuilt),
    VOICE("Voice & Mini", "Voice", "Dictation, languages & Dynamic Island", Icons.Filled.Mic),
    STORAGE("Storage & Updates", "Storage", "Vault cap, backup & offline models", Icons.Filled.Storage),
}

@Composable
internal fun SetupAndPrivacyDeckPanel(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    isImeEnabled: Boolean,
    isImeSelected: Boolean,
    hasMicPermission: Boolean,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
    onRequestMic: () -> Unit,
    scope: CoroutineScope,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "System Keyboard Setup", icon = Icons.Filled.Keyboard) {
            SetupStepRow(
                step = "1",
                title = "Enable KeyScribe",
                subtitle = if (isImeEnabled) "Enabled in Android Input Settings" else "Turn on KeyScribe AI Keyboard",
                done = isImeEnabled,
                buttonLabel = if (isImeEnabled) "Done" else "Open",
                onAction = onOpenImeSettings,
                testTag = "settings_enable_ime",
            )
            SetupStepRow(
                step = "2",
                title = "Select Active Keyboard",
                subtitle = if (isImeSelected) "KeyScribe is your default keyboard" else "Choose KeyScribe in the picker",
                done = isImeSelected,
                buttonLabel = if (isImeSelected) "Active" else "Select",
                onAction = onShowImePicker,
                testTag = "settings_select_ime",
            )
            SetupStepRow(
                step = "3",
                title = "Microphone Access",
                subtitle = if (hasMicPermission) "Granted for offline voice dictation" else "Needed for voice-to-text",
                done = hasMicPermission,
                buttonLabel = if (hasMicPermission) "Ready" else "Allow",
                onAction = onRequestMic,
                testTag = "settings_grant_mic",
            )
        }

        AppLanguageSelectorCard(
            settings = settings,
            settingsRepository = settingsRepository,
        )

        SectionCard(title = "Privacy & Security", icon = Icons.Filled.Lock) {
            ToggleRow(
                title = "Incognito mode",
                subtitle = "Pause saving history entries on this device",
                checked = settings.incognitoMode,
                onCheckedChange = { scope.launch { settingsRepository.setIncognitoMode(it) } },
            )
            Text(
                text = "Password fields always auto-disable AI tools, voice dictation, and history logging.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun TypingAndAiDeckPanel(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    updateCenter: UpdateCenterRepository,
    onOpenSubPage: (SettingsSubPage) -> Unit,
    scope: CoroutineScope,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Quick Typing Controls", icon = Icons.Filled.AutoAwesome) {
            ToggleRow(
                title = stringResource(R.string.prediction_bar_title),
                subtitle = stringResource(R.string.prediction_bar_subtitle),
                checked = settings.showPredictionBar,
                onCheckedChange = { scope.launch { settingsRepository.setShowPredictionBar(it) } },
            )
            ToggleRow(
                title = stringResource(R.string.autocorrect_highlight_title),
                subtitle = stringResource(R.string.autocorrect_highlight_subtitle),
                checked = settings.autocorrectEnabled,
                onCheckedChange = { scope.launch { settingsRepository.setAutocorrectEnabled(it) } },
            )
            ToggleRow(
                title = "Online AI (Optional)",
                subtitle = "Enables cloud Gemini math solver, doc cleanup & scan layout",
                checked = settings.onlineAiEnabled,
                onCheckedChange = { enabled ->
                    scope.launch {
                        settingsRepository.setOnlineAiEnabled(enabled)
                        updateCenter.checkAllUpdates(enabled, settings.updateFeedUrl, settings.handwritingLanguageTag)
                    }
                },
            )
        }

        SectionCard(title = stringResource(R.string.settings_subpages_section_title), icon = Icons.Filled.Tune) {
            SubSettingNavRow(
                subPage = SettingsSubPage.TYPING_LANGUAGES_AUTOCORRECT,
                summaryBadge = "${settings.appLanguage.shortBadge} UI · ${settings.activeLanguages.size} active langs",
                onClick = { onOpenSubPage(SettingsSubPage.TYPING_LANGUAGES_AUTOCORRECT) },
            )
            SubSettingNavRow(
                subPage = SettingsSubPage.TYPING_SHORTCUTS,
                summaryBadge = if (settings.autoExpandShortcuts) "Auto-expand On" else "Auto-expand Off",
                onClick = { onOpenSubPage(SettingsSubPage.TYPING_SHORTCUTS) },
            )
            SubSettingNavRow(
                subPage = SettingsSubPage.TYPING_AI_KEYS,
                summaryBadge = if (settings.onlineAiEnabled) "Online AI On" else "Offline-First",
                onClick = { onOpenSubPage(SettingsSubPage.TYPING_AI_KEYS) },
            )
            val activeOcrPack = com.example.ai.OcrScriptPack.fromName(settings.selectedOcrScript)
            SubSettingNavRow(
                subPage = SettingsSubPage.TYPING_TRACKPAD_OCR,
                summaryBadge = "${String.format("%.1f", settings.trackpadSensitivity)}× pointer · ${activeOcrPack.displayName}",
                onClick = { onOpenSubPage(SettingsSubPage.TYPING_TRACKPAD_OCR) },
            )
            val activeGestureCount = listOf(
                settings.swipeLeftAction,
                settings.swipeRightAction,
                settings.swipeUpAction,
                settings.swipeDownAction,
            ).count { it != com.example.data.SwipeGestureAction.NONE }
            SubSettingNavRow(
                subPage = SettingsSubPage.TYPING_GESTURES,
                summaryBadge = if (settings.swipeGesturesEnabled) "$activeGestureCount active · ${settings.swipeGestureSensitivity.label}" else "Gestures Off",
                onClick = { onOpenSubPage(SettingsSubPage.TYPING_GESTURES) },
            )
            SubSettingNavRow(
                subPage = SettingsSubPage.TYPING_USER_DICTIONARY,
                summaryBadge = if (settings.autocorrectEnabled) "Shortcuts & Auto-Fix · Gen Z ID" else "Shortcuts · Gen Z ID",
                onClick = { onOpenSubPage(SettingsSubPage.TYPING_USER_DICTIONARY) },
            )
        }
    }
}

@Composable
internal fun TypingAiAndKeysSubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    updateCenter: UpdateCenterRepository,
    scope: CoroutineScope,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Offline-First & Optional Online AI", icon = Icons.Filled.Cloud) {
            ToggleRow(
                title = "Online AI (Optional)",
                subtitle = "Enables cloud Gemini math solver, doc cleanup & voice polish. Keyboard stays fully offline when off.",
                checked = settings.onlineAiEnabled,
                onCheckedChange = { enabled ->
                    scope.launch {
                        settingsRepository.setOnlineAiEnabled(enabled)
                        updateCenter.checkAllUpdates(enabled, settings.updateFeedUrl, settings.handwritingLanguageTag)
                    }
                },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.background)
                    .border(1.dp, colors.outlineVariant, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Filled.CloudDone, contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(18.dp))
                Text(
                    text = "All clipboard data, history & shortcuts stay offline in local storage when Online AI is off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        GeminiModelSelectorCard(
            settings = settings,
            settingsRepository = settingsRepository,
        )

        CustomApiKeySection(
            settings = settings,
            settingsRepository = settingsRepository,
        )
    }
}

@Composable
internal fun TypingTrackpadOcrSubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    scope: CoroutineScope,
) {
    val colors = MaterialTheme.colorScheme
    var showOfflineOcrSheet by remember { mutableStateOf(false) }
    val activeOcrPack = com.example.ai.OcrScriptPack.fromName(settings.selectedOcrScript)

    if (showOfflineOcrSheet) {
        com.example.scanner.OfflineOcrModelsSheet(
            selectedScript = activeOcrPack,
            onSelectScript = { pack ->
                scope.launch { settingsRepository.setSelectedOcrScript(pack.name) }
            },
            onDismiss = { showOfflineOcrSheet = false },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Trackpad & Stylus", icon = Icons.Filled.TouchApp) {
            ToggleRow(
                title = "Show mouse pointer",
                subtitle = "Display virtual cursor arrow on the precision trackpad",
                checked = settings.showMousePointer,
                onCheckedChange = { scope.launch { settingsRepository.setShowMousePointer(it) } },
            )
            ToggleRow(
                title = "Auto stylus handwriting",
                subtitle = "Switch to Ink canvas when stylus touches keys",
                checked = settings.autoSwitchStylus,
                onCheckedChange = { scope.launch { settingsRepository.setAutoSwitchStylus(it) } },
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Trackpad & pointer speed", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${String.format("%.1f", settings.trackpadSensitivity)}×",
                        fontFamily = MonoFontFamily,
                        fontSize = 12.sp,
                        color = colors.primary,
                    )
                }
                Slider(
                    value = settings.trackpadSensitivity,
                    onValueChange = { scope.launch { settingsRepository.setTrackpadSensitivity(it) } },
                    valueRange = 0.5f..2.0f,
                )
            }
        }

        SectionCard(title = "Offline AI OCR & Scan Security", icon = Icons.Filled.Layers) {
            Text(
                text = "Active OCR pack: ${activeOcrPack.displayName}. Download additional scripts or handwriting AI models for offline PDF OCR.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { showOfflineOcrSheet = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_open_offline_ocr_models"),
            ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Manage Offline OCR AI Models", fontSize = 12.sp)
            }
            ToggleRow(
                title = "Encrypt saved scans on-device by default",
                subtitle = "Stores an AES-256-GCM encrypted copy in KeyScribe Vault when exporting",
                checked = settings.encryptScansOnDevice,
                onCheckedChange = { scope.launch { settingsRepository.setEncryptScansOnDevice(it) } },
            )
            ToggleRow(
                title = "Prefer AI Layout Analysis on Scan",
                subtitle = "Uses optional Firebase AI Logic to preserve multi-column layout, tables & charts when Online AI is enabled",
                checked = settings.preferAiLayoutOnScan,
                onCheckedChange = { scope.launch { settingsRepository.setPreferAiLayoutOnScan(it) } },
            )
        }
    }
}

@Composable
internal fun ToolbarAndPacksDeckPanel(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    packStates: List<ExpressionPackState>,
    onOpenSubPage: (SettingsSubPage) -> Unit,
    scope: CoroutineScope,
) {
    val downloadedCount = packStates.count { it.isDownloaded }
    val totalPacks = packStates.count { !it.pack.isCustom }.takeIf { it > 0 } ?: ExpressionPackCatalog.ALL_PACKS.size
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Quick Toolbar Controls", icon = Icons.AutoMirrored.Filled.ViewQuilt) {
            ToggleRow(
                title = "Clipboard Mini Prompter",
                subtitle = "Show copied text above keys and hide after pasting",
                checked = settings.showClipboardPrompter,
                onCheckedChange = { scope.launch { settingsRepository.setShowClipboardPrompter(it) } },
            )
            ToggleRow(
                title = "Quick Paste Button",
                subtitle = "One-tap paste button right in the top toolbar",
                checked = settings.showToolbarQuickPaste,
                onCheckedChange = { scope.launch { settingsRepository.setShowToolbarQuickPaste(it) } },
            )
            ToggleRow(
                title = "Recent 10 Quick Reply Bar",
                subtitle = "Show last 10 used emojis, stickers & emoticons above keys",
                checked = settings.showRecentQuickBar,
                onCheckedChange = { scope.launch { settingsRepository.setShowRecentQuickBar(it) } },
            )
            ToggleRow(
                title = stringResource(R.string.contextual_expr_toggle_title),
                subtitle = stringResource(R.string.contextual_expr_toggle_subtitle),
                checked = settings.showContextualExpressions,
                onCheckedChange = { scope.launch { settingsRepository.setShowContextualExpressions(it) } },
            )
        }

        SectionCard(title = stringResource(R.string.settings_subpages_section_title), icon = Icons.Filled.Tune) {
            SubSettingNavRow(
                subPage = SettingsSubPage.TOOLBAR_FEATURES_ORDER,
                summaryBadge = "${settings.visibleToolbarModes.size}/7 tools visible",
                onClick = { onOpenSubPage(SettingsSubPage.TOOLBAR_FEATURES_ORDER) },
            )
            SubSettingNavRow(
                subPage = SettingsSubPage.TOOLBAR_EXPRESSION_PACKS,
                summaryBadge = "$downloadedCount/$totalPacks packs installed · ${settings.enabledExpressionTabs.size} tabs",
                onClick = { onOpenSubPage(SettingsSubPage.TOOLBAR_EXPRESSION_PACKS) },
            )
            SubSettingNavRow(
                subPage = SettingsSubPage.TOOLBAR_UTILITY_CLIPBOARD,
                summaryBadge = "Prompter: ${settings.clipboardPrompterPosition.label}",
                onClick = { onOpenSubPage(SettingsSubPage.TOOLBAR_UTILITY_CLIPBOARD) },
            )
            OutlinedButton(
                onClick = { scope.launch { settingsRepository.resetToolbarCustomization() } },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_reset_toolbar"),
            ) {
                Text("Show All Features (Reset)", fontSize = 12.sp)
            }
        }
    }
}

@Composable
internal fun ToolbarFeaturesOrderSubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    scope: CoroutineScope,
) {
    val colors = MaterialTheme.colorScheme
    SectionCard(title = "Toolbar Buttons & Order", icon = Icons.AutoMirrored.Filled.ViewQuilt) {
        Text(
            text = "Choose which features appear in your top toolbar. Typing keys stay always available.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        val modeOptions = listOf(
            Triple("EMOJI", "Emoji, Stickers & Emoticons", "Show expression picker button in toolbar"),
            Triple("TRACKPAD", "Trackpad & Mouse Pointer", "Precision cursor pad with gestures"),
            Triple("HANDWRITING", "Handwriting Ink Canvas", "Offline stylus & finger drawing"),
            Triple("MATH", "Math Solver", "Sketch messy equations to solve"),
            Triple("VOICE", "Voice Dictation", "Offline speech-to-text"),
            Triple("SCAN", "Smart Scanner", "OCR, handwriting, QR/barcode, PDF & image"),
            Triple("HISTORY", "Clipboard Vault & History", "Saved text, images & files"),
        )
        modeOptions.forEach { (key, title, sub) ->
            ToggleRow(
                title = title,
                subtitle = sub,
                checked = key in settings.visibleToolbarModes,
                onCheckedChange = { shown ->
                    scope.launch { settingsRepository.setToolbarModeVisible(key, shown) }
                },
            )
        }

        Text("Toolbar order", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
        Text(
            "Move tools to choose their left-to-right position. QWERTY remains available.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        settings.toolbarToolOrder.forEachIndexed { index, tool ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("toolbar_order_${tool.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}. ${tool.label}",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface,
                )
                IconButton(
                    enabled = index > 0,
                    onClick = { scope.launch { settingsRepository.moveToolbarTool(tool, -1) } },
                ) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move ${tool.label} left")
                }
                IconButton(
                    enabled = index < settings.toolbarToolOrder.lastIndex,
                    onClick = { scope.launch { settingsRepository.moveToolbarTool(tool, 1) } },
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move ${tool.label} right")
                }
            }
        }

        OutlinedButton(
            onClick = { scope.launch { settingsRepository.resetToolbarCustomization() } },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("settings_reset_toolbar"),
        ) {
            Text("Show All Features (Reset)", fontSize = 12.sp)
        }
    }
}

@Composable
internal fun ToolbarExpressionPacksSubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    expressionRepository: ExpressionPackRepository?,
    packStates: List<ExpressionPackState>,
    packsNotice: String?,
    onOpenPacksDialog: () -> Unit,
    onPacksNotice: (String) -> Unit,
    scope: CoroutineScope,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (expressionRepository != null) {
            val totalPacks = ExpressionPackCatalog.ALL_PACKS.size
            val totalEmoji = ExpressionPackCatalog.EMOJI_PACKS.size
            val totalStickers = ExpressionPackCatalog.STICKER_PACKS.size
            val totalEmoticons = ExpressionPackCatalog.EMOTICON_PACKS.size
            SectionCard(title = "Emoji, Stickers & Emoticons ($totalPacks Packs)", icon = Icons.Filled.SentimentSatisfiedAlt) {
                val emojiCount = packStates.count { it.pack.category == ExpressionCategory.EMOJI && it.isDownloaded }
                val stickerCount = packStates.count { it.pack.category == ExpressionCategory.STICKER && it.isDownloaded }
                val emoticonCount = packStates.count { it.pack.category == ExpressionCategory.EMOTICON && it.isDownloaded }
                Text(
                    text = "Installed offline: Emoji $emojiCount/$totalEmoji · Stickers $stickerCount/$totalStickers · Emoticons $emoticonCount/$totalEmoticons. Includes Nano Banana ID GIF packs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onOpenPacksDialog,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_manage_expression_packs"),
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Manage $totalPacks Packs", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                expressionRepository.clearRecents(null)
                                onPacksNotice("Cleared Last-10 quick-reply history.")
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Clear Recents", fontSize = 12.sp)
                    }
                }
                packsNotice?.let {
                    Text(it, fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.tertiary)
                }
            }
        }

        SectionCard(title = "Expression Tabs & Quick Access", icon = Icons.Filled.SentimentSatisfiedAlt) {
            ToggleRow(
                title = "Recent 10 Quick Reply Bar",
                subtitle = "Show last 10 used emojis, stickers & emoticons above keys",
                checked = settings.showRecentQuickBar,
                onCheckedChange = { scope.launch { settingsRepository.setShowRecentQuickBar(it) } },
            )
            ToggleRow(
                title = stringResource(R.string.contextual_expr_toggle_title),
                subtitle = stringResource(R.string.contextual_expr_toggle_subtitle),
                checked = settings.showContextualExpressions,
                onCheckedChange = { scope.launch { settingsRepository.setShowContextualExpressions(it) } },
            )
            ToggleRow(
                title = "Emoji Key on Bottom Row (Optional)",
                subtitle = "Keep off to use the top toolbar icon only",
                checked = settings.showEmojiKeyOnQwerty,
                onCheckedChange = { scope.launch { settingsRepository.setShowEmojiKeyOnQwerty(it) } },
            )
            ExpressionCategory.entries.forEach { cat ->
                ToggleRow(
                    title = "Show ${cat.label} Tab",
                    subtitle = "Toggle ${cat.label.lowercase()} tab inside picker",
                    checked = cat.name in settings.enabledExpressionTabs,
                    onCheckedChange = { enabled ->
                        scope.launch { settingsRepository.setExpressionTabEnabled(cat.name, enabled) }
                    },
                )
            }
        }
    }
}

@Composable
internal fun ToolbarUtilityClipboardSubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    scope: CoroutineScope,
) {
    val colors = MaterialTheme.colorScheme
    SectionCard(title = "Utility Icons & Clipboard Actions", icon = Icons.Filled.Tune) {
        ToggleRow(
            title = "Screen Capture Icon",
            subtitle = "Quick MediaProjection screenshot button",
            checked = settings.showToolbarCapture,
            onCheckedChange = { scope.launch { settingsRepository.setShowToolbarCapture(it) } },
        )
        ToggleRow(
            title = "Compact Live Bar Icon",
            subtitle = "Switch keyboard to compact bar mode",
            checked = settings.showToolbarCompactBar,
            onCheckedChange = { scope.launch { settingsRepository.setShowToolbarCompactBar(it) } },
        )
        ToggleRow(
            title = "Floating Mini-Window Icon",
            subtitle = "Pop out overlay over other apps",
            checked = settings.showToolbarOverlay,
            onCheckedChange = { scope.launch { settingsRepository.setShowToolbarOverlay(it) } },
        )
        ToggleRow(
            title = "Collapse Notch Icon",
            subtitle = "Manually shrink keyboard to Dynamic Island notch",
            checked = settings.showToolbarCollapse,
            onCheckedChange = { scope.launch { settingsRepository.setShowToolbarCollapse(it) } },
        )
        ToggleRow(
            title = "AI / Offline Status Badge",
            subtitle = "Show compact AI ON / OFFLINE pill",
            checked = settings.showToolbarAiBadge,
            onCheckedChange = { scope.launch { settingsRepository.setShowToolbarAiBadge(it) } },
        )
        ToggleRow(
            title = "Quick Paste Button",
            subtitle = "One-tap paste button right in the top toolbar",
            checked = settings.showToolbarQuickPaste,
            onCheckedChange = { scope.launch { settingsRepository.setShowToolbarQuickPaste(it) } },
        )
        ToggleRow(
            title = "Clipboard Mini Prompter",
            subtitle = "Show copied text above keys and hide after pasting",
            checked = settings.showClipboardPrompter,
            onCheckedChange = { scope.launch { settingsRepository.setShowClipboardPrompter(it) } },
        )
        if (settings.showClipboardPrompter) {
            Text("Clipboard prompter position", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ClipboardPrompterPosition.entries.forEach { position ->
                    OptionChip(
                        label = position.label,
                        selected = settings.clipboardPrompterPosition == position,
                        onClick = { scope.launch { settingsRepository.setClipboardPrompterPosition(position) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        ToggleRow(
            title = "Clipboard History Auto-Save",
            subtitle = "Automatically save copied text into Pinned & Recent clips (skips passwords & sensitive clips)",
            checked = settings.clipboardHistoryEnabled,
            onCheckedChange = { scope.launch { settingsRepository.setClipboardHistoryEnabled(it) } },
        )
        ToggleRow(
            title = "Settings Gear Icon",
            subtitle = "Quick shortcut back to this screen",
            checked = settings.showToolbarSettings,
            onCheckedChange = { scope.launch { settingsRepository.setShowToolbarSettings(it) } },
        )
        ToggleRow(
            title = "Media Link Downloader in Clips",
            subtitle = "Pull direct image/video links into Vault",
            checked = settings.showClipsDownloaderAction,
            onCheckedChange = { scope.launch { settingsRepository.setShowClipsDownloaderAction(it) } },
        )
        ToggleRow(
            title = "Save to Note Shortcut",
            subtitle = "Note app export button on text clipboard items",
            checked = settings.showClipboardNoteAction,
            onCheckedChange = { scope.launch { settingsRepository.setShowClipboardNoteAction(it) } },
        )
    }
}

@Composable
internal fun SetupStepRow(
    step: String,
    title: String,
    subtitle: String,
    done: Boolean,
    buttonLabel: String,
    onAction: () -> Unit,
    testTag: String,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (done) colors.tertiaryContainer else colors.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (done) {
                Icon(Icons.Filled.CheckCircle, contentDescription = "Complete", tint = colors.tertiary, modifier = Modifier.size(16.dp))
            } else {
                Text(step, fontFamily = MonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Button(
            onClick = onAction,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(testTag),
        ) {
            Text(buttonLabel, fontSize = 12.sp)
        }
    }
}
