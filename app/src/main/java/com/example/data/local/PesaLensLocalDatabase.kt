package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
    version = 1,
    exportSchema = false
)
abstract class PesaLensLocalDatabase : RoomDatabase() {
    abstract fun mpesaSmsDao(): MpesaSmsDao
    abstract fun workspaceDao(): WorkspaceDao

    companion object {
        @Volatile
        private var INSTANCE: PesaLensLocalDatabase? = null

        fun getInstance(context: Context): PesaLensLocalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PesaLensLocalDatabase::class.java,
                    "pesalens_offline.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
