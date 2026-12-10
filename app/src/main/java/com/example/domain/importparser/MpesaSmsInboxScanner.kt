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

    val SMS_INBOX_URI: Uri = Telephony.Sms.Inbox.CONTENT_URI // content://sms/inbox
    const val MPESA_SENDER_PRIMARY = "MPESA"
    const val MPESA_SENDER_HYPHENATED = "M-PESA"

    private val PROJECTION = arrayOf(
        Telephony.Sms._ID,
        Telephony.Sms.ADDRESS,
        Telephony.Sms.BODY,
        Telephony.Sms.DATE
    )

    private const val SELECTION =
        "UPPER(${Telephony.Sms.ADDRESS}) = ? OR UPPER(${Telephony.Sms.ADDRESS}) = ?"

    private val SELECTION_ARGS = arrayOf(MPESA_SENDER_PRIMARY, MPESA_SENDER_HYPHENATED)

    private const val SORT_ORDER = "${Telephony.Sms.DATE} DESC"

    fun scanInbox(
        contentResolver: ContentResolver,
        timezoneId: String = "Africa/Nairobi"
    ): SmsInboxScanBatch {
        val cursor = contentResolver.query(
            SMS_INBOX_URI,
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
        val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
        val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
        val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
        val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)

        var totalRead = 0
        var unparsed = 0
        var intraBatchDuplicates = 0
        val seenCodes = LinkedHashSet<String>()
        val entities = mutableListOf<MpesaSmsEntity>()

        while (cursor.moveToNext()) {
            val sender = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty().trim() else ""
            if (!isMpesaSender(sender)) continue

            totalRead += 1
            val smsId = if (idIdx >= 0 && !cursor.isNull(idIdx)) cursor.getLong(idIdx) else null
            val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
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
                unparsed += 1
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
        return norm == MPESA_SENDER_PRIMARY || norm == MPESA_SENDER_HYPHENATED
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
