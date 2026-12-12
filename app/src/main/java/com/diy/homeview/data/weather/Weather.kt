package com.diy.homeview.data.weather

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

enum class WeatherCondition(val label: String) {
    Sunny("Sunny"),
    PartlyCloudy("Partly Cloudy"),
    Cloudy("Cloudy"),
    Rain("Rain"),
}

/** One hour of the forecast. Temperatures are in degrees Celsius, wind in km/h. */
data class HourForecast(
    /** English label from the data ("Now", "5 PM"). Screens show [hour] in the phone's own style instead. */
    val label: String,
    val tempC: Int,
    val rainChance: Int,
    val windKph: Int,
    val condition: WeatherCondition,
    val isDay: Boolean = true,
    /** Hour of day 0..23, or -1 if unknown. */
    val hour: Int = -1,
    /** The current hour (shown as "Now"). */
    val isNow: Boolean = false,
)

/**
 * One day of the forecast. [hours] is that day hour by hour (today: from the current hour on, other days: midnight
 * to 11 PM), so the Weather screen can show the times of any coming day. [rainChance] is the day's highest chance.
 */
data class DayForecast(
    val label: String,
    val highC: Int,
    val lowC: Int,
    val condition: WeatherCondition,
    val date: LocalDate? = null,
    val rainChance: Int = 0,
    val hours: List<HourForecast> = emptyList(),
)

/**
 * Temperatures are always in degrees Celsius. The °F switch in the developer panel converts at display time
 * (AppSettings.temp). Only the first six fields are needed by the small widgets.
 */
data class WeatherSnapshot(
    val city: String,
    val tempC: Int,
    val condition: WeatherCondition,
    val highC: Int,
    val lowC: Int,
    val isDay: Boolean = true,
    val windKph: Int = 0,
    val humidity: Int = 0,
    val sunset: String = "--",
    val aqi: Int? = null,
    val hourly: List<HourForecast> = emptyList(),
    val daily: List<DayForecast> = emptyList(),
)

/** Screens only talk to this interface. */
interface WeatherRepository {
    val weather: StateFlow<WeatherSnapshot>

    /** Fetch only while the app is on screen (true); stop in the background (false). */
    fun setActive(active: Boolean) {}

    /** False until the user allows approximate location; the weather is then for Colombo. Compose state. */
    val locationAllowed: Boolean get() = true

    /** Fetch again now (location was just allowed). */
    fun refreshNow() {}

    /** Stops background work. */
    fun close() {}
}

/** Made-up Colombo weather, used offline and until the first live answer arrives. */
class SampleWeatherRepository : WeatherRepository {
    override val weather: StateFlow<WeatherSnapshot> = MutableStateFlow(sampleSnapshot("Colombo")).asStateFlow()

    companion object {
        fun sampleSnapshot(city: String): WeatherSnapshot {
            val hourFormat = DateTimeFormatter.ofPattern("h a", Locale.getDefault())
            val start = LocalDateTime.now().withMinute(0).withSecond(0).withNano(0)
            val conditions = listOf(
                WeatherCondition.PartlyCloudy, WeatherCondition.PartlyCloudy, WeatherCondition.Cloudy,
                WeatherCondition.Rain, WeatherCondition.Rain, WeatherCondition.Cloudy, WeatherCondition.PartlyCloudy,
                WeatherCondition.Sunny, WeatherCondition.Sunny,
            )
            val hourly = (0..8).map { i ->
                val t = start.plusHours(i.toLong())
                HourForecast(
                    label = if (i == 0) "Now" else t.format(hourFormat),
                    tempC = 31 - (if (i > 4) i - 2 else i / 2),
                    rainChance = if (conditions[i] == WeatherCondition.Rain) 70 else 10 + i * 3,
                    windKph = 11 + i % 4,
                    condition = conditions[i],
                    isDay = t.hour in 6..17,
                    hour = t.hour,
                    isNow = i == 0,
                )
            }
            val today = LocalDate.now()
            val daily = (0..6).map { i ->
                val day = today.plusDays(i.toLong())
                val cond = conditions[(i * 2) % conditions.size]
                val high = 33 - i % 2
                val low = 26 - i % 3
                val firstHour = if (i == 0) start.hour else 0
                val hours = (firstHour..23).map { h ->
                    val t = day.atTime(h, 0)
                    // A warm afternoon, a cool dawn, and rain around 3 to 6 PM on rainy days.
                    val warmth = kotlin.math.cos((h - 14) / 24.0 * 2 * Math.PI)
                    val wet = cond == WeatherCondition.Rain && h in 15..18
                    HourForecast(
                        label = if (i == 0 && h == firstHour) "Now" else t.format(hourFormat),
                        hour = h,
                        isNow = i == 0 && h == firstHour,
                        tempC = (low + (high - low) * (0.5 + 0.5 * warmth)).toInt(),
                        rainChance = if (wet) 70 + h % 3 * 5 else 5 + (h * 7 + i * 3) % 20,
                        windKph = 9 + (h + i) % 7,
                        condition = when {
                            wet -> WeatherCondition.Rain
                            h in 11..16 && cond != WeatherCondition.Sunny -> WeatherCondition.Cloudy
                            h in 6..17 -> cond.takeIf { it != WeatherCondition.Rain } ?: WeatherCondition.PartlyCloudy
                            else -> WeatherCondition.PartlyCloudy
                        },
                        isDay = h in 6..17,
                    )
                }
                DayForecast(
                    label = if (i == 0) "Today" else day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    highC = high,
                    lowC = low,
                    condition = cond,
                    date = day,
                    rainChance = hours.maxOf { it.rainChance },
                    hours = hours,
                )
            }
            return WeatherSnapshot(
                city = city,
                tempC = 31,
                condition = WeatherCondition.PartlyCloudy,
                highC = 33,
                lowC = 26,
                isDay = LocalDateTime.now().hour in 6..17,
                windKph = 11,
                humidity = 76,
                sunset = "6:05 PM",
                aqi = 42,
                hourly = hourly,
                daily = daily,
            )
        }
    }
}
