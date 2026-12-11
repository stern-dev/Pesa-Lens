package com.example.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.BudgetPlanEntity
import com.example.data.local.DebtAccountEntity
import com.example.data.local.FinancialAccountEntity
import com.example.data.local.FinancialTransactionEntity
import com.example.data.local.ForecastSnapshotEntity
import com.example.data.local.ImportBatchEntity
import com.example.data.local.IncomeSourceEntity
import com.example.data.local.LocalJsonCodec
import com.example.data.local.PesaLensLocalDatabase
import com.example.data.local.SavedSimulationEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.UpcomingObligationEntity
import com.example.data.local.UserProfileEntity
import com.example.data.model.AuditAction
import com.example.data.model.AuditTrailBuilder
import com.example.data.model.AuditTrailEntry
import com.example.data.model.AuditTrailFactory
import com.example.data.model.BudgetPlan
import com.example.data.model.DebtAccount
import com.example.data.model.DebtStatus
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.ForecastSnapshot
import com.example.data.model.GoalMilestone
import com.example.data.model.ImportBatch
import com.example.data.model.IncomeSource
import com.example.data.model.ObligationFrequency
import com.example.data.model.ObligationType
import com.example.data.model.SavedSimulation
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionSource
import com.example.data.model.TransactionType
import com.example.data.model.UpcomingObligation
import com.example.data.model.UserProfile
import com.example.domain.engine.LocaleFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class PesaLensRepository(
    private val db: PesaLensLocalDatabase,
    private val actorUid: String = LOCAL_USER_ID,
    private val actorLabel: String = "Offline Member"
) {
    constructor(context: Context) : this(PesaLensLocalDatabase.getInstance(context))

    private val dao = db.workspaceDao()

    fun localDatabase(): PesaLensLocalDatabase = db

    private fun newId(prefix: String): String = "${prefix}_${UUID.randomUUID()}"

    fun observeUserProfile(uid: String = actorUid): Flow<UserProfile?> =
        dao.observeProfile(uid.ifBlank { LOCAL_USER_ID }).map { it?.toModel() }

    fun observeAccounts(@Suppress("UNUSED_PARAMETER") uid: String = actorUid): Flow<List<FinancialAccount>> =
        dao.observeAccounts().map { list -> list.map { it.toModel() } }

    fun observeTransactions(@Suppress("UNUSED_PARAMETER") uid: String = actorUid): Flow<List<FinancialTransaction>> =
        dao.observeTransactions().map { list -> list.map { it.toModel() } }

    fun observeImportBatches(@Suppress("UNUSED_PARAMETER") uid: String = actorUid): Flow<List<ImportBatch>> =
        dao.observeImportBatches().map { list -> list.map { it.toModel() } }

    fun observeIncomeSources(@Suppress("UNUSED_PARAMETER") uid: String = actorUid): Flow<List<IncomeSource>> =
        dao.observeIncomeSources().map { list -> list.map { it.toModel() } }

    fun observeBudgets(@Suppress("UNUSED_PARAMETER") uid: String = actorUid): Flow<List<BudgetPlan>> =
        dao.observeBudgets().map { list -> list.map { it.toModel() } }

    fun observeSavingsGoals(@Suppress("UNUSED_PARAMETER") uid: String = actorUid): Flow<List<SavingsGoal>> =
        dao.observeSavingsGoals().map { list -> list.map { it.toModel() } }

    fun observeObligations(@Suppress("UNUSED_PARAMETER") uid: String = actorUid): Flow<List<UpcomingObligation>> =
        dao.observeObligations().map { list -> list.map { it.toModel() } }

    fun observeDebts(@Suppress("UNUSED_PARAMETER") uid: String = actorUid): Flow<List<DebtAccount>> =
        dao.observeDebts().map { list -> list.map { it.toModel() } }

    fun observeSimulations(@Suppress("UNUSED_PARAMETER") uid: String = actorUid): Flow<List<SavedSimulation>> =
        dao.observeSimulations().map { list -> list.map { it.toModel() } }

    fun observeForecastSnapshots(@Suppress("UNUSED_PARAMETER") uid: String = actorUid): Flow<List<ForecastSnapshot>> =
        dao.observeForecastSnapshots().map { list -> list.map { it.toModel() } }

    suspend fun ensureUserProfile(displayName: String): Result<Unit> = runLocalOp {
        val now = System.currentTimeMillis()
        val existing = dao.getProfile(actorUid)
        if (existing == null) {
            dao.upsertProfile(
                UserProfileEntity(
                    id = actorUid,
                    userId = actorUid,
                    displayName = displayName.ifBlank { "Offline Vault" },
                    currencyCode = "KES",
                    countryCode = "KE",
                    timezoneId = "Africa/Nairobi",
                    dateFormatPattern = "dd/MM/yyyy",
                    onboardingDone = false,
                    sampleDataActive = false,
                    healthWeightsVersion = 1,
                    weightCashFlow = 25,
                    weightSavings = 20,
                    weightDebt = 20,
                    weightSpending = 15,
                    weightObligations = 10,
                    weightProgress = 10,
                    customCategoriesJson = "[]",
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
        }
    }

    suspend fun updateProfilePreferences(
        currencyCode: String,
        countryCode: String,
        timezoneId: String,
        dateFormatPattern: String,
        onboardingDone: Boolean
    ): Result<Unit> = runLocalOp {
        require(currencyCode.length in 3..5) { "Invalid currency code" }
        val existing = dao.getProfile(actorUid) ?: run {
            ensureUserProfile(actorLabel)
            dao.getProfile(actorUid)!!
        }
        dao.upsertProfile(
            existing.copy(
                currencyCode = currencyCode.trim().take(5),
                countryCode = countryCode.trim().take(4),
                timezoneId = timezoneId.trim().take(60),
                dateFormatPattern = dateFormatPattern.trim().take(24),
                onboardingDone = onboardingDone,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateHealthWeights(
        cashFlow: Int,
        savings: Int,
        debt: Int,
        spending: Int,
        obligations: Int,
        progress: Int,
        nextVersion: Int
    ): Result<Unit> = runLocalOp {
        val total = cashFlow + savings + debt + spending + obligations + progress
        require(total == 100) { "Weights must total 100% (currently $total%)" }
        val existing = dao.getProfile(actorUid) ?: return@runLocalOp
        dao.upsertProfile(
            existing.copy(
                weightCashFlow = cashFlow.coerceIn(0, 100),
                weightSavings = savings.coerceIn(0, 100),
                weightDebt = debt.coerceIn(0, 100),
                weightSpending = spending.coerceIn(0, 100),
                weightObligations = obligations.coerceIn(0, 100),
                weightProgress = progress.coerceIn(0, 100),
                healthWeightsVersion = nextVersion.coerceIn(1, 100),
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun addCustomCategory(category: String, current: List<String>): Result<Unit> = runLocalOp {
        val trimmed = category.trim().take(40)
        require(trimmed.isNotEmpty()) { "Category name cannot be empty" }
        val existing = dao.getProfile(actorUid) ?: return@runLocalOp
        val updated = (current + trimmed).distinct().take(30)
        dao.upsertProfile(
            existing.copy(
                customCategoriesJson = LocalJsonCodec.encodeStringList(updated),
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun addAccount(account: FinancialAccount): Result<String> = runLocalCreate {
        require(account.name.trim().isNotEmpty()) { "Account name is required" }
        val id = account.id.ifBlank { newId("acc") }
        val now = System.currentTimeMillis()
        dao.upsertAccount(account.toEntity(id = id, nowMillis = now))
        id
    }

    suspend fun updateAccount(account: FinancialAccount): Result<Unit> = runLocalOp {
        require(account.id.isNotBlank()) { "Account ID required" }
        require(account.name.trim().isNotEmpty()) { "Account name is required" }
        db.withTransaction {
            val oldEntity = dao.getAccount(account.id)
            val oldAcc = oldEntity?.toModel() ?: account
            val now = System.currentTimeMillis()
            val nextRev = oldAcc.revision.coerceAtLeast(1) + 1
            val summary = AuditTrailBuilder.describeAccountEdit(oldAcc, account)
            val updatedTrail = AuditTrailFactory.appendEntry(
                existing = oldAcc.auditTrail,
                nextRevision = nextRev,
                action = AuditAction.UPDATE,
                actorUid = actorUid,
                actorLabel = actorLabel,
                summary = summary,
                nowMillis = now
            )
            dao.upsertAccount(
                account.copy(
                    createdBy = oldAcc.createdBy.ifBlank { actorUid },
                    lastModifiedBy = actorUid,
                    revision = nextRev,
                    lastModifiedAction = AuditAction.UPDATE.name,
                    lastModifiedSummary = summary,
                    auditTrail = updatedTrail
                ).toEntity(
                    id = account.id,
                    nowMillis = now,
                    createdAtOverride = oldEntity?.createdAtMillis
                )
            )
        }
    }

    suspend fun reconcileAccountBalance(accountId: String, newBalance: Double): Result<Unit> = runLocalOp {
        require(accountId.isNotBlank()) { "Account ID required" }
        val now = System.currentTimeMillis()
        db.withTransaction {
            val oldEntity = dao.getAccount(accountId) ?: return@withTransaction
            val oldAcc = oldEntity.toModel()
            val nextRev = oldAcc.revision.coerceAtLeast(1) + 1
            val summary = AuditTrailBuilder.describeAccountReconcile(
                oldBalance = oldAcc.balance,
                newBalance = newBalance,
                currency = oldAcc.resolvedCurrency,
                localeTag = oldAcc.resolvedLocaleTag
            )
            val updatedTrail = AuditTrailFactory.appendEntry(
                existing = oldAcc.auditTrail,
                nextRevision = nextRev,
                action = AuditAction.RECONCILE,
                actorUid = actorUid,
                actorLabel = actorLabel,
                summary = summary,
                nowMillis = now
            )
            dao.upsertAccount(
                oldEntity.copy(
                    balance = newBalance,
                    reconciledAtMillis = now,
                    lastModifiedBy = actorUid,
                    revision = nextRev,
                    lastModifiedAction = AuditAction.RECONCILE.name,
                    lastModifiedSummary = summary,
                    auditTrailJson = LocalJsonCodec.encodeAuditTrail(updatedTrail),
                    updatedAtMillis = now
                )
            )
        }
    }

    suspend fun addTransaction(
        tx: FinancialTransaction,
        updateAccountBalance: Boolean = true
    ): Result<String> = runLocalCreate {
        require(tx.description.trim().isNotEmpty()) { "Description is required" }
        require(tx.amount > 0.0) { "Amount must be greater than zero" }
        require(tx.accountId.isNotBlank()) { "Account is required" }

        val now = System.currentTimeMillis()
        val txId = tx.id.ifBlank { newId("tx") }

        db.withTransaction {
            dao.upsertTransaction(tx.toEntity(id = txId, nowMillis = now))
            if (updateAccountBalance) {
                val delta = when (tx.resolvedType) {
                    TransactionType.INCOME -> tx.amount
                    TransactionType.EXPENSE, TransactionType.TRANSFER,
                    TransactionType.SAVINGS_CONTRIBUTION, TransactionType.DEBT_REPAYMENT -> -tx.amount
                }
                syncAccountBalance(
                    accountId = tx.accountId,
                    delta = delta,
                    reason = "${tx.resolvedType.label}: ${tx.description.trim()}",
                    nowMillis = now
                )
                val destId = tx.destinationAccountId
                val hasDest = !destId.isNullOrBlank() &&
                    destId != tx.accountId &&
                    (tx.resolvedType == TransactionType.TRANSFER || tx.resolvedType == TransactionType.SAVINGS_CONTRIBUTION)
                if (hasDest) {
                    syncAccountBalance(
                        accountId = destId!!,
                        delta = tx.amount,
                        reason = "Inbound ${tx.resolvedType.label.lowercase()}: ${tx.description.trim()}",
                        nowMillis = now
                    )
                }
            }
        }
        txId
    }

    suspend fun updateTransactionDetails(
        txId: String,
        description: String,
        category: String,
        notes: String?,
        recurring: Boolean,
        essential: Boolean
    ): Result<Unit> = runLocalOp {
        require(txId.isNotBlank()) { "Transaction ID required" }
        require(description.trim().isNotEmpty()) { "Description required" }
        val now = System.currentTimeMillis()
        db.withTransaction {
            val oldEntity = dao.getTransaction(txId) ?: return@withTransaction
            val oldTx = oldEntity.toModel()
            val nextRev = oldTx.revision.coerceAtLeast(1) + 1
            val summary = AuditTrailBuilder.describeTransactionEdit(
                old = oldTx,
                newDescription = description,
                newCategory = category,
                newNotes = notes,
                newRecurring = recurring,
                newEssential = essential
            )
            val updatedTrail = AuditTrailFactory.appendEntry(
                existing = oldTx.auditTrail,
                nextRevision = nextRev,
                action = AuditAction.UPDATE,
                actorUid = actorUid,
                actorLabel = actorLabel,
                summary = summary,
                nowMillis = now
            )
            dao.upsertTransaction(
                oldEntity.copy(
                    description = description.trim().take(160),
                    category = category.trim().take(40).ifBlank { "Other" },
                    notes = notes?.trim()?.take(300)?.ifBlank { null },
                    recurring = recurring,
                    essential = essential,
                    lastModifiedBy = actorUid,
                    revision = nextRev,
                    lastModifiedAction = AuditAction.UPDATE.name,
                    lastModifiedSummary = summary,
                    auditTrailJson = LocalJsonCodec.encodeAuditTrail(updatedTrail),
                    updatedAtMillis = now
                )
            )
        }
    }

    suspend fun deleteTransactionWithReversal(tx: FinancialTransaction): Result<Unit> = runLocalOp {
        require(tx.id.isNotBlank()) { "Transaction ID required" }
        val now = System.currentTimeMillis()
        db.withTransaction {
            dao.deleteTransaction(tx.id)
            if (tx.accountId.isNotBlank() && tx.amount > 0.0) {
                val reversalDelta = when (tx.resolvedType) {
                    TransactionType.INCOME -> -tx.amount
                    TransactionType.EXPENSE, TransactionType.TRANSFER,
                    TransactionType.SAVINGS_CONTRIBUTION, TransactionType.DEBT_REPAYMENT -> tx.amount
                }
                syncAccountBalance(
                    accountId = tx.accountId,
                    delta = reversalDelta,
                    reason = "Reversed deleted entry: ${tx.description}",
                    nowMillis = now
                )
            }
            val destId = tx.destinationAccountId
            val hasDest = !destId.isNullOrBlank() &&
                destId != tx.accountId &&
                tx.amount > 0.0 &&
                (tx.resolvedType == TransactionType.TRANSFER || tx.resolvedType == TransactionType.SAVINGS_CONTRIBUTION)
            if (hasDest) {
                syncAccountBalance(
                    accountId = destId!!,
                    delta = -tx.amount,
                    reason = "Reversed deleted transfer: ${tx.description}",
                    nowMillis = now
                )
            }
        }
    }

    suspend fun deleteDocument(subcollection: String, docId: String): Result<Unit> = runLocalOp {
        require(docId.isNotBlank()) { "Document ID required" }
        when (subcollection) {
            "accounts" -> dao.deleteAccount(docId)
            "transactions" -> dao.deleteTransaction(docId)
            "incomeSources" -> dao.deleteIncomeSource(docId)
            "budgets" -> dao.deleteBudget(docId)
            "savingsGoals" -> dao.deleteSavingsGoal(docId)
            "obligations" -> dao.deleteObligation(docId)
            "debts" -> dao.deleteDebt(docId)
            "simulations" -> dao.deleteSimulation(docId)
            "forecastSnapshots" -> dao.deleteForecastSnapshot(docId)
        }
    }

    suspend fun commitImportBatch(
        batchMeta: ImportBatch,
        approvedTransactions: List<FinancialTransaction>,
        targetAccountId: String
    ): Result<String> = runLocalCreate {
        require(targetAccountId.isNotBlank()) { "Target account is required" }
        val now = System.currentTimeMillis()
        val batchId = batchMeta.id.ifBlank { newId("batch") }

        val netDelta = approvedTransactions.sumOf { tx ->
            when (tx.resolvedType) {
                TransactionType.INCOME -> tx.amount
                TransactionType.EXPENSE, TransactionType.TRANSFER,
                TransactionType.SAVINGS_CONTRIBUTION, TransactionType.DEBT_REPAYMENT -> -tx.amount
            }
        }

        db.withTransaction {
            dao.upsertImportBatch(
                ImportBatchEntity(
                    id = batchId,
                    fileName = batchMeta.fileName.trim().take(120).ifBlank { "statement" },
                    sourceFormat = batchMeta.resolvedFormat.name,
                    totalRows = batchMeta.totalRows.coerceAtLeast(0),
                    approvedCount = batchMeta.approvedCount.coerceAtLeast(0),
                    skippedCount = batchMeta.skippedCount.coerceAtLeast(0),
                    duplicateCount = batchMeta.duplicateCount.coerceAtLeast(0),
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            if (kotlin.math.abs(netDelta) > 0.001) {
                syncAccountBalance(
                    accountId = targetAccountId,
                    delta = netDelta,
                    reason = "Imported ${approvedTransactions.size} row(s) (${batchMeta.fileName})",
                    nowMillis = now
                )
            }
            val entities = approvedTransactions.map { tx ->
                tx.copy(importBatchId = batchId).toEntity(id = newId("tx"), nowMillis = now)
            }
            dao.upsertTransactions(entities)
        }
        batchId
    }

    suspend fun addIncomeSource(source: IncomeSource): Result<String> = runLocalCreate {
        require(source.name.trim().isNotEmpty()) { "Income source name is required" }
        val id = source.id.ifBlank { newId("inc") }
        val now = System.currentTimeMillis()
        dao.upsertIncomeSource(source.toEntity(id, now))
        id
    }

    suspend fun updateIncomeSource(source: IncomeSource): Result<Unit> = runLocalOp {
        require(source.id.isNotBlank()) { "Income source ID required" }
        require(source.name.trim().isNotEmpty()) { "Income source name is required" }
        dao.upsertIncomeSource(source.toEntity(source.id, System.currentTimeMillis()))
    }

    suspend fun addBudget(budget: BudgetPlan): Result<String> = runLocalCreate {
        require(budget.limitAmount > 0.0) { "Budget limit must be positive" }
        val id = budget.id.ifBlank { newId("bud") }
        dao.upsertBudget(budget.toEntity(id, System.currentTimeMillis()))
        id
    }

    suspend fun updateBudget(budget: BudgetPlan): Result<Unit> = runLocalOp {
        require(budget.id.isNotBlank()) { "Budget ID required" }
        require(budget.limitAmount > 0.0) { "Budget limit must be positive" }
        val now = System.currentTimeMillis()
        db.withTransaction {
            val oldEntity = dao.getBudget(budget.id)
            val oldBudget = oldEntity?.toModel() ?: budget
            val nextRev = oldBudget.revision.coerceAtLeast(1) + 1
            val summary = AuditTrailBuilder.describeBudgetEdit(oldBudget, budget)
            val updatedTrail = AuditTrailFactory.appendEntry(
                existing = oldBudget.auditTrail,
                nextRevision = nextRev,
                action = AuditAction.UPDATE,
                actorUid = actorUid,
                actorLabel = actorLabel,
                summary = summary,
                nowMillis = now
            )
            dao.upsertBudget(
                budget.copy(
                    createdBy = oldBudget.createdBy.ifBlank { actorUid },
                    lastModifiedBy = actorUid,
                    revision = nextRev,
                    lastModifiedAction = AuditAction.UPDATE.name,
                    lastModifiedSummary = summary,
                    auditTrail = updatedTrail
                ).toEntity(budget.id, now, oldEntity?.createdAtMillis)
            )
        }
    }

    suspend fun addSavingsGoal(goal: SavingsGoal): Result<String> = runLocalCreate {
        require(goal.title.trim().isNotEmpty()) { "Goal title is required" }
        require(goal.targetAmount > 0.0) { "Target amount must be positive" }
        val id = goal.id.ifBlank { newId("goal") }
        dao.upsertSavingsGoal(goal.toEntity(id, System.currentTimeMillis()))
        id
    }

    suspend fun updateSavingsGoal(goal: SavingsGoal): Result<Unit> = runLocalOp {
        require(goal.id.isNotBlank()) { "Goal ID required" }
        require(goal.title.trim().isNotEmpty()) { "Goal title is required" }
        require(goal.targetAmount > 0.0) { "Target amount must be positive" }
        val existing = dao.getSavingsGoal(goal.id)
        dao.upsertSavingsGoal(
            goal.toEntity(
                id = goal.id,
                nowMillis = System.currentTimeMillis(),
                createdAtOverride = existing?.createdAtMillis
            )
        )
    }

    suspend fun toggleGoalReminder(goalId: String, enabled: Boolean): Result<Unit> = runLocalOp {
        val existing = dao.getSavingsGoal(goalId) ?: return@runLocalOp
        dao.upsertSavingsGoal(
            existing.copy(
                reminderEnabled = enabled,
                lastNotifiedTargetMillis = if (enabled) null else existing.lastNotifiedTargetMillis,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateGoalMilestonesAndReminder(
        goalId: String,
        milestones: List<GoalMilestone>,
        reminderEnabled: Boolean,
        reminderDaysBefore: Int,
        reminderHour: Int
    ): Result<Unit> = runLocalOp {
        val existing = dao.getSavingsGoal(goalId) ?: return@runLocalOp
        val sanitized = milestones
            .filter { it.targetAmount > 0.0 && it.deadlineMillis > 0L }
            .sortedWith(compareBy<GoalMilestone> { it.deadlineMillis }.thenBy { it.targetAmount })
            .mapIndexed { index, m ->
                m.copy(
                    id = m.id.ifBlank { newId("ms_$index") },
                    title = m.title.trim().ifBlank { "Milestone ${index + 1}" }.take(60)
                )
            }
        dao.upsertSavingsGoal(
            existing.copy(
                milestonesJson = LocalJsonCodec.encodeGoalMilestones(sanitized),
                reminderEnabled = reminderEnabled,
                reminderDaysBefore = reminderDaysBefore.coerceIn(0, 30),
                reminderHour = reminderHour.coerceIn(0, 23),
                lastNotifiedTargetMillis = if (reminderEnabled) null else existing.lastNotifiedTargetMillis,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun markGoalNotified(
        goalId: String,
        notifiedTargetMillis: Long
    ): Result<Unit> = runLocalOp {
        val existing = dao.getSavingsGoal(goalId) ?: return@runLocalOp
        dao.upsertSavingsGoal(
            existing.copy(
                lastNotifiedTargetMillis = notifiedTargetMillis,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun getAllSavingsGoalsOnce(): List<SavingsGoal> = withContext(Dispatchers.IO) {
        dao.getSavingsGoalsOnce().map { it.toModel() }
    }

    suspend fun contributeToGoal(
        goal: SavingsGoal,
        amount: Double,
        sourceAccountId: String,
        destinationAccountId: String?,
        currencyCode: String
    ): Result<Unit> = runLocalOp {
        require(goal.id.isNotBlank()) { "Goal ID required" }
        require(amount > 0.0) { "Contribution must be positive" }
        require(sourceAccountId.isNotBlank()) { "Source account is required" }

        val now = System.currentTimeMillis()
        val validDest = destinationAccountId?.takeIf { it.isNotBlank() && it != sourceAccountId }

        db.withTransaction {
            val liveGoal = dao.getSavingsGoal(goal.id) ?: goal.toEntity(goal.id, now)
            dao.upsertSavingsGoal(
                liveGoal.copy(
                    currentAmount = liveGoal.currentAmount + amount,
                    updatedAtMillis = now
                )
            )
            syncAccountBalance(sourceAccountId, -amount, "Goal top-up: ${goal.title}", nowMillis = now)
            if (validDest != null) {
                syncAccountBalance(validDest, amount, "Goal allocation: ${goal.title}", nowMillis = now)
            }
            val srcAcc = dao.getAccount(sourceAccountId)?.toModel()
            val txCurrency = srcAcc?.resolvedCurrency ?: currencyCode
            val txLocale = srcAcc?.resolvedLocaleTag ?: LocaleFormatter.defaultLocaleTagForCurrency(txCurrency)
            val tx = FinancialTransaction(
                dateMillis = now,
                description = "Goal Top-up: ${goal.title}",
                amount = amount,
                currency = txCurrency,
                localeTag = txLocale,
                txType = TransactionType.SAVINGS_CONTRIBUTION.name,
                category = "Savings",
                accountId = sourceAccountId,
                destinationAccountId = validDest,
                source = TransactionSource.MANUAL.name,
                notes = "Linked goal deposit",
                recurring = false,
                essential = false
            )
            dao.upsertTransaction(tx.toEntity(newId("tx"), now))
        }
    }

    suspend fun addObligation(obligation: UpcomingObligation): Result<String> = runLocalCreate {
        require(obligation.title.trim().isNotEmpty()) { "Obligation title is required" }
        val id = obligation.id.ifBlank { newId("ob") }
        dao.upsertObligation(obligation.toEntity(id, System.currentTimeMillis()))
        id
    }

    suspend fun updateObligation(obligation: UpcomingObligation): Result<Unit> = runLocalOp {
        require(obligation.id.isNotBlank()) { "Obligation ID required" }
        require(obligation.title.trim().isNotEmpty()) { "Obligation title is required" }
        require(obligation.amount > 0.0) { "Amount must be positive" }
        dao.upsertObligation(obligation.toEntity(obligation.id, System.currentTimeMillis()))
    }

    suspend fun toggleObligationPaid(obligationId: String, paid: Boolean): Result<Unit> = runLocalOp {
        val existing = dao.getObligation(obligationId) ?: return@runLocalOp
        dao.upsertObligation(existing.copy(paid = paid, updatedAtMillis = System.currentTimeMillis()))
    }

    suspend fun toggleObligationReminder(obligationId: String, enabled: Boolean): Result<Unit> = runLocalOp {
        val existing = dao.getObligation(obligationId) ?: return@runLocalOp
        dao.upsertObligation(
            existing.copy(
                reminderEnabled = enabled,
                lastNotifiedDueMillis = if (enabled) null else existing.lastNotifiedDueMillis,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun markObligationCalendarAdded(
        obligationId: String,
        addedAtMillis: Long = System.currentTimeMillis()
    ): Result<Unit> = runLocalOp {
        val existing = dao.getObligation(obligationId) ?: return@runLocalOp
        dao.upsertObligation(
            existing.copy(
                calendarAddedAtMillis = addedAtMillis,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun markObligationNotified(
        obligationId: String,
        notifiedDueMillis: Long
    ): Result<Unit> = runLocalOp {
        val existing = dao.getObligation(obligationId) ?: return@runLocalOp
        dao.upsertObligation(
            existing.copy(
                lastNotifiedDueMillis = notifiedDueMillis,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun getAllObligationsOnce(): List<UpcomingObligation> = withContext(Dispatchers.IO) {
        dao.getObligationsOnce().map { it.toModel() }
    }

    suspend fun settleObligationWithAccount(
        obligation: UpcomingObligation,
        accountId: String,
        paidAmount: Double,
        currencyCode: String,
        timezoneId: String
    ): Result<Long?> = runLocalCreateNullable {
        require(obligation.id.isNotBlank()) { "Obligation ID required" }
        require(accountId.isNotBlank()) { "Payment account is required" }
        require(paidAmount > 0.0) { "Payment amount must be positive" }

        val now = System.currentTimeMillis()
        val isRecurring = obligation.resolvedFrequency != ObligationFrequency.ONE_TIME
        val shouldAdvance = isRecurring && obligation.autoAdvanceOnPay
        val nextDueMillis = if (shouldAdvance) {
            LocaleFormatter.advanceDueDateMillis(obligation.dueDateMillis, obligation.resolvedFrequency, timezoneId)
        } else {
            obligation.dueDateMillis
        }

        val mappedCategory = when (obligation.resolvedType) {
            ObligationType.RENT -> "Housing"
            ObligationType.SCHOOL_FEES -> "Education"
            ObligationType.UTILITIES -> "Utilities"
            ObligationType.INSURANCE -> "Healthcare"
            ObligationType.SUBSCRIPTION -> "Communication"
            ObligationType.LOAN_REPAYMENT -> "Debt Repayments"
            ObligationType.OTHER -> "Other"
        }
        val mappedTxType = if (obligation.resolvedType == ObligationType.LOAN_REPAYMENT) {
            TransactionType.DEBT_REPAYMENT.name
        } else {
            TransactionType.EXPENSE.name
        }

        db.withTransaction {
            val liveOb = dao.getObligation(obligation.id) ?: obligation.toEntity(obligation.id, now)
            dao.upsertObligation(
                liveOb.copy(
                    paid = !shouldAdvance,
                    dueDateMillis = nextDueMillis,
                    accountId = accountId,
                    lastNotifiedDueMillis = if (shouldAdvance) null else liveOb.lastNotifiedDueMillis,
                    updatedAtMillis = now
                )
            )
            syncAccountBalance(
                accountId = accountId,
                delta = -paidAmount,
                reason = "Settled obligation: ${obligation.title}",
                action = AuditAction.SETTLEMENT,
                nowMillis = now
            )
            val srcAcc = dao.getAccount(accountId)?.toModel()
            val txCurrency = srcAcc?.resolvedCurrency ?: currencyCode
            val txLocale = srcAcc?.resolvedLocaleTag ?: LocaleFormatter.defaultLocaleTagForCurrency(txCurrency)
            val tx = FinancialTransaction(
                dateMillis = now,
                description = "Bill Paid: ${obligation.title}",
                amount = paidAmount,
                currency = txCurrency,
                localeTag = txLocale,
                txType = mappedTxType,
                category = mappedCategory,
                accountId = accountId,
                referenceNumber = obligation.payeeReference.trim().take(64).ifBlank { null },
                source = TransactionSource.MANUAL.name,
                notes = "Settled ${obligation.resolvedFrequency.label.lowercase()} bill",
                recurring = isRecurring,
                essential = obligation.essential
            )
            dao.upsertTransaction(tx.toEntity(newId("tx"), now))
        }

        if (shouldAdvance) nextDueMillis else null
    }

    suspend fun addDebt(debt: DebtAccount): Result<String> = runLocalCreate {
        require(debt.lender.trim().isNotEmpty()) { "Lender name is required" }
        require(debt.originalPrincipal > 0.0) { "Original principal must be positive" }
        val id = debt.id.ifBlank { newId("debt") }
        dao.upsertDebt(debt.toEntity(id, System.currentTimeMillis()))
        id
    }

    suspend fun updateDebt(debt: DebtAccount): Result<Unit> = runLocalOp {
        require(debt.id.isNotBlank()) { "Debt ID required" }
        require(debt.lender.trim().isNotEmpty()) { "Lender name is required" }
        val now = System.currentTimeMillis()
        val safeOutstanding = debt.outstandingPrincipal.coerceAtLeast(0.0)
        val status = if (safeOutstanding <= 0.01) DebtStatus.PAID_OFF.name else DebtStatus.ACTIVE.name
        db.withTransaction {
            val oldEntity = dao.getDebt(debt.id)
            val oldDebt = oldEntity?.toModel() ?: debt
            val nextRev = oldDebt.revision.coerceAtLeast(1) + 1
            val summary = AuditTrailBuilder.describeDebtEdit(oldDebt, debt, status)
            val updatedTrail = AuditTrailFactory.appendEntry(
                existing = oldDebt.auditTrail,
                nextRevision = nextRev,
                action = AuditAction.UPDATE,
                actorUid = actorUid,
                actorLabel = actorLabel,
                summary = summary,
                nowMillis = now
            )
            dao.upsertDebt(
                debt.copy(
                    outstandingPrincipal = safeOutstanding,
                    status = status,
                    createdBy = oldDebt.createdBy.ifBlank { actorUid },
                    lastModifiedBy = actorUid,
                    revision = nextRev,
                    lastModifiedAction = AuditAction.UPDATE.name,
                    lastModifiedSummary = summary,
                    auditTrail = updatedTrail
                ).toEntity(debt.id, now, oldEntity?.createdAtMillis)
            )
        }
    }

    suspend fun recordDebtPayment(
        debt: DebtAccount,
        paymentAmount: Double,
        accountId: String,
        currencyCode: String
    ): Result<Unit> = runLocalOp {
        require(debt.id.isNotBlank()) { "Debt ID required" }
        require(paymentAmount > 0.0) { "Payment must be positive" }
        require(accountId.isNotBlank()) { "Payment account is required" }

        val now = System.currentTimeMillis()
        db.withTransaction {
            val oldEntity = dao.getDebt(debt.id)
            val liveDebt = oldEntity?.toModel() ?: debt
            val srcAcc = dao.getAccount(accountId)?.toModel()
            val safeOutstanding = (liveDebt.outstandingPrincipal - paymentAmount).coerceAtLeast(0.0)
            val nextStatus = if (safeOutstanding <= 0.01) DebtStatus.PAID_OFF.name else DebtStatus.ACTIVE.name
            val debtCurrency = liveDebt.resolvedCurrency.ifBlank { currencyCode }
            val debtLocale = liveDebt.resolvedLocaleTag
            val nextRev = liveDebt.revision.coerceAtLeast(1) + 1

            val debtSummary = AuditTrailBuilder.describeDebtRepayment(
                paymentAmount = paymentAmount,
                newOutstanding = safeOutstanding,
                currency = debtCurrency,
                localeTag = debtLocale,
                accountName = srcAcc?.name.orEmpty()
            )
            val updatedTrail = AuditTrailFactory.appendEntry(
                existing = liveDebt.auditTrail,
                nextRevision = nextRev,
                action = AuditAction.REPAYMENT,
                actorUid = actorUid,
                actorLabel = actorLabel,
                summary = debtSummary,
                nowMillis = now
            )
            dao.upsertDebt(
                liveDebt.copy(
                    outstandingPrincipal = safeOutstanding,
                    status = nextStatus,
                    lastModifiedBy = actorUid,
                    revision = nextRev,
                    lastModifiedAction = AuditAction.REPAYMENT.name,
                    lastModifiedSummary = debtSummary,
                    auditTrail = updatedTrail
                ).toEntity(debt.id, now, oldEntity?.createdAtMillis)
            )

            syncAccountBalance(
                accountId = accountId,
                delta = -paymentAmount,
                reason = "Debt repayment: ${liveDebt.lender}",
                nowMillis = now
            )

            val txCurrency = srcAcc?.resolvedCurrency ?: debtCurrency
            val txLocale = srcAcc?.resolvedLocaleTag ?: debtLocale
            val tx = FinancialTransaction(
                dateMillis = now,
                description = "Loan Repayment: ${liveDebt.lender}",
                amount = paymentAmount,
                currency = txCurrency,
                localeTag = txLocale,
                txType = TransactionType.DEBT_REPAYMENT.name,
                category = "Debt Repayments",
                accountId = accountId,
                source = TransactionSource.MANUAL.name,
                notes = "Principal remaining: ${LocaleFormatter.formatMoney(safeOutstanding, debtCurrency, localeTag = debtLocale)}",
                recurring = true,
                essential = true
            )
            dao.upsertTransaction(tx.toEntity(newId("tx"), now))
        }
    }

    suspend fun saveSimulation(simulation: SavedSimulation): Result<String> = runLocalCreate {
        require(simulation.title.trim().isNotEmpty()) { "Scenario title is required" }
        val id = simulation.id.ifBlank { newId("sim") }
        val now = System.currentTimeMillis()
        dao.upsertSimulation(
            SavedSimulationEntity(
                id = id,
                title = simulation.title.trim().take(100),
                templateType = simulation.resolvedTemplate.name,
                assumptionsSummary = simulation.assumptionsSummary.trim().take(400),
                primaryAmount = simulation.primaryAmount,
                secondaryAmount = simulation.secondaryAmount,
                durationMonths = simulation.durationMonths.coerceIn(0, 480),
                ratePct = simulation.ratePct.coerceAtLeast(0.0),
                cashImpact = simulation.cashImpact,
                monthlySurplusDelta = simulation.monthlySurplusDelta,
                newRunwayMonths = simulation.newRunwayMonths,
                verdict = simulation.resolvedVerdict.name,
                aiExplanation = simulation.aiExplanation?.trim()?.take(2500)?.ifBlank { null },
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
        id
    }

    suspend fun saveForecastSnapshot(snapshot: ForecastSnapshot): Result<String> = runLocalCreate {
        val id = snapshot.id.ifBlank { newId("snap") }
        val now = System.currentTimeMillis()
        dao.upsertForecastSnapshot(
            ForecastSnapshotEntity(
                id = id,
                horizonDays = snapshot.horizonDays.coerceIn(1, 730),
                baselineCash = snapshot.baselineCash,
                projectedEndingCash = snapshot.projectedEndingCash,
                projectedIncome = snapshot.projectedIncome,
                projectedExpenses = snapshot.projectedExpenses,
                scenarioMode = snapshot.resolvedMode.name,
                targetDateMillis = snapshot.targetDateMillis.coerceAtLeast(1L),
                assumptionsNote = snapshot.assumptionsNote?.trim()?.take(300)?.ifBlank { null },
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
        id
    }

    suspend fun seedKenyanSampleWorkspace(): Result<Unit> = runLocalOp {
        val now = System.currentTimeMillis()
        val bundle = SampleWorkspaceFactory.build(now)
        db.withTransaction {
            dao.upsertAccounts(bundle.accounts.map { (id, acc) -> acc.toEntity(id, now) })
            dao.upsertTransactions(bundle.transactions.map { it.toEntity(newId("sample_tx"), now) })
            dao.upsertIncomeSources(bundle.incomeSources.map { it.toEntity(newId("sample_inc"), now) })
            dao.upsertBudgets(bundle.budgets.map { it.toEntity(newId("sample_bud"), now) })
            dao.upsertSavingsGoals(bundle.savingsGoals.map { it.toEntity(newId("sample_goal"), now) })
            dao.upsertObligations(bundle.obligations.map { it.toEntity(newId("sample_ob"), now) })
            dao.upsertDebts(bundle.debts.map { it.toEntity(newId("sample_debt"), now) })
            val profile = dao.getProfile(actorUid)
            if (profile != null) {
                dao.upsertProfile(
                    profile.copy(
                        sampleDataActive = true,
                        onboardingDone = true,
                        updatedAtMillis = now
                    )
                )
            }
        }
    }

    suspend fun clearSampleWorkspace(): Result<Unit> = runLocalOp {
        val now = System.currentTimeMillis()
        db.withTransaction {
            dao.deleteSampleAccounts()
            dao.deleteSampleTransactions()
            dao.deleteSampleIncomeSources()
            dao.deleteSampleBudgets()
            dao.deleteSampleSavingsGoals()
            dao.deleteSampleObligations()
            dao.deleteSampleDebts()
            val profile = dao.getProfile(actorUid)
            if (profile != null) {
                dao.upsertProfile(profile.copy(sampleDataActive = false, updatedAtMillis = now))
            }
        }
    }

    private suspend fun syncAccountBalance(
        accountId: String,
        delta: Double,
        reason: String,
        action: AuditAction = AuditAction.BALANCE_SYNC,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val accEntity = dao.getAccount(accountId) ?: return
        val oldAcc = accEntity.toModel()
        val newBalance = oldAcc.balance + delta
        val nextRev = oldAcc.revision.coerceAtLeast(1) + 1
        val summary = AuditTrailBuilder.describeBalanceSync(
            reason = reason,
            delta = delta,
            newBalance = newBalance,
            currency = oldAcc.resolvedCurrency,
            localeTag = oldAcc.resolvedLocaleTag
        )
        val updatedTrail = AuditTrailFactory.appendEntry(
            existing = oldAcc.auditTrail,
            nextRevision = nextRev,
            action = action,
            actorUid = actorUid,
            actorLabel = actorLabel,
            summary = summary,
            nowMillis = nowMillis
        )
        dao.upsertAccount(
            accEntity.copy(
                balance = newBalance,
                lastModifiedBy = actorUid,
                revision = nextRev,
                lastModifiedAction = action.name,
                lastModifiedSummary = summary,
                auditTrailJson = LocalJsonCodec.encodeAuditTrail(updatedTrail),
                updatedAtMillis = nowMillis
            )
        )
    }

    private suspend fun runLocalOp(block: suspend () -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            block()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun runLocalCreate(block: suspend () -> String): Result<String> = withContext(Dispatchers.IO) {
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun <T> runLocalCreateNullable(block: suspend () -> T): Result<T> = withContext(Dispatchers.IO) {
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun FinancialAccount.toEntity(
        id: String,
        nowMillis: Long,
        createdAtOverride: Long? = null
    ): FinancialAccountEntity {
        val safeCurrency = resolvedCurrency
        val safeLocale = resolvedLocaleTag
        val safeRev = revision.coerceAtLeast(1)
        val defaultSummary = "Created ${resolvedType.label} account ($safeCurrency) with balance ${LocaleFormatter.formatMoney(balance, safeCurrency, localeTag = safeLocale)}"
        val (summaryText, trail) = AuditTrailFactory.initialTrail(
            existing = auditTrail,
            existingSummary = lastModifiedSummary,
            actorUid = createdBy.ifBlank { actorUid },
            actorLabel = actorLabel,
            defaultSummary = defaultSummary,
            nowMillis = nowMillis,
            revision = safeRev
        )
        return FinancialAccountEntity(
            id = id,
            name = name.trim().take(60),
            accountType = resolvedType.name,
            institution = institution.trim().take(60),
            balance = balance,
            currency = safeCurrency,
            localeTag = safeLocale,
            reconciledAtMillis = reconciledAtMillis.coerceAtLeast(0L),
            includeInAvailableCash = includeInAvailableCash,
            sampleRecord = sampleRecord,
            createdBy = createdBy.ifBlank { actorUid },
            lastModifiedBy = lastModifiedBy.ifBlank { actorUid },
            revision = safeRev,
            lastModifiedAction = resolvedLastAction.name,
            lastModifiedSummary = summaryText,
            auditTrailJson = LocalJsonCodec.encodeAuditTrail(trail),
            createdAtMillis = createdAtOverride ?: nowMillis,
            updatedAtMillis = nowMillis
        )
    }

    private fun FinancialTransaction.toEntity(id: String, nowMillis: Long): FinancialTransactionEntity {
        val safeCurrency = resolvedCurrency
        val safeLocale = resolvedLocaleTag
        val safeRev = revision.coerceAtLeast(1)
        val defaultSummary = "${resolvedSource.label} ${resolvedType.label.lowercase()}: ${LocaleFormatter.formatMoney(amount.coerceAtLeast(0.01), safeCurrency, localeTag = safeLocale)} (${category.trim().ifBlank { "Other" }})"
        val (summaryText, trail) = AuditTrailFactory.initialTrail(
            existing = auditTrail,
            existingSummary = lastModifiedSummary,
            actorUid = createdBy.ifBlank { actorUid },
            actorLabel = actorLabel,
            defaultSummary = defaultSummary,
            nowMillis = nowMillis,
            revision = safeRev
        )
        return FinancialTransactionEntity(
            id = id,
            dateMillis = dateMillis.coerceAtLeast(1L),
            description = description.trim().take(160),
            amount = amount.coerceAtLeast(0.01),
            currency = safeCurrency,
            localeTag = safeLocale,
            txType = resolvedType.name,
            category = category.trim().take(40).ifBlank { "Other" },
            accountId = accountId.trim().take(128),
            destinationAccountId = destinationAccountId?.trim()?.take(128)?.ifBlank { null },
            referenceNumber = referenceNumber?.trim()?.take(64)?.ifBlank { null },
            source = resolvedSource.name,
            notes = notes?.trim()?.take(300)?.ifBlank { null },
            importBatchId = importBatchId?.trim()?.take(128)?.ifBlank { null },
            rawLine = rawLine?.trim()?.take(500)?.ifBlank { null },
            recurring = recurring,
            essential = essential,
            sampleRecord = sampleRecord,
            createdBy = createdBy.ifBlank { actorUid },
            lastModifiedBy = lastModifiedBy.ifBlank { actorUid },
            revision = safeRev,
            lastModifiedAction = resolvedLastAction.name,
            lastModifiedSummary = summaryText,
            auditTrailJson = LocalJsonCodec.encodeAuditTrail(trail),
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        )
    }

    private fun IncomeSource.toEntity(id: String, nowMillis: Long): IncomeSourceEntity =
        IncomeSourceEntity(
            id = id,
            name = name.trim().take(80),
            incomeCategory = resolvedCategory.name,
            expectedAmount = expectedAmount.coerceAtLeast(0.0),
            frequency = resolvedFrequency.name,
            accountId = accountId.trim().take(128),
            recurring = recurring,
            active = active,
            sampleRecord = sampleRecord,
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        )

    private fun BudgetPlan.toEntity(
        id: String,
        nowMillis: Long,
        createdAtOverride: Long? = null
    ): BudgetPlanEntity {
        val safeCurrency = resolvedCurrency
        val safeLocale = resolvedLocaleTag
        val safeRev = revision.coerceAtLeast(1)
        val defaultSummary = "Created ${resolvedPeriod.label} budget for ${category.trim()}: ${LocaleFormatter.formatMoney(limitAmount.coerceAtLeast(1.0), safeCurrency, localeTag = safeLocale)}"
        val (summaryText, trail) = AuditTrailFactory.initialTrail(
            existing = auditTrail,
            existingSummary = lastModifiedSummary,
            actorUid = createdBy.ifBlank { actorUid },
            actorLabel = actorLabel,
            defaultSummary = defaultSummary,
            nowMillis = nowMillis,
            revision = safeRev
        )
        return BudgetPlanEntity(
            id = id,
            category = category.trim().take(40),
            limitAmount = limitAmount.coerceAtLeast(1.0),
            currency = safeCurrency,
            localeTag = safeLocale,
            periodType = resolvedPeriod.name,
            alertThresholdPct = alertThresholdPct.coerceIn(10, 100),
            essential = essential,
            sampleRecord = sampleRecord,
            createdBy = createdBy.ifBlank { actorUid },
            lastModifiedBy = lastModifiedBy.ifBlank { actorUid },
            revision = safeRev,
            lastModifiedAction = resolvedLastAction.name,
            lastModifiedSummary = summaryText,
            auditTrailJson = LocalJsonCodec.encodeAuditTrail(trail),
            createdAtMillis = createdAtOverride ?: nowMillis,
            updatedAtMillis = nowMillis
        )
    }

    private fun SavingsGoal.toEntity(
        id: String,
        nowMillis: Long,
        createdAtOverride: Long? = null
    ): SavingsGoalEntity =
        SavingsGoalEntity(
            id = id,
            title = title.trim().take(80),
            goalType = resolvedType.name,
            targetAmount = targetAmount.coerceAtLeast(1.0),
            currentAmount = currentAmount.coerceAtLeast(0.0),
            targetDateMillis = targetDateMillis.coerceAtLeast(1L),
            frequency = resolvedFrequency.name,
            plannedContribution = plannedContribution.coerceAtLeast(0.0),
            emergencyFund = emergencyFund,
            milestonesJson = LocalJsonCodec.encodeGoalMilestones(
                milestones
                    .filter { it.targetAmount > 0.0 && it.deadlineMillis > 0L }
                    .sortedWith(compareBy<GoalMilestone> { it.deadlineMillis }.thenBy { it.targetAmount })
            ),
            reminderEnabled = reminderEnabled,
            reminderDaysBefore = reminderDaysBefore.coerceIn(0, 30),
            reminderHour = reminderHour.coerceIn(0, 23),
            lastNotifiedTargetMillis = lastNotifiedTargetMillis,
            sampleRecord = sampleRecord,
            createdAtMillis = createdAtOverride ?: createdAt ?: nowMillis,
            updatedAtMillis = nowMillis
        )

    private fun UpcomingObligation.toEntity(id: String, nowMillis: Long): UpcomingObligationEntity =
        UpcomingObligationEntity(
            id = id,
            title = title.trim().take(80),
            obligationType = resolvedType.name,
            amount = amount.coerceAtLeast(1.0),
            dueDateMillis = dueDateMillis.coerceAtLeast(1L),
            frequency = resolvedFrequency.name,
            essential = essential,
            paid = paid,
            accountId = accountId.trim().take(128),
            payeeReference = payeeReference.trim().take(80),
            reminderEnabled = reminderEnabled,
            reminderDaysBefore = reminderDaysBefore.coerceIn(0, 30),
            reminderHour = reminderHour.coerceIn(0, 23),
            autoAdvanceOnPay = autoAdvanceOnPay,
            calendarAddedAtMillis = calendarAddedAtMillis,
            lastNotifiedDueMillis = lastNotifiedDueMillis,
            sampleRecord = sampleRecord,
            createdAtMillis = createdAt ?: nowMillis,
            updatedAtMillis = nowMillis
        )

    private fun DebtAccount.toEntity(
        id: String,
        nowMillis: Long,
        createdAtOverride: Long? = null
    ): DebtAccountEntity {
        val safeCurrency = resolvedCurrency
        val safeLocale = resolvedLocaleTag
        val safeRev = revision.coerceAtLeast(1)
        val defaultSummary = "Added ${resolvedType.label} (${lender.trim()}): ${LocaleFormatter.formatMoney(originalPrincipal.coerceAtLeast(1.0), safeCurrency, localeTag = safeLocale)} @ ${annualInterestRate}% p.a."
        val (summaryText, trail) = AuditTrailFactory.initialTrail(
            existing = auditTrail,
            existingSummary = lastModifiedSummary,
            actorUid = createdBy.ifBlank { actorUid },
            actorLabel = actorLabel,
            defaultSummary = defaultSummary,
            nowMillis = nowMillis,
            revision = safeRev
        )
        return DebtAccountEntity(
            id = id,
            lender = lender.trim().take(80),
            debtType = resolvedType.name,
            originalPrincipal = originalPrincipal.coerceAtLeast(1.0),
            outstandingPrincipal = outstandingPrincipal.coerceAtLeast(0.0),
            currency = safeCurrency,
            localeTag = safeLocale,
            annualInterestRate = annualInterestRate.coerceIn(0.0, 500.0),
            interestMethod = resolvedMethod.name,
            repaymentFrequency = resolvedFrequency.name,
            repaymentAmount = repaymentAmount.coerceAtLeast(0.0),
            feesAmount = feesAmount.coerceAtLeast(0.0),
            startDateMillis = startDateMillis.coerceAtLeast(1L),
            dueDateMillis = dueDateMillis.coerceAtLeast(1L),
            durationMonths = durationMonths.coerceIn(1, 480),
            verifiedTerms = verifiedTerms,
            status = resolvedStatus.name,
            sampleRecord = sampleRecord,
            createdBy = createdBy.ifBlank { actorUid },
            lastModifiedBy = lastModifiedBy.ifBlank { actorUid },
            revision = safeRev,
            lastModifiedAction = resolvedLastAction.name,
            lastModifiedSummary = summaryText,
            auditTrailJson = LocalJsonCodec.encodeAuditTrail(trail),
            createdAtMillis = createdAtOverride ?: nowMillis,
            updatedAtMillis = nowMillis
        )
    }

    companion object {
        const val LOCAL_USER_ID = "local_member"
    }
}
