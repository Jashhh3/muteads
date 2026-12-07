package com.muteads.local;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import com.muteads.local.data.ApkTrackerScanner;
import com.muteads.local.data.AppSafetyClassifier;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Detects newly downloaded apps, scans embedded trackers, and notifies user to inspect or protect. */
public class PackageInstallReceiver extends BroadcastReceiver {
    private static final String CHANNEL_ID = "muteads_new_apps";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_PACKAGE_ADDED.equals(intent.getAction())) return;
        if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return;
        if (!BlockRules.isNewAppAlertsEnabled(context)) return;

        Uri data = intent.getData();
        if (data == null) return;
        final String pkg = data.getSchemeSpecificPart();
        if (pkg == null || pkg.isEmpty() || pkg.equals(context.getPackageName())) return;

        final PendingResult pr = goAsync();
        final Context appCtx = context.getApplicationContext();
        final ExecutorService exec = Executors.newSingleThreadExecutor();
        exec.submit(() -> {
            try {
                PackageManager pm = appCtx.getPackageManager();
                String label = pkg;
                try {
                    label = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
                } catch (Exception ignored) {}

                AppSafetyClassifier.SafetyCategory cat = AppSafetyClassifier.classify(appCtx, pkg, label);
                if (AppSafetyClassifier.isSensitive(cat)) {
                    // Never suggest ad-blocking Banking/Gov/Call apps.
                    return;
                }

                ApkTrackerScanner.ScanResult scan = ApkTrackerScanner.scanPackage(appCtx, pkg, true);
                if (scan.totalTrackers() == 0) return;

                NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm == null) return;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID, "New App Tracker Alerts", NotificationManager.IMPORTANCE_DEFAULT
                    );
                    nm.createNotificationChannel(ch);
                }

                Intent detail = new Intent(appCtx, AppDetailActivity.class);
                detail.putExtra(AppDetailActivity.EXTRA_PACKAGE, pkg);
                detail.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent pi = PendingIntent.getActivity(
                    appCtx, pkg.hashCode(), detail, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );

                String msg = scan.adSdks.size() + " ad SDK(s), "
                    + scan.analyticsSdks.size() + " analytics tracker(s). Tap to inspect & block.";
                Notification.Builder nb = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? new Notification.Builder(appCtx, CHANNEL_ID)
                    : new Notification.Builder(appCtx);
                Notification notif = nb
                    .setContentTitle("New app: " + label)
                    .setContentText(msg)
                    .setSmallIcon(R.drawable.ic_shield)
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build();
                nm.notify(2000 + Math.abs(pkg.hashCode() % 10000), notif);
            } finally {
                exec.shutdown();
                pr.finish();
            }
        });
    }
}
