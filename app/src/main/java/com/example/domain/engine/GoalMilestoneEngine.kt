package com.example.domain.engine

import com.example.data.model.GoalMilestone
import com.example.data.model.SavingsGoal
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

enum class MilestoneUrgency {
    REACHED,
    OVERDUE,
    DUE_TODAY,
    DUE_SOON,
    UPCOMING
}

data class EvaluatedMilestone(
    val milestone: GoalMilestone,
    val reached: Boolean,
    val amountRemaining: Double,
    val daysUntilDeadline: Int,
    val urgency: MilestoneUrgency,
    val countdownLabel: String,
    val targetPctOfGoal: Double
)

data class GoalDeadlineTarget(
    val label: String,
    val targetAmount: Double,
    val deadlineMillis: Long,
    val isFinalTarget: Boolean,
    val daysUntilDeadline: Int,
    val urgency: MilestoneUrgency,
    val countdownLabel: String
)

object GoalMilestoneEngine {

    private const val DAY_MS = 86_400_000L

    fun generateQuarterCheckpoints(
        goal: SavingsGoal,
        nowMillis: Long = System.currentTimeMillis()
    ): List<GoalMilestone> {
        val safeTarget = goal.targetAmount.coerceAtLeast(1.0)
        val anchorStart = (goal.createdAt ?: nowMillis).coerceAtMost(nowMillis)
        val safeEnd = goal.targetDateMillis.coerceAtLeast(anchorStart + 4L * DAY_MS)
        val span = (safeEnd - anchorStart).coerceAtLeast(4L * DAY_MS)
        val fractions = listOf(0.25, 0.50, 0.75)

        return fractions.mapIndexed { idx, fraction ->
            val pct = (fraction * 100).roundToInt()
            val amount = BigDecimal.valueOf(safeTarget * fraction)
                .setScale(2, RoundingMode.HALF_UP)
                .toDouble()
            val deadline = (anchorStart + (span * fraction).toLong())
                .coerceAtLeast(nowMillis + (idx + 1L) * DAY_MS)
                .coerceAtMost(safeEnd)
            GoalMilestone(
                id = "preset_${pct}_${goal.id.ifBlank { "goal" }}",
                title = "$pct% Checkpoint",
                targetAmount = amount,
                deadlineMillis = deadline
            )
        }
    }

    fun evaluateMilestones(
        goal: SavingsGoal,
        nowMillis: Long = System.currentTimeMillis(),
        timezoneId: String = "Africa/Nairobi"
    ): List<EvaluatedMilestone> {
        val safeGoalTarget = goal.targetAmount.coerceAtLeast(1.0)
        return goal.milestones
            .filter { it.targetAmount > 0.0 && it.deadlineMillis > 0L }
            .sortedWith(compareBy<GoalMilestone> { it.deadlineMillis }.thenBy { it.targetAmount })
            .map { ms ->
                val remaining = (ms.targetAmount - goal.currentAmount).coerceAtLeast(0.0)
                val reached = remaining <= 0.005
                val daysDelta = daysUntilDeadline(ms.deadlineMillis, nowMillis, timezoneId)
                val urgency = classifyUrgency(reached, daysDelta)
                val countdown = formatCountdownLabel(reached, daysDelta)
                val pct = ((ms.targetAmount / safeGoalTarget) * 100.0).coerceIn(0.0, 100.0)
                EvaluatedMilestone(
                    milestone = ms,
                    reached = reached,
                    amountRemaining = remaining,
                    daysUntilDeadline = daysDelta,
                    urgency = urgency,
                    countdownLabel = countdown,
                    targetPctOfGoal = pct
                )
            }
    }

    fun nextActiveTarget(
        goal: SavingsGoal,
        nowMillis: Long = System.currentTimeMillis(),
        timezoneId: String = "Africa/Nairobi"
    ): GoalDeadlineTarget? {
        if (goal.targetAmount > 0.0 && goal.currentAmount + 0.005 >= goal.targetAmount) {
            return null
        }

        val evaluated = evaluateMilestones(goal, nowMillis, timezoneId)
        val nextUnreached = evaluated.firstOrNull { !it.reached }
        if (nextUnreached != null) {
            return GoalDeadlineTarget(
                label = nextUnreached.milestone.title.ifBlank { "Milestone" },
                targetAmount = nextUnreached.milestone.targetAmount,
                deadlineMillis = nextUnreached.milestone.deadlineMillis,
                isFinalTarget = false,
                daysUntilDeadline = nextUnreached.daysUntilDeadline,
                urgency = nextUnreached.urgency,
                countdownLabel = nextUnreached.countdownLabel
            )
        }

        val finalDays = daysUntilDeadline(goal.targetDateMillis, nowMillis, timezoneId)
        val finalUrgency = classifyUrgency(reached = false, daysDelta = finalDays)
        return GoalDeadlineTarget(
            label = "Final Target",
            targetAmount = goal.targetAmount,
            deadlineMillis = goal.targetDateMillis,
            isFinalTarget = true,
            daysUntilDeadline = finalDays,
            urgency = finalUrgency,
            countdownLabel = formatCountdownLabel(reached = false, daysDelta = finalDays)
        )
    }

    fun computeReminderTriggerMillis(
        goal: SavingsGoal,
        nowMillis: Long = System.currentTimeMillis(),
        timezoneId: String = "Africa/Nairobi"
    ): Long? {
        if (!goal.reminderEnabled) return null
        val nextTarget = nextActiveTarget(goal, nowMillis, timezoneId) ?: return null
        if (goal.lastNotifiedTargetMillis == nextTarget.deadlineMillis) return null

        val tz = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        val leadDays = goal.reminderDaysBefore.coerceIn(0, 30)
        val hour = goal.reminderHour.coerceIn(0, 23)

        val triggerCal = startOfDayCalendar(nextTarget.deadlineMillis, tz).apply {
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
        if (nextTarget.daysUntilDeadline >= -7) {
            return nowMillis + 15_000L
        }
        return null
    }

    fun daysUntilDeadline(
        deadlineMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        timezoneId: String = "Africa/Nairobi"
    ): Int {
        val tz = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Nairobi" })
        val nowCal = startOfDayCalendar(nowMillis, tz)
        val dueCal = startOfDayCalendar(deadlineMillis, tz)
        val diffMillis = dueCal.timeInMillis - nowCal.timeInMillis
        return kotlin.math.round(diffMillis / 86_400_000.0).toInt()
    }

    fun classifyUrgency(reached: Boolean, daysDelta: Int): MilestoneUrgency {
        if (reached) return MilestoneUrgency.REACHED
        return when {
            daysDelta < 0 -> MilestoneUrgency.OVERDUE
            daysDelta == 0 -> MilestoneUrgency.DUE_TODAY
            daysDelta <= 7 -> MilestoneUrgency.DUE_SOON
            else -> MilestoneUrgency.UPCOMING
        }
    }

    fun formatCountdownLabel(reached: Boolean, daysDelta: Int): String {
        if (reached) return "Reached"
        return when {
            daysDelta < -1 -> "Overdue ${-daysDelta}d"
            daysDelta == -1 -> "Overdue 1d"
            daysDelta == 0 -> "Due Today"
            daysDelta == 1 -> "Due Tomorrow"
            else -> "In ${daysDelta}d"
        }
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
