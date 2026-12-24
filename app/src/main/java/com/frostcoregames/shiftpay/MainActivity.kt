package com.frostcoregames.shiftpay

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frostcoregames.shiftpay.ads.AdConfig
import com.frostcoregames.shiftpay.ads.AdManager
import com.frostcoregames.shiftpay.ads.AdaptiveBannerAd
import com.frostcoregames.shiftpay.ads.ConsentManager
import com.frostcoregames.shiftpay.data.ShiftRepository
import com.frostcoregames.shiftpay.domain.*
import com.frostcoregames.shiftpay.export.ReportExporter
import com.frostcoregames.shiftpay.ui.components.ShiftEditorDialog
import com.frostcoregames.shiftpay.ui.screens.*
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors
import com.frostcoregames.shiftpay.ui.theme.ShiftPayTheme
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

private enum class MainTab(val labelRes: Int, val icon: ImageVector) {
    TODAY(R.string.tab_today, Icons.Rounded.Bolt),
    HISTORY(R.string.tab_history, Icons.Rounded.CalendarMonth),
    PAYSLIP(R.string.tab_payslip, Icons.Rounded.ReceiptLong),
    RULES(R.string.tab_rules, Icons.Rounded.Tune)
}

class MainActivity : ComponentActivity() {

    private lateinit var repository: ShiftRepository
    private lateinit var consentManager: ConsentManager
    private var onboardingDoneForAppOpen: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        repository = ShiftRepository(applicationContext)
        consentManager = ConsentManager(applicationContext)

        val initialData = repository.load()
        onboardingDoneForAppOpen = initialData.onboardingCompleted

        // Gather EU/GDPR UMP consent before initializing AdMob
        consentManager.gatherConsent(this) { canRequestAds ->
            if (canRequestAds) {
                AdManager.initialize(applicationContext)
            }
        }

        setContent {
            var state by remember { mutableStateOf(initialData) }
            var privacyRequired by remember { mutableStateOf(consentManager.isPrivacyOptionsRequired) }

            fun updateState(transform: (AppStateData) -> AppStateData) {
                val next = transform(state)
                state = next
                onboardingDoneForAppOpen = next.onboardingCompleted
                repository.save(next)
            }

            ShiftPayTheme(preference = state.themePreference) {
                if (!state.onboardingCompleted) {
                    OnboardingScreen(
                        onFinish = { currencyCode, weeklyGoalCents, initialRule ->
                            updateState {
                                it.copy(
                                    onboardingCompleted = true,
                                    currencyCode = currencyCode,
                                    weeklyGoalCents = weeklyGoalCents,
                                    jobs = listOf(initialRule),
                                    activeJobId = initialRule.id
                                )
                            }
                            privacyRequired = consentManager.isPrivacyOptionsRequired
                        }
                    )
                } else {
                    MainAppShell(
                        activity = this@MainActivity,
                        state = state,
                        privacyRequired = privacyRequired,
                        onUpdateState = ::updateState,
                        onOpenPrivacy = {
                            consentManager.showPrivacyOptionsForm(this@MainActivity) {
                                privacyRequired = consentManager.isPrivacyOptionsRequired
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AdManager.maybeShowAppOpen(this, onboardingDoneForAppOpen)
    }
}

@Composable
private fun MainAppShell(
    activity: ComponentActivity,
    state: AppStateData,
    privacyRequired: Boolean,
    onUpdateState: ((AppStateData) -> AppStateData) -> Unit,
    onOpenPrivacy: () -> Unit
) {
    val colors = LocalShiftColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by remember { mutableStateOf(MainTab.TODAY) }
    var editorShift by remember { mutableStateOf<ShiftEntry?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var editorInitialDate by remember { mutableStateOf(LocalDate.now()) }

    val zone = ZoneId.systemDefault()
    val breakdowns = remember(state.shifts, state.jobs) {
        PayCalculator.calculateAllShifts(state.shifts, { id -> state.jobFor(id) }, zone)
    }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Column(modifier = Modifier.background(colors.surface)) {
                // Policy-safe Adaptive Banner on Today & History above the navigation bar
                if (currentTab == MainTab.TODAY || currentTab == MainTab.HISTORY) {
                    HorizontalDivider(color = colors.border, thickness = 0.8.dp)
                    AdaptiveBannerAd()
                }
                HorizontalDivider(color = colors.border, thickness = 0.8.dp)
                NavigationBar(
                    containerColor = colors.surface,
                    tonalElevation = 0.dp
                ) {
                    MainTab.values().forEach { tab ->
                        val selected = tab == currentTab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                            label = { Text(stringResource(tab.labelRes)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.emerald,
                                selectedTextColor = colors.emerald,
                                indicatorColor = colors.emerald.copy(alpha = 0.15f),
                                unselectedIconColor = colors.textSecondary,
                                unselectedTextColor = colors.textSecondary
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                MainTab.TODAY -> DashboardScreen(
                    state = state,
                    breakdowns = breakdowns,
                    onClockIn = {
                        val now = System.currentTimeMillis()
                        onUpdateState {
                            it.copy(
                                activeShift = ActiveShift(
                                    jobId = it.activeJobId,
                                    startEpochMillis = now
                                )
                            )
                        }
                    },
                    onClockOut = {
                        val active = state.activeShift ?: return@DashboardScreen
                        val now = System.currentTimeMillis()
                        val totalBreakMs = active.accumulatedBreakMillis +
                            if (active.isOnBreak && active.breakStartEpochMillis != null) {
                                (now - active.breakStartEpochMillis).coerceAtLeast(0L)
                            } else 0L
                        val breakMin = (totalBreakMs / 60_000.0).roundToInt()
                        val endEpoch = maxOf(now, active.startEpochMillis + 60_000L)
                        val completed = ShiftEntry(
                            jobId = active.jobId,
                            startEpochMillis = active.startEpochMillis,
                            endEpochMillis = endEpoch,
                            breakMinutes = breakMin,
                            isHoliday = active.isHoliday,
                            notes = active.notes
                        )
                        val nextCount = state.savedShiftCountForAds + 1
                        onUpdateState {
                            it.copy(
                                activeShift = null,
                                shifts = it.shifts + completed,
                                savedShiftCountForAds = nextCount
                            )
                        }
                        val b = PayCalculator.calculateShift(completed, state.jobFor(completed.jobId), 0, zone)
                        val curr = Currencies.byCode(state.currencyCode)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                "Shift saved: ${PayCalculator.formatMoney(b.totalPayCents, curr.symbol)} (${PayCalculator.formatHours(b.totalWorkedMinutes)})"
                            )
                        }
                        AdManager.maybeShowInterstitial(activity, nextCount)
                    },
                    onToggleBreak = {
                        val active = state.activeShift ?: return@DashboardScreen
                        val now = System.currentTimeMillis()
                        val updated = if (active.isOnBreak) {
                            val added = active.breakStartEpochMillis?.let { (now - it).coerceAtLeast(0L) } ?: 0L
                            active.copy(
                                isOnBreak = false,
                                breakStartEpochMillis = null,
                                accumulatedBreakMillis = active.accumulatedBreakMillis + added
                            )
                        } else {
                            active.copy(
                                isOnBreak = true,
                                breakStartEpochMillis = now
                            )
                        }
                        onUpdateState { it.copy(activeShift = updated) }
                    },
                    onToggleActiveHoliday = {
                        val active = state.activeShift ?: return@DashboardScreen
                        onUpdateState { it.copy(activeShift = active.copy(isHoliday = !active.isHoliday)) }
                    },
                    onOpenAddShift = {
                        editorShift = null
                        editorInitialDate = LocalDate.now(zone)
                        showEditor = true
                    },
                    onSelectJob = { id ->
                        onUpdateState { it.copy(activeJobId = id) }
                    },
                    onEditWeeklyGoal = { cents ->
                        onUpdateState { it.copy(weeklyGoalCents = cents) }
                    }
                )

                MainTab.HISTORY -> HistoryScreen(
                    state = state,
                    breakdowns = breakdowns,
                    onAddShiftForDate = { d ->
                        editorShift = null
                        editorInitialDate = d
                        showEditor = true
                    },
                    onEditShift = { sh ->
                        editorShift = sh
                        showEditor = true
                    },
                    onDeleteShift = { sh ->
                        onUpdateState { it.copy(shifts = it.shifts.filterNot { item -> item.id == sh.id }) }
                        scope.launch {
                            val res = snackbarHostState.showSnackbar(
                                message = "Shift deleted",
                                actionLabel = "Undo",
                                duration = SnackbarDuration.Short
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                onUpdateState { it.copy(shifts = it.shifts + sh) }
                            }
                        }
                    },
                    onExportCsv = { ym: YearMonth, list ->
                        ReportExporter.exportCsvAndShare(
                            context = context,
                            periodLabel = ym.toString(),
                            shifts = list,
                            breakdowns = breakdowns,
                            jobLookup = { id -> state.jobFor(id) },
                            currency = Currencies.byCode(state.currencyCode)
                        )
                    },
                    onExportPdf = { ym: YearMonth, list ->
                        val isUnlocked = state.pdfUnlockUntilEpochMillis > System.currentTimeMillis()
                        val doExport = {
                            val summary = PayCalculator.summarize(list.mapNotNull { breakdowns[it.id] })
                            ReportExporter.exportPdfAndShare(
                                context = context,
                                periodLabel = ym.toString(),
                                shifts = list,
                                breakdowns = breakdowns,
                                summary = summary,
                                jobLookup = { id -> state.jobFor(id) },
                                currency = Currencies.byCode(state.currencyCode)
                            )
                        }
                        if (isUnlocked) {
                            doExport()
                        } else {
                            AdManager.showRewardedAd(
                                activity = activity,
                                onRewardEarned = {
                                    val until = System.currentTimeMillis() + AdConfig.PDF_REWARD_UNLOCK_MS
                                    onUpdateState { it.copy(pdfUnlockUntilEpochMillis = until) }
                                    doExport()
                                },
                                onUnavailable = {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Rewarded ad is loading. Please try again in a moment.")
                                    }
                                }
                            )
                        }
                    }
                )

                MainTab.PAYSLIP -> PayslipScreen(
                    state = state,
                    breakdowns = breakdowns,
                    onSaveAudit = { record ->
                        onUpdateState { it.copy(payslipAudits = listOf(record) + it.payslipAudits.take(19)) }
                    }
                )

                MainTab.RULES -> RulesScreen(
                    state = state,
                    showPrivacyButton = privacyRequired,
                    onSelectActiveJob = { id -> onUpdateState { it.copy(activeJobId = id) } },
                    onSaveJobRule = { rule ->
                        onUpdateState {
                            val exists = it.jobs.any { j -> j.id == rule.id }
                            val updatedJobs = if (exists) {
                                it.jobs.map { j -> if (j.id == rule.id) rule else j }
                            } else {
                                it.jobs + rule
                            }
                            it.copy(jobs = updatedJobs, activeJobId = rule.id)
                        }
                    },
                    onDeleteJobRule = { id ->
                        onUpdateState {
                            val remaining = it.jobs.filterNot { j -> j.id == id }
                            if (remaining.isEmpty()) it
                            else it.copy(
                                jobs = remaining,
                                activeJobId = if (it.activeJobId == id) remaining.first().id else it.activeJobId
                            )
                        }
                    },
                    onUpdateCurrency = { code -> onUpdateState { it.copy(currencyCode = code) } },
                    onUpdateTheme = { pref -> onUpdateState { it.copy(themePreference = pref) } },
                    onOpenPrivacyOptions = onOpenPrivacy
                )
            }
        }
    }

    if (showEditor) {
        ShiftEditorDialog(
            initialShift = editorShift,
            jobs = state.jobs,
            defaultJobId = state.activeJobId,
            currencySymbol = Currencies.byCode(state.currencyCode).symbol,
            initialDate = editorInitialDate,
            onDismiss = { showEditor = false },
            onSave = { saved ->
                val isNew = editorShift == null
                val nextCount = if (isNew) state.savedShiftCountForAds + 1 else state.savedShiftCountForAds
                onUpdateState {
                    val updatedList = if (isNew) {
                        it.shifts + saved
                    } else {
                        it.shifts.map { item -> if (item.id == saved.id) saved else item }
                    }
                    it.copy(shifts = updatedList, savedShiftCountForAds = nextCount)
                }
                showEditor = false
                if (isNew) {
                    AdManager.maybeShowInterstitial(activity, nextCount)
                }
            }
        )
    }
}
