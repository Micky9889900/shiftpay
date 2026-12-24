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

/**
 * Break reminders. Uses an inexact alarm (no exact-alarm permission) that fires about
 * 30 minutes before the mandatory break is due (EU 4.5 h, US 8 h, custom limits).
 * The tachograph / ELD remains the legal record; this is only a planning aid.
 */
object BreakReminderScheduler {
    private const val REQUEST_CODE = 4101
    const val CHANNEL_ID = "break_reminders"
    const val ACTION_BREAK_REMINDER = "com.frostcoregames.shiftpay.BREAK_REMINDER"
    private const val PREFS = "shiftpay_reminders"
    private const val KEY_LAST_WARN_FOR = "last_warn_for_drive_since"

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, BreakReminderReceiver::class.java).setAction(ACTION_BREAK_REMINDER)
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun reschedule(context: Context) {
        val state = ShiftRepository(context.applicationContext).load()
        val t = state.trucker
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context)
        alarm.cancel(pi)
        if (!t.settings.breakRemindersEnabled || t.settings.ruleSet == HoursRuleSet.NONE) return
        val active = t.activeDrive ?: return
        if (active.status != DriveStatus.DRIVING) return
        val now = System.currentTimeMillis()
        val status = DrivingHoursCalculator.status(t.driveSegments, active, now, t.settings.ruleSet, settings = t.settings)
        val warnAt = DrivingHoursCalculator.breakWarningAt(status, active, now) ?: return
        // Already warned for this driving stretch and the break is near: don't repeat
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getLong(KEY_LAST_WARN_FOR, -1L) == active.sinceEpochMillis && status.breakNear) return
        alarm.set(AlarmManager.RTC_WAKEUP, warnAt, pi)
    }

    fun cancel(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.cancel(pendingIntent(context))
    }

    fun showNotification(context: Context) {
        val state = ShiftRepository(context.applicationContext).load()
        val t = state.trucker
        val active = t.activeDrive ?: return
        if (active.status != DriveStatus.DRIVING || !t.settings.breakRemindersEnabled) return
        val now = System.currentTimeMillis()
        val status = DrivingHoursCalculator.status(t.driveSegments, active, now, t.settings.ruleSet, settings = t.settings)
        if (status.minutesUntilBreak > DrivingHoursCalculator.BREAK_WARNING_MINUTES + 5) {
            // Driving stopped and resumed meanwhile; recompute
            reschedule(context)
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notif_channel_breaks),
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val mins = status.minutesUntilBreak
        val text = if (mins <= 0) {
            context.getString(R.string.notif_break_due, status.breakRequiredMinutes)
        } else {
            context.getString(R.string.notif_break_soon, mins, status.breakRequiredMinutes)
        }
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_break)
            .setContentTitle(context.getString(R.string.notif_break_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text + " " + context.getString(R.string.notif_break_disclaimer)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        nm.notify(4102, n)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_WARN_FOR, active.sinceEpochMillis).apply()
    }
}

class BreakReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            BreakReminderScheduler.reschedule(context)
        } else {
            BreakReminderScheduler.showNotification(context)
        }
    }
}
