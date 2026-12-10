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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ScenarioMode
import com.example.domain.ai.AiExplanationState
import com.example.domain.engine.FinancialHealthAssessment
import com.example.domain.engine.FinancialInsight
import com.example.domain.engine.ForecastAnalysis
import com.example.domain.engine.LocaleFormatter
import com.example.ui.PesaLensUiState
import com.example.ui.components.AiExplanationPanel
import com.example.ui.components.EditorialCard
import com.example.ui.components.ForecastTrajectoryChart
import com.example.ui.components.GlassAlertDialog
import com.example.ui.components.GlassChromeDivider
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.GlassOutlinedButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.PesaLensThemeTokens
import kotlin.math.roundToInt

@Composable
fun InsightsAndHealthScreen(
    state: PesaLensUiState.Ready,
    aiState: AiExplanationState,
    onUpdateForecastParams: (Int?, Double?, Double?) -> Unit,
    onSaveForecastSnapshot: (ForecastAnalysis, ScenarioMode) -> Unit,
    onExplainInsightsWithAi: (FinancialHealthAssessment, List<FinancialInsight>) -> Unit,
    onUpdateHealthWeights: (Int, Int, Int, Int, Int, Int, Int) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Forecast", "Intelligence", "Health")
    val cur = state.locale.currencyCode
    var showCustomHorizonDialog by remember { mutableStateOf(false) }
    var showWeightsDialog by remember { mutableStateOf(false) }
    val glass = PesaLensThemeTokens.glass

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = glass.glassChrome,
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
                    modifier = Modifier.testTag("insights_tab_$idx")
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
                    val f = state.forecast
                    item {
                        SectionHeader(
                            title = "Cash-Flow Forecast",
                            subtitle = "${f.horizonDays}-day Best, Expected & Adverse projections"
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(30, 60, 90, 180).forEach { days ->
                                GlassFilterChip(
                                    selected = state.forecastHorizonDays == days,
                                    onClick = { onUpdateForecastParams(days, null, null) },
                                    label = { Text("${days}d") }
                                )
                            }
                            GlassFilterChip(
                                selected = state.forecastHorizonDays !in listOf(30, 60, 90, 180),
                                onClick = { showCustomHorizonDialog = true },
                                label = { Text("Custom") }
                            )
                        }
                    }

                    item {
                        EditorialCard {
                            ForecastTrajectoryChart(points = f.points)
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("Best Case", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    MoneyAmountText(formatted = LocaleFormatter.formatCompactMoney(f.bestCaseEndingCash, cur))
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Expected", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    MoneyAmountText(formatted = LocaleFormatter.formatCompactMoney(f.expectedEndingCash, cur))
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Adverse", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    MoneyAmountText(formatted = LocaleFormatter.formatCompactMoney(f.adverseEndingCash, cur))
                                }
                            }
                            if (f.firstExpectedShortageDay != null || f.firstAdverseShortageDay != null) {
                                Spacer(Modifier.height(8.dp))
                                StatusBadge(
                                    text = f.firstExpectedShortageDay?.let { "Expected cash shortage near Day $it" }
                                        ?: "Adverse shortage risk near Day ${f.firstAdverseShortageDay}",
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }

                    item {
                        EditorialCard {
                            Text("Adjust Forecast Assumptions", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(6.dp))
                            Text("Income assumption: ${state.forecastIncomeAdjPct.roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = state.forecastIncomeAdjPct.toFloat(),
                                onValueChange = { onUpdateForecastParams(null, it.roundToInt().toDouble(), null) },
                                valueRange = -40f..40f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                            Text("Expense assumption: ${state.forecastExpenseAdjPct.roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = state.forecastExpenseAdjPct.toFloat(),
                                onValueChange = { onUpdateForecastParams(null, null, it.roundToInt().toDouble()) },
                                valueRange = -40f..40f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(f.dataCoverageLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            f.assumptions.forEach { a ->
                                Text("• $a", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(R.string.forecast_disclaimer), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(10.dp))
                            GlassOutlinedButton(
                                onClick = { onSaveForecastSnapshot(f, ScenarioMode.EXPECTED) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save Snapshot to Compare vs Actual Later")
                            }
                        }
                    }

                    if (state.forecastSnapshots.isNotEmpty()) {
                        item {
                            SectionHeader(title = "Projected vs Actual Snapshots")
                            state.forecastSnapshots.take(3).forEach { snap ->
                                val diff = state.summary.availableCash - snap.projectedEndingCash
                                EditorialCard {
                                    Text("${snap.horizonDays}-Day ${snap.resolvedMode.label}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Projected: ${LocaleFormatter.formatMoney(snap.projectedEndingCash, cur)} • Current Cash: ${LocaleFormatter.formatMoney(state.summary.availableCash, cur)} (Diff ${LocaleFormatter.formatMoney(diff, cur, showPlusSign = true)})",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        SectionHeader(
                            title = "Financial Intelligence",
                            subtitle = "Evidence-backed pattern detection",
                            trailing = {
                                Button(
                                    onClick = { onExplainInsightsWithAi(state.health, state.insights) },
                                    modifier = Modifier.testTag("summarize_insights_ai_button")
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Explain")
                                }
                            }
                        )
                    }

                    item {
                        AiExplanationPanel(state = aiState, title = "Gemini Intelligence Brief")
                    }

                    items(state.insights, key = { it.id }) { insight ->
                        EditorialCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusBadge(
                                    text = insight.confidence.label,
                                    containerColor = if (insight.severityAlert) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = if (insight.severityAlert) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(insight.timePeriod, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(insight.title, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(insight.explanation, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(4.dp))
                            Text("Evidence: ${insight.evidence}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(4.dp))
                            Text("Next step: ${insight.suggestedNextStep}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(4.dp))
                            Text("Sources: ${insight.dataSourcesUsed.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                2 -> {
                    val h = state.health
                    item {
                        EditorialCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("FINANCIAL HEALTH INDEX (v${h.weightsVersion})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${h.overallScore} / 100 • ${h.bandLabel}", style = MaterialTheme.typography.displayMedium)
                                }
                                GlassOutlinedButton(
                                    onClick = { showWeightsDialog = true },
                                    modifier = Modifier.testTag("customize_health_weights_button")
                                ) {
                                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Weights")
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("Data coverage: ${h.dataCoveragePct}%", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(stringResource(R.string.health_disclaimer), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    items(h.dimensions, key = { it.key }) { dim ->
                        val barColor = when {
                            dim.score >= 75 -> glass.positive
                            dim.score >= 50 -> glass.goldAccent
                            else -> glass.negative
                        }
                        val badgeLabel = when {
                            dim.score >= 75 -> "Strong"
                            dim.score >= 50 -> "Moderate"
                            else -> "Focus"
                        }
                        val badgeBg = when {
                            dim.score >= 75 -> MaterialTheme.colorScheme.primaryContainer
                            dim.score >= 50 -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.errorContainer
                        }
                        val badgeFg = when {
                            dim.score >= 75 -> MaterialTheme.colorScheme.onPrimaryContainer
                            dim.score >= 50 -> MaterialTheme.colorScheme.onTertiaryContainer
                            else -> MaterialTheme.colorScheme.onErrorContainer
                        }
                        EditorialCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${dim.name} (${dim.weightPct}%)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusBadge(text = badgeLabel, containerColor = badgeBg, contentColor = badgeFg)
                                    Text("${dim.score}/100", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { (dim.score / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(7.dp),
                                color = barColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(dim.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    item {
                        EditorialCard {
                            if (h.improvingFactors.isNotEmpty()) {
                                Text("Improving Factors", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                h.improvingFactors.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                Spacer(Modifier.height(8.dp))
                            }
                            if (h.reducingFactors.isNotEmpty()) {
                                Text("Pressure Points", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                h.reducingFactors.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                Spacer(Modifier.height(8.dp))
                            }
                            if (h.missingInformation.isNotEmpty()) {
                                Text("Missing Information", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                h.missingInformation.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                Spacer(Modifier.height(8.dp))
                            }
                            Text(h.methodologyNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (showCustomHorizonDialog) {
        var daysStr by remember { mutableStateOf(state.forecastHorizonDays.toString()) }
        GlassAlertDialog(
            onDismissRequest = { showCustomHorizonDialog = false },
            title = { Text("Custom Forecast Horizon") },
            text = {
                GlassTextField(
                    value = daysStr,
                    onValueChange = { daysStr = it },
                    label = { Text("Days (7 to 365)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    daysStr.toIntOrNull()?.let { onUpdateForecastParams(it.coerceIn(7, 365), null, null) }
                    showCustomHorizonDialog = false
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showCustomHorizonDialog = false }) { Text("Cancel") } }
        )
    }

    if (showWeightsDialog) {
        val p = state.profile
        var wCash by remember { mutableStateOf((p?.weightCashFlow ?: 25).toString()) }
        var wSav by remember { mutableStateOf((p?.weightSavings ?: 20).toString()) }
        var wDebt by remember { mutableStateOf((p?.weightDebt ?: 20).toString()) }
        var wSpend by remember { mutableStateOf((p?.weightSpending ?: 15).toString()) }
        var wOblig by remember { mutableStateOf((p?.weightObligations ?: 10).toString()) }
        var wProg by remember { mutableStateOf((p?.weightProgress ?: 10).toString()) }

        val sum = (wCash.toIntOrNull() ?: 0) + (wSav.toIntOrNull() ?: 0) + (wDebt.toIntOrNull() ?: 0) +
            (wSpend.toIntOrNull() ?: 0) + (wOblig.toIntOrNull() ?: 0) + (wProg.toIntOrNull() ?: 0)

        GlassAlertDialog(
            onDismissRequest = { showWeightsDialog = false },
            title = { Text("Configure Health Weights (Total: $sum%)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassTextField(value = wCash, onValueChange = { wCash = it }, label = { Text("Cash-flow stability (%)") }, modifier = Modifier.fillMaxWidth())
                    GlassTextField(value = wSav, onValueChange = { wSav = it }, label = { Text("Savings resilience (%)") }, modifier = Modifier.fillMaxWidth())
                    GlassTextField(value = wDebt, onValueChange = { wDebt = it }, label = { Text("Debt burden (%)") }, modifier = Modifier.fillMaxWidth())
                    GlassTextField(value = wSpend, onValueChange = { wSpend = it }, label = { Text("Spending sustainability (%)") }, modifier = Modifier.fillMaxWidth())
                    GlassTextField(value = wOblig, onValueChange = { wOblig = it.filter { ch -> ch.isDigit() } }, label = { Text("Financial obligations (%)") }, modifier = Modifier.fillMaxWidth())
                    GlassTextField(value = wProg, onValueChange = { wProg = it.filter { ch -> ch.isDigit() } }, label = { Text("Financial progress (%)") }, modifier = Modifier.fillMaxWidth())
                    if (sum != 100) {
                        Text(
                            "Weights must add up to 100% (currently $sum%).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = sum == 100,
                    onClick = {
                        onUpdateHealthWeights(
                            wCash.toIntOrNull() ?: 25,
                            wSav.toIntOrNull() ?: 20,
                            wDebt.toIntOrNull() ?: 20,
                            wSpend.toIntOrNull() ?: 15,
                            wOblig.toIntOrNull() ?: 10,
                            wProg.toIntOrNull() ?: 10,
                            (p?.healthWeightsVersion ?: 1) + 1
                        )
                        showWeightsDialog = false
                    }
                ) { Text("Save (v${(p?.healthWeightsVersion ?: 1) + 1})") }
            },
            dismissButton = { TextButton(onClick = { showWeightsDialog = false }) { Text("Cancel") } }
        )
    }
}
