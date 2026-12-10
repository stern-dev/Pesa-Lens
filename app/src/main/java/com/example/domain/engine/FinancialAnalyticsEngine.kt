package com.example.domain.engine

import com.example.data.model.AccountType
import com.example.data.model.BudgetPeriod
import com.example.data.model.BudgetPlan
import com.example.data.model.DebtAccount
import com.example.data.model.DebtStatus
import com.example.data.model.DefaultCategories
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.IncomeSource
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionType
import com.example.data.model.UpcomingObligation
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

data class CategorySpend(
    val category: String,
    val amount: Double,
    val sharePct: Double,
    val essential: Boolean
)

data class MonthlyCashFlowPoint(
    val monthLabel: String,
    val income: Double,
    val expenditure: Double,
    val surplus: Double
)

data class BudgetStatusItem(
    val budget: BudgetPlan,
    val actualSpent: Double,
    val priorMonthSpent: Double,
    val usagePct: Double,
    val overBudget: Boolean,
    val nearThreshold: Boolean
)

data class BudgetAlertItem(
    val status: BudgetStatusItem,
    val triggeredByCustomThreshold: Boolean
)

data class BudgetAlertSummary(
    val items: List<BudgetAlertItem>,
    val hasOverBudget: Boolean,
    val topItem: BudgetAlertItem,
    val fingerprint: String
)

data class GoalProjectionItem(
    val goal: SavingsGoal,
    val progressPct: Double,
    val remainingAmount: Double,
    val projectedMonthsToComplete: Int?,
    val onTrack: Boolean
)

data class SavingsGoalsDashboardSummary(
    val totalSaved: Double,
    val totalTarget: Double,
    val totalRemaining: Double,
    val aggregateProgressPct: Double,
    val goalCount: Int,
    val completedCount: Int,
    val featuredGoal: GoalProjectionItem
)

data class EmergencyFundAnalysis(
    val emergencyReserves: Double,
    val monthlyEssentialExpenses: Double,
    val monthsCovered: Double,
    val essentialCategoriesIncluded: List<String>,
    val derivationNote: String
)

data class DuplicateCandidatePair(
    val primary: FinancialTransaction,
    val duplicate: FinancialTransaction,
    val reason: String
)

data class CommandCenterSummary(
    val period: DashboardPeriod,
    val periodIncome: Double,
    val periodExpenditure: Double,
    val periodDebtRepayments: Double,
    val periodSavingsMovements: Double,
    val periodTransfersExcluded: Double,
    val periodSurplusOrDeficit: Double,
    val availableCash: Double,
    val totalSavings: Double,
    val totalDebt: Double,
    val netFinancialPosition: Double,
    val monthlyAvgIncome: Double,
    val monthlyAvgExpenditure: Double,
    val monthlyExpectedIncome: Double,
    val incomeVarianceVsExpected: Double,
    val categoryBreakdown: List<CategorySpend>,
    val monthlyTrend: List<MonthlyCashFlowPoint>,
    val budgetStatuses: List<BudgetStatusItem>,
    val goalProjections: List<GoalProjectionItem>,
    val emergencyFund: EmergencyFundAnalysis,
    val duplicatePairs: List<DuplicateCandidatePair>,
    val upcomingUnpaidObligationsTotal: Double
)

object FinancialAnalyticsEngine {

    fun computeSummary(
        accounts: List<FinancialAccount>,
        transactions: List<FinancialTransaction>,
        incomeSources: List<IncomeSource>,
        budgets: List<BudgetPlan>,
        savingsGoals: List<SavingsGoal>,
        obligations: List<UpcomingObligation>,
        debts: List<DebtAccount>,
        period: DashboardPeriod,
        timezoneId: String = "Africa/Nairobi",
        customStartMillis: Long? = null,
        customEndMillis: Long? = null,
        nowMillis: Long = System.currentTimeMillis(),
        currencyCode: String = "KES"
    ): CommandCenterSummary {
        val (startMs, endMs) = LocaleFormatter.periodRange(
            period = period,
            nowMillis = nowMillis,
            timezoneId = timezoneId,
            customStartMillis = customStartMillis,
            customEndMillis = customEndMillis
        )

        val periodTx = transactions.filter { it.dateMillis in startMs..endMs }

        // Strict separation: Transfers, Savings Movements, and Debt Repayments never inflate Income or Expenditure
        val periodIncome = periodTx
            .filter { it.resolvedType == TransactionType.INCOME }
            .sumOf { it.amount }
        val periodExpenditure = periodTx
            .filter { it.resolvedType == TransactionType.EXPENSE }
            .sumOf { it.amount }
        val periodDebtRepayments = periodTx
            .filter { it.resolvedType == TransactionType.DEBT_REPAYMENT }
            .sumOf { it.amount }
        val periodSavingsMovements = periodTx
            .filter { it.resolvedType == TransactionType.SAVINGS_CONTRIBUTION }
            .sumOf { it.amount }
        val periodTransfersExcluded = periodTx
            .filter { it.resolvedType == TransactionType.TRANSFER }
            .sumOf { it.amount }

        val periodSurplusOrDeficit = periodIncome - periodExpenditure - periodDebtRepayments

        val availableCash = accounts
            .filter { it.includeInAvailableCash && it.resolvedType != AccountType.CREDIT }
            .sumOf { it.balance }

        val ringFencedAccountSavings = accounts
            .filter { !it.includeInAvailableCash && it.resolvedType != AccountType.CREDIT }
            .sumOf { it.balance }
        val goalSavedTotal = savingsGoals.sumOf { it.currentAmount }
        val totalSavings = maxOf(ringFencedAccountSavings, goalSavedTotal)

        val activeDebts = debts.filter { it.resolvedStatus == DebtStatus.ACTIVE }
        val totalDebt = activeDebts.sumOf { it.outstandingPrincipal }
        val netFinancialPosition = availableCash + totalSavings - totalDebt

        // Monthly trend (last 6 calendar months including current)
        val monthlyTrend = buildMonthlyTrend(transactions, timezoneId, nowMillis, monthsBack = 6)

        val activeMonthsWithData = monthlyTrend.count { it.income > 0.0 || it.expenditure > 0.0 }.coerceAtLeast(1)
        val recent3Months = monthlyTrend.takeLast(3)
        val recentActiveCount = recent3Months.count { it.income > 0.0 || it.expenditure > 0.0 }.coerceAtLeast(1)

        val monthlyAvgIncome = recent3Months.sumOf { it.income } / recentActiveCount
        val monthlyAvgExpenditure = recent3Months.sumOf { it.expenditure } / recentActiveCount

        val monthlyExpectedIncome = incomeSources
            .filter { it.active }
            .sumOf { it.expectedAmount * it.resolvedFrequency.monthlyMultiplier }

        val thisMonthRange = LocaleFormatter.periodRange(DashboardPeriod.THIS_MONTH, nowMillis, timezoneId)
        val thisMonthTx = transactions.filter { it.dateMillis in thisMonthRange.first..thisMonthRange.second }
        val thisMonthIncome = thisMonthTx.filter { it.resolvedType == TransactionType.INCOME }.sumOf { it.amount }
        val incomeVarianceVsExpected = thisMonthIncome - monthlyExpectedIncome

        val thisWeekRange = LocaleFormatter.periodRange(DashboardPeriod.THIS_WEEK, nowMillis, timezoneId)
        val thisWeekTx = transactions.filter { it.dateMillis in thisWeekRange.first..thisWeekRange.second }
        val prevWeekRange = LocaleFormatter.previousWeekRange(nowMillis, timezoneId)
        val prevWeekTx = transactions.filter { it.dateMillis in prevWeekRange.first..prevWeekRange.second }

        val lastMonthRange = LocaleFormatter.periodRange(DashboardPeriod.LAST_MONTH, nowMillis, timezoneId)
        val lastMonthTx = transactions.filter { it.dateMillis in lastMonthRange.first..lastMonthRange.second }

        val thisQuarterRange = LocaleFormatter.currentQuarterRange(nowMillis, timezoneId)
        val thisQuarterTx = transactions.filter { it.dateMillis in thisQuarterRange.first..thisQuarterRange.second }
        val prevQuarterRange = LocaleFormatter.previousQuarterRange(nowMillis, timezoneId)
        val prevQuarterTx = transactions.filter { it.dateMillis in prevQuarterRange.first..prevQuarterRange.second }

        val categoryMap = periodTx
            .filter { it.resolvedType == TransactionType.EXPENSE }
            .groupBy { it.category.ifBlank { "Other" } }

        val categoryBreakdown = categoryMap.map { (cat, list) ->
            val sum = list.sumOf { it.amount }
            val share = if (periodExpenditure > 0.0) (sum / periodExpenditure) * 100.0 else 0.0
            val isEssential = list.any { it.essential } || DefaultCategories.essentialDefaults.contains(cat)
            CategorySpend(category = cat, amount = sum, sharePct = share, essential = isEssential)
        }.sortedByDescending { it.amount }

        val budgetStatuses = budgets.map { budget ->
            val (currentSlice, priorSlice) = when (budget.resolvedPeriod) {
                BudgetPeriod.WEEKLY -> thisWeekTx to prevWeekTx
                BudgetPeriod.QUARTERLY -> thisQuarterTx to prevQuarterTx
                BudgetPeriod.MONTHLY -> thisMonthTx to lastMonthTx
            }
            val actual = currentSlice
                .filter { it.resolvedType == TransactionType.EXPENSE && it.category.equals(budget.category, ignoreCase = true) }
                .sumOf { it.amount }
            val prior = priorSlice
                .filter { it.resolvedType == TransactionType.EXPENSE && it.category.equals(budget.category, ignoreCase = true) }
                .sumOf { it.amount }
            val usagePct = if (budget.limitAmount > 0.0) (actual / budget.limitAmount) * 100.0 else 0.0
            BudgetStatusItem(
                budget = budget,
                actualSpent = actual,
                priorMonthSpent = prior,
                usagePct = usagePct,
                overBudget = actual > budget.limitAmount,
                nearThreshold = usagePct >= budget.alertThresholdPct
            )
        }.sortedByDescending { it.usagePct }

        val goalProjections = savingsGoals.map { goal ->
            val remaining = (goal.targetAmount - goal.currentAmount).coerceAtLeast(0.0)
            val pct = if (goal.targetAmount > 0.0) (goal.currentAmount / goal.targetAmount * 100.0).coerceIn(0.0, 100.0) else 0.0
            val monthlyPlan = if (goal.resolvedFrequency.name == "WEEKLY") goal.plannedContribution * 4.33 else goal.plannedContribution
            val projectedMonths = if (remaining <= 0.0) 0 else if (monthlyPlan > 0.0) kotlin.math.ceil(remaining / monthlyPlan).toInt() else null
            val monthsLeftToTarget = ((goal.targetDateMillis - nowMillis).coerceAtLeast(0L) / (30L * 86_400_000L)).toInt().coerceAtLeast(1)
            val onTrack = projectedMonths != null && projectedMonths <= monthsLeftToTarget
            GoalProjectionItem(
                goal = goal,
                progressPct = pct,
                remainingAmount = remaining,
                projectedMonthsToComplete = projectedMonths,
                onTrack = onTrack
            )
        }

        val essentialBudgetCats = budgets.filter { it.essential }.map { it.category }.toSet()
        val essentialCategories = (DefaultCategories.essentialDefaults + essentialBudgetCats).toList().sorted()
        val monthlyEssentialFromTx = recent3Months.let {
            val recentTx = transactions.filter { tx ->
                tx.resolvedType == TransactionType.EXPENSE &&
                    (tx.essential || essentialCategories.any { c -> c.equals(tx.category, ignoreCase = true) }) &&
                    tx.dateMillis >= nowMillis - 90L * 86_400_000L
            }
            recentTx.sumOf { it.amount } / recentActiveCount.coerceAtLeast(1)
        }
        val monthlyEssentialFromObligations = obligations
            .filter { it.essential }
            .sumOf {
                when (it.resolvedFrequency.name) {
                    "WEEKLY" -> it.amount * 4.33
                    "QUARTERLY" -> it.amount / 3.0
                    "YEARLY" -> it.amount / 12.0
                    "ONE_TIME" -> 0.0
                    else -> it.amount
                }
            }
        val monthlyEssential = maxOf(monthlyEssentialFromTx, monthlyEssentialFromObligations)
        val emergencyGoalReserves = savingsGoals.filter { it.emergencyFund }.sumOf { it.currentAmount }
        val emergencyReserves = maxOf(emergencyGoalReserves, ringFencedAccountSavings)
        val monthsCovered = if (monthlyEssential > 0.0) emergencyReserves / monthlyEssential else 0.0

        val emergencyFund = EmergencyFundAnalysis(
            emergencyReserves = emergencyReserves,
            monthlyEssentialExpenses = monthlyEssential,
            monthsCovered = monthsCovered,
            essentialCategoriesIncluded = essentialCategories,
            derivationNote = "Reserves (${LocaleFormatter.formatMoney(emergencyReserves, currencyCode)}) ÷ Monthly Essential Spend (${LocaleFormatter.formatMoney(monthlyEssential, currencyCode)}) across essential categories & obligations."
        )

        val duplicatePairs = detectDuplicates(transactions)
        val upcomingUnpaid = obligations
            .filter { !it.paid && it.dueDateMillis >= nowMillis - 2L * 86_400_000L }
            .sumOf { it.amount }

        return CommandCenterSummary(
            period = period,
            periodIncome = periodIncome,
            periodExpenditure = periodExpenditure,
            periodDebtRepayments = periodDebtRepayments,
            periodSavingsMovements = periodSavingsMovements,
            periodTransfersExcluded = periodTransfersExcluded,
            periodSurplusOrDeficit = periodSurplusOrDeficit,
            availableCash = availableCash,
            totalSavings = totalSavings,
            totalDebt = totalDebt,
            netFinancialPosition = netFinancialPosition,
            monthlyAvgIncome = monthlyAvgIncome,
            monthlyAvgExpenditure = monthlyAvgExpenditure,
            monthlyExpectedIncome = monthlyExpectedIncome,
            incomeVarianceVsExpected = incomeVarianceVsExpected,
            categoryBreakdown = categoryBreakdown,
            monthlyTrend = monthlyTrend,
            budgetStatuses = budgetStatuses,
            goalProjections = goalProjections,
            emergencyFund = emergencyFund,
            duplicatePairs = duplicatePairs,
            upcomingUnpaidObligationsTotal = upcomingUnpaid
        )
    }

    fun buildMonthlyTrend(
        transactions: List<FinancialTransaction>,
        timezoneId: String,
        nowMillis: Long,
        monthsBack: Int = 6
    ): List<MonthlyCashFlowPoint> {
        val tz = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        val result = mutableListOf<MonthlyCashFlowPoint>()
        for (i in (monthsBack - 1) downTo 0) {
            val cal = Calendar.getInstance(tz).apply {
                timeInMillis = nowMillis
                add(Calendar.MONTH, -i)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val start = cal.timeInMillis
            cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
            cal.set(Calendar.HOUR_OF_DAY, 23)
            cal.set(Calendar.MINUTE, 59)
            cal.set(Calendar.SECOND, 59)
            cal.set(Calendar.MILLISECOND, 999)
            val end = cal.timeInMillis

            val monthTx = transactions.filter { it.dateMillis in start..end }
            val inc = monthTx.filter { it.resolvedType == TransactionType.INCOME }.sumOf { it.amount }
            val exp = monthTx.filter { it.resolvedType == TransactionType.EXPENSE }.sumOf { it.amount }
            result += MonthlyCashFlowPoint(
                monthLabel = LocaleFormatter.formatMonthShort(start, timezoneId),
                income = inc,
                expenditure = exp,
                surplus = inc - exp
            )
        }
        return result
    }

    fun detectDuplicates(transactions: List<FinancialTransaction>): List<DuplicateCandidatePair> {
        val pairs = mutableListOf<DuplicateCandidatePair>()
        val sorted = transactions.sortedByDescending { it.dateMillis }
        for (i in sorted.indices) {
            val a = sorted[i]
            for (j in (i + 1) until sorted.size) {
                val b = sorted[j]
                if (abs(a.dateMillis - b.dateMillis) > 48L * 3600_000L) break
                val sameRef = !a.referenceNumber.isNullOrBlank() &&
                    a.referenceNumber.equals(b.referenceNumber, ignoreCase = true)
                val sameAmountAndType = abs(a.amount - b.amount) < 0.01 && a.txType == b.txType
                val similarDesc = a.description.trim().equals(b.description.trim(), ignoreCase = true)
                if (sameRef || (sameAmountAndType && similarDesc)) {
                    pairs += DuplicateCandidatePair(
                        primary = a,
                        duplicate = b,
                        reason = if (sameRef) "Matching reference ${a.referenceNumber}" else "Same amount & description within 48h"
                    )
                }
            }
        }
        return pairs.take(10)
    }

    const val DEFAULT_BUDGET_WARNING_PCT = 80.0

    fun evaluateBudgetAlerts(budgetStatuses: List<BudgetStatusItem>): BudgetAlertSummary? {
        val flagged = budgetStatuses
            .filter { item ->
                item.budget.limitAmount > 0.0 && (
                    item.overBudget ||
                        item.nearThreshold ||
                        item.usagePct >= DEFAULT_BUDGET_WARNING_PCT
                    )
            }
            .map { item ->
                BudgetAlertItem(
                    status = item,
                    triggeredByCustomThreshold = !item.overBudget &&
                        item.nearThreshold &&
                        item.usagePct < DEFAULT_BUDGET_WARNING_PCT
                )
            }
            .sortedWith(
                compareByDescending<BudgetAlertItem> { it.status.overBudget }
                    .thenByDescending { it.status.usagePct }
                    .thenBy { it.status.budget.category.lowercase() }
            )

        if (flagged.isEmpty()) return null

        val fingerprint = flagged.joinToString("|") { alert ->
            val key = alert.status.budget.id.ifBlank { alert.status.budget.category.lowercase() }
            val state = if (alert.status.overBudget) "OVER" else "NEAR"
            "$key:$state"
        }

        return BudgetAlertSummary(
            items = flagged,
            hasOverBudget = flagged.any { it.status.overBudget },
            topItem = flagged.first(),
            fingerprint = fingerprint
        )
    }

    fun summarizeSavingsGoals(goalProjections: List<GoalProjectionItem>): SavingsGoalsDashboardSummary? {
        if (goalProjections.isEmpty()) return null

        val totalTarget = goalProjections.sumOf { it.goal.targetAmount.coerceAtLeast(0.0) }
        val totalSaved = goalProjections.sumOf { it.goal.currentAmount.coerceAtLeast(0.0) }
        val totalRemaining = goalProjections.sumOf { it.remainingAmount.coerceAtLeast(0.0) }
        val aggregateProgressPct = if (totalTarget > 0.0) {
            ((totalSaved / totalTarget) * 100.0).coerceIn(0.0, 100.0)
        } else {
            0.0
        }
        val completedCount = goalProjections.count { it.remainingAmount <= 0.0 && it.goal.targetAmount > 0.0 }

        val incomplete = goalProjections.filter { it.remainingAmount > 0.0 }
        val featuredGoal = if (incomplete.isNotEmpty()) {
            incomplete.sortedWith(
                compareByDescending<GoalProjectionItem> { it.goal.emergencyFund }
                    .thenByDescending { it.progressPct }
                    .thenBy { it.goal.targetDateMillis }
                    .thenBy { it.goal.title.lowercase() }
            ).first()
        } else {
            goalProjections.sortedWith(
                compareByDescending<GoalProjectionItem> { it.goal.emergencyFund }
                    .thenByDescending { it.progressPct }
                    .thenBy { it.goal.title.lowercase() }
            ).first()
        }

        return SavingsGoalsDashboardSummary(
            totalSaved = totalSaved,
            totalTarget = totalTarget,
            totalRemaining = totalRemaining,
            aggregateProgressPct = aggregateProgressPct,
            goalCount = goalProjections.size,
            completedCount = completedCount,
            featuredGoal = featuredGoal
        )
    }
}
