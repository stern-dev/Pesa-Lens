package com.example

import com.example.data.model.BudgetPeriod
import com.example.data.model.BudgetPlan
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionType
import com.example.domain.engine.BudgetStatusItem
import com.example.domain.engine.DashboardPeriod
import com.example.domain.engine.FinancialAnalyticsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetAlertEvaluatorTest {

    @Test
    fun evaluateBudgetAlerts_returnsNull_whenEmptyOrAllBelowThreshold() {
        assertNull(FinancialAnalyticsEngine.evaluateBudgetAlerts(emptyList()))

        val statuses = listOf(
            BudgetStatusItem(
                budget = BudgetPlan(
                    id = "b_food",
                    category = "Food",
                    limitAmount = 20_000.0,
                    alertThresholdPct = 85
                ),
                actualSpent = 15_000.0,
                priorMonthSpent = 12_000.0,
                usagePct = 75.0,
                overBudget = false,
                nearThreshold = false
            ),
            BudgetStatusItem(
                budget = BudgetPlan(
                    id = "b_zero",
                    category = "Misc",
                    limitAmount = 0.0,
                    alertThresholdPct = 80
                ),
                actualSpent = 5_000.0,
                priorMonthSpent = 0.0,
                usagePct = 0.0,
                overBudget = true,
                nearThreshold = true
            )
        )

        assertNull(FinancialAnalyticsEngine.evaluateBudgetAlerts(statuses))
    }

    @Test
    fun evaluateBudgetAlerts_flagsDefault80PercentEvenWithHigherCustomThreshold() {
        val status = BudgetStatusItem(
            budget = BudgetPlan(
                id = "b_housing",
                category = "Housing",
                limitAmount = 50_000.0,
                alertThresholdPct = 95
            ),
            actualSpent = 41_000.0,
            priorMonthSpent = 40_000.0,
            usagePct = 82.0,
            overBudget = false,
            nearThreshold = false
        )

        val alert = FinancialAnalyticsEngine.evaluateBudgetAlerts(listOf(status))
        assertNotNull(alert)
        assertFalse(alert!!.hasOverBudget)
        assertEquals(1, alert.items.size)
        assertEquals("Housing", alert.topItem.status.budget.category)
        assertFalse(alert.topItem.triggeredByCustomThreshold)
    }

    @Test
    fun evaluateBudgetAlerts_flagsLowerCustomThresholdBefore80Percent() {
        val status = BudgetStatusItem(
            budget = BudgetPlan(
                id = "b_ent",
                category = "Entertainment",
                limitAmount = 10_000.0,
                alertThresholdPct = 75
            ),
            actualSpent = 7_600.0,
            priorMonthSpent = 6_000.0,
            usagePct = 76.0,
            overBudget = false,
            nearThreshold = true
        )

        val alert = FinancialAnalyticsEngine.evaluateBudgetAlerts(listOf(status))
        assertNotNull(alert)
        assertEquals(1, alert!!.items.size)
        assertTrue(alert.topItem.triggeredByCustomThreshold)
        assertFalse(alert.hasOverBudget)
    }

    @Test
    fun evaluateBudgetAlerts_prioritizesOverBudgetThenDescendingUsagePct_andUpdatesFingerprint() {
        val nearHigh = BudgetStatusItem(
            budget = BudgetPlan(id = "b1", category = "Utilities", limitAmount = 10_000.0, alertThresholdPct = 85),
            actualSpent = 9_600.0,
            priorMonthSpent = 8_000.0,
            usagePct = 96.0,
            overBudget = false,
            nearThreshold = true
        )
        val near80 = BudgetStatusItem(
            budget = BudgetPlan(id = "b2", category = "Transport", limitAmount = 10_000.0, alertThresholdPct = 90),
            actualSpent = 8_100.0,
            priorMonthSpent = 7_500.0,
            usagePct = 81.0,
            overBudget = false,
            nearThreshold = false
        )
        val over = BudgetStatusItem(
            budget = BudgetPlan(id = "b3", category = "Food", limitAmount = 20_000.0, alertThresholdPct = 80),
            actualSpent = 20_400.0,
            priorMonthSpent = 18_000.0,
            usagePct = 102.0,
            overBudget = true,
            nearThreshold = true
        )

        val initialSummary = FinancialAnalyticsEngine.evaluateBudgetAlerts(listOf(near80, nearHigh))!!
        assertFalse(initialSummary.hasOverBudget)
        assertEquals(listOf("Utilities", "Transport"), initialSummary.items.map { it.status.budget.category })

        val escalatedSummary = FinancialAnalyticsEngine.evaluateBudgetAlerts(listOf(near80, nearHigh, over))!!
        assertTrue(escalatedSummary.hasOverBudget)
        assertEquals(listOf("Food", "Utilities", "Transport"), escalatedSummary.items.map { it.status.budget.category })
        assertNotEquals(initialSummary.fingerprint, escalatedSummary.fingerprint)

        // Transitioning an already flagged item from NEAR to OVER also updates fingerprint
        val utilitiesOver = nearHigh.copy(actualSpent = 10_500.0, usagePct = 105.0, overBudget = true)
        val stateChangedSummary = FinancialAnalyticsEngine.evaluateBudgetAlerts(listOf(near80, utilitiesOver))!!
        assertNotEquals(initialSummary.fingerprint, stateChangedSummary.fingerprint)
    }

    @Test
    fun computeSummary_and_evaluateBudgetAlerts_workEndToEnd() {
        val now = System.currentTimeMillis()
        val budgets = listOf(
            BudgetPlan(
                id = "b_food",
                category = "Food",
                limitAmount = 10_000.0,
                periodType = BudgetPeriod.MONTHLY.name,
                alertThresholdPct = 90
            ),
            BudgetPlan(
                id = "b_ent",
                category = "Entertainment",
                limitAmount = 10_000.0,
                periodType = BudgetPeriod.MONTHLY.name,
                alertThresholdPct = 70
            ),
            BudgetPlan(
                id = "b_safe",
                category = "Health",
                limitAmount = 10_000.0,
                periodType = BudgetPeriod.MONTHLY.name,
                alertThresholdPct = 80
            )
        )
        val transactions = listOf(
            FinancialTransaction(
                id = "t1",
                dateMillis = now - 3_600_000L,
                description = "Groceries",
                amount = 8_200.0,
                txType = TransactionType.EXPENSE.name,
                category = "Food"
            ),
            FinancialTransaction(
                id = "t2",
                dateMillis = now - 1_800_000L,
                description = "Cinema",
                amount = 7_300.0,
                txType = TransactionType.EXPENSE.name,
                category = "Entertainment"
            ),
            FinancialTransaction(
                id = "t3",
                dateMillis = now - 900_000L,
                description = "Pharmacy",
                amount = 2_000.0,
                txType = TransactionType.EXPENSE.name,
                category = "Health"
            )
        )

        val summary = FinancialAnalyticsEngine.computeSummary(
            accounts = listOf(FinancialAccount(id = "a1", name = "M-PESA", balance = 35_000.0)),
            transactions = transactions,
            incomeSources = emptyList(),
            budgets = budgets,
            savingsGoals = emptyList(),
            obligations = emptyList(),
            debts = emptyList(),
            period = DashboardPeriod.THIS_MONTH,
            nowMillis = now
        )

        val alert = FinancialAnalyticsEngine.evaluateBudgetAlerts(summary.budgetStatuses)
        assertNotNull(alert)
        assertEquals(2, alert!!.items.size)
        assertEquals("Food", alert.items[0].status.budget.category)
        assertFalse(alert.items[0].triggeredByCustomThreshold)
        assertEquals("Entertainment", alert.items[1].status.budget.category)
        assertTrue(alert.items[1].triggeredByCustomThreshold)
    }
}
