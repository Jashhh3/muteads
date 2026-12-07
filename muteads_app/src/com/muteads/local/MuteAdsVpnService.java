package com.muteads.local;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.ProxyInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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
    private ServerSocket proxyServer;
    private TunForwarder tunForwarder;
    private ExecutorService proxyExecutor;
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
            // Local HTTP CONNECT proxy: returns HTTP 403 for blocked hosts so OkHttp-based
            // anti-adblock probers classify blocked probes as INCONCLUSIVE instead of ECONNRESET.
            proxyServer = new ServerSocket(0, 128, InetAddress.getByName("127.0.0.1"));
            int port = proxyServer.getLocalPort();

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

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setHttpProxy(ProxyInfo.buildDirectProxy("127.0.0.1", port));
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
            proxyExecutor = Executors.newCachedThreadPool();
            proxyExecutor.submit(this::acceptLoop);
            addEvent("ACTIVE port=" + port + " target=" + targetPkg);
            Log.i(TAG, "MuteAds started (TUN + proxy 127.0.0.1:" + port + ") for " + targetPkg);
        } catch (Exception e) {
            Log.e(TAG, "Error starting MuteAds", e);
            stopVpn();
        }
    }

    private void acceptLoop() {
        while (isRunning.get() && proxyServer != null && !proxyServer.isClosed()) {
            try {
                Socket client = proxyServer.accept();
                if (proxyExecutor != null && !proxyExecutor.isShutdown()) {
                    proxyExecutor.submit(() -> handleProxyClient(client));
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
        try {
            client.setSoTimeout(30000);
            BufferedInputStream in = new BufferedInputStream(client.getInputStream());
            OutputStream out = client.getOutputStream();

            byte[] headerBytes = readHeaders(in);
            if (headerBytes == null || headerBytes.length == 0) {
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

            if (host == null || host.isEmpty()) {
                client.close();
                return;
            }

            if (BlockRules.isBlocked(host, patterns)) {
                blockedCount.incrementAndGet();
                addEvent("BLOCK " + host);
                Log.i(TAG, "PROXY_BLOCK " + host);
                out.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    .getBytes(StandardCharsets.US_ASCII));
                out.flush();
                client.close();
                return;
            }

            allowedCount.incrementAndGet();
            addEvent("ALLOW " + host);
            Log.i(TAG, "PROXY_ALLOW " + host);

            remote = new Socket();
            protect(remote);
            remote.connect(new InetSocketAddress(host, port), 15000);
            remote.setSoTimeout(60000);

            if ("CONNECT".equals(method)) {
                out.write("HTTP/1.1 200 Connection Established\r\n\r\n"
                    .getBytes(StandardCharsets.US_ASCII));
                out.flush();
            } else {
                remote.getOutputStream().write(headerBytes);
                remote.getOutputStream().flush();
            }

            final Socket rFinal = remote;
            Thread t1 = new Thread(() -> relay(in, rFinal));
            t1.start();
            relay(remote.getInputStream(), client);
            t1.join(500);
        } catch (Exception e) {
            Log.w(TAG, "PROXY_ERR: " + e.getMessage());
        } finally {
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
        if (tunForwarder != null) {
            tunForwarder.stop();
            tunForwarder = null;
        }
        if (proxyServer != null) {
            try { proxyServer.close(); } catch (Exception ignored) {}
            proxyServer = null;
        }
        if (vpnInterface != null) {
            try { vpnInterface.close(); } catch (Exception ignored) {}
            vpnInterface = null;
        }
        if (proxyExecutor != null) {
            proxyExecutor.shutdownNow();
            proxyExecutor = null;
        }
    }

    @Override
    public void onDestroy() {
        stopVpn();
        super.onDestroy();
    }
}
