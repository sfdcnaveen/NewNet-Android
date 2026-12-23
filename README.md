# NewNet for Android

A lightweight, privacy-focused native Android companion to [NewNet](https://github.com/sfdcnaveen/NewNet) for macOS — built with **Kotlin**, **Jetpack Compose**, and **Material 3 Expressive**.

> **Status:** `V0.2.0` released — signed universal APK (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) bundling **`yt-dlp 2026.12.12`** available on GitHub Releases.

## Material 3 Expressive Design

- **`MaterialExpressiveTheme`** with spring-based `MotionScheme.expressive()` (respects Android reduced motion), Light / Dark / Dynamic Color, and font scaling.
- **`MediumFlexibleTopAppBar`** with smooth collapsing scroll behavior.
- **`HorizontalFloatingToolbar` Navigation:** Shiori-inspired floating pill toolbar at the bottom with scroll-away behavior (`exitAlwaysScrollBehavior`), animated `primaryContainer` active pill, haptic feedback, and IME auto-hide.
- **Expressive Typography & Connected Button Groups:** Heavy Shiori-inspired headline/display weights with tight tracking; connected `ToggleButton` groups (`ButtonGroupDefaults`) for theme selection and Downloads `Info | Options | Download` controls.
- **`LoadingIndicator` / `ContainedLoadingIndicator`**, **`LinearWavyProgressIndicator`**, and **`CircularWavyProgressIndicator`**.
- Morphing press shapes (`ButtonDefaults.shapes()`, `IconButtonDefaults.shapes()`) on primary actions and transport controls.
- Adaptive launcher icon matching macOS NewNet with a dedicated `<monochrome>` layer for Material You themed icons.

## Features

- **Music Scrobbling:** Automatic **Last.fm** (2-field web auth: API Key + Secret) and **ListenBrainz** (token auth with strict-TLS retry) scrobbling via `NotificationListenerService` + `MediaSessionManager`. Scrobbles after the **first 30 seconds** with duplicate prevention, loop detection, and offline retry (`WorkManager`).
- **Now Playing Card:** Album art with a tight centered cover-matched glow, wavy progress bar, playback controls, and integrated outline → fill brand symbols for **Last.fm** and **ListenBrainz**.
- **Clean Recent Scrobbles:** Minimal rows (artwork/icon, title, artist, relative timestamp) with a top-right clear icon button.
- **`yt-dlp` Media Downloader (Seal-inspired):** Share-to-download (`ACTION_SEND`) via `youtubedl-android` (universal ABIs: `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) + FFmpeg, supporting **Video / MP3 / M4A / Opus / GIF / Ringtone**, trim presets (`Full / 30s / 60s / Custom`), media info & format picker, metadata/thumbnail/chapter embedding, split-by-chapters, subtitles, SponsorBlock, playlists, concurrent fragments, download archive, rate limit, force IPv4, custom command templates, tap-to-play (default player or system chooser), and in-app `yt-dlp` updates.
- **Wallpapers:** Live gallery backed by [NaveenPhotographyPortfolio](https://naveen-photography-portfolio.vercel.app) with pull-to-refresh, infinite scroll, pinch-to-zoom preview, **Save to Gallery**, and **Set Wallpaper** handing untouched full-resolution originals directly to Android's native wallpaper setter.
- **Network Tools & Keep Awake:** Repeatable multi-stream HTTPS speed test (median ping, jitter, warmed 4-stream download, confirmed 3-stream upload), persistent optional live network speed notification (`TrafficStats`, restarts after app update/reboot and pauses when screen is off), and Keep Awake toggle + Quick Settings tile.
- **In-App GitHub Updates:** Automatic launch check + periodic 12-hour background notification presenting a Material 3 Expressive update pop-up dialog with release notes, wavy download progress, `Update`, `Later`, and `Skip version`, restricted strictly to official GitHub HTTPS hosts.
- **Automated `yt-dlp` Bundle Check:** `scripts/update_ytdlp_bundle.sh` (SHA-256 verified against official `SHA2-256SUMS`) keeps `app/src/main/res/raw/ytdlp` current and upgrades older cached binaries on launch without downgrading newer user-updated copies. Wired into `.github/workflows/android-release.yml`.
- **Minimal Settings & Privacy:** No filler copy; provider rows appear only when Scrobbling is enabled; saved credentials encrypted with **Android Keystore (AES-256-GCM)** and collapsed behind compact status rows. Cleartext HTTP and cloud backups are disabled.

### Explicitly Excluded / Deferred
- BitTorrent downloads (deferred)
- Discord Rich Presence
- Speech-to-Text & Clipboard History *(built into Android / Gboard)*
- macOS-only utilities *(Scroll Inverter, Finder Cut & Paste, Quit on Close)*

## Local CLI Build Setup (No Android Studio Required)

```bash
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew test assembleDebug
adb install -r build/test-apk/NewNet-Android-debug-universal.apk
```

See [AGENTS.md](AGENTS.md) for engineering, design, and delivery standards, and [docs/ROADMAP.md](docs/ROADMAP.md) for the phased build plan.
