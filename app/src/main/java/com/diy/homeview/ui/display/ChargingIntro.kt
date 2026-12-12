package com.diy.homeview.ui.display

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvType

/** Width of the soft band of light. */
private val BandWidth = 420.dp

/**
 * "Charging started": a soft band of light crosses a black screen from the charging-port edge. The screen behind is
 * revealed where the band has passed; "Charging · 68%" fades up near the top (above the clock numbers) as it goes by, then away.
 *
 * Cheap on purpose: one black rectangle that shrinks and one gradient band, drawn in a single Canvas, no blur and no
 * offscreen layer. When it finishes, [onDone] is called and the caller removes it, so nothing is left running.
 *
 * [fromRight] says which short edge the port is on (from the display rotation).
 *
 * [cover] = true: the screen starts fully black and is revealed behind the band (the app was just opened, so there is
 * nothing on screen to lose). false: the face stays visible and the band of light just passes over it (the charger was
 * plugged in while the face was already showing), so nothing ever jumps to black and back.
 */
@Composable
fun ChargingIntro(level: Int, fromRight: Boolean, onDone: () -> Unit, modifier: Modifier = Modifier, cover: Boolean = true) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, HvMotion.intro())
        onDone()
    }
    Box(modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val p = progress.value
            val band = BandWidth.toPx()
            // The front of the band travels from just outside the port edge to just outside the far edge.
            val front = -band / 2f + (size.width + band) * p
            // Distance of the front from the port edge, converted to an x position.
            val x = if (fromRight) size.width - front else front
            // Black over the part not reached yet.
            if (fromRight) {
                if (cover && x > 0f) drawRect(Color.Black, Offset.Zero, Size(x, size.height))
            } else {
                if (cover && x < size.width) drawRect(Color.Black, Offset(x, 0f), Size(size.width - x, size.height))
            }
            // The band of light, strongest in the middle, fading in and out at the ends of the trip.
            val strength = (1f - kotlin.math.abs(p - 0.5f) * 1.6f).coerceIn(0.15f, 1f)
            val left = x - band / 2f
            drawRect(
                Brush.horizontalGradient(
                    0f to Color.Transparent,
                    0.5f to Color.White.copy(alpha = 0.34f * strength),
                    1f to Color.Transparent,
                    startX = left,
                    endX = left + band,
                ),
                Offset(left, 0f),
                Size(band, size.height),
            )
        }
        // The label: up while the band passes the middle, away before the end.
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 36.dp)
                .graphicsLayer {
                    val p = progress.value
                    val fadeIn = ((p - 0.2f) / 0.25f).coerceIn(0f, 1f)
                    val fadeOut = ((0.92f - p) / 0.2f).coerceIn(0f, 1f)
                    alpha = fadeIn * fadeOut
                    translationY = (1f - fadeIn) * 12.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // One line, at the top: above the clock numbers, so it never lands on the hands.
            Text(
                if (level >= 0) "Charging  ·  $level%" else "Charging",
                style = HvType.title2.copy(color = Color.White, fontWeight = FontWeight.Medium),
            )
        }
    }
}
