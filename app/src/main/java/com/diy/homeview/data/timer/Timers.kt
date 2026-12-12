package com.diy.homeview.data.timer

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One countdown. While running, [startedAtElapsedMs] is the SystemClock.elapsedRealtime() when it started or
 * resumed and [remainingAtStartMs] is what was left then. While paused it is null.
 */
data class TimerItem(
    val id: Int,
    val totalMs: Long,
    val remainingAtStartMs: Long,
    val startedAtElapsedMs: Long?,
    val finished: Boolean = false,
) {
    val running: Boolean get() = startedAtElapsedMs != null

    fun remainingMs(nowElapsedMs: Long): Long =
        if (startedAtElapsedMs != null) (remainingAtStartMs - (nowElapsedMs - startedAtElapsedMs)).coerceAtLeast(0L) else remainingAtStartMs
}

/** What the timer alarm does when time is up. */
object TimerAlert {
    const val SOUND = 0
    const val VIBRATE = 1
    const val BOTH = 2
}

/**
 * Local timers. With a [context] they are saved on every change and restored on start (see [TimerStore]), and a
 * foreground service ([TimerService]) keeps the process alive and shows a countdown notification while one runs or rings.
 * Without a context (sample data, previews) they live in memory only.
 */
class TimerRepository(private val context: Context? = null) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val state = MutableStateFlow<List<TimerItem>>(if (context != null) TimerStorage.load(context) else emptyList())
    val timers: StateFlow<List<TimerItem>> = state.asStateFlow()
    private var nextId = (state.value.maxOfOrNull { it.id } ?: 0) + 1

    /** Set by the app: what the alarm does, a [TimerAlert] value. */
    @Volatile var alertMode: () -> Int = { TimerAlert.SOUND }

    /** Set by the app: three long buzzes. */
    @Volatile var vibrate: () -> Unit = {}

    init {
        // Save every change, and start or stop the notification service to match.
        if (context != null) {
            scope.launch {
                state.drop(1).collect { list ->
                    TimerStorage.save(context, list)
                    TimerService.sync(context, list.isNotEmpty())
                    TimerAlarm.sync(context, list)
                    if (list.none { it.finished }) TimerAlarm.clearTimeIsUp(context)
                }
            }
            TimerService.sync(context, state.value.isNotEmpty())
            TimerAlarm.sync(context, state.value)
        }
        // Wake up only when a running timer is due to finish; with nothing running there are no wake-ups at all.
        scope.launch {
            state.collectLatest {
                while (true) {
                    val now = SystemClock.elapsedRealtime()
                    val next = state.value.filter { it.running }.minOfOrNull { it.remainingMs(now) } ?: break
                    delay(next + 5)
                    tick()
                }
            }
        }
    }

    /** Starts the one timer (any earlier one is replaced). */
    fun start(totalMs: Long): Int {
        val item = TimerItem(nextId++, totalMs, totalMs, SystemClock.elapsedRealtime())
        state.value = listOf(item)
        return item.id
    }

    /** Changes the length of a paused timer (the wheel was turned while it was paused). */
    fun setRemaining(id: Int, ms: Long) {
        change(id) { if (!it.running && !it.finished) it.copy(totalMs = ms, remainingAtStartMs = ms) else it }
    }

    fun pause(id: Int) {
        val now = SystemClock.elapsedRealtime()
        change(id) { if (it.running) it.copy(remainingAtStartMs = it.remainingMs(now), startedAtElapsedMs = null) else it }
    }

    fun resume(id: Int) {
        val now = SystemClock.elapsedRealtime()
        change(id) { if (!it.running && !it.finished) it.copy(startedAtElapsedMs = now) else it }
    }

    /** Stops and removes a timer (also used to dismiss one that has finished). */
    fun cancel(id: Int) = state.update { list -> list.filterNot { it.id == id } }

    /** A saved repository lives as long as the process (see [TimerStore]); only an in-memory one is stopped here. */
    fun close() { if (context == null) scope.cancel() }

    private fun change(id: Int, transform: (TimerItem) -> TimerItem) =
        state.update { list -> list.map { if (it.id == id) transform(it) else it } }

    /** Finishes (and rings) any timer that is due. Called by the alarm when it wakes the app at a timer's end. */
    fun checkDue() = tick()

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        var someFinished = false
        state.update { list ->
            someFinished = false
            list.map { t ->
                if (t.running && t.remainingMs(now) <= 0L) {
                    someFinished = true
                    t.copy(remainingAtStartMs = 0L, startedAtElapsedMs = null, finished = true)
                } else {
                    t
                }
            }
        }
        if (someFinished) {
            beep()
            context?.let { TimerAlarm.showTimeIsUp(it) }
        }
    }

    /** When a timer finishes: three beeps, three buzzes, or both, as chosen. */
    private fun beep() {
        val mode = alertMode()
        if (mode != TimerAlert.SOUND) vibrate()
        if (mode == TimerAlert.VIBRATE) return
        scope.launch {
            val tone = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, 80) }.getOrNull() ?: return@launch
            repeat(3) {
                tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 700)
                delay(1000)
            }
            tone.release()
        }
    }
}
