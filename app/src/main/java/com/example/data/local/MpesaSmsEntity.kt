package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.importparser.MpesaSmsTemplateType

@Entity(
    tableName = "mpesa_sms_records",
    indices = [
        Index(value = ["transaction_code"], unique = true),
        Index(value = ["timestamp_millis"])
    ]
)
data class MpesaSmsEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "transaction_code")
    val transactionCode: String,
    @ColumnInfo(name = "transaction_type")
    val transactionType: String,
    @ColumnInfo(name = "ledger_type")
    val ledgerType: String,
    @ColumnInfo(name = "amount_kes")
    val amountKes: Double,
    @ColumnInfo(name = "transaction_cost_kes")
    val transactionCostKes: Double,
    @ColumnInfo(name = "counterparty_name")
    val counterpartyName: String,
    @ColumnInfo(name = "counterparty_identifier")
    val counterpartyIdentifier: String?,
    @ColumnInfo(name = "suggested_category")
    val suggestedCategory: String,
    @ColumnInfo(name = "timestamp_millis")
    val timestampMillis: Long,
    @ColumnInfo(name = "timestamp_inferred")
    val timestampInferred: Boolean = false,
    @ColumnInfo(name = "balance_after_kes")
    val balanceAfterKes: Double?,
    @ColumnInfo(name = "raw_message")
    val rawMessage: String,
    @ColumnInfo(name = "sms_inbox_id")
    val smsInboxId: Long? = null,
    @ColumnInfo(name = "imported_to_ledger")
    val importedToLedger: Boolean = false,
    @ColumnInfo(name = "linked_account_id")
    val linkedAccountId: String? = null,
    @ColumnInfo(name = "scanned_at_millis")
    val scannedAtMillis: Long = System.currentTimeMillis()
) {
    val resolvedTemplateType: MpesaSmsTemplateType
        get() = MpesaSmsTemplateType.entries.firstOrNull { it.name == transactionType }
            ?: MpesaSmsTemplateType.OTHER
}
