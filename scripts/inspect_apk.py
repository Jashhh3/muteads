#!/usr/bin/env python3
"""Inspect an Android APK for ad SDKs, anti-adblock probes, and integrity checks."""

import argparse
import json
import re
import struct
import zipfile
from pathlib import Path

AD_SDK_SIGNATURES = {
    "AppLovin MAX": ("com/applovin/", "applovin.com", "applvn.com"),
    "Google AdMob / GMA": ("com/google/android/gms/ads/", "doubleclick.net", "googlesyndication.com"),
    "Meta Audience Network": ("com/facebook/ads/", "AudienceNetworkContentProvider"),
    "ByteDance Pangle": ("com/bytedance/sdk/", "pangle.io", "tiktokpangle"),
    "Mintegral / MBridge": ("com/mbridge/", "rayjump.com", "mtgglobals.com"),
    "Unity Ads": ("com/unity3d/ads/", "unity3d.com"),
    "ironSource / LevelPlay": ("com/ironsource/", "supersonicads"),
    "Vungle / Liftoff": ("com/vungle/ads/", "vungle.com"),
    "Chartboost": ("com/chartboost/sdk/", "chartboost.com"),
    "InMobi": ("com/inmobi/", "inmobi.com"),
    "Yandex Mobile Ads": ("com/yandex/mobile/ads/", "yandex.net"),
    "Bigo Ads": ("sg/bigo/ads/", "bigo.sg"),
    "BidMachine": ("io/bidmachine/", "bidmachine.io"),
    "Moloco": ("com/moloco/sdk/", "moloco.com"),
}

ANTI_ADBLOCK_MARKERS = (
    "isPrivateDnsActive",
    "getPrivateDnsServerName",
    "AdBlockGate",
    "AdBlockProber",
    "adblock_blocked",
    "ads/adblock",
    "isAnyLocalAddress",
)

INTEGRITY_MARKERS = (
    "com/pairip/",
    "libpairipcore.so",
    "PlayIntegrity",
    "KeystoreAttest",
    "SafetyNet",
)


def read_uleb128(buf: bytes, off: int) -> tuple[int, int]:
    res = 0
    shift = 0
    while True:
        b = buf[off]
        off += 1
        res |= (b & 0x7F) << shift
        if not (b & 0x80):
            return res, off
        shift += 7


def extract_dex_strings(data: bytes) -> list[str]:
    count, off = struct.unpack_from("<II", data, 56)
    out: list[str] = []
    for i in range(count):
        str_off, = struct.unpack_from("<I", data, off + i * 4)
        _, p = read_uleb128(data, str_off)
        end = data.find(b"\x00", p)
        if end != -1:
            out.append(data[p:end].decode("utf-8", "ignore"))
    return out


def inspect_apk(apk_path: Path) -> dict:
    detected_sdks: set[str] = set()
    anti_adblock_hits: set[str] = set()
    integrity_hits: set[str] = set()
    urls: set[str] = set()

    with zipfile.ZipFile(apk_path, "r") as zf:
        names = zf.namelist()
        for n in names:
            if n.endswith(".so"):
                for marker in INTEGRITY_MARKERS:
                    if marker in n:
                        integrity_hits.add(marker)

        for n in names:
            if n.endswith(".dex") and not n.startswith("assets/"):
                for s in extract_dex_strings(zf.read(n)):
                    for sdk, patterns in AD_SDK_SIGNATURES.items():
                        if any(p in s for p in patterns):
                            detected_sdks.add(sdk)
                    for marker in ANTI_ADBLOCK_MARKERS:
                        if marker in s:
                            anti_adblock_hits.add(marker)
                    for marker in INTEGRITY_MARKERS:
                        if marker in s:
                            integrity_hits.add(marker)
                    if ("http://" in s or "https://" in s) and len(s) < 200:
                        if re.match(r"^https?://[A-Za-z0-9._:/?=&%-]+$", s):
                            urls.add(s)

    recommendation = "tier1_private_dns"
    if anti_adblock_hits or integrity_hits:
        recommendation = "tier2_muteads_local_vpn"

    return {
        "apk": str(apk_path),
        "ad_sdks": sorted(detected_sdks),
        "anti_adblock_markers": sorted(anti_adblock_hits),
        "integrity_protections": sorted(integrity_hits),
        "recommended_strategy": recommendation,
        "sample_urls": sorted(urls)[:60],
    }


def main() -> None:
    parser = argparse.ArgumentParser(description="Static APK ad & anti-adblock inspector")
    parser.add_argument("apk", type=Path, help="Path to base.apk")
    parser.add_argument("--json", action="store_true", help="Output JSON")
    args = parser.parse_args()

    result = inspect_apk(args.apk)
    if args.json:
        print(json.dumps(result, indent=2))
        return

    print(f"APK: {result['apk']}")
    print(f"Recommended Strategy: {result['recommended_strategy']}")
    print("Detected Ad SDKs:")
    for sdk in result["ad_sdks"]:
        print(f"  - {sdk}")
    print("Anti-Adblock Markers:")
    for m in result["anti_adblock_markers"] or ["(none)"]:
        print(f"  - {m}")
    print("Integrity / Tamper Protections:")
    for m in result["integrity_protections"] or ["(none)"]:
        print(f"  - {m}")


if __name__ == "__main__":
    main()
