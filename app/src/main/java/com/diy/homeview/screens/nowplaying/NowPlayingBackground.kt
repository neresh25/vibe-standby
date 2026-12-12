package com.diy.homeview.screens.nowplaying

import androidx.compose.animation.Crossfade
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.theme.HvElevation
import com.diy.homeview.ui.kit.hvShadow
import com.diy.homeview.ui.kit.Scrim
import com.diy.homeview.ui.theme.HvMotion
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.diy.homeview.data.media.ArtworkColors
import com.diy.homeview.data.media.NowPlayingState
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.theme.HvColors

/**
 * The artwork, enlarged and heavily blurred, shown light: its own colours with only a soft shade toward the bottom
 * (Neresh, 2026-11-15: the light look that used to show at the sides of the phone, everywhere). The title and
 * controls get their contrast from the glass panel they sit in, not from darkening the whole screen.
 * In lite mode (or below Android 12) the blur is replaced by a gradient of the artwork's colours.
 * Changing track crossfades.
 */
@Composable
fun NowPlayingBackground(state: NowPlayingState?, modifier: Modifier = Modifier) {
    val blurEnabled = LocalAppSettings.current.blurEnabled
    val colors = state?.colors ?: ArtworkColors.Fallback

    Box(modifier.fillMaxSize().background(HvColors.background)) {
        Crossfade(targetState = state?.artwork, animationSpec = HvMotion.crossfade(HvMotion.artBackgroundFadeMillis), label = "npBackground") { bitmap ->
            if (bitmap != null && blurEnabled) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 2.2f
                            scaleY = 2.2f
                        }
                        .blur(BackgroundBlur, BlurredEdgeTreatment.Unbounded),
                )
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(colors.dominant, lerp(colors.dominant, colors.dark, 0.5f)))),
                )
            }
        }
        // Only a soft shade toward the bottom, so the picture stays light.
        Scrim(topAlpha = 0.05f, bottomAlpha = 0.25f)
    }
}

/** How soft the enlarged artwork behind Now Playing is. */
private val BackgroundBlur = 60.dp

/** Square artwork with rounded corners and a soft shadow. Shows the artwork colours until the image arrives. */
@Composable
fun ArtworkImage(
    state: NowPlayingState?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = HvRadius.inner,
    fadeMillis: Int = HvMotion.artworkFadeMillis,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val colors = state?.colors ?: ArtworkColors.Fallback
    Box(
        modifier
            .hvShadow(HvElevation.level4, shape)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(colors.dominant, colors.dark))),
    ) {
        Crossfade(targetState = state?.artwork, animationSpec = HvMotion.crossfade(fadeMillis), label = "artwork") { bitmap ->
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = state?.album,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
