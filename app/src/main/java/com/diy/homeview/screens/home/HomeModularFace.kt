package com.diy.homeview.screens.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.diy.homeview.R
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.canvas.DesignCanvas
import com.diy.homeview.ui.canvas.FormFactor
import com.diy.homeview.ui.canvas.LocalCanvas
import com.diy.homeview.ui.canvas.LocalFormFactor
import com.diy.homeview.ui.kit.ClockStyle
import com.diy.homeview.ui.kit.GlassBackdropHost
import com.diy.homeview.ui.kit.GlassScheme
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.GlyphIcon
import com.diy.homeview.ui.kit.HandStyle
import com.diy.homeview.ui.kit.LocalGlassScheme
import com.diy.homeview.ui.kit.LocalSceneTones
import com.diy.homeview.ui.kit.ProvideScene
import com.diy.homeview.edition.Edition
import com.diy.homeview.ui.kit.SceneKind
import com.diy.homeview.ui.kit.fixedClockMillis
import com.diy.homeview.ui.kit.gridCell
import com.diy.homeview.ui.kit.rememberGridSpec
import com.diy.homeview.ui.kit.rememberUserScene
import com.diy.homeview.ui.theme.Accent
import com.diy.homeview.ui.theme.Appearance
import com.diy.homeview.ui.theme.HomeViewTheme
import com.diy.homeview.ui.theme.HvColors
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvRoles
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType

/**
 * Home Modular is a 4 x 3 grid of glass tiles over artwork on the tablet. A wide phone screen gets a fifth column
 * (with its camera-hole margins the tiles keep about the tablet's size) holding three more devices.
 */
private const val TabletColumns = 4
private const val WideColumns = 5

/**
 * Colours that sit on top of the glass. Dark themes use white. The Silver theme is light, so it uses dark
 * text and icons, an amber "on" colour and a stronger "on" highlight, otherwise nothing could be read.
 */
private class HomePalette(
    val text: Color,
    val textDim: Color,
    val icon: Color,
    val iconOn: Color,
    val tileOn: Color,
)

/** Art, not UI colours: the Home face theme palettes' own tones, which have no colour role. */
private object HomeFaceArt {
    /** Glyph of an "on" device on the dark themes. */
    val warmOnGlyph = Color(0xFFFFE08A)
    /** The "on" wash on the dark themes when the glass has no scene tone. */
    val darkOnWash = Color(0x4DFFFFFF)
    /** Silver theme: room line, "on" glyph and "on" wash. */
    val silverTextDim = Color(0xFF55585F)
    val silverOnGlyph = Color(0xFFE08A00)
    val silverOnWash = Color(0xB3FFFFFF)
}

private val LightOnDark = HomePalette(
    text = HvRoles.Dark.inkPrimary,
    textDim = HvRoles.Dark.inkSecondary,
    icon = HvRoles.Dark.inkPrimary,
    iconOn = HomeFaceArt.warmOnGlyph,
    tileOn = HomeFaceArt.darkOnWash,
)

private val DarkOnLight = HomePalette(
    text = HvRoles.Light.inkPrimary,
    textDim = HomeFaceArt.silverTextDim,
    icon = HvRoles.Light.inkPrimary,
    iconOn = HomeFaceArt.silverOnGlyph,
    tileOn = HomeFaceArt.silverOnWash,
)

private const val SilverTheme = 3

/**
 * Home Modular face. Variants: 0 amber, 1 teal, 2 purple, 3 silver (see HomeArtwork).
 * Galaxy Buds battery 3 x 2 top left with the buds' noise control 3 x 1 under it, the clock, a light and Good Night
 * on the right (a fifth column of devices on wide screens). A tap on the clock tile
 * is not handled by it, so it reaches the face and opens the home screen like a tap anywhere else. The Home app and
 * Camera screens were removed (2026-11-18).
 */
@Composable
fun HomeModularFace(
    variant: Int,
    timeMillis: () -> Long,
    modifier: Modifier = Modifier,
    onOpenNowPlaying: () -> Unit = {},
) {
    // A Square layout is not built: it uses the landscape one.
    when (LocalFormFactor.current) {
        FormFactor.Landscape, FormFactor.Square -> HomeModularLandscape(variant, modifier, onOpenNowPlaying)
        FormFactor.Portrait -> HomeModularUpright(variant, modifier, onOpenNowPlaying)
    }
}

/** The theme's wallpaper colour. */
private fun homeTint(variant: Int): Color = when (variant) {
    0 -> HvColors.tintAmber
    1 -> HvColors.tintTeal
    2 -> HvColors.tintPurple
    3 -> HvColors.tintSilver
    else -> HvColors.tintGraphite
}

/**
 * Upright (D17): the same tiles in a 3 x 6 grid, read from the top. Personal build: Buds battery (3 x 2), noise control,
 * Now Playing (3 x 2), then volume (2 x 1) beside the output device. Play build: the clock (3 x 2), Now Playing (3 x 3), then
 * volume beside the output.
 */
@Composable
private fun HomeModularUpright(variant: Int, modifier: Modifier, onOpenNowPlaying: () -> Unit) {
    val palette = if (variant == SilverTheme) DarkOnLight else LightOnDark
    val wallpaperTint = homeTint(variant)
    val appearance = if (variant == SilverTheme) Appearance.Light else Appearance.Dark
    val grid = rememberGridSpec(columns = 3, rows = 6)
    val user = rememberUserScene(wallpaperTint, appearance, ambientKey = "home-face-$variant", ambientKind = SceneKind.Artwork) { HomeArtwork(variant) }
    ProvideScene(user.scene) {
        GlassBackdropHost(background = user.background, modifier = modifier, sceneKey = user.key) {
            if (Edition.HasBuds) {
                Edition.BudsTiles(
                    palette.text, palette.textDim,
                    budsModifier = Modifier.gridCell(grid, 0, 0, columnSpan = 3, rowSpan = 2),
                    noiseModifier = Modifier.gridCell(grid, 0, 2, columnSpan = 3),
                )
                NowPlayingTile(palette.text, palette.textDim, onOpenNowPlaying, Modifier.gridCell(grid, 0, 3, columnSpan = 3, rowSpan = 2))
                VolumeTile(palette.text, palette.textDim, Modifier.gridCell(grid, 0, 5, columnSpan = 2))
                OutputTile(palette.text, palette.textDim, Modifier.gridCell(grid, 2, 5))
            } else {
                ClockTile(palette.text, palette.textDim, Modifier.gridCell(grid, 0, 0, columnSpan = 3, rowSpan = 2))
                NowPlayingTile(palette.text, palette.textDim, onOpenNowPlaying, Modifier.gridCell(grid, 0, 2, columnSpan = 3, rowSpan = 3))
                VolumeTile(palette.text, palette.textDim, Modifier.gridCell(grid, 0, 5, columnSpan = 2))
                OutputTile(palette.text, palette.textDim, Modifier.gridCell(grid, 2, 5))
            }
        }
    }
}

@Composable
private fun HomeModularLandscape(
    variant: Int,
    modifier: Modifier,
    onOpenNowPlaying: () -> Unit,
) {
    val palette = if (variant == SilverTheme) DarkOnLight else LightOnDark

    val wallpaperTint = homeTint(variant)
    val appearance = if (variant == SilverTheme) Appearance.Light else Appearance.Dark
    val wide = LocalCanvas.current.isWide
    val ModularGrid = rememberGridSpec(columns = if (wide) WideColumns else TabletColumns, rows = 3)
    val user = rememberUserScene(wallpaperTint, appearance, ambientKey = "home-face-$variant", ambientKind = SceneKind.Artwork) { HomeArtwork(variant) }
    ProvideScene(user.scene) {
    GlassBackdropHost(background = user.background, modifier = modifier, sceneKey = user.key) {
        // The still tiles share one offscreen layer: it is drawn once and reused, so while the 3D buds move only the
        // buds tile is redrawn, not every tile's shadow and glass (it changes when a tile is tapped or each minute).
        // Music controls under the Now Playing tile: volume, and (wide screens) where it plays. They move with the
        // music, so they sit outside any shared layer, like the buds tile.
        if (Edition.HasBuds) {
            VolumeTile(palette.text, palette.textDim, Modifier.gridCell(ModularGrid, 3, 2))
            if (wide) OutputTile(palette.text, palette.textDim, Modifier.gridCell(ModularGrid, 4, 2))
            NowPlayingTile(
                palette.text, palette.textDim, onOpenNowPlaying,
                Modifier.gridCell(ModularGrid, 3, 0, columnSpan = if (wide) 2 else 1, rowSpan = 2),
            )
            // Galaxy Buds battery (3 x 2, top left) and noise control under it: personal build only.
            Edition.BudsTiles(
                palette.text, palette.textDim,
                budsModifier = Modifier.gridCell(ModularGrid, 0, 0, columnSpan = 3, rowSpan = 2),
                noiseModifier = Modifier.gridCell(ModularGrid, 0, 2, columnSpan = 3),
            )
        } else {
            // Play build (no Buds tiles), "clock and music" (Neresh, 2026-11-24): a big clock on the left with volume and
            // the output device under it, Now Playing (two columns, full height) on the right.
            val left = (if (wide) WideColumns else TabletColumns) - 2
            ClockTile(palette.text, palette.textDim, Modifier.gridCell(ModularGrid, 0, 0, columnSpan = left, rowSpan = 2))
            VolumeTile(palette.text, palette.textDim, Modifier.gridCell(ModularGrid, 0, 2, columnSpan = left - 1))
            OutputTile(palette.text, palette.textDim, Modifier.gridCell(ModularGrid, left - 1, 2))
            NowPlayingTile(palette.text, palette.textDim, onOpenNowPlaying, Modifier.gridCell(ModularGrid, left, 0, columnSpan = 2, rowSpan = 3))
        }
    }
    }
}

/**
 * The Play build's clock (the personal build has the Buds there instead): the time large, the weekday and date under
 * it. A tap is not handled here, so it reaches the face and opens the home screen like a tap anywhere else. The text
 * changes once a minute.
 */
@Composable
private fun ClockTile(text: Color, textDim: Color, modifier: Modifier) {
    val time by com.diy.homeview.ui.kit.rememberTimeText()
    val today by com.diy.homeview.ui.kit.rememberToday()
    val date = today.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", java.util.Locale.getDefault()))
    GlassTile(modifier) {
        Column(
            Modifier.fillMaxSize().padding(HvSpace.s32),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Text(
                time,
                style = HvType.clockStyle(HvType.numeralL).copy(color = text, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                softWrap = false,
            )
            Text(date, style = HvType.title2.copy(color = textDim, fontWeight = FontWeight.Normal), maxLines = 1)
        }
    }
}

@Preview(widthDp = 1280, heightDp = 800, name = "Home Modular amber")
@Composable
private fun HomeModularAmberPreview() {
    val t = fixedClockMillis(10, 9, 36)
    HomeViewTheme { DesignCanvas { HomeModularFace(0, { t }) } }
}

@Preview(widthDp = 1280, heightDp = 800, name = "Home Modular silver")
@Composable
private fun HomeModularSilverPreview() {
    val t = fixedClockMillis(10, 9, 36)
    HomeViewTheme { DesignCanvas { HomeModularFace(3, { t }) } }
}

@Preview(widthDp = 1715, heightDp = 800, name = "Home Modular amber S23")
@Composable
private fun HomeModularAmberS23Preview() {
    val t = fixedClockMillis(10, 9, 36)
    HomeViewTheme { DesignCanvas { HomeModularFace(0, { t }) } }
}
