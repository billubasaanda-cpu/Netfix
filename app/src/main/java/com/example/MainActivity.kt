package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.credentials.CredentialManager
import com.example.ai.configureAppCheck
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOutUser
import com.example.nexus.ui.DashboardScreen
import com.example.nexus.ui.DeepScannerScreen
import com.example.nexus.ui.RepairCenterScreen
import com.example.nexus.ui.RomConfigScreen
import com.example.nexus.ui.ToolsHubScreen
import com.example.nexus.viewmodel.NexusViewModel
import com.example.ui.theme.LocalNexusColors
import com.example.ui.theme.NexusTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private enum class NexusDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    OVERVIEW("overview", "Overview", Icons.Outlined.Dashboard),
    SCANNER("scanner", "Scanner", Icons.Outlined.Radar),
    REPAIR("repair", "Repair", Icons.Outlined.Build),
    CONFIG("config", "Config", Icons.Outlined.DeveloperBoard),
    TOOLS("tools", "Lab", Icons.Outlined.Tune),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Initialize Firebase App Check before any Firebase SDK calls.
        configureAppCheck(this, intent)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NexusAppRoot()
        }
    }
}

@Composable
private fun NexusAppRoot() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val viewModel: NexusViewModel = viewModel(
        factory = remember(appContext) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    NexusViewModel(appContext) as T
            }
        },
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentDestination by remember { mutableStateOf(NexusDestination.OVERVIEW) }

    // Safe Firebase availability check so CI builds without google-services.json never crash
    val isFirebaseAvailable = remember(appContext) {
        FirebaseApp.getApps(appContext).isNotEmpty()
    }
    var signedInUserName by remember {
        mutableStateOf(
            if (isFirebaseAvailable) {
                Firebase.auth.currentUser?.displayName ?: Firebase.auth.currentUser?.email
            } else {
                null
            },
        )
    }

    if (isFirebaseAvailable) {
        DisposableEffect(Unit) {
            val auth = Firebase.auth
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                val user = firebaseAuth.currentUser
                if (user != null) {
                    val name = user.displayName?.takeIf { it.isNotBlank() } ?: user.email ?: "Signed-in user"
                    signedInUserName = name
                    viewModel.attachCloudHistoryObserver(user.uid, name)
                } else {
                    signedInUserName = null
                    viewModel.detachCloudHistoryObserver()
                }
            }
            auth.addAuthStateListener(listener)
            onDispose {
                auth.removeAuthStateListener(listener)
            }
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    BackHandler(enabled = currentDestination != NexusDestination.OVERVIEW) {
        currentDestination = NexusDestination.OVERVIEW
    }

    NexusTheme(darkTheme = uiState.isDarkTheme) {
        val semantic = LocalNexusColors.current

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 680.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail) {
                        androidx.compose.foundation.layout.Column {
                            HorizontalDivider(thickness = 1.dp, color = semantic.hairline)
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp,
                            ) {
                                NexusDestination.entries.forEach { dest ->
                                    NavigationBarItem(
                                        selected = currentDestination == dest,
                                        onClick = { currentDestination = dest },
                                        modifier = Modifier.testTag("nav_${dest.route}"),
                                        icon = {
                                            Icon(
                                                imageVector = dest.icon,
                                                contentDescription = dest.label,
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = dest.label,
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onBackground,
                                            selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            NexusDestination.entries.forEach { dest ->
                                NavigationRailItem(
                                    selected = currentDestination == dest,
                                    onClick = { currentDestination = dest },
                                    modifier = Modifier.testTag("rail_${dest.route}"),
                                    icon = {
                                        Icon(
                                            imageVector = dest.icon,
                                            contentDescription = dest.label,
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onBackground,
                                        selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                                    ),
                                )
                            }
                        }
                        VerticalDivider(
                            modifier = Modifier.fillMaxHeight(),
                            thickness = 1.dp,
                            color = semantic.hairline,
                        )
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        when (currentDestination) {
                            NexusDestination.OVERVIEW -> DashboardScreen(
                                uiState = uiState,
                                onToggleTheme = { viewModel.toggleTheme() },
                                onRefreshTelemetry = { viewModel.refreshDashboardTelemetry() },
                                onStartFullScan = { viewModel.startDeepSystemScan() },
                                onOpenScanner = { currentDestination = NexusDestination.SCANNER },
                                onOpenRepairCenter = { currentDestination = NexusDestination.REPAIR },
                                onOpenRomConfig = { currentDestination = NexusDestination.CONFIG },
                            )

                            NexusDestination.SCANNER -> DeepScannerScreen(
                                uiState = uiState,
                                onStartFullScan = { viewModel.startDeepSystemScan() },
                                onRunModuleScan = { module -> viewModel.runSingleModuleScan(module) },
                                onSelectInstalledGame = { pkg -> viewModel.selectInstalledGame(pkg) },
                                onRefreshInstalledGames = { viewModel.refreshInstalledGames() },
                                onRepairFinding = { finding ->
                                    viewModel.prepareSafeRepair(finding)
                                    currentDestination = NexusDestination.REPAIR
                                },
                            )

                            NexusDestination.REPAIR -> RepairCenterScreen(
                                uiState = uiState,
                                onRunScanFirst = {
                                    viewModel.startDeepSystemScan()
                                    currentDestination = NexusDestination.SCANNER
                                },
                                onPrepareRepair = { finding -> viewModel.prepareSafeRepair(finding) },
                                onConfirmAndExecute = { viewModel.confirmAndExecuteRepair(context) },
                                onDismissSession = { viewModel.dismissRepairSession() },
                                onRollbackRepair = { step -> viewModel.rollbackRepair(context, step) },
                            )

                            NexusDestination.CONFIG -> RomConfigScreen(
                                uiState = uiState,
                                onRefreshConfig = { viewModel.refreshRomConfiguration() },
                                onCreateBackup = { viewModel.createRomConfigBackup() },
                                onVerifyBackup = { backup -> viewModel.verifyBackupAgainstLive(backup) },
                                onDeleteBackup = { id -> viewModel.deleteRomBackup(id) },
                            )

                            NexusDestination.TOOLS -> ToolsHubScreen(
                                uiState = uiState,
                                allowedAdbCommands = viewModel.allowedAdbCommands,
                                signedInUserName = signedInUserName,
                                isFirebaseAvailable = isFirebaseAvailable,
                                onRunNetworkLab = { viewModel.runNetworkLabDiagnostics() },
                                onRefreshPermissions = { viewModel.refreshPermissions() },
                                onRequestNetworkRepair = { viewModel.requestNetworkRepairConfirmation(it) },
                                onConfirmNetworkRepair = { viewModel.confirmAndExecuteNetworkRepair(context) },
                                onDismissNetworkRepair = { viewModel.dismissNetworkRepairConfirmation() },
                                onRollbackNetworkRepair = { viewModel.rollbackNetworkRepair(context, it) },
                                onRunGamingNetworkTest = { viewModel.runGamingNetworkDiagnostics() },
                                onRunGamingOptimizeAndVerify = { viewModel.runGamingNetworkOptimizeAndVerify() },
                                onUpdateAdbUrl = { viewModel.updateAdbBridgeUrl(it) },
                                onTestAdbBridge = { viewModel.testAdbBridgeConnection() },
                                onRunAdbCommand = { viewModel.runAuthorizedAdbCommand(it) },
                                onRefreshPrivileges = { viewModel.refreshPrivilegeStatuses() },
                                onVerifyRoot = { viewModel.verifyRootWithConfirmation() },
                                onUpdateCustomFeedUrl = { viewModel.updateCustomFeedUrl(it) },
                                onCheckUpdates = { viewModel.checkForAppUpdates() },
                                onGoogleSignInClick = {
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onAuthSuccess = {
                                            viewModel.showMessage("Signed in with Google for optional cloud backup.")
                                        },
                                        onAuthError = { msg ->
                                            viewModel.showMessage(msg)
                                        },
                                        scope = coroutineScope,
                                    )
                                },
                                onSignOutClick = {
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = coroutineScope,
                                        onSignOutComplete = {
                                            viewModel.showMessage("Signed out of cloud sync.")
                                        },
                                    )
                                },
                                onSaveScanToCloud = { viewModel.saveLatestScanToCloudWithConsent() },
                                onDeleteCloudReport = { id -> viewModel.deleteCloudReport(id) },
                            )
                        }
                    }
                }
            }
        }
    }
}
