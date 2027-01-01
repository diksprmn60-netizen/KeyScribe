package com.example.ime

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
import com.example.data.ToolbarTool
import com.example.text.SuggestionCandidate
import com.example.text.SuggestionKind
import com.example.text.TextPredictionEngine
import com.example.text.TextShortcutsRepository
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
    val effectiveShortcutsRepo = remember(shortcutsRepository, context) {
        shortcutsRepository ?: TextShortcutsRepository(context)
    }
    val effectivePredictionEngine = remember(predictionEngine, context) {
        predictionEngine ?: TextPredictionEngine(context)
    }
    val shortcuts by effectiveShortcutsRepo.shortcutsFlow.collectAsState(
        initial = TextShortcutsRepository.STARTER_SHORTCUTS
    )
    val learnedWords by effectivePredictionEngine.learnedWordsFlow.collectAsState(
        initial = emptyMap()
    )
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

    val aiRepository = remember(context) {
        UserApiKeyStore.initialize(context)
        KeyScribeAiRepository()
    }
    val clipPrompter = rememberClipboardPrompterState(
        context = context,
        isPasswordField = sessionInfo.isPasswordField,
    )
    val handwritingRecognizer = remember { HandwritingRecognizer() }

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

    val effectiveBottomInset = bottomNavPaddingDp + settings.bottomExtraGapDp.dp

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
            modifier = modifier.padding(bottom = effectiveBottomInset),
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
        .padding(bottom = effectiveBottomInset)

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

        // Top Mode Toolbar Strip (dynamically resized by toolbarHeightDp & toolbarIconSizeDp)
        val toolbarHeight = settings.toolbarHeightDp.coerceIn(36, 64).dp
        val toolbarIconSize = settings.toolbarIconSizeDp.coerceIn(14, 26).dp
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

        val visibleClip = clipPrompter.visibleClip(sessionInfo.isPasswordField)
        val showPrompter = settings.showClipboardPrompter &&
            visibleClip != null &&
            activeMode == KeyboardMode.QWERTY
        if (settings.clipboardPrompterPosition == ClipboardPrompterPosition.BELOW_TOOLBAR) {
            ClipboardPrompterSlot(
                snapshot = visibleClip,
                visible = showPrompter,
                barHeight = settings.predictionBarHeightDp.coerceIn(32, 46).dp,
                onPaste = { quickPasteClipboard() },
                onDismiss = { signature ->
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    clipPrompter.dismiss(signature)
                },
            )
        }

        // Offline Text Prediction & Smart Shortcut Expansion Strip
        val showPredictions = settings.showPredictionBar &&
            activeMode == KeyboardMode.QWERTY &&
            !sessionInfo.isPasswordField &&
            !sessionInfo.isIncognitoField
        if (showPredictions) {
            val suggestions = remember(wordContext, shortcuts, learnedWords) {
                TextPredictionEngine.suggest(
                    currentWord = wordContext.second,
                    previousWord = wordContext.first,
                    shortcuts = shortcuts,
                    learnedWords = learnedWords,
                    maxResults = 4,
                )
            }
            if (suggestions.isNotEmpty()) {
                SuggestionPredictionBar(
                    suggestions = suggestions,
                    barHeight = settings.predictionBarHeightDp.coerceIn(28, 48).dp,
                    onSelect = { candidate ->
                        haptics.perform(KeyHapticCategory.ACTIONS, settings)
                        controller.replaceWordBeforeCursor(candidate.replaceLength, "${candidate.text} ")
                        if (candidate.kind == SuggestionKind.SHORTCUT && candidate.badge.isNotBlank()) {
                            toastBanner = "${candidate.badge} → ${candidate.text}"
                        } else if (canSaveHistory) {
                            scope.launch { effectivePredictionEngine.recordWord(candidate.text) }
                        }
                    },
                )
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

        if (settings.clipboardPrompterPosition == ClipboardPrompterPosition.ABOVE_KEYS) {
            ClipboardPrompterSlot(
                snapshot = visibleClip,
                visible = showPrompter,
                barHeight = settings.predictionBarHeightDp.coerceIn(32, 46).dp,
                onPaste = { quickPasteClipboard() },
                onDismiss = { signature ->
                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                    clipPrompter.dismiss(signature)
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
                    onWordCommitted = { word ->
                        if (canSaveHistory) {
                            scope.launch { effectivePredictionEngine.recordWord(word) }
                        }
                    },
                    onShortcutExpanded = { trigger, expanded ->
                        toastBanner = "$trigger → $expanded"
                    },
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
                    clipboardHistoryEnabled = settings.clipboardHistoryEnabled,
                    onToggleClipboardHistory = { enabled ->
                        if (onToggleClipboardHistory != null) {
                            onToggleClipboardHistory(enabled)
                        } else {
                            scope.launch {
                                com.example.data.SettingsRepository(context).setClipboardHistoryEnabled(enabled)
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
                )
            }
        }
    }
}

@Composable
private fun SuggestionPredictionBar(
    suggestions: List<SuggestionCandidate>,
    barHeight: Dp,
    onSelect: (SuggestionCandidate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .background(palette.toolbarBackground.copy(alpha = 0.92f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        suggestions.forEach { candidate ->
            val isShortcut = candidate.kind == SuggestionKind.SHORTCUT
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height((barHeight - 4.dp).coerceAtLeast(24.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isShortcut) palette.accent.copy(alpha = 0.18f) else palette.keySpecial.copy(alpha = 0.72f)
                    )
                    .border(
                        width = if (isShortcut) 0.9.dp else 0.5.dp,
                        color = if (isShortcut) palette.accent.copy(alpha = 0.65f) else palette.border.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(8.dp),
                    )
                    .clickable { onSelect(candidate) }
                    .padding(horizontal = 8.dp, vertical = 2.dp)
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
                }
                Text(
                    text = candidate.text,
                    fontFamily = DisplayFontFamily,
                    fontSize = 12.sp,
                    fontWeight = if (isShortcut) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isShortcut) palette.accent else palette.keyText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
