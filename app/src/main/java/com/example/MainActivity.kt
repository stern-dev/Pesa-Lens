package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.core.configureAppCheck
import com.example.data.repository.EastAfricanFxRepository
import com.example.data.repository.LocalMpesaSmsRepository
import com.example.data.repository.PesaLensRepository
import com.example.domain.ai.GeminiExplanationService
import com.example.domain.engine.TransactionPrefill
import com.example.domain.importparser.MpesaSmsSyncPreferences
import com.example.domain.reminders.BillReminderConstants
import com.example.domain.reminders.BillReminderScheduler
import com.example.domain.reminders.GoalReminderConstants
import com.example.domain.reminders.GoalReminderScheduler
import com.example.ui.PesaLensUiState
import com.example.ui.PesaLensViewModel
import com.example.ui.components.AmbientGlassBackdrop
import com.example.ui.components.EditorialCard
import com.example.ui.components.GlassChromeDivider
import com.example.ui.components.KenyanFlagRibbon
import com.example.ui.screens.AddTransactionDialog
import com.example.ui.screens.DecisionRoomScreen
import com.example.ui.screens.GeminiChatSheet
import com.example.ui.screens.InsightsAndHealthScreen
import com.example.ui.screens.MoneyHubScreen
import com.example.ui.screens.PlanningAndDebtScreen
import com.example.ui.screens.PulseScreen
import com.example.ui.screens.SettingsDialog
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.PesaLensTheme
import com.example.ui.theme.PesaLensThemeTokens
import com.example.ui.theme.ThemePreferenceResolver
import com.example.ui.theme.ThemePreferenceStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {
    private val _sharedSmsFlow = MutableStateFlow<String?>(null)
    private val sharedSmsFlow = _sharedSmsFlow.asStateFlow()
    private val _openBillsTabFlow = MutableStateFlow(false)
    private val openBillsTabFlow = _openBillsTabFlow.asStateFlow()
    private val _openGoalsTabFlow = MutableStateFlow(false)
    private val openGoalsTabFlow = _openGoalsTabFlow.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        BillReminderScheduler.ensureNotificationChannel(this)
        GoalReminderScheduler.ensureNotificationChannel(this)
        val themeStore = ThemePreferenceStore(applicationContext)
        captureIncomingIntents(intent)

        setContent {
            val sharedSms by sharedSmsFlow.collectAsStateWithLifecycle()
            val openBillsTab by openBillsTabFlow.collectAsStateWithLifecycle()
            val openGoalsTab by openGoalsTabFlow.collectAsStateWithLifecycle()
            val themeMode by themeStore.themeMode.collectAsStateWithLifecycle()
            val systemInDark = isSystemInDarkTheme()
            val resolvedDarkTheme = ThemePreferenceResolver.resolveIsDarkTheme(themeMode, systemInDark)

            SideEffect {
                val barStyle = if (resolvedDarkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            PesaLensTheme(darkTheme = resolvedDarkTheme) {
                AmbientGlassBackdrop(modifier = Modifier.fillMaxSize()) {
                    AppNavigation(
                        sharedSmsText = sharedSms,
                        onConsumeSharedSms = { _sharedSmsFlow.value = null },
                        openBillsTab = openBillsTab,
                        onConsumeOpenBillsTab = { _openBillsTabFlow.value = false },
                        openGoalsTab = openGoalsTab,
                        onConsumeOpenGoalsTab = { _openGoalsTabFlow.value = false },
                        themeMode = themeMode,
                        resolvedDarkTheme = resolvedDarkTheme,
                        onSelectThemeMode = themeStore::setThemeMode
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureIncomingIntents(intent)
    }

    private fun captureIncomingIntents(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            if (!sharedText.isNullOrBlank()) {
                _sharedSmsFlow.value = sharedText
            }
        }
        if (intent?.getBooleanExtra(BillReminderConstants.EXTRA_OPEN_BILLS_TAB, false) == true) {
            _openBillsTabFlow.value = true
        }
        if (intent?.getBooleanExtra(GoalReminderConstants.EXTRA_OPEN_GOALS_TAB, false) == true) {
            _openGoalsTabFlow.value = true
        }
    }
}

private enum class PesaLensTab(
    val titleRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    PULSE(R.string.nav_pulse, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_pulse"),
    MONEY_HUB(R.string.nav_money_hub, Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_money_hub"),
    DECISION_ROOM(R.string.nav_decision_room, Icons.Rounded.AutoGraph, Icons.Outlined.AutoGraph, "nav_decision_room"),
    PLANNING(R.string.nav_planning, Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth, "nav_planning"),
    INSIGHTS(R.string.nav_insights, Icons.Rounded.Analytics, Icons.Outlined.Analytics, "nav_insights")
}

@Composable
fun AppNavigation(
    sharedSmsText: String? = null,
    onConsumeSharedSms: () -> Unit = {},
    openBillsTab: Boolean = false,
    onConsumeOpenBillsTab: () -> Unit = {},
    openGoalsTab: Boolean = false,
    onConsumeOpenGoalsTab: () -> Unit = {},
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    resolvedDarkTheme: Boolean = true,
    onSelectThemeMode: (AppThemeMode) -> Unit = {}
) {
    val viewModel: PesaLensViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val repo = PesaLensRepository(app)
                val smsRepo = LocalMpesaSmsRepository(app)
                val fxRepo = EastAfricanFxRepository(app)
                val ai = GeminiExplanationService()
                PesaLensViewModel(
                    repository = repo,
                    smsRepository = smsRepo,
                    aiService = ai,
                    currentUserId = PesaLensRepository.LOCAL_USER_ID,
                    displayName = "Offline Vault",
                    fxRepository = fxRepo
                )
            }
        }
    )
    PesaLensWorkspace(
        viewModel = viewModel,
        sharedSmsText = sharedSmsText,
        onConsumeSharedSms = onConsumeSharedSms,
        openBillsTab = openBillsTab,
        onConsumeOpenBillsTab = onConsumeOpenBillsTab,
        openGoalsTab = openGoalsTab,
        onConsumeOpenGoalsTab = onConsumeOpenGoalsTab,
        themeMode = themeMode,
        resolvedDarkTheme = resolvedDarkTheme,
        onSelectThemeMode = onSelectThemeMode
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PesaLensWorkspace(
    viewModel: PesaLensViewModel,
    sharedSmsText: String?,
    onConsumeSharedSms: () -> Unit,
    openBillsTab: Boolean,
    onConsumeOpenBillsTab: () -> Unit,
    openGoalsTab: Boolean,
    onConsumeOpenGoalsTab: () -> Unit,
    themeMode: AppThemeMode,
    resolvedDarkTheme: Boolean,
    onSelectThemeMode: (AppThemeMode) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val decisionInput by viewModel.decisionInput.collectAsStateWithLifecycle()
    val comparisonA by viewModel.comparisonSlotA.collectAsStateWithLifecycle()
    val comparisonB by viewModel.comparisonSlotB.collectAsStateWithLifecycle()
    val decisionAiState by viewModel.decisionAiState.collectAsStateWithLifecycle()
    val insightsAiState by viewModel.insightsAiState.collectAsStateWithLifecycle()
    val importPreview by viewModel.importPreview.collectAsStateWithLifecycle()
    val lastImportSummary by viewModel.lastImportSummary.collectAsStateWithLifecycle()
    val smsVaultRecords by viewModel.smsVaultRecords.collectAsStateWithLifecycle()
    val lastSmsScanSummary by viewModel.lastSmsScanSummary.collectAsStateWithLifecycle()
    val chatUiState by viewModel.chatUiState.collectAsStateWithLifecycle()
    val fxRates by viewModel.fxRates.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by remember { mutableStateOf(PesaLensTab.PULSE) }
    var moneyHubSubTab by remember { mutableIntStateOf(0) }
    var planningSubTab by remember { mutableIntStateOf(0) }
    var dismissedBudgetAlertFingerprint by remember { mutableStateOf<String?>(null) }
    var showAddTxDialog by remember { mutableStateOf(false) }
    var txPrefill by remember { mutableStateOf<TransactionPrefill?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showChatSheet by remember { mutableStateOf(false) }

    val readySnapshot = uiState as? PesaLensUiState.Ready
    LaunchedEffect(readySnapshot?.obligations, readySnapshot?.locale?.timezoneId) {
        if (readySnapshot != null) {
            BillReminderScheduler.rescheduleAll(
                context = context,
                obligations = readySnapshot.obligations,
                timezoneId = readySnapshot.locale.timezoneId
            )
        }
    }

    LaunchedEffect(readySnapshot?.savingsGoals, readySnapshot?.locale?.timezoneId) {
        if (readySnapshot != null) {
            GoalReminderScheduler.rescheduleAll(
                context = context,
                goals = readySnapshot.savingsGoals,
                timezoneId = readySnapshot.locale.timezoneId
            )
        }
    }

    LaunchedEffect(readySnapshot != null) {
        val s = readySnapshot ?: return@LaunchedEffect
        if (MpesaSmsSyncPreferences.shouldRunAutoSync(context)) {
            viewModel.syncMpesaInbox(
                context = context,
                timezoneId = s.locale.timezoneId,
                currencyCode = s.locale.currencyCode,
                localeTag = s.locale.resolvedLocaleTag,
                autoImport = MpesaSmsSyncPreferences.isAutoImportEnabled(context),
                combineFeeWithMain = MpesaSmsSyncPreferences.isCombineFeeEnabled(context),
                userInitiated = false
            )
        }
    }

    DisposableEffect(lifecycleOwner, readySnapshot != null) {
        val observer = LifecycleEventObserver { _, event ->
            val s = readySnapshot ?: return@LifecycleEventObserver
            if (event == Lifecycle.Event.ON_RESUME && MpesaSmsSyncPreferences.shouldRunAutoSync(context)) {
                viewModel.syncMpesaInbox(
                    context = context,
                    timezoneId = s.locale.timezoneId,
                    currencyCode = s.locale.currencyCode,
                    localeTag = s.locale.resolvedLocaleTag,
                    autoImport = MpesaSmsSyncPreferences.isAutoImportEnabled(context),
                    combineFeeWithMain = MpesaSmsSyncPreferences.isCombineFeeEnabled(context),
                    userInitiated = false
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(sharedSmsText) {
        if (!sharedSmsText.isNullOrBlank()) {
            moneyHubSubTab = 0
            currentTab = PesaLensTab.MONEY_HUB
        }
    }

    LaunchedEffect(openBillsTab) {
        if (openBillsTab) {
            planningSubTab = 2
            currentTab = PesaLensTab.PLANNING
            onConsumeOpenBillsTab()
        }
    }

    LaunchedEffect(openGoalsTab) {
        if (openGoalsTab) {
            planningSubTab = 1
            currentTab = PesaLensTab.PLANNING
            onConsumeOpenGoalsTab()
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Back button returns secondary tabs to Pulse home tab cleanly
    BackHandler(enabled = currentTab != PesaLensTab.PULSE) {
        currentTab = PesaLensTab.PULSE
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        val glass = PesaLensThemeTokens.glass

        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = glass.glassDialog,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        actionColor = MaterialTheme.colorScheme.primary
                    )
                }
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { showChatSheet = true },
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = stringResource(R.string.chatbot_fab_label)
                        )
                    },
                    text = { Text(stringResource(R.string.chatbot_fab_label)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("gemini_chat_fab")
                )
            },
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.headlineMedium
                                )
                                Text(
                                    text = stringResource(currentTab.titleRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { showSettingsDialog = true },
                                modifier = Modifier.testTag("settings_button")
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Workspace settings")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = glass.glassChrome,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                            actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                    GlassChromeDivider()
                    KenyanFlagRibbon(height = 2.5.dp)
                    if (isBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    Column {
                        GlassChromeDivider()
                        NavigationBar(
                            containerColor = glass.glassChrome,
                            tonalElevation = 0.dp
                        ) {
                            val navColors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            PesaLensTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        if (tab == PesaLensTab.MONEY_HUB) moneyHubSubTab = 0
                                        currentTab = tab
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.titleRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.titleRes), maxLines = 1) },
                                    colors = navColors,
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = glass.glassChrome) {
                        val railColors = NavigationRailItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PesaLensTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (tab == PesaLensTab.MONEY_HUB) moneyHubSubTab = 0
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.titleRes)
                                    )
                                },
                                label = { Text(stringResource(tab.titleRes)) },
                                colors = railColors,
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                    VerticalDivider(thickness = 1.dp, color = glass.glassChromeBorder)
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 880.dp).fillMaxSize()) {
                        when (val s = uiState) {
                            is PesaLensUiState.Loading -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            }
                            is PesaLensUiState.Error -> {
                                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                                    EditorialCard(containerColor = MaterialTheme.colorScheme.errorContainer) {
                                        Text("Unable to sync workspace", style = MaterialTheme.typography.titleMedium)
                                        Spacer(Modifier.height(4.dp))
                                        Text(s.message, style = MaterialTheme.typography.bodySmall)
                                        Spacer(Modifier.height(12.dp))
                                        Button(
                                            onClick = viewModel::retryWorkspaceInit,
                                            modifier = Modifier.testTag("retry_sync_button")
                                        ) {
                                            Text("Retry Sync")
                                        }
                                    }
                                }
                            }
                            is PesaLensUiState.Ready -> {
                                when (currentTab) {
                                    PesaLensTab.PULSE -> PulseScreen(
                                        state = s,
                                        dismissedBudgetAlertFingerprint = dismissedBudgetAlertFingerprint,
                                        onDismissBudgetAlert = { fp -> dismissedBudgetAlertFingerprint = fp },
                                        onSelectPeriod = viewModel::selectPeriod,
                                        onQuickAddTransaction = {
                                            txPrefill = null
                                            showAddTxDialog = true
                                        },
                                        onOpenImport = {
                                            moneyHubSubTab = 4
                                            currentTab = PesaLensTab.MONEY_HUB
                                        },
                                        onOpenDecisionRoom = { currentTab = PesaLensTab.DECISION_ROOM },
                                        onOpenBudgets = {
                                            planningSubTab = 0
                                            currentTab = PesaLensTab.PLANNING
                                        },
                                        onOpenGoals = {
                                            planningSubTab = 1
                                            currentTab = PesaLensTab.PLANNING
                                        },
                                        onOpenInsights = { currentTab = PesaLensTab.INSIGHTS },
                                        onContributeGoal = { goal, amt, srcId, destId ->
                                            viewModel.contributeToGoal(goal, amt, srcId, destId, s.locale.currencyCode)
                                        },
                                        onCompleteOnboarding = viewModel::savePreferences,
                                        onAddAccount = viewModel::addAccount,
                                        onSyncMpesaAfterOnboarding = {
                                            viewModel.syncMpesaInbox(
                                                context = context,
                                                timezoneId = s.locale.timezoneId,
                                                currencyCode = s.locale.currencyCode,
                                                localeTag = s.locale.resolvedLocaleTag,
                                                autoImport = MpesaSmsSyncPreferences.isAutoImportEnabled(context),
                                                combineFeeWithMain = MpesaSmsSyncPreferences.isCombineFeeEnabled(context),
                                                userInitiated = true
                                            )
                                        },
                                        fxRates = fxRates,
                                        onRefreshFxRates = { viewModel.refreshFxRates(userInitiated = true) },
                                        onSetCustomFxRate = viewModel::setCustomFxRate,
                                        onResetCustomFxRate = viewModel::resetCustomFxRate,
                                        onRecordFxTransaction = { prefill ->
                                            txPrefill = prefill
                                            showAddTxDialog = true
                                        },
                                        onToggleGoalReminder = { goal, enable ->
                                            viewModel.toggleGoalReminder(goal.id, enable)
                                        },
                                        onUpdateGoalMilestones = { goal, milestones, enabled, daysBefore, hour ->
                                            viewModel.updateGoalMilestonesAndReminder(
                                                goalId = goal.id,
                                                milestones = milestones,
                                                reminderEnabled = enabled,
                                                reminderDaysBefore = daysBefore,
                                                reminderHour = hour
                                            )
                                        },
                                        onShowMessage = viewModel::showMessage
                                    )

                                    PesaLensTab.MONEY_HUB -> MoneyHubScreen(
                                        state = s,
                                        initialSubTab = moneyHubSubTab,
                                        importPreview = importPreview,
                                        lastImportSummary = lastImportSummary,
                                        onOpenAddTransaction = {
                                            txPrefill = null
                                            showAddTxDialog = true
                                        },
                                        onAddAccount = viewModel::addAccount,
                                        onUpdateAccount = viewModel::updateAccount,
                                        onReconcileAccount = viewModel::reconcileAccount,
                                        onUpdateTransaction = viewModel::updateTransaction,
                                        onDeleteTransaction = viewModel::deleteTransactionWithReversal,
                                        onDeleteRecord = viewModel::deleteRecord,
                                        onAddCustomCategory = viewModel::addCustomCategory,
                                        onAddIncomeSource = viewModel::addIncomeSource,
                                        onUpdateIncomeSource = viewModel::updateIncomeSource,
                                        onExportCsv = { uri, list ->
                                            viewModel.exportTransactionsCsv(
                                                context.contentResolver,
                                                uri,
                                                list,
                                                s.accounts,
                                                s.locale.dateFormatPattern,
                                                s.locale.timezoneId
                                            )
                                        },
                                        onPickImportUri = { uri ->
                                            viewModel.startImportFromUri(
                                                context.contentResolver,
                                                uri,
                                                s.transactions,
                                                s.locale.timezoneId
                                            )
                                        },
                                        onToggleImportRow = viewModel::toggleImportRowApproval,
                                        onUpdateImportRowCategory = viewModel::updateImportRowCategory,
                                        onCommitImport = { accId ->
                                            val targetAcc = s.accounts.firstOrNull { it.id == accId }
                                            viewModel.commitApprovedImport(
                                                accountId = accId,
                                                currencyCode = targetAcc?.resolvedCurrency ?: s.locale.currencyCode,
                                                localeTag = targetAcc?.resolvedLocaleTag ?: s.locale.resolvedLocaleTag
                                            )
                                        },
                                        onDismissImport = viewModel::dismissImportPreview,
                                        sharedSmsText = sharedSmsText,
                                        onConsumeSharedSms = onConsumeSharedSms,
                                        onCommitMpesaSmsImport = { parsed, txs, accId ->
                                            viewModel.commitMpesaSmsImport(parsed, txs, accId, s.transactions)
                                        },
                                        smsVaultRecords = smsVaultRecords,
                                        lastSmsScanSummary = lastSmsScanSummary,
                                        onSyncMpesaInbox = { autoImport, combineFee ->
                                            viewModel.syncMpesaInbox(
                                                context = context,
                                                timezoneId = s.locale.timezoneId,
                                                currencyCode = s.locale.currencyCode,
                                                localeTag = s.locale.resolvedLocaleTag,
                                                autoImport = autoImport,
                                                combineFeeWithMain = combineFee,
                                                userInitiated = true
                                            )
                                        },
                                        onImportVaultRecords = { records, accId, combineFee ->
                                            viewModel.importVaultRecordsToLedger(
                                                records = records,
                                                targetAccountId = accId,
                                                combineFeeWithMain = combineFee,
                                                existingTransactions = s.transactions,
                                                currencyCode = s.locale.currencyCode,
                                                localeTag = s.locale.resolvedLocaleTag,
                                                timezoneId = s.locale.timezoneId
                                            )
                                        },
                                        onDeleteVaultRecord = viewModel::deleteVaultRecord,
                                        onClearSmsVault = viewModel::clearVaultRecords,
                                        onShowMessage = viewModel::showMessage
                                    )

                                    PesaLensTab.DECISION_ROOM -> DecisionRoomScreen(
                                        state = s,
                                        input = decisionInput,
                                        comparisonA = comparisonA,
                                        comparisonB = comparisonB,
                                        aiState = decisionAiState,
                                        onSelectTemplate = viewModel::selectDecisionTemplate,
                                        onUpdateInput = viewModel::updateDecisionInput,
                                        onSaveScenario = viewModel::saveScenario,
                                        onLoadSaved = viewModel::loadSavedSimulation,
                                        onPinA = viewModel::pinComparisonA,
                                        onPinB = viewModel::pinComparisonB,
                                        onExplainWithAi = viewModel::explainDecisionWithAi,
                                        onDeleteSaved = { id -> viewModel.deleteRecord("simulations", id, "Scenario") }
                                    )

                                    PesaLensTab.PLANNING -> PlanningAndDebtScreen(
                                        state = s,
                                        initialSubTab = planningSubTab,
                                        onConsumeInitialSubTab = { planningSubTab = 0 },
                                        onSaveBudget = viewModel::saveBudget,
                                        onAddGoal = viewModel::addSavingsGoal,
                                        onUpdateGoal = viewModel::updateSavingsGoal,
                                        onContributeGoal = { goal, amt, srcId, destId ->
                                            viewModel.contributeToGoal(goal, amt, srcId, destId, s.locale.currencyCode)
                                        },
                                        onExportCompoundScheduleCsv = { uri, result ->
                                            viewModel.exportCompoundScheduleCsv(
                                                context.contentResolver,
                                                uri,
                                                result,
                                                s.locale.currencyCode
                                            )
                                        },
                                        onAddObligation = viewModel::addObligation,
                                        onUpdateObligation = viewModel::updateObligation,
                                        onSettleObligation = { ob, accId, amt ->
                                            viewModel.settleObligation(
                                                ob,
                                                accId,
                                                amt,
                                                s.locale.currencyCode,
                                                s.locale.dateFormatPattern,
                                                s.locale.timezoneId
                                            )
                                        },
                                        onToggleObligationPaid = viewModel::toggleObligationPaid,
                                        onToggleObligationReminder = viewModel::toggleObligationReminder,
                                        onMarkObligationCalendarAdded = viewModel::markObligationCalendarAdded,
                                        onShowMessage = viewModel::showMessage,
                                        onAddDebt = viewModel::addDebt,
                                        onUpdateDebt = viewModel::updateDebt,
                                        onRecordDebtPayment = { debt, amt, accId ->
                                            viewModel.recordDebtPayment(debt, amt, accId, s.locale.currencyCode)
                                        },
                                        onDeleteRecord = viewModel::deleteRecord,
                                        onToggleGoalReminder = { goal, enable ->
                                            viewModel.toggleGoalReminder(goal.id, enable)
                                        },
                                        onUpdateGoalMilestones = { goal, milestones, enabled, daysBefore, hour ->
                                            viewModel.updateGoalMilestonesAndReminder(
                                                goalId = goal.id,
                                                milestones = milestones,
                                                reminderEnabled = enabled,
                                                reminderDaysBefore = daysBefore,
                                                reminderHour = hour
                                            )
                                        }
                                    )

                                    PesaLensTab.INSIGHTS -> InsightsAndHealthScreen(
                                        state = s,
                                        aiState = insightsAiState,
                                        onUpdateForecastParams = viewModel::updateForecastParams,
                                        onSaveForecastSnapshot = viewModel::saveForecastSnapshot,
                                        onExplainInsightsWithAi = viewModel::explainInsightsWithAi,
                                        onUpdateHealthWeights = viewModel::updateHealthWeights
                                    )
                                }

                                if (showAddTxDialog) {
                                    AddTransactionDialog(
                                        accounts = s.accounts,
                                        allCategories = s.allCategories,
                                        currencyCode = s.locale.currencyCode,
                                        localeTag = s.locale.resolvedLocaleTag,
                                        prefill = txPrefill,
                                        onDismiss = {
                                            showAddTxDialog = false
                                            txPrefill = null
                                        },
                                        onSave = viewModel::addTransaction
                                    )
                                }

                                if (showSettingsDialog) {
                                    SettingsDialog(
                                        profile = s.profile,
                                        transactionCount = s.transactions.size,
                                        themeMode = themeMode,
                                        resolvedDarkTheme = resolvedDarkTheme,
                                        onSelectThemeMode = onSelectThemeMode,
                                        onDismiss = { showSettingsDialog = false },
                                        onSaveLocale = viewModel::savePreferences,
                                        onClearSample = viewModel::clearSampleWorkspace,
                                        onExportCsvUri = { uri ->
                                            viewModel.exportTransactionsCsv(
                                                context.contentResolver,
                                                uri,
                                                s.transactions,
                                                s.accounts,
                                                s.locale.dateFormatPattern,
                                                s.locale.timezoneId
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showChatSheet) {
            GeminiChatSheet(
                chatState = chatUiState,
                hasWorkspaceData = uiState is PesaLensUiState.Ready,
                onSelectPersona = viewModel::selectChatPersona,
                onToggleFinancialSummary = viewModel::toggleChatFinancialSummary,
                onSendMessage = viewModel::sendChatMessage,
                onClearChat = viewModel::clearChatHistory,
                onRetryLast = viewModel::retryLastChatMessage,
                onDismiss = { showChatSheet = false }
            )
        }
    }
}
