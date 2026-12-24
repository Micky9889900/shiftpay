package com.frostcoregames.shiftpay.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.view.View
import android.widget.RemoteViews
import androidx.appcompat.app.AppCompatDelegate
import com.frostcoregames.shiftpay.MainActivity
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.data.ShiftRepository
import com.frostcoregames.shiftpay.domain.Currencies
import com.frostcoregames.shiftpay.domain.PayCalculator
import com.frostcoregames.shiftpay.trucker.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Bumped whenever saved data changes outside the activity (widget actions), so the open app reloads. */
object ExternalStateChanges {
    val version = MutableStateFlow(0)
    fun notifyChanged() { version.value = version.value + 1 }
}

object TruckerWidgets {
    const val ACTION_TOGGLE_DRIVE = "com.frostcoregames.shiftpay.widget.TOGGLE_DRIVE"
    const val EXTRA_START_VOICE = "start_voice"

    fun localized(context: Context): Context {
        val locales = AppCompatDelegate.getApplicationLocales()
        val locale = if (!locales.isEmpty) locales[0] else null
        if (locale == null) return context
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return context.createConfigurationContext(config)
    }

    fun updateAll(context: Context) {
        try {
            val mgr = AppWidgetManager.getInstance(context) ?: return
            for (cls in listOf(TruckerWidgetSmall::class.java, TruckerWidgetMedium::class.java)) {
                val ids = mgr.getAppWidgetIds(ComponentName(context, cls))
                if (ids.isNotEmpty()) {
                    val views = build(context, cls == TruckerWidgetMedium::class.java)
                    for (id in ids) mgr.updateAppWidget(id, views)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun openApp(context: Context, voice: Boolean, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (voice) putExtra(EXTRA_START_VOICE, true)
        }
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun toggleIntent(context: Context, medium: Boolean): PendingIntent {
        val cls = if (medium) TruckerWidgetMedium::class.java else TruckerWidgetSmall::class.java
        val intent = Intent(context, cls).setAction(ACTION_TOGGLE_DRIVE)
        return PendingIntent.getBroadcast(context, if (medium) 21 else 20, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun build(context: Context, medium: Boolean): RemoteViews {
        val ctx = localized(context)
        val views = RemoteViews(context.packageName, if (medium) R.layout.widget_medium else R.layout.widget_small)
        val state = ShiftRepository(context.applicationContext).load()
        val t = state.trucker
        val s = t.settings
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()

        val statusRes = when (t.activeDrive?.status) {
            DriveStatus.DRIVING -> R.string.status_driving
            DriveStatus.BREAK -> R.string.status_break
            DriveStatus.REST -> R.string.status_rest
            DriveStatus.OTHER_WORK -> R.string.status_other_work
            null -> R.string.widget_status_off
        }
        val statusColor = when (t.activeDrive?.status) {
            DriveStatus.DRIVING -> 0xFF10B981.toInt()
            DriveStatus.BREAK, DriveStatus.OTHER_WORK -> 0xFFF59E0B.toInt()
            DriveStatus.REST -> 0xFF22D3EE.toInt()
            null -> 0xFF94A3B8.toInt()
        }
        views.setTextViewText(R.id.widget_status, "● " + ctx.getString(statusRes).uppercase(Locale.getDefault()))
        views.setTextColor(R.id.widget_status, statusColor)

        val driving = DrivingHoursCalculator.status(t.driveSegments, t.activeDrive, now, s.ruleSet, zone, s)
        if (s.ruleSet == HoursRuleSet.NONE) {
            views.setTextViewText(R.id.widget_left_value, DrivingHoursCalculator.formatHm(driving.dailyDrivingMinutes))
            views.setTextViewText(R.id.widget_left_label, ctx.getString(R.string.driven_today))
        } else {
            views.setTextViewText(R.id.widget_left_value, DrivingHoursCalculator.formatHm(driving.remainingDailyMinutes))
            views.setTextViewText(R.id.widget_left_label, ctx.getString(R.string.left_today))
        }
        if (driving.breakRequiredMinutes > 0 && s.ruleSet != HoursRuleSet.NONE) {
            views.setViewVisibility(R.id.widget_break, View.VISIBLE)
            views.setTextViewText(
                R.id.widget_break,
                if (driving.breakDue) ctx.getString(R.string.break_due_now, driving.breakRequiredMinutes)
                else ctx.getString(R.string.break_in, DrivingHoursCalculator.formatHm(driving.minutesUntilBreak))
            )
            views.setTextColor(R.id.widget_break, if (driving.breakDue || driving.breakNear) 0xFFF59E0B.toInt() else 0xFF22D3EE.toInt())
        } else {
            views.setViewVisibility(R.id.widget_break, View.GONE)
        }

        val today = LocalDate.now(zone)
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(zone).toInstant().toEpochMilli()
        val week = TruckerPayCalculator.summarizePeriod(t.trips, t.expenses, t.driveSegments, s, weekStart, Long.MAX_VALUE, now)
        val currency = Currencies.byCode(state.currencyCode)
        views.setTextViewText(R.id.widget_week_earnings, PayCalculator.formatMoney(week.grossCents, currency.symbol))
        views.setTextViewText(R.id.widget_week_km, TruckerPayCalculator.formatDistance(week.distanceKm, s.distanceUnit))
        if (medium) views.setTextViewText(R.id.widget_week_label, ctx.getString(R.string.this_week))

        val active = t.activeDrive != null
        views.setTextViewText(R.id.widget_action, ctx.getString(if (active) R.string.widget_stop_driving else R.string.widget_start_driving))
        views.setInt(R.id.widget_action, "setBackgroundResource", if (active) R.drawable.widget_button_stop else R.drawable.widget_button_primary)
        views.setTextColor(R.id.widget_action, if (active) 0xFFF43F5E.toInt() else 0xFF04140E.toInt())
        views.setOnClickPendingIntent(R.id.widget_action, toggleIntent(context, medium))
        views.setOnClickPendingIntent(R.id.widget_root, openApp(context, false, 22))
        if (medium) views.setOnClickPendingIntent(R.id.widget_mic, openApp(context, true, 23))
        return views
    }

    /** Widget button: start driving when off duty; end the duty (off) when anything is active. */
    fun toggleDrive(context: Context) {
        synchronized(ShiftRepository.LOCK) {
            val repo = ShiftRepository(context.applicationContext)
            val state = repo.load()
            if (!state.onboardingCompleted) return
            val now = System.currentTimeMillis()
            val active = state.trucker.activeDrive
            val next = if (active == null) {
                com.frostcoregames.shiftpay.transitionDrive(state.trucker, DriveStatus.DRIVING, now)
            } else {
                com.frostcoregames.shiftpay.transitionDrive(state.trucker, null, now)
            }
            repo.save(state.copy(trucker = next))
            if (next.activeDrive?.status == DriveStatus.DRIVING) BreakReminderScheduler.reschedule(context) else BreakReminderScheduler.cancel(context)
        }
        updateAll(context)
        ExternalStateChanges.notifyChanged()
    }
}

abstract class BaseTruckerWidget(private val medium: Boolean) : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = TruckerWidgets.build(context, medium)
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, views)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == TruckerWidgets.ACTION_TOGGLE_DRIVE) {
            TruckerWidgets.toggleDrive(context)
            return
        }
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_LOCALE_CHANGED) TruckerWidgets.updateAll(context)
    }
}

class TruckerWidgetSmall : BaseTruckerWidget(false)
class TruckerWidgetMedium : BaseTruckerWidget(true)
