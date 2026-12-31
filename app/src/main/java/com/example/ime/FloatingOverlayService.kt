package com.example.ime

import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ImeBridgeEvent
import com.example.data.ImeEventBus
import com.example.data.MiniWindowTool
import com.example.data.SettingsRepository
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.KeyScribeTheme
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val TAG = "FloatingOverlay"

/**
 * Optional draggable SYSTEM_ALERT_WINDOW mini-window showing live voice
 * transcribing, math results, and one-tap screen capture above other apps.
 * Strictly opt-in and auto-closes if permission is revoked or dismissed.
 */
class FloatingOverlayService : Service() {

    private val lifecycleOwner = ImeLifecycleOwner()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var windowManager: WindowManager? = null
    private var overlayView: AbstractComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private lateinit var settingsRepository: SettingsRepository

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        lifecycleOwner.onCreate()
        lifecycleOwner.onStart()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            ImeEventBus.emit(
                ImeBridgeEvent.BridgeError("Enable 'Display over other apps' in Settings to use the floating mini-window.")
            )
            stopSelf()
            return START_NOT_STICKY
        }

        if (overlayView == null) {
            attachOverlay()
        }
        ImeEventBus.updateMiniWindow { it.copy(isOverlayActive = true) }
        return START_STICKY
    }

    private fun attachOverlay() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val metrics = resources.displayMetrics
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
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (metrics.widthPixels * 0.1f).roundToInt()
            y = (metrics.heightPixels * 0.22f).roundToInt()
        }
        layoutParams = params

        val view = object : AbstractComposeView(this) {
            @Composable
            override fun Content() {
                KeyScribeTheme(darkTheme = true) {
                    FloatingMiniCard(
                        onDrag = { dx, dy ->
                            val p = this@FloatingOverlayService.layoutParams ?: return@FloatingMiniCard
                            p.x = (p.x + dx.roundToInt()).coerceIn(0, (metrics.widthPixels - 120).coerceAtLeast(0))
                            p.y = (p.y + dy.roundToInt()).coerceIn(48, (metrics.heightPixels - 160).coerceAtLeast(48))
                            runCatching { wm.updateViewLayout(this, p) }
                        },
                        onSnapEdge = {
                            val p = this@FloatingOverlayService.layoutParams ?: return@FloatingMiniCard
                            val snapRight = p.x + 120 > metrics.widthPixels / 2
                            p.x = if (snapRight) (metrics.widthPixels - 280).coerceAtLeast(16) else 16
                            runCatching { wm.updateViewLayout(this, p) }
                            serviceScope.launch {
                                settingsRepository.setOverlayPosition(
                                    xFraction = p.x.toFloat() / metrics.widthPixels.coerceAtLeast(1),
                                    yFraction = p.y.toFloat() / metrics.heightPixels.coerceAtLeast(1),
                                )
                            }
                        },
                        onCopy = { text ->
                            val cb = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cb?.setPrimaryClip(ClipData.newPlainText("KeyScribe", text))
                        },
                        onInsert = { text ->
                            ImeEventBus.emit(ImeBridgeEvent.PendingInsertFromApp(text))
                        },
                        onCaptureScreen = {
                            TrampolineActivity.start(this@FloatingOverlayService, TrampolineActivity.ACTION_CAPTURE_SCREEN)
                        },
                        onClose = { stopSelf() },
                    )
                }
            }
        }
        lifecycleOwner.attachTo(view)
        overlayView = view
        try {
            wm.addView(view, params)
        } catch (e: Exception) {
            Log.e(TAG, "Failed attaching overlay window", e)
            overlayView = null
            stopSelf()
        }
    }

    override fun onDestroy() {
        ImeEventBus.updateMiniWindow { it.copy(isOverlayActive = false) }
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
        const val ACTION_STOP = "com.example.action.OVERLAY_STOP"

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, FloatingOverlayService::class.java).apply { action = ACTION_START }
            context.startService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingOverlayService::class.java))
        }
    }
}

@Composable
private fun FloatingMiniCard(
    onDrag: (Float, Float) -> Unit,
    onSnapEdge: () -> Unit,
    onCopy: (String) -> Unit,
    onInsert: (String) -> Unit,
    onCaptureScreen: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    val state by ImeEventBus.miniWindowState.collectAsState()
    var collapsed by remember { mutableStateOf(false) }

    val dragMod = Modifier.pointerInput(Unit) {
        detectDragGestures(
            onDragEnd = { onSnapEdge() },
            onDragCancel = { onSnapEdge() },
            onDrag = { change, dragAmount ->
                change.consume()
                onDrag(dragAmount.x, dragAmount.y)
            },
        )
    }

    if (collapsed) {
        Row(
            modifier = dragMod
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(palette.toolbarBackground.copy(alpha = 0.94f))
                .border(1.25.dp, palette.accent.copy(alpha = 0.8f), RoundedCornerShape(24.dp))
                .clickable { collapsed = false }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (state.isListening) palette.accentVoice else palette.accent)
            )
            Text(
                text = if (state.isListening) "LIVE" else state.activeTool.label.uppercase(),
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = palette.keyText,
            )
            Icon(
                Icons.Filled.OpenInFull,
                contentDescription = "Expand mini window",
                tint = palette.accent,
                modifier = Modifier.size(16.dp),
            )
        }
    } else {
        Column(
            modifier = dragMod
                .widthIn(min = 240.dp, max = 300.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(palette.trayBackground.copy(alpha = 0.96f))
                .border(1.dp, palette.accent.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                    Text(
                        text = "${state.activeTool.label} · ${state.voiceLanguageTag}",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = palette.keySubText,
                    )
                }
                Row {
                    IconButton(onClick = { collapsed = true }) {
                        Icon(
                            Icons.Filled.UnfoldLess,
                            contentDescription = "Collapse overlay",
                            tint = palette.keySubText,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Close overlay",
                            tint = palette.keySubText,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // Mini live waveform when listening
            if (state.isListening) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(0.4f, 0.7f, 1f, 0.65f, 0.9f, 0.5f, 0.8f).forEach { w ->
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .width(3.dp)
                                .height((5f + 14f * w * state.rmsLevel.coerceAtLeast(0.2f)).dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(palette.accentVoice)
                        )
                    }
                }
            }

            val displayText = when {
                state.mathAnswer.isNotBlank() && state.activeTool == MiniWindowTool.MATH ->
                    "${state.mathEquation}\n= ${state.mathAnswer}"
                state.partialText.isNotBlank() -> state.partialText
                state.finalText.isNotBlank() -> state.finalText
                state.errorMessage != null -> state.errorMessage.orEmpty()
                else -> state.statusMessage
            }

            Text(
                text = displayText,
                fontFamily = if (state.activeTool == MiniWindowTool.MATH) MonoFontFamily else DisplayFontFamily,
                fontSize = 12.sp,
                color = palette.keyText,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.canvasBg)
                    .padding(8.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OverlayMiniChip("Capture", onCaptureScreen, modifier = Modifier.weight(1f))
                val copyVal = when {
                    state.mathAnswer.isNotBlank() && state.activeTool == MiniWindowTool.MATH -> state.mathAnswer
                    state.partialText.isNotBlank() -> state.partialText
                    else -> state.finalText
                }
                if (copyVal.isNotBlank()) {
                    OverlayMiniChip("Copy", { onCopy(copyVal) })
                    OverlayMiniChip("Insert", { onInsert(copyVal) }, highlight = true)
                }
            }
        }
    }
}

@Composable
private fun OverlayMiniChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlight) palette.accent else palette.keySpecial)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) androidx.compose.ui.graphics.Color(0xFF04131D) else palette.keyText,
        )
    }
}
