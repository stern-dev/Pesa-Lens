package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.engine.CompoundMilestoneRow
import com.example.domain.engine.CompoundProjectionEngine
import com.example.domain.engine.CompoundProjectionInput
import com.example.domain.engine.CompoundProjectionResult
import com.example.domain.engine.LocaleFormatter
import com.example.ui.theme.PesaLensThemeTokens
import java.util.Locale
import kotlin.math.roundToInt

enum class CompoundScheduleGranularity(val label: String) {
    MONTHLY("Monthly"),
    ANNUAL("Annual")
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.compoundCalculatorSectionItems(
    input: CompoundProjectionInput,
    result: CompoundProjectionResult,
    granularity: CompoundScheduleGranularity,
    showAllMonths: Boolean,
    currencyCode: String,
    localeTag: String,
    onUpdateInput: (CompoundProjectionInput) -> Unit,
    onSelectGranularity: (CompoundScheduleGranularity) -> Unit,
    onToggleShowAllMonths: () -> Unit,
    onCreateGoalFromProjection: (CompoundProjectionResult) -> Unit,
    onExportCsv: (CompoundProjectionResult) -> Unit
) {
    item(key = "compound_calc_header") {
        Spacer(Modifier.height(6.dp))
        SectionHeader(
            title = "Compound Interest & Savings",
            subtitle = "Compounded monthly with end-of-month deposits"
        )
    }

    item(key = "compound_calc_controls") {
        CompoundCalculatorInputsCard(
            input = input,
            currencyCode = currencyCode,
            onUpdateInput = onUpdateInput
        )
    }

    item(key = "compound_calc_projection_hero") {
        CompoundProjectionSummaryCard(
            result = result,
            currencyCode = currencyCode,
            localeTag = localeTag,
            onCreateGoal = { onCreateGoalFromProjection(result) },
            onExportCsv = { onExportCsv(result) }
        )
    }

    item(key = "compound_calc_chart") {
        EditorialCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Wealth Growth Trajectory",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                StatusBadge(
                    text = "${result.input.years}Y (${result.totalMonths} mo)",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Spacer(Modifier.height(10.dp))
            CompoundProjectionChart(schedule = result.monthlySchedule)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Start: ${LocaleFormatter.formatMoney(result.input.initialPrincipal, currencyCode, localeTag = localeTag)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Year ${result.input.years}: ${LocaleFormatter.formatMoney(result.finalBalance, currencyCode, localeTag = localeTag)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = PesaLensThemeTokens.glass.positive
                )
            }
        }
    }

    item(key = "compound_calc_schedule_controls") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Milestone Breakdown",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (granularity == CompoundScheduleGranularity.MONTHLY) {
                        "Month-by-month deposits, interest & running balance"
                    } else {
                        "Year-end milestone snapshots"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CompoundScheduleGranularity.entries.forEach { g ->
                    GlassFilterChip(
                        selected = granularity == g,
                        onClick = { onSelectGranularity(g) },
                        label = { Text(g.label) },
                        modifier = Modifier.testTag("compound_granularity_${g.name.lowercase()}")
                    )
                }
            }
        }
    }

    val baseRows = if (granularity == CompoundScheduleGranularity.MONTHLY) {
        result.monthlySchedule
    } else {
        result.yearlyMilestones
    }
    val visibleRows = if (granularity == CompoundScheduleGranularity.MONTHLY && !showAllMonths && baseRows.size > 12) {
        baseRows.take(12)
    } else {
        baseRows
    }

    items(visibleRows, key = { "milestone_${granularity.name}_${it.monthIndex}" }) { row ->
        CompoundMilestoneRowCard(
            row = row,
            isAnnualView = granularity == CompoundScheduleGranularity.ANNUAL,
            currencyCode = currencyCode,
            localeTag = localeTag
        )
    }

    if (granularity == CompoundScheduleGranularity.MONTHLY && baseRows.size > 12) {
        item(key = "compound_calc_expand_months") {
            TextButton(
                onClick = onToggleShowAllMonths,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("compound_toggle_all_months")
            ) {
                Icon(
                    imageVector = if (showAllMonths) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (showAllMonths) {
                        "Show First 12 Months Only"
                    } else {
                        "Show All ${baseRows.size} Months"
                    }
                )
            }
        }
    }
}

@Composable
private fun CompoundCalculatorInputsCard(
    input: CompoundProjectionInput,
    currencyCode: String,
    onUpdateInput: (CompoundProjectionInput) -> Unit
) {
    val scale = remember(currencyCode) {
        when (currencyCode.uppercase(Locale.US)) {
            "UGX" -> 25f
            "TZS" -> 20f
            "USD" -> 0.01f
            else -> 1f
        }
    }
    val principalSliderMax = 500_000f * scale
    val monthlySliderMax = 100_000f * scale

    var principalText by remember { mutableStateOf(input.initialPrincipal.toLong().toString()) }
    var monthlyText by remember { mutableStateOf(input.monthlyContribution.toLong().toString()) }
    var rateText by remember { mutableStateOf(String.format(Locale.US, "%.1f", input.annualRatePct)) }
    var principalFocused by remember { mutableStateOf(false) }
    var monthlyFocused by remember { mutableStateOf(false) }
    var rateFocused by remember { mutableStateOf(false) }

    LaunchedEffect(input.initialPrincipal) {
        if (!principalFocused) principalText = input.initialPrincipal.toLong().toString()
    }
    LaunchedEffect(input.monthlyContribution) {
        if (!monthlyFocused) monthlyText = input.monthlyContribution.toLong().toString()
    }
    LaunchedEffect(input.annualRatePct) {
        if (!rateFocused) rateText = String.format(Locale.US, "%.1f", input.annualRatePct)
    }

    EditorialCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlassTextField(
                value = principalText,
                onValueChange = { raw ->
                    principalText = raw
                    raw.replace(",", "").toDoubleOrNull()?.let { parsed ->
                        onUpdateInput(input.copy(initialPrincipal = parsed.coerceAtLeast(0.0)))
                    }
                },
                label = { Text("Initial Principal ($currencyCode)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { principalFocused = it.isFocused }
                    .testTag("compound_principal_input")
            )
            GlassTextField(
                value = monthlyText,
                onValueChange = { raw ->
                    monthlyText = raw
                    raw.replace(",", "").toDoubleOrNull()?.let { parsed ->
                        onUpdateInput(input.copy(monthlyContribution = parsed.coerceAtLeast(0.0)))
                    }
                },
                label = { Text("Monthly Deposit ($currencyCode)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { monthlyFocused = it.isFocused }
                    .testTag("compound_monthly_input")
            )
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = "Starting Deposit Slider",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = input.initialPrincipal.toFloat().coerceIn(0f, principalSliderMax),
            onValueChange = { v ->
                val snapped = ((v / (1_000f * scale)).roundToInt() * (1_000f * scale)).toDouble()
                onUpdateInput(input.copy(initialPrincipal = snapped))
            },
            valueRange = 0f..principalSliderMax,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.primaryContainer
            ),
            modifier = Modifier.testTag("compound_principal_slider")
        )

        Text(
            text = "Monthly Contribution Slider",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = input.monthlyContribution.toFloat().coerceIn(0f, monthlySliderMax),
            onValueChange = { v ->
                val snapped = ((v / (500f * scale)).roundToInt() * (500f * scale)).toDouble()
                onUpdateInput(input.copy(monthlyContribution = snapped))
            },
            valueRange = 0f..monthlySliderMax,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.primaryContainer
            ),
            modifier = Modifier.testTag("compound_monthly_slider")
        )

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassTextField(
                value = rateText,
                onValueChange = { raw ->
                    rateText = raw
                    raw.replace(",", "").toDoubleOrNull()?.let { parsed ->
                        onUpdateInput(input.copy(annualRatePct = parsed.coerceIn(0.0, 100.0)))
                    }
                },
                label = { Text("Annual Rate (% p.a.)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { rateFocused = it.isFocused }
                    .testTag("compound_rate_input")
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Horizon: ${input.years} Year(s)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Slider(
                    value = input.years.toFloat(),
                    onValueChange = { v ->
                        onUpdateInput(input.copy(years = v.roundToInt().coerceIn(1, 30)))
                    },
                    valueRange = 1f..30f,
                    steps = 28,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    modifier = Modifier.testTag("compound_years_slider")
                )
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(1, 3, 5, 10, 15, 20)) { yrs ->
                GlassFilterChip(
                    selected = input.years == yrs,
                    onClick = { onUpdateInput(input.copy(years = yrs)) },
                    label = { Text("${yrs}Y") },
                    modifier = Modifier.testTag("compound_year_chip_$yrs")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompoundProjectionSummaryCard(
    result: CompoundProjectionResult,
    currencyCode: String,
    localeTag: String,
    onCreateGoal: () -> Unit,
    onExportCsv: () -> Unit
) {
    val glass = PesaLensThemeTokens.glass
    EditorialCard(
        gradientColors = listOf(glass.heroStart, glass.heroMid, glass.heroEnd),
        showKenyanRibbon = true,
        showShieldWatermark = true
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Projected Balance (${result.input.years} Years)",
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.heroInk.copy(alpha = 0.78f)
                )
                Spacer(Modifier.height(2.dp))
                MoneyAmountText(
                    formatted = LocaleFormatter.formatMoney(result.finalBalance, currencyCode, localeTag = localeTag),
                    isDisplay = true,
                    color = glass.heroInk
                )
            }
            StatusBadge(
                text = String.format(Locale.US, "%.2fx Growth", result.growthMultiple),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Total Contributions",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.heroInk.copy(alpha = 0.72f)
                )
                MoneyAmountText(
                    formatted = LocaleFormatter.formatMoney(result.totalPrincipalContributed, currencyCode, localeTag = localeTag),
                    color = glass.heroInk
                )
            }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(
                    text = "Compound Interest Earned",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.heroInk.copy(alpha = 0.72f)
                )
                MoneyAmountText(
                    formatted = LocaleFormatter.formatMoney(result.totalInterestEarned, currencyCode, localeTag = localeTag),
                    color = glass.positive
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusBadge(
                text = String.format(Locale.US, "%.0f%% Interest Share", result.interestSharePct),
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            )
            result.interestCrossedContributionMonth?.let { m ->
                StatusBadge(
                    text = "Interest > Deposit @ Mo $m",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            result.doubledPrincipalMonth?.let { m ->
                StatusBadge(
                    text = "2x Principal @ Mo $m",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onCreateGoal,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("compound_create_goal_button")
            ) {
                Icon(Icons.Rounded.AddTask, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Create Goal")
            }
            OutlinedButton(
                onClick = onExportCsv,
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = glass.heroInk.copy(alpha = 0.14f),
                    contentColor = glass.heroInk
                ),
                border = BorderStroke(1.dp, glass.glassRimBorder.copy(alpha = 0.65f)),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("compound_export_csv_button")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export CSV")
            }
        }
    }
}

@Composable
private fun CompoundProjectionChart(
    schedule: List<CompoundMilestoneRow>,
    modifier: Modifier = Modifier
) {
    val glass = PesaLensThemeTokens.glass
    val balanceColor = glass.positive
    val principalColor = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    val sampled = remember(schedule) {
        if (schedule.size <= 36) schedule
        else {
            val step = (schedule.size - 1) / 35.0
            (0..35).map { i -> schedule[(i * step).roundToInt().coerceIn(0, schedule.lastIndex)] }.distinctBy { it.monthIndex }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChartLegendDot(color = balanceColor, label = "Total Balance")
            ChartLegendDot(color = principalColor, label = "Principal Contributed")
        }
        Spacer(Modifier.height(10.dp))

        if (sampled.isNotEmpty()) {
            val maxVal = sampled.maxOf { it.endingBalance }.coerceAtLeast(1.0)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
            ) {
                val w = size.width
                val h = size.height
                fun yFor(v: Double): Float = (h - (v / maxVal) * (h - 14f) - 7f).toFloat()

                drawLine(gridColor.copy(alpha = 0.55f), Offset(0f, h - 2f), Offset(w, h - 2f), strokeWidth = 1.5f)
                drawLine(gridColor.copy(alpha = 0.30f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1f)

                val balancePath = Path()
                val areaPath = Path()
                val principalPath = Path()

                sampled.forEachIndexed { idx, row ->
                    val x = if (sampled.size == 1) w else (idx.toFloat() / (sampled.size - 1)) * w
                    val yBal = yFor(row.endingBalance)
                    val yPrin = yFor(row.cumulativePrincipal)
                    if (idx == 0) {
                        balancePath.moveTo(x, yBal)
                        principalPath.moveTo(x, yPrin)
                        areaPath.moveTo(x, yBal)
                    } else {
                        balancePath.lineTo(x, yBal)
                        principalPath.lineTo(x, yPrin)
                        areaPath.lineTo(x, yBal)
                    }
                }
                for (idx in sampled.indices.reversed()) {
                    val x = if (sampled.size == 1) w else (idx.toFloat() / (sampled.size - 1)) * w
                    areaPath.lineTo(x, yFor(sampled[idx].cumulativePrincipal))
                }
                areaPath.close()

                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            balanceColor.copy(alpha = 0.28f),
                            balanceColor.copy(alpha = 0.04f)
                        )
                    )
                )
                drawPath(principalPath, color = principalColor, style = Stroke(width = 4f, cap = StrokeCap.Round))
                drawPath(balancePath, color = balanceColor, style = Stroke(width = 5.5f, cap = StrokeCap.Round))
            }
        }
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CompoundMilestoneRowCard(
    row: CompoundMilestoneRow,
    isAnnualView: Boolean,
    currencyCode: String,
    localeTag: String
) {
    val isYearEnd = row.monthOfYear == 12
    EditorialCard(
        containerColor = if (isYearEnd) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        } else {
            PesaLensThemeTokens.glass.glassSurface
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (isYearEnd || isAnnualView) {
                    Icon(
                        imageVector = Icons.Rounded.TrendingUp,
                        contentDescription = null,
                        tint = PesaLensThemeTokens.glass.positive,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Column {
                    Text(
                        text = if (isAnnualView) "Year ${row.yearNumber} (Mo ${row.monthIndex})" else "Month ${row.monthIndex} • Y${row.yearNumber} M${row.monthOfYear}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isYearEnd) FontWeight.SemiBold else FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Deposit ${LocaleFormatter.formatMoney(row.contribution, currencyCode, localeTag = localeTag)} • Month Interest +${LocaleFormatter.formatMoney(row.interestEarned, currencyCode, localeTag = localeTag)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                MoneyAmountText(
                    formatted = LocaleFormatter.formatMoney(row.endingBalance, currencyCode, localeTag = localeTag)
                )
                Text(
                    text = "Total Int: ${LocaleFormatter.formatMoney(row.cumulativeInterest, currencyCode, localeTag = localeTag)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = PesaLensThemeTokens.glass.positive
                )
            }
        }
    }
}
