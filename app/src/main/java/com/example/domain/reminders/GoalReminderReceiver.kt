package com.example.domain.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.repository.PesaLensRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

class GoalReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != GoalReminderConstants.ACTION_FIRE_GOAL_REMINDER) return
        val goalId = intent.getStringExtra(GoalReminderConstants.EXTRA_GOAL_ID).orEmpty()
        if (goalId.isBlank()) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = PesaLensRepository(context.applicationContext)
                val profile = repo.observeUserProfile().firstOrNull()
                val currency = profile?.currencyCode?.ifBlank { "KES" } ?: "KES"
                val datePattern = profile?.dateFormatPattern?.ifBlank { "dd/MM/yyyy" } ?: "dd/MM/yyyy"
                val timezoneId = profile?.timezoneId?.ifBlank { "Africa/Nairobi" } ?: "Africa/Nairobi"

                val goal = repo.getAllSavingsGoalsOnce().firstOrNull { it.id == goalId }
                if (goal != null && goal.reminderEnabled) {
                    val notifiedTargetMillis = GoalReminderScheduler.postNotificationNow(
                        context = context.applicationContext,
                        goal = goal,
                        currencyCode = currency,
                        datePattern = datePattern,
                        timezoneId = timezoneId
                    )
                    if (notifiedTargetMillis != null) {
                        repo.markGoalNotified(goal.id, notifiedTargetMillis)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
