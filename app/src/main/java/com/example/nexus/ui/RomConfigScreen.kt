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
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.nexus.viewmodel.NexusUiState
import com.example.ui.components.DiagnosticStatusBadge
import com.example.ui.components.NexusCard
import com.example.ui.components.diagnosticStatusColor
import com.example.ui.theme.AmoledBlack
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
import com.example.ui.theme.TacticalOutline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RomConfigScreen(
    uiState: NexusUiState,
    onRefreshConfig: () -> Unit,
    onCreateBackup: () -> Unit,
    onDeleteBackup: (String) -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Properties", "Config Files", "Backups (${uiState.romBackups.size})")
    var expandedFilePath by remember { mutableStateOf<String?>(null) }
    var expandedBackupId by remember { mutableStateOf<String?>(null) }
    val dateFormat = remember { SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault()) }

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CUSTOM ROM CONFIG",
                            style = MaterialTheme.typography.headlineMedium,
                            color = IceWhite,
                        )
                        Text(
                            text = "${uiState.telemetry.customRomName} • Read-Only Inspection & Backup",
                            style = MaterialTheme.typography.bodySmall,
                            color = NexusPurpleSoft,
                        )
                    }
                    IconButton(
                        onClick = onRefreshConfig,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("refresh_rom_config_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh ROM configuration", tint = IceWhite)
                    }
                }
            }

            // Non-destructive inspection notice
            item {
                NexusCard(borderColor = NexusPurple.copy(alpha = 0.45f)) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = if (uiState.rootStatus?.isAuthorized == true) NeonEmerald else HighAmber,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Custom ROM settings that differ from stock AOSP defaults (such as crDroid, LineageOS, or PixelOS tweaks) are NOT assumed broken. Editing system properties directly is disabled unless Level 3 Root/Shizuku write privileges are verified.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSteel,
                        )
                    }
                }
            }

            // Segmented Tabs
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { index, label ->
                        SegmentedButton(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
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

            when (selectedTab) {
                0 -> {
                    item {
                        Button(
                            onClick = onCreateBackup,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricBlue,
                                contentColor = IceWhite,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("create_rom_backup_button"),
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_create_backup), style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    items(uiState.romProperties, key = { it.key }) { prop ->
                        val c = diagnosticStatusColor(prop.status)
                        NexusCard(borderColor = c.copy(alpha = 0.4f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Filled.Tune, contentDescription = null, tint = ElectricBlueBright, modifier = Modifier.size(16.dp))
                                    Text(prop.key, style = MaterialTheme.typography.labelMedium, color = ElectricBlueBright)
                                }
                                DiagnosticStatusBadge(status = prop.status)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = DeepGraphite.copy(alpha = 0.72f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("CURRENT: ${prop.currentValue}", style = MaterialTheme.typography.labelMedium, color = IceWhite)
                                    Text("SAFE REFERENCE: ${prop.safeReferenceDefault}", style = MaterialTheme.typography.labelSmall, color = MutedSteel)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(prop.explanation, style = MaterialTheme.typography.bodySmall, color = IceWhite.copy(alpha = 0.88f))
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(prop.note, style = MaterialTheme.typography.bodySmall, color = c)
                        }
                    }
                }

                1 -> {
                    items(uiState.romConfigFiles, key = { it.path }) { fileInfo ->
                        val isExpanded = expandedFilePath == fileInfo.path
                        NexusCard(
                            borderColor = if (fileInfo.accessible) ElectricBlue.copy(alpha = 0.45f) else TacticalOutline,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Description,
                                        contentDescription = null,
                                        tint = if (fileInfo.accessible) NeonEmerald else MutedSteel,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Column {
                                        Text(fileInfo.label, style = MaterialTheme.typography.titleMedium, color = IceWhite)
                                        Text(fileInfo.path, style = MaterialTheme.typography.labelSmall, color = ElectricBlueBright)
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (fileInfo.accessible) NeonEmerald.copy(alpha = 0.14f) else HighAmber.copy(alpha = 0.14f),
                                ) {
                                    Text(
                                        text = when {
                                            fileInfo.writable -> "READ/WRITE"
                                            fileInfo.accessible -> "READ-ONLY"
                                            else -> "PROTECTED"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (fileInfo.accessible) NeonEmerald else HighAmber,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            if (!fileInfo.accessible) {
                                Text(
                                    text = fileInfo.accessError ?: "Restricted by Android SELinux sandbox.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSteel,
                                )
                            } else {
                                Text(
                                    text = "${fileInfo.lineCount} lines • ${fileInfo.sizeBytes} bytes (actual device file)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSteel,
                                )
                                TextButton(
                                    onClick = { expandedFilePath = if (isExpanded) null else fileInfo.path },
                                    modifier = Modifier.testTag("toggle_file_${fileInfo.path.hashCode()}"),
                                ) {
                                    Text(
                                        text = if (isExpanded) "HIDE FILE CONTENTS" else "VIEW ACTUAL CONTENTS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricBlueBright,
                                    )
                                }
                                if (isExpanded) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = DeepNavy,
                                        border = BorderStroke(1.dp, TacticalOutline),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = fileInfo.contentPreview.ifBlank { "(empty file)" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = IceWhite.copy(alpha = 0.9f),
                                            modifier = Modifier.padding(10.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    item {
                        Button(
                            onClick = onCreateBackup,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = IceWhite),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("SNAPSHOT CURRENT ROM PROPERTIES", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    if (uiState.romBackups.isEmpty()) {
                        item {
                            NexusCard {
                                Text("No Local ROM Backups Yet", style = MaterialTheme.typography.titleMedium, color = IceWhite)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Create a local JSON snapshot of your current live ROM properties so you can compare diffs after OTA updates or kernel/ROM changes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSteel,
                                )
                            }
                        }
                    } else {
                        items(uiState.romBackups, key = { it.id }) { bak ->
                            val expanded = expandedBackupId == bak.id
                            val currentMap = uiState.romProperties.associate { it.key to it.currentValue }
                            val changedKeys = bak.propertiesMap.filter { (k, oldVal) ->
                                currentMap[k] != null && currentMap[k] != oldVal
                            }

                            NexusCard(borderColor = ElectricBlue.copy(alpha = 0.4f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bak.romLabel, style = MaterialTheme.typography.titleMedium, color = IceWhite)
                                        Text(
                                            text = "${dateFormat.format(Date(bak.createdAtMs))} • ${bak.propertyCount} properties",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricBlueBright,
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteBackup(bak.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = stringResource(R.string.cd_delete_report),
                                            tint = MutedSteel,
                                        )
                                    }
                                }
                                Text(
                                    text = if (changedKeys.isEmpty()) {
                                        "Live device properties match this backup snapshot."
                                    } else {
                                        "${changedKeys.size} property difference(s) detected vs current live state."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (changedKeys.isEmpty()) NeonEmerald else HighAmber,
                                )
                                TextButton(onClick = { expandedBackupId = if (expanded) null else bak.id }) {
                                    Text(
                                        text = if (expanded) "HIDE SNAPSHOT" else "INSPECT BACKUP & RESTORE NOTES",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NexusPurpleSoft,
                                    )
                                }
                                if (expanded) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = DeepNavy,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            bak.propertiesMap.forEach { (k, v) ->
                                                Text("$k = $v", style = MaterialTheme.typography.labelSmall, color = IceWhite)
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "File: ${bak.filePath.substringAfterLast("/")}\nRestoring read-only system properties requires verified Level 3 Root/Shizuku privileges.",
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
}
