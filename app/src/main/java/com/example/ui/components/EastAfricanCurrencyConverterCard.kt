package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FinancialAccount
import com.example.domain.engine.EastAfricanCurrency
import com.example.domain.engine.EastAfricanFxEngine
import com.example.domain.engine.FxRateSource
import com.example.domain.engine.FxRatesSnapshot
import com.example.domain.engine.LocaleFormatter
import com.example.domain.engine.TransactionPrefill
import com.example.ui.theme.PesaLensThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EastAfricanCurrencyConverterCard(
    snapshot: FxRatesSnapshot,
    accounts: List<FinancialAccount>,
    workspaceCurrencyCode: String,
    datePattern: String,
    timezoneId: String,
    onRefreshRates: () -> Unit,
    onSaveCustomRate: (EastAfricanCurrency, EastAfricanCurrency, Double) -> Unit,
    onResetCustomRate: (EastAfricanCurrency, EastAfricanCurrency) -> Unit,
    onRecordTransaction: (TransactionPrefill) -> Unit
) {
    val glass = PesaLensThemeTokens.glass
    val defaultTo = remember(workspaceCurrencyCode) {
        EastAfricanCurrency.fromCode(workspaceCurrencyCode) ?: EastAfricanCurrency.KES
    }
    val defaultFrom = remember(defaultTo) {
        if (defaultTo == EastAfricanCurrency.TZS) EastAfricanCurrency.KES else EastAfricanCurrency.TZS
    }

    var fromCurrency by remember { mutableStateOf(defaultFrom) }
    var toCurrency by remember { mutableStateOf(defaultTo) }
    var amountInput by remember { mutableStateOf("10000") }
    var showRateEditor by remember { mutableStateOf(false) }
    var customRateInput by remember { mutableStateOf("") }

    val conversion = remember(amountInput, fromCurrency, toCurrency, snapshot) {
        EastAfricanFxEngine.convert(
            rawAmount = amountInput,
            from = fromCurrency,
            to = toCurrency,
            snapshot = snapshot
        )
    }

    val badgeColors = when (conversion.source) {
        FxRateSource.LIVE -> glass.positive.copy(alpha = 0.18f) to glass.positive
        FxRateSource.CUSTOM -> glass.goldAccent.copy(alpha = 0.22f) to MaterialTheme.colorScheme.onSurface
        FxRateSource.CACHED -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        FxRateSource.OFFLINE_BASELINE -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    EditorialCard(
        containerColor = glass.glassSurface,
        borderColor = glass.glassRimBorder,
        modifier = Modifier.testTag("east_african_fx_card")
    ) {
        // Header: icon + title + rate provenance badge + refresh action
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
                    imageVector = Icons.Rounded.CurrencyExchange,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = stringResource(R.string.fx_converter_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.fx_converter_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StatusBadge(
                    text = conversion.source.label,
                    containerColor = badgeColors.first,
                    contentColor = badgeColors.second
                )
                IconButton(
                    onClick = onRefreshRates,
                    enabled = !snapshot.isRefreshing,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("fx_refresh_button")
                ) {
                    if (snapshot.isRefreshing) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.fx_refresh_rates_cd),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Amount Input
        GlassTextField(
            value = amountInput,
            onValueChange = { raw ->
                val filtered = raw.filter { it.isDigit() || it == '.' || it == ',' }
                amountInput = filtered
            },
            label = { Text("Amount (${fromCurrency.code} • ${fromCurrency.displayName})") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("fx_amount_input")
        )

        Spacer(Modifier.height(10.dp))

        // From / Swap / To selector layout
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "FROM",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EastAfricanCurrency.entries.forEach { cur ->
                        GlassFilterChip(
                            selected = fromCurrency == cur,
                            onClick = {
                                if (cur == toCurrency) {
                                    toCurrency = fromCurrency
                                }
                                fromCurrency = cur
                                showRateEditor = false
                            },
                            label = { Text(cur.code, maxLines = 1) },
                            modifier = Modifier.testTag("fx_from_${cur.code.lowercase()}")
                        )
                    }
                }
            }

            FilledTonalIconButton(
                onClick = {
                    val prevFrom = fromCurrency
                    fromCurrency = toCurrency
                    toCurrency = prevFrom
                    showRateEditor = false
                },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("fx_swap_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = stringResource(R.string.fx_swap_currencies_cd)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "TO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EastAfricanCurrency.entries.forEach { cur ->
                        GlassFilterChip(
                            selected = toCurrency == cur,
                            onClick = {
                                if (cur == fromCurrency) {
                                    fromCurrency = toCurrency
                                }
                                toCurrency = cur
                                showRateEditor = false
                            },
                            label = { Text(cur.code, maxLines = 1) },
                            modifier = Modifier.testTag("fx_to_${cur.code.lowercase()}")
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Converted Output Box
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .background(glass.glassChip)
                .border(BorderStroke(1.dp, glass.glassRimBorder.copy(alpha = 0.6f)), MaterialTheme.shapes.small)
                .padding(12.dp)
        ) {
            Text(
                text = "${toCurrency.displayName} (${toCurrency.code})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            MoneyAmountText(
                formatted = LocaleFormatter.formatMoney(
                    amount = conversion.convertedAmount,
                    currencyCode = toCurrency.code,
                    includeDecimals = true
                ),
                isTitle = true,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("fx_converted_amount")
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "1 ${fromCurrency.code} = ${EastAfricanFxEngine.formatUnitRate(conversion.effectiveUnitRate)} ${toCurrency.code}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (conversion.isCustomRate) glass.goldAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
                val updatedLabel = snapshot.lastUpdatedMillis?.let { ts ->
                    LocaleFormatter.formatDateTime(ts, datePattern, timezoneId)
                } ?: stringResource(R.string.fx_attribution)
                Text(
                    text = updatedLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (snapshot.lastUpdatedMillis != null) {
                Text(
                    text = stringResource(R.string.fx_attribution),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
        }

        // Inline Custom Rate Override Editor
        AnimatedVisibility(visible = showRateEditor) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            ) {
                GlassTextField(
                    value = customRateInput,
                    onValueChange = { raw ->
                        customRateInput = raw.filter { it.isDigit() || it == '.' }
                    },
                    label = { Text("Custom rate: 1 ${fromCurrency.code} = ? ${toCurrency.code}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fx_custom_rate_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (conversion.isCustomRate) {
                        TextButton(
                            onClick = {
                                onResetCustomRate(fromCurrency, toCurrency)
                                showRateEditor = false
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("fx_reset_rate_button")
                        ) {
                            Text("Reset to Market")
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = { showRateEditor = false },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val parsed = customRateInput.toDoubleOrNull()
                            if (parsed != null && parsed > 0.0) {
                                onSaveCustomRate(fromCurrency, toCurrency, parsed)
                                showRateEditor = false
                            }
                        },
                        enabled = (customRateInput.toDoubleOrNull() ?: 0.0) > 0.0,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("fx_save_rate_button")
                    ) {
                        Text("Apply Rate")
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Action Row: Edit Rate + Record Converted Transaction
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassOutlinedButton(
                onClick = {
                    if (!showRateEditor) {
                        customRateInput = EastAfricanFxEngine.formatUnitRate(conversion.effectiveUnitRate)
                    }
                    showRateEditor = !showRateEditor
                },
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("fx_edit_rate_button")
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (conversion.isCustomRate) "Custom Rate" else stringResource(R.string.fx_edit_rate),
                    maxLines = 1
                )
            }

            Button(
                onClick = {
                    val prefill = EastAfricanFxEngine.buildTransactionPrefill(
                        conversion = conversion,
                        accounts = accounts,
                        workspaceCurrencyCode = workspaceCurrencyCode,
                        snapshot = snapshot
                    )
                    onRecordTransaction(prefill)
                },
                enabled = conversion.amountInput > 0.0 && conversion.convertedAmount > 0.0,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("fx_record_transaction_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.fx_record_transaction), maxLines = 1)
            }
        }
    }
}
