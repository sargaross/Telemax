# Telemax — product direction

## Decision record
- Platforms: Windows and Android.
- Primary value: fast switching between Telegram and MAX.
- Navigation: two persistent tabs, Telegram and MAX.
- Cross-service forwarding: manual, initiated from a specific message and confirmed by the user.

## UX requirements
- Switching tabs must not require reopening the app or repeating sign-in when the service permits persistent sessions.
- Each service keeps its own session boundary and account state.
- The active service is always visually obvious.
- Forwarding starts from a message action, asks for a destination, previews the selected content, and requires confirmation.
- Show a clear unavailable state if a service integration cannot legally or technically deliver the message. Never silently copy or claim delivery.

## Implementation sequence
1. Validate the tabbed UI prototype.
2. Choose a desktop shell and Android host architecture.
3. Validate Telegram and MAX authentication/session behavior on both platforms.
4. Implement service switching with independent sessions.
5. Investigate supported forwarding routes. Telegram MTProto is available to third-party clients under its requirements; MAX's public API is bot-focused and does not currently establish arbitrary personal-account messaging access.
6. Enable only forwarding paths proven to work with supported APIs.

## Non-goals for the first milestone
- Merging both inboxes into one timeline.
- Automatic message mirroring.
- Claiming full feature parity for calls, notifications, media, or background delivery before platform validation.
- Using undocumented/private endpoints or collecting account credentials outside the services' supported login flows.
