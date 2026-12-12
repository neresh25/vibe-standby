package com.diy.homeview.screens.timer

import android.os.SystemClock
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.ui.kit.pressScale
import com.diy.homeview.ui.theme.HvLayout
import com.diy.homeview.ui.theme.HvMotion
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.diy.homeview.dev.LocalAppSettings
import com.diy.homeview.ui.kit.Atmosphere
import com.diy.homeview.ui.kit.GlassBackdropHost
import com.diy.homeview.ui.theme.Appearance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.diy.homeview.R
import com.diy.homeview.data.LocalAppData
import com.diy.homeview.ui.canvas.DesignCanvas
import com.diy.homeview.ui.canvas.LocalCanvas
import com.diy.homeview.ui.kit.BigNumber
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.Glyph
import com.diy.homeview.ui.kit.Haptic
import com.diy.homeview.ui.kit.IconButton
import com.diy.homeview.ui.kit.IconButtonSize
import com.diy.homeview.ui.kit.IconStyle
import com.diy.homeview.ui.kit.ProvideScene
import com.diy.homeview.ui.kit.Scene
import com.diy.homeview.ui.kit.SceneKind
import com.diy.homeview.ui.kit.staggerIn
import com.diy.homeview.ui.theme.HomeViewTheme
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.theme.HvRadius
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.theme.HvType
import kotlinx.coroutines.delay

// Scene art (DESIGN.md §2): the Timer's cool blue, also the tint of the floating TimerPill so both read as one thing.
internal val TimerSeed = androidx.compose.ui.graphics.Color(0xFF2F4A9E)

/** The time box sits this far in from the side margin, clear of the wheel. */
private val TimeBoxInset = 72.dp
/** Fixed width: the box must not resize when 9:59 becomes 10:00. */
private val TimeBoxWidth = 560.dp
/** Tall enough for the title1 "Time's up" with its descenders (36 dp clipped the bottom of the letters). */
private val FinishedLineHeight = 52.dp
private val ButtonsTop = 40.dp
private val ButtonGap = 36.dp
private val AlertTop = 28.dp

/** "10:56" for under an hour, "1:05:00" for an hour or more. */
internal fun formatRemaining(ms: Long): String {
    val total = (ms + 999) / 1000 // round up, so a timer shows 0:01 until it is really done
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/**
 * Timer. A black screen with the time in a box on the left and a faceted wheel half off the right edge: the outer ring is
 * minutes, the inner ring is seconds, and drag either one up to raise it. The wheel shows the time that is set (or left),
 * and turns back toward 0:00 as the timer runs; it is locked while running, so pause to change it. One timer only.
 */
@Composable
fun TimerScreen(modifier: Modifier = Modifier) {
    val repo = LocalAppData.current.timers
    val timers by repo.timers.collectAsState()
    val timer = timers.firstOrNull()

    var setSec by rememberSaveable { mutableIntStateOf(0) } // the length chosen on the wheel while no timer exists
    var runningSec by remember { mutableIntStateOf(0) }     // seconds left on a running timer, changes once a second

    // One wake-up per displayed second while running; nothing at all when paused or idle.
    LaunchedEffect(timer?.id, timer?.running, timer?.remainingAtStartMs) {
        val t = timer ?: return@LaunchedEffect
        if (!t.running) return@LaunchedEffect
        while (true) {
            val rem = t.remainingMs(SystemClock.elapsedRealtime())
            runningSec = ((rem + 999) / 1000).toInt()
            if (rem <= 0) break
            delay(rem - ((rem - 1) / 1000) * 1000)
        }
    }

    val shownSec = when {
        timer == null -> setSec
        timer.running -> runningSec
        else -> ((timer.remainingAtStartMs + 999) / 1000).toInt()
    }.coerceIn(0, 59 * 60 + 59)
    val finished = timer?.finished == true
    val wheelEnabled = timer == null || (!timer.running && !timer.finished)

    // The home screen's glass look on a cool blue backdrop (not the face colour, which can be amber).
    val settings = LocalAppSettings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val permissionAsk = com.diy.homeview.ui.kit.LocalPermissionAsk.current
    val base = TimerSeed

    ProvideScene(Scene(SceneKind.Atmosphere, Appearance.Dark, base)) {
        GlassBackdropHost(
            background = { Atmosphere(base, Appearance.Dark) },
            modifier = modifier.pointerInput(Unit) { detectTapGestures { } },
        ) {
            TimerWheel(
                minutes = shownSec / 60,
                seconds = shownSec % 60,
                enabled = wheelEnabled,
                onChange = { m, s ->
                    val total = m * 60 + s
                    if (timer == null) setSec = total else repo.setRemaining(timer.id, total * 1000L)
                },
            )

            // The Cancel and Play / Pause buttons. Sideways they sit under the time; upright they go to the bottom-left
            // corner, beside the wheel, where a thumb reaches them (Neresh, 2026-11-24: at the top they were hard to reach).
            val canvas = LocalCanvas.current
            val controls = @Composable { rowModifier: Modifier ->
                    // One row sideways; upright a column in the strip left of the wheel (Play at the bottom, nearest the thumb).
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow(
                        rowModifier,
                        horizontalArrangement = Arrangement.spacedBy(ButtonGap),
                        verticalArrangement = Arrangement.spacedBy(ButtonGap),
                        maxItemsInEachRow = if (canvas.isPortrait) 1 else 2,
                    ) {
                        IconButton(
                            Glyph.Close, stringResource(R.string.timer_cancel),
                            onClick = {
                                if (timer != null) repo.cancel(timer.id)
                                setSec = 0
                            },
                            size = IconButtonSize.XLarge,
                            style = IconStyle.Glass,
                            enabled = timer != null || setSec > 0,
                        )
                        when {
                            timer == null -> IconButton(
                                Glyph.Play, stringResource(R.string.timer_start),
                                onClick = {
                                    runningSec = setSec
                                    repo.start(setSec * 1000L)
                                    // The first timer only: if Android may ring it a little late while the phone sleeps,
                                    // explain once and offer the switch (Settings > Timers keeps it for later).
                                    if (!settings.exactAlarmAsked && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                                        !com.diy.homeview.data.timer.TimerAlarm.canBeExact(context)
                                    ) {
                                        settings.markExactAlarmAsked()
                                        permissionAsk.ask(com.diy.homeview.ui.kit.PermissionKind.ExactAlarm)
                                    }
                                },
                                size = IconButtonSize.XLarge, style = IconStyle.Glass, selected = true, enabled = setSec > 0, haptic = Haptic.Confirm,
                            )
                            timer.finished -> Unit
                            timer.running -> IconButton(
                                Glyph.Pause, stringResource(R.string.timer_pause), onClick = { repo.pause(timer.id) },
                                size = IconButtonSize.XLarge, style = IconStyle.Glass, selected = true,
                            )
                            else -> IconButton(
                                Glyph.Play, stringResource(R.string.timer_resume),
                                onClick = {
                                    runningSec = shownSec
                                    repo.resume(timer.id)
                                },
                                size = IconButtonSize.XLarge, style = IconStyle.Glass, selected = true, enabled = shownSec > 0,
                            )
                        }
                    }
            }

            // Sideways: the time and its buttons on the left, beside the wheel. Upright: at the top, above the wheel.
            Column(
                if (canvas.isPortrait) {
                    Modifier.align(Alignment.TopCenter).padding(top = canvas.top(HvLayout.headerTop)).staggerIn(0)
                } else {
                    Modifier.align(Alignment.CenterStart).padding(start = canvas.side(HvDimens.contentMargin) + TimeBoxInset).staggerIn(0)
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GlassTile(Modifier.width(TimeBoxWidth), shape = RoundedCornerShape(HvRadius.tile), liquid = true) {
                    Column(Modifier.fillMaxWidth().padding(vertical = HvSpace.s24), horizontalAlignment = Alignment.CenterHorizontally) {
                        BigNumber("%d:%02d".format(shownSec / 60, shownSec % 60), style = HvType.clockStyle(HvType.numeralM), weight = FontWeight.Bold)
                        Box(Modifier.height(FinishedLineHeight), contentAlignment = Alignment.Center) {
                            if (finished) Text(stringResource(R.string.timer_times_up), style = HvType.title1)
                        }
                    }
                }

                if (!canvas.isPortrait) controls(Modifier.padding(top = ButtonsTop).staggerIn(1))

                AlertModePill(
                    selected = settings.timerAlert,
                    onChange = settings::updateTimerAlert,
                    modifier = Modifier.padding(top = AlertTop).staggerIn(2),
                )
            }
            if (canvas.isPortrait) {
                controls(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = canvas.side(HvDimens.contentMargin), bottom = HvLayout.backBand + HvSpace.s24)
                        .staggerIn(1),
                )
            }
        }
    }
}

private val AlertChoices: List<Int> = listOf(R.string.timer_alert_sound, R.string.timer_alert_vibrate, R.string.timer_alert_both)
private val AlertSegment = 150.dp
/** Gap between the pill's rim and its white thumb. */
private val AlertThumbInset = 6.dp
private val AlertChoicePadding = 14.dp

/**
 * A glass pill with three choices for what happens when the timer ends: a beeping sound, vibration, or both. The white
 * thumb moves like water: the edge it moves toward runs ahead and the edge it leaves trails behind, so it stretches as it
 * goes and then settles with a small wobble.
 */
@Composable
private fun AlertModePill(selected: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val roles = LocalRoles.current
    val previous = remember { mutableIntStateOf(selected) }
    val goingRight = selected > previous.intValue
    SideEffect { previous.intValue = selected }

    val ahead = spring<Float>(dampingRatio = 0.72f, stiffness = 520f)
    val behind = spring<Float>(dampingRatio = 0.80f, stiffness = 200f)
    val left by animateFloatAsState(selected.toFloat(), if (goingRight) behind else ahead, label = "alertLeft")
    val right by animateFloatAsState(selected + 1f, if (goingRight) ahead else behind, label = "alertRight")

    GlassTile(modifier, shape = HvRadius.full, liquid = true) {
        Box(
            Modifier
                .padding(AlertThumbInset)
                .drawBehind {
                    val seg = AlertSegment.toPx()
                    val l = left * seg
                    val r = right * seg
                    drawRoundRect(
                        roles.selected,
                        topLeft = Offset(l, 0f),
                        size = Size((r - l).coerceAtLeast(0f), size.height),
                        cornerRadius = CornerRadius(size.height / 2f),
                    )
                },
        ) {
            Row {
                AlertChoices.forEachIndexed { i, label ->
                    AlertChoice(stringResource(label), selected = i == selected) { onChange(i) }
                }
            }
        }
    }
}

@Composable
private fun AlertChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    val roles = LocalRoles.current
    val ink by animateColorAsState(if (selected) roles.onSelected else roles.inkPrimary, HvMotion.effect(), label = "alertInk")
    Box(
        Modifier
            .width(AlertSegment)
            .pressScale(onClick, role = Role.RadioButton, haptic = Haptic.Tick)
            .semantics { this.selected = selected }
            .padding(vertical = AlertChoicePadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, maxLines = 1, softWrap = false, style = HvType.headline.copy(color = ink))
    }
}

@Preview(widthDp = 1280, heightDp = 800, name = "Timer")
@Composable
private fun TimerPreview() {
    HomeViewTheme { DesignCanvas { TimerScreen() } }
}
