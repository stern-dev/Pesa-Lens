package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.MpesaSmsEntity
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.ImportBatch
import com.example.data.model.IncomeSource
import com.example.data.model.TransactionType
import com.example.data.repository.SmsInboxScanSummary
import com.example.domain.engine.LocaleFormatter
import com.example.domain.importparser.ImportPreviewResult
import com.example.domain.importparser.MpesaLedgerFilter
import com.example.domain.importparser.MpesaSmsParseResult
import com.example.ui.PesaLensUiState
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EditorialCard
import com.example.ui.components.GlassChromeDivider
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.GlassOutlinedButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.GlassTonalButton
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.PesaLensThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoneyHubScreen(
    state: PesaLensUiState.Ready,
    initialSubTab: Int = 0,
    importPreview: ImportPreviewResult?,
    lastImportSummary: ImportBatch?,
    onOpenAddTransaction: () -> Unit,
    onAddAccount: (FinancialAccount) -> Unit,
    onUpdateAccount: (FinancialAccount) -> Unit,
    onReconcileAccount: (String, Double) -> Unit,
    onUpdateTransaction: (String, String, String, String?, Boolean, Boolean) -> Unit,
    onDeleteTransaction: (FinancialTransaction) -> Unit,
    onDeleteRecord: (String, String, String) -> Unit,
    onAddCustomCategory: (String, List<String>) -> Unit,
    onAddIncomeSource: (IncomeSource) -> Unit,
    onUpdateIncomeSource: (IncomeSource) -> Unit,
    onExportCsv: (Uri, List<FinancialTransaction>) -> Unit,
    onPickImportUri: (Uri) -> Unit,
    onTrySampleCsv: () -> Unit,
    onToggleImportRow: (Int) -> Unit,
    onUpdateImportRowCategory: (Int, String, TransactionType) -> Unit,
    onCommitImport: (String) -> Unit,
    onDismissImport: () -> Unit,
    sharedSmsText: String? = null,
    onConsumeSharedSms: () -> Unit = {},
    onCommitMpesaSmsImport: (MpesaSmsParseResult, List<FinancialTransaction>, String) -> Unit,
    smsVaultRecords: List<MpesaSmsEntity> = emptyList(),
    lastSmsScanSummary: SmsInboxScanSummary? = null,
    onScanMpesaInbox: () -> Unit = {},
    onImportVaultRecords: (List<MpesaSmsEntity>, String, Boolean) -> Unit = { _, _, _ -> },
    onDeleteVaultRecord: (String) -> Unit = {},
    onClearSmsVault: () -> Unit = {},
    onShowMessage: (String) -> Unit
) {
    var selectedTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab) }
    val tabs = listOf("Transactions", "Accounts", "Income", "Import", "SMS Vault")
    val cur = state.locale.currencyCode

    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<TransactionType?>(null) }
    var mpesaOnlyFilter by remember { mutableStateOf(false) }
    var editingTx by remember { mutableStateOf<FinancialTransaction?>(null) }
    var deletingTx by remember { mutableStateOf<FinancialTransaction?>(null) }
    var showAddAccountDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<FinancialAccount?>(null) }
    var deletingAccount by remember { mutableStateOf<FinancialAccount?>(null) }
    var reconcilingAccount by remember { mutableStateOf<FinancialAccount?>(null) }
    var showAddIncomeDialog by remember { mutableStateOf(false) }
    var editingIncome by remember { mutableStateOf<IncomeSource?>(null) }
    var deletingIncome by remember { mutableStateOf<IncomeSource?>(null) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showMpesaSmsDialog by remember { mutableStateOf(false) }
    var mpesaSmsInitialText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(sharedSmsText) {
        if (!sharedSmsText.isNullOrBlank()) {
            selectedTab = 0
            mpesaSmsInitialText = sharedSmsText
            showMpesaSmsDialog = true
            onConsumeSharedSms()
        }
    }

    val mpesaAccountIds = remember(state.accounts) {
        MpesaLedgerFilter.mpesaAccountIds(state.accounts)
    }
    val mpesaBatchIds = remember(state.importBatches) {
        MpesaLedgerFilter.mpesaBatchIds(state.importBatches)
    }
    val smsBatchIds = remember(state.importBatches) {
        MpesaLedgerFilter.smsBatchIds(state.importBatches)
    }
    val mpesaOnlyCount = remember(state.transactions, mpesaAccountIds, mpesaBatchIds) {
        state.transactions.count { MpesaLedgerFilter.isMpesaOrSmsRecord(it, mpesaAccountIds, mpesaBatchIds) }
    }

    val filteredTransactions = remember(
        state.transactions,
        mpesaAccountIds,
        mpesaBatchIds,
        mpesaOnlyFilter,
        typeFilter,
        searchQuery
    ) {
        MpesaLedgerFilter.filterTransactions(
            transactions = state.transactions,
            mpesaAccountIds = mpesaAccountIds,
            mpesaBatchIds = mpesaBatchIds,
            mpesaOnly = mpesaOnlyFilter,
            typeFilter = typeFilter,
            searchQuery = searchQuery
        )
    }

    val mpesaSummary = remember(filteredTransactions, mpesaOnlyFilter) {
        if (mpesaOnlyFilter) MpesaLedgerFilter.summarize(filteredTransactions) else null
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            onExportCsv(uri, filteredTransactions)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 8.dp,
            containerColor = PesaLensThemeTokens.glass.glassChrome,
            contentColor = MaterialTheme.colorScheme.primary,
            divider = { GlassChromeDivider() }
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label, maxLines = 1) },
                    selectedContentColor = MaterialTheme.colorScheme.primary,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("money_hub_tab_$idx")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                label = { Text("Search description, ref, category") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = onOpenAddTransaction,
                                modifier = Modifier.height(54.dp).testTag("hub_add_tx_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add transaction")
                            }
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (mpesaOnlyFilter) {
                                    "Showing ${filteredTransactions.size} M-PESA / SMS of ${state.transactions.size} entries"
                                } else {
                                    "Showing ${filteredTransactions.size} of ${state.transactions.size} entries"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassTonalButton(
                                    onClick = {
                                        mpesaSmsInitialText = null
                                        showMpesaSmsDialog = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("money_hub_mpesa_sms_button")
                                ) {
                                    Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("M-PESA SMS", maxLines = 1)
                                }
                                GlassOutlinedButton(
                                    onClick = { exportLauncher.launch("pesalens_transactions.csv") },
                                    enabled = filteredTransactions.isNotEmpty(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("export_transactions_csv_button")
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Export CSV", maxLines = 1)
                                }
                            }
                        }
                    }

                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                GlassFilterChip(
                                    selected = mpesaOnlyFilter,
                                    onClick = { mpesaOnlyFilter = !mpesaOnlyFilter },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Sms,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text("M-PESA & SMS ($mpesaOnlyCount)") },
                                    modifier = Modifier.testTag("filter_chip_mpesa_sms")
                                )
                            }
                            item {
                                GlassFilterChip(
                                    selected = !mpesaOnlyFilter && typeFilter == null,
                                    onClick = {
                                        mpesaOnlyFilter = false
                                        typeFilter = null
                                    },
                                    label = { Text("All (${state.transactions.size})") },
                                    modifier = Modifier.testTag("filter_chip_all")
                                )
                            }
                            items(TransactionType.entries) { t ->
                                GlassFilterChip(
                                    selected = typeFilter == t,
                                    onClick = {
                                        typeFilter = if (typeFilter == t) null else t
                                    },
                                    label = { Text(t.label) },
                                    modifier = Modifier.testTag("filter_chip_type_${t.name.lowercase()}")
                                )
                            }
                        }
                    }

                    if (mpesaSummary != null) {
                        item {
                            val glass = PesaLensThemeTokens.glass
                            AnimatedVisibility(visible = mpesaOnlyFilter) {
                                EditorialCard(
                                    showKenyanRibbon = true,
                                    modifier = Modifier.testTag("mpesa_filter_summary_pill")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "M-PESA & SMS View",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            StatusBadge(
                                                text = "${mpesaSummary.receiptCount} receipt(s)",
                                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                mpesaOnlyFilter = false
                                                typeFilter = null
                                            },
                                            modifier = Modifier.testTag("mpesa_summary_reset_button")
                                        ) {
                                            Text("Reset")
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(
                                                text = "Inflow",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            MoneyAmountText(
                                                formatted = LocaleFormatter.formatCompactMoney(mpesaSummary.totalInflow, cur),
                                                color = glass.positive
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "Outflow (Fees: ${LocaleFormatter.formatCompactMoney(mpesaSummary.feesTotal, cur)})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            MoneyAmountText(
                                                formatted = LocaleFormatter.formatCompactMoney(mpesaSummary.totalOutflow, cur),
                                                color = glass.crimsonAccent
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "Net",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            MoneyAmountText(
                                                formatted = LocaleFormatter.formatCompactMoney(mpesaSummary.netFlow, cur),
                                                color = if (mpesaSummary.netFlow >= 0.0) glass.positive else glass.negative
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (state.summary.duplicatePairs.isNotEmpty()) {
                        item {
                            EditorialCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${state.summary.duplicatePairs.size} potential duplicate pair(s) detected",
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    StatusBadge(
                                        text = "Review",
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = state.summary.duplicatePairs.first().let {
                                        "${it.primary.description} (${LocaleFormatter.formatMoney(it.primary.amount, cur)}) — ${it.reason}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (filteredTransactions.isEmpty()) {
                        item {
                            val hasActiveFilter = mpesaOnlyFilter || typeFilter != null || searchQuery.isNotBlank()
                            EditorialCard {
                                Text(
                                    text = if (mpesaOnlyFilter) {
                                        "No M-PESA transactions or SMS receipts match the active filters."
                                    } else {
                                        "No matching transactions found. Tap + to add one or switch to the Import tab."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (hasActiveFilter) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        GlassOutlinedButton(
                                            onClick = {
                                                mpesaOnlyFilter = false
                                                typeFilter = null
                                                searchQuery = ""
                                            },
                                            modifier = Modifier.testTag("clear_tx_filters_button")
                                        ) {
                                            Text("Clear Filters")
                                        }
                                        if (mpesaOnlyFilter) {
                                            GlassTonalButton(
                                                onClick = {
                                                    mpesaSmsInitialText = null
                                                    showMpesaSmsDialog = true
                                                }
                                            ) {
                                                Text("Parse M-PESA SMS")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredTransactions, key = { it.id.ifBlank { "${it.dateMillis}_${it.description}" } }) { tx ->
                            val accName = state.accounts.firstOrNull { it.id == tx.accountId }?.name ?: "Account"
                            val isSmsReceipt = MpesaLedgerFilter.isParsedSmsReceipt(tx, smsBatchIds)
                            val isMpesaEntry = isSmsReceipt || MpesaLedgerFilter.isMpesaOrSmsRecord(tx, mpesaAccountIds, mpesaBatchIds)
                            EditorialCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tx.description, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "${LocaleFormatter.formatDate(tx.dateMillis, state.locale.dateFormatPattern, state.locale.timezoneId)} • ${tx.category} • $accName",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(top = 4.dp)
                                        ) {
                                            StatusBadge(
                                                text = tx.resolvedType.label,
                                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (isSmsReceipt) {
                                                StatusBadge(
                                                    text = "SMS Receipt",
                                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            } else if (isMpesaEntry) {
                                                StatusBadge(
                                                    text = "M-PESA",
                                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                                )
                                            }
                                            if (!tx.referenceNumber.isNullOrBlank()) {
                                                StatusBadge(
                                                    text = tx.referenceNumber,
                                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        val isCredit = tx.resolvedType == TransactionType.INCOME
                                        val prefix = if (isCredit) "+" else ""
                                        MoneyAmountText(
                                            formatted = "$prefix${LocaleFormatter.formatMoney(tx.amount, tx.resolvedCurrency, localeTag = tx.resolvedLocaleTag)}",
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Row {
                                            IconButton(onClick = { editingTx = tx }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Edit transaction", modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(onClick = {
                                                if (tx.id.isNotBlank()) deletingTx = tx
                                            }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Delete transaction", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        SectionHeader(
                            title = "Financial Accounts",
                            subtitle = "Track M-PESA, banks, cash, SACCO/MMF & credit",
                            trailing = {
                                Button(onClick = { showAddAccountDialog = true }, modifier = Modifier.testTag("add_account_button")) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Account")
                                }
                            }
                        )
                    }
                    items(state.accounts, key = { it.id }) { acc ->
                        EditorialCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(acc.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${acc.resolvedType.label}${if (acc.institution.isNotBlank()) " • ${acc.institution}" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Reconciled ${LocaleFormatter.formatDate(acc.reconciledAtMillis, state.locale.dateFormatPattern, state.locale.timezoneId, acc.resolvedLocaleTag)} • ${acc.resolvedCurrency} • Rev #${acc.revision}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    MoneyAmountText(
                                        formatted = LocaleFormatter.formatMoney(acc.balance, acc.resolvedCurrency, localeTag = acc.resolvedLocaleTag),
                                        isTitle = true
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(onClick = { reconcilingAccount = acc }) {
                                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Reconcile")
                                        }
                                        IconButton(onClick = { editingAccount = acc }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Edit account", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { deletingAccount = acc }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete account", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        SectionHeader(
                            title = "Custom Categories",
                            trailing = {
                                GlassOutlinedButton(onClick = { showAddCategoryDialog = true }) { Text("+ Category") }
                            }
                        )
                        EditorialCard {
                            Text(
                                text = state.allCategories.joinToString("  •  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                2 -> {
                    item {
                        EditorialCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Expected vs Actual (This Month)", style = MaterialTheme.typography.titleSmall)
                                val positiveVar = state.summary.incomeVarianceVsExpected >= 0
                                StatusBadge(
                                    text = if (positiveVar) "On Plan" else "Below Plan",
                                    containerColor = if (positiveVar) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = if (positiveVar) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("Expected Monthly", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    MoneyAmountText(formatted = LocaleFormatter.formatMoney(state.summary.monthlyExpectedIncome, cur))
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Variance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    MoneyAmountText(
                                        formatted = LocaleFormatter.formatMoney(state.summary.incomeVarianceVsExpected, cur, showPlusSign = true),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Own-account transfers are strictly excluded from income totals.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    item {
                        SectionHeader(
                            title = "Income Sources",
                            trailing = {
                                Button(onClick = { showAddIncomeDialog = true }, modifier = Modifier.testTag("add_income_source_button")) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Source")
                                }
                            }
                        )
                    }
                    items(state.incomeSources, key = { it.id }) { src ->
                        EditorialCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(src.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${src.resolvedCategory.label} • ${src.resolvedFrequency.label} • ${if (src.active) "Active" else "Paused"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    MoneyAmountText(formatted = LocaleFormatter.formatMoney(src.expectedAmount, cur))
                                    IconButton(onClick = { editingIncome = src }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit source", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { deletingIncome = src }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete source", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    item {
                        StatementImportSection(
                            accounts = state.accounts,
                            allCategories = state.allCategories,
                            importPreview = importPreview,
                            lastImportSummary = lastImportSummary,
                            importBatches = state.importBatches,
                            currencyCode = cur,
                            datePattern = state.locale.dateFormatPattern,
                            timezoneId = state.locale.timezoneId,
                            onPickUri = onPickImportUri,
                            onTrySampleCsv = onTrySampleCsv,
                            onToggleRowApproval = onToggleImportRow,
                            onUpdateRowCategory = onUpdateImportRowCategory,
                            onCommitImport = onCommitImport,
                            onDismissPreview = onDismissImport,
                            onOpenMpesaSmsImporter = {
                                mpesaSmsInitialText = null
                                showMpesaSmsDialog = true
                            },
                            onShowMessage = onShowMessage
                        )
                    }
                }

                4 -> {
                    item {
                        MpesaSmsVaultSection(
                            records = smsVaultRecords,
                            lastScanSummary = lastSmsScanSummary,
                            accounts = state.accounts,
                            currencyCode = cur,
                            localeTag = state.locale.resolvedLocaleTag,
                            datePattern = state.locale.dateFormatPattern,
                            timezoneId = state.locale.timezoneId,
                            onScanInbox = onScanMpesaInbox,
                            onImportRecordsToLedger = onImportVaultRecords,
                            onDeleteRecord = onDeleteVaultRecord,
                            onClearVault = onClearSmsVault,
                            onOpenFallbackImporter = {
                                mpesaSmsInitialText = null
                                showMpesaSmsDialog = true
                            }
                        )
                    }
                }
            }
        }
    }

    editingTx?.let { tx ->
        EditTransactionDialog(
            tx = tx,
            allCategories = state.allCategories,
            datePattern = state.locale.dateFormatPattern,
            timezoneId = state.locale.timezoneId,
            onDismiss = { editingTx = null },
            onSave = onUpdateTransaction
        )
    }

    deletingTx?.let { tx ->
        val accName = state.accounts.firstOrNull { it.id == tx.accountId }?.name ?: "linked account"
        ConfirmDeleteDialog(
            title = "Delete Transaction?",
            message = "Remove '${tx.description}' (${LocaleFormatter.formatMoney(tx.amount, tx.resolvedCurrency, localeTag = tx.resolvedLocaleTag)})? Its balance impact will automatically be reversed on $accName.",
            onConfirm = {
                onDeleteTransaction(tx)
                deletingTx = null
            },
            onDismiss = { deletingTx = null }
        )
    }

    if (showAddAccountDialog) {
        AccountEditorDialog(
            existing = null,
            currencyCode = cur,
            localeTag = state.locale.resolvedLocaleTag,
            datePattern = state.locale.dateFormatPattern,
            timezoneId = state.locale.timezoneId,
            onDismiss = { showAddAccountDialog = false },
            onSave = onAddAccount
        )
    }

    editingAccount?.let { acc ->
        AccountEditorDialog(
            existing = acc,
            currencyCode = acc.resolvedCurrency,
            localeTag = acc.resolvedLocaleTag,
            datePattern = state.locale.dateFormatPattern,
            timezoneId = state.locale.timezoneId,
            onDismiss = { editingAccount = null },
            onSave = onUpdateAccount
        )
    }

    deletingAccount?.let { acc ->
        ConfirmDeleteDialog(
            title = "Delete Account?",
            message = "Remove '${acc.name}' (${LocaleFormatter.formatMoney(acc.balance, acc.resolvedCurrency, localeTag = acc.resolvedLocaleTag)})? Existing transaction history stays in your ledger.",
            onConfirm = {
                onDeleteRecord("accounts", acc.id, "Account")
                deletingAccount = null
            },
            onDismiss = { deletingAccount = null }
        )
    }

    reconcilingAccount?.let { acc ->
        ReconcileAccountDialog(
            acc = acc,
            currencyCode = acc.resolvedCurrency,
            onDismiss = { reconcilingAccount = null },
            onSave = onReconcileAccount
        )
    }

    if (showAddIncomeDialog) {
        IncomeSourceEditorDialog(
            existing = null,
            currencyCode = cur,
            onDismiss = { showAddIncomeDialog = false },
            onSave = onAddIncomeSource
        )
    }

    editingIncome?.let { src ->
        IncomeSourceEditorDialog(
            existing = src,
            currencyCode = cur,
            onDismiss = { editingIncome = null },
            onSave = onUpdateIncomeSource
        )
    }

    deletingIncome?.let { src ->
        ConfirmDeleteDialog(
            title = "Remove Income Source?",
            message = "Remove '${src.name}' (${LocaleFormatter.formatMoney(src.expectedAmount, cur)}) from your expected monthly income plan?",
            onConfirm = {
                onDeleteRecord("incomeSources", src.id, "Income source")
                deletingIncome = null
            },
            onDismiss = { deletingIncome = null }
        )
    }

    if (showAddCategoryDialog) {
        AddCustomCategoryDialog(
            onDismiss = { showAddCategoryDialog = false },
            onAdd = { name -> onAddCustomCategory(name, state.profile?.customCategories.orEmpty()) }
        )
    }

    if (showMpesaSmsDialog) {
        MpesaSmsImporterDialog(
            initialSmsText = mpesaSmsInitialText,
            accounts = state.accounts,
            existingTransactions = state.transactions,
            allCategories = state.allCategories,
            currencyCode = cur,
            localeTag = state.locale.resolvedLocaleTag,
            datePattern = state.locale.dateFormatPattern,
            timezoneId = state.locale.timezoneId,
            onDismiss = {
                showMpesaSmsDialog = false
                mpesaSmsInitialText = null
            },
            onShowMessage = onShowMessage,
            onCommitSmsImport = onCommitMpesaSmsImport
        )
    }
}

