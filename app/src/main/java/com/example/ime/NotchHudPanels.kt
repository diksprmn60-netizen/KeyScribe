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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.KeyboardLayoutMode
import com.example.data.KeyboardSettings
import com.example.data.MiniWindowState
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily

enum class NotchHudTab(val label: String) {
    ACTIONS("Actions"),
    TOGGLES("Toggles"),
    STATUS("Status"),
}

data class NotchQuickToggleCallbacks(
    val onToggleHaptics: () -> Unit = {},
    val onToggleIncognito: () -> Unit = {},
    val onToggleOnlineAi: () -> Unit = {},
    val onToggleNumberRow: () -> Unit = {},
    val onToggleAutocorrect: () -> Unit = {},
    val onToggleSwipeGestures: () -> Unit = {},
    val onToggleClipboardHistory: () -> Unit = {},
    val onCycleLayoutMode: () -> Unit = {},
)

data class NotchHudStatus(
    val aiModeLabel: String,
    val aiActive: Boolean,
    val peripheralLabel: String,
    val hasHardwarePeripheral: Boolean,
    val privacyLabel: String,
    val isIncognito: Boolean,
    val layoutSummary: String,
    val voiceSummary: String,
    val nextLayoutMode: KeyboardLayoutMode,
)

fun nextKeyboardLayoutMode(current: KeyboardLayoutMode): KeyboardLayoutMode = when (current) {
    KeyboardLayoutMode.STANDARD -> KeyboardLayoutMode.SPLIT
    KeyboardLayoutMode.SPLIT -> KeyboardLayoutMode.FLOATING
    KeyboardLayoutMode.FLOATING -> KeyboardLayoutMode.STANDARD
}

fun buildNotchHudStatus(
    settings: KeyboardSettings,
    peripheralState: PeripheralState,
    isCustomApiKeyActive: Boolean,
): NotchHudStatus {
    val aiLabel = when {
        !settings.onlineAiEnabled -> "Offline"
        isCustomApiKeyActive -> "BYOK Key"
        else -> "Firebase AI"
    }
    val peripheralLabel = when {
        peripheralState.hasHardwareKeyboard && peripheralState.hasExternalMouse -> "KB + Mouse"
        peripheralState.hasHardwareKeyboard -> "HW Keyboard"
        peripheralState.hasExternalMouse -> "Ext Mouse"
        else -> "Touch"
    }
    val privacyLabel = when {
        settings.incognitoMode -> "Incognito"
        settings.clipboardHistoryEnabled -> "Clips ON"
        else -> "Clips OFF"
    }
    val layoutSummary = "${settings.layoutMode.label} · ${settings.stylePreset.label}"
    val voiceSummary = "${settings.activeVoiceLanguageTag} · ${
        if (settings.voiceEngineMode.name == "AI_POLISHED_SPEECH" && settings.onlineAiEnabled) {
            "AI Polish"
        } else {
            "On-Device"
        }
    }"
    return NotchHudStatus(
        aiModeLabel = aiLabel,
        aiActive = settings.onlineAiEnabled,
        peripheralLabel = peripheralLabel,
        hasHardwarePeripheral = peripheralState.hasAnyExternalPeripheral,
        privacyLabel = privacyLabel,
        isIncognito = settings.incognitoMode,
        layoutSummary = layoutSummary,
        voiceSummary = voiceSummary,
        nextLayoutMode = nextKeyboardLayoutMode(settings.layoutMode),
    )
}

@Composable
fun NotchHudTabBar(
    selectedTab: NotchHudTab,
    onSelectTab: (NotchHudTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0D131F))
            .border(0.6.dp, palette.border.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        NotchHudTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) palette.accent else Color.Transparent)
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .testTag("notch_tab_${tab.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = tab.label,
                    fontFamily = DisplayFontFamily,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) Color(0xFF04131D) else Color(0xFFCBD5E1),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun NotchStatusTelemetryStrip(
    hudStatus: NotchHudStatus,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NotchTelemetryChip(
            label = hudStatus.aiModeLabel,
            dotColor = if (hudStatus.aiActive) palette.accent else Color(0xFF64748B),
            testTag = "notch_telemetry_ai",
        )
        NotchTelemetryChip(
            label = hudStatus.peripheralLabel,
            dotColor = if (hudStatus.hasHardwarePeripheral) palette.accentVoice else Color(0xFF94A3B8),
            testTag = "notch_telemetry_peripheral",
        )
        NotchTelemetryChip(
            label = hudStatus.privacyLabel,
            dotColor = if (hudStatus.isIncognito) palette.accentMath else Color(0xFF38BDF8),
            testTag = "notch_telemetry_privacy",
        )
        NotchTelemetryChip(
            label = hudStatus.layoutSummary,
            dotColor = Color(0xFF818CF8),
            testTag = "notch_telemetry_layout",
        )
    }
}

@Composable
private fun NotchTelemetryChip(
    label: String,
    dotColor: Color,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xFF101827))
            .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 9.sp,
            color = Color(0xFFE2E8F0),
            maxLines = 1,
        )
    }
}

@Composable
fun NotchQuickTogglesGrid(
    settings: KeyboardSettings,
    callbacks: NotchQuickToggleCallbacks,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NotchToggleTile(
                icon = Icons.Filled.Vibration,
                label = "Haptics",
                valueText = if (settings.hapticsEnabled) settings.hapticPreset.label else "OFF",
                active = settings.hapticsEnabled,
                accent = palette.accent,
                testTag = "notch_toggle_haptics",
                onClick = callbacks.onToggleHaptics,
                modifier = Modifier.weight(1f),
            )
            NotchToggleTile(
                icon = Icons.Filled.VisibilityOff,
                label = "Incognito",
                valueText = if (settings.incognitoMode) "ON" else "OFF",
                active = settings.incognitoMode,
                accent = palette.accentMath,
                testTag = "notch_toggle_incognito",
                onClick = callbacks.onToggleIncognito,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NotchToggleTile(
                icon = if (settings.onlineAiEnabled) Icons.Filled.Cloud else Icons.Filled.CloudOff,
                label = "Online AI",
                valueText = if (settings.onlineAiEnabled) "ON" else "Offline",
                active = settings.onlineAiEnabled,
                accent = palette.accentVoice,
                testTag = "notch_toggle_online_ai",
                onClick = callbacks.onToggleOnlineAi,
                modifier = Modifier.weight(1f),
            )
            NotchToggleTile(
                icon = Icons.Filled.Pin,
                label = "Num Row",
                valueText = if (settings.showNumberRow) "Shown" else "Hidden",
                active = settings.showNumberRow,
                accent = palette.accent,
                testTag = "notch_toggle_number_row",
                onClick = callbacks.onToggleNumberRow,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NotchToggleTile(
                icon = Icons.Filled.AutoFixHigh,
                label = "Auto-Fix",
                valueText = if (settings.autocorrectEnabled) "ON" else "OFF",
                active = settings.autocorrectEnabled,
                accent = Color(0xFF38BDF8),
                testTag = "notch_toggle_autocorrect",
                onClick = callbacks.onToggleAutocorrect,
                modifier = Modifier.weight(1f),
            )
            NotchToggleTile(
                icon = Icons.Filled.Gesture,
                label = "Swipes",
                valueText = if (settings.swipeGesturesEnabled) "ON" else "OFF",
                active = settings.swipeGesturesEnabled,
                accent = Color(0xFFA78BFA),
                testTag = "notch_toggle_swipes",
                onClick = callbacks.onToggleSwipeGestures,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NotchToggleTile(
                icon = Icons.Filled.ContentPaste,
                label = "Clips",
                valueText = if (settings.clipboardHistoryEnabled) "Saving" else "Paused",
                active = settings.clipboardHistoryEnabled,
                accent = palette.accentVoice,
                testTag = "notch_toggle_clipboard",
                onClick = callbacks.onToggleClipboardHistory,
                modifier = Modifier.weight(1f),
            )
            NotchToggleTile(
                icon = Icons.Filled.DashboardCustomize,
                label = "Layout",
                valueText = settings.layoutMode.label,
                active = settings.layoutMode != KeyboardLayoutMode.STANDARD,
                accent = palette.accent,
                testTag = "notch_toggle_layout_mode",
                onClick = callbacks.onCycleLayoutMode,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun NotchToggleTile(
    icon: ImageVector,
    label: String,
    valueText: String,
    active: Boolean,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) accent.copy(alpha = 0.16f) else Color(0xFF101724))
            .border(
                width = if (active) 1.dp else 0.6.dp,
                color = if (active) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) accent else Color(0xFF94A3B8),
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                fontFamily = DisplayFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = valueText,
            fontFamily = MonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) accent else Color(0xFF94A3B8),
            maxLines = 1,
        )
    }
}

@Composable
fun NotchStatusMonitorPanel(
    state: MiniWindowState,
    settings: KeyboardSettings,
    peripheralState: PeripheralState,
    hudStatus: NotchHudStatus,
    dockState: NotchDockState,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0E1522))
            .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .padding(10.dp)
            .testTag("notch_status_monitor_panel"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        NotchStatusRow(
            icon = if (hudStatus.aiActive) Icons.Filled.Cloud else Icons.Filled.CloudOff,
            label = "AI Engine",
            value = hudStatus.aiModeLabel,
            valueColor = if (hudStatus.aiActive) palette.accent else Color(0xFF94A3B8),
        )
        NotchStatusRow(
            icon = if (peripheralState.hasExternalMouse) Icons.Filled.Mouse else Icons.Filled.Keyboard,
            label = "Peripherals",
            value = buildString {
                append(hudStatus.peripheralLabel)
                val deviceName = peripheralState.keyboardNames.firstOrNull()
                    ?: peripheralState.mouseNames.firstOrNull()
                if (!deviceName.isNullOrBlank()) {
                    append(" · ")
                    append(deviceName)
                }
            },
            valueColor = if (hudStatus.hasHardwarePeripheral) palette.accentVoice else Color(0xFFE2E8F0),
        )
        NotchStatusRow(
            icon = Icons.Filled.DashboardCustomize,
            label = "Keyboard",
            value = "${hudStatus.layoutSummary} · ${settings.keyHeightDp}dp",
            valueColor = Color(0xFFE2E8F0),
        )
        NotchStatusRow(
            icon = Icons.Filled.PrivacyTip,
            label = "Voice & Privacy",
            value = "${hudStatus.voiceSummary} · ${hudStatus.privacyLabel}",
            valueColor = if (hudStatus.isIncognito) palette.accentMath else Color(0xFFE2E8F0),
        )
        NotchStatusRow(
            icon = Icons.Filled.Pin,
            label = "HUD Anchor",
            value = "${dockState.name.lowercase().replaceFirstChar { it.uppercase() }} · ${state.statusMessage}",
            valueColor = palette.accent,
        )
    }
}

@Composable
private fun NotchStatusRow(
    icon: ImageVector,
    label: String,
    value: String,
    valueColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFF94A3B8),
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                fontFamily = DisplayFontFamily,
                fontSize = 11.sp,
                color = Color(0xFF94A3B8),
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
