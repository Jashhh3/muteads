package com.muteads.local.data;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import com.muteads.local.BlockRules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Loads and classifies all installed, hidden, and system packages asynchronously. */
public final class AppCatalog {
    public static final class AppEntry {
        public final String packageName;
        public final String label;
        public final boolean isSystem;
        public final boolean isHidden;
        public final boolean hasSourceApk;
        public final long firstInstallMs;
        public final AppSafetyClassifier.SafetyCategory safety;

        public AppEntry(
                String packageName,
                String label,
                boolean isSystem,
                boolean isHidden,
                boolean hasSourceApk,
                long firstInstallMs,
                AppSafetyClassifier.SafetyCategory safety) {
            this.packageName = packageName;
            this.label = label;
            this.isSystem = isSystem;
            this.isHidden = isHidden;
            this.hasSourceApk = hasSourceApk;
            this.firstInstallMs = firstInstallMs;
            this.safety = safety;
        }
    }

    public interface ScanProgressListener {
        void onProgress(int scanned, int total, int userCount, int hiddenOrSystemCount);
        void onComplete(List<AppEntry> entries);
    }

    private static final ExecutorService IO_EXEC = createIoPool(1, 2);
    private static final ExecutorService ICON_EXEC = createIoPool(1, 2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Drawable> ICON_CACHE = new LruCache<>(36);
    private static volatile List<AppEntry> cachedCatalog = Collections.emptyList();

    private AppCatalog() {}

    private static ExecutorService createIoPool(int core, int max) {
        ThreadPoolExecutor pool = new ThreadPoolExecutor(
            core, max, 12L, TimeUnit.SECONDS, new LinkedBlockingQueue<>()
        );
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }

    /** Releases cached app icons and catalog metadata from heap when UI goes idle/background. */
    public static void trimMemory() {
        ICON_CACHE.evictAll();
        cachedCatalog = Collections.emptyList();
    }

    public static List<AppEntry> getCachedCatalog() {
        return cachedCatalog;
    }

    public static AppEntry findEntry(Context ctx, String pkg) {
        for (AppEntry e : cachedCatalog) {
            if (e.packageName.equals(pkg)) return e;
        }
        try {
            PackageManager pm = ctx.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, PackageManager.MATCH_ALL);
            PackageInfo pi = pm.getPackageInfo(pkg, 0);
            String label = String.valueOf(pm.getApplicationLabel(ai));
            boolean isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            boolean isHidden = !ai.enabled || pm.getLaunchIntentForPackage(pkg) == null;
            return new AppEntry(
                pkg, label, isSystem, isHidden, ai.sourceDir != null,
                pi.firstInstallTime, AppSafetyClassifier.classify(ctx, pkg, label)
            );
        } catch (Exception e) {
            return null;
        }
    }

    public static void loadAllAsync(Context ctx, ScanProgressListener listener) {
        final Context appCtx = ctx.getApplicationContext();
        IO_EXEC.submit(() -> {
            PackageManager pm = appCtx.getPackageManager();
            String selfPkg = appCtx.getPackageName();
            List<ApplicationInfo> raw = pm.getInstalledApplications(
                PackageManager.MATCH_ALL | PackageManager.MATCH_DISABLED_COMPONENTS
            );
            int total = raw.size();
            List<AppEntry> out = new ArrayList<>(total);
            int userCount = 0;
            int sysHiddenCount = 0;

            for (int i = 0; i < total; i++) {
                ApplicationInfo ai = raw.get(i);
                if (selfPkg.equals(ai.packageName)) continue;

                String label;
                try {
                    CharSequence cs = pm.getApplicationLabel(ai);
                    label = cs != null && cs.length() > 0 ? cs.toString() : ai.packageName;
                } catch (Exception e) {
                    label = ai.packageName;
                }

                boolean isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                    || (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
                boolean isHidden = !ai.enabled || pm.getLaunchIntentForPackage(ai.packageName) == null;
                if (!isSystem && !isHidden) userCount++;
                else sysHiddenCount++;

                long firstInstall = 0L;
                try {
                    PackageInfo pi = pm.getPackageInfo(ai.packageName, 0);
                    firstInstall = pi.firstInstallTime;
                } catch (Exception ignored) {}

                AppSafetyClassifier.SafetyCategory safety =
                    AppSafetyClassifier.classify(appCtx, ai.packageName, label);

                out.add(new AppEntry(
                    ai.packageName, label, isSystem, isHidden,
                    ai.sourceDir != null, firstInstall, safety
                ));

                if (listener != null && (i % 25 == 0 || i == total - 1)) {
                    final int sc = i + 1;
                    final int uc = userCount;
                    final int shc = sysHiddenCount;
                    MAIN.post(() -> listener.onProgress(sc, total, uc, shc));
                }
            }

            Set<String> managed = BlockRules.getManagedApps(appCtx);
            Collections.sort(out, (a, b) -> {
                boolean am = managed.contains(a.packageName);
                boolean bm = managed.contains(b.packageName);
                if (am != bm) return am ? -1 : 1;
                if (a.isSystem != b.isSystem) return a.isSystem ? 1 : -1;
                return a.label.compareToIgnoreCase(b.label);
            });

            cachedCatalog = Collections.unmodifiableList(out);
            if (listener != null) {
                MAIN.post(() -> listener.onComplete(cachedCatalog));
            }
        });
    }

    public static void loadIconAsync(Context ctx, String pkg, android.widget.ImageView target) {
        target.setTag(pkg);
        Drawable cached = ICON_CACHE.get(pkg);
        if (cached != null) {
            target.setImageDrawable(cached);
            return;
        }
        target.setImageResource(android.R.drawable.sym_def_app_icon);
        final Context appCtx = ctx.getApplicationContext();
        ICON_EXEC.submit(() -> {
            try {
                Drawable d = appCtx.getPackageManager().getApplicationIcon(pkg);
                if (d != null) {
                    ICON_CACHE.put(pkg, d);
                    MAIN.post(() -> {
                        if (pkg.equals(target.getTag())) {
                            target.setImageDrawable(d);
                        }
                    });
                }
            } catch (Exception ignored) {}
        });
    }
}
