package com.diy.homeview.edition

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.job.JobScheduler
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.diy.homeview.MainActivity
import com.diy.homeview.R
import com.diy.homeview.dev.AppSettings

/**
 * Personal build: open Vibe when the phone is put on a charger, without interrupting someone who is using it
 * (DECISIONS D7, option B; the Android screen saver never starts on Neresh's S23).
 *
 * A small foreground helper ([ChargeWatchService]) listens for the cable. It does no work in between: it only holds a
 * receiver, so it costs next to no battery. (Android's charging job was tried first, but on the S23 it only counts
 * the phone as charging once the battery has risen about 1%, which is minutes late; DECISIONS D15.)
 *
 * When the cable goes in, Vibe posts a notification with a full-screen intent. Android decides how to show it: on a
 * locked phone or a dark screen it opens Vibe full screen; while the phone is in use (a game) it shows only a banner.
 */
object SmartStart {
    private const val CHANNEL = "smart_start"
    internal const val WATCH_CHANNEL = "smart_start_watch"
    private const val NOTIFICATION_ID = 43
    internal const val WATCH_ID = 44

    /** Starts or stops the charger helper to match the setting. Safe to call often. */
    fun sync(context: Context, enabled: Boolean) {
        // The earlier charging jobs (ids 3101, 3102), from builds before the helper.
        context.getSystemService(JobScheduler::class.java)?.run { cancel(3101); cancel(3102) }
        val intent = Intent(context, ChargeWatchService::class.java)
        if (enabled) {
            runCatching { ContextCompat.startForegroundService(context, intent) }
        } else {
            context.stopService(intent)
        }
    }

    /**
     * True when the phone holds Vibe back in the background: Android's "Restricted" battery setting, or Samsung's
     * "Deep sleeping apps" (it puts the app in the restricted standby bucket). Then the charger helper may be stopped
     * and Vibe would not open on charge. There is no API for Samsung's lists themselves; these two signals are what
     * they set.
     */
    fun isHeldBack(context: Context): Boolean {
        val activity = context.getSystemService(ActivityManager::class.java)
        if (activity?.isBackgroundRestricted == true) return true
        val usage = context.getSystemService(android.app.usage.UsageStatsManager::class.java) ?: return false
        return usage.appStandbyBucket >= android.app.usage.UsageStatsManager.STANDBY_BUCKET_RESTRICTED
    }

    /** True when Android lets Vibe open full screen from a notification (Android 14+ asks the user for it). */
    fun canOpenFullScreen(context: Context): Boolean =
        Build.VERSION.SDK_INT < 34 || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    /** Charging just started: hand Android the "open Vibe" notification (full screen when the phone is idle). */
    internal fun announce(context: Context) {
        if (appInForeground()) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.smart_start_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            },
        )
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_FROM_CHARGER, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle(context.getString(R.string.smart_start_title))
            .setContentText(context.getString(R.string.smart_start_text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000L)
            .build()
        // A new notification each time: Android opens full screen only for a new one, never for an update of one still
        // in the shade from the last plug-in.
        manager.cancel(NOTIFICATION_ID)
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    internal fun watchNotification(context: Context): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(WATCH_CHANNEL, context.getString(R.string.smart_start_watch_channel), NotificationManager.IMPORTANCE_MIN).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            },
        )
        val open = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, WATCH_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle(context.getString(R.string.smart_start_watch_title))
            .setContentText(context.getString(R.string.smart_start_watch_text))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setContentIntent(open)
            .build()
    }

    private fun appInForeground(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }
}

/**
 * Waits for the charger cable. Holds one receiver and nothing else: no timers, no polling, no wake locks.
 * Stopped when the setting is turned off.
 */
class ChargeWatchService : Service() {
    private var lastAnnounce = 0L

    private val plugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // A loose cable can connect and drop several times in a few seconds: announce once.
            val now = SystemClock.elapsedRealtime()
            if (now - lastAnnounce < 10_000L) return
            lastAnnounce = now
            SmartStart.announce(applicationContext)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val notification = SmartStart.watchNotification(this)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(SmartStart.WATCH_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(SmartStart.WATCH_ID, notification)
        }
        ContextCompat.registerReceiver(this, plugged, IntentFilter(Intent.ACTION_POWER_CONNECTED), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!AppSettings.from(applicationContext).openOnCharge) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(plugged) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

/** After a restart (or an app update): start the helper again if the setting is on. */
class SmartStartBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Exported for the two system broadcasts; anything else sent here directly is ignored.
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        SmartStart.sync(context, AppSettings.from(context).openOnCharge)
    }
}
