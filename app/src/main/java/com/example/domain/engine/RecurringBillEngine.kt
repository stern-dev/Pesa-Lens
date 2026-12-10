package com.example.domain.engine

import com.example.data.model.ObligationFrequency
import com.example.data.model.ObligationType
import com.example.data.model.UpcomingObligation
import java.util.Calendar
import java.util.TimeZone

enum class BillUrgency(val label: String) {
    OVERDUE("Overdue"),
    DUE_TODAY("Due Today"),
    DUE_SOON("Due Soon"),
    UPCOMING("Upcoming"),
    PAID("Paid")
}

enum class RecurringBillFilter(val label: String) {
    ALL("All"),
    ACTION_NEEDED("Due Soon"),
    RECURRING("Recurring"),
    PAID("Paid")
}

data class RecurringBillPreset(
    val id: String,
    val label: String,
    val title: String,
    val obligationType: ObligationType,
    val defaultAmount: Double,
    val frequency: ObligationFrequency,
    val payeeReference: String,
    val essential: Boolean,
    val reminderDaysBefore: Int
)

data class RecurringBillSummary(
    val totalActiveCount: Int,
    val recurringCount: Int,
    val monthlyNormalizedTotal: Double,
    val dueWithin7DaysTotal: Double,
    val dueWithin7DaysCount: Int,
    val overdueCount: Int,
    val activeRemindersCount: Int,
    val calendarSyncedCount: Int,
    val paidCount: Int
)

object RecurringBillEngine {

    val kenyanPresets: List<RecurringBillPreset> = listOf(
        RecurringBillPreset(
            id = "kplc",
            label = "KPLC Power",
            title = "KPLC Electricity",
            obligationType = ObligationType.UTILITIES,
            defaultAmount = 3500.0,
            frequency = ObligationFrequency.MONTHLY,
            payeeReference = "Paybill 888880 / 888888",
            essential = true,
            reminderDaysBefore = 3
        ),
        RecurringBillPreset(
            id = "fibre",
            label = "Home Fibre",
            title = "Safaricom / Zuku Fibre",
            obligationType = ObligationType.UTILITIES,
            defaultAmount = 4100.0,
            frequency = ObligationFrequency.MONTHLY,
            payeeReference = "Paybill 150501",
            essential = true,
            reminderDaysBefore = 1
        ),
        RecurringBillPreset(
            id = "rent",
            label = "Rent",
            title = "Monthly House Rent",
            obligationType = ObligationType.RENT,
            defaultAmount = 25000.0,
            frequency = ObligationFrequency.MONTHLY,
            payeeReference = "Landlord Paybill / Bank",
            essential = true,
            reminderDaysBefore = 3
        ),
        RecurringBillPreset(
            id = "water",
            label = "Water",
            title = "Nairobi Water Bill",
            obligationType = ObligationType.UTILITIES,
            defaultAmount = 1200.0,
            frequency = ObligationFrequency.MONTHLY,
            payeeReference = "Paybill 444400",
            essential = true,
            reminderDaysBefore = 3
        ),
        RecurringBillPreset(
            id = "sha",
            label = "SHA / Health",
            title = "SHA / Health Insurance",
            obligationType = ObligationType.INSURANCE,
            defaultAmount = 2500.0,
            frequency = ObligationFrequency.MONTHLY,
            payeeReference = "Paybill 222222",
            essential = true,
            reminderDaysBefore = 3
        ),
        RecurringBillPreset(
            id = "school",
            label = "School Fees",
            title = "Term School Fees",
            obligationType = ObligationType.SCHOOL_FEES,
            defaultAmount = 35000.0,
            frequency = ObligationFrequency.QUARTERLY,
            payeeReference = "School Paybill",
            essential = true,
            reminderDaysBefore = 7
        ),
        RecurringBillPreset(
            id = "sub",
            label = "Streaming",
            title = "Streaming & Cloud Bundle",
            obligationType = ObligationType.SUBSCRIPTION,
            defaultAmount = 1500.0,
            frequency = ObligationFrequency.MONTHLY,
            payeeReference = "Card / M-PESA Auto",
            essential = false,
            reminderDaysBefore = 1
        )
    )

    fun monthlyEquivalent(amount: Double, frequency: ObligationFrequency): Double {
        if (amount <= 0.0) return 0.0
        return when (frequency) {
            ObligationFrequency.WEEKLY -> amount * 4.33
            ObligationFrequency.MONTHLY -> amount
            ObligationFrequency.QUARTERLY -> amount / 3.0
            ObligationFrequency.YEARLY -> amount / 12.0
            ObligationFrequency.ONE_TIME -> 0.0
        }
    }

    fun daysUntilDue(
        dueDateMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        timezoneId: String = "Africa/Nairobi"
    ): Int {
        val tz = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        val nowCal = startOfDayCalendar(nowMillis, tz)
        val dueCal = startOfDayCalendar(dueDateMillis, tz)
        val diffMillis = dueCal.timeInMillis - nowCal.timeInMillis
        return kotlin.math.round(diffMillis / 86_400_000.0).toInt()
    }

    fun classifyUrgency(
        obligation: UpcomingObligation,
        nowMillis: Long = System.currentTimeMillis(),
        timezoneId: String = "Africa/Nairobi"
    ): BillUrgency {
        if (obligation.paid) return BillUrgency.PAID
        val deltaDays = daysUntilDue(obligation.dueDateMillis, nowMillis, timezoneId)
        return when {
            deltaDays < 0 -> BillUrgency.OVERDUE
            deltaDays == 0 -> BillUrgency.DUE_TODAY
            deltaDays <= 7 -> BillUrgency.DUE_SOON
            else -> BillUrgency.UPCOMING
        }
    }

    fun formatCountdownLabel(
        obligation: UpcomingObligation,
        nowMillis: Long = System.currentTimeMillis(),
        timezoneId: String = "Africa/Nairobi"
    ): String {
        if (obligation.paid) return "Paid"
        val deltaDays = daysUntilDue(obligation.dueDateMillis, nowMillis, timezoneId)
        return when {
            deltaDays < -1 -> "Overdue ${-deltaDays}d"
            deltaDays == -1 -> "Overdue 1d"
            deltaDays == 0 -> "Due Today"
            deltaDays == 1 -> "Due Tomorrow"
            else -> "In ${deltaDays}d"
        }
    }

    fun summarize(
        obligations: List<UpcomingObligation>,
        nowMillis: Long = System.currentTimeMillis(),
        timezoneId: String = "Africa/Nairobi"
    ): RecurringBillSummary {
        val active = obligations.filterNot { it.paid }
        val recurring = active.filter { it.resolvedFrequency != ObligationFrequency.ONE_TIME }
        val monthlyNormalized = active.sumOf { ob ->
            if (ob.resolvedFrequency == ObligationFrequency.ONE_TIME) {
                if (daysUntilDue(ob.dueDateMillis, nowMillis, timezoneId) in -30..30) ob.amount else 0.0
            } else {
                monthlyEquivalent(ob.amount, ob.resolvedFrequency)
            }
        }
        val dueSoon = active.filter { daysUntilDue(it.dueDateMillis, nowMillis, timezoneId) <= 7 }
        val overdue = active.count { daysUntilDue(it.dueDateMillis, nowMillis, timezoneId) < 0 }
        val reminders = active.count { it.reminderEnabled }
        val calendarSynced = obligations.count { it.calendarAddedAtMillis != null }
        val paidCount = obligations.count { it.paid }
        return RecurringBillSummary(
            totalActiveCount = active.size,
            recurringCount = recurring.size,
            monthlyNormalizedTotal = monthlyNormalized,
            dueWithin7DaysTotal = dueSoon.sumOf { it.amount },
            dueWithin7DaysCount = dueSoon.size,
            overdueCount = overdue,
            activeRemindersCount = reminders,
            calendarSyncedCount = calendarSynced,
            paidCount = paidCount
        )
    }

    fun filterAndSort(
        obligations: List<UpcomingObligation>,
        filter: RecurringBillFilter,
        nowMillis: Long = System.currentTimeMillis(),
        timezoneId: String = "Africa/Nairobi"
    ): List<UpcomingObligation> {
        val filtered = when (filter) {
            RecurringBillFilter.ALL -> obligations
            RecurringBillFilter.ACTION_NEEDED -> obligations.filter {
                !it.paid && daysUntilDue(it.dueDateMillis, nowMillis, timezoneId) <= 7
            }
            RecurringBillFilter.RECURRING -> obligations.filter {
                !it.paid && it.resolvedFrequency != ObligationFrequency.ONE_TIME
            }
            RecurringBillFilter.PAID -> obligations.filter { it.paid }
        }
        return filtered.sortedWith(
            compareBy<UpcomingObligation> { it.paid }.thenBy { it.dueDateMillis }
        )
    }

    /**
     * Calculates the next local alarm trigger timestamp in epoch millis.
     * Returns null if the bill is already paid, reminders are disabled,
     * this exact due cycle was already notified, or the bill is stale (>7 days past due).
     */
    fun computeReminderTriggerMillis(
        obligation: UpcomingObligation,
        nowMillis: Long = System.currentTimeMillis(),
        timezoneId: String = "Africa/Nairobi"
    ): Long? {
        if (obligation.paid || !obligation.reminderEnabled) return null
        if (obligation.lastNotifiedDueMillis == obligation.dueDateMillis) return null

        val tz = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        val leadDays = obligation.reminderDaysBefore.coerceIn(0, 30)
        val hour = obligation.reminderHour.coerceIn(0, 23)

        val triggerCal = startOfDayCalendar(obligation.dueDateMillis, tz).apply {
            add(Calendar.DAY_OF_YEAR, -leadDays)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val scheduledAt = triggerCal.timeInMillis
        if (scheduledAt > nowMillis) {
            return scheduledAt
        }

        // If we are inside the reminder window or up to 7 days overdue and haven't notified this cycle yet,
        // schedule a prompt near-term reminder instead of silently dropping it.
        val daysDelta = daysUntilDue(obligation.dueDateMillis, nowMillis, timezoneId)
        if (daysDelta >= -7) {
            return nowMillis + 15_000L
        }
        return null
    }

    fun calendarRRuleFor(frequency: ObligationFrequency): String? = when (frequency) {
        ObligationFrequency.ONE_TIME -> null
        ObligationFrequency.WEEKLY -> "FREQ=WEEKLY"
        ObligationFrequency.MONTHLY -> "FREQ=MONTHLY"
        ObligationFrequency.QUARTERLY -> "FREQ=MONTHLY;INTERVAL=3"
        ObligationFrequency.YEARLY -> "FREQ=YEARLY"
    }

    fun calendarEventWindowMillis(
        dueDateMillis: Long,
        reminderHour: Int,
        timezoneId: String = "Africa/Nairobi"
    ): Pair<Long, Long> {
        val tz = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        val startCal = startOfDayCalendar(dueDateMillis, tz).apply {
            set(Calendar.HOUR_OF_DAY, reminderHour.coerceIn(6, 21))
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = startCal.timeInMillis
        val end = start + 30L * 60_000L
        return start to end
    }

    private fun startOfDayCalendar(millis: Long, tz: TimeZone): Calendar =
        Calendar.getInstance(tz).apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
}
