package com.example.data.model

import com.example.domain.engine.LocaleFormatter
import kotlin.math.abs

object AuditTrailBuilder {

    fun buildAuditUpdateFields(
        existingCreatedBy: String,
        existingRevision: Int,
        existingTrail: List<AuditTrailEntry>,
        hasCreatedByFieldInDoc: Boolean,
        action: AuditAction,
        actorUid: String,
        actorLabel: String,
        summary: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Map<String, Any> {
        val safeRev = existingRevision.coerceAtLeast(1) + 1
        val safeActor = actorUid.trim().take(128)
        val safeLabel = actorLabel.trim().take(80).ifBlank { "PesaLens Member" }
        val safeSummary = summary.trim().take(240).ifBlank { action.label }
        val updatedTrail = AuditTrailFactory.appendEntry(
            existing = existingTrail,
            nextRevision = safeRev,
            action = action,
            actorUid = safeActor,
            actorLabel = safeLabel,
            summary = safeSummary,
            nowMillis = nowMillis
        )
        val map = mutableMapOf<String, Any>(
            "lastModifiedBy" to safeActor,
            "revision" to safeRev,
            "lastModifiedAction" to action.name,
            "lastModifiedSummary" to safeSummary,
            "auditTrail" to updatedTrail.map { it.toMap() },
            "updatedAt" to nowMillis
        )
        if (!hasCreatedByFieldInDoc || existingCreatedBy.isBlank()) {
            map["createdBy"] = safeActor
        }
        return map
    }

    fun describeAccountEdit(old: FinancialAccount, updated: FinancialAccount): String {
        val parts = mutableListOf<String>()
        val cur = updated.resolvedCurrency
        val tag = updated.resolvedLocaleTag
        if (old.name.trim() != updated.name.trim()) {
            parts += "Name: ${old.name} -> ${updated.name.trim()}"
        }
        if (old.resolvedType != updated.resolvedType) {
            parts += "Type: ${old.resolvedType.label} -> ${updated.resolvedType.label}"
        }
        if (abs(old.balance - updated.balance) > 0.005) {
            parts += "Balance: ${LocaleFormatter.formatMoney(old.balance, old.resolvedCurrency, localeTag = old.resolvedLocaleTag)} -> ${LocaleFormatter.formatMoney(updated.balance, cur, localeTag = tag)}"
        }
        if (old.resolvedCurrency != cur || old.resolvedLocaleTag != tag) {
            parts += "Locale: ${old.resolvedCurrency}/${old.resolvedLocaleTag} -> $cur/$tag"
        }
        if (old.includeInAvailableCash != updated.includeInAvailableCash) {
            parts += if (updated.includeInAvailableCash) "Included in liquid cash" else "Ring-fenced savings"
        }
        if (old.institution.trim() != updated.institution.trim()) {
            parts += "Institution: ${updated.institution.trim().ifBlank { "None" }}"
        }
        return parts.joinToString(" • ").ifBlank { "Updated account details" }.take(240)
    }

    fun describeAccountReconcile(
        oldBalance: Double,
        newBalance: Double,
        currency: String,
        localeTag: String
    ): String {
        val oldFmt = LocaleFormatter.formatMoney(oldBalance, currency, localeTag = localeTag)
        val newFmt = LocaleFormatter.formatMoney(newBalance, currency, localeTag = localeTag)
        val delta = newBalance - oldBalance
        val deltaFmt = LocaleFormatter.formatMoney(delta, currency, showPlusSign = true, localeTag = localeTag)
        return "Reconciled balance: $oldFmt -> $newFmt ($deltaFmt)".take(240)
    }

    fun describeBalanceSync(
        reason: String,
        delta: Double,
        newBalance: Double,
        currency: String,
        localeTag: String
    ): String {
        val deltaFmt = LocaleFormatter.formatMoney(delta, currency, showPlusSign = true, localeTag = localeTag)
        val balFmt = LocaleFormatter.formatMoney(newBalance, currency, localeTag = localeTag)
        return "$reason ($deltaFmt) • New balance: $balFmt".take(240)
    }

    fun describeTransactionEdit(
        old: FinancialTransaction,
        newDescription: String,
        newCategory: String,
        newNotes: String?,
        newRecurring: Boolean,
        newEssential: Boolean
    ): String {
        val parts = mutableListOf<String>()
        if (old.description.trim() != newDescription.trim()) {
            parts += "Description: '${old.description}' -> '${newDescription.trim()}'"
        }
        if (old.category.trim() != newCategory.trim()) {
            parts += "Category: ${old.category} -> ${newCategory.trim()}"
        }
        if (old.notes.orEmpty().trim() != newNotes.orEmpty().trim()) {
            parts += "Updated notes"
        }
        if (old.recurring != newRecurring) {
            parts += if (newRecurring) "Marked recurring" else "Cleared recurring"
        }
        if (old.essential != newEssential) {
            parts += if (newEssential) "Marked essential" else "Cleared essential"
        }
        return parts.joinToString(" • ").ifBlank { "Updated transaction details" }.take(240)
    }

    fun describeBudgetEdit(old: BudgetPlan, updated: BudgetPlan): String {
        val parts = mutableListOf<String>()
        val cur = updated.resolvedCurrency
        val tag = updated.resolvedLocaleTag
        if (!old.category.equals(updated.category.trim(), ignoreCase = true)) {
            parts += "Category: ${old.category} -> ${updated.category.trim()}"
        }
        if (abs(old.limitAmount - updated.limitAmount) > 0.005) {
            parts += "Limit: ${LocaleFormatter.formatMoney(old.limitAmount, old.resolvedCurrency, localeTag = old.resolvedLocaleTag)} -> ${LocaleFormatter.formatMoney(updated.limitAmount, cur, localeTag = tag)}"
        }
        if (old.resolvedCurrency != cur || old.resolvedLocaleTag != tag) {
            parts += "Locale: ${old.resolvedCurrency}/${old.resolvedLocaleTag} -> $cur/$tag"
        }
        if (old.resolvedPeriod != updated.resolvedPeriod) {
            parts += "Period: ${old.resolvedPeriod.label} -> ${updated.resolvedPeriod.label}"
        }
        if (old.alertThresholdPct != updated.alertThresholdPct) {
            parts += "Alert: ${old.alertThresholdPct}% -> ${updated.alertThresholdPct}%"
        }
        if (old.essential != updated.essential) {
            parts += if (updated.essential) "Marked essential" else "Marked discretionary"
        }
        return parts.joinToString(" • ").ifBlank { "Updated budget plan" }.take(240)
    }

    fun describeDebtEdit(old: DebtAccount, updated: DebtAccount, resolvedStatus: String): String {
        val parts = mutableListOf<String>()
        val cur = updated.resolvedCurrency
        val tag = updated.resolvedLocaleTag
        if (old.lender.trim() != updated.lender.trim()) {
            parts += "Lender: ${old.lender} -> ${updated.lender.trim()}"
        }
        if (abs(old.outstandingPrincipal - updated.outstandingPrincipal) > 0.005) {
            parts += "Balance: ${LocaleFormatter.formatMoney(old.outstandingPrincipal, old.resolvedCurrency, localeTag = old.resolvedLocaleTag)} -> ${LocaleFormatter.formatMoney(updated.outstandingPrincipal, cur, localeTag = tag)}"
        }
        if (old.resolvedCurrency != cur || old.resolvedLocaleTag != tag) {
            parts += "Locale: ${old.resolvedCurrency}/${old.resolvedLocaleTag} -> $cur/$tag"
        }
        if (abs(old.annualInterestRate - updated.annualInterestRate) > 0.005) {
            parts += "Rate: ${old.annualInterestRate}% -> ${updated.annualInterestRate}%"
        }
        if (old.resolvedMethod != updated.resolvedMethod) {
            parts += "Method: ${updated.resolvedMethod.label}"
        }
        if (old.durationMonths != updated.durationMonths) {
            parts += "Term: ${updated.durationMonths} mo"
        }
        if (old.verifiedTerms != updated.verifiedTerms) {
            parts += if (updated.verifiedTerms) "Terms verified" else "Marked user estimate"
        }
        if (old.status != resolvedStatus) {
            parts += "Status -> $resolvedStatus"
        }
        return parts.joinToString(" • ").ifBlank { "Updated liability terms" }.take(240)
    }

    fun describeDebtRepayment(
        paymentAmount: Double,
        newOutstanding: Double,
        currency: String,
        localeTag: String,
        accountName: String
    ): String {
        val payFmt = LocaleFormatter.formatMoney(paymentAmount, currency, localeTag = localeTag)
        val remFmt = LocaleFormatter.formatMoney(newOutstanding, currency, localeTag = localeTag)
        val fromPart = if (accountName.isNotBlank()) " from $accountName" else ""
        return "Repayment of $payFmt$fromPart • Remaining: $remFmt".take(240)
    }
}
