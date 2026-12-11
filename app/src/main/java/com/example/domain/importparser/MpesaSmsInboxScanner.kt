package com.example.domain.importparser

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.Telephony
import com.example.data.local.MpesaSmsEntity

data class SmsInboxScanBatch(
    val totalMpesaSmsRead: Int,
    val parsedEntities: List<MpesaSmsEntity>,
    val unparsedCount: Int,
    val intraBatchDuplicatesSkipped: Int
)

object MpesaSmsInboxScanner {

    private val smsInboxUri: Uri by lazy { Telephony.Sms.Inbox.CONTENT_URI } // content://sms/inbox
    const val MPESA_SENDER_PRIMARY = "MPESA"
    const val MPESA_SENDER_HYPHENATED = "M-PESA"

    private const val COL_ID = "_id"
    private const val COL_ADDRESS = "address"
    private const val COL_BODY = "body"
    private const val COL_DATE = "date"

    private val PROJECTION = arrayOf(COL_ID, COL_ADDRESS, COL_BODY, COL_DATE)

    private const val SELECTION =
        "UPPER($COL_ADDRESS) LIKE ? OR UPPER($COL_ADDRESS) LIKE ? OR " +
            "UPPER($COL_ADDRESS) LIKE ? OR $COL_BODY LIKE ?"

    private val SELECTION_ARGS = arrayOf("%MPESA%", "%M-PESA%", "%SAFARICOM%", "%Confirmed%")

    private const val SORT_ORDER = "$COL_DATE DESC"

    fun scanInbox(
        contentResolver: ContentResolver,
        timezoneId: String = "Africa/Nairobi"
    ): SmsInboxScanBatch {
        val cursor = contentResolver.query(
            smsInboxUri,
            PROJECTION,
            SELECTION,
            SELECTION_ARGS,
            SORT_ORDER
        ) ?: return SmsInboxScanBatch(
            totalMpesaSmsRead = 0,
            parsedEntities = emptyList(),
            unparsedCount = 0,
            intraBatchDuplicatesSkipped = 0
        )

        cursor.use { c ->
            return parseCursor(c, timezoneId)
        }
    }

    fun parseCursor(
        cursor: Cursor,
        timezoneId: String = "Africa/Nairobi"
    ): SmsInboxScanBatch {
        val idIdx = cursor.getColumnIndex(COL_ID)
        val addrIdx = cursor.getColumnIndex(COL_ADDRESS)
        val bodyIdx = cursor.getColumnIndex(COL_BODY)
        val dateIdx = cursor.getColumnIndex(COL_DATE)

        var totalRead = 0
        var unparsed = 0
        var intraBatchDuplicates = 0
        val seenCodes = LinkedHashSet<String>()
        val entities = mutableListOf<MpesaSmsEntity>()

        while (cursor.moveToNext()) {
            val sender = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty().trim() else ""
            val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
            val senderIsMpesa = isMpesaSender(sender)
            val bodyLooksMpesa = !senderIsMpesa && MpesaSmsParser.looksLikeMpesaSms(body)
            if (!senderIsMpesa && !bodyLooksMpesa) continue

            totalRead += 1
            val smsId = if (idIdx >= 0 && !cursor.isNull(idIdx)) cursor.getLong(idIdx) else null
            val smsDateMillis = if (dateIdx >= 0 && !cursor.isNull(dateIdx)) {
                cursor.getLong(dateIdx).takeIf { it > 0L } ?: System.currentTimeMillis()
            } else {
                System.currentTimeMillis()
            }

            val parsed = MpesaSmsParser.parse(
                rawSms = body,
                timezoneId = timezoneId,
                nowMillis = smsDateMillis
            ).getOrNull()

            if (parsed == null) {
                if (senderIsMpesa) {
                    unparsed += 1
                }
                continue
            }

            if (!seenCodes.add(parsed.receiptCode)) {
                intraBatchDuplicates += 1
                continue
            }

            entities += toEntity(parsed = parsed, smsInboxId = smsId)
        }

        return SmsInboxScanBatch(
            totalMpesaSmsRead = totalRead,
            parsedEntities = entities,
            unparsedCount = unparsed,
            intraBatchDuplicatesSkipped = intraBatchDuplicates
        )
    }

    fun isMpesaSender(sender: String): Boolean {
        val norm = sender.trim().uppercase(java.util.Locale.US)
        if (norm.isBlank()) return false
        return norm == MPESA_SENDER_PRIMARY ||
            norm == MPESA_SENDER_HYPHENATED ||
            norm.contains("MPESA") ||
            norm.contains("M-PESA") ||
            norm.contains("M PESA")
    }

    fun toEntity(
        parsed: MpesaSmsParseResult,
        smsInboxId: Long? = null,
        importedToLedger: Boolean = false,
        linkedAccountId: String? = null
    ): MpesaSmsEntity = MpesaSmsEntity(
        transactionCode = parsed.receiptCode,
        transactionType = parsed.templateType.name,
        ledgerType = parsed.txType.name,
        amountKes = parsed.amount,
        transactionCostKes = parsed.transactionCost,
        counterpartyName = parsed.counterpartyName,
        counterpartyIdentifier = parsed.counterpartyIdentifier,
        suggestedCategory = parsed.suggestedCategory,
        timestampMillis = parsed.timestampMillis,
        timestampInferred = parsed.timestampInferred,
        balanceAfterKes = parsed.mpesaBalanceAfter,
        rawMessage = parsed.rawSms,
        smsInboxId = smsInboxId,
        importedToLedger = importedToLedger,
        linkedAccountId = linkedAccountId
    )
}
