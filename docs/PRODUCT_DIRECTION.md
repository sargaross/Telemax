# Telemax — product direction

## Decision record
- Platform: Android phones only.
- Primary value: fast switching between Telegram and MAX.
- Navigation: two persistent tabs, Telegram and MAX.
- Cross-service forwarding: manual, initiated from a specific message and confirmed by the user.

## UX requirements
- Switching tabs must not require reopening the app or repeating sign-in when the service permits persistent sessions.
- Each service keeps its own session boundary and account state.
- The active service is always visually obvious.
- The interface is designed for phone screens, touch input, portrait orientation and Android system insets.
- Forwarding starts from a message action, asks for a destination, previews the selected content, and requires confirmation.
- Show a clear unavailable state if a service integration cannot legally or technically deliver the message. Never silently copy or claim delivery.

## Implementation sequence
1. Validate the phone-sized tabbed UI prototype.
2. Build the native Kotlin Android host with independent WebView sessions.
3. Validate Telegram and MAX authentication/session behavior on physical Android devices.
4. Implement reliable service switching, process recreation and independent session clearing.
5. Investigate supported forwarding routes. Telegram MTProto is available to third-party clients under its requirements; MAX's public API is bot-focused and does not currently establish arbitrary personal-account messaging access.
6. Enable only forwarding paths proven to work with supported APIs.

## Non-goals
- Windows, macOS, Linux or browser desktop applications.
- Merging both inboxes into one timeline.
- Automatic message mirroring.
- Claiming full feature parity for calls, notifications, media, or background delivery before platform validation.
- Using undocumented/private endpoints or collecting account credentials outside the services' supported login flows.
