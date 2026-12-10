package com.example.domain.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.UpcomingObligation
import com.example.domain.engine.BillUrgency
import com.example.domain.engine.LocaleFormatter
import com.example.domain.engine.RecurringBillEngine

object BillReminderConstants {
    const val CHANNEL_ID = "pesalens_bill_reminders"
    const val EXTRA_OBLIGATION_ID = "extra_obligation_id"
    const val EXTRA_OPEN_BILLS_TAB = "extra_open_bills_tab"
    const val ACTION_FIRE_BILL_REMINDER = "com.example.action.FIRE_BILL_REMINDER"
}

object BillReminderScheduler {

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val existing = manager.getNotificationChannel(BillReminderConstants.CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            BillReminderConstants.CHANNEL_ID,
            context.getString(R.string.bill_reminder_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.bill_reminder_channel_desc)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun rescheduleAll(
        context: Context,
        obligations: List<UpcomingObligation>,
        timezoneId: String = "Africa/Nairobi",
        nowMillis: Long = System.currentTimeMillis()
    ) {
        ensureNotificationChannel(context)
        obligations.forEach { obligation ->
            scheduleOrCancel(
                context = context,
                obligation = obligation,
                timezoneId = timezoneId,
                nowMillis = nowMillis
            )
        }
    }

    fun scheduleOrCancel(
        context: Context,
        obligation: UpcomingObligation,
        timezoneId: String = "Africa/Nairobi",
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (obligation.id.isBlank()) return
        val triggerMillis = RecurringBillEngine.computeReminderTriggerMillis(
            obligation = obligation,
            nowMillis = nowMillis,
            timezoneId = timezoneId
        )
        if (triggerMillis == null) {
            cancel(context, obligation.id)
            return
        }
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildAlarmPendingIntent(context, obligation.id)
        alarmManager.cancel(pendingIntent)
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
        }
    }

    fun cancel(context: Context, obligationId: String) {
        if (obligationId.isBlank()) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildAlarmPendingIntent(context, obligationId)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    fun postNotificationNow(
        context: Context,
        obligation: UpcomingObligation,
        currencyCode: String,
        datePattern: String,
        timezoneId: String
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureNotificationChannel(context)

        val formattedAmount = LocaleFormatter.formatMoney(obligation.amount, currencyCode)
        val dueDateStr = LocaleFormatter.formatDate(obligation.dueDateMillis, datePattern, timezoneId)
        val urgency = RecurringBillEngine.classifyUrgency(obligation, System.currentTimeMillis(), timezoneId)
        val countdown = RecurringBillEngine.formatCountdownLabel(obligation, System.currentTimeMillis(), timezoneId)

        val titlePrefix = when (urgency) {
            BillUrgency.OVERDUE -> "Overdue bill"
            BillUrgency.DUE_TODAY -> "Bill due today"
            BillUrgency.DUE_SOON, BillUrgency.UPCOMING -> "Upcoming bill ($countdown)"
            BillUrgency.PAID -> "Bill reminder"
        }
        val contentTitle = "$titlePrefix: ${obligation.title}"
        val refPart = obligation.payeeReference.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        val contentText = "$formattedAmount due $dueDateStr (${obligation.resolvedFrequency.label})$refPart"

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(BillReminderConstants.EXTRA_OPEN_BILLS_TAB, true)
            putExtra(BillReminderConstants.EXTRA_OBLIGATION_ID, obligation.id)
        }
        val tapPendingIntent = PendingIntent.getActivity(
            context,
            notificationIdFor(obligation.id),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, BillReminderConstants.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(contentTitle)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(tapPendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationIdFor(obligation.id), notification)
            true
        }.getOrDefault(false)
    }

    private fun buildAlarmPendingIntent(context: Context, obligationId: String): PendingIntent {
        val intent = Intent(context, BillReminderReceiver::class.java).apply {
            action = BillReminderConstants.ACTION_FIRE_BILL_REMINDER
            putExtra(BillReminderConstants.EXTRA_OBLIGATION_ID, obligationId)
        }
        return PendingIntent.getBroadcast(
            context,
            notificationIdFor(obligationId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notificationIdFor(obligationId: String): Int =
        (obligationId.hashCode() and 0x7FFFFFFF).coerceAtLeast(1000)
}
