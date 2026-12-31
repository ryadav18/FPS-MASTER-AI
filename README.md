# FPS MASTER AI (v2.0.0)

**Universal Android Gaming Optimization & System Gaming Mode Control Center**  
Native Android application built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Android 12+ SplashScreen**, **Room v2 (with non-destructive migration)**, **DataStore**, **Android Keystore AES-256-GCM**, and **Shizuku API 13.1.5**.

Target games: **BGMI** (`com.pubg.imobile`) and **BGMI AIR** (`com.krafton.bgmilite`), plus any installed game discovered via `PackageManager`.  
Platform: **Android 12 (API 31) – Android 17 (API 37)** (`compileSdk/targetSdk 36`), tested target configuration: **Realme P4 Power 5G / ColorOS 17**.

## Core Modules (All Functional — Zero Fake Metrics)
1. **Home Command Dashboard** — 3 live circular speedometer gauges (CPU / GPU / FPS), Section 17 Primary Control Status pill, Auto Gaming Mode switch, and a 3-column icon grid covering all control modules.
2. **System Gaming Mode** — Session timer, profile switching, brightness/refresh/DND controls, OEM coexistence options, and safe background app guidance.
3. **Performance Monitor** — Three large animated circular speedometer gauges (Cyan/Green/Yellow/Red dynamic bands), Current/Average/Min/Max FPS stats, sampling interval readout, RAM & thermal trend sparklines.
4. **CPU Control** — Architecture, core count, ABIs, read-only live frequencies/available steps, load gauge, and safe OS-level Game Mode profile switches.
5. **GPU Information** — Genuine headless `EGL10`/`GLES20` renderer, vendor, driver, OpenGL ES version, Vulkan feature flag, read-only sysfs clocks/utilization.
6. **Display & Refresh Rate** — Active mode, resolution, HDR/Wide-color flags, and reversible `peak_refresh_rate` requests.
7. **Touch & Input** — `ViewConfiguration` touch slop/long-press/double-tap timings, multi-touch feature flags, interactive local tap-interval visualizer pad (no macros/aim/recoil).
8. **Network Monitor** — Real `ConnectivityManager` transport, link bandwidth, Wi-Fi RSSI/speed, and multi-probe TCP RTT/jitter/packet-loss tester.
9. **Temperature Monitor** — Battery temp/voltage/charging, `PowerManager` thermal status & headroom (plus Android 15+ `cmd thermalservice headroom`), and named `thermalservice` zones.
10. **GFX Optimization Center** — Separate BGMI & BGMI AIR panels with Current vs Recommended values, working OS refresh-rate & per-app `cmd game` render downscale controls (+ Reset), and honest *Game-Side Only* in-game checklists.
11. **Profile Manager** — 5 reversible profiles (`Balanced`, `Performance`, `High Performance`, `Battery Saver`, `Custom`), Defaults reset, mutex-guarded idempotent apply, and Room **Profile History**.
12. **Floating Gaming Overlay** — Compact vertical glass edge pill (left/right snap, drag to reposition) expanding into **3 live circular speedometers (CPU/GPU/FPS)**, Temp/RAM/Rate/Time strip, and **8 working quick action icons** (Mode, Profile, Brightness, Hz, DND, Ping, Screenshot, Dashboard).
13. **AI Performance Advisor** — Offline telemetry analyzer + optional **Gemini / OpenAI / Groq** cloud API (just pick provider & paste API key — no backend URL required), encrypted via Android Keystore, anti-cheat refusal guardrails.
14. **Primary Default Gaming Control Center (Section 17)** — Dynamic 4-state status (`PRIMARY GAMING CONTROL ACTIVE`, `PRIMARY CONTROL CONFIGURED`, `COMPATIBILITY LIMITED`, `SYSTEM DEFAULT REPLACEMENT NOT SUPPORTED`), OEM gaming service detection, coexistence settings, and Android Default Apps shortcut.
15. **Shizuku Control Center & System Operations Log** — Allowlisted AIDL `UserService` (UID 2000 ADB shell), revocation detection, full audit log with timestamp, category, permission status, previous/new value, and error info.
16. **Permission Setup Wizard** — Step-by-step transparent review with *Why*, *What app accesses*, *What happens if denied*, *Grant*, and *Revoke* instructions.

## Build & Test
```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease --no-daemon
```
- **Debug APK:** `app/build/outputs/apk/debug/app-debug.apk`
- **Release APK (R8-shrunk):** `app/build/outputs/apk/release/app-release-unsigned.apk`
