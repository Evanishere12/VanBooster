# VanBooster

VanBooster is an Android gaming companion and device-monitoring app built with Kotlin and Jetpack Compose. Its interface uses a dark Liquid Glass visual language with frosted surfaces, restrained cyan accents, clear status indicators, and accessible controls.

> **Development status:** Initial project scaffold. Features are being added incrementally and will be marked available only after their Android capability and runtime behavior are implemented and tested.

## Project goals

- Native Android app using Kotlin and Jetpack Compose.
- Modular MVVM structure with clear separation between UI, domain logic, and platform integrations.
- Gaming dashboard, game library, per-game profiles, session tools, and device/network monitoring.
- Shizuku integration for explicitly supported privileged operations, with permission checks and graceful fallback.
- Honest capability reporting: standard Android APIs, Shizuku-authorized operations, OEM-dependent behavior, and unsupported operations are distinguished.
- GitHub Actions builds and publishes APK artifacts for testing.

## Build

The project uses Gradle Kotlin DSL. A GitHub Actions workflow is provided to compile the Android app in CI. Open the repository in Android Studio for local development, or run the workflow from the **Actions** tab to obtain a build artifact.

## Safety and platform limitations

VanBooster does not promise universal FPS gains or unrestricted system access. Android version, device manufacturer, game behavior, and granted permissions affect which operations are available. Shizuku does not bypass Android security boundaries or guarantee that every shell/API operation is permitted. Potentially disruptive actions must explain their effect and require user confirmation.

## Open-source assets

UI dependencies and icon sets will be selected for Android compatibility and license clarity. Imported assets must retain required notices and be documented in the repository's dependency and attribution notes. No remote image or icon hosting is required at runtime.

## License

No project license has been selected yet. Until a license is added, the default copyright rules apply to this repository.
