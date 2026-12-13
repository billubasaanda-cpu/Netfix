package com.example.nexus.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.SystemSettingsTarget
import com.example.network.SystemSettingsNavigator
import com.example.nexus.model.NetworkConfigBackupRecord
import com.example.nexus.model.NetworkRepairCandidate
import com.example.nexus.viewmodel.NexusUiState
import com.example.ui.components.MinimalCard
import com.example.ui.components.MonospaceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryRow
import com.example.ui.theme.LocalNexusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun LazyListScope.advancedNetworkLabItems(
    uiState: NexusUiState,
    onRunNetworkLab: () -> Unit,
    onRequestPhonePermissionResult: () -> Unit,
    onRequestNetworkRepair: (NetworkRepairCandidate) -> Unit,
    onRollbackNetworkRepair: (NetworkConfigBackupRecord) -> Unit,
    onRunGamingNetworkTest: () -> Unit,
    onRunGamingOptimizeAndVerify: () -> Unit,
) {
    // 1. Advanced Network Scan Runner & Core Telemetry
    item(key = "net_lab_runner") {
        val context = LocalContext.current
        val semantic = LocalNexusColors.current
        val report = uiState.advancedNetworkReport
        val net = report?.baseSnapshot ?: uiState.networkLabSnapshot
        val t = uiState.telemetry

        val phonePermLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { _ ->
            onRequestPhonePermissionResult()
        }

        MinimalCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Advanced Network Diagnostics",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "IPv4/IPv6 · DNS · APN · Gateway · TCP/IP · Signal · Wi-Fi · Jio 4G/5G",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                MonospaceBadge(
                    text = if (t.networkConnected) t.networkTransportLabel.uppercase() else "OFFLINE",
                    accentColor = if (t.networkConnected) semantic.healthy else semantic.critical,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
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
                    Text("Inspecting Network Stack...", style = MaterialTheme.typography.labelLarge)
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Dns,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Run Advanced Network Scan", style = MaterialTheme.typography.labelLarge)
                }
            }

            if (!uiState.hasPhoneStatePermission) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { phonePermLauncher.launch(Manifest.permission.READ_PHONE_STATE) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("grant_phone_state_button"),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text("Grant Optional Phone State (Exact 4G/5G NR Type)", style = MaterialTheme.typography.labelMedium)
                }
            }

            if (net != null) {
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = semantic.hairline)
                Spacer(modifier = Modifier.height(6.dp))
                TelemetryRow(
                    label = "Average Latency",
                    value = net.coreLatencyStats.avgPingMs?.let {
                        "$it ms (min ${net.coreLatencyStats.minPingMs ?: "--"} / max ${net.coreLatencyStats.maxPingMs ?: "--"})"
                    } ?: "Unreachable",
                )
                TelemetryRow(
                    label = "Jitter / Packet Loss",
                    value = "${net.coreLatencyStats.jitterMs?.let { "$it ms" } ?: "N/A"} · ${net.coreLatencyStats.packetLossPercent}% loss",
                    valueColor = when {
                        net.coreLatencyStats.packetLossPercent >= 15 -> semantic.critical
                        net.coreLatencyStats.packetLossPercent >= 4 -> semantic.warning
                        else -> semantic.healthy
                    },
                )
                TelemetryRow(
                    label = "TCP/IP Validation",
                    value = report?.tcpEvidence ?: "HTTP ${net.httpProbeStatusCode ?: "--"}",
                )
                TelemetryRow(
                    label = "Connection Drops",
                    value = "${net.interruptionsDuringScan} flap(s) during scan",
                    showDivider = false,
                )
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Live TCP RTT: ${t.livePingMs?.let { "$it ms" } ?: "Probing..."} · Run the scan above to inspect IPv4/IPv6, DNS, APN, Gateway, Wi-Fi, and Jio 4G/5G.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    // 2. Full 9-Point Technical Breakdown (when scan has run)
    val report = uiState.advancedNetworkReport
    if (report != null) {
        item(key = "net_lab_breakdown") {
            val context = LocalContext.current
            val semantic = LocalNexusColors.current
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = "Protocol, Radio & Carrier Audit")
                MinimalCard {
                    // IPv4 / IPv6
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("IPv4 & IPv6 Stack", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        StatusPill(status = report.ipv4Ipv6Status)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(report.ipv4Ipv6Evidence, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = semantic.hairline)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Gateway & Routing
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Gateway & Routing", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        StatusPill(status = report.gatewayStatus)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(report.gatewayEvidence, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = semantic.hairline)
                    Spacer(modifier = Modifier.height(10.dp))

                    // APN Configuration
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("APN Configuration", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        StatusPill(status = report.apnDetail.status)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(report.apnDetail.evidence, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(report.apnDetail.recommendation, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = semantic.hairline)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Mobile Signal & 4G/5G Stability
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Mobile Signal & 4G/5G", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        StatusPill(status = report.mobileDetail.status)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(report.mobileDetail.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = semantic.hairline)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Jio 4G/5G Specific Audit
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Jio 4G/5G Diagnostics", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        StatusPill(status = report.jioDetail.status)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(report.jioDetail.evidence, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (report.jioDetail.isJioDetected) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(report.jioDetail.recommendation, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = semantic.hairline)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Wi-Fi Connectivity
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Wi-Fi Radio & Band", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        StatusPill(status = report.wifiDetail.status)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(report.wifiDetail.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { SystemSettingsNavigator.openSettings(context, SystemSettingsTarget.APN_SETTINGS) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_apn_settings_button"),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text("APN Settings", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { SystemSettingsNavigator.openSettings(context, SystemSettingsTarget.MOBILE_NETWORK_5G) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_mobile_network_button"),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text("4G/5G Settings", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // 3. Automatic Network Repair Candidates (ONLY actual detected issues)
        item(key = "net_lab_repairs") {
            val semantic = LocalNexusColors.current
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "Automatic Network Repair",
                    trailing = "${report.repairCandidates.size} DETECTED",
                )
                if (report.repairCandidates.isEmpty()) {
                    MinimalCard {
                        Text(
                            text = "No network repairs required. All measured protocol, DNS, routing, and radio checks are nominal.",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.healthy,
                        )
                    }
                } else {
                    report.repairCandidates.forEach { candidate ->
                        MinimalCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MonospaceBadge(text = candidate.type.label.uppercase())
                                StatusPill(status = candidate.severity)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = candidate.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = candidate.explanation,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, semantic.hairline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = candidate.evidence,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = { onRequestNetworkRepair(candidate) },
                                enabled = !uiState.isExecutingNetworkRepair,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("repair_candidate_${candidate.id}"),
                                shape = MaterialTheme.shapes.small,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Build,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Review & Repair (Backup First)", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }

    // 4. Dedicated Gaming Network Optimization Mode (Honest Before vs After Measurement)
    item(key = "net_lab_gaming_opt") {
        val semantic = LocalNexusColors.current
        val gm = uiState.gamingNetworkMetrics
        val opt = uiState.gamingOptimizationResult

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader(
                title = "Gaming Network Optimization",
                trailing = if (gm != null) (if (gm.routeStable) "STABLE" else "CHECK ROUTE") else "READY",
            )
            MinimalCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SportsEsports,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Gaming Stability & Delta Verification",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Measures ping stability, jitter, packet loss, connection drops, DNS response time, and route stability. Never claims ping reduction unless actually measured.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onRunGamingNetworkTest,
                        enabled = !uiState.isRunningGamingNetworkTest,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("gaming_net_measure_button"),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            text = if (uiState.isRunningGamingNetworkTest) "Testing..." else "Measure",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Button(
                        onClick = onRunGamingOptimizeAndVerify,
                        enabled = !uiState.isRunningGamingNetworkTest,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("gaming_net_optimize_button"),
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Speed,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Optimize & Verify", style = MaterialTheme.typography.labelLarge)
                    }
                }

                if (gm != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = semantic.hairline)
                    Spacer(modifier = Modifier.height(6.dp))
                    TelemetryRow(
                        label = "Ping Stability",
                        value = gm.avgPingMs?.let {
                            "$it ms avg · spread ${gm.pingSpreadMs ?: 0} ms (${gm.minPingMs ?: "--"}–${gm.maxPingMs ?: "--"})"
                        } ?: "Unreachable",
                    )
                    TelemetryRow(
                        label = "Jitter",
                        value = gm.jitterMs?.let { "$it ms" } ?: "N/A",
                    )
                    TelemetryRow(
                        label = "Packet Loss",
                        value = "${gm.packetLossPercent}%",
                        valueColor = if (gm.packetLossPercent >= 4) semantic.warning else semantic.healthy,
                    )
                    TelemetryRow(
                        label = "Connection Drops",
                        value = "${gm.connectionDrops}",
                    )
                    TelemetryRow(
                        label = "DNS Response",
                        value = gm.dnsResponseMs?.let { "$it ms" } ?: "Failed",
                    )
                    TelemetryRow(
                        label = "Route Stability",
                        value = gm.routeStabilityLabel,
                        showDivider = false,
                    )
                }

                if (opt != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (opt.measuredImprovement) semantic.healthyContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (opt.measuredImprovement) semantic.healthy.copy(alpha = 0.35f) else semantic.hairline,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (opt.measuredImprovement) "VERIFIED IMPROVEMENT" else "HONEST MEASUREMENT VERDICT",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (opt.measuredImprovement) semantic.healthy else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = opt.honestVerdict,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }

    // 5. DNS Resolution Benchmark Table
    item(key = "net_lab_dns_table") {
        val context = LocalContext.current
        val semantic = LocalNexusColors.current
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader(title = "DNS Resolution Benchmark")
            MinimalCard {
                if (uiState.dnsBenchmarks.isEmpty()) {
                    Text(
                        text = "Run Advanced Network Scan to benchmark your active DNS against Cloudflare (1.1.1.1), Google (8.8.8.8), and Quad9 (9.9.9.9).",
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

    // 6. Saved Network Backups & Rollback
    if (uiState.networkRepairBackups.isNotEmpty()) {
        item(key = "net_lab_backups") {
            val semantic = LocalNexusColors.current
            val fmt = SimpleDateFormat("dd MMM · HH:mm", Locale.US)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "Network Backups & Rollback",
                    trailing = "${uiState.networkRepairBackups.size} SAVED",
                )
                uiState.networkRepairBackups.take(5).forEach { rec ->
                    MinimalCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.repairTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${fmt.format(Date(rec.createdAtMs))} · Orig DNS: ${rec.originalPrivateDnsHost ?: rec.originalPrivateDnsMode ?: "Auto"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            MonospaceBadge(
                                text = when {
                                    rec.autoRolledBack -> "AUTO-RESTORED"
                                    rec.manuallyRolledBack -> "ROLLED BACK"
                                    rec.verificationPassed == true -> "VERIFIED"
                                    else -> "GUIDED"
                                },
                                accentColor = when {
                                    rec.autoRolledBack || rec.manuallyRolledBack -> semantic.warning
                                    rec.verificationPassed == true -> semantic.healthy
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        if (rec.verificationSummary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = rec.verificationSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!rec.autoRolledBack && !rec.manuallyRolledBack) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { onRollbackNetworkRepair(rec) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("rollback_net_${rec.id}"),
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Restore Original Settings", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }

    // 7. VPN Diagnostics (Honest Advisory)
    item(key = "net_lab_vpn") {
        val context = LocalContext.current
        val semantic = LocalNexusColors.current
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
                    text = "A VPN does NOT automatically reduce gaming ping and often adds encryption/relay latency unless your ISP route to a specific game region is broken.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { SystemSettingsNavigator.openSettings(context, SystemSettingsTarget.VPN_SETTINGS) },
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkRepairConfirmationSheet(
    candidate: NetworkRepairCandidate,
    adbBridgeConnected: Boolean,
    isExecuting: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semantic = LocalNexusColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "CONFIRM NETWORK MODIFICATION",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = candidate.title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            HorizontalDivider(color = semantic.hairline)

            Text(
                text = "EVIDENCE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = candidate.evidence,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Text(
                text = "PROPOSED ACTION & ROLLBACK SAFETY",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, semantic.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = candidate.recommendedAction,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (candidate.requiresPrivilegedBridge) {
                        Text(
                            text = if (adbBridgeConnected) {
                                "Authorized ADB bridge connected: original Private DNS will be backed up first, verified live, and automatically restored if verification fails."
                            } else {
                                "ADB bridge not connected: Android restricts direct system DNS edits. Your current config will be backed up and Android Settings will open safely."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (adbBridgeConnected) semantic.healthy else semantic.warning,
                        )
                    }
                }
            }

            Button(
                onClick = onConfirm,
                enabled = !isExecuting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("confirm_network_repair_button"),
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                if (isExecuting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Backing up & Applying...", style = MaterialTheme.typography.labelLarge)
                } else {
                    Text("Backup & Confirm Repair", style = MaterialTheme.typography.labelLarge)
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                enabled = !isExecuting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("cancel_network_repair_button"),
                shape = MaterialTheme.shapes.small,
            ) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
