package com.example.domain.reminders

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import com.example.data.model.UpcomingObligation
import com.example.domain.engine.LocaleFormatter
import com.example.domain.engine.RecurringBillEngine

object CalendarIntentLauncher {

    fun buildInsertEventIntent(
        obligation: UpcomingObligation,
        currencyCode: String,
        timezoneId: String = "Africa/Nairobi"
    ): Intent {
        val (beginMillis, endMillis) = RecurringBillEngine.calendarEventWindowMillis(
            dueDateMillis = obligation.dueDateMillis,
            reminderHour = obligation.reminderHour,
            timezoneId = timezoneId
        )
        val formattedMoney = LocaleFormatter.formatMoney(obligation.amount, currencyCode)
        val rrule = RecurringBillEngine.calendarRRuleFor(obligation.resolvedFrequency)
        val descriptionLines = buildList {
            add("Category: ${obligation.resolvedType.label}")
            add("Amount: $formattedMoney")
            add("Schedule: ${obligation.resolvedFrequency.label}")
            if (obligation.payeeReference.isNotBlank()) {
                add("Paybill / Ref: ${obligation.payeeReference.trim()}")
            }
            add("Tracked offline in PesaLens")
        }

        return Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            putExtra(CalendarContract.Events.TITLE, "Pay ${obligation.title} ($formattedMoney)")
            putExtra(CalendarContract.Events.DESCRIPTION, descriptionLines.joinToString("\n"))
            putExtra(CalendarContract.Events.EVENT_TIMEZONE, timezoneId.ifBlank { "Africa/Nairobi" })
            putExtra(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_FREE)
            if (!rrule.isNullOrBlank()) {
                putExtra(CalendarContract.Events.RRULE, rrule)
            }
        }
    }

    fun launchAddToCalendar(
        context: Context,
        obligation: UpcomingObligation,
        currencyCode: String,
        timezoneId: String = "Africa/Nairobi"
    ): Boolean {
        val intent = buildInsertEventIntent(
            obligation = obligation,
            currencyCode = currencyCode,
            timezoneId = timezoneId
        )
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
