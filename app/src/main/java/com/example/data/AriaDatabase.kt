package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
        BookSegmentMemoryEntity::class,
        FacultyStateEntity::class,
        SharedThreadEntryEntity::class,
        WebDiscoveryEntity::class,
        WebRevisitReminderEntity::class,
        ExperienceRecordEntity::class,
        AriaCustomModelEntity::class
    ],
    version = 10,
    exportSchema = false
)
abstract class AriaDatabase : RoomDatabase() {
    abstract fun ariaDao(): AriaDao

    companion object {
        @Volatile
        private var INSTANCE: AriaDatabase? = null

        internal val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `web_discoveries` (
                        `id` TEXT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `queryUsed` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `domain` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `excerpt` TEXT NOT NULL,
                        `alphaNote` TEXT NOT NULL,
                        `betaImpression` TEXT NOT NULL,
                        `resonanceScore` REAL NOT NULL,
                        `whimsyScore` REAL NOT NULL,
                        `relevanceScore` REAL NOT NULL,
                        `depth` INTEGER NOT NULL,
                        `persistenceTier` TEXT NOT NULL,
                        `parentDiscoveryId` TEXT,
                        `revisitReminderId` TEXT,
                        `fromReminder` INTEGER NOT NULL,
                        `briefedToUser` INTEGER NOT NULL,
                        `discoveredAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `web_revisit_reminders` (
                        `id` TEXT NOT NULL,
                        `sourceDiscoveryId` TEXT NOT NULL,
                        `topicTitle` TEXT NOT NULL,
                        `followUpQuery` TEXT NOT NULL,
                        `targetUrl` TEXT NOT NULL,
                        `revisitReason` TEXT NOT NULL,
                        `resonanceScore` REAL NOT NULL,
                        `whimsyScore` REAL NOT NULL,
                        `revisitCount` INTEGER NOT NULL,
                        `maxRevisits` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `nextEligibleAt` INTEGER NOT NULL,
                        `lastRevisitedAt` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `experience_history` (
                        `id` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `kind` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        `provenance` TEXT NOT NULL,
                        `linkedGoalId` TEXT,
                        `linkedResidueId` TEXT,
                        `linkedMemoryId` TEXT,
                        `linkedExchangeId` TEXT,
                        `receiptRef` TEXT,
                        `emotionalValence` REAL NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `aria_custom_models` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `purpose` TEXT NOT NULL,
                        `origin` TEXT NOT NULL,
                        `originPrompt` TEXT NOT NULL,
                        `alphaMechanismNote` TEXT NOT NULL,
                        `betaLiteraryNote` TEXT NOT NULL,
                        `architectureSummary` TEXT NOT NULL,
                        `trainingStatus` TEXT NOT NULL,
                        `epochsCompleted` INTEGER NOT NULL,
                        `targetEpochs` INTEGER NOT NULL,
                        `latestLoss` REAL NOT NULL,
                        `primaryMetricLabel` TEXT NOT NULL,
                        `primaryMetricValue` REAL NOT NULL,
                        `lossHistoryCsv` TEXT NOT NULL,
                        `datasetSummary` TEXT NOT NULL,
                        `weightsFilePath` TEXT NOT NULL,
                        `deployedInCognition` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `lastTrainedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `book_sessions` ADD COLUMN `charactersLedger` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `book_sessions` ADD COLUMN `sourceFilePath` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `book_segment_memories` (
                        `id` TEXT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `bookTitle` TEXT NOT NULL,
                        `segmentIndex` INTEGER NOT NULL,
                        `totalSegments` INTEGER NOT NULL,
                        `excerptPreview` TEXT NOT NULL,
                        `charactersMentioned` TEXT NOT NULL,
                        `eventsSummary` TEXT NOT NULL,
                        `literaryCraftNote` TEXT NOT NULL,
                        `alphaNote` TEXT NOT NULL,
                        `betaNote` TEXT NOT NULL,
                        `arbiterNote` TEXT NOT NULL,
                        `cumulativeStoryLedger` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AriaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AriaDatabase::class.java,
                    "aria_organism_v32.db"
                )
                    .addMigrations(MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

