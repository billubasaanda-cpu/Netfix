package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiBriefState
import com.example.model.DetectedIssue
import com.example.model.GameProbeSummary
import com.example.model.NetworkScanSnapshot
import com.example.model.ScanProgress
import com.example.model.ScanStage
import com.example.ui.components.HealthGaugeArc
import com.example.ui.components.LatencySparkline
import com.example.ui.components.RadarSweepCanvas
import com.example.ui.components.RepairCapabilityBadge
import com.example.ui.components.SeverityBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalCard
import com.example.ui.components.healthColor
import com.example.ui.components.severityColor
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.CriticalCrimson
import com.example.ui.theme.DeepGraphite
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.HighAmber
import com.example.ui.theme.IceWhite
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TacticalOutline
import com.example.viewmodel.NetfixUiState

@Composable
fun ScanAndResultsScreen(
    uiState: NetfixUiState,
    onBack: () -> Unit,
    onRescan: () -> Unit,
    onFixAll: () -> Unit,
    onRetryAiBrief: () -> Unit,
) {
    Scaffold(
        containerColor = AmoledBlack,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (!uiState.isScanning && uiState.currentSnapshot != null) {
                Surface(
                    color = AmoledBlack.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, TacticalOutline),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val issuesCount = uiState.detectedIssues.size
                        if (issuesCount > 0) {
                            Button(
                                onClick = onFixAll,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 560.dp)
                                    .height(56.dp)
                                    .testTag("fix_all_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = AmoledBlack,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Build,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "${stringResource(R.string.action_fix_all)} ($issuesCount)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        } else {
                            Button(
                                onClick = onRescan,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 560.dp)
                                    .height(54.dp)
                                    .testTag("rescan_optimal_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonEmerald,
                                    contentColor = AmoledBlack,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "CONNECTION OPTIMAL — SCAN AGAIN",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AmoledBlack)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("results_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = IceWhite,
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column {
                            Text(
                                text = if (uiState.isScanning) "DEEP NETWORK SCAN" else "DIAGNOSTIC RESULTS",
                                style = MaterialTheme.typography.titleSmall,
                                color = IceWhite,
                            )
                            Text(
                                text = "Profile: ${uiState.activeGame.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                            )
                        }
                    }

                    if (!uiState.isScanning) {
                        IconButton(
                            onClick = onRescan,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("results_rescan_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.cd_rescan),
                                tint = ElectricCyan,
                            )
                        }
                    }
                }

                if (uiState.isScanning) {
                    ScanningProgressView(progress = uiState.scanProgress)
                } else if (uiState.currentSnapshot != null) {
                    ResultsContentList(
                        snapshot = uiState.currentSnapshot,
                        issues = uiState.detectedIssues,
                        aiBriefState = uiState.aiBriefState,
                        onRetryAiBrief = onRetryAiBrief,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScanningProgressView(progress: ScanProgress?) {
    val fraction = progress?.progressFraction ?: 0.08f
    val pct = (fraction * 100).toInt().coerceIn(1, 99)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier.size(190.dp),
                contentAlignment = Alignment.Center,
            ) {
                RadarSweepCanvas(
                    progressFraction = fraction,
                    modifier = Modifier.fillMaxSize(),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.displayMedium,
                        color = ElectricCyan,
                    )
                    Text(
                        text = "PROBING",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonEmerald,
                    )
                }
            }
        }

        item {
            TacticalCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = ElectricCyan.copy(alpha = 0.5f),
            ) {
                Text(
                    text = progress?.currentStage?.label ?: "Initializing Network Probes",
                    style = MaterialTheme.typography.titleMedium,
                    color = ElectricCyan,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = progress?.liveLogLine ?: "Preparing Android connectivity and socket checks...",
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedSteel,
                )
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = NeonEmerald,
                    trackColor = DeepGraphite,
                )
            }
        }

        item {
            TacticalCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "LIVE DIAGNOSTIC LAYERS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSteel,
                )
                Spacer(modifier = Modifier.height(10.dp))
                ScanStage.entries.forEach { stage ->
                    val isDone = progress?.completedStages?.contains(stage) == true
                    val isActive = progress?.currentStage == stage
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        when {
                            isDone -> Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = NeonEmerald,
                                modifier = Modifier.size(17.dp),
                            )
                            isActive -> CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = ElectricCyan,
                            )
                            else -> Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .padding(4.dp)
                                    .clip(CircleShape)
                                    .background(TacticalOutline),
                            )
                        }
                        Text(
                            text = stage.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = when {
                                isDone -> IceWhite
                                isActive -> ElectricCyan
                                else -> MutedSteel
                            },
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultsContentList(
    snapshot: NetworkScanSnapshot,
    issues: List<DetectedIssue>,
    aiBriefState: AiBriefState,
    onRetryAiBrief: () -> Unit,
) {
    var showTechnicalDetails by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Health Gauge + Active Game Deep Telemetry
        item {
            TacticalCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = healthColor(snapshot.healthScore).copy(alpha = 0.5f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    HealthGaugeArc(score = snapshot.healthScore, size = 108.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        StatusPill(
                            text = "${snapshot.activeGame.displayName}: ${snapshot.activeGameSummary.statusLabel}",
                            color = healthColor(snapshot.activeGameSummary.stabilityScore),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = snapshot.interfaceInfo.transportLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite,
                        )
                        Text(
                            text = "${issues.size} issue(s) found • ${snapshot.radioInfo.generationLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSteel,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = TacticalOutline)
                Spacer(modifier = Modifier.height(12.dp))

                // 5 Core Gaming Metrics Row
                val g = snapshot.activeGameSummary
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    CompactMetric("PING", g.pingMs?.let { "${it}ms" } ?: "--", ElectricCyan)
                    CompactMetric("JITTER", g.jitterMs?.let { "${it}ms" } ?: "--", IceWhite)
                    CompactMetric(
                        "LOSS",
                        "${g.packetLossPercent}%",
                        if (g.packetLossPercent == 0) NeonEmerald else CriticalCrimson,
                    )
                    CompactMetric(
                        "DNS",
                        snapshot.systemDnsResolveMs?.let { "${it}ms" } ?: "ERR",
                        if (snapshot.systemDnsResolvedOk) ElectricCyan else CriticalCrimson,
                    )
                    CompactMetric("STABILITY", "${g.stabilityScore}%", healthColor(g.stabilityScore))
                }

                if (g.sampleRttsMs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "REAL PROBE RTT SAMPLES (${g.sampleRttsMs.size} TCP PROBES)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSteel,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LatencySparkline(samplesMs = g.sampleRttsMs)
                }
            }
        }

        // 2. Multi-Game Quick Readiness Grid
        item {
            TacticalCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SportsEsports,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "MULTI-GAME SERVER READINESS",
                        style = MaterialTheme.typography.titleSmall,
                        color = IceWhite,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                snapshot.allGameSummaries.chunked(2).forEachIndexed { rowIdx, pair ->
                    if (rowIdx > 0) Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { summary ->
                            GameQuickChip(
                                summary = summary,
                                isActive = summary.profile == snapshot.activeGame,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // 3. Optional Gemini AI Network Brief
        item {
            AiNetworkBriefCard(
                state = aiBriefState,
                onRetry = onRetryAiBrief,
            )
        }

        // 4. Collapsible Network Layer & DNS Benchmark Telemetry
        item {
            TacticalCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showTechnicalDetails = !showTechnicalDetails }
                    .testTag("technical_telemetry_toggle"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Router,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "INTERFACE, DNS BENCHMARK & ROUTING",
                            style = MaterialTheme.typography.titleSmall,
                            color = IceWhite,
                        )
                    }
                    Icon(
                        imageVector = if (showTechnicalDetails) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = MutedSteel,
                    )
                }

                AnimatedVisibility(
                    visible = showTechnicalDetails,
                    enter = expandVertically() + fadeIn(),
                ) {
                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        HorizontalDivider(color = TacticalOutline)
                        Spacer(modifier = Modifier.height(10.dp))

                        TelemetryDetailRow(
                            "Interface / MTU",
                            "${snapshot.interfaceInfo.interfaceName ?: "Unknown"} • MTU ${if (snapshot.interfaceInfo.mtu > 0) snapshot.interfaceInfo.mtu else "Auto"}",
                        )
                        TelemetryDetailRow(
                            "Gateway",
                            "${snapshot.interfaceInfo.gatewayIp ?: "N/A"} (${snapshot.interfaceInfo.gatewayRttMs?.let { "${it}ms" } ?: if (snapshot.interfaceInfo.isWifi) "No probe reply" else "Carrier"})",
                        )
                        TelemetryDetailRow(
                            "Active DNS",
                            snapshot.interfaceInfo.activeDnsServers.joinToString(", ").ifBlank { "System Managed" } +
                                if (snapshot.interfaceInfo.isPrivateDnsActive) " (Private DNS: ${snapshot.interfaceInfo.privateDnsServerName ?: "Auto"})" else "",
                        )
                        TelemetryDetailRow(
                            "Routing Path",
                            snapshot.routingInfo.summary,
                        )
                        TelemetryDetailRow(
                            "Background Traffic",
                            "${snapshot.backgroundTraffic.competingBackgroundKbps} KB/s competing • ${snapshot.backgroundTraffic.totalDeviceKbps} KB/s total",
                        )
                        TelemetryDetailRow(
                            "Interruptions",
                            "${snapshot.interruptionsDuringScan} drop(s) observed during scan",
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "LIVE DNS BENCHMARK",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        snapshot.dnsBenchmarks.forEach { dns ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${dns.providerName} (${dns.resolverIp})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (dns.isSystemDefault) IceWhite else MutedSteel,
                                )
                                Text(
                                    text = if (dns.reachable && dns.latencyMs != null) "${dns.latencyMs} ms" else "Timeout",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (dns.reachable) NeonEmerald else CriticalCrimson,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Detected Issues Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "DETECTED NETWORK ISSUES (${issues.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = IceWhite,
                )
                if (issues.isNotEmpty()) {
                    Text(
                        text = "Sorted by Severity",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSteel,
                    )
                }
            }
        }

        if (issues.isEmpty()) {
            item {
                TacticalCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = NeonEmerald.copy(alpha = 0.6f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Verified,
                            contentDescription = null,
                            tint = NeonEmerald,
                            modifier = Modifier.size(32.dp),
                        )
                        Column {
                            Text(
                                text = "Zero Network Problems Detected",
                                style = MaterialTheme.typography.titleMedium,
                                color = NeonEmerald,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Connectivity, DNS, packet delivery, and ${snapshot.activeGame.displayName} probes are operating cleanly with no repairs needed.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSteel,
                            )
                        }
                    }
                }
            }
        } else {
            items(issues, key = { it.id }) { issue ->
                DetectedIssueCard(issue = issue)
            }
        }
    }
}

@Composable
private fun CompactMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MutedSteel,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = color,
        )
    }
}

@Composable
private fun GameQuickChip(
    summary: GameProbeSummary,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = healthColor(summary.stabilityScore)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) ElectricCyanContainer.copy(alpha = 0.55f) else DeepGraphite.copy(alpha = 0.65f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isActive) ElectricCyan else TacticalOutline,
        ),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = summary.profile.shortName,
                    style = MaterialTheme.typography.labelMedium,
                    color = IceWhite,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = summary.statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Ping ${summary.pingMs ?: "--"}ms • Loss ${summary.packetLossPercent}%",
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AiNetworkBriefCard(
    state: AiBriefState,
    onRetry: () -> Unit,
) {
    TacticalCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = ElectricCyan.copy(alpha = 0.45f),
        containerColor = ObsidianCard,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "GEMINI AI DIAGNOSTIC BRIEF",
                    style = MaterialTheme.typography.titleSmall,
                    color = ElectricCyan,
                )
            }
            if (state is AiBriefState.Loading || state is AiBriefState.Streaming) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = ElectricCyan,
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        when (state) {
            AiBriefState.Idle -> {
                Text(
                    text = "Waiting for scan metrics...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSteel,
                )
            }
            AiBriefState.Offline -> {
                Text(
                    text = "Offline mode — Gemini AI summary unavailable without validated internet. Full on-device diagnostics and local repairs remain active.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSteel,
                )
            }
            AiBriefState.Loading -> {
                Text(
                    text = "Analyzing your measured ping, jitter, DNS, and routing telemetry...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSteel,
                )
            }
            is AiBriefState.Streaming -> {
                Text(
                    text = state.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = IceWhite,
                )
            }
            is AiBriefState.Success -> {
                Text(
                    text = state.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = IceWhite,
                )
            }
            is AiBriefState.Error -> {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = HighAmber,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onRetry,
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("retry_ai_brief_button"),
                ) {
                    Text(
                        text = "Retry AI Brief",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetectedIssueCard(issue: DetectedIssue) {
    val accent = severityColor(issue.severity)
    TacticalCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("issue_card_${issue.id}"),
        borderColor = accent.copy(alpha = 0.55f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SeverityBadge(severity = issue.severity)
            RepairCapabilityBadge(capability = issue.repairCapability)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = issue.title,
                style = MaterialTheme.typography.titleMedium,
                color = IceWhite,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = issue.technicalMetric,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        IssueDetailSection(label = "EVIDENCE / CAUSE", body = issue.evidenceCause, labelColor = ElectricCyan)
        Spacer(modifier = Modifier.height(6.dp))
        IssueDetailSection(label = "GAMING IMPACT", body = issue.gamingImpact, labelColor = HighAmber)

        if (!issue.androidRestrictionNote.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(DeepGraphite.copy(alpha = 0.7f))
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MutedSteel,
                    modifier = Modifier
                        .size(14.dp)
                        .padding(top = 2.dp),
                )
                Text(
                    text = issue.androidRestrictionNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSteel,
                )
            }
        }
    }
}

@Composable
private fun IssueDetailSection(label: String, body: String, labelColor: Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = IceWhite.copy(alpha = 0.92f),
        )
    }
}

@Composable
private fun TelemetryDetailRow(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MutedSteel,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = IceWhite,
        )
    }
}
