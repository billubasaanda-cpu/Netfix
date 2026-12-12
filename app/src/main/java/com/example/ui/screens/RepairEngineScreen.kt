package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.RepairOutcome
import com.example.model.RepairStepState
import com.example.model.SettingsConfirmationRequest
import com.example.ui.components.RadarSweepCanvas
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalCard
import com.example.ui.components.outcomeColor
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.CriticalCrimson
import com.example.ui.theme.DeepGraphite
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HighAmber
import com.example.ui.theme.IceWhite
import com.example.ui.theme.MediumGold
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TacticalOutline
import com.example.viewmodel.NetfixUiState

@Composable
fun RepairEngineScreen(
    uiState: NetfixUiState,
    onApproveOpenSettings: () -> Unit,
    onConfirmReturnedFromSettings: () -> Unit,
    onSkipSettings: () -> Unit,
    onCancelAndExit: () -> Unit,
) {
    var showCancelDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = uiState.isRepairing) {
        showCancelDialog = true
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            containerColor = ObsidianCard,
            title = {
                Text(
                    text = "Stop Active Repair?",
                    style = MaterialTheme.typography.titleLarge,
                    color = IceWhite,
                )
            },
            text = {
                Text(
                    text = "The repair engine is still executing and verifying fixes. Stopping now will skip the post-repair diagnostic verification.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSteel,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelDialog = false
                        onCancelAndExit()
                    },
                ) {
                    Text("Stop Repair", color = CriticalCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) {
                    Text("Continue", color = ElectricCyan)
                }
            },
        )
    }

    val pct = (uiState.repairProgressFraction * 100).toInt().coerceIn(0, 100)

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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header + Progress Orb
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (uiState.isPostRepairScanning) {
                                "POST-REPAIR VERIFICATION"
                            } else {
                                "AUTOMATIC REPAIR ENGINE"
                            },
                            style = MaterialTheme.typography.headlineMedium,
                            color = IceWhite,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (uiState.isPostRepairScanning) {
                                "Repeating full diagnostics to verify real improvements"
                            } else {
                                "Step ${(uiState.currentRepairIndex + 1).coerceAtMost(uiState.repairSteps.size.coerceAtLeast(1))} of ${uiState.repairSteps.size}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(
                            modifier = Modifier.size(144.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            RadarSweepCanvas(
                                progressFraction = uiState.repairProgressFraction,
                                accentColor = if (uiState.isPostRepairScanning) NeonEmerald else ElectricCyan,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "$pct%",
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = if (uiState.isPostRepairScanning) NeonEmerald else ElectricCyan,
                                )
                                Text(
                                    text = if (uiState.isPostRepairScanning) "VERIFY" else "REPAIR",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSteel,
                                )
                            }
                        }
                    }
                }

                // Current Activity Status Card
                item {
                    TacticalCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = ElectricCyan.copy(alpha = 0.55f),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Build,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "CURRENT ACTIVITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = uiState.activeRepairMessage.ifBlank { "Executing safe Android repairs..." },
                            style = MaterialTheme.typography.bodyMedium,
                            color = IceWhite,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { uiState.repairProgressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = NeonEmerald,
                            trackColor = DeepGraphite,
                        )
                    }
                }

                // Interactive User Confirmation Gate when Android Requires Privileged Settings
                uiState.pendingSettingsRequest?.let { request ->
                    item(key = "settings_gate_${request.issueId}") {
                        UserApprovalSettingsCard(
                            request = request,
                            awaitingReturn = uiState.awaitingReturnFromSettings,
                            onApproveOpen = onApproveOpenSettings,
                            onVerifyNow = onConfirmReturnedFromSettings,
                            onSkip = onSkipSettings,
                        )
                    }
                }

                // Live Queue of Every Detected Issue Being Repaired & Verified
                item {
                    Text(
                        text = "REPAIR PIPELINE & VERIFICATION LOG",
                        style = MaterialTheme.typography.titleSmall,
                        color = MutedSteel,
                    )
                }

                itemsIndexed(
                    items = uiState.repairSteps,
                    key = { _, step -> step.issue.id },
                ) { index, step ->
                    RepairStepCard(
                        stepNumber = index + 1,
                        step = step,
                    )
                }
            }
        }
    }
}

@Composable
private fun UserApprovalSettingsCard(
    request: SettingsConfirmationRequest,
    awaitingReturn: Boolean,
    onApproveOpen: () -> Unit,
    onVerifyNow: () -> Unit,
    onSkip: () -> Unit,
) {
    TacticalCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_confirmation_card"),
        borderColor = MediumGold,
        containerColor = DeepGraphite,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = null,
                tint = MediumGold,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = if (awaitingReturn) "READY TO VERIFY CHANGE" else "USER CONFIRMATION REQUIRED",
                style = MaterialTheme.typography.titleSmall,
                color = MediumGold,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = request.title,
            style = MaterialTheme.typography.titleMedium,
            color = IceWhite,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = request.explanation,
            style = MaterialTheme.typography.bodyMedium,
            color = IceWhite.copy(alpha = 0.9f),
        )

        if (!request.clipboardValue.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(AmoledBlack)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(16.dp),
                )
                Column {
                    Text(
                        text = request.clipboardLabel ?: "Private DNS Hostname",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSteel,
                    )
                    Text(
                        text = request.clipboardValue,
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Android Restriction: ${request.androidRestriction}",
            style = MaterialTheme.typography.bodySmall,
            color = MutedSteel,
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (!awaitingReturn) {
            Button(
                onClick = onApproveOpen,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("approve_settings_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = AmoledBlack,
                ),
            ) {
                Text(
                    text = request.actionButtonLabel.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onSkip,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("skip_settings_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, TacticalOutline),
            ) {
                Text(
                    text = "SKIP — MARK MANUAL",
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedSteel,
                )
            }
        } else {
            Button(
                onClick = onVerifyNow,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("verify_settings_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeonEmerald,
                    contentColor = AmoledBlack,
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.Verified,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "I'M BACK — VERIFY FIX NOW",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onApproveOpen,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                ) {
                    Text(
                        text = "REOPEN SETTINGS",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                    )
                }
                OutlinedButton(
                    onClick = onSkip,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TacticalOutline),
                ) {
                    Text(
                        text = "SKIP STEP",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSteel,
                    )
                }
            }
        }
    }
}

@Composable
private fun RepairStepCard(
    stepNumber: Int,
    step: RepairStepState,
) {
    val color = outcomeColor(step.outcome)
    TacticalCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = color.copy(alpha = if (step.outcome == RepairOutcome.PENDING) 0.25f else 0.55f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                when (step.outcome) {
                    RepairOutcome.RUNNING, RepairOutcome.VERIFYING -> CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = ElectricCyan,
                    )
                    RepairOutcome.FIXED -> Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = NeonEmerald,
                        modifier = Modifier.size(20.dp),
                    )
                    RepairOutcome.PARTIALLY_FIXED -> Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = HighAmber,
                        modifier = Modifier.size(20.dp),
                    )
                    RepairOutcome.CANNOT_FIX -> Icon(
                        imageVector = Icons.Filled.Cancel,
                        contentDescription = null,
                        tint = CriticalCrimson,
                        modifier = Modifier.size(20.dp),
                    )
                    RepairOutcome.MANUAL_REQUIRED, RepairOutcome.AWAITING_USER_ACTION -> Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(20.dp),
                    )
                    RepairOutcome.PENDING -> Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(DeepGraphite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "$stepNumber",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSteel,
                        )
                    }
                }
                Text(
                    text = step.issue.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = IceWhite,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusPill(text = step.outcome.label, color = color)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = step.statusLog,
            style = MaterialTheme.typography.bodySmall,
            color = MutedSteel,
        )

        if (!step.verificationDetail.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = step.verificationDetail,
                style = MaterialTheme.typography.labelMedium,
                color = color,
            )
        }
    }
}
