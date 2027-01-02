package com.example.ime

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.text.OfflineTranslator
import com.example.text.TranslateDirection
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily

/**
 * Adaptive in-keyboard Offline EN <-> ID translator panel.
 * Supports AUTO / EN->ID / ID->EN switching, pulling text from the active
 * selection/field, and one-tap Insert or Replace Selection without switching apps.
 */
@Composable
fun InlineTranslatePanel(
    controller: InputController,
    seedText: String? = null,
    onSeedConsumed: () -> Unit = {},
    onStatusNotice: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val onAccent = MaterialTheme.colorScheme.onPrimary
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    var sourceText by remember { mutableStateOf("") }
    var direction by remember { mutableStateOf(TranslateDirection.AUTO) }
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(seedText) {
        if (!seedText.isNullOrBlank()) {
            sourceText = seedText.trim()
            notice = null
            onSeedConsumed()
        }
    }

    val translation = remember(sourceText, direction) {
        OfflineTranslator.translate(sourceText, direction)
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Header: honest offline badge + direction pills + swap
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.canvasBg)
                    .border(0.75.dp, palette.border.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Translate,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.translate_title),
                        fontFamily = DisplayFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.keyText,
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(R.string.translate_engine_badge),
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        color = palette.accentMath,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TranslateDirection.entries.forEach { dir ->
                        val selected = direction == dir
                        Box(
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) palette.accent else palette.keySpecial)
                                .border(
                                    0.75.dp,
                                    if (selected) palette.accent else palette.border.copy(alpha = 0.45f),
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable { direction = dir }
                                .padding(horizontal = 8.dp)
                                .testTag("translate_dir_${dir.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = dir.shortLabel,
                                fontFamily = MonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) onAccent else palette.keyText,
                            )
                        }
                    }
                }
                IconButton(
                    onClick = {
                        direction = when (translation.directionUsed) {
                            TranslateDirection.EN_TO_ID -> TranslateDirection.ID_TO_EN
                            else -> TranslateDirection.EN_TO_ID
                        }
                        if (translation.translatedText.isNotBlank()) {
                            sourceText = translation.translatedText
                        }
                    },
                    modifier = Modifier.testTag("translate_swap_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = stringResource(R.string.translate_swap_cd),
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Source input + quick field/clear actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.keySpecial)
                    .border(0.75.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (sourceText.isEmpty()) {
                        Text(
                            text = stringResource(R.string.translate_input_hint),
                            fontFamily = DisplayFontFamily,
                            fontSize = 11.sp,
                            color = palette.keySubText,
                        )
                    }
                    BasicTextField(
                        value = sourceText,
                        onValueChange = { sourceText = it.take(400) },
                        maxLines = 3,
                        textStyle = TextStyle(
                            fontFamily = DisplayFontFamily,
                            fontSize = 12.sp,
                            color = palette.keyText,
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("translate_source_input"),
                    )
                }
                if (sourceText.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            sourceText = ""
                            notice = null
                        },
                        modifier = Modifier.testTag("translate_clear_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Clear,
                            contentDescription = stringResource(R.string.translate_clear_cd),
                            tint = palette.keySubText,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // Pull from field + Insert / Replace actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TranslateActionChip(
                    label = stringResource(R.string.translate_from_field_btn),
                    icon = Icons.Filled.ContentPaste,
                    highlighted = false,
                    testTag = "translate_from_field_btn",
                ) {
                    val pulled = controller.getSelectedOrSurroundingText().trim()
                    if (pulled.isEmpty()) {
                        notice = "No text selected or nearby in the field."
                    } else {
                        sourceText = pulled.take(400)
                        notice = "Loaded text from active field."
                    }
                }
                TranslateActionChip(
                    label = stringResource(R.string.translate_insert_btn),
                    icon = Icons.Filled.Translate,
                    highlighted = translation.translatedText.isNotBlank(),
                    testTag = "translate_insert_btn",
                ) {
                    if (translation.translatedText.isNotBlank()) {
                        controller.commitText(translation.translatedText)
                        val msg = "Inserted ${translation.directionUsed.shortLabel}"
                        notice = msg
                        onStatusNotice(msg)
                    }
                }
                TranslateActionChip(
                    label = stringResource(R.string.translate_replace_btn),
                    icon = Icons.Filled.SwapHoriz,
                    highlighted = false,
                    testTag = "translate_replace_btn",
                ) {
                    if (translation.translatedText.isNotBlank()) {
                        val range = controller.getSelectionRange()
                        if (range != null && range.first != range.second) {
                            controller.commitText(translation.translatedText)
                            val msg = "Replaced selection (${translation.directionUsed.shortLabel})"
                            notice = msg
                            onStatusNotice(msg)
                        } else {
                            controller.performContextAction(EditContextAction.SELECT_ALL)
                            controller.commitText(translation.translatedText)
                            val msg = "Replaced field text (${translation.directionUsed.shortLabel})"
                            notice = msg
                            onStatusNotice(msg)
                        }
                    }
                }
            }

            // Output preview card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.canvasBg)
                    .border(
                        1.dp,
                        if (translation.translatedText.isNotBlank()) palette.accent.copy(alpha = 0.5f)
                        else palette.border.copy(alpha = 0.45f),
                        RoundedCornerShape(12.dp),
                    )
                    .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${translation.detectedSource.uppercase()} → ${translation.targetLanguage.uppercase()}",
                            fontFamily = MonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.accent,
                        )
                        if (translation.totalTokens > 0) {
                            Text(
                                text = "${translation.coveragePercent}% phrase match",
                                fontFamily = MonoFontFamily,
                                fontSize = 9.sp,
                                color = palette.keySubText,
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    Text(
                        text = translation.translatedText.ifBlank {
                            notice ?: stringResource(R.string.translate_output_empty)
                        },
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        fontWeight = if (translation.translatedText.isNotBlank()) FontWeight.Medium else FontWeight.Normal,
                        color = if (translation.translatedText.isNotBlank()) palette.keyText else palette.keySubText,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("translate_output_text"),
                    )
                }
                if (translation.translatedText.isNotBlank()) {
                    IconButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(translation.translatedText))
                            notice = "Copied translation"
                            onStatusNotice("Copied translation")
                        },
                        modifier = Modifier.testTag("translate_copy_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = stringResource(R.string.translate_copy_cd),
                            tint = palette.keySubText,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslateActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlighted: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    val onAccent = MaterialTheme.colorScheme.onPrimary
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlighted) palette.accent else palette.keySpecial)
            .border(
                0.75.dp,
                if (highlighted) palette.accent else palette.border.copy(alpha = 0.55f),
                RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlighted) onAccent else palette.accent,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlighted) onAccent else palette.keyText,
        )
    }
}
