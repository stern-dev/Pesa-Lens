package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BudgetPeriod
import com.example.data.model.BudgetPlan
import com.example.data.model.ContributionFrequency
import com.example.data.model.DebtAccount
import com.example.data.model.DebtType
import com.example.data.model.FinancialAccount
import com.example.data.model.GoalType
import com.example.data.model.InterestMethod
import com.example.data.model.ObligationFrequency
import com.example.data.model.ObligationType
import com.example.data.model.SavingsGoal
import com.example.data.model.UpcomingObligation
import com.example.domain.engine.DebtAndForecastEngine
import com.example.domain.engine.LocaleFormatter
import com.example.domain.engine.RecurringBillPreset
import com.example.ui.components.AuditHistorySection
import com.example.ui.components.CurrencyLocaleSelectorRow
import com.example.ui.components.GlassAccountSelector
import com.example.ui.components.GlassAlertDialog
import com.example.ui.components.GlassDropdownMenu
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.GlassOutlinedButton
import com.example.ui.components.GlassTextField

@Composable
fun BudgetEditorDialog(
    existing: BudgetPlan?,
    existingBudgets: List<BudgetPlan>,
    allCategories: List<String>,
    currencyCode: String,
    localeTag: String,
    datePattern: String,
    timezoneId: String,
    onDismiss: () -> Unit,
    onSave: (BudgetPlan, String?) -> Unit
) {
    var category by remember(existing) { mutableStateOf(existing?.category ?: allCategories.firstOrNull() ?: "Food") }
    var limit by remember(existing) { mutableStateOf(existing?.limitAmount?.toInt()?.toString().orEmpty()) }
    var period by remember(existing) { mutableStateOf(existing?.resolvedPeriod ?: BudgetPeriod.MONTHLY) }
    var currency by remember(existing) { mutableStateOf(existing?.resolvedCurrency ?: currencyCode) }
    var selectedLocaleTag by remember(existing) { mutableStateOf(existing?.resolvedLocaleTag ?: localeTag) }
    var thresholdStr by remember(existing) { mutableStateOf((existing?.alertThresholdPct ?: 80).toString()) }
    var essential by remember(existing) { mutableStateOf(existing?.essential ?: true) }
    var catMenu by remember { mutableStateOf(false) }
    var attempted by remember { mutableStateOf(false) }

    val matchingExisting = existing ?: existingBudgets.firstOrNull {
        it.category.equals(category, ignoreCase = true)
    }
    val auditSource = existing ?: matchingExisting
    val amt = limit.replace(",", "").toDoubleOrNull() ?: 0.0
    val amtInvalid = attempted && amt <= 0.0
    val threshold = thresholdStr.toIntOrNull()?.coerceIn(10, 100) ?: 80

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    existing != null -> "Edit ${existing.category} Budget"
                    matchingExisting != null -> "Update Existing ${matchingExisting.category} Budget"
                    else -> "Create Category Budget"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassOutlinedButton(onClick = { catMenu = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Category: $category")
                }
                GlassDropdownMenu(expanded = catMenu, onDismissRequest = { catMenu = false }) {
                    allCategories.forEach { c ->
                        DropdownMenuItem(text = { Text(c) }, onClick = { category = c; catMenu = false })
                    }
                }
                if (existing == null && matchingExisting != null) {
                    Text(
                        "A budget already exists for $category — saving will update its limit and settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                CurrencyLocaleSelectorRow(
                    selectedCurrency = currency,
                    selectedLocaleTag = selectedLocaleTag,
                    onSelect = { cur, tag ->
                        currency = cur
                        selectedLocaleTag = tag
                    }
                )
                GlassTextField(
                    value = limit,
                    onValueChange = { limit = it },
                    label = { Text("${period.label} Limit ($currency)") },
                    isError = amtInvalid,
                    supportingText = if (amtInvalid) { { Text("Enter a limit greater than 0") } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(BudgetPeriod.entries) { p ->
                        GlassFilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.label) })
                    }
                }
                GlassTextField(
                    value = thresholdStr,
                    onValueChange = { thresholdStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Alert Threshold (%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = essential, onCheckedChange = { essential = it })
                    Text("Essential expense (used in Emergency Runway)")
                }
                if (auditSource != null) {
                    AuditHistorySection(
                        revision = auditSource.revision,
                        lastModifiedAction = auditSource.resolvedLastAction,
                        lastModifiedSummary = auditSource.lastModifiedSummary,
                        auditTrail = auditSource.auditTrail,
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
                    if (amt > 0.0) {
                        val targetId = existing?.id ?: matchingExisting?.id
                        val base = existing ?: matchingExisting ?: BudgetPlan()
                        onSave(
                            base.copy(
                                id = targetId.orEmpty(),
                                category = category,
                                limitAmount = amt,
                                currency = currency,
                                localeTag = selectedLocaleTag,
                                periodType = period.name,
                                alertThresholdPct = threshold,
                                essential = essential
                            ),
                            targetId
                        )
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("budget_save_button")
            ) { Text(if (matchingExisting != null) "Update" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun GoalEditorDialog(
    existing: SavingsGoal?,
    prefillGoal: SavingsGoal? = null,
    currencyCode: String,
    datePattern: String,
    timezoneId: String,
    onDismiss: () -> Unit,
    onSave: (SavingsGoal) -> Unit
) {
    val seed = existing ?: prefillGoal
    val defaultTargetMillis = seed?.targetDateMillis ?: (System.currentTimeMillis() + 180L * 86_400_000L)
    var title by remember(existing, prefillGoal) { mutableStateOf(seed?.title.orEmpty()) }
    var target by remember(existing, prefillGoal) { mutableStateOf(seed?.targetAmount?.takeIf { it > 0.0 }?.toLong()?.toString().orEmpty()) }
    var current by remember(existing, prefillGoal) { mutableStateOf((seed?.currentAmount ?: 0.0).toLong().toString()) }
    var planned by remember(existing, prefillGoal) { mutableStateOf((seed?.plannedContribution ?: 5000.0).toLong().toString()) }
    var freq by remember(existing, prefillGoal) { mutableStateOf(seed?.resolvedFrequency ?: ContributionFrequency.MONTHLY) }
    var goalType by remember(existing, prefillGoal) { mutableStateOf(seed?.resolvedType ?: GoalType.EMERGENCY_FUND) }
    var targetDateText by remember(existing, prefillGoal) {
        mutableStateOf(LocaleFormatter.formatDate(defaultTargetMillis, datePattern, timezoneId))
    }
    var attempted by remember { mutableStateOf(false) }

    val t = target.replace(",", "").toDoubleOrNull() ?: 0.0
    val c = (current.replace(",", "").toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    val p = (planned.replace(",", "").toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    val parsedDate = LocaleFormatter.parseDateInputMillis(targetDateText, datePattern, timezoneId)

    val titleInvalid = attempted && title.isBlank()
    val targetInvalid = attempted && t <= 0.0
    val dateInvalid = attempted && parsedDate == null

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Create Savings Goal" else "Edit ${existing.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Goal Title") },
                    isError = titleInvalid,
                    supportingText = if (titleInvalid) { { Text("Goal title is required") } } else null,
                    modifier = Modifier.fillMaxWidth()
                )
                GlassTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = { Text("Target Amount ($currencyCode)") },
                    isError = targetInvalid,
                    supportingText = if (targetInvalid) { { Text("Enter a target greater than 0") } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                GlassTextField(
                    value = current,
                    onValueChange = { current = it },
                    label = { Text("Current Saved ($currencyCode)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                GlassTextField(
                    value = planned,
                    onValueChange = { planned = it },
                    label = { Text("Planned ${freq.label} Contribution") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                GlassTextField(
                    value = targetDateText,
                    onValueChange = { targetDateText = it },
                    label = { Text("Target Date ($datePattern)") },
                    isError = dateInvalid,
                    supportingText = if (dateInvalid) { { Text("Use format $datePattern") } } else null,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ContributionFrequency.entries) { cf ->
                        GlassFilterChip(selected = freq == cf, onClick = { freq = cf }, label = { Text(cf.label) })
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(GoalType.entries) { gt ->
                        GlassFilterChip(selected = goalType == gt, onClick = { goalType = gt }, label = { Text(gt.label) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                attempted = true
                if (title.isNotBlank() && t > 0.0 && parsedDate != null) {
                    onSave(
                        (existing ?: SavingsGoal()).copy(
                            title = title.trim(),
                            goalType = goalType.name,
                            targetAmount = t,
                            currentAmount = c,
                            targetDateMillis = parsedDate,
                            frequency = freq.name,
                            plannedContribution = p,
                            emergencyFund = goalType == GoalType.EMERGENCY_FUND
                        )
                    )
                    onDismiss()
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ContributeGoalDialog(
    goal: SavingsGoal,
    accounts: List<FinancialAccount>,
    currencyCode: String,
    availableGoals: List<SavingsGoal> = emptyList(),
    onSelectGoal: ((SavingsGoal) -> Unit)? = null,
    onDismiss: () -> Unit,
    onContribute: (SavingsGoal, Double, String, String?) -> Unit
) {
    val liquidDefault = accounts.firstOrNull { it.includeInAvailableCash }?.id ?: accounts.firstOrNull()?.id.orEmpty()
    val savingsDestDefault = accounts.firstOrNull { !it.includeInAvailableCash && it.id != liquidDefault }?.id.orEmpty()

    var amtStr by remember(goal) {
        mutableStateOf(if (goal.plannedContribution > 0.0) goal.plannedContribution.toInt().toString() else "")
    }
    var sourceAccId by remember(accounts) { mutableStateOf(liquidDefault) }
    var destAccId by remember(accounts) { mutableStateOf(savingsDestDefault) }
    var linkDest by remember(accounts) { mutableStateOf(savingsDestDefault.isNotBlank()) }
    var attempted by remember { mutableStateOf(false) }

    val amt = amtStr.replace(",", "").toDoubleOrNull() ?: 0.0
    val amtInvalid = attempted && amt <= 0.0

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Top Up ${goal.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (availableGoals.size > 1 && onSelectGoal != null) {
                    Text(
                        text = "Select Goal",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableGoals.forEach { candidate ->
                            GlassFilterChip(
                                selected = candidate.id == goal.id,
                                onClick = { onSelectGoal(candidate) },
                                label = { Text(candidate.title, maxLines = 1) }
                            )
                        }
                    }
                }
                GlassTextField(
                    value = amtStr,
                    onValueChange = { amtStr = it },
                    label = { Text("Contribution Amount ($currencyCode)") },
                    isError = amtInvalid,
                    supportingText = if (amtInvalid) { { Text("Enter an amount greater than 0") } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                GlassAccountSelector(
                    label = "From Account",
                    accounts = accounts,
                    selectedAccountId = sourceAccId,
                    currencyCode = currencyCode,
                    onSelect = { sourceAccId = it }
                )
                val destChoices = accounts.filter { it.id != sourceAccId }
                if (destChoices.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = linkDest, onCheckedChange = { linkDest = it })
                        Text("Credit destination savings account too", style = MaterialTheme.typography.bodySmall)
                    }
                    if (linkDest) {
                        GlassAccountSelector(
                            label = "To Account",
                            accounts = destChoices,
                            selectedAccountId = destAccId.ifBlank { destChoices.first().id },
                            currencyCode = currencyCode,
                            onSelect = { destAccId = it }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = accounts.isNotEmpty(),
                onClick = {
                    attempted = true
                    if (accounts.isNotEmpty() && amt > 0.0 && sourceAccId.isNotBlank()) {
                        val validDest = if (linkDest) destAccId.ifBlank { accounts.firstOrNull { it.id != sourceAccId }?.id } else null
                        onContribute(goal, amt, sourceAccId, validDest)
                        onDismiss()
                    }
                }
            ) { Text("Top Up & Sync") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ObligationEditorDialog(
    existing: UpcomingObligation?,
    preset: RecurringBillPreset? = null,
    accounts: List<FinancialAccount>,
    currencyCode: String,
    datePattern: String,
    timezoneId: String,
    onDismiss: () -> Unit,
    onSave: (UpcomingObligation) -> Unit,
    onSaveAndAddToCalendar: ((UpcomingObligation) -> Unit)? = null
) {
    val defaultDue = existing?.dueDateMillis ?: (System.currentTimeMillis() + 7L * 86_400_000L)
    var title by remember(existing, preset) {
        mutableStateOf(existing?.title ?: preset?.title.orEmpty())
    }
    var amount by remember(existing, preset) {
        mutableStateOf(
            existing?.amount?.toInt()?.toString()
                ?: preset?.defaultAmount?.toInt()?.toString()
                ?: ""
        )
    }
    var type by remember(existing, preset) {
        mutableStateOf(existing?.resolvedType ?: preset?.obligationType ?: ObligationType.RENT)
    }
    var freq by remember(existing, preset) {
        mutableStateOf(existing?.resolvedFrequency ?: preset?.frequency ?: ObligationFrequency.MONTHLY)
    }
    var dueDateText by remember(existing, preset) {
        mutableStateOf(LocaleFormatter.formatDate(defaultDue, datePattern, timezoneId))
    }
    var payeeReference by remember(existing, preset) {
        mutableStateOf(existing?.payeeReference ?: preset?.payeeReference.orEmpty())
    }
    var essential by remember(existing, preset) {
        mutableStateOf(existing?.essential ?: preset?.essential ?: true)
    }
    var reminderEnabled by remember(existing, preset) {
        mutableStateOf(existing?.reminderEnabled ?: true)
    }
    var reminderDaysBefore by remember(existing, preset) {
        mutableIntStateOf(existing?.reminderDaysBefore ?: preset?.reminderDaysBefore ?: 3)
    }
    var reminderHour by remember(existing, preset) {
        mutableIntStateOf(existing?.reminderHour ?: 9)
    }
    var autoAdvanceOnPay by remember(existing, preset) {
        mutableStateOf(existing?.autoAdvanceOnPay ?: true)
    }
    var accId by remember(existing, accounts) {
        mutableStateOf(existing?.accountId?.ifBlank { null } ?: accounts.firstOrNull()?.id.orEmpty())
    }
    var attempted by remember { mutableStateOf(false) }

    val amt = amount.replace(",", "").toDoubleOrNull() ?: 0.0
    val parsedDue = LocaleFormatter.parseDateInputMillis(dueDateText, datePattern, timezoneId)
    val titleInvalid = attempted && title.isBlank()
    val amtInvalid = attempted && amt <= 0.0
    val dateInvalid = attempted && parsedDue == null

    fun buildModel(calendarStamp: Long? = existing?.calendarAddedAtMillis): UpcomingObligation? {
        if (title.isBlank() || amt <= 0.0 || parsedDue == null) return null
        val cycleChanged = existing != null && (existing.dueDateMillis != parsedDue || !reminderEnabled)
        return (existing ?: UpcomingObligation()).copy(
            title = title.trim(),
            obligationType = type.name,
            amount = amt,
            dueDateMillis = parsedDue,
            frequency = freq.name,
            essential = essential,
            accountId = accId,
            payeeReference = payeeReference.trim(),
            reminderEnabled = reminderEnabled,
            reminderDaysBefore = reminderDaysBefore,
            reminderHour = reminderHour,
            autoAdvanceOnPay = autoAdvanceOnPay,
            calendarAddedAtMillis = calendarStamp,
            lastNotifiedDueMillis = if (cycleChanged) null else existing?.lastNotifiedDueMillis
        )
    }

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    existing != null -> "Edit ${existing.title}"
                    preset != null -> "New ${preset.label} Bill"
                    else -> "Schedule Recurring Bill"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Bill Title (e.g., Rent, KPLC, Zuku)") },
                    isError = titleInvalid,
                    supportingText = if (titleInvalid) { { Text("Title is required") } } else null,
                    modifier = Modifier.fillMaxWidth().testTag("bill_title_input")
                )
                GlassTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Amount ($currencyCode)") },
                    isError = amtInvalid,
                    supportingText = if (amtInvalid) { { Text("Enter an amount greater than 0") } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("bill_amount_input")
                )
                GlassTextField(
                    value = dueDateText,
                    onValueChange = { dueDateText = it },
                    label = { Text("Due Date ($datePattern)") },
                    isError = dateInvalid,
                    supportingText = if (dateInvalid) { { Text("Use format $datePattern") } } else null,
                    modifier = Modifier.fillMaxWidth().testTag("bill_due_date_input")
                )
                GlassTextField(
                    value = payeeReference,
                    onValueChange = { payeeReference = it },
                    label = { Text("Paybill / Till / Account Ref (optional)") },
                    modifier = Modifier.fillMaxWidth().testTag("bill_payee_ref_input")
                )
                if (accounts.isNotEmpty()) {
                    GlassAccountSelector(
                        label = "Default Pay Account",
                        accounts = accounts,
                        selectedAccountId = accId,
                        currencyCode = currencyCode,
                        onSelect = { accId = it }
                    )
                }
                Text("Category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ObligationType.entries) { ot ->
                        GlassFilterChip(
                            selected = type == ot,
                            onClick = {
                                type = ot
                                if (existing == null && preset == null) essential = ot != ObligationType.SUBSCRIPTION
                            },
                            label = { Text(ot.label) }
                        )
                    }
                }
                Text("Recurrence Cycle", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ObligationFrequency.entries) { fr ->
                        GlassFilterChip(selected = freq == fr, onClick = { freq = fr }, label = { Text(fr.label) })
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Automated Local Reminder", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Offline notification before due date",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { reminderEnabled = it },
                        modifier = Modifier.testTag("bill_reminder_switch")
                    )
                }
                if (reminderEnabled) {
                    Text("Notify Before Due Date", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(0 to "Same day", 1 to "1 day", 3 to "3 days", 7 to "7 days")) { (days, lbl) ->
                            GlassFilterChip(
                                selected = reminderDaysBefore == days,
                                onClick = { reminderDaysBefore = days },
                                label = { Text(lbl) },
                                modifier = Modifier.testTag("bill_lead_days_$days")
                            )
                        }
                    }
                    Text("Preferred Alert Time", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(8 to "08:00 AM", 9 to "09:00 AM", 18 to "06:00 PM")) { (hr, lbl) ->
                            GlassFilterChip(
                                selected = reminderHour == hr,
                                onClick = { reminderHour = hr },
                                label = { Text(lbl) }
                            )
                        }
                    }
                }
                if (freq != ObligationFrequency.ONE_TIME) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-advance on Pay", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Roll forward to next ${freq.label.lowercase()} due date",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoAdvanceOnPay,
                            onCheckedChange = { autoAdvanceOnPay = it },
                            modifier = Modifier.testTag("bill_auto_advance_switch")
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = essential, onCheckedChange = { essential = it })
                    Text("Essential bill (counted in Emergency Runway)")
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onSaveAndAddToCalendar != null) {
                    TextButton(
                        onClick = {
                            attempted = true
                            buildModel(System.currentTimeMillis())?.let { model ->
                                onSaveAndAddToCalendar(model)
                                onDismiss()
                            }
                        },
                        modifier = Modifier.testTag("bill_save_calendar_button")
                    ) {
                        Text("Save & Calendar")
                    }
                }
                Button(
                    onClick = {
                        attempted = true
                        buildModel()?.let { model ->
                            onSave(model)
                            onDismiss()
                        }
                    },
                    modifier = Modifier.testTag("bill_save_button")
                ) {
                    Text("Save")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun SettleObligationDialog(
    obligation: UpcomingObligation,
    accounts: List<FinancialAccount>,
    currencyCode: String,
    datePattern: String,
    timezoneId: String,
    onDismiss: () -> Unit,
    onSettle: (UpcomingObligation, String, Double) -> Unit
) {
    val defaultAcc = obligation.accountId.takeIf { id -> accounts.any { it.id == id } }
        ?: accounts.firstOrNull { it.includeInAvailableCash }?.id
        ?: accounts.firstOrNull()?.id.orEmpty()

    var accountId by remember(obligation, accounts) { mutableStateOf(defaultAcc) }
    var amountStr by remember(obligation) { mutableStateOf(obligation.amount.toInt().toString()) }
    var attempted by remember { mutableStateOf(false) }

    val amt = amountStr.replace(",", "").toDoubleOrNull() ?: 0.0
    val amtInvalid = attempted && amt <= 0.0
    val willAdvance = obligation.resolvedFrequency != ObligationFrequency.ONE_TIME && obligation.autoAdvanceOnPay
    val nextDue = if (willAdvance) {
        LocaleFormatter.formatDate(
            LocaleFormatter.advanceDueDateMillis(obligation.dueDateMillis, obligation.resolvedFrequency, timezoneId),
            datePattern,
            timezoneId
        )
    } else null

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pay ${obligation.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (willAdvance) {
                        "Settling deducts the payment from your account, logs a ledger entry, rolls the due date forward to $nextDue, and schedules your next reminder."
                    } else {
                        "Settling deducts the payment from your account, logs a ledger entry, and marks this bill Paid."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (obligation.payeeReference.isNotBlank()) {
                    Text(
                        text = "Reference: ${obligation.payeeReference}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                GlassTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text("Payment Amount ($currencyCode)") },
                    isError = amtInvalid,
                    supportingText = if (amtInvalid) { { Text("Enter an amount greater than 0") } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                GlassAccountSelector(
                    label = "Pay From",
                    accounts = accounts,
                    selectedAccountId = accountId,
                    currencyCode = currencyCode,
                    onSelect = { accountId = it }
                )
            }
        },
        confirmButton = {
            Button(
                enabled = accounts.isNotEmpty(),
                onClick = {
                    attempted = true
                    if (accounts.isNotEmpty() && amt > 0.0 && accountId.isNotBlank()) {
                        onSettle(obligation, accountId, amt)
                        onDismiss()
                    }
                }
            ) { Text("Pay & Sync") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun DebtEditorDialog(
    existing: DebtAccount?,
    currencyCode: String,
    localeTag: String,
    datePattern: String,
    timezoneId: String,
    onDismiss: () -> Unit,
    onSave: (DebtAccount) -> Unit
) {
    var lender by remember(existing) { mutableStateOf(existing?.lender.orEmpty()) }
    var principal by remember(existing) {
        mutableStateOf(existing?.outstandingPrincipal?.toInt()?.toString().orEmpty())
    }
    var currency by remember(existing) { mutableStateOf(existing?.resolvedCurrency ?: currencyCode) }
    var selectedLocaleTag by remember(existing) { mutableStateOf(existing?.resolvedLocaleTag ?: localeTag) }
    var rate by remember(existing) { mutableStateOf((existing?.annualInterestRate ?: 14.0).toString()) }
    var months by remember(existing) { mutableStateOf((existing?.durationMonths ?: 12).toString()) }
    var payment by remember(existing) {
        mutableStateOf(existing?.repaymentAmount?.takeIf { it > 0 }?.toInt()?.toString().orEmpty())
    }
    var debtType by remember(existing) { mutableStateOf(existing?.resolvedType ?: DebtType.MOBILE) }
    var method by remember(existing) { mutableStateOf(existing?.resolvedMethod ?: InterestMethod.REDUCING_BALANCE) }
    var verified by remember(existing) { mutableStateOf(existing?.verifiedTerms ?: false) }
    var attempted by remember { mutableStateOf(false) }

    val p = principal.replace(",", "").toDoubleOrNull() ?: 0.0
    val r = rate.toDoubleOrNull() ?: 0.0
    val dur = months.toIntOrNull()?.coerceIn(1, 480) ?: 12
    val lenderInvalid = attempted && lender.isBlank()
    val principalInvalid = attempted && (existing == null && p <= 0.0 || p < 0.0)

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Loan / Liability" else "Edit ${existing.lender}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassTextField(
                    value = lender,
                    onValueChange = { lender = it },
                    label = { Text("Lender") },
                    isError = lenderInvalid,
                    supportingText = if (lenderInvalid) { { Text("Lender name is required") } } else null,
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
                    value = principal,
                    onValueChange = { principal = it },
                    label = { Text(if (existing == null) "Principal / Balance ($currency)" else "Outstanding Balance ($currency)") },
                    isError = principalInvalid,
                    supportingText = if (principalInvalid) { { Text("Enter a valid principal amount") } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                GlassTextField(
                    value = rate,
                    onValueChange = { rate = it },
                    label = { Text("Annual Interest Rate (%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                GlassTextField(
                    value = months,
                    onValueChange = { months = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Duration (Months)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                GlassTextField(
                    value = payment,
                    onValueChange = { payment = it },
                    label = { Text("Monthly Payment ($currency, auto if blank)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DebtType.entries) { dt ->
                        GlassFilterChip(selected = debtType == dt, onClick = { debtType = dt }, label = { Text(dt.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    InterestMethod.entries.forEach { m ->
                        GlassFilterChip(selected = method == m, onClick = { method = m }, label = { Text(m.label) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = verified, onCheckedChange = { verified = it })
                    Text("Verified against official lender schedule")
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
                    val validP = if (existing == null) p > 0.0 else p >= 0.0
                    if (lender.isNotBlank() && validP) {
                        val pay = payment.replace(",", "").toDoubleOrNull()
                            ?: DebtAndForecastEngine.calculateLoanSummary(p, r, dur, 0.0, method).monthlyPayment
                        val model = (existing ?: DebtAccount()).copy(
                            lender = lender.trim(),
                            debtType = debtType.name,
                            originalPrincipal = existing?.originalPrincipal ?: p,
                            outstandingPrincipal = p,
                            currency = currency,
                            localeTag = selectedLocaleTag,
                            annualInterestRate = r.coerceIn(0.0, 500.0),
                            interestMethod = method.name,
                            repaymentAmount = pay,
                            durationMonths = dur,
                            verifiedTerms = verified
                        )
                        onSave(model)
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("debt_save_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun RecordDebtPaymentDialog(
    debt: DebtAccount,
    accounts: List<FinancialAccount>,
    currencyCode: String,
    onDismiss: () -> Unit,
    onPay: (DebtAccount, Double, String) -> Unit
) {
    val defaultAcc = accounts.firstOrNull { it.includeInAvailableCash }?.id ?: accounts.firstOrNull()?.id.orEmpty()
    var amtStr by remember(debt) {
        mutableStateOf(debt.repaymentAmount.coerceAtMost(debt.outstandingPrincipal).toInt().coerceAtLeast(1).toString())
    }
    var accountId by remember(accounts) { mutableStateOf(defaultAcc) }
    var attempted by remember { mutableStateOf(false) }

    val pay = amtStr.replace(",", "").toDoubleOrNull() ?: 0.0
    val invalid = attempted && pay <= 0.0

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Repay ${debt.lender}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Outstanding: ${LocaleFormatter.formatMoney(debt.outstandingPrincipal, currencyCode)}. Payment deducts from your chosen account and logs a Debt Repayment entry.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                GlassTextField(
                    value = amtStr,
                    onValueChange = { amtStr = it },
                    label = { Text("Repayment Amount ($currencyCode)") },
                    isError = invalid,
                    supportingText = if (invalid) { { Text("Enter an amount greater than 0") } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                GlassAccountSelector(
                    label = "Pay From",
                    accounts = accounts,
                    selectedAccountId = accountId,
                    currencyCode = currencyCode,
                    onSelect = { accountId = it }
                )
            }
        },
        confirmButton = {
            Button(
                enabled = accounts.isNotEmpty(),
                onClick = {
                    attempted = true
                    if (accounts.isNotEmpty() && pay > 0.0 && accountId.isNotBlank()) {
                        onPay(debt, pay, accountId)
                        onDismiss()
                    }
                }
            ) { Text("Pay & Sync") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
