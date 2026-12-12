package com.example.nexus.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CloudHistoryUiState
import com.example.model.SystemSettingsTarget
import com.example.network.SystemSettingsNavigator
import com.example.nexus.model.UpdateStatus
import com.example.nexus.viewmodel.NexusUiState
import com.example.ui.components.MinimalCard
import com.example.ui.components.MonospaceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryRow
import com.example.ui.theme.LocalNexusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolsHubScreen(
    uiState: NexusUiState,
    allowedAdbCommands: List<String>,
    signedInUserName: String?,
    isFirebaseAvailable: Boolean,
    onRunNetworkLab: () -> Unit,
    onUpdateAdbUrl: (String) -> Unit,
    onTestAdbBridge: () -> Unit,
    onRunAdbCommand: (String) -> Unit,
    onRefreshPrivileges: () -> Unit,
    onVerifyRoot: () -> Unit,
    onUpdateCustomFeedUrl: (String) -> Unit,
    onCheckUpdates: () -> Unit,
    onGoogleSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onSaveScanToCloud: () -> Unit,
    onDeleteCloudReport: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Network Lab", "Access", "Updates")
    val context = LocalContext.current
    val semantic = LocalNexusColors.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Column {
                Text(
                    text = "Lab & Tools",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Network diagnostics, authorized Android access layers, updates, and optional cloud backup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { idx, title ->
                    SegmentedButton(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                        modifier = Modifier.testTag("tools_tab_$idx"),
                    ) {
                        Text(title, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        when (selectedTab) {
            // 1. NETWORK LAB (DNS, Latency, Packet Loss, Wi-Fi, Mobile, Stability, Honest VPN)
            0 -> {
                item {
                    val net = uiState.networkLabSnapshot
                    val t = uiState.telemetry
                    MinimalCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Network Diagnostics",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            MonospaceBadge(
                                text = if (t.networkConnected) t.networkTransportLabel.uppercase() else "OFFLINE",
                                accentColor = if (t.networkConnected) semantic.healthy else semantic.critical,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onRunNetworkLab,
                            enabled = !uiState.isRunningNetworkLab,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("run_network_lab_button"),
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            if (uiState.isRunningNetworkLab) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Running Probes...", style = MaterialTheme.typography.labelLarge)
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Dns,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Run Full Network Lab Test", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        if (net != null) {
                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(color = semantic.hairline)
                            Spacer(modifier = Modifier.height(6.dp))
                            TelemetryRow(
                                label = "Average Latency",
                                value = net.coreLatencyStats.avgPingMs?.let { "$it ms (min ${net.coreLatencyStats.minPingMs ?: "--"} / max ${net.coreLatencyStats.maxPingMs ?: "--"})" } ?: "Unreachable",
                            )
                            TelemetryRow(
                                label = "Jitter",
                                value = net.coreLatencyStats.jitterMs?.let { "$it ms" } ?: "N/A",
                            )
                            TelemetryRow(
                                label = "Packet Loss",
                                value = "${net.coreLatencyStats.packetLossPercent}% (${net.coreLatencyStats.probesSucceeded}/${net.coreLatencyStats.probesSent} ok)",
                                valueColor = when {
                                    net.coreLatencyStats.packetLossPercent >= 15 -> semantic.critical
                                    net.coreLatencyStats.packetLossPercent >= 4 -> semantic.warning
                                    else -> semantic.healthy
                                },
                            )
                            TelemetryRow(
                                label = "Connection Stability",
                                value = if (net.interruptionsDuringScan == 0 && net.coreLatencyStats.packetLossPercent < 4) {
                                    "Stable (0 flaps)"
                                } else {
                                    "Unstable (${net.interruptionsDuringScan} flap(s))"
                                },
                                showDivider = false,
                            )
                        } else {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Live TCP RTT: ${t.livePingMs?.let { "$it ms" } ?: "Probing..."} · Run the Network Lab test for full DNS, jitter, packet loss, Wi-Fi, and mobile diagnostics.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Wi-Fi & Mobile Transport Details
                item {
                    val net = uiState.networkLabSnapshot
                    val t = uiState.telemetry
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(title = "Wi-Fi & Mobile Diagnostics")
                        MinimalCard {
                            TelemetryRow(
                                label = "Active Transport",
                                value = net?.interfaceInfo?.transportLabel ?: t.networkTransportLabel,
                            )
                            TelemetryRow(
                                label = "Interface / MTU",
                                value = if (net != null) {
                                    "${net.interfaceInfo.interfaceName ?: "Default"} · MTU ${if (net.interfaceInfo.mtu > 0) net.interfaceInfo.mtu else "Auto"}"
                                } else {
                                    "Run Network Lab test"
                                },
                            )
                            TelemetryRow(
                                label = "Mobile Radio",
                                value = net?.radioInfo?.let { "${it.generationLabel} · ${it.signalNote}" }
                                    ?: if (uiState.hasPhoneStatePermission) "Ready to measure" else "Grant optional Phone State for 4G/5G detail",
                            )
                            TelemetryRow(
                                label = "Dual-Stack (IPv4/IPv6)",
                                value = net?.routingInfo?.let {
                                    "IPv4 ${if (it.ipv4Reachable) "${it.ipv4AvgMs ?: "--"}ms" else "No"} · IPv6 ${if (it.ipv6Reachable) "${it.ipv6AvgMs ?: "--"}ms" else "No"}"
                                } ?: "Run Network Lab test",
                            )
                            TelemetryRow(
                                label = "Metered / Private DNS",
                                value = "${if (net?.interfaceInfo?.isMetered == true) "Metered" else "Unmetered"} · ${t.privateDnsHost ?: "Automatic"}",
                                showDivider = false,
                            )
                        }
                    }
                }

                // DNS Resolution Benchmark Table
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(title = "DNS Resolution Benchmark")
                        MinimalCard {
                            if (uiState.dnsBenchmarks.isEmpty()) {
                                Text(
                                    text = "Run Network Lab to benchmark your system resolver against Cloudflare (1.1.1.1), Google (8.8.8.8), and Quad9 (9.9.9.9).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                uiState.dnsBenchmarks.forEachIndexed { idx, dns ->
                                    TelemetryRow(
                                        label = dns.providerName + if (dns.isSystemDefault) " (Active)" else "",
                                        value = if (dns.reachable && dns.latencyMs != null) {
                                            "${dns.latencyMs} ms · ${dns.resolverIp}"
                                        } else {
                                            "Timeout · ${dns.resolverIp}"
                                        },
                                        valueColor = if (dns.reachable) MaterialTheme.colorScheme.onSurface else semantic.critical,
                                        showDivider = idx < uiState.dnsBenchmarks.lastIndex,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    SystemSettingsNavigator.openSettings(
                                        context,
                                        SystemSettingsTarget.PRIVATE_DNS_OR_NETWORK,
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("open_private_dns_settings_button"),
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text("Open Android Private DNS Settings", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                // Optional VPN Diagnostics (Explicit Honesty Notice)
                item {
                    val t = uiState.telemetry
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(title = "VPN Diagnostics")
                        MinimalCard {
                            TelemetryRow(
                                label = "VPN Tunnel State",
                                value = if (t.vpnActive) "Active VPN Detected" else "Inactive",
                                valueColor = if (t.vpnActive) semantic.warning else semantic.healthy,
                                showDivider = false,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Important: A VPN does NOT automatically improve gaming ping. VPN encryption and relay hops frequently increase latency unless your ISP has a broken route to a specific region.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = {
                                    SystemSettingsNavigator.openSettings(
                                        context,
                                        SystemSettingsTarget.VPN_SETTINGS,
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("open_vpn_settings_button"),
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text("Manage Android VPN Settings", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            // 2. ADVANCED ANDROID ACCESS (Normal / ADB / Shizuku / Root)
            1 -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(title = "Level 1 · Normal Access")
                        MinimalCard {
                            TelemetryRow(
                                label = "Standard Android APIs",
                                value = "Active",
                                valueColor = semantic.healthy,
                            )
                            TelemetryRow(
                                label = "Developer Options",
                                value = if (uiState.telemetry.developerOptionsEnabled) "Enabled" else "Disabled",
                            )
                            TelemetryRow(
                                label = "USB / Wireless ADB",
                                value = if (uiState.telemetry.adbEnabled) "Enabled" else "Disabled",
                                showDivider = false,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    SystemSettingsNavigator.openSettings(
                                        context,
                                        SystemSettingsTarget.DEVELOPER_OPTIONS,
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("open_developer_options_button"),
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text("Open Developer Options", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(
                            title = "Level 2 · Authorized ADB Bridge",
                            trailing = if (uiState.adbBridgeConnected) "CONNECTED" else "DISCONNECTED",
                        )
                        MinimalCard {
                            Text(
                                text = "Connect to an explicitly authorized local ADB companion bridge (PC or Termux Wireless Debugging). Only allowlisted read-only diagnostic commands are permitted. Connections are never simulated.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = uiState.adbBridgeUrl,
                                onValueChange = onUpdateAdbUrl,
                                label = { Text("ADB Bridge Endpoint URL") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("adb_bridge_url_input"),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = onTestAdbBridge,
                                enabled = !uiState.isTestingAdbBridge,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("test_adb_bridge_button"),
                                shape = MaterialTheme.shapes.small,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            ) {
                                Text(
                                    text = if (uiState.isTestingAdbBridge) "Testing Bridge..." else "Verify ADB Bridge Connection",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }

                            if (!uiState.adbBridgeStatusMessage.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = uiState.adbBridgeStatusMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.adbBridgeConnected) semantic.healthy else semantic.warning,
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "ALLOWLISTED DIAGNOSTIC COMMANDS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                allowedAdbCommands.forEach { cmd ->
                                    OutlinedButton(
                                        onClick = { onRunAdbCommand(cmd) },
                                        modifier = Modifier.height(48.dp),
                                        shape = MaterialTheme.shapes.small,
                                        contentPadding = PaddingValues(horizontal = 10.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Terminal,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(cmd, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }

                            if (uiState.adbCommandHistory.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(color = semantic.hairline)
                                Spacer(modifier = Modifier.height(10.dp))
                                val latest = uiState.adbCommandHistory.first()
                                Text(
                                    text = "$ ${latest.command}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = latest.explanation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, semantic.hairline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = latest.output,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (latest.succeeded) semantic.healthy else semantic.warning,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    val shizuku = uiState.shizukuStatus
                    val root = uiState.rootStatus
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(title = "Level 3 · Shizuku & Root Detection")
                        MinimalCard {
                            TelemetryRow(
                                label = "Shizuku Manager",
                                value = when {
                                    shizuku == null -> "Checking..."
                                    shizuku.isInstalled -> "Installed (v${shizuku.versionName ?: "?"})"
                                    else -> "Not Installed"
                                },
                            )
                            if (shizuku != null) {
                                Text(
                                    text = shizuku.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            TelemetryRow(
                                label = "Root (Magisk / su)",
                                value = when {
                                    root == null -> "Checking..."
                                    root.isAuthorized -> "Authorized (uid=0)"
                                    root.suBinaryFound -> "su Binary Found (Unconfirmed)"
                                    else -> "Not Detected"
                                },
                                showDivider = false,
                            )
                            if (root != null) {
                                Text(
                                    text = root.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onRefreshPrivileges,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("recheck_privileges_button"),
                                    shape = MaterialTheme.shapes.small,
                                ) {
                                    Text("Re-check", style = MaterialTheme.typography.labelLarge)
                                }
                                if (root?.suBinaryFound == true) {
                                    Button(
                                        onClick = onVerifyRoot,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("verify_root_button"),
                                        shape = MaterialTheme.shapes.small,
                                    ) {
                                        Text("Check Root", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. UPDATE CENTER & CONSENT-GATED CLOUD BACKUP
            2 -> {
                item {
                    val upd = uiState.updateState
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(title = "Update Center")
                        MinimalCard {
                            TelemetryRow(
                                label = "Installed Version",
                                value = "v${upd.currentVersionName} (code ${upd.currentVersionCode})",
                            )
                            TelemetryRow(
                                label = "Release Status",
                                value = upd.status.name.replace("_", " "),
                                valueColor = when (upd.status) {
                                    UpdateStatus.UP_TO_DATE -> semantic.healthy
                                    UpdateStatus.UPDATE_AVAILABLE -> semantic.warning
                                    UpdateStatus.ERROR -> semantic.critical
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                showDivider = false,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = upd.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = uiState.customUpdateFeedUrl,
                                onValueChange = onUpdateCustomFeedUrl,
                                label = { Text("HTTPS GitHub Releases API URL (Optional)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_feed_url_input"),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = onCheckUpdates,
                                enabled = upd.status != UpdateStatus.CHECKING,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("check_updates_button"),
                                shape = MaterialTheme.shapes.small,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SystemUpdate,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (upd.status == UpdateStatus.CHECKING) "Checking..." else "Check for Updates",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }

                            if (!upd.latestReleaseUrl.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(upd.latestReleaseUrl))
                                        context.startActivity(intent)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("open_verified_release_button"),
                                    shape = MaterialTheme.shapes.small,
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open Verified HTTPS Release", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }

                // Changelog
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(title = "Changelog")
                        uiState.updateState.changelog.forEach { entry ->
                            MinimalCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "v${entry.version}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    MonospaceBadge(text = entry.date)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                entry.notes.forEach { note ->
                                    Text(
                                        text = "· $note",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                            }
                        }
                    }
                }

                // Consent-Gated Cloud Backup
                if (isFirebaseAvailable) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader(
                                title = "Private Cloud Sync",
                                trailing = if (signedInUserName != null) "SIGNED IN" else "LOCAL ONLY",
                            )
                            MinimalCard {
                                Text(
                                    text = "Diagnostic logs stay on-device by default. Sign in with Google only if you want to save encrypted diagnostic summaries to your private cloud account.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                if (signedInUserName == null) {
                                    OutlinedButton(
                                        onClick = onGoogleSignInClick,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("cloud_google_signin_button"),
                                        shape = MaterialTheme.shapes.small,
                                    ) {
                                        Text("Sign in with Google", style = MaterialTheme.typography.labelLarge)
                                    }
                                } else {
                                    TelemetryRow(
                                        label = "Account",
                                        value = signedInUserName,
                                        showDivider = false,
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Button(
                                            onClick = onSaveScanToCloud,
                                            enabled = !uiState.isUploadingCloudBackup,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("save_scan_to_cloud_button"),
                                            shape = MaterialTheme.shapes.small,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.CloudUpload,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Save Summary", style = MaterialTheme.typography.labelLarge)
                                        }
                                        OutlinedButton(
                                            onClick = onSignOutClick,
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("cloud_signout_button"),
                                            shape = MaterialTheme.shapes.small,
                                        ) {
                                            Text("Sign Out", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }

                                    val historyState = uiState.cloudHistoryState
                                    if (historyState is CloudHistoryUiState.Success && historyState.reports.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(14.dp))
                                        HorizontalDivider(color = semantic.hairline)
                                        Spacer(modifier = Modifier.height(10.dp))
                                        val fmt = remember { SimpleDateFormat("dd MMM · HH:mm", Locale.US) }
                                        historyState.reports.take(5).forEach { report ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = report.summaryNote.ifBlank { "Health ${report.afterHealthScore}%" },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                    )
                                                    Text(
                                                        text = fmt.format(Date(report.displayTimestampMs())),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                IconButton(onClick = { onDeleteCloudReport(report.id) }) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.DeleteOutline,
                                                        contentDescription = "Delete cloud summary",
                                                        tint = semantic.critical,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
