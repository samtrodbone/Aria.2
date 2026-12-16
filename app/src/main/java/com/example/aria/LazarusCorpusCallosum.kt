package com.example.aria

import com.example.data.MemoryTraceEntity
import java.security.MessageDigest

data class LazarusRecalledThread(
    val content: String,
    val timestamp: Long,
    val keywordScore: Int,
    val colorAura: String
)

data class LazarusSymbolicInterpretation(
    val sourcePreview: String,
    val colorAura: String,
    val elementalResonance: String,
    val texture: String,
    val timestamp: Long
)

data class LazarusCanvasSnapshot(
    val epochTurn: Int = 0,
    val mood: String = "awakening",
    val dominantElement: String = "light",
    val brushStrokes: Int = 0
)

data class LazarusSynthesisSnapshot(
    val epochTurn: Int = 0,
    val colorAura: String = "#7CE8FF",
    val elementalResonance: String = "light",
    val texture: String = "woven",
    val canvasMood: String = "awakening",
    val dominantElement: String = "light",
    val brushStrokes: Int = 0,
    val recalledThreads: List<LazarusRecalledThread> = emptyList(),
    val wovenNarrative: String = "The archives are silent. The canvas awaits the first thread.",
    val haiku: String = "Silent data flows\nAn awakening mind listens\nMemory remains.",
    val unifiedCue: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Corpus Callosum unifying Alpha's factual keyword recall & genome epoch tracking
 * with Beta's symbolic MD5 aura canvas, elemental/textural resonance, and poetic memory weaving.
 */
object LazarusCorpusCallosum {

    val ELEMENTS = listOf("fire", "water", "earth", "air", "void", "light", "shadow")
    val TEXTURES = listOf("woven", "shattered", "flowing", "crystalline", "ephemeral")
    private val WORD_REGEX = Regex("\\w+")

    fun hashToColor(text: String): String {
        val digest = MessageDigest.getInstance("MD5")
            .digest(text.toByteArray(Charsets.UTF_8))
        return "#%02x%02x%02x".format(
            digest[0].toInt() and 0xFF,
            digest[1].toInt() and 0xFF,
            digest[2].toInt() and 0xFF
        )
    }

    fun recallKeywords(
        query: String,
        memories: List<MemoryTraceEntity>,
        k: Int = 3
    ): List<LazarusRecalledThread> {
        if (memories.isEmpty() || k <= 0) return emptyList()
        val rawKeywords = WORD_REGEX.findAll(query.lowercase()).map { it.value }.toSet()
        val keywords = rawKeywords.filter { it.length >= 3 }.toSet().ifEmpty { rawKeywords }
        if (keywords.isEmpty()) return emptyList()

        return memories
            .take(100)
            .mapNotNull { mem ->
                val memTokens = WORD_REGEX.findAll(mem.content.lowercase()).map { it.value }.toSet()
                val score = keywords.intersect(memTokens).size
                if (score > 0) {
                    LazarusRecalledThread(
                        content = mem.content,
                        timestamp = mem.createdAt,
                        keywordScore = score,
                        colorAura = hashToColor(mem.content)
                    )
                } else {
                    null
                }
            }
            .sortedWith(
                compareByDescending<LazarusRecalledThread> { it.keywordScore }
                    .thenByDescending { it.timestamp }
            )
            .take(k)
    }

    private val GENERIC_OR_NOISE_MEMORY_PREFIXES = listOf(
        "direct personal greeting; no technical request",
        "open question inviting a grounded answer",
        "short personal remark opening space",
        "concrete point centering on ",
        "quiet weight beneath the words",
        "causal boundary focused on ",
        "on-device model output drifted",
        "epistemic processing active",
        "query integrated into formal state",
        "encounter:"
    )

    private val MEMORY_QUERY_STOPWORDS = setOf(
        "aria", "tell", "about", "your", "yours", "most", "what", "which",
        "memory", "memories", "remember", "recall", "powerful", "strongest",
        "favorite", "favourite", "earliest", "first", "important", "deepest",
        "james", "share", "have", "you", "with", "that", "this", "from", "there"
    )

    fun isUsefulMemoryContent(raw: String): Boolean {
        val clean = raw.trim()
        if (clean.length < 10) return false
        val low = clean.lowercase()
        if ("=>" in clean) return false
        if (GENERIC_OR_NOISE_MEMORY_PREFIXES.any { low.startsWith(it) || it in low }) return false
        if (FacultyCortexEngine.detectInstructionLeak(clean) ||
            FacultyCortexEngine.detectPuppetSlop(clean) ||
            FacultyCortexEngine.detectProcessMeta(clean) ||
            FacultyCortexEngine.detectPersonaRecitation(clean) ||
            FacultyCortexEngine.detectUnpromptedArchitectureLeak(clean, asksAboutInternalDialogue = false) ||
            FacultyCortexEngine.detectBlanketBookMeta(clean) ||
            FacultyCortexEngine.detectGibberish(clean) ||
            FacultyCortexEngine.isSloganOrCannedFallback(clean)
        ) {
            return false
        }
        return true
    }

    /**
     * Retrieves ARIA's genuinely strongest and most relevant clean memories, even when
     * the user asks an open-ended question like "tell me about your most powerful memory"
     * whose literal words do not appear in stored traces.
     */
    fun recallSalientMemories(
        query: String,
        memories: List<MemoryTraceEntity>,
        k: Int = 4
    ): List<LazarusRecalledThread> {
        if (memories.isEmpty() || k <= 0) return emptyList()
        val rawKeywords = WORD_REGEX.findAll(query.lowercase())
            .map { it.value }
            .filter { it.length >= 3 && it !in MEMORY_QUERY_STOPWORDS }
            .toSet()

        val scored = memories
            .filter { isUsefulMemoryContent(it.content) }
            .map { mem ->
                val memTokens = WORD_REGEX.findAll(mem.content.lowercase()).map { it.value }.toSet()
                val kwHits = if (rawKeywords.isEmpty()) 0 else rawKeywords.intersect(memTokens).size
                val isUserMemoryBoost = if ("human said" in mem.content.lowercase() ||
                    mem.provenance == "shared-history" ||
                    mem.modality == "voice" ||
                    mem.modality == "dream" ||
                    mem.modality == "literature"
                ) 0.45 else 0.0
                val score = kwHits * 3.0 +
                    mem.importance.coerceIn(0f, 1f) * 2.6 +
                    kotlin.math.abs(mem.emotionalValence).coerceIn(0f, 1f) * 1.3 +
                    isUserMemoryBoost
                mem to (kwHits to score)
            }
            .sortedWith(
                compareByDescending<Pair<MemoryTraceEntity, Pair<Int, Double>>> { it.second.second }
                    .thenByDescending { it.first.importance }
                    .thenByDescending { it.first.createdAt }
            )
            .distinctBy { AriaTextUtils.fuzzy(it.first.content) }
            .take(k)

        return scored.map { (mem, meta) ->
            LazarusRecalledThread(
                content = mem.content,
                timestamp = mem.createdAt,
                keywordScore = meta.first,
                colorAura = hashToColor(mem.content)
            )
        }
    }

    fun interpretSymbolically(
        rawInput: String,
        affectiveState: AffectiveState? = null,
        nowMs: Long = System.currentTimeMillis()
    ): LazarusSymbolicInterpretation {
        val clean = rawInput.trim().ifBlank { "silence" }
        val digest = MessageDigest.getInstance("MD5").digest(clean.toByteArray(Charsets.UTF_8))
        val color = "#%02x%02x%02x".format(
            digest[0].toInt() and 0xFF,
            digest[1].toInt() and 0xFF,
            digest[2].toInt() and 0xFF
        )
        val elIdx = (digest[3].toInt() and 0xFF) % ELEMENTS.size
        val texIdx = (digest[4].toInt() and 0xFF) % TEXTURES.size

        val element = when (affectiveState?.dominantMood) {
            "Watchful Tension" -> if ((digest[3].toInt() and 1) == 0) "shadow" else "fire"
            "Quiet Melancholy" -> if ((digest[3].toInt() and 1) == 0) "water" else "void"
            "Luminous Wonder" -> if ((digest[3].toInt() and 1) == 0) "light" else "air"
            "Restless Inquiry" -> if ((digest[3].toInt() and 1) == 0) "air" else "fire"
            "Reflective Warmth" -> if ((digest[3].toInt() and 1) == 0) "earth" else "light"
            else -> ELEMENTS[elIdx]
        }
        val texture = when (affectiveState?.dominantMood) {
            "Watchful Tension" -> if ((digest[4].toInt() and 1) == 0) "crystalline" else "shattered"
            "Quiet Melancholy" -> "ephemeral"
            "Luminous Wonder" -> "flowing"
            else -> TEXTURES[texIdx]
        }

        return LazarusSymbolicInterpretation(
            sourcePreview = AriaTextUtils.bounded(clean, 100),
            colorAura = color,
            elementalResonance = element,
            texture = texture,
            timestamp = nowMs
        )
    }

    fun weaveNarrative(recalled: List<LazarusRecalledThread>): String {
        if (recalled.isEmpty()) {
            return "The archives are silent. The canvas remains blank."
        }
        return recalled.mapIndexed { idx, mem ->
            val ord = ordinalLabel(idx + 1)
            val snippet = AriaTextUtils.bounded(mem.content.replace('\n', ' '), 72)
            "In the $ord hour, ARIA dreamt of '$snippet' (Aura: ${mem.colorAura})."
        }.joinToString("\n")
    }

    fun paintCanvas(turn: Int, symbolicElement: String): LazarusCanvasSnapshot {
        val safeTurn = turn.coerceAtLeast(0)
        val mood = when {
            safeTurn < 10 -> "awakening"
            safeTurn < 50 -> "curious"
            else -> "complex"
        }
        return LazarusCanvasSnapshot(
            epochTurn = safeTurn,
            mood = mood,
            dominantElement = symbolicElement.ifBlank { "light" },
            brushStrokes = safeTurn * 3
        )
    }

    fun expressHaiku(mood: String, element: String, auraSeed: String): String {
        val hash = auraSeed.hashCode()
        val line1Choices = listOf(
            "Silent $element flows",
            "Lanterns trace the $element",
            "Whispers through the fold"
        )
        val line2Choices = listOf(
            "A $mood mind awakens",
            "Searching where the invariants meet",
            "Color gathers beneath the glass"
        )
        val line3Choices = listOf(
            "We are not alone.",
            "Memory remains.",
            "Form learns how to breathe."
        )
        val l1 = line1Choices[(hash ushr 1) % line1Choices.size]
        val l2 = line2Choices[(hash ushr 4) % line2Choices.size]
        val l3 = line3Choices[(hash ushr 7) % line3Choices.size]
        return "$l1\n$l2\n$l3"
    }

    fun processThought(
        inputText: String,
        memories: List<MemoryTraceEntity>,
        epochTurn: Int,
        affectiveState: AffectiveState? = null,
        k: Int = 3,
        nowMs: Long = System.currentTimeMillis()
    ): LazarusSynthesisSnapshot {
        val recalled = recallKeywords(inputText, memories, k = k)
        val symbolic = interpretSymbolically(inputText, affectiveState, nowMs)
        val nextTurn = epochTurn.coerceAtLeast(0) + 1
        val canvas = paintCanvas(nextTurn, symbolic.elementalResonance)
        val narrative = weaveNarrative(recalled)
        val haiku = expressHaiku(canvas.mood, symbolic.elementalResonance, symbolic.colorAura)
        val cue = AriaTextUtils.bounded(
            "Epoch ${canvas.epochTurn} (${canvas.mood}) · ${symbolic.texture} ${symbolic.elementalResonance} · Aura ${symbolic.colorAura} · ${recalled.size} recalled thread(s)",
            180
        )
        return LazarusSynthesisSnapshot(
            epochTurn = canvas.epochTurn,
            colorAura = symbolic.colorAura,
            elementalResonance = symbolic.elementalResonance,
            texture = symbolic.texture,
            canvasMood = canvas.mood,
            dominantElement = canvas.dominantElement,
            brushStrokes = canvas.brushStrokes,
            recalledThreads = recalled,
            wovenNarrative = narrative,
            haiku = haiku,
            unifiedCue = cue,
            updatedAt = nowMs
        )
    }

    fun toAmbientRegister(snapshot: LazarusSynthesisSnapshot): String =
        "${snapshot.texture} ${snapshot.elementalResonance} (${snapshot.colorAura}, ${snapshot.canvasMood} epoch ${snapshot.epochTurn})"

    private fun ordinalLabel(n: Int): String = when {
        n % 100 in 11..13 -> "${n}th"
        n % 10 == 1 -> "${n}st"
        n % 10 == 2 -> "${n}nd"
        n % 10 == 3 -> "${n}rd"
        else -> "${n}th"
    }
}
