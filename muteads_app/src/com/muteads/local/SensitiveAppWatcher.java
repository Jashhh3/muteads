package com.muteads.local;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;

import com.muteads.local.data.AppSafetyClassifier;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Monitors foreground app switches (via standard Usage Access when enabled) and temporarily
 * tears down tun0 whenever a Banking, UPI, or Government app is in the foreground so
 * OS-level TRANSPORT_VPN checks never trigger.
 */
public final class SensitiveAppWatcher {
    private static ScheduledExecutorService scheduler;
    private static long lastLeaveSensitiveMs = 0L;
    private static String lastForegroundPkg = "";

    private SensitiveAppWatcher() {}

    public static boolean hasUsageStatsPermission(Context ctx) {
        try {
            AppOpsManager appOps = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            if (appOps == null) return false;
            int mode = appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                ctx.getPackageName()
            );
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void openUsageAccessSettings(Context ctx) {
        Intent i = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
    }

    public static synchronized void startWatching(Context appCtx) {
        if (scheduler != null) return;
        if (!hasUsageStatsPermission(appCtx)) return;
        scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleWithFixedDelay(() -> poll(appCtx), 1500, 1500, TimeUnit.MILLISECONDS);
    }

    public static synchronized void stopWatching() {
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
        lastForegroundPkg = "";
        lastLeaveSensitiveMs = 0L;
    }

    private static void poll(Context ctx) {
        try {
            if (!BlockRules.isSmartAutoPauseEnabled(ctx) || !hasUsageStatsPermission(ctx)) return;
            if (!MuteAdsVpnService.isRunning.get() && !MuteAdsVpnService.isPausedForSensitive.get()) return;

            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isInteractive()) return;

            UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm == null) return;

            long now = System.currentTimeMillis();
            UsageEvents events = usm.queryEvents(now - 6000, now);
            UsageEvents.Event evt = new UsageEvents.Event();
            String latestPkg = lastForegroundPkg;
            while (events.hasNextEvent()) {
                events.getNextEvent(evt);
                if (evt.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) {
                    latestPkg = evt.getPackageName();
                }
            }
            if (latestPkg == null || latestPkg.isEmpty()) return;
            lastForegroundPkg = latestPkg;

            AppSafetyClassifier.SafetyCategory cat = AppSafetyClassifier.classify(ctx, latestPkg, null);
            boolean isBankOrGov = (cat == AppSafetyClassifier.SafetyCategory.BANK_PAYMENT
                || cat == AppSafetyClassifier.SafetyCategory.GOVERNMENT);

            if (isBankOrGov) {
                lastLeaveSensitiveMs = 0L;
                if (MuteAdsVpnService.isRunning.get() && !MuteAdsVpnService.isPausedForSensitive.get()) {
                    String appName = resolveLabel(ctx, latestPkg);
                    Intent pause = new Intent(ctx, MuteAdsVpnService.class);
                    pause.setAction(MuteAdsVpnService.ACTION_PAUSE_SENSITIVE);
                    pause.putExtra(MuteAdsVpnService.EXTRA_APP_NAME, appName);
                    ctx.startForegroundService(pause);
                }
            } else if (MuteAdsVpnService.isPausedForSensitive.get()) {
                if (lastLeaveSensitiveMs == 0L) {
                    lastLeaveSensitiveMs = now;
                } else if (now - lastLeaveSensitiveMs >= 3000L) {
                    lastLeaveSensitiveMs = 0L;
                    Intent resume = new Intent(ctx, MuteAdsVpnService.class);
                    resume.setAction(MuteAdsVpnService.ACTION_RESUME_SENSITIVE);
                    ctx.startForegroundService(resume);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static String resolveLabel(Context ctx, String pkg) {
        try {
            PackageManager pm = ctx.getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return pkg;
        }
    }
}
