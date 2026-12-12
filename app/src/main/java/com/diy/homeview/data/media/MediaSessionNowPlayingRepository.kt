package com.diy.homeview.data.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Now Playing from the Spotify app on this very device, read from its media session (the same data as the lock-screen
 * music card). No network, no sign-in, no polling: Android calls us when the track or play state changes, and the
 * position moves smoothly between calls (see NowPlayingState.positionAt). Needs Notification access for HomeView.
 */
class MediaSessionNowPlayingRepository(
    context: Context,
    private val artworkLoader: ArtworkLoader = ArtworkLoader(),
) : NowPlayingRepository {

    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val manager = app.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val listener = ComponentName(app, MediaListenerService::class.java)

    private val state = MutableStateFlow<NowPlayingState?>(null)
    private val problem = MutableStateFlow<String?>(null)
    override val nowPlaying: StateFlow<NowPlayingState?> = state.asStateFlow()
    override val message: StateFlow<String?> = problem.asStateFlow()

    private var controller: MediaController? = null
    private var attached = false
    private var optimisticUntil = 0L
    private var artworkKey: String? = null
    private var artworkJob: kotlinx.coroutines.Job? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { pick(it.orEmpty()) }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
        override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
        override fun onSessionDestroyed() = attach()
    }

    init {
        attach()
    }

    /** Whether the user has switched Notification access on for HomeView. */
    private fun hasAccess(): Boolean =
        Settings.Secure.getString(app.contentResolver, "enabled_notification_listeners")
            ?.contains(app.packageName) == true

    private fun attach() {
        if (!hasAccess()) {
            problem.value = NEEDS_ACCESS
            state.value = null
            controller = null
            return
        }
        try {
            if (!attached) {
                manager.addOnActiveSessionsChangedListener(sessionsListener, listener)
                attached = true
            }
            pick(manager.getActiveSessions(listener))
        } catch (e: SecurityException) {
            problem.value = NEEDS_ACCESS
        }
    }

    private fun detach() {
        controller?.unregisterCallback(callback)
        controller = null
        if (attached) {
            runCatching { manager.removeOnActiveSessionsChangedListener(sessionsListener) }
            attached = false
        }
    }

    /** Whatever is playing first (any music app); otherwise a paused Spotify session; otherwise the first session. */
    private fun pick(sessions: List<MediaController>) {
        val best = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: sessions.firstOrNull { it.packageName == SPOTIFY }
            ?: sessions.firstOrNull()
        if (best?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = best
            best?.registerCallback(callback)
        }
        refresh()
    }

    private fun refresh() {
        val c = controller
        val meta = c?.metadata
        val pb = c?.playbackState
        if (c == null || meta == null || pb == null) {
            state.value = null
            problem.value = if (hasAccess()) "Start a song in your music app and it will appear here." else NEEDS_ACCESS
            return
        }
        problem.value = null

        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = (meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)).orEmpty()
        val mediaId = meta.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)
        val id = mediaId ?: "$title|$artist"
        val playing = pb.state == PlaybackState.STATE_PLAYING || pb.state == PlaybackState.STATE_BUFFERING
        val now = SystemClock.elapsedRealtime()

        // A play-state change just made by a control: keep our own numbers until the session catches up.
        val prev = state.value
        var isPlaying = playing
        var position = pb.position.coerceAtLeast(0L)
        var anchor = if (pb.lastPositionUpdateTime > 0) pb.lastPositionUpdateTime else now
        if (prev != null && prev.id == id && now < optimisticUntil) {
            isPlaying = prev.isPlaying
            position = prev.positionMs
            anchor = prev.anchorElapsedMs
        }

        state.value = NowPlayingState(
            id = id,
            title = title,
            artist = artist,
            album = meta.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
            durationMs = meta.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L),
            positionMs = position,
            anchorElapsedMs = anchor,
            isPlaying = isPlaying,
            isEpisode = mediaId?.startsWith("spotify:episode:") == true,
            artworkUrl = null,
            // Keep the previous artwork until the new one is ready, so the background crossfades.
            artwork = prev?.artwork,
            colors = prev?.colors ?: ArtworkColors.Fallback,
            volumePercent = volume(),
            deviceName = Build.MODEL,
        )

        val art: Bitmap? = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        // Spotify first sends its own grey disc as the cover while the real one loads, then the real cover for the
        // same song a moment later, so the cover is told apart by its pixels, not only by the track. Reload when the
        // picture changed, or when it was lost (the state was cleared while the session dropped out) and came back.
        val artKey = art?.let { "$id|${fingerprint(it)}" }
        val lost = state.value?.artwork == null && artworkJob?.isActive != true
        if (art != null && (artKey != artworkKey || lost)) {
            artworkKey = artKey
            artworkJob?.cancel()
            artworkJob = scope.launch {
                val result = artworkLoader.fromBitmap(artKey!!, art)
                // Ignore a result for a track that is no longer showing.
                state.update { cur -> if (cur?.id == id) cur.copy(artwork = result.bitmap, colors = result.colors) else cur }
            }
        }
    }

    /** A cheap identity for a cover: its size and 64 sampled pixels (the session hands a new Bitmap object each call). */
    private fun fingerprint(b: Bitmap): Int {
        if (b.config == Bitmap.Config.HARDWARE) return b.width * 31 + b.height  // pixels cannot be read
        var h = b.width * 31 + b.height
        for (i in 0 until 8) for (j in 0 until 8) {
            h = h * 31 + b.getPixel((b.width - 1) * i / 7, (b.height - 1) * j / 7)
        }
        return h
    }

    private fun volume(): Int {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return (audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max).roundToInt()
    }

    override fun setActive(active: Boolean) {
        if (active) attach() else detach()
    }

    override fun close() {
        detach()
        scope.cancel()
    }

    private fun optimistic(change: (NowPlayingState, Long) -> NowPlayingState) {
        val now = SystemClock.elapsedRealtime()
        state.update { it?.let { s -> change(s, now) } }
        optimisticUntil = now + 1500
    }

    override fun togglePlayPause() {
        val s = state.value ?: return
        val controls = controller?.transportControls ?: return
        optimistic { st, now -> st.copy(isPlaying = !s.isPlaying, positionMs = st.positionAt(now), anchorElapsedMs = now) }
        if (s.isPlaying) controls.pause() else controls.play()
    }

    override fun next() {
        controller?.transportControls?.skipToNext()
    }

    override fun previous() {
        controller?.transportControls?.skipToPrevious()
    }

    override fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0)
        optimistic { st, now -> st.copy(positionMs = target.coerceAtMost(st.durationMs), anchorElapsedMs = now) }
        controller?.transportControls?.seekTo(target)
    }

    override fun skipBy(deltaMs: Long) {
        val s = state.value ?: return
        seekTo(s.positionAt(SystemClock.elapsedRealtime()) + deltaMs)
    }

    override fun setVolume(percent: Int) {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val step = (percent.coerceIn(0, 100) / 100f * max).roundToInt()
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0)
        state.update { it?.copy(volumePercent = percent.coerceIn(0, 100)) }
    }

    override suspend fun queue(): List<QueueItem> =
        controller?.queue.orEmpty().mapNotNull { item ->
            val d = item.description
            d.title?.let { QueueItem(it.toString(), d.subtitle?.toString().orEmpty()) }
        }

    override suspend fun devices(): List<OutputDevice> = listOf(OutputDevice("this-phone", Build.MODEL, true))

    override fun transferTo(deviceId: String) {}

    private companion object {
        const val SPOTIFY = "com.spotify.music"
        const val NEEDS_ACCESS = "Turn on Notification access for Vibe to show music."
    }
}
