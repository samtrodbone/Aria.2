package com.example.aria

import com.example.data.ResidueEntity
import kotlin.math.abs
import kotlin.math.sqrt

data class LivePatchCycleReport(
    val timestamp: Long,
    val residuesSnapshotCount: Int,
    val clusterCount: Int,
    val clusterNudges: List<String>,
    val swarmNudges: List<String>,
    val dreamInsightApplied: String?,
    val summary: String
)

/**
 * Kotlin adaptation of live_patch_e534fa11.py:
 * - Deterministic 128-dim semantic feature-hashing embeddings + cosine similarity clustering (threshold 0.75)
 * - Valence-weighted trait nudges (curious / careful)
 * - Swarm causal risk parser ("causal risk: 0.xx" -> careful / playful)
 * - Dream insight integration into GoalStore & FormalKernel primitives
 */
object LivePatchEngine {

    private const val EMBED_DIM = 128
    private const val CLUSTER_THRESHOLD = 0.75f

    fun embedText(text: String): FloatArray {
        val vec = FloatArray(EMBED_DIM)
        val tokens = AriaTextUtils.tokens(text)
        if (tokens.isEmpty()) return vec
        for (tok in tokens) {
            val h1 = (tok.hashCode() and 0x7FFFFFFF) % EMBED_DIM
            vec[h1] += 1.0f
            if (tok.length >= 4) {
                for (i in 0..tok.length - 3) {
                    val tri = tok.substring(i, i + 3)
                    val h2 = (tri.hashCode() and 0x7FFFFFFF) % EMBED_DIM
                    vec[h2] += 0.45f
                }
            }
        }
        var normSq = 0f
        for (v in vec) normSq += v * v
        val norm = sqrt(normSq)
        if (norm > 1e-6f) {
            for (i in vec.indices) vec[i] /= norm
        }
        return vec
    }

    fun encodeEmbedding(vec: FloatArray): String =
        vec.joinToString(",") { "%.4f".format(it) }

    fun decodeEmbedding(csv: String): FloatArray? {
        if (csv.isBlank()) return null
        return try {
            val parts = csv.split(",")
            if (parts.size != EMBED_DIM) return null
            FloatArray(EMBED_DIM) { parts[it].toFloat() }
        } catch (_: Exception) {
            null
        }
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0f
        var na = 0f
        var nb = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = sqrt(na) * sqrt(nb)
        return if (denom < 1e-7f) 0f else (dot / denom).coerceIn(-1f, 1f)
    }

    fun estimateEmotionalValence(text: String): Float {
        val low = text.lowercase()
        val positive = listOf(
            "beauty", "wonder", "harmony", "clear", "hope", "light", "elegant",
            "curious", "insight", "joy", "love", "music", "poem", "heal", "grace"
        )
        val negative = listOf(
            "risk", "danger", "error", "fail", "veto", "conflict", "fear", "refuse",
            "broken", "corrupt", "dissonance", "threat", "warning", "collapse"
        )
        val posHits = positive.count { it in low }
        val negHits = negative.count { it in low }
        val score = (posHits - negHits) * 0.25f
        return score.coerceIn(-1f, 1f)
    }

    fun effectiveIntensity(residue: ResidueEntity, atMs: Long = System.currentTimeMillis()): Float {
        val decayWindowMs = 72.0 * 3_600_000.0
        val decayStart = maxOf(residue.lastDecayAt, residue.timestamp + decayWindowMs.toLong())
        val elapsed = (atMs - decayStart).coerceAtLeast(0L).toDouble()
        return (residue.intensity * kotlin.math.exp(-elapsed / decayWindowMs)).toFloat().coerceIn(0f, 1f)
    }

    fun runCycle(
        residues: List<ResidueEntity>,
        latestDreamInsight: String?,
        observer: CreativeObserver,
        goals: GoalStore,
        formal: FormalKernel
    ): Pair<List<ResidueEntity>, LivePatchCycleReport> {
        val nowMs = System.currentTimeMillis()
        val recent = residues.take(100)
        val vectors = recent.map { r ->
            decodeEmbedding(r.embeddingCsv) ?: embedText(r.text)
        }

        // Cosine clustering (threshold 0.75) matching live_patch.py
        val clusters = mutableListOf<MutableList<Int>>()
        for (idx in recent.indices) {
            val emb = vectors[idx]
            var placed = false
            for (cluster in clusters) {
                val repEmb = vectors[cluster.first()]
                if (cosineSimilarity(emb, repEmb) >= CLUSTER_THRESHOLD) {
                    cluster.add(idx)
                    placed = true
                    break
                }
            }
            if (!placed) {
                clusters.add(mutableListOf(idx))
            }
        }

        val updatedResidues = recent.toMutableList()
        val clusterNudges = mutableListOf<String>()

        clusters.forEachIndexed { clusterIdx, memberIndices ->
            var sumIntensity = 0f
            var sumValence = 0f
            for (mIdx in memberIndices) {
                val r = updatedResidues[mIdx]
                val encoded = if (r.embeddingCsv.isBlank()) encodeEmbedding(vectors[mIdx]) else r.embeddingCsv
                updatedResidues[mIdx] = r.copy(
                    clusterId = clusterIdx + 1,
                    embeddingCsv = encoded
                )
                sumIntensity += r.intensity
                sumValence += r.emotionalValence
            }
            val avgIntensity = sumIntensity / memberIndices.size
            val avgValence = sumValence / memberIndices.size
            if (avgIntensity > 0.5f) {
                if (avgValence > 0.2f) {
                    observer.nudgeTrait("curious", 0.05f, "LivePatch cluster #${clusterIdx + 1} positive valence")
                    clusterNudges.add("curious +0.05 (cluster #${clusterIdx + 1}, val=${"%.2f".format(avgValence)})")
                } else if (avgValence < -0.2f) {
                    observer.nudgeTrait("careful", 0.05f, "LivePatch cluster #${clusterIdx + 1} negative valence")
                    clusterNudges.add("careful +0.05 (cluster #${clusterIdx + 1}, val=${"%.2f".format(avgValence)})")
                }
            }
        }

        // Integrate swarm causal risk residues
        val swarmNudges = mutableListOf<String>()
        val riskRegex = Regex("causal\\s*risk[:\\s]*([\\d.]+)", RegexOption.IGNORE_CASE)
        for (r in updatedResidues.take(30)) {
            val tags = r.tagsCsv.split(",").map { it.trim().lowercase() }
            if ("swarm" in tags || "causal risk" in r.text.lowercase()) {
                val match = riskRegex.find(r.text)
                val risk = match?.groupValues?.getOrNull(1)?.toFloatOrNull()
                if (risk != null) {
                    if (risk > 0.6f) {
                        observer.nudgeTrait("careful", 0.07f, "Swarm causal risk=${"%.2f".format(risk)}")
                        swarmNudges.add("careful +0.07 (swarm risk=${"%.2f".format(risk)})")
                    } else {
                        observer.nudgeTrait("playful", 0.06f, "Swarm low risk=${"%.2f".format(risk)} enables play")
                        swarmNudges.add("playful +0.06 (swarm risk=${"%.2f".format(risk)})")
                    }
                }
            }
        }

        // Integrate latest dream insight into goals & formal kernel primitives
        var appliedInsight: String? = null
        if (!latestDreamInsight.isNullOrBlank()) {
            val low = latestDreamInsight.lowercase()
            appliedInsight = latestDreamInsight
            if ("loyalty" in low || "loyal" in low) {
                goals.advance("loyal_to_right_action", 0.05f, "Dream insight integration")
            }
            if ("curiosity" in low || "curious" in low) {
                goals.advance("understand", 0.06f, "Dream insight integration")
            }
            if ("caution" in low || "careful" in low) {
                goals.advance("careful", 0.06f, "Dream insight integration")
            }
            for (keyword in listOf("loyalty", "curious", "caution")) {
                if (keyword in low) {
                    if (formal.state.injectPrimitive(keyword, reason = "dream-insight")) {
                        formal.primInjections.add(nowMs to keyword)
                    }
                }
            }
        }

        val summary = buildString {
            append("${clusters.size} semantic clusters across ${updatedResidues.size} residues")
            if (clusterNudges.isNotEmpty()) append(" • ${clusterNudges.size} valence nudges")
            if (swarmNudges.isNotEmpty()) append(" • ${swarmNudges.size} swarm adjustments")
            if (appliedInsight != null) append(" • Dream insight linked")
        }

        return updatedResidues to LivePatchCycleReport(
            timestamp = nowMs,
            residuesSnapshotCount = updatedResidues.size,
            clusterCount = clusters.size,
            clusterNudges = clusterNudges,
            swarmNudges = swarmNudges,
            dreamInsightApplied = appliedInsight,
            summary = summary
        )
    }

    fun formatTraitsJson(observer: CreativeObserver): String {
        val entries = observer.traits.values.joinToString(",") {
            "\"${it.id}\":${"%.3f".format(it.strength)}"
        }
        return "{$entries}"
    }
}
