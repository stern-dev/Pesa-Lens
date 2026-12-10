package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialTransaction
import com.example.domain.engine.DashboardPeriod
import com.example.domain.engine.LocaleFormatter
import com.example.ui.PesaLensUiState
import com.example.ui.components.CashFlowBarChart
import com.example.ui.components.EditorialCard
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.PesaLensThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PulseScreen(
    state: PesaLensUiState.Ready,
    onSelectPeriod: (DashboardPeriod, Long?, Long?) -> Unit,
    onQuickAddTransaction: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenDecisionRoom: () -> Unit,
    onOpenInsights: () -> Unit,
    onCompleteOnboarding: (String, String, String, String, Boolean) -> Unit,
    onAddAccount: (FinancialAccount) -> Unit,
    onSeedSample: () -> Unit
) {
    val cur = state.locale.currencyCode
    val summary = state.summary
    var showFormulaDetails by remember { mutableStateOf(false) }
    var showCustomRangePicker by remember { mutableStateOf(false) }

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
                    onLoadSampleWorkspace = onSeedSample,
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

        // Kenyan Obsidian Glass Net Position Hero Card
        item {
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

        // Savings Goals Progress Snapshot
        if (summary.goalProjections.isNotEmpty()) {
            item {
                SectionHeader(title = "Savings Goal Progress")
                EditorialCard {
                    summary.goalProjections.forEach { g ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(g.goal.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${g.progressPct.toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (g.progressPct / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(7.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${LocaleFormatter.formatMoney(g.goal.currentAmount, cur)} of ${LocaleFormatter.formatMoney(g.goal.targetAmount, cur)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
        DatePickerDialog(
            onDismissRequest = { showCustomRangePicker = false },
            colors = DatePickerDefaults.colors(containerColor = glass.glassDialog),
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
                colors = DatePickerDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.height(420.dp)
            )
        }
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
