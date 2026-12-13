package com.example.nexus

import com.example.model.LatencyProbeStats
import com.example.nexus.engine.AdvancedAccessEngine
import com.example.nexus.engine.AdvancedNetworkDiagnosticsEngine
import com.example.nexus.engine.DeepSystemScanner
import com.example.nexus.engine.GamingNetworkOptimizer
import com.example.nexus.engine.RomConfigManager
import com.example.nexus.engine.UpdateCenterManager
import com.example.nexus.model.DiagnosticFinding
import com.example.nexus.model.DiagnosticStatus
import com.example.nexus.model.GamingNetworkMetrics
import com.example.nexus.model.RepairCategory
import com.example.nexus.model.RomBackupSnapshot
import com.example.nexus.model.RomPropertyEntry
import com.example.nexus.model.ScanModuleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NexusDiagnosticsUnitTest {

    private fun sampleFinding(id: String, status: DiagnosticStatus) = DiagnosticFinding(
        id = id,
        module = ScanModuleType.ANDROID_SYSTEM,
        category = RepairCategory.ANDROID_CONFIG,
        title = "Check $id",
        status = status,
        technicalExplanation = "Measured live telemetry.",
        evidence = "evidence=$id",
        possibleCause = "n/a",
        recommendedFix = "n/a",
    )

    private fun sampleGamingMetrics(
        avgPing: Int?,
        jitter: Int?,
        loss: Int,
    ) = GamingNetworkMetrics(
        timestampMs = 1_700_000_000_000L,
        avgPingMs = avgPing,
        minPingMs = avgPing?.minus(4),
        maxPingMs = avgPing?.plus(6),
        pingSpreadMs = 10,
        jitterMs = jitter,
        packetLossPercent = loss,
        connectionDrops = 0,
        dnsResponseMs = 24,
        routeStabilityLabel = "Consistent route",
        routeStable = loss < 4,
        transportLabel = "5G NR",
        rawLatencyStats = LatencyProbeStats(
            targetName = "Core Edge",
            host = "1.1.1.1",
            port = 443,
            probesSent = 10,
            probesSucceeded = 10 - (loss / 10),
            avgPingMs = avgPing,
            minPingMs = avgPing?.minus(4),
            maxPingMs = avgPing?.plus(6),
            jitterMs = jitter,
            packetLossPercent = loss,
            timeoutsCount = loss / 10,
            sampleRttsMs = emptyList(),
        ),
    )

    @Test
    fun healthScore_isDeterministicAndIgnoresUnableToInspect() {
        val findings = listOf(
            sampleFinding("f1", DiagnosticStatus.HEALTHY),
            sampleFinding("f2", DiagnosticStatus.UNABLE_TO_INSPECT),
            sampleFinding("f3", DiagnosticStatus.WARNING), // -10
            sampleFinding("f4", DiagnosticStatus.CRITICAL), // -22
        )
        assertEquals(68, DeepSystemScanner.calculateEvidenceHealthScore(findings))
    }

    @Test
    fun healthScore_returnsNeutral50WhenNothingInspectable() {
        val findings = listOf(
            sampleFinding("f1", DiagnosticStatus.UNABLE_TO_INSPECT),
        )
        assertEquals(50, DeepSystemScanner.calculateEvidenceHealthScore(findings))
    }

    @Test
    fun romSyntaxInspector_detectsMalformedLinesAndConflictingDuplicatesWithoutFalsePositives() {
        val propLines = listOf(
            "# crDroid build properties",
            "ro.crdroid.version=10.5",
            "ro.build.type=userdebug",
            "broken_line_without_equals",
            "ro.build.type=eng",
            "bad key=123",
        )
        val issues = RomConfigManager.inspectConfigFileSyntax("/system/build.prop", propLines)
        assertEquals(3, issues.size)
        assertEquals("Malformed property", issues[0].issueType)
        assertEquals(4, issues[0].lineNumber)
        assertEquals("Conflicting duplicate", issues[1].issueType)
        assertEquals(5, issues[1].lineNumber)
        assertEquals("Invalid key", issues[2].issueType)
        assertEquals(6, issues[2].lineNumber)
    }

    @Test
    fun romSyntaxInspector_acceptsValidCustomRomPropertiesCleanly() {
        val validLines = listOf(
            "# Valid crDroid / LineageOS build.prop",
            "ro.crdroid.version=11.0",
            "ro.lineage.version=21.0",
            "ro.build.type=userdebug",
            "dalvik.vm.heapgrowthlimit=256m",
        )
        val issues = RomConfigManager.inspectConfigFileSyntax("/system/build.prop", validLines)
        assertTrue(issues.isEmpty())
    }

    @Test
    fun backupDiffVerification_identifiesDriftedPropertiesAccurately() {
        val backup = RomBackupSnapshot(
            id = "bak_1",
            createdAtMs = 1_700_000_000_000L,
            romLabel = "crDroid 11",
            propertyCount = 2,
            filePath = "/tmp/bak_1.json",
            propertiesMap = mapOf(
                "ro.build.type" to "userdebug",
                "ro.sf.lcd_density" to "420",
            ),
        )
        val live = listOf(
            RomPropertyEntry(
                key = "ro.build.type",
                currentValue = "userdebug",
                safeReferenceDefault = "user",
                status = DiagnosticStatus.HEALTHY,
                explanation = "",
                differsFromAospDefault = true,
                note = "",
            ),
            RomPropertyEntry(
                key = "ro.sf.lcd_density",
                currentValue = "440",
                safeReferenceDefault = "320–480 dpi",
                status = DiagnosticStatus.HEALTHY,
                explanation = "",
                differsFromAospDefault = false,
                note = "",
            ),
        )
        val diff = RomConfigManager.compareBackupAgainstLive(backup, live)
        assertEquals(2, diff.size)
        assertFalse(diff.first { it.key == "ro.build.type" }.changed)
        assertTrue(diff.first { it.key == "ro.sf.lcd_density" }.changed)
    }

    @Test
    fun updateVersionComparator_comparesSemanticVersionsCorrectly() {
        assertTrue(UpdateCenterManager.isRemoteVersionNewer("1.0.0", "1.1.0"))
        assertTrue(UpdateCenterManager.isRemoteVersionNewer("1.0", "1.0.1"))
        assertFalse(UpdateCenterManager.isRemoteVersionNewer("1.2.0", "1.2.0"))
        assertFalse(UpdateCenterManager.isRemoteVersionNewer("2.0.0", "1.9.9"))
    }

    @Test
    fun jioCarrierDetector_identifiesJioMccMncAndOperatorWithoutFalsePositives() {
        assertTrue(AdvancedNetworkDiagnosticsEngine.isJioCarrier("Jio 4G", ""))
        assertTrue(AdvancedNetworkDiagnosticsEngine.isJioCarrier("", "405872"))
        assertTrue(AdvancedNetworkDiagnosticsEngine.isJioCarrier("IND-JIO", "405854"))
        assertFalse(AdvancedNetworkDiagnosticsEngine.isJioCarrier("Airtel", "40410"))
    }

    @Test
    fun dualStackEvaluator_flagsIpv6BlackholeAndIpv4MissingCleanly() {
        val (statusBlackhole, msgBlackhole) = AdvancedNetworkDiagnosticsEngine.evaluateDualStack(
            hasIpv4Addr = true,
            hasIpv6Addr = true,
            ipv4Reachable = true,
            ipv6Reachable = false,
            ipv4Ms = 35,
            ipv6Ms = null,
            hasMismatch = true,
        )
        assertEquals(DiagnosticStatus.WARNING, statusBlackhole)
        assertTrue(msgBlackhole.contains("IPv6 route failed"))

        val (statusClatMissing, msgClatMissing) = AdvancedNetworkDiagnosticsEngine.evaluateDualStack(
            hasIpv4Addr = false,
            hasIpv6Addr = true,
            ipv4Reachable = false,
            ipv6Reachable = true,
            ipv4Ms = null,
            ipv6Ms = 42,
            hasMismatch = false,
        )
        assertEquals(DiagnosticStatus.WARNING, statusClatMissing)
        assertTrue(msgClatMissing.contains("IPv4 route unreachable"))
    }

    @Test
    fun adbPrivateDnsAllowlist_rejectsArbitraryOrInjectedHostnames() {
        assertTrue(AdvancedAccessEngine.isSafePrivateDnsHostname("1dot1dot1dot1.cloudflare-dns.com"))
        assertTrue(AdvancedAccessEngine.isSafePrivateDnsHostname("dns.google"))
        assertFalse(AdvancedAccessEngine.isSafePrivateDnsHostname("dns.google; rm -rf /"))
        assertFalse(AdvancedAccessEngine.isSafePrivateDnsHostname("evil.example.com"))
    }

    @Test
    fun gamingOptimizer_neverClaimsPingImprovementWhenNoImprovementMeasured() {
        val before = sampleGamingMetrics(avgPing = 54, jitter = 8, loss = 0)
        val afterSame = sampleGamingMetrics(avgPing = 55, jitter = 9, loss = 0)
        val noImprove = GamingNetworkOptimizer.evaluateOptimizationDelta(before, afterSame, "Socket reset")
        assertFalse(noImprove.measuredImprovement)
        assertTrue(noImprove.honestVerdict.contains("No ping reduction measured"))

        val afterBetter = sampleGamingMetrics(avgPing = 40, jitter = 4, loss = 0)
        val improved = GamingNetworkOptimizer.evaluateOptimizationDelta(before, afterBetter, "Socket reset")
        assertTrue(improved.measuredImprovement)
        assertEquals(-14, improved.pingDeltaMs)
        assertTrue(improved.honestVerdict.contains("Measured improvement"))
    }
}
