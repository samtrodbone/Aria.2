package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MemoryTraceEntity::class,
        ResidueEntity::class,
        ResidueHistoryEntity::class,
        BeliefEntity::class,
        TraitStateEntity::class,
        TraitSnapshotEntity::class,
        InterestEntity::class,
        GoalEntity::class,
        SharedHistoryReceiptEntity::class,
        FormalSymbolEntity::class,
        FormalReceiptEntity::class,
        ConscienceRecordEntity::class,
        DreamLogEntity::class,
        VisionTranslationLogEntity::class,
        ConversationMessageEntity::class,
        ProjectEntity::class,
        HealingDiagnosisEntity::class,
        ConfigProposalEntity::class,
        SelfWriteProposalEntity::class,
        CapabilitySkillEntity::class,
        CraftLogEntity::class,
        BookReadingSessionEntity::class,
        FacultyStateEntity::class,
        SharedThreadEntryEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AriaDatabase : RoomDatabase() {
    abstract fun ariaDao(): AriaDao

    companion object {
        @Volatile
        private var INSTANCE: AriaDatabase? = null

        fun getInstance(context: Context): AriaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AriaDatabase::class.java,
                    "aria_organism_v32.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
