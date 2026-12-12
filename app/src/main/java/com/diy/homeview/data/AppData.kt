package com.diy.homeview.data

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.diy.homeview.BuildConfig
import com.diy.homeview.data.calendar.CalendarRepository
import com.diy.homeview.data.calendar.DeviceCalendarRepository
import com.diy.homeview.data.calendar.SampleCalendarRepository
import com.diy.homeview.data.lyrics.LrclibLyricsRepository
import com.diy.homeview.data.lyrics.LyricsRepository
import com.diy.homeview.data.lyrics.SampleLyricsRepository
import com.diy.homeview.data.media.NowPlayingRepository
import com.diy.homeview.data.media.MediaSessionNowPlayingRepository
import com.diy.homeview.data.media.SampleNowPlayingRepository
import com.diy.homeview.data.timer.TimerRepository
import com.diy.homeview.data.weather.OpenMeteoWeatherRepository
import com.diy.homeview.data.weather.SampleWeatherRepository
import com.diy.homeview.data.weather.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** All data adapters in one place. Screens read them from [LocalAppData], never construct them. */
class AppData(
    val weather: WeatherRepository,
    val nowPlaying: NowPlayingRepository,
    val lyrics: LyricsRepository,
    val calendar: CalendarRepository,
    val timers: TimerRepository,
) {
    /** Stops background work (polling, timers). Call when this AppData is replaced. */
    fun close() {
        nowPlaying.close()
        weather.close()
        timers.close()
        (calendar as? DeviceCalendarRepository)?.close()
    }

    companion object {
        /** Everything offline, with made-up data. */
        fun sample(scope: CoroutineScope) = AppData(
            weather = SampleWeatherRepository(),
            nowPlaying = SampleNowPlayingRepository(scope),
            lyrics = SampleLyricsRepository(),
            calendar = SampleCalendarRepository(),
            timers = TimerRepository(),
        )

        /**
         * Live music from the phone's media player, LRCLIB lyrics, Open-Meteo weather, and the calendar synced to the phone.
         *
         */
        fun live(context: Context) = AppData(
            weather = OpenMeteoWeatherRepository(
                com.diy.homeview.data.weather.PhoneLocation(context),
                context.getString(com.diy.homeview.R.string.weather_my_location),
            ),
            nowPlaying = MediaSessionNowPlayingRepository(context),
            lyrics = LrclibLyricsRepository(),
            calendar = DeviceCalendarRepository(context),
            timers = com.diy.homeview.data.timer.TimerStore.get(context),
        )
    }
}

/** The default is sample data, so previews work without any setup. */
val LocalAppData = staticCompositionLocalOf {
    AppData.sample(CoroutineScope(SupervisorJob() + Dispatchers.Main))
}
