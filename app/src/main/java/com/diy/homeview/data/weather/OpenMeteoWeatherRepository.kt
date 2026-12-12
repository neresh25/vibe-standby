package com.diy.homeview.data.weather

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Live weather from Open-Meteo (free, no key). Refreshes every 10 minutes, or after 2 minutes if the last try
 * failed. Until the first answer it shows the sample snapshot so the screens are never empty.
 * The place is the phone's approximate location once the user allows it ([PhoneLocation], D19), otherwise Colombo.
 * [myLocation] is the label used when the town's name could not be looked up.
 */
class OpenMeteoWeatherRepository(
    private val location: PhoneLocation? = null,
    private val myLocation: String = "My location",
) : WeatherRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val state = MutableStateFlow(SampleWeatherRepository.sampleSnapshot(cityOf(location?.saved() ?: Place.Default)))
    override val weather: StateFlow<WeatherSnapshot> = state.asStateFlow()

    override var locationAllowed by mutableStateOf(location?.permitted() ?: true)
        private set

    private fun cityOf(place: Place) = place.name ?: myLocation

    private var loop: kotlinx.coroutines.Job? = null
    private var lastSuccess = 0L

    /**
     * Polls only while the app is on screen: every 10 minutes (2 after a failure), and at once on coming back if the last
     * answer is older than that. Nothing runs in the background (it used to poll all day, even with the app closed).
     */
    override fun setActive(active: Boolean) {
        loop?.cancel()
        loop = null
        if (!active) return
        locationAllowed = location?.permitted() ?: true
        loop = scope.launch {
            val age = android.os.SystemClock.elapsedRealtime() - lastSuccess
            if (lastSuccess != 0L && age < RefreshMillis) delay(RefreshMillis - age)
            while (true) {
                val place = withContext(Dispatchers.IO) { location?.current() } ?: Place.Default
                val fresh = withContext(Dispatchers.IO) { runCatching { fetch(place) }.getOrNull() }
                if (fresh != null) {
                    state.value = fresh
                    lastSuccess = android.os.SystemClock.elapsedRealtime()
                }
                delay(if (fresh != null) RefreshMillis else RetryMillis)
            }
        }
    }

    /** Location was just allowed: fetch for the new place now instead of at the next refresh. */
    override fun refreshNow() {
        lastSuccess = 0L
        setActive(loop != null)
    }

    override fun close() {
        scope.cancel()
        location?.close()
    }

    private companion object {
        const val RefreshMillis = 10 * 60_000L
        const val RetryMillis = 2 * 60_000L
    }

    private fun fetch(place: Place): WeatherSnapshot {
        val forecastUrl = "https://api.open-meteo.com/v1/forecast?latitude=${place.latText}&longitude=${place.lngText}" +
            "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m,is_day" +
            "&hourly=temperature_2m,precipitation_probability,wind_speed_10m,weather_code,is_day" +
            "&daily=temperature_2m_max,temperature_2m_min,weather_code,sunset" +
            "&timezone=auto&forecast_days=7&wind_speed_unit=kmh"
        val json = JSONObject(get(forecastUrl))

        val current = json.getJSONObject("current")
        val currentTime = LocalDateTime.parse(current.getString("time"))
        val hourFormat = DateTimeFormatter.ofPattern("h a", Locale.getDefault())

        // Hourly: start at the hour we are in and take nine hours.
        val h = json.getJSONObject("hourly")
        val times = h.getJSONArray("time")
        var first = 0
        for (i in 0 until times.length()) {
            if (LocalDateTime.parse(times.getString(i)) >= currentTime.withMinute(0)) {
                first = i
                break
            }
        }
        val hourly = (first until minOf(first + 9, times.length())).map { i ->
            HourForecast(
                label = if (i == first) "Now" else LocalDateTime.parse(times.getString(i)).format(hourFormat),
                hour = LocalDateTime.parse(times.getString(i)).hour,
                isNow = i == first,
                tempC = Math.round(h.getJSONArray("temperature_2m").getDouble(i)).toInt(),
                rainChance = h.getJSONArray("precipitation_probability").optInt(i, 0),
                windKph = Math.round(h.getJSONArray("wind_speed_10m").getDouble(i)).toInt(),
                condition = conditionFor(h.getJSONArray("weather_code").optInt(i, 3)),
                isDay = h.getJSONArray("is_day").optInt(i, 1) == 1,
            )
        }

        // Every hour of the forecast, grouped by day, so any coming day can show its times.
        val byDay = (0 until times.length()).map { i ->
            val t = LocalDateTime.parse(times.getString(i))
            t to HourForecast(
                label = t.format(hourFormat),
                hour = t.hour,
                tempC = Math.round(h.getJSONArray("temperature_2m").optDouble(i, 0.0)).toInt(),
                rainChance = h.getJSONArray("precipitation_probability").optInt(i, 0),
                windKph = Math.round(h.getJSONArray("wind_speed_10m").optDouble(i, 0.0)).toInt(),
                condition = conditionFor(h.getJSONArray("weather_code").optInt(i, 3)),
                isDay = h.getJSONArray("is_day").optInt(i, 1) == 1,
            )
        }.groupBy { it.first.toLocalDate() }

        val d = json.getJSONObject("daily")
        val days = d.getJSONArray("time")
        val daily = (0 until minOf(7, days.length())).map { i ->
            val date = LocalDate.parse(days.getString(i))
            val hours = byDay[date].orEmpty()
                .filter { (t, _) -> i != 0 || t >= currentTime.withMinute(0) }
                .mapIndexed { n, (_, hour) -> if (i == 0 && n == 0) hour.copy(label = "Now") else hour }
            DayForecast(
                label = if (i == 0) "Today" else date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                highC = Math.round(d.getJSONArray("temperature_2m_max").getDouble(i)).toInt(),
                lowC = Math.round(d.getJSONArray("temperature_2m_min").getDouble(i)).toInt(),
                condition = conditionFor(d.getJSONArray("weather_code").optInt(i, 3)),
                date = date,
                rainChance = hours.maxOfOrNull { it.rainChance } ?: 0,
                hours = hours,
            )
        }
        val sunset = runCatching {
            LocalDateTime.parse(d.getJSONArray("sunset").getString(0)).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
        }.getOrDefault("--")

        val aqi = runCatching {
            val air = JSONObject(
                get("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${place.latText}&longitude=${place.lngText}&current=us_aqi"),
            )
            air.getJSONObject("current").getInt("us_aqi")
        }.getOrNull()

        return WeatherSnapshot(
            city = cityOf(place),
            tempC = Math.round(current.getDouble("temperature_2m")).toInt(),
            condition = conditionFor(current.getInt("weather_code")),
            highC = daily.firstOrNull()?.highC ?: 0,
            lowC = daily.firstOrNull()?.lowC ?: 0,
            isDay = current.optInt("is_day", 1) == 1,
            windKph = Math.round(current.getDouble("wind_speed_10m")).toInt(),
            humidity = current.getInt("relative_humidity_2m"),
            sunset = sunset,
            aqi = aqi,
            hourly = hourly,
            daily = daily,
        )
    }

    /** WMO weather codes grouped into the four conditions the screens can show. */
    private fun conditionFor(code: Int): WeatherCondition = when (code) {
        0 -> WeatherCondition.Sunny
        1, 2 -> WeatherCondition.PartlyCloudy
        in 51..67, in 80..82, in 95..99 -> WeatherCondition.Rain
        else -> WeatherCondition.Cloudy
    }

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "Vibe/1.0 (personal display app)")
            return conn.inputStream.bufferedReader().readText()
        } finally {
            conn.disconnect()
        }
    }
}
