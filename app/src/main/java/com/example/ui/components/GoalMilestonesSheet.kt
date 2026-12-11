package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.GoalMilestone
import com.example.data.model.SavingsGoal
import com.example.domain.engine.GoalMilestoneEngine
import com.example.domain.engine.LocaleFormatter
import com.example.domain.engine.MilestoneUrgency
import com.example.ui.theme.PesaLensThemeTokens
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GoalMilestonesSheet(
    goal: SavingsGoal,
    currencyCode: String,
    datePattern: String,
    timezoneId: String,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onSendTestReminder: (SavingsGoal) -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        milestones: List<GoalMilestone>,
        reminderEnabled: Boolean,
        reminderDaysBefore: Int,
        reminderHour: Int
    ) -> Unit
) {
    val glass = PesaLensThemeTokens.glass
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var milestones by remember(goal.id, goal.milestones) {
        mutableStateOf(
            goal.milestones.sortedWith(compareBy<GoalMilestone> { it.deadlineMillis }.thenBy { it.targetAmount })
        )
    }
    var reminderEnabled by remember(goal.id, goal.reminderEnabled) {
        mutableStateOf(goal.reminderEnabled)
    }
    var reminderDaysBefore by remember(goal.id, goal.reminderDaysBefore) {
        mutableIntStateOf(goal.reminderDaysBefore.coerceIn(0, 30))
    }
    var reminderHour by remember(goal.id, goal.reminderHour) {
        mutableIntStateOf(goal.reminderHour.coerceIn(0, 23))
    }

    var showCustomAdder by remember { mutableStateOf(false) }
    var customTitle by remember { mutableStateOf("") }
    var customAmount by remember { mutableStateOf("") }
    var customDate by remember(goal.targetDateMillis) {
        val suggested = ((System.currentTimeMillis() + goal.targetDateMillis) / 2L)
            .coerceAtLeast(System.currentTimeMillis() + 86_400_000L)
        mutableStateOf(LocaleFormatter.formatDate(suggested, datePattern, timezoneId))
    }
    var customAttempted by remember { mutableStateOf(false) }

    val parsedCustomAmt = customAmount.replace(",", "").toDoubleOrNull() ?: 0.0
    val parsedCustomDate = LocaleFormatter.parseDateInputMillis(customDate, datePattern, timezoneId)

    val previewGoal = remember(goal, milestones, reminderEnabled, reminderDaysBefore, reminderHour) {
        goal.copy(
            milestones = milestones,
            reminderEnabled = reminderEnabled,
            reminderDaysBefore = reminderDaysBefore,
            reminderHour = reminderHour
        )
    }
    val evaluatedList = remember(previewGoal, timezoneId) {
        GoalMilestoneEngine.evaluateMilestones(previewGoal, timezoneId = timezoneId)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = glass.glassDialog,
        contentColor = MaterialTheme.colorScheme.onSurface,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        modifier = Modifier.testTag("goal_milestones_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Flag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "${goal.title} • Milestones",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Target ${LocaleFormatter.formatMoney(goal.targetAmount, currencyCode)} by ${LocaleFormatter.formatDate(goal.targetDateMillis, datePattern, timezoneId)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close milestones sheet")
                }
            }

            KenyanFlagRibbon(height = 2.dp)

            // Quick Actions: 25/50/75 Presets + Custom Milestone Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassTonalButton(
                    onClick = {
                        milestones = GoalMilestoneEngine.generateQuarterCheckpoints(goal)
                        showCustomAdder = false
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("goal_generate_presets_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("25 / 50 / 75%", maxLines = 1)
                }
                GlassOutlinedButton(
                    onClick = { showCustomAdder = !showCustomAdder },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("goal_toggle_custom_milestone_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Custom", maxLines = 1)
                }
            }

            // Custom Milestone Adder
            AnimatedVisibility(visible = showCustomAdder) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(glass.glassChip)
                        .border(BorderStroke(1.dp, glass.glassRimBorder.copy(alpha = 0.6f)), MaterialTheme.shapes.small)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Add Custom Milestone Checkpoint",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    GlassTextField(
                        value = customTitle,
                        onValueChange = { customTitle = it },
                        label = { Text("Milestone Name (e.g. Halfway Buffer)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("milestone_custom_title_input")
                    )
                    GlassTextField(
                        value = customAmount,
                        onValueChange = { customAmount = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text("Checkpoint Amount ($currencyCode)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = customAttempted && parsedCustomAmt <= 0.0,
                        supportingText = if (customAttempted && parsedCustomAmt <= 0.0) {
                            { Text("Enter an amount greater than 0") }
                        } else null,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("milestone_custom_amount_input")
                    )
                    GlassTextField(
                        value = customDate,
                        onValueChange = { customDate = it },
                        label = { Text("Deadline ($datePattern)") },
                        isError = customAttempted && parsedCustomDate == null,
                        supportingText = if (customAttempted && parsedCustomDate == null) {
                            { Text("Use format $datePattern") }
                        } else null,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("milestone_custom_date_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { showCustomAdder = false },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) { Text("Cancel") }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                customAttempted = true
                                if (parsedCustomAmt > 0.0 && parsedCustomDate != null) {
                                    val titleToUse = customTitle.trim().ifBlank {
                                        val pct = ((parsedCustomAmt / goal.targetAmount.coerceAtLeast(1.0)) * 100.0).toInt().coerceIn(1, 100)
                                        "$pct% Checkpoint"
                                    }
                                    val newItem = GoalMilestone(
                                        id = "ms_${UUID.randomUUID().toString().take(8)}",
                                        title = titleToUse,
                                        targetAmount = parsedCustomAmt.coerceAtMost(goal.targetAmount.coerceAtLeast(parsedCustomAmt)),
                                        deadlineMillis = parsedCustomDate
                                    )
                                    milestones = (milestones + newItem)
                                        .sortedWith(compareBy<GoalMilestone> { it.deadlineMillis }.thenBy { it.targetAmount })
                                    customTitle = ""
                                    customAmount = ""
                                    customAttempted = false
                                    showCustomAdder = false
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("milestone_custom_add_button")
                        ) {
                            Text("Add Checkpoint")
                        }
                    }
                }
            }

            // Milestone Checkpoints List
            if (evaluatedList.isEmpty()) {
                Surface(
                    color = glass.glassChip.copy(alpha = 0.7f),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, glass.glassRimBorder.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No intermediate milestones yet. Tap 25 / 50 / 75% or Custom to add dated checkpoints—reminders also watch your final target date.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    evaluatedList.forEach { eval ->
                        val ms = eval.milestone
                        val badgeBg = when (eval.urgency) {
                            MilestoneUrgency.REACHED -> MaterialTheme.colorScheme.primaryContainer
                            MilestoneUrgency.OVERDUE -> MaterialTheme.colorScheme.errorContainer
                            MilestoneUrgency.DUE_TODAY, MilestoneUrgency.DUE_SOON -> MaterialTheme.colorScheme.tertiaryContainer
                            MilestoneUrgency.UPCOMING -> MaterialTheme.colorScheme.secondaryContainer
                        }
                        val badgeFg = when (eval.urgency) {
                            MilestoneUrgency.REACHED -> MaterialTheme.colorScheme.onPrimaryContainer
                            MilestoneUrgency.OVERDUE -> MaterialTheme.colorScheme.onErrorContainer
                            MilestoneUrgency.DUE_TODAY, MilestoneUrgency.DUE_SOON -> MaterialTheme.colorScheme.onTertiaryContainer
                            MilestoneUrgency.UPCOMING -> MaterialTheme.colorScheme.onSecondaryContainer
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(glass.glassChip)
                                .border(BorderStroke(1.dp, glass.glassRimBorder.copy(alpha = 0.55f)), MaterialTheme.shapes.small)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ms.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${LocaleFormatter.formatMoney(ms.targetAmount, currencyCode)} • Due ${LocaleFormatter.formatDate(ms.deadlineMillis, datePattern, timezoneId)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            StatusBadge(
                                text = eval.countdownLabel,
                                containerColor = badgeBg,
                                contentColor = badgeFg
                            )
                            IconButton(
                                onClick = {
                                    milestones = milestones.filterNot { it.id == ms.id }
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Remove ${ms.title}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Reminder Configuration Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(glass.glassChip)
                    .border(BorderStroke(1.dp, glass.glassRimBorder.copy(alpha = 0.6f)), MaterialTheme.shapes.small)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Milestone & deadline alerts",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Notify before next unreached checkpoint",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { enable ->
                            reminderEnabled = enable
                            if (enable && !hasNotificationPermission) {
                                onRequestNotificationPermission()
                            }
                        },
                        modifier = Modifier.testTag("goal_reminder_switch")
                    )
                }

                AnimatedVisibility(visible = reminderEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Remind me",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                0 to "On deadline",
                                1 to "1 day before",
                                3 to "3 days before",
                                7 to "7 days before"
                            ).forEach { (days, label) ->
                                GlassFilterChip(
                                    selected = reminderDaysBefore == days,
                                    onClick = { reminderDaysBefore = days },
                                    label = { Text(label, maxLines = 1) }
                                )
                            }
                        }

                        Text(
                            text = "Reminder time",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(8, 9, 12, 18, 20).forEach { hr ->
                                GlassFilterChip(
                                    selected = reminderHour == hr,
                                    onClick = { reminderHour = hr },
                                    label = { Text(String.format(java.util.Locale.US, "%02d:00", hr), maxLines = 1) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { onSendTestReminder(previewGoal) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("goal_test_reminder_button")
                            ) {
                                Text("Preview Alert")
                            }
                        }
                    }
                }
            }

            // Save / Cancel Footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Cancel")
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        onSave(milestones, reminderEnabled, reminderDaysBefore, reminderHour)
                        onDismiss()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("goal_milestones_save_button")
                ) {
                    Text("Save Milestones")
                }
            }
        }
    }
}
