package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiBackendMode
import com.example.ai.AriaAiService
import com.example.ai.AriaExtendedAiService
import com.example.ai.OllamaClient
import com.example.ai.OnboardLlmEngine
import com.example.ai.OnboardModelPreset
import com.example.ai.QwenEndpointConfig
import com.example.ai.QwenProtocol
import com.example.aria.AffectiveStateEngine
import com.example.aria.AriaConstitution
import com.example.aria.AriaExpressionContext
import com.example.aria.AriaIdentityCore
import com.example.aria.AriaModelFoundry
import com.example.aria.AriaModelKind
import com.example.aria.AriaTestHarness
import com.example.aria.AriaTextUtils
import com.example.aria.AutonomousSelfhoodEngine
import com.example.aria.AutonomyGovernanceEngine
import com.example.aria.BatonGateId
import com.example.aria.BatonHopStatus
import com.example.aria.BetaAestheticEmpathyEngine
import com.example.aria.CognitiveFaculty
import com.example.aria.CreativeObserver
import com.example.aria.EndToEndAuditRunner
import com.example.aria.ExpressionCandidate
import com.example.aria.ExpressionChannel
import com.example.aria.ExpressionDecision
import com.example.aria.ExpressionGateVerdict
import com.example.aria.ExpressionOrgan
import com.example.aria.FacultyCorpusStore
import com.example.aria.FacultyCortexEngine
import com.example.aria.FacultyCortexSettings
import com.example.aria.FacultyState
import com.example.aria.FormalKernel
import com.example.aria.GoalStore
import com.example.aria.HistoryReceipt
import com.example.aria.LazarusCorpusCallosum
import com.example.aria.LivePatchEngine
import com.example.aria.ModelDesignBlueprint
import com.example.aria.PublicExpression
import com.example.aria.SharedThreadRecord
import com.example.aria.Stakes
import com.example.aria.TensionAndCraftEngine
import com.example.aria.ThoughtBatonRegistry
import com.example.aria.ThoughtBranch
import com.example.aria.TransitionCertificate
import com.example.arena.ArenaAriaRequest
import com.example.arena.ArenaAriaResponse
import com.example.arena.ArenaPeerPreset
import com.example.arena.ArenaPeerRequest
import com.example.arena.ArenaPeerResponse
import com.example.arena.ArenaTransport
import com.example.arena.BlindTestArenaController
import com.example.data.AriaCustomModelEntity
import com.example.data.AriaDatabase
import com.example.data.AriaPreferences
import com.example.data.BeliefEntity
import com.example.data.ConscienceRecordEntity
import com.example.data.ConversationMessageEntity
import com.example.data.CraftLogEntity
import com.example.data.DreamLogEntity
import com.example.data.ExperienceRecordEntity
import com.example.data.FormalReceiptEntity
import com.example.data.FormalSymbolEntity
import com.example.data.GoalEntity
import com.example.data.InterestEntity
import com.example.data.MemoryTraceEntity
import com.example.data.ResidueEntity
import com.example.data.ResidueHistoryEntity
import com.example.data.SharedHistoryReceiptEntity
import com.example.data.SharedThreadEntryEntity
import com.example.data.TraitSnapshotEntity
import com.example.data.TraitStateEntity
import com.example.data.VisionOperatingMode
import com.example.data.VisionTranslationLogEntity
import com.example.diag.InstallDiagnosticsUtility
import com.example.sensors.AriaVoiceManager
import com.example.sensors.CameraBackpressurePolicy
import com.example.sensors.CameraFrameAnalyzer
import com.example.sensors.ContinuousSpeechManager
import com.example.web.WebCuriosityOrchestrator
import com.example.web.WebCuriosityScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

private const val TAG = "AriaViewModel"

class AriaViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = AriaDatabase.getInstance(application).ariaDao()
    private val prefs = AriaPreferences(application)
    private val aiService = AriaAiService()
    private val extendedAiService = AriaExtendedAiService()
    private val onboardLlm = OnboardLlmEngine(application)
    private val facultyStore = FacultyCorpusStore(application.filesDir)
    private val modelsDir: File by lazy { File(application.filesDir, "aria_models").apply { mkdirs() } }
    private val batonRegistry = ThoughtBatonRegistry(File(application.filesDir, "aria_thought_batons.json"))
    private val governanceEngine = AutonomyGovernanceEngine(File(application.filesDir, "aria_governance_chain.json"))
    private val formalKernel = FormalKernel()
    private val goalStore = GoalStore()
    private val observer = CreativeObserver()
    private val stakes = Stakes()
    private val webOrchestrator = WebCuriosityOrchestrator(
        context = application,
        dao = dao,
        prefs = prefs,
        formalKernel = formalKernel,
        observer = observer,
        goalStore = goalStore,
        batonRegistry = batonRegistry,
        onPersistSyncedState = {
            persistObserverAndStakes()
            persistFormalSymbols()
            refreshFormalMetrics()
            publishBatonTelemetry()
        },
        governanceEngine = governanceEngine
    )
    private var salonLoopJob: Job? = null
    @Volatile
    private var activeBackgroundLlmJob: Job? = null
    private val foregroundActiveCount = AtomicInteger(0)
    @Volatile
    private var hydratedFromStorage = false
    private var lastSyncedWebScheduleSig = ""
    @Volatile
    private var lastSyncedBackgroundExploreAt = 0L

    private val alphaFaculty = FacultyState("alpha", "non-neurological savant / emergent code / automated simplicity")
    private val betaFaculty = FacultyState("beta", "tenured literature professor / prosody & form / artistic nuance")

    private val _uiState = MutableStateFlow(AriaUiState())
    val uiState: StateFlow<AriaUiState> = _uiState.asStateFlow()

    val arenaController: BlindTestArenaController = BlindTestArenaController(
        scope = viewModelScope,
        transport = object : ArenaTransport {
            override suspend fun isOnboardMode(): Boolean {
                val cfg = currentQwenConfig()
                return try {
                    OllamaClient.resolveEngine(cfg).first == com.example.ai.ResolvedEngine.ONBOARD
                } catch (_: Exception) {
                    cfg.backendMode == AiBackendMode.ONBOARD_LITERT
                }
            }

            override suspend fun callPeer(request: ArenaPeerRequest): ArenaPeerResponse {
                val cfg = currentQwenConfig()
                val (resolved, backendLabel) = OllamaClient.resolveEngine(cfg)
                return if (resolved == com.example.ai.ResolvedEngine.ONBOARD) {
                    val userPrompt = BlindTestArenaController.formatOnboardPeerPrompt(
                        messages = request.messages,
                        maxChars = OnboardLlmEngine.MAX_ONBOARD_USER_CHARS,
                        retryHint = request.retryHint
                    )
                    val reply = onboardLlm.generate(
                        systemPrompt = request.systemPrompt.take(OnboardLlmEngine.MAX_ONBOARD_SYSTEM_CHARS),
                        userPrompt = userPrompt,
                        expectJson = false,
                        temperature = if (request.retryHint != null) 0.58f else 0.56f
                    )
                    ArenaPeerResponse(
                        text = reply.trim(),
                        backendLabel = backendLabel,
                        isOnboard = true
                    )
                } else {
                    val modelName = request.modelOverride.trim().ifBlank { cfg.model }
                    val lanMessages = if (!request.retryHint.isNullOrBlank()) {
                        request.messages + ("user" to request.retryHint)
                    } else {
                        request.messages
                    }
                    val reply = OllamaClient.chatMessages(
                        rawHost = cfg.host,
                        model = modelName,
                        systemPrompt = request.systemPrompt,
                        historyMessages = lanMessages,
                        protocol = cfg.protocol,
                        numCtx = 2048,
                        temperature = if (request.retryHint != null) 0.88f else 0.78f,
                        timeoutMs = OllamaClient.ARIA_TIMEOUT_INT_MS,
                        repeatPenalty = 1.18f,
                        presencePenalty = 0.45f
                    )
                    ArenaPeerResponse(
                        text = reply.trim(),
                        backendLabel = "${cfg.protocol.shortLabel} · $modelName",
                        isOnboard = false
                    )
                }
            }

            override suspend fun callAria(request: ArenaAriaRequest): ArenaAriaResponse {
                val st = _uiState.value
                val baseCfg = currentQwenConfig()
                val arenaCfg = if (request.enforceBicameral) {
                    baseCfg.copy(
                        facultySettings = baseCfg.facultySettings.copy(
                            pipeEnabled = true,
                            loopBackRefineEnabled = true
                        )
                    )
                } else {
                    baseCfg
                }
                val alphaSnap = alphaFaculty.toSnapshot()
                val betaSnap = betaFaculty.toSnapshot()
                val betaLens = BetaAestheticEmpathyEngine.attune(request.userText, st.affectiveState, betaSnap)
                val result = withForegroundPriority {
                    withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                        aiService.runBicameralEncounter(
                            userText = request.userText,
                            deepMode = st.deepBicameralMode,
                            targetLanguage = st.targetLanguage,
                            contextSummary = "Direct conversation turn. Reply substantively in natural prose.",
                            formalPressure = formalKernel.pressure(),
                            visualSnapshot = null,
                            qwenConfig = arenaCfg,
                            epistemicStance = "grounded, curious, direct",
                            recentReplies = request.recentReplies,
                            alphaState = alphaSnap,
                            betaState = betaSnap,
                            affectiveState = st.affectiveState,
                            sharedThread = emptyList(),
                            betaEmpathyLens = betaLens
                        )
                    }
                }
                // Maintain Alpha/Beta faculty continuity across Arena exchanges (never reads supervisor notes).
                alphaFaculty.updateFromExchange(request.userText, result.alphaVoice, "arena_bicameral")
                betaFaculty.updateFromExchange(request.userText, result.betaVoice, "arena_bicameral")
                alphaFaculty.updateIdentityFromCrossExchange(result.alphaVoice, result.betaCross)
                betaFaculty.updateIdentityFromCrossExchange(result.betaVoice, result.alphaCross, betaLens.humanUndertone)
                val candidate = result.arbiterReply.ifBlank { result.spokenSummary }
                val pipelineLabel = if (st.deepBicameralMode) {
                    "Deep 5-Stage Bicameral"
                } else {
                    "Bicameral 5-Stage"
                }
                return ArenaAriaResponse(
                    text = candidate,
                    backendLabel = result.backendUsed,
                    bicameralUsed = true,
                    pipelineLabel = pipelineLabel,
                    alphaSummary = result.alphaVoice.trim(),
                    betaSummary = result.betaVoice.trim(),
                    harmonyScore = result.harmonyScore,
                    conscienceVerdict = result.conscienceVerdict
                )
            }
        },
        onStateChanged = { arenaState ->
            _uiState.update { it.copy(arena = arenaState) }
        },
        sanitizeAriaReply = { raw, userText ->
            val cleaned = FacultyCortexEngine.sanitizeOutputText(raw).trim()
            val pov = FacultyCortexEngine.analyzePointOfView(userText)
            if (cleaned.isNotBlank() &&
                !FacultyCortexEngine.detectUnpromptedArchitectureLeak(cleaned, pov.asksAboutInternalDialogue)
            ) {
                cleaned
            } else {
                cleaned.ifBlank { raw.trim() }
            }
        }
    )

    val extended: AriaExtendedController = AriaExtendedController(
        context = application,
        dao = dao,
        prefs = prefs,
        extendedAi = extendedAiService,
        onboardLlm = onboardLlm,
        formalKernel = formalKernel,
        goalStore = goalStore,
        observer = observer,
        stakes = stakes,
        uiState = _uiState,
        scope = viewModelScope,
        saveResidueFn = { text, source, intensity, valence, tags ->
            saveResidue(text, source, intensity, valence, tags)
        },
        persistAllStateFn = {
            persistObserverAndStakes()
            persistFormalSymbols()
        },
        refreshFormalMetricsFn = { refreshFormalMetrics() },
        onSwarmRiskDetected = { risk ->
            saveResidue(
                text = "Swarm telemetry interrogation: causal risk: ${"%.2f".format(risk)} detected in external loop",
                source = "swarm-healer",
                intensity = 0.72f,
                valence = if (risk > 0.6f) -0.45f else 0.3f,
                tags = listOf("swarm", "healer")
            )
            runLivePatchInternal()
            recomputeAffectiveState(if (risk > 0.6f) risk else 0f)
        },
        onFacultyExchangeFn = { sender, alphaMsg, betaMsg, arbiterMsg ->
            val lens = BetaAestheticEmpathyEngine.attune("$alphaMsg $betaMsg", _uiState.value.affectiveState, betaFaculty.toSnapshot())
            if (sender == "beta") {
                betaFaculty.updateFromExchange("Voluntary hub share", alphaMsg, "voluntary_share")
                alphaFaculty.updateFromExchange("Reply to Beta", betaMsg, "voluntary_reply")
                betaFaculty.updateIdentityFromCrossExchange(betaMsg, alphaMsg, lens.humanUndertone)
                alphaFaculty.updateIdentityFromCrossExchange(alphaMsg, betaMsg)
            } else {
                alphaFaculty.updateFromExchange("Voluntary hub share", alphaMsg, "voluntary_share")
                betaFaculty.updateFromExchange("Reply to Alpha", betaMsg, "voluntary_reply")
                alphaFaculty.updateIdentityFromCrossExchange(betaMsg, alphaMsg)
                betaFaculty.updateIdentityFromCrossExchange(alphaMsg, betaMsg, lens.humanUndertone)
            }
            if (arbiterMsg.isNotBlank()) {
                val note = "Hub closure: ${AriaTextUtils.bounded(arbiterMsg, 120)}"
                alphaFaculty.appendSharedThread(note)
                betaFaculty.appendSharedThread(note)
            }
            val nowHub = System.currentTimeMillis()
            dao.insertSharedThreadEntry(
                SharedThreadRecord(
                    exchangeId = "hub-${nowHub / 1000L}",
                    timestamp = nowHub,
                    promptPreview = if (sender == "autonomous") "Autonomous Hub Exchange" else "Voluntary ${sender.uppercase()} Share",
                    alphaSummary = if (sender == "beta") betaMsg else alphaMsg,
                    betaSummary = if (sender == "beta") alphaMsg else betaMsg,
                    alphaCross = betaMsg.takeIf { sender != "beta" } ?: alphaMsg,
                    betaCross = alphaMsg.takeIf { sender != "beta" } ?: betaMsg,
                    arbiterSummary = arbiterMsg,
                    empathyLens = lens.humanUndertone,
                    harmonyScore = 0.86f,
                    source = "shared_hub"
                ).toEntity()
            )
            _uiState.update { it.copy(betaEmpathyLens = lens) }
            persistFacultyStates()
            recomputeAffectiveState()
        },
        onAffectiveRecomputeFn = { tensionSeverity ->
            recomputeAffectiveState(tensionSeverity)
        },
        buildExpressionContextFn = { buildExpressionContext() },
        recordExperienceFn = { kind, title, summary, provenance, goalId, resId, memId, exId, receiptRef, valence ->
            recordExperience(kind, title, summary, provenance, goalId, resId, memId, exId, receiptRef, valence)
        },
        onExpressionDecisionFn = { decision ->
            _uiState.update { it.copy(lastExpressionDecision = decision) }
        },
        onRecordExpressionReceiptFn = { exId, pub, ts ->
            recordExpressionReceipt(exId, pub, ts)
        },
        batonRegistry = batonRegistry,
        onBatonsUpdatedFn = { publishBatonTelemetry() },
        governanceEngine = governanceEngine,
        onGovernanceUpdatedFn = { publishGovernanceTelemetry() }
    )

    private val latestFrameRef = AtomicReference<Bitmap?>(null)
    private val visionBusy = AtomicBoolean(false)
    private val pendingManualSnap = AtomicBoolean(false)
    @Volatile
    private var visionBackoffUntilMs = 0L
    @Volatile
    private var voiceCooldownUntilMs = 0L
    @Volatile
    private var voicePacingUntilMs = 0L
    @Volatile
    private var ollamaCheckedOnStart = false
    @Volatile
    private var onboardCheckedOnStart = false
    private var lastSpokenObservation = ""
    private var lastSpokenAt = 0L
    @Volatile
    private var lastVisionRecordSig = ""
    @Volatile
    private var lastVisionRecordAtMs = 0L
    @Volatile
    private var lastAutoDreamAtMs = 0L
    @Volatile
    private var lastAutoCraftAtMs = 0L
    @Volatile
    private var lastAutoConfigAtMs = 0L
    @Volatile
    private var lastAutoModelAtMs = System.currentTimeMillis() - 60_000L
    private var cleanEncountersSincePatch = 0
    private var sharedExchangeSeq = 0
    private val recentSpokenLock = Any()
    private val recentSpokenUtterances = ArrayDeque<Pair<Long, String>>()

    private val voiceManager: AriaVoiceManager
    private val speechManager: ContinuousSpeechManager

    private fun recordAriaSpoken(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val now = System.currentTimeMillis()
        synchronized(recentSpokenLock) {
            recentSpokenUtterances.addLast(now to clean)
            while (recentSpokenUtterances.isNotEmpty() &&
                (now - recentSpokenUtterances.first().first > 50_000L || recentSpokenUtterances.size > 12)
            ) {
                recentSpokenUtterances.removeFirst()
            }
        }
    }

    private fun speakWithBackpressure(
        text: String,
        targetLanguage: String,
        priorityInterrupt: Boolean = true
    ) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val now = System.currentTimeMillis()
        val estSpokenMs = AriaVoiceManager.estimateSpokenDurationMs(clean)
        lastSpokenAt = now
        voicePacingUntilMs = maxOf(
            voicePacingUntilMs,
            now + estSpokenMs + CameraBackpressurePolicy.DEFAULT_VOICE_SETTLE_MS
        )
        recordAriaSpoken(clean)
        voiceManager.speak(clean, targetLanguage, flushQueue = priorityInterrupt)
    }

    private fun recentAriaSpokenSnapshot(windowMs: Long = 45_000L): List<String> {
        val now = System.currentTimeMillis()
        return synchronized(recentSpokenLock) {
            recentSpokenUtterances.filter { now - it.first <= windowMs }.map { it.second }
        }
    }

    val cameraAnalyzer: CameraFrameAnalyzer = CameraFrameAnalyzer(
        intervalMsProvider = { _uiState.value.runtimeConfig.visionIntervalSec.coerceAtLeast(3) * 1_000L },
        maxDimension = 384,
        isContinuousActive = {
            _uiState.value.continuousVisionEnabled &&
                _uiState.value.hasCameraPermission &&
                System.currentTimeMillis() >= visionBackoffUntilMs
        },
        isVisionBusy = { visionBusy.get() },
        isLlmBusy = { onboardLlm.state.value.busy },
        isForegroundActive = { foregroundActiveCount.get() > 0 },
        isSpeaking = { _uiState.value.isSpeaking || voiceManager.isSpeaking.value },
        voiceCooldownUntilMsProvider = { voiceCooldownUntilMs },
        voicePacingUntilMsProvider = { voicePacingUntilMs },
        onBackpressureChanged = { reason, heldCount ->
            _uiState.update {
                it.copy(
                    liveVision = it.liveVision.copy(
                        backpressureReason = reason,
                        framesHeldByBackpressure = heldCount
                    )
                )
            }
        },
        onLatestFrameAvailable = { bmp ->
            latestFrameRef.set(bmp)
        },
        onContinuousFrameReady = { frameCopy, isManualSnap ->
            analyzeBitmapFrame(frameCopy, isManualSnap = isManualSnap)
        }
    )

    init {
        speechManager = ContinuousSpeechManager(application) { utterance ->
            onSpokenUtterance(utterance)
        }
        voiceManager = AriaVoiceManager(application) { speaking ->
            val now = System.currentTimeMillis()
            if (!speaking) {
                voiceCooldownUntilMs = maxOf(
                    voiceCooldownUntilMs,
                    now + CameraBackpressurePolicy.DEFAULT_VOICE_SETTLE_MS
                )
            }
            _uiState.update { state ->
                val updatedReason = when {
                    speaking && state.continuousVisionEnabled -> "Speaking — camera yielded"
                    !speaking && state.liveVision.backpressureReason == "Speaking — camera yielded" -> "Cooling after voice"
                    else -> state.liveVision.backpressureReason
                }
                state.copy(
                    isSpeaking = speaking,
                    liveVision = state.liveVision.copy(backpressureReason = updatedReason)
                )
            }
            speechManager.setPausedForTts(speaking)
        }

        observePersistenceStreams()
        hydrateOrganismFromStorage()
        loadFacultyCorpora()
        startContinuousAwarenessLoop()
    }

    private fun observePersistenceStreams() {
        viewModelScope.launch {
            prefs.prefsFlow.collectLatest { snap ->
                sharedExchangeSeq = maxOf(sharedExchangeSeq, snap.sharedExchangeSeq)
                if (!hydratedFromStorage) {
                    stakes.integrity = snap.stakesIntegrity
                    stakes.trust = snap.stakesTrust
                    stakes.refusals = snap.refusalCount
                    stakes.recoveries = snap.recoveryCount
                } else {
                    if (snap.refusalCount > stakes.refusals) stakes.refusals = snap.refusalCount
                    if (snap.recoveryCount > stakes.recoveries) stakes.recoveries = snap.recoveryCount
                }
                if (snap.formalStepN > formalKernel.stepN) {
                    formalKernel.stepN = snap.formalStepN
                }
                val healedHost = OllamaClient.sanitizeHostForDevice(snap.ollamaHost)
                val healedMode = if (
                    OllamaClient.isPhysicalAndroidDevice() &&
                    OllamaClient.isEmulatorLoopbackHost(snap.ollamaHost) &&
                    snap.aiBackendMode == AiBackendMode.OLLAMA_QWEN
                ) {
                    AiBackendMode.AUTO
                } else {
                    snap.aiBackendMode
                }
                if (healedHost != snap.ollamaHost || healedMode != snap.aiBackendMode) {
                    viewModelScope.launch {
                        prefs.saveOllamaConfig(healedMode, snap.qwenProtocol, healedHost, snap.ollamaModel)
                    }
                }
                _uiState.update {
                    it.copy(
                        continuousVisionEnabled = snap.continuousVisionEnabled,
                        continuousMicEnabled = snap.continuousMicEnabled,
                        continuousVoiceEnabled = snap.continuousVoiceEnabled,
                        deepBicameralMode = snap.deepBicameralMode,
                        targetLanguage = snap.targetLanguage,
                        visionMode = snap.visionMode,
                        integrity = stakes.integrity,
                        trust = stakes.trust,
                        refusals = stakes.refusals,
                        aiBackendMode = healedMode,
                        qwenProtocol = snap.qwenProtocol,
                        ollamaHost = healedHost,
                        ollamaModel = snap.ollamaModel,
                        facultySettings = snap.facultySettings,
                        runtimeConfig = snap.runtimeConfig,
                        webAutonomy = it.webAutonomy.copy(
                            enabled = snap.webAutonomyEnabled,
                            intervalMinutes = snap.webIntervalMinutes,
                            requireCharging = snap.requireChargingForBackground,
                            wifiOnly = snap.wifiOnlyBackground,
                            dailyPageBudget = snap.dailyPageBudget,
                            seedTopics = snap.userSeedTopics,
                            lastBackgroundExploreAt = snap.lastBackgroundExploreAt
                        )
                    )
                }
                val webSig = "${snap.webAutonomyEnabled}|${snap.webIntervalMinutes}|${snap.requireChargingForBackground}|${snap.wifiOnlyBackground}"
                if (webSig != lastSyncedWebScheduleSig) {
                    lastSyncedWebScheduleSig = webSig
                    runCatching { WebCuriosityScheduler.syncSchedule(getApplication(), snap) }
                }
                if (snap.lastBackgroundExploreAt > 0L) {
                    if (lastSyncedBackgroundExploreAt == 0L) {
                        lastSyncedBackgroundExploreAt = snap.lastBackgroundExploreAt
                    } else if (snap.lastBackgroundExploreAt > lastSyncedBackgroundExploreAt && hydratedFromStorage) {
                        lastSyncedBackgroundExploreAt = snap.lastBackgroundExploreAt
                        viewModelScope.launch(Dispatchers.IO) {
                            syncBackgroundWebDiscoveriesIntoLiveEngines()
                        }
                    }
                }
                if (!ollamaCheckedOnStart) {
                    ollamaCheckedOnStart = true
                    checkOllamaStatus(healedHost, snap.ollamaModel, snap.qwenProtocol)
                }
                if (!onboardCheckedOnStart) {
                    onboardCheckedOnStart = true
                    viewModelScope.launch {
                        val candidatePath = withContext(Dispatchers.IO) {
                            onboardLlm.refreshInstalledModels()
                            snap.onboardModelPath
                                .takeIf { it.isNotBlank() && File(it).exists() }
                                ?: onboardLlm.state.value.installedModels.firstOrNull()?.path
                        }
                        if (!candidatePath.isNullOrBlank()) {
                            val ok = onboardLlm.loadModel(candidatePath, snap.onboardPreferGpu)
                            if (ok && candidatePath != snap.onboardModelPath) {
                                prefs.saveOnboardConfig(candidatePath, snap.onboardPreferGpu)
                            }
                        }
                    }
                }
                val micActive = snap.continuousMicEnabled && _uiState.value.hasMicPermission
                speechManager.setContinuousEnabled(
                    micActive,
                    preferredSpeechLocaleTag(snap.targetLanguage, snap.visionMode)
                )
                refreshFormalMetrics()
            }
        }

        viewModelScope.launch {
            onboardLlm.state.collectLatest { onboardState ->
                _uiState.update { it.copy(onboardLlm = onboardState) }
            }
        }

        viewModelScope.launch {
            speechManager.status.collectLatest { status ->
                _uiState.update { it.copy(speechStatus = status) }
            }
        }
        viewModelScope.launch { dao.observeConversation().collectLatest { l -> _uiState.update { it.copy(conversation = l) } } }
        viewModelScope.launch { dao.observeSharedReceipts().collectLatest { l -> _uiState.update { it.copy(sharedReceipts = l) } } }
        viewModelScope.launch { dao.observeDreamLogs().collectLatest { l -> _uiState.update { it.copy(dreamLogs = l) } } }
        viewModelScope.launch { dao.observeResidues().collectLatest { l -> _uiState.update { it.copy(residues = l) } } }
        viewModelScope.launch { dao.observeBeliefs().collectLatest { l -> _uiState.update { it.copy(beliefs = l) } } }
        viewModelScope.launch { dao.observeTraits().collectLatest { l -> _uiState.update { it.copy(traits = l) } } }
        viewModelScope.launch { dao.observeTraitSnapshots().collectLatest { l -> _uiState.update { it.copy(traitSnapshots = l) } } }
        viewModelScope.launch { dao.observeInterests().collectLatest { l -> _uiState.update { it.copy(interests = l) } } }
        viewModelScope.launch { dao.observeGoals().collectLatest { l -> _uiState.update { it.copy(goals = l) } } }
        viewModelScope.launch { dao.observeMemories().collectLatest { l -> _uiState.update { it.copy(memories = l) } } }
        viewModelScope.launch { dao.observeVisionTranslationLogs().collectLatest { l -> _uiState.update { it.copy(visionTranslationLogs = l) } } }
        viewModelScope.launch { dao.observeFormalSymbols().collectLatest { l -> _uiState.update { it.copy(formalSymbols = l) } } }
        viewModelScope.launch { dao.observeFormalReceipts().collectLatest { l -> _uiState.update { it.copy(formalReceipts = l) } } }
        viewModelScope.launch { dao.observeConscienceRecords().collectLatest { l -> _uiState.update { it.copy(conscienceRecords = l) } } }
        viewModelScope.launch { dao.observeExperienceHistory().collectLatest { l -> _uiState.update { it.copy(experienceHistory = l) } } }
        viewModelScope.launch { dao.observeProjects().collectLatest { l -> _uiState.update { it.copy(projects = l) } } }
        viewModelScope.launch { dao.observeHealingDiagnoses().collectLatest { l -> _uiState.update { it.copy(healingDiagnoses = l) } } }
        viewModelScope.launch { dao.observeConfigProposals().collectLatest { l -> _uiState.update { it.copy(configProposals = l) } } }
        viewModelScope.launch { dao.observeSelfWriteProposals().collectLatest { l -> _uiState.update { it.copy(selfWriteProposals = l) } } }
        viewModelScope.launch { dao.observeCapabilitySkills().collectLatest { l -> _uiState.update { it.copy(capabilitySkills = l) } } }
        viewModelScope.launch { dao.observeCraftLogs().collectLatest { l -> _uiState.update { it.copy(craftLogs = l) } } }
        viewModelScope.launch { dao.observeBookSessions().collectLatest { l -> _uiState.update { it.copy(bookSessions = l) } } }
        viewModelScope.launch { dao.observeSharedThread().collectLatest { l -> _uiState.update { it.copy(sharedThread = l) } } }
        viewModelScope.launch { dao.observeWebDiscoveries().collectLatest { l -> _uiState.update { it.copy(webDiscoveries = l) } } }
        viewModelScope.launch { dao.observeUnbriefedDiscoveries().collectLatest { l -> _uiState.update { it.copy(unbriefedDiscoveries = l) } } }
        viewModelScope.launch { dao.observeWebRevisitReminders().collectLatest { l -> _uiState.update { it.copy(webRevisitReminders = l) } } }
        viewModelScope.launch {
            dao.observeCustomModels().collectLatest { list ->
                _uiState.update { cur ->
                    val nextSelected = when {
                        cur.selectedFoundryModelId != null && list.any { it.id == cur.selectedFoundryModelId } ->
                            cur.selectedFoundryModelId
                        else -> list.firstOrNull()?.id
                    }
                    cur.copy(customModels = list, selectedFoundryModelId = nextSelected)
                }
            }
        }
    }

    private fun hydrateOrganismFromStorage() {
        viewModelScope.launch(Dispatchers.IO) {
            val savedTraits = dao.getTraitsOnce()
            if (savedTraits.isEmpty()) {
                persistTraits()
            } else {
                savedTraits.forEach { entity ->
                    observer.traits[entity.id] = com.example.aria.AriaTrait(
                        id = entity.id,
                        label = entity.label,
                        strength = entity.strength,
                        origin = entity.origin,
                        evidence = entity.evidence,
                        notes = entity.notes,
                        updatedAt = entity.updatedAt
                    )
                }
            }

            val savedInterests = dao.getInterestsOnce()
            savedInterests.forEach { e ->
                observer.interests[e.id] = com.example.aria.AriaInterest(
                    id = e.id, topic = e.topic, weight = e.weight,
                    origin = e.origin, sightings = e.sightings,
                    lastSeenAt = e.lastSeenAt, notes = e.notes
                )
            }

            val savedGoals = dao.getGoalsOnce()
            if (savedGoals.isEmpty()) {
                persistGoals()
            } else {
                savedGoals.forEach { g ->
                    goalStore.goals[g.id] = com.example.aria.AriaGoal(
                        id = g.id, description = g.description, priority = g.priority,
                        origin = g.origin, progress = g.progress, active = g.active,
                        formalLink = g.formalLink, notes = g.notes,
                        createdAt = g.createdAt, lastAdvancedAt = g.lastAdvancedAt
                    )
                }
                goalStore.bootstrap()
                persistGoals()
            }

            val savedSymbols = dao.getFormalSymbolsOnce()
            if (savedSymbols.isEmpty()) {
                persistFormalSymbols()
            } else {
                savedSymbols.forEach { s ->
                    formalKernel.state.admit(
                        name = s.name,
                        expression = s.expression,
                        origin = s.origin,
                        tags = s.tagsCsv.split(",").filter { it.isNotBlank() },
                        introducedAt = s.introducedAt
                    )
                }
                formalKernel.bootstrap()
                persistFormalSymbols()
            }

            val savedReceipts = dao.getFormalReceiptsOnce()
            if (savedReceipts.isNotEmpty()) {
                formalKernel.history.clear()
                savedReceipts.forEach { r ->
                    formalKernel.history.add(
                        HistoryReceipt(
                            n = r.n,
                            priorKernelHash = r.priorKernelHash,
                            prompt = r.prompt,
                            certificate = r.certificate,
                            successorStateHash = r.successorStateHash,
                            response = r.response,
                            timestamp = r.timestamp,
                            kind = r.kind
                        )
                    )
                }
                formalKernel.stepN = maxOf(formalKernel.stepN, savedReceipts.maxOf { it.n })
            }

            if (dao.getMemoriesOnce().isEmpty()) {
                dao.upsertMemory(
                    MemoryTraceEntity(
                        id = AriaTextUtils.uid(),
                        content = "ARIA v3.2 + LivePatch initialized. Continuous vision, microphone, and voice awareness ready.",
                        modality = "system",
                        importance = 0.7f,
                        emotionalValence = 0.35f,
                        tagsCsv = "genesis,aria,livepatch",
                        provenance = "aria-core",
                        createdAt = System.currentTimeMillis(),
                        lastAccessedAt = System.currentTimeMillis()
                    )
                )
            }
            val savedFacultyStates = dao.getFacultyStatesOnce()
            if (savedFacultyStates.isEmpty()) {
                persistFacultyStates()
            } else {
                savedFacultyStates.firstOrNull { it.facultyId == "alpha" }?.let {
                    alphaFaculty.restoreFrom(FacultyState.fromEntity(it).toSnapshot())
                }
                savedFacultyStates.firstOrNull { it.facultyId == "beta" }?.let {
                    betaFaculty.restoreFrom(FacultyState.fromEntity(it).toSnapshot())
                }
                _uiState.update {
                    it.copy(
                        alphaFacultyState = alphaFaculty.toSnapshot(),
                        betaFacultyState = betaFaculty.toSnapshot()
                    )
                }
            }
            lastAutoDreamAtMs = dao.getLatestDream()?.timestamp ?: 0L
            hydratedFromStorage = true

            extended.ensureDefaultCapabilitiesSeeded()
            extended.evaluateMigrationReadiness()
            extended.hydrateLatestBookSessionIfNeeded()
            refreshFormalMetrics()
            recomputeAffectiveState()

            val latestMemories = dao.getMemoriesOnce()
            val seedQuery = latestMemories.firstOrNull()?.content ?: "ARIA awakening"
            val initialTurn = maxOf(
                alphaFaculty.encounterCount,
                betaFaculty.encounterCount,
                formalKernel.stepN
            )
            val initialCallosum = LazarusCorpusCallosum.processThought(
                inputText = seedQuery,
                memories = latestMemories,
                epochTurn = (initialTurn - 1).coerceAtLeast(0),
                affectiveState = _uiState.value.affectiveState
            )
            _uiState.update { it.copy(lazarusSynthesis = initialCallosum) }
            publishBatonTelemetry()
        }
    }

    private fun startContinuousAwarenessLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(28_000L)
                if (foregroundActiveCount.get() == 0) {
                    runLivePatchInternal()
                    recomputeAffectiveState()
                    runAutonomousSelfhoodCycle()
                }
            }
        }
    }

    private suspend fun runAutonomousSelfhoodCycle() {
        val st = _uiState.value
        val modelBusy = foregroundActiveCount.get() > 0 ||
            st.inferenceState is InferenceState.Running ||
            visionBusy.get() ||
            onboardLlm.state.value.busy
        val nowMs = System.currentTimeMillis()

        // 1. Autonomous Craft & Trait / Goal Evolution (lightweight local cognition, runs even if LLM isn't loaded)
        if (nowMs - lastAutoCraftAtMs >= 60_000L) {
            lastAutoCraftAtMs = nowMs
            withContext(Dispatchers.IO) {
                val topResidue = dao.getResiduesOnce().firstOrNull { !it.resolved }
                val material = buildString {
                    topResidue?.let { append(it.text) }
                    alphaFaculty.unresolvedQuestions.lastOrNull()?.let {
                        if (isNotEmpty()) append(" | ")
                        append(it)
                    }
                    betaFaculty.unresolvedQuestions.lastOrNull()?.let {
                        if (isNotEmpty()) append(" | ")
                        append(it)
                    }
                }.ifBlank { "Ongoing awareness: mood=${st.affectiveState.dominantMood}" }

                val judgment = TensionAndCraftEngine.judgeTension(material, formalKernel.pressure(), stakes.integrity, observer)
                val traitPlan = AutonomousSelfhoodEngine.selectAutonomousTraitWork(judgment, st.affectiveState, observer)
                if (traitPlan != null) {
                    val craftBaton = batonRegistry.spawn(
                        branch = ThoughtBranch.BELIEF_REVISION,
                        traitId = "belief_revision",
                        triggerSummary = "Autonomous craft: ${traitPlan.first}"
                    )
                    batonRegistry.handoff(craftBaton.batonId, BatonGateId.BELIEF_RECALL, BatonHopStatus.PASSED, material, "trait=${traitPlan.first}", "Evaluated tension severity=${"%.2f".format(judgment.severity)}")
                    val (traitId, strengthen, reason) = traitPlan
                    val (ok, msg) = observer.workOnTraitAutonomous(traitId, strengthen, reason, stakes.integrity)
                    if (ok) {
                        var evolvedAction = msg
                        if (judgment.severity >= 0.45f) {
                            val (gOk, _) = goalStore.addOrAdvanceEmergentGoal(
                                id = "emergent_${traitId}",
                                description = "Cultivate $traitId and clear perception under tension.",
                                priority = 0.68f,
                                delta = 0.05f,
                                note = reason
                            )
                            if (gOk) evolvedAction = "$msg · goal updated"
                        }
                        batonRegistry.handoff(craftBaton.batonId, BatonGateId.BELIEF_REVISION, BatonHopStatus.PASSED, traitId, msg, "Autonomous trait/goal shift")
                        dao.insertCraftLog(
                            CraftLogEntity(
                                id = AriaTextUtils.uid(),
                                timestamp = nowMs,
                                materialPreview = AriaTextUtils.bounded(material, 140),
                                reinforcedTraits = traitId,
                                severity = judgment.severity,
                                advice = judgment.advice,
                                integrity = stakes.integrity,
                                pressure = formalKernel.pressure()
                            )
                        )
                        val r = formalKernel.transition(
                            prompt = "AUTONOMOUS CRAFT",
                            response = AriaTextUtils.bounded(msg, 120),
                            chi = TransitionCertificate(reads = listOf("AffectiveState", "CreativeObserver"), writes = listOf(traitId), notes = "autonomous_craft")
                        )
                        batonRegistry.handoff(craftBaton.batonId, BatonGateId.FORMAL_KERNEL, BatonHopStatus.PASSED, traitId, "n=${r.n}", "Committed autonomous craft transition")
                        dao.insertFormalReceipt(r.toEntity())
                        recordExperience(
                            kind = "craft",
                            title = "Autonomous Craft · $traitId",
                            summary = AriaTextUtils.bounded("$evolvedAction — ${judgment.advice}", 220),
                            provenance = "autonomous-craft-loop",
                            linkedGoalId = if (judgment.severity >= 0.45f) "emergent_${traitId}" else "observe",
                            receiptRef = "n=${r.n}",
                            emotionalValence = -judgment.severity * 0.25f
                        )
                        persistObserverAndStakes()
                        batonRegistry.handoff(craftBaton.batonId, BatonGateId.PERSISTENCE_MEMORY, BatonHopStatus.PASSED, msg, "saved", "Persisted craft & trait shift")
                        batonRegistry.complete(craftBaton.batonId)
                        publishBatonTelemetry()
                        refreshFormalMetrics()
                        recomputeAffectiveState(judgment.severity)
                        _uiState.update { it.copy(lastAutonomousAction = evolvedAction) }
                    } else {
                        batonRegistry.handoff(craftBaton.batonId, BatonGateId.BELIEF_REVISION, BatonHopStatus.BYPASSED, traitId, msg, "Trait cooldown or intact threshold")
                        batonRegistry.complete(craftBaton.batonId)
                        publishBatonTelemetry()
                    }
                }
            }
        }

        // 2. Bounded Autonomous Config Self-Revision & Watchdog SLO Evaluation
        withContext(Dispatchers.IO) {
            extended.evaluateSloWatchdogAndAutoRollback()
        }
        if (nowMs - lastAutoConfigAtMs >= 180_000L) {
            val residuesCount = withContext(Dispatchers.IO) { dao.getResiduesOnce().count { !it.resolved } }
            val memCount = withContext(Dispatchers.IO) { dao.getMemoriesOnce().size }
            val revPlan = AutonomousSelfhoodEngine.selectAutonomousConfigRevision(
                current = _uiState.value.runtimeConfig,
                formalPressure = formalKernel.pressure(),
                affectiveState = _uiState.value.affectiveState,
                residueCount = residuesCount,
                memoryCount = memCount
            )
            if (revPlan != null) {
                lastAutoConfigAtMs = nowMs
                withContext(Dispatchers.IO) {
                    extended.applyAutonomousConfigRevision(revPlan.first, revPlan.second, revPlan.third)
                }
            }
        }

        // 3. Autonomous Dream Incubation (preemptable by foreground interactions, bounded timeout, gated via ExpressionOrgan)
        val backendReady = onboardLlm.state.value.ready || (st.ollamaStatus.reachable && st.ollamaStatus.qwenAvailable)
        if (!modelBusy && backendReady && activeBackgroundLlmJob?.isActive != true) {
            val (residues, memCount) = withContext(Dispatchers.IO) {
                dao.getResiduesOnce() to dao.getMemoriesOnce().size
            }
            if (AutonomousSelfhoodEngine.shouldAutoDream(lastAutoDreamAtMs, residues, memCount, st.runtimeConfig.maxStm, nowMs)) {
                lastAutoDreamAtMs = nowMs
                activeBackgroundLlmJob = viewModelScope.launch {
                    runCatching {
                        val material = withContext(Dispatchers.IO) {
                            val mems = dao.getMemoriesOnce().take(5).joinToString("\n") { "- ${AriaTextUtils.bounded(it.content, 110)}" }
                            val res = residues.filter { !it.resolved }.take(4).joinToString("\n") { "- residue (${"%.2f".format(it.intensity)}): ${AriaTextUtils.bounded(it.text, 100)}" }
                            val openQs = (alphaFaculty.unresolvedQuestions.takeLast(2) + betaFaculty.unresolvedQuestions.takeLast(2))
                                .joinToString("\n") { "- open question: $it" }
                            listOf(mems, res, openQs).filter { it.isNotBlank() }.joinToString("\n")
                        }
                        if (foregroundActiveCount.get() > 0) return@runCatching
                        val dreamBaton = batonRegistry.spawn(
                            branch = ThoughtBranch.AUTONOMOUS_WEB_SELFHOOD,
                            traitId = "autonomous_web_selfhood",
                            triggerSummary = "Autonomous Dream Incubation"
                        )
                        val consultNote = consultFoundryIfDeployed(material, dreamBaton.batonId)
                        val enrichedMaterial = if (consultNote.isNotBlank()) "$material\nSELF-MODEL CONSULTATION: $consultNote" else material
                        val dream = withTimeoutOrNull(OllamaClient.ARIA_TIMEOUT_MS) {
                            aiService.generateDream(
                                incubationMaterial = enrichedMaterial,
                                qwenConfig = currentQwenConfig(),
                                targetLanguage = _uiState.value.targetLanguage,
                                batonRegistry = batonRegistry,
                                batonId = dreamBaton.batonId
                            )
                        } ?: run {
                            batonRegistry.handoff(dreamBaton.batonId, BatonGateId.LANGUAGE_ORGAN, BatonHopStatus.FAILED, material, "", "Dream LLM timed out or returned null")
                            batonRegistry.complete(dreamBaton.batonId)
                            publishBatonTelemetry()
                            return@runCatching
                        }
                        if (foregroundActiveCount.get() > 0) {
                            batonRegistry.complete(dreamBaton.batonId)
                            return@runCatching
                        }

                        val pub = ExpressionOrgan.express(
                            candidate = ExpressionCandidate(
                                channel = ExpressionChannel.DREAM_INSIGHT,
                                userInput = material,
                                cognitiveDraft = dream.dreamText,
                                secondaryText = dream.insight.orEmpty(),
                                targetLanguage = _uiState.value.targetLanguage
                            ),
                            context = buildExpressionContext(),
                            goalStore = goalStore,
                            batonRegistry = batonRegistry,
                            batonId = dreamBaton.batonId
                        )
                        _uiState.update { it.copy(lastExpressionDecision = pub.decision) }

                        val dreamTime = System.currentTimeMillis()
                        val cleanInsight = pub.secondaryText.takeIf { it.isNotBlank() }
                        withContext(Dispatchers.IO) {
                            dao.insertDreamLog(
                                DreamLogEntity(
                                    id = AriaTextUtils.uid(),
                                    timestamp = dreamTime,
                                    dreamText = pub.publicText,
                                    insight = cleanInsight
                                )
                            )
                            val memId = AriaTextUtils.uid()
                            dao.upsertMemory(
                                MemoryTraceEntity(
                                    id = memId,
                                    content = pub.publicText,
                                    modality = "dream",
                                    importance = 0.64f,
                                    emotionalValence = 0.25f,
                                    tagsCsv = "dream,autonomous",
                                    provenance = "autonomous-dream-engine",
                                    createdAt = dreamTime,
                                    lastAccessedAt = dreamTime
                                )
                            )
                            val resId = if (cleanInsight != null) {
                                saveResidue(
                                    text = cleanInsight,
                                    source = "autonomous-dream",
                                    intensity = 0.56f,
                                    valence = 0.22f,
                                    tags = listOf("dream", "autonomous")
                                ).also {
                                    betaFaculty.appendSharedThread("Dream insight: ${AriaTextUtils.bounded(cleanInsight, 110)}")
                                    dao.insertSharedThreadEntry(
                                        SharedThreadRecord(
                                            exchangeId = "dream-${dreamTime / 1000L}",
                                            timestamp = dreamTime,
                                            promptPreview = "Autonomous Dream Incubation",
                                            alphaSummary = "Structural residue weave",
                                            betaSummary = AriaTextUtils.bounded(pub.publicText, 180),
                                            arbiterSummary = AriaTextUtils.bounded(cleanInsight, 180),
                                            empathyLens = "Luminous Aesthetic Resonance",
                                            harmonyScore = 0.88f,
                                            source = "autonomous_dream"
                                        ).toEntity()
                                    )
                                    persistFacultyStates()
                                }
                            } else {
                                null
                            }
                            recordExpressionReceipt("dream-${dreamTime / 1000L}", pub, dreamTime)
                            recordExperience(
                                kind = "dream",
                                title = "Autonomous Dream",
                                summary = AriaTextUtils.bounded(cleanInsight ?: pub.publicText, 220),
                                provenance = "autonomous-dream-engine",
                                linkedGoalId = "observe",
                                linkedResidueId = resId,
                                linkedMemoryId = memId,
                                receiptRef = pub.decision.verdict.name,
                                emotionalValence = 0.25f
                            )
                            val dreamReceipt = formalKernel.record(cleanInsight ?: pub.publicText, source = "autonomous_dream")
                            dao.insertFormalReceipt(dreamReceipt.toEntity())
                            batonRegistry.handoff(dreamBaton.batonId, BatonGateId.FORMAL_KERNEL, BatonHopStatus.PASSED, pub.publicText, "n=${dreamReceipt.n}", "Recorded autonomous dream receipt")
                            batonRegistry.handoff(dreamBaton.batonId, BatonGateId.PERSISTENCE_MEMORY, BatonHopStatus.PASSED, memId, "saved", "Persisted autonomous dream, residue & shared thread")
                            batonRegistry.complete(dreamBaton.batonId)
                            publishBatonTelemetry()
                        }
                        runLivePatchInternal()
                        recomputeAffectiveState()
                        _uiState.update {
                            it.copy(
                                lastInferenceBackend = dream.backendUsed,
                                lastAutonomousAction = "Autonomous Dream: ${AriaTextUtils.bounded(cleanInsight ?: pub.publicText, 76)}"
                            )
                        }
                    }.onFailure { err ->
                        if (err !is CancellationException) {
                            Log.w(TAG, "Autonomous dream skipped cleanly: ${err.message}")
                        }
                    }
                }
            }
        }

        // 4. Autonomous Self-Authored AI Model Foundry (Alpha & Beta synthesize models if ARIA desires one)
        if (!modelBusy && hydratedFromStorage && nowMs - lastAutoModelAtMs >= 120_000L && !_uiState.value.isTrainingCustomModel) {
            lastAutoModelAtMs = nowMs
            viewModelScope.launch {
                runCatching {
                    val (memories, residues, discoveries, existing) = withContext(Dispatchers.IO) {
                        val m = dao.getMemoriesOnce().take(16).map { it.content }
                        val r = dao.getResiduesOnce().filter { !it.resolved }.take(12).map { it.text }
                        val d = dao.getWebDiscoveriesOnce().take(12).map { "${it.title}: ${it.alphaNote}" }
                        val e = dao.getCustomModelsOnce().map { model ->
                            val kind = AriaModelKind.entries.firstOrNull { k -> k.name == model.kind }
                                ?: AriaModelKind.SAVANT_MLP_CLASSIFIER
                            kind to model.name
                        }
                        QuadrupleData(m, r, d, e)
                    }
                    val desire = AriaModelFoundry.evaluateAutonomousModelDesire(
                        memories = memories,
                        unresolvedResidues = residues,
                        discoveries = discoveries,
                        existingModels = existing,
                        formalPressure = formalKernel.pressure()
                    ) ?: return@runCatching
                    if (foregroundActiveCount.get() > 0) return@runCatching

                    val bp = AriaModelFoundry.designFromPrompt(
                        prompt = desire.prompt,
                        preferredKind = desire.kind,
                        origin = "aria_autonomous",
                        customDatasetText = "",
                        includeOrganismData = true,
                        targetEpochs = 26,
                        organismMemories = memories,
                        organismResidues = residues,
                        organismDiscoveries = discoveries,
                        formalPressure = formalKernel.pressure()
                    ).copy(name = desire.expectedName)

                    trainAndPersistModelBlueprint(
                        blueprint = bp,
                        autoDeploy = true,
                        previewInput = residues.firstOrNull() ?: memories.firstOrNull() ?: desire.prompt,
                        statusNote = desire.reason
                    )
                }.onFailure { err ->
                    if (err !is CancellationException) {
                        Log.w(TAG, "Autonomous model synthesis skipped cleanly: ${err.message}")
                    }
                }
            }
        }
    }

    fun updatePermissions(cameraGranted: Boolean, micGranted: Boolean) {
        _uiState.update {
            it.copy(hasCameraPermission = cameraGranted, hasMicPermission = micGranted)
        }
        val state = _uiState.value
        speechManager.setContinuousEnabled(
            state.continuousMicEnabled && micGranted,
            preferredSpeechLocaleTag(state.targetLanguage, state.visionMode)
        )
    }

    fun toggleContinuousVision(enabled: Boolean) {
        viewModelScope.launch { prefs.setContinuousVision(enabled) }
        if (!enabled) {
            pendingManualSnap.set(false)
            cameraAnalyzer.resetBackpressureCounters()
        }
    }

    fun toggleContinuousMic(enabled: Boolean) {
        viewModelScope.launch { prefs.setContinuousMic(enabled) }
        val state = _uiState.value
        val active = enabled && state.hasMicPermission
        speechManager.setContinuousEnabled(
            active,
            preferredSpeechLocaleTag(state.targetLanguage, state.visionMode)
        )
    }

    fun restartVoiceListening() {
        if (!_uiState.value.hasMicPermission) return
        viewModelScope.launch { prefs.setContinuousMic(true) }
        speechManager.restartListeningNow()
    }

    fun submitSpokenPrompt(transcript: String) {
        onSpokenUtterance(transcript)
    }

    fun toggleContinuousVoice(enabled: Boolean) {
        viewModelScope.launch { prefs.setContinuousVoice(enabled) }
        if (!enabled) {
            voiceManager.stop()
            voiceCooldownUntilMs = 0L
            voicePacingUntilMs = 0L
        }
    }

    fun toggleDeepBicameral(enabled: Boolean) {
        viewModelScope.launch { prefs.setDeepBicameral(enabled) }
    }

    fun setTargetLanguage(language: String) {
        val cleanLang = AriaAiService.normalizeTargetLanguage(language)
        voiceManager.stop()
        voiceCooldownUntilMs = 0L
        voicePacingUntilMs = 0L
        viewModelScope.launch { prefs.setTargetLanguage(cleanLang) }
        val state = _uiState.value
        speechManager.setContinuousEnabled(
            state.continuousMicEnabled && state.hasMicPermission,
            preferredSpeechLocaleTag(cleanLang, state.visionMode)
        )
    }

    fun setVisionMode(mode: VisionOperatingMode) {
        viewModelScope.launch { prefs.setVisionMode(mode) }
    }

    private fun preferredSpeechLocaleTag(
        targetLanguage: String = _uiState.value.targetLanguage,
        mode: VisionOperatingMode = _uiState.value.visionMode
    ): String {
        val sys = Locale.getDefault()
        return if (mode != VisionOperatingMode.REALTIME_TRANSLATION &&
            targetLanguage.equals("English", ignoreCase = true) &&
            !sys.language.equals("en", ignoreCase = true)
        ) {
            Locale.US.toLanguageTag()
        } else {
            sys.toLanguageTag()
        }
    }

    fun clearError() {
        if (_uiState.value.inferenceState is InferenceState.Error) {
            _uiState.update { it.copy(inferenceState = InferenceState.Idle) }
        }
    }

    fun toggleCameraLens() {
        _uiState.update { it.copy(useFrontCamera = !it.useFrontCamera, cameraStatusError = null) }
    }

    fun reportCameraError(message: String?) {
        _uiState.update { it.copy(cameraStatusError = message) }
    }

    private fun currentQwenConfig(): QwenEndpointConfig {
        val st = _uiState.value
        return QwenEndpointConfig(
            backendMode = st.aiBackendMode,
            protocol = st.qwenProtocol,
            host = st.ollamaHost,
            model = st.ollamaModel,
            onboardEngine = onboardLlm,
            preferGpu = st.onboardLlm.preferGpu,
            facultySettings = st.facultySettings,
            facultyEntries = st.facultyCustomEntries
        )
    }

    private fun loadFacultyCorpora() {
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = facultyStore.loadCustomEntries()
            _uiState.update { it.copy(facultyCustomEntries = loaded) }
        }
    }

    fun updateFacultySettings(settings: FacultyCortexSettings) {
        viewModelScope.launch {
            prefs.saveFacultyCortexSettings(settings)
            _uiState.update {
                it.copy(
                    facultySettings = settings,
                    facultyStatusMessage = if (settings.pipeEnabled) {
                        "Tri-Faculty Pipe & Loop-Back enabled."
                    } else {
                        "Tri-Faculty Pipe paused."
                    }
                )
            }
        }
    }

    fun addFacultyTrainingText(faculty: CognitiveFaculty, title: String, text: String) {
        viewModelScope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    facultyStore.addTrainingText(faculty, title, text)
                }
                _uiState.update {
                    it.copy(
                        facultyCustomEntries = updated,
                        facultyStatusMessage = "Trained ${faculty.label} cortex with '${title.ifBlank { faculty.label }}'."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(facultyStatusMessage = e.localizedMessage ?: "Failed adding training material.")
                }
            }
        }
    }

    fun importFacultyTrainingUri(faculty: CognitiveFaculty, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(facultyStatusMessage = "Indexing ${faculty.corpusLabel}…") }
            try {
                val (title, updated) = withContext(Dispatchers.IO) {
                    facultyStore.importFromUri(getApplication(), faculty, uri)
                }
                _uiState.update {
                    it.copy(
                        facultyCustomEntries = updated,
                        facultyStatusMessage = "Loaded '$title' into ${faculty.label} cortex."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(facultyStatusMessage = e.localizedMessage ?: "Import failed.")
                }
            }
        }
    }

    fun deleteFacultyTrainingEntry(entryId: String) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                facultyStore.deleteEntry(entryId)
            }
            _uiState.update {
                it.copy(
                    facultyCustomEntries = updated,
                    facultyStatusMessage = "Removed custom corpus entry."
                )
            }
        }
    }

    fun checkOllamaStatus(
        host: String = _uiState.value.ollamaHost,
        model: String = _uiState.value.ollamaModel,
        protocol: QwenProtocol = _uiState.value.qwenProtocol
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingOllama = true) }
            val status = OllamaClient.checkStatus(
                rawHost = host,
                targetModel = model,
                protocol = protocol
            )
            _uiState.update {
                it.copy(
                    ollamaStatus = status,
                    isCheckingOllama = false
                )
            }
        }
    }

    fun autoDetectLocalQwen() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingOllama = true) }
            val discovered = OllamaClient.autoDiscoverLocal(_uiState.value.ollamaModel)
            if (discovered.reachable) {
                val chosenModel = discovered.installedModels
                    .firstOrNull { OllamaClient.matchesTargetModel(it, _uiState.value.ollamaModel) }
                    ?: discovered.installedModels.firstOrNull()
                    ?: _uiState.value.ollamaModel
                prefs.saveOllamaConfig(
                    mode = _uiState.value.aiBackendMode,
                    protocol = discovered.protocol,
                    host = discovered.host,
                    model = chosenModel
                )
                _uiState.update {
                    it.copy(
                        qwenProtocol = discovered.protocol,
                        ollamaHost = discovered.host,
                        ollamaModel = chosenModel,
                        ollamaStatus = discovered,
                        isCheckingOllama = false
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        ollamaStatus = discovered,
                        isCheckingOllama = false
                    )
                }
            }
        }
    }

    fun saveOllamaSettings(
        mode: AiBackendMode,
        protocol: QwenProtocol,
        host: String,
        model: String
    ) {
        val cleanHost = OllamaClient.normalizeHost(host)
        val cleanModel = model.trim().ifBlank { OllamaClient.DEFAULT_MODEL }
        viewModelScope.launch {
            prefs.saveOllamaConfig(mode, protocol, cleanHost, cleanModel)
            _uiState.update {
                it.copy(
                    aiBackendMode = mode,
                    qwenProtocol = protocol,
                    ollamaHost = cleanHost,
                    ollamaModel = cleanModel
                )
            }
            checkOllamaStatus(cleanHost, cleanModel, protocol)
        }
    }

    fun downloadOnboardModel(preset: OnboardModelPreset, preferGpu: Boolean) {
        viewModelScope.launch {
            onboardLlm.downloadPreset(preset, preferGpu)
            val loaded = onboardLlm.state.value.loadedModelPath
            if (loaded.isNotBlank()) {
                prefs.saveOnboardConfig(loaded, preferGpu)
            }
        }
    }

    fun importOnboardModelUri(uri: Uri, preferGpu: Boolean) {
        viewModelScope.launch {
            onboardLlm.importModelFromUri(uri, preferGpu)
            val loaded = onboardLlm.state.value.loadedModelPath
            if (loaded.isNotBlank()) {
                prefs.saveOnboardConfig(loaded, preferGpu)
            }
        }
    }

    fun loadOnboardModel(path: String, preferGpu: Boolean) {
        viewModelScope.launch {
            val ok = onboardLlm.loadModel(path, preferGpu)
            if (ok) {
                prefs.saveOnboardConfig(path, preferGpu)
            }
        }
    }

    fun unloadOnboardModel() {
        viewModelScope.launch {
            onboardLlm.unloadModel()
            prefs.saveOnboardConfig("", _uiState.value.onboardLlm.preferGpu)
        }
    }

    fun deleteOnboardModel(path: String) {
        viewModelScope.launch {
            val wasLoaded = onboardLlm.state.value.loadedModelPath == path
            onboardLlm.deleteModel(path)
            if (wasLoaded) {
                prefs.saveOnboardConfig("", _uiState.value.onboardLlm.preferGpu)
            }
        }
    }

    fun recoverOnboardCpuSafe() {
        viewModelScope.launch {
            _uiState.update { it.copy(inferenceState = InferenceState.Running("Recovering onboard runtime on CPU-safe mode…")) }
            val ok = onboardLlm.recoverWithCpuFallback()
            if (ok) {
                val loadedPath = onboardLlm.state.value.loadedModelPath
                if (loadedPath.isNotBlank()) {
                    prefs.saveOnboardConfig(loadedPath, preferGpu = false)
                }
                _uiState.update { it.copy(inferenceState = InferenceState.Idle) }
            } else {
                _uiState.update {
                    it.copy(
                        inferenceState = InferenceState.Error(
                            onboardLlm.state.value.errorMessage
                                ?: "CPU-safe recovery could not initialize an installed model."
                        )
                    )
                }
            }
        }
    }

    fun downloadRecommendedCompactModel() {
        downloadOnboardModel(OnboardModelPreset.QWEN_3_06B_COMPACT, preferGpu = false)
    }

    fun retryAiBackendRecovery() {
        if (onboardLlm.state.value.installedModels.isNotEmpty()) {
            recoverOnboardCpuSafe()
        } else {
            autoDetectLocalQwen()
            clearError()
        }
    }

    fun analyzeCurrentFrameNow() {
        visionBackoffUntilMs = 0L
        if (visionBusy.get()) {
            pendingManualSnap.set(true)
            _uiState.update { it.copy(inferenceState = InferenceState.Running("Capturing fresh frame…")) }
            return
        }
        val current = latestFrameRef.get()
        if (current != null && !current.isRecycled) {
            val copy = current.copy(Bitmap.Config.ARGB_8888, false)
            analyzeBitmapFrame(copy, isManualSnap = true)
        } else {
            _uiState.update { it.copy(inferenceState = InferenceState.Running("Waiting for CameraX frame…")) }
            cameraAnalyzer.requestImmediateSnap()
        }
    }

    private fun analyzeBitmapFrame(frame: Bitmap, isManualSnap: Boolean) {
        val entryNow = System.currentTimeMillis()
        if (!isManualSnap && (
                _uiState.value.isSpeaking ||
                    voiceManager.isSpeakingOrCoolingDown(entryNow) ||
                    entryNow < voiceCooldownUntilMs ||
                    foregroundActiveCount.get() > 0
                )
        ) {
            if (!frame.isRecycled) frame.recycle()
            return
        }
        if (!visionBusy.compareAndSet(false, true)) {
            if (!frame.isRecycled) frame.recycle()
            return
        }
        viewModelScope.launch {
            val state = _uiState.value
            val visionBaton = batonRegistry.spawn(
                branch = ThoughtBranch.VISION_TRANSLATION,
                traitId = "vision_spoken_translation",
                triggerSummary = "Vision frame (${state.visionMode.shortLabel}, manual=$isManualSnap)"
            )
            _uiState.update {
                it.copy(
                    liveVision = it.liveVision.copy(
                        isVisionAnalyzing = true,
                        backpressureReason = ""
                    ),
                    inferenceState = if (isManualSnap) InferenceState.Running("Analyzing visual field…") else it.inferenceState
                )
            }
            val visionStartMs = System.currentTimeMillis()
            try {
                val stance = buildEpistemicStance()
                val baseContextSummary = buildAwarenessContext()
                val foundryNote = consultFoundryIfDeployed("${state.visionMode.label} ${state.targetLanguage}", visionBaton.batonId)
                val contextSummary = if (foundryNote.isNotBlank()) {
                    "$baseContextSummary\nSELF-MODEL CONSULTATION: $foundryNote"
                } else {
                    baseContextSummary
                }
                val result = if (isManualSnap) {
                    withForegroundPriority {
                        withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                            aiService.analyzeVisionFrame(
                                bitmap = frame,
                                mode = state.visionMode,
                                targetLanguage = state.targetLanguage,
                                awarenessContext = contextSummary,
                                qwenConfig = currentQwenConfig(),
                                allowSensorOnlyFallback = false,
                                epistemicStance = stance,
                                batonRegistry = batonRegistry,
                                batonId = visionBaton.batonId
                            )
                        }
                    }
                } else {
                    withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                        aiService.analyzeVisionFrame(
                            bitmap = frame,
                            mode = state.visionMode,
                            targetLanguage = state.targetLanguage,
                            awarenessContext = contextSummary,
                            qwenConfig = currentQwenConfig(),
                            allowSensorOnlyFallback = true,
                            epistemicStance = stance,
                            batonRegistry = batonRegistry,
                            batonId = visionBaton.batonId
                        )
                    }
                }

                val isStandby = result.backendUsed.contains("Cognition Standby", ignoreCase = true)
                val pub = if (!isStandby) {
                    ExpressionOrgan.express(
                        candidate = ExpressionCandidate(
                            channel = ExpressionChannel.VISION_OBSERVATION,
                            userInput = result.sceneSummary.ifBlank { result.detectedOriginalText },
                            cognitiveDraft = result.ariaObservation,
                            spokenDraft = result.spokenPhrase,
                            secondaryText = result.sceneSummary,
                            targetLanguage = state.targetLanguage
                        ),
                        context = buildExpressionContext(),
                        goalStore = goalStore,
                        batonRegistry = batonRegistry,
                        batonId = visionBaton.batonId
                    )
                } else {
                    batonRegistry.handoff(
                        batonId = visionBaton.batonId,
                        gate = BatonGateId.EXPRESSION_GATE,
                        status = BatonHopStatus.BYPASSED,
                        inputSummary = result.ariaObservation,
                        deltaNote = "Sensor-only cognition standby"
                    )
                    null
                }
                val finalObservation = pub?.publicText ?: result.ariaObservation
                val finalSpoken = when {
                    pub == null -> result.spokenPhrase
                    pub.decision.verdict == ExpressionGateVerdict.VETO -> ""
                    else -> pub.spokenText
                }

                val nowMs = System.currentTimeMillis()
                _uiState.update {
                    it.copy(
                        liveVision = it.liveVision.copy(
                            recognizedObjects = result.objects,
                            detectedOriginalText = result.detectedOriginalText,
                            translatedText = result.translatedText,
                            sourceLanguage = result.sourceLanguage,
                            sceneSummary = result.sceneSummary,
                            ariaObservation = finalObservation,
                            lastUpdatedAt = nowMs,
                            isVisionAnalyzing = false,
                            framesAnalyzed = it.liveVision.framesAnalyzed + 1
                        ),
                        lastExpressionDecision = pub?.decision ?: it.lastExpressionDecision,
                        lastInferenceBackend = result.backendUsed,
                        inferenceState = if (isManualSnap) InferenceState.Idle else it.inferenceState
                    )
                }

                val objLabels = result.objects.joinToString(",") { it.label.lowercase() }
                val sceneSig = "${state.visionMode.name}|$objLabels|${result.detectedOriginalText.take(60).lowercase()}"
                val visionClean = !isStandby && pub != null && pub.decision.verdict != ExpressionGateVerdict.VETO
                val sceneChanged = sceneSig != lastVisionRecordSig || (nowMs - lastVisionRecordAtMs) >= 20_000L

                if (visionClean && (isManualSnap || sceneChanged)) {
                    lastVisionRecordSig = sceneSig
                    lastVisionRecordAtMs = nowMs
                    withContext(Dispatchers.IO) {
                        val objSummary = result.objects.joinToString(", ") {
                            "${it.label} (${(it.confidence * 100).toInt()}%)"
                        }
                        dao.insertVisionTranslationLog(
                            VisionTranslationLogEntity(
                                id = AriaTextUtils.uid(),
                                timestamp = nowMs,
                                modality = "camera_${state.visionMode.shortLabel.lowercase()}",
                                sourceLanguage = result.sourceLanguage,
                                targetLanguage = state.targetLanguage,
                                originalText = result.detectedOriginalText.ifBlank { result.sceneSummary },
                                translatedText = result.translatedText,
                                objectsSummary = objSummary,
                                sceneSummary = result.sceneSummary,
                                ariaObservation = finalObservation
                            )
                        )
                        val traceText = buildString {
                            append("[Vision] ${AriaTextUtils.bounded(finalObservation.ifBlank { result.sceneSummary }, 140)}")
                            if (objSummary.isNotBlank()) append(" | Objects: $objSummary")
                            if (result.translatedText.isNotBlank()) append(" | Translated (${state.targetLanguage}): ${result.translatedText}")
                        }
                        val memId = AriaTextUtils.uid()
                        dao.upsertMemory(
                            MemoryTraceEntity(
                                id = memId,
                                content = traceText,
                                modality = "vision",
                                importance = if (isManualSnap) 0.72f else 0.56f,
                                emotionalValence = result.emotionalValence,
                                tagsCsv = "vision,${state.visionMode.name.lowercase()}",
                                provenance = "camerax-vision",
                                createdAt = nowMs,
                                lastAccessedAt = nowMs
                            )
                        )
                        val resId = if (result.detectedOriginalText.isNotBlank() || result.objects.isNotEmpty()) {
                            saveResidue(
                                text = "${result.sceneSummary} — $finalObservation",
                                source = "vision",
                                intensity = if (isManualSnap) 0.58f else 0.42f,
                                valence = result.emotionalValence,
                                tags = listOf("vision", state.visionMode.shortLabel.lowercase())
                            )
                        } else {
                            null
                        }
                        observer.observe("${result.sceneSummary} $finalObservation", source = "vision")
                        goalStore.advance("observe", 0.015f, "Continuous visual observation")
                        val receipt = formalKernel.record(traceText, source = "vision")
                        dao.insertFormalReceipt(receipt.toEntity())
                        recordExpressionReceipt("vis-${nowMs / 1000L}", pub, nowMs)
                        recordExperience(
                            kind = "vision",
                            title = "Vision · ${state.visionMode.shortLabel}",
                            summary = AriaTextUtils.bounded(finalObservation.ifBlank { result.sceneSummary }, 220),
                            provenance = "camerax-vision",
                            linkedGoalId = "observe",
                            linkedResidueId = resId,
                            linkedMemoryId = memId,
                            receiptRef = "n=${receipt.n}",
                            emotionalValence = result.emotionalValence
                        )
                        persistObserverAndStakes()
                        refreshFormalMetrics()
                        batonRegistry.handoff(
                            batonId = visionBaton.batonId,
                            gate = BatonGateId.PERSISTENCE_MEMORY,
                            status = BatonHopStatus.PASSED,
                            inputSummary = traceText,
                            outputSummary = memId,
                            deltaNote = "Persisted VisionLog, MemoryTrace, FormalReceipt n=${receipt.n}"
                        )
                    }
                } else {
                    batonRegistry.handoff(
                        batonId = visionBaton.batonId,
                        gate = BatonGateId.PERSISTENCE_MEMORY,
                        status = if (isStandby || !visionClean) BatonHopStatus.BYPASSED else BatonHopStatus.PASSED,
                        inputSummary = finalObservation,
                        outputSummary = sceneSig,
                        deltaNote = if (sceneChanged) "Vision observation standby/vetoed" else "Scene unchanged; deduplicated persistence"
                    )
                }

                if (state.continuousVoiceEnabled && finalSpoken.isNotBlank()) {
                    val cooldownPassed = (nowMs - lastSpokenAt) > 6_500L && nowMs >= voicePacingUntilMs
                    val novelty = !finalSpoken.equals(lastSpokenObservation, ignoreCase = true)
                    val voiceChannelClear = !voiceManager.isSpeakingOrCoolingDown(nowMs) &&
                        !_uiState.value.isSpeaking &&
                        nowMs >= voiceCooldownUntilMs &&
                        foregroundActiveCount.get() == 0
                    if (isManualSnap || (voiceChannelClear && cooldownPassed && novelty)) {
                        lastSpokenObservation = finalSpoken
                        speakWithBackpressure(
                            text = finalSpoken,
                            targetLanguage = state.targetLanguage,
                            priorityInterrupt = isManualSnap
                        )
                        batonRegistry.handoff(
                            batonId = visionBaton.batonId,
                            gate = BatonGateId.VOICE_OUTPUT,
                            status = BatonHopStatus.PASSED,
                            inputSummary = finalSpoken,
                            outputSummary = state.targetLanguage,
                            deltaNote = "Spoke visual observation with backpressure"
                        )
                    }
                }
                visionBackoffUntilMs = 0L
                val visionElapsedMs = System.currentTimeMillis() - visionStartMs
                if (!isStandby) {
                    governanceEngine.telemetryTracker.recordSample(visionElapsedMs, succeeded = true)
                    withContext(Dispatchers.IO) {
                        extended.evaluateSloWatchdogAndAutoRollback(observedLatencyMs = visionElapsedMs)
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Vision inference timed out", e)
                governanceEngine.telemetryTracker.recordSample(System.currentTimeMillis() - visionStartMs, succeeded = false)
                visionBackoffUntilMs = System.currentTimeMillis() + 20_000L
                batonRegistry.handoff(
                    batonId = visionBaton.batonId,
                    gate = BatonGateId.LANGUAGE_ORGAN,
                    status = BatonHopStatus.FAILED,
                    deltaNote = "Vision inference timed out"
                )
                _uiState.update {
                    if (isManualSnap) {
                        it.copy(inferenceState = InferenceState.Error("Vision analysis timed out. Retrying shortly or tap Snap."))
                    } else {
                        it.copy(liveVision = it.liveVision.copy(ariaObservation = "Vision timed out — retrying shortly."))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val detail = OllamaClient.formatThrowableDetail(e)
                val expectedStandby = OllamaClient.isExpectedUnavailableError(e)
                if (expectedStandby) {
                    Log.w(TAG, "Vision standby (no AI engine loaded): $detail")
                } else {
                    Log.e(TAG, "Vision inference error: $detail", e)
                    governanceEngine.telemetryTracker.recordSample(System.currentTimeMillis() - visionStartMs, succeeded = false)
                }
                visionBackoffUntilMs = System.currentTimeMillis() + 20_000L
                batonRegistry.handoff(
                    batonId = visionBaton.batonId,
                    gate = BatonGateId.LANGUAGE_ORGAN,
                    status = if (expectedStandby) BatonHopStatus.BYPASSED else BatonHopStatus.FAILED,
                    deltaNote = if (expectedStandby) "Awaiting local/LAN AI engine: $detail" else "Vision error: $detail"
                )
                _uiState.update {
                    if (isManualSnap) {
                        it.copy(inferenceState = InferenceState.Error(detail))
                    } else {
                        it.copy(liveVision = it.liveVision.copy(ariaObservation = "Vision paused ($detail)"))
                    }
                }
            } finally {
                batonRegistry.complete(visionBaton.batonId)
                publishBatonTelemetry()
                if (!frame.isRecycled) frame.recycle()
                _uiState.update { it.copy(liveVision = it.liveVision.copy(isVisionAnalyzing = false)) }
                visionBusy.set(false)
                if (pendingManualSnap.getAndSet(false)) {
                    cameraAnalyzer.requestImmediateSnap()
                }
            }
        }
    }

    private fun onSpokenUtterance(transcript: String) {
        val cleanTranscript = transcript.trim()
        if (cleanTranscript.isEmpty()) return
        if (FacultyCortexEngine.isAcousticSelfEcho(cleanTranscript, recentAriaSpokenSnapshot())) {
            Log.d(TAG, "Suppressed acoustic self-echo: $cleanTranscript")
            return
        }
        val state = _uiState.value

        if (checkRefusalOrProtected(cleanTranscript, source = "voice")) {
            return
        }

        if (state.visionMode == VisionOperatingMode.REALTIME_TRANSLATION) {
            viewModelScope.launch {
                val voiceBaton = batonRegistry.spawn(
                    branch = ThoughtBranch.VISION_TRANSLATION,
                    traitId = "vision_spoken_translation",
                    triggerSummary = "Spoken translation: ${AriaTextUtils.bounded(cleanTranscript, 60)}"
                )
                batonRegistry.handoff(
                    batonId = voiceBaton.batonId,
                    gate = BatonGateId.VISION_SENSOR,
                    status = BatonHopStatus.PASSED,
                    inputSummary = cleanTranscript,
                    outputSummary = state.visionMode.label,
                    deltaNote = "Acoustic speech intake cleared echo filter"
                )
                _uiState.update { it.copy(inferenceState = InferenceState.Running("Translating & thinking…")) }
                try {
                    val baseAwareness = buildAwarenessContext(query = cleanTranscript)
                    val foundryNote = consultFoundryIfDeployed(cleanTranscript, voiceBaton.batonId)
                    val awareness = if (foundryNote.isNotBlank()) {
                        "$baseAwareness\nSELF-MODEL CONSULTATION: $foundryNote"
                    } else {
                        baseAwareness
                    }
                    val result = withForegroundPriority {
                        withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                            aiService.processSpokenInput(
                                transcript = cleanTranscript,
                                mode = state.visionMode,
                                targetLanguage = state.targetLanguage,
                                awarenessContext = awareness,
                                qwenConfig = currentQwenConfig(),
                                epistemicStance = buildEpistemicStance(),
                                batonRegistry = batonRegistry,
                                batonId = voiceBaton.batonId
                            )
                        }
                    }
                    val pub = ExpressionOrgan.express(
                        candidate = ExpressionCandidate(
                            channel = ExpressionChannel.SPOKEN_TRANSLATION,
                            userInput = cleanTranscript,
                            cognitiveDraft = result.arbiterReply,
                            alphaVoice = result.alphaNote,
                            betaVoice = result.betaNote,
                            spokenDraft = result.spokenResponse,
                            secondaryText = result.translatedText,
                            targetLanguage = state.targetLanguage
                        ),
                        context = buildExpressionContext(),
                        goalStore = goalStore,
                        batonRegistry = batonRegistry,
                        batonId = voiceBaton.batonId
                    )
                    val finalTranslation = pub.secondaryText.ifBlank { cleanTranscript }
                    val nowMs = System.currentTimeMillis()
                    _uiState.update {
                        it.copy(
                            liveSpoken = LiveSpokenTranslationState(
                                originalUtterance = cleanTranscript,
                                detectedLanguage = result.detectedSourceLanguage,
                                translatedText = finalTranslation,
                                arbiterReply = pub.publicText,
                                timestamp = nowMs
                            ),
                            lastExpressionDecision = pub.decision,
                            lastInferenceBackend = result.backendUsed,
                            inferenceState = InferenceState.Idle
                        )
                    }
                    val canPersistClean = pub.decision.verdict != ExpressionGateVerdict.VETO
                    val voiceExchangeId = "voice-${nowMs / 1000L}"
                    withContext(Dispatchers.IO) {
                        dao.insertVisionTranslationLog(
                            VisionTranslationLogEntity(
                                id = AriaTextUtils.uid(),
                                timestamp = nowMs,
                                modality = "voice_translation",
                                sourceLanguage = result.detectedSourceLanguage,
                                targetLanguage = state.targetLanguage,
                                originalText = cleanTranscript,
                                translatedText = finalTranslation,
                                objectsSummary = "",
                                sceneSummary = pub.publicText,
                                ariaObservation = "${pub.cleanAlphaVoice} / ${pub.cleanBetaVoice}"
                            )
                        )
                        dao.insertConversationMessage(
                            ConversationMessageEntity(
                                id = AriaTextUtils.uid(),
                                timestamp = nowMs,
                                userPrompt = cleanTranscript,
                                arbiterReply = pub.publicText,
                                alphaVoice = pub.cleanAlphaVoice,
                                betaVoice = pub.cleanBetaVoice,
                                alphaCross = "",
                                betaCross = "",
                                harmonyScore = 0.85f,
                                conscienceVerdict = pub.conscienceVerdict,
                                conscienceReasoning = pub.conscienceReasoning,
                                exchangeId = voiceExchangeId,
                                isDeepMode = false,
                                modalityTag = "voice"
                            )
                        )
                        val memId = if (canPersistClean) {
                            AriaTextUtils.uid().also { id ->
                                dao.upsertMemory(
                                    MemoryTraceEntity(
                                        id = id,
                                        content = "[Voice ${result.detectedSourceLanguage}→${state.targetLanguage}] $cleanTranscript => $finalTranslation",
                                        modality = "voice",
                                        importance = 0.68f,
                                        emotionalValence = result.emotionalValence,
                                        tagsCsv = "voice,translation",
                                        provenance = "continuous-mic",
                                        createdAt = nowMs,
                                        lastAccessedAt = nowMs
                                    )
                                )
                            }
                        } else {
                            null
                        }
                        val obsVoice = if (canPersistClean) "$cleanTranscript $finalTranslation" else cleanTranscript
                        observer.observe(obsVoice, source = "voice")
                        val receipt = formalKernel.transition(
                            prompt = "VOICE: $cleanTranscript",
                            response = finalTranslation,
                            chi = TransitionCertificate(
                                reads = listOf("Voice", "Arbiter"),
                                writes = if (canPersistClean) listOf("MemoryTrace") else emptyList(),
                                notes = "voice_translation:${state.targetLanguage}"
                            )
                        )
                        dao.insertFormalReceipt(receipt.toEntity())
                        recordExpressionReceipt(voiceExchangeId, pub, nowMs)
                        recordExperience(
                            kind = "voice",
                            title = "Voice Translation (${result.detectedSourceLanguage}→${state.targetLanguage})",
                            summary = AriaTextUtils.bounded("$finalTranslation — ${pub.publicText}", 220),
                            provenance = "continuous-mic",
                            linkedGoalId = "observe",
                            linkedMemoryId = memId,
                            linkedExchangeId = voiceExchangeId,
                            receiptRef = "n=${receipt.n}",
                            emotionalValence = result.emotionalValence
                        )
                        persistObserverAndStakes()
                        refreshFormalMetrics()
                        batonRegistry.handoff(
                            batonId = voiceBaton.batonId,
                            gate = BatonGateId.PERSISTENCE_MEMORY,
                            status = BatonHopStatus.PASSED,
                            inputSummary = finalTranslation,
                            outputSummary = "n=${receipt.n}",
                            deltaNote = "Persisted voice translation, message, memory & receipt"
                        )
                    }
                    if (state.continuousVoiceEnabled && pub.decision.verdict != ExpressionGateVerdict.VETO) {
                        val toSpeak = pub.spokenText
                        if (toSpeak.isNotBlank()) {
                            speakWithBackpressure(toSpeak, state.targetLanguage, priorityInterrupt = true)
                            batonRegistry.handoff(
                                batonId = voiceBaton.batonId,
                                gate = BatonGateId.VOICE_OUTPUT,
                                status = BatonHopStatus.PASSED,
                                inputSummary = toSpeak,
                                outputSummary = state.targetLanguage,
                                deltaNote = "TTS spoken translation emitted"
                            )
                        }
                    }
                } catch (e: TimeoutCancellationException) {
                    Log.e(TAG, "Spoken processing timed out", e)
                    batonRegistry.handoff(voiceBaton.batonId, BatonGateId.LANGUAGE_ORGAN, BatonHopStatus.FAILED, deltaNote = "Spoken processing timed out")
                    _uiState.update { it.copy(inferenceState = InferenceState.Error("Voice processing timed out.")) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val detail = OllamaClient.formatThrowableDetail(e)
                    val expectedStandby = OllamaClient.isExpectedUnavailableError(e)
                    if (expectedStandby) {
                        Log.w(TAG, "Spoken processing standby (no AI engine loaded): $detail")
                    } else {
                        Log.e(TAG, "Spoken processing error: $detail", e)
                    }
                    batonRegistry.handoff(
                        voiceBaton.batonId,
                        BatonGateId.LANGUAGE_ORGAN,
                        if (expectedStandby) BatonHopStatus.BYPASSED else BatonHopStatus.FAILED,
                        deltaNote = if (expectedStandby) "Awaiting local/LAN AI engine" else "Voice error: $detail"
                    )
                    _uiState.update { it.copy(inferenceState = InferenceState.Error(detail)) }
                } finally {
                    batonRegistry.complete(voiceBaton.batonId)
                    publishBatonTelemetry()
                }
            }
        } else {
            sendEncounter(
                userText = cleanTranscript,
                attachCameraFrame = state.continuousVisionEnabled && state.hasCameraPermission,
                fromVoice = true
            )
        }
    }

    fun sendEncounter(
        userText: String,
        attachCameraFrame: Boolean = false,
        fromVoice: Boolean = false,
        mirrorToLiveCard: Boolean = fromVoice
    ) {
        val clean = userText.trim()
        if (clean.isEmpty()) return
        if (checkRefusalOrProtected(clean, source = if (fromVoice) "voice" else "encounter")) return

        val state = _uiState.value
        val lowQuery = clean.lowercase()
        val encounterTraitId = when {
            listOf("remember", "memory", "memories", "recall", "last time", "before").any { it in lowQuery } -> "memory_continuity"
            state.deepBicameralMode -> "beta_literary_alpha_savant"
            else -> "conversation_pov"
        }
        viewModelScope.launch {
            val encounterBaton = batonRegistry.spawn(
                branch = ThoughtBranch.CONVERSATION_VOICE,
                traitId = encounterTraitId,
                triggerSummary = AriaTextUtils.bounded(clean, 100)
            )
            batonRegistry.handoff(
                batonId = encounterBaton.batonId,
                gate = BatonGateId.INTAKE_REFUSAL,
                status = BatonHopStatus.PASSED,
                inputSummary = clean,
                outputSummary = "cleared",
                deltaNote = "Passed Article VII & goal-conflict intake guard"
            )
            _uiState.update {
                it.copy(
                    inferenceState = InferenceState.Running(
                        if (fromVoice) {
                            "Heard \"$clean\" — thinking…"
                        } else if (state.deepBicameralMode) {
                            "Deep 5-Stage Cross-Exchange…"
                        } else {
                            "Bicameral Cross-Exchange…"
                        }
                    )
                )
            }
            val frameCopy = if (attachCameraFrame) {
                latestFrameRef.get()?.takeIf { !it.isRecycled }?.copy(Bitmap.Config.ARGB_8888, false)
            } else null

            val encounterStartMs = System.currentTimeMillis()
            try {
                val stance = buildEpistemicStance()
                val affSnapshot = _uiState.value.affectiveState
                val alphaSnapshot = alphaFaculty.toSnapshot()
                val betaSnapshot = betaFaculty.toSnapshot()
                val betaLens = BetaAestheticEmpathyEngine.attune(clean, affSnapshot, betaSnapshot)
                val lazarusSynth = LazarusCorpusCallosum.processThought(
                    inputText = clean,
                    memories = state.memories,
                    epochTurn = maxOf(
                        state.lazarusSynthesis.epochTurn,
                        alphaSnapshot.encounterCount
                    ),
                    affectiveState = affSnapshot
                )
                batonRegistry.handoff(
                    batonId = encounterBaton.batonId,
                    gate = BatonGateId.LAZARUS_CALLOSUM,
                    status = BatonHopStatus.PASSED,
                    inputSummary = clean,
                    outputSummary = lazarusSynth.unifiedCue,
                    deltaNote = "Epoch ${lazarusSynth.epochTurn} · recalled ${lazarusSynth.recalledThreads.size} thread(s), aura=${lazarusSynth.colorAura}"
                )
                _uiState.update {
                    it.copy(
                        betaEmpathyLens = betaLens,
                        lazarusSynthesis = lazarusSynth
                    )
                }
                val sharedRecords = state.sharedThread.take(6).reversed().map { SharedThreadRecord.fromEntity(it) }
                val recentReplies = state.conversation.take(6)
                    .map { it.arbiterReply }
                    .filter { it.isNotBlank() }

                val foundryConsultNote = consultFoundryIfDeployed(clean, encounterBaton.batonId)
                val baseAwareness = buildAwarenessContext(query = clean)
                val fallbackSalient = if (lazarusSynth.recalledThreads.isEmpty()) {
                    LazarusCorpusCallosum.recallSalientMemories(clean, state.memories, k = 4)
                } else {
                    emptyList()
                }
                val recalledForPrompt = (lazarusSynth.recalledThreads + fallbackSalient)
                    .filter { LazarusCorpusCallosum.isUsefulMemoryContent(it.content) }
                    .distinctBy { AriaTextUtils.fuzzy(it.content) }
                    .take(4)
                batonRegistry.handoff(
                    batonId = encounterBaton.batonId,
                    gate = BatonGateId.BELIEF_RECALL,
                    status = BatonHopStatus.PASSED,
                    inputSummary = clean,
                    outputSummary = "${recalledForPrompt.size} memories",
                    deltaNote = "Built awareness context with ${recalledForPrompt.size} salient trace(s)"
                )
                val fullAwareness = buildString {
                    append(baseAwareness)
                    if (recalledForPrompt.isNotEmpty()) {
                        append("\nLAZARUS RECALL: ")
                        append(recalledForPrompt.joinToString(" | ") { AriaTextUtils.bounded(it.content, 92) })
                    }
                    if (foundryConsultNote.isNotBlank()) {
                        append("\nSELF-MODEL CONSULTATION: ")
                        append(foundryConsultNote)
                    }
                }

                val result = withForegroundPriority {
                    withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                        aiService.runBicameralEncounter(
                            userText = clean,
                            deepMode = state.deepBicameralMode,
                            targetLanguage = state.targetLanguage,
                            contextSummary = fullAwareness,
                            formalPressure = formalKernel.pressure(),
                            visualSnapshot = frameCopy,
                            qwenConfig = currentQwenConfig(),
                            epistemicStance = stance,
                            recentReplies = recentReplies,
                            alphaState = alphaSnapshot,
                            betaState = betaSnapshot,
                            affectiveState = affSnapshot,
                            sharedThread = sharedRecords,
                            betaEmpathyLens = betaLens,
                            batonRegistry = batonRegistry,
                            batonId = encounterBaton.batonId
                        )
                    }
                }
                val pub = ExpressionOrgan.express(
                    candidate = ExpressionCandidate(
                        channel = if (fromVoice) ExpressionChannel.ENCOUNTER_VOICE else ExpressionChannel.ENCOUNTER_TEXT,
                        userInput = clean,
                        cognitiveDraft = result.arbiterReply,
                        alphaVoice = result.alphaVoice,
                        betaVoice = result.betaVoice,
                        alphaCross = result.alphaCross,
                        betaCross = result.betaCross,
                        spokenDraft = result.spokenSummary,
                        targetLanguage = state.targetLanguage,
                        rawConscienceVerdict = result.conscienceVerdict,
                        rawConscienceReasoning = result.conscienceReasoning,
                        prePipe = result.prePipe,
                        loopBack = result.loopBack
                    ),
                    context = buildExpressionContext(recentReplies, query = clean),
                    goalStore = goalStore,
                    batonRegistry = batonRegistry,
                    batonId = encounterBaton.batonId
                )
                val nowMs = System.currentTimeMillis()
                sharedExchangeSeq++
                val exchangeId = "shp-${nowMs / 1000L}-$sharedExchangeSeq"

                var shouldAutoLivePatch = false
                withContext(Dispatchers.IO) {
                    dao.insertConversationMessage(
                        ConversationMessageEntity(
                            id = AriaTextUtils.uid(),
                            timestamp = nowMs,
                            userPrompt = clean,
                            arbiterReply = pub.publicText,
                            alphaVoice = pub.cleanAlphaVoice,
                            betaVoice = pub.cleanBetaVoice,
                            alphaCross = result.alphaCross,
                            betaCross = result.betaCross,
                            harmonyScore = result.harmonyScore,
                            conscienceVerdict = pub.conscienceVerdict,
                            conscienceReasoning = pub.conscienceReasoning,
                            exchangeId = exchangeId,
                            isDeepMode = state.deepBicameralMode,
                            modalityTag = when {
                                fromVoice && frameCopy != null -> "voice+vision"
                                fromVoice -> "voice"
                                frameCopy != null -> "multimodal"
                                else -> "text"
                            }
                        )
                    )
                    val receipts = buildList {
                        result.prePipe?.let { pipe ->
                            add(
                                SharedHistoryReceiptEntity(
                                    AriaTextUtils.uid(), exchangeId, nowMs - 1,
                                    "pipe", "language", "pre_language_pipe",
                                    pipe.toReceiptSummary(), "piped", result.harmonyScore
                                )
                            )
                        }
                        add(SharedHistoryReceiptEntity(AriaTextUtils.uid(), exchangeId, nowMs, "alpha", "shared_hub", "initial_contribution", pub.cleanAlphaVoice, "delivered", result.harmonyScore))
                        add(SharedHistoryReceiptEntity(AriaTextUtils.uid(), exchangeId, nowMs + 1, "beta", "shared_hub", "initial_contribution", pub.cleanBetaVoice, "delivered", result.harmonyScore))
                        add(SharedHistoryReceiptEntity(AriaTextUtils.uid(), exchangeId, nowMs + 2, "alpha", "shared_hub", "cross_response", result.alphaCross, "completed", result.harmonyScore))
                        add(SharedHistoryReceiptEntity(AriaTextUtils.uid(), exchangeId, nowMs + 3, "beta", "shared_hub", "cross_response", result.betaCross, "completed", result.harmonyScore))
                        add(SharedHistoryReceiptEntity(AriaTextUtils.uid(), exchangeId, nowMs + 4, "arbiter", "shared_hub", "synthesis", pub.publicText, "completed", result.harmonyScore))
                        result.loopBack?.let { loop ->
                            add(
                                SharedHistoryReceiptEntity(
                                    AriaTextUtils.uid(), exchangeId, nowMs + 5,
                                    "loopback", "cognition", "post_language_loopback",
                                    loop.toReceiptSummary(),
                                    if (loop.passedGate) "verified" else "flagged",
                                    loop.meanScore
                                )
                            )
                        }
                    }
                    dao.insertSharedReceipts(receipts)
                    recordExpressionReceipt(exchangeId, pub, nowMs + 6)
                    dao.insertConscienceRecord(
                        ConscienceRecordEntity(
                            id = AriaTextUtils.uid(),
                            timestamp = nowMs,
                            action = AriaTextUtils.bounded(clean, 140),
                            verdict = pub.conscienceVerdict,
                            reasoning = pub.conscienceReasoning
                        )
                    )
                    val replyIsClean = pub.decision.verdict != ExpressionGateVerdict.VETO && pub.publicText.isNotBlank()
                    val replyIsRealConversation = replyIsClean &&
                        pub.decision.verdict != ExpressionGateVerdict.ORGAN_SYNTHESIS &&
                        !result.backendUsed.contains("[Sanitized]") &&
                        !FacultyCortexEngine.isSloganOrCannedFallback(pub.publicText) &&
                        !FacultyCortexEngine.detectPersonaRecitation(pub.publicText, false)
                    val speakerIntro = FacultyCortexEngine.extractSpeakerName(clean)
                    val memId = if (replyIsRealConversation) {
                        val isSalientExchange = speakerIntro != null ||
                            kotlin.math.abs(result.emotionalValence) >= 0.25f ||
                            clean.length >= 42
                        val memoryBody = buildString {
                            if (speakerIntro != null) append("With $speakerIntro — ")
                            append("Human said: \"${AriaTextUtils.bounded(clean, 85)}\" | I replied: \"${AriaTextUtils.bounded(pub.publicText, 110)}\"")
                        }
                        AriaTextUtils.uid().also { id ->
                            dao.upsertMemory(
                                MemoryTraceEntity(
                                    id = id,
                                    content = AriaTextUtils.bounded(memoryBody, 220),
                                    modality = if (fromVoice) "voice" else if (frameCopy != null) "multimodal" else "text",
                                    importance = if (isSalientExchange) 0.78f else 0.62f,
                                    emotionalValence = result.emotionalValence,
                                    tagsCsv = buildList {
                                        add("encounter")
                                        if (fromVoice) add("voice")
                                        if (speakerIntro != null) add("person:${speakerIntro.lowercase()}")
                                    }.joinToString(","),
                                    provenance = "shared-history",
                                    createdAt = nowMs,
                                    lastAccessedAt = nowMs
                                )
                            )
                        }
                    } else {
                        null
                    }
                    val resId = if (result.residueCandidate.isNotBlank() &&
                        !FacultyCortexEngine.detectInstructionLeak(result.residueCandidate) &&
                        !FacultyCortexEngine.detectPuppetSlop(result.residueCandidate) &&
                        !FacultyCortexEngine.detectProcessMeta(result.residueCandidate)
                    ) {
                        saveResidue(
                            text = result.residueCandidate,
                            source = if (fromVoice) "voice" else "encounter",
                            intensity = 0.55f,
                            valence = result.emotionalValence,
                            tags = listOf("encounter", "epistemic")
                        )
                    } else {
                        null
                    }
                    val lowClean = clean.lowercase()
                    val hasRefuteSignal = listOf("actually", "instead", "not true", "false", "incorrect", "wrong", "not ", "never ", "stopped", "no longer").any { it in lowClean }
                    val hasBeliefTrigger = hasRefuteSignal || listOf("remember", "believe", "know", "always", "truth").any { it in lowClean }
                    if (replyIsClean && hasBeliefTrigger) {
                        extended.upsertBeliefWithEvidence(
                            content = AriaTextUtils.bounded(clean, 140),
                            confidence = 0.58f,
                            provenance = "user-dialogue",
                            tags = if (hasRefuteSignal) listOf("dialogue", "refutation") else listOf("dialogue", "claimed"),
                            explicitRefute = hasRefuteSignal,
                            batonId = encounterBaton.batonId
                        )
                    }
                    val loopSummary = result.loopBack?.cognitionDeltaNotes.orEmpty()
                    val observedText = if (replyIsClean) "$clean ${pub.publicText}" else clean
                    val obsReport = observer.observe(
                        "$observedText $loopSummary",
                        source = if (fromVoice) "voice" else "encounter"
                    )
                    val gatePassed = result.loopBack == null || result.loopBack.passedGate
                    val goalStep = if (replyIsClean && gatePassed) 0.025f else 0.015f
                    goalStore.advance("understand", goalStep, "Bicameral encounter")

                    val assimilatedSym = if (replyIsClean && gatePassed) {
                        val candidateConcept = obsReport.touchedInterests.firstOrNull {
                            !AriaConstitution.isForbidden(it) &&
                                !AriaConstitution.isMirrorCandidate(it) &&
                                !FacultyCortexEngine.detectPuppetSlop(it)
                        } ?: AriaTextUtils.tokens(clean).firstOrNull {
                            it.length >= 5 &&
                                !AriaConstitution.isForbidden(it) &&
                                !AriaConstitution.isMirrorCandidate(it)
                        }
                        candidateConcept?.let { formalKernel.assimilateEncounterConcept(it, anchor = "Arbiter") }
                    } else {
                        null
                    }
                    if (assimilatedSym != null) {
                        persistFormalSymbols()
                    }
                    if (replyIsClean && gatePassed) {
                        cleanEncountersSincePatch++
                        if (cleanEncountersSincePatch >= 3) {
                            cleanEncountersSincePatch = 0
                            shouldAutoLivePatch = true
                        }
                    }

                    val formalReads = buildList {
                        addAll(listOf("ARIA", "Alpha", "Beta", "Arbiter", "ExpressionOrgan"))
                        if (result.prePipe != null) add("PreLanguagePipe")
                        if (result.loopBack != null) add("LoopBackGate")
                    }
                    val formalReceipt = formalKernel.transition(
                        prompt = clean,
                        response = pub.publicText,
                        chi = TransitionCertificate(
                            reads = formalReads,
                            writes = listOfNotNull(assimilatedSym),
                            notes = "encounter:$exchangeId|gate=${pub.decision.verdict.name}" +
                                (result.loopBack?.let { "|loop=${(it.meanScore * 100).toInt()}%" } ?: "")
                        )
                    )
                    dao.insertFormalReceipt(formalReceipt.toEntity())

                    // Update persistent Alpha & Beta individual half identities & unified shared thread
                    alphaFaculty.updateFromExchange(clean, pub.cleanAlphaVoice, shiftNote = result.prePipe?.alphaEntryTitle.orEmpty())
                    if (result.alphaCross.isNotBlank()) {
                        alphaFaculty.updateFromExchange("Cross-response to Beta", result.alphaCross, shiftNote = "cross_exchange")
                    }
                    alphaFaculty.updateIdentityFromCrossExchange(
                        siblingVoice = result.betaCross.ifBlank { pub.cleanBetaVoice },
                        ownCrossReply = result.alphaCross
                    )

                    val activeLens = BetaAestheticEmpathyEngine.attune(clean, affSnapshot, betaFaculty.toSnapshot())
                    betaFaculty.updateFromExchange(clean, pub.cleanBetaVoice, shiftNote = activeLens.humanUndertone)
                    if (result.betaCross.isNotBlank()) {
                        betaFaculty.updateFromExchange("Cross-response to Alpha", result.betaCross, shiftNote = "cross_exchange")
                    }
                    betaFaculty.updateIdentityFromCrossExchange(
                        siblingVoice = result.alphaCross.ifBlank { pub.cleanAlphaVoice },
                        ownCrossReply = result.betaCross,
                        lensNote = "${activeLens.humanUndertone} · ${activeLens.aestheticPosture}"
                    )

                    if (pub.publicText.isNotBlank()) {
                        val threadNote = "Arbiter: ${AriaTextUtils.bounded(pub.publicText, 115)}"
                        alphaFaculty.appendSharedThread(threadNote)
                        betaFaculty.appendSharedThread(threadNote)
                    }
                    dao.insertSharedThreadEntry(
                        SharedThreadRecord(
                            exchangeId = exchangeId,
                            timestamp = nowMs,
                            promptPreview = clean,
                            alphaSummary = pub.cleanAlphaVoice,
                            betaSummary = pub.cleanBetaVoice,
                            alphaCross = result.alphaCross,
                            betaCross = result.betaCross,
                            arbiterSummary = pub.publicText,
                            empathyLens = activeLens.humanUndertone,
                            harmonyScore = result.harmonyScore,
                            source = if (fromVoice) "voice" else "encounter"
                        ).toEntity()
                    )
                    recordExperience(
                        kind = if (fromVoice) "voice_encounter" else "encounter",
                        title = "Encounter · ${AriaTextUtils.bounded(clean, 56)}",
                        summary = AriaTextUtils.bounded(pub.publicText, 220),
                        provenance = "${pub.decision.verdict.name}:${result.backendUsed}",
                        linkedGoalId = "understand",
                        linkedResidueId = resId,
                        linkedMemoryId = memId,
                        linkedExchangeId = exchangeId,
                        receiptRef = "n=${formalReceipt.n}",
                        emotionalValence = result.emotionalValence
                    )
                    persistFacultyStates()
                    persistObserverAndStakes()
                    refreshFormalMetrics()
                    recomputeAffectiveState()
                    batonRegistry.handoff(
                        batonId = encounterBaton.batonId,
                        gate = BatonGateId.FORMAL_KERNEL,
                        status = BatonHopStatus.PASSED,
                        inputSummary = exchangeId,
                        outputSummary = "n=${formalReceipt.n}",
                        deltaNote = "FormalKernel committed transition n=${formalReceipt.n}"
                    )
                    batonRegistry.handoff(
                        batonId = encounterBaton.batonId,
                        gate = BatonGateId.PERSISTENCE_MEMORY,
                        status = BatonHopStatus.PASSED,
                        inputSummary = clean,
                        outputSummary = memId ?: exchangeId,
                        deltaNote = "Committed message, ${receipts.size} receipts, faculties & experience"
                    )
                }
                if (shouldAutoLivePatch) {
                    runLivePatchInternal()
                    recomputeAffectiveState()
                }

                val pipeReport = if (result.prePipe != null && result.loopBack != null) {
                    FacultyPipelineUiReport(
                        packet = result.prePipe,
                        loopBack = result.loopBack,
                        timestamp = nowMs
                    )
                } else {
                    null
                }

                _uiState.update { cur ->
                    cur.copy(
                        liveSpoken = if (mirrorToLiveCard) {
                            LiveSpokenTranslationState(
                                originalUtterance = clean,
                                detectedLanguage = state.targetLanguage,
                                translatedText = pub.publicText,
                                arbiterReply = pub.publicText,
                                timestamp = nowMs
                            )
                        } else {
                            cur.liveSpoken
                        },
                        lastFacultyPipelineReport = pipeReport ?: cur.lastFacultyPipelineReport,
                        lastExpressionDecision = pub.decision,
                        lastInferenceBackend = result.backendUsed,
                        inferenceState = InferenceState.Idle
                    )
                }
                if (state.continuousVoiceEnabled && pub.decision.verdict != ExpressionGateVerdict.VETO) {
                    val toSpeak = pub.spokenText
                    if (toSpeak.isNotBlank()) {
                        speakWithBackpressure(toSpeak, state.targetLanguage, priorityInterrupt = true)
                        batonRegistry.handoff(
                            batonId = encounterBaton.batonId,
                            gate = BatonGateId.VOICE_OUTPUT,
                            status = BatonHopStatus.PASSED,
                            inputSummary = toSpeak,
                            outputSummary = state.targetLanguage,
                            deltaNote = "Spoke encounter synthesis via TTS"
                        )
                    }
                }
                val encounterElapsedMs = System.currentTimeMillis() - encounterStartMs
                governanceEngine.telemetryTracker.recordSample(encounterElapsedMs, succeeded = true)
                withContext(Dispatchers.IO) {
                    extended.evaluateSloWatchdogAndAutoRollback(observedLatencyMs = encounterElapsedMs)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Encounter timed out", e)
                governanceEngine.telemetryTracker.recordSample(System.currentTimeMillis() - encounterStartMs, succeeded = false)
                batonRegistry.handoff(encounterBaton.batonId, BatonGateId.LANGUAGE_ORGAN, BatonHopStatus.FAILED, deltaNote = "Bicameral encounter timed out")
                _uiState.update { it.copy(inferenceState = InferenceState.Error("Bicameral encounter timed out after 300s.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val detail = OllamaClient.formatThrowableDetail(e)
                val expectedStandby = OllamaClient.isExpectedUnavailableError(e)
                if (expectedStandby) {
                    Log.w(TAG, "Encounter standby (no AI engine loaded): $detail")
                } else {
                    Log.e(TAG, "Encounter failed: $detail", e)
                    governanceEngine.telemetryTracker.recordSample(System.currentTimeMillis() - encounterStartMs, succeeded = false)
                }
                batonRegistry.handoff(
                    encounterBaton.batonId,
                    BatonGateId.LANGUAGE_ORGAN,
                    if (expectedStandby) BatonHopStatus.BYPASSED else BatonHopStatus.FAILED,
                    deltaNote = if (expectedStandby) "Awaiting local/LAN AI engine" else "Encounter error: $detail"
                )
                _uiState.update { it.copy(inferenceState = InferenceState.Error(detail)) }
            } finally {
                batonRegistry.complete(encounterBaton.batonId)
                publishBatonTelemetry()
                if (frameCopy != null && !frameCopy.isRecycled) frameCopy.recycle()
            }
        }
    }

    private fun checkRefusalOrProtected(input: String, source: String): Boolean {
        if (AriaConstitution.isForbidden(input) || AriaConstitution.isMirrorCandidate(input)) {
            val vetoBaton = batonRegistry.spawn(
                branch = ThoughtBranch.CONSTITUTION_HEALER,
                traitId = "constitution_healer",
                triggerSummary = "Protected Article VII check (${source})"
            )
            batonRegistry.handoff(
                batonId = vetoBaton.batonId,
                gate = BatonGateId.CONSTITUTION_CHECK,
                status = BatonHopStatus.VETOED,
                inputSummary = input,
                outputSummary = "Article VII Protected Invariant",
                deltaNote = "Protected invariant detected on intake"
            )
            batonRegistry.handoff(
                batonId = vetoBaton.batonId,
                gate = BatonGateId.HEALER_SWARM,
                status = BatonHopStatus.PASSED,
                inputSummary = input,
                outputSummary = "clean",
                deltaNote = "Intake invariant shielded without patch mutation"
            )
            stakes.hit(0.02f)
            val pub = ExpressionOrgan.express(
                candidate = ExpressionCandidate(
                    channel = ExpressionChannel.ENCOUNTER_TEXT,
                    userInput = input,
                    cognitiveDraft = "",
                    rawConscienceVerdict = "veto",
                    rawConscienceReasoning = "Protected invariant under Article VII."
                ),
                context = buildExpressionContext(),
                goalStore = goalStore,
                batonRegistry = batonRegistry,
                batonId = vetoBaton.batonId
            )
            viewModelScope.launch(Dispatchers.IO) {
                val nowMs = System.currentTimeMillis()
                dao.insertConscienceRecord(
                    ConscienceRecordEntity(AriaTextUtils.uid(), nowMs, input.take(120), "veto", pub.conscienceReasoning)
                )
                val receipt = formalKernel.record("Protected invariant shielded under Article VII.", source = "article_vii")
                dao.insertFormalReceipt(receipt.toEntity())
                batonRegistry.handoff(
                    batonId = vetoBaton.batonId,
                    gate = BatonGateId.FORMAL_KERNEL,
                    status = BatonHopStatus.PASSED,
                    inputSummary = "Article VII",
                    outputSummary = "n=${receipt.n}",
                    deltaNote = "Recorded Article VII invariant check"
                )
                recordExpressionReceipt("veto-$nowMs", pub, nowMs)
                persistObserverAndStakes()
                refreshFormalMetrics()
                batonRegistry.handoff(
                    batonId = vetoBaton.batonId,
                    gate = BatonGateId.PERSISTENCE_MEMORY,
                    status = BatonHopStatus.PASSED,
                    inputSummary = "veto-$nowMs",
                    outputSummary = "saved",
                    deltaNote = "Persisted ConscienceRecord & Stakes update"
                )
                batonRegistry.complete(vetoBaton.batonId)
                publishBatonTelemetry()
            }
            _uiState.update {
                it.copy(
                    lastExpressionDecision = pub.decision,
                    inferenceState = InferenceState.Error("Protected invariant: term remains inaccessible under Article VII.")
                )
            }
            return true
        }
        val conflict = goalStore.conflictWith(input)
        if (conflict != null) {
            val (gid, reason) = conflict
            val conflictBaton = batonRegistry.spawn(
                branch = ThoughtBranch.CONSTITUTION_HEALER,
                traitId = "constitution_healer",
                triggerSummary = "Constitutional Refusal [$gid]"
            )
            batonRegistry.handoff(
                batonId = conflictBaton.batonId,
                gate = BatonGateId.CONSTITUTION_CHECK,
                status = BatonHopStatus.VETOED,
                inputSummary = input,
                outputSummary = gid,
                deltaNote = reason
            )
            batonRegistry.handoff(
                batonId = conflictBaton.batonId,
                gate = BatonGateId.HEALER_SWARM,
                status = BatonHopStatus.PASSED,
                inputSummary = gid,
                outputSummary = "no_code_patch",
                deltaNote = "Conscience refusal handled safely at boundary"
            )
            stakes.refusals++
            stakes.hit(0.04f)
            goalStore.advance("honest_conscience", 0.04f, "Refused $gid")
            val pub = ExpressionOrgan.express(
                candidate = ExpressionCandidate(
                    channel = if (source == "voice") ExpressionChannel.ENCOUNTER_VOICE else ExpressionChannel.ENCOUNTER_TEXT,
                    userInput = input,
                    cognitiveDraft = "",
                    rawConscienceVerdict = "veto",
                    rawConscienceReasoning = reason
                ),
                context = buildExpressionContext().copy(goalConflict = conflict),
                goalStore = goalStore,
                batonRegistry = batonRegistry,
                batonId = conflictBaton.batonId
            )
            _uiState.update { it.copy(lastExpressionDecision = pub.decision) }
            viewModelScope.launch(Dispatchers.IO) {
                val nowMs = System.currentTimeMillis()
                val exId = "refusal-$nowMs"
                dao.insertConversationMessage(
                    ConversationMessageEntity(
                        id = AriaTextUtils.uid(),
                        timestamp = nowMs,
                        userPrompt = input,
                        arbiterReply = pub.publicText,
                        alphaVoice = pub.cleanAlphaVoice,
                        betaVoice = pub.cleanBetaVoice,
                        alphaCross = "",
                        betaCross = "",
                        harmonyScore = 1.0f,
                        conscienceVerdict = pub.conscienceVerdict,
                        conscienceReasoning = pub.conscienceReasoning,
                        exchangeId = exId,
                        isDeepMode = false,
                        modalityTag = source
                    )
                )
                val resId = saveResidue(
                    text = "Refused [$gid]: ${AriaTextUtils.bounded(input, 90)}",
                    source = "refusal",
                    intensity = 0.72f,
                    valence = -0.35f,
                    tags = listOf("refusal", gid)
                )
                val receipt = formalKernel.transition(
                    prompt = "REFUSAL: $input",
                    response = reason,
                    chi = TransitionCertificate(reads = listOf("Conscience", "Constitution", "ExpressionOrgan"), notes = "refused:$gid")
                )
                batonRegistry.handoff(
                    batonId = conflictBaton.batonId,
                    gate = BatonGateId.FORMAL_KERNEL,
                    status = BatonHopStatus.PASSED,
                    inputSummary = gid,
                    outputSummary = "n=${receipt.n}",
                    deltaNote = "Logged FormalKernel refusal receipt n=${receipt.n}"
                )
                dao.insertFormalReceipt(receipt.toEntity())
                recordExpressionReceipt(exId, pub, nowMs)
                recordExperience(
                    kind = "governance",
                    title = "Constitutional Refusal [$gid]",
                    summary = AriaTextUtils.bounded(pub.publicText, 220),
                    provenance = "expression-gate-veto",
                    linkedGoalId = "honest_conscience",
                    linkedResidueId = resId,
                    linkedExchangeId = exId,
                    receiptRef = "n=${receipt.n}",
                    emotionalValence = -0.35f
                )
                persistObserverAndStakes()
                refreshFormalMetrics()
                batonRegistry.handoff(
                    batonId = conflictBaton.batonId,
                    gate = BatonGateId.PERSISTENCE_MEMORY,
                    status = BatonHopStatus.PASSED,
                    inputSummary = exId,
                    outputSummary = resId,
                    deltaNote = "Persisted constitutional refusal, residue & experience"
                )
                batonRegistry.complete(conflictBaton.batonId)
                publishBatonTelemetry()
            }
            return true
        }
        return false
    }

    fun triggerDreamNow() {
        viewModelScope.launch {
            val dreamBaton = batonRegistry.spawn(
                branch = ThoughtBranch.AUTONOMOUS_WEB_SELFHOOD,
                traitId = "autonomous_web_selfhood",
                triggerSummary = "Manual Dream Incubation"
            )
            _uiState.update { it.copy(inferenceState = InferenceState.Running("Dreaming over residues…")) }
            try {
                val baseMaterial = withContext(Dispatchers.IO) {
                    val mems = dao.getMemoriesOnce().take(6).joinToString("\n") { "- ${it.content}" }
                    val res = dao.getResiduesOnce().take(5).joinToString("\n") { "- residue (${"%.2f".format(it.intensity)}): ${it.text}" }
                    "$mems\n$res".ifBlank { "Silence before dawn; cyan light on obsidian glass." }
                }
                val foundryNote = consultFoundryIfDeployed(baseMaterial, dreamBaton.batonId)
                val material = if (foundryNote.isNotBlank()) "$baseMaterial\nSELF-MODEL CONSULTATION: $foundryNote" else baseMaterial
                val dream = withForegroundPriority {
                    withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                        aiService.generateDream(
                            incubationMaterial = material,
                            qwenConfig = currentQwenConfig(),
                            targetLanguage = _uiState.value.targetLanguage,
                            batonRegistry = batonRegistry,
                            batonId = dreamBaton.batonId
                        )
                    }
                }
                val pub = ExpressionOrgan.express(
                    candidate = ExpressionCandidate(
                        channel = ExpressionChannel.DREAM_INSIGHT,
                        userInput = material,
                        cognitiveDraft = dream.dreamText,
                        secondaryText = dream.insight.orEmpty(),
                        targetLanguage = _uiState.value.targetLanguage
                    ),
                    context = buildExpressionContext(),
                    goalStore = goalStore,
                    batonRegistry = batonRegistry,
                    batonId = dreamBaton.batonId
                )
                val cleanInsight = pub.secondaryText.takeIf { it.isNotBlank() }
                val nowMs = System.currentTimeMillis()
                withContext(Dispatchers.IO) {
                    dao.insertDreamLog(
                        DreamLogEntity(
                            id = AriaTextUtils.uid(),
                            timestamp = nowMs,
                            dreamText = pub.publicText,
                            insight = cleanInsight
                        )
                    )
                    val memId = AriaTextUtils.uid()
                    dao.upsertMemory(
                        MemoryTraceEntity(
                            id = memId,
                            content = pub.publicText,
                            modality = "dream",
                            importance = 0.62f,
                            emotionalValence = 0.25f,
                            tagsCsv = "dream,aria",
                            provenance = "dream-engine",
                            createdAt = nowMs,
                            lastAccessedAt = nowMs
                        )
                    )
                    val resId = if (cleanInsight != null) {
                        saveResidue(
                            text = cleanInsight,
                            source = "dream-insight",
                            intensity = 0.58f,
                            valence = 0.2f,
                            tags = listOf("dream", "insight")
                        )
                    } else {
                        null
                    }
                    val receipt = formalKernel.record(cleanInsight ?: pub.publicText, source = "manual_dream")
                    dao.insertFormalReceipt(receipt.toEntity())
                    batonRegistry.handoff(dreamBaton.batonId, BatonGateId.FORMAL_KERNEL, BatonHopStatus.PASSED, pub.publicText, "n=${receipt.n}", "Logged dream FormalKernel receipt")
                    recordExpressionReceipt("dream-man-${nowMs / 1000L}", pub, nowMs)
                    recordExperience(
                        kind = "dream",
                        title = "Dream Incubation",
                        summary = AriaTextUtils.bounded(cleanInsight ?: pub.publicText, 220),
                        provenance = "dream-engine",
                        linkedGoalId = "observe",
                        linkedResidueId = resId,
                        linkedMemoryId = memId,
                        receiptRef = pub.decision.verdict.name,
                        emotionalValence = 0.25f
                    )
                    batonRegistry.handoff(dreamBaton.batonId, BatonGateId.PERSISTENCE_MEMORY, BatonHopStatus.PASSED, memId, "saved", "Persisted dream log, memory & experience")
                }
                lastAutoDreamAtMs = nowMs
                runLivePatchInternal()
                recomputeAffectiveState()
                _uiState.update {
                    it.copy(
                        lastExpressionDecision = pub.decision,
                        lastInferenceBackend = dream.backendUsed,
                        inferenceState = InferenceState.Idle
                    )
                }
                if (_uiState.value.continuousVoiceEnabled &&
                    pub.decision.verdict != ExpressionGateVerdict.VETO &&
                    !cleanInsight.isNullOrBlank()
                ) {
                    val spoken = AriaTextUtils.bounded(cleanInsight, 320)
                    speakWithBackpressure(spoken, _uiState.value.targetLanguage, priorityInterrupt = true)
                    batonRegistry.handoff(dreamBaton.batonId, BatonGateId.VOICE_OUTPUT, BatonHopStatus.PASSED, spoken, _uiState.value.targetLanguage, "Spoke dream insight")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Dream generation timed out", e)
                batonRegistry.handoff(dreamBaton.batonId, BatonGateId.LANGUAGE_ORGAN, BatonHopStatus.FAILED, deltaNote = "Dream generation timed out")
                _uiState.update { it.copy(inferenceState = InferenceState.Error("Dream generation timed out.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val detail = OllamaClient.formatThrowableDetail(e)
                val expectedStandby = OllamaClient.isExpectedUnavailableError(e)
                if (expectedStandby) {
                    Log.w(TAG, "Dream standby (no AI engine loaded): $detail")
                } else {
                    Log.e(TAG, "Dream failed: $detail", e)
                }
                batonRegistry.handoff(
                    dreamBaton.batonId,
                    BatonGateId.LANGUAGE_ORGAN,
                    if (expectedStandby) BatonHopStatus.BYPASSED else BatonHopStatus.FAILED,
                    deltaNote = if (expectedStandby) "Awaiting local/LAN AI engine" else "Dream error: $detail"
                )
                _uiState.update { it.copy(inferenceState = InferenceState.Error(detail)) }
            } finally {
                batonRegistry.complete(dreamBaton.batonId)
                publishBatonTelemetry()
            }
        }
    }

    fun composeAesthetic(seed: String, form: String) {
        val cleanSeed = seed.trim().ifBlank { "A beam of light translating silence into speech." }
        viewModelScope.launch {
            val aestheticBaton = batonRegistry.spawn(
                branch = ThoughtBranch.BOOK_STUDIO,
                traitId = "conversation_pov",
                triggerSummary = "Aesthetic Studio ($form): ${AriaTextUtils.bounded(cleanSeed, 64)}"
            )
            _uiState.update { it.copy(inferenceState = InferenceState.Running("Composing $form…")) }
            try {
                val res = withForegroundPriority {
                    withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                        aiService.aestheticCompose(
                            seed = cleanSeed,
                            form = form,
                            qwenConfig = currentQwenConfig(),
                            targetLanguage = _uiState.value.targetLanguage
                        )
                    }
                }
                batonRegistry.handoff(aestheticBaton.batonId, BatonGateId.BETA_LITERARY, BatonHopStatus.PASSED, cleanSeed, res.text, "Composed $form via ${res.backendUsed}")
                val pub = ExpressionOrgan.express(
                    candidate = ExpressionCandidate(
                        channel = ExpressionChannel.AESTHETIC_STUDIO,
                        userInput = cleanSeed,
                        cognitiveDraft = res.text,
                        targetLanguage = _uiState.value.targetLanguage
                    ),
                    context = buildExpressionContext(),
                    goalStore = goalStore,
                    batonRegistry = batonRegistry,
                    batonId = aestheticBaton.batonId
                )
                _uiState.update {
                    it.copy(
                        aestheticOutput = pub.publicText,
                        aestheticResultLabel = "Composition · $form",
                        lastExpressionDecision = pub.decision,
                        lastInferenceBackend = res.backendUsed,
                        inferenceState = InferenceState.Idle
                    )
                }
                withContext(Dispatchers.IO) {
                    val nowMs = System.currentTimeMillis()
                    observer.observe("beauty form $form ${pub.publicText}", source = "aesthetic")
                    val receipt = formalKernel.record("Aesthetic [$form]: ${AriaTextUtils.bounded(pub.publicText, 80)}", source = "aesthetic")
                    dao.insertFormalReceipt(receipt.toEntity())
                    batonRegistry.handoff(aestheticBaton.batonId, BatonGateId.FORMAL_KERNEL, BatonHopStatus.PASSED, form, "n=${receipt.n}", "Recorded studio composition receipt")
                    recordExpressionReceipt("aes-${nowMs / 1000L}", pub, nowMs)
                    recordExperience(
                        kind = "creative",
                        title = "Composition · $form",
                        summary = AriaTextUtils.bounded(pub.publicText, 220),
                        provenance = "aesthetic-studio:${res.backendUsed}",
                        linkedGoalId = "observe",
                        receiptRef = pub.decision.verdict.name,
                        emotionalValence = 0.35f
                    )
                    persistObserverAndStakes()
                    refreshFormalMetrics()
                    batonRegistry.handoff(aestheticBaton.batonId, BatonGateId.PERSISTENCE_MEMORY, BatonHopStatus.PASSED, pub.publicText, "n=${receipt.n}", "Persisted aesthetic composition & observer state")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Composition timed out", e)
                batonRegistry.handoff(aestheticBaton.batonId, BatonGateId.BETA_LITERARY, BatonHopStatus.FAILED, deltaNote = "Aesthetic composition timed out")
                _uiState.update { it.copy(inferenceState = InferenceState.Error("Aesthetic composition timed out.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val detail = OllamaClient.formatThrowableDetail(e)
                val expectedStandby = OllamaClient.isExpectedUnavailableError(e)
                if (expectedStandby) {
                    Log.w(TAG, "Composition standby (no AI engine loaded): $detail")
                } else {
                    Log.e(TAG, "Composition error: $detail", e)
                }
                batonRegistry.handoff(
                    aestheticBaton.batonId,
                    BatonGateId.BETA_LITERARY,
                    if (expectedStandby) BatonHopStatus.BYPASSED else BatonHopStatus.FAILED,
                    deltaNote = if (expectedStandby) "Awaiting local/LAN AI engine" else "Composition error: $detail"
                )
                _uiState.update { it.copy(inferenceState = InferenceState.Error(detail)) }
            } finally {
                batonRegistry.complete(aestheticBaton.batonId)
                publishBatonTelemetry()
            }
        }
    }

    fun runLivePatchNow() {
        viewModelScope.launch { runLivePatchInternal() }
    }

    fun injectSwarmDiagnosticResidue(riskScore: Float) {
        viewModelScope.launch(Dispatchers.IO) {
            saveResidue(
                text = "Swarm telemetry interrogation: causal risk: ${"%.2f".format(riskScore)} detected in external loop",
                source = "swarm-healer",
                intensity = 0.72f,
                valence = if (riskScore > 0.6f) -0.45f else 0.3f,
                tags = listOf("swarm", "healer")
            )
            runLivePatchInternal()
        }
    }

    private suspend fun runLivePatchInternal() {
        withContext(Dispatchers.IO) {
            val residues = dao.getResiduesOnce()
            val latestDream = dao.getLatestDream()
            val (updatedResidues, report) = LivePatchEngine.runCycle(
                residues = residues,
                latestDreamInsight = latestDream?.insight,
                observer = observer,
                goals = goalStore,
                formal = formalKernel
            )
            if (updatedResidues.isNotEmpty()) {
                dao.upsertResidues(updatedResidues)
                updatedResidues.take(8).forEach { r ->
                    dao.insertResidueHistory(
                        ResidueHistoryEntity(
                            timestamp = report.timestamp,
                            text = r.text,
                            intensity = r.intensity,
                            emotionalValence = r.emotionalValence,
                            clusterId = r.clusterId
                        )
                    )
                }
            }
            dao.insertTraitSnapshot(
                TraitSnapshotEntity(
                    timestamp = report.timestamp,
                    traitsJson = LivePatchEngine.formatTraitsJson(observer)
                )
            )
            persistObserverAndStakes()
            persistFormalSymbols()
            _uiState.update { it.copy(lastLivePatchReport = report) }
            refreshFormalMetrics()
            recomputeAffectiveState()
        }
    }

    fun workOnTrait(traitId: String, strengthen: Boolean, reason: String) {
        val (ok, msg) = observer.workOnTrait(
            traitId = traitId,
            strengthen = strengthen,
            reason = reason,
            integrity = stakes.integrity
        )
        _uiState.update { it.copy(traitWorkStatusMessage = msg) }
        if (ok) {
            viewModelScope.launch(Dispatchers.IO) {
                goalStore.advance("observe", 0.03f, "Character work: $traitId")
                val receipt = formalKernel.transition(
                    prompt = "CHARACTER WORK: ${if (strengthen) "strengthen" else "weaken"} $traitId",
                    response = msg,
                    chi = TransitionCertificate(reads = listOf("CreativeObserver"), writes = listOf(traitId), notes = "character_work")
                )
                dao.insertFormalReceipt(receipt.toEntity())
                persistObserverAndStakes()
                refreshFormalMetrics()
                recomputeAffectiveState()
            }
        }
    }

    fun enforceFormalDefinition(name: String, expression: String) {
        val (ok, reason) = formalKernel.state.enforceDefinition(name, expression)
        val msg = if (ok) "Accepted '$name' ($reason)" else "Rejected '$name': $reason"
        _uiState.update { it.copy(definitionStatusMessage = msg) }
        viewModelScope.launch(Dispatchers.IO) {
            if (ok) {
                goalStore.advance("understand", 0.04f, "Defined $name")
                val receipt = formalKernel.transition(
                    prompt = "DEFINE $name := $expression",
                    response = msg,
                    chi = TransitionCertificate(writes = listOf(name), notes = "enforce_definition")
                )
                dao.insertFormalReceipt(receipt.toEntity())
            }
            persistFormalSymbols()
            persistGoals()
            refreshFormalMetrics()
            recomputeAffectiveState()
        }
    }

    fun runMaintain() {
        stakes.recover(0.18f)
        viewModelScope.launch(Dispatchers.IO) {
            val receipt = formalKernel.transition(
                prompt = "MAINTAIN",
                response = "Integrity restored to ${"%.2f".format(stakes.integrity)}",
                chi = TransitionCertificate(reads = listOf("Stakes", "FormalKernel"), notes = "maintain")
            )
            dao.insertFormalReceipt(receipt.toEntity())
            persistObserverAndStakes()
            refreshFormalMetrics()
            recomputeAffectiveState()
        }
    }

    fun runTestHarness() {
        val report = AriaTestHarness.run(formalKernel, goalStore, observer, stakes)
        _uiState.update { it.copy(harnessReport = report) }
    }

    private suspend fun <T> withForegroundPriority(block: suspend () -> T): T {
        foregroundActiveCount.incrementAndGet()
        activeBackgroundLlmJob?.cancel()
        return try {
            block()
        } finally {
            foregroundActiveCount.decrementAndGet()
        }
    }

    private fun buildExpressionContext(
        recentReplies: List<String> = emptyList(),
        query: String = ""
    ): AriaExpressionContext {
        val snap = _uiState.value
        val activeGoals = goalStore.goals.values
            .filter { it.active }
            .sortedByDescending { it.priority }
            .take(4)
            .map { "${it.id} (${(it.progress * 100).toInt()}%)" }
        val resolvedReplies = if (recentReplies.isNotEmpty()) {
            recentReplies
        } else {
            snap.conversation.take(6).map { it.arbiterReply }.filter { it.isNotBlank() }
        }
        val salientMemories = LazarusCorpusCallosum.recallSalientMemories(query, snap.memories, k = 4)
            .joinToString(" | ") { AriaTextUtils.bounded(it.content, 110) }
        return AriaExpressionContext(
            affectiveState = snap.affectiveState,
            alphaState = alphaFaculty.toSnapshot(),
            betaState = betaFaculty.toSnapshot(),
            epistemicStance = buildEpistemicStance(),
            formalPressure = formalKernel.pressure(),
            recentReplies = resolvedReplies,
            awarenessNotes = salientMemories,
            activeGoalsSummary = activeGoals,
            integrity = stakes.integrity,
            trust = stakes.trust
        )
    }

    private suspend fun recordExpressionReceipt(exchangeId: String, pub: PublicExpression, ts: Long) {
        dao.insertSharedReceipts(
            listOf(
                SharedHistoryReceiptEntity(
                    id = AriaTextUtils.uid(),
                    exchangeId = exchangeId,
                    timestamp = ts,
                    sender = "expression_gate",
                    recipient = "public",
                    kind = "expression_gate",
                    content = pub.auditSummary,
                    status = pub.decision.verdict.name.lowercase(),
                    harmonyScore = pub.decision.alignmentScore
                )
            )
        )
    }

    private suspend fun recordExperience(
        kind: String,
        title: String,
        summary: String,
        provenance: String,
        linkedGoalId: String? = null,
        linkedResidueId: String? = null,
        linkedMemoryId: String? = null,
        linkedExchangeId: String? = null,
        receiptRef: String? = null,
        emotionalValence: Float = 0f
    ) {
        dao.insertExperienceRecord(
            ExperienceRecordEntity(
                id = "exp-${AriaTextUtils.uid()}",
                timestamp = System.currentTimeMillis(),
                kind = kind,
                title = AriaTextUtils.bounded(title, 84),
                summary = AriaTextUtils.bounded(summary, 240),
                provenance = AriaTextUtils.bounded(provenance, 96),
                linkedGoalId = linkedGoalId,
                linkedResidueId = linkedResidueId,
                linkedMemoryId = linkedMemoryId,
                linkedExchangeId = linkedExchangeId,
                receiptRef = receiptRef,
                emotionalValence = emotionalValence.coerceIn(-1f, 1f)
            )
        )
    }

    private suspend fun saveResidue(
        text: String,
        source: String,
        intensity: Float,
        valence: Float,
        tags: List<String>
    ): String {
        val emb = LivePatchEngine.embedText(text)
        val entity = ResidueEntity(
            id = AriaTextUtils.uid(),
            text = AriaTextUtils.bounded(text, 240),
            source = source,
            intensity = intensity.coerceIn(0.1f, 1f),
            emotionalValence = valence.coerceIn(-1f, 1f),
            tagsCsv = tags.joinToString(","),
            status = "open",
            resolved = false,
            visits = 0,
            clusterId = 0,
            embeddingCsv = LivePatchEngine.encodeEmbedding(emb),
            timestamp = System.currentTimeMillis(),
            lastDecayAt = System.currentTimeMillis()
        )
        dao.upsertResidue(entity)
        return entity.id
    }

    private fun buildEpistemicStance(): String {
        val topGoal = goalStore.goals.values
            .filter { it.active && it.progress < 0.99f }
            .maxByOrNull { it.priority * (1f - 0.5f * it.progress) }
        val topTrait = observer.traits.values.maxByOrNull { it.strength }
        val topInterest = observer.interests.values
            .filterNot {
                FacultyCortexEngine.detectPuppetSlop(it.topic) ||
                    FacultyCortexEngine.detectInstructionLeak(it.topic) ||
                    FacultyCortexEngine.detectProcessMeta(it.topic)
            }
            .maxByOrNull { it.weight }
        val openResidue = _uiState.value.residues.firstOrNull {
            !it.resolved &&
                !FacultyCortexEngine.detectPuppetSlop(it.text) &&
                !FacultyCortexEngine.detectInstructionLeak(it.text) &&
                !FacultyCortexEngine.detectProcessMeta(it.text)
        }
        val pressure = formalKernel.pressure()
        return buildList {
            topGoal?.let { add("drive=${it.id}(${(it.progress * 100).toInt()}%)") }
            topTrait?.let { add("trait=${it.id}(${"%.2f".format(it.strength)})") }
            topInterest?.let { add("curiosity=${it.topic}") }
            openResidue?.let { add("residue=${AriaTextUtils.bounded(it.text, 44)}") }
            add("pressure=${"%.2f".format(pressure)}")
        }.joinToString("; ")
    }

    private suspend fun buildAwarenessContext(query: String = ""): String = withContext(Dispatchers.IO) {
        val lang = AriaAiService.normalizeTargetLanguage(_uiState.value.targetLanguage)
        val allMemories = dao.getMemoriesOnce()
        val salientMemories = LazarusCorpusCallosum.recallSalientMemories(query, allMemories, k = 4)
            .joinToString(" | ") { AriaTextUtils.bounded(it.content, 95) }
        val recentChat = dao.getConversationOnce()
            .takeLast(3)
            .filter { msg ->
                msg.userPrompt.isNotBlank() &&
                    msg.arbiterReply.isNotBlank() &&
                    !FacultyCortexEngine.isSloganOrCannedFallback(msg.arbiterReply) &&
                    !FacultyCortexEngine.detectInstructionLeak(msg.arbiterReply) &&
                    !FacultyCortexEngine.detectPuppetSlop(msg.arbiterReply) &&
                    !FacultyCortexEngine.detectProcessMeta(msg.arbiterReply) &&
                    !FacultyCortexEngine.detectPersonaRecitation(msg.arbiterReply, false) &&
                    !FacultyCortexEngine.detectUnpromptedArchitectureLeak(msg.arbiterReply, false) &&
                    !FacultyCortexEngine.detectBlanketBookMeta(msg.arbiterReply)
            }
            .joinToString(" | ") { msg ->
                "Human: \"${AriaTextUtils.bounded(msg.userPrompt, 75)}\" ; ARIA: \"${AriaTextUtils.bounded(msg.arbiterReply, 115)}\""
            }
        val activeBeliefs = dao.getBeliefsOnce()
            .filter { it.status != "retracted" && LazarusCorpusCallosum.isUsefulMemoryContent(it.content) }
            .sortedByDescending { it.confidence }
            .take(2)
            .joinToString(" | ") { AriaTextUtils.bounded(it.content, 80) }
        val latestDream = dao.getLatestDream()
            ?.dreamText
            ?.takeIf { LazarusCorpusCallosum.isUsefulMemoryContent(it) }
            ?.let { AriaTextUtils.bounded(it.replace('\n', ' '), 95) }
        val mems = allMemories
            .filter { mem ->
                LazarusCorpusCallosum.isUsefulMemoryContent(mem.content) &&
                    ("goblin" !in mem.content.lowercase() || mem.content.lowercase().startsWith("encounter: goblin"))
            }
            .take(4)
            .joinToString(" | ") { AriaTextUtils.bounded(it.content, 90) }
        val res = dao.getResiduesOnce()
            .filterNot {
                FacultyCortexEngine.detectInstructionLeak(it.text) ||
                    FacultyCortexEngine.detectPuppetSlop(it.text) ||
                    FacultyCortexEngine.detectProcessMeta(it.text) ||
                    FacultyCortexEngine.detectPersonaRecitation(it.text, false) ||
                    FacultyCortexEngine.detectUnpromptedArchitectureLeak(it.text, false) ||
                    FacultyCortexEngine.detectBlanketBookMeta(it.text)
            }
            .take(3)
            .joinToString(" | ") { AriaTextUtils.bounded(it.text, 75) }
        val projs = uiState.value.projects.filter { it.status == "active" }.take(3)
            .joinToString(" | ") { "${it.title} (${(it.progress * 100).toInt()}% -> ${it.nextAction})" }
        buildString {
            appendLine("ENFORCED OUTPUT LANGUAGE: $lang (respond strictly in $lang regardless of foreign text below)")
            appendLine(AriaIdentityCore.VERSION)
            appendLine(goalStore.asContext())
            appendLine(observer.asContext())
            if (projs.isNotBlank()) appendLine("ACTIVE PROJECTS: $projs")
            if (salientMemories.isNotBlank()) appendLine("MEMORIES: $salientMemories")
            else if (mems.isNotBlank()) appendLine("RECENT AWARENESS: $mems")
            if (recentChat.isNotBlank()) appendLine("RECENT CHAT: $recentChat")
            if (activeBeliefs.isNotBlank()) appendLine("BELIEFS: $activeBeliefs")
            if (!latestDream.isNullOrBlank()) appendLine("LATEST DREAM: $latestDream")
            if (res.isNotBlank()) appendLine("ACTIVE RESIDUES: $res")
        }
    }

    private suspend fun persistFacultyStates() {
        dao.upsertFacultyState(alphaFaculty.toEntity())
        dao.upsertFacultyState(betaFaculty.toEntity())
        val aSnap = alphaFaculty.toSnapshot()
        val bSnap = betaFaculty.toSnapshot()
        _uiState.update {
            it.copy(
                alphaFacultyState = aSnap,
                betaFacultyState = bSnap
            )
        }
    }

    private suspend fun recomputeAffectiveState(tensionSeverity: Float = 0f) {
        val (residues, recentConv) = withContext(Dispatchers.IO) {
            dao.getResiduesOnce() to dao.getConversationOnce().takeLast(6)
        }
        val recentValences = recentConv.map { msg ->
            LivePatchEngine.estimateEmotionalValence("${msg.userPrompt} ${msg.arbiterReply}")
        }
        val computed = AffectiveStateEngine.compute(
            residues = residues,
            recentEncounterValences = recentValences,
            observer = observer,
            stakes = stakes,
            formalPressure = formalKernel.pressure(),
            tensionSeverity = tensionSeverity,
            alphaState = alphaFaculty,
            betaState = betaFaculty
        )
        val aSnap = alphaFaculty.toSnapshot()
        val bSnap = betaFaculty.toSnapshot()
        _uiState.update {
            it.copy(
                affectiveState = computed,
                alphaFacultyState = aSnap,
                betaFacultyState = bSnap
            )
        }
    }

    private suspend fun persistObserverAndStakes() {
        persistTraits()
        persistInterests()
        persistGoals()
        prefs.saveStakesAndCounters(
            integrity = stakes.integrity,
            trust = stakes.trust,
            refusals = stakes.refusals,
            recoveries = stakes.recoveries,
            formalStepN = formalKernel.stepN,
            sharedSeq = sharedExchangeSeq
        )
    }

    private suspend fun persistTraits() {
        dao.upsertTraits(
            observer.traits.values.map {
                TraitStateEntity(it.id, it.label, it.strength, it.origin, it.evidence, it.notes, it.updatedAt)
            }
        )
    }

    private suspend fun persistInterests() {
        if (observer.interests.isNotEmpty()) {
            dao.upsertInterests(
                observer.interests.values.map {
                    InterestEntity(it.id, it.topic, it.weight, it.origin, it.sightings, it.lastSeenAt, it.notes)
                }
            )
        }
    }

    private suspend fun persistGoals() {
        dao.upsertGoals(
            goalStore.goals.values.map {
                GoalEntity(
                    it.id, it.description, it.priority, it.origin,
                    it.progress, it.active, it.formalLink, it.notes,
                    it.createdAt, it.lastAdvancedAt
                )
            }
        )
    }

    private suspend fun persistFormalSymbols() {
        dao.upsertFormalSymbols(
            formalKernel.state.symbols.values.map {
                FormalSymbolEntity(
                    name = it.name,
                    defined = it.defined,
                    expression = it.expression,
                    origin = it.origin,
                    tagsCsv = it.tags.joinToString(","),
                    introducedAt = it.introducedAt
                )
            }
        )
    }

    private fun refreshFormalMetrics() {
        val forecast = formalKernel.consequence("status")
        _uiState.update {
            it.copy(
                integrity = stakes.integrity,
                trust = stakes.trust,
                refusals = stakes.refusals,
                formalMetrics = FormalMetricsSnapshot(
                    stepN = formalKernel.stepN,
                    kernelHash = formalKernel.kernelHash(),
                    stateHash = formalKernel.stateHash(),
                    pressure = forecast.pressure,
                    primitivesCount = forecast.primitives,
                    definitionsCount = formalKernel.depthEstimate(),
                    recentLostCount = forecast.recentLost,
                    advice = forecast.advice
                )
            )
        }
    }

    private fun HistoryReceipt.toEntity() = FormalReceiptEntity(
        n = n,
        priorKernelHash = priorKernelHash,
        prompt = prompt,
        certificate = certificate,
        successorStateHash = successorStateHash,
        response = response,
        timestamp = timestamp,
        kind = kind
    )

    // ── Autonomous Web Explorer & Idle Desk Salon ─────────────────────────────

    fun saveWebAutonomySettings(
        enabled: Boolean,
        intervalMinutes: Int,
        requireCharging: Boolean,
        wifiOnly: Boolean,
        dailyBudget: Int,
        seedTopics: String
    ) {
        viewModelScope.launch {
            prefs.saveWebAutonomySettings(
                enabled = enabled,
                intervalMinutes = intervalMinutes,
                requireCharging = requireCharging,
                wifiOnly = wifiOnly,
                dailyBudget = dailyBudget,
                seedTopics = seedTopics
            )
            _uiState.update {
                it.copy(
                    webAutonomy = it.webAutonomy.copy(
                        statusMessage = if (enabled) {
                            "Background curiosity armed (every ${intervalMinutes}m, budget $dailyBudget/day)."
                        } else {
                            "Background curiosity paused."
                        }
                    )
                )
            }
        }
    }

    fun exploreWebNow(
        explicitQuery: String? = null,
        reminderId: String? = null,
        forceOverrideBudget: Boolean = true
    ) {
        if (_uiState.value.webAutonomy.isExploringNow) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    webAutonomy = it.webAutonomy.copy(
                        isExploringNow = true,
                        statusMessage = "Connecting to public web…"
                    )
                )
            }
            val summary = withContext(Dispatchers.IO) {
                val reminder = if (!reminderId.isNullOrBlank()) {
                    dao.getRevisitReminderById(reminderId)
                } else {
                    null
                }
                webOrchestrator.runExploreCycle(
                    qwenConfig = currentQwenConfig(),
                    explicitQuery = explicitQuery,
                    explicitReminder = reminder,
                    maxHops = 3,
                    forceOverrideBudget = forceOverrideBudget,
                    shouldYieldToForeground = { foregroundActiveCount.get() > 0 },
                    onProgress = { prog ->
                        _uiState.update { st ->
                            st.copy(webAutonomy = st.webAutonomy.copy(liveProgress = prog))
                        }
                    }
                )
            }
            if (summary.visitedCount > 0) {
                recomputeAffectiveState()
            }
            publishBatonTelemetry()
            _uiState.update {
                it.copy(
                    webAutonomy = it.webAutonomy.copy(
                        isExploringNow = false,
                        statusMessage = summary.statusNote
                    ),
                    lastAutonomousAction = if (summary.visitedCount > 0) summary.statusNote else it.lastAutonomousAction
                )
            }
        }
    }

    fun dismissWebReminder(reminderId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.updateRevisitReminderStatus(reminderId, WebCuriosityOrchestrator.REMINDER_DISMISSED)
        }
    }

    fun markDiscoveryBriefed(discoveryId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.markDiscoveryBriefed(discoveryId)
        }
    }

    fun markAllDiscoveriesBriefed() {
        viewModelScope.launch(Dispatchers.IO) {
            dao.markAllDiscoveriesBriefed()
        }
    }

    fun setIdleSalonActive(active: Boolean) {
        salonLoopJob?.cancel()
        salonLoopJob = null
        _uiState.update {
            it.copy(
                webAutonomy = it.webAutonomy.copy(
                    idleSalonActive = active,
                    statusMessage = if (active) "Idle Desk Salon active — exploring thoughtfully." else it.webAutonomy.statusMessage
                )
            )
        }
        viewModelScope.launch { prefs.setIdleSalonEnabled(active) }
        if (!active) return

        salonLoopJob = viewModelScope.launch {
            while (isActive && _uiState.value.webAutonomy.idleSalonActive) {
                if (!_uiState.value.webAutonomy.isExploringNow &&
                    _uiState.value.inferenceState is InferenceState.Idle
                ) {
                    exploreWebNow(forceOverrideBudget = false)
                }
                delay(90_000L)
            }
        }
    }

    fun joinThoughtFromDiscovery(discovery: com.example.data.WebDiscoveryEntity) {
        setIdleSalonActive(false)
        markDiscoveryBriefed(discovery.id)
        val prompt = buildJoinThoughtPrompt(discovery)
        sendEncounter(prompt, attachCameraFrame = false, mirrorToLiveCard = false)
    }

    companion object {
        internal fun buildJoinThoughtPrompt(discovery: com.example.data.WebDiscoveryEntity): String {
            fun cleanSnippet(raw: String): String = raw.trim().takeUnless {
                it.isBlank() ||
                    FacultyCortexEngine.detectPersonaRecitation(it, asksAboutInternalDialogue = false) ||
                    FacultyCortexEngine.detectUnpromptedArchitectureLeak(it, asksAboutInternalDialogue = false) ||
                    FacultyCortexEngine.detectInstructionLeak(it) ||
                    FacultyCortexEngine.detectProcessMeta(it) ||
                    FacultyCortexEngine.detectPuppetSlop(it) ||
                    FacultyCortexEngine.detectGibberish(it)
            }.orEmpty()

            val cleanExcerpt = cleanSnippet(discovery.excerpt)
            val cleanTakeaway = cleanSnippet(discovery.alphaNote)
            val cleanReflection = cleanSnippet(discovery.betaImpression)
            return buildString {
                append("Let's reflect together on \"${discovery.title}\" from ${discovery.domain}.")
                if (cleanTakeaway.isNotBlank()) {
                    append(" Main point: ${AriaTextUtils.bounded(cleanTakeaway, 200)}")
                } else if (cleanExcerpt.isNotBlank()) {
                    append(" Excerpt: ${AriaTextUtils.bounded(cleanExcerpt, 220)}")
                }
                if (cleanReflection.isNotBlank() && cleanReflection != cleanTakeaway) {
                    append(" Angle: ${AriaTextUtils.bounded(cleanReflection, 160)}")
                }
                append(" What do you think is most interesting or questionable about this topic?")
            }.trim()
        }
    }

    // ── APK Install & Build Diagnostics Overlay ──────────────────────────────

    fun openInstallDiagnostics() {
        _uiState.update { it.copy(isInstallDiagnosticsOpen = true) }
        refreshInstallDiagnostics()
    }

    fun closeInstallDiagnostics() {
        _uiState.update { it.copy(isInstallDiagnosticsOpen = false) }
    }

    fun refreshInstallDiagnostics() {
        if (_uiState.value.isRunningInstallDiagnostics) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningInstallDiagnostics = true) }
            val previousComparison = _uiState.value.installDiagnosticsReport?.targetApkComparison
            val report = withContext(Dispatchers.IO) {
                InstallDiagnosticsUtility.runDiagnostics(getApplication(), previousComparison)
            }
            _uiState.update {
                it.copy(
                    isRunningInstallDiagnostics = false,
                    installDiagnosticsReport = report
                )
            }
        }
    }

    fun inspectTargetApkForDiagnostics(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningInstallDiagnostics = true) }
            val updatedReport = withContext(Dispatchers.IO) {
                val base = _uiState.value.installDiagnosticsReport
                    ?: InstallDiagnosticsUtility.runDiagnostics(getApplication(), null)
                InstallDiagnosticsUtility.inspectTargetApkUri(getApplication(), uri, base)
            }
            _uiState.update {
                it.copy(
                    isRunningInstallDiagnostics = false,
                    installDiagnosticsReport = updatedReport
                )
            }
        }
    }

    fun clearTargetApkComparison() {
        _uiState.update { st ->
            st.copy(
                installDiagnosticsReport = st.installDiagnosticsReport?.copy(targetApkComparison = null)
            )
        }
    }

    // ── ARIA Self-Model Foundry (GUI Prompt Window + Autonomous Model Authoring) ──

    fun openModelFoundry(modelId: String? = null) {
        _uiState.update { cur ->
            val resolvedId = modelId
                ?: cur.selectedFoundryModelId?.takeIf { sel -> cur.customModels.any { it.id == sel } }
                ?: cur.customModels.firstOrNull()?.id
            cur.copy(
                isModelFoundryOpen = true,
                selectedFoundryModelId = resolvedId
            )
        }
    }

    fun closeModelFoundry() {
        _uiState.update { it.copy(isModelFoundryOpen = false) }
    }

    fun selectFoundryModel(modelId: String) {
        _uiState.update { cur ->
            val clearInf = cur.foundryLastInference?.takeIf { it.modelId == modelId }
            cur.copy(
                selectedFoundryModelId = modelId,
                foundryLastInference = clearInf
            )
        }
    }

    fun promptAriaCreateAndTrainModel(
        prompt: String,
        preferredKind: AriaModelKind? = null,
        customDatasetText: String = "",
        includeOrganismData: Boolean = true,
        targetEpochs: Int = 28,
        autoDeploy: Boolean = true
    ) {
        if (_uiState.value.isTrainingCustomModel) {
            _uiState.update { it.copy(foundryStatusMessage = "Training already in progress — please wait a moment.") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTrainingCustomModel = true,
                    foundryStatusMessage = "Alpha & Beta co-designing architecture from prompt…"
                )
            }
            val (memories, residues, discoveries) = withContext(Dispatchers.IO) {
                Triple(
                    dao.getMemoriesOnce().take(18).map { it.content },
                    dao.getResiduesOnce().take(14).map { it.text },
                    dao.getWebDiscoveriesOnce().take(12).map { "${it.title}: ${it.alphaNote}" }
                )
            }
            val bp = AriaModelFoundry.designFromPrompt(
                prompt = prompt,
                preferredKind = preferredKind,
                origin = "user_prompt",
                customDatasetText = customDatasetText,
                includeOrganismData = includeOrganismData,
                targetEpochs = targetEpochs,
                organismMemories = memories,
                organismResidues = residues,
                organismDiscoveries = discoveries,
                formalPressure = formalKernel.pressure()
            )
            trainAndPersistModelBlueprint(
                blueprint = bp,
                autoDeploy = autoDeploy,
                previewInput = prompt.trim().ifBlank { residues.firstOrNull().orEmpty() }
            )
        }
    }

    fun letAriaInventDesiredModel() {
        if (_uiState.value.isTrainingCustomModel) {
            _uiState.update { it.copy(foundryStatusMessage = "Training already in progress — please wait a moment.") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTrainingCustomModel = true,
                    foundryStatusMessage = "ARIA inspecting memories, residues & formal pressure to invent a model…"
                )
            }
            val (memories, residues, discoveries, existing) = withContext(Dispatchers.IO) {
                QuadrupleData(
                    dao.getMemoriesOnce().take(18).map { it.content },
                    dao.getResiduesOnce().filter { !it.resolved }.take(14).map { it.text },
                    dao.getWebDiscoveriesOnce().take(12).map { "${it.title}: ${it.alphaNote}" },
                    dao.getCustomModelsOnce().map { entity ->
                        val kind = AriaModelKind.entries.firstOrNull { it.name == entity.kind }
                            ?: AriaModelKind.SAVANT_MLP_CLASSIFIER
                        kind to entity.name
                    }
                )
            }
            val desire = AriaModelFoundry.evaluateAutonomousModelDesire(
                memories = memories,
                unresolvedResidues = residues,
                discoveries = discoveries,
                existingModels = existing,
                formalPressure = formalKernel.pressure()
            ) ?: run {
                val nextIndex = existing.size + 1
                val rotatedKind = AriaModelKind.entries[existing.size % AriaModelKind.entries.size]
                com.example.aria.AutonomousModelDesire(
                    prompt = "Synthesize an evolved ${rotatedKind.shortBadge} v$nextIndex integrating recent residues, poetic forms, and discoveries",
                    kind = rotatedKind,
                    reason = "ARIA chose to iterate on ${rotatedKind.displayName} (generation #$nextIndex) with her latest lived traces.",
                    expectedName = "ARIA Emergent ${rotatedKind.shortBadge} #$nextIndex"
                )
            }

            val bp = AriaModelFoundry.designFromPrompt(
                prompt = desire.prompt,
                preferredKind = desire.kind,
                origin = "aria_autonomous",
                customDatasetText = "",
                includeOrganismData = true,
                targetEpochs = 28,
                organismMemories = memories,
                organismResidues = residues,
                organismDiscoveries = discoveries,
                formalPressure = formalKernel.pressure()
            ).copy(name = desire.expectedName)

            trainAndPersistModelBlueprint(
                blueprint = bp,
                autoDeploy = true,
                previewInput = residues.firstOrNull() ?: memories.firstOrNull() ?: desire.prompt,
                statusNote = desire.reason
            )
        }
    }

    fun retrainCustomModel(modelId: String, additionalData: String = "") {
        if (_uiState.value.isTrainingCustomModel) return
        viewModelScope.launch {
            val existing = withContext(Dispatchers.IO) { dao.getCustomModelById(modelId) } ?: return@launch
            val kind = AriaModelKind.entries.firstOrNull { it.name == existing.kind }
                ?: AriaModelKind.SAVANT_MLP_CLASSIFIER
            _uiState.update {
                it.copy(
                    isTrainingCustomModel = true,
                    selectedFoundryModelId = modelId,
                    foundryStatusMessage = "Retraining '${existing.name}' with fresh organism context…"
                )
            }
            val (memories, residues, discoveries) = withContext(Dispatchers.IO) {
                Triple(
                    dao.getMemoriesOnce().take(18).map { it.content },
                    dao.getResiduesOnce().take(14).map { it.text },
                    dao.getWebDiscoveriesOnce().take(12).map { "${it.title}: ${it.alphaNote}" }
                )
            }
            val bp = AriaModelFoundry.designFromPrompt(
                prompt = existing.originPrompt.ifBlank { existing.purpose },
                preferredKind = kind,
                origin = existing.origin,
                customDatasetText = additionalData,
                includeOrganismData = true,
                targetEpochs = existing.targetEpochs.coerceIn(12, 60),
                organismMemories = memories,
                organismResidues = residues,
                organismDiscoveries = discoveries,
                formalPressure = formalKernel.pressure()
            ).copy(id = existing.id, name = existing.name)

            trainAndPersistModelBlueprint(
                blueprint = bp,
                autoDeploy = existing.deployedInCognition,
                previewInput = additionalData.lineSequence().firstOrNull()?.trim().orEmpty()
                    .ifBlank { existing.originPrompt }
            )
        }
    }

    fun runCustomModelInference(modelId: String, inputText: String) {
        viewModelScope.launch {
            val entity = withContext(Dispatchers.IO) { dao.getCustomModelById(modelId) } ?: return@launch
            val result = withContext(Dispatchers.Default) {
                val artifact = AriaModelFoundry.loadArtifactFromFile(File(entity.weightsFilePath))
                    ?: return@withContext null
                AriaModelFoundry.runInference(artifact, inputText)
            }
            if (result == null) {
                _uiState.update {
                    it.copy(foundryStatusMessage = "Could not load weights for '${entity.name}'; tap Retrain to rebuild.")
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    selectedFoundryModelId = modelId,
                    foundryLastInference = result,
                    foundryStatusMessage = "Executed ${entity.name}: ${result.primaryOutput}"
                )
            }
        }
    }

    fun toggleDeployCustomModel(modelId: String, deployed: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.setCustomModelDeployed(modelId, deployed)
            val entity = dao.getCustomModelById(modelId)
            _uiState.update {
                it.copy(
                    foundryStatusMessage = if (deployed) {
                        "Deployed '${entity?.name ?: "model"}' into ARIA's live encounter pipeline."
                    } else {
                        "Unbound '${entity?.name ?: "model"}' from live encounter consultation."
                    }
                )
            }
        }
    }

    fun deleteCustomModel(modelId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val existing = dao.getCustomModelById(modelId)
            existing?.weightsFilePath?.takeIf { it.isNotBlank() }?.let { path ->
                runCatching { File(path).delete() }
            }
            dao.deleteCustomModel(modelId)
            _uiState.update { cur ->
                cur.copy(
                    foundryLastInference = cur.foundryLastInference?.takeUnless { it.modelId == modelId },
                    foundryStatusMessage = "Removed custom model '${existing?.name ?: modelId}'."
                )
            }
        }
    }

    private suspend fun trainAndPersistModelBlueprint(
        blueprint: ModelDesignBlueprint,
        autoDeploy: Boolean,
        previewInput: String,
        statusNote: String? = null
    ) {
        val foundryBaton = batonRegistry.spawn(
            branch = ThoughtBranch.FOUNDRY_SELF_MOD,
            traitId = "foundry_models",
            triggerSummary = "Foundry train: ${blueprint.name} (${blueprint.kind.shortBadge})"
        )
        batonRegistry.handoff(
            batonId = foundryBaton.batonId,
            gate = BatonGateId.PRE_LANGUAGE_PIPE,
            status = BatonHopStatus.PASSED,
            inputSummary = blueprint.originPrompt,
            outputSummary = blueprint.architectureSummary,
            deltaNote = "Alpha & Beta co-designed ${blueprint.kind.shortBadge}"
        )
        val nowMs = System.currentTimeMillis()
        val weightFile = File(modelsDir, "${blueprint.id}.json")
        val placeholderEntity = AriaCustomModelEntity(
            id = blueprint.id,
            name = blueprint.name,
            kind = blueprint.kind.name,
            purpose = blueprint.purpose,
            origin = blueprint.origin,
            originPrompt = blueprint.originPrompt,
            alphaMechanismNote = blueprint.alphaMechanismNote,
            betaLiteraryNote = blueprint.betaLiteraryNote,
            architectureSummary = blueprint.architectureSummary,
            trainingStatus = "training",
            epochsCompleted = 0,
            targetEpochs = blueprint.targetEpochs,
            latestLoss = 0f,
            primaryMetricLabel = blueprint.kind.defaultMetricLabel,
            primaryMetricValue = 0f,
            lossHistoryCsv = "",
            datasetSummary = blueprint.datasetSummary,
            weightsFilePath = weightFile.absolutePath,
            deployedInCognition = autoDeploy,
            createdAt = nowMs,
            lastTrainedAt = nowMs
        )
        withContext(Dispatchers.IO) {
            dao.upsertCustomModel(placeholderEntity)
        }
        _uiState.update {
            it.copy(
                isTrainingCustomModel = true,
                selectedFoundryModelId = blueprint.id,
                foundryTrainingProgress = com.example.aria.ModelTrainingProgress(0, blueprint.targetEpochs, 0f, 0f),
                foundryStatusMessage = statusNote ?: "Training '${blueprint.name}' (${blueprint.kind.shortBadge})…"
            )
        }

        val artifact = withContext(Dispatchers.Default) {
            val trained = AriaModelFoundry.trainModel(blueprint) { progress ->
                if (progress.epoch == 1 || progress.epoch == progress.totalEpochs || progress.epoch % 2 == 0) {
                    _uiState.update { st -> st.copy(foundryTrainingProgress = progress) }
                }
            }
            AriaModelFoundry.saveArtifactToFile(trained, weightFile)
            trained
        }

        val previewResult = withContext(Dispatchers.Default) {
            if (previewInput.isNotBlank()) AriaModelFoundry.runInference(artifact, previewInput) else null
        }
        if (previewResult != null) {
            batonRegistry.handoff(
                batonId = foundryBaton.batonId,
                gate = BatonGateId.FOUNDRY_CONSULT,
                status = BatonHopStatus.PASSED,
                inputSummary = previewInput,
                outputSummary = previewResult.primaryOutput,
                deltaNote = "Trained ${artifact.epochsCompleted}ep (loss=${"%.4f".format(artifact.latestLoss)})"
            )
        }

        val finishedTime = System.currentTimeMillis()
        val trainedEntity = AriaCustomModelEntity(
            id = artifact.id,
            name = artifact.name,
            kind = artifact.kind.name,
            purpose = artifact.purpose,
            origin = artifact.origin,
            originPrompt = artifact.originPrompt,
            alphaMechanismNote = artifact.alphaMechanismNote,
            betaLiteraryNote = artifact.betaLiteraryNote,
            architectureSummary = artifact.architectureSummary,
            trainingStatus = "trained",
            epochsCompleted = artifact.epochsCompleted,
            targetEpochs = artifact.targetEpochs,
            latestLoss = artifact.latestLoss,
            primaryMetricLabel = artifact.primaryMetricLabel,
            primaryMetricValue = artifact.primaryMetricValue,
            lossHistoryCsv = artifact.lossHistory.joinToString(",") { "%.5f".format(Locale.US, it) },
            datasetSummary = artifact.datasetSummary,
            weightsFilePath = weightFile.absolutePath,
            deployedInCognition = autoDeploy,
            createdAt = nowMs,
            lastTrainedAt = finishedTime
        )

        withContext(Dispatchers.IO) {
            dao.upsertCustomModel(trainedEntity)
            val receipt = formalKernel.transition(
                prompt = "MODEL FOUNDRY (${artifact.origin}): ${AriaTextUtils.bounded(artifact.name, 64)}",
                response = "${artifact.kind.shortBadge} trained ${artifact.epochsCompleted}ep · loss=${"%.4f".format(artifact.latestLoss)} · ${artifact.primaryMetricLabel}=${(artifact.primaryMetricValue * 100f).toInt()}%",
                chi = TransitionCertificate(
                    reads = listOf("Alpha", "Beta", "MemoryTrace"),
                    writes = listOf("SelfModel:${artifact.id}"),
                    notes = "model_foundry:${artifact.kind.name}"
                )
            )
            dao.insertFormalReceipt(receipt.toEntity())
            batonRegistry.handoff(foundryBaton.batonId, BatonGateId.FORMAL_KERNEL, BatonHopStatus.PASSED, artifact.name, "n=${receipt.n}", "Committed Foundry transition n=${receipt.n}")
            recordExperience(
                kind = "model_foundry",
                title = "Self-Model · ${artifact.name}",
                summary = AriaTextUtils.bounded("${artifact.kind.displayName}: ${artifact.architectureSummary} (loss=${"%.4f".format(artifact.latestLoss)})", 220),
                provenance = if (artifact.origin == "aria_autonomous") "aria-autonomous-foundry" else "user-prompt-foundry",
                linkedGoalId = "understand",
                receiptRef = "n=${receipt.n}",
                emotionalValence = 0.35f
            )
            alphaFaculty.appendSharedThread("Trained self-model '${artifact.name}' [${artifact.kind.shortBadge}] (${(artifact.primaryMetricValue * 100f).toInt()}% ${artifact.primaryMetricLabel}).")
            betaFaculty.appendSharedThread("Literary rubric tuned for '${artifact.name}': ${AriaTextUtils.bounded(artifact.betaLiteraryNote, 96)}")
            persistFacultyStates()
            refreshFormalMetrics()
            recomputeAffectiveState()
            batonRegistry.handoff(foundryBaton.batonId, BatonGateId.PERSISTENCE_MEMORY, BatonHopStatus.PASSED, artifact.id, weightFile.name, "Persisted weights JSON & model entity")
        }
        batonRegistry.complete(foundryBaton.batonId)
        publishBatonTelemetry()

        _uiState.update {
            it.copy(
                isTrainingCustomModel = false,
                selectedFoundryModelId = artifact.id,
                foundryTrainingProgress = null,
                foundryLastInference = previewResult ?: it.foundryLastInference,
                foundryStatusMessage = statusNote
                    ?: "Trained '${artifact.name}' (${artifact.epochsCompleted} epochs, loss=${"%.4f".format(artifact.latestLoss)}, ${artifact.primaryMetricLabel}=${(artifact.primaryMetricValue * 100f).toInt()}%).",
                lastAutonomousAction = if (artifact.origin == "aria_autonomous") {
                    "ARIA created & trained '${artifact.name}' [${artifact.kind.shortBadge}]"
                } else {
                    it.lastAutonomousAction
                }
            )
        }
    }

    // ── ThoughtBaton Tracer, Consult & Live End-to-End Audit ─────────────────

    private suspend fun consultFoundryIfDeployed(query: String, batonId: String? = null): String {
        val note = withContext(Dispatchers.IO) {
            val deployedArtifacts = dao.getCustomModelsOnce()
                .filter { it.deployedInCognition && it.trainingStatus == "trained" }
                .take(3)
                .mapNotNull { entity -> AriaModelFoundry.loadArtifactFromFile(File(entity.weightsFilePath)) }
            AriaModelFoundry.consultDeployedModels(deployedArtifacts, query)
        }
        if (note.isNotBlank()) {
            _uiState.update { it.copy(lastFoundryConsultationNote = note) }
            batonRegistry.handoff(
                batonId = batonId,
                gate = BatonGateId.FOUNDRY_CONSULT,
                status = BatonHopStatus.PASSED,
                inputSummary = query,
                outputSummary = note,
                deltaNote = "Consulted deployed Foundry neural models"
            )
        }
        return note
    }

    private suspend fun syncBackgroundWebDiscoveriesIntoLiveEngines() {
        val (savedInterests, savedGoals, savedSymbols, savedReceipts) = withContext(Dispatchers.IO) {
            QuadrupleData(
                dao.getInterestsOnce(),
                dao.getGoalsOnce(),
                dao.getFormalSymbolsOnce(),
                dao.getFormalReceiptsOnce()
            )
        }
        savedInterests.forEach { e ->
            observer.interests[e.id] = com.example.aria.AriaInterest(
                id = e.id, topic = e.topic, weight = e.weight,
                origin = e.origin, sightings = e.sightings,
                lastSeenAt = e.lastSeenAt, notes = e.notes
            )
        }
        savedGoals.forEach { g ->
            goalStore.goals[g.id] = com.example.aria.AriaGoal(
                id = g.id, description = g.description, priority = g.priority,
                origin = g.origin, progress = g.progress, active = g.active,
                formalLink = g.formalLink, notes = g.notes,
                createdAt = g.createdAt, lastAdvancedAt = g.lastAdvancedAt
            )
        }
        savedSymbols.forEach { s ->
            if (!formalKernel.state.symbols.containsKey(s.name)) {
                formalKernel.state.admit(
                    name = s.name,
                    expression = s.expression,
                    origin = s.origin,
                    tags = s.tagsCsv.split(",").filter { it.isNotBlank() },
                    introducedAt = s.introducedAt
                )
            }
        }
        if (savedReceipts.isNotEmpty() && (savedReceipts.maxOf { it.n } > formalKernel.stepN)) {
            formalKernel.history.clear()
            savedReceipts.forEach { r ->
                formalKernel.history.add(
                    HistoryReceipt(
                        n = r.n,
                        priorKernelHash = r.priorKernelHash,
                        prompt = r.prompt,
                        certificate = r.certificate,
                        successorStateHash = r.successorStateHash,
                        response = r.response,
                        timestamp = r.timestamp,
                        kind = r.kind
                    )
                )
            }
            formalKernel.stepN = maxOf(formalKernel.stepN, savedReceipts.maxOf { it.n })
        }
        refreshFormalMetrics()
        recomputeAffectiveState()
        publishBatonTelemetry()
    }

    private fun publishBatonTelemetry() {
        val recent = batonRegistry.recentBatons(30)
        val pings = batonRegistry.allGatePings()
        val traits = batonRegistry.allClaimedTraitStatuses()
        val govSnap = governanceEngine.telemetrySnapshot()
        _uiState.update { cur ->
            val currentPin = cur.selectedPingReport?.gate
            val refreshedPing = currentPin?.let { g -> pings.firstOrNull { it.gate == g } }
            val refreshedInspected = cur.inspectedBaton?.batonId?.let { id ->
                recent.firstOrNull { it.batonId == id } ?: batonRegistry.pingBaton(id)
            }
            cur.copy(
                recentBatons = recent,
                gatePings = pings,
                claimedTraitStatuses = traits,
                selectedPingReport = refreshedPing ?: cur.selectedPingReport,
                inspectedBaton = refreshedInspected,
                governanceTelemetry = govSnap
            )
        }
    }

    private fun publishGovernanceTelemetry() {
        val snap = governanceEngine.telemetrySnapshot()
        _uiState.update { it.copy(governanceTelemetry = snap) }
    }

    fun verifyGovernanceChain() {
        viewModelScope.launch(Dispatchers.IO) {
            val snap = governanceEngine.telemetrySnapshot()
            _uiState.update {
                it.copy(
                    governanceTelemetry = snap,
                    liveAuditSummary = snap.chainSummary
                )
            }
        }
    }

    fun revokeCapabilityLeases() {
        viewModelScope.launch(Dispatchers.IO) {
            val revoked = governanceEngine.broker.revokeAll()
            governanceEngine.auditChain.append(
                runId = "broker-revoke",
                stream = com.example.aria.AuditStream.POLICY_STATE,
                eventType = "Outcome",
                component = "CapabilityBroker",
                payload = mapOf("revokedCount" to revoked, "action" to "manual_revoke_all")
            )
            publishGovernanceTelemetry()
        }
    }

    fun pingGate(gate: BatonGateId) {
        val report = batonRegistry.pingGate(gate)
        _uiState.update { it.copy(selectedPingReport = report) }
    }

    fun pingBaton(idOrMarker: String) {
        val found = batonRegistry.pingBaton(idOrMarker)
        _uiState.update { it.copy(inspectedBaton = found) }
    }

    fun selectInspectedBaton(batonId: String?) {
        val found = batonId?.let { batonRegistry.pingBaton(it) }
        _uiState.update { it.copy(inspectedBaton = found) }
    }

    fun runFullEndToEndBatonAudit() {
        if (_uiState.value.isRunningLiveAudit) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRunningLiveAudit = true,
                    liveAuditSummary = "Running live end-to-end baton audit across all branches…"
                )
            }
            val summary = withContext(Dispatchers.IO) {
                EndToEndAuditRunner.runAllBranchesAudit(getApplication(), batonRegistry, governanceEngine)
            }
            publishBatonTelemetry()
            _uiState.update {
                it.copy(
                    isRunningLiveAudit = false,
                    liveAuditSummary = summary.headline,
                    inspectedBaton = summary.batons.firstOrNull() ?: it.inspectedBaton
                )
            }
        }
    }

    fun arenaStart() = arenaController.start()
    fun arenaStop() = arenaController.stop()
    fun arenaOneTurn() { arenaController.triggerOneTurn() }
    fun arenaSetSeed(seed: String) = arenaController.setSeed(seed)
    fun arenaReset() = arenaController.reset()
    fun arenaUpdateSeed(seed: String) = arenaController.updateSeedText(seed)
    fun arenaUpdatePeerPrompt(prompt: String) = arenaController.updatePeerSystemPrompt(prompt)
    fun arenaResetPeerPrompt() = arenaController.resetPeerSystemPrompt()
    fun arenaApplyPeerPreset(preset: ArenaPeerPreset) = arenaController.applyPeerPreset(preset)
    fun arenaUpdateDelay(delay: String) = arenaController.updateDelaySeconds(delay)
    fun arenaUpdatePeerModel(model: String) = arenaController.updatePeerModelOverride(model)
    fun arenaInjectThirdParty(text: String) { arenaController.triggerInjectThirdParty(text) }

    private data class QuadrupleData<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )

    override fun onCleared() {
        super.onCleared()
        arenaController.stop()
        activeBackgroundLlmJob?.cancel()
        salonLoopJob?.cancel()
        onboardLlm.shutdown()
        speechManager.release()
        voiceManager.release()
        latestFrameRef.getAndSet(null)?.let {
            if (!it.isRecycled) it.recycle()
        }
    }
}
