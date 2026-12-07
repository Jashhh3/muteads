package com.muteads.local.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.muteads.local.AddAppActivity;
import com.muteads.local.AppDetailActivity;
import com.muteads.local.BlockRules;
import com.muteads.local.MuteAdsVpnService;
import com.muteads.local.SensitiveAppWatcher;
import com.muteads.local.data.AppCatalog;
import com.muteads.local.data.TrackerStore;

import java.util.Set;

/** Tab 1: Overview Shield status, stats, Bank/Gov safety badge, and active protected apps. */
public final class ShieldTabView extends ScrollView {
    public interface HostActions {
        void onToggleMasterVpn();
        void onOpenAppsTab();
        void onToggleSingleApp(String pkg, boolean enable);
    }

    private final HostActions actions;
    private final LinearLayout container;

    private TextView statusPill;
    private TextView heroTitle;
    private TextView heroSub;
    private TextView masterBtn;
    private TextView blockedValue;
    private TextView allowedValue;
    private TextView safetySummaryTv;
    private LinearLayout activeAppsList;

    public ShieldTabView(Context ctx, HostActions actions) {
        super(ctx);
        this.actions = actions;
        setBackgroundColor(UiTokens.BG_PRIMARY);

        container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        addView(container, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        UiTokens.applySafeScrollInsets(this, ctx, 76);

        buildUi(ctx);
        refresh();
    }

    private void buildUi(Context ctx) {
        // Header row
        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        TextView brand = UiTokens.singleLine(ctx, "MuteAds", 19f, UiTokens.TEXT_PRIMARY, true);
        LinearLayout.LayoutParams brandLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        hdr.addView(brand, brandLp);

        statusPill = UiTokens.badge(ctx, "STOPPED", UiTokens.DANGER, UiTokens.DANGER_DIM);
        hdr.addView(statusPill);
        container.addView(hdr, UiTokens.matchWrap(0));

        // Hero Shield Card
        LinearLayout hero = new LinearLayout(ctx);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(UiTokens.card(ctx));
        int p = UiTokens.dp(ctx, 13);
        hero.setPadding(p, p, p, p);

        heroTitle = UiTokens.singleLine(ctx, "Ad Protection Stopped", 15.5f, UiTokens.TEXT_PRIMARY, true);
        hero.addView(heroTitle, UiTokens.matchWrap(0));

        heroSub = UiTokens.body(ctx, "Tap Start to protect your added apps.", 11.5f, UiTokens.TEXT_SECONDARY);
        hero.addView(heroSub, UiTokens.matchWrap(UiTokens.dp(ctx, 4)));

        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        masterBtn = UiTokens.pillButton(ctx, "Start Ad Protection", UiTokens.BG_PRIMARY, UiTokens.ACCENT, 0);
        masterBtn.setOnClickListener(v -> actions.onToggleMasterVpn());
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.35f);
        mLp.rightMargin = UiTokens.dp(ctx, 8);
        btnRow.addView(masterBtn, mLp);

        TextView addShortcut = UiTokens.pillButton(ctx, "+ Add App", UiTokens.TEXT_PRIMARY, UiTokens.BG_CARD_ALT, UiTokens.BORDER_PILL);
        addShortcut.setOnClickListener(v -> ctx.startActivity(new Intent(ctx, AddAppActivity.class)));
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        btnRow.addView(addShortcut, aLp);

        hero.addView(btnRow, UiTokens.matchWrap(UiTokens.dp(ctx, 11)));
        container.addView(hero, UiTokens.matchWrap(UiTokens.dp(ctx, 10)));

        // Stats row
        LinearLayout statsRow = new LinearLayout(ctx);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout c1 = makeStatCard(ctx, "Ads Blocked", true);
        LinearLayout c2 = makeStatCard(ctx, "Allowed Flows", false);
        LinearLayout.LayoutParams s1Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        s1Lp.rightMargin = UiTokens.dp(ctx, 5);
        LinearLayout.LayoutParams s2Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        s2Lp.leftMargin = UiTokens.dp(ctx, 5);
        statsRow.addView(c1, s1Lp);
        statsRow.addView(c2, s2Lp);
        container.addView(statsRow, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        // Banking / Gov / Call safety status card
        LinearLayout safeCard = new LinearLayout(ctx);
        safeCard.setOrientation(LinearLayout.VERTICAL);
        safeCard.setBackground(UiTokens.rounded(ctx, UiTokens.BG_CARD, UiTokens.BORDER_SUBTLE, 11));
        int sp = UiTokens.dp(ctx, 11);
        safeCard.setPadding(sp, sp, sp, sp);

        TextView safeHdr = UiTokens.singleLine(ctx, "Calls, Banking & Gov Shield", 12f, UiTokens.ACCENT, true);
        safeCard.addView(safeHdr, UiTokens.matchWrap(0));
        safetySummaryTv = UiTokens.body(ctx, "", 11f, UiTokens.TEXT_SECONDARY);
        safeCard.addView(safetySummaryTv, UiTokens.matchWrap(UiTokens.dp(ctx, 2)));
        container.addView(safeCard, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        // Added / Protected apps header
        LinearLayout listHdr = new LinearLayout(ctx);
        listHdr.setOrientation(LinearLayout.HORIZONTAL);
        listHdr.setGravity(Gravity.CENTER_VERTICAL);

        TextView listTitle = UiTokens.singleLine(ctx, "Your Added Apps", 14f, UiTokens.TEXT_PRIMARY, true);
        listHdr.addView(listTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView manageLink = UiTokens.singleLine(ctx, "Manage >", 12f, UiTokens.ACCENT, true);
        manageLink.setClickable(true);
        manageLink.setOnClickListener(v -> actions.onOpenAppsTab());
        listHdr.addView(manageLink);
        container.addView(listHdr, UiTokens.matchWrap(UiTokens.dp(ctx, 12)));

        activeAppsList = new LinearLayout(ctx);
        activeAppsList.setOrientation(LinearLayout.VERTICAL);
        container.addView(activeAppsList, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));
    }

    private LinearLayout makeStatCard(Context ctx, String label, boolean isBlocked) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiTokens.card(ctx));
        int p = UiTokens.dp(ctx, 11);
        card.setPadding(p, p, p, p);

        TextView val = UiTokens.singleLine(ctx, "0", 19f, isBlocked ? UiTokens.ACCENT : UiTokens.INFO, true);
        TextView lbl = UiTokens.singleLine(ctx, label, 11f, UiTokens.TEXT_SECONDARY, false);
        card.addView(val, UiTokens.matchWrap(0));
        card.addView(lbl, UiTokens.matchWrap(UiTokens.dp(ctx, 2)));
        if (isBlocked) blockedValue = val;
        else allowedValue = val;
        return card;
    }

    public void refresh() {
        Context ctx = getContext();
        boolean running = MuteAdsVpnService.isRunning.get();
        boolean paused = MuteAdsVpnService.isPausedForSensitive.get();
        boolean allMode = BlockRules.isAllAppsMode(ctx);
        Set<String> managed = BlockRules.getManagedApps(ctx);
        Set<String> prot = BlockRules.getProtectedApps(ctx);

        if (paused) {
            statusPill.setText("PAUSED");
            statusPill.setTextColor(UiTokens.WARNING);
            statusPill.setBackground(UiTokens.rounded(ctx, UiTokens.WARNING_DIM, 0, 8));
            heroTitle.setText("Paused for Bank / Gov App");
            heroSub.setText("VPN temporarily suspended while using " + MuteAdsVpnService.getPausedReasonApp() + ".");
            masterBtn.setText("Resume Now");
            masterBtn.setTextColor(UiTokens.BG_PRIMARY);
            masterBtn.setBackground(UiTokens.rounded(ctx, UiTokens.WARNING, 0, 10));
        } else if (running) {
            statusPill.setText("ACTIVE");
            statusPill.setTextColor(UiTokens.ACCENT);
            statusPill.setBackground(UiTokens.rounded(ctx, UiTokens.ACCENT_DIM, 0, 8));
            heroTitle.setText("Ad Protection Active");
            heroSub.setText(allMode
                ? "Filtering all user apps (calls, banks & gov apps excluded)."
                : "Actively filtering " + prot.size() + (prot.size() == 1 ? " app" : " apps")
                  + ". Phone calls & banking apps bypass VPN.");
            masterBtn.setText("Stop All Protection");
            masterBtn.setTextColor(UiTokens.DANGER);
            masterBtn.setBackground(UiTokens.rounded(ctx, UiTokens.DANGER_DIM, UiTokens.DANGER, 10));
        } else {
            statusPill.setText("STOPPED");
            statusPill.setTextColor(UiTokens.DANGER);
            statusPill.setBackground(UiTokens.rounded(ctx, UiTokens.DANGER_DIM, 0, 8));
            heroTitle.setText("Ad Protection Stopped");
            heroSub.setText(managed.isEmpty()
                ? "Tap + Add App to select an app to protect. Idle uses 0% VPN RAM."
                : managed.size() + " app(s) added • tap Start to enable ad blocking.");
            masterBtn.setText("Start Ad Protection");
            masterBtn.setTextColor(UiTokens.BG_PRIMARY);
            masterBtn.setBackground(UiTokens.rounded(ctx, UiTokens.ACCENT, 0, 10));
        }

        blockedValue.setText(String.valueOf(MuteAdsVpnService.blockedCount.get()));
        allowedValue.setText(String.valueOf(MuteAdsVpnService.allowedCount.get()));

        boolean autoPause = BlockRules.isSmartAutoPauseEnabled(ctx)
            && SensitiveAppWatcher.hasUsageStatsPermission(ctx);
        safetySummaryTv.setText(autoPause
            ? "Calls bypass VPN. Smart Auto-Pause suspends VPN when Banking/Gov apps open."
            : "Calls, Banking & Gov apps bypass VPN. Toggle Usage Access in Rules for auto-pause.");

        activeAppsList.removeAllViews();
        if (managed.isEmpty() && !allMode) {
            TextView empty = UiTokens.body(
                ctx, "No apps added yet. Tap + Add App to pick any app from your phone.", 11.5f, UiTokens.TEXT_MUTED
            );
            activeAppsList.addView(empty, UiTokens.matchWrap(UiTokens.dp(ctx, 4)));
            return;
        }

        for (String pkg : managed) {
            activeAppsList.addView(
                makeAppRow(ctx, pkg, prot.contains(pkg), running),
                UiTokens.matchWrap(UiTokens.dp(ctx, 6))
            );
        }
    }

    private View makeAppRow(Context ctx, String pkg, boolean appProtected, boolean vpnRunning) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(UiTokens.card(ctx));
        int p = UiTokens.dp(ctx, 10);
        row.setPadding(p, p, p, p);
        row.setClickable(true);
        row.setOnClickListener(v -> {
            Intent i = new Intent(ctx, AppDetailActivity.class);
            i.putExtra(AppDetailActivity.EXTRA_PACKAGE, pkg);
            ctx.startActivity(i);
        });

        ImageView icon = new ImageView(ctx);
        AppCatalog.loadIconAsync(ctx, pkg, icon);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(UiTokens.dp(ctx, 36), UiTokens.dp(ctx, 36));
        iconLp.rightMargin = UiTokens.dp(ctx, 10);
        row.addView(icon, iconLp);

        LinearLayout mid = new LinearLayout(ctx);
        mid.setOrientation(LinearLayout.VERTICAL);
        AppCatalog.AppEntry entry = AppCatalog.findEntry(ctx, pkg);
        String name = entry != null ? entry.label : pkg;
        TrackerStore.AppLiveStats stats = TrackerStore.getStatsForApp(pkg);
        String stateText = (appProtected && vpnRunning) ? "ACTIVE" : (appProtected ? "READY" : "STOPPED");
        String statLine = stateText + (stats != null
            ? " • " + stats.blocked.get() + " blk / " + stats.allowed.get() + " ok"
            : " • " + pkg);

        mid.addView(UiTokens.singleLine(ctx, name, 13.5f, UiTokens.TEXT_PRIMARY, true));
        mid.addView(UiTokens.singleLine(ctx, statLine, 10.5f,
            (appProtected && vpnRunning) ? UiTokens.ACCENT : UiTokens.TEXT_MUTED, false));
        LinearLayout.LayoutParams midLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        midLp.rightMargin = UiTokens.dp(ctx, 8);
        row.addView(mid, midLp);

        boolean activeNow = appProtected && vpnRunning;
        TextView actBtn = activeNow
            ? UiTokens.pillButton(ctx, "Stop", UiTokens.DANGER, UiTokens.DANGER_DIM, UiTokens.DANGER)
            : UiTokens.pillButton(ctx, "Start", UiTokens.BG_PRIMARY, UiTokens.ACCENT, 0);
        actBtn.setPadding(UiTokens.dp(ctx, 11), UiTokens.dp(ctx, 5), UiTokens.dp(ctx, 11), UiTokens.dp(ctx, 5));
        actBtn.setTextSize(11f);
        actBtn.setOnClickListener(v -> actions.onToggleSingleApp(pkg, !activeNow));
        row.addView(actBtn);
        return row;
    }
}
