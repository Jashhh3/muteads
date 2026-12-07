# Anti-Adblock & Integrity Bypass Reference

## Why Naive Ad Blocking Fails on Modern Streaming Apps

Modern Android apps frequently combine two defenses:

1. **APK Integrity & Server Attestation**
   - `com.pairip.*` / `libpairipcore.so` (Google Pairip signature check & VM)
   - `PlayIntegrityClient` / Hardware Keystore Attestation
   - **Impact**: Re-signing a modified APK invalidates the Play Store certificate
     digest and triggers `SignatureTamperedException` or server-side rejection.
   - **Solution**: Keep the Play Store APK unmodified and filter network traffic
     at the OS/VPN layer (`Tier 1` or `Tier 2`).

2. **Active Anti-Adblock Probing (`AdBlockGate` / `AdBlockProber`)**
   - Queries `ConnectivityManager.getLinkProperties()` (`isPrivateDnsActive()`,
     `getPrivateDnsServerName()`) to watch for network changes.
   - Fetches a probe configuration JSON containing ad-network probe URLs and a
     connectivity reference URL (`generate_204`).
   - Checks DNS resolution for `0.0.0.0`, `127.0.0.1` (`isAnyLocalAddress`,
     `isLoopbackAddress`), or `NXDOMAIN` -> immediately marks `BLOCKED`.
   - Sends HTTP `HEAD` requests -> classifies `ECONNREFUSED`, `ECONNRESET`, or TLS
     certificate errors as `BLOCKED`, while HTTP proxy `403` errors (`IOException`
     on `CONNECT`) or `Status(code)` are often treated as `INCONCLUSIVE` / `REACHABLE`.

## Why `MuteAds` (Per-App IPv4+IPv6 TUN + SNI/Host Filter) Works

Android `VpnService` allows binding a TUN interface strictly to one or more chosen apps via
`addAllowedApplication(pkg)` while forwarding IPv4 and IPv6 UDP/TCP in `TunForwarder`:

- **Per-App Isolation**: Phone/VoLTE/WhatsApp calls, banking, messaging, and system apps do not route through the VPN.
- **Multi-App Support**: Enter comma-separated package names (for example `com.diskwalaapp, com.example.player`) to filter several apps at once without switching to `*` global mode.
- **Real DNS Resolution**: System DNS (including Android Private DNS / DoT on port
  853) passes through untouched and returns real IPs, avoiding `0.0.0.0` /
  `NXDOMAIN` sinkhole detection and bypassing `LinkProperties.getPrivateDnsServerName()` checks.
- **IPv4 + IPv6 Dual-Stack Support**: Handles both IPv4 (`10.10.0.2/32`) and IPv6
  (`fd00:10::2/128`) so apps calling dual-stack CDNs or Cloudflare endpoints never
  hit `::/0 unreachable` (`ConnectException`).
- **No Loopback Proxy Conflicts**: Does not rely on `setHttpProxy("127.0.0.1", port)`
  or global `http_proxy`, preventing stale proxy `ConnectException` errors.
- **No Root & No Custom CA Certificate**: Video streams (`cdns*`) and app APIs
  pass through untouched once their SNI/HTTP Host passes `BlockRules`, including
  large fragmented TLS 1.3 Post-Quantum `ClientHello` handshakes.
- **Runs Standalone on Phone**: Once installed and started, works on Wi-Fi and
  mobile data without USB or a host PC.
