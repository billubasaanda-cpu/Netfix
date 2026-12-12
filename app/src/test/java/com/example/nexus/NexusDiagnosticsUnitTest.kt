package com.example.nexus

import com.example.nexus.engine.DeepSystemScanner
import com.example.nexus.engine.RomConfigManager
import com.example.nexus.engine.UpdateCenterManager
import com.example.nexus.model.DiagnosticFinding
import com.example.nexus.model.DiagnosticStatus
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
}
