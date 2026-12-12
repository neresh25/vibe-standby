package com.diy.homeview.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.diy.homeview.ui.theme.Appearance

/**
 * One soft colour pool. [x] and [y] are fractions of the width and height; [radius] is a fraction of the width
 * ([ofWidth] = true) or of the height. It fades from [color] at the centre to nothing at the edge.
 */
@Immutable
class AtmospherePool(
    val color: Color,
    val x: Float,
    val y: Float,
    val radius: Float,
    val ofWidth: Boolean = true,
)

/** A wash (two or more colours) and the pools drawn over it. [diagonal] runs the wash corner to corner instead of top to bottom. */
@Immutable
class AtmosphereLook(
    val wash: List<Color>,
    val pools: List<AtmospherePool>,
    val diagonal: Boolean = false,
)

/**
 * The backdrop of an [SceneKind.Atmosphere] scene: a wash of the seed colour with soft pools of light, so the glass has
 * something to bend. Pass no [look] to get the default recipe worked out from [seed] (the home screen's, with its hue
 * shifts); a screen with its own palette passes a [look] built from its own colours. Nothing here moves, so a still
 * backdrop costs nothing per frame.
 */
@Composable
fun Atmosphere(
    seed: Color,
    appearance: Appearance,
    modifier: Modifier = Modifier.fillMaxSize(),
    look: AtmosphereLook? = null,
    /** 0..59: moves the pools a few percent along a slow loop (see rememberUserScene). 0 = where the look puts them. */
    drift: Int = 0,
) {
    val resolved = look ?: remember(seed, appearance) { defaultAtmosphere(seed, appearance) }
    Box(
        modifier
            .fillMaxSize()
            .background(
                if (resolved.diagonal) {
                    // Corner to corner, sized to the box at draw time.
                    Brush.linearGradient(resolved.wash)
                } else {
                    Brush.verticalGradient(resolved.wash)
                },
            )
            .drawBehind {
                for ((i, p) in resolved.pools.withIndex()) {
                    val r = (if (p.ofWidth) size.width else size.height) * p.radius
                    // Each pool wanders on its own small circle (golden-angle steps, so the loop does not repeat soon).
                    val angle = drift * 2.39996f + i * 1.7f
                    val dx = if (drift == 0) 0f else kotlin.math.cos(angle) * DriftShare
                    val dy = if (drift == 0) 0f else kotlin.math.sin(angle) * DriftShare
                    drawRect(
                        Brush.radialGradient(
                            listOf(p.color, p.color.copy(alpha = 0f)),
                            center = Offset(size.width * (p.x + dx), size.height * (p.y + dy)),
                            radius = r,
                        ),
                    )
                }
            },
    )
}

/** How far a pool may wander from its place, as a share of the screen. */
private const val DriftShare = 0.04f

/**
 * A clock colour as a backdrop: the colour itself (so the face keeps its identity), a touch lighter at the top and darker
 * at the bottom, with two soft pools of neighbouring hues and a faint highlight, so glass on it has something to bend.
 * A black clock stays black.
 */
fun faceAtmosphere(seed: Color): AtmosphereLook {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(seed.toArgb(), hsv)
    fun shifted(degrees: Float): Color {
        val h = floatArrayOf((hsv[0] + degrees + 360f) % 360f, minOf(1f, hsv[1] + 0.10f), hsv[2])
        return Color(android.graphics.Color.HSVToColor(h))
    }
    return AtmosphereLook(
        wash = listOf(lerp(seed, Color.White, 0.06f), seed, lerp(seed, Color.Black, 0.10f)),
        pools = listOf(
            AtmospherePool(Color.White.copy(alpha = 0.10f), 0.30f, 0.00f, 0.60f),
            AtmospherePool(shifted(30f).copy(alpha = 0.30f), 0.18f, 0.80f, 0.42f),
            AtmospherePool(shifted(-35f).copy(alpha = 0.26f), 0.84f, 0.30f, 0.40f),
        ),
    )
}

/**
 * The default recipe. Dark: the seed darkened 42 to 72 percent, with a white highlight at the top left and three pools
 * whose hue is turned +35, -40 and +15 degrees from the seed (the original home-screen backdrop). Light: the seed washed
 * toward white with the same pools made pale.
 */
fun defaultAtmosphere(seed: Color, appearance: Appearance): AtmosphereLook {
    val base = if (seed == Color.Unspecified) Color(0xFF9AA0AC) else seed
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(base.toArgb(), hsv)
    fun shifted(degrees: Float): Color {
        val h = floatArrayOf((hsv[0] + degrees + 360f) % 360f, minOf(1f, hsv[1] + 0.15f), hsv[2].coerceIn(0.5f, 1f))
        return Color(android.graphics.Color.HSVToColor(h))
    }
    return if (appearance == Appearance.Dark) {
        AtmosphereLook(
            wash = listOf(lerp(base, Color.Black, 0.42f), lerp(base, Color.Black, 0.52f), lerp(base, Color.Black, 0.72f)),
            pools = listOf(
                AtmospherePool(Color.White.copy(alpha = 0.14f), 0.25f, 0.05f, 0.75f),
                AtmospherePool(lerp(shifted(35f), Color.Black, 0.35f).copy(alpha = 0.75f), 0.15f, 0.62f, 0.38f),
                AtmospherePool(lerp(shifted(-40f), Color.Black, 0.30f).copy(alpha = 0.65f), 0.52f, 0.40f, 0.34f),
                AtmospherePool(lerp(shifted(15f), Color.Black, 0.45f).copy(alpha = 0.70f), 0.88f, 0.66f, 0.36f),
            ),
        )
    } else {
        AtmosphereLook(
            wash = listOf(lerp(base, Color.White, 0.92f), lerp(base, Color.White, 0.90f), lerp(base, Color.White, 0.86f)),
            pools = listOf(
                AtmospherePool(lerp(shifted(35f), Color.White, 0.30f).copy(alpha = 0.40f), 0.10f, 0.05f, 0.75f, ofWidth = false),
                AtmospherePool(lerp(shifted(-40f), Color.White, 0.30f).copy(alpha = 0.30f), 0.62f, 1.00f, 0.85f, ofWidth = false),
                AtmospherePool(lerp(shifted(15f), Color.White, 0.30f).copy(alpha = 0.25f), 0.95f, 0.15f, 0.70f, ofWidth = false),
            ),
            diagonal = true,
        )
    }
}
