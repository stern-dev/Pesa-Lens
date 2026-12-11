package com.example

import com.example.data.model.GoalMilestone
import com.example.data.model.SavingsGoal
import com.example.domain.engine.GoalMilestoneEngine
import com.example.domain.engine.MilestoneUrgency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class GoalMilestoneEngineTest {

    private val tzId = "Africa/Nairobi"
    private val tz = TimeZone.getTimeZone(tzId)

    private fun nairobiMillis(year: Int, monthZeroBased: Int, day: Int, hour: Int = 12): Long {
        return Calendar.getInstance(tz).apply {
            set(year, monthZeroBased, day, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun generateQuarterCheckpoints_creates25_50_75PercentMilestonesInOrder() {
        val start = nairobiMillis(2026, Calendar.JANUARY, 1)
        val end = nairobiMillis(2026, Calendar.MAY, 1)
        val now = nairobiMillis(2026, Calendar.JANUARY, 5)

        val goal = SavingsGoal(
            id = "goal_1",
            title = "Emergency Vault",
            targetAmount = 100_000.0,
            currentAmount = 10_000.0,
            targetDateMillis = end,
            createdAt = start
        )

        val milestones = GoalMilestoneEngine.generateQuarterCheckpoints(goal, nowMillis = now)

        assertEquals(3, milestones.size)
        assertEquals("25% Checkpoint", milestones[0].title)
        assertEquals(25_000.0, milestones[0].targetAmount, 0.01)
        assertEquals("50% Checkpoint", milestones[1].title)
        assertEquals(50_000.0, milestones[1].targetAmount, 0.01)
        assertEquals("75% Checkpoint", milestones[2].title)
        assertEquals(75_000.0, milestones[2].targetAmount, 0.01)

        assertTrue(milestones[0].deadlineMillis < milestones[1].deadlineMillis)
        assertTrue(milestones[1].deadlineMillis < milestones[2].deadlineMillis)
        assertTrue(milestones[2].deadlineMillis <= end)
    }

    @Test
    fun evaluateMilestones_computesReachedAndUrgencyStates() {
        val now = nairobiMillis(2026, Calendar.MARCH, 10)
        val goal = SavingsGoal(
            id = "goal_2",
            title = "Land Deposit",
            targetAmount = 400_000.0,
            currentAmount = 120_000.0,
            targetDateMillis = nairobiMillis(2026, Calendar.JUNE, 30),
            milestones = listOf(
                GoalMilestone("m1", "25% Checkpoint", 100_000.0, nairobiMillis(2026, Calendar.MARCH, 1)),
                GoalMilestone("m2", "40% Mid", 160_000.0, nairobiMillis(2026, Calendar.MARCH, 8)),
                GoalMilestone("m3", "50% Checkpoint", 200_000.0, nairobiMillis(2026, Calendar.MARCH, 10)),
                GoalMilestone("m4", "75% Checkpoint", 300_000.0, nairobiMillis(2026, Calendar.MARCH, 14)),
                GoalMilestone("m5", "90% Push", 360_000.0, nairobiMillis(2026, Calendar.APRIL, 1))
            )
        )

        val evaluated = GoalMilestoneEngine.evaluateMilestones(goal, nowMillis = now, timezoneId = tzId)

        assertEquals(5, evaluated.size)

        assertTrue(evaluated[0].reached)
        assertEquals(MilestoneUrgency.REACHED, evaluated[0].urgency)
        assertEquals("Reached", evaluated[0].countdownLabel)

        assertFalse(evaluated[1].reached)
        assertEquals(MilestoneUrgency.OVERDUE, evaluated[1].urgency)
        assertEquals("Overdue 2d", evaluated[1].countdownLabel)

        assertEquals(MilestoneUrgency.DUE_TODAY, evaluated[2].urgency)
        assertEquals("Due Today", evaluated[2].countdownLabel)

        assertEquals(MilestoneUrgency.DUE_SOON, evaluated[3].urgency)
        assertEquals("In 4d", evaluated[3].countdownLabel)

        assertEquals(MilestoneUrgency.UPCOMING, evaluated[4].urgency)
        assertEquals("In 22d", evaluated[4].countdownLabel)
    }

    @Test
    fun nextActiveTarget_advancesFromCheckpointToFinalThenNullWhenFunded() {
        val now = nairobiMillis(2026, Calendar.APRIL, 1)
        val milestones = listOf(
            GoalMilestone("m1", "25% Checkpoint", 25_000.0, nairobiMillis(2026, Calendar.APRIL, 10)),
            GoalMilestone("m2", "50% Checkpoint", 50_000.0, nairobiMillis(2026, Calendar.MAY, 1))
        )
        val finalDate = nairobiMillis(2026, Calendar.JUNE, 1)

        val baseGoal = SavingsGoal(
            id = "goal_3",
            title = "Car Fund",
            targetAmount = 100_000.0,
            currentAmount = 30_000.0,
            targetDateMillis = finalDate,
            milestones = milestones
        )

        // m1 reached (30k >= 25k) -> next active should be m2
        val target1 = GoalMilestoneEngine.nextActiveTarget(baseGoal, nowMillis = now, timezoneId = tzId)
        assertNotNull(target1)
        assertEquals("50% Checkpoint", target1?.label)
        assertFalse(target1!!.isFinalTarget)

        // Both milestones reached (60k >= 50k) -> next active should be Final Target
        val target2 = GoalMilestoneEngine.nextActiveTarget(
            baseGoal.copy(currentAmount = 60_000.0),
            nowMillis = now,
            timezoneId = tzId
        )
        assertNotNull(target2)
        assertEquals("Final Target", target2?.label)
        assertTrue(target2!!.isFinalTarget)
        assertEquals(finalDate, target2.deadlineMillis)

        // Fully funded -> null
        val targetDone = GoalMilestoneEngine.nextActiveTarget(
            baseGoal.copy(currentAmount = 100_000.0),
            nowMillis = now,
            timezoneId = tzId
        )
        assertNull(targetDone)
    }

    @Test
    fun computeReminderTriggerMillis_respectsLeadDaysSuppressionAndDisabledFlag() {
        val now = nairobiMillis(2026, Calendar.MAY, 1, hour = 8)
        val due = nairobiMillis(2026, Calendar.MAY, 10, hour = 12)
        val goal = SavingsGoal(
            id = "goal_4",
            title = "School Fees",
            targetAmount = 50_000.0,
            currentAmount = 10_000.0,
            targetDateMillis = due,
            milestones = listOf(GoalMilestone("m1", "Halfway", 25_000.0, due)),
            reminderEnabled = true,
            reminderDaysBefore = 3,
            reminderHour = 9
        )

        // Disabled -> null
        assertNull(
            GoalMilestoneEngine.computeReminderTriggerMillis(
                goal.copy(reminderEnabled = false),
                nowMillis = now,
                timezoneId = tzId
            )
        )

        // Enabled -> May 7 at 09:00 EAT
        val expectedTrigger = nairobiMillis(2026, Calendar.MAY, 7, hour = 9)
        val actualTrigger = GoalMilestoneEngine.computeReminderTriggerMillis(
            goal,
            nowMillis = now,
            timezoneId = tzId
        )
        assertEquals(expectedTrigger, actualTrigger)

        // Already notified for this exact deadline -> suppressed (null)
        assertNull(
            GoalMilestoneEngine.computeReminderTriggerMillis(
                goal.copy(lastNotifiedTargetMillis = due),
                nowMillis = now,
                timezoneId = tzId
            )
        )

        // Inside reminder lead window (due tomorrow) -> fires shortly (+15s)
        val nearNow = nairobiMillis(2026, Calendar.MAY, 9, hour = 11)
        val nearTrigger = GoalMilestoneEngine.computeReminderTriggerMillis(
            goal,
            nowMillis = nearNow,
            timezoneId = tzId
        )
        assertEquals(nearNow + 15_000L, nearTrigger)

        // Overdue beyond 7 days -> null (stale)
        val staleNow = nairobiMillis(2026, Calendar.MAY, 20, hour = 11)
        assertNull(
            GoalMilestoneEngine.computeReminderTriggerMillis(
                goal,
                nowMillis = staleNow,
                timezoneId = tzId
            )
        )
    }
}
