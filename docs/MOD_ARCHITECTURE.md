# Mod architecture

## Project direction

This project is an unofficial Android client fork based on the Telegram for Android source tree. The first release keeps Telegram's familiar visual language and interaction patterns; it does not attempt a wholesale redesign.

The application must use its own API credentials, application identifier, signing key, Firebase configuration, display name, and visual identity before distribution. It must not present itself as the official Telegram app.

## Architecture boundaries

- **Telegram core (existing):** MTProto transport, account/session management, updates, message storage, media pipeline, calls, notifications, and existing screens. Avoid changing protocol and security code for visual features.
- **Mod layer (new):** isolated code under `org.telegram.ui.mod`. It owns mod-specific preferences, theme tokens, feature flags, and UI extensions.
- **UI integration:** adapt existing Telegram screens incrementally. Prefer existing components and theme infrastructure over parallel replacements.
- **Build and release:** preserve upstream build structure; use mod-owned package/application IDs and secrets outside source control for distributable builds.

## Initial package layout

```
TMessagesProj/src/main/java/org/telegram/ui/mod/
  ModTheme.java          # Initial light/dark palette and semantic color tokens
```

Planned growth:

```
org.telegram.ui.mod/
  preferences/           # Mod settings and persistent feature flags
  theme/                 # Theme provider and appearance integration
  ui/                    # Small, isolated UI extensions
```

## Delivery sequence

1. **Foundation:** isolate mod code, document build requirements, add semantic theme tokens.
2. **Visual integration:** apply the existing Telegram-like palette to chat list, chat header, message bubbles, composer, and settings without changing interaction behavior.
3. **Preferences:** add a dedicated mod settings screen and persist only mod-owned preferences.
4. **Quality:** verify light/dark modes, RTL, font scaling, accessibility, tablet layouts, and message/media flows.
5. **Distribution:** configure unique app identity, API credentials, Firebase, signing, licensing notices, and reproducible release workflow.

## Engineering rules

- Keep protocol, cryptography, authentication, and secret-handling changes out of visual-only patches.
- Never commit API hashes, signing passwords, private keys, Firebase service credentials, or user data.
- Preserve upstream license and attribution notices; publish corresponding source changes as required by the applicable license.
- Keep changes small and buildable. Each UI change should be tested against the existing Telegram flows.
