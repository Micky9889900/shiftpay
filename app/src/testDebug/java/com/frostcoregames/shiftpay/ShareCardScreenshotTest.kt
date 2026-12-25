package com.frostcoregames.shiftpay

import android.app.Application
import com.frostcoregames.shiftpay.share.CardFormat
import com.frostcoregames.shiftpay.share.CardLabels
import com.frostcoregames.shiftpay.share.WeeklyCardRenderer
import com.frostcoregames.shiftpay.share.WeeklyCardStats
import com.frostcoregames.shiftpay.trucker.*
import com.frostcoregames.shiftpay.trucker.DistanceUnit
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34])
class ShareCardScreenshotTest {
    @Test
    fun renderShareCards() {
        val ctx = RuntimeEnvironment.getApplication()
        val logo = WeeklyCardRenderer.loadLogo(ctx)
        org.junit.Assert.assertNotNull(logo)
        val monday = LocalDate.of(2026, 12, 14)
        val zone = java.time.ZoneId.systemDefault()
        fun ms(d: LocalDate, h: Int) = d.atTime(h, 0).atZone(zone).toInstant().toEpochMilli()
        val trips = (0 until 5).map { i ->
            val d = monday.plusDays(i.toLong())
            TripEntry(startEpochMillis = ms(d, 6), endEpochMillis = ms(d, 16), distanceKm = 380.0 + i * 60, payMode = TripPayMode.PER_DISTANCE, rateValue = 0.55)
        }
        val drives = (0 until 5).map { i ->
            val d = monday.plusDays(i.toLong())
            DriveSegment(status = DriveStatus.DRIVING, startEpochMillis = ms(d, 6), endEpochMillis = ms(d, 14))
        }
        val state = com.frostcoregames.shiftpay.domain.AppStateData(
            trucker = TruckerData(settings = TruckerSettings(ratePerKm = 0.55), trips = trips, driveSegments = drives)
        )
        val data = WeeklyCardStats.forWeek(
            state, monday,
            monday.plusDays(6).atTime(20, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        )
        val labels = CardLabels(
            title = "My week on the road", distance = "Distance driven", earnings = "Earnings", hours = "Driving hours",
            trips = "Trips", perUnit = "per km", streak = "Streak", streakValue = data.streakDays.toString() + " days",
            region = "Europe", brandTagline = "Pay, trips & driving hours", playLink = "ShiftPay Trucker on Google Play",
            truckType = "Dry van / curtain-sider"
        )
        val dir = File("/workspace/shiftpay/docs/screenshots").apply { mkdirs() }
        for (f in CardFormat.values()) {
            val bmp = WeeklyCardRenderer.render(data, labels, f, false, "€", DistanceUnit.KM, Locale.US, logo)
            File(dir, "share-card-v1.4-" + f.name.lowercase() + ".png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
