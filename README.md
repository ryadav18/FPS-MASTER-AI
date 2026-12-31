# FPS MASTER AI

**Universal Android Gaming Optimization & Graphics Control System**  
Native Android companion app built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, **DataStore**, **Android Keystore**, and **Shizuku API 13.1.5**.

Target games: **BGMI** (`com.pubg.imobile`) and **BGMI AIR** (`com.krafton.bgmilite`), plus any installed game discovered via `PackageManager`.  
Primary target profile: **Realme P4 Power 5G** (MediaTek Dimensity 7400 Ultra, 144Hz AMOLED, Android 17 / ColorOS 17) — compatible with Android 8.0 (API 26) through Android 17 (API 37).

## Design Principles
- **Zero Fake Metrics**: Unavailable CPU, GPU, SoC temp, or FPS metrics explicitly display `Not Available`.
- **Zero Cheating / File Tampering**: Does not modify game files, inject code, bypass anti-cheat, or offer aim/recoil/ESP hacks.
- **Reversible Safety First**: Every system setting reads the original value, persists a Room snapshot, applies, verifies read-back, and restores on session exit.
- **Transparent Privileges**: Shizuku runs an allowlisted AIDL `UserService` (UID 2000 ADB shell, **not root**). No Accessibility Service, Device Admin, or broad storage access.

## Key Modules
1. **Home Command Dashboard** — Live telemetry hero card, Auto Gaming Mode toggle, and a 3×3 icon feature grid.
2. **My Games** — Dynamic installed package discovery, BGMI / BGMI AIR verification, per-game profile, overlay docking, and session history.
3. **Performance Center** — Real-time Canvas sparkline graphs for FPS, CPU, RAM, battery/device thermals, refresh rate, and resolution.
4. **Optimization Engine** — Performance, Balanced, Battery Saver, and Custom reversible profiles (`peak_refresh_rate`, `cmd game mode`, UI animation scales, brightness/timeout, DND).
5. **GFX Configuration Center** — Separate recommendation checklists for BGMI and BGMI AIR with manual in-game apply steps.
6. **Shizuku Control Center** — Official Shizuku v13 status, authorization, reconnect, capability matrix, audit log, and troubleshooting.
7. **Floating Gaming Panel** — Collapsible edge-mounted transparent glass overlay with spring animation, live telemetry, profile switcher, DND, screenshot, and screen-recorder shortcuts.
8. **AI Gaming Assistant** — Offline statistical bottleneck/thermal/FPS analyzer + optional Gemini/OpenAI-compatible cloud API using Android Keystore AES-256-GCM vault (supports English & Hinglish).
9. **Permission Management Center** — Step-by-step transparent onboarding and live status/grant/revoke cards for all 9 permissions.
10. **Settings & Restore Center** — ColorOS 17 OEM game service transparency note, pending snapshot inspector, one-tap restore, and SAF JSON profile backup/import.

## Build Instructions
```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build installable Debug APK
./gradlew assembleDebug

# Build minified Release APK (provide optional keystore env vars to sign)
export FPSMASTER_KEYSTORE_PATH=/path/to/release.jks
export FPSMASTER_KEYSTORE_PASSWORD=***
export FPSMASTER_KEY_ALIAS=fpsmaster
export FPSMASTER_KEY_PASSWORD=***
./gradlew assembleRelease
```

## Documentation
- [Permission Documentation](docs/PERMISSIONS.md)
- [Shizuku Setup Guide](docs/SHIZUKU_SETUP.md)
- [Troubleshooting Guide](docs/TROUBLESHOOTING.md)
- [Feature Verification Report](docs/FEATURE_VERIFICATION_REPORT.md)
