package com.diy.homeview.screens.nowplaying

import com.diy.homeview.ui.theme.HvMotion
import com.diy.homeview.ui.kit.EmptyState
import com.diy.homeview.ui.theme.Appearance
import com.diy.homeview.ui.kit.SceneKind
import com.diy.homeview.ui.kit.Scene
import com.diy.homeview.ui.kit.ProvideScene
import com.diy.homeview.ui.kit.LocalRoles
import com.diy.homeview.R
import com.diy.homeview.dev.LocalAppSettings
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import android.os.SystemClock
import com.diy.homeview.ui.kit.underOverlay
import com.diy.homeview.ui.theme.HvSpace
import com.diy.homeview.ui.kit.OverlayHost
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.diy.homeview.data.LocalAppData
import com.diy.homeview.data.media.rememberPhoneVolume
import com.diy.homeview.data.lyrics.Lyrics
import com.diy.homeview.data.lyrics.LyricsQuery
import com.diy.homeview.data.media.NowPlayingState
import com.diy.homeview.ui.canvas.DesignCanvas
import com.diy.homeview.ui.canvas.LocalCanvas
import com.diy.homeview.nav.LocalScreenLock
import com.diy.homeview.ui.kit.GlassTile
import com.diy.homeview.ui.kit.GlassBackdropHost
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.diy.homeview.ui.theme.HomeViewTheme
import com.diy.homeview.ui.theme.HvDimens
import com.diy.homeview.ui.theme.HvType

enum class NpView { Main, Lyrics, Ambient }

private enum class NpPanel { Queue, Devices }

sealed interface LyricsUi {
    data object Loading : LyricsUi
    data class Ready(val lyrics: Lyrics) : LyricsUi
    data object Unavailable : LyricsUi
}

/** Everything the Now Playing views can do. Built once here so the views stay free of data code. */
class NpActions(
    val onShowMain: () -> Unit,
    val onShowLyrics: () -> Unit,
    val onShowAmbient: () -> Unit,
    val onQueue: () -> Unit,
    val onDevices: () -> Unit,
    val onTogglePlay: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onSkip: (Long) -> Unit,
    val onVolume: (Int) -> Unit,
)

/**
 * Now Playing. Three views (main, lyrics, ambient) over a blurred artwork background, plus the queue
 * and output-device panels. All data comes from LocalAppData (sample or live Spotify).
 */
@Composable
fun NowPlayingScreen(modifier: Modifier = Modifier) {
    val data = LocalAppData.current
    val repo = data.nowPlaying
    val state by repo.nowPlaying.collectAsState()
    val phone = rememberPhoneVolume(state?.deviceName)
    val message by repo.message.collectAsState()
    var view by remember { mutableStateOf(NpView.Main) }
    // The Ambient view never shows the position, so it doesn't tick there (no work every frame).
    val position = rememberPlaybackPosition(state, ticking = view != NpView.Ambient)
    val lyrics = rememberLyrics(state)
    val lite = !LocalAppSettings.current.blurEnabled
    var panel by remember { mutableStateOf<NpPanel?>(null) }
    // Over the lock screen (D16, 2026-12-07): music controls and the artwork like Android's own lock screen, but no
    // lyrics and no queue. Locking while either is open goes back to the main view.
    val locked = com.diy.homeview.ui.display.LocalPrivacy.current.locked
    LaunchedEffect(locked) {
        if (locked) {
            if (view == NpView.Lyrics) view = NpView.Main
            if (panel == NpPanel.Queue) panel = null
        }
    }

    BackHandler(enabled = view != NpView.Main && panel == null) { view = NpView.Main }

    val actions = remember(repo, phone) {
        NpActions(
            onShowMain = { view = NpView.Main },
            onShowLyrics = { view = NpView.Lyrics },
            onShowAmbient = { view = NpView.Ambient },
            onQueue = { panel = NpPanel.Queue },
            onDevices = { panel = NpPanel.Devices },
            onTogglePlay = repo::togglePlayPause,
            onNext = repo::next,
            onPrevious = repo::previous,
            onSeek = repo::seekTo,
            onSkip = repo::skipBy,
            onVolume = { p -> if (phone != null) phone.set(p) else repo.setVolume(p) },
        )
    }

    ProvideScene(Scene(SceneKind.Live, Appearance.Dark, glassSeed(state?.colors?.vibrant))) {
    Box(modifier.fillMaxSize()) {
        // The host gives the glass panel (and the output pill) the blurred artwork to look through.
        GlassBackdropHost(
            background = { NowPlayingBackground(state) },
            modifier = Modifier.fillMaxSize().underOverlay(panel != null),
            // The artwork crossfades by itself when the song changes; glass re-reads it once a second.
            live = true,
            sceneKey = "now-playing",
            // A new cover: the glass takes its colours as soon as the background has crossfaded, not up to 8 s later.
            refreshKey = state?.artwork,
            refreshSettleMillis = HvMotion.artBackgroundFadeMillis + 50L,
        ) {

        val current = if (phone != null) state?.copy(volumePercent = phone.percent) else state
        if (current == null) {
            NothingPlaying(message)
        } else {
            AnimatedContent(
                targetState = view,
                transitionSpec = {
                    (fadeIn(HvMotion.effect(lite)) + scaleIn(HvMotion.nav(lite), initialScale = HvMotion.contentScale))
                        .togetherWith(fadeOut(HvMotion.effect(lite)))
                },
                label = "npView",
            ) { v ->
                when (v) {
                    NpView.Main -> NowPlayingMain(current, position, actions, hasLyrics = !locked && lyrics !is LyricsUi.Unavailable, showQueue = !locked)
                    NpView.Lyrics -> LyricsView(current, lyrics, position, actions)
                    NpView.Ambient -> AmbientView(current, actions)
                }
            }
            // The small clock (turned on from the top-right pill), top left on the main and ambient views. Not with the
            // lyrics: upright, their title row is up there.
            if (LocalAppSettings.current.npClock && view != NpView.Lyrics) {
                NowPlayingClock(Modifier.align(Alignment.TopStart))
            }
            // Stay-on lock, bottom right on the lyrics and ambient views. On the main view it is in the controls menu (top
            // right). Hidden while the queue or output panel is open.
            if (panel == null && view != NpView.Main) {
                val lock = LocalScreenLock.current
                LockButton(
                    locked = lock.locked,
                    onToggle = { lock.locked = !lock.locked },
                    water = current.colors.vibrant,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(
                        end = LocalCanvas.current.side(HvDimens.contentMargin),
                        bottom = if (view == NpView.Ambient) HvSpace.s12 else HvDimens.contentMargin,
                    ),
                )
            }
            message?.let {
                GlassTile(Modifier.align(Alignment.BottomCenter).padding(bottom = HvSpace.s24)) {
                    Text(it, style = HvType.caption.copy(color = LocalRoles.current.inkSecondary), modifier = Modifier.padding(horizontal = HvSpace.s24, vertical = HvSpace.s12))
                }
            }
        }

        }

        // Keep showing the last panel while it animates out.
        var lastPanel by remember { mutableStateOf(NpPanel.Queue) }
        panel?.let { lastPanel = it }
        OverlayHost(visible = panel != null) {
            when (lastPanel) {
                NpPanel.Queue -> QueuePanel(repo, onClose = { panel = null })
                NpPanel.Devices -> DevicesPanel(repo, onClose = { panel = null })
            }
        }
    }
    }
}

/** The time, top left, on the same line as the output pill on the right. Changes once a minute. */
@Composable
private fun NowPlayingClock(modifier: Modifier = Modifier) {
    val canvas = LocalCanvas.current
    val time by com.diy.homeview.ui.kit.rememberTimeText()
    Box(
        modifier
            .padding(start = canvas.side(HvDimens.contentMargin), top = canvas.top(HvDimens.contentMargin))
            .height(NowPlayingPillHeight),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(time, style = NowPlayingClockStyle, maxLines = 1)
    }
}

private val NowPlayingClockStyle = HvType.display.copy(fontFeatureSettings = "tnum")

@Composable
private fun NothingPlaying(message: String?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // Every empty state has one way forward (DESIGN §9): without access, a button straight to the switch.
    val hasAccess = com.diy.homeview.screens.settings.hasNotificationAccess(context)
    Box(Modifier.fillMaxSize()) {
        androidx.compose.foundation.layout.Column(
            Modifier.align(Alignment.Center).padding(horizontal = HvDimens.contentMargin * 3),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(com.diy.homeview.ui.theme.HvSpace.s24),
        ) {
            EmptyState(
                title = stringResource(R.string.np_nothing_playing),
                body = message ?: stringResource(R.string.np_nothing_playing_body),
            )
            if (!hasAccess) {
                com.diy.homeview.ui.kit.PillButton(
                    stringResource(R.string.settings_music_open),
                    {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                    style = com.diy.homeview.ui.kit.PillStyle.Filled,
                )
            }
        }
    }
}

/**
 * The live position as a lambda, so only drawing re-runs every frame while a song plays.
 * Between Spotify updates it advances with the clock (see NowPlayingState.positionAt).
 * With [ticking] false it is read once and then holds still (for views that don't show it); turning it back on
 * re-reads it at once.
 */
@Composable
fun rememberPlaybackPosition(state: NowPlayingState?, ticking: Boolean = true): () -> Long {
    val position = remember { mutableLongStateOf(0L) }
    val playing = state?.isPlaying == true
    LaunchedEffect(state?.id, state?.positionMs, state?.anchorElapsedMs, playing, ticking) {
        val refresh = { position.longValue = state?.positionAt(SystemClock.elapsedRealtime()) ?: 0L }
        refresh()
        if (playing && ticking) while (true) withFrameMillis { refresh() }
    }
    return { position.longValue }
}

/** Looks up lyrics whenever the track changes. Podcasts have none. */
@Composable
private fun rememberLyrics(state: NowPlayingState?): LyricsUi {
    val repo = LocalAppData.current.lyrics
    val id = state?.id
    return produceState<LyricsUi>(LyricsUi.Loading, id, repo) {
        val s = state
        if (s == null || s.isEpisode) {
            value = LyricsUi.Unavailable
            return@produceState
        }
        value = LyricsUi.Loading
        val found = repo.lyricsFor(LyricsQuery(s.id, s.title, s.artist, s.album, s.durationMs))
        value = if (found != null) LyricsUi.Ready(found) else LyricsUi.Unavailable
    }.value
}

@Preview(widthDp = 1280, heightDp = 800, name = "Now Playing (sample)")
@Composable
private fun NowPlayingPreview() {
    HomeViewTheme { DesignCanvas { NowPlayingScreen() } }
}

@Preview(widthDp = 1715, heightDp = 800, name = "Now Playing S23 (sample)")
@Composable
private fun NowPlayingS23Preview() {
    HomeViewTheme { DesignCanvas { NowPlayingScreen() } }
}

/**
 * The glass tint for this artwork. A black-and-white or washed-out cover has no real colour, and Palette then picks a
 * faint muddy one (a grey cover turned the panel olive), so below this saturation the glass keeps its neutral tint.
 */
private fun glassSeed(vibrant: Color?): Color {
    if (vibrant == null) return Color.Unspecified
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(vibrant.toArgb(), hsv)
    return if (hsv[1] < MinGlassSaturation || hsv[2] < MinGlassBrightness) Color.Unspecified else vibrant
}

private const val MinGlassSaturation = 0.30f
private const val MinGlassBrightness = 0.20f
