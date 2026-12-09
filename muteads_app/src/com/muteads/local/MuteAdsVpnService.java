package com.muteads.local;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.ProxyInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.system.OsConstants;
import android.util.Log;

import com.muteads.local.data.AppCatalog;
import com.muteads.local.data.AppSafetyClassifier;
import com.muteads.local.data.TrackerStore;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class MuteAdsVpnService extends VpnService {
    private static final String TAG = "MuteAdsVPN";
    private static final String CHANNEL_ID = "muteads_vpn_channel";
    private static final int NOTIF_ID = 1001;

    public static final String ACTION_START = "com.muteads.local.START";
    public static final String ACTION_STOP = "com.muteads.local.STOP";
    public static final String ACTION_RELOAD = "com.muteads.local.RELOAD";
    public static final String ACTION_PAUSE_SENSITIVE = "com.muteads.local.PAUSE_SENSITIVE";
    public static final String ACTION_RESUME_SENSITIVE = "com.muteads.local.RESUME_SENSITIVE";
    public static final String EXTRA_TARGET = "target_pkg";
    public static final String EXTRA_APP_NAME = "sensitive_app_name";

    public static final AtomicBoolean isRunning = new AtomicBoolean(false);
    public static final AtomicBoolean isPausedForSensitive = new AtomicBoolean(false);
    public static final AtomicInteger blockedCount = new AtomicInteger(0);
    public static final AtomicInteger allowedCount = new AtomicInteger(0);
    private static volatile String activeTarget = "";
    private static volatile String pausedReasonApp = "";

    private ParcelFileDescriptor vpnInterface;
    private ServerSocket proxyServer;
    private TunForwarder tunForwarder;
    private ExecutorService proxyExecutor;
    private ExecutorService relayExecutor;
    private ConnectivityManager cm;
    private volatile List<String> patterns = new ArrayList<>();
    private volatile Set<String> allowSet = new LinkedHashSet<>();
    private volatile Set<String> protectedSnapshot = new LinkedHashSet<>();
    private volatile boolean runningAllMode = false;
    private volatile Thread acceptThread;

    public static void recordBlocked(String pkg, String host, String transport) {
        blockedCount.incrementAndGet();
        TrackerStore.record(pkg, host, true, transport);
        Log.i(TAG, "BLOCK [" + pkg + "] " + host);
    }

    public static void recordAllowed(String pkg, String host, String transport) {
        allowedCount.incrementAndGet();
        TrackerStore.record(pkg, host, false, transport);
        Log.i(TAG, "ALLOW [" + pkg + "] " + host);
    }

    public static String getActiveTarget() {
        return activeTarget;
    }

    public static String getPausedReasonApp() {
        return pausedReasonApp;
    }

    /** Called by UI when user enables/disables protection for an individual app or updates rules. */
    public static void syncState(Context ctx) {
        boolean allMode = BlockRules.isAllAppsMode(ctx);
        Set<String> prot = BlockRules.getProtectedApps(ctx);
        if (!allMode && prot.isEmpty()) {
            isPausedForSensitive.set(false);
            pausedReasonApp = "";
            Intent stop = new Intent(ctx, MuteAdsVpnService.class);
            stop.setAction(ACTION_STOP);
            ctx.startService(stop);
            return;
        }
        if (VpnService.prepare(ctx) == null && (isRunning.get() || isPausedForSensitive.get())) {
            Intent reload = new Intent(ctx, MuteAdsVpnService.class);
            reload.setAction(ACTION_START);
            ctx.startForegroundService(reload);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        String action = intent != null ? intent.getAction() : ACTION_START;

        if (ACTION_STOP.equals(action)) {
            shutdownCompletely();
            return START_NOT_STICKY;
        }

        if (ACTION_PAUSE_SENSITIVE.equals(action)) {
            pausedReasonApp = intent.getStringExtra(EXTRA_APP_NAME);
            if (pausedReasonApp == null) pausedReasonApp = "Banking / Gov App";
            isPausedForSensitive.set(true);
            stopVpn();
            startForegroundNotification("Paused safely while using " + pausedReasonApp);
            MuteAdsTileService.refreshTile(this);
            return START_NOT_STICKY;
        }

        if (ACTION_RESUME_SENSITIVE.equals(action)) {
            isPausedForSensitive.set(false);
            pausedReasonApp = "";
        }

        if (intent != null && intent.hasExtra(EXTRA_TARGET)) {
            String extra = intent.getStringExtra(EXTRA_TARGET);
            if (extra != null && !extra.trim().isEmpty()) {
                BlockRules.setTargetPackage(this, extra.trim());
            }
        }

        isPausedForSensitive.set(false);
        pausedReasonApp = "";
        patterns = BlockRules.getPatterns(this);
        allowSet = BlockRules.getAllowDomains(this);

        boolean allMode = BlockRules.isAllAppsMode(this);
        Set<String> prot = BlockRules.getProtectedApps(this);
        if (!allMode && prot.isEmpty()) {
            shutdownCompletely();
            return START_NOT_STICKY;
        }

        if (ACTION_RELOAD.equals(action) && isRunning.get() && tunForwarder != null
            && allMode == runningAllMode && prot.equals(protectedSnapshot)) {
            tunForwarder.updateRules(patterns, allowSet);
            return START_NOT_STICKY;
        }

        protectedSnapshot = prot;
        activeTarget = allMode ? "*" : String.join(",", prot);
        String notifSummary = allMode
            ? "Protecting all apps (calls, banks & gov bypassed)"
            : "Protecting " + prot.size() + (prot.size() == 1 ? " app" : " apps");
        startForegroundNotification(notifSummary);

        startVpn(allMode, prot);
        if (BlockRules.isSmartAutoPauseEnabled(this)) {
            SensitiveAppWatcher.startWatching(getApplicationContext());
        } else {
            SensitiveAppWatcher.stopWatching();
        }
        MuteAdsTileService.refreshTile(this);
        return START_NOT_STICKY;
    }

    private void shutdownCompletely() {
        isPausedForSensitive.set(false);
        pausedReasonApp = "";
        SensitiveAppWatcher.stopWatching();
        stopVpn();
        try { stopForeground(true); } catch (Throwable ignored) {}
        stopSelf();
        AppCatalog.trimMemory();
        MuteAdsTileService.refreshTile(this);
    }

    @Override
    public void onRevoke() {
        shutdownCompletely();
        super.onRevoke();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        if (!isRunning.get() && !isPausedForSensitive.get()) {
            shutdownCompletely();
        }
        super.onTaskRemoved(rootIntent);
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
            .setContentTitle(isPausedForSensitive.get() ? "MuteAds Paused (Bank/Gov Safe)" : "MuteAds Active")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentIntent(pi)
            .setOngoing(true)
            .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, notif);
        }
    }

    /**
     * Hand the tunnel the DNS servers the phone is actually using, so apps keep resolving on
     * networks that block or filter public resolvers. Falls back to public IPv4 resolvers.
     */
    private void addUpstreamDns(Builder builder) {
        int added = 0;
        try {
            LinkProperties lp = cm == null ? null : cm.getLinkProperties(cm.getActiveNetwork());
            if (lp != null) {
                for (InetAddress dns : lp.getDnsServers()) {
                    if (dns == null || !(dns instanceof Inet4Address) || isRestrictedAddress(dns)) continue;
                    try {
                        builder.addDnsServer(dns);
                        added++;
                    } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable ignored) {}
        if (added == 0) {
            builder.addDnsServer("1.1.1.1");
            builder.addDnsServer("8.8.8.8");
        }
    }

    private synchronized void startVpn(boolean allMode, Set<String> prot) {
        stopVpn();
        try {
            proxyServer = new ServerSocket(0, 128, InetAddress.getByName("127.0.0.1"));
            int port = proxyServer.getLocalPort();

            Builder builder = new Builder();
            builder.setSession("MuteAds");
            builder.setMtu(1500);
            builder.addAddress("10.10.0.2", 32);
            builder.addRoute("0.0.0.0", 0);
            builder.addAddress("fd00:10::2", 128);
            builder.addRoute("::", 0);
            addUpstreamDns(builder);

            if (allMode) {
                try {
                    builder.addDisallowedApplication(getPackageName());
                } catch (Exception ignored) {}
                // Always exclude Banking, UPI, Government, and Call/Telecom packages in global mode.
                for (String sensitive : AppSafetyClassifier.getAllSensitivePackages(this)) {
                    try {
                        builder.addDisallowedApplication(sensitive);
                    } catch (Exception ignored) {}
                }
            } else {
                int added = 0;
                for (String pkg : prot) {
                    if (pkg == null || pkg.isEmpty() || pkg.equals(getPackageName())) continue;
                    try {
                        builder.addAllowedApplication(pkg);
                        added++;
                    } catch (Exception e) {
                        Log.w(TAG, "Target package not found: " + pkg, e);
                    }
                }
                if (added == 0) {
                    Log.w(TAG, "No valid target packages to filter");
                    proxyServer.close();
                    proxyServer = null;
                    return;
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setHttpProxy(ProxyInfo.buildDirectProxy("127.0.0.1", port));
            }

            vpnInterface = builder.establish();
            if (vpnInterface == null) {
                Log.e(TAG, "Failed to establish VPN interface (permission missing?)");
                stopVpn();
                return;
            }

            runningAllMode = allMode;
            isRunning.set(true);
            tunForwarder = new TunForwarder(
                this, vpnInterface, patterns, allowSet, cm, getPackageManager(), prot
            );
            tunForwarder.start();
            ThreadPoolExecutor pool = new ThreadPoolExecutor(
                2, 64, 20L, TimeUnit.SECONDS, new SynchronousQueue<>(),
                new ThreadPoolExecutor.AbortPolicy()
            );
            pool.allowCoreThreadTimeOut(true);
            proxyExecutor = pool;
            ThreadPoolExecutor rPool = new ThreadPoolExecutor(
                2, 128, 20L, TimeUnit.SECONDS, new SynchronousQueue<>(),
                new ThreadPoolExecutor.AbortPolicy()
            );
            rPool.allowCoreThreadTimeOut(true);
            relayExecutor = rPool;
            Thread t = new Thread(this::acceptLoop, "MuteAdsProxyAccept");
            t.setDaemon(true);
            acceptThread = t;
            t.start();
            Log.i(TAG, "MuteAds started (TUN + proxy 127.0.0.1:" + port + ") target=" + activeTarget);
        } catch (Exception e) {
            Log.e(TAG, "Error starting MuteAds", e);
            stopVpn();
        }
    }

    /**
     * Best-effort attribution of a proxy client to an app.
     *
     * Never returns null: the proxy only listens on loopback, so anything that reaches it is
     * an app on this device. Closing the socket on an unresolved owner (loopback lookups fail
     * on many devices) made every protected app hang at launch, because the app sends all of
     * its HTTPS traffic through this proxy once the VPN sets it as the HTTP proxy.
     */
    private String resolveAuthorizedProxyOwner(Socket client) {
        String fallback = protectedSnapshot.isEmpty() ? "protected.app" : protectedSnapshot.iterator().next();
        if (cm == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return fallback;
        if (!(client.getLocalSocketAddress() instanceof InetSocketAddress)
            || !(client.getRemoteSocketAddress() instanceof InetSocketAddress)) {
            return fallback;
        }
        InetSocketAddress local = (InetSocketAddress) client.getLocalSocketAddress();
        InetSocketAddress remote = (InetSocketAddress) client.getRemoteSocketAddress();
        int uid = connectionOwnerUid(local, remote);
        if (uid <= 0) uid = connectionOwnerUid(remote, local);
        if (uid > 0 && uid != Process.myUid()) {
            String[] pkgs = getPackageManager().getPackagesForUid(uid);
            if (pkgs != null && pkgs.length > 0) {
                for (String p : pkgs) {
                    if (protectedSnapshot.contains(p)) return p;
                }
                return pkgs[0];
            }
        }
        return fallback;
    }

    private int connectionOwnerUid(InetSocketAddress local, InetSocketAddress remote) {
        try {
            return cm.getConnectionOwnerUid(OsConstants.IPPROTO_TCP, local, remote);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static boolean isRestrictedAddress(InetAddress addr) {
        return addr == null || addr.isAnyLocalAddress() || addr.isLoopbackAddress()
            || addr.isLinkLocalAddress() || addr.isMulticastAddress();
    }

    private void acceptLoop() {
        while (isRunning.get() && proxyServer != null && !proxyServer.isClosed()) {
            try {
                Socket client = proxyServer.accept();
                if (proxyExecutor != null && !proxyExecutor.isShutdown()) {
                    try {
                        proxyExecutor.submit(() -> handleProxyClient(client));
                    } catch (RejectedExecutionException rej) {
                        closeQuietly(client);
                    }
                } else {
                    client.close();
                }
            } catch (IOException e) {
                if (isRunning.get()) {
                    Log.w(TAG, "Proxy accept stopped: " + e.getMessage());
                }
                break;
            }
        }
    }

    private void handleProxyClient(Socket client) {
        Socket remote = null;
        Future<?> upFuture = null;
        try {
            client.setSoTimeout(60000);
            String ownerPkg = resolveAuthorizedProxyOwner(client);
            if (ownerPkg == null) {
                client.close();
                return;
            }
            BufferedInputStream in = new BufferedInputStream(client.getInputStream());
            OutputStream out = client.getOutputStream();

            byte[] headerBytes = readHeaders(in);
            if (headerBytes == null || headerBytes.length == 0) {
                client.close();
                return;
            }
            if (headerBytes.length > 32768) {
                out.write("HTTP/1.1 431 Request Header Fields Too Large\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    .getBytes(StandardCharsets.US_ASCII));
                out.flush();
                client.close();
                return;
            }
            String headerStr = new String(headerBytes, StandardCharsets.ISO_8859_1);
            int lineEnd = headerStr.indexOf("\r\n");
            String firstLine = lineEnd > 0 ? headerStr.substring(0, lineEnd) : headerStr;
            String[] parts = firstLine.split(" ");
            if (parts.length < 2) {
                client.close();
                return;
            }

            String method = parts[0].toUpperCase();
            String target = parts[1];
            String host = null;
            int port;

            if ("CONNECT".equals(method)) {
                int colon = target.lastIndexOf(':');
                host = colon > 0 ? target.substring(0, colon) : target;
                if (host.startsWith("[") && host.endsWith("]")) {
                    host = host.substring(1, host.length() - 1);
                }
                port = colon > 0 ? parsePort(target.substring(colon + 1), 443) : 443;
            } else {
                try {
                    URI uri = URI.create(target);
                    host = uri.getHost();
                    port = uri.getPort() > 0 ? uri.getPort() : 80;
                } catch (Exception ignored) {
                    port = 80;
                }
                if (host == null) {
                    host = extractHostHeader(headerStr);
                }
            }

            if (host == null || host.isEmpty() || port < 1 || port > 65535) {
                client.close();
                return;
            }
            if ("127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host) || "::1".equals(host)) {
                out.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    .getBytes(StandardCharsets.US_ASCII));
                out.flush();
                client.close();
                return;
            }

            if (BlockRules.isBlocked(host, patterns, allowSet)) {
                blockedCount.incrementAndGet();
                TrackerStore.record(ownerPkg, host, true, "PROXY_403");
                Log.i(TAG, "PROXY_BLOCK [" + ownerPkg + "] " + host);
                out.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    .getBytes(StandardCharsets.US_ASCII));
                out.flush();
                client.close();
                return;
            }

            InetAddress[] candidates = InetAddress.getAllByName(host);
            List<InetAddress> ordered = new ArrayList<>();
            for (InetAddress a : candidates) {
                if (!isRestrictedAddress(a) && (a instanceof Inet4Address)) {
                    ordered.add(a);
                }
            }
            for (InetAddress a : candidates) {
                if (!isRestrictedAddress(a) && !(a instanceof Inet4Address)) {
                    ordered.add(a);
                }
            }
            if (ordered.isEmpty()) {
                out.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    .getBytes(StandardCharsets.US_ASCII));
                out.flush();
                client.close();
                return;
            }

            allowedCount.incrementAndGet();
            TrackerStore.record(ownerPkg, host, false, "PROXY_OK");
            Log.i(TAG, "PROXY_ALLOW [" + ownerPkg + "] " + host);

            IOException lastConnErr = null;
            int tries = Math.min(ordered.size(), 3);
            for (int i = 0; i < tries; i++) {
                Socket candidateSock = new Socket();
                protect(candidateSock);
                try {
                    candidateSock.connect(new InetSocketAddress(ordered.get(i), port), 4500);
                    candidateSock.setSoTimeout(60000);
                    remote = candidateSock;
                    break;
                } catch (IOException ex) {
                    lastConnErr = ex;
                    closeQuietly(candidateSock);
                }
            }
            if (remote == null) {
                out.write("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    .getBytes(StandardCharsets.US_ASCII));
                out.flush();
                if (lastConnErr != null) throw lastConnErr;
                return;
            }

            if ("CONNECT".equals(method)) {
                out.write("HTTP/1.1 200 Connection Established\r\n\r\n"
                    .getBytes(StandardCharsets.US_ASCII));
                out.flush();
            } else {
                remote.getOutputStream().write(headerBytes);
                remote.getOutputStream().flush();
            }

            final Socket rFinal = remote;
            ExecutorService relExec = relayExecutor;
            if (relExec != null && !relExec.isShutdown()) {
                upFuture = relExec.submit(() -> relay(in, rFinal));
            }
            relay(remote.getInputStream(), client);
            if (upFuture != null) {
                try { upFuture.get(500, TimeUnit.MILLISECONDS); } catch (Exception ignored) {}
            }
        } catch (Exception e) {
            Log.w(TAG, "PROXY_ERR: " + e.getMessage());
        } finally {
            if (upFuture != null) upFuture.cancel(true);
            closeQuietly(client);
            closeQuietly(remote);
        }
    }

    private static byte[] readHeaders(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int prev3 = 0, prev2 = 0, prev1 = 0, b;
        while ((b = in.read()) != -1) {
            buf.write(b);
            if (prev3 == '\r' && prev2 == '\n' && prev1 == '\r' && b == '\n') {
                return buf.toByteArray();
            }
            if (buf.size() > 32768) {
                return buf.toByteArray();
            }
            prev3 = prev2;
            prev2 = prev1;
            prev1 = b;
        }
        return buf.size() > 0 ? buf.toByteArray() : null;
    }

    private static String extractHostHeader(String headers) {
        for (String line : headers.split("\r\n")) {
            if (line.regionMatches(true, 0, "Host:", 0, 5)) {
                String v = line.substring(5).trim();
                int idx = v.indexOf(':');
                return idx > 0 ? v.substring(0, idx) : v;
            }
        }
        return null;
    }

    private static int parsePort(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    private static void relay(InputStream in, Socket dst) {
        try {
            OutputStream out = dst.getOutputStream();
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
                out.flush();
            }
        } catch (IOException ignored) {
        } finally {
            try { dst.shutdownOutput(); } catch (Exception ignored) {}
        }
    }

    private static void closeQuietly(Socket s) {
        if (s != null) {
            try { s.close(); } catch (Exception ignored) {}
        }
    }

    private synchronized void stopVpn() {
        isRunning.set(false);
        runningAllMode = false;
        if (tunForwarder != null) {
            tunForwarder.stop();
            tunForwarder = null;
        }
        if (proxyServer != null) {
            try { proxyServer.close(); } catch (Exception ignored) {}
            proxyServer = null;
        }
        if (acceptThread != null) {
            acceptThread.interrupt();
            acceptThread = null;
        }
        if (vpnInterface != null) {
            try { vpnInterface.close(); } catch (Exception ignored) {}
            vpnInterface = null;
        }
        if (proxyExecutor != null) {
            proxyExecutor.shutdownNow();
            proxyExecutor = null;
        }
        if (relayExecutor != null) {
            relayExecutor.shutdownNow();
            relayExecutor = null;
        }
    }

    @Override
    public void onDestroy() {
        SensitiveAppWatcher.stopWatching();
        stopVpn();
        MuteAdsTileService.refreshTile(this);
        super.onDestroy();
    }
}
