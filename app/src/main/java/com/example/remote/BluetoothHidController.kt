package com.example.remote

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors

/**
 * Manages Android Bluetooth HID Device profile (Android 9+ / API 28+) so the phone or tablet
 * acts as a driverless wireless Mouse, Keyboard, Numpad, Smart TV Media Remote, and Dual-Stick Gamepad
 * for Laptops and Smart TVs.
 */
class BluetoothHidController(context: Context) {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()

    private val bluetoothManager: BluetoothManager? =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _bondedHosts = MutableStateFlow<List<BondedBluetoothHost>>(emptyList())
    val bondedHosts: StateFlow<List<BondedBluetoothHost>> = _bondedHosts.asStateFlow()

    private val _state = MutableStateFlow<RemoteConnectionState>(RemoteConnectionState.LocalOnly)
    val state: StateFlow<RemoteConnectionState> = _state.asStateFlow()

    private var hidDeviceProxy: BluetoothHidDevice? = null
    private var activeHostDevice: BluetoothDevice? = null
    private var isAppRegistered = false
    private var pendingHostAddress: String? = null

    fun isHardwareSupported(): Boolean =
        appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            adapter != null

    fun isAdapterEnabled(): Boolean = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    fun hasPermissions(): Boolean = hasRequiredPermissions(appContext)

    @SuppressLint("MissingPermission")
    fun refreshBondedDevices() {
        if (!hasPermissions()) {
            _bondedHosts.value = emptyList()
            return
        }
        val bonded = runCatching { adapter?.bondedDevices.orEmpty() }.getOrElse { emptySet() }
        _bondedHosts.value = bonded
            .map { dev ->
                BondedBluetoothHost(
                    name = dev.name?.takeIf { it.isNotBlank() } ?: "Bluetooth Host",
                    address = dev.address.orEmpty(),
                    deviceClassLabel = classifyBluetoothDevice(dev),
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    @SuppressLint("MissingPermission")
    fun startAndConnect(targetAddress: String? = null) {
        if (!isHardwareSupported()) {
            _state.value = RemoteConnectionState.Error(
                message = "Bluetooth HID Device profile requires Android 9+ with Bluetooth hardware.",
                canFallbackToLan = true,
            )
            return
        }
        if (!hasPermissions()) {
            _state.value = RemoteConnectionState.WaitingForPermission(
                "Grant Nearby Devices permission to pair via Bluetooth HID."
            )
            return
        }
        if (!isAdapterEnabled()) {
            _state.value = RemoteConnectionState.Error(
                message = "Turn on Bluetooth on this device to connect.",
                canFallbackToLan = true,
            )
            return
        }

        refreshBondedDevices()
        pendingHostAddress = targetAddress?.takeIf { it.isNotBlank() }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ensureHidRegisteredAndConnect()
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    @SuppressLint("MissingPermission")
    private fun ensureHidRegisteredAndConnect() {
        val btAdapter = adapter ?: return
        val existingProxy = hidDeviceProxy
        if (existingProxy != null) {
            if (!isAppRegistered) {
                registerHidApp(existingProxy)
            } else {
                connectPendingOrAdvertise(existingProxy)
            }
            return
        }

        _state.value = RemoteConnectionState.AdvertisingBluetooth("Initializing Bluetooth HID service…")
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (profile != BluetoothProfile.HID_DEVICE) return
                val hid = proxy as? BluetoothHidDevice ?: return
                hidDeviceProxy = hid
                registerHidApp(hid)
            }

            override fun onServiceDisconnected(profile: Int) {
                if (profile != BluetoothProfile.HID_DEVICE) return
                isAppRegistered = false
                activeHostDevice = null
                hidDeviceProxy = null
                _state.value = RemoteConnectionState.LocalOnly
            }
        }
        val ok = runCatching {
            btAdapter.getProfileProxy(appContext, listener, BluetoothProfile.HID_DEVICE)
        }.getOrDefault(false)
        if (!ok) {
            _state.value = RemoteConnectionState.Error(
                message = "This Android ROM does not expose Bluetooth HID Host emulation. Use Wi-Fi LAN mode instead.",
                canFallbackToLan = true,
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    @SuppressLint("MissingPermission")
    private fun registerHidApp(hid: BluetoothHidDevice) {
        val sdp = BluetoothHidDeviceAppSdpSettings(
            "KeyScribe Wireless Controller",
            "Mouse, Numpad, D-Pad, Joypad & Keyboard",
            "KeyScribe",
            BluetoothHidDevice.SUBCLASS1_COMBO,
            HidReportEncoder.COMPOSITE_DESCRIPTOR,
        )
        val outQos = BluetoothHidDeviceAppQosSettings(
            BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
            800,
            9,
            0,
            11250,
            BluetoothHidDeviceAppQosSettings.MAX,
        )
        val callback = object : BluetoothHidDevice.Callback() {
            override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
                isAppRegistered = registered
                if (!registered) {
                    activeHostDevice = null
                    _state.value = RemoteConnectionState.Error(
                        message = "Bluetooth HID profile registration was declined by the system. Try Wi-Fi LAN.",
                        canFallbackToLan = true,
                    )
                    return
                }
                if (pluggedDevice != null) {
                    activeHostDevice = pluggedDevice
                    _state.value = RemoteConnectionState.Connected(
                        hostName = pluggedDevice.name ?: pluggedDevice.address,
                        transport = RemoteTransportType.BLUETOOTH_HID,
                    )
                } else {
                    connectPendingOrAdvertise(hid)
                }
            }

            override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
                when (state) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        activeHostDevice = device
                        _state.value = RemoteConnectionState.Connected(
                            hostName = device.name ?: device.address,
                            transport = RemoteTransportType.BLUETOOTH_HID,
                        )
                    }
                    BluetoothProfile.STATE_CONNECTING -> {
                        _state.value = RemoteConnectionState.Connecting(
                            hostName = device.name ?: device.address,
                            transport = RemoteTransportType.BLUETOOTH_HID,
                        )
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        if (activeHostDevice?.address == device.address) {
                            activeHostDevice = null
                        }
                        _state.value = RemoteConnectionState.AdvertisingBluetooth(
                            "Disconnected · Ready for pairing from Laptop or TV"
                        )
                    }
                }
            }
        }

        val registered = runCatching {
            hid.registerApp(sdp, null, outQos, executor, callback)
        }.getOrDefault(false)

        if (!registered) {
            _state.value = RemoteConnectionState.Error(
                message = "Could not register Bluetooth HID descriptor on this device.",
                canFallbackToLan = true,
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    @SuppressLint("MissingPermission")
    private fun connectPendingOrAdvertise(hid: BluetoothHidDevice) {
        val targetAddr = pendingHostAddress
        if (targetAddr.isNullOrBlank()) {
            _state.value = RemoteConnectionState.AdvertisingBluetooth(
                "Ready · Select a paired host or connect from Laptop/TV Bluetooth settings"
            )
            return
        }
        val targetDevice = runCatching {
            adapter?.bondedDevices?.firstOrNull { it.address.equals(targetAddr, ignoreCase = true) }
        }.getOrNull()

        if (targetDevice == null) {
            _state.value = RemoteConnectionState.AdvertisingBluetooth(
                "Device not paired yet · Pair in system Bluetooth settings first"
            )
            return
        }

        _state.value = RemoteConnectionState.Connecting(
            hostName = targetDevice.name ?: targetDevice.address,
            transport = RemoteTransportType.BLUETOOTH_HID,
        )
        val initiated = runCatching { hid.connect(targetDevice) }.getOrDefault(false)
        if (!initiated) {
            _state.value = RemoteConnectionState.AdvertisingBluetooth(
                "Open Bluetooth on ${targetDevice.name ?: "host"} and tap KeyScribe to accept connection"
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun sendReport(reportId: Int, data: ByteArray): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val hid = hidDeviceProxy ?: return false
        val host = activeHostDevice ?: return false
        if (!isAppRegistered || !hasPermissions()) return false
        return runCatching { hid.sendReport(host, reportId, data) }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val hid = hidDeviceProxy
            val host = activeHostDevice
            if (hid != null && host != null && hasPermissions()) {
                runCatching { hid.disconnect(host) }
            }
            if (hid != null && isAppRegistered && hasPermissions()) {
                runCatching { hid.unregisterApp() }
            }
            if (hid != null) {
                runCatching { adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid) }
            }
        }
        hidDeviceProxy = null
        activeHostDevice = null
        isAppRegistered = false
        _state.value = RemoteConnectionState.LocalOnly
    }

    @SuppressLint("MissingPermission")
    private fun classifyBluetoothDevice(device: BluetoothDevice): String {
        val major = runCatching { device.bluetoothClass?.majorDeviceClass }.getOrNull()
        return when (major) {
            BluetoothClass.Device.Major.COMPUTER -> "Laptop / PC"
            BluetoothClass.Device.Major.AUDIO_VIDEO -> "Smart TV / Media"
            BluetoothClass.Device.Major.PERIPHERAL -> "Peripheral"
            else -> "Host"
        }
    }

    companion object {
        fun requiredRuntimePermissions(): Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_ADVERTISE,
                )
            } else {
                emptyArray()
            }

        fun hasRequiredPermissions(context: Context): Boolean =
            requiredRuntimePermissions().all { perm ->
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
            }
    }
}
