package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.R
import com.example.data.model.FinancialAccount
import com.example.data.model.ImportBatch
import com.example.data.model.TransactionType
import com.example.domain.engine.LocaleFormatter
import com.example.domain.importparser.ImportPreviewResult
import com.example.domain.importparser.StatementImportEngine
import com.example.ui.components.EditorialCard
import com.example.ui.components.GlassDropdownMenu
import com.example.ui.components.GlassOutlinedButton
import com.example.ui.components.GlassTonalButton
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.PesaLensThemeTokens

@Composable
fun StatementImportSection(
    accounts: List<FinancialAccount>,
    allCategories: List<String>,
    importPreview: ImportPreviewResult?,
    lastImportSummary: ImportBatch?,
    importBatches: List<ImportBatch>,
    currencyCode: String,
    datePattern: String,
    timezoneId: String,
    onPickUri: (Uri) -> Unit,
    onTrySampleCsv: () -> Unit,
    onToggleRowApproval: (Int) -> Unit,
    onUpdateRowCategory: (Int, String, TransactionType) -> Unit,
    onCommitImport: (String) -> Unit,
    onDismissPreview: () -> Unit,
    onOpenMpesaSmsImporter: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedAccountId by remember(accounts) {
        mutableStateOf(accounts.firstOrNull()?.id.orEmpty())
    }
    var accountMenuExpanded by remember { mutableStateOf(false) }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onPickUri(uri)
        }
    }

    val glass = PesaLensThemeTokens.glass
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EditorialCard(showKenyanRibbon = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("One-Tap M-PESA SMS Importer", style = MaterialTheme.typography.titleSmall)
                }
                StatusBadge(
                    text = "Instant",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Paste any M-PESA confirmation SMS or share straight from Messages to extract amounts, fees, timestamps, and receipt codes while automatically skipping duplicates.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onOpenMpesaSmsImporter,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_tab_mpesa_sms_button")
            ) {
                Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Paste / Parse M-PESA SMS")
            }
        }

        EditorialCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Zero-Credential Statement Import", style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.import_safety_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            // Target account selector
            if (accounts.isNotEmpty()) {
                val chosen = accounts.firstOrNull { it.id == selectedAccountId } ?: accounts.first()
                selectedAccountId = chosen.id
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Target Account:", style = MaterialTheme.typography.labelLarge)
                    GlassOutlinedButton(onClick = { accountMenuExpanded = true }) {
                        Text(chosen.name)
                    }
                    GlassDropdownMenu(
                        expanded = accountMenuExpanded,
                        onDismissRequest = { accountMenuExpanded = false }
                    ) {
                        accounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text("${acc.name} (${acc.resolvedType.label})") },
                                onClick = {
                                    selectedAccountId = acc.id
                                    accountMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            } else {
                Text(
                    text = "Add at least one account in the Accounts tab first so imported transactions know where they belong.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(8.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        fileLauncher.launch(
                            arrayOf(
                                "text/csv",
                                "text/comma-separated-values",
                                "text/plain",
                                "application/pdf",
                                "*/*"
                            )
                        )
                    },
                    modifier = Modifier.weight(1f).testTag("pick_statement_button")
                ) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Upload CSV / PDF")
                }
                GlassTonalButton(
                    onClick = onTrySampleCsv,
                    modifier = Modifier.weight(1f).testTag("preview_template_csv_button")
                ) {
                    Text("Test CSV Template")
                }
            }

            Spacer(Modifier.height(6.dp))
            TextButton(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("PesaLens CSV Template", StatementImportEngine.cleanCsvTemplate))
                    onShowMessage("Clean CSV template copied to clipboard")
                }
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy Clean CSV Template Headers")
            }
        }

        if (lastImportSummary != null) {
            EditorialCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = glass.positive)
                        Spacer(Modifier.width(8.dp))
                        Text("Import Batch Committed", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                    StatusBadge(
                        text = "Saved",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${lastImportSummary.fileName}: ${lastImportSummary.approvedCount} approved, ${lastImportSummary.skippedCount} skipped, ${lastImportSummary.duplicateCount} duplicate(s) flagged.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (importPreview != null) {
            SectionHeader(
                title = "Review Imported Records",
                subtitle = "${importPreview.fileName} (${importPreview.format.label}) — ${importPreview.rows.count { it.approved }}/${importPreview.rows.size} approved",
                trailing = {
                    TextButton(onClick = onDismissPreview) { Text("Discard") }
                }
            )
            importPreview.warnings.forEach { warn ->
                EditorialCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(warn, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        StatusBadge(
                            text = "Notice",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            importPreview.rows.forEach { row ->
                var catMenu by remember { mutableStateOf(false) }
                EditorialCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = row.approved,
                            onCheckedChange = { onToggleRowApproval(row.rowIndex) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.description, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${LocaleFormatter.formatDate(row.dateMillis, datePattern, timezoneId)} • ${row.txType.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        MoneyAmountText(formatted = LocaleFormatter.formatMoney(row.amount, currencyCode))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassOutlinedButton(onClick = { catMenu = true }) {
                            Text("Category: ${row.suggestedCategory}")
                        }
                        GlassDropdownMenu(expanded = catMenu, onDismissRequest = { catMenu = false }) {
                            allCategories.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat) },
                                    onClick = {
                                        onUpdateRowCategory(row.rowIndex, cat, row.txType)
                                        catMenu = false
                                    }
                                )
                            }
                        }
                        if (row.possibleDuplicate) {
                            StatusBadge("Possible Duplicate", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                        } else if (row.ambiguous) {
                            StatusBadge("Review Needed", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }
                    if (!row.duplicateReason.isNullOrBlank() || !row.ambiguousReason.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = glass.goldAccent, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = row.duplicateReason ?: row.ambiguousReason.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Button(
                onClick = { onCommitImport(selectedAccountId) },
                enabled = selectedAccountId.isNotBlank() && importPreview.rows.any { it.approved },
                modifier = Modifier.fillMaxWidth().testTag("commit_import_button")
            ) {
                Text("Confirm & Save Approved Transactions (${importPreview.rows.count { it.approved }})")
            }
        }

        if (importBatches.isNotEmpty()) {
            SectionHeader(title = "Import Audit History")
            importBatches.take(5).forEach { batch ->
                EditorialCard {
                    Text(batch.fileName, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${batch.resolvedFormat.label} • ${batch.approvedCount}/${batch.totalRows} saved • ${batch.duplicateCount} duplicates flagged",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
