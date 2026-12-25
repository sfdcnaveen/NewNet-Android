# NewNet for Android

A fast, lightweight, open-source **network diagnostics utility** for Android — the mobile companion to [NewNet for macOS](https://github.com/sfdcnaveen/NewNet).

Measure **internet speed & bufferbloat**, inspect **connection details & public IP history**, benchmark and verify **encrypted DNS**, and run **Ping, Traceroute, TLS certificate inspection, HTTPS probes, WHOIS (RDAP), and offline subnet calculations** — all in a clean **Material 3 Expressive** app built with **Kotlin** and **Jetpack Compose**.

No ads. No telemetry. No accounts. No root, Shizuku, ADB, VPN, or invasive permissions.

[![Latest Release](https://img.shields.io/github/v/release/sfdcnaveen/NewNet-Android?style=flat-square&label=release)](https://github.com/sfdcnaveen/NewNet-Android/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/sfdcnaveen/NewNet-Android/total?style=flat-square)](https://github.com/sfdcnaveen/NewNet-Android/releases)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-006494.svg?style=flat-square)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/sfdcnaveen/NewNet-Android/releases/latest)
[![Release APK ~2.3 MB](https://img.shields.io/badge/APK-~2.3%20MB-006494?style=flat-square)](https://github.com/sfdcnaveen/NewNet-Android/releases/latest)
[![Zero Telemetry](https://img.shields.io/badge/privacy-zero%20telemetry%20%E2%80%A2%20HTTPS%20only-2E7D32?style=flat-square)](PRIVACY_POLICY.md)

<p align="center">
  <img src="docs/screenshots/hero-banner.png" width="100%" alt="NewNet for Android — Network, Tools, and DNS tabs">
</p>

## 📸 Screenshots

### Light Mode

| Network | DNS | Tools |
|:---:|:---:|:---:|
| <img src="docs/screenshots/network-light.png" width="260" alt="Network tab in Light mode"> | <img src="docs/screenshots/dns-light.png" width="260" alt="DNS tab in Light mode"> | <img src="docs/screenshots/tools-light.png" width="260" alt="Tools tab in Light mode"> |
| **Speed Test, Live Speed, Keep Awake & Connection** | **DoH Benchmark, Lookup & Hijack Check** | **Ping, Traceroute, TLS, HTTPS Probe, RDAP & Subnet Calc** |

### Dark Mode

| Network | DNS | Tools |
|:---:|:---:|:---:|
| <img src="docs/screenshots/network-dark.png" width="260" alt="Network tab in Dark mode"> | <img src="docs/screenshots/dns-dark.png" width="260" alt="DNS tab in Dark mode"> | <img src="docs/screenshots/tools-dark.png" width="260" alt="Tools tab in Dark mode"> |
| **Speed Test, Live Speed, Keep Awake & Connection** | **DoH Benchmark, Lookup & Hijack Check** | **Ping, Traceroute, TLS, HTTPS Probe, RDAP & Subnet Calc** |

## ✨ Features by Tab

### 🌐 Network
- **Speed Test & Bufferbloat**: One-tap 4-stream HTTPS speed test measuring **idle ping**, **jitter**, **loaded download/upload latency (bufferbloat)**, and sustained throughput (Cloudflare Speed Test with Hetzner download fallback).
- **Integrated Speed Test History**: View and clear your last 20 speed test runs right inside the Speed Test card, directly under **Start**.
- **One-Tap Result Sharing**: Share a clean summary of your ping, jitter, bufferbloat, download/upload speeds, and edge PoP via Android's share sheet.
- **Smart Offline Handling**: Automatically detects offline state with a clear **No internet** status instead of raw hostname errors.
- **Live Speed Monitor**: Optional battery-friendly notification showing live download/upload rates (pauses sampling automatically when the screen turns off).
- **Keep Awake**: Keep your screen on indefinitely or with quick timers (`15m`, `30m`, `1h`, `2h`), plus a Quick Settings tile with live countdown and optional auto-disable on lock.
- **Expressive Connection Card**: Live transport hero badge, capability pills (`Wi-Fi 4–7`, band, `Metered`/`Unmetered`, `VPN`, `Internet OK`), Wi-Fi link speed & signal tiles (or estimated link capacity), tap-to-copy local IPv4/CIDR, subnet mask, gateway, IPv6 global & link-local, DNS servers, and public IP + edge PoP.
- **Captive Portal Check**: Detect hotel/café login pages vs open internet on demand via `NET_CAPABILITY_CAPTIVE_PORTAL` and an HTTPS `204` probe.
- **Integrated IP History & Event Log**: Track public IP changes (last 20, saved locally on refresh or speed test — no background polling) and in-app connectivity transitions directly inside the Connection card.

### 🧱 DNS
- **Resolver Benchmark**: Compare encrypted RFC 8484 DoH latency across Cloudflare, Google, Quad9, OpenDNS, and AdGuard DNS sorted fastest-first, with quick Private DNS copy & settings shortcut.
- **DNS Lookup & Record Inspector**: Query `A`, `AAAA`, `CNAME`, `MX`, `TXT`, `NS`, and `SOA` records over HTTPS DoH JSON with DNSSEC authentication badge and tap-to-copy answers.
- **Hijack / Filtering Check**: Compare your system resolver against encrypted DoH to detect sinkholed or intercepted DNS responses — no VPN required.

### 🛠️ Tools
Organized with a connected **Material 3 Expressive** switcher across three focused views:
- **Probe**
  - **Ping**: System `/system/bin/ping` / `ping6` invoked with explicit arguments (no shell) and **TCP 443** fallback for networks that block ICMP, complete with preset chips and Min / Avg / Max / Loss tiles.
  - **Traceroute**: TTL-incrementing hop trace with wavy progress indicator, cancel control, and numbered hop status pills.
- **TLS & Web**
  - **TLS Certificate Inspector**: Inspect TLS protocol, cipher suite, hostname validity, subject, issuer, SANs, chain length, and days until expiry via pure `SSLSocket` + SNI + default `HostnameVerifier`.
  - **HTTPS Probe**: Check reachability, HTTP status code, redirect count, TTFB / total latency, protocol, and key response headers (strictly HTTPS).
  - **Saved Endpoints**: Bookmark HTTPS URLs and check status, latency, and TLS expiry days left together on demand (zero background alarms).
- **Lookup**
  - **WHOIS (RDAP)**: Query domain and IP ownership over modern HTTPS JSON (`rdap.org`) — no cleartext port-43 WHOIS.
  - **IPv4 / CIDR Subnet Calculator**: 100% offline calculator for network address, broadcast, subnet mask, wildcard mask, usable host range, host count, class, and scope.

### 🧩 Widgets & Design
- **Home Screen Widgets**: **Internet Speed** (with in-widget speed test & live toggle), **Connection** (transport, local/public IP, signal & refresh), **Keep Awake**, and **Keep Awake Timers**.
- **Material 3 Expressive UI**: Dynamic Color (Android 12+), Light / Dark / System themes, wavy progress indicators, smooth spring motion, and full respect for system **reduced motion**, **font scaling**, and **TalkBack** (`≥ 48dp` touch targets).
- **Fast & Tiny**: ~**2.3 MB** minified release APK with bundled **Baseline Profile** (`androidx.profileinstaller`) and **zero** bundled native binaries.

## 🛡️ Zero Invasive Permissions & Zero Telemetry

**NewNet does not ask for sensitive Android permissions, does not collect telemetry, and does not require root, ADB, Shizuku, or a local VPN.**

Everything is **100% open source** under GPL-3.0 — you are encouraged to inspect the code, manifest, dependencies, and network config yourself:

| What to Verify | Where in the Repository |
|---|---|
| Exact permissions declared | [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml) |
| HTTPS-only enforcement (`cleartextTrafficPermitted="false"`) | [`app/src/main/res/xml/network_security_config.xml`](app/src/main/res/xml/network_security_config.xml) |
| Every third-party dependency (zero ad/analytics SDKs) | [`gradle/libs.versions.toml`](gradle/libs.versions.toml) |
| Disabled cloud/device backups (`allowBackup="false"`) | [`app/src/main/res/xml/data_extraction_rules.xml`](app/src/main/res/xml/data_extraction_rules.xml) |
| Full permission & outbound endpoint breakdown | [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md) · [`SECURITY.md`](SECURITY.md) |

### Permissions **Not** Requested
- No **Location / GPS** (and no `ACCESS_WIFI_STATE` or `CHANGE_WIFI_MULTICAST_STATE`)
- No **Storage / Media / All Files Access**
- No **Notification Access** or **Accessibility Service**
- No **VPN (`BIND_VPN_SERVICE`)** or **Modify System Settings (`WRITE_SETTINGS`)**
- No **Camera, Microphone, Contacts, Phone State, or Call Logs**
- No **Package Visibility (`QUERY_ALL_PACKAGES`)** or **Usage Stats (`PACKAGE_USAGE_STATS`)**
- No **Root**, **Shizuku**, or **ADB** privileges

### Only Baseline Permissions Used
| Permission | Why It Exists |
|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Running speed tests, DNS lookups, diagnostics, and reading local link metadata — only when you use those features. |
| `POST_NOTIFICATIONS` *(optional)* | Showing the optional Live Speed notification, Keep Awake countdown, and update alerts. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | Keeping the user-enabled Live Speed monitor or widget-triggered speed test alive reliably. |
| `WAKE_LOCK` | Keeping the screen awake only while **Keep Awake** is turned on. |
| `RECEIVE_BOOT_COMPLETED` | Restoring user-enabled preferences after reboot or app update. |
| `REQUEST_INSTALL_PACKAGES` *(`github` flavor only)* | Launching Android's installer when you choose to install an update from GitHub Releases. **Omitted completely in the `standard` flavor.** |

### Privacy Commitments
- **Zero ads, zero analytics, zero crash-reporting trackers, and zero developer servers.**
- **Every outbound connection uses HTTPS** — cleartext HTTP is blocked at the Android network-security config level.
- **No background network polling** — speed tests, IP trace, captive-portal checks, DNS queries, and diagnostic tools run strictly on demand.
- **Local-only preferences & history** via Jetpack DataStore, with backups disabled.

## 🚀 Installation

### Requirements
- Android 8.0 (API 26) or higher

### Distribution Flavors
- **`github`** *(default)* — Includes the optional built-in GitHub Releases updater (`REQUEST_INSTALL_PACKAGES`).
- **`standard`** — Omits `REQUEST_INSTALL_PACKAGES` completely and opens GitHub Releases in your browser (recommended if you use [Obtainium](https://github.com/ImranR98/Obtainium) or want the absolute smallest permission footprint).

### Download
- **GitHub Releases**: Grab the latest `github` or `standard` APK from the **[Releases](https://github.com/sfdcnaveen/NewNet-Android/releases/latest)** page.
- **Obtainium**: Track `https://github.com/sfdcnaveen/NewNet-Android` for automatic update checks without extra app permissions.

### Verify the APK
Every tagged release ships signed APKs (`NewNet-Android-<tag>-github.apk` and `NewNet-Android-<tag>-standard.apk`) alongside `SHA256SUMS.txt`.

Official signing certificate (SHA-256):

```text
30:2D:12:38:10:D0:C9:7B:81:22:C8:0D:34:D2:32:DB:60:3E:2E:31:70:62:2B:0E:3F:28:4A:79:90:8F:32:79
```

Verify a downloaded APK with:

```bash
sha256sum -c SHA256SUMS.txt
apksigner verify --print-certs NewNet-Android-<tag>-github.apk
```

On Android, you can verify signing certificates with [AppVerifier](https://github.com/soupslurpr/AppVerifier).

### Build from Source

Requires **JDK 21** and the **Android SDK** (`compileSdk 36`).

```bash
git clone https://github.com/sfdcnaveen/NewNet-Android.git
cd NewNet-Android

# Run whitespace, string parity, file-size checks, unit tests, and debug builds
./scripts/verify.sh

# Build release APKs (both flavors)
./gradlew assembleGithubRelease assembleStandardRelease
```

## 🏗️ Architecture

- **Language & UI**: Kotlin, Jetpack Compose, Material 3 Expressive (`material3:1.5.0-alpha18`)
- **Architecture**: MVVM with `ViewModel`, `StateFlow`, and unidirectional data flow
- **Persistence**: Jetpack DataStore Preferences (no Room database required)
- **Networking**: OkHttp (HTTPS-only), pure-JVM `SSLSocket`, and explicit `ProcessBuilder` for system `ping`/`ping6`
- **Background & Startup**: WorkManager (optional update checks), `androidx.profileinstaller` Baseline Profile
- **Build**: Gradle Kotlin DSL with version catalogs, `github` & `standard` flavors
- **Min SDK**: 26 (Android 8.0) · **Target / Compile SDK**: 36

### Project Structure
```text
app/src/main/java/com/newnet/android/
├── core/
│   ├── navigation/       # Tab visibility & ToolbarScrollVisibility state machine
│   ├── network/          # Pure Kotlin models, formatters, DNS, Ping/Trace, TLS, RDAP & Subnet Calc
│   └── update/           # Release version parsing and host validation
├── data/
│   ├── local/            # DataStore settings & bounded local histories
│   └── network/          # Speed test, ConnectionInfo, DNS, Ping/Trace, TLS, HTTPS probe, RDAP clients
├── service/              # Live speed/test service, Keep Awake QS tile, WorkManager, boot receiver
├── ui/
│   ├── components/       # Shared UI components
│   ├── dns/              # DNS tab (Benchmark, Lookup, Hijack Check)
│   ├── navigation/       # NavHost shell & floating bottom toolbar
│   ├── network/          # Network tab (Speed Test, Utilities, Connection card)
│   ├── settings/         # Minimal Settings screen
│   ├── theme/            # Material 3 Expressive theme, typography & reduced motion
│   ├── tools/            # Tools tab (Probe, TLS & Web, Lookup)
│   └── update/           # Update dialog & ViewModel
└── widget/               # Home screen widgets (Internet Speed, Connection, Keep Awake)
```

Contributors and coding agents: see [AGENTS.md](AGENTS.md) and [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md) for conventions.

## 🤝 Contributing

Bug reports, ideas, and pull requests are welcome! Check [CONTRIBUTING.md](CONTRIBUTING.md) for setup and PR guidelines.

- **Issues**: [GitHub Issues](https://github.com/sfdcnaveen/NewNet-Android/issues)
- **Companion macOS App**: [sfdcnaveen/NewNet](https://github.com/sfdcnaveen/NewNet)

## 📄 License

Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE) for details.
