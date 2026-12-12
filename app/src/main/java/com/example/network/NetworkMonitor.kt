package com.example.network

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.model.GameProfile
import com.example.model.LiveNetworkStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger

/**
 * Tracks real-time Android network state, transport transitions, interruption flaps,
 * and lightweight TCP heartbeat ping for the Home command screen.
 */
class NetworkMonitor(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _liveStatus = MutableStateFlow(LiveNetworkStatus())
    val liveStatus: StateFlow<LiveNetworkStatus> = _liveStatus.asStateFlow()

    private val scanInterruptions = AtomicInteger(0)
    private var totalInterruptions = 0
    private var isRegistered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshStateFromSystem()
        }

        override fun onLost(network: Network) {
            totalInterruptions++
            scanInterruptions.incrementAndGet()
            refreshStateFromSystem()
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities,
        ) {
            refreshStateFromSystem()
        }
    }

    fun startMonitoring() {
        refreshStateFromSystem()
        if (!isRegistered) {
            try {
                connectivityManager.registerDefaultNetworkCallback(networkCallback)
                isRegistered = true
            } catch (_: Exception) {
                isRegistered = false
            }
        }
    }

    fun stopMonitoring() {
        if (isRegistered) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback)
            } catch (_: Exception) {
                // Ignore if already unregistered
            }
            isRegistered = false
        }
    }

    fun resetScanInterruptionCounter() {
        scanInterruptions.set(0)
    }

    fun consumeScanInterruptions(): Int = scanInterruptions.get()

    fun refreshStateFromSystem() {
        val activeNetwork = connectivityManager.activeNetwork
        val caps = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }

        if (activeNetwork == null || caps == null) {
            _liveStatus.update {
                it.copy(
                    isConnected = false,
                    isValidated = false,
                    isCaptivePortal = false,
                    transportLabel = "Offline",
                    isCellular = false,
                    isWifi = false,
                    isVpnActive = false,
                    livePingMs = null,
                    estimatedHealthPercent = 0,
                    interruptionsObserved = totalInterruptions,
                    lastUpdatedMs = System.currentTimeMillis(),
                )
            }
            return
        }

        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val isCaptive = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val isEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        val isVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)

        val transportLabel = when {
            isWifi -> "Wi-Fi"
            isCellular -> resolveCellularGenerationLabel(context)
            isEthernet -> "Ethernet"
            else -> "Network"
        }

        val currentPing = _liveStatus.value.livePingMs
        val health = estimateLiveHealth(
            hasInternet = hasInternet,
            isValidated = isValidated,
            isCaptive = isCaptive,
            pingMs = currentPing,
        )

        _liveStatus.update {
            it.copy(
                isConnected = hasInternet,
                isValidated = isValidated,
                isCaptivePortal = isCaptive,
                transportLabel = if (isVpn) "$transportLabel + VPN" else transportLabel,
                isCellular = isCellular,
                isWifi = isWifi,
                isVpnActive = isVpn,
                estimatedHealthPercent = health,
                interruptionsObserved = totalInterruptions,
                lastUpdatedMs = System.currentTimeMillis(),
            )
        }
    }

    suspend fun sampleLiveHeartbeatPing(gameProfile: GameProfile) = withContext(Dispatchers.IO) {
        refreshStateFromSystem()
        val status = _liveStatus.value
        if (!status.isConnected) {
            _liveStatus.update { it.copy(livePingMs = null, estimatedHealthPercent = 0) }
            return@withContext
        }

        val activeNetwork = connectivityManager.activeNetwork
        val rtt = measureSingleTcpPing(
            network = activeNetwork,
            host = gameProfile.primaryHost,
            port = gameProfile.primaryPort,
            timeoutMs = 1800,
        ) ?: measureSingleTcpPing(
            network = activeNetwork,
            host = "1.1.1.1",
            port = 443,
            timeoutMs = 1500,
        )

        _liveStatus.update { current ->
            val health = estimateLiveHealth(
                hasInternet = current.isConnected,
                isValidated = current.isValidated || rtt != null,
                isCaptive = current.isCaptivePortal,
                pingMs = rtt,
            )
            current.copy(
                livePingMs = rtt,
                estimatedHealthPercent = health,
                lastUpdatedMs = System.currentTimeMillis(),
            )
        }
    }

    private fun measureSingleTcpPing(
        network: Network?,
        host: String,
        port: Int,
        timeoutMs: Int,
    ): Int? {
        var socket: Socket? = null
        return try {
            socket = network?.socketFactory?.createSocket() ?: Socket()
            val start = SystemClock.elapsedRealtime()
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            val elapsed = (SystemClock.elapsedRealtime() - start).toInt().coerceAtLeast(1)
            elapsed
        } catch (_: Exception) {
            null
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun estimateLiveHealth(
        hasInternet: Boolean,
        isValidated: Boolean,
        isCaptive: Boolean,
        pingMs: Int?,
    ): Int {
        if (!hasInternet) return 0
        if (isCaptive) return 22
        if (!isValidated && pingMs == null) return 18
        if (pingMs == null) return 35
        return when {
            pingMs <= 35 -> 98
            pingMs <= 60 -> 90
            pingMs <= 90 -> 78
            pingMs <= 140 -> 62
            pingMs <= 220 -> 45
            else -> 28
        }
    }

    companion object {
        fun hasPhoneStatePermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_PHONE_STATE,
            ) == PackageManager.PERMISSION_GRANTED

        fun resolveCellularGenerationLabel(context: Context): String {
            if (!hasPhoneStatePermission(context)) {
                return "Mobile Data (4G/5G)"
            }
            return try {
                val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
                    ?: return "Mobile Data"
                @Suppress("DEPRECATION")
                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    tm.dataNetworkType
                } else {
                    tm.networkType
                }
                when (type) {
                    TelephonyManager.NETWORK_TYPE_NR -> "5G NR"
                    TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
                    TelephonyManager.NETWORK_TYPE_HSPAP,
                    TelephonyManager.NETWORK_TYPE_HSPA,
                    TelephonyManager.NETWORK_TYPE_HSDPA,
                    TelephonyManager.NETWORK_TYPE_HSUPA,
                    TelephonyManager.NETWORK_TYPE_UMTS,
                    TelephonyManager.NETWORK_TYPE_EVDO_0,
                    TelephonyManager.NETWORK_TYPE_EVDO_A,
                    TelephonyManager.NETWORK_TYPE_EVDO_B -> "3G"
                    TelephonyManager.NETWORK_TYPE_EDGE,
                    TelephonyManager.NETWORK_TYPE_GPRS,
                    TelephonyManager.NETWORK_TYPE_CDMA -> "2G"
                    TelephonyManager.NETWORK_TYPE_IWLAN -> "Wi-Fi Calling"
                    else -> "Mobile Data"
                }
            } catch (_: SecurityException) {
                "Mobile Data (4G/5G)"
            } catch (_: Exception) {
                "Mobile Data"
            }
        }
    }
}
