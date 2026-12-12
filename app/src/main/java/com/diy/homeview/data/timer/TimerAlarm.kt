package com.diy.homeview.data.timer

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.diy.homeview.MainActivity
import com.diy.homeview.R

/**
 * Makes a timer ring on time even when the phone sleeps or the app was closed (AUDIT §4.8): the end of the running
 * timer is handed to Android's AlarmManager, which wakes the app then. Exact when the user allows exact alarms
 * (Settings > Timers); otherwise Android may deliver it a little late while the phone is idle off the charger.
 */
object TimerAlarm {
    private const val REQUEST = 7
    private const val ALERT_CHANNEL = "timer_alerts"
    private const val ALERT_ID = 42

    /** True when alarms can be exact (always below Android 12; a user switch from 12 on). */
    fun canBeExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Schedules (or clears) the wake-up for the running timer in [list]. Called on every timer change. */
    fun sync(context: Context, list: List<TimerItem>) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = PendingIntent.getBroadcast(
            context, REQUEST, Intent(context, TimerAlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val now = SystemClock.elapsedRealtime()
        val due = list.filter { it.running }.minOfOrNull { now + it.remainingMs(now) }
        if (due == null) {
            alarms.cancel(pending)
            return
        }
        if (canBeExact(context)) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, due, pending)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, due, pending)
        }
    }

    /** The "Time is up" pop-up: a high-importance notification that opens the app. The sound is the timer's own. */
    fun showTimeIsUp(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(ALERT_CHANNEL, context.getString(R.string.timer_alert_channel), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, ALERT_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(context.getString(R.string.timer_alert_title))
            .setContentText(context.getString(R.string.timer_alert_text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching { manager.notify(ALERT_ID, notification) }
    }

    fun clearTimeIsUp(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(ALERT_ID)
    }
}

/** Woken by [TimerAlarm] at a timer's end: loading the timers finishes it, which rings (see TimerRepository.tick). */
class TimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        TimerStore.get(context).checkDue()
    }
}
