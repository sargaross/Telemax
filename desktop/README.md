# Telemax Desktop — Windows shell

This is the first executable Windows shell milestone. It uses Electron and two independent `WebContentsView` instances.

## Run locally

Requires Node.js 20. Install and start:

```bash
cd desktop
npm install
npm start
```

Build a Windows installer:

```bash
npm run dist:win
```

The installer output is written to `desktop/release/`.

## Current behavior

- Telegram Web and MAX Web are loaded in separate persistent Electron partitions.
- The top tabs switch visibility without reloading the other service.
- Each service has a reload control and an independent clear-session control.
- Remote pages run without Node integration and without a privileged application bridge.
- New windows are opened in the system browser.

## Known limitations

- This is a desktop shell, not a native Telegram or MAX client.
- Web-client login, availability, feature support and embedding restrictions must be tested on real Windows machines.
- The current navigation guard only rejects non-HTTP(S) top-level navigations; it is not a complete origin allowlist.
- File transfer, notifications, calls, tray behavior and startup integration are not implemented.
- There is no cross-messenger forwarding. The prototype action remains non-functional for real delivery.
- No Windows installer has been built or tested in this repository yet.

## Security notes

Never add `nodeIntegration` to remote service views, never expose authentication tokens to the renderer, and do not add a JavaScript bridge to Telegram or MAX pages. Review all navigation and permission behavior before distribution.
