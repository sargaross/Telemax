# Telemax Unified (Android)

A separate native Android application for a combined Telegram/MAX inbox. It has its own Gradle project and application ID (`app.telemax.unified`), so it can be installed alongside Telemax Classic.

## Current implementation

- One combined inbox with search and filters for all, unread, Telegram and MAX.
- Android `NotificationListenerService` captures incoming notification previews from installed Telegram and MAX apps after the user explicitly enables notification access in Android Settings.
- Notification previews are stored locally in the app's private storage and grouped into conversations by service and notification title.
- Opening a conversation marks its current unread counter as read.
- A conversation view displays the notification text captured by Android.
- Independent APK and package identity.

**Important:** this is notification mirroring, not a full messenger API integration. It can only show content that the native Telegram/MAX apps expose in Android notifications. It does not import historical chat messages, guarantee every message, or provide sending/replies. The official Telegram and MAX apps must be installed and their own notifications enabled. The user must grant Telemax notification access manually.

## Integration constraints

- Telegram can later be connected as a third-party user client through its documented client API / TDLib, subject to Telegram's requirements and user authorization.
- MAX's public API is bot-oriented and does not provide general access to a user's ordinary personal inbox. MAX integration must remain limited to supported bot conversations unless an appropriate user-client API becomes available.
- Never embed bot tokens or Telegram account credentials in the public APK or repository.
- Notification content may be sensitive. Telemax does not upload it; it is stored locally in app-private storage. Android notification access can be revoked in system settings at any time.

## Build

Open this directory in Android Studio or run `gradle :app:assembleDebug`.

APK: `app/build/outputs/apk/debug/app-debug.apk`  
Application ID: `app.telemax.unified`.
