package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DefaultCategories
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionType
import com.example.domain.engine.LocaleFormatter
import com.example.domain.importparser.MpesaSmsParseResult
import com.example.domain.importparser.MpesaSmsParser
import com.example.ui.components.GlassAccountSelector
import com.example.ui.components.GlassAlertDialog
import com.example.ui.components.GlassChromeDivider
import com.example.ui.components.GlassDropdownMenu
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.GlassOutlinedButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.GlassTonalButton
import com.example.ui.components.KenyanFlagRibbon
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.StatusBadge
import com.example.ui.theme.PesaLensThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MpesaSmsImporterDialog(
    initialSmsText: String?,
    accounts: List<FinancialAccount>,
    existingTransactions: List<FinancialTransaction>,
    allCategories: List<String>,
    currencyCode: String,
    localeTag: String,
    datePattern: String,
    timezoneId: String,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
    onCommitSmsImport: (MpesaSmsParseResult, List<FinancialTransaction>, String) -> Unit
) {
    val context = LocalContext.current
    val glass = PesaLensThemeTokens.glass

    var smsText by remember { mutableStateOf(initialSmsText.orEmpty()) }
    var sampleIndex by remember { mutableIntStateOf(0) }
    var autoFilledFromClipboard by remember { mutableStateOf(false) }

    LaunchedEffect(initialSmsText) {
        if (!initialSmsText.isNullOrBlank()) {
            smsText = initialSmsText
            autoFilledFromClipboard = false
        } else if (smsText.isBlank()) {
            val clip = readClipboardPlainText(context)
            if (MpesaSmsParser.looksLikeMpesaSms(clip)) {
                smsText = clip.orEmpty()
                autoFilledFromClipboard = true
            }
        }
    }

    val parseOutcome = remember(smsText, timezoneId) {
        if (smsText.isBlank()) null else MpesaSmsParser.parse(smsText, timezoneId)
    }
    val parsed = parseOutcome?.getOrNull()
    val parseError = parseOutcome?.exceptionOrNull()?.message

    val defaultMpesaAccountId = remember(accounts) {
        accounts.firstOrNull { it.accountType == "MPESA" }?.id
            ?: accounts.firstOrNull()?.id.orEmpty()
    }
    var selectedAccountId by remember(accounts) { mutableStateOf(defaultMpesaAccountId) }
    var description by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Other") }
    var selectedTxType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var combineFeeWithMain by remember { mutableStateOf(false) }
    var catMenuExpanded by remember { mutableStateOf(false) }
    var lastSyncedKey by remember { mutableStateOf("") }

    LaunchedEffect(parsed?.receiptCode, parsed?.rawSms) {
        if (parsed != null) {
            val key = "${parsed.receiptCode}_${parsed.rawSms.hashCode()}"
            if (key != lastSyncedKey) {
                description = parsed.counterparty
                selectedCategory = parsed.suggestedCategory
                selectedTxType = parsed.txType
                combineFeeWithMain = false
                lastSyncedKey = key
            }
        }
    }

    val duplicateMatch = remember(parsed?.receiptCode, existingTransactions) {
        if (parsed == null) null
        else MpesaSmsParser.findDuplicateTransaction(parsed.receiptCode, existingTransactions)
    }

    val previewTransactions = remember(
        parsed,
        description,
        selectedCategory,
        selectedTxType,
        selectedAccountId,
        currencyCode,
        localeTag,
        combineFeeWithMain
    ) {
        if (parsed == null || selectedAccountId.isBlank()) emptyList()
        else MpesaSmsParser.buildTransactions(
            parsed = parsed,
            description = description,
            category = selectedCategory,
            txType = selectedTxType,
            accountId = selectedAccountId,
            currencyCode = currencyCode,
            localeTag = localeTag,
            combineFeeWithMain = combineFeeWithMain
        )
    }

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KenyanFlagRibbon(height = 3.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sms,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text("One-Tap M-PESA SMS", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Paste, share, or test a confirmation message",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlassTonalButton(
                        onClick = {
                            val clip = readClipboardPlainText(context)
                            if (clip.isNullOrBlank()) {
                                onShowMessage("Clipboard is empty. Copy an M-PESA SMS or use Share -> PesaLens.")
                            } else {
                                smsText = clip
                                autoFilledFromClipboard = true
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("mpesa_sms_paste_button")
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Paste Clipboard", maxLines = 1)
                    }

                    GlassOutlinedButton(
                        onClick = {
                            val sample = MpesaSmsParser.sampleMessages[sampleIndex % MpesaSmsParser.sampleMessages.size]
                            sampleIndex += 1
                            smsText = sample.second
                            autoFilledFromClipboard = false
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("mpesa_sms_sample_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sample SMS", maxLines = 1)
                    }

                    if (smsText.isNotBlank()) {
                        TextButton(
                            onClick = {
                                smsText = ""
                                autoFilledFromClipboard = false
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Clear")
                        }
                    }
                }

                if (autoFilledFromClipboard && parsed != null) {
                    StatusBadge(
                        text = "Detected M-PESA SMS on clipboard",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                GlassTextField(
                    value = smsText,
                    onValueChange = {
                        smsText = it
                        autoFilledFromClipboard = false
                    },
                    label = { Text("M-PESA Confirmation SMS") },
                    singleLine = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp)
                        .testTag("mpesa_sms_input")
                )

                if (parseError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.error), MaterialTheme.shapes.small)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = parseError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }

                if (parsed != null) {
                    if (duplicateMatch != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.error), MaterialTheme.shapes.small)
                                .padding(10.dp)
                                .testTag("mpesa_sms_duplicate_banner")
                        ) {
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = "Duplicate receipt warning",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Duplicate receipt ${parsed.receiptCode} skipped: already recorded as '${duplicateMatch.description}' (${
                                        LocaleFormatter.formatMoney(
                                            duplicateMatch.amount,
                                            duplicateMatch.resolvedCurrency,
                                            localeTag = duplicateMatch.resolvedLocaleTag
                                        )
                                    }).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    // Parsed extraction preview card
                    val previewShape = MaterialTheme.shapes.medium
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(previewShape)
                            .background(glass.glassSurface)
                            .border(BorderStroke(1.dp, glass.glassRimBorder), previewShape)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                StatusBadge(
                                    text = parsed.receiptCode,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            StatusBadge(
                                text = parsed.detectedIntentLabel,
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(
                                    text = if (combineFeeWithMain && parsed.transactionCost > 0.0) {
                                        "Combined Total"
                                    } else {
                                        "Extracted Amount"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val shownAmount = if (combineFeeWithMain && parsed.transactionCost > 0.0) {
                                    parsed.amount + parsed.transactionCost
                                } else {
                                    parsed.amount
                                }
                                MoneyAmountText(
                                    formatted = LocaleFormatter.formatMoney(shownAmount, currencyCode, localeTag = localeTag),
                                    isTitle = true,
                                    color = if (selectedTxType == TransactionType.INCOME) glass.positive else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = LocaleFormatter.formatDateTime(
                                        epochMillis = parsed.timestampMillis,
                                        datePattern = datePattern,
                                        timezoneId = timezoneId,
                                        localeTag = localeTag
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (parsed.mpesaBalanceAfter != null) {
                                    Text(
                                        text = "M-PESA Bal: ${LocaleFormatter.formatCompactMoney(parsed.mpesaBalanceAfter, currencyCode)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (parsed.transactionCost >= 0.01) {
                            GlassChromeDivider()
                            Text(
                                text = "Extracted Fee: ${LocaleFormatter.formatMoney(parsed.transactionCost, currencyCode, localeTag = localeTag)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = glass.crimsonAccent
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassFilterChip(
                                    selected = !combineFeeWithMain,
                                    onClick = { combineFeeWithMain = false },
                                    label = { Text("Separate Fee", maxLines = 1) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("mpesa_fee_separate_chip")
                                )
                                GlassFilterChip(
                                    selected = combineFeeWithMain,
                                    onClick = { combineFeeWithMain = true },
                                    label = { Text("Combine Total", maxLines = 1) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("mpesa_fee_combine_chip")
                                )
                            }
                            Text(
                                text = if (!combineFeeWithMain) {
                                    "Logs 2 rows: main entry + separate 'Transaction Fees' (${parsed.receiptCode}-FEE)"
                                } else {
                                    "Logs 1 combined entry totaling ${
                                        LocaleFormatter.formatMoney(
                                            parsed.amount + parsed.transactionCost,
                                            currencyCode,
                                            localeTag = localeTag
                                        )
                                    }"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    GlassTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Counterparty / Description") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            TransactionType.EXPENSE,
                            TransactionType.INCOME,
                            TransactionType.SAVINGS_CONTRIBUTION,
                            TransactionType.DEBT_REPAYMENT,
                            TransactionType.TRANSFER
                        ).forEach { type ->
                            GlassFilterChip(
                                selected = selectedTxType == type,
                                onClick = {
                                    selectedTxType = type
                                    selectedCategory = when (type) {
                                        TransactionType.INCOME -> if (DefaultCategories.incomeCategories.contains(selectedCategory)) selectedCategory else "Other Income"
                                        TransactionType.SAVINGS_CONTRIBUTION -> "Savings"
                                        TransactionType.DEBT_REPAYMENT -> "Debt Repayments"
                                        else -> if (allCategories.contains(selectedCategory)) selectedCategory else "Other"
                                    }
                                },
                                label = { Text(type.label, maxLines = 1) }
                            )
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth()) {
                        GlassOutlinedButton(
                            onClick = { catMenuExpanded = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Category: $selectedCategory", maxLines = 1)
                        }
                        val categoryOptions = if (selectedTxType == TransactionType.INCOME) {
                            DefaultCategories.incomeCategories
                        } else {
                            allCategories
                        }
                        GlassDropdownMenu(
                            expanded = catMenuExpanded,
                            onDismissRequest = { catMenuExpanded = false }
                        ) {
                            categoryOptions.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat) },
                                    onClick = {
                                        selectedCategory = cat
                                        catMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    GlassAccountSelector(
                        label = "Account",
                        accounts = accounts,
                        selectedAccountId = selectedAccountId,
                        currencyCode = currencyCode,
                        onSelect = { selectedAccountId = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val p = parsed ?: return@Button
                    if (duplicateMatch == null && previewTransactions.isNotEmpty() && selectedAccountId.isNotBlank()) {
                        onCommitSmsImport(p, previewTransactions, selectedAccountId)
                        onDismiss()
                    }
                },
                enabled = parsed != null && duplicateMatch == null && previewTransactions.isNotEmpty() && selectedAccountId.isNotBlank(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("mpesa_sms_commit_button")
            ) {
                Text(
                    when {
                        duplicateMatch != null -> "Duplicate Skipped"
                        previewTransactions.size > 1 -> "Add 2 Entries"
                        else -> "Add to Ledger"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}

private fun readClipboardPlainText(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    if (!cm.hasPrimaryClip()) return null
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount <= 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotBlank() }
}
