package com.example.data.repository

import android.content.ContentResolver
import android.content.Context
import com.example.data.local.MpesaSmsDao
import com.example.data.local.MpesaSmsEntity
import com.example.data.local.PesaLensLocalDatabase
import com.example.domain.importparser.MpesaSmsInboxScanner
import com.example.domain.importparser.MpesaSmsParseResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

data class SmsInboxScanSummary(
    val totalMessagesRead: Int,
    val parsedCount: Int,
    val newlySavedCount: Int,
    val duplicatesSkippedCount: Int,
    val unparsedCount: Int,
    val scannedAtMillis: Long = System.currentTimeMillis()
)

class LocalMpesaSmsRepository(
    private val smsDao: MpesaSmsDao
) {
    constructor(context: Context) : this(PesaLensLocalDatabase.getInstance(context).mpesaSmsDao())

    val allSmsRecords: Flow<List<MpesaSmsEntity>> = smsDao.observeAll()
    val unimportedCount: Flow<Int> = smsDao.observeUnimportedCount()

    suspend fun scanAndStoreInbox(
        contentResolver: ContentResolver,
        timezoneId: String = "Africa/Nairobi"
    ): Result<SmsInboxScanSummary> = withContext(Dispatchers.IO) {
        try {
            val scanBatch = MpesaSmsInboxScanner.scanInbox(
                contentResolver = contentResolver,
                timezoneId = timezoneId
            )
            val insertResults = if (scanBatch.parsedEntities.isEmpty()) {
                emptyList()
            } else {
                smsDao.insertIgnoreDuplicates(scanBatch.parsedEntities)
            }
            val newlySaved = insertResults.count { it != -1L }
            val dbDuplicates = insertResults.count { it == -1L }
            Result.success(
                SmsInboxScanSummary(
                    totalMessagesRead = scanBatch.totalMpesaSmsRead,
                    parsedCount = scanBatch.parsedEntities.size,
                    newlySavedCount = newlySaved,
                    duplicatesSkippedCount = dbDuplicates + scanBatch.intraBatchDuplicatesSkipped,
                    unparsedCount = scanBatch.unparsedCount
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            Result.failure(IllegalStateException("SMS permission is required before scanning your M-PESA inbox.", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveManualParsedSms(
        parsed: MpesaSmsParseResult,
        importedToLedger: Boolean,
        linkedAccountId: String?
    ): Boolean = withContext(Dispatchers.IO) {
        val entity = MpesaSmsInboxScanner.toEntity(
            parsed = parsed,
            smsInboxId = null,
            importedToLedger = importedToLedger,
            linkedAccountId = linkedAccountId
        )
        val rowId = smsDao.insertIgnoreDuplicate(entity)
        if (rowId == -1L && importedToLedger && !linkedAccountId.isNullOrBlank()) {
            smsDao.markAsImported(listOf(parsed.receiptCode), linkedAccountId)
        }
        rowId != -1L
    }

    suspend fun markAsImported(codes: List<String>, accountId: String) = withContext(Dispatchers.IO) {
        if (codes.isEmpty() || accountId.isBlank()) return@withContext
        codes.chunked(200).forEach { chunk ->
            smsDao.markAsImported(chunk, accountId)
        }
    }

    suspend fun deleteByCode(code: String) = withContext(Dispatchers.IO) {
        smsDao.deleteByCode(code)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        smsDao.clearAll()
    }
}
