package com.example

import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionSource
import com.example.data.model.TransactionType
import com.example.domain.importparser.MpesaSmsParser
import com.example.domain.importparser.MpesaSmsTemplateType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class MpesaSmsParserTest {

    @Test
    fun parseSentMoneyQgh7Sms_extractsPhoneIdentifierAndTemplateType() {
        val sms = "QGH7X9K2LP Confirmed. Ksh2,500.00 sent to BRIAN OTIENO 0712345678 on 9/12/26 at 2:15 PM New M-PESA balance is Ksh12,400.00. Transaction cost, Ksh28.00."
        val res = MpesaSmsParser.parse(sms, "Africa/Nairobi")
        assertTrue(res.isSuccess)
        val parsed = res.getOrThrow()

        assertEquals("QGH7X9K2LP", parsed.receiptCode)
        assertEquals(MpesaSmsTemplateType.SENT_MONEY, parsed.templateType)
        assertEquals(2500.0, parsed.amount, 0.01)
        assertEquals(28.0, parsed.transactionCost, 0.01)
        assertEquals(12400.0, parsed.mpesaBalanceAfter ?: 0.0, 0.01)
        assertEquals("BRIAN OTIENO", parsed.counterpartyName)
        assertEquals("0712345678", parsed.counterpartyIdentifier)
        assertEquals(TransactionType.EXPENSE, parsed.txType)
    }

    @Test
    fun parsePayBillSms_extractsReceiptAmountFeeBalanceAndTimestamp() {
        val sms = "UA94K7L2MP Confirmed. Ksh4,200.00 sent to KPLC PREPAID for account 1423901122 on 9/12/26 at 10:05 AM New M-PESA balance is Ksh10,120.00. Transaction cost, Ksh23.00."
        val res = MpesaSmsParser.parse(sms, "Africa/Nairobi")
        assertTrue(res.isSuccess)
        val parsed = res.getOrThrow()

        assertEquals("UA94K7L2MP", parsed.receiptCode)
        assertEquals(MpesaSmsTemplateType.PAYBILL, parsed.templateType)
        assertEquals(4200.0, parsed.amount, 0.01)
        assertEquals(23.0, parsed.transactionCost, 0.01)
        assertEquals(10120.0, parsed.mpesaBalanceAfter ?: 0.0, 0.01)
        assertEquals(TransactionType.EXPENSE, parsed.txType)
        assertEquals("Utilities", parsed.suggestedCategory)
        assertEquals("PayBill", parsed.detectedIntentLabel)
        assertEquals("KPLC PREPAID", parsed.counterpartyName)
        assertEquals("1423901122", parsed.counterpartyIdentifier)
        assertTrue(parsed.counterparty.contains("KPLC PREPAID"))
        assertTrue(parsed.counterparty.contains("1423901122"))
        assertFalse(parsed.timestampInferred)

        val cal = Calendar.getInstance(TimeZone.getTimeZone("Africa/Nairobi")).apply {
            timeInMillis = parsed.timestampMillis
        }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(9, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(10, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(5, cal.get(Calendar.MINUTE))
    }

    @Test
    fun parseBuyGoodsAndReceivedSms_extractsCorrectDirectionsAndCategories() {
        val tillSms = "UB81M4P9QR Confirmed. Ksh1,850.00 paid to NAIVAS SUPERMARKET WESTLANDS. on 9/12/26 at 6:40 PM.New M-PESA balance is Ksh8,270.00. Transaction cost, Ksh0.00."
        val till = MpesaSmsParser.parse(tillSms).getOrThrow()
        assertEquals("UB81M4P9QR", till.receiptCode)
        assertEquals(MpesaSmsTemplateType.BUY_GOODS, till.templateType)
        assertEquals(1850.0, till.amount, 0.01)
        assertEquals(0.0, till.transactionCost, 0.01)
        assertEquals(TransactionType.EXPENSE, till.txType)
        assertEquals("Food", till.suggestedCategory)
        assertEquals("Buy Goods / Till", till.detectedIntentLabel)
        assertEquals("NAIVAS SUPERMARKET WESTLANDS", till.counterpartyName)

        val receivedSms = "UC72N5X1VT Confirmed.You have received Ksh15,000.00 from JANE WANJIKU 0722111222 on 8/12/26 at 9:30 AM New M-PESA balance is Ksh23,270.00."
        val rec = MpesaSmsParser.parse(receivedSms).getOrThrow()
        assertEquals("UC72N5X1VT", rec.receiptCode)
        assertEquals(MpesaSmsTemplateType.RECEIVED_MONEY, rec.templateType)
        assertEquals(15000.0, rec.amount, 0.01)
        assertEquals(TransactionType.INCOME, rec.txType)
        assertEquals("Received Money", rec.detectedIntentLabel)
        assertEquals("JANE WANJIKU", rec.counterpartyName)
        assertEquals("0722111222", rec.counterpartyIdentifier)
        assertTrue(rec.counterparty.contains("JANE WANJIKU"))
    }

    @Test
    fun parseWithdrawalAirtimeFulizaAndSavingsSms_classifiesAccurately() {
        val withdrawSms = "UD11K9P2AA Confirmed.on 7/12/26 at 4:10 PM Withdraw Ksh3,000.00 from 123456 - Quickmart Agent Westlands New M-PESA balance is Ksh5,270.00. Transaction cost, Ksh29.00."
        val w = MpesaSmsParser.parse(withdrawSms).getOrThrow()
        assertEquals("UD11K9P2AA", w.receiptCode)
        assertEquals(MpesaSmsTemplateType.AGENT_WITHDRAWAL, w.templateType)
        assertEquals(3000.0, w.amount, 0.01)
        assertEquals(29.0, w.transactionCost, 0.01)
        assertEquals("Agent / ATM Withdrawal", w.detectedIntentLabel)
        assertEquals("123456", w.counterpartyIdentifier)
        assertEquals("Quickmart Agent Westlands", w.counterpartyName)

        val airtimeSms = "UE22M8L4BB Confirmed.You bought Ksh200.00 of airtime on 6/12/26 at 11:20 AM.New M-PESA balance is Ksh5,070.00. Transaction cost, Ksh0.00."
        val air = MpesaSmsParser.parse(airtimeSms).getOrThrow()
        assertEquals(MpesaSmsTemplateType.AIRTIME, air.templateType)
        assertEquals(200.0, air.amount, 0.01)
        assertEquals("Communication", air.suggestedCategory)
        assertEquals("Airtime & Bundles", air.detectedIntentLabel)

        val fulizaSms = "UF33X1R7CC Confirmed. Fuliza M-PESA amount is Ksh1,500.00. Access Fee charged Ksh15.00. Total Fuliza M-PESA outstanding amount is Ksh1,515.00 due on 08/01/27."
        val fuliza = MpesaSmsParser.parse(fulizaSms).getOrThrow()
        assertEquals(MpesaSmsTemplateType.FULIZA, fuliza.templateType)
        assertEquals(1500.0, fuliza.amount, 0.01)
        assertEquals(15.0, fuliza.transactionCost, 0.01)
        assertEquals("Fuliza M-PESA", fuliza.detectedIntentLabel)

        val mshwariSms = "UG44T2W8DD Confirmed. Ksh5,000.00 transferred to M-Shwari account on 5/12/26 at 8:00 AM. New M-PESA balance is Ksh4,000.00."
        val savings = MpesaSmsParser.parse(mshwariSms).getOrThrow()
        assertEquals(MpesaSmsTemplateType.SAVINGS, savings.templateType)
        assertEquals(TransactionType.SAVINGS_CONTRIBUTION, savings.txType)
        assertEquals("Savings", savings.suggestedCategory)
    }

    @Test
    fun buildTransactions_respectsSeparateVsCombinedFeeToggle() {
        val sms = "UA94K7L2MP Confirmed. Ksh4,200.00 sent to KPLC PREPAID for account 1423901122 on 9/12/26 at 10:05 AM New M-PESA balance is Ksh10,120.00. Transaction cost, Ksh23.00."
        val parsed = MpesaSmsParser.parse(sms).getOrThrow()

        val separate = MpesaSmsParser.buildTransactions(
            parsed = parsed,
            description = parsed.counterparty,
            category = parsed.suggestedCategory,
            txType = parsed.txType,
            accountId = "acc_mpesa",
            currencyCode = "KES",
            localeTag = "en-KE",
            combineFeeWithMain = false
        )
        assertEquals(2, separate.size)
        assertEquals(4200.0, separate[0].amount, 0.01)
        assertEquals("UA94K7L2MP", separate[0].referenceNumber)
        assertEquals(TransactionSource.MPESA.name, separate[0].source)
        assertEquals(23.0, separate[1].amount, 0.01)
        assertEquals("Transaction Fees", separate[1].category)
        assertEquals("UA94K7L2MP-FEE", separate[1].referenceNumber)

        val combined = MpesaSmsParser.buildTransactions(
            parsed = parsed,
            description = parsed.counterparty,
            category = parsed.suggestedCategory,
            txType = parsed.txType,
            accountId = "acc_mpesa",
            currencyCode = "KES",
            localeTag = "en-KE",
            combineFeeWithMain = true
        )
        assertEquals(1, combined.size)
        assertEquals(4223.0, combined[0].amount, 0.01)
        assertEquals("UA94K7L2MP", combined[0].referenceNumber)
    }

    @Test
    fun findDuplicateTransaction_catchesMatchingAndFeeReceipts() {
        val existing = listOf(
            FinancialTransaction(
                id = "tx1",
                description = "KPLC Prepaid",
                amount = 4200.0,
                referenceNumber = "UA94K7L2MP"
            )
        )
        assertNotNull(MpesaSmsParser.findDuplicateTransaction("ua94k7l2mp", existing))
        assertNull(MpesaSmsParser.findDuplicateTransaction("ZZ99NEW11A", existing))
        assertTrue(MpesaSmsParser.parse("Hello random non mpesa message").isFailure)
        assertTrue(MpesaSmsParser.looksLikeMpesaSms("UA94K7L2MP Confirmed. Ksh500.00 sent to JOHN on 9/12/26 at 10:00 AM. New M-PESA balance is Ksh1,000.00."))
        assertFalse(MpesaSmsParser.looksLikeMpesaSms("Just a regular chat note"))
    }
}
