# Telemax platform architecture

**Status:** proposed MVP architecture; not yet implemented.

## Product scope

- Windows and Android.
- Two persistent top-level tabs: Telegram and MAX.
- Each tab opens the corresponding official web client.
- Switching tabs preserves the web session when the platform and service permit it.
- No unified inbox and no automatic message mirroring.
- Cross-service forwarding remains disabled until a supported delivery path exists.

## Windows MVP

Use Electron with two isolated persistent sessions:

- Telegram: `session.fromPartition("persist:telegram")`
- MAX: `session.fromPartition("persist:max")`

Render each service in its own `WebContentsView` (not an iframe). Keep the app's local navigation chrome separate from remote service content.

Security requirements:

- `nodeIntegration: false`, `contextIsolation: true`, `sandbox: true`.
- Do not expose Electron APIs to remote pages.
- Allow navigation only to explicitly approved service origins and required authentication/CDN origins after validation.
- Open external links in the system browser after user confirmation.
- Deny unexpected permission requests; request camera/microphone only when a user explicitly starts a supported feature.
- Keep service sessions in separate persistent partitions.
- Provide a visible way to clear each service's local session independently.

## Android MVP

Use a native Kotlin host with two service screens backed by Android WebView.

- Load `https://web.telegram.org/` and `https://web.max.ru/` as top-level pages, not iframes.
- WebView cookies and web storage are scoped by origin; keep the two services on their own origins and never inject shared authentication data.
- Enable JavaScript and DOM storage only because the official web clients require them.
- Do not add a JavaScript bridge to remote service pages.
- Restrict top-level navigation to approved service domains; handle external links outside the app.
- Preserve cookies across activity recreation and app restarts; provide per-service clear-session controls.
- Deny camera, microphone, location and file access by default; implement narrowly scoped user-initiated permissions only after testing.
- Validate file selection/download, notifications, accessibility, and background behavior independently. Do not promise parity with native apps.

## Shared UI behavior

- Two tabs remain visible at the top.
- Switching tabs changes the active service view without forcing a reload.
- Each service displays its own loading, offline, login and error states.
- The active service is visually unambiguous.
- No password, one-time code, cookie or access token is read by Telemax application code.
- Do not scrape page DOM or inspect internal JavaScript state.

## Forwarding boundary

The prototype's forwarding control remains demonstrative only. A future adapter may offer:
- Telegram personal-account operations through a compliant third-party Telegram client implementation and its required API credentials.
- MAX bot operations through the official Bot API, only for the bot's own conversations and permitted groups/channels.

Neither path currently proves arbitrary direct forwarding between a user's Telegram personal account and their ordinary MAX personal inbox. Do not enable a send button that implies delivery until both ends are supported and end-to-end tested.

## Validation checklist before calling the MVP runnable

### Windows
- [ ] Build and package a Windows installer.
- [ ] Login to Telegram Web and MAX Web independently.
- [ ] Restart the app and confirm both sessions persist.
- [ ] Confirm clearing one service does not clear the other.
- [ ] Test file upload/download and external link handling.
- [ ] Confirm remote pages cannot access Node or local application APIs.

### Android
- [ ] Build and install a debug APK on a physical device.
- [ ] Login to both web clients.
- [ ] Restart the app and confirm sessions persist.
- [ ] Confirm navigation and external links are constrained.
- [ ] Test file upload/download and keyboard behavior.
- [ ] Test process recreation, low-memory recovery and offline states.

### Product
- [ ] Verify current Telegram and MAX web-client terms and embedding restrictions.
- [ ] Verify the actual supported feature set in each web client.
- [ ] Keep forwarding disabled until a supported route is demonstrated.

## Non-goals

- Embedding one service inside the other.
- Sharing cookies or authentication tokens between services.
- Reverse-engineering private endpoints.
- Reading private app data from a rooted Android device.
- Claiming native call, push-notification or background-sync parity.
