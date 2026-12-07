package com.muteads.local.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** On-device APK/DEX static scanner detecting ad SDKs, analytics trackers, anti-adblockers, and integrity guards. */
public final class ApkTrackerScanner {
    private static final String CACHE_PREFS = "muteads_scan_cache";
    private static final int MAX_DEX_BYTES = 26 * 1024 * 1024; // bounded memory safety on low-RAM devices

    public static final class ScanResult {
        public final String packageName;
        public final List<String> adSdks;
        public final List<String> analyticsSdks;
        public final List<String> antiAdblockMarkers;
        public final List<String> integrityProtections;
        public final List<String> sensitivePermissions;
        public final String recommendedTier;
        public final long scannedAtMs;

        public ScanResult(
                String packageName,
                List<String> adSdks,
                List<String> analyticsSdks,
                List<String> antiAdblockMarkers,
                List<String> integrityProtections,
                List<String> sensitivePermissions,
                String recommendedTier,
                long scannedAtMs) {
            this.packageName = packageName;
            this.adSdks = adSdks;
            this.analyticsSdks = analyticsSdks;
            this.antiAdblockMarkers = antiAdblockMarkers;
            this.integrityProtections = integrityProtections;
            this.sensitivePermissions = sensitivePermissions;
            this.recommendedTier = recommendedTier;
            this.scannedAtMs = scannedAtMs;
        }

        public int totalTrackers() {
            return adSdks.size() + analyticsSdks.size();
        }
    }

    private static final Map<String, List<String>> AD_SDKS = new LinkedHashMap<>();
    private static final Map<String, List<String>> ANALYTICS_SDKS = new LinkedHashMap<>();
    private static final List<String> ANTI_ADBLOCK_MARKERS = Arrays.asList(
        "AdBlockGate", "AdBlockProber", "isPrivateDnsActive", "getPrivateDnsServerName",
        "adblock_blocked", "ads/adblock", "isAnyLocalAddress"
    );
    private static final List<String> INTEGRITY_MARKERS = Arrays.asList(
        "com/pairip/", "libpairipcore.so", "PlayIntegrity", "KeystoreAttest", "SafetyNet",
        "com/sealing/", "libappsealing", "promon"
    );
    private static final List<String> SENSITIVE_PERMS = Arrays.asList(
        "android.permission.CAMERA",
        "android.permission.RECORD_AUDIO",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.READ_CONTACTS",
        "android.permission.READ_PHONE_STATE",
        "android.permission.READ_SMS"
    );

    static {
        AD_SDKS.put("AppLovin MAX", Arrays.asList("com/applovin/", "applovin.com", "applvn.com"));
        AD_SDKS.put("Google AdMob / GMA", Arrays.asList("com/google/android/gms/ads/", "doubleclick.net", "googlesyndication.com"));
        AD_SDKS.put("Meta Audience Network", Arrays.asList("com/facebook/ads/", "AudienceNetworkContentProvider"));
        AD_SDKS.put("ByteDance Pangle", Arrays.asList("com/bytedance/sdk/", "pangle.io", "tiktokpangle"));
        AD_SDKS.put("Mintegral / MBridge", Arrays.asList("com/mbridge/", "rayjump.com", "mtgglobals.com"));
        AD_SDKS.put("Unity Ads", Arrays.asList("com/unity3d/ads/", "unity3d.com"));
        AD_SDKS.put("ironSource / LevelPlay", Arrays.asList("com/ironsource/", "supersonicads"));
        AD_SDKS.put("Vungle / Liftoff", Arrays.asList("com/vungle/ads/", "vungle.com"));
        AD_SDKS.put("Chartboost", Arrays.asList("com/chartboost/sdk/", "chartboost.com"));
        AD_SDKS.put("InMobi", Arrays.asList("com/inmobi/", "inmobi.com"));
        AD_SDKS.put("Yandex Mobile Ads", Arrays.asList("com/yandex/mobile/ads/", "yandex.net"));
        AD_SDKS.put("Bigo Ads", Arrays.asList("sg/bigo/ads/", "bigo.sg"));
        AD_SDKS.put("BidMachine", Arrays.asList("io/bidmachine/", "bidmachine.io"));
        AD_SDKS.put("Moloco", Arrays.asList("com/moloco/sdk/", "moloco.com"));

        ANALYTICS_SDKS.put("AppsFlyer", Arrays.asList("com/appsflyer/", "appsflyer.com"));
        ANALYTICS_SDKS.put("Adjust", Arrays.asList("com/adjust/sdk/", "adjust.com"));
        ANALYTICS_SDKS.put("Branch", Arrays.asList("io/branch/", "branch.io"));
        ANALYTICS_SDKS.put("Firebase Analytics", Arrays.asList("com/google/firebase/analytics/", "app-measurement.com"));
        ANALYTICS_SDKS.put("AppMetrica", Arrays.asList("com/yandex/metrica/", "io/appmetrica/", "appmetrica"));
        ANALYTICS_SDKS.put("Amplitude", Arrays.asList("com/amplitude/", "amplitude.com"));
        ANALYTICS_SDKS.put("Mixpanel", Arrays.asList("com/mixpanel/", "mixpanel.com"));
        ANALYTICS_SDKS.put("OneSignal", Arrays.asList("com/onesignal/", "onesignal.com"));
        ANALYTICS_SDKS.put("CleverTap", Arrays.asList("com/clevertap/android/", "clevertap-prod.com"));
        ANALYTICS_SDKS.put("Crashlytics", Arrays.asList("com/google/firebase/crashlytics/", "crashlytics.com"));
        ANALYTICS_SDKS.put("Sentry", Arrays.asList("io/sentry/", "sentry.io"));
    }

    private ApkTrackerScanner() {}

    public static ScanResult getCached(Context ctx, String pkg) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(pkg, 0);
            String key = pkg + ":" + pi.getLongVersionCode() + ":" + pi.lastUpdateTime;
            String jsonStr = ctx.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE).getString(key, null);
            if (jsonStr == null) return null;
            JSONObject obj = new JSONObject(jsonStr);
            return new ScanResult(
                pkg,
                toList(obj.optJSONArray("ad")),
                toList(obj.optJSONArray("analytics")),
                toList(obj.optJSONArray("anti")),
                toList(obj.optJSONArray("integrity")),
                toList(obj.optJSONArray("perms")),
                obj.optString("tier", "Standard"),
                obj.optLong("ts", 0L)
            );
        } catch (Exception e) {
            return null;
        }
    }

    public static ScanResult scanPackage(Context ctx, String pkg, boolean forceRescan) {
        if (!forceRescan) {
            ScanResult cached = getCached(ctx, pkg);
            if (cached != null) return cached;
        }
        Set<String> adHits = new LinkedHashSet<>();
        Set<String> analyticsHits = new LinkedHashSet<>();
        Set<String> antiHits = new LinkedHashSet<>();
        Set<String> integrityHits = new LinkedHashSet<>();
        Set<String> permHits = new LinkedHashSet<>();

        try {
            PackageManager pm = ctx.getPackageManager();
            PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS);
            if (pi.requestedPermissions != null) {
                for (String p : pi.requestedPermissions) {
                    if (SENSITIVE_PERMS.contains(p)) {
                        int idx = p.lastIndexOf('.');
                        permHits.add(idx >= 0 ? p.substring(idx + 1) : p);
                    }
                }
            }
            ApplicationInfo ai = pi.applicationInfo;
            if (ai != null && ai.sourceDir != null) {
                scanApkFile(ai.sourceDir, adHits, analyticsHits, antiHits, integrityHits);
                if (ai.splitSourceDirs != null) {
                    for (String split : ai.splitSourceDirs) {
                        if (split != null && split.endsWith(".apk")) {
                            scanNativeOnly(split, integrityHits);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}

        String tier = (antiHits.isEmpty() && integrityHits.isEmpty())
            ? (adHits.isEmpty() ? "Clean / Direct" : "MuteAds or Private DNS")
            : "MuteAds Per-App VPN Required";

        ScanResult res = new ScanResult(
            pkg,
            new ArrayList<>(adHits),
            new ArrayList<>(analyticsHits),
            new ArrayList<>(antiHits),
            new ArrayList<>(integrityHits),
            new ArrayList<>(permHits),
            tier,
            System.currentTimeMillis()
        );
        saveCache(ctx, pkg, res);
        return res;
    }

    private static void scanNativeOnly(String apkPath, Set<String> integrityHits) {
        try (ZipFile zf = new ZipFile(apkPath)) {
            java.util.Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                String n = en.nextElement().getName();
                if (n.endsWith(".so")) {
                    for (String m : INTEGRITY_MARKERS) {
                        if (n.contains(m)) integrityHits.add(m);
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void scanApkFile(
            String apkPath,
            Set<String> adHits,
            Set<String> analyticsHits,
            Set<String> antiHits,
            Set<String> integrityHits) {
        try (ZipFile zf = new ZipFile(apkPath)) {
            java.util.Enumeration<? extends ZipEntry> en = zf.entries();
            int dexScanned = 0;
            while (en.hasMoreElements()) {
                ZipEntry entry = en.nextElement();
                String name = entry.getName();
                if (name.endsWith(".so")) {
                    for (String m : INTEGRITY_MARKERS) {
                        if (name.contains(m)) integrityHits.add(m);
                    }
                } else if (dexScanned < 16 && name.endsWith(".dex") && !name.startsWith("assets/")
                    && entry.getSize() > 112 && entry.getSize() <= MAX_DEX_BYTES) {
                    dexScanned++;
                    byte[] dex = readEntry(zf, entry);
                    if (dex != null) {
                        scanDexStrings(dex, adHits, analyticsHits, antiHits, integrityHits);
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static byte[] readEntry(ZipFile zf, ZipEntry entry) {
        try (InputStream in = zf.getInputStream(entry)) {
            int size = (int) entry.getSize();
            byte[] buf = new byte[size];
            int off = 0;
            while (off < size) {
                int n = in.read(buf, off, size - off);
                if (n <= 0) break;
                off += n;
            }
            return off == size ? buf : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void scanDexStrings(
            byte[] data,
            Set<String> adHits,
            Set<String> analyticsHits,
            Set<String> antiHits,
            Set<String> integrityHits) {
        if (data.length < 72 || data[0] != 'd' || data[1] != 'e' || data[2] != 'x') return;
        ByteBuffer bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int stringCount = bb.getInt(56);
        int stringOff = bb.getInt(60);
        if (stringCount <= 0 || stringOff <= 0 || stringOff + (long) stringCount * 4 > data.length) return;

        for (int i = 0; i < stringCount; i++) {
            int strDataOff = bb.getInt(stringOff + i * 4);
            if (strDataOff <= 0 || strDataOff >= data.length) continue;
            int p = strDataOff;
            // Skip ULEB128 utf16_size
            while (p < data.length && (data[p] & 0x80) != 0) p++;
            p++;
            if (p >= data.length) continue;
            int end = p;
            while (end < data.length && data[end] != 0) end++;
            int len = end - p;
            if (len < 4 || len > 240) continue;
            String s = new String(data, p, len, StandardCharsets.UTF_8);

            for (Map.Entry<String, List<String>> e : AD_SDKS.entrySet()) {
                if (!adHits.contains(e.getKey())) {
                    for (String pat : e.getValue()) {
                        if (s.contains(pat)) {
                            adHits.add(e.getKey());
                            break;
                        }
                    }
                }
            }
            for (Map.Entry<String, List<String>> e : ANALYTICS_SDKS.entrySet()) {
                if (!analyticsHits.contains(e.getKey())) {
                    for (String pat : e.getValue()) {
                        if (s.contains(pat)) {
                            analyticsHits.add(e.getKey());
                            break;
                        }
                    }
                }
            }
            for (String m : ANTI_ADBLOCK_MARKERS) {
                if (!antiHits.contains(m) && s.contains(m)) antiHits.add(m);
            }
            for (String m : INTEGRITY_MARKERS) {
                if (!integrityHits.contains(m) && s.contains(m)) integrityHits.add(m);
            }
        }
    }

    private static void saveCache(Context ctx, String pkg, ScanResult res) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(pkg, 0);
            String key = pkg + ":" + pi.getLongVersionCode() + ":" + pi.lastUpdateTime;
            JSONObject obj = new JSONObject();
            obj.put("ad", new JSONArray(res.adSdks));
            obj.put("analytics", new JSONArray(res.analyticsSdks));
            obj.put("anti", new JSONArray(res.antiAdblockMarkers));
            obj.put("integrity", new JSONArray(res.integrityProtections));
            obj.put("perms", new JSONArray(res.sensitivePermissions));
            obj.put("tier", res.recommendedTier);
            obj.put("ts", res.scannedAtMs);
            SharedPreferences sp = ctx.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE);
            sp.edit().putString(key, obj.toString()).apply();
        } catch (Exception ignored) {}
    }

    private static List<String> toList(JSONArray arr) {
        if (arr == null) return Collections.emptyList();
        List<String> out = new ArrayList<>(arr.length());
        for (int i = 0; i < arr.length(); i++) {
            out.add(arr.optString(i));
        }
        return out;
    }
}
