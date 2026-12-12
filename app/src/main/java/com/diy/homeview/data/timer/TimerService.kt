package com.diy.homeview.data.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.diy.homeview.MainActivity
import com.diy.homeview.dev.AppSettings
import com.diy.homeview.vibrateThreeTimes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** The one timer repository of the process: saved on every change, and shared by the app and [TimerService]. */
object TimerStore {
    @Volatile private var repo: TimerRepository? = null

    fun get(context: Context): TimerRepository = repo ?: synchronized(this) {
        repo ?: TimerRepository(context.applicationContext).also {
            val app = context.applicationContext
            // Set here (not only by the app) so a timer that rings after the app was closed uses the right alert.
            it.alertMode = { AppSettings.from(app).timerAlert }
            it.vibrate = { vibrateThreeTimes(app) }
            repo = it
        }
    }
}

/** Saves timers in SharedPreferences. The boot count makes timers from before a restart disappear (their clock is gone). */
internal object TimerStorage {
    private const val PREFS = "timers"
    private const val KEY_LIST = "list"
    private const val KEY_BOOT = "boot"

    private fun bootCount(context: Context): Int = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    fun save(context: Context, list: List<TimerItem>) {
        val text = list.joinToString(";") { "${it.id}|${it.totalMs}|${it.remainingAtStartMs}|${it.startedAtElapsedMs ?: -1}|${if (it.finished) 1 else 0}" }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LIST, text)
            .putInt(KEY_BOOT, bootCount(context))
            .apply()
    }

    fun load(context: Context): List<TimerItem> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getInt(KEY_BOOT, bootCount(context)) != bootCount(context)) return emptyList()
        val text = prefs.getString(KEY_LIST, "").orEmpty()
        val now = SystemClock.elapsedRealtime()
        return text.split(";").filter { it.isNotBlank() }.mapNotNull { row ->
            val p = row.split("|")
            runCatching {
                val started = p[3].toLong().takeIf { it >= 0 }
                val item = TimerItem(p[0].toInt(), p[1].toLong(), p[2].toLong(), started, p[4] == "1")
                // Kept running even if its time has passed while the app was closed: the repository then finishes it at
                // once and rings (it used to be marked finished here, silently).
                item
            }.getOrNull()
        }
    }
}

/**
 * Keeps the process alive and shows a countdown notification while a timer runs, is paused or is ringing. This is what
 * stops Samsung's freezer or a swipe in Recents from losing the timer. The countdown is the system's own chronometer,
 * so nothing ticks here: the service wakes up only when the timer list changes.
 */
class TimerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var collecting = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(CHANNEL, "Timer", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shows the running timer"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val repo = TimerStore.get(this)
        if (intent?.action == ACTION_CANCEL) {
            repo.timers.value.forEach { repo.cancel(it.id) }
        }
        // Must be called soon after startForegroundService, whatever the list holds.
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, build(repo.timers.value),
            if (Build.VERSION.SDK_INT >= 34) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        if (!collecting) {
            collecting = true
            scope.launch {
                repo.timers.collect { list ->
                    if (list.isEmpty()) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, build(list))
                    }
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun build(list: List<TimerItem>): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val cancel = PendingIntent.getService(
            this, 1, Intent(this, TimerService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val item = list.firstOrNull()
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        when {
            item == null -> b.setContentTitle("Timer")
            item.finished -> b.setContentTitle("Time is up").addAction(0, "Stop", cancel)
            item.running -> {
                val left = item.remainingMs(SystemClock.elapsedRealtime())
                b.setContentTitle("Timer")
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setWhen(System.currentTimeMillis() + left)
                    .setShowWhen(true)
                    .addAction(0, "Cancel", cancel)
            }
            else -> {
                val s = (item.remainingMs(SystemClock.elapsedRealtime()) + 999) / 1000
                b.setContentTitle("Timer paused").setContentText("%d:%02d left".format(s / 60, s % 60)).addAction(0, "Cancel", cancel)
            }
        }
        return b.build()
    }

    companion object {
        private const val CHANNEL = "timers"
        private const val NOTIFICATION_ID = 41
        private const val ACTION_CANCEL = "com.diy.homeview.timer.CANCEL"

        /** Start the service while there are timers (the notification service stops itself when the list is empty). */
        fun sync(context: Context, hasTimers: Boolean) {
            val intent = Intent(context, TimerService::class.java)
            if (hasTimers) {
                // Not allowed from the background on new Android versions; a timer is only started from the app on screen.
                runCatching { ContextCompat.startForegroundService(context, intent) }
            } else {
                context.stopService(intent)
            }
        }
    }
}
