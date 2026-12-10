package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.local.MpesaSmsEntity
import com.example.data.model.AccountType
import com.example.data.model.FinancialAccount
import com.example.data.repository.SmsInboxScanSummary
import com.example.domain.engine.LocaleFormatter
import com.example.domain.importparser.MpesaSmsTemplateType
import com.example.ui.components.EditorialCard
import com.example.ui.components.GlassAccountSelector
import com.example.ui.components.GlassAlertDialog
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.GlassOutlinedButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.GlassTonalButton
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.PesaLensThemeTokens

private const val SMS_PREFS_NAME = "pesalens_sms_prefs"
private const val KEY_ASKED_READ_SMS = "asked_read_sms"

enum class SmsPermissionStatus {
    GRANTED,
    NOT_REQUESTED,
    DENIED_CAN_RETRY,
    PERMANENTLY_DENIED
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MpesaSmsVaultSection(
    records: List<MpesaSmsEntity>,
    lastScanSummary: SmsInboxScanSummary?,
    accounts: List<FinancialAccount>,
    currencyCode: String,
    localeTag: String,
    datePattern: String,
    timezoneId: String,
    onScanInbox: () -> Unit,
    onImportRecordsToLedger: (records: List<MpesaSmsEntity>, accountId: String, combineFee: Boolean) -> Unit,
    onDeleteRecord: (String) -> Unit,
    onClearVault: () -> Unit,
    onOpenFallbackImporter: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val glass = PesaLensThemeTokens.glass
    val prefs = remember(context) { context.getSharedPreferences(SMS_PREFS_NAME, Context.MODE_PRIVATE) }

    var hasAskedBefore by remember { mutableStateOf(prefs.getBoolean(KEY_ASKED_READ_SMS, false)) }
    var permissionStatus by remember { mutableStateOf(resolveSmsPermissionStatus(context, hasAskedBefore)) }
    var showRationaleDialog by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var onlyUnimported by remember { mutableStateOf(false) }
    var templateFilter by remember { mutableStateOf<MpesaSmsTemplateType?>(null) }
    var combineFeeWithMain by remember { mutableStateOf(false) }

    val defaultMpesaAccId = remember(accounts) {
        accounts.firstOrNull { it.resolvedType == AccountType.MPESA }?.id
            ?: accounts.firstOrNull()?.id.orEmpty()
    }
    var selectedAccountId by remember(accounts) { mutableStateOf(defaultMpesaAccId) }

    DisposableEffect(lifecycleOwner, hasAskedBefore) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionStatus = resolveSmsPermissionStatus(context, hasAskedBefore)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        prefs.edit().putBoolean(KEY_ASKED_READ_SMS, true).apply()
        hasAskedBefore = true
        permissionStatus = resolveSmsPermissionStatus(context, true)
        if (granted) {
            onScanInbox()
        }
    }

    val unimportedRecords = remember(records) { records.filter { !it.importedToLedger } }
    val filteredRecords = remember(records, searchQuery, onlyUnimported, templateFilter) {
        records.filter { rec ->
            val matchesUnimported = !onlyUnimported || !rec.importedToLedger
            val matchesTemplate = templateFilter == null || rec.resolvedTemplateType == templateFilter
            val matchesQuery = searchQuery.isBlank() ||
                rec.transactionCode.contains(searchQuery, ignoreCase = true) ||
                rec.counterpartyName.contains(searchQuery, ignoreCase = true) ||
                (rec.counterpartyIdentifier?.contains(searchQuery, ignoreCase = true) == true) ||
                rec.suggestedCategory.contains(searchQuery, ignoreCase = true)
            matchesUnimported && matchesTemplate && matchesQuery
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Privacy & Permission Card
        EditorialCard(
            showKenyanRibbon = true,
            showShieldWatermark = true,
            modifier = Modifier.testTag("sms_vault_privacy_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = glass.positive
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.sms_vault_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                StatusBadge(
                    text = "Local SQLite Only",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "Scans content://sms/inbox strictly for sender MPESA, extracts receipts/fees/balances on-device, and indexes transactions in local Room SQLite without uploading your SMS messages.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(10.dp))

            when (permissionStatus) {
                SmsPermissionStatus.GRANTED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onScanInbox,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("scan_mpesa_inbox_button")
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Scan M-PESA Inbox", maxLines = 1)
                        }
                        GlassOutlinedButton(
                            onClick = onOpenFallbackImporter,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sms_fallback_importer_button")
                        ) {
                            Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Paste SMS", maxLines = 1)
                        }
                    }
                }

                SmsPermissionStatus.NOT_REQUESTED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showRationaleDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("scan_mpesa_inbox_button")
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Scan M-PESA Inbox", maxLines = 1)
                        }
                        GlassOutlinedButton(
                            onClick = onOpenFallbackImporter,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sms_fallback_importer_button")
                        ) {
                            Text("Paste / Share", maxLines = 1)
                        }
                    }
                }

                SmsPermissionStatus.DENIED_CAN_RETRY -> {
                    EditorialCard(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                        borderColor = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.testTag("sms_permission_denied_banner")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "READ_SMS permission declined",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Grant offline SMS access to scan MPESA inbox messages automatically, or continue using zero-permission clipboard/Share import.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showRationaleDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("retry_sms_permission_button")
                            ) {
                                Text("Review & Allow", maxLines = 1)
                            }
                            GlassTonalButton(
                                onClick = onOpenFallbackImporter,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("sms_fallback_importer_button")
                            ) {
                                Text("Paste / Share", maxLines = 1)
                            }
                        }
                    }
                }

                SmsPermissionStatus.PERMANENTLY_DENIED -> {
                    EditorialCard(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        borderColor = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("sms_permission_permanent_denial_banner")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "SMS Access Blocked in System Settings",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Enable SMS permission under App Settings -> Permissions to scan your MPESA inbox offline, or use Paste / Share without any permissions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { openAppSettings(context) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("open_sms_app_settings_button")
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open Settings", maxLines = 1)
                            }
                            GlassTonalButton(
                                onClick = onOpenFallbackImporter,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("sms_fallback_importer_button")
                            ) {
                                Text("Paste / Share", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = lastScanSummary != null) {
            lastScanSummary?.let { scan ->
                EditorialCard(modifier = Modifier.testTag("sms_scan_summary_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Inbox Scan Complete", style = MaterialTheme.typography.titleSmall)
                        StatusBadge(
                            text = "+${scan.newlySavedCount} saved",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Read ${scan.totalMessagesRead} MPESA message(s) • Parsed ${scan.parsedCount} • Skipped ${scan.duplicatesSkippedCount} duplicate(s)${if (scan.unparsedCount > 0) " • ${scan.unparsedCount} non-receipt skipped" else ""}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Batch Ledger Promotion Card when unimported vault items exist
        if (unimportedRecords.isNotEmpty()) {
            EditorialCard(modifier = Modifier.testTag("vault_ledger_promotion_card")) {
                SectionHeader(
                    title = "Promote to Main Ledger",
                    subtitle = "${unimportedRecords.size} scanned SMS receipt(s) ready to link"
                )
                if (accounts.isEmpty()) {
                    Text(
                        text = "Add an M-PESA account in the Accounts tab before importing vault receipts into your cash-flow ledger.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    GlassAccountSelector(
                        label = "Target Account",
                        accounts = accounts,
                        selectedAccountId = selectedAccountId,
                        currencyCode = currencyCode,
                        onSelect = { selectedAccountId = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassFilterChip(
                            selected = !combineFeeWithMain,
                            onClick = { combineFeeWithMain = false },
                            label = { Text("Separate Fees", maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                        GlassFilterChip(
                            selected = combineFeeWithMain,
                            onClick = { combineFeeWithMain = true },
                            label = { Text("Combine Fees", maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            onImportRecordsToLedger(unimportedRecords, selectedAccountId, combineFeeWithMain)
                        },
                        enabled = selectedAccountId.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("vault_import_all_new_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import ${unimportedRecords.size} New Receipt(s) to Ledger")
                    }
                }
            }
        }

        // Vault Search & Filters
        if (records.isNotEmpty()) {
            GlassTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search code (QGH7...), phone, till, or name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_search_input")
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    GlassFilterChip(
                        selected = !onlyUnimported && templateFilter == null,
                        onClick = {
                            onlyUnimported = false
                            templateFilter = null
                        },
                        label = { Text("All (${records.size})") }
                    )
                }
                item {
                    GlassFilterChip(
                        selected = onlyUnimported,
                        onClick = { onlyUnimported = !onlyUnimported },
                        label = { Text("Unimported (${unimportedRecords.size})") }
                    )
                }
                items(
                    listOf(
                        MpesaSmsTemplateType.SENT_MONEY,
                        MpesaSmsTemplateType.RECEIVED_MONEY,
                        MpesaSmsTemplateType.BUY_GOODS,
                        MpesaSmsTemplateType.PAYBILL,
                        MpesaSmsTemplateType.AGENT_WITHDRAWAL,
                        MpesaSmsTemplateType.FULIZA,
                        MpesaSmsTemplateType.AIRTIME
                    )
                ) { tpl ->
                    GlassFilterChip(
                        selected = templateFilter == tpl,
                        onClick = { templateFilter = if (templateFilter == tpl) null else tpl },
                        label = { Text(tpl.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Showing ${filteredRecords.size} of ${records.size} stored M-PESA SMS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = onClearVault,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Clear Vault", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (filteredRecords.isEmpty()) {
            EditorialCard {
                Text(
                    text = if (records.isEmpty()) {
                        "Your local M-PESA SMS Vault is empty. Tap 'Scan M-PESA Inbox' above to parse historical Safaricom receipts offline, or use 'Paste / Share'."
                    } else {
                        "No stored SMS receipts match the current filter."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            filteredRecords.forEach { entity ->
                EditorialCard(modifier = Modifier.testTag("vault_sms_card_${entity.transactionCode}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entity.counterpartyName,
                                style = MaterialTheme.typography.titleSmall
                            )
                            if (!entity.counterpartyIdentifier.isNullOrBlank()) {
                                Text(
                                    text = "ID / Phone / Acct: ${entity.counterpartyIdentifier}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = LocaleFormatter.formatDateTime(
                                    epochMillis = entity.timestampMillis,
                                    datePattern = datePattern,
                                    timezoneId = timezoneId,
                                    localeTag = localeTag
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            val isCredit = entity.ledgerType == com.example.data.model.TransactionType.INCOME.name
                            val prefix = if (isCredit) "+" else ""
                            MoneyAmountText(
                                formatted = "$prefix${LocaleFormatter.formatMoney(entity.amountKes, currencyCode, localeTag = localeTag)}",
                                color = if (isCredit) glass.positive else MaterialTheme.colorScheme.onSurface
                            )
                            if (entity.transactionCostKes >= 0.01) {
                                Text(
                                    text = "Fee: ${LocaleFormatter.formatMoney(entity.transactionCostKes, currencyCode, localeTag = localeTag)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.crimsonAccent
                                )
                            }
                            if (entity.balanceAfterKes != null) {
                                Text(
                                    text = "Bal: ${LocaleFormatter.formatCompactMoney(entity.balanceAfterKes, currencyCode)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatusBadge(
                            text = entity.transactionCode,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        StatusBadge(
                            text = entity.resolvedTemplateType.label,
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        StatusBadge(
                            text = if (entity.importedToLedger) "In Ledger" else "Local Only",
                            containerColor = if (entity.importedToLedger) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = if (entity.importedToLedger) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!entity.importedToLedger && selectedAccountId.isNotBlank()) {
                            GlassTonalButton(
                                onClick = {
                                    onImportRecordsToLedger(listOf(entity), selectedAccountId, combineFeeWithMain)
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("vault_import_single_${entity.transactionCode}")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add to Ledger", maxLines = 1)
                            }
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }

                        IconButton(
                            onClick = { onDeleteRecord(entity.transactionCode) },
                            modifier = Modifier.testTag("vault_delete_${entity.transactionCode}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete ${entity.transactionCode} from local vault",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRationaleDialog) {
        GlassAlertDialog(
            onDismissRequest = { showRationaleDialog = false },
            title = { Text(stringResource(R.string.sms_permission_rationale_title)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("sms_permission_rationale_dialog")
                ) {
                    Text(
                        text = stringResource(R.string.sms_permission_rationale_body),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    StatusBadge(
                        text = "Local SQLite Vault • Sender MPESA Only",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRationaleDialog = false
                        prefs.edit().putBoolean(KEY_ASKED_READ_SMS, true).apply()
                        hasAskedBefore = true
                        permissionLauncher.launch(Manifest.permission.READ_SMS)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("sms_rationale_confirm_button")
                ) {
                    Text("Allow Offline Scan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRationaleDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Not Now")
                }
            }
        )
    }
}

fun resolveSmsPermissionStatus(context: Context, hasAskedBefore: Boolean): SmsPermissionStatus {
    val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_SMS
    ) == PackageManager.PERMISSION_GRANTED
    if (granted) return SmsPermissionStatus.GRANTED

    if (!hasAskedBefore) return SmsPermissionStatus.NOT_REQUESTED

    val activity = context as? Activity
    val canShowRationale = activity?.let {
        ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_SMS)
    } ?: false

    return if (canShowRationale) {
        SmsPermissionStatus.DENIED_CAN_RETRY
    } else {
        SmsPermissionStatus.PERMANENTLY_DENIED
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}
