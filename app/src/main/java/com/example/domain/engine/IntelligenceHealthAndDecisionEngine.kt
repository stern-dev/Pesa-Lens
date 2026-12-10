package com.example.domain.engine

import com.example.data.model.DebtAccount
import com.example.data.model.DebtStatus
import com.example.data.model.FinancialTransaction
import com.example.data.model.InterestMethod
import com.example.data.model.SimulationTemplate
import com.example.data.model.SimulationVerdict
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class InsightConfidence(val label: String) {
    HIGH("High confidence"),
    MEDIUM("Moderate confidence"),
    LOW("Limited data")
}

data class FinancialInsight(
    val id: String,
    val title: String,
    val explanation: String,
    val evidence: String,
    val timePeriod: String,
    val confidence: InsightConfidence,
    val suggestedNextStep: String,
    val dataSourcesUsed: List<String>,
    val severityAlert: Boolean = false
)

data class HealthDimensionResult(
    val key: String,
    val name: String,
    val weightPct: Int,
    val score: Int,
    val summary: String
)

data class FinancialHealthAssessment(
    val overallScore: Int,
    val bandLabel: String,
    val weightsVersion: Int,
    val dimensions: List<HealthDimensionResult>,
    val improvingFactors: List<String>,
    val reducingFactors: List<String>,
    val missingInformation: List<String>,
    val dataCoveragePct: Int,
    val methodologyNote: String
)

data class DecisionSimulationInput(
    val template: SimulationTemplate = SimulationTemplate.PURCHASE_AFFORDABILITY,
    val title: String = "Laptop Purchase",
    val primaryAmount: Double = 75_000.0,     // Purchase price / Loan principal / Shock % / Expense delta / Goal target / Extra debt payment
    val secondaryAmount: Double = 25_000.0,   // Deposit / Lump sum / Mitigation cut / Monthly contribution
    val durationMonths: Int = 6,              // Financing term / Shock duration / Horizon
    val interestRatePct: Double = 14.0,
    val feesAmount: Double = 0.0,
    val interestMethod: InterestMethod = InterestMethod.REDUCING_BALANCE
)

data class DecisionSimulationResult(
    val template: SimulationTemplate,
    val title: String,
    val verdict: SimulationVerdict,
    val baselineCash: Double,
    val postMoveCash: Double,
    val cashImpact: Double,
    val baselineMonthlySurplus: Double,
    val monthlySurplusDelta: Double,
    val postMoveMonthlySurplus: Double,
    val baselineRunwayMonths: Double,
    val newRunwayMonths: Double,
    val totalBorrowingCost: Double,
    val interestSaved: Double,
    val monthsSaved: Int,
    val assumptionsUsed: List<String>,
    val keyMetricsSummary: String
)

object IntelligenceHealthAndDecisionEngine {

    fun generateInsights(
        summary: CommandCenterSummary,
        transactions: List<FinancialTransaction>,
        debts: List<DebtAccount>,
        forecast: ForecastAnalysis,
        currencyCode: String = "KES"
    ): List<FinancialInsight> {
        val insights = mutableListOf<FinancialInsight>()

        if (transactions.size < 4) {
            insights += FinancialInsight(
                id = "insufficient_data",
                title = "Insufficient transaction history for deep trend detection",
                explanation = "PesaLens needs at least 4 recorded transactions across a multi-week period before computing reliable spending shifts or income volatility.",
                evidence = "Currently recorded: ${transactions.size} transactions.",
                timePeriod = "Current workspace",
                confidence = InsightConfidence.LOW,
                suggestedNextStep = "Import an M-PESA/bank CSV statement or add your recent income and expenses in Money Hub.",
                dataSourcesUsed = listOf("Transactions Registry")
            )
            return insights
        }

        // 1. Month-over-month spending change
        val trend = summary.monthlyTrend
        if (trend.size >= 2) {
            val current = trend.last()
            val prev = trend[trend.size - 2]
            if (prev.expenditure > 0.0 && current.expenditure > 0.0) {
                val pctChange = ((current.expenditure - prev.expenditure) / prev.expenditure) * 100.0
                if (pctChange >= 12.0) {
                    insights += FinancialInsight(
                        id = "spend_increase",
                        title = "Monthly spending is trending ${pctChange.roundToInt()}% higher",
                        explanation = "Expenditure in ${current.monthLabel} has climbed above ${prev.monthLabel}, compressing your operating surplus.",
                        evidence = "${current.monthLabel}: ${LocaleFormatter.formatMoney(current.expenditure, currencyCode)} vs ${prev.monthLabel}: ${LocaleFormatter.formatMoney(prev.expenditure, currencyCode)}.",
                        timePeriod = "${prev.monthLabel} – ${current.monthLabel}",
                        confidence = InsightConfidence.HIGH,
                        suggestedNextStep = "Inspect your top expense categories or test an Expense Shift in the Decision Room.",
                        dataSourcesUsed = listOf("Expense Transactions"),
                        severityAlert = true
                    )
                }
            }
        }

        // 2. Category overspending or rising budget pressure
        summary.budgetStatuses.firstOrNull { it.overBudget || it.nearThreshold }?.let { b ->
            val pct = b.usagePct.roundToInt()
            insights += FinancialInsight(
                id = "budget_pressure_${b.budget.category}",
                title = "${b.budget.category} budget at $pct% utilization",
                explanation = if (b.overBudget) {
                    "You have exceeded your planned ${b.budget.category} limit for this month."
                } else {
                    "Your ${b.budget.category} spending is approaching its alert threshold."
                },
                evidence = "Actual: ${LocaleFormatter.formatMoney(b.actualSpent, currencyCode)} vs Plan: ${LocaleFormatter.formatMoney(b.budget.limitAmount, currencyCode)}.",
                timePeriod = "This Month",
                confidence = InsightConfidence.HIGH,
                suggestedNextStep = "Reallocate from discretionary categories or adjust the ${b.budget.category} limit in Planning.",
                dataSourcesUsed = listOf("Transactions", "Budgets"),
                severityAlert = b.overBudget
            )
        }

        // 3. Debt-to-income ratio check
        val monthlyDebt = debts.filter { it.resolvedStatus == DebtStatus.ACTIVE }.sumOf { it.repaymentAmount }
        val baseIncome = maxOf(summary.monthlyAvgIncome, summary.monthlyExpectedIncome)
        if (baseIncome > 0.0 && monthlyDebt > 0.0) {
            val dtiPct = (monthlyDebt / baseIncome) * 100.0
            if (dtiPct >= 25.0) {
                insights += FinancialInsight(
                    id = "debt_burden",
                    title = "Debt repayments absorb ${dtiPct.roundToInt()}% of monthly income",
                    explanation = "A high debt-service ratio leaves less room for savings and increases vulnerability to income delays.",
                    evidence = "Monthly repayments: ${LocaleFormatter.formatMoney(monthlyDebt, currencyCode)} vs avg monthly income: ${LocaleFormatter.formatMoney(baseIncome, currencyCode)}.",
                    timePeriod = "Trailing 3 Months",
                    confidence = InsightConfidence.HIGH,
                    suggestedNextStep = "Run an Early Debt Payoff simulation in the Decision Room or compare Snowball vs Avalanche in Planning.",
                    dataSourcesUsed = listOf("Active Debts", "Income History"),
                    severityAlert = dtiPct >= 35.0
                )
            }
        }

        // 4. Cash-flow shortage risk from forecast
        if (forecast.firstAdverseShortageDay != null) {
            insights += FinancialInsight(
                id = "cash_shortage_risk",
                title = "Adverse cash-flow dip projected around Day ${forecast.firstAdverseShortageDay}",
                explanation = "If income dips by 20% or expenses rise by 15%, liquid cash may drop below zero within your ${forecast.horizonDays}-day horizon.",
                evidence = "Current liquid cash: ${LocaleFormatter.formatMoney(forecast.baselineCash, currencyCode)}; Adverse ending cash: ${LocaleFormatter.formatMoney(forecast.adverseEndingCash, currencyCode)}.",
                timePeriod = "Next ${forecast.horizonDays} Days",
                confidence = InsightConfidence.MEDIUM,
                suggestedNextStep = "Simulate an Income Shock in Decision Room or defer non-essential outlays.",
                dataSourcesUsed = listOf("Liquid Accounts", "Upcoming Obligations", "Forecast Engine"),
                severityAlert = true
            )
        }

        // 5. Duplicate transaction alert
        if (summary.duplicatePairs.isNotEmpty()) {
            val first = summary.duplicatePairs.first()
            insights += FinancialInsight(
                id = "duplicate_alert",
                title = "${summary.duplicatePairs.size} possible duplicate transaction(s) detected",
                explanation = "Similar entries within 48 hours may distort your monthly expense totals.",
                evidence = "${first.primary.description} (${LocaleFormatter.formatMoney(first.primary.amount, currencyCode)}) — ${first.reason}.",
                timePeriod = "Recent imports & manual entries",
                confidence = InsightConfidence.HIGH,
                suggestedNextStep = "Review and remove duplicate entries in Money Hub.",
                dataSourcesUsed = listOf("Transactions Registry")
            )
        }

        // 6. Income irregularity check
        val monthlyIncomes = trend.map { it.income }.filter { it > 0.0 }
        if (monthlyIncomes.size >= 2) {
            val mean = monthlyIncomes.average()
            val variance = monthlyIncomes.map { (it - mean) * (it - mean) }.average()
            val cv = if (mean > 0.0) sqrt(variance) / mean else 0.0
            if (cv >= 0.25) {
                insights += FinancialInsight(
                    id = "income_volatility",
                    title = "Income variability detected across recent months",
                    explanation = "Monthly inflows fluctuate noticeably (${(cv * 100).roundToInt()}% variation), making a larger liquid buffer valuable.",
                    evidence = "Observed monthly inflows range from ${LocaleFormatter.formatMoney(monthlyIncomes.min(), currencyCode)} to ${LocaleFormatter.formatMoney(monthlyIncomes.max(), currencyCode)}.",
                    timePeriod = "Last ${monthlyIncomes.size} active months",
                    confidence = InsightConfidence.MEDIUM,
                    suggestedNextStep = "Target at least 4–6 months of essential expenses in your Emergency Fund.",
                    dataSourcesUsed = listOf("Income Transactions")
                )
            }
        }

        // 7. Savings goal falling behind
        summary.goalProjections.firstOrNull { !it.onTrack && it.remainingAmount > 0.0 }?.let { g ->
            insights += FinancialInsight(
                id = "goal_behind_${g.goal.id}",
                title = "${g.goal.title} is trailing its target timeline",
                explanation = "At the current planned contribution rate, this goal is projected to finish after its target date.",
                evidence = "Remaining: ${LocaleFormatter.formatMoney(g.remainingAmount, currencyCode)}; Progress: ${g.progressPct.roundToInt()}%.",
                timePeriod = "Goal Horizon",
                confidence = InsightConfidence.MEDIUM,
                suggestedNextStep = "Increase planned contributions or extend the target date in Planning.",
                dataSourcesUsed = listOf("Savings Goals")
            )
        }

        if (insights.isEmpty()) {
            insights += FinancialInsight(
                id = "steady_state",
                title = "Cash flow and obligations are currently balanced",
                explanation = "No unusual spending spikes, budget overruns, or near-term cash-flow deficits were detected in your active records.",
                evidence = "Monthly avg income ${LocaleFormatter.formatMoney(summary.monthlyAvgIncome, currencyCode)} vs avg spend ${LocaleFormatter.formatMoney(summary.monthlyAvgExpenditure, currencyCode)}.",
                timePeriod = "Trailing 90 Days",
                confidence = InsightConfidence.MEDIUM,
                suggestedNextStep = "Use the Decision Room to test your next purchase, savings target, or loan choice.",
                dataSourcesUsed = listOf("Accounts", "Transactions", "Budgets", "Debts")
            )
        }
        return insights
    }

    fun assessFinancialHealth(
        summary: CommandCenterSummary,
        profile: UserProfile?,
        debts: List<DebtAccount>,
        obligationsCount: Int,
        paidObligationsCount: Int,
        transactionCount: Int
    ): FinancialHealthAssessment {
        val wCash = profile?.weightCashFlow ?: 25
        val wSavings = profile?.weightSavings ?: 20
        val wDebt = profile?.weightDebt ?: 20
        val wSpend = profile?.weightSpending ?: 15
        val wOblig = profile?.weightObligations ?: 10
        val wProgress = profile?.weightProgress ?: 10
        val totalW = (wCash + wSavings + wDebt + wSpend + wOblig + wProgress).coerceAtLeast(1)

        val baseIncome = maxOf(summary.monthlyAvgIncome, summary.monthlyExpectedIncome)
        val monthlySurplus = baseIncome - summary.monthlyAvgExpenditure

        val cashFlowScore = when {
            baseIncome <= 0.0 -> 35
            monthlySurplus / baseIncome >= 0.25 -> 92
            monthlySurplus / baseIncome >= 0.10 -> 78
            monthlySurplus >= 0.0 -> 62
            else -> 28
        }

        val runway = summary.emergencyFund.monthsCovered
        val savingsScore = when {
            runway >= 6.0 -> 95
            runway >= 3.0 -> 80
            runway >= 1.0 -> 58
            summary.totalSavings > 0.0 -> 40
            else -> 18
        }

        val monthlyDebt = debts.filter { it.resolvedStatus == DebtStatus.ACTIVE }.sumOf { it.repaymentAmount }
        val dti = if (baseIncome > 0.0) monthlyDebt / baseIncome else if (summary.totalDebt > 0.0) 0.5 else 0.0
        val debtScore = when {
            summary.totalDebt <= 0.0 -> 96
            dti <= 0.15 -> 84
            dti <= 0.30 -> 65
            dti <= 0.45 -> 42
            else -> 22
        }

        val overBudgets = summary.budgetStatuses.count { it.overBudget }
        val spendRatio = if (baseIncome > 0.0) summary.monthlyAvgExpenditure / baseIncome else 1.0
        val spendingScore = when {
            summary.budgetStatuses.isEmpty() && transactionCount < 4 -> 50
            overBudgets == 0 && spendRatio <= 0.70 -> 90
            overBudgets <= 1 && spendRatio <= 0.85 -> 74
            overBudgets <= 2 -> 54
            else -> 32
        }

        val obligScore = when {
            obligationsCount == 0 -> 70
            summary.availableCash >= summary.upcomingUnpaidObligationsTotal * 1.5 -> 90
            summary.availableCash >= summary.upcomingUnpaidObligationsTotal -> 72
            else -> 38
        }

        val goalAvgPct = if (summary.goalProjections.isNotEmpty()) {
            summary.goalProjections.map { it.progressPct }.average().roundToInt()
        } else 40
        val progressScore = goalAvgPct.coerceIn(25, 95)

        val dimensions = listOf(
            HealthDimensionResult("cashFlowStability", "Cash-flow stability", wCash, cashFlowScore,
                if (baseIncome > 0.0) "Operating margin ${(monthlySurplus / baseIncome * 100).roundToInt()}% of income" else "Add income history"),
            HealthDimensionResult("savingsResilience", "Savings resilience", wSavings, savingsScore,
                String.format(java.util.Locale.US, "%.1f months of essential expenses covered", runway)),
            HealthDimensionResult("debtBurden", "Debt burden", wDebt, debtScore,
                if (summary.totalDebt <= 0.0) "No active debt reported" else "Repayments ${(dti * 100).roundToInt()}% of monthly income"),
            HealthDimensionResult("spendingSustainability", "Spending sustainability", wSpend, spendingScore,
                if (summary.budgetStatuses.isEmpty()) "No budgets configured yet" else "$overBudgets budget(s) currently exceeded"),
            HealthDimensionResult("financialObligations", "Financial obligations", wOblig, obligScore,
                if (obligationsCount == 0) "No upcoming bills logged" else "$paidObligationsCount/$obligationsCount bills settled"),
            HealthDimensionResult("financialProgress", "Financial progress", wProgress, progressScore,
                if (summary.goalProjections.isEmpty()) "Set a savings goal to track momentum" else "Avg $goalAvgPct% toward savings goals")
        )

        val weightedSum = dimensions.sumOf { it.score * it.weightPct }
        val overall = (weightedSum.toDouble() / totalW.toDouble()).roundToInt().coerceIn(0, 100)

        val band = when {
            overall >= 80 -> "Resilient"
            overall >= 65 -> "Stable"
            overall >= 45 -> "Watchful"
            else -> "Vulnerable"
        }

        val improving = dimensions.filter { it.score >= 75 }.map { "${it.name}: ${it.summary}" }
        val reducing = dimensions.filter { it.score < 60 }.map { "${it.name}: ${it.summary}" }
        val missing = buildList {
            if (transactionCount < 5) add("At least 5 transactions needed for trend confidence")
            if (summary.budgetStatuses.isEmpty()) add("No category budgets defined")
            if (summary.goalProjections.isEmpty()) add("No savings goals configured")
            if (obligationsCount == 0) add("Upcoming recurring obligations not yet logged")
        }

        var coveragePoints = 0
        if (transactionCount >= 5) coveragePoints += 30 else if (transactionCount > 0) coveragePoints += 15
        if (baseIncome > 0.0) coveragePoints += 20
        if (summary.budgetStatuses.isNotEmpty()) coveragePoints += 20
        if (summary.goalProjections.isNotEmpty()) coveragePoints += 15
        if (obligationsCount > 0 || debts.isNotEmpty()) coveragePoints += 15

        return FinancialHealthAssessment(
            overallScore = overall,
            bandLabel = band,
            weightsVersion = profile?.healthWeightsVersion ?: 1,
            dimensions = dimensions,
            improvingFactors = improving,
            reducingFactors = reducing,
            missingInformation = missing,
            dataCoveragePct = coveragePoints.coerceIn(0, 100),
            methodologyNote = "Weighted diagnostic index (v${profile?.healthWeightsVersion ?: 1}) across 6 configurable dimensions. Informative self-assessment only — never a credit score."
        )
    }

    fun runDecisionSimulation(
        input: DecisionSimulationInput,
        summary: CommandCenterSummary,
        debts: List<DebtAccount>,
        currencyCode: String = "KES"
    ): DecisionSimulationResult {
        val baseCash = summary.availableCash
        val baseIncome = maxOf(summary.monthlyAvgIncome, summary.monthlyExpectedIncome)
        val baseDebtService = debts.filter { it.resolvedStatus == DebtStatus.ACTIVE }.sumOf { it.repaymentAmount }
        val baseSurplus = baseIncome - summary.monthlyAvgExpenditure - baseDebtService
        val baseEssential = summary.emergencyFund.monthlyEssentialExpenses.coerceAtLeast(1.0)
        val baseRunway = summary.emergencyFund.monthsCovered

        return when (input.template) {
            SimulationTemplate.PURCHASE_AFFORDABILITY -> {
                val price = input.primaryAmount.coerceAtLeast(0.0)
                val deposit = input.secondaryAmount.coerceIn(0.0, price)
                val financed = (price - deposit).coerceAtLeast(0.0)
                val term = input.durationMonths.coerceAtLeast(1)
                val loanCalc = if (financed > 0.0) {
                    DebtAndForecastEngine.calculateLoanSummary(
                        principal = financed,
                        annualRatePct = input.interestRatePct,
                        durationMonths = term,
                        fees = input.feesAmount,
                        method = input.interestMethod
                    )
                } else {
                    LoanScheduleSummary(0.0, 0.0, 0.0, 0, 0, 0.0, 0)
                }
                val immediateCashOut = deposit + input.feesAmount
                val postCash = baseCash - immediateCashOut
                val surplusDelta = -loanCalc.monthlyPayment
                val postSurplus = baseSurplus + surplusDelta
                val postReserves = (summary.emergencyFund.emergencyReserves - maxOf(0.0, immediateCashOut - baseCash)).coerceAtLeast(0.0)
                val newRunway = postReserves / baseEssential

                val verdict = when {
                    postCash < 0.0 || postSurplus < 0.0 -> SimulationVerdict.STRAINED
                    postCash < baseEssential * 0.5 || newRunway < 2.0 -> SimulationVerdict.CAUTION
                    else -> SimulationVerdict.AFFORDABLE
                }

                DecisionSimulationResult(
                    template = input.template,
                    title = input.title.ifBlank { "Purchase Affordability" },
                    verdict = verdict,
                    baselineCash = baseCash,
                    postMoveCash = postCash,
                    cashImpact = -immediateCashOut,
                    baselineMonthlySurplus = baseSurplus,
                    monthlySurplusDelta = surplusDelta,
                    postMoveMonthlySurplus = postSurplus,
                    baselineRunwayMonths = baseRunway,
                    newRunwayMonths = newRunway,
                    totalBorrowingCost = price + loanCalc.totalInterest + input.feesAmount,
                    interestSaved = 0.0,
                    monthsSaved = 0,
                    assumptionsUsed = listOf(
                        "Purchase price: ${LocaleFormatter.formatMoney(price, currencyCode)}, Upfront deposit: ${LocaleFormatter.formatMoney(deposit, currencyCode)}",
                        "Financed balance: ${LocaleFormatter.formatMoney(financed, currencyCode)} over $term mo @ ${input.interestRatePct}% (${input.interestMethod.label})",
                        "New monthly commitment: ${LocaleFormatter.formatMoney(loanCalc.monthlyPayment, currencyCode)}/mo"
                    ),
                    keyMetricsSummary = "Cash after deposit: ${LocaleFormatter.formatMoney(postCash, currencyCode)} | Monthly surplus after installment: ${LocaleFormatter.formatMoney(postSurplus, currencyCode)} | Total cost: ${LocaleFormatter.formatMoney(price + loanCalc.totalInterest + input.feesAmount, currencyCode)}"
                )
            }

            SimulationTemplate.LOAN_SIMULATOR -> {
                val principal = input.primaryAmount.coerceAtLeast(1.0)
                val extra = input.secondaryAmount.coerceAtLeast(0.0)
                val term = input.durationMonths.coerceAtLeast(1)
                val loanCalc = DebtAndForecastEngine.calculateLoanSummary(
                    principal = principal,
                    annualRatePct = input.interestRatePct,
                    durationMonths = term,
                    fees = input.feesAmount,
                    method = input.interestMethod,
                    extraMonthlyPayment = extra
                )
                val postSurplus = baseSurplus - loanCalc.monthlyPayment
                val verdict = when {
                    postSurplus < 0.0 -> SimulationVerdict.STRAINED
                    loanCalc.monthlyPayment > baseIncome * 0.30 && baseIncome > 0.0 -> SimulationVerdict.CAUTION
                    else -> SimulationVerdict.AFFORDABLE
                }
                DecisionSimulationResult(
                    template = input.template,
                    title = input.title.ifBlank { "Loan Simulation" },
                    verdict = verdict,
                    baselineCash = baseCash,
                    postMoveCash = baseCash + principal - input.feesAmount,
                    cashImpact = principal - input.feesAmount,
                    baselineMonthlySurplus = baseSurplus,
                    monthlySurplusDelta = -loanCalc.monthlyPayment,
                    postMoveMonthlySurplus = postSurplus,
                    baselineRunwayMonths = baseRunway,
                    newRunwayMonths = baseRunway,
                    totalBorrowingCost = loanCalc.totalBorrowingCost,
                    interestSaved = loanCalc.earlyPayoffInterestSaved,
                    monthsSaved = loanCalc.earlyPayoffMonthsSaved,
                    assumptionsUsed = listOf(
                        "Principal: ${LocaleFormatter.formatMoney(principal, currencyCode)}, Rate: ${input.interestRatePct}% p.a. (${input.interestMethod.label})",
                        "Duration: $term months, Upfront fees: ${LocaleFormatter.formatMoney(input.feesAmount, currencyCode)}",
                        "Extra monthly payment tested: ${LocaleFormatter.formatMoney(extra, currencyCode)}/mo"
                    ),
                    keyMetricsSummary = "Monthly payment: ${LocaleFormatter.formatMoney(loanCalc.monthlyPayment, currencyCode)} | Total interest: ${LocaleFormatter.formatMoney(loanCalc.totalInterest, currencyCode)} | Total cost: ${LocaleFormatter.formatMoney(loanCalc.totalBorrowingCost, currencyCode)}"
                )
            }

            SimulationTemplate.INCOME_SHOCK -> {
                val cutPct = input.primaryAmount.coerceIn(5.0, 100.0)
                val monthlyMitigationCut = input.secondaryAmount.coerceAtLeast(0.0)
                val months = input.durationMonths.coerceAtLeast(1)
                val monthlyDrop = baseIncome * (cutPct / 100.0)
                val netMonthlyDelta = -monthlyDrop + monthlyMitigationCut
                val postSurplus = baseSurplus + netMonthlyDelta
                val cumulativeCashChange = postSurplus * months
                val postCash = baseCash + cumulativeCashChange
                val newRunway = if (postSurplus < 0.0) {
                    (summary.emergencyFund.emergencyReserves / abs(postSurplus)).coerceAtMost(24.0)
                } else {
                    baseRunway
                }
                val verdict = when {
                    postCash < 0.0 || postSurplus < -baseEssential * 0.35 -> SimulationVerdict.STRAINED
                    postSurplus < 0.0 -> SimulationVerdict.CAUTION
                    else -> SimulationVerdict.AFFORDABLE
                }
                DecisionSimulationResult(
                    template = input.template,
                    title = input.title.ifBlank { "Income Shock (${cutPct.roundToInt()}% drop)" },
                    verdict = verdict,
                    baselineCash = baseCash,
                    postMoveCash = postCash,
                    cashImpact = cumulativeCashChange,
                    baselineMonthlySurplus = baseSurplus,
                    monthlySurplusDelta = netMonthlyDelta,
                    postMoveMonthlySurplus = postSurplus,
                    baselineRunwayMonths = baseRunway,
                    newRunwayMonths = newRunway,
                    totalBorrowingCost = 0.0,
                    interestSaved = 0.0,
                    monthsSaved = 0,
                    assumptionsUsed = listOf(
                        "Income reduction: ${cutPct.roundToInt()}% (${LocaleFormatter.formatMoney(monthlyDrop, currencyCode)}/mo) for $months months",
                        "Mitigation expense cutbacks: ${LocaleFormatter.formatMoney(monthlyMitigationCut, currencyCode)}/mo"
                    ),
                    keyMetricsSummary = "New monthly balance: ${LocaleFormatter.formatMoney(postSurplus, currencyCode)}/mo | Projected liquid cash after $months mo: ${LocaleFormatter.formatMoney(postCash, currencyCode)}"
                )
            }

            SimulationTemplate.EXPENSE_CHANGE -> {
                // primaryAmount > 0 means increase (e.g. rent hike +5,000); secondaryAmount is monthly savings offset
                val monthlyExpenseDelta = input.primaryAmount
                val months = input.durationMonths.coerceAtLeast(1)
                val surplusDelta = -monthlyExpenseDelta
                val postSurplus = baseSurplus + surplusDelta
                val cumulativeImpact = surplusDelta * months
                val postCash = baseCash + cumulativeImpact
                val newEssential = (baseEssential + monthlyExpenseDelta).coerceAtLeast(1.0)
                val newRunway = summary.emergencyFund.emergencyReserves / newEssential
                val verdict = when {
                    postSurplus < 0.0 -> SimulationVerdict.STRAINED
                    postSurplus < baseIncome * 0.10 -> SimulationVerdict.CAUTION
                    else -> SimulationVerdict.AFFORDABLE
                }
                DecisionSimulationResult(
                    template = input.template,
                    title = input.title.ifBlank { "Expense / Rent Shift" },
                    verdict = verdict,
                    baselineCash = baseCash,
                    postMoveCash = postCash,
                    cashImpact = cumulativeImpact,
                    baselineMonthlySurplus = baseSurplus,
                    monthlySurplusDelta = surplusDelta,
                    postMoveMonthlySurplus = postSurplus,
                    baselineRunwayMonths = baseRunway,
                    newRunwayMonths = newRunway,
                    totalBorrowingCost = 0.0,
                    interestSaved = 0.0,
                    monthsSaved = 0,
                    assumptionsUsed = listOf(
                        "Monthly cost change: ${LocaleFormatter.formatMoney(monthlyExpenseDelta, currencyCode, showPlusSign = true)}/mo over $months months",
                        "Updated monthly essential base: ${LocaleFormatter.formatMoney(newEssential, currencyCode)}/mo"
                    ),
                    keyMetricsSummary = "Monthly surplus shifts by ${LocaleFormatter.formatMoney(surplusDelta, currencyCode, showPlusSign = true)} | $months-mo cash effect: ${LocaleFormatter.formatMoney(cumulativeImpact, currencyCode, showPlusSign = true)}"
                )
            }

            SimulationTemplate.EMERGENCY_FUND -> {
                val targetMonths = input.primaryAmount.coerceIn(1.0, 24.0)
                val monthlyContribution = input.secondaryAmount.coerceAtLeast(500.0)
                val targetAmount = targetMonths * baseEssential
                val gap = (targetAmount - summary.emergencyFund.emergencyReserves).coerceAtLeast(0.0)
                val monthsNeeded = ceil(gap / monthlyContribution).toInt()
                val postSurplus = baseSurplus - monthlyContribution
                val verdict = when {
                    postSurplus < 0.0 -> SimulationVerdict.STRAINED
                    monthsNeeded > 18 -> SimulationVerdict.CAUTION
                    else -> SimulationVerdict.AFFORDABLE
                }
                DecisionSimulationResult(
                    template = input.template,
                    title = input.title.ifBlank { "${targetMonths.roundToInt()}-Month Emergency Fund" },
                    verdict = verdict,
                    baselineCash = baseCash,
                    postMoveCash = baseCash,
                    cashImpact = gap,
                    baselineMonthlySurplus = baseSurplus,
                    monthlySurplusDelta = -monthlyContribution,
                    postMoveMonthlySurplus = postSurplus,
                    baselineRunwayMonths = baseRunway,
                    newRunwayMonths = targetMonths,
                    totalBorrowingCost = targetAmount,
                    interestSaved = 0.0,
                    monthsSaved = monthsNeeded,
                    assumptionsUsed = listOf(
                        "Target: ${targetMonths.roundToInt()} months × ${LocaleFormatter.formatMoney(baseEssential, currencyCode)} essential/mo = ${LocaleFormatter.formatMoney(targetAmount, currencyCode)}",
                        "Current emergency reserves: ${LocaleFormatter.formatMoney(summary.emergencyFund.emergencyReserves, currencyCode)}",
                        "Monthly contribution: ${LocaleFormatter.formatMoney(monthlyContribution, currencyCode)}/mo -> $monthsNeeded months to target"
                    ),
                    keyMetricsSummary = "Funding gap: ${LocaleFormatter.formatMoney(gap, currencyCode)} | Time to target: $monthsNeeded months | Remaining monthly surplus: ${LocaleFormatter.formatMoney(postSurplus, currencyCode)}"
                )
            }

            SimulationTemplate.EARLY_DEBT_PAYOFF -> {
                val extraMonthly = input.primaryAmount.coerceAtLeast(0.0)
                val lumpSum = input.secondaryAmount.coerceAtLeast(0.0)
                val activeDebts = debts.filter { it.resolvedStatus == DebtStatus.ACTIVE && it.outstandingPrincipal > 0.0 }
                val totalRemainingPrincipal = (activeDebts.sumOf { it.outstandingPrincipal } - lumpSum).coerceAtLeast(0.0)
                val avgRate = if (activeDebts.isNotEmpty()) activeDebts.map { it.annualInterestRate }.average() else input.interestRatePct
                val term = activeDebts.maxOfOrNull { it.durationMonths } ?: input.durationMonths.coerceAtLeast(6)

                val baselineSim = DebtAndForecastEngine.compareSnowballVsAvalanche(activeDebts, extraMonthlyBudget = 0.0)
                val acceleratedSim = DebtAndForecastEngine.compareSnowballVsAvalanche(activeDebts, extraMonthlyBudget = extraMonthly)
                val singleCalc = DebtAndForecastEngine.calculateLoanSummary(
                    principal = totalRemainingPrincipal.coerceAtLeast(1.0),
                    annualRatePct = avgRate,
                    durationMonths = term,
                    fees = 0.0,
                    method = InterestMethod.REDUCING_BALANCE,
                    extraMonthlyPayment = extraMonthly
                )

                val intSaved = if (activeDebts.isNotEmpty()) {
                    (baselineSim.avalancheTotalInterest - acceleratedSim.avalancheTotalInterest).coerceAtLeast(0.0)
                } else singleCalc.earlyPayoffInterestSaved
                val mSaved = if (activeDebts.isNotEmpty()) {
                    (baselineSim.avalancheMonths - acceleratedSim.avalancheMonths).coerceAtLeast(0)
                } else singleCalc.earlyPayoffMonthsSaved

                val postCash = baseCash - lumpSum
                val postSurplus = baseSurplus - extraMonthly
                val verdict = when {
                    postCash < 0.0 || postSurplus < 0.0 -> SimulationVerdict.STRAINED
                    postCash < baseEssential -> SimulationVerdict.CAUTION
                    else -> SimulationVerdict.AFFORDABLE
                }

                DecisionSimulationResult(
                    template = input.template,
                    title = input.title.ifBlank { "Early Debt Payoff" },
                    verdict = verdict,
                    baselineCash = baseCash,
                    postMoveCash = postCash,
                    cashImpact = -lumpSum,
                    baselineMonthlySurplus = baseSurplus,
                    monthlySurplusDelta = -extraMonthly,
                    postMoveMonthlySurplus = postSurplus,
                    baselineRunwayMonths = baseRunway,
                    newRunwayMonths = if (postCash >= 0) (summary.emergencyFund.emergencyReserves / baseEssential) else 0.0,
                    totalBorrowingCost = totalRemainingPrincipal,
                    interestSaved = intSaved,
                    monthsSaved = mSaved,
                    assumptionsUsed = listOf(
                        "Active debt principal: ${LocaleFormatter.formatMoney(activeDebts.sumOf { it.outstandingPrincipal }, currencyCode)}",
                        "Extra monthly payment: ${LocaleFormatter.formatMoney(extraMonthly, currencyCode)}/mo, Upfront lump sum: ${LocaleFormatter.formatMoney(lumpSum, currencyCode)}"
                    ),
                    keyMetricsSummary = "Estimated interest saved: ${LocaleFormatter.formatMoney(intSaved, currencyCode)} | Time shaved: $mSaved months | Post-move cash: ${LocaleFormatter.formatMoney(postCash, currencyCode)}"
                )
            }
        }
    }
}
