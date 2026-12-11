package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ContributionFrequency
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.data.model.SavingsGoal
import com.example.domain.engine.BudgetAlertSummary
import com.example.domain.engine.DashboardPeriod
import com.example.domain.engine.EastAfricanCurrency
import com.example.domain.engine.FinancialAnalyticsEngine
import com.example.domain.engine.FxRatesSnapshot
import com.example.domain.engine.LocaleFormatter
import com.example.domain.engine.SavingsGoalsDashboardSummary
import com.example.domain.engine.TransactionPrefill
import com.example.ui.PesaLensUiState
import com.example.ui.components.CashFlowBarChart
import com.example.ui.components.EastAfricanCurrencyConverterCard
import com.example.ui.components.EditorialCard
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.GlassOutlinedButton
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.PesaLensThemeTokens
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PulseScreen(
    state: PesaLensUiState.Ready,
    dismissedBudgetAlertFingerprint: String? = null,
    onDismissBudgetAlert: (String) -> Unit = {},
    onSelectPeriod: (DashboardPeriod, Long?, Long?) -> Unit,
    onQuickAddTransaction: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenDecisionRoom: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenGoals: () -> Unit,
    onOpenInsights: () -> Unit,
    onContributeGoal: (SavingsGoal, Double, String, String?) -> Unit,
    onCompleteOnboarding: (String, String, String, String, Boolean) -> Unit,
    onAddAccount: (FinancialAccount) -> Unit,
    onSyncMpesaAfterOnboarding: () -> Unit,
    fxRates: FxRatesSnapshot = FxRatesSnapshot(),
    onRefreshFxRates: () -> Unit = {},
    onSetCustomFxRate: (EastAfricanCurrency, EastAfricanCurrency, Double) -> Unit = { _, _, _ -> },
    onResetCustomFxRate: (EastAfricanCurrency, EastAfricanCurrency) -> Unit = { _, _ -> },
    onRecordFxTransaction: (TransactionPrefill) -> Unit = {}
) {
    val cur = state.locale.currencyCode
    val summary = state.summary
    val budgetAlertSummary = remember(summary.budgetStatuses) {
        FinancialAnalyticsEngine.evaluateBudgetAlerts(summary.budgetStatuses)
    }
    val savingsGoalsSummary = remember(summary.goalProjections) {
        FinancialAnalyticsEngine.summarizeSavingsGoals(summary.goalProjections)
    }
    val showBudgetAlertBanner = budgetAlertSummary != null &&
        budgetAlertSummary.fingerprint != dismissedBudgetAlertFingerprint
    var showFormulaDetails by remember { mutableStateOf(false) }
    var showCustomRangePicker by remember { mutableStateOf(false) }
    var topUpTargetGoal by remember { mutableStateOf<SavingsGoal?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (state.profile?.onboardingDone == false) {
            item {
                GuidedSetupCard(
                    onSavePreferences = onCompleteOnboarding,
                    onAddAccount = onAddAccount,
                    onSyncMpesaAfterOnboarding = onSyncMpesaAfterOnboarding,
                    onOpenImportTab = onOpenImport
                )
            }
        }

        // Period Filter Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DashboardPeriod.entries) { period ->
                    GlassFilterChip(
                        selected = state.selectedPeriod == period,
                        onClick = {
                            if (period == DashboardPeriod.CUSTOM) {
                                showCustomRangePicker = true
                            } else {
                                onSelectPeriod(period, null, null)
                            }
                        },
                        label = { Text(period.label) },
                        modifier = Modifier.testTag("period_chip_${period.name.lowercase()}")
                    )
                }
            }
        }

        // Quick Budget Threshold Alert Banner + Kenyan Obsidian Glass Net Position Hero Card
        item {
            AnimatedVisibility(visible = showBudgetAlertBanner) {
                budgetAlertSummary?.let { alert ->
                    Column {
                        QuickBudgetAlertBanner(
                            alertSummary = alert,
                            localeTag = state.locale.resolvedLocaleTag,
                            onOpenBudgets = onOpenBudgets,
                            onDismiss = { onDismissBudgetAlert(alert.fingerprint) }
                        )
                        Spacer(Modifier.height(14.dp))
                    }
                }
            }

            val glass = PesaLensThemeTokens.glass
            EditorialCard(
                containerColor = MaterialTheme.colorScheme.surface,
                borderColor = glass.glassRimBorder,
                gradientColors = listOf(glass.heroStart, glass.heroMid, glass.heroEnd),
                showKenyanRibbon = true,
                showShieldWatermark = true
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "NET FINANCIAL POSITION",
                        style = MaterialTheme.typography.labelMedium,
                        color = glass.heroInk.copy(alpha = 0.85f)
                    )
                    IconButton(
                        onClick = { showFormulaDetails = !showFormulaDetails },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "How net financial position is calculated",
                            tint = glass.heroInk
                        )
                    }
                }

                MoneyAmountText(
                    formatted = LocaleFormatter.formatMoney(summary.netFinancialPosition, cur),
                    isDisplay = true,
                    color = glass.heroInk
                )

                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isSurplus = summary.periodSurplusOrDeficit >= 0.0
                    StatusBadge(
                        text = "${state.selectedPeriod.label} ${if (isSurplus) "Surplus" else "Deficit"}: ${
                            LocaleFormatter.formatMoney(summary.periodSurplusOrDeficit, cur, showPlusSign = true)
                        }",
                        containerColor = if (isSurplus) {
                            glass.positive.copy(alpha = 0.20f)
                        } else {
                            glass.crimsonAccent.copy(alpha = 0.26f)
                        },
                        contentColor = glass.heroInk
                    )
                }

                AnimatedVisibility(visible = showFormulaDetails) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        Text(
                            text = "Formula: Available Liquid Cash (${LocaleFormatter.formatMoney(summary.availableCash, cur)}) + Ring-Fenced Savings (${LocaleFormatter.formatMoney(summary.totalSavings, cur)}) − Active Debt (${LocaleFormatter.formatMoney(summary.totalDebt, cur)}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.heroInk.copy(alpha = 0.90f)
                        )
                        if (summary.periodTransfersExcluded > 0.0) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Excluded ${LocaleFormatter.formatMoney(summary.periodTransfersExcluded, cur)} in own-account transfers to prevent double-counting.",
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.heroInk.copy(alpha = 0.80f)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                val heroButtonColors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = glass.heroInk.copy(alpha = 0.16f),
                    contentColor = glass.heroInk
                )
                val heroButtonBorder = BorderStroke(1.dp, glass.glassRimBorder.copy(alpha = 0.55f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onQuickAddTransaction,
                        colors = heroButtonColors,
                        border = heroButtonBorder,
                        modifier = Modifier.weight(1f).testTag("pulse_record_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Record", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onOpenImport,
                        colors = heroButtonColors,
                        border = heroButtonBorder,
                        modifier = Modifier.weight(1f).testTag("pulse_import_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onOpenDecisionRoom,
                        colors = heroButtonColors,
                        border = heroButtonBorder,
                        modifier = Modifier.weight(1f).testTag("pulse_simulate_button")
                    ) {
                        Icon(Icons.Rounded.AutoGraph, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Simulate", maxLines = 1)
                    }
                }
            }
        }

        // Balance & Cash-Flow Key Metrics Grid (2x2)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricMiniCard(
                    label = "Available Cash",
                    value = LocaleFormatter.formatCompactMoney(summary.availableCash, cur),
                    note = "Liquid accounts only",
                    modifier = Modifier.weight(1f)
                )
                MetricMiniCard(
                    label = "Total Savings",
                    value = LocaleFormatter.formatCompactMoney(summary.totalSavings, cur),
                    note = "${String.format(java.util.Locale.US, "%.1f", summary.emergencyFund.monthsCovered)} mo runway",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricMiniCard(
                    label = "${state.selectedPeriod.label} Income",
                    value = LocaleFormatter.formatCompactMoney(summary.periodIncome, cur),
                    note = "Excludes transfers",
                    modifier = Modifier.weight(1f)
                )
                MetricMiniCard(
                    label = "${state.selectedPeriod.label} Spend",
                    value = LocaleFormatter.formatCompactMoney(summary.periodExpenditure, cur),
                    note = "Debt paid: ${LocaleFormatter.formatCompactMoney(summary.periodDebtRepayments, cur)}",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricMiniCard(
                    label = "Total Debt",
                    value = LocaleFormatter.formatCompactMoney(summary.totalDebt, cur),
                    note = "${state.debts.count { it.status == "ACTIVE" }} active facility",
                    modifier = Modifier.weight(1f)
                )
                MetricMiniCard(
                    label = "Upcoming Bills",
                    value = LocaleFormatter.formatCompactMoney(summary.upcomingUnpaidObligationsTotal, cur),
                    note = "${state.obligations.count { !it.paid }} unpaid",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Savings Goal Tracking Card (aggregate + featured goal target/current progress & ETA)
        item {
            SectionHeader(
                title = stringResource(R.string.savings_tracker_title),
                subtitle = stringResource(R.string.savings_tracker_subtitle),
                trailing = {
                    TextButton(
                        onClick = onOpenGoals,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("savings_goal_open_goals_header_button")
                    ) {
                        Text(stringResource(R.string.savings_tracker_open_goals))
                    }
                }
            )
            SavingsGoalTrackingCard(
                savingsSummary = savingsGoalsSummary,
                currencyCode = cur,
                datePattern = state.locale.dateFormatPattern,
                timezoneId = state.locale.timezoneId,
                onQuickTopUp = { goal -> topUpTargetGoal = goal },
                onOpenGoals = onOpenGoals
            )
        }

        // Quick East African Currency Converter (KES, TZS, UGX, RWF)
        item {
            SectionHeader(
                title = "Cross-Border FX",
                subtitle = "Quick East African converter"
            )
            EastAfricanCurrencyConverterCard(
                snapshot = fxRates,
                accounts = state.accounts,
                workspaceCurrencyCode = cur,
                datePattern = state.locale.dateFormatPattern,
                timezoneId = state.locale.timezoneId,
                onRefreshRates = onRefreshFxRates,
                onSaveCustomRate = onSetCustomFxRate,
                onResetCustomRate = onResetCustomFxRate,
                onRecordTransaction = onRecordFxTransaction
            )
        }

        // Financial Alerts & Top Insights Banner
        if (state.insights.isNotEmpty()) {
            item {
                val glass = PesaLensThemeTokens.glass
                SectionHeader(
                    title = "Alerts & Intelligence",
                    subtitle = "Explainable signals from your recorded history",
                    trailing = {
                        TextButton(onClick = onOpenInsights) { Text("View all") }
                    }
                )
                val topInsight = state.insights.first()
                EditorialCard {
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
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (topInsight.severityAlert) glass.goldAccent else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = topInsight.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusBadge(
                            text = if (topInsight.severityAlert) "Alert" else "Signal",
                            containerColor = if (topInsight.severityAlert) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                            contentColor = if (topInsight.severityAlert) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${topInsight.explanation} ${topInsight.evidence}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Income & Cash-Flow 6-Month Trend
        item {
            SectionHeader(
                title = "Cash-Flow Trajectory",
                subtitle = "6-month actual income vs expenditure"
            )
            EditorialCard {
                CashFlowBarChart(points = summary.monthlyTrend)
            }
        }

        // Spending Breakdown
        item {
            SectionHeader(
                title = "Spending Breakdown",
                subtitle = "${state.selectedPeriod.label} expenses by category"
            )
            EditorialCard {
                if (summary.categoryBreakdown.isEmpty()) {
                    Text(
                        text = "No expenses recorded in ${state.selectedPeriod.label.lowercase()}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    summary.categoryBreakdown.take(6).forEach { cat ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (cat.essential) "${cat.category} • Essential" else cat.category,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            MoneyAmountText(
                                formatted = "${LocaleFormatter.formatMoney(cat.amount, cur)} (${cat.sharePct.toInt()}%)"
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (cat.sharePct / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(7.dp),
                            color = if (cat.essential) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }

        // Recent Transactions
        item {
            SectionHeader(title = "Recent Activity")
            EditorialCard {
                if (state.transactions.isEmpty()) {
                    Text(
                        text = "No transactions yet. Tap Record or Import to add your M-PESA or bank records.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    state.transactions.take(6).forEach { tx ->
                        RecentTransactionRow(
                            tx = tx,
                            currencyCode = cur,
                            datePattern = state.locale.dateFormatPattern,
                            timezoneId = state.locale.timezoneId
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
    }

    if (showCustomRangePicker) {
        val pickerState = rememberDateRangePickerState()
        val glass = PesaLensThemeTokens.glass
        val pickerColors = DatePickerDefaults.colors(
            containerColor = glass.glassDialog,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            headlineContentColor = MaterialTheme.colorScheme.onSurface,
            weekdayContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            subheadContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            yearContentColor = MaterialTheme.colorScheme.onSurface,
            currentYearContentColor = MaterialTheme.colorScheme.primary,
            selectedYearContainerColor = MaterialTheme.colorScheme.primary,
            selectedYearContentColor = MaterialTheme.colorScheme.onPrimary,
            dayContentColor = MaterialTheme.colorScheme.onSurface,
            disabledDayContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            selectedDayContainerColor = MaterialTheme.colorScheme.primary,
            selectedDayContentColor = MaterialTheme.colorScheme.onPrimary,
            dayInSelectionRangeContainerColor = MaterialTheme.colorScheme.primaryContainer,
            dayInSelectionRangeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            todayContentColor = MaterialTheme.colorScheme.primary,
            todayDateBorderColor = MaterialTheme.colorScheme.primary
        )
        DatePickerDialog(
            onDismissRequest = { showCustomRangePicker = false },
            colors = pickerColors,
            confirmButton = {
                TextButton(
                    onClick = {
                        val s = pickerState.selectedStartDateMillis
                        val e = pickerState.selectedEndDateMillis
                        if (s != null && e != null) {
                            onSelectPeriod(DashboardPeriod.CUSTOM, s, e + 86_399_999L)
                        }
                        showCustomRangePicker = false
                    }
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomRangePicker = false }) { Text("Cancel") }
            }
        ) {
            DateRangePicker(
                state = pickerState,
                colors = pickerColors.copy(containerColor = Color.Transparent),
                modifier = Modifier.height(420.dp)
            )
        }
    }

    topUpTargetGoal?.let { activeGoal ->
        ContributeGoalDialog(
            goal = activeGoal,
            accounts = state.accounts,
            currencyCode = cur,
            availableGoals = state.savingsGoals,
            onSelectGoal = { picked -> topUpTargetGoal = picked },
            onDismiss = { topUpTargetGoal = null },
            onContribute = onContributeGoal
        )
    }
}

@Composable
private fun MetricMiniCard(
    label: String,
    value: String,
    note: String,
    modifier: Modifier = Modifier
) {
    EditorialCard(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(Modifier.height(4.dp))
        MoneyAmountText(
            formatted = value,
            isTitle = true,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = note,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun RecentTransactionRow(
    tx: FinancialTransaction,
    currencyCode: String,
    datePattern: String,
    timezoneId: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(tx.description, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text(
                text = "${tx.category} • ${LocaleFormatter.formatDate(tx.dateMillis, datePattern, timezoneId)} • ${tx.resolvedSource.label}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(8.dp))
        val glass = PesaLensThemeTokens.glass
        val isCredit = tx.resolvedType.name == "INCOME"
        val signPrefix = if (isCredit) "+" else "-"
        MoneyAmountText(
            formatted = "$signPrefix${LocaleFormatter.formatMoney(tx.amount, currencyCode)}",
            color = if (isCredit) glass.positive else MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickBudgetAlertBanner(
    alertSummary: BudgetAlertSummary,
    localeTag: String,
    onOpenBudgets: () -> Unit,
    onDismiss: () -> Unit
) {
    val glass = PesaLensThemeTokens.glass
    val hasOver = alertSummary.hasOverBudget
    val accentColor = if (hasOver) glass.negative else glass.goldAccent
    val containerColor = if (hasOver) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.86f)
    } else {
        glass.glassSurface
    }
    val topStatus = alertSummary.topItem.status
    val topCurrency = topStatus.budget.resolvedCurrency
    val topLocale = topStatus.budget.resolvedLocaleTag.ifBlank { localeTag }
    val titleText = if (hasOver) {
        "${stringResource(R.string.budget_alert_title_over)} (${alertSummary.items.size})"
    } else {
        "${stringResource(R.string.budget_alert_title_near)} (${alertSummary.items.size})"
    }

    EditorialCard(
        containerColor = containerColor,
        borderColor = accentColor.copy(alpha = 0.82f),
        modifier = Modifier
            .clickable(onClick = onOpenBudgets)
            .testTag("budget_threshold_alert_banner")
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
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("dismiss_budget_alert_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.budget_alert_dismiss_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            alertSummary.items.take(3).forEach { alertItem ->
                val item = alertItem.status
                val badgeBg = when {
                    item.overBudget -> MaterialTheme.colorScheme.errorContainer
                    else -> glass.goldAccent.copy(alpha = 0.22f)
                }
                val badgeFg = when {
                    item.overBudget -> MaterialTheme.colorScheme.onErrorContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
                StatusBadge(
                    text = "${item.budget.category} ${item.usagePct.roundToInt()}%",
                    containerColor = badgeBg,
                    contentColor = badgeFg
                )
            }
            if (alertSummary.items.size > 3) {
                StatusBadge(
                    text = "+${alertSummary.items.size - 3} more",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val spentText = LocaleFormatter.formatMoney(topStatus.actualSpent, topCurrency, localeTag = topLocale)
            val limitText = LocaleFormatter.formatMoney(topStatus.budget.limitAmount, topCurrency, localeTag = topLocale)
            val thresholdNote = if (alertSummary.topItem.triggeredByCustomThreshold) {
                " • ${topStatus.budget.alertThresholdPct}% alert"
            } else {
                ""
            }
            Text(
                text = "${topStatus.budget.category}: $spentText / $limitText (${topStatus.budget.resolvedPeriod.label.lowercase()}$thresholdNote)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag("budget_alert_review_action")
            ) {
                Text(
                    text = stringResource(R.string.budget_alert_review_action),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun SavingsGoalTrackingCard(
    savingsSummary: SavingsGoalsDashboardSummary?,
    currencyCode: String,
    datePattern: String,
    timezoneId: String,
    onQuickTopUp: (SavingsGoal) -> Unit,
    onOpenGoals: () -> Unit
) {
    val glass = PesaLensThemeTokens.glass
    EditorialCard(
        containerColor = glass.glassSurface,
        borderColor = glass.glassRimBorder,
        modifier = Modifier.testTag("savings_goal_tracking_card")
    ) {
        if (savingsSummary == null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Savings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.savings_tracker_empty_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.savings_tracker_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { 0f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .testTag("savings_goal_aggregate_progress"),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                strokeCap = StrokeCap.Round
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onOpenGoals,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("savings_goal_open_goals_button")
            ) {
                Text(stringResource(R.string.savings_tracker_create_first_goal))
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
            return@EditorialCard
        }

        // 1. Aggregate Progress Summary
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "TOTAL SAVED ACROSS ${savingsSummary.goalCount} ${if (savingsSummary.goalCount == 1) "GOAL" else "GOALS"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                MoneyAmountText(
                    formatted = LocaleFormatter.formatMoney(savingsSummary.totalSaved, currencyCode),
                    isTitle = true,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Target: ${LocaleFormatter.formatMoney(savingsSummary.totalTarget, currencyCode)} • ${LocaleFormatter.formatMoney(savingsSummary.totalRemaining, currencyCode)} left",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusBadge(
                text = "${savingsSummary.aggregateProgressPct.roundToInt()}% total",
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }

        Spacer(Modifier.height(10.dp))
        val animatedAggregate by animateFloatAsState(
            targetValue = (savingsSummary.aggregateProgressPct / 100.0).toFloat().coerceIn(0f, 1f),
            label = "aggregateGoalProgress"
        )
        LinearProgressIndicator(
            progress = { animatedAggregate },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .testTag("savings_goal_aggregate_progress"),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            strokeCap = StrokeCap.Round
        )

        Spacer(Modifier.height(14.dp))

        // 2. Featured Goal Spotlight
        val featured = savingsSummary.featuredGoal
        val featuredCompleted = featured.remainingAmount <= 0.0 && featured.goal.targetAmount > 0.0
        val paceStatusLabel = when {
            featuredCompleted -> "Reached"
            featured.onTrack -> "On Track"
            featured.projectedMonthsToComplete == null -> "Set Pace"
            else -> "Needs Boost"
        }
        val paceBg = when {
            featuredCompleted || featured.onTrack -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
            featured.projectedMonthsToComplete == null -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
            else -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.88f)
        }
        val paceFg = when {
            featuredCompleted || featured.onTrack -> MaterialTheme.colorScheme.onPrimaryContainer
            featured.projectedMonthsToComplete == null -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onTertiaryContainer
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .background(glass.glassChip)
                .border(BorderStroke(1.dp, glass.glassRimBorder.copy(alpha = 0.55f)), MaterialTheme.shapes.small)
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = featured.goal.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Featured • ${featured.goal.resolvedType.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusBadge(
                    text = paceStatusLabel,
                    containerColor = paceBg,
                    contentColor = paceFg
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MoneyAmountText(
                    formatted = LocaleFormatter.formatMoney(featured.goal.currentAmount, currencyCode),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "of ${LocaleFormatter.formatMoney(featured.goal.targetAmount, currencyCode)} (${featured.progressPct.roundToInt()}%)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(6.dp))
            val animatedFeatured by animateFloatAsState(
                targetValue = (featured.progressPct / 100.0).toFloat().coerceIn(0f, 1f),
                label = "featuredGoalProgress"
            )
            LinearProgressIndicator(
                progress = { animatedFeatured },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .testTag("savings_goal_featured_progress"),
                color = if (featuredCompleted || featured.onTrack) glass.positive else glass.goldAccent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                strokeCap = StrokeCap.Round
            )

            Spacer(Modifier.height(6.dp))
            val targetDateText = LocaleFormatter.formatDate(featured.goal.targetDateMillis, datePattern, timezoneId)
            val freqUnit = if (featured.goal.resolvedFrequency == ContributionFrequency.WEEKLY) "wk" else "mo"
            val etaCaption = when {
                featuredCompleted -> "Target reached • Due $targetDateText"
                featured.projectedMonthsToComplete != null ->
                    "~${featured.projectedMonthsToComplete} mo ETA at ${LocaleFormatter.formatCompactMoney(featured.goal.plannedContribution, currencyCode)}/$freqUnit • Target $targetDateText"
                else -> "${LocaleFormatter.formatMoney(featured.remainingAmount, currencyCode)} to go • Target $targetDateText"
            }
            Text(
                text = etaCaption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (savingsSummary.goalCount > 1) {
            Spacer(Modifier.height(8.dp))
            val remainingOther = savingsSummary.goalCount - 1
            val completedSuffix = if (savingsSummary.completedCount > 0) {
                " • ${savingsSummary.completedCount} completed"
            } else {
                ""
            }
            Text(
                text = "+$remainingOther more ${if (remainingOther == 1) "goal" else "goals"} tracked$completedSuffix",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onQuickTopUp(featured.goal) },
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("savings_goal_quick_top_up_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.savings_tracker_quick_top_up), maxLines = 1)
            }
            GlassOutlinedButton(
                onClick = onOpenGoals,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("savings_goal_open_goals_button")
            ) {
                Text(stringResource(R.string.savings_tracker_all_goals), maxLines = 1)
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
