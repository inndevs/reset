# RESET for iPhone

Open `RESET.xcodeproj` in Xcode, select the `RESET` scheme, and select an iPhone simulator. The app supports iOS 17 and later. With an iPhone 18 Pro simulator installed, run the app and widget build and the unit and UI tests from the repository root with:

```sh
xcodebuild -project ios/RESET.xcodeproj -scheme RESET \
  -destination 'platform=iOS Simulator,name=iPhone 18 Pro' test
```

The app and widgets use the 20 Android translations and the same sourced recovery catalog. After changing the Android strings or recovery stages, run `python3 ios/scripts/sync_resources.py` from the repository root. Add `--check` to verify the generated files.

RESET saves trackers, history, and notes locally. Settings can restore Android or iOS RESET v1 JSON backups, export a backup, or export session history as CSV. The widget extension reads a local snapshot of active trackers through an App Group. The tracker store and the widget snapshot directory are marked for exclusion from device backups. The app has the same first-run category grid, Rilo with its **Show Rilo** setting, milestone celebration, and restart dialog as the Android app.

If the tracker store cannot be read, the app opens on a screen with four actions: try again, import a JSON backup, export the unreadable file as it is, and delete local data. Importing a backup keeps one copy of the unreadable file beside the store as `trackers.unreadable-<timestamp>.json`. Deleting local data, on that screen or in Settings, removes the copy.

## TestFlight and App Store

- Select the Apple Developer team for the app and widget targets. Assign `com.inndevs.reset` and `com.inndevs.reset.widgets` to that team and enable `group.com.inndevs.reset` for both. The simulator build can use local ad hoc signing.
- Create the App Store Connect record, then archive the `RESET` scheme for a generic iOS device and upload the signed archive through Xcode Organizer. Check a device install through TestFlight, including adding a widget and importing an Android backup. [App Store Connect workflow](https://developer.apple.com/help/app-store-connect/get-started/app-store-connect-workflow)
- Use the [App Store listing](../store/app-store/listing.json), [iPhone screenshots](../store/app-store/screenshots/en-US/), and [RESET privacy policy](https://inndevs.com/reset/#privacy). Complete App Privacy, age ratings, and the medical device declaration where App Store Connect requests it. [App Privacy](https://developer.apple.com/app-store/app-privacy-details/) · [Age ratings](https://developer.apple.com/help/app-store-connect/reference/app-information/age-ratings-values-and-definitions/) · [Medical device declaration](https://developer.apple.com/help/app-store-connect/manage-app-information/declare-regulated-medical-device-status/)
