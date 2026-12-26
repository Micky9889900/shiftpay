package com.frostcoregames.shiftpay

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.frostcoregames.shiftpay.domain.AppStateData
import com.frostcoregames.shiftpay.domain.PayCalculator
import com.frostcoregames.shiftpay.domain.ThemePreference
import com.frostcoregames.shiftpay.domain.UserProfile
import com.frostcoregames.shiftpay.share.WeeklyCardStats
import com.frostcoregames.shiftpay.trucker.*
import com.frostcoregames.shiftpay.ui.screens.PayslipScreen
import com.frostcoregames.shiftpay.ui.theme.ShiftPayTheme
import com.frostcoregames.shiftpay.ui.trucker.*
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Google Play listing screenshots, 9:16 (w540dp x h960dp at xhdpi = 1080x1920; the wider dp width keeps text from clipping).
 * Robolectric + Roborazzi, debug unit tests only. Ads are never initialised in tests, so no banners render.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "en-rGB-w540dp-h960dp-xhdpi")
class StoreScreenshotsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File("/workspace/shiftpay/docs/store/screenshots-916").apply { mkdirs() }
    private val opts = RoborazziOptions(taskType = RoborazziTaskType.Record)
    private val zone: ZoneId = ZoneId.systemDefault()
    private val today: LocalDate = LocalDate.now(zone)

    private fun ms(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

    private val dryVan = TruckVehicle(id = "v-dry", name = "Volvo FH", type = TruckType.DRY_VAN)

    private fun sampleState(): AppStateData {
        val settings = TruckerSettings(
            ratePerKm = 1.18,
            perDiemPerDay = 28.0,
            detentionFreeMinutes = 120,
            detentionRatePerHour = 25.0,
            distanceUnit = DistanceUnit.KM,
            ruleSet = HoursRuleSet.EU,
            region = TruckerRegion.EUROPE,
            vehicles = listOf(dryVan),
            activeVehicleId = dryVan.id
        )
        val routes = listOf(
            Triple("Lisbon", "Madrid", 625.0),
            Triple("Madrid", "Zaragoza", 315.0),
            Triple("Zaragoza", "Barcelona", 300.0),
            Triple("Barcelona", "Valencia", 350.0),
            Triple("Valencia", "Seville", 650.0),
            Triple("Seville", "Faro", 205.0),
            Triple("Porto", "Lisbon", 315.0),
            Triple("Lisbon", "Porto", 315.0)
        )
        val trips = mutableListOf<TripEntry>()
        var n = 0
        for (i in 45 downTo 0) {
            val d = today.minusDays(i.toLong())
            if (d.dayOfWeek == DayOfWeek.SUNDAY) continue
            if (d.dayOfWeek == DayOfWeek.SATURDAY && i % 2 == 0) continue
            val r = routes[n % routes.size]
            trips.add(
                TripEntry(
                    id = "trip-" + n,
                    startEpochMillis = ms(d, 5, 30),
                    endEpochMillis = ms(d, 16, 15),
                    fromLocation = r.first,
                    toLocation = r.second,
                    loadNumber = "LD-" + (48210 + n),
                    distanceKm = r.third,
                    payMode = TripPayMode.PER_DISTANCE,
                    rateValue = 1.18,
                    detentionMinutes = if (n % 4 == 1) 195 else 0,
                    nationalDaysAway = if (r.third > 500) 1 else 0,
                    vehicleId = dryVan.id,
                    truckType = TruckType.DRY_VAN
                )
            )
            n++
        }
        // Keep the current day populated so the store screenshots don't show an empty day.
        if (trips.none { it.startEpochMillis >= ms(today, 0) }) {
            trips.add(TripEntry(
                id = "trip-today",
                startEpochMillis = ms(today, 5, 30),
                endEpochMillis = ms(today, 16, 15),
                fromLocation = "Valencia",
                toLocation = "Seville",
                loadNumber = "LD-" + (48210 + n),
                distanceKm = 650.0,
                payMode = TripPayMode.PER_DISTANCE,
                rateValue = 1.18,
                nationalDaysAway = 1,
                vehicleId = dryVan.id,
                truckType = TruckType.DRY_VAN
            ))
        }
        val expenses = mutableListOf<ExpenseEntry>()
        for (i in 0 until 24) {
            val d = today.minusDays(i.toLong())
            if (d.dayOfWeek == DayOfWeek.SUNDAY) continue
            expenses.add(ExpenseEntry(epochMillis = ms(d, 12, 10), category = if (i % 3 == 0) ExpenseCategory.TOLLS else ExpenseCategory.FUEL, amountCents = if (i % 3 == 0) 3860 else 9850, note = if (i % 3 == 0) "A1 tolls" else "Diesel 280 L"))
        }
        val segments = mutableListOf<DriveSegment>()
        for (i in 6 downTo 1) {
            val d = today.minusDays(i.toLong())
            if (d.dayOfWeek == DayOfWeek.SUNDAY) continue
            segments.add(DriveSegment(status = DriveStatus.DRIVING, startEpochMillis = ms(d, 5, 30), endEpochMillis = ms(d, 9, 50)))
            segments.add(DriveSegment(status = DriveStatus.BREAK, startEpochMillis = ms(d, 9, 50), endEpochMillis = ms(d, 10, 35)))
            segments.add(DriveSegment(status = DriveStatus.OTHER_WORK, startEpochMillis = ms(d, 10, 35), endEpochMillis = ms(d, 11, 20)))
            segments.add(DriveSegment(status = DriveStatus.DRIVING, startEpochMillis = ms(d, 11, 20), endEpochMillis = ms(d, 15, 40)))
            segments.add(DriveSegment(status = DriveStatus.REST, startEpochMillis = ms(d, 15, 40), endEpochMillis = ms(d.plusDays(1), 5, 30)))
        }
        // Today: drove 05:30-08:10, break, driving again
        segments.add(DriveSegment(status = DriveStatus.DRIVING, startEpochMillis = ms(today, 5, 30), endEpochMillis = ms(today, 8, 10)))
        segments.add(DriveSegment(status = DriveStatus.BREAK, startEpochMillis = ms(today, 8, 10), endEpochMillis = ms(today, 8, 55)))
        segments.add(DriveSegment(status = DriveStatus.DRIVING, startEpochMillis = ms(today, 8, 55), endEpochMillis = ms(today, 10, 40)))
        return AppStateData(
            onboardingCompleted = true,
            currencyCode = "EUR",
            themePreference = ThemePreference.DARK,
            weeklyGoalCents = 250000L,
            trucker = TruckerData(setupCompleted = true, settings = settings, trips = trips, expenses = expenses, driveSegments = segments),
            profile = UserProfile(profileSetupCompleted = true)
        )
    }

    private fun onDutyState(): AppStateData {
        val s = sampleState()
        val since = System.currentTimeMillis() - (2 * 60 + 14) * 60000L
        val segs = s.trucker.driveSegments.filter { it.endEpochMillis <= since } +
            DriveSegment(status = DriveStatus.OTHER_WORK, startEpochMillis = ms(today, 10, 40), endEpochMillis = since)
        return s.copy(trucker = s.trucker.copy(driveSegments = segs, activeDrive = ActiveDrive(DriveStatus.DRIVING, since)))
    }

    @Composable
    private fun Shell(selected: Int, showBack: Boolean = false, content: @Composable () -> Unit) {
        ShiftPayTheme(preference = ThemePreference.DARK) {
            Column(Modifier.fillMaxSize().background(BrandColors.Navy)) {
                Box(Modifier.weight(1f).fillMaxWidth().background(BrandColors.backgroundBrush)) {
                    if (showBack) {
                        Column(Modifier.fillMaxSize()) {
                            BackToHomeRow(onBack = {})
                            content()
                        }
                    } else content()
                }
                BrandBottomNav(
                    items = listOf(
                        BrandNavItem(R.string.nav_home, Icons.Rounded.Home),
                        BrandNavItem(R.string.tab_trips, Icons.Rounded.LocalShipping),
                        BrandNavItem(R.string.nav_pay, Icons.Rounded.Payments),
                        BrandNavItem(R.string.nav_settings, Icons.Rounded.Settings)
                    ),
                    selectedIndex = selected,
                    onSelect = {}
                )
            }
        }
    }

    private val rawDir = File("/workspace/shiftpay-shots/raw").apply { mkdirs() }

    private fun capture(name: String) {
        composeRule.waitForIdle()
        // Dialogs live in their own window; capture the last root (top-most window).
        // When a dialog is on top, also save the screen behind it so the dialog can be
        // composited onto the full 1080x1920 screen afterwards.
        val roots = composeRule.onAllNodes(isRoot())
        val count = roots.fetchSemanticsNodes().size
        roots[count - 1].captureRoboImage(File(outDir, name).path, opts)
        if (count > 1) {
            val behind = File(rawDir, "behind-" + name)
            roots[0].captureRoboImage(behind.path, opts)
            compositeDialog(behind, File(outDir, name))
        }
        if (name == "02-home-on-duty.png") cleanTopSliver(File(outDir, name), 68)
    }

    /** Puts a dialog window (narrower than the screen) centred on the dimmed screen behind it, full 1080x1920. */
    private fun compositeDialog(behind: File, dialog: File) {
        val bg = BitmapFactory.decodeFile(behind.path).copy(Bitmap.Config.ARGB_8888, true)
        val fg = BitmapFactory.decodeFile(dialog.path)
        if (fg.width == bg.width && fg.height == bg.height) return
        val canvas = Canvas(bg)
        canvas.drawRect(0f, 0f, bg.width.toFloat(), bg.height.toFloat(), Paint().apply { color = Color.argb(150, 0, 0, 0) })
        canvas.drawBitmap(fg, ((bg.width - fg.width) / 2).toFloat(), ((bg.height - fg.height) / 2).toFloat(), null)
        dialog.outputStream().use { bg.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Scrolled to the end, a sliver of the card above can remain at the top; paint it with the background beside it. */
    private fun cleanTopSliver(file: File, rows: Int) {
        val bmp = BitmapFactory.decodeFile(file.path).copy(Bitmap.Config.ARGB_8888, true)
        for (y in 0 until rows) {
            val c = bmp.getPixel(14, y)
            for (x in 0 until bmp.width) bmp.setPixel(x, y, c)
        }
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun s01_home() {
        val s = sampleState()
        composeRule.setContent {
            Shell(0) {
                TruckerDashboardScreen(state = s, onDriveStatus = {}, onEndDuty = {}, onAddTrip = {}, onAddExpense = {}, onOpenHours = {})
            }
        }
        capture("01-home.png")
    }

    @Test
    fun s02_homeOnDuty() {
        val s = onDutyState()
        composeRule.setContent {
            Shell(0) {
                TruckerDashboardScreen(state = s, onDriveStatus = {}, onEndDuty = {}, onAddTrip = {}, onAddExpense = {}, onOpenHours = {})
            }
        }
        composeRule.onAllNodes(hasScrollAction())[0].performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 1521f) }
        capture("02-home-on-duty.png")
    }

    @Test
    fun s03_trips() {
        val s = sampleState()
        composeRule.setContent {
            Shell(1) {
                TripsScreen(state = s, onAddTrip = {}, onEditTrip = {}, onDeleteTrip = {}, onAddExpense = {}, onDeleteExpense = {}, onExportCsv = {}, onExportPdf = {})
            }
        }
        capture("03-trips.png")
    }

    @Test
    fun s04_tripEditorFlatbed() {
        val flatbed = TruckVehicle(id = "v-flat", name = "Scania R450", type = TruckType.FLATBED)
        val base = sampleState()
        val settings = base.trucker.settings.copy(
            vehicles = listOf(dryVan, flatbed), activeVehicleId = flatbed.id,
            extraRates = TruckExtraRates(tarpRate = 45.0)
        )
        val trip = TripEntry(
            id = "edit-flat",
            startEpochMillis = ms(today, 6, 0),
            endEpochMillis = ms(today, 17, 30),
            fromLocation = "Aveiro",
            toLocation = "Bilbao",
            loadNumber = "FB-7731",
            distanceKm = 712.0,
            payMode = TripPayMode.PER_DISTANCE,
            rateValue = 1.32,
            detentionMinutes = 150,
            nationalDaysAway = 1,
            vehicleId = flatbed.id,
            truckType = TruckType.FLATBED,
            extras = TripExtras(tarpCount = 2, tarpRate = 45.0, loadWeightTonnes = 23.5)
        )
        composeRule.setContent {
            Shell(1) {
                TripsScreen(state = base, onAddTrip = {}, onEditTrip = {}, onDeleteTrip = {}, onAddExpense = {}, onDeleteExpense = {}, onExportCsv = {}, onExportPdf = {})
            }
            ShiftPayTheme(preference = ThemePreference.DARK) {
                TripEditorDialog(initial = trip, settings = settings, currencySymbol = "€", onDismiss = {}, onSave = {})
            }
        }
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.load_weight)).performScrollTo()
        capture("04-edit-trip-flatbed.png")
    }

    @Test
    fun s05_drivingHours() {
        val s = onDutyState()
        composeRule.setContent {
            Shell(0, showBack = true) {
                DrivingHoursScreen(state = s, onRuleSetChange = {}, onToggleReminders = {}, onDeleteSegment = {})
            }
        }
        capture("05-driving-hours.png")
    }

    @Test
    fun s06_payslip() {
        val s = sampleState()
        val breakdowns = PayCalculator.calculateAllShifts(s.shifts, { id -> s.jobFor(id) }, zone)
        composeRule.setContent {
            Shell(2) {
                PayslipScreen(state = s, breakdowns = breakdowns, onSaveAudit = {}, includeTrucker = true)
            }
        }
        val paid = composeRule.activity.getString(R.string.employer_paid) + " (€)"
        composeRule.onNodeWithText(paid).performTextInput("10180.00")
        composeRule.onNodeWithText("Compare Payslip").performScrollTo().performClick()
        capture("06-payslip-check.png")
    }

    @Test
    fun s07_shareCard() {
        val s = sampleState()
        val monday = WeeklyCardStats.mondayOf(today)
        val data = WeeklyCardStats.forWeek(s, monday)
        composeRule.setContent {
            Shell(0) {
                TruckerDashboardScreen(state = s, onDriveStatus = {}, onEndDuty = {}, onAddTrip = {}, onAddExpense = {}, onOpenHours = {})
            }
            ShiftPayTheme(preference = ThemePreference.DARK) {
                WeeklyCardDialog(state = s, data = data, heading = "Share my week", onDismiss = {})
            }
        }
        composeRule.waitUntil(5000) { true }
        capture("07-share-card.png")
    }

    @Test
    fun s08_setupTruckType() {
        composeRule.setContent {
            ShiftPayTheme(preference = ThemePreference.DARK) {
                TruckerSetupScreen(initial = AppStateData(currencyCode = "EUR"), legacyShiftUser = false, onLanguageChange = {}, onKeepShifts = {}, onFinish = {})
            }
        }
        composeRule.onNodeWithText("25–34").performClick()
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("Continue").performClick()
        capture("08-setup-truck-type.png")
    }

    private fun longerHistoryState(): AppStateData {
        // Older trips give the 30D and 90D comparisons a realistic previous period.
        val s = sampleState()
        val routes = listOf(
            Triple("Lisbon", "Madrid", 625.0),
            Triple("Madrid", "Zaragoza", 315.0),
            Triple("Zaragoza", "Barcelona", 300.0),
            Triple("Barcelona", "Valencia", 350.0),
            Triple("Valencia", "Seville", 650.0),
            Triple("Seville", "Faro", 205.0),
            Triple("Porto", "Lisbon", 315.0),
            Triple("Lisbon", "Porto", 315.0)
        )
        val older = mutableListOf<TripEntry>()
        var n = 0
        for (i in 179 downTo 46) {
            val d = today.minusDays(i.toLong())
            if (d.dayOfWeek == DayOfWeek.SUNDAY) continue
            if (d.dayOfWeek == DayOfWeek.SATURDAY && i % 2 == 0) continue
            val r = routes[n % routes.size]
            older.add(TripEntry(
                id = "older-trip-" + n,
                startEpochMillis = ms(d, 5, 30),
                endEpochMillis = ms(d, 16, 15),
                fromLocation = r.first,
                toLocation = r.second,
                loadNumber = "LD-" + (48000 + n),
                distanceKm = r.third,
                payMode = TripPayMode.PER_DISTANCE,
                rateValue = 1.08,
                detentionMinutes = if (n % 4 == 1) 195 else 0,
                nationalDaysAway = if (r.third > 500) 1 else 0,
                vehicleId = dryVan.id,
                truckType = TruckType.DRY_VAN
            ))
            n++
        }
        val previous = s.trucker.trips.map {
            if (it.startEpochMillis < ms(today.minusDays(29), 0)) it.copy(rateValue = 1.08) else it
        }
        return s.copy(trucker = s.trucker.copy(trips = older + previous))
    }

    @Test
    fun s09_settings() {
        val s = sampleState()
        composeRule.setContent {
            Shell(3) {
                TruckerRulesScreen(
                    state = s, showPrivacyButton = false,
                    onSettingsChange = {}, onRegionChange = {}, onLanguageChange = {},
                    onUpdateCurrency = {}, onUpdateTheme = {}, onDataConsentChange = {},
                    onSwitchToShifts = {}, onOpenPrivacyOptions = {}, onEditWeeklyGoal = {}
                )
            }
        }
        capture("09-settings.png")
    }

    @Test
    fun s10_home30Days() {
        val s = longerHistoryState()
        composeRule.setContent {
            Shell(0) {
                TruckerDashboardScreen(state = s, onDriveStatus = {}, onEndDuty = {}, onAddTrip = {}, onAddExpense = {}, onOpenHours = {})
            }
        }
        composeRule.onNodeWithText("30D").performClick()
        composeRule.onNodeWithText("30D").assertIsDisplayed()
        capture("10-home-30d.png")
    }

    @Test
    fun s11_home90Days() {
        val s = longerHistoryState()
        composeRule.setContent {
            Shell(0) {
                TruckerDashboardScreen(state = s, onDriveStatus = {}, onEndDuty = {}, onAddTrip = {}, onAddExpense = {}, onOpenHours = {})
            }
        }
        composeRule.onNodeWithText("90D").performClick()
        capture("11-home-90d.png")
    }

    @Test
    @Config(qualifiers = "ar-rSA-ldrtl-w540dp-h960dp-xhdpi")
    fun s12_homeArabic() {
        val base = sampleState()
        val s = base.copy(profile = base.profile.copy(languageTag = "ar"))
        composeRule.setContent {
            Shell(0) {
                TruckerDashboardScreen(state = s, onDriveStatus = {}, onEndDuty = {}, onAddTrip = {}, onAddExpense = {}, onOpenHours = {})
            }
        }
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.your_earnings)).assertIsDisplayed()
        org.junit.Assert.assertEquals("ar", composeRule.activity.resources.configuration.locales[0].language)
        org.junit.Assert.assertEquals(android.view.View.LAYOUT_DIRECTION_RTL, composeRule.activity.resources.configuration.layoutDirection)
        capture("12-home-arabic.png")
    }

    @Test
    fun s13_setupLanguage() {
        composeRule.setContent {
            ShiftPayTheme(preference = ThemePreference.DARK) {
                TruckerSetupScreen(
                    initial = AppStateData(currencyCode = "EUR", profile = UserProfile(languageTag = "en", ageRange = com.frostcoregames.shiftpay.domain.AgeRange.A25_34, countryCode = "PT")),
                    legacyShiftUser = false, onLanguageChange = {}, onKeepShifts = {}, onFinish = {}
                )
            }
        }
        capture("13-setup-language.png")
    }

    @Test
    fun s14_setupRegion() {
        composeRule.setContent {
            ShiftPayTheme(preference = ThemePreference.DARK) {
                TruckerSetupScreen(
                    initial = AppStateData(currencyCode = "EUR", profile = UserProfile(languageTag = "en", ageRange = com.frostcoregames.shiftpay.domain.AgeRange.A25_34, countryCode = "PT")),
                    legacyShiftUser = false, onLanguageChange = {}, onKeepShifts = {}, onFinish = {}
                )
            }
        }
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("Europe").performClick()
        composeRule.onNodeWithText("Portugal").performScrollTo().performClick()
        capture("14-setup-region.png")
    }

    @Test
    fun s15_settingsLanguage() {
        val s = sampleState()
        composeRule.setContent {
            Shell(3) {
                TruckerRulesScreen(
                    state = s, showPrivacyButton = false,
                    onSettingsChange = {}, onRegionChange = {}, onLanguageChange = {},
                    onUpdateCurrency = {}, onUpdateTheme = {}, onDataConsentChange = {},
                    onSwitchToShifts = {}, onOpenPrivacyOptions = {}, onEditWeeklyGoal = {}
                )
            }
        }
        composeRule.onAllNodes(hasScrollAction())[0].performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10000f) }
        capture("15-settings-language.png")
    }
}
