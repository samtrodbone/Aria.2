package com.example.aria

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class GovernanceAuditChain(
    private val storageFile: File? = null,
    private val maxRetainedEntries: Int = 240
) {
    private val lock = Any()
    private val entries = mutableListOf<GovernanceChainEntry>()
    private var lastHash = "GENESIS"
    private var nextSeq = 1

    init {
        loadFromDisk()
    }

    fun append(
        runId: String,
        stream: AuditStream,
        eventType: String,
        component: String,
        payload: Map<String, Any?>,
        nowMs: Long = System.currentTimeMillis()
    ): GovernanceChainEntry {
        val payloadJson = JSONObject().apply {
            payload.keys.sorted().forEach { k ->
                put(k, payload[k] ?: JSONObject.NULL)
            }
        }.toString()
        val payloadHash = AriaTextUtils.sha256Short(payloadJson)
        val entry = synchronized(lock) {
            val entryId = "gov-${AriaTextUtils.uid()}"
            val seq = nextSeq++
            val prev = lastHash
            val entryHash = computeEntryHash(
                entryId = entryId,
                seq = seq,
                runId = runId,
                stream = stream,
                eventType = eventType,
                component = component,
                payloadHash = payloadHash,
                prevHash = prev,
                timestamp = nowMs
            )
            val created = GovernanceChainEntry(
                entryId = entryId,
                seq = seq,
                runId = runId,
                stream = stream,
                eventType = eventType,
                component = component,
                payloadJson = payloadJson,
                payloadHash = payloadHash,
                prevHash = prev,
                entryHash = entryHash,
                timestamp = nowMs
            )
            entries.add(created)
            lastHash = entryHash
            trimIfNeededLocked()
            created
        }
        saveToDisk()
        return entry
    }

    fun verifyChain(): GovernanceChainVerificationResult {
        synchronized(lock) {
            if (entries.isEmpty()) {
                return GovernanceChainVerificationResult(
                    valid = true,
                    totalEntries = 0,
                    reason = "Chain clean (GENESIS, 0 entries)."
                )
            }
            var expectedPrev = if (entries.first().seq == 1) "GENESIS" else entries.first().prevHash
            for ((idx, e) in entries.withIndex()) {
                if (idx > 0 && e.seq <= entries[idx - 1].seq) {
                    return GovernanceChainVerificationResult(
                        valid = false,
                        totalEntries = entries.size,
                        tamperedEntryId = e.entryId,
                        reason = "Sequence monotonicity broken at ${e.entryId} (seq=${e.seq})."
                    )
                }
                if (e.prevHash != expectedPrev) {
                    return GovernanceChainVerificationResult(
                        valid = false,
                        totalEntries = entries.size,
                        tamperedEntryId = e.entryId,
                        reason = "Prev-hash mismatch at ${e.entryId} (seq=${e.seq})."
                    )
                }
                val actualPayloadHash = AriaTextUtils.sha256Short(e.payloadJson)
                if (actualPayloadHash != e.payloadHash) {
                    return GovernanceChainVerificationResult(
                        valid = false,
                        totalEntries = entries.size,
                        tamperedEntryId = e.entryId,
                        reason = "Payload tampered at ${e.entryId} (payloadHash mismatch)."
                    )
                }
                val recomputedEntryHash = computeEntryHash(
                    entryId = e.entryId,
                    seq = e.seq,
                    runId = e.runId,
                    stream = e.stream,
                    eventType = e.eventType,
                    component = e.component,
                    payloadHash = e.payloadHash,
                    prevHash = e.prevHash,
                    timestamp = e.timestamp
                )
                if (recomputedEntryHash != e.entryHash) {
                    return GovernanceChainVerificationResult(
                        valid = false,
                        totalEntries = entries.size,
                        tamperedEntryId = e.entryId,
                        reason = "Entry header hash mismatch at ${e.entryId} (seq=${e.seq})."
                    )
                }
                expectedPrev = e.entryHash
            }
            return GovernanceChainVerificationResult(
                valid = true,
                totalEntries = entries.size,
                reason = "Cryptographic SHA-256 chain verified (${entries.size} entries, head=${lastHash.take(10)})."
            )
        }
    }

    fun recentEntries(limit: Int = 25): List<GovernanceChainEntry> {
        synchronized(lock) {
            return entries.takeLast(limit).asReversed()
        }
    }

    fun replayRun(runId: String): List<GovernanceChainEntry> {
        synchronized(lock) {
            return entries.filter { it.runId == runId }
        }
    }

    internal fun replaceEntryForTamperTest(index: Int, transform: (GovernanceChainEntry) -> GovernanceChainEntry) {
        synchronized(lock) {
            if (index in entries.indices) {
                entries[index] = transform(entries[index])
            }
        }
    }

    private fun trimIfNeededLocked() {
        while (entries.size > maxRetainedEntries) {
            entries.removeAt(0)
        }
    }

    private fun computeEntryHash(
        entryId: String,
        seq: Int,
        runId: String,
        stream: AuditStream,
        eventType: String,
        component: String,
        payloadHash: String,
        prevHash: String,
        timestamp: Long
    ): String = AriaTextUtils.sha256Short(
        "$entryId|$seq|$runId|${stream.id}|$eventType|$component|$payloadHash|$prevHash|$timestamp"
    )

    private fun saveToDisk() {
        val file = storageFile ?: return
        runCatching {
            val arr = synchronized(lock) {
                JSONArray().apply {
                    entries.forEach { e ->
                        put(
                            JSONObject().apply {
                                put("entryId", e.entryId)
                                put("seq", e.seq)
                                put("runId", e.runId)
                                put("stream", e.stream.name)
                                put("eventType", e.eventType)
                                put("component", e.component)
                                put("payloadJson", e.payloadJson)
                                put("payloadHash", e.payloadHash)
                                put("prevHash", e.prevHash)
                                put("entryHash", e.entryHash)
                                put("timestamp", e.timestamp)
                            }
                        )
                    }
                }
            }
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(arr.toString())
            tmp.renameTo(file)
        }
    }

    private fun loadFromDisk() {
        val file = storageFile ?: return
        if (!file.exists()) return
        runCatching {
            val arr = JSONArray(file.readText())
            synchronized(lock) {
                entries.clear()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val stream = runCatching { AuditStream.valueOf(o.optString("stream", "AUDIT_EVENTS")) }
                        .getOrDefault(AuditStream.AUDIT_EVENTS)
                    val entry = GovernanceChainEntry(
                        entryId = o.getString("entryId"),
                        seq = o.getInt("seq"),
                        runId = o.getString("runId"),
                        stream = stream,
                        eventType = o.getString("eventType"),
                        component = o.getString("component"),
                        payloadJson = o.getString("payloadJson"),
                        payloadHash = o.getString("payloadHash"),
                        prevHash = o.getString("prevHash"),
                        entryHash = o.getString("entryHash"),
                        timestamp = o.getLong("timestamp")
                    )
                    entries.add(entry)
                }
                lastHash = entries.lastOrNull()?.entryHash ?: "GENESIS"
                nextSeq = (entries.maxOfOrNull { it.seq } ?: 0) + 1
            }
        }
    }
}

class RuntimeTelemetryTracker(
    private val windowSize: Int = 32
) {
    private val lock = Any()
    private val latencies = ArrayDeque<Long>()
    private val outcomesSuccess = ArrayDeque<Boolean>()

    fun recordSample(latencyMs: Long, succeeded: Boolean) {
        synchronized(lock) {
            if (latencyMs >= 0L) {
                latencies.addLast(latencyMs)
                while (latencies.size > windowSize) latencies.removeFirst()
            }
            outcomesSuccess.addLast(succeeded)
            while (outcomesSuccess.size > windowSize) outcomesSuccess.removeFirst()
        }
    }

    fun p95LatencyMs(fallbackMs: Long = 2_500L): Long {
        synchronized(lock) {
            if (latencies.isEmpty()) return fallbackMs
            val sorted = latencies.sorted()
            val idx = ((sorted.size - 1) * 0.95).toInt().coerceIn(0, sorted.lastIndex)
            return sorted[idx].coerceAtLeast(100L)
        }
    }

    fun failureRatePercent(): Float {
        synchronized(lock) {
            if (outcomesSuccess.isEmpty()) return 0f
            val failures = outcomesSuccess.count { !it }
            return (failures * 100f) / outcomesSuccess.size.toFloat()
        }
    }
}

class SloRollbackWatchdog {
    companion object {
        const val RECOVERY_TARGET_MS = 60_000L
        const val CRASH_REGRESSION_TRIGGER_PCT = 3.0f
    }

    private val lock = Any()
    private var activeWindow: SloWatchWindow? = null
    private var autoRollbacksTriggered = 0
    private var lastStatus = "No active post-revision SLO watch"
    private var lastRecoveryMs: Long? = null

    fun armRevisionWindow(
        proposalId: String,
        paramKey: String,
        previousValue: String,
        proposedValue: String,
        baselinePressure: Float,
        baselineFitness: Float,
        baselineLatencyMs: Long,
        baselineErrorRatePct: Float = 0f,
        nowMs: Long = System.currentTimeMillis()
    ) {
        synchronized(lock) {
            activeWindow = SloWatchWindow(
                proposalId = proposalId,
                paramKey = paramKey,
                previousValue = previousValue,
                proposedValue = proposedValue,
                baselinePressure = baselinePressure,
                baselineFitness = baselineFitness,
                baselineLatencyMs = baselineLatencyMs.coerceAtLeast(100L),
                baselineErrorRatePct = baselineErrorRatePct.coerceAtLeast(0f),
                armedAt = nowMs
            )
            lastStatus = "Watching ${paramKey}=${proposedValue} (baseFit=${"%.2f".format(baselineFitness)}, P95=${baselineLatencyMs.coerceAtLeast(100L)}ms)"
        }
    }

    fun clearWindow(reason: String = "Window cleared") {
        synchronized(lock) {
            activeWindow = null
            lastStatus = reason
        }
    }

    fun recordRecoveryDuration(durationMs: Long) {
        synchronized(lock) {
            lastRecoveryMs = durationMs.coerceAtLeast(0L)
        }
    }

    fun lastRecoveryDurationMs(): Long? = synchronized(lock) { lastRecoveryMs }

    fun evaluateObservation(
        currentPressure: Float,
        currentFitness: Float,
        observedLatencyMs: Long? = null,
        policyViolationCount: Int = 0,
        observedErrorRatePct: Float? = null
    ): SloEvaluationResult {
        synchronized(lock) {
            val win = activeWindow ?: return SloEvaluationResult(
                shouldRollback = false,
                reasonCodes = emptyList(),
                activeWindow = null,
                detail = lastStatus
            )
            val reasons = mutableListOf<String>()
            if (policyViolationCount > 0) {
                reasons.add("POLICY_VIOLATION_COUNT=$policyViolationCount")
            }
            if (currentPressure >= 0.72f || (currentPressure - win.baselinePressure) >= 0.18f) {
                reasons.add("FORMAL_PRESSURE_BREACH=${"%.2f".format(currentPressure)}")
            }
            if ((win.baselineFitness - currentFitness) >= 0.12f) {
                reasons.add("EMPIRICAL_FIT_DROP=${"%.2f".format(win.baselineFitness - currentFitness)}")
            }
            if (observedErrorRatePct != null && (observedErrorRatePct - win.baselineErrorRatePct) > CRASH_REGRESSION_TRIGGER_PCT) {
                reasons.add("CRASH_REGRESSION=${"%.1f".format(observedErrorRatePct - win.baselineErrorRatePct)}%")
            }
            var nextLatBreaches = win.consecutiveLatencyBreaches
            if (observedLatencyMs != null && observedLatencyMs > (win.baselineLatencyMs * 1.08).toLong()) {
                nextLatBreaches++
                if (nextLatBreaches >= 2) {
                    reasons.add("P95_LATENCY_REGRESSION_${observedLatencyMs}ms")
                }
            } else if (observedLatencyMs != null) {
                nextLatBreaches = 0
            }

            val updated = win.copy(
                consecutiveLatencyBreaches = nextLatBreaches,
                samplesObserved = win.samplesObserved + 1
            )
            activeWindow = updated

            return if (reasons.isNotEmpty()) {
                autoRollbacksTriggered++
                lastStatus = "Auto-rollback triggered for ${win.paramKey}: ${reasons.joinToString(", ")}"
                SloEvaluationResult(
                    shouldRollback = true,
                    reasonCodes = reasons,
                    activeWindow = updated,
                    detail = lastStatus
                )
            } else {
                lastStatus = "SLO nominal for ${win.paramKey} (${updated.samplesObserved} checks)"
                SloEvaluationResult(
                    shouldRollback = false,
                    reasonCodes = emptyList(),
                    activeWindow = updated,
                    detail = lastStatus
                )
            }
        }
    }

    fun currentStatus(): Pair<String, Int> = synchronized(lock) { lastStatus to autoRollbacksTriggered }
}
