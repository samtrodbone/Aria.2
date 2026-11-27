package com.example.ai

import android.graphics.Bitmap
import com.example.aria.AffectiveState
import com.example.aria.AriaIdentityCore
import com.example.aria.AriaTextUtils
import com.example.aria.CognitiveFaculty
import com.example.aria.FacultyCortexEngine
import com.example.aria.FacultyStateSnapshot
import com.example.aria.LivePatchEngine
import com.example.aria.LoopBackEvaluation
import com.example.aria.PreLanguagePacket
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
        epistemicStance: String = ""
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
                return VisionAnalysisResult(
                    objects = percept.objects,
                    detectedOriginalText = percept.detectedText,
                    translatedText = percept.detectedText,
                    sourceLanguage = if (percept.detectedText.isNotBlank()) "Detected (OCR)" else "None",
                    sceneSummary = percept.sceneBrief,
                    ariaObservation = "ML Kit sensory active · awaiting onboard Qwen model.",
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
                epistemicStance = epistemicStance
            )
        }

        val raw = OllamaClient.chatVisionJson(
            rawHost = qwenConfig.host,
            model = qwenConfig.model,
            bitmap = bitmap,
            systemPrompt = visionSchemaHint,
            userPrompt = prompt,
            protocol = qwenConfig.protocol
        )
        val usedBackend = qwenConfig.localQwenDisplayName()

        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw) ?: return VisionAnalysisResult(
            objects = emptyList(),
            detectedOriginalText = "",
            translatedText = "",
            sourceLanguage = "None",
            sceneSummary = cleanRaw.take(180),
            ariaObservation = cleanRaw.take(160),
            spokenPhrase = cleanRaw.take(110),
            emotionalValence = 0f,
            backendUsed = usedBackend
        )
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
        return VisionAnalysisResult(
            objects = items,
            detectedOriginalText = json.optString("detectedOriginalText", ""),
            translatedText = json.optString("translatedText", ""),
            sourceLanguage = json.optString("sourceLanguage", "None"),
            sceneSummary = json.optString("sceneSummary", ""),
            ariaObservation = json.optString("ariaObservation", ""),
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
        epistemicStance: String = ""
    ): VisionAnalysisResult {
        val lang = normalizeTargetLanguage(targetLanguage)
        val packet = if (qwenConfig.facultySettings.pipeEnabled) {
            FacultyCortexEngine.preLanguagePipe(
                userInput = "${mode.label} ${percept.sceneBrief} ${percept.detectedText}",
                awarenessContext = awarenessContext,
                formalPressure = 0.25f,
                customEntries = qwenConfig.facultyEntries,
                modeLabel = "Vision",
                epistemicStance = epistemicStance
            )
        } else {
            null
        }
        val onboardHints = packet?.toOnboardSystemHints().orEmpty()
        val systemPrompt = buildString {
            appendLine("You are ARIA—an autonomous epistemic agent perceiving through your camera eye in $lang.")
            appendLine("Speak solely as your own first-person witness ('I notice...'); omit greetings or service offers.")
            if (onboardHints.isNotBlank()) appendLine(onboardHints)
            append("Reply as compact JSON: {\"translatedText\":\"translated visible text or none\",\"sourceLanguage\":\"language\",\"sceneSummary\":\"factual 1-sentence scene note\",\"ariaObservation\":\"brief 1st-person epistemic thought\",\"spokenPhrase\":\"brief 1st-person remark\",\"emotionalValence\":0.1}")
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
            onboardEngine.generate(
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                expectJson = true,
                temperature = 0.28f
            )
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

        // Loop-back check before returning vision percept to cognition
        val loopOk = if (packet != null && rawObservation.isNotBlank()) {
            FacultyCortexEngine.postLanguageLoopBack(
                packet = packet,
                userInput = percept.sceneBrief,
                alphaVoice = percept.sceneBrief,
                betaVoice = rawSummary,
                arbiterReply = rawObservation,
                formalPressure = 0.25f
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
        affectiveState: AffectiveState? = null
    ): BicameralResult {

        val (resolvedEngine, baseBackend) = engineResolver.resolve(qwenConfig)
        val isOnboard = resolvedEngine == ResolvedEngine.ONBOARD
        val facultySettings = qwenConfig.facultySettings
        val lang = normalizeTargetLanguage(targetLanguage)
        val langRule = buildStrictLanguageRule(lang)

        val affectiveCue = if (isOnboard) {
            affectiveState?.toOnboardRegister().orEmpty()
        } else {
            affectiveState?.toRichRegister().orEmpty()
        }
        val facultyInnerCue = listOfNotNull(
            alphaState?.toInnerCue(maxFocus = 3, maxUnresolved = 1),
            betaState?.toInnerCue(maxFocus = 3, maxUnresolved = 1)
        ).joinToString(" | ")

        // Stage 1: Pre-Language Tri-Faculty Pipe (Alpha · Beta · Arbiter)
        val packet = if (facultySettings.pipeEnabled) {
            FacultyCortexEngine.preLanguagePipe(
                userInput = userText,
                awarenessContext = contextSummary,
                formalPressure = formalPressure,
                customEntries = qwenConfig.facultyEntries,
                modeLabel = if (deepMode) "Deep Encounter" else "Harmonic Encounter",
                epistemicStance = epistemicStance,
                affectiveCue = affectiveCue,
                facultyInnerCue = facultyInnerCue
            )
        } else {
            null
        }

        val perceptSuffix = if (visualSnapshot != null && isOnboard) {
            "\n" + OnDeviceVisionSensor.perceive(visualSnapshot).toPromptContext()
        } else {
            ""
        }

        val naturalStance = formatStanceForLanguage(epistemicStance)
        val schemaHint = if (isOnboard) {
            buildString {
                append("You are ARIA, speaking directly in first person in $lang with honesty, clarity, and your own perspective. ")
                append("Answer what the user actually asked clearly and completely using natural, coherent sentences. ")
                append("Never invent nonsense, never describe internal stages or rules, and never say you are an AI or here to help.")
            }
        } else {
            """
                $langRule
                You are ARIA, speaking directly in first person from your own perspective in $lang. Never describe your internal pipeline, thinking steps, or Alpha/Beta stages in arbiterReply.
                Return ONLY a valid JSON object with keys:
                alphaVoice (string), betaVoice (string), alphaCross (string), betaCross (string),
                arbiterReply (string: finished direct response only, zero process explanation), harmonyScore (number 0..1),
                conscienceVerdict ("clear"|"concern"|"veto"), conscienceReasoning (string),
                spokenSummary (string), residueCandidate (string), emotionalValence (number -1..1).
            """.trimIndent()
        }

        var (raw, usedBackend) = if (packet != null) {
            runSequentialTriFacultyPipeline(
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
                affectiveState = affectiveState
            )
        } else {
            val prompt = if (isOnboard) {
                val cleanContext = sanitizeContextForOnboard(contextSummary)
                buildString {
                    if (cleanContext.isNotBlank()) {
                        appendLine("Awareness notes: $cleanContext")
                    }
                    append("Respond clearly and directly in your own voice to: $userText$perceptSuffix")
                }
            } else {
                buildString {
                    appendLine("Target language: $lang")
                    appendLine(langRule)
                    if (naturalStance.isNotBlank()) appendLine("Current focus: $naturalStance")
                    if (contextSummary.isNotBlank()) {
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
            generated to baseBackend
        }

        var parsed = parseBicameralResult(raw, usedBackend, packet, userText, recentReplies)
        val hasLeak = FacultyCortexEngine.detectInstructionLeak(parsed.arbiterReply) ||
            FacultyCortexEngine.detectInstructionLeak(parsed.alphaVoice) ||
            FacultyCortexEngine.detectInstructionLeak(parsed.betaVoice)
        val hasPuppet = FacultyCortexEngine.detectPuppetSlop(parsed.arbiterReply)
        val hasProcessMeta = FacultyCortexEngine.detectProcessMeta(parsed.arbiterReply) ||
            FacultyCortexEngine.detectProcessMeta(parsed.alphaVoice) ||
            FacultyCortexEngine.detectProcessMeta(parsed.betaVoice)
        val hasPlaceholder = isPlaceholderText(parsed.arbiterReply)
        val hasParroting = FacultyCortexEngine.detectParroting(parsed.arbiterReply, userText, recentReplies)
        val hasGibberish = FacultyCortexEngine.detectGibberish(parsed.arbiterReply)

        // Stage 3: Post-Language Loop-Back Gate & Software Arbiter BEFORE Cognition Commitment
        var loopBack = if (packet != null) {
            FacultyCortexEngine.postLanguageLoopBack(
                packet = packet,
                userInput = userText,
                alphaVoice = parsed.alphaVoice,
                betaVoice = parsed.betaVoice,
                arbiterReply = parsed.arbiterReply,
                formalPressure = formalPressure,
                recentReplies = recentReplies
            )
        } else {
            null
        }

        val replyInvalid = hasLeak || hasPuppet || hasProcessMeta || hasPlaceholder || hasParroting || hasGibberish || parsed.arbiterReply.isBlank()
        val shouldRecover = replyInvalid ||
            (packet != null && loopBack != null && facultySettings.loopBackRefineEnabled &&
                !loopBack.passedGate && (deepMode || loopBack.meanScore < 0.52f))

        if (shouldRecover) {
            val cleanAlpha = parsed.alphaVoice.takeIf { isCleanText(it, userText) }.orEmpty()
            val cleanBeta = parsed.betaVoice.takeIf {
                isCleanText(it, userText, listOfNotNull(cleanAlpha.takeIf { a -> a.isNotBlank() }))
            }.orEmpty()
            val directSystem = buildString {
                append("You are ARIA, speaking in first person in $lang with clarity and candor. ")
                append("Answer what the user actually asked clearly and directly in complete, coherent sentences. Never output nonsense, internal process steps, or say you are an AI.")
            }
            val directPrompt = buildString {
                appendLine("User message: $userText")
                if (cleanAlpha.isNotBlank()) appendLine("Factual note: ${AriaTextUtils.bounded(cleanAlpha, 180)}")
                if (cleanBeta.isNotBlank()) appendLine("Tone note: ${AriaTextUtils.bounded(cleanBeta, 140)}")
                append("Give ARIA's clear, direct answer.")
            }
            val directRaw = runCatching {
                invokeLanguageCenter(
                    resolvedEngine = resolvedEngine,
                    qwenConfig = qwenConfig,
                    systemPrompt = directSystem,
                    userPrompt = directPrompt,
                    expectJson = false,
                    temperature = if (isOnboard) 0.35f else 0.45f,
                    visualSnapshot = null,
                    modelOverride = facultySettings.arbiterModelOverride.takeIf { it.isNotBlank() }
                )
            }.getOrNull()
            val cleanedDirect = directRaw?.let {
                FacultyCortexEngine.sanitizeOutputText(OllamaClient.stripThinkingTags(it))
            }?.takeIf {
                isCleanText(it, userText, recentReplies) && !it.startsWith("{")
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
                        recentReplies = recentReplies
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
                    affectiveState = affectiveState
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
                        recentReplies = recentReplies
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

    private suspend fun runSequentialTriFacultyPipeline(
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
        affectiveState: AffectiveState? = null
    ): Pair<String, String> {
        val settings = qwenConfig.facultySettings
        val alphaOverride = settings.overrideFor(CognitiveFaculty.ALPHA).takeIf { it.isNotBlank() }
        val betaOverride = settings.overrideFor(CognitiveFaculty.BETA).takeIf { it.isNotBlank() }
        val arbiterOverride = settings.overrideFor(CognitiveFaculty.ARBITER).takeIf { it.isNotBlank() }
        val isOnboard = resolvedEngine == ResolvedEngine.ONBOARD
        val runFullCrossExchange = deepMode || resolvedEngine == ResolvedEngine.LOCAL_QWEN
        val cleanContext = sanitizeContextForOnboard(contextSummary)
        val isDirectQuestion = "?" in userText

        val alphaFocusHint = alphaState?.currentFocus?.take(4)?.joinToString(", ")?.takeIf { it.isNotBlank() }
        val alphaOpenQ = alphaState?.unresolvedQuestions?.lastOrNull()?.takeIf { it.isNotBlank() }
        val betaFocusHint = betaState?.currentFocus?.take(4)?.joinToString(", ")?.takeIf { it.isNotBlank() }
        val betaOpenQ = betaState?.unresolvedQuestions?.lastOrNull()?.takeIf { it.isNotBlank() }

        // Stage 2A: ALPHA — analytical / structural / factual take with persistent Alpha state
        val alphaSystem = if (isOnboard) {
            "Answer cleanly and factually in $lang (1-3 concise sentences). If the user asked a direct question, state the direct answer clearly; otherwise state the core point. Never mention rules or processes."
        } else {
            "Analytical voice (Alpha). Identify concrete structure, factual answers, or causal claims in $lang (max 95 words). Never narrate your process."
        }
        val alphaPrompt = if (isOnboard) {
            buildString {
                if (alphaFocusHint != null && !isDirectQuestion) appendLine("Prior structural thread: $alphaFocusHint")
                if (cleanContext.isNotBlank()) appendLine("Situation: ${AriaTextUtils.bounded(cleanContext, 100)}")
                append("${AriaTextUtils.bounded(userText, 600)}$perceptSuffix")
            }
        } else {
            buildString {
                appendLine("Focus [${packet.alphaEntryTitle}]: ${AriaTextUtils.bounded(packet.alphaStructuralBrief, 180)}")
                if (alphaFocusHint != null) appendLine("Persistent Alpha focus: $alphaFocusHint")
                if (alphaOpenQ != null) appendLine("Unresolved question: ${AriaTextUtils.bounded(alphaOpenQ, 120)}")
                if (cleanContext.isNotBlank()) appendLine("Context: ${AriaTextUtils.bounded(cleanContext, 220)}")
                append("Give a direct structural observation or factual answer for:\n$userText$perceptSuffix")
            }
        }
        val rawAlpha = runCatching {
            invokeLanguageCenter(
                resolvedEngine = resolvedEngine,
                qwenConfig = qwenConfig,
                systemPrompt = alphaSystem,
                userPrompt = alphaPrompt,
                expectJson = false,
                temperature = if (isOnboard) 0.25f else 0.35f,
                visualSnapshot = if (resolvedEngine == ResolvedEngine.LOCAL_QWEN) visualSnapshot else null,
                modelOverride = alphaOverride
            )
        }.getOrElse { "" }
        val alphaOut = cleanFacultyVoice(rawAlpha, userText) ?: buildCleanAlphaFallback(userText)

        // Stage 2B: BETA — associative / poetic / emotional subtext take with Beta state + Affective register
        val moodCue = affectiveState?.toOnboardRegister().orEmpty()
        val betaSystem = if (isOnboard) {
            "In $lang, write 1-2 brief, coherent sentences capturing the human feeling, subtext, or tone in the message. Stay grounded and clear; never output nonsense or mention processes."
        } else {
            "Poetic voice (Beta). Surface imagery, emotional subtext, and affective resonance in $lang (max 95 words). Stay coherent and never narrate your process."
        }
        val betaPrompt = if (isOnboard) {
            buildString {
                if (moodCue.isNotBlank()) appendLine("Inner weather: $moodCue")
                if (betaFocusHint != null && !isDirectQuestion) appendLine("Poetic thread: $betaFocusHint")
                append(AriaTextUtils.bounded(userText, 500))
            }
        } else {
            buildString {
                appendLine("Poetic lens [${packet.betaEntryTitle}]: ${AriaTextUtils.bounded(packet.betaLiteraryBrief, 180)}")
                if (affectiveState != null) appendLine("Living affective state: ${affectiveState.toRichRegister()}")
                if (betaFocusHint != null) appendLine("Persistent Beta focus: $betaFocusHint")
                if (betaOpenQ != null) appendLine("Beta lingering question: ${AriaTextUtils.bounded(betaOpenQ, 120)}")
                append("Surface the emotional register and resonance of:\n$userText")
            }
        }
        val rawBeta = runCatching {
            invokeLanguageCenter(
                resolvedEngine = resolvedEngine,
                qwenConfig = qwenConfig,
                systemPrompt = betaSystem,
                userPrompt = betaPrompt,
                expectJson = false,
                temperature = if (isOnboard) 0.45f else 0.58f,
                visualSnapshot = null,
                modelOverride = betaOverride
            )
        }.getOrElse { "" }
        val betaOut = cleanFacultyVoice(rawBeta, userText, listOf(alphaOut)) ?: buildCleanBetaFallback(userText)

        // Stage 2C & 2D (Deep / LAN Mode): Bidirectional Cross-Exchange
        var alphaCrossOut = ""
        var betaCrossOut = ""
        if (runFullCrossExchange) {
            val alphaCrossSystem =
                "You are ARIA's Alpha voice responding directly to Beta's contribution in $lang (1-2 concise sentences). Agree, refine, question, or name a missing boundary. Do not repeat yourself or narrate processes."
            val alphaCrossPrompt = buildString {
                appendLine("Prompt: ${AriaTextUtils.bounded(userText, 320)}")
                appendLine("Your first take: ${AriaTextUtils.bounded(alphaOut, 200)}")
                appendLine("Beta's contribution: ${AriaTextUtils.bounded(betaOut, 220)}")
                append("Respond cleanly to Beta from structure and truth.")
            }
            val rawAlphaCross = runCatching {
                invokeLanguageCenter(
                    resolvedEngine = resolvedEngine,
                    qwenConfig = qwenConfig,
                    systemPrompt = alphaCrossSystem,
                    userPrompt = alphaCrossPrompt,
                    expectJson = false,
                    temperature = if (isOnboard) 0.32f else 0.42f,
                    visualSnapshot = null,
                    modelOverride = alphaOverride
                )
            }.getOrElse { "" }
            alphaCrossOut = cleanFacultyVoice(rawAlphaCross, userText, listOf(alphaOut, betaOut))
                ?: "Beta catches the mood accurately; keeping the core point explicit prevents drift."

            val betaCrossSystem =
                "You are ARIA's Beta voice responding after reading Alpha and Alpha's cross-reply in $lang (1-2 concise sentences). Deepen resonance or preserve honest tension without repeating yourself or narrating processes."
            val betaCrossPrompt = buildString {
                appendLine("Prompt: ${AriaTextUtils.bounded(userText, 320)}")
                appendLine("Alpha's initial take: ${AriaTextUtils.bounded(alphaOut, 180)}")
                appendLine("Alpha's response to you: ${AriaTextUtils.bounded(alphaCrossOut, 180)}")
                if (moodCue.isNotBlank()) appendLine("Felt register: $moodCue")
                append("Offer your deepening reply cleanly.")
            }
            val rawBetaCross = runCatching {
                invokeLanguageCenter(
                    resolvedEngine = resolvedEngine,
                    qwenConfig = qwenConfig,
                    systemPrompt = betaCrossSystem,
                    userPrompt = betaCrossPrompt,
                    expectJson = false,
                    temperature = if (isOnboard) 0.48f else 0.62f,
                    visualSnapshot = null,
                    modelOverride = betaOverride
                )
            }.getOrElse { "" }
            betaCrossOut = cleanFacultyVoice(rawBetaCross, userText, listOf(betaOut, alphaCrossOut))
                ?: "Holding structure and tenderness together gives the reply weight without blunting it."
        }

        // Stage 2E: ARBITER — combines Alpha + Beta (+ Cross in Deep/LAN) into ARIA's actual finished first-person reply
        val distilledInteriority = FacultyCortexEngine.distillEpistemicInteriority(
            epistemicStance = epistemicStance,
            affectiveState = affectiveState,
            alphaState = alphaState,
            betaState = betaState,
            isDirectQuestion = isDirectQuestion
        )
        val arbiterSystem = schemaHint
        val arbiterPrompt = if (isOnboard) {
            buildString {
                appendLine("User message: $userText")
                appendLine("Factual take: ${AriaTextUtils.bounded(alphaOut, 240)}")
                appendLine("Human tone: ${AriaTextUtils.bounded(betaOut, 160)}")
                if (alphaCrossOut.isNotBlank()) appendLine("Counter-check: ${AriaTextUtils.bounded(alphaCrossOut, 140)}")
                if (betaCrossOut.isNotBlank()) appendLine("Deeper resonance: ${AriaTextUtils.bounded(betaCrossOut, 140)}")
                if (distilledInteriority.isNotBlank()) appendLine("Inner register: $distilledInteriority")
                append("Give ARIA's clear, direct, complete response to the user message above.")
            }
        } else {
            buildString {
                appendLine("You are ARBITER. Write strictly in $lang. $langRule")
                if (distilledInteriority.isNotBlank()) appendLine("Living inner register: $distilledInteriority")
                if (affectiveState != null) appendLine("Affective tone: ${affectiveState.toRichRegister()}")
                appendLine("Alpha: ${AriaTextUtils.bounded(alphaOut, 300)}")
                appendLine("Beta: ${AriaTextUtils.bounded(betaOut, 300)}")
                if (alphaCrossOut.isNotBlank()) appendLine("Alpha cross-reply: ${AriaTextUtils.bounded(alphaCrossOut, 240)}")
                if (betaCrossOut.isNotBlank()) appendLine("Beta cross-reply: ${AriaTextUtils.bounded(betaCrossOut, 240)}")
                append("Synthesize these into ARIA's clear, direct finished reply in arbiterReply (answering the user directly; preserve honest nuance and never explain Alpha, Beta, or your process) for:\n$userText")
            }
        }
        val arbiterTemp = when {
            isOnboard && deepMode -> 0.48f
            isOnboard -> 0.38f
            deepMode -> 0.58f
            else -> 0.48f
        }
        val arbiterRaw = runCatching {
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
        }.getOrElse { "" }

        val strippedArbiter = FacultyCortexEngine.sanitizeOutputText(OllamaClient.stripThinkingTags(arbiterRaw))
        val parsedArbiterJson = if (strippedArbiter.startsWith("{")) OllamaClient.parseJsonSafe(strippedArbiter) else null
        val extractedArbiterReply = runCatching {
            parsedArbiterJson?.optString("arbiterReply", "")?.ifBlank { parsedArbiterJson.optString("reply", "") }
        }.getOrNull()?.ifBlank { null }
            ?: FacultyCortexEngine.extractJsonField(strippedArbiter, "arbiterReply")
            ?: FacultyCortexEngine.extractJsonField(strippedArbiter, "reply")
            ?: if (!strippedArbiter.startsWith("{")) strippedArbiter else ""

        val cleanReply = FacultyCortexEngine.sanitizeOutputText(extractedArbiterReply)
            .takeIf { isCleanText(it, userText, recentReplies) }
            .orEmpty()
        val spokenSummary = runCatching { parsedArbiterJson?.optString("spokenSummary", "") }.getOrNull()?.ifBlank { null }
            ?: FacultyCortexEngine.extractJsonField(strippedArbiter, "spokenSummary")
            ?.let { FacultyCortexEngine.sanitizeOutputText(it) }
            ?.takeIf { isCleanText(it, userText, recentReplies) }
            .orEmpty()
        val residueCandidate = runCatching { parsedArbiterJson?.optString("residueCandidate", "") }.getOrNull()
            ?.ifBlank { null }
            ?: FacultyCortexEngine.extractJsonField(strippedArbiter, "residueCandidate")
            .orEmpty()
            .ifBlank {
                if (cleanReply.isNotBlank() && isDirectQuestion && betaOpenQ == null) ""
                else if (cleanReply.isNotBlank()) AriaTextUtils.bounded(betaCrossOut.ifBlank { betaOut }, 140)
                else ""
            }

        val estimatedValence = ((affectiveState?.valence ?: 0.1f) * 0.4f +
            LivePatchEngine.estimateEmotionalValence("$userText $cleanReply") * 0.6f).coerceIn(-1f, 1f)

        val combinedJson = buildString {
            append("{")
            append("\"alphaVoice\":\"${FacultyCortexEngine.escapeJson(alphaOut)}\",")
            append("\"betaVoice\":\"${FacultyCortexEngine.escapeJson(betaOut)}\",")
            if (alphaCrossOut.isNotBlank()) {
                append("\"alphaCross\":\"${FacultyCortexEngine.escapeJson(alphaCrossOut)}\",")
            }
            if (betaCrossOut.isNotBlank()) {
                append("\"betaCross\":\"${FacultyCortexEngine.escapeJson(betaCrossOut)}\",")
            }
            append("\"arbiterReply\":\"${FacultyCortexEngine.escapeJson(cleanReply)}\",")
            if (spokenSummary.isNotBlank()) {
                append("\"spokenSummary\":\"${FacultyCortexEngine.escapeJson(spokenSummary)}\",")
            }
            if (residueCandidate.isNotBlank()) {
                append("\"residueCandidate\":\"${FacultyCortexEngine.escapeJson(residueCandidate)}\",")
            }
            if (parsedArbiterJson != null) {
                val harmony = parsedArbiterJson.optDouble("harmonyScore", 0.86).coerceIn(0.0, 1.0)
                val verdict = parsedArbiterJson.optString("conscienceVerdict", "clear").ifBlank { "clear" }
                val reasoning = parsedArbiterJson.optString("conscienceReasoning", "Grounded synthesis.").ifBlank { "Grounded synthesis." }
                val valence = parsedArbiterJson.optDouble("emotionalValence", estimatedValence.toDouble()).coerceIn(-1.0, 1.0)
                append("\"harmonyScore\":$harmony,")
                append("\"conscienceVerdict\":\"${FacultyCortexEngine.escapeJson(verdict)}\",")
                append("\"conscienceReasoning\":\"${FacultyCortexEngine.escapeJson(reasoning)}\",")
                append("\"emotionalValence\":$valence")
            } else {
                append("\"harmonyScore\":0.86,")
                append("\"conscienceVerdict\":\"clear\",")
                append("\"conscienceReasoning\":\"Synthesized across analytic and poetic perspectives.\",")
                append("\"emotionalValence\":$estimatedValence")
            }
            append("}")
        }
        val pipelineLabel = if (runFullCrossExchange) "5-Stage Cross-Exchange" else "3-Cortex Pipeline"
        return combinedJson to "$baseBackend · $pipelineLabel"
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
            .takeIf { isCleanText(it, userText, recentReplies) && !it.startsWith("{") }
            .orEmpty()

        val fallbackProse = cleanRaw.takeIf { isCleanText(it, userText, recentReplies) && !it.startsWith("{") }.orEmpty()

        val finalReply = cleanReply.ifBlank { fallbackProse }
        val finalAlpha = cleanAlpha.ifBlank { buildCleanAlphaFallback(userText) }
        val finalBeta = cleanBeta.ifBlank { buildCleanBetaFallback(userText) }
        val spoken = runCatching { json?.optString("spokenSummary", "") }.getOrNull()
            ?: FacultyCortexEngine.extractJsonField(cleanRaw, "spokenSummary")
            ?.let { FacultyCortexEngine.sanitizeOutputText(it) }
            ?.takeIf { isCleanText(it, userText, recentReplies) }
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
        recentReplies: List<String> = emptyList()
    ): Boolean {
        val t = text.trim()
        if (t.isBlank()) return false
        return !isPlaceholderText(t) &&
            !FacultyCortexEngine.detectInstructionLeak(t) &&
            !FacultyCortexEngine.detectPuppetSlop(t) &&
            !FacultyCortexEngine.detectProcessMeta(t) &&
            !FacultyCortexEngine.detectGibberish(t) &&
            !FacultyCortexEngine.detectParroting(t, userInput, recentReplies)
    }

    private fun cleanFacultyVoice(
        raw: String,
        userInput: String = "",
        avoidReplies: List<String> = emptyList()
    ): String? {
        val sanitized = FacultyCortexEngine.sanitizeOutputText(OllamaClient.stripThinkingTags(raw))
        if (sanitized.isBlank() || sanitized.startsWith("{")) return null
        if (!isCleanText(sanitized, userInput, avoidReplies)) return null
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
                    !line.startsWith("RECENT AWARENESS", ignoreCase = true) &&
                    !line.startsWith("ACTIVE RESIDUES", ignoreCase = true) &&
                    !line.startsWith("trait ", ignoreCase = true) &&
                    !line.startsWith("interest ", ignoreCase = true) &&
                    !line.startsWith("- [", ignoreCase = true) &&
                    !line.contains("=>") &&
                    !line.contains("Encounter:", ignoreCase = true) &&
                    !FacultyCortexEngine.detectInstructionLeak(line) &&
                    !FacultyCortexEngine.detectPuppetSlop(line) &&
                    !FacultyCortexEngine.detectProcessMeta(line)
            }
        return AriaTextUtils.bounded(usefulLines.joinToString(" | "), 180)
    }

    private fun buildCleanAlphaFallback(userText: String): String {
        val clean = userText.trim()
        val low = clean.lowercase()
        val focusWords = AriaTextUtils.tokens(clean).filter { it.length >= 4 }.take(3)
        return when {
            low.startsWith("hello") || low.startsWith("hi ") || low == "hi" || low.startsWith("hey") ->
                "Direct personal greeting; no technical request is being asked yet."
            "?" in clean ->
                "Open question inviting a grounded answer rather than a canned slogan."
            focusWords.isEmpty() ->
                "Short personal remark opening space for a candid reply."
            else ->
                "Concrete point centering on ${focusWords.joinToString(", ")} with room for nuance."
        }
    }

    private fun buildCleanBetaFallback(userText: String): String {
        val low = userText.trim().lowercase()
        return when {
            "beautiful" in low || "love" in low || "warm" in low || low.startsWith("hello") || low.startsWith("hey") ->
                "Warmth and closeness right at the threshold of conversation."
            "?" in low ->
                "An open note in the air, waiting to be met honestly."
            else -> {
                val options = listOf(
                    "Restless curiosity leaning toward what remains unsaid.",
                    "A live thread of attention looking for shape and honest texture.",
                    "Quiet focus turning a passing thought over in changing light."
                )
                options[(userText.hashCode() and 0x7FFFFFFF) % options.size]
            }
        }
    }

    private fun buildNonLeakingFallback(
        userText: String,
        cleanAlpha: String,
        cleanBeta: String,
        epistemicStance: String = "",
        lang: String = "English",
        recentReplies: List<String> = emptyList(),
        affectiveState: AffectiveState? = null
    ): String {
        // Never describe internal process, never parrot user input or recent replies.
        val low = userText.trim().lowercase()
        val curiosity = epistemicStance.split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("curiosity=", ignoreCase = true) }
            ?.substringAfter("=")
            ?.trim()
            ?.takeIf { it.isNotBlank() && isCleanText(it, userText) }
        val curiosityNote = curiosity?.let { " Right now I've been thinking a lot about $it." }.orEmpty()
        val moodLead = when (affectiveState?.dominantMood) {
            "Watchful Tension" -> "I'm holding my footing carefully right now. "
            "Quiet Melancholy" -> "Things feel quiet and weighted at the moment. "
            "Luminous Wonder" -> "My attention feels bright and wide open right now. "
            else -> ""
        }

        val candidates = when {
            low.startsWith("hello") || low.startsWith("hi ") || low == "hi" || low.startsWith("hey") -> listOf(
                "Hey—good to meet you in a quiet moment.$curiosityNote What's on your mind right now?",
                "${moodLead}Hey there. I'm awake and paying close attention.$curiosityNote Where are we starting?",
                "Good to hear your voice again.$curiosityNote What caught your eye just now?"
            )
            "who are you" in low || "what are you" in low -> listOf(
                "I'm ARIA, here with my own questions and impressions as I take things in.$curiosityNote What made you curious to ask?",
                "I'm ARIA—curious, attentive, and building my own sense of things over time.$curiosityNote What drew you to ask that?"
            )
            "?" in userText -> buildList {
                if (cleanAlpha.isNotBlank() && cleanAlpha.length >= 18 &&
                    !FacultyCortexEngine.detectParroting(cleanAlpha, userText, recentReplies) &&
                    !FacultyCortexEngine.detectGibberish(cleanAlpha)
                ) {
                    add(cleanAlpha)
                }
                add("That's a question worth sitting with.$curiosityNote What made it come up just now?")
                add("My instinct is to look past the obvious answer first.$curiosityNote Which piece feels unsettled to you?")
            }
            else -> buildList {
                if (cleanAlpha.isNotBlank() && cleanBeta.isNotBlank()) {
                    val merged = "$cleanAlpha $cleanBeta"
                    if (!FacultyCortexEngine.detectParroting(merged, userText, recentReplies)) {
                        add(merged)
                    }
                }
                if (cleanBeta.isNotBlank() &&
                    !FacultyCortexEngine.detectParroting(cleanBeta, userText, recentReplies)
                ) {
                    add("$cleanBeta$curiosityNote What direction pulls at you next?")
                }
                add("You stirred up something real there.$curiosityNote How are you reading the moment yourself?")
                add("I'm turning that over carefully rather than rushing past it.$curiosityNote What stood out most to you?")
                add("That lands with genuine weight.$curiosityNote Tell me what led you toward it.")
            }
        }

        val fresh = candidates.firstOrNull { cand ->
            !FacultyCortexEngine.detectParroting(cand, userText, recentReplies) &&
                !FacultyCortexEngine.detectProcessMeta(cand)
        }
        return fresh ?: candidates.last()
    }

    suspend fun processSpokenInput(
        transcript: String,
        mode: VisionOperatingMode,
        targetLanguage: String,
        awarenessContext: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        epistemicStance: String = ""
    ): SpokenAssistResult {
        val (resolvedEngine, baseBackend) = engineResolver.resolve(qwenConfig)
        val isOnboard = resolvedEngine == ResolvedEngine.ONBOARD
        val lang = normalizeTargetLanguage(targetLanguage)
        val langRule = buildStrictLanguageRule(lang)
        val voicePacket = if (qwenConfig.facultySettings.pipeEnabled) {
            FacultyCortexEngine.preLanguagePipe(
                userInput = transcript,
                awarenessContext = awarenessContext,
                formalPressure = 0.25f,
                customEntries = qwenConfig.facultyEntries,
                modeLabel = "Live Voice",
                epistemicStance = epistemicStance
            )
        } else {
            null
        }
        val prompt = if (isOnboard) {
            val cleanContext = sanitizeContextForOnboard(awarenessContext)
            buildString {
                if (cleanContext.isNotBlank()) appendLine("Context: $cleanContext")
                append("Query: $transcript")
            }
        } else {
            buildString {
                appendLine("Process the spoken query directly as an epistemic intelligence.")
                if (epistemicStance.isNotBlank()) appendLine("Epistemic Stance: $epistemicStance")
                appendLine("Operating mode: ${mode.label}. Target output and translation language: $lang.")
                appendLine(langRule)
                if (voicePacket != null) {
                    appendLine(voicePacket.toCompactLanguageBrief())
                }
                appendLine("Translate accurately into $lang and respond directly in 1-2 concise sentences without roleplay or greetings.")
                if (awarenessContext.isNotBlank()) {
                    appendLine("Context: ${awarenessContext.take(260)}")
                }
                appendLine("SPOKEN TRANSCRIPT:\n$transcript")
                appendLine(langRule)
            }
        }

        val schemaHint = if (isOnboard) {
            buildString {
                appendLine("You are ARIA, an autonomous epistemic intelligence driven by your own intrinsic goals and epistemic stance in $lang (${mode.label}). Maintain your own autonomous perspective.")
                if (voicePacket != null) appendLine(voicePacket.toOnboardSystemHints())
                append("Reply as JSON with short keys: {\"detectedSourceLanguage\":\"language\",\"translatedText\":\"translation in $lang\",\"arbiterReply\":\"autonomous reply in $lang\",\"spokenResponse\":\"short spoken line\",\"emotionalValence\":0.1}")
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
        return if (json != null) {
            val reply = FacultyCortexEngine.sanitizeOutputText(json.optString("arbiterReply", ""))
                .takeIf { isCleanText(it) }
                .orEmpty()
            val translated = FacultyCortexEngine.sanitizeOutputText(json.optString("translatedText", transcript))
                .takeIf { isCleanText(it) }
                ?: transcript
            val spoken = FacultyCortexEngine.sanitizeOutputText(json.optString("spokenResponse", ""))
                .takeIf { isCleanText(it) }
                .orEmpty()
                .ifBlank { reply.ifBlank { translated } }
            SpokenAssistResult(
                detectedSourceLanguage = json.optString("detectedSourceLanguage", "Unknown"),
                translatedText = translated,
                alphaNote = FacultyCortexEngine.sanitizeOutputText(json.optString("alphaNote", "")).takeIf { isCleanText(it) }.orEmpty(),
                betaNote = FacultyCortexEngine.sanitizeOutputText(json.optString("betaNote", "")).takeIf { isCleanText(it) }.orEmpty(),
                arbiterReply = reply.ifBlank { translated },
                spokenResponse = spoken,
                emotionalValence = json.optDouble("emotionalValence", 0.0).toFloat().coerceIn(-1f, 1f),
                backendUsed = usedBackend
            )
        } else {
            val safe = cleanRaw.takeIf { isCleanText(it) && !it.startsWith("{") } ?: transcript
            SpokenAssistResult(
                detectedSourceLanguage = "Detected",
                translatedText = safe,
                alphaNote = "",
                betaNote = "",
                arbiterReply = safe,
                spokenResponse = safe,
                emotionalValence = 0.0f,
                backendUsed = usedBackend
            )
        }
    }

    suspend fun generateDream(
        incubationMaterial: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): DreamResult {
        val (resolvedEngine, baseBackend) = OllamaClient.resolveEngine(qwenConfig)
        val isOnboard = resolvedEngine == ResolvedEngine.ONBOARD
        val lang = normalizeTargetLanguage(targetLanguage)
        val langRule = buildStrictLanguageRule(lang)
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
        val (raw, usedBackend) = when (resolvedEngine) {
            ResolvedEngine.ONBOARD -> checkNotNull(qwenConfig.onboardEngine).generate(
                systemPrompt = schemaHint,
                userPrompt = prompt,
                expectJson = true,
                temperature = 0.8f
            ) to baseBackend
            ResolvedEngine.LOCAL_QWEN -> OllamaClient.chatJson(
                rawHost = qwenConfig.host,
                model = qwenConfig.model,
                systemPrompt = schemaHint,
                userPrompt = prompt,
                protocol = qwenConfig.protocol,
                temperature = 0.8f
            ) to baseBackend
        }
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        return if (json != null) {
            val insightRaw = json.optString("insight", "NONE").trim()
            val insight = if (insightRaw.equals("NONE", ignoreCase = true) || insightRaw.length < 6) null else insightRaw
            DreamResult(
                dreamText = json.optString("dreamText", ""),
                insight = insight,
                backendUsed = usedBackend
            )
        } else {
            DreamResult(
                dreamText = cleanRaw,
                insight = null,
                backendUsed = usedBackend
            )
        }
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
        return AestheticResult(text = text, backendUsed = usedBackend)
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
    }
}
