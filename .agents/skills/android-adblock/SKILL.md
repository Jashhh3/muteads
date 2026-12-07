---
name: android-adblock
description: >-
  Diagnose and block ads in any Android app on any connected Android device using
  ARTEMIS, ADB, static APK/DEX analysis, Private DNS, and the bundled MuteAds
  per-app VPN filter. Use when a user wants to block banner, interstitial,
  rewarded, or mid-video ads in an Android app while keeping app functionality,
  phone calls, and media streaming intact.
---

# Android App Ad-Blocker (ARTEMIS + Core Analysis)

This skill gives AI agents a repeatable, non-destructive, cross-device pipeline to
inspect an Android app over USB debugging, locate every ad SDK and anti-adblock
check at the core level, apply the safest effective ad-blocking layer, and verify
with **ARTEMIS** that the app runs smoothly without ads.

## Workspace Rules

- Keep all temporary artifacts (pulled APKs, screenshots, UI dumps, logcats) inside
  a gitignored `.work/` directory inside this repository.
- Never commit or expose device serials, phone numbers, account tokens, API keys,
  screenshots, or pulled proprietary APKs.
- Always restore temporary debugging settings (`settings delete global http_proxy`,
  `global_http_proxy_host`, `global_http_proxy_port`, muted volume) when switching to
  permanent on-device blocking — stale loopback proxy settings will cause `ConnectException`
  inside apps (`OkHttp`) even after stopping the PC proxy.

## Workflow

### Step 1: Verify Device & Toolchain

1. Run [setup_tools.ps1](../../../scripts/setup_tools.ps1) (Windows) or
   [setup_tools.sh](../../../scripts/setup_tools.sh) (macOS/Linux) if `adb` or `uv`
   is not already available in `.tools/` or `PATH`.
2. Verify USB debugging authorization:
   `adb devices -l`
   - On Windows, if `adb` daemon exits between shell calls, launch
     `adb server nodaemon` as a background daemon first.
   - If status is `unauthorized`, ask the user to unlock the phone and tap **Allow**
     on the USB debugging prompt.
3. If ARTEMIS is configured (`.venv` synced and an LLM key is set in `artemis/.env`),
   run `uv run python -m artemis doctor` inside `artemis/` (or call `mobile_diagnose`
   via ARTEMIS MCP). Even without an LLM key, ARTEMIS's `adb` / `uiautomator` helpers
   and this repo's scripts can drive and inspect the device directly.

### Step 2: Identify Target Package & Baseline Behavior

1. Find the package name on the device:
   `adb shell pm list packages -3`
2. Inspect device properties (Android version, ABI, root status, current Private DNS):
   `adb shell "getprop ro.build.version.release; getprop ro.product.cpu.abi; which su || echo no_su; settings get global private_dns_mode"`
3. Capture baseline state with ARTEMIS (`mobile_run_task` / `mobile_get_device_state`)
   or ADB (`screencap`, `uiautomator dump`, `logcat -d`):
   - Launch the target app, reproduce the ad trigger (home banner, tab switch,
     pre-roll, mid-video ad), and record logcat tags (`AppLovin`, `Ads`, `Chartboost`,
     `Vungle`, `Pangle`, `MBridge`, `Bigo`, `Yandex`, `InMobi`, `Moloco`, `IronSource`).

### Step 3: Core-Level Static & Network Analysis

1. Pull the app APK(s) (`adb shell pm path <pkg>`) into `.work/<pkg>/` and dump
   `dumpsys package <pkg>` to inventory registered ad `ContentProvider`s, `Activity`s,
   and `Service`s.
2. Run [inspect_apk.py](../../../scripts/inspect_apk.py) on `base.apk` to detect:
   - Embedded Ad SDKs & mediation waterfalls
   - Anti-adblock / Private DNS probes (e.g., `isPrivateDnsActive`, `AdBlockGate`,
     DNS/HEAD probers, config endpoints)
   - Tamper / integrity protections (`libpairipcore.so`, `com.pairip.*`,
     `PlayIntegrity`, `SafetyNet`, `KeystoreAttest`)
3. Optionally capture exact HTTPS `CONNECT` hostnames via
   [capture_hosts.py](../../../scripts/capture_hosts.py) (`adb reverse tcp:8888 tcp:8888`
   + temporary `global http_proxy`) to distinguish **ad/telemetry domains** from
   **app API / video CDN domains**.

### Step 4: Choose & Apply the Best Blocking Strategy

Select the least-invasive strategy that defeats ads without triggering anti-adblock
or integrity failures (see [anti-adblock-bypass.md](./references/anti-adblock-bypass.md)):

- **Tier 1 — Native Private DNS (Zero-Install)**
  Use when the app has **no** anti-adblock DNS/HEAD probe:
  ```powershell
  adb shell settings put global private_dns_mode hostname
  adb shell settings put global private_dns_specifier dns.adguard-dns.com
  ```
  Verify with ARTEMIS across launch + core flows for >= 60 seconds. If an
  "Ad blocker detected" dialog appears, revert Private DNS (`settings delete global
  private_dns_mode; settings delete global private_dns_specifier`) and use Tier 2.

- **Tier 2 — Per-App Local VPN Filter (`MuteAds`) (Recommended for Anti-Adblock & Pairip Apps)**
  Use when the app probes DNS for `0.0.0.0`/`NXDOMAIN` (like `AdBlockGate`) OR uses
  Pairip / Play Integrity (so APK re-signing would fail):
  1. Build `muteads_app` with [build_apk.ps1](../../../muteads_app/build_apk.ps1)
     or [build_apk.sh](../../../muteads_app/build_apk.sh).
  2. Install onto the device: `adb install -r muteads_app/dist/muteads.apk`.
  3. Launch `MuteAds` (`com.muteads.local/.MainActivity`, optionally with `--es target <pkg> --ez autostart true`) or add apps in the **+ Add App** picker (`User` / `Hidden` / `System` / `All` with `Prev`/`Next` paging) and tap **Start Ad Protection** inside `AppDetailActivity` (approve the Android VPN dialog once).
  4. `MuteAds` includes:
     - **On-device Tracker Inspector (`ApkTrackerScanner`)**: scans DEX & manifest for Ad SDKs, Analytics, Anti-Adblock probes, and Integrity guards, plus live UID-attributed traffic (`ConnectivityManager.getConnectionOwnerUid`).
     - **Bank / UPI / Gov / Call Safe Shield (`AppSafetyClassifier`)**: automatically excludes sensitive banking, payment, government, and telecom apps from VPN routing and `*` catch-all mode, with optional foreground **Smart Auto-Pause** (`SensitiveAppWatcher` via `UsageStatsManager`) and a 1-tap Quick Settings tile (`MuteAdsTileService`).
     - **Hybrid Bypass (`MuteAdsVpnService` + `TunForwarder.java`)**:
       - Only the chosen protected app(s) are routed via `VpnService.Builder.addAllowedApplication()`; calls, Banking/Gov apps, and everything else bypass the VPN.
       - DNS resolves normally (passes DNS sinkhole checks, no `0.0.0.0`/`NXDOMAIN` mismatch).
       - Proxied ad requests receive `HTTP 403 Forbidden` on `CONNECT` (classified as `INCONCLUSIVE` by HTTP anti-adblock probers instead of `ECONNRESET`/`BLOCKED`), while direct non-proxy sockets (including fragmented PQ TLS 1.3 ClientHellos and port 80 HTTP) are filtered on-device by TLS SNI and HTTP `Host:`.
       - App API and video CDNs stream at full speed over both IPv4 and IPv6 with zero TLS MitM.

- **Tier 3 — Core APK Patching (Only for Non-Integrity-Protected Apps)**
  If the app has **no** Pairip / Play Integrity server attestation and embeds
  first-party / hardcoded ads unaffected by Tier 1 & Tier 2, decompile with JADX/Apktool,
  neutralize the ad initialization/show methods, resign with `apksigner`, and verify.

### Step 5: Verify End-to-End with ARTEMIS

Use ARTEMIS (`mobile_run_task` with `--profile pro` or `artemis run`, or scripted ADB
UI checks) to verify:
1. Home / main screens show no banner ads.
2. Core flows (video streaming, episode transitions, navigation) run smoothly with
   zero pre-roll, mid-roll, or interstitial ads for >= 60 seconds.
3. No "Ad blocker detected" or Play Integrity error dialogs appear.
4. Any new ad domains observed in `MuteAds` or `logcat` are added to the
   blocklist (`BlockRules`) and verified.
