package com.muteads.local;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class BlockRules {
    private static final String PREFS = "muteads_prefs";
    private static final String KEY_TARGET = "target_pkg";
    private static final String KEY_RULES = "block_rules";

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
        "pangle.io",
        "tiktokpangle",
        "pglstatp.com",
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
        "branch.io"
    );

    private BlockRules() {}

    public static String getTargetPackage(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return sp.getString(KEY_TARGET, DEFAULT_TARGET);
    }

    public static void setTargetPackage(Context ctx, String pkg) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TARGET, pkg == null ? DEFAULT_TARGET : pkg.trim())
            .apply();
    }

    public static List<String> getPatterns(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_RULES, null);
        if (raw == null || raw.trim().isEmpty()) {
            return new ArrayList<>(DEFAULT_PATTERNS);
        }
        List<String> out = new ArrayList<>();
        for (String line : raw.split("\n")) {
            String trimmed = line.trim().toLowerCase(Locale.ROOT);
            if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                out.add(trimmed);
            }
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
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RULES, text == null ? "" : text)
            .apply();
    }

    public static boolean isBlocked(String host, List<String> patterns) {
        if (host == null || host.isEmpty()) return false;
        String h = host.toLowerCase(Locale.ROOT);
        for (String p : patterns) {
            if (h.equals(p) || h.endsWith("." + p) || h.contains(p)) {
                return true;
            }
        }
        return false;
    }
}
