package com.example.ime

import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.example.data.KeyScribeDatabase
import com.example.expression.ExpressionCategory
import com.example.expression.ExpressionPackRepository
import com.example.ui.ExpressionPacksContent
import kotlinx.coroutines.launch
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ai.HandwritingRecognizer
import com.example.ai.KeyScribeAiRepository
import com.example.data.ClipboardVaultRepository
import com.example.data.HistoryRepository
import com.example.data.HistoryType
import com.example.data.ImeBridgeEvent
import com.example.data.ImeEventBus
import com.example.data.KeyboardLayoutMode
import com.example.data.KeyboardSettings
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlin.math.roundToInt

@Composable
fun KeyScribeKeyboardRoot(
    controller: InputController,
    sessionInfo: InputSessionInfo,
    settings: KeyboardSettings,
    historyRepository: HistoryRepository,
    clipboardVault: ClipboardVaultRepository,
    expressionRepository: ExpressionPackRepository? = null,
    peripheralState: PeripheralState = PeripheralState(),
    inlineSuggestionViews: List<View> = emptyList(),
    requestedMode: KeyboardMode? = null,
    onClearRequestedMode: () -> Unit = {},
    requestedSurfaceMode: KeyboardSurfaceMode? = null,
    onClearRequestedSurfaceMode: () -> Unit = {},
    onUpdateLayoutMode: ((KeyboardLayoutMode) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalKeyboardPalette.current
    val haptics = rememberKeyboardHapticController()
    val effectiveExpressionRepo = remember(expressionRepository, context) {
        expressionRepository ?: KeyScribeDatabase.getInstance(context).let { db ->
            ExpressionPackRepository(context, db.expressionPackDao(), db.recentExpressionDao())
        }
    }
    var showPacksDialog by remember { mutableStateOf(false) }
    val recentQuickReplies by effectiveExpressionRepo.recentAll.collectAsState(initial = emptyList())
    LaunchedEffect(effectiveExpressionRepo) {
        effectiveExpressionRepo.ensureStarterPacksSeeded()
    }
    var activeMode by remember { mutableStateOf(KeyboardMode.QWERTY) }
    var manualSurface by remember { mutableStateOf<KeyboardSurfaceMode?>(null) }
    var isPinnedOpen by remember { mutableStateOf(false) }
    var floatOffsetX by remember { mutableFloatStateOf(0f) }
    var floatOffsetY by remember { mutableFloatStateOf(0f) }
    var toastBanner by remember { mutableStateOf<String?>(null) }

    val aiRepository = remember { KeyScribeAiRepository() }
    val handwritingRecognizer = remember { HandwritingRecognizer() }

    DisposableEffect(handwritingRecognizer) {
        onDispose { handwritingRecognizer.close() }
    }

    LaunchedEffect(requestedMode) {
        if (requestedMode != null) {
            activeMode = requestedMode
            manualSurface = KeyboardSurfaceMode.FULL
            onClearRequestedMode()
        }
    }

    LaunchedEffect(requestedSurfaceMode) {
        if (requestedSurfaceMode != null) {
            manualSurface = requestedSurfaceMode
            onClearRequestedSurfaceMode()
        }
    }

    // Automatically return to QWERTY if entering a password field or if the active mode is hidden
    LaunchedEffect(sessionInfo.isPasswordField, settings.visibleToolbarModes) {
        if (sessionInfo.isPasswordField &&
            activeMode != KeyboardMode.QWERTY &&
            activeMode != KeyboardMode.TRACKPAD
        ) {
            activeMode = KeyboardMode.QWERTY
        }
        if (activeMode != KeyboardMode.QWERTY && activeMode.name !in settings.visibleToolbarModes) {
            activeMode = KeyboardMode.QWERTY
        }
        if (sessionInfo.isPasswordField && manualSurface == KeyboardSurfaceMode.COMPACT_BAR) {
            manualSurface = KeyboardSurfaceMode.FULL
        }
    }

    val shouldAutoCollapse = !isPinnedOpen && (
        (settings.autoCollapseHardware && peripheralState.hasAnyExternalPeripheral) ||
            (settings.autoCollapseUnfocused && !sessionInfo.hasEditableFocus)
        )
    val effectiveSurfaceMode = when {
        manualSurface != null -> manualSurface!!
        shouldAutoCollapse -> KeyboardSurfaceMode.MINI_PILL
        else -> KeyboardSurfaceMode.FULL
    }

    LaunchedEffect(effectiveSurfaceMode) {
        controller.onSurfaceModeChanged(effectiveSurfaceMode)
    }

    val canSaveHistory = !sessionInfo.isPasswordField && !sessionInfo.isIncognitoField && !settings.incognitoMode

    suspend fun handleBridgeEvent(event: ImeBridgeEvent) {
        when (event) {
            is ImeBridgeEvent.ScannedTextReady -> {
                activeMode = KeyboardMode.SCAN
                manualSurface = KeyboardSurfaceMode.FULL
                toastBanner = "Scanned ${event.pageCount} page(s) · ${event.blocks.size} blocks"
                if (canSaveHistory && event.fullText.isNotBlank()) {
                    historyRepository.save(
                        type = HistoryType.SCAN_OCR,
                        title = event.source,
                        content = event.fullText,
                    )
                }
            }
            is ImeBridgeEvent.ScreenCaptureReady -> {
                activeMode = KeyboardMode.SCAN
                manualSurface = KeyboardSurfaceMode.FULL
                toastBanner = if (event.isLikelySecureBlank) {
                    "Screen blocked by FLAG_SECURE"
                } else {
                    "Captured screen · choose OCR, Math AI, or Vault"
                }
            }
            is ImeBridgeEvent.ClipboardItemImported -> {
                activeMode = KeyboardMode.HISTORY
                manualSurface = KeyboardSurfaceMode.FULL
                toastBanner = "Saved ${event.item.title} to offline clipboard"
            }
            is ImeBridgeEvent.AudioPermissionResult -> {
                if (event.granted) {
                    activeMode = KeyboardMode.VOICE
                    manualSurface = KeyboardSurfaceMode.FULL
                    toastBanner = "Microphone enabled"
                } else {
                    toastBanner = "Microphone denied"
                }
            }
            is ImeBridgeEvent.BridgeError -> {
                toastBanner = event.message
            }
            is ImeBridgeEvent.PendingInsertFromApp -> {
                controller.commitText(event.text)
            }
            is ImeBridgeEvent.PendingRichPaste -> {
                val ok = controller.commitRichContent(event.item)
                toastBanner = if (ok) "Pasted ${event.item.title}" else "Copied ${event.item.title}"
            }
            is ImeBridgeEvent.MathProcessTextRequested -> Unit
        }
    }

    // Drain any replayable event emitted while the IME view was recreating, then collect live events
    LaunchedEffect(Unit) {
        ImeEventBus.consumePendingEvent()?.let { pending ->
            handleBridgeEvent(pending)
        }
        ImeEventBus.events.collect { event ->
            handleBridgeEvent(event)
        }
    }

    if (effectiveSurfaceMode == KeyboardSurfaceMode.MINI_PILL) {
        val reasonLabel = when {
            peripheralState.hasHardwareKeyboard && peripheralState.hasExternalMouse -> "KB + Mouse"
            peripheralState.hasHardwareKeyboard -> "HW Keyboard"
            peripheralState.hasExternalMouse -> "Mouse Ready"
            !sessionInfo.hasEditableFocus -> "No Field"
            else -> "Minimized"
        }
        CollapsedCornerPill(
            peripheralState = peripheralState,
            settings = settings,
            isPasswordField = sessionInfo.isPasswordField,
            reasonLabel = reasonLabel,
            isPinnedOpen = isPinnedOpen,
            onExpand = { manualSurface = KeyboardSurfaceMode.FULL },
            onTogglePin = {
                isPinnedOpen = !isPinnedOpen
                if (isPinnedOpen) manualSurface = KeyboardSurfaceMode.FULL
            },
            onQuickVoice = {
                activeMode = KeyboardMode.VOICE
                manualSurface = KeyboardSurfaceMode.COMPACT_BAR
            },
            onQuickCapture = { controller.requestCaptureScreen() },
            modifier = modifier,
        )
        return
    }

    if (effectiveSurfaceMode == KeyboardSurfaceMode.COMPACT_BAR) {
        CompactLiveMiniBar(
            controller = controller,
            settings = settings,
            onExpandFull = { manualSurface = KeyboardSurfaceMode.FULL },
            onCollapsePill = { manualSurface = KeyboardSurfaceMode.MINI_PILL },
            modifier = modifier,
        )
        return
    }

    val isFloating = settings.layoutMode == KeyboardLayoutMode.FLOATING

    val containerModifier = modifier
        .then(
            if (isFloating) {
                Modifier
                    .offset { IntOffset(floatOffsetX.roundToInt(), floatOffsetY.roundToInt()) }
                    .widthIn(max = 380.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
            } else {
                Modifier.fillMaxWidth()
            }
        )
        .background(palette.trayBackground)

    Column(modifier = containerModifier) {
        // Floating drag handle bar
        if (isFloating) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.toolbarBackground)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            floatOffsetX += dragAmount.x
                            floatOffsetY += dragAmount.y
                        }
                    }
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.DragHandle,
                    contentDescription = "Drag floating keyboard",
                    tint = palette.keySubText,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Autofill Inline Suggestion Chips (Android 11+)
        if (settings.enableAutofillInline && inlineSuggestionViews.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.toolbarBackground)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                inlineSuggestionViews.forEach { chipView ->
                    AndroidView(
                        factory = {
                            (chipView.parent as? android.view.ViewGroup)?.removeView(chipView)
                            chipView
                        },
                        modifier = Modifier.heightIn(min = 40.dp),
                    )
                }
            }
        }

        // Privacy Shield Banner
        AnimatedVisibility(
            visible = sessionInfo.isPasswordField || sessionInfo.isIncognitoField || settings.incognitoMode
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.accentMath.copy(alpha = 0.14f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (sessionInfo.isPasswordField) Icons.Filled.Lock else Icons.Filled.VisibilityOff,
                    contentDescription = null,
                    tint = palette.accentMath,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = if (sessionInfo.isPasswordField) {
                        stringResource(R.string.privacy_shield_password)
                    } else {
                        stringResource(R.string.privacy_shield_incognito)
                    },
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = palette.accentMath,
                )
            }
        }

        // Compact Status Toast
        AnimatedVisibility(visible = toastBanner != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.accent.copy(alpha = 0.15f))
                    .clickable { toastBanner = null }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = toastBanner.orEmpty(),
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = palette.accent,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Dismiss",
                    fontFamily = DisplayFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.accent,
                )
            }
        }

        // Top Mode Toolbar Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.toolbarBackground)
                .border(0.5.dp, palette.border.copy(alpha = 0.4f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ModeToolbarItem(
                mode = KeyboardMode.QWERTY,
                icon = Icons.Filled.Keyboard,
                active = activeMode == KeyboardMode.QWERTY,
                onClick = {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    activeMode = KeyboardMode.QWERTY
                },
            )
            if (KeyboardMode.TRACKPAD.name in settings.visibleToolbarModes) {
                ModeToolbarItem(
                    mode = KeyboardMode.TRACKPAD,
                    icon = Icons.Filled.Mouse,
                    active = activeMode == KeyboardMode.TRACKPAD,
                    onClick = {
                        haptics.perform(KeyHapticCategory.ACTIONS, settings)
                        activeMode = KeyboardMode.TRACKPAD
                    },
                )
            }
            if (!sessionInfo.isPasswordField) {
                if (KeyboardMode.EMOJI.name in settings.visibleToolbarModes) {
                    ModeToolbarItem(
                        mode = KeyboardMode.EMOJI,
                        icon = Icons.Filled.SentimentSatisfiedAlt,
                        active = activeMode == KeyboardMode.EMOJI,
                        onClick = {
                            haptics.perform(KeyHapticCategory.ACTIONS, settings)
                            activeMode = KeyboardMode.EMOJI
                        },
                    )
                }
                if (KeyboardMode.HANDWRITING.name in settings.visibleToolbarModes) {
                    ModeToolbarItem(
                        mode = KeyboardMode.HANDWRITING,
                        icon = Icons.Filled.Draw,
                        active = activeMode == KeyboardMode.HANDWRITING,
                        onClick = {
                            haptics.perform(KeyHapticCategory.ACTIONS, settings)
                            activeMode = KeyboardMode.HANDWRITING
                        },
                    )
                }
                if (KeyboardMode.MATH.name in settings.visibleToolbarModes) {
                    ModeToolbarItem(
                        mode = KeyboardMode.MATH,
                        icon = Icons.Filled.Functions,
                        active = activeMode == KeyboardMode.MATH,
                        isMath = true,
                        onClick = {
                            haptics.perform(KeyHapticCategory.ACTIONS, settings)
                            activeMode = KeyboardMode.MATH
                        },
                    )
                }
                if (KeyboardMode.VOICE.name in settings.visibleToolbarModes) {
                    ModeToolbarItem(
                        mode = KeyboardMode.VOICE,
                        icon = Icons.Filled.Mic,
                        active = activeMode == KeyboardMode.VOICE,
                        onClick = {
                            haptics.perform(KeyHapticCategory.ACTIONS, settings)
                            activeMode = KeyboardMode.VOICE
                        },
                    )
                }
                if (KeyboardMode.SCAN.name in settings.visibleToolbarModes) {
                    ModeToolbarItem(
                        mode = KeyboardMode.SCAN,
                        icon = Icons.Filled.DocumentScanner,
                        active = activeMode == KeyboardMode.SCAN,
                        onClick = {
                            haptics.perform(KeyHapticCategory.ACTIONS, settings)
                            activeMode = KeyboardMode.SCAN
                        },
                    )
                }
                if (KeyboardMode.HISTORY.name in settings.visibleToolbarModes) {
                    ModeToolbarItem(
                        mode = KeyboardMode.HISTORY,
                        icon = Icons.Filled.History,
                        active = activeMode == KeyboardMode.HISTORY,
                        onClick = {
                            haptics.perform(KeyHapticCategory.ACTIONS, settings)
                            activeMode = KeyboardMode.HISTORY
                        },
                    )
                }
                if (settings.showToolbarCapture) {
                    IconButton(
                        onClick = { controller.requestCaptureScreen() },
                        modifier = Modifier.testTag("ime_toolbar_capture"),
                    ) {
                        Icon(
                            Icons.Filled.Screenshot,
                            contentDescription = "Capture screen",
                            tint = palette.accentMath,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (settings.showToolbarCompactBar) {
                    IconButton(
                        onClick = { manualSurface = KeyboardSurfaceMode.COMPACT_BAR },
                        modifier = Modifier.testTag("ime_toolbar_compact_bar"),
                    ) {
                        Icon(
                            Icons.Filled.ViewAgenda,
                            contentDescription = "Compact live bar",
                            tint = palette.keySubText,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (settings.showToolbarOverlay) {
                    IconButton(
                        onClick = { controller.toggleFloatingOverlay() },
                        modifier = Modifier.testTag("ime_toolbar_overlay"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Pop out floating mini-window",
                            tint = palette.keySubText,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (settings.showToolbarCollapse) {
                IconButton(
                    onClick = { manualSurface = KeyboardSurfaceMode.MINI_PILL },
                    modifier = Modifier.testTag("ime_toolbar_collapse"),
                ) {
                    Icon(
                        Icons.Filled.CloseFullscreen,
                        contentDescription = "Collapse keyboard to pill",
                        tint = palette.keySubText,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            if (settings.showToolbarAiBadge) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (settings.onlineAiEnabled) palette.accent.copy(alpha = 0.16f)
                            else palette.keySpecial
                        )
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = if (settings.onlineAiEnabled) "AI ON" else "OFFLINE",
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        color = if (settings.onlineAiEnabled) palette.accent else palette.keySubText,
                    )
                }
            }

            if (settings.showToolbarSettings) {
                IconButton(
                    onClick = { controller.openSettingsApp() },
                    modifier = Modifier.testTag("ime_open_settings"),
                ) {
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = "Open KeyScribe Settings",
                        tint = palette.keySubText,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Optional Last-10 Quick Reply strip above QWERTY keys
        if (settings.showRecentQuickBar && activeMode == KeyboardMode.QWERTY && !sessionInfo.isPasswordField) {
            RecentQuickReplyBar(
                recentItems = recentQuickReplies,
                onItemClick = { item ->
                    haptics.perform(KeyHapticCategory.EXPRESSION, settings)
                    scope.launch {
                        effectiveExpressionRepo.recordUsed(item)
                        if (item.category == ExpressionCategory.STICKER || item.isCustomMedia) {
                            runCatching {
                                val file = effectiveExpressionRepo.resolveStickerFile(item)
                                val ok = controller.commitSticker(item, file)
                                toastBanner = if (ok) "Sent ${item.label}" else "Copied ${item.label}"
                            }
                        } else {
                            controller.commitText(item.display)
                        }
                    }
                },
                onOpenAll = {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    activeMode = KeyboardMode.EMOJI
                },
            )
        }

        // Active Panel
        if (showPacksDialog) {
            ExpressionPacksContent(
                expressionRepo = effectiveExpressionRepo,
                onDismiss = { showPacksDialog = false },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(palette.trayBackground),
            )
        } else AnimatedContent(
            targetState = activeMode,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "keyboardModeContent",
        ) { mode ->
            when (mode) {
                KeyboardMode.QWERTY -> QwertyKeyboardPanel(
                    controller = controller,
                    settings = settings,
                    sessionInfo = sessionInfo,
                    onStylusDetected = {
                        if (!sessionInfo.isPasswordField) {
                            activeMode = KeyboardMode.HANDWRITING
                        }
                    },
                    onOpenTrackpad = { activeMode = KeyboardMode.TRACKPAD },
                    onOpenEmoji = { activeMode = KeyboardMode.EMOJI },
                )
                KeyboardMode.EMOJI -> ExpressionPanel(
                    controller = controller,
                    settings = settings,
                    expressionRepo = effectiveExpressionRepo,
                    onOpenPacksManager = { showPacksDialog = true },
                )
                KeyboardMode.TRACKPAD -> TrackpadPanel(
                    controller = controller,
                    settings = settings,
                )
                KeyboardMode.HANDWRITING -> InkAndMathPanel(
                    isMathMode = false,
                    controller = controller,
                    settings = settings,
                    sessionInfo = sessionInfo,
                    handwritingRecognizer = handwritingRecognizer,
                    aiRepository = aiRepository,
                    historyRepository = historyRepository,
                )
                KeyboardMode.MATH -> InkAndMathPanel(
                    isMathMode = true,
                    controller = controller,
                    settings = settings,
                    sessionInfo = sessionInfo,
                    handwritingRecognizer = handwritingRecognizer,
                    aiRepository = aiRepository,
                    historyRepository = historyRepository,
                )
                KeyboardMode.VOICE -> VoicePanel(
                    controller = controller,
                    settings = settings,
                    sessionInfo = sessionInfo,
                    aiRepository = aiRepository,
                    historyRepository = historyRepository,
                    onSwitchToCompactBar = { manualSurface = KeyboardSurfaceMode.COMPACT_BAR },
                )
                KeyboardMode.SCAN -> ScanPanel(
                    controller = controller,
                    aiRepository = aiRepository,
                    historyRepository = historyRepository,
                    clipboardVault = clipboardVault,
                    canSaveHistory = canSaveHistory,
                    onlineAiEnabled = settings.onlineAiEnabled,
                    totalVaultLimitMb = settings.totalVaultLimitMb,
                )
                KeyboardMode.HISTORY -> ClipsHistoryPanel(
                    controller = controller,
                    clipboardVault = clipboardVault,
                    historyRepository = historyRepository,
                    showDownloaderAction = settings.showClipsDownloaderAction,
                    showNoteAction = settings.showClipboardNoteAction,
                    autoSaveDownloadsToFolders = settings.autoSaveDownloadsToFolders,
                    totalVaultLimitMb = settings.totalVaultLimitMb,
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun ModeToolbarItem(
    mode: KeyboardMode,
    icon: ImageVector,
    active: Boolean,
    isMath: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    val activeColor = if (isMath) palette.accentMath else palette.accent
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) activeColor.copy(alpha = 0.18f) else palette.toolbarBackground)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("ime_mode_${mode.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = mode.label,
            tint = if (active) activeColor else palette.keySubText,
            modifier = Modifier.size(18.dp),
        )
        if (active) {
            Text(
                text = mode.label,
                fontFamily = DisplayFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = activeColor,
            )
        }
    }
}
