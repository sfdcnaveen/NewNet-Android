# Contributing to NewNet for Android

Thanks for helping improve NewNet! All contributions are licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE).

## Prerequisites

- **JDK 21** (Temurin LTS recommended)
- **Android SDK** (`compileSdk 36`, `ANDROID_HOME` set)
- No Android Studio required — everything builds cleanly with `./gradlew`

## Development Workflow

1. Fork the repository and create a branch from `main` (e.g., `feat/my-change` or `fix/my-bug`).
2. Keep changes focused and minimal. Do not add analytics, ads, telemetry, or unnecessary third-party libraries.
3. Keep pure business logic inside `app/src/main/java/com/newnet/android/core/` so it stays unit-testable with JUnit without Android framework APIs.
4. Keep Kotlin files under **800 lines** — split large screens into focused sibling files when they grow.
5. Put new UI text in `app/src/main/res/values/strings.xml` so translations stay easy to contribute (`scripts/check_strings.py` verifies parity across any `values-*/strings.xml` locales).
6. Follow the conventions in [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md) for any UI changes.
7. Run the local verification script before opening a PR:

```bash
chmod +x scripts/verify.sh
./scripts/verify.sh
```

## Distribution Flavors

- **`github`** (default) — includes `REQUEST_INSTALL_PACKAGES` for the optional built-in GitHub Releases updater.
- **`standard`** — omits `REQUEST_INSTALL_PACKAGES` and opens GitHub Releases in the browser (ideal for Obtainium / store-style distribution).

When changing permissions, manifests, or update logic, verify **both** flavors compile and test cleanly.

## Pull Requests

- Keep PR titles concise and clear.
- Include screenshots for visible UI changes (Light & Dark mode preferred).
- Never commit secrets, keystores, API keys, or local build artifacts.
