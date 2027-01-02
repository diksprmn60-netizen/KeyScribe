package com.example.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.TinyAsrBridgeInfo
import com.example.ai.VoiceLanguageCatalog
import com.example.ai.VoiceLanguageManager
import com.example.ai.VoiceLanguageStatus
import com.example.ai.VoicePackStatus
import com.example.data.KeyboardSettings
import com.example.data.ClipboardPrompterPosition
import com.example.data.MiniWindowState
import com.example.data.SettingsRepository
import com.example.data.ToolVersionEntity
import com.example.data.ToolVersionStatus
import com.example.data.UpdateCenterRepository
import com.example.data.VoiceEngineMode
import com.example.expression.ExpressionCategory
import com.example.expression.ExpressionPackRepository
import com.example.expression.ExpressionPackState
import com.example.ime.FloatingOverlayService
import com.example.text.TextShortcutsRepository
import com.example.ui.theme.DisplayFontFamily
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
    TOOLBAR("Toolbar & Packs", "Toolbar", "Buttons, tabs & 40 expression packs", Icons.AutoMirrored.Filled.ViewQuilt),
    VOICE("Voice & Mini", "Voice", "Dictation, languages & floating window", Icons.Filled.Mic),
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
    shortcutsRepository: TextShortcutsRepository,
    updateCenter: UpdateCenterRepository,
    scope: CoroutineScope,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MultiLanguageAndAutocorrectSection(
            settings = settings,
            settingsRepository = settingsRepository,
        )

        TextShortcutsSettingsSection(
            settings = settings,
            settingsRepository = settingsRepository,
            shortcutsRepository = shortcutsRepository,
        )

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

        CustomApiKeySection(
            settings = settings,
            settingsRepository = settingsRepository,
        )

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
            SectionCard(title = "Emoji, Stickers & Emoticons (40 Packs)", icon = Icons.Filled.SentimentSatisfiedAlt) {
                val emojiCount = packStates.count { it.pack.category == ExpressionCategory.EMOJI && it.isDownloaded }
                val stickerCount = packStates.count { it.pack.category == ExpressionCategory.STICKER && it.isDownloaded }
                val emoticonCount = packStates.count { it.pack.category == ExpressionCategory.EMOTICON && it.isDownloaded }
                Text(
                    text = "Installed offline: Emoji $emojiCount/13 · Stickers $stickerCount/14 · Emoticons $emoticonCount/13. Includes Nano Banana animated GIF packs.",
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
                        Text("Manage 40 Packs", fontSize = 12.sp)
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

        SectionCard(title = "Keyboard Features & Toolbar", icon = Icons.AutoMirrored.Filled.ViewQuilt) {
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
                        onClick = {
                            scope.launch { settingsRepository.moveToolbarTool(tool, -1) }
                        },
                    ) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move ${tool.label} left")
                    }
                    IconButton(
                        enabled = index < settings.toolbarToolOrder.lastIndex,
                        onClick = {
                            scope.launch { settingsRepository.moveToolbarTool(tool, 1) }
                        },
                    ) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move ${tool.label} right")
                    }
                }
            }

            Spacer(modifier = Modifier.size(2.dp))
            Text("Expression Tabs & Quick Access", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            ToggleRow(
                title = "Recent 10 Quick Reply Bar",
                subtitle = "Show last 10 used emojis, stickers & emoticons above keys",
                checked = settings.showRecentQuickBar,
                onCheckedChange = { scope.launch { settingsRepository.setShowRecentQuickBar(it) } },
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

            Spacer(modifier = Modifier.size(2.dp))
            Text("Toolbar Utility Icons", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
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
                title = "Collapse Pill Icon",
                subtitle = "Manually shrink keyboard to corner pill",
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
                            onClick = {
                                scope.launch { settingsRepository.setClipboardPrompterPosition(position) }
                            },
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
internal fun VoiceAndMiniDeckPanel(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    tinyAsrInfo: TinyAsrBridgeInfo,
    voiceLangManager: VoiceLanguageManager,
    voiceLangStatuses: Map<String, VoiceLanguageStatus>,
    miniWindowState: MiniWindowState,
    hasOverlayPermission: Boolean,
    overlayNotice: String?,
    onOverlayNotice: (String) -> Unit,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Voice Engine", icon = Icons.Filled.Mic) {
            VoiceEngineMode.entries.forEach { mode ->
                val selected = settings.voiceEngineMode == mode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
                        .border(
                            1.dp,
                            if (selected) colors.primary else colors.outlineVariant,
                            RoundedCornerShape(12.dp),
                        )
                        .clickable { scope.launch { settingsRepository.setVoiceEngineMode(mode) } }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mode.label,
                            fontFamily = DisplayFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) colors.primary else colors.onSurface,
                        )
                        Text(
                            text = mode.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    if (selected) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = "Selected",
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.background)
                    .border(1.dp, colors.outlineVariant, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(16.dp))
                    Text("TINYASR NATIVE BRIDGE NOTE", fontFamily = MonoFontFamily, fontSize = 10.sp, color = colors.tertiary)
                }
                Text(tinyAsrInfo.modelFormat, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
                Text(tinyAsrInfo.buildNote, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }

        TinyAsrPacksSection(
            settings = settings,
            settingsRepository = settingsRepository,
        )

        SectionCard(title = "Voice Recognition Languages", icon = Icons.Filled.Language) {
            Text(
                text = "Choose only the languages you dictate in. Offline packs download individually.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            VoiceLanguageCatalog.ALL.forEach { option ->
                val isSelected = option.tag in settings.selectedVoiceLanguages
                val isActive = option.tag == settings.activeVoiceLanguageTag
                val statusObj = voiceLangStatuses[option.tag]
                val statusLabel = statusObj?.message
                    ?: statusObj?.status?.label
                    ?: VoicePackStatus.UNKNOWN.label

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isActive) colors.primaryContainer.copy(alpha = 0.65f) else colors.background)
                        .border(
                            0.75.dp,
                            if (isActive) colors.primary else colors.outlineVariant,
                            RoundedCornerShape(12.dp),
                        )
                        .clickable {
                            scope.launch { settingsRepository.setActiveVoiceLanguage(option.tag) }
                            voiceLangManager.checkLanguageStatus(option.tag)
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { checked ->
                            scope.launch { settingsRepository.setVoiceLanguageSelected(option.tag, checked) }
                            if (checked) voiceLangManager.checkLanguageStatus(option.tag)
                        },
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${option.displayName} (${option.tag})",
                            fontFamily = DisplayFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                        )
                        Text(
                            text = if (isActive) "Active · $statusLabel" else statusLabel,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = when (statusObj?.status) {
                                VoicePackStatus.INSTALLED_OFFLINE -> colors.tertiary
                                VoicePackStatus.DOWNLOADING -> colors.primary
                                else -> colors.onSurfaceVariant
                            },
                        )
                    }
                    if (isSelected) {
                        if (statusObj?.status == VoicePackStatus.AVAILABLE_TO_DOWNLOAD) {
                            OutlinedButton(
                                onClick = { voiceLangManager.downloadLanguagePack(option.tag) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = "Download ${option.displayName}", modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Get", fontSize = 11.sp)
                            }
                        } else {
                            RadioButton(
                                selected = isActive,
                                onClick = { scope.launch { settingsRepository.setActiveVoiceLanguage(option.tag) } },
                            )
                        }
                    }
                }
            }
        }

        SectionCard(title = "Auto-Collapse & Mini-Windows", icon = Icons.Filled.Layers) {
            ToggleRow(
                title = "Collapse on external keyboard/mouse",
                subtitle = "Shrinks keyboard to a corner pill when hardware peripherals connect",
                checked = settings.autoCollapseHardware,
                onCheckedChange = { scope.launch { settingsRepository.setAutoCollapseHardware(it) } },
            )
            ToggleRow(
                title = "Collapse when no text field focused",
                subtitle = "Keeps the screen unobstructed when nothing is focused",
                checked = settings.autoCollapseUnfocused,
                onCheckedChange = { scope.launch { settingsRepository.setAutoCollapseUnfocused(it) } },
            )
            ToggleRow(
                title = "Allow floating mini-window",
                subtitle = "Draggable overlay for voice, math & capture over other apps",
                checked = settings.enableSystemOverlay,
                onCheckedChange = { enabled ->
                    scope.launch { settingsRepository.setEnableSystemOverlay(enabled) }
                    if (!enabled && miniWindowState.isOverlayActive) {
                        FloatingOverlayService.stop(context)
                    }
                },
            )
            if (!hasOverlayPermission) {
                OutlinedButton(
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}"),
                        )
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_grant_overlay"),
                ) {
                    Text("Grant Overlay", fontSize = 12.sp)
                }
            } else {
                Button(
                    onClick = {
                        if (miniWindowState.isOverlayActive) {
                            FloatingOverlayService.stop(context)
                            onOverlayNotice("Floating mini-window closed.")
                        } else {
                            FloatingOverlayService.start(context)
                            onOverlayNotice("Floating mini-window launched.")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_toggle_overlay"),
                ) {
                    Text(if (miniWindowState.isOverlayActive) "Close Overlay" else "Launch Overlay", fontSize = 12.sp)
                }
            }
            overlayNotice?.let {
                Text(it, fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.primary)
            }
        }

        SectionCard(title = "Hardware Shortcuts & Autofill", icon = Icons.Filled.Tune) {
            ToggleRow(
                title = "Hardware keyboard shortcuts",
                subtitle = "Ctrl+Shift combos for pill, voice, capture, math, pad & vault",
                checked = settings.enableHardwareShortcuts,
                onCheckedChange = { scope.launch { settingsRepository.setEnableHardwareShortcuts(it) } },
            )
            ToggleRow(
                title = "Inline autofill chips",
                subtitle = "Show Android 11+ password & autofill suggestions in toolbar",
                checked = settings.enableAutofillInline,
                onCheckedChange = { scope.launch { settingsRepository.setEnableAutofillInline(it) } },
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.background)
                    .border(0.75.dp, colors.outlineVariant, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text("HARDWARE SHORTCUTS", fontFamily = MonoFontFamily, fontSize = 10.sp, color = colors.primary)
                Text("Ctrl+Shift+Space  →  Collapse / Expand pill", fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.onSurface)
                Text("Ctrl+Shift+V  →  Live Voice mini-bar", fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.onSurface)
                Text("Ctrl+Shift+S  →  Capture current screen", fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.onSurface)
                Text("Ctrl+Shift+M  →  Math Solver pad", fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.onSurface)
                Text("Ctrl+Shift+T  →  Trackpad & pointer", fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.onSurface)
                Text("Ctrl+Shift+C  →  Clipboard Vault", fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.onSurface)
            }
        }
    }
}

@Composable
internal fun StorageAndUpdatesDeckPanel(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    toolVersions: List<ToolVersionEntity>,
    lastCheckText: String,
    feedUrlDraft: String,
    onFeedUrlChange: (String) -> Unit,
    isCheckingUpdates: Boolean,
    onCheckUpdates: () -> Unit,
    isDownloadingModel: Boolean,
    onDownloadInkModel: () -> Unit,
    updateStatusBanner: String?,
    backupBanner: String?,
    onExportBackup: () -> Unit,
    scope: CoroutineScope,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Offline Vault Storage Limit", icon = Icons.Filled.Storage) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Max Vault size", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                Text("${settings.totalVaultLimitMb} MB", fontFamily = MonoFontFamily, fontSize = 12.sp, color = colors.primary)
            }
            Slider(
                value = settings.totalVaultLimitMb.toFloat(),
                onValueChange = { scope.launch { settingsRepository.setTotalVaultLimitMb(it.toInt()) } },
                valueRange = 50f..1000f,
                steps = 18,
            )
            Text(
                text = "Oldest unpinned images & files are auto-pruned when exceeded. Pinned items are kept.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            ToggleRow(
                title = "Auto-save downloads to date folders",
                subtitle = "When off, downloads stay staged in Clipboard Vault until reviewed",
                checked = settings.autoSaveDownloadsToFolders,
                onCheckedChange = { scope.launch { settingsRepository.setAutoSaveDownloadsToFolders(it) } },
            )
            Text(
                text = "Folder layout: KeyScribe / Images|Videos|Files|Notes / YYYY-MM / YYYY-MM-DD",
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = colors.primary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OptionChip(
                    label = "Notes: .txt",
                    selected = settings.defaultNoteExportFormat == "txt",
                    onClick = { scope.launch { settingsRepository.setDefaultNoteExportFormat("txt") } },
                    modifier = Modifier.weight(1f),
                )
                OptionChip(
                    label = "Notes: .md",
                    selected = settings.defaultNoteExportFormat == "md",
                    onClick = { scope.launch { settingsRepository.setDefaultNoteExportFormat("md") } },
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedButton(
                onClick = onExportBackup,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_export_backup"),
            ) {
                Icon(Icons.Filled.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Export Offline JSON Backup")
            }
            AnimatedVisibility(visible = backupBanner != null) {
                Text(backupBanner.orEmpty(), fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.tertiary)
            }
        }

        SectionCard(title = "Versions & Updates", icon = Icons.Filled.SystemUpdate) {
            ToggleRow(
                title = "Auto-check for updates",
                subtitle = "Checks data, offline ML models & tools every 6h on launch",
                checked = settings.autoCheckUpdates,
                onCheckedChange = { scope.launch { settingsRepository.setAutoCheckUpdates(it) } },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("Last checked", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Text(lastCheckText, fontFamily = MonoFontFamily, fontSize = 12.sp, color = colors.onSurface)
                }
                Button(
                    onClick = onCheckUpdates,
                    enabled = !isCheckingUpdates,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_check_updates"),
                ) {
                    if (isCheckingUpdates) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.onPrimary)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(if (isCheckingUpdates) "Checking..." else "Check Now", fontSize = 12.sp)
                }
            }
            OutlinedTextField(
                value = feedUrlDraft,
                onValueChange = onFeedUrlChange,
                label = { Text("Optional HTTPS manifest URL") },
                placeholder = { Text("https://example.com/keyscribe-manifest.json") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            AnimatedVisibility(visible = updateStatusBanner != null) {
                Text(
                    text = updateStatusBanner.orEmpty(),
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = colors.primary,
                )
            }
            toolVersions.forEach { tool ->
                val badgeColor = when (tool.status) {
                    ToolVersionStatus.INSTALLED -> colors.tertiary
                    ToolVersionStatus.UPDATE_AVAILABLE -> colors.secondary
                    ToolVersionStatus.NOT_INSTALLED -> colors.secondary
                    ToolVersionStatus.OPTIONAL_ONLINE -> colors.primary
                    else -> colors.onSurfaceVariant
                }
                val badgeLabel = when (tool.status) {
                    ToolVersionStatus.INSTALLED -> "READY"
                    ToolVersionStatus.UPDATE_AVAILABLE -> "UPDATE"
                    ToolVersionStatus.NOT_INSTALLED -> "MISSING"
                    ToolVersionStatus.OPTIONAL_ONLINE -> if (settings.onlineAiEnabled) "ON" else "OFF"
                    else -> "SPEC"
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.background)
                        .border(0.75.dp, colors.outlineVariant, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tool.displayName,
                                fontFamily = DisplayFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                            )
                            Text(
                                text = "${tool.category} · v${tool.installedVersion} (${tool.sizeLabel})",
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeColor.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(badgeLabel, fontFamily = MonoFontFamily, fontSize = 9.sp, color = badgeColor)
                        }
                    }
                    Text(tool.notes, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    if (tool.toolKey.startsWith("mlkit_ink_") && tool.status != ToolVersionStatus.INSTALLED) {
                        OutlinedButton(
                            onClick = onDownloadInkModel,
                            enabled = !isDownloadingModel,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(if (isDownloadingModel) "Downloading..." else "Download Model", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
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
