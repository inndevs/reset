# RESET

<img src="brand/reset-wordmark.svg" alt="RESET wordmark" width="218" height="64">

RESET tracks abstinence from substances and habits. It works offline and keeps trackers, sessions, and journal entries on the device. The Android app is on Google Play; the native [iPhone app](ios/) builds from source.

[**Google Play**](https://play.google.com/store/apps/details?id=com.inndevs.reset) · [Signed APK](https://github.com/inndevs/reset/releases/latest) · [Product website](https://inndevs.com/reset/) · Android 8.0+ · 20 languages

<table>
  <tr>
    <td><img src="docs/screenshots/dashboard.png" width="270" alt="Dashboard with Rilo, the time left until the next milestone and a live timer for each tracker"></td>
    <td><img src="docs/screenshots/tracker.png" width="270" alt="Tracker with days, hours and minutes, the next milestone, goal progress and the buttons for a journal entry and a new period"></td>
    <td><img src="docs/screenshots/stages.png" width="270" alt="Recovery stages for body, brain and mind, each with its source"></td>
  </tr>
  <tr>
    <td align="center">Dashboard</td>
    <td align="center">Tracker</td>
    <td align="center">Body, brain and mind</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/widgets.png" width="270" alt="Progress, overview and compact home screen widgets"></td>
    <td><img src="docs/screenshots/statistics.png" width="270" alt="Statistics with periods, restarts and estimated savings for each tracker"></td>
    <td><img src="docs/screenshots/timeline.png" width="270" alt="Timeline of milestones, recovery stages and sessions"></td>
  </tr>
  <tr>
    <td align="center">Widgets</td>
    <td align="center">Statistics</td>
    <td align="center">Timeline</td>
  </tr>
</table>

Install RESET from Google Play, or open the APK from the latest GitHub release on your device. Later APK releases update an APK install in place, but not a Google Play install.

## Moving to the new Android package

Since 0.5.0 the Android app is `com.inndevs.reset`, which installs separately from [RESET 0.4.0 and earlier](https://play.google.com/store/apps/details?id=com.schneidermayer.reset).

1. In the previous app, open **Settings → Data and privacy → Export JSON backup** and save the file.
2. In the new app, open **Settings → Data and privacy → Import JSON backup** and select that file. Importing replaces the tracker data in the new app.
3. Check your data before removing the previous app. Add your widgets again and redo your display settings.

## Using RESET

- On first start, choose a category to open the tracker editor.
- Each tracker has a category or custom habit, a past or future start, an optional goal, and your own milestones. The editor asks before discarding changes; on Android it also previews the card.
- The dashboard lists active trackers and shows the time left until the next milestone. Drag a tracker’s handle to reorder it. Compact view, seconds, and estimates are set in Settings.
- Rilo, the ring from the RESET logo drawn as a character, sits on the dashboard and each tracker. Its ring fills toward the next milestone, and it adds a short line that fits the tracker’s state, except during the first 72 hours of an alcohol tracker. **Settings → Show Rilo** swaps it for a plain progress ring.
- A reached milestone plays a short animation with a haptic the next time the tracker is on screen, once per milestone; with reduced motion, a brief fade.
- A tracker shows what research describes for body, brain, and mind at each stage after stopping. Sources are in Settings → About. The stages are general findings, not medical advice.
- **Add journal entry** on a tracker or on the Timeline saves a note.
- **Start a new period** restarts a tracker. The dialog lists what stays: the ending period, the total tracked time, and the longest period. Earlier periods and notes stay in the history. Archived trackers are restored from Settings; **Delete tracker** removes a tracker and its history for good.
- Statistics shows the current and longest period, total tracked time, restarts, and estimates per tracker over a week, month, quarter, year, or all time. A bar marks abstinent stretches, gaps, and restarts in that range.
- On Android, compact, progress, and overview widgets fill whatever size you give them. Beside the timer they list the stages reached and, with room, the next one; a small widget pages through them and a large one adds descriptions. The overview gives each tracker its own stages and uses two columns when that fits more trackers. Timers and page turns run in the launcher; RESET refreshes at each new day, milestone, and stage. For 24 hours after a milestone a widget shows a full ring and that milestone, except during the first 72 hours of an alcohol tracker. The iPhone widgets come in fixed small, medium, and large sizes.
- Settings exports and restores a JSON backup and exports session history as CSV. An import replaces the local data. Exports may contain sensitive information.

The app has no Internet permission, account, ads, or subscription. It shows an alcohol withdrawal safety notice with a source link. The [privacy policy](https://inndevs.com/reset/#privacy) is under Settings → Data and privacy.

Languages: Arabic, Bengali, Dutch, English, French, German, Hindi, Indonesian, Italian, Japanese, Korean, Polish, Portuguese (Brazil), Russian, Simplified Chinese, Spanish, Thai, Turkish, Ukrainian, and Vietnamese. On Android 13 and later, pick one in the system’s app language settings.

## Build and verify locally

Use JDK 17 and the Android SDK with platform 36 and Build Tools 35.0.0.

```sh
./gradlew :app:assembleDebug :domain:test :data:testDebugUnitTest :app:lintDebug :data:lintDebug
```

Device tests need an emulator or device: `./gradlew :app:connectedDebugAndroidTest :data:connectedDebugAndroidTest`. APKs land in `app/build/outputs/apk/`.

- `app`: Compose UI, navigation, preferences, Glance widgets.
- `domain`: models and the time, milestone, and statistics calculations.
- `data`: Room repository, schema, backup and CSV.

Release builds read the PKCS#12 keystore from `RESET_RELEASE_STORE` and its password from `RESET_RELEASE_PASSWORD` (alias `reset`). Use the app-signing keystore for `./gradlew :app:assembleRelease` (standalone APK) and the Play upload keystore for `./gradlew :app:bundleRelease`. Play listing texts and graphics are in [store/google-play](store/google-play/).

## iPhone

The SwiftUI and WidgetKit app in `ios/` targets iOS 17 and later and restores v1 JSON backups from Android. See [ios/README.md](ios/README.md) for building, tests, and App Store release.
