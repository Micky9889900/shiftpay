package com.frostcoregames.shiftpay

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.frostcoregames.shiftpay.domain.AppStateData
import com.frostcoregames.shiftpay.domain.ThemePreference
import com.frostcoregames.shiftpay.trucker.*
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
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Renders the v1.4 home screen to PNG for visual review (Robolectric + Roborazzi, no emulator). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w412dp-h915dp-420dpi")
class HomeScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File("/workspace/shiftpay/docs/screenshots").apply { mkdirs() }
    private val opts = RoborazziOptions(taskType = RoborazziTaskType.Record)

    private fun sampleState(): AppStateData {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        fun ms(d: LocalDate, h: Int) = d.atTime(LocalTime.of(h, 0)).atZone(zone).toInstant().toEpochMilli()
        val vehicle = TruckVehicle(name = "Volvo FH", type = TruckType.DRY_VAN)
        val settings = TruckerSettings(ratePerKm = 0.55).let { it.copy(vehicles = listOf(vehicle), activeVehicleId = vehicle.id) }
        val trips = mutableListOf<TripEntry>()
        // current week and previous weeks, varied distances
        val kms = listOf(420.0, 610.0, 380.0, 540.0, 700.0, 460.0, 520.0)
        for (i in 0 until 80) {
            val d = today.minusDays(i.toLong())
            if (d.dayOfWeek.value == 7) continue
            val km = kms[i % kms.size] * (if (i < 7) 1.15 else 1.0)
            trips.add(TripEntry(startEpochMillis = ms(d, 6), endEpochMillis = ms(d, 16), distanceKm = km, payMode = TripPayMode.PER_DISTANCE, rateValue = 0.55, vehicleId = vehicle.id, truckType = TruckType.DRY_VAN))
        }
        return AppStateData(
            onboardingCompleted = true,
            currencyCode = "EUR",
            themePreference = ThemePreference.DARK,
            weeklyGoalCents = 200000L,
            trucker = TruckerData(setupCompleted = true, settings = settings, trips = trips)
        )
    }

    @Composable
    private fun Home(state: AppStateData) {
        ShiftPayTheme(preference = ThemePreference.DARK) {
            Column(Modifier.fillMaxSize().background(BrandColors.backgroundBrush)) {
                Box(Modifier.weight(1f)) {
                    TruckerDashboardScreen(
                        state = state,
                        onDriveStatus = {}, onEndDuty = {}, onAddTrip = {}, onAddExpense = {}, onOpenHours = {}
                    )
                }
                BrandBottomNav(
                    items = listOf(
                        BrandNavItem(R.string.nav_home, Icons.Rounded.Home),
                        BrandNavItem(R.string.tab_trips, Icons.Rounded.LocalShipping),
                        BrandNavItem(R.string.nav_pay, Icons.Rounded.Payments),
                        BrandNavItem(R.string.nav_settings, Icons.Rounded.Settings)
                    ),
                    selectedIndex = 0,
                    onSelect = {}
                )
            }
        }
    }

    @Test
    fun homeEnglish() {
        composeRule.setContent { Home(sampleState()) }
        composeRule.onRoot().captureRoboImage(File(outDir, "home-v1.4-en.png").path, opts)
    }

    @Test
    @Config(qualifiers = "ar-rSA-ldrtl-w412dp-h915dp-420dpi")
    fun homeArabicRtl() {
        composeRule.setContent { Home(sampleState()) }
        composeRule.onRoot().captureRoboImage(File(outDir, "home-v1.4-ar-rtl.png").path, opts)
    }

    @Test
    fun homeOnDuty() {
        val s = sampleState()
        val onDuty = s.copy(trucker = s.trucker.copy(activeDrive = ActiveDrive(DriveStatus.DRIVING, System.currentTimeMillis() - 95 * 60000L)))
        composeRule.setContent { Home(onDuty) }
        composeRule.onRoot().captureRoboImage(File(outDir, "home-v1.4-on-duty.png").path, opts)
    }
}
