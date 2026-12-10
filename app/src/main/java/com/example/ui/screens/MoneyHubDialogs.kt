package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import com.example.data.model.AccountType
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.IncomeCategory
import com.example.data.model.IncomeSource
import com.example.data.model.PayFrequency
import com.example.ui.components.AuditHistorySection
import com.example.ui.components.CurrencyLocaleSelectorRow
import com.example.ui.components.GlassAlertDialog
import com.example.ui.components.GlassDropdownMenu
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.GlassOutlinedButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.StatusBadge

@Composable
fun EditTransactionDialog(
    tx: FinancialTransaction,
    allCategories: List<String>,
    datePattern: String,
    timezoneId: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String?, Boolean, Boolean) -> Unit
) {
    var desc by remember(tx) { mutableStateOf(tx.description) }
    var category by remember(tx) { mutableStateOf(tx.category) }
    var notes by remember(tx) { mutableStateOf(tx.notes.orEmpty()) }
    var recurring by remember(tx) { mutableStateOf(tx.recurring) }
    var essential by remember(tx) { mutableStateOf(tx.essential) }
    var catExpanded by remember { mutableStateOf(false) }
    var attempted by remember { mutableStateOf(false) }

    val descInvalid = attempted && desc.isBlank()

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Transaction") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description") },
                    isError = descInvalid,
                    supportingText = if (descInvalid) { { Text("Description is required") } } else null,
                    modifier = Modifier.fillMaxWidth()
                )
                GlassOutlinedButton(onClick = { catExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Category: $category")
                }
                GlassDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                    allCategories.forEach { c ->
                        DropdownMenuItem(text = { Text(c) }, onClick = { category = c; catExpanded = false })
                    }
                }
                GlassTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = recurring, onCheckedChange = { recurring = it })
                    Text("Recurring transaction")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = essential, onCheckedChange = { essential = it })
                    Text("Essential expense")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusBadge(
                        text = "${tx.resolvedCurrency} • ${tx.resolvedLocaleTag}",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                AuditHistorySection(
                    revision = tx.revision,
                    lastModifiedAction = tx.resolvedLastAction,
                    lastModifiedSummary = tx.lastModifiedSummary,
                    auditTrail = tx.auditTrail,
                    datePattern = datePattern,
                    timezoneId = timezoneId,
                    localeTag = tx.resolvedLocaleTag
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    attempted = true
                    if (desc.isNotBlank() && tx.id.isNotBlank()) {
                        onSave(tx.id, desc.trim(), category, notes.trim().ifBlank { null }, recurring, essential)
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("edit_transaction_save_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun AccountEditorDialog(
    existing: FinancialAccount?,
    currencyCode: String,
    localeTag: String,
    datePattern: String,
    timezoneId: String,
    onDismiss: () -> Unit,
    onSave: (FinancialAccount) -> Unit
) {
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var institution by remember(existing) { mutableStateOf(existing?.institution.orEmpty()) }
    var balance by remember(existing) { mutableStateOf(existing?.balance?.toString().orEmpty()) }
    var currency by remember(existing) { mutableStateOf(existing?.resolvedCurrency ?: currencyCode) }
    var selectedLocaleTag by remember(existing) { mutableStateOf(existing?.resolvedLocaleTag ?: localeTag) }
    var type by remember(existing) { mutableStateOf(existing?.resolvedType ?: AccountType.MPESA) }
    var includeCash by remember(existing) { mutableStateOf(existing?.includeInAvailableCash ?: true) }
    var attempted by remember { mutableStateOf(false) }

    val parsedBalance = if (balance.isBlank()) 0.0 else balance.replace(",", "").toDoubleOrNull()
    val nameInvalid = attempted && name.isBlank()
    val balInvalid = attempted && parsedBalance == null

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Financial Account" else "Edit ${existing.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account Name") },
                    isError = nameInvalid,
                    supportingText = if (nameInvalid) { { Text("Account name is required") } } else null,
                    modifier = Modifier.fillMaxWidth()
                )
                GlassTextField(
                    value = institution,
                    onValueChange = { institution = it },
                    label = { Text("Institution (e.g., Safaricom, Equity)") },
                    modifier = Modifier.fillMaxWidth()
                )
                CurrencyLocaleSelectorRow(
                    selectedCurrency = currency,
                    selectedLocaleTag = selectedLocaleTag,
                    onSelect = { cur, tag ->
                        currency = cur
                        selectedLocaleTag = tag
                    }
                )
                GlassTextField(
                    value = balance,
                    onValueChange = { balance = it },
                    label = { Text("Balance ($currency)") },
                    isError = balInvalid,
                    supportingText = if (balInvalid) { { Text("Enter a valid numeric balance") } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AccountType.entries) { t ->
                        GlassFilterChip(
                            selected = type == t,
                            onClick = {
                                type = t
                                if (existing == null) {
                                    includeCash = t != AccountType.SACCO_MMF && t != AccountType.CREDIT
                                }
                            },
                            label = { Text(t.label) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = includeCash, onCheckedChange = { includeCash = it })
                    Text("Count in Available Liquid Cash")
                }
                if (existing != null) {
                    AuditHistorySection(
                        revision = existing.revision,
                        lastModifiedAction = existing.resolvedLastAction,
                        lastModifiedSummary = existing.lastModifiedSummary,
                        auditTrail = existing.auditTrail,
                        datePattern = datePattern,
                        timezoneId = timezoneId,
                        localeTag = selectedLocaleTag
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    attempted = true
                    if (name.isNotBlank() && parsedBalance != null) {
                        val model = (existing ?: FinancialAccount()).copy(
                            name = name.trim(),
                            accountType = type.name,
                            institution = institution.trim(),
                            balance = parsedBalance,
                            currency = currency,
                            localeTag = selectedLocaleTag,
                            includeInAvailableCash = includeCash
                        )
                        onSave(model)
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("account_save_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ReconcileAccountDialog(
    acc: FinancialAccount,
    currencyCode: String,
    onDismiss: () -> Unit,
    onSave: (String, Double) -> Unit
) {
    var newBal by remember(acc) { mutableStateOf(acc.balance.toString()) }
    var attempted by remember { mutableStateOf(false) }
    val parsed = newBal.replace(",", "").toDoubleOrNull()
    val invalid = attempted && parsed == null

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reconcile ${acc.name}") },
        text = {
            GlassTextField(
                value = newBal,
                onValueChange = { newBal = it },
                label = { Text("Verified Actual Balance ($currencyCode)") },
                isError = invalid,
                supportingText = if (invalid) { { Text("Enter a valid numeric balance") } } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = {
                attempted = true
                if (parsed != null) {
                    onSave(acc.id, parsed)
                    onDismiss()
                }
            }) { Text("Update Balance") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun IncomeSourceEditorDialog(
    existing: IncomeSource?,
    currencyCode: String,
    onDismiss: () -> Unit,
    onSave: (IncomeSource) -> Unit
) {
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var amount by remember(existing) { mutableStateOf(existing?.expectedAmount?.toString().orEmpty()) }
    var cat by remember(existing) { mutableStateOf(existing?.resolvedCategory ?: IncomeCategory.EMPLOYMENT) }
    var freq by remember(existing) { mutableStateOf(existing?.resolvedFrequency ?: PayFrequency.MONTHLY) }
    var active by remember(existing) { mutableStateOf(existing?.active ?: true) }
    var attempted by remember { mutableStateOf(false) }

    val amt = amount.replace(",", "").toDoubleOrNull()
    val nameInvalid = attempted && name.isBlank()
    val amtInvalid = attempted && (amt == null || amt < 0.0)

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Income Source" else "Edit ${existing.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Source Name") },
                    isError = nameInvalid,
                    supportingText = if (nameInvalid) { { Text("Enter an income source name") } } else null,
                    modifier = Modifier.fillMaxWidth()
                )
                GlassTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Expected Amount ($currencyCode)") },
                    isError = amtInvalid,
                    supportingText = if (amtInvalid) { { Text("Enter 0 or a positive amount") } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(IncomeCategory.entries) { c ->
                        GlassFilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c.label) })
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PayFrequency.entries) { f ->
                        GlassFilterChip(selected = freq == f, onClick = { freq = f }, label = { Text(f.label) })
                    }
                }
                if (existing != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Active stream (included in projections)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                attempted = true
                if (name.isNotBlank() && amt != null && amt >= 0.0) {
                    val model = (existing ?: IncomeSource()).copy(
                        name = name.trim(),
                        incomeCategory = cat.name,
                        expectedAmount = amt,
                        frequency = freq.name,
                        recurring = freq != PayFrequency.IRREGULAR,
                        active = active
                    )
                    onSave(model)
                    onDismiss()
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun AddCustomCategoryDialog(
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit
) {
    var newCat by remember { mutableStateOf("") }
    var attempted by remember { mutableStateOf(false) }
    val invalid = attempted && newCat.isBlank()

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom Category") },
        text = {
            GlassTextField(
                value = newCat,
                onValueChange = { newCat = it },
                label = { Text("Category Name") },
                isError = invalid,
                supportingText = if (invalid) { { Text("Category name cannot be empty") } } else null,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = {
                attempted = true
                if (newCat.isNotBlank()) {
                    onAdd(newCat.trim())
                    onDismiss()
                }
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
