package com.example.remote

import org.json.JSONArray
import org.json.JSONObject

enum class RemoteControllerMode(val label: String, val shortLabel: String) {
    MOUSE("Mouse", "Mouse"),
    NUMPAD("Numpad", "123"),
    DPAD("D-Pad", "D-Pad"),
    JOYPAD("Joypad", "Joypad"),
    KEYBOARD("Keyboard", "Keys"),
}

enum class RemoteTransportType(val label: String) {
    LOCAL_IME("Local Device"),
    BLUETOOTH_HID("Bluetooth HID"),
    WIFI_LAN("Wi-Fi LAN"),
}

enum class TargetDeviceCategory(val label: String) {
    LAPTOP("Laptop"),
    SMART_TV("Smart TV"),
    CUSTOM("Custom"),
}

data class RemoteTargetProfile(
    val id: String,
    val name: String,
    val category: TargetDeviceCategory = TargetDeviceCategory.LAPTOP,
    val transport: RemoteTransportType = RemoteTransportType.BLUETOOTH_HID,
    val bluetoothAddress: String = "",
    val bluetoothName: String = "",
    val lanHost: String = "",
    val lanPort: Int = DEFAULT_LAN_PORT,
    val defaultMode: RemoteControllerMode = RemoteControllerMode.MOUSE,
    val mouseSensitivity: Float = 1.2f,
    val tapToClick: Boolean = true,
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("category", category.name)
        put("transport", transport.name)
        put("bluetoothAddress", bluetoothAddress)
        put("bluetoothName", bluetoothName)
        put("lanHost", lanHost)
        put("lanPort", lanPort)
        put("defaultMode", defaultMode.name)
        put("mouseSensitivity", mouseSensitivity.toDouble())
        put("tapToClick", tapToClick)
    }

    companion object {
        const val LOCAL_PROFILE_ID = "local"
        const val PRESET_LAPTOP_ID = "preset_laptop"
        const val PRESET_SMART_TV_ID = "preset_smart_tv"
        const val DEFAULT_LAN_PORT = 49321

        val LOCAL_PROFILE = RemoteTargetProfile(
            id = LOCAL_PROFILE_ID,
            name = "Local Device",
            category = TargetDeviceCategory.CUSTOM,
            transport = RemoteTransportType.LOCAL_IME,
            defaultMode = RemoteControllerMode.MOUSE,
            mouseSensitivity = 1.0f,
        )

        val DEFAULT_PRESETS: List<RemoteTargetProfile> = listOf(
            RemoteTargetProfile(
                id = PRESET_LAPTOP_ID,
                name = "Work Laptop",
                category = TargetDeviceCategory.LAPTOP,
                transport = RemoteTransportType.BLUETOOTH_HID,
                defaultMode = RemoteControllerMode.MOUSE,
                mouseSensitivity = 1.35f,
            ),
            RemoteTargetProfile(
                id = PRESET_SMART_TV_ID,
                name = "Living Room TV",
                category = TargetDeviceCategory.SMART_TV,
                transport = RemoteTransportType.BLUETOOTH_HID,
                defaultMode = RemoteControllerMode.DPAD,
                mouseSensitivity = 1.15f,
            ),
        )

        fun fromJson(obj: JSONObject?): RemoteTargetProfile? {
            if (obj == null) return null
            val id = obj.optString("id").trim()
            val name = obj.optString("name").trim()
            if (id.isEmpty() || name.isEmpty()) return null
            return RemoteTargetProfile(
                id = id,
                name = name,
                category = TargetDeviceCategory.entries.find {
                    it.name == obj.optString("category")
                } ?: TargetDeviceCategory.LAPTOP,
                transport = RemoteTransportType.entries.find {
                    it.name == obj.optString("transport")
                } ?: RemoteTransportType.BLUETOOTH_HID,
                bluetoothAddress = obj.optString("bluetoothAddress"),
                bluetoothName = obj.optString("bluetoothName"),
                lanHost = obj.optString("lanHost"),
                lanPort = obj.optInt("lanPort", DEFAULT_LAN_PORT).coerceIn(1024, 65535),
                defaultMode = RemoteControllerMode.entries.find {
                    it.name == obj.optString("defaultMode")
                } ?: RemoteControllerMode.MOUSE,
                mouseSensitivity = obj.optDouble("mouseSensitivity", 1.2).toFloat().coerceIn(0.5f, 2.5f),
                tapToClick = obj.optBoolean("tapToClick", true),
            )
        }

        fun decodeList(rawJson: String): List<RemoteTargetProfile> {
            if (rawJson.isBlank()) return DEFAULT_PRESETS
            val parsed = runCatching {
                val arr = JSONArray(rawJson)
                buildList {
                    for (i in 0 until arr.length()) {
                        fromJson(arr.optJSONObject(i))?.let { add(it) }
                    }
                }
            }.getOrDefault(emptyList())
            return parsed.ifEmpty { DEFAULT_PRESETS }
        }

        fun encodeList(list: List<RemoteTargetProfile>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJsonObject()) }
            return arr.toString()
        }
    }
}

data class BondedBluetoothHost(
    val name: String,
    val address: String,
    val deviceClassLabel: String = "Device",
)

data class LanDiscoveredHost(
    val serviceName: String,
    val host: String,
    val port: Int,
    val rttMs: Long? = null,
)

sealed class RemoteConnectionState {
    data object LocalOnly : RemoteConnectionState()
    data class WaitingForPermission(val message: String) : RemoteConnectionState()
    data class AdvertisingBluetooth(val label: String = "Waiting for Laptop or TV to pair…") : RemoteConnectionState()
    data class Connecting(val hostName: String, val transport: RemoteTransportType) : RemoteConnectionState()
    data class DiscoveringLan(val foundCount: Int = 0) : RemoteConnectionState()
    data class Connected(
        val hostName: String,
        val transport: RemoteTransportType,
        val rttMs: Long? = null,
    ) : RemoteConnectionState()
    data class Error(
        val message: String,
        val canFallbackToLan: Boolean = true,
    ) : RemoteConnectionState()
}

data class RemoteMacroAction(
    val id: String,
    val label: String,
    val category: TargetDeviceCategory,
) {
    companion object {
        val LAPTOP_MACROS = listOf(
            RemoteMacroAction("alt_tab", "Alt+Tab", TargetDeviceCategory.LAPTOP),
            RemoteMacroAction("ctrl_c", "Copy", TargetDeviceCategory.LAPTOP),
            RemoteMacroAction("ctrl_v", "Paste", TargetDeviceCategory.LAPTOP),
            RemoteMacroAction("win_d", "Desktop", TargetDeviceCategory.LAPTOP),
            RemoteMacroAction("vol_up", "Vol +", TargetDeviceCategory.LAPTOP),
            RemoteMacroAction("vol_down", "Vol -", TargetDeviceCategory.LAPTOP),
        )

        val TV_MACROS = listOf(
            RemoteMacroAction("tv_home", "Home", TargetDeviceCategory.SMART_TV),
            RemoteMacroAction("tv_back", "Back", TargetDeviceCategory.SMART_TV),
            RemoteMacroAction("tv_play", "Play/Pause", TargetDeviceCategory.SMART_TV),
            RemoteMacroAction("tv_mute", "Mute", TargetDeviceCategory.SMART_TV),
            RemoteMacroAction("vol_up", "Vol +", TargetDeviceCategory.SMART_TV),
            RemoteMacroAction("vol_down", "Vol -", TargetDeviceCategory.SMART_TV),
        )

        fun forCategory(category: TargetDeviceCategory): List<RemoteMacroAction> = when (category) {
            TargetDeviceCategory.SMART_TV -> TV_MACROS
            else -> LAPTOP_MACROS
        }
    }
}
