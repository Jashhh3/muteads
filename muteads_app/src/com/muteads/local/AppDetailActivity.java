package com.muteads.local;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.net.VpnService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.muteads.local.data.ApkTrackerScanner;
import com.muteads.local.data.AppCatalog;
import com.muteads.local.data.AppSafetyClassifier;
import com.muteads.local.data.TrackerStore;
import com.muteads.local.ui.SkyBackdropView;
import com.muteads.local.ui.UiTokens;
import com.muteads.local.ui.WavyRuleView;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Structured per-app Tracker Inspector & dedicated Start / Stop Ad Protection screen. */
public class AppDetailActivity extends Activity {
    public static final String EXTRA_PACKAGE = "pkg";
    private static final int REQ_VPN = 88;

    private String pkg;
    private TextView statusPill;
    private TextView protectBtn;
    private TextView removeBtn;
    private SkyBackdropView skyBackdrop;
    private Switch safePinSwitch;
    private LinearLayout staticBox;
    private LinearLayout liveBox;
    private final ExecutorService scanExec = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable liveRefresher = new Runnable() {
        @Override
        public void run() {
            renderLiveHosts();
            handler.postDelayed(this, 1500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        pkg = getIntent() != null ? getIntent().getStringExtra(EXTRA_PACKAGE) : null;
        if (pkg == null || pkg.trim().isEmpty()) {
            finish();
            return;
        }
        buildUi();
        refreshControls();
        runStaticScan(false);
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.TRANSPARENT);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(root, new ScrollView.LayoutParams(
            ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT
        ));
        UiTokens.applySafeScrollInsets(scroll, this, 28);

        // Top Bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        TextView backBtn = UiTokens.pillButton(this, "< Back", UiTokens.TEXT_PRIMARY, UiTokens.BG_CARD, UiTokens.BORDER_SUBTLE);
        backBtn.setTextSize(11.5f);
        backBtn.setPadding(UiTokens.dp(this, 10), UiTokens.dp(this, 6), UiTokens.dp(this, 10), UiTokens.dp(this, 6));
        backBtn.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bLp.rightMargin = UiTokens.dp(this, 10);
        topBar.addView(backBtn, bLp);

        topBar.addView(
            UiTokens.editorialTitle(this, "App Tracker Inspector", 18.5f, UiTokens.TEXT_PRIMARY),
            new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        );
        root.addView(topBar, UiTokens.matchWrap(0));
        root.addView(new WavyRuleView(this), UiTokens.matchWrap(UiTokens.dp(this, 6)));

        // App Header Card + Dedicated Start / Stop Controls
        LinearLayout headerCard = new LinearLayout(this);
        headerCard.setOrientation(LinearLayout.VERTICAL);
        headerCard.setBackground(UiTokens.card(this));
        int p = UiTokens.dp(this, 12);
        headerCard.setPadding(p, p, p, p);

        LinearLayout appRow = new LinearLayout(this);
        appRow.setOrientation(LinearLayout.HORIZONTAL);
        appRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageView icon = new ImageView(this);
        AppCatalog.loadIconAsync(this, pkg, icon);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(UiTokens.dp(this, 40), UiTokens.dp(this, 40));
        iLp.rightMargin = UiTokens.dp(this, 10);
        appRow.addView(icon, iLp);

        LinearLayout metaCol = new LinearLayout(this);
        metaCol.setOrientation(LinearLayout.VERTICAL);
        AppCatalog.AppEntry entry = AppCatalog.findEntry(this, pkg);
        String label = entry != null ? entry.label : pkg;
        String ver = "";
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(pkg, 0);
            ver = "v" + (pi.versionName != null ? pi.versionName : "1.0");
        } catch (Exception ignored) {}

        metaCol.addView(UiTokens.singleLine(this, label, 15f, UiTokens.TEXT_PRIMARY, true));
        metaCol.addView(UiTokens.singleLine(this, pkg + (ver.isEmpty() ? "" : " • " + ver), 11f, UiTokens.TEXT_MUTED, false));
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        mLp.rightMargin = UiTokens.dp(this, 8);
        appRow.addView(metaCol, mLp);

        statusPill = UiTokens.badge(this, "STOPPED", UiTokens.TEXT_MUTED, UiTokens.BG_CARD_ALT);
        appRow.addView(statusPill);
        headerCard.addView(appRow, UiTokens.matchWrap(0));

        // Dedicated Start / Stop Ad Protection + Add/Remove row
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        protectBtn = UiTokens.pillButton(this, "Start Ad Protection", UiTokens.BG_PRIMARY, UiTokens.ACCENT, 0);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.45f);
        pLp.rightMargin = UiTokens.dp(this, 8);
        btnRow.addView(protectBtn, pLp);

        removeBtn = UiTokens.pillButton(this, "Remove", UiTokens.TEXT_SECONDARY, UiTokens.BG_CARD_ALT, UiTokens.BORDER_SUBTLE);
        btnRow.addView(removeBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.95f));
        headerCard.addView(btnRow, UiTokens.matchWrap(UiTokens.dp(this, 11)));

        // Pin as Bank / Gov Safe Auto-Pause toggle
        safePinSwitch = new Switch(this);
        safePinSwitch.setText("Mark as Bank / Gov Safe (Auto-Pause VPN when open)");
        safePinSwitch.setTextColor(UiTokens.TEXT_SECONDARY);
        safePinSwitch.setTextSize(11.5f);
        safePinSwitch.setChecked(BlockRules.getUserSafeApps(this).contains(pkg));
        safePinSwitch.setOnCheckedChangeListener((b, checked) -> {
            BlockRules.setUserSafeApp(this, pkg, checked);
            if (checked && BlockRules.isAppProtected(this, pkg)) {
                BlockRules.setAppProtected(this, pkg, false);
                MuteAdsVpnService.syncState(this);
                refreshControls();
            }
        });
        headerCard.addView(safePinSwitch, UiTokens.matchWrap(UiTokens.dp(this, 8)));

        root.addView(headerCard, UiTokens.matchWrap(UiTokens.dp(this, 10)));

        // Static APK Trackers Card
        LinearLayout staticCard = new LinearLayout(this);
        staticCard.setOrientation(LinearLayout.VERTICAL);
        staticCard.setBackground(UiTokens.card(this));
        staticCard.setPadding(p, p, p, p);

        LinearLayout sHdr = new LinearLayout(this);
        sHdr.setOrientation(LinearLayout.HORIZONTAL);
        sHdr.setGravity(Gravity.CENTER_VERTICAL);
        sHdr.addView(
            UiTokens.singleLine(this, "Trackers Inside App (Static Scan)", 13.5f, UiTokens.TEXT_PRIMARY, true),
            new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        );
        TextView rescanBtn = UiTokens.badge(this, "Rescan", UiTokens.INFO, UiTokens.INFO_DIM);
        rescanBtn.setClickable(true);
        rescanBtn.setOnClickListener(v -> runStaticScan(true));
        sHdr.addView(rescanBtn);
        staticCard.addView(sHdr, UiTokens.matchWrap(0));

        staticBox = new LinearLayout(this);
        staticBox.setOrientation(LinearLayout.VERTICAL);
        staticCard.addView(staticBox, UiTokens.matchWrap(UiTokens.dp(this, 8)));
        root.addView(staticCard, UiTokens.matchWrap(UiTokens.dp(this, 10)));

        // Live Tracked Connections Card
        LinearLayout liveCard = new LinearLayout(this);
        liveCard.setOrientation(LinearLayout.VERTICAL);
        liveCard.setBackground(UiTokens.card(this));
        liveCard.setPadding(p, p, p, p);
        liveCard.addView(UiTokens.singleLine(this, "Live Connections From This App", 13.5f, UiTokens.TEXT_PRIMARY, true));

        liveBox = new LinearLayout(this);
        liveBox.setOrientation(LinearLayout.VERTICAL);
        liveCard.addView(liveBox, UiTokens.matchWrap(UiTokens.dp(this, 6)));
        root.addView(liveCard, UiTokens.matchWrap(UiTokens.dp(this, 10)));

        FrameLayout shell = new FrameLayout(this);
        skyBackdrop = new SkyBackdropView(this);
        skyBackdrop.setActiveGlow(MuteAdsVpnService.isRunning.get());
        shell.addView(skyBackdrop, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));
        shell.addView(scroll, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));
        setContentView(shell);
    }

    private void refreshControls() {
        boolean isProtected = BlockRules.isAppProtected(this, pkg);
        boolean isManaged = BlockRules.isAppManaged(this, pkg);
        boolean vpnUp = MuteAdsVpnService.isRunning.get();
        if (skyBackdrop != null) skyBackdrop.setActiveGlow(vpnUp);

        if (isProtected && vpnUp) {
            statusPill.setText("ACTIVE");
            statusPill.setTextColor(UiTokens.MINT_ACTIVE);
            statusPill.setBackground(UiTokens.dashed(this, UiTokens.MINT_DIM, UiTokens.MINT_ACTIVE, 20));
        } else if (isProtected) {
            statusPill.setText("READY");
            statusPill.setTextColor(UiTokens.INFO);
            statusPill.setBackground(UiTokens.dashed(this, UiTokens.INFO_DIM, UiTokens.INFO, 20));
        } else {
            statusPill.setText("STOPPED");
            statusPill.setTextColor(UiTokens.TEXT_MUTED);
            statusPill.setBackground(UiTokens.dashed(this, UiTokens.BG_CARD_ALT, UiTokens.BORDER_SUBTLE, 20));
        }

        if (isProtected && vpnUp) {
            protectBtn.setText("Stop Ad Protection");
            protectBtn.setTextColor(UiTokens.DANGER);
            protectBtn.setBackground(UiTokens.rounded(this, UiTokens.DANGER_DIM, UiTokens.DANGER, 22));
            protectBtn.setOnClickListener(v -> {
                BlockRules.setAppProtected(this, pkg, false);
                MuteAdsVpnService.syncState(this);
                handler.postDelayed(this::refreshControls, 220);
                refreshControls();
                Toast.makeText(this, "Stopped protection for " + pkg, Toast.LENGTH_SHORT).show();
            });
        } else {
            protectBtn.setText("Start Ad Protection");
            protectBtn.setTextColor(UiTokens.IVORY_INK);
            protectBtn.setBackground(UiTokens.rounded(this, UiTokens.ACCENT, 0, 22));
            protectBtn.setOnClickListener(v -> startProtectionForApp());
        }

        if (isManaged) {
            removeBtn.setText("Remove");
            removeBtn.setTextColor(UiTokens.TEXT_SECONDARY);
            removeBtn.setBackground(UiTokens.rounded(this, UiTokens.BG_CARD_ALT, UiTokens.BORDER_SUBTLE, 22));
            removeBtn.setOnClickListener(v -> {
                BlockRules.removeManagedApp(this, pkg);
                MuteAdsVpnService.syncState(this);
                Toast.makeText(this, "Removed from My Apps", Toast.LENGTH_SHORT).show();
                finish();
            });
        } else {
            removeBtn.setText("+ Add App");
            removeBtn.setTextColor(UiTokens.ACCENT);
            removeBtn.setBackground(UiTokens.rounded(this, UiTokens.ACCENT_DIM, UiTokens.BORDER_PILL, 22));
            removeBtn.setOnClickListener(v -> {
                BlockRules.addManagedApp(this, pkg, false);
                refreshControls();
                Toast.makeText(this, "Added to My Apps", Toast.LENGTH_SHORT).show();
            });
        }
    }

    private void startProtectionForApp() {
        boolean vpnActive = MuteAdsVpnService.isRunning.get() || MuteAdsVpnService.isPausedForSensitive.get();
        if (vpnActive) {
            BlockRules.addManagedApp(this, pkg, true);
        } else {
            BlockRules.protectOnlyApp(this, pkg);
        }
        Intent prep = VpnService.prepare(this);
        if (prep != null) {
            startActivityForResult(prep, REQ_VPN);
        } else {
            Intent i = new Intent(this, MuteAdsVpnService.class);
            i.setAction(MuteAdsVpnService.ACTION_START);
            startForegroundService(i);
            handler.postDelayed(this::refreshControls, 300);
        }
    }

    private void runStaticScan(boolean force) {
        staticBox.removeAllViews();
        staticBox.addView(UiTokens.singleLine(this, "Scanning APK & DEX signatures...", 11.5f, UiTokens.TEXT_MUTED, false));
        scanExec.submit(() -> {
            ApkTrackerScanner.ScanResult res = ApkTrackerScanner.scanPackage(this, pkg, force);
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) renderStaticResult(res);
            });
        });
    }

    private void renderStaticResult(ApkTrackerScanner.ScanResult res) {
        staticBox.removeAllViews();
        AppSafetyClassifier.SafetyCategory cat = AppSafetyClassifier.classify(this, pkg, null);
        if (AppSafetyClassifier.isSensitive(cat)) {
            staticBox.addView(
                UiTokens.badge(this, AppSafetyClassifier.badgeText(cat) + " • Direct Recommended", UiTokens.WARNING, UiTokens.WARNING_DIM),
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            );
        }

        TextView tierTv = UiTokens.singleLine(this, "Recommended: " + res.recommendedTier, 12.5f, UiTokens.ACCENT, true);
        staticBox.addView(tierTv, UiTokens.matchWrap(UiTokens.dp(this, 6)));

        addCategoryGroup("Ad SDKs (" + res.adSdks.size() + ")", res.adSdks, UiTokens.DANGER, UiTokens.DANGER_DIM);
        addCategoryGroup("Analytics & Attribution (" + res.analyticsSdks.size() + ")", res.analyticsSdks, UiTokens.WARNING, UiTokens.WARNING_DIM);
        addCategoryGroup("Anti-Adblock Probes (" + res.antiAdblockMarkers.size() + ")", res.antiAdblockMarkers, UiTokens.INFO, UiTokens.INFO_DIM);
        addCategoryGroup("Integrity & Tamper Guards (" + res.integrityProtections.size() + ")", res.integrityProtections, UiTokens.TEXT_PRIMARY, UiTokens.BG_CARD_ALT);
        addCategoryGroup("Sensitive Permissions (" + res.sensitivePermissions.size() + ")", res.sensitivePermissions, UiTokens.TEXT_SECONDARY, UiTokens.BG_CARD_ALT);
    }

    private void addCategoryGroup(String heading, List<String> items, int fg, int bg) {
        TextView h = UiTokens.singleLine(this, heading, 11.5f, UiTokens.TEXT_PRIMARY, true);
        staticBox.addView(h, UiTokens.matchWrap(UiTokens.dp(this, 8)));
        if (items == null || items.isEmpty()) {
            staticBox.addView(UiTokens.singleLine(this, "None detected", 11f, UiTokens.TEXT_MUTED, false), UiTokens.matchWrap(UiTokens.dp(this, 2)));
            return;
        }
        int availPx = Math.max(UiTokens.dp(this, 240),
            getResources().getDisplayMetrics().widthPixels - UiTokens.dp(this, 60));
        LinearLayout currentRow = null;
        int usedPx = 0;
        int gap = UiTokens.dp(this, 5);

        for (String item : items) {
            TextView pill = UiTokens.badge(this, item, fg, bg);
            pill.setTextSize(10f);
            pill.measure(0, 0);
            int w = pill.getMeasuredWidth() + gap;

            if (currentRow == null || usedPx + w > availPx) {
                currentRow = new LinearLayout(this);
                currentRow.setOrientation(LinearLayout.HORIZONTAL);
                staticBox.addView(currentRow, UiTokens.matchWrap(UiTokens.dp(this, 5)));
                usedPx = 0;
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.rightMargin = gap;
            currentRow.addView(pill, lp);
            usedPx += w;
        }
    }

    private void renderLiveHosts() {
        liveBox.removeAllViews();
        TrackerStore.AppLiveStats stats = TrackerStore.getStatsForApp(pkg);
        List<TrackerStore.HostSummary> hosts = TrackerStore.getHostsForApp(pkg);
        if (stats != null) {
            liveBox.addView(UiTokens.singleLine(
                this,
                "Blocked: " + stats.blocked.get() + "   •   Allowed: " + stats.allowed.get(),
                12.5f, UiTokens.TEXT_SECONDARY, true
            ));
        }
        if (hosts.isEmpty()) {
            liveBox.addView(UiTokens.body(
                this,
                "No live connections recorded for this app yet. Start Ad Protection and open the app to inspect its domains in real time.",
                12.5f, UiTokens.TEXT_MUTED
            ), UiTokens.matchWrap(UiTokens.dp(this, 6)));
            return;
        }
        int limit = Math.min(hosts.size(), 40);
        for (int i = 0; i < limit; i++) {
            final TrackerStore.HostSummary h = hosts.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(UiTokens.rounded(this, UiTokens.BG_CARD_ALT, UiTokens.BORDER_SUBTLE, 10));
            int rp = UiTokens.dp(this, 10);
            row.setPadding(rp, rp, rp, rp);

            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            left.addView(UiTokens.singleLine(this, h.host, 13f, UiTokens.TEXT_PRIMARY, true));
            left.addView(UiTokens.singleLine(this, h.category + " • " + h.count + "x", 11f, UiTokens.TEXT_MUTED, false));
            LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lLp.rightMargin = UiTokens.dp(this, 8);
            row.addView(left, lLp);

            TextView act = h.lastBlocked
                ? UiTokens.badge(this, "Allow", UiTokens.ACCENT, UiTokens.ACCENT_DIM)
                : UiTokens.badge(this, "Block", UiTokens.DANGER, UiTokens.DANGER_DIM);
            act.setClickable(true);
            act.setOnClickListener(v -> {
                if (h.lastBlocked) BlockRules.addAllowDomain(this, h.host);
                else BlockRules.addBlockDomain(this, h.host);
                MuteAdsVpnService.syncState(this);
                Toast.makeText(this, (h.lastBlocked ? "Allowed " : "Blocked ") + h.host, Toast.LENGTH_SHORT).show();
                renderLiveHosts();
            });
            row.addView(act);
            liveBox.addView(row, UiTokens.matchWrap(UiTokens.dp(this, 6)));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VPN && resultCode == RESULT_OK) {
            Intent i = new Intent(this, MuteAdsVpnService.class);
            i.setAction(MuteAdsVpnService.ACTION_START);
            startForegroundService(i);
            handler.postDelayed(this::refreshControls, 300);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshControls();
        renderLiveHosts();
        handler.post(liveRefresher);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(liveRefresher);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        scanExec.shutdownNow();
        super.onDestroy();
    }
}
