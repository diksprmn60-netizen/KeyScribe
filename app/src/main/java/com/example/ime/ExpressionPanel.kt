package com.example.ime

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.TagFaces
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.KeyboardSettings
import com.example.expression.ContextualExpressionResult
import com.example.expression.ExpressionCategory
import com.example.expression.ExpressionItem
import com.example.expression.ExpressionPackRepository
import com.example.expression.StickerMotion
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import java.io.File
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ExpressionPanel(
    controller: InputController,
    settings: KeyboardSettings,
    expressionRepo: ExpressionPackRepository,
    onOpenPacksManager: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val haptics = rememberKeyboardHapticController()
    val scope = rememberCoroutineScope()

    val packStates by expressionRepo.packStates.collectAsState(initial = emptyList())
    val recentAll by expressionRepo.recentAll.collectAsState(initial = emptyList())

    val enabledCategories = remember(settings.enabledExpressionTabs) {
        ExpressionCategory.entries.filter { it.name in settings.enabledExpressionTabs }
            .ifEmpty { listOf(ExpressionCategory.EMOJI) }
    }

    var activeCategory by remember(enabledCategories) {
        mutableStateOf(enabledCategories.first())
    }
    if (activeCategory !in enabledCategories) {
        activeCategory = enabledCategories.first()
    }

    val recentForCat by remember(activeCategory) {
        expressionRepo.recentFor(activeCategory)
    }.collectAsState(initial = emptyList())

    val visiblePacks = remember(packStates, activeCategory) {
        packStates.filter {
            it.pack.category == activeCategory && it.isDownloaded && !it.isHidden
        }.map { it.pack }
    }

    var selectedPackId by remember(activeCategory) { mutableStateOf<String?>("RECENT") }
    var searchQuery by remember { mutableStateOf("") }
    var stickerStatus by remember { mutableStateOf<String?>(null) }

    val displayedItems = remember(visiblePacks, recentForCat, selectedPackId, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isNotEmpty()) {
            visiblePacks.flatMap { it.items }.filter {
                it.label.lowercase().contains(q) ||
                    it.display.lowercase().contains(q) ||
                    it.keywords.contains(q)
            }
        } else if (selectedPackId == "RECENT") {
            if (recentForCat.isNotEmpty()) recentForCat else visiblePacks.firstOrNull()?.items.orEmpty()
        } else {
            visiblePacks.firstOrNull { it.id == selectedPackId }?.items
                ?: visiblePacks.firstOrNull()?.items.orEmpty()
        }
    }

    fun sendExpression(item: ExpressionItem) {
        haptics.perform(KeyHapticCategory.EXPRESSION, settings)
        scope.launch {
            expressionRepo.recordUsed(item)
            if (item.category == ExpressionCategory.STICKER || item.isCustomMedia) {
                stickerStatus = if (item.animated) "Sending animated sticker…" else "Sending ${item.category.shortLabel.lowercase()}…"
                runCatching {
                    val file = expressionRepo.resolveStickerFile(item)
                    val ok = controller.commitSticker(item, file)
                    stickerStatus = if (ok) "Sent ${item.label}" else "Copied ${item.label} to clipboard"
                }.onFailure { err ->
                    stickerStatus = err.localizedMessage ?: "Could not render media"
                }
            } else {
                controller.commitText(item.display)
                stickerStatus = null
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Category Tabs + Search + Packs Manager Button + Backspace
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            enabledCategories.forEach { cat ->
                val selected = activeCategory == cat
                val icon = when (cat) {
                    ExpressionCategory.EMOJI -> Icons.Filled.SentimentSatisfiedAlt
                    ExpressionCategory.STICKER -> Icons.Filled.AutoAwesome
                    ExpressionCategory.EMOTICON -> Icons.Filled.TagFaces
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) palette.accent.copy(alpha = 0.2f) else palette.keySpecial)
                        .border(
                            width = if (selected) 1.dp else 0.5.dp,
                            color = if (selected) palette.accent else palette.border.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable {
                            activeCategory = cat
                            selectedPackId = "RECENT"
                            stickerStatus = null
                        }
                        .padding(horizontal = 9.dp)
                        .testTag("expr_tab_${cat.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        icon,
                        contentDescription = cat.label,
                        tint = if (selected) palette.accent else palette.keySubText,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = cat.shortLabel,
                        fontFamily = DisplayFontFamily,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) palette.accent else palette.keyText,
                    )
                }
            }

            // Compact inline search
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.canvasBg)
                    .border(0.75.dp, palette.border.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = palette.keySubText, modifier = Modifier.size(14.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text("Search", fontSize = 11.sp, color = palette.keySubText.copy(alpha = 0.65f))
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        cursorBrush = SolidColor(palette.accent),
                        textStyle = TextStyle(fontSize = 11.sp, color = palette.keyText),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        Icons.Filled.Clear,
                        contentDescription = "Clear search",
                        tint = palette.keySubText,
                        modifier = Modifier
                            .size(14.dp)
                            .clickable { searchQuery = "" },
                    )
                }
            }

            IconButton(
                onClick = onOpenPacksManager,
                modifier = Modifier.testTag("expr_open_packs_btn"),
            ) {
                Icon(
                    Icons.Filled.AddBox,
                    contentDescription = "Download or customize packs",
                    tint = palette.accentMath,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Pack Selector Strip (Recent 10 + Downloaded Visible Packs)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val recentSelected = selectedPackId == "RECENT" && searchQuery.isBlank()
            Row(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (recentSelected) palette.accentMath.copy(alpha = 0.22f) else palette.canvasBg)
                    .border(
                        width = if (recentSelected) 1.dp else 0.5.dp,
                        color = if (recentSelected) palette.accentMath else palette.border.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(9.dp),
                    )
                    .clickable {
                        selectedPackId = "RECENT"
                        searchQuery = ""
                    }
                    .padding(horizontal = 8.dp)
                    .testTag("expr_pack_recent"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    Icons.Filled.History,
                    contentDescription = "Last 10 used",
                    tint = if (recentSelected) palette.accentMath else palette.keySubText,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "Last 10",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = if (recentSelected) palette.accentMath else palette.keySubText,
                )
            }

            visiblePacks.forEach { pack ->
                val isSelected = selectedPackId == pack.id && searchQuery.isBlank()
                Row(
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isSelected) palette.accent.copy(alpha = 0.2f) else palette.canvasBg)
                        .border(
                            width = if (isSelected) 1.dp else 0.5.dp,
                            color = if (isSelected) palette.accent else palette.border.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(9.dp),
                        )
                        .clickable {
                            selectedPackId = pack.id
                            searchQuery = ""
                        }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (pack.category == ExpressionCategory.EMOTICON) pack.title.take(8) else pack.previewGlyph,
                        fontSize = if (pack.category == ExpressionCategory.EMOTICON) 10.sp else 13.sp,
                        fontFamily = if (pack.category == ExpressionCategory.EMOTICON) DisplayFontFamily else DisplayFontFamily,
                        color = if (isSelected) palette.accent else palette.keyText,
                        maxLines = 1,
                    )
                    if (pack.isAnimated) {
                        Text(
                            text = "GIF",
                            fontFamily = MonoFontFamily,
                            fontSize = 8.sp,
                            color = palette.accentMath,
                        )
                    }
                }
            }
        }

        // Content Grid
        if (displayedItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.canvasBg)
                    .clickable { if (visiblePacks.isEmpty()) onOpenPacksManager() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = when {
                        visiblePacks.isEmpty() -> "No visible packs. Tap + to download or show packs."
                        searchQuery.isNotBlank() -> "No match for \"$searchQuery\""
                        else -> "Use any ${activeCategory.label.lowercase()} and your last 10 appear here."
                    },
                    fontSize = 12.sp,
                    color = palette.keySubText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            val columns = when (activeCategory) {
                ExpressionCategory.EMOJI -> GridCells.Fixed(7)
                ExpressionCategory.STICKER -> GridCells.Fixed(4)
                ExpressionCategory.EMOTICON -> GridCells.Fixed(2)
            }
            LazyVerticalGrid(
                columns = columns,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(162.dp),
                contentPadding = PaddingValues(2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(displayedItems, key = { "${selectedPackId}_${it.id}" }) { item ->
                    when (item.category) {
                        ExpressionCategory.EMOJI -> {
                            Box(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.keySpecial.copy(alpha = 0.55f))
                                    .clickable { sendExpression(item) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (item.isCustomMedia) {
                                    AsyncImage(
                                        model = File(item.customFilePath),
                                        contentDescription = item.label,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(6.dp)),
                                    )
                                } else {
                                    Text(text = item.display, fontSize = 24.sp)
                                }
                            }
                        }
                        ExpressionCategory.STICKER -> {
                            if (item.isCustomMedia) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(76.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.keySpecial)
                                        .border(1.dp, Color(item.accentColorHex).copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                        .clickable { sendExpression(item) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AsyncImage(
                                        model = File(item.customFilePath),
                                        contentDescription = item.label,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(70.dp)
                                            .padding(4.dp)
                                            .clip(RoundedCornerShape(8.dp)),
                                    )
                                    if (item.animated) {
                                        Text(
                                            text = "GIF",
                                            fontFamily = MonoFontFamily,
                                            fontSize = 7.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(item.accentColorHex),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp),
                                        )
                                    }
                                }
                            } else {
                                AnimatedStickerBadge(
                                    item = item,
                                    onClick = { sendExpression(item) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(76.dp),
                                )
                            }
                        }
                        ExpressionCategory.EMOTICON -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.keySpecial)
                                    .border(0.75.dp, palette.border.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .clickable { sendExpression(item) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = item.display,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.keyText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.label,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 9.sp,
                                    color = palette.keySubText,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom strip: status/recents hint + backspace
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stickerStatus ?: "Last ${recentAll.size}/10 quick replies saved offline",
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                color = if (stickerStatus != null) palette.accent else palette.keySubText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
            )
            Box(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.keySpecial)
                    .clickable {
                        haptics.perform(KeyHapticCategory.BACKSPACE, settings)
                        controller.deleteBackward(1)
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Backspace",
                    tint = palette.keyText,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * Compact Last-10 Quick Reply strip optionally shown directly above the QWERTY keys
 * so the user can reuse their latest emojis, emoticons, and stickers without searching.
 */
@Composable
fun RecentQuickReplyBar(
    recentItems: List<ExpressionItem>,
    onItemClick: (ExpressionItem) -> Unit,
    onOpenAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    if (recentItems.isEmpty()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.toolbarBackground.copy(alpha = 0.8f))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.History,
            contentDescription = "Recent quick replies",
            tint = palette.accentMath,
            modifier = Modifier
                .size(15.dp)
                .clickable(onClick = onOpenAll),
        )
        recentItems.take(10).forEach { item ->
            Row(
                modifier = Modifier
                    .heightIn(min = 34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (item.category == ExpressionCategory.STICKER) {
                            Color(item.bgColorHex)
                        } else {
                            palette.keySpecial
                        }
                    )
                    .border(
                        width = 0.6.dp,
                        color = if (item.animated) Color(item.accentColorHex) else palette.border.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(8.dp),
                    )
                    .clickable { onItemClick(item) }
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (item.isCustomMedia) {
                    AsyncImage(
                        model = File(item.customFilePath),
                        contentDescription = item.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(5.dp)),
                    )
                } else if (item.hasBundledArt) {
                    val previewPainter = if (LocalInspectionMode.current) {
                        painterResource(item.drawableResId)
                    } else null
                    AsyncImage(
                        model = item.drawableResId,
                        contentDescription = item.label,
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = if (item.isDieCut) ContentScale.Fit else ContentScale.Crop,
                        modifier = Modifier
                            .size(if (item.isDieCut) 28.dp else 24.dp)
                            .clip(RoundedCornerShape(5.dp)),
                    )
                } else {
                    Text(
                        text = if (item.category == ExpressionCategory.STICKER && item.stickerSymbol.isNotBlank()) {
                            item.stickerSymbol
                        } else {
                            item.display
                        },
                        fontSize = if (item.category == ExpressionCategory.EMOTICON) 11.sp else 15.sp,
                        color = palette.keyText,
                        maxLines = 1,
                    )
                }
                if (item.animated) {
                    Text(
                        text = "GIF",
                        fontFamily = MonoFontFamily,
                        fontSize = 7.sp,
                        color = Color(item.accentColorHex),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(2.dp))
    }
}

/**
 * Context-aware suggestion strip shown directly above the QWERTY keys whenever
 * the user's current or previous word matches relevant Emojis, Emoticons (kaomoji),
 * or Stickers (including animated GIF and user-imported custom stickers).
 */
@Composable
fun ContextualExpressionBar(
    result: ContextualExpressionResult,
    onItemClick: (ExpressionItem) -> Unit,
    onOpenAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    if (result.matches.isEmpty()) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.toolbarBackground.copy(alpha = 0.88f))
            .border(
                width = 0.5.dp,
                color = palette.accent.copy(alpha = 0.25f),
                shape = RoundedCornerShape(0.dp),
            )
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 3.dp)
            .testTag("contextual_expression_bar"),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .heightIn(min = 34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.accent.copy(alpha = 0.16f))
                .border(0.75.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenAll)
                .padding(horizontal = 7.dp, vertical = 4.dp)
                .testTag("contextual_expr_trigger_chip"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = stringResource(R.string.contextual_expr_open_cd),
                tint = palette.accent,
                modifier = Modifier.size(13.dp),
            )
            if (result.triggerQuery.isNotBlank()) {
                Text(
                    text = result.triggerQuery.take(12),
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent,
                    maxLines = 1,
                )
            }
        }

        result.matches.forEach { match ->
            val item = match.item
            val isSticker = item.category == ExpressionCategory.STICKER
            val isEmoticon = item.category == ExpressionCategory.EMOTICON
            val bgColor = when {
                isSticker -> Color(item.bgColorHex)
                isEmoticon -> palette.accentMath.copy(alpha = 0.12f)
                else -> palette.keySpecial
            }
            val borderColor = when {
                isSticker -> Color(item.accentColorHex).copy(alpha = if (item.animated) 0.9f else 0.65f)
                isEmoticon -> palette.accentMath.copy(alpha = 0.45f)
                else -> palette.border.copy(alpha = 0.45f)
            }
            val chipTag = when (item.category) {
                ExpressionCategory.EMOJI -> "contextual_emoji_chip"
                ExpressionCategory.STICKER -> "contextual_sticker_chip"
                ExpressionCategory.EMOTICON -> "contextual_emoticon_chip"
            }

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(bgColor)
                    .border(
                        width = if (isSticker && item.animated) 1.dp else 0.7.dp,
                        color = borderColor,
                        shape = RoundedCornerShape(9.dp),
                    )
                    .clickable { onItemClick(item) }
                    .padding(horizontal = if (isEmoticon) 8.dp else 7.dp, vertical = 4.dp)
                    .testTag(chipTag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                when {
                    item.isCustomMedia -> {
                        AsyncImage(
                            model = File(item.customFilePath),
                            contentDescription = item.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(5.dp)),
                        )
                    }
                    item.hasBundledArt -> {
                        val previewPainter = if (LocalInspectionMode.current) {
                            painterResource(item.drawableResId)
                        } else null
                        AsyncImage(
                            model = item.drawableResId,
                            contentDescription = item.label,
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = if (item.isDieCut) ContentScale.Fit else ContentScale.Crop,
                            modifier = Modifier
                                .size(if (item.isDieCut) 26.dp else 22.dp)
                                .clip(RoundedCornerShape(5.dp)),
                        )
                    }
                    isSticker -> {
                        Text(
                            text = item.stickerSymbol.ifBlank { item.display },
                            fontSize = 15.sp,
                            maxLines = 1,
                        )
                        Text(
                            text = item.display,
                            fontFamily = DisplayFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(item.accentColorHex),
                            maxLines = 1,
                        )
                    }
                    isEmoticon -> {
                        Text(
                            text = item.display,
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.keyText,
                            maxLines = 1,
                        )
                    }
                    else -> {
                        Text(
                            text = item.display,
                            fontSize = 17.sp,
                            maxLines = 1,
                        )
                    }
                }
                if (isSticker) {
                    Text(
                        text = stringResource(
                            if (item.animated) R.string.contextual_expr_gif_badge
                            else R.string.contextual_expr_sticker_badge
                        ),
                        fontFamily = MonoFontFamily,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(item.accentColorHex),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(2.dp))
    }
}

@Composable
fun AnimatedStickerBadge(
    item: ExpressionItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = Color(item.bgColorHex)
    val accent = Color(item.accentColorHex)

    val phase = if (item.animated && item.motion != StickerMotion.NONE) {
        val transition = rememberInfiniteTransition(label = "sticker_${item.id}")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase",
        )
        animated
    } else {
        0f
    }

    val angle = phase * 2f * PI.toFloat()
    var offsetY = 0f
    var scale = 1f
    var rotation = 0f
    when (item.motion) {
        StickerMotion.NONE -> Unit
        StickerMotion.BOUNCE -> offsetY = -abs(sin(angle)) * 6f
        StickerMotion.PULSE -> scale = 1f + sin(angle) * 0.08f
        StickerMotion.WIGGLE -> rotation = sin(angle) * 10f
        StickerMotion.FLOAT -> offsetY = sin(angle) * 4f
        StickerMotion.SPIN -> rotation = sin(angle) * 16f
        StickerMotion.SPARKLE -> scale = 1f + cos(angle) * 0.06f
        StickerMotion.BEAT -> {
            val beat = sin(angle).coerceAtLeast(0f)
            scale = 1f + beat * beat * 0.14f
        }
    }

    if (item.isDieCut && item.hasBundledArt) {
        val previewPainter = if (LocalInspectionMode.current) {
            painterResource(item.drawableResId)
        } else null
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(2.dp),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = item.drawableResId,
                contentDescription = item.label,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(68.dp)
                    .offset { IntOffset(0, offsetY.roundToInt()) }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        rotationZ = rotation
                    },
            )
            if (item.animated) {
                Text(
                    text = "GIF",
                    fontFamily = MonoFontFamily,
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(4.dp))
                        .background(bg.copy(alpha = 0.82f))
                        .padding(horizontal = 3.dp, vertical = 1.dp),
                )
            }
        }
        return
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.2.dp, accent.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
    ) {
        if (item.animated) {
            Text(
                text = "GIF",
                fontFamily = MonoFontFamily,
                fontSize = 7.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 2.dp),
            )
        }
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (item.hasBundledArt) {
                val previewPainter = if (LocalInspectionMode.current) {
                    painterResource(item.drawableResId)
                } else null
                AsyncImage(
                    model = item.drawableResId,
                    contentDescription = item.label,
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .offset { IntOffset(0, offsetY.roundToInt()) }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            rotationZ = rotation
                        }
                        .clip(RoundedCornerShape(10.dp)),
                )
            } else {
                Text(
                    text = item.stickerSymbol.ifBlank { item.display },
                    fontSize = 26.sp,
                    modifier = Modifier
                        .offset { IntOffset(0, offsetY.roundToInt()) }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            rotationZ = rotation
                        },
                )
            }
            Text(
                text = item.display,
                fontFamily = DisplayFontFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
