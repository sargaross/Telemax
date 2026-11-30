# Telemax

Telemax is an **Android phone app project** focused on quick switching between Telegram and MAX from one interface.

> Telemax is an independent, unofficial project. It is not affiliated with Telegram or MAX.

[![Download latest Android APK](https://img.shields.io/badge/СКАЧАТЬ-APK%20ДЛЯ%20ANDROID-2ea44f?style=for-the-badge&logo=android)](https://github.com/sargaross/Telemax/releases/download/v0.1.0/Telemax-0.1.0.apk)

**[Скачать последнюю доступную версию для Android](https://github.com/sargaross/Telemax/releases/download/v0.1.0/Telemax-0.1.0.apk)** · [Все релизы](https://github.com/sargaross/Telemax/releases)

## Current status

**Status:** early development.

The repository currently contains an Android host-app scaffold. It opens the official Telegram Web and MAX Web clients in separate Android WebView instances.

Implemented in the current scaffold:
- Kotlin Android application in `android-host/`.
- Two top-level tabs: Telegram and MAX.
- Separate WebView instances for the two services.
- Basic domain checks and external-link handoff.
- Android notification mirroring from the installed Telegram and MAX apps through an explicitly enabled notification listener.
- Android-only GitHub Actions workflow for building a debug APK on `master`.

Not ready yet:
- Physical-device validation of the latest notification changes.
- Full file upload/download support, native calls and deep links.
- Native Telegram or MAX account integration.
- Real cross-messenger message forwarding.

The current app is a WebView host, not a native replacement for either messenger. Background notification mirroring listens to the separate native Telegram/MAX apps installed on the phone; it does not provide push delivery from the embedded Web clients.

## Get started

### Requirements

- Android Studio with Android SDK 36.
- JDK 17 or newer.
- Android phone or emulator running Android 8.0 (API 26) or newer.

### Open and build

1. Clone this repository.
2. Open the `android-host/` directory in Android Studio.
3. Allow Android Studio to sync the Gradle project.
4. Select the `app` run configuration.
5. Connect an Android phone with USB debugging enabled, or start an emulator.
6. Press **Run**.

To build a debug APK from a terminal with Gradle 8.13 installed:

```bash
cd android-host
gradle :app:assembleDebug
```

The APK output path is:

```
android-host/app/build/outputs/apk/debug/app-debug.apk
```

The GitHub Actions workflow runs for relevant changes on `master` and pull requests targeting `master`. After a successful run, download the `telemax-android-debug-apk` artifact from that workflow run.

## Two Android variants\n\n- **Telemax Classic** (`android-host/`) remains the original two-service WebView app with horizontal swipe switching. Its source and build workflow are kept separate from Unified.\n- **Telemax Unified** (`android-unified/`) is a separate native Android app with one combined inbox UI, search, source labels and filters. It has a distinct application ID (`app.telemax.unified`) and can be installed alongside Classic. The current Unified build is a sample-data prototype; real account integrations and sending are not connected.\n\nEach variant has its own Android build workflow and APK artifact.\n\n## Repository layout

| Path | Purpose |
|---|---|
| `android-host/` | Telemax Classic: standalone Kotlin Android application |\n| `android-unified/` | Telemax Unified: separate native Android application |
| `telemax-prototype/` | Browser-based UI prototype for layout and interaction review |
| `docs/PRODUCT_DIRECTION.md` | Product scope and implementation decisions |
| `docs/PLATFORM_ARCHITECTURE.md` | Android architecture and validation requirements |
| `docs/RESEARCH_MAX_INTEGRATION.md` | MAX API, protocol and licensing research |
| `TMessagesProj/` and related upstream directories | Telegram Android source inherited from the upstream repository |

The Telemax host app is currently a separate Gradle project under `android-host/`; it is not yet merged into the upstream Telegram application.

## Product direction

- Android phones only. No Windows, macOS, Linux or desktop app is planned.
- Keep Telegram and MAX in separate sessions.
- Make switching between the two services immediate.
- Keep forwarding manual and require user confirmation.
- Do not claim that a message was delivered unless a supported integration confirms it.

## Important integration limitations

Telegram and MAX do not provide equivalent public integration paths. Telegram offers a documented API for third-party clients subject to its requirements. MAX's public Bot API is bot-oriented and does not provide general access to a user's personal inbox.

For this reason, cross-service forwarding is not implemented. Reverse-engineered MAX protocol code is not included in this repository. See [MAX integration research](docs/RESEARCH_MAX_INTEGRATION.md).

## Security

- Authentication takes place on the official service pages.
- Telemax must not collect passwords, one-time codes, cookies or access tokens.
- Do not add a JavaScript bridge to remote messenger pages.
- Keep service sessions isolated.
- Add permissions only for a tested, user-initiated feature.

## Licensing

- Original Telemax-authored materials are proprietary and are covered by [LICENSE-TELEMAX](LICENSE-TELEMAX). No copying, modification, redistribution, sublicensing or commercial use is permitted without prior written permission, except where mandatory law provides otherwise.
- The repository-level [LICENSE](LICENSE) is the upstream GNU GPL-2.0 license and applies to the Telegram-derived source where applicable. Telegram-derived files and other third-party materials are not relicensed by LICENSE-TELEMAX.
- Check the license notices in individual files and upstream directories before reusing any code.

The first public preview is published as the GitHub pre-release [Telemax 0.1.0](https://github.com/sargaross/Telemax/releases/tag/v0.1.0).

## Development status and contributions

The project is under active development. Treat the current implementation as an experimental scaffold, not a production-ready messenger. Test changes on a physical Android device before describing a feature as working.

See [Android host instructions](android-host/README.md) and [platform architecture](docs/PLATFORM_ARCHITECTURE.md).

## Upstream source

This repository also contains source code inherited from the [official Telegram Android repository](https://github.com/DrKLO/Telegram). Telegram's own source, build instructions and licensing requirements apply to those upstream directories. Telemax-specific development takes place in `android-host/` (Classic), `android-unified/` (Unified) and the project documentation.
