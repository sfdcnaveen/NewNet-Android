# NewNet-Android v1 Roadmap

## Architecture Overview

- **UI:** Kotlin + Jetpack Compose + **Material 3 Expressive** (`androidx.compose.material3:material3:1.5.0`+)
- **State:** `ViewModel` + `StateFlow` + Coroutines
- **Storage:** DataStore (settings), Android Keystore / Encrypted storage (tokens & keys), Room (scrobble & download history)
- **Networking:** OkHttp / Ktor (Last.fm, ListenBrainz, iTunes Search artwork fallback, speed test)
- **Media Detection:** `NotificationListenerService` + `MediaSessionManager`
- **Downloads:** `youtubedl-android` (`arm64-v8a` split) + WorkManager / Foreground Service
- **Artwork:** Coil + lightweight dominant-color extraction for subtle cover-only glow

## Milestones

### Phase 1 — App Shell & Design System
- Initialize Gradle Kotlin DSL project (`compileSdk` / `targetSdk` matching installed SDK in `~/Library/Android/sdk`, `minSdk` 26+)
- Set up Material 3 Expressive theme (Light/Dark/Dynamic Color, typography, reduced-motion helpers, TalkBack support)
- Bottom navigation for **Network**, **Downloads**, and **Music**, plus minimal **Settings** screen
- Add the custom outline → fill **Last.fm** and **ListenBrainz (MetaBrainz)** vector icons

### Phase 2 — Music Scrobbling & Now Playing
- Implement `NotificationListenerService` media observer (inspired by Pano Scrobbler)
- Port Last.fm (MD5 auth signature + `nowPlaying` + `scrobble`) and ListenBrainz (`nowPlaying` + `scrobble`) clients
- Track per-provider scrobble eligibility (30s+), duplicate prevention, loop detection, and offline retry queue
- Build Now Playing card with album art, tight subtle cover-only glow, playback controls, and outline→fill provider icons
- Keep Recent Scrobbles rows minimal (icon, title, artist, timestamp)
- Hide saved API keys/tokens in Settings behind compact status rows

### Phase 3 — `yt-dlp` Downloader & Audio Trimmer
- Integrate `youtubedl-android` with `arm64-v8a` ABI split and in-app `yt-dlp` update support
- Handle Android Share Sheet (`ACTION_SEND`) for instant video/audio/GIF link downloads
- Add trim range picker (including First 30s / First 60s presets), MP3 extraction, GIF export, and direct Android ringtone saving via `MediaStore` / `RingtoneManager`
- Run downloads in a foreground service with progress notification and cancel/retry support

### Phase 4 — Network Tools & Keep Awake
- Implement one-tap HTTP download/upload/ping speed test
- Add optional live network speed notification (`TrafficStats`) with battery-friendly intervals
- Add Keep Awake toggle and Quick Settings `TileService`

### Phase 5 — Verification & Release
- Unit test core logic (Last.fm signatures, metadata parsing, scrobble rules, URL validation, trim args)
- Verify Light/Dark/Dynamic Color, font scaling, TalkBack, and reduced motion
- Produce signed release APK + GitHub Releases workflow

## Explicitly Deferred
- Discord Rich Presence (not part of v1)
- Speech-to-Text & Clipboard History (built into Android/Gboard)
