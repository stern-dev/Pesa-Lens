package com.example

import com.example.data.model.ObligationFrequency
import com.example.data.model.ObligationType
import com.example.data.model.UpcomingObligation
import com.example.domain.engine.BillUrgency
import com.example.domain.engine.LocaleFormatter
import com.example.domain.engine.RecurringBillEngine
import com.example.domain.engine.RecurringBillFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RecurringBillEngineTest {

    private val tzNairobi = "Africa/Nairobi"

    private fun nairobiMillis(year: Int, monthZeroBased: Int, day: Int, hour: Int = 10): Long {
        return Calendar.getInstance(TimeZone.getTimeZone(tzNairobi)).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun urgencyClassification_andCountdownLabels_matchDueWindows() {
        val now = nairobiMillis(2026, Calendar.MARCH, 10, 12)

        val overdue = UpcomingObligation(
            id = "b1",
            title = "Water",
            amount = 1200.0,
            dueDateMillis = nairobiMillis(2026, Calendar.MARCH, 8)
        )
        val dueToday = overdue.copy(id = "b2", dueDateMillis = nairobiMillis(2026, Calendar.MARCH, 10))
        val dueSoon = overdue.copy(id = "b3", dueDateMillis = nairobiMillis(2026, Calendar.MARCH, 14))
        val upcoming = overdue.copy(id = "b4", dueDateMillis = nairobiMillis(2026, Calendar.MARCH, 25))
        val paid = overdue.copy(id = "b5", paid = true)

        assertEquals(BillUrgency.OVERDUE, RecurringBillEngine.classifyUrgency(overdue, now, tzNairobi))
        assertEquals("Overdue 2d", RecurringBillEngine.formatCountdownLabel(overdue, now, tzNairobi))

        assertEquals(BillUrgency.DUE_TODAY, RecurringBillEngine.classifyUrgency(dueToday, now, tzNairobi))
        assertEquals("Due Today", RecurringBillEngine.formatCountdownLabel(dueToday, now, tzNairobi))

        assertEquals(BillUrgency.DUE_SOON, RecurringBillEngine.classifyUrgency(dueSoon, now, tzNairobi))
        assertEquals("In 4d", RecurringBillEngine.formatCountdownLabel(dueSoon, now, tzNairobi))

        assertEquals(BillUrgency.UPCOMING, RecurringBillEngine.classifyUrgency(upcoming, now, tzNairobi))
        assertEquals(BillUrgency.PAID, RecurringBillEngine.classifyUrgency(paid, now, tzNairobi))
    }

    @Test
    fun reminderTriggerCalculation_respectsLeadDaysDuplicateGuardAndStaleCutoff() {
        val now = nairobiMillis(2026, Calendar.MARCH, 10, 8)
        val futureDue = nairobiMillis(2026, Calendar.MARCH, 20, 15)

        val bill = UpcomingObligation(
            id = "rent",
            title = "Rent",
            amount = 30000.0,
            dueDateMillis = futureDue,
            reminderEnabled = true,
            reminderDaysBefore = 3,
            reminderHour = 9
        )

        val expectedTrigger = nairobiMillis(2026, Calendar.MARCH, 17, 9)
        assertEquals(expectedTrigger, RecurringBillEngine.computeReminderTriggerMillis(bill, now, tzNairobi))

        // Paid bill never schedules
        assertNull(RecurringBillEngine.computeReminderTriggerMillis(bill.copy(paid = true), now, tzNairobi))

        // Disabled reminder never schedules
        assertNull(RecurringBillEngine.computeReminderTriggerMillis(bill.copy(reminderEnabled = false), now, tzNairobi))

        // Same due cycle already notified does not fire again
        assertNull(
            RecurringBillEngine.computeReminderTriggerMillis(
                bill.copy(lastNotifiedDueMillis = futureDue),
                now,
                tzNairobi
            )
        )

        // Within lead window but not yet overdue >7d triggers near-term catch-up
        val insideWindowNow = nairobiMillis(2026, Calendar.MARCH, 18, 12)
        val catchUp = RecurringBillEngine.computeReminderTriggerMillis(bill, insideWindowNow, tzNairobi)
        assertNotNull(catchUp)
        assertTrue(catchUp!! > insideWindowNow)

        // More than 7 days overdue does not fire stale alarm
        val staleNow = nairobiMillis(2026, Calendar.MARCH, 30, 12)
        assertNull(RecurringBillEngine.computeReminderTriggerMillis(bill, staleNow, tzNairobi))
    }

    @Test
    fun summaryAndFiltering_normalizeFrequenciesAccurately() {
        val now = nairobiMillis(2026, Calendar.MARCH, 10)
        val bills = listOf(
            UpcomingObligation(
                id = "1",
                title = "Rent",
                amount = 30000.0,
                frequency = ObligationFrequency.MONTHLY.name,
                dueDateMillis = nairobiMillis(2026, Calendar.MARCH, 12),
                reminderEnabled = true,
                calendarAddedAtMillis = now
            ),
            UpcomingObligation(
                id = "2",
                title = "School Fees",
                obligationType = ObligationType.SCHOOL_FEES.name,
                amount = 30000.0,
                frequency = ObligationFrequency.QUARTERLY.name,
                dueDateMillis = nairobiMillis(2026, Calendar.APRIL, 5),
                reminderEnabled = true
            ),
            UpcomingObligation(
                id = "3",
                title = "One-off Permit",
                amount = 5000.0,
                frequency = ObligationFrequency.ONE_TIME.name,
                dueDateMillis = nairobiMillis(2026, Calendar.MARCH, 9),
                paid = true,
                reminderEnabled = false
            )
        )

        val summary = RecurringBillEngine.summarize(bills, now, tzNairobi)
        assertEquals(2, summary.totalActiveCount)
        assertEquals(2, summary.recurringCount)
        assertEquals(40000.0, summary.monthlyNormalizedTotal, 0.01) // 30k + 30k/3
        assertEquals(1, summary.dueWithin7DaysCount)
        assertEquals(30000.0, summary.dueWithin7DaysTotal, 0.01)
        assertEquals(2, summary.activeRemindersCount)
        assertEquals(1, summary.calendarSyncedCount)
        assertEquals(1, summary.paidCount)

        val dueSoonList = RecurringBillEngine.filterAndSort(bills, RecurringBillFilter.ACTION_NEEDED, now, tzNairobi)
        assertEquals(listOf("1"), dueSoonList.map { it.id })

        val paidList = RecurringBillEngine.filterAndSort(bills, RecurringBillFilter.PAID, now, tzNairobi)
        assertEquals(listOf("3"), paidList.map { it.id })
    }

    @Test
    fun calendarRRule_andMonthEndRollover_behaveCorrectly() {
        assertNull(RecurringBillEngine.calendarRRuleFor(ObligationFrequency.ONE_TIME))
        assertEquals("FREQ=WEEKLY", RecurringBillEngine.calendarRRuleFor(ObligationFrequency.WEEKLY))
        assertEquals("FREQ=MONTHLY", RecurringBillEngine.calendarRRuleFor(ObligationFrequency.MONTHLY))
        assertEquals("FREQ=MONTHLY;INTERVAL=3", RecurringBillEngine.calendarRRuleFor(ObligationFrequency.QUARTERLY))
        assertEquals("FREQ=YEARLY", RecurringBillEngine.calendarRRuleFor(ObligationFrequency.YEARLY))

        val jan31 = nairobiMillis(2026, Calendar.JANUARY, 31)
        val rolledFeb = LocaleFormatter.advanceDueDateMillis(jan31, ObligationFrequency.MONTHLY, tzNairobi)
        val cal = Calendar.getInstance(TimeZone.getTimeZone(tzNairobi)).apply { timeInMillis = rolledFeb }
        assertEquals(Calendar.FEBRUARY, cal.get(Calendar.MONTH))
        assertEquals(28, cal.get(Calendar.DAY_OF_MONTH))
    }
}
