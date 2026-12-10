package com.example

import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionType
import com.example.domain.ai.AnonymizedFinancialContextBuilder
import com.example.domain.ai.ChatPersona
import com.example.domain.ai.GeminiExplanationService
import com.example.domain.engine.DashboardPeriod
import com.example.domain.engine.DebtAndForecastEngine
import com.example.domain.engine.FinancialAnalyticsEngine
import com.example.domain.engine.IntelligenceHealthAndDecisionEngine
import com.example.domain.engine.LocaleConfig
import com.example.ui.PesaLensUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiChatModelsTest {

    @Test
    fun allChatPersonas_useFreeTierModelsAndProvideRoleSystemInstructions() {
        val allowedFreeModels = setOf(
            GeminiExplanationService.MODEL_HYDROGEN,
            GeminiExplanationService.MODEL_FLASH_LITE
        )
        ChatPersona.entries.forEach { persona ->
            assertTrue(
                "Persona ${persona.name} must use free-tier model",
                persona.modelId in allowedFreeModels
            )
            assertTrue(persona.systemInstruction.isNotBlank())
            assertTrue(persona.starterPrompts.isNotEmpty())
        }
        assertTrue(ChatPersona.FAST_LITE.isFastLiteOnly)
        assertFalse(ChatPersona.MPESA_COACH.isFastLiteOnly)
    }

    @Test
    fun anonymizedFinancialContextBuilder_includesAggregatesWithoutPiiOrRawSms() {
        val accounts = listOf(
            FinancialAccount(id = "acc1", name = "M-PESA 0712345678", balance = 18_500.0, includeInAvailableCash = true)
        )
        val txs = listOf(
            FinancialTransaction(
                id = "tx1",
                description = "From JANE WANJIKU 0722111222",
                amount = 45_000.0,
                txType = TransactionType.INCOME.name,
                category = "Salary",
                accountId = "acc1",
                referenceNumber = "QGH7XYZ123",
                rawLine = "QGH7XYZ123 Confirmed.You have received Ksh45,000.00 from JANE WANJIKU 0722111222"
            ),
            FinancialTransaction(
                id = "tx2",
                description = "Naivas Westlands",
                amount = 6_200.0,
                txType = TransactionType.EXPENSE.name,
                category = "Food",
                accountId = "acc1"
            )
        )
        val summary = FinancialAnalyticsEngine.computeSummary(
            accounts = accounts,
            transactions = txs,
            incomeSources = emptyList(),
            budgets = emptyList(),
            savingsGoals = emptyList(),
            obligations = emptyList(),
            debts = emptyList(),
            period = DashboardPeriod.THIS_MONTH,
            customStartMillis = null,
            customEndMillis = null
        )
        val forecast = DebtAndForecastEngine.generateForecast(
            summary = summary,
            obligations = emptyList(),
            debts = emptyList(),
            horizonDays = 90,
            transactionCount = txs.size
        )
        val debtComp = DebtAndForecastEngine.compareSnowballVsAvalanche(emptyList())
        val insights = IntelligenceHealthAndDecisionEngine.generateInsights(
            summary = summary,
            transactions = txs,
            debts = emptyList(),
            forecast = forecast,
            currencyCode = "KES"
        )
        val health = IntelligenceHealthAndDecisionEngine.assessFinancialHealth(
            summary = summary,
            profile = null,
            debts = emptyList(),
            obligationsCount = 0,
            paidObligationsCount = 0,
            transactionCount = txs.size
        )

        val ready = PesaLensUiState.Ready(
            profile = null,
            locale = LocaleConfig(),
            accounts = accounts,
            transactions = txs,
            importBatches = emptyList(),
            incomeSources = emptyList(),
            budgets = emptyList(),
            savingsGoals = emptyList(),
            obligations = emptyList(),
            debts = emptyList(),
            savedSimulations = emptyList(),
            forecastSnapshots = emptyList(),
            allCategories = listOf("Food", "Salary"),
            selectedPeriod = DashboardPeriod.THIS_MONTH,
            customStartMillis = null,
            customEndMillis = null,
            summary = summary,
            forecastHorizonDays = 90,
            forecastIncomeAdjPct = 0.0,
            forecastExpenseAdjPct = 0.0,
            forecast = forecast,
            debtComparison = debtComp,
            insights = insights,
            health = health
        )

        val snapshot = AnonymizedFinancialContextBuilder.build(ready)
        assertTrue(snapshot.contains("ANONYMIZED USER WORKSPACE SNAPSHOT"))
        assertTrue(snapshot.contains("Liquid Cash Available"))
        assertTrue(snapshot.contains("Food:"))
        assertFalse("Must never leak phone numbers", snapshot.contains("0722111222"))
        assertFalse("Must never leak phone numbers", snapshot.contains("0712345678"))
        assertFalse("Must never leak M-PESA receipt codes", snapshot.contains("QGH7XYZ123"))
        assertFalse("Must never leak counterparty names", snapshot.contains("JANE WANJIKU"))
    }
}
