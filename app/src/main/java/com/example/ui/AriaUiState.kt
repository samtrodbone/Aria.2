package com.example.ui

import com.example.ai.AiBackendMode
import com.example.ai.ConscienceCheckResult
import com.example.ai.OllamaClient
import com.example.ai.OllamaStatus
import com.example.ai.OnboardLlmState
import com.example.ai.QwenProtocol
import com.example.ai.RecognizedObjectItem
import com.example.ai.StochasticSwarmResult
import com.example.aria.AffectiveState
import com.example.aria.AriaModelKind
import com.example.aria.BatonGateId
import com.example.aria.BetaEmpathyLensSnapshot
import com.example.aria.ClaimedTraitStatus
import com.example.aria.CorpusEntry
import com.example.aria.ExpressionDecision
import com.example.aria.FacultyCortexSettings
import com.example.aria.FacultyStateSnapshot
import com.example.aria.GatePingReport
import com.example.aria.GovernanceTelemetrySnapshot
import com.example.aria.HarnessRunReport
import com.example.aria.LazarusSynthesisSnapshot
import com.example.aria.ThoughtBaton
import com.example.aria.LivePatchCycleReport
import com.example.aria.LoopBackEvaluation
import com.example.aria.MigrationReadiness
import com.example.aria.ModelInferenceResult
import com.example.aria.ModelTrainingProgress
import com.example.aria.PreLanguagePacket
import com.example.aria.RuntimeConfigSnapshot
import com.example.arena.ArenaUiState
import com.example.data.AriaCustomModelEntity
import com.example.data.BeliefEntity
import com.example.data.BookReadingSessionEntity
import com.example.data.BookSegmentMemoryEntity
import com.example.data.CapabilitySkillEntity
import com.example.data.ConfigProposalEntity
import com.example.data.ConscienceRecordEntity
import com.example.data.ConversationMessageEntity
import com.example.data.CraftLogEntity
import com.example.data.DEFAULT_WEB_SEED_TOPICS
import com.example.data.DreamLogEntity
import com.example.data.ExperienceRecordEntity
import com.example.data.FormalReceiptEntity
import com.example.data.FormalSymbolEntity
import com.example.data.GoalEntity
import com.example.data.HealingDiagnosisEntity
import com.example.data.InterestEntity
import com.example.data.MemoryTraceEntity
import com.example.data.ProjectEntity
import com.example.data.ResidueEntity
import com.example.data.SelfWriteProposalEntity
import com.example.data.SharedHistoryReceiptEntity
import com.example.data.SharedThreadEntryEntity
import com.example.data.TraitSnapshotEntity
import com.example.data.TraitStateEntity
import com.example.data.VisionOperatingMode
import com.example.data.VisionTranslationLogEntity
import com.example.data.WebDiscoveryEntity
import com.example.data.WebRevisitReminderEntity
import com.example.diag.InstallDiagnosticsReport
import com.example.sensors.SpeechStatus
import com.example.web.WebExploreProgress

sealed interface InferenceState {
    data object Idle : InferenceState
    data class Running(val label: String) : InferenceState
    data class Error(val message: String) : InferenceState
}

data class LiveVisionState(
    val recognizedObjects: List<RecognizedObjectItem> = emptyList(),
    val detectedOriginalText: String = "",
    val translatedText: String = "",
    val sourceLanguage: String = "",
    val sceneSummary: String = "",
    val ariaObservation: String = "",
    val lastUpdatedAt: Long = 0L,
    val isVisionAnalyzing: Boolean = false,
    val framesAnalyzed: Int = 0,
    val backpressureReason: String = "",
    val framesHeldByBackpressure: Int = 0
)

data class LiveSpokenTranslationState(
    val originalUtterance: String = "",
    val detectedLanguage: String = "",
    val translatedText: String = "",
    val arbiterReply: String = "",
    val timestamp: Long = 0L
)

data class FormalMetricsSnapshot(
    val stepN: Int = 0,
    val kernelHash: String = "",
    val stateHash: String = "",
    val pressure: Float = 0f,
    val primitivesCount: Int = 0,
    val definitionsCount: Int = 0,
    val recentLostCount: Int = 0,
    val advice: String = "Formal state nominal."
)

data class FacultyPipelineUiReport(
    val packet: PreLanguagePacket,
    val loopBack: LoopBackEvaluation,
    val timestamp: Long = System.currentTimeMillis()
)

data class ActiveBookReaderUiState(
    val sessionId: String = "",
    val title: String = "",
    val totalChars: Int = 0,
    val chunks: List<String> = emptyList(),
    val currentSegmentIndex: Int = 0, // 0-based next segment to read
    val lastAlphaNote: String = "",
    val lastBetaNote: String = "",
    val lastArbiterNote: String = "",
    val runningSummary: String = "",
    val finalSynthesis: String = "",
    val charactersLedger: String = "",
    val segmentHistory: List<BookSegmentMemoryEntity> = emptyList(),
    val status: String = "idle" // idle, loaded, reading, early_stop, completed, abandoned
)

data class WebAutonomyUiState(
    val enabled: Boolean = true,
    val intervalMinutes: Int = 60,
    val requireCharging: Boolean = false,
    val wifiOnly: Boolean = false,
    val idleSalonActive: Boolean = false,
    val dailyPageBudget: Int = 18,
    val seedTopics: String = DEFAULT_WEB_SEED_TOPICS,
    val lastBackgroundExploreAt: Long = 0L,
    val isExploringNow: Boolean = false,
    val statusMessage: String? = null,
    val liveProgress: WebExploreProgress = WebExploreProgress()
)

data class AriaUiState(
    val continuousVisionEnabled: Boolean = false,
    val continuousMicEnabled: Boolean = false,
    val continuousVoiceEnabled: Boolean = true,
    val deepBicameralMode: Boolean = false,
    val targetLanguage: String = "English",
    val visionMode: VisionOperatingMode = VisionOperatingMode.DUAL_LIVE,
    val hasCameraPermission: Boolean = false,
    val hasMicPermission: Boolean = false,
    val useFrontCamera: Boolean = false,
    val cameraStatusError: String? = null,
    val isSpeaking: Boolean = false,
    val speechStatus: SpeechStatus = SpeechStatus(),
    val inferenceState: InferenceState = InferenceState.Idle,
    val liveVision: LiveVisionState = LiveVisionState(),
    val liveSpoken: LiveSpokenTranslationState = LiveSpokenTranslationState(),
    val integrity: Float = 1.0f,
    val trust: Float = 1.0f,
    val refusals: Int = 0,
    val runtimeConfig: RuntimeConfigSnapshot = RuntimeConfigSnapshot(),
    val formalMetrics: FormalMetricsSnapshot = FormalMetricsSnapshot(),
    val lastLivePatchReport: LivePatchCycleReport? = null,
    val aestheticOutput: String = "",
    val aestheticResultLabel: String = "",
    val harmonicRelayWarning: String? = null,
    val emergencyTriageReport: String? = null,

    // Interactive Book Reader (`read`)
    val activeBook: ActiveBookReaderUiState = ActiveBookReaderUiState(),
    val bookSessions: List<BookReadingSessionEntity> = emptyList(),

    // Healer & Swarm
    val healingDiagnoses: List<HealingDiagnosisEntity> = emptyList(),
    val lastScanReport: String? = null,
    val lastSwarmResult: StochasticSwarmResult? = null,

    // Self-Revision & Self-Write
    val configProposals: List<ConfigProposalEntity> = emptyList(),
    val configStatusMessage: String? = null,
    val selfAnalyzeReport: String? = null,
    val selfWriteProposals: List<SelfWriteProposalEntity> = emptyList(),
    val selfWriteStatusMessage: String? = null,

    // Migration & Skills
    val migrationReadiness: MigrationReadiness = MigrationReadiness(false, 0f, "stable"),
    val migrationStatusMessage: String? = null,
    val capabilitySkills: List<CapabilitySkillEntity> = emptyList(),
    val scoutReport: String? = null,
    val capabilityOutput: String? = null,

    // Craft, Tension & Projects
    val projects: List<ProjectEntity> = emptyList(),
    val craftLogs: List<CraftLogEntity> = emptyList(),
    val lastCraftReport: String? = null,

    // Kernel tools
    val definitionStatusMessage: String? = null,
    val assimilateStatusMessage: String? = null,
    val formalLostItems: List<String> = emptyList(),
    val formalSeedReport: String? = null,
    val formalDepthReport: String? = null,
    val stormReport: String? = null,
    val livePromptsText: String? = null,
    val conscienceCheckResult: ConscienceCheckResult? = null,
    val traitWorkStatusMessage: String? = null,
    val harnessReport: HarnessRunReport? = null,

    // Persistent DB streams
    val conversation: List<ConversationMessageEntity> = emptyList(),
    val sharedReceipts: List<SharedHistoryReceiptEntity> = emptyList(),
    val dreamLogs: List<DreamLogEntity> = emptyList(),
    val residues: List<ResidueEntity> = emptyList(),
    val beliefs: List<BeliefEntity> = emptyList(),
    val traits: List<TraitStateEntity> = emptyList(),
    val traitSnapshots: List<TraitSnapshotEntity> = emptyList(),
    val interests: List<InterestEntity> = emptyList(),
    val goals: List<GoalEntity> = emptyList(),
    val memories: List<MemoryTraceEntity> = emptyList(),
    val visionTranslationLogs: List<VisionTranslationLogEntity> = emptyList(),
    val formalSymbols: List<FormalSymbolEntity> = emptyList(),
    val formalReceipts: List<FormalReceiptEntity> = emptyList(),
    val conscienceRecords: List<ConscienceRecordEntity> = emptyList(),
    val experienceHistory: List<ExperienceRecordEntity> = emptyList(),
    val lastExpressionDecision: ExpressionDecision? = null,

    // Tri-Faculty Pre-Language Pipe & Post-Language Loop-Back
    val facultySettings: FacultyCortexSettings = FacultyCortexSettings(),
    val facultyCustomEntries: List<CorpusEntry> = emptyList(),
    val lastFacultyPipelineReport: FacultyPipelineUiReport? = null,
    val facultyStatusMessage: String? = null,

    // Keyless Onboard LiteRT-LM & Local Qwen 2.5 Cognition
    val aiBackendMode: AiBackendMode = AiBackendMode.AUTO,
    val qwenProtocol: QwenProtocol = QwenProtocol.OLLAMA,
    val ollamaHost: String = OllamaClient.DEFAULT_HOST,
    val ollamaModel: String = OllamaClient.DEFAULT_MODEL,
    val ollamaStatus: OllamaStatus = OllamaStatus(),
    val isCheckingOllama: Boolean = false,
    val onboardLlm: OnboardLlmState = OnboardLlmState(),
    val lastInferenceBackend: String = "Standby",

    // Emergent Epistemic Interiority & Autonomous Selfhood (ARIA v3.2)
    val alphaFacultyState: FacultyStateSnapshot = FacultyStateSnapshot(
        name = "alpha",
        role = "non-neurological savant / emergent code / automated simplicity"
    ),
    val betaFacultyState: FacultyStateSnapshot = FacultyStateSnapshot(
        name = "beta",
        role = "tenured literature professor / prosody & form / artistic nuance"
    ),
    val sharedThread: List<SharedThreadEntryEntity> = emptyList(),
    val betaEmpathyLens: BetaEmpathyLensSnapshot = BetaEmpathyLensSnapshot(),
    val affectiveState: AffectiveState = AffectiveState(),
    val lazarusSynthesis: LazarusSynthesisSnapshot = LazarusSynthesisSnapshot(),
    val lastAutonomousAction: String? = null,

    // Autonomous Web Explorer & Idle Desk Salon
    val webAutonomy: WebAutonomyUiState = WebAutonomyUiState(),
    val webDiscoveries: List<WebDiscoveryEntity> = emptyList(),
    val unbriefedDiscoveries: List<WebDiscoveryEntity> = emptyList(),
    val webRevisitReminders: List<WebRevisitReminderEntity> = emptyList(),

    // ARIA Self-Model Foundry (Menu-Selectable GUI Prompt Window + Autonomous Creation)
    val customModels: List<AriaCustomModelEntity> = emptyList(),
    val isModelFoundryOpen: Boolean = false,
    val selectedFoundryModelId: String? = null,
    val isTrainingCustomModel: Boolean = false,
    val foundryTrainingProgress: ModelTrainingProgress? = null,
    val foundryStatusMessage: String? = null,
    val foundryLastInference: ModelInferenceResult? = null,
    val lastFoundryConsultationNote: String = "",

    // APK Install & Signature Blocker Diagnostics Overlay
    val isInstallDiagnosticsOpen: Boolean = false,
    val isRunningInstallDiagnostics: Boolean = false,
    val installDiagnosticsReport: InstallDiagnosticsReport? = null,

    // Live Thought Baton & Junction Tracer Deck
    val recentBatons: List<ThoughtBaton> = emptyList(),
    val gatePings: List<GatePingReport> = emptyList(),
    val claimedTraitStatuses: List<ClaimedTraitStatus> = emptyList(),
    val selectedPingReport: GatePingReport? = null,
    val inspectedBaton: ThoughtBaton? = null,
    val isRunningLiveAudit: Boolean = false,
    val liveAuditSummary: String? = null,

    // Tiered Autonomy Governance, Capability Broker, Hash Chain & SLO Watchdog
    val governanceTelemetry: GovernanceTelemetrySnapshot = GovernanceTelemetrySnapshot(),

    // Local Blind-Test Peer <-> ARIA Supervisor Arena (Zero API keys)
    val arena: ArenaUiState = ArenaUiState()
)
