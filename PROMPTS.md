# Structured AI Agent Prompts

Copy and paste the prompt below into any AI coding assistant / IDE (**Antigravity**, **Cursor**, **Claude Code**, **Codex**, **Windsurf**, etc.) after cloning this repository and connecting your Android device with **USB Debugging** enabled.

---

## 1. Universal One-Shot Ad-Block Prompt (Any Phone, Any App)

> Replace `<APP_NAME_OR_PACKAGE>` with the app name or package ID (for example: `Diskwala` or `com.diskwalaapp`).

```markdown
You are operating in this repository workspace. Keep all temporary artifacts, APKs, logs, and tools inside this repository (under `.work/` and `.tools/`), and never expose personal data, device serials, or credentials.

Goal: Block all ads (banners, interstitials, rewarded, pre-roll, mid-video) in the Android app `<APP_NAME_OR_PACKAGE>` on my USB-connected Android device while keeping all app features and media streaming working smoothly.

Execute the `android-adblock` skill pipeline step by step:

1. **Toolchain & Device Connection**:
   - Ensure `adb` and `uv` are available (run `scripts/setup_tools.ps1` on Windows or `scripts/setup_tools.sh` on macOS/Linux if missing).
   - On Windows, keep `adb server nodaemon` running in the background if needed and verify my device is `device` (not `unauthorized`) via `adb devices -l`.
   - Use **ARTEMIS** (`artemis/` via `uv run python -m artemis doctor` or ARTEMIS MCP tools when configured) alongside ADB to observe and drive the phone.

2. **App Discovery & Core Static Inspection**:
   - Locate the target package (`adb shell pm list packages -3`).
   - Pull its APK(s) into `.work/<pkg>/` and inspect `dumpsys package <pkg>` plus `python scripts/inspect_apk.py .work/<pkg>/base.apk`.
   - Identify every embedded ad SDK, any anti-adblock / Private DNS probes (such as `isPrivateDnsActive`, `AdBlockGate`, DNS/HEAD probers), and any tamper/integrity checks (`Pairip`, `PlayIntegrity`, `KeystoreAttest`).

3. **Live Runtime & Network Verification**:
   - Use ARTEMIS / ADB to launch the app, navigate to ad-producing flows (home banners, tabs, video playback), and log `logcat` + HTTPS `CONNECT` hosts (`scripts/capture_hosts.py`) to separate ad/tracker domains from required app API and media CDN domains.

4. **Apply the Safest Effective Core Blocking Layer**:
   - **If no anti-adblock / integrity conflicts exist**: apply Tier 1 (Android Private DNS `dns.adguard-dns.com`).
   - **If anti-adblock probing or Pairip/Play Integrity exists**: revert Private DNS, build `muteads_app` (`muteads_app/build_apk.ps1` or `.sh`), install `muteads.apk`, and enable per-app `MuteAds` (`com.muteads.local`) targeting `<pkg>` — either via the `+ Add App` / `AppDetailActivity` UI (**Start Ad Protection**) or `am start -n com.muteads.local/.MainActivity --es target <pkg> --ez autostart true` (keeping Banking, UPI, Government, and Dialer/call apps automatically excluded/safe) with all discovered ad/tracker domains blocked while keeping app APIs and video CDNs allowed.

5. **End-to-End ARTEMIS Verification**:
   - Re-launch `<APP_NAME_OR_PACKAGE>` and verify with screenshots, UI hierarchy, and `logcat` for at least 60 seconds across core flows (including opening links and streaming video) that:
     - Ads are completely blocked.
     - No "Ad blocker detected" or "Check your internet connection" errors occur.
     - Media streaming and core app features work smoothly.
   - Clean up any temporary `global http_proxy` (`settings delete global http_proxy; settings delete global global_http_proxy_host; settings delete global global_http_proxy_port`) or volume changes and report the verified result.
```

---

## 2. ARTEMIS-Driven Exploration & Verification Prompt

```markdown
Use ARTEMIS (`artemis/`) in this workspace to interactively explore `<APP_NAME_OR_PACKAGE>` on my connected Android device:
1. Run `mobile_diagnose` / `uv run python -m artemis doctor` to confirm ADB readiness.
2. Launch `<APP_NAME_OR_PACKAGE>`, capture screenshots and UI trees on the Home screen and during media playback / transitions, and inspect `logcat` for ad SDK events or network errors.
3. Verify that `MuteAds` (or Private DNS) blocks all ad requests while streaming continues uninterrupted, and summarize the observed domains, UI state, and verification evidence.
```
