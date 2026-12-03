# RESET

<img src="brand/reset-wordmark.svg" alt="RESET wordmark" width="218" height="64">

RESET is a native Android app for tracking abstinence across substances and habits. It works offline and stores trackers, sessions, and journal entries on the device.

[**Get it on Google Play**](https://play.google.com/store/apps/details?id=com.schneidermayer.reset) · [Signed APK](https://github.com/inndevs/reset/releases/latest) · [Product website](https://inndevs.com/reset/) · Android 8.0+ · 20 languages

<table>
  <tr>
    <td><img src="docs/screenshots/dashboard.png" width="270" alt="Dashboard with the next milestone and a live timer for each tracker"></td>
    <td><img src="docs/screenshots/tracker.png" width="270" alt="Tracker with days, hours and minutes, the next milestone and goal progress"></td>
    <td><img src="docs/screenshots/stages.png" width="270" alt="Recovery stages for body, brain and mind, each with its source"></td>
  </tr>
  <tr>
    <td align="center">Dashboard</td>
    <td align="center">Tracker</td>
    <td align="center">Body, brain and mind</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/widgets.png" width="270" alt="Progress, overview and compact home screen widgets"></td>
    <td><img src="docs/screenshots/statistics.png" width="270" alt="Statistics with sessions, restarts and estimated savings for each tracker"></td>
    <td><img src="docs/screenshots/timeline.png" width="270" alt="Timeline of milestones, recovery stages and sessions"></td>
  </tr>
  <tr>
    <td align="center">Widgets</td>
    <td align="center">Statistics</td>
    <td align="center">Timeline</td>
  </tr>
</table>

Install RESET from Google Play. To install it without Google Play, download the APK from the latest GitHub release, open it on your Android device, and follow the system installation prompts. Later GitHub releases signed with the same key can update an APK installation in place.

## Using RESET

- Add independent trackers for predefined categories or custom habits. Set a start date and time, an optional goal, and your own milestones.
- View all active trackers on the dashboard, which shows the milestone that is due next. Press and hold a tracker’s handle to reorder it. Compact view, seconds, and estimates are available in Settings.
- Open a tracker to see what research describes for body, brain, and mind at each stage after stopping. Every entry names its source in small print and links to it. The stages are general findings, not medical advice.
- Start a new session from a tracker’s details. The previous session and any note remain in the history. Archived trackers can be restored from Settings.
- Add a compact, progress, or overview widget from the Android launcher and resize it. Each widget fills the space it has. Next to the timer it lists the stages you have reached and, where there is room, the one that comes next. A widget too small to list them all turns through them a page at a time, and a large one adds each stage’s description. The overview gives every tracker its own stages and switches to two columns when that shows more trackers. Widget timers and page turns run in the launcher. RESET refreshes progress at each new day, milestone, and stage.
- Export or restore a JSON backup in Settings, or download session history as CSV. An import replaces the local tracker data. Exported files may contain sensitive information. Keep them somewhere private.

The app does not request Internet access. There is no account, advertising, or subscription. RESET includes an alcohol withdrawal safety notice with a source link. You can find the [privacy policy](https://inndevs.com/reset/#privacy) under Settings → Data and privacy.

RESET supports Arabic, Bengali, Dutch, English, French, German, Hindi, Indonesian, Italian, Japanese, Korean, Polish, Portuguese (Brazil), Russian, Simplified Chinese, Spanish, Thai, Turkish, Ukrainian, and Vietnamese. On Android 13 and later, you can choose RESET’s language in Android’s app language settings.

## Build and verify locally

Use JDK 17 and the Android SDK with platform 36 and Build Tools 35.0.0.

```sh
./gradlew :app:assembleDebug :domain:test :data:testDebugUnitTest :app:lintDebug :data:lintDebug
```

With an emulator or device attached, run the Android repository tests with `./gradlew :data:connectedDebugAndroidTest`. The build output is in `app/build/outputs/apk/`.

- `app` contains the Compose features, navigation, preferences, and Glance widgets.
- `domain` contains tracker and session models and the time, milestone, and statistics calculations.
- `data` contains the Room repository, schema, and backup and CSV implementation.

For a signed release build, set `RESET_RELEASE_STORE` to the PKCS#12 keystore path and `RESET_RELEASE_PASSWORD` to its password. The signing alias is `reset`. Build with `./gradlew :app:assembleRelease`.

For Google Play, set those variables to the Play upload keystore and its password, then run `./gradlew :app:bundleRelease`. Use the original app-signing keystore for standalone APKs. The [Play listing assets](store/google-play/) include the localized descriptions, release notes, and graphics.
