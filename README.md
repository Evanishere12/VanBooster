# VanBooster

Native Android gaming companion built with Kotlin and Jetpack Compose.

## Implemented in this development build (v0.3.5)

- Refined liquid-glass-inspired dark dashboard and bottom navigation, with translucent layered panels, cyan/violet edge highlights, and gradient lighting. Effects are Compose-drawn for lightweight rendering; they do not use expensive real-time backdrop blur or optical refraction.
- Live RAM usage, best-effort total CPU activity from `/proc/stat` when readable, storage usage, battery percentage/charging state, battery sensor temperature when exposed, device model, Android version, and Android thermal status.
- Five-second monitoring refresh with a pause toggle.
- User-consented screen recording through Android MediaProjection and a foreground service. Silent MP4 recordings are saved in the app-specific Movies folder; Android requires user approval for each capture session.
- Short, cancellable on-device CPU benchmark using a SHA-256 workload. The displayed operations-per-second value is a local comparative estimate, not a standardized benchmark or game-FPS prediction.
- Active network transport and Android-validated internet connectivity status (not a ping or speed test).
- Android system Battery Saver status shown in the monitor; this is read-only and VanBooster does not toggle the device setting.
- Current default display refresh rate plus supported display modes and refresh-rate options reported by Android. This is read-only; VanBooster does not claim to force display modes.
- Searchable, user-managed game library populated from launcher activities exposed by Android.
- Optional foreground-game detection using Android Usage Access; the user must explicitly enable this special access in system settings. Detection is best-effort and only labels apps the user selected.
- Local persistence of selected app package names.
- Launch selected apps from the library and dashboard.
- Gaming session timer with start, pause, reset, and persisted elapsed time.
- Local gaming-session history (up to 30 records), including session label, duration, and end time; history can be cleared from the dashboard and the list updates immediately.
- Per-game Android Game Mode requests (standard, performance, battery) through the Shizuku UserService on Android 12+; profile controls are disabled until Android 12+, a running Shizuku service, and granted permission are detected. OEM support and shell permission still vary by device.
- Centralized runtime capability checks for Android Game Mode, Usage Access, and Do Not Disturb. The UI gates actions on current permission/service state and explains the remaining OEM/device limitations.
- Capability-aware UI: unsupported or not-yet-implemented advanced features are visibly greyed out with a specific requirement or limitation, rather than appearing actionable.
- Shizuku service detection, ADB-shell/root backend identification, an explicit permission-request flow with a live permission-result listener, and a read-only UserService diagnostic that reports its runtime UID/PID.
- Optional Do Not Disturb control after the user explicitly grants Android notification-policy access.

## Greyed-out / not yet available features

The Settings screen lists unavailable advanced features and disables them until a real implementation and its requirements are present. Screen recording is available from the Monitor tab and requires Android capture consent. These currently include FPS/frame-time telemetry, GPU metrics, refresh-rate forcing, resolution/DPI controls, process management, and per-game CPU/GPU tuning. CPU-only benchmarking is now implemented; GPU benchmarking is not. The Monitor screen now lists the display modes and refresh rates exposed by Android, alongside the current refresh rate. This is detection only; display-mode switching is still unavailable. Thermal status readings remain available where Android exposes them.

## In progress / not yet available

- Broad privileged system tuning beyond Android Game Mode. The Shizuku UserService only exposes validated Game Mode values and diagnostic information; it does not execute arbitrary user-provided commands.
- FPS and numeric CPU/GPU temperature/clock telemetry. The CPU benchmark is a separate short workload and does not provide live CPU telemetry. The CPU activity figure is system-wide and is not a per-game metric.
- Approximate TCP connection latency measurement to Cloudflare 1.1.1.1:443 while the Monitor screen is active. This is not ICMP ping or game-server latency; results depend on network routing and radio conditions.
- ICMP ping history and throughput testing are not included.
- Notification filtering beyond Android's system-wide Do Not Disturb mode, screen recording shortcuts, actual per-game system tuning, and background process controls.
- Signed release APK and AAB distribution.

Features are not represented as operational until implemented and tested. The Game Mode command now drains its output asynchronously while enforcing its timeout, preventing a full output pipe from blocking the UserService. A greyed-out item is intentionally non-interactive; it is not a promise that the feature can be enabled on every Android device. Android restricts process control, global settings, package visibility, thermal sensor access, and per-app monitoring. OEM behavior varies. Shizuku does not bypass Android security boundaries; ADB-backed and root-backed sessions have different privileges.

## Build

Requirements: JDK 17, Android SDK Platform 35, Gradle 8.9.

```bash
gradle --no-daemon :app:assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## CI

GitHub Actions builds a debug APK on pushes, pull requests, and manual dispatch. Download the artifact from the successful run under **Actions → Android CI**.

## Privacy

The app requests internet access only for the optional TCP connection-latency estimate; it does not request notification-listener access or accessibility access. Usage Access and notification-policy access are opt-in special permissions opened through Android settings. App selections are stored in local app preferences. Shizuku permission is requested only after the user presses the explicit request button.

## Dependencies and attribution

- AndroidX / Jetpack Compose and Material icons.
- Shizuku API and provider by RikkaApps, version 13.1.5. See the [official Shizuku API developer guide](https://github.com/RikkaApps/Shizuku-API).

## License

No license has been selected. Until one is added, all rights are reserved by default.
