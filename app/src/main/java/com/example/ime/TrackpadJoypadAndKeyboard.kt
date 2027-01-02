package com.example.ime

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.KeyboardSettings
import com.example.remote.HidReportEncoder
import com.example.remote.RemoteInputRouter
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlin.math.hypot

@Composable
fun RemoteJoypadPanel(
    router: RemoteInputRouter,
    settings: KeyboardSettings,
    isFullConsole: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val haptics = rememberKeyboardHapticController()

    var lx by remember { mutableFloatStateOf(0f) }
    var ly by remember { mutableFloatStateOf(0f) }
    var rx by remember { mutableFloatStateOf(0f) }
    var ry by remember { mutableFloatStateOf(0f) }
    var dUp by remember { mutableStateOf(false) }
    var dDown by remember { mutableStateOf(false) }
    var dLeft by remember { mutableStateOf(false) }
    var dRight by remember { mutableStateOf(false) }
    var buttonsMask by remember { mutableIntStateOf(0) }

    fun pushGamepadState() {
        val hat = HidReportEncoder.dpadToHatSwitch(dUp, dDown, dLeft, dRight)
        router.updateGamepadState(
            lx = lx,
            ly = ly,
            rx = rx,
            ry = ry,
            hat = hat,
            buttonsMask = buttonsMask,
            swapAB = settings.remoteSwapAB,
            invertRightY = settings.remoteInvertRightY,
        )
    }

    fun setButton(bit: Int, down: Boolean) {
        val next = if (down) buttonsMask or bit else buttonsMask and bit.inv()
        if (next != buttonsMask) {
            buttonsMask = next
            if (down) haptics.perform(KeyHapticCategory.TRACKPAD_CLICK, settings)
            pushGamepadState()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("remote_joypad_panel"),
    ) {
        val isWide = maxWidth >= 520.dp || isFullConsole
        val stickSize = if (isWide) 128.dp else 104.dp

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Top Shoulder / Trigger & Menu Strip (L2, L1, Select, Start, R1, R2)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GamepadMomentaryButton("L2", HidReportEncoder.GP_BTN_L2, palette.accentMath, Modifier.weight(1f), "joypad_btn_l2") { bit, down -> setButton(bit, down) }
                GamepadMomentaryButton("L1", HidReportEncoder.GP_BTN_L1, palette.accent, Modifier.weight(1f), "joypad_btn_l1") { bit, down -> setButton(bit, down) }
                GamepadMomentaryButton("SEL", HidReportEncoder.GP_BTN_SELECT, palette.keySubText, Modifier.weight(0.85f), "joypad_btn_select") { bit, down -> setButton(bit, down) }
                GamepadMomentaryButton("START", HidReportEncoder.GP_BTN_START, palette.keySubText, Modifier.weight(0.85f), "joypad_btn_start") { bit, down -> setButton(bit, down) }
                GamepadMomentaryButton("R1", HidReportEncoder.GP_BTN_R1, palette.accent, Modifier.weight(1f), "joypad_btn_r1") { bit, down -> setButton(bit, down) }
                GamepadMomentaryButton("R2", HidReportEncoder.GP_BTN_R2, palette.accentMath, Modifier.weight(1f), "joypad_btn_r2") { bit, down -> setButton(bit, down) }
            }

            // Main Dual-Stick Console Deck
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left Analog Stick + L3
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AnalogThumbstick(
                        label = "L",
                        accent = palette.accent,
                        sizeDp = stickSize,
                        testTag = "joypad_left_stick",
                        onMove = { nx, ny ->
                            lx = nx
                            ly = ny
                            pushGamepadState()
                        },
                    )
                    GamepadMomentaryButton("L3", HidReportEncoder.GP_BTN_L3, palette.accent, Modifier.width(64.dp), "joypad_btn_l3") { bit, down ->
                        setButton(bit, down)
                    }
                }

                // Center Micro D-Pad + TV Media Quick Keys
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    GamepadHatToggle(
                        icon = Icons.Filled.KeyboardArrowUp,
                        contentDescription = "Hat Up",
                        testTag = "joypad_hat_up",
                        onPressChange = { dUp = it; pushGamepadState() },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        GamepadHatToggle(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Hat Left",
                            testTag = "joypad_hat_left",
                            onPressChange = { dLeft = it; pushGamepadState() },
                        )
                        GamepadHatToggle(
                            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Hat Right",
                            testTag = "joypad_hat_right",
                            onPressChange = { dRight = it; pushGamepadState() },
                        )
                    }
                    GamepadHatToggle(
                        icon = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Hat Down",
                        testTag = "joypad_hat_down",
                        onPressChange = { dDown = it; pushGamepadState() },
                    )
                }

                // Right Cluster: ABXY Diamond + Right Stick (R3)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnalogThumbstick(
                            label = "R",
                            accent = palette.accentVoice,
                            sizeDp = if (isWide) stickSize else 92.dp,
                            testTag = "joypad_right_stick",
                            onMove = { nx, ny ->
                                rx = nx
                                ry = ny
                                pushGamepadState()
                            },
                        )

                        // ABXY Face Cluster
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            GamepadFaceCircle(
                                label = "Y",
                                bit = HidReportEncoder.GP_BTN_Y,
                                accent = Color(0xFFFBBF24),
                                testTag = "joypad_btn_y",
                            ) { bit, down -> setButton(bit, down) }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GamepadFaceCircle(
                                    label = "X",
                                    bit = HidReportEncoder.GP_BTN_X,
                                    accent = Color(0xFF38BDF8),
                                    testTag = "joypad_btn_x",
                                ) { bit, down -> setButton(bit, down) }
                                GamepadFaceCircle(
                                    label = if (settings.remoteSwapAB) "A" else "B",
                                    bit = HidReportEncoder.GP_BTN_B,
                                    accent = Color(0xFFF87171),
                                    testTag = "joypad_btn_b",
                                ) { bit, down -> setButton(bit, down) }
                            }
                            GamepadFaceCircle(
                                label = if (settings.remoteSwapAB) "B" else "A",
                                bit = HidReportEncoder.GP_BTN_A,
                                accent = Color(0xFF4ADE80),
                                testTag = "joypad_btn_a",
                            ) { bit, down -> setButton(bit, down) }
                        }
                    }
                    GamepadMomentaryButton("R3", HidReportEncoder.GP_BTN_R3, palette.accentVoice, Modifier.width(64.dp), "joypad_btn_r3") { bit, down ->
                        setButton(bit, down)
                    }
                }
            }

            // Smart TV Media & System Dock directly inside Joypad mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RemoteMediaPill("TV Home", Icons.Filled.Home, "joypad_tv_home") {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    router.sendConsumerKey(HidReportEncoder.CONSUMER_HOME, "Home")
                }
                RemoteMediaPill("Back", Icons.AutoMirrored.Filled.ArrowBack, "joypad_tv_back") {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    router.sendConsumerKey(HidReportEncoder.CONSUMER_BACK, "Back")
                }
                RemoteMediaPill("Play", Icons.Filled.PlayArrow, "joypad_tv_play") {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    router.sendConsumerKey(HidReportEncoder.CONSUMER_PLAY_PAUSE, "Play/Pause")
                }
                RemoteMediaPill("Vol-", Icons.Filled.VolumeDown, "joypad_tv_voldown") {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    router.sendConsumerKey(HidReportEncoder.CONSUMER_VOL_DOWN, "Vol -")
                }
                RemoteMediaPill("Vol+", Icons.AutoMirrored.Filled.VolumeUp, "joypad_tv_volup") {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    router.sendConsumerKey(HidReportEncoder.CONSUMER_VOL_UP, "Vol +")
                }
                RemoteMediaPill("Mute", Icons.AutoMirrored.Filled.VolumeOff, "joypad_tv_mute") {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    router.sendConsumerKey(HidReportEncoder.CONSUMER_MUTE, "Mute")
                }
            }
        }
    }
}

@Composable
private fun AnalogThumbstick(
    label: String,
    accent: Color,
    sizeDp: androidx.compose.ui.unit.Dp,
    testTag: String,
    onMove: (Float, Float) -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var isPressed by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(palette.keySpecial, palette.canvasBg)
                )
            )
            .border(
                width = if (isPressed) 1.5.dp else 1.dp,
                color = if (isPressed) accent else palette.border,
                shape = CircleShape,
            )
            .pointerInput(sizeDp) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    isPressed = true
                    val radiusPx = (size.width / 2f).coerceAtLeast(1f)
                    val maxTravel = (radiusPx * 0.65f).coerceAtLeast(1f)

                    fun updateFromPos(pos: Offset) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val delta = pos - center
                        val dist = hypot(delta.x, delta.y)
                        val clamped = if (dist > maxTravel) {
                            Offset(delta.x * (maxTravel / dist), delta.y * (maxTravel / dist))
                        } else {
                            delta
                        }
                        knobOffset = clamped
                        onMove(
                            (clamped.x / maxTravel).coerceIn(-1f, 1f),
                            (clamped.y / maxTravel).coerceIn(-1f, 1f),
                        )
                    }

                    updateFromPos(down.position)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val active = event.changes.firstOrNull { it.id == down.id }
                        if (active == null || !active.pressed) break
                        active.consume()
                        updateFromPos(active.position)
                    } while (true)

                    isPressed = false
                    knobOffset = Offset.Zero
                    onMove(0f, 0f)
                }
            }
            .testTag(testTag),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val knobPos = center + knobOffset
            drawCircle(
                color = palette.canvasGrid,
                radius = size.minDimension * 0.34f,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = if (isPressed) 0.45f else 0.2f), Color.Transparent),
                    center = knobPos,
                    radius = 28.dp.toPx(),
                ),
                radius = 28.dp.toPx(),
                center = knobPos,
            )
            drawCircle(
                color = if (isPressed) accent else palette.keyNormal,
                radius = size.minDimension * 0.24f,
                center = knobPos,
            )
            drawCircle(
                color = accent,
                radius = size.minDimension * 0.24f,
                center = knobPos,
                style = Stroke(width = 1.5.dp.toPx()),
            )
        }
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = palette.keySubText,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 5.dp),
        )
    }
}

@Composable
private fun GamepadMomentaryButton(
    label: String,
    bit: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    testTag: String,
    onStateChange: (Int, Boolean) -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (pressed) accent.copy(alpha = 0.28f) else palette.keySpecial)
            .border(1.dp, if (pressed) accent else palette.border.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .pointerInput(bit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    onStateChange(bit, true)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val active = event.changes.firstOrNull { it.id == down.id }
                        if (active == null || !active.pressed) break
                        active.consume()
                    } while (true)
                    pressed = false
                    onStateChange(bit, false)
                }
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (pressed) accent else palette.keyText,
        )
    }
}

@Composable
private fun GamepadFaceCircle(
    label: String,
    bit: Int,
    accent: Color,
    testTag: String,
    onStateChange: (Int, Boolean) -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (pressed) accent else accent.copy(alpha = 0.16f))
            .border(1.2.dp, accent, CircleShape)
            .pointerInput(bit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    onStateChange(bit, true)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val active = event.changes.firstOrNull { it.id == down.id }
                        if (active == null || !active.pressed) break
                        active.consume()
                    } while (true)
                    pressed = false
                    onStateChange(bit, false)
                }
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (pressed) Color(0xFF04131D) else palette.keyText,
        )
    }
}

@Composable
private fun GamepadHatToggle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    testTag: String,
    onPressChange: (Boolean) -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (pressed) palette.accent.copy(alpha = 0.28f) else palette.keyNormal)
            .border(1.dp, if (pressed) palette.accent else palette.border.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .pointerInput(testTag) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    onPressChange(true)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val active = event.changes.firstOrNull { it.id == down.id }
                        if (active == null || !active.pressed) break
                        active.consume()
                    } while (true)
                    pressed = false
                    onPressChange(false)
                }
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (pressed) palette.accent else palette.keyText,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
fun RemoteKeyboardPanel(
    router: RemoteInputRouter,
    settings: KeyboardSettings,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val haptics = rememberKeyboardHapticController()
    var stickyMods by remember { mutableIntStateOf(0) }
    var textDraft by remember { mutableStateOf("") }

    fun toggleMod(modBit: Int) {
        haptics.perform(KeyHapticCategory.ACTIONS, settings)
        stickyMods = if ((stickyMods and modBit) != 0) stickyMods and modBit.inv() else stickyMods or modBit
    }

    fun sendKey(usageId: Int, label: String, localFallback: String? = null) {
        haptics.perform(KeyHapticCategory.LETTERS, settings)
        router.tapHidKey(usageId, stickyMods, label, localFallback)
        stickyMods = 0
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("remote_keyboard_panel"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Quick-Type & Send bar for Laptop or Smart TV text boxes
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.canvasBg)
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (textDraft.isEmpty()) {
                    Text(
                        text = "Type text to send to Laptop / TV…",
                        fontFamily = DisplayFontFamily,
                        fontSize = 12.sp,
                        color = palette.keySubText,
                    )
                }
                BasicTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    textStyle = TextStyle(
                        fontFamily = DisplayFontFamily,
                        fontSize = 13.sp,
                        color = palette.keyText,
                    ),
                    cursorBrush = SolidColor(palette.accent),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("remote_kb_draft_input"),
                )
            }
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.accent)
                    .clickable {
                        if (textDraft.isNotEmpty()) {
                            haptics.perform(KeyHapticCategory.ACTIONS, settings)
                            router.sendTextString(textDraft)
                            textDraft = ""
                        }
                    }
                    .padding(horizontal = 14.dp)
                    .testTag("remote_kb_send_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send text",
                    tint = Color(0xFF04131D),
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Send",
                    fontFamily = DisplayFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF04131D),
                )
            }
        }

        // Sticky Modifier Strip: Ctrl, Shift, Alt, Win/Cmd, Esc, Tab
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            KeyboardChipKey("Ctrl", (stickyMods and HidReportEncoder.MOD_LEFT_CTRL) != 0, "remote_kb_ctrl") {
                toggleMod(HidReportEncoder.MOD_LEFT_CTRL)
            }
            KeyboardChipKey("Shift", (stickyMods and HidReportEncoder.MOD_LEFT_SHIFT) != 0, "remote_kb_shift") {
                toggleMod(HidReportEncoder.MOD_LEFT_SHIFT)
            }
            KeyboardChipKey("Alt", (stickyMods and HidReportEncoder.MOD_LEFT_ALT) != 0, "remote_kb_alt") {
                toggleMod(HidReportEncoder.MOD_LEFT_ALT)
            }
            KeyboardChipKey("Win/Cmd", (stickyMods and HidReportEncoder.MOD_LEFT_META) != 0, "remote_kb_meta") {
                toggleMod(HidReportEncoder.MOD_LEFT_META)
            }
            KeyboardChipKey("Esc", false, "remote_kb_esc") {
                sendKey(HidReportEncoder.KEY_ESC, "Esc")
            }
            KeyboardChipKey("Tab", false, "remote_kb_tab") {
                sendKey(HidReportEncoder.KEY_TAB, "Tab", "\t")
            }
        }

        // Function & Navigation Keys F1..F12 + Home/End/PgUp/PgDn/Del
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            for (f in 1..12) {
                KeyboardChipKey("F$f", false, "remote_kb_f$f") {
                    sendKey(HidReportEncoder.KEY_F1 + (f - 1), "F$f")
                }
            }
            KeyboardChipKey("Home", false, "remote_kb_home") { sendKey(0x4A, "Home") }
            KeyboardChipKey("End", false, "remote_kb_end") { sendKey(0x4D, "End") }
            KeyboardChipKey("PgUp", false, "remote_kb_pgup") { sendKey(0x4B, "PgUp") }
            KeyboardChipKey("PgDn", false, "remote_kb_pgdn") { sendKey(0x4E, "PgDn") }
            KeyboardChipKey("Del", false, "remote_kb_del") { sendKey(0x4C, "Del") }
        }

        // Bottom Utility Row: Arrows + Space + Backspace + Enter
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KeyboardIconBtn(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Left", Modifier.weight(0.8f), "remote_kb_left") {
                sendKey(HidReportEncoder.KEY_LEFT, "Left")
            }
            KeyboardIconBtn(Icons.Filled.KeyboardArrowUp, "Up", Modifier.weight(0.8f), "remote_kb_up") {
                sendKey(HidReportEncoder.KEY_UP, "Up")
            }
            KeyboardIconBtn(Icons.Filled.KeyboardArrowDown, "Down", Modifier.weight(0.8f), "remote_kb_down") {
                sendKey(HidReportEncoder.KEY_DOWN, "Down")
            }
            KeyboardIconBtn(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Right", Modifier.weight(0.8f), "remote_kb_right") {
                sendKey(HidReportEncoder.KEY_RIGHT, "Right")
            }
            Box(
                modifier = Modifier
                    .weight(1.4f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.keyNormal)
                    .border(1.dp, palette.border.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                    .clickable { sendKey(HidReportEncoder.KEY_SPACE, "Space", " ") }
                    .testTag("remote_kb_space"),
                contentAlignment = Alignment.Center,
            ) {
                Text("Space", fontFamily = DisplayFontFamily, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = palette.keyText)
            }
            KeyboardIconBtn(Icons.AutoMirrored.Filled.Backspace, "Backspace", Modifier.weight(0.9f), "remote_kb_bksp") {
                sendKey(HidReportEncoder.KEY_BACKSPACE, "Backspace")
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.accent)
                    .clickable { sendKey(HidReportEncoder.KEY_ENTER, "Enter", "\n") }
                    .testTag("remote_kb_enter"),
                contentAlignment = Alignment.Center,
            ) {
                Text("Enter", fontFamily = DisplayFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF04131D))
            }
        }
    }
}

@Composable
private fun KeyboardChipKey(
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) palette.accent.copy(alpha = 0.24f) else palette.keySpecial)
            .border(1.dp, if (active) palette.accent else palette.border.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) palette.accent else palette.keyText,
        )
    }
}

@Composable
private fun KeyboardIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.keySpecial)
            .border(1.dp, palette.border.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = palette.keyText,
            modifier = Modifier.size(18.dp),
        )
    }
}
