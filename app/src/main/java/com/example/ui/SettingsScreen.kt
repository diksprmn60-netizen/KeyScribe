package com.example.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.automirrored.filled.ViewQuilt
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.HandwritingRecognizer
import com.example.ai.OcrLanguageManager
import com.example.ai.OcrScript
import com.example.ai.TinyAsrBridgeInfo
import com.example.ai.VoiceLanguageCatalog
import com.example.ai.VoiceLanguageManager
import com.example.ai.VoicePackStatus
import com.example.data.ClipboardVaultRepository
import com.example.data.HistoryRepository
import com.example.data.ImeEventBus
import com.example.data.KeyboardLayoutMode
import com.example.data.KeyboardSettings
import com.example.data.KeyboardThemeMode
import com.example.data.SettingsRepository
import com.example.data.ToolVersionStatus
import com.example.data.UpdateCenterRepository
import com.example.data.VoiceEngineMode
import com.example.expression.ExpressionCategory
import com.example.expression.ExpressionPackRepository
import com.example.ime.FloatingOverlayService
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    updateCenter: UpdateCenterRepository,
    historyRepository: HistoryRepository,
    clipboardVault: ClipboardVaultRepository,
    expressionRepository: ExpressionPackRepository? = null,
    isImeEnabled: Boolean,
    isImeSelected: Boolean,
    hasMicPermission: Boolean,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
    onRequestMic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val tinyAsrInfo = remember { TinyAsrBridgeInfo() }
    val voiceLangManager = remember(context) { VoiceLanguageManager(context) }
    val voiceLangStatuses by voiceLangManager.statuses.collectAsState()
    val miniWindowState by ImeEventBus.miniWindowState.collectAsState()
    val toolVersions by updateCenter.toolVersions.collectAsState(initial = emptyList())

    DisposableEffect(voiceLangManager) {
        onDispose { voiceLangManager.close() }
    }

    LaunchedEffect(settings.selectedVoiceLanguages) {
        voiceLangManager.checkSelectedLanguages(settings.selectedVoiceLanguages)
    }
    var isCheckingUpdates by remember { mutableStateOf(false) }
    var isDownloadingModel by remember { mutableStateOf(false) }
    var handwritingLanguageDraft by remember(settings.handwritingLanguageTag) { mutableStateOf(settings.handwritingLanguageTag) }
    var isDownloadingHandwritingPack by remember { mutableStateOf(false) }
    var handwritingPackMessage by remember { mutableStateOf<String?>(null) }
    var ocrPackStatuses by remember { mutableStateOf<Map<OcrScript, Boolean>>(emptyMap()) }
    var ocrBusyScript by remember { mutableStateOf<OcrScript?>(null) }
    var ocrPackMessage by remember { mutableStateOf<String?>(null) }
    var updateStatusBanner by remember { mutableStateOf<String?>(null) }
    var feedUrlDraft by remember(settings.updateFeedUrl) { mutableStateOf(settings.updateFeedUrl) }
    var backupBanner by remember { mutableStateOf<String?>(null) }
    var overlayNotice by remember { mutableStateOf<String?>(null) }
    var showPacksDialog by remember { mutableStateOf(false) }
    var packsNotice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(context) {
        ocrPackStatuses = OcrScript.entries.associateWith { script ->
            runCatching { OcrLanguageManager.isAvailable(context, script) }.getOrDefault(false)
        }
    }

    val hasOverlayPermission = Settings.canDrawOverlays(context)
    val packStates = if (expressionRepository != null) {
        expressionRepository.packStates.collectAsState(initial = emptyList()).value
    } else {
        emptyList()
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = updateCenter.buildBackupJson(historyRepository, clipboardVault)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    backupBanner = "Offline JSON backup exported successfully."
                }.onFailure { err ->
                    backupBanner = "Backup failed: ${err.localizedMessage}"
                }
            }
        }
    }

    val lastCheckText = remember(settings.lastUpdateCheckMs) {
        if (settings.lastUpdateCheckMs <= 0L) "Never checked"
        else SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(settings.lastUpdateCheckMs))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Settings",
            fontFamily = DisplayFontFamily,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
        )

        // System Keyboard Setup Card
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

        // Offline Database & Optional Online AI Card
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Room SQLite WAL · Schema v4",
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = colors.onSurface,
                    )
                    Text(
                        text = "All clipboard images/files, history & tool versions persist offline with non-destructive migrations.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            OutlinedButton(
                onClick = { exportBackupLauncher.launch("keyscribe_backup_v2.json") },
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

        // Versioning & Auto-Update Center Card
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
                    onClick = {
                        isCheckingUpdates = true
                        updateStatusBanner = null
                        scope.launch {
                            settingsRepository.setUpdateFeedUrl(feedUrlDraft)
                            val summary = updateCenter.checkAllUpdates(
                                onlineAiEnabled = settings.onlineAiEnabled,
                                customFeedUrl = feedUrlDraft.trim(),
                                handwritingLang = settings.handwritingLanguageTag,
                            )
                            updateStatusBanner = summary.remoteFeedStatus +
                                if (summary.updatesFound > 0) " · ${summary.updatesFound} pack(s) need attention" else " · All up to date"
                            isCheckingUpdates = false
                        }
                    },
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
                onValueChange = { feedUrlDraft = it },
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

            // Tool & Data Version Registry List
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
                            onClick = {
                                isDownloadingModel = true
                                scope.launch {
                                    val rec = HandwritingRecognizer()
                                    val ok = rec.ensureModelDownloaded(settings.handwritingLanguageTag)
                                    rec.close()
                                    updateStatusBanner = if (ok) {
                                        "Downloaded Digital Ink pack (${settings.handwritingLanguageTag})"
                                    } else {
                                        "Digital Ink download failed. Check network connection."
                                    }
                                    updateCenter.checkAllUpdates(
                                        settings.onlineAiEnabled,
                                        settings.updateFeedUrl,
                                        settings.handwritingLanguageTag,
                                    )
                                    isDownloadingModel = false
                                }
                            },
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

        // On-demand handwriting language model
        SectionCard(title = "Handwriting Language Pack", icon = Icons.Filled.Language) {
            Text(
                text = "Digital Ink supports hundreds of language models. Enter a BCP-47 language tag and download only the model you need (about 20 MB per language).",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            OutlinedTextField(
                value = handwritingLanguageDraft,
                onValueChange = { handwritingLanguageDraft = it.trim() },
                label = { Text("Language tag") },
                placeholder = { Text("id, en-US, ja-JP...") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    val tag = handwritingLanguageDraft.trim()
                    if (tag.isNotBlank()) {
                        isDownloadingHandwritingPack = true
                        handwritingPackMessage = null
                        scope.launch {
                            val recognizer = HandwritingRecognizer()
                            val ready = recognizer.ensureModelDownloaded(tag)
                            recognizer.close()
                            if (ready) settingsRepository.setHandwritingLanguage(tag)
                            handwritingPackMessage = if (ready) {
                                "Downloaded and selected handwriting model: $tag"
                            } else {
                                "Model unavailable for $tag or download failed. Check the language tag and network."
                            }
                            isDownloadingHandwritingPack = false
                            updateCenter.checkAllUpdates(settings.onlineAiEnabled, settings.updateFeedUrl, if (ready) tag else settings.handwritingLanguageTag)
                        }
                    }
                },
                enabled = !isDownloadingHandwritingPack && handwritingLanguageDraft.isNotBlank(),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                if (isDownloadingHandwritingPack) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(modifier = Modifier.size(6.dp))
                Text(if (isDownloadingHandwritingPack) "Downloading..." else "Download & Use")
            }
            handwritingPackMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }

        // OCR model payloads are supplied by Google Play services, not bundled in the APK.
        SectionCard(title = "OCR Language Packs", icon = Icons.Filled.Language) {
            Text(
                text = "Download only the scripts you need. OCR models are provided by Google Play services and are not packaged into the APK. First download requires internet and Google Play services.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Text("Default OCR script", style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OcrScript.entries.forEach { script ->
                    OutlinedButton(
                        onClick = { scope.launch { settingsRepository.setOcrScript(script.name) } },
                        modifier = Modifier.heightIn(min = 42.dp),
                    ) {
                        Text(
                            if (settings.ocrScriptTag == script.name) "✓ ${script.label}" else script.label,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
            OcrScript.entries.forEach { script ->
                val installed = ocrPackStatuses[script] == true
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(script.label, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                        Text(script.detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        Text(if (installed) "Ready on this device" else "Not downloaded", fontFamily = MonoFontFamily, fontSize = 10.sp, color = if (installed) colors.tertiary else colors.onSurfaceVariant)
                    }
                    if (installed) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = "Installed", tint = colors.tertiary)
                    } else {
                        OutlinedButton(
                            onClick = {
                                ocrBusyScript = script
                                ocrPackMessage = null
                                scope.launch {
                                    val ready = OcrLanguageManager.download(context, script)
                                    ocrPackStatuses = ocrPackStatuses + (script to ready)
                                    ocrPackMessage = if (ready) "${script.label} OCR model is ready." else "Could not install ${script.label}. Check Google Play services and network."
                                    ocrBusyScript = null
                                }
                            },
                            enabled = ocrBusyScript == null,
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            if (ocrBusyScript == script) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(if (ocrBusyScript == script) "Wait" else "Get", fontSize = 11.sp)
                        }
                    }
                }
            }
            ocrPackMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
        }

        // Layout & Theme Card
        SectionCard(title = "Layout & Appearance", icon = Icons.Filled.Palette) {
            Text("Keyboard Layout", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KeyboardLayoutMode.entries.forEach { mode ->
                    OptionChip(
                        label = mode.label,
                        selected = settings.layoutMode == mode,
                        onClick = { scope.launch { settingsRepository.setLayoutMode(mode) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(modifier = Modifier.size(4.dp))
            Text("Theme", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KeyboardThemeMode.entries.forEach { mode ->
                    OptionChip(
                        label = mode.label,
                        selected = settings.themeMode == mode,
                        onClick = { scope.launch { settingsRepository.setThemeMode(mode) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Full Keyboard Features & Toolbar Show/Hide Customization Card
        SectionCard(title = "Keyboard Features & Toolbar", icon = Icons.AutoMirrored.Filled.ViewQuilt) {
            Text(
                text = "Choose exactly which features appear in your keyboard toolbar and which stay hidden. Typing keys stay always available.",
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

            Spacer(modifier = Modifier.size(2.dp))
            Text("Expression Tabs & Quick Access", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            ToggleRow(
                title = "Recent 10 Quick Reply Bar",
                subtitle = "Show your last 10 used emojis, stickers & emoticons above keys",
                checked = settings.showRecentQuickBar,
                onCheckedChange = { scope.launch { settingsRepository.setShowRecentQuickBar(it) } },
            )
            ToggleRow(
                title = "Emoji Key on Bottom Row",
                subtitle = "Show smiley shortcut beside comma on QWERTY",
                checked = settings.showEmojiKeyOnQwerty,
                onCheckedChange = { scope.launch { settingsRepository.setShowEmojiKeyOnQwerty(it) } },
            )
            ExpressionCategory.entries.forEach { cat ->
                ToggleRow(
                    title = "Show ${cat.label} Tab",
                    subtitle = "Toggle ${cat.label.lowercase()} tab inside the picker (at least 1 stays on)",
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
                title = "Settings Gear Icon",
                subtitle = "Quick shortcut back to this screen",
                checked = settings.showToolbarSettings,
                onCheckedChange = { scope.launch { settingsRepository.setShowToolbarSettings(it) } },
            )
            ToggleRow(
                title = "Media Link Downloader in Clips",
                subtitle = "Show Get Link shortcut to pull direct image/video links into Vault",
                checked = settings.showClipsDownloaderAction,
                onCheckedChange = { scope.launch { settingsRepository.setShowClipsDownloaderAction(it) } },
            )
            ToggleRow(
                title = "Save to Note Shortcut",
                subtitle = "Show Note App export button on text clipboard items",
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

        // Downloadable Expression Packs Card (10 Emoji + 10 Stickers + 10 Emoticons)
        if (expressionRepository != null) {
            SectionCard(title = "Emoji, Stickers & Emoticons (30 Packs)", icon = Icons.Filled.SentimentSatisfiedAlt) {
                val emojiCount = packStates.count { it.pack.category == ExpressionCategory.EMOJI && it.isDownloaded }
                val stickerCount = packStates.count { it.pack.category == ExpressionCategory.STICKER && it.isDownloaded }
                val emoticonCount = packStates.count { it.pack.category == ExpressionCategory.EMOTICON && it.isDownloaded }
                Text(
                    text = "Installed offline: Emoji $emojiCount/10 · Stickers $stickerCount/10 · Emoticons $emoticonCount/10. Includes static PNG & animated GIF stickers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { showPacksDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_manage_expression_packs"),
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Manage 30 Packs", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                expressionRepository.clearRecents(null)
                                packsNotice = "Cleared Last-10 quick-reply history."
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

        // Typing & Trackpad Card
        SectionCard(title = "Typing & Trackpad", icon = Icons.Filled.TouchApp) {
            ToggleRow(
                title = "Show mouse pointer",
                subtitle = "Display virtual cursor arrow on the precision trackpad",
                checked = settings.showMousePointer,
                onCheckedChange = { scope.launch { settingsRepository.setShowMousePointer(it) } },
            )
            ToggleRow(
                title = "Number row",
                subtitle = "Always show digits 1–0 above QWERTY",
                checked = settings.showNumberRow,
                onCheckedChange = { scope.launch { settingsRepository.setShowNumberRow(it) } },
            )
            ToggleRow(
                title = "Haptic feedback",
                subtitle = "Crisp vibration ticks for keys & trackpad gestures",
                checked = settings.hapticsEnabled,
                onCheckedChange = { scope.launch { settingsRepository.setHapticsEnabled(it) } },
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

        // Voice Engine Card + TinyASR info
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
                    Text(
                        text = "TINYASR NATIVE BRIDGE NOTE",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = colors.tertiary,
                    )
                }
                Text(
                    text = tinyAsrInfo.modelFormat,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurface,
                )
                Text(
                    text = tinyAsrInfo.buildNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        // Auto-Collapse & Floating Mini-Windows Card
        SectionCard(title = "Auto-Collapse & Mini-Windows", icon = Icons.Filled.Layers) {
            ToggleRow(
                title = "Collapse on external keyboard/mouse",
                subtitle = "Shrinks keyboard to a compact corner pill when hardware peripherals connect",
                checked = settings.autoCollapseHardware,
                onCheckedChange = { scope.launch { settingsRepository.setAutoCollapseHardware(it) } },
            )
            ToggleRow(
                title = "Collapse when no text field focused",
                subtitle = "Keeps the screen unobstructed when there is nothing to type into",
                checked = settings.autoCollapseUnfocused,
                onCheckedChange = { scope.launch { settingsRepository.setAutoCollapseUnfocused(it) } },
            )
            ToggleRow(
                title = "Allow floating mini-window",
                subtitle = "Opt-in draggable overlay for live voice, math results & screen capture over other apps",
                checked = settings.enableSystemOverlay,
                onCheckedChange = { enabled ->
                    scope.launch { settingsRepository.setEnableSystemOverlay(enabled) }
                    if (!enabled && miniWindowState.isOverlayActive) {
                        FloatingOverlayService.stop(context)
                    }
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
                            .weight(1f)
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
                                overlayNotice = "Floating mini-window closed."
                            } else {
                                FloatingOverlayService.start(context)
                                overlayNotice = "Floating mini-window launched."
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_toggle_overlay"),
                    ) {
                        Text(if (miniWindowState.isOverlayActive) "Close Overlay" else "Launch Overlay", fontSize = 12.sp)
                    }
                }
            }
            overlayNotice?.let {
                Text(it, fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.primary)
            }
        }

        // Ecosystem Integration & Hardware Shortcuts Card
        SectionCard(title = "Ecosystem & Shortcuts", icon = Icons.Filled.Tune) {
            ToggleRow(
                title = "Hardware keyboard shortcuts",
                subtitle = "Ctrl+Shift shortcuts for pill, voice, screen capture, math, trackpad & vault",
                checked = settings.enableHardwareShortcuts,
                onCheckedChange = { scope.launch { settingsRepository.setEnableHardwareShortcuts(it) } },
            )
            ToggleRow(
                title = "Inline autofill chips",
                subtitle = "Show Android 11+ password & autofill suggestions in the keyboard toolbar",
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

        // Offline Vault Quota Card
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
                text = "Oldest unpinned images & files are auto-pruned when the Vault exceeds this cap. Pinned items are kept.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.size(4.dp))
            ToggleRow(
                title = "Auto-save downloads to date folders",
                subtitle = "When off, downloads stay staged in Clipboard Vault until you choose Save, Remove, or Add to Pack",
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
        }

        // Selective Voice Languages Card (single-pack only, zero bulk downloads)
        SectionCard(title = "Voice Recognition Languages", icon = Icons.Filled.Language) {
            Text(
                text = "Choose only the languages you dictate in. Offline packs are checked & downloaded individually — never all at once.",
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

        // Privacy Card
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

    if (showPacksDialog && expressionRepository != null) {
        ExpressionPacksDialog(
            expressionRepo = expressionRepository,
            onDismiss = { showPacksDialog = false },
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
            Text(
                text = title,
                fontFamily = DisplayFontFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
            )
        }
        content()
    }
}

@Composable
private fun SetupStepRow(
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

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
            .border(
                1.dp,
                if (selected) colors.primary else colors.outlineVariant,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) colors.primary else colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
