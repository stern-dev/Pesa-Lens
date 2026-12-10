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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.InterestMethod
import com.example.data.model.SavedSimulation
import com.example.data.model.SimulationTemplate
import com.example.data.model.SimulationVerdict
import com.example.domain.ai.AiExplanationState
import com.example.domain.engine.DecisionSimulationInput
import com.example.domain.engine.DecisionSimulationResult
import com.example.domain.engine.IntelligenceHealthAndDecisionEngine
import com.example.domain.engine.LocaleFormatter
import com.example.ui.PesaLensUiState
import com.example.ui.components.AiExplanationPanel
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EditorialCard
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.GlassOutlinedButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.GlassTonalButton
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.PesaLensThemeTokens
import kotlin.math.roundToInt

@Composable
fun DecisionRoomScreen(
    state: PesaLensUiState.Ready,
    input: DecisionSimulationInput,
    comparisonA: DecisionSimulationResult?,
    comparisonB: DecisionSimulationResult?,
    aiState: AiExplanationState,
    onSelectTemplate: (SimulationTemplate) -> Unit,
    onUpdateInput: ((DecisionSimulationInput) -> DecisionSimulationInput) -> Unit,
    onSaveScenario: (DecisionSimulationResult, DecisionSimulationInput) -> Unit,
    onLoadSaved: (SavedSimulation) -> Unit,
    onPinA: (DecisionSimulationResult) -> Unit,
    onPinB: (DecisionSimulationResult) -> Unit,
    onExplainWithAi: (DecisionSimulationResult, String) -> Unit,
    onDeleteSaved: (String) -> Unit
) {
    val cur = state.locale.currencyCode
    val scale = remember(cur) {
        when (cur.uppercase()) {
            "UGX" -> 25f
            "TZS" -> 20f
            "USD" -> 0.015f
            else -> 1f
        }
    }
    var deletingSimulation by remember { mutableStateOf<SavedSimulation?>(null) }

    val result = remember(input, state.summary, state.debts, cur) {
        IntelligenceHealthAndDecisionEngine.runDecisionSimulation(
            input = input,
            summary = state.summary,
            debts = state.debts,
            currencyCode = cur
        )
    }

    val glass = PesaLensThemeTokens.glass
    val verdictBadgeBg = when (result.verdict) {
        SimulationVerdict.AFFORDABLE -> MaterialTheme.colorScheme.primaryContainer
        SimulationVerdict.CAUTION -> MaterialTheme.colorScheme.tertiaryContainer
        SimulationVerdict.STRAINED -> MaterialTheme.colorScheme.errorContainer
    }
    val verdictBadgeFg = when (result.verdict) {
        SimulationVerdict.AFFORDABLE -> MaterialTheme.colorScheme.onPrimaryContainer
        SimulationVerdict.CAUTION -> MaterialTheme.colorScheme.onTertiaryContainer
        SimulationVerdict.STRAINED -> MaterialTheme.colorScheme.onErrorContainer
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Decision Room",
                subtitle = "Simulate cash, surplus & runway via sliders or exact amounts"
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SimulationTemplate.entries) { tpl ->
                    GlassFilterChip(
                        selected = input.template == tpl,
                        onClick = { onSelectTemplate(tpl) },
                        label = { Text(tpl.label) },
                        modifier = Modifier.testTag("template_chip_${tpl.name.lowercase()}")
                    )
                }
            }
        }

        // Interactive Parameters Card
        item {
            EditorialCard {
                Text(input.template.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                GlassTextField(
                    value = input.title,
                    onValueChange = { v -> onUpdateInput { it.copy(title = v) } },
                    label = { Text("Scenario Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))

                when (input.template) {
                    SimulationTemplate.PURCHASE_AFFORDABILITY -> {
                        NumericSliderParam(
                            label = "Purchase Price",
                            unitHint = cur,
                            valueText = LocaleFormatter.formatMoney(input.primaryAmount, cur),
                            value = input.primaryAmount,
                            range = (5_000f * scale)..(500_000f * scale),
                            onChange = { v ->
                                val clamped = v.coerceAtLeast(0.0)
                                onUpdateInput {
                                    it.copy(
                                        primaryAmount = clamped,
                                        secondaryAmount = it.secondaryAmount.coerceAtMost(clamped)
                                    )
                                }
                            }
                        )
                        NumericSliderParam(
                            label = "Upfront Cash Deposit",
                            unitHint = cur,
                            valueText = LocaleFormatter.formatMoney(input.secondaryAmount, cur),
                            value = input.secondaryAmount,
                            range = 0f..input.primaryAmount.toFloat().coerceAtLeast(1_000f * scale),
                            onChange = { v ->
                                onUpdateInput {
                                    it.copy(secondaryAmount = v.coerceIn(0.0, it.primaryAmount.coerceAtLeast(0.0)))
                                }
                            }
                        )
                        NumericSliderParam(
                            label = "Installment Term",
                            unitHint = "mo",
                            valueText = "${input.durationMonths} months",
                            value = input.durationMonths.toDouble(),
                            range = 1f..36f,
                            isInteger = true,
                            onChange = { v -> onUpdateInput { it.copy(durationMonths = v.roundToInt().coerceIn(1, 360)) } }
                        )
                        NumericSliderParam(
                            label = "Financing Interest Rate",
                            unitHint = "%",
                            valueText = "${formatRate(input.interestRatePct)}% p.a.",
                            value = input.interestRatePct,
                            range = 0f..40f,
                            onChange = { v -> onUpdateInput { it.copy(interestRatePct = v.coerceIn(0.0, 200.0)) } }
                        )
                    }

                    SimulationTemplate.LOAN_SIMULATOR -> {
                        NumericSliderParam(
                            label = "Loan Principal",
                            unitHint = cur,
                            valueText = LocaleFormatter.formatMoney(input.primaryAmount, cur),
                            value = input.primaryAmount,
                            range = (5_000f * scale)..(1_000_000f * scale),
                            onChange = { v -> onUpdateInput { it.copy(primaryAmount = v.coerceAtLeast(0.0)) } }
                        )
                        NumericSliderParam(
                            label = "Annual Interest Rate",
                            unitHint = "%",
                            valueText = "${formatRate(input.interestRatePct)}% p.a.",
                            value = input.interestRatePct,
                            range = 0f..48f,
                            onChange = { v -> onUpdateInput { it.copy(interestRatePct = v.coerceIn(0.0, 200.0)) } }
                        )
                        NumericSliderParam(
                            label = "Loan Duration",
                            unitHint = "mo",
                            valueText = "${input.durationMonths} months",
                            value = input.durationMonths.toDouble(),
                            range = 1f..60f,
                            isInteger = true,
                            onChange = { v -> onUpdateInput { it.copy(durationMonths = v.roundToInt().coerceIn(1, 360)) } }
                        )
                        NumericSliderParam(
                            label = "Extra Monthly Repayment",
                            unitHint = cur,
                            valueText = LocaleFormatter.formatMoney(input.secondaryAmount, cur),
                            value = input.secondaryAmount,
                            range = 0f..(50_000f * scale),
                            onChange = { v -> onUpdateInput { it.copy(secondaryAmount = v.coerceAtLeast(0.0)) } }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InterestMethod.entries.forEach { method ->
                                GlassFilterChip(
                                    selected = input.interestMethod == method,
                                    onClick = { onUpdateInput { it.copy(interestMethod = method) } },
                                    label = { Text(method.label) }
                                )
                            }
                        }
                    }

                    SimulationTemplate.INCOME_SHOCK -> {
                        NumericSliderParam(
                            label = "Income Reduction",
                            unitHint = "%",
                            valueText = "-${input.primaryAmount.roundToInt()}%",
                            value = input.primaryAmount,
                            range = 5f..100f,
                            isInteger = true,
                            onChange = { v -> onUpdateInput { it.copy(primaryAmount = v.coerceIn(0.0, 100.0)) } }
                        )
                        NumericSliderParam(
                            label = "Shock Duration",
                            unitHint = "mo",
                            valueText = "${input.durationMonths} months",
                            value = input.durationMonths.toDouble(),
                            range = 1f..18f,
                            isInteger = true,
                            onChange = { v -> onUpdateInput { it.copy(durationMonths = v.roundToInt().coerceIn(1, 120)) } }
                        )
                        NumericSliderParam(
                            label = "Monthly Expense Cutback",
                            unitHint = cur,
                            valueText = LocaleFormatter.formatMoney(input.secondaryAmount, cur),
                            value = input.secondaryAmount,
                            range = 0f..(80_000f * scale),
                            onChange = { v -> onUpdateInput { it.copy(secondaryAmount = v.coerceAtLeast(0.0)) } }
                        )
                    }

                    SimulationTemplate.EXPENSE_CHANGE -> {
                        NumericSliderParam(
                            label = "Monthly Cost Shift (+Increase / -Cut)",
                            unitHint = cur,
                            valueText = LocaleFormatter.formatMoney(input.primaryAmount, cur, showPlusSign = true),
                            value = input.primaryAmount,
                            range = (-30_000f * scale)..(50_000f * scale),
                            allowNegative = true,
                            onChange = { v -> onUpdateInput { it.copy(primaryAmount = v) } }
                        )
                        NumericSliderParam(
                            label = "Horizon",
                            unitHint = "mo",
                            valueText = "${input.durationMonths} months",
                            value = input.durationMonths.toDouble(),
                            range = 1f..36f,
                            isInteger = true,
                            onChange = { v -> onUpdateInput { it.copy(durationMonths = v.roundToInt().coerceIn(1, 120)) } }
                        )
                    }

                    SimulationTemplate.EMERGENCY_FUND -> {
                        NumericSliderParam(
                            label = "Target Essential Months",
                            unitHint = "mo",
                            valueText = "${input.primaryAmount.roundToInt()} months",
                            value = input.primaryAmount,
                            range = 1f..12f,
                            isInteger = true,
                            onChange = { v -> onUpdateInput { it.copy(primaryAmount = v.coerceIn(1.0, 60.0)) } }
                        )
                        NumericSliderParam(
                            label = "Monthly Contribution",
                            unitHint = cur,
                            valueText = LocaleFormatter.formatMoney(input.secondaryAmount, cur),
                            value = input.secondaryAmount,
                            range = (1_000f * scale)..(100_000f * scale),
                            onChange = { v -> onUpdateInput { it.copy(secondaryAmount = v.coerceAtLeast(0.0)) } }
                        )
                    }

                    SimulationTemplate.EARLY_DEBT_PAYOFF -> {
                        NumericSliderParam(
                            label = "Extra Monthly Payment",
                            unitHint = cur,
                            valueText = LocaleFormatter.formatMoney(input.primaryAmount, cur),
                            value = input.primaryAmount,
                            range = 0f..(60_000f * scale),
                            onChange = { v -> onUpdateInput { it.copy(primaryAmount = v.coerceAtLeast(0.0)) } }
                        )
                        NumericSliderParam(
                            label = "Immediate Lump-Sum Paydown",
                            unitHint = cur,
                            valueText = LocaleFormatter.formatMoney(input.secondaryAmount, cur),
                            value = input.secondaryAmount,
                            range = 0f..(200_000f * scale),
                            onChange = { v -> onUpdateInput { it.copy(secondaryAmount = v.coerceAtLeast(0.0)) } }
                        )
                    }
                }
            }
        }

        // Deterministic Outcome Card
        item {
            val outcomeRim = when (result.verdict) {
                SimulationVerdict.AFFORDABLE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                SimulationVerdict.CAUTION -> glass.goldAccent.copy(alpha = 0.65f)
                SimulationVerdict.STRAINED -> glass.negative.copy(alpha = 0.65f)
            }
            EditorialCard(borderColor = outcomeRim) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Calculated Impact", style = MaterialTheme.typography.titleMedium)
                    StatusBadge(
                        text = result.verdict.label,
                        containerColor = verdictBadgeBg,
                        contentColor = verdictBadgeFg
                    )
                }
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Post-Move Cash", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        MoneyAmountText(formatted = LocaleFormatter.formatMoney(result.postMoveCash, cur), color = MaterialTheme.colorScheme.onSurface)
                        Text("Was ${LocaleFormatter.formatMoney(result.baselineCash, cur)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text("Monthly Surplus After", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        MoneyAmountText(formatted = LocaleFormatter.formatMoney(result.postMoveMonthlySurplus, cur), color = MaterialTheme.colorScheme.onSurface)
                        Text("Delta ${LocaleFormatter.formatMoney(result.monthlySurplusDelta, cur, showPlusSign = true)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Emergency Runway: ${String.format(java.util.Locale.US, "%.1f", result.baselineRunwayMonths)} mo -> ${String.format(java.util.Locale.US, "%.1f", result.newRunwayMonths)} mo",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (result.interestSaved > 0.0 || result.monthsSaved > 0) {
                    Text(
                        text = "Interest saved: ${LocaleFormatter.formatMoney(result.interestSaved, cur)} • Months saved/needed: ${result.monthsSaved}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(8.dp))
                Text("Assumptions Used:", style = MaterialTheme.typography.labelMedium)
                result.assumptionsUsed.forEach { a ->
                    Text("• $a", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onExplainWithAi(result, cur) },
                        modifier = Modifier.weight(1f).testTag("explain_decision_ai_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Explain with AI")
                    }
                    GlassTonalButton(
                        onClick = { onSaveScenario(result, input) },
                        modifier = Modifier.weight(1f).testTag("save_scenario_button")
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Scenario")
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassOutlinedButton(onClick = { onPinA(result) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pin as A")
                    }
                    GlassOutlinedButton(onClick = { onPinB(result) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pin as B")
                    }
                }
            }
        }

        // On-Device Scenario Analysis Panel
        item {
            AiExplanationPanel(
                state = aiState,
                title = "On-Device Scenario Analysis"
            )
        }

        // Side-by-Side Comparison Matrix
        if (comparisonA != null || comparisonB != null) {
            item {
                SectionHeader(title = "Side-by-Side Comparison")
                EditorialCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ComparisonColumn(
                            slotTitle = "Scenario A",
                            res = comparisonA,
                            cur = cur,
                            badgeContainer = MaterialTheme.colorScheme.primaryContainer,
                            badgeContent = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        ComparisonColumn(
                            slotTitle = "Scenario B",
                            res = comparisonB,
                            cur = cur,
                            badgeContainer = MaterialTheme.colorScheme.tertiaryContainer,
                            badgeContent = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Saved Simulations History
        if (state.savedSimulations.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Saved Decision History",
                    subtitle = "Reload past scenarios into the simulator or remove old runs"
                )
            }
            items(state.savedSimulations, key = { it.id }) { sim ->
                val badgeBg = when (sim.resolvedVerdict) {
                    SimulationVerdict.AFFORDABLE -> MaterialTheme.colorScheme.primaryContainer
                    SimulationVerdict.CAUTION -> MaterialTheme.colorScheme.tertiaryContainer
                    SimulationVerdict.STRAINED -> MaterialTheme.colorScheme.errorContainer
                }
                val badgeFg = when (sim.resolvedVerdict) {
                    SimulationVerdict.AFFORDABLE -> MaterialTheme.colorScheme.onPrimaryContainer
                    SimulationVerdict.CAUTION -> MaterialTheme.colorScheme.onTertiaryContainer
                    SimulationVerdict.STRAINED -> MaterialTheme.colorScheme.onErrorContainer
                }
                EditorialCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sim.title, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            StatusBadge(
                                text = "${sim.resolvedTemplate.label} • ${sim.resolvedVerdict.label}",
                                containerColor = badgeBg,
                                contentColor = badgeFg
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { onLoadSaved(sim) },
                                modifier = Modifier.testTag("load_saved_sim_${sim.id}")
                            ) {
                                Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Load")
                            }
                            IconButton(onClick = { deletingSimulation = sim }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete simulation", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(sim.assumptionsSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Cash impact: ${LocaleFormatter.formatMoney(sim.cashImpact, cur, showPlusSign = true)} • Surplus delta: ${LocaleFormatter.formatMoney(sim.monthlySurplusDelta, cur, showPlusSign = true)}/mo",
                        style = MaterialTheme.typography.labelSmall
                    )
                    if (!sim.aiExplanation.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "AI Note: ${sim.aiExplanation}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    deletingSimulation?.let { sim ->
        ConfirmDeleteDialog(
            title = "Delete Saved Scenario",
            message = "Remove '${sim.title}' from Decision Room history?",
            onConfirm = {
                onDeleteSaved(sim.id)
                deletingSimulation = null
            },
            onDismiss = { deletingSimulation = null }
        )
    }
}

private fun formatForInput(value: Double, isInteger: Boolean): String {
    return if (isInteger) {
        value.roundToInt().toString()
    } else if (value == value.roundToInt().toDouble()) {
        value.roundToInt().toString()
    } else {
        String.format(java.util.Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}

private fun formatRate(rate: Double): String {
    return if (rate == rate.roundToInt().toDouble()) rate.roundToInt().toString()
    else String.format(java.util.Locale.US, "%.1f", rate)
}

@Composable
private fun NumericSliderParam(
    label: String,
    unitHint: String,
    valueText: String,
    value: Double,
    range: ClosedFloatingPointRange<Float>,
    isInteger: Boolean = false,
    allowNegative: Boolean = false,
    onChange: (Double) -> Unit
) {
    var textValue by remember(label) { mutableStateOf(formatForInput(value, isInteger)) }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(value, isFocused) {
        if (!isFocused) {
            val currentParsed = textValue.replace(",", "").toDoubleOrNull()
            if (currentParsed == null || kotlin.math.abs(currentParsed - value) > 0.005) {
                textValue = formatForInput(value, isInteger)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            MoneyAmountText(formatted = valueText, color = MaterialTheme.colorScheme.onSurface)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Slider(
                value = value.toFloat().coerceIn(range.start, range.endInclusive),
                onValueChange = { sliderVal ->
                    val snapped = if (isInteger) sliderVal.roundToInt().toDouble() else (sliderVal / 1f).toDouble()
                    textValue = formatForInput(snapped, isInteger)
                    onChange(snapped)
                },
                valueRange = range,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
            GlassTextField(
                value = textValue,
                onValueChange = { raw ->
                    textValue = raw
                    val parsed = raw.replace(",", "").trim().toDoubleOrNull()
                    if (parsed != null && (allowNegative || parsed >= 0.0)) {
                        onChange(parsed)
                    }
                },
                singleLine = true,
                label = { Text(unitHint) },
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (isInteger && !allowNegative) KeyboardType.Number else KeyboardType.Decimal
                ),
                modifier = Modifier
                    .width(118.dp)
                    .onFocusChanged { isFocused = it.isFocused }
            )
        }
    }
}

@Composable
private fun ComparisonColumn(
    slotTitle: String,
    res: DecisionSimulationResult?,
    cur: String,
    badgeContainer: Color,
    badgeContent: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        StatusBadge(
            text = slotTitle,
            containerColor = badgeContainer,
            contentColor = badgeContent
        )
        if (res == null) {
            Text("Tap Pin to compare", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(res.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
            Text(res.verdict.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Cash: ${LocaleFormatter.formatCompactMoney(res.postMoveCash, cur)}", style = MaterialTheme.typography.bodySmall)
            Text("Surplus: ${LocaleFormatter.formatCompactMoney(res.postMoveMonthlySurplus, cur)}/mo", style = MaterialTheme.typography.bodySmall)
            Text("Runway: ${String.format(java.util.Locale.US, "%.1f", res.newRunwayMonths)} mo", style = MaterialTheme.typography.bodySmall)
        }
    }
}
