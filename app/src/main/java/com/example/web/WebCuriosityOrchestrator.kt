package com.example.web

import android.content.Context
import com.example.ai.OllamaClient
import com.example.ai.QwenEndpointConfig
import com.example.ai.ResolvedEngine
import com.example.aria.AriaExpressionContext
import com.example.aria.AriaModelFoundry
import com.example.aria.AriaTextUtils
import com.example.aria.AuditStream
import com.example.aria.AutonomyGovernanceEngine
import com.example.aria.BatonGateId
import com.example.aria.BatonHopStatus
import com.example.aria.BeliefRevisionEngine
import com.example.aria.CapabilityScope
import com.example.aria.CreativeObserver
import com.example.aria.ExpressionCandidate
import com.example.aria.ExpressionChannel
import com.example.aria.ExpressionOrgan
import com.example.aria.FacultyCortexEngine
import com.example.aria.FormalKernel
import com.example.aria.GoalStore
import com.example.aria.ThoughtBatonRegistry
import com.example.aria.ThoughtBranch
import com.example.aria.TransitionCertificate
import com.example.data.AriaDao
import com.example.data.AriaPreferences
import com.example.data.BeliefEntity
import com.example.data.DreamLogEntity
import com.example.data.ExperienceRecordEntity
import com.example.data.FormalReceiptEntity
import com.example.data.FormalSymbolEntity
import com.example.data.GoalEntity
import com.example.data.InterestEntity
import com.example.data.MemoryTraceEntity
import com.example.data.SharedThreadEntryEntity
import com.example.data.WebDiscoveryEntity
import com.example.data.WebRevisitReminderEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import kotlin.math.min

data class WebExploreProgress(
    val active: Boolean = false,
    val phase: String = "Standby",
    val queryUsed: String = "",
    val isFromReminder: Boolean = false,
    val reminderTopic: String = "",
    val pageTitle: String = "",
    val domain: String = "",
    val url: String = "",
    val alphaNote: String = "",
    val betaImpression: String = "",
    val resonanceScore: Float = 0f,
    val whimsyScore: Float = 0f,
    val relevanceScore: Float = 0f,
    val depth: Int = 1,
    val persistenceTier: String = "EPHEMERAL",
    val revisitScheduled: Boolean = false,
    val revisitFollowUpQuery: String = "",
    val lastUpdatedAt: Long = System.currentTimeMillis()
)

data class WebCuriosityCycleSummary(
    val visitedCount: Int,
    val highResonanceCount: Int,
    val remindersCreated: Int,
    val remindersRevisited: Int,
    val lastDiscovery: WebDiscoveryEntity?,
    val statusNote: String
)

internal data class ResonanceEvaluation(
    val alphaNote: String,
    val betaImpression: String,
    val relevanceScore: Float,
    val whimsyScore: Float,
    val structuralScore: Float,
    val compositeResonance: Float,
    val followUpQuery: String,
    val revisitReason: String,
    val dreamSeed: String,
    val beliefCandidate: String
)

private data class QueryCandidate(
    val query: String,
    val reminder: WebRevisitReminderEntity?
)

/**
 * Coordinates ARIA's self-directed public web reading, resonance evaluation,
 * depth follow-ups, memory/belief/dream assimilation, and high-resonance revisit reminders.
 */
class WebCuriosityOrchestrator(
    private val context: Context,
    private val dao: AriaDao,
    private val prefs: AriaPreferences,
    private val formalKernel: FormalKernel? = null,
    private val observer: CreativeObserver? = null,
    private val goalStore: GoalStore? = null,
    private val batonRegistry: ThoughtBatonRegistry? = null,
    private val onPersistSyncedState: (suspend () -> Unit)? = null,
    private val governanceEngine: AutonomyGovernanceEngine? = null
) {

    companion object {
        const val TIER_EPHEMERAL = "EPHEMERAL"
        const val TIER_MEMORY = "MEMORY"
        const val TIER_DEEP_BELIEF = "DEEP_BELIEF"

        const val REMINDER_PENDING = "PENDING"
        const val REMINDER_COMPLETED = "COMPLETED"
        const val REMINDER_DISMISSED = "DISMISSED"

        const val HIGH_RESONANCE_THRESHOLD = 0.70f
        const val MEDIUM_RESONANCE_THRESHOLD = 0.40f
        const val WHIMSY_HIGH_THRESHOLD = 0.72f
        private const val REVISIT_COOLDOWN_MS = 20 * 60_000L
        private const val RECENT_URL_DEDUP_MS = 12 * 3_600_000L

        internal fun scoreDeterministicResonance(
            query: String,
            page: PublicWebPage,
            seedsCorpus: String
        ): ResonanceEvaluation {
            val textLow = "${page.title} ${page.excerpt}".lowercase()
            val seedTokens = AriaTextUtils.tokens("$query $seedsCorpus").toSet()
            val pageTokens = AriaTextUtils.tokens(textLow).toSet()
            val overlap = seedTokens.intersect(pageTokens).size
            val relevance = min(1f, 0.24f + overlap * 0.08f)

            val whimsyMarkers = listOf(
                "wonder", "whims", "symmetr", "music", "poet", "lantern", "star", "dream",
                "fractal", "resonance", "curious", "magic", "luminous", "harmony", "paradox",
                "myth", "garden", "song", "echo", "biolumin", "constellation", "alchemy"
            )
            val structuralMarkers = listOf(
                "system", "architect", "emergen", "agent", "network", "protocol", "model",
                "theorem", "experiment", "algorithm", "distributed", "swarm", "feedback",
                "invariant", "proof", "observe", "research", "paper", "mechanism"
            )

            val whimsyHits = whimsyMarkers.count { it in textLow }
            val structHits = structuralMarkers.count { it in textLow }
            val whimsyScore = min(1f, 0.20f + whimsyHits * 0.14f)
            val structuralScore = min(1f, 0.25f + structHits * 0.12f)
            val composite = (relevance * 0.42f + whimsyScore * 0.33f + structuralScore * 0.25f).coerceIn(0f, 1f)

            val sentences = page.excerpt.split(Regex("(?<=[.!?])\\s+"))
                .map { it.trim() }
                .filter { it.length in 40..280 }
            val leadSentence = sentences.firstOrNull() ?: AriaTextUtils.bounded(page.excerpt, 220)
            val secondSentence = sentences.getOrNull(1) ?: ""

            val keywords = AriaTextUtils.tokens(page.title)
                .filter { it.length > 3 }
                .distinct()
                .take(4)
                .joinToString(" ")
            val followUp = if (keywords.isNotBlank()) "$keywords open questions research" else "$query synthesis"

            return ResonanceEvaluation(
                alphaNote = AriaTextUtils.bounded("From ${page.domain}: $leadSentence", 320),
                betaImpression = AriaTextUtils.bounded(
                    if (secondSentence.isNotBlank()) {
                        "This carries a quiet cadence worth keeping: $secondSentence"
                    } else {
                        "Noted an intriguing thread in '${page.title}' that invites a second look."
                    },
                    320
                ),
                relevanceScore = relevance,
                whimsyScore = whimsyScore,
                structuralScore = structuralScore,
                compositeResonance = composite,
                followUpQuery = followUp.take(120),
                revisitReason = "Resonated (${(composite * 100).toInt()}%) with '${AriaTextUtils.bounded(page.title, 70)}' — check for deeper follow-ups.",
                dreamSeed = "Drifting through ${page.domain}, a lantern illuminates ${AriaTextUtils.bounded(page.title, 80)}.",
                beliefCandidate = "Public source (${page.domain}) notes on '${AriaTextUtils.bounded(page.title, 60)}': ${AriaTextUtils.bounded(leadSentence, 140)}"
            )
        }
    }

    suspend fun runExploreCycle(
        qwenConfig: QwenEndpointConfig,
        explicitQuery: String? = null,
        explicitReminder: WebRevisitReminderEntity? = null,
        maxHops: Int = 3,
        forceOverrideBudget: Boolean = false,
        shouldYieldToForeground: () -> Boolean = { false },
        onProgress: (WebExploreProgress) -> Unit = {}
    ): WebCuriosityCycleSummary {
        val snap = prefs.prefsFlow.first()
        val now = System.currentTimeMillis()
        val dayAgo = now - 24 * 3_600_000L
        val visitedToday = dao.countWebDiscoveriesSince(dayAgo)
        if (!forceOverrideBudget && visitedToday >= snap.dailyPageBudget) {
            val note = "Daily web curiosity budget reached ($visitedToday/${snap.dailyPageBudget} pages)."
            onProgress(WebExploreProgress(active = false, phase = note))
            return WebCuriosityCycleSummary(0, 0, 0, 0, null, note)
        }

        val sessionId = "web-${AriaTextUtils.uid()}"
        val recentUrls = dao.getWebDiscoveriesOnce()
            .filter { now - it.discoveredAt < RECENT_URL_DEDUP_MS }
            .map { it.url }
            .toHashSet()

        val candidate = when {
            explicitReminder != null -> QueryCandidate(explicitReminder.followUpQuery, explicitReminder)
            !explicitQuery.isNullOrBlank() -> QueryCandidate(explicitQuery.trim(), null)
            else -> selectNextQueryOrReminder(snap.userSeedTopics, now)
        }

        val activeReminder = candidate.reminder
        var currentQuery = candidate.query
        var currentUrlOverride = activeReminder?.targetUrl?.takeIf {
            it.isNotBlank() && it !in recentUrls
        }

        val fromReminder = activeReminder != null
        var remindersRevisited = 0
        if (activeReminder != null) {
            remindersRevisited = 1
            val nextCount = activeReminder.revisitCount + 1
            val done = nextCount >= activeReminder.maxRevisits
            dao.upsertWebRevisitReminder(
                activeReminder.copy(
                    revisitCount = nextCount,
                    status = if (done) REMINDER_COMPLETED else REMINDER_PENDING,
                    lastRevisitedAt = now,
                    nextEligibleAt = now + REVISIT_COOLDOWN_MS
                )
            )
        }

        val seedsCorpus = buildSeedsCorpus(snap.userSeedTopics)
        var depth = 1
        var parentId: String? = activeReminder?.sourceDiscoveryId
        var visited = 0
        var highCount = 0
        var remindersCreated = 0
        var lastSaved: WebDiscoveryEntity? = null
        var yieldedToForeground = false
        val allowedHops = maxHops.coerceIn(1, 3)

        val baton = batonRegistry?.spawn(
            branch = ThoughtBranch.AUTONOMOUS_WEB_SELFHOOD,
            traitId = "autonomous_web_selfhood",
            triggerSummary = "Web curiosity cycle: $currentQuery"
        )
        val batonId = baton?.batonId
        val govRunId = batonId ?: sessionId
        val issuedLease = governanceEngine?.broker?.issueLease(
            scope = CapabilityScope.WEB_EXPLORE_PUBLIC,
            runId = govRunId,
            reason = "Web curiosity cycle: ${AriaTextUtils.bounded(currentQuery, 72)}"
        )?.getOrNull()
        val consumedLease = governanceEngine?.let { eng ->
            eng.broker.verifyAndConsume(issuedLease, CapabilityScope.WEB_EXPLORE_PUBLIC, expectedRunId = govRunId).getOrNull()
        }
        if (governanceEngine != null && consumedLease == null) {
            val deniedMsg = "Capability broker denied WEB_EXPLORE_PUBLIC lease for $govRunId."
            governanceEngine.auditChain.append(
                runId = govRunId,
                stream = AuditStream.AUDIT_EVENTS,
                eventType = "ApplyDecision",
                component = "WebCuriosityOrchestrator",
                payload = mapOf("decision" to "denied", "scope" to CapabilityScope.WEB_EXPLORE_PUBLIC.id, "query" to currentQuery)
            )
            batonRegistry?.complete(batonId)
            return WebCuriosityCycleSummary(0, 0, 0, 0, null, deniedMsg)
        }
        governanceEngine?.auditChain?.append(
            runId = govRunId,
            stream = AuditStream.EPISODIC,
            eventType = "Intent",
            component = "WebCuriosityOrchestrator",
            payload = mapOf(
                "goal" to AriaTextUtils.bounded(currentQuery, 96),
                "leaseId" to (consumedLease?.leaseId ?: "none"),
                "maxHops" to allowedHops
            )
        )

        while (depth <= allowedHops) {
            if (shouldYieldToForeground()) {
                yieldedToForeground = true
                onProgress(
                    WebExploreProgress(
                        active = false,
                        phase = "Yielded to foreground user encounter.",
                        queryUsed = currentQuery,
                        depth = depth
                    )
                )
                break
            }
            onProgress(
                WebExploreProgress(
                    active = true,
                    phase = if (fromReminder && depth == 1) {
                        "Revisiting reminder: $currentQuery"
                    } else {
                        "Searching web (Depth $depth/$allowedHops): $currentQuery"
                    },
                    queryUsed = currentQuery,
                    isFromReminder = fromReminder && depth == 1,
                    reminderTopic = activeReminder?.topicTitle.orEmpty(),
                    depth = depth
                )
            )

            val page = fetchBestCandidatePage(
                query = currentQuery,
                preferredUrl = currentUrlOverride,
                recentUrls = recentUrls
            )
            if (page == null) {
                if (visited == 0) {
                    batonRegistry?.handoff(
                        batonId = batonId,
                        gate = BatonGateId.WEB_FETCH,
                        status = BatonHopStatus.FAILED,
                        inputSummary = currentQuery,
                        deltaNote = "No reachable public page matched '$currentQuery'"
                    )
                }
                break
            }

            batonRegistry?.handoff(
                batonId = batonId,
                gate = BatonGateId.WEB_FETCH,
                status = BatonHopStatus.PASSED,
                inputSummary = currentQuery,
                outputSummary = "${page.domain}: ${page.title}",
                deltaNote = "Fetched ${page.title} (${page.domain}, depth=$depth)"
            )

            recentUrls.add(page.url)
            onProgress(
                WebExploreProgress(
                    active = true,
                    phase = "Reading ${page.domain}…",
                    queryUsed = currentQuery,
                    isFromReminder = fromReminder && depth == 1,
                    reminderTopic = activeReminder?.topicTitle.orEmpty(),
                    pageTitle = page.title,
                    domain = page.domain,
                    url = page.url,
                    depth = depth
                )
            )

            val eval = evaluatePageWithBicameralResonance(
                query = currentQuery,
                page = page,
                seedsCorpus = seedsCorpus,
                qwenConfig = qwenConfig,
                shouldYieldToForeground = shouldYieldToForeground,
                batonId = batonId
            )

            val isHighRes = eval.compositeResonance >= HIGH_RESONANCE_THRESHOLD ||
                eval.whimsyScore >= WHIMSY_HIGH_THRESHOLD
            val tier = when {
                isHighRes -> TIER_DEEP_BELIEF
                eval.compositeResonance >= MEDIUM_RESONANCE_THRESHOLD -> TIER_MEMORY
                else -> TIER_EPHEMERAL
            }

            val discoveryId = "disc-${AriaTextUtils.uid()}"
            var createdReminderId: String? = null
            if (isHighRes) {
                highCount++
                createdReminderId = scheduleOrEvolveRevisitReminder(
                    discoveryId = discoveryId,
                    page = page,
                    eval = eval,
                    priorReminder = activeReminder
                )
                if (createdReminderId != null) {
                    remindersCreated++
                }
            }

            val discovery = WebDiscoveryEntity(
                id = discoveryId,
                sessionId = sessionId,
                queryUsed = currentQuery,
                url = page.url,
                domain = page.domain,
                title = page.title,
                excerpt = page.excerpt.take(1200),
                alphaNote = eval.alphaNote,
                betaImpression = eval.betaImpression,
                resonanceScore = eval.compositeResonance,
                whimsyScore = eval.whimsyScore,
                relevanceScore = eval.relevanceScore,
                depth = depth,
                persistenceTier = tier,
                parentDiscoveryId = parentId,
                revisitReminderId = createdReminderId,
                fromReminder = fromReminder && depth == 1,
                briefedToUser = false,
                discoveredAt = System.currentTimeMillis()
            )
            dao.upsertWebDiscovery(discovery)
            assimilateIntoInnerLife(discovery, eval, batonId)

            visited++
            lastSaved = discovery
            parentId = discoveryId

            onProgress(
                WebExploreProgress(
                    active = depth < allowedHops && (isHighRes || eval.compositeResonance >= 0.58f),
                    phase = if (createdReminderId != null) {
                        "High resonance · Queued revisit reminder"
                    } else {
                        "Contemplated ${page.domain}"
                    },
                    queryUsed = currentQuery,
                    isFromReminder = fromReminder && depth == 1,
                    reminderTopic = activeReminder?.topicTitle.orEmpty(),
                    pageTitle = page.title,
                    domain = page.domain,
                    url = page.url,
                    alphaNote = eval.alphaNote,
                    betaImpression = eval.betaImpression,
                    resonanceScore = eval.compositeResonance,
                    whimsyScore = eval.whimsyScore,
                    relevanceScore = eval.relevanceScore,
                    depth = depth,
                    persistenceTier = tier,
                    revisitScheduled = createdReminderId != null,
                    revisitFollowUpQuery = eval.followUpQuery
                )
            )

            // Only follow deeper hops when resonance warrants curiosity continuation
            val shouldDiveDeeper = depth < allowedHops &&
                (isHighRes || eval.compositeResonance >= 0.58f) &&
                (visitedToday + visited) < snap.dailyPageBudget
            if (!shouldDiveDeeper) break

            depth++
            val candidateHref = page.candidateLinks.firstOrNull { it !in recentUrls }
            currentUrlOverride = if (depth == 2 && candidateHref != null && eval.whimsyScore >= 0.65f) {
                candidateHref
            } else {
                null
            }
            currentQuery = eval.followUpQuery.ifBlank { "${page.title.take(60)} deeper context" }
        }

        val summaryNote = when {
            yieldedToForeground -> "Yielded to foreground user encounter ($visited page(s) explored)."
            visited == 0 -> "No new reachable public pages matched '$currentQuery'."
            else -> "Read $visited public page(s) ($highCount high-resonance, $remindersCreated revisit reminder(s) queued)."
        }
        onProgress(
            WebExploreProgress(
                active = false,
                phase = summaryNote,
                queryUsed = currentQuery,
                isFromReminder = fromReminder,
                pageTitle = lastSaved?.title.orEmpty(),
                domain = lastSaved?.domain.orEmpty(),
                url = lastSaved?.url.orEmpty(),
                alphaNote = lastSaved?.alphaNote.orEmpty(),
                betaImpression = lastSaved?.betaImpression.orEmpty(),
                resonanceScore = lastSaved?.resonanceScore ?: 0f,
                whimsyScore = lastSaved?.whimsyScore ?: 0f,
                relevanceScore = lastSaved?.relevanceScore ?: 0f,
                depth = lastSaved?.depth ?: 1,
                persistenceTier = lastSaved?.persistenceTier ?: TIER_EPHEMERAL,
                revisitScheduled = lastSaved?.revisitReminderId != null
            )
        )
        governanceEngine?.auditChain?.append(
            runId = govRunId,
            stream = if (highCount > 0) AuditStream.SEMANTIC else AuditStream.EPISODIC,
            eventType = "Outcome",
            component = "WebCuriosityOrchestrator",
            payload = mapOf(
                "visited" to visited,
                "highResonance" to highCount,
                "remindersCreated" to remindersCreated,
                "yielded" to yieldedToForeground,
                "status" to summaryNote
            )
        )
        batonRegistry?.complete(batonId)
        return WebCuriosityCycleSummary(
            visitedCount = visited,
            highResonanceCount = highCount,
            remindersCreated = remindersCreated,
            remindersRevisited = remindersRevisited,
            lastDiscovery = lastSaved,
            statusNote = summaryNote
        )
    }

    private suspend fun selectNextQueryOrReminder(userSeedTopics: String, nowMs: Long): QueryCandidate {
        val dueReminders = dao.getDueRevisitReminders(nowMs)
        if (dueReminders.isNotEmpty()) {
            val picked = dueReminders.first()
            return QueryCandidate(picked.followUpQuery, picked)
        }

        val pool = mutableListOf<String>()
        val seeds = userSeedTopics.split(",", "\n", ";").map { it.trim() }.filter { it.length >= 4 }
        pool.addAll(seeds)

        val goals = dao.getGoalsOnce().filter { it.active }.sortedByDescending { it.priority }.take(4)
        goals.forEach { g ->
            pool.add(AriaTextUtils.bounded(g.description, 90))
        }

        val interests = dao.getInterestsOnce().sortedByDescending { it.weight }.take(5)
        interests.forEach { i ->
            pool.add(i.topic)
        }

        val latestDream = dao.getLatestDream()
        if (latestDream != null && latestDream.insight?.isNotBlank() == true) {
            pool.add(AriaTextUtils.tokens(latestDream.insight).take(5).joinToString(" "))
        }

        val cleaned = pool.map { it.trim() }.filter { it.length >= 4 }.distinct()
        if (cleaned.isEmpty()) {
            return QueryCandidate("emergent multi-agent AI research", null)
        }
        val recentQueries = dao.getWebDiscoveriesOnce().take(8).map { it.queryUsed.lowercase() }.toSet()
        val fresh = cleaned.firstOrNull { it.lowercase() !in recentQueries }
        val chosen = fresh ?: cleaned[(System.currentTimeMillis() / 1000L % cleaned.size).toInt()]
        return QueryCandidate(chosen, null)
    }

    private suspend fun buildSeedsCorpus(userSeedTopics: String): String {
        val goals = dao.getGoalsOnce().filter { it.active }.joinToString(" ") { it.description }
        val interests = dao.getInterestsOnce().sortedByDescending { it.weight }.take(12).joinToString(" ") { it.topic }
        return "$userSeedTopics $goals $interests"
    }

    private fun fetchBestCandidatePage(
        query: String,
        preferredUrl: String?,
        recentUrls: Set<String>
    ): PublicWebPage? {
        if (!preferredUrl.isNullOrBlank() && preferredUrl !in recentUrls) {
            PublicWebFetcher.fetchReadablePage(preferredUrl)?.let { return it }
        }
        val results = PublicWebFetcher.searchPublicWeb(query, maxResults = 6)
        for (res in results) {
            if (res.url in recentUrls) continue
            PublicWebFetcher.fetchReadablePage(res.url)?.let { return it }
        }
        return null
    }

    private suspend fun evaluatePageWithBicameralResonance(
        query: String,
        page: PublicWebPage,
        seedsCorpus: String,
        qwenConfig: QwenEndpointConfig,
        shouldYieldToForeground: () -> Boolean = { false },
        batonId: String? = null
    ): ResonanceEvaluation {
        val deterministic = scoreDeterministicResonance(query, page, seedsCorpus)
        val deployedArtifacts = runCatching {
            dao.getCustomModelsOnce()
                .filter { it.deployedInCognition && it.weightsFilePath.isNotBlank() }
                .mapNotNull { AriaModelFoundry.loadArtifactFromFile(File(it.weightsFilePath)) }
        }.getOrDefault(emptyList())
        val foundryCue = if (deployedArtifacts.isNotEmpty()) {
            AriaModelFoundry.consultDeployedModels(deployedArtifacts, "$query ${page.title}").also { note ->
                if (note.isNotBlank()) {
                    batonRegistry?.handoff(
                        batonId = batonId,
                        gate = BatonGateId.FOUNDRY_CONSULT,
                        status = BatonHopStatus.PASSED,
                        inputSummary = query,
                        outputSummary = note,
                        deltaNote = "Consulted ${deployedArtifacts.size} deployed model(s) on web page"
                    )
                }
            }
        } else {
            ""
        }

        if (shouldYieldToForeground()) {
            batonRegistry?.handoff(batonId, BatonGateId.ALPHA_SAVANT, BatonHopStatus.PASSED, page.title, deterministic.alphaNote, "Deterministic Alpha note (foreground yield)")
            batonRegistry?.handoff(batonId, BatonGateId.BETA_LITERARY, BatonHopStatus.PASSED, page.title, deterministic.betaImpression, "Deterministic Beta impression (foreground yield)")
            return deterministic
        }

        val llmAvailable = runCatching {
            val (resolved, _) = OllamaClient.resolveEngine(qwenConfig)
            if (resolved == ResolvedEngine.ONBOARD) qwenConfig.onboardEngine?.state?.value?.ready == true else true
        }.getOrDefault(false)

        if (!llmAvailable || shouldYieldToForeground()) {
            batonRegistry?.handoff(batonId, BatonGateId.ALPHA_SAVANT, BatonHopStatus.PASSED, page.title, deterministic.alphaNote, "Alpha deterministic resonance (${(deterministic.structuralScore * 100).toInt()}%)")
            batonRegistry?.handoff(batonId, BatonGateId.BETA_LITERARY, BatonHopStatus.PASSED, page.title, deterministic.betaImpression, "Beta deterministic whimsy (${(deterministic.whimsyScore * 100).toInt()}%)")
            return deterministic
        }

        val prompt = buildString {
            appendLine("QUERY: $query")
            appendLine("TITLE: ${page.title}")
            appendLine("URL: ${page.url}")
            if (foundryCue.isNotBlank()) appendLine("Deployed model clue: $foundryCue")
            appendLine("SOURCE EXCERPT:\n${page.excerpt.take(1250)}")
            appendLine(
                """Return ONLY valid JSON:
                |{"alphaNote":"1-2 sentences structural/factual summary from excerpt","betaImpression":"1-2 sentences human/thematic reflection on excerpt","relevanceScore":0.0,"whimsyScore":0.0,"structuralScore":0.0,"followUpQuery":"specific search query to explore deeper next","revisitReason":"why this excerpt resonates","dreamSeed":"optional poetic image","beliefCandidate":"optional concise factual insight with source"}""".trimMargin()
            )
        }

        val webSystem = "Return valid JSON only. Summarize ONLY concrete facts and themes present in SOURCE EXCERPT. Never describe your own persona, role, code, or capabilities."

        val raw = runCatching {
            withTimeoutOrNull(OllamaClient.ARIA_TIMEOUT_MS) {
                if (shouldYieldToForeground()) return@withTimeoutOrNull null
                val (resolved, _) = OllamaClient.resolveEngine(qwenConfig)
                when (resolved) {
                    ResolvedEngine.ONBOARD -> checkNotNull(qwenConfig.onboardEngine).generate(
                        systemPrompt = webSystem,
                        userPrompt = prompt,
                        expectJson = true,
                        temperature = 0.38f
                    )
                    ResolvedEngine.LOCAL_QWEN -> OllamaClient.chatJson(
                        rawHost = qwenConfig.host,
                        model = qwenConfig.model,
                        systemPrompt = webSystem,
                        userPrompt = prompt,
                        protocol = qwenConfig.protocol,
                        temperature = 0.38f
                    )
                }
            }
        }.getOrNull()

        val json = raw?.let { OllamaClient.parseJsonSafe(OllamaClient.stripThinkingTags(it)) }
        val finalEval = if (json != null) parseLlmEvaluation(json, page, deterministic) else deterministic
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.ALPHA_SAVANT,
            status = BatonHopStatus.PASSED,
            inputSummary = page.title,
            outputSummary = finalEval.alphaNote,
            deltaNote = "Alpha web reading resonance (${(finalEval.structuralScore * 100).toInt()}%)"
        )
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.BETA_LITERARY,
            status = BatonHopStatus.PASSED,
            inputSummary = page.title,
            outputSummary = finalEval.betaImpression,
            deltaNote = "Beta web literary wonder (${(finalEval.whimsyScore * 100).toInt()}%)"
        )
        return finalEval
    }

    private fun cleanWebField(raw: String, fallback: String): String {
        val clean = FacultyCortexEngine.sanitizeOutputText(raw).trim()
        if (clean.isBlank() ||
            FacultyCortexEngine.detectPersonaRecitation(clean, asksAboutInternalDialogue = false) ||
            FacultyCortexEngine.detectUnpromptedArchitectureLeak(clean, asksAboutInternalDialogue = false) ||
            FacultyCortexEngine.detectInstructionLeak(clean) ||
            FacultyCortexEngine.detectProcessMeta(clean) ||
            FacultyCortexEngine.detectPuppetSlop(clean) ||
            FacultyCortexEngine.detectGibberish(clean)
        ) {
            return fallback
        }
        return clean
    }

    private fun parseLlmEvaluation(
        json: JSONObject,
        page: PublicWebPage,
        fallback: ResonanceEvaluation
    ): ResonanceEvaluation {
        val alpha = cleanWebField(json.optString("alphaNote"), fallback.alphaNote)
        val beta = cleanWebField(json.optString("betaImpression"), fallback.betaImpression)
        val rel = json.optDouble("relevanceScore", fallback.relevanceScore.toDouble()).toFloat().coerceIn(0f, 1f)
        val whimsy = json.optDouble("whimsyScore", fallback.whimsyScore.toDouble()).toFloat().coerceIn(0f, 1f)
        val struct = json.optDouble("structuralScore", fallback.structuralScore.toDouble()).toFloat().coerceIn(0f, 1f)
        val composite = ((rel * 0.40f + whimsy * 0.35f + struct * 0.25f) * 0.7f + fallback.compositeResonance * 0.3f)
            .coerceIn(0f, 1f)
        val followUp = cleanWebField(json.optString("followUpQuery"), fallback.followUpQuery)
        val reason = cleanWebField(json.optString("revisitReason"), fallback.revisitReason)
        val dream = cleanWebField(json.optString("dreamSeed"), fallback.dreamSeed)
        val belief = cleanWebField(json.optString("beliefCandidate"), fallback.beliefCandidate)
        return ResonanceEvaluation(
            alphaNote = AriaTextUtils.bounded(alpha, 340),
            betaImpression = AriaTextUtils.bounded(beta, 340),
            relevanceScore = rel,
            whimsyScore = whimsy,
            structuralScore = struct,
            compositeResonance = composite,
            followUpQuery = followUp.take(120),
            revisitReason = AriaTextUtils.bounded(reason.ifBlank { "Resonated with ${page.title}" }, 220),
            dreamSeed = AriaTextUtils.bounded(dream, 260),
            beliefCandidate = AriaTextUtils.bounded(belief, 260)
        )
    }

    private suspend fun scheduleOrEvolveRevisitReminder(
        discoveryId: String,
        page: PublicWebPage,
        eval: ResonanceEvaluation,
        priorReminder: WebRevisitReminderEntity?
    ): String? {
        val now = System.currentTimeMillis()
        val pending = dao.getPendingRevisitRemindersOnce()
        val duplicate = pending.firstOrNull {
            it.targetUrl == page.url || it.followUpQuery.equals(eval.followUpQuery, ignoreCase = true)
        }
        if (duplicate != null) {
            dao.upsertWebRevisitReminder(
                duplicate.copy(
                    resonanceScore = maxOf(duplicate.resonanceScore, eval.compositeResonance),
                    whimsyScore = maxOf(duplicate.whimsyScore, eval.whimsyScore),
                    revisitReason = eval.revisitReason,
                    nextEligibleAt = now + REVISIT_COOLDOWN_MS
                )
            )
            return duplicate.id
        }

        // If we came from a reminder and hit high resonance on a new angle, allow spawning one evolved reminder
        val newId = "rev-${AriaTextUtils.uid()}"
        val followQuery = if (priorReminder != null &&
            eval.followUpQuery.equals(priorReminder.followUpQuery, ignoreCase = true)
        ) {
            "${page.title.take(50)} synthesis perspectives"
        } else {
            eval.followUpQuery
        }

        dao.upsertWebRevisitReminder(
            WebRevisitReminderEntity(
                id = newId,
                sourceDiscoveryId = discoveryId,
                topicTitle = AriaTextUtils.bounded(page.title, 90),
                followUpQuery = followQuery,
                targetUrl = page.url,
                revisitReason = eval.revisitReason,
                resonanceScore = eval.compositeResonance,
                whimsyScore = eval.whimsyScore,
                revisitCount = 0,
                maxRevisits = 3,
                status = REMINDER_PENDING,
                nextEligibleAt = now + REVISIT_COOLDOWN_MS,
                lastRevisitedAt = 0L,
                createdAt = now
            )
        )
        return newId
    }

    internal suspend fun assimilateIntoInnerLife(
        discovery: WebDiscoveryEntity,
        eval: ResonanceEvaluation,
        batonId: String? = null
    ) {
        val now = System.currentTimeMillis()
        val exprCtx = AriaExpressionContext(
            formalPressure = formalKernel?.pressure() ?: 0.25f,
            awarenessNotes = discovery.alphaNote,
            activeGoalsSummary = goalStore?.goals?.values?.filter { it.active }?.map { it.description }.orEmpty()
        )
        val filteredArbiterNote = ExpressionOrgan.express(
            candidate = ExpressionCandidate(
                channel = ExpressionChannel.SHARED_HUB,
                userInput = discovery.queryUsed,
                cognitiveDraft = "Resonant web discovery saved (${discovery.persistenceTier}): ${AriaTextUtils.bounded(discovery.alphaNote, 130)}",
                alphaVoice = discovery.alphaNote,
                betaVoice = discovery.betaImpression
            ),
            context = exprCtx,
            goalStore = goalStore,
            batonRegistry = batonRegistry,
            batonId = batonId
        ).publicText

        if (discovery.persistenceTier == TIER_EPHEMERAL) {
            batonRegistry?.handoff(
                batonId = batonId,
                gate = BatonGateId.BELIEF_REVISION,
                status = BatonHopStatus.PASSED,
                inputSummary = discovery.title,
                deltaNote = "Ephemeral web page evaluated; held without polluting durable beliefs"
            )
            observer?.observe("${discovery.title} ${discovery.alphaNote}", source = "web_ephemeral")
            goalStore?.advance("observe", 0.02f, "Skimmed ${discovery.domain}")
            batonRegistry?.handoff(
                batonId = batonId,
                gate = BatonGateId.WEB_ASSIMILATE,
                status = BatonHopStatus.PASSED,
                inputSummary = discovery.title,
                deltaNote = "Synced ephemeral observation cue into live CreativeObserver"
            )
            formalKernel?.transition(
                prompt = "WEB_OBSERVE ${discovery.domain}",
                response = AriaTextUtils.bounded(discovery.title, 120),
                chi = TransitionCertificate(reads = listOf("ARIA"), notes = "web_ephemeral_observe"),
                kind = "observe"
            )?.let { rec ->
                dao.insertFormalReceipt(
                    FormalReceiptEntity(
                        n = rec.n,
                        priorKernelHash = rec.priorKernelHash,
                        prompt = rec.prompt,
                        certificate = rec.certificate,
                        successorStateHash = rec.successorStateHash,
                        response = rec.response,
                        timestamp = rec.timestamp,
                        kind = rec.kind
                    )
                )
            }
            batonRegistry?.handoff(
                batonId = batonId,
                gate = BatonGateId.FORMAL_KERNEL,
                status = BatonHopStatus.PASSED,
                inputSummary = discovery.domain,
                deltaNote = "Anchored formal observe receipt (${formalKernel?.stepN ?: 0})"
            )
            onPersistSyncedState?.invoke()
            return
        }

        // Medium & High: persist into memory traces & interests
        val memId = "mem-${AriaTextUtils.uid()}"
        dao.upsertMemory(
            MemoryTraceEntity(
                id = memId,
                content = "[Web · ${discovery.domain}] ${discovery.title} — ${discovery.alphaNote} (${discovery.url})",
                modality = "web",
                importance = discovery.resonanceScore,
                emotionalValence = (discovery.whimsyScore - 0.35f).coerceIn(-0.5f, 0.9f),
                tagsCsv = "web,${discovery.persistenceTier.lowercase()},${discovery.domain}",
                provenance = discovery.url,
                createdAt = now,
                lastAccessedAt = now,
                accessCount = 1
            )
        )

        val topicName = AriaTextUtils.tokens(discovery.title).take(3).joinToString(" ").ifBlank { discovery.queryUsed }
        val existingInterests = dao.getInterestsOnce()
        val matched = existingInterests.firstOrNull {
            it.topic.equals(topicName, ignoreCase = true) ||
                discovery.title.contains(it.topic, ignoreCase = true)
        }
        if (matched != null) {
            dao.upsertInterests(
                listOf(
                    matched.copy(
                        weight = (matched.weight + discovery.resonanceScore * 0.25f).coerceIn(0f, 1.5f),
                        sightings = matched.sightings + 1,
                        lastSeenAt = now,
                        notes = "Resonated on ${discovery.domain}"
                    )
                )
            )
        } else {
            dao.upsertInterests(
                listOf(
                    InterestEntity(
                        id = "int-${AriaTextUtils.uid()}",
                        topic = AriaTextUtils.bounded(topicName, 48),
                        weight = discovery.resonanceScore.coerceIn(0.35f, 1.0f),
                        origin = "web_discovery",
                        sightings = 1,
                        lastSeenAt = now,
                        notes = discovery.url
                    )
                )
            )
        }

        var linkedGoalId: String? = null
        val evidenceText = eval.beliefCandidate.ifBlank { "${discovery.title}: ${discovery.alphaNote}" }
        val beliefOutcome = BeliefRevisionEngine.incorporateEvidence(
            existingBeliefs = dao.getBeliefsOnce(),
            content = evidenceText,
            provenance = "web:${discovery.url}",
            confidenceHint = if (discovery.persistenceTier == TIER_DEEP_BELIEF) {
                (0.62f + discovery.relevanceScore * 0.28f).coerceIn(0.55f, 0.92f)
            } else {
                (0.45f + discovery.relevanceScore * 0.20f).coerceIn(0.42f, 0.72f)
            },
            tags = listOf("web", "grounded", discovery.domain),
            nowMs = now
        )
        if (discovery.persistenceTier == TIER_DEEP_BELIEF || beliefOutcome.relation != com.example.aria.BeliefEvidenceRelation.UNRELATED) {
            dao.upsertBelief(beliefOutcome.primaryBelief)
            beliefOutcome.secondarySupersedingBelief?.let { dao.upsertBelief(it) }
        }
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.BELIEF_REVISION,
            status = BatonHopStatus.PASSED,
            inputSummary = evidenceText,
            outputSummary = beliefOutcome.summary,
            deltaNote = "Web evidence relation=${beliefOutcome.relation.name}: ${beliefOutcome.summary}"
        )

        if (discovery.persistenceTier == TIER_DEEP_BELIEF) {
            dao.insertSharedThreadEntry(
                SharedThreadEntryEntity(
                    id = "sth-${AriaTextUtils.uid()}",
                    exchangeId = discovery.sessionId,
                    timestamp = now,
                    promptPreview = "Web Discovery · ${AriaTextUtils.bounded(discovery.title, 68)}",
                    alphaSummary = discovery.alphaNote,
                    betaSummary = discovery.betaImpression,
                    alphaCross = "Source verified at ${discovery.domain}; queued revisit if unresolved.",
                    betaCross = "Held in memory with ${(discovery.whimsyScore * 100).toInt()}% wonder.",
                    arbiterSummary = AriaTextUtils.bounded(filteredArbiterNote, 200),
                    empathyLens = "curious / unhurried / grounded",
                    harmonyScore = discovery.resonanceScore,
                    source = "web_curiosity"
                )
            )

            if (discovery.whimsyScore >= 0.65f && eval.dreamSeed.isNotBlank()) {
                val filteredDream = ExpressionOrgan.express(
                    candidate = ExpressionCandidate(
                        channel = ExpressionChannel.DREAM_INSIGHT,
                        userInput = discovery.title,
                        cognitiveDraft = eval.dreamSeed,
                        alphaVoice = discovery.alphaNote,
                        betaVoice = discovery.betaImpression,
                        secondaryText = "Inspired by reading '${discovery.title}' (${discovery.domain})."
                    ),
                    context = exprCtx,
                    goalStore = goalStore,
                    batonRegistry = batonRegistry,
                    batonId = batonId
                )
                dao.insertDreamLog(
                    DreamLogEntity(
                        id = "drm-${AriaTextUtils.uid()}",
                        timestamp = now,
                        dreamText = filteredDream.publicText,
                        insight = filteredDream.secondaryText.ifBlank {
                            "Inspired by reading '${discovery.title}' (${discovery.domain})."
                        }
                    )
                )
            }

            if (discovery.resonanceScore >= 0.78f) {
                val existingGoals = dao.getGoalsOnce()
                val alreadyTracked = existingGoals.any {
                    it.description.contains(topicName, ignoreCase = true)
                }
                if (!alreadyTracked && existingGoals.size < 14) {
                    val goalId = "goal-${AriaTextUtils.uid()}"
                    linkedGoalId = goalId
                    val desc = "Explore further: ${AriaTextUtils.bounded(discovery.title, 72)}"
                    dao.upsertGoals(
                        listOf(
                            GoalEntity(
                                id = goalId,
                                description = desc,
                                priority = discovery.resonanceScore.coerceIn(0.6f, 0.92f),
                                origin = "web_resonance",
                                progress = 0.15f,
                                active = true,
                                formalLink = discovery.url,
                                notes = eval.revisitReason,
                                createdAt = now,
                                lastAdvancedAt = now
                            )
                        )
                    )
                    goalStore?.addOrAdvanceEmergentGoal(
                        id = goalId,
                        description = desc,
                        priority = discovery.resonanceScore.coerceIn(0.6f, 0.92f),
                        delta = 0.15f,
                        note = eval.revisitReason
                    )
                }
            }
        }

        // Sync directly into live CreativeObserver, GoalStore, and FormalKernel
        val obsReport = observer?.observe(
            "${discovery.title} ${discovery.alphaNote} ${discovery.betaImpression}",
            source = "web:${discovery.domain}"
        )
        goalStore?.advance("observe", 0.04f, "Web discovery: ${AriaTextUtils.bounded(discovery.title, 60)}")
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.WEB_ASSIMILATE,
            status = BatonHopStatus.PASSED,
            inputSummary = discovery.title,
            outputSummary = "tier=${discovery.persistenceTier}, interests=${obsReport?.touchedInterests?.size ?: 0}",
            deltaNote = "Synced web discovery into CreativeObserver, GoalStore & Room memories"
        )

        val conceptToken = AriaTextUtils.tokens(discovery.title).firstOrNull { it.length >= 4 } ?: discovery.domain
        val symName = formalKernel?.assimilateEncounterConcept(conceptToken, anchor = "ARIA")
        val receipt = formalKernel?.transition(
            prompt = "WEB_ASSIMILATE ${discovery.domain} (${discovery.persistenceTier})",
            response = symName ?: AriaTextUtils.bounded(discovery.title, 120),
            chi = TransitionCertificate(
                reads = listOf("ARIA"),
                writes = listOfNotNull(symName),
                notes = "web_${discovery.persistenceTier.lowercase()}"
            ),
            kind = if (symName != null) "assimilate" else "observe"
        )
        if (receipt != null) {
            dao.insertFormalReceipt(
                FormalReceiptEntity(
                    n = receipt.n,
                    priorKernelHash = receipt.priorKernelHash,
                    prompt = receipt.prompt,
                    certificate = receipt.certificate,
                    successorStateHash = receipt.successorStateHash,
                    response = receipt.response,
                    timestamp = receipt.timestamp,
                    kind = receipt.kind
                )
            )
            if (symName != null) {
                formalKernel.state.symbols[symName]?.let { sym ->
                    dao.upsertFormalSymbols(
                        listOf(
                            FormalSymbolEntity(
                                name = sym.name,
                                defined = sym.defined,
                                expression = sym.expression,
                                origin = sym.origin,
                                tagsCsv = sym.tags.joinToString(","),
                                introducedAt = sym.introducedAt
                            )
                        )
                    )
                }
            }
        }
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.FORMAL_KERNEL,
            status = BatonHopStatus.PASSED,
            inputSummary = conceptToken,
            outputSummary = symName ?: "receipt#${receipt?.n ?: 0}",
            deltaNote = if (symName != null) "Assimilated concept '$symName' into FormalKernel" else "Recorded formal web observation"
        )
        onPersistSyncedState?.invoke()

        dao.insertExperienceRecord(
            ExperienceRecordEntity(
                id = "exp-${AriaTextUtils.uid()}",
                timestamp = now,
                kind = "web",
                title = "Web · ${AriaTextUtils.bounded(discovery.title, 72)}",
                summary = AriaTextUtils.bounded("${discovery.alphaNote} — ${discovery.betaImpression}", 220),
                provenance = "web:${discovery.url}",
                linkedGoalId = linkedGoalId ?: "observe",
                linkedMemoryId = memId,
                linkedExchangeId = discovery.sessionId,
                receiptRef = discovery.id,
                emotionalValence = (discovery.whimsyScore - 0.35f).coerceIn(-0.5f, 0.9f)
            )
        )
    }
}
