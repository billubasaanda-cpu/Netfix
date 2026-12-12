package com.example.nexus.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudHistoryRepository
import com.example.data.CloudHistoryUiState
import com.example.data.CloudScanReport
import com.example.data.resolveFirestoreDatabaseId
import com.example.model.DnsBenchmarkResult
import com.example.model.GameProfile
import com.example.network.NetworkMonitor
import com.example.network.NetworkScanner
import com.example.nexus.engine.AdvancedAccessEngine
import com.example.nexus.engine.DeepSystemScanner
import com.example.nexus.engine.RomConfigManager
import com.example.nexus.engine.SafeSystemRepairEngine
import com.example.nexus.engine.SystemTelemetryCollector
import com.example.nexus.engine.UpdateCenterManager
import com.example.nexus.model.AdbCommandExecutionResult
import com.example.nexus.model.DeepScanProgress
import com.example.nexus.model.DeepScanResult
import com.example.nexus.model.DeviceTelemetrySnapshot
import com.example.nexus.model.DiagnosticFinding
import com.example.nexus.model.DiagnosticStatus
import com.example.nexus.model.RepairSessionStep
import com.example.nexus.model.RomBackupSnapshot
import com.example.nexus.model.RomConfigFileInfo
import com.example.nexus.model.RomPropertyEntry
import com.example.nexus.model.RootStatusInfo
import com.example.nexus.model.ShizukuStatusInfo
import com.example.nexus.model.UpdateCenterState
import com.example.nexus.model.UpdateStatus
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "NexusViewModel"

data class NexusUiState(
    val telemetry: DeviceTelemetrySnapshot = DeviceTelemetrySnapshot(),
    val isRefreshingTelemetry: Boolean = false,
    val hasPhoneStatePermission: Boolean = false,
    val hasUsageStatsPermission: Boolean = false,
    val liveLatencyHistoryMs: List<Int> = emptyList(),
    val dnsBenchmarks: List<DnsBenchmarkResult> = emptyList(),
    val isBenchmarkingDns: Boolean = false,
    val isScanning: Boolean = false,
    val scanProgress: DeepScanProgress? = null,
    val latestScanResult: DeepScanResult? = null,
    val activeRepairSession: RepairSessionStep? = null,
    val completedRepairs: List<RepairSessionStep> = emptyList(),
    val romConfigFiles: List<RomConfigFileInfo> = emptyList(),
    val romProperties: List<RomPropertyEntry> = emptyList(),
    val romBackups: List<RomBackupSnapshot> = emptyList(),
    val isLoadingRomConfig: Boolean = false,
    val adbBridgeUrl: String = "http://127.0.0.1:8787",
    val adbBridgeStatusMessage: String? = null,
    val adbBridgeConnected: Boolean = false,
    val isTestingAdbBridge: Boolean = false,
    val adbCommandHistory: List<AdbCommandExecutionResult> = emptyList(),
    val shizukuStatus: ShizukuStatusInfo? = null,
    val rootStatus: RootStatusInfo? = null,
    val updateState: UpdateCenterState = UpdateCenterState(),
    val customUpdateFeedUrl: String = "",
    val cloudHistoryState: CloudHistoryUiState = CloudHistoryUiState.Success(emptyList()),
    val isUploadingCloudBackup: Boolean = false,
    val snackbarMessage: String? = null,
)

class NexusViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val telemetryCollector = SystemTelemetryCollector(appContext)
    private val networkMonitor = NetworkMonitor(appContext)
    private val networkScanner = NetworkScanner(appContext, networkMonitor)
    private val deepScanner = DeepSystemScanner(
        context = appContext,
        telemetryCollector = telemetryCollector,
        networkScanner = networkScanner,
        networkMonitor = networkMonitor,
    )
    private val romConfigManager = RomConfigManager(appContext, telemetryCollector)
    private val accessEngine = AdvancedAccessEngine(appContext)
    private val repairEngine = SafeSystemRepairEngine(appContext, telemetryCollector, networkScanner)
    private val updateManager = UpdateCenterManager(appContext)

    private val cloudRepository: CloudHistoryRepository by lazy {
        val db = FirebaseFirestore.getInstance(resolveFirestoreDatabaseId(appContext))
        CloudHistoryRepository(db)
    }

    val allowedAdbCommands: List<String> = accessEngine.allowedDiagnosticCommands

    private val _uiState = MutableStateFlow(
        NexusUiState(
            updateState = updateManager.getInitialState(),
        ),
    )
    val uiState: StateFlow<NexusUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null
    private var latencyJob: Job? = null
    private var cloudObserveJob: Job? = null

    init {
        networkMonitor.startMonitoring()
        refreshPermissions()
        refreshDashboardTelemetry()
        refreshRomConfiguration()
        refreshPrivilegeStatuses()
        startLiveLatencyMonitor()
    }

    fun refreshPermissions() {
        _uiState.update {
            it.copy(
                hasPhoneStatePermission = NetworkMonitor.hasPhoneStatePermission(appContext),
                hasUsageStatsPermission = NetworkScanner.hasUsageStatsPermission(appContext),
            )
        }
        networkMonitor.refreshStateFromSystem()
    }

    fun refreshDashboardTelemetry() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingTelemetry = true) }
            try {
                val snap = telemetryCollector.collectTelemetry()
                val existingPing = _uiState.value.liveLatencyHistoryMs.lastOrNull()
                _uiState.update {
                    it.copy(
                        telemetry = snap.copy(livePingMs = existingPing ?: snap.livePingMs),
                        isRefreshingTelemetry = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Telemetry collection failed", e)
                _uiState.update {
                    it.copy(
                        isRefreshingTelemetry = false,
                        snackbarMessage = "Unable to refresh telemetry: ${e.localizedMessage ?: "Unknown error"}",
                    )
                }
            }
        }
    }

    fun startDeepSystemScan() {
        scanJob?.cancel()
        _uiState.update {
            it.copy(
                isScanning = true,
                scanProgress = null,
            )
        }
        scanJob = viewModelScope.launch {
            try {
                val result = deepScanner.runFullDeepScan(
                    onProgress = { progress ->
                        _uiState.update { it.copy(scanProgress = progress) }
                    },
                )
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        latestScanResult = result,
                        telemetry = result.deviceSnapshot,
                        dnsBenchmarks = result.networkSnapshot?.dnsBenchmarks ?: it.dnsBenchmarks,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deep scan failed", e)
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        snackbarMessage = "Deep scan interrupted: ${e.localizedMessage ?: "Unknown error"}",
                    )
                }
            }
        }
    }

    fun prepareSafeRepair(finding: DiagnosticFinding) {
        viewModelScope.launch {
            try {
                val session = repairEngine.prepareRepairStep(finding)
                _uiState.update { it.copy(activeRepairSession = session) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(snackbarMessage = "Could not prepare repair: ${e.localizedMessage ?: "Unknown error"}")
                }
            }
        }
    }

    fun dismissRepairSession() {
        _uiState.update { it.copy(activeRepairSession = null) }
    }

    fun confirmAndExecuteRepair(activityContext: Context) {
        val current = _uiState.value.activeRepairSession ?: return
        _uiState.update {
            it.copy(activeRepairSession = current.copy(isConfirmed = true, isApplying = true))
        }
        viewModelScope.launch {
            try {
                val finished = repairEngine.applyAndVerifyRepair(activityContext, current)
                _uiState.update { state ->
                    state.copy(
                        activeRepairSession = finished,
                        completedRepairs = (listOf(finished) + state.completedRepairs).take(20),
                    )
                }
                refreshDashboardTelemetry()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        activeRepairSession = current.copy(
                            isApplying = false,
                            verificationPassed = false,
                            verificationSummary = "Repair error: ${e.localizedMessage ?: "Unknown failure"}",
                        ),
                    )
                }
            }
        }
    }

    fun rollbackRepair(activityContext: Context, step: RepairSessionStep) {
        viewModelScope.launch {
            val rolled = repairEngine.performRollback(activityContext, step)
            _uiState.update { state ->
                val updatedHistory = state.completedRepairs.map {
                    if (it.backupFilePath == step.backupFilePath && it.finding.id == step.finding.id) rolled else it
                }
                state.copy(
                    activeRepairSession = if (state.activeRepairSession?.backupFilePath == step.backupFilePath) rolled else state.activeRepairSession,
                    completedRepairs = updatedHistory,
                    snackbarMessage = "Rollback executed from backup snapshot.",
                )
            }
        }
    }

    fun refreshRomConfiguration() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRomConfig = true) }
            try {
                val files = romConfigManager.inspectConfigFiles()
                val props = romConfigManager.inspectRomProperties()
                val backups = romConfigManager.listBackups()
                _uiState.update {
                    it.copy(
                        romConfigFiles = files,
                        romProperties = props,
                        romBackups = backups,
                        isLoadingRomConfig = false,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingRomConfig = false,
                        snackbarMessage = "ROM config inspection failed: ${e.localizedMessage}",
                    )
                }
            }
        }
    }

    fun createRomConfigBackup() {
        viewModelScope.launch {
            val romLabel = _uiState.value.telemetry.customRomName
            val props = _uiState.value.romProperties
            romConfigManager.createBackup(romLabel, props)
                .onSuccess { snapshot ->
                    val updatedList = romConfigManager.listBackups()
                    _uiState.update {
                        it.copy(
                            romBackups = updatedList,
                            snackbarMessage = "Saved backup (${snapshot.propertyCount} properties) locally.",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(snackbarMessage = "Backup failed: ${err.localizedMessage ?: "Unknown error"}")
                    }
                }
        }
    }

    fun deleteRomBackup(backupId: String) {
        viewModelScope.launch {
            romConfigManager.deleteBackup(backupId)
            val updatedList = romConfigManager.listBackups()
            _uiState.update {
                it.copy(
                    romBackups = updatedList,
                    snackbarMessage = "Backup snapshot removed.",
                )
            }
        }
    }

    fun updateAdbBridgeUrl(url: String) {
        _uiState.update { it.copy(adbBridgeUrl = url) }
    }

    fun testAdbBridgeConnection() {
        val url = _uiState.value.adbBridgeUrl
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingAdbBridge = true) }
            accessEngine.testBridgeConnection(url)
                .onSuccess { msg ->
                    _uiState.update {
                        it.copy(
                            isTestingAdbBridge = false,
                            adbBridgeConnected = true,
                            adbBridgeStatusMessage = msg,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isTestingAdbBridge = false,
                            adbBridgeConnected = false,
                            adbBridgeStatusMessage = err.localizedMessage ?: "Bridge unreachable.",
                        )
                    }
                }
        }
    }

    fun runAuthorizedAdbCommand(command: String) {
        val url = _uiState.value.adbBridgeUrl
        viewModelScope.launch {
            val result = accessEngine.executeAuthorizedCommand(
                endpointUrl = url,
                command = command,
                userApproved = true,
            )
            _uiState.update { state ->
                state.copy(
                    adbBridgeConnected = if (result.succeeded) true else state.adbBridgeConnected,
                    adbCommandHistory = (listOf(result) + state.adbCommandHistory).take(12),
                )
            }
        }
    }

    fun refreshPrivilegeStatuses() {
        viewModelScope.launch {
            val shizuku = accessEngine.inspectShizukuAvailability()
            val root = accessEngine.inspectRootBinaries()
            _uiState.update {
                it.copy(
                    shizukuStatus = shizuku,
                    rootStatus = root,
                )
            }
        }
    }

    fun verifyRootWithConfirmation() {
        viewModelScope.launch {
            val verified = accessEngine.verifyRootAuthorization(userConfirmed = true)
            _uiState.update {
                it.copy(
                    rootStatus = verified,
                    snackbarMessage = verified.detail,
                )
            }
        }
    }

    fun runQuickDnsBenchmark() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBenchmarkingDns = true) }
            try {
                val netSnap = networkScanner.runCompleteScan(
                    activeGame = GameProfile.GENERAL,
                    onProgress = {},
                )
                _uiState.update {
                    it.copy(
                        dnsBenchmarks = netSnap.dnsBenchmarks,
                        isBenchmarkingDns = false,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBenchmarkingDns = false,
                        snackbarMessage = "DNS benchmark failed: ${e.localizedMessage ?: "Offline"}",
                    )
                }
            }
        }
    }

    fun updateCustomFeedUrl(url: String) {
        _uiState.update { it.copy(customUpdateFeedUrl = url) }
    }

    fun checkForAppUpdates() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(updateState = it.updateState.copy(status = UpdateStatus.CHECKING))
            }
            val result = updateManager.checkForUpdates(_uiState.value.customUpdateFeedUrl)
            _uiState.update { it.copy(updateState = result) }
        }
    }

    /**
     * Strictly gated behind Google Sign-In. Called ONLY when an authenticated user exists.
     */
    fun attachCloudHistoryObserver(userId: String, displayName: String) {
        cloudObserveJob?.cancel()
        viewModelScope.launch {
            cloudRepository.ensureUserProfile(userId, displayName, GameProfile.GENERAL)
                .onFailure { Log.w(TAG, "Profile sync warning: ${it.localizedMessage}") }
        }
        cloudObserveJob = viewModelScope.launch {
            _uiState.update { it.copy(cloudHistoryState = CloudHistoryUiState.Loading) }
            cloudRepository.observeReports(userId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    _uiState.update {
                        it.copy(
                            cloudHistoryState = CloudHistoryUiState.Error(
                                firestoreError?.localizedMessage
                                    ?: error.localizedMessage
                                    ?: "Unable to load cloud backups.",
                            ),
                        )
                    }
                }
                .collect { reports: List<CloudScanReport> ->
                    _uiState.update {
                        it.copy(cloudHistoryState = CloudHistoryUiState.Success(reports))
                    }
                }
        }
    }

    fun detachCloudHistoryObserver() {
        cloudObserveJob?.cancel()
        cloudObserveJob = null
        _uiState.update { it.copy(cloudHistoryState = CloudHistoryUiState.Success(emptyList())) }
    }

    /**
     * Explicit user-consented upload of the latest scan summary to Firebase Firestore.
     * Never called automatically without the user tapping "Save to Cloud".
     */
    fun saveLatestScanToCloudWithConsent() {
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Firebase is not configured in this build.") }
            return
        }
        val user = Firebase.auth.currentUser
        if (user == null) {
            _uiState.update { it.copy(snackbarMessage = "Sign in with Google first to save a cloud backup.") }
            return
        }
        val scan = _uiState.value.latestScanResult
        val netSnap = scan?.networkSnapshot
        if (scan == null || netSnap == null) {
            _uiState.update { it.copy(snackbarMessage = "Run a Deep System Scan first before saving to cloud.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingCloudBackup = true) }
            val summaryText = "${scan.deviceSnapshot.customRomName} • Health ${scan.healthScore}% • " +
                "${scan.criticalCount} critical, ${scan.warningCount} warning, ${scan.healthyCount} healthy"
            cloudRepository.saveScanSnapshot(
                userId = user.uid,
                snapshot = netSnap.copy(healthScore = scan.healthScore),
                issues = emptyList(),
                aiBrief = summaryText,
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        isUploadingCloudBackup = false,
                        snackbarMessage = "Diagnostic summary saved privately to your Firebase account.",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isUploadingCloudBackup = false,
                        snackbarMessage = "Cloud save failed: ${err.localizedMessage ?: "Check connection"}",
                    )
                }
            }
        }
    }

    fun deleteCloudReport(reportId: String) {
        if (FirebaseApp.getApps(appContext).isEmpty()) return
        val uid = Firebase.auth.currentUser?.uid ?: return
        viewModelScope.launch {
            cloudRepository.deleteReport(uid, reportId)
                .onFailure { err ->
                    _uiState.update {
                        it.copy(snackbarMessage = "Delete failed: ${err.localizedMessage ?: "Unknown error"}")
                    }
                }
        }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun startLiveLatencyMonitor() {
        latencyJob?.cancel()
        latencyJob = viewModelScope.launch {
            while (isActive) {
                if (!_uiState.value.isScanning) {
                    val rtt = networkScanner.measureQuickPingMs("1.1.1.1", 443)
                    if (rtt != null) {
                        _uiState.update { state ->
                            val updated = (state.liveLatencyHistoryMs + rtt).takeLast(20)
                            state.copy(
                                liveLatencyHistoryMs = updated,
                                telemetry = state.telemetry.copy(livePingMs = rtt),
                            )
                        }
                    }
                }
                delay(5000L)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        networkMonitor.stopMonitoring()
    }
}
