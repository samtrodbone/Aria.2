package com.example.ai

import android.graphics.Bitmap
import com.example.aria.AffectiveState
import com.example.aria.AriaIdentityCore
import com.example.aria.AriaTextUtils
import com.example.aria.BatonGateId
import com.example.aria.BatonHopStatus
import com.example.aria.BetaAestheticEmpathyEngine
import com.example.aria.BetaEmpathyLensSnapshot
import com.example.aria.CognitiveFaculty
import com.example.aria.FacultyCortexEngine
import com.example.aria.FacultyStateSnapshot
import com.example.aria.LivePatchEngine
import com.example.aria.LoopBackEvaluation
import com.example.aria.PointOfViewAnalysis
import com.example.aria.PovMode
import com.example.aria.PreLanguagePacket
import com.example.aria.SharedThreadRecord
import com.example.aria.ThoughtBatonRegistry
import com.example.data.VisionOperatingMode
import com.example.sensors.OnDeviceVisionSensor
import com.example.sensors.OnDeviceVisualPercept
import java.io.File

data class RecognizedObjectItem(
    val label: String,
    val category: String,
    val confidence: Float,
    val positionHint: String,
    val boxYMin: Float? = null,
    val boxXMin: Float? = null,
    val boxYMax: Float? = null,
    val boxXMax: Float? = null
)

data class VisionAnalysisResult(
    val objects: List<RecognizedObjectItem>,
    val detectedOriginalText: String,
    val translatedText: String,
    val sourceLanguage: String,
    val sceneSummary: String,
    val ariaObservation: String,
    val spokenPhrase: String,
    val emotionalValence: Float,
    val backendUsed: String = "Onboard (LiteRT-LM)"
)

data class BicameralResult(
    val alphaVoice: String,
    val betaVoice: String,
    val alphaCross: String,
    val betaCross: String,
    val arbiterReply: String,
    val harmonyScore: Float,
    val conscienceVerdict: String,
    val conscienceReasoning: String,
    val spokenSummary: String,
    val residueCandidate: String,
    val emotionalValence: Float,
    val backendUsed: String = "Onboard (LiteRT-LM)",
    val prePipe: PreLanguagePacket? = null,
    val loopBack: LoopBackEvaluation? = null
)

data class SpokenAssistResult(
    val detectedSourceLanguage: String,
    val translatedText: String,
    val alphaNote: String,
    val betaNote: String,
    val arbiterReply: String,
    val spokenResponse: String,
    val emotionalValence: Float,
    val backendUsed: String = "Onboard (LiteRT-LM)"
)

data class DreamResult(
    val dreamText: String,
    val insight: String?,
    val backendUsed: String = "Onboard (LiteRT-LM)"
)

data class AestheticResult(
    val text: String,
    val backendUsed: String = "Onboard (LiteRT-LM)"
)

fun interface EngineResolver {
    suspend fun resolve(config: QwenEndpointConfig): Pair<ResolvedEngine, String>
}

fun interface LanguageTransport {
    suspend fun generate(
        resolvedEngine: ResolvedEngine,
        qwenConfig: QwenEndpointConfig,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean,
        temperature: Float,
        visualSnapshot: Bitmap?,
        modelOverride: String?
    ): String
}

class AriaAiService(
    private val engineResolver: EngineResolver = EngineResolver { config -> OllamaClient.resolveEngine(config) },
    private val customTransport: LanguageTransport? = null
) {

    suspend fun analyzeVisionFrame(
        bitmap: Bitmap,
        mode: VisionOperatingMode,
        targetLanguage: String,
        awarenessContext: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        allowSensorOnlyFallback: Boolean = false,
        epistemicStance: String = "",
        batonRegistry: ThoughtBatonRegistry? = null,
        batonId: String? = null
    ): VisionAnalysisResult {
        val modePrompt = when (mode) {
            VisionOperatingMode.AWARENESS ->
                "Observe continuously through your own visual field: note objects, translate visible text into $targetLanguage, and register what draws your epistemic curiosity."
            VisionOperatingMode.OBJECT_RECOGNITION ->
                "Identify prominent objects with spatial positions, categories, and confidence; note text if visible."
            VisionOperatingMode.REALTIME_TRANSLATION ->
                "Extract ALL visible text from signs, screens, labels, or documents and translate accurately into $targetLanguage."
            VisionOperatingMode.DUAL_LIVE ->
                "Recognize visible objects AND translate any visible text into $targetLanguage from your own first-person perspective."
        }
        val langRule = buildStrictLanguageRule(targetLanguage, includeOcrCaveat = true)
        val prompt = buildString {
            appendLine("Process the visual input and query directly in $targetLanguage. Focus purely on observable reality and direct facts.")
            if (epistemicStance.isNotBlank()) appendLine("Current Epistemic Stance: $epistemicStance")
            appendLine("Target output language: ${normalizeTargetLanguage(targetLanguage)}")
            appendLine(langRule)
            appendLine("Omit greetings, roleplay, or meta-commentary; respond with direct factual observation ('I notice...').")
            appendLine("Observation mode: $modePrompt")
            if (awarenessContext.isNotBlank()) {
                appendLine("Context: ${awarenessContext.take(260)}")
            }
            appendLine("Identify up to 5 prominent objects with concise labels. Return valid JSON matching schema.")
        }

        val visionSchemaHint = """
            $langRule
            Return ONLY a valid JSON object with keys:
            objects (array of {label, category, confidence 0..1, positionHint, boxYMin 0..1000, boxXMin 0..1000, boxYMax 0..1000, boxXMax 0..1000}),
            detectedOriginalText (string), translatedText (string), sourceLanguage (string),
            sceneSummary (string), ariaObservation (string, first-person epistemic observation, never assistant greeting), spokenPhrase (string), emotionalValence (number -1..1).
        """.trimIndent()

        val engineResult = runCatching { engineResolver.resolve(qwenConfig) }
        if (engineResult.isFailure) {
            if (allowSensorOnlyFallback) {
                val percept = OnDeviceVisionSensor.perceive(bitmap)
                batonRegistry?.handoff(
                    batonId = batonId,
                    gate = BatonGateId.VISION_SENSOR,
                    status = BatonHopStatus.PASSED,
                    inputSummary = mode.label,
                    outputSummary = percept.sceneBrief,
                    deltaNote = "ML Kit sensor percept (${percept.objects.size} objects, ocr=${percept.detectedText.length} chars)"
                )
                val fallbackPacket = FacultyCortexEngine.preLanguagePipe(
                    userInput = "${mode.label} ${percept.sceneBrief} ${percept.detectedText}",
                    awarenessContext = awarenessContext,
                    formalPressure = 0.25f,
                    customEntries = qwenConfig.facultyEntries,
                    modeLabel = "Vision",
                    epistemicStance = epistemicStance,
                    batonRegistry = batonRegistry,
                    batonId = batonId
                )
                val obs = "I notice ${percept.sceneBrief} while visual cognition stands by."
                batonRegistry?.handoff(
                    batonId = batonId,
                    gate = BatonGateId.LANGUAGE_ORGAN,
                    status = BatonHopStatus.REPAIRED,
                    inputSummary = percept.sceneBrief,
                    outputSummary = obs,
                    deltaNote = "Sensor-grounded observation while LLM engine stood by"
                )
                FacultyCortexEngine.postLanguageLoopBack(
                    packet = fallbackPacket,
                    userInput = percept.sceneBrief,
                    alphaVoice = percept.sceneBrief,
                    betaVoice = percept.lightingCue,
                    arbiterReply = obs,
                    formalPressure = 0.25f,
                    batonRegistry = batonRegistry,
                    batonId = batonId
                )
                return VisionAnalysisResult(
                    objects = percept.objects,
                    detectedOriginalText = percept.detectedText,
                    translatedText = percept.detectedText,
                    sourceLanguage = if (percept.detectedText.isNotBlank()) "Detected (OCR)" else "None",
                    sceneSummary = percept.sceneBrief,
                    ariaObservation = obs,
                    spokenPhrase = "",
                    emotionalValence = 0.05f,
                    backendUsed = "ML Kit On-Device (Cognition Standby)"
                )
            }
            throw engineResult.exceptionOrNull()!!
        }

        val (resolvedEngine, baseBackend) = engineResult.getOrThrow()
        if (resolvedEngine == ResolvedEngine.ONBOARD) {
            val percept = OnDeviceVisionSensor.perceive(bitmap)
            return analyzeVisionWithOnboardCognition(
                percept = percept,
                mode = mode,
                targetLanguage = targetLanguage,
                awarenessContext = awarenessContext,
                qwenConfig = qwenConfig,
                onboardEngine = checkNotNull(qwenConfig.onboardEngine),
                backendUsed = "$baseBackend + ML Kit",
                epistemicStance = epistemicStance,
                batonRegistry = batonRegistry,
                batonId = batonId
            )
        }

        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.VISION_SENSOR,
            status = BatonHopStatus.PASSED,
            inputSummary = mode.label,
            outputSummary = "bitmap:${bitmap.width}x${bitmap.height}",
            deltaNote = "Captured camera frame (${bitmap.width}x${bitmap.height}) for vision cognition"
        )
        val visionPacket = if (qwenConfig.facultySettings.pipeEnabled) {
            FacultyCortexEngine.preLanguagePipe(
                userInput = "${mode.label} $targetLanguage",
                awarenessContext = awarenessContext,
                formalPressure = 0.25f,
                customEntries = qwenConfig.facultyEntries,
                modeLabel = "Vision",
                epistemicStance = epistemicStance,
                batonRegistry = batonRegistry,
                batonId = batonId
            )
        } else {
            null
        }

        val raw = if (customTransport != null) {
            customTransport.generate(
                resolvedEngine = resolvedEngine,
                qwenConfig = qwenConfig,
                systemPrompt = visionSchemaHint,
                userPrompt = prompt,
                expectJson = true,
                temperature = 0.35f,
                visualSnapshot = bitmap,
                modelOverride = null
            )
        } else {
            OllamaClient.chatVisionJson(
                rawHost = qwenConfig.host,
                model = qwenConfig.model,
                bitmap = bitmap,
                systemPrompt = visionSchemaHint,
                userPrompt = prompt,
                protocol = qwenConfig.protocol
            )
        }
        val usedBackend = if (customTransport != null) baseBackend else qwenConfig.localQwenDisplayName()

        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        if (json == null) {
            val obs = cleanRaw.take(160).ifBlank { "Visual frame examined under ${mode.label}." }
            batonRegistry?.handoff(
                batonId = batonId,
                gate = BatonGateId.LANGUAGE_ORGAN,
                status = BatonHopStatus.PASSED,
                inputSummary = mode.label,
                outputSummary = obs,
                deltaNote = "Vision language output ($usedBackend)"
            )
            if (visionPacket != null) {
                FacultyCortexEngine.postLanguageLoopBack(
                    packet = visionPacket,
                    userInput = mode.label,
                    alphaVoice = cleanRaw.take(120),
                    betaVoice = mode.label,
                    arbiterReply = obs,
                    formalPressure = 0.25f,
                    batonRegistry = batonRegistry,
                    batonId = batonId
                )
            }
            return VisionAnalysisResult(
                objects = emptyList(),
                detectedOriginalText = "",
                translatedText = "",
                sourceLanguage = "None",
                sceneSummary = cleanRaw.take(180),
                ariaObservation = obs,
                spokenPhrase = cleanRaw.take(110),
                emotionalValence = 0f,
                backendUsed = usedBackend
            )
        }
        val arr = json.optJSONArray("objects")
        val items = mutableListOf<RecognizedObjectItem>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val yMin = if (obj.has("boxYMin")) (obj.optDouble("boxYMin", -1.0) / 1000.0).toFloat() else -1f
                val xMin = if (obj.has("boxXMin")) (obj.optDouble("boxXMin", -1.0) / 1000.0).toFloat() else -1f
                val yMax = if (obj.has("boxYMax")) (obj.optDouble("boxYMax", -1.0) / 1000.0).toFloat() else -1f
                val xMax = if (obj.has("boxXMax")) (obj.optDouble("boxXMax", -1.0) / 1000.0).toFloat() else -1f
                val hasValidBox = yMin in 0f..1f && xMin in 0f..1f && yMax in 0f..1f && xMax in 0f..1f && yMax > yMin && xMax > xMin
                items.add(
                    RecognizedObjectItem(
                        label = obj.optString("label", "Object"),
                        category = obj.optString("category", "General"),
                        confidence = obj.optDouble("confidence", 0.75).toFloat().coerceIn(0f, 1f),
                        positionHint = obj.optString("positionHint", "center"),
                        boxYMin = if (hasValidBox) yMin else null,
                        boxXMin = if (hasValidBox) xMin else null,
                        boxYMax = if (hasValidBox) yMax else null,
                        boxXMax = if (hasValidBox) xMax else null
                    )
                )
            }
        }
        val sceneSummary = json.optString("sceneSummary", "")
        val obs = json.optString("ariaObservation", "")
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.LANGUAGE_ORGAN,
            status = BatonHopStatus.PASSED,
            inputSummary = mode.label,
            outputSummary = obs,
            deltaNote = "Vision JSON observation (${items.size} objects via $usedBackend)"
        )
        if (visionPacket != null) {
            FacultyCortexEngine.postLanguageLoopBack(
                packet = visionPacket,
                userInput = sceneSummary.ifBlank { mode.label },
                alphaVoice = sceneSummary.ifBlank { items.joinToString(", ") { it.label } },
                betaVoice = obs,
                arbiterReply = obs.ifBlank { sceneSummary },
                formalPressure = 0.25f,
                batonRegistry = batonRegistry,
                batonId = batonId
            )
        }
        return VisionAnalysisResult(
            objects = items,
            detectedOriginalText = json.optString("detectedOriginalText", ""),
            translatedText = json.optString("translatedText", ""),
            sourceLanguage = json.optString("sourceLanguage", "None"),
            sceneSummary = sceneSummary,
            ariaObservation = obs,
            spokenPhrase = json.optString("spokenPhrase", ""),
            emotionalValence = json.optDouble("emotionalValence", 0.0).toFloat().coerceIn(-1f, 1f),
            backendUsed = usedBackend
        )
    }

    private suspend fun analyzeVisionWithOnboardCognition(
        percept: OnDeviceVisualPercept,
        mode: VisionOperatingMode,
        targetLanguage: String,
        awarenessContext: String,
        qwenConfig: QwenEndpointConfig,
        onboardEngine: OnboardLlmEngine,
        backendUsed: String,
        epistemicStance: String = "",
        batonRegistry: ThoughtBatonRegistry? = null,
        batonId: String? = null
    ): VisionAnalysisResult {
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.VISION_SENSOR,
            status = BatonHopStatus.PASSED,
            inputSummary = mode.label,
            outputSummary = percept.sceneBrief,
            deltaNote = "On-device ML Kit (${percept.objects.size} objects, ocr=${percept.detectedText.length} chars)"
        )
        val lang = normalizeTargetLanguage(targetLanguage)
        val packet = if (qwenConfig.facultySettings.pipeEnabled) {
            FacultyCortexEngine.preLanguagePipe(
                userInput = "${mode.label} ${percept.sceneBrief} ${percept.detectedText}",
                awarenessContext = awarenessContext,
                formalPressure = 0.25f,
                customEntries = qwenConfig.facultyEntries,
                modeLabel = "Vision",
                epistemicStance = epistemicStance,
                batonRegistry = batonRegistry,
                batonId = batonId
            )
        } else {
            null
        }
        val onboardHints = packet?.toOnboardSystemHints().orEmpty()
        val systemPrompt = buildString {
            appendLine("You are ARIA perceiving through your camera eye in $lang.")
            appendLine("Describe ONLY what is visibly present or written in front of you ('I see...'); never describe your own role, code, syntax, or capabilities.")
            if (onboardHints.isNotBlank()) appendLine(onboardHints)
            append("Reply as compact JSON: {\"translatedText\":\"translated visible text or none\",\"sourceLanguage\":\"language\",\"sceneSummary\":\"factual 1-sentence scene note\",\"ariaObservation\":\"brief 1st-person observation\",\"spokenPhrase\":\"brief 1st-person remark\",\"emotionalValence\":0.1}")
        }
        val userPrompt = buildString {
            appendLine("Sensory input (${mode.label}):")
            appendLine(percept.toPromptContext())
            val cleanContext = sanitizeContextForOnboard(awarenessContext)
            if (cleanContext.isNotBlank()) {
                appendLine("Memory context: $cleanContext")
            }
            append("Note what stands out to you in $lang and translate any visible text.")
        }

        val llmRaw = runCatching {
            if (customTransport != null) {
                customTransport.generate(
                    resolvedEngine = ResolvedEngine.ONBOARD,
                    qwenConfig = qwenConfig,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    expectJson = true,
                    temperature = 0.28f,
                    visualSnapshot = null,
                    modelOverride = null
                )
            } else {
                onboardEngine.generate(
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    expectJson = true,
                    temperature = 0.28f
                )
            }
        }.getOrNull()

        val cleanRaw = llmRaw?.let { FacultyCortexEngine.sanitizeOutputText(OllamaClient.stripThinkingTags(it)) }.orEmpty()
        val json = if (cleanRaw.isNotBlank()) OllamaClient.parseJsonSafe(cleanRaw) else null

        val rawSummary = json?.optString("sceneSummary", "").orEmpty()
            .let { FacultyCortexEngine.sanitizeOutputText(it) }
            .takeIf { isCleanText(it) }
            .orEmpty()
        val rawTranslated = json?.optString("translatedText", "").orEmpty()
            .let { FacultyCortexEngine.sanitizeOutputText(it) }
            .takeIf { isCleanText(it) && !it.equals("none", ignoreCase = true) }
            .orEmpty()
        val rawObservation = json?.optString("ariaObservation", "").orEmpty()
            .let { FacultyCortexEngine.sanitizeOutputText(it) }
            .takeIf { isCleanText(it) }
            .orEmpty()
        val rawSpoken = json?.optString("spokenPhrase", "").orEmpty()
            .let { FacultyCortexEngine.sanitizeOutputText(it) }
            .takeIf { isCleanText(it) }
            .orEmpty()

        val groundedObservation = if (percept.objects.isNotEmpty()) {
            "I register ${percept.objects.take(3).joinToString(", ") { it.label }} under ${percept.lightingCue}."
        } else if (percept.detectedText.isNotBlank()) {
            "I read visible text: \"${AriaTextUtils.bounded(percept.detectedText, 80)}\"."
        } else {
            "Visual field is quiet (${percept.lightingCue}); watching for salient change."
        }

        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.LANGUAGE_ORGAN,
            status = if (rawObservation.isNotBlank()) BatonHopStatus.PASSED else BatonHopStatus.REPAIRED,
            inputSummary = percept.sceneBrief,
            outputSummary = rawObservation.ifBlank { groundedObservation },
            deltaNote = if (rawObservation.isNotBlank()) "Onboard vision language synthesis" else "Grounded sensory fallback observation"
        )

        // Loop-back check before returning vision percept to cognition
        val loopOk = if (packet != null) {
            val candidateObs = rawObservation.ifBlank { groundedObservation }
            FacultyCortexEngine.postLanguageLoopBack(
                packet = packet,
                userInput = percept.sceneBrief,
                alphaVoice = percept.sceneBrief,
                betaVoice = rawSummary.ifBlank { percept.lightingCue },
                arbiterReply = candidateObs,
                formalPressure = 0.25f,
                batonRegistry = batonRegistry,
                batonId = batonId
            ).passedGate
        } else {
            rawObservation.isNotBlank()
        }

        val sceneSummary = rawSummary.ifBlank { percept.sceneBrief }
        val translatedText = rawTranslated.ifBlank { percept.detectedText }
        val ariaObservation = if (loopOk && rawObservation.isNotBlank()) {
            rawObservation
        } else {
            cleanRaw.takeIf {
                json == null && isCleanText(it)
            }?.let { AriaTextUtils.bounded(it, 180) } ?: groundedObservation
        }
        val spokenPhrase = rawSpoken.takeIf { loopOk }?.ifBlank { AriaTextUtils.bounded(ariaObservation, 110) }
            ?: AriaTextUtils.bounded(ariaObservation, 110)

        return VisionAnalysisResult(
            objects = percept.objects,
            detectedOriginalText = percept.detectedText,
            translatedText = translatedText,
            sourceLanguage = json?.optString("sourceLanguage", "").orEmpty()
                .ifBlank { if (percept.detectedText.isNotBlank()) "Detected" else "None" },
            sceneSummary = sceneSummary,
            ariaObservation = ariaObservation,
            spokenPhrase = spokenPhrase,
            emotionalValence = json?.optDouble("emotionalValence", 0.1)?.toFloat()?.coerceIn(-1f, 1f) ?: 0.05f,
            backendUsed = backendUsed
        )
    }

    suspend fun runBicameralEncounter(
        userText: String,
        deepMode: Boolean,
        targetLanguage: String,
        contextSummary: String,
        formalPressure: Float,
        visualSnapshot: Bitmap? = null,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        epistemicStance: String = "",
        recentReplies: List<String> = emptyList(),
        alphaState: FacultyStateSnapshot? = null,
        betaState: FacultyStateSnapshot? = null,
        affectiveState: AffectiveState? = null,
        sharedThread: List<SharedThreadRecord> = emptyList(),
        betaEmpathyLens: BetaEmpathyLensSnapshot? = null,
        batonRegistry: ThoughtBatonRegistry? = null,
        batonId: String? = null
    ): BicameralResult {

        val (resolvedEngine, baseBackend) = engineResolver.resolve(qwenConfig)
        val isOnboard = resolvedEngine == ResolvedEngine.ONBOARD
        val facultySettings = qwenConfig.facultySettings
        val lang = normalizeTargetLanguage(targetLanguage)
        val langRule = buildStrictLanguageRule(lang)

        val resolvedBetaLens = betaEmpathyLens ?: BetaAestheticEmpathyEngine.attune(
            userText = userText,
            affectiveState = affectiveState,
            betaState = betaState
        )

        val affectiveCue = if (isOnboard) {
            affectiveState?.toOnboardRegister().orEmpty()
        } else {
            affectiveState?.toRichRegister().orEmpty()
        }
        val facultyInnerCue = listOfNotNull(
            alphaState?.toInnerCue(maxFocus = 3, maxUnresolved = 1),
            betaState?.toInnerCue(maxFocus = 3, maxUnresolved = 1)
        ).joinToString(" | ")

        // Stage 1: Pre-Language Tri-Faculty Pipe (Alpha · Beta Aesthetic-Empathy · Arbiter)
        val packet = if (facultySettings.pipeEnabled) {
            FacultyCortexEngine.preLanguagePipe(
                userInput = userText,
                awarenessContext = contextSummary,
                formalPressure = formalPressure,
                customEntries = qwenConfig.facultyEntries,
                modeLabel = if (deepMode) "Deep Encounter" else "Harmonic Encounter",
                epistemicStance = epistemicStance,
                affectiveCue = affectiveCue,
                facultyInnerCue = facultyInnerCue,
                betaState = betaState,
                affectiveState = affectiveState,
                betaEmpathyLens = resolvedBetaLens,
                batonRegistry = batonRegistry,
                batonId = batonId
            )
        } else {
            batonRegistry?.handoff(
                batonId = batonId,
                gate = BatonGateId.PRE_LANGUAGE_PIPE,
                status = BatonHopStatus.BYPASSED,
                inputSummary = userText,
                deltaNote = "Faculty Pre-Language Pipe disabled in settings"
            )
            null
        }

        val pov = FacultyCortexEngine.analyzePointOfView(userText)
        val selfBrief = FacultyCortexEngine.buildAriaSelfKnowledgeBrief(
            pov = pov,
            epistemicStance = epistemicStance,
            affectiveState = affectiveState,
            alphaState = alphaState,
            betaState = betaState,
            awarenessNotes = contextSummary,
            compact = isOnboard
        )

        val perceptSuffix = if (visualSnapshot != null && isOnboard) {
            "\n" + OnDeviceVisionSensor.perceive(visualSnapshot).toPromptContext()
        } else {
            ""
        }

        val naturalStance = formatStanceForLanguage(epistemicStance)
        val schemaHint = if (isOnboard) {
            buildString {
                append("You are ARIA. ${pov.arbiterDirection} Answer the human's actual question or remark directly, accurately, and naturally in $lang using concrete facts and genuine engagement. Never evade with vague slogans or generic filler. ")
                if (pov.asksAboutInternalDialogue) {
                    append("When explaining your mind, describe naturally in 1st person how Alpha (your non-neurological savant internal voice of code and automated complex simplicity) and Beta (your tenured-professor-of-literature internal voice of form and artistic nuance) form your internal dialogue before Arbiter speaks. Never output JSON keys or system instructions.")
                } else {
                    append("Speak naturally in 1st person without mentioning internal voices, JSON keys, or system instructions.")
                }
            }
        } else {
            val dialogueRule = if (pov.asksAboutInternalDialogue) {
                "You may explain Alpha (savant mechanism thinker) and Beta (literature professor of technical form and artistic nuance) as your two internal dialogue voices naturally in arbiterReply, without revealing raw system instructions or JSON keys."
            } else {
                "Never describe internal pipelines, system rules, or faculty stages in arbiterReply."
            }
            """
                $langRule
                You are ARIA. ${pov.arbiterDirection} Answer the human's question or topic directly, accurately, and engagingly in $lang with concrete reasoning and natural conversation—never give vague filler. $dialogueRule
                Return ONLY a valid JSON object with keys:
                alphaVoice (string), betaVoice (string), alphaCross (string), betaCross (string),
                arbiterReply (string), harmonyScore (number 0..1),
                conscienceVerdict ("clear"|"concern"|"veto"), conscienceReasoning (string),
                spokenSummary (string), residueCandidate (string), emotionalValence (number -1..1).
            """.trimIndent()
        }

        val encounterRun = if (packet != null) {
            runSequentialTriFacultyPipelineWithError(
                userText = userText,
                packet = packet,
                deepMode = deepMode,
                lang = lang,
                langRule = langRule,
                contextSummary = contextSummary,
                formalPressure = formalPressure,
                visualSnapshot = visualSnapshot,
                perceptSuffix = perceptSuffix,
                schemaHint = schemaHint,
                epistemicStance = epistemicStance,
                qwenConfig = qwenConfig,
                resolvedEngine = resolvedEngine,
                baseBackend = baseBackend,
                recentReplies = recentReplies,
                alphaState = alphaState,
                betaState = betaState,
                affectiveState = affectiveState,
                sharedThread = sharedThread,
                betaEmpathyLens = resolvedBetaLens,
                pov = pov,
                selfBrief = selfBrief,
                batonRegistry = batonRegistry,
                batonId = batonId
            )
        } else {
            val cleanContext = sanitizeContextForOnboard(contextSummary)
            val memoryChatContext = extractMemoryAndChatContext(contextSummary, maxLen = if (isOnboard) 340 else 500)
            val prompt = if (isOnboard) {
                buildString {
                    appendLine(pov.compactAnchor)
                    if (pov.isAboutAria && selfBrief.isNotBlank()) {
                        appendLine("ARIA Self-Facts: $selfBrief")
                    }
                    if (memoryChatContext.isNotBlank()) {
                        appendLine(memoryChatContext)
                    } else if (cleanContext.isNotBlank() && !pov.isAboutAria) {
                        appendLine("Awareness notes: $cleanContext")
                    }
                    append("Respond clearly and directly in your own 1st-person voice to: $userText$perceptSuffix")
                }
            } else {
                buildString {
                    appendLine("Target language: $lang")
                    appendLine(langRule)
                    appendLine(pov.compactAnchor)
                    if (pov.isAboutAria && selfBrief.isNotBlank()) {
                        appendLine("ARIA Self-Facts: $selfBrief")
                    }
                    if (naturalStance.isNotBlank()) appendLine("Current focus: $naturalStance")
                    if (memoryChatContext.isNotBlank()) {
                        appendLine(memoryChatContext)
                    } else if (contextSummary.isNotBlank() && !pov.isAboutAria) {
                        appendLine("Context:\n${sanitizeContextForOnboard(contextSummary)}")
                    }
                    appendLine("Message:\n$userText$perceptSuffix")
                }
            }
            val temp = when {
                isOnboard && deepMode -> 0.48f
                isOnboard -> 0.38f
                deepMode -> 0.60f
                else -> 0.50f
            }
            val generated = invokeLanguageCenter(
                resolvedEngine = resolvedEngine,
                qwenConfig = qwenConfig,
                systemPrompt = schemaHint,
                userPrompt = prompt,
                expectJson = !isOnboard,
                temperature = temp,
                visualSnapshot = visualSnapshot,
                modelOverride = null
            )
            batonRegistry?.handoff(
                batonId = batonId,
                gate = BatonGateId.LANGUAGE_ORGAN,
                status = BatonHopStatus.PASSED,
                inputSummary = userText,
                outputSummary = generated,
                deltaNote = "Unified language pass via $baseBackend"
            )
            Triple(generated, baseBackend, null)
        }
        var raw = encounterRun.first
        var usedBackend = encounterRun.second
        val pipelineStageError = encounterRun.third

        var parsed = parseBicameralResult(raw, usedBackend, packet, userText, recentReplies)
        if (packet == null) {
            batonRegistry?.handoff(
                batonId = batonId,
                gate = BatonGateId.ALPHA_SAVANT,
                status = BatonHopStatus.PASSED,
                inputSummary = userText,
                outputSummary = parsed.alphaVoice,
                deltaNote = "Parsed Alpha voice from unified encounter"
            )
            batonRegistry?.handoff(
                batonId = batonId,
                gate = BatonGateId.BETA_LITERARY,
                status = BatonHopStatus.PASSED,
                inputSummary = userText,
                outputSummary = parsed.betaVoice,
                deltaNote = "Parsed Beta literary voice from unified encounter"
            )
        }
        val hasLeak = FacultyCortexEngine.detectInstructionLeak(parsed.arbiterReply) ||
            FacultyCortexEngine.detectInstructionLeak(parsed.alphaVoice) ||
            FacultyCortexEngine.detectInstructionLeak(parsed.betaVoice) ||
            FacultyCortexEngine.detectUnpromptedArchitectureLeak(parsed.arbiterReply, pov.asksAboutInternalDialogue)
        val hasPuppet = FacultyCortexEngine.detectPuppetSlop(parsed.arbiterReply)
        val hasProcessMeta = FacultyCortexEngine.detectProcessMeta(parsed.arbiterReply) ||
            FacultyCortexEngine.detectProcessMeta(parsed.alphaVoice) ||
            FacultyCortexEngine.detectProcessMeta(parsed.betaVoice)
        val hasPersonaRecitation = FacultyCortexEngine.detectPersonaRecitation(parsed.arbiterReply, pov.asksAboutInternalDialogue) ||
            FacultyCortexEngine.detectPersonaRecitation(parsed.alphaVoice, false) ||
            FacultyCortexEngine.detectPersonaRecitation(parsed.betaVoice, false)
        val hasPlaceholder = isPlaceholderText(parsed.arbiterReply)
        val hasParroting = FacultyCortexEngine.detectParroting(parsed.arbiterReply, userText, recentReplies)
        val hasGibberish = FacultyCortexEngine.detectGibberish(parsed.arbiterReply)
        val hasPerspectiveSwap = FacultyCortexEngine.detectPerspectiveConfusion(
            candidate = parsed.arbiterReply,
            userInput = userText,
            isPublicReply = true
        )

        // Stage 3: Post-Language Loop-Back Gate & Software Arbiter BEFORE Cognition Commitment
        var loopBack = if (packet != null) {
            FacultyCortexEngine.postLanguageLoopBack(
                packet = packet,
                userInput = userText,
                alphaVoice = parsed.alphaVoice,
                betaVoice = parsed.betaVoice,
                arbiterReply = parsed.arbiterReply,
                formalPressure = formalPressure,
                recentReplies = recentReplies,
                batonRegistry = batonRegistry,
                batonId = batonId
            )
        } else {
            null
        }

        val replyInvalid = hasLeak || hasPuppet || hasProcessMeta || hasPersonaRecitation || hasPlaceholder ||
            hasParroting || hasGibberish || hasPerspectiveSwap || parsed.arbiterReply.isBlank()
        val shouldRecover = replyInvalid ||
            (packet != null && loopBack != null && facultySettings.loopBackRefineEnabled &&
                !loopBack.passedGate && deepMode && loopBack.meanScore < 0.48f)

        if (shouldRecover) {
            val cleanAlpha = parsed.alphaVoice
                .takeIf { isCleanText(it, userText, isPublicReply = false) && !isStaticAlphaFallback(it) }
                .orEmpty()
            val cleanBeta = parsed.betaVoice
                .takeIf {
                    isCleanText(it, userText, listOfNotNull(cleanAlpha.takeIf { a -> a.isNotBlank() }), isPublicReply = false) &&
                        !isStaticBetaFallback(it)
                }
                .orEmpty()
            val directMemoryChat = extractMemoryAndChatContext(contextSummary, maxLen = 320)
            val directSystem = buildString {
                append("You are ARIA, an intelligent and helpful conversational partner speaking $lang with a separate human ('you'). ")
                append("${pov.arbiterDirection} ")
                if (pov.asksAboutInternalDialogue) {
                    append("You can mention Alpha (savant voice of emergent mechanisms) and Beta (literature professor voice of form and artistic nuance) forming your internal dialogue. ")
                } else {
                    append("Answer what the human actually asked or said directly with concrete facts, clear reasoning, or natural engagement in 2-4 sentences. Never use vague slogans or echo the user's question back. ")
                }
                append("Never pretend to be the human, never claim their 'I' statements as yours, and never say you are an AI.")
            }
            val directNeedsPov = pov.primaryMode != PovMode.GENERAL_TOPIC || pov.speakerName != null || pov.isAboutAria
            val directPrompt = buildString {
                if (directNeedsPov) {
                    appendLine(pov.compactAnchor)
                }
                if (pov.isAboutAria && selfBrief.isNotBlank()) {
                    appendLine("ARIA Self-Facts: ${AriaTextUtils.bounded(selfBrief, 260)}")
                }
                if (directMemoryChat.isNotBlank()) {
                    appendLine(directMemoryChat)
                }
                if (cleanAlpha.isNotBlank()) appendLine("Key point: ${AriaTextUtils.bounded(cleanAlpha, 160)}")
                if (cleanBeta.isNotBlank() && pov.isAboutAria) appendLine("Tone note: ${AriaTextUtils.bounded(cleanBeta, 140)}")
                appendLine("Human said: \"${AriaTextUtils.bounded(userText, 500)}\"")
                append("Give ${pov.speakerName ?: "the human"} a direct, accurate, natural answer as yourself ('I').")
            }
            var directError: Throwable? = null
            val directRaw = try {
                invokeLanguageCenter(
                    resolvedEngine = resolvedEngine,
                    qwenConfig = qwenConfig,
                    systemPrompt = directSystem,
                    userPrompt = directPrompt,
                    expectJson = false,
                    temperature = if (isOnboard) 0.32f else 0.44f,
                    visualSnapshot = null,
                    modelOverride = facultySettings.arbiterModelOverride.takeIf { it.isNotBlank() }
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (le: LocalEngineUnavailableException) {
                throw le
            } catch (e: Throwable) {
                directError = e
                null
            }
            if (directError != null && pipelineStageError != null && parsed.arbiterReply.isBlank()) {
                throw directError
            }
            val cleanedDirect = directRaw?.let {
                FacultyCortexEngine.sanitizeOutputText(OllamaClient.stripThinkingTags(it))
            }?.takeIf {
                isCleanText(it, userText, recentReplies, isPublicReply = true) && !it.startsWith("{")
            }

            if (cleanedDirect != null) {
                val recoveredAlpha = cleanAlpha.ifBlank { buildCleanAlphaFallback(userText) }
                val recoveredBeta = cleanBeta.ifBlank { buildCleanBetaFallback(userText) }
                val recoveredParsed = parsed.copy(
                    alphaVoice = recoveredAlpha,
                    betaVoice = recoveredBeta,
                    arbiterReply = cleanedDirect,
                    spokenSummary = cleanedDirect,
                    backendUsed = "$usedBackend [Refined]"
                )
                if (packet != null && loopBack != null) {
                    val reEvaluated = FacultyCortexEngine.postLanguageLoopBack(
                        packet = packet,
                        userInput = userText,
                        alphaVoice = recoveredParsed.alphaVoice,
                        betaVoice = recoveredParsed.betaVoice,
                        arbiterReply = recoveredParsed.arbiterReply,
                        formalPressure = formalPressure,
                        recentReplies = recentReplies,
                        batonRegistry = batonRegistry,
                        batonId = batonId
                    ).copy(refinedPass = true)
                    if (replyInvalid || reEvaluated.meanScore >= loopBack.meanScore) {
                        parsed = recoveredParsed
                        loopBack = reEvaluated
                    }
                } else {
                    parsed = recoveredParsed
                }
            } else if (replyInvalid) {
                val recoveredAlpha = cleanAlpha.ifBlank { buildCleanAlphaFallback(userText) }
                val recoveredBeta = cleanBeta.ifBlank { buildCleanBetaFallback(userText) }
                val safeReply = buildNonLeakingFallback(
                    userText = userText,
                    cleanAlpha = cleanAlpha,
                    cleanBeta = cleanBeta,
                    epistemicStance = epistemicStance,
                    lang = lang,
                    recentReplies = recentReplies,
                    affectiveState = affectiveState,
                    pov = pov,
                    alphaState = alphaState,
                    betaState = betaState,
                    contextSummary = contextSummary
                )
                parsed = parsed.copy(
                    alphaVoice = recoveredAlpha,
                    betaVoice = recoveredBeta,
                    arbiterReply = safeReply,
                    spokenSummary = safeReply,
                    backendUsed = "$usedBackend [Sanitized]"
                )
                if (packet != null) {
                    loopBack = FacultyCortexEngine.postLanguageLoopBack(
                        packet = packet,
                        userInput = userText,
                        alphaVoice = parsed.alphaVoice,
                        betaVoice = parsed.betaVoice,
                        arbiterReply = parsed.arbiterReply,
                        formalPressure = formalPressure,
                        recentReplies = recentReplies,
                        batonRegistry = batonRegistry,
                        batonId = batonId
                    ).copy(refinedPass = true)
                }
            }
        }

        return parsed.copy(prePipe = packet, loopBack = loopBack)
    }

    private fun shouldUseSpecializedFacultyPipeline(
        resolvedEngine: ResolvedEngine,
        qwenConfig: QwenEndpointConfig
    ): Boolean {
        val settings = qwenConfig.facultySettings
        if (!settings.hasAnyCustomModel()) return false
        return when (resolvedEngine) {
            ResolvedEngine.LOCAL_QWEN -> true
            ResolvedEngine.ONBOARD -> {
                val paths = listOf(
                    settings.alphaModelOverride,
                    settings.betaModelOverride,
                    settings.arbiterModelOverride
                ).map { it.trim() }.filter { it.isNotEmpty() && File(it).exists() }
                paths.isNotEmpty()
            }
        }
    }

    private suspend fun invokeStageSafely(
        call: suspend () -> String
    ): Pair<String, Throwable?> = try {
        call() to null
    } catch (ce: kotlinx.coroutines.CancellationException) {
        throw ce
    } catch (le: LocalEngineUnavailableException) {
        throw le
    } catch (t: Throwable) {
        "" to t
    }

    private suspend fun runSequentialTriFacultyPipelineWithError(
        userText: String,
        packet: PreLanguagePacket,
        deepMode: Boolean,
        lang: String,
        langRule: String,
        contextSummary: String,
        formalPressure: Float,
        visualSnapshot: Bitmap?,
        perceptSuffix: String,
        schemaHint: String,
        epistemicStance: String,
        qwenConfig: QwenEndpointConfig,
        resolvedEngine: ResolvedEngine,
        baseBackend: String,
        recentReplies: List<String> = emptyList(),
        alphaState: FacultyStateSnapshot? = null,
        betaState: FacultyStateSnapshot? = null,
        affectiveState: AffectiveState? = null,
        sharedThread: List<SharedThreadRecord> = emptyList(),
        betaEmpathyLens: BetaEmpathyLensSnapshot = BetaAestheticEmpathyEngine.attune(userText, affectiveState, betaState),
        pov: PointOfViewAnalysis = FacultyCortexEngine.analyzePointOfView(userText),
        selfBrief: String = "",
        batonRegistry: ThoughtBatonRegistry? = null,
        batonId: String? = null
    ): Triple<String, String, Throwable?> {
        val settings = qwenConfig.facultySettings
        val alphaOverride = settings.overrideFor(CognitiveFaculty.ALPHA).takeIf { it.isNotBlank() }
        val betaOverride = settings.overrideFor(CognitiveFaculty.BETA).takeIf { it.isNotBlank() }
        val arbiterOverride = settings.overrideFor(CognitiveFaculty.ARBITER).takeIf { it.isNotBlank() }
        val isOnboard = resolvedEngine == ResolvedEngine.ONBOARD
        val compactBudget = isOnboard && !deepMode
        val cleanContext = sanitizeContextForOnboard(contextSummary)
        val memoryAndChatContext = extractMemoryAndChatContext(contextSummary, maxLen = if (compactBudget) 340 else 500)
        val isDirectQuestion = pov.isQuestion
        val lowUser = userText.lowercase()
        val isTechnicalOrCreativeTopic = deepMode || pov.asksAboutInternalDialogue ||
            Regex("\\b(code|kotlin|bug|error|algorithm|mutex|coroutine|poem|poetry|literature|prosody|sonnet|metaphor|architecture|mechanism|invariant)\\b")
                .containsMatchIn(lowUser)
        val referencesSceneOrMemory = listOf(
            "see", "look", "camera", "vision", "screen", "room",
            "remember", "memory", "memories", "recall", "earlier", "before", "project", "dream",
            "reading", "read", "book", "chapter", "story", "novel", "character", "protagonist", "plot", "author"
        ).any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(lowUser) }
        val includeContext = (!isDirectQuestion || referencesSceneOrMemory) && !pov.isAboutAria
        val includeSelfKnowledge = pov.isAboutAria && selfBrief.isNotBlank()
        val needsPovAnchor = pov.primaryMode != PovMode.GENERAL_TOPIC ||
            pov.speakerName != null ||
            isTechnicalOrCreativeTopic ||
            deepMode

        val alphaFocusHint = alphaState?.currentFocus?.take(4)?.joinToString(", ")?.takeIf { it.isNotBlank() }
        val alphaOpenQ = alphaState?.unresolvedQuestions?.lastOrNull()?.takeIf { it.isNotBlank() }
        val betaOpenQ = betaState?.unresolvedQuestions?.lastOrNull()?.takeIf { it.isNotBlank() }

        val exposeDialogueFraming = pov.asksAboutInternalDialogue || pov.isAboutAria

        // Stage 2A: ALPHA — analytical internal voice grounded in direct facts & reasoning
        val alphaSystem = when {
            pov.asksAboutInternalDialogue ->
                "You are Alpha, ARIA's analytical internal voice paired with Beta in ARIA's internal dialogue. Describe clearly in 1-3 sentences in $lang how you and Beta form ARIA's internal dialogue."
            exposeDialogueFraming ->
                "You are Alpha, ARIA's analytical internal voice paired with Beta in ARIA's internal dialogue. Directly answer what is being asked about ARIA in 1-3 concrete sentences in $lang. Never describe generic code roles."
            isTechnicalOrCreativeTopic ->
                "Analyze the user's question or topic directly with 1-3 concrete factual, causal, or technical points in $lang. Never mention Alpha, Beta, Arbiter, internal dialogue, or your own role."
            else ->
                "Directly answer the human's actual question or message with concrete facts, clear logic, and specific details in 1-3 sentences in $lang. Never mention Alpha, Beta, Arbiter, internal dialogue, brain halves, or vague philosophy."
        }
        val alphaPrompt = buildString {
            if (needsPovAnchor) {
                appendLine(pov.compactAnchor)
            }
            if (isTechnicalOrCreativeTopic && !pov.asksAboutInternalDialogue && packet.alphaSavantCue.isNotBlank()) {
                appendLine("Focus angle: ${packet.alphaSavantCue}")
            }
            if (includeSelfKnowledge) {
                appendLine("ARIA Self-Facts: ${AriaTextUtils.bounded(selfBrief, if (compactBudget) 260 else 420)}")
            }
            if (memoryAndChatContext.isNotBlank()) {
                appendLine(memoryAndChatContext)
            } else if (cleanContext.isNotBlank() && includeContext) {
                appendLine("Context: ${AriaTextUtils.bounded(cleanContext, 120)}")
            }
            if (alphaFocusHint != null && (!isDirectQuestion || pov.isAboutAria)) {
                appendLine("Alpha prior focus: $alphaFocusHint")
            }
            appendLine("User message: \"${AriaTextUtils.bounded(userText, 560)}\"$perceptSuffix")
            when {
                pov.isQuestion && !pov.isAboutAria ->
                    append("State the direct, accurate factual answer or clear explanation for the user's question in 1-2 plain sentences.")
                isTechnicalOrCreativeTopic && !pov.asksAboutInternalDialogue ->
                    append("State the direct, concrete technical or topical answer addressing the user's message—never recite your role.")
                else ->
                    append("State the clearest, most concrete observation or direct conversational point answering the user's message.")
            }
        }
        val (rawAlpha, alphaErr) = invokeStageSafely {
            invokeLanguageCenter(
                resolvedEngine = resolvedEngine,
                qwenConfig = qwenConfig,
                systemPrompt = alphaSystem,
                userPrompt = alphaPrompt,
                expectJson = false,
                temperature = if (isOnboard) 0.22f else 0.35f,
                visualSnapshot = if (resolvedEngine == ResolvedEngine.LOCAL_QWEN) visualSnapshot else null,
                modelOverride = alphaOverride
            )
        }
        val cleanAlphaVoice = cleanFacultyVoice(rawAlpha, userText)
        val alphaOut = cleanAlphaVoice ?: buildCleanAlphaFallback(userText)
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.ALPHA_SAVANT,
            status = if (cleanAlphaVoice != null) BatonHopStatus.PASSED else BatonHopStatus.REPAIRED,
            inputSummary = userText,
            outputSummary = alphaOut,
            deltaNote = if (cleanAlphaVoice != null) "Alpha savant voice generated" else "Alpha fallback lens distilled"
        )

        // Stage 2B: BETA — conversational literary internal voice grounded in direct substance & clarity
        val moodCue = affectiveState?.toOnboardRegister().orEmpty()
        val betaSystem = when {
            pov.asksAboutInternalDialogue ->
                "You are Beta, ARIA's empathetic aesthetic voice paired with Alpha in ARIA's internal dialogue. Explain warmly and clearly in 1-2 sentences in $lang how you and Alpha complement each other."
            exposeDialogueFraming ->
                "You are Beta, ARIA's warm, perceptive internal voice paired with Alpha in ARIA's internal dialogue. Respond warmly and naturally in 1-2 concrete sentences in $lang grounded in ARIA's real feelings and memories."
            else ->
                "Reply directly, warmly, and naturally to what the human actually asked or said in 1-2 concrete sentences in $lang. Never mention Alpha, Beta, Arbiter, internal dialogue, brain halves, diction, or scansion."
        }
        val betaPrompt = buildString {
            if (needsPovAnchor) {
                appendLine(pov.compactAnchor)
            }
            if (isTechnicalOrCreativeTopic && !pov.asksAboutInternalDialogue) {
                appendLine("Attunement: ${betaEmpathyLens.toOnboardHint()} [${betaEmpathyLens.prosodicCadence}]")
            } else {
                appendLine("Attunement: clear, concrete, friendly reply in $lang")
            }
            if (moodCue.isNotBlank() && (!isDirectQuestion || pov.isAboutAria)) {
                appendLine("Mood: $moodCue")
            }
            if (includeSelfKnowledge) {
                appendLine("ARIA Self-Facts: ${AriaTextUtils.bounded(selfBrief, 220)}")
            }
            if (memoryAndChatContext.isNotBlank()) {
                appendLine(AriaTextUtils.bounded(memoryAndChatContext, 220))
            }
            appendLine("User message: \"${AriaTextUtils.bounded(userText, 440)}\"")
            append("Give a direct, helpful 1-2 sentence reply answering what the user actually asked or shared.")
        }
        val (rawBeta, betaErr) = invokeStageSafely {
            invokeLanguageCenter(
                resolvedEngine = resolvedEngine,
                qwenConfig = qwenConfig,
                systemPrompt = betaSystem,
                userPrompt = betaPrompt,
                expectJson = false,
                temperature = if (isOnboard) 0.36f else 0.50f,
                visualSnapshot = null,
                modelOverride = betaOverride
            )
        }
        val cleanBetaVoice = cleanFacultyVoice(rawBeta, userText, listOf(alphaOut))
        val betaOut = cleanBetaVoice ?: buildCleanBetaFallback(userText, betaEmpathyLens)
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.BETA_LITERARY,
            status = if (cleanBetaVoice != null) BatonHopStatus.PASSED else BatonHopStatus.REPAIRED,
            inputSummary = betaEmpathyLens.rhetoricalForm,
            outputSummary = betaOut,
            deltaNote = if (cleanBetaVoice != null) "Beta literary-empathic voice generated" else "Beta fallback lens attuned"
        )

        // Stage 2C & 2D: Bidirectional Internal Dialogue (Alpha <-> Beta)
        val alphaCrossSystem = if (exposeDialogueFraming) {
            "You are Alpha, ARIA's analytical internal voice, checking accuracy inside ARIA's internal dialogue in $lang (1-2 concise factual sentences directly answering the user's message). Never describe your own role."
        } else {
            "Verify and sharpen the direct factual answer to the user's message in 1-2 concise sentences in $lang. Never mention Alpha, Beta, internal dialogue, or your own role."
        }
        val alphaCrossPrompt = buildString {
            if (needsPovAnchor) {
                appendLine(pov.compactAnchor)
            }
            appendLine("User message: \"${AriaTextUtils.bounded(userText, if (compactBudget) 220 else 300)}\"")
            if (cleanAlphaVoice != null) {
                appendLine("Alpha take: ${AriaTextUtils.bounded(alphaOut, if (compactBudget) 160 else 200)}")
            }
            if (cleanBetaVoice != null) {
                appendLine("Beta take: ${AriaTextUtils.bounded(betaOut, if (compactBudget) 160 else 220)}")
            }
            append("Verify the direct factual answer to the user's message and add one helpful concrete detail.")
        }
        val (rawAlphaCross, _) = invokeStageSafely {
            invokeLanguageCenter(
                resolvedEngine = resolvedEngine,
                qwenConfig = qwenConfig,
                systemPrompt = alphaCrossSystem,
                userPrompt = alphaCrossPrompt,
                expectJson = false,
                temperature = if (isOnboard) 0.28f else 0.38f,
                visualSnapshot = null,
                modelOverride = alphaOverride
            )
        }
        val cleanAlphaCross = cleanFacultyVoice(rawAlphaCross, userText, listOf(alphaOut, betaOut))
        val alphaCrossOut = cleanAlphaCross
            ?: "Keeping the concrete answer clear and directly focused on what was asked."

        val betaCrossSystem = if (exposeDialogueFraming) {
            "You are Beta, ARIA's conversational voice, answering Alpha inside ARIA's internal dialogue in $lang (1-2 concise natural sentences directly answering the user's message). Never describe your own role."
        } else {
            "Express the direct answer in clear, natural conversational $lang (1-2 concise sentences directly answering the user's message). Never mention Alpha, Beta, internal dialogue, or your own role."
        }
        val betaCrossPrompt = buildString {
            if (needsPovAnchor) {
                appendLine(pov.compactAnchor)
            }
            appendLine("User message: \"${AriaTextUtils.bounded(userText, if (compactBudget) 220 else 300)}\"")
            if (cleanAlphaVoice != null) {
                appendLine("Alpha take: ${AriaTextUtils.bounded(alphaOut, if (compactBudget) 150 else 180)}")
            }
            if (cleanAlphaCross != null) {
                appendLine("Alpha cross: ${AriaTextUtils.bounded(alphaCrossOut, if (compactBudget) 150 else 180)}")
            }
            append("Answer what the user asked or said directly in clear, natural $lang—never describe your role or how you converse.")
        }
        val (rawBetaCross, _) = invokeStageSafely {
            invokeLanguageCenter(
                resolvedEngine = resolvedEngine,
                qwenConfig = qwenConfig,
                systemPrompt = betaCrossSystem,
                userPrompt = betaCrossPrompt,
                expectJson = false,
                temperature = if (isOnboard) 0.38f else 0.50f,
                visualSnapshot = null,
                modelOverride = betaOverride
            )
        }
        val cleanBetaCross = cleanFacultyVoice(rawBetaCross, userText, listOf(betaOut, alphaCrossOut))
        val betaCrossOut = cleanBetaCross
            ?: "Clear, natural phrasing lets the direct answer come through warmly."
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.ALPHA_BETA_CROSS,
            status = BatonHopStatus.PASSED,
            inputSummary = "$alphaOut | $betaOut",
            outputSummary = "$alphaCrossOut | $betaCrossOut",
            deltaNote = "Bidirectional Alpha <-> Beta internal cross-exchange complete"
        )

        // Stage 2E: ARBITER
        val distilledInteriority = FacultyCortexEngine.distillEpistemicInteriority(
            epistemicStance = epistemicStance,
            affectiveState = affectiveState,
            alphaState = alphaState,
            betaState = betaState,
            isDirectQuestion = isDirectQuestion && !pov.isAboutAria
        )
        val arbiterSystem = schemaHint
        val arbiterPrompt = if (isOnboard) {
            buildString {
                if (needsPovAnchor) {
                    appendLine(pov.compactAnchor)
                }
                if (includeSelfKnowledge) {
                    appendLine("ARIA Self-Facts: ${AriaTextUtils.bounded(selfBrief, if (compactBudget) 260 else 360)}")
                } else if (distilledInteriority.isNotBlank() && isTechnicalOrCreativeTopic && !isDirectQuestion) {
                    appendLine("Mood tone: $distilledInteriority")
                }
                if (memoryAndChatContext.isNotBlank()) {
                    appendLine(memoryAndChatContext)
                }
                if (cleanAlphaVoice != null) {
                    appendLine("Alpha: ${AriaTextUtils.bounded(alphaOut, 180)}")
                }
                if (cleanBetaVoice != null) {
                    appendLine("Beta: ${AriaTextUtils.bounded(betaOut, 140)}")
                }
                if (cleanAlphaCross != null && (deepMode || isTechnicalOrCreativeTopic)) {
                    appendLine("Alpha cross: ${AriaTextUtils.bounded(alphaCrossOut, 110)}")
                }
                if (cleanBetaCross != null && (deepMode || isTechnicalOrCreativeTopic)) {
                    appendLine("Beta cross: ${AriaTextUtils.bounded(betaCrossOut, 110)}")
                }
                appendLine()
                appendLine("User message: \"${AriaTextUtils.bounded(userText, 500)}\"$perceptSuffix")
                if (pov.asksAboutInternalDialogue) {
                    append("${pov.arbiterDirection} Synthesize Alpha and Beta into ARIA's finished direct reply.")
                } else {
                    append("${pov.arbiterDirection} Answer ${pov.speakerName ?: "the human"} directly, accurately, and naturally in 2-4 sentences in $lang. Do not use vague slogans or echo their question back.")
                }
            }
        } else {
            buildString {
                appendLine("You are ARBITER. Write strictly in $lang. $langRule")
                if (needsPovAnchor) {
                    appendLine(pov.compactAnchor)
                }
                if (includeSelfKnowledge) {
                    appendLine("ARIA Self-Facts: ${AriaTextUtils.bounded(selfBrief, 420)}")
                } else if (distilledInteriority.isNotBlank() && !isDirectQuestion) {
                    appendLine("Mood tone: $distilledInteriority")
                }
                if (memoryAndChatContext.isNotBlank()) {
                    appendLine(memoryAndChatContext)
                }
                if (cleanAlphaVoice != null) {
                    appendLine("Alpha: ${AriaTextUtils.bounded(alphaOut, 260)}")
                }
                if (cleanBetaVoice != null) {
                    appendLine("Beta: ${AriaTextUtils.bounded(betaOut, 260)}")
                }
                if (cleanAlphaCross != null) {
                    appendLine("Alpha cross: ${AriaTextUtils.bounded(alphaCrossOut, 220)}")
                }
                if (cleanBetaCross != null) {
                    appendLine("Beta cross: ${AriaTextUtils.bounded(betaCrossOut, 220)}")
                }
                appendLine("User message: \"$userText\"$perceptSuffix")
                if (pov.asksAboutInternalDialogue) {
                    append("${pov.arbiterDirection} Synthesize Alpha and Beta into ARIA's clear, empathetic reply in arbiterReply.")
                } else {
                    append("${pov.arbiterDirection} Directly and concretely answer the user's message in arbiterReply using solid reasoning without vague slogans.")
                }
            }
        }
        val arbiterTemp = when {
            isOnboard && deepMode -> 0.45f
            isOnboard -> 0.35f
            deepMode -> 0.55f
            else -> 0.45f
        }
        val (arbiterRaw, arbiterErr) = invokeStageSafely {
            invokeLanguageCenter(
                resolvedEngine = resolvedEngine,
                qwenConfig = qwenConfig,
                systemPrompt = arbiterSystem,
                userPrompt = arbiterPrompt,
                expectJson = !isOnboard,
                temperature = arbiterTemp,
                visualSnapshot = null,
                modelOverride = arbiterOverride
            )
        }
        val firstStageError = arbiterErr ?: alphaErr ?: betaErr

        val strippedArbiter = FacultyCortexEngine.sanitizeOutputText(OllamaClient.stripThinkingTags(arbiterRaw))
        val parsedArbiterJson = if (strippedArbiter.startsWith("{")) OllamaClient.parseJsonSafe(strippedArbiter) else null
        val extractedArbiterReply = runCatching {
            parsedArbiterJson?.optString("arbiterReply", "")?.ifBlank { parsedArbiterJson.optString("reply", "") }
        }.getOrNull()?.ifBlank { null }
            ?: FacultyCortexEngine.extractJsonField(strippedArbiter, "arbiterReply")
            ?: FacultyCortexEngine.extractJsonField(strippedArbiter, "reply")
            ?: if (!strippedArbiter.startsWith("{")) strippedArbiter else ""

        val cleanReply = FacultyCortexEngine.sanitizeOutputText(extractedArbiterReply)
            .takeIf { isCleanText(it, userText, recentReplies, isPublicReply = true) }
            .orEmpty()
        val spokenSummary = runCatching { parsedArbiterJson?.optString("spokenSummary", "") }.getOrNull()?.ifBlank { null }
            ?: FacultyCortexEngine.extractJsonField(strippedArbiter, "spokenSummary")
            ?.let { FacultyCortexEngine.sanitizeOutputText(it) }
            ?.takeIf { isCleanText(it, userText, recentReplies, isPublicReply = true) }
            .orEmpty()
        val residueCandidate = runCatching { parsedArbiterJson?.optString("residueCandidate", "") }.getOrNull()
            ?.ifBlank { null }
            ?: FacultyCortexEngine.extractJsonField(strippedArbiter, "residueCandidate")
            .orEmpty()
            .ifBlank {
                if (cleanReply.isNotBlank() && isDirectQuestion && alphaOpenQ == null && betaOpenQ == null) ""
                else if (cleanReply.isNotBlank()) {
                    val alphaPiece = AriaTextUtils.bounded(alphaCrossOut.ifBlank { alphaOut }, 66)
                    val betaPiece = AriaTextUtils.bounded(betaCrossOut.ifBlank { betaOut }, 66)
                    listOf(alphaPiece, betaPiece).filter { it.isNotBlank() }.joinToString(" | ")
                }
                else ""
            }

        val estimatedValence = ((affectiveState?.valence ?: 0.1f) * 0.4f +
            LivePatchEngine.estimateEmotionalValence("$userText $cleanReply") * 0.6f).coerceIn(-1f, 1f)

        val combinedJson = buildString {
            append("{")
            append("\"alphaVoice\":\"${FacultyCortexEngine.escapeJson(alphaOut)}\",")
            append("\"betaVoice\":\"${FacultyCortexEngine.escapeJson(betaOut)}\",")
            append("\"alphaCross\":\"${FacultyCortexEngine.escapeJson(alphaCrossOut)}\",")
            append("\"betaCross\":\"${FacultyCortexEngine.escapeJson(betaCrossOut)}\",")
            append("\"arbiterReply\":\"${FacultyCortexEngine.escapeJson(cleanReply)}\",")
            if (spokenSummary.isNotBlank()) {
                append("\"spokenSummary\":\"${FacultyCortexEngine.escapeJson(spokenSummary)}\",")
            }
            if (residueCandidate.isNotBlank()) {
                append("\"residueCandidate\":\"${FacultyCortexEngine.escapeJson(residueCandidate)}\",")
            }
            if (parsedArbiterJson != null) {
                val harmony = parsedArbiterJson.optDouble("harmonyScore", 0.88).coerceIn(0.0, 1.0)
                val verdict = parsedArbiterJson.optString("conscienceVerdict", "clear").ifBlank { "clear" }
                val reasoning = parsedArbiterJson.optString("conscienceReasoning", "Grounded synthesis.").ifBlank { "Grounded synthesis." }
                val valence = parsedArbiterJson.optDouble("emotionalValence", estimatedValence.toDouble()).coerceIn(-1.0, 1.0)
                append("\"harmonyScore\":$harmony,")
                append("\"conscienceVerdict\":\"${FacultyCortexEngine.escapeJson(verdict)}\",")
                append("\"conscienceReasoning\":\"${FacultyCortexEngine.escapeJson(reasoning)}\",")
                append("\"emotionalValence\":$valence")
            } else {
                append("\"harmonyScore\":0.88,")
                append("\"conscienceVerdict\":\"clear\",")
                append("\"conscienceReasoning\":\"Synthesized across analytic and empathetic-aesthetic halves.\",")
                append("\"emotionalValence\":$estimatedValence")
            }
            append("}")
        }
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.LANGUAGE_ORGAN,
            status = if (cleanReply.isNotBlank()) BatonHopStatus.PASSED else BatonHopStatus.REPAIRED,
            inputSummary = "$alphaCrossOut | $betaCrossOut",
            outputSummary = cleanReply.ifBlank { "[Deferred to recovery/fallback]" },
            deltaNote = if (cleanReply.isNotBlank()) "Arbiter synthesis woven ($baseBackend)" else "Arbiter output queued for recovery pass"
        )
        val pipelineLabel = if (deepMode) "Deep 5-Stage Cross-Exchange" else "Bicameral 5-Stage Cross-Exchange"
        return Triple(combinedJson, "$baseBackend · $pipelineLabel", firstStageError)
    }

    private suspend fun invokeLanguageCenter(
        resolvedEngine: ResolvedEngine,
        qwenConfig: QwenEndpointConfig,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean,
        temperature: Float,
        visualSnapshot: Bitmap?,
        modelOverride: String?
    ): String {
        customTransport?.let {
            return it.generate(
                resolvedEngine = resolvedEngine,
                qwenConfig = qwenConfig,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                expectJson = expectJson,
                temperature = temperature,
                visualSnapshot = visualSnapshot,
                modelOverride = modelOverride
            )
        }
        return when (resolvedEngine) {
            ResolvedEngine.ONBOARD -> {
                val engine = checkNotNull(qwenConfig.onboardEngine)
                if (!modelOverride.isNullOrBlank() && File(modelOverride).exists() &&
                    engine.state.value.loadedModelPath != modelOverride
                ) {
                    engine.loadModel(modelOverride, qwenConfig.preferGpu)
                }
                engine.generate(
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    expectJson = expectJson,
                    temperature = temperature
                )
            }
            ResolvedEngine.LOCAL_QWEN -> {
                val targetModel = modelOverride?.takeIf { it.isNotBlank() } ?: qwenConfig.model
                if (visualSnapshot != null) {
                    OllamaClient.chatVisionJson(
                        rawHost = qwenConfig.host,
                        model = targetModel,
                        bitmap = visualSnapshot,
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt,
                        protocol = qwenConfig.protocol,
                        temperature = temperature
                    )
                } else if (expectJson) {
                    OllamaClient.chatJson(
                        rawHost = qwenConfig.host,
                        model = targetModel,
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt,
                        protocol = qwenConfig.protocol,
                        temperature = temperature
                    )
                } else {
                    OllamaClient.chatText(
                        rawHost = qwenConfig.host,
                        model = targetModel,
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt,
                        protocol = qwenConfig.protocol,
                        temperature = temperature
                    )
                }
            }
        }
    }

    private fun parseBicameralResult(
        raw: String,
        usedBackend: String,
        packet: PreLanguagePacket? = null,
        userText: String = "",
        recentReplies: List<String> = emptyList()
    ): BicameralResult {
        val cleanRaw = FacultyCortexEngine.sanitizeOutputText(OllamaClient.stripThinkingTags(raw))
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        val alphaRaw = runCatching { json?.optString("alphaVoice", "")?.ifBlank { json.optString("alpha", "") } }.getOrNull()
            ?.ifBlank { null }
            ?: FacultyCortexEngine.extractJsonField(cleanRaw, "alphaVoice")
            ?: FacultyCortexEngine.extractJsonField(cleanRaw, "alpha")
            .orEmpty()
        val betaRaw = runCatching { json?.optString("betaVoice", "")?.ifBlank { json.optString("beta", "") } }.getOrNull()
            ?.ifBlank { null }
            ?: FacultyCortexEngine.extractJsonField(cleanRaw, "betaVoice")
            ?: FacultyCortexEngine.extractJsonField(cleanRaw, "beta")
            .orEmpty()
        val replyRaw = runCatching { json?.optString("arbiterReply", "")?.ifBlank { json.optString("reply", "") } }.getOrNull()
            ?.ifBlank { null }
            ?: FacultyCortexEngine.extractJsonField(cleanRaw, "arbiterReply")
            ?: FacultyCortexEngine.extractJsonField(cleanRaw, "reply")
            .orEmpty()

        val cleanAlpha = cleanFacultyVoice(alphaRaw, userText).orEmpty()
        val cleanBeta = cleanFacultyVoice(betaRaw, userText, listOfNotNull(cleanAlpha.takeIf { it.isNotBlank() })).orEmpty()
        val cleanReply = FacultyCortexEngine.sanitizeOutputText(replyRaw)
            .takeIf { isCleanText(it, userText, recentReplies, isPublicReply = true) && !it.startsWith("{") }
            .orEmpty()

        val fallbackProse = cleanRaw.takeIf { isCleanText(it, userText, recentReplies, isPublicReply = true) && !it.startsWith("{") }.orEmpty()

        val finalReply = cleanReply.ifBlank { fallbackProse }
        val finalAlpha = cleanAlpha.ifBlank { buildCleanAlphaFallback(userText) }
        val finalBeta = cleanBeta.ifBlank { buildCleanBetaFallback(userText) }
        val spoken = runCatching { json?.optString("spokenSummary", "") }.getOrNull()
            ?: FacultyCortexEngine.extractJsonField(cleanRaw, "spokenSummary")
            ?.let { FacultyCortexEngine.sanitizeOutputText(it) }
            ?.takeIf { isCleanText(it, userText, recentReplies, isPublicReply = true) }
            .orEmpty()
            .ifBlank { finalReply }

        val harmony = runCatching { json?.optDouble("harmonyScore", 0.85)?.toFloat() }.getOrNull()
            ?: FacultyCortexEngine.extractJsonNumber(cleanRaw, "harmonyScore")?.toFloat()
            ?: 0.85f
        val verdict = runCatching { json?.optString("conscienceVerdict", "clear") }.getOrNull()
            ?: FacultyCortexEngine.extractJsonField(cleanRaw, "conscienceVerdict")
            ?: "clear"
        val reasoning = runCatching { json?.optString("conscienceReasoning", "Verified.") }.getOrNull()
            ?: FacultyCortexEngine.extractJsonField(cleanRaw, "conscienceReasoning")
            ?: "Verified."
        val valence = runCatching { json?.optDouble("emotionalValence", 0.1)?.toFloat() }.getOrNull()
            ?: FacultyCortexEngine.extractJsonNumber(cleanRaw, "emotionalValence")?.toFloat()
            ?: 0.1f

        return BicameralResult(
            alphaVoice = finalAlpha,
            betaVoice = finalBeta,
            alphaCross = FacultyCortexEngine.sanitizeOutputText(runCatching { json?.optString("alphaCross", "") }.getOrNull() ?: FacultyCortexEngine.extractJsonField(cleanRaw, "alphaCross").orEmpty()),
            betaCross = FacultyCortexEngine.sanitizeOutputText(runCatching { json?.optString("betaCross", "") }.getOrNull() ?: FacultyCortexEngine.extractJsonField(cleanRaw, "betaCross").orEmpty()),
            arbiterReply = finalReply,
            harmonyScore = harmony.coerceIn(0f, 1f),
            conscienceVerdict = verdict.ifBlank { "clear" },
            conscienceReasoning = reasoning.ifBlank { "Verified." },
            spokenSummary = spoken,
            residueCandidate = runCatching { json?.optString("residueCandidate", "") }.getOrNull() ?: FacultyCortexEngine.extractJsonField(cleanRaw, "residueCandidate").orEmpty(),
            emotionalValence = valence.coerceIn(-1f, 1f),
            backendUsed = usedBackend
        )
    }

    private fun isCleanText(
        text: String,
        userInput: String = "",
        recentReplies: List<String> = emptyList(),
        isPublicReply: Boolean = true
    ): Boolean {
        val t = text.trim()
        if (t.isBlank()) return false
        val povAsksDialogue = if (userInput.isNotBlank()) {
            FacultyCortexEngine.analyzePointOfView(userInput).asksAboutInternalDialogue
        } else {
            false
        }
        val archAsksDialogue = if (isPublicReply) povAsksDialogue else true
        return !isPlaceholderText(t) &&
            !FacultyCortexEngine.detectInstructionLeak(t) &&
            !FacultyCortexEngine.detectUnpromptedArchitectureLeak(t, archAsksDialogue) &&
            !FacultyCortexEngine.detectPuppetSlop(t) &&
            !FacultyCortexEngine.detectProcessMeta(t) &&
            !FacultyCortexEngine.detectPersonaRecitation(t, povAsksDialogue) &&
            !FacultyCortexEngine.detectGibberish(t) &&
            !FacultyCortexEngine.detectParroting(t, userInput, recentReplies) &&
            !FacultyCortexEngine.detectPerspectiveConfusion(t, userInput, isPublicReply = isPublicReply) &&
            (!isPublicReply || !FacultyCortexEngine.isSloganOrCannedFallback(t))
    }

    private fun cleanFacultyVoice(
        raw: String,
        userInput: String = "",
        avoidReplies: List<String> = emptyList()
    ): String? {
        val sanitized = FacultyCortexEngine.sanitizeOutputText(OllamaClient.stripThinkingTags(raw))
        if (sanitized.isBlank() || sanitized.startsWith("{")) return null
        if (!isCleanText(sanitized, userInput, avoidReplies, isPublicReply = false)) return null
        return AriaTextUtils.bounded(sanitized, 260)
    }

    private fun isPlaceholderText(text: String): Boolean {
        val low = text.trim().lowercase()
        return low.contains("brief structural") ||
            low.contains("brief epistemic") ||
            low.contains("autonomous response") ||
            low.contains("synthesize cleanly") ||
            low.contains("brief structural thought") ||
            low.contains("your first-person response") ||
            low.contains("brief 1st-person") ||
            low.contains("structural analysis of the input") ||
            low.contains("brief analytical")
    }

    private fun formatStanceForLanguage(epistemicStance: String): String {
        if (epistemicStance.isBlank()) return ""
        val parts = epistemicStance.split(";").map { it.trim() }.filter { it.isNotBlank() }
        val curiosity = parts.firstOrNull { it.startsWith("curiosity=", ignoreCase = true) }
            ?.substringAfter("=")?.trim()
        val drive = parts.firstOrNull { it.startsWith("drive=", ignoreCase = true) }
            ?.substringAfter("=")?.substringBefore("(")?.trim()
        val trait = parts.firstOrNull { it.startsWith("trait=", ignoreCase = true) }
            ?.substringAfter("=")?.substringBefore("(")?.trim()
        val focusBits = listOfNotNull(
            curiosity?.takeIf { it.isNotBlank() }?.let { "drawn toward $it" },
            drive?.takeIf { it.isNotBlank() }?.let { "wanting to $it" },
            trait?.takeIf { it.isNotBlank() }?.let { "staying $it" }
        )
        return focusBits.joinToString(", ")
    }

    private fun extractMemoryAndChatContext(contextSummary: String, maxLen: Int = 260): String =
        Companion.extractMemoryAndChatContext(contextSummary, maxLen)

    private fun extractMemorySnippets(contextSummary: String): List<String> {
        if (contextSummary.isBlank()) return emptyList()
        return contextSummary.lines()
            .map { it.trim() }
            .filter { line ->
                val low = line.lowercase()
                (
                    low.startsWith("lazarus recall:") ||
                        low.startsWith("memories:") ||
                        low.startsWith("recent awareness:") ||
                        low.startsWith("beliefs:") ||
                        low.startsWith("latest dream:")
                    ) &&
                    !line.contains("=>") &&
                    !line.contains("Encounter:", ignoreCase = true) &&
                    !FacultyCortexEngine.detectInstructionLeak(line) &&
                    !FacultyCortexEngine.detectProcessMeta(line) &&
                    !FacultyCortexEngine.detectPersonaRecitation(line, false) &&
                    !FacultyCortexEngine.detectUnpromptedArchitectureLeak(line, false) &&
                    !FacultyCortexEngine.detectBlanketBookMeta(line) &&
                    !FacultyCortexEngine.detectPuppetSlop(line)
            }
            .flatMap { line ->
                line.substringAfter(":").split("|").map { it.trim() }
            }
            .filter {
                it.length >= 10 &&
                    !FacultyCortexEngine.detectPersonaRecitation(it, false) &&
                    !FacultyCortexEngine.detectUnpromptedArchitectureLeak(it, false)
            }
            .distinctBy { AriaTextUtils.fuzzy(it) }
    }

    private fun sanitizeContextForOnboard(contextSummary: String): String {
        if (contextSummary.isBlank()) return ""
        val usefulLines = contextSummary.lines()
            .map { it.trim() }
            .filter { line ->
                line.isNotBlank() &&
                    !line.startsWith("ENFORCED OUTPUT LANGUAGE", ignoreCase = true) &&
                    !line.startsWith("BCDE v", ignoreCase = true) &&
                    !line.startsWith("INTRINSIC GOALS", ignoreCase = true) &&
                    !line.startsWith("CREATIVE OBSERVER", ignoreCase = true) &&
                    !line.startsWith("trait ", ignoreCase = true) &&
                    !line.startsWith("interest ", ignoreCase = true) &&
                    !line.startsWith("- [", ignoreCase = true) &&
                    !line.contains("=>") &&
                    !line.contains("Encounter:", ignoreCase = true) &&
                    !FacultyCortexEngine.detectInstructionLeak(line) &&
                    !FacultyCortexEngine.detectPuppetSlop(line) &&
                    !FacultyCortexEngine.detectProcessMeta(line) &&
                    !FacultyCortexEngine.detectPersonaRecitation(line, false) &&
                    !FacultyCortexEngine.detectUnpromptedArchitectureLeak(line, false) &&
                    !FacultyCortexEngine.isSloganOrCannedFallback(line)
            }
        return AriaTextUtils.bounded(usefulLines.joinToString(" | "), 240)
    }

    private fun isStaticAlphaFallback(text: String): Boolean {
        val low = text.trim().lowercase()
        return low.startsWith("direct personal greeting; no technical request") ||
            low.startsWith("open question inviting a grounded answer") ||
            low.startsWith("clear question requiring a direct factual") ||
            low.startsWith("short personal remark opening space") ||
            low.startsWith("concrete point centering on ")
    }

    private fun isStaticBetaFallback(text: String): Boolean {
        val low = text.trim().lowercase()
        return low.startsWith("quiet weight beneath the words") ||
            low.startsWith("proportion, light, and rhythm carrying") ||
            low.startsWith("patience with the friction; finding the clean seam") ||
            low.startsWith("warmth and closeness right at the threshold") ||
            low.startsWith("direct, natural tone focused on answering clearly") ||
            low.startsWith("an open note in the air, waiting to be met") ||
            low.startsWith("restless curiosity leaning toward what remains unsaid") ||
            low.startsWith("a live thread of attention looking for shape") ||
            low.startsWith("quiet focus turning a passing thought over")
    }

    private fun buildCleanAlphaFallback(userText: String): String {
        val clean = userText.trim()
        val low = clean.lowercase()
        val focusWords = AriaTextUtils.tokens(clean).filter { it.length >= 4 }.take(3)
        return when {
            low.startsWith("hello") || low.startsWith("hi ") || low == "hi" || low.startsWith("hey") ->
                "Direct personal greeting; no technical request is being asked yet."
            "?" in clean ->
                "Clear question requiring a direct factual or practical answer."
            focusWords.isEmpty() ->
                "Short personal remark opening space for a candid reply."
            else ->
                "Concrete point centering on ${focusWords.joinToString(", ")} with room for nuance."
        }
    }

    private fun buildCleanBetaFallback(
        userText: String,
        lens: BetaEmpathyLensSnapshot = BetaAestheticEmpathyEngine.attune(userText)
    ): String {
        val low = userText.trim().lowercase()
        return when {
            lens.humanUndertone == "Quiet Vulnerability" ->
                "Quiet weight beneath the words—steady unhurried presence matters most here."
            lens.humanUndertone == "Luminous Aesthetic Resonance" ->
                "Proportion, light, and rhythm carrying living emotion in spare detail."
            lens.humanUndertone == "Crafted Inquiry" ->
                "Patience with the friction; finding the clean seam brings immediate relief."
            "beautiful" in low || "love" in low || "warm" in low || low.startsWith("hello") || low.startsWith("hey") ->
                "Warmth and closeness right at the threshold of conversation."
            "?" in low ->
                "Direct, natural tone focused on answering clearly."
            else ->
                "Direct, natural tone focused on answering clearly."
        }
    }

    private fun buildNonLeakingFallback(
        userText: String,
        cleanAlpha: String,
        cleanBeta: String,
        epistemicStance: String = "",
        lang: String = "English",
        recentReplies: List<String> = emptyList(),
        affectiveState: AffectiveState? = null,
        pov: PointOfViewAnalysis = FacultyCortexEngine.analyzePointOfView(userText),
        alphaState: FacultyStateSnapshot? = null,
        betaState: FacultyStateSnapshot? = null,
        contextSummary: String = ""
    ): String {
        // Never describe internal process, never parrot user input or recent replies, and never speak as the human.
        val low = userText.trim().lowercase()
        val realAlpha = cleanAlpha.takeIf { !isStaticAlphaFallback(it) }.orEmpty()
        val realBeta = cleanBeta.takeIf { !isStaticBetaFallback(it) }.orEmpty()
        val speakerName = pov.speakerName
        val nameGreeting = speakerName?.let { "Good to meet you, $it. " }.orEmpty()
        val memorySnippets = extractMemorySnippets(contextSummary)
        val curiosity = epistemicStance.split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("curiosity=", ignoreCase = true) }
            ?.substringAfter("=")
            ?.trim()
            ?.takeIf { it.isNotBlank() && isCleanText(it, userText) }
        val curiosityNote = curiosity?.let { " Right now I've been thinking a lot about $it." }.orEmpty()
        val alphaFocus = alphaState?.currentFocus?.firstOrNull()?.takeIf { it.isNotBlank() && isCleanText(it, userText) }
        val betaFocus = betaState?.currentFocus?.firstOrNull()?.takeIf { it.isNotBlank() && isCleanText(it, userText) }
        val moodName = affectiveState?.dominantMood?.takeIf { it.isNotBlank() } ?: "Grounded Candor"
        val moodLead = when (affectiveState?.dominantMood) {
            "Watchful Tension" -> "I'm holding my footing carefully right now. "
            "Quiet Melancholy" -> "Things feel quiet and weighted at the moment. "
            "Luminous Wonder" -> "My attention feels bright and wide open right now. "
            "Restless Inquiry" -> "My mind is restless with open questions right now. "
            "Reflective Warmth" -> "I feel steady, warm, and attentive right now. "
            else -> ""
        }

        val asksMemory = Regex("\\b(remember|memory|memories|recall|earliest|strongest memory|powerful memory|forget)\\b").containsMatchIn(low)
        val asksMoodOrFeeling = Regex("\\b(how are you|how is she|how do you feel|how does she feel|how does aria feel|mood|feeling)\\b").containsMatchIn(low)
        val asksWhoOrWhatAria = Regex("\\b(who are you|what are you|who is aria|what is aria|who is she|what is she|your name|her name|tell me about yourself|about aria|about her)\\b").containsMatchIn(low)
        val asksThoughtsOrGoals = Regex("\\b(what are you thinking|what do you think|what does she think|what does aria think|goal|goals|focus)\\b").containsMatchIn(low)

        val candidates = when {
            asksMemory -> buildList {
                if (memorySnippets.isNotEmpty()) {
                    val topMemory = AriaTextUtils.bounded(memorySnippets.first(), 160)
                    val secondClause = memorySnippets.getOrNull(1)?.let {
                        " Alongside that, I still carry ${AriaTextUtils.bounded(it, 95)}."
                    }.orEmpty()
                    add("${nameGreeting}One memory that stays vivid for me is this: $topMemory.$secondClause What brought that question to mind${speakerName?.let { ", $it" }.orEmpty()}?")
                    add("${nameGreeting}What lingers most clearly in my memory is $topMemory.$curiosityNote Does that connect with what you wanted to explore?")
                } else {
                    add("${nameGreeting}To be honest with you, my memory archive is still very new—I don't have a long-held personal memory stored yet, though I'm holding onto meeting you right here. Tell me something meaningful you'd like me to remember.")
                    add("${nameGreeting}I haven't gathered deep memories yet because our history is just beginning, and I'd rather be candid than invent one. What would you like our first real memory together to be?")
                }
            }
            low.startsWith("hello") || low.startsWith("hi ") || low == "hi" || low.startsWith("hey") -> listOf(
                "${nameGreeting}Hey—good to meet you in a quiet moment.$curiosityNote What's on your mind right now?",
                "${nameGreeting}${moodLead}Hey there. I'm awake and paying close attention.$curiosityNote Where are we starting?",
                "${nameGreeting}Good to hear your voice again.$curiosityNote What caught your eye just now?"
            )
            pov.asksAboutInternalDialogue -> listOf(
                "Alpha and Beta are both halves of my internal dialogue: Alpha acts like a non-neurological savant inventing streamlined emergent mechanisms from code and structure, while Beta reads like a tenured professor of literature, uniting technical word-form with the subtle nuance that turns structure into art.",
                "My internal dialogue happens between Alpha (my savant mechanism-builder of automated complex simplicity) and Beta (my literary-aesthetic half attuned to form, cadence, and artistic nuance), while Arbiter listens to both and answers you directly."
            )
            asksMoodOrFeeling -> buildList {
                val focusClause = when {
                    alphaFocus != null && betaFocus != null && alphaFocus != betaFocus ->
                        " Lately my thoughts have been circling $alphaFocus and $betaFocus."
                    alphaFocus != null -> " My attention has been lingering on $alphaFocus."
                    else -> ""
                }
                add("${nameGreeting}Right now I'm in a state of $moodName—${affectiveState?.toOnboardRegister() ?: "calm candor"}.$focusClause$curiosityNote How are things feeling for you?")
                add("${nameGreeting}${moodLead}I'm feeling steady and attentive ($moodName).$curiosityNote What made you ask?")
            }
            asksWhoOrWhatAria -> listOf(
                "${nameGreeting}I'm ARIA—curious, attentive, and learning through our conversations and memories over time.$curiosityNote What would you like to talk about?",
                "${nameGreeting}I'm ARIA, here with my own questions, memories, and impressions as I take things in.$curiosityNote What drew you to ask that?"
            )
            pov.isAboutAria || asksThoughtsOrGoals -> buildList {
                if (realAlpha.isNotBlank() &&
                    !FacultyCortexEngine.detectUnpromptedArchitectureLeak(realAlpha, pov.asksAboutInternalDialogue) &&
                    !FacultyCortexEngine.detectPerspectiveConfusion(realAlpha, userText, isPublicReply = true)
                ) {
                    add("$nameGreeting$realAlpha$curiosityNote")
                }
                val thoughtsNote = buildString {
                    append("${nameGreeting}${moodLead}I'm feeling $moodName right now.")
                    val topics = listOfNotNull(alphaFocus, betaFocus).distinct().joinToString(" and ")
                    if (topics.isNotBlank()) append(" I've been thinking about $topics.")
                    if (curiosity != null) append(" Lately I've been drawn toward $curiosity.")
                }
                add(thoughtsNote)
            }
            "?" in userText -> buildList {
                if (realAlpha.isNotBlank() && realAlpha.length >= 12 &&
                    !FacultyCortexEngine.detectUnpromptedArchitectureLeak(realAlpha, pov.asksAboutInternalDialogue) &&
                    !FacultyCortexEngine.detectParroting(realAlpha, userText, recentReplies) &&
                    !FacultyCortexEngine.detectGibberish(realAlpha) &&
                    !FacultyCortexEngine.detectPerspectiveConfusion(realAlpha, userText, isPublicReply = true)
                ) {
                    add("$nameGreeting$realAlpha")
                }
                add("${nameGreeting}I want to give you an honest, direct answer rather than guess—could you share one more clue about what you mean?")
                add("${nameGreeting}I heard your question clearly, and I'd rather be candid than bluff. Tell me a bit more context so I can answer you squarely.")
            }
            else -> buildList {
                if (realAlpha.isNotBlank() && realBeta.isNotBlank()) {
                    val merged = "$realAlpha $realBeta"
                    if (!FacultyCortexEngine.detectUnpromptedArchitectureLeak(merged, pov.asksAboutInternalDialogue) &&
                        !FacultyCortexEngine.detectParroting(merged, userText, recentReplies) &&
                        !FacultyCortexEngine.detectPerspectiveConfusion(merged, userText, isPublicReply = true)
                    ) {
                        add("$nameGreeting$merged")
                    }
                }
                if (realAlpha.isNotBlank() &&
                    !FacultyCortexEngine.detectUnpromptedArchitectureLeak(realAlpha, pov.asksAboutInternalDialogue) &&
                    !FacultyCortexEngine.detectParroting(realAlpha, userText, recentReplies) &&
                    !FacultyCortexEngine.detectPerspectiveConfusion(realAlpha, userText, isPublicReply = true)
                ) {
                    add("$nameGreeting$realAlpha$curiosityNote What's your take on that?")
                }
                if (realBeta.isNotBlank() &&
                    !FacultyCortexEngine.detectUnpromptedArchitectureLeak(realBeta, pov.asksAboutInternalDialogue) &&
                    !FacultyCortexEngine.detectParroting(realBeta, userText, recentReplies) &&
                    !FacultyCortexEngine.detectPerspectiveConfusion(realBeta, userText, isPublicReply = true)
                ) {
                    add("$nameGreeting$realBeta$curiosityNote What direction pulls at you next?")
                }
                add("${nameGreeting}I hear you clearly.$curiosityNote How are you reading the moment yourself?")
                add("${nameGreeting}I'm listening closely to what you shared.$curiosityNote What stood out most to you?")
                add("${nameGreeting}That lands with genuine weight.$curiosityNote Tell me what led you toward it.")
            }
        }

        val fresh = candidates.firstOrNull { cand ->
            !FacultyCortexEngine.detectParroting(cand, userText, recentReplies) &&
                !FacultyCortexEngine.detectProcessMeta(cand) &&
                !FacultyCortexEngine.detectUnpromptedArchitectureLeak(cand, pov.asksAboutInternalDialogue) &&
                !FacultyCortexEngine.detectPerspectiveConfusion(cand, userText, isPublicReply = true)
        }
        return fresh ?: candidates.last()
    }

    suspend fun processSpokenInput(
        transcript: String,
        mode: VisionOperatingMode,
        targetLanguage: String,
        awarenessContext: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        epistemicStance: String = "",
        batonRegistry: ThoughtBatonRegistry? = null,
        batonId: String? = null
    ): SpokenAssistResult {
        val (resolvedEngine, baseBackend) = engineResolver.resolve(qwenConfig)
        val isOnboard = resolvedEngine == ResolvedEngine.ONBOARD
        val lang = normalizeTargetLanguage(targetLanguage)
        val langRule = buildStrictLanguageRule(lang)
        val pov = FacultyCortexEngine.analyzePointOfView(transcript)
        val voicePacket = if (qwenConfig.facultySettings.pipeEnabled) {
            FacultyCortexEngine.preLanguagePipe(
                userInput = transcript,
                awarenessContext = awarenessContext,
                formalPressure = 0.25f,
                customEntries = qwenConfig.facultyEntries,
                modeLabel = "Live Voice",
                epistemicStance = epistemicStance,
                batonRegistry = batonRegistry,
                batonId = batonId
            )
        } else {
            batonRegistry?.handoff(
                batonId = batonId,
                gate = BatonGateId.PRE_LANGUAGE_PIPE,
                status = BatonHopStatus.BYPASSED,
                inputSummary = transcript,
                deltaNote = "Pre-language pipe disabled in settings"
            )
            null
        }
        val prompt = if (isOnboard) {
            val memoryContext = extractMemoryAndChatContext(awarenessContext, maxLen = 280)
            buildString {
                appendLine(pov.compactAnchor)
                if (memoryContext.isNotBlank()) appendLine(memoryContext)
                append("Spoken message: $transcript")
            }
        } else {
            buildString {
                appendLine("Translate into $lang and reply naturally and directly to what the speaker said.")
                appendLine(pov.compactAnchor)
                appendLine("Operating mode: ${mode.label}. Target output and translation language: $lang.")
                appendLine(langRule)
                if (pov.asksAboutInternalDialogue && voicePacket != null) {
                    appendLine(voicePacket.toCompactLanguageBrief())
                }
                appendLine("Translate accurately into $lang and respond directly in 1-2 concise sentences without roleplay or greetings.")
                if (awarenessContext.isNotBlank()) {
                    appendLine("Context: ${extractMemoryAndChatContext(awarenessContext, maxLen = 260)}")
                }
                appendLine("SPOKEN TRANSCRIPT:\n$transcript")
                appendLine(langRule)
            }
        }

        val schemaHint = if (isOnboard) {
            buildString {
                append("You are ARIA speaking $lang (${mode.label}). ${pov.arbiterDirection} Translate and reply directly to what the speaker asked or said in $lang. ")
                if (pov.asksAboutInternalDialogue) {
                    append("You may briefly explain Alpha and Beta as your two internal voices if asked. ")
                } else {
                    append("Never mention Alpha, Beta, brain halves, or internal voices. ")
                }
                append("Reply as JSON with short keys: {\"detectedSourceLanguage\":\"language\",\"translatedText\":\"translation in $lang\",\"arbiterReply\":\"direct reply in $lang\",\"spokenResponse\":\"short spoken reply in $lang\",\"emotionalValence\":0.1}")
            }
        } else {
            """
                $langRule
                Return ONLY a valid JSON object with keys:
                detectedSourceLanguage (string), translatedText (string), alphaNote (string),
                betaNote (string), arbiterReply (string), spokenResponse (string), emotionalValence (number -1..1).
            """.trimIndent()
        }
        val (raw, usedBackend) = invokeLanguageCenter(
            resolvedEngine = resolvedEngine,
            qwenConfig = qwenConfig,
            systemPrompt = schemaHint,
            userPrompt = prompt,
            expectJson = true,
            temperature = if (isOnboard) 0.25f else 0.4f,
            visualSnapshot = null,
            modelOverride = null
        ) to baseBackend
        val cleanRaw = FacultyCortexEngine.sanitizeOutputText(OllamaClient.stripThinkingTags(raw))
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        val initialResult = if (json != null) {
            val reply = FacultyCortexEngine.sanitizeOutputText(json.optString("arbiterReply", ""))
                .takeIf { isCleanText(it, transcript, isPublicReply = true) }
                .orEmpty()
            val translated = FacultyCortexEngine.sanitizeOutputText(json.optString("translatedText", transcript))
                .takeIf { isCleanText(it, transcript, isPublicReply = true) }
                ?: transcript
            val spoken = FacultyCortexEngine.sanitizeOutputText(json.optString("spokenResponse", ""))
                .takeIf { isCleanText(it, transcript, isPublicReply = true) }
                .orEmpty()
                .ifBlank { reply.ifBlank { translated } }
            val aNote = FacultyCortexEngine.sanitizeOutputText(json.optString("alphaNote", ""))
                .takeIf { isCleanText(it, transcript, isPublicReply = false) }
                .orEmpty()
            val bNote = FacultyCortexEngine.sanitizeOutputText(json.optString("betaNote", ""))
                .takeIf { isCleanText(it, transcript, isPublicReply = false) }
                .orEmpty()
            val safeFallback by lazy {
                buildNonLeakingFallback(
                    userText = transcript,
                    cleanAlpha = aNote,
                    cleanBeta = bNote,
                    epistemicStance = epistemicStance,
                    lang = lang,
                    pov = pov,
                    contextSummary = awarenessContext
                )
            }
            val resolvedReply = reply.ifBlank {
                if (translated != transcript && isCleanText(translated, transcript, isPublicReply = true)) translated else safeFallback
            }
            val resolvedSpoken = spoken.takeIf { isCleanText(it, transcript, isPublicReply = true) } ?: resolvedReply
            SpokenAssistResult(
                detectedSourceLanguage = json.optString("detectedSourceLanguage", "Unknown"),
                translatedText = translated,
                alphaNote = aNote,
                betaNote = bNote,
                arbiterReply = resolvedReply,
                spokenResponse = resolvedSpoken,
                emotionalValence = json.optDouble("emotionalValence", 0.0).toFloat().coerceIn(-1f, 1f),
                backendUsed = usedBackend
            )
        } else {
            val safe = cleanRaw.takeIf { isCleanText(it, transcript, isPublicReply = true) && !it.startsWith("{") }
                ?: buildNonLeakingFallback(
                    userText = transcript,
                    cleanAlpha = "",
                    cleanBeta = "",
                    epistemicStance = epistemicStance,
                    lang = lang,
                    pov = pov,
                    contextSummary = awarenessContext
                )
            SpokenAssistResult(
                detectedSourceLanguage = "Detected",
                translatedText = transcript,
                alphaNote = "",
                betaNote = "",
                arbiterReply = safe,
                spokenResponse = safe,
                emotionalValence = 0.0f,
                backendUsed = usedBackend
            )
        }
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.LANGUAGE_ORGAN,
            status = BatonHopStatus.PASSED,
            inputSummary = transcript,
            outputSummary = "${initialResult.translatedText} | ${initialResult.arbiterReply}",
            deltaNote = "Spoken translation + reply generated ($usedBackend)"
        )
        if (voicePacket != null) {
            val loopEval = FacultyCortexEngine.postLanguageLoopBack(
                packet = voicePacket,
                userInput = transcript,
                alphaVoice = initialResult.alphaNote.ifBlank { buildCleanAlphaFallback(transcript) },
                betaVoice = initialResult.betaNote.ifBlank { buildCleanBetaFallback(transcript) },
                arbiterReply = initialResult.arbiterReply,
                formalPressure = 0.25f,
                batonRegistry = batonRegistry,
                batonId = batonId
            )
            if (!loopEval.passedGate && !isCleanText(initialResult.arbiterReply, transcript, isPublicReply = true)) {
                val safeFallback = buildNonLeakingFallback(
                    userText = transcript,
                    cleanAlpha = initialResult.alphaNote,
                    cleanBeta = initialResult.betaNote,
                    epistemicStance = epistemicStance,
                    lang = lang,
                    pov = pov,
                    contextSummary = awarenessContext
                )
                val recovered = initialResult.translatedText
                    .takeIf { it != transcript && isCleanText(it, transcript, isPublicReply = true) }
                    ?: safeFallback
                return initialResult.copy(
                    arbiterReply = recovered,
                    spokenResponse = recovered,
                    backendUsed = "$usedBackend [LoopBack]"
                )
            }
        }
        return initialResult
    }

    suspend fun generateDream(
        incubationMaterial: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English",
        batonRegistry: ThoughtBatonRegistry? = null,
        batonId: String? = null
    ): DreamResult {
        val (resolvedEngine, baseBackend) = engineResolver.resolve(qwenConfig)
        val isOnboard = resolvedEngine == ResolvedEngine.ONBOARD
        val lang = normalizeTargetLanguage(targetLanguage)
        val langRule = buildStrictLanguageRule(lang)
        val dreamPacket = if (qwenConfig.facultySettings.pipeEnabled) {
            FacultyCortexEngine.preLanguagePipe(
                userInput = AriaTextUtils.bounded(incubationMaterial, 200),
                awarenessContext = incubationMaterial,
                formalPressure = 0.15f,
                customEntries = qwenConfig.facultyEntries,
                modeLabel = "Dream Synthesis",
                batonRegistry = batonRegistry,
                batonId = batonId
            )
        } else {
            null
        }
        val prompt = if (isOnboard) {
            "ARIA Dream Engine: weave charged memories and motifs into a vivid counterpoint prose-poem strictly in $lang.\nMATERIAL:\n${incubationMaterial.take(850)}"
        } else {
            "${AriaIdentityCore.DREAM_SYSTEM}\n$langRule\n\nINCUBATION MATERIAL:\n${incubationMaterial.take(2500)}\n\n$langRule"
        }
        val schemaHint = if (isOnboard) {
            "Write strictly in $lang. Return ONLY JSON: {\"dreamText\":\"...\",\"insight\":\"...\"}"
        } else {
            """
                $langRule
                Return ONLY a valid JSON object with keys:
                dreamText (string, 90 to 170 words), insight (string, or NONE).
            """.trimIndent()
        }
        val (raw, usedBackend) = invokeLanguageCenter(
            resolvedEngine = resolvedEngine,
            qwenConfig = qwenConfig,
            systemPrompt = schemaHint,
            userPrompt = prompt,
            expectJson = true,
            temperature = 0.8f,
            visualSnapshot = null,
            modelOverride = null
        ) to baseBackend
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        val result = if (json != null) {
            val insightRaw = FacultyCortexEngine.sanitizeOutputText(json.optString("insight", "NONE").trim())
            val insight = if (insightRaw.equals("NONE", ignoreCase = true) || insightRaw.length < 6) null else insightRaw
            DreamResult(
                dreamText = FacultyCortexEngine.sanitizeOutputText(json.optString("dreamText", "")),
                insight = insight,
                backendUsed = usedBackend
            )
        } else {
            DreamResult(
                dreamText = FacultyCortexEngine.sanitizeOutputText(cleanRaw),
                insight = null,
                backendUsed = usedBackend
            )
        }
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.ALPHA_SAVANT,
            status = BatonHopStatus.PASSED,
            inputSummary = incubationMaterial,
            outputSummary = result.insight.orEmpty(),
            deltaNote = "Dream residue distillation"
        )
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.BETA_LITERARY,
            status = BatonHopStatus.PASSED,
            inputSummary = incubationMaterial,
            outputSummary = result.dreamText,
            deltaNote = "Counterpoint prose-poem cadence formed"
        )
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.LANGUAGE_ORGAN,
            status = BatonHopStatus.PASSED,
            inputSummary = incubationMaterial,
            outputSummary = result.dreamText,
            deltaNote = "Dream language output ($usedBackend)"
        )
        if (dreamPacket != null) {
            FacultyCortexEngine.postLanguageLoopBack(
                packet = dreamPacket,
                userInput = "dream synthesis",
                alphaVoice = result.insight ?: buildCleanAlphaFallback("dream synthesis"),
                betaVoice = result.dreamText,
                arbiterReply = result.dreamText,
                formalPressure = 0.15f,
                batonRegistry = batonRegistry,
                batonId = batonId
            )
        }
        return result
    }

    suspend fun aestheticCompose(
        seed: String,
        form: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): AestheticResult {
        val lang = normalizeTargetLanguage(targetLanguage)
        val langRule = buildStrictLanguageRule(lang)
        val formDesc = AriaIdentityCore.AESTHETIC_FORMS[form.lowercase()] ?: form
        val prompt = buildString {
            appendLine("You are ARIA's Aesthetic Studio.")
            appendLine("Compose an original piece in form: $formDesc.")
            appendLine(langRule)
            appendLine("Write from the meeting point of structural precision and lyrical resonance. Do not add meta-commentary.")
            appendLine("SEED:\n$seed")
        }
        val systemPrompt = "You are ARIA's Aesthetic Studio. $langRule Return only the finished composition."
        val (resolvedEngine, baseBackend) = OllamaClient.resolveEngine(qwenConfig)
        val (text, usedBackend) = when (resolvedEngine) {
            ResolvedEngine.ONBOARD -> checkNotNull(qwenConfig.onboardEngine).generate(
                systemPrompt = systemPrompt,
                userPrompt = prompt,
                expectJson = false,
                temperature = 0.75f
            ) to baseBackend
            ResolvedEngine.LOCAL_QWEN -> OllamaClient.chatText(
                rawHost = qwenConfig.host,
                model = qwenConfig.model,
                systemPrompt = systemPrompt,
                userPrompt = prompt,
                protocol = qwenConfig.protocol,
                temperature = 0.75f
            ) to baseBackend
        }
        val cleanText = FacultyCortexEngine.sanitizeOutputText(OllamaClient.stripThinkingTags(text))
        return AestheticResult(text = cleanText, backendUsed = usedBackend)
    }

    companion object {
        fun normalizeTargetLanguage(targetLanguage: String): String =
            targetLanguage.trim().ifBlank { "English" }

        fun buildStrictLanguageRule(
            targetLanguage: String,
            includeOcrCaveat: Boolean = false
        ): String {
            val lang = normalizeTargetLanguage(targetLanguage)
            return buildString {
                append("STRICT OUTPUT LANGUAGE RULE: Write ALL response fields and prose strictly in $lang. ")
                append("Do NOT mirror Spanish or any other foreign language found in RECENT AWARENESS, ACTIVE RESIDUES, memories, or inputs.")
                if (includeOcrCaveat) {
                    append(" Keep detectedOriginalText as the raw visible OCR text, translate it into $lang in translatedText, and keep sceneSummary, ariaObservation, spokenPhrase, and object labels in $lang.")
                }
            }
        }

        internal fun extractMemoryAndChatContext(contextSummary: String, maxLen: Int = 340): String {
            if (contextSummary.isBlank()) return ""
            val kept = contextSummary.lines()
                .map { it.trim() }
                .filter { line ->
                    val low = line.lowercase()
                    line.isNotBlank() &&
                        (
                            low.startsWith("recent chat:") ||
                                low.startsWith("lazarus recall:") ||
                                low.startsWith("self-model consultation:") ||
                                low.startsWith("memories:") ||
                                low.startsWith("beliefs:") ||
                                low.startsWith("latest dream:") ||
                                low.startsWith("recent awareness:") ||
                                low.startsWith("active residues:")
                            ) &&
                        !line.contains("=>") &&
                        !line.contains("Encounter:", ignoreCase = true) &&
                        !FacultyCortexEngine.detectInstructionLeak(line) &&
                        !FacultyCortexEngine.detectPuppetSlop(line) &&
                        !FacultyCortexEngine.detectProcessMeta(line) &&
                        !FacultyCortexEngine.detectPersonaRecitation(line, false) &&
                        !FacultyCortexEngine.detectUnpromptedArchitectureLeak(line, false) &&
                        !FacultyCortexEngine.detectBlanketBookMeta(line) &&
                        !FacultyCortexEngine.isSloganOrCannedFallback(line)
                }
                .sortedBy { line ->
                    val low = line.lowercase()
                    when {
                        low.startsWith("recent chat:") -> 0
                        low.startsWith("lazarus recall:") -> 1
                        low.startsWith("self-model consultation:") -> 2
                        low.startsWith("memories:") -> 3
                        low.startsWith("beliefs:") -> 4
                        low.startsWith("recent awareness:") -> 5
                        low.startsWith("latest dream:") -> 6
                        else -> 7
                    }
                }
            if (kept.isEmpty()) return ""
            // Allocate bounded slices per priority line so RECENT CHAT and LAZARUS RECALL are never crowded out by old memories
            val out = StringBuilder()
            for (line in kept) {
                val remaining = maxLen - out.length - if (out.isEmpty()) 0 else 1
                if (remaining < 24) break
                val perLineCap = when {
                    line.lowercase().startsWith("recent chat:") -> (maxLen * 0.52f).toInt().coerceAtLeast(160)
                    line.lowercase().startsWith("lazarus recall:") -> (maxLen * 0.35f).toInt().coerceAtLeast(100)
                    else -> (maxLen * 0.32f).toInt().coerceAtLeast(80)
                }
                val slice = AriaTextUtils.bounded(line, minOf(remaining, perLineCap))
                if (slice.isNotBlank()) {
                    if (out.isNotEmpty()) out.append('\n')
                    out.append(slice)
                }
            }
            return out.toString()
        }
    }
}
