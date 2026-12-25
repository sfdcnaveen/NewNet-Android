# Security Policy

## Supported Versions

Only the latest release on `main` receives security fixes and updates.

## Reporting a Vulnerability

If you discover a security issue in NewNet for Android, please **do not** open a public GitHub issue. Report it privately by emailing:

- **Email:** `naveenkumarpasupuleti@duck.com` (subject: `NewNet-Android Security Report`)

Please include:
- A clear description of the issue and its potential impact
- Steps to reproduce or a minimal proof of concept
- App version, distribution flavor (`github` or `standard`), and Android version

You can expect an acknowledgment as soon as possible and coordinated disclosure once a fix is ready.

## Security Guarantees

- **HTTPS only** for built-in outbound requests (`cleartextTrafficPermitted="false"`).
- **No cloud or device-transfer backups** (`android:allowBackup="false"`, all domains excluded in `data_extraction_rules.xml`).
- **Minimal permissions:** no Storage access, no Notification Access, no Accessibility Service, no `WRITE_SETTINGS`, no location/camera/microphone/contacts.
- **Zero bundled native download/P2P binaries:** `yt-dlp`, `FFmpeg`, and `libtorrent4j` were completely removed.
- **Optional self-updater isolation:** `REQUEST_INSTALL_PACKAGES` exists **only** in the `github` flavor; the `standard` flavor omits it entirely.
- **Trusted update checks:** in-app update downloads validate GitHub Release HTTPS hosts and enforce a safe size cap before launching Android's installer.
