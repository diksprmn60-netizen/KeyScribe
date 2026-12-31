package com.example.ime

import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PeripheralState(
    val hasHardwareKeyboard: Boolean = false,
    val hasExternalMouse: Boolean = false,
    val keyboardNames: List<String> = emptyList(),
    val mouseNames: List<String> = emptyList(),
) {
    val hasAnyExternalPeripheral: Boolean
        get() = hasHardwareKeyboard || hasExternalMouse
}

/**
 * Monitors physical alphabetic keyboards and external pointer mice via InputManager
 * while filtering out virtual/internal touch devices so headsets or gamepads don't
 * cause false keyboard auto-collapse.
 */
class PeripheralMonitor(context: Context) {
    private val inputManager = context.getSystemService(Context.INPUT_METHOD_SERVICE)
        .let { context.getSystemService(Context.INPUT_SERVICE) as? InputManager }

    private val _state = MutableStateFlow(scanPeripherals())
    val state: StateFlow<PeripheralState> = _state.asStateFlow()

    private val listener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) {
            _state.value = scanPeripherals()
        }

        override fun onInputDeviceRemoved(deviceId: Int) {
            _state.value = scanPeripherals()
        }

        override fun onInputDeviceChanged(deviceId: Int) {
            _state.value = scanPeripherals()
        }
    }

    fun start() {
        _state.value = scanPeripherals()
        inputManager?.registerInputDeviceListener(listener, null)
    }

    fun stop() {
        runCatching { inputManager?.unregisterInputDeviceListener(listener) }
    }

    fun refresh() {
        _state.value = scanPeripherals()
    }

    private fun scanPeripherals(): PeripheralState {
        val ids = runCatching { InputDevice.getDeviceIds() }.getOrElse { return PeripheralState() }
        val keyboards = mutableListOf<String>()
        val mice = mutableListOf<String>()

        for (id in ids) {
            val device = InputDevice.getDevice(id) ?: continue
            if (device.isVirtual) continue
            val sources = device.sources
            val isFullKeyboard = (sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD &&
                device.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC
            val isMouse = (sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE

            if (isFullKeyboard) {
                keyboards.add(device.name.ifBlank { "External Keyboard" })
            }
            if (isMouse) {
                mice.add(device.name.ifBlank { "External Mouse" })
            }
        }
        return PeripheralState(
            hasHardwareKeyboard = keyboards.isNotEmpty(),
            hasExternalMouse = mice.isNotEmpty(),
            keyboardNames = keyboards.distinct(),
            mouseNames = mice.distinct(),
        )
    }
}
