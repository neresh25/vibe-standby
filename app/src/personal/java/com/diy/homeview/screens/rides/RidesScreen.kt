package com.diy.homeview.screens.rides

import android.content.Intent
import com.diy.homeview.ui.kit.ScreenHeader
import com.diy.homeview.ui.kit.Badge
import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.theme.HvLayout
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.kit.AtmospherePool
import com.diy.homeview.ui.kit.AtmosphereLook
import com.diy.homeview.ui.theme.Appearance
import com.diy.homeview.ui.kit.Atmosphere
import com.diy.homeview.ui.kit.SceneKind
import com.diy.homeview.ui.kit.Scene
import com.diy.homeview.ui.kit.ProvideScene
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.diy.homeview.R
import com.diy.homeview.data.rides.ProviderStatus
import com.diy.homeview.data.rides.RideKind
import com.diy.homeview.data.rides.RideProvider
import com.diy.homeview.data.rides.RideQuote
import com.diy.homeview.data.rides.RideSnapshot
import com.diy.homeview.ui.canvas.DesignCanvas
import com.diy.homeview.ui.kit.GlassBackdropHost
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.GlyphButton
import com.diy.homeview.ui.kit.GlyphIcon
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.ui.kit.staggerIn
import com.diy.homeview.ui.theme.Accent
import com.diy.homeview.ui.theme.HomeViewTheme
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.diy.homeview.ui.canvas.LocalCanvas

// Scene art (DESIGN.md §2: per-screen palettes are scene definitions, not UI colours): a night-road wash.

/** The scene's seed: a deep night-road blue. */
private val RidesSeed = Color(0xFF14233A)

/** A night-road wash with soft pools of cool and warm light for the glass to bend. */
private val RidesLook = AtmosphereLook(
    wash = listOf(Color(0xFF14233A), Color(0xFF0B1424), Color(0xFF05080F)),
    pools = listOf(
        AtmospherePool(Color(0x8C2B6CB0), 0.18f, 0.70f, 0.40f),
        AtmospherePool(Color(0x66C27A1E), 0.78f, 0.30f, 0.34f),
        AtmospherePool(Color(0x5531A08A), 0.62f, 0.92f, 0.36f),
    ),
)

// Layout on the 1280 x 800 canvas (all multiples of 4):
//   header     y 40..176   title block at the left margin, refresh button (and the reader-off pill) at the right
//   columns    y 192..232  "Uber" and "PickMe" over their cells
//   rows       y 240..712  three rows of 144, 20 apart: the vehicle name, then one glass cell per app
private val BaseSideMargin = HvDimens.contentMargin

/** The table is never wider than this; on a wide phone the extra width goes to the sides, centring it. */
private val MaxTableWidth = 1440.dp
private val TableTop = 192.dp
private val RowsTop = 240.dp
private val RowHeight = 144.dp
private val RowGap = HvSpace.s24
private val KindWidth = 300.dp
private val KindChip = 64.dp
private val CellGap = HvSpace.s24
/** The column titles' band (y 192..232). */
private val TitleRowHeight = 40.dp
/** The refresh button and the reader-off pill beside it share this height. */
private val ControlHeight = 72.dp
/**
 * Upright (D17): the refresh controls on a line under the header, then the column titles, then per vehicle its name
 * over its two fare cells.
 */
private val UprightControlsTop = 208.dp
private val UprightTableTop = 312.dp
private val UprightRowsTop = 376.dp
private val UprightLabelGap = HvSpace.s12
/** Upright fare cells are taller: the saving sits under the price. */
private val UprightRowHeight = 176.dp
private val UprightBlock = KindChip + UprightLabelGap + UprightRowHeight

/** The vehicle glyph inside its 64 dp chip. */
private val KindGlyph = 46.dp

/**
 * Ride Home: what it costs right now to get home from here, Uber and PickMe side by side for a tuk, an economy car
 * and a bike. The cheaper fare in each row is marked green. Tapping a fare opens that app to book; Refresh reads
 * both apps again (the phone briefly shows Uber, then PickMe, then comes back).
 */
@Composable
fun RidesScreen(modifier: Modifier = Modifier) {
    val repo = com.diy.homeview.edition.LocalRides.current
    val snapshot by repo.rides.collectAsState()
    val readerOn by repo.readerEnabled.collectAsState()
    val context = LocalContext.current
    val canvas = LocalCanvas.current
    val SideMargin = maxOf(canvas.side(BaseSideMargin), (canvas.width - MaxTableWidth) / 2)

    ProvideScene(Scene(SceneKind.Atmosphere, Appearance.Dark, RidesSeed)) {
    GlassBackdropHost(
        background = { Atmosphere(RidesSeed, Appearance.Dark, look = RidesLook) },
        modifier = modifier.pointerInput(Unit) { detectTapGestures { } },
    ) {
        // Header
        ScreenHeader(
            eyebrow = stringResource(R.string.rides_eyebrow),
            title = stringResource(R.string.rides_title),
            subtitle = statusLine(snapshot),
            modifier = Modifier.padding(start = SideMargin, top = canvas.top(HvLayout.headerTop)),
        )

        val upright = canvas.isPortrait
        val topShift = canvas.top(HvLayout.headerTop) - HvLayout.headerTop
        Row(
            if (upright) {
                Modifier.padding(start = SideMargin, top = UprightControlsTop + topShift)
            } else {
                Modifier.align(Alignment.TopEnd).padding(end = SideMargin, top = HvSpace.s48)
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HvSpace.s16),
        ) {
            if (!readerOn) {
                GlassTile(
                    Modifier.height(ControlHeight),
                    shape = HvRadius.full,
                    liquid = true,
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                ) {
                    Column(
                        Modifier.fillMaxHeight().padding(horizontal = HvSpace.s24),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(stringResource(R.string.rides_reader_off_title), style = HvType.label)
                        Text(
                            stringResource(R.string.rides_reader_off_path),
                            style = HvType.micro.copy(color = LocalRoles.current.inkSecondary),
                        )
                    }
                }
            }
            RefreshButton(scanning = snapshot.scanning, onClick = repo::refresh)
        }

        // Column titles
        Row(
            Modifier
                .offset(y = (if (upright) UprightTableTop else TableTop) + topShift)
                .padding(horizontal = SideMargin)
                .fillMaxWidth()
                .height(TitleRowHeight),
            horizontalArrangement = Arrangement.spacedBy(CellGap),
            verticalAlignment = Alignment.Bottom,
        ) {
            if (!upright) Spacer(Modifier.width(KindWidth - CellGap))
            for (provider in RideProvider.entries) {
                ColumnTitle(provider, snapshot.statusOf(provider))
            }
        }

        // Rows
        RideKind.entries.forEachIndexed { i, kind ->
            if (upright) {
                KindLabel(
                    kind,
                    Modifier
                        .offset(y = UprightRowsTop + topShift + (UprightBlock + RowGap) * i)
                        .padding(horizontal = SideMargin)
                        .height(KindChip)
                        .staggerIn(i),
                )
            }
            Row(
                Modifier
                    .offset(
                        y = if (upright) {
                            UprightRowsTop + topShift + (UprightBlock + RowGap) * i + KindChip + UprightLabelGap
                        } else {
                            RowsTop + (RowHeight + RowGap) * i
                        },
                    )
                    .padding(horizontal = SideMargin)
                    .fillMaxWidth()
                    .height(if (upright) UprightRowHeight else RowHeight)
                    .staggerIn(i),
                horizontalArrangement = Arrangement.spacedBy(CellGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!upright) KindLabel(kind, Modifier.width(KindWidth - CellGap))
                val uber = snapshot.quote(RideProvider.Uber, kind)
                val pickMe = snapshot.quote(RideProvider.PickMe, kind)
                for (provider in RideProvider.entries) {
                    val mine = if (provider == RideProvider.Uber) uber else pickMe
                    val other = if (provider == RideProvider.Uber) pickMe else uber
                    FareCell(
                        quote = mine,
                        status = snapshot.statusOf(provider),
                        savingLkr = if (mine != null && other != null) other.lowLkr - mine.lowLkr else null,
                        scanning = snapshot.scanning,
                        onClick = { repo.openForBooking(context, provider) },
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun RowScope.ColumnTitle(provider: RideProvider, status: ProviderStatus) {
    Row(Modifier.weight(1f).padding(start = HvSpace.s24), verticalAlignment = Alignment.Bottom) {
        Text(provider.label, style = HvType.headline)
        status.message?.let {
            Text(
                stringResource(R.string.rides_status_suffix, it),
                style = HvType.caption.copy(color = LocalRoles.current.accentInk(Accent.Orange)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The vehicle's glyph in a round glass chip, then its name over a short description. */
@Composable
private fun KindLabel(kind: RideKind, modifier: Modifier) {
    val roles = LocalRoles.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(KindChip)
                .background(roles.fillSubtle, CircleShape)
                .border(1.dp, roles.fillStrong, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(
                when (kind) {
                    RideKind.Tuk -> Glyph.Tuk
                    RideKind.Car -> Glyph.Car
                    RideKind.Bike -> Glyph.Bike
                },
                size = KindGlyph,
                tint = roles.inkPrimary,
            )
        }
        Column(Modifier.padding(start = HvSpace.s12)) {
            Text(kind.label, style = HvType.title1)
            Text(
                stringResource(
                    when (kind) {
                        RideKind.Tuk -> R.string.rides_kind_tuk
                        RideKind.Car -> R.string.rides_kind_car
                        RideKind.Bike -> R.string.rides_kind_bike
                    },
                ),
                style = HvType.caption.copy(color = roles.inkSecondary),
                maxLines = 1,
            )
        }
    }
}

/**
 * One app's fare for one vehicle. [savingLkr] is how much cheaper this fare is than the other app's (negative when
 * dearer, null when one side is missing). A cheaper fare gets a green tint and a "LKR N less" tag.
 */
@Composable
private fun RowScope.FareCell(
    quote: RideQuote?,
    status: ProviderStatus,
    savingLkr: Int?,
    scanning: Boolean,
    onClick: () -> Unit,
) {
    val cheaper = savingLkr != null && savingLkr > 0
    val roles = LocalRoles.current
    // Upright the cell is too narrow for the price and the saving side by side: the saving goes under the price.
    val stacked = LocalCanvas.current.isPortrait
    // Held as State and read only inside graphicsLayer, so the pulse redraws a layer each frame instead of recomposing.
    val pulse: State<Float>? = if (scanning) {
        val t = rememberInfiniteTransition(label = "scan")
        t.animateFloat(0.35f, 0.8f, HvMotion.pulseLoop(), label = "pulse")
    } else {
        null
    }
    GlassTile(
        Modifier.weight(1f).fillMaxHeight(),
        onClick = if (quote != null) onClick else null,
        tint = if (cheaper && !scanning) roles.accentFill(Accent.Green).copy(alpha = 0.22f) else Color.Transparent,
        liquid = true,
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = HvSpace.s24).graphicsLayer { alpha = pulse?.value ?: 1f },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    quote?.let { priceText(it) } ?: stringResource(R.string.rides_missing),
                    style = HvType.title1.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                )
                val eta = quote?.etaMin?.let { stringResource(R.string.rides_eta, it) }
                Text(
                    quote?.let { q -> listOfNotNull(q.product, eta).joinToString(" · ") }
                        ?: when (status) {
                            ProviderStatus.Idle -> stringResource(R.string.rides_not_checked)
                            ProviderStatus.Ok -> stringResource(R.string.rides_not_offered)
                            else -> status.message.orEmpty()
                        },
                    style = HvType.caption.copy(color = roles.inkSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (stacked && cheaper && !scanning) {
                    Spacer(Modifier.height(HvSpace.s8))
                    Badge(stringResource(R.string.rides_saving, groupDigits(savingLkr!!)))
                }
            }
            if (!stacked && cheaper && !scanning) {
                Badge(stringResource(R.string.rides_saving, groupDigits(savingLkr!!)))
            }
        }
    }
}

@Composable
private fun RefreshButton(scanning: Boolean, onClick: () -> Unit) {
    // Held as State and read only inside graphicsLayer, so the spin redraws a layer each frame instead of recomposing.
    val angle: State<Float>? = if (scanning) {
        val t = rememberInfiniteTransition(label = "spin")
        t.animateFloat(0f, 360f, HvMotion.linearLoop(HvMotion.busySpinMillis), label = "angle")
    } else {
        null
    }
    GlyphButton(
        Glyph.Refresh,
        stringResource(if (scanning) R.string.rides_refresh_busy else R.string.rides_refresh),
        { if (!scanning) onClick() },
        modifier = Modifier.graphicsLayer { rotationZ = angle?.value ?: 0f },
        size = ControlHeight,
        glass = true,
    )
}

/** "Checked 4 min ago", ticking every 30 s. */
@Composable
private fun statusLine(snapshot: RideSnapshot): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }
    // Built in composition (not cached in a top-level val), so a locale or 12/24-hour change is picked up.
    val locale = LocalConfiguration.current.locales[0]
    val is24 = DateFormat.is24HourFormat(LocalContext.current)
    val clock = remember(locale, is24) { DateTimeFormatter.ofPattern(if (is24) "H:mm" else "h:mm a", locale) }
    if (snapshot.scanning) return stringResource(R.string.rides_status_checking)
    val at = snapshot.checkedAtMillis ?: return stringResource(R.string.rides_status_never)
    val minutes = ((now - at) / 60_000).coerceAtLeast(0)
    return when {
        minutes < 1 -> stringResource(R.string.rides_status_just_now)
        minutes < 60 -> pluralStringResource(R.plurals.rides_status_minutes_ago, minutes.toInt(), minutes.toInt())
        else -> stringResource(R.string.rides_status_checked_at, clock.format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())))
    }
}

@Composable
private fun priceText(q: RideQuote): String =
    if (q.highLkr > q.lowLkr) {
        stringResource(R.string.rides_price_range, groupDigits(q.lowLkr), groupDigits(q.highLkr))
    } else {
        stringResource(R.string.rides_price, groupDigits(q.lowLkr))
    }

private fun groupDigits(n: Int): String = NumberFormat.getIntegerInstance(Locale.getDefault()).format(n)

@Preview(widthDp = 1280, heightDp = 800, name = "Ride Home")
@Composable
private fun RidesScreenPreview() {
    HomeViewTheme { DesignCanvas { RidesScreen() } }
}

@Preview(widthDp = 1715, heightDp = 800, name = "Ride Home S23")
@Composable
private fun RidesS23Preview() {
    HomeViewTheme { DesignCanvas { RidesScreen() } }
}
