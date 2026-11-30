# Telemax Android app

Standalone Kotlin Android application for the Telemax phone experience.

## Requirements

- Android Studio (current stable release recommended).
- JDK 17 or newer.
- Android SDK Platform 36.
- Android 8.0 (API 26) or newer device/emulator.
- Gradle 8.13 if building from the command line without Android Studio.

## Open in Android Studio

1. Open Android Studio.
2. Choose **Open** and select this `android-host/` directory (not the repository root).
3. Wait for Gradle sync to finish.
4. Select the `app` run configuration.
5. Connect an Android device with USB debugging enabled, or launch an emulator.
6. Press **Run**.

## Build a debug APK

From the repository root:

```bash
cd android-host
gradle :app:assembleDebug
```

APK output:

```
app/build/outputs/apk/debug/app-debug.apk
```

You can also build from Android Studio using **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

## Current implementation

- Kotlin `MainActivity`.
- Two top-level tabs: Telegram and MAX.
- Separate WebView instances for `https://web.telegram.org/` and `https://web.max.ru/`.
- JavaScript and DOM storage enabled for the official web clients.
- No JavaScript bridge exposed to remote pages.
- No file/content URI access.
- Top-level navigation is restricted to the currently configured service domains; external HTTP(S) links are handed to the system browser.
- Back navigation is handled by the active service WebView.

## Background notifications

Telemax can mirror system notifications posted by the installed Android apps:

- Telegram: `org.telegram.messenger` (plus its beta/web package variants).
- MAX: `ru.oneme.app`.

On first launch, Telemax opens Android's **Notification access** settings if access has not yet been granted. Enable Telemax there, then return to the app. On Android 13 and newer, Telemax requests the separate notification-display permission after notification-listener access is enabled. Android requires the user to grant notification-listener access manually in system settings; an app cannot grant this special access itself.

The Android notification-listener service is managed by the operating system and can receive supported app notifications while Telemax's activity is closed. Telemax filters events to the package names above and does not store notification contents. Android grants notification-listener access at device level, so the service technically receives callbacks for other apps too, but ignores them.

This mirrors notifications from the native Telegram and MAX apps installed on the same phone. It does not create push delivery from the Telegram/MAX Web pages inside Telemax. The feature must be tested on a physical device; battery restrictions and vendor Android settings can affect delivery.

## Known limitations

This is an early WebView host scaffold, not a native Telegram or MAX client.

- The project has not yet been confirmed by a successful CI build and physical-device test.
- The current service-domain allowlists may need adjustment after validating official login flows. Add only verified domains.
- File chooser, downloads, native calls and deep links are not implemented.
- Android WebView behavior can vary with the installed system WebView provider.
- Web-client functionality may differ from the official native messenger apps.
- There is no real cross-messenger forwarding. Any forwarding UI in the prototype is demonstrative only.

## Security requirements

- Do not add a JavaScript bridge to remote messenger pages.
- Do not read passwords, one-time codes, cookies or access tokens from WebView.
- Keep Telegram and MAX sessions isolated.
- Do not enable file, camera, microphone or location access without a specific tested feature and explicit user action.
- Do not use private or reverse-engineered MAX endpoints.

## Validation checklist

- [ ] Build and install the debug APK on a physical Android phone.
- [ ] Sign in to Telegram Web and MAX Web independently.
- [ ] Restart the app and confirm session persistence.
- [ ] Confirm clearing one service session does not affect the other (once session-reset UI is implemented).
- [ ] Test approved navigation and external links.
- [ ] Test keyboard resizing, file selection and downloads.
- [ ] Test process recreation, low-memory recovery and offline states.
- [ ] Verify current Telegram and MAX web-client terms and embedding restrictions.
