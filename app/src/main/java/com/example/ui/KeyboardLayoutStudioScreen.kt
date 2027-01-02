package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPasteGo
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ScreenLockLandscape
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.KeyboardSettings
import com.example.data.KeyboardStrip
import com.example.data.KeyboardStripOrder
import com.example.data.LandscapeLayoutMode
import com.example.data.OrientationLayoutProfile
import com.example.data.SettingsRepository
import com.example.data.activeLayoutFor
import com.example.data.appStr
import com.example.ime.EditModePart
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class LayoutStudioTab(val key: String, val fallback: String) {
    GEOMETRY("studio_tab_geometry", "Geometry"),
    BARS("studio_tab_bars", "Bars & Text"),
    POSITION("studio_tab_position", "Position"),
    ORDER("studio_tab_order", "Strip Order"),
}

/**
 * Adaptive interactive Keyboard Layout Studio.
 * - Portrait & Landscape maintain independent saved [OrientationLayoutProfile]s in DataStore.
 * - Supports top-edge drag up/down to resize key height, two-finger pinch to scale the active
 *   part, drag-and-drop strip reordering, and precision sliders.
 * - Switches automatically between stacked (portrait/compact) and side-by-side (landscape/wide).
 */
@Composable
fun KeyboardLayoutStudioScreen(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var previewLandscape by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(LayoutStudioTab.GEOMETRY) }
    var selectedPart by remember { mutableStateOf(EditModePart.KEYBOARD) }
    var gestureReadout by remember { mutableStateOf<String?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    val activeProfile = settings.activeLayoutFor(previewLandscape)

    fun saveProfile(next: OrientationLayoutProfile) {
        val clamped = next.clamped(previewLandscape)
        scope.launch {
            settingsRepository.saveOrientationProfile(previewLandscape, clamped)
        }
    }

    val copiedNotice = appStr("studio_copy_port_to_land", "Copied Portrait → Landscape")
    val landscapeLabel = appStr("studio_orientation_landscape", "Landscape")
    val portraitLabel = appStr("studio_orientation_portrait", "Portrait")

    val orientationHeader: @Composable () -> Unit = {
        StudioOrientationHeader(
            previewLandscape = previewLandscape,
            statusNotice = statusNotice,
            onSelectOrientation = { isLand ->
                previewLandscape = isLand
                gestureReadout = null
                statusNotice = null
            },
            onCopyPortraitToLandscape = {
                scope.launch {
                    settingsRepository.copyPortraitLayoutToLandscape(settings)
                    previewLandscape = true
                    statusNotice = copiedNotice
                }
            },
            onResetActive = {
                scope.launch {
                    settingsRepository.resetOrientationLayout(previewLandscape)
                    gestureReadout = null
                    val label = if (previewLandscape) landscapeLabel else portraitLabel
                    statusNotice = "Reset $label profile"
                }
            },
        )
    }

    val previewCanvas: @Composable (Modifier) -> Unit = { canvasModifier ->
        StudioInteractivePreviewCard(
            settings = settings,
            profile = activeProfile,
            isLandscape = previewLandscape,
            selectedPart = selectedPart,
            gestureReadout = gestureReadout,
            onSelectPart = {
                selectedPart = it
                gestureReadout = null
            },
            onUpdateProfile = { next, readout ->
                gestureReadout = readout
                saveProfile(next)
            },
            onUpdateBottomGap = { nextGap, readout ->
                gestureReadout = readout
                scope.launch {
                    if (previewLandscape) {
                        settingsRepository.setLandscapeBottomExtraGapDp(nextGap)
                    } else {
                        settingsRepository.setBottomExtraGapDp(nextGap)
                    }
                }
            },
            modifier = canvasModifier,
        )
    }

    val controlsPanel: @Composable (Modifier) -> Unit = { panelModifier ->
        Column(
            modifier = panelModifier,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LayoutStudioTabStrip(
                activeTab = activeTab,
                onSelectTab = { activeTab = it },
            )
            StudioControlContent(
                activeTab = activeTab,
                settings = settings,
                profile = activeProfile,
                isLandscape = previewLandscape,
                onUpdateProfile = ::saveProfile,
                onUpdateBold = { bold -> scope.launch { settingsRepository.setKeyFontBold(bold) } },
                onUpdateLandscapeMode = { mode ->
                    scope.launch { settingsRepository.setLandscapeLayoutMode(mode) }
                },
                onUpdateBottomGap = { gap ->
                    scope.launch {
                        if (previewLandscape) {
                            settingsRepository.setLandscapeBottomExtraGapDp(gap)
                        } else {
                            settingsRepository.setBottomExtraGapDp(gap)
                        }
                    }
                },
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("keyboard_layout_studio_screen"),
    ) {
        val sideBySide = maxWidth >= 680.dp
        if (sideBySide) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                orientationHeader()
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1.05f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        previewCanvas(Modifier.fillMaxWidth())
                    }
                    Column(
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        controlsPanel(Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                orientationHeader()
                previewCanvas(Modifier.fillMaxWidth())
                controlsPanel(Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun StudioOrientationHeader(
    previewLandscape: Boolean,
    statusNotice: String?,
    onSelectOrientation: (Boolean) -> Unit,
    onCopyPortraitToLandscape: () -> Unit,
    onResetActive: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceVariant)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OrientationSwitchChip(
                    label = appStr("studio_orientation_portrait", "Portrait"),
                    icon = Icons.Filled.ScreenLockPortrait,
                    selected = !previewLandscape,
                    onClick = { onSelectOrientation(false) },
                    testTag = "studio_orientation_portrait",
                    modifier = Modifier.weight(1f),
                )
                OrientationSwitchChip(
                    label = appStr("studio_orientation_landscape", "Landscape"),
                    icon = Icons.Filled.ScreenLockLandscape,
                    selected = previewLandscape,
                    onClick = { onSelectOrientation(true) },
                    testTag = "studio_orientation_landscape",
                    modifier = Modifier.weight(1f),
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.primaryContainer)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = appStr("studio_saved_badge", "Independent Profile"),
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onPrimaryContainer,
                    maxLines = 1,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onCopyPortraitToLandscape,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("studio_copy_portrait_to_landscape"),
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = appStr("studio_copy_port_to_land", "Copy Portrait → Landscape"),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onResetActive,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("studio_reset_orientation"),
            ) {
                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = appStr("studio_reset_orientation", "Reset Active"),
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
        }

        if (!statusNotice.isNullOrBlank()) {
            Text(
                text = statusNotice,
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = colors.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.primaryContainer.copy(alpha = 0.65f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun OrientationSwitchChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.surfaceVariant,
        animationSpec = tween(160),
        label = "studioOrientBg",
    )
    Row(
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.onPrimary else colors.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun StudioInteractivePreviewCard(
    settings: KeyboardSettings,
    profile: OrientationLayoutProfile,
    isLandscape: Boolean,
    selectedPart: EditModePart,
    gestureReadout: String?,
    onSelectPart: (EditModePart) -> Unit,
    onUpdateProfile: (OrientationLayoutProfile, String) -> Unit,
    onUpdateBottomGap: (Int, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val palette = LocalKeyboardPalette.current
    val density = LocalDensity.current

    val latestProfile by rememberUpdatedState(profile)
    val latestIsLandscape by rememberUpdatedState(isLandscape)
    val latestSelectedPart by rememberUpdatedState(selectedPart)
    val latestBottomGap by rememberUpdatedState(
        if (isLandscape) settings.landscapeBottomExtraGapDp else settings.bottomExtraGapDp
    )
    var dragAccumPx by remember { mutableFloatStateOf(0f) }

    val scale = if (isLandscape) 0.62f else 0.54f
    val previewToolbarH = (profile.toolbarHeightDp * scale).coerceIn(20f, 44f).dp
    val previewStripH = (profile.predictionBarHeightDp * scale).coerceIn(18f, 36f).dp
    val previewKeyH = (profile.keyHeightDp * scale).coerceIn(18f, 46f).dp
    val previewBottomH = (previewKeyH * (profile.bottomRowScalePercent / 100f)).coerceIn(20.dp, 52.dp)
    val previewKeyGap = (profile.keyGapDp * 0.75f).coerceAtLeast(1.5f).dp
    val previewRowGap = (profile.keyRowGapDp * 0.75f).coerceAtLeast(1.5f).dp
    val previewRadius = (profile.keyCornerRadiusDp * 0.68f).dp
    val previewFontSp = (profile.keyFontSizeSp * 0.6f).coerceIn(8.5f, 15f).sp
    val previewTbIcon = (profile.toolbarIconSizeDp * 0.75f).coerceIn(10f, 22f).dp
    val previewKeyIcon = (profile.keyIconSizeDp * 0.68f).coerceIn(10f, 18f).dp
    val keyWeight = if (settings.keyFontBold) FontWeight.Bold else FontWeight.Medium
    val keyShape = RoundedCornerShape(previewRadius)
    val isSplit = isLandscape && settings.landscapeLayoutMode == LandscapeLayoutMode.SPLIT

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(16.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Gesture hint / live readout pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = gestureReadout
                    ?: appStr("studio_drag_height_hint", "Drag handle up/down to resize keys · Pinch preview to scale"),
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = if (gestureReadout != null) colors.primary else colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${profile.keyHeightDp}dp · ${profile.keyboardWidthPercent}%",
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
            )
        }

        // Interactive keyboard frame with top drag handle + two-finger pinch
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.trayBackground)
                .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ ->
                        if (abs(zoom - 1f) < 0.015f) return@detectTransformGestures
                        val p = latestProfile
                        val land = latestIsLandscape
                        when (latestSelectedPart) {
                            EditModePart.KEYBOARD -> {
                                val minKey = if (land) 24 else 32
                                val maxKey = if (land) 58 else 80
                                val nextKeyH = (p.keyHeightDp * zoom).roundToInt().coerceIn(minKey, maxKey)
                                val nextW = (p.keyboardWidthPercent * (1f + (zoom - 1f) * 0.45f))
                                    .roundToInt()
                                    .coerceIn(65, 100)
                                onUpdateProfile(
                                    p.copy(keyHeightDp = nextKeyH, keyboardWidthPercent = nextW),
                                    "Pinch · Keys ${nextKeyH}dp · Width $nextW%",
                                )
                            }
                            EditModePart.TOOLBAR -> {
                                val nextTb = (p.toolbarHeightDp * zoom).roundToInt().coerceIn(26, 76)
                                onUpdateProfile(p.copy(toolbarHeightDp = nextTb), "Pinch · Toolbar ${nextTb}dp")
                            }
                            EditModePart.PREDICTION -> {
                                val nextPred = (p.predictionBarHeightDp * zoom).roundToInt().coerceIn(24, 64)
                                onUpdateProfile(
                                    p.copy(predictionBarHeightDp = nextPred),
                                    "Pinch · Predict/Paste ${nextPred}dp",
                                )
                            }
                            EditModePart.ICONS -> {
                                val nextTbIcon = (p.toolbarIconSizeDp * zoom).roundToInt().coerceIn(12, 32)
                                val nextKeyIcon = (p.keyIconSizeDp * zoom).roundToInt().coerceIn(13, 28)
                                onUpdateProfile(
                                    p.copy(toolbarIconSizeDp = nextTbIcon, keyIconSizeDp = nextKeyIcon),
                                    "Pinch · BarIcon ${nextTbIcon}dp · KeyIcon ${nextKeyIcon}dp",
                                )
                            }
                            EditModePart.POSITION -> {
                                val delta = ((zoom - 1f) * 30f).roundToInt()
                                if (delta != 0) {
                                    val nextGap = (latestBottomGap + delta).coerceIn(0, 50)
                                    onUpdateBottomGap(
                                        nextGap,
                                        "Pinch · ${if (land) "Land" else "Port"} gap ${nextGap}dp",
                                    )
                                }
                            }
                        }
                    }
                }
                .padding(bottom = (profile.verticalOffsetDp * 0.4f).dp)
                .testTag("studio_interactive_preview"),
        ) {
            // Top-edge drag up/down resize handle
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .background(palette.accent.copy(alpha = 0.14f))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { dragAccumPx = 0f },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragAccumPx += dragAmount.y
                                val stepPx = with(density) { 4.dp.toPx() }.coerceAtLeast(6f)
                                if (abs(dragAccumPx) >= stepPx) {
                                    val steps = (-dragAccumPx / stepPx).toInt()
                                    if (steps != 0) {
                                        dragAccumPx += steps * stepPx
                                        val p = latestProfile
                                        val land = latestIsLandscape
                                        val minKey = if (land) 24 else 32
                                        val maxKey = if (land) 58 else 80
                                        val nextH = (p.keyHeightDp + steps).coerceIn(minKey, maxKey)
                                        if (nextH != p.keyHeightDp) {
                                            onUpdateProfile(
                                                p.copy(keyHeightDp = nextH),
                                                "Drag · Key Height ${nextH}dp",
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    }
                    .testTag("studio_height_drag_handle"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DragHandle,
                        contentDescription = "Drag up or down to resize keyboard height",
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "${profile.keyHeightDp}dp",
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.accent,
                    )
                }
            }

            // Render live strip stack matching active orientation's stripOrder
            profile.stripOrder.forEach { strip ->
                when (strip) {
                    KeyboardStrip.PREDICTION -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(previewStripH)
                                .background(palette.toolbarBackground.copy(alpha = 0.72f))
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "EN·ID",
                                fontFamily = MonoFontFamily,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                            )
                            listOf("hello", "thanks", "ya").forEachIndexed { idx, w ->
                                Text(
                                    text = w,
                                    fontSize = 9.5.sp,
                                    fontWeight = if (idx == 1) FontWeight.Bold else FontWeight.Normal,
                                    color = if (idx == 1) palette.accent else palette.keyText.copy(alpha = 0.85f),
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.SentimentSatisfiedAlt,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                    KeyboardStrip.PROMPTER -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(previewStripH)
                                .background(palette.toolbarBackground.copy(alpha = 0.9f))
                                .border(0.4.dp, palette.border.copy(alpha = 0.45f))
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPasteGo,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "Copied snippet · Tap to paste",
                                fontFamily = DisplayFontFamily,
                                fontSize = 9.sp,
                                color = palette.keySubText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "DRAWER",
                                fontFamily = MonoFontFamily,
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                            )
                        }
                    }
                    KeyboardStrip.TOOLBAR -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(previewToolbarH)
                                .background(palette.toolbarBackground)
                                .border(0.4.dp, palette.border.copy(alpha = 0.4f))
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            listOf(
                                Icons.Filled.Keyboard,
                                Icons.Filled.SentimentSatisfiedAlt,
                                Icons.Filled.ContentPasteGo,
                                Icons.Filled.Mic,
                                Icons.Filled.Settings,
                            ).forEachIndexed { idx, icon ->
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (idx == 0) palette.accent else palette.keySubText,
                                    modifier = Modifier.size(previewTbIcon),
                                )
                            }
                        }
                    }
                    KeyboardStrip.KEYBOARD -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(profile.keyboardWidthPercent / 100f)
                                .align(Alignment.CenterHorizontally)
                                .offset(x = (profile.horizontalOffsetDp * 0.45f).dp)
                                .padding(horizontal = 6.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(previewRowGap),
                        ) {
                            if (profile.showNumberRow) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(previewKeyGap),
                                ) {
                                    ("1234567890").forEach { d ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height((previewKeyH * 0.72f).coerceAtLeast(13.dp))
                                                .clip(keyShape)
                                                .background(palette.keySpecial),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = d.toString(),
                                                fontSize = (previewFontSp.value * 0.8f).sp,
                                                fontWeight = keyWeight,
                                                color = palette.keySubText,
                                            )
                                        }
                                    }
                                }
                            }
                            StudioPreviewKeyRow(
                                left = listOf("Q", "W", "E", "R", "T"),
                                right = listOf("Y", "U", "I", "O", "P"),
                                keyHeight = previewKeyH,
                                keyGap = previewKeyGap,
                                keyShape = keyShape,
                                fontSize = previewFontSp,
                                fontWeight = keyWeight,
                                splitCenter = isSplit,
                            )
                            StudioPreviewKeyRow(
                                left = listOf("A", "S", "D", "F"),
                                right = listOf("G", "H", "J", "K", "L"),
                                keyHeight = previewKeyH,
                                keyGap = previewKeyGap,
                                keyShape = keyShape,
                                fontSize = previewFontSp,
                                fontWeight = keyWeight,
                                splitCenter = isSplit,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(previewKeyGap),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .height(previewBottomH)
                                        .clip(keyShape)
                                        .background(palette.keySpecial),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "?123",
                                        fontSize = (previewFontSp.value * 0.8f).sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.keyText,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(3.8f)
                                        .height(previewBottomH)
                                        .clip(keyShape)
                                        .background(palette.keyNormal)
                                        .border(0.5.dp, palette.border, keyShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (isLandscape) "EN · ID" else "KeyScribe",
                                        fontSize = 8.5.sp,
                                        color = palette.keySubText,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .height(previewBottomH)
                                        .clip(keyShape)
                                        .background(palette.keySpecial),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                                        contentDescription = null,
                                        tint = palette.keyText,
                                        modifier = Modifier.size(previewKeyIcon),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1.25f)
                                        .height(previewBottomH)
                                        .clip(keyShape)
                                        .background(palette.accent),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                                        contentDescription = null,
                                        tint = palette.trayBackground,
                                        modifier = Modifier.size(previewKeyIcon),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Pinch target selector pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Pinch:",
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = colors.onSurfaceVariant,
            )
            EditModePart.entries.forEach { part ->
                val selected = selectedPart == part
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(32.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) colors.primary else colors.surfaceVariant)
                        .border(
                            1.dp,
                            if (selected) colors.primary else colors.outlineVariant,
                            RoundedCornerShape(999.dp),
                        )
                        .clickable { onSelectPart(part) }
                        .padding(horizontal = 10.dp)
                        .testTag("studio_pinch_target_${part.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = part.label,
                        fontFamily = DisplayFontFamily,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioPreviewKeyRow(
    left: List<String>,
    right: List<String>,
    keyHeight: androidx.compose.ui.unit.Dp,
    keyGap: androidx.compose.ui.unit.Dp,
    keyShape: RoundedCornerShape,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight,
    splitCenter: Boolean,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(keyGap),
    ) {
        left.forEach { label ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(keyHeight)
                    .clip(keyShape)
                    .background(palette.keyNormal),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = fontSize, fontWeight = fontWeight, color = palette.keyText)
            }
        }
        if (splitCenter) Spacer(modifier = Modifier.weight(0.9f))
        right.forEach { label ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(keyHeight)
                    .clip(keyShape)
                    .background(palette.keyNormal),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = fontSize, fontWeight = fontWeight, color = palette.keyText)
            }
        }
    }
}

@Composable
private fun LayoutStudioTabStrip(
    activeTab: LayoutStudioTab,
    onSelectTab: (LayoutStudioTab) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LayoutStudioTab.entries.forEach { tab ->
            val selected = tab == activeTab
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
                    .border(
                        1.dp,
                        if (selected) colors.primary else colors.outlineVariant,
                        RoundedCornerShape(10.dp),
                    )
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 12.dp)
                    .testTag("studio_tab_${tab.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = appStr(tab.key, tab.fallback),
                    fontFamily = DisplayFontFamily,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun StudioControlContent(
    activeTab: LayoutStudioTab,
    settings: KeyboardSettings,
    profile: OrientationLayoutProfile,
    isLandscape: Boolean,
    onUpdateProfile: (OrientationLayoutProfile) -> Unit,
    onUpdateBold: (Boolean) -> Unit,
    onUpdateLandscapeMode: (LandscapeLayoutMode) -> Unit,
    onUpdateBottomGap: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (activeTab) {
            LayoutStudioTab.GEOMETRY -> {
                StudioSliderRow(
                    label = "Key height",
                    value = profile.keyHeightDp,
                    range = if (isLandscape) 24..58 else 32..80,
                    unit = "dp",
                    testTag = "studio_slider_key_height",
                    onChange = { onUpdateProfile(profile.copy(keyHeightDp = it)) },
                )
                StudioSliderRow(
                    label = "Keyboard width",
                    value = profile.keyboardWidthPercent,
                    range = 65..100,
                    unit = "%",
                    testTag = "studio_slider_width",
                    onChange = { onUpdateProfile(profile.copy(keyboardWidthPercent = it)) },
                )
                StudioSliderRow(
                    label = "Bottom row scale",
                    value = profile.bottomRowScalePercent,
                    range = 85..125,
                    unit = "%",
                    testTag = "studio_slider_bottom_scale",
                    onChange = { onUpdateProfile(profile.copy(bottomRowScalePercent = it)) },
                )
                StudioSliderRow(
                    label = "Key horizontal gap",
                    value = profile.keyGapDp,
                    range = 1..12,
                    unit = "dp",
                    testTag = "studio_slider_key_gap",
                    onChange = { onUpdateProfile(profile.copy(keyGapDp = it)) },
                )
                StudioSliderRow(
                    label = "Row vertical gap",
                    value = profile.keyRowGapDp,
                    range = 1..12,
                    unit = "dp",
                    testTag = "studio_slider_row_gap",
                    onChange = { onUpdateProfile(profile.copy(keyRowGapDp = it)) },
                )
                StudioSliderRow(
                    label = "Corner radius",
                    value = profile.keyCornerRadiusDp,
                    range = 4..16,
                    unit = "dp",
                    testTag = "studio_slider_radius",
                    onChange = { onUpdateProfile(profile.copy(keyCornerRadiusDp = it)) },
                )
                ToggleRow(
                    title = "Show number row",
                    subtitle = if (isLandscape) {
                        "Folds 1–0 into Q–P corners when off"
                    } else {
                        "Dedicated 1–0 row above QWERTY"
                    },
                    checked = profile.showNumberRow,
                    onCheckedChange = { onUpdateProfile(profile.copy(showNumberRow = it)) },
                )
                if (isLandscape) {
                    Text(
                        text = appStr("landscape_layout_label", "Landscape Keyboard Layout"),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurface,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LandscapeLayoutMode.entries.forEach { mode ->
                            val key = when (mode) {
                                LandscapeLayoutMode.COMPACT_FULL -> "landscape_mode_compact_full"
                                LandscapeLayoutMode.SPLIT -> "landscape_mode_split"
                                LandscapeLayoutMode.FOLLOW_PORTRAIT -> "landscape_mode_follow"
                            }
                            OptionChip(
                                label = appStr(key, mode.label),
                                selected = settings.landscapeLayoutMode == mode,
                                onClick = { onUpdateLandscapeMode(mode) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("studio_landscape_mode_${mode.name.lowercase()}"),
                            )
                        }
                    }
                }
            }
            LayoutStudioTab.BARS -> {
                StudioSliderRow(
                    label = "Toolbar height",
                    value = profile.toolbarHeightDp,
                    range = 26..76,
                    unit = "dp",
                    testTag = "studio_slider_toolbar_h",
                    onChange = { onUpdateProfile(profile.copy(toolbarHeightDp = it)) },
                )
                StudioSliderRow(
                    label = "Toolbar icon size",
                    value = profile.toolbarIconSizeDp,
                    range = 12..32,
                    unit = "dp",
                    testTag = "studio_slider_toolbar_icon",
                    onChange = { onUpdateProfile(profile.copy(toolbarIconSizeDp = it)) },
                )
                StudioSliderRow(
                    label = "Prediction & paste height",
                    value = profile.predictionBarHeightDp,
                    range = 24..64,
                    unit = "dp",
                    testTag = "studio_slider_predict_h",
                    onChange = { onUpdateProfile(profile.copy(predictionBarHeightDp = it)) },
                )
                StudioSliderRow(
                    label = "Key font size",
                    value = profile.keyFontSizeSp,
                    range = 12..26,
                    unit = "sp",
                    testTag = "studio_slider_font",
                    onChange = { onUpdateProfile(profile.copy(keyFontSizeSp = it)) },
                )
                StudioSliderRow(
                    label = "Key icon size",
                    value = profile.keyIconSizeDp,
                    range = 13..28,
                    unit = "dp",
                    testTag = "studio_slider_key_icon",
                    onChange = { onUpdateProfile(profile.copy(keyIconSizeDp = it)) },
                )
                ToggleRow(
                    title = "Bold key labels",
                    subtitle = "High-contrast bold characters across all layouts",
                    checked = settings.keyFontBold,
                    onCheckedChange = onUpdateBold,
                )
            }
            LayoutStudioTab.POSITION -> {
                StudioSliderRow(
                    label = "Horizontal shift (X)",
                    value = profile.horizontalOffsetDp,
                    range = -48..48,
                    unit = "dp",
                    testTag = "studio_slider_offset_x",
                    onChange = { onUpdateProfile(profile.copy(horizontalOffsetDp = it)) },
                )
                StudioSliderRow(
                    label = "Vertical lift (Y)",
                    value = profile.verticalOffsetDp,
                    range = 0..40,
                    unit = "dp",
                    testTag = "studio_slider_offset_y",
                    onChange = { onUpdateProfile(profile.copy(verticalOffsetDp = it)) },
                )
                val gapVal = if (isLandscape) settings.landscapeBottomExtraGapDp else settings.bottomExtraGapDp
                StudioSliderRow(
                    label = if (isLandscape) "Landscape bottom gap" else "Portrait bottom gap",
                    value = gapVal,
                    range = 0..50,
                    unit = "dp",
                    testTag = "studio_slider_bottom_gap",
                    onChange = onUpdateBottomGap,
                )
            }
            LayoutStudioTab.ORDER -> {
                StudioStripReorderList(
                    stripOrder = profile.stripOrder,
                    onChangeOrder = { nextOrder ->
                        onUpdateProfile(profile.copy(stripOrder = nextOrder))
                    },
                )
            }
        }
    }
}

@Composable
private fun StudioStripReorderList(
    stripOrder: List<KeyboardStrip>,
    onChangeOrder: (List<KeyboardStrip>) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val latestOrder by rememberUpdatedState(stripOrder)
    var draggingStrip by remember { mutableStateOf<KeyboardStrip?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowHeightPx = with(LocalDensity.current) { 54.dp.toPx() }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Drag handles or use arrows to arrange strips top → bottom.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        stripOrder.forEachIndexed { idx, strip ->
            val isDragging = draggingStrip == strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 10f else 0f)
                    .offset { IntOffset(0, if (isDragging) dragOffsetY.roundToInt() else 0) }
                    .graphicsLayer {
                        if (isDragging) {
                            scaleX = 1.02f
                            scaleY = 1.02f
                            alpha = 0.94f
                        }
                    }
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isDragging) colors.primaryContainer else colors.surfaceVariant)
                    .border(
                        width = if (isDragging) 1.5.dp else 1.dp,
                        color = if (isDragging) colors.primary else colors.outlineVariant,
                        shape = RoundedCornerShape(12.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("studio_strip_row_${strip.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .pointerInput(strip) {
                            detectDragGestures(
                                onDragStart = {
                                    draggingStrip = strip
                                    dragOffsetY = 0f
                                },
                                onDragEnd = {
                                    draggingStrip = null
                                    dragOffsetY = 0f
                                },
                                onDragCancel = {
                                    draggingStrip = null
                                    dragOffsetY = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY += dragAmount.y
                                    val order = latestOrder
                                    val cur = order.indexOf(strip)
                                    if (cur < 0) return@detectDragGestures
                                    if (dragOffsetY < -rowHeightPx * 0.55f && cur > 0) {
                                        val next = KeyboardStripOrder.swap(order, cur, cur - 1)
                                        dragOffsetY += rowHeightPx
                                        onChangeOrder(next)
                                    } else if (dragOffsetY > rowHeightPx * 0.55f && cur < order.lastIndex) {
                                        val next = KeyboardStripOrder.swap(order, cur, cur + 1)
                                        dragOffsetY -= rowHeightPx
                                        onChangeOrder(next)
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.DragIndicator,
                        contentDescription = "Drag to reorder ${strip.label}",
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = "${idx + 1}. ${strip.label}",
                    fontFamily = DisplayFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surface)
                        .clickable(enabled = idx > 0) {
                            onChangeOrder(KeyboardStripOrder.moveBy(stripOrder, strip, -1))
                        }
                        .testTag("studio_strip_up_${strip.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = "Move ${strip.label} up",
                        tint = if (idx > 0) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surface)
                        .clickable(enabled = idx < stripOrder.lastIndex) {
                            onChangeOrder(KeyboardStripOrder.moveBy(stripOrder, strip, 1))
                        }
                        .testTag("studio_strip_down_${strip.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Move ${strip.label} down",
                        tint = if (idx < stripOrder.lastIndex) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioSliderRow(
    label: String,
    value: Int,
    range: IntRange,
    unit: String,
    testTag: String,
    onChange: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
            )
            Text(
                text = "$value $unit",
                fontFamily = MonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary,
            )
        }
        Slider(
            value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
            onValueChange = { onChange(it.roundToInt().coerceIn(range)) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            modifier = Modifier.testTag(testTag),
        )
    }
}
