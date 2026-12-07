# MuteAds (`android-adblock` + ARTEMIS)

An open-source, cross-device AI agent skill, toolkit, and per-app non-root Android VPN ad filter (**MuteAds**) powered by **[ARTEMIS](https://github.com/google/artemis)** and **ADB** to diagnose and block ads in any Android app while keeping media streaming, phone calls, and core features running smoothly.

---

## Why This Exists

Many Android streaming and media apps embed multiple ad mediation SDKs (AppLovin MAX, AdMob, Pangle, Mintegral, Unity Ads, Chartboost, Vungle, InMobi, Bigo, Yandex, Moloco, BidMachine, ironSource, Meta Audience Network) alongside **anti-adblock probers** (detecting Private DNS or `0.0.0.0`/`NXDOMAIN` DNS sinkholes) and **APK tamper/integrity checks** (Google Pairip / Play Integrity).

This repository gives any AI IDE/agent (**Antigravity**, **Cursor**, **Claude Code**, **Codex**, **Windsurf**) a single structured workflow to:
1. Connect to any Android phone via **USB Debugging (`adb`)** and drive/observe it with **ARTEMIS**.
2. Inspect the target app APK/DEX statically (`scripts/inspect_apk.py`) and dynamically (`scripts/capture_hosts.py` + `logcat`) to locate every ad SDK, anti-adblock probe, and integrity guard.
3. Apply the cleanest non-destructive blocking tier:
   - **Tier 1 — Native Private DNS** (`dns.adguard-dns.com`) for apps without anti-adblock probing.
   - **Tier 2 — MuteAds (`muteads_app/`)**: An open-source, zero-root, per-app Android `VpnService` ad blocker and tracker inspector with a 3-step `Next` onboarding wizard, a compact 4-tab floating pill bottom bar (`Shield`, `Apps`, `Activity` with a real-time stacked traffic graph, and `Rules`), an interactive `+ Add App` picker (`User`, `Hidden`, `System`, `All` with search and `Prev`/`Next` paging), synchronous CSV workspace state persistence across stops/restarts, on-device DEX/manifest tracker scanning (`AppDetailActivity`) with dedicated per-app **Start / Stop Ad Protection** and `+ Add App` / `Remove`, zero-idle RAM/service shutdown when stopped, a **Banking / UPI / Gov / Call Safe Shield** with optional foreground **Smart Auto-Pause** (`UsageStatsManager`), a **Quick Settings Tile**, and new-app install alerts (`PackageInstallReceiver`). Under the hood, `MuteAdsVpnService` combines a local `HTTP CONNECT 403` proxy and IPv4/IPv6 TUN SNI/Host filter (`TunForwarder`) that isolates only your chosen protected app(s), preserves real DNS resolution and video CDNs, classifies blocked ad probes as inconclusive to bypass anti-adblockers, and blocks ad SDK domains without modifying or re-signing target APKs.
   - **Tier 3 — Core APK Patching** when an app has no integrity protection and embeds hardcoded first-party ads.
4. Verify ad-free playback and smooth streaming live on the device with **ARTEMIS**.

---

## Quick Start

### 1. Clone & Set Up Workspace Tools

**Windows (PowerShell):**
```powershell
git clone https://github.com/Jashhh3/muteads.git
cd muteads
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\setup_tools.ps1
```

**macOS / Linux:**
```bash
git clone https://github.com/Jashhh3/muteads.git
cd muteads
chmod +x ./scripts/setup_tools.sh ./muteads_app/build_apk.sh
./scripts/setup_tools.sh
```

> Everything stays self-contained inside this repository (`.tools/` and `.work/` are gitignored).

### 2. Enable USB Debugging on Your Phone
1. On your Android device, enable **Developer options** -> **USB debugging**.
2. Connect via USB and tap **Allow** on the **"Allow USB debugging?"** prompt.

### 3. Run With One Prompt in Any AI IDE
Copy the structured prompt from [`PROMPTS.md`](./PROMPTS.md) into **Antigravity**, **Cursor**, **Claude Code**, **Codex**, or **Windsurf** and replace `<APP_NAME_OR_PACKAGE>` with your target app.

---

## Repository Layout

```text
muteads/
├── .agents/skills/android-adblock/   # Universal AI agent skill (SKILL.md + references)
├── muteads_app/                      # Open-source per-app Android VpnService ad filter & tracker UI
│   ├── AndroidManifest.xml
│   ├── build_apk.ps1 / build_apk.sh  # Zero-Gradle aapt2 + javac + d8 APK build scripts
│   ├── res/                          # Adaptive launcher icon, Material-inspired colors/styles, vector icons
│   └── src/com/muteads/local/
│       ├── MainActivity.java         # 3-step onboarding + 4-tab floating pill navigation host
│       ├── AddAppActivity.java       # + Add App picker (User / Hidden / System / All + Prev/Next)
│       ├── AppDetailActivity.java    # Per-app Tracker Inspector + Start/Stop Ad Protection
│       ├── MuteAdsVpnService.java    # Per-app VPN lifecycle + Bank/Gov pause/resume control
│       ├── TunForwarder.java         # Hybrid HTTP CONNECT 403 + IPv4/IPv6 TUN SNI/Host filter + UID tracking
│       ├── SensitiveAppWatcher.java  # Optional UsageStats foreground auto-pause for Banking/Gov apps
│       ├── MuteAdsTileService.java   # Quick Settings 1-tap VPN toggle tile
│       ├── PackageInstallReceiver.java # Newly installed app tracker alert receiver
│       ├── data/                     # AppCatalog, ApkTrackerScanner, AppSafetyClassifier, TrackerStore
│       └── ui/                       # OnboardingView, FloatingNavBar, Shield/Apps/Activity/Rules tabs, UiTokens
├── scripts/
│   ├── setup_tools.ps1 / .sh         # Installs adb, uv, JDK, build-tools, and ARTEMIS
│   ├── inspect_apk.py                # Static DEX/APK ad SDK & anti-adblock detector
│   └── capture_hosts.py              # Temporary USB CONNECT host logger/filter
├── PROMPTS.md                        # Copy-paste structured prompts for any IDE
└── README.md
```

---

## Privacy & Open-Source Hygiene

- `.gitignore` excludes `.tools/`, `.work/`, `*.apk`, `*.keystore`, `.env`, and `artemis/` runtime artifacts (`traces/`, `scratch/`, `.venv/`).
- Never commit device serials, pulled APKs, screenshots, or API keys.

## License

[MIT License](./LICENSE)
