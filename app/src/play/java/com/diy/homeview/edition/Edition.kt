package com.diy.homeview.edition

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * The Google Play build (DECISIONS D1): no Ride Home (it reads other apps through an accessibility service) and no
 * Galaxy Buds tiles (Samsung's private Bluetooth protocol). Same shape as the personal build's object, with them off,
 * so the shared code never needs to know which build it is in.
 */
object Edition {
    const val HasRides = false
    const val HasBuds = false

    /** The Play build starts only through the Android screen saver (DECISIONS D7): nothing to arm. */
    fun onAppStart(context: Context, settings: com.diy.homeview.dev.AppSettings) = Unit

    @Composable
    fun ChargeStartSettings(row: @Composable (label: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) -> Unit) = Unit

    @Composable
    fun Provide(context: Context, useSample: Boolean, content: @Composable () -> Unit) = content()

    @Composable
    fun RidesScreen() = Unit

    @Composable
    fun RideHomeWidget(onClick: () -> Unit, modifier: Modifier) = Unit

    @Composable
    fun BudsTiles(text: Color, textDim: Color, budsModifier: Modifier, noiseModifier: Modifier) = Unit
}
