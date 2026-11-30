# Telemax Unified (Android)

A separate Android application variant for a single combined Telegram/MAX inbox. It has its own Gradle project and application ID (`app.telemax.unified`), so it can be installed alongside Telemax Classic.

## Current implementation

- Native Android inbox with one combined chat list.
- Search and filters for all, unread, Telegram and MAX conversations.
- Each conversation is labeled with its source service.
- Conversation preview with sample messages.
- Independent APK and package identity.

**This is a UI and data-model prototype.** It contains sample conversations only. Account login, live synchronization, message history retrieval and sending are not connected. The composer is disabled to prevent sample content being mistaken for live messaging.

## Integration constraints

- Telegram can be connected as a third-party user client through its documented client API / TDLib, subject to Telegram's requirements and user authorization.
- MAX's public API is bot-oriented and does not provide general access to a user's ordinary personal inbox. MAX integration must remain limited to supported bot conversations unless an appropriate user-client API becomes available.
- Never embed bot tokens or Telegram account credentials in the public APK or repository.

## Build

Open this directory in Android Studio or run `gradle :app:assembleDebug`.

APK: `app/build/outputs/apk/debug/app-debug.apk`  
Application ID: `app.telemax.unified`.
