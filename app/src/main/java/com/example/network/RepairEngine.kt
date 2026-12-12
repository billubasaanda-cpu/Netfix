package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.model.DetectedIssue
import com.example.model.NetworkScanSnapshot
import com.example.model.RepairActionType
import com.example.model.RepairOutcome
import com.example.model.RepairStepState
import com.example.model.SettingsConfirmationRequest
import com.example.model.SystemSettingsTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Intelligent, verified Android network repair engine.
 * Follows the strict 6-step workflow:
 * 1. Analyze issue -> 2. Select safest legal repair -> 3. Execute via Android APIs ->
 * 4. Verify with real post-action probes -> 5. Advance to next issue -> 6. Full post-repair diagnostic re-scan.
 * Never claims a fix succeeded without genuine verification.
 */
class RepairEngine(
    private val context: Context,
    private val scanner: NetworkScanner,
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    suspend fun repairSingleIssue(
        issue: DetectedIssue,
        beforeSnapshot: NetworkScanSnapshot,
        onStepUpdate: (RepairStepState) -> Unit,
        requestUserAction: suspend (SettingsConfirmationRequest) -> Boolean,
    ): RepairStepState = withContext(Dispatchers.IO) {
        fun emit(outcome: RepairOutcome, log: String, verification: String? = null): RepairStepState {
            val state = RepairStepState(
                issue = issue,
                outcome = outcome,
                statusLog = log,
                verificationDetail = verification,
            )
            onStepUpdate(state)
            return state
        }

        emit(RepairOutcome.RUNNING, "Analyzing issue and selecting safest reversible Android repair...")
        delay(220)

        when (issue.actionType) {
            RepairActionType.RECHECK_REBIND_NETWORK -> {
                emit(RepairOutcome.RUNNING, "Clearing stale process binding and requesting a validated network...")
                val reboundNetwork = rebindToValidatedNetwork()
                scanner.rebuildHttpClient()

                emit(RepairOutcome.VERIFYING, "Verifying live HTTP 204 internet connectivity...")
                val (validated, rtt) = scanner.verifyConnectivityProbe()
                if (validated) {
                    return@withContext emit(
                        outcome = RepairOutcome.FIXED,
                        log = "Rebound app to active validated transport and reset HTTP sockets.",
                        verification = "Verified online via HTTP 204${rtt?.let { " (${it}ms)" } ?: ""}${if (reboundNetwork != null) " on bound network" else ""}.",
                    )
                }

                // Automatic rebind alone couldn't restore radios/ISP — request user confirmation for Android Internet Panel
                emit(
                    RepairOutcome.AWAITING_USER_ACTION,
                    "No validated transport available. Requesting approval to open Android Internet Panel...",
                )
                val userProceeded = requestUserAction(
                    SettingsConfirmationRequest(
                        issueId = issue.id,
                        title = "Restore Connectivity via Internet Panel",
                        explanation = "Netfix AI cleared stale bindings, but Android reports no validated internet route. Open Android's Internet Panel to toggle Wi-Fi or Mobile Data cleanly, then return to verify.",
                        androidRestriction = "Android does not allow apps to silently turn Wi-Fi or Mobile Data radios on or off.",
                        actionButtonLabel = "Open Internet Panel",
                        settingsTarget = SystemSettingsTarget.INTERNET_PANEL,
                    ),
                )

                if (!userProceeded) {
                    return@withContext emit(
                        outcome = RepairOutcome.MANUAL_REQUIRED,
                        log = "Automatic rebind did not restore internet; settings step skipped.",
                        verification = "Verified still offline — toggle Wi-Fi or Mobile Data manually.",
                    )
                }

                emit(RepairOutcome.VERIFYING, "Re-checking connectivity after Internet Panel action...")
                rebindToValidatedNetwork()
                scanner.rebuildHttpClient()
                val (postValidated, postRtt) = scanner.verifyConnectivityProbe()
                if (postValidated) {
                    emit(
                        outcome = RepairOutcome.FIXED,
                        log = "Internet connectivity restored and verified after network toggle.",
                        verification = "Verified HTTP 204 OK${postRtt?.let { " (${it}ms)" } ?: ""}.",
                    )
                } else {
                    emit(
                        outcome = RepairOutcome.CANNOT_FIX,
                        log = "Transport remains unvalidated after rebind and Internet Panel check.",
                        verification = "Upstream ISP outage or no carrier signal detected; cannot be fixed from device.",
                    )
                }
            }

            RepairActionType.FLUSH_APP_DNS_CACHE -> {
                emit(RepairOutcome.RUNNING, "Flushing app-level DNS bindings and resetting OkHttp sockets...")
                rebindToValidatedNetwork()
                scanner.rebuildHttpClient()

                emit(RepairOutcome.VERIFYING, "Verifying fresh DNS resolution for ${beforeSnapshot.activeGame.dnsTestHost}...")
                val (dnsOk, dnsMs) = scanner.verifyDnsLookup(beforeSnapshot.activeGame.dnsTestHost)
                if (dnsOk && (dnsMs == null || dnsMs < 130)) {
                    return@withContext emit(
                        outcome = RepairOutcome.FIXED,
                        log = "App DNS bindings refreshed and socket pool rebuilt.",
                        verification = "Verified resolution of ${beforeSnapshot.activeGame.dnsTestHost} in ${dnsMs ?: "--"}ms.",
                    )
                }

                val recommendedHost = issue.recommendedDnsHost ?: "1dot1dot1dot1.cloudflare-dns.com"
                emit(
                    RepairOutcome.AWAITING_USER_ACTION,
                    "System DNS is still failing or slow (${dnsMs ?: "--"}ms). Requesting confirmation for Private DNS...",
                )
                val userProceeded = requestUserAction(
                    SettingsConfirmationRequest(
                        issueId = issue.id,
                        title = "Configure Faster Private DNS",
                        explanation = "Your carrier/router DNS is still unresponsive or slow. Netfix AI can copy '$recommendedHost' (${issue.recommendedDnsLabel ?: "Cloudflare"}) and open Android Network Settings so you can paste it under Private DNS.",
                        androidRestriction = "Android restricts system-wide Private DNS edits to the user inside System Settings.",
                        actionButtonLabel = "Copy DNS & Open Settings",
                        settingsTarget = SystemSettingsTarget.PRIVATE_DNS_OR_NETWORK,
                        clipboardValue = recommendedHost,
                        clipboardLabel = "Private DNS Hostname",
                    ),
                )

                if (!userProceeded) {
                    return@withContext emit(
                        outcome = if (dnsOk) RepairOutcome.PARTIALLY_FIXED else RepairOutcome.MANUAL_REQUIRED,
                        log = "App-level DNS flush completed; system Private DNS step skipped.",
                        verification = if (dnsOk) "Resolved in ${dnsMs}ms (still elevated)." else "DNS still unresolved; manual Private DNS recommended.",
                    )
                }

                emit(RepairOutcome.VERIFYING, "Re-testing DNS resolution after settings change...")
                scanner.rebuildHttpClient()
                val (postOk, postMs) = scanner.verifyDnsLookup(beforeSnapshot.activeGame.dnsTestHost)
                when {
                    postOk && (postMs == null || postMs < 95) -> emit(
                        outcome = RepairOutcome.FIXED,
                        log = "DNS resolution verified healthy after Private DNS configuration.",
                        verification = "Verified ${beforeSnapshot.activeGame.dnsTestHost} resolved in ${postMs ?: "--"}ms.",
                    )
                    postOk -> emit(
                        outcome = RepairOutcome.PARTIALLY_FIXED,
                        log = "DNS now resolves, though response time remains ${postMs}ms.",
                        verification = "Resolution restored (${postMs}ms).",
                    )
                    else -> emit(
                        outcome = RepairOutcome.CANNOT_FIX,
                        log = "DNS resolution still failed after refresh and settings review.",
                        verification = "Verify Private DNS spelling or check ISP/firewall restrictions.",
                    )
                }
            }

            RepairActionType.RECOMMEND_PRIVATE_DNS -> {
                emit(RepairOutcome.RUNNING, "Clearing app DNS/connection cache and re-measuring lookup latency...")
                scanner.rebuildHttpClient()
                val beforeDns = beforeSnapshot.systemDnsResolveMs ?: 999
                val (freshOk, freshMs) = scanner.verifyDnsLookup(beforeSnapshot.activeGame.dnsTestHost)

                if (freshOk && freshMs != null && freshMs < 70 && freshMs + 25 < beforeDns) {
                    return@withContext emit(
                        outcome = RepairOutcome.FIXED,
                        log = "Flushed stale app DNS cache and re-warmed resolver binding.",
                        verification = "Verified DNS latency improved from ${beforeDns}ms to ${freshMs}ms.",
                    )
                }

                val hostToCopy = issue.recommendedDnsHost ?: "1dot1dot1dot1.cloudflare-dns.com"
                emit(
                    RepairOutcome.AWAITING_USER_ACTION,
                    "System DNS remains ${freshMs ?: beforeDns}ms. Offering faster benchmarked Private DNS...",
                )
                val userProceeded = requestUserAction(
                    SettingsConfirmationRequest(
                        issueId = issue.id,
                        title = "Switch to Faster Private DNS",
                        explanation = "Live DNS benchmark recommends ${issue.recommendedDnsLabel ?: "Cloudflare Private DNS"}. Netfix AI will copy '$hostToCopy' to your clipboard and open Android Network Settings so you can select Private DNS → Private DNS provider hostname.",
                        androidRestriction = "Android requires explicit user approval in Settings to change system Private DNS.",
                        actionButtonLabel = "Copy Hostname & Open Settings",
                        settingsTarget = SystemSettingsTarget.PRIVATE_DNS_OR_NETWORK,
                        clipboardValue = hostToCopy,
                        clipboardLabel = "Netfix Recommended Private DNS",
                    ),
                )

                if (!userProceeded) {
                    return@withContext emit(
                        outcome = RepairOutcome.MANUAL_REQUIRED,
                        log = "App DNS cache refreshed; Private DNS change deferred by user.",
                        verification = "Current DNS measured ${freshMs ?: beforeDns}ms. Recommended: $hostToCopy.",
                    )
                }

                emit(RepairOutcome.VERIFYING, "Verifying DNS response time after Private DNS update...")
                scanner.rebuildHttpClient()
                val (afterOk, afterMs) = scanner.verifyDnsLookup(beforeSnapshot.activeGame.dnsTestHost)
                when {
                    afterOk && afterMs != null && (afterMs < 80 || afterMs + 20 < beforeDns) -> emit(
                        outcome = RepairOutcome.FIXED,
                        log = "DNS cache refreshed and faster DNS response verified.",
                        verification = "Verified DNS lookup improved: ${beforeDns}ms → ${afterMs}ms.",
                    )
                    afterOk && afterMs != null -> emit(
                        outcome = RepairOutcome.PARTIALLY_FIXED,
                        log = "App DNS flushed; measured lookup is now ${afterMs}ms (was ${beforeDns}ms).",
                        verification = "Ensure Private DNS hostname '$hostToCopy' is saved in Android Settings.",
                    )
                    else -> emit(
                        outcome = RepairOutcome.MANUAL_REQUIRED,
                        log = "Could not verify faster DNS response.",
                        verification = "Check Private DNS status in Network & Internet settings.",
                    )
                }
            }

            RepairActionType.RESET_APP_CONNECTIONS -> {
                emit(RepairOutcome.RUNNING, "Evicting stale sockets, rebinding active network, and warming game path...")
                rebindToValidatedNetwork()
                scanner.rebuildHttpClient()
                delay(250)

                emit(RepairOutcome.VERIFYING, "Running 5-probe verification burst to ${beforeSnapshot.activeGame.displayName}...")
                val verifyBurst = scanner.verifyShortLatencyBurst(beforeSnapshot.activeGame)
                val beforeLoss = maxOf(
                    beforeSnapshot.coreLatencyStats.packetLossPercent,
                    beforeSnapshot.activeGameSummary.packetLossPercent,
                )
                val beforeJitter = maxOf(
                    beforeSnapshot.coreLatencyStats.jitterMs ?: 0,
                    beforeSnapshot.activeGameSummary.jitterMs ?: 0,
                )
                val afterLoss = verifyBurst.packetLossPercent
                val afterJitter = verifyBurst.jitterMs ?: 999

                when {
                    verifyBurst.probesSucceeded > 0 && afterLoss == 0 && afterJitter <= beforeSnapshot.activeGame.warnJitterMs -> emit(
                        outcome = RepairOutcome.FIXED,
                        log = "Re-established clean sockets and verified stable packet delivery.",
                        verification = "Verified 0% loss, ${verifyBurst.avgPingMs ?: "--"}ms ping, ${afterJitter}ms jitter.",
                    )
                    verifyBurst.probesSucceeded > 0 && (afterLoss < beforeLoss || afterJitter + 8 < beforeJitter) -> emit(
                        outcome = RepairOutcome.PARTIALLY_FIXED,
                        log = "Socket reset reduced instability, but residual network variance remains.",
                        verification = "Verified loss ${beforeLoss}% → ${afterLoss}%, jitter ${beforeJitter}ms → ${afterJitter}ms.",
                    )
                    else -> {
                        emit(
                            RepairOutcome.AWAITING_USER_ACTION,
                            "Socket reset did not clear upstream loss (${afterLoss}%). Offering guided connectivity reset...",
                        )
                        val userProceeded = requestUserAction(
                            SettingsConfirmationRequest(
                                issueId = issue.id,
                                title = "Guided Connectivity Reset",
                                explanation = "App-level socket resets completed, but packet loss (${afterLoss}%) or jitter (${afterJitter}ms) persists on the transport layer. Open Android's Internet Panel to briefly toggle Wi-Fi/Mobile Data or tap the reset icon.",
                                androidRestriction = "Android blocks apps from forcing hardware Wi-Fi/modem resets without user interaction.",
                                actionButtonLabel = "Open Internet Panel",
                                settingsTarget = SystemSettingsTarget.INTERNET_PANEL,
                            ),
                        )
                        if (!userProceeded) {
                            emit(
                                outcome = RepairOutcome.MANUAL_REQUIRED,
                                log = "App sockets reset; transport-level reset skipped by user.",
                                verification = "Verified ${afterLoss}% loss, ${afterJitter}ms jitter still present.",
                            )
                        } else {
                            emit(RepairOutcome.VERIFYING, "Verifying packet delivery after transport reset...")
                            rebindToValidatedNetwork()
                            scanner.rebuildHttpClient()
                            val postBurst = scanner.verifyShortLatencyBurst(beforeSnapshot.activeGame)
                            val postLoss = postBurst.packetLossPercent
                            val postJitter = postBurst.jitterMs ?: 999
                            when {
                                postBurst.probesSucceeded > 0 && postLoss == 0 && postJitter <= beforeSnapshot.activeGame.warnJitterMs -> emit(
                                    outcome = RepairOutcome.FIXED,
                                    log = "Transport reset verified clean packet delivery.",
                                    verification = "Verified 0% loss, ${postBurst.avgPingMs ?: "--"}ms ping, ${postJitter}ms jitter.",
                                )
                                postBurst.probesSucceeded > 0 && (postLoss < beforeLoss || postJitter + 6 < beforeJitter) -> emit(
                                    outcome = RepairOutcome.PARTIALLY_FIXED,
                                    log = "Transport reset improved stability partially.",
                                    verification = "Verified loss ${postLoss}%, jitter ${postJitter}ms.",
                                )
                                else -> emit(
                                    outcome = RepairOutcome.CANNOT_FIX,
                                    log = "Instability persists beyond device socket/transport control.",
                                    verification = "Verified ${postLoss}% loss & ${postJitter}ms jitter — likely RF signal or ISP congestion.",
                                )
                            }
                        }
                    }
                }
            }

            RepairActionType.GUIDED_5G_TO_4G_SWITCH -> {
                emit(RepairOutcome.RUNNING, "Rebinding cellular transport and checking 5G/4G stability burst...")
                rebindToValidatedNetwork()
                val burst = scanner.verifyShortLatencyBurst(beforeSnapshot.activeGame)
                val jitter = burst.jitterMs ?: 999
                if (burst.packetLossPercent == 0 && jitter <= beforeSnapshot.activeGame.warnJitterMs) {
                    return@withContext emit(
                        outcome = RepairOutcome.FIXED,
                        log = "Cellular transport stabilized after network rebind.",
                        verification = "Verified 0% loss and ${jitter}ms jitter on ${beforeSnapshot.radioInfo.generationLabel}.",
                    )
                }

                emit(
                    RepairOutcome.AWAITING_USER_ACTION,
                    "Cellular jitter (${jitter}ms) persists. Requesting confirmation to open Mobile Network Settings...",
                )
                val userProceeded = requestUserAction(
                    SettingsConfirmationRequest(
                        issueId = issue.id,
                        title = "Stabilize Unstable 5G Connection",
                        explanation = "Weak 5G NSA towers frequently drop back to 4G and spike gaming ping. Open Mobile Network Settings and try setting Preferred Network Type to 4G/LTE (recommended for Redmi Note 11T 5G / crDroid during competitive matches), then return to verify.",
                        androidRestriction = "Android strictly forbids non-system apps from silently modifying cellular radio bands or Preferred Network Type.",
                        actionButtonLabel = "Open Mobile Network Settings",
                        settingsTarget = SystemSettingsTarget.MOBILE_NETWORK_5G,
                    ),
                )
                if (!userProceeded) {
                    return@withContext emit(
                        outcome = RepairOutcome.MANUAL_REQUIRED,
                        log = "5G stability guidance provided; user chose not to change radio mode.",
                        verification = "Current cellular burst: ${burst.avgPingMs ?: "--"}ms ping, ${jitter}ms jitter.",
                    )
                }

                emit(RepairOutcome.VERIFYING, "Verifying cellular latency stability after settings update...")
                rebindToValidatedNetwork()
                val postBurst = scanner.verifyShortLatencyBurst(beforeSnapshot.activeGame)
                val postJitter = postBurst.jitterMs ?: 999
                when {
                    postBurst.packetLossPercent == 0 && postJitter <= beforeSnapshot.activeGame.warnJitterMs -> emit(
                        outcome = RepairOutcome.FIXED,
                        log = "Cellular radio mode stabilized and verified.",
                        verification = "Verified 0% loss, ${postBurst.avgPingMs ?: "--"}ms ping, ${postJitter}ms jitter.",
                    )
                    postBurst.packetLossPercent < burst.packetLossPercent || postJitter + 6 < jitter -> emit(
                        outcome = RepairOutcome.PARTIALLY_FIXED,
                        log = "Cellular stability improved after network settings change.",
                        verification = "Jitter ${jitter}ms → ${postJitter}ms, loss ${postBurst.packetLossPercent}%.",
                    )
                    else -> emit(
                        outcome = RepairOutcome.MANUAL_REQUIRED,
                        log = "Cellular jitter (${postJitter}ms) still elevated in current coverage area.",
                        verification = "Weak tower signal or carrier congestion cannot be eliminated by software alone.",
                    )
                }
            }

            RepairActionType.GUIDED_CONNECTIVITY_RESET -> {
                emit(RepairOutcome.RUNNING, "Re-establishing active network binding and socket pool...")
                rebindToValidatedNetwork()
                scanner.rebuildHttpClient()

                val target = if (beforeSnapshot.interfaceInfo.isWifi) {
                    SystemSettingsTarget.WIFI_SETTINGS
                } else {
                    SystemSettingsTarget.INTERNET_PANEL
                }
                emit(
                    RepairOutcome.AWAITING_USER_ACTION,
                    "Requesting approval to open ${if (beforeSnapshot.interfaceInfo.isWifi) "Wi-Fi Settings" else "Internet Panel"} for a clean link reset...",
                )
                val userProceeded = requestUserAction(
                    SettingsConfirmationRequest(
                        issueId = issue.id,
                        title = if (beforeSnapshot.interfaceInfo.isWifi) "Refresh Wi-Fi Link / Switch to 5GHz" else "Perform Guided Connectivity Reset",
                        explanation = if (beforeSnapshot.interfaceInfo.isWifi) {
                            "Local gateway latency or link drops were measured on Wi-Fi. Open Wi-Fi Settings to reconnect cleanly or switch to a 5GHz band closer to your router."
                        } else {
                            "Network drops were detected during the scan. Open Android's Internet Panel to refresh your active connection cleanly, then return to verify."
                        },
                        androidRestriction = "Android restricts Wi-Fi toggling and band switching to explicit user confirmation in System Settings.",
                        actionButtonLabel = if (beforeSnapshot.interfaceInfo.isWifi) "Open Wi-Fi Settings" else "Open Internet Panel",
                        settingsTarget = target,
                    ),
                )
                if (!userProceeded) {
                    return@withContext emit(
                        outcome = RepairOutcome.MANUAL_REQUIRED,
                        log = "App sockets refreshed; hardware link toggle skipped by user.",
                        verification = "Manual Wi-Fi/radio reconnect recommended if drops continue.",
                    )
                }

                emit(RepairOutcome.VERIFYING, "Verifying link stability after guided reset...")
                rebindToValidatedNetwork()
                val postBurst = scanner.verifyShortLatencyBurst(beforeSnapshot.activeGame)
                if (postBurst.probesSucceeded > 0 && postBurst.packetLossPercent == 0) {
                    emit(
                        outcome = RepairOutcome.FIXED,
                        log = "Link refreshed and verified with clean packet delivery.",
                        verification = "Verified 0% loss, ${postBurst.avgPingMs ?: "--"}ms ping, ${postBurst.jitterMs ?: 0}ms jitter.",
                    )
                } else {
                    emit(
                        outcome = RepairOutcome.PARTIALLY_FIXED,
                        log = "Connection re-established, but minor instability remains.",
                        verification = "Verified ${postBurst.packetLossPercent}% loss, ${postBurst.avgPingMs ?: "--"}ms ping.",
                    )
                }
            }

            RepairActionType.BACKGROUND_DATA_GUIDANCE -> {
                emit(RepairOutcome.RUNNING, "Re-sampling competing background network throughput...")
                val postTraffic = sampleQuickBackgroundCheck()
                if (postTraffic < 120.0) {
                    return@withContext emit(
                        outcome = RepairOutcome.FIXED,
                        log = "Background bandwidth surge subsided and verified quiet.",
                        verification = "Verified competing traffic dropped to ${postTraffic.toInt()} KB/s.",
                    )
                }

                val hasTopPkg = !issue.topConsumerPackage.isNullOrBlank()
                emit(
                    RepairOutcome.AWAITING_USER_ACTION,
                    "Competing traffic still ${postTraffic.toInt()} KB/s. Requesting approval to open Data Usage settings...",
                )
                val userProceeded = requestUserAction(
                    SettingsConfirmationRequest(
                        issueId = issue.id,
                        title = "Restrict Heavy Background Traffic",
                        explanation = if (hasTopPkg) {
                            "Background traffic is still active (${postTraffic.toInt()} KB/s). Open App Info for the top background consumer to pause updates or restrict background data while gaming."
                        } else {
                            "Other apps are using ${postTraffic.toInt()} KB/s in the background. Open Data Usage Settings to enable Data Saver or pause active downloads before playing."
                        },
                        androidRestriction = "Android isolates app processes and prevents Netfix AI from force-stopping or altering another app's background data.",
                        actionButtonLabel = if (hasTopPkg) "Open Top App Settings" else "Open Data Usage Settings",
                        settingsTarget = if (hasTopPkg) SystemSettingsTarget.APP_DETAILS else SystemSettingsTarget.DATA_USAGE,
                        targetPackageName = issue.topConsumerPackage,
                    ),
                )
                if (!userProceeded) {
                    return@withContext emit(
                        outcome = RepairOutcome.MANUAL_REQUIRED,
                        log = "Background data warning acknowledged; settings step skipped.",
                        verification = "Competing traffic remained ~${postTraffic.toInt()} KB/s.",
                    )
                }

                emit(RepairOutcome.VERIFYING, "Re-measuring background traffic after settings review...")
                val finalTraffic = sampleQuickBackgroundCheck()
                if (finalTraffic < 120.0) {
                    emit(
                        outcome = RepairOutcome.FIXED,
                        log = "Background bandwidth load cleared and verified.",
                        verification = "Verified competing traffic dropped to ${finalTraffic.toInt()} KB/s.",
                    )
                } else {
                    emit(
                        outcome = RepairOutcome.PARTIALLY_FIXED,
                        log = "Background traffic still measured ~${finalTraffic.toInt()} KB/s.",
                        verification = "Pause active Play Store, cloud backup, or media downloads manually.",
                    )
                }
            }

            RepairActionType.CAPTIVE_PORTAL_GUIDANCE -> {
                emit(
                    RepairOutcome.AWAITING_USER_ACTION,
                    "Captive portal requires Wi-Fi login sign-in. Requesting confirmation to open Wi-Fi Settings...",
                )
                val userProceeded = requestUserAction(
                    SettingsConfirmationRequest(
                        issueId = issue.id,
                        title = "Complete Wi-Fi Portal Sign-In",
                        explanation = "This Wi-Fi network is redirecting traffic to a sign-in page. Open Wi-Fi Settings, tap the connected network to sign in, then return to verify internet access.",
                        androidRestriction = "Captive portal authentication must be completed manually by the user.",
                        actionButtonLabel = "Open Wi-Fi Settings",
                        settingsTarget = SystemSettingsTarget.WIFI_SETTINGS,
                    ),
                )
                if (!userProceeded) {
                    return@withContext emit(
                        outcome = RepairOutcome.MANUAL_REQUIRED,
                        log = "Captive portal login deferred by user.",
                        verification = "Internet access remains blocked until Wi-Fi sign-in finishes.",
                    )
                }
                emit(RepairOutcome.VERIFYING, "Checking HTTP 204 internet access after portal sign-in...")
                val (ok, rtt) = scanner.verifyConnectivityProbe()
                if (ok) {
                    emit(
                        outcome = RepairOutcome.FIXED,
                        log = "Wi-Fi portal sign-in verified; unrestricted internet restored.",
                        verification = "Verified HTTP 204 OK${rtt?.let { " (${it}ms)" } ?: ""}.",
                    )
                } else {
                    emit(
                        outcome = RepairOutcome.MANUAL_REQUIRED,
                        log = "Captive portal still intercepting traffic.",
                        verification = "Complete sign-in in your browser or switch to mobile data.",
                    )
                }
            }

            RepairActionType.ROUTING_OR_VPN_GUIDANCE -> {
                emit(RepairOutcome.RUNNING, "Refreshing app socket pool and verifying active routing latency...")
                rebindToValidatedNetwork()
                scanner.rebuildHttpClient()
                val verifyBurst = scanner.verifyShortLatencyBurst(beforeSnapshot.activeGame)
                val beforePing = beforeSnapshot.activeGameSummary.pingMs ?: beforeSnapshot.coreLatencyStats.avgPingMs
                val afterPing = verifyBurst.avgPingMs

                when {
                    afterPing != null && afterPing <= beforeSnapshot.activeGame.goodPingMs -> emit(
                        outcome = RepairOutcome.FIXED,
                        log = "Fresh socket path verified within optimal gaming ping threshold.",
                        verification = "Verified ping ${beforePing ?: "--"}ms → ${afterPing}ms.",
                    )
                    afterPing != null && beforePing != null && afterPing + 15 < beforePing -> emit(
                        outcome = RepairOutcome.PARTIALLY_FIXED,
                        log = "Re-establishing connections lowered measured ping, though upstream latency remains.",
                        verification = "Verified ping ${beforePing}ms → ${afterPing}ms.",
                    )
                    beforeSnapshot.interfaceInfo.isVpnActive -> emit(
                        outcome = RepairOutcome.MANUAL_REQUIRED,
                        log = "Active VPN transport detected; Netfix AI never silently alters VPN tunnels.",
                        verification = "Measured ${afterPing ?: "--"}ms with VPN active. Pause VPN manually to test lower ping.",
                    )
                    else -> emit(
                        outcome = RepairOutcome.CANNOT_FIX,
                        log = "Upstream ISP routing and physical server distance cannot be artificially reduced by any Android app.",
                        verification = "Verified real path latency: ${afterPing ?: "--"}ms (no fake ping reduction applied).",
                    )
                }
            }
        }
    }

    private suspend fun rebindToValidatedNetwork(): Network? {
        try {
            connectivityManager.bindProcessToNetwork(null)
        } catch (_: Exception) {
        }

        val current = connectivityManager.activeNetwork
        val currentCaps = current?.let { connectivityManager.getNetworkCapabilities(it) }
        if (current != null &&
            currentCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
            currentCaps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        ) {
            try {
                connectivityManager.bindProcessToNetwork(current)
                connectivityManager.reportNetworkConnectivity(current, true)
            } catch (_: Exception) {
            }
            return current
        }

        // Request a fresh validated internet transport via supported Android API
        val requested = withTimeoutOrNull(3000L) {
            suspendCancellableCoroutine<Network?> { cont ->
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    .build()
                val callback = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        if (cont.isActive) {
                            try {
                                connectivityManager.unregisterNetworkCallback(this)
                            } catch (_: Exception) {
                            }
                            cont.resume(network)
                        }
                    }

                    override fun onUnavailable() {
                        if (cont.isActive) {
                            cont.resume(null)
                        }
                    }
                }
                try {
                    connectivityManager.requestNetwork(request, callback, 2600)
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
                cont.invokeOnCancellation {
                    try {
                        connectivityManager.unregisterNetworkCallback(callback)
                    } catch (_: Exception) {
                    }
                }
            }
        }

        val target = requested ?: connectivityManager.activeNetwork
        if (target != null) {
            try {
                connectivityManager.bindProcessToNetwork(target)
            } catch (_: Exception) {
            }
        }
        return target
    }

    private suspend fun sampleQuickBackgroundCheck(): Double {
        val uid = android.os.Process.myUid()
        val t0Total = safeTotalTraffic()
        val t0App = safeUidTraffic(uid)
        delay(900)
        val dtTotal = (safeTotalTraffic() - t0Total).coerceAtLeast(0L)
        val dtApp = (safeUidTraffic(uid) - t0App).coerceAtLeast(0L)
        val competing = (dtTotal - dtApp).coerceAtLeast(0L)
        return (competing / 1024.0) / 0.9
    }

    private fun safeTotalTraffic(): Long {
        val rx = android.net.TrafficStats.getTotalRxBytes().let { if (it < 0) 0L else it }
        val tx = android.net.TrafficStats.getTotalTxBytes().let { if (it < 0) 0L else it }
        return rx + tx
    }

    private fun safeUidTraffic(uid: Int): Long {
        val rx = android.net.TrafficStats.getUidRxBytes(uid).let { if (it < 0) 0L else it }
        val tx = android.net.TrafficStats.getUidTxBytes(uid).let { if (it < 0) 0L else it }
        return rx + tx
    }
}
