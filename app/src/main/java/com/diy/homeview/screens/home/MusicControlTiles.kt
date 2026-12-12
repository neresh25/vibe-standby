package com.diy.homeview.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.diy.homeview.R
import com.diy.homeview.data.LocalAppData
import com.diy.homeview.data.media.OutputDevice
import com.diy.homeview.data.media.rememberPhoneVolume
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.GlyphIcon
import com.diy.homeview.ui.kit.HvSlider
import com.diy.homeview.ui.kit.TileHeader
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType
import kotlin.math.roundToInt

/** One Spotify device cell in the Play on list: drawn this tall so three fit under the header in one grid cell. */
private val DeviceRowHeight = 38.dp

/** Air between device cells (between the s4 and s8 steps; three cells and their gaps just fit the tile). */
private val DeviceRowGap = 6.dp

/** The touch area of a device cell, centred on it: taller than the drawn cell, overlapping the gaps. */
private val DeviceRowTouch = 48.dp

/**
 * Volume of the device Spotify is playing on: a big percentage and a slider. The repository updates its state at
 * once, so the slider keeps the finger's value and never jumps back. When the device can't report its volume the
 * tile says so and the slider does nothing.
 */
@Composable
fun VolumeTile(text: Color, textDim: Color, modifier: Modifier = Modifier) {
    val repo = LocalAppData.current.nowPlaying
    val state by repo.nowPlaying.collectAsState()
    val phone = rememberPhoneVolume(state?.deviceName)
    val volume = if (phone != null) phone.percent else state?.volumePercent
    GlassTile(modifier) {
        Column(Modifier.fillMaxSize().padding(HvSpace.s24), verticalArrangement = Arrangement.SpaceBetween) {
            TileHeader(Glyph.Speaker, stringResource(R.string.home_volume), Modifier.fillMaxWidth())
            Column {
                Text(
                    if (volume != null) stringResource(R.string.home_percent, volume) else "-",
                    style = HvType.title2.copy(color = text, fontWeight = FontWeight.Normal),
                )
                Text(
                    when {
                        state == null -> stringResource(R.string.home_nothing_playing)
                        volume == null -> stringResource(R.string.home_volume_fixed)
                        else -> state?.deviceName.orEmpty()
                    },
                    style = HvType.body.copy(color = textDim),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HvSlider(
                fraction = { (phone?.percent ?: state?.volumePercent ?: 0) / 100f },
                onCommit = { if (phone != null) phone.set((it * 100).roundToInt()) else if (volume != null) repo.setVolume((it * 100).roundToInt()) },
                onPreview = { if (phone != null) phone.set((it * 100).roundToInt()) else if (volume != null) repo.setVolume((it * 100).roundToInt()) },
                modifier = Modifier.fillMaxWidth(),
                activeColor = text,
                inactiveColor = text.copy(alpha = 0.25f),
            )
        }
    }
}

/**
 * Where the music is playing. Tap to see the Spotify devices and pick one (playback moves to it); tap the tile again
 * or pick a device to close the list. The list is only fetched while it is open.
 */
@Composable
fun OutputTile(text: Color, textDim: Color, modifier: Modifier = Modifier) {
    val repo = LocalAppData.current.nowPlaying
    val state by repo.nowPlaying.collectAsState()
    var open by remember { mutableStateOf(false) }
    val devices by produceState<List<OutputDevice>?>(null, open, repo) {
        value = if (open) repo.devices() else null
    }
    // Close the list when the song stops (the device list would be stale).
    LaunchedEffect(state == null) { if (state == null) open = false }

    GlassTile(modifier, onClick = { open = !open }) {
        Column(Modifier.fillMaxSize().padding(HvSpace.s24), verticalArrangement = Arrangement.SpaceBetween) {
            TileHeader(Glyph.Output, stringResource(R.string.home_play_on), Modifier.fillMaxWidth())
            if (!open) {
                Column {
                    Text(
                        state?.deviceName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.home_no_device),
                        style = HvType.headline.copy(color = text),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.home_tap_to_change),
                        style = HvType.body.copy(color = textDim),
                    )
                }
            } else {
                val list = devices
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DeviceRowGap)) {
                    when {
                        list == null -> Text(stringResource(R.string.home_looking), style = HvType.body.copy(color = textDim))
                        list.isEmpty() -> Text(stringResource(R.string.home_open_spotify_on_device), style = HvType.body.copy(color = textDim))
                        else -> list.take(3).forEach { device ->
                            // A subtle cell: faint fill and a thin outline, a little stronger for the playing device.
                            val cell = RoundedCornerShape(HvRadius.small)
                            // The slot keeps the drawn height; the touch area inside it is a full 48 dp, centred, so it
                            // reaches into the gaps without moving anything.
                            Box(Modifier.fillMaxWidth().height(DeviceRowHeight), contentAlignment = Alignment.Center) {
                                Box(
                                    Modifier.fillMaxWidth().requiredHeight(DeviceRowTouch)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            role = Role.Button,
                                        ) {
                                            repo.transferTo(device.id)
                                            open = false
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().height(DeviceRowHeight)
                                            .clip(cell)
                                            .background(text.copy(alpha = if (device.isActive) 0.14f else 0.06f))
                                            .border(1.dp, text.copy(alpha = if (device.isActive) 0.35f else 0.18f), cell)
                                            .padding(horizontal = HvSpace.s12),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            device.name,
                                            style = HvType.body.copy(color = text, fontWeight = if (device.isActive) FontWeight.SemiBold else FontWeight.Normal),
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (device.isActive) GlyphIcon(Glyph.Note, size = 18.dp, tint = text)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
