package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "scan_reports")
data class ScanReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long,
    val gameProfileId: String,
    val gameDisplayName: String,
    val transportLabel: String,
    val isRepairCompleted: Boolean,
    val beforeHealthScore: Int,
    val afterHealthScore: Int,
    val beforePingMs: Int?,
    val afterPingMs: Int?,
    val beforeJitterMs: Int?,
    val afterJitterMs: Int?,
    val beforePacketLoss: Int,
    val afterPacketLoss: Int,
    val beforeDnsMs: Int?,
    val afterDnsMs: Int?,
    val totalIssuesDetected: Int,
    val fixedCount: Int,
    val partialCount: Int,
    val manualCount: Int,
    val cannotFixCount: Int,
    val summaryNote: String,
)
