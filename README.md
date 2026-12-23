# NewNet for Android

A lightweight, privacy-focused native Android companion to [NewNet](https://github.com/sfdcnaveen/NewNet) for macOS — built with **Kotlin**, **Jetpack Compose**, and **Material 3 Expressive**.

> **Status:** Initial repository setup (planning complete; implementation not started yet).

## Planned v1 Features

- **Music Scrobbling:** Automatic **Last.fm** and **ListenBrainz** scrobbling via Android's `NotificationListenerService` (works across Spotify, Apple Music, YouTube Music, Tidal, and local players).
- **Now Playing Card:** Material 3 Expressive card with album art, a subtle cover-matched glow, quick playback controls, and integrated outline → fill brand symbols for **Last.fm** and **ListenBrainz**.
- **Video & Audio Downloader (`yt-dlp`):** Share-to-download support from YouTube, Reddit, TikTok, and more via `youtubedl-android`, with audio extraction (MP3), trimming, GIF export, and direct Android ringtone creation.
- **Network Tools:** One-tap internet speed test and optional live network speed notification.
- **Keep Awake:** Quick toggle and Quick Settings tile to keep the screen awake.

### Explicitly Excluded for v1
- Discord Rich Presence
- Speech-to-Text & Clipboard History *(built into Android / Gboard)*
- macOS-only utilities *(Scroll Inverter, Finder Cut & Paste, Quit on Close)*

## Privacy
- Zero ads, zero telemetry, zero analytics.
- Credentials and tokens stay encrypted on-device.

## Local CLI Build Setup (No Android Studio Required)

Your MacBook already has the core tools installed:
- **JDK:** OpenJDK 21 (Temurin LTS)
- **Android SDK:** `~/Library/Android/sdk`
- **Device CLI:** `adb` (`/opt/homebrew/bin/adb`)

Once Gradle scaffolding is added:

```bash
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew test
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

See [AGENTS.md](AGENTS.md) for engineering, design, and delivery standards, and [docs/ROADMAP.md](docs/ROADMAP.md) for the phased build plan.
