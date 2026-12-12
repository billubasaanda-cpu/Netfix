package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CloudHistoryUiState
import com.example.model.RepairReport
import com.example.ui.components.HealthGaugeArc
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalCard
import com.example.ui.components.healthColor
import com.example.ui.components.outcomeColor
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.CriticalCrimson
import com.example.ui.theme.DeepGraphite
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HighAmber
import com.example.ui.theme.IceWhite
import com.example.ui.theme.LowSky
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TacticalOutline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RepairReportScreen(
    report: RepairReport?,
    onTestAgain: () -> Unit,
    onReturnHome: () -> Unit,
) {
    Scaffold(
        containerColor = AmoledBlack,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            Surface(
                color = AmoledBlack.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, TacticalOutline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = onReturnHome,
                        modifier = Modifier
                            .weight(0.42f)
                            .height(54.dp)
                            .testTag("return_home_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, TacticalOutline),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Home,
                            contentDescription = null,
                            tint = IceWhite,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_return_home),
                            style = MaterialTheme.typography.labelLarge,
                            color = IceWhite,
                        )
                    }
                    Button(
                        onClick = onTestAgain,
                        modifier = Modifier
                            .weight(0.58f)
                            .height(54.dp)
                            .testTag("test_again_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = AmoledBlack,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_test_again),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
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
            if (report == null) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "No repair report available yet.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MutedSteel,
                    )
                }
            } else {
                val before = report.beforeSnapshot
                val after = report.afterSnapshot
                val healthDelta = after.healthScore - before.healthScore

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Header
                    item {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "NETWORK REPAIR REPORT",
                                style = MaterialTheme.typography.headlineMedium,
                                color = IceWhite,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${report.gameProfile.displayName} • Verified Post-Repair Diagnostics",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan,
                            )
                        }
                    }

                    // Before -> After Health Hero
                    item {
                        TacticalCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = healthColor(after.healthScore).copy(alpha = 0.6f),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                HealthGaugeArc(
                                    score = before.healthScore,
                                    size = 96.dp,
                                    label = "BEFORE",
                                )
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(28.dp),
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    val deltaText = when {
                                        healthDelta > 0 -> "+$healthDelta%"
                                        healthDelta < 0 -> "$healthDelta%"
                                        else -> "0%"
                                    }
                                    StatusPill(
                                        text = deltaText,
                                        color = if (healthDelta > 0) NeonEmerald else ElectricCyan,
                                    )
                                }
                                HealthGaugeArc(
                                    score = after.healthScore,
                                    size = 96.dp,
                                    label = "AFTER",
                                )
                            }
                        }
                    }

                    // 5 Required Breakdown Counters
                    item {
                        TacticalCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "REPAIR OUTCOME SUMMARY",
                                style = MaterialTheme.typography.titleSmall,
                                color = IceWhite,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ReportCountTile("DETECTED", report.totalDetected, ElectricCyan, Modifier.weight(1f))
                                ReportCountTile("FIXED", report.fixedCount, NeonEmerald, Modifier.weight(1f))
                                ReportCountTile("PARTIAL", report.partialCount, HighAmber, Modifier.weight(1f))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ReportCountTile("MANUAL ACTION", report.manualCount, LowSky, Modifier.weight(1f))
                                ReportCountTile("CANNOT FIX", report.cannotFixCount, CriticalCrimson, Modifier.weight(1f))
                            }
                        }
                    }

                    // Before vs After Network Test Results Table
                    item {
                        TacticalCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "BEFORE VS AFTER TELEMETRY",
                                style = MaterialTheme.typography.titleSmall,
                                color = IceWhite,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("METRIC", style = MaterialTheme.typography.labelSmall, color = MutedSteel, modifier = Modifier.weight(1.4f))
                                Text("BEFORE", style = MaterialTheme.typography.labelSmall, color = MutedSteel, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                                Text("AFTER", style = MaterialTheme.typography.labelSmall, color = ElectricCyan, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider(color = TacticalOutline)

                            val bPing = before.activeGameSummary.pingMs ?: before.coreLatencyStats.avgPingMs
                            val aPing = after.activeGameSummary.pingMs ?: after.coreLatencyStats.avgPingMs
                            val bJitter = before.activeGameSummary.jitterMs ?: before.coreLatencyStats.jitterMs
                            val aJitter = after.activeGameSummary.jitterMs ?: after.coreLatencyStats.jitterMs
                            val bLoss = maxOf(before.coreLatencyStats.packetLossPercent, before.activeGameSummary.packetLossPercent)
                            val aLoss = maxOf(after.coreLatencyStats.packetLossPercent, after.activeGameSummary.packetLossPercent)

                            ComparisonRow("Game Ping", bPing?.let { "${it} ms" } ?: "--", aPing?.let { "${it} ms" } ?: "--", improved = aPing != null && bPing != null && aPing < bPing)
                            ComparisonRow("Jitter", bJitter?.let { "${it} ms" } ?: "--", aJitter?.let { "${it} ms" } ?: "--", improved = aJitter != null && bJitter != null && aJitter < bJitter)
                            ComparisonRow("Packet Loss", "$bLoss%", "$aLoss%", improved = aLoss < bLoss)
                            ComparisonRow("DNS Response", before.systemDnsResolveMs?.let { "${it} ms" } ?: "ERR", after.systemDnsResolveMs?.let { "${it} ms" } ?: "ERR", improved = after.systemDnsResolveMs != null && before.systemDnsResolveMs != null && after.systemDnsResolveMs < before.systemDnsResolveMs)
                            ComparisonRow("${report.gameProfile.shortName} Stability", "${before.activeGameSummary.stabilityScore}%", "${after.activeGameSummary.stabilityScore}%", improved = after.activeGameSummary.stabilityScore > before.activeGameSummary.stabilityScore)
                            ComparisonRow("Health Score", "${before.healthScore}%", "${after.healthScore}%", improved = after.healthScore > before.healthScore)
                        }
                    }

                    // Per-Issue Verification Audit
                    item {
                        Text(
                            text = "VERIFIED ISSUE AUDIT (${report.steps.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MutedSteel,
                        )
                    }

                    items(report.steps, key = { it.issue.id }) { step ->
                        val c = outcomeColor(step.outcome)
                        TacticalCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = c.copy(alpha = 0.45f),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = step.issue.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = IceWhite,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                StatusPill(text = step.outcome.label, color = c)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = step.verificationDetail ?: step.statusLog,
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSteel,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportCountTile(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = DeepGraphite.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.headlineMedium,
                color = color,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ComparisonRow(
    label: String,
    before: String,
    after: String,
    improved: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = IceWhite,
            modifier = Modifier.weight(1.4f),
        )
        Text(
            text = before,
            style = MaterialTheme.typography.labelMedium,
            color = MutedSteel,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
        )
        Text(
            text = after,
            style = MaterialTheme.typography.labelMedium,
            color = if (improved) NeonEmerald else IceWhite,
            fontWeight = if (improved) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
        )
    }
}

@Composable
fun HistoryScreen(
    historyUiState: CloudHistoryUiState,
    onBack: () -> Unit,
    onDeleteReport: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    val dateFormat = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault())
    val loadedReports = (historyUiState as? CloudHistoryUiState.Success)?.reports.orEmpty()

    Scaffold(
        containerColor = AmoledBlack,
        contentWindowInsets = WindowInsets.safeDrawing,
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
                                .testTag("history_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = IceWhite,
                            )
                        }
                        Column {
                            Text(
                                text = "CLOUD SCAN HISTORY",
                                style = MaterialTheme.typography.titleSmall,
                                color = IceWhite,
                            )
                            Text(
                                text = "Synced privately with Firebase Firestore",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                            )
                        }
                    }

                    if (loadedReports.isNotEmpty()) {
                        TextButton(
                            onClick = onClearAll,
                            modifier = Modifier.testTag("clear_history_button"),
                        ) {
                            Text("CLEAR ALL", style = MaterialTheme.typography.labelSmall, color = CriticalCrimson)
                        }
                    }
                }

                when (historyUiState) {
                    CloudHistoryUiState.Loading -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CircularProgressIndicator(
                                color = ElectricCyan,
                                modifier = Modifier.size(36.dp),
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Syncing cloud history...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSteel,
                            )
                        }
                    }

                    is CloudHistoryUiState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudOff,
                                contentDescription = null,
                                tint = CriticalCrimson,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Cloud Sync Unavailable",
                                style = MaterialTheme.typography.titleMedium,
                                color = IceWhite,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = historyUiState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSteel,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    is CloudHistoryUiState.Success -> {
                        if (historyUiState.reports.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(32.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = null,
                                    tint = MutedSteel,
                                    modifier = Modifier.size(48.dp),
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "No Cloud Diagnostics Yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = IceWhite,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Run SCAN NOW from the Home screen to log real network telemetry and before/after repair reports to your Firebase account.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MutedSteel,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .navigationBarsPadding(),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(historyUiState.reports, key = { it.id }) { item ->
                                    TacticalCard(
                                        modifier = Modifier.fillMaxWidth(),
                                        borderColor = healthColor(item.afterHealthScore.toInt()).copy(alpha = 0.45f),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                StatusPill(
                                                    text = if (item.repairCompleted) "REPAIRED" else "SCAN",
                                                    color = if (item.repairCompleted) NeonEmerald else ElectricCyan,
                                                )
                                                Text(
                                                    text = "${item.gameDisplayName} • ${dateFormat.format(Date(item.displayTimestampMs()))}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MutedSteel,
                                                )
                                            }
                                            IconButton(
                                                onClick = { onDeleteReport(item.id) },
                                                modifier = Modifier.minimumInteractiveComponentSize(),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Delete,
                                                    contentDescription = stringResource(R.string.cd_delete_report),
                                                    tint = MutedSteel,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = if (item.repairCompleted) {
                                                "Health ${item.beforeHealthScore}% → ${item.afterHealthScore}%  |  Ping ${item.beforePingMs ?: "--"}ms → ${item.afterPingMs ?: "--"}ms"
                                            } else {
                                                "Health ${item.afterHealthScore}%  |  Ping ${item.afterPingMs ?: "--"}ms  |  Loss ${item.afterPacketLoss}%"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = IceWhite,
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "${item.transportLabel} • ${item.summaryNote}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MutedSteel,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsAndCompatibilitySheet(
    userDisplayLabel: String,
    hasPhoneStatePermission: Boolean,
    hasUsageStatsPermission: Boolean,
    onRequestPhoneState: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        contentColor = IceWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = null,
                    tint = ElectricCyan,
                )
                Text(
                    text = "ACCOUNT & DIAGNOSTIC PERMISSIONS",
                    style = MaterialTheme.typography.titleSmall,
                    color = IceWhite,
                )
            }

            // Firebase Cloud Account Card
            TacticalCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = NeonEmerald.copy(alpha = 0.5f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudDone,
                            contentDescription = null,
                            tint = NeonEmerald,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = userDisplayLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = IceWhite,
                            )
                            Text(
                                text = "Firebase Cloud Sync active",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSteel,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onSignOut()
                        },
                        border = BorderStroke(1.dp, CriticalCrimson.copy(alpha = 0.65f)),
                        modifier = Modifier.testTag("sheet_sign_out_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = stringResource(R.string.cd_sign_out),
                            tint = CriticalCrimson,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_sign_out),
                            style = MaterialTheme.typography.labelSmall,
                            color = CriticalCrimson,
                        )
                    }
                }
            }

            Text(
                text = "Netfix AI works without root or Shizuku. Granting these optional Android permissions unlocks deeper 4G/5G radio detail and per-app background traffic visibility.",
                style = MaterialTheme.typography.bodySmall,
                color = MutedSteel,
            )

            // 1. Phone State (4G/5G NR/NSA detection)
            TacticalCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (hasPhoneStatePermission) NeonEmerald.copy(alpha = 0.5f) else TacticalOutline,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "4G/5G Radio Classification",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite,
                        )
                        Text(
                            text = "READ_PHONE_STATE lets Netfix AI distinguish 5G NR vs 4G LTE stability on Android 11–16.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSteel,
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    if (hasPhoneStatePermission) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Granted",
                            tint = NeonEmerald,
                        )
                    } else {
                        Button(
                            onClick = onRequestPhoneState,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = AmoledBlack,
                            ),
                            modifier = Modifier.testTag("grant_phone_state_button"),
                        ) {
                            Text("GRANT", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // 2. Usage Stats (Optional Background Data App Identification)
            TacticalCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (hasUsageStatsPermission) NeonEmerald.copy(alpha = 0.5f) else TacticalOutline,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Background App Data Visibility",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite,
                        )
                        Text(
                            text = "Optional Usage Access identifies which apps used the most background data before gaming.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSteel,
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    if (hasUsageStatsPermission) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Granted",
                            tint = NeonEmerald,
                        )
                    } else {
                        OutlinedButton(
                            onClick = onOpenUsageAccessSettings,
                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                            modifier = Modifier.testTag("open_usage_access_button"),
                        ) {
                            Text("ENABLE", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                        }
                    }
                }
            }

            // Device & Safety Compatibility Guarantee
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DeepGraphite.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Filled.PhoneAndroid,
                    contentDescription = null,
                    tint = NeonEmerald,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Android 16, Redmi Note 11T 5G & crDroid Safe: Never silently modifies APN, radio bands, or VPN. Every privileged setting opens only with your explicit approval.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSteel,
                )
            }
        }
    }
}
