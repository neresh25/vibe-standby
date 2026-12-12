package com.diy.homeview.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.diy.homeview.ui.theme.Appearance
import com.diy.homeview.ui.theme.ElevationSpec
import com.diy.homeview.ui.theme.HvElevation
import com.diy.homeview.ui.theme.HvRoles
import com.diy.homeview.ui.theme.SceneTones

/**
 * What is behind the glass. A screen picks one kind, and the material, shadow and ink follow from that choice.
 *  - [Artwork]: code-drawn or photo-like art (the Home face, the camera door).
 *  - [Atmosphere]: a seed-colour gradient with soft colour pools (home screen, Calendar, Ride Home).
 *  - [Live]: moving or changing content (the Weather sky, album art).
 *  - [Void]: pure black, for OLED and battery (Timer, Standby). Nothing to refract, so tiles are tonal, not glass.
 *  - [FaceArt]: a clock or Info face, where the face itself is the picture.
 */
enum class SceneKind { Artwork, Atmosphere, Live, Void, FaceArt }

@Immutable
data class Scene(
    val kind: SceneKind,
    val appearance: Appearance = Appearance.Dark,
    /** The scene's main colour: tints the glass and gives the "on" colours. Unspecified = neutral. */
    val seed: Color = Color.Unspecified,
) {
    /**
     * The shadow a tile gets when the caller does not say. Glass on a dark gradient is lit by its rim alone (the
     * home-screen decision), so a dark Atmosphere has none; on a light one a rim is invisible, so it keeps a soft shadow.
     */
    val defaultElevation: ElevationSpec
        get() = when (kind) {
            SceneKind.Atmosphere -> if (appearance == Appearance.Dark) HvElevation.none else HvElevation.level1
            SceneKind.Void, SceneKind.FaceArt -> HvElevation.none
            // Dark glass is lit by its rim, not a shadow: a blurred shadow under every tile cost about 4 ms of GPU per
            // frame while swiping on the S23. Light scenes keep their soft shadow (a rim is invisible on pale glass).
            SceneKind.Artwork, SceneKind.Live -> if (appearance == Appearance.Dark) HvElevation.none else HvElevation.level1
        }
}

val LocalScene = compositionLocalOf { Scene(SceneKind.Artwork) }
val LocalRoles = compositionLocalOf { HvRoles.Dark }
val LocalSceneTones = compositionLocalOf { SceneTones.of(Color.Unspecified, Appearance.Dark) }

/**
 * Declares the scene for everything inside: sets the glass scheme and tint, the colour roles and the seed tones.
 * The tones are worked out once per seed.
 */
@Composable
fun ProvideScene(scene: Scene, content: @Composable () -> Unit) {
    val roles = HvRoles.of(scene.appearance)
    val tones = remember(scene.seed, scene.appearance) { SceneTones.of(scene.seed, scene.appearance) }
    CompositionLocalProvider(
        LocalScene provides scene,
        LocalRoles provides roles,
        LocalSceneTones provides tones,
        LocalGlassScheme provides (if (scene.appearance == Appearance.Dark) GlassScheme.OnDark else GlassScheme.OnLight),
        LocalGlassTint provides scene.seed,
        androidx.compose.material3.LocalContentColor provides roles.inkPrimary,
        content = content,
    )
}
