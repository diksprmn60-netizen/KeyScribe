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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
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
import com.example.text.TextShortcut
import com.example.text.TextShortcutsRepository
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

/**
 * Settings section for Offline Text Prediction Bar and customizable Smart Text Abbreviations
 * (e.g., type "omg" -> "Oh my goodness", "addr" -> full saved address).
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
    var feedbackMsg by remember { mutableStateOf<String?>(null) }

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

        // Add or edit shortcut form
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
                text = "Add or update shortcut",
                fontFamily = DisplayFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = triggerDraft,
                    onValueChange = { triggerDraft = it.replace(" ", "").take(16) },
                    label = { Text("Trigger") },
                    placeholder = { Text("addr") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(0.36f)
                        .testTag("shortcut_trigger_input"),
                )
                OutlinedTextField(
                    value = expansionDraft,
                    onValueChange = { expansionDraft = it.take(180) },
                    label = { Text("Full phrase") },
                    placeholder = { Text("123 Main St...") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(0.64f)
                        .testTag("shortcut_expansion_input"),
                )
            }
            Button(
                onClick = {
                    val cleanT = TextShortcutsRepository.normalizeTrigger(triggerDraft)
                    val cleanE = expansionDraft.trim()
                    if (cleanT.isEmpty() || cleanE.isEmpty()) {
                        feedbackMsg = "Enter both a short trigger and a full phrase."
                        return@Button
                    }
                    scope.launch {
                        shortcutsRepository.upsert(cleanT, cleanE, enabled = true)
                        feedbackMsg = "Saved \"$cleanT\" → \"$cleanE\""
                        triggerDraft = ""
                        expansionDraft = ""
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("shortcut_save_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Save Shortcut", fontSize = 12.sp)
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

        // Saved shortcuts list
        Text(
            text = "Saved shortcuts (${shortcuts.size})",
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurface,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            shortcuts.forEach { shortcut ->
                ShortcutRow(
                    shortcut = shortcut,
                    onToggle = { enabled ->
                        scope.launch { shortcutsRepository.setEnabled(shortcut.trigger, enabled) }
                    },
                    onEdit = {
                        triggerDraft = shortcut.trigger
                        expansionDraft = shortcut.expansion
                        feedbackMsg = "Editing \"${shortcut.trigger}\" above."
                    },
                    onDelete = {
                        scope.launch {
                            shortcutsRepository.delete(shortcut.trigger)
                            feedbackMsg = "Removed \"${shortcut.trigger}\""
                        }
                    },
                )
            }
        }

        OutlinedButton(
            onClick = {
                scope.launch {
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
    }
}

@Composable
private fun ShortcutRow(
    shortcut: TextShortcut,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.background)
            .border(0.75.dp, colors.outlineVariant, RoundedCornerShape(12.dp))
            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(
                    if (shortcut.enabled) colors.primaryContainer else colors.surfaceVariant
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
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
            text = shortcut.expansion,
            style = MaterialTheme.typography.bodySmall,
            color = if (shortcut.enabled) colors.onSurface else colors.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = shortcut.enabled,
            onCheckedChange = onToggle,
        )
        IconButton(onClick = onEdit, modifier = Modifier.testTag("shortcut_edit_${shortcut.trigger}")) {
            Icon(
                Icons.Filled.Edit,
                contentDescription = "Edit ${shortcut.trigger}",
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.testTag("shortcut_delete_${shortcut.trigger}")) {
            Icon(
                Icons.Filled.DeleteOutline,
                contentDescription = "Delete ${shortcut.trigger}",
                tint = colors.error,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
