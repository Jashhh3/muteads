package com.muteads.local.data;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Thread-safe per-app and global live network/tracker telemetry store. */
public final class TrackerStore {
    public static final class ActivityEvent {
        public final String packageName;
        public final String host;
        public final boolean blocked;
        public final String transport;
        public final String category;
        public final long timestampMs;

        public ActivityEvent(String packageName, String host, boolean blocked,
                             String transport, String category, long timestampMs) {
            this.packageName = packageName;
            this.host = host;
            this.blocked = blocked;
            this.transport = transport;
            this.category = category;
            this.timestampMs = timestampMs;
        }
    }

    public static final class HostSummary {
        public final String host;
        public final String category;
        public boolean lastBlocked;
        public int count;
        public long lastSeenMs;

        public HostSummary(String host, String category, boolean lastBlocked, long now) {
            this.host = host;
            this.category = category;
            this.lastBlocked = lastBlocked;
            this.count = 1;
            this.lastSeenMs = now;
        }
    }

    public static final class AppLiveStats {
        public final AtomicInteger blocked = new AtomicInteger(0);
        public final AtomicInteger allowed = new AtomicInteger(0);
        public final Map<String, HostSummary> hosts = new ConcurrentHashMap<>();
    }

    public static final class TimelinePoint {
        public final int blocked;
        public final int allowed;

        public TimelinePoint(int blocked, int allowed) {
            this.blocked = blocked;
            this.allowed = allowed;
        }
    }

    private static final int MAX_EVENTS = 150;
    private static final int MAX_HOSTS_PER_APP = 100;
    private static final int BUCKET_COUNT = 12;
    private static final long BUCKET_MS = 10_000L;

    private static final ArrayDeque<ActivityEvent> events = new ArrayDeque<>(MAX_EVENTS);
    private static final Map<String, AppLiveStats> perApp = new ConcurrentHashMap<>();
    private static final Object BUCKET_LOCK = new Object();
    private static final long[] bucketSlots = new long[BUCKET_COUNT];
    private static final int[] bucketBlocked = new int[BUCKET_COUNT];
    private static final int[] bucketAllowed = new int[BUCKET_COUNT];

    private TrackerStore() {}

    public static void record(String packageName, String host, boolean blocked, String transport) {
        if (host == null || host.isEmpty()) return;
        String lowerHost = host.trim().toLowerCase(Locale.ROOT);
        if ("127.0.0.1".equals(lowerHost) || "::1".equals(lowerHost) || "localhost".equals(lowerHost)) {
            return;
        }
        String pkg = (packageName == null || packageName.isEmpty()) ? "protected.app" : packageName;
        String cat = classifyHost(lowerHost, blocked);
        long now = System.currentTimeMillis();

        AppLiveStats stats = perApp.computeIfAbsent(pkg, k -> new AppLiveStats());
        if (blocked) stats.blocked.incrementAndGet();
        else stats.allowed.incrementAndGet();

        if (stats.hosts.containsKey(lowerHost) || stats.hosts.size() < MAX_HOSTS_PER_APP) {
            stats.hosts.compute(lowerHost, (k, existing) -> {
                if (existing == null) return new HostSummary(host, cat, blocked, now);
                existing.count++;
                existing.lastBlocked = blocked;
                existing.lastSeenMs = now;
                return existing;
            });
        }

        long slot = now / BUCKET_MS;
        int idx = (int) (slot % BUCKET_COUNT);
        synchronized (BUCKET_LOCK) {
            if (bucketSlots[idx] != slot) {
                bucketSlots[idx] = slot;
                bucketBlocked[idx] = 0;
                bucketAllowed[idx] = 0;
            }
            if (blocked) bucketBlocked[idx]++;
            else bucketAllowed[idx]++;
        }

        synchronized (events) {
            events.addFirst(new ActivityEvent(pkg, host, blocked, transport, cat, now));
            while (events.size() > MAX_EVENTS) {
                events.removeLast();
            }
        }
    }

    public static TimelinePoint[] getTimelineSnapshot() {
        long currentSlot = System.currentTimeMillis() / BUCKET_MS;
        TimelinePoint[] out = new TimelinePoint[BUCKET_COUNT];
        synchronized (BUCKET_LOCK) {
            for (int i = 0; i < BUCKET_COUNT; i++) {
                long targetSlot = currentSlot - (BUCKET_COUNT - 1 - i);
                int idx = (int) (((targetSlot % BUCKET_COUNT) + BUCKET_COUNT) % BUCKET_COUNT);
                if (bucketSlots[idx] == targetSlot) {
                    out[i] = new TimelinePoint(bucketBlocked[idx], bucketAllowed[idx]);
                } else {
                    out[i] = new TimelinePoint(0, 0);
                }
            }
        }
        return out;
    }

    public static List<ActivityEvent> getRecentEvents() {
        synchronized (events) {
            return new ArrayList<>(events);
        }
    }

    public static AppLiveStats getStatsForApp(String pkg) {
        return perApp.get(pkg);
    }

    public static List<HostSummary> getHostsForApp(String pkg) {
        AppLiveStats s = perApp.get(pkg);
        if (s == null) return Collections.emptyList();
        List<HostSummary> out = new ArrayList<>(s.hosts.values());
        Collections.sort(out, (a, b) -> {
            if (a.lastBlocked != b.lastBlocked) return a.lastBlocked ? -1 : 1;
            return Integer.compare(b.count, a.count);
        });
        return out;
    }

    public static String classifyHost(String host, boolean blocked) {
        String h = host.toLowerCase(Locale.ROOT);
        if (h.contains("applovin") || h.contains("applvn") || h.contains("doubleclick")
            || h.contains("googlesyndication") || h.contains("moloco") || h.contains("unity3d")
            || h.contains("vungle") || h.contains("chartboost") || h.contains("bidmachine")
            || h.contains("inmobi") || h.contains("pangle") || h.contains("rayjump")
            || h.contains("facebook") || h.contains("bigo") || h.contains("yandex")) {
            return "Ad Network";
        }
        if (h.contains("adjust") || h.contains("appsflyer") || h.contains("branch")
            || h.contains("appmetrica") || h.contains("measurement") || h.contains("analytics")
            || h.contains("sentry") || h.contains("telemetry") || h.contains("metrics")) {
            return "Tracker / Analytics";
        }
        return blocked ? "Blocked Host" : "App API / CDN";
    }

    public static void clearAll() {
        synchronized (events) {
            events.clear();
        }
        synchronized (BUCKET_LOCK) {
            for (int i = 0; i < BUCKET_COUNT; i++) {
                bucketSlots[i] = 0L;
                bucketBlocked[i] = 0;
                bucketAllowed[i] = 0;
            }
        }
        perApp.clear();
    }
}
