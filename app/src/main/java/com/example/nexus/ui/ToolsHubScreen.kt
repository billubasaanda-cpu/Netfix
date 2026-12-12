package com.example.nexus.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CloudHistoryUiState
import com.example.model.SystemSettingsTarget
import com.example.nexus.model.UpdateStatus
import com.example.nexus.viewmodel.NexusUiState
import com.example.ui.components.LiveLatencySparklineChart
import com.example.ui.components.NexusCard
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.CriticalCrimson
import com.example.ui.theme.DeepGraphite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.HighAmber
import com.example.ui.theme.IceWhite
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NexusPurple
import com.example.ui.theme.NexusPurpleSoft
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TacticalOutline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ToolsHubScreen(
    uiState: NexusUiState,
    allowedAdbCommands: List<String>,
    signedInUserLabel: String?,
    onRequestPhoneStatePermission: () -> Unit,
    onOpenSystemSettings: (SystemSettingsTarget) -> Unit,
    onCopyText: (String, String) -> Unit,
    onUpdateAdbUrl: (String) -> Unit,
    onTestAdbBridge: () -> Unit,
    onRunAdbCommand: (String) -> Unit,
    onRefreshPrivileges: () -> Unit,
    onConfirmVerifyRoot: () -> Unit,
    onRunDnsBenchmark: () -> Unit,
    onUpdateFeedUrlChange: (String) -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUrlExternal: (String) -> Unit,
    onGoogleSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onDeleteCloudReport: (String) -> Unit,
) {
    var selectedSubTab by remember { mutableIntStateOf(0) }
    val subTabs = listOf("Access Center", "Network & VPN", "Updates & Cloud")
    var showRootConfirmDialog by remember { mutableStateOf(false) }
    var pendingAdbCommand by remember { mutableStateOf<String?>(null) }
    val dateFormat = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column {
                    Text(
                        text = "ENGINEERING TOOLS",
                        style = MaterialTheme.typography.headlineMedium,
                        color = IceWhite,
                    )
                    Text(
                        text = "Advanced Access Levels, VPN/DNS Diagnostics, Update Center & Privacy",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSteel,
                    )
                }
            }

            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    subTabs.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = selectedSubTab == idx,
                            onClick = { selectedSubTab = idx },
                            shape = SegmentedButtonDefaults.itemShape(idx, subTabs.size),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = ElectricBlue.copy(alpha = 0.28f),
                                activeContentColor = ElectricBlueBright,
                                inactiveContainerColor = DeepNavy,
                                inactiveContentColor = MutedSteel,
                                activeBorderColor = ElectricBlueBright,
                                inactiveBorderColor = TacticalOutline,
                            ),
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            when (selectedSubTab) {
                // =========================================================================
                // SUB-TAB 0: ADVANCED ACCESS CENTER (LEVELS 1, 2, 3)
                // =========================================================================
                0 -> {
                    // LEVEL 1: NORMAL ACCESS
                    item {
                        NexusCard(borderColor = NeonEmerald.copy(alpha = 0.45f)) {
                            Text("LEVEL 1 • NORMAL ANDROID ACCESS (ACTIVE)", style = MaterialTheme.typography.titleSmall, color = NeonEmerald)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Uses standard, Play-policy-compliant Android SDK APIs for hardware, battery, thermal, storage, network, and read-only getprop telemetry.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSteel,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onRequestPhoneStatePermission,
                                    enabled = !uiState.hasPhoneStatePermission,
                                    modifier = Modifier.weight(1f),
                                    border = BorderStroke(1.dp, if (uiState.hasPhoneStatePermission) NeonEmerald else ElectricBlueBright),
                                ) {
                                    Text(
                                        text = if (uiState.hasPhoneStatePermission) "4G/5G RADIO GRANTED" else "GRANT 4G/5G RADIO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (uiState.hasPhoneStatePermission) NeonEmerald else ElectricBlueBright,
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onOpenSystemSettings(SystemSettingsTarget.USAGE_ACCESS) },
                                    modifier = Modifier.weight(1f),
                                    border = BorderStroke(1.dp, if (uiState.hasUsageStatsPermission) NeonEmerald else TacticalOutline),
                                ) {
                                    Text(
                                        text = if (uiState.hasUsageStatsPermission) "USAGE ACCESS ON" else "ENABLE USAGE ACCESS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (uiState.hasUsageStatsPermission) NeonEmerald else IceWhite,
                                    )
                                }
                            }
                        }
                    }

                    // LEVEL 2: WIRELESS ADB / USB DEBUGGING BRIDGE
                    item {
                        NexusCard(borderColor = ElectricBlue.copy(alpha = 0.5f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.Terminal, contentDescription = null, tint = ElectricBlueBright, modifier = Modifier.size(18.dp))
                                Text("LEVEL 2 • WIRELESS ADB / USB DEBUGGING", style = MaterialTheme.typography.titleSmall, color = ElectricBlueBright)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Developer Options: ${if (uiState.telemetry.developerOptionsEnabled) "Enabled" else "Off"} • USB/ADB Debugging: ${if (uiState.telemetry.adbEnabled) "Enabled" else "Off"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.telemetry.adbEnabled) NeonEmerald else HighAmber,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Guided Setup: 1) Settings → About Phone → tap Build Number 7×. 2) Open Developer Options → enable Wireless Debugging or USB Debugging. 3) Connect an authorized local ADB companion bridge below. Connections are never simulated.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSteel,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { onOpenSystemSettings(SystemSettingsTarget.DEVELOPER_OPTIONS) },
                                border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("open_dev_options_button"),
                            ) {
                                Text("OPEN DEVELOPER OPTIONS", style = MaterialTheme.typography.labelSmall, color = ElectricBlueBright)
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = uiState.adbBridgeUrl,
                                onValueChange = onUpdateAdbUrl,
                                label = { Text("Authorized Companion ADB Bridge URL") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = onTestAdbBridge,
                                enabled = !uiState.isTestingAdbBridge,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = IceWhite),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("test_adb_bridge_button"),
                            ) {
                                if (uiState.isTestingAdbBridge) {
                                    CircularProgressIndicator(color = IceWhite, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text("TEST REAL BRIDGE CONNECTION", style = MaterialTheme.typography.labelLarge)
                            }

                            if (!uiState.adbBridgeStatusMessage.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = uiState.adbBridgeStatusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (uiState.adbBridgeConnected) NeonEmerald else HighAmber,
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Text("ALLOWLISTED DIAGNOSTIC COMMANDS", style = MaterialTheme.typography.labelSmall, color = MutedSteel)
                            Spacer(modifier = Modifier.height(6.dp))
                            allowedAdbCommands.forEach { cmd ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = cmd,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = IceWhite,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = { pendingAdbCommand = cmd }) {
                                        Text("RUN", style = MaterialTheme.typography.labelSmall, color = ElectricBlueBright)
                                    }
                                }
                            }

                            if (uiState.adbCommandHistory.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                val latest = uiState.adbCommandHistory.first()
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = DeepNavy,
                                    border = BorderStroke(1.dp, if (latest.succeeded) NeonEmerald else CriticalCrimson),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("$ ${latest.command}", style = MaterialTheme.typography.labelSmall, color = ElectricBlueBright)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(latest.output, style = MaterialTheme.typography.bodySmall, color = IceWhite)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text("Explanation: ${latest.explanation}", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                                    }
                                }
                            }
                        }
                    }

                    // LEVEL 3: SHIZUKU / ROOT ACCESS
                    item {
                        NexusCard(borderColor = NexusPurple.copy(alpha = 0.5f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Filled.Security, contentDescription = null, tint = NexusPurpleSoft, modifier = Modifier.size(18.dp))
                                    Text("LEVEL 3 • SHIZUKU / ROOT ACCESS", style = MaterialTheme.typography.titleSmall, color = NexusPurpleSoft)
                                }
                                TextButton(onClick = onRefreshPrivileges) {
                                    Text("RE-CHECK", style = MaterialTheme.typography.labelSmall, color = ElectricBlueBright)
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            val shizuku = uiState.shizukuStatus
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = DeepGraphite.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Shizuku: ${if (shizuku?.isInstalled == true) "Installed (${shizuku.versionName})" else "Not Installed"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (shizuku?.isInstalled == true) NeonEmerald else MutedSteel,
                                    )
                                    Text(shizuku?.detail ?: "Checking...", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            val root = uiState.rootStatus
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = DeepGraphite.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Root (su): ${
                                            when {
                                                root?.isAuthorized == true -> "Authorized (uid=0)"
                                                root?.suBinaryFound == true -> "Binary Found (Not Requested)"
                                                else -> "Not Detected"
                                            }
                                        }",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = when {
                                            root?.isAuthorized == true -> NeonEmerald
                                            root?.suBinaryFound == true -> HighAmber
                                            else -> MutedSteel
                                        },
                                    )
                                    Text(root?.detail ?: "Checking...", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                                }
                            }

                            if (root?.suBinaryFound == true && !root.isAuthorized) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { showRootConfirmDialog = true },
                                    border = BorderStroke(1.dp, HighAmber),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("REQUEST EXPLICIT ROOT VERIFICATION", style = MaterialTheme.typography.labelSmall, color = HighAmber)
                                }
                            }
                        }
                    }
                }

                // =========================================================================
                // SUB-TAB 1: VPN & NETWORK TOOLS
                // =========================================================================
                1 -> {
                    item {
                        val t = uiState.telemetry
                        NexusCard(borderColor = ElectricBlue.copy(alpha = 0.45f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.VpnKey, contentDescription = null, tint = NexusPurpleSoft, modifier = Modifier.size(18.dp))
                                Text("VPN CONNECTION STATUS & HONEST ADVISORY", style = MaterialTheme.typography.titleSmall, color = IceWhite)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (t.vpnActive) "VPN Tunnel Detected (${t.networkTransportLabel})" else "No Active VPN Tunnel (${t.networkTransportLabel})",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (t.vpnActive) NexusPurpleSoft else NeonEmerald,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Nexus OS never auto-enables a VPN and never claims a VPN lowers gaming ping. Routing traffic through a VPN adds encryption overhead and extra hops, which can increase latency unless your ISP has broken direct peering.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSteel,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { onOpenSystemSettings(SystemSettingsTarget.VPN_SETTINGS) },
                                border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("open_vpn_settings_button"),
                            ) {
                                Text("MANAGE ANDROID VPN PROVIDERS", style = MaterialTheme.typography.labelSmall, color = ElectricBlueBright)
                            }
                        }
                    }

                    item {
                        val samples = uiState.liveLatencyHistoryMs
                        val avg = if (samples.isNotEmpty()) samples.average().toInt() else null
                        val min = samples.minOrNull()
                        val max = samples.maxOrNull()

                        NexusCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.Speed, contentDescription = null, tint = ElectricBlueBright, modifier = Modifier.size(18.dp))
                                Text("LIVE NETWORK LATENCY MONITOR", style = MaterialTheme.typography.titleSmall, color = IceWhite)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Min: ${min ?: "--"} ms  •  Avg: ${avg ?: "--"} ms  •  Max: ${max ?: "--"} ms  (TCP 1.1.1.1:443)",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlueBright,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LiveLatencySparklineChart(samplesMs = samples)
                        }
                    }

                    item {
                        NexusCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Filled.Dns, contentDescription = null, tint = ElectricBlueBright, modifier = Modifier.size(18.dp))
                                    Text("DNS CONFIGURATION & BENCHMARK", style = MaterialTheme.typography.titleSmall, color = IceWhite)
                                }
                                TextButton(
                                    onClick = onRunDnsBenchmark,
                                    enabled = !uiState.isBenchmarkingDns,
                                ) {
                                    Text(if (uiState.isBenchmarkingDns) "TESTING..." else "BENCHMARK", style = MaterialTheme.typography.labelSmall, color = ElectricBlueBright)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Current Private DNS: ${uiState.telemetry.privateDnsHost ?: "Automatic / Off"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonEmerald,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            val resolvers = listOf(
                                Triple("Cloudflare DNS", "one.one.one.one", "1.1.1.1"),
                                Triple("Google Public DNS", "dns.google", "8.8.8.8"),
                                Triple("Quad9 Security DNS", "dns.quad9.net", "9.9.9.9"),
                            )
                            resolvers.forEach { (name, host, ip) ->
                                val bench = uiState.dnsBenchmarks.firstOrNull { it.resolverIp == ip }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(name, style = MaterialTheme.typography.titleMedium, color = IceWhite)
                                        Text(
                                            text = "$host • ${bench?.latencyMs?.let { "${it} ms" } ?: "Tap Benchmark to test"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MutedSteel,
                                        )
                                    }
                                    IconButton(
                                        onClick = { onCopyText(name, host) },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.cd_copy_value), tint = ElectricBlueBright, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { onOpenSystemSettings(SystemSettingsTarget.PRIVATE_DNS_OR_NETWORK) },
                                border = BorderStroke(1.dp, TacticalOutline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("OPEN ANDROID PRIVATE DNS SETTINGS", style = MaterialTheme.typography.labelSmall, color = IceWhite)
                            }
                        }
                    }
                }

                // =========================================================================
                // SUB-TAB 2: UPDATE CENTER & CONSENT-GATED CLOUD SYNC
                // =========================================================================
                2 -> {
                    item {
                        val upd = uiState.updateState
                        NexusCard(borderColor = ElectricBlue.copy(alpha = 0.45f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = ElectricBlueBright, modifier = Modifier.size(20.dp))
                                Text("UPDATE CENTER", style = MaterialTheme.typography.titleSmall, color = IceWhite)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Installed Version: v${upd.currentVersionName} (Build ${upd.currentVersionCode})",
                                style = MaterialTheme.typography.titleMedium,
                                color = ElectricBlueBright,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = upd.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = when (upd.status) {
                                    UpdateStatus.UP_TO_DATE -> NeonEmerald
                                    UpdateStatus.UPDATE_AVAILABLE -> ElectricBlueBright
                                    UpdateStatus.ERROR -> HighAmber
                                    else -> MutedSteel
                                },
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = uiState.customUpdateFeedUrl,
                                onValueChange = onUpdateFeedUrlChange,
                                label = { Text("Optional HTTPS GitHub Releases API URL") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = onCheckForUpdates,
                                enabled = upd.status != UpdateStatus.CHECKING,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = IceWhite),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("check_updates_button"),
                            ) {
                                if (upd.status == UpdateStatus.CHECKING) {
                                    CircularProgressIndicator(color = IceWhite, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(stringResource(R.string.action_check_updates), style = MaterialTheme.typography.labelLarge)
                            }

                            if (upd.status == UpdateStatus.UPDATE_AVAILABLE && !upd.latestReleaseUrl.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { onOpenUrlExternal(upd.latestReleaseUrl) },
                                    border = BorderStroke(1.dp, NeonEmerald),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("DOWNLOAD VERIFIED RELEASE v${upd.latestVersionName}", style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Text("VERSION HISTORY & CHANGELOG", style = MaterialTheme.typography.labelSmall, color = MutedSteel)
                            Spacer(modifier = Modifier.height(6.dp))
                            upd.changelog.forEach { entry ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = DeepGraphite.copy(alpha = 0.65f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text("v${entry.version} • ${entry.date}", style = MaterialTheme.typography.labelMedium, color = IceWhite)
                                        entry.notes.forEach { line ->
                                            Text("• $line", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Privacy & Optional Firebase Cloud Backup Card
                    item {
                        NexusCard(borderColor = NexusPurple.copy(alpha = 0.45f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.CloudDone, contentDescription = null, tint = if (signedInUserLabel != null) NeonEmerald else NexusPurpleSoft, modifier = Modifier.size(20.dp))
                                Text("PRIVACY & OPTIONAL CLOUD SYNC (FIREBASE)", style = MaterialTheme.typography.titleSmall, color = IceWhite)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Private diagnostic logs are NEVER uploaded automatically. Sign in with Google only if you want to explicitly save scan summaries to your isolated Firebase account.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSteel,
                            )
                            Spacer(modifier = Modifier.height(10.dp))

                            if (signedInUserLabel == null) {
                                Button(
                                    onClick = onGoogleSignInClick,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = NexusPurple, contentColor = IceWhite),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("google_sign_in_button"),
                                ) {
                                    Text(stringResource(R.string.action_sign_in_google), style = MaterialTheme.typography.labelLarge)
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(16.dp))
                                        Text(signedInUserLabel, style = MaterialTheme.typography.labelMedium, color = IceWhite)
                                    }
                                    OutlinedButton(
                                        onClick = onSignOutClick,
                                        border = BorderStroke(1.dp, CriticalCrimson.copy(alpha = 0.65f)),
                                        modifier = Modifier.testTag("sign_out_button"),
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = stringResource(R.string.cd_sign_out), tint = CriticalCrimson, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_sign_out), style = MaterialTheme.typography.labelSmall, color = CriticalCrimson)
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                when (val cloudState = uiState.cloudHistoryState) {
                                    CloudHistoryUiState.Loading -> {
                                        Text("Loading saved cloud summaries...", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                                    }
                                    is CloudHistoryUiState.Error -> {
                                        Text("Cloud error: ${cloudState.message}", style = MaterialTheme.typography.bodySmall, color = CriticalCrimson)
                                    }
                                    is CloudHistoryUiState.Success -> {
                                        if (cloudState.reports.isEmpty()) {
                                            Text("No summaries saved to cloud yet. Run a Deep Scan and tap Save to Cloud if desired.", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                                        } else {
                                            Text("SAVED CLOUD SUMMARIES (${cloudState.reports.size})", style = MaterialTheme.typography.labelSmall, color = ElectricBlueBright)
                                            Spacer(modifier = Modifier.height(6.dp))
                                            cloudState.reports.take(10).forEach { rep ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 4.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Health ${rep.afterHealthScore}% • ${dateFormat.format(Date(rep.displayTimestampMs()))}",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = IceWhite,
                                                        )
                                                        Text(rep.summaryNote, style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                                                    }
                                                    IconButton(
                                                        onClick = { onDeleteCloudReport(rep.id) },
                                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                                    ) {
                                                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.cd_delete_report), tint = MutedSteel, modifier = Modifier.size(18.dp))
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
        }
    }

    if (showRootConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showRootConfirmDialog = false },
            containerColor = ObsidianCard,
            title = { Text("Confirm Level 3 Root Check", color = IceWhite) },
            text = {
                Text(
                    text = "Nexus OS will execute `su -c id` strictly to check whether your root manager (Magisk/KernelSU) grants authorization. No files will be modified.",
                    color = MutedSteel,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRootConfirmDialog = false
                        onConfirmVerifyRoot()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HighAmber, contentColor = AmoledBlack),
                ) {
                    Text("VERIFY ROOT")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRootConfirmDialog = false }) {
                    Text("CANCEL", color = IceWhite)
                }
            },
        )
    }

    if (pendingAdbCommand != null) {
        val cmd = pendingAdbCommand!!
        AlertDialog(
            onDismissRequest = { pendingAdbCommand = null },
            containerColor = ObsidianCard,
            title = { Text("Authorize ADB Diagnostic Command", color = IceWhite) },
            text = {
                Text(
                    text = "Send read-only command `$cmd` to your configured companion bridge (${uiState.adbBridgeUrl})? Nexus OS never executes hidden commands.",
                    color = MutedSteel,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingAdbCommand = null
                        onRunAdbCommand(cmd)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = IceWhite),
                ) {
                    Text("EXECUTE")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingAdbCommand = null }) {
                    Text("CANCEL", color = IceWhite)
                }
            },
        )
    }
}
