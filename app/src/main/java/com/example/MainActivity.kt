package com.example

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.model.SystemSettingsTarget
import com.example.network.SystemSettingsNavigator
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PermissionsAndCompatibilitySheet
import com.example.ui.screens.RepairEngineScreen
import com.example.ui.screens.RepairReportScreen
import com.example.ui.screens.ScanAndResultsScreen
import com.example.ui.theme.NetfixTheme
import com.example.viewmodel.NetfixViewModel

private const val ROUTE_HOME = "home"
private const val ROUTE_SCAN_RESULTS = "scan_results"
private const val ROUTE_REPAIR_ENGINE = "repair_engine"
private const val ROUTE_REPAIR_REPORT = "repair_report"
private const val ROUTE_HISTORY = "history"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)

        // STEP 2: Edge-to-Edge AMOLED display
        enableEdgeToEdge()

        setContent {
            NetfixTheme {
                NetfixAppRoot()
            }
        }
    }
}

@Composable
private fun NetfixAppRoot(
    viewModel: NetfixViewModel = viewModel(),
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val historyReports by viewModel.historyReports.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showPermissionsSheet by remember { mutableStateOf(false) }

    val phoneStateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissions()
    }

    // Refresh permissions & live transport state whenever returning from Android System Settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = ROUTE_HOME,
        ) {
            composable(ROUTE_HOME) {
                HomeScreen(
                    uiState = uiState,
                    historyCount = historyReports.size,
                    onSelectGame = viewModel::selectGame,
                    onScanNow = {
                        viewModel.startFullScan()
                        navController.navigate(ROUTE_SCAN_RESULTS) {
                            launchSingleTop = true
                        }
                    },
                    onOpenHistory = {
                        navController.navigate(ROUTE_HISTORY) {
                            launchSingleTop = true
                        }
                    },
                    onOpenPermissions = { showPermissionsSheet = true },
                )
            }

            composable(ROUTE_SCAN_RESULTS) {
                ScanAndResultsScreen(
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    onRescan = { viewModel.startFullScan() },
                    onFixAll = {
                        navController.navigate(ROUTE_REPAIR_ENGINE) {
                            launchSingleTop = true
                        }
                        viewModel.startFixAll(
                            onCompleted = {
                                navController.navigate(ROUTE_REPAIR_REPORT) {
                                    popUpTo(ROUTE_SCAN_RESULTS) { inclusive = true }
                                    launchSingleTop = true
                                }
                            },
                        )
                    },
                    onRetryAiBrief = { viewModel.retryAiBrief() },
                )
            }

            composable(ROUTE_REPAIR_ENGINE) {
                RepairEngineScreen(
                    uiState = uiState,
                    onApproveOpenSettings = { viewModel.approveAndOpenSettings(context) },
                    onConfirmReturnedFromSettings = { viewModel.confirmReturnedFromSettings() },
                    onSkipSettings = { viewModel.skipPendingSettingsAction() },
                    onCancelAndExit = {
                        viewModel.cancelRepairEngine()
                        navController.popBackStack()
                    },
                )
            }

            composable(ROUTE_REPAIR_REPORT) {
                RepairReportScreen(
                    report = uiState.latestReport,
                    onTestAgain = {
                        viewModel.startFullScan()
                        navController.navigate(ROUTE_SCAN_RESULTS) {
                            popUpTo(ROUTE_HOME) { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                    onReturnHome = {
                        navController.popBackStack(ROUTE_HOME, inclusive = false)
                    },
                )
            }

            composable(ROUTE_HISTORY) {
                HistoryScreen(
                    reports = historyReports,
                    onBack = { navController.popBackStack() },
                    onDeleteReport = viewModel::deleteHistoryReport,
                    onClearAll = viewModel::clearAllHistory,
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 84.dp),
        )
    }

    if (showPermissionsSheet) {
        PermissionsAndCompatibilitySheet(
            hasPhoneStatePermission = uiState.hasPhoneStatePermission,
            hasUsageStatsPermission = uiState.hasUsageStatsPermission,
            onRequestPhoneState = {
                phoneStateLauncher.launch(Manifest.permission.READ_PHONE_STATE)
            },
            onOpenUsageAccessSettings = {
                SystemSettingsNavigator.openSettings(context, SystemSettingsTarget.USAGE_ACCESS)
            },
            onDismiss = { showPermissionsSheet = false },
        )
    }
}
