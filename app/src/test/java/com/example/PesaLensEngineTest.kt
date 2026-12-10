package com.example

import com.example.data.model.AccountType
import com.example.data.model.AuditAction
import com.example.data.model.AuditTrailBuilder
import com.example.data.model.AuditTrailEntry
import com.example.data.model.AuditTrailFactory
import com.example.data.model.BudgetPeriod
import com.example.data.model.BudgetPlan
import com.example.data.model.DebtAccount
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.ImportFormat
import com.example.data.model.IncomeSource
import com.example.data.model.InterestMethod
import com.example.data.model.ObligationFrequency
import com.example.data.model.SavingsGoal
import com.example.data.model.SimulationTemplate
import com.example.data.model.SimulationVerdict
import com.example.data.model.TransactionSource
import com.example.data.model.TransactionType
import com.example.data.model.UpcomingObligation
import com.example.data.model.UserProfile
import com.example.domain.engine.DashboardPeriod
import com.example.domain.engine.DebtAndForecastEngine
import com.example.domain.engine.DecisionSimulationInput
import com.example.domain.engine.FinancialAnalyticsEngine
import com.example.domain.engine.InsightConfidence
import com.example.domain.engine.IntelligenceHealthAndDecisionEngine
import com.example.domain.engine.LocaleFormatter
import com.example.domain.importparser.StatementImportEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class PesaLensEngineTest {

    @Test
    fun localeFormatter_formatsKenyanConventionsAndOtherCurrencies() {
        assertEquals("KSh 75,000", LocaleFormatter.formatMoney(75000.0, "KES"))
        assertEquals("-KSh 5,250", LocaleFormatter.formatMoney(-5250.0, "KES"))
        assertEquals("+USh 12,000", LocaleFormatter.formatMoney(12000.0, "UGX", showPlusSign = true))
        assertEquals("TSh 1.50M", LocaleFormatter.formatCompactMoney(1_500_000.0, "TZS"))

        val cal = Calendar.getInstance(TimeZone.getTimeZone("Africa/Nairobi")).apply {
            set(2026, Calendar.DECEMBER, 5, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertEquals("05/12/2026", LocaleFormatter.formatDate(cal.timeInMillis, "dd/MM/yyyy", "Africa/Nairobi"))
    }

    @Test
    fun analyticsEngine_excludesTransfersSavingsAndDebtRepaymentsFromExpenseAndIncome() {
        val now = System.currentTimeMillis()
        val accounts = listOf(
            FinancialAccount(id = "a1", name = "M-PESA", accountType = AccountType.MPESA.name, balance = 40_000.0, includeInAvailableCash = true),
            FinancialAccount(id = "a2", name = "CIC MMF", accountType = AccountType.SACCO_MMF.name, balance = 90_000.0, includeInAvailableCash = false)
        )
        val transactions = listOf(
            FinancialTransaction(id = "t1", dateMillis = now - 10_000, description = "Salary", amount = 120_000.0, txType = TransactionType.INCOME.name, category = "Salary", accountId = "a1"),
            FinancialTransaction(id = "t2", dateMillis = now - 9_000, description = "Rent", amount = 30_000.0, txType = TransactionType.EXPENSE.name, category = "Housing", accountId = "a1", essential = true),
            FinancialTransaction(id = "t3", dateMillis = now - 8_000, description = "Move to Equity", amount = 20_000.0, txType = TransactionType.TRANSFER.name, category = "Other", accountId = "a1", destinationAccountId = "a2"),
            FinancialTransaction(id = "t4", dateMillis = now - 7_000, description = "CIC MMF Topup", amount = 15_000.0, txType = TransactionType.SAVINGS_CONTRIBUTION.name, category = "Savings", accountId = "a1"),
            FinancialTransaction(id = "t5", dateMillis = now - 6_000, description = "SACCO Loan", amount = 10_000.0, txType = TransactionType.DEBT_REPAYMENT.name, category = "Debt Repayments", accountId = "a1"),
            FinancialTransaction(id = "t6", dateMillis = now - 5_000, description = "Rent", amount = 30_000.0, txType = TransactionType.EXPENSE.name, category = "Housing", accountId = "a1", essential = true)
        )
        val goals = listOf(
            SavingsGoal(id = "g1", title = "Emergency Fund", targetAmount = 180_000.0, currentAmount = 90_000.0, emergencyFund = true, plannedContribution = 15_000.0)
        )
        val debts = listOf(
            DebtAccount(id = "d1", lender = "Stima SACCO", originalPrincipal = 100_000.0, outstandingPrincipal = 50_000.0, annualInterestRate = 12.0, repaymentAmount = 10_000.0)
        )

        val summary = FinancialAnalyticsEngine.computeSummary(
            accounts = accounts,
            transactions = transactions,
            incomeSources = listOf(IncomeSource(id = "i1", name = "Job", expectedAmount = 120_000.0)),
            budgets = listOf(BudgetPlan(id = "b1", category = "Housing", limitAmount = 35_000.0)),
            savingsGoals = goals,
            obligations = listOf(UpcomingObligation(id = "o1", title = "Rent", amount = 30_000.0, dueDateMillis = now + 86_400_000L)),
            debts = debts,
            period = DashboardPeriod.THIS_MONTH,
            nowMillis = now
        )

        assertEquals(120_000.0, summary.periodIncome, 0.01)
        assertEquals(60_000.0, summary.periodExpenditure, 0.01) // Two Rent entries, excluding transfer/savings/debt
        assertEquals(20_000.0, summary.periodTransfersExcluded, 0.01)
        assertEquals(15_000.0, summary.periodSavingsMovements, 0.01)
        assertEquals(10_000.0, summary.periodDebtRepayments, 0.01)
        assertEquals(50_000.0, summary.periodSurplusOrDeficit, 0.01) // 120k - 60k - 10k
        assertEquals(40_000.0, summary.availableCash, 0.01)
        assertEquals(90_000.0, summary.totalSavings, 0.01)
        assertEquals(50_000.0, summary.totalDebt, 0.01)
        assertEquals(80_000.0, summary.netFinancialPosition, 0.01) // 40k + 90k - 50k
        assertEquals(1, summary.duplicatePairs.size)
        assertTrue(summary.emergencyFund.monthsCovered > 0.0)
    }

    @Test
    fun debtAndForecastEngine_computesReducingBalanceVsFlatRateAndAvalancheAdvantage() {
        val reducing = DebtAndForecastEngine.calculateLoanSummary(
            principal = 100_000.0,
            annualRatePct = 14.0,
            durationMonths = 12,
            fees = 1_500.0,
            method = InterestMethod.REDUCING_BALANCE,
            extraMonthlyPayment = 2_500.0
        )
        val flat = DebtAndForecastEngine.calculateLoanSummary(
            principal = 100_000.0,
            annualRatePct = 14.0,
            durationMonths = 12,
            fees = 1_500.0,
            method = InterestMethod.FLAT_RATE,
            extraMonthlyPayment = 0.0
        )

        assertTrue(flat.totalInterest > reducing.totalInterest)
        assertEquals(14_000.0, flat.totalInterest, 0.01)
        assertTrue(reducing.earlyPayoffMonthsSaved > 0)
        assertTrue(reducing.earlyPayoffInterestSaved > 0.0)

        val debts = listOf(
            DebtAccount(id = "d1", lender = "Mobile Loan", originalPrincipal = 20_000.0, outstandingPrincipal = 15_000.0, annualInterestRate = 36.0, repaymentAmount = 3_000.0, durationMonths = 6),
            DebtAccount(id = "d2", lender = "SACCO Loan", originalPrincipal = 120_000.0, outstandingPrincipal = 80_000.0, annualInterestRate = 12.0, repaymentAmount = 8_000.0, durationMonths = 12)
        )
        val comparison = DebtAndForecastEngine.compareSnowballVsAvalanche(debts, extraMonthlyBudget = 4_000.0)
        assertEquals("Mobile Loan", comparison.avalancheOrder.first())
        assertTrue(comparison.avalancheMonths > 0)
    }

    @Test
    fun decisionRoom_and_healthIndex_behaveDeterministicallyAcrossTemplates() {
        val now = System.currentTimeMillis()
        val accounts = listOf(
            FinancialAccount(id = "a1", name = "M-PESA", balance = 60_000.0, includeInAvailableCash = true),
            FinancialAccount(id = "a2", name = "MMF", balance = 120_000.0, includeInAvailableCash = false)
        )
        val transactions = listOf(
            FinancialTransaction(id = "t1", dateMillis = now - 5_000, description = "Salary", amount = 130_000.0, txType = TransactionType.INCOME.name),
            FinancialTransaction(id = "t2", dateMillis = now - 4_000, description = "Rent", amount = 30_000.0, txType = TransactionType.EXPENSE.name, category = "Housing", essential = true),
            FinancialTransaction(id = "t3", dateMillis = now - 3_000, description = "Food", amount = 20_000.0, txType = TransactionType.EXPENSE.name, category = "Food", essential = true)
        )
        val summary = FinancialAnalyticsEngine.computeSummary(
            accounts = accounts,
            transactions = transactions,
            incomeSources = emptyList(),
            budgets = emptyList(),
            savingsGoals = listOf(SavingsGoal(id = "g1", title = "Emergency", targetAmount = 200_000.0, currentAmount = 120_000.0, emergencyFund = true)),
            obligations = emptyList(),
            debts = emptyList(),
            period = DashboardPeriod.THIS_MONTH,
            nowMillis = now
        )

        // Fewer than 4 transactions -> insufficient data insight honesty
        val forecast = DebtAndForecastEngine.generateForecast(summary, emptyList(), emptyList(), 90, transactionCount = transactions.size)
        val insights = IntelligenceHealthAndDecisionEngine.generateInsights(summary, transactions, emptyList(), forecast)
        assertEquals(1, insights.size)
        assertEquals(InsightConfidence.LOW, insights.first().confidence)

        // Purchase of 75,000 cash with only 60,000 available -> STRAINED
        val laptopCash = IntelligenceHealthAndDecisionEngine.runDecisionSimulation(
            input = DecisionSimulationInput(
                template = SimulationTemplate.PURCHASE_AFFORDABILITY,
                primaryAmount = 75_000.0,
                secondaryAmount = 75_000.0,
                durationMonths = 1,
                interestRatePct = 0.0
            ),
            summary = summary,
            debts = emptyList()
        )
        assertEquals(SimulationVerdict.STRAINED, laptopCash.verdict)

        // Same laptop with 25,000 deposit + 6 months installment -> AFFORDABLE
        val laptopInstallment = IntelligenceHealthAndDecisionEngine.runDecisionSimulation(
            input = DecisionSimulationInput(
                template = SimulationTemplate.PURCHASE_AFFORDABILITY,
                primaryAmount = 75_000.0,
                secondaryAmount = 25_000.0,
                durationMonths = 6,
                interestRatePct = 14.0
            ),
            summary = summary,
            debts = emptyList()
        )
        assertEquals(SimulationVerdict.AFFORDABLE, laptopInstallment.verdict)

        // 6-dimension health assessment returns 6 dimensions & non-credit-score disclaimer
        val health = IntelligenceHealthAndDecisionEngine.assessFinancialHealth(
            summary = summary,
            profile = UserProfile(userId = "u1"),
            debts = emptyList(),
            obligationsCount = 0,
            paidObligationsCount = 0,
            transactionCount = transactions.size
        )
        assertEquals(6, health.dimensions.size)
        assertTrue(health.methodologyNote.contains("never a credit score", ignoreCase = true))
    }

    @Test
    fun statementImportEngine_parsesMpesaCsvAndFlagsDuplicates() {
        val mpesaCsv = """
            Receipt No.,Completion Time,Details,Paid In,Withdrawn
            QWE12345AB,05/12/2026 10:15:00,Pay Bill to KPLC Prepaid,,2500.00
            ASD99887ZY,04/12/2026 09:00:00,Salary Payment from Acme Ltd,110000.00,
        """.trimIndent()

        val existing = listOf(
            FinancialTransaction(
                id = "ex1",
                description = "KPLC Prepaid",
                amount = 2500.0,
                referenceNumber = "QWE12345AB",
                source = TransactionSource.MPESA.name
            )
        )

        val res = StatementImportEngine.parseCsvText("mpesa.csv", mpesaCsv, existing)
        assertTrue(res.isSuccess)
        val preview = res.getOrThrow()
        assertEquals(ImportFormat.MPESA_CSV, preview.format)
        assertEquals(2, preview.rows.size)
        assertTrue(preview.rows[0].possibleDuplicate)
        assertFalse(preview.rows[0].approved)
        assertEquals("Utilities", preview.rows[0].suggestedCategory)
        assertEquals(TransactionType.INCOME, preview.rows[1].txType)
        assertEquals("Salary", preview.rows[1].suggestedCategory)
    }

    @Test
    fun analyticsEngine_respectsWeeklyAndQuarterlyBudgetPeriods() {
        val tz = TimeZone.getTimeZone("Africa/Nairobi")
        // Pick a Wednesday mid-quarter (Nov 18, 2026) so previous week and same quarter are cleanly separable
        val now = Calendar.getInstance(tz).apply {
            set(2026, Calendar.NOVEMBER, 18, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val tenDaysAgo = now - 10L * 86_400_000L // Nov 8 (same quarter & month, prior week)
        val fortyDaysAgo = now - 40L * 86_400_000L // Oct 9 (same quarter, not this week)
        val prevQuarterDay = Calendar.getInstance(tz).apply {
            set(2026, Calendar.AUGUST, 15, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val txs = listOf(
            FinancialTransaction(id = "t1", dateMillis = now - 3600_000L, description = "Weekly Food", amount = 2_000.0, txType = TransactionType.EXPENSE.name, category = "Food"),
            FinancialTransaction(id = "t2", dateMillis = tenDaysAgo, description = "Last Week Food", amount = 5_000.0, txType = TransactionType.EXPENSE.name, category = "Food"),
            FinancialTransaction(id = "t3", dateMillis = fortyDaysAgo, description = "Q4 School", amount = 18_000.0, txType = TransactionType.EXPENSE.name, category = "Education"),
            FinancialTransaction(id = "t4", dateMillis = now - 7200_000L, description = "Q4 Books", amount = 7_000.0, txType = TransactionType.EXPENSE.name, category = "Education"),
            FinancialTransaction(id = "t5", dateMillis = prevQuarterDay, description = "Q3 School", amount = 20_000.0, txType = TransactionType.EXPENSE.name, category = "Education")
        )
        val budgets = listOf(
            BudgetPlan(id = "bw", category = "Food", limitAmount = 4_000.0, periodType = BudgetPeriod.WEEKLY.name),
            BudgetPlan(id = "bq", category = "Education", limitAmount = 30_000.0, periodType = BudgetPeriod.QUARTERLY.name)
        )

        val summary = FinancialAnalyticsEngine.computeSummary(
            accounts = listOf(FinancialAccount(id = "a1", name = "Cash", balance = 50_000.0)),
            transactions = txs,
            incomeSources = emptyList(),
            budgets = budgets,
            savingsGoals = emptyList(),
            obligations = emptyList(),
            debts = emptyList(),
            period = DashboardPeriod.THIS_MONTH,
            timezoneId = "Africa/Nairobi",
            nowMillis = now,
            currencyCode = "UGX"
        )

        val weeklyStatus = summary.budgetStatuses.first { it.budget.id == "bw" }
        assertEquals(2_000.0, weeklyStatus.actualSpent, 0.01)
        assertEquals(5_000.0, weeklyStatus.priorMonthSpent, 0.01)

        val quarterlyStatus = summary.budgetStatuses.first { it.budget.id == "bq" }
        assertEquals(25_000.0, quarterlyStatus.actualSpent, 0.01)
        assertEquals(20_000.0, quarterlyStatus.priorMonthSpent, 0.01)
        assertTrue(summary.emergencyFund.derivationNote.contains("USh"))
    }

    @Test
    fun localeFormatter_advancesDueDates_parsesDates_andEscapesCsv() {
        val tz = TimeZone.getTimeZone("Africa/Nairobi")
        val baseDue = Calendar.getInstance(tz).apply {
            set(2026, Calendar.JANUARY, 15, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val nextWeek = LocaleFormatter.advanceDueDateMillis(baseDue, ObligationFrequency.WEEKLY, "Africa/Nairobi")
        val nextMonth = LocaleFormatter.advanceDueDateMillis(baseDue, ObligationFrequency.MONTHLY, "Africa/Nairobi")
        val nextQuarter = LocaleFormatter.advanceDueDateMillis(baseDue, ObligationFrequency.QUARTERLY, "Africa/Nairobi")
        val nextYear = LocaleFormatter.advanceDueDateMillis(baseDue, ObligationFrequency.YEARLY, "Africa/Nairobi")
        val oneTime = LocaleFormatter.advanceDueDateMillis(baseDue, ObligationFrequency.ONE_TIME, "Africa/Nairobi")

        assertEquals("22/01/2026", LocaleFormatter.formatDate(nextWeek, "dd/MM/yyyy", "Africa/Nairobi"))
        assertEquals("15/02/2026", LocaleFormatter.formatDate(nextMonth, "dd/MM/yyyy", "Africa/Nairobi"))
        assertEquals("15/04/2026", LocaleFormatter.formatDate(nextQuarter, "dd/MM/yyyy", "Africa/Nairobi"))
        assertEquals("15/01/2027", LocaleFormatter.formatDate(nextYear, "dd/MM/yyyy", "Africa/Nairobi"))
        assertEquals(baseDue, oneTime)

        assertNotNull(LocaleFormatter.parseDateInputMillis("15/02/2026", "dd/MM/yyyy", "Africa/Nairobi"))
        assertNull(LocaleFormatter.parseDateInputMillis("31/02/2026", "dd/MM/yyyy", "Africa/Nairobi"))

        val csv = LocaleFormatter.buildTransactionsCsv(
            transactions = listOf(
                FinancialTransaction(
                    id = "t1",
                    dateMillis = baseDue,
                    description = "Coffee, \"Artisan\" Cafe",
                    amount = 1250.5,
                    currency = "KES",
                    txType = TransactionType.EXPENSE.name,
                    category = "Food",
                    accountId = "acc1",
                    referenceNumber = "REF123",
                    notes = "Team meeting"
                )
            ),
            accountNamesById = mapOf("acc1" to "M-PESA"),
            datePattern = "dd/MM/yyyy",
            timezoneId = "Africa/Nairobi"
        )
        assertTrue(csv.contains("Date,Description,Type,Category,Amount,Currency,Account,Reference,Recurring,Essential,Notes"))
        assertTrue(csv.contains("\"Coffee, \"\"Artisan\"\" Cafe\""))
        assertTrue(csv.contains("M-PESA"))
    }

    @Test
    fun decisionRoom_supportsHighValueUgxNumericInputs() {
        val now = System.currentTimeMillis()
        val summary = FinancialAnalyticsEngine.computeSummary(
            accounts = listOf(FinancialAccount(id = "a1", name = "Stanbic UGX", balance = 12_000_000.0, includeInAvailableCash = true)),
            transactions = listOf(
                FinancialTransaction(id = "t1", dateMillis = now - 2000L, description = "Salary", amount = 8_000_000.0, txType = TransactionType.INCOME.name),
                FinancialTransaction(id = "t2", dateMillis = now - 1000L, description = "Rent", amount = 2_000_000.0, txType = TransactionType.EXPENSE.name, category = "Housing", essential = true)
            ),
            incomeSources = emptyList(),
            budgets = emptyList(),
            savingsGoals = emptyList(),
            obligations = emptyList(),
            debts = emptyList(),
            period = DashboardPeriod.THIS_MONTH,
            currencyCode = "UGX",
            nowMillis = now
        )

        val sim = IntelligenceHealthAndDecisionEngine.runDecisionSimulation(
            input = DecisionSimulationInput(
                template = SimulationTemplate.PURCHASE_AFFORDABILITY,
                title = "Solar Backup UGX",
                primaryAmount = 5_000_000.0,
                secondaryAmount = 2_000_000.0,
                durationMonths = 6,
                interestRatePct = 12.0
            ),
            summary = summary,
            debts = emptyList(),
            currencyCode = "UGX"
        )
        assertEquals(10_000_000.0, sim.postMoveCash, 0.01)
        assertTrue(sim.assumptionsUsed.any { it.contains("USh") })
    }

    @Test
    fun coreFinanceModels_includeLocalizationAuditTrailsAndCappedHistory() {
        val now = 1_765_000_000_000L
        val accMap = FinancialAccount(
            id = "temp_id_should_be_omitted",
            name = "M-PESA",
            balance = 50_000.0,
            currency = "ugx",
            localeTag = "en-UG"
        ).toCreateMap(actorUid = "uid_alice", actorLabel = "Alice", nowMillis = now)

        assertFalse(accMap.containsKey("id"))
        assertEquals("UGX", accMap["currency"])
        assertEquals("en-UG", accMap["localeTag"])
        assertEquals("uid_alice", accMap["createdBy"])
        assertEquals("uid_alice", accMap["lastModifiedBy"])
        assertEquals(1, accMap["revision"])
        assertEquals(AuditAction.CREATE.name, accMap["lastModifiedAction"])
        assertEquals(1, (accMap["auditTrail"] as List<*>).size)

        val txMap = FinancialTransaction(
            id = "tx_omit",
            dateMillis = now,
            description = "KPLC Token",
            amount = 2_000.0,
            currency = "KES",
            localeTag = "en-KE",
            accountId = "acc_1",
            notes = null
        ).toCreateMap(actorUid = "uid_alice", actorLabel = "Alice", nowMillis = now)
        assertFalse(txMap.containsKey("id"))
        assertFalse(txMap.containsKey("notes"))
        assertEquals("en-KE", txMap["localeTag"])
        assertEquals("uid_alice", txMap["createdBy"])

        val budMap = BudgetPlan(
            id = "bud_omit",
            category = "Food",
            limitAmount = 20_000.0,
            currency = "TZS",
            localeTag = "sw-TZ"
        ).toCreateMap(actorUid = "uid_alice", actorLabel = "Alice", nowMillis = now)
        assertFalse(budMap.containsKey("id"))
        assertEquals("TZS", budMap["currency"])
        assertEquals("sw-TZ", budMap["localeTag"])
        assertEquals("uid_alice", budMap["createdBy"])

        val debtMap = DebtAccount(
            id = "debt_omit",
            lender = "SACCO",
            originalPrincipal = 100_000.0,
            outstandingPrincipal = 80_000.0,
            currency = "USD",
            localeTag = "en-US"
        ).toCreateMap(actorUid = "uid_alice", actorLabel = "Alice", nowMillis = now)
        assertFalse(debtMap.containsKey("id"))
        assertEquals("USD", debtMap["currency"])
        assertEquals("en-US", debtMap["localeTag"])
        assertEquals("uid_alice", debtMap["createdBy"])

        // Verify AuditTrailFactory caps entries at MAX_AUDIT_ENTRIES (25)
        var trail = emptyList<AuditTrailEntry>()
        for (rev in 1..30) {
            trail = AuditTrailFactory.appendEntry(
                existing = trail,
                nextRevision = rev,
                action = AuditAction.UPDATE,
                actorUid = "uid_alice",
                actorLabel = "Alice",
                summary = "Edit #$rev",
                nowMillis = now + rev * 1000L
            )
        }
        assertEquals(AuditTrailFactory.MAX_AUDIT_ENTRIES, trail.size)
        assertEquals(6, trail.first().revision)
        assertEquals(30, trail.last().revision)

        // Build update preserves existing createdBy when already present, and backfills when absent
        val updateExistingOwner = AuditTrailBuilder.buildAuditUpdateFields(
            existingCreatedBy = "uid_alice",
            existingRevision = 2,
            existingTrail = trail.take(2),
            hasCreatedByFieldInDoc = true,
            action = AuditAction.RECONCILE,
            actorUid = "uid_alice",
            actorLabel = "Alice",
            summary = "Reconciled",
            nowMillis = now
        )
        assertFalse(updateExistingOwner.containsKey("createdBy"))
        assertEquals(3, updateExistingOwner["revision"])
        assertEquals(3, (updateExistingOwner["auditTrail"] as List<*>).size)

        val updateLegacyDoc = AuditTrailBuilder.buildAuditUpdateFields(
            existingCreatedBy = "",
            existingRevision = 1,
            existingTrail = emptyList(),
            hasCreatedByFieldInDoc = false,
            action = AuditAction.UPDATE,
            actorUid = "uid_alice",
            actorLabel = "Alice",
            summary = "Backfilled legacy doc",
            nowMillis = now
        )
        assertEquals("uid_alice", updateLegacyDoc["createdBy"])
        assertEquals(2, updateLegacyDoc["revision"])

        assertEquals("sw-TZ", LocaleFormatter.resolveLocaleTag("TZ", "TZS"))
        assertEquals("en-US", LocaleFormatter.resolveLocaleTag("", "USD"))
        assertTrue(LocaleFormatter.formatDateTime(now, "dd/MM/yyyy", "Africa/Nairobi", "en-KE").contains(":"))
    }
}
