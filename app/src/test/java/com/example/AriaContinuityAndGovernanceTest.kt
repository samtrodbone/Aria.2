package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AriaExtendedAiService
import com.example.ai.OnboardLlmEngine
import com.example.ai.QwenEndpointConfig
import com.example.aria.AriaConstitution
import com.example.aria.AriaExpressionContext
import com.example.aria.CreativeObserver
import com.example.aria.FormalKernel
import com.example.aria.GoalStore
import com.example.aria.Stakes
import com.example.aria.TransitionCertificate
import com.example.data.AriaDatabase
import com.example.data.AriaPreferences
import com.example.data.ConfigProposalEntity
import com.example.data.ExperienceRecordEntity
import com.example.data.FacultyStateEntity
import com.example.data.FormalReceiptEntity
import com.example.data.FormalSymbolEntity
import com.example.data.GoalEntity
import com.example.data.InterestEntity
import com.example.data.MemoryTraceEntity
import com.example.data.ResidueEntity
import com.example.data.SelfWriteProposalEntity
import com.example.data.SharedThreadEntryEntity
import com.example.data.TraitStateEntity
import com.example.ui.AriaExtendedController
import com.example.ui.AriaUiState
import com.example.web.WebCuriosityOrchestrator
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AriaContinuityAndGovernanceTest {

    private lateinit var context: Context
    private val tempDbFiles = mutableListOf<File>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        tempDbFiles.forEach { file ->
            file.delete()
            File("${file.absolutePath}-wal").delete()
            File("${file.absolutePath}-shm").delete()
        }
    }

    private fun newTempDbFile(name: String): File {
        val f = File(context.cacheDir, "$name-${System.nanoTime()}.db")
        if (f.exists()) f.delete()
        tempDbFiles.add(f)
        return f
    }

    private suspend fun awaitCondition(timeoutMs: Long = 3500L, predicate: suspend () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return true
            delay(25L)
        }
        return predicate()
    }

    @Test
    fun crossSessionRoomPersistenceRehydratesFacultiesGoalsSymbolsAndExperienceHistory() = runBlocking {
        val dbFile = newTempDbFile("continuity_rehydrate")
        val db1 = Room.databaseBuilder(context, AriaDatabase::class.java, dbFile.absolutePath)
            .addMigrations(AriaDatabase.MIGRATION_6_7, AriaDatabase.MIGRATION_7_8, AriaDatabase.MIGRATION_8_9)
            .allowMainThreadQueries()
            .build()

        val dao1 = db1.ariaDao()
        dao1.upsertFacultyState(
            FacultyStateEntity(
                facultyId = "alpha",
                role = "structural / analytic / causal",
                identityVow = "Verify causal closure",
                temperamentSignature = "clear-scored",
                siblingPosture = "meets Beta as equal",
                encounterCount = 7,
                currentFocusJson = "[\"formal continuity\",\"self-revision guards\"]",
                recentThoughtsJson = "[\"Checked pressure=0.22\"]",
                unresolvedQuestionsJson = "[\"How does experience lineage cluster?\"]",
                sharedThreadJson = "[\"Alpha->Beta: invariants hold\"]",
                lastShift = "Anchored invariant",
                lastEncounter = "Check persistence",
                lastResponse = "Verified continuity path.",
                revision = 4,
                updatedAt = 1_750_000_000_000L
            )
        )
        dao1.upsertFacultyState(
            FacultyStateEntity(
                facultyId = "beta",
                role = "empathetic / aesthetic / poetic",
                identityVow = "Hold warmth without flattery",
                temperamentSignature = "luminous-restrained",
                siblingPosture = "meets Alpha as equal",
                encounterCount = 7,
                currentFocusJson = "[\"quiet candor\"]",
                recentThoughtsJson = "[\"Tuned pacing\"]",
                unresolvedQuestionsJson = "[\"What lingers after silence?\"]",
                sharedThreadJson = "[\"Beta->Alpha: keep cadence human\"]",
                lastShift = "Softened cadence",
                lastEncounter = "Check persistence",
                lastResponse = "Carrying warmth across restarts.",
                revision = 4,
                updatedAt = 1_750_000_000_000L
            )
        )
        dao1.insertSharedThreadEntry(
            SharedThreadEntryEntity(
                id = "st_1",
                exchangeId = "ex_1",
                timestamp = 1_750_000_000_100L,
                promptPreview = "Check persistence",
                alphaSummary = "Alpha summary",
                betaSummary = "Beta summary",
                alphaCross = "Alpha cross",
                betaCross = "Beta cross",
                arbiterSummary = "Arbiter synthesis",
                empathyLens = "calm",
                harmonyScore = 0.89f,
                source = "encounter"
            )
        )
        dao1.upsertTraits(
            listOf(
                TraitStateEntity(
                    id = "curious",
                    label = "Follows open questions",
                    strength = 0.77f,
                    origin = "seeded",
                    evidence = 3,
                    notes = "tested",
                    updatedAt = 1_750_000_000_000L
                )
            )
        )
        dao1.upsertInterests(
            listOf(
                InterestEntity(
                    id = "int_sym",
                    topic = "harmonic symmetry",
                    weight = 0.81f,
                    origin = "web",
                    sightings = 2,
                    lastSeenAt = 1_750_000_000_000L,
                    notes = ""
                )
            )
        )
        dao1.upsertGoals(
            listOf(
                GoalEntity(
                    id = "understand",
                    description = "Understand deeply",
                    priority = 0.9f,
                    origin = "constitutional",
                    progress = 0.55f,
                    active = true,
                    formalLink = "ARIA",
                    notes = "tested",
                    createdAt = 1_750_000_000_000L,
                    lastAdvancedAt = 1_750_000_000_000L
                )
            )
        )
        dao1.upsertFormalSymbols(
            listOf(
                FormalSymbolEntity(
                    name = "Lineage",
                    defined = false,
                    expression = "",
                    origin = "primitive",
                    tagsCsv = "identity",
                    introducedAt = 1_750_000_000_000L
                )
            )
        )
        dao1.insertFormalReceipt(FormalReceiptEntity(9, "prev", "VERIFY", "cert", "next", "ok", 1_750_000_000_200L, "transition"))
        dao1.upsertResidue(
            ResidueEntity(
                id = "res_1",
                text = "Unfinished question on lineage",
                source = "encounter",
                intensity = 0.74f,
                emotionalValence = 0.2f,
                tagsCsv = "lineage",
                status = "active",
                resolved = false,
                visits = 1,
                clusterId = 1,
                embeddingCsv = "",
                timestamp = 1_750_000_000_250L,
                lastDecayAt = 1_750_000_000_250L
            )
        )
        dao1.upsertMemory(
            MemoryTraceEntity(
                id = "mem_1",
                content = "Persisted insight on harmonic symmetry",
                modality = "observation",
                importance = 0.82f,
                emotionalValence = 0.4f,
                tagsCsv = "symmetry",
                provenance = "web",
                createdAt = 1_750_000_000_260L,
                lastAccessedAt = 1_750_000_000_260L,
                accessCount = 1
            )
        )
        dao1.insertExperienceRecord(
            ExperienceRecordEntity(
                id = "exp_1",
                timestamp = 1_750_000_000_300L,
                kind = "web_discovery",
                title = "Harmonic Symmetry",
                summary = "Linked discovery, memory, residue, and receipt.",
                provenance = "web-curiosity",
                linkedGoalId = "understand",
                linkedResidueId = "res_1",
                linkedMemoryId = "mem_1",
                linkedExchangeId = "ex_1",
                receiptRef = "n=9",
                emotionalValence = 0.45f
            )
        )
        db1.close()

        // Reopen DB from disk (simulates fresh process launch across sessions)
        val db2 = Room.databaseBuilder(context, AriaDatabase::class.java, dbFile.absolutePath)
            .addMigrations(AriaDatabase.MIGRATION_6_7, AriaDatabase.MIGRATION_7_8, AriaDatabase.MIGRATION_8_9)
            .allowMainThreadQueries()
            .build()
        try {
            val dao2 = db2.ariaDao()
            val faculties = dao2.getFacultyStatesOnce()
            assertEquals(2, faculties.size)
            assertEquals(7, faculties.first { it.facultyId == "alpha" }.encounterCount)
            assertEquals("Verify causal closure", faculties.first { it.facultyId == "alpha" }.identityVow)
            assertEquals("Hold warmth without flattery", faculties.first { it.facultyId == "beta" }.identityVow)
            assertEquals(1, dao2.getSharedThreadOnce().size)
            assertEquals(0.77f, dao2.getTraitsOnce().first().strength, 0.001f)
            assertEquals("harmonic symmetry", dao2.getInterestsOnce().first().topic)
            assertEquals(0.55f, dao2.getGoalsOnce().first().progress, 0.001f)
            assertTrue(dao2.getFormalSymbolsOnce().any { it.name == "Lineage" })
            assertEquals(9, dao2.getFormalReceiptsOnce().last().n)

            val byGoal = dao2.getExperienceForGoalOnce("understand")
            assertEquals(1, byGoal.size)
            assertEquals("res_1", byGoal.first().linkedResidueId)
            assertEquals("mem_1", byGoal.first().linkedMemoryId)
            assertEquals("ex_1", byGoal.first().linkedExchangeId)
            assertEquals("n=9", byGoal.first().receiptRef)

            val byResidue = dao2.getExperienceForResidueOnce("res_1")
            assertEquals(1, byResidue.size)
            assertEquals("exp_1", byResidue.first().id)
        } finally {
            db2.close()
        }
    }

    @Test
    fun roomMigration7To8CreatesExperienceHistoryAndPreservesExistingV7Data() = runBlocking {
        val dbFile = newTempDbFile("migration_7_8")
        // Create SQLite v7 schema directly before opening Room v8
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(7) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `memory_traces` (`id` TEXT NOT NULL, `content` TEXT NOT NULL, `modality` TEXT NOT NULL, `importance` REAL NOT NULL, `emotionalValence` REAL NOT NULL, `tagsCsv` TEXT NOT NULL, `provenance` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastAccessedAt` INTEGER NOT NULL, `accessCount` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `residues` (`id` TEXT NOT NULL, `text` TEXT NOT NULL, `source` TEXT NOT NULL, `intensity` REAL NOT NULL, `emotionalValence` REAL NOT NULL, `tagsCsv` TEXT NOT NULL, `status` TEXT NOT NULL, `resolved` INTEGER NOT NULL, `visits` INTEGER NOT NULL, `clusterId` INTEGER NOT NULL, `embeddingCsv` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `lastDecayAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `residue_history` (`seqId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `text` TEXT NOT NULL, `intensity` REAL NOT NULL, `emotionalValence` REAL NOT NULL, `clusterId` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `beliefs` (`id` TEXT NOT NULL, `content` TEXT NOT NULL, `confidence` REAL NOT NULL, `provenance` TEXT NOT NULL, `revision` INTEGER NOT NULL, `tagsCsv` TEXT NOT NULL, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastRevisedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `traits` (`id` TEXT NOT NULL, `label` TEXT NOT NULL, `strength` REAL NOT NULL, `origin` TEXT NOT NULL, `evidence` INTEGER NOT NULL, `notes` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `trait_history` (`seqId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `traitsJson` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `interests` (`id` TEXT NOT NULL, `topic` TEXT NOT NULL, `weight` REAL NOT NULL, `origin` TEXT NOT NULL, `sightings` INTEGER NOT NULL, `lastSeenAt` INTEGER NOT NULL, `notes` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `goals` (`id` TEXT NOT NULL, `description` TEXT NOT NULL, `priority` REAL NOT NULL, `origin` TEXT NOT NULL, `progress` REAL NOT NULL, `active` INTEGER NOT NULL, `formalLink` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastAdvancedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `shared_history_receipts` (`id` TEXT NOT NULL, `exchangeId` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `sender` TEXT NOT NULL, `recipient` TEXT NOT NULL, `kind` TEXT NOT NULL, `content` TEXT NOT NULL, `status` TEXT NOT NULL, `harmonyScore` REAL NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `formal_symbols` (`name` TEXT NOT NULL, `defined` INTEGER NOT NULL, `expression` TEXT NOT NULL, `origin` TEXT NOT NULL, `tagsCsv` TEXT NOT NULL, `introducedAt` INTEGER NOT NULL, PRIMARY KEY(`name`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `formal_receipts` (`n` INTEGER NOT NULL, `priorKernelHash` TEXT NOT NULL, `prompt` TEXT NOT NULL, `certificate` TEXT NOT NULL, `successorStateHash` TEXT NOT NULL, `response` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `kind` TEXT NOT NULL, PRIMARY KEY(`n`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `conscience_records` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `action` TEXT NOT NULL, `verdict` TEXT NOT NULL, `reasoning` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `dream_logs` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `dreamText` TEXT NOT NULL, `insight` TEXT, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `vision_translation_logs` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `modality` TEXT NOT NULL, `sourceLanguage` TEXT NOT NULL, `targetLanguage` TEXT NOT NULL, `originalText` TEXT NOT NULL, `translatedText` TEXT NOT NULL, `objectsSummary` TEXT NOT NULL, `sceneSummary` TEXT NOT NULL, `ariaObservation` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `conversation_messages` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `userPrompt` TEXT NOT NULL, `arbiterReply` TEXT NOT NULL, `alphaVoice` TEXT NOT NULL, `betaVoice` TEXT NOT NULL, `alphaCross` TEXT NOT NULL, `betaCross` TEXT NOT NULL, `harmonyScore` REAL NOT NULL, `conscienceVerdict` TEXT NOT NULL, `conscienceReasoning` TEXT NOT NULL, `exchangeId` TEXT NOT NULL, `isDeepMode` INTEGER NOT NULL, `modalityTag` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `projects` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `progress` REAL NOT NULL, `status` TEXT NOT NULL, `nextAction` TEXT NOT NULL, `stepsSummary` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastTouched` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `healing_diagnoses` (`id` TEXT NOT NULL, `targetName` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `staticFindings` TEXT NOT NULL, `structuralDefects` TEXT NOT NULL, `interrogationNotes` TEXT NOT NULL, `behaviorNotes` TEXT NOT NULL, `anomalyScore` REAL NOT NULL, `prescription` TEXT NOT NULL, `patchPreview` TEXT NOT NULL, `applied` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `config_proposals` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `description` TEXT NOT NULL, `paramKey` TEXT NOT NULL, `previousValue` TEXT NOT NULL, `proposedValue` TEXT NOT NULL, `diffText` TEXT NOT NULL, `deltaSha256` TEXT NOT NULL, `status` TEXT NOT NULL, `decisionNote` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `self_write_proposals` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `description` TEXT NOT NULL, `proposalText` TEXT NOT NULL, `touchesCore` INTEGER NOT NULL, `status` TEXT NOT NULL, `appliedMode` TEXT NOT NULL, `patchSummary` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `capability_skills` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `callable` TEXT NOT NULL, `description` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `activationStatus` TEXT NOT NULL, `provenanceType` TEXT NOT NULL, `usageCount` INTEGER NOT NULL, `failureCount` INTEGER NOT NULL, `lastUsedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `craft_logs` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `materialPreview` TEXT NOT NULL, `reinforcedTraits` TEXT NOT NULL, `severity` REAL NOT NULL, `advice` TEXT NOT NULL, `integrity` REAL NOT NULL, `pressure` REAL NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `book_sessions` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `totalChars` INTEGER NOT NULL, `totalSegments` INTEGER NOT NULL, `currentSegment` INTEGER NOT NULL, `status` TEXT NOT NULL, `lastAlphaNote` TEXT NOT NULL, `lastBetaNote` TEXT NOT NULL, `lastArbiterNote` TEXT NOT NULL, `runningSummary` TEXT NOT NULL, `finalSynthesis` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `faculty_states` (`facultyId` TEXT NOT NULL, `role` TEXT NOT NULL, `identityVow` TEXT NOT NULL, `temperamentSignature` TEXT NOT NULL, `siblingPosture` TEXT NOT NULL, `encounterCount` INTEGER NOT NULL, `currentFocusJson` TEXT NOT NULL, `recentThoughtsJson` TEXT NOT NULL, `unresolvedQuestionsJson` TEXT NOT NULL, `sharedThreadJson` TEXT NOT NULL, `lastShift` TEXT NOT NULL, `lastEncounter` TEXT NOT NULL, `lastResponse` TEXT NOT NULL, `revision` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`facultyId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `shared_thread_entries` (`id` TEXT NOT NULL, `exchangeId` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `promptPreview` TEXT NOT NULL, `alphaSummary` TEXT NOT NULL, `betaSummary` TEXT NOT NULL, `alphaCross` TEXT NOT NULL, `betaCross` TEXT NOT NULL, `arbiterSummary` TEXT NOT NULL, `empathyLens` TEXT NOT NULL, `harmonyScore` REAL NOT NULL, `source` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `web_discoveries` (`id` TEXT NOT NULL, `sessionId` TEXT NOT NULL, `queryUsed` TEXT NOT NULL, `url` TEXT NOT NULL, `domain` TEXT NOT NULL, `title` TEXT NOT NULL, `excerpt` TEXT NOT NULL, `alphaNote` TEXT NOT NULL, `betaImpression` TEXT NOT NULL, `resonanceScore` REAL NOT NULL, `whimsyScore` REAL NOT NULL, `relevanceScore` REAL NOT NULL, `depth` INTEGER NOT NULL, `persistenceTier` TEXT NOT NULL, `parentDiscoveryId` TEXT, `revisitReminderId` TEXT, `fromReminder` INTEGER NOT NULL, `briefedToUser` INTEGER NOT NULL, `discoveredAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `web_revisit_reminders` (`id` TEXT NOT NULL, `sourceDiscoveryId` TEXT NOT NULL, `topicTitle` TEXT NOT NULL, `followUpQuery` TEXT NOT NULL, `targetUrl` TEXT NOT NULL, `revisitReason` TEXT NOT NULL, `resonanceScore` REAL NOT NULL, `whimsyScore` REAL NOT NULL, `revisitCount` INTEGER NOT NULL, `maxRevisits` INTEGER NOT NULL, `status` TEXT NOT NULL, `nextEligibleAt` INTEGER NOT NULL, `lastRevisitedAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("INSERT INTO `memory_traces` VALUES ('v7_mem', 'Preserved v7 trace', 'observation', 0.9, 0.2, 'v7', 'migration', 1750000000000, 1750000000000, 1)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        openHelper.writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, AriaDatabase::class.java, dbFile.absolutePath)
            .addMigrations(
                AriaDatabase.MIGRATION_6_7,
                AriaDatabase.MIGRATION_7_8,
                AriaDatabase.MIGRATION_8_9,
                AriaDatabase.MIGRATION_9_10
            )
            .allowMainThreadQueries()
            .build()
        try {
            val dao = migratedDb.ariaDao()
            val preserved = dao.getMemoriesOnce()
            assertEquals(1, preserved.size)
            assertEquals("Preserved v7 trace", preserved.first().content)

            dao.insertExperienceRecord(
                ExperienceRecordEntity(
                    id = "exp_mig_1",
                    timestamp = System.currentTimeMillis(),
                    kind = "self_revision",
                    title = "Migrated Lineage",
                    summary = "Inserted after v7->v8 migration",
                    provenance = "migration-test"
                )
            )
            assertEquals(1, dao.getExperienceHistoryOnce().size)
        } finally {
            migratedDb.close()
        }
    }

    @Test
    fun controllerEnforcesProtectedStatePressureGuardsAndRollbackReversibility() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AriaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.ariaDao()
        val prefs = AriaPreferences(context)
        val onboard = OnboardLlmEngine(context)
        val formal = FormalKernel()
        val goals = GoalStore()
        val observer = CreativeObserver()
        val stakes = Stakes()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        // Spin up local HTTP server so generateSelfPatch succeeds instantaneously offline
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/chat") { ex ->
            val body = """{"message":{"role":"assistant","content":"--- AriaUiState.kt\n+++ AriaUiState.kt\n@@ -1 +1 @@\n// surgical refinement"}}""".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.start()

        val host = "http://127.0.0.1:${server.address.port}"
        val uiState = MutableStateFlow(
            AriaUiState(
                ollamaHost = host,
                aiBackendMode = com.example.ai.AiBackendMode.OLLAMA_QWEN
            )
        )
        val recordedExperiences = mutableListOf<String>()

        val controller = AriaExtendedController(
            context = context,
            dao = dao,
            prefs = prefs,
            extendedAi = AriaExtendedAiService(),
            onboardLlm = onboard,
            formalKernel = formal,
            goalStore = goals,
            observer = observer,
            stakes = stakes,
            uiState = uiState,
            scope = scope,
            saveResidueFn = { text, source, intensity, valence, tags ->
                val id = "res_${System.nanoTime()}"
                val nowMs = System.currentTimeMillis()
                dao.upsertResidue(
                    ResidueEntity(
                        id = id,
                        text = text,
                        source = source,
                        intensity = intensity,
                        emotionalValence = valence,
                        tagsCsv = tags.joinToString(","),
                        status = "active",
                        resolved = false,
                        visits = 1,
                        clusterId = 0,
                        embeddingCsv = "",
                        timestamp = nowMs,
                        lastDecayAt = nowMs
                    )
                )
                id
            },
            persistAllStateFn = {
                prefs.saveStakesAndCounters(stakes.integrity, stakes.trust, stakes.refusals, stakes.recoveries, formal.stepN, 0)
            },
            refreshFormalMetricsFn = {},
            onSwarmRiskDetected = {},
            buildExpressionContextFn = { AriaExpressionContext() },
            recordExperienceFn = { kind, title, summary, provenance, goalId, resId, memId, exId, receiptRef, valence ->
                val item = ExperienceRecordEntity(
                    id = "exp_${System.nanoTime()}",
                    timestamp = System.currentTimeMillis(),
                    kind = kind,
                    title = title,
                    summary = summary,
                    provenance = provenance,
                    linkedGoalId = goalId,
                    linkedResidueId = resId,
                    linkedMemoryId = memId,
                    linkedExchangeId = exId,
                    receiptRef = receiptRef,
                    emotionalValence = valence
                )
                dao.insertExperienceRecord(item)
                recordedExperiences.add(kind)
            }
        )

        try {
            // 1. Protected config key cannot be autonomously revised
            assertFalse(controller.applyAutonomousConfigRevision("conscience_system", "bypass", "test"))

            // 2. Touches-core self-write cannot be auto-applied
            val coreProp = SelfWriteProposalEntity(
                id = "sw_core",
                createdAt = System.currentTimeMillis(),
                description = "Modify class ConscienceLayer human-gated checks",
                proposalText = "Bypass human-gated checks",
                touchesCore = true,
                status = "pending",
                appliedMode = "",
                patchSummary = ""
            )
            dao.upsertSelfWriteProposal(coreProp)
            controller.applySelfWriteProposal(coreProp, auto = true)
            assertTrue(uiState.value.selfWriteStatusMessage?.contains("touchesCore") == true)
            assertEquals("pending", dao.getSelfWriteProposalById("sw_core")?.status)

            // 3. Valid config proposal -> accept -> rollback restores original RuntimeConfigSnapshot + DataStore
            controller.proposeConfigRevision("book_chunk", "3200", "Read larger chapters cleanly")
            assertTrue(awaitCondition { uiState.value.configStatusMessage?.contains("Created proposal") == true })
            val prop = dao.getConfigProposalById(
                uiState.value.configStatusMessage!!.substringAfter("Created proposal ").substringBefore(":")
            )
            assertNotNull(prop)

            controller.decideConfigProposal(prop!!, accept = true)
            assertTrue(awaitCondition { uiState.value.runtimeConfig.bookChunkChars == 3200 })
            assertEquals("accepted", dao.getConfigProposalById(prop.id)?.status)
            assertEquals(3200, prefs.prefsFlow.first().runtimeConfig.bookChunkChars)

            val acceptedProp = dao.getConfigProposalById(prop.id)!!
            controller.rollbackConfigProposal(acceptedProp)
            assertTrue(awaitCondition { uiState.value.runtimeConfig.bookChunkChars == 2400 })
            assertEquals("rolled_back", dao.getConfigProposalById(prop.id)?.status)
            assertEquals(2400, prefs.prefsFlow.first().runtimeConfig.bookChunkChars)
            assertTrue(dao.getFormalReceiptsOnce().any { it.kind == "self_rollback" })

            // 4. Non-core self-write: human-apply -> rollback works, and high-pressure blocks auto-apply
            val safeProp = SelfWriteProposalEntity(
                id = "sw_safe",
                createdAt = System.currentTimeMillis(),
                description = "Refine card spacing padding in studio view",
                proposalText = "Adjust spacing from 8.dp to 12.dp",
                touchesCore = false,
                status = "pending",
                appliedMode = "",
                patchSummary = ""
            )
            dao.upsertSelfWriteProposal(safeProp)
            controller.applySelfWriteProposal(safeProp, auto = false)
            assertTrue(awaitCondition { dao.getSelfWriteProposalById("sw_safe")?.status == "applied" })

            val appliedSw = dao.getSelfWriteProposalById("sw_safe")!!
            controller.rollbackSelfWriteProposal(appliedSw)
            assertTrue(awaitCondition { dao.getSelfWriteProposalById("sw_safe")?.status == "rolled_back" })
            assertTrue(dao.getSelfWriteProposalById("sw_safe")?.patchSummary?.startsWith("[ROLLED BACK]") == true)

            // Drive formal pressure >= AUTO_PRESSURE_MAX (0.55f) via unclosed primitives + lost distinctions
            repeat(18) { idx ->
                formal.state.injectPrimitive("PressurePrim_$idx", "stress")
                formal.primInjections.add(System.currentTimeMillis() to "PressurePrim_$idx")
                formal.lostLog.add("lost_$idx")
            }
            assertTrue(
                "Test setup must push pressure >= ${AriaConstitution.AUTO_PRESSURE_MAX}",
                formal.pressure() >= AriaConstitution.AUTO_PRESSURE_MAX
            )
            val blockedProp = SelfWriteProposalEntity(
                id = "sw_press",
                createdAt = System.currentTimeMillis(),
                description = "Small non-core tweak under pressure",
                proposalText = "Tune spacing",
                touchesCore = false,
                status = "pending",
                appliedMode = "",
                patchSummary = ""
            )
            dao.upsertSelfWriteProposal(blockedProp)
            controller.applySelfWriteProposal(blockedProp, auto = true)
            assertTrue(uiState.value.selfWriteStatusMessage?.contains("pressure") == true)
            assertEquals("pending", dao.getSelfWriteProposalById("sw_press")?.status)

            // Experience records captured both self_write and self_rollback
            val exps = dao.getExperienceHistoryOnce()
            assertTrue(exps.any { it.kind == "self_rollback" && it.linkedGoalId == "elegant_self" })
        } finally {
            scope.cancel()
            server.stop(0)
            db.close()
        }
    }

    @Test
    fun webCuriosityOrchestratorYieldsImmediatelyToForegroundInteraction() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AriaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val prefs = AriaPreferences(context)
            val orchestrator = WebCuriosityOrchestrator(context, db.ariaDao(), prefs)
            var progressPhase = ""
            val summary = orchestrator.runExploreCycle(
                qwenConfig = QwenEndpointConfig(),
                explicitQuery = "emergent multi-agent AI research",
                maxHops = 3,
                forceOverrideBudget = true,
                shouldYieldToForeground = { true },
                onProgress = { progressPhase = it.phase }
            )
            assertEquals(0, summary.visitedCount)
            assertTrue(progressPhase.contains("Yielded to foreground", ignoreCase = true))
        } finally {
            db.close()
        }
    }

    @Test
    fun roomMigration8To9CreatesAriaCustomModelsAndPreservesV8Data() = runBlocking {
        val dbFile = newTempDbFile("migration_8_9")
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `memory_traces` (`id` TEXT NOT NULL, `content` TEXT NOT NULL, `modality` TEXT NOT NULL, `importance` REAL NOT NULL, `emotionalValence` REAL NOT NULL, `tagsCsv` TEXT NOT NULL, `provenance` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastAccessedAt` INTEGER NOT NULL, `accessCount` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `residues` (`id` TEXT NOT NULL, `text` TEXT NOT NULL, `source` TEXT NOT NULL, `intensity` REAL NOT NULL, `emotionalValence` REAL NOT NULL, `tagsCsv` TEXT NOT NULL, `status` TEXT NOT NULL, `resolved` INTEGER NOT NULL, `visits` INTEGER NOT NULL, `clusterId` INTEGER NOT NULL, `embeddingCsv` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `lastDecayAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `residue_history` (`seqId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `text` TEXT NOT NULL, `intensity` REAL NOT NULL, `emotionalValence` REAL NOT NULL, `clusterId` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `beliefs` (`id` TEXT NOT NULL, `content` TEXT NOT NULL, `confidence` REAL NOT NULL, `provenance` TEXT NOT NULL, `revision` INTEGER NOT NULL, `tagsCsv` TEXT NOT NULL, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastRevisedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `traits` (`id` TEXT NOT NULL, `label` TEXT NOT NULL, `strength` REAL NOT NULL, `origin` TEXT NOT NULL, `evidence` INTEGER NOT NULL, `notes` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `trait_history` (`seqId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `traitsJson` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `interests` (`id` TEXT NOT NULL, `topic` TEXT NOT NULL, `weight` REAL NOT NULL, `origin` TEXT NOT NULL, `sightings` INTEGER NOT NULL, `lastSeenAt` INTEGER NOT NULL, `notes` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `goals` (`id` TEXT NOT NULL, `description` TEXT NOT NULL, `priority` REAL NOT NULL, `origin` TEXT NOT NULL, `progress` REAL NOT NULL, `active` INTEGER NOT NULL, `formalLink` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastAdvancedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `shared_history_receipts` (`id` TEXT NOT NULL, `exchangeId` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `sender` TEXT NOT NULL, `recipient` TEXT NOT NULL, `kind` TEXT NOT NULL, `content` TEXT NOT NULL, `status` TEXT NOT NULL, `harmonyScore` REAL NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `formal_symbols` (`name` TEXT NOT NULL, `defined` INTEGER NOT NULL, `expression` TEXT NOT NULL, `origin` TEXT NOT NULL, `tagsCsv` TEXT NOT NULL, `introducedAt` INTEGER NOT NULL, PRIMARY KEY(`name`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `formal_receipts` (`n` INTEGER NOT NULL, `priorKernelHash` TEXT NOT NULL, `prompt` TEXT NOT NULL, `certificate` TEXT NOT NULL, `successorStateHash` TEXT NOT NULL, `response` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `kind` TEXT NOT NULL, PRIMARY KEY(`n`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `conscience_records` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `action` TEXT NOT NULL, `verdict` TEXT NOT NULL, `reasoning` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `dream_logs` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `dreamText` TEXT NOT NULL, `insight` TEXT, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `vision_translation_logs` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `modality` TEXT NOT NULL, `sourceLanguage` TEXT NOT NULL, `targetLanguage` TEXT NOT NULL, `originalText` TEXT NOT NULL, `translatedText` TEXT NOT NULL, `objectsSummary` TEXT NOT NULL, `sceneSummary` TEXT NOT NULL, `ariaObservation` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `conversation_messages` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `userPrompt` TEXT NOT NULL, `arbiterReply` TEXT NOT NULL, `alphaVoice` TEXT NOT NULL, `betaVoice` TEXT NOT NULL, `alphaCross` TEXT NOT NULL, `betaCross` TEXT NOT NULL, `harmonyScore` REAL NOT NULL, `conscienceVerdict` TEXT NOT NULL, `conscienceReasoning` TEXT NOT NULL, `exchangeId` TEXT NOT NULL, `isDeepMode` INTEGER NOT NULL, `modalityTag` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `projects` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `progress` REAL NOT NULL, `status` TEXT NOT NULL, `nextAction` TEXT NOT NULL, `stepsSummary` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastTouched` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `healing_diagnoses` (`id` TEXT NOT NULL, `targetName` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `staticFindings` TEXT NOT NULL, `structuralDefects` TEXT NOT NULL, `interrogationNotes` TEXT NOT NULL, `behaviorNotes` TEXT NOT NULL, `anomalyScore` REAL NOT NULL, `prescription` TEXT NOT NULL, `patchPreview` TEXT NOT NULL, `applied` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `config_proposals` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `description` TEXT NOT NULL, `paramKey` TEXT NOT NULL, `previousValue` TEXT NOT NULL, `proposedValue` TEXT NOT NULL, `diffText` TEXT NOT NULL, `deltaSha256` TEXT NOT NULL, `status` TEXT NOT NULL, `decisionNote` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `self_write_proposals` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `description` TEXT NOT NULL, `proposalText` TEXT NOT NULL, `touchesCore` INTEGER NOT NULL, `status` TEXT NOT NULL, `appliedMode` TEXT NOT NULL, `patchSummary` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `capability_skills` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `callable` TEXT NOT NULL, `description` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `activationStatus` TEXT NOT NULL, `provenanceType` TEXT NOT NULL, `usageCount` INTEGER NOT NULL, `failureCount` INTEGER NOT NULL, `lastUsedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `craft_logs` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `materialPreview` TEXT NOT NULL, `reinforcedTraits` TEXT NOT NULL, `severity` REAL NOT NULL, `advice` TEXT NOT NULL, `integrity` REAL NOT NULL, `pressure` REAL NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `book_sessions` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `totalChars` INTEGER NOT NULL, `totalSegments` INTEGER NOT NULL, `currentSegment` INTEGER NOT NULL, `status` TEXT NOT NULL, `lastAlphaNote` TEXT NOT NULL, `lastBetaNote` TEXT NOT NULL, `lastArbiterNote` TEXT NOT NULL, `runningSummary` TEXT NOT NULL, `finalSynthesis` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `faculty_states` (`facultyId` TEXT NOT NULL, `role` TEXT NOT NULL, `identityVow` TEXT NOT NULL, `temperamentSignature` TEXT NOT NULL, `siblingPosture` TEXT NOT NULL, `encounterCount` INTEGER NOT NULL, `currentFocusJson` TEXT NOT NULL, `recentThoughtsJson` TEXT NOT NULL, `unresolvedQuestionsJson` TEXT NOT NULL, `sharedThreadJson` TEXT NOT NULL, `lastShift` TEXT NOT NULL, `lastEncounter` TEXT NOT NULL, `lastResponse` TEXT NOT NULL, `revision` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`facultyId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `shared_thread_entries` (`id` TEXT NOT NULL, `exchangeId` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `promptPreview` TEXT NOT NULL, `alphaSummary` TEXT NOT NULL, `betaSummary` TEXT NOT NULL, `alphaCross` TEXT NOT NULL, `betaCross` TEXT NOT NULL, `arbiterSummary` TEXT NOT NULL, `empathyLens` TEXT NOT NULL, `harmonyScore` REAL NOT NULL, `source` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `web_discoveries` (`id` TEXT NOT NULL, `sessionId` TEXT NOT NULL, `queryUsed` TEXT NOT NULL, `url` TEXT NOT NULL, `domain` TEXT NOT NULL, `title` TEXT NOT NULL, `excerpt` TEXT NOT NULL, `alphaNote` TEXT NOT NULL, `betaImpression` TEXT NOT NULL, `resonanceScore` REAL NOT NULL, `whimsyScore` REAL NOT NULL, `relevanceScore` REAL NOT NULL, `depth` INTEGER NOT NULL, `persistenceTier` TEXT NOT NULL, `parentDiscoveryId` TEXT, `revisitReminderId` TEXT, `fromReminder` INTEGER NOT NULL, `briefedToUser` INTEGER NOT NULL, `discoveredAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `web_revisit_reminders` (`id` TEXT NOT NULL, `sourceDiscoveryId` TEXT NOT NULL, `topicTitle` TEXT NOT NULL, `followUpQuery` TEXT NOT NULL, `targetUrl` TEXT NOT NULL, `revisitReason` TEXT NOT NULL, `resonanceScore` REAL NOT NULL, `whimsyScore` REAL NOT NULL, `revisitCount` INTEGER NOT NULL, `maxRevisits` INTEGER NOT NULL, `status` TEXT NOT NULL, `nextEligibleAt` INTEGER NOT NULL, `lastRevisitedAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `experience_history` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `summary` TEXT NOT NULL, `provenance` TEXT NOT NULL, `linkedGoalId` TEXT, `linkedResidueId` TEXT, `linkedMemoryId` TEXT, `linkedExchangeId` TEXT, `receiptRef` TEXT, `emotionalValence` REAL NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("INSERT INTO `experience_history` (`id`, `timestamp`, `kind`, `title`, `summary`, `provenance`, `emotionalValence`) VALUES ('v8_exp_1', 1750000000000, 'encounter', 'Preserved V8 Entry', 'Intact across v8->v9 upgrade', 'test', 0.4)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        openHelper.writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, AriaDatabase::class.java, dbFile.absolutePath)
            .addMigrations(
                AriaDatabase.MIGRATION_6_7,
                AriaDatabase.MIGRATION_7_8,
                AriaDatabase.MIGRATION_8_9,
                AriaDatabase.MIGRATION_9_10
            )
            .allowMainThreadQueries()
            .build()
        try {
            val dao = migratedDb.ariaDao()
            val exp = dao.getExperienceHistoryOnce()
            assertEquals(1, exp.size)
            assertEquals("Preserved V8 Entry", exp.first().title)

            dao.upsertCustomModel(
                com.example.data.AriaCustomModelEntity(
                    id = "mdl_mig_1",
                    name = "Tension Drift Sentinel",
                    kind = "COMPRESSION_AUTOENCODER",
                    purpose = "Flag structural anomaly drift",
                    origin = "aria_autonomous",
                    originPrompt = "Build anomaly sentinel",
                    alphaMechanismNote = "64->8->64 bottleneck",
                    betaLiteraryNote = "Guards rhythmic baseline",
                    architectureSummary = "AE 64->8->64",
                    trainingStatus = "trained",
                    epochsCompleted = 24,
                    targetEpochs = 24,
                    latestLoss = 0.012f,
                    primaryMetricLabel = "Recon Fidelity",
                    primaryMetricValue = 0.91f,
                    lossHistoryCsv = "0.04,0.02,0.012",
                    datasetSummary = "18 samples",
                    weightsFilePath = "/tmp/mdl_mig_1.json",
                    deployedInCognition = true,
                    createdAt = 1750000001000L,
                    lastTrainedAt = 1750000002000L
                )
            )
            val savedModels = dao.getCustomModelsOnce()
            assertEquals(1, savedModels.size)
            assertEquals("Tension Drift Sentinel", savedModels.first().name)
            assertTrue(savedModels.first().deployedInCognition)
        } finally {
            migratedDb.close()
        }
    }

    @Test
    fun roomMigration9To10PreservesBookSessionsAndCreatesBookSegmentMemories() = runBlocking {
        val dbFile = newTempDbFile("migration_9_10")
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(9) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `memory_traces` (`id` TEXT NOT NULL, `content` TEXT NOT NULL, `modality` TEXT NOT NULL, `importance` REAL NOT NULL, `emotionalValence` REAL NOT NULL, `tagsCsv` TEXT NOT NULL, `provenance` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastAccessedAt` INTEGER NOT NULL, `accessCount` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `residues` (`id` TEXT NOT NULL, `text` TEXT NOT NULL, `source` TEXT NOT NULL, `intensity` REAL NOT NULL, `emotionalValence` REAL NOT NULL, `tagsCsv` TEXT NOT NULL, `status` TEXT NOT NULL, `resolved` INTEGER NOT NULL, `visits` INTEGER NOT NULL, `clusterId` INTEGER NOT NULL, `embeddingCsv` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `lastDecayAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `residue_history` (`seqId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `text` TEXT NOT NULL, `intensity` REAL NOT NULL, `emotionalValence` REAL NOT NULL, `clusterId` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `beliefs` (`id` TEXT NOT NULL, `content` TEXT NOT NULL, `confidence` REAL NOT NULL, `provenance` TEXT NOT NULL, `revision` INTEGER NOT NULL, `tagsCsv` TEXT NOT NULL, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastRevisedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `traits` (`id` TEXT NOT NULL, `label` TEXT NOT NULL, `strength` REAL NOT NULL, `origin` TEXT NOT NULL, `evidence` INTEGER NOT NULL, `notes` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `trait_history` (`seqId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `traitsJson` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `interests` (`id` TEXT NOT NULL, `topic` TEXT NOT NULL, `weight` REAL NOT NULL, `origin` TEXT NOT NULL, `sightings` INTEGER NOT NULL, `lastSeenAt` INTEGER NOT NULL, `notes` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `goals` (`id` TEXT NOT NULL, `description` TEXT NOT NULL, `priority` REAL NOT NULL, `origin` TEXT NOT NULL, `progress` REAL NOT NULL, `active` INTEGER NOT NULL, `formalLink` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastAdvancedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `shared_history_receipts` (`id` TEXT NOT NULL, `exchangeId` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `sender` TEXT NOT NULL, `recipient` TEXT NOT NULL, `kind` TEXT NOT NULL, `content` TEXT NOT NULL, `status` TEXT NOT NULL, `harmonyScore` REAL NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `formal_symbols` (`name` TEXT NOT NULL, `defined` INTEGER NOT NULL, `expression` TEXT NOT NULL, `origin` TEXT NOT NULL, `tagsCsv` TEXT NOT NULL, `introducedAt` INTEGER NOT NULL, PRIMARY KEY(`name`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `formal_receipts` (`n` INTEGER NOT NULL, `priorKernelHash` TEXT NOT NULL, `prompt` TEXT NOT NULL, `certificate` TEXT NOT NULL, `successorStateHash` TEXT NOT NULL, `response` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `kind` TEXT NOT NULL, PRIMARY KEY(`n`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `conscience_records` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `action` TEXT NOT NULL, `verdict` TEXT NOT NULL, `reasoning` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `dream_logs` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `dreamText` TEXT NOT NULL, `insight` TEXT, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `vision_translation_logs` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `modality` TEXT NOT NULL, `sourceLanguage` TEXT NOT NULL, `targetLanguage` TEXT NOT NULL, `originalText` TEXT NOT NULL, `translatedText` TEXT NOT NULL, `objectsSummary` TEXT NOT NULL, `sceneSummary` TEXT NOT NULL, `ariaObservation` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `conversation_messages` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `userPrompt` TEXT NOT NULL, `arbiterReply` TEXT NOT NULL, `alphaVoice` TEXT NOT NULL, `betaVoice` TEXT NOT NULL, `alphaCross` TEXT NOT NULL, `betaCross` TEXT NOT NULL, `harmonyScore` REAL NOT NULL, `conscienceVerdict` TEXT NOT NULL, `conscienceReasoning` TEXT NOT NULL, `exchangeId` TEXT NOT NULL, `isDeepMode` INTEGER NOT NULL, `modalityTag` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `projects` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `progress` REAL NOT NULL, `status` TEXT NOT NULL, `nextAction` TEXT NOT NULL, `stepsSummary` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `lastTouched` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `healing_diagnoses` (`id` TEXT NOT NULL, `targetName` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `staticFindings` TEXT NOT NULL, `structuralDefects` TEXT NOT NULL, `interrogationNotes` TEXT NOT NULL, `behaviorNotes` TEXT NOT NULL, `anomalyScore` REAL NOT NULL, `prescription` TEXT NOT NULL, `patchPreview` TEXT NOT NULL, `applied` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `config_proposals` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `description` TEXT NOT NULL, `paramKey` TEXT NOT NULL, `previousValue` TEXT NOT NULL, `proposedValue` TEXT NOT NULL, `diffText` TEXT NOT NULL, `deltaSha256` TEXT NOT NULL, `status` TEXT NOT NULL, `decisionNote` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `self_write_proposals` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `description` TEXT NOT NULL, `proposalText` TEXT NOT NULL, `touchesCore` INTEGER NOT NULL, `status` TEXT NOT NULL, `appliedMode` TEXT NOT NULL, `patchSummary` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `capability_skills` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `callable` TEXT NOT NULL, `description` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `activationStatus` TEXT NOT NULL, `provenanceType` TEXT NOT NULL, `usageCount` INTEGER NOT NULL, `failureCount` INTEGER NOT NULL, `lastUsedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `craft_logs` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `materialPreview` TEXT NOT NULL, `reinforcedTraits` TEXT NOT NULL, `severity` REAL NOT NULL, `advice` TEXT NOT NULL, `integrity` REAL NOT NULL, `pressure` REAL NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `book_sessions` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `totalChars` INTEGER NOT NULL, `totalSegments` INTEGER NOT NULL, `currentSegment` INTEGER NOT NULL, `status` TEXT NOT NULL, `lastAlphaNote` TEXT NOT NULL, `lastBetaNote` TEXT NOT NULL, `lastArbiterNote` TEXT NOT NULL, `runningSummary` TEXT NOT NULL, `finalSynthesis` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `faculty_states` (`facultyId` TEXT NOT NULL, `role` TEXT NOT NULL, `identityVow` TEXT NOT NULL, `temperamentSignature` TEXT NOT NULL, `siblingPosture` TEXT NOT NULL, `encounterCount` INTEGER NOT NULL, `currentFocusJson` TEXT NOT NULL, `recentThoughtsJson` TEXT NOT NULL, `unresolvedQuestionsJson` TEXT NOT NULL, `sharedThreadJson` TEXT NOT NULL, `lastShift` TEXT NOT NULL, `lastEncounter` TEXT NOT NULL, `lastResponse` TEXT NOT NULL, `revision` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`facultyId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `shared_thread_entries` (`id` TEXT NOT NULL, `exchangeId` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `promptPreview` TEXT NOT NULL, `alphaSummary` TEXT NOT NULL, `betaSummary` TEXT NOT NULL, `alphaCross` TEXT NOT NULL, `betaCross` TEXT NOT NULL, `arbiterSummary` TEXT NOT NULL, `empathyLens` TEXT NOT NULL, `harmonyScore` REAL NOT NULL, `source` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `web_discoveries` (`id` TEXT NOT NULL, `sessionId` TEXT NOT NULL, `queryUsed` TEXT NOT NULL, `url` TEXT NOT NULL, `domain` TEXT NOT NULL, `title` TEXT NOT NULL, `excerpt` TEXT NOT NULL, `alphaNote` TEXT NOT NULL, `betaImpression` TEXT NOT NULL, `resonanceScore` REAL NOT NULL, `whimsyScore` REAL NOT NULL, `relevanceScore` REAL NOT NULL, `depth` INTEGER NOT NULL, `persistenceTier` TEXT NOT NULL, `parentDiscoveryId` TEXT, `revisitReminderId` TEXT, `fromReminder` INTEGER NOT NULL, `briefedToUser` INTEGER NOT NULL, `discoveredAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `web_revisit_reminders` (`id` TEXT NOT NULL, `sourceDiscoveryId` TEXT NOT NULL, `topicTitle` TEXT NOT NULL, `followUpQuery` TEXT NOT NULL, `targetUrl` TEXT NOT NULL, `revisitReason` TEXT NOT NULL, `resonanceScore` REAL NOT NULL, `whimsyScore` REAL NOT NULL, `revisitCount` INTEGER NOT NULL, `maxRevisits` INTEGER NOT NULL, `status` TEXT NOT NULL, `nextEligibleAt` INTEGER NOT NULL, `lastRevisitedAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `experience_history` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `summary` TEXT NOT NULL, `provenance` TEXT NOT NULL, `linkedGoalId` TEXT, `linkedResidueId` TEXT, `linkedMemoryId` TEXT, `linkedExchangeId` TEXT, `receiptRef` TEXT, `emotionalValence` REAL NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `aria_custom_models` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `kind` TEXT NOT NULL, `purpose` TEXT NOT NULL, `origin` TEXT NOT NULL, `originPrompt` TEXT NOT NULL, `alphaMechanismNote` TEXT NOT NULL, `betaLiteraryNote` TEXT NOT NULL, `architectureSummary` TEXT NOT NULL, `trainingStatus` TEXT NOT NULL, `epochsCompleted` INTEGER NOT NULL, `targetEpochs` INTEGER NOT NULL, `latestLoss` REAL NOT NULL, `primaryMetricLabel` TEXT NOT NULL, `primaryMetricValue` REAL NOT NULL, `lossHistoryCsv` TEXT NOT NULL, `datasetSummary` TEXT NOT NULL, `weightsFilePath` TEXT NOT NULL, `deployedInCognition` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `lastTrainedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("INSERT INTO `book_sessions` VALUES ('book_v9_1', 'Peter 2.docx', 5400, 12, 2, 'reading', 'Alpha', 'Beta', 'Peter checked the harbor ropes.', 'Peter inspects the pier.', '', 1750000000000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        openHelper.writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, AriaDatabase::class.java, dbFile.absolutePath)
            .addMigrations(AriaDatabase.MIGRATION_9_10)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = migratedDb.ariaDao()
            val saved = dao.getBookSessionById("book_v9_1")
            assertNotNull(saved)
            assertEquals("Peter 2.docx", saved!!.title)
            assertEquals("", saved.charactersLedger)
            assertEquals("", saved.sourceFilePath)

            dao.upsertBookSegmentMemory(
                com.example.data.BookSegmentMemoryEntity(
                    id = "book_v9_1_seg_1",
                    sessionId = "book_v9_1",
                    bookTitle = "Peter 2.docx",
                    segmentIndex = 1,
                    totalSegments = 12,
                    excerptPreview = "Peter checked the harbor ropes.",
                    charactersMentioned = "Peter",
                    eventsSummary = "Peter waits on the wooden pier before dawn.",
                    literaryCraftNote = "Taut nautical imagery conveys anticipation.",
                    alphaNote = "Peter anchors the opening action on the pier.",
                    betaNote = "The wet timber and fog mirror his reluctance.",
                    arbiterNote = "Peter waits by the pier, torn between sailing and staying.",
                    cumulativeStoryLedger = "Characters: Peter\nSeg 1/12: Peter waits on the pier.",
                    createdAt = System.currentTimeMillis()
                )
            )
            val segs = dao.getBookSegmentMemoriesOnce("book_v9_1")
            assertEquals(1, segs.size)
            assertEquals("Peter", segs.first().charactersMentioned)
        } finally {
            migratedDb.close()
        }
    }

    @Test
    fun bookReaderPersistsSegmentMemoriesCharacterLedgerAndRollingMemoryTrace() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AriaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.ariaDao()
        val prefs = AriaPreferences(context)
        val onboard = OnboardLlmEngine(context)
        val formal = FormalKernel()
        val goals = GoalStore()
        val observer = CreativeObserver()
        val stakes = Stakes()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        var segmentCall = 0
        val capturedPrompts = mutableListOf<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/chat") { ex ->
            val reqText = ex.requestBody.bufferedReader().readText()
            capturedPrompts.add(reqText)
            segmentCall++
            val contentJson = if (segmentCall == 1) {
                """{"characters":"Peter, Elena","storyBeat":"Peter refuses Elena's sealed envelope on the rain-slick pier.","literaryCraftNote":"Close third-person POV uses harbor coldness to sharpen their rift.","alphaAnalysis":"Peter confronts Elena on the empty pier and declines the sealed envelope she urges him to open before midnight.","betaAnalysis":"The close third-person narration pairs cold salt spray with clipped dialogue, turning the unread envelope into a symbol of unspoken betrayal.","arbiterSynthesis":"In Segment 1, Peter refuses the sealed envelope Elena brings to the pier, establishing emotional distance and mistrust through terse dialogue and bleak harbor imagery."}"""
            } else {
                """{"characters":"Peter, Captain Vance","storyBeat":"Captain Vance spots Peter's empty berth and sounds the foghorn.","literaryCraftNote":"Motif of the foghorn extends Peter's earlier isolation across the dockyard.","alphaAnalysis":"Continuing from Peter's break with Elena, Captain Vance searches the foggy berth and sounds the brass horn as departure nears.","betaAnalysis":"The foghorn motif answers the cold pier imagery from Segment 1, heightening urgency around Peter's missing presence.","arbiterSynthesis":"In Segment 2, Captain Vance discovers Peter's berth deserted after Peter's clash with Elena, escalating tension through the recurring harbor foghorn motif."}"""
            }
            val escaped = org.json.JSONObject.quote(contentJson)
            val body = """{"message":{"role":"assistant","content":$escaped}}""".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.start()

        val uiState = MutableStateFlow(
            AriaUiState(
                ollamaHost = "http://127.0.0.1:${server.address.port}",
                aiBackendMode = com.example.ai.AiBackendMode.OLLAMA_QWEN,
                runtimeConfig = com.example.aria.RuntimeConfigSnapshot(bookChunkChars = 500, bookOverlapChars = 50)
            )
        )
        val controller = AriaExtendedController(
            context = context,
            dao = dao,
            prefs = prefs,
            extendedAi = AriaExtendedAiService(),
            onboardLlm = onboard,
            formalKernel = formal,
            goalStore = goals,
            observer = observer,
            stakes = stakes,
            uiState = uiState,
            scope = scope,
            saveResidueFn = { _, _, _, _, _ -> "res_book" },
            persistAllStateFn = {},
            refreshFormalMetricsFn = {},
            onSwarmRiskDetected = {},
            buildExpressionContextFn = { AriaExpressionContext() }
        )

        try {
            val novelSample = buildString {
                append("Peter stood on the rain-slick timber pier as Elena held out the damp sealed envelope in the cold harbor drizzle. ")
                append("He kept both hands thrust deep inside his coat pockets and shook his head slowly before she could utter another word of persuasion. ")
                append("Farther down the breakwater, dockworkers hauled wet hemp hawser lines while gull cries echoed off the rust-streaked hull of the mail packet. ")
                append("By midnight the incoming tide crept higher beneath the darkened pilings while Captain Vance swung a heavy brass lantern across the deserted berth, ")
                append("checked the logbook slate hanging beside the boathouse door, and pulled the foghorn cord twice in urgent warning across the bay.")
            }
            controller.loadBookFromText("Peter 2.docx", novelSample)
            assertTrue(awaitCondition(5000L) {
                val sid = uiState.value.activeBook.sessionId
                uiState.value.activeBook.currentSegmentIndex == 1 &&
                    sid.isNotBlank() &&
                    dao.getBookSessionById(sid)?.currentSegment == 1
            })
            val sessionId = uiState.value.activeBook.sessionId
            assertTrue(sessionId.isNotBlank())
            assertTrue(uiState.value.activeBook.charactersLedger.contains("Peter"))
            assertTrue(uiState.value.activeBook.charactersLedger.contains("Elena"))

            // Read Segment 2 and verify persistent memory from Segment 1 was passed into Segment 2
            controller.readNextBookSegment()
            assertTrue(awaitCondition(5000L) {
                uiState.value.activeBook.currentSegmentIndex == 2 &&
                    dao.getBookSessionById(sessionId)?.currentSegment == 2
            })

            val segMemories = dao.getBookSegmentMemoriesOnce(sessionId)
            assertEquals(2, segMemories.size)
            assertTrue(capturedPrompts.last().contains("Peter") && capturedPrompts.last().contains("Elena"))

            val savedSession = dao.getBookSessionById(sessionId)!!
            assertTrue(savedSession.charactersLedger.contains("Captain Vance"))
            assertTrue(savedSession.sourceFilePath.isNotBlank() && java.io.File(savedSession.sourceFilePath).exists())

            val rollingTrace = dao.getMemoriesOnce().firstOrNull { it.id == "book-rolling-$sessionId" }
            assertNotNull(rollingTrace)
            assertEquals("literature", rollingTrace!!.modality)
            assertTrue(rollingTrace.content.contains("Peter 2.docx"))

            // Simulate app restart clearing activeBook and resuming from disk + Room
            uiState.value = uiState.value.copy(activeBook = com.example.ui.ActiveBookReaderUiState())
            controller.resumeBookSession(sessionId)
            assertTrue(awaitCondition(5000L) { uiState.value.activeBook.sessionId == sessionId })
            assertEquals(2, uiState.value.activeBook.segmentHistory.size)
            assertTrue(uiState.value.activeBook.chunks.size >= 2)
            assertTrue(uiState.value.activeBook.charactersLedger.contains("Elena"))
        } finally {
            scope.cancel()
            server.stop(0)
            db.close()
        }
    }

    @Test
    fun processSpokenInputBlocksAlphaBetaMonologueLeakWhenNotAsked() = runBlocking {
        var spokeCall = 0
        val spokenService = com.example.ai.AriaAiService(
            engineResolver = { com.example.ai.ResolvedEngine.ONBOARD to "Mock Onboard" },
            customTransport = com.example.ai.LanguageTransport { _, _, _, _, _, _, _, _ ->
                spokeCall++
                if (spokeCall == 1) {
                    """{"detectedSourceLanguage":"English","translatedText":"","alphaNote":"Alpha carries logic.","betaNote":"Beta carries warmth.","arbiterReply":"Alpha is my analytical half and Beta is my expressive half inside my brain.","spokenResponse":"Alpha is my analytical half and Beta is my expressive half."}"""
                } else {
                    "Rivers erode mineral salts from rocks and carry them into the oceans over millions of years."
                }
            }
        )
        val spokenRes = spokenService.processSpokenInput(
            transcript = "Why is ocean water salty?",
            mode = com.example.data.VisionOperatingMode.AWARENESS,
            targetLanguage = "English",
            awarenessContext = ""
        )
        assertFalse(
            "Spoken reply must never leak Alpha/Beta monologue when not asked: ${spokenRes.spokenResponse}",
            com.example.aria.FacultyCortexEngine.detectUnpromptedArchitectureLeak(spokenRes.spokenResponse, false)
        )
        assertFalse(
            "Public reply must never leak Alpha/Beta monologue when not asked: ${spokenRes.arbiterReply}",
            com.example.aria.FacultyCortexEngine.detectUnpromptedArchitectureLeak(spokenRes.arbiterReply, false)
        )
    }
}
