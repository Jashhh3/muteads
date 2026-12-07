package com.muteads.local;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class MuteAdsVpnService extends VpnService {
    private static final String TAG = "MuteAdsVPN";
    private static final String CHANNEL_ID = "muteads_vpn_channel";
    private static final int NOTIF_ID = 1001;

    public static final String ACTION_START = "com.muteads.local.START";
    public static final String ACTION_STOP = "com.muteads.local.STOP";
    public static final String EXTRA_TARGET = "target_pkg";

    public static final AtomicBoolean isRunning = new AtomicBoolean(false);
    public static final AtomicInteger blockedCount = new AtomicInteger(0);
    public static final AtomicInteger allowedCount = new AtomicInteger(0);
    private static final ArrayDeque<String> recentEvents = new ArrayDeque<>();
    private static String activeTarget = BlockRules.DEFAULT_TARGET;

    private ParcelFileDescriptor vpnInterface;
    private TunForwarder tunForwarder;
    private volatile List<String> patterns = new ArrayList<>();

    public static void recordBlocked(String host) {
        blockedCount.incrementAndGet();
        addEvent("BLOCK " + host);
        Log.i(TAG, "BLOCK " + host);
    }

    public static void recordAllowed(String host) {
        allowedCount.incrementAndGet();
        addEvent("ALLOW " + host);
        Log.i(TAG, "ALLOW " + host);
    }

    public static String getActiveTarget() {
        return activeTarget;
    }

    public static synchronized List<String> getRecentEvents() {
        return new ArrayList<>(recentEvents);
    }

    private static synchronized void addEvent(String evt) {
        recentEvents.addFirst(evt);
        while (recentEvents.size() > 40) {
            recentEvents.removeLast();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopVpn();
            stopSelf();
            return START_NOT_STICKY;
        }
        String target = intent != null ? intent.getStringExtra(EXTRA_TARGET) : null;
        if (target == null || target.trim().isEmpty()) {
            target = BlockRules.getTargetPackage(this);
        } else {
            BlockRules.setTargetPackage(this, target);
        }
        activeTarget = target.trim();
        patterns = BlockRules.getPatterns(this);
        startForegroundNotification("Filtering ads for " + activeTarget);
        startVpn(activeTarget);
        return START_STICKY;
    }

    private void startForegroundNotification(String text) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID, "MuteAds Filter", NotificationManager.IMPORTANCE_LOW
            );
            nm.createNotificationChannel(ch);
        }
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE
        );
        Notification.Builder nb = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(this, CHANNEL_ID)
            : new Notification.Builder(this);
        Notification notif = nb
            .setContentTitle("MuteAds Active")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(pi)
            .setOngoing(true)
            .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, notif);
        }
    }

    private synchronized void startVpn(String targetPkg) {
        stopVpn();
        try {
            Builder builder = new Builder();
            builder.setSession("MuteAds");
            builder.setMtu(1500);
            builder.addAddress("10.10.0.2", 32);
            builder.addRoute("0.0.0.0", 0);
            builder.addAddress("fd00:10::2", 128);
            builder.addRoute("::", 0);
            builder.addDnsServer("8.8.8.8");
            builder.addDnsServer("1.1.1.1");

            if ("*".equals(targetPkg)) {
                try {
                    builder.addDisallowedApplication(getPackageName());
                } catch (Exception ignored) {}
            } else {
                // Allow one or multiple comma/whitespace-separated packages so calls & other apps bypass VPN.
                int added = 0;
                for (String part : targetPkg.split("[,;\\s]+")) {
                    String pkg = part.trim();
                    if (pkg.isEmpty() || pkg.equals(getPackageName())) continue;
                    try {
                        builder.addAllowedApplication(pkg);
                        added++;
                    } catch (Exception e) {
                        Log.w(TAG, "Target package not found: " + pkg, e);
                    }
                }
                if (added == 0) {
                    Log.w(TAG, "No valid target packages added; defaulting to " + BlockRules.DEFAULT_TARGET);
                    try {
                        builder.addAllowedApplication(BlockRules.DEFAULT_TARGET);
                    } catch (Exception ignored) {}
                }
            }

            vpnInterface = builder.establish();
            if (vpnInterface == null) {
                Log.e(TAG, "Failed to establish VPN interface (permission missing?)");
                stopVpn();
                return;
            }

            isRunning.set(true);
            tunForwarder = new TunForwarder(this, vpnInterface, patterns);
            tunForwarder.start();
            addEvent("ACTIVE target=" + targetPkg);
            Log.i(TAG, "MuteAds started (IPv4+IPv6 TUN) for " + targetPkg);
        } catch (Exception e) {
            Log.e(TAG, "Error starting MuteAds", e);
            stopVpn();
        }
    }

    private synchronized void stopVpn() {
        isRunning.set(false);
        if (tunForwarder != null) {
            tunForwarder.stop();
            tunForwarder = null;
        }
        if (vpnInterface != null) {
            try { vpnInterface.close(); } catch (Exception ignored) {}
            vpnInterface = null;
        }
    }

    @Override
    public void onDestroy() {
        stopVpn();
        super.onDestroy();
    }
}
