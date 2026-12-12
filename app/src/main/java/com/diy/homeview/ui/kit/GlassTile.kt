package com.diy.homeview.ui.kit

import com.diy.homeview.ui.theme.HvMotion
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.FlowPreview
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.theme.ElevationSpec
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.theme.HvElevation

/**
 * The kinds of glass (docs/DESIGN.md §6.2). Regular: content (widgets, panels). Prominent: controls (buttons, the dock,
 * pills), a little brighter, with a stronger rim and a shadow, so they read as things to press. Subtle: a chip or row
 * sitting on another glass surface (fill and hairline only, never a second blur).
 */
enum class Glass { Subtle, Regular, Prominent }

/** The design system's name for the one glass component. Same as [GlassTile]. */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    variant: Glass = Glass.Regular,
    shape: Shape = RoundedCornerShape(HvDimens.tileRadius),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) = GlassTile(modifier, shape, onClick, variant = variant, content = content)

/** OnDark = white ink on a dark or colourful background. OnLight = dark ink on a light one (the Silver theme). */
enum class GlassScheme { OnDark, OnLight }

val LocalGlassScheme = compositionLocalOf { GlassScheme.OnDark }

/** true = glass tiles use the clear, thick "liquid" look (on dark schemes). */
val LocalGlassLiquid = compositionLocalOf { true }

/** The colour of the wallpaper behind the glass. Tiles mix a little of it into their fill. Unspecified = neutral. */
val LocalGlassTint = compositionLocalOf { Color.Unspecified }

private val NeutralTint = Color(0xFF9AA0AC)

/** How long a tile must stay still before the picture behind it is measured for the contrast floor. */
private val LiteBaseDark = Color(0xFF1C1C1E)
private val LiteBaseLight = Color(0xFFF2F2F5)

/**
 * Frosted glass tile. Layers, bottom to top:
 * shadow ([level]), backdrop blur (inside a [GlassBackdropHost] only), fill with a little wallpaper tint,
 * sheen, grain, the caller's [tint] (how tiles show "on"), then a 1 dp edge lit from above.
 * Lite mode (or Android below 12): a solid tinted colour with a two-tone edge, no blur, sheen, grain or shadow.
 * Face thumbnails ([LocalGlassFlat]) skip the blur, shadow and grain.
 */
@Composable
fun GlassTile(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(HvDimens.tileRadius),
    onClick: (() -> Unit)? = null,
    tint: Color = Color.Transparent,
    scheme: GlassScheme = LocalGlassScheme.current,
    /** Which glass (docs/DESIGN.md §6.2): content panels are Regular, controls Prominent, chips on glass Subtle. */
    variant: Glass = Glass.Regular,
    level: ElevationSpec = if (variant == Glass.Prominent) HvElevation.level2 else LocalScene.current.defaultElevation,
    /** More see-through, with a brighter rim lit from above and below and a second highlight: "liquid" glass. */
    liquid: Boolean = LocalGlassLiquid.current,
    /**
     * A flat tonal surface (the colour roles' surface, a hairline rim, no blur, sheen, grain or shadow). Used by default on
     * [SceneKind.Void] scenes, where there is nothing behind the tile to refract.
     */
    tonal: Boolean = LocalScene.current.kind == SceneKind.Void,
    content: @Composable BoxScope.() -> Unit,
) {
    if (variant == Glass.Subtle) {
        // Sits on another glass surface: fill and hairline only, never a second blur (no glass on glass).
        val roles = LocalRoles.current
        Box(
            modifier
                .pressScale(onClick)
                .clip(shape)
                .background(roles.fillSubtle, shape)
                .border(1.dp, roles.hairline, shape),
        ) {
            if (tint != Color.Transparent) Box(Modifier.matchParentSize().background(tint))
            content()
        }
        return
    }
    if (tonal) {
        // Nothing behind to blur (a black background, reduced transparency): a dark tint that keeps a soft rim and sheen,
        // so it still reads as deliberate glass, not a grey box (DESIGN §6.3).
        val roles = LocalRoles.current
        val rim = Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.40f), 0.30f to Color.White.copy(alpha = 0.08f),
            0.75f to Color.White.copy(alpha = 0.05f), 1f to Color.White.copy(alpha = 0.20f),
        )
        Box(
            modifier
                .pressScale(onClick)
                .clip(shape)
                .background(roles.surface.copy(alpha = 0.92f), shape)
                .drawWithCache {
                    val sheen = Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.09f), Color.Transparent),
                        center = Offset.Zero,
                        radius = maxOf(size.width, size.height) * 0.9f,
                    )
                    onDrawBehind { drawRect(sheen) }
                }
                .border(1.dp, rim, shape),
        ) {
            if (tint != Color.Transparent) Box(Modifier.matchParentSize().background(tint))
            content()
        }
        return
    }
    val prominent = variant == Glass.Prominent
    val glass = LocalAppSettings.current.glassEnabled
    val flat = LocalGlassFlat.current
    val backdrop = LocalSceneBackdrop.current
    val blurBehind = glass && backdrop != null && !flat
    val onDark = scheme == GlassScheme.OnDark
    val wallpaper = LocalGlassTint.current.let { if (it == Color.Unspecified) NeutralTint else it }
    val grain = if (glass && !flat) rememberGrain() else null
    // Where this tile is over the backdrop, in backdrop pixels (scaled along with any screen transition).
    var window by remember { mutableStateOf(Rect.Zero) }

    // Solid fill for lite mode: the wallpaper tint mixed 78% toward a dark (or light) base.
    val liteFill = lerp(wallpaper, if (onDark) LiteBaseDark else LiteBaseLight, 0.78f)
    val whiteFill = when {
        prominent -> Color.White.copy(alpha = if (onDark) 0.08f else 0.55f)
        onDark -> Color.White.copy(alpha = if (liquid) 0.03f else 0.10f)
        else -> Color.White.copy(alpha = 0.42f)
    }
    val tintFill = wallpaper.copy(alpha = if (onDark) (if (liquid) (if (prominent) 0.06f else 0.05f) else 0.12f) else 0.06f)
    val sheenAlpha = if (onDark) (if (liquid) (if (prominent) 0.22f else 0.18f) else 0.16f) else 0.30f
    val grainAlpha = if (onDark) 0.05f else 0.03f

    val edge = when {
        glass && onDark && liquid && prominent -> Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.95f), 0.30f to Color.White.copy(alpha = 0.22f),
            0.75f to Color.White.copy(alpha = 0.12f), 1f to Color.White.copy(alpha = 0.50f),
        )
        glass && onDark && liquid -> Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.85f), 0.30f to Color.White.copy(alpha = 0.16f),
            0.75f to Color.White.copy(alpha = 0.10f), 1f to Color.White.copy(alpha = 0.42f),
        )
        glass && onDark -> Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.60f), 0.35f to Color.White.copy(alpha = 0.10f), 1f to Color.Black.copy(alpha = 0.20f),
        )
        glass -> Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.90f), 0.35f to Color.White.copy(alpha = 0.30f), 1f to Color.Black.copy(alpha = 0.10f),
        )
        else -> Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.14f), 0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.20f),
        )
    }

    Box(
        modifier
            .pressScale(onClick)
            .onGloballyPositioned { coords ->
                val host = backdrop?.coordinates
                if (blurBehind && host != null && host.isAttached && coords.isAttached) {
                    window = host.localBoundingBoxOf(coords, clipBounds = false)
                }
            }
            .then(if (glass && !flat) Modifier.hvShadow(level, shape, onDark) else Modifier)
            .clip(shape)
            .border(if (liquid && glass) 1.5.dp else 1.dp, edge, shape),
        // The cached inner layer below takes the tile's size when the caller fixes it, and wraps the content otherwise.
        propagateMinConstraints = true,
    ) {
        if (blurBehind && backdrop != null) {
            // This tile's window of the backdrop's frosted picture (made once per scene, never per frame). On dark
            // liquid glass the window is magnified a little, like a thick lens bending the picture at the rim.
            val lens = if (liquid && onDark) 1.05f else 1f
            Box(
                Modifier.matchParentSize()
                    // Drawn directly (a few bitmap draws): an offscreen layer here was redone every frame while the
                    // tile moved, an extra GPU pass per tile, which made face swipes slower on the S23.
                    .drawBehind {
                    drawFrostWindow(backdrop, window, lens, lightInk = onDark)
                },
            )
        }

        // Fill, tint and content are one cached texture: painted again only when something in them changes, not on every
        // frame something elsewhere moves (a clock hand, a sky). The frost window above stays a direct drawing, because
        // it changes as the tile moves; caching it too made every tile an extra GPU pass per frame of a swipe.
        Box(Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        // Fill, sheen and grain in one draw pass.
        Box(
            Modifier.matchParentSize()
                .drawWithCache {
                val sheen = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = sheenAlpha), Color.Transparent),
                    center = Offset.Zero,
                    radius = maxOf(size.width, size.height) * 0.9f,
                )
                // A second, softer highlight from the bottom right, and a faint darkening in the middle band, so the
                // glass reads as thick and curved.
                val sheen2 = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width, size.height),
                    radius = maxOf(size.width, size.height) * 0.7f,
                )
                val depth = Brush.verticalGradient(
                    0f to Color.Transparent, 0.55f to Color.Black.copy(alpha = 0.20f), 1f to Color.Transparent,
                )
                val grainBrush = grain?.let { Grain.brush(it) }
                onDrawBehind {
                    if (glass) {
                        drawRect(whiteFill)
                        drawRect(tintFill)
                        drawRect(sheen)
                        if (liquid && onDark) {
                            // A little overall body colour (glass is darker than the air around it), then the depth band.
                            drawRect(Color.Black.copy(alpha = if (prominent) 0.06f else 0.08f))
                            drawRect(depth)
                            drawRect(sheen2)
                        }
                        if (grainBrush != null) drawRect(grainBrush, alpha = grainAlpha)
                    } else {
                        drawRect(liteFill)
                    }
                }
            },
        )
        if (tint != Color.Transparent) Box(Modifier.matchParentSize().drawBehind { drawRect(tint) })
        content()
        }
    }
}
