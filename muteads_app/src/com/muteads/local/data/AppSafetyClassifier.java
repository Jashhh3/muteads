package com.muteads.local.data;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import com.muteads.local.BlockRules;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Classifies sensitive Banking, UPI/Payment, Government, and Call/Telecom packages so MuteAds
 * never breaks logins, SIM-binding, biometric checks, or phone calls.
 */
public final class AppSafetyClassifier {
    public enum SafetyCategory {
        STANDARD,
        BANK_PAYMENT,
        GOVERNMENT,
        CALL_TELECOM
    }

    private static final List<String> BANK_KEYWORDS = Arrays.asList(
        "npci", "bhim", "phonepe", "paisa", "paytm", "cred.club", "mobikwik", "freecharge",
        "hdfc", "icici", "sbi.", ".sbi", "yono", "axisbank", "axis.mobile", "kotak",
        "canara", "bankofbaroda", "bobibanking", "indusind", "yesbank", "idfc", "pnb",
        "unionbank", "federalbank", "rbl", "bandhan", "hsbc", "citibank", "chase",
        "wellsfargo", "bankofamerica", "barclays", "revolut", "paypal", "venmo", "zelle",
        "cashapp", "gpay", "wallet", "banking", "netbanking", "mobilebanking", "upi",
        "groww", "zerodha", "kite", "upstox", "angelbroking"
    );

    private static final List<String> GOV_KEYWORDS = Arrays.asList(
        "digilocker", "maadhaar", "uidai", "umang", "irctc", "parivahan", "mparivahan",
        "incometax", "epfo", "passportseva", "aarogya", "cowin", "mygov", "echallan",
        "nic.in", "gov.in", "gov.", ".gov", "fastag", "postinfo", "indiapost",
        "irs.", "usps", "hmrc", "govuk"
    );

    private static final List<String> CALL_TELECOM_KEYWORDS = Arrays.asList(
        "com.android.dialer", "com.google.android.dialer", "com.android.server.telecom",
        "com.android.phone", "com.android.incallui", "com.oplus.dialer", "com.coloros.dialer",
        "com.samsung.android.dialer", "com.miui.dialer", "com.whatsapp", "org.telegram",
        "org.thoughtcrime.securesms", "com.viber", "com.skype", "com.truecaller",
        "ims", "telephony", "telecom", "carrierconfig"
    );

    private AppSafetyClassifier() {}

    public static SafetyCategory classify(Context ctx, String pkg, String label) {
        if (pkg == null) return SafetyCategory.STANDARD;
        String p = pkg.toLowerCase(Locale.ROOT);
        String l = label == null ? "" : label.toLowerCase(Locale.ROOT);

        if (BlockRules.getUserSafeApps(ctx).contains(pkg)) {
            return SafetyCategory.BANK_PAYMENT;
        }
        for (String k : CALL_TELECOM_KEYWORDS) {
            if (p.equals(k) || p.contains(k)) return SafetyCategory.CALL_TELECOM;
        }
        for (String k : GOV_KEYWORDS) {
            if (p.contains(k) || l.contains("digilocker") || l.contains("aadhaar")
                || l.contains("parivahan") || l.contains("umang")) {
                return SafetyCategory.GOVERNMENT;
            }
        }
        for (String k : BANK_KEYWORDS) {
            if (p.contains(k) || l.contains("bank") || l.contains("upi") || l.contains("bhim")) {
                return SafetyCategory.BANK_PAYMENT;
            }
        }
        return SafetyCategory.STANDARD;
    }

    public static boolean isSensitive(SafetyCategory cat) {
        return cat != SafetyCategory.STANDARD;
    }

    public static String badgeText(SafetyCategory cat) {
        switch (cat) {
            case BANK_PAYMENT: return "Bank Safe";
            case GOVERNMENT: return "Gov Safe";
            case CALL_TELECOM: return "Call Safe";
            default: return "";
        }
    }

    /** Returns every installed sensitive package so Auto-Pause and global mode keep them safe. */
    public static Set<String> getAllSensitivePackages(Context ctx) {
        Set<String> out = new HashSet<>(BlockRules.getUserSafeApps(ctx));
        PackageManager pm = ctx.getPackageManager();
        List<ApplicationInfo> apps = pm.getInstalledApplications(PackageManager.MATCH_ALL);
        for (ApplicationInfo ai : apps) {
            if (ai.packageName.equals(ctx.getPackageName())) continue;
            SafetyCategory c = classify(ctx, ai.packageName, null);
            if (isSensitive(c)) {
                out.add(ai.packageName);
            }
        }
        return out;
    }

    public static List<String> getInstalledSensitivePackageList(Context ctx) {
        return new ArrayList<>(getAllSensitivePackages(ctx));
    }
}
