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
import com.example.data.model.SavingsGoal
import com.example.domain.engine.GoalMilestoneEngine
import com.example.domain.engine.LocaleFormatter
import com.example.domain.engine.MilestoneUrgency

object GoalReminderConstants {
    const val CHANNEL_ID = "pesalens_goal_reminders"
    const val EXTRA_GOAL_ID = "extra_goal_id"
    const val EXTRA_OPEN_GOALS_TAB = "extra_open_goals_tab"
    const val ACTION_FIRE_GOAL_REMINDER = "com.example.action.FIRE_GOAL_REMINDER"
}

object GoalReminderScheduler {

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
        if (manager.getNotificationChannel(GoalReminderConstants.CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            GoalReminderConstants.CHANNEL_ID,
            context.getString(R.string.goal_reminder_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.goal_reminder_channel_desc)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun rescheduleAll(
        context: Context,
        goals: List<SavingsGoal>,
        timezoneId: String = "Africa/Nairobi",
        nowMillis: Long = System.currentTimeMillis()
    ) {
        ensureNotificationChannel(context)
        goals.forEach { goal ->
            scheduleOrCancel(
                context = context,
                goal = goal,
                timezoneId = timezoneId,
                nowMillis = nowMillis
            )
        }
    }

    fun scheduleOrCancel(
        context: Context,
        goal: SavingsGoal,
        timezoneId: String = "Africa/Nairobi",
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (goal.id.isBlank()) return
        val triggerMillis = GoalMilestoneEngine.computeReminderTriggerMillis(
            goal = goal,
            nowMillis = nowMillis,
            timezoneId = timezoneId
        )
        if (triggerMillis == null) {
            cancel(context, goal.id)
            return
        }
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildAlarmPendingIntent(context, goal.id)
        alarmManager.cancel(pendingIntent)
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
        }
    }

    fun cancel(context: Context, goalId: String) {
        if (goalId.isBlank()) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildAlarmPendingIntent(context, goalId)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    fun postNotificationNow(
        context: Context,
        goal: SavingsGoal,
        currencyCode: String,
        datePattern: String,
        timezoneId: String
    ): Long? {
        if (!hasNotificationPermission(context)) return null
        val target = GoalMilestoneEngine.nextActiveTarget(
            goal = goal,
            nowMillis = System.currentTimeMillis(),
            timezoneId = timezoneId
        ) ?: return null

        ensureNotificationChannel(context)
        val remaining = (target.targetAmount - goal.currentAmount).coerceAtLeast(0.0)
        val remainingStr = LocaleFormatter.formatMoney(remaining, currencyCode)
        val targetAmtStr = LocaleFormatter.formatMoney(target.targetAmount, currencyCode)
        val dueDateStr = LocaleFormatter.formatDate(target.deadlineMillis, datePattern, timezoneId)

        val titlePrefix = when (target.urgency) {
            MilestoneUrgency.OVERDUE -> "Milestone Overdue"
            MilestoneUrgency.DUE_TODAY -> "Goal Milestone Due Today"
            else -> "Savings Milestone Reminder"
        }
        val title = "$titlePrefix: ${goal.title}"
        val body = "${target.label} ($targetAmtStr) • $remainingStr needed • Due $dueDateStr (${target.countdownLabel})"

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(GoalReminderConstants.EXTRA_OPEN_GOALS_TAB, true)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            ("goal_open_" + goal.id).hashCode(),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, GoalReminderConstants.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(("goal_" + goal.id).hashCode(), notification)
        }
        return target.deadlineMillis
    }

    private fun buildAlarmPendingIntent(context: Context, goalId: String): PendingIntent {
        val intent = Intent(context, GoalReminderReceiver::class.java).apply {
            action = GoalReminderConstants.ACTION_FIRE_GOAL_REMINDER
            putExtra(GoalReminderConstants.EXTRA_GOAL_ID, goalId)
        }
        return PendingIntent.getBroadcast(
            context,
            ("goal_alarm_$goalId").hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
