package com.example.ime

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.KeyboardSettings
import com.example.data.MiniWindowState
import com.example.data.MiniWindowTool
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlin.math.abs
import kotlin.math.roundToInt

enum class NotchDockState {
    DOCKED,
    DETACHING,
    FLOATING,
}

data class FlingLandingResult(
    val targetX: Int,
    val targetY: Int,
    val shouldDock: Boolean,
)

object NotchPhysics {
    const val PULL_BREAKAWAY_PX = 108f
    const val SNAP_ZONE_HEIGHT_PX = 140
    const val SNAP_ZONE_HALF_WIDTH_PX = 210
    const val SCREEN_EDGE_MARGIN_PX = 16

    fun computeNotchAnchorX(
        screenWidthPx: Int,
        cutoutCenterX: Int,
        viewWidthPx: Int,
    ): Int {
        val safeCenter = if (cutoutCenterX > 0) cutoutCenterX else screenWidthPx / 2
        val maxLeft = (screenWidthPx - viewWidthPx).coerceAtLeast(0)
        return (safeCenter - viewWidthPx / 2).coerceIn(0, maxLeft)
    }

    fun computePullDetachmentProgress(
        dragDeltaYPx: Float,
        thresholdPx: Float = PULL_BREAKAWAY_PX,
    ): Float {
        if (thresholdPx <= 0f) return 1f
        return (dragDeltaYPx.coerceAtLeast(0f) / thresholdPx).coerceIn(0f, 1f)
    }

    fun shouldSnapBackToNotch(
        windowX: Int,
        windowY: Int,
        viewWidthPx: Int,
        screenWidthPx: Int,
        cutoutCenterX: Int,
        snapBandHeightPx: Int = SNAP_ZONE_HEIGHT_PX,
    ): Boolean {
        val targetCenter = if (cutoutCenterX > 0) cutoutCenterX else screenWidthPx / 2
        val currentCenter = windowX + viewWidthPx / 2
        return windowY <= snapBandHeightPx &&
            abs(currentCenter - targetCenter) <= SNAP_ZONE_HALF_WIDTH_PX
    }

    fun resolveFlingTarget(
        startX: Int,
        startY: Int,
        velocityX: Float,
        velocityY: Float,
        viewWidthPx: Int,
        viewHeightPx: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
        cutoutCenterX: Int,
    ): FlingLandingResult {
        // Simple exponential fling inertia approximation
        val projectedX = startX + (velocityX * 0.18f).roundToInt()
        val projectedY = startY + (velocityY * 0.18f).roundToInt()
        val minX = SCREEN_EDGE_MARGIN_PX
        val maxX = (screenWidthPx - viewWidthPx - SCREEN_EDGE_MARGIN_PX).coerceAtLeast(minX)
        val minY = 24
        val maxY = (screenHeightPx - viewHeightPx - 48).coerceAtLeast(minY)

        val clampedX = projectedX.coerceIn(minX, maxX)
        val clampedY = projectedY.coerceIn(minY, maxY)

        val flungUpwardToTop = velocityY < -900f && clampedY <= SNAP_ZONE_HEIGHT_PX * 2
        val insideSnapZone = shouldSnapBackToNotch(
            windowX = clampedX,
            windowY = clampedY,
            viewWidthPx = viewWidthPx,
            screenWidthPx = screenWidthPx,
            cutoutCenterX = cutoutCenterX,
        )

        return if (flungUpwardToTop || insideSnapZone) {
            FlingLandingResult(
                targetX = computeNotchAnchorX(screenWidthPx, cutoutCenterX, viewWidthPx),
                targetY = 0,
                shouldDock = true,
            )
        } else {
            FlingLandingResult(
                targetX = clampedX,
                targetY = clampedY,
                shouldDock = false,
            )
        }
    }
}

/**
 * Custom Dynamic Island / Windows-notch silhouette:
 * - When [dockProgress] = 1f: flush top edge with smooth concave top ears blending into the
 *   phone bezel and rounded lower corners.
 * - When [dockProgress] = 0f: smooth floating pill/card with rounded corners on all 4 sides.
 */
class DynamicIslandNotchShape(
    private val dockProgress: Float,
    private val earWidthDp: Dp = 14.dp,
    private val bottomCornerDp: Dp = 22.dp,
    private val floatingCornerDp: Dp = 24.dp,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        val dock = dockProgress.coerceIn(0f, 1f)
        val earW = with(density) { earWidthDp.toPx() } * dock
        val bottomR = with(density) { bottomCornerDp.toPx() }
            .coerceAtMost(h * 0.5f)
            .coerceAtMost((w - earW * 2f).coerceAtLeast(4f) * 0.48f)
        val topR = with(density) { floatingCornerDp.toPx() } * (1f - dock)

        val path = Path().apply {
            if (dock > 0.05f && earW >= 1f) {
                // Top-left concave bezel ear sweeping inward & downward into rounded bottom-left
                moveTo(0f, 0f)
                lineTo(w, 0f)
                // Right concave ear arc from (w, 0) curving down to (w - earW, earW)
                quadraticTo(w - earW, 0f, w - earW, earW.coerceAtMost(h * 0.45f))
                val rightBodyX = w - earW
                lineTo(rightBodyX, (h - bottomR).coerceAtLeast(earW))
                arcTo(
                    rect = Rect(
                        left = rightBodyX - bottomR * 2f,
                        top = h - bottomR * 2f,
                        right = rightBodyX,
                        bottom = h,
                    ),
                    startAngleDegrees = 0f,
                    sweepAngleDegrees = 90f,
                    forceMoveTo = false,
                )
                lineTo(earW + bottomR, h)
                arcTo(
                    rect = Rect(
                        left = earW,
                        top = h - bottomR * 2f,
                        right = earW + bottomR * 2f,
                        bottom = h,
                    ),
                    startAngleDegrees = 90f,
                    sweepAngleDegrees = 90f,
                    forceMoveTo = false,
                )
                lineTo(earW, earW.coerceAtMost(h * 0.45f))
                quadraticTo(earW, 0f, 0f, 0f)
                close()
            } else {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        rect = Rect(0f, 0f, w, h),
                        topLeft = androidx.compose.ui.geometry.CornerRadius(topR, topR),
                        topRight = androidx.compose.ui.geometry.CornerRadius(topR, topR),
                        bottomRight = androidx.compose.ui.geometry.CornerRadius(bottomR, bottomR),
                        bottomLeft = androidx.compose.ui.geometry.CornerRadius(bottomR, bottomR),
                    )
                )
            }
        }
        return Outline.Generic(path)
    }
}

data class DynamicIslandCallbacks(
    val onExpandKeyboard: () -> Unit = {},
    val onVoice: () -> Unit = {},
    val onMathSolver: () -> Unit = {},
    val onScan: () -> Unit = {},
    val onScreenshot: () -> Unit = {},
    val onTogglePin: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onCopy: (String) -> Unit = {},
    val onInsert: (String) -> Unit = {},
    val onDockTop: () -> Unit = {},
    val onClose: (() -> Unit)? = null,
    val quickToggles: NotchQuickToggleCallbacks = NotchQuickToggleCallbacks(),
)

@Composable
fun DynamicIslandNotchContent(
    state: MiniWindowState,
    dockState: NotchDockState,
    isExpanded: Boolean,
    reasonLabel: String,
    isPinnedOpen: Boolean,
    settings: KeyboardSettings = KeyboardSettings(),
    peripheralState: PeripheralState = PeripheralState(),
    isCustomApiKeyActive: Boolean = false,
    cutoutHeightDp: Dp = 28.dp,
    pullStretchDp: Dp = 0.dp,
    showDockPermissionAction: Boolean = false,
    onRequestDockPermission: (() -> Unit)? = null,
    onToggleExpand: () -> Unit,
    onDragStart: () -> Unit = {},
    onDragDelta: (dx: Float, dy: Float) -> Unit = { _, _ -> },
    onDragEnd: (vx: Float, vy: Float) -> Unit = { _, _ -> },
    callbacks: DynamicIslandCallbacks,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    var selectedTab by remember { mutableStateOf(NotchHudTab.ACTIONS) }
    val hudStatus = remember(settings, peripheralState, isCustomApiKeyActive) {
        buildNotchHudStatus(
            settings = settings,
            peripheralState = peripheralState,
            isCustomApiKeyActive = isCustomApiKeyActive,
        )
    }
    val dockProgress by animateFloatAsState(
        targetValue = if (dockState == NotchDockState.DOCKED) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "notchDockProgress",
    )
    val islandWidth by animateDpAsState(
        targetValue = when {
            isExpanded -> 348.dp
            state.isListening || state.mathAnswer.isNotBlank() || state.partialText.isNotBlank() -> 252.dp
            else -> 222.dp
        },
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
        label = "notchWidth",
    )
    val compactHeight = (cutoutHeightDp.coerceIn(26.dp, 40.dp) + 8.dp) + pullStretchDp.coerceIn(0.dp, 26.dp)
    val notchObsidian = Color(0xFF05070C)
    val hairlineColor by animateColorAsState(
        targetValue = when {
            state.isListening -> palette.accentVoice
            state.activeTool == MiniWindowTool.MATH && state.mathAnswer.isNotBlank() -> palette.accentMath
            isExpanded -> palette.accent
            else -> palette.accent.copy(alpha = 0.48f)
        },
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "notchHaloColor",
    )
    val notchShape = DynamicIslandNotchShape(dockProgress = dockProgress)

    val dragModifier = Modifier.pointerInput(isExpanded, dockState) {
        val tracker = VelocityTracker()
        detectDragGestures(
            onDragStart = {
                tracker.resetTracking()
                onDragStart()
            },
            onDragEnd = {
                val velocity = tracker.calculateVelocity()
                onDragEnd(velocity.x, velocity.y)
            },
            onDragCancel = {
                onDragEnd(0f, 0f)
            },
            onDrag = { change, dragAmount ->
                change.consume()
                tracker.addPosition(change.uptimeMillis, change.position)
                onDragDelta(dragAmount.x, dragAmount.y)
            },
        )
    }

    val statusPreview = when {
        state.activeTool == MiniWindowTool.MATH && state.mathAnswer.isNotBlank() ->
            "${state.mathEquation} = ${state.mathAnswer}"
        state.partialText.isNotBlank() -> state.partialText
        state.finalText.isNotBlank() -> state.finalText
        state.errorMessage != null -> state.errorMessage.orEmpty()
        hudStatus.isIncognito -> "Incognito · $reasonLabel"
        else -> "$reasonLabel · ${hudStatus.aiModeLabel}"
    }

    val actionValue = when {
        state.activeTool == MiniWindowTool.MATH && state.mathAnswer.isNotBlank() -> state.mathAnswer
        state.partialText.isNotBlank() -> state.partialText
        else -> state.finalText
    }

    Box(
        modifier = modifier
            .width(islandWidth)
            .clip(notchShape)
            .background(notchObsidian.copy(alpha = 0.96f))
            .border(1.dp, hairlineColor.copy(alpha = if (isExpanded) 0.72f else 0.42f), notchShape)
            .then(dragModifier)
            .padding(
                start = if (dockProgress > 0.4f) 18.dp else 12.dp,
                end = if (dockProgress > 0.4f) 18.dp else 12.dp,
                top = if (dockProgress > 0.4f) 4.dp else 8.dp,
                bottom = 8.dp,
            )
            .testTag("dynamic_island_notch"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Top / Idle Notch Strip flanking camera cutout zone
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = compactHeight)
                    .clickable(onClick = onToggleExpand)
                    .testTag("dynamic_island_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    PulsingStatusDot(
                        color = when {
                            state.isListening -> palette.accentVoice
                            hudStatus.isIncognito -> palette.accentMath
                            state.activeTool == MiniWindowTool.MATH -> palette.accentMath
                            else -> palette.accent
                        },
                        pulsing = state.isListening || state.isBusy,
                    )
                    Text(
                        text = "KeyScribe",
                        fontFamily = DisplayFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                    )
                    if (!isExpanded) {
                        Text(
                            text = statusPreview,
                            fontFamily = MonoFontFamily,
                            fontSize = 9.sp,
                            color = Color(0xFF94A3B8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }

                // Right cluster: live animated waveform + expand/collapse affordance
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DynamicIslandWaveform(
                        isListening = state.isListening,
                        rmsLevel = state.rmsLevel,
                        accentColor = if (state.activeTool == MiniWindowTool.MATH) palette.accentMath else palette.accentVoice,
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Filled.UnfoldLess else Icons.Filled.OpenInFull,
                            contentDescription = if (isExpanded) "Collapse notch" else "Expand Dynamic Island",
                            tint = palette.accent,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }

            // Expanded Desktop Notch HUD Hub
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(spring(dampingRatio = 0.76f, stiffness = 420f)) + fadeIn(tween(150)),
                exit = shrinkVertically(spring(dampingRatio = 0.85f, stiffness = 440f)) + fadeOut(tween(110)),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NotchStatusTelemetryStrip(hudStatus = hudStatus)

                    NotchHudTabBar(
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it },
                    )

                    AnimatedContent(
                        targetState = selectedTab,
                        label = "notchHudTabContent",
                    ) { tab ->
                        when (tab) {
                            NotchHudTab.ACTIONS -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    // Live status / waveform / dictation / math answer box
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFF101622))
                                            .border(0.6.dp, hairlineColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${state.activeTool.label} · ${state.voiceLanguageTag}",
                                                fontFamily = MonoFontFamily,
                                                fontSize = 9.sp,
                                                color = Color(0xFF94A3B8),
                                            )
                                            Text(
                                                text = statusPreview,
                                                fontFamily = if (state.activeTool == MiniWindowTool.MATH) MonoFontFamily else DisplayFontFamily,
                                                fontSize = 11.sp,
                                                color = Color.White,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (actionValue.isNotBlank()) {
                                            IslandMiniPill(
                                                label = "Copy",
                                                icon = Icons.Filled.ContentCopy,
                                                highlight = false,
                                                testTag = "island_copy",
                                                onClick = { callbacks.onCopy(actionValue) },
                                            )
                                            IslandMiniPill(
                                                label = "Insert",
                                                icon = null,
                                                highlight = true,
                                                testTag = "island_insert",
                                                onClick = { callbacks.onInsert(actionValue) },
                                            )
                                        }
                                    }

                                    // Primary 4-column action grid: Expand, Voice, Math Solver, Scan
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        IslandActionTile(
                                            icon = Icons.Filled.Keyboard,
                                            label = "Expand",
                                            tint = palette.accent,
                                            highlighted = true,
                                            testTag = "island_action_expand",
                                            onClick = callbacks.onExpandKeyboard,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IslandActionTile(
                                            icon = Icons.Filled.Mic,
                                            label = "Voice",
                                            tint = palette.accentVoice,
                                            highlighted = state.isListening,
                                            testTag = "island_action_voice",
                                            onClick = callbacks.onVoice,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IslandActionTile(
                                            icon = Icons.Filled.Functions,
                                            label = "Math",
                                            tint = palette.accentMath,
                                            highlighted = state.activeTool == MiniWindowTool.MATH,
                                            testTag = "island_action_math",
                                            onClick = callbacks.onMathSolver,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IslandActionTile(
                                            icon = Icons.Filled.DocumentScanner,
                                            label = "Scan",
                                            tint = Color(0xFF60A5FA),
                                            highlighted = false,
                                            testTag = "island_action_scan",
                                            onClick = callbacks.onScan,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }

                                    // Secondary row: Screenshot (SS), Pin, Settings, Dock Top / Close
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        IslandActionTile(
                                            icon = Icons.Filled.Screenshot,
                                            label = "SS",
                                            tint = Color(0xFFFBBF24),
                                            highlighted = state.activeTool == MiniWindowTool.CAPTURE,
                                            testTag = "island_action_ss",
                                            onClick = callbacks.onScreenshot,
                                            modifier = Modifier.width(68.dp),
                                        )
                                        IslandActionTile(
                                            icon = if (isPinnedOpen) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                            label = if (isPinnedOpen) "Pinned" else "Pin",
                                            tint = if (isPinnedOpen) palette.accentMath else Color(0xFFCBD5E1),
                                            highlighted = isPinnedOpen,
                                            testTag = "island_action_pin",
                                            onClick = callbacks.onTogglePin,
                                            modifier = Modifier.width(68.dp),
                                        )
                                        IslandActionTile(
                                            icon = Icons.Filled.Settings,
                                            label = "Setting",
                                            tint = Color(0xFFCBD5E1),
                                            highlighted = false,
                                            testTag = "island_action_settings",
                                            onClick = callbacks.onOpenSettings,
                                            modifier = Modifier.width(68.dp),
                                        )
                                        if (dockState != NotchDockState.DOCKED) {
                                            IslandActionTile(
                                                icon = Icons.Filled.VerticalAlignTop,
                                                label = "Dock Top",
                                                tint = palette.accent,
                                                highlighted = false,
                                                testTag = "island_action_dock_top",
                                                onClick = callbacks.onDockTop,
                                                modifier = Modifier.width(74.dp),
                                            )
                                        } else if (showDockPermissionAction && onRequestDockPermission != null) {
                                            IslandActionTile(
                                                icon = Icons.Filled.VerticalAlignTop,
                                                label = "Top Notch",
                                                tint = palette.accent,
                                                highlighted = true,
                                                testTag = "island_action_grant_overlay",
                                                onClick = onRequestDockPermission,
                                                modifier = Modifier.width(78.dp),
                                            )
                                        }
                                        if (callbacks.onClose != null) {
                                            Box(
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .height(48.dp)
                                                    .width(44.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color(0xFF161D2B))
                                                    .clickable(onClick = callbacks.onClose)
                                                    .testTag("island_action_close"),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = "Hide Dynamic Island",
                                                    tint = Color(0xFF94A3B8),
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            NotchHudTab.TOGGLES -> {
                                NotchQuickTogglesGrid(
                                    settings = settings,
                                    callbacks = callbacks.quickToggles,
                                )
                            }

                            NotchHudTab.STATUS -> {
                                NotchStatusMonitorPanel(
                                    state = state,
                                    settings = settings,
                                    peripheralState = peripheralState,
                                    hudStatus = hudStatus,
                                    dockState = dockState,
                                )
                            }
                        }
                    }

                    // Desktop notch pull-off handle indicator
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(34.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.24f)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PulsingStatusDot(
    color: Color,
    pulsing: Boolean,
) {
    val transition = rememberInfiniteTransition(label = "islandDotPulse")
    val pulse by transition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dotScale",
    )
    Box(
        modifier = Modifier
            .size(8.dp)
            .graphicsLayer {
                val s = if (pulsing) pulse else 1f
                scaleX = s
                scaleY = s
            }
            .clip(CircleShape)
            .background(color),
    )
}

@Composable
fun DynamicIslandWaveform(
    isListening: Boolean,
    rmsLevel: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "islandWave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "wavePhase",
    )
    val multipliers = listOf(0.45f, 0.9f, 0.65f, 1.0f, 0.5f)
    Row(
        modifier = modifier.height(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        multipliers.forEachIndexed { idx, base ->
            val factor = if (isListening) {
                val wave = if (idx % 2 == 0) phase else (1f - phase)
                (0.3f + 0.7f * rmsLevel.coerceIn(0.25f, 1f) * (0.4f + 0.6f * wave)) * base
            } else {
                0.22f + 0.14f * base
            }
            val barH by animateDpAsState(
                targetValue = (3f + 13f * factor).dp,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 450f),
                label = "waveBar$idx",
            )
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(barH)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (isListening) accentColor else accentColor.copy(alpha = 0.6f)),
            )
        }
    }
}

@Composable
private fun IslandActionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    highlighted: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalKeyboardPalette.current
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (highlighted) tint.copy(alpha = 0.18f) else Color(0xFF141B29)
            )
            .border(
                width = if (highlighted) 1.dp else 0.5.dp,
                color = if (highlighted) tint.copy(alpha = 0.7f) else palette.border.copy(alpha = 0.28f),
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun IslandMiniPill(
    label: String,
    icon: ImageVector?,
    highlight: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlight) palette.accent else Color(0xFF1E293B))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlight) Color(0xFF04131D) else Color.White,
                modifier = Modifier.size(12.dp),
            )
        }
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (highlight) Color(0xFF04131D) else Color.White,
        )
    }
}
