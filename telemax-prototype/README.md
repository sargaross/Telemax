# Telemax prototype

This folder contains a browser-runnable UI prototype for the Android phone app direction.

## Current interaction
- Two service tabs: Telegram and MAX.
- A chat list and conversation preview change when the service tab changes.
- A message-level **Forward to another messenger** action opens a destination chooser.
- The prototype does not connect to either service and does not send messages. All chat content is mock data.

## Product direction
1. Keep switching between services immediate and predictable on a phone screen.
2. Keep forwarding explicitly user-triggered (manual), with a destination confirmation step.
3. Add real account connections only through supported authentication and integration mechanisms.
4. Never present a mock forwarding action as a delivered message.

## Platform plan
- Android only: native Kotlin host app with service tabs and isolated WebView sessions.
- The browser prototype is for interaction/design review; the installable app is built from `android-host/`.

## Integration constraints
- Telegram supports third-party clients through its documented API/MTProto subject to API credentials, security requirements, and licensing.
- MAX's public developer interface is bot-oriented. It must not be treated as permission to read or send arbitrary messages from a user's personal account.
- Until a supported MAX user-client integration exists, cross-service forwarding must remain disabled or be clearly marked as unavailable. A bot-based workflow may be evaluated separately, with explicit limitations.

## Run
Open `index.html` in a modern browser. This is a UI prototype, not an installable Android build.
