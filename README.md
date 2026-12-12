<p align="center"><img src="docs/icon.png" width="112" alt="Vibe app icon: a dome-roofed house that doubles as the Android robot's head"></p>

# Vibe

**A smart display for any Android phone or tablet.**
Put a phone on a charger and it becomes a glanceable clock, weather, calendar and music display that reads from across a desk, works sideways or upright, and uses almost no battery while it sits still.

Native Kotlin and Jetpack Compose, no web views, no backend, no accounts, no server to run.

> Independent personal project, not affiliated with or endorsed by Samsung, Spotify, Uber or PickMe. The icons are drawn in code, the fonts are Inter and Rubik (open licence) and the artwork is code-drawn.

## Screenshots

### Sideways, on the charger

<p align="center">
  <img src="docs/screenshots/01-clock-face.jpg" width="49%" alt="Clock face with weather and Up Next cards">
  <img src="docs/screenshots/02-home-face.jpg" width="49%" alt="Home face with Galaxy Buds battery, noise control and Now Playing">
</p>
<p align="center">
  <img src="docs/screenshots/03-home-screen.jpg" width="49%" alt="Home screen with widgets and the dock">
  <img src="docs/screenshots/04-calendar.jpg" width="49%" alt="Calendar app">
</p>
<p align="center">
  <img src="docs/screenshots/05-weather.jpg" width="49%" alt="Weather app with the shader sky">
  <img src="docs/screenshots/07-timer.jpg" width="49%" alt="Timer with the wheel">
</p>
<p align="center">
  <img src="docs/screenshots/08-ride-home.jpg" width="49%" alt="Ride Home fare comparison">
  <img src="docs/screenshots/11-standby-night-clock.jpg" width="49%" alt="Night Standby clock in red">
</p>

### Now Playing

<p align="center">
  <img src="docs/screenshots/06-now-playing.jpg" width="49%" alt="Now Playing with the clock turned on">
  <img src="docs/screenshots/12-now-playing-menu.jpg" width="49%" alt="Now Playing with the controls menu folded open">
</p>
<p align="center">
  <img src="docs/screenshots/13-lyrics.jpg" width="49%" alt="Synced lyrics">
</p>

### Upright

<p align="center">
  <img src="docs/screenshots/14-upright-clock-face.jpg" width="24%" alt="Upright clock face">
  <img src="docs/screenshots/16-upright-home-screen.jpg" width="24%" alt="Upright home screen">
  <img src="docs/screenshots/15-upright-weather.jpg" width="24%" alt="Upright weather">
  <img src="docs/screenshots/17-upright-now-playing.jpg" width="24%" alt="Upright Now Playing">
</p>

### Make it yours

<p align="center">
  <img src="docs/screenshots/09-face-picker.jpg" width="49%" alt="Face picker">
  <img src="docs/screenshots/10-clock-editor.jpg" width="49%" alt="Clock editor with a live preview">
</p>

*All screenshots use the app's built-in sample data (calendar events, weather, music), so no personal information is shown.*

## What it does

- **Faces.** A Clock face (seven styles, any background and number colour, a live-preview editor) with an optional right half of weather and Up Next cards, and a Home face with a 3D Galaxy Buds battery tile, noise control and a Now Playing tile. Swipe between faces, long-press to customise.
- **Home screen.** Weather, Now Playing, Up Next and Ride Home widgets over a dock, in one liquid-glass design language.
- **Calendar.** Reads the calendar already synced to the phone (Google or any account), read-only, one permission, de-duplicated across accounts.
- **Weather.** Live Open-Meteo forecast and air quality for where you are (approximate location, asked the first time Weather opens), with a hand-written AGSL shader sky.
- **Timer.** A faceted wheel you spin. Timers ring through AlarmManager, so they ring even after the app is closed or killed, with a countdown island around the camera hole.
- **Now Playing.** Follows whichever music app is playing through its media session (artwork, progress, controls) and shows synced lyrics from LRCLIB. A round menu button folds open into ambient view, a stay-on lock, an optional clock, volume and output. It also works over the lock screen, like Android's own lock-screen music controls (no lyrics or queue while locked).
- **Ride Home.** Compares Uber and PickMe fares for the trip home by reading the two apps' own screens through an accessibility service. It only reads the screen, never taps anything that books or pays, and can break whenever those apps change their screens.
- **Night and Standby.** A light-sensor night look (red on black), a Standby screen with one huge clock that glides a few dp each minute for OLED burn-in protection, and a pixel shift on every face.
- **Starts on charging.** Plugging in always lands on the Clock face, with a short light-sweep hello. The personal build has a small helper that opens Vibe full screen when the cable goes in while the phone is idle (only a banner while you are using it). Vibe is also a regular Android screen saver (`DreamService`) for phones where that works.
- **Private over the lock screen.** While locked, event titles are hidden, Ride Home is hidden, and every app except Now Playing asks for your PIN or fingerprint first.
- **Upright or sideways.** Every screen has its own upright layout and follows auto-rotate.

## How it is built

- **One design system.** Colour roles for light and dark scenes, scene-aware liquid glass (`GlassTile` over a shared, cached backdrop), spacing and radius tokens, named spring motion, one text scale (a single constant resizes the whole app), shared components (pill buttons, sheets, list rows, switches). Screens read tokens, not raw values.
- **Data adapters.** Every data source (weather, calendar, music, timers, rides, buds) is an interface with a sample and a real implementation, so the UI never changes when the source does, and the whole app runs on sample data with no accounts or permissions.
- **Honest performance work.** It must not lag and must not drain the battery. Measured on the real phone with the shrunk `perf` build:

  | Case | Result |
  | --- | --- |
  | Home face, home screen, Standby, sitting still | 0 frames drawn, 0.1 to 2 % of one CPU core |
  | Clock face sitting still, sweeping second hand | 73 % of a core at 120 fps, **1.4 % after capping it at 30 updates a second** |
  | Weather animated sky | 83 % of a core at 120 fps, **1.7 % after capping it at 24 a second** |
  | Swiping between faces | about 2 % janky frames, p50 12 ms |
  | Opening an app | one 60 to 100 ms frame while the screen is built (known, listed as open) |

  Raw results are in `tools/perf-results/`. One phone (a Galaxy S23 Ultra) was used; a tablet and a battery soak are still to do.
- **Tested logic.** Unit tests cover the calendar-to-day mapping (all-day events in UTC, midnight crossings, duplicates), the Uber and PickMe price parser, the timer wheel maths and the clock options packing.
- **Two builds from one codebase.** `personal` has everything. `play` leaves out Ride Home (accessibility), the Galaxy Buds tiles and the 3D library: no accessibility service, no Bluetooth permission, and a 2.3 MB release APK.
- **Android platform features used:** AlarmManager, a `DreamService`, an accessibility service, a notification listener (media session), the calendar provider, coarse location, battery and light sensors, RenderEffect and AGSL shaders, and Filament for the 3D tile.

## Build and run

1. Android Studio (latest stable) with the Android SDK, API 35. The project uses Gradle 8.9 and needs JDK 17 (a newer JDK can break the build).
2. Copy `local.properties.example` to `local.properties` and set `sdk.dir`. Optional: `home.location=lat,lng` for Ride Home.
3. Run `personalDebug` (everything) or `playDebug` (without Ride Home and the Buds tiles) on a phone or tablet (minSdk 26). From a terminal: `./gradlew assemblePersonalDebug`.
4. Open the developer panel by holding the top-left corner for three seconds and switch **Use sample data** on to explore without any account or permission.

Permissions are asked when needed, each after a short explanation: Calendar, approximate Location (weather), Notifications (timers), Alarms and reminders (timers on the second) and Nearby devices (the Galaxy Buds battery). Music needs *Notification access* switched on once in Android settings.

## Privacy

No accounts, analytics, ads or crash reporting. Backups and phone-to-phone transfer are off, and only HTTPS is allowed. What leaves the phone:

| Data | Sent to | Why |
| --- | --- | --- |
| Approximate location, rounded to about 1 km (Colombo until you allow location) | Open-Meteo | Weather and air quality |
| The same approximate location | Google, through Android's Geocoder | The town's name |
| Title and artist of what is playing | LRCLIB | Synced lyrics |

The calendar, notifications, Ride Home's fares and the background photo never leave the phone.

```
app/src/main/java/com/diy/homeview/
  HomeViewRoot.kt        the whole UI, shared by the app and the screen saver
  ui/theme/              colour roles, type scale, spacing, radius, motion tokens
  ui/kit/                glass tile, buttons, sheets, switch, icons, backdrops
  ui/display/            night look, Standby, charging detection and hello
  screens/               faces, home screen, calendar, weather, timer, now playing, rides
  data/                  adapters: calendar, weather, media, lyrics, timers, rides, buds
  dev/                   settings and the hidden developer panel (debug builds only)
app/src/personal/        Ride Home, Galaxy Buds and the charger helper (personal build only)
tools/                   performance scripts and results
docs/                    the design system spec and screenshots
```

## Licence and credits

- Code: MIT, see `LICENSE`.
- Fonts: [Inter](https://rsms.me/inter/) and [Rubik](https://fonts.google.com/specimen/Rubik), both SIL Open Font Licence.
- Earbuds 3D model: "SUMSUNG Buds 4 Pro" by zhe_kan on Sketchfab, **CC BY-NC-SA 4.0** (non-commercial, share-alike), modified for this app. See `models/CREDITS.md`. The model must not be used commercially; swap it for the code-made model in `models/` to publish a commercial version.
- Weather from [Open-Meteo](https://open-meteo.com), lyrics from [LRCLIB](https://lrclib.net).
- Samsung, Galaxy Buds, Spotify, Uber and PickMe are trademarks of their owners and are mentioned only to describe what the app works with.

## Status

A personal project, used daily on the author's Galaxy S23 Ultra. Not yet verified on a tablet; battery soak testing and a TalkBack pass are still to do.
