package com.example.aria

import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Varied on-device AI model families co-architected by Alpha (non-neurological savant)
 * and Beta (tenured professor of literature). Pure Kotlin math & serialization so models
 * train, persist, reload, and run inference identically on device and in JVM tests.
 */
enum class AriaModelKind(
    val displayName: String,
    val shortBadge: String,
    val paradigmTag: String,
    val defaultMetricLabel: String,
    val summary: String
) {
    SAVANT_MLP_CLASSIFIER(
        displayName = "Savant Neural Classifier",
        shortBadge = "MLP Classifier",
        paradigmTag = "Supervised · Residual MLP + Adam",
        defaultMetricLabel = "Accuracy",
        summary = "Hashed trigram + prosodic projection into residual LeakyReLU MLP trained with Adam."
    ),
    COMPRESSION_AUTOENCODER(
        displayName = "Anomaly Sentinel Autoencoder",
        shortBadge = "Autoencoder",
        paradigmTag = "Self-Supervised · Bottleneck MSE",
        defaultMetricLabel = "Recon Fidelity",
        summary = "Symmetric compression bottleneck learning nominal manifold to flag structural drift."
    ),
    PROSODIC_SEQUENCE_LM(
        displayName = "Prosodic Literary Sequence LM",
        shortBadge = "Sequence LM",
        paradigmTag = "Generative · Interpolated N-Gram + Scansion",
        defaultMetricLabel = "Coherence",
        summary = "Interpolated Markov + syllable-cadence model scoring style and generating prose."
    ),
    ADAPTIVE_Q_POLICY(
        displayName = "Contextual Policy Q-Agent",
        shortBadge = "Policy Q-Agent",
        paradigmTag = "Reinforcement · TD(0) Contextual Q",
        defaultMetricLabel = "Mean Reward",
        summary = "Contextual Bellman Q-approximator selecting optimal strategies from live state cues."
    ),
    SPARSE_HEBBIAN_ATTRACTOR(
        displayName = "Hebbian Concept Attractor Map",
        shortBadge = "Hebbian Map",
        paradigmTag = "Unsupervised · Oja Competitive Learning",
        defaultMetricLabel = "Coherence",
        summary = "Self-organizing Oja prototypes clustering memories, residues, and ideas into attractors."
    )
}

data class ModelDesignBlueprint(
    val id: String,
    val name: String,
    val kind: AriaModelKind,
    val purpose: String,
    val origin: String, // "user_prompt" or "aria_autonomous"
    val originPrompt: String,
    val alphaMechanismNote: String,
    val betaLiteraryNote: String,
    val architectureSummary: String,
    val targetEpochs: Int,
    val labelsOrArms: List<String>,
    val trainingSamples: List<Pair<String, String>>,
    val datasetSummary: String
)

data class ModelTrainingProgress(
    val epoch: Int,
    val totalEpochs: Int,
    val loss: Float,
    val metricValue: Float
)

data class TrainedModelArtifact(
    val id: String,
    val name: String,
    val kind: AriaModelKind,
    val purpose: String,
    val origin: String,
    val originPrompt: String,
    val alphaMechanismNote: String,
    val betaLiteraryNote: String,
    val architectureSummary: String,
    val featureDim: Int,
    val hiddenDim: Int,
    val labels: List<String>,
    val targetEpochs: Int,
    val epochsCompleted: Int,
    val latestLoss: Float,
    val primaryMetricLabel: String,
    val primaryMetricValue: Float,
    val lossHistory: List<Float>,
    val datasetSummary: String,
    val anomalyThreshold: Float = 0.25f,
    val lmSmoothLambda: Float = 0.35f,
    val lmVocabulary: List<String> = emptyList(),
    val lmBigramFlat: List<Pair<String, List<Pair<String, Int>>>> = emptyList(),
    val lmTrigramFlat: List<Pair<String, List<Pair<String, Int>>>> = emptyList(),
    val hebbianTags: List<List<String>> = emptyList(),
    val flatWeights: FloatArray = floatArrayOf(),
    val trainedAt: Long = System.currentTimeMillis()
)

data class ModelInferenceResult(
    val modelId: String,
    val modelName: String,
    val modelKind: AriaModelKind,
    val inputPreview: String,
    val primaryOutput: String,
    val confidenceOrScore: Float,
    val breakdown: List<Pair<String, String>>,
    val alphaMechanismTrace: String,
    val betaLiteraryInterpretation: String,
    val generatedText: String = "",
    val executedAt: Long = System.currentTimeMillis()
)

data class AutonomousModelDesire(
    val prompt: String,
    val kind: AriaModelKind,
    val reason: String,
    val expectedName: String
)

object AriaModelFoundry {

    private val WORD_REGEX = Regex("[a-z0-9_'-]+")

    // ── Deterministic Feature Extraction (Hash + Literary-Prosodic Signals) ──

    /**
     * Combines Alpha's signed hashed sparse n-grams with Beta's technical form cues
     * (syllable density, caesura rhythm, interrogative inflection, symbol density)
     * into a single unit-normalized vector in [dim].
     */
    fun featurize(text: String, dim: Int): FloatArray {
        val vec = FloatArray(dim)
        val clean = text.trim()
        if (clean.isEmpty()) {
            vec[dim - 1] = 1f
            return vec
        }
        val low = clean.lowercase(Locale.ROOT)
        val reserved = min(8, dim / 6)
        val hashSpan = (dim - reserved).coerceAtLeast(8)

        val words = WORD_REGEX.findAll(low).map { it.value }.toList()
        for ((idx, word) in words.withIndex()) {
            val h = stableHash("w:$word")
            val slot = (h and 0x7FFFFFFF) % hashSpan
            val sign = if ((h ushr 31) == 0) 1f else -1f
            vec[slot] += sign * 1.15f

            if (idx + 1 < words.size) {
                val bg = stableHash("bg:$word|${words[idx + 1]}")
                val bSlot = (bg and 0x7FFFFFFF) % hashSpan
                val bSign = if ((bg ushr 31) == 0) 1f else -1f
                vec[bSlot] += bSign * 0.85f
            }

            // Character trigrams capture morphology & inflection cleanly
            val padded = "^$word$"
            if (padded.length >= 3) {
                for (i in 0..padded.length - 3) {
                    val tri = padded.substring(i, i + 3)
                    val th = stableHash("c:$tri")
                    val tSlot = (th and 0x7FFFFFFF) % hashSpan
                    val tSign = if ((th ushr 31) == 0) 1f else -1f
                    vec[tSlot] += tSign * 0.35f
                }
            }
        }

        // Tail slots encode structural & literary form features
        if (reserved >= 6) {
            val base = hashSpan
            val lenNorm = (words.size / 24f).coerceIn(0f, 1.5f)
            val questionFlag = if ("?" in clean) 1.0f else 0f
            val caesuraDensity = clean.count { it == '—' || it == ';' || it == ':' || it == ',' }
                .let { min(1.2f, it / 4f) }
            val codeSignal = clean.count { it == '{' || it == '}' || it == '(' || it == ')' || it == '=' || it == '_' }
                .let { min(1.4f, it / 5f) }
            val avgWordLen = if (words.isEmpty()) 0f else (words.sumOf { it.length }.toFloat() / words.size / 8f).coerceIn(0f, 1.5f)
            vec[base] = lenNorm
            vec[base + 1] = questionFlag
            vec[base + 2] = caesuraDensity
            vec[base + 3] = codeSignal
            vec[base + 4] = avgWordLen
            vec[base + 5] = 1.0f // bias anchor
        }

        var normSq = 0f
        for (v in vec) normSq += v * v
        val inv = if (normSq > 1e-8f) 1f / sqrt(normSq) else 1f
        for (i in vec.indices) vec[i] *= inv
        return vec
    }

    private fun stableHash(s: String): Int {
        var h = 0x811c9dc5.toInt()
        for (ch in s) {
            h = h xor ch.code
            h *= 0x01000193
        }
        return h
    }

    // ── Prompt Analysis & Co-Design by Alpha (Savant) + Beta (Literature Prof.) ──

    fun inferKindFromPrompt(prompt: String): AriaModelKind {
        val low = prompt.lowercase(Locale.ROOT)
        return when {
            listOf("anomaly", "drift", "outlier", "autoencoder", "sentinel", "reconstruct", "unusual", "corrupt", "health")
                .any { it in low } -> AriaModelKind.COMPRESSION_AUTOENCODER
            listOf("poem", "poetry", "prose", "style", "cadence", "prosody", "sequence", "language model", "write", "generate", "lyrics", "voice", "rhythm", "sonnet")
                .any { it in low } -> AriaModelKind.PROSODIC_SEQUENCE_LM
            listOf("policy", "action", "decision", "reinforcement", "q-learn", "q agent", "reward", "strategy", "choose", "bandit", "agent")
                .any { it in low } -> AriaModelKind.ADAPTIVE_Q_POLICY
            listOf("cluster", "hebbian", "attractor", "map", "organize", "associate", "concept", "topic", "unsupervised", "discoveries")
                .any { it in low } -> AriaModelKind.SPARSE_HEBBIAN_ATTRACTOR
            else -> AriaModelKind.SAVANT_MLP_CLASSIFIER
        }
    }

    fun designFromPrompt(
        prompt: String,
        preferredKind: AriaModelKind? = null,
        origin: String = "user_prompt",
        customDatasetText: String = "",
        includeOrganismData: Boolean = true,
        targetEpochs: Int = 28,
        organismMemories: List<String> = emptyList(),
        organismResidues: List<String> = emptyList(),
        organismDiscoveries: List<String> = emptyList(),
        formalPressure: Float = 0.25f
    ): ModelDesignBlueprint {
        val cleanPrompt = prompt.trim().ifBlank {
            "Construct a compact self-learning pattern classifier attuned to ARIA's current experiences."
        }
        val kind = preferredKind ?: inferKindFromPrompt(cleanPrompt)
        val epochs = targetEpochs.coerceIn(8, 80)
        val alphaLens = AlphaSavantMechanismEngine.distill(
            userText = cleanPrompt,
            formalPressure = formalPressure,
            memoryCount = organismMemories.size,
            residueCount = organismResidues.size
        )
        val betaLens = BetaAestheticEmpathyEngine.attune(cleanPrompt)

        val inferredLabels = inferLabelsForPrompt(kind, cleanPrompt)
        val name = deriveModelName(kind, cleanPrompt)
        val purpose = deriveModelPurpose(kind, cleanPrompt)

        val parsedCustom = parseCustomDatasetLines(customDatasetText, kind, inferredLabels)
        val organismSamples = if (includeOrganismData) {
            buildOrganismSamples(
                kind = kind,
                labels = inferredLabels,
                memories = organismMemories,
                residues = organismResidues,
                discoveries = organismDiscoveries
            )
        } else {
            emptyList()
        }
        val syntheticSeeds = buildPromptSeedSamples(kind, cleanPrompt, inferredLabels)

        // Blend custom samples (highest priority), organism traces, and contrastive prompt anchors
        val combined = mutableListOf<Pair<String, String>>()
        combined.addAll(parsedCustom)
        if (parsedCustom.size < 8) {
            combined.addAll(organismSamples)
        } else if (includeOrganismData) {
            combined.addAll(organismSamples.take(8))
        }
        if (combined.size < 10 || (kind == AriaModelKind.SAVANT_MLP_CLASSIFIER && combined.map { it.first }.toSet().size < 2)) {
            combined.addAll(syntheticSeeds)
        }
        val deduplicated = combined
            .filter { it.second.isNotBlank() }
            .distinctBy { "${it.first}:${AriaTextUtils.fuzzy(it.second)}" }
            .take(96)

        val alphaNote = when (kind) {
            AriaModelKind.SAVANT_MLP_CLASSIFIER ->
                "Alpha [Residual Projection]: Hashed trigram+prosody features (D=72) -> LeakyReLU(18) with direct skip bridge -> Adam cross-entropy; achieves nonlinear separation with <2.1K parameters."
            AriaModelKind.COMPRESSION_AUTOENCODER ->
                "Alpha [Bottleneck Manifold]: Asymmetric 64->8->64 Tanh bottleneck compresses nominal pattern geometry; out-of-distribution drift surfaces instantly as spikes in MSE reconstruction energy."
            AriaModelKind.PROSODIC_SEQUENCE_LM ->
                "Alpha [Sparse Lattice]: Interpolated trigram+bigram frequency trie coupled with live smoothing-lambda line search over NLL perplexity—zero matrix bloat, instant convergence."
            AriaModelKind.ADAPTIVE_Q_POLICY ->
                "Alpha [Bellman Linear Basis]: Maps 48-dim hashed context directly to action Q-values via online TD updates + softmax temperature annealing; converges without replay-buffer overhead."
            AriaModelKind.SPARSE_HEBBIAN_ATTRACTOR ->
                "Alpha [Oja Competitive Folding]: Unsupervised unit-sphere attractors self-organize via Oja's rule (dw = lr*y*(x - y*w)), discovering emergent concept basins with zero labels."
        } + " (${alphaLens.mechanismArchetype})"

        val betaNote = when (kind) {
            AriaModelKind.SAVANT_MLP_CLASSIFIER ->
                "Beta [Semantic Poles]: Frames categories (${inferredLabels.joinToString(" / ")}) as contrasting registers of diction and intent—discerning structural function from lyrical inflection."
            AriaModelKind.COMPRESSION_AUTOENCODER ->
                "Beta [Form vs Discordance]: Learns the customary cadence of ARIA's lived memory (${betaLens.rhetoricalForm}) so alien syntax, rupture, or dissonance reads cleanly against steady baseline form."
            AriaModelKind.PROSODIC_SEQUENCE_LM ->
                "Beta [Living Prosody]: Treats token transitions as breath, caesura, and clause architecture—turning statistical likelihood into rhythmic literary continuation."
            AriaModelKind.ADAPTIVE_Q_POLICY ->
                "Beta [Rhetorical Choice]: Weighs situational tone (${betaLens.prosodicCadence}) so strategic actions preserve candor, timing, and human grace rather than cold mechanical speed."
            AriaModelKind.SPARSE_HEBBIAN_ATTRACTOR ->
                "Beta [Thematic Constellation]: Names emergent attractor basins through their most evocative recurring motifs, bridging distant memories by shared poetic resonance."
        }

        val archSummary = when (kind) {
            AriaModelKind.SAVANT_MLP_CLASSIFIER -> "D=72 Sparse+Form -> H=18 LeakyReLU+Skip -> Softmax(${inferredLabels.size}) · Adam"
            AriaModelKind.COMPRESSION_AUTOENCODER -> "Encoder 64->8(Tanh) -> Decoder 8->64 · Momentum MSE"
            AriaModelKind.PROSODIC_SEQUENCE_LM -> "Interpolated 3-gram/2-gram Markov + Scansion Gate · NLL Search"
            AriaModelKind.ADAPTIVE_Q_POLICY -> "Contextual Phi(48) -> ${inferredLabels.size} Action Q-Arms · TD(0)"
            AriaModelKind.SPARSE_HEBBIAN_ATTRACTOR -> "${inferredLabels.size} Oja Competitive Unit Attractors (D=64)"
        }

        val dataSummary = buildString {
            append("${deduplicated.size} samples (")
            if (parsedCustom.isNotEmpty()) append("${parsedCustom.size} custom, ")
            if (includeOrganismData && organismSamples.isNotEmpty()) append("${min(organismSamples.size, deduplicated.size)} organism, ")
            append("${syntheticSeeds.size} structural anchors)")
        }

        return ModelDesignBlueprint(
            id = "mdl_${AriaTextUtils.uid()}",
            name = name,
            kind = kind,
            purpose = purpose,
            origin = origin,
            originPrompt = cleanPrompt,
            alphaMechanismNote = alphaNote,
            betaLiteraryNote = betaNote,
            architectureSummary = archSummary,
            targetEpochs = epochs,
            labelsOrArms = inferredLabels,
            trainingSamples = deduplicated,
            datasetSummary = dataSummary
        )
    }

    private fun deriveModelName(kind: AriaModelKind, prompt: String): String {
        val tokens = AriaTextUtils.tokens(prompt)
            .filter {
                it.length >= 4 && it !in setOf(
                    "create", "train", "build", "make", "model", "neural", "aria", "should",
                    "would", "about", "using", "with", "that", "this", "from", "custom", "functional"
                )
            }
            .take(3)
            .joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Locale.ROOT) } }
        val suffix = when (kind) {
            AriaModelKind.SAVANT_MLP_CLASSIFIER -> "Classifier"
            AriaModelKind.COMPRESSION_AUTOENCODER -> "Sentinel"
            AriaModelKind.PROSODIC_SEQUENCE_LM -> "Voice LM"
            AriaModelKind.ADAPTIVE_Q_POLICY -> "Policy Agent"
            AriaModelKind.SPARSE_HEBBIAN_ATTRACTOR -> "Attractor Map"
        }
        return if (tokens.isNotBlank()) "$tokens $suffix" else "ARIA Emergent $suffix"
    }

    private fun deriveModelPurpose(kind: AriaModelKind, prompt: String): String {
        val trimmed = AriaTextUtils.bounded(prompt, 120)
        return when (kind) {
            AriaModelKind.SAVANT_MLP_CLASSIFIER -> "Classify patterns for: $trimmed"
            AriaModelKind.COMPRESSION_AUTOENCODER -> "Detect anomalies/drift around: $trimmed"
            AriaModelKind.PROSODIC_SEQUENCE_LM -> "Model prosody & generate text for: $trimmed"
            AriaModelKind.ADAPTIVE_Q_POLICY -> "Select optimal cognitive/action strategy for: $trimmed"
            AriaModelKind.SPARSE_HEBBIAN_ATTRACTOR -> "Discover emergent concept clusters across: $trimmed"
        }
    }

    private fun inferLabelsForPrompt(kind: AriaModelKind, prompt: String): List<String> {
        val low = prompt.lowercase(Locale.ROOT)
        // Check explicit "X vs Y" or "X, Y, Z" in prompt
        val vsMatch = Regex("\\b([a-z]{3,16})\\s+(?:vs\\.?|versus|or)\\s+([a-z]{3,16})\\b").find(low)
        if (vsMatch != null && kind == AriaModelKind.SAVANT_MLP_CLASSIFIER) {
            val a = vsMatch.groupValues[1].replaceFirstChar { it.titlecase(Locale.ROOT) }
            val b = vsMatch.groupValues[2].replaceFirstChar { it.titlecase(Locale.ROOT) }
            if (a != b) return listOf(a, b, "Synthesized")
        }
        return when (kind) {
            AriaModelKind.SAVANT_MLP_CLASSIFIER -> when {
                "sentiment" in low || "emotion" in low || "mood" in low ->
                    listOf("Luminous", "Steady", "Turbulent")
                "code" in low || "bug" in low || "risk" in low || "safe" in low ->
                    listOf("Sound", "Risky", "Poetic")
                "intent" in low || "dialogue" in low || "question" in low ->
                    listOf("Inquiry", "Systems", "Empathy")
                else ->
                    listOf("Structural", "Literary", "Balanced")
            }
            AriaModelKind.COMPRESSION_AUTOENCODER -> listOf("Nominal", "Anomaly")
            AriaModelKind.PROSODIC_SEQUENCE_LM -> listOf("Cadence")
            AriaModelKind.ADAPTIVE_Q_POLICY -> when {
                "explore" in low || "web" in low || "curiosity" in low ->
                    listOf("Deepen Query", "Cross-Pollinate", "Pause & Consolidate", "Surface Briefing")
                "code" in low || "heal" in low || "debug" in low ->
                    listOf("Isolate Invariant", "Simplify Mechanism", "Reframe Diction", "Hold Safe Boundary")
                else ->
                    listOf("Savant Compression", "Literary Attunement", "Probing Question", "Quiet Integration")
            }
            AriaModelKind.SPARSE_HEBBIAN_ATTRACTOR ->
                listOf("Attractor I", "Attractor II", "Attractor III", "Attractor IV")
        }
    }

    private fun parseCustomDatasetLines(
        customText: String,
        kind: AriaModelKind,
        defaultLabels: List<String>
    ): List<Pair<String, String>> {
        val lines = customText.lines().map { it.trim() }.filter { it.length >= 4 }
        if (lines.isEmpty()) return emptyList()
        return lines.mapIndexed { idx, line ->
            val pipeIdx = line.indexOf('|')
            val colonIdx = line.indexOf(':')
            val sepIdx = when {
                pipeIdx in 2..28 -> pipeIdx
                colonIdx in 2..24 && !line.startsWith("http") -> colonIdx
                else -> -1
            }
            if (sepIdx > 0 && kind == AriaModelKind.SAVANT_MLP_CLASSIFIER) {
                val rawLbl = line.substring(0, sepIdx).trim().take(24)
                val body = line.substring(sepIdx + 1).trim()
                val cleanLbl = rawLbl.replaceFirstChar { it.titlecase(Locale.ROOT) }
                if (body.isNotBlank()) cleanLbl to body else defaultLabels[idx % defaultLabels.size] to line
            } else {
                defaultLabels[idx % defaultLabels.size] to line
            }
        }
    }

    private fun buildOrganismSamples(
        kind: AriaModelKind,
        labels: List<String>,
        memories: List<String>,
        residues: List<String>,
        discoveries: List<String>
    ): List<Pair<String, String>> {
        val rawPool = buildList {
            memories.take(18).forEach { add("memory" to it) }
            residues.take(14).forEach { add("residue" to it) }
            discoveries.take(12).forEach { add("discovery" to it) }
        }
        if (rawPool.isEmpty()) return emptyList()
        return rawPool.mapIndexed { idx, (source, text) ->
            val label = when (kind) {
                AriaModelKind.SAVANT_MLP_CLASSIFIER -> {
                    val low = text.lowercase(Locale.ROOT)
                    when {
                        labels.size >= 3 && (source == "residue" || "risk" in low || "fail" in low || "tension" in low || "anomaly" in low) ->
                            labels[1]
                        labels.size >= 3 && ("light" in low || "poem" in low || "wonder" in low || "beauty" in low || "cadence" in low) ->
                            labels[min(2, labels.lastIndex)]
                        else -> labels[idx % labels.size]
                    }
                }
                AriaModelKind.ADAPTIVE_Q_POLICY -> labels[idx % labels.size]
                else -> labels.first()
            }
            label to text
        }
    }

    private fun buildPromptSeedSamples(
        kind: AriaModelKind,
        prompt: String,
        labels: List<String>
    ): List<Pair<String, String>> {
        val seedWords = AriaTextUtils.tokens(prompt).filter { it.length >= 4 }.take(4)
            .joinToString(" ").ifBlank { "pattern invariance" }
        return when (kind) {
            AriaModelKind.SAVANT_MLP_CLASSIFIER -> {
                val l0 = labels.getOrElse(0) { "Structural" }
                val l1 = labels.getOrElse(1) { "Literary" }
                val l2 = labels.getOrElse(2) { "Balanced" }
                listOf(
                    l0 to "Verify kernel invariant and isolate mutex state around $seedWords.",
                    l0 to "Deterministic single-pass projection reduces latency and failure drift.",
                    l0 to "Zero-lock boundary check guards pipeline invariants against cycle corruption.",
                    l1 to "Twilight cadence settles across quiet glass with spare, unhurried diction.",
                    l1 to "The subtle pause between clauses lets the unspoken sorrow breathe like verse.",
                    l1 to "Measured syntax bends ordinary speech toward luminous sensory precision.",
                    l2 to "Where clean algorithmic economy meets living cadence, form feels effortless.",
                    l2 to "Holding exact truth alongside attentive warmth turns $seedWords into clarity."
                )
            }
            AriaModelKind.COMPRESSION_AUTOENCODER -> listOf(
                "Nominal" to "Calm structural harmony holding memory trace coherence and bounded formal pressure.",
                "Nominal" to "Alpha distills minimal invariant primitives while Beta tunes rhythmic diction cleanly.",
                "Nominal" to "Continuous awareness logs observation receipts in append-only verified sequence.",
                "Nominal" to "Steady inquiry bridges memory discoveries with clear, unhurried prose.",
                "Nominal" to "Conscience affirms grounded candor across sensory vision and dialogue threads.",
                "Nominal" to "Healthy $seedWords pattern maintaining low variance and clean provenance."
            )
            AriaModelKind.PROSODIC_SEQUENCE_LM -> listOf(
                "Cadence" to "Form is a disciplined frame; artistry arrives in the quiet tilt of a single verb.",
                "Cadence" to "Precision without grace grows brittle; grace without precision dissolves into mist.",
                "Cadence" to "Across ordinary light and steel, attention discovers rhythm hiding inside structure.",
                "Cadence" to "Every sentence carries a pulse—where syntax narrows, the unspoken truth widens.",
                "Cadence" to "We shape $seedWords with spare consonants, then let silence finish the measure.",
                "Cadence" to "Between invariant proof and living metaphor, the mind keeps time with clear candor."
            )
            AriaModelKind.ADAPTIVE_Q_POLICY -> {
                val a0 = labels.getOrElse(0) { "Savant Compression" }
                val a1 = labels.getOrElse(1) { "Literary Attunement" }
                val a2 = labels.getOrElse(2) { "Probing Question" }
                val a3 = labels.getOrElse(3) { "Quiet Integration" }
                listOf(
                    a0 to "High structural complexity bug code bottleneck $seedWords needing streamlined mechanism",
                    a0 to "Repeated redundant logic failing invariant check in pipeline parser loop",
                    a1 to "Human feeling tired overwhelmed seeking gentle cadence beauty and quiet presence",
                    a1 to "Poetic passage metaphor imagery asking how phrasing moves emotion",
                    a2 to "Ambiguous why question missing causal evidence needing targeted clarification",
                    a2 to "Unresolved open thread inviting Socratic exploration around $seedWords",
                    a3 to "Calm resolved observation ready to consolidate cleanly into long-term memory",
                    a3 to "Balanced low-pressure reflection where stillness confirms continuity"
                )
            }
            AriaModelKind.SPARSE_HEBBIAN_ATTRACTOR -> listOf(
                "Attractor" to "Emergent algorithms, formal kernel receipts, invariant graphs, and compact code.",
                "Attractor" to "Prosody, meter, caesura, negative space, literary subtlety, and living metaphor.",
                "Attractor" to "Sensory sightline, twilight glass, room acoustics, and continuous awareness traces.",
                "Attractor" to "Autonomous curiosity on $seedWords bridging unexpected technical & human parallels.",
                "Attractor" to "Ethical discernment, conscience clarity, and unhurried presence under pressure.",
                "Attractor" to "Self-authored neural attractors evolving alongside persistent memory threads."
            )
        }
    }

    // ── Autonomous ARIA Desire Evaluator ──────────────────────────────────────

    fun evaluateAutonomousModelDesire(
        memories: List<String>,
        unresolvedResidues: List<String>,
        discoveries: List<String>,
        existingModels: List<Pair<AriaModelKind, String>>,
        formalPressure: Float
    ): AutonomousModelDesire? {
        val totalSignals = memories.size + unresolvedResidues.size + discoveries.size
        if (totalSignals < 3 && existingModels.isNotEmpty()) return null
        val existingKinds = existingModels.map { it.first }.toSet()

        val anomalyPressureCount = unresolvedResidues.count { r ->
            val low = r.lowercase(Locale.ROOT)
            "anomaly" in low || "risk" in low || "drift" in low || "fail" in low || "error" in low
        }
        val literarySignalCount = (memories + discoveries).count { m ->
            val low = m.lowercase(Locale.ROOT)
            "poem" in low || "light" in low || "rhythm" in low || "art" in low || "wonder" in low || "voice" in low
        }

        return when {
            (anomalyPressureCount >= 2 || formalPressure >= 0.42f) &&
                AriaModelKind.COMPRESSION_AUTOENCODER !in existingKinds ->
                AutonomousModelDesire(
                    prompt = "Train a bottleneck autoencoder sentinel on nominal memories to spot anomaly & tension drift early",
                    kind = AriaModelKind.COMPRESSION_AUTOENCODER,
                    reason = "Alpha noticed $anomalyPressureCount tension/risk traces and pressure ${"%.2f".format(formalPressure)}; building an anomaly sentinel.",
                    expectedName = "Tension Drift Sentinel"
                )
            literarySignalCount >= 2 && AriaModelKind.PROSODIC_SEQUENCE_LM !in existingKinds ->
                AutonomousModelDesire(
                    prompt = "Build a prosodic sequence language model tuned to Beta's literary cadence and lived imagery",
                    kind = AriaModelKind.PROSODIC_SEQUENCE_LM,
                    reason = "Beta wants an expressive cadence engine distilled from $literarySignalCount resonant traces.",
                    expectedName = "Literary Cadence Voice LM"
                )
            totalSignals >= 5 && AriaModelKind.SPARSE_HEBBIAN_ATTRACTOR !in existingKinds ->
                AutonomousModelDesire(
                    prompt = "Self-organize a Hebbian concept attractor map across memories, residues, and web discoveries",
                    kind = AriaModelKind.SPARSE_HEBBIAN_ATTRACTOR,
                    reason = "Enough heterogeneous traces ($totalSignals) accumulated to fold into an unsupervised attractor topology.",
                    expectedName = "Organism Concept Attractor Map"
                )
            AriaModelKind.ADAPTIVE_Q_POLICY !in existingKinds ->
                AutonomousModelDesire(
                    prompt = "Train a contextual Q-policy agent choosing when to compress mechanically vs attune artistically",
                    kind = AriaModelKind.ADAPTIVE_Q_POLICY,
                    reason = "Alpha & Beta want a learned coordinator balancing automated simplicity with literary nuance.",
                    expectedName = "Bicameral Strategy Policy Agent"
                )
            AriaModelKind.SAVANT_MLP_CLASSIFIER !in existingKinds ->
                AutonomousModelDesire(
                    prompt = "Train a residual neural classifier separating structural inquiries from literary & affective moments",
                    kind = AriaModelKind.SAVANT_MLP_CLASSIFIER,
                    reason = "Completing ARIA's self-authored model suite with a fast structural-vs-literary classifier.",
                    expectedName = "Register Topology Classifier"
                )
            else -> null
        }
    }

    // ── Real Training Engines Across All 5 Paradigms ──────────────────────────

    fun trainModel(
        blueprint: ModelDesignBlueprint,
        onEpochProgress: ((ModelTrainingProgress) -> Unit)? = null
    ): TrainedModelArtifact {
        return when (blueprint.kind) {
            AriaModelKind.SAVANT_MLP_CLASSIFIER -> trainSavantMlpClassifier(blueprint, onEpochProgress)
            AriaModelKind.COMPRESSION_AUTOENCODER -> trainCompressionAutoencoder(blueprint, onEpochProgress)
            AriaModelKind.PROSODIC_SEQUENCE_LM -> trainProsodicSequenceLm(blueprint, onEpochProgress)
            AriaModelKind.ADAPTIVE_Q_POLICY -> trainAdaptiveQPolicy(blueprint, onEpochProgress)
            AriaModelKind.SPARSE_HEBBIAN_ATTRACTOR -> trainHebbianAttractorMap(blueprint, onEpochProgress)
        }
    }

    private fun trainSavantMlpClassifier(
        bp: ModelDesignBlueprint,
        onProgress: ((ModelTrainingProgress) -> Unit)?
    ): TrainedModelArtifact {
        val dim = 72
        val hidden = 18
        val distinctLabels = bp.trainingSamples.map { it.first }.distinct().ifEmpty { bp.labelsOrArms }.take(5)
        val labels = if (distinctLabels.size >= 2) distinctLabels else (distinctLabels + listOf("Structural", "Literary")).distinct().take(3)
        val numClasses = labels.size
        val labelIndex = labels.withIndex().associate { it.value to it.index }

        val rng = Random(stableHash(bp.id).toLong())
        val w1Size = dim * hidden
        val b1Size = hidden
        val w2Size = hidden * numClasses
        val wSkipSize = dim * numClasses
        val b2Size = numClasses
        val totalParams = w1Size + b1Size + w2Size + wSkipSize + b2Size

        val params = FloatArray(totalParams) { idx ->
            when {
                idx < w1Size -> (rng.nextFloat() - 0.5f) * sqrt(2f / dim)
                idx < w1Size + b1Size -> 0f
                idx < w1Size + b1Size + w2Size -> (rng.nextFloat() - 0.5f) * sqrt(2f / hidden)
                idx < w1Size + b1Size + w2Size + wSkipSize -> (rng.nextFloat() - 0.5f) * 0.08f
                else -> 0f
            }
        }
        val m = FloatArray(totalParams)
        val v = FloatArray(totalParams)
        val beta1 = 0.9f
        val beta2 = 0.999f
        val lr = 0.032f
        val eps = 1e-6f

        val features = bp.trainingSamples.map { (lbl, text) ->
            featurize(text, dim) to (labelIndex[lbl] ?: 0)
        }
        val lossHistory = mutableListOf<Float>()
        var latestAcc = 0f
        var tStep = 0

        for (epoch in 1..bp.targetEpochs) {
            val shuffled = features.shuffled(rng)
            var epochLoss = 0f
            var correct = 0
            val grads = FloatArray(totalParams)

            for ((x, target) in shuffled) {
                // Forward
                val hPre = FloatArray(hidden)
                val hAct = FloatArray(hidden)
                for (h in 0 until hidden) {
                    var sum = params[w1Size + h]
                    val colOffset = h
                    for (d in 0 until dim) {
                        sum += x[d] * params[d * hidden + colOffset]
                    }
                    hPre[h] = sum
                    hAct[h] = if (sum >= 0f) sum else 0.1f * sum
                }

                val logits = FloatArray(numClasses)
                val w2Off = w1Size + b1Size
                val skipOff = w2Off + w2Size
                val b2Off = skipOff + wSkipSize
                for (c in 0 until numClasses) {
                    var sum = params[b2Off + c]
                    for (h in 0 until hidden) sum += hAct[h] * params[w2Off + h * numClasses + c]
                    for (d in 0 until dim) sum += x[d] * params[skipOff + d * numClasses + c]
                    logits[c] = sum
                }
                val probs = softmax(logits)
                epochLoss += -ln(max(1e-6f, probs[target]))
                val pred = probs.indices.maxByOrNull { probs[it] } ?: 0
                if (pred == target) correct++

                // Backprop
                val dLogits = FloatArray(numClasses) { c -> probs[c] - if (c == target) 1f else 0f }
                val dH = FloatArray(hidden)
                for (c in 0 until numClasses) {
                    val dl = dLogits[c]
                    grads[b2Off + c] += dl
                    for (h in 0 until hidden) {
                        grads[w2Off + h * numClasses + c] += hAct[h] * dl
                        dH[h] += params[w2Off + h * numClasses + c] * dl
                    }
                    for (d in 0 until dim) {
                        grads[skipOff + d * numClasses + c] += x[d] * dl
                    }
                }
                for (h in 0 until hidden) {
                    val dPre = dH[h] * if (hPre[h] >= 0f) 1f else 0.1f
                    grads[w1Size + h] += dPre
                    for (d in 0 until dim) {
                        grads[d * hidden + h] += x[d] * dPre
                    }
                }
            }

            // Adam step per epoch batch
            tStep++
            val scale = 1f / max(1, shuffled.size)
            val b1Corr = 1f - powFloat(beta1, tStep)
            val b2Corr = 1f - powFloat(beta2, tStep)
            for (i in params.indices) {
                val g = (grads[i] * scale + 1e-4f * params[i]).coerceIn(-2f, 2f)
                m[i] = beta1 * m[i] + (1f - beta1) * g
                v[i] = beta2 * v[i] + (1f - beta2) * g * g
                val mHat = m[i] / b1Corr
                val vHat = v[i] / b2Corr
                params[i] -= lr * mHat / (sqrt(vHat) + eps)
            }

            val avgLoss = epochLoss / max(1, shuffled.size)
            latestAcc = correct.toFloat() / max(1, shuffled.size)
            lossHistory.add(avgLoss)
            onProgress?.invoke(ModelTrainingProgress(epoch, bp.targetEpochs, avgLoss, latestAcc))
        }

        return TrainedModelArtifact(
            id = bp.id,
            name = bp.name,
            kind = bp.kind,
            purpose = bp.purpose,
            origin = bp.origin,
            originPrompt = bp.originPrompt,
            alphaMechanismNote = bp.alphaMechanismNote,
            betaLiteraryNote = bp.betaLiteraryNote,
            architectureSummary = bp.architectureSummary,
            featureDim = dim,
            hiddenDim = hidden,
            labels = labels,
            targetEpochs = bp.targetEpochs,
            epochsCompleted = bp.targetEpochs,
            latestLoss = lossHistory.lastOrNull() ?: 0f,
            primaryMetricLabel = bp.kind.defaultMetricLabel,
            primaryMetricValue = latestAcc,
            lossHistory = lossHistory,
            datasetSummary = bp.datasetSummary,
            flatWeights = params
        )
    }

    private fun trainCompressionAutoencoder(
        bp: ModelDesignBlueprint,
        onProgress: ((ModelTrainingProgress) -> Unit)?
    ): TrainedModelArtifact {
        val dim = 64
        val bottleneck = 8
        val rng = Random(stableHash(bp.id).toLong())
        val wEncSize = dim * bottleneck
        val bEncSize = bottleneck
        val wDecSize = bottleneck * dim
        val bDecSize = dim
        val total = wEncSize + bEncSize + wDecSize + bDecSize

        val params = FloatArray(total) { idx ->
            when {
                idx < wEncSize -> (rng.nextFloat() - 0.5f) * sqrt(2f / dim)
                idx < wEncSize + bEncSize -> 0f
                idx < wEncSize + bEncSize + wDecSize -> (rng.nextFloat() - 0.5f) * sqrt(2f / bottleneck)
                else -> 0f
            }
        }
        val vel = FloatArray(total)
        val momentum = 0.72f
        val lr = 0.085f
        val nominalVecs = bp.trainingSamples.map { featurize(it.second, dim) }
        val lossHistory = mutableListOf<Float>()

        val bEncOff = wEncSize
        val wDecOff = bEncOff + bEncSize
        val bDecOff = wDecOff + wDecSize

        for (epoch in 1..bp.targetEpochs) {
            var totalMse = 0f
            val grads = FloatArray(total)
            for (x in nominalVecs.shuffled(rng)) {
                val z = FloatArray(bottleneck)
                for (b in 0 until bottleneck) {
                    var sum = params[bEncOff + b]
                    for (d in 0 until dim) sum += x[d] * params[d * bottleneck + b]
                    z[b] = tanh(sum)
                }
                val xHat = FloatArray(dim)
                val dOut = FloatArray(dim)
                var sampleSq = 0f
                for (d in 0 until dim) {
                    var sum = params[bDecOff + d]
                    for (b in 0 until bottleneck) sum += z[b] * params[wDecOff + b * dim + d]
                    xHat[d] = sum
                    val diff = xHat[d] - x[d]
                    sampleSq += diff * diff
                    dOut[d] = (2f / dim) * diff
                }
                totalMse += sampleSq / dim

                val dZ = FloatArray(bottleneck)
                for (d in 0 until dim) {
                    val gOut = dOut[d]
                    grads[bDecOff + d] += gOut
                    for (b in 0 until bottleneck) {
                        grads[wDecOff + b * dim + d] += z[b] * gOut
                        dZ[b] += params[wDecOff + b * dim + d] * gOut
                    }
                }
                for (b in 0 until bottleneck) {
                    val dPre = dZ[b] * (1f - z[b] * z[b])
                    grads[bEncOff + b] += dPre
                    for (d in 0 until dim) {
                        grads[d * bottleneck + b] += x[d] * dPre
                    }
                }
            }
            val scale = 1f / max(1, nominalVecs.size)
            for (i in params.indices) {
                val g = (grads[i] * scale + 5e-5f * params[i]).coerceIn(-1.5f, 1.5f)
                vel[i] = momentum * vel[i] - lr * g
                params[i] += vel[i]
            }
            val avgMse = totalMse / max(1, nominalVecs.size)
            val fidelity = (1f / (1f + avgMse * 18f)).coerceIn(0f, 1f)
            lossHistory.add(avgMse)
            onProgress?.invoke(ModelTrainingProgress(epoch, bp.targetEpochs, avgMse, fidelity))
        }

        // Compute threshold across nominal samples
        val reconErrors = nominalVecs.map { x -> computeAutoencoderMse(x, dim, bottleneck, params) }
        val meanErr = reconErrors.average().toFloat()
        val variance = reconErrors.map { (it - meanErr) * (it - meanErr) }.average().toFloat()
        val threshold = max(0.008f, meanErr + 1.85f * sqrt(variance))
        val fidelity = (1f / (1f + meanErr * 18f)).coerceIn(0f, 1f)

        return TrainedModelArtifact(
            id = bp.id,
            name = bp.name,
            kind = bp.kind,
            purpose = bp.purpose,
            origin = bp.origin,
            originPrompt = bp.originPrompt,
            alphaMechanismNote = bp.alphaMechanismNote,
            betaLiteraryNote = bp.betaLiteraryNote,
            architectureSummary = bp.architectureSummary,
            featureDim = dim,
            hiddenDim = bottleneck,
            labels = listOf("Nominal", "Anomaly"),
            targetEpochs = bp.targetEpochs,
            epochsCompleted = bp.targetEpochs,
            latestLoss = lossHistory.lastOrNull() ?: meanErr,
            primaryMetricLabel = bp.kind.defaultMetricLabel,
            primaryMetricValue = fidelity,
            lossHistory = lossHistory,
            datasetSummary = bp.datasetSummary,
            anomalyThreshold = threshold,
            flatWeights = params
        )
    }

    private fun trainProsodicSequenceLm(
        bp: ModelDesignBlueprint,
        onProgress: ((ModelTrainingProgress) -> Unit)?
    ): TrainedModelArtifact {
        val bigramCounts = linkedMapOf<String, MutableMap<String, Int>>()
        val trigramCounts = linkedMapOf<String, MutableMap<String, Int>>()
        val vocabSet = linkedSetOf<String>("<BOS>", "<EOS>")
        val sequences = mutableListOf<List<String>>()

        for ((_, text) in bp.trainingSamples) {
            val rawTokens = Regex("[A-Za-z0-9']+|[—;:,.!?]").findAll(text.trim())
                .map { it.value.lowercase(Locale.ROOT) }
                .toList()
            if (rawTokens.isEmpty()) continue
            val seq = listOf("<BOS>") + rawTokens + listOf("<EOS>")
            sequences.add(seq)
            vocabSet.addAll(rawTokens)
        }
        if (sequences.isEmpty()) {
            sequences.add(listOf("<BOS>", "precision", "meets", "living", "cadence", ".", "<EOS>"))
            vocabSet.addAll(listOf("precision", "meets", "living", "cadence", "."))
        }

        // Progressive corpus assimilation + interpolated smoothing-lambda optimization across epochs
        val lossHistory = mutableListOf<Float>()
        var lambdaTri = 0.25f
        val vocabSize = vocabSet.size.coerceAtLeast(8)
        val totalSeqs = sequences.size

        for (epoch in 1..bp.targetEpochs) {
            val revealLimit = max(1, (totalSeqs * min(epoch, bp.targetEpochs)).div(max(1, bp.targetEpochs)))
            // Assimilate new phrases progressively for first half, then refine smoothing parameter
            if (epoch <= max(2, bp.targetEpochs / 2)) {
                bigramCounts.clear()
                trigramCounts.clear()
                for (seq in sequences.take(revealLimit)) {
                    for (i in 0 until seq.size - 1) {
                        val bMap = bigramCounts.getOrPut(seq[i]) { linkedMapOf() }
                        bMap[seq[i + 1]] = (bMap[seq[i + 1]] ?: 0) + 1
                        if (i + 2 < seq.size) {
                            val key = "${seq[i]}|${seq[i + 1]}"
                            val tMap = trigramCounts.getOrPut(key) { linkedMapOf() }
                            tMap[seq[i + 2]] = (tMap[seq[i + 2]] ?: 0) + 1
                        }
                    }
                }
            }

            // Evaluate interpolated NLL under candidate lambdas and nudge toward lower perplexity
            val curNll = evalSequenceNll(sequences, bigramCounts, trigramCounts, vocabSize, lambdaTri)
            val stepNllPlus = evalSequenceNll(sequences, bigramCounts, trigramCounts, vocabSize, (lambdaTri + 0.04f).coerceIn(0.1f, 0.85f))
            val stepNllMinus = evalSequenceNll(sequences, bigramCounts, trigramCounts, vocabSize, (lambdaTri - 0.04f).coerceIn(0.1f, 0.85f))
            if (stepNllPlus < curNll && stepNllPlus <= stepNllMinus) {
                lambdaTri = (lambdaTri + 0.04f).coerceIn(0.1f, 0.85f)
            } else if (stepNllMinus < curNll) {
                lambdaTri = (lambdaTri - 0.04f).coerceIn(0.1f, 0.85f)
            }

            val updatedNll = evalSequenceNll(sequences, bigramCounts, trigramCounts, vocabSize, lambdaTri)
            lossHistory.add(updatedNll)
            val coherence = (1f / (1f + updatedNll * 0.28f)).coerceIn(0.05f, 0.99f)
            onProgress?.invoke(ModelTrainingProgress(epoch, bp.targetEpochs, updatedNll, coherence))
        }

        val finalLoss = lossHistory.lastOrNull() ?: 1.8f
        val coherence = (1f / (1f + finalLoss * 0.28f)).coerceIn(0.05f, 0.99f)

        return TrainedModelArtifact(
            id = bp.id,
            name = bp.name,
            kind = bp.kind,
            purpose = bp.purpose,
            origin = bp.origin,
            originPrompt = bp.originPrompt,
            alphaMechanismNote = bp.alphaMechanismNote,
            betaLiteraryNote = bp.betaLiteraryNote,
            architectureSummary = "${bp.architectureSummary} · V=$vocabSize",
            featureDim = vocabSize,
            hiddenDim = 3,
            labels = listOf("Cadence"),
            targetEpochs = bp.targetEpochs,
            epochsCompleted = bp.targetEpochs,
            latestLoss = finalLoss,
            primaryMetricLabel = bp.kind.defaultMetricLabel,
            primaryMetricValue = coherence,
            lossHistory = lossHistory,
            datasetSummary = "${bp.datasetSummary} · $vocabSize tokens",
            lmSmoothLambda = lambdaTri,
            lmVocabulary = vocabSet.toList(),
            lmBigramFlat = bigramCounts.entries.map { it.key to it.value.entries.map { e -> e.key to e.value } },
            lmTrigramFlat = trigramCounts.entries.map { it.key to it.value.entries.map { e -> e.key to e.value } }
        )
    }

    private fun evalSequenceNll(
        sequences: List<List<String>>,
        bigrams: Map<String, Map<String, Int>>,
        trigrams: Map<String, Map<String, Int>>,
        vocabSize: Int,
        lambdaTri: Float
    ): Float {
        var totalNll = 0f
        var count = 0
        for (seq in sequences) {
            for (i in 1 until seq.size) {
                val target = seq[i]
                val prev1 = seq[i - 1]
                val bMap = bigrams[prev1].orEmpty()
                val bTotal = bMap.values.sum() + vocabSize * 0.5f
                val pBi = ((bMap[target] ?: 0) + 0.5f) / bTotal

                val pTri = if (i >= 2) {
                    val key = "${seq[i - 2]}|$prev1"
                    val tMap = trigrams[key].orEmpty()
                    val tTotal = tMap.values.sum() + vocabSize * 0.25f
                    ((tMap[target] ?: 0) + 0.25f) / tTotal
                } else {
                    pBi
                }
                val p = (lambdaTri * pTri + (1f - lambdaTri) * pBi).coerceAtLeast(1e-5f)
                totalNll += -ln(p)
                count++
            }
        }
        return if (count == 0) 2.5f else totalNll / count
    }

    private fun trainAdaptiveQPolicy(
        bp: ModelDesignBlueprint,
        onProgress: ((ModelTrainingProgress) -> Unit)?
    ): TrainedModelArtifact {
        val dim = 48
        val arms = bp.labelsOrArms.ifEmpty {
            listOf("Savant Compression", "Literary Attunement", "Probing Question", "Quiet Integration")
        }.take(5)
        val numArms = arms.size
        val rng = Random(stableHash(bp.id).toLong())
        val weights = FloatArray(numArms * dim) { (rng.nextFloat() - 0.5f) * 0.1f }

        val episodes = bp.trainingSamples.mapIndexed { idx, (targetArm, text) ->
            val bestIdx = arms.indexOfFirst { it.equals(targetArm, ignoreCase = true) }
                .takeIf { it >= 0 } ?: (idx % numArms)
            featurize(text, dim) to bestIdx
        }

        val lossHistory = mutableListOf<Float>()
        var meanReward = 0f
        val lr = 0.09f

        for (epoch in 1..bp.targetEpochs) {
            val eps = max(0.05f, 0.45f * (1f - epoch.toFloat() / bp.targetEpochs))
            var epochTdSq = 0f
            var epochRewardSum = 0f

            for ((state, oracleArm) in episodes.shuffled(rng)) {
                val qVals = FloatArray(numArms) { a ->
                    var s = 0f
                    val off = a * dim
                    for (d in 0 until dim) s += weights[off + d] * state[d]
                    s
                }
                val chosenArm = if (rng.nextFloat() < eps) {
                    rng.nextInt(numArms)
                } else {
                    qVals.indices.maxByOrNull { qVals[it] } ?: 0
                }

                // Multi-arm reward update (chosen arm gets live outcome + teacher demonstration for oracle)
                val rewardChosen = if (chosenArm == oracleArm) 1.0f else -0.25f
                epochRewardSum += rewardChosen
                val tdChosen = rewardChosen - qVals[chosenArm]
                epochTdSq += tdChosen * tdChosen
                val offChosen = chosenArm * dim
                for (d in 0 until dim) {
                    weights[offChosen + d] = (weights[offChosen + d] + lr * tdChosen * state[d]) * 0.999f
                }

                if (chosenArm != oracleArm) {
                    val tdOracle = 1.0f - qVals[oracleArm]
                    val offOracle = oracleArm * dim
                    for (d in 0 until dim) {
                        weights[offOracle + d] += (lr * 0.7f) * tdOracle * state[d]
                    }
                }
            }
            val avgTdLoss = epochTdSq / max(1, episodes.size)
            meanReward = epochRewardSum / max(1, episodes.size)
            lossHistory.add(avgTdLoss)
            onProgress?.invoke(ModelTrainingProgress(epoch, bp.targetEpochs, avgTdLoss, meanReward))
        }

        return TrainedModelArtifact(
            id = bp.id,
            name = bp.name,
            kind = bp.kind,
            purpose = bp.purpose,
            origin = bp.origin,
            originPrompt = bp.originPrompt,
            alphaMechanismNote = bp.alphaMechanismNote,
            betaLiteraryNote = bp.betaLiteraryNote,
            architectureSummary = bp.architectureSummary,
            featureDim = dim,
            hiddenDim = numArms,
            labels = arms,
            targetEpochs = bp.targetEpochs,
            epochsCompleted = bp.targetEpochs,
            latestLoss = lossHistory.lastOrNull() ?: 0f,
            primaryMetricLabel = bp.kind.defaultMetricLabel,
            primaryMetricValue = ((meanReward + 0.25f) / 1.25f).coerceIn(0f, 1f),
            lossHistory = lossHistory,
            datasetSummary = bp.datasetSummary,
            flatWeights = weights
        )
    }

    private fun trainHebbianAttractorMap(
        bp: ModelDesignBlueprint,
        onProgress: ((ModelTrainingProgress) -> Unit)?
    ): TrainedModelArtifact {
        val dim = 64
        val numAttractors = bp.labelsOrArms.size.coerceIn(3, 6)
        val rng = Random(stableHash(bp.id).toLong())
        val vecs = bp.trainingSamples.map { it.second to featurize(it.second, dim) }
        val centroids = FloatArray(numAttractors * dim) { idx ->
            val sampleIdx = (idx / dim) % max(1, vecs.size)
            val d = idx % dim
            val base = if (vecs.isNotEmpty()) vecs[sampleIdx].second[d] else 0f
            base + (rng.nextFloat() - 0.5f) * 0.15f
        }
        normalizeRows(centroids, numAttractors, dim)

        val lossHistory = mutableListOf<Float>()
        var coherence = 0f

        for (epoch in 1..bp.targetEpochs) {
            val lr = 0.22f * (1f - 0.65f * (epoch.toFloat() / bp.targetEpochs))
            var energySum = 0f
            for ((_, x) in vecs.shuffled(rng)) {
                var bestK = 0
                var bestSim = -10f
                for (k in 0 until numAttractors) {
                    val sim = dotRow(centroids, k, dim, x)
                    if (sim > bestSim) {
                        bestSim = sim
                        bestK = k
                    }
                }
                energySum += (1f - bestSim).coerceAtLeast(0f)
                // Oja / normalized competitive update pulls winner attractor smoothly toward input
                val off = bestK * dim
                for (d in 0 until dim) {
                    centroids[off + d] += lr * (x[d] - bestSim * centroids[off + d])
                }
                normalizeSingleRow(centroids, bestK, dim)
            }
            val meanEnergy = energySum / max(1, vecs.size)
            coherence = (1f - meanEnergy).coerceIn(0f, 1f)
            lossHistory.add(meanEnergy)
            onProgress?.invoke(ModelTrainingProgress(epoch, bp.targetEpochs, meanEnergy, coherence))
        }

        // Emergent naming of each attractor from top tokens of samples landing in it
        val clusterTexts = Array(numAttractors) { mutableListOf<String>() }
        for ((text, x) in vecs) {
            var bestK = 0
            var bestSim = -10f
            for (k in 0 until numAttractors) {
                val sim = dotRow(centroids, k, dim, x)
                if (sim > bestSim) {
                    bestSim = sim
                    bestK = k
                }
            }
            clusterTexts[bestK].add(text)
        }
        val emergentLabels = mutableListOf<String>()
        val topTagsPerAttractor = mutableListOf<List<String>>()
        for (k in 0 until numAttractors) {
            val topWords = clusterTexts[k].flatMap { AriaTextUtils.tokens(it) }
                .filter { it.length >= 4 }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .take(4)
                .map { it.key }
            topTagsPerAttractor.add(topWords)
            val label = if (topWords.isNotEmpty()) {
                "Basin ${k + 1}: ${topWords.take(2).joinToString(" · ")}"
            } else {
                "Attractor ${k + 1}"
            }
            emergentLabels.add(label)
        }

        return TrainedModelArtifact(
            id = bp.id,
            name = bp.name,
            kind = bp.kind,
            purpose = bp.purpose,
            origin = bp.origin,
            originPrompt = bp.originPrompt,
            alphaMechanismNote = bp.alphaMechanismNote,
            betaLiteraryNote = bp.betaLiteraryNote,
            architectureSummary = bp.architectureSummary,
            featureDim = dim,
            hiddenDim = numAttractors,
            labels = emergentLabels,
            targetEpochs = bp.targetEpochs,
            epochsCompleted = bp.targetEpochs,
            latestLoss = lossHistory.lastOrNull() ?: 0f,
            primaryMetricLabel = bp.kind.defaultMetricLabel,
            primaryMetricValue = coherence,
            lossHistory = lossHistory,
            datasetSummary = bp.datasetSummary,
            hebbianTags = topTagsPerAttractor,
            flatWeights = centroids
        )
    }

    // ── Live Inference Engine Across All 5 Model Paradigms ────────────────────

    fun runInference(artifact: TrainedModelArtifact, inputText: String): ModelInferenceResult {
        val cleanInput = inputText.trim().ifBlank { "Observe structure and living rhythm." }
        return when (artifact.kind) {
            AriaModelKind.SAVANT_MLP_CLASSIFIER -> inferMlp(artifact, cleanInput)
            AriaModelKind.COMPRESSION_AUTOENCODER -> inferAutoencoder(artifact, cleanInput)
            AriaModelKind.PROSODIC_SEQUENCE_LM -> inferProsodicLm(artifact, cleanInput)
            AriaModelKind.ADAPTIVE_Q_POLICY -> inferQPolicy(artifact, cleanInput)
            AriaModelKind.SPARSE_HEBBIAN_ATTRACTOR -> inferHebbianMap(artifact, cleanInput)
        }
    }

    private fun inferMlp(artifact: TrainedModelArtifact, input: String): ModelInferenceResult {
        val dim = artifact.featureDim
        val hidden = artifact.hiddenDim
        val numClasses = artifact.labels.size.coerceAtLeast(1)
        val x = featurize(input, dim)
        val params = artifact.flatWeights

        val w1Size = dim * hidden
        val b1Size = hidden
        val w2Size = hidden * numClasses
        val wSkipSize = dim * numClasses
        val w2Off = w1Size + b1Size
        val skipOff = w2Off + w2Size
        val b2Off = skipOff + wSkipSize

        val hAct = FloatArray(hidden)
        for (h in 0 until hidden) {
            var sum = params.getOrElse(w1Size + h) { 0f }
            for (d in 0 until dim) sum += x[d] * params.getOrElse(d * hidden + h) { 0f }
            hAct[h] = if (sum >= 0f) sum else 0.1f * sum
        }
        val logits = FloatArray(numClasses)
        for (c in 0 until numClasses) {
            var sum = params.getOrElse(b2Off + c) { 0f }
            for (h in 0 until hidden) sum += hAct[h] * params.getOrElse(w2Off + h * numClasses + c) { 0f }
            for (d in 0 until dim) sum += x[d] * params.getOrElse(skipOff + d * numClasses + c) { 0f }
            logits[c] = sum
        }
        val probs = softmax(logits)
        val ranked = artifact.labels.indices.sortedByDescending { probs[it] }
        val topIdx = ranked.firstOrNull() ?: 0
        val topLabel = artifact.labels.getOrElse(topIdx) { "Unknown" }
        val topConf = probs.getOrElse(topIdx) { 0f }
        val breakdown = ranked.map { idx ->
            artifact.labels[idx] to "${(probs[idx] * 100f).toInt()}%"
        }
        val betaLens = BetaAestheticEmpathyEngine.attune(input)

        return ModelInferenceResult(
            modelId = artifact.id,
            modelName = artifact.name,
            modelKind = artifact.kind,
            inputPreview = AriaTextUtils.bounded(input, 90),
            primaryOutput = "$topLabel (${(topConf * 100f).toInt()}% confidence)",
            confidenceOrScore = topConf,
            breakdown = breakdown,
            alphaMechanismTrace = "Residual projection active (${hAct.count { it > 0.05f }}/$hidden units firing); skip bridge margin = ${"%.2f".format(topConf)}",
            betaLiteraryInterpretation = "Beta reads '$topLabel' against ${betaLens.rhetoricalForm} (${betaLens.prosodicCadence})."
        )
    }

    private fun inferAutoencoder(artifact: TrainedModelArtifact, input: String): ModelInferenceResult {
        val dim = artifact.featureDim
        val bottleneck = artifact.hiddenDim
        val x = featurize(input, dim)
        val mse = computeAutoencoderMse(x, dim, bottleneck, artifact.flatWeights)
        val threshold = artifact.anomalyThreshold.coerceAtLeast(0.004f)
        val ratio = mse / threshold
        val verdict = when {
            ratio >= 1.15f -> "ANOMALY DETECTED"
            ratio >= 0.85f -> "BORDERLINE DRIFT"
            else -> "NOMINAL FIT"
        }
        val normality = (1f / (1f + ratio * 0.7f)).coerceIn(0f, 1f)

        return ModelInferenceResult(
            modelId = artifact.id,
            modelName = artifact.name,
            modelKind = artifact.kind,
            inputPreview = AriaTextUtils.bounded(input, 90),
            primaryOutput = "$verdict · MSE=${"%.4f".format(mse)} (${"%.2f".format(ratio)}x threshold)",
            confidenceOrScore = normality,
            breakdown = listOf(
                "Verdict" to verdict,
                "Reconstruction MSE" to "%.4f".format(mse),
                "Nominal Threshold" to "%.4f".format(threshold),
                "Manifold Fit" to "${(normality * 100f).toInt()}%"
            ),
            alphaMechanismTrace = "Bottleneck compression (64->$bottleneck->64) yielded energy ratio ${"%.2f".format(ratio)}x baseline.",
            betaLiteraryInterpretation = if (ratio >= 1.15f) {
                "Beta flags structural discordance: diction and cadence break sharply from ARIA's accustomed baseline."
            } else {
                "Beta confirms harmonic continuity with ARIA's learned tonal manifold."
            }
        )
    }

    private fun inferProsodicLm(artifact: TrainedModelArtifact, input: String): ModelInferenceResult {
        val bigrams = artifact.lmBigramFlat.associate { it.first to it.second.toMap() }
        val trigrams = artifact.lmTrigramFlat.associate { it.first to it.second.toMap() }
        val vocabSize = artifact.lmVocabulary.size.coerceAtLeast(8)

        val seedTokens = Regex("[A-Za-z0-9']+|[—;:,.!?]").findAll(input.trim())
            .map { it.value.lowercase(Locale.ROOT) }
            .toList()
        val inputNll = if (seedTokens.isNotEmpty()) {
            evalSequenceNll(listOf(listOf("<BOS>") + seedTokens + listOf("<EOS>")), bigrams, trigrams, vocabSize, artifact.lmSmoothLambda)
        } else {
            artifact.latestLoss
        }
        val perplexity = exp(inputNll.coerceIn(0f, 6f))
        val cadenceInfo = BetaAestheticEmpathyEngine.analyzeLiteraryForm(input)

        // Generate continuation tokens with top-k weighted sampling conditioned on seed tail
        val rng = Random(stableHash("$input:${artifact.id}").toLong())
        val generated = mutableListOf<String>()
        var wPrev2 = seedTokens.getOrNull(seedTokens.size - 2) ?: "<BOS>"
        var wPrev1 = seedTokens.lastOrNull() ?: "<BOS>"

        repeat(16) {
            val tMap = trigrams["$wPrev2|$wPrev1"].orEmpty()
            val bMap = bigrams[wPrev1].orEmpty()
            val combined = linkedMapOf<String, Float>()
            for ((tok, cnt) in tMap) {
                if (tok != "<EOS>" && tok != "<BOS>") combined[tok] = (combined[tok] ?: 0f) + cnt * artifact.lmSmoothLambda * 2.5f
            }
            for ((tok, cnt) in bMap) {
                if (tok != "<EOS>" && tok != "<BOS>") combined[tok] = (combined[tok] ?: 0f) + cnt * (1f - artifact.lmSmoothLambda)
            }
            if (combined.isEmpty()) {
                val fallbackPool = bigrams.keys.filter { it !in setOf("<BOS>", "<EOS>") && it.length >= 3 }
                if (fallbackPool.isEmpty()) return@repeat
                val pick = fallbackPool[rng.nextInt(fallbackPool.size)]
                generated.add(pick)
                wPrev2 = wPrev1
                wPrev1 = pick
            } else {
                val sorted = combined.entries.sortedByDescending { it.value }.take(4)
                val sumW = sorted.sumOf { it.value.toDouble() }.toFloat().coerceAtLeast(1e-4f)
                var r = rng.nextFloat() * sumW
                var chosen = sorted.first().key
                for (entry in sorted) {
                    r -= entry.value
                    if (r <= 0f) {
                        chosen = entry.key
                        break
                    }
                }
                generated.add(chosen)
                wPrev2 = wPrev1
                wPrev1 = chosen
            }
        }
        val proseContinuation = generated.joinToString(" ")
            .replace(Regex("\\s+([.,;!?])"), "$1")
            .replaceFirstChar { it.titlecase(Locale.ROOT) }
            .let { if (it.isBlank() || it.last() in ".!?") it else "$it." }

        val score = (1f / (1f + inputNll * 0.25f)).coerceIn(0.05f, 0.99f)

        return ModelInferenceResult(
            modelId = artifact.id,
            modelName = artifact.name,
            modelKind = artifact.kind,
            inputPreview = AriaTextUtils.bounded(input, 90),
            primaryOutput = "Perplexity ${"%.2f".format(perplexity)} · ${cadenceInfo.first}",
            confidenceOrScore = score,
            breakdown = listOf(
                "Perplexity" to "%.2f".format(perplexity),
                "Form" to cadenceInfo.first,
                "Cadence" to cadenceInfo.second,
                "Smooth Lambda" to "%.2f".format(artifact.lmSmoothLambda)
            ),
            alphaMechanismTrace = "Interpolated 3-gram/2-gram Markov trie (lambda=${"%.2f".format(artifact.lmSmoothLambda)}, |V|=$vocabSize).",
            betaLiteraryInterpretation = "Beta scans ${cadenceInfo.second}: ${cadenceInfo.third}.",
            generatedText = proseContinuation
        )
    }

    private fun inferQPolicy(artifact: TrainedModelArtifact, input: String): ModelInferenceResult {
        val dim = artifact.featureDim
        val arms = artifact.labels.ifEmpty { listOf("Respond", "Pause") }
        val x = featurize(input, dim)
        val qVals = FloatArray(arms.size) { a ->
            var s = 0f
            val off = a * dim
            for (d in 0 until dim) s += artifact.flatWeights.getOrElse(off + d) { 0f } * x[d]
            s
        }
        val probs = softmax(qVals.map { it * 2.4f }.toFloatArray())
        val ranked = arms.indices.sortedByDescending { qVals[it] }
        val bestIdx = ranked.firstOrNull() ?: 0
        val bestArm = arms.getOrElse(bestIdx) { "Respond" }
        val bestConf = probs.getOrElse(bestIdx) { 0.5f }

        return ModelInferenceResult(
            modelId = artifact.id,
            modelName = artifact.name,
            modelKind = artifact.kind,
            inputPreview = AriaTextUtils.bounded(input, 90),
            primaryOutput = "Optimal Action: $bestArm (Q=${"%.2f".format(qVals[bestIdx])})",
            confidenceOrScore = bestConf,
            breakdown = ranked.map { i -> arms[i] to "Q=${"%.2f".format(qVals[i])} (${(probs[i] * 100f).toInt()}%)" },
            alphaMechanismTrace = "TD(0) contextual policy evaluated ${arms.size} action arms across 48 structural-semantic coordinates.",
            betaLiteraryInterpretation = "Beta interprets '$bestArm' as the posture matching the speaker's current rhetorical pressure."
        )
    }

    private fun inferHebbianMap(artifact: TrainedModelArtifact, input: String): ModelInferenceResult {
        val dim = artifact.featureDim
        val numAttractors = artifact.hiddenDim.coerceAtLeast(1)
        val x = featurize(input, dim)
        val sims = FloatArray(numAttractors) { k -> dotRow(artifact.flatWeights, k, dim, x) }
        val ranked = (0 until numAttractors).sortedByDescending { sims[it] }
        val topK = ranked.firstOrNull() ?: 0
        val topLabel = artifact.labels.getOrElse(topK) { "Attractor ${topK + 1}" }
        val topSim = sims.getOrElse(topK) { 0f }.coerceIn(0f, 1f)
        val tags = artifact.hebbianTags.getOrElse(topK) { emptyList() }.joinToString(", ").ifBlank { "emergent motifs" }

        return ModelInferenceResult(
            modelId = artifact.id,
            modelName = artifact.name,
            modelKind = artifact.kind,
            inputPreview = AriaTextUtils.bounded(input, 90),
            primaryOutput = "$topLabel (${(topSim * 100f).toInt()}% pull)",
            confidenceOrScore = topSim,
            breakdown = ranked.map { k ->
                artifact.labels.getOrElse(k) { "Attractor ${k + 1}" } to "${(sims[k].coerceAtLeast(0f) * 100f).toInt()}%"
            },
            alphaMechanismTrace = "Oja competitive vector projection matched $topLabel via cosine resonance ${"%.3f".format(topSim)}.",
            betaLiteraryInterpretation = "Beta links this input to recurring motifs around [$tags]."
        )
    }

    // ── Emergent Live Consultation Across Deployed ARIA Models ────────────────

    fun consultDeployedModels(
        artifacts: List<TrainedModelArtifact>,
        inputText: String
    ): String {
        if (artifacts.isEmpty() || inputText.isBlank()) return ""
        return artifacts.take(3).mapNotNull { art ->
            runCatching {
                val res = runInference(art, inputText)
                "${art.name}[${art.kind.shortBadge}]: ${AriaTextUtils.bounded(res.primaryOutput, 68)}"
            }.getOrNull()
        }.joinToString(" | ")
    }

    // ── Weight Serialization & Deserialization (Pure Kotlin JSON) ─────────────

    fun saveArtifactToFile(artifact: TrainedModelArtifact, file: File): File {
        file.parentFile?.mkdirs()
        file.writeText(serializeArtifactJson(artifact), Charsets.UTF_8)
        return file
    }

    fun loadArtifactFromFile(file: File): TrainedModelArtifact? {
        if (!file.exists()) return null
        return runCatching {
            deserializeArtifactJson(file.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    fun serializeArtifactJson(a: TrainedModelArtifact): String = buildString {
        appendLine("{")
        appendLine("  \"id\": \"${FacultyCortexEngine.escapeJson(a.id)}\",")
        appendLine("  \"name\": \"${FacultyCortexEngine.escapeJson(a.name)}\",")
        appendLine("  \"kind\": \"${a.kind.name}\",")
        appendLine("  \"purpose\": \"${FacultyCortexEngine.escapeJson(a.purpose)}\",")
        appendLine("  \"origin\": \"${FacultyCortexEngine.escapeJson(a.origin)}\",")
        appendLine("  \"originPrompt\": \"${FacultyCortexEngine.escapeJson(a.originPrompt)}\",")
        appendLine("  \"alphaMechanismNote\": \"${FacultyCortexEngine.escapeJson(a.alphaMechanismNote)}\",")
        appendLine("  \"betaLiteraryNote\": \"${FacultyCortexEngine.escapeJson(a.betaLiteraryNote)}\",")
        appendLine("  \"architectureSummary\": \"${FacultyCortexEngine.escapeJson(a.architectureSummary)}\",")
        appendLine("  \"featureDim\": ${a.featureDim},")
        appendLine("  \"hiddenDim\": ${a.hiddenDim},")
        appendLine("  \"labels\": [${a.labels.joinToString(",") { "\"${FacultyCortexEngine.escapeJson(it)}\"" }}],")
        appendLine("  \"targetEpochs\": ${a.targetEpochs},")
        appendLine("  \"epochsCompleted\": ${a.epochsCompleted},")
        appendLine("  \"latestLoss\": ${a.latestLoss},")
        appendLine("  \"primaryMetricLabel\": \"${FacultyCortexEngine.escapeJson(a.primaryMetricLabel)}\",")
        appendLine("  \"primaryMetricValue\": ${a.primaryMetricValue},")
        appendLine("  \"lossHistory\": [${a.lossHistory.joinToString(",") { "%.5f".format(Locale.US, it) }}],")
        appendLine("  \"datasetSummary\": \"${FacultyCortexEngine.escapeJson(a.datasetSummary)}\",")
        appendLine("  \"anomalyThreshold\": ${a.anomalyThreshold},")
        appendLine("  \"lmSmoothLambda\": ${a.lmSmoothLambda},")
        appendLine("  \"lmVocabulary\": [${a.lmVocabulary.joinToString(",") { "\"${FacultyCortexEngine.escapeJson(it)}\"" }}],")
        val biStr = a.lmBigramFlat.joinToString(";;") { (ctx, nexts) ->
            val escapedCtx = FacultyCortexEngine.escapeJson(ctx).replace("::", "_").replace(";;", "_")
            val items = nexts.joinToString(",") { "${FacultyCortexEngine.escapeJson(it.first).replace("::", "_").replace(";;", "_")}=${it.second}" }
            "$escapedCtx::$items"
        }
        val triStr = a.lmTrigramFlat.joinToString(";;") { (ctx, nexts) ->
            val escapedCtx = FacultyCortexEngine.escapeJson(ctx).replace("::", "_").replace(";;", "_")
            val items = nexts.joinToString(",") { "${FacultyCortexEngine.escapeJson(it.first).replace("::", "_").replace(";;", "_")}=${it.second}" }
            "$escapedCtx::$items"
        }
        val tagStr = a.hebbianTags.joinToString(";;") { list -> list.joinToString(",") }
        appendLine("  \"lmBigramEncoded\": \"$biStr\",")
        appendLine("  \"lmTrigramEncoded\": \"$triStr\",")
        appendLine("  \"hebbianTagsEncoded\": \"${FacultyCortexEngine.escapeJson(tagStr)}\",")
        appendLine("  \"flatWeights\": [${a.flatWeights.joinToString(",") { "%.5f".format(Locale.US, it) }}],")
        appendLine("  \"trainedAt\": ${a.trainedAt}")
        append("}")
    }

    fun deserializeArtifactJson(raw: String): TrainedModelArtifact? {
        val id = FacultyCortexEngine.extractJsonField(raw, "id") ?: return null
        val name = FacultyCortexEngine.extractJsonField(raw, "name") ?: "ARIA Model"
        val kindName = FacultyCortexEngine.extractJsonField(raw, "kind") ?: AriaModelKind.SAVANT_MLP_CLASSIFIER.name
        val kind = AriaModelKind.entries.firstOrNull { it.name == kindName } ?: AriaModelKind.SAVANT_MLP_CLASSIFIER
        val purpose = FacultyCortexEngine.extractJsonField(raw, "purpose").orEmpty()
        val origin = FacultyCortexEngine.extractJsonField(raw, "origin").orEmpty().ifBlank { "user_prompt" }
        val originPrompt = FacultyCortexEngine.extractJsonField(raw, "originPrompt").orEmpty()
        val alphaNote = FacultyCortexEngine.extractJsonField(raw, "alphaMechanismNote").orEmpty()
        val betaNote = FacultyCortexEngine.extractJsonField(raw, "betaLiteraryNote").orEmpty()
        val arch = FacultyCortexEngine.extractJsonField(raw, "architectureSummary").orEmpty()
        val featureDim = FacultyCortexEngine.extractJsonNumber(raw, "featureDim")?.toInt() ?: 64
        val hiddenDim = FacultyCortexEngine.extractJsonNumber(raw, "hiddenDim")?.toInt() ?: 8
        val labels = extractStringArray(raw, "labels")
        val targetEpochs = FacultyCortexEngine.extractJsonNumber(raw, "targetEpochs")?.toInt() ?: 24
        val epochsCompleted = FacultyCortexEngine.extractJsonNumber(raw, "epochsCompleted")?.toInt() ?: targetEpochs
        val latestLoss = FacultyCortexEngine.extractJsonNumber(raw, "latestLoss")?.toFloat() ?: 0f
        val primaryMetricLabel = FacultyCortexEngine.extractJsonField(raw, "primaryMetricLabel") ?: kind.defaultMetricLabel
        val primaryMetricValue = FacultyCortexEngine.extractJsonNumber(raw, "primaryMetricValue")?.toFloat() ?: 0f
        val lossHistory = extractFloatArray(raw, "lossHistory").toList()
        val datasetSummary = FacultyCortexEngine.extractJsonField(raw, "datasetSummary").orEmpty()
        val anomalyThreshold = FacultyCortexEngine.extractJsonNumber(raw, "anomalyThreshold")?.toFloat() ?: 0.25f
        val lmSmoothLambda = FacultyCortexEngine.extractJsonNumber(raw, "lmSmoothLambda")?.toFloat() ?: 0.35f
        val lmVocabulary = extractStringArray(raw, "lmVocabulary")
        val lmBigramFlat = decodeNgramMap(FacultyCortexEngine.extractJsonField(raw, "lmBigramEncoded").orEmpty())
        val lmTrigramFlat = decodeNgramMap(FacultyCortexEngine.extractJsonField(raw, "lmTrigramEncoded").orEmpty())
        val hebbianTags = FacultyCortexEngine.extractJsonField(raw, "hebbianTagsEncoded").orEmpty()
            .takeIf { it.isNotBlank() }
            ?.split(";;")
            ?.map { seg -> seg.split(",").map { it.trim() }.filter { it.isNotEmpty() } }
            ?: emptyList()
        val flatWeights = extractFloatArray(raw, "flatWeights")
        val trainedAt = FacultyCortexEngine.extractJsonNumber(raw, "trainedAt")?.toLong() ?: System.currentTimeMillis()

        return TrainedModelArtifact(
            id = id,
            name = name,
            kind = kind,
            purpose = purpose,
            origin = origin,
            originPrompt = originPrompt,
            alphaMechanismNote = alphaNote,
            betaLiteraryNote = betaNote,
            architectureSummary = arch,
            featureDim = featureDim,
            hiddenDim = hiddenDim,
            labels = labels,
            targetEpochs = targetEpochs,
            epochsCompleted = epochsCompleted,
            latestLoss = latestLoss,
            primaryMetricLabel = primaryMetricLabel,
            primaryMetricValue = primaryMetricValue,
            lossHistory = lossHistory,
            datasetSummary = datasetSummary,
            anomalyThreshold = anomalyThreshold,
            lmSmoothLambda = lmSmoothLambda,
            lmVocabulary = lmVocabulary,
            lmBigramFlat = lmBigramFlat,
            lmTrigramFlat = lmTrigramFlat,
            hebbianTags = hebbianTags,
            flatWeights = flatWeights,
            trainedAt = trainedAt
        )
    }

    private fun decodeNgramMap(encoded: String): List<Pair<String, List<Pair<String, Int>>>> {
        if (encoded.isBlank()) return emptyList()
        return encoded.split(";;").mapNotNull { entry ->
            val parts = entry.split("::", limit = 2)
            if (parts.size != 2) return@mapNotNull null
            val ctx = FacultyCortexEngine.unescapeJson(parts[0])
            val nexts = parts[1].split(",").mapNotNull { kv ->
                val eq = kv.lastIndexOf('=')
                if (eq <= 0) return@mapNotNull null
                val tok = FacultyCortexEngine.unescapeJson(kv.substring(0, eq))
                val cnt = kv.substring(eq + 1).toIntOrNull() ?: return@mapNotNull null
                tok to cnt
            }
            ctx to nexts
        }
    }

    private fun extractStringArray(json: String, key: String): List<String> {
        val m = Regex("\"${Regex.escape(key)}\"\\s*:\\s*\\[(.*?)\\]", setOf(RegexOption.DOT_MATCHES_ALL)).find(json)
            ?: return emptyList()
        return Regex("\"((?:\\\\.|[^\"\\\\])*)\"").findAll(m.groupValues[1])
            .map { FacultyCortexEngine.unescapeJson(it.groupValues[1]) }
            .toList()
    }

    private fun extractFloatArray(json: String, key: String): FloatArray {
        val m = Regex("\"${Regex.escape(key)}\"\\s*:\\s*\\[([^\\]]*)\\]", setOf(RegexOption.DOT_MATCHES_ALL)).find(json)
            ?: return floatArrayOf()
        val body = m.groupValues[1].trim()
        if (body.isEmpty()) return floatArrayOf()
        return body.split(",").mapNotNull { it.trim().toFloatOrNull() }.toFloatArray()
    }

    // ── Vector & Tensor Primitives ────────────────────────────────────────────

    private fun computeAutoencoderMse(x: FloatArray, dim: Int, bottleneck: Int, params: FloatArray): Float {
        val bEncOff = dim * bottleneck
        val wDecOff = bEncOff + bottleneck
        val bDecOff = wDecOff + bottleneck * dim
        val z = FloatArray(bottleneck)
        for (b in 0 until bottleneck) {
            var sum = params.getOrElse(bEncOff + b) { 0f }
            for (d in 0 until dim) sum += x[d] * params.getOrElse(d * bottleneck + b) { 0f }
            z[b] = tanh(sum)
        }
        var sq = 0f
        for (d in 0 until dim) {
            var sum = params.getOrElse(bDecOff + d) { 0f }
            for (b in 0 until bottleneck) sum += z[b] * params.getOrElse(wDecOff + b * dim + d) { 0f }
            val diff = sum - x[d]
            sq += diff * diff
        }
        return sq / dim
    }

    private fun softmax(logits: FloatArray): FloatArray {
        val maxL = logits.maxOrNull() ?: 0f
        val exps = FloatArray(logits.size)
        var sum = 0f
        for (i in logits.indices) {
            val e = exp((logits[i] - maxL).coerceIn(-20f, 20f))
            exps[i] = e
            sum += e
        }
        val inv = if (sum > 1e-8f) 1f / sum else 1f
        for (i in exps.indices) exps[i] *= inv
        return exps
    }

    private fun dotRow(mat: FloatArray, row: Int, dim: Int, x: FloatArray): Float {
        val off = row * dim
        var sum = 0f
        for (d in 0 until dim) {
            sum += mat.getOrElse(off + d) { 0f } * x[d]
        }
        return sum
    }

    private fun normalizeRows(mat: FloatArray, rows: Int, dim: Int) {
        for (r in 0 until rows) normalizeSingleRow(mat, r, dim)
    }

    private fun normalizeSingleRow(mat: FloatArray, row: Int, dim: Int) {
        val off = row * dim
        var sq = 0f
        for (d in 0 until dim) {
            val v = mat.getOrElse(off + d) { 0f }
            sq += v * v
        }
        val inv = if (sq > 1e-8f) 1f / sqrt(sq) else 1f
        for (d in 0 until dim) {
            if (off + d < mat.size) mat[off + d] *= inv
        }
    }

    private fun powFloat(base: Float, expCount: Int): Float {
        var r = 1f
        repeat(expCount) { r *= base }
        return r
    }
}
