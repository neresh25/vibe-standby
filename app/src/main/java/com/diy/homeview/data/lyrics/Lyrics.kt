package com.diy.homeview.data.lyrics

import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.FileNotFoundException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

/** One timed line. LRCLIB gives a start time per line, not per word. */
data class LyricLine(val startMs: Long, val text: String)

data class Lyrics(val lines: List<LyricLine>)

data class LyricsQuery(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
)

/** Screens only talk to this interface. null = no lyrics for this track. */
interface LyricsRepository {
    suspend fun lyricsFor(query: LyricsQuery): Lyrics?
}

/** Reads LRC text such as "[01:23.45] some words" into timed lines. */
object LrcParser {
    private val tag = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parse(lrc: String): List<LyricLine> {
        val out = mutableListOf<LyricLine>()
        for (raw in lrc.lines()) {
            val tags = tag.findAll(raw).toList()
            if (tags.isEmpty()) continue
            val text = raw.substring(tags.last().range.last + 1).trim()
            if (text.isEmpty()) continue
            for (m in tags) {
                val minutes = m.groupValues[1].toLong()
                val seconds = m.groupValues[2].toLong()
                val fraction = m.groupValues[3].padEnd(3, '0').take(3).toLong()
                out += LyricLine(minutes * 60_000 + seconds * 1000 + fraction, text)
            }
        }
        return out.sortedBy { it.startMs }
    }
}

/** Free synced lyrics from https://lrclib.net (no key needed). */
class LrclibLyricsRepository : LyricsRepository {
    private class Entry(val lyrics: Lyrics?)

    private val cache = LruCache<String, Entry>(24)

    override suspend fun lyricsFor(query: LyricsQuery): Lyrics? = withContext(Dispatchers.IO) {
        cache.get(query.id)?.let { return@withContext it.lyrics }
        try {
            val found = exact(query) ?: search(query)
            cache.put(query.id, Entry(found)) // "not found" is cached too, so we don't ask again every time
            found
        } catch (e: Exception) {
            null // network trouble: don't cache, try again next time
        }
    }

    private fun exact(q: LyricsQuery): Lyrics? {
        val url = "https://lrclib.net/api/get?track_name=${enc(q.title)}&artist_name=${enc(q.artist)}" +
            "&album_name=${enc(q.album)}&duration=${q.durationMs / 1000}"
        val text = get(url) ?: return null
        return fromObject(JSONObject(text))
    }

    private fun search(q: LyricsQuery): Lyrics? {
        val url = "https://lrclib.net/api/search?track_name=${enc(q.title)}&artist_name=${enc(q.artist)}"
        val array = JSONArray(get(url) ?: return null)
        val candidates = (0 until array.length()).map { array.getJSONObject(it) }
            .filter { !it.isNull("syncedLyrics") && it.optString("syncedLyrics").isNotBlank() }
        val best = candidates.firstOrNull { abs(it.optDouble("duration") - q.durationMs / 1000.0) <= 5 }
            ?: candidates.firstOrNull()
        return best?.let { fromObject(it) }
    }

    private fun fromObject(obj: JSONObject): Lyrics? {
        if (obj.optBoolean("instrumental")) return null
        if (obj.isNull("syncedLyrics")) return null
        val lines = LrcParser.parse(obj.optString("syncedLyrics"))
        return if (lines.isEmpty()) null else Lyrics(lines)
    }

    /** Returns the body, or null for HTTP 404. */
    private fun get(url: String): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "Vibe/1.0 (personal display app)")
            return try {
                if (conn.responseCode == 404) null else conn.inputStream.bufferedReader().readText()
            } catch (e: FileNotFoundException) {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}

/** Made-up lyrics for the sample tracks, so the lyrics view can be tried offline. */
class SampleLyricsRepository : LyricsRepository {
    private val words = listOf(
        "Streetlights wake up one by one",
        "We keep driving toward the sun",
        "Nothing to prove and nowhere to be",
        "Just the radio and you and me",
        "Hold the moment, let it ring",
        "Every little thing is glowing",
        "Wind is humming through the glass",
        "Let the afternoon go slow",
        "Count the miles in golden light",
        "Say the words we both know",
        "Hands up high and eyes alight",
        "Take me home the long way round",
    )

    override suspend fun lyricsFor(query: LyricsQuery): Lyrics? {
        if (!query.id.startsWith("sample-track")) return null
        val step = 6_000L
        return Lyrics(words.mapIndexed { i, text -> LyricLine(4_000 + i * step, text) })
    }
}
