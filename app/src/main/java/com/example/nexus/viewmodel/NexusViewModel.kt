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
import com.example.model.NetworkScanSnapshot
import com.example.network.NetworkMonitor
import com.example.network.NetworkScanner
import com.example.nexus.engine.AdvancedAccessEngine
import com.example.nexus.engine.AdvancedNetworkDiagnosticsEngine
import com.example.nexus.engine.DeepSystemScanner
import com.example.nexus.engine.GamingNetworkOptimizer
import com.example.nexus.engine.NetworkAutoRepairEngine
import com.example.nexus.engine.RomConfigManager
import com.example.nexus.engine.SafeSystemRepairEngine
import com.example.nexus.engine.SystemTelemetryCollector
import com.example.nexus.engine.UpdateCenterManager
import com.example.nexus.model.AdbCommandExecutionResult
import com.example.nexus.model.AdvancedNetworkScanReport
import com.example.nexus.model.DeepScanProgress
import com.example.nexus.model.DeepScanResult
import com.example.nexus.model.DeviceTelemetrySnapshot
import com.example.nexus.model.DiagnosticFinding
import com.example.nexus.model.GamingNetworkMetrics
import com.example.nexus.model.GamingOptimizationResult
import com.example.nexus.model.InstalledGameInfo
import com.example.nexus.model.NetworkConfigBackupRecord
import com.example.nexus.model.NetworkRepairCandidate
import com.example.nexus.model.RepairSessionStep
import com.example.nexus.model.RomBackupDiffItem
import com.example.nexus.model.RomBackupSnapshot
import com.example.nexus.model.RomConfigFileInfo
import com.example.nexus.model.RomPropertyEntry
import com.example.nexus.model.RootStatusInfo
import com.example.nexus.model.ScanModuleType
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
private const val PREFS_NAME = "nexus_os_prefs"
private const val KEY_DARK_THEME = "dark_theme"

data class NexusUiState(
    val isDarkTheme: Boolean = true,
    val telemetry: DeviceTelemetrySnapshot = DeviceTelemetrySnapshot(),
    val isRefreshingTelemetry: Boolean = false,
    val hasPhoneStatePermission: Boolean = false,
    val hasUsageStatsPermission: Boolean = false,
    val installedGames: List<InstalledGameInfo> = emptyList(),
    val selectedGamePackage: String? = null,
    val networkLabSnapshot: NetworkScanSnapshot? = null,
    val advancedNetworkReport: AdvancedNetworkScanReport? = null,
    val pendingNetworkRepair: NetworkRepairCandidate? = null,
    val isExecutingNetworkRepair: Boolean = false,
    val networkRepairBackups: List<NetworkConfigBackupRecord> = emptyList(),
    val gamingNetworkMetrics: GamingNetworkMetrics? = null,
    val gamingOptimizationResult: GamingOptimizationResult? = null,
    val isRunningGamingNetworkTest: Boolean = false,
    val dnsBenchmarks: List<DnsBenchmarkResult> = emptyList(),
    val isRunningNetworkLab: Boolean = false,
    val isScanning: Boolean = false,
    val activeModuleScanning: ScanModuleType? = null,
    val scanProgress: DeepScanProgress? = null,
    val latestScanResult: DeepScanResult? = null,
    val activeRepairSession: RepairSessionStep? = null,
    val completedRepairs: List<RepairSessionStep> = emptyList(),
    val romConfigFiles: List<RomConfigFileInfo> = emptyList(),
    val romProperties: List<RomPropertyEntry> = emptyList(),
    val romBackups: List<RomBackupSnapshot> = emptyList(),
    val verifiedBackupId: String? = null,
    val backupDiffItems: List<RomBackupDiffItem> = emptyList(),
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

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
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
    private val advancedNetworkEngine = AdvancedNetworkDiagnosticsEngine(
        context = appContext,
        networkScanner = networkScanner,
        networkMonitor = networkMonitor,
    )
    private val networkAutoRepairEngine = NetworkAutoRepairEngine(
        context = appContext,
        telemetryCollector = telemetryCollector,
        networkScanner = networkScanner,
        accessEngine = accessEngine,
    )
    private val gamingNetworkOptimizer = GamingNetworkOptimizer(
        context = appContext,
        networkScanner = networkScanner,
        networkMonitor = networkMonitor,
    )
    private val repairEngine = SafeSystemRepairEngine(appContext, telemetryCollector, networkScanner)
    private val updateManager = UpdateCenterManager(appContext)

    private val cloudRepository: CloudHistoryRepository by lazy {
        val db = FirebaseFirestore.getInstance(resolveFirestoreDatabaseId(appContext))
        CloudHistoryRepository(db)
    }

    val allowedAdbCommands: List<String> = accessEngine.allowedDiagnosticCommands

    private val _uiState = MutableStateFlow(
        NexusUiState(
            isDarkTheme = prefs.getBoolean(KEY_DARK_THEME, true),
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
        refreshInstalledGames()
        refreshDashboardTelemetry()
        refreshRomConfiguration()
        refreshPrivilegeStatuses()
        refreshNetworkBackups()
        startLiveLatencyMonitor()
    }

    fun refreshNetworkBackups() {
        viewModelScope.launch {
            val backups = networkAutoRepairEngine.listBackups()
            _uiState.update { it.copy(networkRepairBackups = backups) }
        }
    }

    fun toggleTheme() {
        val next = !_uiState.value.isDarkTheme
        prefs.edit().putBoolean(KEY_DARK_THEME, next).apply()
        _uiState.update { it.copy(isDarkTheme = next) }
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

    fun refreshInstalledGames() {
        val games = deepScanner.detectInstalledGames()
        _uiState.update { state ->
            val keepSelection = state.selectedGamePackage?.takeIf { pkg ->
                games.any { it.packageName == pkg }
            }
            state.copy(
                installedGames = games,
                selectedGamePackage = keepSelection,
            )
        }
    }

    fun selectInstalledGame(packageName: String?) {
        _uiState.update { it.copy(selectedGamePackage = packageName) }
    }

    fun refreshDashboardTelemetry() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingTelemetry = true) }
            try {
                val snap = telemetryCollector.collectTelemetry()
                val existingPing = _uiState.value.telemetry.livePingMs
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
                activeModuleScanning = null,
                scanProgress = null,
            )
        }
        scanJob = viewModelScope.launch {
            try {
                val result = deepScanner.runFullDeepScan(
                    selectedGamePackage = _uiState.value.selectedGamePackage,
                    onProgress = { progress ->
                        _uiState.update { it.copy(scanProgress = progress) }
                    },
                )
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        activeModuleScanning = null,
                        latestScanResult = result,
                        telemetry = result.deviceSnapshot,
                        installedGames = result.installedGames,
                        networkLabSnapshot = result.networkSnapshot ?: it.networkLabSnapshot,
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
                        activeModuleScanning = null,
                        snackbarMessage = "Scan interrupted: ${e.localizedMessage ?: "Unknown error"}",
                    )
                }
            }
        }
    }

    fun runSingleModuleScan(module: ScanModuleType) {
        scanJob?.cancel()
        _uiState.update {
            it.copy(
                isScanning = true,
                activeModuleScanning = module,
                scanProgress = null,
            )
        }
        scanJob = viewModelScope.launch {
            try {
                val result = deepScanner.runModuleScan(
                    module = module,
                    selectedGamePackage = _uiState.value.selectedGamePackage,
                    previousResult = _uiState.value.latestScanResult,
                    onProgress = { progress ->
                        _uiState.update { it.copy(scanProgress = progress) }
                    },
                )
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        activeModuleScanning = null,
                        latestScanResult = result,
                        telemetry = result.deviceSnapshot,
                        installedGames = result.installedGames,
                        networkLabSnapshot = result.networkSnapshot ?: it.networkLabSnapshot,
                        dnsBenchmarks = result.networkSnapshot?.dnsBenchmarks ?: it.dnsBenchmarks,
                        snackbarMessage = "${module.label} module scan finished.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Module scan failed", e)
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        activeModuleScanning = null,
                        snackbarMessage = "${module.label} scan interrupted: ${e.localizedMessage ?: "Unknown error"}",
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
                            snackbarMessage = "Backup saved (${snapshot.propertyCount} properties).",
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

    fun verifyBackupAgainstLive(backup: RomBackupSnapshot) {
        val diff = RomConfigManager.compareBackupAgainstLive(backup, _uiState.value.romProperties)
        val changedCount = diff.count { it.changed }
        _uiState.update {
            it.copy(
                verifiedBackupId = backup.id,
                backupDiffItems = diff,
                snackbarMessage = if (changedCount == 0) {
                    "Verified: 0 property changes since backup."
                } else {
                    "Verified: $changedCount property difference(s) vs live device state."
                },
            )
        }
    }

    fun deleteRomBackup(backupId: String) {
        viewModelScope.launch {
            romConfigManager.deleteBackup(backupId)
            val updatedList = romConfigManager.listBackups()
            _uiState.update { state ->
                state.copy(
                    romBackups = updatedList,
                    verifiedBackupId = if (state.verifiedBackupId == backupId) null else state.verifiedBackupId,
                    backupDiffItems = if (state.verifiedBackupId == backupId) emptyList() else state.backupDiffItems,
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

    fun runNetworkLabDiagnostics() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningNetworkLab = true) }
            try {
                val report = advancedNetworkEngine.runAdvancedNetworkScan()
                val backups = networkAutoRepairEngine.listBackups()
                _uiState.update {
                    it.copy(
                        advancedNetworkReport = report,
                        networkLabSnapshot = report.baseSnapshot,
                        dnsBenchmarks = report.baseSnapshot.dnsBenchmarks,
                        networkRepairBackups = backups,
                        telemetry = it.telemetry.copy(
                            livePingMs = report.baseSnapshot.coreLatencyStats.avgPingMs ?: it.telemetry.livePingMs,
                        ),
                        isRunningNetworkLab = false,
                        snackbarMessage = if (report.repairCandidates.isEmpty()) {
                            "Advanced network scan complete: no network issues detected."
                        } else {
                            "Advanced network scan found ${report.repairCandidates.size} actionable issue(s)."
                        },
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRunningNetworkLab = false,
                        snackbarMessage = "Network scan failed: ${e.localizedMessage ?: "Offline"}",
                    )
                }
            }
        }
    }

    fun requestNetworkRepairConfirmation(candidate: NetworkRepairCandidate) {
        _uiState.update { it.copy(pendingNetworkRepair = candidate) }
    }

    fun dismissNetworkRepairConfirmation() {
        _uiState.update { it.copy(pendingNetworkRepair = null) }
    }

    fun confirmAndExecuteNetworkRepair(activityContext: Context) {
        val candidate = _uiState.value.pendingNetworkRepair ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isExecutingNetworkRepair = true) }
            try {
                val state = _uiState.value
                val record = networkAutoRepairEngine.executeConfirmedRepair(
                    activityContext = activityContext,
                    candidate = candidate,
                    adbBridgeUrl = state.adbBridgeUrl,
                    adbBridgeConnected = state.adbBridgeConnected,
                )
                val updatedBackups = networkAutoRepairEngine.listBackups()
                _uiState.update {
                    it.copy(
                        pendingNetworkRepair = null,
                        isExecutingNetworkRepair = false,
                        networkRepairBackups = updatedBackups,
                        snackbarMessage = record.verificationSummary,
                    )
                }
                refreshDashboardTelemetry()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        pendingNetworkRepair = null,
                        isExecutingNetworkRepair = false,
                        snackbarMessage = "Network repair failed: ${e.localizedMessage ?: "Unknown error"}",
                    )
                }
            }
        }
    }

    fun rollbackNetworkRepair(activityContext: Context, record: NetworkConfigBackupRecord) {
        viewModelScope.launch {
            val state = _uiState.value
            val updated = networkAutoRepairEngine.rollbackBackup(
                activityContext = activityContext,
                record = record,
                adbBridgeUrl = state.adbBridgeUrl,
                adbBridgeConnected = state.adbBridgeConnected,
            )
            val backups = networkAutoRepairEngine.listBackups()
            _uiState.update {
                it.copy(
                    networkRepairBackups = backups,
                    snackbarMessage = updated.verificationSummary,
                )
            }
        }
    }

    fun runGamingNetworkDiagnostics() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningGamingNetworkTest = true) }
            try {
                val metrics = gamingNetworkOptimizer.measureGamingNetworkMetrics()
                _uiState.update {
                    it.copy(
                        gamingNetworkMetrics = metrics,
                        isRunningGamingNetworkTest = false,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRunningGamingNetworkTest = false,
                        snackbarMessage = "Gaming network test failed: ${e.localizedMessage ?: "Offline"}",
                    )
                }
            }
        }
    }

    fun runGamingNetworkOptimizeAndVerify() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningGamingNetworkTest = true) }
            try {
                val result = gamingNetworkOptimizer.runOptimizeAndVerify()
                _uiState.update {
                    it.copy(
                        gamingNetworkMetrics = result.after,
                        gamingOptimizationResult = result,
                        isRunningGamingNetworkTest = false,
                        snackbarMessage = result.honestVerdict,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRunningGamingNetworkTest = false,
                        snackbarMessage = "Gaming optimization failed: ${e.localizedMessage ?: "Offline"}",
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
            _uiState.update { it.copy(snackbarMessage = "Run a full system scan first before saving to cloud.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingCloudBackup = true) }
            val summaryText = "${scan.deviceSnapshot.customRomName} · Health ${scan.healthScore}% · " +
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
                        snackbarMessage = "Diagnostic summary saved privately to your account.",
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
                if (!_uiState.value.isScanning && !_uiState.value.isRunningNetworkLab) {
                    val rtt = networkScanner.measureQuickPingMs("1.1.1.1", 443)
                    if (rtt != null) {
                        _uiState.update { state ->
                            state.copy(
                                telemetry = state.telemetry.copy(livePingMs = rtt),
                            )
                        }
                    }
                }
                delay(6000L)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        networkMonitor.stopMonitoring()
    }
}
