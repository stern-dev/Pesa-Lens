package com.example

import com.example.data.model.AccountType
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.ImportBatch
import com.example.data.model.ImportFormat
import com.example.data.model.TransactionSource
import com.example.data.model.TransactionType
import com.example.domain.importparser.MpesaLedgerFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MpesaLedgerFilterTest {

    private val accounts = listOf(
        FinancialAccount(id = "acc_mpesa", name = "M-PESA Personal", accountType = AccountType.MPESA.name),
        FinancialAccount(id = "acc_kcb", name = "KCB Bank", accountType = AccountType.BANK.name),
        FinancialAccount(id = "acc_cash", name = "Cash Wallet", accountType = AccountType.CASH.name)
    )

    private val batches = listOf(
        ImportBatch(id = "batch_sms_1", fileName = "SMS_UA94K7L2MP", sourceFormat = ImportFormat.MPESA_SMS.name),
        ImportBatch(id = "batch_csv_1", fileName = "bank.csv", sourceFormat = ImportFormat.CSV.name)
    )

    private val mpesaAccountIds = MpesaLedgerFilter.mpesaAccountIds(accounts)
    private val mpesaBatchIds = MpesaLedgerFilter.mpesaBatchIds(batches)
    private val smsBatchIds = MpesaLedgerFilter.smsBatchIds(batches)

    @Test
    fun filterTransactions_isolatesMpesaAccountsSourcesAndSmsReceipts() {
        val txs = listOf(
            // Parsed SMS main entry + companion fee
            FinancialTransaction(
                id = "t1",
                description = "KPLC PREPAID",
                amount = 4200.0,
                txType = TransactionType.EXPENSE.name,
                category = "Utilities",
                accountId = "acc_mpesa",
                referenceNumber = "UA94K7L2MP",
                source = TransactionSource.MPESA.name,
                importBatchId = "batch_sms_1"
            ),
            FinancialTransaction(
                id = "t2",
                description = "M-PESA Fee • KPLC PREPAID",
                amount = 23.0,
                txType = TransactionType.EXPENSE.name,
                category = "Transaction Fees",
                accountId = "acc_mpesa",
                referenceNumber = "UA94K7L2MP-FEE",
                source = TransactionSource.MPESA.name,
                importBatchId = "batch_sms_1"
            ),
            // Manually recorded transaction on M-PESA account
            FinancialTransaction(
                id = "t3",
                description = "Freelance payout via M-PESA",
                amount = 15000.0,
                txType = TransactionType.INCOME.name,
                category = "Freelance",
                accountId = "acc_mpesa",
                source = TransactionSource.MANUAL.name
            ),
            // Transfer from Bank into M-PESA destination account
            FinancialTransaction(
                id = "t4",
                description = "Bank to M-PESA top-up",
                amount = 5000.0,
                txType = TransactionType.TRANSFER.name,
                category = "Other",
                accountId = "acc_kcb",
                destinationAccountId = "acc_mpesa",
                source = TransactionSource.MANUAL.name
            ),
            // Unrelated Bank CSV transaction (should be excluded)
            FinancialTransaction(
                id = "t5",
                description = "KCB Supermarket Card",
                amount = 3200.0,
                txType = TransactionType.EXPENSE.name,
                category = "Food",
                accountId = "acc_kcb",
                source = TransactionSource.CSV.name,
                importBatchId = "batch_csv_1"
            ),
            // Unrelated Cash transaction (should be excluded)
            FinancialTransaction(
                id = "t6",
                description = "Matatu cash fare",
                amount = 150.0,
                txType = TransactionType.EXPENSE.name,
                category = "Transport",
                accountId = "acc_cash",
                source = TransactionSource.MANUAL.name
            )
        )

        val mpesaOnly = MpesaLedgerFilter.filterTransactions(
            transactions = txs,
            mpesaAccountIds = mpesaAccountIds,
            mpesaBatchIds = mpesaBatchIds,
            mpesaOnly = true,
            typeFilter = null,
            searchQuery = ""
        )
        assertEquals(listOf("t1", "t2", "t3", "t4"), mpesaOnly.map { it.id })
        assertTrue(MpesaLedgerFilter.isParsedSmsReceipt(txs[0], smsBatchIds))
        assertTrue(MpesaLedgerFilter.isParsedSmsReceipt(txs[1], smsBatchIds))
        assertFalse(MpesaLedgerFilter.isParsedSmsReceipt(txs[2], smsBatchIds))

        // Stacked with TransactionType.EXPENSE
        val mpesaExpenses = MpesaLedgerFilter.filterTransactions(
            transactions = txs,
            mpesaAccountIds = mpesaAccountIds,
            mpesaBatchIds = mpesaBatchIds,
            mpesaOnly = true,
            typeFilter = TransactionType.EXPENSE,
            searchQuery = ""
        )
        assertEquals(listOf("t1", "t2"), mpesaExpenses.map { it.id })

        // Stacked with receipt search query
        val receiptSearch = MpesaLedgerFilter.filterTransactions(
            transactions = txs,
            mpesaAccountIds = mpesaAccountIds,
            mpesaBatchIds = mpesaBatchIds,
            mpesaOnly = true,
            typeFilter = null,
            searchQuery = "UA94K7L2MP"
        )
        assertEquals(listOf("t1", "t2"), receiptSearch.map { it.id })

        // Summary computation checks distinct receipt deduplication and fee tally
        val summary = MpesaLedgerFilter.summarize(mpesaOnly)
        assertEquals(4, summary.entryCount)
        assertEquals(1, summary.receiptCount)
        assertEquals(15000.0, summary.totalInflow, 0.01)
        assertEquals(4223.0, summary.totalOutflow, 0.01)
        assertEquals(23.0, summary.feesTotal, 0.01)
        assertEquals(10777.0, summary.netFlow, 0.01)
    }
}
