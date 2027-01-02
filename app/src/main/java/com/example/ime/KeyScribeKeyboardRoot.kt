package com.example.ime

import android.content.res.Configuration
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.material.icons.filled.ContentPasteGo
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ai.HandwritingRecognizer
import com.example.ai.KeyScribeAiRepository
import com.example.ai.UserApiKeyStore
import com.example.data.ClipboardVaultRepository
import com.example.data.ClipboardPrompterPosition
import com.example.data.HistoryRepository
import com.example.data.HistoryType
import com.example.data.ImeBridgeEvent
import com.example.data.ImeEventBus
import com.example.data.KeyboardLayoutMode
import com.example.data.KeyboardSettings
import com.example.data.KeyboardStrip
import com.example.data.KeyboardStripOrder
import com.example.data.KeyboardWidthMode
import com.example.data.SettingsRepository
import com.example.data.SwipeGestureAction
import com.example.data.ToolbarTool
import com.example.data.languagePillBadge
import com.example.text.SuggestionCandidate
import com.example.text.SuggestionKind
import com.example.text.TextPredictionEngine
import com.example.text.TextShortcutsRepository
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.LocalKeyboardVisualStyle
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.animatedKeyboardGradientBackground
import kotlin.math.roundToInt

@Composable
fun KeyScribeKeyboardRoot(
    controller: InputController,
    sessionInfo: InputSessionInfo,
    settings: KeyboardSettings,
    historyRepository: HistoryRepository,
    clipboardVault: ClipboardVaultRepository,
    expressionRepository: ExpressionPackRepository? = null,
    shortcutsRepository: TextShortcutsRepository? = null,
    predictionEngine: TextPredictionEngine? = null,
    wordContext: Pair<String, String> = "" to "",
    bottomNavPaddingDp: Dp = 0.dp,
    peripheralState: PeripheralState = PeripheralState(),
    inlineSuggestionViews: List<View> = emptyList(),
    requestedMode: KeyboardMode? = null,
    onClearRequestedMode: () -> Unit = {},
    requestedSurfaceMode: KeyboardSurfaceMode? = null,
    onClearRequestedSurfaceMode: () -> Unit = {},
    onUpdateLayoutMode: ((KeyboardLayoutMode) -> Unit)? = null,
    onToggleClipboardHistory: ((Boolean) -> Unit)? = null,
    useTopNotchWhenMinimized: Boolean = false,
    editActions: KeyboardLayoutEditActions = KeyboardLayoutEditActions.DEFAULT,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalKeyboardPalette.current
    val visualStyle = LocalKeyboardVisualStyle.current
    val haptics = rememberKeyboardHapticController()
    val effectiveExpressionRepo = remember(expressionRepository, context) {
        expressionRepository ?: KeyScribeDatabase.getInstance(context).let { db ->
            ExpressionPackRepository(context, db.expressionPackDao(), db.recentExpressionDao())
        }
    }
    val effectiveShortcutsRepo = remember(shortcutsRepository, context) {
        shortcutsRepository ?: TextShortcutsRepository(context)
    }
    val effectivePredictionEngine = remember(predictionEngine, context) {
        predictionEngine ?: TextPredictionEngine(context)
    }
    val shortcuts by effectiveShortcutsRepo.shortcutsFlow.collectAsState(
        initial = TextShortcutsRepository.STARTER_SHORTCUTS
    )
    val autoCorrectRules by effectiveShortcutsRepo.autoCorrectRulesFlow.collectAsState(
        initial = TextShortcutsRepository.STARTER_AUTOCORRECT_RULES
    )
    val learnedWords by effectivePredictionEngine.learnedWordsFlow.collectAsState(
        initial = emptyMap()
    )
    var showPacksDialog by remember { mutableStateOf(false) }
    val recentQuickReplies by effectiveExpressionRepo.recentAll.collectAsState(initial = emptyList())
    val expressionPackStates by effectiveExpressionRepo.packStates.collectAsState(initial = emptyList())
    LaunchedEffect(effectiveExpressionRepo) {
        effectiveExpressionRepo.ensureStarterPacksSeeded()
    }
    var activeMode by remember { mutableStateOf(KeyboardMode.QWERTY) }
    var manualSurface by remember { mutableStateOf<KeyboardSurfaceMode?>(null) }
    var isPinnedOpen by remember { mutableStateOf(false) }
    var floatOffsetX by remember { mutableFloatStateOf(0f) }
    var floatOffsetY by remember { mutableFloatStateOf(0f) }
    var toastBanner by remember { mutableStateOf<String?>(null) }
    var lastAutoCorrection by remember { mutableStateOf<Pair<String, String>?>(null) }
    var lastMacroUndo by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var isEditMode by remember { mutableStateOf(false) }
    var selectedEditPart by remember { mutableStateOf(EditModePart.KEYBOARD) }
    var pinchReadout by remember { mutableStateOf<String?>(null) }
    var draggingStrip by remember { mutableStateOf<KeyboardStrip?>(null) }
    var stripDragOffsetY by remember { mutableFloatStateOf(0f) }
    val stripHeightsPx = remember { mutableStateMapOf<KeyboardStrip, Int>() }
    var draftStripOrder by remember(settings.stripOrder) { mutableStateOf(settings.stripOrder) }

    val fallbackSettingsRepo = remember(context) { SettingsRepository(context) }
    val effectiveEditActions = remember(editActions, fallbackSettingsRepo, scope) {
        if (editActions.isConfigured) editActions
        else KeyboardLayoutEditActions(
            onUpdateStripOrder = { order -> scope.launch { fallbackSettingsRepo.setStripOrder(order) } },
            onUpdateKeyHeightDp = { value -> scope.launch { fallbackSettingsRepo.setKeyHeightDp(value) } },
            onUpdateKeyboardWidthPercent = { value -> scope.launch { fallbackSettingsRepo.setKeyboardWidthPercent(value) } },
            onUpdateToolbarHeightDp = { value -> scope.launch { fallbackSettingsRepo.setToolbarHeightDp(value) } },
            onUpdateToolbarIconSizeDp = { value -> scope.launch { fallbackSettingsRepo.setToolbarIconSizeDp(value) } },
            onUpdatePredictionBarHeightDp = { value -> scope.launch { fallbackSettingsRepo.setPredictionBarHeightDp(value) } },
            onUpdateKeyIconSizeDp = { value -> scope.launch { fallbackSettingsRepo.setKeyIconSizeDp(value) } },
            onUpdateBottomExtraGapDp = { value -> scope.launch { fallbackSettingsRepo.setBottomExtraGapDp(value) } },
            onUpdateLandscapeBottomExtraGapDp = { value -> scope.launch { fallbackSettingsRepo.setLandscapeBottomExtraGapDp(value) } },
            onUpdateHorizontalOffsetDp = { value -> scope.launch { fallbackSettingsRepo.setKeyboardHorizontalOffsetDp(value) } },
            onUpdateVerticalOffsetDp = { value -> scope.launch { fallbackSettingsRepo.setKeyboardVerticalOffsetDp(value) } },
            onResetLayout = { scope.launch { fallbackSettingsRepo.resetKeypadSizeAndLayout() } },
        )
    }

    val aiRepository = remember(context) {
        UserApiKeyStore.initialize(context)
        KeyScribeAiRepository()
    }
    val clipPrompter = rememberClipboardPrompterState(
        context = context,
        isPasswordField = sessionInfo.isPasswordField,
    )
    val handwritingRecognizer = remember { HandwritingRecognizer() }
    var autoStartVoice by remember { mutableStateOf(false) }

    fun quickPasteClipboard() {
        val snap = clipPrompter.refresh()
        if (snap == null || snap.text.isBlank()) {
            toastBanner = "Clipboard is empty"
            return
        }
        haptics.perform(KeyHapticCategory.ACTIONS, settings)
        controller.commitText(snap.text)
        clipPrompter.markPasted(snap.signature)
    }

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
        if (sessionInfo.isPasswordField && isEditMode) {
            isEditMode = false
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
        if (effectiveSurfaceMode != KeyboardSurfaceMode.FULL && isEditMode) {
            isEditMode = false
        }
    }

    val canSaveHistory = !sessionInfo.isPasswordField && !sessionInfo.isIncognitoField && !settings.incognitoMode

    suspend fun handleBridgeEvent(event: ImeBridgeEvent) {
        when (event) {
            is ImeBridgeEvent.ScannedTextReady -> {
                activeMode = KeyboardMode.SCAN
                manualSurface = KeyboardSurfaceMode.FULL
                toastBanner = "Scanned ${event.pageCount} page(s) · Tap Insert All or a block"
                if (canSaveHistory && event.fullText.isNotBlank()) {
                    historyRepository.save(
                        type = HistoryType.SCAN_OCR,
                        title = event.source,
                        content = event.fullText,
                    )
                }
            }
            is ImeBridgeEvent.ScanProcessingState -> {
                if (event.isProcessing) {
                    activeMode = KeyboardMode.SCAN
                    manualSurface = KeyboardSurfaceMode.FULL
                    if (event.message.isNotBlank()) {
                        toastBanner = event.message
                    }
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
            is ImeBridgeEvent.RestoreKeyboardMode -> {
                val targetMode = KeyboardMode.entries.find { it.name == event.modeName } ?: KeyboardMode.QWERTY
                activeMode = if (sessionInfo.isPasswordField && targetMode != KeyboardMode.TRACKPAD) {
                    KeyboardMode.QWERTY
                } else {
                    targetMode
                }
                manualSurface = KeyboardSurfaceMode.FULL
            }
            is ImeBridgeEvent.ToggleKeyboardPinRequested -> {
                isPinnedOpen = !isPinnedOpen
                if (isPinnedOpen) {
                    manualSurface = KeyboardSurfaceMode.FULL
                }
                ImeEventBus.updateMiniWindow { it.copy(isPinnedOpen = isPinnedOpen) }
            }
            is ImeBridgeEvent.RequestOpenTab -> Unit
        }
    }

    LaunchedEffect(isPinnedOpen) {
        ImeEventBus.updateMiniWindow { it.copy(isPinnedOpen = isPinnedOpen) }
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

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val effectiveBottomGapDp = resolveEffectiveBottomGapDp(
        isLandscape = isLandscape,
        portraitGapDp = settings.bottomExtraGapDp,
        landscapeGapDp = settings.landscapeBottomExtraGapDp,
    )
    val outerBottomLift = effectiveBottomGapDp.dp + settings.keyboardVerticalOffsetDp.dp
    val effectiveBottomInset = bottomNavPaddingDp + outerBottomLift

    if (effectiveSurfaceMode == KeyboardSurfaceMode.MINI_PILL) {
        val canDrawOverlay = android.provider.Settings.canDrawOverlays(context)
        if (useTopNotchWhenMinimized && canDrawOverlay) {
            // Top camera-cutout Dynamic Island overlay handles minimized chrome so bottom nav is 100% clear
            Spacer(modifier = Modifier.height(1.dp))
            return
        }
        val savedCustomKey by UserApiKeyStore.apiKeyFlow.collectAsState()
        val reasonLabel = when {
            peripheralState.hasHardwareKeyboard && peripheralState.hasExternalMouse -> "KB + Mouse"
            peripheralState.hasHardwareKeyboard -> "HW Keyboard"
            peripheralState.hasExternalMouse -> "Mouse Ready"
            !sessionInfo.hasEditableFocus -> "No Field"
            else -> "Notch"
        }
        CollapsedCornerPill(
            peripheralState = peripheralState,
            settings = settings,
            isPasswordField = sessionInfo.isPasswordField,
            reasonLabel = reasonLabel,
            isPinnedOpen = isPinnedOpen,
            isCustomApiKeyActive = !savedCustomKey.isNullOrBlank(),
            showTopNotchPrompt = useTopNotchWhenMinimized && !canDrawOverlay,
            onRequestTopNotchPermission = { controller.requestOverlayPermission() },
            onExpand = { manualSurface = KeyboardSurfaceMode.FULL },
            onTogglePin = {
                isPinnedOpen = !isPinnedOpen
                if (isPinnedOpen) manualSurface = KeyboardSurfaceMode.FULL
            },
            onQuickVoice = {
                autoStartVoice = true
                activeMode = KeyboardMode.VOICE
                manualSurface = KeyboardSurfaceMode.FULL
            },
            onQuickMath = {
                activeMode = KeyboardMode.MATH
                manualSurface = KeyboardSurfaceMode.FULL
            },
            onQuickScan = { controller.requestScanDocument() },
            onQuickCapture = { controller.requestCaptureScreen() },
            onOpenSettings = { controller.openSettingsApp() },
            onCopy = { text ->
                val cb = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                cb?.setPrimaryClip(android.content.ClipData.newPlainText("KeyScribe", text))
            },
            onInsert = { text -> controller.commitText(text) },
            quickToggles = NotchQuickToggleCallbacks(
                onToggleHaptics = {
                    scope.launch { fallbackSettingsRepo.setHapticsEnabled(!settings.hapticsEnabled) }
                },
                onToggleIncognito = {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    scope.launch { fallbackSettingsRepo.setIncognitoMode(!settings.incognitoMode) }
                },
                onToggleOnlineAi = {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    scope.launch { fallbackSettingsRepo.setOnlineAiEnabled(!settings.onlineAiEnabled) }
                },
                onToggleNumberRow = {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    scope.launch { fallbackSettingsRepo.setShowNumberRow(!settings.showNumberRow) }
                },
                onToggleAutocorrect = {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    scope.launch { fallbackSettingsRepo.setAutocorrectEnabled(!settings.autocorrectEnabled) }
                },
                onToggleSwipeGestures = {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    scope.launch { fallbackSettingsRepo.setSwipeGesturesEnabled(!settings.swipeGesturesEnabled) }
                },
                onToggleClipboardHistory = {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    scope.launch { fallbackSettingsRepo.setClipboardHistoryEnabled(!settings.clipboardHistoryEnabled) }
                },
                onCycleLayoutMode = {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    scope.launch { fallbackSettingsRepo.setLayoutMode(nextKeyboardLayoutMode(settings.layoutMode)) }
                },
            ),
            modifier = modifier.padding(bottom = bottomNavPaddingDp + 8.dp),
        )
        return
    }

    if (effectiveSurfaceMode == KeyboardSurfaceMode.COMPACT_BAR) {
        CompactLiveMiniBar(
            controller = controller,
            settings = settings,
            onExpandFull = { manualSurface = KeyboardSurfaceMode.FULL },
            onCollapsePill = { manualSurface = KeyboardSurfaceMode.MINI_PILL },
            modifier = modifier.padding(bottom = effectiveBottomInset),
        )
        return
    }

    val isFloating = settings.layoutMode == KeyboardLayoutMode.FLOATING
    val latestSettingsForPinch by rememberUpdatedState(settings)
    val latestEditPartForPinch by rememberUpdatedState(selectedEditPart)
    val latestIsLandscapeForPinch by rememberUpdatedState(isLandscape)

    val containerModifier = modifier
        .then(
            if (isFloating) {
                Modifier
                    .offset { IntOffset(floatOffsetX.roundToInt(), floatOffsetY.roundToInt()) }
                    .widthIn(max = 380.dp)
                    .padding(bottom = outerBottomLift)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = outerBottomLift)
            }
        )
        .animatedKeyboardGradientBackground(visualStyle, palette.trayBackground)
        .padding(bottom = bottomNavPaddingDp)
        .then(
            if (isEditMode) {
                Modifier.pointerInput(effectiveEditActions) {
                    detectTransformGestures { _, _, zoom, _ ->
                        if (kotlin.math.abs(zoom - 1f) < 0.015f) return@detectTransformGestures
                        val s = latestSettingsForPinch
                        when (latestEditPartForPinch) {
                            EditModePart.KEYBOARD -> {
                                val nextKeyH = (s.keyHeightDp * zoom).roundToInt().coerceIn(32, 80)
                                val nextWidth = (s.keyboardWidthPercent * (1f + (zoom - 1f) * 0.45f)).roundToInt().coerceIn(70, 100)
                                if (nextKeyH != s.keyHeightDp) effectiveEditActions.onUpdateKeyHeightDp(nextKeyH)
                                if (nextWidth != s.keyboardWidthPercent) effectiveEditActions.onUpdateKeyboardWidthPercent(nextWidth)
                                pinchReadout = "Pinch · Keys ${nextKeyH}dp · Width ${nextWidth}%"
                            }
                            EditModePart.TOOLBAR -> {
                                val nextBarH = (s.toolbarHeightDp * zoom).roundToInt().coerceIn(28, 76)
                                if (nextBarH != s.toolbarHeightDp) effectiveEditActions.onUpdateToolbarHeightDp(nextBarH)
                                pinchReadout = "Pinch · Toolbar ${nextBarH}dp"
                            }
                            EditModePart.PREDICTION -> {
                                val nextPredH = (s.predictionBarHeightDp * zoom).roundToInt().coerceIn(24, 64)
                                if (nextPredH != s.predictionBarHeightDp) effectiveEditActions.onUpdatePredictionBarHeightDp(nextPredH)
                                pinchReadout = "Pinch · Predict ${nextPredH}dp"
                            }
                            EditModePart.ICONS -> {
                                val nextTbIcon = (s.toolbarIconSizeDp * zoom).roundToInt().coerceIn(12, 32)
                                val nextKeyIcon = (s.keyIconSizeDp * zoom).roundToInt().coerceIn(14, 28)
                                if (nextTbIcon != s.toolbarIconSizeDp) effectiveEditActions.onUpdateToolbarIconSizeDp(nextTbIcon)
                                if (nextKeyIcon != s.keyIconSizeDp) effectiveEditActions.onUpdateKeyIconSizeDp(nextKeyIcon)
                                pinchReadout = "Pinch · BarIcon ${nextTbIcon}dp · KeyIcon ${nextKeyIcon}dp"
                            }
                            EditModePart.POSITION -> {
                                val land = latestIsLandscapeForPinch
                                val curGap = if (land) s.landscapeBottomExtraGapDp else s.bottomExtraGapDp
                                val delta = ((zoom - 1f) * 32f).roundToInt()
                                if (delta != 0) {
                                    val nextGap = (curGap + delta).coerceIn(0, 50)
                                    if (land) effectiveEditActions.onUpdateLandscapeBottomExtraGapDp(nextGap)
                                    else effectiveEditActions.onUpdateBottomExtraGapDp(nextGap)
                                    pinchReadout = "Pinch · ${if (land) "Land" else "Port"} gap ${nextGap}dp"
                                }
                            }
                        }
                    }
                }
            } else {
                Modifier
            }
        )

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

        // Interactive Layout Edit Mode Header (launched by long-press on ".")
        AnimatedVisibility(visible = isEditMode) {
            EditModeHeaderBar(
                settings = settings,
                isLandscape = isLandscape,
                selectedPart = selectedEditPart,
                pinchReadout = pinchReadout,
                actions = effectiveEditActions,
                onSelectPart = {
                    selectedEditPart = it
                    pinchReadout = null
                },
                onDone = {
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    isEditMode = false
                    pinchReadout = null
                    draggingStrip = null
                    stripDragOffsetY = 0f
                },
            )
        }

        val toolbarHeight = settings.toolbarHeightDp.coerceIn(28, 76).dp
        val toolbarIconSize = settings.toolbarIconSizeDp.coerceIn(12, 32).dp
        val visibleClip = clipPrompter.visibleClip(sessionInfo.isPasswordField)
        val showPrompter = settings.showClipboardPrompter &&
            visibleClip != null &&
            activeMode == KeyboardMode.QWERTY
        val renderOrder = if (isEditMode) draftStripOrder else settings.stripOrder

        fun handleStripDragDelta(strip: KeyboardStrip, deltaY: Float) {
            stripDragOffsetY += deltaY
            val currentIdx = draftStripOrder.indexOf(strip)
            if (currentIdx < 0) return
            if (stripDragOffsetY < -18f && currentIdx > 0) {
                val neighbor = draftStripOrder[currentIdx - 1]
                val threshold = ((stripHeightsPx[neighbor] ?: 96) * 0.45f).coerceAtLeast(28f)
                if (stripDragOffsetY <= -threshold) {
                    val swapped = KeyboardStripOrder.swap(draftStripOrder, currentIdx, currentIdx - 1)
                    draftStripOrder = swapped
                    stripDragOffsetY += threshold
                    haptics.perform(KeyHapticCategory.TRACKPAD_TICK, settings)
                    effectiveEditActions.onUpdateStripOrder(swapped)
                }
            } else if (stripDragOffsetY > 18f && currentIdx < draftStripOrder.lastIndex) {
                val neighbor = draftStripOrder[currentIdx + 1]
                val threshold = ((stripHeightsPx[neighbor] ?: 96) * 0.45f).coerceAtLeast(28f)
                if (stripDragOffsetY >= threshold) {
                    val swapped = KeyboardStripOrder.swap(draftStripOrder, currentIdx, currentIdx + 1)
                    draftStripOrder = swapped
                    stripDragOffsetY -= threshold
                    haptics.perform(KeyHapticCategory.TRACKPAD_TICK, settings)
                    effectiveEditActions.onUpdateStripOrder(swapped)
                }
            }
        }

        val wrapStrip: @Composable (KeyboardStrip, Int, @Composable () -> Unit) -> Unit = { strip, index, stripContent ->
            if (isEditMode) {
                EditableStripFrame(
                    strip = strip,
                    index = index,
                    count = renderOrder.size,
                    isDragging = draggingStrip == strip,
                    dragOffsetY = if (draggingStrip == strip) stripDragOffsetY else 0f,
                    onDragStart = {
                        haptics.perform(KeyHapticCategory.LONG_PRESS, settings)
                        draggingStrip = strip
                        stripDragOffsetY = 0f
                    },
                    onDragDelta = { delta -> handleStripDragDelta(strip, delta) },
                    onDragEnd = {
                        draggingStrip = null
                        stripDragOffsetY = 0f
                    },
                    onMoveUp = {
                        val moved = KeyboardStripOrder.moveBy(draftStripOrder, strip, -1)
                        draftStripOrder = moved
                        haptics.perform(KeyHapticCategory.ACTIONS, settings)
                        effectiveEditActions.onUpdateStripOrder(moved)
                    },
                    onMoveDown = {
                        val moved = KeyboardStripOrder.moveBy(draftStripOrder, strip, 1)
                        draftStripOrder = moved
                        haptics.perform(KeyHapticCategory.ACTIONS, settings)
                        effectiveEditActions.onUpdateStripOrder(moved)
                    },
                    onTapSelect = {
                        selectedEditPart = when (strip) {
                            KeyboardStrip.TOOLBAR -> EditModePart.TOOLBAR
                            KeyboardStrip.PROMPTER -> EditModePart.PREDICTION
                            KeyboardStrip.PREDICTION -> EditModePart.PREDICTION
                            KeyboardStrip.KEYBOARD -> EditModePart.KEYBOARD
                        }
                        pinchReadout = null
                    },
                    modifier = Modifier.onGloballyPositioned { coords ->
                        stripHeightsPx[strip] = coords.size.height
                    },
                    content = stripContent,
                )
            } else {
                stripContent()
            }
        }

        renderOrder.forEachIndexed { stripIdx, strip ->
            when (strip) {
                KeyboardStrip.TOOLBAR -> wrapStrip(strip, stripIdx) {
        // Top Mode Toolbar Strip (dynamically resized by toolbarHeightDp & toolbarIconSizeDp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(toolbarHeight)
                .background(palette.toolbarBackground)
                .border(0.5.dp, palette.border.copy(alpha = 0.4f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            settings.toolbarToolOrder.forEach { tool ->
                when (tool) {
                    ToolbarTool.QWERTY -> ModeToolbarItem(
                        mode = KeyboardMode.QWERTY,
                        icon = Icons.Filled.Keyboard,
                        active = activeMode == KeyboardMode.QWERTY,
                        barHeight = toolbarHeight,
                        iconSize = toolbarIconSize,
                        onClick = {
                            haptics.perform(KeyHapticCategory.ACTIONS, settings)
                            activeMode = KeyboardMode.QWERTY
                        },
                    )
                    ToolbarTool.QUICK_PASTE -> if (settings.showToolbarQuickPaste && !sessionInfo.isPasswordField) {
                        val hasFreshClip = clipPrompter.visibleClip(sessionInfo.isPasswordField) != null
                        ToolbarIconAction(
                            icon = Icons.Filled.ContentPasteGo,
                            contentDescription = "Quick paste from clipboard",
                            tint = if (hasFreshClip) palette.accent else palette.keyText,
                            barHeight = toolbarHeight,
                            iconSize = toolbarIconSize,
                            testTag = "ime_toolbar_quick_paste",
                            onClick = { quickPasteClipboard() },
                        )
                    }
                    ToolbarTool.TRACKPAD -> if (KeyboardMode.TRACKPAD.name in settings.visibleToolbarModes) {
                        ModeToolbarItem(
                            mode = KeyboardMode.TRACKPAD,
                            icon = Icons.Filled.Mouse,
                            active = activeMode == KeyboardMode.TRACKPAD,
                            barHeight = toolbarHeight,
                            iconSize = toolbarIconSize,
                            onClick = {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                activeMode = KeyboardMode.TRACKPAD
                            },
                        )
                    }
                    ToolbarTool.EMOJI -> if (!sessionInfo.isPasswordField &&
                        KeyboardMode.EMOJI.name in settings.visibleToolbarModes
                    ) {
                        ModeToolbarItem(
                            mode = KeyboardMode.EMOJI,
                            icon = Icons.Filled.SentimentSatisfiedAlt,
                            active = activeMode == KeyboardMode.EMOJI,
                            barHeight = toolbarHeight,
                            iconSize = toolbarIconSize,
                            onClick = {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                activeMode = KeyboardMode.EMOJI
                            },
                        )
                    }
                    ToolbarTool.HANDWRITING -> if (!sessionInfo.isPasswordField &&
                        KeyboardMode.HANDWRITING.name in settings.visibleToolbarModes
                    ) {
                        ModeToolbarItem(
                            mode = KeyboardMode.HANDWRITING,
                            icon = Icons.Filled.Draw,
                            active = activeMode == KeyboardMode.HANDWRITING,
                            barHeight = toolbarHeight,
                            iconSize = toolbarIconSize,
                            onClick = {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                activeMode = KeyboardMode.HANDWRITING
                            },
                        )
                    }
                    ToolbarTool.MATH -> if (!sessionInfo.isPasswordField &&
                        KeyboardMode.MATH.name in settings.visibleToolbarModes
                    ) {
                        ModeToolbarItem(
                            mode = KeyboardMode.MATH,
                            icon = Icons.Filled.Functions,
                            active = activeMode == KeyboardMode.MATH,
                            isMath = true,
                            barHeight = toolbarHeight,
                            iconSize = toolbarIconSize,
                            onClick = {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                activeMode = KeyboardMode.MATH
                            },
                        )
                    }
                    ToolbarTool.VOICE -> if (!sessionInfo.isPasswordField &&
                        KeyboardMode.VOICE.name in settings.visibleToolbarModes
                    ) {
                        ModeToolbarItem(
                            mode = KeyboardMode.VOICE,
                            icon = Icons.Filled.Mic,
                            active = activeMode == KeyboardMode.VOICE,
                            barHeight = toolbarHeight,
                            iconSize = toolbarIconSize,
                            onClick = {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                activeMode = KeyboardMode.VOICE
                            },
                        )
                    }
                    ToolbarTool.SCAN -> if (!sessionInfo.isPasswordField &&
                        KeyboardMode.SCAN.name in settings.visibleToolbarModes
                    ) {
                        ModeToolbarItem(
                            mode = KeyboardMode.SCAN,
                            icon = Icons.Filled.DocumentScanner,
                            active = activeMode == KeyboardMode.SCAN,
                            barHeight = toolbarHeight,
                            iconSize = toolbarIconSize,
                            onClick = {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                activeMode = KeyboardMode.SCAN
                            },
                        )
                    }
                    ToolbarTool.HISTORY -> if (!sessionInfo.isPasswordField &&
                        KeyboardMode.HISTORY.name in settings.visibleToolbarModes
                    ) {
                        ModeToolbarItem(
                            mode = KeyboardMode.HISTORY,
                            icon = Icons.Filled.History,
                            active = activeMode == KeyboardMode.HISTORY,
                            barHeight = toolbarHeight,
                            iconSize = toolbarIconSize,
                            onClick = {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                activeMode = KeyboardMode.HISTORY
                            },
                        )
                    }
                    ToolbarTool.CAPTURE -> if (!sessionInfo.isPasswordField && settings.showToolbarCapture) {
                        ToolbarIconAction(
                            icon = Icons.Filled.Screenshot,
                            contentDescription = "Capture screen",
                            tint = palette.accentMath,
                            barHeight = toolbarHeight,
                            iconSize = toolbarIconSize,
                            testTag = "ime_toolbar_capture",
                            onClick = { controller.requestCaptureScreen() },
                        )
                    }
                    ToolbarTool.COMPACT_BAR -> if (!sessionInfo.isPasswordField && settings.showToolbarCompactBar) {
                        ToolbarIconAction(
                            icon = Icons.Filled.ViewAgenda,
                            contentDescription = "Compact live bar",
                            tint = palette.keySubText,
                            barHeight = toolbarHeight,
                            iconSize = toolbarIconSize,
                            testTag = "ime_toolbar_compact_bar",
                            onClick = { manualSurface = KeyboardSurfaceMode.COMPACT_BAR },
                        )
                    }
                    ToolbarTool.OVERLAY -> if (!sessionInfo.isPasswordField && settings.showToolbarOverlay) {
                        ToolbarIconAction(
                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Pop out floating mini-window",
                            tint = palette.keySubText,
                            barHeight = toolbarHeight,
                            iconSize = toolbarIconSize,
                            testTag = "ime_toolbar_overlay",
                            onClick = { controller.toggleFloatingOverlay() },
                        )
                    }
                    ToolbarTool.COLLAPSE -> if (settings.showToolbarCollapse) {
                        ToolbarIconAction(
                            icon = Icons.Filled.CloseFullscreen,
                            contentDescription = "Collapse keyboard to pill",
                            tint = palette.keySubText,
                            barHeight = toolbarHeight,
                            iconSize = toolbarIconSize,
                            testTag = "ime_toolbar_collapse",
                            onClick = { manualSurface = KeyboardSurfaceMode.MINI_PILL },
                        )
                    }
                    ToolbarTool.AI_BADGE -> if (settings.showToolbarAiBadge) {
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
                    ToolbarTool.SETTINGS -> if (settings.showToolbarSettings) {
                        ToolbarIconAction(
                            icon = Icons.Filled.Settings,
                            contentDescription = "Open KeyScribe Settings",
                            tint = palette.keySubText,
                            barHeight = toolbarHeight,
                            iconSize = toolbarIconSize,
                            testTag = "ime_open_settings",
                            onClick = { controller.openSettingsApp() },
                        )
                    }
                }
            }
        }
                }
                KeyboardStrip.PROMPTER -> if (isEditMode || showPrompter) {
                    wrapStrip(strip, stripIdx) {
                        if (isEditMode && visibleClip == null) {
                            PrompterEditPlaceholder(barHeight = settings.predictionBarHeightDp.coerceIn(24, 64).dp)
                        } else {
                            ClipboardPrompterSlot(
                                snapshot = visibleClip,
                                visible = showPrompter,
                                barHeight = settings.predictionBarHeightDp.coerceIn(24, 64).dp,
                                onPaste = { quickPasteClipboard() },
                                onDismiss = { signature ->
                                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                    clipPrompter.dismiss(signature)
                                },
                            )
                        }
                    }
                }
                KeyboardStrip.PREDICTION -> if (isEditMode || (settings.showPredictionBar && activeMode == KeyboardMode.QWERTY)) {
                    wrapStrip(strip, stripIdx) {
        // Persistent Multi-Language Text Prediction & Smart Autocorrect Strip
            val isPrivateField = sessionInfo.isPasswordField || sessionInfo.isIncognitoField
            val rawMacroToken = if (isPrivateField) {
                ""
            } else {
                TextShortcutsRepository.extractMacroTokenBeforeCursor(controller.getTextBeforeCursor(48))
            }
            val suggestions = if (isPrivateField) {
                emptyList()
            } else {
                remember(wordContext, rawMacroToken, shortcuts, autoCorrectRules, learnedWords, settings.activeLanguages, settings.autocorrectEnabled) {
                    TextPredictionEngine.suggest(
                        currentWord = wordContext.second,
                        previousWord = wordContext.first,
                        shortcuts = shortcuts,
                        learnedWords = learnedWords,
                        activeLanguages = settings.activeLanguages,
                        autocorrectEnabled = settings.autocorrectEnabled,
                        maxResults = 4,
                        customAutoCorrectRules = autoCorrectRules,
                        rawTokenBeforeCursor = rawMacroToken,
                    )
                }
            }
            val activeLangBadge = remember(settings.activeLanguages) {
                settings.activeLanguages.take(2).joinToString("·") { languagePillBadge(it) }
                    .let { base ->
                        if (settings.activeLanguages.size > 2) "$base+" else base
                    }
            }
            val barHeight = settings.predictionBarHeightDp.coerceIn(24, 64).dp
            val typedWordFallback = if (!isPrivateField && suggestions.isEmpty() && wordContext.second.isNotBlank()) {
                SuggestionCandidate(
                    text = wordContext.second,
                    kind = SuggestionKind.WORD,
                    replaceLength = wordContext.second.length,
                )
            } else {
                null
            }
            val undoPillPair = when {
                isPrivateField -> null
                lastMacroUndo != null -> lastMacroUndo!!.first to lastMacroUndo!!.third
                else -> lastAutoCorrection
            }
            SuggestionPredictionBar(
                suggestions = if (typedWordFallback != null) listOf(typedWordFallback) else suggestions,
                barHeight = barHeight,
                activeLanguageBadge = activeLangBadge,
                undoCorrection = undoPillPair,
                emptyLabel = if (isPrivateField) "Suggestions paused" else "Type to predict",
                onUndoCorrection = {
                    val macroUndo = lastMacroUndo
                    if (macroUndo != null) {
                        haptics.perform(KeyHapticCategory.ACTIONS, settings)
                        controller.replaceWordBeforeCursor(macroUndo.third.length, macroUndo.second)
                        lastMacroUndo = null
                        return@SuggestionPredictionBar
                    }
                    val (original, corrected) = lastAutoCorrection ?: return@SuggestionPredictionBar
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    controller.replaceWordBeforeCursor(corrected.length + 1, "$original ")
                    lastAutoCorrection = null
                },
                onSelect = { candidate ->
                    if (isPrivateField) return@SuggestionPredictionBar
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    lastAutoCorrection = null
                    lastMacroUndo = null
                    if (candidate.kind == SuggestionKind.SHORTCUT && candidate.badge.isNotBlank()) {
                        val matchedShortcut = shortcuts.firstOrNull { it.trigger == candidate.badge }
                        val safeClip = if (!settings.incognitoMode &&
                            TextShortcutsRepository.hasDynamicVariables(candidate.text)
                        ) {
                            clipPrompter.refresh()?.text.orEmpty()
                        } else {
                            ""
                        }
                        val resolved = TextShortcutsRepository.resolveMacros(
                            template = candidate.text,
                            clipboardText = safeClip,
                        )
                        val shouldAppendSpace = matchedShortcut?.appendSpace ?: true
                        val inserted = if (shouldAppendSpace) "$resolved " else resolved
                        val originalTyped = if (rawMacroToken.isNotEmpty() && candidate.replaceLength == rawMacroToken.length) {
                            rawMacroToken
                        } else {
                            wordContext.second.ifEmpty { candidate.badge }
                        }
                        controller.replaceWordBeforeCursor(candidate.replaceLength, inserted)
                        lastMacroUndo = Triple(candidate.badge, originalTyped, inserted)
                        scope.launch { effectiveShortcutsRepo.recordUsed(candidate.badge) }
                        toastBanner = "${candidate.badge} → ${resolved.replace("\n", " ")}"
                    } else {
                        controller.replaceWordBeforeCursor(candidate.replaceLength, "${candidate.text} ")
                        if (canSaveHistory) {
                            scope.launch { effectivePredictionEngine.recordWord(candidate.text) }
                        }
                    }
                },
            )
                    }
                }
                KeyboardStrip.KEYBOARD -> wrapStrip(strip, stripIdx) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset(x = settings.keyboardHorizontalOffsetDp.dp),
                    ) {
        // Context-aware Emoji, Emoticon & Sticker predictions above QWERTY keys (with Recent 10 fallback)
        val isExprPrivate = sessionInfo.isPasswordField || sessionInfo.isIncognitoField || settings.incognitoMode
        val enabledExprCategories = remember(settings.enabledExpressionTabs) {
            settings.enabledExpressionTabs.mapNotNull { tabName ->
                com.example.expression.ExpressionCategory.entries.find { it.name == tabName }
            }.toSet()
        }
        val expressionPoolData = remember(expressionPackStates) {
            val installedIds = mutableSetOf<String>()
            val hiddenPackIds = mutableSetOf<String>()
            val pooled = mutableListOf<com.example.expression.ExpressionItem>()
            val seenIds = mutableSetOf<String>()
            expressionPackStates.forEach { state ->
                if (state.isHidden) {
                    hiddenPackIds.add(state.pack.id)
                } else {
                    state.pack.items.forEach { item ->
                        if (seenIds.add(item.id)) pooled.add(item)
                        if (state.isDownloaded || state.pack.isStarter || state.pack.isCustom) {
                            installedIds.add(item.id)
                        }
                    }
                }
            }
            com.example.expression.ExpressionPackCatalog.ALL_PACKS.forEach { pack ->
                if (pack.id !in hiddenPackIds) {
                    pack.items.forEach { item ->
                        if (seenIds.add(item.id)) pooled.add(item)
                        if (pack.isStarter) installedIds.add(item.id)
                    }
                }
            }
            pooled to installedIds
        }
        val recentExprIds = remember(recentQuickReplies) {
            recentQuickReplies.mapTo(mutableSetOf()) { it.id }
        }
        val contextualExprResult = if (
            activeMode == KeyboardMode.QWERTY &&
            settings.showContextualExpressions &&
            !isExprPrivate
        ) {
            remember(wordContext, expressionPoolData, recentExprIds, enabledExprCategories) {
                com.example.expression.ContextualExpressionPredictor.predict(
                    currentWord = wordContext.second,
                    previousWord = wordContext.first,
                    availableItems = expressionPoolData.first,
                    installedItemIds = expressionPoolData.second,
                    recentItemIds = recentExprIds,
                    enabledCategories = enabledExprCategories,
                    maxResults = 8,
                )
            }
        } else {
            com.example.expression.ContextualExpressionResult("", emptyList())
        }

        val handleExpressionBarClick: (com.example.expression.ExpressionItem, Boolean) -> Unit =
            { item, isContextual ->
                haptics.perform(KeyHapticCategory.EXPRESSION, settings)
                scope.launch {
                    if (canSaveHistory) {
                        effectiveExpressionRepo.recordUsed(item)
                    }
                    if (item.category == ExpressionCategory.STICKER || item.isCustomMedia) {
                        runCatching {
                            val file = effectiveExpressionRepo.resolveStickerFile(item)
                            val ok = controller.commitSticker(item, file)
                            toastBanner = if (ok) "Sent ${item.label}" else "Copied ${item.label}"
                        }
                    } else {
                        val prefixSpace = if (isContextual && wordContext.second.isNotEmpty()) " " else ""
                        controller.commitText("$prefixSpace${item.display}")
                    }
                }
            }

        if (activeMode == KeyboardMode.QWERTY && !sessionInfo.isPasswordField) {
            val showContextual = settings.showContextualExpressions && !isExprPrivate && !contextualExprResult.isEmpty
            val showRecents = settings.showRecentQuickBar && recentQuickReplies.isNotEmpty()
            AnimatedContent(
                targetState = when {
                    showContextual -> "ctx"
                    showRecents -> "recent"
                    else -> "none"
                },
                transitionSpec = { fadeIn(tween(110)) togetherWith fadeOut(tween(80)) },
                label = "expressionQuickStrip",
            ) { stripMode ->
                when (stripMode) {
                    "ctx" -> ContextualExpressionBar(
                        result = contextualExprResult,
                        onItemClick = { item -> handleExpressionBarClick(item, true) },
                        onOpenAll = {
                            haptics.perform(KeyHapticCategory.ACTIONS, settings)
                            activeMode = KeyboardMode.EMOJI
                        },
                    )
                    "recent" -> RecentQuickReplyBar(
                        recentItems = recentQuickReplies,
                        onItemClick = { item -> handleExpressionBarClick(item, false) },
                        onOpenAll = {
                            haptics.perform(KeyHapticCategory.ACTIONS, settings)
                            activeMode = KeyboardMode.EMOJI
                        },
                    )
                    else -> Unit
                }
            }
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
            transitionSpec = {
                (fadeIn(tween(110)) + scaleIn(initialScale = 0.985f, animationSpec = tween(110))) togetherWith
                    fadeOut(tween(80))
            },
            label = "keyboardModeContent",
        ) { mode ->
            when (mode) {
                KeyboardMode.QWERTY -> QwertyKeyboardPanel(
                    controller = controller,
                    settings = settings,
                    sessionInfo = sessionInfo,
                    shortcuts = shortcuts,
                    autoCorrectRules = autoCorrectRules,
                    learnedWords = learnedWords,
                    onWordCommitted = { word ->
                        lastAutoCorrection = null
                        lastMacroUndo = null
                        if (canSaveHistory) {
                            scope.launch { effectivePredictionEngine.recordWord(word) }
                        }
                    },
                    onAutoCorrected = { original, corrected ->
                        lastMacroUndo = null
                        lastAutoCorrection = original to corrected
                    },
                    onShortcutExpanded = { trigger, expanded ->
                        lastAutoCorrection = null
                        toastBanner = "$trigger → ${expanded.replace("\n", " ")}"
                        scope.launch { effectiveShortcutsRepo.recordUsed(trigger) }
                    },
                    onMacroExpanded = { trigger, originalTyped, insertedText ->
                        lastAutoCorrection = null
                        lastMacroUndo = Triple(trigger, originalTyped, insertedText)
                    },
                    onResolveClipboard = {
                        if (sessionInfo.isPasswordField || sessionInfo.isIncognitoField || settings.incognitoMode) {
                            ""
                        } else {
                            clipPrompter.refresh()?.text.orEmpty()
                        }
                    },
                    onStylusDetected = {
                        if (!sessionInfo.isPasswordField) {
                            activeMode = KeyboardMode.HANDWRITING
                        }
                    },
                    onOpenTrackpad = { activeMode = KeyboardMode.TRACKPAD },
                    onOpenEmoji = { activeMode = KeyboardMode.EMOJI },
                    onOpenVoice = {
                        if (!sessionInfo.isPasswordField) {
                            autoStartVoice = true
                            activeMode = KeyboardMode.VOICE
                        }
                    },
                    onEnterEditMode = {
                        if (!sessionInfo.isPasswordField) {
                            isEditMode = true
                            selectedEditPart = EditModePart.KEYBOARD
                            pinchReadout = null
                            toastBanner = null
                        }
                    },
                    isEditMode = isEditMode,
                    onSwipeGesture = { _, action ->
                        val isPrivate = sessionInfo.isPasswordField
                        when (action) {
                            SwipeGestureAction.NONE, SwipeGestureAction.TOGGLE_CAPS -> Unit
                            SwipeGestureAction.DELETE_WORD -> {
                                haptics.perform(KeyHapticCategory.BACKSPACE, settings)
                                controller.deleteLastWord()
                            }
                            SwipeGestureAction.CLEAR_LINE -> {
                                haptics.perform(KeyHapticCategory.BACKSPACE, settings)
                                controller.clearCurrentLine()
                                toastBanner = context.getString(R.string.gesture_toast_cleared_line)
                            }
                            SwipeGestureAction.MINIMIZE_ISLAND -> {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                manualSurface = KeyboardSurfaceMode.MINI_PILL
                            }
                            SwipeGestureAction.COMPACT_BAR -> if (!isPrivate) {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                manualSurface = KeyboardSurfaceMode.COMPACT_BAR
                            }
                            SwipeGestureAction.CURSOR_WORD_LEFT -> {
                                haptics.perform(KeyHapticCategory.TRACKPAD_TICK, settings)
                                controller.moveCursorByWord(-1, extendSelection = false)
                            }
                            SwipeGestureAction.CURSOR_WORD_RIGHT -> {
                                haptics.perform(KeyHapticCategory.TRACKPAD_TICK, settings)
                                controller.moveCursorByWord(1, extendSelection = false)
                            }
                            SwipeGestureAction.QUICK_PASTE -> if (!isPrivate) {
                                quickPasteClipboard()
                            }
                            SwipeGestureAction.UNDO -> {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                controller.performContextAction(EditContextAction.UNDO)
                            }
                            SwipeGestureAction.OPEN_VOICE -> if (!isPrivate) {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                autoStartVoice = true
                                activeMode = KeyboardMode.VOICE
                            }
                            SwipeGestureAction.OPEN_MATH -> if (!isPrivate) {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                activeMode = KeyboardMode.MATH
                            }
                            SwipeGestureAction.OPEN_SCAN -> if (!isPrivate) {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                activeMode = KeyboardMode.SCAN
                            }
                            SwipeGestureAction.OPEN_HISTORY -> if (!isPrivate) {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                activeMode = KeyboardMode.HISTORY
                            }
                            SwipeGestureAction.TOGGLE_ONE_HAND -> {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                val nextWidth = when (settings.keyboardWidthMode) {
                                    KeyboardWidthMode.FULL -> KeyboardWidthMode.ONE_HAND_LEFT
                                    KeyboardWidthMode.ONE_HAND_LEFT -> KeyboardWidthMode.ONE_HAND_RIGHT
                                    KeyboardWidthMode.ONE_HAND_RIGHT -> KeyboardWidthMode.FULL
                                }
                                scope.launch { fallbackSettingsRepo.setKeyboardWidthMode(nextWidth) }
                                toastBanner = nextWidth.label
                            }
                        }
                    },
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
                    autoStart = autoStartVoice,
                    onAutoStartConsumed = { autoStartVoice = false },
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
                    selectedOcrScript = settings.selectedOcrScript,
                )
                KeyboardMode.HISTORY -> ClipsHistoryPanel(
                    controller = controller,
                    clipboardVault = clipboardVault,
                    historyRepository = historyRepository,
                    clipboardHistoryEnabled = settings.clipboardHistoryEnabled,
                    canSaveHistory = canSaveHistory,
                    onToggleClipboardHistory = { enabled ->
                        if (onToggleClipboardHistory != null) {
                            onToggleClipboardHistory(enabled)
                        } else {
                            scope.launch {
                                fallbackSettingsRepo.setClipboardHistoryEnabled(enabled)
                            }
                        }
                    },
                    onClipPasted = {
                        clipPrompter.latestClip?.let { snap -> clipPrompter.markPasted(snap.signature) }
                    },
                    showDownloaderAction = settings.showClipsDownloaderAction,
                    showNoteAction = settings.showClipboardNoteAction,
                    autoSaveDownloadsToFolders = settings.autoSaveDownloadsToFolders,
                    totalVaultLimitMb = settings.totalVaultLimitMb,
                    shortcuts = shortcuts,
                    shortcutsRepository = effectiveShortcutsRepo,
                    isPrivateField = sessionInfo.isPasswordField || sessionInfo.isIncognitoField || settings.incognitoMode,
                    onResolveClipboard = {
                        if (sessionInfo.isPasswordField || sessionInfo.isIncognitoField || settings.incognitoMode) {
                            ""
                        } else {
                            clipPrompter.refresh()?.text.orEmpty()
                        }
                    },
                    onMacroInserted = { trigger, resolved ->
                        toastBanner = "$trigger → ${resolved.replace("\n", " ")}"
                    },
                )
            }
        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionPredictionBar(
    suggestions: List<SuggestionCandidate>,
    barHeight: Dp,
    activeLanguageBadge: String,
    undoCorrection: Pair<String, String>?,
    emptyLabel: String,
    onUndoCorrection: () -> Unit,
    onSelect: (SuggestionCandidate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    val visualStyle = LocalKeyboardVisualStyle.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .background(
                if (visualStyle.gradientEnabled) palette.toolbarBackground.copy(alpha = 0.35f)
                else palette.toolbarBackground.copy(alpha = 0.92f)
            )
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag("prediction_bar_persistent"),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (activeLanguageBadge.isNotBlank()) {
            Box(
                modifier = Modifier
                    .height((barHeight - 8.dp).coerceAtLeast(22.dp))
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.accent.copy(alpha = 0.14f))
                    .border(0.6.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp)
                    .testTag("prediction_lang_badge"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = activeLanguageBadge,
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent,
                    maxLines = 1,
                )
            }
        }
        if (undoCorrection != null) {
            Row(
                modifier = Modifier
                    .height((barHeight - 4.dp).coerceAtLeast(24.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.accentMath.copy(alpha = 0.2f))
                    .border(0.8.dp, palette.accentMath.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onUndoCorrection)
                    .padding(horizontal = 8.dp)
                    .testTag("prediction_undo_autocorrect"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "↺ ${undoCorrection.first}",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accentMath,
                    maxLines = 1,
                )
            }
        }
        if (suggestions.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = emptyLabel,
                    fontFamily = DisplayFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.keySubText.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            suggestions.forEach { candidate ->
                val isShortcut = candidate.kind == SuggestionKind.SHORTCUT
                val isAutocorrect = candidate.kind == SuggestionKind.AUTOCORRECT
                val isHighlight = candidate.isBestFix || isShortcut || isAutocorrect
                val bgColor = when {
                    isAutocorrect -> palette.accent.copy(alpha = 0.24f)
                    isShortcut -> palette.accent.copy(alpha = 0.18f)
                    isHighlight -> palette.keyPressed.copy(alpha = 0.7f)
                    else -> palette.keySpecial.copy(alpha = 0.72f)
                }
                val borderColor = when {
                    isAutocorrect -> palette.accent
                    isShortcut -> palette.accent.copy(alpha = 0.65f)
                    isHighlight -> palette.accent.copy(alpha = 0.45f)
                    else -> palette.border.copy(alpha = 0.35f)
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height((barHeight - 4.dp).coerceAtLeast(24.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .background(bgColor)
                        .border(
                            width = if (isAutocorrect) 1.2.dp else if (isHighlight) 0.9.dp else 0.5.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(8.dp),
                        )
                        .clickable { onSelect(candidate) }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("prediction_chip_${candidate.kind.name.lowercase()}"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isShortcut && candidate.badge.isNotBlank()) {
                        Text(
                            text = "${candidate.badge}→ ",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.accent,
                            maxLines = 1,
                        )
                    } else if (isAutocorrect) {
                        Text(
                            text = "✓ ",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.accent,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = candidate.text,
                        fontFamily = if (visualStyle.isCustomActive) visualStyle.fontFamily else DisplayFontFamily,
                        fontSize = 12.sp,
                        letterSpacing = visualStyle.letterSpacingSp.sp,
                        fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Medium,
                        color = if (isAutocorrect || isShortcut) palette.accent else palette.keyText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ClipboardPrompterSlot(
    snapshot: ClipboardSnapshot?,
    visible: Boolean,
    barHeight: Dp,
    onPaste: () -> Unit,
    onDismiss: (String) -> Unit,
) {
    AnimatedVisibility(visible = visible) {
        snapshot?.let { clip ->
            ClipboardMiniPrompterBar(
                snapshot = clip,
                barHeight = barHeight,
                onPaste = onPaste,
                onDismiss = { onDismiss(clip.signature) },
            )
        }
    }
}

@Composable
private fun ModeToolbarItem(
    mode: KeyboardMode,
    icon: ImageVector,
    active: Boolean,
    barHeight: Dp,
    iconSize: Dp,
    isMath: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    val activeColor = if (isMath) palette.accentMath else palette.accent
    Row(
        modifier = Modifier
            .height((barHeight - 4.dp).coerceAtLeast(32.dp))
            .widthIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) activeColor.copy(alpha = 0.18f) else palette.toolbarBackground)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp)
            .testTag("ime_mode_${mode.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = mode.label,
            tint = if (active) activeColor else palette.keySubText,
            modifier = Modifier.size(iconSize),
        )
        if (active) {
            Text(
                text = mode.label,
                fontFamily = DisplayFontFamily,
                fontSize = (iconSize.value * 0.66f).coerceIn(10f, 14f).sp,
                fontWeight = FontWeight.SemiBold,
                color = activeColor,
            )
        }
    }
}

@Composable
private fun ToolbarIconAction(
    icon: ImageVector,
    contentDescription: String,
    tint: androidx.compose.ui.graphics.Color,
    barHeight: Dp,
    iconSize: Dp,
    testTag: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height((barHeight - 4.dp).coerceAtLeast(32.dp))
            .widthIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}
