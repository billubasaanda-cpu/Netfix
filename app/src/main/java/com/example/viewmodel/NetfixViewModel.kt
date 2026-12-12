package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.NetfixAiAdvisor
import com.example.data.NetfixDatabase
import com.example.data.ScanHistoryRepository
import com.example.data.ScanReportEntity
import com.example.model.AiBriefState
import com.example.model.DetectedIssue
import com.example.model.GameProfile
import com.example.model.LiveNetworkStatus
import com.example.model.NetworkScanSnapshot
import com.example.model.RepairOutcome
import com.example.model.RepairReport
import com.example.model.RepairStepState
import com.example.model.ScanProgress
import com.example.model.SettingsConfirmationRequest
import com.example.network.IssueAnalyzer
import com.example.network.NetworkMonitor
import com.example.network.NetworkScanner
import com.example.network.RepairEngine
import com.example.network.SystemSettingsNavigator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "NetfixViewModel"

data class NetfixUiState(
    val activeGame: GameProfile = GameProfile.BGMI,
    val liveStatus: LiveNetworkStatus = LiveNetworkStatus(),
    val hasPhoneStatePermission: Boolean = false,
    val hasUsageStatsPermission: Boolean = false,
    val isScanning: Boolean = false,
    val scanProgress: ScanProgress? = null,
    val currentSnapshot: NetworkScanSnapshot? = null,
    val detectedIssues: List<DetectedIssue> = emptyList(),
    val aiBriefState: AiBriefState = AiBriefState.Idle,
    val isRepairing: Boolean = false,
    val isPostRepairScanning: Boolean = false,
    val repairSteps: List<RepairStepState> = emptyList(),
    val currentRepairIndex: Int = 0,
    val repairProgressFraction: Float = 0f,
    val activeRepairMessage: String = "",
    val pendingSettingsRequest: SettingsConfirmationRequest? = null,
    val awaitingReturnFromSettings: Boolean = false,
    val latestReport: RepairReport? = null,
    val snackbarMessage: String? = null,
)

class NetfixViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val networkMonitor = NetworkMonitor(appContext)
    private val scanner = NetworkScanner(appContext, networkMonitor)
    private val repairEngine = RepairEngine(appContext, scanner)
    private val aiAdvisor = NetfixAiAdvisor()
    private val historyRepository = ScanHistoryRepository(
        NetfixDatabase.getInstance(appContext).scanReportDao(),
    )

    private val _uiState = MutableStateFlow(NetfixUiState())
    val uiState: StateFlow<NetfixUiState> = _uiState.asStateFlow()

    val historyReports: StateFlow<List<ScanReportEntity>> = historyRepository.recentReports
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    private var scanJob: Job? = null
    private var aiJob: Job? = null
    private var repairJob: Job? = null
    private var heartbeatJob: Job? = null
    private var pendingUserDecision: CompletableDeferred<Boolean>? = null

    init {
        networkMonitor.startMonitoring()
        refreshPermissions()

        viewModelScope.launch {
            networkMonitor.liveStatus.collect { live ->
                _uiState.update { it.copy(liveStatus = live) }
            }
        }
        startLiveHeartbeatLoop()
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

    fun selectGame(profile: GameProfile) {
        if (_uiState.value.activeGame == profile) return
        _uiState.update { it.copy(activeGame = profile) }
        viewModelScope.launch {
            if (!_uiState.value.isScanning && !_uiState.value.isRepairing) {
                networkMonitor.sampleLiveHeartbeatPing(profile)
            }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun startFullScan() {
        scanJob?.cancel()
        aiJob?.cancel()

        val selectedGame = _uiState.value.activeGame
        _uiState.update {
            it.copy(
                isScanning = true,
                scanProgress = null,
                currentSnapshot = null,
                detectedIssues = emptyList(),
                aiBriefState = AiBriefState.Idle,
            )
        }

        scanJob = viewModelScope.launch {
            try {
                val snapshot = scanner.runCompleteScan(
                    activeGame = selectedGame,
                    onProgress = { progress ->
                        _uiState.update { it.copy(scanProgress = progress) }
                    },
                )
                val issues = IssueAnalyzer.analyze(snapshot)

                _uiState.update {
                    it.copy(
                        isScanning = false,
                        currentSnapshot = snapshot,
                        detectedIssues = issues,
                        aiBriefState = if (snapshot.isInternetValidated) {
                            AiBriefState.Loading
                        } else {
                            AiBriefState.Offline
                        },
                    )
                }

                // Persist initial scan snapshot offline in Room
                launch {
                    try {
                        historyRepository.saveScanSnapshot(snapshot, issues, null)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to persist scan snapshot", e)
                    }
                }

                // Launch optional Gemini AI summary if internet is validated
                if (snapshot.isInternetValidated) {
                    requestAiDiagnosticBrief(snapshot, issues)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Network scan failed", e)
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        snackbarMessage = "Scan interrupted: ${e.localizedMessage ?: "Unknown error"}",
                    )
                }
            }
        }
    }

    fun retryAiBrief() {
        val snapshot = _uiState.value.currentSnapshot ?: return
        val issues = _uiState.value.detectedIssues
        if (!snapshot.isInternetValidated) {
            _uiState.update { it.copy(aiBriefState = AiBriefState.Offline) }
            return
        }
        requestAiDiagnosticBrief(snapshot, issues)
    }

    private fun requestAiDiagnosticBrief(
        snapshot: NetworkScanSnapshot,
        issues: List<DetectedIssue>,
    ) {
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update { it.copy(aiBriefState = AiBriefState.Loading) }
            try {
                val finalText = aiAdvisor.streamDiagnosticBrief(
                    snapshot = snapshot,
                    issues = issues,
                    onStreamingText = { partial ->
                        _uiState.update { it.copy(aiBriefState = AiBriefState.Streaming(partial)) }
                    },
                )
                if (finalText.isNotBlank()) {
                    _uiState.update { it.copy(aiBriefState = AiBriefState.Success(finalText)) }
                } else {
                    _uiState.update {
                        it.copy(aiBriefState = AiBriefState.Error("Gemini returned an empty diagnostic brief."))
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI brief timed out", e)
                _uiState.update {
                    it.copy(aiBriefState = AiBriefState.Error("AI brief timed out. Local scan results remain valid."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI brief failed", e)
                _uiState.update {
                    it.copy(
                        aiBriefState = AiBriefState.Error(
                            e.localizedMessage ?: "Unable to reach Gemini AI service.",
                        ),
                    )
                }
            }
        }
    }

    fun startFixAll(onCompleted: () -> Unit) {
        val beforeSnapshot = _uiState.value.currentSnapshot ?: return
        val issues = _uiState.value.detectedIssues
        if (issues.isEmpty()) return

        repairJob?.cancel()
        pendingUserDecision?.cancel()
        pendingUserDecision = null

        val initialSteps = issues.map { issue ->
            RepairStepState(
                issue = issue,
                outcome = RepairOutcome.PENDING,
                statusLog = "Waiting in repair queue...",
            )
        }

        _uiState.update {
            it.copy(
                isRepairing = true,
                isPostRepairScanning = false,
                repairSteps = initialSteps,
                currentRepairIndex = 0,
                repairProgressFraction = 0.05f,
                activeRepairMessage = "Initializing safe Android repair sequence...",
                pendingSettingsRequest = null,
                awaitingReturnFromSettings = false,
            )
        }

        repairJob = viewModelScope.launch {
            try {
                val finalSteps = initialSteps.toMutableList()
                val totalWorkUnits = (issues.size + 1).toFloat()

                for ((index, issue) in issues.withIndex()) {
                    _uiState.update {
                        it.copy(
                            currentRepairIndex = index,
                            activeRepairMessage = "Working on: ${issue.title}",
                            repairProgressFraction = (index / totalWorkUnits).coerceIn(0.05f, 0.85f),
                        )
                    }

                    val stepResult = repairEngine.repairSingleIssue(
                        issue = issue,
                        beforeSnapshot = beforeSnapshot,
                        onStepUpdate = { updated ->
                            finalSteps[index] = updated
                            _uiState.update { state ->
                                state.copy(
                                    repairSteps = finalSteps.toList(),
                                    activeRepairMessage = updated.statusLog,
                                )
                            }
                        },
                        requestUserAction = { request ->
                            val deferred = CompletableDeferred<Boolean>()
                            pendingUserDecision = deferred
                            _uiState.update {
                                it.copy(
                                    pendingSettingsRequest = request,
                                    awaitingReturnFromSettings = false,
                                )
                            }
                            try {
                                deferred.await()
                            } finally {
                                pendingUserDecision = null
                                _uiState.update {
                                    it.copy(
                                        pendingSettingsRequest = null,
                                        awaitingReturnFromSettings = false,
                                    )
                                }
                            }
                        },
                    )
                    finalSteps[index] = stepResult
                    _uiState.update {
                        it.copy(
                            repairSteps = finalSteps.toList(),
                            repairProgressFraction = ((index + 1) / totalWorkUnits).coerceIn(0.1f, 0.86f),
                        )
                    }
                }

                // Step 6 of Repair Engine: Repeat full diagnostics after all repairs
                _uiState.update {
                    it.copy(
                        isPostRepairScanning = true,
                        activeRepairMessage = "Running full post-repair verification scan...",
                        repairProgressFraction = 0.88f,
                    )
                }

                val afterSnapshot = scanner.runCompleteScan(
                    activeGame = beforeSnapshot.activeGame,
                    onProgress = { progress ->
                        _uiState.update {
                            it.copy(
                                activeRepairMessage = "Verifying: ${progress.currentStage.label}...",
                                repairProgressFraction = (0.88f + progress.progressFraction * 0.12f)
                                    .coerceIn(0.88f, 0.99f),
                            )
                        }
                    },
                )

                val fixedCount = finalSteps.count { it.outcome == RepairOutcome.FIXED }
                val partialCount = finalSteps.count { it.outcome == RepairOutcome.PARTIALLY_FIXED }
                val manualCount = finalSteps.count { it.outcome == RepairOutcome.MANUAL_REQUIRED }
                val cannotFixCount = finalSteps.count { it.outcome == RepairOutcome.CANNOT_FIX }

                val aiBriefText = (_uiState.value.aiBriefState as? AiBriefState.Success)?.text
                val report = RepairReport(
                    timestampMs = System.currentTimeMillis(),
                    gameProfile = beforeSnapshot.activeGame,
                    beforeSnapshot = beforeSnapshot,
                    afterSnapshot = afterSnapshot,
                    steps = finalSteps.toList(),
                    totalDetected = finalSteps.size,
                    fixedCount = fixedCount,
                    partialCount = partialCount,
                    manualCount = manualCount,
                    cannotFixCount = cannotFixCount,
                    aiBriefSummary = aiBriefText,
                )

                val savedId = try {
                    historyRepository.saveRepairReport(report)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to save repair report", e)
                    0L
                }

                val postIssues = IssueAnalyzer.analyze(afterSnapshot)
                _uiState.update {
                    it.copy(
                        isRepairing = false,
                        isPostRepairScanning = false,
                        repairProgressFraction = 1f,
                        currentSnapshot = afterSnapshot,
                        detectedIssues = postIssues,
                        latestReport = report.copy(reportId = savedId),
                    )
                }
                onCompleted()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Repair engine failed", e)
                _uiState.update {
                    it.copy(
                        isRepairing = false,
                        isPostRepairScanning = false,
                        snackbarMessage = "Repair interrupted: ${e.localizedMessage ?: "Unknown error"}",
                    )
                }
            }
        }
    }

    fun approveAndOpenSettings(context: Context) {
        val request = _uiState.value.pendingSettingsRequest ?: return
        if (!request.clipboardValue.isNullOrBlank()) {
            SystemSettingsNavigator.copyToClipboard(
                context = context,
                label = request.clipboardLabel ?: "Netfix AI",
                value = request.clipboardValue,
            )
        }
        val opened = SystemSettingsNavigator.openSettings(
            context = context,
            target = request.settingsTarget,
            targetPackageName = request.targetPackageName,
        )
        if (opened) {
            _uiState.update {
                it.copy(
                    awaitingReturnFromSettings = true,
                    snackbarMessage = request.clipboardValue?.let {
                        "Copied '$it' — paste under Private DNS, then return to verify."
                    },
                )
            }
        } else {
            _uiState.update {
                it.copy(snackbarMessage = "Could not open this Settings page on your device.")
            }
            skipPendingSettingsAction()
        }
    }

    fun confirmReturnedFromSettings() {
        pendingUserDecision?.complete(true)
    }

    fun skipPendingSettingsAction() {
        pendingUserDecision?.complete(false)
    }

    fun cancelRepairEngine() {
        pendingUserDecision?.complete(false)
        repairJob?.cancel()
        _uiState.update {
            it.copy(
                isRepairing = false,
                isPostRepairScanning = false,
                pendingSettingsRequest = null,
                awaitingReturnFromSettings = false,
            )
        }
    }

    fun deleteHistoryReport(id: Long) {
        viewModelScope.launch {
            historyRepository.deleteReport(id)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            historyRepository.clearAll()
        }
    }

    private fun startLiveHeartbeatLoop() {
        heartbeatJob?.cancel()
        heartbeatJob = viewModelScope.launch {
            while (isActive) {
                if (!_uiState.value.isScanning && !_uiState.value.isRepairing) {
                    networkMonitor.sampleLiveHeartbeatPing(_uiState.value.activeGame)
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
