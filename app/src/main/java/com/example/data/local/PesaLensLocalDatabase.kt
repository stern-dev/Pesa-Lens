package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MpesaSmsEntity::class,
        UserProfileEntity::class,
        FinancialAccountEntity::class,
        FinancialTransactionEntity::class,
        ImportBatchEntity::class,
        IncomeSourceEntity::class,
        BudgetPlanEntity::class,
        SavingsGoalEntity::class,
        UpcomingObligationEntity::class,
        DebtAccountEntity::class,
        SavedSimulationEntity::class,
        ForecastSnapshotEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class PesaLensLocalDatabase : RoomDatabase() {
    abstract fun mpesaSmsDao(): MpesaSmsDao
    abstract fun workspaceDao(): WorkspaceDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE upcoming_obligations ADD COLUMN payeeReference TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE upcoming_obligations ADD COLUMN reminderEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE upcoming_obligations ADD COLUMN reminderDaysBefore INTEGER NOT NULL DEFAULT 3")
                db.execSQL("ALTER TABLE upcoming_obligations ADD COLUMN reminderHour INTEGER NOT NULL DEFAULT 9")
                db.execSQL("ALTER TABLE upcoming_obligations ADD COLUMN autoAdvanceOnPay INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE upcoming_obligations ADD COLUMN calendarAddedAtMillis INTEGER")
                db.execSQL("ALTER TABLE upcoming_obligations ADD COLUMN lastNotifiedDueMillis INTEGER")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE savings_goals ADD COLUMN milestonesJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE savings_goals ADD COLUMN reminderEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE savings_goals ADD COLUMN reminderDaysBefore INTEGER NOT NULL DEFAULT 3")
                db.execSQL("ALTER TABLE savings_goals ADD COLUMN reminderHour INTEGER NOT NULL DEFAULT 9")
                db.execSQL("ALTER TABLE savings_goals ADD COLUMN lastNotifiedTargetMillis INTEGER")
            }
        }

        @Volatile
        private var INSTANCE: PesaLensLocalDatabase? = null

        fun getInstance(context: Context): PesaLensLocalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PesaLensLocalDatabase::class.java,
                    "pesalens_offline.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
