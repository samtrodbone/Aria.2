package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.ModelTraining
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.AriaViewModel
import com.example.ui.components.AriaModelFoundryWindow
import com.example.ui.components.IdleDeskSalonOverlay
import com.example.ui.components.InstallDiagnosticsOverlay
import com.example.ui.components.SensorPermissionUiState
import com.example.ui.components.SensorPermissionsDialog
import com.example.ui.screens.KernelScreen
import com.example.ui.screens.LiveScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.MindScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.AriaTheme
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.DreamViolet
import com.example.ui.theme.GlassBorder

private const val ROUTE_LIVE = "live"
private const val ROUTE_MIND = "mind"
private const val ROUTE_STUDIO = "studio"
private const val ROUTE_MEMORY = "memory"
private const val ROUTE_KERNEL = "kernel"

private data class AriaDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val tag: String
)

private val DESTINATIONS = listOf(
    AriaDestination(ROUTE_LIVE, "Live", Icons.Rounded.Visibility, "nav_live_tab"),
    AriaDestination(ROUTE_MIND, "Mind", Icons.Rounded.Psychology, "nav_mind_tab"),
    AriaDestination(ROUTE_STUDIO, "Studio", Icons.Rounded.Build, "nav_studio_tab"),
    AriaDestination(ROUTE_MEMORY, "Memory", Icons.Rounded.AutoAwesomeMosaic, "nav_memory_tab"),
    AriaDestination(ROUTE_KERNEL, "Kernel", Icons.Rounded.Memory, "nav_kernel_tab")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        setContent {
            AriaTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AriaRootApp()
                }
            }
        }
    }
}

@Composable
fun AriaRootApp(
    viewModel: AriaViewModel = viewModel()
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_LIVE

    var cameraRequestedOnce by rememberSaveable { mutableStateOf(false) }
    var micRequestedOnce by rememberSaveable { mutableStateOf(false) }
    var cameraPermanentlyDenied by rememberSaveable { mutableStateOf(false) }
    var micPermanentlyDenied by rememberSaveable { mutableStateOf(false) }
    var showPermissionDialog by rememberSaveable {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        )
    }

    fun syncPermissions() {
        val cam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        val mic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        viewModel.updatePermissions(cam, mic)
        if (cam) {
            cameraPermanentlyDenied = false
        } else if (cameraRequestedOnce && activity != null) {
            cameraPermanentlyDenied = !ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.CAMERA
            )
        }
        if (mic) {
            micPermanentlyDenied = false
        } else if (micRequestedOnce && activity != null) {
            micPermanentlyDenied = !ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.RECORD_AUDIO
            )
        }
        if (cam && mic) {
            showPermissionDialog = false
        }
    }

    val multiPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        cameraRequestedOnce = true
        micRequestedOnce = true
        val camGranted = results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        syncPermissions()
        if (camGranted) viewModel.toggleContinuousVision(true)
        if (micGranted) viewModel.toggleContinuousMic(true)
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        cameraRequestedOnce = true
        syncPermissions()
        if (granted) viewModel.toggleContinuousVision(true)
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        micRequestedOnce = true
        syncPermissions()
        if (granted) viewModel.toggleContinuousMic(true)
    }

    LaunchedEffect(Unit) {
        syncPermissions()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                syncPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun requestCameraOrOpenDialog() {
        if (cameraPermanentlyDenied) {
            showPermissionDialog = true
        } else {
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun requestMicOrOpenDialog() {
        if (micPermanentlyDenied) {
            showPermissionDialog = true
        } else {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val voicePromptLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotBlank()) {
                viewModel.submitSpokenPrompt(spoken)
            }
        }
    }

    fun launchSystemVoicePrompt() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to ARIA…")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            val sysLocale = java.util.Locale.getDefault()
            if (uiState.visionMode != com.example.data.VisionOperatingMode.REALTIME_TRANSLATION &&
                uiState.targetLanguage.equals("English", ignoreCase = true) &&
                !sysLocale.language.equals("en", ignoreCase = true)
            ) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, java.util.Locale.US.toLanguageTag())
            }
        }
        try {
            voicePromptLauncher.launch(intent)
        } catch (_: Exception) {
            if (!uiState.hasMicPermission) {
                requestMicOrOpenDialog()
            } else {
                viewModel.restartVoiceListening()
            }
        }
    }

    fun requestBothMissing() {
        val missing = buildList {
            if (!uiState.hasCameraPermission) add(Manifest.permission.CAMERA)
            if (!uiState.hasMicPermission) add(Manifest.permission.RECORD_AUDIO)
        }
        if (missing.isNotEmpty()) {
            multiPermLauncher.launch(missing.toTypedArray())
        }
    }

    var studioTabRequest by rememberSaveable { mutableStateOf<Int?>(null) }
    var mindTabRequest by rememberSaveable { mutableStateOf<Int?>(null) }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openAiConfigScreen() {
        studioTabRequest = 2
        navigateTo(ROUTE_STUDIO)
    }

    fun openWebArchiveScreen() {
        mindTabRequest = 3
        navigateTo(ROUTE_MIND)
    }

    if (showPermissionDialog && (!uiState.hasCameraPermission || !uiState.hasMicPermission)) {
        SensorPermissionsDialog(
            permissionState = SensorPermissionUiState(
                cameraGranted = uiState.hasCameraPermission,
                micGranted = uiState.hasMicPermission,
                cameraPermanentlyDenied = cameraPermanentlyDenied,
                micPermanentlyDenied = micPermanentlyDenied
            ),
            onRequestBoth = { requestBothMissing() },
            onRequestCamera = { cameraPermLauncher.launch(Manifest.permission.CAMERA) },
            onRequestMic = { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            onOpenSettings = { openAppSettings(context) },
            onDismiss = { showPermissionDialog = false }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        var menuExpanded by remember { mutableStateOf(false) }

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    border = BorderStroke(1.dp, GlassBorder.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ARIA · Self-Authoring Organism",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Alpha (Savant Code) × Beta (Literary Form)",
                                style = MaterialTheme.typography.labelSmall,
                                color = BetaAmber
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.openModelFoundry() },
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("topbar_foundry_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ModelTraining,
                                    contentDescription = "Open ARIA Self-Model Foundry",
                                    tint = AlphaCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (uiState.customModels.isNotEmpty()) {
                                        "Foundry (${uiState.customModels.size})"
                                    } else {
                                        "Foundry"
                                    },
                                    color = AlphaCyan
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("main_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "Open ARIA Menu",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                    modifier = Modifier.testTag("main_dropdown_menu")
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Model Foundry (GUI Prompt)") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.ModelTraining, contentDescription = null, tint = AlphaCyan)
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.openModelFoundry()
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("menu_model_foundry")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Idle Desk Salon") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.NightsStay, contentDescription = null, tint = DreamViolet)
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.setIdleSalonActive(true)
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("menu_idle_salon")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Bicameral Mind") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Psychology, contentDescription = null, tint = ArbiterEmerald)
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            navigateTo(ROUTE_MIND)
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("menu_bicameral_mind")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Install Diagnostics") },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.BugReport, contentDescription = null, tint = BetaAmber)
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.openInstallDiagnostics()
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("menu_install_diagnostics")
                                    )
                                }
                            }
                        }
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        DESTINATIONS.forEach { dest ->
                            NavigationBarItem(
                                selected = currentRoute == dest.route,
                                onClick = { navigateTo(dest.route) },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        DESTINATIONS.forEach { dest ->
                            NavigationRailItem(
                                selected = currentRoute == dest.route,
                                onClick = { navigateTo(dest.route) },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_LIVE,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                    composable(ROUTE_LIVE) {
                        LiveScreen(
                            uiState = uiState,
                            cameraAnalyzer = viewModel.cameraAnalyzer,
                            onToggleCamera = { enabled -> viewModel.toggleContinuousVision(enabled) },
                            onFlipCamera = { viewModel.toggleCameraLens() },
                            onCameraError = { msg -> viewModel.reportCameraError(msg) },
                            onToggleMic = { enabled -> viewModel.toggleContinuousMic(enabled) },
                            onToggleVoice = { enabled -> viewModel.toggleContinuousVoice(enabled) },
                            onSelectLanguage = { lang -> viewModel.setTargetLanguage(lang) },
                            onSelectMode = { mode -> viewModel.setVisionMode(mode) },
                            onSnapAnalyze = { viewModel.analyzeCurrentFrameNow() },
                            onSendPrompt = { text, withCam ->
                                viewModel.sendEncounter(text, withCam, mirrorToLiveCard = true)
                            },
                            onLaunchVoicePrompt = { launchSystemVoicePrompt() },
                            onRestartListening = {
                                if (!uiState.hasMicPermission) {
                                    requestMicOrOpenDialog()
                                } else {
                                    viewModel.restartVoiceListening()
                                }
                            },
                            onRequestCameraPermission = { requestCameraOrOpenDialog() },
                            onRequestMicPermission = { requestMicOrOpenDialog() },
                            onOpenPermissionsDialog = { showPermissionDialog = true },
                            onOpenAiSetup = { openAiConfigScreen() },
                            onOpenSalon = { viewModel.setIdleSalonActive(true) },
                            onOpenWebArchive = { openWebArchiveScreen() },
                            onJoinThoughtFromDiscovery = { disc ->
                                viewModel.joinThoughtFromDiscovery(disc)
                                mindTabRequest = 0
                                navigateTo(ROUTE_MIND)
                            },
                            onDismissWebBriefing = { viewModel.markAllDiscoveriesBriefed() },
                            onDismissError = { viewModel.clearError() },
                            onRecoverAiBackend = { viewModel.retryAiBackendRecovery() }
                        )
                    }
                    composable(ROUTE_MIND) {
                        MindScreen(
                            uiState = uiState,
                            onToggleDeepMode = { viewModel.toggleDeepBicameral(it) },
                            onSelectLanguage = { viewModel.setTargetLanguage(it) },
                            onSendEncounter = { viewModel.sendEncounter(it, attachCameraFrame = false) },
                            onVoicePrompt = {
                                if (uiState.speechStatus.isAvailable && uiState.hasMicPermission) {
                                    viewModel.restartVoiceListening()
                                } else {
                                    launchSystemVoicePrompt()
                                }
                            },
                            onLaunchSystemVoicePrompt = { launchSystemVoicePrompt() },
                            onDreamNow = { viewModel.triggerDreamNow() },
                            onComposeAesthetic = { seed, form -> viewModel.composeAesthetic(seed, form) },
                            onAnalyzeLiterary = { viewModel.extended.analyzeLiterary(it) },
                            onAnalyzeMusic = { viewModel.extended.analyzeMusic(it) },
                            onAnalyzeCodeArt = { code, art -> viewModel.extended.analyzeCodeAndArt(code, art) },
                            onVoluntaryShare = { who, msg -> viewModel.extended.triggerVoluntaryFacultyShare(who, msg) },
                            onEmergencyEscalate = { viewModel.extended.triggerEmergencyEscalation(it) },
                            onOpenAiSetup = { openAiConfigScreen() },
                            onDismissError = { viewModel.clearError() },
                            requestedTab = mindTabRequest,
                            onConsumeRequestedTab = { mindTabRequest = null },
                            onExploreWebNow = { q -> viewModel.exploreWebNow(explicitQuery = q) },
                            onRevisitReminderNow = { id -> viewModel.exploreWebNow(reminderId = id) },
                            onDismissWebReminder = { id -> viewModel.dismissWebReminder(id) },
                            onJoinThoughtFromDiscovery = { disc -> viewModel.joinThoughtFromDiscovery(disc) },
                            onDismissWebBriefing = { viewModel.markAllDiscoveriesBriefed() },
                            onOpenSalon = { viewModel.setIdleSalonActive(true) },
                            onRecoverAiBackend = { viewModel.retryAiBackendRecovery() }
                        )
                    }
                    composable(ROUTE_STUDIO) {
                        StudioScreen(
                            uiState = uiState,
                            requestedTab = studioTabRequest,
                            onConsumeRequestedTab = { studioTabRequest = null },
                            onDismissError = { viewModel.clearError() },
                            onLoadBookUri = { viewModel.extended.loadBookFromUri(it) },
                            onLoadBookText = { title, text -> viewModel.extended.loadBookFromText(title, text) },
                            onReadNextSegment = { viewModel.extended.readNextBookSegment() },
                            onRunningSummary = { viewModel.extended.requestRunningBookSummary() },
                            onFinalizeBook = { early -> viewModel.extended.finalizeBookReading(early) },
                            onResumeBookSession = { sessionId -> viewModel.extended.resumeBookSession(sessionId) },
                            onScanSource = { name, code -> viewModel.extended.scanBotSource(name, code) },
                            onRunHealer = { name, code -> viewModel.extended.runRogueHealer(name, code) },
                            onApproveHealPatch = { diag -> viewModel.extended.approveHealingPatch(diag) },
                            onRunSwarm = { code, density -> viewModel.extended.runStochasticSwarm(code, density) },
                            onProposeConfig = { k, v, d -> viewModel.extended.proposeConfigRevision(k, v, d) },
                            onDecideConfig = { p, accept -> viewModel.extended.decideConfigProposal(p, accept) },
                            onRunSelfAnalyze = { viewModel.extended.runSelfAnalyze() },
                            onProposeSelfWrite = { viewModel.extended.proposeSelfImprovement(it) },
                            onApplySelfWrite = { p, auto -> viewModel.extended.applySelfWriteProposal(p, auto) },
                            onEvaluateMigration = { viewModel.extended.evaluateMigrationReadiness() },
                            onExportMigrationUri = { viewModel.extended.exportMigrationToUri(it) },
                            onImportMigrationUris = { viewModel.extended.importMigrationFromUris(it) },
                            onImportMigrationRawJson = { raw, label -> viewModel.extended.importMigrationFromRawJson(raw, label) },
                            onToggleSkill = { id, en -> viewModel.extended.toggleCapability(id, en) },
                            onScoutSourceUri = { viewModel.extended.scoutAndAcquireFromUri(it) },
                            onRunCapability = { id, mat -> viewModel.extended.runCapabilitySkill(id, mat) },
                            onSaveOllamaConfig = { mode, protocol, host, model ->
                                viewModel.saveOllamaSettings(mode, protocol, host, model)
                            },
                            onTestOllama = { viewModel.checkOllamaStatus() },
                            onAutoDetectLocal = { viewModel.autoDetectLocalQwen() },
                            onDownloadOnboardModel = { preset, gpu -> viewModel.downloadOnboardModel(preset, gpu) },
                            onImportOnboardModel = { uri, gpu -> viewModel.importOnboardModelUri(uri, gpu) },
                            onLoadOnboardModel = { path, gpu -> viewModel.loadOnboardModel(path, gpu) },
                            onUnloadOnboardModel = { viewModel.unloadOnboardModel() },
                            onDeleteOnboardModel = { path -> viewModel.deleteOnboardModel(path) },
                            onUpdateFacultySettings = { s -> viewModel.updateFacultySettings(s) },
                            onAddFacultyTrainingText = { f, t, b -> viewModel.addFacultyTrainingText(f, t, b) },
                            onImportFacultyTrainingUri = { f, u -> viewModel.importFacultyTrainingUri(f, u) },
                            onDeleteFacultyTrainingEntry = { id -> viewModel.deleteFacultyTrainingEntry(id) },
                            onSaveWebSettings = { en, mins, chg, wifi, bud, seeds ->
                                viewModel.saveWebAutonomySettings(en, mins, chg, wifi, bud, seeds)
                            },
                            onExploreWebNow = { q -> viewModel.exploreWebNow(explicitQuery = q) },
                            onOpenSalon = { viewModel.setIdleSalonActive(true) },
                            onOpenInstallDiagnostics = { viewModel.openInstallDiagnostics() },
                            onRollbackConfig = { prop -> viewModel.extended.rollbackConfigProposal(prop) },
                            onRollbackSelfWrite = { sw -> viewModel.extended.rollbackSelfWriteProposal(sw) },
                            onRecoverOnboardCpuSafe = { viewModel.recoverOnboardCpuSafe() },
                            onOpenModelFoundry = { viewModel.openModelFoundry() },
                            onInspectArchitecture = { viewModel.extended.inspectArchitectureTransparencyNow() },
                            onArenaStart = { viewModel.arenaStart() },
                            onArenaStop = { viewModel.arenaStop() },
                            onArenaOneTurn = { viewModel.arenaOneTurn() },
                            onArenaSetSeed = { viewModel.arenaSetSeed(it) },
                            onArenaReset = { viewModel.arenaReset() },
                            onArenaUpdateSeed = { viewModel.arenaUpdateSeed(it) },
                            onArenaUpdatePeerPrompt = { viewModel.arenaUpdatePeerPrompt(it) },
                            onArenaResetPeerPrompt = { viewModel.arenaResetPeerPrompt() },
                            onArenaApplyPeerPreset = { viewModel.arenaApplyPeerPreset(it) },
                            onArenaUpdateDelay = { viewModel.arenaUpdateDelay(it) },
                            onArenaUpdatePeerModel = { viewModel.arenaUpdatePeerModel(it) },
                            onArenaInjectThirdParty = { viewModel.arenaInjectThirdParty(it) }
                        )
                    }
                    composable(ROUTE_MEMORY) {
                        MemoryScreen(
                            uiState = uiState,
                            onRunLivePatch = { viewModel.runLivePatchNow() },
                            onSimulateSwarmRisk = { viewModel.injectSwarmDiagnosticResidue(it) },
                            onWorkOnTrait = { id, strengthen, reason -> viewModel.workOnTrait(id, strengthen, reason) },
                            onRunMaintain = { viewModel.runMaintain() },
                            onRunCraftLoop = { viewModel.extended.runCraftLoop(it) },
                            onAddProject = { t, d, n -> viewModel.extended.addProject(t, d, n) },
                            onTouchProject = { id, step -> viewModel.extended.touchProject(id, step) },
                            onAssertBelief = { content, conf -> viewModel.extended.assertManualBelief(content, conf) },
                            onReviseBelief = { belief, supports -> viewModel.extended.reviseBeliefWithEvidence(belief, supports) }
                        )
                    }
                    composable(ROUTE_KERNEL) {
                        KernelScreen(
                            uiState = uiState,
                            onDefineSymbol = { name, expr -> viewModel.enforceFormalDefinition(name, expr) },
                            onFormalAssimilate = { mat, prim -> viewModel.extended.formalAssimilate(mat, prim) },
                            onInspectSeedDepth = { sym -> viewModel.extended.inspectFormalSeedAndDepth(sym) },
                            onRunStorm = { viewModel.extended.runStormIgnition() },
                            onTogglePrompts = { viewModel.extended.toggleLivePromptsView() },
                            onConscienceCheck = { act -> viewModel.extended.evaluateConscienceStandalone(act) },
                            onRunHarness = { viewModel.runTestHarness() },
                            onOpenInstallDiagnostics = { viewModel.openInstallDiagnostics() },
                            onRunLiveAudit = { viewModel.runFullEndToEndBatonAudit() },
                            onPingGate = { gate -> viewModel.pingGate(gate) },
                            onPingBaton = { code -> viewModel.pingBaton(code) },
                            onInspectBaton = { id -> viewModel.selectInspectedBaton(id) },
                            onVerifyGovernanceChain = { viewModel.verifyGovernanceChain() },
                            onRevokeCapabilityLeases = { viewModel.revokeCapabilityLeases() }
                        )
                    }
                }
            }
        }

        if (uiState.webAutonomy.idleSalonActive) {
            IdleDeskSalonOverlay(
                uiState = uiState,
                onExploreNext = { viewModel.exploreWebNow(forceOverrideBudget = false) },
                onJoinThought = { disc ->
                    viewModel.joinThoughtFromDiscovery(disc)
                    mindTabRequest = 0
                    navigateTo(ROUTE_MIND)
                },
                onExitSalon = { viewModel.setIdleSalonActive(false) }
            )
        }

        if (uiState.isInstallDiagnosticsOpen) {
            InstallDiagnosticsOverlay(
                report = uiState.installDiagnosticsReport,
                isRunning = uiState.isRunningInstallDiagnostics,
                onRefresh = { viewModel.refreshInstallDiagnostics() },
                onInspectTargetApk = { uri -> viewModel.inspectTargetApkForDiagnostics(uri) },
                onClearTargetApk = { viewModel.clearTargetApkComparison() },
                onOpenAppSettings = { openAppSettings(context) },
                onClose = { viewModel.closeInstallDiagnostics() }
            )
        }

        if (uiState.isModelFoundryOpen) {
            AriaModelFoundryWindow(
                uiState = uiState,
                onCreateAndTrainModel = { prompt, preferredKind, customData, includeOrg, epochs, autoDeploy ->
                    viewModel.promptAriaCreateAndTrainModel(
                        prompt = prompt,
                        preferredKind = preferredKind,
                        customDatasetText = customData,
                        includeOrganismData = includeOrg,
                        targetEpochs = epochs,
                        autoDeploy = autoDeploy
                    )
                },
                onLetAriaInvent = { viewModel.letAriaInventDesiredModel() },
                onSelectModel = { id -> viewModel.selectFoundryModel(id) },
                onRunInference = { id, input -> viewModel.runCustomModelInference(id, input) },
                onToggleDeploy = { id, deployed -> viewModel.toggleDeployCustomModel(id, deployed) },
                onRetrainModel = { id, extra -> viewModel.retrainCustomModel(id, extra) },
                onDeleteModel = { id -> viewModel.deleteCustomModel(id) },
                onClose = { viewModel.closeModelFoundry() }
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}
