package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkspaceDao {

    @Query("SELECT * FROM user_profiles WHERE id = :id LIMIT 1")
    fun observeProfile(id: String): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profiles WHERE id = :id LIMIT 1")
    suspend fun getProfile(id: String): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: UserProfileEntity)

    @Query("SELECT * FROM financial_accounts")
    fun observeAccounts(): Flow<List<FinancialAccountEntity>>

    @Query("SELECT * FROM financial_accounts")
    suspend fun getAccountsOnce(): List<FinancialAccountEntity>

    @Query("SELECT * FROM financial_accounts WHERE id = :id LIMIT 1")
    suspend fun getAccount(id: String): FinancialAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: FinancialAccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccounts(accounts: List<FinancialAccountEntity>)

    @Query("DELETE FROM financial_accounts WHERE id = :id")
    suspend fun deleteAccount(id: String)

    @Query("DELETE FROM financial_accounts WHERE sampleRecord = 1")
    suspend fun deleteSampleAccounts()

    @Query("SELECT * FROM financial_transactions ORDER BY dateMillis DESC")
    fun observeTransactions(): Flow<List<FinancialTransactionEntity>>

    @Query("SELECT * FROM financial_transactions ORDER BY dateMillis DESC")
    suspend fun getTransactionsOnce(): List<FinancialTransactionEntity>

    @Query("SELECT * FROM financial_transactions WHERE id = :id LIMIT 1")
    suspend fun getTransaction(id: String): FinancialTransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(tx: FinancialTransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransactions(txs: List<FinancialTransactionEntity>)

    @Query("DELETE FROM financial_transactions WHERE id = :id")
    suspend fun deleteTransaction(id: String)

    @Query("DELETE FROM financial_transactions WHERE sampleRecord = 1")
    suspend fun deleteSampleTransactions()

    @Query("SELECT * FROM import_batches ORDER BY createdAtMillis DESC")
    fun observeImportBatches(): Flow<List<ImportBatchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImportBatch(batch: ImportBatchEntity)

    @Query("SELECT * FROM income_sources")
    fun observeIncomeSources(): Flow<List<IncomeSourceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIncomeSource(source: IncomeSourceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIncomeSources(sources: List<IncomeSourceEntity>)

    @Query("DELETE FROM income_sources WHERE id = :id")
    suspend fun deleteIncomeSource(id: String)

    @Query("DELETE FROM income_sources WHERE sampleRecord = 1")
    suspend fun deleteSampleIncomeSources()

    @Query("SELECT * FROM budget_plans")
    fun observeBudgets(): Flow<List<BudgetPlanEntity>>

    @Query("SELECT * FROM budget_plans WHERE id = :id LIMIT 1")
    suspend fun getBudget(id: String): BudgetPlanEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(budget: BudgetPlanEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudgets(budgets: List<BudgetPlanEntity>)

    @Query("DELETE FROM budget_plans WHERE id = :id")
    suspend fun deleteBudget(id: String)

    @Query("DELETE FROM budget_plans WHERE sampleRecord = 1")
    suspend fun deleteSampleBudgets()

    @Query("SELECT * FROM savings_goals")
    fun observeSavingsGoals(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals ORDER BY targetDateMillis ASC")
    suspend fun getSavingsGoalsOnce(): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goals WHERE id = :id LIMIT 1")
    suspend fun getSavingsGoal(id: String): SavingsGoalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavingsGoal(goal: SavingsGoalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavingsGoals(goals: List<SavingsGoalEntity>)

    @Query("DELETE FROM savings_goals WHERE id = :id")
    suspend fun deleteSavingsGoal(id: String)

    @Query("DELETE FROM savings_goals WHERE sampleRecord = 1")
    suspend fun deleteSampleSavingsGoals()

    @Query("SELECT * FROM upcoming_obligations ORDER BY dueDateMillis ASC")
    fun observeObligations(): Flow<List<UpcomingObligationEntity>>

    @Query("SELECT * FROM upcoming_obligations ORDER BY dueDateMillis ASC")
    suspend fun getObligationsOnce(): List<UpcomingObligationEntity>

    @Query("SELECT * FROM upcoming_obligations WHERE id = :id LIMIT 1")
    suspend fun getObligation(id: String): UpcomingObligationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertObligation(obligation: UpcomingObligationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertObligations(obligations: List<UpcomingObligationEntity>)

    @Query("DELETE FROM upcoming_obligations WHERE id = :id")
    suspend fun deleteObligation(id: String)

    @Query("DELETE FROM upcoming_obligations WHERE sampleRecord = 1")
    suspend fun deleteSampleObligations()

    @Query("SELECT * FROM debt_accounts")
    fun observeDebts(): Flow<List<DebtAccountEntity>>

    @Query("SELECT * FROM debt_accounts WHERE id = :id LIMIT 1")
    suspend fun getDebt(id: String): DebtAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDebt(debt: DebtAccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDebts(debts: List<DebtAccountEntity>)

    @Query("DELETE FROM debt_accounts WHERE id = :id")
    suspend fun deleteDebt(id: String)

    @Query("DELETE FROM debt_accounts WHERE sampleRecord = 1")
    suspend fun deleteSampleDebts()

    @Query("SELECT * FROM saved_simulations ORDER BY createdAtMillis DESC")
    fun observeSimulations(): Flow<List<SavedSimulationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSimulation(sim: SavedSimulationEntity)

    @Query("DELETE FROM saved_simulations WHERE id = :id")
    suspend fun deleteSimulation(id: String)

    @Query("SELECT * FROM forecast_snapshots ORDER BY createdAtMillis DESC")
    fun observeForecastSnapshots(): Flow<List<ForecastSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertForecastSnapshot(snap: ForecastSnapshotEntity)

    @Query("DELETE FROM forecast_snapshots WHERE id = :id")
    suspend fun deleteForecastSnapshot(id: String)
}
