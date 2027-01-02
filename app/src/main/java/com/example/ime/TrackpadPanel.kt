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
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.HighlightAlt
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.TextFields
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
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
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
                    label = stringResource(R.string.trackpad_select_word),
                    icon = Icons.Filled.TextFields,
                    onClick = {
                        haptics.perform(KeyHapticCategory.TRACKPAD_CLICK, settings)
                        controller.selectWordAtCursor()
                    },
                    testTag = "trackpad_chip_select_word",
                )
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
                        onSensitivityChange = { value ->
                            scope.launch { settingsRepo.setTrackpadSensitivity(value) }
                        },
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
                            surfaceHeightDp = if (isFullConsole) 260 else 166,
                            onSensitivityChange = { value ->
                                scope.launch { settingsRepo.setTrackpadSensitivity(value) }
                            },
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
    onSensitivityChange: (Float) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val density = LocalDensity.current
    val haptics = rememberKeyboardHapticController()
    val latestSettings by rememberUpdatedState(settings)
    val latestProfile by rememberUpdatedState(activeProfile)
    val scope = rememberCoroutineScope()

    val isLocalIme = activeProfile.transport == RemoteTransportType.LOCAL_IME
    var stepUnit by remember { mutableStateOf(CursorStepUnit.CHAR) }
    val latestStepUnit by rememberUpdatedState(stepUnit)
    var selectMode by remember { mutableStateOf(false) }
    var showContextMenu by remember { mutableStateOf(false) }
    var padSize by remember { mutableStateOf(IntSize(400, 200)) }
    var pointerPos by remember { mutableStateOf(Offset(200f, 100f)) }
    var pointerInitialized by remember { mutableStateOf(false) }
    var activeAxisLock by remember { mutableStateOf(PrecisionAxisLock.NONE) }
    var selectionBadge by remember { mutableStateOf<String?>(null) }
    val readyHint = stringResource(R.string.trackpad_ready_hint)
    val selectHint = stringResource(R.string.trackpad_select_hint)
    val axisHLabel = stringResource(R.string.trackpad_axis_h)
    val axisVLabel = stringResource(R.string.trackpad_axis_v)
    var activeGestureLabel by remember { mutableStateOf(readyHint) }
    var isTouching by remember { mutableStateOf(false) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    val clickRipple = remember { Animatable(0f) }
    val trailPoints = remember { mutableStateListOf<Offset>() }

    var totalDx by remember { mutableIntStateOf(0) }
    var totalDy by remember { mutableIntStateOf(0) }
    var accX by remember { mutableFloatStateOf(0f) }
    var accY by remember { mutableFloatStateOf(0f) }

    val baseStepDpX = when (stepUnit) {
        CursorStepUnit.CHAR -> 11.dp
        CursorStepUnit.WORD -> 26.dp
        CursorStepUnit.LINE -> 42.dp
    }
    val stepX = with(density) { (baseStepDpX / settings.trackpadSensitivity).toPx().coerceAtLeast(8f) }
    val stepY = with(density) { (22.dp / settings.trackpadSensitivity).toPx().coerceAtLeast(16f) }

    fun refreshSelectionBadge() {
        if (!isLocalIme) {
            selectionBadge = null
            return
        }
        val range = controller.getSelectionRange()
        selectionBadge = if (range != null) {
            PrecisionTrackpadMath.selectionCountLabel(range.first, range.second)
        } else {
            null
        }
    }

    fun triggerClickRipple() {
        scope.launch {
            clickRipple.snapTo(1f)
            clickRipple.animateTo(0f, tween(340))
        }
    }

    fun doLeftClick() {
        showContextMenu = false
        haptics.perform(KeyHapticCategory.TRACKPAD_CLICK, latestSettings)
        activeGestureLabel = if (isLocalIme) "CURSOR SET" else "LEFT CLICK"
        triggerClickRipple()
        router.clickMouseButton(HidReportEncoder.MOUSE_LEFT)
        refreshSelectionBadge()
    }

    fun doRightClick() {
        haptics.perform(KeyHapticCategory.LONG_PRESS, latestSettings)
        triggerClickRipple()
        if (latestProfile.transport != RemoteTransportType.LOCAL_IME) {
            activeGestureLabel = "HID RIGHT CLICK"
            router.clickMouseButton(HidReportEncoder.MOUSE_RIGHT)
        } else {
            activeGestureLabel = "QUICK MENU"
            showContextMenu = !showContextMenu
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Local IME Precision Controls: Step Granularity (Char / Word / Line) + Speed (Fine / Med / Fast)
        if (isLocalIme) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val unitItems = listOf(
                    CursorStepUnit.CHAR to stringResource(R.string.trackpad_unit_char),
                    CursorStepUnit.WORD to stringResource(R.string.trackpad_unit_word),
                    CursorStepUnit.LINE to stringResource(R.string.trackpad_unit_line),
                )
                unitItems.forEach { (unit, label) ->
                    val selected = stepUnit == unit
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) palette.accent.copy(alpha = 0.22f) else palette.keySpecial)
                            .border(
                                1.dp,
                                if (selected) palette.accent else palette.border.copy(alpha = 0.5f),
                                RoundedCornerShape(10.dp),
                            )
                            .clickable {
                                haptics.perform(KeyHapticCategory.TRACKPAD_TICK, latestSettings)
                                stepUnit = unit
                                activeGestureLabel = "${unit.label.uppercase()} STEP READY"
                            }
                            .padding(horizontal = 10.dp)
                            .testTag("trackpad_unit_${unit.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) palette.accent else palette.keyText,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .size(width = 1.dp, height = 22.dp)
                        .background(palette.border.copy(alpha = 0.6f)),
                )

                val speeds = listOf(
                    0.55f to stringResource(R.string.trackpad_speed_fine),
                    1.0f to stringResource(R.string.trackpad_speed_normal),
                    1.6f to stringResource(R.string.trackpad_speed_fast),
                )
                speeds.forEach { (value, label) ->
                    val selected = abs(settings.trackpadSensitivity - value) < 0.22f
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) palette.accentMath.copy(alpha = 0.2f) else palette.toolbarBackground)
                            .border(
                                0.75.dp,
                                if (selected) palette.accentMath else palette.border.copy(alpha = 0.45f),
                                RoundedCornerShape(10.dp),
                            )
                            .clickable {
                                haptics.perform(KeyHapticCategory.TRACKPAD_TICK, latestSettings)
                                onSensitivityChange(value)
                                activeGestureLabel = "SPEED: ${label.uppercase()}"
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("trackpad_speed_${label.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) palette.accentMath else palette.keySubText,
                        )
                    }
                }
            }
        }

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
                .pointerInput(stepX, stepY, selectMode, settings.trackpadSensitivity, activeProfile, stepUnit) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        isTouching = true
                        trailPoints.clear()
                        trailPoints.add(pointerPos)
                        var maxPointers = 1
                        var movedDistance = 0f
                        var scrollAccY = 0f
                        var swipeAccX = 0f
                        var doubleTapDrag = false
                        var lock = PrecisionAxisLock.NONE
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
                        activeAxisLock = PrecisionAxisLock.NONE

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
                                        refreshSelectionBadge()
                                    }
                                }
                            } else {
                                val gain = (if (remoteActive) latestProfile.mouseSensitivity else 1.15f) * latestSettings.trackpadSensitivity
                                val newX = (pointerPos.x + delta.x * gain).coerceIn(10f, (padSize.width - 14f).coerceAtLeast(20f))
                                val newY = (pointerPos.y + delta.y * gain).coerceIn(10f, (padSize.height - 14f).coerceAtLeast(20f))
                                pointerPos = Offset(newX, newY)
                                trailPoints.add(pointerPos)
                                if (trailPoints.size > 14) trailPoints.removeAt(0)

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
                                    val res = PrecisionTrackpadMath.accumulateSteps(
                                        rawDeltaX = delta.x,
                                        rawDeltaY = delta.y,
                                        prevAccX = accX,
                                        prevAccY = accY,
                                        stepSizeX = stepX,
                                        stepSizeY = stepY,
                                        userSensitivity = latestSettings.trackpadSensitivity,
                                        currentLock = lock,
                                        useAcceleration = true,
                                    )
                                    accX = res.remainderX
                                    accY = res.remainderY
                                    lock = res.axisLock
                                    activeAxisLock = lock

                                    if (res.dxSteps != 0 || res.dySteps != 0) {
                                        totalDx += res.dxSteps
                                        totalDy += res.dySteps
                                        val extending = selectMode || doubleTapDrag
                                        val unit = latestStepUnit
                                        haptics.perform(KeyHapticCategory.TRACKPAD_TICK, latestSettings)
                                        when (unit) {
                                            CursorStepUnit.CHAR -> {
                                                controller.moveCursor(res.dxSteps, res.dySteps, extendSelection = extending)
                                            }
                                            CursorStepUnit.WORD -> {
                                                if (res.dxSteps != 0) {
                                                    controller.moveCursorByWord(res.dxSteps, extendSelection = extending)
                                                }
                                                if (res.dySteps != 0) {
                                                    controller.moveCursor(0, res.dySteps, extendSelection = extending)
                                                }
                                            }
                                            CursorStepUnit.LINE -> {
                                                if (res.dxSteps != 0) {
                                                    controller.moveCursorToLineEdge(toEnd = res.dxSteps > 0, extendSelection = extending)
                                                }
                                                if (res.dySteps != 0) {
                                                    controller.moveCursor(0, res.dySteps, extendSelection = extending)
                                                }
                                            }
                                        }
                                        refreshSelectionBadge()
                                        val lockSuffix = when (lock) {
                                            PrecisionAxisLock.HORIZONTAL -> " · $axisHLabel"
                                            PrecisionAxisLock.VERTICAL -> " · $axisVLabel"
                                            PrecisionAxisLock.NONE -> ""
                                        }
                                        val modeTag = if (extending) "SELECT" else unit.label.uppercase()
                                        activeGestureLabel = "$modeTag Δx=$totalDx Δy=$totalDy$lockSuffix"
                                    }
                                }
                            }
                        } while (true)

                        isTouching = false
                        activeAxisLock = PrecisionAxisLock.NONE
                        trailPoints.clear()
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
                        } else {
                            refreshSelectionBadge()
                        }
                    }
                }
                .testTag("trackpad_surface"),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dotSpacing = 24.dp.toPx()
                val cols = (size.width / dotSpacing).toInt()
                val rows = (size.height / dotSpacing).toInt()
                for (c in 1 until cols) {
                    for (r in 1 until rows) {
                        drawCircle(
                            color = palette.canvasGrid,
                            radius = 1.3.dp.toPx(),
                            center = Offset(c * dotSpacing, r * dotSpacing),
                        )
                    }
                }

                val accent = if (selectMode) palette.accentMath else palette.accent

                // Soft axis-lock precision rail while actively scrubbing
                if (isTouching && isLocalIme) {
                    when (activeAxisLock) {
                        PrecisionAxisLock.HORIZONTAL -> drawLine(
                            color = accent.copy(alpha = 0.28f),
                            start = Offset(10.dp.toPx(), pointerPos.y),
                            end = Offset(size.width - 10.dp.toPx(), pointerPos.y),
                            strokeWidth = 1.4.dp.toPx(),
                        )
                        PrecisionAxisLock.VERTICAL -> drawLine(
                            color = accent.copy(alpha = 0.28f),
                            start = Offset(pointerPos.x, 10.dp.toPx()),
                            end = Offset(pointerPos.x, size.height - 10.dp.toPx()),
                            strokeWidth = 1.4.dp.toPx(),
                        )
                        PrecisionAxisLock.NONE -> Unit
                    }
                }

                // Fading swipe trail for tactile precision feedback
                if (trailPoints.size >= 2) {
                    for (i in 1 until trailPoints.size) {
                        val alpha = (i.toFloat() / trailPoints.size) * 0.55f
                        drawLine(
                            color = accent.copy(alpha = alpha),
                            start = trailPoints[i - 1],
                            end = trailPoints[i],
                            strokeWidth = (1.5f + (i.toFloat() / trailPoints.size) * 2.5f).dp.toPx(),
                        )
                    }
                }

                if (settings.showMousePointer) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = if (isTouching) 0.45f else 0.2f),
                                Color.Transparent,
                            ),
                            center = pointerPos,
                            radius = 34.dp.toPx(),
                        ),
                        radius = 34.dp.toPx(),
                        center = pointerPos,
                    )
                    if (isTouching) {
                        drawCircle(
                            color = accent.copy(alpha = 0.45f),
                            radius = 12.dp.toPx(),
                            center = pointerPos,
                            style = Stroke(width = 1.2.dp.toPx()),
                        )
                    }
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

            // Bottom status pill (shows live selection count when text is highlighted)
            val statusText = when {
                !isLocalIme && !isTouching -> telemetryHint
                selectionBadge != null -> "$selectionBadge · $activeGestureLabel"
                else -> activeGestureLabel
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.toolbarBackground.copy(alpha = 0.9f))
                    .border(
                        0.75.dp,
                        if (selectMode || selectionBadge != null) palette.accentMath.copy(alpha = 0.65f)
                        else palette.border.copy(alpha = 0.6f),
                        RoundedCornerShape(10.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("trackpad_status_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (selectMode || selectionBadge != null) Icons.Filled.HighlightAlt else Icons.Filled.Mouse,
                    contentDescription = null,
                    tint = if (selectMode || selectionBadge != null) palette.accentMath else palette.accent,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = statusText,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = if (selectMode || selectionBadge != null) palette.accentMath else palette.keySubText,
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
                    ContextMenuRow("Select Word") {
                        controller.selectWordAtCursor()
                        refreshSelectionBadge()
                        showContextMenu = false
                    }
                    ContextMenuRow("Paste") {
                        controller.performContextAction(EditContextAction.PASTE)
                        refreshSelectionBadge()
                        showContextMenu = false
                    }
                    ContextMenuRow("Copy") {
                        controller.performContextAction(EditContextAction.COPY)
                        showContextMenu = false
                    }
                    ContextMenuRow("Select All") {
                        controller.performContextAction(EditContextAction.SELECT_ALL)
                        refreshSelectionBadge()
                        showContextMenu = false
                    }
                    ContextMenuRow("Undo") {
                        controller.performContextAction(EditContextAction.UNDO)
                        refreshSelectionBadge()
                        showContextMenu = false
                    }
                }
            }
        }

        // Bottom Controls Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (!isLocalIme) {
                MouseClickBarButton(
                    label = "Left Click",
                    icon = Icons.Filled.TouchApp,
                    highlighted = false,
                    modifier = Modifier.weight(1.3f),
                    testTag = "trackpad_click_btn",
                ) { doLeftClick() }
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
                val lineStartCd = stringResource(R.string.trackpad_line_start_cd)
                val lineEndCd = stringResource(R.string.trackpad_line_end_cd)
                val selectWordCd = stringResource(R.string.trackpad_select_word_cd)
                val deleteCd = stringResource(R.string.trackpad_delete_cd)
                MouseIconBarButton(
                    icon = Icons.Filled.FirstPage,
                    contentDescription = lineStartCd,
                    modifier = Modifier.weight(0.65f),
                    testTag = "trackpad_line_start_btn",
                ) {
                    haptics.perform(KeyHapticCategory.TRACKPAD_TICK, latestSettings)
                    controller.moveCursorToLineEdge(toEnd = false, extendSelection = selectMode)
                    activeGestureLabel = if (selectMode) "SELECTED TO START" else "LINE START"
                    refreshSelectionBadge()
                }
                MouseClickBarButton(
                    label = stringResource(if (selectMode) R.string.trackpad_selecting_toggle else R.string.trackpad_select_toggle),
                    icon = Icons.Filled.HighlightAlt,
                    highlighted = selectMode,
                    modifier = Modifier.weight(1.15f),
                    testTag = "trackpad_select_toggle",
                ) {
                    haptics.perform(KeyHapticCategory.TRACKPAD_CLICK, latestSettings)
                    selectMode = !selectMode
                    activeGestureLabel = if (selectMode) selectHint else readyHint
                    refreshSelectionBadge()
                }
                MouseClickBarButton(
                    label = stringResource(R.string.trackpad_select_word),
                    icon = Icons.Filled.TextFields,
                    highlighted = false,
                    modifier = Modifier
                        .weight(0.95f)
                        .semantics { contentDescription = selectWordCd },
                    testTag = "trackpad_select_word_btn",
                ) {
                    haptics.perform(KeyHapticCategory.TRACKPAD_CLICK, latestSettings)
                    controller.selectWordAtCursor()
                    selectMode = true
                    activeGestureLabel = "WORD SELECTED"
                    refreshSelectionBadge()
                }
                MouseIconBarButton(
                    icon = Icons.Filled.LastPage,
                    contentDescription = lineEndCd,
                    modifier = Modifier.weight(0.65f),
                    testTag = "trackpad_line_end_btn",
                ) {
                    haptics.perform(KeyHapticCategory.TRACKPAD_TICK, latestSettings)
                    controller.moveCursorToLineEdge(toEnd = true, extendSelection = selectMode)
                    activeGestureLabel = if (selectMode) "SELECTED TO END" else "LINE END"
                    refreshSelectionBadge()
                }
                MouseIconBarButton(
                    icon = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = deleteCd,
                    modifier = Modifier.weight(0.65f),
                    testTag = "trackpad_backspace_btn",
                ) {
                    haptics.perform(KeyHapticCategory.BACKSPACE, latestSettings)
                    controller.deleteBackward(1)
                    refreshSelectionBadge()
                }
            }
        }
    }
}

@Composable
private fun MouseIconBarButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.keySpecial)
            .border(1.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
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
