package com.muteads.local;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Persistent per-app workspace rules, domain blocklist, allowlist, and feature toggles. */
public final class BlockRules {
    private static final String PREFS = "muteads_prefs";
    private static final String KEY_TARGET = "target_pkg"; // legacy migration
    private static final String KEY_MANAGED_APPS = "managed_apps"; // legacy StringSet
    private static final String KEY_PROTECTED_APPS = "protected_apps"; // legacy StringSet
    private static final String KEY_MANAGED_CSV = "managed_apps_csv";
    private static final String KEY_PROTECTED_CSV = "protected_apps_csv";
    private static final String KEY_MANAGED_INIT = "managed_apps_initialized";
    private static final String KEY_RULES = "block_rules";
    private static final String KEY_RULES_VER = "block_rules_ver";
    private static final int RULES_VER_CURRENT = 2;
    private static final String KEY_ALLOW_DOMAINS = "allow_domains"; // legacy StringSet
    private static final String KEY_ALLOW_CSV = "allow_domains_csv";
    private static final String KEY_SAFE_OVERRIDE = "user_safe_apps"; // legacy StringSet
    private static final String KEY_SAFE_CSV = "user_safe_apps_csv";
    private static final String KEY_ONBOARDED = "onboarding_done";
    private static final String KEY_SMART_PAUSE = "smart_bank_gov_pause";
    private static final String KEY_NEW_APP_ALERTS = "new_app_alerts";
    private static final String KEY_ALL_APPS_MODE = "all_apps_mode";

    public static final String DEFAULT_TARGET = "com.diskwalaapp";

    public static final List<String> DEFAULT_PATTERNS = Arrays.asList(
        "applovin.com",
        "applvn.com",
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "imasdk.googleapis.com",
        "chartboost.com",
        "tk0x1.com",
        "moloco.com",
        "adsmoloco.com",
        "bidmachine.io",
        "explorestack.com",
        "inmobi.com",
        "inmobicdn.net",
        "unity3d.com",
        "vungle.com",
        "liftoff.io",
        "liftoff-creatives.io",
        "pangle.io",
        "pangle-b.io",
        "tiktokpangle",
        "pglstatp.com",
        "inner-active.mobi",
        "firwinds.site",
        "anythinktech.com",
        "toponad.com",
        "toponadss.com",
        "smallyy.com",
        "biggogo.com",
        "tworkkk.com",
        "a0p3.com",
        "mbridge.com",
        "rayjump.com",
        "mtgglobals.com",
        "bigo.sg",
        "yandex.net",
        "yandex.ru",
        "appmetrica",
        "ironsource",
        "supersonicads.com",
        "facebook.com",
        "fbcdn.net",
        "maxesads.com",
        "spadsync.com",
        "pubmatic.com",
        "smaato.net",
        "criteo.com",
        "adcolony.com",
        "startappservice.com",
        "tapjoy.com",
        "fyber.com",
        "rubiconproject.com",
        "openx.net",
        "casalemedia.com",
        "taboola.com",
        "outbrain.com",
        "adjust.com",
        "appsflyer.com",
        "appsflyersdk.com",
        "branch.io"
    );

    public static final List<String> ANALYTICS_EXTRA_PATTERNS = Arrays.asList(
        "app-measurement.com",
        "amplitude.com",
        "mixpanel.com",
        "segment.io",
        "clevertap-prod.com",
        "onesignal.com",
        "crashlytics.com",
        "bugsnag.com",
        "flurry.com"
    );

    private BlockRules() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isOnboardingDone(Context ctx) {
        return prefs(ctx).getBoolean(KEY_ONBOARDED, false);
    }

    public static void setOnboardingDone(Context ctx, boolean done) {
        prefs(ctx).edit().putBoolean(KEY_ONBOARDED, done).commit();
    }

    public static boolean isSmartAutoPauseEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_SMART_PAUSE, true);
    }

    public static void setSmartAutoPauseEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_SMART_PAUSE, enabled).commit();
    }

    public static boolean isNewAppAlertsEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_NEW_APP_ALERTS, false);
    }

    public static void setNewAppAlertsEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_NEW_APP_ALERTS, enabled).commit();
    }

    public static boolean isAllAppsMode(Context ctx) {
        return prefs(ctx).getBoolean(KEY_ALL_APPS_MODE, false);
    }

    public static void setAllAppsMode(Context ctx, boolean allApps) {
        prefs(ctx).edit().putBoolean(KEY_ALL_APPS_MODE, allApps).commit();
    }

    private static Set<String> parseCsv(String csv) {
        Set<String> out = new LinkedHashSet<>();
        if (csv == null || csv.trim().isEmpty()) return out;
        for (String p : csv.split(",")) {
            String t = p.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    private static synchronized void ensureMigrated(Context ctx) {
        SharedPreferences sp = prefs(ctx);
        if (sp.getBoolean(KEY_MANAGED_INIT, false)) return;

        Set<String> managed = new LinkedHashSet<>();
        Set<String> prot = new LinkedHashSet<>();

        String rawManagedCsv = sp.getString(KEY_MANAGED_CSV, null);
        if (rawManagedCsv != null) {
            managed.addAll(parseCsv(rawManagedCsv));
        } else {
            Set<String> oldManaged = sp.getStringSet(KEY_MANAGED_APPS, null);
            if (oldManaged != null && !oldManaged.isEmpty()) {
                for (String s : oldManaged) {
                    if (s != null && !s.trim().isEmpty()) managed.add(s.trim());
                }
            } else {
                String legacy = sp.getString(KEY_TARGET, null);
                if (legacy != null && !"*".equals(legacy.trim())) {
                    for (String p : legacy.split("[,;\\s]+")) {
                        String t = p.trim();
                        if (!t.isEmpty()) managed.add(t);
                    }
                }
            }
        }

        if (managed.isEmpty()) {
            try {
                ctx.getPackageManager().getPackageInfo(DEFAULT_TARGET, 0);
                managed.add(DEFAULT_TARGET);
            } catch (Exception ignored) {}
        }

        String rawProtCsv = sp.getString(KEY_PROTECTED_CSV, null);
        if (rawProtCsv != null) {
            prot.addAll(parseCsv(rawProtCsv));
        } else {
            Set<String> oldProt = sp.getStringSet(KEY_PROTECTED_APPS, null);
            if (oldProt != null) {
                for (String s : oldProt) {
                    if (s != null && !s.trim().isEmpty()) prot.add(s.trim());
                }
            } else {
                prot.addAll(managed);
            }
        }
        // Any protected package must remain in managed list too.
        managed.addAll(prot);

        SharedPreferences.Editor ed = sp.edit()
            .putString(KEY_MANAGED_CSV, String.join(",", managed))
            .putString(KEY_PROTECTED_CSV, String.join(",", prot))
            .putBoolean(KEY_MANAGED_INIT, true);
        if (!sp.contains(KEY_SAFE_CSV) && sp.getStringSet(KEY_SAFE_OVERRIDE, null) != null) {
            ed.putString(KEY_SAFE_CSV, String.join(",", sp.getStringSet(KEY_SAFE_OVERRIDE, Collections.emptySet())));
        }
        if (!sp.contains(KEY_ALLOW_CSV) && sp.getStringSet(KEY_ALLOW_DOMAINS, null) != null) {
            ed.putString(KEY_ALLOW_CSV, String.join(",", sp.getStringSet(KEY_ALLOW_DOMAINS, Collections.emptySet())));
        }
        ed.commit();
    }

    /** Apps explicitly added to the user's MuteAds workspace. */
    public static synchronized Set<String> getManagedApps(Context ctx) {
        ensureMigrated(ctx);
        return parseCsv(prefs(ctx).getString(KEY_MANAGED_CSV, ""));
    }

    public static synchronized Set<String> getProtectedApps(Context ctx) {
        ensureMigrated(ctx);
        return parseCsv(prefs(ctx).getString(KEY_PROTECTED_CSV, ""));
    }

    public static synchronized void addManagedApp(Context ctx, String pkg, boolean enableProtection) {
        if (pkg == null || pkg.trim().isEmpty()) return;
        String clean = pkg.trim();
        Set<String> managed = getManagedApps(ctx);
        managed.add(clean);
        Set<String> prot = getProtectedApps(ctx);
        if (enableProtection) prot.add(clean);
        saveAppSets(ctx, managed, prot);
    }

    public static synchronized void removeManagedApp(Context ctx, String pkg) {
        if (pkg == null) return;
        String clean = pkg.trim();
        Set<String> managed = getManagedApps(ctx);
        managed.remove(clean);
        Set<String> prot = getProtectedApps(ctx);
        prot.remove(clean);
        saveAppSets(ctx, managed, prot);
    }

    public static synchronized void setAppProtected(Context ctx, String pkg, boolean protect) {
        if (pkg == null || pkg.trim().isEmpty()) return;
        String clean = pkg.trim();
        Set<String> managed = getManagedApps(ctx);
        if (protect) managed.add(clean);
        Set<String> prot = getProtectedApps(ctx);
        if (protect) prot.add(clean);
        else prot.remove(clean);
        saveAppSets(ctx, managed, prot);
    }

    public static synchronized void clearProtectedApps(Context ctx) {
        Set<String> managed = getManagedApps(ctx);
        prefs(ctx).edit()
            .putBoolean(KEY_ALL_APPS_MODE, false)
            .putBoolean(KEY_MANAGED_INIT, true)
            .putString(KEY_MANAGED_CSV, String.join(",", managed))
            .putString(KEY_PROTECTED_CSV, "")
            .putString(KEY_TARGET, "")
            .commit();
    }

    public static synchronized void protectOnlyApp(Context ctx, String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) return;
        String clean = pkg.trim();
        Set<String> managed = getManagedApps(ctx);
        managed.add(clean);
        Set<String> prot = new LinkedHashSet<>();
        prot.add(clean);
        prefs(ctx).edit().putBoolean(KEY_ALL_APPS_MODE, false).commit();
        saveAppSets(ctx, managed, prot);
    }

    public static synchronized boolean isAppManaged(Context ctx, String pkg) {
        return getManagedApps(ctx).contains(pkg);
    }

    public static synchronized boolean isAppProtected(Context ctx, String pkg) {
        return getProtectedApps(ctx).contains(pkg);
    }

    private static void saveAppSets(Context ctx, Set<String> managed, Set<String> prot) {
        prefs(ctx).edit()
            .putBoolean(KEY_MANAGED_INIT, true)
            .putString(KEY_MANAGED_CSV, String.join(",", managed))
            .putString(KEY_PROTECTED_CSV, String.join(",", prot))
            .putString(KEY_TARGET, String.join(",", prot))
            .commit();
    }

    /** Legacy compatibility string used by CLI intents or service extras. */
    public static String getTargetPackage(Context ctx) {
        if (isAllAppsMode(ctx)) return "*";
        Set<String> prot = getProtectedApps(ctx);
        return prot.isEmpty() ? "" : String.join(",", prot);
    }

    public static void setTargetPackage(Context ctx, String pkg) {
        if (pkg == null) return;
        String trimmed = pkg.trim();
        if ("*".equals(trimmed)) {
            setAllAppsMode(ctx, true);
            return;
        }
        setAllAppsMode(ctx, false);
        Set<String> managed = getManagedApps(ctx);
        Set<String> prot = getProtectedApps(ctx);
        for (String p : trimmed.split("[,;\\s]+")) {
            String s = p.trim();
            if (!s.isEmpty()) {
                managed.add(s);
                prot.add(s);
            }
        }
        saveAppSets(ctx, managed, prot);
    }

    public static synchronized Set<String> getUserSafeApps(Context ctx) {
        ensureMigrated(ctx);
        return parseCsv(prefs(ctx).getString(KEY_SAFE_CSV, ""));
    }

    public static synchronized void setUserSafeApp(Context ctx, String pkg, boolean safe) {
        if (pkg == null) return;
        Set<String> s = getUserSafeApps(ctx);
        if (safe) s.add(pkg.trim());
        else s.remove(pkg.trim());
        prefs(ctx).edit().putString(KEY_SAFE_CSV, String.join(",", s)).commit();
    }

    public static List<String> getPatterns(Context ctx) {
        SharedPreferences sp = prefs(ctx);
        String raw = sp.getString(KEY_RULES, null);
        if (raw == null || raw.trim().isEmpty()) {
            if (sp.getInt(KEY_RULES_VER, 0) < RULES_VER_CURRENT) {
                sp.edit().putInt(KEY_RULES_VER, RULES_VER_CURRENT).apply();
            }
            return new ArrayList<>(DEFAULT_PATTERNS);
        }
        List<String> out = new ArrayList<>();
        for (String line : raw.split("\n")) {
            String trimmed = line.trim().toLowerCase(Locale.ROOT);
            if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                out.add(trimmed);
            }
        }
        if (sp.getInt(KEY_RULES_VER, 0) < RULES_VER_CURRENT) {
            Set<String> allow = getAllowDomains(ctx);
            boolean added = false;
            for (String def : DEFAULT_PATTERNS) {
                if (!out.contains(def) && !allow.contains(def)) {
                    out.add(def);
                    added = true;
                }
            }
            SharedPreferences.Editor ed = sp.edit().putInt(KEY_RULES_VER, RULES_VER_CURRENT);
            if (added) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < out.size(); i++) {
                    if (i > 0) sb.append('\n');
                    sb.append(out.get(i));
                }
                ed.putString(KEY_RULES, sb.toString());
            }
            ed.apply();
        }
        return out;
    }

    public static String getPatternsText(Context ctx) {
        List<String> list = getPatterns(ctx);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(list.get(i));
        }
        return sb.toString();
    }

    public static void setPatternsText(Context ctx, String text) {
        prefs(ctx).edit().putString(KEY_RULES, text == null ? "" : text).apply();
    }

    public static void addBlockDomain(Context ctx, String domain) {
        if (domain == null || domain.trim().isEmpty()) return;
        String clean = domain.trim().toLowerCase(Locale.ROOT);
        removeAllowDomain(ctx, clean);
        List<String> list = getPatterns(ctx);
        if (!list.contains(clean)) {
            list.add(0, clean);
            setPatternsText(ctx, String.join("\n", list));
        }
    }

    public static void removeBlockDomain(Context ctx, String domain) {
        if (domain == null) return;
        String clean = domain.trim().toLowerCase(Locale.ROOT);
        List<String> list = getPatterns(ctx);
        if (list.remove(clean)) {
            setPatternsText(ctx, String.join("\n", list));
        }
    }

    public static synchronized Set<String> getAllowDomains(Context ctx) {
        ensureMigrated(ctx);
        return parseCsv(prefs(ctx).getString(KEY_ALLOW_CSV, ""));
    }

    public static synchronized void addAllowDomain(Context ctx, String domain) {
        if (domain == null || domain.trim().isEmpty()) return;
        String clean = domain.trim().toLowerCase(Locale.ROOT);
        Set<String> allow = getAllowDomains(ctx);
        allow.add(clean);
        prefs(ctx).edit().putString(KEY_ALLOW_CSV, String.join(",", allow)).commit();
    }

    public static synchronized void removeAllowDomain(Context ctx, String domain) {
        if (domain == null) return;
        String clean = domain.trim().toLowerCase(Locale.ROOT);
        Set<String> allow = getAllowDomains(ctx);
        if (allow.remove(clean)) {
            prefs(ctx).edit().putString(KEY_ALLOW_CSV, String.join(",", allow)).commit();
        }
    }

    public static boolean isAllowedOverride(String host, Set<String> allowSet) {
        if (host == null || allowSet == null || allowSet.isEmpty()) return false;
        String h = normalizeHost(host);
        for (String a : allowSet) {
            if (hostMatches(h, a)) return true;
        }
        return false;
    }

    public static boolean isBlocked(String host, List<String> patterns) {
        return isBlocked(host, patterns, Collections.emptySet());
    }

    public static boolean isBlocked(String host, List<String> patterns, Set<String> allowSet) {
        if (host == null || host.isEmpty()) return false;
        if (isAllowedOverride(host, allowSet)) return false;
        String h = normalizeHost(host);
        for (String p : patterns) {
            if (hostMatches(h, p)) return true;
        }
        return false;
    }

    private static String normalizeHost(String host) {
        String h = host.trim().toLowerCase(Locale.ROOT);
        if (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        int colon = h.lastIndexOf(':');
        if (colon > 0 && h.indexOf(':') == colon && colon < h.length() - 1) {
            boolean digits = true;
            for (int i = colon + 1; i < h.length(); i++) {
                if (!Character.isDigit(h.charAt(i))) { digits = false; break; }
            }
            if (digits) h = h.substring(0, colon);
        }
        return h;
    }

    /**
     * A dotted pattern matches that domain and its subdomains only, so "ad.net" never blocks
     * "rad.networks.example". A bare token such as "appmetrica" keeps the old substring match,
     * and adblock-style "||ads.example.com^" / "*.example.com" entries are accepted too.
     */
    private static boolean hostMatches(String h, String rawPattern) {
        if (rawPattern == null) return false;
        String p = rawPattern.trim().toLowerCase(Locale.ROOT);
        if (p.isEmpty() || p.startsWith("#") || p.startsWith("!")) return false;
        if (p.startsWith("||")) p = p.substring(2);
        if (p.endsWith("^")) p = p.substring(0, p.length() - 1);
        if (p.isEmpty()) return false;
        if (p.startsWith("*.")) return h.endsWith(p.substring(1));
        if (p.indexOf('/') >= 0) return h.contains(p);
        if (p.indexOf('*') >= 0) return wildcardMatch(h, p);
        if (p.indexOf('.') >= 0) return h.equals(p) || h.endsWith("." + p);
        return h.contains(p);
    }

    private static boolean wildcardMatch(String h, String p) {
        int star = p.indexOf('*');
        String head = p.substring(0, star);
        String tail = p.substring(star + 1);
        if (head.isEmpty()) return h.endsWith(tail);
        return h.startsWith(head) && h.endsWith(tail) && h.length() >= head.length() + tail.length();
    }
}
