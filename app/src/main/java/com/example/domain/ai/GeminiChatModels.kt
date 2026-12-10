package com.example.domain.ai

import com.example.domain.engine.LocaleFormatter
import com.example.ui.PesaLensUiState
import java.util.UUID

enum class ChatPersona(
    val title: String,
    val badgeLabel: String,
    val modelId: String,
    val isFastLiteOnly: Boolean,
    val systemInstruction: String,
    val starterPrompts: List<String>
) {
    MPESA_COACH(
        title = "M-PESA & Budget",
        badgeLabel = "Hydrogen • Free",
        modelId = "gemini-4-hydrogen",
        isFastLiteOnly = false,
        systemInstruction = "You are PesaLens Coach, a practical Kenyan and East African personal finance mentor. " +
            "Give clear, encouraging, numeric guidance tailored to M-PESA, PayBill/Till fees, Fuliza, SACCOs, MMFs, and Kenyan shilling (KSh) budgeting. " +
            "Never invent balances or transactions the user did not share, never ask for M-PESA PINs or passwords, and end with 1 concrete next step.",
        starterPrompts = listOf(
            "How can I cut my monthly M-PESA fees?",
            "Apply 50/30/20 to my KSh budget",
            "Where should I keep my emergency fund in Kenya?"
        )
    ),
    FAST_LITE(
        title = "Quick Answer",
        badgeLabel = "Flash-Lite • Fast",
        modelId = "gemini-3.5-flash-lite",
        isFastLiteOnly = true,
        systemInstruction = "You are PesaLens Quick Assistant. Answer personal finance, M-PESA tariff, SACCO, and budgeting questions in 3–5 crisp, actionable sentences using East African context and KSh examples.",
        starterPrompts = listOf(
            "Till vs PayBill fee difference?",
            "How does an MMF compare to M-Shwari?",
            "Rule of thumb for emergency runway?"
        )
    ),
    DEBT_PLANNER(
        title = "Debt & Fuliza",
        badgeLabel = "Hydrogen • Free",
        modelId = "gemini-4-hydrogen",
        isFastLiteOnly = false,
        systemInstruction = "You are PesaLens Debt & Fuliza Strategist. Help users compare Avalanche (highest APR first) vs Snowball (smallest balance first), escape recurring Fuliza overdraft fees, and structure realistic monthly repayment plans without judgment.",
        starterPrompts = listOf(
            "Build a plan to stop relying on Fuliza",
            "Avalanche vs Snowball for my loans?",
            "How much extra payment cuts interest fastest?"
        )
    ),
    SCENARIO_ANALYST(
        title = "Decision Analyst",
        badgeLabel = "Hydrogen • Free",
        modelId = "gemini-4-hydrogen",
        isFastLiteOnly = false,
        systemInstruction = "You are PesaLens Decision Room Analyst. Stress-test major purchases, rent changes, loans, and income shocks against emergency runway, monthly surplus, and debt-to-income ratios. Highlight risks clearly before recommending a move.",
        starterPrompts = listOf(
            "Can I afford a new monthly loan safely?",
            "How much runway should I keep before a big purchase?",
            "Stress-test a 20% drop in side-hustle income"
        )
    )
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val modelBadge: String? = null,
    val isStreaming: Boolean = false,
    val isError: Boolean = false
)

sealed interface ChatStreamEvent {
    data object Loading : ChatStreamEvent
    data class Streaming(val text: String, val modelId: String) : ChatStreamEvent
    data class Success(val text: String, val modelId: String) : ChatStreamEvent
    data class Error(val message: String) : ChatStreamEvent
}

data class ChatbotUiState(
    val messages: List<ChatMessage> = emptyList(),
    val activePersona: ChatPersona = ChatPersona.MPESA_COACH,
    val includeFinancialSummary: Boolean = false,
    val isSending: Boolean = false,
    val errorBanner: String? = null,
    val lastModelUsed: String? = null
)

/**
 * Produces strictly anonymized aggregate KPI metrics for optional prompt grounding.
 * Raw M-PESA SMS strings, phone numbers, and counterparty names are NEVER included.
 */
object AnonymizedFinancialContextBuilder {
    fun build(state: PesaLensUiState.Ready): String {
        val cur = state.locale.currencyCode
        val summary = state.summary
        val totalDebt = state.debts.sumOf { it.outstandingPrincipal }
        val topCategories = summary.categoryBreakdown.take(3).joinToString("; ") { cat ->
            "${cat.category}: ${LocaleFormatter.formatMoney(cat.amount, cur)}"
        }.ifBlank { "None recorded yet" }

        return buildString {
            appendLine("ANONYMIZED USER WORKSPACE SNAPSHOT (NO PII, NO RAW SMS):")
            appendLine("- Currency: $cur")
            appendLine("- Liquid Cash Available: ${LocaleFormatter.formatMoney(summary.availableCash, cur)}")
            appendLine("- Period Inflow: ${LocaleFormatter.formatMoney(summary.periodIncome, cur)}")
            appendLine("- Period Outflow: ${LocaleFormatter.formatMoney(summary.periodExpenditure, cur)}")
            appendLine("- Period Net Cash Flow: ${LocaleFormatter.formatMoney(summary.periodSurplusOrDeficit, cur, showPlusSign = true)}")
            appendLine("- Monthly Expected Income: ${LocaleFormatter.formatMoney(summary.monthlyExpectedIncome, cur)}")
            appendLine("- Emergency Runway: ${String.format(java.util.Locale.US, "%.1f", summary.emergencyFund.monthsCovered)} months")
            appendLine("- Total Outstanding Debt: ${LocaleFormatter.formatMoney(totalDebt, cur)} across ${state.debts.size} debt(s)")
            appendLine("- Financial Health Index: ${state.health.overallScore}/100 (${state.health.bandLabel})")
            appendLine("- Top Spending Categories: $topCategories")
        }.trim()
    }
}
