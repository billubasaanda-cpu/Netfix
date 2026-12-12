package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.GameProfile
import com.example.ui.components.TacticalCard
import com.example.ui.components.healthColor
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
fun HomeScreen(
    uiState: NetfixUiState,
    historyCount: Int,
    userDisplayLabel: String,
    onSelectGame: (GameProfile) -> Unit,
    onScanNow: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPermissions: () -> Unit,
    onSignOut: () -> Unit,
) {
    val live = uiState.liveStatus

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
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Header Brand Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            ElectricCyan.copy(alpha = 0.22f),
                                            NeonEmerald.copy(alpha = 0.16f),
                                        ),
                                    ),
                                )
                                .border(1.dp, ElectricCyan.copy(alpha = 0.65f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.brand_wordmark),
                                style = MaterialTheme.typography.headlineMedium,
                                color = IceWhite,
                            )
                            Text(
                                text = stringResource(R.string.brand_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onOpenHistory,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("history_button"),
                        ) {
                            Box {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = stringResource(R.string.cd_history),
                                    tint = IceWhite,
                                )
                                if (historyCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(NeonEmerald),
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onOpenPermissions,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("permissions_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Security,
                                contentDescription = stringResource(R.string.cd_permissions),
                                tint = if (uiState.hasPhoneStatePermission) NeonEmerald else ElectricCyan,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Cloud Sync Account Strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DeepGraphite.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, TacticalOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudDone,
                                contentDescription = null,
                                tint = NeonEmerald,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Cloud Synced • $userDisplayLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = IceWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sign_out_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = stringResource(R.string.cd_sign_out),
                                tint = MutedSteel,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.action_sign_out),
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSteel,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Active Game Profile Selector
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SportsEsports,
                            contentDescription = null,
                            tint = MutedSteel,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "TARGET GAME PROFILE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSteel,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GameProfile.entries.forEach { profile ->
                            val selected = profile == uiState.activeGame
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) ElectricCyanContainer else ObsidianCard,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) ElectricCyan else TacticalOutline,
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectGame(profile) }
                                    .testTag("game_pill_${profile.id}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) NeonEmerald else MutedSteel.copy(alpha = 0.5f)),
                                    )
                                    Text(
                                        text = profile.shortName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) ElectricCyan else IceWhite,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(26.dp))

                // ONE BIG CIRCULAR SCAN NOW BUTTON
                ScanNowHeroOrb(
                    isConnected = live.isConnected,
                    activeGameName = uiState.activeGame.displayName,
                    onClick = onScanNow,
                )

                Spacer(modifier = Modifier.height(26.dp))

                // 2x2 Live Telemetry Grid
                val internetStatusText = when {
                    !live.isConnected -> "Offline"
                    live.isCaptivePortal -> "Sign-In Req."
                    live.isValidated -> "Online"
                    else -> "No Internet"
                }
                val internetColor = when {
                    !live.isConnected -> CriticalCrimson
                    live.isCaptivePortal -> HighAmber
                    live.isValidated -> NeonEmerald
                    else -> HighAmber
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HomeTelemetryTile(
                        title = stringResource(R.string.label_internet_status),
                        value = internetStatusText,
                        subtitle = if (live.interruptionsObserved > 0) "${live.interruptionsObserved} drop(s) seen" else "Live validated",
                        accent = internetColor,
                        icon = if (live.isConnected) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                        modifier = Modifier.weight(1f),
                    )
                    HomeTelemetryTile(
                        title = stringResource(R.string.label_network_type),
                        value = live.transportLabel,
                        subtitle = if (live.isVpnActive) "VPN Tunnel Active" else "Active Transport",
                        accent = ElectricCyan,
                        icon = Icons.Filled.SignalCellularAlt,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val pingText = live.livePingMs?.let { "$it ms" } ?: "--"
                    val pingColor = when {
                        live.livePingMs == null -> MutedSteel
                        live.livePingMs <= uiState.activeGame.goodPingMs -> NeonEmerald
                        live.livePingMs <= uiState.activeGame.warnPingMs -> ElectricCyan
                        else -> HighAmber
                    }
                    HomeTelemetryTile(
                        title = stringResource(R.string.label_live_ping),
                        value = pingText,
                        subtitle = uiState.activeGame.displayName + " edge",
                        accent = pingColor,
                        icon = Icons.Filled.Speed,
                        modifier = Modifier.weight(1f),
                    )
                    HomeTelemetryTile(
                        title = stringResource(R.string.label_connection_health),
                        value = "${live.estimatedHealthPercent}%",
                        subtitle = if (live.estimatedHealthPercent >= 80) "Ready for Match" else "Scan Recommended",
                        accent = healthColor(live.estimatedHealthPercent),
                        icon = Icons.Filled.NetworkCheck,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Transparent Non-Root Integrity Strip
                TacticalCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenPermissions() },
                    containerColor = DeepGraphite.copy(alpha = 0.55f),
                    borderColor = TacticalOutline,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = NeonEmerald,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Real Android Diagnostics • Zero Root",
                                style = MaterialTheme.typography.titleSmall,
                                color = IceWhite,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (!uiState.hasPhoneStatePermission) {
                                    "Tap to grant optional 4G/5G radio & background traffic permissions."
                                } else {
                                    "Verified non-root repairs. No fake boosters or silent APN/VPN edits."
                                },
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
private fun ScanNowHeroOrb(
    isConnected: Boolean,
    activeGameName: String,
    onClick: () -> Unit,
) {
    val infinite = rememberInfiniteTransition(label = "orb_pulse")
    val pulseScale by infinite.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_scale",
    )
    val pulseAlpha by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )

    val coreAccent = if (isConnected) ElectricCyan else HighAmber

    Box(
        modifier = Modifier
            .size(258.dp)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            coreAccent.copy(alpha = 0.24f),
                            coreAccent.copy(alpha = 0.06f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = size.minDimension / 2f,
                    ),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        // Animated Outer Radar Rings
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension / 2f - 10.dp.toPx()

            drawCircle(
                color = coreAccent.copy(alpha = pulseAlpha),
                radius = baseRadius * pulseScale.coerceAtMost(1f),
                center = center,
                style = Stroke(width = 1.5.dp.toPx()),
            )
            drawCircle(
                color = NeonEmerald.copy(alpha = 0.22f),
                radius = baseRadius * 0.88f,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
        }

        // Tactile Circular Primary Scan Core
        Surface(
            modifier = Modifier
                .size(196.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .testTag("scan_now_button"),
            shape = CircleShape,
            color = ObsidianCard,
            border = BorderStroke(
                width = 2.5.dp,
                brush = Brush.linearGradient(
                    colors = listOf(coreAccent, NeonEmerald, coreAccent),
                ),
            ),
            shadowElevation = 12.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                coreAccent.copy(alpha = 0.22f),
                                ObsidianCard,
                                AmoledBlack,
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Radar,
                        contentDescription = stringResource(R.string.action_scan_now),
                        tint = coreAccent,
                        modifier = Modifier.size(44.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.action_scan_now),
                        style = MaterialTheme.typography.headlineMedium,
                        color = IceWhite,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "DEEP $activeGameName CHECK",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonEmerald,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeTelemetryTile(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    TacticalCard(
        modifier = modifier,
        borderColor = accent.copy(alpha = 0.35f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MutedSteel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
