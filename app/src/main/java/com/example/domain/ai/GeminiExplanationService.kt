package com.example.domain.ai

import android.util.Log
import com.example.data.model.SimulationVerdict
import com.example.domain.engine.DecisionSimulationResult
import com.example.domain.engine.FinancialHealthAssessment
import com.example.domain.engine.FinancialInsight
import com.example.domain.engine.LocaleFormatter
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import java.util.Locale

sealed interface AiExplanationState {
    data object Idle : AiExplanationState
    data object Loading : AiExplanationState
    data class Streaming(val text: String) : AiExplanationState
    data class Success(val text: String) : AiExplanationState
    data class Error(val message: String) : AiExplanationState
}

/**
 * Free-tier Firebase AI Logic service powered by gemini-4-hydrogen (LOW thinking)
 * with automatic split-timeout failover to gemini-3.5-flash-lite (MINIMAL thinking).
 * Requires zero billing and zero client-side API keys via App Check attestation.
 */
class GeminiExplanationService {

    private val primaryBriefModel by lazy {
        createModel(
            modelName = MODEL_HYDROGEN,
            level = ThinkingLevel.LOW,
            systemPrompt = BRIEF_SYSTEM_INSTRUCTION
        )
    }

    private val fallbackBriefModel by lazy {
        createModel(
            modelName = MODEL_FLASH_LITE,
            level = ThinkingLevel.MINIMAL,
            systemPrompt = BRIEF_SYSTEM_INSTRUCTION
        )
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemPrompt) }
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryName: String = MODEL_HYDROGEN,
        fallbackName: String = MODEL_FLASH_LITE,
        block: suspend (model: GenerativeModel, modelId: String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, primaryName) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($primaryName) timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $fallbackName", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($primaryName) hit transient availability error; failing over to $fallbackName", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, fallbackName) }
    }

    fun streamChatReply(
        history: List<ChatMessage>,
        userMessage: String,
        persona: ChatPersona,
        anonymizedContextSummary: String?
    ): Flow<ChatStreamEvent> = flow {
        emit(ChatStreamEvent.Loading)
        val systemText = buildString {
            append(persona.systemInstruction)
            if (!anonymizedContextSummary.isNullOrBlank()) {
                append("\n\n")
                append(anonymizedContextSummary)
            }
        }

        val chatHistory: List<Content> = history
            .filter { !it.isError && it.text.isNotBlank() && !it.isStreaming }
            .takeLast(16)
            .map { msg ->
                content(role = if (msg.isUser) "user" else "model") {
                    text(msg.text)
                }
            }

        try {
            val (finalText, usedModel) = if (persona.isFastLiteOnly) {
                val liteModel = createModel(
                    modelName = MODEL_FLASH_LITE,
                    level = ThinkingLevel.MINIMAL,
                    systemPrompt = systemText
                )
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    val chat = liteModel.startChat(history = chatHistory)
                    val buffer = StringBuilder()
                    chat.sendMessageStream(userMessage).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            emit(ChatStreamEvent.Streaming(buffer.toString(), MODEL_FLASH_LITE))
                        }
                    }
                    buffer.toString() to MODEL_FLASH_LITE
                }
            } else {
                val primaryChatModel = createModel(
                    modelName = MODEL_HYDROGEN,
                    level = ThinkingLevel.LOW,
                    systemPrompt = systemText
                )
                val fallbackChatModel = createModel(
                    modelName = MODEL_FLASH_LITE,
                    level = ThinkingLevel.MINIMAL,
                    systemPrompt = systemText
                )
                runWithFallback(primary = primaryChatModel, fallback = fallbackChatModel) { model, modelId ->
                    val chat = model.startChat(history = chatHistory)
                    val buffer = StringBuilder()
                    chat.sendMessageStream(userMessage).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            emit(ChatStreamEvent.Streaming(buffer.toString(), modelId))
                        }
                    }
                    buffer.toString() to modelId
                }
            }

            if (finalText.isNotBlank()) {
                emit(ChatStreamEvent.Success(finalText, usedModel))
            } else {
                emit(ChatStreamEvent.Error("Gemini returned an empty reply. Please try rephrasing your question."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini chat timed out after fallback attempt", e)
            emit(ChatStreamEvent.Error("Request timed out. Check your internet connection and tap Retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini chat failed", e)
            emit(ChatStreamEvent.Error(formatActionableError(e)))
        }
    }

    fun streamScenarioExplanation(
        result: DecisionSimulationResult,
        currencyCode: String
    ): Flow<AiExplanationState> = flow {
        emit(AiExplanationState.Loading)
        val prompt = buildString {
            appendLine("Explain this financial simulation in plain Kenyan personal-finance terms:")
            appendLine("- Scenario: ${result.title} (${result.template.label})")
            appendLine("- Verdict: ${result.verdict.label}")
            appendLine("- Upfront Cash Impact: ${LocaleFormatter.formatMoney(result.cashImpact, currencyCode)}")
            appendLine("- Post-Move Liquid Cash: ${LocaleFormatter.formatMoney(result.postMoveCash, currencyCode)}")
            appendLine("- Monthly Surplus Change: ${LocaleFormatter.formatMoney(result.monthlySurplusDelta, currencyCode, showPlusSign = true)}")
            appendLine("- Post-Move Monthly Surplus: ${LocaleFormatter.formatMoney(result.postMoveMonthlySurplus, currencyCode, showPlusSign = true)}")
            appendLine("- Runway Change: ${String.format(Locale.US, "%.1f", result.baselineRunwayMonths)} -> ${String.format(Locale.US, "%.1f", result.newRunwayMonths)} months")
            if (result.totalBorrowingCost > 0.0) {
                appendLine("- Total Borrowing Cost: ${LocaleFormatter.formatMoney(result.totalBorrowingCost, currencyCode)}")
            }
            if (result.interestSaved > 0.0 || result.monthsSaved > 0) {
                appendLine("- Interest Saved: ${LocaleFormatter.formatMoney(result.interestSaved, currencyCode)} over ${result.monthsSaved} months")
            }
            appendLine()
            appendLine("Respond with 3 short paragraphs: (1) What the numbers mean, (2) Key risks & trade-offs, (3) Recommended next check.")
        }

        try {
            val fullText = runWithFallback(primaryBriefModel, fallbackBriefModel) { model, _ ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        emit(AiExplanationState.Streaming(buffer.toString()))
                    }
                }
                buffer.toString()
            }
            if (fullText.isNotBlank()) {
                emit(AiExplanationState.Success(fullText))
            } else {
                emit(AiExplanationState.Error("Model returned an empty analysis."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Scenario explanation timed out after fallback attempt", e)
            emit(AiExplanationState.Error("Analysis timed out. Please check your connection and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Scenario explanation failed", e)
            emit(AiExplanationState.Error(formatActionableError(e)))
        }
    }

    fun streamHealthAndInsightsSummary(
        health: FinancialHealthAssessment,
        insights: List<FinancialInsight>
    ): Flow<AiExplanationState> = flow {
        emit(AiExplanationState.Loading)
        val prompt = buildString {
            appendLine("Summarize this Kenyan personal Financial Health Index concisely:")
            appendLine("- Overall Score: ${health.overallScore}/100 (${health.bandLabel}), Data Coverage: ${health.dataCoveragePct}%")
            health.dimensions.forEach { dim ->
                appendLine("- ${dim.name}: ${dim.score}/100 — ${dim.summary}")
            }
            if (insights.isNotEmpty()) {
                appendLine("- Top Detected Insights:")
                insights.take(3).forEach { ins ->
                    appendLine("  * ${ins.title}: ${ins.explanation} (Next: ${ins.suggestedNextStep})")
                }
            }
            appendLine()
            appendLine("Provide 3 brief paragraphs: (1) What stands out, (2) Primary risk/opportunity, (3) Immediate next action.")
        }

        try {
            val fullText = runWithFallback(primaryBriefModel, fallbackBriefModel) { model, _ ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        emit(AiExplanationState.Streaming(buffer.toString()))
                    }
                }
                buffer.toString()
            }
            if (fullText.isNotBlank()) {
                emit(AiExplanationState.Success(fullText))
            } else {
                emit(AiExplanationState.Error("Model returned an empty intelligence brief."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Health summary timed out after fallback attempt", e)
            emit(AiExplanationState.Error("Intelligence brief timed out. Please check your connection and retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Health summary failed", e)
            emit(AiExplanationState.Error(formatActionableError(e)))
        }
    }

    private fun formatActionableError(e: Exception): String {
        val raw = e.localizedMessage?.trim().orEmpty()
        val lower = raw.lowercase(Locale.US)
        return when {
            "unable to resolve host" in lower || "network" in lower || "connect" in lower ->
                "No internet connection. Your local M-PESA SMS vault works offline; connect to chat with Gemini."
            "app check" in lower || "403" in lower ->
                "Firebase App Check verification failed (403). Please relaunch the app from a valid build."
            "quota" in lower || "429" in lower ->
                "Free-tier rate limit reached momentarily. Please wait a few seconds and retry."
            raw.isNotBlank() -> raw
            else -> "Gemini request could not be completed. Please try again."
        }
    }

    companion object {
        private const val TAG = "GeminiAiService"
        const val MODEL_HYDROGEN = "gemini-4-hydrogen"
        const val MODEL_FLASH_LITE = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )

        private const val BRIEF_SYSTEM_INSTRUCTION =
            "You are PesaLens Financial Narrator for Kenya & East Africa. " +
                "Interpret pre-calculated KSh metrics accurately without inventing numbers or giving speculative credit/legal advice."
    }
}
