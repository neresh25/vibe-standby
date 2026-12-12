package com.diy.homeview.edition

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.diy.homeview.BuildConfig
import com.diy.homeview.R
import com.diy.homeview.data.buds.BudsControl
import com.diy.homeview.data.buds.BudsReader
import com.diy.homeview.data.buds.BudsState
import com.diy.homeview.data.buds.LocalBudsControl
import com.diy.homeview.data.buds.LocalBudsState
import com.diy.homeview.data.buds.NoiseMode
import com.diy.homeview.data.rides.LiveRidesRepository
import com.diy.homeview.data.rides.RideKind
import com.diy.homeview.data.rides.RidesRepository
import com.diy.homeview.data.rides.SampleRidesRepository
import com.diy.homeview.screens.home.BudsTile
import com.diy.homeview.screens.home.NoiseTile
import com.diy.homeview.screens.homescreen.WidgetRow
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.GlyphIcon
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.ui.kit.TileHeader
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType
import kotlinx.coroutines.flow.MutableStateFlow

/** The Ride Home fares, for the Ride Home screen and its home-screen widget. */
val LocalRides = staticCompositionLocalOf<RidesRepository> { SampleRidesRepository() }

/**
 * The personal build (DECISIONS D1): everything, including Ride Home (reads Uber and PickMe through an accessibility
 * service) and the Galaxy Buds tiles (Samsung's Bluetooth protocol). The Play build has the same object with them off.
 */
object Edition {
    const val HasRides = true
    const val HasBuds = true

    /** At app start: arm or disarm the smart start (open Vibe when charging starts) to match the setting. */
    fun onAppStart(context: Context, settings: com.diy.homeview.dev.AppSettings) =
        SmartStart.sync(context, settings.openOnCharge)

    /** Settings > Start while charging: the smart start switch, and what Android 14+ needs for it. */
    @Composable
    fun ChargeStartSettings(row: @Composable (label: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) -> Unit) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val settings = com.diy.homeview.dev.LocalAppSettings.current
        row(
            stringResource(R.string.smart_start_setting),
            stringResource(R.string.smart_start_setting_hint),
            settings.openOnCharge,
        ) { on ->
            settings.updateOpenOnCharge(on)
            SmartStart.sync(context, on)
        }
        // Read again whenever Vibe comes back (after a visit to Android's settings).
        val heldBack = com.diy.homeview.screens.settings.rememberOnResume { SmartStart.isHeldBack(it) }
        if (settings.openOnCharge && heldBack) {
            Text(stringResource(R.string.smart_start_asleep_hint), style = HvType.body.copy(color = LocalRoles.current.accentInk(com.diy.homeview.ui.theme.Accent.Orange)))
            androidx.compose.foundation.layout.Row {
                com.diy.homeview.ui.kit.PillButton(
                    stringResource(R.string.smart_start_asleep_open),
                    {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.parse("package:" + context.packageName),
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                    style = com.diy.homeview.ui.kit.PillStyle.Filled,
                )
            }
        }
        if (settings.openOnCharge && !SmartStart.canOpenFullScreen(context) && Build.VERSION.SDK_INT >= 34) {
            Text(stringResource(R.string.smart_start_fullscreen_hint), style = HvType.body.copy(color = LocalRoles.current.inkSecondary))
            androidx.compose.foundation.layout.Row {
                com.diy.homeview.ui.kit.PillButton(
                    stringResource(R.string.smart_start_fullscreen_open),
                    {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                    android.net.Uri.parse("package:" + context.packageName),
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                    style = com.diy.homeview.ui.kit.PillStyle.Filled,
                )
            }
        }
    }

    /** This edition's live data (the Buds reader, the fare reader), for as long as [content] is shown. */
    @Composable
    fun Provide(context: Context, useSample: Boolean, content: @Composable () -> Unit) {
        val rides = remember(useSample) {
            if (useSample) SampleRidesRepository() else LiveRidesRepository(
                context,
                homeLat = BuildConfig.HOME_LAT.toDoubleOrNull(),
                homeLng = BuildConfig.HOME_LNG.toDoubleOrNull(),
            )
        }
        DisposableEffect(rides) { onDispose { rides.close() } }

        // Galaxy Buds battery: read only while the app is on screen, and only once Bluetooth is allowed (asked when the
        // Buds tile is tapped). Checked again on every resume, so it starts right after the permission is granted.
        fun budsAllowed() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        val budsReader = remember { BudsReader(context) }
        val owner = LocalLifecycleOwner.current
        DisposableEffect(budsReader, owner) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> if (budsAllowed()) budsReader.start()
                    Lifecycle.Event.ON_STOP -> budsReader.stop()
                    else -> Unit
                }
            }
            owner.lifecycle.addObserver(observer)
            if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && budsAllowed()) budsReader.start()
            onDispose {
                owner.lifecycle.removeObserver(observer)
                budsReader.stop()
            }
        }
        val sampleBuds = remember { MutableStateFlow<BudsState?>(BudsReader.Sample) }
        val sampleControl = remember {
            object : BudsControl {
                override fun setNoise(mode: NoiseMode) {
                    sampleBuds.value = sampleBuds.value?.copy(noise = mode)
                }
            }
        }
        CompositionLocalProvider(
            LocalRides provides rides,
            LocalBudsState provides (if (useSample) sampleBuds else budsReader.state),
            LocalBudsControl provides (if (useSample) sampleControl else budsReader),
            content = content,
        )
    }

    @Composable
    fun RidesScreen() = com.diy.homeview.screens.rides.RidesScreen()

    @Composable
    fun RideHomeWidget(onClick: () -> Unit, modifier: Modifier) = RideWidget(onClick, modifier)

    /** The Home face's left side: the Buds battery tile and the noise control under it. */
    @Composable
    fun BudsTiles(text: Color, textDim: Color, budsModifier: Modifier, noiseModifier: Modifier) {
        BudsTile(text, textDim, budsModifier)
        NoiseTile(text, textDim, noiseModifier)
    }
}

/**
 * Wide screens only: the cheapest fare home right now for each vehicle, with which app has it. Tapping the widget
 * opens Ride Home.
 */
@Composable
private fun RideWidget(onClick: () -> Unit, modifier: Modifier) {
    val snapshot by LocalRides.current.rides.collectAsState()
    GlassTile(modifier, onClick = onClick, liquid = true) {
        Column(Modifier.fillMaxSize().padding(HvSpace.s24)) {
            TileHeader(Glyph.Car, stringResource(R.string.home_app_ride_home), Modifier.fillMaxWidth())
            val rows = RideKind.entries.mapNotNull { kind -> snapshot.quotes.filter { it.kind == kind }.minByOrNull { it.lowLkr }?.let { kind to it } }
            if (rows.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    Text(stringResource(R.string.home_not_checked_yet), style = HvType.headline.copy(color = LocalRoles.current.inkSecondary))
                }
            } else {
                // The rows spread over the body, so the card is full whatever number of fares there are.
                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.SpaceEvenly) {
                    for ((kind, best) in rows) {
                        WidgetRow(
                            leading = { GlyphIcon(kind.glyph(), size = 40.dp, tint = LocalRoles.current.inkPrimary) },
                            title = stringResource(R.string.home_fare_lkr, "%,d".format(best.lowLkr)),
                            detail = stringResource(R.string.home_ride_detail, kind.label, best.provider.label),
                        )
                    }
                }
            }
        }
    }
}

private fun RideKind.glyph(): Glyph = when (this) {
    RideKind.Tuk -> Glyph.Tuk
    RideKind.Car -> Glyph.Car
    RideKind.Bike -> Glyph.Bike
}
