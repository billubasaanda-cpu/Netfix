package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.configureAppCheck
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOutUser
import com.example.network.SystemSettingsNavigator
import com.example.nexus.ui.DashboardScreen
import com.example.nexus.ui.DeepScannerScreen
import com.example.nexus.ui.RepairCenterScreen
import com.example.nexus.ui.RomConfigScreen
import com.example.nexus.ui.SafeRepairWorkflowSheet
import com.example.nexus.ui.ToolsHubScreen
import com.example.nexus.viewmodel.NexusViewModel
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.NexusTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private enum class NexusDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String,
) {
    DASHBOARD("dashboard", R.string.nav_dashboard, Icons.Filled.Dashboard, "nav_dashboard"),
    SCANNER("scanner", R.string.nav_scanner, Icons.Filled.Radar, "nav_scanner"),
    REPAIR("repair", R.string.nav_repair, Icons.Filled.Build, "nav_repair"),
    ROM_CONFIG("rom_config", R.string.nav_rom_config, Icons.Filled.Tune, "nav_rom_config"),
    TOOLS("tools", R.string.nav_tools, Icons.Filled.Security, "nav_tools"),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)

        // STEP 2: Full AMOLED Edge-to-Edge layout
        enableEdgeToEdge()

        setContent {
            NexusTheme {
                NexusOsAppRoot()
            }
        }
    }
}

@Composable
private fun NexusOsAppRoot() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: NexusViewModel = viewModel(
        factory = viewModelFactory {
            initializer { NexusViewModel(appContext = appContext) }
        },
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(NexusDestination.DASHBOARD) }
    val isFirebaseInitialized = remember { FirebaseApp.getApps(appContext).isNotEmpty() }
    var currentUser by remember {
        mutableStateOf(if (isFirebaseInitialized) Firebase.auth.currentUser else null)
    }

    // Reactive Firebase Auth listener — Firestore reads/writes ONLY attach while authenticated
    DisposableEffect(isFirebaseInitialized) {
        if (!isFirebaseInitialized) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
            }
            Firebase.auth.addAuthStateListener(listener)
            onDispose { Firebase.auth.removeAuthStateListener(listener) }
        }
    }

    LaunchedEffect(currentUser?.uid) {
        val user = currentUser
        if (user != null) {
            val label = user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.takeIf { it.isNotBlank() }
                ?: "Nexus User"
            viewModel.attachCloudHistoryObserver(user.uid, label)
        } else {
            viewModel.detachCloudHistoryObserver()
        }
    }

    val phoneStateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissions()
        viewModel.refreshDashboardTelemetry()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
        viewModel.refreshDashboardTelemetry()
        viewModel.refreshPrivilegeStatuses()
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    BackHandler(enabled = currentTab != NexusDestination.DASHBOARD) {
        currentTab = NexusDestination.DASHBOARD
    }

    val signedInUserLabel = currentUser?.let { u ->
        u.displayName?.takeIf { it.isNotBlank() }
            ?: u.email?.takeIf { it.isNotBlank() }
            ?: "Signed In"
    }

    val triggerGoogleSignIn: () -> Unit = {
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
                viewModel.showMessage("Signed in with Google. You can now save scan summaries to Firebase Cloud.")
            },
            onAuthError = { msg ->
                viewModel.showMessage(msg)
            },
            scope = scope,
            onAuthCancelled = {
                viewModel.showMessage("Google Sign-In cancelled.")
            },
        )
    }

    val triggerSignOut: () -> Unit = {
        signOutUser(
            credentialManager = credentialManager,
            scope = scope,
            onSignOutComplete = {
                viewModel.showMessage("Signed out of Firebase Cloud Sync.")
            },
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack),
    ) {
        val useRail = maxWidth >= 720.dp

        val mainContent: @Composable (Modifier) -> Unit = { contentModifier ->
            Box(modifier = contentModifier) {
                when (currentTab) {
                    NexusDestination.DASHBOARD -> {
                        DashboardScreen(
                            uiState = uiState,
                            onRefreshTelemetry = { viewModel.refreshDashboardTelemetry() },
                            onRunDeepScan = {
                                currentTab = NexusDestination.SCANNER
                                viewModel.startDeepSystemScan()
                            },
                            onOpenRomConfig = { currentTab = NexusDestination.ROM_CONFIG },
                            onOpenTools = { currentTab = NexusDestination.TOOLS },
                        )
                    }

                    NexusDestination.SCANNER -> {
                        DeepScannerScreen(
                            uiState = uiState,
                            isSignedIn = currentUser != null,
                            onRunScan = { viewModel.startDeepSystemScan() },
                            onLaunchRepairForFinding = { finding ->
                                viewModel.prepareSafeRepair(finding)
                            },
                            onSaveSummaryToCloud = { viewModel.saveLatestScanToCloudWithConsent() },
                            onOpenToolsCloudSignIn = { currentTab = NexusDestination.TOOLS },
                        )
                    }

                    NexusDestination.REPAIR -> {
                        RepairCenterScreen(
                            uiState = uiState,
                            onRunDeepScan = {
                                currentTab = NexusDestination.SCANNER
                                viewModel.startDeepSystemScan()
                            },
                            onPrepareRepair = { finding -> viewModel.prepareSafeRepair(finding) },
                            onRollbackRepair = { record -> viewModel.rollbackRepair(context, record) },
                        )
                    }

                    NexusDestination.ROM_CONFIG -> {
                        RomConfigScreen(
                            uiState = uiState,
                            onRefreshConfig = { viewModel.refreshRomConfiguration() },
                            onCreateBackup = { viewModel.createRomConfigBackup() },
                            onDeleteBackup = { id -> viewModel.deleteRomBackup(id) },
                        )
                    }

                    NexusDestination.TOOLS -> {
                        ToolsHubScreen(
                            uiState = uiState,
                            allowedAdbCommands = viewModel.allowedAdbCommands,
                            signedInUserLabel = signedInUserLabel,
                            onRequestPhoneStatePermission = {
                                phoneStateLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                            },
                            onOpenSystemSettings = { target ->
                                val opened = SystemSettingsNavigator.openSettings(context, target)
                                if (!opened) {
                                    viewModel.showMessage("Could not open this Android Settings screen on your device.")
                                }
                            },
                            onCopyText = { label, value ->
                                SystemSettingsNavigator.copyToClipboard(context, label, value)
                                viewModel.showMessage("Copied '$value' to clipboard.")
                            },
                            onUpdateAdbUrl = { viewModel.updateAdbBridgeUrl(it) },
                            onTestAdbBridge = { viewModel.testAdbBridgeConnection() },
                            onRunAdbCommand = { viewModel.runAuthorizedAdbCommand(it) },
                            onRefreshPrivileges = { viewModel.refreshPrivilegeStatuses() },
                            onConfirmVerifyRoot = { viewModel.verifyRootWithConfirmation() },
                            onRunDnsBenchmark = { viewModel.runQuickDnsBenchmark() },
                            onUpdateFeedUrlChange = { viewModel.updateCustomFeedUrl(it) },
                            onCheckForUpdates = { viewModel.checkForAppUpdates() },
                            onOpenUrlExternal = { url ->
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    viewModel.showMessage("No browser available to open release link.")
                                }
                            },
                            onGoogleSignInClick = triggerGoogleSignIn,
                            onSignOutClick = triggerSignOut,
                            onDeleteCloudReport = { id -> viewModel.deleteCloudReport(id) },
                        )
                    }
                }
            }
        }

        if (useRail) {
            Scaffold(
                containerColor = AmoledBlack,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    NavigationRail(
                        containerColor = DeepNavy,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        NexusDestination.entries.forEach { dest ->
                            val selected = dest == currentTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricBlueBright,
                                    selectedTextColor = ElectricBlueBright,
                                    indicatorColor = ElectricBlue.copy(alpha = 0.24f),
                                    unselectedIconColor = MutedSteel,
                                    unselectedTextColor = MutedSteel,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                    mainContent(Modifier.weight(1f).fillMaxHeight())
                }
            }
        } else {
            Scaffold(
                containerColor = AmoledBlack,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    NavigationBar(
                        containerColor = DeepNavy,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        NexusDestination.entries.forEach { dest ->
                            val selected = dest == currentTab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricBlueBright,
                                    selectedTextColor = ElectricBlueBright,
                                    indicatorColor = ElectricBlue.copy(alpha = 0.24f),
                                    unselectedIconColor = MutedSteel,
                                    unselectedTextColor = MutedSteel,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                },
            ) { innerPadding ->
                mainContent(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }
        }
    }

    val activeSession = uiState.activeRepairSession
    if (activeSession != null) {
        SafeRepairWorkflowSheet(
            session = activeSession,
            onConfirmAndApply = { viewModel.confirmAndExecuteRepair(context) },
            onRollback = { viewModel.rollbackRepair(context, activeSession) },
            onDismiss = { viewModel.dismissRepairSession() },
        )
    }
}
