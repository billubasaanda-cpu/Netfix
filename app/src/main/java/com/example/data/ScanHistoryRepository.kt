package com.example.data

import com.example.model.DetectedIssue
import com.example.model.NetworkScanSnapshot
import com.example.model.RepairReport
import kotlinx.coroutines.flow.Flow

class ScanHistoryRepository(private val dao: ScanReportDao) {

    val recentReports: Flow<List<ScanReportEntity>> = dao.observeRecentReports()

    suspend fun saveScanSnapshot(
        snapshot: NetworkScanSnapshot,
        issues: List<DetectedIssue>,
        aiBrief: String?,
    ): Long {
        val summary = aiBrief?.take(220) ?: if (issues.isEmpty()) {
            "Clean scan — no network issues detected."
        } else {
            "${issues.size} issue(s) detected: ${issues.take(2).joinToString(", ") { it.title }}"
        }

        val entity = ScanReportEntity(
            timestampMs = snapshot.timestampMs,
            gameProfileId = snapshot.activeGame.id,
            gameDisplayName = snapshot.activeGame.displayName,
            transportLabel = snapshot.interfaceInfo.transportLabel,
            isRepairCompleted = false,
            beforeHealthScore = snapshot.healthScore,
            afterHealthScore = snapshot.healthScore,
            beforePingMs = snapshot.activeGameSummary.pingMs ?: snapshot.coreLatencyStats.avgPingMs,
            afterPingMs = snapshot.activeGameSummary.pingMs ?: snapshot.coreLatencyStats.avgPingMs,
            beforeJitterMs = snapshot.activeGameSummary.jitterMs ?: snapshot.coreLatencyStats.jitterMs,
            afterJitterMs = snapshot.activeGameSummary.jitterMs ?: snapshot.coreLatencyStats.jitterMs,
            beforePacketLoss = maxOf(snapshot.coreLatencyStats.packetLossPercent, snapshot.activeGameSummary.packetLossPercent),
            afterPacketLoss = maxOf(snapshot.coreLatencyStats.packetLossPercent, snapshot.activeGameSummary.packetLossPercent),
            beforeDnsMs = snapshot.systemDnsResolveMs,
            afterDnsMs = snapshot.systemDnsResolveMs,
            totalIssuesDetected = issues.size,
            fixedCount = 0,
            partialCount = 0,
            manualCount = 0,
            cannotFixCount = 0,
            summaryNote = summary,
        )
        return dao.insertReport(entity)
    }

    suspend fun saveRepairReport(report: RepairReport): Long {
        val before = report.beforeSnapshot
        val after = report.afterSnapshot
        val delta = after.healthScore - before.healthScore
        val deltaText = when {
            delta > 0 -> "Health +$delta%"
            delta < 0 -> "Health $delta%"
            else -> "Health steady at ${after.healthScore}%"
        }
        val summary = "$deltaText • ${report.fixedCount} fixed, ${report.partialCount} partial, ${report.manualCount} manual"

        val entity = ScanReportEntity(
            timestampMs = report.timestampMs,
            gameProfileId = report.gameProfile.id,
            gameDisplayName = report.gameProfile.displayName,
            transportLabel = after.interfaceInfo.transportLabel,
            isRepairCompleted = true,
            beforeHealthScore = before.healthScore,
            afterHealthScore = after.healthScore,
            beforePingMs = before.activeGameSummary.pingMs ?: before.coreLatencyStats.avgPingMs,
            afterPingMs = after.activeGameSummary.pingMs ?: after.coreLatencyStats.avgPingMs,
            beforeJitterMs = before.activeGameSummary.jitterMs ?: before.coreLatencyStats.jitterMs,
            afterJitterMs = after.activeGameSummary.jitterMs ?: after.coreLatencyStats.jitterMs,
            beforePacketLoss = maxOf(before.coreLatencyStats.packetLossPercent, before.activeGameSummary.packetLossPercent),
            afterPacketLoss = maxOf(after.coreLatencyStats.packetLossPercent, after.activeGameSummary.packetLossPercent),
            beforeDnsMs = before.systemDnsResolveMs,
            afterDnsMs = after.systemDnsResolveMs,
            totalIssuesDetected = report.totalDetected,
            fixedCount = report.fixedCount,
            partialCount = report.partialCount,
            manualCount = report.manualCount,
            cannotFixCount = report.cannotFixCount,
            summaryNote = summary,
        )
        return dao.insertReport(entity)
    }

    suspend fun deleteReport(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}
