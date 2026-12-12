package com.diy.homeview.data.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.SystemClock
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Offline player with three made-up tracks (two songs and one podcast episode),
 * so every Now Playing control and view can be tried without Spotify.
 */
class SampleNowPlayingRepository(scope: CoroutineScope) : NowPlayingRepository {

    private class Track(
        val id: String,
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Long,
        val isEpisode: Boolean,
        val top: Color,
        val bottom: Color,
    )

    private val tracks = listOf(
        Track("sample-track-1", "Golden Hour Drive", "The Sample Band", "Demo Reel", 200_000, false, Color(0xFFF2A33A), Color(0xFF7A2E1C)),
        Track("sample-track-2", "Blue Static", "Night Signals", "Low Light", 185_000, false, Color(0xFF4A7BE8), Color(0xFF1A1F5C)),
        Track("sample-episode-1", "Episode 12: Building a Smart Display", "The DIY Hour", "The DIY Hour", 1_800_000, true, Color(0xFF3FA66B), Color(0xFF123B2A)),
    )
    private val artworks = tracks.map { makeArtwork(it) }
    private var index = 0
    private var volume = 60

    private val state = MutableStateFlow<NowPlayingState?>(build(0, playing = false, positionMs = 0))
    override val nowPlaying: StateFlow<NowPlayingState?> = state.asStateFlow()
    override val message: StateFlow<String?> = MutableStateFlow(null).asStateFlow()

    init {
        // Move on to the next track when one finishes.
        scope.launch {
            while (true) {
                delay(500)
                val s = state.value ?: continue
                if (s.isPlaying && s.positionAt(SystemClock.elapsedRealtime()) >= s.durationMs) next()
            }
        }
    }

    override fun togglePlayPause() = update { s, now ->
        s.copy(isPlaying = !s.isPlaying, positionMs = s.positionAt(now), anchorElapsedMs = now)
    }

    override fun next() {
        index = (index + 1) % tracks.size
        val playing = state.value?.isPlaying ?: false
        state.value = build(index, playing, 0)
    }

    override fun previous() {
        val s = state.value ?: return
        if (s.positionAt(SystemClock.elapsedRealtime()) > 3_000) {
            seekTo(0)
        } else {
            index = (index - 1 + tracks.size) % tracks.size
            state.value = build(index, s.isPlaying, 0)
        }
    }

    override fun seekTo(positionMs: Long) = update { s, now ->
        s.copy(positionMs = positionMs.coerceIn(0, s.durationMs), anchorElapsedMs = now)
    }

    override fun skipBy(deltaMs: Long) = update { s, now ->
        s.copy(positionMs = (s.positionAt(now) + deltaMs).coerceIn(0, s.durationMs), anchorElapsedMs = now)
    }

    override fun setVolume(percent: Int) {
        volume = percent.coerceIn(0, 100)
        update { s, _ -> s.copy(volumePercent = volume) }
    }

    override suspend fun queue(): List<QueueItem> =
        (1..4).map { tracks[(index + it) % tracks.size] }.map { QueueItem(it.title, it.artist) }

    override suspend fun devices(): List<OutputDevice> = listOf(
        OutputDevice("sample-1", "Living Room (sample)", true),
        OutputDevice("sample-2", "Bedroom (sample)", false),
    )

    override fun transferTo(deviceId: String) {}

    private fun update(change: (NowPlayingState, Long) -> NowPlayingState) {
        val now = SystemClock.elapsedRealtime()
        state.update { it?.let { s -> change(s, now) } }
    }

    private fun build(i: Int, playing: Boolean, positionMs: Long): NowPlayingState {
        val t = tracks[i]
        return NowPlayingState(
            id = t.id,
            title = t.title,
            artist = t.artist,
            album = t.album,
            durationMs = t.durationMs,
            positionMs = positionMs,
            anchorElapsedMs = SystemClock.elapsedRealtime(),
            isPlaying = playing,
            isEpisode = t.isEpisode,
            artworkUrl = null,
            artwork = artworks[i],
            colors = ArtworkColors(t.top, lerp(t.bottom, Color.Black, 0.35f), lerp(t.top, Color.White, 0.2f)),
            volumePercent = volume,
            deviceName = "Sample device",
        )
    }

    private fun makeArtwork(t: Track) = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888).also { bmp ->
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 640f, 640f, t.top.toArgb(), t.bottom.toArgb(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 640f, 640f, paint)
        paint.shader = null
        paint.color = Color.White.copy(alpha = 0.18f).toArgb()
        canvas.drawCircle(440f, 200f, 170f, paint)
        paint.color = Color.Black.copy(alpha = 0.16f).toArgb()
        canvas.drawCircle(180f, 470f, 220f, paint)
    }.asImageBitmap()
}
