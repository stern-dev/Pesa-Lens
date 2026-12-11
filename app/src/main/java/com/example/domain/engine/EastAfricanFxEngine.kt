package com.example.domain.engine

import com.example.data.model.FinancialAccount
import com.example.data.model.TransactionType
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.Locale

enum class EastAfricanCurrency(
    val code: String,
    val displayName: String,
    val symbol: String
) {
    KES("KES", "Kenyan Shilling", "KSh"),
    TZS("TZS", "Tanzanian Shilling", "TSh"),
    UGX("UGX", "Ugandan Shilling", "USh"),
    RWF("RWF", "Rwandan Franc", "RF");

    companion object {
        fun fromCode(raw: String?): EastAfricanCurrency? {
            val norm = raw?.trim()?.uppercase(Locale.US) ?: return null
            return entries.firstOrNull { it.code == norm }
        }
    }
}

enum class FxRateSource(val label: String) {
    LIVE("Live"),
    CACHED("Cached"),
    CUSTOM("Custom"),
    OFFLINE_BASELINE("Offline")
}

data class FxRatesSnapshot(
    val ratesPerKes: Map<String, Double> = EastAfricanFxEngine.baselineRatesPerKes,
    val customPairOverrides: Map<String, Double> = emptyMap(),
    val rateSource: FxRateSource = FxRateSource.OFFLINE_BASELINE,
    val lastUpdatedMillis: Long? = null,
    val isRefreshing: Boolean = false
)

data class FxConversionResult(
    val amountInput: Double,
    val from: EastAfricanCurrency,
    val to: EastAfricanCurrency,
    val convertedAmount: Double,
    val effectiveUnitRate: Double,
    val marketUnitRate: Double,
    val isCustomRate: Boolean,
    val source: FxRateSource,
    val lastUpdatedMillis: Long?
)

data class TransactionPrefill(
    val amount: Double,
    val description: String,
    val category: String = "Other",
    val txType: TransactionType = TransactionType.EXPENSE,
    val preferredAccountId: String? = null,
    val notes: String? = null
)

object EastAfricanFxEngine {

    val baselineRatesPerKes: Map<String, Double> = mapOf(
        EastAfricanCurrency.KES.code to 1.0,
        EastAfricanCurrency.TZS.code to 20.10,
        EastAfricanCurrency.UGX.code to 28.40,
        EastAfricanCurrency.RWF.code to 10.65
    )

    private val ratesBlockRegex = Regex(""""rates"\s*:\s*\{([^}]*)\}""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val currencyValueRegex = Regex(""""(KES|TZS|UGX|RWF)"\s*:\s*([0-9]+(?:\.[0-9]+)?)""")

    fun pairKey(from: EastAfricanCurrency, to: EastAfricanCurrency): String =
        "${from.code}_${to.code}"

    fun computeMarketUnitRate(
        from: EastAfricanCurrency,
        to: EastAfricanCurrency,
        ratesPerKes: Map<String, Double>
    ): Double {
        if (from == to) return 1.0
        val fromPerKes = ratesPerKes[from.code]?.takeIf { it > 0.0 }
            ?: baselineRatesPerKes.getValue(from.code)
        val toPerKes = ratesPerKes[to.code]?.takeIf { it > 0.0 }
            ?: baselineRatesPerKes.getValue(to.code)
        return BigDecimal.valueOf(toPerKes)
            .divide(BigDecimal.valueOf(fromPerKes), MathContext.DECIMAL64)
            .toDouble()
    }

    fun resolveEffectiveRate(
        from: EastAfricanCurrency,
        to: EastAfricanCurrency,
        snapshot: FxRatesSnapshot
    ): Pair<Double, Boolean> {
        if (from == to) return 1.0 to false
        val directOverride = snapshot.customPairOverrides[pairKey(from, to)]?.takeIf { it > 0.0 }
        if (directOverride != null) {
            return directOverride to true
        }
        val reverseOverride = snapshot.customPairOverrides[pairKey(to, from)]?.takeIf { it > 0.0 }
        if (reverseOverride != null) {
            val inverted = BigDecimal.ONE
                .divide(BigDecimal.valueOf(reverseOverride), MathContext.DECIMAL64)
                .toDouble()
            return inverted to true
        }
        return computeMarketUnitRate(from, to, snapshot.ratesPerKes) to false
    }

    fun convert(
        rawAmount: String,
        from: EastAfricanCurrency,
        to: EastAfricanCurrency,
        snapshot: FxRatesSnapshot
    ): FxConversionResult {
        val sanitized = sanitizeNumericInput(rawAmount)
        val amount = sanitized.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        return convert(amount, from, to, snapshot)
    }

    fun convert(
        amount: Double,
        from: EastAfricanCurrency,
        to: EastAfricanCurrency,
        snapshot: FxRatesSnapshot
    ): FxConversionResult {
        val safeAmount = if (amount.isFinite() && amount > 0.0) amount else 0.0
        val marketRate = computeMarketUnitRate(from, to, snapshot.ratesPerKes)
        val (effectiveRate, isCustom) = resolveEffectiveRate(from, to, snapshot)
        val converted = BigDecimal.valueOf(safeAmount)
            .multiply(BigDecimal.valueOf(effectiveRate), MathContext.DECIMAL64)
            .setScale(2, RoundingMode.HALF_UP)
            .toDouble()
        val effectiveSource = if (isCustom) FxRateSource.CUSTOM else snapshot.rateSource

        return FxConversionResult(
            amountInput = safeAmount,
            from = from,
            to = to,
            convertedAmount = converted,
            effectiveUnitRate = effectiveRate,
            marketUnitRate = marketRate,
            isCustomRate = isCustom,
            source = effectiveSource,
            lastUpdatedMillis = snapshot.lastUpdatedMillis
        )
    }

    fun sanitizeNumericInput(raw: String): String =
        raw.replace(",", "").trim()

    fun formatUnitRate(rate: Double): String {
        if (!rate.isFinite() || rate <= 0.0) return "0.00"
        val decimals = when {
            rate >= 10.0 -> 2
            rate >= 1.0 -> 3
            else -> 4
        }
        return String.format(Locale.US, "%.${decimals}f", rate)
    }

    fun parseLiveRatesJson(jsonPayload: String): Result<Map<String, Double>> {
        val trimmed = jsonPayload.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Empty FX rates response"))
        }
        val ratesMatch = ratesBlockRegex.find(trimmed)
            ?: return Result.failure(IllegalArgumentException("Missing rates block in FX payload"))
        val ratesBody = ratesMatch.groupValues[1]
        val parsed = LinkedHashMap<String, Double>()
        currencyValueRegex.findAll(ratesBody).forEach { m ->
            val code = m.groupValues[1]
            val value = m.groupValues[2].toDoubleOrNull()
            if (value != null && value.isFinite() && value > 0.0) {
                parsed[code] = value
            }
        }
        val requiredCodes = EastAfricanCurrency.entries.map { it.code }
        if (!requiredCodes.all { parsed.containsKey(it) }) {
            return Result.failure(IllegalStateException("FX response missing one or more East African currencies"))
        }
        return Result.success(parsed)
    }

    fun buildTransactionPrefill(
        conversion: FxConversionResult,
        accounts: List<FinancialAccount>,
        workspaceCurrencyCode: String,
        snapshot: FxRatesSnapshot
    ): TransactionPrefill {
        val matchingTargetAccount = accounts.firstOrNull {
            !it.sampleRecord && it.resolvedCurrency.equals(conversion.to.code, ignoreCase = true)
        } ?: accounts.firstOrNull {
            it.resolvedCurrency.equals(conversion.to.code, ignoreCase = true)
        }
        val fallbackAccount = accounts.firstOrNull {
            !it.sampleRecord && it.resolvedCurrency.equals(workspaceCurrencyCode, ignoreCase = true)
        } ?: accounts.firstOrNull { !it.sampleRecord } ?: accounts.firstOrNull()

        val targetAccount = matchingTargetAccount ?: fallbackAccount
        val targetCurrencyCode = targetAccount?.resolvedCurrency ?: conversion.to.code
        val targetAccountCurrency = EastAfricanCurrency.fromCode(targetCurrencyCode)

        val finalAmount = when {
            targetCurrencyCode.equals(conversion.to.code, ignoreCase = true) -> conversion.convertedAmount
            targetCurrencyCode.equals(conversion.from.code, ignoreCase = true) -> conversion.amountInput
            targetAccountCurrency != null -> convert(
                amount = conversion.amountInput,
                from = conversion.from,
                to = targetAccountCurrency,
                snapshot = snapshot
            ).convertedAmount
            else -> conversion.convertedAmount
        }

        val inputFormatted = LocaleFormatter.formatMoney(
            amount = conversion.amountInput,
            currencyCode = conversion.from.code,
            includeDecimals = conversion.amountInput % 1.0 != 0.0
        )
        val outputFormatted = LocaleFormatter.formatMoney(
            amount = conversion.convertedAmount,
            currencyCode = conversion.to.code,
            includeDecimals = conversion.convertedAmount % 1.0 != 0.0
        )
        val rateLine = "1 ${conversion.from.code} = ${formatUnitRate(conversion.effectiveUnitRate)} ${conversion.to.code} (${conversion.source.label})"
        val notes = "Cross-border FX: $inputFormatted → $outputFormatted @ $rateLine"

        return TransactionPrefill(
            amount = BigDecimal.valueOf(finalAmount).setScale(2, RoundingMode.HALF_UP).toDouble(),
            description = "Cross-border ${conversion.from.code} → ${conversion.to.code}",
            category = "Other",
            txType = TransactionType.EXPENSE,
            preferredAccountId = targetAccount?.id,
            notes = notes
        )
    }
}
