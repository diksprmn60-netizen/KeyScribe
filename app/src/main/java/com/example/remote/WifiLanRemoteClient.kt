package com.example.remote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.PrintWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Low-latency Wi-Fi LAN client supporting:
 * - Automatic mDNS/NSD discovery (`_keyscribe-hid._tcp.`) on local networks
 * - Direct IP:Port connection & latency check
 * - UDP datagrams for high-frequency mouse deltas & analog thumbsticks
 * - TCP line-delimited JSON for reliable keystrokes, numpad, D-Pad & Smart TV macros
 */
class WifiLanRemoteClient(context: Context) {
    private val appContext = context.applicationContext
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nsdManager: NsdManager? =
        appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager

    private val _discoveredHosts = MutableStateFlow<List<LanDiscoveredHost>>(emptyList())
    val discoveredHosts: StateFlow<List<LanDiscoveredHost>> = _discoveredHosts.asStateFlow()

    private val _state = MutableStateFlow<RemoteConnectionState>(RemoteConnectionState.LocalOnly)
    val state: StateFlow<RemoteConnectionState> = _state.asStateFlow()

    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var udpSocket: DatagramSocket? = null
    private var targetInetAddress: InetAddress? = null
    private var targetPort: Int = RemoteTargetProfile.DEFAULT_LAN_PORT
    private var tcpSocket: Socket? = null
    private var tcpWriter: PrintWriter? = null
    private var connectJob: Job? = null

    fun startDiscovery() {
        val manager = nsdManager ?: run {
            _state.value = RemoteConnectionState.Error("Network Service Discovery unavailable on this device.", canFallbackToLan = false)
            return
        }
        stopDiscovery()
        _state.value = RemoteConnectionState.DiscoveringLan(_discoveredHosts.value.size)

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                _state.value = RemoteConnectionState.DiscoveringLan(_discoveredHosts.value.size)
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                resolveNsdService(manager, serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                _discoveredHosts.value = _discoveredHosts.value.filterNot {
                    it.serviceName == serviceInfo.serviceName
                }
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                stopDiscovery()
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                stopDiscovery()
            }
        }
        discoveryListener = listener
        runCatching {
            manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            discoveryListener = null
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveNsdService(manager: NsdManager, serviceInfo: NsdServiceInfo) {
        runCatching {
            manager.resolveService(
                serviceInfo,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit

                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        val hostAddress = resolved.host?.hostAddress ?: return
                        val entry = LanDiscoveredHost(
                            serviceName = resolved.serviceName.ifBlank { "LAN Receiver" },
                            host = hostAddress,
                            port = resolved.port.takeIf { it > 0 } ?: RemoteTargetProfile.DEFAULT_LAN_PORT,
                        )
                        val updated = (_discoveredHosts.value
                            .filterNot { it.host == entry.host && it.port == entry.port } + entry)
                            .sortedBy { it.serviceName.lowercase() }
                        _discoveredHosts.value = updated
                        if (_state.value is RemoteConnectionState.DiscoveringLan) {
                            _state.value = RemoteConnectionState.DiscoveringLan(updated.size)
                        }
                    }
                },
            )
        }
    }

    fun stopDiscovery() {
        val listener = discoveryListener ?: return
        discoveryListener = null
        runCatching { nsdManager?.stopServiceDiscovery(listener) }
    }

    fun connect(host: String, port: Int = RemoteTargetProfile.DEFAULT_LAN_PORT, label: String = host) {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty()) {
            _state.value = RemoteConnectionState.Error("Enter the Laptop or Smart TV IP address to connect.", canFallbackToLan = false)
            return
        }
        connectJob?.cancel()
        disconnectSocketsOnly()
        _state.value = RemoteConnectionState.Connecting(label.ifBlank { cleanHost }, RemoteTransportType.WIFI_LAN)

        connectJob = ioScope.launch {
            try {
                val addr = withContext(Dispatchers.IO) { InetAddress.getByName(cleanHost) }
                val startNs = System.nanoTime()
                val sock = Socket()
                sock.tcpNoDelay = true
                sock.connect(InetSocketAddress(addr, port), 2600)
                val rttMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)

                tcpSocket = sock
                tcpWriter = PrintWriter(sock.getOutputStream().bufferedWriter(), true)
                udpSocket = DatagramSocket()
                targetInetAddress = addr
                targetPort = port

                _state.value = RemoteConnectionState.Connected(
                    hostName = label.ifBlank { "$cleanHost:$port" },
                    transport = RemoteTransportType.WIFI_LAN,
                    rttMs = rttMs,
                )
            } catch (e: Exception) {
                disconnectSocketsOnly()
                _state.value = RemoteConnectionState.Error(
                    message = "Could not reach $cleanHost:$port on this Wi-Fi. Start the receiver or verify IP.",
                    canFallbackToLan = false,
                )
            }
        }
    }

    fun sendUdp(jsonLine: String) {
        val addr = targetInetAddress ?: return
        val sock = udpSocket ?: return
        ioScope.launch {
            runCatching {
                val bytes = jsonLine.toByteArray(Charsets.UTF_8)
                sock.send(DatagramPacket(bytes, bytes.size, addr, targetPort))
            }
        }
    }

    fun sendTcp(jsonLine: String) {
        val writer = tcpWriter
        if (writer == null) {
            sendUdp(jsonLine)
            return
        }
        ioScope.launch {
            runCatching {
                synchronized(writer) {
                    writer.println(jsonLine)
                    writer.flush()
                }
            }.onFailure {
                _state.value = RemoteConnectionState.Error(
                    message = "LAN connection closed by host.",
                    canFallbackToLan = false,
                )
                disconnectSocketsOnly()
            }
        }
    }

    private fun disconnectSocketsOnly() {
        runCatching { tcpWriter?.close() }
        runCatching { tcpSocket?.close() }
        runCatching { udpSocket?.close() }
        tcpWriter = null
        tcpSocket = null
        udpSocket = null
        targetInetAddress = null
    }

    fun disconnect() {
        connectJob?.cancel()
        stopDiscovery()
        disconnectSocketsOnly()
        _state.value = RemoteConnectionState.LocalOnly
    }

    companion object {
        const val SERVICE_TYPE = "_keyscribe-hid._tcp."
    }
}
