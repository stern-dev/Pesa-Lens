package com.example.domain.importparser

import com.example.data.model.DefaultCategories
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionSource
import com.example.data.model.TransactionType
import com.example.domain.engine.LocaleFormatter
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

enum class MpesaSmsTemplateType(val label: String) {
    SENT_MONEY("Send Money"),
    RECEIVED_MONEY("Received Money"),
    BUY_GOODS("Buy Goods / Till"),
    PAYBILL("PayBill"),
    AGENT_WITHDRAWAL("Agent Withdrawal"),
    FULIZA("Fuliza M-PESA"),
    AIRTIME("Airtime & Bundles"),
    SAVINGS("Savings / M-Shwari"),
    REVERSAL("Reversal"),
    OTHER("Other M-PESA")
}

data class MpesaSmsParseResult(
    val receiptCode: String,
    val amount: Double,
    val transactionCost: Double,
    val txType: TransactionType,
    val counterparty: String,
    val suggestedCategory: String,
    val timestampMillis: Long,
    val timestampInferred: Boolean,
    val mpesaBalanceAfter: Double?,
    val detectedIntentLabel: String,
    val rawSms: String,
    val templateType: MpesaSmsTemplateType = MpesaSmsTemplateType.OTHER,
    val counterpartyName: String = counterparty,
    val counterpartyIdentifier: String? = null
)

object MpesaSmsParser {

    val sampleMessages: List<Pair<String, String>> = listOf(
        "PayBill (KPLC)" to "UA94K7L2MP Confirmed. Ksh4,200.00 sent to KPLC PREPAID for account 1423901122 on 9/12/26 at 10:05 AM New M-PESA balance is Ksh10,120.00. Transaction cost, Ksh23.00.",
        "Buy Goods (Naivas)" to "UB81M4P9QR Confirmed. Ksh1,850.00 paid to NAIVAS SUPERMARKET WESTLANDS. on 9/12/26 at 6:40 PM.New M-PESA balance is Ksh8,270.00. Transaction cost, Ksh0.00.",
        "Received Money" to "UC72N5X1VT Confirmed.You have received Ksh15,000.00 from JANE WANJIKU 0722111222 on 8/12/26 at 9:30 AM New M-PESA balance is Ksh23,270.00."
    )

    private val receiptPrefixRegex = Regex("""^\s*([A-Z0-9]{8,14})\s+Confirmed\b""", RegexOption.IGNORE_CASE)
    private val receiptAnywhereRegex = Regex("""\b([A-Z0-9]{8,14})\s+Confirmed\b""", RegexOption.IGNORE_CASE)
    private val currencyAmountRegex = Regex(
        """(?:Ksh|KSh|KES)\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val transactionCostRegex = Regex(
        """Transaction\s+cost,?\s*(?:Ksh|KSh|KES)?\s*([0-9,]+(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val accessFeeRegex = Regex(
        """Access\s+Fee\s+charged\s*(?:Ksh|KSh|KES)?\s*([0-9,]+(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val newBalanceRegex = Regex(
        """New\s+M-PESA\s+balance\s+is\s*(?:Ksh|KSh|KES)?\s*([0-9,]+(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val timestampRegex = Regex(
        """\bon\s+(\d{1,2}[/-]\d{1,2}[/-]\d{2,4})\s+at\s+(\d{1,2}:\d{2}(?:\s*[AP]M)?)\b""",
        RegexOption.IGNORE_CASE
    )

    private val payBillRegex = Regex(
        """(?:sent|paid)\s+to\s+(.+?)\s+for\s+account\s+([^\s.,]+?)(?=\s+on\s+\d|\s*\.\s*New|\s+New\s+M-PESA|\s*$)""",
        RegexOption.IGNORE_CASE
    )
    private val receivedRegex = Regex(
        """received\s+(?:Ksh|KSh|KES)\s*[0-9,]+(?:\.[0-9]{1,2})?\s+from\s+(.+?)(?=\s+on\s+\d|\s*\.\s*New|\s+New\s+M-PESA|\s*$)""",
        RegexOption.IGNORE_CASE
    )
    private val buyGoodsRegex = Regex(
        """paid\s+to\s+(.+?)(?=\s+on\s+\d|\s*\.\s*New|\s+New\s+M-PESA|\s*$)""",
        RegexOption.IGNORE_CASE
    )
    private val sentToRegex = Regex(
        """sent\s+to\s+(.+?)(?=\s+on\s+\d|\s*\.\s*New|\s+New\s+M-PESA|\s*$)""",
        RegexOption.IGNORE_CASE
    )
    private val withdrawRegex = Regex(
        """Withdraw\s+(?:Ksh|KSh|KES)\s*[0-9,]+(?:\.[0-9]{1,2})?\s+from\s+(.+?)(?=\s+on\s+\d|\s+New\s+M-PESA|\s*\.\s*New|\s*$)""",
        RegexOption.IGNORE_CASE
    )
    private val airtimeForRegex = Regex(
        """bought\s+(?:Ksh|KSh|KES)\s*[0-9,]+(?:\.[0-9]{1,2})?\s+of\s+airtime(?:\s+for\s+([0-9+]+))?""",
        RegexOption.IGNORE_CASE
    )
    private val phoneNumberRegex = Regex("""(\+?254\d{9}|\b0[17]\d{8}\b)""")
    private val trailingDigitsRegex = Regex("""^(.*?)\s+(\d{5,12})$""")
    private val agentPrefixRegex = Regex("""^(\d{4,10})\s*[-–]\s*(.+)$""")

    fun looksLikeMpesaSms(rawText: String?): Boolean {
        if (rawText.isNullOrBlank()) return false
        val normalized = rawText.trim()
        val hasReceipt = receiptPrefixRegex.containsMatchIn(normalized) || receiptAnywhereRegex.containsMatchIn(normalized)
        val hasMpesaHint = normalized.contains("M-PESA", ignoreCase = true) ||
            normalized.contains("Fuliza", ignoreCase = true) ||
            normalized.contains("Ksh", ignoreCase = true)
        return hasReceipt && hasMpesaHint && currencyAmountRegex.containsMatchIn(normalized)
    }

    fun parse(
        rawSms: String,
        timezoneId: String = "Africa/Nairobi",
        nowMillis: Long = System.currentTimeMillis()
    ): Result<MpesaSmsParseResult> {
        val cleaned = rawSms.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("Paste or share an M-PESA confirmation SMS first."))
        }

        val receiptMatch = receiptPrefixRegex.find(cleaned) ?: receiptAnywhereRegex.find(cleaned)
            ?: return Result.failure(
                IllegalArgumentException("No M-PESA confirmation receipt code found (expected format like 'UA94K7L2MP Confirmed.').")
            )
        val receiptCode = receiptMatch.groupValues[1].trim().uppercase(Locale.US)

        val amount = parsePrimaryAmount(cleaned)
            ?: return Result.failure(
                IllegalArgumentException("Could not find a KSh transaction amount in this M-PESA message.")
            )

        val cost = parseAmountString(transactionCostRegex.find(cleaned)?.groupValues?.getOrNull(1))
            ?: parseAmountString(accessFeeRegex.find(cleaned)?.groupValues?.getOrNull(1))
            ?: 0.0

        val newBalance = parseAmountString(newBalanceRegex.find(cleaned)?.groupValues?.getOrNull(1))
        val parsedTs = parseMpesaTimestamp(cleaned, timezoneId)
        val timestampMillis = parsedTs ?: nowMillis

        val classification = classifyAndExtract(cleaned, receiptCode)
        val suggestedCategory = if (classification.explicitCategory != null) {
            classification.explicitCategory
        } else {
            StatementImportEngine.suggestCategory(classification.counterparty, classification.txType)
        }

        val finalType = when {
            classification.txType == TransactionType.EXPENSE && suggestedCategory == "Debt Repayments" -> TransactionType.DEBT_REPAYMENT
            classification.txType == TransactionType.EXPENSE && suggestedCategory == "Savings" -> TransactionType.SAVINGS_CONTRIBUTION
            else -> classification.txType
        }

        return Result.success(
            MpesaSmsParseResult(
                receiptCode = receiptCode,
                amount = amount,
                transactionCost = cost,
                txType = finalType,
                counterparty = classification.counterparty.take(140),
                suggestedCategory = suggestedCategory,
                timestampMillis = timestampMillis,
                timestampInferred = parsedTs == null,
                mpesaBalanceAfter = newBalance,
                detectedIntentLabel = classification.intentLabel,
                rawSms = rawSms.trim().take(480),
                templateType = classification.templateType,
                counterpartyName = classification.counterpartyName.take(100),
                counterpartyIdentifier = classification.counterpartyIdentifier?.take(48)
            )
        )
    }

    fun findDuplicateTransaction(
        receiptCode: String,
        existingTransactions: List<FinancialTransaction>
    ): FinancialTransaction? {
        val norm = receiptCode.trim().uppercase(Locale.US)
        if (norm.isBlank()) return null
        val feeRef = "${norm.take(58)}-FEE"
        return existingTransactions.firstOrNull { tx ->
            val existingRef = tx.referenceNumber?.trim()?.uppercase(Locale.US).orEmpty()
            existingRef == norm || existingRef == feeRef
        }
    }

    fun buildTransactions(
        parsed: MpesaSmsParseResult,
        description: String,
        category: String,
        txType: TransactionType,
        accountId: String,
        currencyCode: String,
        localeTag: String,
        combineFeeWithMain: Boolean
    ): List<FinancialTransaction> {
        val cleanDesc = description.trim().ifBlank { parsed.counterparty }.take(150)
        val cleanCategory = category.trim().ifBlank { parsed.suggestedCategory }.take(40)
        val hasFee = parsed.transactionCost >= 0.01
        val mainAmount = if (combineFeeWithMain && hasFee) {
            parsed.amount + parsed.transactionCost
        } else {
            parsed.amount
        }

        val balanceNote = parsed.mpesaBalanceAfter?.let {
            "M-PESA bal after: ${LocaleFormatter.formatMoney(it, currencyCode, localeTag = localeTag)}"
        }
        val combinedFeeNote = if (combineFeeWithMain && hasFee) {
            "Includes fee ${LocaleFormatter.formatMoney(parsed.transactionCost, currencyCode, localeTag = localeTag)}"
        } else null

        val mainNotes = listOfNotNull(parsed.detectedIntentLabel, combinedFeeNote, balanceNote)
            .joinToString(" • ")
            .take(290)
            .ifBlank { null }

        val mainTx = FinancialTransaction(
            dateMillis = parsed.timestampMillis,
            description = cleanDesc,
            amount = mainAmount,
            currency = currencyCode,
            localeTag = localeTag,
            txType = txType.name,
            category = cleanCategory,
            accountId = accountId,
            referenceNumber = parsed.receiptCode,
            source = TransactionSource.MPESA.name,
            notes = mainNotes,
            rawLine = parsed.rawSms,
            essential = DefaultCategories.essentialDefaults.contains(cleanCategory)
        )

        if (!combineFeeWithMain && hasFee) {
            val feeTx = FinancialTransaction(
                dateMillis = parsed.timestampMillis,
                description = "M-PESA Fee • $cleanDesc".take(150),
                amount = parsed.transactionCost,
                currency = currencyCode,
                localeTag = localeTag,
                txType = TransactionType.EXPENSE.name,
                category = "Transaction Fees",
                accountId = accountId,
                referenceNumber = "${parsed.receiptCode.take(58)}-FEE",
                source = TransactionSource.MPESA.name,
                notes = "M-PESA transaction cost for ${parsed.receiptCode}",
                rawLine = parsed.rawSms,
                essential = false
            )
            return listOf(mainTx, feeTx)
        }

        return listOf(mainTx)
    }

    private data class Classification(
        val txType: TransactionType,
        val counterparty: String,
        val intentLabel: String,
        val templateType: MpesaSmsTemplateType,
        val counterpartyName: String,
        val counterpartyIdentifier: String? = null,
        val explicitCategory: String? = null
    )

    private fun splitNameAndPhoneOrNumber(raw: String): Pair<String, String?> {
        val cleaned = cleanCounterparty(raw)
        phoneNumberRegex.find(cleaned)?.let { phoneMatch ->
            val phone = phoneMatch.value.trim()
            val name = cleaned.removeRange(phoneMatch.range)
                .replace(Regex("""\s+"""), " ")
                .trim()
                .trimEnd('-', ',', '.')
            return (name.ifBlank { phone }) to phone
        }
        trailingDigitsRegex.find(cleaned)?.let { numMatch ->
            val name = numMatch.groupValues[1].trim().trimEnd('-', ',', '.')
            val num = numMatch.groupValues[2].trim()
            if (name.isNotBlank()) return name to num
        }
        return cleaned to null
    }

    private fun classifyAndExtract(text: String, receiptCode: String): Classification {
        val lower = text.lowercase(Locale.US)

        if ("reversed" in lower) {
            return Classification(
                txType = TransactionType.INCOME,
                counterparty = "M-PESA Transaction Reversal ($receiptCode)",
                intentLabel = MpesaSmsTemplateType.REVERSAL.label,
                templateType = MpesaSmsTemplateType.REVERSAL,
                counterpartyName = "M-PESA Reversal",
                counterpartyIdentifier = receiptCode,
                explicitCategory = "Other Income"
            )
        }

        if ("partially pay your fuliza" in lower || "fully pay your fuliza" in lower || "paid to fuliza" in lower) {
            return Classification(
                txType = TransactionType.DEBT_REPAYMENT,
                counterparty = "Fuliza M-PESA Repayment",
                intentLabel = "Fuliza Repayment",
                templateType = MpesaSmsTemplateType.FULIZA,
                counterpartyName = "Fuliza M-PESA",
                counterpartyIdentifier = "Fuliza Repayment",
                explicitCategory = "Debt Repayments"
            )
        }

        if ("fuliza m-pesa amount is" in lower) {
            return Classification(
                txType = TransactionType.EXPENSE,
                counterparty = "Fuliza M-PESA Overdraft Draw",
                intentLabel = MpesaSmsTemplateType.FULIZA.label,
                templateType = MpesaSmsTemplateType.FULIZA,
                counterpartyName = "Fuliza M-PESA",
                counterpartyIdentifier = "Overdraft",
                explicitCategory = "Other"
            )
        }

        if ("transferred to m-shwari" in lower || "lock savings" in lower || "sent to m-shwari" in lower || "ziidi" in lower || "mali" in lower) {
            return Classification(
                txType = TransactionType.SAVINGS_CONTRIBUTION,
                counterparty = "M-PESA Savings Deposit",
                intentLabel = "Savings Deposit",
                templateType = MpesaSmsTemplateType.SAVINGS,
                counterpartyName = "M-Shwari / Savings",
                explicitCategory = "Savings"
            )
        }

        if ("from m-shwari" in lower || "withdrawn from m-shwari" in lower) {
            return Classification(
                txType = TransactionType.INCOME,
                counterparty = "M-Shwari Transfer to M-PESA",
                intentLabel = "Savings Withdrawal",
                templateType = MpesaSmsTemplateType.SAVINGS,
                counterpartyName = "M-Shwari",
                explicitCategory = "Other Income"
            )
        }

        receivedRegex.find(text)?.let { m ->
            val rawSender = cleanCounterparty(m.groupValues[1])
            val (senderName, senderId) = splitNameAndPhoneOrNumber(rawSender)
            return Classification(
                txType = TransactionType.INCOME,
                counterparty = if (rawSender.isNotBlank()) "From $rawSender" else "M-PESA Received",
                intentLabel = MpesaSmsTemplateType.RECEIVED_MONEY.label,
                templateType = MpesaSmsTemplateType.RECEIVED_MONEY,
                counterpartyName = senderName.ifBlank { "M-PESA Sender" },
                counterpartyIdentifier = senderId
            )
        }

        withdrawRegex.find(text)?.let { m ->
            val rawAgent = cleanCounterparty(m.groupValues[1])
            val agentMatch = agentPrefixRegex.find(rawAgent)
            val agentNumber = agentMatch?.groupValues?.getOrNull(1)?.trim()
            val agentName = agentMatch?.groupValues?.getOrNull(2)?.trim()?.ifBlank { rawAgent } ?: rawAgent
            return Classification(
                txType = TransactionType.EXPENSE,
                counterparty = if (rawAgent.isNotBlank()) "Cash Withdrawal • $rawAgent" else "M-PESA Agent Withdrawal",
                intentLabel = "Agent / ATM Withdrawal",
                templateType = MpesaSmsTemplateType.AGENT_WITHDRAWAL,
                counterpartyName = agentName.ifBlank { "M-PESA Agent" },
                counterpartyIdentifier = agentNumber,
                explicitCategory = "Other"
            )
        }

        airtimeForRegex.find(text)?.let { m ->
            val targetPhone = m.groupValues.getOrNull(1)?.trim().orEmpty()
            val desc = if (targetPhone.isNotBlank()) "Airtime for $targetPhone" else "Safaricom Airtime"
            return Classification(
                txType = TransactionType.EXPENSE,
                counterparty = desc,
                intentLabel = MpesaSmsTemplateType.AIRTIME.label,
                templateType = MpesaSmsTemplateType.AIRTIME,
                counterpartyName = "Safaricom Airtime",
                counterpartyIdentifier = targetPhone.ifBlank { "Self" },
                explicitCategory = "Communication"
            )
        }

        payBillRegex.find(text)?.let { m ->
            val business = cleanCounterparty(m.groupValues[1])
            val acct = m.groupValues[2].trim().trimEnd('.', ',')
            val desc = if (acct.isNotBlank()) "$business (Acct: $acct)" else business
            return Classification(
                txType = TransactionType.EXPENSE,
                counterparty = desc.ifBlank { "M-PESA PayBill" },
                intentLabel = MpesaSmsTemplateType.PAYBILL.label,
                templateType = MpesaSmsTemplateType.PAYBILL,
                counterpartyName = business.ifBlank { "PayBill Merchant" },
                counterpartyIdentifier = acct.ifBlank { null }
            )
        }

        buyGoodsRegex.find(text)?.let { m ->
            val rawMerchant = cleanCounterparty(m.groupValues[1])
            val (merchantName, tillNum) = splitNameAndPhoneOrNumber(rawMerchant)
            return Classification(
                txType = TransactionType.EXPENSE,
                counterparty = rawMerchant.ifBlank { "M-PESA Till Payment" },
                intentLabel = MpesaSmsTemplateType.BUY_GOODS.label,
                templateType = MpesaSmsTemplateType.BUY_GOODS,
                counterpartyName = merchantName.ifBlank { "Merchant Till" },
                counterpartyIdentifier = tillNum
            )
        }

        sentToRegex.find(text)?.let { m ->
            val rawRecipient = cleanCounterparty(m.groupValues[1])
            val (recipientName, phone) = splitNameAndPhoneOrNumber(rawRecipient)
            return Classification(
                txType = TransactionType.EXPENSE,
                counterparty = rawRecipient.ifBlank { "M-PESA Transfer" },
                intentLabel = MpesaSmsTemplateType.SENT_MONEY.label,
                templateType = MpesaSmsTemplateType.SENT_MONEY,
                counterpartyName = recipientName.ifBlank { "M-PESA Recipient" },
                counterpartyIdentifier = phone
            )
        }

        return Classification(
            txType = TransactionType.EXPENSE,
            counterparty = "M-PESA Transaction ($receiptCode)",
            intentLabel = "M-PESA SMS",
            templateType = MpesaSmsTemplateType.OTHER,
            counterpartyName = "M-PESA",
            counterpartyIdentifier = receiptCode
        )
    }

    private fun cleanCounterparty(raw: String): String {
        return raw.trim()
            .trimEnd('.', ',', ';')
            .replace(Regex("""\s+"""), " ")
    }

    private fun parsePrimaryAmount(text: String): Double? {
        val costRange = transactionCostRegex.find(text)?.range
        val feeRange = accessFeeRegex.find(text)?.range
        val balRange = newBalanceRegex.find(text)?.range

        for (match in currencyAmountRegex.findAll(text)) {
            val start = match.range.first
            val insideCost = costRange != null && start in costRange
            val insideFee = feeRange != null && start in feeRange
            val insideBal = balRange != null && start in balRange
            if (!insideCost && !insideFee && !insideBal) {
                val parsed = parseAmountString(match.groupValues[1])
                if (parsed != null && parsed > 0.0) return parsed
            }
        }
        return null
    }

    private fun parseAmountString(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        return raw.replace(",", "").trim().toDoubleOrNull()
    }

    private fun parseMpesaTimestamp(text: String, timezoneId: String): Long? {
        val m = timestampRegex.find(text) ?: return null
        val datePart = m.groupValues[1].trim()
        val timePart = m.groupValues[2].trim().uppercase(Locale.US).replace(Regex("\\s+"), " ")
        val combined = "$datePart $timePart"
        val tz = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        val patterns = listOf(
            "d/M/yy h:mm a",
            "d/M/yyyy h:mm a",
            "d-M-yy h:mm a",
            "d-M-yyyy h:mm a",
            "d/M/yy H:mm",
            "d/M/yyyy H:mm"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    timeZone = tz
                }
                val parsed = sdf.parse(combined)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }
}
