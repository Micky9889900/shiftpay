package com.frostcoregames.shiftpay

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.frostcoregames.shiftpay.ads.AdConfig
import com.frostcoregames.shiftpay.ads.AdManager
import com.frostcoregames.shiftpay.ads.AdaptiveBannerAd
import com.frostcoregames.shiftpay.ads.ConsentManager
import com.frostcoregames.shiftpay.ads.RewardedInterstitialIntroDialog
import com.frostcoregames.shiftpay.analytics.AnonymousStats
import com.frostcoregames.shiftpay.data.ShiftRepository
import com.frostcoregames.shiftpay.domain.*
import com.frostcoregames.shiftpay.export.ReportExporter
import com.frostcoregames.shiftpay.trucker.*
import com.frostcoregames.shiftpay.ui.components.ShiftEditorDialog
import com.frostcoregames.shiftpay.ui.screens.*
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors
import com.frostcoregames.shiftpay.ui.theme.ShiftPayTheme
import com.frostcoregames.shiftpay.ui.trucker.*
import androidx.activity.compose.BackHandler
import com.frostcoregames.shiftpay.share.WeeklyCardStats
import com.frostcoregames.shiftpay.voice.VoiceCommandParser
import com.frostcoregames.shiftpay.voice.VoiceCommandType
import com.frostcoregames.shiftpay.voice.VoiceLocales
import com.frostcoregames.shiftpay.voice.VoiceSpeaker
import com.frostcoregames.shiftpay.widget.ExternalStateChanges
import com.frostcoregames.shiftpay.widget.TruckerWidgets
import java.util.Locale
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

/** v1.4 bottom navigation: Home, Trips, Pay, Settings. Driving Hours opens from the home screen. */
private enum class TruckerTab(val labelRes: Int, val icon: ImageVector) {
    DRIVE(R.string.nav_home, Icons.Rounded.Home),
    TRIPS(R.string.tab_trips, Icons.Rounded.LocalShipping),
    PAYSLIP(R.string.nav_pay, Icons.Rounded.Payments),
    RULES(R.string.nav_settings, Icons.Rounded.Settings)
}

class MainActivity : AppCompatActivity() {

    private lateinit var repository: ShiftRepository
    private lateinit var consentManager: ConsentManager
    private var onboardingDoneForAppOpen: Boolean = false
    private val voiceRequest = mutableStateOf(false)
    private val notifDest = mutableStateOf<String?>(null)
    private val resumeTick = mutableStateOf(0)
    private var speaker: VoiceSpeaker? = null

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(TruckerWidgets.EXTRA_START_VOICE, false)) {
            voiceRequest.value = true
            intent.removeExtra(TruckerWidgets.EXTRA_START_VOICE)
        }
        intent.getStringExtra(TruckerNotificationScheduler.EXTRA_OPEN_DEST)?.let {
            notifDest.value = it
            intent.removeExtra(TruckerNotificationScheduler.EXTRA_OPEN_DEST)
        }
    }

    override fun onDestroy() {
        speaker?.shutdown()
        super.onDestroy()
    }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        repository = ShiftRepository(applicationContext)
        consentManager = ConsentManager(applicationContext)

        val initialData = repository.load()
        onboardingDoneForAppOpen = initialData.onboardingCompleted
        if (initialData.profile.languageTag.isNotBlank()) AppLanguages.apply(initialData.profile.languageTag)
        if (intent?.getBooleanExtra(TruckerWidgets.EXTRA_START_VOICE, false) == true) {
            voiceRequest.value = true
            intent.removeExtra(TruckerWidgets.EXTRA_START_VOICE)
        }
        intent?.getStringExtra(TruckerNotificationScheduler.EXTRA_OPEN_DEST)?.let {
            notifDest.value = it
            intent.removeExtra(TruckerNotificationScheduler.EXTRA_OPEN_DEST)
        }
        speaker = VoiceSpeaker(applicationContext)

        // Gather EU/GDPR UMP consent before initializing AdMob
        consentManager.gatherConsent(this) { canRequestAds ->
            if (canRequestAds) {
                AdManager.initialize(applicationContext)
            }
        }

        setContent {
            var state by remember { mutableStateOf(initialData) }
            var privacyRequired by remember { mutableStateOf(consentManager.isPrivacyOptionsRequired) }
            var showTruckerSetup by remember { mutableStateOf(false) }

            fun updateState(transform: (AppStateData) -> AppStateData) {
                val next = transform(state)
                state = next
                onboardingDoneForAppOpen = next.onboardingCompleted
                repository.save(next)
                TruckerWidgets.updateAll(applicationContext)
                TruckerNotificationScheduler.rescheduleAll(applicationContext, next)
                TruckerNotificationScheduler.maybeNotifyWeeklyGoalReached(applicationContext, next)
            }

            // Data changed from the home-screen widget while the app is alive: reload it
            val externalVersion by ExternalStateChanges.version.collectAsState()
            LaunchedEffect(externalVersion) {
                if (externalVersion > 0) state = repository.load()
            }
            val resumeCount by resumeTick
            LaunchedEffect(resumeCount) {
                if (resumeCount > 0) {
                    val disk = repository.load()
                    if (disk != state) state = disk
                }
            }

            // Anonymous weekly stats (only with consent), once per app start
            LaunchedEffect(Unit) {
                if (state.profile.dataConsent == DataConsent.GRANTED) {
                    val lang = AppLanguages.currentLanguage(state.profile.languageTag)
                    AnonymousStats.flushQueue(applicationContext)
                    AnonymousStats.weeklyPayload(state, lang)?.let { (week, payload) ->
                        if (payload.length() > 0) {
                            AnonymousStats.sendOrQueue(applicationContext, payload)
                            updateState { it.copy(profile = it.profile.copy(lastWeeklyStatsSentWeek = week)) }
                        }
                        // empty week: not marked, so trips added later for that week are still picked up
                    }
                }
            }

            ShiftPayTheme(preference = state.themePreference) {
                val needsSetup = !state.onboardingCompleted || (!state.trucker.setupCompleted && state.trucker.mode == AppMode.TRUCKER) || showTruckerSetup
                if (needsSetup) {
                    val legacy = state.onboardingCompleted && state.trucker.mode == AppMode.SHIFTS
                    TruckerSetupScreen(
                        initial = state,
                        legacyShiftUser = legacy || showTruckerSetup && state.trucker.mode == AppMode.SHIFTS,
                        onLanguageChange = { tag -> AppLanguages.apply(tag) },
                        onKeepShifts = {
                            showTruckerSetup = false
                            updateState {
                                it.copy(
                                    trucker = it.trucker.copy(setupCompleted = true, mode = AppMode.SHIFTS),
                                    profile = it.profile.copy(profileSetupCompleted = true)
                                )
                            }
                        },
                        onFinish = { result ->
                            showTruckerSetup = false
                            val granted = result.dataConsent == DataConsent.GRANTED
                            val anonId = if (granted) state.profile.anonymousId.ifBlank { AnonymousStats.newAnonymousId() } else state.profile.anonymousId
                            updateState {
                                it.copy(
                                    onboardingCompleted = true,
                                    currencyCode = result.currencyCode,
                                    weeklyGoalCents = if (result.weeklyGoalCents > 0) result.weeklyGoalCents else it.weeklyGoalCents,
                                    trucker = it.trucker.copy(
                                        setupCompleted = true, mode = AppMode.TRUCKER,
                                        settings = result.settings.withSetupTruckType(result.truckType)
                                    ),
                                    profile = it.profile.copy(
                                        languageTag = result.languageTag,
                                        ageRange = result.ageRange,
                                        countryCode = result.countryCode,
                                        dataConsent = result.dataConsent,
                                        anonymousId = anonId,
                                        profileSetupCompleted = true
                                    )
                                )
                            }
                            requestNotificationPermissionIfNeeded()
                            AnonymousStats.applyAnalyticsConsent(applicationContext, granted)
                            if (granted) {
                                AnonymousStats.sendOrQueue(applicationContext, AnonymousStats.profilePayload(state.copy(profile = state.profile.copy(anonymousId = anonId, dataConsent = result.dataConsent)), AppLanguages.currentLanguage(result.languageTag)))
                            }
                        }
                    )
                } else if (state.trucker.mode == AppMode.TRUCKER) {
                    TruckerAppShell(
                        activity = this@MainActivity,
                        state = state,
                        privacyRequired = privacyRequired,
                        onUpdateState = ::updateState,
                        onOpenPrivacy = {
                            consentManager.showPrivacyOptionsForm(this@MainActivity) {
                                privacyRequired = consentManager.isPrivacyOptionsRequired
                            }
                        },
                        voiceRequest = voiceRequest,
                        notifDest = notifDest,
                        speaker = speaker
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
                        },
                        onSwitchToTrucker = { showTruckerSetup = true }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.value = resumeTick.value + 1
        TruckerWidgets.updateAll(applicationContext)
        AdManager.maybeShowAppOpen(this, onboardingDoneForAppOpen)
    }
}

/** Closes the current live activity (if any) into a segment and starts [newStatus] (null = off duty). */
internal fun transitionDrive(t: TruckerData, newStatus: DriveStatus?, now: Long): TruckerData {
    val active = t.activeDrive
    var segments = t.driveSegments
    if (active != null) {
        if (active.status == newStatus) return t
        if (now > active.sinceEpochMillis) {
            segments = segments + DriveSegment(status = active.status, startEpochMillis = active.sinceEpochMillis, endEpochMillis = now)
        }
    }
    // keep ~120 days of activity
    val cutoff = now - 120L * 24 * 60 * 60 * 1000
    segments = segments.filter { it.endEpochMillis >= cutoff }
    return t.copy(
        driveSegments = segments,
        activeDrive = newStatus?.let { ActiveDrive(it, now) }
    )
}

@Composable
private fun TruckerAppShell(
    activity: MainActivity,
    state: AppStateData,
    privacyRequired: Boolean,
    onUpdateState: ((AppStateData) -> AppStateData) -> Unit,
    onOpenPrivacy: () -> Unit,
    voiceRequest: MutableState<Boolean>,
    notifDest: MutableState<String?>,
    speaker: VoiceSpeaker?
) {
    val colors = LocalShiftColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val zone = ZoneId.systemDefault()

    var showShareCard by remember { mutableStateOf(false) }
    var showRewardedInterstitialIntro by remember { mutableStateOf(false) }
    var celebrationKey by remember { mutableStateOf(0) }
    var sharePreviousWeek by remember { mutableStateOf(false) }
    var showWeekPrompt by remember { mutableStateOf(false) }
    var showVoice by remember { mutableStateOf(false) }
    val voiceRequested by voiceRequest
    LaunchedEffect(voiceRequested) {
        if (voiceRequested) {
            showVoice = true
            voiceRequest.value = false
        }
    }

    var tab by remember { mutableStateOf(TruckerTab.DRIVE) }
    var showHours by remember { mutableStateOf(false) }
    LaunchedEffect(showVoice) { if (showVoice) { tab = TruckerTab.DRIVE; showHours = false } }
    BackHandler(enabled = showHours) { showHours = false }

    // End-of-week share prompt: once per finished week, only if that week had activity
    val previousMonday = remember { WeeklyCardStats.mondayOf(LocalDate.now(zone)).minusWeeks(1) }
    val previousWeekData = remember(state.trucker.trips, state.trucker.driveSegments, previousMonday) {
        WeeklyCardStats.forWeek(state, previousMonday)
    }
    LaunchedEffect(Unit) {
        val key = previousWeekData.weekKey
        if (previousWeekData.hasActivity && state.profile.lastWeeklyCardPromptWeek != key) {
            showWeekPrompt = true
            onUpdateState { it.copy(profile = it.profile.copy(lastWeeklyCardPromptWeek = key)) }
        }
    }
    var showTripEditor by remember { mutableStateOf(false) }
    var editingTrip by remember { mutableStateOf<TripEntry?>(null) }
    var showExpenseEditor by remember { mutableStateOf(false) }

    val pendingDest by notifDest
    LaunchedEffect(pendingDest) {
        when (pendingDest) {
            TruckerNotificationScheduler.DEST_ADD_TRIP -> { tab = TruckerTab.DRIVE; showHours = false; editingTrip = null; showTripEditor = true }
            TruckerNotificationScheduler.DEST_HOURS -> { showHours = true }
            TruckerNotificationScheduler.DEST_SHARE_CARD -> { tab = TruckerTab.DRIVE; showHours = false; sharePreviousWeek = false; showShareCard = true }
            TruckerNotificationScheduler.DEST_HOME -> { tab = TruckerTab.DRIVE; showHours = false }
        }
        if (pendingDest != null) notifDest.value = null
    }

    val breakdowns = remember(state.shifts, state.jobs) {
        PayCalculator.calculateAllShifts(state.shifts, { id -> state.jobFor(id) }, zone)
    }
    val currency = Currencies.byCode(state.currencyCode)

    fun monthRange(ym: YearMonth): Pair<Long, Long> {
        val s = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val e = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        return s to e
    }

    Scaffold(
        containerColor = BrandColors.Navy,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Column(modifier = Modifier.background(colors.surface)) {
                // Policy-safe anchored adaptive banner above the bottom nav on main screens
                if (!showHours) {
                    HorizontalDivider(color = colors.border, thickness = 0.8.dp)
                    AdaptiveBannerAd()
                }
                HorizontalDivider(color = colors.border, thickness = 0.8.dp)
                val navTabs = TruckerTab.values().toList()
                BrandBottomNav(
                    items = navTabs.map { BrandNavItem(it.labelRes, it.icon) },
                    selectedIndex = if (showHours) -1 else navTabs.indexOf(tab),
                    onSelect = { i -> showHours = false; tab = navTabs[i] }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding).background(BrandColors.backgroundBrush)) {
            if (showHours) {
                Column(modifier = Modifier.fillMaxSize()) {
                    BackToHomeRow(onBack = { showHours = false }, showClose = true)
                    DrivingHoursScreen(
                        state = state,
                        onRuleSetChange = { r -> onUpdateState { it.copy(trucker = it.trucker.copy(settings = it.trucker.settings.copy(ruleSet = r))) } },
                        onToggleReminders = { v ->
                            onUpdateState { it.copy(trucker = it.trucker.copy(settings = it.trucker.settings.copy(breakRemindersEnabled = v))) }
                            if (v) activity.requestNotificationPermissionIfNeeded()
                            BreakReminderScheduler.reschedule(context)
                        },
                        onDeleteSegment = { seg ->
                            onUpdateState { it.copy(trucker = it.trucker.copy(driveSegments = it.trucker.driveSegments.filterNot { x -> x.id == seg.id })) }
                        }
                    )
                }
            } else when (tab) {
                TruckerTab.DRIVE -> TruckerDashboardScreen(
                    state = state,
                    onDriveStatus = { st ->
                        val wasDriving = state.trucker.activeDrive?.status == DriveStatus.DRIVING
                        onUpdateState { it.copy(trucker = transitionDrive(it.trucker, st, System.currentTimeMillis())) }
                        if (st == DriveStatus.DRIVING && !wasDriving) activity.requestNotificationPermissionIfNeeded()
                        BreakReminderScheduler.reschedule(context)
                    },
                    onEndDuty = {
                        onUpdateState { it.copy(trucker = transitionDrive(it.trucker, null, System.currentTimeMillis())) }
                        BreakReminderScheduler.cancel(context)
                    },
                    onAddTrip = { editingTrip = null; showTripEditor = true },
                    onAddExpense = { showExpenseEditor = true },
                    onOpenHours = { showHours = true },
                    onOpenPayslip = { tab = TruckerTab.PAYSLIP },
                    onOpenSettings = { tab = TruckerTab.RULES },
                    onShareWeek = {
                        sharePreviousWeek = false
                        if (AdManager.shouldOfferRewardedInterstitial()) {
                            showRewardedInterstitialIntro = true
                        } else {
                            showShareCard = true
                        }
                    },
                    onVoice = { showVoice = true }
                )

                TruckerTab.TRIPS -> TripsScreen(
                    state = state,
                    onAddTrip = { editingTrip = null; showTripEditor = true },
                    onEditTrip = { editingTrip = it; showTripEditor = true },
                    onDeleteTrip = { trip ->
                        onUpdateState { it.copy(trucker = it.trucker.copy(trips = it.trucker.trips.filterNot { x -> x.id == trip.id })) }
                        scope.launch {
                            val res = snackbarHostState.showSnackbar(context.getString(R.string.trip_deleted), context.getString(R.string.undo), duration = SnackbarDuration.Short)
                            if (res == SnackbarResult.ActionPerformed) {
                                onUpdateState { it.copy(trucker = it.trucker.copy(trips = it.trucker.trips + trip)) }
                            }
                        }
                    },
                    onAddExpense = { showExpenseEditor = true },
                    onDeleteExpense = { e ->
                        onUpdateState { it.copy(trucker = it.trucker.copy(expenses = it.trucker.expenses.filterNot { x -> x.id == e.id })) }
                        scope.launch {
                            val res = snackbarHostState.showSnackbar(context.getString(R.string.expense_deleted), context.getString(R.string.undo), duration = SnackbarDuration.Short)
                            if (res == SnackbarResult.ActionPerformed) {
                                onUpdateState { it.copy(trucker = it.trucker.copy(expenses = it.trucker.expenses + e)) }
                            }
                        }
                    },
                    onExportCsv = { ym ->
                        val (s, e) = monthRange(ym)
                        ReportExporter.exportTruckerCsvAndShare(
                            context, ym.toString(),
                            state.trucker.trips.filter { it.startEpochMillis in s..e },
                            state.trucker.expenses.filter { it.epochMillis in s..e },
                            state.trucker.settings, currency
                        )
                    },
                    onExportPdf = { ym ->
                        val (s, e) = monthRange(ym)
                        val doExport = {
                            val trips = state.trucker.trips.filter { it.startEpochMillis in s..e }
                            val expenses = state.trucker.expenses.filter { it.epochMillis in s..e }
                            val summary = TruckerPayCalculator.summarizePeriod(state.trucker.trips, state.trucker.expenses, state.trucker.driveSegments, state.trucker.settings, s, e)
                            ReportExporter.exportTruckerPdfAndShare(context, ym.toString(), trips, expenses, summary, state.trucker.settings, currency)
                        }
                        if (state.pdfUnlockUntilEpochMillis > System.currentTimeMillis()) {
                            doExport()
                        } else {
                            AdManager.showRewardedAd(
                                activity = activity,
                                onRewardEarned = {
                                    onUpdateState { it.copy(pdfUnlockUntilEpochMillis = System.currentTimeMillis() + AdConfig.PDF_REWARD_UNLOCK_MS) }
                                    doExport()
                                },
                                onUnavailable = {
                                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.ad_loading)) }
                                }
                            )
                        }
                    }
                )

                TruckerTab.PAYSLIP -> PayslipScreen(
                    state = state,
                    breakdowns = breakdowns,
                    onSaveAudit = { record ->
                        val prevBadges = AchievementEngine.evaluate(state, zone)
                        val nextCount = state.savedShiftCountForAds + 1
                        onUpdateState { it.copy(payslipAudits = listOf(record) + it.payslipAudits.take(19), savedShiftCountForAds = nextCount) }
                        val nextState = state.copy(payslipAudits = listOf(record) + state.payslipAudits.take(19))
                        val unlocked = AchievementEngine.newlyUnlocked(prevBadges, AchievementEngine.evaluate(nextState, zone))
                        if (unlocked.isNotEmpty()) {
                            celebrationKey++
                        }
                        AdManager.maybeShowInterstitial(activity, nextCount)
                    },
                    includeTrucker = true,
                    onBackToHome = { tab = TruckerTab.DRIVE },
                    onExportAuditReport = {
                        val ym = YearMonth.now(zone)
                        val (s, e) = monthRange(ym)
                        val doExport = {
                            val trips = state.trucker.trips.filter { it.startEpochMillis in s..e }
                            val expenses = state.trucker.expenses.filter { it.epochMillis in s..e }
                            val summary = TruckerPayCalculator.summarizePeriod(state.trucker.trips, state.trucker.expenses, state.trucker.driveSegments, state.trucker.settings, s, e)
                            ReportExporter.exportTruckerPdfAndShare(context, "Audit_" + ym.toString(), trips, expenses, summary, state.trucker.settings, currency)
                        }
                        if (state.pdfUnlockUntilEpochMillis > System.currentTimeMillis()) {
                            doExport()
                        } else {
                            AdManager.showRewardedAd(
                                activity = activity,
                                onRewardEarned = {
                                    onUpdateState { it.copy(pdfUnlockUntilEpochMillis = System.currentTimeMillis() + AdConfig.PDF_REWARD_UNLOCK_MS) }
                                    doExport()
                                },
                                onUnavailable = {
                                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.ad_loading)) }
                                }
                            )
                        }
                    }
                )

                TruckerTab.RULES -> TruckerRulesScreen(
                    state = state,
                    showPrivacyButton = privacyRequired,
                    onSettingsChange = { s ->
                        onUpdateState { it.copy(trucker = it.trucker.copy(settings = s)) }
                        BreakReminderScheduler.reschedule(context)
                        TruckerNotificationScheduler.rescheduleAll(context)
                    },
                    onRegionChange = { region ->
                        // Region change only updates the region label; pay & rules stay as the driver set them
                        onUpdateState { it.copy(trucker = it.trucker.copy(settings = it.trucker.settings.copy(region = region))) }
                    },
                    onLanguageChange = { tag ->
                        onUpdateState { it.copy(profile = it.profile.copy(languageTag = tag)) }
                        AppLanguages.apply(tag)
                    },
                    onUpdateCurrency = { code -> onUpdateState { it.copy(currencyCode = code) } },
                    onUpdateTheme = { pref -> onUpdateState { it.copy(themePreference = pref) } },
                    onDataConsentChange = { granted ->
                        if (granted) {
                            val id = state.profile.anonymousId.ifBlank { AnonymousStats.newAnonymousId() }
                            onUpdateState { it.copy(profile = it.profile.copy(dataConsent = DataConsent.GRANTED, anonymousId = id)) }
                            AnonymousStats.applyAnalyticsConsent(context, true)
                            AnonymousStats.sendOrQueue(context, AnonymousStats.profilePayload(state.copy(profile = state.profile.copy(anonymousId = id, dataConsent = DataConsent.GRANTED)), AppLanguages.currentLanguage(state.profile.languageTag)))
                        } else {
                            AnonymousStats.deleteRemote(context, state.profile.anonymousId)
                            AnonymousStats.clearQueue(context)
                            AnonymousStats.applyAnalyticsConsent(context, false)
                            onUpdateState { it.copy(profile = it.profile.copy(dataConsent = DataConsent.DECLINED)) }
                        }
                    },
                    onSwitchToShifts = { onUpdateState { it.copy(trucker = it.trucker.copy(mode = AppMode.SHIFTS, setupCompleted = true)) } },
                    onOpenPrivacyOptions = onOpenPrivacy,
                    onEditWeeklyGoal = { cents -> onUpdateState { it.copy(weeklyGoalCents = cents) } },
                    onRequestNotificationPermission = { activity.requestNotificationPermissionIfNeeded() }
                )
            }
            NeonCelebrationBurst(triggerKey = celebrationKey)
        }
    }

    if (showRewardedInterstitialIntro) {
        RewardedInterstitialIntroDialog(
            onWatch = {
                showRewardedInterstitialIntro = false
                AdManager.showRewardedInterstitial(activity) {
                    showShareCard = true
                }
            },
            onSkip = {
                showRewardedInterstitialIntro = false
                showShareCard = true
            }
        )
    }

    if (showShareCard) {
        val monday = if (sharePreviousWeek) previousMonday else WeeklyCardStats.mondayOf(LocalDate.now(zone))
        val data = remember(state, monday) { WeeklyCardStats.forWeek(state, monday) }
        WeeklyCardDialog(
            state = state,
            data = data,
            heading = stringResource(if (sharePreviousWeek) R.string.week_prompt_title else R.string.card_preview_title),
            onDismiss = { showShareCard = false }
        )
    }

    if (showWeekPrompt && !showShareCard) {
        val currency = Currencies.byCode(state.currencyCode)
        AlertDialog(
            onDismissRequest = { showWeekPrompt = false },
            containerColor = colors.surface,
            title = { Text(stringResource(R.string.week_prompt_title), color = colors.textPrimary) },
            text = {
                Text(
                    stringResource(
                        R.string.week_prompt_body,
                        TruckerPayCalculator.formatDistance(previousWeekData.distanceKm, state.trucker.settings.distanceUnit),
                        PayCalculator.formatMoney(previousWeekData.grossCents, currency.symbol)
                    ),
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showWeekPrompt = false; sharePreviousWeek = true; showShareCard = true }) {
                    Text(stringResource(R.string.card_share), color = colors.emerald, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWeekPrompt = false }) {
                    Text(stringResource(R.string.week_prompt_later), color = colors.textSecondary)
                }
            }
        )
    }

    if (showVoice) {
        val lang = AppLanguages.currentLanguage(state.profile.languageTag)
        VoiceCommandSheet(
            languageTag = lang,
            onHeard = { hypotheses ->
                val reply = handleVoiceCommand(context, state, hypotheses, onUpdateState)
                speaker?.speak(reply, VoiceLocales.forLanguage(lang))
                reply
            },
            onDismiss = { showVoice = false }
        )
    }

    if (showTripEditor) {
        TripEditorDialog(
            initial = editingTrip,
            settings = state.trucker.settings,
            currencySymbol = currency.symbol,
            onDismiss = { showTripEditor = false },
            onSave = { trip ->
                val isNew = editingTrip == null
                val prevBadges = AchievementEngine.evaluate(state, zone)
                val nextCount = if (isNew) state.savedShiftCountForAds + 1 else state.savedShiftCountForAds
                val nextList = if (isNew) state.trucker.trips + trip else state.trucker.trips.map { x -> if (x.id == trip.id) trip else x }
                onUpdateState {
                    it.copy(trucker = it.trucker.copy(trips = nextList), savedShiftCountForAds = nextCount)
                }
                showTripEditor = false
                celebrationKey++
                val nextState = state.copy(trucker = state.trucker.copy(trips = nextList))
                val unlocked = AchievementEngine.newlyUnlocked(prevBadges, AchievementEngine.evaluate(nextState, zone))
                if (unlocked.isNotEmpty()) {
                    val nameRes = when (unlocked.first().id) {
                        BadgeId.FIRST_TRIP -> R.string.badge_first_trip
                        BadgeId.KM_1000 -> R.string.badge_km_1000
                        BadgeId.KM_10000 -> R.string.badge_km_10000
                        BadgeId.STREAK_7 -> R.string.badge_streak_7
                        BadgeId.FIRST_PAYSLIP -> R.string.badge_first_payslip
                        BadgeId.ALL_TRUCK_TYPES -> R.string.badge_all_trucks
                    }
                    scope.launch {
                        snackbarHostState.showSnackbar(context.getString(R.string.badge_unlocked_toast, context.getString(nameRes)))
                    }
                }
                if (isNew) AdManager.maybeShowInterstitial(activity, nextCount)
            }
        )
    }

    if (showExpenseEditor) {
        ExpenseEditorDialog(
            settings = state.trucker.settings,
            currencySymbol = currency.symbol,
            trips = state.trucker.trips,
            onDismiss = { showExpenseEditor = false },
            onSave = { e ->
                onUpdateState { it.copy(trucker = it.trucker.copy(expenses = it.trucker.expenses + e)) }
                showExpenseEditor = false
            }
        )
    }
}

@Composable
private fun MainAppShell(
    activity: MainActivity,
    state: AppStateData,
    privacyRequired: Boolean,
    onUpdateState: ((AppStateData) -> AppStateData) -> Unit,
    onOpenPrivacy: () -> Unit,
    onSwitchToTrucker: () -> Unit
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
                if (currentTab == MainTab.TODAY || currentTab == MainTab.HISTORY) {
                    HorizontalDivider(color = colors.border, thickness = 0.8.dp)
                    AdaptiveBannerAd()
                }
                HorizontalDivider(color = colors.border, thickness = 0.8.dp)
                NavigationBar(containerColor = colors.surface, tonalElevation = 0.dp) {
                    MainTab.values().forEach { tab ->
                        NavigationBarItem(
                            selected = tab == currentTab,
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
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (currentTab) {
                MainTab.TODAY -> DashboardScreen(
                    state = state,
                    breakdowns = breakdowns,
                    onClockIn = {
                        val now = System.currentTimeMillis()
                        onUpdateState { it.copy(activeShift = ActiveShift(jobId = it.activeJobId, startEpochMillis = now)) }
                    },
                    onClockOut = {
                        val active = state.activeShift ?: return@DashboardScreen
                        val now = System.currentTimeMillis()
                        val totalBreakMs = active.accumulatedBreakMillis +
                            if (active.isOnBreak && active.breakStartEpochMillis != null) (now - active.breakStartEpochMillis).coerceAtLeast(0L) else 0L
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
                        onUpdateState { it.copy(activeShift = null, shifts = it.shifts + completed, savedShiftCountForAds = nextCount) }
                        val b = PayCalculator.calculateShift(completed, state.jobFor(completed.jobId), 0, zone)
                        val curr = Currencies.byCode(state.currencyCode)
                        scope.launch {
                            snackbarHostState.showSnackbar("Shift saved: ${PayCalculator.formatMoney(b.totalPayCents, curr.symbol)} (${PayCalculator.formatHours(b.totalWorkedMinutes)})")
                        }
                        AdManager.maybeShowInterstitial(activity, nextCount)
                    },
                    onToggleBreak = {
                        val active = state.activeShift ?: return@DashboardScreen
                        val now = System.currentTimeMillis()
                        val updated = if (active.isOnBreak) {
                            val added = active.breakStartEpochMillis?.let { (now - it).coerceAtLeast(0L) } ?: 0L
                            active.copy(isOnBreak = false, breakStartEpochMillis = null, accumulatedBreakMillis = active.accumulatedBreakMillis + added)
                        } else {
                            active.copy(isOnBreak = true, breakStartEpochMillis = now)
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
                    onSelectJob = { id -> onUpdateState { it.copy(activeJobId = id) } },
                    onEditWeeklyGoal = { cents -> onUpdateState { it.copy(weeklyGoalCents = cents) } }
                )

                MainTab.HISTORY -> HistoryScreen(
                    state = state,
                    breakdowns = breakdowns,
                    onAddShiftForDate = { d ->
                        editorShift = null
                        editorInitialDate = d
                        showEditor = true
                    },
                    onEditShift = { sh -> editorShift = sh; showEditor = true },
                    onDeleteShift = { sh ->
                        onUpdateState { it.copy(shifts = it.shifts.filterNot { item -> item.id == sh.id }) }
                        scope.launch {
                            val res = snackbarHostState.showSnackbar(message = "Shift deleted", actionLabel = "Undo", duration = SnackbarDuration.Short)
                            if (res == SnackbarResult.ActionPerformed) onUpdateState { it.copy(shifts = it.shifts + sh) }
                        }
                    },
                    onExportCsv = { ym: YearMonth, list ->
                        ReportExporter.exportCsvAndShare(context, ym.toString(), list, breakdowns, { id -> state.jobFor(id) }, Currencies.byCode(state.currencyCode))
                    },
                    onExportPdf = { ym: YearMonth, list ->
                        val doExport = {
                            val summary = PayCalculator.summarize(list.mapNotNull { breakdowns[it.id] })
                            ReportExporter.exportPdfAndShare(context, ym.toString(), list, breakdowns, summary, { id -> state.jobFor(id) }, Currencies.byCode(state.currencyCode))
                        }
                        if (state.pdfUnlockUntilEpochMillis > System.currentTimeMillis()) {
                            doExport()
                        } else {
                            AdManager.showRewardedAd(
                                activity = activity,
                                onRewardEarned = {
                                    onUpdateState { it.copy(pdfUnlockUntilEpochMillis = System.currentTimeMillis() + AdConfig.PDF_REWARD_UNLOCK_MS) }
                                    doExport()
                                },
                                onUnavailable = { scope.launch { snackbarHostState.showSnackbar("Rewarded ad is loading. Please try again in a moment.") } }
                            )
                        }
                    }
                )

                MainTab.PAYSLIP -> PayslipScreen(
                    state = state,
                    breakdowns = breakdowns,
                    onSaveAudit = { record -> onUpdateState { it.copy(payslipAudits = listOf(record) + it.payslipAudits.take(19)) } }
                )

                MainTab.RULES -> RulesScreen(
                    state = state,
                    showPrivacyButton = privacyRequired,
                    onSelectActiveJob = { id -> onUpdateState { it.copy(activeJobId = id) } },
                    onSaveJobRule = { rule ->
                        onUpdateState {
                            val exists = it.jobs.any { j -> j.id == rule.id }
                            val updatedJobs = if (exists) it.jobs.map { j -> if (j.id == rule.id) rule else j } else it.jobs + rule
                            it.copy(jobs = updatedJobs, activeJobId = rule.id)
                        }
                    },
                    onDeleteJobRule = { id ->
                        onUpdateState {
                            val remaining = it.jobs.filterNot { j -> j.id == id }
                            if (remaining.isEmpty()) it
                            else it.copy(jobs = remaining, activeJobId = if (it.activeJobId == id) remaining.first().id else it.activeJobId)
                        }
                    },
                    onUpdateCurrency = { code -> onUpdateState { it.copy(currencyCode = code) } },
                    onUpdateTheme = { pref -> onUpdateState { it.copy(themePreference = pref) } },
                    onOpenPrivacyOptions = onOpenPrivacy,
                    onSwitchToTrucker = onSwitchToTrucker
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
                    val updatedList = if (isNew) it.shifts + saved else it.shifts.map { item -> if (item.id == saved.id) saved else item }
                    it.copy(shifts = updatedList, savedShiftCountForAds = nextCount)
                }
                showEditor = false
                if (isNew) AdManager.maybeShowInterstitial(activity, nextCount)
            }
        )
    }
}

/** Runs a spoken command against the latest saved state and returns the confirmation to show and speak. */
internal fun handleVoiceCommand(
    context: android.content.Context,
    uiState: AppStateData,
    hypotheses: List<String>,
    onUpdateState: ((AppStateData) -> AppStateData) -> Unit
): String {
    val repo = ShiftRepository(context.applicationContext)
    // Use the freshest copy (the widget may have changed it)
    val disk = repo.load()
    val state = if (disk.onboardingCompleted) disk else uiState
    val cmd = VoiceCommandParser.parseBest(hypotheses)
    val now = System.currentTimeMillis()
    val zone = ZoneId.systemDefault()
    val t = state.trucker
    val active = t.activeDrive?.status
    val currency = Currencies.byCode(state.currencyCode)

    fun setStatus(st: DriveStatus?) {
        onUpdateState { base -> base.copy(trucker = transitionDrive(base.trucker, st, now)) }
        if (st == null) BreakReminderScheduler.cancel(context) else BreakReminderScheduler.reschedule(context)
    }

    return when (cmd.type) {
        VoiceCommandType.START_DRIVING -> when (active) {
            DriveStatus.DRIVING -> context.getString(R.string.voice_already_driving)
            else -> { setStatus(DriveStatus.DRIVING); context.getString(R.string.voice_started_driving) }
        }
        VoiceCommandType.START_BREAK -> { setStatus(DriveStatus.BREAK); context.getString(R.string.voice_started_break) }
        VoiceCommandType.END_BREAK -> { setStatus(DriveStatus.DRIVING); context.getString(R.string.voice_ended_break) }
        VoiceCommandType.START_REST -> { setStatus(DriveStatus.REST); context.getString(R.string.voice_started_rest) }
        VoiceCommandType.END_REST -> { setStatus(DriveStatus.DRIVING); context.getString(R.string.voice_ended_rest) }
        VoiceCommandType.END_TRIP -> if (active == null) context.getString(R.string.voice_not_on_duty) else {
            setStatus(null); context.getString(R.string.voice_ended_trip)
        }
        VoiceCommandType.ADD_FUEL -> {
            val amount = cmd.amount
            if (amount == null || amount <= 0.0) context.getString(R.string.voice_fuel_need_amount) else {
                val cents = Math.round(amount * 100.0)
                onUpdateState { base ->
                    base.copy(trucker = base.trucker.copy(expenses = base.trucker.expenses + ExpenseEntry(epochMillis = now, category = ExpenseCategory.FUEL, amountCents = cents)))
                }
                context.getString(R.string.voice_fuel_added, PayCalculator.formatMoney(cents, currency.symbol))
            }
        }
        VoiceCommandType.TIME_LEFT -> {
            val d = DrivingHoursCalculator.status(t.driveSegments, t.activeDrive, now, t.settings.ruleSet, zone, t.settings)
            when {
                t.settings.ruleSet == HoursRuleSet.NONE -> context.getString(R.string.voice_time_left_no_rules, DrivingHoursCalculator.formatHm(d.dailyDrivingMinutes))
                d.breakRequiredMinutes > 0 && d.breakDue -> context.getString(R.string.voice_time_left, DrivingHoursCalculator.formatHm(d.remainingDailyMinutes), "0m") + " " + context.getString(R.string.voice_break_due)
                d.breakRequiredMinutes > 0 -> context.getString(R.string.voice_time_left, DrivingHoursCalculator.formatHm(d.remainingDailyMinutes), DrivingHoursCalculator.formatHm(d.minutesUntilBreak))
                else -> context.getString(R.string.voice_time_left_no_rules, DrivingHoursCalculator.formatHm(d.remainingDailyMinutes))
            }
        }
        VoiceCommandType.WEEK_TOTAL -> {
            val data = WeeklyCardStats.forWeek(state, WeeklyCardStats.mondayOf(LocalDate.now(zone)), now, zone)
            context.getString(
                R.string.voice_week_total,
                PayCalculator.formatMoney(data.grossCents, currency.symbol),
                TruckerPayCalculator.formatDistance(data.distanceKm, t.settings.distanceUnit),
                data.tripCount
            )
        }
        VoiceCommandType.UNKNOWN -> context.getString(R.string.voice_unknown)
    }
}
