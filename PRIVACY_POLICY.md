# NewNet for Android — Privacy Policy

Last updated: 2026-12-24

NewNet for Android is an open-source, lightweight, privacy-first network utility app with an internet speed test, live speed monitor, and Keep Awake tools.

**In short: NewNet does not collect, sell, or track your personal data.** The app has zero ads, zero analytics, zero telemetry, no user accounts, and no developer-operated backend server. Network requests only happen when you actively start a speed test (or when the optional automatic update check runs against GitHub Releases).

## Permissions and Why They Are Used

| Permission | Purpose |
| --- | --- |
| **Internet & Network State** (`INTERNET`, `ACCESS_NETWORK_STATE`) | Running speed tests, detecting offline state before testing, and checking GitHub Releases for app updates. |
| **Notifications** (`POST_NOTIFICATIONS`, optional) | Showing the optional live network speed indicator, Keep Awake countdowns, and update alerts. |
| **Foreground Services** (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`) | Keeping the optional user-enabled live network speed monitor running reliably in the background (and running widget-triggered speed tests). |
| **Wake Lock** (`WAKE_LOCK`) | Keeping your screen awake only while you turn on **Keep Awake** or one of its timers. |
| **Run at Startup** (`RECEIVE_BOOT_COMPLETED`) | Restoring active user-enabled preferences (such as the optional live speed monitor) after a device reboot or app update. |
| **Install Unknown Apps** (`REQUEST_INSTALL_PACKAGES`, **`github` flavor only**) | Letting the built-in updater launch Android's package installer when you choose to install a new NewNet release downloaded from GitHub Releases. The **`standard` flavor omits this permission entirely**. |

### Permissions NewNet Does **Not** Request
- **No Storage / Media / All Files Access**.
- **No Notification Access**.
- **No Accessibility Service**.
- **No Modify System Settings (`WRITE_SETTINGS`)**.
- **No Location, Camera, Microphone, Contacts, or Call Logs**.

## Network Requests

Built-in outbound connections require **HTTPS** (`cleartextTrafficPermitted="false"`):

- **Speed Test & Public IP (only when you start a test or refresh connection info):** `https://speed.cloudflare.com` (including `/cdn-cgi/trace`), `https://cp.cloudflare.com/generate_204` (captive-portal check), and `https://ash-speed.hetzner.com` (download fallback).
- **DNS Benchmark, Lookup & Hijack Check (only when you run a DNS tool):** `https://cloudflare-dns.com`, `https://dns.google`, `https://dns.quad9.net`, `https://doh.opendns.com`, and `https://dns.adguard-dns.com` (HTTPS DoH only — no VPN, no background logging).
- **Diagnostic Tools (only when you tap to run):** `https://rdap.org` (WHOIS/RDAP lookup) and the specific host/URL you enter in Ping, Traceroute, TLS Inspector, HTTPS Probe, or Saved Endpoints.
- **App Updates:** `https://api.github.com/repos/sfdcnaveen/NewNet-Android/releases/latest` and `github.com` release assets.

## Local Storage & Backups

- Last speed test results and app preferences are stored locally via Jetpack DataStore.
- **Cloud backups and device-to-device backups are disabled** (`android:allowBackup="false"`, with `sharedpref`, `database`, and `file` excluded in `data_extraction_rules.xml`).
- Downloaded update APKs (`github` flavor only) are stored in app cache and cleaned up automatically.
- Clearing app data or uninstalling NewNet removes all locally stored settings.

## Security

- All built-in API traffic uses HTTPS only; cleartext HTTP is disabled at the Android network-security config level.
- In-app update downloads are restricted to trusted GitHub Release hosts and capped at a safe file-size limit before opening Android's installer.
- No bundled third-party native binaries (`yt-dlp`, `ffmpeg`, `libtorrent4j` were removed).
- Open-source code lets anyone inspect or build the app from source.

## Contact

Questions or privacy concerns? Open an issue at [github.com/sfdcnaveen/NewNet-Android/issues](https://github.com/sfdcnaveen/NewNet-Android/issues) or email `naveenkumarpasupuleti@duck.com`.
