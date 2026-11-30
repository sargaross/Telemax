# Telemax Unified (Android)

A separate native Android application for a combined Telegram/MAX inbox. It has its own Gradle project and application ID (`app.telemax.unified`), so it can be installed alongside Telemax Classic.

## Current implementation

- One combined inbox with search and filters for all, unread, Telegram and MAX.
- Optional Android `NotificationListenerService` captures incoming notification previews from installed Telegram and MAX apps after the user explicitly enables notification access in Android Settings.
- Notification previews are stored locally in the app's private storage and grouped into conversations by service and notification title.
- Opening a conversation marks its current unread counter as read.
- A conversation view displays the notification text captured by Android.
- TDLib Android runtime is included, with a direct Telegram client transport foundation supporting phone, code and two-step-password authorization states. The authorization UI and live chat/history synchronization are not yet connected to the inbox.
- Independent APK and package identity.

## Telegram: standalone mode

The intended direct Telegram mode does **not** require the official Telegram app. It uses TDLib, Telegram's client library, to connect as an authorized user client. The current code contains the transport/authentication foundation only; it is not yet a complete usable Telegram login or inbox integration.

Telegram client API credentials (`api_id` and `api_hash`) are required. They must be registered at https://my.telegram.org and must not be committed to this public repository. A future setup screen will accept/configure them securely. The user will then authorize Telemax with their own phone number and Telegram verification flow.

## Notification mirror (optional compatibility path)

The notification mirror still requires the official Telegram and/or MAX app to be installed, their notifications enabled, and notification access granted to Telemax. This path is only a fallback preview mechanism: it does not import historical chat messages, guarantee every message, or provide sending/replies.

## MAX integration constraints

- MAX's published developer API is a bot API. It supports bot conversations and bot-managed chats; it is not a general user-client API for reading a person's ordinary personal inbox.
- Telemax must not claim to connect a personal MAX account or retrieve personal conversations through a bot token.
- MAX support can be added for supported bot conversations, subject to the platform's API and authorization requirements.

## Security and local data

- Never embed Telegram account credentials, Telegram API credentials, or MAX bot tokens in source control or a public APK.
- TDLib keeps its own database under the app-private files directory.
- Notification content is stored locally in app-private storage and is not uploaded by this code.
- Android notification access can be revoked in system settings at any time.

## Build

Open this directory in Android Studio or run `gradle :app:assembleDebug`.

APK: `app/build/outputs/apk/debug/app-debug.apk`  
Application ID: `app.telemax.unified`.
