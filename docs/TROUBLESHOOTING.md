# Troubleshooting Guide — FPS MASTER AI

## 1. Live FPS shows `Not Available`
- Confirm Shizuku is **Connected & Ready** in Shizuku Control Center.
- Live FPS is measured ONLY when a game session is active (launched from **My Games** or detected by **Auto Gaming Mode**).
- Some Unreal/Vulkan games bypass Android's `gfxinfo framestats` pipeline. FPS MASTER AI falls back to `dumpsys SurfaceFlinger --latency <layer>`, and if the ROM restricts layer timings, it honestly displays `Not Available` rather than fabricating FPS.

## 2. CPU Usage or GPU Usage shows `Not Available`
- Android 8+ SELinux blocks `/proc/stat` for standard apps. Connect Shizuku to attempt reading it.
- Some MediaTek / Qualcomm vendor kernels on Android 16/17 deny GPU busy/clock sysfs nodes even to UID 2000 (shell). Battery temperature, RAM usage, display Hz, and Android thermal status always remain genuine.

## 3. Refresh Rate stays at 60Hz / 90Hz instead of 144Hz
- ColorOS manages per-app refresh rates and may override `settings put system peak_refresh_rate 144`.
- Check *ColorOS Settings → Display & Brightness → Screen refresh rate → High / 144Hz*.
- Even with a 144Hz screen, **BGMI / BGMI AIR** enforce their own internal FPS whitelist caps.

## 4. Shizuku disconnects or says `Permission Denied`
- Non-root Shizuku stops whenever you reboot the phone or disable Wireless Debugging.
- Re-start Shizuku via Wireless Debugging → return to FPS MASTER AI → tap **Reconnect**.
- If permanently denied, open **Shizuku → Authorized Applications → enable FPS MASTER AI**.
- On Realme/ColorOS 17, enable **Disable permission monitoring** in Developer Options if `settings put` returns permission errors.

## 5. Auto Gaming Mode stops detecting games in the background
- Verify **Usage Access** is granted in *Settings → Apps → Special App Access → Usage Access*.
- Enable optional **Battery Optimization Exemption** and allow Auto-launch / Background activity in ColorOS App Info.
- Note: Android has no public API to replace ColorOS Games Space or HyperBoost. Both may run alongside each other; you can disable overlapping OEM pop-ups inside ColorOS Games settings.

## 6. Floating Gaming Panel does not appear
- Grant **Display Over Other Apps** in *Settings → Special App Access*.
- Ensure **Notification Permission** is allowed (required for the overlay foreground service on Android 13+).

## 7. Temporary settings didn't revert after a crash or reboot
- Open **Settings & Safety → Restore & Safety Center** and tap **Restore All Temporary Settings Now**.
- After a reboot, `BootCompletedReceiver` automatically checks for pending snapshots and posts a reminder notification.

## 8. AI Cloud API fails
- Verify your endpoint starts with `https://` and matches the selected provider (Gemini vs OpenAI-compatible).
- Re-enter your API key in the AI Assistant Keystore dialog. If the network request fails, FPS MASTER AI automatically falls back to local offline telemetry analysis without logging your key.
