package com.example.network

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.telephony.TelephonyManager
import com.example.model.BackgroundAppUsage
import com.example.model.BackgroundTrafficInfo
import com.example.model.DnsBenchmarkResult
import com.example.model.GameProbeSummary
import com.example.model.GameProfile
import com.example.model.InterfaceDiagnostics
import com.example.model.LatencyProbeStats
import com.example.model.NetworkScanSnapshot
import com.example.model.RadioStabilityInfo
import com.example.model.RoutingDiagnostics
import com.example.model.ScanProgress
import com.example.model.ScanStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Genuine, non-simulated Android network diagnostic scanner.
 * Executes real Android ConnectivityManager, TelephonyManager, socket RTT, RFC 1035 DNS,
 * dual-stack routing, TrafficStats/NetworkStatsManager, and game-service probes.
 */
class NetworkScanner(
    private val context: Context,
    private val networkMonitor: NetworkMonitor,
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    @Volatile
    var httpClient: OkHttpClient = buildHttpClient()
        private set

    fun rebuildHttpClient() {
        try {
            httpClient.connectionPool.evictAll()
            httpClient.dispatcher.cancelAll()
        } catch (_: Exception) {
        }
        httpClient = buildHttpClient()
    }

    fun resetHttpConnectionPools() = rebuildHttpClient()

    suspend fun measureQuickPingMs(host: String, port: Int, timeoutMs: Int = 2200): Int? =
        withContext(Dispatchers.IO) {
            val socket = Socket()
            try {
                val start = SystemClock.elapsedRealtime()
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                (SystemClock.elapsedRealtime() - start).toInt().coerceAtLeast(1)
            } catch (_: Exception) {
                null
            } finally {
                try {
                    socket.close()
                } catch (_: Exception) {
                }
            }
        }

    private fun buildHttpClient(): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(3500, TimeUnit.MILLISECONDS)
            .writeTimeout(3500, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .build()

    suspend fun runCompleteScan(
        activeGame: GameProfile,
        onProgress: (ScanProgress) -> Unit,
    ): NetworkScanSnapshot = withContext(Dispatchers.IO) {
        val completed = mutableListOf<ScanStage>()
        val totalStages = ScanStage.entries.size.toFloat()

        fun emit(stage: ScanStage, log: String) {
            onProgress(
                ScanProgress(
                    currentStage = stage,
                    completedStages = completed.toList(),
                    progressFraction = (completed.size / totalStages).coerceIn(0f, 0.99f),
                    liveLogLine = log,
                ),
            )
        }

        networkMonitor.resetScanInterruptionCounter()

        // 1. Internet Connectivity Validation
        emit(ScanStage.CONNECTIVITY, "Checking ConnectivityManager capabilities & HTTP 204 probe...")
        val activeNetwork = connectivityManager.activeNetwork
        val caps = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
        val hasInternetCap = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val isValidatedCap = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val isCaptiveCap = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true

        val (httpStatus, httpRttMs) = probeHttp204()
        val isCaptiveDetected = isCaptiveCap || (httpStatus != null && httpStatus in listOf(200, 301, 302, 307, 511))
        val isInternetValidated = (isValidatedCap || httpStatus == 204) && !isCaptiveDetected
        completed.add(ScanStage.CONNECTIVITY)

        // 2. Interface & Local Gateway Diagnostics
        emit(ScanStage.INTERFACE_GATEWAY, "Reading active network interface, MTU, DNS & gateway...")
        val linkProps = activeNetwork?.let { connectivityManager.getLinkProperties(it) }
        val interfaceInfo = inspectInterfaceAndGateway(activeNetwork, caps, linkProps)
        completed.add(ScanStage.INTERFACE_GATEWAY)

        // 3. Mobile Data & 4G/5G Connection Stability
        emit(ScanStage.CELLULAR_5G, "Evaluating transport generation & radio stability...")
        val initialRadioInfo = inspectRadioInfo(interfaceInfo)
        completed.add(ScanStage.CELLULAR_5G)

        // 4. DNS Resolution & Multi-Provider Benchmark
        emit(ScanStage.DNS_BENCHMARK, "Measuring system DNS vs Cloudflare, Google & Quad9...")
        val (sysDnsOk, sysDnsMs) = measureSystemDnsLookup(activeNetwork, activeGame.dnsTestHost)
        val dnsBenchmarks = benchmarkDnsProviders(
            activeNetwork = activeNetwork,
            systemDnsIps = interfaceInfo.activeDnsServers,
            systemDnsOk = sysDnsOk,
            systemDnsMs = sysDnsMs,
        )
        val recommendedDns = selectBestAlternativeDns(dnsBenchmarks, sysDnsMs)
        completed.add(ScanStage.DNS_BENCHMARK)

        // 5. Core Latency, Jitter, Packet Loss & Connection Timeouts
        emit(ScanStage.LATENCY_JITTER, "Sending 10 TCP RTT probes for ping, jitter & packet loss...")
        val coreLatency = runLatencySeries(
            network = activeNetwork,
            targetName = "Core Internet Edge",
            host = "1.1.1.1",
            port = 443,
            fallbackHost = "8.8.8.8",
            count = 10,
            timeoutMs = 1700,
            intervalMs = 70,
        )
        completed.add(ScanStage.LATENCY_JITTER)

        // 6. Routing & Dual-Stack Path Analysis
        emit(ScanStage.ROUTING_PATH, "Checking IPv4/IPv6 dual-stack & regional hop delta...")
        val activeGamePreProbe = runGameProbe(
            network = activeNetwork,
            profile = activeGame,
            probeCount = 8,
        )
        val routingInfo = analyzeRoutingPath(
            network = activeNetwork,
            interfaceInfo = interfaceInfo,
            anycastAvgMs = coreLatency.avgPingMs,
            gameAvgMs = activeGamePreProbe.pingMs,
        )
        completed.add(ScanStage.ROUTING_PATH)

        // 7. Background Network Activity (TrafficStats + optional NetworkStatsManager)
        emit(ScanStage.BACKGROUND_TRAFFIC, "Measuring competing background bandwidth activity...")
        val bgTraffic = sampleBackgroundTraffic()
        completed.add(ScanStage.BACKGROUND_TRAFFIC)

        // 8. Active Game Deep Summary (already measured with 8 probes + DNS)
        emit(ScanStage.ACTIVE_GAME, "Finalizing ${activeGame.displayName} ping, jitter & stability...")
        delay(80)
        completed.add(ScanStage.ACTIVE_GAME)

        // 9. Multi-Game Quick Check (parallel 3-probe checks for the remaining game presets)
        emit(ScanStage.MULTI_GAME, "Probing BGMI, Minecraft, Valorant & global gaming edges...")
        val otherSummaries = coroutineScope {
            GameProfile.entries
                .filter { it != activeGame }
                .map { profile ->
                    async(Dispatchers.IO) {
                        runGameProbe(network = activeNetwork, profile = profile, probeCount = 3)
                    }
                }
                .awaitAll()
        }
        val allGameSummaries = GameProfile.entries.map { profile ->
            if (profile == activeGame) activeGamePreProbe
            else otherSummaries.first { it.profile == profile }
        }
        completed.add(ScanStage.MULTI_GAME)

        // 10. Finalize 5G stability evidence & health score
        emit(ScanStage.ANALYZING, "Correlating telemetry & classifying detected network issues...")
        val interruptions = networkMonitor.consumeScanInterruptions()
        val finalRadioInfo = refineRadioStability(
            base = initialRadioInfo,
            coreLatency = coreLatency,
            activeGameSummary = activeGamePreProbe,
            interruptions = interruptions,
        )

        val healthScore = computeHealthScore(
            hasInternet = hasInternetCap,
            isValidated = isInternetValidated,
            isCaptive = isCaptiveDetected,
            sysDnsOk = sysDnsOk,
            sysDnsMs = sysDnsMs,
            coreLatency = coreLatency,
            gameSummary = activeGamePreProbe,
            interruptions = interruptions,
            bgTraffic = bgTraffic,
            radioInfo = finalRadioInfo,
        )
        completed.add(ScanStage.ANALYZING)

        NetworkScanSnapshot(
            timestampMs = System.currentTimeMillis(),
            activeGame = activeGame,
            hasInternetCapability = hasInternetCap,
            isInternetValidated = isInternetValidated,
            isCaptivePortal = isCaptiveDetected,
            httpProbeStatusCode = httpStatus,
            httpProbeRttMs = httpRttMs,
            interfaceInfo = interfaceInfo,
            radioInfo = finalRadioInfo,
            systemDnsResolveMs = sysDnsMs,
            systemDnsResolvedOk = sysDnsOk,
            dnsBenchmarks = dnsBenchmarks,
            recommendedDns = recommendedDns,
            coreLatencyStats = coreLatency,
            routingInfo = routingInfo,
            backgroundTraffic = bgTraffic,
            interruptionsDuringScan = interruptions,
            activeGameSummary = activeGamePreProbe,
            allGameSummaries = allGameSummaries,
            healthScore = healthScore,
        )
    }

    /**
     * Lightweight targeted probes used by RepairEngine to verify each individual repair.
     */
    suspend fun verifyConnectivityProbe(): Pair<Boolean, Int?> = withContext(Dispatchers.IO) {
        val (status, rtt) = probeHttp204()
        val activeNetwork = connectivityManager.activeNetwork
        val caps = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
        val validated = (status == 204) ||
            (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true)
        Pair(validated, rtt)
    }

    suspend fun verifyDnsLookup(host: String): Pair<Boolean, Int?> = withContext(Dispatchers.IO) {
        measureSystemDnsLookup(connectivityManager.activeNetwork, host)
    }

    suspend fun verifyShortLatencyBurst(gameProfile: GameProfile): LatencyProbeStats =
        withContext(Dispatchers.IO) {
            runLatencySeries(
                network = connectivityManager.activeNetwork,
                targetName = gameProfile.displayName,
                host = gameProfile.primaryHost,
                port = gameProfile.primaryPort,
                fallbackHost = gameProfile.secondaryHost,
                count = 5,
                timeoutMs = 1600,
                intervalMs = 60,
            )
        }

    private fun probeHttp204(): Pair<Int?, Int?> {
        return try {
            val request = Request.Builder()
                .url("https://connectivitycheck.gstatic.com/generate_204")
                .header("Cache-Control", "no-cache")
                .get()
                .build()
            val start = SystemClock.elapsedRealtime()
            httpClient.newCall(request).execute().use { response ->
                val rtt = (SystemClock.elapsedRealtime() - start).toInt().coerceAtLeast(1)
                Pair(response.code, rtt)
            }
        } catch (_: Exception) {
            Pair(null, null)
        }
    }

    private fun inspectInterfaceAndGateway(
        activeNetwork: Network?,
        caps: NetworkCapabilities?,
        linkProps: LinkProperties?,
    ): InterfaceDiagnostics {
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val isCellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val isVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val isMetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == false
        val isRoaming = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING) == false

        val transportLabel = when {
            activeNetwork == null -> "Offline"
            isWifi -> "Wi-Fi"
            isCellular -> NetworkMonitor.resolveCellularGenerationLabel(context)
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
            else -> "Active Network"
        }

        val ipv4 = mutableListOf<String>()
        val ipv6 = mutableListOf<String>()
        linkProps?.linkAddresses?.forEach { linkAddr ->
            val addr = linkAddr.address
            val hostAddr = addr.hostAddress?.substringBefore('%') ?: return@forEach
            if (addr is Inet4Address && !addr.isLoopbackAddress) ipv4.add(hostAddr)
            if (addr is Inet6Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                ipv6.add(hostAddr)
            }
        }

        if (ipv4.isEmpty() && ipv6.isEmpty()) {
            try {
                val ifaces = NetworkInterface.getNetworkInterfaces()
                while (ifaces != null && ifaces.hasMoreElements()) {
                    val nif = ifaces.nextElement()
                    if (!nif.isUp || nif.isLoopback) continue
                    val addrs = nif.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val a = addrs.nextElement()
                        if (a.isLoopbackAddress || a.isLinkLocalAddress) continue
                        val s = a.hostAddress?.substringBefore('%') ?: continue
                        if (a is Inet4Address) ipv4.add(s) else if (a is Inet6Address) ipv6.add(s)
                    }
                }
            } catch (_: Exception) {
            }
        }

        val mtu = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            linkProps?.mtu ?: 0
        } else {
            0
        }

        val dnsServers = linkProps?.dnsServers?.mapNotNull { it.hostAddress?.substringBefore('%') }
            ?: emptyList()

        val isPrivateDns = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            linkProps?.isPrivateDnsActive == true
        } else {
            false
        }
        val privateDnsName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            linkProps?.privateDnsServerName
        } else {
            null
        }

        val gatewayAddress = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.hasGateway() && it.gateway != null }
            ?.gateway
            ?: linkProps?.routes?.firstOrNull { it.hasGateway() && it.gateway != null }?.gateway

        val gatewayIp = gatewayAddress?.hostAddress?.substringBefore('%')
        var gatewayReachable: Boolean? = null
        var gatewayRttMs: Int? = null

        if (gatewayIp != null && isWifi) {
            val probe = probeGateway(activeNetwork, gatewayIp)
            gatewayReachable = probe.first
            gatewayRttMs = probe.second
        }

        return InterfaceDiagnostics(
            interfaceName = linkProps?.interfaceName,
            transportLabel = if (isVpn) "$transportLabel (VPN)" else transportLabel,
            isWifi = isWifi,
            isCellular = isCellular,
            isMetered = isMetered,
            isVpnActive = isVpn,
            isRoaming = isRoaming,
            ipv4Addresses = ipv4.distinct(),
            ipv6Addresses = ipv6.distinct(),
            mtu = mtu,
            activeDnsServers = dnsServers,
            isPrivateDnsActive = isPrivateDns,
            privateDnsServerName = privateDnsName,
            gatewayIp = gatewayIp,
            gatewayReachable = gatewayReachable,
            gatewayRttMs = gatewayRttMs,
        )
    }

    private fun probeGateway(network: Network?, gatewayIp: String): Pair<Boolean, Int?> {
        // Try standard local router ports first (DNS 53, HTTP 80, HTTPS 443) for accurate RTT
        for (port in listOf(53, 80, 443)) {
            val rtt = singleTcpConnectRtt(network, gatewayIp, port, 700)
            if (rtt != null) return Pair(true, rtt)
        }
        // Fallback to InetAddress.isReachable
        return try {
            val start = SystemClock.elapsedRealtime()
            val ok = InetAddress.getByName(gatewayIp).isReachable(850)
            val rtt = (SystemClock.elapsedRealtime() - start).toInt().coerceAtLeast(1)
            Pair(ok, if (ok) rtt else null)
        } catch (_: Exception) {
            Pair(false, null)
        }
    }

    private fun inspectRadioInfo(interfaceInfo: InterfaceDiagnostics): RadioStabilityInfo {
        val hasPerm = NetworkMonitor.hasPhoneStatePermission(context)
        if (!interfaceInfo.isCellular) {
            return RadioStabilityInfo(
                generationLabel = interfaceInfo.transportLabel,
                isMobileDataActive = false,
                is5gConnection = false,
                isUnstable5gSuspected = false,
                unstable5gEvidence = null,
                hasPhoneStatePermission = hasPerm,
                signalNote = if (interfaceInfo.isWifi) "Using Wi-Fi transport" else "No active cellular transport",
            )
        }

        val genLabel = NetworkMonitor.resolveCellularGenerationLabel(context)
        val is5g = genLabel.contains("5G", ignoreCase = true)

        val operatorNote = try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            val carrier = tm?.networkOperatorName?.takeIf { it.isNotBlank() }
            if (carrier != null) "$genLabel via $carrier" else genLabel
        } catch (_: Exception) {
            genLabel
        }

        return RadioStabilityInfo(
            generationLabel = genLabel,
            isMobileDataActive = true,
            is5gConnection = is5g,
            isUnstable5gSuspected = false,
            unstable5gEvidence = null,
            hasPhoneStatePermission = hasPerm,
            signalNote = if (hasPerm) operatorNote else "$operatorNote (Grant Phone State for exact 4G/5G NR type)",
        )
    }

    private fun refineRadioStability(
        base: RadioStabilityInfo,
        coreLatency: LatencyProbeStats,
        activeGameSummary: GameProbeSummary,
        interruptions: Int,
    ): RadioStabilityInfo {
        if (!base.isMobileDataActive) return base
        val jitter = coreLatency.jitterMs ?: activeGameSummary.jitterMs ?: 0
        val loss = maxOf(coreLatency.packetLossPercent, activeGameSummary.packetLossPercent)
        val spread = if (coreLatency.maxPingMs != null && coreLatency.minPingMs != null) {
            coreLatency.maxPingMs - coreLatency.minPingMs
        } else {
            0
        }

        // Only flag unstable 5G / cellular handoff if real telemetry shows instability
        val unstableEvidence = when {
            base.is5gConnection && (loss >= 10 || jitter >= 25 || interruptions > 0 || spread >= 110) ->
                "Measured 5G latency spread ${spread}ms, jitter ${jitter}ms, packet loss ${loss}%"
            !base.hasPhoneStatePermission && (loss >= 15 || jitter >= 30 || spread >= 130) ->
                "Mobile data showed ${jitter}ms jitter, ${spread}ms RTT swing, and ${loss}% loss (typical of weak 5G NSA/4G cell edge)"
            else -> null
        }

        return base.copy(
            isUnstable5gSuspected = unstableEvidence != null,
            unstable5gEvidence = unstableEvidence,
        )
    }

    private fun measureSystemDnsLookup(network: Network?, host: String): Pair<Boolean, Int?> {
        return try {
            val start = SystemClock.elapsedRealtime()
            val addrs = if (network != null) {
                network.getAllByName(host)
            } else {
                InetAddress.getAllByName(host)
            }
            val elapsed = (SystemClock.elapsedRealtime() - start).toInt().coerceAtLeast(1)
            Pair(addrs.isNotEmpty(), elapsed)
        } catch (_: Exception) {
            Pair(false, null)
        }
    }

    private suspend fun benchmarkDnsProviders(
        activeNetwork: Network?,
        systemDnsIps: List<String>,
        systemDnsOk: Boolean,
        systemDnsMs: Int?,
    ): List<DnsBenchmarkResult> = coroutineScope {
        val providers = listOf(
            Triple("Cloudflare", "1.1.1.1", "1dot1dot1dot1.cloudflare-dns.com"),
            Triple("Google DNS", "8.8.8.8", "dns.google"),
            Triple("Quad9", "9.9.9.9", "dns.quad9.net"),
        )

        val systemIp = systemDnsIps.firstOrNull() ?: "System Default"
        val sysUdp = systemDnsIps.firstOrNull()?.let { ip ->
            probeUdpDns(ip, "cloudflare.com")
        }
        val sysResult = DnsBenchmarkResult(
            providerName = "Current DNS",
            resolverIp = systemIp,
            privateDnsHostname = null,
            reachable = systemDnsOk || sysUdp?.first == true,
            latencyMs = sysUdp?.second ?: systemDnsMs,
            resolvedAddress = sysUdp?.third,
            isSystemDefault = true,
        )

        val publicResults = providers.map { (name, ip, privateHost) ->
            async(Dispatchers.IO) {
                val udp = probeUdpDns(ip, "cloudflare.com")
                if (udp.first) {
                    DnsBenchmarkResult(
                        providerName = name,
                        resolverIp = ip,
                        privateDnsHostname = privateHost,
                        reachable = true,
                        latencyMs = udp.second,
                        resolvedAddress = udp.third,
                    )
                } else {
                    // Fallback to TCP 853/443 reachability if carrier blocks raw UDP port 53
                    val tcpRtt = singleTcpConnectRtt(activeNetwork, ip, 853, 1200)
                        ?: singleTcpConnectRtt(activeNetwork, ip, 443, 1200)
                    DnsBenchmarkResult(
                        providerName = name,
                        resolverIp = ip,
                        privateDnsHostname = privateHost,
                        reachable = tcpRtt != null,
                        latencyMs = tcpRtt,
                        resolvedAddress = if (tcpRtt != null) "DoT/HTTPS" else null,
                    )
                }
            }
        }.awaitAll()

        listOf(sysResult) + publicResults
    }

    /**
     * Sends a real RFC 1035 DNS A-record query over UDP port 53 and measures true response time.
     */
    private fun probeUdpDns(dnsServerIp: String, domain: String): Triple<Boolean, Int?, String?> {
        var socket: DatagramSocket? = null
        return try {
            val query = buildDnsQueryPacket(domain)
            socket = DatagramSocket()
            socket.soTimeout = 1300
            val serverAddr = InetAddress.getByName(dnsServerIp)
            val sendPacket = DatagramPacket(query, query.size, serverAddr, 53)
            val receiveBuf = ByteArray(512)
            val receivePacket = DatagramPacket(receiveBuf, receiveBuf.size)

            val start = SystemClock.elapsedRealtime()
            socket.send(sendPacket)
            socket.receive(receivePacket)
            val elapsed = (SystemClock.elapsedRealtime() - start).toInt().coerceAtLeast(1)

            val validHeader = receivePacket.length >= 12 &&
                receiveBuf[0] == query[0] &&
                receiveBuf[1] == query[1]
            val rcode = if (validHeader) receiveBuf[3].toInt() and 0x0F else -1
            if (validHeader && rcode == 0) {
                Triple(true, elapsed, "OK (UDP 53)")
            } else {
                Triple(false, null, null)
            }
        } catch (_: Exception) {
            Triple(false, null, null)
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun buildDnsQueryPacket(domain: String): ByteArray {
        val out = ByteArrayOutputStream()
        val txId = (System.nanoTime() and 0xFFFF).toInt()
        out.write((txId shr 8) and 0xFF)
        out.write(txId and 0xFF)
        // Standard query, recursion desired (0x0100)
        out.write(0x01)
        out.write(0x00)
        // QDCOUNT = 1, ANCOUNT = 0, NSCOUNT = 0, ARCOUNT = 0
        out.write(0x00); out.write(0x01)
        out.write(0x00); out.write(0x00)
        out.write(0x00); out.write(0x00)
        out.write(0x00); out.write(0x00)
        // QNAME labels
        for (label in domain.split('.')) {
            val bytes = label.toByteArray(Charsets.US_ASCII)
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0x00) // Terminator
        // QTYPE = A (1), QCLASS = IN (1)
        out.write(0x00); out.write(0x01)
        out.write(0x00); out.write(0x01)
        return out.toByteArray()
    }

    private fun selectBestAlternativeDns(
        benchmarks: List<DnsBenchmarkResult>,
        systemDnsMs: Int?,
    ): DnsBenchmarkResult? {
        val current = benchmarks.firstOrNull { it.isSystemDefault }
        val currentMs = current?.latencyMs ?: systemDnsMs
        val bestPublic = benchmarks
            .filter { !it.isSystemDefault && it.reachable && it.latencyMs != null }
            .minByOrNull { it.latencyMs ?: Int.MAX_VALUE }
            ?: return null

        if (currentMs == null) return bestPublic
        return if ((bestPublic.latencyMs ?: Int.MAX_VALUE) + 12 < currentMs) {
            bestPublic
        } else {
            bestPublic
        }
    }

    private suspend fun runLatencySeries(
        network: Network?,
        targetName: String,
        host: String,
        port: Int,
        fallbackHost: String? = null,
        count: Int,
        timeoutMs: Int,
        intervalMs: Long,
    ): LatencyProbeStats {
        val rtts = mutableListOf<Int>()
        var timeouts = 0

        // Pre-resolve IP so TCP RTT measures transport latency cleanly rather than repeating DNS lookup
        val resolvedIp = resolveHostIp(network, host)
            ?: fallbackHost?.let { resolveHostIp(network, it) }
            ?: host

        for (i in 0 until count) {
            val rtt = singleTcpConnectRtt(network, resolvedIp, port, timeoutMs)
            if (rtt != null) {
                rtts.add(rtt)
            } else {
                timeouts++
            }
            if (i < count - 1) {
                delay(intervalMs)
            }
        }

        val succeeded = rtts.size
        val lossPercent = (((count - succeeded).toFloat() / count.toFloat()) * 100f).roundToInt()
        val avg = if (rtts.isNotEmpty()) rtts.average().roundToInt() else null
        val min = rtts.minOrNull()
        val max = rtts.maxOrNull()
        val jitter = computeJitter(rtts)

        return LatencyProbeStats(
            targetName = targetName,
            host = host,
            port = port,
            probesSent = count,
            probesSucceeded = succeeded,
            avgPingMs = avg,
            minPingMs = min,
            maxPingMs = max,
            jitterMs = jitter,
            packetLossPercent = lossPercent,
            timeoutsCount = timeouts,
            sampleRttsMs = rtts,
        )
    }

    private suspend fun runGameProbe(
        network: Network?,
        profile: GameProfile,
        probeCount: Int,
    ): GameProbeSummary {
        val (_, dnsMs) = measureSystemDnsLookup(network, profile.dnsTestHost)
        val stats = runLatencySeries(
            network = network,
            targetName = profile.displayName,
            host = profile.primaryHost,
            port = profile.primaryPort,
            fallbackHost = profile.secondaryHost,
            count = probeCount,
            timeoutMs = 1800,
            intervalMs = 65,
        )

        val avg = stats.avgPingMs
        val jitter = stats.jitterMs
        val loss = stats.packetLossPercent
        val reachable = stats.probesSucceeded > 0

        val stabilityScore = when {
            !reachable -> 0
            else -> {
                var score = 100
                if (avg != null) {
                    if (avg > profile.warnPingMs) score -= ((avg - profile.warnPingMs) / 4).coerceAtMost(35)
                    else if (avg > profile.goodPingMs) score -= ((avg - profile.goodPingMs) / 5).coerceAtMost(15)
                }
                if (jitter != null && jitter > profile.warnJitterMs) {
                    score -= ((jitter - profile.warnJitterMs) * 1.4f).roundToInt().coerceAtMost(30)
                }
                score -= (loss * 1.5f).roundToInt().coerceAtMost(45)
                score.coerceIn(5, 100)
            }
        }

        val statusLabel = when {
            !reachable -> "Unreachable"
            stabilityScore >= 85 -> "Optimal"
            stabilityScore >= 65 -> "Playable"
            stabilityScore >= 40 -> "Lag Risk"
            else -> "Unstable"
        }

        return GameProbeSummary(
            profile = profile,
            reachable = reachable,
            pingMs = avg,
            jitterMs = jitter,
            packetLossPercent = loss,
            dnsResponseMs = dnsMs,
            stabilityScore = stabilityScore,
            statusLabel = statusLabel,
            sampleRttsMs = stats.sampleRttsMs,
        )
    }

    private fun analyzeRoutingPath(
        network: Network?,
        interfaceInfo: InterfaceDiagnostics,
        anycastAvgMs: Int?,
        gameAvgMs: Int?,
    ): RoutingDiagnostics {
        val ipv4Rtt = singleTcpConnectRtt(network, "1.1.1.1", 443, 1400)
        val ipv6Rtt = if (interfaceInfo.ipv6Addresses.isNotEmpty()) {
            singleTcpConnectRtt(network, "2606:4700:4700::1111", 443, 1400)
        } else {
            null
        }

        val ipv4Ok = ipv4Rtt != null
        val ipv6Ok = ipv6Rtt != null
        val hasDualStackMismatch = interfaceInfo.ipv6Addresses.isNotEmpty() &&
            ((ipv4Ok && !ipv6Ok) || (ipv4Rtt != null && ipv6Rtt != null && abs(ipv6Rtt - ipv4Rtt) > 65))

        val gwMs = interfaceInfo.gatewayRttMs
        val upstreamElevated = (anycastAvgMs != null && gameAvgMs != null && (gameAvgMs - anycastAvgMs) > 85) ||
            (gwMs != null && anycastAvgMs != null && gwMs < 15 && anycastAvgMs > 100)

        val summary = when {
            !ipv4Ok && !ipv6Ok -> "Upstream path unreachable across IPv4 and IPv6"
            hasDualStackMismatch && !ipv6Ok -> "IPv6 address assigned on interface but IPv6 internet route failed"
            hasDualStackMismatch -> "IPv4 (${ipv4Rtt}ms) vs IPv6 (${ipv6Rtt}ms) path latency divergence detected"
            upstreamElevated -> "Local hop is healthy, but upstream/regional routing adds high latency"
            gwMs != null && gwMs > 30 -> "Elevated local Wi-Fi/gateway latency (${gwMs}ms) before reaching ISP"
            else -> "Routing path consistent across local edge and game services"
        }

        return RoutingDiagnostics(
            ipv4Reachable = ipv4Ok,
            ipv6Reachable = ipv6Ok,
            ipv4AvgMs = ipv4Rtt,
            ipv6AvgMs = ipv6Rtt,
            hasDualStackMismatch = hasDualStackMismatch,
            localGatewayMs = gwMs,
            anycastEdgeMs = anycastAvgMs,
            gameEndpointMs = gameAvgMs,
            upstreamRoutingElevated = upstreamElevated,
            summary = summary,
        )
    }

    private suspend fun sampleBackgroundTraffic(): BackgroundTrafficInfo {
        val uid = Process.myUid()
        val totalStart = safeTrafficTotal()
        val appStart = safeUidTotal(uid)
        val t0 = SystemClock.elapsedRealtime()
        delay(1100)
        val dtSec = ((SystemClock.elapsedRealtime() - t0).coerceAtLeast(200)) / 1000.0
        val totalEnd = safeTrafficTotal()
        val appEnd = safeUidTotal(uid)

        val totalDeltaBytes = (totalEnd - totalStart).coerceAtLeast(0L)
        val appDeltaBytes = (appEnd - appStart).coerceAtLeast(0L)
        val competingBytes = (totalDeltaBytes - appDeltaBytes).coerceAtLeast(0L)

        val totalKbps = (totalDeltaBytes / 1024.0) / dtSec
        val appKbps = (appDeltaBytes / 1024.0) / dtSec
        val competingKbps = (competingBytes / 1024.0) / dtSec

        val hasUsageStats = hasUsageStatsPermission(context)
        val topApps = if (hasUsageStats) queryTopBackgroundApps() else emptyList()

        return BackgroundTrafficInfo(
            totalDeviceKbps = (totalKbps * 10).roundToInt() / 10.0,
            thisAppKbps = (appKbps * 10).roundToInt() / 10.0,
            competingBackgroundKbps = (competingKbps * 10).roundToInt() / 10.0,
            isHighBackgroundLoad = competingKbps >= 180.0,
            hasUsageStatsAccess = hasUsageStats,
            topApps = topApps,
        )
    }

    private fun queryTopBackgroundApps(): List<BackgroundAppUsage> {
        return try {
            val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
                ?: return emptyList()
            val end = System.currentTimeMillis()
            val start = end - TimeUnit.MINUTES.toMillis(20)
            val usageByUid = mutableMapOf<Int, Long>()

            for (networkType in listOf(ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE)) {
                try {
                    @Suppress("DEPRECATION")
                    val stats: NetworkStats = nsm.querySummary(networkType, null, start, end)
                    val bucket = NetworkStats.Bucket()
                    while (stats.hasNextBucket()) {
                        stats.getNextBucket(bucket)
                        val bytes = bucket.rxBytes + bucket.txBytes
                        if (bucket.uid > 10000 && bucket.uid != Process.myUid() && bytes > 0) {
                            usageByUid[bucket.uid] = (usageByUid[bucket.uid] ?: 0L) + bytes
                        }
                    }
                    stats.close()
                } catch (_: Exception) {
                }
            }

            val pm = context.packageManager
            usageByUid.entries
                .sortedByDescending { it.value }
                .take(4)
                .mapNotNull { (uid, bytes) ->
                    val mb = (bytes / (1024.0 * 1024.0))
                    if (mb < 0.2) return@mapNotNull null
                    val pkg = pm.getPackagesForUid(uid)?.firstOrNull() ?: "uid.$uid"
                    val label = try {
                        val appInfo = pm.getApplicationInfo(pkg, 0)
                        pm.getApplicationLabel(appInfo).toString()
                    } catch (_: PackageManager.NameNotFoundException) {
                        pkg
                    }
                    BackgroundAppUsage(
                        packageName = pkg,
                        appLabel = label,
                        recentMegabytes = (mb * 10).roundToInt() / 10.0,
                    )
                }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun safeTrafficTotal(): Long {
        val rx = TrafficStats.getTotalRxBytes().let { if (it == TrafficStats.UNSUPPORTED.toLong()) 0L else it }
        val tx = TrafficStats.getTotalTxBytes().let { if (it == TrafficStats.UNSUPPORTED.toLong()) 0L else it }
        return rx + tx
    }

    private fun safeUidTotal(uid: Int): Long {
        val rx = TrafficStats.getUidRxBytes(uid).let { if (it == TrafficStats.UNSUPPORTED.toLong()) 0L else it }
        val tx = TrafficStats.getUidTxBytes(uid).let { if (it == TrafficStats.UNSUPPORTED.toLong()) 0L else it }
        return rx + tx
    }

    private fun resolveHostIp(network: Network?, host: String): String? {
        return try {
            val addrs = if (network != null) network.getAllByName(host) else InetAddress.getAllByName(host)
            addrs.firstOrNull { it is Inet4Address }?.hostAddress
                ?: addrs.firstOrNull()?.hostAddress
        } catch (_: Exception) {
            null
        }
    }

    private fun singleTcpConnectRtt(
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
            (SystemClock.elapsedRealtime() - start).toInt().coerceAtLeast(1)
        } catch (_: Exception) {
            null
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun computeJitter(rtts: List<Int>): Int? {
        if (rtts.size < 2) return if (rtts.size == 1) 0 else null
        var diffSum = 0.0
        for (i in 1 until rtts.size) {
            diffSum += abs(rtts[i] - rtts[i - 1])
        }
        return (diffSum / (rtts.size - 1)).roundToInt()
    }

    private fun computeHealthScore(
        hasInternet: Boolean,
        isValidated: Boolean,
        isCaptive: Boolean,
        sysDnsOk: Boolean,
        sysDnsMs: Int?,
        coreLatency: LatencyProbeStats,
        gameSummary: GameProbeSummary,
        interruptions: Int,
        bgTraffic: BackgroundTrafficInfo,
        radioInfo: RadioStabilityInfo,
    ): Int {
        if (!hasInternet) return 0
        if (isCaptive) return 18
        if (!isValidated && coreLatency.probesSucceeded == 0) return 10

        var score = 100
        if (!isValidated) score -= 22
        if (!sysDnsOk) score -= 28
        else if (sysDnsMs != null && sysDnsMs > 90) {
            score -= ((sysDnsMs - 90) / 10).coerceAtMost(16)
        }

        val effectivePing = gameSummary.pingMs ?: coreLatency.avgPingMs
        if (effectivePing == null) {
            score -= 35
        } else if (effectivePing > gameSummary.profile.goodPingMs) {
            score -= ((effectivePing - gameSummary.profile.goodPingMs) / 5).coerceAtMost(26)
        }

        val effectiveJitter = maxOf(coreLatency.jitterMs ?: 0, gameSummary.jitterMs ?: 0)
        if (effectiveJitter > gameSummary.profile.warnJitterMs) {
            score -= ((effectiveJitter - gameSummary.profile.warnJitterMs) * 1.1f).roundToInt().coerceAtMost(22)
        }

        val maxLoss = maxOf(coreLatency.packetLossPercent, gameSummary.packetLossPercent)
        score -= (maxLoss * 1.2f).roundToInt().coerceAtMost(38)

        if (interruptions > 0) score -= (interruptions * 14).coerceAtMost(28)
        if (bgTraffic.isHighBackgroundLoad) score -= 10
        if (radioInfo.isUnstable5gSuspected) score -= 10

        return score.coerceIn(5, 100)
    }

    companion object {
        fun hasUsageStatsPermission(context: Context): Boolean {
            return try {
                val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    appOps.unsafeCheckOpNoThrow(
                        AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(),
                        context.packageName,
                    )
                } else {
                    @Suppress("DEPRECATION")
                    appOps.checkOpNoThrow(
                        AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(),
                        context.packageName,
                    )
                }
                mode == AppOpsManager.MODE_ALLOWED
            } catch (_: Exception) {
                false
            }
        }
    }
}
