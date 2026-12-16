package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "memory_traces")
data class MemoryTraceEntity(
    @PrimaryKey val id: String,
    val content: String,
    val modality: String,
    val importance: Float,
    val emotionalValence: Float,
    val tagsCsv: String,
    val provenance: String,
    val createdAt: Long,
    val lastAccessedAt: Long,
    val accessCount: Int = 0
)

@Entity(tableName = "residues")
data class ResidueEntity(
    @PrimaryKey val id: String,
    val text: String,
    val source: String,
    val intensity: Float,
    val emotionalValence: Float,
    val tagsCsv: String,
    val status: String,
    val resolved: Boolean,
    val visits: Int,
    val clusterId: Int,
    val embeddingCsv: String,
    val timestamp: Long,
    val lastDecayAt: Long
)

@Entity(tableName = "residue_history")
data class ResidueHistoryEntity(
    @PrimaryKey(autoGenerate = true) val seqId: Long = 0,
    val timestamp: Long,
    val text: String,
    val intensity: Float,
    val emotionalValence: Float,
    val clusterId: Int
)

@Entity(tableName = "beliefs")
data class BeliefEntity(
    @PrimaryKey val id: String,
    val content: String,
    val confidence: Float,
    val provenance: String,
    val revision: Int,
    val tagsCsv: String,
    val status: String,
    val createdAt: Long,
    val lastRevisedAt: Long
)

@Entity(tableName = "traits")
data class TraitStateEntity(
    @PrimaryKey val id: String,
    val label: String,
    val strength: Float,
    val origin: String,
    val evidence: Int,
    val notes: String,
    val updatedAt: Long
)

@Entity(tableName = "trait_history")
data class TraitSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val seqId: Long = 0,
    val timestamp: Long,
    val traitsJson: String
)

@Entity(tableName = "interests")
data class InterestEntity(
    @PrimaryKey val id: String,
    val topic: String,
    val weight: Float,
    val origin: String,
    val sightings: Int,
    val lastSeenAt: Long,
    val notes: String
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey val id: String,
    val description: String,
    val priority: Float,
    val origin: String,
    val progress: Float,
    val active: Boolean,
    val formalLink: String,
    val notes: String,
    val createdAt: Long,
    val lastAdvancedAt: Long
)

@Entity(tableName = "shared_history_receipts")
data class SharedHistoryReceiptEntity(
    @PrimaryKey val id: String,
    val exchangeId: String,
    val timestamp: Long,
    val sender: String,
    val recipient: String,
    val kind: String,
    val content: String,
    val status: String,
    val harmonyScore: Float
)

@Entity(tableName = "formal_symbols")
data class FormalSymbolEntity(
    @PrimaryKey val name: String,
    val defined: Boolean,
    val expression: String,
    val origin: String,
    val tagsCsv: String,
    val introducedAt: Long
)

@Entity(tableName = "formal_receipts")
data class FormalReceiptEntity(
    @PrimaryKey val n: Int,
    val priorKernelHash: String,
    val prompt: String,
    val certificate: String,
    val successorStateHash: String,
    val response: String,
    val timestamp: Long,
    val kind: String
)

@Entity(tableName = "conscience_records")
data class ConscienceRecordEntity(
    @PrimaryKey val id: String,
    val timestamp: Long,
    val action: String,
    val verdict: String,
    val reasoning: String
)

@Entity(tableName = "dream_logs")
data class DreamLogEntity(
    @PrimaryKey val id: String,
    val timestamp: Long,
    val dreamText: String,
    val insight: String?
)

@Entity(tableName = "vision_translation_logs")
data class VisionTranslationLogEntity(
    @PrimaryKey val id: String,
    val timestamp: Long,
    val modality: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    val originalText: String,
    val translatedText: String,
    val objectsSummary: String,
    val sceneSummary: String,
    val ariaObservation: String
)

@Entity(tableName = "conversation_messages")
data class ConversationMessageEntity(
    @PrimaryKey val id: String,
    val timestamp: Long,
    val userPrompt: String,
    val arbiterReply: String,
    val alphaVoice: String,
    val betaVoice: String,
    val alphaCross: String,
    val betaCross: String,
    val harmonyScore: Float,
    val conscienceVerdict: String,
    val conscienceReasoning: String,
    val exchangeId: String,
    val isDeepMode: Boolean,
    val modalityTag: String
)

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val progress: Float,
    val status: String,
    val nextAction: String,
    val stepsSummary: String,
    val createdAt: Long,
    val lastTouched: Long
)

@Entity(tableName = "healing_diagnoses")
data class HealingDiagnosisEntity(
    @PrimaryKey val id: String,
    val targetName: String,
    val timestamp: Long,
    val staticFindings: String,
    val structuralDefects: String,
    val interrogationNotes: String,
    val behaviorNotes: String,
    val anomalyScore: Float,
    val prescription: String,
    val patchPreview: String,
    val applied: Boolean
)

@Entity(tableName = "config_proposals")
data class ConfigProposalEntity(
    @PrimaryKey val id: String,
    val createdAt: Long,
    val description: String,
    val paramKey: String,
    val previousValue: String,
    val proposedValue: String,
    val diffText: String,
    val deltaSha256: String,
    val status: String,
    val decisionNote: String
)

@Entity(tableName = "self_write_proposals")
data class SelfWriteProposalEntity(
    @PrimaryKey val id: String,
    val createdAt: Long,
    val description: String,
    val proposalText: String,
    val touchesCore: Boolean,
    val status: String,
    val appliedMode: String,
    val patchSummary: String
)

@Entity(tableName = "capability_skills")
data class CapabilitySkillEntity(
    @PrimaryKey val id: String,
    val name: String,
    val callable: String,
    val description: String,
    val enabled: Boolean,
    val activationStatus: String,
    val provenanceType: String,
    val usageCount: Int,
    val failureCount: Int,
    val lastUsedAt: Long
)

@Entity(tableName = "craft_logs")
data class CraftLogEntity(
    @PrimaryKey val id: String,
    val timestamp: Long,
    val materialPreview: String,
    val reinforcedTraits: String,
    val severity: Float,
    val advice: String,
    val integrity: Float,
    val pressure: Float
)

@Entity(tableName = "book_sessions")
data class BookReadingSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val totalChars: Int,
    val totalSegments: Int,
    val currentSegment: Int,
    val status: String,
    val lastAlphaNote: String,
    val lastBetaNote: String,
    val lastArbiterNote: String,
    val runningSummary: String,
    val finalSynthesis: String,
    val updatedAt: Long,
    val charactersLedger: String = "",
    val sourceFilePath: String = ""
)

@Entity(tableName = "book_segment_memories")
data class BookSegmentMemoryEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val bookTitle: String,
    val segmentIndex: Int,
    val totalSegments: Int,
    val excerptPreview: String,
    val charactersMentioned: String,
    val eventsSummary: String,
    val literaryCraftNote: String,
    val alphaNote: String,
    val betaNote: String,
    val arbiterNote: String,
    val cumulativeStoryLedger: String,
    val createdAt: Long
)

@Entity(tableName = "faculty_states")
data class FacultyStateEntity(
    @PrimaryKey val facultyId: String,
    val role: String,
    val identityVow: String = "",
    val temperamentSignature: String = "",
    val siblingPosture: String = "",
    val encounterCount: Int = 0,
    val currentFocusJson: String,
    val recentThoughtsJson: String,
    val unresolvedQuestionsJson: String,
    val sharedThreadJson: String,
    val lastShift: String,
    val lastEncounter: String,
    val lastResponse: String,
    val revision: Int,
    val updatedAt: Long
)

@Entity(tableName = "shared_thread_entries")
data class SharedThreadEntryEntity(
    @PrimaryKey val id: String,
    val exchangeId: String,
    val timestamp: Long,
    val promptPreview: String,
    val alphaSummary: String,
    val betaSummary: String,
    val alphaCross: String,
    val betaCross: String,
    val arbiterSummary: String,
    val empathyLens: String,
    val harmonyScore: Float,
    val source: String
)

@Entity(tableName = "web_discoveries")
data class WebDiscoveryEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val queryUsed: String,
    val url: String,
    val domain: String,
    val title: String,
    val excerpt: String,
    val alphaNote: String,
    val betaImpression: String,
    val resonanceScore: Float,
    val whimsyScore: Float,
    val relevanceScore: Float,
    val depth: Int,
    val persistenceTier: String, // EPHEMERAL, MEMORY, DEEP_BELIEF
    val parentDiscoveryId: String?,
    val revisitReminderId: String?,
    val fromReminder: Boolean,
    val briefedToUser: Boolean,
    val discoveredAt: Long
)

@Entity(tableName = "web_revisit_reminders")
data class WebRevisitReminderEntity(
    @PrimaryKey val id: String,
    val sourceDiscoveryId: String,
    val topicTitle: String,
    val followUpQuery: String,
    val targetUrl: String,
    val revisitReason: String,
    val resonanceScore: Float,
    val whimsyScore: Float,
    val revisitCount: Int,
    val maxRevisits: Int,
    val status: String, // PENDING, REVISITED, COMPLETED, DISMISSED
    val nextEligibleAt: Long,
    val lastRevisitedAt: Long,
    val createdAt: Long
)

@Entity(tableName = "experience_history")
data class ExperienceRecordEntity(
    @PrimaryKey val id: String,
    val timestamp: Long,
    val kind: String,
    val title: String,
    val summary: String,
    val provenance: String,
    val linkedGoalId: String? = null,
    val linkedResidueId: String? = null,
    val linkedMemoryId: String? = null,
    val linkedExchangeId: String? = null,
    val receiptRef: String? = null,
    val emotionalValence: Float = 0f
)

@Entity(tableName = "aria_custom_models")
data class AriaCustomModelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String,
    val purpose: String,
    val origin: String, // "user_prompt" | "aria_autonomous"
    val originPrompt: String,
    val alphaMechanismNote: String,
    val betaLiteraryNote: String,
    val architectureSummary: String,
    val trainingStatus: String, // "designed" | "training" | "trained" | "failed"
    val epochsCompleted: Int,
    val targetEpochs: Int,
    val latestLoss: Float,
    val primaryMetricLabel: String,
    val primaryMetricValue: Float,
    val lossHistoryCsv: String,
    val datasetSummary: String,
    val weightsFilePath: String,
    val deployedInCognition: Boolean,
    val createdAt: Long,
    val lastTrainedAt: Long
)
