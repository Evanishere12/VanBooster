# VanBooster

Native Android gaming companion built with Kotlin and Jetpack Compose.

## Implemented in this development build

- Dark glass-inspired dashboard and bottom navigation.
- Live RAM usage, storage usage, battery percentage/charging state, device model, Android version, and Android thermal status.
- Five-second monitoring refresh with a pause toggle.
- User-managed game library populated from launcher activities exposed by Android.
- Local persistence of selected app package names.
- Launch selected apps from the library and dashboard.
- Gaming session timer with start/pause.

## In progress / not yet available

- Shizuku user-service integration and privileged operations.
- FPS and numeric CPU/GPU temperature/clock telemetry.
- Ping history and network speed testing.
- DND, notification filtering, screen recording shortcuts, per-game system profiles, automatic game detection, and background process controls.
- Signed release APK and AAB distribution.

Features are not represented as operational until implemented and tested. Android restricts process control, global settings, package visibility, thermal sensor access, and per-app monitoring. OEM behavior varies. Shizuku does not bypass Android security boundaries.

## Build

Requirements: JDK 17, Android SDK Platform 35, Gradle 8.9.

```bash
gradle --no-daemon :app:assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## CI

GitHub Actions builds a debug APK on pushes, pull requests, and manual dispatch. Download the artifact from the successful run under **Actions → Android CI**.

## Privacy

The current app does not request broad package visibility, usage access, notification access, accessibility access, or Shizuku privileges. App selections are stored in local app preferences.

## License

No license has been selected. Until one is added, all rights are reserved by default.
