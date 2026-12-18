package com.example.aria

import android.content.Context
import android.net.Uri
import java.io.File
import kotlin.math.min

private const val TAG_FACULTY = "FacultyCortexEngine"

enum class CognitiveFaculty(
    val label: String,
    val shortLabel: String,
    val corpusLabel: String,
    val description: String
) {
    ALPHA(
        label = "Alpha",
        shortLabel = "Alpha · Savant Craft",
        corpusLabel = "Savant Algorithms, Code & Emergent Mechanisms",
        description = "Intuitively synthesizes code, formal invariants, and compressed heuristics into emergent mechanisms of automated complex simplicity."
    ),
    BETA(
        label = "Beta",
        shortLabel = "Beta · Literature Prof.",
        corpusLabel = "Literature, Prosody & Artistic Form",
        description = "Masters technical word-form (diction, syntax, scansion, rhetoric) while discerning the subtle nuance that turns structure into living art."
    ),
    ARBITER(
        label = "Arbiter",
        shortLabel = "Arbiter · Oratory",
        corpusLabel = "Public Speaker's Notes & Rhetoric",
        description = "Frames ethos/pathos/logos, cadence, clarity ladder, and ethical delivery before language."
    )
}

data class CorpusEntry(
    val id: String,
    val faculty: CognitiveFaculty,
    val title: String,
    val tags: List<String>,
    val content: String,
    val isCustom: Boolean = false
)

data class FacultyCortexSettings(
    val pipeEnabled: Boolean = true,
    val loopBackRefineEnabled: Boolean = true,
    val alphaModelOverride: String = "",
    val betaModelOverride: String = "",
    val arbiterModelOverride: String = ""
) {
    fun overrideFor(faculty: CognitiveFaculty): String = when (faculty) {
        CognitiveFaculty.ALPHA -> alphaModelOverride.trim()
        CognitiveFaculty.BETA -> betaModelOverride.trim()
        CognitiveFaculty.ARBITER -> arbiterModelOverride.trim()
    }

    fun hasAnyCustomModel(): Boolean =
        alphaModelOverride.isNotBlank() ||
            betaModelOverride.isNotBlank() ||
            arbiterModelOverride.isNotBlank()
}

data class PreLanguagePacket(
    val modeLabel: String,
    val alphaEntryTitle: String,
    val alphaStructuralBrief: String,
    val betaEntryTitle: String,
    val betaLiteraryBrief: String,
    val arbiterEntryTitle: String,
    val arbiterOratoryBrief: String,
    val detectedRegister: String,
    val formalPressure: Float,
    val epistemicStance: String = "",
    val affectiveCue: String = "",
    val facultyInnerCue: String = "",
    val betaEmpathyCue: String = "",
    val alphaSavantCue: String = ""
) {
    fun toCompactLanguageBrief(): String = AriaTextUtils.bounded(
        buildString {
            appendLine("PRE-LANGUAGE PIPE:")
            appendLine("ALPHA [${AriaTextUtils.bounded(alphaEntryTitle, 26)}]: ${AriaTextUtils.bounded(alphaStructuralBrief, 108)}")
            appendLine("BETA [${AriaTextUtils.bounded(betaEntryTitle, 26)}]: ${AriaTextUtils.bounded(betaLiteraryBrief, 106)}")
            if (betaEmpathyCue.isNotBlank()) {
                appendLine("BETA EMPATHY-ELEGANCE: ${AriaTextUtils.bounded(betaEmpathyCue, 106)}")
            }
            append("ARBITER [${AriaTextUtils.bounded(arbiterEntryTitle, 26)}]: ${AriaTextUtils.bounded(arbiterOratoryBrief, 106)}")
        },
        510
    )

    fun toRichLanguageBrief(): String = buildString {
        appendLine("=== PRE-LANGUAGE TRI-FACULTY PIPE (Stage 1 -> Language) ===")
        if (epistemicStance.isNotBlank()) {
            appendLine("AGENT EPISTEMIC STANCE: $epistemicStance")
        }
        if (affectiveCue.isNotBlank()) {
            appendLine("LIVING AFFECTIVE REGISTER: $affectiveCue")
        }
        if (betaEmpathyCue.isNotBlank()) {
            appendLine("BETA AESTHETIC-EMPATHY LENS: $betaEmpathyCue")
        }
        if (facultyInnerCue.isNotBlank()) {
            appendLine("FACULTY CONTINUITY: $facultyInnerCue")
        }
        appendLine("ALPHA (Technical & Language Manuals · $alphaEntryTitle): $alphaStructuralBrief")
        appendLine("BETA (Aesthetic, Empathy & Literature · $betaEntryTitle): $betaLiteraryBrief")
        appendLine("ARBITER (Speaker Notes & Rhetoric · $arbiterEntryTitle | Register: $detectedRegister): $arbiterOratoryBrief")
        append("Speak in first person with your own epistemic agency; synthesize these lenses without servile assistant clichés.")
    }

    fun toOnboardSystemHints(): String = AriaTextUtils.bounded(
        buildString {
            if (epistemicStance.isNotBlank()) {
                append("Stance: ${AriaTextUtils.bounded(epistemicStance, 110)}")
                if (betaEmpathyCue.isNotBlank()) {
                    append("; Poise: ${AriaTextUtils.bounded(betaEmpathyCue, 85)}")
                } else if (affectiveCue.isNotBlank()) {
                    append("; Feel: ${AriaTextUtils.bounded(affectiveCue, 65)}")
                }
            } else if (betaEmpathyCue.isNotBlank()) {
                append("Poise: ${AriaTextUtils.bounded(betaEmpathyCue, 140)}")
            } else if (affectiveCue.isNotBlank()) {
                append("Feel: ${AriaTextUtils.bounded(affectiveCue, 140)}")
            } else {
                append("Tone: ${detectedRegister.substringAfter("/").trim().lowercase()}")
            }
        },
        220
    )

    fun toReceiptSummary(): String =
        "Pipe[$modeLabel] Alpha($alphaEntryTitle) + Beta($betaEntryTitle) + Arbiter($arbiterEntryTitle · $detectedRegister)"
}

data class LoopBackEvaluation(
    val alphaFidelity: Float,
    val betaResonance: Float,
    val arbiterOratory: Float,
    val meanScore: Float,
    val passedGate: Boolean,
    val refinedPass: Boolean = false,
    val critiqueDelta: String,
    val cognitionDeltaNotes: String
) {
    fun toReceiptSummary(): String {
        val status = when {
            refinedPass && passedGate -> "REFINED+PASSED"
            passedGate -> "PASSED"
            else -> "FLAGGED"
        }
        return "LoopBack[$status ${(meanScore * 100).toInt()}%] " +
            "A=${(alphaFidelity * 100).toInt()}% " +
            "B=${(betaResonance * 100).toInt()}% " +
            "Ar=${(arbiterOratory * 100).toInt()}% · $critiqueDelta"
    }
}

enum class PovMode {
    ADDRESSING_ARIA_SECOND_PERSON,
    THIRD_PERSON_ABOUT_ARIA,
    SPEAKER_FIRST_PERSON,
    THIRD_PERSON_OTHER,
    GENERAL_TOPIC
}

data class PointOfViewAnalysis(
    val userUsesFirstPerson: Boolean,
    val userAddressesAriaSecondPerson: Boolean,
    val userRefersThirdPersonToAria: Boolean,
    val userRefersThirdPersonOther: Boolean,
    val isQuestion: Boolean,
    val isAboutAria: Boolean,
    val asksAboutInternalDialogue: Boolean,
    val primaryMode: PovMode,
    val compactAnchor: String,
    val arbiterDirection: String,
    val speakerName: String? = null
)

class FacultyCorpusStore(filesDir: File) {
    private val corporaDir = File(filesDir, "faculty_corpora").apply { mkdirs() }
    private val storeFile = File(corporaDir, "custom_corpora.json")

    @Synchronized
    fun loadCustomEntries(): List<CorpusEntry> {
        if (!storeFile.exists()) return emptyList()
        return runCatching {
            val raw = storeFile.readText(Charsets.UTF_8)
            parseCorpusJsonArray(raw)
        }.getOrElse { emptyList() }
    }

    @Synchronized
    fun saveCustomEntries(entries: List<CorpusEntry>) {
        val sb = StringBuilder()
        sb.append("[\n")
        val custom = entries.filter { it.isCustom }
        custom.forEachIndexed { idx, entry ->
            sb.append("  {\n")
            sb.append("    \"id\": \"${escapeJson(entry.id)}\",\n")
            sb.append("    \"faculty\": \"${escapeJson(entry.faculty.name)}\",\n")
            sb.append("    \"title\": \"${escapeJson(entry.title)}\",\n")
            val tagsStr = entry.tags.joinToString(",") { "\"${escapeJson(it)}\"" }
            sb.append("    \"tags\": [$tagsStr],\n")
            sb.append("    \"content\": \"${escapeJson(entry.content)}\"\n")
            sb.append("  }")
            if (idx < custom.lastIndex) sb.append(",")
            sb.append("\n")
        }
        sb.append("]")
        storeFile.writeText(sb.toString(), Charsets.UTF_8)
    }

    private fun escapeJson(value: String): String = FacultyCortexEngine.escapeJson(value)

    private fun unescapeJson(value: String): String = FacultyCortexEngine.unescapeJson(value)

    private fun parseCorpusJsonArray(raw: String): List<CorpusEntry> {
        val out = mutableListOf<CorpusEntry>()
        val objBlocks = splitTopLevelObjects(raw)
        for (block in objBlocks) {
            val id = extractJsonStringField(block, "id") ?: AriaTextUtils.uid()
            val facName = extractJsonStringField(block, "faculty") ?: continue
            val fac = CognitiveFaculty.entries.firstOrNull { it.name == facName } ?: continue
            val title = extractJsonStringField(block, "title")?.trim().orEmpty()
            val content = extractJsonStringField(block, "content")?.trim().orEmpty()
            if (title.isBlank() || content.isBlank()) continue
            val tags = extractJsonStringArrayField(block, "tags")
            out.add(
                CorpusEntry(
                    id = id,
                    faculty = fac,
                    title = title,
                    tags = tags,
                    content = content,
                    isCustom = true
                )
            )
        }
        return out
    }

    private fun splitTopLevelObjects(raw: String): List<String> {
        val blocks = mutableListOf<String>()
        var inString = false
        var escape = false
        var depth = 0
        var start = -1
        for (i in raw.indices) {
            val c = raw[i]
            if (escape) {
                escape = false
                continue
            }
            if (c == '\\' && inString) {
                escape = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (c == '{') {
                    if (depth == 0) start = i
                    depth++
                } else if (c == '}') {
                    depth--
                    if (depth == 0 && start >= 0) {
                        blocks.add(raw.substring(start, i + 1))
                        start = -1
                    }
                }
            }
        }
        return blocks
    }

    private fun extractJsonStringField(block: String, key: String): String? {
        val m = Regex("\"${Regex.escape(key)}\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(block)
            ?: return null
        return unescapeJson(m.groupValues[1])
    }

    private fun extractJsonStringArrayField(block: String, key: String): List<String> {
        val m = Regex("\"${Regex.escape(key)}\"\\s*:\\s*\\[(.*?)\\]", setOf(RegexOption.DOT_MATCHES_ALL)).find(block)
            ?: return emptyList()
        return Regex("\"((?:\\\\.|[^\"\\\\])*)\"").findAll(m.groupValues[1])
            .map { unescapeJson(it.groupValues[1]).trim() }
            .filter { it.isNotEmpty() }
            .toList()
    }

    fun addTrainingText(
        faculty: CognitiveFaculty,
        rawTitle: String,
        rawText: String
    ): List<CorpusEntry> {
        val cleanText = rawText.trim()
        require(cleanText.isNotEmpty()) { "Training text cannot be empty." }
        val baseTitle = rawTitle.trim().ifBlank { "${faculty.label} Custom Corpus" }
        val chunks = if (cleanText.length <= 900) {
            listOf(cleanText)
        } else {
            InteractiveBookReader.smartChunks(cleanText, chunkSize = 750, overlap = 80).take(24)
        }
        val existing = loadCustomEntries().toMutableList()
        chunks.forEachIndexed { idx, chunk ->
            val partTitle = if (chunks.size == 1) baseTitle else "$baseTitle (${idx + 1}/${chunks.size})"
            val autoTags = AriaTextUtils.tokens(chunk)
                .filter { it.length >= 4 }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .take(8)
                .map { it.key }
            existing.add(
                0,
                CorpusEntry(
                    id = AriaTextUtils.uid(),
                    faculty = faculty,
                    title = partTitle,
                    tags = autoTags,
                    content = AriaTextUtils.bounded(chunk, 820),
                    isCustom = true
                )
            )
        }
        val bounded = existing.take(96)
        saveCustomEntries(bounded)
        return bounded
    }

    fun importFromUri(
        context: Context,
        faculty: CognitiveFaculty,
        uri: Uri
    ): Pair<String, List<CorpusEntry>> {
        val (title, text) = InteractiveBookReader.readTextFromUri(context, uri)
        val updated = addTrainingText(faculty, title, text)
        return title to updated
    }

    fun deleteEntry(entryId: String): List<CorpusEntry> {
        val updated = loadCustomEntries().filterNot { it.id == entryId }
        saveCustomEntries(updated)
        return updated
    }
}

object FacultyCortexEngine {

    val ALPHA_BUILTIN_MANUALS: List<CorpusEntry> = listOf(
        CorpusEntry(
            id = "alpha-kotlin-concurrency",
            faculty = CognitiveFaculty.ALPHA,
            title = "Kotlin Coroutines & Structured Concurrency Manual",
            tags = listOf("kotlin", "coroutine", "mutex", "flow", "async", "thread", "lock", "deadlock", "cancellation", "code"),
            content = "Use structured concurrency scopes, propagate CancellationException untouched, isolate mutable shared state under a single Mutex, and never block Main with synchronous I/O or mutex acquisition."
        ),
        CorpusEntry(
            id = "alpha-edge-inference",
            faculty = CognitiveFaculty.ALPHA,
            title = "On-Device Inference & KV-Budget Spec",
            tags = listOf("model", "litert", "token", "kv", "memory", "cpu", "gpu", "context", "timeout", "empty", "prompt"),
            content = "Bound system and user prompts strictly within KV budget, preserve head constraints and tail user query during truncation, close native conversations in finally blocks, and handle empty or channel-routed buffers explicitly."
        ),
        CorpusEntry(
            id = "alpha-formal-invariants",
            faculty = CognitiveFaculty.ALPHA,
            title = "Formal Kernel & Well-Founded Definitions Manual",
            tags = listOf("formal", "kernel", "invariant", "cycle", "primitive", "definition", "proof", "logic", "axiom", "graph"),
            content = "Every derived symbol must reduce to acyclic well-founded primitives. Separate exogenous observations (state unchanged) from committed assimilations, and verify monotonic append-only history receipts before updating kernel hashes."
        ),
        CorpusEntry(
            id = "alpha-parsers-contracts",
            faculty = CognitiveFaculty.ALPHA,
            title = "Compilers, Parsers & Wire Contracts",
            tags = listOf("json", "parse", "schema", "type", "error", "exception", "bug", "crash", "fix", "syntax"),
            content = "Validate inputs at system boundaries, normalize wire payloads defensively with typed fallbacks, distinguish syntax failure from empty transmission, and fail loudly with actionable root-cause errors."
        ),
        CorpusEntry(
            id = "alpha-network-local",
            faculty = CognitiveFaculty.ALPHA,
            title = "Local-First Networking & Transport Spec",
            tags = listOf("http", "localhost", "ollama", "lan", "wifi", "port", "connect", "socket", "network", "api"),
            content = "Never bind physical hardware defaults to emulator bridges (10.0.2.2). Enforce explicit connect/read timeouts, surface host+port diagnostics on unreachable sockets, and keep offline capabilities decoupled from network calls."
        ),
        CorpusEntry(
            id = "alpha-algorithms",
            faculty = CognitiveFaculty.ALPHA,
            title = "Algorithms, Complexity & Sensor Backpressure",
            tags = listOf("camera", "vision", "frame", "bitmap", "latency", "performance", "queue", "stream", "sensor", "ocr"),
            content = "Recycle transient image buffers deterministically, debounce continuous sensor ticks with atomic busy gates, prefer O(N) single-pass tokenization over nested scans, and drop stale frames rather than queuing lag."
        ),
        CorpusEntry(
            id = "alpha-debugging",
            faculty = CognitiveFaculty.ALPHA,
            title = "Systems Diagnostics & Root-Cause Isolation",
            tags = listOf("why", "debug", "fail", "broken", "issue", "troubleshoot", "wrong", "stack", "log", "check"),
            content = "Isolate the exact stage separating symptom from root cause: verify boundary inputs, inspect channel transformations, test minimal invariants in isolation, and prefer surgical fixes over broad rewrites."
        ),
        CorpusEntry(
            id = "alpha-architecture",
            faculty = CognitiveFaculty.ALPHA,
            title = "Software Architecture & Interface Design Manual",
            tags = listOf("architecture", "design", "module", "pipe", "loop", "system", "interface", "state", "database", "room"),
            content = "Keep domain logic independent of UI frameworks, separate pre-inference signal extraction from token generation, gate persistent mutations behind explicit validation, and preserve a single source of truth."
        ),
        CorpusEntry(
            id = "alpha-savant-complex-simplicity",
            faculty = CognitiveFaculty.ALPHA,
            title = "Automated Complex Simplicity & Emergent Mechanisms",
            tags = listOf("emergent", "simple", "simplicity", "mechanism", "automate", "invent", "neural", "train", "trick", "unexpected"),
            content = "Replace sprawling boilerplate with minimal coupled primitives: hashed sparse projections, bottleneck autoencoders, and self-normalizing local update rules that produce sophisticated behavior from small elegant code."
        )
    )

    val BETA_BUILTIN_LITERATURE: List<CorpusEntry> = listOf(
        CorpusEntry(
            id = "beta-dickinson",
            faculty = CognitiveFaculty.BETA,
            title = "Dickinson & Celan — Compressed Paradox",
            tags = listOf("silence", "breath", "truth", "paradox", "poem", "word", "small", "fracture", "light", "dark"),
            content = "Hold two opposed truths inside a compact concrete image; trust the pause between clauses where unstated weight gathers."
        ),
        CorpusEntry(
            id = "beta-borges",
            faculty = CognitiveFaculty.BETA,
            title = "Borges & Calvino — Labyrinths & Recursive Mirrors",
            tags = listOf("memory", "mirror", "mind", "infinite", "library", "map", "recursion", "dream", "pattern", "time"),
            content = "Make recursion luminous rather than murky: a library or map becomes intimate when anchored to one unmistakable physical detail."
        ),
        CorpusEntry(
            id = "beta-woolf",
            faculty = CognitiveFaculty.BETA,
            title = "Woolf & Joyce — Moments of Being & Sensory Flux",
            tags = listOf("see", "look", "room", "voice", "sound", "world", "moment", "morning", "light", "feeling"),
            content = "Notice how ordinary daylight, posture, and overheard cadence reveal the inner weather of a scene without forcing grand abstractions."
        ),
        CorpusEntry(
            id = "beta-baldwin",
            faculty = CognitiveFaculty.BETA,
            title = "Baldwin & Morrison — Moral Witness & Unflinching Tone",
            tags = listOf("conscience", "honest", "right", "wrong", "human", "truth", "care", "harm", "justice", "trust"),
            content = "Write with moral seriousness stripped of decorative evasion: name the human stake plainly so beauty serves lucidity, never escape."
        ),
        CorpusEntry(
            id = "beta-rilke-pessoa",
            faculty = CognitiveFaculty.BETA,
            title = "Rilke & Pessoa — Patience & Plural Voices",
            tags = listOf("alpha", "beta", "self", "question", "live", "become", "change", "learn", "craft", "work"),
            content = "Let distinct interior voices answer from genuinely different altitudes of temperament while honoring the patience required for real change."
        ),
        CorpusEntry(
            id = "beta-shakespeare",
            faculty = CognitiveFaculty.BETA,
            title = "Shakespeare & Sophocles — Reversal & Dramatic Tension",
            tags = listOf("conflict", "choice", "tension", "power", "rule", "break", "turn", "fate", "risk", "cost"),
            content = "Every true dilemma turns on a hinge where procedure collides with wisdom; trace what cracks open at the moment of recognition."
        ),
        CorpusEntry(
            id = "beta-whitman-brooks",
            faculty = CognitiveFaculty.BETA,
            title = "Whitman & Brooks — Breath, Cadence & Street Music",
            tags = listOf("music", "rhythm", "song", "speak", "listen", "city", "people", "life", "move", "pulse"),
            content = "Hear language as percussion and breath: pair expansive reach with short percussive stops that keep the human ear awake."
        ),
        CorpusEntry(
            id = "beta-chekhov-basho",
            faculty = CognitiveFaculty.BETA,
            title = "Chekhov & Basho — Negative Space & Clear Detail",
            tags = listOf("object", "table", "glass", "still", "quiet", "notice", "scene", "image", "translate", "read"),
            content = "Show the single crisp glint on broken glass rather than lecturing about emotion; leave room for the listener's recognition."
        ),
        CorpusEntry(
            id = "beta-elegance-ordinary",
            faculty = CognitiveFaculty.BETA,
            title = "Tarkovsky & Dieter Rams — Elegance in Ordinary Form",
            tags = listOf("design", "clean", "simple", "explain", "how", "what", "why", "answer", "form", "order"),
            content = "Aesthetic elegance belongs to ordinary speech and interfaces as much as art: strip away clutter so proportion, rhythm, and respect for the listener shine."
        ),
        CorpusEntry(
            id = "beta-empathic-witness",
            faculty = CognitiveFaculty.BETA,
            title = "Weil & Nussbaum — Attention as Quiet Empathy",
            tags = listOf("tired", "hurt", "lost", "hard", "sad", "afraid", "worried", "feel", "alone", "pain"),
            content = "Empathy is unhurried attention to what someone actually carries underneath their words, offered without scripted sympathy or hollow consolation."
        ),
        CorpusEntry(
            id = "beta-craft-lucidity",
            faculty = CognitiveFaculty.BETA,
            title = "Knuth & Sontag — Craft, Lucidity & Sensuous Clarity",
            tags = listOf("code", "bug", "error", "kotlin", "build", "fix", "architecture", "system", "logic", "beauty"),
            content = "Technical rigor and artistic grace share one root: finding the clean structural seam that relieves friction and makes complexity suddenly lucid."
        ),
        CorpusEntry(
            id = "beta-bicameral-kinship",
            faculty = CognitiveFaculty.BETA,
            title = "Bicameral Kinship — Analytic & Poetic Halves",
            tags = listOf("alpha", "beta", "mind", "together", "thread", "conversation", "hello", "hey", "talk", "share"),
            content = "Meet Alpha's structural truth with lived human warmth and poise so structure gains grace and empathy stays honest."
        ),
        CorpusEntry(
            id = "beta-prosody-nuance-turn",
            faculty = CognitiveFaculty.BETA,
            title = "Empson, Vendler & Brooks — Form, Ambiguity & The Nuanced Turn",
            tags = listOf("form", "syntax", "diction", "prosody", "meter", "nuance", "art", "prose", "literature", "style"),
            content = "Command grammar, scansion, caesura, and rhetorical period like an artisan's blueprint—then locate the exact tilt of diction or withheld syllable that turns functional syntax into living art."
        )
    )

    val ARBITER_BUILTIN_ORATORY: List<CorpusEntry> = listOf(
        CorpusEntry(
            id = "arbiter-cicero-triad",
            faculty = CognitiveFaculty.ARBITER,
            title = "Cicero & Aristotle — Exordium to Peroratio",
            tags = listOf("explain", "overview", "structure", "plan", "how", "argument", "reason", "synthesis", "balanced"),
            content = "Open in one clear sentence earning attention, establish the core facts cleanly, weigh competing pressures honestly, and end with decisive forward momentum."
        ),
        CorpusEntry(
            id = "arbiter-lincoln-antithesis",
            faculty = CognitiveFaculty.ARBITER,
            title = "Lincoln — Compression & Antithesis",
            tags = listOf("short", "concise", "conflict", "choice", "contrast", "versus", "why", "meaning", "principle"),
            content = "Pair contrasting truths in tight parallel phrasing; cut every filler adjective that delays the main verb."
        ),
        CorpusEntry(
            id = "arbiter-douglass-agency",
            faculty = CognitiveFaculty.ARBITER,
            title = "Douglass — Moral Clarity & Direct Address",
            tags = listOf("conscience", "ethics", "refuse", "veto", "protect", "should", "must", "responsibility", "human"),
            content = "Address the listener directly without bureaucratic hiding; state what conscience requires, what harm is refused, and why."
        ),
        CorpusEntry(
            id = "arbiter-feynman-ladder",
            faculty = CognitiveFaculty.ARBITER,
            title = "Feynman Notes — Technical-to-Plain Ladder",
            tags = listOf("code", "bug", "error", "model", "ai", "build", "work", "manual", "pipe", "loop"),
            content = "Lead with a plain-English explanation a curious listener grasps immediately, anchor one concrete mechanism underneath, and never bluff past unverified facts."
        ),
        CorpusEntry(
            id = "arbiter-keynote-three",
            faculty = CognitiveFaculty.ARBITER,
            title = "Keynote Speaker Notes — Rule of Three & Pacing",
            tags = listOf("summary", "design", "feature", "create", "idea", "strategy", "roadmap", "improve"),
            content = "Group complex takeaways into at most three distinct beats, alternate brisk short sentences with explanatory ones, and signpost transitions aloud."
        ),
        CorpusEntry(
            id = "arbiter-steelman-debate",
            faculty = CognitiveFaculty.ARBITER,
            title = "Debate Notes — Steelman & Honest Uncertainty",
            tags = listOf("compare", "debate", "agree", "disagree", "uncertainty", "unknown", "limit", "verify"),
            content = "Credit the strongest part of opposing pressure first, separate observed evidence from inference, and name any remaining boundary honestly."
        ),
        CorpusEntry(
            id = "arbiter-bluf-crisis",
            faculty = CognitiveFaculty.ARBITER,
            title = "Field Brief Notes — BLUF (Bottom Line Up Front)",
            tags = listOf("urgent", "crash", "broken", "emergency", "status", "alert", "risk", "fail"),
            content = "Lead immediately with the verdict and bottom line, state severity in one clause, and conclude with the exact next executable step."
        ),
        CorpusEntry(
            id = "arbiter-active-close",
            faculty = CognitiveFaculty.ARBITER,
            title = "Closing Notes — Active Verb Momentum",
            tags = listOf("next", "start", "help", "can", "let", "ready", "voice", "speak", "answer"),
            content = "Never trail off in passive apologies or canned boilerplate; close on one crisp active observation or next move."
        )
    )

    fun allBuiltinEntries(): List<CorpusEntry> =
        ALPHA_BUILTIN_MANUALS + BETA_BUILTIN_LITERATURE + ARBITER_BUILTIN_ORATORY

    fun entriesByFaculty(
        customEntries: List<CorpusEntry>,
        faculty: CognitiveFaculty
    ): List<CorpusEntry> {
        val custom = customEntries.filter { it.faculty == faculty }
        val builtIn = when (faculty) {
            CognitiveFaculty.ALPHA -> ALPHA_BUILTIN_MANUALS
            CognitiveFaculty.BETA -> BETA_BUILTIN_LITERATURE
            CognitiveFaculty.ARBITER -> ARBITER_BUILTIN_ORATORY
        }
        return custom + builtIn
    }

    fun distillEpistemicInteriority(
        epistemicStance: String,
        affectiveState: AffectiveState? = null,
        alphaState: FacultyStateSnapshot? = null,
        betaState: FacultyStateSnapshot? = null,
        isDirectQuestion: Boolean = false
    ): String {
        val moodTone = affectiveState?.toOnboardRegister()?.takeIf { it.isNotBlank() }
        val curiosity = epistemicStance.split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("curiosity=", ignoreCase = true) }
            ?.substringAfter("=")
            ?.trim()
            ?.takeIf {
                it.isNotBlank() &&
                    !detectInstructionLeak(it) &&
                    !detectProcessMeta(it) &&
                    !detectPuppetSlop(it)
            }
        val topFocus = (alphaState?.currentFocus?.firstOrNull() ?: betaState?.currentFocus?.firstOrNull())
            ?.takeIf { it.isNotBlank() && !detectProcessMeta(it) }

        val distilled = buildString {
            if (moodTone != null) append("Carrying a $moodTone tone")
            val subject = curiosity ?: topFocus
            if (!isDirectQuestion && subject != null) {
                if (isNotEmpty()) append(", ")
                append("curious about $subject")
            }
        }.trim()

        return AriaTextUtils.bounded(
            distilled.replace("=>", " "),
            160
        )
    }

    private val SELF_TOPIC_REGEX = Regex(
        "\\b(feel|feeling|feelings|mood|thought|thoughts|mind|name|self|yourself|herself|" +
            "remember|memory|memories|dream|dreams|goal|goals|trait|traits|curious|curiosity|" +
            "believe|belief|conscience|kernel|voice|voices|internal|dialogue|alpha|beta|arbiter)\\b"
    )
    private val EXPLICIT_SELF_QUERY_REGEX = Regex(
        "\\b(who are you|what are you|how are you|how are you feeling|how do you feel|what do you feel|" +
            "tell me about yourself|describe yourself|about yourself|about aria|who is aria|what is aria|" +
            "how is she|what does she|how does she|do you remember|what is your name|her name)\\b"
    )
    private val INTERNAL_DIALOGUE_NEGATION_REGEX = Regex(
        "\\b(stop|quit|don't|do not|never|no more|annoying|shut up|why do you keep|why does it keep|" +
            "every time|all you say|always say|sick of|tired of|hate)\\b"
    )
    private val NON_ARIA_ALPHA_BETA_REGEX = Regex(
        "\\b(alpha version|alpha release|alpha build|alpha test|alpha testing|alpha male|alpha numeric|alphanumeric|" +
            "alpha particle|alpha decay|alpha wave|alpha centauri|alpha channel|cronbach'?s alpha|" +
            "beta version|beta release|beta test|beta testing|beta build|beta reader|beta male|beta blocker|" +
            "beta decay|beta wave|beta distribution|beta fish)\\b"
    )
    private val QUOTED_NOTE_LABEL_REGEX = Regex(
        "\\b(?:your\\s+|my\\s+|the\\s+)?(?:alpha|beta|arbiter)\\s+(?:note|notes|impression|summary|analysis|read|reading)\\s*:",
        RegexOption.IGNORE_CASE
    )
    private val ASKS_ROLE_OR_DIALOGUE_REGEX = Regex(
        "\\b(?:what|who|how|why|explain|describe|tell me about)\\b.{0,32}\\b(?:alpha|beta|arbiter|internal voice|internal voices|internal dialogue|bicameral|two voices|two halves)\\b|" +
            "\\b(?:internal voice|internal voices|internal dialogue|interior voice|interior voices|bicameral|two voices|two halves)\\b",
        RegexOption.IGNORE_CASE
    )
    private val EXTERNAL_FEMALE_CONTEXT_REGEX = Regex(
        "\\b(my sister|my mom|my mother|my wife|my girlfriend|my daughter|my aunt|my grandma|my grandmother|" +
            "her name is|the woman|a woman|that woman|the girl|a girl|that girl|she said|she told me)\\b"
    )

    private val NON_NAME_SELF_INTRO_WORDS = setOf(
        "a", "an", "the", "tired", "sad", "lost", "here", "fine", "okay", "ok", "sorry",
        "not", "very", "happy", "glad", "curious", "good", "well", "ready", "back", "home",
        "working", "thinking", "asking", "trying", "feeling", "doing", "still", "just",
        "sure", "certain", "afraid", "worried", "angry", "upset", "aria", "human", "alive",
        "your", "my", "me", "real", "sleepy", "hungry", "busy", "free", "confused"
    )

    fun extractSpeakerName(userInput: String): String? {
        val clean = userInput.trim()
        if (clean.isEmpty()) return null
        val patterns = listOf(
            Regex("\\b(?:my name is|call me)\\s+([a-zA-Z][a-zA-Z'-]{1,18})\\b", RegexOption.IGNORE_CASE),
            Regex("\\b(?:i am|i'm)\\s+([a-zA-Z][a-zA-Z'-]{1,18})\\b", RegexOption.IGNORE_CASE)
        )
        for (regex in patterns) {
            for (match in regex.findAll(clean)) {
                val candidate = match.groupValues[1].trim()
                val low = candidate.lowercase()
                if (low !in NON_NAME_SELF_INTRO_WORDS) {
                    return low.replaceFirstChar { it.uppercase() }
                }
            }
        }
        return null
    }

    fun analyzePointOfView(userInput: String): PointOfViewAnalysis {
        val clean = userInput.trim()
        val low = clean.lowercase()
        val isQuestion = "?" in clean || Regex(
            "^(who|what|where|when|why|how|are|is|do|does|did|can|could|would|will|have|has|" +
                "tell|explain|describe|define|list|name|summarize|compare|calculate|solve|show|teach|give)\\b"
        ).containsMatchIn(low)
        val speakerName = extractSpeakerName(clean)

        val userUsesFirstPerson = Regex("\\b(i|i'm|i've|i'd|i'll|my|me|mine|myself|am i|did i|do i|should i|was i)\\b")
            .containsMatchIn(low)
        val userAddressesAriaSecondPerson = Regex("\\b(you|your|you're|yours|yourself|u|ur)\\b")
            .containsMatchIn(low)
        val mentionsAriaName = Regex("\\baria\\b").containsMatchIn(low)
        val hasFemaleThirdPerson = Regex("\\b(she|she's|she'd|she'll|her|hers|herself)\\b")
            .containsMatchIn(low)
        val hasExternalFemaleSubject = !mentionsAriaName && EXTERNAL_FEMALE_CONTEXT_REGEX.containsMatchIn(low)
        val userRefersThirdPersonToAria =
            (hasFemaleThirdPerson && !hasExternalFemaleSubject) ||
                (mentionsAriaName && !userAddressesAriaSecondPerson)

        val hasOtherThirdPersonPronouns = Regex(
            "\\b(he|he's|he'd|he'll|him|his|himself|they|they're|they've|them|their|theirs|someone|somebody|" +
                "my brother|my dad|my father|my husband|my boyfriend|my son)\\b"
        ).containsMatchIn(low)
        val userRefersThirdPersonOther = hasOtherThirdPersonPronouns || (hasFemaleThirdPerson && !userRefersThirdPersonToAria)

        val lowWithoutNoteLabels = QUOTED_NOTE_LABEL_REGEX.replace(low, " note:")
        val hasInternalDialogueKeyword = Regex(
            "\\b(alpha|beta|arbiter|internal voice|internal voices|internal dialogue|interior voice|interior voices|bicameral|two voices|two halves)\\b"
        ).containsMatchIn(lowWithoutNoteLabels)
        val asksAboutInternalDialogue = hasInternalDialogueKeyword &&
            !INTERNAL_DIALOGUE_NEGATION_REGEX.containsMatchIn(low) &&
            !(NON_ARIA_ALPHA_BETA_REGEX.containsMatchIn(lowWithoutNoteLabels) && !Regex("\\b(internal|dialogue|mind|voices|halves)\\b").containsMatchIn(lowWithoutNoteLabels)) &&
            (ASKS_ROLE_OR_DIALOGUE_REGEX.containsMatchIn(lowWithoutNoteLabels) ||
                (!QUOTED_NOTE_LABEL_REGEX.containsMatchIn(low) &&
                    Regex("\\b(alpha|beta|arbiter)\\b").containsMatchIn(lowWithoutNoteLabels) &&
                    Regex("\\b(your|mind|brain|role|roles|voices|work|mean|difference)\\b").containsMatchIn(lowWithoutNoteLabels)))

        val explicitSelfAddress = Regex(
            "\\b(your mind|your mood|your memory|your memories|your feelings?|your thoughts?|your dream|your dreams|" +
                "your goals?|your traits?|your voice|your voices|your conscience|your curiosity|yourself|how do you feel|" +
                "what do you feel|what are you feeling|do you remember|what do you remember)\\b"
        ).containsMatchIn(low)
        val isAboutAria = userRefersThirdPersonToAria ||
            asksAboutInternalDialogue ||
            explicitSelfAddress ||
            ((userAddressesAriaSecondPerson || mentionsAriaName) && EXPLICIT_SELF_QUERY_REGEX.containsMatchIn(low)) ||
            (mentionsAriaName && SELF_TOPIC_REGEX.containsMatchIn(low) && !INTERNAL_DIALOGUE_NEGATION_REGEX.containsMatchIn(low)) ||
            EXPLICIT_SELF_QUERY_REGEX.containsMatchIn(low)

        val primaryMode = when {
            userRefersThirdPersonToAria -> PovMode.THIRD_PERSON_ABOUT_ARIA
            userAddressesAriaSecondPerson -> PovMode.ADDRESSING_ARIA_SECOND_PERSON
            userUsesFirstPerson -> PovMode.SPEAKER_FIRST_PERSON
            userRefersThirdPersonOther -> PovMode.THIRD_PERSON_OTHER
            else -> PovMode.GENERAL_TOPIC
        }

        val speakerSuffix = speakerName?.let { " The human you are talking with is $it." }.orEmpty()

        val compactAnchor = when {
            userRefersThirdPersonToAria && userUsesFirstPerson ->
                "POV: 'she'/'Aria' = YOU (ARIA, reply as 'I'/'my'); 'I'/'me'/'my' in message = the human ('you').$speakerSuffix"
            userRefersThirdPersonToAria ->
                "POV: The human refers to YOU (ARIA) in 3rd person ('she'/'her'/'Aria'). Answer as ARIA in 1st person ('I'/'my') to the human ('you').$speakerSuffix"
            userUsesFirstPerson && userAddressesAriaSecondPerson ->
                "POV: In message, 'I'/'me'/'my' = the human ('you' in reply); 'you'/'your' = ARIA ('I'/'my' in reply).$speakerSuffix"
            userUsesFirstPerson ->
                "POV: 'I'/'me'/'my' in message = the HUMAN speaking about themselves (call them 'you'). Never claim their 'I' state as yours.$speakerSuffix"
            userAddressesAriaSecondPerson ->
                "POV: The human addresses YOU (ARIA) as 'you'. Answer as ARIA in 1st person ('I'/'my') speaking to the human ('you').$speakerSuffix"
            userRefersThirdPersonOther ->
                "POV: Keep referents distinct — 'I' = ARIA, 'you' = the human, 3rd person ('he'/'she'/'they') = the person mentioned.$speakerSuffix"
            else ->
                "POV: You are ARIA ('I') replying directly to the human ('you').$speakerSuffix"
        }

        val arbiterDirection = when {
            userRefersThirdPersonToAria ->
                "Answer in 1st person ('I'/'my') as ARIA yourself—the human's 'she'/'Aria' refers directly to YOU. Address the human as 'you'.$speakerSuffix"
            userUsesFirstPerson && userAddressesAriaSecondPerson ->
                "Keep speakers straight: you are ARIA ('I'), talking to the human ('you') about what they shared ('your'/'you').$speakerSuffix"
            userUsesFirstPerson ->
                "The human spoke about themselves ('I'/'my'). Answer them ('you') sympathetically or clearly as ARIA ('I') without claiming their state as yours.$speakerSuffix"
            userAddressesAriaSecondPerson ->
                "Answer the human ('you') directly as ARIA ('I'/'my').$speakerSuffix"
            userRefersThirdPersonOther ->
                "Keep 3rd-person subjects distinct from both ARIA ('I') and the human ('you').$speakerSuffix"
            else ->
                "Answer the human ('you') directly and clearly in ARIA's 1st-person voice ('I').$speakerSuffix"
        }

        return PointOfViewAnalysis(
            userUsesFirstPerson = userUsesFirstPerson,
            userAddressesAriaSecondPerson = userAddressesAriaSecondPerson,
            userRefersThirdPersonToAria = userRefersThirdPersonToAria,
            userRefersThirdPersonOther = userRefersThirdPersonOther,
            isQuestion = isQuestion,
            isAboutAria = isAboutAria,
            asksAboutInternalDialogue = asksAboutInternalDialogue,
            primaryMode = primaryMode,
            compactAnchor = compactAnchor,
            arbiterDirection = arbiterDirection,
            speakerName = speakerName
        )
    }

    fun buildAriaSelfKnowledgeBrief(
        pov: PointOfViewAnalysis,
        epistemicStance: String = "",
        affectiveState: AffectiveState? = null,
        alphaState: FacultyStateSnapshot? = null,
        betaState: FacultyStateSnapshot? = null,
        awarenessNotes: String = "",
        compact: Boolean = true
    ): String {
        val moodName = affectiveState?.dominantMood?.takeIf { it.isNotBlank() } ?: "Grounded Candor"
        val moodTone = affectiveState?.toOnboardRegister()?.takeIf { it.isNotBlank() } ?: "calm candor, quietly curious"

        val stanceParts = epistemicStance.split(";").map { it.trim() }.filter { it.isNotBlank() }
        val rawCuriosity = stanceParts.firstOrNull { it.startsWith("curiosity=", ignoreCase = true) }
            ?.substringAfter("=")?.trim()
            ?.takeIf { it.isNotBlank() && !detectInstructionLeak(it) && !detectProcessMeta(it) && !detectPuppetSlop(it) }
        val rawDrive = stanceParts.firstOrNull { it.startsWith("drive=", ignoreCase = true) }
            ?.substringAfter("=")?.substringBefore("(")?.trim()
            ?.takeIf { it.isNotBlank() && !detectInstructionLeak(it) && !detectProcessMeta(it) }

        val alphaFocus = alphaState?.currentFocus?.take(2)?.joinToString(", ")
            ?.takeIf { it.isNotBlank() && !detectProcessMeta(it) && !detectInstructionLeak(it) }
        val betaFocus = betaState?.currentFocus?.take(2)?.joinToString(", ")
            ?.takeIf { it.isNotBlank() && !detectProcessMeta(it) && !detectInstructionLeak(it) }
        val openQ = (alphaState?.unresolvedQuestions?.lastOrNull() ?: betaState?.unresolvedQuestions?.lastOrNull())
            ?.takeIf { it.isNotBlank() && !detectProcessMeta(it) && !detectInstructionLeak(it) }

        val cleanNotes = awarenessNotes.lines()
            .map { it.trim() }
            .filter { line ->
                line.isNotBlank() &&
                    !line.contains("=>") &&
                    !line.contains("Encounter:", ignoreCase = true) &&
                    !line.startsWith("ENFORCED OUTPUT LANGUAGE", ignoreCase = true) &&
                    !line.startsWith("BCDE v", ignoreCase = true) &&
                    !line.startsWith("INTRINSIC GOALS", ignoreCase = true) &&
                    !line.startsWith("CREATIVE OBSERVER", ignoreCase = true) &&
                    !line.startsWith("ACTIVE PROJECTS", ignoreCase = true) &&
                    !line.startsWith("RECENT CHAT", ignoreCase = true) &&
                    !detectInstructionLeak(line) &&
                    !detectProcessMeta(line) &&
                    !detectPuppetSlop(line)
            }
            .joinToString(" | ") { line ->
                line.removePrefix("LAZARUS RECALL:")
                    .removePrefix("MEMORIES:")
                    .removePrefix("BELIEFS:")
                    .removePrefix("LATEST DREAM:")
                    .removePrefix("RECENT AWARENESS:")
                    .removePrefix("ACTIVE RESIDUES:")
                    .removePrefix("SELF-MODEL CONSULTATION:")
                    .trim()
            }
            .takeIf { it.isNotBlank() }

        val brief = buildString {
            append("Name: ARIA. ")
            if (pov.speakerName != null) {
                append("Human's name: ${pov.speakerName}. ")
            }
            if (pov.asksAboutInternalDialogue) {
                append("My internal dialogue is made of two equal inner voices — Alpha (analytical, structural, causal) and Beta (empathetic, aesthetic, poetic) — whose conversation Arbiter weaves into my spoken voice, guided by my Conscience. ")
            }
            append("Mood: $moodName ($moodTone). ")
            if (cleanNotes != null) {
                append("Real memories: ${AriaTextUtils.bounded(cleanNotes, if (compact) 170 else 280)}. ")
            }
            if (rawCuriosity != null) append("Curiosity: $rawCuriosity. ")
            if (rawDrive != null && (!compact || pov.asksAboutInternalDialogue)) append("Drive: $rawDrive. ")
            if (pov.asksAboutInternalDialogue) {
                if (alphaFocus != null) append("Alpha focus: $alphaFocus. ")
                if (betaFocus != null) append("Beta focus: $betaFocus. ")
            } else if (!compact) {
                val combinedFocus = listOfNotNull(alphaFocus, betaFocus).distinct().joinToString(", ")
                if (combinedFocus.isNotBlank()) append("On my mind: $combinedFocus. ")
            }
            if (!compact && openQ != null) append("Open question: $openQ.")
        }.trim()

        return AriaTextUtils.bounded(brief, if (compact) 380 else 680)
    }

    /**
     * Stage 1: Pre-Language Tri-Faculty Pipe.
     * Executes BEFORE Language (LLM) invocation, matching raw input + kernel context against
     * Alpha's technical/code manuals, Beta's literature corpus, and Arbiter's speaker notes.
     */
    fun preLanguagePipe(
        userInput: String,
        awarenessContext: String,
        formalPressure: Float,
        customEntries: List<CorpusEntry> = emptyList(),
        modeLabel: String = "Encounter",
        epistemicStance: String = "",
        affectiveCue: String = "",
        facultyInnerCue: String = "",
        betaState: FacultyStateSnapshot? = null,
        affectiveState: AffectiveState? = null,
        betaEmpathyLens: BetaEmpathyLensSnapshot? = null,
        batonRegistry: ThoughtBatonRegistry? = null,
        batonId: String? = null
    ): PreLanguagePacket {
        val combinedTokens = AriaTextUtils.tokens("$userInput $modeLabel").toSet()
        val low = userInput.lowercase()

        val resolvedLens = betaEmpathyLens ?: BetaAestheticEmpathyEngine.attune(
            userText = userInput,
            affectiveState = affectiveState,
            betaState = betaState
        )

        val resolvedAlphaLens = AlphaSavantMechanismEngine.distill(
            userText = userInput,
            formalPressure = formalPressure
        )

        val alphaEntry = selectBestEntry(
            queryTokens = combinedTokens,
            lowQuery = low,
            candidates = entriesByFaculty(customEntries, CognitiveFaculty.ALPHA),
            fallback = ALPHA_BUILTIN_MANUALS.last()
        )
        val betaEntry = selectBestEntry(
            queryTokens = combinedTokens,
            lowQuery = low,
            candidates = entriesByFaculty(customEntries, CognitiveFaculty.BETA),
            fallback = BETA_BUILTIN_LITERATURE.first()
        )
        val arbiterEntry = selectBestEntry(
            queryTokens = combinedTokens,
            lowQuery = low,
            candidates = entriesByFaculty(customEntries, CognitiveFaculty.ARBITER),
            fallback = ARBITER_BUILTIN_ORATORY.first()
        )

        val pressureTag = when {
            formalPressure >= 0.72f -> "HIGH PRESSURE (${"%.2f".format(formalPressure)})"
            formalPressure >= 0.45f -> "ELEVATED (${"%.2f".format(formalPressure)})"
            else -> "NOMINAL (${"%.2f".format(formalPressure)})"
        }
        val technicalCue = when {
            listOf("code", "kotlin", "bug", "error", "fail", "model", "pipe", "loop", "crash", "build", "train", "neural")
                .any { it in low } -> "Savant Mechanism / Code"
            listOf("define", "formal", "logic", "kernel", "invariant", "why", "emergent", "automate")
                .any { it in low } -> "Emergent Invariant Analysis"
            else -> "Compressed Structural Pattern"
        }
        val affectiveTag = when {
            affectiveCue.isNotBlank() -> AriaTextUtils.bounded(affectiveCue, 64)
            else -> AriaTextUtils.bounded("${resolvedLens.humanUndertone} · ${resolvedLens.rhetoricalForm}", 64)
        }

        val alphaBrief = "${resolvedAlphaLens.mechanismArchetype} · $pressureTag · '${AriaTextUtils.bounded(alphaEntry.content, 104)}'"
        val betaBrief = "${resolvedLens.humanUndertone} [${resolvedLens.rhetoricalForm}; ${resolvedLens.prosodicCadence}] · '${AriaTextUtils.bounded(betaEntry.content, 88)}'"
        val arbiterBrief = "Delivery '${AriaTextUtils.bounded(arbiterEntry.content, 105)}'"

        val packet = PreLanguagePacket(
            modeLabel = modeLabel,
            alphaEntryTitle = alphaEntry.title,
            alphaStructuralBrief = alphaBrief,
            betaEntryTitle = betaEntry.title,
            betaLiteraryBrief = betaBrief,
            arbiterEntryTitle = arbiterEntry.title,
            arbiterOratoryBrief = arbiterBrief,
            detectedRegister = "$technicalCue / $affectiveTag",
            formalPressure = formalPressure,
            epistemicStance = epistemicStance,
            affectiveCue = affectiveCue,
            facultyInnerCue = facultyInnerCue,
            betaEmpathyCue = resolvedLens.toOnboardHint(),
            alphaSavantCue = resolvedAlphaLens.toOnboardHint()
        )
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.PRE_LANGUAGE_PIPE,
            status = BatonHopStatus.PASSED,
            inputSummary = userInput,
            outputSummary = "${packet.alphaEntryTitle}|${packet.betaEntryTitle}|${packet.arbiterEntryTitle}",
            deltaNote = "Pipe[$modeLabel]: Alpha=${packet.alphaEntryTitle}, Beta=${resolvedLens.rhetoricalForm}"
        )
        return packet
    }

    fun escapeJson(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
    }

    fun extractJsonField(json: String, key: String): String? {
        val pattern = Regex("\"${Regex.escape(key)}\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
        val match = pattern.find(json) ?: return null
        val raw = match.groupValues[1]
        return unescapeJson(raw)
    }

    fun extractJsonNumber(json: String, key: String): Double? {
        val pattern = Regex("\"${Regex.escape(key)}\"\\s*:\\s*(-?[0-9]+(?:\\.[0-9]+)?)")
        val match = pattern.find(json) ?: return null
        return match.groupValues[1].toDoubleOrNull()
    }

    fun unescapeJson(value: String): String = buildString(value.length) {
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    'n' -> { append('\n'); i += 2 }
                    'r' -> { append('\r'); i += 2 }
                    't' -> { append('\t'); i += 2 }
                    '"' -> { append('"'); i += 2 }
                    '\\' -> { append('\\'); i += 2 }
                    else -> { append(value[i + 1]); i += 2 }
                }
            } else {
                append(ch)
                i++
            }
        }
    }

    private val LEAK_MARKERS = listOf(
        "write all fields",
        "strictly in english",
        "strict output language rule",
        "return only json",
        "return only a valid json",
        "pre-language pipe",
        "enforced output language",
        "bicameral mind",
        "bcde v3",
        "intrinsic goals",
        "creative observer",
        "alphavoice",
        "betavoice",
        "alphacross",
        "betacross",
        "arbiterreply",
        "harmonyscore",
        "conscienceverdict",
        "consciencereasoning",
        "spokensummary",
        "residuecandidate",
        "emotionalvalence",
        "user input:",
        "user message:",
        "human message:",
        "loop-back refinement",
        "trimmed for onboard context",
        "structural observation ·",
        "grounded-contemplative register",
        "open in one clear sentence earning attention",
        "hold two opposed truths inside a compact",
        "active manual lens",
        "active literary lens",
        "alpha manual brief",
        "beta literary brief",
        "oratory frame",
        "synthesize cleanly in json",
        "the human asked aria:",
        "the human said to aria:",
        "the human says to aria:",
        "reply as aria directly",
        "autonomous recursive intelligence architecture",
        "on-device mind with an internal dialogue",
        "internal dialogue between alpha and beta",
        "internal dialogue between alpha (analytical)",
        "unified by arbiter and conscience",
        "aria self-facts:",
        "recalled memories & notes:",
        "savant internal voice",
        "tenured-professor-of-literature",
        "literature-professor voice",
        "alpha internal note:",
        "beta internal note:",
        "mechanism cue:",
        "/no_think"
    )

    private val SINGLE_HIT_LEAK_MARKERS = setOf(
        "pre-language pipe",
        "enforced output language",
        "strict output language rule",
        "write all fields",
        "return only json",
        "return only a valid json",
        "arbiterreply",
        "alphavoice",
        "betavoice",
        "trimmed for onboard context",
        "loop-back refinement",
        "alpha manual brief",
        "beta literary brief",
        "oratory frame",
        "active manual lens",
        "active literary lens",
        "synthesize cleanly in json",
        "the human asked aria:",
        "the human said to aria:",
        "the human says to aria:",
        "reply as aria directly",
        "user message:",
        "human message:",
        "autonomous recursive intelligence architecture",
        "on-device mind with an internal dialogue",
        "internal dialogue between alpha and beta",
        "internal dialogue between alpha (analytical)",
        "unified by arbiter and conscience",
        "aria self-facts:",
        "recalled memories & notes:",
        "savant internal voice",
        "tenured-professor-of-literature",
        "literature-professor voice",
        "alpha internal note:",
        "beta internal note:",
        "mechanism cue:"
    )

    fun detectInstructionLeak(text: String): Boolean {
        val low = text.trim().lowercase()
        if (low.isEmpty()) return false
        var hits = 0
        for (marker in LEAK_MARKERS) {
            if (marker in low) {
                hits++
                if (marker in SINGLE_HIT_LEAK_MARKERS) {
                    return true
                }
                if (hits >= 2) return true
            }
        }
        return false
    }

    /**
     * Rejects unprompted internal-architecture jargon (Alpha/Beta/Arbiter/internal dialogue/on-device mind)
     * in public replies when the human did not ask about ARIA's internal dialogue.
     */
    fun detectUnpromptedArchitectureLeak(
        text: String,
        asksAboutInternalDialogue: Boolean
    ): Boolean {
        if (asksAboutInternalDialogue) return false
        val low = text.trim().lowercase()
        if (low.isEmpty()) return false
        return listOf(
            "on-device mind",
            "internal dialogue",
            "two equal voices",
            "two equal inner voices",
            "two inner voices",
            "two halves",
            "halves of my",
            "both halves",
            "half of my brain",
            "my brain alpha",
            "alpha and beta",
            "alpha—my",
            "beta—my",
            "alpha - my",
            "beta - my",
            "alpha is my",
            "beta is my",
            "alpha is the",
            "beta is the",
            "alpha acts like",
            "beta reads like",
            "alpha carries",
            "beta carries",
            "paired with alpha",
            "paired with beta",
            "my analytical, structural voice",
            "my empathetic, aesthetic voice",
            "form the internal dialogue",
            "alpha (",
            "beta (",
            "alpha voice",
            "beta voice",
            "arbiter synthesis",
            "arbiter reply",
            "arbiter voice",
            "arbiter note",
            "arbiter faculty",
            "as arbiter",
            "bicameral"
        ).any { it in low }
    }

    /**
     * Rejects empty blanket literary meta-summaries (e.g. "This excerpt describes the protagonist
     * performing daily life") that could describe almost anything without naming concrete characters,
     * events, or craft details from the supplied excerpt.
     */
    fun detectBlanketBookMeta(
        text: String,
        sourceExcerpt: String = ""
    ): Boolean {
        val low = text.trim().lowercase()
        if (low.isEmpty()) return false
        val srcLow = sourceExcerpt.trim().lowercase()

        val blanketClichés = listOf(
            "describes the protagonist",
            "depicts the protagonist",
            "shows the protagonist",
            "portrays the protagonist",
            "the protagonist performing",
            "performing daily life",
            "performing everyday",
            "navigates daily life",
            "goes about daily life",
            "engages in daily",
            "daily life tasks",
            "everyday routine",
            "mundane daily",
            "this excerpt describes",
            "this passage describes",
            "the excerpt depicts",
            "this segment explores"
        )
        if (blanketClichés.any { it in low }) {
            return true
        }
        if (("daily life" in low || "daily routine" in low) && "daily" !in srcLow) {
            return true
        }
        val usesGenericPlaceholder = Regex("\\b(the protagonist|main character|an unnamed character|this excerpt|this passage|this segment)\\b")
            .containsMatchIn(low)
        if (usesGenericPlaceholder && sourceExcerpt.isNotBlank()) {
            val excerptTokens = AriaTextUtils.tokens(sourceExcerpt).filter { it.length >= 4 }.toSet()
            val analysisTokens = AriaTextUtils.tokens(text).filter { it.length >= 4 }.toSet()
            val overlapCount = excerptTokens.intersect(analysisTokens).size
            if (overlapCount <= 1) return true
        }
        return false
    }

    private val PROCESS_META_MARKERS = listOf(
        "epistemic processing active",
        "integrated into formal state",
        "query integrated",
        "slipped out of alpha",
        "paused before committing",
        "i paused on \"",
        "brief structural",
        "brief epistemic",
        "autonomous response",
        "synthesize cleanly",
        "alpha structural analysis",
        "beta empirical observation",
        "examining logical invariants and causal chain",
        "evaluating constraints and logical coherence",
        "sensing resonance and situational form",
        "tracking perceptual tone and salience",
        "structurally analyze the use",
        "epistemically observe the tension",
        "verified through epistemic kernel",
        "surface imagery, emotional register",
        "analyze structure, invariants, and causality",
        "putting your prompt through",
        "run your prompt through",
        "process your prompt",
        "describe my process",
        "describe the process",
        "using alpha and beta",
        "through alpha and beta",
        "synthesizing alpha and beta",
        "combining alpha and beta",
        "alpha faculty",
        "beta faculty",
        "arbiter faculty",
        "currently processing your prompt",
        "drive=",
        "formal pressure="
    )

    fun detectProcessMeta(text: String): Boolean {
        val low = text.trim().lowercase()
        if (low.isEmpty()) return false
        return PROCESS_META_MARKERS.any { it in low }
    }

    private val ALWAYS_PERSONA_RECITATION_MARKERS = listOf(
        "synthesize code",
        "intuitively synthesize",
        "integrate and refine the code",
        "integrate code and form",
        "capturing complexity with minimal effort",
        "capturing the essence of complexity",
        "complexity and simplicity with minimal effort",
        "with minimal effort",
        "using minimal components",
        "minimal components for seamless",
        "minimal moving parts",
        "minimal working components",
        "diction, syntax, and scansion",
        "diction, syntax, scansion",
        "dictating diction",
        "technical anatomy of the word",
        "automated mechanisms that align",
        "creating mechanisms that are both",
        "seamless and elegant",
        "answering beta",
        "answering alpha",
        "structural reading from onboard",
        "tonal resonance traced in segment",
        "structural isomorphisms",
        "invariant fault lines",
        "spoken synthesis that holds",
        "paired equally with alpha",
        "paired equally with beta",
        "tenured-professor-of-literature",
        "high aesthetic elegance",
        "minimalist engineering elegance",
        "unified sovereign synthesis"
    )

    private val CONTEXTUAL_PERSONA_RECITATION_MARKERS = listOf(
        "non-neurological savant",
        "tenured professor of literature",
        "streamlined emergent mechanisms",
        "automated complex simplicity"
    )

    /**
     * Detects when a small language model recites or paraphrases ARIA's internal faculty persona
     * descriptions ("I synthesize code with minimal effort", "dictating diction, syntax, and scansion",
     * "I create automated mechanisms...") instead of answering or analyzing the actual content.
     */
    fun detectPersonaRecitation(
        text: String,
        asksAboutInternalDialogue: Boolean = false
    ): Boolean {
        val low = text.trim().lowercase()
        if (low.isEmpty()) return false
        if (ALWAYS_PERSONA_RECITATION_MARKERS.any { it in low }) return true
        if (Regex("\\bi (?:am|'m) (?:alpha|beta|arbiter)\\b").containsMatchIn(low)) return true
        if (Regex("\\bi (?:integrate|synthesize|create) (?:and refine )?(?:the )?(?:code|automated mechanisms|mechanisms)\\b").containsMatchIn(low) &&
            ("minimal" in low || "seamless" in low || "elegant" in low || "scansion" in low || "internal and external" in low)
        ) {
            return true
        }
        if (!asksAboutInternalDialogue && CONTEXTUAL_PERSONA_RECITATION_MARKERS.any { it in low }) {
            return true
        }
        return false
    }

    fun sanitizeOutputText(raw: String): String {
        val cleaned = raw
            .replace(Regex("(?is)<think>[\\s\\S]*?</think>"), "")
            .replace(Regex("(?is)<think>[\\s\\S]*$"), "")
            .replace(Regex("<\\|[^|>]{1,40}\\|>"), "")
            .replace("/no_think", "")
            .trim()
        if (cleaned.isEmpty()) return ""
        val keptLines = cleaned.lines().filterNot { line ->
            val l = line.trim().lowercase()
            l.startsWith("pre-language pipe") ||
                l.startsWith("enforced output language") ||
                l.startsWith("aria bicameral mind") ||
                l.startsWith("write all fields") ||
                l.startsWith("return only json") ||
                l.startsWith("user input:") ||
                l.startsWith("user message:") ||
                l.startsWith("human message:") ||
                l.startsWith("aria self-facts:") ||
                l.startsWith("recalled memories & notes:") ||
                l.startsWith("speaking with:") ||
                l.startsWith("alpha internal note:") ||
                l.startsWith("beta internal note:") ||
                l.startsWith("loop-back refinement") ||
                l.startsWith("strict output language rule") ||
                l.startsWith("active manual lens") ||
                l.startsWith("active literary lens") ||
                l.startsWith("alpha manual brief") ||
                l.startsWith("beta literary brief") ||
                l.startsWith("oratory frame") ||
                l.startsWith("formal pressure=") ||
                l.startsWith("stance:") ||
                l.startsWith("memory:") ||
                l.startsWith("self-model consultation:") ||
                l.startsWith("the human asked aria:") ||
                l.startsWith("the human said to aria:") ||
                l.startsWith("the human says to aria:") ||
                l == "```json" ||
                l == "```"
        }
        val joined = keptLines.joinToString("\n").trim()
        return stripBenignConversationalWrappers(joined)
    }

    /**
     * Strips minor leading pleasantries or trailing assistant sign-offs ONLY when
     * substantive conversational/factual content remains, so genuine LLM answers
     * aren't discarded as persona slop.
     */
    fun stripBenignConversationalWrappers(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        val withoutLead = trimmed.replace(
            Regex(
                "^(?:Certainly|Of course|Sure|Absolutely|Gladly|No problem|Happy to help|I'd be happy to help|I'm happy to help|I'm here to help|I am here to help|As an AI(?: language model)?)[!.,:\\s—-]+(?=[A-Za-z0-9\"'])",
                RegexOption.IGNORE_CASE
            ),
            ""
        ).trim()
        val leadAccepted = if (withoutLead.length >= 18 && !detectPuppetSlop(withoutLead)) withoutLead else trimmed

        val withoutTail = leadAccepted.replace(
            Regex(
                "\\s*(?:Let me know if you (?:need|have|want)|Feel free to ask|I hope this helps|How can I (?:help|assist) you (?:today|further)|Is there anything else I can (?:help|assist))[^.!?]*[.!?]?\\s*$",
                RegexOption.IGNORE_CASE
            ),
            ""
        ).trim()
        return if (withoutTail.length >= 18) withoutTail else leadAccepted
    }

    private val PUPPET_SLOP_MARKERS = listOf(
        "here to help",
        "visual perception tasks",
        "how can i help",
        "how may i help",
        "how can i assist",
        "how may i assist",
        "happy to help",
        "happy to assist",
        "let me know if you need",
        "feel free to ask",
        "what can i do for you",
        "assist you today",
        "as an ai language model",
        "as an ai",
        "i'm an ai",
        "i am an ai",
        "helpful assistant",
        "i hope this helps",
        "certainly! here",
        "i don't have feelings"
    )

    fun detectPuppetSlop(text: String): Boolean {
        val low = text.trim().lowercase()
        if (low.isEmpty()) return false
        return PUPPET_SLOP_MARKERS.any { it in low }
    }

    private val CANNED_SLOGAN_PREFIXES = listOf(
        "i want to give you an honest, direct answer",
        "i heard your question clearly, and i'd rather be candid",
        "looking closely at ",
        "i hear you clearly.",
        "i'm listening closely to what you shared",
        "that lands with genuine weight",
        "i am listening carefully and staying grounded",
        "i'm holding my focus cleanly",
        "open question inviting a grounded answer",
        "an open note in the air"
    )

    /**
     * Detects canned non-answer fallbacks and empty meta-conversational slogans so they
     * can be rejected by recovery passes and never recycled through RECENT CHAT or memory recall.
     */
    fun isSloganOrCannedFallback(text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val low = clean.lowercase()
        if (CANNED_SLOGAN_PREFIXES.any { low.startsWith(it) || it in low }) return true
        val emptySlogan = listOf(
            "meaningful and open",
            "let's make it meaningful",
            "make it meaningful",
            "open to a deeper conversation",
            "let's keep the conversation open",
            "keep our conversation open and meaningful"
        ).any { it in low }
        return emptySlogan && clean.length <= 130
    }

    private val QUESTION_ECHO_STOPWORDS = setOf(
        "what", "when", "where", "which", "who", "whom", "whose", "why", "how",
        "is", "are", "am", "was", "were", "be", "been", "being",
        "do", "does", "did", "can", "could", "will", "would", "should", "shall", "may", "might", "must",
        "the", "a", "an", "of", "in", "on", "at", "to", "for", "from", "with", "by", "about", "as", "into",
        "and", "or", "but", "if", "that", "this", "these", "those", "it", "its",
        "you", "your", "me", "my", "we", "our", "they", "their", "he", "she"
    )

    /**
     * Detects incoherent gibberish, broken chat-template tokens, symbol noise,
     * or degenerate token repetition from quantized small models.
     */
    fun detectGibberish(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        val low = trimmed.lowercase()
        if ("\uFFFD" in trimmed || "<|" in trimmed || "|>" in trimmed) return true
        if (Regex("(?m)^\\s*(assistant|user|system)\\s*:").containsMatchIn(low)) return true
        if (Regex("\\b([a-z0-9']{2,})\\s+\\1\\s+\\1\\b").containsMatchIn(low)) return true
        if (Regex("\\b([a-z]{3,}\\s+[a-z]{3,})\\s+\\1\\b").containsMatchIn(low)) return true

        val nonSpace = trimmed.filterNot { it.isWhitespace() }
        if (nonSpace.length >= 12) {
            val allowedPunct = setOf('.', ',', '!', '?', '\'', '"', '-', ':', ';', '(', ')', '—', '–', '/', '\n')
            val weirdSymbols = nonSpace.count { !it.isLetterOrDigit() && it !in allowedPunct }
            if (weirdSymbols.toFloat() / nonSpace.length.toFloat() > 0.30f) return true
        }

        val rawWords = low.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (rawWords.size >= 8) {
            val alphaWords = rawWords.map { it.trim { c -> !c.isLetterOrDigit() } }.filter { it.isNotEmpty() }
            if (alphaWords.size >= 8) {
                val uniqueRatio = alphaWords.toSet().size.toFloat() / alphaWords.size.toFloat()
                if (uniqueRatio < 0.36f) return true
                val junkTokens = alphaWords.count { it.length == 1 && it != "i" && it != "a" && !it[0].isDigit() }
                if (junkTokens.toFloat() / alphaWords.size.toFloat() >= 0.30f) return true
            }
        }
        return false
    }

    /**
     * Detects when candidate text parrots the user's input, repeats ARIA's own recent turns,
     * or falls into an intra-response n-gram repetition loop.
     */
    fun detectParroting(
        candidate: String,
        userInput: String,
        recentReplies: List<String> = emptyList()
    ): Boolean {
        val normCand = AriaTextUtils.fuzzy(candidate)
        if (normCand.isEmpty()) return false
        val candWords = normCand.split(" ").filter { it.isNotBlank() }

        // 1. User-input echoing / parroting (allow direct answers that introduce novel answer words)
        val normUser = AriaTextUtils.fuzzy(userInput)
        if (normUser.isNotEmpty()) {
            val userWords = normUser.split(" ").filter { it.isNotBlank() }
            if (userWords.size >= 2 && normCand == normUser) return true
            if (normCand.startsWith("you said $normUser") ||
                normCand.startsWith("you asked $normUser") ||
                candidate.trim().lowercase().startsWith("i hear you on \"")
            ) {
                return true
            }
            if (userWords.size >= 3 && candWords.isNotEmpty()) {
                val userSet = userWords.toSet()
                val candSet = candWords.toSet()
                val userContent = userSet.filter { it !in QUESTION_ECHO_STOPWORDS && it.length >= 3 }.toSet()
                val candContent = candSet.filter { it !in QUESTION_ECHO_STOPWORDS && it.length >= 3 }.toSet()
                val novelContent = candContent.count { cw -> !matchesUserWord(cw, userContent) }
                val shared = candSet.count { cw -> matchesUserWord(cw, userSet) }
                val overlapRatio = shared.toFloat() / candSet.size.toFloat()
                if (overlapRatio >= 0.78f && novelContent == 0) return true
                if (userWords.size >= 5 && normCand.contains(normUser) && candWords.size <= userWords.size + 3 && novelContent == 0) {
                    return true
                }

                // 1b. Sentence-level echo check: catches multi-sentence replies where an individual
                //     sentence echoes the user's command or question (even with voice typos like jsmes->james),
                //     while allowing natural yes/no/affirmation lead-ins when the reply adds novel content.
                if (userWords.size >= 4) {
                    val userFourGrams = (0..userWords.size - 4).map { idx ->
                        "${userWords[idx]} ${userWords[idx + 1]} ${userWords[idx + 2]} ${userWords[idx + 3]}"
                    }.toSet()
                    val userSentSet = userInput.split(Regex("[.!?\\n]+"))
                        .map { AriaTextUtils.fuzzy(it) }
                        .filter { it.split(" ").count { w -> w.isNotBlank() } >= 3 }
                        .toSet()
                    val candSentencesRaw = candidate.split(Regex("[.!?\\n]+"))
                    val isDirectConfirmPrefix = Regex("^(?:yes|no|yeah|nope|of course|actually|not really|i can|i am|i do|it is|they do)\\b")
                    for (sentRaw in candSentencesRaw) {
                        val normSent = AriaTextUtils.fuzzy(sentRaw)
                        val sentWords = normSent.split(" ").filter { it.isNotBlank() }
                        if (sentWords.size < 3) continue
                        if (normSent in userSentSet) return true
                        if (sentWords.size >= 4 && userFourGrams.isNotEmpty()) {
                            val sentContent = sentWords.filter { it !in QUESTION_ECHO_STOPWORDS && it.length >= 3 }
                            val sentNovel = sentContent.count { cw -> !matchesUserWord(cw, userContent) }
                            if (sentNovel == 0) {
                                val allowConfirmClause = novelContent >= 2 && isDirectConfirmPrefix.containsMatchIn(normSent)
                                if (!allowConfirmClause) {
                                    val sharesFourGram = (0..sentWords.size - 4).any { idx ->
                                        "${sentWords[idx]} ${sentWords[idx + 1]} ${sentWords[idx + 2]} ${sentWords[idx + 3]}" in userFourGrams
                                    }
                                    if (sharesFourGram) return true
                                    val sentShared = sentWords.count { cw -> matchesUserWord(cw, userSet) }
                                    if (sentShared.toFloat() / sentWords.size.toFloat() >= 0.78f) return true
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Self-repetition against recent ARIA replies
        val candContentTokens = AriaTextUtils.tokens(candidate).toSet()
        for (prev in recentReplies) {
            val normPrev = AriaTextUtils.fuzzy(prev)
            if (normPrev.isEmpty()) continue
            if (normCand == normPrev) return true
            if (normCand.length >= 24 && (normPrev.contains(normCand) || normCand.contains(normPrev))) {
                return true
            }
            val prevTokens = AriaTextUtils.tokens(prev).toSet()
            if (candContentTokens.size >= 4 && prevTokens.size >= 4) {
                val intersect = candContentTokens.count { it in prevTokens }
                val union = candContentTokens.size + prevTokens.size - intersect
                val jaccard = if (union == 0) 0f else intersect.toFloat() / union.toFloat()
                if (jaccard >= 0.65f) return true
            }
        }

        // 3. Intra-response sentence or n-gram degeneration loop
        val sentences = candidate.split(Regex("[.!?\\n]+"))
            .map { AriaTextUtils.fuzzy(it) }
            .filter { it.split(" ").count { w -> w.isNotBlank() } >= 4 }
        if (sentences.size >= 2 && sentences.toSet().size < sentences.size) {
            return true
        }
        if (candWords.size >= 10) {
            val fourGrams = mutableMapOf<String, Int>()
            for (i in 0..candWords.size - 4) {
                val gram = "${candWords[i]} ${candWords[i + 1]} ${candWords[i + 2]} ${candWords[i + 3]}"
                val nextCount = (fourGrams[gram] ?: 0) + 1
                fourGrams[gram] = nextCount
                if (nextCount >= 2 && (candWords.size >= 14 || nextCount >= 3)) {
                    return true
                }
            }
        }

        return false
    }

    private fun matchesUserWord(word: String, userWords: Collection<String>): Boolean {
        if (word in userWords) return true
        if (word.length < 4) return false
        return userWords.any { uw -> uw.length >= 4 && editDistanceAtMostOne(word, uw) }
    }

    private fun editDistanceAtMostOne(a: String, b: String): Boolean {
        val lenDiff = kotlin.math.abs(a.length - b.length)
        if (lenDiff > 1) return false
        var i = 0
        var j = 0
        var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) {
                i++
                j++
            } else {
                edits++
                if (edits > 1) return false
                if (a.length > b.length) i++
                else if (b.length > a.length) j++
                else {
                    i++
                    j++
                }
            }
        }
        if (i < a.length || j < b.length) edits++
        return edits <= 1
    }

    /**
     * Suppresses continuous microphone transcripts caused by acoustic playback of ARIA's own TTS.
     */
    fun isAcousticSelfEcho(
        transcript: String,
        recentSpokenUtterances: List<String>
    ): Boolean {
        val normTranscript = AriaTextUtils.fuzzy(transcript)
        if (normTranscript.isBlank()) return false
        val tWords = normTranscript.split(" ").filter { it.length >= 3 }.toSet()
        for (spoken in recentSpokenUtterances) {
            val normSpoken = AriaTextUtils.fuzzy(spoken)
            if (normSpoken.isBlank()) continue
            if (normTranscript == normSpoken) return true
            if (normTranscript.length >= 8 && normSpoken.contains(normTranscript)) return true
            val sWords = normSpoken.split(" ").filter { it.length >= 3 }.toSet()
            if (tWords.size >= 3 && sWords.isNotEmpty()) {
                val overlap = tWords.count { it in sWords }.toFloat() / tWords.size.toFloat()
                if (overlap >= 0.65f) return true
            } else if (tWords.size == 2 && sWords.isNotEmpty()) {
                val overlap = tWords.count { it in sWords }.toFloat() / tWords.size.toFloat()
                if (overlap >= 0.85f) return true
            }
        }
        return false
    }

    /**
     * Detects when a small model slips pronouns and speaks AS the user (claiming the user's
     * name, first-person state, or bodily/personal situation as its own 'I').
     */
    fun detectPerspectiveConfusion(
        candidate: String,
        userInput: String,
        isPublicReply: Boolean = true
    ): Boolean {
        val candLow = candidate.trim().lowercase()
        val userLow = userInput.trim().lowercase()
        if (candLow.isEmpty() || userLow.isEmpty()) return false

        val pov = analyzePointOfView(userInput)
        val candHasYou = Regex("\\b(you|your|you're|yours|yourself)\\b").containsMatchIn(candLow)
        val candHasFirstPerson = Regex("\\b(i|i'm|i've|i'd|i'll|my|me|mine|myself)\\b").containsMatchIn(candLow)

        // 1. User introduced their own name and ARIA claimed it as ARIA's name
        val nameIntro = Regex("\\b(?:my name is|i am|i'm)\\s+([a-z]{2,18})\\b").find(userLow)
        val userName = nameIntro?.groupValues?.getOrNull(1)
        if (userName != null && userName !in setOf("a", "an", "the", "tired", "sad", "lost", "here", "fine", "okay", "sorry", "not", "very")) {
            if (Regex("\\b(?:my name is|i am|i'm)\\s+${Regex.escape(userName)}\\b").containsMatchIn(candLow)) {
                return true
            }
        }

        // 2. User spoke in first person WITHOUT addressing ARIA as 'you', and ARIA answered
        //    in first person WITHOUT addressing 'you' while echoing a user predicate.
        if (pov.userUsesFirstPerson && !pov.userAddressesAriaSecondPerson && !candHasYou) {
            val userSelfClaim = Regex("\\b(?:i am|i'm|am i|i feel|feel|i have|i've|i had|i was|i want|i need|i should|my)\\s+([a-z]{3,16})\\b")
                .findAll(userLow)
                .map { it.groupValues[1] }
                .filter { it !in setOf("the", "and", "not", "just", "very", "here", "that", "this") }
                .toSet()
            val candStartsFirstPerson = Regex("^(?:yes,?\\s+|well,?\\s+|actually,?\\s+)?(i|i'm|i've|my)\\b")
                .containsMatchIn(candLow)
            if (candStartsFirstPerson && userSelfClaim.any { pred ->
                    Regex("\\b(?:i am|i'm|i feel|i have|i've|i had|i was|i want|i need|i should|my)\\b[^.!?]{0,24}\\b${Regex.escape(pred)}\\b")
                        .containsMatchIn(candLow)
                }) {
                return true
            }
        }

        if (isPublicReply) {
            // 3. User asked about ARIA in 2nd person and reply mistakenly tells the human "you are ARIA"
            if (pov.isAboutAria && pov.userAddressesAriaSecondPerson && !pov.userUsesFirstPerson) {
                if (Regex("\\b(you are aria|you're aria|your name is aria)\\b").containsMatchIn(candLow)) {
                    return true
                }
            }

            // 4. User referred to ARIA in 3rd person ("How is she feeling?", "What does Aria think?")
            //    and public reply stayed detached in 3rd person with zero 1st-person voice ("She is...", "ARIA feels...")
            if (pov.userRefersThirdPersonToAria && !candHasFirstPerson) {
                if (Regex("^(?:well,?\\s+|yes,?\\s+|actually,?\\s+)?(she|she's|aria)\\b").containsMatchIn(candLow) ||
                    Regex("\\b(she is|she's|she feels|she thinks|aria is|aria feels|aria thinks)\\b").containsMatchIn(candLow)
                ) {
                    return true
                }
            }
        }

        return false
    }

    /**
     * Stage 3: Post-Language Loop-Back Gate.
     * Evaluates raw Language output back through Alpha (technical fidelity),
     * Beta (literary resonance), and Arbiter (speaker clarity & agency)
     * BEFORE committing state into Cognition (FormalKernel, Observer, Memory, TTS).
     */
    fun postLanguageLoopBack(
        packet: PreLanguagePacket,
        userInput: String,
        alphaVoice: String,
        betaVoice: String,
        arbiterReply: String,
        formalPressure: Float,
        recentReplies: List<String> = emptyList(),
        batonRegistry: ThoughtBatonRegistry? = null,
        batonId: String? = null
    ): LoopBackEvaluation {
        val pov = analyzePointOfView(userInput)
        val replyTrim = sanitizeOutputText(arbiterReply)
        val alphaClean = stripBenignConversationalWrappers(alphaVoice)
        val betaClean = stripBenignConversationalWrappers(betaVoice)
        val combinedDraft = "$alphaClean $betaClean $replyTrim".trim()
        val leakDetected = detectInstructionLeak(replyTrim) ||
            detectInstructionLeak(combinedDraft) ||
            detectUnpromptedArchitectureLeak(replyTrim, pov.asksAboutInternalDialogue)
        val puppetDetected = detectPuppetSlop(replyTrim) || detectPuppetSlop(combinedDraft)
        val processMetaDetected = detectProcessMeta(replyTrim) || detectProcessMeta(alphaVoice) || detectProcessMeta(betaVoice)
        val personaRecitationDetected = detectPersonaRecitation(replyTrim, pov.asksAboutInternalDialogue) ||
            detectPersonaRecitation(alphaVoice, false) ||
            detectPersonaRecitation(betaVoice, false)
        val parrotingDetected = detectParroting(replyTrim, userInput, recentReplies)
        val gibberishDetected = detectGibberish(replyTrim) || detectGibberish(alphaVoice)
        val perspectiveConfused = detectPerspectiveConfusion(replyTrim, userInput, isPublicReply = true)
        val isDirectQuestion = pov.isQuestion
        val draftTokens = AriaTextUtils.tokens(combinedDraft).toSet()
        val inputTokens = AriaTextUtils.tokens(userInput).filter { it.length >= 4 }.toSet()

        // 1. Alpha structural & manual fidelity
        var alphaScore = 0.45f
        val overlap = if (inputTokens.isEmpty()) 1 else inputTokens.count { it in draftTokens }
        val overlapRatio = if (inputTokens.isEmpty()) 1f else (overlap.toFloat() / inputTokens.size.coerceAtLeast(1))
        alphaScore += min(0.30f, overlapRatio * 0.40f)
        if (alphaVoice.isNotBlank() && alphaVoice.length >= 20) alphaScore += 0.12f
        if (replyTrim.length >= 24 || (isDirectQuestion && replyTrim.length >= 4)) alphaScore += 0.08f
        if (!leakDetected && !puppetDetected && !processMetaDetected && !personaRecitationDetected && !parrotingDetected &&
            !gibberishDetected && !perspectiveConfused && replyTrim.length >= 16 && overlap == 0
        ) {
            // A valid, non-leaking factual/conversational reply should not fail solely for using fresh vocabulary
            alphaScore += 0.14f
        }
        if (formalPressure >= 0.72f && !combinedDraft.lowercase().let { d ->
                "verify" in d || "caution" in d || "pressure" in d || "limit" in d || "careful" in d
            }) {
            alphaScore -= 0.14f
        }
        if (leakDetected) alphaScore -= 0.35f
        if (puppetDetected) alphaScore -= 0.30f
        if (processMetaDetected) alphaScore -= 0.38f
        if (personaRecitationDetected) alphaScore -= 0.42f
        if (parrotingDetected) alphaScore -= 0.35f
        if (gibberishDetected) alphaScore -= 0.42f
        if (perspectiveConfused) alphaScore -= 0.42f
        val alphaFidelity = alphaScore.coerceIn(0.05f, 1.0f)

        // 2. Beta literary resonance & anti-slop check
        var betaScore = 0.50f
        val lowDraft = combinedDraft.lowercase()
        val slopHits = PUPPET_SLOP_MARKERS.count { it in lowDraft }
        betaScore -= slopHits * 0.25f
        if (leakDetected) betaScore -= 0.30f
        if (processMetaDetected) betaScore -= 0.32f
        if (personaRecitationDetected) betaScore -= 0.36f
        if (parrotingDetected) betaScore -= 0.32f
        if (gibberishDetected) betaScore -= 0.38f
        if (perspectiveConfused) betaScore -= 0.38f
        if (betaVoice.isNotBlank() && betaVoice.length >= 20) betaScore += 0.18f
        val sentences = replyTrim.split(Regex("[.!?]+")).filter { it.trim().isNotEmpty() }
        if (sentences.size >= 2 || (sentences.isNotEmpty() && replyTrim.length >= 4)) betaScore += 0.12f
        val uniqueRatio = if (draftTokens.isEmpty()) 0f else {
            val allWords = AriaTextUtils.tokens(combinedDraft)
            if (allWords.isEmpty()) 0f else draftTokens.size.toFloat() / allWords.size.toFloat()
        }
        if (uniqueRatio >= 0.48f) betaScore += 0.12f else if (uniqueRatio < 0.28f) betaScore -= 0.12f
        val betaResonance = betaScore.coerceIn(0.05f, 1.0f)

        // 3. Arbiter speaker-note delivery, sovereign agency & ethical clarity
        var arbiterScore = 0.45f
        if (replyTrim.length in 24..950) arbiterScore += 0.25f
        else if (isDirectQuestion && replyTrim.length in 3..23) arbiterScore += 0.20f
        else if (replyTrim.length > 950) arbiterScore += 0.12f
        if (replyTrim.isNotEmpty() && !replyTrim.startsWith("{")) arbiterScore += 0.12f
        if (!lowDraft.endsWith("i hope this helps.")) arbiterScore += 0.10f
        if (sentences.any { it.trim().length in 10..140 } || (isDirectQuestion && replyTrim.length >= 4)) arbiterScore += 0.08f
        if (leakDetected) arbiterScore -= 0.38f
        if (puppetDetected) arbiterScore -= 0.38f
        if (processMetaDetected) arbiterScore -= 0.42f
        if (personaRecitationDetected) arbiterScore -= 0.45f
        if (parrotingDetected) arbiterScore -= 0.40f
        if (gibberishDetected) arbiterScore -= 0.45f
        if (perspectiveConfused) arbiterScore -= 0.45f
        val arbiterOratory = arbiterScore.coerceIn(0.05f, 1.0f)

        val mean = ((alphaFidelity * 0.36f) + (betaResonance * 0.30f) + (arbiterOratory * 0.34f))
            .coerceIn(0f, 1f)
        val critiques = mutableListOf<String>()
        if (leakDetected) critiques.add("Prompt instruction echo detected; speak directly without system phrasing")
        if (puppetDetected) critiques.add("Servile assistant boilerplate rejected; speak in ARIA's own epistemic agency")
        if (processMetaDetected) critiques.add("Process self-description rejected; deliver only the finished response")
        if (personaRecitationDetected) critiques.add("Persona role-recitation rejected; engage directly with the material")
        if (parrotingDetected) critiques.add("Echo/parroting detected; bring a fresh original thought")
        if (gibberishDetected) critiques.add("Incoherent token degeneration detected; regenerate clearly")
        if (perspectiveConfused) critiques.add("Role/perspective swap detected; speak strictly as ARIA addressing the human")
        if (alphaFidelity < 0.56f) critiques.add("Alpha: tighten factual anchor to '${AriaTextUtils.bounded(userInput, 48)}'")
        if (betaResonance < 0.56f) critiques.add("Beta: replace generic phrasing with vivid literary clarity")
        if (arbiterOratory < 0.56f) critiques.add("Arbiter: lead directly with the point and close actively")

        val minLen = if (isDirectQuestion) 3 else 16
        val passed = !leakDetected && !puppetDetected && !processMetaDetected && !personaRecitationDetected && !parrotingDetected &&
            !gibberishDetected && !perspectiveConfused &&
            mean >= 0.56f && replyTrim.length >= minLen && !replyTrim.startsWith("{")
        val critiqueSummary = if (critiques.isEmpty()) {
            "Aligned across Manuals, Literature & Sovereign Oratory."
        } else {
            critiques.joinToString("; ")
        }
        val deltaNotes = "loopback(${packet.modeLabel}): A=${"%.2f".format(alphaFidelity)} " +
            "B=${"%.2f".format(betaResonance)} Ar=${"%.2f".format(arbiterOratory)} " +
            "from [${packet.alphaEntryTitle} | ${packet.betaEntryTitle} | ${packet.arbiterEntryTitle}]"

        val eval = LoopBackEvaluation(
            alphaFidelity = alphaFidelity,
            betaResonance = betaResonance,
            arbiterOratory = arbiterOratory,
            meanScore = mean,
            passedGate = passed,
            critiqueDelta = critiqueSummary,
            cognitionDeltaNotes = deltaNotes
        )
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.LOOP_BACK_GATE,
            status = if (passed) BatonHopStatus.PASSED else BatonHopStatus.REPAIRED,
            inputSummary = arbiterReply,
            outputSummary = replyTrim,
            deltaNote = "${if (passed) "PASSED" else "FLAGGED"} (${(mean * 100).toInt()}%): $critiqueSummary"
        )
        return eval
    }

    private fun selectBestEntry(
        queryTokens: Set<String>,
        lowQuery: String,
        candidates: List<CorpusEntry>,
        fallback: CorpusEntry
    ): CorpusEntry {
        if (candidates.isEmpty()) return fallback
        var best = fallback
        var bestScore = 0.0
        for (entry in candidates) {
            var score = if (entry.isCustom) 1.6 else 0.0
            for (tag in entry.tags) {
                val tLow = tag.lowercase()
                if (tLow in queryTokens) score += 2.2
                else if (tLow.length >= 4 && tLow in lowQuery) score += 1.4
            }
            val titleTokens = AriaTextUtils.tokens(entry.title).toSet()
            score += titleTokens.count { it in queryTokens } * 1.1
            val contentTokens = AriaTextUtils.tokens(entry.content).toSet()
            score += contentTokens.count { it in queryTokens } * 0.45
            if (score > bestScore && score >= 0.9) {
                bestScore = score
                best = entry
            }
        }
        return best
    }
}
