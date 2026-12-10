package com.example

import com.example.data.model.ContributionFrequency
import com.example.data.model.FinancialAccount
import com.example.data.model.GoalType
import com.example.data.model.SavingsGoal
import com.example.domain.engine.DashboardPeriod
import com.example.domain.engine.FinancialAnalyticsEngine
import com.example.domain.engine.GoalProjectionItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavingsGoalTrackerTest {

    @Test
    fun summarizeSavingsGoals_returnsNull_whenEmpty() {
        assertNull(FinancialAnalyticsEngine.summarizeSavingsGoals(emptyList()))
    }

    @Test
    fun summarizeSavingsGoals_computesAggregateAndPrioritizesIncompleteEmergencyGoal() {
        val now = 1_765_000_000_000L
        val goals = listOf(
            GoalProjectionItem(
                goal = SavingsGoal(
                    id = "g_laptop",
                    title = "Workstation Upgrade",
                    goalType = GoalType.ELECTRONICS.name,
                    targetAmount = 100_000.0,
                    currentAmount = 80_000.0,
                    targetDateMillis = now + 90L * 86_400_000L,
                    plannedContribution = 10_000.0,
                    emergencyFund = false
                ),
                progressPct = 80.0,
                remainingAmount = 20_000.0,
                projectedMonthsToComplete = 2,
                onTrack = true
            ),
            GoalProjectionItem(
                goal = SavingsGoal(
                    id = "g_emergency",
                    title = "6-Month Emergency Buffer",
                    goalType = GoalType.EMERGENCY_FUND.name,
                    targetAmount = 300_000.0,
                    currentAmount = 120_000.0,
                    targetDateMillis = now + 360L * 86_400_000L,
                    plannedContribution = 15_000.0,
                    emergencyFund = true
                ),
                progressPct = 40.0,
                remainingAmount = 180_000.0,
                projectedMonthsToComplete = 12,
                onTrack = true
            ),
            GoalProjectionItem(
                goal = SavingsGoal(
                    id = "g_done",
                    title = "School Fees Term 1",
                    goalType = GoalType.EDUCATION.name,
                    targetAmount = 50_000.0,
                    currentAmount = 50_000.0,
                    targetDateMillis = now + 30L * 86_400_000L,
                    plannedContribution = 10_000.0,
                    emergencyFund = false
                ),
                progressPct = 100.0,
                remainingAmount = 0.0,
                projectedMonthsToComplete = 0,
                onTrack = true
            )
        )

        val summary = FinancialAnalyticsEngine.summarizeSavingsGoals(goals)
        assertNotNull(summary)
        assertEquals(250_000.0, summary!!.totalSaved, 0.01)
        assertEquals(450_000.0, summary.totalTarget, 0.01)
        assertEquals(200_000.0, summary.totalRemaining, 0.01)
        assertEquals(55.55, summary.aggregateProgressPct, 0.1)
        assertEquals(3, summary.goalCount)
        assertEquals(1, summary.completedCount)
        assertEquals("g_emergency", summary.featuredGoal.goal.id)
    }

    @Test
    fun summarizeSavingsGoals_handlesAllCompletedAndZeroTargetSafely() {
        val completed = GoalProjectionItem(
            goal = SavingsGoal(
                id = "g1",
                title = "Land Deposit",
                goalType = GoalType.HOME.name,
                targetAmount = 200_000.0,
                currentAmount = 220_000.0
            ),
            progressPct = 100.0,
            remainingAmount = 0.0,
            projectedMonthsToComplete = 0,
            onTrack = true
        )

        val completedSummary = FinancialAnalyticsEngine.summarizeSavingsGoals(listOf(completed))
        assertNotNull(completedSummary)
        assertEquals(100.0, completedSummary!!.aggregateProgressPct, 0.01)
        assertEquals(1, completedSummary.completedCount)
        assertEquals("g1", completedSummary.featuredGoal.goal.id)

        val zeroTarget = GoalProjectionItem(
            goal = SavingsGoal(id = "g0", title = "Draft", targetAmount = 0.0, currentAmount = 0.0),
            progressPct = 0.0,
            remainingAmount = 0.0,
            projectedMonthsToComplete = null,
            onTrack = false
        )
        val zeroSummary = FinancialAnalyticsEngine.summarizeSavingsGoals(listOf(zeroTarget))
        assertNotNull(zeroSummary)
        assertEquals(0.0, zeroSummary!!.aggregateProgressPct, 0.01)
        assertEquals(0, zeroSummary.completedCount)
    }

    @Test
    fun computeSummary_and_summarizeSavingsGoals_workEndToEnd() {
        val now = System.currentTimeMillis()
        val goals = listOf(
            SavingsGoal(
                id = "g1",
                title = "Holiday Trip",
                goalType = GoalType.TRAVEL.name,
                targetAmount = 60_000.0,
                currentAmount = 30_000.0,
                targetDateMillis = now + 180L * 86_400_000L,
                frequency = ContributionFrequency.MONTHLY.name,
                plannedContribution = 10_000.0,
                emergencyFund = false
            ),
            SavingsGoal(
                id = "g2",
                title = "Solar Setup",
                goalType = GoalType.HOME.name,
                targetAmount = 140_000.0,
                currentAmount = 90_000.0,
                targetDateMillis = now + 180L * 86_400_000L,
                frequency = ContributionFrequency.MONTHLY.name,
                plannedContribution = 10_000.0,
                emergencyFund = false
            )
        )

        val commandCenter = FinancialAnalyticsEngine.computeSummary(
            accounts = listOf(FinancialAccount(id = "a1", name = "CIC MMF", balance = 120_000.0, includeInAvailableCash = false)),
            transactions = emptyList(),
            incomeSources = emptyList(),
            budgets = emptyList(),
            savingsGoals = goals,
            obligations = emptyList(),
            debts = emptyList(),
            period = DashboardPeriod.THIS_MONTH,
            nowMillis = now
        )

        val dashboardGoals = FinancialAnalyticsEngine.summarizeSavingsGoals(commandCenter.goalProjections)
        assertNotNull(dashboardGoals)
        assertEquals(120_000.0, dashboardGoals!!.totalSaved, 0.01)
        assertEquals(200_000.0, dashboardGoals.totalTarget, 0.01)
        assertEquals(60.0, dashboardGoals.aggregateProgressPct, 0.01)
        // Neither is emergency fund, so higher progressPct ("Solar Setup" ~64%) is featured
        assertEquals("g2", dashboardGoals.featuredGoal.goal.id)
        assertTrue(dashboardGoals.featuredGoal.onTrack)
    }
}
