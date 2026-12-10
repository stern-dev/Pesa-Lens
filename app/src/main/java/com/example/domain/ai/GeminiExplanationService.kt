package com.example.domain.ai

import com.example.domain.engine.DecisionSimulationResult
import com.example.domain.engine.FinancialHealthAssessment
import com.example.domain.engine.FinancialInsight
import com.example.domain.engine.LocaleFormatter
import com.example.data.model.SimulationVerdict
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.Locale

sealed interface AiExplanationState {
    data object Idle : AiExplanationState
    data object Loading : AiExplanationState
    data class Streaming(val text: String) : AiExplanationState
    data class Success(val text: String) : AiExplanationState
    data class Error(val message: String) : AiExplanationState
}

/**
 * 100% on-device deterministic clarity narrator.
 * Operates completely offline with zero network calls or cloud APIs.
 */
class GeminiExplanationService {

    fun streamScenarioExplanation(
        result: DecisionSimulationResult,
        currencyCode: String
    ): Flow<AiExplanationState> = flow {
        emit(AiExplanationState.Loading)
        delay(120L)

        val postCash = LocaleFormatter.formatMoney(result.postMoveCash, currencyCode)
        val postSurplus = LocaleFormatter.formatMoney(result.postMoveMonthlySurplus, currencyCode, showPlusSign = true)
        val runwayStr = String.format(Locale.US, "%.1f", result.newRunwayMonths)
        val baseRunwayStr = String.format(Locale.US, "%.1f", result.baselineRunwayMonths)

        val verdictLine = when (result.verdict) {
            SimulationVerdict.AFFORDABLE ->
                "What the numbers mean: '${result.title}' stays within a sustainable margin. Post-move liquid cash stands at $postCash with an estimated monthly surplus of $postSurplus."
            SimulationVerdict.CAUTION ->
                "What the numbers mean: '${result.title}' is feasible but tightens your cushion. Post-move liquid cash shifts to $postCash and monthly net surplus adjusts to $postSurplus."
            SimulationVerdict.STRAINED ->
                "What the numbers mean: '${result.title}' places high strain on liquid cash ($postCash) and monthly surplus ($postSurplus)."
        }

        val riskLine = buildString {
            append("Key risks & trade-offs: Emergency runway changes from $baseRunwayStr to $runwayStr months.")
            if (result.totalBorrowingCost > 0.0) {
                append(" Total cost reaches ${LocaleFormatter.formatMoney(result.totalBorrowingCost, currencyCode)}.")
            }
            if (result.interestSaved > 0.0 || result.monthsSaved > 0) {
                append(" Saves ${LocaleFormatter.formatMoney(result.interestSaved, currencyCode)} over ${result.monthsSaved} month(s).")
            }
        }

        val nextStep = when {
            result.newRunwayMonths < 2.0 ->
                "Next consideration: Build at least 2–3 months of essential runway before committing upfront cash, or test a smaller deposit."
            result.postMoveMonthlySurplus < 0.0 ->
                "Next consideration: Trim discretionary outflows or extend the repayment horizon until monthly surplus returns positive."
            else ->
                "Next consideration: Pin this scenario against an alternative in the Decision Room and track actual cash flow for 30 days."
        }

        emit(AiExplanationState.Success("$verdictLine\n\n$riskLine\n\n$nextStep"))
    }

    fun streamHealthAndInsightsSummary(
        health: FinancialHealthAssessment,
        insights: List<FinancialInsight>
    ): Flow<AiExplanationState> = flow {
        emit(AiExplanationState.Loading)
        delay(120L)

        val strongest = health.dimensions.maxByOrNull { it.score }
        val weakest = health.dimensions.minByOrNull { it.score }

        val summaryLine = "What the numbers mean: Your on-device Financial Health Index is ${health.overallScore}/100 (${health.bandLabel}) based on ${health.dataCoveragePct}% workspace data coverage."
        val dimensionLine = buildString {
            append("Key drivers: ")
            if (strongest != null) {
                append("${strongest.name} leads at ${strongest.score}/100 (${strongest.summary}). ")
            }
            if (weakest != null && weakest != strongest) {
                append("${weakest.name} is the primary drag at ${weakest.score}/100 (${weakest.summary}).")
            }
        }
        val topInsight = insights.firstOrNull()
        val actionLine = if (topInsight != null) {
            "Next consideration: ${topInsight.title} — ${topInsight.suggestedNextStep}"
        } else {
            "Next consideration: Keep scanning M-PESA SMS receipts and reconciling account balances locally to sharpen forecast confidence."
        }

        emit(AiExplanationState.Success("$summaryLine\n\n$dimensionLine\n\n$actionLine"))
    }
}
