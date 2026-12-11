package com.example.data.repository

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.MpesaSmsEntity
import com.example.data.local.PesaLensLocalDatabase
import com.example.data.model.AccountType
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.ImportBatch
import com.example.data.model.ImportFormat
import com.example.data.model.TransactionType
import com.example.data.model.safeEnum
import com.example.domain.engine.LocaleFormatter
import com.example.domain.importparser.MpesaSmsInboxScanner
import com.example.domain.importparser.MpesaSmsParseResult
import com.example.domain.importparser.MpesaSmsParser
import com.example.domain.importparser.MpesaSmsSyncPreferences

data class SmsAutoSyncResult(
    val scanSummary: SmsInboxScanSummary,
    val importedLedgerCount: Int,
    val duplicateLedgerSkippedCount: Int,
    val targetAccountId: String?,
    val batchMeta: ImportBatch?
)

data class VaultPromotionPlan(
    val transactionsToCommit: List<FinancialTransaction>,
    val codesToMarkImported: List<String>,
    val duplicateCount: Int
)

object MpesaSmsAutoImporter {

    private const val CHANNEL_ID = "pesalens_mpesa_auto_sync"

    fun selectRealMpesaAccount(accounts: List<FinancialAccount>): FinancialAccount? {
        return accounts.firstOrNull { !it.sampleRecord && it.resolvedType == AccountType.MPESA }
    }

    fun buildPromotionPlan(
        records: List<MpesaSmsEntity>,
        existingTransactions: List<FinancialTransaction>,
        targetAccountId: String,
        combineFeeWithMain: Boolean,
        currencyCode: String,
        localeTag: String,
        timezoneId: String
    ): VaultPromotionPlan {
        if (records.isEmpty() || targetAccountId.isBlank()) {
            return VaultPromotionPlan(emptyList(), emptyList(), 0)
        }
        val toImportTx = mutableListOf<FinancialTransaction>()
        val importedCodes = mutableListOf<String>()
        var skippedDup = 0

        records.forEach { entity ->
            val dup = MpesaSmsParser.findDuplicateTransaction(
                receiptCode = entity.transactionCode,
                existingTransactions = existingTransactions + toImportTx
            )
            if (dup != null) {
                skippedDup += 1
                importedCodes += entity.transactionCode
            } else {
                val parsed = MpesaSmsParser.parse(
                    rawSms = entity.rawMessage,
                    timezoneId = timezoneId,
                    nowMillis = entity.timestampMillis
                ).getOrElse {
                    MpesaSmsParseResult(
                        receiptCode = entity.transactionCode,
                        amount = entity.amountKes,
                        transactionCost = entity.transactionCostKes,
                        txType = safeEnum(entity.ledgerType, TransactionType.EXPENSE),
                        counterparty = if (!entity.counterpartyIdentifier.isNullOrBlank()) {
                            "${entity.counterpartyName} (${entity.counterpartyIdentifier})"
                        } else {
                            entity.counterpartyName
                        },
                        suggestedCategory = entity.suggestedCategory,
                        timestampMillis = entity.timestampMillis,
                        timestampInferred = entity.timestampInferred,
                        mpesaBalanceAfter = entity.balanceAfterKes,
                        detectedIntentLabel = entity.resolvedTemplateType.label,
                        rawSms = entity.rawMessage,
                        templateType = entity.resolvedTemplateType,
                        counterpartyName = entity.counterpartyName,
                        counterpartyIdentifier = entity.counterpartyIdentifier
                    )
                }
                val built = MpesaSmsParser.buildTransactions(
                    parsed = parsed,
                    description = parsed.counterparty,
                    category = parsed.suggestedCategory,
                    txType = parsed.txType,
                    accountId = targetAccountId,
                    currencyCode = currencyCode,
                    localeTag = localeTag,
                    combineFeeWithMain = combineFeeWithMain
                )
                toImportTx += built
                importedCodes += entity.transactionCode
            }
        }
        return VaultPromotionPlan(
            transactionsToCommit = toImportTx,
            codesToMarkImported = importedCodes,
            duplicateCount = skippedDup
        )
    }

    fun mergeMultipartBodies(senderBodyPairs: List<Pair<String, String>>): List<Pair<String, String>> {
        if (senderBodyPairs.isEmpty()) return emptyList()
        val grouped = LinkedHashMap<String, StringBuilder>()
        senderBodyPairs.forEach { (sender, body) ->
            val key = sender.trim().ifBlank { "UNKNOWN" }
            val existing = grouped.getOrPut(key) { StringBuilder() }
            if (existing.isNotEmpty() && !existing.endsWith(" ") && !body.startsWith(" ")) {
                existing.append(' ')
            }
            existing.append(body)
        }
        return grouped.map { (sender, sb) -> sender to sb.toString().trim() }
    }

    suspend fun ensureRealMpesaAccount(
        db: PesaLensLocalDatabase,
        repository: PesaLensRepository,
        defaultCurrency: String = "KES",
        defaultLocaleTag: String = LocaleFormatter.defaultLocaleTagForCurrency(defaultCurrency)
    ): Result<String> {
        val accounts = db.workspaceDao().getAccountsOnce().map { it.toModel() }
        val existingMpesa = selectRealMpesaAccount(accounts)
        if (existingMpesa != null) return Result.success(existingMpesa.id)

        val fallbackReal = accounts.firstOrNull { !it.sampleRecord && it.resolvedType == AccountType.CASH }
        val newAccount = FinancialAccount(
            name = "M-PESA",
            accountType = AccountType.MPESA.name,
            institution = "Safaricom M-PESA",
            balance = 0.0,
            currency = fallbackReal?.resolvedCurrency ?: defaultCurrency,
            localeTag = fallbackReal?.resolvedLocaleTag ?: defaultLocaleTag,
            includeInAvailableCash = true,
            sampleRecord = false
        )
        return repository.addAccount(newAccount)
    }

    suspend fun promoteUnimportedToLedger(
        db: PesaLensLocalDatabase,
        repository: PesaLensRepository,
        smsRepository: LocalMpesaSmsRepository,
        combineFeeWithMain: Boolean,
        timezoneId: String,
        currencyCode: String,
        localeTag: String,
        targetAccountIdOverride: String? = null
    ): Result<Triple<Int, Int, ImportBatch?>> {
        val unimported = db.mpesaSmsDao().getUnimported()
        if (unimported.isEmpty()) {
            return Result.success(Triple(0, 0, null))
        }

        val targetAccountId = if (!targetAccountIdOverride.isNullOrBlank()) {
            targetAccountIdOverride
        } else {
            val ensured = ensureRealMpesaAccount(db, repository, currencyCode, localeTag)
            if (ensured.isFailure) {
                return Result.failure(ensured.exceptionOrNull() ?: IllegalStateException("Unable to create M-PESA account"))
            }
            ensured.getOrThrow()
        }

        val existingTransactions = db.workspaceDao().getTransactionsOnce().map { it.toModel() }
        val plan = buildPromotionPlan(
            records = unimported,
            existingTransactions = existingTransactions,
            targetAccountId = targetAccountId,
            combineFeeWithMain = combineFeeWithMain,
            currencyCode = currencyCode,
            localeTag = localeTag,
            timezoneId = timezoneId
        )

        if (plan.transactionsToCommit.isEmpty()) {
            smsRepository.markAsImported(plan.codesToMarkImported, targetAccountId)
            return Result.success(Triple(0, plan.duplicateCount, null))
        }

        val batchMeta = ImportBatch(
            fileName = if (unimported.size == 1) {
                "SMS_${unimported.first().transactionCode}"
            } else {
                "SMS_Auto_${unimported.size}"
            },
            sourceFormat = ImportFormat.MPESA_SMS.name,
            totalRows = unimported.size,
            approvedCount = plan.transactionsToCommit.size,
            skippedCount = plan.duplicateCount,
            duplicateCount = plan.duplicateCount
        )

        val commitRes = repository.commitImportBatch(batchMeta, plan.transactionsToCommit, targetAccountId)
        return if (commitRes.isSuccess) {
            smsRepository.markAsImported(plan.codesToMarkImported, targetAccountId)
            Result.success(Triple(plan.transactionsToCommit.size, plan.duplicateCount, batchMeta))
        } else {
            Result.failure(commitRes.exceptionOrNull() ?: IllegalStateException("Failed to import SMS receipts"))
        }
    }

    suspend fun scanInboxAndAutoImport(
        context: Context,
        db: PesaLensLocalDatabase,
        repository: PesaLensRepository,
        smsRepository: LocalMpesaSmsRepository,
        timezoneId: String,
        currencyCode: String,
        localeTag: String,
        autoImportEnabled: Boolean,
        combineFeeWithMain: Boolean
    ): Result<SmsAutoSyncResult> {
        val scanRes = smsRepository.scanAndStoreInbox(context.contentResolver, timezoneId)
        if (scanRes.isFailure) {
            return Result.failure(scanRes.exceptionOrNull() ?: IllegalStateException("Unable to scan SMS inbox"))
        }
        val scanSummary = scanRes.getOrThrow()
        MpesaSmsSyncPreferences.recordAutoSyncMillis(context)

        if (!autoImportEnabled) {
            return Result.success(
                SmsAutoSyncResult(
                    scanSummary = scanSummary,
                    importedLedgerCount = 0,
                    duplicateLedgerSkippedCount = 0,
                    targetAccountId = null,
                    batchMeta = null
                )
            )
        }

        val promoteRes = promoteUnimportedToLedger(
            db = db,
            repository = repository,
            smsRepository = smsRepository,
            combineFeeWithMain = combineFeeWithMain,
            timezoneId = timezoneId,
            currencyCode = currencyCode,
            localeTag = localeTag
        )
        if (promoteRes.isFailure) {
            return Result.failure(promoteRes.exceptionOrNull() ?: IllegalStateException("Failed to auto-import M-PESA SMS"))
        }
        val (importedCount, dupSkipped, batchMeta) = promoteRes.getOrThrow()
        val accountId = db.workspaceDao().getAccountsOnce()
            .map { it.toModel() }
            .let(::selectRealMpesaAccount)
            ?.id

        return Result.success(
            SmsAutoSyncResult(
                scanSummary = scanSummary,
                importedLedgerCount = importedCount,
                duplicateLedgerSkippedCount = dupSkipped,
                targetAccountId = accountId,
                batchMeta = batchMeta
            )
        )
    }

    suspend fun handleIncomingBroadcastMessages(
        context: Context,
        rawMessages: List<Pair<String, String>>,
        timestampMillis: Long = System.currentTimeMillis()
    ): Int {
        val appContext = context.applicationContext
        val db = PesaLensLocalDatabase.getInstance(appContext)
        val repository = PesaLensRepository(db)
        val smsRepository = LocalMpesaSmsRepository(db.mpesaSmsDao())

        val profile = db.workspaceDao().getProfile(PesaLensRepository.LOCAL_USER_ID)?.toModel()
        val currencyCode = profile?.currencyCode ?: "KES"
        val countryCode = profile?.countryCode ?: "KE"
        val timezoneId = profile?.timezoneId ?: "Africa/Nairobi"
        val localeTag = LocaleFormatter.resolveLocaleTag(countryCode, currencyCode)

        val merged = mergeMultipartBodies(rawMessages)
        val parsedResults = mutableListOf<MpesaSmsParseResult>()
        merged.forEach { (sender, body) ->
            val senderMatch = MpesaSmsInboxScanner.isMpesaSender(sender)
            val bodyMatch = MpesaSmsParser.looksLikeMpesaSms(body)
            if (senderMatch || bodyMatch) {
                MpesaSmsParser.parse(body, timezoneId, timestampMillis).getOrNull()?.let { parsed ->
                    parsedResults += parsed
                }
            }
        }
        if (parsedResults.isEmpty()) return 0

        parsedResults.forEach { parsed ->
            smsRepository.saveManualParsedSms(
                parsed = parsed,
                importedToLedger = false,
                linkedAccountId = null
            )
        }

        val autoImport = MpesaSmsSyncPreferences.isAutoImportEnabled(appContext)
        if (!autoImport) return parsedResults.size

        val combineFee = MpesaSmsSyncPreferences.isCombineFeeEnabled(appContext)
        val promoted = promoteUnimportedToLedger(
            db = db,
            repository = repository,
            smsRepository = smsRepository,
            combineFeeWithMain = combineFee,
            timezoneId = timezoneId,
            currencyCode = currencyCode,
            localeTag = localeTag
        ).getOrNull()

        val importedCount = promoted?.first ?: 0
        if (importedCount > 0) {
            postAutoImportNotification(
                context = appContext,
                latestParsed = parsedResults.first(),
                importedCount = importedCount,
                currencyCode = currencyCode,
                localeTag = localeTag
            )
        }
        return importedCount
    }

    private fun postAutoImportNotification(
        context: Context,
        latestParsed: MpesaSmsParseResult,
        importedCount: Int,
        currencyCode: String,
        localeTag: String
    ) {
        if (!MpesaSmsSyncPreferences.hasNotificationPermission(context)) return
        ensureNotificationChannel(context)

        val formattedAmount = LocaleFormatter.formatMoney(latestParsed.amount, currencyCode, localeTag = localeTag)
        val title = if (importedCount == 1) {
            "M-PESA Auto-Imported • ${latestParsed.receiptCode}"
        } else {
            "$importedCount M-PESA Entries Auto-Imported"
        }
        val body = "${latestParsed.counterparty} • $formattedAmount"

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val tapPendingIntent = PendingIntent.getActivity(
            context,
            9201,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setContentIntent(tapPendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(
                (latestParsed.receiptCode.hashCode() and 0x7FFFFFFF).coerceAtLeast(3000),
                notification
            )
        }
    }

    private fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "M-PESA Live Auto-Import",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Confirms when incoming M-PESA SMS receipts are saved automatically to your local PesaLens ledger."
        }
        manager.createNotificationChannel(channel)
    }
}
