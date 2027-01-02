# VanBooster

A native Android gaming companion built with Kotlin, Jetpack Compose, and Material 3. VanBooster combines a live device dashboard, a user-managed game library, optional Shizuku-backed Android controls, and screen recording in a dark liquid-glass-inspired interface.

> **Honest capability reporting:** Android and OEMs do not expose every gaming metric or control. VanBooster probes supported interfaces and disables unavailable controls instead of displaying fabricated values. A successful build does not guarantee that a vendor-specific sensor or shell command is available on every phone.

## Included

### Dashboard and game library
- Live device overview: RAM, storage, battery level/charging, thermal status, device model, and Android version.
- Five-second device refresh with a pause option.
- Searchable launcher-app library, selected-game management, and one-tap launch.
- Optional foreground-game detection through Android Usage Access. This permission is granted by the user in Android settings; detection is best-effort.
- Gaming session timer with start/pause/reset and locally stored session history (up to 30 records).

### Monitoring and diagnostics
- System-wide CPU activity where `/proc/stat` is readable. This is not per-game CPU usage.
- Network transport and Android-validated connectivity status.
- Optional TCP connection-latency estimate to Cloudflare `1.1.1.1:443`. It is not ICMP ping, throughput, or game-server latency.
- Current display refresh rate and display modes reported by Android.
- Short, cancellable local SHA-256 CPU workload benchmark. Its result is not a standardized gaming score or FPS estimate.
- Shizuku runtime diagnostics, including service state and backend UID classification.

### Screen recording
- Android MediaProjection capture with explicit Android user consent for each recording session.
- Foreground-service recording to MP4 in the app-specific Movies folder.
- Saved recording list with file size, in-app playback, sharing through Android's share sheet, and deletion.
- Recording state and service status are reflected in the UI. Android may stop capture when the system revokes projection or the process is interrupted.

### Optional controls
- Per-game Android Game Mode requests (standard, performance, battery) through Shizuku on Android 12+ where the device supports the command.
- Optional Do Not Disturb control after the user grants Android notification-policy access.
- Shizuku-backed display-mode, resolution, and density commands are gated by runtime capability probes and permission state. The device or OEM may still reject a command; use the corresponding reset controls to restore defaults.
- Explicit app stop action where the Shizuku shell backend permits it. This is not a RAM cleaner.

## Capability-aware telemetry

The Monitor and Settings screens probe the active selected game's available telemetry sources through the Shizuku UserService.

| Metric | Reporting behavior |
| --- | --- |
| FPS / frame time | Derived approximately from SurfaceFlinger presentation timestamps when an identifiable game layer is readable. Not an engine-provided FPS counter. |
| GPU utilization | System-wide vendor GPU node when readable; not per-game utilization. |
| GPU temperature | Only reported when a readable thermal zone explicitly identifies itself as GPU. |
| Per-game CPU | Best-effort instantaneous row from Android `dumpsys cpuinfo`; not a continuous per-process profiler. |
| Per-game GPU | Unavailable through a generic Android API; remains disabled rather than inferred from system GPU load. |

A probe reporting that a source exists does not guarantee stable readings on every OS/OEM build. Values remain unavailable when a source cannot be read or parsed. SurfaceFlinger timestamp interpretation and sensor scaling can vary by device and require real-device validation.

## Requirements and build

- JDK 17
- Android SDK Platform 35
- Gradle 8.9
- Android device with a supported Android version
- Shizuku is optional; advanced shell-backed features require the Shizuku service and VanBooster permission.

Build a debug APK:

```bash
gradle --no-daemon :app:assembleDebug
```

Output:

```
app/build/outputs/apk/debug/app-debug.apk
```

## Continuous integration

GitHub Actions runs the Android debug build on repository pushes, pull requests, and manual dispatch. After a successful run, open **Actions → Android CI** and download the uploaded debug APK artifact.

## Privacy and permissions

- Usage Access is optional and used for best-effort foreground-game detection.
- Notification-policy access is optional and used only for the Do Not Disturb control.
- Shizuku permission is requested only after the user selects the permission action.
- Screen recording requires Android's MediaProjection consent flow each time.
- Game selections, session history, and recordings are stored locally in app-specific storage.
- Internet access is used by the optional TCP connection-latency estimate.
- VanBooster does not request notification-listener or accessibility access.

## Technical boundaries

Shizuku is not root and does not bypass Android security boundaries. ADB-shell and root-backed Shizuku sessions have different privileges. Android version, OEM firmware, permission state, and vendor sensor exposure determine which advanced features can work. Direct CPU/GPU frequency or voltage tuning is not included. A feature shown as unavailable is intentionally disabled.

## Dependencies and attribution

- AndroidX, Jetpack Compose, and Material 3.
- Shizuku API and provider by RikkaApps, version 13.1.5: [Shizuku API developer guide](https://github.com/RikkaApps/Shizuku-API).

## License

No license has been selected. Until one is added, all rights are reserved by default.
