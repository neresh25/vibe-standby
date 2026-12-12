package com.diy.homeview.dev

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.diy.homeview.screens.faces.ClockFaceStyle
import com.diy.homeview.screens.faces.ClockOptions
import com.diy.homeview.screens.faces.ClockSwatches
import com.diy.homeview.screens.faces.ClockVariant
import com.diy.homeview.screens.faces.FaceId

/**
 * App-wide switches controlled from the developer panel. Saved in SharedPreferences.
 * Pass prefs = null for previews (nothing is saved).
 */
class AppSettings(private val prefs: SharedPreferences?) {

    /** Turns off glass blur, refraction and the softer motion, for slow devices. Off by default on every version. */
    var liteMode by mutableStateOf(
        prefs?.getBoolean(KEY_LITE, false)
            ?: false,
    )
        private set

    /** true = sample data adapters, false = real adapters (Spotify, Weather). */
    var useSampleData by mutableStateOf(prefs?.getBoolean(KEY_SAMPLE, false) ?: false)
        private set

    var showFps by mutableStateOf(prefs?.getBoolean(KEY_FPS, false) ?: false)
        private set

    /** Home face Now Playing tile look: 0 = art fills the tile, 1 = words left and tall art right, 2 = small art top right, words full width. */
    var nowPlayingView by mutableIntStateOf(prefs?.getInt(KEY_NP_VIEW, 0) ?: 0)
        private set

    fun updateNowPlayingView(value: Int) {
        nowPlayingView = value
        prefs?.edit()?.putInt(KEY_NP_VIEW, value)?.apply()
    }

    /** Red night look when the room is dark (light sensor, or 10 PM to 6 AM without one). */
    var nightModeAuto by mutableStateOf(prefs?.getBoolean(KEY_NIGHT, true) ?: true)
        private set

    /** Dim moving clock on black after a while without a touch. */
    var standbyEnabled by mutableStateOf(prefs?.getBoolean(KEY_STANDBY, true) ?: true)
        private set

    /** Minutes without a touch before Standby, in a lit room. (In a dark room it is 2 minutes.) */
    var standbyMinutes by mutableIntStateOf(prefs?.getInt(KEY_STANDBY_MIN, 10) ?: 10)
        private set

    /** The face drifts a few pixels, one step a minute, so no pixel shows the same thing for hours. */
    var pixelShift by mutableStateOf(prefs?.getBoolean(KEY_SHIFT, true) ?: true)
        private set

    /** The right half of the Clock face (picked in the Clock editor): 0 = just the clock, 1 = Up Next, 2 = weather and Up Next. */
    var faceWidgetsMode by mutableIntStateOf((prefs?.getInt(KEY_FACE_WIDGETS_MODE, 2) ?: 2).coerceIn(0, 2))
        private set

    /** Show weather in °F instead of °C. Sri Lanka uses °C, so this is off by default. */
    var useFahrenheit by mutableStateOf(prefs?.getBoolean(KEY_FAHRENHEIT, false) ?: false)
        private set

    fun updateUseFahrenheit(value: Boolean) {
        useFahrenheit = value
        prefs?.edit()?.putBoolean(KEY_FAHRENHEIT, value)?.apply()
    }

    /** Timer alarm: 0 = beeping sound, 1 = vibration only, 2 = both (see TimerAlert). */
    var timerAlert by mutableIntStateOf(prefs?.getInt(KEY_TIMER_ALERT, 0) ?: 0)
        private set

    fun updateTimerAlert(value: Int) {
        timerAlert = value
        prefs?.edit()?.putInt(KEY_TIMER_ALERT, value)?.apply()
    }

    /** Behind the faces and the home screen: 0 = Ambient (soft colours), 1 = the user's photo, 2 = pure black (docs/DESIGN.md §5.2). */
    var backgroundMode by mutableIntStateOf((prefs?.getInt(KEY_BACKGROUND, 0) ?: 0).coerceIn(0, 2))
        private set

    /** The first-run welcome has been seen (or skipped). */
    var onboarded by mutableStateOf(prefs?.getBoolean(KEY_ONBOARDED, false) ?: true)
        private set

    fun finishOnboarding() {
        onboarded = true
        prefs?.edit()?.putBoolean(KEY_ONBOARDED, true)?.apply()
    }

    /** The "ring right on time" (exact alarms) explanation was shown once, at the first timer: never again. */
    var exactAlarmAsked by mutableStateOf(prefs?.getBoolean(KEY_EXACT_ASKED, false) ?: true)
        private set

    /** The "weather where you are" explanation was shown once, the first time Weather opened: never again by itself. */
    var locationAsked by mutableStateOf(prefs?.getBoolean(KEY_LOCATION_ASKED, false) ?: true)
        private set

    fun markLocationAsked() {
        locationAsked = true
        prefs?.edit()?.putBoolean(KEY_LOCATION_ASKED, true)?.apply()
    }

    fun markExactAlarmAsked() {
        exactAlarmAsked = true
        prefs?.edit()?.putBoolean(KEY_EXACT_ASKED, true)?.apply()
    }

    /** When the background photo was last replaced: part of its scene key, so a new photo fades in. */
    var backgroundPhotoStamp by mutableStateOf(prefs?.getLong(KEY_BACKGROUND_PHOTO, 0L) ?: 0L)
        private set

    fun updateBackgroundPhotoStamp(value: Long) {
        backgroundPhotoStamp = value
        prefs?.edit()?.putLong(KEY_BACKGROUND_PHOTO, value)?.apply()
    }

    fun updateBackgroundMode(value: Int) {
        backgroundMode = value.coerceIn(0, 2)
        prefs?.edit()?.putInt(KEY_BACKGROUND, backgroundMode)?.apply()
    }

    /** Converts a Celsius value to the unit chosen above. */
    fun temp(celsius: Int): Int = if (useFahrenheit) Math.round(celsius * 9f / 5f + 32f) else celsius

    init {
        if (prefs != null && !prefs.contains(KEY_MIGRATED)) migrateFromTwoClockFaces(prefs)
        // The Info face was removed (2026-11-18), which moved Home from face number 2 to 1: carry its colour over once.
        if (prefs != null && !prefs.contains(KEY_INFO_REMOVED)) {
            prefs.edit()
                .putInt("$KEY_VARIANT${FaceId.HomeModular.ordinal}", prefs.getInt("${KEY_VARIANT}2", 0))
                .putBoolean(KEY_INFO_REMOVED, true)
                .apply()
        }
    }

    /** Index of the face shown on the pager (FaceId ordinal). Saved by the face's name. */
    var faceIndex by mutableIntStateOf(
        FaceId.entries.indexOfFirst { it.name == prefs?.getString(KEY_FACE_ID, null) }.coerceAtLeast(0),
    )
        private set

    /** Chosen colour variant per face, indexed by FaceId ordinal. (Clock does not use this, see [clockVariant].) */
    private val faceVariants = mutableStateListOf<Int>().apply {
        repeat(MAX_FACES) { add(prefs?.getInt("$KEY_VARIANT$it", 0) ?: 0) }
    }

    /** The Clock face's style (ClockFaceStyle ordinal). */
    var clockStyle by mutableIntStateOf((prefs?.getInt(KEY_CLOCK_STYLE, 0) ?: 0).coerceIn(0, ClockFaceStyle.entries.lastIndex))
        private set

    /** Each clock style remembers its own colour (index into ClockSwatches). */
    private val clockSwatches = mutableStateListOf<Int>().apply {
        repeat(ClockFaceStyle.entries.size) { style ->
            add((prefs?.getInt("$KEY_CLOCK_COLOR$style", DEFAULT_CLOCK_SWATCH[style]) ?: DEFAULT_CLOCK_SWATCH[style]).coerceIn(0, ClockSwatches.lastIndex))
        }
    }

    fun clockSwatchOf(style: Int): Int = clockSwatches.getOrElse(style) { 0 }

    /** Each clock style remembers its background, numbers colour and (Stacked, Shape, Outline) weight and shape: a packed ClockOptions. */
    private val clockOptions = mutableStateListOf<Int>().apply {
        repeat(ClockFaceStyle.entries.size) { style ->
            add(prefs?.getInt("$KEY_CLOCK_OPTS$style", ClockOptions.defaultFor(style)) ?: ClockOptions.defaultFor(style))
        }
    }

    fun clockOptionsOf(style: Int): Int = clockOptions.getOrElse(style) { ClockOptions.defaultFor(style) }

    /** Changes the options of the style that is currently chosen. */
    fun updateClockOptions(options: ClockOptions) {
        clockOptions[clockStyle] = options.pack()
        prefs?.edit()?.putInt("$KEY_CLOCK_OPTS$clockStyle", options.pack())?.apply()
    }

    /** Style and colour of the Clock face in one number (see ClockVariant). */
    fun clockVariant(): Int = ClockVariant.encode(clockStyle, clockSwatchOf(clockStyle), clockOptionsOf(clockStyle))

    fun updateClockStyle(style: Int) {
        clockStyle = style.coerceIn(0, ClockFaceStyle.entries.lastIndex)
        prefs?.edit()?.putInt(KEY_CLOCK_STYLE, clockStyle)?.apply()
    }

    /** Sets the colour of the style that is currently chosen. */
    fun updateClockSwatch(swatch: Int) {
        val value = swatch.coerceIn(0, ClockSwatches.lastIndex)
        clockSwatches[clockStyle] = value
        prefs?.edit()?.putInt("$KEY_CLOCK_COLOR$clockStyle", value)?.apply()
    }

    fun variantOf(faceIndex: Int): Int =
        if (faceIndex == FaceId.Clock.ordinal) clockVariant() else faceVariants.getOrElse(faceIndex) { 0 }

    fun updateFaceIndex(value: Int) {
        faceIndex = value
        FaceId.entries.getOrNull(value)?.let { prefs?.edit()?.putString(KEY_FACE_ID, it.name)?.apply() }
    }

    fun updateVariant(faceIndex: Int, variant: Int) {
        if (faceIndex !in 0 until MAX_FACES || faceIndex == FaceId.Clock.ordinal) return
        faceVariants[faceIndex] = variant
        prefs?.edit()?.putInt("$KEY_VARIANT$faceIndex", variant)?.apply()
    }

    /**
     * One-time move from the old four faces (Info, Big numerals, Embossed, Home) to the new three (Clock, Info,
     * Home): the face you had stays, a Big numerals or Embossed choice becomes the Clock face in that style and
     * colour, and the Info and Home colours move to their new positions.
     */
    private fun migrateFromTwoClockFaces(prefs: SharedPreferences) {
        if (!prefs.contains(KEY_FACE_OLD)) {
            // A fresh install has nothing to move: it starts on the Clock face.
            prefs.edit().putBoolean(KEY_MIGRATED, true).apply()
            return
        }
        val oldFace = prefs.getInt(KEY_FACE_OLD, 0)
        val oldInfo = prefs.getInt("${KEY_VARIANT_OLD}0", 0)
        val oldBig = prefs.getInt("${KEY_VARIANT_OLD}1", 0).coerceIn(0, 2) // green, coral, blue = swatches 0..2
        val oldEmbossed = prefs.getInt("${KEY_VARIANT_OLD}2", 0).coerceIn(0, 2) + 3 // pink, sky, sand = swatches 3..5
        val oldHome = prefs.getInt("${KEY_VARIANT_OLD}3", 0)
        val face = when (oldFace) {
            3 -> FaceId.HomeModular
            else -> FaceId.Clock
        }
        prefs.edit()
            .putString(KEY_FACE_ID, face.name)
            .putInt(KEY_CLOCK_STYLE, if (oldFace == 2) ClockFaceStyle.Embossed.ordinal else ClockFaceStyle.BigNumerals.ordinal)
            .putInt("$KEY_CLOCK_COLOR${ClockFaceStyle.BigNumerals.ordinal}", oldBig)
            .putInt("$KEY_CLOCK_COLOR${ClockFaceStyle.Embossed.ordinal}", oldEmbossed)
            .putInt("$KEY_VARIANT${FaceId.HomeModular.ordinal}", oldHome)
            .putBoolean(KEY_MIGRATED, true)
            .apply()
    }

    /**
     * Glass shows the blurred backdrop behind it. Works on every Android version (the blur is made on the CPU once per
     * scene, see ui/kit/FrostBlur.kt); only lite mode turns it off.
     */
    val glassEnabled: Boolean
        get() = !liteMode

    /** True when RenderEffect blurs (Android 12+) should be drawn: lyric lines, album-art backgrounds, overlays. */
    val blurEnabled: Boolean
        get() = !liteMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun updateLiteMode(value: Boolean) {
        liteMode = value
        prefs?.edit()?.putBoolean(KEY_LITE, value)?.apply()
    }

    fun updateUseSampleData(value: Boolean) {
        useSampleData = value
        prefs?.edit()?.putBoolean(KEY_SAMPLE, value)?.apply()
    }

    fun updateShowFps(value: Boolean) {
        showFps = value
        prefs?.edit()?.putBoolean(KEY_FPS, value)?.apply()
    }

    fun updateNightModeAuto(value: Boolean) {
        nightModeAuto = value
        prefs?.edit()?.putBoolean(KEY_NIGHT, value)?.apply()
    }

    fun updateStandbyEnabled(value: Boolean) {
        standbyEnabled = value
        prefs?.edit()?.putBoolean(KEY_STANDBY, value)?.apply()
    }

    fun updateFaceWidgetsMode(value: Int) {
        faceWidgetsMode = value.coerceIn(0, 2)
        prefs?.edit()?.putInt(KEY_FACE_WIDGETS_MODE, faceWidgetsMode)?.apply()
    }

    fun updatePixelShift(value: Boolean) {
        pixelShift = value
        prefs?.edit()?.putBoolean(KEY_SHIFT, value)?.apply()
    }

    /** While charging, Vibe may show over the lock screen (calendar and music are then visible without unlocking). */
    var showOverLock by mutableStateOf(prefs?.getBoolean(KEY_OVER_LOCK, true) ?: true)
        private set

    fun updateShowOverLock(value: Boolean) {
        showOverLock = value
        prefs?.edit()?.putBoolean(KEY_OVER_LOCK, value)?.apply()
    }

    /** Personal build: open Vibe when charging starts (full screen only when the phone is not in use; see SmartStart). */
    var openOnCharge by mutableStateOf(prefs?.getBoolean(KEY_OPEN_ON_CHARGE, true) ?: true)
        private set

    fun updateOpenOnCharge(value: Boolean) {
        openOnCharge = value
        prefs?.edit()?.putBoolean(KEY_OPEN_ON_CHARGE, value)?.apply()
    }

    /** Now Playing: a small clock at the top left (the clock button in the top-right pill turns it on and off). */
    var npClock by mutableStateOf(prefs?.getBoolean(KEY_NP_CLOCK, false) ?: false)
        private set

    fun updateNpClock(value: Boolean) {
        npClock = value
        prefs?.edit()?.putBoolean(KEY_NP_CLOCK, value)?.apply()
    }

    companion object {
        private const val KEY_NP_CLOCK = "np_clock"
        private const val KEY_NIGHT = "night_mode_auto"
        private const val KEY_STANDBY = "standby_enabled"
        private const val KEY_STANDBY_MIN = "standby_minutes"
        private const val KEY_SHIFT = "pixel_shift"
        private const val KEY_OVER_LOCK = "show_over_lock"
        private const val KEY_OPEN_ON_CHARGE = "open_on_charge"
        private const val KEY_FACE_WIDGETS_MODE = "face_widgets_mode"
        private const val KEY_LITE = "lite_mode"
        private const val KEY_SAMPLE = "use_sample_data"
        private const val KEY_NP_VIEW = "np_view"
        private const val KEY_FPS = "show_fps"
        private const val KEY_FAHRENHEIT = "use_fahrenheit"
        private const val KEY_TIMER_ALERT = "timer_alert"
        private const val KEY_BACKGROUND = "background_mode"
        private const val KEY_ONBOARDED = "onboarded"
        private const val KEY_EXACT_ASKED = "exact_alarm_asked"
        private const val KEY_LOCATION_ASKED = "location_asked"
        private const val KEY_BACKGROUND_PHOTO = "background_photo_stamp"
        private const val KEY_FACE_OLD = "face_index"
        private const val KEY_VARIANT_OLD = "face_variant_"
        private const val KEY_FACE_ID = "face_id"
        private const val KEY_VARIANT = "fv2_"
        private const val KEY_CLOCK_STYLE = "clock_style"
        private const val KEY_CLOCK_COLOR = "clock_color_"
        private const val KEY_MIGRATED = "faces_v2_migrated"

        /** First colour of each clock style: green, pink, sky, black. */
        private val DEFAULT_CLOCK_SWATCH = intArrayOf(0, 3, 4, 7, 3, 0, 2)
        private const val KEY_CLOCK_OPTS = "clock_opts_"
        private const val MAX_FACES = 8
        private const val KEY_INFO_REMOVED = "info_face_removed"

        @Volatile private var shared: AppSettings? = null

        /** One instance for the whole process, so the app and the screen saver share every choice. */
        fun from(context: Context): AppSettings = shared ?: synchronized(this) {
            shared ?: AppSettings(context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)).also { shared = it }
        }
    }
}

val LocalAppSettings = staticCompositionLocalOf { AppSettings(null) }
