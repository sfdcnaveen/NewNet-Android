# NewNet-Android Design System

How NewNet for Android applies **Material 3 Expressive** in Jetpack Compose. Code under `app/src/main/java/com/newnet/android/ui/theme/` is the source of truth.

## Theme & Color

- **Theme entry point:** `NewNetTheme` in `ui/theme/Theme.kt`
- **Material 3 Expressive:** `MaterialExpressiveTheme` with `MotionScheme.expressive()` (switches to `MotionScheme.standard()` when system reduced motion is enabled)
- **Color modes:** System / Light / Dark + Android 12+ Dynamic Color (`dynamicDarkColorScheme` / `dynamicLightColorScheme`)
- **Surface roles:** Use `MaterialTheme.colorScheme.*` roles (`surface`, `surfaceContainerLow`, `surfaceContainerHigh`, `primaryContainer`, `onSurfaceVariant`, `error`) — avoid hardcoded hex colors in feature screens.
- **System bars:** Edge-to-edge enabled in `MainActivity.kt` with light/dark icon contrast always matching the in-app theme (even when overriding the OS theme).

## Typography & Shapes

- **Typography:** Defined in `ui/theme/Type.kt`; always use `MaterialTheme.typography.*` so user font scaling works seamlessly.
- **Corner radii:**
  - Primary cards (`ElevatedCard` / `Surface`): `24.dp`–`28.dp`
  - Dialogs & bottom sheets: `28.dp`
  - Inner inputs / template tiles / preview badges: `12.dp`–`18.dp`
  - Floating pills & nav items: `CircleShape` / `50%`
- **Progress indicators:** Prefer Material 3 Expressive `LinearWavyProgressIndicator`, `CircularWavyProgressIndicator`, and `LoadingIndicator`.
- **Button groups:** Use `ButtonGroupDefaults` + `ToggleButton` for connected segmented choices.

## Motion & Reduced Motion

- Respect `LocalReducedMotion` (read from `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` in `ui/theme/Motion.kt`).
- When reduced motion is active, swap `AnimatedVisibility` transitions to `EnterTransition.None` / `ExitTransition.None` and keep the floating bottom toolbar always visible.

### Floating Bottom Toolbar Scroll Behavior (Regression Rule)

- **Do NOT attach `FloatingToolbarDefaults.exitAlwaysScrollBehavior` alongside `TopAppBarDefaults.exitUntilCollapsedScrollBehavior`.** On short screens or after tab switches, `exitAlwaysScrollBehavior` can leave the bottom toolbar stuck partially off-screen because it misses upward deltas consumed by the top bar and does not reset on route change.
- Always drive the floating bottom toolbar's show/hide state through `ToolbarScrollVisibility` (`core/navigation/ToolbarScrollVisibility.kt`) inside an `onPreScroll` `NestedScrollConnection` (observing raw `NestedScrollSource.UserInput`), animate strictly with `AnimatedVisibility`, and call `reset()` on every route change / tab switch.
- Any change to toolbar scroll behavior must keep `ToolbarScrollVisibilityTest` green and be checked on both short (`Network`) and long scrolling screens whenever multiple tabs are present.

## Accessibility Baselines

- Minimum touch target size: **48dp × 48dp** on every interactive control.
- Never convey status by color alone — always pair color with an icon state, content description, or concise text label.
- Mark section headings with `semantics { heading() }` (handled by `SectionHeader` in `ui/components/CommonComponents.kt`).
## Product UI Rules

- **Minimal Settings:** No explanatory paragraphs, marketing copy, or filler helper text. Keep titles, labels, and status text concise; show errors only when an error actually occurs.
- **Hide saved identifiers:** Never leave raw secrets, keys, or tokens visible on Settings screens once saved.
- **Friendly offline errors:** Always guard network actions with `NetworkConnectivityMonitor` (disable start actions with `"No internet"` when offline) and pass every network exception through `FriendlyNetworkError` so raw hostnames never leak to the UI.
