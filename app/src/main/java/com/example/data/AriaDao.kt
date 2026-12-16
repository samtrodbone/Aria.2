package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AriaDao {
    @Query("SELECT * FROM memory_traces ORDER BY createdAt DESC LIMIT 120")
    fun observeMemories(): Flow<List<MemoryTraceEntity>>

    @Query("SELECT * FROM memory_traces ORDER BY createdAt DESC LIMIT 120")
    suspend fun getMemoriesOnce(): List<MemoryTraceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemory(item: MemoryTraceEntity)

    @Query("SELECT * FROM residues ORDER BY timestamp DESC LIMIT 150")
    fun observeResidues(): Flow<List<ResidueEntity>>

    @Query("SELECT * FROM residues ORDER BY timestamp DESC LIMIT 150")
    suspend fun getResiduesOnce(): List<ResidueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertResidue(item: ResidueEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertResidues(items: List<ResidueEntity>)

    @Query("SELECT * FROM residue_history ORDER BY seqId DESC LIMIT 60")
    fun observeResidueHistory(): Flow<List<ResidueHistoryEntity>>

    @Insert
    suspend fun insertResidueHistory(item: ResidueHistoryEntity)

    @Query("SELECT * FROM beliefs ORDER BY lastRevisedAt DESC LIMIT 120")
    fun observeBeliefs(): Flow<List<BeliefEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBelief(item: BeliefEntity)

    @Query("SELECT * FROM traits ORDER BY strength DESC")
    fun observeTraits(): Flow<List<TraitStateEntity>>

    @Query("SELECT * FROM traits")
    suspend fun getTraitsOnce(): List<TraitStateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTraits(items: List<TraitStateEntity>)

    @Query("SELECT * FROM trait_history ORDER BY seqId DESC LIMIT 40")
    fun observeTraitSnapshots(): Flow<List<TraitSnapshotEntity>>

    @Insert
    suspend fun insertTraitSnapshot(item: TraitSnapshotEntity)

    @Query("SELECT * FROM interests ORDER BY weight DESC, sightings DESC LIMIT 60")
    fun observeInterests(): Flow<List<InterestEntity>>

    @Query("SELECT * FROM interests")
    suspend fun getInterestsOnce(): List<InterestEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInterests(items: List<InterestEntity>)

    @Query("SELECT * FROM goals ORDER BY priority DESC")
    fun observeGoals(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals")
    suspend fun getGoalsOnce(): List<GoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoals(items: List<GoalEntity>)

    @Query("SELECT * FROM shared_history_receipts ORDER BY timestamp DESC LIMIT 120")
    fun observeSharedReceipts(): Flow<List<SharedHistoryReceiptEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSharedReceipts(items: List<SharedHistoryReceiptEntity>)

    @Query("SELECT * FROM formal_symbols ORDER BY introducedAt ASC")
    fun observeFormalSymbols(): Flow<List<FormalSymbolEntity>>

    @Query("SELECT * FROM formal_symbols")
    suspend fun getFormalSymbolsOnce(): List<FormalSymbolEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFormalSymbols(items: List<FormalSymbolEntity>)

    @Query("SELECT * FROM formal_receipts ORDER BY n DESC LIMIT 120")
    fun observeFormalReceipts(): Flow<List<FormalReceiptEntity>>

    @Query("SELECT * FROM formal_receipts ORDER BY n ASC")
    suspend fun getFormalReceiptsOnce(): List<FormalReceiptEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFormalReceipt(item: FormalReceiptEntity)

    @Query("SELECT * FROM conscience_records ORDER BY timestamp DESC LIMIT 60")
    fun observeConscienceRecords(): Flow<List<ConscienceRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConscienceRecord(item: ConscienceRecordEntity)

    @Query("SELECT * FROM dream_logs ORDER BY timestamp DESC LIMIT 40")
    fun observeDreamLogs(): Flow<List<DreamLogEntity>>

    @Query("SELECT * FROM dream_logs ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestDream(): DreamLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDreamLog(item: DreamLogEntity)

    @Query("SELECT * FROM vision_translation_logs ORDER BY timestamp DESC LIMIT 80")
    fun observeVisionTranslationLogs(): Flow<List<VisionTranslationLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVisionTranslationLog(item: VisionTranslationLogEntity)

    @Query("SELECT * FROM conversation_messages ORDER BY timestamp DESC LIMIT 80")
    fun observeConversation(): Flow<List<ConversationMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversationMessage(item: ConversationMessageEntity)

    @Query("SELECT * FROM projects ORDER BY lastTouched DESC LIMIT 60")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(item: ProjectEntity)

    @Query("SELECT * FROM healing_diagnoses ORDER BY timestamp DESC LIMIT 50")
    fun observeHealingDiagnoses(): Flow<List<HealingDiagnosisEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHealingDiagnosis(item: HealingDiagnosisEntity)

    @Query("SELECT * FROM config_proposals ORDER BY createdAt DESC LIMIT 40")
    fun observeConfigProposals(): Flow<List<ConfigProposalEntity>>

    @Query("SELECT * FROM config_proposals WHERE id = :id LIMIT 1")
    suspend fun getConfigProposalById(id: String): ConfigProposalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfigProposal(item: ConfigProposalEntity)

    @Query("SELECT * FROM self_write_proposals ORDER BY createdAt DESC LIMIT 40")
    fun observeSelfWriteProposals(): Flow<List<SelfWriteProposalEntity>>

    @Query("SELECT * FROM self_write_proposals WHERE id = :id LIMIT 1")
    suspend fun getSelfWriteProposalById(id: String): SelfWriteProposalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSelfWriteProposal(item: SelfWriteProposalEntity)

    @Query("SELECT * FROM capability_skills ORDER BY usageCount DESC, name ASC")
    fun observeCapabilitySkills(): Flow<List<CapabilitySkillEntity>>

    @Query("SELECT * FROM capability_skills")
    suspend fun getCapabilitySkillsOnce(): List<CapabilitySkillEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCapabilitySkill(item: CapabilitySkillEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCapabilitySkills(items: List<CapabilitySkillEntity>)

    @Query("SELECT * FROM craft_logs ORDER BY timestamp DESC LIMIT 40")
    fun observeCraftLogs(): Flow<List<CraftLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCraftLog(item: CraftLogEntity)

    @Query("SELECT * FROM book_sessions ORDER BY updatedAt DESC LIMIT 30")
    fun observeBookSessions(): Flow<List<BookReadingSessionEntity>>

    @Query("SELECT * FROM book_sessions WHERE id = :id LIMIT 1")
    suspend fun getBookSessionById(id: String): BookReadingSessionEntity?

    @Query("SELECT * FROM book_sessions ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestBookSessionOnce(): BookReadingSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookSession(item: BookReadingSessionEntity)

    @Query("SELECT * FROM book_segment_memories WHERE sessionId = :sessionId ORDER BY segmentIndex ASC")
    fun observeBookSegmentMemories(sessionId: String): Flow<List<BookSegmentMemoryEntity>>

    @Query("SELECT * FROM book_segment_memories WHERE sessionId = :sessionId ORDER BY segmentIndex ASC")
    suspend fun getBookSegmentMemoriesOnce(sessionId: String): List<BookSegmentMemoryEntity>

    @Query("SELECT * FROM book_segment_memories ORDER BY createdAt DESC LIMIT 60")
    suspend fun getRecentBookSegmentMemoriesOnce(): List<BookSegmentMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookSegmentMemory(item: BookSegmentMemoryEntity)

    @Query("SELECT * FROM beliefs")
    suspend fun getBeliefsOnce(): List<BeliefEntity>

    @Query("SELECT * FROM dream_logs ORDER BY timestamp DESC LIMIT 30")
    suspend fun getDreamLogsOnce(): List<DreamLogEntity>

    @Query("SELECT * FROM conscience_records ORDER BY timestamp DESC LIMIT 40")
    suspend fun getConscienceRecordsOnce(): List<ConscienceRecordEntity>

    @Query("SELECT * FROM memory_traces ORDER BY createdAt DESC")
    suspend fun getAllMemoriesForMigration(): List<MemoryTraceEntity>

    @Query("SELECT * FROM residues ORDER BY timestamp DESC")
    suspend fun getAllResiduesForMigration(): List<ResidueEntity>

    @Query("SELECT * FROM shared_history_receipts ORDER BY timestamp ASC")
    suspend fun getSharedReceiptsOnce(): List<SharedHistoryReceiptEntity>

    @Query("SELECT * FROM conversation_messages ORDER BY timestamp ASC")
    suspend fun getConversationOnce(): List<ConversationMessageEntity>

    @Query("SELECT * FROM projects ORDER BY lastTouched DESC")
    suspend fun getProjectsOnce(): List<ProjectEntity>

    @Query("SELECT * FROM faculty_states ORDER BY facultyId ASC")
    fun observeFacultyStates(): Flow<List<FacultyStateEntity>>

    @Query("SELECT * FROM faculty_states ORDER BY facultyId ASC")
    suspend fun getFacultyStatesOnce(): List<FacultyStateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFacultyState(item: FacultyStateEntity)

    @Query("SELECT * FROM shared_thread_entries ORDER BY timestamp DESC LIMIT 60")
    fun observeSharedThread(): Flow<List<SharedThreadEntryEntity>>

    @Query("SELECT * FROM shared_thread_entries ORDER BY timestamp DESC LIMIT 30")
    suspend fun getSharedThreadOnce(): List<SharedThreadEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSharedThreadEntry(item: SharedThreadEntryEntity)

    @Query("SELECT * FROM web_discoveries ORDER BY discoveredAt DESC LIMIT 120")
    fun observeWebDiscoveries(): Flow<List<WebDiscoveryEntity>>

    @Query("SELECT * FROM web_discoveries ORDER BY discoveredAt DESC LIMIT 120")
    suspend fun getWebDiscoveriesOnce(): List<WebDiscoveryEntity>

    @Query("SELECT COUNT(*) FROM web_discoveries WHERE discoveredAt >= :sinceMs")
    suspend fun countWebDiscoveriesSince(sinceMs: Long): Int

    @Query("SELECT * FROM web_discoveries WHERE briefedToUser = 0 AND resonanceScore >= 0.45 ORDER BY resonanceScore DESC, discoveredAt DESC LIMIT 8")
    fun observeUnbriefedDiscoveries(): Flow<List<WebDiscoveryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWebDiscovery(item: WebDiscoveryEntity)

    @Query("UPDATE web_discoveries SET briefedToUser = 1 WHERE briefedToUser = 0")
    suspend fun markAllDiscoveriesBriefed()

    @Query("UPDATE web_discoveries SET briefedToUser = 1 WHERE id = :id")
    suspend fun markDiscoveryBriefed(id: String)

    @Query("SELECT * FROM web_revisit_reminders ORDER BY CASE WHEN status = 'PENDING' THEN 0 ELSE 1 END, resonanceScore DESC, createdAt DESC LIMIT 80")
    fun observeWebRevisitReminders(): Flow<List<WebRevisitReminderEntity>>

    @Query("SELECT * FROM web_revisit_reminders WHERE status = 'PENDING' AND revisitCount < maxRevisits AND nextEligibleAt <= :nowMs ORDER BY resonanceScore DESC, createdAt ASC LIMIT 12")
    suspend fun getDueRevisitReminders(nowMs: Long): List<WebRevisitReminderEntity>

    @Query("SELECT * FROM web_revisit_reminders WHERE status = 'PENDING' ORDER BY resonanceScore DESC, createdAt DESC")
    suspend fun getPendingRevisitRemindersOnce(): List<WebRevisitReminderEntity>

    @Query("SELECT * FROM web_revisit_reminders WHERE id = :id LIMIT 1")
    suspend fun getRevisitReminderById(id: String): WebRevisitReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWebRevisitReminder(item: WebRevisitReminderEntity)

    @Query("UPDATE web_revisit_reminders SET status = :status WHERE id = :id")
    suspend fun updateRevisitReminderStatus(id: String, status: String)

    @Query("SELECT * FROM experience_history ORDER BY timestamp DESC LIMIT 120")
    fun observeExperienceHistory(): Flow<List<ExperienceRecordEntity>>

    @Query("SELECT * FROM experience_history ORDER BY timestamp DESC LIMIT 120")
    suspend fun getExperienceHistoryOnce(): List<ExperienceRecordEntity>

    @Query("SELECT * FROM experience_history ORDER BY timestamp DESC")
    suspend fun getAllExperienceHistoryForMigration(): List<ExperienceRecordEntity>

    @Query("SELECT * FROM experience_history WHERE linkedGoalId = :goalId ORDER BY timestamp DESC LIMIT 40")
    suspend fun getExperienceForGoalOnce(goalId: String): List<ExperienceRecordEntity>

    @Query("SELECT * FROM experience_history WHERE linkedResidueId = :residueId ORDER BY timestamp DESC LIMIT 40")
    suspend fun getExperienceForResidueOnce(residueId: String): List<ExperienceRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExperienceRecord(item: ExperienceRecordEntity)

    @Query("SELECT * FROM aria_custom_models ORDER BY lastTrainedAt DESC, createdAt DESC LIMIT 60")
    fun observeCustomModels(): Flow<List<AriaCustomModelEntity>>

    @Query("SELECT * FROM aria_custom_models ORDER BY lastTrainedAt DESC, createdAt DESC LIMIT 60")
    suspend fun getCustomModelsOnce(): List<AriaCustomModelEntity>

    @Query("SELECT * FROM aria_custom_models WHERE id = :id LIMIT 1")
    suspend fun getCustomModelById(id: String): AriaCustomModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomModel(item: AriaCustomModelEntity)

    @Query("DELETE FROM aria_custom_models WHERE id = :id")
    suspend fun deleteCustomModel(id: String)

    @Query("UPDATE aria_custom_models SET deployedInCognition = :deployed WHERE id = :id")
    suspend fun setCustomModelDeployed(id: String, deployed: Boolean)
}

