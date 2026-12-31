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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ImeEventBus
import com.example.data.KeyboardSettings
import com.example.data.MiniWindowTool
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily

/**
 * Tiny translucent corner pill shown when an external keyboard/mouse is connected
 * or no editable field is focused. Keeps the screen open while giving one-tap access
 * to Expand, Voice, and Screen Capture.
 */
@Composable
fun CollapsedCornerPill(
    peripheralState: PeripheralState,
    settings: KeyboardSettings,
    isPasswordField: Boolean,
    reasonLabel: String,
    isPinnedOpen: Boolean,
    onExpand: () -> Unit,
    onTogglePin: () -> Unit,
    onQuickVoice: () -> Unit,
    onQuickCapture: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.BottomEnd,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 50.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(palette.toolbarBackground.copy(alpha = 0.94f))
                .border(1.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(26.dp))
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onExpand)
                    .padding(end = 8.dp, top = 8.dp, bottom = 8.dp)
                    .testTag("ime_pill_expand"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (settings.onlineAiEnabled) palette.accent else palette.accentVoice)
                )
                Icon(
                    imageVector = when {
                        peripheralState.hasHardwareKeyboard -> Icons.Filled.Keyboard
                        peripheralState.hasExternalMouse -> Icons.Filled.Mouse
                        else -> Icons.Filled.OpenInFull
                    },
                    contentDescription = "Expand keyboard",
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp),
                )
                Column {
                    Text(
                        text = "KeyScribe",
                        fontFamily = DisplayFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.keyText,
                    )
                    Text(
                        text = reasonLabel,
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        color = palette.keySubText,
                    )
                }
            }

            if (!isPasswordField) {
                IconButton(
                    onClick = onQuickVoice,
                    modifier = Modifier.testTag("ime_pill_voice"),
                ) {
                    Icon(
                        Icons.Filled.Mic,
                        contentDescription = "Quick voice bar",
                        tint = palette.accentVoice,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onQuickCapture,
                    modifier = Modifier.testTag("ime_pill_capture"),
                ) {
                    Icon(
                        Icons.Filled.Screenshot,
                        contentDescription = "Capture screen",
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.testTag("ime_pill_pin"),
            ) {
                Icon(
                    imageVector = if (isPinnedOpen) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = "Pin keyboard open",
                    tint = if (isPinnedOpen) palette.accentMath else palette.keySubText,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * Compact docked real-time mini bar showing live voice transcribing, math solving,
 * and quick capture controls without covering the active app.
 */
@Composable
fun CompactLiveMiniBar(
    controller: InputController,
    settings: KeyboardSettings,
    onExpandFull: () -> Unit,
    onCollapsePill: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val state by ImeEventBus.miniWindowState.collectAsState()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.toolbarBackground)
            .border(0.75.dp, palette.accent.copy(alpha = 0.5f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = when (state.activeTool) {
                    MiniWindowTool.MATH -> Icons.Filled.Functions
                    MiniWindowTool.CAPTURE -> Icons.Filled.Screenshot
                    else -> Icons.Filled.Mic
                },
                contentDescription = null,
                tint = if (state.activeTool == MiniWindowTool.MATH) palette.accentMath else palette.accentVoice,
                modifier = Modifier.size(16.dp),
            )

            // Active voice language quick cycle chip
            if (state.activeTool != MiniWindowTool.MATH && settings.selectedVoiceLanguages.isNotEmpty()) {
                val langs = settings.selectedVoiceLanguages.toList()
                val nextIdx = (langs.indexOf(settings.activeVoiceLanguageTag) + 1) % langs.size
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.keySpecial)
                        .clickable { controller.onSelectVoiceLanguage(langs[nextIdx]) }
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = settings.activeVoiceLanguageTag,
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        color = palette.accent,
                    )
                }
            }

            if (state.isListening) {
                Row(
                    modifier = Modifier.height(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(0.45f, 0.8f, 1f, 0.65f, 0.9f).forEach { w ->
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 1.5.dp)
                                .width(3.dp)
                                .height((4f + 13f * w * state.rmsLevel.coerceAtLeast(0.2f)).dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.accentVoice)
                        )
                    }
                }
            }

            val preview = when {
                state.activeTool == MiniWindowTool.MATH && state.mathAnswer.isNotBlank() ->
                    "${state.mathEquation} = ${state.mathAnswer}"
                state.partialText.isNotBlank() -> state.partialText
                state.finalText.isNotBlank() -> state.finalText
                state.errorMessage != null -> state.errorMessage.orEmpty()
                else -> state.statusMessage
            }

            Text(
                text = preview,
                fontFamily = if (state.activeTool == MiniWindowTool.MATH) MonoFontFamily else DisplayFontFamily,
                fontSize = 12.sp,
                color = if (state.errorMessage != null) MaterialTheme.colorScheme.error else palette.keyText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            IconButton(
                onClick = { controller.toggleFloatingOverlay() },
                modifier = Modifier.testTag("ime_minibar_popout"),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Pop out floating window",
                    tint = if (state.isOverlayActive) palette.accent else palette.keySubText,
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(
                onClick = onExpandFull,
                modifier = Modifier.testTag("ime_minibar_expand"),
            ) {
                Icon(
                    Icons.Filled.OpenInFull,
                    contentDescription = "Expand keyboard",
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(
                onClick = onCollapsePill,
                modifier = Modifier.testTag("ime_minibar_close"),
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "Collapse to pill",
                    tint = palette.keySubText,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        val insertText = when {
            state.activeTool == MiniWindowTool.MATH && state.mathAnswer.isNotBlank() -> state.mathAnswer
            state.partialText.isNotBlank() -> state.partialText
            else -> state.finalText
        }
        if (insertText.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accent)
                        .clickable { controller.commitText("$insertText ") }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Insert",
                        fontFamily = DisplayFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
                Spacer(modifier = Modifier.width(2.dp))
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.keySpecial)
                        .clickable { controller.requestCaptureScreen() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Capture",
                        fontFamily = DisplayFontFamily,
                        fontSize = 11.sp,
                        color = palette.keyText,
                    )
                }
            }
        }
    }
}
