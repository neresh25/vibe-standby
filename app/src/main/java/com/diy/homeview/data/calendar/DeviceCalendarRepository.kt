package com.diy.homeview.data.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.Executors

/** One row read from the calendar provider, before it is split into days. Times are epoch milliseconds. */
class RawInstance(
    val id: Long,
    val title: String?,
    val beginMs: Long,
    val endMs: Long,
    val allDay: Boolean,
    val color: Int,
    val cancelled: Boolean,
)

/**
 * Splits instances into days. All-day events are stored as UTC midnights, so they use UTC dates, not the local zone.
 * A multi-day event appears on every day it covers; a timed event that crosses midnight shows its real start on the
 * first day and runs to midnight on the following ones.
 */
fun instancesToDays(rows: List<RawInstance>, zone: ZoneId): Map<LocalDate, List<CalendarEvent>> {
    val out = HashMap<LocalDate, MutableList<CalendarEvent>>()
    // The same event often comes from several accounts (a holiday calendar on Google and on Samsung): show it once.
    for (r in rows.distinctBy { listOf(it.title, it.beginMs, it.endMs, it.allDay) }) {
        val title = r.title?.takeIf { it.isNotBlank() } ?: "(No title)"
        val color = r.color.toLong() and 0xFFFFFFFFL
        if (r.allDay) {
            val first = Instant.ofEpochMilli(r.beginMs).atZone(ZoneOffset.UTC).toLocalDate()
            // The end is exclusive (midnight after the last day).
            val last = Instant.ofEpochMilli(maxOf(r.endMs - 1, r.beginMs)).atZone(ZoneOffset.UTC).toLocalDate()
            var d = first
            while (!d.isAfter(last)) {
                out.getOrPut(d) { mutableListOf() } += CalendarEvent("${r.id}-$d", title, null, null, true, color, r.cancelled)
                d = d.plusDays(1)
            }
        } else {
            val start = Instant.ofEpochMilli(r.beginMs).atZone(zone)
            val end = Instant.ofEpochMilli(maxOf(r.endMs, r.beginMs)).atZone(zone)
            val firstDay = start.toLocalDate()
            // An event that ends exactly at midnight does not belong to the day that starts there.
            val lastDay = if (end.toLocalTime() == LocalTime.MIDNIGHT && end.toLocalDate().isAfter(firstDay)) end.toLocalDate().minusDays(1) else end.toLocalDate()
            var d = firstDay
            while (!d.isAfter(lastDay)) {
                val s = if (d == firstDay) start.toLocalTime() else LocalTime.MIDNIGHT
                val e = if (d == lastDay) end.toLocalTime() else LocalTime.MAX
                out.getOrPut(d) { mutableListOf() } += CalendarEvent("${r.id}-$d", title, s, e, false, color, r.cancelled)
                d = d.plusDays(1)
            }
        }
    }
    return out.mapValues { (_, list) -> list.sortedWith(compareBy({ !it.allDay }, { it.start })) }
}

/**
 * The calendar already synced to this phone (Google, Samsung, anything). Read-only, needs the Calendar permission.
 * Rows are read on a background thread for a window of one month back to three months ahead; [eventsOn] only looks in
 * the cached map, so screens can call it as often as they like. A change in the calendar refreshes it, but the observer
 * is registered only between [start] and [stop] (while the app is on screen), so nothing runs in the background.
 */
class DeviceCalendarRepository(context: Context) : CalendarRepository {
    private val app = context.applicationContext
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var days by mutableStateOf<Map<LocalDate, List<CalendarEvent>>>(emptyMap())
    private var rev by mutableIntStateOf(0)
    private var access by mutableStateOf(permitted())
    private var loadedFor: LocalDate? = null
    private var observing = false

    override val revision: Int get() = rev
    override val hasAccess: Boolean get() = access

    override fun eventsOn(date: LocalDate): List<CalendarEvent> = days[date].orEmpty()

    private fun permitted() = ContextCompat.checkSelfPermission(app, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    private val observer = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) = reload()
    }

    /** The app came to the front: re-check the permission, load, and watch for changes. */
    fun start() {
        access = permitted()
        if (!access) return
        if (!observing) {
            observing = true
            runCatching { app.contentResolver.registerContentObserver(CalendarContract.Events.CONTENT_URI, true, observer) }
        }
        reload()
    }

    /** The app left the front: stop watching. */
    fun stop() {
        if (observing) {
            observing = false
            runCatching { app.contentResolver.unregisterContentObserver(observer) }
        }
    }

    /** Called when the day changes, so the loaded window follows today. */
    fun refreshIfDayChanged() {
        if (observing && loadedFor != LocalDate.now()) reload()
    }

    fun close() {
        stop()
        io.shutdown()
    }

    private fun reload() {
        if (!permitted()) { access = false; return }
        access = true
        val today = LocalDate.now()
        loadedFor = today
        val zone = ZoneId.systemDefault()
        io.execute {
            val result = runCatching {
                val from = today.minusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val to = today.plusMonths(3).atStartOfDay(zone).toInstant().toEpochMilli()
                instancesToDays(query(from, to), zone)
            }.getOrNull() ?: return@execute
            main.post { days = result; rev++ }
        }
    }

    private fun query(from: Long, to: Long): List<RawInstance> {
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from)
            ContentUris.appendId(it, to)
        }.build()
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.STATUS,
            CalendarContract.Instances.SELF_ATTENDEE_STATUS,
        )
        val rows = ArrayList<RawInstance>()
        app.contentResolver.query(uri, projection, null, null, CalendarContract.Instances.BEGIN + " ASC")?.use { c ->
            while (c.moveToNext()) {
                val cancelled = c.getInt(6) == CalendarContract.Events.STATUS_CANCELED ||
                    c.getInt(7) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED
                rows += RawInstance(c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3), c.getInt(4) == 1, c.getInt(5), cancelled)
            }
        }
        return rows
    }
}

/** Opens this app's page in Android settings, where Calendar can be allowed after it was refused. */
fun openAppSettings(context: Context) {
    val intent = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        .setData(android.net.Uri.fromParts("package", context.packageName, null))
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
