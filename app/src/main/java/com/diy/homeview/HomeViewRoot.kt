package com.diy.homeview

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.view.Surface
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.diy.homeview.data.AppData
import com.diy.homeview.BuildConfig
import com.diy.homeview.data.LocalAppData
import com.diy.homeview.data.calendar.DeviceCalendarRepository
import com.diy.homeview.dev.AppSettings
import com.diy.homeview.edition.Edition
import com.diy.homeview.dev.DevPanel
import com.diy.homeview.dev.FpsCounter
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.dev.devHotCorner
import com.diy.homeview.nav.AppRoot
import com.diy.homeview.nav.ClockCall
import com.diy.homeview.screens.faces.FaceId
import com.diy.homeview.screens.onboarding.Onboarding
import com.diy.homeview.screens.standby.StandbyScreen
import com.diy.homeview.ui.canvas.DesignCanvas
import com.diy.homeview.ui.display.ChargingIntro
import com.diy.homeview.ui.display.DisplayDebug
import com.diy.homeview.ui.display.DisplayMode
import com.diy.homeview.ui.display.LocalDisplayState
import com.diy.homeview.ui.display.TouchClock
import com.diy.homeview.ui.display.displayEffects
import com.diy.homeview.ui.display.currentChargeState
import com.diy.homeview.ui.display.rememberChargeState
import com.diy.homeview.ui.display.rememberDisplayState
import com.diy.homeview.ui.kit.LocalPermissionAsk
import com.diy.homeview.ui.kit.LocalSceneBackdrop
import com.diy.homeview.ui.kit.PermissionAsk
import com.diy.homeview.ui.kit.PermissionExplainer
import com.diy.homeview.ui.kit.PermissionKind
import com.diy.homeview.ui.kit.OverlayHost
import com.diy.homeview.ui.kit.SceneBackdrop
import com.diy.homeview.ui.kit.SceneBackdropState
import com.diy.homeview.ui.kit.underOverlay
import com.diy.homeview.ui.theme.HomeViewTheme
import com.diy.homeview.ui.theme.HvColors
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.theme.HvMotion

/**
 * Where the UI is shown: the normal activity, or the screen saver (Android "Screen saver while charging", our version
 * of a charging display). The few things that differ between the two live here.
 */
interface HomeViewHost {
    val isDream: Boolean

    /** 0..1, or a negative value to give control back to the system. */
    fun setBrightness(value: Float)

    /** Keep the screen on (only wanted while charging). The screen saver already keeps it on. */
    fun setKeepScreenOn(on: Boolean)

    /** Leave the screen saver (does nothing in the activity). */
    fun exit()

    /**
     * Private mode: ask for the PIN or fingerprint, then run [onUnlocked]. The screen saver cannot unlock by itself,
     * so it just ends and leaves the lock screen to Android.
     */
    fun requestUnlock(onUnlocked: () -> Unit) = exit()

    /**
     * May the display turn upright with the phone (D17)? Only the faces and the home screen have upright layouts so
     * far; the apps keep to landscape until theirs are built. The screen saver cannot choose (does nothing).
     */
    fun setUprightAllowed(allowed: Boolean) = Unit
}

/** The activity host: brightness and keep-on go to its window. */
class ActivityHost(
    private val activity: android.app.Activity,
    /** Settings > Night and screen care: may the display show over the lock screen while charging. */
    private val overLockAllowed: () -> Boolean = { true },
) : HomeViewHost {
    private val window: Window get() = activity.window
    override val isDream = false

    override fun setBrightness(value: Float) {
        if (window.attributes.screenBrightness != value) window.attributes = window.attributes.apply { screenBrightness = value }
    }

    /**
     * Called with "on a charger". While charging Vibe is a standby display: the screen stays on, and when it was opened
     * (by a routine, a shortcut) while the phone is locked it shows over the lock screen instead of waiting for an unlock.
     * Off the charger it is a normal app again: the screen may sleep and the lock screen covers it.
     */
    override fun setKeepScreenOn(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val overLock = on && overLockAllowed()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            activity.setShowWhenLocked(overLock)
        } else {
            @Suppress("DEPRECATION")
            if (overLock) window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED) else window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
    }

    override fun exit() = Unit

    override fun setUprightAllowed(allowed: Boolean) {
        // Follows the phone and its auto-rotate switch; landscape only (either way round) while an app is open.
        val wanted = if (allowed) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
        if (activity.requestedOrientation != wanted) activity.requestedOrientation = wanted
    }

    override fun requestUnlock(onUnlocked: () -> Unit) {
        val keyguard = activity.getSystemService(android.app.KeyguardManager::class.java)
        if (keyguard == null || !keyguard.isKeyguardLocked) return onUnlocked()
        keyguard.requestDismissKeyguard(
            activity,
            object : android.app.KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = onUnlocked()
            },
        )
    }
}

/** The whole HomeView UI, the same in the activity and in the screen saver. */
@Composable
fun HomeViewRoot(host: HomeViewHost) {
    val appContext = LocalContext.current.applicationContext
    val settings = remember { AppSettings.from(appContext) }
    // Every HvMotion spring follows lite mode without the screens passing it. A plain write while composing, so
    // the very first springs already use the right setting (a SideEffect would run after the first frame).
    HvMotion.liteMode = !settings.blurEnabled
    // The system's "remove animations" (animator scale 0): our own decorative loops stop. Read again on every return.
    HvMotion.reduceMotion = rememberReduceMotion()
    val scope = rememberCoroutineScope()

    // Sample data (offline) or live Spotify, weather and calendar. The developer panel switch decides.
    val appData = remember(settings.useSampleData) {
        if (settings.useSampleData) AppData.sample(scope) else AppData.live(appContext)
    }
    remember(appData, settings) {
        appData.timers.alertMode = { settings.timerAlert }
        appData.timers.vibrate = { vibrateThreeTimes(appContext) }
    }
    DisposableEffect(appData) { onDispose { appData.close() } }

    // Pause Spotify polling and the calendar watcher while the app is in the background.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(appData, lifecycleOwner) {
        val device = appData.calendar as? DeviceCalendarRepository
        fun front() {
            appData.nowPlaying.setActive(true)
            appData.weather.setActive(true)
            device?.start()
        }
        fun back() {
            appData.nowPlaying.setActive(false)
            appData.weather.setActive(false)
            device?.stop()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> front()
                Lifecycle.Event.ON_STOP -> back()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        // A screen saver is attached after its lifecycle has already started.
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) front()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            back()
        }
    }

    var showDevPanel by remember { mutableStateOf(false) }

    // Bluetooth (Buds tile, personal build) is asked from the explanation sheet; the reader starts on the next resume.
    val budsPermission = if (!host.isDream) {
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    } else {
        null
    }
    // Permissions are asked when the user reaches what needs them, after a short explanation (DESIGN §9), never at launch.
    var asking by remember { mutableStateOf<PermissionKind?>(null) }
    var lastAsked by remember { mutableStateOf(PermissionKind.Calendar) }
    var askedAt by remember { mutableStateOf(0L) }
    val permissionAsk = remember { PermissionAsk { kind -> lastAsked = kind; asking = kind } }
    // Private mode: over the lock screen, personal details hide and apps ask for the unlock first (D16).
    val privacy = com.diy.homeview.ui.display.rememberPrivacy(host::requestUnlock)
    val calendarPermission = if (!host.isDream) {
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) {
                (appData.calendar as? DeviceCalendarRepository)?.start()
            } else if (android.os.SystemClock.elapsedRealtime() - askedAt < 400) {
                // Android answered at once without showing its dialog: it will not ask again, so open the app's settings.
                com.diy.homeview.data.calendar.openAppSettings(appContext)
            }
        }
    } else {
        null
    }
    // Weather where you are (D19): approximate location, asked from the Weather screen.
    val locationPermission = if (!host.isDream) {
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) {
                appData.weather.refreshNow()
            } else if (android.os.SystemClock.elapsedRealtime() - askedAt < 400) {
                com.diy.homeview.data.calendar.openAppSettings(appContext)
            }
        }
    } else {
        null
    }
    // The timer notification (a running timer's countdown) needs the Notifications permission on Android 13+; asked the
    // first time a timer starts.
    val notificationPermission = if (!host.isDream && Build.VERSION.SDK_INT >= 33) {
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    } else {
        null
    }
    val timerList by appData.timers.timers.collectAsState()
    LaunchedEffect(timerList.isNotEmpty()) {
        val missing = ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (notificationPermission != null && timerList.isNotEmpty() && missing) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    // Night look, Standby and the pixel shift (see ui/display). One place decides the mode.
    val touchClock = remember { TouchClock() }
    // The one background behind every page (docs/DESIGN.md §5).
    val backdrop = remember { SceneBackdropState() }
    val display = rememberDisplayState(touchClock, settings)
    SideEffect {
        // Lower brightness in the dark and in Standby; a negative value gives control back to the system.
        host.setBrightness(
            when (display.mode) {
                DisplayMode.Standby -> 0.05f
                DisplayMode.Night -> 0.15f
                DisplayMode.Normal -> WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            },
        )
    }
    // Standby: Spotify is checked every 15 s while a song plays, every 60 s otherwise, then full pace on wake.
    val playing by appData.nowPlaying.nowPlaying.collectAsState()
    LaunchedEffect(appData, display.mode, playing != null) {
        appData.nowPlaying.setPollInterval(
            if (display.mode == DisplayMode.Standby) (if (playing != null) 15_000L else 60_000L) else null,
        )
    }

    // Charging: the screen stays on only while on a charger (so an unplugged phone can sleep), and plugging in plays a
    // short "light sweep" hello. The screen saver plays it every time it starts.
    val charge by rememberChargeState()
    LaunchedEffect(charge.charging, settings.showOverLock) { host.setKeepScreenOn(charge.charging) }
    // The hello has to be there from the very first frame, or the face shows for a moment and then jumps to black.
    // So it is decided before anything is drawn: when the app opens (or the screen saver starts) on a charger, the
    // screen starts black and the band reveals the face. Starting with the first composition covers a fresh start;
    // the lifecycle observer below covers coming back to the front after the charger went in while we were away.
    // Saved across a recreation (a system theme or language change), so the hello does not play again for nothing.
    //
    // Charging starting always lands on the clock face (ClockCall), never on the app screen that was left open.
    val clockCall = remember { ClockCall() }
    val showClock = { animate: Boolean ->
        settings.updateFaceIndex(FaceId.Clock.ordinal)
        clockCall.ask(animate)
    }
    var showIntro by rememberSaveable {
        val onCharger = host.isDream || charge.charging
        // A fresh start on a charger (the smart start, the screen saver) is already on the face: pick the Clock face
        // before it is built, so it is there from the first frame.
        if (onCharger) settings.updateFaceIndex(FaceId.Clock.ordinal)
        mutableStateOf(onCharger)
    }
    var introCover by rememberSaveable { mutableStateOf(true) }
    var wasCharging by rememberSaveable { mutableStateOf(charge.charging) }
    var chargingAtStop by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> chargingAtStop = currentChargeState(appContext).charging
                Lifecycle.Event.ON_START -> if (currentChargeState(appContext).charging && !chargingAtStop && !showIntro) {
                    introCover = true
                    showIntro = true
                    showClock(false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Plugged in while Vibe is on screen: nothing to hide, so the light just passes over it (no black), while an open
    // app closes to the clock face with the usual motion.
    LaunchedEffect(charge.charging) {
        if (charge.charging && !wasCharging && !showIntro) {
            introCover = false
            showIntro = true
            showClock(true)
        }
        wasCharging = charge.charging
    }
    // The USB port is at the bottom of the phone, so in landscape it is on the right when the display is rotated 90.
    @Suppress("DEPRECATION")
    val portOnRight = (appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation == Surface.ROTATION_90

    HomeViewTheme {
        // This build's extra data (personal build: Buds reader, Ride Home fares; Play build: nothing).
        Edition.Provide(appContext, settings.useSampleData) {
        CompositionLocalProvider(
            LocalAppSettings provides settings,
            LocalAppData provides appData,
            LocalDisplayState provides display,
            LocalSceneBackdrop provides backdrop,
            LocalPermissionAsk provides permissionAsk,
            com.diy.homeview.ui.display.LocalPrivacy provides privacy,
        ) {
            // The hot corner is measured from the real screen corner, outside the canvas, so it still
            // works when the canvas is letterboxed (e.g. on a long phone screen).
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (BuildConfig.DEBUG) Modifier.devHotCorner { showDevPanel = true } else Modifier)
                    .then(if (host.isDream) Modifier.dreamExitSwipe(touchClock, host::exit) else Modifier),
            ) {
                DesignCanvas(letterboxColor = HvColors.background) {
                    // The backdrop sits outside the pixel shift: only content drifts, so no strip of black ever shows at an edge.
                    // At night the backdrop and the glass windows of it fade to black; only the content keeps the red filter.
                    val nightDim = animateFloatAsState(if (display.night) 1f else 0f, HvMotion.night(), label = "nightDim")
                    SideEffect { backdrop.nightDim = { nightDim.value } }
                    SceneBackdrop(backdrop, Modifier.underOverlay(showDevPanel || asking != null || (!host.isDream && !settings.onboarded)))
                    Box(Modifier.fillMaxSize().displayEffects(shift = settings.pixelShift && touchClock.onFace, night = display.night)) {
                        AppRoot(
                            Modifier.underOverlay(showDevPanel || asking != null || (!host.isDream && !settings.onboarded)),
                            touchClock,
                            onUprightAllowed = host::setUprightAllowed,
                            clockCall = clockCall,
                        )

                        // Above the app, below the FPS counter and the developer panel.
                        StandbyScreen(
                            visible = display.mode == DisplayMode.Standby,
                            onWake = {
                                DisplayDebug.forceStandby = false
                                touchClock.touch()
                            },
                        )

                        if (showIntro) {
                            ChargingIntro(level = charge.level, fromRight = portOnRight, cover = introCover, onDone = { showIntro = false })
                        }

                        if (settings.showFps) {
                            FpsCounter(
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(HvDimens.gridMargin),
                            )
                        }

                        // First run: the welcome cards, in the app only (the screen saver never shows them).
                        if (!host.isDream && !settings.onboarded) {
                            Onboarding(onDone = settings::finishOnboarding)
                        }

                        OverlayHost(visible = asking != null) {
                            PermissionExplainer(
                                kind = lastAsked,
                                canAsk = calendarPermission != null,
                                onContinue = {
                                    asking = null
                                    askedAt = android.os.SystemClock.elapsedRealtime()
                                    when (lastAsked) {
                                        PermissionKind.Calendar -> calendarPermission?.launch(Manifest.permission.READ_CALENDAR)
                                        PermissionKind.Bluetooth -> budsPermission?.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                        PermissionKind.Location -> locationPermission?.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                        PermissionKind.ExactAlarm -> runCatching {
                                            appContext.startActivity(
                                                android.content.Intent(
                                                    android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                                    android.net.Uri.parse("package:" + appContext.packageName),
                                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                            )
                                        }
                                    }
                                },
                                onClose = { asking = null },
                            )
                        }

                        OverlayHost(visible = showDevPanel) {
                            DevPanel(
                                settings = settings,
                                onClose = { showDevPanel = false },
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

/**
 * In the screen saver there is no back button, so a swipe up from the bottom band of the face leaves it (the same
 * band that goes back inside the apps; on the face it does nothing else). Watches without consuming.
 */
private fun Modifier.dreamExitSwipe(touchClock: TouchClock, exit: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!touchClock.onFace || down.position.y < size.height - 150.dp.toPx()) return@awaitEachGesture
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            if (down.position.y - change.position.y > 100.dp.toPx()) {
                exit()
                break
            }
        }
    }
}

/** True when the system animation scale is 0 (Settings > Accessibility > Remove animations). Re-read on resume. */
@Composable
private fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    fun read() = android.provider.Settings.Global.getFloat(
        context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
    ) == 0f
    var off by remember { mutableStateOf(read()) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) off = read() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return off
}

/** Three long buzzes, for a timer that finishes while the sound is off. */
internal fun vibrateThreeTimes(context: Context) {
    val vibrator = context.getSystemService(android.os.Vibrator::class.java) ?: return
    val effect = android.os.VibrationEffect.createWaveform(longArrayOf(0, 700, 400, 700, 400, 700), -1)
    // Marked as an alarm. Without a usage Android treats the buzz as "media/unknown", which is the lowest priority: a
    // touch haptic or the phone's own sound-mode and touch-feedback settings can cut it, most often while the app is
    // in front and being touched. An alarm vibration is not cut by those and is allowed in silent and do-not-disturb.
    val alarm = android.media.AudioAttributes.Builder()
        .setUsage(android.media.AudioAttributes.USAGE_ALARM)
        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    @Suppress("DEPRECATION")
    vibrator.vibrate(effect, alarm)
}
