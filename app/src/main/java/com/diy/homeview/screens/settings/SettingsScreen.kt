package com.diy.homeview.screens.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.diy.homeview.BuildConfig
import com.diy.homeview.R
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.canvas.LocalCanvas
import com.diy.homeview.ui.kit.Atmosphere
import com.diy.homeview.ui.kit.BackgroundPhoto
import com.diy.homeview.ui.kit.GlassBackdropHost
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.HvSegmented
import com.diy.homeview.ui.kit.HvSwitch
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.ui.kit.PillButton
import com.diy.homeview.ui.kit.PillStyle
import com.diy.homeview.ui.kit.ProvideScene
import com.diy.homeview.ui.kit.Scene
import com.diy.homeview.ui.kit.SceneKind
import com.diy.homeview.ui.kit.ScreenHeader
import com.diy.homeview.ui.kit.staggerIn
import com.diy.homeview.ui.theme.Appearance
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.theme.HvLayout
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType
import kotlinx.coroutines.launch

/** A calm graphite, so the coloured controls and the glass read clearly. */
private val SettingsSeed = Color(0xFF4A5260)

/** Cards never get wider than this: a settings line should be read in one glance. */
private val MaxCardWidth = 980.dp

/**
 * Every setting a user needs, on one screen (it used to live in a hidden developer panel). Reached from the gear in the
 * home-screen dock. Glass cards over the app's backdrop, one per topic; back like every other screen.
 */
@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val settings = LocalAppSettings.current
    val canvas = LocalCanvas.current
    val side = canvas.side(HvDimens.contentMargin)

    ProvideScene(Scene(SceneKind.Atmosphere, Appearance.Dark, SettingsSeed)) {
        GlassBackdropHost(
            background = { Atmosphere(SettingsSeed, Appearance.Dark) },
            modifier = modifier.pointerInput(Unit) { detectTapGestures { } },
        ) {
            // The scrolling area stops above the back band, so a scroll is never taken for a swipe back.
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(bottom = HvLayout.backBand)
                    // Content fades out over the last 64 dp instead of being cut off at the edge.
                    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val fade = 64.dp.toPx() / size.height
                        drawRect(
                            androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black, (1f - fade) to Color.Black, 1f to Color.Transparent),
                            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                        )
                    }
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = side)
                    .padding(top = canvas.top(HvLayout.headerTop), bottom = HvSpace.s32),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(HvSpace.s24),
            ) {
                ScreenHeader(
                    eyebrow = stringResource(R.string.settings_eyebrow),
                    title = stringResource(R.string.settings_title),
                    modifier = Modifier.widthIn(max = MaxCardWidth).fillMaxWidth(),
                )

                Card(stringResource(R.string.settings_section_look), 0) {
                    BackgroundRow()
                    SwitchRow(stringResource(R.string.settings_fahrenheit), null, settings.useFahrenheit, settings::updateUseFahrenheit)
                }
                Card(stringResource(R.string.settings_section_night), 1) {
                    SwitchRow(stringResource(R.string.settings_night_auto), stringResource(R.string.settings_night_auto_hint), settings.nightModeAuto, settings::updateNightModeAuto)
                    SwitchRow(stringResource(R.string.settings_dim_clock), stringResource(R.string.settings_dim_clock_hint), settings.standbyEnabled, settings::updateStandbyEnabled)
                    SwitchRow(stringResource(R.string.settings_pixel_shift), stringResource(R.string.settings_pixel_shift_hint), settings.pixelShift, settings::updatePixelShift)
                    SwitchRow(stringResource(R.string.settings_over_lock), stringResource(R.string.settings_over_lock_hint), settings.showOverLock, settings::updateShowOverLock)
                }
                Card(stringResource(R.string.settings_section_timer), 2) {
                    Label(stringResource(R.string.settings_timer_alert))
                    HvSegmented(
                        options = listOf(
                            stringResource(R.string.settings_timer_sound),
                            stringResource(R.string.settings_timer_vibrate),
                            stringResource(R.string.settings_timer_both),
                        ),
                        selected = settings.timerAlert,
                        onSelect = settings::updateTimerAlert,
                    )
                    ExactAlarmRow()
                }
                Card(stringResource(R.string.settings_section_start), 3) { StartOnChargeRow() }
                Card(stringResource(R.string.settings_section_music), 4) { MusicAccessRow() }
                Card(stringResource(R.string.settings_section_about), 5) {
                    Hint(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME))
                }
            }
        }
    }
}

@Composable
private fun Card(title: String, index: Int, content: @Composable ColumnScope.() -> Unit) {
    GlassTile(Modifier.widthIn(max = MaxCardWidth).fillMaxWidth().staggerIn(index)) {
        Column(Modifier.padding(HvSpace.s32), verticalArrangement = Arrangement.spacedBy(HvSpace.s16)) {
            Text(
                title.uppercase(),
                style = HvType.eyebrow.copy(color = LocalRoles.current.inkSecondary),
                modifier = Modifier.semantics { heading() },
            )
            content()
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = HvType.headline.copy(color = LocalRoles.current.inkPrimary))
}

@Composable
private fun Hint(text: String) {
    Text(text, style = HvType.body.copy(color = LocalRoles.current.inkSecondary))
}

@Composable
private fun SwitchRow(label: String, hint: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = HvSpace.s24)) {
            Label(label)
            if (hint != null) Hint(hint)
        }
        HvSwitch(checked, onChange)
    }
}

@Composable
private fun BackgroundRow() {
    val settings = LocalAppSettings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The picker needs an activity; inside the screen saver there is none, and the button is not shown.
    val picker = if (LocalActivityResultRegistryOwner.current != null) {
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) scope.launch {
                if (BackgroundPhoto.import(context, uri)) {
                    settings.updateBackgroundPhotoStamp(System.currentTimeMillis())
                    settings.updateBackgroundMode(1)
                }
            }
        }
    } else {
        null
    }
    Label(stringResource(R.string.settings_background))
    HvSegmented(
        options = listOf(
            stringResource(R.string.settings_background_ambient),
            stringResource(R.string.settings_background_photo),
            stringResource(R.string.settings_background_black),
        ),
        selected = settings.backgroundMode,
        onSelect = { mode ->
            if (mode == 1 && !BackgroundPhoto.file(context).exists()) {
                picker?.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } else {
                settings.updateBackgroundMode(mode)
            }
        },
    )
    Hint(
        stringResource(
            when (settings.backgroundMode) {
                1 -> R.string.settings_background_photo_hint
                2 -> R.string.settings_background_black_hint
                else -> R.string.settings_background_ambient_hint
            },
        ),
    )
    if (settings.backgroundMode == 1 && picker != null) {
        Row {
            PillButton(
                stringResource(R.string.settings_background_photo_pick),
                { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                style = PillStyle.Tonal,
            )
        }
    }
    Spacer(Modifier.height(HvSpace.s8))
}

/** Re-checks a system setting each time Vibe comes back to the front (the user may have just changed it). */
@Composable
internal fun rememberOnResume(read: (Context) -> Boolean): Boolean {
    val context = LocalContext.current
    var value by remember { mutableStateOf(read(context)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) value = read(context) }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return value
}

/** Exact timer alarms (Android 12+ asks the user). Shown only while they are not allowed. */
@Composable
private fun ExactAlarmRow() {
    val context = LocalContext.current
    val exact = rememberOnResume { com.diy.homeview.data.timer.TimerAlarm.canBeExact(it) }
    if (exact || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return
    Spacer(Modifier.height(HvSpace.s8))
    Label(stringResource(R.string.settings_timer_exact))
    Hint(stringResource(R.string.settings_timer_exact_hint))
    Row {
        PillButton(
            stringResource(R.string.settings_timer_exact_open),
            {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:" + context.packageName))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
            style = PillStyle.Filled,
        )
    }
}

@Composable
private fun StartOnChargeRow() {
    // Personal build: the smart start switch comes first (the screen saver never starts on some phones).
    com.diy.homeview.edition.Edition.ChargeStartSettings { label, hint, checked, onChange -> SwitchRow(label, hint, checked, onChange) }
    val context = LocalContext.current
    val chosen = rememberOnResume(::isScreenSaver)
    Hint(stringResource(if (chosen) R.string.settings_start_on else R.string.settings_start_off))
    Row {
        PillButton(
            stringResource(R.string.settings_start_open),
            { openSettings(context, Settings.ACTION_DREAM_SETTINGS) },
            style = if (chosen) PillStyle.Tonal else PillStyle.Filled,
        )
    }
    Hint(stringResource(R.string.settings_start_oem_hint))
}

@Composable
private fun MusicAccessRow() {
    val context = LocalContext.current
    val on = rememberOnResume(::hasNotificationAccess)
    Hint(stringResource(if (on) R.string.settings_music_on else R.string.settings_music_off))
    if (!on) {
        Row {
            PillButton(
                stringResource(R.string.settings_music_open),
                { openSettings(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
                style = PillStyle.Filled,
            )
        }
    }
}

private fun openSettings(context: Context, action: String) {
    runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

internal fun hasNotificationAccess(context: Context): Boolean =
    Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")?.contains(context.packageName) == true

internal fun isScreenSaver(context: Context): Boolean =
    Settings.Secure.getString(context.contentResolver, "screensaver_components")?.contains(context.packageName) == true
