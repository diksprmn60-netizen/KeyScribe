package com.example.ime

import android.Manifest
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.ai.UserApiKeyStore
import com.example.data.ImeBridgeEvent
import com.example.data.ImeEventBus
import com.example.data.MiniWindowTool
import com.example.data.SettingsRepository
import com.example.scanner.ScanMode
import com.example.scanner.SmartScannerActivity
import com.example.ui.theme.KeyScribeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val TAG = "FloatingOverlay"

/**
 * Top camera-cutout Dynamic Island overlay service with smooth pull-off,
 * fling deceleration, and magnetic snap-back physics.
 * Provides instant access to Expand Keyboard, Voice, Math Solver, Scan,
 * Screenshot Capture (SS), Pin, and Settings over any app.
 */
class FloatingOverlayService : Service() {

    private val lifecycleOwner = ImeLifecycleOwner()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var windowManager: WindowManager? = null
    private var overlayView: AbstractComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private lateinit var settingsRepository: SettingsRepository
    private var peripheralMonitor: PeripheralMonitor? = null

    private var cutoutCenterXPx by mutableIntStateOf(0)
    private var cutoutHeightPx by mutableIntStateOf(0)
    private var startExpandedState by mutableStateOf(false)
    private var dockState by mutableStateOf(NotchDockState.DOCKED)
    private var pullAccumulatorY by mutableFloatStateOf(0f)
    private var overlayWidthPx by mutableIntStateOf(0)
    private var overlayHeightPx by mutableIntStateOf(0)
    private var windowAnimJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        UserApiKeyStore.initialize(this)
        peripheralMonitor = PeripheralMonitor(this).also { it.start() }
        lifecycleOwner.onCreate()
        lifecycleOwner.onStart()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START_EXPANDED -> startExpandedState = true
            ACTION_START_DOCKED -> {
                startExpandedState = false
                dockState = NotchDockState.DOCKED
            }
            else -> startExpandedState = true
        }

        if (!Settings.canDrawOverlays(this)) {
            ImeEventBus.emit(
                ImeBridgeEvent.BridgeError("Enable 'Display over other apps' in Settings to dock at the camera notch.")
            )
            stopSelf()
            return START_NOT_STICKY
        }

        if (overlayView == null) {
            attachOverlay()
        } else if (intent?.action == ACTION_START_DOCKED) {
            snapWindowToTopNotch()
        }
        ImeEventBus.updateMiniWindow { it.copy(isOverlayActive = true, isNotchDocked = true) }
        return START_STICKY
    }

    private fun readCutoutMetrics(view: AbstractComposeView? = overlayView) {
        val metrics = resources.displayMetrics
        val screenW = metrics.widthPixels.coerceAtLeast(720)
        var center = screenW / 2
        var topCutoutH = (28 * metrics.density).roundToInt()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val cutout = view?.rootWindowInsets?.displayCutout
                ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    runCatching { windowManager?.currentWindowMetrics?.windowInsets?.displayCutout }.getOrNull()
                } else {
                    null
                }
            if (cutout != null) {
                val topRect = cutout.boundingRectTop
                if (!topRect.isEmpty) {
                    center = topRect.centerX()
                    topCutoutH = topRect.height().coerceAtLeast(cutout.safeInsetTop)
                } else if (cutout.safeInsetTop > 0) {
                    topCutoutH = cutout.safeInsetTop
                }
            }
        }
        cutoutCenterXPx = center
        cutoutHeightPx = topCutoutH
    }

    private fun snapWindowToTopNotch() {
        val wm = windowManager ?: return
        val view = overlayView ?: return
        val p = layoutParams ?: return
        val metrics = resources.displayMetrics
        val widthEstimate = overlayWidthPx.takeIf { it > 0 } ?: (220 * metrics.density).roundToInt()
        val targetX = NotchPhysics.computeNotchAnchorX(metrics.widthPixels, cutoutCenterXPx, widthEstimate)
        animateWindowTo(view, wm, p, targetX, 0, dockOnFinish = true)
    }

    private fun animateWindowTo(
        view: AbstractComposeView,
        wm: WindowManager,
        params: WindowManager.LayoutParams,
        targetX: Int,
        targetY: Int,
        dockOnFinish: Boolean,
    ) {
        windowAnimJob?.cancel()
        windowAnimJob = serviceScope.launch {
            val anim = Animatable(IntOffset(params.x, params.y), IntOffset.VectorConverter)
            anim.animateTo(
                targetValue = IntOffset(targetX, targetY),
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ) {
                params.x = value.x
                params.y = value.y
                runCatching { wm.updateViewLayout(view, params) }
            }
            if (dockOnFinish) {
                dockState = NotchDockState.DOCKED
                pullAccumulatorY = 0f
                ImeEventBus.updateMiniWindow { it.copy(isNotchDocked = true) }
            } else {
                dockState = NotchDockState.FLOATING
                ImeEventBus.updateMiniWindow { it.copy(isNotchDocked = false) }
            }
        }
    }

    private fun attachOverlay() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val metrics = resources.displayMetrics
        readCutoutMetrics(null)
        val initialWidthPx = (220 * metrics.density).roundToInt()
        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            x = NotchPhysics.computeNotchAnchorX(metrics.widthPixels, cutoutCenterXPx, initialWidthPx)
            y = 0
        }
        layoutParams = params

        val view = object : AbstractComposeView(this) {
            override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
                readCutoutMetrics(this)
                if (dockState == NotchDockState.DOCKED) {
                    val p = this@FloatingOverlayService.layoutParams
                    if (p != null) {
                        val widthEstimate = overlayWidthPx.takeIf { it > 0 } ?: initialWidthPx
                        val targetX = NotchPhysics.computeNotchAnchorX(
                            metrics.widthPixels,
                            cutoutCenterXPx,
                            widthEstimate,
                        )
                        if (p.x != targetX || p.y != 0) {
                            p.x = targetX
                            p.y = 0
                            runCatching { wm.updateViewLayout(this, p) }
                        }
                    }
                }
                return super.onApplyWindowInsets(insets)
            }

            @Composable
            override fun Content() {
                val settings by settingsRepository.settingsFlow.collectAsState(initial = com.example.data.KeyboardSettings())
                val state by ImeEventBus.miniWindowState.collectAsState()
                val peripheralState by (peripheralMonitor?.state?.collectAsState() ?: remember { mutableStateOf(PeripheralState()) })
                val savedCustomKey by UserApiKeyStore.apiKeyFlow.collectAsState()
                val haptics = rememberKeyboardHapticController()
                var isExpanded by remember(startExpandedState) { mutableStateOf(startExpandedState) }
                val darkTheme = settings.themeMode != com.example.data.KeyboardThemeMode.LIGHT

                // Keep docked notch strictly centered on the camera cutout whenever width animates
                LaunchedEffect(overlayWidthPx, dockState, cutoutCenterXPx) {
                    if (dockState == NotchDockState.DOCKED && overlayWidthPx > 0) {
                        val p = this@FloatingOverlayService.layoutParams ?: return@LaunchedEffect
                        val targetView = overlayView ?: return@LaunchedEffect
                        val nextX = NotchPhysics.computeNotchAnchorX(
                            resources.displayMetrics.widthPixels,
                            cutoutCenterXPx,
                            overlayWidthPx,
                        )
                        if (p.x != nextX || p.y != 0) {
                            p.x = nextX
                            p.y = 0
                            runCatching { wm.updateViewLayout(targetView, p) }
                        }
                    }
                }

                val density = resources.displayMetrics.density.coerceAtLeast(1f)
                val cutoutDp = (cutoutHeightPx / density).dp
                val pullProgress = NotchPhysics.computePullDetachmentProgress(pullAccumulatorY)
                val stretchDp = if (dockState == NotchDockState.DETACHING) (16f * pullProgress).dp else 0.dp

                KeyScribeTheme(
                    darkTheme = darkTheme,
                    themePreset = settings.themePreset,
                    customTheme = settings.customTheme,
                ) {
                    DynamicIslandNotchContent(
                        state = state,
                        dockState = dockState,
                        isExpanded = isExpanded,
                        reasonLabel = if (dockState == NotchDockState.DOCKED) "Notch" else "Floating",
                        isPinnedOpen = state.isPinnedOpen,
                        settings = settings,
                        peripheralState = peripheralState,
                        isCustomApiKeyActive = !savedCustomKey.isNullOrBlank(),
                        cutoutHeightDp = cutoutDp,
                        pullStretchDp = stretchDp,
                        onToggleExpand = {
                            haptics.perform(KeyHapticCategory.ACTIONS, settings)
                            isExpanded = !isExpanded
                        },
                        onDragStart = {
                            windowAnimJob?.cancel()
                            if (dockState == NotchDockState.DOCKED) {
                                pullAccumulatorY = 0f
                            }
                        },
                        onDragDelta = { dx, dy ->
                            val p = this@FloatingOverlayService.layoutParams ?: return@DynamicIslandNotchContent
                            val m = resources.displayMetrics
                            if (dockState == NotchDockState.DOCKED || dockState == NotchDockState.DETACHING) {
                                pullAccumulatorY = (pullAccumulatorY + dy).coerceAtLeast(0f)
                                if (pullAccumulatorY >= NotchPhysics.PULL_BREAKAWAY_PX) {
                                    // Popped free from the top camera notch!
                                    haptics.perform(KeyHapticCategory.LONG_PRESS, settings)
                                    dockState = NotchDockState.FLOATING
                                    ImeEventBus.updateMiniWindow { it.copy(isNotchDocked = false) }
                                    p.x = (p.x + dx.roundToInt()).coerceIn(
                                        NotchPhysics.SCREEN_EDGE_MARGIN_PX,
                                        (m.widthPixels - overlayWidthPx - NotchPhysics.SCREEN_EDGE_MARGIN_PX).coerceAtLeast(0),
                                    )
                                    p.y = pullAccumulatorY.roundToInt().coerceAtLeast(48)
                                    pullAccumulatorY = 0f
                                    overlayView?.let { v -> runCatching { wm.updateViewLayout(v, p) } }
                                } else if (pullAccumulatorY > 12f) {
                                    dockState = NotchDockState.DETACHING
                                } else {
                                    dockState = NotchDockState.DOCKED
                                }
                            } else {
                                val maxX = (m.widthPixels - overlayWidthPx.coerceAtLeast(160) - NotchPhysics.SCREEN_EDGE_MARGIN_PX).coerceAtLeast(0)
                                val maxY = (m.heightPixels - overlayHeightPx.coerceAtLeast(80) - 36).coerceAtLeast(48)
                                p.x = (p.x + dx.roundToInt()).coerceIn(NotchPhysics.SCREEN_EDGE_MARGIN_PX, maxX)
                                p.y = (p.y + dy.roundToInt()).coerceIn(0, maxY)
                                overlayView?.let { v -> runCatching { wm.updateViewLayout(v, p) } }
                            }
                        },
                        onDragEnd = { vx, vy ->
                            val p = this@FloatingOverlayService.layoutParams ?: return@DynamicIslandNotchContent
                            val targetView = overlayView ?: return@DynamicIslandNotchContent
                            val m = resources.displayMetrics
                            if (dockState == NotchDockState.DETACHING) {
                                // Released before breakaway -> spring snap cleanly back to top notch
                                pullAccumulatorY = 0f
                                dockState = NotchDockState.DOCKED
                                snapWindowToTopNotch()
                                return@DynamicIslandNotchContent
                            }
                            if (dockState == NotchDockState.FLOATING) {
                                val landing = NotchPhysics.resolveFlingTarget(
                                    startX = p.x,
                                    startY = p.y,
                                    velocityX = vx,
                                    velocityY = vy,
                                    viewWidthPx = overlayWidthPx.coerceAtLeast((220 * density).roundToInt()),
                                    viewHeightPx = overlayHeightPx.coerceAtLeast((64 * density).roundToInt()),
                                    screenWidthPx = m.widthPixels,
                                    screenHeightPx = m.heightPixels,
                                    cutoutCenterX = cutoutCenterXPx,
                                )
                                if (landing.shouldDock) {
                                    haptics.perform(KeyHapticCategory.TRACKPAD_CLICK, settings)
                                }
                                animateWindowTo(
                                    view = targetView,
                                    wm = wm,
                                    params = p,
                                    targetX = landing.targetX,
                                    targetY = landing.targetY,
                                    dockOnFinish = landing.shouldDock,
                                )
                            }
                        },
                        callbacks = DynamicIslandCallbacks(
                            onExpandKeyboard = {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                ImeEventBus.emit(ImeBridgeEvent.RestoreKeyboardMode("QWERTY", collapseOverlay = true))
                                stopSelf()
                            },
                            onVoice = {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                val hasMic = ContextCompat.checkSelfPermission(
                                    this@FloatingOverlayService,
                                    Manifest.permission.RECORD_AUDIO,
                                ) == PackageManager.PERMISSION_GRANTED
                                ImeEventBus.updateMiniWindow {
                                    it.copy(
                                        activeTool = MiniWindowTool.VOICE,
                                        statusMessage = if (hasMic) "Opening Voice…" else "Requesting Mic…",
                                    )
                                }
                                if (hasMic) {
                                    ImeEventBus.emit(ImeBridgeEvent.RestoreKeyboardMode("VOICE", collapseOverlay = false))
                                } else {
                                    TrampolineActivity.start(
                                        this@FloatingOverlayService,
                                        TrampolineActivity.ACTION_REQUEST_AUDIO,
                                    )
                                }
                            },
                            onMathSolver = {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                ImeEventBus.updateMiniWindow {
                                    it.copy(activeTool = MiniWindowTool.MATH, statusMessage = "Opening Math Solver…")
                                }
                                ImeEventBus.emit(ImeBridgeEvent.RestoreKeyboardMode("MATH", collapseOverlay = false))
                            },
                            onScan = {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                SmartScannerActivity.start(this@FloatingOverlayService, ScanMode.OCR)
                            },
                            onScreenshot = {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                TrampolineActivity.start(
                                    this@FloatingOverlayService,
                                    TrampolineActivity.ACTION_CAPTURE_SCREEN,
                                )
                            },
                            onTogglePin = {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                val nextPin = !state.isPinnedOpen
                                ImeEventBus.updateMiniWindow { it.copy(isPinnedOpen = nextPin) }
                                ImeEventBus.emit(ImeBridgeEvent.ToggleKeyboardPinRequested)
                            },
                            onOpenSettings = {
                                haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                ImeEventBus.emit(ImeBridgeEvent.RequestOpenTab("SETTINGS"))
                                val intent = Intent(this@FloatingOverlayService, MainActivity::class.java).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                    putExtra("extra_start_tab", "SETTINGS")
                                }
                                startActivity(intent)
                            },
                            onCopy = { text ->
                                val cb = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cb?.setPrimaryClip(ClipData.newPlainText("KeyScribe", text))
                                ImeEventBus.updateMiniWindow { it.copy(statusMessage = "Copied") }
                            },
                            onInsert = { text ->
                                ImeEventBus.emit(ImeBridgeEvent.PendingInsertFromApp(text))
                            },
                            onDockTop = {
                                haptics.perform(KeyHapticCategory.TRACKPAD_CLICK, settings)
                                snapWindowToTopNotch()
                            },
                            onClose = { stopSelf() },
                            quickToggles = NotchQuickToggleCallbacks(
                                onToggleHaptics = {
                                    serviceScope.launch {
                                        val next = !settings.hapticsEnabled
                                        settingsRepository.setHapticsEnabled(next)
                                        ImeEventBus.updateMiniWindow {
                                            it.copy(statusMessage = if (next) "Haptics ON" else "Haptics OFF")
                                        }
                                    }
                                },
                                onToggleIncognito = {
                                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                    serviceScope.launch {
                                        val next = !settings.incognitoMode
                                        settingsRepository.setIncognitoMode(next)
                                        ImeEventBus.updateMiniWindow {
                                            it.copy(statusMessage = if (next) "Incognito ON" else "Incognito OFF")
                                        }
                                    }
                                },
                                onToggleOnlineAi = {
                                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                    serviceScope.launch {
                                        val next = !settings.onlineAiEnabled
                                        settingsRepository.setOnlineAiEnabled(next)
                                        ImeEventBus.updateMiniWindow {
                                            it.copy(statusMessage = if (next) "Online AI ON" else "Offline AI")
                                        }
                                    }
                                },
                                onToggleNumberRow = {
                                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                    serviceScope.launch {
                                        val next = !settings.showNumberRow
                                        settingsRepository.setShowNumberRow(next)
                                        ImeEventBus.updateMiniWindow {
                                            it.copy(statusMessage = if (next) "Num Row ON" else "Num Row OFF")
                                        }
                                    }
                                },
                                onToggleAutocorrect = {
                                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                    serviceScope.launch {
                                        val next = !settings.autocorrectEnabled
                                        settingsRepository.setAutocorrectEnabled(next)
                                        ImeEventBus.updateMiniWindow {
                                            it.copy(statusMessage = if (next) "Auto-Fix ON" else "Auto-Fix OFF")
                                        }
                                    }
                                },
                                onToggleSwipeGestures = {
                                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                    serviceScope.launch {
                                        val next = !settings.swipeGesturesEnabled
                                        settingsRepository.setSwipeGesturesEnabled(next)
                                        ImeEventBus.updateMiniWindow {
                                            it.copy(statusMessage = if (next) "Swipes ON" else "Swipes OFF")
                                        }
                                    }
                                },
                                onToggleClipboardHistory = {
                                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                    serviceScope.launch {
                                        val next = !settings.clipboardHistoryEnabled
                                        settingsRepository.setClipboardHistoryEnabled(next)
                                        ImeEventBus.updateMiniWindow {
                                            it.copy(statusMessage = if (next) "Clips ON" else "Clips Paused")
                                        }
                                    }
                                },
                                onCycleLayoutMode = {
                                    haptics.perform(KeyHapticCategory.ACTIONS, settings)
                                    serviceScope.launch {
                                        val next = nextKeyboardLayoutMode(settings.layoutMode)
                                        settingsRepository.setLayoutMode(next)
                                        ImeEventBus.updateMiniWindow {
                                            it.copy(statusMessage = "Layout: ${next.label}")
                                        }
                                    }
                                },
                            ),
                        ),
                        modifier = Modifier.onSizeChanged { size ->
                            overlayWidthPx = size.width
                            overlayHeightPx = size.height
                        },
                    )
                }
            }
        }
        lifecycleOwner.attachTo(view)
        overlayView = view
        try {
            wm.addView(view, params)
        } catch (e: Exception) {
            Log.e(TAG, "Failed attaching Dynamic Island overlay window", e)
            overlayView = null
            stopSelf()
        }
    }

    override fun onDestroy() {
        windowAnimJob?.cancel()
        peripheralMonitor?.stop()
        peripheralMonitor = null
        ImeEventBus.updateMiniWindow { it.copy(isOverlayActive = false, isNotchDocked = false) }
        overlayView?.let { v ->
            runCatching { windowManager?.removeView(v) }
        }
        overlayView = null
        lifecycleOwner.onStop()
        lifecycleOwner.onDestroy()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.action.OVERLAY_START"
        const val ACTION_START_DOCKED = "com.example.action.OVERLAY_START_DOCKED"
        const val ACTION_START_EXPANDED = "com.example.action.OVERLAY_START_EXPANDED"
        const val ACTION_STOP = "com.example.action.OVERLAY_STOP"

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, FloatingOverlayService::class.java).apply { action = ACTION_START }
            context.startService(intent)
        }

        fun startDocked(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, FloatingOverlayService::class.java).apply { action = ACTION_START_DOCKED }
            context.startService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingOverlayService::class.java))
        }
    }
}
