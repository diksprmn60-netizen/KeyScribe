package com.example.ui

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.KeyboardSettings
import com.example.data.SettingsRepository
import com.example.text.MacroCategories
import com.example.text.TextShortcut
import com.example.text.TextShortcutsRepository
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.example.data.KeyScribeBackupManager
import com.example.data.VaultCrypto
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

private const val SETTINGS_FILTER_ALL = "All"
private const val SETTINGS_FILTER_TOP = "Top Used"

/**
 * Settings section for Offline Text Prediction Bar and Quick Text Snippets / Macros
 * (plain abbreviations like "omg" -> "Oh my goodness" and rich multi-line/dynamic
 * templates like "/sig" with {{date}}, {{time}}, {{day}}, and {{clipboard}}).
 */
@Composable
fun TextShortcutsSettingsSection(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    shortcutsRepository: TextShortcutsRepository,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val shortcuts by shortcutsRepository.shortcutsFlow.collectAsState(
        initial = TextShortcutsRepository.STARTER_SHORTCUTS
    )

    var triggerDraft by remember { mutableStateOf("") }
    var expansionDraft by remember { mutableStateOf("") }
    var categoryDraft by remember { mutableStateOf(MacroCategories.REPLIES) }
    var appendSpaceDraft by remember { mutableStateOf(true) }
    var editingOriginalTrigger by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(SETTINGS_FILTER_ALL) }
    val context = LocalContext.current
    var feedbackMsg by remember { mutableStateOf<String?>(null) }
    var pendingExportPassphrase by remember { mutableStateOf<String?>(null) }
    var showExportPassDialog by remember { mutableStateOf(false) }
    var pendingImportPayload by remember { mutableStateOf<String?>(null) }
    var passphraseDraft by remember { mutableStateOf("") }
    var passphraseError by remember { mutableStateOf<String?>(null) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = KeyScribeBackupManager.encodeShortcutsBundleJson(
                        shortcuts = shortcutsRepository.getShortcutsSnapshot(),
                        autoCorrectRules = shortcutsRepository.getAutoCorrectSnapshot(),
                    )
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file.")
                }.onSuccess {
                    feedbackMsg = "Exported macros & auto-correct rules (.json)."
                }.onFailure { err ->
                    feedbackMsg = "Export failed: ${err.localizedMessage}"
                }
            }
        }
    }

    val exportEncryptedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val pass = pendingExportPassphrase
        pendingExportPassphrase = null
        if (uri != null && !pass.isNullOrEmpty()) {
            scope.launch {
                runCatching {
                    val json = KeyScribeBackupManager.encodeShortcutsBundleJson(
                        shortcuts = shortcutsRepository.getShortcutsSnapshot(),
                        autoCorrectRules = shortcutsRepository.getAutoCorrectSnapshot(),
                    )
                    val encrypted = VaultCrypto.encryptBackupWithPassphrase(json, pass).getOrThrow()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(encrypted.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file.")
                }.onSuccess {
                    feedbackMsg = "Exported encrypted macro backup (.ksb)."
                }.onFailure { err ->
                    feedbackMsg = "Encrypted export failed: ${err.localizedMessage}"
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val content = context.contentResolver.openInputStream(uri)?.use { inp ->
                        inp.readBytes().toString(Charsets.UTF_8)
                    } ?: error("Could not read selected file.")
                    if (VaultCrypto.isEncryptedBackup(content)) {
                        passphraseDraft = ""
                        passphraseError = null
                        pendingImportPayload = content
                    } else {
                        val summary = KeyScribeBackupManager.importPayload(
                            rawContent = content,
                            passphrase = null,
                            shortcutsRepository = shortcutsRepository,
                        ).getOrThrow()
                        feedbackMsg = "Imported ${summary.shortcutsImported} macros & ${summary.autoCorrectImported} rules."
                    }
                }.onFailure { err ->
                    feedbackMsg = "Import failed: ${err.localizedMessage}"
                }
            }
        }
    }

    val availableFilters = remember(shortcuts) {
        val present = shortcuts.map { it.category }.toSet()
        listOf(SETTINGS_FILTER_ALL, SETTINGS_FILTER_TOP) + MacroCategories.ALL.filter { it in present }
    }

    val filteredShortcuts = remember(shortcuts, searchQuery, selectedFilter) {
        val q = searchQuery.trim().lowercase()
        val matched = shortcuts.filter { s ->
            val okFilter = when (selectedFilter) {
                SETTINGS_FILTER_ALL -> true
                SETTINGS_FILTER_TOP -> s.usageCount > 0
                else -> s.category.equals(selectedFilter, ignoreCase = true)
            }
            val okQuery = q.isEmpty() ||
                s.trigger.contains(q) ||
                s.expansion.lowercase().contains(q) ||
                s.category.lowercase().contains(q)
            okFilter && okQuery
        }
        if (selectedFilter == SETTINGS_FILTER_TOP) {
            matched.sortedWith(compareByDescending<TextShortcut> { it.usageCount }.thenByDescending { it.lastUsedAt })
        } else {
            matched
        }
    }

    val hasLivePreview = remember(expansionDraft) {
        TextShortcutsRepository.hasDynamicVariables(expansionDraft)
    }
    val previewOutput = remember(expansionDraft) {
        if (hasLivePreview) {
            TextShortcutsRepository.resolveMacros(
                template = expansionDraft,
                clipboardText = "[clipboard text]",
            )
        } else {
            ""
        }
    }

    fun clearDraft() {
        triggerDraft = ""
        expansionDraft = ""
        categoryDraft = MacroCategories.REPLIES
        appendSpaceDraft = true
        editingOriginalTrigger = null
    }

    SectionCard(
        title = stringResource(R.string.shortcuts_section_title),
        icon = Icons.Filled.AutoFixHigh,
    ) {
        ToggleRow(
            title = stringResource(R.string.prediction_bar_title),
            subtitle = stringResource(R.string.prediction_bar_subtitle),
            checked = settings.showPredictionBar,
            onCheckedChange = { scope.launch { settingsRepository.setShowPredictionBar(it) } },
        )
        ToggleRow(
            title = stringResource(R.string.auto_expand_title),
            subtitle = stringResource(R.string.auto_expand_subtitle),
            checked = settings.autoExpandShortcuts,
            onCheckedChange = { scope.launch { settingsRepository.setAutoExpandShortcuts(it) } },
        )

        FilledTonalButton(
            onClick = {
                scope.launch {
                    val added = shortcutsRepository.addStarterMacroPack()
                    feedbackMsg = if (added > 0) {
                        "Added $added reply & work macro templates."
                    } else {
                        "All starter macro templates are already saved."
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("macro_add_starter_pack"),
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text(stringResource(R.string.macros_templates_btn), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }

        // Add or edit macro form
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.background)
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (editingOriginalTrigger != null) {
                    "Editing macro \"$editingOriginalTrigger\""
                } else {
                    "Add or update macro"
                },
                fontFamily = DisplayFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
            )

            OutlinedTextField(
                value = triggerDraft,
                onValueChange = {
                    triggerDraft = it.replace(" ", "").take(TextShortcutsRepository.MAX_TRIGGER_LENGTH)
                },
                label = { Text("Shortcut trigger (e.g. /sig, ;addr, omw)") },
                placeholder = { Text("/sig") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("shortcut_trigger_input"),
            )

            OutlinedTextField(
                value = expansionDraft,
                onValueChange = {
                    expansionDraft = it.take(TextShortcutsRepository.MAX_EXPANSION_LENGTH)
                },
                label = { Text("Full message (${expansionDraft.length}/${TextShortcutsRepository.MAX_EXPANSION_LENGTH})") },
                placeholder = { Text("Best regards,\nYour Name\n{{date}}") },
                minLines = 2,
                maxLines = 5,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("shortcut_expansion_input"),
            )

            // Dynamic variable inserter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextShortcutsRepository.MACRO_PLACEHOLDERS.forEach { ph ->
                    Box(
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.primaryContainer)
                            .clickable {
                                expansionDraft = (expansionDraft + ph.token)
                                    .take(TextShortcutsRepository.MAX_EXPANSION_LENGTH)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("macro_var_${ph.label.lowercase().replace(" ", "_").replace("&", "and")}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "+ ${ph.token}",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = hasLivePreview) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceVariant.copy(alpha = 0.55f))
                        .border(0.75.dp, colors.primary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = stringResource(R.string.macros_preview_label),
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary,
                    )
                    Text(
                        text = previewOutput,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurface,
                    )
                }
            }

            // Category selector chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MacroCategories.ALL.forEach { cat ->
                    val selected = categoryDraft == cat
                    Box(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) colors.primary else colors.surfaceVariant)
                            .clickable { categoryDraft = cat }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("macro_cat_${cat.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = cat,
                            fontFamily = DisplayFontFamily,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                        )
                    }
                }
            }

            ToggleRow(
                title = stringResource(R.string.macros_append_space_title),
                subtitle = stringResource(R.string.macros_append_space_subtitle),
                checked = appendSpaceDraft,
                onCheckedChange = { appendSpaceDraft = it },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        val cleanT = TextShortcutsRepository.normalizeTrigger(triggerDraft)
                        val cleanE = expansionDraft.trim()
                        if (cleanT.isEmpty() || cleanE.isEmpty()) {
                            feedbackMsg = "Enter both a shortcut trigger and a message."
                            return@Button
                        }
                        val prev = editingOriginalTrigger
                        val cat = categoryDraft
                        val sp = appendSpaceDraft
                        scope.launch {
                            shortcutsRepository.upsert(
                                trigger = cleanT,
                                expansion = cleanE,
                                enabled = true,
                                previousTrigger = prev,
                                category = cat,
                                appendSpace = sp,
                            )
                            feedbackMsg = "Saved \"$cleanT\" (${cat})"
                            clearDraft()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("shortcut_save_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = stringResource(
                            if (editingOriginalTrigger != null) R.string.macros_update_btn
                            else R.string.macros_save_btn
                        ),
                        fontSize = 12.sp,
                    )
                }
                if (editingOriginalTrigger != null) {
                    OutlinedButton(
                        onClick = { clearDraft() },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("shortcut_cancel_edit_button"),
                    ) {
                        Text(stringResource(R.string.macros_cancel_btn), fontSize = 12.sp)
                    }
                }
            }

            feedbackMsg?.let {
                Text(
                    text = it,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = colors.tertiary,
                )
            }
        }

        // Search & category filter bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(stringResource(R.string.macros_search_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shortcut_search_input"),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            availableFilters.forEach { filter ->
                val selected = selectedFilter == filter
                Box(
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) colors.primary else colors.surfaceVariant)
                        .clickable { selectedFilter = filter }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("shortcut_filter_${filter.lowercase().replace(" ", "_")}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = filter,
                        fontFamily = DisplayFontFamily,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                    )
                }
            }
        }

        // Saved macros list
        Text(
            text = "Saved macros (${filteredShortcuts.size}/${shortcuts.size})",
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurface,
        )
        if (filteredShortcuts.isEmpty()) {
            Text(
                text = stringResource(R.string.macros_empty_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                filteredShortcuts.forEach { shortcut ->
                    ShortcutRow(
                        shortcut = shortcut,
                        onToggle = { enabled ->
                            scope.launch { shortcutsRepository.setEnabled(shortcut.trigger, enabled) }
                        },
                        onEdit = {
                            triggerDraft = shortcut.trigger
                            expansionDraft = shortcut.expansion
                            categoryDraft = shortcut.category
                            appendSpaceDraft = shortcut.appendSpace
                            editingOriginalTrigger = shortcut.trigger
                            feedbackMsg = "Editing \"${shortcut.trigger}\" above."
                        },
                        onDelete = {
                            if (editingOriginalTrigger == shortcut.trigger) clearDraft()
                            scope.launch {
                                shortcutsRepository.delete(shortcut.trigger)
                                feedbackMsg = "Removed \"${shortcut.trigger}\""
                            }
                        },
                    )
                }
            }
        }

        OutlinedButton(
            onClick = {
                scope.launch {
                    clearDraft()
                    shortcutsRepository.resetDefaults()
                    feedbackMsg = "Restored starter EN & ID shortcuts."
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("shortcut_reset_defaults"),
        ) {
            Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.size(6.dp))
            Text(stringResource(R.string.shortcuts_reset_defaults), fontSize = 12.sp)
        }

        // Backup & Restore (JSON + AES-GCM encrypted .ksb)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = { exportJsonLauncher.launch("keyscribe_macros.json") },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("macros_export_json_btn"),
            ) {
                Icon(Icons.Filled.SaveAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text("Export JSON", fontSize = 11.sp, maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    passphraseDraft = ""
                    passphraseError = null
                    showExportPassDialog = true
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("macros_export_ksb_btn"),
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text("Encrypt .ksb", fontSize = 11.sp, maxLines = 1)
            }
        }
        OutlinedButton(
            onClick = { importBackupLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*")) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("macros_import_backup_btn"),
        ) {
            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.size(6.dp))
            Text(stringResource(R.string.backup_import_btn), fontSize = 12.sp)
        }
    }

    if (showExportPassDialog) {
        BackupPassphraseDialog(
            title = stringResource(R.string.backup_passphrase_title),
            description = stringResource(R.string.backup_passphrase_export_desc),
            confirmLabel = "Continue",
            passphrase = passphraseDraft,
            error = passphraseError,
            onPassphraseChange = {
                passphraseDraft = it
                passphraseError = null
            },
            onDismiss = { showExportPassDialog = false },
            onConfirm = {
                if (passphraseDraft.length < VaultCrypto.MIN_PASSPHRASE_LENGTH) {
                    passphraseError = "Use at least ${VaultCrypto.MIN_PASSPHRASE_LENGTH} characters."
                } else {
                    pendingExportPassphrase = passphraseDraft
                    showExportPassDialog = false
                    exportEncryptedLauncher.launch("keyscribe_macros.ksb")
                }
            },
        )
    }

    val encryptedImport = pendingImportPayload
    if (encryptedImport != null) {
        BackupPassphraseDialog(
            title = stringResource(R.string.backup_passphrase_title),
            description = stringResource(R.string.backup_passphrase_import_desc),
            confirmLabel = "Unlock & Import",
            passphrase = passphraseDraft,
            error = passphraseError,
            onPassphraseChange = {
                passphraseDraft = it
                passphraseError = null
            },
            onDismiss = { pendingImportPayload = null },
            onConfirm = {
                scope.launch {
                    KeyScribeBackupManager.importPayload(
                        rawContent = encryptedImport,
                        passphrase = passphraseDraft,
                        shortcutsRepository = shortcutsRepository,
                    ).onSuccess { summary ->
                        pendingImportPayload = null
                        feedbackMsg = "Unlocked & imported ${summary.shortcutsImported} macros & ${summary.autoCorrectImported} rules."
                    }.onFailure {
                        passphraseError = "Wrong passphrase or corrupted .ksb file."
                    }
                }
            },
        )
    }
}

@Composable
internal fun BackupPassphraseDialog(
    title: String,
    description: String,
    confirmLabel: String,
    passphrase: String,
    error: String?,
    onPassphraseChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = onPassphraseChange,
                    label = { Text(stringResource(R.string.backup_passphrase_hint)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    isError = error != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_passphrase_input"),
                )
                if (error != null) {
                    Text(error, fontSize = 11.sp, color = colors.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.heightIn(min = 48.dp).testTag("backup_passphrase_confirm"),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun ShortcutRow(
    shortcut: TextShortcut,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isDynamic = TextShortcutsRepository.hasDynamicVariables(shortcut.expansion)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.background)
            .border(0.75.dp, colors.outlineVariant, RoundedCornerShape(12.dp))
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (shortcut.enabled) colors.primaryContainer else colors.surfaceVariant
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = shortcut.trigger,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (shortcut.enabled) colors.primary else colors.onSurfaceVariant,
                    )
                }
                Text(
                    text = shortcut.category,
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    color = colors.onSurfaceVariant,
                )
                if (isDynamic) {
                    Text(
                        text = stringResource(R.string.macros_dynamic_badge),
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.tertiary,
                    )
                }
                if (shortcut.usageCount > 0) {
                    Text(
                        text = "${shortcut.usageCount}×",
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                    )
                }
            }
            Text(
                text = shortcut.expansion.replace("\n", " ↵ "),
                style = MaterialTheme.typography.bodySmall,
                color = if (shortcut.enabled) colors.onSurface else colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(
            checked = shortcut.enabled,
            onCheckedChange = onToggle,
        )
        IconButton(onClick = onEdit, modifier = Modifier.testTag("shortcut_edit_${shortcut.trigger}")) {
            Icon(
                Icons.Filled.Edit,
                contentDescription = stringResource(R.string.macros_edit_cd, shortcut.trigger),
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.testTag("shortcut_delete_${shortcut.trigger}")) {
            Icon(
                Icons.Filled.DeleteOutline,
                contentDescription = stringResource(R.string.macros_delete_cd, shortcut.trigger),
                tint = colors.error,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

