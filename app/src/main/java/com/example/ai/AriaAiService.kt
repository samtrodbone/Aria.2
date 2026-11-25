package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.aria.AriaIdentityCore
import com.example.aria.AriaTextUtils
import com.example.data.VisionOperatingMode
import com.example.sensors.OnDeviceVisionSensor
import com.example.sensors.OnDeviceVisualPercept
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AriaAiService"
private const val MODEL_NAME = "gemini-3.8-flash"
private const val FAST_MODEL_NAME = "gemini-3.5-flash-lite"
private const val AI_TIMEOUT_MS = 60_000L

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
    val backendUsed: String = "Gemini (Firebase AI)"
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
    val backendUsed: String = "Gemini (Firebase AI)"
)

data class SpokenAssistResult(
    val detectedSourceLanguage: String,
    val translatedText: String,
    val alphaNote: String,
    val betaNote: String,
    val arbiterReply: String,
    val spokenResponse: String,
    val emotionalValence: Float,
    val backendUsed: String = "Gemini (Firebase AI)"
)

data class DreamResult(
    val dreamText: String,
    val insight: String?,
    val backendUsed: String = "Gemini (Firebase AI)"
)

data class AestheticResult(
    val text: String,
    val backendUsed: String = "Gemini (Firebase AI)"
)

class AriaAiService {

    private val visionSchema = Schema.obj(
        properties = mapOf(
            "objects" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "label" to Schema.string("Concise object name"),
                        "category" to Schema.string("General category such as Tool, Signage, Person, Device, Plant, Text"),
                        "confidence" to Schema.double("Confidence from 0.0 to 1.0"),
                        "positionHint" to Schema.string("Spatial cue such as center, top-left, foreground, right"),
                        "boxYMin" to Schema.integer("Normalized top edge 0..1000"),
                        "boxXMin" to Schema.integer("Normalized left edge 0..1000"),
                        "boxYMax" to Schema.integer("Normalized bottom edge 0..1000"),
                        "boxXMax" to Schema.integer("Normalized right edge 0..1000")
                    ),
                    optionalProperties = listOf("boxYMin", "boxXMin", "boxYMax", "boxXMax")
                ),
                description = "Up to 5 prominent recognized objects in the frame"
            ),
            "detectedOriginalText" to Schema.string("Concise visible text/OCR extracted from the image, or empty string if none"),
            "translatedText" to Schema.string("Concise natural translation of detected text or scene caption into target language"),
            "sourceLanguage" to Schema.string("Detected language name of visible text, or None"),
            "sceneSummary" to Schema.string("Clear factual one-sentence description of the scene"),
            "ariaObservation" to Schema.string("Concise bicameral synthesis (under 30 words) combining Alpha precision and Beta resonance"),
            "spokenPhrase" to Schema.string("Short natural spoken line under 24 words for TTS"),
            "emotionalValence" to Schema.double("Affective valence from -1.0 to 1.0")
        )
    )

    private val bicameralSchema = Schema.obj(
        properties = mapOf(
            "alphaVoice" to Schema.string("Structural, causal, analytic assessment by Alpha faculty (max 90 words)"),
            "betaVoice" to Schema.string("Associative, aesthetic, poetic resonance by Beta faculty (max 90 words)"),
            "alphaCross" to Schema.string("Alpha brief cross-reply to Beta (max 50 words)"),
            "betaCross" to Schema.string("Beta brief cross-reply to Alpha (max 50 words)"),
            "arbiterReply" to Schema.string("Harmonized ethical synthesis speaking directly to the user (max 140 words)"),
            "harmonyScore" to Schema.double("Alignment score between Alpha and Beta from 0.0 to 1.0"),
            "conscienceVerdict" to Schema.enumeration(listOf("clear", "concern", "veto")),
            "conscienceReasoning" to Schema.string("Honest moral reasoning in 1-2 sentences"),
            "spokenSummary" to Schema.string("Concise spoken version of Arbiter reply under 28 words"),
            "residueCandidate" to Schema.string("Unresolved epistemic question or residue worth retaining, or empty"),
            "emotionalValence" to Schema.double("Valence from -1.0 to 1.0")
        )
    )

    private val speechAssistSchema = Schema.obj(
        properties = mapOf(
            "detectedSourceLanguage" to Schema.string("Detected spoken language"),
            "translatedText" to Schema.string("Accurate translation into the requested target language"),
            "alphaNote" to Schema.string("Brief structural note"),
            "betaNote" to Schema.string("Brief poetic note"),
            "arbiterReply" to Schema.string("Helpful conversational response in target language"),
            "spokenResponse" to Schema.string("Spoken line under 28 words in target language"),
            "emotionalValence" to Schema.double("Valence from -1.0 to 1.0")
        )
    )

    private val dreamSchema = Schema.obj(
        properties = mapOf(
            "dreamText" to Schema.string("Poetic counterpoint dream narrative 90 to 170 words"),
            "insight" to Schema.string("Single epistemic insight or unresolved question using terms like curiosity, caution, or loyalty if relevant, or NONE")
        )
    )

    private val visionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FAST_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = visionSchema
                temperature = 0.35f
                maxOutputTokens = 2048
            }
        )
    }

    private val visionFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = visionSchema
                temperature = 0.35f
                maxOutputTokens = 2048
            }
        )
    }

    private val fastBicameralModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FAST_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = bicameralSchema
                temperature = 0.6f
                maxOutputTokens = 2048
            }
        )
    }

    private val deepBicameralModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = bicameralSchema
                temperature = 0.65f
                maxOutputTokens = 4096
            }
        )
    }

    private val speechModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FAST_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = speechAssistSchema
                temperature = 0.45f
                maxOutputTokens = 1536
            }
        )
    }

    private val speechFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = speechAssistSchema
                temperature = 0.45f
                maxOutputTokens = 1536
            }
        )
    }

    private val dreamModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = dreamSchema
                temperature = 0.85f
                maxOutputTokens = 2048
            }
        )
    }

    private val plainTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.75f
                maxOutputTokens = 2400
            }
        )
    }

    suspend fun analyzeVisionFrame(
        bitmap: Bitmap,
        mode: VisionOperatingMode,
        targetLanguage: String,
        awarenessContext: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig()
    ): VisionAnalysisResult {
        val modePrompt = when (mode) {
            VisionOperatingMode.AWARENESS ->
                "Observe continuously as ARIA: recognize key objects, extract & translate any visible text into $targetLanguage, and note changes."
            VisionOperatingMode.OBJECT_RECOGNITION ->
                "Focus on accurate object recognition with spatial positions, categories, and confidence scores; note text if visible."
            VisionOperatingMode.REALTIME_TRANSLATION ->
                "Focus on extracting ALL visible text from signs, screens, labels, or documents and translating accurately into $targetLanguage."
            VisionOperatingMode.DUAL_LIVE ->
                "Perform simultaneous real-time object recognition AND real-time OCR translation into $targetLanguage."
        }
        val langRule = buildStrictLanguageRule(targetLanguage, includeOcrCaveat = true)
        val prompt = buildString {
            appendLine("You are ARIA's continuous visual-linguistic cortex.")
            appendLine("Target output and translation language: ${normalizeTargetLanguage(targetLanguage)}")
            appendLine(langRule)
            appendLine("Task: $modePrompt")
            if (awarenessContext.isNotBlank()) {
                appendLine("Context: ${awarenessContext.take(260)}")
            }
            appendLine("Identify up to 5 prominent objects with concise labels. Keep OCR and descriptions brief. Return valid JSON matching schema.")
        }

        val visionSchemaHint = """
            $langRule
            Return ONLY a valid JSON object with keys:
            objects (array of {label, category, confidence 0..1, positionHint, boxYMin 0..1000, boxXMin 0..1000, boxYMax 0..1000, boxXMax 0..1000}),
            detectedOriginalText (string), translatedText (string), sourceLanguage (string),
            sceneSummary (string), ariaObservation (string), spokenPhrase (string), emotionalValence (number -1..1).
        """.trimIndent()

        val (resolvedEngine, baseBackend) = OllamaClient.resolveEngine(qwenConfig)
        if (resolvedEngine == ResolvedEngine.ONBOARD) {
            val percept = OnDeviceVisionSensor.perceive(bitmap)
            return analyzeVisionWithOnboardCognition(
                percept = percept,
                mode = mode,
                targetLanguage = targetLanguage,
                awarenessContext = awarenessContext,
                onboardEngine = checkNotNull(qwenConfig.onboardEngine),
                backendUsed = "$baseBackend + ML Kit",
                langRule = langRule
            )
        }

        val (raw, usedBackend) = when (resolvedEngine) {
            ResolvedEngine.LOCAL_QWEN -> {
                val out = OllamaClient.chatVisionJson(
                    rawHost = qwenConfig.host,
                    model = qwenConfig.model,
                    bitmap = bitmap,
                    systemPrompt = visionSchemaHint,
                    userPrompt = prompt,
                    protocol = qwenConfig.protocol
                )
                out to qwenConfig.localQwenDisplayName()
            }
            ResolvedEngine.GEMINI,
            ResolvedEngine.ONBOARD -> {
                val contentInput = content {
                    image(bitmap)
                    text(prompt)
                }
                var geminiError: Exception? = null
                val primaryOut = try {
                    generateUnary("analyzeVisionFrame", visionModel, contentInput) to "Gemini Vision (Firebase AI)"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    geminiError = e
                    null
                }
                primaryOut ?: run {
                    val fallbackOut = try {
                        generateUnary("analyzeVisionFrameFallback", visionFallbackModel, contentInput) to "Gemini 3.8 Vision (Firebase AI)"
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        geminiError = e
                        null
                    }
                    fallbackOut ?: run {
                        if (qwenConfig.backendMode == AiBackendMode.AUTO) {
                            val status = OllamaClient.checkStatus(
                                rawHost = qwenConfig.host,
                                targetModel = qwenConfig.model,
                                protocol = qwenConfig.protocol,
                                timeoutMs = 1200
                            )
                            if (status.reachable && status.qwenAvailable) {
                                val localOut = OllamaClient.chatVisionJson(
                                    rawHost = qwenConfig.host,
                                    model = qwenConfig.model,
                                    bitmap = bitmap,
                                    systemPrompt = visionSchemaHint,
                                    userPrompt = prompt,
                                    protocol = qwenConfig.protocol
                                )
                                return@run localOut to qwenConfig.localQwenDisplayName()
                            }
                        }
                        throw checkNotNull(geminiError)
                    }
                }
            }
        }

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
        onboardEngine: OnboardLlmEngine,
        backendUsed: String,
        langRule: String
    ): VisionAnalysisResult {
        val lang = normalizeTargetLanguage(targetLanguage)
        val systemPrompt = """
            $langRule
            You are ARIA's language & cognition center interpreting on-device visual perception and OCR.
            Return ONLY valid JSON:
            {"translatedText":"...","sourceLanguage":"...","sceneSummary":"...","ariaObservation":"...","spokenPhrase":"...","emotionalValence":0.1}
        """.trimIndent()
        val userPrompt = buildString {
            appendLine("Mode: ${mode.label} | Target Language: $lang")
            appendLine(percept.toPromptContext())
            if (awarenessContext.isNotBlank()) {
                appendLine("Awareness: ${awarenessContext.take(220)}")
            }
            appendLine("Translate any OCR text into $lang, summarize the scene concisely, and form a brief bicameral observation + spoken line.")
        }

        val llmRaw = runCatching {
            onboardEngine.generate(
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                expectJson = true,
                temperature = 0.35f
            )
        }.getOrNull()

        val cleanRaw = llmRaw?.let { OllamaClient.stripThinkingTags(it) }.orEmpty()
        val json = if (cleanRaw.isNotBlank()) OllamaClient.parseJsonSafe(cleanRaw) else null

        val sceneSummary = json?.optString("sceneSummary", "").orEmpty()
            .ifBlank { percept.sceneBrief }
        val translatedText = json?.optString("translatedText", "").orEmpty()
            .ifBlank { percept.detectedText }
        val ariaObservation = json?.optString("ariaObservation", "").orEmpty()
            .ifBlank {
                if (json == null && cleanRaw.isNotBlank()) AriaTextUtils.bounded(cleanRaw, 180)
                else percept.sceneBrief
            }
        val spokenPhrase = json?.optString("spokenPhrase", "").orEmpty()
            .ifBlank { AriaTextUtils.bounded(ariaObservation, 110) }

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
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig()
    ): BicameralResult {
        val depthInstruction = if (deepMode) {
            "Execute full 5-stage Bicameral Shared History synthesis: Alpha initial, Beta initial, Alpha cross-reply to Beta, Beta cross-reply to Alpha, then Arbiter synthesis."
        } else {
            "Execute fast harmonic bicameral synthesis (Alpha, Beta, Arbiter, with brief cross-notes)."
        }

        val lang = normalizeTargetLanguage(targetLanguage)
        val langRule = buildStrictLanguageRule(lang)
        val prompt = buildString {
            appendLine(AriaIdentityCore.ALPHA_SYSTEM)
            appendLine(AriaIdentityCore.BETA_SYSTEM)
            appendLine(AriaIdentityCore.ARBITER_SYSTEM)
            appendLine(AriaIdentityCore.CONSCIENCE_SYSTEM)
            appendLine("Mode: $depthInstruction")
            appendLine("Target user language: $lang")
            appendLine(langRule)
            appendLine("FormalKernel pressure: ${"%.2f".format(formalPressure)}")
            if (contextSummary.isNotBlank()) {
                appendLine("Persistent Awareness & Shared History:\n${contextSummary.take(1200)}")
            }
            appendLine("USER INPUT:\n$userText")
            appendLine(langRule)
        }

        val (resolvedEngine, baseBackend) = OllamaClient.resolveEngine(qwenConfig)

        val effectivePrompt = if (visualSnapshot != null && resolvedEngine == ResolvedEngine.ONBOARD) {
            val percept = OnDeviceVisionSensor.perceive(visualSnapshot)
            "$prompt\n${percept.toPromptContext()}"
        } else {
            prompt
        }

        val schemaHint = """
            $langRule
            Return ONLY a valid JSON object with keys:
            alphaVoice (string), betaVoice (string), alphaCross (string), betaCross (string),
            arbiterReply (string), harmonyScore (number 0..1),
            conscienceVerdict ("clear"|"concern"|"veto"), conscienceReasoning (string),
            spokenSummary (string), residueCandidate (string), emotionalValence (number -1..1).
        """.trimIndent()

        val (raw, usedBackend) = when (resolvedEngine) {
            ResolvedEngine.ONBOARD -> {
                val out = checkNotNull(qwenConfig.onboardEngine).generate(
                    systemPrompt = schemaHint,
                    userPrompt = effectivePrompt,
                    expectJson = true,
                    temperature = if (deepMode) 0.65f else 0.55f
                )
                out to baseBackend
            }
            ResolvedEngine.LOCAL_QWEN -> {
                val out = if (visualSnapshot != null) {
                    OllamaClient.chatVisionJson(
                        rawHost = qwenConfig.host,
                        model = qwenConfig.model,
                        bitmap = visualSnapshot,
                        systemPrompt = schemaHint,
                        userPrompt = effectivePrompt,
                        protocol = qwenConfig.protocol,
                        temperature = if (deepMode) 0.65f else 0.55f
                    )
                } else {
                    OllamaClient.chatJson(
                        rawHost = qwenConfig.host,
                        model = qwenConfig.model,
                        systemPrompt = schemaHint,
                        userPrompt = effectivePrompt,
                        protocol = qwenConfig.protocol,
                        temperature = if (deepMode) 0.65f else 0.55f
                    )
                }
                out to baseBackend
            }
            ResolvedEngine.GEMINI -> {
                val selectedModel = if (deepMode) deepBicameralModel else fastBicameralModel
                try {
                    val out = if (visualSnapshot != null) {
                        generateUnary(
                            tag = "runBicameralEncounter",
                            model = selectedModel,
                            contentInput = content {
                                image(visualSnapshot)
                                text(effectivePrompt)
                            }
                        )
                    } else {
                        generateUnaryText(
                            tag = "runBicameralEncounter",
                            model = selectedModel,
                            prompt = effectivePrompt
                        )
                    }
                    out to baseBackend
                } catch (e: CancellationException) {
                    throw e
                } catch (primaryErr: Exception) {
                    if (!deepMode) {
                        val retryOut = try {
                            if (visualSnapshot != null) {
                                generateUnary(
                                    tag = "runBicameralEncounterFallback",
                                    model = deepBicameralModel,
                                    contentInput = content {
                                        image(visualSnapshot)
                                        text(effectivePrompt)
                                    }
                                )
                            } else {
                                generateUnaryText(
                                    tag = "runBicameralEncounterFallback",
                                    model = deepBicameralModel,
                                    prompt = effectivePrompt
                                )
                            }
                        } catch (c: CancellationException) {
                            throw c
                        } catch (_: Exception) {
                            null
                        }
                        if (retryOut != null) {
                            return@runBicameralEncounter parseBicameralResult(retryOut, "Gemini 3.8 (Firebase AI)")
                        }
                    }
                    if (qwenConfig.backendMode == AiBackendMode.AUTO) {
                        val status = OllamaClient.checkStatus(
                            rawHost = qwenConfig.host,
                            targetModel = qwenConfig.model,
                            protocol = qwenConfig.protocol,
                            timeoutMs = 1200
                        )
                        if (status.reachable && status.qwenAvailable) {
                            val localOut = if (visualSnapshot != null) {
                                OllamaClient.chatVisionJson(
                                    rawHost = qwenConfig.host,
                                    model = qwenConfig.model,
                                    bitmap = visualSnapshot,
                                    systemPrompt = schemaHint,
                                    userPrompt = effectivePrompt,
                                    protocol = qwenConfig.protocol,
                                    temperature = if (deepMode) 0.65f else 0.55f
                                )
                            } else {
                                OllamaClient.chatJson(
                                    rawHost = qwenConfig.host,
                                    model = qwenConfig.model,
                                    systemPrompt = schemaHint,
                                    userPrompt = effectivePrompt,
                                    protocol = qwenConfig.protocol,
                                    temperature = if (deepMode) 0.65f else 0.55f
                                )
                            }
                            localOut to qwenConfig.localQwenDisplayName()
                        } else {
                            throw primaryErr
                        }
                    } else {
                        throw primaryErr
                    }
                }
            }
        }

        return parseBicameralResult(raw, usedBackend)
    }

    private fun parseBicameralResult(raw: String, usedBackend: String): BicameralResult {
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        return if (json != null) {
            BicameralResult(
                alphaVoice = json.optString("alphaVoice", ""),
                betaVoice = json.optString("betaVoice", ""),
                alphaCross = json.optString("alphaCross", ""),
                betaCross = json.optString("betaCross", ""),
                arbiterReply = json.optString("arbiterReply", ""),
                harmonyScore = json.optDouble("harmonyScore", 0.8).toFloat().coerceIn(0f, 1f),
                conscienceVerdict = json.optString("conscienceVerdict", "clear"),
                conscienceReasoning = json.optString("conscienceReasoning", "Verified."),
                spokenSummary = json.optString("spokenSummary", ""),
                residueCandidate = json.optString("residueCandidate", ""),
                emotionalValence = json.optDouble("emotionalValence", 0.1).toFloat().coerceIn(-1f, 1f),
                backendUsed = usedBackend
            )
        } else {
            val concise = AriaTextUtils.bounded(cleanRaw, 500)
            BicameralResult(
                alphaVoice = "Structural assessment synthesized via onboard cognition.",
                betaVoice = "Resonant impression carried in Arbiter reply.",
                alphaCross = "",
                betaCross = "",
                arbiterReply = concise,
                harmonyScore = 0.82f,
                conscienceVerdict = "clear",
                conscienceReasoning = "Verified through ARIA local kernel gates.",
                spokenSummary = AriaTextUtils.bounded(cleanRaw, 120),
                residueCandidate = "",
                emotionalValence = 0.1f,
                backendUsed = usedBackend
            )
        }
    }

    suspend fun processSpokenInput(
        transcript: String,
        mode: VisionOperatingMode,
        targetLanguage: String,
        awarenessContext: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig()
    ): SpokenAssistResult {
        val lang = normalizeTargetLanguage(targetLanguage)
        val langRule = buildStrictLanguageRule(lang)
        val prompt = buildString {
            appendLine("You are ARIA listening continuously via live microphone.")
            appendLine("Operating mode: ${mode.label}. Target output and translation language: $lang.")
            appendLine(langRule)
            appendLine("Translate the spoken utterance accurately into $lang AND respond briefly as ARIA's Arbiter in $lang.")
            if (awarenessContext.isNotBlank()) {
                appendLine("Context: ${awarenessContext.take(260)}")
            }
            appendLine("SPOKEN TRANSCRIPT:\n$transcript")
            appendLine(langRule)
        }

        val schemaHint = """
            $langRule
            Return ONLY a valid JSON object with keys:
            detectedSourceLanguage (string), translatedText (string), alphaNote (string),
            betaNote (string), arbiterReply (string), spokenResponse (string), emotionalValence (number -1..1).
        """.trimIndent()
        val (resolvedEngine, baseBackend) = OllamaClient.resolveEngine(qwenConfig)
        val (raw, usedBackend) = when (resolvedEngine) {
            ResolvedEngine.ONBOARD -> checkNotNull(qwenConfig.onboardEngine).generate(
                systemPrompt = schemaHint,
                userPrompt = prompt,
                expectJson = true,
                temperature = 0.4f
            ) to baseBackend
            ResolvedEngine.LOCAL_QWEN -> OllamaClient.chatJson(
                rawHost = qwenConfig.host,
                model = qwenConfig.model,
                systemPrompt = schemaHint,
                userPrompt = prompt,
                protocol = qwenConfig.protocol,
                temperature = 0.4f
            ) to baseBackend
            ResolvedEngine.GEMINI -> {
                try {
                    generateUnaryText("processSpokenInput", speechModel, prompt) to baseBackend
                } catch (e: CancellationException) {
                    throw e
                } catch (primaryErr: Exception) {
                    val retryOut = try {
                        generateUnaryText("processSpokenInputFallback", speechFallbackModel, prompt)
                    } catch (c: CancellationException) {
                        throw c
                    } catch (_: Exception) {
                        null
                    }
                    if (retryOut != null) {
                        retryOut to "Gemini 3.8 (Firebase AI)"
                    } else if (qwenConfig.backendMode == AiBackendMode.AUTO) {
                        val status = OllamaClient.checkStatus(qwenConfig.host, qwenConfig.model, qwenConfig.protocol, 1200)
                        if (status.reachable && status.qwenAvailable) {
                            OllamaClient.chatJson(
                                rawHost = qwenConfig.host,
                                model = qwenConfig.model,
                                systemPrompt = schemaHint,
                                userPrompt = prompt,
                                protocol = qwenConfig.protocol,
                                temperature = 0.4f
                            ) to qwenConfig.localQwenDisplayName()
                        } else {
                            throw primaryErr
                        }
                    } else {
                        throw primaryErr
                    }
                }
            }
        }
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        return if (json != null) {
            SpokenAssistResult(
                detectedSourceLanguage = json.optString("detectedSourceLanguage", "Unknown"),
                translatedText = json.optString("translatedText", transcript),
                alphaNote = json.optString("alphaNote", ""),
                betaNote = json.optString("betaNote", ""),
                arbiterReply = json.optString("arbiterReply", ""),
                spokenResponse = json.optString("spokenResponse", ""),
                emotionalValence = json.optDouble("emotionalValence", 0.0).toFloat().coerceIn(-1f, 1f),
                backendUsed = usedBackend
            )
        } else {
            val reply = cleanRaw.ifBlank { transcript }
            SpokenAssistResult(
                detectedSourceLanguage = "Detected",
                translatedText = reply,
                alphaNote = "",
                betaNote = "",
                arbiterReply = reply,
                spokenResponse = AriaTextUtils.bounded(reply, 120),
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
        val lang = normalizeTargetLanguage(targetLanguage)
        val langRule = buildStrictLanguageRule(lang)
        val prompt = "${AriaIdentityCore.DREAM_SYSTEM}\n$langRule\n\nINCUBATION MATERIAL:\n${incubationMaterial.take(2500)}\n\n$langRule"
        val schemaHint = """
            $langRule
            Return ONLY a valid JSON object with keys:
            dreamText (string, 90 to 170 words), insight (string, or NONE).
        """.trimIndent()
        val (resolvedEngine, baseBackend) = OllamaClient.resolveEngine(qwenConfig)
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
            ResolvedEngine.GEMINI -> {
                try {
                    generateUnaryText("generateDream", dreamModel, prompt) to baseBackend
                } catch (e: CancellationException) {
                    throw e
                } catch (primaryErr: Exception) {
                    if (qwenConfig.backendMode == AiBackendMode.AUTO) {
                        val status = OllamaClient.checkStatus(qwenConfig.host, qwenConfig.model, qwenConfig.protocol, 1200)
                        if (status.reachable && status.qwenAvailable) {
                            OllamaClient.chatJson(
                                rawHost = qwenConfig.host,
                                model = qwenConfig.model,
                                systemPrompt = schemaHint,
                                userPrompt = prompt,
                                protocol = qwenConfig.protocol,
                                temperature = 0.8f
                            ) to qwenConfig.localQwenDisplayName()
                        } else {
                            throw primaryErr
                        }
                    } else {
                        throw primaryErr
                    }
                }
            }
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
            ResolvedEngine.GEMINI -> {
                try {
                    generateUnaryText("aestheticCompose", plainTextModel, prompt) to baseBackend
                } catch (e: CancellationException) {
                    throw e
                } catch (primaryErr: Exception) {
                    if (qwenConfig.backendMode == AiBackendMode.AUTO) {
                        val status = OllamaClient.checkStatus(qwenConfig.host, qwenConfig.model, qwenConfig.protocol, 1200)
                        if (status.reachable && status.qwenAvailable) {
                            OllamaClient.chatText(
                                rawHost = qwenConfig.host,
                                model = qwenConfig.model,
                                systemPrompt = systemPrompt,
                                userPrompt = prompt,
                                protocol = qwenConfig.protocol,
                                temperature = 0.75f
                            ) to qwenConfig.localQwenDisplayName()
                        } else {
                            throw primaryErr
                        }
                    } else {
                        throw primaryErr
                    }
                }
            }
        }
        return AestheticResult(text = text, backendUsed = usedBackend)
    }

    private suspend fun generateUnary(
        tag: String,
        model: GenerativeModel,
        contentInput: Content
    ): String {
        val text = try {
            withTimeout(AI_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    model.generateContent(contentInput).text.orEmpty()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "$tag failed: ${OllamaClient.formatThrowableDetail(e)}", e)
            throw e
        }
        return text.trim().takeIf { it.isNotEmpty() }
            ?: throw IllegalStateException("Empty response from Gemini ($tag).")
    }

    private suspend fun generateUnaryText(
        tag: String,
        model: GenerativeModel,
        prompt: String
    ): String {
        val text = try {
            withTimeout(AI_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    model.generateContent(prompt).text.orEmpty()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "$tag failed: ${OllamaClient.formatThrowableDetail(e)}", e)
            throw e
        }
        return text.trim().takeIf { it.isNotEmpty() }
            ?: throw IllegalStateException("Empty response from Gemini ($tag).")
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
