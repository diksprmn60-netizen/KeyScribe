package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.formatFileSize
import com.example.expression.ExpressionCategory
import com.example.expression.ExpressionPackCatalog
import com.example.expression.ExpressionPackRepository
import com.example.expression.ExpressionPackState
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

/**
 * Full-screen/dialog manager for all downloadable expression packs:
 * Emoji, Static/Animated Sticker packs (including Nano Banana GIFs), and Emoticon packs.
 * Users can download, remove, or show/hide any individual pack offline.
 */
@Composable
fun ExpressionPacksDialog(
    expressionRepo: ExpressionPackRepository,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp,
        ) {
            ExpressionPacksContent(
                expressionRepo = expressionRepo,
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
fun ExpressionPacksContent(
    expressionRepo: ExpressionPackRepository,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val packStates by expressionRepo.packStates.collectAsState(initial = emptyList())
    var filter by remember { mutableStateOf<ExpressionCategory?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var isBulkDownloading by remember { mutableStateOf(false) }
    var showCreatePack by remember { mutableStateOf(false) }
    var newPackName by remember { mutableStateOf("") }
    var newPackCategory by remember { mutableStateOf(ExpressionCategory.STICKER) }

    val filtered = remember(packStates, filter) {
        if (filter == null) packStates else packStates.filter { it.pack.category == filter }
    }
    val downloadedCount = remember(packStates) { packStates.count { it.isDownloaded && !it.pack.isCustom } }
    val builtInCount = remember(packStates) {
        packStates.count { !it.pack.isCustom }.takeIf { it > 0 } ?: ExpressionPackCatalog.ALL_PACKS.size
    }
    val customCount = remember(packStates) { packStates.count { it.pack.isCustom } }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Expression Packs",
                    fontFamily = DisplayFontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onBackground,
                )
                Text(
                    text = "$downloadedCount / $builtInCount built-in · $customCount custom",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = colors.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = { showCreatePack = !showCreatePack },
                modifier = Modifier.testTag("pack_manager_create_toggle"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Create custom pack", tint = colors.primary)
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = "Close pack manager")
            }
        }

        if (showCreatePack) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.primary.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PackFilterChip("Sticker Pack", newPackCategory == ExpressionCategory.STICKER) {
                        newPackCategory = ExpressionCategory.STICKER
                    }
                    PackFilterChip("Emoji Pack", newPackCategory == ExpressionCategory.EMOJI) {
                        newPackCategory = ExpressionCategory.EMOJI
                    }
                }
                OutlinedTextField(
                    value = newPackName,
                    onValueChange = { newPackName = it.take(32) },
                    label = { Text("Custom pack name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        scope.launch {
                            val created = expressionRepo.createCustomPack(newPackName, newPackCategory)
                            statusNotice = "Created custom pack: ${created.title}"
                            newPackName = ""
                            showCreatePack = false
                        }
                    },
                    enabled = newPackName.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Create Pack")
                }
            }
        }

        // Category Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PackFilterChip("All (${packStates.size})", filter == null) { filter = null }
            ExpressionCategory.entries.forEach { cat ->
                val count = packStates.count { it.pack.category == cat && it.isDownloaded }
                PackFilterChip("${cat.label} ($count)", filter == cat) { filter = cat }
            }
        }

        if (filter != null) {
            val cat = filter!!
            val catCount = ExpressionPackCatalog.packsFor(cat).size
            OutlinedButton(
                onClick = {
                    isBulkDownloading = true
                    statusNotice = "Downloading remaining ${cat.label} packs…"
                    scope.launch {
                        expressionRepo.downloadAllInCategory(cat)
                        statusNotice = "All $catCount ${cat.label} packs ready offline"
                        isBulkDownloading = false
                    }
                },
                enabled = !isBulkDownloading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                if (isBulkDownloading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text("Download All $catCount ${cat.label} Packs", fontSize = 12.sp)
            }
        }

        statusNotice?.let { msg ->
            Text(
                text = msg,
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = colors.primary,
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filtered, key = { it.pack.id }) { state ->
                PackManagerCard(
                    state = state,
                    onDownload = {
                        scope.launch {
                            expressionRepo.downloadPack(state.pack.id)
                                .onSuccess { bytes ->
                                    statusNotice = "Downloaded ${state.pack.title} (${formatFileSize(bytes)})"
                                }
                                .onFailure { err ->
                                    statusNotice = "Download failed: ${err.localizedMessage}"
                                }
                        }
                    },
                    onRemove = {
                        scope.launch {
                            expressionRepo.removePack(state.pack.id)
                            statusNotice = "Removed ${state.pack.title}"
                        }
                    },
                    onToggleHidden = {
                        scope.launch {
                            expressionRepo.setPackHidden(state.pack.id, !state.isHidden)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun PackManagerCard(
    state: ExpressionPackState,
    onDownload: () -> Unit,
    onRemove: () -> Unit,
    onToggleHidden: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val pack = state.pack
    val accent = Color(pack.accentColorHex)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(
                width = 1.dp,
                color = if (state.isDownloaded && !state.isHidden) accent.copy(alpha = 0.55f) else colors.outlineVariant,
                shape = RoundedCornerShape(16.dp),
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (pack.category == ExpressionCategory.EMOTICON) "^_^" else pack.previewGlyph,
                    fontSize = if (pack.category == ExpressionCategory.EMOTICON) 13.sp else 24.sp,
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = pack.title,
                        fontFamily = DisplayFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (pack.isCustom) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(accent.copy(alpha = 0.22f))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        ) {
                            Text("CUSTOM", fontFamily = MonoFontFamily, fontSize = 8.sp, color = accent)
                        }
                    } else if (pack.isAnimated) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(accent.copy(alpha = 0.2f))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        ) {
                            Text("GIF", fontFamily = MonoFontFamily, fontSize = 8.sp, color = accent)
                        }
                    } else if (pack.isStarter) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.tertiaryContainer)
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        ) {
                            Text("STARTER", fontFamily = MonoFontFamily, fontSize = 8.sp, color = colors.tertiary)
                        }
                    }
                }
                Text(
                    text = pack.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${pack.category.label} · ${pack.items.size} items · " +
                        if (state.isDownloaded && state.sizeBytes > 0L) formatFileSize(state.sizeBytes) else pack.estimatedSizeLabel,
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        // Preview row of first 6 glyphs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            pack.items.take(6).forEach { item ->
                Text(
                    text = if (pack.category == ExpressionCategory.STICKER) {
                        "${item.stickerSymbol} ${item.display}"
                    } else {
                        item.display
                    },
                    fontSize = if (pack.category == ExpressionCategory.EMOJI) 18.sp else 11.sp,
                    color = colors.onSurface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.background)
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                )
            }
        }

        // Actions: Download OR Show/Hide + Remove
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!state.isDownloaded) {
                Button(
                    onClick = onDownload,
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pack_download_${pack.id}"),
                ) {
                    if (state.isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.onPrimary)
                    } else {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (state.isBusy) "Downloading…" else "Download (${pack.estimatedSizeLabel})", fontSize = 12.sp)
                }
            } else {
                OutlinedButton(
                    onClick = onToggleHidden,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pack_visibility_${pack.id}"),
                ) {
                    Icon(
                        imageVector = if (state.isHidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (state.isHidden) "Hidden — Show" else "Shown in Keyboard", fontSize = 12.sp)
                }
                if (!pack.isStarter) {
                    IconButton(
                        onClick = onRemove,
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("pack_remove_${pack.id}"),
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Remove ${pack.title}",
                            tint = colors.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PackFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
            .border(
                1.dp,
                if (selected) colors.primary else colors.outlineVariant,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) colors.primary else colors.onSurfaceVariant,
        )
    }
}
