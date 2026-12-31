# Shizuku Setup Guide (Android 11–17 / ColorOS 17 / Realme P4 Power 5G)

FPS MASTER AI integrates the **official Shizuku API 13.1.5** using the documented AIDL `UserService` pattern (`ShellUserService`).

> **Important:** Shizuku provides **ADB shell privileges (UID 2000)** on non-rooted phones. It is **NOT root**, does not void warranty, and cannot overclock CPU/GPU or modify protected BGMI/BGMI AIR files.

## Method 1: Wireless Debugging (No PC Required — Android 11+)
1. Install the official **Shizuku** app from Google Play or `https://shizuku.rikka.app/download/`.
2. Enable **Developer Options**:  
   *Settings → About device → Version → Tap Build number 7 times.*
3. On **Realme / ColorOS 17**, open *Settings → Additional settings → Developer options*:
   - Enable **Wireless debugging**.
   - **ColorOS Tip:** Turn ON **Disable permission monitoring** (near bottom of Developer Options) if Shizuku fails to execute `settings put` or resets pairing.
4. Open **Shizuku** → tap **Pairing** → enter the 6-digit pairing code from Wireless Debugging notification.
5. Tap **Start** in Shizuku. Wait until it says *"Shizuku is running"*.
6. Open **FPS MASTER AI** → **Shizuku Control Center** → tap **Authorize** → **Allow all the time**.
7. Confirm status turns **Connected & Ready** and identity shows **UID 2000 (ADB Shell · Not Root)**.

## Method 2: USB ADB (PC)
```bash
adb shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh
```
*(After every reboot on non-root phones, Shizuku must be restarted via Wireless Debugging or ADB.)*

## Security Guardrails Built into `ShellUserService`
FPS MASTER AI enforces `ShellCommandValidator` **inside both the app and the Shizuku UserService process**:
- Rejects all shell metacharacters (`;`, `|`, `&`, `` ` ``, `$(`, newlines).
- Blocks `rm`, `pm disable-user`, `am force-stop`, `sh -c`, and access to `/sdcard/Android/data/...`.
- Only permits:
  - `id`
  - `settings get|put|delete` on allowlisted `system`/`global` keys (`peak_refresh_rate`, `min_refresh_rate`, `screen_brightness_mode`, `screen_brightness`, `screen_off_timeout`, `haptic_feedback_enabled`, `window_animation_scale`, `transition_animation_scale`, `animator_duration_scale`, `zen_mode`)
  - `settings get secure refresh_rate_mode` (read-only)
  - `cmd game mode|reset <pkg>`
  - `dumpsys thermalservice|display|game|gfxinfo|SurfaceFlinger --list|--latency`
  - `cat` on allowlisted read-only `/proc/stat`, CPU freq, GPU freq/busy, and thermal zone nodes
  - `mkdir -p /sdcard/Pictures/FPSMasterAI` and `screencap -p /sdcard/Pictures/FPSMasterAI/fpsmaster_*.png`
