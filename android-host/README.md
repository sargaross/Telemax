# Telemax Android host

A standalone Android host-app scaffold for the two-service tab experience.

## Build

Open the `android-host` directory in Android Studio (JDK 17+, Android SDK 36) and run the `app` configuration. Alternatively, with a compatible Gradle installation:

```bash
cd android-host
gradle :app:assembleDebug
```

The debug APK is expected at `app/build/outputs/apk/debug/app-debug.apk`.

## Included

- Two persistent WebView instances for Telegram Web and MAX Web.
- Top-level Telegram / MAX tabs.
- Separate service origins; cookies and origin storage are handled by Android WebView.
- JavaScript and DOM storage enabled for the web clients.
- No JavaScript bridge and no file/content URI access.
- External HTTP(S) navigation is handed to the system browser.
- Back button navigates within the currently selected service.

## Not implemented / needs validation

- No actual build or device test has been run from this repository yet.
- Host allowlists may need adjustment if the official web clients use additional top-level authentication hosts. Add only verified domains.
- File chooser, downloads, notifications, calls, media permissions, deep links and background behavior are not implemented.
- Android WebView uses the device's installed WebView provider; web-client compatibility can vary by device.
- This is a web-client container, not a native MAX or Telegram client.
- There is no cross-messenger forwarding.
