package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.AiBackendMode
import com.example.ai.OnboardModelPreset
import com.example.ai.QwenProtocol
import com.example.aria.CognitiveFaculty
import com.example.aria.FacultyCortexSettings
import com.example.arena.ArenaPeerPreset
import com.example.data.ConfigProposalEntity
import com.example.data.HealingDiagnosisEntity
import com.example.data.SelfWriteProposalEntity
import com.example.ui.AriaUiState
import com.example.ui.components.InferenceStatusBanner
import com.example.ui.screens.studio.BlindTestArenaTab
import com.example.ui.screens.studio.BookReaderTab
import com.example.ui.screens.studio.HealerSwarmTab
import com.example.ui.screens.studio.MigrateSkillsTab
import com.example.ui.screens.studio.SelfConfigTab

@Composable
fun StudioScreen(
    uiState: AriaUiState,
    requestedTab: Int? = null,
    onConsumeRequestedTab: () -> Unit = {},
    onDismissError: () -> Unit,
    onLoadBookUri: (Uri) -> Unit,
    onLoadBookText: (String, String) -> Unit,
    onReadNextSegment: () -> Unit,
    onRunningSummary: () -> Unit,
    onFinalizeBook: (Boolean) -> Unit,
    onResumeBookSession: (String) -> Unit = {},
    onScanSource: (String, String) -> Unit,
    onRunHealer: (String, String) -> Unit,
    onApproveHealPatch: (HealingDiagnosisEntity) -> Unit,
    onRunSwarm: (String, Int) -> Unit,
    onProposeConfig: (String, String, String) -> Unit,
    onDecideConfig: (ConfigProposalEntity, Boolean) -> Unit,
    onRunSelfAnalyze: () -> Unit,
    onProposeSelfWrite: (String) -> Unit,
    onApplySelfWrite: (SelfWriteProposalEntity, Boolean) -> Unit,
    onEvaluateMigration: () -> Unit,
    onExportMigrationUri: (Uri) -> Unit,
    onImportMigrationUris: (List<Uri>) -> Unit,
    onImportMigrationRawJson: (String, String) -> Unit,
    onToggleSkill: (String, Boolean) -> Unit,
    onScoutSourceUri: (Uri) -> Unit,
    onRunCapability: (String, String) -> Unit,
    onSaveOllamaConfig: (AiBackendMode, QwenProtocol, String, String) -> Unit,
    onTestOllama: () -> Unit,
    onAutoDetectLocal: () -> Unit,
    onDownloadOnboardModel: (OnboardModelPreset, Boolean) -> Unit,
    onImportOnboardModel: (Uri, Boolean) -> Unit,
    onLoadOnboardModel: (String, Boolean) -> Unit,
    onUnloadOnboardModel: () -> Unit,
    onDeleteOnboardModel: (String) -> Unit,
    onUpdateFacultySettings: (FacultyCortexSettings) -> Unit = {},
    onAddFacultyTrainingText: (CognitiveFaculty, String, String) -> Unit = { _, _, _ -> },
    onImportFacultyTrainingUri: (CognitiveFaculty, Uri) -> Unit = { _, _ -> },
    onDeleteFacultyTrainingEntry: (String) -> Unit = {},
    onSaveWebSettings: (Boolean, Int, Boolean, Boolean, Int, String) -> Unit = { _, _, _, _, _, _ -> },
    onExploreWebNow: (String?) -> Unit = {},
    onOpenSalon: () -> Unit = {},
    onOpenInstallDiagnostics: () -> Unit = {},
    onRollbackConfig: (ConfigProposalEntity) -> Unit = {},
    onRollbackSelfWrite: (SelfWriteProposalEntity) -> Unit = {},
    onRecoverOnboardCpuSafe: () -> Unit = {},
    onOpenModelFoundry: () -> Unit = {},
    onInspectArchitecture: () -> Unit = {},
    onArenaStart: () -> Unit = {},
    onArenaStop: () -> Unit = {},
    onArenaOneTurn: () -> Unit = {},
    onArenaSetSeed: (String) -> Unit = {},
    onArenaReset: () -> Unit = {},
    onArenaUpdateSeed: (String) -> Unit = {},
    onArenaUpdatePeerPrompt: (String) -> Unit = {},
    onArenaResetPeerPrompt: () -> Unit = {},
    onArenaApplyPeerPreset: (ArenaPeerPreset) -> Unit = {},
    onArenaUpdateDelay: (String) -> Unit = {},
    onArenaUpdatePeerModel: (String) -> Unit = {},
    onArenaInjectThirdParty: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            selectedTab = requestedTab.coerceIn(0, 4)
            onConsumeRequestedTab()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cognitive Studio",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Read · Heal & Swarm · Self-Write · Migrate · Arena",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onOpenInstallDiagnostics,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("studio_open_diagnostics_button")
                ) {
                    Icon(Icons.Rounded.BugReport, contentDescription = "Open install diagnostics overlay")
                    Spacer(Modifier.width(6.dp))
                    Text("Diagnostics")
                }
            }

            InferenceStatusBanner(
                inferenceState = uiState.inferenceState,
                onDismissError = onDismissError,
                errorActionLabel = if (selectedTab != 2) "Open Self & Config" else null,
                onErrorAction = { selectedTab = 2 }
            )

            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 4.dp
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Read") },
                    icon = { Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null) },
                    modifier = Modifier.testTag("studio_tab_read")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Heal & Swarm") },
                    icon = { Icon(Icons.Rounded.Healing, contentDescription = null) },
                    modifier = Modifier.testTag("studio_tab_heal")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Self & Config") },
                    icon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null) },
                    modifier = Modifier.testTag("studio_tab_self")
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = { Text("Migrate & Skills") },
                    icon = { Icon(Icons.Rounded.Extension, contentDescription = null) },
                    modifier = Modifier.testTag("studio_tab_migrate")
                )
                Tab(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    text = { Text("Arena") },
                    icon = { Icon(Icons.Rounded.Forum, contentDescription = null) },
                    modifier = Modifier.testTag("studio_tab_arena")
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                when (selectedTab) {
                    0 -> BookReaderTab(
                        uiState = uiState,
                        onLoadBookUri = onLoadBookUri,
                        onLoadBookText = onLoadBookText,
                        onReadNextSegment = onReadNextSegment,
                        onRunningSummary = onRunningSummary,
                        onFinalizeBook = onFinalizeBook,
                        onResumeBookSession = onResumeBookSession
                    )
                    1 -> HealerSwarmTab(
                        uiState = uiState,
                        onScanSource = onScanSource,
                        onRunHealer = onRunHealer,
                        onApprovePatch = onApproveHealPatch,
                        onRunSwarm = onRunSwarm
                    )
                    2 -> SelfConfigTab(
                        uiState = uiState,
                        onProposeConfig = onProposeConfig,
                        onDecideConfig = onDecideConfig,
                        onRunSelfAnalyze = onRunSelfAnalyze,
                        onProposeSelfWrite = onProposeSelfWrite,
                        onApplySelfWrite = onApplySelfWrite,
                        onSaveOllamaConfig = onSaveOllamaConfig,
                        onTestOllama = onTestOllama,
                        onAutoDetectLocal = onAutoDetectLocal,
                        onDownloadOnboardModel = onDownloadOnboardModel,
                        onImportOnboardModel = onImportOnboardModel,
                        onLoadOnboardModel = onLoadOnboardModel,
                        onUnloadOnboardModel = onUnloadOnboardModel,
                        onDeleteOnboardModel = onDeleteOnboardModel,
                        onUpdateFacultySettings = onUpdateFacultySettings,
                        onAddFacultyTrainingText = onAddFacultyTrainingText,
                        onImportFacultyTrainingUri = onImportFacultyTrainingUri,
                        onDeleteFacultyTrainingEntry = onDeleteFacultyTrainingEntry,
                        onSaveWebSettings = onSaveWebSettings,
                        onExploreWebNow = onExploreWebNow,
                        onOpenSalon = onOpenSalon,
                        onOpenInstallDiagnostics = onOpenInstallDiagnostics,
                        onRollbackConfig = onRollbackConfig,
                        onRollbackSelfWrite = onRollbackSelfWrite,
                        onRecoverOnboardCpuSafe = onRecoverOnboardCpuSafe,
                        onOpenModelFoundry = onOpenModelFoundry,
                        onInspectArchitecture = onInspectArchitecture
                    )
                    3 -> MigrateSkillsTab(
                        uiState = uiState,
                        onEvaluateMigration = onEvaluateMigration,
                        onExportMigrationUri = onExportMigrationUri,
                        onImportMigrationUris = onImportMigrationUris,
                        onImportMigrationRawJson = onImportMigrationRawJson,
                        onToggleSkill = onToggleSkill,
                        onScoutSourceUri = onScoutSourceUri,
                        onRunCapability = onRunCapability
                    )
                    else -> BlindTestArenaTab(
                        uiState = uiState,
                        onStart = onArenaStart,
                        onStop = onArenaStop,
                        onOneTurn = onArenaOneTurn,
                        onSetSeed = onArenaSetSeed,
                        onReset = onArenaReset,
                        onUpdateSeed = onArenaUpdateSeed,
                        onUpdatePeerPrompt = onArenaUpdatePeerPrompt,
                        onResetPeerPrompt = onArenaResetPeerPrompt,
                        onApplyPeerPreset = onArenaApplyPeerPreset,
                        onUpdateDelay = onArenaUpdateDelay,
                        onUpdatePeerModel = onArenaUpdatePeerModel,
                        onInjectThirdParty = onArenaInjectThirdParty
                    )
                }
            }
        }
    }
}
