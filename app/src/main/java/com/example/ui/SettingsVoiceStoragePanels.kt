package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.TinyAsrBridgeInfo
import com.example.ai.VoiceLanguageCatalog
import com.example.ai.VoiceLanguageManager
import com.example.ai.VoiceLanguageStatus
import com.example.ai.VoicePackStatus
import com.example.data.AppUpdateManager
import com.example.data.KeyboardSettings
import com.example.data.MiniWindowState
import com.example.data.SettingsRepository
import com.example.data.ToolVersionEntity
import com.example.data.ToolVersionStatus
import com.example.data.VoiceEngineMode
import com.example.ime.FloatingOverlayService
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun VoiceAndMiniDeckPanel(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    miniWindowState: MiniWindowState,
    onOpenSubPage: (SettingsSubPage) -> Unit,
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
        }

        SectionCard(title = stringResource(R.string.settings_subpages_section_title), icon = Icons.Filled.Tune) {
            SubSettingNavRow(
                subPage = SettingsSubPage.VOICE_TINYASR_PACKS,
                summaryBadge = if (settings.tinyAsrCustomUrl.isNotBlank()) "Custom URL saved" else "On-device fallback ready",
                onClick = { onOpenSubPage(SettingsSubPage.VOICE_TINYASR_PACKS) },
            )
            SubSettingNavRow(
                subPage = SettingsSubPage.VOICE_LANGUAGES,
                summaryBadge = "Active: ${settings.activeVoiceLanguageTag} · ${settings.selectedVoiceLanguages.size} selected",
                onClick = { onOpenSubPage(SettingsSubPage.VOICE_LANGUAGES) },
            )
            SubSettingNavRow(
                subPage = SettingsSubPage.VOICE_NOTCH_OVERLAY,
                summaryBadge = when {
                    miniWindowState.isOverlayActive -> "Dynamic Island active"
                    settings.enableSystemOverlay -> "Overlay enabled"
                    else -> "Overlay off"
                },
                onClick = { onOpenSubPage(SettingsSubPage.VOICE_NOTCH_OVERLAY) },
            )
            SubSettingNavRow(
                subPage = SettingsSubPage.VOICE_HARDWARE_SHORTCUTS,
                summaryBadge = if (settings.enableHardwareShortcuts) "Shortcuts On" else "Shortcuts Off",
                onClick = { onOpenSubPage(SettingsSubPage.VOICE_HARDWARE_SHORTCUTS) },
            )
        }

        ToggleRow(
            title = "Allow floating Dynamic Island overlay",
            subtitle = "Top-notch floating overlay for voice, math & capture over other apps",
            checked = settings.enableSystemOverlay,
            onCheckedChange = { enabled ->
                scope.launch { settingsRepository.setEnableSystemOverlay(enabled) }
                if (!enabled && miniWindowState.isOverlayActive) {
                    FloatingOverlayService.stop(context)
                }
            },
        )
    }
}

@Composable
internal fun VoiceTinyAsrSubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    tinyAsrInfo: TinyAsrBridgeInfo,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TinyAsrPacksSection(
            settings = settings,
            settingsRepository = settingsRepository,
        )
        SectionCard(title = "TinyASR Native Bridge Note", icon = Icons.Filled.GraphicEq) {
            Text(tinyAsrInfo.modelFormat, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
            Text(tinyAsrInfo.buildNote, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun VoiceLanguagesSubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    voiceLangManager: VoiceLanguageManager,
    voiceLangStatuses: Map<String, VoiceLanguageStatus>,
    scope: CoroutineScope,
) {
    val colors = MaterialTheme.colorScheme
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
                    val tierLabel = if (option.isCoreDefault) "Core" else "Downloadable"
                    Text(
                        text = if (isActive) "Active · $tierLabel · $statusLabel" else "$tierLabel · $statusLabel",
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
}

@Composable
internal fun VoiceNotchOverlaySubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    miniWindowState: MiniWindowState,
    hasOverlayPermission: Boolean,
    overlayNotice: String?,
    onOverlayNotice: (String) -> Unit,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Dynamic Island & Auto-Collapse", icon = Icons.Filled.Layers) {
            ToggleRow(
                title = "Collapse on external keyboard/mouse",
                subtitle = "Shrinks keyboard to the top Dynamic Island notch when peripherals connect",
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
                subtitle = "Draggable top-notch overlay for voice, math & capture over other apps",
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

        SectionCard(
            title = stringResource(R.string.notch_credit_title),
            icon = Icons.Filled.AutoAwesome,
        ) {
            Text(
                text = stringResource(R.string.notch_credit_body),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = "https://nochu.app/ · https://www.reddit.com/user/Abster2970/",
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = colors.primary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://nochu.app/"))
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("settings_notch_site_link"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(stringResource(R.string.notch_credit_site_label), fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = {
                        val intent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://www.reddit.com/user/Abster2970/"),
                        )
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("settings_notch_creator_link"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(stringResource(R.string.notch_credit_creator_label), fontSize = 11.sp)
                }
            }
            OutlinedButton(
                onClick = {
                    val intent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.reddit.com/r/windowsapps/comments/1yuhb02/i_made_a_notch_for_windows_you_can_pull_off_fling/"),
                    )
                    runCatching { context.startActivity(intent) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_notch_credit_link"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(stringResource(R.string.notch_credit_link_label), fontSize = 12.sp)
            }
        }
    }
}

@Composable
internal fun VoiceHardwareShortcutsSubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    scope: CoroutineScope,
) {
    val colors = MaterialTheme.colorScheme
    SectionCard(title = "Hardware Shortcuts & Autofill", icon = Icons.Filled.Tune) {
        ToggleRow(
            title = "Hardware keyboard shortcuts",
            subtitle = "Ctrl+Shift combos for notch, voice, capture, math, pad & vault",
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
            Text("Ctrl+Shift+Space  →  Collapse / Expand notch", fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.onSurface)
            Text("Ctrl+Shift+V  →  Live Voice mini-bar", fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.onSurface)
            Text("Ctrl+Shift+S  →  Capture current screen", fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.onSurface)
            Text("Ctrl+Shift+M  →  Math Solver pad", fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.onSurface)
            Text("Ctrl+Shift+T  →  Trackpad & pointer", fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.onSurface)
            Text("Ctrl+Shift+C  →  Clipboard Vault", fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.onSurface)
        }
    }
}

@Composable
internal fun StorageAndUpdatesDeckPanel(
    settings: KeyboardSettings,
    toolVersions: List<ToolVersionEntity>,
    lastCheckText: String,
    isCheckingUpdates: Boolean,
    onCheckUpdates: () -> Unit,
    updateStatusBanner: String?,
    backupBanner: String?,
    onExportBackup: () -> Unit,
    onOpenSubPage: (SettingsSubPage) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val pendingUpdates = toolVersions.count {
        it.status == ToolVersionStatus.UPDATE_AVAILABLE || it.status == ToolVersionStatus.NOT_INSTALLED
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AppUpdateBannerCard(
            compact = false,
            onCheckNowRequested = onCheckUpdates,
            isChecking = isCheckingUpdates,
        )
        SectionCard(title = "Quick Storage & Updates", icon = Icons.Filled.Storage) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("Last update check", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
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
            UpdateNotificationPermissionPrompt()
            AnimatedVisibility(visible = updateStatusBanner != null) {
                Text(
                    text = updateStatusBanner.orEmpty(),
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = colors.primary,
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

        SectionCard(title = stringResource(R.string.settings_subpages_section_title), icon = Icons.Filled.Tune) {
            SubSettingNavRow(
                subPage = SettingsSubPage.STORAGE_VAULT_EXPORT,
                summaryBadge = "${settings.totalVaultLimitMb} MB limit · Notes: .${settings.defaultNoteExportFormat}",
                onClick = { onOpenSubPage(SettingsSubPage.STORAGE_VAULT_EXPORT) },
            )
            SubSettingNavRow(
                subPage = SettingsSubPage.STORAGE_UPDATES_MODELS,
                summaryBadge = if (pendingUpdates > 0) "${toolVersions.size} tools · $pendingUpdates need action" else "${toolVersions.size} tools · All ready",
                onClick = { onOpenSubPage(SettingsSubPage.STORAGE_UPDATES_MODELS) },
            )
        }
    }
}

@Composable
internal fun StorageVaultExportSubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    backupBanner: String?,
    onExportBackup: () -> Unit,
    onExportEncryptedBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    scope: CoroutineScope,
) {
    val colors = MaterialTheme.colorScheme
    SectionCard(title = "Offline Vault Storage Limit", icon = Icons.Filled.Storage) {
        Text(
            text = "Text snippets & history encrypted at rest (AES-256-GCM · AndroidKeyStore)",
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            color = colors.tertiary,
            modifier = Modifier.testTag("vault_encrypted_status_badge"),
        )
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
            Text("Export JSON Backup (Macros + Vault)")
        }
        OutlinedButton(
            onClick = onExportEncryptedBackup,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("settings_export_encrypted_backup"),
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.size(6.dp))
            Text("Export Encrypted Backup (.ksb)")
        }
        OutlinedButton(
            onClick = onImportBackup,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("settings_import_backup"),
        ) {
            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.size(6.dp))
            Text("Import Backup (.json / .ksb)")
        }
        AnimatedVisibility(visible = backupBanner != null) {
            Text(backupBanner.orEmpty(), fontFamily = MonoFontFamily, fontSize = 11.sp, color = colors.tertiary)
        }
    }
}

@Composable
internal fun StorageUpdatesModelsSubPage(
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
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val availableAppUpdate by AppUpdateManager.availableUpdate.collectAsStateWithLifecycle()

    AppUpdateBannerCard(
        compact = false,
        onCheckNowRequested = onCheckUpdates,
        isChecking = isCheckingUpdates,
    )
    SectionCard(title = "Versions & Updates", icon = Icons.Filled.SystemUpdate) {
        ToggleRow(
            title = "Auto-check for updates",
            subtitle = "Checks data, offline ML models & GitHub APK releases every 6h on launch",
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
        UpdateNotificationPermissionPrompt()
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
                if (tool.toolKey == "app_core" &&
                    tool.status == ToolVersionStatus.UPDATE_AVAILABLE &&
                    availableAppUpdate != null
                ) {
                    val readyUpdate = availableAppUpdate!!
                    Button(
                        onClick = { scope.launch { AppUpdateManager.downloadAndInstall(context, readyUpdate) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_app_core_download_install"),
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Download & Install v${readyUpdate.versionName}", fontSize = 12.sp)
                    }
                }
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

@Composable
private fun UpdateNotificationPermissionPrompt() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        granted = isGranted
    }
    if (!granted) {
        OutlinedButton(
            onClick = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("settings_allow_update_notifications"),
        ) {
            Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.size(6.dp))
            Text("Allow Update Notifications", fontSize = 12.sp)
        }
    }
}
