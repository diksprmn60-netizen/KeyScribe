package com.example.ime

import android.bluetooth.BluetoothAdapter
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Wifi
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.KeyboardSettings
import com.example.remote.BluetoothHidController
import com.example.remote.HidReportEncoder
import com.example.remote.RemoteConnectionState
import com.example.remote.RemoteInputRouter
import com.example.remote.RemoteTargetProfile
import com.example.remote.RemoteTransportType
import com.example.remote.TargetDeviceCategory
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalKeyboardPalette
import com.example.ui.theme.MonoFontFamily

/**
 * In-surface host, profile & transport manager safe for both InputMethodService and Activity windows.
 */
@Composable
fun RemoteHostManagerPanel(
    router: RemoteInputRouter,
    settings: KeyboardSettings,
    onSelectProfile: (RemoteTargetProfile) -> Unit,
    onSaveProfile: (RemoteTargetProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onToggleGamepadOptions: (swapAB: Boolean, invertRightY: Boolean) -> Unit,
    onOpenFullConsole: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = LocalKeyboardPalette.current
    val activeProfile by router.activeProfile.collectAsState()
    val connectionState by router.connectionState.collectAsState()
    val bondedHosts by router.bondedBluetoothHosts.collectAsState()
    val lanHosts by router.discoveredLanHosts.collectAsState()

    val registryOwner = LocalActivityResultRegistryOwner.current
    val btPermissionLauncher = if (registryOwner != null) {
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            router.refreshBluetoothHosts()
            if (activeProfile.transport == RemoteTransportType.BLUETOOTH_HID) {
                router.activateProfile(activeProfile)
            }
        }
    } else {
        null
    }

    var transportTab by remember(activeProfile.transport) {
        mutableStateOf(
            if (activeProfile.transport == RemoteTransportType.LOCAL_IME) {
                RemoteTransportType.BLUETOOTH_HID
            } else {
                activeProfile.transport
            }
        )
    }
    var lanHostInput by remember(activeProfile.lanHost) { mutableStateOf(activeProfile.lanHost.ifBlank { "192.168.1." }) }
    var lanPortInput by remember(activeProfile.lanPort) { mutableStateOf(activeProfile.lanPort.toString()) }
    var showNewProfileRow by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    var newProfileCategory by remember { mutableStateOf(TargetDeviceCategory.LAPTOP) }
    var showReceiverScript by remember { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }

    val hasBtPerms = router.hasBluetoothPermission()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.toolbarBackground)
            .border(1.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            .padding(10.dp)
            .verticalScroll(rememberScrollState())
            .testTag("remote_host_manager_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.remote_host_sheet_title),
                fontFamily = DisplayFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = palette.keyText,
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("remote_host_close_btn"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close target manager",
                    tint = palette.keySubText,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Active status banner
        RemoteConnectionBanner(connectionState = connectionState)

        // Saved Profiles Strip: Local Device + Laptop/Smart TV Presets + Add
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileChip(
                label = stringResource(R.string.remote_host_local_label),
                icon = Icons.Filled.PhoneAndroid,
                selected = activeProfile.id == RemoteTargetProfile.LOCAL_PROFILE_ID,
                testTag = "remote_profile_local",
                onClick = { onSelectProfile(RemoteTargetProfile.LOCAL_PROFILE) },
            )
            settings.remoteProfiles.forEach { profile ->
                val icon = when (profile.category) {
                    TargetDeviceCategory.SMART_TV -> Icons.Filled.Tv
                    TargetDeviceCategory.LAPTOP -> Icons.Filled.Laptop
                    TargetDeviceCategory.CUSTOM -> Icons.Filled.Computer
                }
                ProfileChip(
                    label = profile.name,
                    icon = icon,
                    selected = activeProfile.id == profile.id,
                    testTag = "remote_profile_${profile.id}",
                    onClick = {
                        transportTab = if (profile.transport == RemoteTransportType.LOCAL_IME) {
                            RemoteTransportType.BLUETOOTH_HID
                        } else {
                            profile.transport
                        }
                        onSelectProfile(profile)
                    },
                )
            }
            ProfileChip(
                label = "Add",
                icon = Icons.Filled.Add,
                selected = showNewProfileRow,
                testTag = "remote_profile_add_btn",
                onClick = { showNewProfileRow = !showNewProfileRow },
            )
        }

        // New / Custom Profile Creator
        AnimatedVisibility(visible = showNewProfileRow) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.canvasBg)
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TargetDeviceCategory.entries.forEach { cat ->
                        val active = newProfileCategory == cat
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.accent.copy(alpha = 0.22f) else palette.keySpecial)
                                .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(10.dp))
                                .clickable { newProfileCategory = cat }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = cat.label,
                                fontFamily = DisplayFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) palette.accent else palette.keyText,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InlineInputBox(
                        value = newProfileName,
                        placeholder = "Profile name (e.g. Bedroom TV)",
                        onValueChange = { newProfileName = it },
                        modifier = Modifier.weight(1f),
                        testTag = "remote_new_profile_name",
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accent)
                            .clickable {
                                val cleanName = newProfileName.trim().ifBlank {
                                    "${newProfileCategory.label} ${settings.remoteProfiles.size + 1}"
                                }
                                val created = RemoteTargetProfile(
                                    id = "profile_${System.currentTimeMillis()}",
                                    name = cleanName,
                                    category = newProfileCategory,
                                    transport = transportTab,
                                    lanHost = if (transportTab == RemoteTransportType.WIFI_LAN) lanHostInput.trim() else "",
                                    lanPort = lanPortInput.toIntOrNull() ?: RemoteTargetProfile.DEFAULT_LAN_PORT,
                                )
                                onSaveProfile(created)
                                onSelectProfile(created)
                                newProfileName = ""
                                showNewProfileRow = false
                            }
                            .padding(horizontal = 14.dp)
                            .testTag("remote_new_profile_save"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Save", fontFamily = DisplayFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF04131D))
                    }
                }
            }
        }

        // Transport Switcher: Bluetooth HID vs Wi-Fi LAN
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TransportTabPill(
                label = "Bluetooth HID",
                icon = Icons.Filled.Bluetooth,
                selected = transportTab == RemoteTransportType.BLUETOOTH_HID,
                modifier = Modifier.weight(1f),
                testTag = "remote_transport_bt",
            ) {
                transportTab = RemoteTransportType.BLUETOOTH_HID
            }
            TransportTabPill(
                label = "Wi-Fi LAN",
                icon = Icons.Filled.Wifi,
                selected = transportTab == RemoteTransportType.WIFI_LAN,
                modifier = Modifier.weight(1f),
                testTag = "remote_transport_lan",
            ) {
                transportTab = RemoteTransportType.WIFI_LAN
                router.startLanDiscovery()
            }
        }

        if (transportTab == RemoteTransportType.BLUETOOTH_HID) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.canvasBg)
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!hasBtPerms) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accent)
                            .clickable {
                                val perms = BluetoothHidController.requiredRuntimePermissions()
                                if (btPermissionLauncher != null && perms.isNotEmpty()) {
                                    btPermissionLauncher.launch(perms)
                                } else {
                                    onOpenFullConsole()
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("remote_grant_bt_perm_btn"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.remote_bt_permission_btn),
                            fontFamily = DisplayFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF04131D),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SmallHostActionPill(
                            label = "Start HID Host",
                            icon = Icons.Filled.Bluetooth,
                            highlight = true,
                            modifier = Modifier.weight(1f),
                            testTag = "remote_bt_start_hid",
                        ) {
                            val base = if (activeProfile.id == RemoteTargetProfile.LOCAL_PROFILE_ID) {
                                settings.remoteProfiles.firstOrNull() ?: RemoteTargetProfile.DEFAULT_PRESETS.first()
                            } else {
                                activeProfile
                            }
                            val updated = base.copy(transport = RemoteTransportType.BLUETOOTH_HID)
                            onSaveProfile(updated)
                            onSelectProfile(updated)
                        }
                        SmallHostActionPill(
                            label = "BT Settings",
                            icon = Icons.Filled.Settings,
                            highlight = false,
                            modifier = Modifier.weight(0.9f),
                            testTag = "remote_bt_system_settings",
                        ) {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                        SmallHostActionPill(
                            label = "Discoverable",
                            icon = Icons.Filled.Refresh,
                            highlight = false,
                            modifier = Modifier.weight(0.9f),
                            testTag = "remote_bt_discoverable",
                        ) {
                            runCatching {
                                context.startActivity(
                                    Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                                        .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                            router.refreshBluetoothHosts()
                        }
                    }

                    if (bondedHosts.isEmpty()) {
                        Text(
                            text = "No paired devices yet. Pair your Laptop or Smart TV in BT Settings, then tap a host below.",
                            fontFamily = DisplayFontFamily,
                            fontSize = 11.sp,
                            color = palette.keySubText,
                        )
                    } else {
                        bondedHosts.take(5).forEach { host ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.keySpecial)
                                    .clickable {
                                        val base = if (activeProfile.id == RemoteTargetProfile.LOCAL_PROFILE_ID) {
                                            RemoteTargetProfile(
                                                id = "bt_${host.address.replace(":", "")}",
                                                name = host.name,
                                                category = if (host.deviceClassLabel.contains("TV", true)) {
                                                    TargetDeviceCategory.SMART_TV
                                                } else {
                                                    TargetDeviceCategory.LAPTOP
                                                },
                                            )
                                        } else {
                                            activeProfile
                                        }
                                        val updated = base.copy(
                                            transport = RemoteTransportType.BLUETOOTH_HID,
                                            bluetoothAddress = host.address,
                                            bluetoothName = host.name,
                                        )
                                        onSaveProfile(updated)
                                        onSelectProfile(updated)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(host.name, fontFamily = DisplayFontFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.keyText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${host.deviceClassLabel} · ${host.address}", fontFamily = MonoFontFamily, fontSize = 9.sp, color = palette.keySubText)
                                }
                                Text("Connect", fontFamily = DisplayFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.accent)
                            }
                        }
                    }
                }
            }
        } else {
            // Wi-Fi LAN Panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.canvasBg)
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InlineInputBox(
                        value = lanHostInput,
                        placeholder = "Host IP (e.g. 192.168.1.42)",
                        onValueChange = { lanHostInput = it },
                        modifier = Modifier.weight(1.4f),
                        testTag = "remote_lan_host_input",
                    )
                    InlineInputBox(
                        value = lanPortInput,
                        placeholder = "49321",
                        onValueChange = { lanPortInput = it.filter { ch -> ch.isDigit() }.take(5) },
                        modifier = Modifier.weight(0.65f),
                        testTag = "remote_lan_port_input",
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accent)
                            .clickable {
                                val port = lanPortInput.toIntOrNull() ?: RemoteTargetProfile.DEFAULT_LAN_PORT
                                val base = if (activeProfile.id == RemoteTargetProfile.LOCAL_PROFILE_ID) {
                                    settings.remoteProfiles.firstOrNull() ?: RemoteTargetProfile.DEFAULT_PRESETS.first()
                                } else {
                                    activeProfile
                                }
                                val updated = base.copy(
                                    transport = RemoteTransportType.WIFI_LAN,
                                    lanHost = lanHostInput.trim(),
                                    lanPort = port,
                                )
                                onSaveProfile(updated)
                                onSelectProfile(updated)
                            }
                            .padding(horizontal = 12.dp)
                            .testTag("remote_lan_connect_btn"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Connect", fontFamily = DisplayFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF04131D))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SmallHostActionPill(
                        label = stringResource(R.string.remote_lan_discover_btn),
                        icon = Icons.Filled.Refresh,
                        highlight = false,
                        modifier = Modifier.weight(1f),
                        testTag = "remote_lan_scan_btn",
                    ) { router.startLanDiscovery() }
                    SmallHostActionPill(
                        label = if (showReceiverScript) "Hide PC Script" else "PC Receiver Script",
                        icon = Icons.Filled.ContentCopy,
                        highlight = showReceiverScript,
                        modifier = Modifier.weight(1f),
                        testTag = "remote_lan_receiver_toggle",
                    ) { showReceiverScript = !showReceiverScript }
                }

                lanHosts.forEach { host ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.keySpecial)
                            .clickable {
                                lanHostInput = host.host
                                lanPortInput = host.port.toString()
                                router.connectLanDirect(host.host, host.port, host.serviceName)
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(host.serviceName, fontFamily = DisplayFontFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.keyText)
                            Text("${host.host}:${host.port}", fontFamily = MonoFontFamily, fontSize = 9.sp, color = palette.keySubText)
                        }
                        Text("Use Host", fontFamily = DisplayFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.accentVoice)
                    }
                }

                AnimatedVisibility(visible = showReceiverScript) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.toolbarBackground)
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Run this lightweight Python script on your Laptop over the same Wi-Fi (port 49321):",
                            fontFamily = DisplayFontFamily,
                            fontSize = 10.sp,
                            color = palette.keySubText,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.accent.copy(alpha = 0.2f))
                                .border(1.dp, palette.accent, RoundedCornerShape(8.dp))
                                .clickable {
                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cb?.setPrimaryClip(
                                        ClipData.newPlainText(
                                            "KeyScribe PC Receiver",
                                            HidReportEncoder.COMPANION_PYTHON_RECEIVER_SNIPPET,
                                        )
                                    )
                                    copiedFeedback = true
                                }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (copiedFeedback) "Copied Receiver Script!" else stringResource(R.string.remote_receiver_copy_btn),
                                fontFamily = DisplayFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                            )
                        }
                    }
                }
            }
        }

        // Joypad Options + Delete Custom Profile + Full Console Shortcut
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmallHostActionPill(
                label = if (settings.remoteSwapAB) "A/B Swapped" else "Swap A/B",
                icon = Icons.Filled.Check,
                highlight = settings.remoteSwapAB,
                testTag = "remote_opt_swap_ab",
            ) {
                onToggleGamepadOptions(!settings.remoteSwapAB, settings.remoteInvertRightY)
            }
            SmallHostActionPill(
                label = if (settings.remoteInvertRightY) "Right-Y Inv" else "Normal Y",
                icon = Icons.Filled.Check,
                highlight = settings.remoteInvertRightY,
                testTag = "remote_opt_invert_y",
            ) {
                onToggleGamepadOptions(settings.remoteSwapAB, !settings.remoteInvertRightY)
            }
            if (activeProfile.id != RemoteTargetProfile.LOCAL_PROFILE_ID &&
                activeProfile.id != RemoteTargetProfile.PRESET_LAPTOP_ID &&
                activeProfile.id != RemoteTargetProfile.PRESET_SMART_TV_ID
            ) {
                SmallHostActionPill(
                    label = "Delete",
                    icon = Icons.Filled.Delete,
                    highlight = false,
                    testTag = "remote_profile_delete_btn",
                ) {
                    onDeleteProfile(activeProfile.id)
                }
            }
        }
    }
}

@Composable
private fun RemoteConnectionBanner(connectionState: RemoteConnectionState) {
    val palette = LocalKeyboardPalette.current
    val (text, color) = when (connectionState) {
        RemoteConnectionState.LocalOnly -> "Controlling this Android device locally" to palette.keySubText
        is RemoteConnectionState.WaitingForPermission -> connectionState.message to palette.accentMath
        is RemoteConnectionState.AdvertisingBluetooth -> connectionState.label to palette.accent
        is RemoteConnectionState.Connecting -> "Connecting to ${connectionState.hostName}…" to palette.accent
        is RemoteConnectionState.DiscoveringLan -> "Scanning Wi-Fi LAN (${connectionState.foundCount} found)…" to palette.accent
        is RemoteConnectionState.Connected -> {
            val rtt = connectionState.rttMs?.let { " · ${it}ms" }.orEmpty()
            "Connected to ${connectionState.hostName} (${connectionState.transport.label}$rtt)" to palette.accentVoice
        }
        is RemoteConnectionState.Error -> connectionState.message to Color(0xFFF87171)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.14f))
            .border(0.75.dp, color.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(
            text = text,
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            color = color,
        )
    }
}

@Composable
private fun ProfileChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.22f) else palette.keySpecial)
            .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) palette.accent else palette.keyText, modifier = Modifier.size(15.dp))
        Text(label, fontFamily = DisplayFontFamily, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (selected) palette.accent else palette.keyText)
    }
}

@Composable
private fun TransportTabPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) palette.accent else palette.keySpecial)
            .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) Color(0xFF04131D) else palette.keyText,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color(0xFF04131D) else palette.keyText,
        )
    }
}

@Composable
private fun SmallHostActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlight: Boolean,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit,
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlight) palette.accent.copy(alpha = 0.22f) else palette.keySpecial)
            .border(1.dp, if (highlight) palette.accent else palette.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, contentDescription = label, tint = if (highlight) palette.accent else palette.keyText, modifier = Modifier.size(14.dp))
        Text(label, fontFamily = DisplayFontFamily, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if (highlight) palette.accent else palette.keyText, maxLines = 1)
    }
}

@Composable
private fun InlineInputBox(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String,
) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.toolbarBackground)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(placeholder, fontFamily = MonoFontFamily, fontSize = 10.sp, color = palette.keySubText)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp, color = palette.keyText),
            cursorBrush = SolidColor(palette.accent),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
        )
    }
}
