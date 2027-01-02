package com.example.ime

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.HighlightAlt
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.KeyboardSettings
import com.example.data.SettingsRepository
import com.example.remote.HidReportEncoder
import com.example.remote.RemoteConnectionState
import com.example.remote.RemoteControllerMode
import com.example.remote.RemoteInputRouter
import com.example.remote.RemoteMacroAction
import com.example.remote.RemoteTargetProfile
import com.example.remote.RemoteTransportType
import com.example.remote.TargetDeviceCategory
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TrackpadPanel(
    controller: InputController,
    settings: KeyboardSettings,
    isFullConsole: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = LocalKeyboardPalette.current
    val haptics = rememberKeyboardHapticController()
    val scope = rememberCoroutineScope()
    val settingsRepo = remember(context) { SettingsRepository(context) }
    val router = remember(context) { RemoteInputRouter.getInstance(context) }

    DisposableEffect(controller) {
        router.attachLocalController(controller)
        onDispose { }
    }

    val activeProfile by router.activeProfile.collectAsState()
    val connectionState by router.connectionState.collectAsState()
    val telemetryEvent by router.telemetryEvent.collectAsState()

    var activeRemoteMode by remember(settings.preferredRemoteMode) {
        mutableStateOf(settings.preferredRemoteMode)
    }
    var showHostSheet by remember { mutableStateOf(false) }

    // Restore persisted active profile when settings load
    LaunchedEffect(settings.activeRemoteProfileId, settings.remoteProfiles) {
        val targetId = settings.activeRemoteProfileId
        if (router.activeProfile.value.id != targetId) {
            val found = if (targetId == RemoteTargetProfile.LOCAL_PROFILE_ID) {
                RemoteTargetProfile.LOCAL_PROFILE
            } else {
                settings.remoteProfiles.firstOrNull { it.id == targetId }
            }
            if (found != null) {
                router.activateProfile(found)
            }
        }
    }

    val isRemote = activeProfile.transport != RemoteTransportType.LOCAL_IME
    val connectionColor = when (connectionState) {
        RemoteConnectionState.LocalOnly -> palette.keySubText
        is RemoteConnectionState.Connected -> palette.accentVoice
        is RemoteConnectionState.Error, is RemoteConnectionState.WaitingForPermission -> palette.accentMath
        else -> palette.accent
    }
    val connectionShortText = when (connectionState) {
        RemoteConnectionState.LocalOnly -> "Local"
        is RemoteConnectionState.Connected -> activeProfile.transport.label
        is RemoteConnectionState.AdvertisingBluetooth -> "BT Pairing"
        is RemoteConnectionState.DiscoveringLan -> "Scanning"
        is RemoteConnectionState.Connecting -> "Linking…"
        is RemoteConnectionState.WaitingForPermission -> "Perm Req"
        is RemoteConnectionState.Error -> "Offline"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // 1. Top Host Target Bar + Quick Macros / Local Edit Actions + Full Console Launch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Host selector pill
            val hostIcon = when {
                !isRemote -> Icons.Filled.PhoneAndroid
                activeProfile.category == TargetDeviceCategory.SMART_TV -> Icons.Filled.Tv
                else -> Icons.Filled.Laptop
            }
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isRemote) connectionColor.copy(alpha = 0.16f) else palette.keySpecial)
                    .border(
                        1.dp,
                        if (isRemote) connectionColor else palette.border.copy(alpha = 0.65f),
                        RoundedCornerShape(12.dp),
                    )
                    .clickable { showHostSheet = !showHostSheet }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("trackpad_host_selector"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(connectionColor),
                )
                Icon(
                    imageVector = hostIcon,
                    contentDescription = "Target host",
                    tint = if (isRemote) connectionColor else palette.accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "${activeProfile.name} · $connectionShortText",
                    fontFamily = DisplayFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.keyText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isRemote) {
                    Icon(
                        imageVector = if (activeProfile.transport == RemoteTransportType.BLUETOOTH_HID) {
                            Icons.Filled.Bluetooth
                        } else {
                            Icons.Filled.Wifi
                        },
                        contentDescription = activeProfile.transport.label,
                        tint = connectionColor,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            if (isRemote) {
                RemoteMacroAction.forCategory(activeProfile.category).forEach { macro ->
                    PadActionChip(
                        label = macro.label,
                        icon = if (activeProfile.category == TargetDeviceCategory.SMART_TV) Icons.Filled.Tv else Icons.Filled.Laptop,
                        onClick = {
                            haptics.perform(KeyHapticCategory.ACTIONS, settings)
                            router.executeMacro(macro)
                        },
                        testTag = "trackpad_macro_${macro.id}",
                    )
                }
            } else {
                PadActionChip(
                    label = "All",
                    icon = Icons.Filled.SelectAll,
                    onClick = { controller.performContextAction(EditContextAction.SELECT_ALL) },
                    testTag = "trackpad_select_all",
                )
                PadActionChip(
                    label = "Cut",
                    icon = Icons.Filled.ContentCut,
                    onClick = { controller.performContextAction(EditContextAction.CUT) },
                )
                PadActionChip(
                    label = "Copy",
                    icon = Icons.Filled.ContentCopy,
                    onClick = { controller.performContextAction(EditContextAction.COPY) },
                )
                PadActionChip(
                    label = "Paste",
                    icon = Icons.Filled.ContentPaste,
                    onClick = { controller.performContextAction(EditContextAction.PASTE) },
                )
                PadActionChip(
                    label = "Undo",
                    icon = Icons.AutoMirrored.Filled.Undo,
                    onClick = { controller.performContextAction(EditContextAction.UNDO) },
                )
                PadActionChip(
                    label = "Redo",
                    icon = Icons.AutoMirrored.Filled.Redo,
                    onClick = { controller.performContextAction(EditContextAction.REDO) },
                )
            }

            if (!isFullConsole) {
                PadActionChip(
                    label = "Console",
                    icon = Icons.Filled.OpenInFull,
                    onClick = {
                        haptics.perform(KeyHapticCategory.ACTIONS, settings)
                        RemoteConsoleActivity.start(context)
                    },
                    testTag = "trackpad_open_full_console",
                )
            }
        }

        // Expandable in-surface Host & Profile Manager
        AnimatedVisibility(visible = showHostSheet) {
            RemoteHostManagerPanel(
                router = router,
                settings = settings,
                onSelectProfile = { profile ->
                    router.activateProfile(profile)
                    scope.launch {
                        settingsRepo.setActiveRemoteProfileId(profile.id)
                        if (profile.id != RemoteTargetProfile.LOCAL_PROFILE_ID) {
                            activeRemoteMode = profile.defaultMode
                            settingsRepo.setPreferredRemoteMode(profile.defaultMode)
                        }
                    }
                },
                onSaveProfile = { profile ->
                    scope.launch { settingsRepo.upsertRemoteProfile(profile) }
                },
                onDeleteProfile = { profileId ->
                    router.disconnectRemote()
                    scope.launch { settingsRepo.deleteRemoteProfile(profileId) }
                },
                onToggleGamepadOptions = { swapAB, invertY ->
                    scope.launch { settingsRepo.setRemoteGamepadOptions(swapAB, invertY) }
                },
                onOpenFullConsole = { RemoteConsoleActivity.start(context) },
                onDismiss = { showHostSheet = false },
            )
        }

        // 2. Unified 5-Mode Switcher: Mouse | Numpad | D-Pad | Joypad | Keyboard
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            RemoteControllerMode.entries.forEach { mode ->
                val selected = activeRemoteMode == mode
                val modeIcon = when (mode) {
                    RemoteControllerMode.MOUSE -> Icons.Filled.Mouse
                    RemoteControllerMode.NUMPAD -> Icons.Filled.Dialpad
                    RemoteControllerMode.DPAD -> Icons.Filled.Gamepad
                    RemoteControllerMode.JOYPAD -> Icons.Filled.SportsEsports
                    RemoteControllerMode.KEYBOARD -> Icons.Filled.Keyboard
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) palette.accent else palette.keySpecial)
                        .border(
                            1.dp,
                            if (selected) palette.accent else palette.border.copy(alpha = 0.55f),
                            RoundedCornerShape(12.dp),
                        )
                        .clickable {
                            haptics.perform(KeyHapticCategory.ACTIONS, settings)
                            activeRemoteMode = mode
                            scope.launch { settingsRepo.setPreferredRemoteMode(mode) }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("trackpad_mode_${mode.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = modeIcon,
                        contentDescription = mode.label,
                        tint = if (selected) Color(0xFF04131D) else palette.keyText,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = mode.label,
                        fontFamily = DisplayFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) Color(0xFF04131D) else palette.keyText,
                    )
                }
            }
        }

        // 3. Adaptive Single-Pane (Phone) or Split-Pane (Tablet >= 600dp / Full Console) Surface
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val useTabletSplit = maxWidth >= 600.dp

            if (useTabletSplit && activeRemoteMode != RemoteControllerMode.JOYPAD && activeRemoteMode != RemoteControllerMode.KEYBOARD) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    MouseTrackpadSurface(
                        controller = controller,
                        router = router,
                        settings = settings,
                        activeProfile = activeProfile,
                        telemetryHint = telemetryEvent,
                        surfaceHeightDp = if (isFullConsole) 280 else 210,
                        modifier = Modifier.weight(1.1f),
                    )
                    Box(modifier = Modifier.weight(0.95f)) {
                        if (activeRemoteMode == RemoteControllerMode.DPAD) {
                            RemoteDpadPanel(router = router, settings = settings)
                        } else {
                            RemoteNumpadPanel(router = router, settings = settings)
                        }
                    }
                }
            } else {
                AnimatedContent(
                    targetState = activeRemoteMode,
                    label = "trackpadControllerMode",
                ) { mode ->
                    when (mode) {
                        RemoteControllerMode.MOUSE -> MouseTrackpadSurface(
                            controller = controller,
                            router = router,
                            settings = settings,
                            activeProfile = activeProfile,
                            telemetryHint = telemetryEvent,
                            surfaceHeightDp = if (isFullConsole) 280 else 198,
                        )
                        RemoteControllerMode.NUMPAD -> RemoteNumpadPanel(
                            router = router,
                            settings = settings,
                        )
                        RemoteControllerMode.DPAD -> RemoteDpadPanel(
                            router = router,
                            settings = settings,
                        )
                        RemoteControllerMode.JOYPAD -> RemoteJoypadPanel(
                            router = router,
                            settings = settings,
                            isFullConsole = isFullConsole,
                        )
                        RemoteControllerMode.KEYBOARD -> RemoteKeyboardPanel(
                            router = router,
                            settings = settings,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MouseTrackpadSurface(
    controller: InputController,
    router: RemoteInputRouter,
    settings: KeyboardSettings,
    activeProfile: RemoteTargetProfile,
    telemetryHint: String,
    surfaceHeightDp: Int,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val density = LocalDensity.current
    val haptics = rememberKeyboardHapticController()
    val latestSettings by rememberUpdatedState(settings)
    val latestProfile by rememberUpdatedState(activeProfile)
    val scope = rememberCoroutineScope()

    var selectMode by remember { mutableStateOf(false) }
    var showContextMenu by remember { mutableStateOf(false) }
    var padSize by remember { mutableStateOf(IntSize(400, 200)) }
    var pointerPos by remember { mutableStateOf(Offset(200f, 100f)) }
    var pointerInitialized by remember { mutableStateOf(false) }
    var activeGestureLabel by remember { mutableStateOf("MOUSE READY · 1F MOVE · 2F SCROLL/MENU") }
    var isTouching by remember { mutableStateOf(false) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    val clickRipple = remember { Animatable(0f) }

    var totalDx by remember { mutableIntStateOf(0) }
    var totalDy by remember { mutableIntStateOf(0) }
    var accX by remember { mutableFloatStateOf(0f) }
    var accY by remember { mutableFloatStateOf(0f) }

    val stepX = with(density) { (12.dp / settings.trackpadSensitivity).toPx().coerceAtLeast(8f) }
    val stepY = with(density) { (22.dp / settings.trackpadSensitivity).toPx().coerceAtLeast(16f) }

    fun triggerClickRipple() {
        scope.launch {
            clickRipple.snapTo(1f)
            clickRipple.animateTo(0f, tween(340))
        }
    }

    fun doLeftClick() {
        showContextMenu = false
        haptics.perform(KeyHapticCategory.TRACKPAD_CLICK, latestSettings)
        activeGestureLabel = "LEFT CLICK"
        triggerClickRipple()
        router.clickMouseButton(HidReportEncoder.MOUSE_LEFT)
    }

    fun doRightClick() {
        haptics.perform(KeyHapticCategory.LONG_PRESS, latestSettings)
        triggerClickRipple()
        if (latestProfile.transport != RemoteTransportType.LOCAL_IME) {
            activeGestureLabel = "HID RIGHT CLICK"
            router.clickMouseButton(HidReportEncoder.MOUSE_RIGHT)
        } else {
            activeGestureLabel = "RIGHT CLICK · MENU"
            showContextMenu = !showContextMenu
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(surfaceHeightDp.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(palette.canvasBg)
                .border(
                    width = if (selectMode || isTouching) 1.5.dp else 1.dp,
                    color = when {
                        selectMode -> palette.accentMath
                        isTouching -> palette.accent
                        else -> palette.border
                    },
                    shape = RoundedCornerShape(18.dp),
                )
                .onSizeChanged { size ->
                    padSize = size
                    if (!pointerInitialized && size.width > 0 && size.height > 0) {
                        pointerPos = Offset(size.width / 2f, size.height / 2f)
                        pointerInitialized = true
                    }
                }
                .pointerInput(stepX, stepY, selectMode, settings.trackpadSensitivity, activeProfile) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        isTouching = true
                        var maxPointers = 1
                        var movedDistance = 0f
                        var scrollAccY = 0f
                        var swipeAccX = 0f
                        var doubleTapDrag = false
                        val now = System.currentTimeMillis()
                        if (now - lastTapTimeMs < 320L) {
                            doubleTapDrag = true
                            activeGestureLabel = if (latestProfile.transport != RemoteTransportType.LOCAL_IME) {
                                "DRAG HOLDING LEFT"
                            } else {
                                "DOUBLE-TAP DRAG SELECT"
                            }
                            if (latestProfile.transport != RemoteTransportType.LOCAL_IME) {
                                router.setMouseButtonHeld(HidReportEncoder.MOUSE_LEFT, true)
                            }
                        }

                        var prevCentroid = firstDown.position
                        var prevPointerCount = 1
                        accX = 0f
                        accY = 0f
                        totalDx = 0
                        totalDy = 0

                        do {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            val count = pressed.size
                            if (count > maxPointers) maxPointers = count

                            val centroid = Offset(
                                x = pressed.map { it.position.x }.average().toFloat(),
                                y = pressed.map { it.position.y }.average().toFloat(),
                            )

                            if (count != prevPointerCount) {
                                prevCentroid = centroid
                                prevPointerCount = count
                                continue
                            }

                            val delta = centroid - prevCentroid
                            prevCentroid = centroid
                            movedDistance += abs(delta.x) + abs(delta.y)
                            pressed.forEach { it.consume() }

                            val remoteActive = latestProfile.transport != RemoteTransportType.LOCAL_IME
                            if (count >= 2) {
                                scrollAccY += delta.y
                                swipeAccX += delta.x
                                if (remoteActive) {
                                    val wheelSteps = (scrollAccY / 26f).toInt()
                                    if (wheelSteps != 0) {
                                        scrollAccY -= wheelSteps * 26f
                                        activeGestureLabel = if (wheelSteps > 0) "HID SCROLL ↓" else "HID SCROLL ↑"
                                        haptics.perform(KeyHapticCategory.TRACKPAD_TICK, latestSettings)
                                        router.sendMouseScroll(-wheelSteps)
                                    }
                                } else {
                                    val scrollSteps = (scrollAccY / (stepY * 1.1f)).toInt()
                                    if (scrollSteps != 0) {
                                        scrollAccY -= scrollSteps * (stepY * 1.1f)
                                        val dir = if (scrollSteps > 0) "↓" else "↑"
                                        activeGestureLabel = "2F SCROLL $dir"
                                        haptics.perform(KeyHapticCategory.TRACKPAD_TICK, latestSettings)
                                        controller.moveCursor(0, scrollSteps, extendSelection = false)
                                    }

                                    if (abs(swipeAccX) > 110f) {
                                        if (swipeAccX < 0) {
                                            activeGestureLabel = "2F SWIPE ← UNDO"
                                            controller.performContextAction(EditContextAction.UNDO)
                                        } else {
                                            activeGestureLabel = "2F SWIPE → REDO"
                                            controller.performContextAction(EditContextAction.REDO)
                                        }
                                        haptics.perform(KeyHapticCategory.LONG_PRESS, latestSettings)
                                        swipeAccX = 0f
                                    }
                                }
                            } else {
                                val gain = (if (remoteActive) latestProfile.mouseSensitivity else 1.15f) * latestSettings.trackpadSensitivity
                                val newX = (pointerPos.x + delta.x * gain).coerceIn(10f, (padSize.width - 14f).coerceAtLeast(20f))
                                val newY = (pointerPos.y + delta.y * gain).coerceIn(10f, (padSize.height - 14f).coerceAtLeast(20f))
                                pointerPos = Offset(newX, newY)

                                if (remoteActive) {
                                    val rawDx = (delta.x * gain).roundToInt()
                                    val rawDy = (delta.y * gain).roundToInt()
                                    if (rawDx != 0 || rawDy != 0) {
                                        totalDx += rawDx
                                        totalDy += rawDy
                                        activeGestureLabel = "HID MOUSE Δx=$rawDx Δy=$rawDy"
                                        router.sendMouseDelta(rawDx, rawDy)
                                    }
                                } else {
                                    accX += delta.x
                                    accY += delta.y
                                    val dx = (accX / stepX).toInt()
                                    val dy = (accY / stepY).toInt()
                                    if (dx != 0 || dy != 0) {
                                        accX -= dx * stepX
                                        accY -= dy * stepY
                                        totalDx += dx
                                        totalDy += dy
                                        val extending = selectMode || doubleTapDrag
                                        activeGestureLabel = if (extending) "SELECTING  Δx=$totalDx Δy=$totalDy" else "POINTER  Δx=$totalDx Δy=$totalDy"
                                        haptics.perform(KeyHapticCategory.TRACKPAD_TICK, latestSettings)
                                        controller.moveCursor(dx, dy, extendSelection = extending)
                                    }
                                }
                            }
                        } while (true)

                        isTouching = false
                        if (doubleTapDrag && latestProfile.transport != RemoteTransportType.LOCAL_IME) {
                            router.setMouseButtonHeld(HidReportEncoder.MOUSE_LEFT, false)
                        }
                        if (movedDistance < 18f) {
                            if (maxPointers >= 2) {
                                doRightClick()
                            } else {
                                lastTapTimeMs = System.currentTimeMillis()
                                doLeftClick()
                            }
                        }
                    }
                }
                .testTag("trackpad_surface"),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dotSpacing = 26.dp.toPx()
                val cols = (size.width / dotSpacing).toInt()
                val rows = (size.height / dotSpacing).toInt()
                for (c in 1 until cols) {
                    for (r in 1 until rows) {
                        drawCircle(
                            color = palette.canvasGrid,
                            radius = 1.4.dp.toPx(),
                            center = Offset(c * dotSpacing, r * dotSpacing),
                        )
                    }
                }

                if (settings.showMousePointer) {
                    val accent = if (selectMode) palette.accentMath else palette.accent
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = if (isTouching) 0.45f else 0.2f),
                                Color.Transparent,
                            ),
                            center = pointerPos,
                            radius = 36.dp.toPx(),
                        ),
                        radius = 36.dp.toPx(),
                        center = pointerPos,
                    )
                    if (clickRipple.value > 0f) {
                        val r = (1f - clickRipple.value) * 32.dp.toPx() + 6.dp.toPx()
                        drawCircle(
                            color = accent.copy(alpha = clickRipple.value * 0.85f),
                            radius = r,
                            center = pointerPos,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                    val arrow = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(0f, 22.dp.toPx())
                        lineTo(5.6.dp.toPx(), 17.dp.toPx())
                        lineTo(10.dp.toPx(), 25.dp.toPx())
                        lineTo(13.2.dp.toPx(), 23.4.dp.toPx())
                        lineTo(8.8.dp.toPx(), 15.5.dp.toPx())
                        lineTo(15.5.dp.toPx(), 15.5.dp.toPx())
                        close()
                    }
                    translate(left = pointerPos.x, top = pointerPos.y) {
                        drawPath(arrow, color = Color.White)
                        drawPath(
                            arrow,
                            color = if (selectMode) palette.accentMath else Color(0xFF0B1120),
                            style = Stroke(width = 1.6.dp.toPx()),
                        )
                    }
                }
            }

            // Bottom status pill
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.toolbarBackground.copy(alpha = 0.88f))
                    .border(0.75.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Filled.Mouse,
                    contentDescription = null,
                    tint = if (selectMode) palette.accentMath else palette.accent,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = if (activeProfile.transport != RemoteTransportType.LOCAL_IME && !isTouching) {
                        telemetryHint
                    } else {
                        activeGestureLabel
                    },
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = if (selectMode) palette.accentMath else palette.keySubText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = showContextMenu,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.toolbarBackground)
                        .border(1.dp, palette.accent.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ContextMenuRow("Paste") {
                        controller.performContextAction(EditContextAction.PASTE)
                        showContextMenu = false
                    }
                    ContextMenuRow("Copy") {
                        controller.performContextAction(EditContextAction.COPY)
                        showContextMenu = false
                    }
                    ContextMenuRow("Select All") {
                        controller.performContextAction(EditContextAction.SELECT_ALL)
                        showContextMenu = false
                    }
                    ContextMenuRow("Undo") {
                        controller.performContextAction(EditContextAction.UNDO)
                        showContextMenu = false
                    }
                }
            }
        }

        // Bottom Mouse Buttons Bar: Left Click | Middle / Select | Right Click
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MouseClickBarButton(
                label = "Left Click",
                icon = Icons.Filled.TouchApp,
                highlighted = false,
                modifier = Modifier.weight(1.3f),
                testTag = "trackpad_click_btn",
            ) { doLeftClick() }

            if (activeProfile.transport != RemoteTransportType.LOCAL_IME) {
                MouseClickBarButton(
                    label = "Middle",
                    icon = Icons.Filled.Mouse,
                    highlighted = false,
                    modifier = Modifier.weight(0.8f),
                    testTag = "trackpad_middle_click_btn",
                ) {
                    haptics.perform(KeyHapticCategory.TRACKPAD_CLICK, latestSettings)
                    router.clickMouseButton(HidReportEncoder.MOUSE_MIDDLE)
                }
                MouseClickBarButton(
                    label = "Right Click",
                    icon = Icons.Filled.Mouse,
                    highlighted = false,
                    modifier = Modifier.weight(1.1f),
                    testTag = "trackpad_right_click_btn",
                ) { doRightClick() }
            } else {
                MouseClickBarButton(
                    label = if (selectMode) "Selecting" else "Select",
                    icon = Icons.Filled.HighlightAlt,
                    highlighted = selectMode,
                    modifier = Modifier.weight(1f),
                    testTag = "trackpad_select_toggle",
                ) {
                    selectMode = !selectMode
                    activeGestureLabel = if (selectMode) "DRAG TO SELECT TEXT" else "MOUSE READY"
                }
            }
        }
    }
}

@Composable
private fun MouseClickBarButton(
    label: String,
    icon: ImageVector,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlighted) palette.accentMath.copy(alpha = 0.22f) else palette.keySpecial)
            .border(
                1.dp,
                if (highlighted) palette.accentMath else palette.border.copy(alpha = 0.6f),
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlighted) palette.accentMath else palette.keyText,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlighted) palette.accentMath else palette.keyText,
            maxLines = 1,
        )
    }
}

@Composable
private fun ContextMenuRow(label: String, onClick: () -> Unit) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = palette.keyText,
        )
    }
}

@Composable
private fun PadActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    active: Boolean = false,
    testTag: String? = null,
) {
    val palette = LocalKeyboardPalette.current
    val bg = if (active) palette.accentMath.copy(alpha = 0.22f) else palette.keySpecial
    val fg = if (active) palette.accentMath else palette.keyText
    val border = if (active) palette.accentMath else palette.border.copy(alpha = 0.6f)

    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
        )
    }
}
