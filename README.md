<div align="center">

<img src="./docs/images/banner.png" alt="MuteAds Midnight Sky Banner" width="100%" />

<br /><br />

<img src="./docs/images/logo.png" width="76" alt="MuteAds Logo" />

# MuteAds

**Open-source, zero-root per-app Android ad blocker, tracker inspector, and [ARTEMIS](https://github.com/google/artemis) + ADB automation toolkit.**

Block banner, interstitial, rewarded, and mid-roll ad networks inside selected Android apps while keeping media streaming smooth, anti-adblockers bypassed, idle RAM at zero, and phone calls, Banking, UPI, and Government apps untouched.

![Android 10+](https://img.shields.io/badge/Android-10%2B%20(API%2029%2B)-0E2859?style=flat-square&labelColor=070D19&color=7CC4FF)
![Zero Root](https://img.shields.io/badge/Root-Not%20Required-070D19?style=flat-square&color=6EE7B7)
![Build](https://img.shields.io/badge/Build-Zero--Gradle%20SDK-070D19?style=flat-square&color=F4EFE6)
![Security Audited](https://img.shields.io/badge/Security-Hardened-070D19?style=flat-square&color=7CC4FF)
![License](https://img.shields.io/badge/License-MIT-070D19?style=flat-square&color=F4EFE6)

</div>

---

## Screenshots

<table>
  <tr>
    <td align="center" width="20%">
      <img src="./docs/screenshots/shield.png" width="165" alt="MuteAds Shield Tab" /><br />
      <sub><b>Shield Overview</b><br />Status orb & per-app toggle</sub>
    </td>
    <td align="center" width="20%">
      <img src="./docs/screenshots/apps.png" width="165" alt="MuteAds My Apps Tab" /><br />
      <sub><b>My Apps Workspace</b><br />Only added apps + quick actions</sub>
    </td>
    <td align="center" width="20%">
      <img src="./docs/screenshots/activity-graph.png" width="165" alt="MuteAds Activity Live Graph" /><br />
      <sub><b>Activity & Live Graph</b><br />10s traffic bars & block rate</sub>
    </td>
    <td align="center" width="20%">
      <img src="./docs/screenshots/rules.png" width="165" alt="MuteAds Rules & Safety Tab" /><br />
      <sub><b>Rules & Safety</b><br />Setting info cards & domain list</sub>
    </td>
    <td align="center" width="20%">
      <img src="./docs/screenshots/tracker-inspector.png" width="165" alt="MuteAds App Tracker Inspector" /><br />
      <sub><b>Tracker Inspector</b><br />Static SDK scan & Start/Stop</sub>
    </td>
  </tr>
</table>

---

## Why MuteAds?

Many Android streaming and utility apps bundle multiple ad mediation SDKs (AppLovin MAX, Google AdMob, ByteDance Pangle, Mintegral/MBridge, Unity Ads, Chartboost, Vungle/Liftoff, InMobi, Bigo Ads, Yandex Mobile Ads, Moloco, BidMachine, ironSource, Meta Audience Network) alongside:

- **Anti-adblock probers** (`AdBlockGate`, `AdBlockProber`, `isPrivateDnsActive`, `0.0.0.0`/`NXDOMAIN` DNS checks) that show *"Ad blocker detected"* under standard Private DNS.
- **APK integrity & tamper checks** (Google Pairip / Play Integrity) that break if you modify or re-sign the target APK.
- **Banking, UPI, Government, and Call sensitivity**, where a naive always-on global VPN can interfere with payments, digital identity apps, or background battery/RAM.

MuteAds solves all four cleanly without rooting your phone or touching target APKs.

---

## Key Features

- **Added-Apps-Only Workspace (`+ Add App`)**: Your **My Apps** list only keeps the apps you choose. Tap **`+ Add App`** (`AddAppActivity`) to search across **User**, **Hidden**, **System**, or **All** installed packages with `Prev` / `Next` paging and add them cleanly.
- **Dedicated Per-App Start / Stop Protection**: Open any app (`AppDetailActivity`) or use quick toggles on **Shield** / **My Apps** to start or stop blocking individually, or remove it anytime. Added apps and their state persist synchronously (`BlockRules`) even if all protection is stopped or the app is closed.
- **On-Device Static + Live Tracker Inspector**: Scans APKs/DEX directly on the phone (`ApkTrackerScanner`) for **Ad SDKs**, **Analytics & Attribution**, **Anti-Adblock Probes**, **Integrity Guards**, and **Sensitive Permissions**, combined with live UID-attributed traffic (`ConnectivityManager.getConnectionOwnerUid`).
- **Live Activity Traffic Graph (`TrafficGraphView`)**: Visualizes **Blocked Ads** vs **Allowed API/CDN** requests in rolling 10-second intervals (`-2m` to `Now`) with a live **Block Rate %** pill and tap-to-allow/block domain overrides.
- **Calls, Banking, UPI & Government Shield**: `AppSafetyClassifier` detects sensitive financial, UPI, government, and telecom apps, confirms before adding them, and always excludes them in global `*` mode. Optional foreground **Smart Auto-Pause** (`SensitiveAppWatcher` via `UsageStatsManager`) suspends the VPN while a Banking or Gov app is open, plus a 1-tap **Quick Settings Tile** (`MuteAdsTileService`).
- **Zero-Idle RAM Usage**: When you stop protection (`Stop All Protection` or disable the last protected app), `MuteAdsVpnService` tears down `TunForwarder`, closes the proxy socket, stops watchers, clears foreground state (`stopForeground(true)` + `stopSelf()`), and trims cached app icons/lists (`AppCatalog.trimMemory()`).
- **Hybrid Anti-Adblock Bypass**: Preserves normal DNS resolution, responds with `HTTP 403` on proxied ad `CONNECT` requests (`PROXY_403` -> classified as inconclusive instead of DNS sinkhole), and inspects direct IPv4/IPv6 TUN flows by TLS SNI & HTTP `Host:`.

---

## How It Works

<p align="center">
  <img src="./docs/images/architecture.png" alt="MuteAds Per-App Traffic & Safety Architecture" width="95%" />
</p>

```mermaid
flowchart LR
    U[Protected User App] -->|Proxied HTTPS / HTTP| P[Local HTTP CONNECT Proxy]
    U -->|Direct Socket / Fragmented TLS| T[TUN IPv4 / IPv6 Forwarder]
    P -->|Ad Domain| B1[Return HTTP 403 - Bypasses Anti-Adblock]
    P -->|App API / CDN| OK1[Pass Through & Stream]
    T -->|Ad SNI / Host| B2[Clean RST / 403 Drop]
    T -->|App API / CDN| OK2[Direct Relay & Stream]
    S[Phone Calls, WhatsApp, Banking, UPI, Gov] -->|Excluded from VPN| DIRECT[Untouched OS Network]
```

---

## Blocking Tiers (AI Agent Skill + App Workflow)

| Tier | Method | Best For | Key Advantage |
| --- | --- | --- | --- |
| **Tier 1** | Android Private DNS (`dns.adguard-dns.com`) | Simple apps without adblock detection | Zero app install required |
| **Tier 2** | **MuteAds Per-App Local VPN** (`muteads_app/`) | Streaming apps with `AdBlockGate` / `Pairip` / `PlayIntegrity` | No APK modification, per-app isolation, live tracker graph & Bank/Gov safety |
| **Tier 3** | Core APK Patching (JADX / Apktool) | Non-integrity-protected apps with hardcoded first-party ads | Removes hardcoded native ad views |

---

## Quick Start

### 1. Clone & Install Self-Contained Tools
All toolchains stay inside this repository (`.tools/` and `.work/` are gitignored).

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

### 2. Enable USB Debugging on Android
1. Enable **Developer options** -> **USB debugging** on your phone.
2. Connect via USB and tap **Allow** on the **Allow USB debugging?** prompt.

### 3. Build & Install MuteAds Directly (Zero-Gradle)
```powershell
# Windows
powershell -NoProfile -ExecutionPolicy Bypass -File .\muteads_app\build_apk.ps1
.\.tools\platform-tools\adb.exe install -r .\muteads_app\dist\muteads.apk
```
```bash
# macOS / Linux
./muteads_app/build_apk.sh
adb install -r ./muteads_app/dist/muteads.apk
```

### 4. Or Run Automatically With Any AI IDE
Copy a structured prompt from [`PROMPTS.md`](./PROMPTS.md) into **Antigravity**, **Cursor**, **Claude Code**, **Codex**, or **Windsurf** and replace `<APP_NAME_OR_PACKAGE>` with your target app.

---

## Repository Layout

```text
muteads/
├── .agents/skills/
│   ├── android-adblock/                # Universal AI agent skill (SKILL.md + bypass notes)
│   └── security-audit/                 # Cloudflare security-audit skill for code & IPC hardening
├── docs/
│   ├── images/                         # MuteAds hero banner, logo, and architecture diagram
│   └── screenshots/                    # Sanitized MuteAds mobile UI screenshots
├── muteads_app/                        # Open-source zero-Gradle Android VpnService ad blocker
│   ├── AndroidManifest.xml             # App manifest (API 29+, VpnService, QS Tile, Receiver)
│   ├── build_apk.ps1 / build_apk.sh    # 6-step aapt2 + javac + d8 + zipalign + apksigner scripts
│   ├── res/                            # Adaptive launcher icon, dark theme, vector icons
│   └── src/com/muteads/local/
│       ├── MainActivity.java           # 3-step onboarding + 4-tab floating pill shell
│       ├── AddAppActivity.java         # User / Hidden / System / All picker + search + Prev/Next
│       ├── AppDetailActivity.java      # On-device tracker inspector + Start/Stop Ad Protection
│       ├── MuteAdsVpnService.java      # Hybrid HTTP CONNECT 403 proxy + per-app VPN lifecycle
│       ├── TunForwarder.java           # IPv4/IPv6 TUN SNI/Host filter + UID attribution
│       ├── BlockRules.java             # Synchronous CSV state + allow/block domain rules
│       ├── SensitiveAppWatcher.java    # Optional UsageStats foreground Bank/Gov auto-pause
│       ├── MuteAdsTileService.java     # 1-tap Android Quick Settings tile
│       ├── PackageInstallReceiver.java # Newly installed app tracker scanner
│       ├── data/                       # AppCatalog, ApkTrackerScanner, AppSafetyClassifier, TrackerStore
│       └── ui/                         # SkyBackdropView, StatusOrbView, WavyRuleView, FloatingNavBar, Shield/Apps/Activity/Rules, TrafficGraphView, OnboardingView, UiTokens
├── scripts/
│   ├── setup_tools.ps1 / .sh           # Installs adb, uv, JDK, Android build-tools, ARTEMIS
│   ├── inspect_apk.py                  # Static DEX/APK ad SDK & anti-adblock analyzer
│   └── capture_hosts.py                # USB CONNECT host logger for separating ad vs CDN domains
├── PROMPTS.md                          # Copy-paste AI prompts for any IDE
└── README.md
```

---

## Privacy & Open-Source Hygiene

- **100% On-Device**: DNS lookups and traffic inspection stay strictly on your phone — nothing is sent to any external analytics server.
- **Clean Workspace Rules**: `.gitignore` excludes `.tools/`, `.work/`, `build/`, `dist/`, `*.apk`, `*.keystore`, `.env`, and `artemis/` runtime files.
- Never commit device serials, personal notifications/wallpapers, pulled proprietary APKs, or API keys.

## License

[MIT License](./LICENSE)
