# MAX integration research

**Status:** research only; no MAX protocol code has been copied into Telemax.

## Repositories reviewed

### MinRussianDeveloper/Max2TG

- Repository: https://github.com/MinRussianDeveloper/Max2TG
- README: https://github.com/MinRussianDeveloper/Max2TG/blob/main/README.md
- Protocol client: https://github.com/MinRussianDeveloper/Max2TG/blob/main/max_proto/max_client.py
- Wire client: https://github.com/MinRussianDeveloper/Max2TG/blob/main/max_proto/standalone_client.py
- Authentication: https://github.com/MinRussianDeveloper/Max2TG/blob/main/max_proto/fresh_auth.py

The project describes a two-way MAX ↔ Telegram bridge. Its bundled `max_proto/` package implements a MAX client, including chat listing/history, message sending, media handling and forwarding. It uses a custom packet format with MessagePack and a TLS connection. The inspected authentication code targets `api-gost.oneme.ru:443`, and the default profile imitates an Android MAX app build.

This is useful evidence that a personal-account integration has been reverse-engineered by a third party. It is **not** an official MAX SDK or a documented public API. The repository README does not identify a license, and the common root license files (`LICENSE`, `LICENSE.md`, `COPYING`, `NOTICE`) were not present at the paths checked. Therefore Telemax must not copy, vendor, or redistribute this implementation unless the author provides an explicit compatible license or permission.

### ttrroyy/MRTT

- Repository: https://github.com/ttrroyy/MRTT
- MAX WebView manager: https://github.com/ttrroyy/MRTT/blob/stable/app/src/main/java/com/mrtt/client/MaxAuthWebViewManager.kt

This is an Android VPN/tunnelling project, not a MAX client. Its MAX-related code opens `https://web.max.ru` in an Android WebView and inspects page state to detect authentication. It is not a reusable messaging SDK. Its README identifies PolyForm Noncommercial 1.0.0, which is not suitable for copying into a general-purpose distributable Telemax product without separate permission.

### Official MAX Bot API and schema

- Official documentation: https://dev.max.ru/docs-api/
- Official OpenAPI schema repository: https://github.com/max-messenger/api-schema
- Current API host in the documentation: `platform-api2.max.ru`; authentication uses the `Authorization` header.

The official API supports bot identities, not arbitrary personal-account sessions. A bot can send messages to a user in a dialog when the user/bot relationship and API rules permit it. The API also supports group chats and channels where the bot has been added; reading a group's message history is restricted to cases where the bot is an administrator. This is useful for a separate bot integration, but it does not expose the signed-in user's ordinary MAX inbox or let Telemax impersonate that user.

The official OpenAPI schema is licensed Apache 2.0. It can be used to generate a bot API adapter, subject to the schema's license and MAX platform terms. It must not be presented as a personal-account SDK.

## Technical and security assessment

| Area | Finding | Telemax implication |
|---|---|---|
| Official client source | No official MAX client source was identified in this search | Do not assume the client can be forked |
| Official public integration | Official MAX Bot API and Apache-2.0 OpenAPI schema are available | Supports bot conversations and permitted groups/channels, not the user's general personal inbox |
| Third-party personal-account client | Max2TG contains reverse-engineered protocol code | Experimental only; protocol may change or access may be restricted |
| Authentication | Max2TG handles phone verification and stores an auth bundle | Never collect or transmit user codes/tokens through Telemax servers |
| Session storage | Inspected Max2TG helper writes auth state as JSON | Telemax would need OS-protected secret storage, not plaintext JSON |
| Android app data extraction | Max2TG includes ADB/root-based extraction from app preferences | Not viable for ordinary non-rooted Android users; do not build around it |
| Licensing | No license file found at common root paths in Max2TG; MRTT declares non-commercial terms | Do not copy either project's implementation into Telemax |

The inspected Max2TG authentication scripts print verification tokens and write session bundles to local files. That is a further reason not to reuse their authentication flow as-is. Any future integration must use an explicit user-controlled sign-in flow, protect credentials with Windows Credential Manager / Android Keystore, and avoid sending session secrets to Telemax infrastructure.

## Decision for Telemax

1. **Do not import Max2TG or MRTT source code.** There is no verified compatible license for the former, and the latter is non-commercial.
2. Keep MAX as an isolated service adapter behind a narrow interface. The UI must not depend on MAX protocol details.
3. For the first runnable milestone, evaluate opening the official MAX web client (`https://web.max.ru`) in its own isolated, persistent browser session on Windows and Android. This is a feasibility path, not a claim that embedded login, notifications, calls or media are guaranteed to work.
4. Use the official MAX Bot API/OpenAPI schema only for explicitly bot-based features. Clearly distinguish a bot conversation from the user's personal account.
5. Treat reverse-engineered protocol support as out of scope unless MAX publishes an official supported API or the project obtains clear authorization and a suitable license. Do not silently fall back to private endpoints.
6. Cross-service forwarding remains disabled until a supported route is demonstrated end-to-end.

## Next validation tasks

- Windows: prototype two independent browser profiles/partitions, one for Telegram Web and one for MAX Web, and test that login state remains isolated after restart.
- Android: prototype two independent WebView data directories or equivalent isolated browser sessions; verify the services' current embedding policies before choosing this approach.
- Verify navigation, file upload/download, clipboard, notifications, accessibility, and session persistence separately for each platform.
- Keep the existing message-forwarding UI in demo state until a supported delivery mechanism is available.
