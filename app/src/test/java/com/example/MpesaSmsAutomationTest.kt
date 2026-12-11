package com.example

import android.database.Cursor
import com.example.data.local.MpesaSmsEntity
import com.example.data.model.AccountType
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionType
import com.example.data.repository.MpesaSmsAutoImporter
import com.example.domain.importparser.MpesaSmsInboxScanner
import com.example.domain.importparser.MpesaSmsParser
import com.example.domain.importparser.MpesaSmsTemplateType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class MpesaSmsAutomationTest {

    @Test
    fun isMpesaSender_matchesCommonSafaricomVariantsAndRejectsOthers() {
        assertTrue(MpesaSmsInboxScanner.isMpesaSender("MPESA"))
        assertTrue(MpesaSmsInboxScanner.isMpesaSender("mpesa"))
        assertTrue(MpesaSmsInboxScanner.isMpesaSender("M-PESA"))
        assertTrue(MpesaSmsInboxScanner.isMpesaSender("M PESA"))
        assertTrue(MpesaSmsInboxScanner.isMpesaSender("SAFARICOM MPESA"))

        assertFalse(MpesaSmsInboxScanner.isMpesaSender(""))
        assertFalse(MpesaSmsInboxScanner.isMpesaSender("SAFARICOM"))
        assertFalse(MpesaSmsInboxScanner.isMpesaSender("KCB"))
        assertFalse(MpesaSmsInboxScanner.isMpesaSender("+254712345678"))
    }

    @Test
    fun parseCursor_handlesRealVariantsAndIgnoresNonMpesaConfirmedTexts() {
        val rows = listOf(
            SmsRow(
                id = 1L,
                address = "MPESA",
                body = "UA94K7L2MP Confirmed. Ksh4,200.00 sent to KPLC PREPAID for account 1423901122 on 9/12/26 at 10:05 AM New M-PESA balance is Ksh10,120.00. Transaction cost, Ksh23.00.",
                date = 1_765_263_900_000L
            ),
            SmsRow(
                id = 2L,
                address = "M-PESA",
                body = "UB81M4P9QR Confirmed. Ksh1,850.00 paid to NAIVAS SUPERMARKET. on 9/12/26 at 6:40 PM. New M-PESA balance is Ksh8,270.00. Transaction cost, Ksh0.00.",
                date = 1_765_294_800_000L
            ),
            SmsRow(
                id = 3L,
                address = "SAFARICOM",
                body = "UC72N5X1VT Confirmed.You have received Ksh5,000.00 from JANE WANJIKU 0722111222 on 8/12/26 at 9:30 AM New M-PESA balance is Ksh13,270.00.",
                date = 1_765_175_400_000L
            ),
            SmsRow(
                id = 4L,
                address = "Jumia",
                body = "Your order #99812 is Confirmed for delivery today.",
                date = 1_765_170_000_000L
            ),
            SmsRow(
                id = 5L,
                address = "MPESA",
                body = "Enjoy zero fees on your first M-PESA Global transfer this week!",
                date = 1_765_160_000_000L
            ),
            SmsRow(
                id = 6L,
                address = "MPESA",
                body = "UA94K7L2MP Confirmed. Ksh4,200.00 sent to KPLC PREPAID for account 1423901122 on 9/12/26 at 10:05 AM New M-PESA balance is Ksh10,120.00. Transaction cost, Ksh23.00.",
                date = 1_765_263_900_000L
            )
        )

        val cursor = fakeSmsCursor(rows)
        val batch = MpesaSmsInboxScanner.parseCursor(cursor, "Africa/Nairobi")

        assertEquals(3, batch.parsedEntities.size)
        assertEquals(1, batch.unparsedCount)
        assertEquals(1, batch.intraBatchDuplicatesSkipped)
        assertEquals(5, batch.totalMpesaSmsRead)
        assertEquals(
            listOf("UA94K7L2MP", "UB81M4P9QR", "UC72N5X1VT"),
            batch.parsedEntities.map { it.transactionCode }
        )
    }

    @Test
    fun selectRealMpesaAccount_ignoresSampleRecordsAndPicksRealMpesa() {
        val sampleMpesa = FinancialAccount(
            id = "sample_mpesa",
            name = "M-PESA Personal",
            accountType = AccountType.MPESA.name,
            sampleRecord = true
        )
        val realBank = FinancialAccount(
            id = "acc_kcb",
            name = "KCB Bank",
            accountType = AccountType.BANK.name,
            sampleRecord = false
        )
        val realMpesa = FinancialAccount(
            id = "acc_mpesa_real",
            name = "My M-PESA",
            accountType = AccountType.MPESA.name,
            sampleRecord = false
        )

        assertNull(MpesaSmsAutoImporter.selectRealMpesaAccount(listOf(sampleMpesa, realBank)))
        val chosen = MpesaSmsAutoImporter.selectRealMpesaAccount(listOf(sampleMpesa, realBank, realMpesa))
        assertNotNull(chosen)
        assertEquals("acc_mpesa_real", chosen?.id)
    }

    @Test
    fun mergeMultipartBodies_reconstructsSplitSmsBeforeParsing() {
        val merged = MpesaSmsAutoImporter.mergeMultipartBodies(
            listOf(
                "MPESA" to "UD11K9P2AA Confirmed. Ksh3,000.00 sent to",
                "MPESA" to "BRIAN OTIENO 0712345678 on 9/12/26 at 2:15 PM New M-PESA balance is Ksh12,400.00. Transaction cost, Ksh28.00."
            )
        )
        assertEquals(1, merged.size)
        val parsed = MpesaSmsParser.parse(merged.first().second, "Africa/Nairobi").getOrThrow()
        assertEquals("UD11K9P2AA", parsed.receiptCode)
        assertEquals(3000.0, parsed.amount, 0.01)
        assertEquals(28.0, parsed.transactionCost, 0.01)
        assertEquals("BRIAN OTIENO", parsed.counterpartyName)
    }

    @Test
    fun buildPromotionPlan_deduplicatesExistingLedgerAndHandlesFees() {
        val entities = listOf(
            MpesaSmsEntity(
                transactionCode = "EXISTING01",
                transactionType = MpesaSmsTemplateType.BUY_GOODS.name,
                ledgerType = TransactionType.EXPENSE.name,
                amountKes = 500.0,
                transactionCostKes = 0.0,
                counterpartyName = "JAVA HOUSE",
                counterpartyIdentifier = null,
                suggestedCategory = "Food",
                timestampMillis = 1_765_200_000_000L,
                timestampInferred = false,
                balanceAfterKes = 12_000.0,
                rawMessage = "EXISTING01 Confirmed. Ksh500.00 paid to JAVA HOUSE. on 9/12/26 at 12:00 PM New M-PESA balance is Ksh12,000.00."
            ),
            MpesaSmsEntity(
                transactionCode = "NEWCODE02",
                transactionType = MpesaSmsTemplateType.PAYBILL.name,
                ledgerType = TransactionType.EXPENSE.name,
                amountKes = 2400.0,
                transactionCostKes = 23.0,
                counterpartyName = "KPLC PREPAID",
                counterpartyIdentifier = "1423901122",
                suggestedCategory = "Utilities",
                timestampMillis = 1_765_210_000_000L,
                timestampInferred = false,
                balanceAfterKes = 9_577.0,
                rawMessage = "NEWCODE02 Confirmed. Ksh2,400.00 sent to KPLC PREPAID for account 1423901122 on 9/12/26 at 1:00 PM New M-PESA balance is Ksh9,577.00. Transaction cost, Ksh23.00."
            )
        )

        val existingTx = listOf(
            FinancialTransaction(
                id = "tx_existing",
                description = "JAVA HOUSE",
                amount = 500.0,
                referenceNumber = "EXISTING01"
            )
        )

        val plan = MpesaSmsAutoImporter.buildPromotionPlan(
            records = entities,
            existingTransactions = existingTx,
            targetAccountId = "acc_mpesa_real",
            combineFeeWithMain = false,
            currencyCode = "KES",
            localeTag = "en-KE",
            timezoneId = "Africa/Nairobi"
        )

        assertEquals(1, plan.duplicateCount)
        assertEquals(listOf("EXISTING01", "NEWCODE02"), plan.codesToMarkImported)
        assertEquals(2, plan.transactionsToCommit.size)
        assertEquals("NEWCODE02", plan.transactionsToCommit[0].referenceNumber)
        assertEquals("NEWCODE02-FEE", plan.transactionsToCommit[1].referenceNumber)
        assertEquals(2400.0, plan.transactionsToCommit[0].amount, 0.01)
        assertEquals(23.0, plan.transactionsToCommit[1].amount, 0.01)
    }

    private data class SmsRow(
        val id: Long,
        val address: String,
        val body: String,
        val date: Long
    )

    private fun fakeSmsCursor(rows: List<SmsRow>): Cursor {
        val columns = arrayOf("_id", "address", "body", "date")
        var position = -1
        return Proxy.newProxyInstance(
            Cursor::class.java.classLoader,
            arrayOf(Cursor::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getColumnIndex" -> columns.indexOf(args?.getOrNull(0) as? String)
                "moveToNext" -> {
                    position += 1
                    position < rows.size
                }
                "isNull" -> false
                "getLong" -> {
                    val idx = args?.getOrNull(0) as? Int ?: -1
                    val row = rows[position]
                    when (idx) {
                        0 -> row.id
                        3 -> row.date
                        else -> 0L
                    }
                }
                "getString" -> {
                    val idx = args?.getOrNull(0) as? Int ?: -1
                    val row = rows[position]
                    when (idx) {
                        1 -> row.address
                        2 -> row.body
                        else -> ""
                    }
                }
                "close" -> Unit
                "getCount" -> rows.size
                "getPosition" -> position
                else -> null
            }
        } as Cursor
    }
}
