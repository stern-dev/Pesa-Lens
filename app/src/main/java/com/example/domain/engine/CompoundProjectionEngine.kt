package com.example.domain.engine

import com.example.data.model.ContributionFrequency
import com.example.data.model.GoalType
import com.example.data.model.SavingsGoal
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.round

data class CompoundProjectionInput(
    val initialPrincipal: Double = 50_000.0,
    val monthlyContribution: Double = 10_000.0,
    val annualRatePct: Double = 10.5,
    val years: Int = 5
)

data class CompoundMilestoneRow(
    val monthIndex: Int,
    val yearNumber: Int,
    val monthOfYear: Int,
    val startingBalance: Double,
    val contribution: Double,
    val interestEarned: Double,
    val endingBalance: Double,
    val cumulativePrincipal: Double,
    val cumulativeInterest: Double
)

data class CompoundProjectionResult(
    val input: CompoundProjectionInput,
    val totalMonths: Int,
    val finalBalance: Double,
    val totalPrincipalContributed: Double,
    val totalInterestEarned: Double,
    val interestSharePct: Double,
    val growthMultiple: Double,
    val interestCrossedContributionMonth: Int?,
    val doubledPrincipalMonth: Int?,
    val monthlySchedule: List<CompoundMilestoneRow>,
    val yearlyMilestones: List<CompoundMilestoneRow>
)

object CompoundProjectionEngine {

    fun calculate(input: CompoundProjectionInput): CompoundProjectionResult {
        val safePrincipal = input.initialPrincipal.coerceAtLeast(0.0)
        val safeMonthly = input.monthlyContribution.coerceAtLeast(0.0)
        val safeRatePct = input.annualRatePct.coerceIn(0.0, 100.0)
        val safeYears = input.years.coerceIn(1, 40)
        val totalMonths = safeYears * 12
        val monthlyRate = (safeRatePct / 100.0) / 12.0

        val schedule = ArrayList<CompoundMilestoneRow>(totalMonths)
        var balance = safePrincipal
        var cumPrincipal = safePrincipal
        var cumInterest = 0.0
        var crossedContributionMonth: Int? = null
        var doubledPrincipalMonth: Int? = null

        for (m in 1..totalMonths) {
            val starting = balance
            val interest = starting * monthlyRate
            val ending = starting + interest + safeMonthly
            cumPrincipal += safeMonthly
            cumInterest += interest
            balance = ending

            if (crossedContributionMonth == null && safeMonthly > 0.0 && interest >= safeMonthly) {
                crossedContributionMonth = m
            }
            if (doubledPrincipalMonth == null && cumPrincipal > 0.0 && ending >= cumPrincipal * 2.0) {
                doubledPrincipalMonth = m
            }

            schedule.add(
                CompoundMilestoneRow(
                    monthIndex = m,
                    yearNumber = ((m - 1) / 12) + 1,
                    monthOfYear = ((m - 1) % 12) + 1,
                    startingBalance = starting,
                    contribution = safeMonthly,
                    interestEarned = interest,
                    endingBalance = ending,
                    cumulativePrincipal = cumPrincipal,
                    cumulativeInterest = cumInterest
                )
            )
        }

        val finalBalance = schedule.lastOrNull()?.endingBalance ?: safePrincipal
        val interestSharePct = if (finalBalance > 0.0) {
            ((cumInterest / finalBalance) * 100.0).coerceIn(0.0, 100.0)
        } else {
            0.0
        }
        val growthMultiple = if (cumPrincipal > 0.0) finalBalance / cumPrincipal else 1.0
        val yearly = schedule.filter { it.monthIndex % 12 == 0 }

        return CompoundProjectionResult(
            input = CompoundProjectionInput(
                initialPrincipal = safePrincipal,
                monthlyContribution = safeMonthly,
                annualRatePct = safeRatePct,
                years = safeYears
            ),
            totalMonths = totalMonths,
            finalBalance = finalBalance,
            totalPrincipalContributed = cumPrincipal,
            totalInterestEarned = cumInterest,
            interestSharePct = interestSharePct,
            growthMultiple = growthMultiple,
            interestCrossedContributionMonth = crossedContributionMonth,
            doubledPrincipalMonth = doubledPrincipalMonth,
            monthlySchedule = schedule,
            yearlyMilestones = yearly
        )
    }

    fun buildGoalDraft(
        result: CompoundProjectionResult,
        nowMillis: Long = System.currentTimeMillis(),
        timezoneId: String = "Africa/Nairobi"
    ): SavingsGoal {
        val tz = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        val targetMillis = Calendar.getInstance(tz).apply {
            timeInMillis = nowMillis
            add(Calendar.YEAR, result.input.years.coerceIn(1, 40))
        }.timeInMillis

        val rateLabel = String.format(Locale.US, "%.1f", result.input.annualRatePct)
        return SavingsGoal(
            title = "Compound Plan (${result.input.years}Y @ $rateLabel%)",
            goalType = GoalType.CUSTOM.name,
            targetAmount = round(result.finalBalance).coerceAtLeast(1.0),
            currentAmount = round(result.input.initialPrincipal).coerceAtLeast(0.0),
            targetDateMillis = targetMillis,
            frequency = ContributionFrequency.MONTHLY.name,
            plannedContribution = round(result.input.monthlyContribution).coerceAtLeast(0.0),
            emergencyFund = false
        )
    }

    fun buildScheduleCsv(
        result: CompoundProjectionResult,
        currencyCode: String = "KES"
    ): String {
        val sb = StringBuilder()
        sb.appendLine(
            "Month,Year,Month of Year,Starting Balance ($currencyCode),Monthly Contribution ($currencyCode),Interest Earned ($currencyCode),Ending Balance ($currencyCode),Cumulative Principal ($currencyCode),Cumulative Interest ($currencyCode)"
        )
        result.monthlySchedule.forEach { row ->
            sb.appendLine(
                listOf(
                    row.monthIndex.toString(),
                    row.yearNumber.toString(),
                    row.monthOfYear.toString(),
                    formatCsvNum(row.startingBalance),
                    formatCsvNum(row.contribution),
                    formatCsvNum(row.interestEarned),
                    formatCsvNum(row.endingBalance),
                    formatCsvNum(row.cumulativePrincipal),
                    formatCsvNum(row.cumulativeInterest)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private fun formatCsvNum(value: Double): String = String.format(Locale.US, "%.2f", value)
}
