package com.example.ui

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Spellcheck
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
import com.example.text.AutoCorrectRule
import com.example.text.TextShortcut
import com.example.text.TextShortcutsRepository
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

private enum class DictionaryTab {
    SHORTCUTS,
    AUTOCORRECT,
}

@Composable
internal fun UserDictionarySubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    shortcutsRepository: TextShortcutsRepository,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val shortcuts by shortcutsRepository.shortcutsFlow.collectAsState(
        initial = TextShortcutsRepository.STARTER_SHORTCUTS
    )
    val autoCorrectRules by shortcutsRepository.autoCorrectRulesFlow.collectAsState(
        initial = TextShortcutsRepository.STARTER_AUTOCORRECT_RULES
    )

    var activeTab by remember { mutableStateOf(DictionaryTab.SHORTCUTS) }
    var searchQuery by remember { mutableStateOf("") }
    var keyDraft by remember { mutableStateOf("") }
    var valueDraft by remember { mutableStateOf("") }
    var editingOriginalKey by remember { mutableStateOf<String?>(null) }
    var feedbackMsg by remember { mutableStateOf<String?>(null) }

    val genZTriggers = remember { TextShortcutsRepository.GENZ_ID_SHORTCUTS.map { it.trigger }.toSet() }
    val genZTypos = remember { TextShortcutsRepository.GENZ_ID_AUTOCORRECT_RULES.map { it.typo }.toSet() }

    val filteredShortcuts = remember(shortcuts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) shortcuts
        else shortcuts.filter { it.trigger.contains(q) || it.expansion.lowercase().contains(q) }
    }
    val filteredAutoCorrect = remember(autoCorrectRules, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) autoCorrectRules
        else autoCorrectRules.filter { it.typo.contains(q) || it.replacement.lowercase().contains(q) }
    }

    fun clearDraft() {
        keyDraft = ""
        valueDraft = ""
        editingOriginalKey = null
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Quick behavior switches + Gen Z Indo pack loader
        SectionCard(
            title = stringResource(R.string.sub_typing_user_dict_title),
            icon = Icons.Filled.Book,
        ) {
            ToggleRow(
                title = stringResource(R.string.auto_expand_title),
                subtitle = stringResource(R.string.auto_expand_subtitle),
                checked = settings.autoExpandShortcuts,
                onCheckedChange = { scope.launch { settingsRepository.setAutoExpandShortcuts(it) } },
            )
            ToggleRow(
                title = stringResource(R.string.autocorrect_auto_apply_title),
                subtitle = stringResource(R.string.autocorrect_auto_apply_subtitle),
                checked = settings.autoApplyAutocorrectOnSpace,
                onCheckedChange = { scope.launch { settingsRepository.setAutoApplyAutocorrectOnSpace(it) } },
            )
            FilledTonalButton(
                onClick = {
                    scope.launch {
                        val (addedS, addedR) = shortcutsRepository.addGenZIndoPack()
                        feedbackMsg = if (addedS + addedR > 0) {
                            "Added $addedS Gen Z shortcuts & $addedR auto-correct fixes."
                        } else {
                            "Gen Z Indo Kekinian Pack is already active."
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("dict_load_genz_pack"),
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text(stringResource(R.string.dict_genz_pack_btn), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                text = stringResource(R.string.dict_genz_pack_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }

        // Tab Switcher: Shortcut Words vs Auto-Correct Replacements
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surfaceVariant)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DictionaryTabChip(
                label = "${stringResource(R.string.dict_tab_shortcuts)} (${shortcuts.size})",
                selected = activeTab == DictionaryTab.SHORTCUTS,
                onClick = {
                    activeTab = DictionaryTab.SHORTCUTS
                    clearDraft()
                    feedbackMsg = null
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("dict_tab_shortcuts"),
            )
            DictionaryTabChip(
                label = "${stringResource(R.string.dict_tab_autocorrect)} (${autoCorrectRules.size})",
                selected = activeTab == DictionaryTab.AUTOCORRECT,
                onClick = {
                    activeTab = DictionaryTab.AUTOCORRECT
                    clearDraft()
                    feedbackMsg = null
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("dict_tab_autocorrect"),
            )
        }

        // Add / Edit Card
        SectionCard(
            title = when {
                editingOriginalKey != null -> stringResource(R.string.dict_edit_heading, editingOriginalKey!!)
                activeTab == DictionaryTab.SHORTCUTS -> stringResource(R.string.dict_add_shortcut_heading)
                else -> stringResource(R.string.dict_add_autocorrect_heading)
            },
            icon = if (activeTab == DictionaryTab.SHORTCUTS) Icons.Filled.AutoAwesome else Icons.Filled.Spellcheck,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = {
                        val maxKey = if (activeTab == DictionaryTab.SHORTCUTS) {
                            TextShortcutsRepository.MAX_TRIGGER_LENGTH
                        } else {
                            20
                        }
                        keyDraft = it.replace(" ", "").take(maxKey)
                    },
                    label = {
                        Text(
                            stringResource(
                                if (activeTab == DictionaryTab.SHORTCUTS) R.string.dict_trigger_label
                                else R.string.dict_typo_label
                            )
                        )
                    },
                    placeholder = {
                        Text(if (activeTab == DictionaryTab.SHORTCUTS) "/sig" else "gskn")
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(0.38f)
                        .testTag("dict_key_input"),
                )
                OutlinedTextField(
                    value = valueDraft,
                    onValueChange = {
                        val maxVal = if (activeTab == DictionaryTab.SHORTCUTS) {
                            TextShortcutsRepository.MAX_EXPANSION_LENGTH
                        } else {
                            180
                        }
                        valueDraft = it.take(maxVal)
                    },
                    label = {
                        Text(
                            stringResource(
                                if (activeTab == DictionaryTab.SHORTCUTS) R.string.dict_expansion_label
                                else R.string.dict_replacement_label
                            )
                        )
                    },
                    placeholder = {
                        Text(if (activeTab == DictionaryTab.SHORTCUTS) "Ya guys ya" else "gaskeun")
                    },
                    singleLine = activeTab != DictionaryTab.SHORTCUTS,
                    maxLines = if (activeTab == DictionaryTab.SHORTCUTS) 4 else 1,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(0.62f)
                        .testTag("dict_value_input"),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        val cleanKey = TextShortcutsRepository.normalizeTrigger(keyDraft)
                        val cleanVal = valueDraft.trim()
                        if (cleanKey.isEmpty() || cleanVal.isEmpty()) {
                            feedbackMsg = "Please enter both fields."
                            return@Button
                        }
                        val prev = editingOriginalKey
                        scope.launch {
                            if (activeTab == DictionaryTab.SHORTCUTS) {
                                val existing = shortcuts.firstOrNull { it.trigger == (prev ?: cleanKey) }
                                shortcutsRepository.upsert(
                                    trigger = cleanKey,
                                    expansion = cleanVal,
                                    enabled = existing?.enabled ?: true,
                                    previousTrigger = prev,
                                    category = existing?.category ?: "General",
                                    appendSpace = existing?.appendSpace ?: true,
                                )
                            } else {
                                shortcutsRepository.upsertAutoCorrect(cleanKey, cleanVal, enabled = true, previousTypo = prev)
                            }
                            feedbackMsg = "Saved \"$cleanKey\" → \"$cleanVal\""
                            clearDraft()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("dict_save_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        stringResource(
                            if (editingOriginalKey != null) R.string.dict_update_btn else R.string.dict_save_btn
                        ),
                        fontSize = 13.sp,
                    )
                }
                if (editingOriginalKey != null) {
                    OutlinedButton(
                        onClick = { clearDraft() },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("dict_cancel_edit_button"),
                    ) {
                        Text(stringResource(R.string.dict_cancel_edit_btn), fontSize = 13.sp)
                    }
                }
            }
            feedbackMsg?.let { msg ->
                Text(
                    text = msg,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = colors.tertiary,
                )
            }
        }

        // Search & Entries List
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(stringResource(R.string.dict_search_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dict_search_input"),
        )

        if (activeTab == DictionaryTab.SHORTCUTS) {
            if (filteredShortcuts.isEmpty()) {
                DictionaryEmptyState(stringResource(R.string.dict_empty_search))
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredShortcuts.forEach { entry ->
                        DictionaryEntryRow(
                            sourceKey = entry.trigger,
                            targetValue = entry.expansion,
                            enabled = entry.enabled,
                            isGenZ = entry.trigger in genZTriggers,
                            onToggle = { on ->
                                scope.launch { shortcutsRepository.setEnabled(entry.trigger, on) }
                            },
                            onEdit = {
                                keyDraft = entry.trigger
                                valueDraft = entry.expansion
                                editingOriginalKey = entry.trigger
                                feedbackMsg = null
                            },
                            onDelete = {
                                if (editingOriginalKey == entry.trigger) clearDraft()
                                scope.launch {
                                    shortcutsRepository.delete(entry.trigger)
                                    feedbackMsg = "Removed \"${entry.trigger}\""
                                }
                            },
                        )
                    }
                }
            }
        } else {
            if (filteredAutoCorrect.isEmpty()) {
                DictionaryEmptyState(stringResource(R.string.dict_empty_search))
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredAutoCorrect.forEach { rule ->
                        DictionaryEntryRow(
                            sourceKey = rule.typo,
                            targetValue = rule.replacement,
                            enabled = rule.enabled,
                            isGenZ = rule.typo in genZTypos,
                            onToggle = { on ->
                                scope.launch { shortcutsRepository.setAutoCorrectEnabled(rule.typo, on) }
                            },
                            onEdit = {
                                keyDraft = rule.typo
                                valueDraft = rule.replacement
                                editingOriginalKey = rule.typo
                                feedbackMsg = null
                            },
                            onDelete = {
                                if (editingOriginalKey == rule.typo) clearDraft()
                                scope.launch {
                                    shortcutsRepository.deleteAutoCorrect(rule.typo)
                                    feedbackMsg = "Removed \"${rule.typo}\""
                                }
                            },
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = {
                scope.launch {
                    clearDraft()
                    if (activeTab == DictionaryTab.SHORTCUTS) {
                        shortcutsRepository.resetDefaults()
                        feedbackMsg = "Restored starter shortcuts."
                    } else {
                        shortcutsRepository.resetAutoCorrectDefaults()
                        feedbackMsg = "Restored starter auto-corrections."
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("dict_reset_button"),
        ) {
            Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                stringResource(
                    if (activeTab == DictionaryTab.SHORTCUTS) R.string.dict_reset_shortcuts_btn
                    else R.string.dict_reset_autocorrect_btn
                ),
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
private fun DictionaryTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.primary else colors.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DictionaryEntryRow(
    sourceKey: String,
    targetValue: String,
    enabled: Boolean,
    isGenZ: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(0.8.dp, colors.outlineVariant, RoundedCornerShape(12.dp))
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (enabled) colors.primaryContainer else colors.surfaceVariant)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = sourceKey,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) colors.primary else colors.onSurfaceVariant,
                )
            }
            if (isGenZ) {
                Text(
                    text = stringResource(R.string.dict_badge_genz),
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.tertiary,
                )
            }
        }
        Text(
            text = "→ $targetValue",
            style = MaterialTheme.typography.bodySmall,
            color = if (enabled) colors.onSurface else colors.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = enabled,
            onCheckedChange = onToggle,
        )
        IconButton(
            onClick = onEdit,
            modifier = Modifier.testTag("dict_edit_$sourceKey"),
        ) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = "Edit $sourceKey",
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag("dict_delete_$sourceKey"),
        ) {
            Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = "Delete $sourceKey",
                tint = colors.error,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun DictionaryEmptyState(message: String) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceVariant.copy(alpha = 0.4f))
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.Book,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}
