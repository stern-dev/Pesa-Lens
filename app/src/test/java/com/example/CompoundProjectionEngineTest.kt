package com.example

import com.example.data.model.ContributionFrequency
import com.example.domain.engine.CompoundProjectionEngine
import com.example.domain.engine.CompoundProjectionInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class CompoundProjectionEngineTest {

    @Test
    fun calculate_matchesClosedFormMonthlyCompoundingWithDeposits() {
        val principal = 50_000.0
        val monthly = 10_000.0
        val annualRate = 12.0
        val years = 5
        val months = years * 12
        val i = (annualRate / 100.0) / 12.0

        val result = CompoundProjectionEngine.calculate(
            CompoundProjectionInput(
                initialPrincipal = principal,
                monthlyContribution = monthly,
                annualRatePct = annualRate,
                years = years
            )
        )

        val expectedFv = principal * (1.0 + i).pow(months) + monthly * (((1.0 + i).pow(months) - 1.0) / i)
        val expectedPrincipal = principal + monthly * months
        val expectedInterest = expectedFv - expectedPrincipal

        assertEquals(months, result.totalMonths)
        assertEquals(months, result.monthlySchedule.size)
        assertEquals(years, result.yearlyMilestones.size)
        assertEquals(expectedFv, result.finalBalance, 0.01)
        assertEquals(expectedPrincipal, result.totalPrincipalContributed, 0.01)
        assertEquals(expectedInterest, result.totalInterestEarned, 0.01)
        assertTrue(result.interestSharePct in 10.0..40.0)
        assertEquals(12, result.yearlyMilestones.first().monthIndex)
        assertEquals(60, result.yearlyMilestones.last().monthIndex)
    }

    @Test
    fun calculate_zeroRateProducesExactLinearSum_andZeroInterest() {
        val result = CompoundProjectionEngine.calculate(
            CompoundProjectionInput(
                initialPrincipal = 20_000.0,
                monthlyContribution = 5_000.0,
                annualRatePct = 0.0,
                years = 3
            )
        )

        assertEquals(36, result.totalMonths)
        assertEquals(200_000.0, result.finalBalance, 0.001)
        assertEquals(200_000.0, result.totalPrincipalContributed, 0.001)
        assertEquals(0.0, result.totalInterestEarned, 0.001)
        assertEquals(0.0, result.interestSharePct, 0.001)
        assertNull(result.interestCrossedContributionMonth)
    }

    @Test
    fun calculate_detectsMilestones_buildsGoalDraft_andFormatsCsv() {
        val result = CompoundProjectionEngine.calculate(
            CompoundProjectionInput(
                initialPrincipal = 100_000.0,
                monthlyContribution = 2_000.0,
                annualRatePct = 15.0,
                years = 10
            )
        )

        assertNotNull(result.interestCrossedContributionMonth)
        assertNotNull(result.doubledPrincipalMonth)

        val draft = CompoundProjectionEngine.buildGoalDraft(result, nowMillis = 1_700_000_000_000L, timezoneId = "Africa/Nairobi")
        assertEquals(100_000.0, draft.currentAmount, 1.0)
        assertEquals(2_000.0, draft.plannedContribution, 1.0)
        assertEquals(ContributionFrequency.MONTHLY, draft.resolvedFrequency)
        assertTrue(draft.targetAmount > result.totalPrincipalContributed)
        assertTrue(draft.targetDateMillis > 1_700_000_000_000L)

        val csv = CompoundProjectionEngine.buildScheduleCsv(result, "KES")
        val lines = csv.trim().lines()
        assertEquals(121, lines.size) // 1 header + 120 monthly rows
        assertTrue(lines.first().startsWith("Month,Year,Month of Year,Starting Balance (KES)"))
        assertTrue(lines[1].startsWith("1,1,1,100000.00,2000.00,"))
    }
}
