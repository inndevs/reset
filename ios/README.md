# RESET for iPhone

The SwiftUI app and its WidgetKit extension target iOS 17 and later. Open `RESET.xcodeproj`, select the `RESET` scheme and an iPhone simulator. To build and run the unit and UI tests from the repository root:

```sh
xcodebuild -project ios/RESET.xcodeproj -scheme RESET \
  -destination 'platform=iOS Simulator,name=iPhone 18 Pro' test
```

Strings (20 languages) and the recovery catalog are generated from the Android sources. After changing them, run `python3 ios/scripts/sync_resources.py` from the repository root; `--check` verifies the generated files.

Data stays on the device. Settings restores Android or iOS v1 JSON backups and exports JSON and CSV. Widgets read a snapshot of active trackers through the App Group. The tracker store and the snapshot are excluded from device backups.

If the tracker store cannot be read, the app offers four actions: try again, import a JSON backup, export the unreadable file, and delete local data. An import keeps one copy of the unreadable file beside the store as `trackers.unreadable-<timestamp>.json`; deleting local data removes it.

## TestFlight and App Store

- Assign `com.inndevs.reset` and `com.inndevs.reset.widgets` to the Apple Developer team and enable `group.com.inndevs.reset` for both. Simulator builds can use local ad hoc signing.
- Raise `CURRENT_PROJECT_VERSION`, archive with `xcodebuild -scheme RESET -configuration Release -destination 'generic/platform=iOS' -archivePath ios/build/RESET.xcarchive archive CODE_SIGNING_ALLOWED=NO`, then sign and upload with `xcodebuild -exportArchive -allowProvisioningUpdates` and an export options plist whose `method` is `app-store-connect` and `destination` is `upload`. On TestFlight, check adding a widget and importing an Android backup.
- Store materials: [listing](../store/app-store/listing.json), [screenshots](../store/app-store/screenshots/en-US/), [privacy policy](https://inndevs.com/reset/#privacy). Complete App Privacy, age ratings, and the medical device declaration in App Store Connect.
