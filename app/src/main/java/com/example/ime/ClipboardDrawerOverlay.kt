package com.example.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ClipboardItemEntity
import com.example.data.ClipboardItemType
import com.example.data.ClipboardVaultRepository
import com.example.data.appStr
import com.example.text.TextShortcut
import com.example.text.TextShortcutsRepository
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

enum class ClipboardDrawerTab(val key: String, val fallbackLabel: String) {
    PINNED("drawer_tab_pinned", "Pinned"),
    RECENT("drawer_tab_recent", "Recent"),
    TEMPLATES("drawer_tab_templates", "Templates"),
}

internal object ClipboardDrawerFilter {
    fun filterClips(
        clips: List<ClipboardItemEntity>,
        pinnedOnly: Boolean,
        query: String,
    ): List<ClipboardItemEntity> {
        val q = query.trim().lowercase()
        return clips
            .asSequence()
            .filter { it.itemType == ClipboardItemType.TEXT.name && it.isPinned == pinnedOnly }
            .filter { item ->
                q.isEmpty() ||
                    item.textContent.lowercase().contains(q) ||
                    item.title.lowercase().contains(q)
            }
            .toList()
    }

    fun filterTemplates(
        shortcuts: List<TextShortcut>,
        query: String,
    ): List<TextShortcut> {
        val q = query.trim().lowercase()
        return shortcuts
            .asSequence()
            .filter { item ->
                q.isEmpty() ||
                    item.trigger.lowercase().contains(q) ||
                    item.expansion.lowercase().contains(q) ||
                    item.category.lowercase().contains(q)
            }
            .toList()
    }
}

/**
 * Dedicated slide-up Clipboard History Drawer launched directly from the persistent Paste bar.
 * Provides instant 1-tap access to Pinned snippets, Recent clipboard items, and Templates
 * without leaving QWERTY typing flow.
 */
@Composable
fun ClipboardDrawerOverlay(
    visible: Boolean,
    isLandscape: Boolean,
    isPrivateField: Boolean,
    clipItems: List<ClipboardItemEntity>,
    shortcuts: List<TextShortcut>,
    clipboardVault: ClipboardVaultRepository,
    shortcutsRepository: TextShortcutsRepository,
    onResolveClipboard: () -> String,
    onInsertText: (String) -> Unit,
    onDismiss: () -> Unit,
    onStatusNotice: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(ClipboardDrawerTab.PINNED) }
    var searchQuery by remember { mutableStateOf("") }
    var composerOpen by remember { mutableStateOf(false) }
    var draftSnippet by remember { mutableStateOf("") }
    var draftTrigger by remember { mutableStateOf("") }
    var draftTemplate by remember { mutableStateOf("") }

    val pinnedItems = remember(clipItems, searchQuery) {
        ClipboardDrawerFilter.filterClips(clipItems, pinnedOnly = true, query = searchQuery)
    }
    val recentItems = remember(clipItems, searchQuery) {
        ClipboardDrawerFilter.filterClips(clipItems, pinnedOnly = false, query = searchQuery)
    }
    val templateItems = remember(shortcuts, searchQuery) {
        ClipboardDrawerFilter.filterTemplates(shortcuts, query = searchQuery)
    }

    val drawerHeight = if (isLandscape) 168.dp else 258.dp
    val savedPinMsg = appStr("drawer_saved_pin", "Saved & pinned snippet")
    val savedTemplateMsg = appStr("drawer_saved_template", "Saved template")

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(drawerHeight)
                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                .background(palette.trayBackground)
                .border(
                    width = 1.dp,
                    color = palette.accent.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                )
                .testTag("clipboard_history_drawer"),
        ) {
            // Header row: drag indicator + title + Add + Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.toolbarBackground)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 24.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(palette.accent.copy(alpha = 0.55f)),
                )
                Text(
                    text = appStr("drawer_title", "Clipboard & Templates"),
                    fontFamily = DisplayFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.keyText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!isPrivateField && activeTab != ClipboardDrawerTab.RECENT) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.accent.copy(alpha = 0.16f))
                            .clickable { composerOpen = !composerOpen }
                            .padding(horizontal = 8.dp)
                            .testTag("drawer_add_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = appStr("drawer_add_btn", "+ Add"),
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.accent,
                        )
                    }
                }
                if (activeTab == ClipboardDrawerTab.RECENT && recentItems.isNotEmpty() && !isPrivateField) {
                    IconButton(
                        onClick = { scope.launch { clipboardVault.clearUnpinned() } },
                        modifier = Modifier.testTag("drawer_clear_recent_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = appStr("drawer_clear_unpinned", "Clear Recent"),
                            tint = palette.keySubText,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("drawer_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = appStr("drawer_close_cd", "Close clipboard drawer"),
                        tint = palette.keyText,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Tabs + compact search bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.toolbarBackground.copy(alpha = 0.72f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ClipboardDrawerTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    val count = when (tab) {
                        ClipboardDrawerTab.PINNED -> pinnedItems.size
                        ClipboardDrawerTab.RECENT -> recentItems.size
                        ClipboardDrawerTab.TEMPLATES -> templateItems.size
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(28.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) palette.accent else palette.keySpecial)
                            .clickable {
                                activeTab = tab
                                composerOpen = false
                            }
                            .padding(horizontal = 9.dp)
                            .testTag("drawer_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${appStr(tab.key, tab.fallbackLabel)} ($count)",
                            fontFamily = DisplayFontFamily,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) palette.trayBackground else palette.keyText,
                            maxLines = 1,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.keyNormal)
                        .border(0.6.dp, palette.border.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = palette.keySubText,
                        modifier = Modifier.size(13.dp),
                    )
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = palette.keyText,
                            fontFamily = DisplayFontFamily,
                            fontSize = 11.sp,
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("drawer_search_input"),
                        decorationBox = { inner ->
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = appStr("drawer_search_hint", "Search…"),
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 10.sp,
                                    color = palette.keySubText.copy(alpha = 0.65f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            inner()
                        },
                    )
                }
            }

            // Inline quick-add composer for Pinned snippet or Template
            AnimatedVisibility(visible = composerOpen && !isPrivateField) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.accent.copy(alpha = 0.1f))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (activeTab == ClipboardDrawerTab.TEMPLATES) {
                        BasicTextField(
                            value = draftTrigger,
                            onValueChange = { draftTrigger = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.accent,
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier
                                .widthIn(min = 68.dp, max = 92.dp)
                                .height(30.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(palette.keyNormal)
                                .padding(horizontal = 7.dp, vertical = 6.dp)
                                .testTag("drawer_template_trigger_input"),
                            decorationBox = { inner ->
                                if (draftTrigger.isEmpty()) {
                                    Text(
                                        text = appStr("drawer_placeholder_trigger", "/hi"),
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        color = palette.keySubText.copy(alpha = 0.65f),
                                    )
                                }
                                inner()
                            },
                        )
                        BasicTextField(
                            value = draftTemplate,
                            onValueChange = { draftTemplate = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.keyText,
                                fontFamily = DisplayFontFamily,
                                fontSize = 11.sp,
                            ),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier
                                .weight(1f)
                                .height(30.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(palette.keyNormal)
                                .padding(horizontal = 7.dp, vertical = 6.dp)
                                .testTag("drawer_template_body_input"),
                            decorationBox = { inner ->
                                if (draftTemplate.isEmpty()) {
                                    Text(
                                        text = appStr("drawer_placeholder_template", "Message…"),
                                        fontFamily = DisplayFontFamily,
                                        fontSize = 10.sp,
                                        color = palette.keySubText.copy(alpha = 0.65f),
                                    )
                                }
                                inner()
                            },
                        )
                    } else {
                        BasicTextField(
                            value = draftSnippet,
                            onValueChange = { draftSnippet = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.keyText,
                                fontFamily = DisplayFontFamily,
                                fontSize = 11.sp,
                            ),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier
                                .weight(1f)
                                .height(30.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(palette.keyNormal)
                                .padding(horizontal = 7.dp, vertical = 6.dp)
                                .testTag("drawer_snippet_input"),
                            decorationBox = { inner ->
                                if (draftSnippet.isEmpty()) {
                                    Text(
                                        text = appStr("drawer_placeholder_snippet", "Type snippet to pin…"),
                                        fontFamily = DisplayFontFamily,
                                        fontSize = 10.sp,
                                        color = palette.keySubText.copy(alpha = 0.65f),
                                    )
                                }
                                inner()
                            },
                        )
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(30.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(palette.accent)
                            .clickable {
                                scope.launch {
                                    if (activeTab == ClipboardDrawerTab.TEMPLATES) {
                                        val trig = draftTrigger.trim().ifBlank { "/tpl" }
                                        val body = draftTemplate.trim()
                                        if (body.isNotEmpty()) {
                                            shortcutsRepository.upsert(
                                                trigger = trig,
                                                expansion = body,
                                                enabled = true,
                                                category = com.example.text.MacroCategories.REPLIES,
                                            )
                                            draftTrigger = ""
                                            draftTemplate = ""
                                            composerOpen = false
                                            onStatusNotice(savedTemplateMsg)
                                        }
                                    } else {
                                        val text = draftSnippet.trim()
                                        if (text.isNotEmpty()) {
                                            clipboardVault.saveText(text = text, pinned = true)
                                            draftSnippet = ""
                                            composerOpen = false
                                            onStatusNotice(savedPinMsg)
                                        }
                                    }
                                }
                            }
                            .padding(horizontal = 10.dp)
                            .testTag("drawer_composer_save"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = appStr("drawer_save_btn", "Save"),
                            fontFamily = DisplayFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.trayBackground,
                        )
                    }
                }
            }

            // Tab content list
            val clipboardManager = remember(context) {
                context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            }

            when {
                isPrivateField && activeTab != ClipboardDrawerTab.TEMPLATES -> {
                    DrawerEmptyState(
                        text = appStr("privacy_shield_password", "Clipboard paused in private field"),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                }
                activeTab == ClipboardDrawerTab.PINNED -> {
                    if (pinnedItems.isEmpty()) {
                        DrawerEmptyState(
                            text = appStr("drawer_empty_pinned", "No pinned snippets yet."),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            items(pinnedItems, key = { it.id }) { clip ->
                                DrawerClipRow(
                                    item = clip,
                                    onInsert = {
                                        onInsertText(clip.textContent)
                                        scope.launch { clipboardVault.touchClip(clip.id) }
                                    },
                                    onTogglePin = { scope.launch { clipboardVault.togglePin(clip) } },
                                    onCopy = {
                                        clipboardManager?.setPrimaryClip(ClipData.newPlainText("KeyScribe", clip.textContent))
                                        onStatusNotice("Copied")
                                    },
                                    onDelete = { scope.launch { clipboardVault.delete(clip) } },
                                )
                            }
                        }
                    }
                }
                activeTab == ClipboardDrawerTab.RECENT -> {
                    if (recentItems.isEmpty()) {
                        DrawerEmptyState(
                            text = appStr("drawer_empty_recent", "No recent clipboard items yet."),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            items(recentItems, key = { it.id }) { clip ->
                                DrawerClipRow(
                                    item = clip,
                                    onInsert = {
                                        onInsertText(clip.textContent)
                                        scope.launch { clipboardVault.touchClip(clip.id) }
                                    },
                                    onTogglePin = { scope.launch { clipboardVault.togglePin(clip) } },
                                    onCopy = {
                                        clipboardManager?.setPrimaryClip(ClipData.newPlainText("KeyScribe", clip.textContent))
                                        onStatusNotice("Copied")
                                    },
                                    onDelete = { scope.launch { clipboardVault.delete(clip) } },
                                )
                            }
                        }
                    }
                }
                activeTab == ClipboardDrawerTab.TEMPLATES -> {
                    if (templateItems.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = appStr("drawer_empty_templates", "No templates yet."),
                                fontFamily = DisplayFontFamily,
                                fontSize = 11.sp,
                                color = palette.keySubText,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.accent.copy(alpha = 0.16f))
                                    .clickable { scope.launch { shortcutsRepository.addStarterMacroPack() } }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("drawer_load_starters_button"),
                            ) {
                                Text(
                                    text = appStr("drawer_load_starters", "Load Starters"),
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.accent,
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            items(templateItems, key = { it.trigger }) { tpl ->
                                val safeClip = if (!isPrivateField && TextShortcutsRepository.hasDynamicVariables(tpl.expansion)) {
                                    onResolveClipboard()
                                } else ""
                                val resolved = TextShortcutsRepository.resolveMacros(tpl.expansion, clipboardText = safeClip)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(palette.keyNormal)
                                        .border(0.6.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(9.dp))
                                        .clickable {
                                            val suffix = if (tpl.appendSpace) " " else ""
                                            onInsertText("$resolved$suffix")
                                            scope.launch { shortcutsRepository.recordUsed(tpl.trigger) }
                                        }
                                        .padding(horizontal = 9.dp, vertical = 7.dp)
                                        .testTag("drawer_template_row"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(palette.accent.copy(alpha = 0.16f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = tpl.trigger,
                                            fontFamily = MonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.accent,
                                            maxLines = 1,
                                        )
                                    }
                                    Text(
                                        text = tpl.expansion.replace("\n", " "),
                                        fontFamily = DisplayFontFamily,
                                        fontSize = 11.sp,
                                        color = palette.keyText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerClipRow(
    item: ClipboardItemEntity,
    onInsert: () -> Unit,
    onTogglePin: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(palette.keyNormal)
            .border(
                width = if (item.isPinned) 1.dp else 0.6.dp,
                color = if (item.isPinned) palette.accentMath.copy(alpha = 0.7f) else palette.border.copy(alpha = 0.45f),
                shape = RoundedCornerShape(9.dp),
            )
            .clickable(onClick = onInsert)
            .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp)
            .testTag(if (item.isPinned) "drawer_pinned_row" else "drawer_recent_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = item.textContent.replace("\n", " "),
            fontFamily = DisplayFontFamily,
            fontSize = 11.sp,
            color = palette.keyText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onTogglePin, modifier = Modifier.testTag("drawer_pin_toggle")) {
            Icon(
                imageVector = if (item.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                contentDescription = if (item.isPinned) {
                    appStr("drawer_unpin_cd", "Unpin snippet")
                } else {
                    appStr("drawer_pin_cd", "Pin snippet")
                },
                tint = if (item.isPinned) palette.accentMath else palette.keySubText,
                modifier = Modifier.size(16.dp),
            )
        }
        IconButton(onClick = onCopy, modifier = Modifier.testTag("drawer_copy_clip")) {
            Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = "Copy",
                tint = palette.keySubText,
                modifier = Modifier.size(15.dp),
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.testTag("drawer_delete_clip")) {
            Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = "Delete",
                tint = palette.keySubText,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun DrawerEmptyState(
    text: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = modifier.padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontFamily = DisplayFontFamily,
            fontSize = 11.sp,
            color = palette.keySubText.copy(alpha = 0.8f),
        )
    }
}
