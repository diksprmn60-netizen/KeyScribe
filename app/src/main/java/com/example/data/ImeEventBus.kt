package com.example.data

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicReference

sealed interface ImeBridgeEvent {
    data class ScannedTextReady(
        val fullText: String,
        val blocks: List<String>,
        val pageCount: Int,
        val source: String,
    ) : ImeBridgeEvent

    data class ScanProcessingState(
        val isProcessing: Boolean,
        val message: String = "",
    ) : ImeBridgeEvent

    data class ScreenCaptureReady(
        val filePath: String,
        val width: Int,
        val height: Int,
        val isLikelySecureBlank: Boolean,
    ) : ImeBridgeEvent

    data class ClipboardItemImported(val item: ClipboardItemEntity) : ImeBridgeEvent
    data class AudioPermissionResult(val granted: Boolean) : ImeBridgeEvent
    data class BridgeError(val message: String) : ImeBridgeEvent
    data class PendingInsertFromApp(val text: String) : ImeBridgeEvent
    data class PendingRichPaste(val item: ClipboardItemEntity) : ImeBridgeEvent
    data class MathProcessTextRequested(val text: String) : ImeBridgeEvent
    data class RestoreKeyboardMode(
        val modeName: String = "QWERTY",
        val collapseOverlay: Boolean = true,
    ) : ImeBridgeEvent
    data object ToggleKeyboardPinRequested : ImeBridgeEvent
    data class RequestOpenTab(val tabName: String) : ImeBridgeEvent
}

enum class MiniWindowTool(val label: String) {
    VOICE("Voice"),
    TRANSCRIBE("Live"),
    MATH("Math"),
    CAPTURE("Screen"),
}

data class MiniWindowState(
    val isCompactBarVisible: Boolean = false,
    val isOverlayActive: Boolean = false,
    val isPinnedOpen: Boolean = false,
    val isNotchDocked: Boolean = true,
    val activeTool: MiniWindowTool = MiniWindowTool.VOICE,
    val voiceLanguageTag: String = "en-US",
    val isListening: Boolean = false,
    val rmsLevel: Float = 0f,
    val partialText: String = "",
    val finalText: String = "",
    val mathEquation: String = "",
    val mathAnswer: String = "",
    val mathSteps: List<String> = emptyList(),
    val captureFilePath: String = "",
    val captureIsBlankSecure: Boolean = false,
    val isBusy: Boolean = false,
    val statusMessage: String = "Ready",
    val errorMessage: String? = null,
)

/**
 * Shared process-wide bridge with replayable pending queue so events from
 * TrampolineActivity, ScreenCaptureService, or ShareReceiverActivity are never
 * dropped if Android recreates the IME view.
 */
object ImeEventBus {
    private val _events = MutableSharedFlow<ImeBridgeEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<ImeBridgeEvent> = _events.asSharedFlow()

    private val _lastScannedBlocks = MutableStateFlow<List<String>>(emptyList())
    val lastScannedBlocks: StateFlow<List<String>> = _lastScannedBlocks.asStateFlow()

    private val _lastScannedFullText = MutableStateFlow("")
    val lastScannedFullText: StateFlow<String> = _lastScannedFullText.asStateFlow()

    private val _lastScanPageCount = MutableStateFlow(0)
    val lastScanPageCount: StateFlow<Int> = _lastScanPageCount.asStateFlow()

    private val _lastScanSource = MutableStateFlow("")
    val lastScanSource: StateFlow<String> = _lastScanSource.asStateFlow()

    private val _isScanProcessing = MutableStateFlow(false)
    val isScanProcessing: StateFlow<Boolean> = _isScanProcessing.asStateFlow()

    private val _scanStatusMessage = MutableStateFlow("")
    val scanStatusMessage: StateFlow<String> = _scanStatusMessage.asStateFlow()

    private val _latestCapture = MutableStateFlow<ImeBridgeEvent.ScreenCaptureReady?>(null)
    val latestCapture: StateFlow<ImeBridgeEvent.ScreenCaptureReady?> = _latestCapture.asStateFlow()

    private val _miniWindowState = MutableStateFlow(MiniWindowState())
    val miniWindowState: StateFlow<MiniWindowState> = _miniWindowState.asStateFlow()

    private val pendingEvent = AtomicReference<ImeBridgeEvent?>(null)

    fun emit(event: ImeBridgeEvent) {
        when (event) {
            is ImeBridgeEvent.ScannedTextReady -> {
                _isScanProcessing.value = false
                _scanStatusMessage.value = ""
                _lastScannedFullText.value = event.fullText
                _lastScannedBlocks.value = event.blocks
                _lastScanPageCount.value = event.pageCount
                _lastScanSource.value = event.source
                pendingEvent.set(event)
            }
            is ImeBridgeEvent.ScanProcessingState -> {
                _isScanProcessing.value = event.isProcessing
                _scanStatusMessage.value = event.message
            }
            is ImeBridgeEvent.ScreenCaptureReady -> {
                _latestCapture.value = event
                pendingEvent.set(event)
                _miniWindowState.update {
                    it.copy(
                        isCompactBarVisible = true,
                        activeTool = MiniWindowTool.CAPTURE,
                        captureFilePath = event.filePath,
                        captureIsBlankSecure = event.isLikelySecureBlank,
                        statusMessage = if (event.isLikelySecureBlank) {
                            "Blocked by FLAG_SECURE"
                        } else {
                            "Screen captured"
                        },
                        errorMessage = if (event.isLikelySecureBlank) {
                            "This screen blocks screenshots (FLAG_SECURE)."
                        } else {
                            null
                        },
                    )
                }
            }
            is ImeBridgeEvent.ClipboardItemImported,
            is ImeBridgeEvent.MathProcessTextRequested,
            is ImeBridgeEvent.RestoreKeyboardMode,
            is ImeBridgeEvent.RequestOpenTab -> {
                pendingEvent.set(event)
            }
            else -> Unit
        }
        _events.tryEmit(event)
    }

    fun consumePendingEvent(): ImeBridgeEvent? {
        val current = pendingEvent.get() ?: return null
        if (current is ImeBridgeEvent.MathProcessTextRequested) return null
        return if (pendingEvent.compareAndSet(current, null)) current else null
    }

    fun consumePendingMathRequest(): ImeBridgeEvent.MathProcessTextRequested? {
        val current = pendingEvent.get()
        return if (current is ImeBridgeEvent.MathProcessTextRequested &&
            pendingEvent.compareAndSet(current, null)
        ) {
            current
        } else {
            null
        }
    }

    fun clearLastScan() {
        _lastScannedFullText.value = ""
        _lastScannedBlocks.value = emptyList()
        _lastScanPageCount.value = 0
        _lastScanSource.value = ""
        _isScanProcessing.value = false
        _scanStatusMessage.value = ""
    }

    fun clearLatestCapture() {
        _latestCapture.value = null
        _miniWindowState.update {
            if (it.activeTool == MiniWindowTool.CAPTURE) {
                it.copy(captureFilePath = "", captureIsBlankSecure = false)
            } else {
                it
            }
        }
    }

    fun updateMiniWindow(transform: (MiniWindowState) -> MiniWindowState) {
        _miniWindowState.update(transform)
    }
}
