package com.example.remote

import android.content.Context
import com.example.ime.EditContextAction
import com.example.ime.InputController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Shared coordinator between KeyScribe IME TrackpadPanel and full-screen RemoteConsoleActivity.
 * Routes Mouse, Numpad, D-Pad, Dual-Stick Joypad, and Keyboard inputs either to the local
 * Android InputController or to a remote Laptop/Smart TV via Bluetooth HID or Wi-Fi LAN.
 */
class RemoteInputRouter private constructor(context: Context) {
    private val routerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val btController = BluetoothHidController(context)
    private val lanClient = WifiLanRemoteClient(context)

    private val _activeProfile = MutableStateFlow(RemoteTargetProfile.LOCAL_PROFILE)
    val activeProfile: StateFlow<RemoteTargetProfile> = _activeProfile.asStateFlow()

    val connectionState: StateFlow<RemoteConnectionState> = combine(
        _activeProfile,
        btController.state,
        lanClient.state,
    ) { profile, btState, lanState ->
        when (profile.transport) {
            RemoteTransportType.LOCAL_IME -> RemoteConnectionState.LocalOnly
            RemoteTransportType.BLUETOOTH_HID -> btState
            RemoteTransportType.WIFI_LAN -> lanState
        }
    }.stateIn(
        scope = routerScope,
        started = SharingStarted.Eagerly,
        initialValue = RemoteConnectionState.LocalOnly,
    )

    private val _telemetryEvent = MutableStateFlow("LOCAL MODE · READY")
    val telemetryEvent: StateFlow<String> = _telemetryEvent.asStateFlow()

    val bondedBluetoothHosts: StateFlow<List<BondedBluetoothHost>> = btController.bondedHosts
    val discoveredLanHosts: StateFlow<List<LanDiscoveredHost>> = lanClient.discoveredHosts

    private var localController: InputController? = null
    private var currentMouseButtons: Int = 0
    private var lastGamepadReportMs: Long = 0L
    private var lastGamepadSignature: Long = Long.MIN_VALUE

    init {
        btController.refreshBondedDevices()
    }

    fun attachLocalController(controller: InputController?) {
        localController = controller
    }

    fun isBluetoothHardwareAvailable(): Boolean = btController.isHardwareSupported()

    fun isBluetoothEnabled(): Boolean = btController.isAdapterEnabled()

    fun hasBluetoothPermission(): Boolean = btController.hasPermissions()

    fun refreshBluetoothHosts() {
        btController.refreshBondedDevices()
    }

    fun startLanDiscovery() {
        lanClient.startDiscovery()
    }

    fun activateProfile(profile: RemoteTargetProfile) {
        val prev = _activeProfile.value
        if (prev.id != profile.id || prev.transport != profile.transport) {
            if (prev.transport == RemoteTransportType.BLUETOOTH_HID && profile.transport != RemoteTransportType.BLUETOOTH_HID) {
                btController.disconnect()
            }
            if (prev.transport == RemoteTransportType.WIFI_LAN && profile.transport != RemoteTransportType.WIFI_LAN) {
                lanClient.disconnect()
            }
        }
        _activeProfile.value = profile
        when (profile.transport) {
            RemoteTransportType.LOCAL_IME -> {
                btController.disconnect()
                lanClient.disconnect()
                _telemetryEvent.value = "LOCAL IME · ${profile.name.uppercase()}"
            }
            RemoteTransportType.BLUETOOTH_HID -> {
                btController.startAndConnect(profile.bluetoothAddress.ifBlank { null })
                _telemetryEvent.value = "BT HID · ${profile.name.uppercase()}"
            }
            RemoteTransportType.WIFI_LAN -> {
                if (profile.lanHost.isNotBlank()) {
                    lanClient.connect(profile.lanHost, profile.lanPort, profile.name)
                } else {
                    lanClient.startDiscovery()
                }
                _telemetryEvent.value = "WIFI LAN · ${profile.name.uppercase()}"
            }
        }
    }

    fun connectLanDirect(host: String, port: Int, label: String) {
        val updated = _activeProfile.value.copy(
            transport = RemoteTransportType.WIFI_LAN,
            lanHost = host.trim(),
            lanPort = port,
            name = label.ifBlank { host.trim() },
        )
        _activeProfile.value = updated
        lanClient.connect(host, port, updated.name)
    }

    fun syncTransportState(): RemoteConnectionState = connectionState.value

    fun disconnectRemote() {
        activateProfile(RemoteTargetProfile.LOCAL_PROFILE)
    }

    val isRemoteTransportSelected: Boolean
        get() = _activeProfile.value.transport != RemoteTransportType.LOCAL_IME

    fun sendMouseDelta(dx: Int, dy: Int, buttonsMask: Int = currentMouseButtons) {
        val transport = _activeProfile.value.transport
        if (transport == RemoteTransportType.LOCAL_IME) return
        val clampedDx = dx.coerceIn(-127, 127)
        val clampedDy = dy.coerceIn(-127, 127)
        if (clampedDx == 0 && clampedDy == 0 && buttonsMask == currentMouseButtons) return
        currentMouseButtons = buttonsMask
        _telemetryEvent.value = "HID MOUSE Δx=$clampedDx Δy=$clampedDy"
        when (transport) {
            RemoteTransportType.BLUETOOTH_HID -> {
                btController.sendReport(
                    HidReportEncoder.REPORT_ID_MOUSE,
                    HidReportEncoder.encodeMouseReport(buttonsMask, clampedDx, clampedDy, 0),
                )
            }
            RemoteTransportType.WIFI_LAN -> {
                lanClient.sendUdp(HidReportEncoder.encodeLanMousePacket(clampedDx, clampedDy, 0, buttonsMask))
            }
            RemoteTransportType.LOCAL_IME -> Unit
        }
    }

    fun sendMouseScroll(wheelDelta: Int) {
        if (wheelDelta == 0) return
        val transport = _activeProfile.value.transport
        if (transport == RemoteTransportType.LOCAL_IME) {
            localController?.moveCursor(0, wheelDelta, extendSelection = false)
            return
        }
        val clamped = wheelDelta.coerceIn(-127, 127)
        _telemetryEvent.value = "HID SCROLL $clamped"
        when (transport) {
            RemoteTransportType.BLUETOOTH_HID -> {
                btController.sendReport(
                    HidReportEncoder.REPORT_ID_MOUSE,
                    HidReportEncoder.encodeMouseReport(currentMouseButtons, 0, 0, clamped),
                )
            }
            RemoteTransportType.WIFI_LAN -> {
                lanClient.sendUdp(HidReportEncoder.encodeLanMousePacket(0, 0, clamped, currentMouseButtons))
            }
            RemoteTransportType.LOCAL_IME -> Unit
        }
    }

    fun setMouseButtonHeld(buttonBit: Int, held: Boolean) {
        currentMouseButtons = if (held) {
            currentMouseButtons or buttonBit
        } else {
            currentMouseButtons and buttonBit.inv()
        }
        val transport = _activeProfile.value.transport
        if (transport == RemoteTransportType.LOCAL_IME) {
            if (!held && buttonBit == HidReportEncoder.MOUSE_LEFT) {
                localController?.performTrackpadClick()
            }
            return
        }
        _telemetryEvent.value = if (held) "MOUSE DOWN ($buttonBit)" else "MOUSE UP"
        when (transport) {
            RemoteTransportType.BLUETOOTH_HID -> {
                btController.sendReport(
                    HidReportEncoder.REPORT_ID_MOUSE,
                    HidReportEncoder.encodeMouseReport(currentMouseButtons, 0, 0, 0),
                )
            }
            RemoteTransportType.WIFI_LAN -> {
                lanClient.sendTcp(HidReportEncoder.encodeLanMousePacket(0, 0, 0, currentMouseButtons))
            }
            RemoteTransportType.LOCAL_IME -> Unit
        }
    }

    fun clickMouseButton(buttonBit: Int) {
        val transport = _activeProfile.value.transport
        if (transport == RemoteTransportType.LOCAL_IME) {
            if (buttonBit == HidReportEncoder.MOUSE_LEFT) {
                localController?.performTrackpadClick()
            }
            return
        }
        setMouseButtonHeld(buttonBit, true)
        setMouseButtonHeld(buttonBit, false)
    }

    fun tapHidKey(usageId: Int, modifiersMask: Int = 0, label: String = "", localTextFallback: String? = null) {
        val transport = _activeProfile.value.transport
        if (transport == RemoteTransportType.LOCAL_IME) {
            when (usageId) {
                HidReportEncoder.KEY_ENTER, HidReportEncoder.KEY_KP_ENTER -> localController?.performEnterOrAction()
                HidReportEncoder.KEY_BACKSPACE -> localController?.deleteBackward(1)
                HidReportEncoder.KEY_LEFT -> localController?.moveCursor(-1, 0, extendSelection = false)
                HidReportEncoder.KEY_RIGHT -> localController?.moveCursor(1, 0, extendSelection = false)
                HidReportEncoder.KEY_UP -> localController?.moveCursor(0, -1, extendSelection = false)
                HidReportEncoder.KEY_DOWN -> localController?.moveCursor(0, 1, extendSelection = false)
                HidReportEncoder.KEY_TAB -> localController?.commitText("\t")
                HidReportEncoder.KEY_SPACE -> localController?.commitText(" ")
                else -> if (!localTextFallback.isNullOrEmpty()) localController?.commitText(localTextFallback)
            }
            _telemetryEvent.value = "LOCAL KEY ${label.ifBlank { usageId.toString() }}"
            return
        }

        _telemetryEvent.value = "HID KEY ${label.ifBlank { "0x${usageId.toString(16)}" }}"
        when (transport) {
            RemoteTransportType.BLUETOOTH_HID -> {
                btController.sendReport(
                    HidReportEncoder.REPORT_ID_KEYBOARD,
                    HidReportEncoder.encodeKeyboardReport(modifiersMask, listOf(usageId)),
                )
                btController.sendReport(
                    HidReportEncoder.REPORT_ID_KEYBOARD,
                    HidReportEncoder.encodeKeyboardReport(0, emptyList()),
                )
            }
            RemoteTransportType.WIFI_LAN -> {
                lanClient.sendTcp(HidReportEncoder.encodeLanKeyPacket(usageId, modifiersMask, "tap", label))
            }
            RemoteTransportType.LOCAL_IME -> Unit
        }
    }

    fun sendTextString(text: String) {
        if (text.isEmpty()) return
        val transport = _activeProfile.value.transport
        if (transport == RemoteTransportType.LOCAL_IME) {
            localController?.commitText(text)
            _telemetryEvent.value = "LOCAL TEXT (${text.length}c)"
            return
        }
        _telemetryEvent.value = "SEND TEXT (${text.length}c)"
        when (transport) {
            RemoteTransportType.BLUETOOTH_HID -> {
                text.forEach { ch ->
                    val pair = HidReportEncoder.charToHidKey(ch)
                    if (pair != null) {
                        btController.sendReport(
                            HidReportEncoder.REPORT_ID_KEYBOARD,
                            HidReportEncoder.encodeKeyboardReport(pair.second, listOf(pair.first)),
                        )
                        btController.sendReport(
                            HidReportEncoder.REPORT_ID_KEYBOARD,
                            HidReportEncoder.encodeKeyboardReport(0, emptyList()),
                        )
                    }
                }
            }
            RemoteTransportType.WIFI_LAN -> {
                lanClient.sendTcp(HidReportEncoder.encodeLanTextPacket(text))
            }
            RemoteTransportType.LOCAL_IME -> Unit
        }
    }

    fun sendConsumerKey(usage16: Int, label: String) {
        val transport = _activeProfile.value.transport
        if (transport == RemoteTransportType.LOCAL_IME) {
            _telemetryEvent.value = "TV KEY $label (Connect BT/LAN for TV control)"
            return
        }
        _telemetryEvent.value = "MEDIA $label"
        when (transport) {
            RemoteTransportType.BLUETOOTH_HID -> {
                btController.sendReport(
                    HidReportEncoder.REPORT_ID_CONSUMER,
                    HidReportEncoder.encodeConsumerReport(usage16),
                )
                btController.sendReport(
                    HidReportEncoder.REPORT_ID_CONSUMER,
                    HidReportEncoder.encodeConsumerReport(0),
                )
            }
            RemoteTransportType.WIFI_LAN -> {
                lanClient.sendTcp(HidReportEncoder.encodeLanConsumerPacket(usage16, label))
            }
            RemoteTransportType.LOCAL_IME -> Unit
        }
    }

    fun updateGamepadState(
        lx: Float,
        ly: Float,
        rx: Float,
        ry: Float,
        hat: Int,
        buttonsMask: Int,
        swapAB: Boolean = false,
        invertRightY: Boolean = false,
    ) {
        val effLx = HidReportEncoder.applyStickDeadzone(lx)
        val effLy = HidReportEncoder.applyStickDeadzone(ly)
        val effRx = HidReportEncoder.applyStickDeadzone(rx)
        val effRy = HidReportEncoder.applyStickDeadzone(if (invertRightY) -ry else ry)

        val finalButtons = if (!swapAB) {
            buttonsMask
        } else {
            val aPressed = (buttonsMask and HidReportEncoder.GP_BTN_A) != 0
            val bPressed = (buttonsMask and HidReportEncoder.GP_BTN_B) != 0
            val cleared = buttonsMask and (HidReportEncoder.GP_BTN_A or HidReportEncoder.GP_BTN_B).inv()
            var swapped = cleared
            if (aPressed) swapped = swapped or HidReportEncoder.GP_BTN_B
            if (bPressed) swapped = swapped or HidReportEncoder.GP_BTN_A
            swapped
        }

        val now = System.currentTimeMillis()
        val sig = ((effLx * 100).toInt().toLong() shl 40) xor
            ((effLy * 100).toInt().toLong() shl 28) xor
            ((effRx * 100).toInt().toLong() shl 16) xor
            (hat.toLong() shl 12) xor
            finalButtons.toLong()

        val isNeutral = effLx == 0f && effLy == 0f && effRx == 0f && effRy == 0f && hat == 8 && finalButtons == 0
        if (!isNeutral && sig == lastGamepadSignature && (now - lastGamepadReportMs) < 16L) {
            return
        }
        lastGamepadSignature = sig
        lastGamepadReportMs = now

        val transport = _activeProfile.value.transport
        if (transport == RemoteTransportType.LOCAL_IME) {
            _telemetryEvent.value = "JOYPAD PREVIEW · LX=${(effLx * 100).toInt()}% LY=${(effLy * 100).toInt()}%"
            return
        }
        _telemetryEvent.value = "HID PAD · HAT=$hat BTN=0x${finalButtons.toString(16)}"
        when (transport) {
            RemoteTransportType.BLUETOOTH_HID -> {
                btController.sendReport(
                    HidReportEncoder.REPORT_ID_GAMEPAD,
                    HidReportEncoder.encodeGamepadReport(effLx, effLy, effRx, effRy, hat, finalButtons),
                )
            }
            RemoteTransportType.WIFI_LAN -> {
                lanClient.sendUdp(
                    HidReportEncoder.encodeLanGamepadPacket(effLx, effLy, effRx, effRy, hat, finalButtons),
                )
            }
            RemoteTransportType.LOCAL_IME -> Unit
        }
    }

    fun executeMacro(macro: RemoteMacroAction) {
        val transport = _activeProfile.value.transport
        when (macro.id) {
            "alt_tab" -> tapHidKey(HidReportEncoder.KEY_TAB, HidReportEncoder.MOD_LEFT_ALT, "Alt+Tab")
            "ctrl_c" -> if (transport == RemoteTransportType.LOCAL_IME) {
                localController?.performContextAction(EditContextAction.COPY)
            } else {
                tapHidKey(0x06, HidReportEncoder.MOD_LEFT_CTRL, "Ctrl+C")
            }
            "ctrl_v" -> if (transport == RemoteTransportType.LOCAL_IME) {
                localController?.performContextAction(EditContextAction.PASTE)
            } else {
                tapHidKey(0x19, HidReportEncoder.MOD_LEFT_CTRL, "Ctrl+V")
            }
            "win_d" -> tapHidKey(0x07, HidReportEncoder.MOD_LEFT_META, "Desktop")
            "tv_home" -> sendConsumerKey(HidReportEncoder.CONSUMER_HOME, "Home")
            "tv_back" -> sendConsumerKey(HidReportEncoder.CONSUMER_BACK, "Back")
            "tv_play" -> sendConsumerKey(HidReportEncoder.CONSUMER_PLAY_PAUSE, "Play/Pause")
            "tv_mute" -> sendConsumerKey(HidReportEncoder.CONSUMER_MUTE, "Mute")
            "vol_up" -> sendConsumerKey(HidReportEncoder.CONSUMER_VOL_UP, "Vol +")
            "vol_down" -> sendConsumerKey(HidReportEncoder.CONSUMER_VOL_DOWN, "Vol -")
        }
    }

    companion object {
        @Volatile
        private var instance: RemoteInputRouter? = null

        fun getInstance(context: Context): RemoteInputRouter =
            instance ?: synchronized(this) {
                instance ?: RemoteInputRouter(context.applicationContext).also { instance = it }
            }
    }
}
