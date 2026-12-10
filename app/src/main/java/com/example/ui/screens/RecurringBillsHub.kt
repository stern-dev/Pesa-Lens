package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.ObligationFrequency
import com.example.data.model.UpcomingObligation
import com.example.domain.engine.BillUrgency
import com.example.domain.engine.LocaleFormatter
import com.example.domain.engine.RecurringBillEngine
import com.example.domain.engine.RecurringBillFilter
import com.example.domain.engine.RecurringBillPreset
import com.example.domain.engine.RecurringBillSummary
import com.example.domain.reminders.BillReminderScheduler
import com.example.domain.reminders.CalendarIntentLauncher
import com.example.ui.PesaLensUiState
import com.example.ui.components.EditorialCard
import com.example.ui.components.GlassFilterChip
import com.example.ui.components.GlassOutlinedButton
import com.example.ui.components.MoneyAmountText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.PesaLensThemeTokens

@Composable
fun rememberNotificationPermissionState(): Pair<Boolean, () -> Unit> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(BillReminderScheduler.hasNotificationPermission(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                granted = BillReminderScheduler.hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        granted = isGranted
    }

    val requestPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            granted = true
        }
    }

    return granted to requestPermission
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.recurringBillsSectionItems(
    state: PesaLensUiState.Ready,
    accountNames: Map<String, String>,
    selectedFilter: RecurringBillFilter,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onSelectFilter: (RecurringBillFilter) -> Unit,
    onOpenNewBill: (RecurringBillPreset?) -> Unit,
    onEditBill: (UpcomingObligation) -> Unit,
    onSettleBill: (UpcomingObligation) -> Unit,
    onTogglePaid: (String, Boolean) -> Unit,
    onToggleReminder: (String, Boolean) -> Unit,
    onAddToCalendar: (UpcomingObligation) -> Unit,
    onSendTestReminder: (UpcomingObligation) -> Unit,
    onDeleteBill: (UpcomingObligation) -> Unit
) {
    val cur = state.locale.currencyCode
    val tz = state.locale.timezoneId
    val datePattern = state.locale.dateFormatPattern
    val summary = RecurringBillEngine.summarize(state.obligations, timezoneId = tz)
    val visibleBills = RecurringBillEngine.filterAndSort(state.obligations, selectedFilter, timezoneId = tz)

    item(key = "bills_header") {
        SectionHeader(
            title = "Recurring Bills Hub",
            subtitle = "Automated offline alerts, cycle rollover & calendar export",
            trailing = {
                Button(
                    onClick = { onOpenNewBill(null) },
                    modifier = Modifier.testTag("add_obligation_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bill")
                }
            }
        )
    }

    item(key = "bills_hero_summary") {
        RecurringBillsSummaryCard(
            summary = summary,
            currencyCode = cur,
            localeTag = state.locale.resolvedLocaleTag
        )
    }

    if (!hasNotificationPermission && summary.activeRemindersCount > 0) {
        item(key = "bills_notification_permission_banner") {
            NotificationPermissionCard(onRequestPermission = onRequestNotificationPermission)
        }
    }

    item(key = "bills_kenyan_presets") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Quick Kenyan Bill Presets",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(RecurringBillEngine.kenyanPresets, key = { it.id }) { preset ->
                    FilledTonalButton(
                        onClick = { onOpenNewBill(preset) },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("bill_preset_${preset.id}")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(preset.label)
                    }
                }
            }
        }
    }

    item(key = "bills_filter_chips") {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(RecurringBillFilter.entries, key = { it.name }) { filter ->
                val count = when (filter) {
                    RecurringBillFilter.ALL -> state.obligations.size
                    RecurringBillFilter.ACTION_NEEDED -> summary.dueWithin7DaysCount
                    RecurringBillFilter.RECURRING -> summary.recurringCount
                    RecurringBillFilter.PAID -> summary.paidCount
                }
                GlassFilterChip(
                    selected = selectedFilter == filter,
                    onClick = { onSelectFilter(filter) },
                    label = { Text("${filter.label} ($count)") },
                    modifier = Modifier.testTag("bill_filter_${filter.name.lowercase()}")
                )
            }
        }
    }

    if (visibleBills.isEmpty()) {
        item(key = "bills_empty_state") {
            EditorialCard {
                Text(
                    text = if (state.obligations.isEmpty()) {
                        "No recurring bills scheduled yet"
                    } else {
                        "No bills match '${selectedFilter.label}'"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Tap a Kenyan preset above or + Bill to set due dates, reminder lead days, and one-tap calendar sync.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        items(visibleBills, key = { it.id }) { ob ->
            RecurringBillCard(
                obligation = ob,
                linkedAccountName = accountNames[ob.accountId],
                currencyCode = cur,
                localeTag = state.locale.resolvedLocaleTag,
                datePattern = datePattern,
                timezoneId = tz,
                onSettle = { onSettleBill(ob) },
                onTogglePaid = { onTogglePaid(ob.id, !ob.paid) },
                onToggleReminder = { onToggleReminder(ob.id, !ob.reminderEnabled) },
                onAddToCalendar = { onAddToCalendar(ob) },
                onSendTestReminder = { onSendTestReminder(ob) },
                onEdit = { onEditBill(ob) },
                onDelete = { onDeleteBill(ob) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecurringBillsSummaryCard(
    summary: RecurringBillSummary,
    currencyCode: String,
    localeTag: String
) {
    val glass = PesaLensThemeTokens.glass
    EditorialCard(
        gradientColors = listOf(glass.heroStart, glass.heroMid, glass.heroEnd),
        showKenyanRibbon = true,
        showShieldWatermark = true
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Monthly Recurring Load",
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.heroInk.copy(alpha = 0.78f)
                )
                Spacer(Modifier.height(2.dp))
                MoneyAmountText(
                    formatted = LocaleFormatter.formatMoney(
                        summary.monthlyNormalizedTotal,
                        currencyCode,
                        localeTag = localeTag
                    ),
                    isDisplay = true,
                    color = glass.heroInk
                )
            }
            if (summary.overdueCount > 0) {
                StatusBadge(
                    text = "${summary.overdueCount} Overdue",
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            } else {
                StatusBadge(
                    text = "${summary.recurringCount} Active",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusBadge(
                text = "Due <=7d: ${LocaleFormatter.formatMoney(summary.dueWithin7DaysTotal, currencyCode, localeTag = localeTag)}",
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            )
            StatusBadge(
                text = "${summary.activeRemindersCount} Reminders On",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
            StatusBadge(
                text = "${summary.calendarSyncedCount} In Calendar",
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NotificationPermissionCard(
    onRequestPermission: () -> Unit
) {
    val context = LocalContext.current
    EditorialCard(containerColor = PesaLensThemeTokens.glass.glassSurface) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = "Automated bill notifications",
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Enable Offline Bill Alerts",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Allow local notifications so PesaLens can alert you ahead of rent, utility, and subscription due dates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(
                onClick = {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                    runCatching { context.startActivity(intent) }.onFailure {
                        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        runCatching { context.startActivity(fallback) }
                    }
                },
                modifier = Modifier.testTag("bill_notification_settings_button")
            ) {
                Text("App Settings")
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onRequestPermission,
                modifier = Modifier.testTag("bill_enable_notifications_button")
            ) {
                Text("Allow Alerts")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecurringBillCard(
    obligation: UpcomingObligation,
    linkedAccountName: String?,
    currencyCode: String,
    localeTag: String,
    datePattern: String,
    timezoneId: String,
    onSettle: () -> Unit,
    onTogglePaid: () -> Unit,
    onToggleReminder: () -> Unit,
    onAddToCalendar: () -> Unit,
    onSendTestReminder: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val urgency = RecurringBillEngine.classifyUrgency(obligation, timezoneId = timezoneId)
    val countdown = RecurringBillEngine.formatCountdownLabel(obligation, timezoneId = timezoneId)
    val isRecurring = obligation.resolvedFrequency != ObligationFrequency.ONE_TIME

    val badgeColors = when (urgency) {
        BillUrgency.OVERDUE -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        BillUrgency.DUE_TODAY -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        BillUrgency.DUE_SOON -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        BillUrgency.UPCOMING -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        BillUrgency.PAID -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }

    EditorialCard(modifier = Modifier.testTag("bill_card_${obligation.id}")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = obligation.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    StatusBadge(
                        text = countdown,
                        containerColor = badgeColors.first,
                        contentColor = badgeColors.second
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${obligation.resolvedType.label} • Due ${LocaleFormatter.formatDate(obligation.dueDateMillis, datePattern, timezoneId)} • ${obligation.resolvedFrequency.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (obligation.payeeReference.isNotBlank()) {
                    Text(
                        text = obligation.payeeReference,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (!linkedAccountName.isNullOrBlank()) {
                    Text(
                        text = "Pay from: $linkedAccountName",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            MoneyAmountText(
                formatted = LocaleFormatter.formatMoney(obligation.amount, currencyCode, localeTag = localeTag)
            )
        }

        Spacer(Modifier.height(8.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GlassFilterChip(
                selected = obligation.reminderEnabled && !obligation.paid,
                onClick = onToggleReminder,
                leadingIcon = {
                    Icon(
                        imageVector = if (obligation.reminderEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    val label = if (!obligation.reminderEnabled) {
                        "Alert Paused"
                    } else if (obligation.reminderDaysBefore == 0) {
                        "Due day @ ${String.format("%02d:00", obligation.reminderHour)}"
                    } else {
                        "${obligation.reminderDaysBefore}d before @ ${String.format("%02d:00", obligation.reminderHour)}"
                    }
                    Text(label)
                },
                modifier = Modifier.testTag("bill_reminder_chip_${obligation.id}")
            )

            if (isRecurring) {
                StatusBadge(
                    text = if (obligation.autoAdvanceOnPay) "Auto-rollover" else "Manual rollover",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (obligation.calendarAddedAtMillis != null) {
                StatusBadge(
                    text = "In Calendar",
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!obligation.paid) {
                    FilledTonalButton(
                        onClick = onSettle,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("bill_pay_button_${obligation.id}")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isRecurring && obligation.autoAdvanceOnPay) "Pay & Next" else "Pay & Sync")
                    }
                } else {
                    TextButton(
                        onClick = onTogglePaid,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("bill_reopen_button_${obligation.id}")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reopen")
                    }
                }

                GlassOutlinedButton(
                    onClick = onAddToCalendar,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("bill_calendar_button_${obligation.id}")
                ) {
                    Icon(
                        imageVector = if (obligation.calendarAddedAtMillis != null) Icons.Rounded.EventAvailable else Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Calendar")
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!obligation.paid && obligation.reminderEnabled) {
                    IconButton(
                        onClick = onSendTestReminder,
                        modifier = Modifier.testTag("bill_test_alert_${obligation.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "Send test alert notification",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("bill_edit_${obligation.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit recurring bill",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("bill_delete_${obligation.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Delete recurring bill",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

fun handleCalendarLaunch(
    context: android.content.Context,
    obligation: UpcomingObligation,
    currencyCode: String,
    timezoneId: String,
    onMarkedAdded: (String) -> Unit,
    onMessage: (String) -> Unit
) {
    val launched = CalendarIntentLauncher.launchAddToCalendar(
        context = context,
        obligation = obligation,
        currencyCode = currencyCode,
        timezoneId = timezoneId
    )
    if (launched) {
        if (obligation.id.isNotBlank()) {
            onMarkedAdded(obligation.id)
        }
    } else {
        onMessage("No Calendar app found on this device to open the event.")
    }
}
