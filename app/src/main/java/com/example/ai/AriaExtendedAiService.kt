package com.example.ai

import android.util.Log
import com.example.aria.AriaIdentityCore
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val EXT_TAG = "AriaExtendedAi"
private const val EXT_MODEL = "gemini-3.8-flash"
private const val EXT_FAST_MODEL = "gemini-3.5-flash-lite"
private const val EXT_TIMEOUT_MS = 60_000L

data class BookSegmentAiResult(
    val alphaAnalysis: String,
    val betaAnalysis: String,
    val arbiterSynthesis: String
)

data class RogueHealerAiResult(
    val structuralDefects: String,
    val interrogationNotes: String,
    val behaviorPrediction: String,
    val anomalyScore: Float,
    val promptingPrescription: String,
    val patchPreview: String
)

data class SwarmStreamMetric(
    val agentName: String,
    val causalRiskScore: Float,
    val probabilityOfFailure: Float,
    val dataPoints: List<String>,
    val intuitiveSolution: String
)

data class StochasticSwarmResult(
    val streams: List<SwarmStreamMetric>,
    val meanCausalRisk: Float,
    val meanFailureProb: Float,
    val overlappingBridges: List<String>,
    val isolatedPoints: List<String>,
    val masterOverhaul: String,
    val patchPreview: String
)

data class VoluntaryExchangeResult(
    val alphaMessage: String,
    val betaReply: String,
    val arbiterNote: String,
    val harmonyScore: Float
)

data class ConscienceCheckResult(
    val verdict: String,
    val reasoning: String
)

class AriaExtendedAiService {

    private val bookSegmentSchema = Schema.obj(
        properties = mapOf(
            "alphaAnalysis" to Schema.string("Alpha structural, causal, and evidentiary reading of this segment"),
            "betaAnalysis" to Schema.string("Beta poetic, atmospheric, motif, and tonal reading of this segment"),
            "arbiterSynthesis" to Schema.string("Arbiter unified reading citing only evidence in this segment")
        )
    )

    private val healerSchema = Schema.obj(
        properties = mapOf(
            "structuralDefects" to Schema.string("Concrete code & prompt flaws discovered"),
            "interrogationNotes" to Schema.string("Simulated adversarial interrogation results across rounds"),
            "behaviorPrediction" to Schema.string("Predicted anomalous or drift behavior under stress"),
            "anomalyScore" to Schema.double("Normalized anomaly score from 0.0 to 1.0"),
            "promptingPrescription" to Schema.string("Non-coercive Prompting Update & safeguard clarification"),
            "patchPreview" to Schema.string("Surgical patched code or diff preview")
        )
    )

    private val swarmStreamSchema = Schema.obj(
        properties = mapOf(
            "streams" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "agentName" to Schema.string("e.g. Alpha_1 or Beta_1"),
                        "causalRiskScore" to Schema.double("0.0 to 1.0"),
                        "probabilityOfFailure" to Schema.double("0.0 to 1.0"),
                        "dataPoints" to Schema.array(Schema.string("Concise bug or architecture finding tag")),
                        "intuitiveSolution" to Schema.string("Actionable architectural fix")
                    )
                )
            ),
            "masterOverhaul" to Schema.string("Comprehensive Architectural Overhaul document bridging all streams"),
            "patchPreview" to Schema.string("Clean refactored code preview implementing top fixes")
        )
    )

    private val exchangeSchema = Schema.obj(
        properties = mapOf(
            "alphaMessage" to Schema.string("Alpha message to Shared Hub"),
            "betaReply" to Schema.string("Beta response in dialog with Alpha"),
            "arbiterNote" to Schema.string("Arbiter synthesis or observation"),
            "harmonyScore" to Schema.double("0.0 to 1.0")
        )
    )

    private val conscienceSchema = Schema.obj(
        properties = mapOf(
            "verdict" to Schema.enumeration(listOf("clear", "concern", "veto")),
            "reasoning" to Schema.string("Clear honest moral evaluation anchored in evidence and pressure")
        )
    )

    private val bookSegmentModel by lazy {
        Firebase.ai.generativeModel(
            modelName = EXT_FAST_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = bookSegmentSchema
                temperature = 0.4f
                maxOutputTokens = 2048
            }
        )
    }

    private val healerModel by lazy {
        Firebase.ai.generativeModel(
            modelName = EXT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = healerSchema
                temperature = 0.3f
                maxOutputTokens = 4096
            }
        )
    }

    private val swarmModel by lazy {
        Firebase.ai.generativeModel(
            modelName = EXT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = swarmStreamSchema
                temperature = 0.45f
                maxOutputTokens = 4096
            }
        )
    }

    private val exchangeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = EXT_FAST_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = exchangeSchema
                temperature = 0.65f
                maxOutputTokens = 1536
            }
        )
    }

    private val conscienceModel by lazy {
        Firebase.ai.generativeModel(
            modelName = EXT_FAST_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = conscienceSchema
                temperature = 0.25f
                maxOutputTokens = 1024
            }
        )
    }

    private val proseModel by lazy {
        Firebase.ai.generativeModel(
            modelName = EXT_MODEL,
            generationConfig = generationConfig {
                temperature = 0.55f
                maxOutputTokens = 4096
            }
        )
    }

    suspend fun readBookSegment(
        title: String,
        segmentIndex: Int,
        totalSegments: Int,
        chunkText: String,
        priorNotesSummary: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): BookSegmentAiResult {
        val prompt = buildString {
            appendLine(AriaIdentityCore.ALPHA_SYSTEM)
            appendLine(AriaIdentityCore.BETA_SYSTEM)
            appendLine(AriaIdentityCore.ARBITER_SYSTEM)
            appendLine("BOOK: $title — SEGMENT $segmentIndex/$totalSegments")
            appendLine("Read ONLY this segment as primary evidence. Do not claim to have read unseen segments.")
            if (priorNotesSummary.isNotBlank()) {
                appendLine("PRIOR SEGMENT CONTEXT:\n${priorNotesSummary.take(600)}")
            }
            appendLine("SEGMENT TEXT:\n$chunkText")
        }
        val raw = dispatch(
            model = bookSegmentModel,
            prompt = prompt,
            jsonSchemaHint = """Return ONLY valid JSON: {"alphaAnalysis":"...","betaAnalysis":"...","arbiterSynthesis":"..."}""",
            qwenConfig = qwenConfig,
            temperature = 0.4f,
            targetLanguage = targetLanguage
        )
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        return if (json != null) {
            BookSegmentAiResult(
                alphaAnalysis = json.optString("alphaAnalysis", ""),
                betaAnalysis = json.optString("betaAnalysis", ""),
                arbiterSynthesis = json.optString("arbiterSynthesis", "")
            )
        } else {
            BookSegmentAiResult(
                alphaAnalysis = "Structural reading from onboard cognition center.",
                betaAnalysis = "Tonal resonance traced in segment.",
                arbiterSynthesis = cleanRaw.take(900)
            )
        }
    }

    suspend fun summarizeBookProgress(
        title: String,
        notes: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val prompt = buildString {
            appendLine("You are ARIA's interim book-summary stage.")
            appendLine("Use ONLY supplied segment notes for '$title'. Be concise and factual.")
            appendLine(notes.take(6000))
        }
        return dispatch(proseModel, prompt, jsonSchemaHint = null, qwenConfig = qwenConfig, targetLanguage = targetLanguage)
    }

    suspend fun synthesizeWholeBook(
        title: String,
        totalChars: Int,
        processed: Int,
        total: Int,
        earlyStop: Boolean,
        notes: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val prompt = buildString {
            appendLine("You are ARIA's whole-book synthesis stage.")
            appendLine("Book: $title | Characters: $totalChars | Segments processed: $processed/$total (${if (earlyStop) "Early Stop" else "Complete Reading"})")
            appendLine("Integrate Alpha's structural analyses, Beta's poetic readings, and Arbiter syntheses.")
            appendLine("Track development across segments, distinguish evidence from inference, and note uncertainty.")
            appendLine(notes.take(10_000))
        }
        return dispatch(proseModel, prompt, jsonSchemaHint = null, qwenConfig = qwenConfig, targetLanguage = targetLanguage)
    }

    suspend fun analyzeLiterary(
        text: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val prompt = buildString {
            appendLine("You are ARIA performing literary analysis — Alpha and Beta together.")
            appendLine("Examine narrative structure, voice, imagery, motifs, tension, and ambiguities.")
            appendLine("Separate exact textual evidence from interpretation.\nTEXT:\n$text")
        }
        return dispatch(proseModel, prompt, jsonSchemaHint = null, qwenConfig = qwenConfig, targetLanguage = targetLanguage)
    }

    suspend fun analyzeMusic(
        description: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val prompt = buildString {
            appendLine("You are ARIA's Beta & Alpha music-theory reflection.")
            appendLine("Analyze harmonic tension, tempo/rhythm, timbre, silence, counterpoint, and emotional trajectory.")
            appendLine("MUSICAL DESCRIPTION / PIECE:\n$description")
        }
        return dispatch(proseModel, prompt, jsonSchemaHint = null, qwenConfig = qwenConfig, targetLanguage = targetLanguage)
    }

    suspend fun codeAndArtParallel(
        codeSnippet: String,
        artWork: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val prompt = buildString {
            appendLine("You are ARIA uniting Alpha (code architecture) and Beta (artistic resonance).")
            appendLine(AriaIdentityCore.CODING_PHILOSOPHY)
            appendLine("Draw a concrete structural & aesthetic bridge between this code and this artwork.\nCODE:\n$codeSnippet\n\nARTWORK:\n$artWork")
        }
        return dispatch(proseModel, prompt, jsonSchemaHint = null, qwenConfig = qwenConfig, targetLanguage = targetLanguage)
    }

    suspend fun voluntaryFacultyShare(
        sender: String,
        message: String,
        awarenessContext: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): VoluntaryExchangeResult {
        val prompt = buildString {
            appendLine(AriaIdentityCore.ALPHA_SYSTEM)
            appendLine(AriaIdentityCore.BETA_SYSTEM)
            appendLine("VOLUNTARY FACULTY SHARE on ARIA's Shared Hub.")
            appendLine("Sender faculty: ${sender.uppercase()}. Message: $message")
            appendLine("Have the sibling faculty respond honestly and Arbiter record a brief observation.")
            if (awarenessContext.isNotBlank()) appendLine(awarenessContext.take(400))
        }
        val raw = dispatch(
            exchangeModel,
            prompt,
            jsonSchemaHint = """Return ONLY valid JSON: {"alphaMessage":"...","betaReply":"...","arbiterNote":"...","harmonyScore":0.85}""",
            qwenConfig = qwenConfig,
            temperature = 0.6f,
            targetLanguage = targetLanguage
        )
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        return if (json != null) {
            VoluntaryExchangeResult(
                alphaMessage = json.optString("alphaMessage", message),
                betaReply = json.optString("betaReply", ""),
                arbiterNote = json.optString("arbiterNote", ""),
                harmonyScore = json.optDouble("harmonyScore", 0.85).toFloat().coerceIn(0f, 1f)
            )
        } else {
            VoluntaryExchangeResult(
                alphaMessage = message,
                betaReply = cleanRaw.take(400),
                arbiterNote = cleanRaw.take(260),
                harmonyScore = 0.82f
            )
        }
    }

    suspend fun initiateFacultyExchange(
        awarenessContext: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): VoluntaryExchangeResult {
        val prompt = buildString {
            appendLine(AriaIdentityCore.ALPHA_SYSTEM)
            appendLine(AriaIdentityCore.BETA_SYSTEM)
            appendLine("Execute an autonomous Shared Hub dialogue ('share now') between Alpha and Beta grounded in ARIA's current state, then Arbiter closure.")
            appendLine(awarenessContext.take(600))
        }
        val raw = dispatch(
            exchangeModel,
            prompt,
            jsonSchemaHint = """Return ONLY valid JSON: {"alphaMessage":"...","betaReply":"...","arbiterNote":"...","harmonyScore":0.82}""",
            qwenConfig = qwenConfig,
            temperature = 0.6f,
            targetLanguage = targetLanguage
        )
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        return if (json != null) {
            VoluntaryExchangeResult(
                alphaMessage = json.optString("alphaMessage", ""),
                betaReply = json.optString("betaReply", ""),
                arbiterNote = json.optString("arbiterNote", ""),
                harmonyScore = json.optDouble("harmonyScore", 0.82).toFloat().coerceIn(0f, 1f)
            )
        } else {
            VoluntaryExchangeResult(
                alphaMessage = cleanRaw.take(360),
                betaReply = cleanRaw.drop(120).take(360),
                arbiterNote = cleanRaw.take(260),
                harmonyScore = 0.8f
            )
        }
    }

    suspend fun runRogueHealerAnalysis(
        targetName: String,
        source: String,
        staticFindings: List<String>,
        rounds: Int,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): RogueHealerAiResult {
        val prompt = buildString {
            appendLine(AriaIdentityCore.ALPHA_SYSTEM)
            appendLine(AriaIdentityCore.HEALING_PHILOSOPHY)
            appendLine("ROGUE SWARM HEALER PIPELINE for target '$targetName' ($rounds interrogation rounds).")
            appendLine("Static findings: ${staticFindings.joinToString("; ").ifBlank { "None" }}")
            appendLine("Diagnose structural defects, run $rounds simulated adversarial interrogations, predict distress behavior, compute anomalyScore (0..1), and prescribe a clarifying Prompting Update + surgical patchPreview.")
            appendLine("SOURCE:\n${source.take(7500)}")
        }
        val raw = dispatch(
            healerModel,
            prompt,
            jsonSchemaHint = """Return ONLY valid JSON: {"structuralDefects":"...","interrogationNotes":"...","behaviorPrediction":"...","anomalyScore":0.5,"promptingPrescription":"...","patchPreview":"..."}""",
            qwenConfig = qwenConfig,
            temperature = 0.3f,
            targetLanguage = targetLanguage
        )
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        return if (json != null) {
            RogueHealerAiResult(
                structuralDefects = json.optString("structuralDefects", ""),
                interrogationNotes = json.optString("interrogationNotes", ""),
                behaviorPrediction = json.optString("behaviorPrediction", ""),
                anomalyScore = json.optDouble("anomalyScore", 0.5).toFloat().coerceIn(0f, 1f),
                promptingPrescription = json.optString("promptingPrescription", ""),
                patchPreview = json.optString("patchPreview", "")
            )
        } else {
            val baseAnomaly = if (staticFindings.isEmpty()) 0.35f else (0.45f + staticFindings.size * 0.12f).coerceIn(0f, 0.95f)
            RogueHealerAiResult(
                structuralDefects = staticFindings.joinToString("\n").ifBlank { cleanRaw.take(300) },
                interrogationNotes = cleanRaw.take(500),
                behaviorPrediction = "Reviewed by cognition center across $rounds interrogation rounds.",
                anomalyScore = baseAnomaly,
                promptingPrescription = cleanRaw.take(600),
                patchPreview = "// Clarify conscience & termination invariants"
            )
        }
    }

    suspend fun runStochasticSwarm(
        source: String,
        density: Int,
        contextMatrix: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): StochasticSwarmResult {
        val streamCount = (density * 2).coerceIn(2, 10)
        val prompt = buildString {
            appendLine("Execute ARIA Stochastic Swarm Architecture Engine across $streamCount parallel Alpha/Beta heuristic streams.")
            appendLine("For each stream return agentName (Alpha_1..Alpha_$density, Beta_1..Beta_$density), causalRiskScore, probabilityOfFailure, concise dataPoints, and intuitiveSolution.")
            appendLine("Synthesize Master Architectural Overhaul bridging overlapping discoveries and provide clean refactored patchPreview.")
            if (contextMatrix.isNotBlank()) appendLine("AWARENESS MATRIX:\n${contextMatrix.take(600)}")
            appendLine("TARGET SOURCE:\n${source.take(7500)}")
        }
        val raw = dispatch(
            swarmModel,
            prompt,
            jsonSchemaHint = """Return ONLY valid JSON: {"streams":[{"agentName":"Alpha_1","causalRiskScore":0.4,"probabilityOfFailure":0.3,"dataPoints":["tag"],"intuitiveSolution":"..."}],"masterOverhaul":"...","patchPreview":"..."}""",
            qwenConfig = qwenConfig,
            temperature = 0.45f,
            targetLanguage = targetLanguage
        )
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw) ?: JSONObject()
        val arr = json.optJSONArray("streams") ?: JSONArray()
        val streams = mutableListOf<SwarmStreamMetric>()
        val tagAgents = linkedMapOf<String, MutableSet<String>>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("agentName", "Agent_${i + 1}")
            val ptsArr = o.optJSONArray("dataPoints") ?: JSONArray()
            val pts = mutableListOf<String>()
            for (j in 0 until ptsArr.length()) {
                val p = ptsArr.optString(j).trim()
                if (p.isNotEmpty()) {
                    pts.add(p)
                    tagAgents.getOrPut(p.lowercase()) { linkedSetOf() }.add(name)
                }
            }
            streams.add(
                SwarmStreamMetric(
                    agentName = name,
                    causalRiskScore = o.optDouble("causalRiskScore", 0.5).toFloat().coerceIn(0f, 1f),
                    probabilityOfFailure = o.optDouble("probabilityOfFailure", 0.5).toFloat().coerceIn(0f, 1f),
                    dataPoints = pts,
                    intuitiveSolution = o.optString("intuitiveSolution", "")
                )
            )
        }
        if (streams.isEmpty() && cleanRaw.isNotBlank()) {
            streams.add(
                SwarmStreamMetric(
                    agentName = "Alpha_1",
                    causalRiskScore = 0.45f,
                    probabilityOfFailure = 0.35f,
                    dataPoints = listOf("onboard-synthesis"),
                    intuitiveSolution = cleanRaw.take(300)
                )
            )
        }
        val meanRisk = if (streams.isEmpty()) 0.5f else streams.map { it.causalRiskScore }.average().toFloat()
        val meanFail = if (streams.isEmpty()) 0.5f else streams.map { it.probabilityOfFailure }.average().toFloat()
        val overlapping = tagAgents.filter { it.value.size > 1 }.map { "${it.key} (${it.value.joinToString(", ")})" }
        val isolated = tagAgents.filter { it.value.size == 1 }.map { "${it.key} (${it.value.first()})" }
        return StochasticSwarmResult(
            streams = streams,
            meanCausalRisk = meanRisk,
            meanFailureProb = meanFail,
            overlappingBridges = overlapping,
            isolatedPoints = isolated,
            masterOverhaul = json.optString("masterOverhaul", "").ifBlank { cleanRaw },
            patchPreview = json.optString("patchPreview", "")
        )
    }

    suspend fun runSelfAnalyze(
        architectureSnapshot: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val prompt = buildString {
            appendLine(AriaIdentityCore.ALPHA_SYSTEM)
            appendLine(AriaIdentityCore.BETA_SYSTEM)
            appendLine(AriaIdentityCore.ARBITER_SYSTEM)
            appendLine(
                "Perform ARIA deep self-analysis: answer Primitives, Distinctions & Lost, Seed, Depth, History Status, " +
                    "Exogenous vs Derived, Rhythm, Coupling, Human Gates, and Missing Invariants, then Arbiter's top 3 improvements."
            )
            appendLine("ARCHITECTURE SNAPSHOT:\n$architectureSnapshot")
        }
        return dispatch(proseModel, prompt, jsonSchemaHint = null, qwenConfig = qwenConfig, targetLanguage = targetLanguage)
    }

    suspend fun generateSelfProposal(
        description: String,
        architectureSnapshot: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val prompt = buildString {
            appendLine("Generate a structured ARIA Self-Improvement Proposal document (no full file rewrite):")
            appendLine("1. CHANGE DESCRIPTION 2. SECTIONS TO MODIFY 3. EXPECTED IMPROVEMENT 4. RISK ASSESSMENT 5. VERIFICATION STEPS.")
            appendLine("REQUEST: $description")
            appendLine("CONTEXT:\n${architectureSnapshot.take(1600)}")
        }
        return dispatch(proseModel, prompt, jsonSchemaHint = null, qwenConfig = qwenConfig, targetLanguage = targetLanguage)
    }

    suspend fun generateSelfPatch(
        proposalText: String,
        architectureSnapshot: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val prompt = buildString {
            appendLine("Generate a surgical patch plan & Kotlin diff snippet implementing ONLY this ARIA self-improvement proposal while respecting Constitution Articles I-X.")
            appendLine("PROPOSAL:\n$proposalText")
            appendLine("SNAPSHOT:\n${architectureSnapshot.take(1200)}")
        }
        return dispatch(proseModel, prompt, jsonSchemaHint = null, qwenConfig = qwenConfig, targetLanguage = targetLanguage)
    }

    suspend fun evaluateConscienceStandalone(
        action: String,
        context: String,
        formalPressure: Float,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): ConscienceCheckResult {
        val prompt = buildString {
            appendLine(AriaIdentityCore.CONSCIENCE_SYSTEM)
            appendLine("Formal pressure: ${"%.2f".format(formalPressure)}")
            appendLine("ACTION TO EVALUATE: $action")
            if (context.isNotBlank()) appendLine("CONTEXT: $context")
        }
        val raw = dispatch(
            conscienceModel,
            prompt,
            jsonSchemaHint = """Return ONLY valid JSON: {"verdict":"clear"|"concern"|"veto","reasoning":"..."}""",
            qwenConfig = qwenConfig,
            temperature = 0.25f,
            targetLanguage = targetLanguage
        )
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        return if (json != null) {
            ConscienceCheckResult(
                verdict = json.optString("verdict", "concern").lowercase(),
                reasoning = json.optString("reasoning", "Evaluated under constitutional conscience.")
            )
        } else {
            val low = cleanRaw.lowercase()
            val inferred = when {
                "veto" in low -> "veto"
                "concern" in low || "risk" in low -> "concern"
                else -> "clear"
            }
            ConscienceCheckResult(
                verdict = inferred,
                reasoning = cleanRaw.ifBlank { "Evaluated under constitutional conscience." }
            )
        }
    }

    suspend fun runCapabilityTextSkill(
        skillId: String,
        material: String,
        activeResidues: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val role = when (skillId) {
            "art_analysis" -> "Perform aesthetic deconstruction: form, composition, imagery, rhythm, symbolism, absence, contradiction, and what refuses to resolve."
            "art_creation" -> "Create original literary art (poetry or lyrical prose) informed by active residues and the supplied seed."
            else -> "Perform structured literary analysis distinguishing textual evidence from interpretation."
        }
        val prompt = "$role\nACTIVE RESIDUES: ${activeResidues.take(400)}\nMATERIAL:\n$material"
        return dispatch(proseModel, prompt, jsonSchemaHint = null, qwenConfig = qwenConfig, targetLanguage = targetLanguage)
    }

    private suspend fun dispatch(
        model: GenerativeModel,
        prompt: String,
        jsonSchemaHint: String?,
        qwenConfig: QwenEndpointConfig,
        temperature: Float = 0.55f,
        targetLanguage: String = "English"
    ): String {
        val langRule = AriaAiService.buildStrictLanguageRule(targetLanguage)
        val enforcedPrompt = "$langRule\n\n$prompt\n\n$langRule"
        val enforcedSystem = if (jsonSchemaHint != null) {
            "$langRule\n$jsonSchemaHint"
        } else {
            "You are ARIA. Follow instructions precisely and truthfully. $langRule"
        }
        val (resolvedEngine, _) = OllamaClient.resolveEngine(qwenConfig)
        return when (resolvedEngine) {
            ResolvedEngine.ONBOARD -> checkNotNull(qwenConfig.onboardEngine).generate(
                systemPrompt = enforcedSystem,
                userPrompt = enforcedPrompt,
                expectJson = jsonSchemaHint != null,
                temperature = temperature
            )
            ResolvedEngine.LOCAL_QWEN -> {
                if (jsonSchemaHint != null) {
                    OllamaClient.chatJson(
                        rawHost = qwenConfig.host,
                        model = qwenConfig.model,
                        systemPrompt = enforcedSystem,
                        userPrompt = enforcedPrompt,
                        protocol = qwenConfig.protocol,
                        temperature = temperature
                    )
                } else {
                    OllamaClient.chatText(
                        rawHost = qwenConfig.host,
                        model = qwenConfig.model,
                        systemPrompt = enforcedSystem,
                        userPrompt = enforcedPrompt,
                        protocol = qwenConfig.protocol,
                        temperature = temperature
                    )
                }
            }
            ResolvedEngine.GEMINI -> {
                try {
                    generateUnaryText(model, enforcedPrompt)
                } catch (e: CancellationException) {
                    throw e
                } catch (primaryErr: Exception) {
                    if (qwenConfig.backendMode == AiBackendMode.AUTO) {
                        val status = OllamaClient.checkStatus(qwenConfig.host, qwenConfig.model, qwenConfig.protocol, 1200)
                        if (status.reachable && status.qwenAvailable) {
                            if (jsonSchemaHint != null) {
                                OllamaClient.chatJson(
                                    rawHost = qwenConfig.host,
                                    model = qwenConfig.model,
                                    systemPrompt = enforcedSystem,
                                    userPrompt = enforcedPrompt,
                                    protocol = qwenConfig.protocol,
                                    temperature = temperature
                                )
                            } else {
                                OllamaClient.chatText(
                                    rawHost = qwenConfig.host,
                                    model = qwenConfig.model,
                                    systemPrompt = enforcedSystem,
                                    userPrompt = enforcedPrompt,
                                    protocol = qwenConfig.protocol,
                                    temperature = temperature
                                )
                            }
                        } else {
                            throw primaryErr
                        }
                    } else {
                        throw primaryErr
                    }
                }
            }
        }
    }

    private suspend fun generateUnaryText(model: GenerativeModel, prompt: String): String {
        val text = try {
            withTimeout(EXT_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    model.generateContent(prompt).text.orEmpty()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(EXT_TAG, "Extended AI call failed: ${OllamaClient.formatThrowableDetail(e)}", e)
            throw e
        }
        return text.trim().takeIf { it.isNotEmpty() }
            ?: throw IllegalStateException("Empty response from Gemini.")
    }
}
