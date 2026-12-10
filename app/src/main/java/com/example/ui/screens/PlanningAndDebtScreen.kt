package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.unit.dp
import com.example.data.model.BudgetPeriod
import com.example.data.model.BudgetPlan
import com.example.data.model.DebtAccount
import com.example.data.model.DebtStatus
import com.example.data.model.SavingsGoal
import com.example.data.model.UpcomingObligation
import com.example.domain.engine.DebtAndForecastEngine
import com.example.domain.engine.LocaleFormatter
import com.example.ui.PesaLensUiState
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EditorialCard
import com.example.ui.components.GlassChromeDivider
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.PesaLensThemeTokens

private data class PendingPlanningDelete(
    val subcollection: String,
    val docId: String,
    val label: String,
    val itemTitle: String
)

@Composable
fun PlanningAndDebtScreen(
    state: PesaLensUiState.Ready,
    onSaveBudget: (BudgetPlan, String?) -> Unit,
    onAddGoal: (SavingsGoal) -> Unit,
    onUpdateGoal: (SavingsGoal) -> Unit,
    onContributeGoal: (SavingsGoal, Double, String, String?) -> Unit,
    onAddObligation: (UpcomingObligation) -> Unit,
    onUpdateObligation: (UpcomingObligation) -> Unit,
    onSettleObligation: (UpcomingObligation, String, Double) -> Unit,
    onToggleObligationPaid: (String, Boolean) -> Unit,
    onAddDebt: (DebtAccount) -> Unit,
    onUpdateDebt: (DebtAccount) -> Unit,
    onRecordDebtPayment: (DebtAccount, Double, String) -> Unit,
    onDeleteRecord: (String, String, String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Budgets", "Goals", "Bills", "Debts")
    val cur = state.locale.currencyCode
    val accountNames = remember(state.accounts) { state.accounts.associate { it.id to it.name } }

    var showBudgetEditor by remember { mutableStateOf(false) }
    var editingBudget by remember { mutableStateOf<BudgetPlan?>(null) }
    var showGoalEditor by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var contributingGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var showObligationEditor by remember { mutableStateOf(false) }
    var editingObligation by remember { mutableStateOf<UpcomingObligation?>(null) }
    var settlingObligation by remember { mutableStateOf<UpcomingObligation?>(null) }
    var showDebtEditor by remember { mutableStateOf(false) }
    var editingDebt by remember { mutableStateOf<DebtAccount?>(null) }
    var payingDebt by remember { mutableStateOf<DebtAccount?>(null) }
    var pendingDelete by remember { mutableStateOf<PendingPlanningDelete?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = PesaLensThemeTokens.glass.glassChrome,
            contentColor = MaterialTheme.colorScheme.primary,
            divider = { GlassChromeDivider() }
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label, maxLines = 1) },
                    modifier = Modifier.testTag("planning_tab_$idx")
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
                        SectionHeader(
                            title = "Budgets",
                            subtitle = "Actual spend vs planned limit & prior period",
                            trailing = {
                                Button(
                                    onClick = {
                                        editingBudget = null
                                        showBudgetEditor = true
                                    },
                                    modifier = Modifier.testTag("add_budget_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Budget")
                                }
                            }
                        )
                    }
                    if (state.summary.budgetStatuses.isEmpty()) {
                        item {
                            EditorialCard {
                                Text(
                                    "No category budgets created yet. Tap + Budget to track weekly, monthly, or quarterly limits.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    } else {
                        items(state.summary.budgetStatuses, key = { it.budget.id }) { b ->
                            val glass = PesaLensThemeTokens.glass
                            val barColor = when {
                                b.overBudget -> glass.negative
                                b.nearThreshold -> glass.goldAccent
                                else -> glass.positive
                            }
                            val badgeBg = when {
                                b.overBudget -> MaterialTheme.colorScheme.errorContainer
                                b.nearThreshold -> MaterialTheme.colorScheme.tertiaryContainer
                                else -> MaterialTheme.colorScheme.primaryContainer
                            }
                            val badgeFg = when {
                                b.overBudget -> MaterialTheme.colorScheme.onErrorContainer
                                b.nearThreshold -> MaterialTheme.colorScheme.onTertiaryContainer
                                else -> MaterialTheme.colorScheme.onPrimaryContainer
                            }
                            val priorLabel = when (b.budget.resolvedPeriod) {
                                BudgetPeriod.WEEKLY -> "Prior week"
                                BudgetPeriod.MONTHLY -> "Prior month"
                                BudgetPeriod.QUARTERLY -> "Prior quarter"
                            }
                            EditorialCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${b.budget.category} (${b.budget.resolvedPeriod.label})", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "$priorLabel: ${LocaleFormatter.formatMoney(b.priorMonthSpent, b.budget.resolvedCurrency, localeTag = b.budget.resolvedLocaleTag)} • Alert @ ${b.budget.alertThresholdPct}% • Rev #${b.budget.revision}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        StatusBadge(
                                            text = "${b.usagePct.toInt()}%",
                                            containerColor = badgeBg,
                                            contentColor = badgeFg
                                        )
                                        IconButton(onClick = {
                                            editingBudget = b.budget
                                            showBudgetEditor = true
                                        }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Edit budget", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = {
                                            pendingDelete = PendingPlanningDelete("budgets", b.budget.id, "Budget", "${b.budget.category} Budget")
                                        }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete budget", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { (b.usagePct / 100.0).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(8.dp),
                                    color = barColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Spent: ${LocaleFormatter.formatMoney(b.actualSpent, b.budget.resolvedCurrency, localeTag = b.budget.resolvedLocaleTag)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        "Limit: ${LocaleFormatter.formatMoney(b.budget.limitAmount, b.budget.resolvedCurrency, localeTag = b.budget.resolvedLocaleTag)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        val ef = state.summary.emergencyFund
                        EditorialCard {
                            Text("EMERGENCY FUND RUNWAY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = String.format(java.util.Locale.US, "%.1f Months Covered", ef.monthsCovered),
                                style = MaterialTheme.typography.headlineLarge
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(ef.derivationNote, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Essential categories counted: ${ef.essentialCategoriesIncluded.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    item {
                        SectionHeader(
                            title = "Savings Goals",
                            trailing = {
                                Button(
                                    onClick = {
                                        editingGoal = null
                                        showGoalEditor = true
                                    },
                                    modifier = Modifier.testTag("add_goal_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Goal")
                                }
                            }
                        )
                    }
                    items(state.summary.goalProjections, key = { it.goal.id }) { g ->
                        EditorialCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(g.goal.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${g.goal.resolvedType.label} • Target ${LocaleFormatter.formatDate(g.goal.targetDateMillis, state.locale.dateFormatPattern, state.locale.timezoneId)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusBadge(
                                    text = if (g.onTrack) "On Track" else "Behind",
                                    containerColor = if (g.onTrack) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = if (g.onTrack) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { (g.progressPct / 100.0).toFloat().coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${LocaleFormatter.formatMoney(g.goal.currentAmount, cur)} / ${LocaleFormatter.formatMoney(g.goal.targetAmount, cur)} (${g.progressPct.toInt()}%)",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { contributingGoal = g.goal }) { Text("+ Top Up") }
                                    IconButton(onClick = {
                                        editingGoal = g.goal
                                        showGoalEditor = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit goal", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = {
                                        pendingDelete = PendingPlanningDelete("savingsGoals", g.goal.id, "Goal", g.goal.title)
                                    }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete goal", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            g.projectedMonthsToComplete?.let { m ->
                                Text(
                                    text = "Projected completion: ~$m month(s) at ${LocaleFormatter.formatMoney(g.goal.plannedContribution, cur)}/${g.goal.resolvedFrequency.label.lowercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                2 -> {
                    item {
                        SectionHeader(
                            title = "Upcoming Obligations",
                            subtitle = "Rent, school fees, utilities, insurance & recurring bills",
                            trailing = {
                                Button(
                                    onClick = {
                                        editingObligation = null
                                        showObligationEditor = true
                                    },
                                    modifier = Modifier.testTag("add_obligation_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Bill")
                                }
                            }
                        )
                    }
                    items(state.obligations, key = { it.id }) { ob ->
                        val linkedAcc = accountNames[ob.accountId]
                        EditorialCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ob.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${ob.resolvedType.label} • Due ${LocaleFormatter.formatDate(ob.dueDateMillis, state.locale.dateFormatPattern, state.locale.timezoneId)} • ${ob.resolvedFrequency.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!linkedAcc.isNullOrBlank()) {
                                        Text(
                                            "Linked account: $linkedAcc",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                MoneyAmountText(formatted = LocaleFormatter.formatMoney(ob.amount, cur))
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusBadge(
                                    text = if (ob.paid) "Paid" else "Upcoming",
                                    containerColor = if (ob.paid) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = if (ob.paid) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (!ob.paid) {
                                        TextButton(onClick = { settlingObligation = ob }) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Pay & Sync")
                                        }
                                    } else {
                                        TextButton(onClick = { onToggleObligationPaid(ob.id, false) }) {
                                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Reopen")
                                        }
                                    }
                                    IconButton(onClick = {
                                        editingObligation = ob
                                        showObligationEditor = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit obligation", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = {
                                        pendingDelete = PendingPlanningDelete("obligations", ob.id, "Obligation", ob.title)
                                    }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete obligation", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    item {
                        SectionHeader(
                            title = "Debt & Liabilities",
                            subtitle = "Snowball vs Avalanche comparison & amortization",
                            trailing = {
                                Button(
                                    onClick = {
                                        editingDebt = null
                                        showDebtEditor = true
                                    },
                                    modifier = Modifier.testTag("add_debt_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Loan")
                                }
                            }
                        )
                    }
                    if (state.debtComparison.snowballMonths > 0) {
                        val cmp = state.debtComparison
                        item {
                            EditorialCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Debt Payoff Strategy Comparison", style = MaterialTheme.typography.titleSmall)
                                    StatusBadge(
                                        text = "Avalanche",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Snowball (smallest balance first): ${cmp.snowballMonths} mo • Interest ${LocaleFormatter.formatMoney(cmp.snowballTotalInterest, cur)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "Avalanche (highest rate first): ${cmp.avalancheMonths} mo • Interest ${LocaleFormatter.formatMoney(cmp.avalancheTotalInterest, cur)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Avalanche saves ~${LocaleFormatter.formatMoney(cmp.interestDifferenceSavedByAvalanche, cur)} in estimated interest.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    items(state.debts, key = { it.id }) { debt ->
                        val calc = DebtAndForecastEngine.calculateLoanSummary(
                            principal = debt.outstandingPrincipal,
                            annualRatePct = debt.annualInterestRate,
                            durationMonths = debt.durationMonths,
                            fees = debt.feesAmount,
                            method = debt.resolvedMethod
                        )
                        EditorialCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(debt.lender, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${debt.resolvedType.label} • ${debt.annualInterestRate}% p.a. (${debt.resolvedMethod.label}) • Rev #${debt.revision}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusBadge(
                                    text = if (debt.verifiedTerms) "Verified Terms" else "User Estimate",
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("Outstanding", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    MoneyAmountText(formatted = LocaleFormatter.formatMoney(debt.outstandingPrincipal, debt.resolvedCurrency, localeTag = debt.resolvedLocaleTag))
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Est. Remaining Interest", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    MoneyAmountText(formatted = LocaleFormatter.formatMoney(calc.totalInterest, debt.resolvedCurrency, localeTag = debt.resolvedLocaleTag))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (debt.resolvedStatus == DebtStatus.PAID_OFF) "Paid Off" else "Payment: ${LocaleFormatter.formatMoney(debt.repaymentAmount, debt.resolvedCurrency, localeTag = debt.resolvedLocaleTag)}/${debt.resolvedFrequency.label.lowercase()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (debt.resolvedStatus == DebtStatus.ACTIVE) {
                                        TextButton(onClick = { payingDebt = debt }) {
                                            Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Pay")
                                        }
                                    }
                                    IconButton(onClick = {
                                        editingDebt = debt
                                        showDebtEditor = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit debt", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = {
                                        pendingDelete = PendingPlanningDelete("debts", debt.id, "Debt", debt.lender)
                                    }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete debt", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBudgetEditor) {
        BudgetEditorDialog(
            existing = editingBudget,
            existingBudgets = state.budgets,
            allCategories = state.allCategories,
            currencyCode = editingBudget?.resolvedCurrency ?: cur,
            localeTag = editingBudget?.resolvedLocaleTag ?: state.locale.resolvedLocaleTag,
            datePattern = state.locale.dateFormatPattern,
            timezoneId = state.locale.timezoneId,
            onDismiss = { showBudgetEditor = false; editingBudget = null },
            onSave = onSaveBudget
        )
    }

    if (showGoalEditor) {
        GoalEditorDialog(
            existing = editingGoal,
            currencyCode = cur,
            datePattern = state.locale.dateFormatPattern,
            timezoneId = state.locale.timezoneId,
            onDismiss = { showGoalEditor = false; editingGoal = null },
            onSave = { goal ->
                if (editingGoal == null) onAddGoal(goal) else onUpdateGoal(goal)
            }
        )
    }

    contributingGoal?.let { g ->
        ContributeGoalDialog(
            goal = g,
            accounts = state.accounts,
            currencyCode = cur,
            onDismiss = { contributingGoal = null },
            onContribute = onContributeGoal
        )
    }

    if (showObligationEditor) {
        ObligationEditorDialog(
            existing = editingObligation,
            accounts = state.accounts,
            currencyCode = cur,
            datePattern = state.locale.dateFormatPattern,
            timezoneId = state.locale.timezoneId,
            onDismiss = { showObligationEditor = false; editingObligation = null },
            onSave = { ob ->
                if (editingObligation == null) onAddObligation(ob) else onUpdateObligation(ob)
            }
        )
    }

    settlingObligation?.let { ob ->
        SettleObligationDialog(
            obligation = ob,
            accounts = state.accounts,
            currencyCode = cur,
            datePattern = state.locale.dateFormatPattern,
            timezoneId = state.locale.timezoneId,
            onDismiss = { settlingObligation = null },
            onSettle = onSettleObligation
        )
    }

    if (showDebtEditor) {
        DebtEditorDialog(
            existing = editingDebt,
            currencyCode = editingDebt?.resolvedCurrency ?: cur,
            localeTag = editingDebt?.resolvedLocaleTag ?: state.locale.resolvedLocaleTag,
            datePattern = state.locale.dateFormatPattern,
            timezoneId = state.locale.timezoneId,
            onDismiss = { showDebtEditor = false; editingDebt = null },
            onSave = { debt ->
                if (editingDebt == null) onAddDebt(debt) else onUpdateDebt(debt)
            }
        )
    }

    payingDebt?.let { d ->
        RecordDebtPaymentDialog(
            debt = d,
            accounts = state.accounts,
            currencyCode = d.resolvedCurrency,
            onDismiss = { payingDebt = null },
            onPay = onRecordDebtPayment
        )
    }

    pendingDelete?.let { del ->
        ConfirmDeleteDialog(
            title = "Delete ${del.label}",
            message = "Remove '${del.itemTitle}' from your financial plan? This cannot be undone.",
            onConfirm = {
                onDeleteRecord(del.subcollection, del.docId, del.label)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}
