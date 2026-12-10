package com.example.domain.importparser

import com.example.data.model.AccountType
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.ImportBatch
import com.example.data.model.ImportFormat
import com.example.data.model.TransactionSource
import com.example.data.model.TransactionType
import java.util.Locale

data class MpesaFilterSummary(
    val entryCount: Int,
    val receiptCount: Int,
    val totalInflow: Double,
    val totalOutflow: Double,
    val feesTotal: Double,
    val netFlow: Double
)

object MpesaLedgerFilter {

    fun mpesaAccountIds(accounts: List<FinancialAccount>): Set<String> =
        accounts.asSequence()
            .filter { it.resolvedType == AccountType.MPESA && it.id.isNotBlank() }
            .map { it.id }
            .toSet()

    fun mpesaBatchIds(batches: List<ImportBatch>): Set<String> =
        batches.asSequence()
            .filter {
                it.id.isNotBlank() &&
                    (it.resolvedFormat == ImportFormat.MPESA_SMS || it.resolvedFormat == ImportFormat.MPESA_CSV)
            }
            .map { it.id }
            .toSet()

    fun smsBatchIds(batches: List<ImportBatch>): Set<String> =
        batches.asSequence()
            .filter { it.id.isNotBlank() && it.resolvedFormat == ImportFormat.MPESA_SMS }
            .map { it.id }
            .toSet()

    fun isParsedSmsReceipt(
        tx: FinancialTransaction,
        smsBatchIds: Set<String>
    ): Boolean {
        if (!tx.importBatchId.isNullOrBlank() && tx.importBatchId in smsBatchIds) return true
        if (MpesaSmsParser.looksLikeMpesaSms(tx.rawLine)) return true
        val ref = tx.referenceNumber?.trim().orEmpty()
        return tx.resolvedSource == TransactionSource.MPESA &&
            ref.endsWith("-FEE", ignoreCase = true) &&
            ref.length > 4
    }

    fun isMpesaOrSmsRecord(
        tx: FinancialTransaction,
        mpesaAccountIds: Set<String>,
        mpesaBatchIds: Set<String>
    ): Boolean {
        if (tx.resolvedSource == TransactionSource.MPESA) return true
        if (tx.accountId in mpesaAccountIds) return true
        if (!tx.destinationAccountId.isNullOrBlank() && tx.destinationAccountId in mpesaAccountIds) return true
        if (!tx.importBatchId.isNullOrBlank() && tx.importBatchId in mpesaBatchIds) return true
        if (MpesaSmsParser.looksLikeMpesaSms(tx.rawLine)) return true
        return false
    }

    fun filterTransactions(
        transactions: List<FinancialTransaction>,
        mpesaAccountIds: Set<String>,
        mpesaBatchIds: Set<String>,
        mpesaOnly: Boolean,
        typeFilter: TransactionType?,
        searchQuery: String
    ): List<FinancialTransaction> {
        return transactions.filter { tx ->
            val matchesMpesa = !mpesaOnly || isMpesaOrSmsRecord(tx, mpesaAccountIds, mpesaBatchIds)
            val matchesType = typeFilter == null || tx.resolvedType == typeFilter
            val matchesQuery = searchQuery.isBlank() ||
                tx.description.contains(searchQuery, ignoreCase = true) ||
                tx.category.contains(searchQuery, ignoreCase = true) ||
                (tx.referenceNumber?.contains(searchQuery, ignoreCase = true) == true) ||
                (tx.notes?.contains(searchQuery, ignoreCase = true) == true)
            matchesMpesa && matchesType && matchesQuery
        }
    }

    fun summarize(transactions: List<FinancialTransaction>): MpesaFilterSummary {
        var inflow = 0.0
        var outflow = 0.0
        var fees = 0.0
        val distinctReceipts = linkedSetOf<String>()

        transactions.forEach { tx ->
            when (tx.resolvedType) {
                TransactionType.INCOME -> inflow += tx.amount
                TransactionType.EXPENSE,
                TransactionType.DEBT_REPAYMENT,
                TransactionType.SAVINGS_CONTRIBUTION -> outflow += tx.amount
                TransactionType.TRANSFER -> Unit
            }
            val refUpper = tx.referenceNumber?.trim()?.uppercase(Locale.US).orEmpty()
            val isFeeRow = tx.category.equals("Transaction Fees", ignoreCase = true) ||
                refUpper.endsWith("-FEE")
            if (isFeeRow) {
                fees += tx.amount
            }
            val baseReceipt = refUpper.removeSuffix("-FEE")
            if (baseReceipt.isNotBlank()) {
                distinctReceipts += baseReceipt
            }
        }

        return MpesaFilterSummary(
            entryCount = transactions.size,
            receiptCount = distinctReceipts.size,
            totalInflow = inflow,
            totalOutflow = outflow,
            feesTotal = fees,
            netFlow = inflow - outflow
        )
    }
}
