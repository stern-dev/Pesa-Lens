package com.example.domain.engine

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class DashboardPeriod(val label: String) {
    TODAY("Today"),
    THIS_WEEK("This Week"),
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    LAST_3_MONTHS("3 Months"),
    LAST_6_MONTHS("6 Months"),
    THIS_YEAR("This Year"),
    CUSTOM("Custom")
}

data class CurrencyLocalePreset(
    val currencyCode: String,
    val countryCode: String,
    val localeTag: String,
    val label: String
)

data class LocaleConfig(
    val currencyCode: String = "KES",
    val countryCode: String = "KE",
    val timezoneId: String = "Africa/Nairobi",
    val dateFormatPattern: String = "dd/MM/yyyy",
    val localeTag: String = LocaleFormatter.resolveLocaleTag(countryCode, currencyCode)
) {
    val resolvedLocaleTag: String
        get() = localeTag.ifBlank { LocaleFormatter.resolveLocaleTag(countryCode, currencyCode) }
}

object LocaleFormatter {
    val currencyPresets: List<CurrencyLocalePreset> = listOf(
        CurrencyLocalePreset("KES", "KE", "en-KE", "KES (en-KE)"),
        CurrencyLocalePreset("UGX", "UG", "en-UG", "UGX (en-UG)"),
        CurrencyLocalePreset("TZS", "TZ", "sw-TZ", "TZS (sw-TZ)"),
        CurrencyLocalePreset("RWF", "RW", "rw-RW", "RWF (rw-RW)"),
        CurrencyLocalePreset("USD", "US", "en-US", "USD (en-US)"),
        CurrencyLocalePreset("GBP", "GB", "en-GB", "GBP (en-GB)"),
        CurrencyLocalePreset("EUR", "IE", "en-IE", "EUR (en-IE)")
    )

    fun defaultLocaleTagForCurrency(currencyCode: String): String = when (currencyCode.uppercase(Locale.US)) {
        "KES" -> "en-KE"
        "UGX" -> "en-UG"
        "TZS" -> "sw-TZ"
        "RWF" -> "rw-RW"
        "USD" -> "en-US"
        "GBP" -> "en-GB"
        "EUR" -> "en-IE"
        else -> "en-US"
    }

    fun resolveLocaleTag(countryCode: String, currencyCode: String): String {
        val normCountry = countryCode.trim().uppercase(Locale.US)
        val normCurrency = currencyCode.trim().uppercase(Locale.US)
        val preset = currencyPresets.firstOrNull {
            it.currencyCode == normCurrency && (normCountry.isBlank() || it.countryCode == normCountry)
        } ?: currencyPresets.firstOrNull { it.currencyCode == normCurrency }
        if (preset != null) return preset.localeTag
        return if (normCountry.length in 2..3 && normCountry.all { it.isLetter() }) {
            "en-$normCountry"
        } else {
            defaultLocaleTagForCurrency(normCurrency)
        }
    }

    fun currencyPrefix(currencyCode: String): String = when (currencyCode.uppercase(Locale.US)) {
        "KES" -> "KSh"
        "UGX" -> "USh"
        "TZS" -> "TSh"
        "RWF" -> "RF"
        "USD" -> "$"
        "GBP" -> "£"
        "EUR" -> "€"
        else -> currencyCode.uppercase(Locale.US)
    }

    fun formatMoney(
        amount: Double,
        currencyCode: String = "KES",
        includeDecimals: Boolean = false,
        showPlusSign: Boolean = false,
        localeTag: String? = null
    ): String {
        val prefix = currencyPrefix(currencyCode)
        val resolvedTag = localeTag?.takeIf { it.isNotBlank() } ?: defaultLocaleTagForCurrency(currencyCode)
        val locale = Locale.forLanguageTag(resolvedTag)
        val baseSymbols = DecimalFormatSymbols.getInstance(locale)
        val symbols = DecimalFormatSymbols(Locale.US).apply {
            // Preserve crisp grouping and decimal separators while honoring localeTag metadata
            groupingSeparator = if (baseSymbols.groupingSeparator == ',' || baseSymbols.groupingSeparator == '.') {
                ','
            } else {
                ','
            }
            decimalSeparator = '.'
        }
        val pattern = if (includeDecimals) "#,##0.00" else "#,##0"
        val df = DecimalFormat(pattern, symbols)
        val formattedAbs = df.format(abs(amount))
        val sign = when {
            amount < -0.005 -> "-"
            showPlusSign && amount > 0.005 -> "+"
            else -> ""
        }
        return "$sign$prefix $formattedAbs"
    }

    fun formatCompactMoney(amount: Double, currencyCode: String = "KES"): String {
        val prefix = currencyPrefix(currencyCode)
        val sign = if (amount < 0) "-" else ""
        val absVal = abs(amount)
        return when {
            absVal >= 1_000_000 -> String.format(Locale.US, "%s%s %.2fM", sign, prefix, absVal / 1_000_000.0)
            absVal >= 10_000 -> String.format(Locale.US, "%s%s %.1fK", sign, prefix, absVal / 1_000.0)
            else -> formatMoney(amount, currencyCode)
        }
    }

    fun formatDate(
        epochMillis: Long,
        pattern: String = "dd/MM/yyyy",
        timezoneId: String = "Africa/Nairobi",
        localeTag: String = "en-KE"
    ): String {
        val safePattern = pattern.ifBlank { "dd/MM/yyyy" }
        val locale = Locale.forLanguageTag(localeTag.ifBlank { "en-KE" })
        val sdf = SimpleDateFormat(safePattern, locale)
        sdf.timeZone = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        return sdf.format(Date(epochMillis))
    }

    fun formatDateTime(
        epochMillis: Long,
        datePattern: String = "dd/MM/yyyy",
        timezoneId: String = "Africa/Nairobi",
        localeTag: String = "en-KE"
    ): String {
        val safePattern = "${datePattern.ifBlank { "dd/MM/yyyy" }} HH:mm"
        val locale = Locale.forLanguageTag(localeTag.ifBlank { "en-KE" })
        val sdf = SimpleDateFormat(safePattern, locale)
        sdf.timeZone = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        return sdf.format(Date(epochMillis))
    }

    fun formatMonthShort(epochMillis: Long, timezoneId: String = "Africa/Nairobi"): String {
        val sdf = SimpleDateFormat("MMM yy", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        return sdf.format(Date(epochMillis))
    }

    fun periodRange(
        period: DashboardPeriod,
        nowMillis: Long = System.currentTimeMillis(),
        timezoneId: String = "Africa/Nairobi",
        customStartMillis: Long? = null,
        customEndMillis: Long? = null
    ): Pair<Long, Long> {
        if (period == DashboardPeriod.CUSTOM && customStartMillis != null && customEndMillis != null) {
            return minOf(customStartMillis, customEndMillis) to maxOf(customStartMillis, customEndMillis)
        }
        val tz = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
        val endOfDay = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val start = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            when (period) {
                DashboardPeriod.TODAY -> Unit
                DashboardPeriod.THIS_WEEK -> set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                DashboardPeriod.THIS_MONTH -> set(Calendar.DAY_OF_MONTH, 1)
                DashboardPeriod.LAST_MONTH -> {
                    add(Calendar.MONTH, -1)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                DashboardPeriod.LAST_3_MONTHS -> add(Calendar.DAY_OF_YEAR, -90)
                DashboardPeriod.LAST_6_MONTHS -> add(Calendar.DAY_OF_YEAR, -180)
                DashboardPeriod.THIS_YEAR -> set(Calendar.DAY_OF_YEAR, 1)
                DashboardPeriod.CUSTOM -> add(Calendar.DAY_OF_YEAR, -30)
            }
        }
        val end = if (period == DashboardPeriod.LAST_MONTH) {
            (start.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }.timeInMillis
        } else {
            endOfDay
        }
        return start.timeInMillis to end
    }

    fun previousWeekRange(
        nowMillis: Long = System.currentTimeMillis(),
        timezoneId: String = "Africa/Nairobi"
    ): Pair<Long, Long> {
        val (thisStart, _) = periodRange(DashboardPeriod.THIS_WEEK, nowMillis, timezoneId)
        val prevEnd = thisStart - 1L
        val prevStart = prevEnd - 7L * 86_400_000L + 1L
        return prevStart to prevEnd
    }

    fun currentQuarterRange(
        nowMillis: Long = System.currentTimeMillis(),
        timezoneId: String = "Africa/Nairobi"
    ): Pair<Long, Long> {
        val tz = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
        val quarterMonth = (cal.get(Calendar.MONTH) / 3) * 3
        val start = (cal.clone() as Calendar).apply {
            set(Calendar.MONTH, quarterMonth)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val end = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
        return start to end
    }

    fun previousQuarterRange(
        nowMillis: Long = System.currentTimeMillis(),
        timezoneId: String = "Africa/Nairobi"
    ): Pair<Long, Long> {
        val tz = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
        val currentQuarterStartMonth = (cal.get(Calendar.MONTH) / 3) * 3
        val startCal = (cal.clone() as Calendar).apply {
            set(Calendar.MONTH, currentQuarterStartMonth)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, -3)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = (startCal.clone() as Calendar).apply {
            add(Calendar.MONTH, 3)
            add(Calendar.MILLISECOND, -1)
        }
        return startCal.timeInMillis to endCal.timeInMillis
    }

    fun advanceDueDateMillis(
        currentDueMillis: Long,
        frequency: com.example.data.model.ObligationFrequency,
        timezoneId: String = "Africa/Nairobi"
    ): Long {
        if (frequency == com.example.data.model.ObligationFrequency.ONE_TIME) return currentDueMillis
        val tz = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        val cal = Calendar.getInstance(tz).apply { timeInMillis = currentDueMillis }
        when (frequency) {
            com.example.data.model.ObligationFrequency.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            com.example.data.model.ObligationFrequency.MONTHLY -> cal.add(Calendar.MONTH, 1)
            com.example.data.model.ObligationFrequency.QUARTERLY -> cal.add(Calendar.MONTH, 3)
            com.example.data.model.ObligationFrequency.YEARLY -> cal.add(Calendar.YEAR, 1)
            com.example.data.model.ObligationFrequency.ONE_TIME -> Unit
        }
        return cal.timeInMillis
    }

    fun parseDateInputMillis(
        raw: String,
        preferredPattern: String = "dd/MM/yyyy",
        timezoneId: String = "Africa/Nairobi"
    ): Long? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val tz = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        val patterns = listOf(preferredPattern, "dd/MM/yyyy", "yyyy-MM-dd", "MM/dd/yyyy").distinct()
        for (p in patterns) {
            val res = runCatching {
                SimpleDateFormat(p, Locale.US).apply {
                    isLenient = false
                    timeZone = tz
                }.parse(trimmed)
            }.getOrNull()
            if (res != null) return res.time
        }
        return null
    }

    fun buildTransactionsCsv(
        transactions: List<com.example.data.model.FinancialTransaction>,
        accountNamesById: Map<String, String>,
        datePattern: String = "dd/MM/yyyy",
        timezoneId: String = "Africa/Nairobi"
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Date,Description,Type,Category,Amount,Currency,Account,Reference,Recurring,Essential,Notes")
        transactions.forEach { tx ->
            val date = formatDate(tx.dateMillis, datePattern, timezoneId)
            val accName = accountNamesById[tx.accountId] ?: tx.accountId
            val cols = listOf(
                date,
                tx.description,
                tx.resolvedType.label,
                tx.category,
                String.format(Locale.US, "%.2f", tx.amount),
                tx.currency,
                accName,
                tx.referenceNumber.orEmpty(),
                tx.recurring.toString(),
                tx.essential.toString(),
                tx.notes.orEmpty()
            )
            sb.appendLine(cols.joinToString(",") { escapeCsvCell(it) })
        }
        return sb.toString()
    }

    private fun escapeCsvCell(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        if (!needsQuotes) return value
        return "\"${value.replace("\"", "\"\"")}\""
    }
}
