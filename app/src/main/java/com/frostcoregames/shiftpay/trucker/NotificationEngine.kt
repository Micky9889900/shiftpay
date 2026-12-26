package com.frostcoregames.shiftpay.trucker

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.frostcoregames.shiftpay.MainActivity
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.data.ShiftRepository
import com.frostcoregames.shiftpay.domain.AppStateData
import com.frostcoregames.shiftpay.domain.Currencies
import com.frostcoregames.shiftpay.domain.PayCalculator
import com.frostcoregames.shiftpay.share.WeeklyCardStats
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Pure decision & scheduling logic for ShiftPay Trucker v1.5 notifications.
 * Kept free of Android framework calls so every branch is directly unit-tested.
 */
object NotificationDecisionEngine {

    fun hasActivityOnDate(state: AppStateData, date: LocalDate, zone: ZoneId): Boolean {
        val t = state.trucker
        if (t.trips.any { Instant.ofEpochMilli(it.startEpochMillis).atZone(zone).toLocalDate() == date }) {
            return true
        }
        if (t.driveSegments.any { Instant.ofEpochMilli(it.startEpochMillis).atZone(zone).toLocalDate() == date }) {
            return true
        }
        val active = t.activeDrive
        if (active != null && Instant.ofEpochMilli(active.sinceEpochMillis).atZone(zone).toLocalDate() == date) {
            return true
        }
        return false
    }

    fun shouldSendDailyLogReminder(state: AppStateData, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (!state.trucker.settings.dailyLogReminderEnabled) return false
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return !hasActivityOnDate(state, today, zone)
    }

    fun nextDailyTriggerMs(hour: Int, minute: Int, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val nowZdt = Instant.ofEpochMilli(nowMs).atZone(zone)
        var target = nowZdt.toLocalDate().atTime(LocalTime.of(h, m)).atZone(zone)
        if (target.toInstant().toEpochMilli() <= nowMs) {
            target = target.plusDays(1)
        }
        return target.toInstant().toEpochMilli()
    }

    fun shouldSendStreakAtRisk(state: AppStateData, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (!state.trucker.settings.streakAtRiskEnabled) return false
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        if (hasActivityOnDate(state, today, zone)) return false
        return hasActivityOnDate(state, today.minusDays(1), zone)
    }

    fun nextStreakAtRiskTriggerMs(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        nextDailyTriggerMs(20, 30, nowMs, zone)

    fun nextSundaySummaryTriggerMs(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val nowZdt = Instant.ofEpochMilli(nowMs).atZone(zone)
        val thisSunday = nowZdt.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        var target = thisSunday.atTime(LocalTime.of(19, 0)).atZone(zone)
        if (target.toInstant().toEpochMilli() <= nowMs) {
            target = target.plusWeeks(1)
        }
        return target.toInstant().toEpochMilli()
    }

    fun shouldSendWeeklySummary(state: AppStateData, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (!state.trucker.settings.weeklySummaryEnabled) return false
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val monday = WeeklyCardStats.mondayOf(today)
        val stats = WeeklyCardStats.forWeek(state, monday, nowMs, zone)
        return stats.hasActivity
    }

    fun hasReachedWeeklyGoal(state: AppStateData, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (state.weeklyGoalCents <= 0L) return false
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val monday = WeeklyCardStats.mondayOf(today)
        val stats = WeeklyCardStats.forWeek(state, monday, nowMs, zone)
        return stats.grossCents >= state.weeklyGoalCents
    }

    fun longShiftAlertTriggerMs(state: AppStateData, nowMs: Long): Long? {
        val s = state.trucker.settings
        if (!s.longShiftAlertEnabled) return null
        val active = state.trucker.activeDrive ?: return null
        val thresholdMs = s.longShiftThresholdHours.coerceIn(4, 24) * 3600_000L
        val target = active.sinceEpochMillis + thresholdMs
        return if (target > nowMs) target else nowMs + 5_000L
    }

    fun shouldSendLongShiftAlert(state: AppStateData, nowMs: Long): Boolean {
        val s = state.trucker.settings
        if (!s.longShiftAlertEnabled) return false
        val active = state.trucker.activeDrive ?: return false
        val thresholdMs = s.longShiftThresholdHours.coerceIn(4, 24) * 3600_000L
        return (nowMs - active.sinceEpochMillis) >= thresholdMs
    }
}

object TruckerNotificationScheduler {
    const val CHANNEL_REMINDERS = "shiftpay_reminders"
    const val CHANNEL_SUMMARIES = "shiftpay_summaries"
    const val CHANNEL_ALERTS = "shiftpay_alerts"

    const val ACTION_DAILY_LOG = "com.frostcoregames.shiftpay.NOTIF_DAILY_LOG"
    const val ACTION_STREAK_RISK = "com.frostcoregames.shiftpay.NOTIF_STREAK_RISK"
    const val ACTION_WEEKLY_SUMMARY = "com.frostcoregames.shiftpay.NOTIF_WEEKLY_SUMMARY"
    const val ACTION_LONG_SHIFT = "com.frostcoregames.shiftpay.NOTIF_LONG_SHIFT"

    const val EXTRA_OPEN_DEST = "shiftpay_open_dest"
    const val DEST_HOME = "home"
    const val DEST_ADD_TRIP = "add_trip"
    const val DEST_HOURS = "hours"
    const val DEST_SHARE_CARD = "share_card"

    private const val RC_DAILY = 4201
    private const val RC_STREAK = 4202
    private const val RC_WEEKLY = 4203
    private const val RC_LONG_SHIFT = 4204

    private const val ID_DAILY = 4301
    private const val ID_STREAK = 4302
    private const val ID_WEEKLY = 4303
    private const val ID_LONG_SHIFT = 4304
    private const val ID_GOAL_HIT = 4305

    private const val PREFS = "shiftpay_notif_state"
    private const val KEY_LAST_GOAL_WEEK = "last_goal_week"
    private const val KEY_LAST_LONG_SHIFT_SINCE = "last_long_shift_since"

    private fun alarmPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, TruckerNotificationReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun openAppIntent(context: Context, dest: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_DEST, dest)
        }
        return PendingIntent.getActivity(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannels(context: Context, nm: NotificationManager) {
        if (Build.VERSION.SDK_INT < 26) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, context.getString(R.string.notif_channel_reminders), NotificationManager.IMPORTANCE_DEFAULT)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SUMMARIES, context.getString(R.string.notif_channel_summaries), NotificationManager.IMPORTANCE_DEFAULT)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, context.getString(R.string.notif_channel_alerts), NotificationManager.IMPORTANCE_HIGH)
        )
    }

    fun rescheduleAll(context: Context, state: AppStateData = ShiftRepository(context.applicationContext).load()) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val s = state.trucker.settings

        val dailyPi = alarmPendingIntent(context, ACTION_DAILY_LOG, RC_DAILY)
        alarm.cancel(dailyPi)
        if (s.dailyLogReminderEnabled && state.onboardingCompleted) {
            alarm.set(AlarmManager.RTC_WAKEUP, NotificationDecisionEngine.nextDailyTriggerMs(s.dailyLogReminderHour, s.dailyLogReminderMinute, now, zone), dailyPi)
        }

        val streakPi = alarmPendingIntent(context, ACTION_STREAK_RISK, RC_STREAK)
        alarm.cancel(streakPi)
        if (s.streakAtRiskEnabled && state.onboardingCompleted) {
            alarm.set(AlarmManager.RTC_WAKEUP, NotificationDecisionEngine.nextStreakAtRiskTriggerMs(now, zone), streakPi)
        }

        val weeklyPi = alarmPendingIntent(context, ACTION_WEEKLY_SUMMARY, RC_WEEKLY)
        alarm.cancel(weeklyPi)
        if (s.weeklySummaryEnabled && state.onboardingCompleted) {
            alarm.set(AlarmManager.RTC_WAKEUP, NotificationDecisionEngine.nextSundaySummaryTriggerMs(now, zone), weeklyPi)
        }

        val longShiftPi = alarmPendingIntent(context, ACTION_LONG_SHIFT, RC_LONG_SHIFT)
        alarm.cancel(longShiftPi)
        val longTrigger = NotificationDecisionEngine.longShiftAlertTriggerMs(state, now)
        val active = state.trucker.activeDrive
        val lastNotified = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST_LONG_SHIFT_SINCE, -1L)
        if (longTrigger != null && active != null && lastNotified != active.sinceEpochMillis) {
            alarm.set(AlarmManager.RTC_WAKEUP, longTrigger, longShiftPi)
        }
    }

    fun maybeNotifyWeeklyGoalReached(context: Context, state: AppStateData) {
        if (!state.trucker.settings.weeklySummaryEnabled || !hasPermission(context)) return
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        if (!NotificationDecisionEngine.hasReachedWeeklyGoal(state, now, zone)) return

        val monday = WeeklyCardStats.mondayOf(LocalDate.now(zone))
        val weekKey = monday.toString()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_LAST_GOAL_WEEK, null) == weekKey) return

        val stats = WeeklyCardStats.forWeek(state, monday, now, zone)
        val cur = Currencies.byCode(state.currencyCode)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannels(context, nm)
        val n = NotificationCompat.Builder(context, CHANNEL_SUMMARIES)
            .setSmallIcon(R.drawable.ic_stat_break)
            .setContentTitle(context.getString(R.string.notif_goal_title))
            .setContentText(context.getString(R.string.notif_goal_body, PayCalculator.formatMoney(stats.grossCents, cur.symbol), PayCalculator.formatMoney(state.weeklyGoalCents, cur.symbol)))
            .setContentIntent(openAppIntent(context, DEST_SHARE_CARD, ID_GOAL_HIT))
            .setAutoCancel(true)
            .build()
        nm.notify(ID_GOAL_HIT, n)
        prefs.edit().putString(KEY_LAST_GOAL_WEEK, weekKey).apply()
    }

    fun handleAction(context: Context, action: String) {
        val state = ShiftRepository(context.applicationContext).load()
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()

        if (hasPermission(context)) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ensureChannels(context, nm)

            when (action) {
                ACTION_DAILY_LOG -> if (NotificationDecisionEngine.shouldSendDailyLogReminder(state, now, zone)) {
                    val n = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
                        .setSmallIcon(R.drawable.ic_stat_break)
                        .setContentTitle(context.getString(R.string.notif_daily_title))
                        .setContentText(context.getString(R.string.notif_daily_body))
                        .setContentIntent(openAppIntent(context, DEST_ADD_TRIP, ID_DAILY))
                        .setAutoCancel(true)
                        .setCategory(NotificationCompat.CATEGORY_REMINDER)
                        .build()
                    nm.notify(ID_DAILY, n)
                }

                ACTION_STREAK_RISK -> if (NotificationDecisionEngine.shouldSendStreakAtRisk(state, now, zone)) {
                    val n = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
                        .setSmallIcon(R.drawable.ic_stat_break)
                        .setContentTitle(context.getString(R.string.notif_streak_title))
                        .setContentText(context.getString(R.string.notif_streak_body))
                        .setContentIntent(openAppIntent(context, DEST_ADD_TRIP, ID_STREAK))
                        .setAutoCancel(true)
                        .setCategory(NotificationCompat.CATEGORY_REMINDER)
                        .build()
                    nm.notify(ID_STREAK, n)
                }

                ACTION_WEEKLY_SUMMARY -> if (NotificationDecisionEngine.shouldSendWeeklySummary(state, now, zone)) {
                    val monday = WeeklyCardStats.mondayOf(LocalDate.now(zone))
                    val stats = WeeklyCardStats.forWeek(state, monday, now, zone)
                    val cur = Currencies.byCode(state.currencyCode)
                    val body = context.getString(
                        R.string.notif_weekly_body,
                        PayCalculator.formatMoney(stats.grossCents, cur.symbol),
                        TruckerPayCalculator.formatDistance(stats.distanceKm, state.trucker.settings.distanceUnit),
                        stats.tripCount
                    )
                    val n = NotificationCompat.Builder(context, CHANNEL_SUMMARIES)
                        .setSmallIcon(R.drawable.ic_stat_break)
                        .setContentTitle(context.getString(R.string.notif_weekly_title))
                        .setContentText(body)
                        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                        .setContentIntent(openAppIntent(context, DEST_SHARE_CARD, ID_WEEKLY))
                        .setAutoCancel(true)
                        .build()
                    nm.notify(ID_WEEKLY, n)
                }

                ACTION_LONG_SHIFT -> if (NotificationDecisionEngine.shouldSendLongShiftAlert(state, now)) {
                    val active = state.trucker.activeDrive
                    if (active != null) {
                        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        if (prefs.getLong(KEY_LAST_LONG_SHIFT_SINCE, -1L) != active.sinceEpochMillis) {
                            val hrs = ((now - active.sinceEpochMillis) / 3600_000L).toInt()
                            val n = NotificationCompat.Builder(context, CHANNEL_ALERTS)
                                .setSmallIcon(R.drawable.ic_stat_break)
                                .setContentTitle(context.getString(R.string.notif_long_shift_title))
                                .setContentText(context.getString(R.string.notif_long_shift_body, hrs))
                                .setContentIntent(openAppIntent(context, DEST_HOURS, ID_LONG_SHIFT))
                                .setAutoCancel(true)
                                .setCategory(NotificationCompat.CATEGORY_ALARM)
                                .build()
                            nm.notify(ID_LONG_SHIFT, n)
                            prefs.edit().putLong(KEY_LAST_LONG_SHIFT_SINCE, active.sinceEpochMillis).apply()
                        }
                    }
                }
            }
        }
        rescheduleAll(context, state)
    }
}

class TruckerNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED) {
            BreakReminderScheduler.reschedule(context)
            TruckerNotificationScheduler.rescheduleAll(context)
        } else {
            TruckerNotificationScheduler.handleAction(context, action)
        }
    }
}
