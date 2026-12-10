package com.example.domain.engine

import com.example.data.model.ContributionFrequency
import com.example.data.model.DebtAccount
import com.example.data.model.DebtStatus
import com.example.data.model.ForecastSnapshot
import com.example.data.model.InterestMethod
import com.example.data.model.ScenarioMode
import com.example.data.model.UpcomingObligation
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.roundToInt

data class LoanScheduleSummary(
    val monthlyPayment: Double,
    val totalInterest: Double,
    val totalBorrowingCost: Double,
    val estimatedMonthsRemaining: Int,
    val earlyPayoffMonths: Int,
    val earlyPayoffInterestSaved: Double,
    val earlyPayoffMonthsSaved: Int
)

data class DebtStrategyComparison(
    val snowballMonths: Int,
    val snowballTotalInterest: Double,
    val snowballOrder: List<String>,
    val avalancheMonths: Int,
    val avalancheTotalInterest: Double,
    val avalancheOrder: List<String>,
    val interestDifferenceSavedByAvalanche: Double
)

data class ForecastPoint(
    val dayOffset: Int,
    val label: String,
    val expectedBalance: Double,
    val bestCaseBalance: Double,
    val adverseBalance: Double
)

data class ForecastAnalysis(
    val horizonDays: Int,
    val baselineCash: Double,
    val projectedIncome: Double,
    val projectedExpenses: Double,
    val projectedObligations: Double,
    val projectedDebtPayments: Double,
    val projectedSavingsContributions: Double,
    val expectedEndingCash: Double,
    val bestCaseEndingCash: Double,
    val adverseEndingCash: Double,
    val firstExpectedShortageDay: Int?,
    val firstAdverseShortageDay: Int?,
    val points: List<ForecastPoint>,
    val dataCoverageLabel: String,
    val assumptions: List<String>,
    val limitationsNote: String,
    val latestComparisonVariance: Double?
)

object DebtAndForecastEngine {

    fun calculateLoanSummary(
        principal: Double,
        annualRatePct: Double,
        durationMonths: Int,
        fees: Double,
        method: InterestMethod,
        extraMonthlyPayment: Double = 0.0
    ): LoanScheduleSummary {
        if (principal <= 0.0 || durationMonths <= 0) {
            return LoanScheduleSummary(0.0, 0.0, fees, 0, 0, 0.0, 0)
        }
        val monthlyRate = (annualRatePct / 100.0) / 12.0
        val baseMonthlyPayment: Double
        val baseTotalInterest: Double

        if (method == InterestMethod.FLAT_RATE) {
            baseTotalInterest = principal * (annualRatePct / 100.0) * (durationMonths / 12.0)
            baseMonthlyPayment = (principal + baseTotalInterest) / durationMonths
        } else {
            baseMonthlyPayment = if (monthlyRate <= 0.0) {
                principal / durationMonths
            } else {
                val factor = (1.0 + monthlyRate).pow(durationMonths)
                principal * (monthlyRate * factor) / (factor - 1.0)
            }
            baseTotalInterest = (baseMonthlyPayment * durationMonths - principal).coerceAtLeast(0.0)
        }

        val totalCost = principal + baseTotalInterest + fees

        // Simulate early payoff using reducing monthly progression
        var remaining = principal
        var earlyMonths = 0
        var earlyInterest = 0.0
        val acceleratedPayment = baseMonthlyPayment + extraMonthlyPayment.coerceAtLeast(0.0)
        if (acceleratedPayment > 0.0) {
            while (remaining > 0.01 && earlyMonths < 600) {
                val interestForMonth = if (method == InterestMethod.FLAT_RATE) {
                    (baseTotalInterest / durationMonths) * (remaining / principal).coerceIn(0.0, 1.0)
                } else {
                    remaining * monthlyRate
                }
                val principalPaid = (acceleratedPayment - interestForMonth).coerceAtLeast(0.01)
                if (principalPaid <= 0.0) break
                val actualPrincipal = minOf(remaining, principalPaid)
                earlyInterest += interestForMonth
                remaining -= actualPrincipal
                earlyMonths++
            }
        } else {
            earlyMonths = durationMonths
            earlyInterest = baseTotalInterest
        }

        val interestSaved = (baseTotalInterest - earlyInterest).coerceAtLeast(0.0)
        val monthsSaved = (durationMonths - earlyMonths).coerceAtLeast(0)

        return LoanScheduleSummary(
            monthlyPayment = baseMonthlyPayment,
            totalInterest = baseTotalInterest,
            totalBorrowingCost = totalCost,
            estimatedMonthsRemaining = durationMonths,
            earlyPayoffMonths = earlyMonths,
            earlyPayoffInterestSaved = interestSaved,
            earlyPayoffMonthsSaved = monthsSaved
        )
    }

    fun compareSnowballVsAvalanche(
        debts: List<DebtAccount>,
        extraMonthlyBudget: Double = 0.0
    ): DebtStrategyComparison {
        val active = debts.filter { it.resolvedStatus == DebtStatus.ACTIVE && it.outstandingPrincipal > 0.0 }
        if (active.isEmpty()) {
            return DebtStrategyComparison(0, 0.0, emptyList(), 0, 0.0, emptyList(), 0.0)
        }

        val snowballOrder = active.sortedBy { it.outstandingPrincipal }
        val avalancheOrder = active.sortedByDescending { it.annualInterestRate }

        val (snowMonths, snowInt) = simulatePayoffStrategy(snowballOrder, extraMonthlyBudget)
        val (avaMonths, avaInt) = simulatePayoffStrategy(avalancheOrder, extraMonthlyBudget)

        return DebtStrategyComparison(
            snowballMonths = snowMonths,
            snowballTotalInterest = snowInt,
            snowballOrder = snowballOrder.map { it.lender },
            avalancheMonths = avaMonths,
            avalancheTotalInterest = avaInt,
            avalancheOrder = avalancheOrder.map { it.lender },
            interestDifferenceSavedByAvalanche = (snowInt - avaInt).coerceAtLeast(0.0)
        )
    }

    private fun simulatePayoffStrategy(
        orderedDebts: List<DebtAccount>,
        extraMonthlyBudget: Double
    ): Pair<Int, Double> {
        val balances = orderedDebts.map { it.outstandingPrincipal }.toMutableList()
        val monthlyMinimums = orderedDebts.map { debt ->
            val raw = if (debt.repaymentAmount > 0.0) debt.repaymentAmount
            else calculateLoanSummary(
                debt.outstandingPrincipal,
                debt.annualInterestRate,
                debt.durationMonths,
                0.0,
                debt.resolvedMethod
            ).monthlyPayment
            if (debt.resolvedFrequency == ContributionFrequency.WEEKLY) raw * 4.33 else raw
        }
        val totalMonthlyOutlay = monthlyMinimums.sum() + extraMonthlyBudget.coerceAtLeast(0.0)

        var months = 0
        var totalInterest = 0.0
        while (balances.any { it > 0.01 } && months < 360) {
            months++
            // Accrue monthly interest
            for (i in orderedDebts.indices) {
                if (balances[i] <= 0.01) continue
                val rate = (orderedDebts[i].annualInterestRate / 100.0) / 12.0
                val interest = balances[i] * rate
                totalInterest += interest
                balances[i] += interest
            }

            var availableBudget = totalMonthlyOutlay
            // Pay minimums first
            for (i in orderedDebts.indices) {
                if (balances[i] <= 0.01) continue
                val payment = minOf(balances[i], monthlyMinimums[i], availableBudget)
                balances[i] -= payment
                availableBudget -= payment
            }
            // Roll remaining budget into target debt according to strategy order
            for (i in orderedDebts.indices) {
                if (balances[i] <= 0.01 || availableBudget <= 0.01) continue
                val extra = minOf(balances[i], availableBudget)
                balances[i] -= extra
                availableBudget -= extra
            }
        }
        return months to totalInterest
    }

    fun generateForecast(
        summary: CommandCenterSummary,
        obligations: List<UpcomingObligation>,
        debts: List<DebtAccount>,
        horizonDays: Int,
        incomeAdjustmentPct: Double = 0.0,
        expenseAdjustmentPct: Double = 0.0,
        snapshots: List<ForecastSnapshot> = emptyList(),
        transactionCount: Int = 0
    ): ForecastAnalysis {
        val safeDays = horizonDays.coerceIn(7, 365)
        val monthsFactor = safeDays / 30.0

        val baseMonthlyIncome = if (summary.monthlyAvgIncome > 0.0) {
            summary.monthlyAvgIncome
        } else {
            summary.monthlyExpectedIncome
        }
        val adjustedMonthlyIncome = baseMonthlyIncome * (1.0 + incomeAdjustmentPct / 100.0)

        val baseMonthlyExpense = summary.monthlyAvgExpenditure
        val adjustedMonthlyExpense = baseMonthlyExpense * (1.0 + expenseAdjustmentPct / 100.0)

        val monthlyDebtOutflow = debts
            .filter { it.resolvedStatus == DebtStatus.ACTIVE }
            .sumOf {
                if (it.resolvedFrequency == ContributionFrequency.WEEKLY) it.repaymentAmount * 4.33
                else it.repaymentAmount
            }

        val monthlyGoalContributions = summary.goalProjections.sumOf {
            val g = it.goal
            if (g.resolvedFrequency == ContributionFrequency.WEEKLY) g.plannedContribution * 4.33
            else g.plannedContribution
        }

        val upcomingObligationsInHorizon = obligations
            .filter { !it.paid }
            .sumOf {
                when (it.resolvedFrequency.name) {
                    "ONE_TIME" -> it.amount
                    "WEEKLY" -> it.amount * (safeDays / 7.0)
                    "QUARTERLY" -> it.amount * (safeDays / 90.0)
                    "YEARLY" -> it.amount * (safeDays / 365.0)
                    else -> it.amount * monthsFactor
                }
            }

        val projectedIncome = adjustedMonthlyIncome * monthsFactor
        val projectedExpenses = adjustedMonthlyExpense * monthsFactor
        val projectedDebt = monthlyDebtOutflow * monthsFactor
        val projectedSavings = monthlyGoalContributions * monthsFactor

        val steps = 6
        val points = mutableListOf<ForecastPoint>()
        var expectedShortageDay: Int? = null
        var adverseShortageDay: Int? = null

        val netExpectedTotal = projectedIncome - projectedExpenses - projectedDebt
        val netBestTotal = (projectedIncome * 1.12) - (projectedExpenses * 0.90) - projectedDebt
        val netAdverseTotal = (projectedIncome * 0.80) - (projectedExpenses * 1.15) - projectedDebt

        for (step in 0..steps) {
            val fraction = step.toDouble() / steps.toDouble()
            val day = (safeDays * fraction).roundToInt()
            val expBal = summary.availableCash + netExpectedTotal * fraction
            val bestBal = summary.availableCash + netBestTotal * fraction
            val advBal = summary.availableCash + netAdverseTotal * fraction

            if (expBal < 0.0 && expectedShortageDay == null && day > 0) expectedShortageDay = day
            if (advBal < 0.0 && adverseShortageDay == null && day > 0) adverseShortageDay = day

            points += ForecastPoint(
                dayOffset = day,
                label = if (day == 0) "Now" else "D$day",
                expectedBalance = expBal,
                bestCaseBalance = bestBal,
                adverseBalance = advBal
            )
        }

        val coverage = when {
            transactionCount >= 15 -> "High historical coverage ($transactionCount transactions)"
            transactionCount >= 5 -> "Moderate coverage ($transactionCount transactions)"
            else -> "Low coverage — forecasts rely heavily on stated income/obligations"
        }

        val assumptions = listOf(
            "Baseline liquid cash: ${LocaleFormatter.formatMoney(summary.availableCash)}",
            "Projected monthly income: ${LocaleFormatter.formatMoney(adjustedMonthlyIncome)} (${incomeAdjustmentPct.roundToInt()}% adj.)",
            "Projected monthly expenses: ${LocaleFormatter.formatMoney(adjustedMonthlyExpense)} (${expenseAdjustmentPct.roundToInt()}% adj.)",
            "Scheduled debt service: ${LocaleFormatter.formatMoney(monthlyDebtOutflow)}/mo",
            "Best case assumes +12% income & -10% discretionary spend; Adverse assumes -20% income & +15% costs."
        )

        val latestComparisonVariance = snapshots.firstOrNull()?.let { snap ->
            summary.availableCash - snap.projectedEndingCash
        }

        return ForecastAnalysis(
            horizonDays = safeDays,
            baselineCash = summary.availableCash,
            projectedIncome = projectedIncome,
            projectedExpenses = projectedExpenses,
            projectedObligations = upcomingObligationsInHorizon,
            projectedDebtPayments = projectedDebt,
            projectedSavingsContributions = projectedSavings,
            expectedEndingCash = summary.availableCash + netExpectedTotal,
            bestCaseEndingCash = summary.availableCash + netBestTotal,
            adverseEndingCash = summary.availableCash + netAdverseTotal,
            firstExpectedShortageDay = expectedShortageDay,
            firstAdverseShortageDay = adverseShortageDay,
            points = points,
            dataCoverageLabel = coverage,
            assumptions = assumptions,
            limitationsNote = "Forecasts model linear cash-flow trajectories and do not guarantee future income, unexpected emergencies, or variable market returns.",
            latestComparisonVariance = latestComparisonVariance
        )
    }
}
