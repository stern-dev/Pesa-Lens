package com.example.data.repository

import com.example.data.model.AccountType
import com.example.data.model.BudgetPeriod
import com.example.data.model.BudgetPlan
import com.example.data.model.ContributionFrequency
import com.example.data.model.DebtAccount
import com.example.data.model.DebtStatus
import com.example.data.model.DebtType
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.GoalType
import com.example.data.model.IncomeCategory
import com.example.data.model.IncomeSource
import com.example.data.model.InterestMethod
import com.example.data.model.ObligationFrequency
import com.example.data.model.ObligationType
import com.example.data.model.PayFrequency
import com.example.data.model.SavingsGoal
import com.example.data.model.TransactionSource
import com.example.data.model.TransactionType
import com.example.data.model.UpcomingObligation

data class SampleWorkspaceBundle(
    val accounts: List<Pair<String, FinancialAccount>>,
    val transactions: List<FinancialTransaction>,
    val incomeSources: List<IncomeSource>,
    val budgets: List<BudgetPlan>,
    val savingsGoals: List<SavingsGoal>,
    val obligations: List<UpcomingObligation>,
    val debts: List<DebtAccount>
)

object SampleWorkspaceFactory {
    fun build(nowMillis: Long = System.currentTimeMillis()): SampleWorkspaceBundle {
        val day = 86_400_000L

        val accMpesaId = "sample_mpesa"
        val accKcbId = "sample_kcb"
        val accMmfId = "sample_mmf"
        val accCashId = "sample_cash"

        val accounts = listOf(
            accMpesaId to FinancialAccount(
                name = "M-PESA Personal",
                accountType = AccountType.MPESA.name,
                institution = "Safaricom",
                balance = 38_450.0,
                currency = "KES",
                reconciledAtMillis = nowMillis,
                includeInAvailableCash = true,
                sampleRecord = true
            ),
            accKcbId to FinancialAccount(
                name = "KCB Salary Account",
                accountType = AccountType.BANK.name,
                institution = "KCB Bank",
                balance = 94_200.0,
                currency = "KES",
                reconciledAtMillis = nowMillis,
                includeInAvailableCash = true,
                sampleRecord = true
            ),
            accMmfId to FinancialAccount(
                name = "CIC Money Market Fund",
                accountType = AccountType.SACCO_MMF.name,
                institution = "CIC Asset Management",
                balance = 165_000.0,
                currency = "KES",
                reconciledAtMillis = nowMillis,
                includeInAvailableCash = false,
                sampleRecord = true
            ),
            accCashId to FinancialAccount(
                name = "Cash Wallet",
                accountType = AccountType.CASH.name,
                institution = "Cash",
                balance = 4_800.0,
                currency = "KES",
                reconciledAtMillis = nowMillis,
                includeInAvailableCash = true,
                sampleRecord = true
            )
        )

        val transactions = listOf(
            // Current month
            FinancialTransaction(
                dateMillis = nowMillis - 1L * day,
                description = "Naivas Supermarket Westlands",
                amount = 6_450.0,
                txType = TransactionType.EXPENSE.name,
                category = "Food",
                accountId = accMpesaId,
                referenceNumber = "TKL92AB812",
                source = TransactionSource.MPESA.name,
                essential = true,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 2L * day,
                description = "KPLC Prepaid Tokens",
                amount = 2_800.0,
                txType = TransactionType.EXPENSE.name,
                category = "Utilities",
                accountId = accMpesaId,
                referenceNumber = "TKL84XY193",
                source = TransactionSource.MPESA.name,
                recurring = true,
                essential = true,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 3L * day,
                description = "Safaricom Home Fibre",
                amount = 4_100.0,
                txType = TransactionType.EXPENSE.name,
                category = "Communication",
                accountId = accMpesaId,
                referenceNumber = "TKL73KM042",
                source = TransactionSource.MPESA.name,
                recurring = true,
                essential = true,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 4L * day,
                description = "Monthly Employer Salary",
                amount = 118_000.0,
                txType = TransactionType.INCOME.name,
                category = "Salary",
                accountId = accKcbId,
                referenceNumber = "SAL202612",
                source = TransactionSource.MANUAL.name,
                recurring = true,
                essential = true,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 4L * day,
                description = "Kilimani Studio Rent",
                amount = 32_000.0,
                txType = TransactionType.EXPENSE.name,
                category = "Housing",
                accountId = accKcbId,
                referenceNumber = "RNT202612",
                source = TransactionSource.MANUAL.name,
                recurring = true,
                essential = true,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 5L * day,
                description = "CIC MMF Emergency Top-Up",
                amount = 15_000.0,
                txType = TransactionType.SAVINGS_CONTRIBUTION.name,
                category = "Savings",
                accountId = accKcbId,
                destinationAccountId = accMmfId,
                referenceNumber = "MMF982104",
                source = TransactionSource.MANUAL.name,
                recurring = true,
                essential = false,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 6L * day,
                description = "KCB Mobile Loan Repayment",
                amount = 9_200.0,
                txType = TransactionType.DEBT_REPAYMENT.name,
                category = "Debt Repayments",
                accountId = accMpesaId,
                referenceNumber = "KCB440192",
                source = TransactionSource.MPESA.name,
                recurring = true,
                essential = true,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 7L * day,
                description = "Transfer KCB to M-PESA",
                amount = 20_000.0,
                txType = TransactionType.TRANSFER.name,
                category = "Other",
                accountId = accKcbId,
                destinationAccountId = accMpesaId,
                referenceNumber = "TRF771920",
                source = TransactionSource.MANUAL.name,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 8L * day,
                description = "UX Consulting Side Gig",
                amount = 24_500.0,
                txType = TransactionType.INCOME.name,
                category = "Freelance",
                accountId = accMpesaId,
                referenceNumber = "TKL31PR558",
                source = TransactionSource.MPESA.name,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 10L * day,
                description = "Uber & Matatu Commute",
                amount = 5_600.0,
                txType = TransactionType.EXPENSE.name,
                category = "Transport",
                accountId = accMpesaId,
                source = TransactionSource.MPESA.name,
                essential = true,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 12L * day,
                description = "Upcountry Family Support",
                amount = 7_500.0,
                txType = TransactionType.EXPENSE.name,
                category = "Family Support",
                accountId = accMpesaId,
                source = TransactionSource.MPESA.name,
                recurring = true,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 14L * day,
                description = "Java House & Weekend Dining",
                amount = 4_900.0,
                txType = TransactionType.EXPENSE.name,
                category = "Entertainment",
                accountId = accMpesaId,
                source = TransactionSource.MPESA.name,
                sampleRecord = true
            ),
            // Previous month records for trend & intelligence comparison
            FinancialTransaction(
                dateMillis = nowMillis - 34L * day,
                description = "Monthly Employer Salary",
                amount = 118_000.0,
                txType = TransactionType.INCOME.name,
                category = "Salary",
                accountId = accKcbId,
                source = TransactionSource.MANUAL.name,
                recurring = true,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 34L * day,
                description = "Kilimani Studio Rent",
                amount = 32_000.0,
                txType = TransactionType.EXPENSE.name,
                category = "Housing",
                accountId = accKcbId,
                source = TransactionSource.MANUAL.name,
                recurring = true,
                essential = true,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 36L * day,
                description = "Carrefour Groceries",
                amount = 5_100.0,
                txType = TransactionType.EXPENSE.name,
                category = "Food",
                accountId = accMpesaId,
                source = TransactionSource.MPESA.name,
                essential = true,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 40L * day,
                description = "Fuel & Ride-Hailing",
                amount = 4_800.0,
                txType = TransactionType.EXPENSE.name,
                category = "Transport",
                accountId = accMpesaId,
                source = TransactionSource.MPESA.name,
                essential = true,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 42L * day,
                description = "KPLC & Nairobi Water",
                amount = 3_400.0,
                txType = TransactionType.EXPENSE.name,
                category = "Utilities",
                accountId = accMpesaId,
                source = TransactionSource.MPESA.name,
                recurring = true,
                essential = true,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 45L * day,
                description = "Freelance Product Audit",
                amount = 18_000.0,
                txType = TransactionType.INCOME.name,
                category = "Freelance",
                accountId = accMpesaId,
                source = TransactionSource.MPESA.name,
                sampleRecord = true
            ),
            // Two months ago for 60-90 day insights
            FinancialTransaction(
                dateMillis = nowMillis - 65L * day,
                description = "Monthly Employer Salary",
                amount = 118_000.0,
                txType = TransactionType.INCOME.name,
                category = "Salary",
                accountId = accKcbId,
                source = TransactionSource.MANUAL.name,
                recurring = true,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 66L * day,
                description = "Kilimani Studio Rent",
                amount = 32_000.0,
                txType = TransactionType.EXPENSE.name,
                category = "Housing",
                accountId = accKcbId,
                source = TransactionSource.MANUAL.name,
                recurring = true,
                essential = true,
                sampleRecord = true
            ),
            FinancialTransaction(
                dateMillis = nowMillis - 68L * day,
                description = "Food & Market Supplies",
                amount = 4_600.0,
                txType = TransactionType.EXPENSE.name,
                category = "Food",
                accountId = accMpesaId,
                source = TransactionSource.MPESA.name,
                essential = true,
                sampleRecord = true
            )
        )

        val incomeSources = listOf(
            IncomeSource(
                name = "Primary Employment Salary",
                incomeCategory = IncomeCategory.EMPLOYMENT.name,
                expectedAmount = 118_000.0,
                frequency = PayFrequency.MONTHLY.name,
                accountId = accKcbId,
                recurring = true,
                active = true,
                sampleRecord = true
            ),
            IncomeSource(
                name = "Digital Design & Side Consulting",
                incomeCategory = IncomeCategory.FREELANCE.name,
                expectedAmount = 22_000.0,
                frequency = PayFrequency.IRREGULAR.name,
                accountId = accMpesaId,
                recurring = false,
                active = true,
                sampleRecord = true
            )
        )

        val budgets = listOf(
            BudgetPlan(category = "Housing", limitAmount = 32_000.0, periodType = BudgetPeriod.MONTHLY.name, alertThresholdPct = 95, essential = true, sampleRecord = true),
            BudgetPlan(category = "Food", limitAmount = 14_000.0, periodType = BudgetPeriod.MONTHLY.name, alertThresholdPct = 80, essential = true, sampleRecord = true),
            BudgetPlan(category = "Transport", limitAmount = 9_000.0, periodType = BudgetPeriod.MONTHLY.name, alertThresholdPct = 80, essential = true, sampleRecord = true),
            BudgetPlan(category = "Utilities", limitAmount = 6_000.0, periodType = BudgetPeriod.MONTHLY.name, alertThresholdPct = 85, essential = true, sampleRecord = true),
            BudgetPlan(category = "Family Support", limitAmount = 8_000.0, periodType = BudgetPeriod.MONTHLY.name, alertThresholdPct = 90, essential = false, sampleRecord = true),
            BudgetPlan(category = "Entertainment", limitAmount = 6_500.0, periodType = BudgetPeriod.MONTHLY.name, alertThresholdPct = 75, essential = false, sampleRecord = true)
        )

        val savingsGoals = listOf(
            SavingsGoal(
                title = "6-Month Emergency Buffer",
                goalType = GoalType.EMERGENCY_FUND.name,
                targetAmount = 360_000.0,
                currentAmount = 165_000.0,
                targetDateMillis = nowMillis + 390L * day,
                frequency = ContributionFrequency.MONTHLY.name,
                plannedContribution = 15_000.0,
                emergencyFund = true,
                sampleRecord = true
            ),
            SavingsGoal(
                title = "Workstation Upgrade Fund",
                goalType = GoalType.ELECTRONICS.name,
                targetAmount = 85_000.0,
                currentAmount = 42_000.0,
                targetDateMillis = nowMillis + 150L * day,
                frequency = ContributionFrequency.MONTHLY.name,
                plannedContribution = 8_000.0,
                emergencyFund = false,
                sampleRecord = true
            )
        )

        val obligations = listOf(
            UpcomingObligation(
                title = "Kilimani Apartment Rent",
                obligationType = ObligationType.RENT.name,
                amount = 32_000.0,
                dueDateMillis = nowMillis + 5L * day,
                frequency = ObligationFrequency.MONTHLY.name,
                essential = true,
                paid = false,
                accountId = accKcbId,
                payeeReference = "Paybill 400200 • Acc Apt-4B",
                reminderEnabled = true,
                reminderDaysBefore = 3,
                reminderHour = 9,
                autoAdvanceOnPay = true,
                sampleRecord = true
            ),
            UpcomingObligation(
                title = "Safaricom Home Fibre",
                obligationType = ObligationType.UTILITIES.name,
                amount = 4_100.0,
                dueDateMillis = nowMillis + 9L * day,
                frequency = ObligationFrequency.MONTHLY.name,
                essential = true,
                paid = false,
                accountId = accMpesaId,
                payeeReference = "Paybill 150501 • Fibre",
                reminderEnabled = true,
                reminderDaysBefore = 1,
                reminderHour = 9,
                autoAdvanceOnPay = true,
                sampleRecord = true
            ),
            UpcomingObligation(
                title = "NHIF / SHA & Health Cover",
                obligationType = ObligationType.INSURANCE.name,
                amount = 3_250.0,
                dueDateMillis = nowMillis + 14L * day,
                frequency = ObligationFrequency.MONTHLY.name,
                essential = true,
                paid = false,
                accountId = accMpesaId,
                payeeReference = "Paybill 222222 • eCitizen",
                reminderEnabled = true,
                reminderDaysBefore = 3,
                reminderHour = 9,
                autoAdvanceOnPay = true,
                sampleRecord = true
            )
        )

        val debts = listOf(
            DebtAccount(
                lender = "KCB M-PESA Term Facility",
                debtType = DebtType.BANK.name,
                originalPrincipal = 120_000.0,
                outstandingPrincipal = 68_400.0,
                annualInterestRate = 14.5,
                interestMethod = InterestMethod.REDUCING_BALANCE.name,
                repaymentFrequency = ContributionFrequency.MONTHLY.name,
                repaymentAmount = 9_200.0,
                feesAmount = 1_500.0,
                startDateMillis = nowMillis - 180L * day,
                dueDateMillis = nowMillis + 240L * day,
                durationMonths = 14,
                verifiedTerms = true,
                status = DebtStatus.ACTIVE.name,
                sampleRecord = true
            ),
            DebtAccount(
                lender = "SACCO Emergency Advance",
                debtType = DebtType.PERSONAL.name,
                originalPrincipal = 45_000.0,
                outstandingPrincipal = 24_000.0,
                annualInterestRate = 12.0,
                interestMethod = InterestMethod.FLAT_RATE.name,
                repaymentFrequency = ContributionFrequency.MONTHLY.name,
                repaymentAmount = 4_450.0,
                feesAmount = 500.0,
                startDateMillis = nowMillis - 120L * day,
                dueDateMillis = nowMillis + 180L * day,
                durationMonths = 10,
                verifiedTerms = false,
                status = DebtStatus.ACTIVE.name,
                sampleRecord = true
            )
        )

        return SampleWorkspaceBundle(
            accounts = accounts,
            transactions = transactions,
            incomeSources = incomeSources,
            budgets = budgets,
            savingsGoals = savingsGoals,
            obligations = obligations,
            debts = debts
        )
    }
}
