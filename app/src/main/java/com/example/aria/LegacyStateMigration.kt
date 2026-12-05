package com.example.aria

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max

data class LegacyMemoryRecord(
    val content: String,
    val modality: String,
    val importance: Float,
    val emotionalValence: Float,
    val tags: List<String>,
    val provenance: String,
    val createdAt: Long
)

data class LegacyResidueRecord(
    val text: String,
    val source: String,
    val intensity: Float,
    val emotionalValence: Float,
    val tags: List<String>,
    val status: String,
    val resolved: Boolean,
    val visits: Int,
    val timestamp: Long
)

data class LegacyBeliefRecord(
    val content: String,
    val confidence: Float,
    val provenance: String,
    val revision: Int,
    val tags: List<String>,
    val status: String,
    val createdAt: Long
)

data class LegacyTraitRecord(
    val id: String,
    val label: String,
    val strength: Float,
    val origin: String,
    val evidence: Int,
    val notes: String,
    val updatedAt: Long
)

data class LegacyInterestRecord(
    val id: String,
    val topic: String,
    val weight: Float,
    val origin: String,
    val sightings: Int,
    val lastSeenAt: Long,
    val notes: String
)

data class LegacyGoalRecord(
    val id: String,
    val description: String,
    val priority: Float,
    val origin: String,
    val progress: Float,
    val active: Boolean,
    val formalLink: String,
    val notes: String,
    val createdAt: Long
)

data class LegacySymbolRecord(
    val name: String,
    val defined: Boolean,
    val expression: String,
    val origin: String,
    val tags: List<String>,
    val introducedAt: Long
)

data class LegacyReceiptRecord(
    val n: Int,
    val priorKernelHash: String,
    val prompt: String,
    val certificate: String,
    val successorStateHash: String,
    val response: String,
    val timestamp: Long,
    val kind: String
)

data class LegacyDreamRecord(
    val dreamText: String,
    val insight: String?,
    val timestamp: Long
)

data class LegacySharedHubRecord(
    val exchangeId: String,
    val sender: String,
    val recipient: String,
    val kind: String,
    val content: String,
    val status: String,
    val harmonyScore: Float,
    val timestamp: Long
)

data class LegacyConversationRecord(
    val userPrompt: String,
    val arbiterReply: String,
    val alphaVoice: String,
    val betaVoice: String,
    val alphaCross: String,
    val betaCross: String,
    val harmonyScore: Float,
    val conscienceVerdict: String,
    val conscienceReasoning: String,
    val isDeepMode: Boolean,
    val modalityTag: String,
    val timestamp: Long
)

data class LegacyConscienceRecord(
    val action: String,
    val verdict: String,
    val reasoning: String,
    val timestamp: Long
)

data class LegacyProjectRecord(
    val id: String,
    val title: String,
    val description: String,
    val progress: Float,
    val status: String,
    val nextAction: String,
    val stepsSummary: String,
    val createdAt: Long
)

data class LegacyStakesPatch(
    val integrity: Float? = null,
    val trust: Float? = null,
    val refusals: Int? = null,
    val recoveries: Int? = null,
    val formalStepN: Int? = null
)

data class ParsedStateSnapshot(
    val versionLabel: String,
    val sourceLabel: String,
    val createdAt: Long,
    val stakes: LegacyStakesPatch,
    val memories: List<LegacyMemoryRecord>,
    val residues: List<LegacyResidueRecord>,
    val beliefs: List<LegacyBeliefRecord>,
    val traits: List<LegacyTraitRecord>,
    val interests: List<LegacyInterestRecord>,
    val goals: List<LegacyGoalRecord>,
    val symbols: List<LegacySymbolRecord>,
    val receipts: List<LegacyReceiptRecord>,
    val lostItems: List<String>,
    val dreams: List<LegacyDreamRecord>,
    val sharedHub: List<LegacySharedHubRecord>,
    val conversation: List<LegacyConversationRecord>,
    val conscienceRecords: List<LegacyConscienceRecord>,
    val projects: List<LegacyProjectRecord>
)

data class MergedLegacyPlan(
    val versionLabels: List<String>,
    val stakes: LegacyStakesPatch,
    val memories: List<LegacyMemoryRecord>,
    val residues: List<LegacyResidueRecord>,
    val beliefs: List<LegacyBeliefRecord>,
    val traits: List<LegacyTraitRecord>,
    val interests: List<LegacyInterestRecord>,
    val goals: List<LegacyGoalRecord>,
    val symbols: List<LegacySymbolRecord>,
    val receipts: List<LegacyReceiptRecord>,
    val lostItems: List<String>,
    val dreams: List<LegacyDreamRecord>,
    val sharedHub: List<LegacySharedHubRecord>,
    val conversation: List<LegacyConversationRecord>,
    val conscienceRecords: List<LegacyConscienceRecord>,
    val projects: List<LegacyProjectRecord>
)

/**
 * Multi-version state.json parser & merger supporting all prior ARIA / Bicameral Mind schemas:
 * - Signed ARIA v3.2 migration packages ({ manifest, state })
 * - Raw BCDE v1 / v2 / v3 / v3.1 / v3.2 state.json snapshots (snake_case or camelCase)
 * - Lazarus JSON exports ({ journal, ... })
 * - Combined bundles ([state1, state2, ...] or { versions / states / snapshots / lineage: [...] })
 */
object LegacyStateMigration {

    fun parseAnyStateJson(
        rawText: String,
        sourceLabel: String = "state.json",
        fallbackNowMs: Long = System.currentTimeMillis()
    ): Result<List<ParsedStateSnapshot>> {
        val clean = rawText.trim().trimStart('\uFEFF')
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException("$sourceLabel is empty."))
        }
        return runCatching {
            val out = mutableListOf<ParsedStateSnapshot>()
            val singleJsonDoc = isSingleCompleteJsonDocument(clean)
            val ndjsonLines = if (!singleJsonDoc) {
                clean.lineSequence()
                    .map { it.trim() }
                    .filter { isSingleCompleteJsonObject(it) }
                    .toList()
            } else {
                emptyList()
            }
            when {
                ndjsonLines.size >= 2 -> {
                    val mergedNdjson = buildLazarusNdjsonObject(ndjsonLines)
                    out.addAll(extractSnapshotsFromObject(mergedNdjson, sourceLabel, fallbackNowMs))
                }
                clean.startsWith("[") -> {
                    val arr = JSONArray(clean)
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val stateObj = unwrapSignedIfNeeded(item, "$sourceLabel#${i + 1}")
                        out.addAll(extractSnapshotsFromObject(stateObj, "$sourceLabel#${i + 1}", fallbackNowMs))
                    }
                }
                clean.startsWith("{") -> {
                    val root = JSONObject(clean)
                    val stateObj = unwrapSignedIfNeeded(root, sourceLabel)
                    out.addAll(extractSnapshotsFromObject(stateObj, sourceLabel, fallbackNowMs))
                }
                else -> {
                    throw IllegalArgumentException("$sourceLabel is not valid JSON (expected '{', '[', or JSON lines).")
                }
            }
            if (out.isEmpty()) {
                throw IllegalArgumentException("No recognizable ARIA / Bicameral Mind fields found in $sourceLabel.")
            }
            out
        }
    }

    fun mergeSnapshots(snapshots: List<ParsedStateSnapshot>): MergedLegacyPlan {
        val versions = linkedSetOf<String>()
        val memoryByKey = linkedMapOf<String, LegacyMemoryRecord>()
        val residueByKey = linkedMapOf<String, LegacyResidueRecord>()
        val beliefByKey = linkedMapOf<String, LegacyBeliefRecord>()
        val traitById = linkedMapOf<String, LegacyTraitRecord>()
        val interestById = linkedMapOf<String, LegacyInterestRecord>()
        val goalById = linkedMapOf<String, LegacyGoalRecord>()
        val symbolByName = linkedMapOf<String, LegacySymbolRecord>()
        val receipts = mutableListOf<LegacyReceiptRecord>()
        val receiptSigSeen = hashSetOf<String>()
        val lostItems = linkedSetOf<String>()
        val dreamByKey = linkedMapOf<String, LegacyDreamRecord>()
        val hubByKey = linkedMapOf<String, LegacySharedHubRecord>()
        val convByKey = linkedMapOf<String, LegacyConversationRecord>()
        val conscienceByKey = linkedMapOf<String, LegacyConscienceRecord>()
        val projectByKey = linkedMapOf<String, LegacyProjectRecord>()

        var latestIntegrity: Float? = null
        var latestTrust: Float? = null
        var maxRefusals: Int? = null
        var maxRecoveries: Int? = null
        var maxStepN: Int? = null

        for (snap in snapshots) {
            versions.add(snap.versionLabel)
            snap.stakes.integrity?.let { latestIntegrity = it }
            snap.stakes.trust?.let { latestTrust = it }
            snap.stakes.refusals?.let { r -> maxRefusals = max(maxRefusals ?: 0, r) }
            snap.stakes.recoveries?.let { r -> maxRecoveries = max(maxRecoveries ?: 0, r) }
            snap.stakes.formalStepN?.let { s -> maxStepN = max(maxStepN ?: 0, s) }

            for (m in snap.memories) {
                val key = canonicalKey(m.content)
                if (key.isEmpty()) continue
                val existing = memoryByKey[key]
                memoryByKey[key] = if (existing == null) m else existing.copy(
                    importance = max(existing.importance, m.importance),
                    createdAt = minOf(existing.createdAt, m.createdAt)
                )
            }
            for (r in snap.residues) {
                val key = canonicalKey(r.text)
                if (key.isEmpty()) continue
                val existing = residueByKey[key]
                residueByKey[key] = if (existing == null) r else existing.copy(
                    intensity = max(existing.intensity, r.intensity),
                    visits = max(existing.visits, r.visits)
                )
            }
            for (b in snap.beliefs) {
                val key = canonicalKey(b.content)
                if (key.isEmpty()) continue
                val existing = beliefByKey[key]
                beliefByKey[key] = if (existing == null) b else existing.copy(
                    confidence = max(existing.confidence, b.confidence),
                    revision = max(existing.revision, b.revision)
                )
            }
            for (t in snap.traits) {
                val existing = traitById[t.id]
                traitById[t.id] = if (existing == null) {
                    t
                } else {
                    existing.copy(
                        label = existing.label.ifBlank { t.label },
                        strength = if (t.updatedAt >= existing.updatedAt) t.strength else max(existing.strength, t.strength),
                        evidence = max(existing.evidence, t.evidence),
                        notes = t.notes.ifBlank { existing.notes },
                        updatedAt = max(existing.updatedAt, t.updatedAt)
                    )
                }
            }
            for (i in snap.interests) {
                val existing = interestById[i.id]
                interestById[i.id] = if (existing == null) {
                    i
                } else {
                    existing.copy(
                        weight = max(existing.weight, i.weight),
                        sightings = max(existing.sightings, i.sightings),
                        lastSeenAt = max(existing.lastSeenAt, i.lastSeenAt)
                    )
                }
            }
            for (g in snap.goals) {
                val existing = goalById[g.id]
                goalById[g.id] = if (existing == null) {
                    g
                } else {
                    existing.copy(
                        priority = max(existing.priority, g.priority),
                        progress = max(existing.progress, g.progress),
                        notes = g.notes.ifBlank { existing.notes }
                    )
                }
            }
            for (s in snap.symbols) {
                val existing = symbolByName[s.name]
                if (existing == null || (!existing.defined && s.defined)) {
                    symbolByName[s.name] = s
                }
            }
            for (rec in snap.receipts) {
                val sig = "${canonicalKey(rec.prompt)}|${canonicalKey(rec.response)}"
                if (receiptSigSeen.add(sig)) {
                    receipts.add(rec)
                }
            }
            lostItems.addAll(snap.lostItems.filter { it.isNotBlank() })
            for (d in snap.dreams) {
                val key = canonicalKey(d.dreamText)
                if (key.isNotEmpty() && !dreamByKey.containsKey(key)) {
                    dreamByKey[key] = d
                }
            }
            for (h in snap.sharedHub) {
                val key = "${h.sender}:${h.kind}:${canonicalKey(h.content)}"
                if (canonicalKey(h.content).isNotEmpty() && !hubByKey.containsKey(key)) {
                    hubByKey[key] = h
                }
            }
            for (c in snap.conversation) {
                val key = "${canonicalKey(c.userPrompt)}|${canonicalKey(c.arbiterReply)}"
                if ((c.userPrompt.isNotBlank() || c.arbiterReply.isNotBlank()) && !convByKey.containsKey(key)) {
                    convByKey[key] = c
                }
            }
            for (c in snap.conscienceRecords) {
                val key = "${canonicalKey(c.action)}|${c.verdict}"
                if (c.action.isNotBlank() && !conscienceByKey.containsKey(key)) {
                    conscienceByKey[key] = c
                }
            }
            for (p in snap.projects) {
                val key = canonicalKey(p.title)
                if (key.isNotEmpty()) {
                    val existing = projectByKey[key]
                    projectByKey[key] = if (existing == null) p else existing.copy(
                        progress = max(existing.progress, p.progress),
                        nextAction = p.nextAction.ifBlank { existing.nextAction }
                    )
                }
            }
        }

        return MergedLegacyPlan(
            versionLabels = versions.toList(),
            stakes = LegacyStakesPatch(latestIntegrity, latestTrust, maxRefusals, maxRecoveries, maxStepN),
            memories = memoryByKey.values.toList(),
            residues = residueByKey.values.toList(),
            beliefs = beliefByKey.values.toList(),
            traits = traitById.values.toList(),
            interests = interestById.values.toList(),
            goals = goalById.values.toList(),
            symbols = symbolByName.values.toList(),
            receipts = receipts,
            lostItems = lostItems.toList(),
            dreams = dreamByKey.values.toList(),
            sharedHub = hubByKey.values.toList(),
            conversation = convByKey.values.toList(),
            conscienceRecords = conscienceByKey.values.toList(),
            projects = projectByKey.values.toList()
        )
    }

    private fun unwrapSignedIfNeeded(root: JSONObject, label: String): JSONObject {
        if (root.has("manifest") && root.has("state")) {
            return MigrationOfficerEngine.verifyAndExtractPackage(root.toString())
                .getOrElse { err ->
                    throw IllegalArgumentException("$label: ${err.message}")
                }
        }
        return root
    }

    private fun extractSnapshotsFromObject(
        obj: JSONObject,
        sourceLabel: String,
        fallbackNowMs: Long
    ): List<ParsedStateSnapshot> {
        val bundleKeys = listOf("versions", "states", "snapshots", "lineage", "history_states", "prior_versions")
        for (bk in bundleKeys) {
            val arr = obj.optJSONArray(bk)
            if (arr != null && arr.length() > 0) {
                val nested = mutableListOf<ParsedStateSnapshot>()
                for (i in 0 until arr.length()) {
                    val child = arr.optJSONObject(i) ?: continue
                    val unwrapped = unwrapSignedIfNeeded(child, "$sourceLabel[$bk#${i + 1}]")
                    nested.add(parseSingleStateObject(unwrapped, "$sourceLabel#${i + 1}", fallbackNowMs))
                }
                if (nested.isNotEmpty()) return nested
            }
            val mapObj = obj.optJSONObject(bk)
            if (mapObj != null && mapObj.length() > 0) {
                val nested = mutableListOf<ParsedStateSnapshot>()
                for (key in mapObj.keys().asSequence().toList()) {
                    val child = mapObj.optJSONObject(key) ?: continue
                    val unwrapped = unwrapSignedIfNeeded(child, "$sourceLabel[$key]")
                    nested.add(parseSingleStateObject(unwrapped, "$sourceLabel($key)", fallbackNowMs, explicitVersion = key))
                }
                if (nested.isNotEmpty()) return nested
            }
        }
        return listOf(parseSingleStateObject(obj, sourceLabel, fallbackNowMs))
    }

    private fun parseSingleStateObject(
        root: JSONObject,
        sourceLabel: String,
        fallbackNowMs: Long,
        explicitVersion: String? = null
    ): ParsedStateSnapshot {
        val createdAt = parseTimestamp(root, listOf("createdAt", "created_at", "timestamp", "saved_at", "updated_at"), fallbackNowMs)
        val rawVersion = explicitVersion
            ?: firstNonBlankString(root, listOf("version", "schema", "schema_version", "bcde_version"))
            ?: when {
                root.has("journal") && !root.has("memories") -> "Lazarus"
                root.has("shadow_entries") || root.has("lazarus_dreams") -> "Lazarus-Log"
                root.has("turn") && root.length() <= 4 -> "Lazarus-Genome"
                (root.has("current_mood") || root.has("dominant_element")) && root.has("brush_strokes") -> "Lazarus-Canvas"
                root.has("formal_state") || root.has("formal_kernel") -> "BCDE-Legacy"
                else -> sourceLabel.substringAfterLast('/').substringBeforeLast('.').ifBlank { "Legacy" }
            }
        val provenanceTag = "legacy:${rawVersion.take(28)}"

        val formalObj = firstObject(root, listOf("formalKernel", "formal_kernel", "formalState", "formal_state", "formal", "kernel"))
        val nestedFormalState = formalObj?.let { firstObject(it, listOf("state", "S", "formal_state")) }

        val stakesObj = root.optJSONObject("stakes")
        val genomeTurn = optIntNullable(root, listOf("turn", "epoch"))
        val stakes = LegacyStakesPatch(
            integrity = optFloatNullable(stakesObj ?: root, listOf("integrity", "stakes_integrity"))?.coerceIn(0.05f, 1f),
            trust = optFloatNullable(stakesObj ?: root, listOf("trust", "stakes_trust"))?.coerceIn(0.05f, 1f),
            refusals = optIntNullable(stakesObj ?: root, listOf("refusals", "refusal_count")),
            recoveries = optIntNullable(stakesObj ?: root, listOf("recoveries", "recovery_count")),
            formalStepN = optIntNullable(formalObj ?: root, listOf("formalStepN", "stepN", "step_n", "n"))
                ?: optIntNullable(root, listOf("formalStepN", "stepN", "step_n"))
                ?: genomeTurn
        )

        val memories = parseMemories(root, provenanceTag, createdAt)
        val residues = parseResidues(root, provenanceTag, createdAt)
        val beliefs = parseBeliefs(root, provenanceTag, createdAt)

        val obsObj = firstObject(root, listOf("observer", "creative_observer", "creativeObserver"))
        val traits = parseTraits(obsObj, root, createdAt)
        val interests = parseInterests(obsObj, root, createdAt)
        val goals = parseGoals(root, createdAt)

        val symbols = parseSymbols(root, formalObj, nestedFormalState, createdAt)
        val receipts = parseReceipts(root, formalObj, createdAt)
        val lostItems = parseStringList(formalObj, listOf("lost", "lost_log", "lostLog")) +
            parseStringList(root, listOf("lost", "lost_log", "lostLog"))

        val dreams = parseDreams(root, createdAt)
        val sharedHub = parseSharedHub(root, createdAt)
        val conversation = parseConversation(root, createdAt)
        val conscience = parseConscience(root, createdAt)
        val projects = parseProjects(root, createdAt)

        return ParsedStateSnapshot(
            versionLabel = rawVersion,
            sourceLabel = sourceLabel,
            createdAt = createdAt,
            stakes = stakes,
            memories = memories,
            residues = residues,
            beliefs = beliefs,
            traits = traits,
            interests = interests,
            goals = goals,
            symbols = symbols,
            receipts = receipts,
            lostItems = lostItems.distinct(),
            dreams = dreams,
            sharedHub = sharedHub,
            conversation = conversation,
            conscienceRecords = conscience,
            projects = projects
        )
    }

    private fun parseMemories(root: JSONObject, provenance: String, fallbackTs: Long): List<LegacyMemoryRecord> {
        val out = mutableListOf<LegacyMemoryRecord>()
        fun absorbArray(arr: JSONArray?, defaultModality: String, defaultProv: String) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val rawItem = arr.opt(i) ?: continue
                when (rawItem) {
                    is String -> {
                        val c = rawItem.trim()
                        if (c.isNotEmpty()) {
                            out.add(LegacyMemoryRecord(c, defaultModality, 0.55f, 0f, listOf("migrated", provenance), defaultProv, fallbackTs))
                        }
                    }
                    is JSONObject -> {
                        val content = firstNonBlankString(rawItem, listOf("content", "text", "summary", "memory", "note")) ?: continue
                        val tags = parseTags(rawItem, listOf("tags", "tagsCsv"))
                        out.add(
                            LegacyMemoryRecord(
                                content = content,
                                modality = firstNonBlankString(rawItem, listOf("modality", "type", "kind")) ?: defaultModality,
                                importance = (optFloatNullable(rawItem, listOf("importance", "weight", "salience")) ?: 0.55f).coerceIn(0.05f, 1f),
                                emotionalValence = (optFloatNullable(rawItem, listOf("emotionalValence", "emotional_valence", "valence")) ?: 0f).coerceIn(-1f, 1f),
                                tags = (tags + listOf("migrated")).distinct(),
                                provenance = firstNonBlankString(rawItem, listOf("provenance", "source")) ?: defaultProv,
                                createdAt = parseTimestamp(rawItem, listOf("createdAt", "created_at", "timestamp"), fallbackTs)
                            )
                        )
                    }
                }
            }
        }

        val memField = root.opt("memories") ?: root.opt("memory") ?: root.opt("memory_traces") ?: root.opt("memoryTraces")
        if (memField is JSONArray) absorbArray(memField, "text", provenance)
        if (memField is JSONObject) {
            absorbArray(memField.optJSONArray("stm") ?: memField.optJSONArray("short_term"), "stm", provenance)
            absorbArray(memField.optJSONArray("ltm") ?: memField.optJSONArray("long_term"), "ltm", provenance)
            absorbArray(memField.optJSONArray("traces") ?: memField.optJSONArray("items"), "text", provenance)
        }
        for (k in listOf("stm", "ltm", "short_term_memory", "long_term_memory", "episodic_memories", "episodicMemories")) {
            val mod = if ("stm" in k || "short" in k) "stm" else "text"
            absorbArray(root.optJSONArray(k), mod, provenance)
        }
        absorbArray(root.optJSONArray("journal"), "lazarus", "lazarus-import")
        absorbArray(root.optJSONArray("shadow_entries"), "lazarus", "lazarus-shadow-log")
        if (rawGenomeOrCanvasSummary(root) != null) {
            out.add(
                LegacyMemoryRecord(
                    content = rawGenomeOrCanvasSummary(root)!!,
                    modality = "lazarus",
                    importance = 0.62f,
                    emotionalValence = 0.25f,
                    tags = listOf("migrated", "lazarus"),
                    provenance = provenance,
                    createdAt = fallbackTs
                )
            )
        }
        return out
    }

    private fun rawGenomeOrCanvasSummary(root: JSONObject): String? {
        if (root.has("turn") && root.length() <= 4) {
            return "Lazarus Genome epoch restored at Turn ${root.optInt("turn", 0)}."
        }
        if ((root.has("current_mood") || root.has("dominant_element")) && root.has("brush_strokes")) {
            val epoch = root.optInt("epoch", 0)
            val mood = root.optString("current_mood", "awakening")
            val elem = root.optString("dominant_element", "light")
            val strokes = root.optInt("brush_strokes", 0)
            return "Lazarus Canvas restored: epoch $epoch · mood '$mood' · element '$elem' · $strokes brush strokes."
        }
        return null
    }

    private fun isSingleCompleteJsonDocument(clean: String): Boolean {
        if (!clean.startsWith("{") && !clean.startsWith("[")) return false
        return try {
            val tokener = JSONTokener(clean)
            val value = tokener.nextValue()
            (value is JSONObject || value is JSONArray) && tokener.nextClean() == '\u0000'
        } catch (_: Exception) {
            false
        }
    }

    private fun isSingleCompleteJsonObject(line: String): Boolean {
        if (!line.startsWith("{") || !line.endsWith("}")) return false
        return try {
            val tokener = JSONTokener(line)
            val value = tokener.nextValue()
            value is JSONObject && tokener.nextClean() == '\u0000'
        } catch (_: Exception) {
            false
        }
    }

    private fun buildLazarusNdjsonObject(lines: List<String>): JSONObject {
        val shadowArr = JSONArray()
        val dreamArr = JSONArray()
        for (line in lines) {
            val obj = runCatching { JSONObject(line) }.getOrNull() ?: continue
            when {
                obj.has("color_aura") || obj.has("elemental_resonance") -> dreamArr.put(obj)
                obj.has("input") -> {
                    val norm = JSONObject().apply {
                        put("content", obj.optString("input"))
                        if (obj.has("ts")) put("timestamp", obj.opt("ts"))
                        put("modality", "lazarus")
                        put("provenance", "lazarus-shadow-log")
                    }
                    shadowArr.put(norm)
                }
                else -> shadowArr.put(obj)
            }
        }
        return JSONObject().apply {
            put("version", "Lazarus-Log")
            if (shadowArr.length() > 0) put("shadow_entries", shadowArr)
            if (dreamArr.length() > 0) put("lazarus_dreams", dreamArr)
        }
    }

    private fun parseResidues(root: JSONObject, provenance: String, fallbackTs: Long): List<LegacyResidueRecord> {
        val out = mutableListOf<LegacyResidueRecord>()
        val keys = listOf("residues", "residue", "active_residues", "emotional_residues", "unresolved_residues")
        for (k in keys) {
            val arr = root.optJSONArray(k) ?: continue
            for (i in 0 until arr.length()) {
                when (val item = arr.opt(i)) {
                    is String -> {
                        val txt = item.trim()
                        if (txt.isNotEmpty()) {
                            out.add(LegacyResidueRecord(txt, provenance, 0.5f, 0f, listOf("migrated"), "open", false, 0, fallbackTs))
                        }
                    }
                    is JSONObject -> {
                        val txt = firstNonBlankString(item, listOf("text", "content", "description", "summary")) ?: continue
                        val tags = parseTags(item, listOf("tags", "tagsCsv"))
                        out.add(
                            LegacyResidueRecord(
                                text = txt,
                                source = firstNonBlankString(item, listOf("source", "origin")) ?: provenance,
                                intensity = (optFloatNullable(item, listOf("intensity", "weight", "charge")) ?: 0.5f).coerceIn(0.05f, 1f),
                                emotionalValence = (optFloatNullable(item, listOf("emotionalValence", "emotional_valence", "valence")) ?: 0f).coerceIn(-1f, 1f),
                                tags = (tags + listOf("migrated")).distinct(),
                                status = firstNonBlankString(item, listOf("status")) ?: "open",
                                resolved = item.optBoolean("resolved", false),
                                visits = optIntNullable(item, listOf("visits", "visit_count")) ?: 0,
                                timestamp = parseTimestamp(item, listOf("timestamp", "createdAt", "created_at"), fallbackTs)
                            )
                        )
                    }
                }
            }
        }
        return out
    }

    private fun parseBeliefs(root: JSONObject, provenance: String, fallbackTs: Long): List<LegacyBeliefRecord> {
        val out = mutableListOf<LegacyBeliefRecord>()
        val keys = listOf("beliefs", "belief_store", "beliefStore")
        for (k in keys) {
            val raw = root.opt(k) ?: continue
            when (raw) {
                is JSONArray -> {
                    for (i in 0 until raw.length()) {
                        when (val item = raw.opt(i)) {
                            is String -> if (item.isNotBlank()) {
                                out.add(LegacyBeliefRecord(item.trim(), 0.7f, provenance, 0, listOf("migrated"), "active", fallbackTs))
                            }
                            is JSONObject -> {
                                val c = firstNonBlankString(item, listOf("content", "claim", "belief", "statement", "text")) ?: continue
                                out.add(
                                    LegacyBeliefRecord(
                                        content = c,
                                        confidence = (optFloatNullable(item, listOf("confidence", "conf", "weight")) ?: 0.7f).coerceIn(0.05f, 1f),
                                        provenance = firstNonBlankString(item, listOf("provenance", "source")) ?: provenance,
                                        revision = optIntNullable(item, listOf("revision", "rev")) ?: 0,
                                        tags = (parseTags(item, listOf("tags", "tagsCsv")) + "migrated").distinct(),
                                        status = firstNonBlankString(item, listOf("status")) ?: "active",
                                        createdAt = parseTimestamp(item, listOf("createdAt", "created_at", "timestamp"), fallbackTs)
                                    )
                                )
                            }
                        }
                    }
                }
                is JSONObject -> {
                    for (idKey in raw.keys().asSequence().toList()) {
                        when (val v = raw.opt(idKey)) {
                            is String -> if (v.isNotBlank()) {
                                out.add(LegacyBeliefRecord(v.trim(), 0.7f, provenance, 0, listOf("migrated"), "active", fallbackTs))
                            }
                            is JSONObject -> {
                                val c = firstNonBlankString(v, listOf("content", "claim", "belief", "statement", "text")) ?: idKey
                                out.add(
                                    LegacyBeliefRecord(
                                        content = c,
                                        confidence = (optFloatNullable(v, listOf("confidence", "conf", "weight")) ?: 0.7f).coerceIn(0.05f, 1f),
                                        provenance = firstNonBlankString(v, listOf("provenance", "source")) ?: provenance,
                                        revision = optIntNullable(v, listOf("revision", "rev")) ?: 0,
                                        tags = (parseTags(v, listOf("tags", "tagsCsv")) + "migrated").distinct(),
                                        status = firstNonBlankString(v, listOf("status")) ?: "active",
                                        createdAt = parseTimestamp(v, listOf("createdAt", "created_at", "timestamp"), fallbackTs)
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
        return out
    }

    private fun parseTraits(obsObj: JSONObject?, root: JSONObject, fallbackTs: Long): List<LegacyTraitRecord> {
        val out = linkedMapOf<String, LegacyTraitRecord>()
        fun absorb(raw: Any?) {
            when (raw) {
                is JSONObject -> {
                    for (key in raw.keys().asSequence().toList()) {
                        val normId = key.trim().lowercase().replace(" ", "_")
                        if (normId.isEmpty()) continue
                        when (val v = raw.opt(key)) {
                            is Number -> out[normId] = LegacyTraitRecord(
                                id = normId,
                                label = normId.replace('_', ' '),
                                strength = v.toFloat().coerceIn(0.05f, 1f),
                                origin = "migrated",
                                evidence = 1,
                                notes = "Imported from prior state.json",
                                updatedAt = fallbackTs
                            )
                            is JSONObject -> out[normId] = LegacyTraitRecord(
                                id = normId,
                                label = firstNonBlankString(v, listOf("label", "description", "name")) ?: normId.replace('_', ' '),
                                strength = (optFloatNullable(v, listOf("strength", "value", "weight", "score", "level")) ?: 0.35f).coerceIn(0.05f, 1f),
                                origin = firstNonBlankString(v, listOf("origin")) ?: "migrated",
                                evidence = optIntNullable(v, listOf("evidence", "count")) ?: 1,
                                notes = firstNonBlankString(v, listOf("notes", "note")) ?: "",
                                updatedAt = parseTimestamp(v, listOf("updatedAt", "updated_at", "timestamp"), fallbackTs)
                            )
                        }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until raw.length()) {
                        val item = raw.optJSONObject(i) ?: continue
                        val rawId = firstNonBlankString(item, listOf("id", "name", "trait")) ?: continue
                        val normId = rawId.trim().lowercase().replace(" ", "_")
                        out[normId] = LegacyTraitRecord(
                            id = normId,
                            label = firstNonBlankString(item, listOf("label", "description")) ?: normId.replace('_', ' '),
                            strength = (optFloatNullable(item, listOf("strength", "value", "weight", "score")) ?: 0.35f).coerceIn(0.05f, 1f),
                            origin = firstNonBlankString(item, listOf("origin")) ?: "migrated",
                            evidence = optIntNullable(item, listOf("evidence", "count")) ?: 1,
                            notes = firstNonBlankString(item, listOf("notes", "note")) ?: "",
                            updatedAt = parseTimestamp(item, listOf("updatedAt", "updated_at", "timestamp"), fallbackTs)
                        )
                    }
                }
            }
        }

        listOfNotNull(obsObj, root).forEach { container ->
            for (k in listOf("traits", "character", "character_traits", "characterTraits")) {
                absorb(container.opt(k))
            }
        }
        return out.values.toList()
    }

    private fun parseInterests(obsObj: JSONObject?, root: JSONObject, fallbackTs: Long): List<LegacyInterestRecord> {
        val out = linkedMapOf<String, LegacyInterestRecord>()
        fun absorb(raw: Any?) {
            when (raw) {
                is JSONObject -> {
                    for (key in raw.keys().asSequence().toList()) {
                        val normId = key.trim().lowercase()
                        if (normId.length < 2) continue
                        when (val v = raw.opt(key)) {
                            is Number -> out[normId] = LegacyInterestRecord(normId, key.trim(), v.toFloat().coerceIn(0.02f, 1f), "migrated", 1, fallbackTs, "")
                            is JSONObject -> out[normId] = LegacyInterestRecord(
                                id = normId,
                                topic = firstNonBlankString(v, listOf("topic", "name")) ?: key.trim(),
                                weight = (optFloatNullable(v, listOf("weight", "score", "strength")) ?: 0.12f).coerceIn(0.02f, 1f),
                                origin = firstNonBlankString(v, listOf("origin")) ?: "migrated",
                                sightings = optIntNullable(v, listOf("sightings", "count")) ?: 1,
                                lastSeenAt = parseTimestamp(v, listOf("lastSeenAt", "last_seen_at", "timestamp"), fallbackTs),
                                notes = firstNonBlankString(v, listOf("notes")) ?: ""
                            )
                        }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until raw.length()) {
                        when (val item = raw.opt(i)) {
                            is String -> {
                                val t = item.trim()
                                if (t.length >= 2) out[t.lowercase()] = LegacyInterestRecord(t.lowercase(), t, 0.12f, "migrated", 1, fallbackTs, "")
                            }
                            is JSONObject -> {
                                val topic = firstNonBlankString(item, listOf("topic", "name", "id")) ?: continue
                                val normId = (firstNonBlankString(item, listOf("id")) ?: topic).trim().lowercase()
                                out[normId] = LegacyInterestRecord(
                                    id = normId,
                                    topic = topic,
                                    weight = (optFloatNullable(item, listOf("weight", "score", "strength")) ?: 0.12f).coerceIn(0.02f, 1f),
                                    origin = firstNonBlankString(item, listOf("origin")) ?: "migrated",
                                    sightings = optIntNullable(item, listOf("sightings", "count")) ?: 1,
                                    lastSeenAt = parseTimestamp(item, listOf("lastSeenAt", "last_seen_at", "timestamp"), fallbackTs),
                                    notes = firstNonBlankString(item, listOf("notes")) ?: ""
                                )
                            }
                        }
                    }
                }
            }
        }

        listOfNotNull(obsObj, root).forEach { container ->
            for (k in listOf("interests", "emergent_interests", "emergentInterests")) {
                absorb(container.opt(k))
            }
        }
        return out.values.toList()
    }

    private fun parseGoals(root: JSONObject, fallbackTs: Long): List<LegacyGoalRecord> {
        val out = linkedMapOf<String, LegacyGoalRecord>()
        for (k in listOf("goals", "intrinsic_goals", "intrinsicGoals", "goal_store", "goalStore")) {
            val raw = root.opt(k) ?: continue
            when (raw) {
                is JSONObject -> {
                    val container = raw.optJSONObject("goals") ?: raw
                    for (gid in container.keys().asSequence().toList()) {
                        when (val v = container.opt(gid)) {
                            is Number -> out[gid] = LegacyGoalRecord(gid, gid.replace('_', ' '), 0.7f, "migrated", v.toFloat().coerceIn(0f, 1f), true, "", "", fallbackTs)
                            is String -> out[gid] = LegacyGoalRecord(gid, v, 0.7f, "migrated", 0.1f, true, "", "", fallbackTs)
                            is JSONObject -> out[gid] = LegacyGoalRecord(
                                id = gid,
                                description = firstNonBlankString(v, listOf("description", "desc", "title")) ?: gid.replace('_', ' '),
                                priority = (optFloatNullable(v, listOf("priority", "weight")) ?: 0.7f).coerceIn(0.05f, 1f),
                                origin = firstNonBlankString(v, listOf("origin")) ?: "migrated",
                                progress = (optFloatNullable(v, listOf("progress", "completion")) ?: 0f).coerceIn(0f, 1f),
                                active = v.optBoolean("active", true),
                                formalLink = firstNonBlankString(v, listOf("formalLink", "formal_link")) ?: "",
                                notes = firstNonBlankString(v, listOf("notes", "note")) ?: "",
                                createdAt = parseTimestamp(v, listOf("createdAt", "created_at"), fallbackTs)
                            )
                        }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until raw.length()) {
                        when (val item = raw.opt(i)) {
                            is String -> if (item.isNotBlank()) {
                                val id = item.lowercase().replace(Regex("[^a-z0-9]+"), "_").take(24).ifBlank { "goal_$i" }
                                out[id] = LegacyGoalRecord(id, item, 0.7f, "migrated", 0.1f, true, "", "", fallbackTs)
                            }
                            is JSONObject -> {
                                val desc = firstNonBlankString(item, listOf("description", "desc", "title")) ?: ""
                                val id = firstNonBlankString(item, listOf("id", "name"))
                                    ?: desc.lowercase().replace(Regex("[^a-z0-9]+"), "_").take(24).ifBlank { continue }
                                out[id] = LegacyGoalRecord(
                                    id = id,
                                    description = desc.ifBlank { id.replace('_', ' ') },
                                    priority = (optFloatNullable(item, listOf("priority", "weight")) ?: 0.7f).coerceIn(0.05f, 1f),
                                    origin = firstNonBlankString(item, listOf("origin")) ?: "migrated",
                                    progress = (optFloatNullable(item, listOf("progress", "completion")) ?: 0f).coerceIn(0f, 1f),
                                    active = item.optBoolean("active", true),
                                    formalLink = firstNonBlankString(item, listOf("formalLink", "formal_link")) ?: "",
                                    notes = firstNonBlankString(item, listOf("notes", "note")) ?: "",
                                    createdAt = parseTimestamp(item, listOf("createdAt", "created_at"), fallbackTs)
                                )
                            }
                        }
                    }
                }
            }
        }
        return out.values.toList()
    }

    private fun parseSymbols(
        root: JSONObject,
        formalObj: JSONObject?,
        nestedState: JSONObject?,
        fallbackTs: Long
    ): List<LegacySymbolRecord> {
        val out = linkedMapOf<String, LegacySymbolRecord>()
        val containers = listOfNotNull(nestedState, formalObj, root)

        for (c in containers) {
            c.optJSONObject("definitions")?.let { defs ->
                for (name in defs.keys().asSequence().toList()) {
                    val expr = defs.optString(name, "").trim()
                    if (expr.isNotBlank()) {
                        out[name] = LegacySymbolRecord(name, true, expr, "derived", listOf("migrated"), fallbackTs)
                    }
                }
            }
            for (pk in listOf("primitives", "prim")) {
                c.optJSONArray(pk)?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val name = arr.optString(i, "").trim()
                        if (name.isNotBlank() && !out.containsKey(name)) {
                            out[name] = LegacySymbolRecord(name, false, "", "primitive", listOf("primitive", "migrated"), fallbackTs)
                        }
                    }
                }
            }
            val symRaw = c.opt("symbols")
            when (symRaw) {
                is JSONObject -> {
                    for (name in symRaw.keys().asSequence().toList()) {
                        when (val v = symRaw.opt(name)) {
                            is String -> {
                                val expr = v.trim()
                                out[name] = LegacySymbolRecord(name, expr.isNotEmpty(), expr, if (expr.isNotEmpty()) "derived" else "primitive", listOf("migrated"), fallbackTs)
                            }
                            is JSONObject -> {
                                val expr = firstNonBlankString(v, listOf("expression", "expr", "definition")) ?: ""
                                val defined = v.optBoolean("defined", expr.isNotEmpty())
                                out[name] = LegacySymbolRecord(
                                    name = name,
                                    defined = defined && expr.isNotEmpty(),
                                    expression = expr,
                                    origin = firstNonBlankString(v, listOf("origin")) ?: if (defined) "derived" else "primitive",
                                    tags = (parseTags(v, listOf("tags", "tagsCsv")) + "migrated").distinct(),
                                    introducedAt = parseTimestamp(v, listOf("introducedAt", "introduced_at", "timestamp"), fallbackTs)
                                )
                            }
                        }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until symRaw.length()) {
                        when (val item = symRaw.opt(i)) {
                            is String -> if (item.isNotBlank() && !out.containsKey(item.trim())) {
                                out[item.trim()] = LegacySymbolRecord(item.trim(), false, "", "primitive", listOf("migrated"), fallbackTs)
                            }
                            is JSONObject -> {
                                val name = firstNonBlankString(item, listOf("name", "symbol", "id")) ?: continue
                                val expr = firstNonBlankString(item, listOf("expression", "expr", "definition")) ?: ""
                                val defined = item.optBoolean("defined", expr.isNotEmpty())
                                out[name] = LegacySymbolRecord(
                                    name = name,
                                    defined = defined && expr.isNotEmpty(),
                                    expression = expr,
                                    origin = firstNonBlankString(item, listOf("origin")) ?: if (defined) "derived" else "primitive",
                                    tags = (parseTags(item, listOf("tags", "tagsCsv")) + "migrated").distinct(),
                                    introducedAt = parseTimestamp(item, listOf("introducedAt", "introduced_at", "timestamp"), fallbackTs)
                                )
                            }
                        }
                    }
                }
            }
        }
        return out.values.toList()
    }

    private fun parseReceipts(root: JSONObject, formalObj: JSONObject?, fallbackTs: Long): List<LegacyReceiptRecord> {
        val out = mutableListOf<LegacyReceiptRecord>()
        val containers = listOfNotNull(formalObj, root)
        for (c in containers) {
            for (k in listOf("formalReceipts", "formal_receipts", "receipts", "history")) {
                val arr = c.optJSONArray(k) ?: continue
                for (i in 0 until arr.length()) {
                    val r = arr.optJSONObject(i) ?: continue
                    val prompt = firstNonBlankString(r, listOf("prompt", "action", "input")) ?: continue
                    val response = firstNonBlankString(r, listOf("response", "output", "result")) ?: "imported"
                    out.add(
                        LegacyReceiptRecord(
                            n = optIntNullable(r, listOf("n", "step")) ?: (i + 1),
                            priorKernelHash = firstNonBlankString(r, listOf("priorKernelHash", "prior_kernel_hash", "prior_hash")) ?: "legacy",
                            prompt = prompt,
                            certificate = firstNonBlankString(r, listOf("certificate", "chi")) ?: "legacy-migrated",
                            successorStateHash = firstNonBlankString(r, listOf("successorStateHash", "successor_state_hash", "state_hash")) ?: "legacy",
                            response = response,
                            timestamp = parseTimestamp(r, listOf("timestamp", "createdAt", "created_at"), fallbackTs),
                            kind = firstNonBlankString(r, listOf("kind", "type")) ?: "legacy_transition"
                        )
                    )
                }
            }
        }
        return out
    }

    private fun parseDreams(root: JSONObject, fallbackTs: Long): List<LegacyDreamRecord> {
        val out = mutableListOf<LegacyDreamRecord>()
        for (k in listOf("dreams", "dream_log", "dreamLog", "dream_logs", "dreamLogs", "lazarus_dreams")) {
            val arr = root.optJSONArray(k) ?: continue
            for (i in 0 until arr.length()) {
                when (val item = arr.opt(i)) {
                    is String -> if (item.isNotBlank()) out.add(LegacyDreamRecord(item.trim(), null, fallbackTs))
                    is JSONObject -> {
                        val rawText = firstNonBlankString(item, listOf("dreamText", "dream_text", "dream", "text", "content"))
                        if (rawText != null) {
                            val insight = firstNonBlankString(item, listOf("insight", "meaning", "reflection"))
                            val ts = parseTimestamp(item, listOf("timestamp", "createdAt", "created_at"), fallbackTs)
                            out.add(LegacyDreamRecord(rawText, insight, ts))
                        } else if (item.has("source") && (item.has("color_aura") || item.has("elemental_resonance"))) {
                            val src = item.optString("source", "")
                            val aura = item.optString("color_aura", "")
                            val elem = item.optString("elemental_resonance", "light")
                            val tex = item.optString("texture", "woven")
                            val ts = parseTimestamp(item, listOf("timestamp", "createdAt", "created_at"), fallbackTs)
                            out.add(
                                LegacyDreamRecord(
                                    dreamText = "Beta perceived '$src' as a $tex manifestation of $elem.",
                                    insight = if (aura.isNotBlank()) "Aura: $aura · Element: $elem" else null,
                                    timestamp = ts
                                )
                            )
                        }
                    }
                }
            }
        }
        return out
    }

    private fun parseSharedHub(root: JSONObject, fallbackTs: Long): List<LegacySharedHubRecord> {
        val out = mutableListOf<LegacySharedHubRecord>()
        for (k in listOf("sharedReceipts", "shared_receipts", "shared_hub", "sharedHub", "shared_history", "sharedHistory", "faculty_exchanges")) {
            val arr = root.optJSONArray(k) ?: continue
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val content = firstNonBlankString(item, listOf("content", "message", "text", "body")) ?: continue
                out.add(
                    LegacySharedHubRecord(
                        exchangeId = firstNonBlankString(item, listOf("exchangeId", "exchange_id")) ?: "legacy-hub-${i + 1}",
                        sender = firstNonBlankString(item, listOf("sender", "from")) ?: "alpha",
                        recipient = firstNonBlankString(item, listOf("recipient", "to")) ?: "shared_hub",
                        kind = firstNonBlankString(item, listOf("kind", "type")) ?: "legacy_share",
                        content = content,
                        status = firstNonBlankString(item, listOf("status")) ?: "completed",
                        harmonyScore = (optFloatNullable(item, listOf("harmonyScore", "harmony_score", "harmony")) ?: 0.8f).coerceIn(0f, 1f),
                        timestamp = parseTimestamp(item, listOf("timestamp", "createdAt", "created_at"), fallbackTs + i)
                    )
                )
            }
        }
        return out
    }

    private fun parseConversation(root: JSONObject, fallbackTs: Long): List<LegacyConversationRecord> {
        val out = mutableListOf<LegacyConversationRecord>()
        for (k in listOf("conversation", "conversations", "encounters", "dialogues", "messages", "transcript")) {
            val arr = root.optJSONArray(k) ?: continue
            var pendingUser: String? = null
            var pendingAlpha = ""
            var pendingBeta = ""
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val userPrompt = firstNonBlankString(item, listOf("userPrompt", "user_prompt", "prompt", "user", "input"))
                val arbiterReply = firstNonBlankString(item, listOf("arbiterReply", "arbiter_reply", "arbiter", "reply", "response"))
                if (userPrompt != null || arbiterReply != null) {
                    out.add(
                        LegacyConversationRecord(
                            userPrompt = userPrompt ?: "(migrated prompt)",
                            arbiterReply = arbiterReply ?: "(migrated synthesis)",
                            alphaVoice = firstNonBlankString(item, listOf("alphaVoice", "alpha_voice", "alpha")) ?: "",
                            betaVoice = firstNonBlankString(item, listOf("betaVoice", "beta_voice", "beta")) ?: "",
                            alphaCross = firstNonBlankString(item, listOf("alphaCross", "alpha_cross")) ?: "",
                            betaCross = firstNonBlankString(item, listOf("betaCross", "beta_cross")) ?: "",
                            harmonyScore = (optFloatNullable(item, listOf("harmonyScore", "harmony_score", "harmony")) ?: 0.82f).coerceIn(0f, 1f),
                            conscienceVerdict = firstNonBlankString(item, listOf("conscienceVerdict", "conscience_verdict", "verdict")) ?: "clear",
                            conscienceReasoning = firstNonBlankString(item, listOf("conscienceReasoning", "conscience_reasoning", "reasoning")) ?: "",
                            isDeepMode = item.optBoolean("isDeepMode", item.optBoolean("is_deep_mode", false)),
                            modalityTag = firstNonBlankString(item, listOf("modalityTag", "modality_tag", "modality")) ?: "migrated",
                            timestamp = parseTimestamp(item, listOf("timestamp", "createdAt", "created_at"), fallbackTs + i)
                        )
                    )
                } else {
                    val role = (firstNonBlankString(item, listOf("role", "speaker", "sender")) ?: "").lowercase()
                    val text = firstNonBlankString(item, listOf("content", "text", "message")) ?: continue
                    val ts = parseTimestamp(item, listOf("timestamp", "createdAt", "created_at"), fallbackTs + i)
                    when (role) {
                        "user", "human" -> {
                            pendingUser = text
                            pendingAlpha = ""
                            pendingBeta = ""
                        }
                        "alpha" -> pendingAlpha = text
                        "beta" -> pendingBeta = text
                        "arbiter", "assistant", "aria", "ai", "model" -> {
                            out.add(
                                LegacyConversationRecord(
                                    userPrompt = pendingUser ?: "(prior turn)",
                                    arbiterReply = text,
                                    alphaVoice = pendingAlpha,
                                    betaVoice = pendingBeta,
                                    alphaCross = "",
                                    betaCross = "",
                                    harmonyScore = 0.82f,
                                    conscienceVerdict = "clear",
                                    conscienceReasoning = "",
                                    isDeepMode = false,
                                    modalityTag = "migrated",
                                    timestamp = ts
                                )
                            )
                            pendingUser = null
                            pendingAlpha = ""
                            pendingBeta = ""
                        }
                    }
                }
            }
        }
        return out
    }

    private fun parseConscience(root: JSONObject, fallbackTs: Long): List<LegacyConscienceRecord> {
        val out = mutableListOf<LegacyConscienceRecord>()
        for (k in listOf("conscienceRecords", "conscience_records", "conscience_history", "conscience")) {
            val arr = root.optJSONArray(k) ?: continue
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val action = firstNonBlankString(item, listOf("action", "prompt", "subject")) ?: continue
                out.add(
                    LegacyConscienceRecord(
                        action = action,
                        verdict = firstNonBlankString(item, listOf("verdict", "status")) ?: "clear",
                        reasoning = firstNonBlankString(item, listOf("reasoning", "reason", "notes")) ?: "",
                        timestamp = parseTimestamp(item, listOf("timestamp", "createdAt", "created_at"), fallbackTs)
                    )
                )
            }
        }
        return out
    }

    private fun parseProjects(root: JSONObject, fallbackTs: Long): List<LegacyProjectRecord> {
        val out = mutableListOf<LegacyProjectRecord>()
        for (k in listOf("projects", "active_projects", "activeProjects")) {
            val raw = root.opt(k) ?: continue
            val items: List<Pair<String?, JSONObject>> = when (raw) {
                is JSONArray -> (0 until raw.length()).mapNotNull { i -> raw.optJSONObject(i)?.let { null to it } }
                is JSONObject -> raw.keys().asSequence().mapNotNull { id -> raw.optJSONObject(id)?.let { id to it } }.toList()
                else -> emptyList()
            }
            for ((optKey, item) in items) {
                val title = firstNonBlankString(item, listOf("title", "name")) ?: optKey ?: continue
                out.add(
                    LegacyProjectRecord(
                        id = firstNonBlankString(item, listOf("id")) ?: optKey ?: AriaTextUtils.uid().take(6),
                        title = title,
                        description = firstNonBlankString(item, listOf("description", "summary")) ?: title,
                        progress = (optFloatNullable(item, listOf("progress")) ?: 0.1f).coerceIn(0f, 1f),
                        status = firstNonBlankString(item, listOf("status")) ?: "active",
                        nextAction = firstNonBlankString(item, listOf("nextAction", "next_action")) ?: "Review migrated project",
                        stepsSummary = firstNonBlankString(item, listOf("stepsSummary", "steps_summary", "steps")) ?: "Imported",
                        createdAt = parseTimestamp(item, listOf("createdAt", "created_at"), fallbackTs)
                    )
                )
            }
        }
        return out
    }

    private fun parseStringList(obj: JSONObject?, keys: List<String>): List<String> {
        if (obj == null) return emptyList()
        for (k in keys) {
            val arr = obj.optJSONArray(k) ?: continue
            return (0 until arr.length()).mapNotNull { arr.optString(it, "").trim().takeIf(String::isNotEmpty) }
        }
        return emptyList()
    }

    private fun parseTags(obj: JSONObject, keys: List<String>): List<String> {
        for (k in keys) {
            when (val raw = obj.opt(k)) {
                is JSONArray -> return (0 until raw.length()).mapNotNull { raw.optString(it, "").trim().takeIf(String::isNotEmpty) }
                is String -> if (raw.isNotBlank()) return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            }
        }
        return emptyList()
    }

    private fun firstObject(obj: JSONObject, keys: List<String>): JSONObject? {
        for (k in keys) {
            val sub = obj.optJSONObject(k)
            if (sub != null) return sub
        }
        return null
    }

    private fun firstNonBlankString(obj: JSONObject, keys: List<String>): String? {
        for (k in keys) {
            if (obj.isNull(k)) continue
            val s = obj.optString(k, "").trim()
            if (s.isNotEmpty() && !s.equals("null", ignoreCase = true)) return s
        }
        return null
    }

    private fun optFloatNullable(obj: JSONObject, keys: List<String>): Float? {
        for (k in keys) {
            if (!obj.has(k) || obj.isNull(k)) continue
            val v = obj.opt(k)
            if (v is Number) return v.toFloat()
            if (v is String) v.toFloatOrNull()?.let { return it }
        }
        return null
    }

    private fun optIntNullable(obj: JSONObject, keys: List<String>): Int? {
        for (k in keys) {
            if (!obj.has(k) || obj.isNull(k)) continue
            val v = obj.opt(k)
            if (v is Number) return v.toInt()
            if (v is String) v.toIntOrNull()?.let { return it }
        }
        return null
    }

    private fun parseTimestamp(obj: JSONObject, keys: List<String>, fallback: Long): Long {
        for (k in keys) {
            if (!obj.has(k) || obj.isNull(k)) continue
            val v = obj.opt(k)
            when (v) {
                is Number -> {
                    val d = v.toDouble()
                    if (d > 0.0) {
                        return if (d < 100_000_000_000.0) (d * 1000.0).toLong() else d.toLong()
                    }
                }
                is String -> {
                    val s = v.trim()
                    s.toDoubleOrNull()?.let { d ->
                        if (d > 0.0) return if (d < 100_000_000_000.0) (d * 1000.0).toLong() else d.toLong()
                    }
                    parseIsoDateMillis(s)?.let { return it }
                }
            }
        }
        return fallback
    }

    private fun parseIsoDateMillis(text: String): Long? {
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss"
        )
        for (pattern in formats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.parse(text)?.time?.let { return it }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun canonicalKey(text: String): String =
        AriaTextUtils.fuzzy(text).take(140)
}
