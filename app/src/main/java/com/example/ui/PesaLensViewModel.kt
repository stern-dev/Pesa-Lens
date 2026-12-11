package com.example.ui

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.MpesaSmsEntity
import com.example.data.model.BudgetPlan
import com.example.data.model.DebtAccount
import com.example.data.model.DefaultCategories
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.ForecastSnapshot
import com.example.data.model.GoalMilestone
import com.example.data.model.ImportBatch
import com.example.data.model.ImportFormat
import com.example.data.model.IncomeSource
import com.example.data.model.SavedSimulation
import com.example.data.model.SavingsGoal
import com.example.data.model.ScenarioMode
import com.example.data.model.SimulationTemplate
import com.example.data.model.TransactionType
import com.example.data.model.UpcomingObligation
import com.example.data.model.UserProfile
import com.example.data.repository.EastAfricanFxRepository
import com.example.data.repository.LocalMpesaSmsRepository
import com.example.data.repository.MpesaSmsAutoImporter
import com.example.data.repository.PesaLensRepository
import com.example.data.repository.SmsInboxScanSummary
import com.example.domain.ai.AiExplanationState
import com.example.domain.ai.AnonymizedFinancialContextBuilder
import com.example.domain.ai.ChatMessage
import com.example.domain.ai.ChatPersona
import com.example.domain.ai.ChatStreamEvent
import com.example.domain.ai.ChatbotUiState
import com.example.domain.ai.GeminiExplanationService
import com.example.domain.engine.CommandCenterSummary
import com.example.domain.engine.CompoundProjectionEngine
import com.example.domain.engine.CompoundProjectionResult
import com.example.domain.engine.DashboardPeriod
import com.example.domain.engine.DebtAndForecastEngine
import com.example.domain.engine.DebtStrategyComparison
import com.example.domain.engine.DecisionSimulationInput
import com.example.domain.engine.DecisionSimulationResult
import com.example.domain.engine.EastAfricanCurrency
import com.example.domain.engine.FinancialAnalyticsEngine
import com.example.domain.engine.FxRatesSnapshot
import com.example.domain.engine.FinancialHealthAssessment
import com.example.domain.engine.FinancialInsight
import com.example.domain.engine.ForecastAnalysis
import com.example.domain.engine.IntelligenceHealthAndDecisionEngine
import com.example.domain.engine.LocaleConfig
import com.example.domain.engine.LocaleFormatter
import com.example.domain.importparser.ImportPreviewResult
import com.example.domain.importparser.MpesaSmsParseResult
import com.example.domain.importparser.MpesaSmsParser
import com.example.domain.importparser.StatementImportEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface PesaLensUiState {
    data object Loading : PesaLensUiState
    data class Ready(
        val profile: UserProfile?,
        val locale: LocaleConfig,
        val accounts: List<FinancialAccount>,
        val transactions: List<FinancialTransaction>,
        val importBatches: List<ImportBatch>,
        val incomeSources: List<IncomeSource>,
        val budgets: List<BudgetPlan>,
        val savingsGoals: List<SavingsGoal>,
        val obligations: List<UpcomingObligation>,
        val debts: List<DebtAccount>,
        val savedSimulations: List<SavedSimulation>,
        val forecastSnapshots: List<ForecastSnapshot>,
        val allCategories: List<String>,
        val selectedPeriod: DashboardPeriod,
        val customStartMillis: Long?,
        val customEndMillis: Long?,
        val summary: CommandCenterSummary,
        val forecastHorizonDays: Int,
        val forecastIncomeAdjPct: Double,
        val forecastExpenseAdjPct: Double,
        val forecast: ForecastAnalysis,
        val debtComparison: DebtStrategyComparison,
        val insights: List<FinancialInsight>,
        val health: FinancialHealthAssessment
    ) : PesaLensUiState

    data class Error(val message: String) : PesaLensUiState
}

data class FilterAndForecastParams(
    val period: DashboardPeriod = DashboardPeriod.THIS_MONTH,
    val customStartMillis: Long? = null,
    val customEndMillis: Long? = null,
    val horizonDays: Int = 90,
    val incomeAdjPct: Double = 0.0,
    val expenseAdjPct: Double = 0.0
)

private data class CoreRecordsBundle(
    val profile: UserProfile?,
    val accounts: List<FinancialAccount>,
    val transactions: List<FinancialTransaction>,
    val importBatches: List<ImportBatch>,
    val incomeSources: List<IncomeSource>
)

private data class PlanningRecordsBundle(
    val budgets: List<BudgetPlan>,
    val savingsGoals: List<SavingsGoal>,
    val obligations: List<UpcomingObligation>,
    val debts: List<DebtAccount>,
    val simulations: List<SavedSimulation>,
    val forecastSnapshots: List<ForecastSnapshot>
)

class PesaLensViewModel(
    private val repository: PesaLensRepository,
    private val smsRepository: LocalMpesaSmsRepository,
    private val aiService: GeminiExplanationService,
    private val currentUserId: String = PesaLensRepository.LOCAL_USER_ID,
    displayName: String = "Offline Vault",
    private val fxRepository: EastAfricanFxRepository? = null
) : ViewModel() {

    private val _params = MutableStateFlow(FilterAndForecastParams())
    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var lastDisplayName: String = displayName

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _decisionInput = MutableStateFlow(DecisionSimulationInput())
    val decisionInput: StateFlow<DecisionSimulationInput> = _decisionInput.asStateFlow()

    private val _comparisonSlotA = MutableStateFlow<DecisionSimulationResult?>(null)
    val comparisonSlotA: StateFlow<DecisionSimulationResult?> = _comparisonSlotA.asStateFlow()

    private val _comparisonSlotB = MutableStateFlow<DecisionSimulationResult?>(null)
    val comparisonSlotB: StateFlow<DecisionSimulationResult?> = _comparisonSlotB.asStateFlow()

    private val _decisionAiState = MutableStateFlow<AiExplanationState>(AiExplanationState.Idle)
    val decisionAiState: StateFlow<AiExplanationState> = _decisionAiState.asStateFlow()

    private val _insightsAiState = MutableStateFlow<AiExplanationState>(AiExplanationState.Idle)
    val insightsAiState: StateFlow<AiExplanationState> = _insightsAiState.asStateFlow()

    private val _importPreview = MutableStateFlow<ImportPreviewResult?>(null)
    val importPreview: StateFlow<ImportPreviewResult?> = _importPreview.asStateFlow()

    private val _lastImportSummary = MutableStateFlow<ImportBatch?>(null)
    val lastImportSummary: StateFlow<ImportBatch?> = _lastImportSummary.asStateFlow()

    private val _lastSmsScanSummary = MutableStateFlow<SmsInboxScanSummary?>(null)
    val lastSmsScanSummary: StateFlow<SmsInboxScanSummary?> = _lastSmsScanSummary.asStateFlow()

    private val _chatUiState = MutableStateFlow(ChatbotUiState())
    val chatUiState: StateFlow<ChatbotUiState> = _chatUiState.asStateFlow()

    private val _fxRates = MutableStateFlow(fxRepository?.loadSnapshot() ?: FxRatesSnapshot())
    val fxRates: StateFlow<FxRatesSnapshot> = _fxRates.asStateFlow()

    val smsVaultRecords: StateFlow<List<MpesaSmsEntity>> = smsRepository.allSmsRecords
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private var decisionAiJob: Job? = null
    private var insightsAiJob: Job? = null
    private var chatJob: Job? = null
    private var smsSyncJob: Job? = null
    private var fxRefreshJob: Job? = null
    private var lastSubmittedPrompt: String? = null

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(displayName)
                .onFailure { err ->
                    Log.w(TAG, "Local profile initialization warning: ${err.message}")
                }
        }
        if (fxRepository != null && fxRepository.isCacheStale(_fxRates.value)) {
            refreshFxRates(userInitiated = false)
        }
    }

    private fun <T> Flow<T>.wrapStreamErrors(): Flow<Result<T>> =
        combine(this, MutableStateFlow(Unit)) { value, _ -> Result.success(value) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Local Room stream failure in PesaLensViewModel", error)
                emit(Result.failure(error))
            }

    private val coreFlow = combine(
        repository.observeUserProfile(currentUserId).wrapStreamErrors(),
        repository.observeAccounts(currentUserId).wrapStreamErrors(),
        repository.observeTransactions(currentUserId).wrapStreamErrors(),
        repository.observeImportBatches(currentUserId).wrapStreamErrors(),
        repository.observeIncomeSources(currentUserId).wrapStreamErrors()
    ) { prof, acc, tx, batches, inc ->
        val firstErr = listOf(prof, acc, tx, batches, inc).firstOrNull { it.isFailure }?.exceptionOrNull()
        if (firstErr != null) Result.failure(firstErr)
        else Result.success(
            CoreRecordsBundle(
                profile = prof.getOrThrow(),
                accounts = acc.getOrThrow(),
                transactions = tx.getOrThrow(),
                importBatches = batches.getOrThrow(),
                incomeSources = inc.getOrThrow()
            )
        )
    }

    private val planningFlow = combine(
        repository.observeBudgets(currentUserId).wrapStreamErrors(),
        repository.observeSavingsGoals(currentUserId).wrapStreamErrors(),
        repository.observeObligations(currentUserId).wrapStreamErrors(),
        repository.observeDebts(currentUserId).wrapStreamErrors(),
        repository.observeSimulations(currentUserId).wrapStreamErrors(),
        repository.observeForecastSnapshots(currentUserId).wrapStreamErrors()
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val budgets = arr[0] as Result<List<BudgetPlan>>
        @Suppress("UNCHECKED_CAST")
        val goals = arr[1] as Result<List<SavingsGoal>>
        @Suppress("UNCHECKED_CAST")
        val oblig = arr[2] as Result<List<UpcomingObligation>>
        @Suppress("UNCHECKED_CAST")
        val debts = arr[3] as Result<List<DebtAccount>>
        @Suppress("UNCHECKED_CAST")
        val sims = arr[4] as Result<List<SavedSimulation>>
        @Suppress("UNCHECKED_CAST")
        val snaps = arr[5] as Result<List<ForecastSnapshot>>

        val firstErr = listOf(budgets, goals, oblig, debts, sims, snaps)
            .firstOrNull { it.isFailure }?.exceptionOrNull()
        if (firstErr != null) Result.failure(firstErr)
        else Result.success(
            PlanningRecordsBundle(
                budgets = budgets.getOrThrow(),
                savingsGoals = goals.getOrThrow(),
                obligations = oblig.getOrThrow(),
                debts = debts.getOrThrow(),
                simulations = sims.getOrThrow(),
                forecastSnapshots = snaps.getOrThrow()
            )
        )
    }

    val uiState: StateFlow<PesaLensUiState> = combine(
        coreFlow,
        planningFlow,
        _params
    ) { coreRes, planRes, params ->
        val err = coreRes.exceptionOrNull() ?: planRes.exceptionOrNull()
        if (err != null) {
            return@combine PesaLensUiState.Error(err.localizedMessage ?: "Failed to load offline workspace.")
        }
        val core = coreRes.getOrThrow()
        val plan = planRes.getOrThrow()

        val locale = LocaleConfig(
            currencyCode = core.profile?.currencyCode ?: "KES",
            countryCode = core.profile?.countryCode ?: "KE",
            timezoneId = core.profile?.timezoneId ?: "Africa/Nairobi",
            dateFormatPattern = core.profile?.dateFormatPattern ?: "dd/MM/yyyy"
        )

        val summary = FinancialAnalyticsEngine.computeSummary(
            accounts = core.accounts,
            transactions = core.transactions,
            incomeSources = core.incomeSources,
            budgets = plan.budgets,
            savingsGoals = plan.savingsGoals,
            obligations = plan.obligations,
            debts = plan.debts,
            period = params.period,
            timezoneId = locale.timezoneId,
            customStartMillis = params.customStartMillis,
            customEndMillis = params.customEndMillis,
            currencyCode = locale.currencyCode
        )

        val forecast = DebtAndForecastEngine.generateForecast(
            summary = summary,
            obligations = plan.obligations,
            debts = plan.debts,
            horizonDays = params.horizonDays,
            incomeAdjustmentPct = params.incomeAdjPct,
            expenseAdjustmentPct = params.expenseAdjPct,
            snapshots = plan.forecastSnapshots,
            transactionCount = core.transactions.size
        )

        val debtComparison = DebtAndForecastEngine.compareSnowballVsAvalanche(plan.debts)
        val insights = IntelligenceHealthAndDecisionEngine.generateInsights(
            summary = summary,
            transactions = core.transactions,
            debts = plan.debts,
            forecast = forecast,
            currencyCode = locale.currencyCode
        )
        val paidCount = plan.obligations.count { it.paid }
        val health = IntelligenceHealthAndDecisionEngine.assessFinancialHealth(
            summary = summary,
            profile = core.profile,
            debts = plan.debts,
            obligationsCount = plan.obligations.size,
            paidObligationsCount = paidCount,
            transactionCount = core.transactions.size
        )

        val customCats = core.profile?.customCategories.orEmpty()
        val allCategories = (DefaultCategories.expenseCategories + customCats).distinct()

        PesaLensUiState.Ready(
            profile = core.profile,
            locale = locale,
            accounts = core.accounts,
            transactions = core.transactions,
            importBatches = core.importBatches,
            incomeSources = core.incomeSources,
            budgets = plan.budgets,
            savingsGoals = plan.savingsGoals,
            obligations = plan.obligations,
            debts = plan.debts,
            savedSimulations = plan.simulations,
            forecastSnapshots = plan.forecastSnapshots,
            allCategories = allCategories,
            selectedPeriod = params.period,
            customStartMillis = params.customStartMillis,
            customEndMillis = params.customEndMillis,
            summary = summary,
            forecastHorizonDays = params.horizonDays,
            forecastIncomeAdjPct = params.incomeAdjPct,
            forecastExpenseAdjPct = params.expenseAdjPct,
            forecast = forecast,
            debtComparison = debtComparison,
            insights = insights,
            health = health
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = PesaLensUiState.Loading
    )

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun retryWorkspaceInit() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.ensureUserProfile(lastDisplayName)
            _isBusy.value = false
            res.onSuccess { _snackbarMessage.value = "Local SQLite workspace refreshed" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Retry failed" }
        }
    }

    fun refreshFxRates(userInitiated: Boolean = true) {
        val repo = fxRepository ?: return
        if (fxRefreshJob?.isActive == true) return
        fxRefreshJob = viewModelScope.launch {
            _fxRates.update { it.copy(isRefreshing = true) }
            val res = repo.refreshLiveRates()
            res.onSuccess { fresh ->
                _fxRates.value = fresh.copy(isRefreshing = false)
                if (userInitiated) {
                    _snackbarMessage.value = "Updated East African FX rates"
                }
            }.onFailure {
                _fxRates.update { it.copy(isRefreshing = false) }
                if (userInitiated) {
                    _snackbarMessage.value = "Offline — using cached East African FX rates"
                }
            }
        }
    }

    fun setCustomFxRate(from: EastAfricanCurrency, to: EastAfricanCurrency, rate: Double) {
        val repo = fxRepository ?: return
        if (from == to || !rate.isFinite() || rate <= 0.0) {
            _snackbarMessage.value = "Enter a valid positive exchange rate"
            return
        }
        _fxRates.value = repo.setCustomPairRate(from, to, rate)
        _snackbarMessage.value = "Custom rate saved for ${from.code} → ${to.code}"
    }

    fun resetCustomFxRate(from: EastAfricanCurrency, to: EastAfricanCurrency) {
        val repo = fxRepository ?: return
        _fxRates.value = repo.clearCustomPairRate(from, to)
        _snackbarMessage.value = "Restored market rate for ${from.code} → ${to.code}"
    }

    // Offline SMS Inbox Scanning, Auto-Promotion & Room Vault Operations
    fun syncMpesaInbox(
        context: Context,
        timezoneId: String,
        currencyCode: String,
        localeTag: String,
        autoImport: Boolean,
        combineFeeWithMain: Boolean,
        userInitiated: Boolean = true
    ) {
        if (smsSyncJob?.isActive == true) return
        smsSyncJob = viewModelScope.launch {
            if (userInitiated) _isBusy.value = true
            val res = MpesaSmsAutoImporter.scanInboxAndAutoImport(
                context = context.applicationContext,
                db = repository.localDatabase(),
                repository = repository,
                smsRepository = smsRepository,
                timezoneId = timezoneId,
                currencyCode = currencyCode,
                localeTag = localeTag,
                autoImportEnabled = autoImport,
                combineFeeWithMain = combineFeeWithMain
            )
            if (userInitiated) _isBusy.value = false
            res.onSuccess { sync ->
                _lastSmsScanSummary.value = sync.scanSummary
                if (sync.batchMeta != null) {
                    _lastImportSummary.value = sync.batchMeta
                }
                val summary = sync.scanSummary
                when {
                    sync.importedLedgerCount > 0 -> {
                        _snackbarMessage.value =
                            "Synced ${sync.importedLedgerCount} new M-PESA transaction(s) to ledger"
                    }
                    summary.newlySavedCount > 0 -> {
                        _snackbarMessage.value =
                            "Found ${summary.newlySavedCount} new M-PESA SMS receipt(s) in vault"
                    }
                    userInitiated -> {
                        _snackbarMessage.value = if (summary.totalMessagesRead == 0) {
                            "No M-PESA SMS messages found in your device inbox."
                        } else {
                            "All ${summary.parsedCount} M-PESA receipt(s) are already synced (${sync.duplicateLedgerSkippedCount + summary.duplicatesSkippedCount} duplicates skipped)"
                        }
                    }
                }
            }.onFailure { err ->
                if (userInitiated) {
                    _snackbarMessage.value = err.localizedMessage ?: "Unable to scan SMS inbox."
                }
            }
        }
    }

    fun importVaultRecordsToLedger(
        records: List<MpesaSmsEntity>,
        targetAccountId: String,
        combineFeeWithMain: Boolean,
        existingTransactions: List<FinancialTransaction>,
        currencyCode: String,
        localeTag: String,
        timezoneId: String
    ) {
        if (targetAccountId.isBlank()) {
            _snackbarMessage.value = "Create or select a target M-PESA account first."
            return
        }
        if (records.isEmpty()) return

        viewModelScope.launch {
            _isBusy.value = true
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
                            txType = com.example.data.model.safeEnum(entity.ledgerType, TransactionType.EXPENSE),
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

            if (toImportTx.isEmpty()) {
                smsRepository.markAsImported(importedCodes, targetAccountId)
                _isBusy.value = false
                _snackbarMessage.value = "All selected receipts are already in your ledger ($skippedDup skipped)."
                return@launch
            }

            val batchMeta = ImportBatch(
                fileName = if (records.size == 1) "SMS_${records.first().transactionCode}" else "SMS_Vault_${records.size}",
                sourceFormat = ImportFormat.MPESA_SMS.name,
                totalRows = records.size,
                approvedCount = toImportTx.size,
                skippedCount = skippedDup,
                duplicateCount = skippedDup
            )
            val res = repository.commitImportBatch(batchMeta, toImportTx, targetAccountId)
            if (res.isSuccess) {
                smsRepository.markAsImported(importedCodes, targetAccountId)
                _lastImportSummary.value = batchMeta
                _snackbarMessage.value = "Imported ${toImportTx.size} ledger entry(s) & updated balance"
            } else {
                _snackbarMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to import Vault entries."
            }
            _isBusy.value = false
        }
    }

    fun deleteVaultRecord(code: String) {
        viewModelScope.launch {
            smsRepository.deleteByCode(code)
            _snackbarMessage.value = "Removed $code from local SMS vault"
        }
    }

    fun clearVaultRecords() {
        viewModelScope.launch {
            smsRepository.clearAll()
            _lastSmsScanSummary.value = null
            _snackbarMessage.value = "Cleared local M-PESA SMS vault"
        }
    }

    fun selectPeriod(period: DashboardPeriod, customStart: Long? = null, customEnd: Long? = null) {
        _params.update {
            it.copy(
                period = period,
                customStartMillis = customStart ?: it.customStartMillis,
                customEndMillis = customEnd ?: it.customEndMillis
            )
        }
    }

    fun updateForecastParams(horizonDays: Int? = null, incomeAdjPct: Double? = null, expenseAdjPct: Double? = null) {
        _params.update {
            it.copy(
                horizonDays = horizonDays ?: it.horizonDays,
                incomeAdjPct = incomeAdjPct ?: it.incomeAdjPct,
                expenseAdjPct = expenseAdjPct ?: it.expenseAdjPct
            )
        }
    }

    fun savePreferences(
        currencyCode: String,
        countryCode: String,
        timezoneId: String,
        dateFormatPattern: String,
        onboardingDone: Boolean
    ) {
        runMutation("Preferences saved locally") {
            repository.updateProfilePreferences(currencyCode, countryCode, timezoneId, dateFormatPattern, onboardingDone)
        }
    }

    fun updateHealthWeights(cashFlow: Int, savings: Int, debt: Int, spending: Int, obligations: Int, progress: Int, nextVer: Int) {
        runMutation("Financial Health weights updated (v$nextVer)") {
            repository.updateHealthWeights(cashFlow, savings, debt, spending, obligations, progress, nextVer)
        }
    }

    fun addCustomCategory(category: String, current: List<String>) {
        runMutation("Category '$category' added") {
            repository.addCustomCategory(category, current)
        }
    }

    fun clearSampleWorkspace() {
        runMutation("Sample records cleared") {
            repository.clearSampleWorkspace()
        }
    }

    fun addAccount(account: FinancialAccount) {
        runMutation("Account '${account.name}' added") {
            repository.addAccount(account).map { }
        }
    }

    fun updateAccount(account: FinancialAccount) {
        runMutation("Account '${account.name}' updated") {
            repository.updateAccount(account)
        }
    }

    fun reconcileAccount(accountId: String, newBalance: Double) {
        runMutation("Account balance reconciled") {
            repository.reconcileAccountBalance(accountId, newBalance)
        }
    }

    fun addTransaction(tx: FinancialTransaction, updateBalance: Boolean = true) {
        runMutation("Transaction recorded") {
            repository.addTransaction(tx, updateBalance).map { }
        }
    }

    fun updateTransaction(txId: String, description: String, category: String, notes: String?, recurring: Boolean, essential: Boolean) {
        runMutation("Transaction updated") {
            repository.updateTransactionDetails(txId, description, category, notes, recurring, essential)
        }
    }

    fun deleteTransactionWithReversal(tx: FinancialTransaction) {
        runMutation("Transaction deleted & balance reversed") {
            repository.deleteTransactionWithReversal(tx)
        }
    }

    fun deleteRecord(subcollection: String, docId: String, label: String = "Record") {
        runMutation("$label removed") {
            repository.deleteDocument(subcollection, docId)
        }
    }

    fun addIncomeSource(source: IncomeSource) {
        runMutation("Income source '${source.name}' added") {
            repository.addIncomeSource(source).map { }
        }
    }

    fun updateIncomeSource(source: IncomeSource) {
        runMutation("Income source '${source.name}' updated") {
            repository.updateIncomeSource(source)
        }
    }

    fun saveBudget(budget: BudgetPlan, existingId: String? = null) {
        val label = "Budget for ${budget.category} saved"
        runMutation(label) {
            if (!existingId.isNullOrBlank()) {
                repository.updateBudget(budget.copy(id = existingId))
            } else {
                repository.addBudget(budget).map { }
            }
        }
    }

    fun addSavingsGoal(goal: SavingsGoal) {
        runMutation("Goal '${goal.title}' saved") {
            repository.addSavingsGoal(goal).map { }
        }
    }

    fun updateSavingsGoal(goal: SavingsGoal) {
        runMutation("Goal '${goal.title}' updated") {
            repository.updateSavingsGoal(goal)
        }
    }

    fun contributeToGoal(
        goal: SavingsGoal,
        amount: Double,
        sourceAccountId: String,
        destinationAccountId: String?,
        currencyCode: String
    ) {
        runMutation("Goal topped up & account balance updated") {
            repository.contributeToGoal(goal, amount, sourceAccountId, destinationAccountId, currencyCode)
        }
    }

    fun toggleGoalReminder(goalId: String, enabled: Boolean) {
        runMutation(if (enabled) "Goal milestone reminder enabled" else "Goal milestone reminder paused") {
            repository.toggleGoalReminder(goalId, enabled)
        }
    }

    fun updateGoalMilestonesAndReminder(
        goalId: String,
        milestones: List<GoalMilestone>,
        reminderEnabled: Boolean,
        reminderDaysBefore: Int,
        reminderHour: Int
    ) {
        runMutation("Goal milestones & reminders updated") {
            repository.updateGoalMilestonesAndReminder(
                goalId = goalId,
                milestones = milestones,
                reminderEnabled = reminderEnabled,
                reminderDaysBefore = reminderDaysBefore,
                reminderHour = reminderHour
            )
        }
    }

    fun addObligation(obligation: UpcomingObligation) {
        runMutation("Obligation '${obligation.title}' scheduled") {
            repository.addObligation(obligation).map { }
        }
    }

    fun updateObligation(obligation: UpcomingObligation) {
        runMutation("Obligation '${obligation.title}' updated") {
            repository.updateObligation(obligation)
        }
    }

    fun toggleObligationPaid(obligationId: String, paid: Boolean) {
        runMutation(if (paid) "Marked as paid" else "Marked as unpaid") {
            repository.toggleObligationPaid(obligationId, paid)
        }
    }

    fun toggleObligationReminder(obligationId: String, enabled: Boolean) {
        runMutation(if (enabled) "Automated reminder enabled" else "Automated reminder paused") {
            repository.toggleObligationReminder(obligationId, enabled)
        }
    }

    fun markObligationCalendarAdded(obligationId: String) {
        viewModelScope.launch {
            repository.markObligationCalendarAdded(obligationId)
        }
    }

    fun settleObligation(
        obligation: UpcomingObligation,
        accountId: String,
        paidAmount: Double,
        currencyCode: String,
        datePattern: String,
        timezoneId: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.settleObligationWithAccount(
                obligation = obligation,
                accountId = accountId,
                paidAmount = paidAmount,
                currencyCode = currencyCode,
                timezoneId = timezoneId
            )
            _isBusy.value = false
            res.onSuccess { nextDue ->
                _snackbarMessage.value = if (nextDue != null) {
                    val nextDateStr = LocaleFormatter.formatDate(nextDue, datePattern, timezoneId)
                    "Paid '${obligation.title}' & rolled over to $nextDateStr"
                } else {
                    "Paid '${obligation.title}' & updated account balance"
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to settle obligation."
            }
        }
    }

    fun addDebt(debt: DebtAccount) {
        runMutation("Liability '${debt.lender}' added") {
            repository.addDebt(debt).map { }
        }
    }

    fun updateDebt(debt: DebtAccount) {
        runMutation("Liability '${debt.lender}' updated") {
            repository.updateDebt(debt)
        }
    }

    fun recordDebtPayment(
        debt: DebtAccount,
        paymentAmount: Double,
        accountId: String,
        currencyCode: String
    ) {
        runMutation("Repayment recorded & account balance updated") {
            repository.recordDebtPayment(debt, paymentAmount, accountId, currencyCode)
        }
    }

    fun exportTransactionsCsv(
        contentResolver: ContentResolver,
        uri: Uri,
        transactions: List<FinancialTransaction>,
        accounts: List<FinancialAccount>,
        datePattern: String,
        timezoneId: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    val accMap = accounts.associate { it.id to it.name }
                    val csv = LocaleFormatter.buildTransactionsCsv(transactions, accMap, datePattern, timezoneId)
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Unable to open selected file for writing.")
                }
            }
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = "Exported ${transactions.size} transaction(s) to CSV"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "CSV export failed"
            }
        }
    }

    fun exportCompoundScheduleCsv(
        contentResolver: ContentResolver,
        uri: Uri,
        result: CompoundProjectionResult,
        currencyCode: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    val csv = CompoundProjectionEngine.buildScheduleCsv(result, currencyCode)
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Unable to open selected file for writing.")
                }
            }
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = "Exported ${result.totalMonths}-month savings projection to CSV"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Projection CSV export failed"
            }
        }
    }

    fun saveForecastSnapshot(forecast: ForecastAnalysis, mode: ScenarioMode) {
        val ending = when (mode) {
            ScenarioMode.BEST -> forecast.bestCaseEndingCash
            ScenarioMode.EXPECTED -> forecast.expectedEndingCash
            ScenarioMode.ADVERSE -> forecast.adverseEndingCash
        }
        val snap = ForecastSnapshot(
            horizonDays = forecast.horizonDays,
            baselineCash = forecast.baselineCash,
            projectedEndingCash = ending,
            projectedIncome = forecast.projectedIncome,
            projectedExpenses = forecast.projectedExpenses,
            scenarioMode = mode.name,
            targetDateMillis = System.currentTimeMillis() + forecast.horizonDays * 86_400_000L,
            assumptionsNote = forecast.assumptions.firstOrNull()
        )
        runMutation("Forecast snapshot saved locally") {
            repository.saveForecastSnapshot(snap).map { }
        }
    }

    fun startImportFromUri(contentResolver: ContentResolver, uri: Uri, existing: List<FinancialTransaction>, timezoneId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _lastImportSummary.value = null
            val res = withContext(Dispatchers.IO) {
                StatementImportEngine.parseFromUri(contentResolver, uri, existing, timezoneId)
            }
            _isBusy.value = false
            res.onSuccess { preview ->
                _importPreview.value = preview
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Import failed"
            }
        }
    }

    fun toggleImportRowApproval(rowIndex: Int) {
        _importPreview.update { preview ->
            preview?.copy(
                rows = preview.rows.map { row ->
                    if (row.rowIndex == rowIndex) row.copy(approved = !row.approved) else row
                }
            )
        }
    }

    fun updateImportRowCategory(rowIndex: Int, category: String, txType: TransactionType) {
        _importPreview.update { preview ->
            preview?.copy(
                rows = preview.rows.map { row ->
                    if (row.rowIndex == rowIndex) {
                        row.copy(suggestedCategory = category, txType = txType, ambiguous = false)
                    } else row
                }
            )
        }
    }

    fun dismissImportPreview() {
        _importPreview.value = null
    }

    fun commitApprovedImport(
        accountId: String,
        currencyCode: String,
        localeTag: String = LocaleFormatter.defaultLocaleTagForCurrency(currencyCode)
    ) {
        val preview = _importPreview.value ?: return
        if (accountId.isBlank()) {
            _snackbarMessage.value = "Create or select a target account before importing."
            return
        }
        val approvedRows = preview.rows.filter { it.approved }
        if (approvedRows.isEmpty()) {
            _snackbarMessage.value = "Approve at least one row to import."
            return
        }
        val batchMeta = ImportBatch(
            fileName = preview.fileName,
            sourceFormat = preview.format.name,
            totalRows = preview.rows.size,
            approvedCount = approvedRows.size,
            skippedCount = preview.rows.size - approvedRows.size,
            duplicateCount = preview.rows.count { it.possibleDuplicate }
        )
        val sourceType = when (preview.format.name) {
            "MPESA_CSV" -> com.example.data.model.TransactionSource.MPESA.name
            "PDF" -> com.example.data.model.TransactionSource.PDF.name
            else -> com.example.data.model.TransactionSource.CSV.name
        }
        val transactions = approvedRows.map { row ->
            FinancialTransaction(
                dateMillis = row.dateMillis,
                description = row.description,
                amount = row.amount,
                currency = currencyCode,
                localeTag = localeTag,
                txType = row.txType.name,
                category = row.suggestedCategory,
                accountId = accountId,
                referenceNumber = row.referenceNumber,
                source = sourceType,
                rawLine = row.rawLine,
                essential = DefaultCategories.essentialDefaults.contains(row.suggestedCategory)
            )
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.commitImportBatch(batchMeta, transactions, accountId)
            _isBusy.value = false
            res.onSuccess {
                _importPreview.value = null
                _lastImportSummary.value = batchMeta
                _snackbarMessage.value = "Imported ${approvedRows.size} transaction(s) & updated account balance"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to commit import batch"
            }
        }
    }

    fun commitMpesaSmsImport(
        parsed: MpesaSmsParseResult,
        transactions: List<FinancialTransaction>,
        targetAccountId: String,
        existingTransactions: List<FinancialTransaction>
    ) {
        if (targetAccountId.isBlank()) {
            _snackbarMessage.value = "Create or select a target account before importing."
            return
        }
        val dup = MpesaSmsParser.findDuplicateTransaction(
            receiptCode = parsed.receiptCode,
            existingTransactions = existingTransactions
        )
        if (dup != null) {
            _snackbarMessage.value = "Skipped duplicate M-PESA receipt ${parsed.receiptCode}"
            return
        }
        if (transactions.isEmpty()) return

        val batchMeta = ImportBatch(
            fileName = "SMS_${parsed.receiptCode}".take(120),
            sourceFormat = ImportFormat.MPESA_SMS.name,
            totalRows = transactions.size,
            approvedCount = transactions.size,
            skippedCount = 0,
            duplicateCount = 0
        )

        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.commitImportBatch(batchMeta, transactions, targetAccountId)
            if (res.isSuccess) {
                smsRepository.saveManualParsedSms(
                    parsed = parsed,
                    importedToLedger = true,
                    linkedAccountId = targetAccountId
                )
                _lastImportSummary.value = batchMeta
                _snackbarMessage.value = "Imported M-PESA ${parsed.receiptCode} (${transactions.size} entry${if (transactions.size > 1) "s" else ""}) & synced balance"
            } else {
                _snackbarMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to import M-PESA SMS"
            }
            _isBusy.value = false
        }
    }

    fun updateDecisionInput(transform: (DecisionSimulationInput) -> DecisionSimulationInput) {
        _decisionInput.update(transform)
        _decisionAiState.value = AiExplanationState.Idle
    }

    fun selectDecisionTemplate(template: SimulationTemplate) {
        _decisionInput.value = when (template) {
            SimulationTemplate.PURCHASE_AFFORDABILITY -> DecisionSimulationInput(
                template = template,
                title = "Laptop Purchase",
                primaryAmount = 75_000.0,
                secondaryAmount = 25_000.0,
                durationMonths = 6,
                interestRatePct = 14.0
            )
            SimulationTemplate.LOAN_SIMULATOR -> DecisionSimulationInput(
                template = template,
                title = "Facility Loan Comparison",
                primaryAmount = 150_000.0,
                secondaryAmount = 2_000.0,
                durationMonths = 12,
                interestRatePct = 15.0,
                feesAmount = 3_000.0
            )
            SimulationTemplate.INCOME_SHOCK -> DecisionSimulationInput(
                template = template,
                title = "30% Income Reduction Stress Test",
                primaryAmount = 30.0,
                secondaryAmount = 8_000.0,
                durationMonths = 4,
                interestRatePct = 0.0
            )
            SimulationTemplate.EXPENSE_CHANGE -> DecisionSimulationInput(
                template = template,
                title = "Rent Increase +KSh 5,000",
                primaryAmount = 5_000.0,
                secondaryAmount = 0.0,
                durationMonths = 12,
                interestRatePct = 0.0
            )
            SimulationTemplate.EMERGENCY_FUND -> DecisionSimulationInput(
                template = template,
                title = "6-Month Emergency Buffer Plan",
                primaryAmount = 6.0,
                secondaryAmount = 15_000.0,
                durationMonths = 12,
                interestRatePct = 0.0
            )
            SimulationTemplate.EARLY_DEBT_PAYOFF -> DecisionSimulationInput(
                template = template,
                title = "Accelerated Debt Payoff",
                primaryAmount = 5_000.0,
                secondaryAmount = 15_000.0,
                durationMonths = 12,
                interestRatePct = 14.5
            )
        }
        _decisionAiState.value = AiExplanationState.Idle
    }

    fun loadSavedSimulation(sim: SavedSimulation) {
        _decisionInput.value = DecisionSimulationInput(
            template = sim.resolvedTemplate,
            title = sim.title,
            primaryAmount = sim.primaryAmount,
            secondaryAmount = sim.secondaryAmount,
            durationMonths = sim.durationMonths.coerceAtLeast(1),
            interestRatePct = sim.ratePct
        )
        _decisionAiState.value = if (!sim.aiExplanation.isNullOrBlank()) {
            AiExplanationState.Success(sim.aiExplanation)
        } else {
            AiExplanationState.Idle
        }
        _snackbarMessage.value = "Loaded '${sim.title}' into Decision Room"
    }

    fun pinComparisonA(result: DecisionSimulationResult) {
        _comparisonSlotA.value = result
        _snackbarMessage.value = "Pinned '${result.title}' as Scenario A"
    }

    fun pinComparisonB(result: DecisionSimulationResult) {
        _comparisonSlotB.value = result
        _snackbarMessage.value = "Pinned '${result.title}' as Scenario B"
    }

    fun saveScenario(result: DecisionSimulationResult, input: DecisionSimulationInput) {
        val aiText = (_decisionAiState.value as? AiExplanationState.Success)?.text
        val doc = SavedSimulation(
            title = result.title,
            templateType = result.template.name,
            assumptionsSummary = result.assumptionsUsed.joinToString(" | ").take(400),
            primaryAmount = input.primaryAmount,
            secondaryAmount = input.secondaryAmount,
            durationMonths = input.durationMonths,
            ratePct = input.interestRatePct,
            cashImpact = result.cashImpact,
            monthlySurplusDelta = result.monthlySurplusDelta,
            newRunwayMonths = result.newRunwayMonths,
            verdict = result.verdict.name,
            aiExplanation = aiText
        )
        runMutation("Scenario '${result.title}' saved to Decision Room") {
            repository.saveSimulation(doc).map { }
        }
    }

    fun explainDecisionWithAi(result: DecisionSimulationResult, currencyCode: String) {
        decisionAiJob?.cancel()
        decisionAiJob = viewModelScope.launch {
            aiService.streamScenarioExplanation(result, currencyCode).collect { state ->
                _decisionAiState.value = state
            }
        }
    }

    fun explainInsightsWithAi(health: FinancialHealthAssessment, insights: List<FinancialInsight>) {
        insightsAiJob?.cancel()
        insightsAiJob = viewModelScope.launch {
            aiService.streamHealthAndInsightsSummary(health, insights).collect { state ->
                _insightsAiState.value = state
            }
        }
    }

    fun selectChatPersona(persona: ChatPersona) {
        _chatUiState.update { it.copy(activePersona = persona, errorBanner = null) }
    }

    fun toggleChatFinancialSummary(enabled: Boolean) {
        _chatUiState.update { it.copy(includeFinancialSummary = enabled) }
    }

    fun clearChatHistory() {
        chatJob?.cancel()
        lastSubmittedPrompt = null
        _chatUiState.update {
            it.copy(
                messages = emptyList(),
                isSending = false,
                errorBanner = null,
                lastModelUsed = null
            )
        }
    }

    fun retryLastChatMessage() {
        val prompt = lastSubmittedPrompt ?: return
        val currentMessages = _chatUiState.value.messages
        val cleaned = if (currentMessages.lastOrNull()?.isUser == false && currentMessages.lastOrNull()?.isError == true) {
            currentMessages.dropLast(1)
        } else {
            currentMessages
        }
        val historyWithoutDup = if (cleaned.lastOrNull()?.isUser == true && cleaned.lastOrNull()?.text == prompt) {
            cleaned.dropLast(1)
        } else {
            cleaned
        }
        _chatUiState.update { it.copy(messages = historyWithoutDup, errorBanner = null) }
        sendChatMessage(prompt)
    }

    fun sendChatMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isBlank() || _chatUiState.value.isSending) return

        lastSubmittedPrompt = prompt
        val currentState = _chatUiState.value
        val historyBeforeTurn = currentState.messages
        val userMsg = ChatMessage(isUser = true, text = prompt)
        val placeholderId = java.util.UUID.randomUUID().toString()
        val assistantPlaceholder = ChatMessage(
            id = placeholderId,
            isUser = false,
            text = "",
            modelBadge = currentState.activePersona.badgeLabel,
            isStreaming = true
        )

        _chatUiState.update {
            it.copy(
                messages = historyBeforeTurn + userMsg + assistantPlaceholder,
                isSending = true,
                errorBanner = null
            )
        }

        val readyState = uiState.value as? PesaLensUiState.Ready
        val contextSummary = if (currentState.includeFinancialSummary && readyState != null) {
            AnonymizedFinancialContextBuilder.build(readyState)
        } else {
            null
        }

        chatJob?.cancel()
        chatJob = viewModelScope.launch {
            aiService.streamChatReply(
                history = historyBeforeTurn,
                userMessage = prompt,
                persona = currentState.activePersona,
                anonymizedContextSummary = contextSummary
            ).collect { event ->
                when (event) {
                    is ChatStreamEvent.Loading -> Unit
                    is ChatStreamEvent.Streaming -> {
                        val badge = if (event.modelId == GeminiExplanationService.MODEL_FLASH_LITE) {
                            "Flash-Lite • Free"
                        } else {
                            "Hydrogen • Free"
                        }
                        _chatUiState.update { state ->
                            state.copy(
                                messages = state.messages.map { m ->
                                    if (m.id == placeholderId) {
                                        m.copy(text = event.text, modelBadge = badge, isStreaming = true)
                                    } else m
                                },
                                lastModelUsed = event.modelId
                            )
                        }
                    }
                    is ChatStreamEvent.Success -> {
                        val badge = if (event.modelId == GeminiExplanationService.MODEL_FLASH_LITE) {
                            "Flash-Lite • Free"
                        } else {
                            "Hydrogen • Free"
                        }
                        _chatUiState.update { state ->
                            state.copy(
                                messages = state.messages.map { m ->
                                    if (m.id == placeholderId) {
                                        m.copy(text = event.text, modelBadge = badge, isStreaming = false, isError = false)
                                    } else m
                                },
                                isSending = false,
                                errorBanner = null,
                                lastModelUsed = event.modelId
                            )
                        }
                    }
                    is ChatStreamEvent.Error -> {
                        _chatUiState.update { state ->
                            state.copy(
                                messages = state.messages.map { m ->
                                    if (m.id == placeholderId) {
                                        m.copy(
                                            text = event.message,
                                            modelBadge = "Error",
                                            isStreaming = false,
                                            isError = true
                                        )
                                    } else m
                                },
                                isSending = false,
                                errorBanner = event.message
                            )
                        }
                    }
                }
            }
        }
    }

    private fun runMutation(successMessage: String, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = block()
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = successMessage
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Action could not be completed."
            }
        }
    }

    private companion object {
        const val TAG = "PesaLensVM"
    }
}
