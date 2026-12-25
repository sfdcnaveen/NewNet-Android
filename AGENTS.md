# NewNet-Android Agent Rules

NewNet-Android is the standalone native Android companion to the macOS **NewNet** utility app. It lives in its own repository and codebase—never modify the macOS `NewNet` repo from here.

The app should feel like a first-class, modern native Android product built with **Kotlin**, **Jetpack Compose**, and **Material 3 Expressive**. Prioritize clarity, privacy, accessibility, smooth purposeful motion, and battery efficiency over decorative clutter.

## Project Defaults

- **Platform:** Android only (target `arm64-v8a` primary ABI; optional split builds for APK size control).
- **Language & UI:** Kotlin + Jetpack Compose + **Material 3 Expressive** (`androidx.compose.material3:material3:1.5.0` or newer).
- **Build Environment (No Android Studio Required):**
  - JDK 21 (Temurin LTS)
  - Android SDK at `~/Library/Android/sdk` (`ANDROID_HOME="$HOME/Library/Android/sdk"`)
  - Gradle wrapper (`./gradlew`) + `adb`
- **Core Architecture:** Clean separation between UI (Compose), state (ViewModel + `StateFlow`), domain/services, and persistence (Room / DataStore / Android Keystore).

## Scope Boundaries (v1)

- **In scope:**
  - Music scrobbling (**Last.fm** + **ListenBrainz**) via Android `NotificationListenerService` (inspired by Pano Scrobbler)
  - Now Playing card with album art, subtle cover-matched glow, and integrated outline→fill brand symbols
  - `yt-dlp` video/audio/GIF downloader, Share Sheet integration, audio trimmer, and Android ringtone export via `youtubedl-android`
  - Network speed monitor (optional persistent notification) and one-tap speed test
  - Keep Awake Quick Settings tile / toggle
- **Explicitly excluded for now:**
  - **Discord Rich Presence** (excluded from v1; do not add Discord SDK or unofficial gateway tokens)
  - **Speech-to-Text** (built into Android/Gboard)
  - **Clipboard History** (built into Android/Gboard)
  - Desktop-only features: Scroll Inverter, Finder Cut & Paste, Quit on Close

## Privacy & Security Rules

- Zero ads, zero telemetry, zero analytics tracking.
- Store API keys, session keys, and tokens securely (Android Keystore / encrypted storage)—never hardcode credentials in source or git.
- Request permissions strictly on demand (Notification Access for scrobbling, Notifications for background downloads/speed monitor, storage via scoped `MediaStore` / SAF).
- Validate external URLs strictly (HTTPS only for artwork/API endpoints and trusted sources for `yt-dlp` updates).

## Design Engineering & Material 3 Expressive Rules

- Use native **Material 3 Expressive** components, typography, adaptive dynamic color, shapes, wavy progress indicators, and spring motion.
- Support **Light Mode**, **Dark Mode**, **Dynamic Color**, and **font scaling**.
- Keep visual hierarchy clear; avoid excessive cards, gradients, shadows, or decorative clutter.
- Respect **reduced motion** (`Settings.Global.ANIMATOR_DURATION_SCALE` / Compose motion helpers) for all meaningful transitions.
- Support **TalkBack** with clear content descriptions, roles, state descriptions, and comfortable touch targets (`≥ 48dp`).
- Never communicate status by color alone—always pair with icon state (e.g., outlined vs filled), content description, or concise text.

## User Design & Delivery Preferences (Always Follow)

- **Minimal Settings UI — no unwanted text:** Do not display explanatory paragraphs, marketing copy, or filler helper text on Settings screens. Keep titles, labels, and status text concise; show errors only when an error actually occurs.
- **Hide saved IDs and credentials in Settings:** Once an API key, token, session key, or similar identifier is saved, do not keep its raw value or input field visible on the Settings screen. Collapse it to a compact status row with action buttons (e.g., `Change`, `Disconnect`, `Retry` only when disconnected/errored).
- **Integrate status symbols into primary cards:** Display provider status symbols (**Last.fm**, **ListenBrainz**) cleanly inside the Now Playing card—outlined while pending and filled once completed—rather than stacking separate provider cards underneath.
- **Tight, subtle album art glow:** Keep any album-art color glow subtle and strictly centered around the artwork itself so it never washes behind track title, artist, or album text.
- **Clean Recent Scrobbles list:** Keep recent scrobble rows minimal (icon, title, artist, timestamp)—no duplicated provider icons on every row.
- **Always create an installable test build:** After every change—even when the user does not explicitly ask for one—build and verify an installable APK under `build/test-apk/` (without overwriting release artifacts) so the user can install and test locally via `adb install` right away.

## Engineering & Testing Rules

- Keep changes focused and reversible; do not add unnecessary third-party UI frameworks.
- Keep core logic (signature generation, URL validation, metadata parsing, scrobble eligibility/deduplication, artwork matching) decoupled from Android framework APIs so it is cleanly unit-testable with JUnit/Kotlin tests.
- Avoid unnecessary background polling: prefer `NotificationListenerService` / `MediaSession` callbacks, event-driven flows, and bounded backoff.
- **Floating bottom toolbar scroll regression rule:** Never re-introduce `FloatingToolbarDefaults.exitAlwaysScrollBehavior` alongside `TopAppBarDefaults.exitUntilCollapsedScrollBehavior`. Always use `ToolbarScrollVisibility` (`core/navigation/ToolbarScrollVisibility.kt`) via `onPreScroll` (`NestedScrollSource.UserInput`) + `AnimatedVisibility`, reset visibility and top-bar offset on every route change, and keep `ToolbarScrollVisibilityTest` passing.
- Every task must run `./gradlew test` and build an installable test APK before completion.
- Use clear branch/PR hygiene (no force-pushing `main`; professional release notes; keep `README.md` up to date).
