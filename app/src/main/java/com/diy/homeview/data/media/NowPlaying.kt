package com.diy.homeview.data.media

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.flow.StateFlow

/** Colours read from the artwork. Used for the tinted blurred background and placeholders. */
data class ArtworkColors(val dominant: Color, val dark: Color, val vibrant: Color) {
    companion object {
        val Fallback = ArtworkColors(Color(0xFF3A3A3C), Color(0xFF111113), Color(0xFF5A5A5E))
    }
}

data class NowPlayingState(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    /** Playback position at [anchorElapsedMs]. Use [positionAt] to get the live position. */
    val positionMs: Long,
    /** SystemClock.elapsedRealtime() at the moment [positionMs] was true. */
    val anchorElapsedMs: Long,
    val isPlaying: Boolean,
    /** true for a podcast episode (shows skip 15 / 30 and speed instead of previous / next). */
    val isEpisode: Boolean,
    val artworkUrl: String?,
    val artwork: ImageBitmap?,
    val colors: ArtworkColors,
    /** null when the playing device cannot report or set its volume. */
    val volumePercent: Int?,
    val deviceName: String,
) {
    /** Live position: while playing it advances with the clock, so the UI can move smoothly between polls. */
    fun positionAt(nowElapsedMs: Long): Long {
        val p = if (isPlaying) positionMs + (nowElapsedMs - anchorElapsedMs) else positionMs
        return p.coerceIn(0L, durationMs.coerceAtLeast(0L))
    }
}

data class QueueItem(val title: String, val artist: String)

data class OutputDevice(val id: String, val name: String, val isActive: Boolean)

/**
 * Screens only talk to this interface. Implementations: [SampleNowPlayingRepository] (offline)
 * and MediaSessionNowPlayingRepository (live, from the phone's own media player).
 */
interface NowPlayingRepository {
    /** null = nothing playing. */
    val nowPlaying: StateFlow<NowPlayingState?>

    /** Short problem text to show on screen, e.g. "No active Spotify device". null when all is fine. */
    val message: StateFlow<String?>

    fun togglePlayPause()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
    fun skipBy(deltaMs: Long)
    fun setVolume(percent: Int)
    suspend fun queue(): List<QueueItem>
    suspend fun devices(): List<OutputDevice>
    fun transferTo(deviceId: String)

    /** Called when the app goes to the background (false) or comes back (true). Live repositories pause polling. */
    fun setActive(active: Boolean) {}

    /**
     * Standby mode: poll no more often than every [minMillis]. null = back to the normal pace. Live repositories
     * only; the sample one ignores it.
     */
    fun setPollInterval(minMillis: Long?) {}

    /** Stops background work. */
    fun close() {}
}
