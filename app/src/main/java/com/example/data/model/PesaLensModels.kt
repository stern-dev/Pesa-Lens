package com.example.data.model

import androidx.annotation.Keep
import com.example.domain.engine.LocaleFormatter
import java.util.Locale

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T {
    if (raw.isNullOrBlank()) return default
    return enumValues<T>().firstOrNull { it.name == raw } ?: default
}

enum class AuditAction(val label: String) {
    CREATE("Created"),
    UPDATE("Edited"),
    RECONCILE("Reconciled"),
    REPAYMENT("Repayment"),
    SETTLEMENT("Bill Paid"),
    BALANCE_SYNC("Balance Sync")
}

@Keep
data class AuditTrailEntry(
    val entryId: String = "",
    val action: String = AuditAction.UPDATE.name,
    val actorUid: String = "",
    val actorLabel: String = "",
    val summary: String = "",
    val timestampMillis: Long = System.currentTimeMillis(),
    val revision: Int = 1
) {
    val resolvedAction: AuditAction get() = safeEnum(action, AuditAction.UPDATE)

    fun toMap(): Map<String, Any> = mapOf(
        "entryId" to entryId.trim().take(64).ifBlank { "rev_$revision" },
        "action" to resolvedAction.name,
        "actorUid" to actorUid.trim().take(128),
        "actorLabel" to actorLabel.trim().take(80).ifBlank { "Member" },
        "summary" to summary.trim().take(240).ifBlank { resolvedAction.label },
        "timestampMillis" to timestampMillis.coerceAtLeast(1L),
        "revision" to revision.coerceAtLeast(1)
    )
}

object AuditTrailFactory {
    const val MAX_AUDIT_ENTRIES: Int = 25

    fun normalizeCurrency(raw: String?): String {
        val cleaned = raw.orEmpty().trim().uppercase(Locale.US).filter { it.isLetter() }.take(5)
        return if (cleaned.length in 3..5) cleaned else "KES"
    }

    fun normalizeLocaleTag(raw: String?, currencyCode: String): String {
        val trimmed = raw.orEmpty().trim().take(20)
        val valid = trimmed.matches(Regex("^[a-zA-Z]{2,3}(-[a-zA-Z0-9]{2,8})*$"))
        return if (valid) trimmed else LocaleFormatter.defaultLocaleTagForCurrency(currencyCode)
    }

    fun initialTrail(
        existing: List<AuditTrailEntry>,
        existingSummary: String,
        actorUid: String,
        actorLabel: String,
        defaultSummary: String,
        nowMillis: Long,
        revision: Int
    ): Pair<String, List<AuditTrailEntry>> {
        val safeRev = revision.coerceAtLeast(1)
        val safeSummary = existingSummary.trim().ifBlank { defaultSummary }.take(240)
        if (existing.isNotEmpty()) {
            return safeSummary to existing.takeLast(MAX_AUDIT_ENTRIES)
        }
        val entry = AuditTrailEntry(
            entryId = "rev_${safeRev}_${nowMillis}",
            action = AuditAction.CREATE.name,
            actorUid = actorUid.trim().take(128),
            actorLabel = actorLabel.trim().take(80).ifBlank { "PesaLens Member" },
            summary = safeSummary,
            timestampMillis = nowMillis.coerceAtLeast(1L),
            revision = safeRev
        )
        return safeSummary to listOf(entry)
    }

    fun appendEntry(
        existing: List<AuditTrailEntry>,
        nextRevision: Int,
        action: AuditAction,
        actorUid: String,
        actorLabel: String,
        summary: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<AuditTrailEntry> {
        val safeRev = nextRevision.coerceAtLeast(1)
        val entry = AuditTrailEntry(
            entryId = "rev_${safeRev}_${nowMillis}",
            action = action.name,
            actorUid = actorUid.trim().take(128),
            actorLabel = actorLabel.trim().take(80).ifBlank { "PesaLens Member" },
            summary = summary.trim().ifBlank { action.label }.take(240),
            timestampMillis = nowMillis.coerceAtLeast(1L),
            revision = safeRev
        )
        return (existing + entry).takeLast(MAX_AUDIT_ENTRIES)
    }
}

enum class AccountType(val label: String) {
    MPESA("M-PESA"),
    BANK("Bank Account"),
    CASH("Cash Wallet"),
    SACCO_MMF("SACCO / MMF"),
    CREDIT("Credit Facility")
}

enum class TransactionType(val label: String) {
    INCOME("Income"),
    EXPENSE("Expense"),
    TRANSFER("Internal Transfer"),
    SAVINGS_CONTRIBUTION("Savings Deposit"),
    DEBT_REPAYMENT("Debt Repayment")
}

enum class TransactionSource(val label: String) {
    MANUAL("Manual"),
    CSV("CSV Import"),
    MPESA("M-PESA Statement"),
    PDF("PDF Statement"),
    SAMPLE("Sample Workspace")
}

enum class ImportFormat(val label: String) {
    CSV("CSV"),
    MPESA_CSV("M-PESA CSV"),
    MPESA_SMS("M-PESA SMS"),
    PDF("PDF")
}

enum class IncomeCategory(val label: String) {
    EMPLOYMENT("Employment"),
    FREELANCE("Freelancing"),
    SIDE_HUSTLE("Side Hustle / Business"),
    RENTAL("Rental Income"),
    INVESTMENT("Investments"),
    OTHER("Other Income")
}

enum class PayFrequency(val label: String, val monthlyMultiplier: Double) {
    WEEKLY("Weekly", 4.33),
    BIWEEKLY("Bi-weekly", 2.17),
    MONTHLY("Monthly", 1.0),
    IRREGULAR("Irregular", 1.0)
}

enum class BudgetPeriod(val label: String) {
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    QUARTERLY("Quarterly")
}

enum class GoalType(val label: String) {
    EMERGENCY_FUND("Emergency Fund"),
    EDUCATION("Education"),
    TRAVEL("Travel"),
    VEHICLE("Vehicle"),
    HOME("Home"),
    ELECTRONICS("Electronics"),
    BUSINESS_CAPITAL("Business Capital"),
    CUSTOM("Custom Goal")
}

enum class ContributionFrequency(val label: String) {
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

enum class ObligationType(val label: String) {
    RENT("Rent"),
    SCHOOL_FEES("School Fees"),
    UTILITIES("Utilities"),
    INSURANCE("Insurance"),
    SUBSCRIPTION("Subscription"),
    LOAN_REPAYMENT("Loan Repayment"),
    OTHER("Other")
}

enum class ObligationFrequency(val label: String) {
    ONE_TIME("One-time"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    QUARTERLY("Quarterly"),
    YEARLY("Yearly")
}

enum class DebtType(val label: String) {
    PERSONAL("Personal Loan"),
    BANK("Bank Loan"),
    MOBILE("Mobile Loan"),
    CREDIT("Credit Facility"),
    INFORMAL("Informal Loan"),
    OTHER("Other Liability")
}

enum class InterestMethod(val label: String) {
    REDUCING_BALANCE("Reducing Balance"),
    FLAT_RATE("Flat Rate")
}

enum class DebtStatus(val label: String) {
    ACTIVE("Active"),
    PAID_OFF("Paid Off")
}

enum class SimulationTemplate(val label: String, val subtitle: String) {
    PURCHASE_AFFORDABILITY("Purchase Affordability", "Test buying an item cash or on installments"),
    LOAN_SIMULATOR("Loan Simulator", "Compare total cost, interest, and monthly burden"),
    INCOME_SHOCK("Income Shock", "Stress-test a pay cut or lost income stream"),
    EXPENSE_CHANGE("Rent / Expense Shift", "Model rent hikes or recurring expense cuts"),
    EMERGENCY_FUND("Emergency Runway", "See how fast your buffer covers essential bills"),
    EARLY_DEBT_PAYOFF("Early Debt Payoff", "Compare extra repayments vs existing schedule")
}

enum class SimulationVerdict(val label: String) {
    AFFORDABLE("Sustainable"),
    CAUTION("Proceed with Caution"),
    STRAINED("High Cash-Flow Strain")
}

enum class ScenarioMode(val label: String) {
    BEST("Best Case"),
    EXPECTED("Expected"),
    ADVERSE("Adverse Case")
}

object DefaultCategories {
    val expenseCategories = listOf(
        "Housing",
        "Food",
        "Transport",
        "Utilities",
        "Healthcare",
        "Education",
        "Shopping",
        "Entertainment",
        "Communication",
        "Transaction Fees",
        "Debt Repayments",
        "Family Support",
        "Savings",
        "Other"
    )
    val essentialDefaults = setOf(
        "Housing", "Food", "Transport", "Utilities", "Healthcare", "Education", "Debt Repayments"
    )
    val incomeCategories = listOf(
        "Salary", "Freelance", "Side Hustle", "Rental", "Investments", "Other Income"
    )
}

@Keep
data class UserProfile(
    val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val currencyCode: String = "KES",
    val countryCode: String = "KE",
    val timezoneId: String = "Africa/Nairobi",
    val dateFormatPattern: String = "dd/MM/yyyy",
    val onboardingDone: Boolean = false,
    val sampleDataActive: Boolean = false,
    val healthWeightsVersion: Int = 1,
    val weightCashFlow: Int = 25,
    val weightSavings: Int = 20,
    val weightDebt: Int = 20,
    val weightSpending: Int = 15,
    val weightObligations: Int = 10,
    val weightProgress: Int = 10,
    val customCategories: List<String> = emptyList(),
    val createdAt: Long? = null,
    val updatedAt: Long? = null
) {
    @Suppress("UNCHECKED_CAST")
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "displayName" to displayName.take(80),
        "currencyCode" to currencyCode.take(5).ifBlank { "KES" },
        "countryCode" to countryCode.take(4).ifBlank { "KE" },
        "timezoneId" to timezoneId.take(60).ifBlank { "Africa/Nairobi" },
        "dateFormatPattern" to dateFormatPattern.take(24).ifBlank { "dd/MM/yyyy" },
        "onboardingDone" to onboardingDone,
        "sampleDataActive" to sampleDataActive,
        "healthWeightsVersion" to healthWeightsVersion.coerceIn(1, 100),
        "weightCashFlow" to weightCashFlow.coerceIn(0, 100),
        "weightSavings" to weightSavings.coerceIn(0, 100),
        "weightDebt" to weightDebt.coerceIn(0, 100),
        "weightSpending" to weightSpending.coerceIn(0, 100),
        "weightObligations" to weightObligations.coerceIn(0, 100),
        "weightProgress" to weightProgress.coerceIn(0, 100),
        "customCategories" to customCategories.take(30),
        "createdAt" to System.currentTimeMillis(),
        "updatedAt" to System.currentTimeMillis()
    ).filterValues { it != null } as Map<String, Any>
}

@Keep
data class FinancialAccount(
    val id: String = "",
    val name: String = "",
    val accountType: String = AccountType.MPESA.name,
    val institution: String = "",
    val balance: Double = 0.0,
    val currency: String = "KES",
    val localeTag: String = "en-KE",
    val reconciledAtMillis: Long = System.currentTimeMillis(),
    val includeInAvailableCash: Boolean = true,
    val sampleRecord: Boolean = false,
    val createdBy: String = "",
    val lastModifiedBy: String = "",
    val revision: Int = 1,
    val lastModifiedAction: String = AuditAction.CREATE.name,
    val lastModifiedSummary: String = "",
    val auditTrail: List<AuditTrailEntry> = emptyList(),
    val createdAt: Long? = null,
    val updatedAt: Long? = null
) {
    val resolvedType: AccountType get() = safeEnum(accountType, AccountType.MPESA)
    val resolvedCurrency: String get() = AuditTrailFactory.normalizeCurrency(currency)
    val resolvedLocaleTag: String get() = AuditTrailFactory.normalizeLocaleTag(localeTag, resolvedCurrency)
    val resolvedLastAction: AuditAction get() = safeEnum(lastModifiedAction, AuditAction.CREATE)

    @Suppress("UNCHECKED_CAST")
    fun toCreateMap(
        actorUid: String = createdBy,
        actorLabel: String = "PesaLens Member",
        nowMillis: Long = System.currentTimeMillis()
    ): Map<String, Any> {
        val safeCurrency = resolvedCurrency
        val safeLocale = resolvedLocaleTag
        val safeActor = actorUid.trim().take(128)
        val safeModifier = lastModifiedBy.trim().take(128).ifBlank { safeActor }
        val safeRev = revision.coerceAtLeast(1)
        val defaultSummary = "Created ${resolvedType.label} account ($safeCurrency) with balance ${LocaleFormatter.formatMoney(balance, safeCurrency, localeTag = safeLocale)}"
        val (summaryText, trail) = AuditTrailFactory.initialTrail(
            existing = auditTrail,
            existingSummary = lastModifiedSummary,
            actorUid = safeActor,
            actorLabel = actorLabel,
            defaultSummary = defaultSummary,
            nowMillis = nowMillis,
            revision = safeRev
        )
        return mapOf(
            "name" to name.trim().take(60),
            "accountType" to resolvedType.name,
            "institution" to institution.trim().take(60),
            "balance" to balance,
            "currency" to safeCurrency,
            "localeTag" to safeLocale,
            "reconciledAtMillis" to reconciledAtMillis.coerceAtLeast(0L),
            "includeInAvailableCash" to includeInAvailableCash,
            "sampleRecord" to sampleRecord,
            "createdBy" to safeActor,
            "lastModifiedBy" to safeModifier,
            "revision" to safeRev,
            "lastModifiedAction" to resolvedLastAction.name,
            "lastModifiedSummary" to summaryText,
            "auditTrail" to trail.map { it.toMap() },
            "createdAt" to nowMillis,
            "updatedAt" to nowMillis
        ).filterValues { it != null } as Map<String, Any>
    }
}

@Keep
data class FinancialTransaction(
    val id: String = "",
    val dateMillis: Long = System.currentTimeMillis(),
    val description: String = "",
    val amount: Double = 0.0,
    val currency: String = "KES",
    val localeTag: String = "en-KE",
    val txType: String = TransactionType.EXPENSE.name,
    val category: String = "Other",
    val accountId: String = "",
    val destinationAccountId: String? = null,
    val referenceNumber: String? = null,
    val source: String = TransactionSource.MANUAL.name,
    val notes: String? = null,
    val importBatchId: String? = null,
    val rawLine: String? = null,
    val recurring: Boolean = false,
    val essential: Boolean = false,
    val sampleRecord: Boolean = false,
    val createdBy: String = "",
    val lastModifiedBy: String = "",
    val revision: Int = 1,
    val lastModifiedAction: String = AuditAction.CREATE.name,
    val lastModifiedSummary: String = "",
    val auditTrail: List<AuditTrailEntry> = emptyList(),
    val createdAt: Long? = null,
    val updatedAt: Long? = null
) {
    val resolvedType: TransactionType get() = safeEnum(txType, TransactionType.EXPENSE)
    val resolvedSource: TransactionSource get() = safeEnum(source, TransactionSource.MANUAL)
    val resolvedCurrency: String get() = AuditTrailFactory.normalizeCurrency(currency)
    val resolvedLocaleTag: String get() = AuditTrailFactory.normalizeLocaleTag(localeTag, resolvedCurrency)
    val resolvedLastAction: AuditAction get() = safeEnum(lastModifiedAction, AuditAction.CREATE)

    @Suppress("UNCHECKED_CAST")
    fun toCreateMap(
        actorUid: String = createdBy,
        actorLabel: String = "PesaLens Member",
        nowMillis: Long = System.currentTimeMillis()
    ): Map<String, Any> {
        val safeCurrency = resolvedCurrency
        val safeLocale = resolvedLocaleTag
        val safeActor = actorUid.trim().take(128)
        val safeModifier = lastModifiedBy.trim().take(128).ifBlank { safeActor }
        val safeRev = revision.coerceAtLeast(1)
        val defaultSummary = "${resolvedSource.label} ${resolvedType.label.lowercase()}: ${LocaleFormatter.formatMoney(amount.coerceAtLeast(0.01), safeCurrency, localeTag = safeLocale)} (${category.trim().ifBlank { "Other" }})"
        val (summaryText, trail) = AuditTrailFactory.initialTrail(
            existing = auditTrail,
            existingSummary = lastModifiedSummary,
            actorUid = safeActor,
            actorLabel = actorLabel,
            defaultSummary = defaultSummary,
            nowMillis = nowMillis,
            revision = safeRev
        )
        return mapOf(
            "dateMillis" to dateMillis.coerceAtLeast(1L),
            "description" to description.trim().take(160),
            "amount" to amount.coerceAtLeast(0.01),
            "currency" to safeCurrency,
            "localeTag" to safeLocale,
            "txType" to resolvedType.name,
            "category" to category.trim().take(40).ifBlank { "Other" },
            "accountId" to accountId.trim().take(128),
            "destinationAccountId" to destinationAccountId?.trim()?.take(128)?.ifBlank { null },
            "referenceNumber" to referenceNumber?.trim()?.take(64)?.ifBlank { null },
            "source" to resolvedSource.name,
            "notes" to notes?.trim()?.take(300)?.ifBlank { null },
            "importBatchId" to importBatchId?.trim()?.take(128)?.ifBlank { null },
            "rawLine" to rawLine?.trim()?.take(500)?.ifBlank { null },
            "recurring" to recurring,
            "essential" to essential,
            "sampleRecord" to sampleRecord,
            "createdBy" to safeActor,
            "lastModifiedBy" to safeModifier,
            "revision" to safeRev,
            "lastModifiedAction" to resolvedLastAction.name,
            "lastModifiedSummary" to summaryText,
            "auditTrail" to trail.map { it.toMap() },
            "createdAt" to nowMillis,
            "updatedAt" to nowMillis
        ).filterValues { it != null } as Map<String, Any>
    }
}

@Keep
data class ImportBatch(
    val id: String = "",
    val fileName: String = "",
    val sourceFormat: String = ImportFormat.CSV.name,
    val totalRows: Int = 0,
    val approvedCount: Int = 0,
    val skippedCount: Int = 0,
    val duplicateCount: Int = 0,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
) {
    val resolvedFormat: ImportFormat get() = safeEnum(sourceFormat, ImportFormat.CSV)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "fileName" to fileName.trim().take(120).ifBlank { "statement" },
        "sourceFormat" to resolvedFormat.name,
        "totalRows" to totalRows.coerceAtLeast(0),
        "approvedCount" to approvedCount.coerceAtLeast(0),
        "skippedCount" to skippedCount.coerceAtLeast(0),
        "duplicateCount" to duplicateCount.coerceAtLeast(0),
        "createdAt" to System.currentTimeMillis(),
        "updatedAt" to System.currentTimeMillis()
    )
}

@Keep
data class IncomeSource(
    val id: String = "",
    val name: String = "",
    val incomeCategory: String = IncomeCategory.EMPLOYMENT.name,
    val expectedAmount: Double = 0.0,
    val frequency: String = PayFrequency.MONTHLY.name,
    val accountId: String = "",
    val recurring: Boolean = true,
    val active: Boolean = true,
    val sampleRecord: Boolean = false,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
) {
    val resolvedCategory: IncomeCategory get() = safeEnum(incomeCategory, IncomeCategory.EMPLOYMENT)
    val resolvedFrequency: PayFrequency get() = safeEnum(frequency, PayFrequency.MONTHLY)

    @Suppress("UNCHECKED_CAST")
    fun toCreateMap(): Map<String, Any> = mapOf(
        "name" to name.trim().take(80),
        "incomeCategory" to resolvedCategory.name,
        "expectedAmount" to expectedAmount.coerceAtLeast(0.0),
        "frequency" to resolvedFrequency.name,
        "accountId" to accountId.trim().take(128),
        "recurring" to recurring,
        "active" to active,
        "sampleRecord" to sampleRecord,
        "createdAt" to System.currentTimeMillis(),
        "updatedAt" to System.currentTimeMillis()
    ).filterValues { it != null } as Map<String, Any>
}

@Keep
data class BudgetPlan(
    val id: String = "",
    val category: String = "Food",
    val limitAmount: Double = 0.0,
    val currency: String = "KES",
    val localeTag: String = "en-KE",
    val periodType: String = BudgetPeriod.MONTHLY.name,
    val alertThresholdPct: Int = 80,
    val essential: Boolean = true,
    val sampleRecord: Boolean = false,
    val createdBy: String = "",
    val lastModifiedBy: String = "",
    val revision: Int = 1,
    val lastModifiedAction: String = AuditAction.CREATE.name,
    val lastModifiedSummary: String = "",
    val auditTrail: List<AuditTrailEntry> = emptyList(),
    val createdAt: Long? = null,
    val updatedAt: Long? = null
) {
    val resolvedPeriod: BudgetPeriod get() = safeEnum(periodType, BudgetPeriod.MONTHLY)
    val resolvedCurrency: String get() = AuditTrailFactory.normalizeCurrency(currency)
    val resolvedLocaleTag: String get() = AuditTrailFactory.normalizeLocaleTag(localeTag, resolvedCurrency)
    val resolvedLastAction: AuditAction get() = safeEnum(lastModifiedAction, AuditAction.CREATE)

    fun toCreateMap(
        actorUid: String = createdBy,
        actorLabel: String = "PesaLens Member",
        nowMillis: Long = System.currentTimeMillis()
    ): Map<String, Any> {
        val safeCurrency = resolvedCurrency
        val safeLocale = resolvedLocaleTag
        val safeActor = actorUid.trim().take(128)
        val safeModifier = lastModifiedBy.trim().take(128).ifBlank { safeActor }
        val safeRev = revision.coerceAtLeast(1)
        val defaultSummary = "Created ${resolvedPeriod.label} budget for ${category.trim()}: ${LocaleFormatter.formatMoney(limitAmount.coerceAtLeast(1.0), safeCurrency, localeTag = safeLocale)}"
        val (summaryText, trail) = AuditTrailFactory.initialTrail(
            existing = auditTrail,
            existingSummary = lastModifiedSummary,
            actorUid = safeActor,
            actorLabel = actorLabel,
            defaultSummary = defaultSummary,
            nowMillis = nowMillis,
            revision = safeRev
        )
        return mapOf(
            "category" to category.trim().take(40),
            "limitAmount" to limitAmount.coerceAtLeast(1.0),
            "currency" to safeCurrency,
            "localeTag" to safeLocale,
            "periodType" to resolvedPeriod.name,
            "alertThresholdPct" to alertThresholdPct.coerceIn(10, 100),
            "essential" to essential,
            "sampleRecord" to sampleRecord,
            "createdBy" to safeActor,
            "lastModifiedBy" to safeModifier,
            "revision" to safeRev,
            "lastModifiedAction" to resolvedLastAction.name,
            "lastModifiedSummary" to summaryText,
            "auditTrail" to trail.map { it.toMap() },
            "createdAt" to nowMillis,
            "updatedAt" to nowMillis
        )
    }
}

@Keep
data class GoalMilestone(
    val id: String = "",
    val title: String = "",
    val targetAmount: Double = 0.0,
    val deadlineMillis: Long = 0L
)

@Keep
data class SavingsGoal(
    val id: String = "",
    val title: String = "",
    val goalType: String = GoalType.EMERGENCY_FUND.name,
    val targetAmount: Double = 0.0,
    val currentAmount: Double = 0.0,
    val targetDateMillis: Long = System.currentTimeMillis() + 180L * 86_400_000L,
    val frequency: String = ContributionFrequency.MONTHLY.name,
    val plannedContribution: Double = 0.0,
    val emergencyFund: Boolean = false,
    val milestones: List<GoalMilestone> = emptyList(),
    val reminderEnabled: Boolean = false,
    val reminderDaysBefore: Int = 3,
    val reminderHour: Int = 9,
    val lastNotifiedTargetMillis: Long? = null,
    val sampleRecord: Boolean = false,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
) {
    val resolvedType: GoalType get() = safeEnum(goalType, GoalType.CUSTOM)
    val resolvedFrequency: ContributionFrequency get() = safeEnum(frequency, ContributionFrequency.MONTHLY)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "title" to title.trim().take(80),
        "goalType" to resolvedType.name,
        "targetAmount" to targetAmount.coerceAtLeast(1.0),
        "currentAmount" to currentAmount.coerceAtLeast(0.0),
        "targetDateMillis" to targetDateMillis.coerceAtLeast(1L),
        "frequency" to resolvedFrequency.name,
        "plannedContribution" to plannedContribution.coerceAtLeast(0.0),
        "emergencyFund" to emergencyFund,
        "reminderEnabled" to reminderEnabled,
        "reminderDaysBefore" to reminderDaysBefore.coerceIn(0, 30),
        "reminderHour" to reminderHour.coerceIn(0, 23),
        "sampleRecord" to sampleRecord,
        "createdAt" to System.currentTimeMillis(),
        "updatedAt" to System.currentTimeMillis()
    )
}

@Keep
data class UpcomingObligation(
    val id: String = "",
    val title: String = "",
    val obligationType: String = ObligationType.RENT.name,
    val amount: Double = 0.0,
    val dueDateMillis: Long = System.currentTimeMillis(),
    val frequency: String = ObligationFrequency.MONTHLY.name,
    val essential: Boolean = true,
    val paid: Boolean = false,
    val accountId: String = "",
    val payeeReference: String = "",
    val reminderEnabled: Boolean = true,
    val reminderDaysBefore: Int = 3,
    val reminderHour: Int = 9,
    val autoAdvanceOnPay: Boolean = true,
    val calendarAddedAtMillis: Long? = null,
    val lastNotifiedDueMillis: Long? = null,
    val sampleRecord: Boolean = false,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
) {
    val resolvedType: ObligationType get() = safeEnum(obligationType, ObligationType.OTHER)
    val resolvedFrequency: ObligationFrequency get() = safeEnum(frequency, ObligationFrequency.MONTHLY)

    @Suppress("UNCHECKED_CAST")
    fun toCreateMap(): Map<String, Any> = mapOf(
        "title" to title.trim().take(80),
        "obligationType" to resolvedType.name,
        "amount" to amount.coerceAtLeast(1.0),
        "dueDateMillis" to dueDateMillis.coerceAtLeast(1L),
        "frequency" to resolvedFrequency.name,
        "essential" to essential,
        "paid" to paid,
        "accountId" to accountId.trim().take(128),
        "payeeReference" to payeeReference.trim().take(80),
        "reminderEnabled" to reminderEnabled,
        "reminderDaysBefore" to reminderDaysBefore.coerceIn(0, 30),
        "reminderHour" to reminderHour.coerceIn(0, 23),
        "autoAdvanceOnPay" to autoAdvanceOnPay,
        "calendarAddedAtMillis" to calendarAddedAtMillis,
        "lastNotifiedDueMillis" to lastNotifiedDueMillis,
        "sampleRecord" to sampleRecord,
        "createdAt" to System.currentTimeMillis(),
        "updatedAt" to System.currentTimeMillis()
    ).filterValues { it != null } as Map<String, Any>
}

@Keep
data class DebtAccount(
    val id: String = "",
    val lender: String = "",
    val debtType: String = DebtType.BANK.name,
    val originalPrincipal: Double = 0.0,
    val outstandingPrincipal: Double = 0.0,
    val currency: String = "KES",
    val localeTag: String = "en-KE",
    val annualInterestRate: Double = 0.0,
    val interestMethod: String = InterestMethod.REDUCING_BALANCE.name,
    val repaymentFrequency: String = ContributionFrequency.MONTHLY.name,
    val repaymentAmount: Double = 0.0,
    val feesAmount: Double = 0.0,
    val startDateMillis: Long = System.currentTimeMillis(),
    val dueDateMillis: Long = System.currentTimeMillis() + 365L * 86_400_000L,
    val durationMonths: Int = 12,
    val verifiedTerms: Boolean = false,
    val status: String = DebtStatus.ACTIVE.name,
    val sampleRecord: Boolean = false,
    val createdBy: String = "",
    val lastModifiedBy: String = "",
    val revision: Int = 1,
    val lastModifiedAction: String = AuditAction.CREATE.name,
    val lastModifiedSummary: String = "",
    val auditTrail: List<AuditTrailEntry> = emptyList(),
    val createdAt: Long? = null,
    val updatedAt: Long? = null
) {
    val resolvedType: DebtType get() = safeEnum(debtType, DebtType.BANK)
    val resolvedMethod: InterestMethod get() = safeEnum(interestMethod, InterestMethod.REDUCING_BALANCE)
    val resolvedFrequency: ContributionFrequency get() = safeEnum(repaymentFrequency, ContributionFrequency.MONTHLY)
    val resolvedStatus: DebtStatus get() = safeEnum(status, DebtStatus.ACTIVE)
    val resolvedCurrency: String get() = AuditTrailFactory.normalizeCurrency(currency)
    val resolvedLocaleTag: String get() = AuditTrailFactory.normalizeLocaleTag(localeTag, resolvedCurrency)
    val resolvedLastAction: AuditAction get() = safeEnum(lastModifiedAction, AuditAction.CREATE)

    fun toCreateMap(
        actorUid: String = createdBy,
        actorLabel: String = "PesaLens Member",
        nowMillis: Long = System.currentTimeMillis()
    ): Map<String, Any> {
        val safeCurrency = resolvedCurrency
        val safeLocale = resolvedLocaleTag
        val safeActor = actorUid.trim().take(128)
        val safeModifier = lastModifiedBy.trim().take(128).ifBlank { safeActor }
        val safeRev = revision.coerceAtLeast(1)
        val defaultSummary = "Added ${resolvedType.label} (${lender.trim()}): ${LocaleFormatter.formatMoney(originalPrincipal.coerceAtLeast(1.0), safeCurrency, localeTag = safeLocale)} @ ${annualInterestRate}% p.a."
        val (summaryText, trail) = AuditTrailFactory.initialTrail(
            existing = auditTrail,
            existingSummary = lastModifiedSummary,
            actorUid = safeActor,
            actorLabel = actorLabel,
            defaultSummary = defaultSummary,
            nowMillis = nowMillis,
            revision = safeRev
        )
        return mapOf(
            "lender" to lender.trim().take(80),
            "debtType" to resolvedType.name,
            "originalPrincipal" to originalPrincipal.coerceAtLeast(1.0),
            "outstandingPrincipal" to outstandingPrincipal.coerceAtLeast(0.0),
            "currency" to safeCurrency,
            "localeTag" to safeLocale,
            "annualInterestRate" to annualInterestRate.coerceIn(0.0, 500.0),
            "interestMethod" to resolvedMethod.name,
            "repaymentFrequency" to resolvedFrequency.name,
            "repaymentAmount" to repaymentAmount.coerceAtLeast(0.0),
            "feesAmount" to feesAmount.coerceAtLeast(0.0),
            "startDateMillis" to startDateMillis.coerceAtLeast(1L),
            "dueDateMillis" to dueDateMillis.coerceAtLeast(1L),
            "durationMonths" to durationMonths.coerceIn(1, 480),
            "verifiedTerms" to verifiedTerms,
            "status" to resolvedStatus.name,
            "sampleRecord" to sampleRecord,
            "createdBy" to safeActor,
            "lastModifiedBy" to safeModifier,
            "revision" to safeRev,
            "lastModifiedAction" to resolvedLastAction.name,
            "lastModifiedSummary" to summaryText,
            "auditTrail" to trail.map { it.toMap() },
            "createdAt" to nowMillis,
            "updatedAt" to nowMillis
        )
    }
}

@Keep
data class SavedSimulation(
    val id: String = "",
    val title: String = "",
    val templateType: String = SimulationTemplate.PURCHASE_AFFORDABILITY.name,
    val assumptionsSummary: String = "",
    val primaryAmount: Double = 0.0,
    val secondaryAmount: Double = 0.0,
    val durationMonths: Int = 0,
    val ratePct: Double = 0.0,
    val cashImpact: Double = 0.0,
    val monthlySurplusDelta: Double = 0.0,
    val newRunwayMonths: Double = 0.0,
    val verdict: String = SimulationVerdict.CAUTION.name,
    val aiExplanation: String? = null,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
) {
    val resolvedTemplate: SimulationTemplate get() = safeEnum(templateType, SimulationTemplate.PURCHASE_AFFORDABILITY)
    val resolvedVerdict: SimulationVerdict get() = safeEnum(verdict, SimulationVerdict.CAUTION)

    @Suppress("UNCHECKED_CAST")
    fun toCreateMap(): Map<String, Any> = mapOf(
        "title" to title.trim().take(100),
        "templateType" to resolvedTemplate.name,
        "assumptionsSummary" to assumptionsSummary.trim().take(400),
        "primaryAmount" to primaryAmount,
        "secondaryAmount" to secondaryAmount,
        "durationMonths" to durationMonths.coerceIn(0, 480),
        "ratePct" to ratePct.coerceAtLeast(0.0),
        "cashImpact" to cashImpact,
        "monthlySurplusDelta" to monthlySurplusDelta,
        "newRunwayMonths" to newRunwayMonths,
        "verdict" to resolvedVerdict.name,
        "aiExplanation" to aiExplanation?.trim()?.take(2500)?.ifBlank { null },
        "createdAt" to System.currentTimeMillis(),
        "updatedAt" to System.currentTimeMillis()
    ).filterValues { it != null } as Map<String, Any>
}

@Keep
data class ForecastSnapshot(
    val id: String = "",
    val horizonDays: Int = 90,
    val baselineCash: Double = 0.0,
    val projectedEndingCash: Double = 0.0,
    val projectedIncome: Double = 0.0,
    val projectedExpenses: Double = 0.0,
    val scenarioMode: String = ScenarioMode.EXPECTED.name,
    val targetDateMillis: Long = System.currentTimeMillis() + 90L * 86_400_000L,
    val assumptionsNote: String? = null,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
) {
    val resolvedMode: ScenarioMode get() = safeEnum(scenarioMode, ScenarioMode.EXPECTED)

    @Suppress("UNCHECKED_CAST")
    fun toCreateMap(): Map<String, Any> = mapOf(
        "horizonDays" to horizonDays.coerceIn(1, 730),
        "baselineCash" to baselineCash,
        "projectedEndingCash" to projectedEndingCash,
        "projectedIncome" to projectedIncome,
        "projectedExpenses" to projectedExpenses,
        "scenarioMode" to resolvedMode.name,
        "targetDateMillis" to targetDateMillis.coerceAtLeast(1L),
        "assumptionsNote" to assumptionsNote?.trim()?.take(300)?.ifBlank { null },
        "createdAt" to System.currentTimeMillis(),
        "updatedAt" to System.currentTimeMillis()
    ).filterValues { it != null } as Map<String, Any>
}
