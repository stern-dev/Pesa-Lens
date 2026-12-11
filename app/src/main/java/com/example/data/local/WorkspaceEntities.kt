package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.AuditAction
import com.example.data.model.AuditTrailEntry
import com.example.data.model.BudgetPlan
import com.example.data.model.DebtAccount
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.ForecastSnapshot
import com.example.data.model.GoalMilestone
import com.example.data.model.ImportBatch
import com.example.data.model.IncomeSource
import com.example.data.model.SavedSimulation
import com.example.data.model.SavingsGoal
import com.example.data.model.UpcomingObligation
import com.example.data.model.UserProfile
import org.json.JSONArray
import org.json.JSONObject

object LocalJsonCodec {
    fun encodeStringList(items: List<String>): String {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        return arr.toString()
    }

    fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i)
                    if (value.isNotBlank()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeAuditTrail(entries: List<AuditTrailEntry>): String {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("entryId", e.entryId)
                    put("action", e.action)
                    put("actorUid", e.actorUid)
                    put("actorLabel", e.actorLabel)
                    put("summary", e.summary)
                    put("timestampMillis", e.timestampMillis)
                    put("revision", e.revision)
                }
            )
        }
        return arr.toString()
    }

    fun decodeAuditTrail(raw: String?): List<AuditTrailEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        AuditTrailEntry(
                            entryId = obj.optString("entryId"),
                            action = obj.optString("action", AuditAction.UPDATE.name),
                            actorUid = obj.optString("actorUid"),
                            actorLabel = obj.optString("actorLabel"),
                            summary = obj.optString("summary"),
                            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                            revision = obj.optInt("revision", 1)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeGoalMilestones(milestones: List<GoalMilestone>): String {
        val arr = JSONArray()
        milestones.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("title", m.title)
                    put("targetAmount", m.targetAmount)
                    put("deadlineMillis", m.deadlineMillis)
                }
            )
        }
        return arr.toString()
    }

    fun decodeGoalMilestones(raw: String?): List<GoalMilestone> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val target = obj.optDouble("targetAmount", 0.0)
                    val deadline = obj.optLong("deadlineMillis", 0L)
                    if (target > 0.0 && deadline > 0L) {
                        add(
                            GoalMilestone(
                                id = obj.optString("id"),
                                title = obj.optString("title"),
                                targetAmount = target,
                                deadlineMillis = deadline
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}

@Entity(tableName = "user_profiles")
data class UserProfileEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val displayName: String,
    val currencyCode: String,
    val countryCode: String,
    val timezoneId: String,
    val dateFormatPattern: String,
    val onboardingDone: Boolean,
    val sampleDataActive: Boolean,
    val healthWeightsVersion: Int,
    val weightCashFlow: Int,
    val weightSavings: Int,
    val weightDebt: Int,
    val weightSpending: Int,
    val weightObligations: Int,
    val weightProgress: Int,
    val customCategoriesJson: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toModel(): UserProfile = UserProfile(
        id = id,
        userId = userId,
        displayName = displayName,
        currencyCode = currencyCode,
        countryCode = countryCode,
        timezoneId = timezoneId,
        dateFormatPattern = dateFormatPattern,
        onboardingDone = onboardingDone,
        sampleDataActive = sampleDataActive,
        healthWeightsVersion = healthWeightsVersion,
        weightCashFlow = weightCashFlow,
        weightSavings = weightSavings,
        weightDebt = weightDebt,
        weightSpending = weightSpending,
        weightObligations = weightObligations,
        weightProgress = weightProgress,
        customCategories = LocalJsonCodec.decodeStringList(customCategoriesJson),
        createdAt = createdAtMillis,
        updatedAt = updatedAtMillis
    )
}

@Entity(tableName = "financial_accounts")
data class FinancialAccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val accountType: String,
    val institution: String,
    val balance: Double,
    val currency: String,
    val localeTag: String,
    val reconciledAtMillis: Long,
    val includeInAvailableCash: Boolean,
    val sampleRecord: Boolean,
    val createdBy: String,
    val lastModifiedBy: String,
    val revision: Int,
    val lastModifiedAction: String,
    val lastModifiedSummary: String,
    val auditTrailJson: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toModel(): FinancialAccount = FinancialAccount(
        id = id,
        name = name,
        accountType = accountType,
        institution = institution,
        balance = balance,
        currency = currency,
        localeTag = localeTag,
        reconciledAtMillis = reconciledAtMillis,
        includeInAvailableCash = includeInAvailableCash,
        sampleRecord = sampleRecord,
        createdBy = createdBy,
        lastModifiedBy = lastModifiedBy,
        revision = revision,
        lastModifiedAction = lastModifiedAction,
        lastModifiedSummary = lastModifiedSummary,
        auditTrail = LocalJsonCodec.decodeAuditTrail(auditTrailJson),
        createdAt = createdAtMillis,
        updatedAt = updatedAtMillis
    )
}

@Entity(tableName = "financial_transactions")
data class FinancialTransactionEntity(
    @PrimaryKey val id: String,
    val dateMillis: Long,
    val description: String,
    val amount: Double,
    val currency: String,
    val localeTag: String,
    val txType: String,
    val category: String,
    val accountId: String,
    val destinationAccountId: String?,
    val referenceNumber: String?,
    val source: String,
    val notes: String?,
    val importBatchId: String?,
    val rawLine: String?,
    val recurring: Boolean,
    val essential: Boolean,
    val sampleRecord: Boolean,
    val createdBy: String,
    val lastModifiedBy: String,
    val revision: Int,
    val lastModifiedAction: String,
    val lastModifiedSummary: String,
    val auditTrailJson: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toModel(): FinancialTransaction = FinancialTransaction(
        id = id,
        dateMillis = dateMillis,
        description = description,
        amount = amount,
        currency = currency,
        localeTag = localeTag,
        txType = txType,
        category = category,
        accountId = accountId,
        destinationAccountId = destinationAccountId,
        referenceNumber = referenceNumber,
        source = source,
        notes = notes,
        importBatchId = importBatchId,
        rawLine = rawLine,
        recurring = recurring,
        essential = essential,
        sampleRecord = sampleRecord,
        createdBy = createdBy,
        lastModifiedBy = lastModifiedBy,
        revision = revision,
        lastModifiedAction = lastModifiedAction,
        lastModifiedSummary = lastModifiedSummary,
        auditTrail = LocalJsonCodec.decodeAuditTrail(auditTrailJson),
        createdAt = createdAtMillis,
        updatedAt = updatedAtMillis
    )
}

@Entity(tableName = "import_batches")
data class ImportBatchEntity(
    @PrimaryKey val id: String,
    val fileName: String,
    val sourceFormat: String,
    val totalRows: Int,
    val approvedCount: Int,
    val skippedCount: Int,
    val duplicateCount: Int,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toModel(): ImportBatch = ImportBatch(
        id = id,
        fileName = fileName,
        sourceFormat = sourceFormat,
        totalRows = totalRows,
        approvedCount = approvedCount,
        skippedCount = skippedCount,
        duplicateCount = duplicateCount,
        createdAt = createdAtMillis,
        updatedAt = updatedAtMillis
    )
}

@Entity(tableName = "income_sources")
data class IncomeSourceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val incomeCategory: String,
    val expectedAmount: Double,
    val frequency: String,
    val accountId: String,
    val recurring: Boolean,
    val active: Boolean,
    val sampleRecord: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toModel(): IncomeSource = IncomeSource(
        id = id,
        name = name,
        incomeCategory = incomeCategory,
        expectedAmount = expectedAmount,
        frequency = frequency,
        accountId = accountId,
        recurring = recurring,
        active = active,
        sampleRecord = sampleRecord,
        createdAt = createdAtMillis,
        updatedAt = updatedAtMillis
    )
}

@Entity(tableName = "budget_plans")
data class BudgetPlanEntity(
    @PrimaryKey val id: String,
    val category: String,
    val limitAmount: Double,
    val currency: String,
    val localeTag: String,
    val periodType: String,
    val alertThresholdPct: Int,
    val essential: Boolean,
    val sampleRecord: Boolean,
    val createdBy: String,
    val lastModifiedBy: String,
    val revision: Int,
    val lastModifiedAction: String,
    val lastModifiedSummary: String,
    val auditTrailJson: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toModel(): BudgetPlan = BudgetPlan(
        id = id,
        category = category,
        limitAmount = limitAmount,
        currency = currency,
        localeTag = localeTag,
        periodType = periodType,
        alertThresholdPct = alertThresholdPct,
        essential = essential,
        sampleRecord = sampleRecord,
        createdBy = createdBy,
        lastModifiedBy = lastModifiedBy,
        revision = revision,
        lastModifiedAction = lastModifiedAction,
        lastModifiedSummary = lastModifiedSummary,
        auditTrail = LocalJsonCodec.decodeAuditTrail(auditTrailJson),
        createdAt = createdAtMillis,
        updatedAt = updatedAtMillis
    )
}

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey val id: String,
    val title: String,
    val goalType: String,
    val targetAmount: Double,
    val currentAmount: Double,
    val targetDateMillis: Long,
    val frequency: String,
    val plannedContribution: Double,
    val emergencyFund: Boolean,
    val milestonesJson: String = "[]",
    val reminderEnabled: Boolean = false,
    val reminderDaysBefore: Int = 3,
    val reminderHour: Int = 9,
    val lastNotifiedTargetMillis: Long? = null,
    val sampleRecord: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toModel(): SavingsGoal = SavingsGoal(
        id = id,
        title = title,
        goalType = goalType,
        targetAmount = targetAmount,
        currentAmount = currentAmount,
        targetDateMillis = targetDateMillis,
        frequency = frequency,
        plannedContribution = plannedContribution,
        emergencyFund = emergencyFund,
        milestones = LocalJsonCodec.decodeGoalMilestones(milestonesJson),
        reminderEnabled = reminderEnabled,
        reminderDaysBefore = reminderDaysBefore,
        reminderHour = reminderHour,
        lastNotifiedTargetMillis = lastNotifiedTargetMillis,
        sampleRecord = sampleRecord,
        createdAt = createdAtMillis,
        updatedAt = updatedAtMillis
    )
}

@Entity(tableName = "upcoming_obligations")
data class UpcomingObligationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val obligationType: String,
    val amount: Double,
    val dueDateMillis: Long,
    val frequency: String,
    val essential: Boolean,
    val paid: Boolean,
    val accountId: String,
    val payeeReference: String = "",
    val reminderEnabled: Boolean = true,
    val reminderDaysBefore: Int = 3,
    val reminderHour: Int = 9,
    val autoAdvanceOnPay: Boolean = true,
    val calendarAddedAtMillis: Long? = null,
    val lastNotifiedDueMillis: Long? = null,
    val sampleRecord: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toModel(): UpcomingObligation = UpcomingObligation(
        id = id,
        title = title,
        obligationType = obligationType,
        amount = amount,
        dueDateMillis = dueDateMillis,
        frequency = frequency,
        essential = essential,
        paid = paid,
        accountId = accountId,
        payeeReference = payeeReference,
        reminderEnabled = reminderEnabled,
        reminderDaysBefore = reminderDaysBefore,
        reminderHour = reminderHour,
        autoAdvanceOnPay = autoAdvanceOnPay,
        calendarAddedAtMillis = calendarAddedAtMillis,
        lastNotifiedDueMillis = lastNotifiedDueMillis,
        sampleRecord = sampleRecord,
        createdAt = createdAtMillis,
        updatedAt = updatedAtMillis
    )
}

@Entity(tableName = "debt_accounts")
data class DebtAccountEntity(
    @PrimaryKey val id: String,
    val lender: String,
    val debtType: String,
    val originalPrincipal: Double,
    val outstandingPrincipal: Double,
    val currency: String,
    val localeTag: String,
    val annualInterestRate: Double,
    val interestMethod: String,
    val repaymentFrequency: String,
    val repaymentAmount: Double,
    val feesAmount: Double,
    val startDateMillis: Long,
    val dueDateMillis: Long,
    val durationMonths: Int,
    val verifiedTerms: Boolean,
    val status: String,
    val sampleRecord: Boolean,
    val createdBy: String,
    val lastModifiedBy: String,
    val revision: Int,
    val lastModifiedAction: String,
    val lastModifiedSummary: String,
    val auditTrailJson: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toModel(): DebtAccount = DebtAccount(
        id = id,
        lender = lender,
        debtType = debtType,
        originalPrincipal = originalPrincipal,
        outstandingPrincipal = outstandingPrincipal,
        currency = currency,
        localeTag = localeTag,
        annualInterestRate = annualInterestRate,
        interestMethod = interestMethod,
        repaymentFrequency = repaymentFrequency,
        repaymentAmount = repaymentAmount,
        feesAmount = feesAmount,
        startDateMillis = startDateMillis,
        dueDateMillis = dueDateMillis,
        durationMonths = durationMonths,
        verifiedTerms = verifiedTerms,
        status = status,
        sampleRecord = sampleRecord,
        createdBy = createdBy,
        lastModifiedBy = lastModifiedBy,
        revision = revision,
        lastModifiedAction = lastModifiedAction,
        lastModifiedSummary = lastModifiedSummary,
        auditTrail = LocalJsonCodec.decodeAuditTrail(auditTrailJson),
        createdAt = createdAtMillis,
        updatedAt = updatedAtMillis
    )
}

@Entity(tableName = "saved_simulations")
data class SavedSimulationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val templateType: String,
    val assumptionsSummary: String,
    val primaryAmount: Double,
    val secondaryAmount: Double,
    val durationMonths: Int,
    val ratePct: Double,
    val cashImpact: Double,
    val monthlySurplusDelta: Double,
    val newRunwayMonths: Double,
    val verdict: String,
    val aiExplanation: String?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toModel(): SavedSimulation = SavedSimulation(
        id = id,
        title = title,
        templateType = templateType,
        assumptionsSummary = assumptionsSummary,
        primaryAmount = primaryAmount,
        secondaryAmount = secondaryAmount,
        durationMonths = durationMonths,
        ratePct = ratePct,
        cashImpact = cashImpact,
        monthlySurplusDelta = monthlySurplusDelta,
        newRunwayMonths = newRunwayMonths,
        verdict = verdict,
        aiExplanation = aiExplanation,
        createdAt = createdAtMillis,
        updatedAt = updatedAtMillis
    )
}

@Entity(tableName = "forecast_snapshots")
data class ForecastSnapshotEntity(
    @PrimaryKey val id: String,
    val horizonDays: Int,
    val baselineCash: Double,
    val projectedEndingCash: Double,
    val projectedIncome: Double,
    val projectedExpenses: Double,
    val scenarioMode: String,
    val targetDateMillis: Long,
    val assumptionsNote: String?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toModel(): ForecastSnapshot = ForecastSnapshot(
        id = id,
        horizonDays = horizonDays,
        baselineCash = baselineCash,
        projectedEndingCash = projectedEndingCash,
        projectedIncome = projectedIncome,
        projectedExpenses = projectedExpenses,
        scenarioMode = scenarioMode,
        targetDateMillis = targetDateMillis,
        assumptionsNote = assumptionsNote,
        createdAt = createdAtMillis,
        updatedAt = updatedAtMillis
    )
}
