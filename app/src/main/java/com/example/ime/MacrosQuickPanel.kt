package com.example.ime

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.text.MacroCategories
import com.example.text.TextShortcut
import com.example.text.TextShortcutsRepository
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

private const val MACRO_FILTER_ALL = "All"
private const val MACRO_FILTER_TOP = "Top Used"

/**
 * In-keyboard Quick Text Snippets / Macros picker and inline creator.
 * Lets users browse, search, filter by category/usage, 1-tap insert (with live
 * offline variable resolution), and create/edit macros without leaving their app.
 */
@Composable
fun MacrosQuickPanel(
    controller: InputController,
    shortcuts: List<TextShortcut>,
    shortcutsRepository: TextShortcutsRepository,
    isPrivateField: Boolean = false,
    onResolveClipboard: () -> String = { "" },
    onMacroInserted: (trigger: String, resolved: String) -> Unit = { _, _ -> },
    onTranslateText: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val onAccentColor = MaterialTheme.colorScheme.onPrimary
    val dangerColor = MaterialTheme.colorScheme.error
    val scope = rememberCoroutineScope()

    var selectedFilter by remember { mutableStateOf(MACRO_FILTER_ALL) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var composerOpen by remember { mutableStateOf(false) }
    var editingOriginalTrigger by remember { mutableStateOf<String?>(null) }
    var draftTrigger by remember { mutableStateOf("") }
    var draftExpansion by remember { mutableStateOf("") }
    var draftCategory by remember { mutableStateOf(MacroCategories.REPLIES) }
    var draftAppendSpace by remember { mutableStateOf(true) }
    var notice by remember { mutableStateOf<String?>(null) }

    val availableCategories = remember(shortcuts) {
        val present = shortcuts.map { it.category }.toSet()
        listOf(MACRO_FILTER_ALL, MACRO_FILTER_TOP) + MacroCategories.ALL.filter { it in present }
    }

    val filteredMacros = remember(shortcuts, selectedFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        val base = shortcuts.filter { s ->
            val matchesFilter = when (selectedFilter) {
                MACRO_FILTER_ALL -> true
                MACRO_FILTER_TOP -> s.usageCount > 0
                else -> s.category.equals(selectedFilter, ignoreCase = true)
            }
            val matchesQuery = q.isEmpty() ||
                s.trigger.contains(q) ||
                s.expansion.lowercase().contains(q) ||
                s.category.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
        if (selectedFilter == MACRO_FILTER_TOP) {
            base.sortedWith(compareByDescending<TextShortcut> { it.usageCount }.thenByDescending { it.lastUsedAt })
        } else {
            base.sortedWith(compareByDescending<TextShortcut> { it.enabled }.thenByDescending { it.usageCount })
        }
    }

    fun openNewComposer() {
        editingOriginalTrigger = null
        draftTrigger = "/"
        draftExpansion = ""
        draftCategory = MacroCategories.REPLIES
        draftAppendSpace = true
        notice = null
        composerOpen = true
    }

    fun openEditComposer(macro: TextShortcut) {
        editingOriginalTrigger = macro.trigger
        draftTrigger = macro.trigger
        draftExpansion = macro.expansion
        draftCategory = macro.category
        draftAppendSpace = macro.appendSpace
        notice = null
        composerOpen = true
    }

    fun insertMacro(macro: TextShortcut) {
        val safeClipboard = if (!isPrivateField && TextShortcutsRepository.hasDynamicVariables(macro.expansion)) {
            onResolveClipboard()
        } else {
            ""
        }
        val resolved = TextShortcutsRepository.resolveMacros(
            template = macro.expansion,
            clipboardText = safeClipboard,
        )
        val output = if (macro.appendSpace) "$resolved " else resolved
        controller.commitText(output)
        scope.launch { shortcutsRepository.recordUsed(macro.trigger) }
        onMacroInserted(macro.trigger, resolved)
        notice = "Inserted ${macro.trigger}"
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
        // Header row: count + New + Search + Templates
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.canvasBg)
                .border(0.75.dp, palette.border.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .padding(start = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.AutoFixHigh,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(16.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${shortcuts.count { it.enabled }} active macros",
                    fontFamily = DisplayFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.keyText,
                    maxLines = 1,
                )
                Text(
                    text = if (isPrivateField) stringResource(R.string.macros_private_notice) else "Tap to insert · Type code + Space",
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    color = palette.keySubText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        if (composerOpen && editingOriginalTrigger == null) composerOpen = false
                        else openNewComposer()
                    }
                    .padding(horizontal = 8.dp)
                    .testTag("macros_quick_new_btn"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (composerOpen) palette.accent else palette.accent.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = if (composerOpen && editingOriginalTrigger == null) Icons.Filled.Close else Icons.Filled.Add,
                        contentDescription = stringResource(R.string.macros_new_cd),
                        tint = if (composerOpen) onAccentColor else palette.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.macros_new_btn),
                        fontFamily = DisplayFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (composerOpen) onAccentColor else palette.accent,
                    )
                }
            }
            IconButton(
                onClick = {
                    searchOpen = !searchOpen
                    if (!searchOpen) searchQuery = ""
                },
                modifier = Modifier.testTag("macros_quick_search_toggle"),
            ) {
                Icon(
                    imageVector = if (searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                    contentDescription = stringResource(R.string.macros_search_cd),
                    tint = if (searchOpen) palette.accent else palette.keyText,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Inline search bar
        AnimatedVisibility(visible = searchOpen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.keySpecial)
                    .border(0.75.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = palette.keySubText,
                    modifier = Modifier.size(15.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.macros_search_hint),
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = palette.keySubText,
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            color = palette.keyText,
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("macros_quick_search_input"),
                    )
                }
            }
        }

        // Inline quick composer
        AnimatedVisibility(visible = composerOpen) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.keySpecial)
                    .border(1.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(0.38f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.canvasBg)
                            .border(0.75.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                    ) {
                        if (draftTrigger.isEmpty()) {
                            Text(
                                text = stringResource(R.string.macros_trigger_hint),
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = palette.keySubText,
                            )
                        }
                        BasicTextField(
                            value = draftTrigger,
                            onValueChange = {
                                draftTrigger = it.replace(" ", "").take(TextShortcutsRepository.MAX_TRIGGER_LENGTH)
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = MonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                            ),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("macros_quick_trigger_input"),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(0.62f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        TextShortcutsRepository.MACRO_PLACEHOLDERS.take(3).forEach { ph ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(palette.accent.copy(alpha = 0.14f))
                                    .border(0.6.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(7.dp))
                                    .clickable {
                                        draftExpansion = (draftExpansion + ph.token)
                                            .take(TextShortcutsRepository.MAX_EXPANSION_LENGTH)
                                    }
                                    .padding(horizontal = 7.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = ph.label,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accent,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(palette.accentMath.copy(alpha = 0.16f))
                                .border(0.6.dp, palette.accentMath.copy(alpha = 0.45f), RoundedCornerShape(7.dp))
                                .clickable {
                                    draftExpansion = (draftExpansion + "{{clipboard}}")
                                        .take(TextShortcutsRepository.MAX_EXPANSION_LENGTH)
                                }
                                .padding(horizontal = 7.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = "Clip",
                                fontFamily = MonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accentMath,
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.canvasBg)
                        .border(0.75.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                ) {
                    if (draftExpansion.isEmpty()) {
                        Text(
                            text = stringResource(R.string.macros_message_hint),
                            fontFamily = DisplayFontFamily,
                            fontSize = 11.sp,
                            color = palette.keySubText,
                        )
                    }
                    BasicTextField(
                        value = draftExpansion,
                        onValueChange = { draftExpansion = it.take(TextShortcutsRepository.MAX_EXPANSION_LENGTH) },
                        maxLines = 4,
                        textStyle = TextStyle(
                            fontFamily = DisplayFontFamily,
                            fontSize = 12.sp,
                            color = palette.keyText,
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("macros_quick_message_input"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MacroCategories.ALL.forEach { cat ->
                            val selected = draftCategory == cat
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (selected) palette.accent else palette.canvasBg)
                                    .clickable { draftCategory = cat }
                                    .padding(horizontal = 7.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = cat,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 9.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) onAccentColor else palette.keySubText,
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.accent)
                            .clickable {
                                val cleanT = TextShortcutsRepository.normalizeTrigger(draftTrigger)
                                val cleanE = draftExpansion.trim()
                                if (cleanT.isEmpty() || cleanE.isEmpty()) {
                                    notice = "Enter trigger and message"
                                    return@clickable
                                }
                                val prev = editingOriginalTrigger
                                scope.launch {
                                    shortcutsRepository.upsert(
                                        trigger = cleanT,
                                        expansion = cleanE,
                                        enabled = true,
                                        previousTrigger = prev,
                                        category = draftCategory,
                                        appendSpace = draftAppendSpace,
                                    )
                                }
                                notice = "Saved $cleanT"
                                composerOpen = false
                                editingOriginalTrigger = null
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("macros_quick_save_btn"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (editingOriginalTrigger != null) "Update" else "Save",
                            fontFamily = DisplayFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = onAccentColor,
                        )
                    }
                }
            }
        }

        // Category & Usage Filter Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            availableCategories.forEach { cat ->
                val selected = selectedFilter == cat
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) palette.accent else palette.keySpecial)
                        .border(
                            0.75.dp,
                            if (selected) palette.accent else palette.border.copy(alpha = 0.5f),
                            RoundedCornerShape(10.dp),
                        )
                        .clickable { selectedFilter = cat }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("macros_filter_${cat.lowercase().replace(" ", "_")}"),
                ) {
                    Text(
                        text = cat,
                        fontFamily = DisplayFontFamily,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) onAccentColor else palette.keyText,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.accentMath.copy(alpha = 0.14f))
                    .border(0.75.dp, palette.accentMath.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .clickable {
                        scope.launch {
                            val added = shortcutsRepository.addStarterMacroPack()
                            notice = if (added > 0) "Added $added reply templates" else "Templates already added"
                        }
                    }
                    .padding(horizontal = 9.dp, vertical = 6.dp)
                    .testTag("macros_quick_add_templates_btn"),
            ) {
                Text(
                    text = "+ Templates",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.accentMath,
                )
            }
        }

        notice?.let { msg ->
            Text(
                text = msg,
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = palette.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        // Scrollable macro cards list
        if (filteredMacros.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.canvasBg)
                    .border(0.75.dp, palette.border.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(R.string.macros_empty_title),
                    fontFamily = DisplayFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.keyText,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.macros_empty_hint),
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = palette.keySubText,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 210.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                items(filteredMacros, key = { it.trigger }) { macro ->
                    val isDynamic = TextShortcutsRepository.hasDynamicVariables(macro.expansion)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (macro.enabled) palette.keySpecial else palette.canvasBg)
                            .border(
                                0.75.dp,
                                if (macro.enabled) palette.border.copy(alpha = 0.55f)
                                else palette.border.copy(alpha = 0.25f),
                                RoundedCornerShape(11.dp),
                            )
                            .clickable { insertMacro(macro) }
                            .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                            .testTag("macro_item_${macro.trigger}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(palette.accent.copy(alpha = if (macro.enabled) 0.18f else 0.08f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = macro.trigger,
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (macro.enabled) palette.accent else palette.keySubText,
                                    )
                                }
                                Text(
                                    text = macro.category,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 9.sp,
                                    color = palette.keySubText,
                                )
                                if (isDynamic) {
                                    Text(
                                        text = "⚡",
                                        fontSize = 9.sp,
                                    )
                                }
                                if (macro.usageCount > 0) {
                                    Text(
                                        text = "${macro.usageCount}×",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 9.sp,
                                        color = palette.accentMath,
                                    )
                                }
                            }
                            Text(
                                text = macro.expansion.replace("\n", " ↵ "),
                                fontFamily = DisplayFontFamily,
                                fontSize = 11.sp,
                                color = if (macro.enabled) palette.keyText else palette.keySubText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (onTranslateText != null) {
                            IconButton(
                                onClick = {
                                    val safeClipboard = if (!isPrivateField && TextShortcutsRepository.hasDynamicVariables(macro.expansion)) {
                                        onResolveClipboard()
                                    } else {
                                        ""
                                    }
                                    val resolved = TextShortcutsRepository.resolveMacros(
                                        template = macro.expansion,
                                        clipboardText = safeClipboard,
                                    )
                                    onTranslateText(resolved)
                                },
                                modifier = Modifier.testTag("macro_quick_translate_${macro.trigger}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Translate,
                                    contentDescription = stringResource(R.string.translate_action_cd),
                                    tint = palette.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = { openEditComposer(macro) },
                            modifier = Modifier.testTag("macro_quick_edit_${macro.trigger}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.macros_edit_cd, macro.trigger),
                                tint = palette.keySubText,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    shortcutsRepository.delete(macro.trigger)
                                    notice = "Deleted ${macro.trigger}"
                                }
                            },
                            modifier = Modifier.testTag("macro_quick_delete_${macro.trigger}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.macros_delete_cd, macro.trigger),
                                tint = dangerColor,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
