# Streakforces

**Build good habits and quit bad ones.** A simple, private habit tracker for Android: tick off your habits each day, watch your streaks grow, and count your clean days from the habits you're quitting.

No account, no ads, no internet. Everything stays on your phone.

<p align="center">
  <img src="docs/screenshots/today-light.png" width="230" alt="Today screen with daily, weekly and monthly habits">
  &nbsp;
  <img src="docs/screenshots/detail-light.png" width="230" alt="A habit's detail screen with its calendar and streaks">
  &nbsp;
  <img src="docs/screenshots/stats-light.png" width="230" alt="Stats screen with a 13-week heatmap and ranking">
</p>

<p align="center">
  <img src="docs/screenshots/today-dark.png" width="230" alt="Today screen in dark mode">
  &nbsp;
  <img src="docs/screenshots/widget-light.png" width="470" alt="The Today home-screen widget">
</p>

## Download

**[Download from Releases](../../releases)**: open the newest release and download the file ending in `.apk`.

Requires **Android 10 or newer**.

1. Open the `.apk` file on your phone.
2. If Android asks, allow your browser or file manager to install apps ("Install unknown apps").
3. Tap **Install**.

> **Beta:** version 0.9 is the first public release. It has been tested thoroughly on the Android emulator, but not yet on many real phones. If something looks wrong, please [open an issue](../../issues).

Updates install over the old version and keep your habits. To be extra safe, use **Settings → Export backup** before updating.

## Features

**Habits to build**
- Goals of *every day*, *X times a week* or *X times a month*.
- One tap to check in; go back up to 7 days to fill in a day you forgot.
- 🔥 Streaks in days, weeks or months, plus a celebration when the day is done.

**Habits to quit**
- A counter of clean days since your start or your last slip.
- "I slipped" logs a slip with an optional note, with no judgment and with Undo.
- Badges from 1 day to 1 year clean.

**See your progress**
- A month calendar for every habit, with current and best streaks and completion rates.
- A chart of the last 12 weeks, and a bar for each clean streak.
- Stats: this week and this month so far, a 13-week heatmap, and your habits ranked.

**And also**
- A home-screen widget to tick off today's habits without opening the app.
- Edit goals without rewriting your history, archive habits, or delete them.
- Light and dark themes; the week can start on Saturday, Sunday or Monday.
- Export and import a backup file (readable JSON) to move to a new phone.
- Works with large text and screen readers.

## Privacy

- **No internet access.** The app doesn't have Android's Internet permission, so it can't send your data anywhere.
- **No account, no tracking, no ads.**
- **Your data stays on your phone.** Google cloud backup is turned off for this app. Backups only exist if you export one yourself, and you choose where the file goes.

## Building from source

You need [Android Studio](https://developer.android.com/studio) (2026.2 or newer), which includes the Android SDK and the Java runtime Gradle uses.

```bash
git clone https://github.com/yehia-mk/Streakforces.git
cd Streakforces
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # unit tests
./gradlew connectedDebugAndroidTest   # emulator / device tests
```

On Windows use `gradlew.bat`. Release builds are signed with the key described in `keystore.properties` (not part of the repository); without it they are signed with your local debug key.

## How it's built

- **Kotlin**, **Jetpack Compose** and **Material 3**, single activity with type-safe Navigation Compose.
- **Room** (SQLite) for habits, goals, check-ins and slips, with exported schemas and migration tests. **DataStore** for settings.
- **Jetpack Glance** for the home-screen widget.
- **java.time** everywhere: check-ins are calendar dates, slips are exact moments with their time zone, so midnight, time-zone changes, DST and leap days are handled correctly.
- Layers: UI (screens + ViewModels with `StateFlow`) → domain (plain Kotlin calculators, no Android code) → data (Room, DataStore, backup).
- More than 470 tests: JVM unit tests for every calculation (streaks, clean time, completion rates, stats) and emulator tests for the database, backups, the widget and key screens.

```
app/src/main/java/com/streakforces/app/
  data/      Room database, repositories, settings, backup files
  domain/    models, calculators (streaks, clean time, stats), time helpers
  ui/        Compose screens: today, detail, edit, stats, settings
  widget/    home-screen widget
```

The product spec, including every rule for how streaks and clean days are counted, is in [SPEC.md](SPEC.md).

## License

[MIT](LICENSE) © 2026 yehia-mk
