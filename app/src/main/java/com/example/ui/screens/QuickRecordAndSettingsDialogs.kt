package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.DefaultCategories
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.TransactionSource
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import com.example.ui.components.GlassAlertDialog
import com.example.ui.components.GlassDropdownMenu
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.GlassOutlinedButton
import com.example.ui.components.GlassTextField

@Composable
fun AddTransactionDialog(
    accounts: List<FinancialAccount>,
    allCategories: List<String>,
    currencyCode: String,
    localeTag: String,
    onDismiss: () -> Unit,
    onSave: (FinancialTransaction, Boolean) -> Unit
) {
    var description by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var txType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var category by remember { mutableStateOf(allCategories.firstOrNull() ?: "Food") }
    var accountId by remember { mutableStateOf(accounts.firstOrNull()?.id.orEmpty()) }
    var destAccountId by remember { mutableStateOf(accounts.getOrNull(1)?.id.orEmpty()) }
    var reference by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var recurring by remember { mutableStateOf(false) }
    var essential by remember { mutableStateOf(true) }
    var updateBalance by remember { mutableStateOf(true) }
    var catMenu by remember { mutableStateOf(false) }
    var accMenu by remember { mutableStateOf(false) }
    var destAccMenu by remember { mutableStateOf(false) }
    var attemptedSubmit by remember { mutableStateOf(false) }

    val chosenAcc = accounts.firstOrNull { it.id == accountId } ?: accounts.firstOrNull()
    val effectiveCurrency = chosenAcc?.resolvedCurrency ?: currencyCode
    val effectiveLocaleTag = chosenAcc?.resolvedLocaleTag ?: localeTag
    val parsedAmount = amountStr.replace(",", "").toDoubleOrNull() ?: 0.0
    val descInvalid = attemptedSubmit && description.isBlank()
    val amtInvalid = attemptedSubmit && parsedAmount <= 0.0

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Transaction") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (accounts.isEmpty()) {
                    Text(
                        "Create a financial account first in Money Hub -> Accounts.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(TransactionType.entries) { t ->
                        GlassFilterChip(
                            selected = txType == t,
                            onClick = {
                                txType = t
                                category = when (t) {
                                    TransactionType.INCOME -> DefaultCategories.incomeCategories.first()
                                    TransactionType.SAVINGS_CONTRIBUTION -> "Savings"
                                    TransactionType.DEBT_REPAYMENT -> "Debt Repayments"
                                    else -> allCategories.firstOrNull() ?: "Other"
                                }
                            },
                            label = { Text(t.label) }
                        )
                    }
                }
                GlassTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    isError = descInvalid,
                    supportingText = if (descInvalid) { { Text("Enter a brief description") } } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tx_description_input")
                )
                GlassTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text("Amount ($effectiveCurrency)") },
                    isError = amtInvalid,
                    supportingText = if (amtInvalid) { { Text("Enter an amount greater than 0") } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tx_amount_input")
                )

                val categoryPool = if (txType == TransactionType.INCOME) DefaultCategories.incomeCategories else allCategories
                GlassOutlinedButton(onClick = { catMenu = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Category: $category")
                }
                GlassDropdownMenu(expanded = catMenu, onDismissRequest = { catMenu = false }) {
                    categoryPool.forEach { c ->
                        DropdownMenuItem(text = { Text(c) }, onClick = { category = c; catMenu = false })
                    }
                }

                if (accounts.isNotEmpty()) {
                    val chosenAcc = accounts.firstOrNull { it.id == accountId } ?: accounts.first()
                    accountId = chosenAcc.id
                    GlassOutlinedButton(onClick = { accMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Account: ${chosenAcc.name}")
                    }
                    GlassDropdownMenu(expanded = accMenu, onDismissRequest = { accMenu = false }) {
                        accounts.forEach { a ->
                            DropdownMenuItem(text = { Text(a.name) }, onClick = { accountId = a.id; accMenu = false })
                        }
                    }

                    if (txType == TransactionType.TRANSFER || txType == TransactionType.SAVINGS_CONTRIBUTION) {
                        val destAcc = accounts.firstOrNull { it.id == destAccountId }
                        GlassOutlinedButton(onClick = { destAccMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("To Account: ${destAcc?.name ?: "Optional"}")
                        }
                        GlassDropdownMenu(expanded = destAccMenu, onDismissRequest = { destAccMenu = false }) {
                            accounts.filter { it.id != accountId }.forEach { a ->
                                DropdownMenuItem(text = { Text(a.name) }, onClick = { destAccountId = a.id; destAccMenu = false })
                            }
                        }
                    }
                }

                GlassTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text("Reference No. (Optional, e.g., M-PESA Code)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                GlassTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = updateBalance, onCheckedChange = { updateBalance = it })
                    Text("Adjust account balance automatically", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = recurring, onCheckedChange = { recurring = it })
                    Text("Recurring item", style = MaterialTheme.typography.bodySmall)
                }
                if (txType == TransactionType.EXPENSE) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = essential, onCheckedChange = { essential = it })
                        Text("Essential expense", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = accounts.isNotEmpty(),
                onClick = {
                    attemptedSubmit = true
                    if (accounts.isNotEmpty() && description.isNotBlank() && parsedAmount > 0.0) {
                        onSave(
                            FinancialTransaction(
                                dateMillis = System.currentTimeMillis(),
                                description = description.trim(),
                                amount = parsedAmount,
                                currency = effectiveCurrency,
                                localeTag = effectiveLocaleTag,
                                txType = txType.name,
                                category = category,
                                accountId = accountId,
                                destinationAccountId = destAccountId.ifBlank { null },
                                referenceNumber = reference.trim().ifBlank { null },
                                source = TransactionSource.MANUAL.name,
                                notes = notes.trim().ifBlank { null },
                                recurring = recurring,
                                essential = essential
                            ),
                            updateBalance
                        )
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("save_transaction_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun SettingsDialog(
    profile: UserProfile?,
    transactionCount: Int,
    onDismiss: () -> Unit,
    onSaveLocale: (String, String, String, String, Boolean) -> Unit,
    onLoadSample: () -> Unit,
    onClearSample: () -> Unit,
    onExportCsvUri: (Uri) -> Unit
) {
    var currency by remember(profile) { mutableStateOf(profile?.currencyCode ?: "KES") }
    var country by remember(profile) { mutableStateOf(profile?.countryCode ?: "KE") }
    var datePattern by remember(profile) { mutableStateOf(profile?.dateFormatPattern ?: "dd/MM/yyyy") }
    var timezone by remember(profile) { mutableStateOf(profile?.timezoneId ?: "Africa/Nairobi") }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            onExportCsvUri(uri)
        }
    }

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Workspace Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Regional Formatting", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("KES" to "KE", "UGX" to "UG", "TZS" to "TZ", "USD" to "US")) { (cur, ctr) ->
                        GlassFilterChip(
                            selected = currency == cur,
                            onClick = { currency = cur; country = ctr },
                            label = { Text(cur) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("dd/MM/yyyy", "yyyy-MM-dd").forEach { pat ->
                        GlassFilterChip(
                            selected = datePattern == pat,
                            onClick = { datePattern = pat },
                            label = { Text(pat) }
                        )
                    }
                }
                GlassTextField(
                    value = timezone,
                    onValueChange = { timezone = it },
                    label = { Text("Timezone ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text("Data Backup & Export", style = MaterialTheme.typography.titleSmall)
                GlassOutlinedButton(
                    onClick = { exportLauncher.launch("pesalens_ledger.csv") },
                    enabled = transactionCount > 0,
                    modifier = Modifier.fillMaxWidth().testTag("settings_export_csv_button")
                ) {
                    Text(
                        if (transactionCount > 0) "Export Ledger CSV ($transactionCount entries)"
                        else "No Transactions to Export"
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text("Sample Kenyan Workspace", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassOutlinedButton(onClick = { onLoadSample(); onDismiss() }, modifier = Modifier.weight(1f)) {
                        Text("Load Sample")
                    }
                    GlassOutlinedButton(onClick = { onClearSample(); onDismiss() }, modifier = Modifier.weight(1f)) {
                        Text("Clear Sample")
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Storage Mode: Local Room SQLite (SMS & ledger stay on-device; AI Coach uses free Gemini tier)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveLocale(currency, country, timezone, datePattern, true)
                    onDismiss()
                }
            ) {
                Text("Save Preferences")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
