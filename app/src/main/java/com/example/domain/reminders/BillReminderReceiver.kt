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

class BillReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BillReminderConstants.ACTION_FIRE_BILL_REMINDER) return
        val obligationId = intent.getStringExtra(BillReminderConstants.EXTRA_OBLIGATION_ID).orEmpty()
        if (obligationId.isBlank()) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = PesaLensRepository(context.applicationContext)
                val profile = repo.observeUserProfile().firstOrNull()
                val currency = profile?.currencyCode?.ifBlank { "KES" } ?: "KES"
                val datePattern = profile?.dateFormatPattern?.ifBlank { "dd/MM/yyyy" } ?: "dd/MM/yyyy"
                val timezoneId = profile?.timezoneId?.ifBlank { "Africa/Nairobi" } ?: "Africa/Nairobi"

                val obligation = repo.getAllObligationsOnce().firstOrNull { it.id == obligationId }
                if (obligation != null && !obligation.paid && obligation.reminderEnabled) {
                    val posted = BillReminderScheduler.postNotificationNow(
                        context = context.applicationContext,
                        obligation = obligation,
                        currencyCode = currency,
                        datePattern = datePattern,
                        timezoneId = timezoneId
                    )
                    if (posted) {
                        repo.markObligationNotified(obligation.id, obligation.dueDateMillis)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = PesaLensRepository(context.applicationContext)
                val profile = repo.observeUserProfile().firstOrNull()
                val timezoneId = profile?.timezoneId?.ifBlank { "Africa/Nairobi" } ?: "Africa/Nairobi"
                val obligations = repo.getAllObligationsOnce()
                BillReminderScheduler.rescheduleAll(
                    context = context.applicationContext,
                    obligations = obligations,
                    timezoneId = timezoneId
                )
                val goals = repo.getAllSavingsGoalsOnce()
                GoalReminderScheduler.rescheduleAll(
                    context = context.applicationContext,
                    goals = goals,
                    timezoneId = timezoneId
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
