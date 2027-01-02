package com.example.ime

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Input
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.KeyboardSettings
import com.example.remote.HidReportEncoder
import com.example.remote.RemoteInputRouter
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily

@Composable
fun RemoteNumpadPanel(
    router: RemoteInputRouter,
    settings: KeyboardSettings,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val haptics = rememberKeyboardHapticController()
    var numLockOn by remember { mutableStateOf(true) }

    fun sendNumpad(usageId: Int, label: String, textFallback: String? = null, isSpecial: Boolean = false) {
        haptics.perform(
            if (isSpecial) KeyHapticCategory.ACTIONS else KeyHapticCategory.LETTERS,
            settings,
        )
        router.tapHidKey(
            usageId = usageId,
            label = label,
            localTextFallback = textFallback,
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("remote_numpad_panel"),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Row 1: NumLock, /, *, -
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            NumpadKey(
                label = if (numLockOn) "Num ON" else "Num OFF",
                active = numLockOn,
                isOperator = true,
                modifier = Modifier.weight(1f),
                testTag = "numpad_key_numlock",
            ) {
                numLockOn = !numLockOn
                sendNumpad(HidReportEncoder.KEY_NUM_LOCK, "NumLock", isSpecial = true)
            }
            NumpadKey(label = "/", isOperator = true, modifier = Modifier.weight(1f), testTag = "numpad_key_div") {
                sendNumpad(HidReportEncoder.KEY_KP_DIV, "/", "/")
            }
            NumpadKey(label = "*", isOperator = true, modifier = Modifier.weight(1f), testTag = "numpad_key_mul") {
                sendNumpad(HidReportEncoder.KEY_KP_MUL, "*", "*")
            }
            NumpadKey(label = "-", isOperator = true, modifier = Modifier.weight(1f), testTag = "numpad_key_minus") {
                sendNumpad(HidReportEncoder.KEY_KP_MINUS, "-", "-")
            }
        }

        // Row 2: 7, 8, 9, +
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            NumpadKey(label = "7", modifier = Modifier.weight(1f), testTag = "numpad_key_7") {
                sendNumpad(if (numLockOn) HidReportEncoder.KEY_KP_7 else 0x4A, "7", "7")
            }
            NumpadKey(label = "8", modifier = Modifier.weight(1f), testTag = "numpad_key_8") {
                sendNumpad(if (numLockOn) HidReportEncoder.KEY_KP_8 else HidReportEncoder.KEY_UP, "8", "8")
            }
            NumpadKey(label = "9", modifier = Modifier.weight(1f), testTag = "numpad_key_9") {
                sendNumpad(if (numLockOn) HidReportEncoder.KEY_KP_9 else 0x4B, "9", "9")
            }
            NumpadKey(label = "+", isOperator = true, modifier = Modifier.weight(1f), testTag = "numpad_key_plus") {
                sendNumpad(HidReportEncoder.KEY_KP_PLUS, "+", "+")
            }
        }

        // Row 3: 4, 5, 6, =
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            NumpadKey(label = "4", modifier = Modifier.weight(1f), testTag = "numpad_key_4") {
                sendNumpad(if (numLockOn) HidReportEncoder.KEY_KP_4 else HidReportEncoder.KEY_LEFT, "4", "4")
            }
            NumpadKey(label = "5", modifier = Modifier.weight(1f), testTag = "numpad_key_5") {
                sendNumpad(HidReportEncoder.KEY_KP_5, "5", "5")
            }
            NumpadKey(label = "6", modifier = Modifier.weight(1f), testTag = "numpad_key_6") {
                sendNumpad(if (numLockOn) HidReportEncoder.KEY_KP_6 else HidReportEncoder.KEY_RIGHT, "6", "6")
            }
            NumpadKey(label = "=", isOperator = true, modifier = Modifier.weight(1f), testTag = "numpad_key_equal") {
                sendNumpad(HidReportEncoder.KEY_KP_EQUAL, "=", "=")
            }
        }

        // Row 4: 1, 2, 3, Backspace
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            NumpadKey(label = "1", modifier = Modifier.weight(1f), testTag = "numpad_key_1") {
                sendNumpad(if (numLockOn) HidReportEncoder.KEY_KP_1 else 0x4D, "1", "1")
            }
            NumpadKey(label = "2", modifier = Modifier.weight(1f), testTag = "numpad_key_2") {
                sendNumpad(if (numLockOn) HidReportEncoder.KEY_KP_2 else HidReportEncoder.KEY_DOWN, "2", "2")
            }
            NumpadKey(label = "3", modifier = Modifier.weight(1f), testTag = "numpad_key_3") {
                sendNumpad(if (numLockOn) HidReportEncoder.KEY_KP_3 else 0x4E, "3", "3")
            }
            NumpadIconKey(
                icon = Icons.AutoMirrored.Filled.Backspace,
                contentDescription = "Backspace",
                tint = palette.accentMath,
                modifier = Modifier.weight(1f),
                testTag = "numpad_key_backspace",
            ) {
                haptics.perform(KeyHapticCategory.BACKSPACE, settings)
                router.tapHidKey(HidReportEncoder.KEY_BACKSPACE, label = "Backspace")
            }
        }

        // Row 5: 0 (wide), ., Tab, Enter
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            NumpadKey(label = "0", modifier = Modifier.weight(1.6f), testTag = "numpad_key_0") {
                sendNumpad(HidReportEncoder.KEY_KP_0, "0", "0")
            }
            NumpadKey(label = ".", modifier = Modifier.weight(0.9f), testTag = "numpad_key_dot") {
                sendNumpad(HidReportEncoder.KEY_KP_DOT, ".", ".")
            }
            NumpadKey(label = "Tab", isOperator = true, modifier = Modifier.weight(0.9f), testTag = "numpad_key_tab") {
                sendNumpad(HidReportEncoder.KEY_TAB, "Tab", "\t", isSpecial = true)
            }
            NumpadIconKey(
                icon = Icons.AutoMirrored.Filled.KeyboardReturn,
                contentDescription = "Enter",
                tint = Color(0xFF04131D),
                backgroundColor = palette.accent,
                modifier = Modifier.weight(1.1f),
                testTag = "numpad_key_enter",
            ) {
                sendNumpad(HidReportEncoder.KEY_KP_ENTER, "Enter", isSpecial = true)
            }
        }
    }
}

@Composable
private fun NumpadKey(
    label: String,
    modifier: Modifier = Modifier,
    isOperator: Boolean = false,
    active: Boolean = false,
    testTag: String? = null,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    val bg = when {
        active -> palette.accent.copy(alpha = 0.22f)
        isOperator -> palette.keySpecial
        else -> palette.keyNormal
    }
    val border = if (active) palette.accent else palette.border.copy(alpha = 0.65f)
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = if (isOperator) MonoFontFamily else DisplayFontFamily,
            fontSize = if (isOperator) 11.sp else 16.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) palette.accent else palette.keyText,
        )
    }
}

@Composable
private fun NumpadIconKey(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    modifier: Modifier = Modifier,
    backgroundColor: Color? = null,
    testTag: String? = null,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(backgroundColor ?: palette.keySpecial)
            .border(1.dp, palette.border.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
fun RemoteDpadPanel(
    router: RemoteInputRouter,
    settings: KeyboardSettings,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val haptics = rememberKeyboardHapticController()

    fun tapNav(usageId: Int, label: String) {
        haptics.perform(KeyHapticCategory.TRACKPAD_CLICK, settings)
        router.tapHidKey(usageId, label = label)
    }

    fun tapMedia(usage16: Int, label: String) {
        haptics.perform(KeyHapticCategory.ACTIONS, settings)
        router.sendConsumerKey(usage16, label)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("remote_dpad_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Top Smart TV System Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RemoteMediaPill("Back", Icons.AutoMirrored.Filled.ArrowBack, "dpad_tv_back") {
                tapMedia(HidReportEncoder.CONSUMER_BACK, "Back")
            }
            RemoteMediaPill("Home", Icons.Filled.Home, "dpad_tv_home") {
                tapMedia(HidReportEncoder.CONSUMER_HOME, "Home")
            }
            RemoteMediaPill("Menu", Icons.Filled.Menu, "dpad_tv_menu") {
                tapMedia(HidReportEncoder.CONSUMER_MENU, "Menu")
            }
            RemoteMediaPill("Source", Icons.Filled.Input, "dpad_tv_source") {
                tapMedia(HidReportEncoder.CONSUMER_INPUT_SELECT, "Source")
            }
            RemoteMediaPill("Mute", Icons.AutoMirrored.Filled.VolumeOff, "dpad_tv_mute") {
                tapMedia(HidReportEncoder.CONSUMER_MUTE, "Mute")
            }
        }

        // Main Ergonomic Cluster: Volume Rocker | Circular D-Pad | Channel & Media Rocker
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left Volume Rocker
            Column(
                modifier = Modifier
                    .width(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.keySpecial)
                    .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                    .padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RockerButton(
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    label = "VOL+",
                    contentDescription = "Volume Up",
                    testTag = "dpad_vol_up",
                ) { tapMedia(HidReportEncoder.CONSUMER_VOL_UP, "Vol +") }
                RockerButton(
                    icon = Icons.Filled.VolumeDown,
                    label = "VOL-",
                    contentDescription = "Volume Down",
                    testTag = "dpad_vol_down",
                ) { tapMedia(HidReportEncoder.CONSUMER_VOL_DOWN, "Vol -") }
            }

            // Center Circular D-Pad Ring + OK Button
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                palette.accent.copy(alpha = 0.14f),
                                palette.canvasBg,
                            )
                        )
                    )
                    .border(1.dp, palette.border, RoundedCornerShape(22.dp))
                    .padding(10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DpadDirectionButton(
                        icon = Icons.Filled.KeyboardArrowUp,
                        contentDescription = "D-Pad Up",
                        testTag = "dpad_dir_up",
                    ) { tapNav(HidReportEncoder.KEY_UP, "Up") }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DpadDirectionButton(
                            icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "D-Pad Left",
                            testTag = "dpad_dir_left",
                        ) { tapNav(HidReportEncoder.KEY_LEFT, "Left") }

                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                                .clickable { tapNav(HidReportEncoder.KEY_ENTER, "OK") }
                                .testTag("dpad_dir_ok"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "OK",
                                fontFamily = DisplayFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF04131D),
                            )
                        }

                        DpadDirectionButton(
                            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "D-Pad Right",
                            testTag = "dpad_dir_right",
                        ) { tapNav(HidReportEncoder.KEY_RIGHT, "Right") }
                    }

                    DpadDirectionButton(
                        icon = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "D-Pad Down",
                        testTag = "dpad_dir_down",
                    ) { tapNav(HidReportEncoder.KEY_DOWN, "Down") }
                }
            }

            // Right Channel + Esc/Enter Column
            Column(
                modifier = Modifier
                    .width(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.keySpecial)
                    .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                    .padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RockerButton(
                    icon = Icons.Filled.KeyboardArrowUp,
                    label = "CH+",
                    contentDescription = "Channel Up",
                    testTag = "dpad_ch_up",
                ) { tapMedia(HidReportEncoder.CONSUMER_CH_UP, "Ch +") }
                RockerButton(
                    icon = Icons.Filled.KeyboardArrowDown,
                    label = "CH-",
                    contentDescription = "Channel Down",
                    testTag = "dpad_ch_down",
                ) { tapMedia(HidReportEncoder.CONSUMER_CH_DOWN, "Ch -") }
            }
        }

        // Bottom Playback Transport Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RemoteMediaPill("Prev", Icons.Filled.SkipPrevious, "dpad_media_prev", Modifier.weight(1f)) {
                tapMedia(HidReportEncoder.CONSUMER_PREV_TRACK, "Prev")
            }
            RemoteMediaPill("Play", Icons.Filled.PlayArrow, "dpad_media_play", Modifier.weight(1.2f), highlight = true) {
                tapMedia(HidReportEncoder.CONSUMER_PLAY_PAUSE, "Play/Pause")
            }
            RemoteMediaPill("Next", Icons.Filled.SkipNext, "dpad_media_next", Modifier.weight(1f)) {
                tapMedia(HidReportEncoder.CONSUMER_NEXT_TRACK, "Next")
            }
        }
    }
}

@Composable
private fun DpadDirectionButton(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.keyNormal)
            .border(1.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = palette.keyText,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun RockerButton(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.keyNormal)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = palette.accent,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = palette.keySubText,
        )
    }
}

@Composable
internal fun RemoteMediaPill(
    label: String,
    icon: ImageVector,
    testTag: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlight) palette.accent.copy(alpha = 0.2f) else palette.keySpecial)
            .border(
                1.dp,
                if (highlight) palette.accent else palette.border.copy(alpha = 0.65f),
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlight) palette.accent else palette.keyText,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) palette.accent else palette.keyText,
            maxLines = 1,
        )
    }
}
