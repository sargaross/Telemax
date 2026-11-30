# Telemax Android architecture

**Platform scope:** Android phones only.

## Product scope

- Native Android application written in Kotlin.
- Two persistent top-level tabs: Telegram and MAX.
- Each tab opens the corresponding official web client in its own WebView.
- Switching tabs should preserve each service's session.
- No unified inbox and no automatic message mirroring.
- Cross-service forwarding remains disabled until a supported delivery path exists.

## Android host

Use a native Kotlin host with two service screens backed by Android WebView.

- Load `https://web.telegram.org/` and `https://web.max.ru/` as top-level pages, not iframes.
- Keep service navigation and session state separated; never inject shared authentication data.
- Enable JavaScript and DOM storage only because the official web clients require them.
- Do not add a JavaScript bridge to remote service pages.
- Restrict top-level navigation to approved service domains; handle external links outside the app.
- Preserve cookies across activity recreation and app restarts; provide per-service clear-session controls.
- Deny camera, microphone, location and file access by default; implement narrowly scoped user-initiated permissions only after testing.
- Validate file selection/download, notifications, accessibility, and background behavior independently. Do not promise parity with native apps.

## UI behavior

- Two tabs remain visible at the top: Telegram and MAX.
- Switching tabs changes the active service view without forcing a reload.
- Each service displays its own loading, offline, login and error states.
- The active service is visually unambiguous.
- No password, one-time code, cookie or access token is read by Telemax application code.
- Do not scrape page DOM or inspect internal JavaScript state.
- Layout must adapt to phone screens and system insets; support portrait orientation and keyboard resizing.

## Forwarding boundary

The prototype's forwarding control remains demonstrative only. A future adapter may offer Telegram personal-account operations through a compliant client implementation and MAX bot operations through the official Bot API, within their respective limitations.

Neither path currently proves arbitrary direct forwarding between a user's Telegram personal account and their ordinary MAX personal inbox. Do not enable a send button that implies delivery until both ends are supported and end-to-end tested.

## Validation checklist

- [ ] Build and install a debug APK on a physical Android phone.
- [ ] Login to both web clients.
- [ ] Restart the app and confirm sessions persist independently.
- [ ] Confirm clearing one service does not clear the other.
- [ ] Confirm navigation and external links are constrained.
- [ ] Test file upload/download and keyboard behavior.
- [ ] Test process recreation, low-memory recovery and offline states.
- [ ] Verify Telegram and MAX web-client terms and embedding restrictions.
- [ ] Keep forwarding disabled until a supported route is demonstrated.

## Non-goals

- Windows, macOS, Linux or browser desktop applications.
- Embedding one service inside the other.
- Sharing cookies or authentication tokens between services.
- Reverse-engineering private endpoints.
- Reading private app data from a rooted Android device.
- Claiming native call, push-notification or background-sync parity.
